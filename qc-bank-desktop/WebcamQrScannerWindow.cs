using System.Runtime.InteropServices;
using System.Windows;
using System.Windows.Controls;
using System.Windows.Media;
using System.Windows.Media.Imaging;
using System.Windows.Threading;
using OpenCvSharp;
using ZXing;
using ZXing.Common;

namespace QcBank.Desktop;

/// <summary>Live webcam QR receiver for offline QC BANK backup transfers.</summary>
public sealed class WebcamQrScannerWindow : System.Windows.Window
{
    private readonly System.Windows.Controls.Image _preview = new() { Stretch = Stretch.Uniform, Width = 640, Height = 420 };
    private readonly TextBlock _status = new() { Text = "در حال آماده‌سازی دوربین…", Margin = new Thickness(8), FontSize = 15, TextWrapping = TextWrapping.Wrap };
    private readonly System.Windows.Controls.ComboBox _cameraPicker = new() { MinWidth = 220, Margin = new Thickness(8), Padding = new Thickness(6) };
    private readonly List<int> _cameraIndexes = new();
    private bool _initializingCameras;
    private readonly DispatcherTimer _timer = new() { Interval = TimeSpan.FromMilliseconds(120) };
    private VideoCapture? _camera;
    private readonly Mat _frame = new();
    private readonly Mat _bgra = new();
    private readonly ZXing.QrCode.QRCodeReader _qrReader = new();
    private readonly Dictionary<int, string> _received = new();
    private string? _transferId;
    private int _expectedCount;
    private string? _expectedHash;

    public event Action<IReadOnlyCollection<string>>? Completed;

    public WebcamQrScannerWindow()
    {
        Title = "دریافت بکاپ با دوربین ویندوز";
        Width = 720;
        Height = 590;
        MinWidth = 680;
        MinHeight = 540;
        WindowStartupLocation = WindowStartupLocation.CenterOwner;
        Background = new SolidColorBrush(System.Windows.Media.Color.FromRgb(11, 18, 32));
        Foreground = System.Windows.Media.Brushes.White;
        FlowDirection = System.Windows.FlowDirection.RightToLeft;

        var instructions = new TextBlock
        {
            Text = "QR گوشی را مقابل وب‌کم قرار بده. هر قطعه پس از شناسایی ثبت می‌شود؛ برای قطعات بعدی QR بعدی گوشی را نمایش بده.",
            TextWrapping = TextWrapping.Wrap,
            Margin = new Thickness(10),
            FontSize = 14
        };
        var close = new System.Windows.Controls.Button { Content = "بستن", Width = 110, Margin = new Thickness(8), Padding = new Thickness(8) };
        close.Click += (_, _) => Close();
        var panel = new StackPanel { Margin = new Thickness(12) };
        panel.Children.Add(instructions);
        var cameraRow = new StackPanel { Orientation = System.Windows.Controls.Orientation.Horizontal, Margin = new Thickness(6) };
        cameraRow.Children.Add(new TextBlock { Text = "انتخاب دوربین:", VerticalAlignment = VerticalAlignment.Center, Margin = new Thickness(4) });
        cameraRow.Children.Add(_cameraPicker);
        panel.Children.Add(cameraRow);
        panel.Children.Add(_preview);
        panel.Children.Add(_status);
        panel.Children.Add(close);
        Content = panel;

        _timer.Tick += (_, _) => ReadCameraFrame();
        _cameraPicker.SelectionChanged += (_, _) =>
        {
            if (!_initializingCameras && IsLoaded) StartCamera();
        };
        Loaded += (_, _) => { EnumerateCameras(); StartCamera(); };
        Closed += (_, _) => { StopCamera(); _frame.Dispose(); _bgra.Dispose(); };
    }

    private void EnumerateCameras()
    {
        _initializingCameras = true;
        _cameraPicker.Items.Clear();
        _cameraIndexes.Clear();
        try
        {
            for (var index = 0; index < 8; index++)
            {
                using var probe = new VideoCapture(index, VideoCaptureAPIs.DSHOW);
                if (!probe.IsOpened()) continue;
                _cameraIndexes.Add(index);
                _cameraPicker.Items.Add($"دوربین {index + 1}");
            }
            if (_cameraIndexes.Count == 0)
            {
                for (var index = 0; index < 8; index++)
                {
                    using var probe = new VideoCapture(index, VideoCaptureAPIs.ANY);
                    if (!probe.IsOpened()) continue;
                    _cameraIndexes.Add(index);
                    _cameraPicker.Items.Add($"دوربین {index + 1}");
                }
            }
            if (_cameraPicker.Items.Count > 0) _cameraPicker.SelectedIndex = 0;
            else _status.Text = "هیچ وب‌کمی پیدا نشد؛ اتصال و مجوز دوربین ویندوز را بررسی کن.";
        }
        catch (Exception ex)
        {
            _status.Text = "شناسایی دوربین‌ها ناموفق بود: " + ex.Message;
        }
        finally { _initializingCameras = false; }
    }

