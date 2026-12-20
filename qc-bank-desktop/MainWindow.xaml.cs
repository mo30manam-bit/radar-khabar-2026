using Microsoft.Win32;
using System.Diagnostics;
using System.Net;
using System.Net.Sockets;
using System.Net.NetworkInformation;
using System.Windows;
using System.Windows.Controls;
using System.Windows.Media;
using System.Windows.Media.Imaging;
using ZXing;
using ZXing.Common;
using Forms = System.Windows.Forms;
using Drawing = System.Drawing;
using Application = System.Windows.Application;
using MessageBox = System.Windows.MessageBox;
using OpenFileDialog = Microsoft.Win32.OpenFileDialog;
using SaveFileDialog = Microsoft.Win32.SaveFileDialog;

namespace QcBank.Desktop;

public partial class MainWindow : Window
{
    private readonly DatabaseService _db = new();
    private readonly DesktopFeatureService _features = new();
    private SyncServer? _sync;
    private PeerDiscoveryBeacon? _peerDiscovery;
    private WifiDirectTransferService? _wifiDirectTransfer;
    private long _selectedId = -1;
    private string _folder = "";
    private readonly System.Windows.Threading.DispatcherTimer _backupTimer = new() { Interval = TimeSpan.FromHours(6) };
    private Forms.NotifyIcon? _trayIcon;
    private bool _allowExit;
    private BitmapSource? _previewBitmap;

    public MainWindow()
    {
        InitializeComponent();
        InitializeTrayIcon();
        Closing += (_, e) =>
        {
            if (_allowExit) return;
            e.Cancel = true;
            Hide();
            _trayIcon?.ShowBalloonTip(1800, "QC BANK", "برنامه در کنار ساعت ویندوز فعال است.", Forms.ToolTipIcon.Info);
        };
        _features.EnsureHistory();
        EnsureAutomaticBackup();
        _backupTimer.Tick += (_, _) => EnsureAutomaticBackup();
        _backupTimer.Start();
        Loaded += async (_, _) => await AutoCheckUpdatesAsync();
        LoadFolders();
        LoadRecords();
    }

    private void InitializeTrayIcon()
    {
        try
        {
            Drawing.Icon icon;
            var resource = Application.GetResourceStream(new Uri("app.ico", UriKind.Relative));
            if (resource is not null)
            {
                using (resource.Stream) icon = new Drawing.Icon(resource.Stream);
            }
            else icon = Drawing.SystemIcons.Application;

            _trayIcon = new Forms.NotifyIcon
            {
                Icon = icon,
                Text = "QC BANK",
                Visible = true
            };
            var menu = new Forms.ContextMenuStrip();
            menu.Items.Add("باز کردن QC BANK", null, (_, _) => RestoreFromTray());
            menu.Items.Add("خروج کامل", null, (_, _) =>
            {
                _allowExit = true;
                if (_trayIcon is not null) _trayIcon.Visible = false;
                Close();
            });
            _trayIcon.ContextMenuStrip = menu;
            _trayIcon.DoubleClick += (_, _) => RestoreFromTray();
        }
        catch (Exception ex)
        {
            StatusText.Text = "آیکون System Tray فعال نشد: " + ex.Message;
        }
    }

    private void HardwareCatalog_Click(object sender, RoutedEventArgs e)
    {
        _db.EnsureHardwareCatalogDefaults();
        new HardwareCatalogWindow(_db) { Owner = this }.ShowDialog();
    }

    private void BluetoothTransfer_Click(object sender, RoutedEventArgs e)
    {
        try
        {
            Process.Start(new ProcessStartInfo { FileName = "fsquirt.exe", UseShellExecute = true });
            StatusText.Text = "پنجره انتقال بلوتوث ویندوز باز شد؛ دستگاه مقابل را انتخاب کن.";
            MessageBox.Show(
                "انتقال مستقیم بلوتوث ویندوز باز شد.\n\n" +
                "برای ارسال بکاپ QC BANK، گزینه Send files را انتخاب کن و فایل .qcbak را بفرست.\n" +
                "برای دریافت بکاپ از گوشی، گزینه Receive files را انتخاب کن. پس از دریافت، از دکمه «ادغام فایل پشتیبان» استفاده کن.\n\n" +
                "این مسیر از Wi-Fi، هات‌اسپات و IP استفاده نمی‌کند. ممکن است لازم باشد ابتدا گوشی و رایانه را در تنظیمات Bluetooth ویندوز Pair کنی.",
                "انتقال مستقیم با بلوتوث", MessageBoxButton.OK, MessageBoxImage.Information);
        }
        catch (Exception ex)
        {
            MessageBox.Show("باز کردن انتقال بلوتوث ویندوز ناموفق بود: " + ex.Message);
        }
    }

