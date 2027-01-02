using System.Globalization;
using System.Windows;
using System.Windows.Controls;
using System.Windows.Media;
using Button = System.Windows.Controls.Button;
using ListBox = System.Windows.Controls.ListBox;
using TextBox = System.Windows.Controls.TextBox;
using Orientation = System.Windows.Controls.Orientation;
using Color = System.Windows.Media.Color;
using Brushes = System.Windows.Media.Brushes;
using MessageBox = System.Windows.MessageBox;

namespace QcBank.Desktop;

public sealed class CalendarWindow : Window
{
    private readonly DatabaseService _db;
    private readonly PersianCalendar _pc = new();
    private DateTime _month = DateTime.Today;
    private DateTime _selected = DateTime.Today;
    private readonly TextBlock _monthTitle = new();
    private readonly TextBlock _dateTitle = new();
    private readonly Grid _days = new();
    private readonly ListBox _events = new();
    private readonly TextBox _eventText = new();

    public CalendarWindow(DatabaseService db)
    {
        _db = db;
        Title = "QC BANK · تقویم هوشمند";
        Width = 760; Height = 720; MinWidth = 620; MinHeight = 600;
        WindowStartupLocation = WindowStartupLocation.CenterOwner;
        FlowDirection = System.Windows.FlowDirection.RightToLeft;
        Background = new SolidColorBrush(Color.FromRgb(11,18,32));
        Foreground = Brushes.White;
        Build();
        RenderMonth();
        RenderEvents();
    }