    private void StartCamera()
    {
        StopCamera();
        try
        {
            if (_cameraIndexes.Count == 0)
                throw new InvalidOperationException("وب‌کم پیدا نشد یا مجوز دسترسی به دوربین صادر نشده است.");
            var selected = _cameraPicker.SelectedIndex >= 0 ? _cameraPicker.SelectedIndex : 0;
            var cameraIndex = _cameraIndexes[Math.Clamp(selected, 0, _cameraIndexes.Count - 1)];
            _camera = new VideoCapture(cameraIndex, VideoCaptureAPIs.DSHOW);
            if (!_camera.IsOpened())
            {
                _camera.Dispose();
                _camera = new VideoCapture(cameraIndex, VideoCaptureAPIs.ANY);
            }
            if (!_camera.IsOpened())
                throw new InvalidOperationException("دوربین انتخاب‌شده در دسترس نیست یا توسط برنامه دیگری استفاده می‌شود.");

            _camera.Set(VideoCaptureProperties.FrameWidth, 1280);
            _camera.Set(VideoCaptureProperties.FrameHeight, 720);
            _status.Text = $"دوربین {selected + 1} فعال است؛ QR را مقابل دوربین نگه دار. {_received.Count} قطعه دریافت شده.";
            _timer.Start();
        }
        catch (Exception ex)
        {
            _status.Text = "راه‌اندازی دوربین ناموفق بود: " + ex.Message;
            StopCamera();
        }
    }

    private void ReadCameraFrame()
    {
        try
        {
            if (_camera is null || !_camera.IsOpened()) return;
            if (!_camera.Read(_frame) || _frame.Empty()) return;

            Cv2.CvtColor(_frame, _bgra, ColorConversionCodes.BGR2BGRA);
            var width = _bgra.Width;
            var height = _bgra.Height;
            var stride = checked(width * 4);
            var pixels = new byte[checked(stride * height)];
            Marshal.Copy(_bgra.Data, pixels, 0, pixels.Length);
            var bitmap = BitmapSource.Create(width, height, 96, 96, PixelFormats.Bgra32, null, pixels, stride);
            bitmap.Freeze();
            _preview.Source = bitmap;

            var source = new RGBLuminanceSource(pixels, width, height, RGBLuminanceSource.BitmapFormat.BGRA32);
            var hints = new Dictionary<DecodeHintType, object> { [DecodeHintType.TRY_HARDER] = true };
            var result = _qrReader.decode(new BinaryBitmap(new HybridBinarizer(source)), hints);
            if (result?.Text is not { } payload || !payload.StartsWith("QCBANKQR1|", StringComparison.Ordinal)) return;
            RegisterPayload(payload);
        }
        catch (ZXing.ReaderException)
        {
            // No QR in this frame; keep scanning.
        }
        catch (InvalidDataException ex)
        {
            _status.Text = ex.Message;
        }
        catch (Exception ex)
        {
            _status.Text = "خطا هنگام خواندن دوربین: " + ex.Message;
        }
    }

    private void RegisterPayload(string payload)
    {
        var part = QrBackupProtocol.Parse(payload);
        if (_transferId is null)
        {
            _transferId = part.TransferId;
            _expectedCount = part.Count;
            _expectedHash = part.Sha256;
        }
        else if (_transferId != part.TransferId || _expectedCount != part.Count || _expectedHash != part.Sha256)
        {
            _status.Text = "این QR متعلق به انتقال دیگری است؛ قطعات انتقال فعلی را ادامه بده.";
            return;
        }

        if (_received.TryAdd(part.Index, payload))
        {
            _status.Text = $"دریافت شد: {_received.Count} از {_expectedCount} قطعه. حالا QR بعدی را مقابل دوربین بگیر.";
        }
        else
        {
            _status.Text = $"این قطعه قبلاً دریافت شده است: {_received.Count} از {_expectedCount}.";
            return;
        }

        if (_received.Count != _expectedCount) return;
        try
        {
            _ = QrBackupProtocol.Assemble(_received.Values);
            _timer.Stop();
            StopCamera();
            _status.Text = "تمام قطعات دریافت و صحت فایل تأیید شد؛ پنجره تأیید ادغام باز می‌شود.";
            Completed?.Invoke(_received.Values.ToArray());
            DialogResult = true;
            Close();
        }
        catch (Exception ex)
        {
            _status.Text = "اعتبارسنجی انتقال ناموفق بود: " + ex.Message;
        }
    }

    private void StopCamera()
    {
        _timer.Stop();
        try { _camera?.Release(); } catch { }
        try { _camera?.Dispose(); } catch { }
        _camera = null;
    }
}
