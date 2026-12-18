using System.IO;
using System.Windows;
using MessageBox = System.Windows.MessageBox;
using System.Windows.Threading;

namespace QcBank.Desktop;

public partial class App : System.Windows.Application
{
    // Register the process-level logger before WPF loads App.xaml. This captures
    // failures that happen before OnStartup (the previous logger was installed too late).
    static App()
    {
        AppDomain.CurrentDomain.UnhandledException += (_, args) =>
        {
            if (args.ExceptionObject is Exception ex) LogStartupError(ex);
            else LogStartupError(new Exception("Unhandled non-Exception object: " + args.ExceptionObject));
        };

        TaskScheduler.UnobservedTaskException += (_, args) =>
        {
            LogStartupError(args.Exception);
            args.SetObserved();
        };
    }

    protected override void OnStartup(StartupEventArgs e)
    {
        // Attach the WPF dispatcher handler before base startup work.
        DispatcherUnhandledException += (_, args) =>
        {
            LogStartupError(args.Exception);
            MessageBox.Show("QC BANK با خطا روبه‌رو شد. گزارش خطا در مسیر زیر ذخیره شد:\n" + GetLogPath() + "\n\n" + args.Exception,
                "خطای QC BANK", MessageBoxButton.OK, MessageBoxImage.Error);
            args.Handled = true;
        };

        LogStartupInfo();
        base.OnStartup(e);

        try
        {
            var window = new MainWindow();
            MainWindow = window;
            window.Show();
        }
        catch (Exception ex)
        {
            LogStartupError(ex);
            MessageBox.Show("برنامه نتوانست اجرا شود. گزارش کامل خطا در این مسیر ذخیره شد:\n" + GetLogPath() + "\n\n" + ex,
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

    private static void LogStartupInfo()
    {
        try
        {
            File.AppendAllText(GetLogPath(),
                $"[{DateTime.Now:yyyy-MM-dd HH:mm:ss}] STARTUP pid={Environment.ProcessId}; " +
                $"os={Environment.OSVersion}; 64bit={Environment.Is64BitProcess}; " +
                $"runtime={Environment.Version}; base={AppContext.BaseDirectory}{Environment.NewLine}");
        }
        catch { }
    }

    private static void LogStartupError(Exception exception)
    {
        try
        {
            File.AppendAllText(GetLogPath(), $"[{DateTime.Now:yyyy-MM-dd HH:mm:ss}] STARTUP ERROR{Environment.NewLine}{exception}{Environment.NewLine}{Environment.NewLine}");
        }
        catch { }
    }
}