    private void WifiDirectTransfer_Click(object sender, RoutedEventArgs e)
    {
        try
        {
            if (_wifiDirectTransfer?.IsRunning == true)
            {
                _wifiDirectTransfer.Stop();
                return;
            }

            _wifiDirectTransfer ??= new WifiDirectTransferService(
                () => Dispatcher.Invoke(() => _db.ExportBackup()),
                path => Dispatcher.Invoke(() => _db.MergeBackup(path)),
                message => Dispatcher.Invoke(() =>
                    MessageBox.Show(message, "تأیید دریافت Wi-Fi Direct", MessageBoxButton.YesNo, MessageBoxImage.Question) == MessageBoxResult.Yes),
                message => Dispatcher.BeginInvoke(new Action(() => StatusText.Text = message)));

            _wifiDirectTransfer.Start();
            MessageBox.Show(
                "حالت Wi-Fi Direct فعال شد. حالا در QC BANK گوشی گزینه «انتقال مستقیم با Wi-Fi Direct» را بزن و رایانه را انتخاب کن.\n\nمودم، اینترنت، هات‌اسپات یا وارد کردن IP لازم نیست. برای توقف، همین دکمه را دوباره بزن.",
                "QC BANK · Wi-Fi Direct", MessageBoxButton.OK, MessageBoxImage.Information);
        }
        catch (Exception ex)
        {
            MessageBox.Show("فعال‌سازی Wi-Fi Direct ناموفق بود: " + ex.Message,
                "QC BANK", MessageBoxButton.OK, MessageBoxImage.Warning);
        }
    }

    private void RestoreFromTray()
    {
        Show();
        if (WindowState == WindowState.Minimized) WindowState = WindowState.Normal;
        Activate();
    }

    private void LoadFolders()
    {
        var selected = _folder;
        FoldersList.ItemsSource = _db.GetFolders();
        FoldersList.SelectedItem = FoldersList.Items.Cast<FolderEntry>().FirstOrDefault(x => x.Path == selected)
                                   ?? FoldersList.Items.Cast<FolderEntry>().First();
    }

    private void LoadRecords()
    {
        RecordsGrid.ItemsSource = _db.GetRecords(_folder, SearchBox?.Text ?? "");
        FolderTitle.Text = string.IsNullOrEmpty(_folder) ? "همه کدها" : _folder;
    }

    private void FoldersList_SelectionChanged(object sender, SelectionChangedEventArgs e)
    {
        if (FoldersList.SelectedItem is not FolderEntry entry) return;
        _folder = entry.Path;
        LoadRecords();
    }

    private void SearchBox_TextChanged(object sender, TextChangedEventArgs e) => LoadRecords();

    private void RecordsGrid_SelectionChanged(object sender, SelectionChangedEventArgs e)
    {
        if (RecordsGrid.SelectedItem is not QrRecord row) return;
        _selectedId = row.Id;
        NameBox.Text = row.Name; ValueBox.Text = row.Value; RecordFolderBox.Text = row.Folder;
        DescriptionBox.Text = row.Description; MarkedBox.IsChecked = row.Marked;
        foreach (ComboBoxItem item in FormatBox.Items)
            if ((string)item.Content == row.Format) { FormatBox.SelectedItem = item; break; }
        EditorStatus.Text = $"شناسه رکورد: {row.Id}";
        GenerateCodePreview();
    }


    private void ValueBox_TextChanged(object sender, TextChangedEventArgs e) => GenerateCodePreview();
    private void FormatBox_SelectionChanged(object sender, SelectionChangedEventArgs e) => GenerateCodePreview();
    private void ZoomSlider_ValueChanged(object sender, RoutedPropertyChangedEventArgs<double> e)
    {
        if (PreviewScale is not null) { PreviewScale.ScaleX = e.NewValue; PreviewScale.ScaleY = e.NewValue; }
    }

    private void GenerateCodePreview()
    {
        if (CodePreview is null || ValueBox is null || FormatBox is null) return;
        var value = ValueBox.Text?.Trim() ?? "";
        if (value.Length == 0) { _previewBitmap = null; CodePreview.Source = null; return; }
        try
        {
            var formatText = (FormatBox.SelectedItem as ComboBoxItem)?.Content?.ToString() ?? "QR_CODE";
            var format = (BarcodeFormat)Enum.Parse(typeof(BarcodeFormat), formatText, true);
            int width = format is BarcodeFormat.QR_CODE or BarcodeFormat.DATA_MATRIX or BarcodeFormat.AZTEC ? 420 : 640;
            int height = format is BarcodeFormat.QR_CODE or BarcodeFormat.DATA_MATRIX or BarcodeFormat.AZTEC ? 420 : 220;
            var hints = new Dictionary<EncodeHintType, object> { [EncodeHintType.CHARACTER_SET] = "UTF-8", [EncodeHintType.MARGIN] = 2 };
            var matrix = new MultiFormatWriter().encode(value, format, width, height, hints);
            var pixels = new byte[width * height * 4];
            for (int y = 0; y < height; y++)
                for (int x = 0; x < width; x++)
                {
                    byte shade = matrix[x, y] ? (byte)0 : (byte)255;
                    int i = (y * width + x) * 4;
                    pixels[i] = shade; pixels[i + 1] = shade; pixels[i + 2] = shade; pixels[i + 3] = 255;
                }
            var bitmap = new WriteableBitmap(width, height, 96, 96, PixelFormats.Bgra32, null);
            bitmap.WritePixels(new Int32Rect(0, 0, width, height), pixels, width * 4, 0);
            bitmap.Freeze();
            _previewBitmap = bitmap; CodePreview.Source = bitmap;
            EditorStatus.Text = "پیش‌نمایش تصویری آماده است.";
        }
        catch (Exception ex)
        {
            _previewBitmap = null; CodePreview.Source = null;
            EditorStatus.Text = "ساخت تصویر با قالب انتخاب‌شده ممکن نیست: " + ex.Message;
        }
    }

