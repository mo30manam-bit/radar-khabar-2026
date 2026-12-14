using System;
using System.IO;
using System.Linq;
using System.Security.Cryptography;
using System.Threading.Tasks;
using Windows.Devices.WiFiDirect;
using Windows.Devices.Enumeration;
using System.Windows;
using Windows.Networking.Sockets;
using Windows.Storage.Streams;

namespace QcBank.Desktop;

internal sealed class WifiDirectTransferService : IDisposable
{
    private const string Port = "48762";
    private const long MaxBackupBytes = 2L * 1024 * 1024 * 1024;
    private readonly Func<string> _exportBackup;
    private readonly Func<string, int> _mergeBackup;
    private readonly Func<string, bool> _confirmImport;
    private readonly Action<string> _status;
    private WiFiDirectAdvertisementPublisher? _publisher;
    private WiFiDirectConnectionListener? _listener;
    private WiFiDirectDevice? _device;
    private StreamSocketListener? _socketListener;
    private bool _disposed;

    public bool IsRunning => _publisher?.Status == WiFiDirectAdvertisementPublisherStatus.Started;

    public WifiDirectTransferService(Func<string> exportBackup, Func<string, int> mergeBackup,
        Func<string, bool> confirmImport, Action<string> status)
    {
        _exportBackup = exportBackup;
        _mergeBackup = mergeBackup;
        _confirmImport = confirmImport;
        _status = status;
    }

    public void Start()
    {
        ObjectDisposedException.ThrowIf(_disposed, this);
        if (IsRunning) return;
        try
        {
            _listener = new WiFiDirectConnectionListener();
            _listener.ConnectionRequested += OnConnectionRequested;
            _publisher = new WiFiDirectAdvertisementPublisher();
            _publisher.Advertisement.IsAutonomousGroupOwnerEnabled = true;
            _publisher.Advertisement.ListenStateDiscoverability = WiFiDirectAdvertisementListenStateDiscoverability.Normal;
            _publisher.StatusChanged += OnPublisherStatusChanged;
            _publisher.Start();
            if (_publisher.Status != WiFiDirectAdvertisementPublisherStatus.Started)
                throw new InvalidOperationException("Windows نتوانست آگهی Wi-Fi Direct را فعال کند: " + _publisher.Status);
            _status("Wi-Fi Direct ویندوز فعال است؛ اکنون در گوشی QC BANK جست‌وجوی دستگاه‌ها را بزن.");
        }
        catch
        {
            Stop();
            throw;
        }
    }

    private void OnPublisherStatusChanged(WiFiDirectAdvertisementPublisher sender, WiFiDirectAdvertisementPublisherStatusChangedEventArgs args)
        => _status("وضعیت Wi-Fi Direct: " + args.Status + (args.Error == WiFiDirectError.Success ? "" : " · " + args.Error));

    private async void OnConnectionRequested(WiFiDirectConnectionListener sender, WiFiDirectConnectionRequestedEventArgs args)
    {
        using var request = args.GetConnectionRequest();
        try
        {
            _status("درخواست اتصال از " + request.DeviceInformation.Name + " دریافت شد؛ در حال برقراری اتصال مستقیم…");
            var pairing = request.DeviceInformation.Pairing;
            if (pairing is not null && !pairing.IsPaired)
            {
                var pairingOperation = await System.Windows.System.Windows.Application.Current.Dispatcher.InvokeAsync(() => pairing.PairAsync());
                var pairingResult = await pairingOperation;
                if (pairingResult.Status != DevicePairingResultStatus.Paired && pairingResult.Status != DevicePairingResultStatus.AlreadyPaired)
                    throw new InvalidOperationException("Pair کردن دستگاه کامل نشد: " + pairingResult.Status);
            }
            _device?.Dispose();
            var deviceOperation = await System.Windows.Application.Current.Dispatcher.InvokeAsync(() => WiFiDirectDevice.FromIdAsync(request.DeviceInformation.Id));
            _device = await deviceOperation;
            if (_device is null) throw new InvalidOperationException("Windows اتصال Wi-Fi Direct را نپذیرفت.");
            _device.ConnectionStatusChanged += OnConnectionStatusChanged;

            _socketListener?.Dispose();
            _socketListener = new StreamSocketListener();
            _socketListener.ConnectionReceived += OnSocketConnectionReceived;
            var endpoints = _device.GetConnectionEndpointPairs();
            if (endpoints.Count == 0) throw new InvalidOperationException("نشانی ارتباط Wi-Fi Direct دریافت نشد.");
            await _socketListener.BindEndpointAsync(endpoints[0].LocalHostName, Port);
            _status("اتصال مستقیم برقرار شد؛ منتظر شروع انتقال از گوشی هستم.");
        }
        catch (Exception ex)
        {
            _status("اتصال Wi-Fi Direct ناموفق بود: " + ex.Message);
            _socketListener?.Dispose();
            _socketListener = null;
            _device?.Dispose();
            _device = null;
        }
    }

