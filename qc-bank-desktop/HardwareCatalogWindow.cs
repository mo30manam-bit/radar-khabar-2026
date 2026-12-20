using System.Collections.ObjectModel;
using System.Windows;
using System.Windows.Controls;
using System.Windows.Data;

namespace QcBank.Desktop;

public sealed class HardwareCatalogWindow : Window
{
    private readonly DatabaseService _db;
    private readonly ObservableCollection<HardwareTemplate> _items = new();
    private readonly DataGrid _grid = new();

    public HardwareCatalogWindow(DatabaseService db)
    {
        _db = db;
        Title = "QC BANK · قالب قطعات دستگاه";
        Width = 680; Height = 760; MinWidth = 520; MinHeight = 500;
        WindowStartupLocation = WindowStartupLocation.CenterOwner;
        FlowDirection = FlowDirection.RightToLeft;
        Background = System.Windows.Media.Brushes.WhiteSmoke;
        var root = new DockPanel { Margin = new Thickness(14) };
        var actions = new StackPanel { Orientation = Orientation.Horizontal, Margin = new Thickness(0, 0, 0, 10) };
        DockPanel.SetDock(actions, Dock.Top); root.Children.Add(actions);
        AddButton(actions, "＋ افزودن عنوان", Add_Click);
        AddButton(actions, "ویرایش عنوان", Edit_Click);
        AddButton(actions, "حذف عنوان", Delete_Click);
        AddButton(actions, "بازخوانی", (_, _) => Reload());
        _grid.AutoGenerateColumns = false; _grid.IsReadOnly = true;
        _grid.SelectionMode = DataGridSelectionMode.Single;
        _grid.HeadersVisibility = DataGridHeadersVisibility.Column;
        _grid.Columns.Add(new DataGridTextColumn { Header = "عنوان قطعه", Binding = new Binding(nameof(HardwareTemplate.Name)), Width = new DataGridLength(1, DataGridLengthUnitType.Star) });
        _grid.ItemsSource = _items; root.Children.Add(_grid); Content = root; Reload();
    }

    private static void AddButton(System.Windows.Controls.Panel panel, string title, RoutedEventHandler action)
    {
        var button = new Button { Content = title, Margin = new Thickness(3), Padding = new Thickness(10, 7, 10, 7), MinWidth = 90 };
        button.Click += action; panel.Children.Add(button);
    }

    private void Reload()
    {
        _items.Clear();
        foreach (var item in _db.GetHardwareTemplates()) _items.Add(item);
        Title = $"QC BANK · قالب قطعات دستگاه ({_items.Count} عنوان)";
    }

    private void Add_Click(object sender, RoutedEventArgs e)
    {
        var name = Prompt("عنوان جدید قطعه", "");
        if (string.IsNullOrWhiteSpace(name)) return;
        if (!_db.AddHardwareTemplate(name)) { MessageBox.Show("این عنوان از قبل وجود دارد."); return; }
        Reload();
    }

    private void Edit_Click(object sender, RoutedEventArgs e)
    {
        if (_grid.SelectedItem is not HardwareTemplate selected) { MessageBox.Show("ابتدا یک عنوان را انتخاب کن."); return; }
        var name = Prompt("ویرایش عنوان قطعه", selected.Name);
        if (string.IsNullOrWhiteSpace(name)) return;
        if (!_db.RenameHardwareTemplate(selected.Id, name)) { MessageBox.Show("عنوان تکراری است یا تغییری ثبت نشد."); return; }
        Reload();
    }

    private void Delete_Click(object sender, RoutedEventArgs e)
    {
        if (_grid.SelectedItem is not HardwareTemplate selected) { MessageBox.Show("ابتدا یک عنوان را انتخاب کن."); return; }
        if (MessageBox.Show($"عنوان «{selected.Name}» حذف شود؟", "تأیید حذف", MessageBoxButton.YesNo, MessageBoxImage.Warning) != MessageBoxResult.Yes) return;
        _db.DeleteHardwareTemplate(selected.Id); Reload();
    }

    private string? Prompt(string title, string initial)
    {
        var dialog = new Window { Title = title, Owner = this, Width = 430, Height = 175, ResizeMode = ResizeMode.NoResize, WindowStartupLocation = WindowStartupLocation.CenterOwner, FlowDirection = FlowDirection.RightToLeft };
        var panel = new DockPanel { Margin = new Thickness(14) };
        var input = new TextBox { Text = initial, Margin = new Thickness(0, 8, 0, 12), Padding = new Thickness(8), VerticalContentAlignment = VerticalAlignment.Center };
        DockPanel.SetDock(input, Dock.Top); panel.Children.Add(input);
        var buttons = new StackPanel { Orientation = Orientation.Horizontal, HorizontalAlignment = HorizontalAlignment.Left };
        var ok = new Button { Content = "تأیید", IsDefault = true, MinWidth = 85, Margin = new Thickness(4), Padding = new Thickness(8) };
        var cancel = new Button { Content = "انصراف", IsCancel = true, MinWidth = 85, Margin = new Thickness(4), Padding = new Thickness(8) };
        ok.Click += (_, _) => dialog.DialogResult = true;
        buttons.Children.Add(ok); buttons.Children.Add(cancel); panel.Children.Add(buttons); dialog.Content = panel;
        return dialog.ShowDialog() == true ? input.Text.Trim() : null;
    }
}