    private void SaveCodeImage_Click(object sender, RoutedEventArgs e)
    {
        GenerateCodePreview();
        if (_previewBitmap is null) { MessageBox.Show("ابتدا محتوای معتبر و قالب کد را وارد کن."); return; }
        var dialog = new SaveFileDialog { Filter = "PNG Image (*.png)|*.png", FileName = "QC-BANK-Code.png" };
        if (dialog.ShowDialog() != true) return;
        try
        {
            var encoder = new PngBitmapEncoder(); encoder.Frames.Add(BitmapFrame.Create(_previewBitmap));
            using var stream = File.Create(dialog.FileName); encoder.Save(stream);
            StatusText.Text = "تصویر کد با موفقیت ذخیره شد.";
        }
        catch (Exception ex) { MessageBox.Show("ذخیره تصویر ناموفق بود: " + ex.Message); }
    }

    private void Save_Click(object sender, RoutedEventArgs e)
    {
        if (string.IsNullOrWhiteSpace(NameBox.Text) || string.IsNullOrWhiteSpace(ValueBox.Text))
        { MessageBox.Show("عنوان و محتوای کد الزامی است."); return; }
        var format = (FormatBox.SelectedItem as ComboBoxItem)?.Content?.ToString() ?? "QR_CODE";
        var value = ValueBox.Text.Trim();
        var folder = RecordFolderBox.Text.Trim().Trim('/');
        var id = _selectedId;

        if (id <= 0)
        {
            var duplicates = _db.FindDuplicates(value, format);
            if (duplicates.Count > 0)
            {
                var locations = string.Join("\n", duplicates.Take(12).Select(x =>
                    $"• {x.Name}  —  {(string.IsNullOrWhiteSpace(x.Folder) ? "ریشه" : x.Folder)}"));
                var more = duplicates.Count > 12 ? $"\nو {duplicates.Count - 12} مورد دیگر…" : "";
                var answer = MessageBox.Show(
                    $"این کد با همین محتوا و قالب در {duplicates.Count} رکورد دیگر پیدا شد:\n\n{locations}{more}\n\n" +
                    $"Yes: رکورد موجود «{duplicates[0].Name}» به‌روزرسانی و به پوشه «{(string.IsNullOrWhiteSpace(folder) ? "ریشه" : folder)}» منتقل شود.\n" +
                    "No: یک رکورد جداگانه نگه دار.\nCancel: انصراف.",
                    "کد تکراری در پوشه‌های دیگر", MessageBoxButton.YesNoCancel, MessageBoxImage.Warning);
                if (answer == MessageBoxResult.Cancel) return;
                if (answer == MessageBoxResult.Yes) id = duplicates[0].Id;
            }
        }

        _db.Save(new QrRecord { Id = id, Name = NameBox.Text.Trim(), Value = value,
            Folder = folder, Description = DescriptionBox.Text.Trim(),
            Format = format, Marked = MarkedBox.IsChecked == true });
        _selectedId = id;
        LoadFolders(); LoadRecords();
        StatusText.Text = id > 0 ? "رکورد ذخیره شد؛ شناسه و تصویر قبلی حفظ شدند." : "رکورد ذخیره شد.";
    }

    private void Clear_Click(object sender, RoutedEventArgs e)
    {
        _selectedId = -1; NameBox.Clear(); ValueBox.Clear(); DescriptionBox.Clear();
        RecordFolderBox.Text = _folder; MarkedBox.IsChecked = false; FormatBox.SelectedIndex = 0;
        RecordsGrid.SelectedItem = null; EditorStatus.Text = "رکورد جدید";
    }

    private void Delete_Click(object sender, RoutedEventArgs e)
    {
        if (_selectedId <= 0) return;
        if (MessageBox.Show("این رکورد حذف شود؟", "تأیید حذف", MessageBoxButton.YesNo, MessageBoxImage.Warning) != MessageBoxResult.Yes) return;
        _db.Delete(_selectedId); Clear_Click(sender, e); LoadRecords(); StatusText.Text = "رکورد حذف شد.";
    }


    private void RenameFolder_Click(object sender, RoutedEventArgs e)
    {
        if (FoldersList.SelectedItem is not FolderEntry entry || string.IsNullOrWhiteSpace(entry.Path))
        { MessageBox.Show("ابتدا یک پوشه غیرریشه انتخاب کن."); return; }
        var dialog = new TextPromptWindow("تغییر نام پوشه", "نام یا مسیر جدید پوشه");
        if (dialog.ShowDialog() != true || string.IsNullOrWhiteSpace(dialog.Value)) return;
        try
        {
            _features.RenameFolder(entry.Path, dialog.Value);
            _folder = dialog.Value.Trim().Trim('/');
            LoadFolders(); LoadRecords();
            StatusText.Text = "نام پوشه و زیرپوشه‌ها تغییر کرد.";
        }
        catch (Exception ex) { MessageBox.Show("تغییر نام انجام نشد: " + ex.Message); }
    }