    private void OnConnectionStatusChanged(WiFiDirectDevice sender, object args)
    {
        _status("وضعیت اتصال Wi-Fi Direct: " + sender.ConnectionStatus);
        if (sender.ConnectionStatus == WiFiDirectConnectionStatus.Disconnected)
        {
            _socketListener?.Dispose();
            _socketListener = null;
            _device?.Dispose();
            _device = null;
        }
    }

    private async void OnSocketConnectionReceived(StreamSocketListener sender, StreamSocketListenerConnectionReceivedEventArgs args)
    {
        using var socket = args.Socket;
        try
        {
            using var reader = new DataReader(socket.InputStream) { ByteOrder = ByteOrder.BigEndian, InputStreamOptions = InputStreamOptions.Partial };
            using var writer = new DataWriter(socket.OutputStream) { ByteOrder = ByteOrder.BigEndian };
            var command = await ReadJavaUtfAsync(reader);
            if (command == "SEND")
            {
                var received = await ReceiveBackupAsync(reader, writer);
                try
                {
                    var description = $"فایل {Path.GetFileName(received)} با صحت‌سنجی SHA-256 دریافت شد. آیا به آرشیو فعلی اضافه شود؟";
                    if (_confirmImport(description))
                    {
                        var count = _mergeBackup(received);
                        _status($"انتقال Wi-Fi Direct کامل شد؛ {count} رکورد جدید ادغام شد.");
                    }
                    else _status("فایل دریافت شد اما به درخواست شما ادغام نشد.");
                }
                finally { try { File.Delete(received); } catch { } }
            }
            else if (command == "RECEIVE")
            {
                await SendBackupAsync(writer, reader);
                _status("ارسال بکاپ از رایانه به گوشی کامل شد.");
            }
            else throw new InvalidDataException("فرمان انتقال گوشی معتبر نیست.");
        }
        catch (Exception ex)
        {
            _status("انتقال Wi-Fi Direct ناموفق بود: " + ex.Message);
        }
    }

    private async Task<string> ReceiveBackupAsync(DataReader reader, DataWriter writer)
    {
        var magic = await ReadJavaUtfAsync(reader);
        if (magic != "QCBANKP2P1") throw new InvalidDataException("شناسه پروتکل بکاپ معتبر نیست.");
        var fileName = Path.GetFileName(await ReadJavaUtfAsync(reader));
        await EnsureBufferedAsync(reader, 8);
        var size = reader.ReadInt64();
        var expectedHash = await ReadJavaUtfAsync(reader);
        if (size <= 0 || size > MaxBackupBytes) throw new InvalidDataException("اندازه بکاپ خارج از محدوده مجاز است.");
        var safeName = string.IsNullOrWhiteSpace(fileName) ? "QC-BANK-Received.qcbak" : fileName;
        var destination = Path.Combine(Path.GetTempPath(), "QC-BANK-WiFiDirect-" + Guid.NewGuid().ToString("N") + "-" + safeName);
        try
        {
            using var hash = IncrementalHash.CreateHash(HashAlgorithmName.SHA256);
            await using (var output = new FileStream(destination, FileMode.CreateNew, FileAccess.Write, FileShare.None, 65536, true))
            {
                long remaining = size;
                var buffer = new byte[65536];
                while (remaining > 0)
                {
                    var request = (uint)Math.Min(buffer.Length, remaining);
                    var loaded = await reader.LoadAsync(request);
                    if (loaded == 0) throw new EndOfStreamException("فایل دریافتی ناقص است.");
                    var count = (int)Math.Min(loaded, remaining);
                    var chunk = new byte[count];
                    reader.ReadBytes(chunk);
                    System.System.Buffer.BlockCopy(chunk, 0, buffer, 0, count);
                    await output.WriteAsync(buffer.AsMemory(0, count));
                    hash.AppendData(buffer, 0, count);
                    remaining -= count;
                }
                await output.FlushAsync();
            }
            var actualHash = Convert.ToHexString(hash.GetHashAndReset()).ToLowerInvariant();
            if (!actualHash.Equals(expectedHash, StringComparison.OrdinalIgnoreCase))
                throw new InvalidDataException("هش فایل دریافتی تطبیق ندارد.");
            await WriteJavaUtfAsync(writer, "OK");
            return destination;
        }
        catch
        {
            try { File.Delete(destination); } catch { }
            throw;
        }
    }

