using System.Net;
using System.Net.Sockets;
using System.Security.Cryptography;
using System.Text;

namespace QcBank.Desktop;

public sealed class SyncServer : IDisposable
{
    private readonly DatabaseService _db;
    private TcpListener? _listener;
    private CancellationTokenSource? _stop;
    public string Token { get; private set; } = "";
    public int Port { get; } = 48761;
    private DateTimeOffset _tokenExpiresAt;
    private static readonly TimeSpan PairingCodeLifetime = TimeSpan.FromMinutes(10);
    public event Action<string>? Status;

    public SyncServer(DatabaseService db) => _db = db;

    public void Start()
    {
        if (_listener is not null) return;
        Token = RandomNumberGenerator.GetInt32(0, 10000).ToString("D4");
        _tokenExpiresAt = DateTimeOffset.UtcNow.Add(PairingCodeLifetime);
        _listener = new TcpListener(IPAddress.Any, Port);
        _listener.Start();
        _stop = new CancellationTokenSource();
        _ = Task.Run(() => ListenAsync(_stop.Token));
        Status?.Invoke("سرویس همگام‌سازی فعال شد؛ کد اتصال تا ۱۰ دقیقه معتبر است.");
    }

    private async Task ListenAsync(CancellationToken token)
    {
        while (!token.IsCancellationRequested && _listener is not null)
        {
            try
            {
                var client = await _listener.AcceptTcpClientAsync(token);
                _ = Task.Run(() => HandleAsync(client, token), token);
            }
            catch (OperationCanceledException) { break; }
            catch (ObjectDisposedException) { break; }
            catch (Exception ex) { Status?.Invoke("خطای شبکه: " + ex.Message); }
        }
    }

    private async Task HandleAsync(TcpClient client, CancellationToken token)
    {
        using (client)
        {
            try
            {
                client.ReceiveTimeout = 60000; client.SendTimeout = 60000;
                await using var stream = client.GetStream();
                var headerBytes = new List<byte>(1024);
                var one = new byte[1];
                while (headerBytes.Count < 16384)
                {
                    var n = await stream.ReadAsync(one, token);
                    if (n == 0) return;
                    headerBytes.Add(one[0]);
                    var count = headerBytes.Count;
                    if (count >= 4 && headerBytes[count-4] == 13 && headerBytes[count-3] == 10 && headerBytes[count-2] == 13 && headerBytes[count-1] == 10) break;
                }
                if (headerBytes.Count >= 16384) { await Respond(stream, 431, "Headers too large"); return; }
                var header = Encoding.ASCII.GetString(headerBytes.ToArray());
                var lines = header.Split("\r\n", StringSplitOptions.RemoveEmptyEntries);
                if (lines.Length == 0) { await Respond(stream, 400, "Bad request"); return; }
                var parts = lines[0].Split(' ');
                if (parts.Length < 2) { await Respond(stream, 400, "Bad request"); return; }
                var method = parts[0].ToUpperInvariant(); var path = parts[1].Split('?')[0];
                var headers = new Dictionary<string,string>(StringComparer.OrdinalIgnoreCase);
                foreach (var line in lines.Skip(1))
                {
                    var ix = line.IndexOf(':');
                    if (ix > 0) headers[line[..ix].Trim()] = line[(ix+1)..].Trim();
                }
                var authorization = headers.TryGetValue("Authorization", out var a) ? a : "";
                var suppliedCode = authorization.StartsWith("Bearer ", StringComparison.OrdinalIgnoreCase)
                    ? NormalizeDigits(authorization[7..].Trim())
                    : "";
                if (DateTimeOffset.UtcNow >= _tokenExpiresAt || string.IsNullOrEmpty(Token))
                {
                    await Respond(stream, 401, "PAIRING_CODE_EXPIRED: کد اتصال منقضی شده است؛ در رایانه همگام‌سازی را متوقف و دوباره شروع کن.");
                    return;
                }
                var expected = Encoding.UTF8.GetBytes(Token);
                var supplied = Encoding.UTF8.GetBytes(suppliedCode);
                if (suppliedCode.Length != 4 || !suppliedCode.All(char.IsAsciiDigit) ||
                    !CryptographicOperations.FixedTimeEquals(expected, supplied))
                {
                    await Respond(stream, 401, "PAIRING_CODE_INVALID: کد اتصال نادرست است؛ کد چهاررقمی نمایش‌داده‌شده در رایانه را وارد کن.");
                    return;
                }

                if (method == "GET" && path == "/health")
                {
                    await Respond(stream, 200, "QC-BANK-SYNC/1"); return;
                }
                if (method == "GET" && path == "/backup")
                {
                    var file = _db.ExportBackup();
                    try
                    {
                        var length = new FileInfo(file).Length;
                        await WriteHeader(stream, 200, "application/zip", length, "attachment; filename=QC-BANK.qcbak");
                        await using var input = File.OpenRead(file);
                        await input.CopyToAsync(stream, token);
                    }
                    finally { try { File.Delete(file); } catch { } }
                    return;
                }
                if (method == "POST" && path == "/sync")
                {
                    if (!headers.TryGetValue("Content-Length", out var lengthText) || !long.TryParse(lengthText, out var length) || length < 1 || length > 500_000_000)
                    { await Respond(stream, 411, "Content-Length required or too large"); return; }
                    var file = Path.Combine(Path.GetTempPath(), "qc-bank-sync-" + Guid.NewGuid().ToString("N") + ".qcbak");
                    try
                    {
                        await using (var output = File.Create(file))
                        {
                            var buffer = new byte[16384]; long remaining = length;
                            while (remaining > 0)
                            {
                                var read = await stream.ReadAsync(buffer.AsMemory(0, (int)Math.Min(buffer.Length, remaining)), token);
                                if (read == 0) throw new EndOfStreamException("Upload ended early");
                                await output.WriteAsync(buffer.AsMemory(0, read), token); remaining -= read;
                            }
                        }
                        var count = _db.MergeBackup(file);
                        await Respond(stream, 200, $"OK:{count}");
                        Status?.Invoke($"همگام‌سازی انجام شد؛ {count} رکورد جدید دریافت شد.");
                    }
                    finally { try { File.Delete(file); } catch { } }
                    return;
                }
                await Respond(stream, 404, "Not found");
            }
            catch (Exception ex)
            {
                Status?.Invoke("خطای همگام‌سازی: " + ex.Message);
                try { await Respond(client.GetStream(), 500, "ERROR:" + ex.Message); } catch { }
            }
        }
    }