    private void DeleteFolder_Click(object sender, RoutedEventArgs e)
    {
        if (FoldersList.SelectedItem is not FolderEntry entry || string.IsNullOrWhiteSpace(entry.Path))
        { MessageBox.Show("ابتدا یک پوشه غیرریشه انتخاب کن."); return; }
        if (MessageBox.Show("فقط پوشه خالی حذف می‌شود. ادامه می‌دهی؟", "حذف پوشه", MessageBoxButton.YesNo, MessageBoxImage.Warning) != MessageBoxResult.Yes) return;
        if (!_features.DeleteEmptyFolder(entry.Path))
        { MessageBox.Show("پوشه خالی نیست یا زیرپوشه دارد. برای جلوگیری از حذف اطلاعات، حذف انجام نشد."); return; }
        _folder = ""; LoadFolders(); LoadRecords(); StatusText.Text = "پوشه خالی حذف شد.";
    }

    private void History_Click(object sender, RoutedEventArgs e)
    {
        if (_selectedId <= 0) { MessageBox.Show("ابتدا یک رکورد را انتخاب کن."); return; }
        var history = _features.GetHistory(_selectedId);
        MessageBox.Show(history.Count == 0 ? "برای این رکورد هنوز سابقه ویرایش ثبت نشده است." : string.Join("\n\n──────────────\n\n", history),
            "سوابق تغییرات رکورد", MessageBoxButton.OK, MessageBoxImage.Information);
    }

    private void NewFolder_Click(object sender, RoutedEventArgs e)
    {
        var dialog = new TextPromptWindow("نام پوشه", "نام پوشه یا مسیر مثل ATM/Printer");
        if (dialog.ShowDialog() != true || string.IsNullOrWhiteSpace(dialog.Value)) return;
        _db.AddFolder(dialog.Value); _folder = dialog.Value.Trim().Trim('/'); LoadFolders(); LoadRecords();
    }

    private void Calendar_Click(object sender, RoutedEventArgs e)
    {
        var window = new CalendarWindow(_db) { Owner = this };
        window.ShowDialog();
    }

    private void Journal_Click(object sender, RoutedEventArgs e)
    {
        var window = new JournalWindow(_selectedId > 0 ? _selectedId : null) { Owner = this };
        window.ShowDialog();
    }

    private void QrTransfer_Click(object sender, RoutedEventArgs e)
    {
        var choice = MessageBox.Show(
            "این دستگاه فرستنده است؟\n\nYes: ارسال بکاپ این رایانه با QR\nNo: دریافت بکاپ QR از گوشی\nCancel: انصراف",
            "انتقال آفلاین QC BANK", MessageBoxButton.YesNoCancel, MessageBoxImage.Question);
        if (choice == MessageBoxResult.Yes) StartQrBackupExport();
        else if (choice == MessageBoxResult.No) ReceiveQrBackupFromImages();
    }

    private void StartQrBackupExport()
    {
        try
        {
            StatusText.Text = "در حال ساخت بکاپ و قطعات QR…";
            var archive = _db.ExportBackup();
            IReadOnlyList<string> payloads;
            try { payloads = QrBackupProtocol.SplitFile(archive); }
            finally { try { File.Delete(archive); } catch { } }
            ShowQrTransferViewer(payloads);
        }
        catch (Exception ex)
        {
            MessageBox.Show("ساخت QR بکاپ ناموفق بود: " + ex.Message, "QC BANK", MessageBoxButton.OK, MessageBoxImage.Error);
        }
    }

