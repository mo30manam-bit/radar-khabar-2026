using System.Windows;
using Application = System.Windows.Application;
namespace QcBank.Desktop;
public partial class TextPromptWindow : Window
{
    public string Value => ValueInput.Text;
    public TextPromptWindow(string prompt, string hint)
    {
        InitializeComponent(); Owner = Application.Current.MainWindow; PromptText.Text = prompt; ValueInput.Text = hint;
        ValueInput.SelectAll(); ValueInput.Focus();
    }
    private void Ok_Click(object sender, RoutedEventArgs e) { DialogResult = true; }
    private void Cancel_Click(object sender, RoutedEventArgs e) { DialogResult = false; }
}
