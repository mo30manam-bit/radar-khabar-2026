using Microsoft.Win32;
using System.Net;
using System.Net.Sockets;
using System.Windows;
using System.Windows.Controls;

namespace QcBank.Desktop;

public partial class MainWindow : Window
{
    private readonly DatabaseService _db = new();
    private SyncServer? _sync;
    private long _selectedId = -1;
    private string _folder = "";

    public MainWindow()
    {
        InitializeComponent();
        LoadFolders();
        LoadRecords();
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
    }

    private void Save_Click(object sender, RoutedEventArgs e)
    {
        if (string.IsNullOrWhiteSpace(NameBox.Text) || string.IsNullOrWhiteSpace(ValueBox.Text))
        { MessageBox.Show("عنوان و محتوای کد الزامی است."); return; }
        var format = (FormatBox.SelectedItem as ComboBoxItem)?.Content?.ToString() ?? "QR_CODE";
        _db.Save(new QrRecord { Id = _selectedId, Name = NameBox.Text.Trim(), Value = ValueBox.Text.Trim(),
            Folder = RecordFolderBox.Text.Trim().Trim('/'), Description = DescriptionBox.Text.Trim(),
            Format = format, Marked = MarkedBox.IsChecked == true });
        LoadFolders(); LoadRecords();
        StatusText.Text = "رکورد ذخیره شد.";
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

    private void NewFolder_Click(object sender, RoutedEventArgs e)
    {
        var dialog = new TextPromptWindow("نام پوشه", "نام پوشه یا مسیر مثل ATM/Printer");
        if (dialog.ShowDialog() != true || string.IsNullOrWhiteSpace(dialog.Value)) return;
        _db.AddFolder(dialog.Value); _folder = dialog.Value.Trim().Trim('/'); LoadFolders(); LoadRecords();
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

    private void StartSync_Click(object sender, RoutedEventArgs e)
    {
        try
        {
            _sync ??= new SyncServer(_db);
            _sync.Status += message => Dispatcher.Invoke(() => StatusText.Text = message);
            _sync.Start();
            var ips = Dns.GetHostAddresses(Dns.GetHostName()).Where(a => a.AddressFamily == AddressFamily.InterNetwork && !IPAddress.IsLoopback(a))
                .Select(a => a.ToString()).Distinct().ToArray();
            var addresses = string.Join("\n", ips.Select(ip => $"http://{ip}:{_sync.Port}/"));
            MessageBox.Show($"گوشی و لپ‌تاپ را به یک Wi-Fi یا هات‌اسپات وصل کن.\n\nآدرس‌ها:\n{addresses}\n\nکد اتصال:\n{_sync.Token}\n\nاین کد را فقط به دستگاه خودت بده.", "اتصال QC BANK");
            StatusText.Text = $"سرویس Wi-Fi فعال است؛ پورت {_sync.Port}.";
        }
        catch (Exception ex) { MessageBox.Show("شروع سرویس ناموفق بود: " + ex.Message); }
    }

    private void StopSync_Click(object sender, RoutedEventArgs e)
    {
        _sync?.Dispose(); _sync = null; StatusText.Text = "سرویس همگام‌سازی متوقف شد.";
    }

    protected override void OnClosed(EventArgs e) { _sync?.Dispose(); base.OnClosed(e); }
}