    private void ShowQrTransferViewer(IReadOnlyList<string> payloads)
    {
        var index = 0;
        var image = new System.Windows.Controls.Image { Stretch = System.Windows.Media.Stretch.Uniform, Width = 480, Height = 480 };
        var status = new TextBlock { FontSize = 16, Margin = new Thickness(8), TextAlignment = TextAlignment.Center };
        var previous = new System.Windows.Controls.Button { Content = "قبلی", MinWidth = 100, Margin = new Thickness(6) };
        var next = new System.Windows.Controls.Button { Content = "بعدی", MinWidth = 100, Margin = new Thickness(6) };
        var save = new System.Windows.Controls.Button { Content = "ذخیره همه تصاویر QR", MinWidth = 170, Margin = new Thickness(6) };
        var buttons = new StackPanel { Orientation = System.Windows.Controls.Orientation.Horizontal, HorizontalAlignment = System.Windows.HorizontalAlignment.Center };
        buttons.Children.Add(previous); buttons.Children.Add(next); buttons.Children.Add(save);
        var panel = new StackPanel { Margin = new Thickness(18), FlowDirection = System.Windows.FlowDirection.RightToLeft };
        panel.Children.Add(status); panel.Children.Add(image); panel.Children.Add(buttons);
        var window = new Window { Title = "ارسال بکاپ QC BANK با QR", Width = 580, Height = 650, Owner = this, WindowStartupLocation = WindowStartupLocation.CenterOwner, Content = panel, Background = new SolidColorBrush(System.Windows.Media.Color.FromRgb(11,18,32)), Foreground = System.Windows.Media.Brushes.White };
        void Render()
        {
            const int size = 900;
            var matrix = new MultiFormatWriter().encode(payloads[index], BarcodeFormat.QR_CODE, size, size,
                new Dictionary<EncodeHintType, object> { [EncodeHintType.CHARACTER_SET] = "UTF-8", [EncodeHintType.MARGIN] = 2, [EncodeHintType.ERROR_CORRECTION] = ZXing.QrCode.Internal.ErrorCorrectionLevel.M });
            var pixels = new byte[size * size * 4];
            for (var y = 0; y < size; y++) for (var xx = 0; xx < size; xx++)
            {
                var shade = matrix[xx, y] ? (byte)0 : (byte)255; var offset = (y * size + xx) * 4;
                pixels[offset] = shade; pixels[offset + 1] = shade; pixels[offset + 2] = shade; pixels[offset + 3] = 255;
            }
            var bitmap = new WriteableBitmap(size, size, 96, 96, PixelFormats.Bgra32, null);
            bitmap.WritePixels(new Int32Rect(0, 0, size, size), pixels, size * 4, 0); bitmap.Freeze(); image.Source = bitmap;
            status.Text = $"قطعه {index + 1} از {payloads.Count} — این QR را با QC BANK گوشی اسکن کن.";
            previous.IsEnabled = index > 0; next.Content = index == payloads.Count - 1 ? "پایان" : "بعدی";
        }
        previous.Click += (_, _) => { if (index > 0) { index--; Render(); } };
        next.Click += (_, _) => { if (index < payloads.Count - 1) { index++; Render(); } else StatusText.Text = "نمایش قطعات QR پایان یافت."; };
        save.Click += (_, _) =>
        {
            using var picker = new Forms.FolderBrowserDialog { Description = "پوشه ذخیره تصاویر QR را انتخاب کن" };
            if (picker.ShowDialog() != Forms.DialogResult.OK) return;
            try
            {
                for (var i = 0; i < payloads.Count; i++)
                {
                    const int size = 900;
                    var matrix = new MultiFormatWriter().encode(payloads[i], BarcodeFormat.QR_CODE, size, size,
                        new Dictionary<EncodeHintType, object> { [EncodeHintType.CHARACTER_SET] = "UTF-8", [EncodeHintType.MARGIN] = 2 });
                    using var bmp = new Drawing.Bitmap(size, size, Drawing.Imaging.PixelFormat.Format24bppRgb);
                    for (var yy = 0; yy < size; yy++) for (var xx = 0; xx < size; xx++) bmp.SetPixel(xx, yy, matrix[xx, yy] ? Drawing.Color.Black : Drawing.Color.White);
                    bmp.Save(Path.Combine(picker.SelectedPath, $"QCBANK-{i + 1:D5}.png"), Drawing.Imaging.ImageFormat.Png);
                }
                MessageBox.Show($"{payloads.Count} تصویر QR ذخیره شد.", "QC BANK");
            }
            catch (Exception ex) { MessageBox.Show("ذخیره تصاویر ناموفق بود: " + ex.Message); }
        };
        Render(); window.ShowDialog();
    }

    private void ReceiveQrBackupFromImages()
    {
        var mode = MessageBox.Show(
            "روش دریافت بکاپ را انتخاب کن.\n\nYes: اسکن زنده با دوربین/وب‌کم ویندوز\nNo: انتخاب تصاویر QR از گالری\nCancel: انصراف",
            "دریافت آفلاین QR", MessageBoxButton.YesNoCancel, MessageBoxImage.Question);
        if (mode == MessageBoxResult.Cancel) return;
        if (mode == MessageBoxResult.Yes)
        {
            var scanner = new WebcamQrScannerWindow { Owner = this };
            scanner.Completed += payloads => ImportQrBackupPayloads(payloads);
            scanner.ShowDialog();
            return;
        }

        var dialog = new OpenFileDialog { Filter = "QR Images (*.png;*.jpg;*.jpeg;*.bmp)|*.png;*.jpg;*.jpeg;*.bmp", Multiselect = true, Title = "تمام تصاویر قطعات QR بکاپ را انتخاب کن" };
        if (dialog.ShowDialog() != true) return;
        try
        {
            var payloads = new List<string>();
            foreach (var file in dialog.FileNames)
            {
                var payload = DecodeQrPayload(file);
                if (payload is not null && payload.StartsWith("QCBANKQR1|", StringComparison.Ordinal)) payloads.Add(payload);
            }
            ImportQrBackupPayloads(payloads);
        }
        catch (Exception ex)
        {
            MessageBox.Show("خواندن تصاویر QR ناموفق بود: " + ex.Message, "QC BANK", MessageBoxButton.OK, MessageBoxImage.Warning);
        }
    }