    private async Task SendBackupAsync(DataWriter writer, DataReader reader)
    {
        var backup = _exportBackup();
        try
        {
            var info = new FileInfo(backup);
            await WriteJavaUtfAsync(writer, "QCBANKP2P1");
            await WriteJavaUtfAsync(writer, info.Name);
            writer.WriteInt64(info.Length);
            await WriteJavaUtfAsync(writer, await HashFileAsync(backup));
            await writer.StoreAsync();
            using var input = new FileStream(backup, FileMode.Open, FileAccess.Read, FileShare.Read, 65536, true);
            var buffer = new byte[65536];
            int count;
            while ((count = await input.ReadAsync(buffer)) > 0)
            {
                var chunk = new byte[count];
                System.Buffer.BlockCopy(buffer, 0, chunk, 0, count);
                writer.WriteBytes(chunk);
                await writer.StoreAsync();
            }
            await writer.FlushAsync();
            var ack = await ReadJavaUtfAsync(reader);
            if (ack != "OK") throw new IOException("تأیید دریافت بکاپ از گوشی دریافت نشد.");
        }
        finally { try { File.Delete(backup); } catch { } }
    }

    private static async Task<string> HashFileAsync(string path)
    {
        await using var stream = File.OpenRead(path);
        using var sha = SHA256.Create();
        var hash = await sha.ComputeHashAsync(stream);
        return Convert.ToHexString(hash).ToLowerInvariant();
    }

    private static async Task EnsureBufferedAsync(DataReader reader, uint required)
    {
        while (reader.UnconsumedBufferLength < required)
        {
            var missing = required - reader.UnconsumedBufferLength;
            var loaded = await reader.LoadAsync(missing);
            if (loaded == 0) throw new EndOfStreamException("داده انتقال ناقص است.");
        }
    }

    private static async Task<string> ReadJavaUtfAsync(DataReader reader)
    {
        await EnsureBufferedAsync(reader, 2);
        var length = reader.ReadUInt16();
        if (length > 4096) throw new InvalidDataException("طول متن پروتکل نامعتبر است.");
        if (length > 0) await EnsureBufferedAsync(reader, length);
        var bytes = new byte[length];
        reader.ReadBytes(bytes);
        return System.Text.Encoding.UTF8.GetString(bytes);
    }

    private static async Task WriteJavaUtfAsync(DataWriter writer, string value)
    {
        var bytes = System.Text.Encoding.UTF8.GetBytes(value);
        if (bytes.Length > ushort.MaxValue) throw new InvalidDataException("متن پروتکل بیش از حد طولانی است.");
        writer.WriteUInt16((ushort)bytes.Length);
        writer.WriteBytes(bytes);
        await writer.StoreAsync();
    }

    public void Stop()
    {
        if (_publisher is not null)
        {
            _publisher.StatusChanged -= OnPublisherStatusChanged;
            _publisher.Stop();
            _publisher = null;
        }
        if (_listener is not null)
        {
            _listener.ConnectionRequested -= OnConnectionRequested;
            _listener = null;
        }
        if (_socketListener is not null)
        {
            _socketListener.ConnectionReceived -= OnSocketConnectionReceived;
            _socketListener.Dispose();
            _socketListener = null;
        }
        if (_device is not null)
        {
            _device.ConnectionStatusChanged -= OnConnectionStatusChanged;
            _device.Dispose();
            _device = null;
        }
        _status("حالت Wi-Fi Direct متوقف شد.");
    }

    public void Dispose()
    {
        if (_disposed) return;
        Stop();
        _disposed = true;
    }
}
