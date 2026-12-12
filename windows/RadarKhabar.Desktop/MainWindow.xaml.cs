using Microsoft.Web.WebView2.Core;
using Microsoft.Web.WebView2.Wpf;
using System.Windows;
namespace RadarKhabar.Desktop;
public partial class MainWindow : Window
{
    private const string SiteUrl = "https://mo30manam-bit.github.io/radar-khabar-2026/";
    private readonly WebView2 browser = new();
    public MainWindow()
    {
        InitializeComponent();
        Loaded += async (_, _) => await InitializeBrowserAsync();
    }
    private async Task InitializeBrowserAsync()
    {
        try
        {
            ContentHost.Children.Clear();
            ContentHost.Children.Add(browser);
            await browser.EnsureCoreWebView2Async();
            browser.CoreWebView2.Settings.AreDefaultContextMenusEnabled = true;
            browser.CoreWebView2.Settings.IsStatusBarEnabled = false;
            browser.CoreWebView2.NavigationCompleted += (_, e) =>
                StatusText.Text = e.IsSuccess ? "متصل" : "خطا در بارگذاری سایت";
            browser.Source = new Uri(SiteUrl);
        }
        catch (Exception ex)
        {
            StatusText.Text = "خطا در راه‌اندازی مرورگر داخلی";
            MessageBox.Show("مرورگر داخلی WebView2 آماده نیست یا دسترسی شبکه برقرار نیست.\n\n" + ex.Message,
                "Radar Khabar", MessageBoxButton.OK, MessageBoxImage.Warning);
        }
    }
}