    private void ImportQrBackupPayloads(IReadOnlyCollection<string> payloads)
    {
        try
        {
            var assembled = QrBackupProtocol.Assemble(payloads);
            var temp = Path.Combine(Path.GetTempPath(), "QC-BANK-QR-" + Guid.NewGuid().ToString("N") + ".qcbak");
            File.WriteAllBytes(temp, assembled.Archive);
            try
            {
                var answer = MessageBox.Show($"تمام {assembled.Total} قطعه دریافت و هش بکاپ تأیید شد.\n\nاطلاعات بکاپ به آرشیو فعلی اضافه شود؟ داده‌های قبلی حذف نمی‌شوند.",
                    "تأیید ادغام بکاپ QR", MessageBoxButton.YesNo, MessageBoxImage.Question);
                if (answer != MessageBoxResult.Yes) return;
                var count = _db.MergeBackup(temp);
                LoadFolders(); LoadRecords();
                StatusText.Text = $"انتقال QR کامل شد؛ {count} رکورد جدید اضافه شد.";
                MessageBox.Show(StatusText.Text, "QC BANK", MessageBoxButton.OK, MessageBoxImage.Information);
            }
            finally { try { File.Delete(temp); } catch { } }
        }
        catch (Exception ex)
        {
            MessageBox.Show("دریافت بکاپ QR ناموفق بود: " + ex.Message + "\nمطمئن شو تمام قطعات متعلق به یک انتقال هستند.", "QC BANK", MessageBoxButton.OK, MessageBoxImage.Warning);
        }
    }

    private static string? DecodeQrPayload(string file)
    {
        using var bitmap = new Drawing.Bitmap(file);
        var rect = new Drawing.Rectangle(0, 0, bitmap.Width, bitmap.Height);
        var data = bitmap.LockBits(rect, Drawing.Imaging.ImageLockMode.ReadOnly, Drawing.Imaging.PixelFormat.Format32bppArgb);
        try
        {
            var bytes = new byte[Math.Abs(data.Stride) * data.Height];
            System.Runtime.InteropServices.Marshal.Copy(data.Scan0, bytes, 0, bytes.Length);
            var source = new RGBLuminanceSource(bytes, bitmap.Width, bitmap.Height, RGBLuminanceSource.BitmapFormat.BGRA32);
            var result = new MultiFormatReader().decode(new BinaryBitmap(new HybridBinarizer(source)));
            return result?.Text;
        }
        finally { bitmap.UnlockBits(data); }
    }

    private void Export_Click(object sender, RoutedEventArgs e)
    {
        var file = _db.ExportBackup();
        var dialog = new SaveFileDialog { Filter = "QC BANK Backup (*.qcbak)|*.qcbak", FileName = Path.GetFileName(file) };
        if (dialog.ShowDialog() == true) { File.Copy(file, dialog.FileName, true); StatusText.Text = "نسخه پشتیبان ذخیره شد."; }
        try { File.Delete(file); } catch { }
    }

    private void Import_Click(object sender, RoutedEventArgs e)
    {
        var dialog = new OpenFileDialog { Filter = "QC BANK Backup (*.qcbak)|*.qcbak|ZIP (*.zip)|*.zip" };
        if (dialog.ShowDialog() != true) return;
        try
        {
            var count = _db.MergeBackup(dialog.FileName);
            LoadFolders(); LoadRecords();
            StatusText.Text = $"ادغام انجام شد؛ {count} رکورد جدید اضافه شد. رکوردهای قبلی حذف نشدند.";
            MessageBox.Show(StatusText.Text, "QC BANK");
        }
        catch (Exception ex) { MessageBox.Show("بازیابی انجام نشد: " + ex.Message); }
    }

    private void Restore_Click(object sender, RoutedEventArgs e)
    {
        var dialog = new OpenFileDialog { Filter = "QC BANK Backup (*.qcbak)|*.qcbak|ZIP (*.zip)|*.zip" };
        if (dialog.ShowDialog() != true) return;
        var answer = MessageBox.Show(
            "بازیابی کامل، اطلاعات فعلی را با محتوای فایل پشتیبان جایگزین می‌کند. قبل از آن یک بکاپ ایمنی از اطلاعات فعلی ساخته می‌شود. ادامه می‌دهی؟",
            "بازیابی کامل QC BANK", MessageBoxButton.YesNo, MessageBoxImage.Warning);
        if (answer != MessageBoxResult.Yes) return;
        try
        {
            _db.RestoreBackup(dialog.FileName);
            _features.EnsureHistory();
            _folder = "";
            Clear_Click(sender, e);
            LoadFolders();
            LoadRecords();
            StatusText.Text = "بازیابی کامل انجام شد؛ نسخه قبلی در پوشه Backups نگهداری شده است.";
            MessageBox.Show(StatusText.Text, "QC BANK", MessageBoxButton.OK, MessageBoxImage.Information);
        }
        catch (Exception ex)
        {
            MessageBox.Show("بازیابی انجام نشد و تلاش شد اطلاعات قبلی حفظ شوند.\n" + ex.Message,
                "خطای بازیابی", MessageBoxButton.OK, MessageBoxImage.Error);
        }
    }