    private static string NormalizeDigits(string value)
    {
        var result = new StringBuilder(value.Length);
        foreach (var ch in value)
        {
            if (ch is >= '\\u06F0' and <= '\\u06F9') result.Append((char)('0' + ch - '\\u06F0'));
            else if (ch is >= '\\u0660' and <= '\\u0669') result.Append((char)('0' + ch - '\\u0660'));
            else result.Append(ch);
        }
        return result.ToString();
    }

    private static async Task Respond(NetworkStream stream, int status, string body)
    {
        var bytes = Encoding.UTF8.GetBytes(body);
        await WriteHeader(stream, status, "text/plain; charset=utf-8", bytes.Length);
        await stream.WriteAsync(bytes);
    }

    private static async Task WriteHeader(NetworkStream stream, int status, string contentType, long length, string? disposition = null)
    {
        var reason = status switch { 200 => "OK", 400 => "Bad Request", 401 => "Unauthorized", 404 => "Not Found", 411 => "Length Required", 431 => "Request Header Fields Too Large", _ => "Internal Server Error" };
        var header = new StringBuilder().Append($"HTTP/1.1 {status} {reason}\r\n")
            .Append($"Content-Type: {contentType}\r\nContent-Length: {length}\r\nConnection: close\r\n");
        if (disposition is not null) header.Append($"Content-Disposition: {disposition}\r\n");
        header.Append("\r\n");
        var bytes = Encoding.ASCII.GetBytes(header.ToString());
        await stream.WriteAsync(bytes);
    }

    public void Dispose()
    {
        try { _stop?.Cancel(); _listener?.Stop(); } catch { }
        _listener = null;
        Token = "";
        _tokenExpiresAt = DateTimeOffset.MinValue;
    }
}
