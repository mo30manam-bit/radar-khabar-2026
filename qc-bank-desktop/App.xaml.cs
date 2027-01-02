using System.IO;
using System.Windows;
using MessageBox = System.Windows.MessageBox;
using System.Windows.Threading;

namespace QcBank.Desktop;

public partial class App : System.Windows.Application
{
    protected override void OnStartup(StartupEventArgs e)
    {
        base.OnStartup(e);
        DispatcherUnhandledException += (_, args) =>
        {
            LogStartupError(args.Exception);
            MessageBox.Show("QC BANK با خطا روبه‌رو شد. گزارش خطا در مسیر زیر ذخیره شد:\n" + GetLogPath() + "\n\n" + args.Exception.Message,
                "خطای QC BANK", MessageBoxButton.OK, MessageBoxImage.Error);
            args.Handled = true;
        };
        AppDomain.CurrentDomain.UnhandledException += (_, args) =>
        {
            if (args.ExceptionObject is Exception ex) LogStartupError(ex);
        };
        try
        {
            var window = new MainWindow();
            MainWindow = window;
            window.Show();
        }
        catch (Exception ex)
        {
            LogStartupError(ex);
            MessageBox.Show("برنامه نتوانست اجرا شود. گزارش کامل خطا در این مسیر ذخیره شد:\n" + GetLogPath() + "\n\n" + ex.Message,
                "اجرای QC BANK ناموفق بود", MessageBoxButton.OK, MessageBoxImage.Error);
            Shutdown(-1);
        }
    }

    private static string GetLogPath()
    {
        var folder = Path.Combine(Environment.GetFolderPath(Environment.SpecialFolder.LocalApplicationData), "QC BANK");
        Directory.CreateDirectory(folder);
        return Path.Combine(folder, "startup-error.log");
    }

    private static void LogStartupError(Exception exception)
    {
        try
        {
            File.AppendAllText(GetLogPath(), $"[{DateTime.Now:yyyy-MM-dd HH:mm:ss}] {exception}\r\n\r\n");
        }
        catch { }
    }
}