    private void EnsureAutomaticBackup()
    {
        try
        {
            var folder = Path.Combine(Environment.GetFolderPath(Environment.SpecialFolder.LocalApplicationData), "QC BANK", "Backups");
            Directory.CreateDirectory(folder);
            _db.PruneBackups();
            var today = DateTime.UtcNow.ToString("yyyyMMdd");
            if (Directory.EnumerateFiles(folder, "Auto-" + today + "-*.qcbak").Any()) return;
            var temp = _db.ExportBackup();
            try { _db.StoreBackup(temp, "Auto-" + today); }
            finally { try { File.Delete(temp); } catch { } }
            _db.PruneBackups();
            StatusText.Text = "پشتیبان‌گیری خودکار روزانه انجام شد؛ نگهداری نسخه‌ها: ۳۰ روز.";
        }
        catch (Exception ex) { StatusText.Text = "پشتیبان‌گیری خودکار ناموفق بود: " + ex.Message; }
    }

    private async Task AutoCheckUpdatesAsync()
    {
        try
        {
            await Task.Delay(2500);
            var update = await UpdateService.CheckAndDownloadAsync();
            if (update is null) return;
            var answer = MessageBox.Show("نسخه جدید QC BANK (" + update.Version + ") آماده است.\n\nآیا اکنون نصب شود؟\nقبل از نصب، از اطلاعات پشتیبان گرفته می‌شود.", "به‌روزرسانی خودکار QC BANK", MessageBoxButton.YesNo, MessageBoxImage.Information);
            if (answer != MessageBoxResult.Yes) { StatusText.Text = "نسخه جدید دریافت شد؛ نصب به زمان دیگری موکول شد."; return; }
            var backup = _db.ExportBackup();
            try
            {
                var folder = Path.Combine(Environment.GetFolderPath(Environment.SpecialFolder.LocalApplicationData), "QC BANK", "Backups");
                Directory.CreateDirectory(folder);
                _db.StoreBackup(backup, "Before-Update");
                _db.PruneBackups();
            }
            finally { try { File.Delete(backup); } catch { } }
            UpdateService.LaunchInstaller(update.InstallerPath);
            Application.Current.Shutdown();
        }
        catch (InvalidDataException) { }
        catch (Exception ex) { StatusText.Text = "بررسی خودکار به‌روزرسانی انجام نشد: " + ex.Message; }
    }

    private async void CheckUpdates_Click(object sender, RoutedEventArgs e)
    {
        try
        {
            StatusText.Text = "در حال بررسی نسخه جدید از GitHub…";
            var update = await UpdateService.CheckAndDownloadAsync();
            if (update is null)
            {
                StatusText.Text = "نسخه فعلی به‌روز است.";
                MessageBox.Show("نسخه فعلی QC BANK جدیدترین نسخه منتشرشده است.", "به‌روزرسانی");
                return;
            }

            var notes = string.IsNullOrWhiteSpace(update.Notes) ? "تغییرات این نسخه در صفحه انتشار GitHub ثبت نشده است." : update.Notes.Trim();
            var answer = MessageBox.Show(
                $"نسخه جدید {update.Version} پیدا شد.\n\n{notes}\n\nفایل نصب دانلود و SHA256 آن بررسی شد. پیش از نصب از اطلاعات نسخه پشتیبان گرفته می‌شود.\n\nاکنون نصب به‌روزرسانی اجرا شود؟",
                "به‌روزرسانی QC BANK",
                MessageBoxButton.YesNo,
                MessageBoxImage.Information);
            if (answer != MessageBoxResult.Yes)
            {
                StatusText.Text = "به‌روزرسانی دانلود شد؛ نصب به انتخاب شما موکول شد.";
                return;
            }

            var backup = _db.ExportBackup();
            try
            {
                var backupFolder = Path.Combine(Environment.GetFolderPath(Environment.SpecialFolder.LocalApplicationData), "QC BANK", "Backups");
                Directory.CreateDirectory(backupFolder);
                _db.StoreBackup(backup, "Before-Update");
                _db.PruneBackups();
            }
            finally { try { File.Delete(backup); } catch { } }

            UpdateService.LaunchInstaller(update.InstallerPath);
            Application.Current.Shutdown();
        }
        catch (Exception ex)
        {
            StatusText.Text = "بررسی یا دریافت به‌روزرسانی ناموفق بود.";
            var detail = ex is InvalidDataException
                ? ex.Message
                : "ارتباط با GitHub یا دریافت فایل نصب ناموفق بود. اتصال اینترنت و دسترسی GitHub را بررسی کن.\n\n" + ex.Message;
            MessageBox.Show("به‌روزرسانی انجام نشد.\n\n" + detail,
                "خطای به‌روزرسانی", MessageBoxButton.OK, MessageBoxImage.Warning);
        }
    }

