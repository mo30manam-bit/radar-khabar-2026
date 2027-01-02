using Microsoft.Data.Sqlite;

namespace QcBank.Desktop;

public sealed record JournalEntry(long Id, DateTime Date, string Title, string Body, long? RecordId);

public sealed class JournalService
{
    private readonly string _dbPath = Path.Combine(Environment.GetFolderPath(Environment.SpecialFolder.LocalApplicationData), "QC BANK", "qrsaver.db");
    private SqliteConnection Open()
    {
        var c = new SqliteConnection(new SqliteConnectionStringBuilder { DataSource = _dbPath, ForeignKeys = true }.ToString());
        c.Open();
        using var cmd = c.CreateCommand();
        cmd.CommandText = """
        CREATE TABLE IF NOT EXISTS journal_entries(
          id INTEGER PRIMARY KEY AUTOINCREMENT, entry_date TEXT NOT NULL,
          title TEXT NOT NULL, body TEXT NOT NULL, record_id INTEGER NULL
        );
        """;
        cmd.ExecuteNonQuery();
        return c;
    }

    public List<JournalEntry> List()
    {
        var result = new List<JournalEntry>();
        using var c = Open();
        using var cmd = c.CreateCommand();
        cmd.CommandText = "SELECT id,entry_date,title,body,record_id FROM journal_entries ORDER BY entry_date DESC,id DESC LIMIT 300";
        using var r = cmd.ExecuteReader();
        while (r.Read())
        {
            DateTime.TryParse(r.GetString(1), out var date);
            result.Add(new JournalEntry(r.GetInt64(0), date, r.GetString(2), r.GetString(3), r.IsDBNull(4) ? null : r.GetInt64(4)));
        }
        return result;
    }

    public void Save(DateTime date, string title, string body, long? recordId, long? entryId = null)
    {
        if (string.IsNullOrWhiteSpace(title) || string.IsNullOrWhiteSpace(body))
            throw new InvalidOperationException("عنوان و متن گزارش الزامی است.");
        using var c = Open();
        using var cmd = c.CreateCommand();
        if (entryId.HasValue)
        {
            cmd.CommandText = "UPDATE journal_entries SET entry_date=$d,title=$t,body=$b,record_id=$r WHERE id=$id";
            cmd.Parameters.AddWithValue("$id", entryId.Value);
        }
        else
        {
            cmd.CommandText = "INSERT INTO journal_entries(entry_date,title,body,record_id) VALUES($d,$t,$b,$r)";
        }
        cmd.Parameters.AddWithValue("$d", date.ToString("yyyy-MM-dd"));
        cmd.Parameters.AddWithValue("$t", title.Trim());
        cmd.Parameters.AddWithValue("$b", body.Trim());
        cmd.Parameters.AddWithValue("$r", recordId.HasValue ? recordId.Value : DBNull.Value);
        cmd.ExecuteNonQuery();
    }

    public void Delete(long id)
    {
        using var c = Open();
        using var cmd = c.CreateCommand();
        cmd.CommandText = "DELETE FROM journal_entries WHERE id=$id";
        cmd.Parameters.AddWithValue("$id", id);
        cmd.ExecuteNonQuery();
    }
}

public sealed class JournalWindow : System.Windows.Window
{
    private readonly JournalService _service = new();
    private readonly System.Windows.Controls.DatePicker _date = new() { SelectedDate = DateTime.Today, Margin = new System.Windows.Thickness(4) };
    private readonly System.Windows.Controls.TextBox _title = new() { Margin = new System.Windows.Thickness(4), MinWidth = 350 };
    private readonly System.Windows.Controls.TextBox _body = new() { Margin = new System.Windows.Thickness(4), MinHeight = 100, AcceptsReturn = true, TextWrapping = System.Windows.TextWrapping.Wrap, VerticalScrollBarVisibility = System.Windows.Controls.ScrollBarVisibility.Auto };
    private readonly System.Windows.Controls.ListBox _entries = new() { Margin = new System.Windows.Thickness(4), MinHeight = 220, DisplayMemberPath = "Title" };
    private readonly long? _recordId;
    private long? _selectedEntryId;

    public JournalWindow(long? recordId = null)
    {
        _recordId = recordId;
        Title = "QC BANK · دفترچه گزارش";
        Width = 680; Height = 680; WindowStartupLocation = System.Windows.WindowStartupLocation.CenterOwner;
        FlowDirection = System.Windows.FlowDirection.RightToLeft;
        Background = System.Windows.Media.Brushes.WhiteSmoke;
        var panel = new System.Windows.Controls.StackPanel { Margin = new System.Windows.Thickness(14) };
        panel.Children.Add(new System.Windows.Controls.TextBlock { Text = "تاریخ گزارش", Margin = new System.Windows.Thickness(4) });
        panel.Children.Add(_date);
        panel.Children.Add(new System.Windows.Controls.TextBlock { Text = "عنوان", Margin = new System.Windows.Thickness(4) });
        panel.Children.Add(_title);
        panel.Children.Add(new System.Windows.Controls.TextBlock { Text = "شرح گزارش / اقدامات انجام‌شده", Margin = new System.Windows.Thickness(4) });
        panel.Children.Add(_body);
        var buttons = new System.Windows.Controls.WrapPanel();
        var save = new System.Windows.Controls.Button { Content = "ثبت گزارش", Padding = new System.Windows.Thickness(14,7,14,7), Margin = new System.Windows.Thickness(4) };
        save.Click += (_, _) => {
            try
            {
                _service.Save(_date.SelectedDate ?? DateTime.Today, _title.Text, _body.Text, _recordId, _selectedEntryId);
                _selectedEntryId = null;
                _title.Clear(); _body.Clear(); _date.SelectedDate = DateTime.Today;
                Refresh();
            }
            catch (Exception ex) { System.Windows.MessageBox.Show(ex.Message, "دفترچه گزارش"); }
        };
        var delete = new System.Windows.Controls.Button { Content = "حذف گزارش انتخاب‌شده", Padding = new System.Windows.Thickness(14,7,14,7), Margin = new System.Windows.Thickness(4) };
        delete.Click += (_, _) => {
            if (_entries.SelectedItem is not JournalEntry entry) return;
            if (System.Windows.MessageBox.Show("گزارش انتخاب‌شده حذف شود؟", "تأیید", System.Windows.MessageBoxButton.YesNo) != System.Windows.MessageBoxResult.Yes) return;
            _service.Delete(entry.Id); Refresh();
        };
        buttons.Children.Add(save); buttons.Children.Add(delete);
        panel.Children.Add(buttons);
        panel.Children.Add(new System.Windows.Controls.TextBlock { Text = "گزارش‌های ثبت‌شده", FontWeight = System.Windows.FontWeights.Bold, Margin = new System.Windows.Thickness(4,12,4,4) });
        _entries.SelectionChanged += (_, _) => {
            if (_entries.SelectedItem is JournalEntry entry)
            {
                _selectedEntryId = entry.Id;
                _date.SelectedDate = entry.Date;
                _title.Text = entry.Title;
                _body.Text = entry.Body;
            }
        };
        panel.Children.Add(_entries);
        Content = new System.Windows.Controls.ScrollViewer { Content = panel, VerticalScrollBarVisibility = System.Windows.Controls.ScrollBarVisibility.Auto };
        Refresh();
    }

    private void Refresh() => _entries.ItemsSource = _service.List();
}