    private Button MakeButton(string text, Action action)
    {
        var b = new Button { Content = text, Margin = new Thickness(4), Padding = new Thickness(10,7,10,7),
            Background = new SolidColorBrush(Color.FromRgb(33,217,194)), Foreground = new SolidColorBrush(Color.FromRgb(7,21,33)),
            FontWeight = FontWeights.SemiBold };
        b.Click += (_,_) => action();
        return b;
    }
    private void Build()
    {
        var root = new DockPanel { Margin = new Thickness(16) };
        Content = root;
        var top = new StackPanel { Orientation = Orientation.Horizontal, HorizontalAlignment = System.Windows.HorizontalAlignment.Center };
        DockPanel.SetDock(top,Dock.Top); root.Children.Add(top);
        top.Children.Add(MakeButton("ماه قبل",()=>{_month=_pc.AddMonths(_month,-1);RenderMonth();}));
        _monthTitle.FontSize=22; _monthTitle.FontWeight=FontWeights.Bold; _monthTitle.Foreground=Brushes.White;
        _monthTitle.VerticalAlignment=VerticalAlignment.Center; _monthTitle.Margin=new Thickness(24,0,24,0); top.Children.Add(_monthTitle);
        top.Children.Add(MakeButton("ماه بعد",()=>{_month=_pc.AddMonths(_month,1);RenderMonth();}));
        var yearRow=new StackPanel{Orientation=Orientation.Horizontal,HorizontalAlignment=System.Windows.HorizontalAlignment.Center};
        DockPanel.SetDock(yearRow,Dock.Top);root.Children.Add(yearRow);
        yearRow.Children.Add(MakeButton("سال قبل",()=>{_month=_pc.AddYears(_month,-1);RenderMonth();}));
        yearRow.Children.Add(MakeButton("امروز",()=>{_selected=DateTime.Today;_month=DateTime.Today;RenderMonth();RenderEvents();}));
        yearRow.Children.Add(MakeButton("سال بعد",()=>{_month=_pc.AddYears(_month,1);RenderMonth();}));
        _days.Margin=new Thickness(0,12,0,12);DockPanel.SetDock(_days,Dock.Top);root.Children.Add(_days);
        var bottom=new StackPanel();DockPanel.SetDock(bottom,Dock.Bottom);root.Children.Add(bottom);
        _dateTitle.FontSize=17;_dateTitle.FontWeight=FontWeights.Bold;_dateTitle.Foreground=Brushes.White;bottom.Children.Add(_dateTitle);
        _events.Height=150;_events.Background=new SolidColorBrush(Color.FromRgb(23,41,64));_events.Foreground=Brushes.White;bottom.Children.Add(_events);
        var addRow=new DockPanel{Margin=new Thickness(0,8,0,0)};
        _eventText.MinHeight=38;_eventText.Background=new SolidColorBrush(Color.FromRgb(32,51,77));_eventText.Foreground=Brushes.White;
        _eventText.BorderBrush=new SolidColorBrush(Color.FromRgb(102,133,163));_eventText.Padding=new Thickness(8);
        addRow.Children.Add(_eventText);
        var add=MakeButton("ثبت رویداد",AddEvent);DockPanel.SetDock(add,Dock.Left);addRow.Children.Add(add);
        var del=MakeButton("حذف رویداد انتخاب‌شده",DeleteEvent);DockPanel.SetDock(del,Dock.Left);addRow.Children.Add(del);
        bottom.Children.Add(addRow);
        var note=new TextBlock{Text="تقویم شمسی · رویدادها به‌صورت محلی در پایگاه داده QC BANK ذخیره می‌شوند.",Foreground=new SolidColorBrush(Color.FromRgb(184,201,218)),Margin=new Thickness(4,8,4,0)};
        bottom.Children.Add(note);
    }
    private void RenderMonth()
    {
        int y=_pc.GetYear(_month),m=_pc.GetMonth(_month);
        _monthTitle.Text=$"{new[]{"فروردین","اردیبهشت","خرداد","تیر","مرداد","شهریور","مهر","آبان","آذر","دی","بهمن","اسفند"}[m-1]} {y}";
        _days.Children.Clear();_days.RowDefinitions.Clear();_days.ColumnDefinitions.Clear();
        for(int c=0;c<7;c++)_days.ColumnDefinitions.Add(new ColumnDefinition());
        for(int r=0;r<7;r++)_days.RowDefinitions.Add(new RowDefinition{Height=new GridLength(1,GridUnitType.Star)});
        string[] week={"شنبه","یکشنبه","دوشنبه","سه‌شنبه","چهارشنبه","پنجشنبه","جمعه"};
        for(int c=0;c<7;c++){var h=new TextBlock{Text=week[c],Foreground=new SolidColorBrush(Color.FromRgb(184,201,218)),HorizontalAlignment=System.Windows.HorizontalAlignment.Center,VerticalAlignment=VerticalAlignment.Center,FontWeight=FontWeights.Bold};Grid.SetRow(h,0);Grid.SetColumn(h,c);_days.Children.Add(h);}
        DateTime first=_pc.ToDateTime(y,m,1,0,0,0,0);
        int offset=((int)first.DayOfWeek+1)%7;
        int max=_pc.GetDaysInMonth(y,m);
        for(int d=1;d<=max;d++)
        {
            var date=_pc.ToDateTime(y,m,d,0,0,0,0);
            var b=new Button{Content=d.ToString(),Margin=new Thickness(3),FontSize=15,
                Background=date.Date==_selected.Date?new SolidColorBrush(Color.FromRgb(33,100,125)):new SolidColorBrush(Color.FromRgb(23,41,64)),
                Foreground=Brushes.White,BorderBrush=new SolidColorBrush(Color.FromRgb(66,97,127))};
            b.Click+=(_,_)=>{_selected=date;RenderMonth();RenderEvents();};
            int index=offset+d-1;Grid.SetRow(b,1+index/7);Grid.SetColumn(b,index%7);_days.Children.Add(b);
        }
    }
    private string Key()=>$"{_pc.GetYear(_selected):0000}-{_pc.GetMonth(_selected):00}-{_pc.GetDayOfMonth(_selected):00}";
    private void RenderEvents()
    {
        _dateTitle.Text=$"رویدادهای {_pc.GetYear(_selected)}/{_pc.GetMonth(_selected):00}/{_pc.GetDayOfMonth(_selected):00}  ·  {_selected:yyyy-MM-dd}";
        _events.ItemsSource=_db.GetCalendarEvents(Key());
    }
    private void AddEvent()
    {
        var value=_eventText.Text.Trim();if(value.Length==0){MessageBox.Show("متن رویداد را وارد کن.");return;}
        _db.AddCalendarEvent(Key(),value);_eventText.Clear();RenderEvents();
    }
    private void DeleteEvent()
    {
        if(_events.SelectedItem is not CalendarEvent item)return;
        if(MessageBox.Show("این رویداد حذف شود؟","تأیید",MessageBoxButton.YesNo,MessageBoxImage.Warning)!=MessageBoxResult.Yes)return;
        _db.DeleteCalendarEvent(item.Id);RenderEvents();
    }
}