    private void StartSync_Click(object sender, RoutedEventArgs e)
    {
        try
        {
            _sync ??= new SyncServer(_db);
            _sync.Status += message => Dispatcher.Invoke(() => StatusText.Text = message);
            _sync.Start();
            _peerDiscovery?.Dispose();
            _peerDiscovery = new PeerDiscoveryBeacon(_sync.Port, _sync.Token);
            _peerDiscovery.Start();
            StatusText.Text = "QC BANK آماده اتصال است؛ گوشی‌های QC BANK نزدیک را به‌صورت خودکار پیدا می‌کنند. هیچ IP یا کدی لازم نیست وارد شود.";
            MessageBox.Show("حالت دریافت QC BANK فعال شد. در گوشی، «همگام‌سازی با نسخه کامپیوتر» را بزن؛ نام این رایانه به‌صورت خودکار نمایش داده می‌شود.", "QC BANK");
        }
        catch (SocketException ex)
        {
            var hint = ex.SocketErrorCode == SocketError.AccessDenied
                ? "\n\nدسترسی شبکه توسط Windows Firewall یا تنظیمات امنیتی مسدود شده است. برای QC BANK در پروفایل Private اجازه ارتباط ورودی بده."
                : "";
            MessageBox.Show("شروع سرویس ناموفق بود: " + ex.Message + hint, "اتصال QC BANK");
        }
        catch (Exception ex) { MessageBox.Show("شروع سرویس ناموفق بود: " + ex.Message); }
    }

    private void ShowPairingWindow(string ip, string token)
    {
        const int size = 420;
        var payload = $"QCBANK|{ip}|48761|{token}";
        var matrix = new MultiFormatWriter().encode(payload, BarcodeFormat.QR_CODE, size, size,
            new Dictionary<EncodeHintType, object>
            {
                [EncodeHintType.CHARACTER_SET] = "UTF-8",
                [EncodeHintType.MARGIN] = 2,
                [EncodeHintType.ERROR_CORRECTION] = ZXing.QrCode.Internal.ErrorCorrectionLevel.M
            });
        var pixels = new byte[size * size * 4];
        for (var y = 0; y < size; y++)
            for (var x = 0; x < size; x++)
            {
                var shade = matrix[x, y] ? (byte)0 : (byte)255;
                var offset = (y * size + x) * 4;
                pixels[offset] = shade; pixels[offset + 1] = shade;
                pixels[offset + 2] = shade; pixels[offset + 3] = 255;
            }
        var bitmap = new WriteableBitmap(size, size, 96, 96, PixelFormats.Bgra32, null);
        bitmap.WritePixels(new Int32Rect(0, 0, size, size), pixels, size * 4, 0);
        bitmap.Freeze();

        var panel = new StackPanel { Margin = new Thickness(22), FlowDirection = System.Windows.FlowDirection.RightToLeft };
        panel.Children.Add(new TextBlock
        {
            Text = "در گوشی QC BANK گزینه «همگام‌سازی با نسخه کامپیوتر» و سپس «اسکن QR اتصال» را بزن.",
            TextWrapping = TextWrapping.Wrap, FontSize = 15, Margin = new Thickness(0, 0, 0, 12)
        });
        panel.Children.Add(new System.Windows.Controls.Image { Source = bitmap, Width = 320, Height = 320, Stretch = Stretch.Uniform, HorizontalAlignment = System.Windows.HorizontalAlignment.Center });
        panel.Children.Add(new TextBlock
        {
            Text = $"IP: {ip}     کد پشتیبان: {token}\nکد تا ۱۰ دقیقه معتبر است. هر دو دستگاه باید روی یک شبکه باشند.",
            TextAlignment = TextAlignment.Center, TextWrapping = TextWrapping.Wrap, Margin = new Thickness(0, 12, 0, 0), FontSize = 14
        });
        panel.Children.Add(new TextBlock
        {
            Text = "اگر اسکن کار نکرد، IP و کد چهاررقمی را دستی در گوشی وارد کن. در فایروال ویندوز فقط برای شبکه Private اجازه دسترسی بده.",
            TextWrapping = TextWrapping.Wrap, Margin = new Thickness(0, 10, 0, 0), Foreground = System.Windows.Media.Brushes.Gray
        });
        var window = new Window
        {
            Title = "اتصال خودکار QC BANK",
            Content = panel,
            Width = 430, Height = 610, ResizeMode = ResizeMode.NoResize,
            WindowStartupLocation = WindowStartupLocation.CenterOwner,
            Owner = this, Background = System.Windows.Media.Brushes.White
        };
        window.ShowDialog();
    }

    private void StopSync_Click(object sender, RoutedEventArgs e)
    {
        _peerDiscovery?.Dispose(); _peerDiscovery = null; _sync?.Dispose(); _sync = null; StatusText.Text = "سرویس همگام‌سازی و شناسایی دستگاه‌ها متوقف شد؛ نشست اتصال باطل شد.";
    }

    protected override void OnClosed(EventArgs e)
    {
        _backupTimer.Stop();
        _peerDiscovery?.Dispose();
        _sync?.Dispose();
        _wifiDirectTransfer?.Dispose();
        if (_trayIcon is not null)
        {
            _trayIcon.Visible = false;
            _trayIcon.Dispose();
            _trayIcon = null;
        }
        base.OnClosed(e);
    }
}
