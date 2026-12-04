package ir.chosenone.qrsaver;

import android.app.*;
import android.os.Bundle;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import android.widget.*;
import android.text.InputType;
import com.ibm.icu.util.Calendar;
import com.ibm.icu.util.ULocale;
import com.ibm.icu.util.IslamicCalendar;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.TimeZone;

public class CalendarActivity extends Activity {
    int bg=0xff080f1b,panel=0xff14243a,panel2=0xff1d3550,ink=0xfff4f8ff,muted=0xffb3c2d4,cyan=0xff21e6c5,blue=0xff55c8ff;
    final String[] months={"فروردین","اردیبهشت","خرداد","تیر","مرداد","شهریور","مهر","آبان","آذر","دی","بهمن","اسفند"};
    final String[] weekdays={"ش","ی","د","س","چ","پ","ج"};
    Calendar monthCal;
    Date selected=new Date();
    LinearLayout root,grid,eventsBox,monthHeader;
    TextView monthTitle,selectedTitle,datesText;
    @Override public void onCreate(Bundle b){super.onCreate(b);applyCalendarTheme();monthCal=persian(new Date());build();} void applyCalendarTheme(){boolean light=getSharedPreferences("qrsaver",MODE_PRIVATE).getBoolean("theme_light",false);if(light){bg=0xfff3f6fa;panel=0xffffffff;panel2=0xffe4edf6;ink=0xff172536;muted=0xff52677e;cyan=0xff087f78;blue=0xff1769aa;}else{bg=0xff080f1b;panel=0xff14243a;panel2=0xff1d3550;ink=0xfff4f8ff;muted=0xffb3c2d4;cyan=0xff21e6c5;blue=0xff55c8ff;}getWindow().setStatusBarColor(bg);getWindow().setNavigationBarColor(bg);getWindow().getDecorView().setSystemUiVisibility(light?(View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR|View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR):0);}
    Calendar persian(Date d){Calendar c=Calendar.getInstance(new ULocale("fa_IR@calendar=persian"));c.setTime(d);return c;}
    Calendar islamic(Date d){IslamicCalendar c=new IslamicCalendar(new ULocale("ar_SA"));c.setCalculationType(IslamicCalendar.CalculationType.ISLAMIC_UMALQURA);c.setTime(d);return c;}
    Calendar greg(Date d){com.ibm.icu.util.GregorianCalendar c=new com.ibm.icu.util.GregorianCalendar(com.ibm.icu.util.TimeZone.getDefault());c.setTime(d);return c;}
    TextView txt(String s,int size,int color){TextView t=new TextView(this);t.setText(s);t.setTextSize(size);t.setTextColor(color);t.setGravity(Gravity.CENTER);t.setPadding(7,9,7,9);t.setTypeface(Typeface.create("sans-serif",Typeface.NORMAL));return t;}
    GradientDrawable shape(int color,int stroke){GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(16);if(stroke!=0)d.setStroke(1,stroke);return d;}
    int dp(float v){return (int)(v*getResources().getDisplayMetrics().density+0.5f);}
    Button button(String s){Button b=new Button(this);b.setText(s);b.setTextColor(ink);b.setTextSize(13);b.setAllCaps(false);b.setMinHeight(0);b.setMinimumHeight(dp(38));b.setPadding(5,2,5,2);b.setBackground(shape(panel2,0xff35516d));return b;}
    LinearLayout row(){LinearLayout r=new LinearLayout(this);r.setOrientation(0);r.setGravity(Gravity.CENTER_VERTICAL);return r;}
    void build(){
        root=new LinearLayout(this);root.setOrientation(1);root.setPadding(14,8,14,12);root.setBackgroundColor(bg);
        ScrollView sc=new ScrollView(this);sc.setFillViewport(true);sc.setClipToPadding(false);sc.addView(root);setContentView(sc);
        ViewCompat.setOnApplyWindowInsetsListener(root,(view,insets)->{androidx.core.graphics.Insets safe=insets.getInsets(WindowInsetsCompat.Type.systemBars()|WindowInsetsCompat.Type.displayCutout());view.setPadding(14,safe.top+8,14,safe.bottom+12);return insets;});
        ViewCompat.requestApplyInsets(root);
        LinearLayout top=row();Button back=button("بازگشت");back.setOnClickListener(v->finish());top.addView(back,new LinearLayout.LayoutParams(dp(84),dp(40)));TextView title=txt("تقویم هوشمند",18,ink);title.setTypeface(null,Typeface.BOLD);top.addView(title,new LinearLayout.LayoutParams(0,-2,1));View balance=new View(this);top.addView(balance,new LinearLayout.LayoutParams(dp(84),dp(40)));root.addView(top);
        TextView sub=txt("تبدیل تاریخ، مناسبت‌ها و محاسبه فاصله زمانی",14,muted);root.addView(sub);
        monthHeader=row();Button prev=button("ماه قبل");prev.setOnClickListener(v->{monthCal.add(Calendar.MONTH,-1);renderMonth();});monthHeader.addView(prev);
        monthTitle=txt("",17,cyan);monthTitle.setTypeface(null,Typeface.BOLD);monthHeader.addView(monthTitle,new LinearLayout.LayoutParams(0,-2,1));
        Button next=button("ماه بعد");next.setOnClickListener(v->{monthCal.add(Calendar.MONTH,1);renderMonth();});monthHeader.addView(next);root.addView(monthHeader);
        LinearLayout years=row();Button py=button("سال قبل");py.setOnClickListener(v->{monthCal.add(Calendar.YEAR,-1);renderMonth();});years.addView(py);Button ny=button("سال بعد");ny.setOnClickListener(v->{monthCal.add(Calendar.YEAR,1);renderMonth();});years.addView(ny);root.addView(years);
        grid=new LinearLayout(this);grid.setOrientation(1);root.addView(grid);
        selectedTitle=txt("",16,cyan);selectedTitle.setTypeface(null,Typeface.BOLD);root.addView(selectedTitle);
        datesText=txt("",13,ink);root.addView(datesText);
        eventsBox=new LinearLayout(this);eventsBox.setOrientation(1);eventsBox.setPadding(8,8,8,8);eventsBox.setBackground(shape(panel,0));root.addView(eventsBox);
        TextView tools=txt("ابزارهای تاریخ",18,cyan);tools.setTypeface(null,Typeface.BOLD);root.addView(tools);
        Button convert=button("معادل‌سازی شمسی، میلادی و قمری");convert.setOnClickListener(v->showConvert());root.addView(convert,new LinearLayout.LayoutParams(-1,-2));
        LinearLayout actions=row();Button age=button("محاسبه سن");age.setOnClickListener(v->showAge());actions.addView(age,new LinearLayout.LayoutParams(0,-2,1));Button diff=button("فاصله دو تاریخ");diff.setOnClickListener(v->showDifference());actions.addView(diff,new LinearLayout.LayoutParams(0,-2,1));root.addView(actions);
        renderMonth();
    }
    void renderMonth(){
        int y=monthCal.get(Calendar.YEAR),m=monthCal.get(Calendar.MONTH),today=persian(new Date()).get(Calendar.DAY_OF_MONTH);
        monthTitle.setText(months[Math.max(0,Math.min(11,m))]+" "+y);
        grid.removeAllViews();LinearLayout head=row();for(String w:weekdays){TextView t=txt(w,12,muted);head.addView(t,new LinearLayout.LayoutParams(0,-2,1));}grid.addView(head);
        Calendar first=(Calendar)monthCal.clone();first.set(Calendar.DAY_OF_MONTH,1);int offset=first.get(Calendar.DAY_OF_WEEK)%7;int max=monthCal.getActualMaximum(Calendar.DAY_OF_MONTH);int day=1;
        for(int r=0;r<6;r++){LinearLayout line=row();for(int c=0;c<7;c++){int cell=r*7+c;TextView d;if(cell<offset||day>max){d=txt("",12,muted);}else{final int n=day++;d=txt(String.valueOf(n),13,ink);d.setPadding(0,0,0,0);d.setMinHeight(dp(50));d.setBackground(shape((n==persian(selected).get(Calendar.DAY_OF_MONTH)&&y==persian(selected).get(Calendar.YEAR)&&m==persian(selected).get(Calendar.MONTH))?panel2:panel, (n==today&&y==persian(new Date()).get(Calendar.YEAR)&&m==persian(new Date()).get(Calendar.MONTH))?cyan:blue));d.setClickable(true);d.setFocusable(true);d.setOnClickListener(v->{Calendar pick=(Calendar)monthCal.clone();pick.set(Calendar.DAY_OF_MONTH,n);selected=pick.getTime();monthCal.setTime(selected);renderMonth();});}line.addView(d,new LinearLayout.LayoutParams(0,50,1));}grid.addView(line);if(day>max)break;}
        showSelected();
    }
    String fmt(Date d,String pattern){return new SimpleDateFormat(pattern,Locale.US).format(d);}
    String dateSummary(Date d){
        Calendar p=persian(d),h=islamic(d),g=greg(d);
        return "شمسی: "+p.get(Calendar.YEAR)+"/"+two(p.get(Calendar.MONTH)+1)+"/"+two(p.get(Calendar.DAY_OF_MONTH))+
        "\nمیلادی: "+g.get(Calendar.YEAR)+"/"+two(g.get(Calendar.MONTH)+1)+"/"+two(g.get(Calendar.DAY_OF_MONTH))+
        "\nقمری (اُم‌القری): "+h.get(Calendar.YEAR)+"/"+two(h.get(Calendar.MONTH)+1)+"/"+two(h.get(Calendar.DAY_OF_MONTH));
    }
    String two(int n){return n<10?"0"+n:String.valueOf(n);}
    void showSelected(){
        Calendar p=persian(selected);selectedTitle.setText("انتخاب‌شده: "+p.get(Calendar.DAY_OF_MONTH)+" "+months[p.get(Calendar.MONTH)]+" "+p.get(Calendar.YEAR));
        datesText.setText(dateSummary(selected));eventsBox.removeAllViews();
        java.util.ArrayList<String> ev=events(selected);
        if(ev.isEmpty())ev.add("برای این روز رویداد ثبت‌شده‌ای در فهرست آفلاین وجود ندارد.");
        for(String e:ev){TextView t=txt("• "+e,15,ink);t.setGravity(Gravity.RIGHT|Gravity.CENTER_VERTICAL);eventsBox.addView(t);}
    }
    java.util.ArrayList<String> events(Date d){
        java.util.ArrayList<String> e=new java.util.ArrayList<>();Calendar p=persian(d),g=greg(d);
        int pm=p.get(Calendar.MONTH)+1,pd=p.get(Calendar.DAY_OF_MONTH),gm=g.get(Calendar.MONTH)+1,gd=g.get(Calendar.DAY_OF_MONTH);Calendar h=islamic(d);int hm=h.get(Calendar.MONTH)+1,hd=h.get(Calendar.DAY_OF_MONTH);
        if(pm==1&&pd==1)e.add("نوروز؛ آغاز سال نو خورشیدی");
        if(pm==1&&pd==2)e.add("نوروز؛ تعطیلات آغاز سال");
        if(pm==1&&pd==3)e.add("نوروز؛ تعطیلات آغاز سال");
        if(pm==1&&pd==4)e.add("نوروز؛ تعطیلات آغاز سال");
        if(pm==1&&pd==12)e.add("روز جمهوری اسلامی ایران");
        if(pm==1&&pd==13)e.add("روز طبیعت (سیزده‌بدر)");
        if(pm==2&&pd==1)e.add("روز بزرگداشت سعدی");
        if(pm==2&&pd==25)e.add("روز بزرگداشت فردوسی");
        if(pm==3&&pd==14)e.add("رحلت امام خمینی (مناسبت رسمی ایران)");
        if(pm==3&&pd==15)e.add("قیام ۱۵ خرداد");
        if(pm==6&&pd==31)e.add("آغاز هفته دفاع مقدس");
        if(pm==7&&pd==13)e.add("روز نیروی انتظامی");
        if(pm==9&&pd==16)e.add("روز دانشجو");
        if(pm==10&&pd==22)e.add("پیروزی انقلاب اسلامی");
        if(pm==11&&pd==22)e.add("روز بزرگداشت شهدا");
        if(hm==1&&hd==1)e.add("آغاز سال قمری (اُم‌القری)");
        if(hm==1&&hd==10)e.add("عاشورای حسینی");
        if(hm==3&&hd==12)e.add("میلاد پیامبر اسلام (بر پایه تقویم اُم‌القری)");
        if(hm==7&&hd==27)e.add("مبعث پیامبر اسلام (بر پایه تقویم اُم‌القری)");
        if(hm==8&&hd==15)e.add("نیمه شعبان");
        if(hm==9&&hd==1)e.add("آغاز ماه رمضان (اُم‌القری)");
        if(hm==9&&hd==27)e.add("شب قدر؛ مناسبت تقویمی تقریبی");
        if(hm==10&&hd==1)e.add("عید فطر (اُم‌القری)");
        if(hm==12&&hd==9)e.add("روز عرفه (اُم‌القری)");
        if(hm==12&&hd==10)e.add("عید قربان (اُم‌القری)");
        if(hm==12&&hd==18)e.add("عید غدیر خم (اُم‌القری)");
        if(gm==1&&gd==1)e.add("آغاز سال میلادی");
        if(gm==3&&gd==8)e.add("روز جهانی زن");
        if(gm==4&&gd==22)e.add("روز زمین");
        if(gm==5&&gd==1)e.add("روز جهانی کارگر");
        if(gm==6&&gd==5)e.add("روز جهانی محیط زیست");
        if(gm==9&&gd==21)e.add("روز جهانی صلح");
        if(gm==10&&gd==31)e.add("روز جهانی شهرها");
        if(gm==12&&gd==10)e.add("روز جهانی حقوق بشر");
        return e;
    }
    class DateParts { Spinner year,month,day; String type; LinearLayout view; }
    class TimeParts { Spinner hour,minute; LinearLayout view; }
    Calendar calendarFor(String type){if("شمسی".equals(type))return Calendar.getInstance(new ULocale("fa_IR@calendar=persian"));if("قمری".equals(type)){IslamicCalendar h=new IslamicCalendar(new ULocale("ar_SA"));h.setCalculationType(IslamicCalendar.CalculationType.ISLAMIC_UMALQURA);return h;}return new com.ibm.icu.util.GregorianCalendar(com.ibm.icu.util.TimeZone.getDefault());}
    String[] monthNames(String type){if("شمسی".equals(type))return months;if("قمری".equals(type))return new String[]{"محرم","صفر","ربیع‌الاول","ربیع‌الثانی","جمادی‌الاول","جمادی‌الثانی","رجب","شعبان","رمضان","شوال","ذی‌القعده","ذی‌الحجه"};return new String[]{"ژانویه","فوریه","مارس","آوریل","مه","ژوئن","ژوئیه","اوت","سپتامبر","اکتبر","نوامبر","دسامبر"};}
    Spinner list(String[] values){Spinner s=new Spinner(this);ArrayAdapter<String>a=new ArrayAdapter<String>(this,android.R.layout.simple_spinner_item,values){View make(String value,View convert,android.view.ViewGroup parent,boolean drop){TextView t=convert instanceof TextView?(TextView)convert:new TextView(CalendarActivity.this);t.setText(value);t.setTextSize(drop?18:17);t.setTextColor(ink);t.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));t.setGravity(Gravity.CENTER_VERTICAL|Gravity.RIGHT);t.setPadding(dp(16),dp(10),dp(16),dp(10));t.setMinHeight(dp(drop?52:50));return t;}@Override public View getView(int p,View v,android.view.ViewGroup parent){return make(getItem(p),v,parent,false);}@Override public View getDropDownView(int p,View v,android.view.ViewGroup parent){TextView t=(TextView)make(getItem(p),v,parent,true);t.setBackgroundColor(panel2);return t;}};s.setAdapter(a);s.setBackground(shape(panel2,blue));s.setPadding(dp(8),dp(3),dp(8),dp(3));return s;}
    String[] nums(int from,int to){String[] a=new String[to-from+1];for(int i=0;i<a.length;i++)a[i]=String.valueOf(from+i);return a;}
    DateParts dateParts(String type,Date initial){DateParts p=new DateParts();p.type=type;p.view=form();Calendar c=calendarFor(type);c.setTime(initial);int year=c.get(Calendar.YEAR),month=c.get(Calendar.MONTH),day=c.get(Calendar.DAY_OF_MONTH);int base=year-100;
        p.year=list(nums(base,year+100));p.month=list(monthNames(type));p.day=list(nums(1,31));p.year.setSelection(100);p.month.setSelection(month);p.day.setSelection(day-1);
        p.view.addView(txt("سال",14,muted));p.view.addView(p.year);p.view.addView(txt("ماه",14,muted));p.view.addView(p.month);p.view.addView(txt("روز",14,muted));p.view.addView(p.day);
        Runnable update=()->{try{Calendar x=calendarFor(type);x.clear();x.set(Calendar.YEAR,Integer.parseInt(p.year.getSelectedItem().toString()));x.set(Calendar.MONTH,p.month.getSelectedItemPosition());x.set(Calendar.DAY_OF_MONTH,1);int max=x.getActualMaximum(Calendar.DAY_OF_MONTH);int old=p.day.getSelectedItemPosition()+1;ArrayAdapter<String>a=new ArrayAdapter<>(this,android.R.layout.simple_spinner_item,nums(1,max));a.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);p.day.setAdapter(a);p.day.setSelection(Math.min(old,max)-1);}catch(Exception ignored){}};
        p.year.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener(){public void onItemSelected(android.widget.AdapterView<?> a,View v,int pos,long id){update.run();}public void onNothingSelected(android.widget.AdapterView<?> a){}});
        p.month.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener(){public void onItemSelected(android.widget.AdapterView<?> a,View v,int pos,long id){update.run();}public void onNothingSelected(android.widget.AdapterView<?> a){}});
        update.run();return p;}
    long dateValue(DateParts p,int hour,int minute){Calendar c=calendarFor(p.type);c.clear();c.setLenient(false);c.set(Integer.parseInt(p.year.getSelectedItem().toString()),p.month.getSelectedItemPosition(),p.day.getSelectedItemPosition()+1,hour,minute,0);return c.getTimeInMillis();}
    TimeParts timeParts(int h,int m){TimeParts t=new TimeParts();t.view=form();t.hour=list(nums(0,23));t.minute=list(nums(0,59));t.hour.setSelection(h);t.minute.setSelection(m);t.view.addView(txt("ساعت",14,muted));t.view.addView(t.hour);t.view.addView(txt("دقیقه",14,muted));t.view.addView(t.minute);return t;}
    int[] clock(Date d){java.util.Calendar c=java.util.Calendar.getInstance();c.setTime(d);return new int[]{c.get(java.util.Calendar.HOUR_OF_DAY),c.get(java.util.Calendar.MINUTE)};}
    String digits(String s){if(s==null)return "";StringBuilder b=new StringBuilder();for(int i=0;i<s.length();i++){char c=s.charAt(i);if(c>='۰'&&c<='۹')c=(char)('0'+c-'۰');else if(c>='٠'&&c<='٩')c=(char)('0'+c-'٠');b.append(c);}return b.toString();}
    long parse(String value,String type,String time){
        String[] a=digits(value).trim().replace('/','-').split("-");if(a.length!=3)throw new IllegalArgumentException("تاریخ را به شکل سال/ماه/روز وارد کن");
        int y=Integer.parseInt(a[0]),m=Integer.parseInt(a[1])-1,day=Integer.parseInt(a[2]);int hh=0,mm=0;
        if(time!=null&&!time.trim().isEmpty()){String[] t=digits(time).trim().split(":");if(t.length!=2)throw new IllegalArgumentException("ساعت را به شکل ساعت:دقیقه وارد کن");hh=Integer.parseInt(t[0]);mm=Integer.parseInt(t[1]);if(hh<0||hh>23||mm<0||mm>59)throw new IllegalArgumentException("ساعت نامعتبر است");}
        Calendar c;
        if("شمسی".equals(type))c=Calendar.getInstance(new ULocale("fa_IR@calendar=persian"));
        else if("قمری".equals(type)){IslamicCalendar h=new IslamicCalendar(new ULocale("ar_SA"));h.setCalculationType(IslamicCalendar.CalculationType.ISLAMIC_UMALQURA);c=h;}
        else c=new com.ibm.icu.util.GregorianCalendar(com.ibm.icu.util.TimeZone.getDefault());
        c.clear();c.setLenient(false);c.set(y,m,day,hh,mm,0);return c.getTimeInMillis();
    }
    void showConvert(){
        LinearLayout box=form();Spinner type=spinner(new String[]{"شمسی","میلادی","قمری"});box.addView(type);
        final DateParts[] parts={dateParts("شمسی",selected)};box.addView(parts[0].view);
        type.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener(){public void onItemSelected(android.widget.AdapterView<?> a,View v,int pos,long id){box.removeView(parts[0].view);parts[0]=dateParts(type.getSelectedItem().toString(),selected);box.addView(parts[0].view);}public void onNothingSelected(android.widget.AdapterView<?> a){}});
        new AlertDialog.Builder(this).setTitle("معادل‌سازی تاریخ").setView(box).setPositiveButton("تبدیل",(d,w)->{try{long ms=dateValue(parts[0],0,0);new AlertDialog.Builder(this).setTitle("تاریخ‌های معادل").setMessage(dateSummary(new Date(ms))).setPositiveButton("بستن",null).show();}catch(Exception ex){error(ex.getMessage());}}).setNegativeButton("انصراف",null).show();
    }
    void showAge(){
        LinearLayout box=form();Spinner type=spinner(new String[]{"شمسی","میلادی","قمری"});box.addView(type);
        final DateParts[] birth={dateParts("شمسی",new Date(0))},target={dateParts("شمسی",new Date())};box.addView(txt("تاریخ تولد",13,cyan));box.addView(birth[0].view);box.addView(txt("تاریخ محاسبه (امروز به‌صورت پیش‌فرض)",13,cyan));box.addView(target[0].view);
        type.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener(){public void onItemSelected(android.widget.AdapterView<?> a,View v,int pos,long id){String t=type.getSelectedItem().toString();box.removeView(birth[0].view);box.removeView(target[0].view);birth[0]=dateParts(t,new Date(0));target[0]=dateParts(t,new Date());int bi=box.indexOfChild(box.getChildAt(1));box.addView(birth[0].view,2);box.addView(target[0].view,4);}public void onNothingSelected(android.widget.AdapterView<?> a){}});
        new AlertDialog.Builder(this).setTitle("محاسبه سن").setView(box).setPositiveButton("محاسبه",(d,w)->{try{long b=dateValue(birth[0],0,0),end=dateValue(target[0],0,0);if(end<b)throw new IllegalArgumentException("تاریخ محاسبه قبل از تولد است");Calendar a=persian(new Date(b)),z=persian(new Date(end));int yy=z.get(Calendar.YEAR)-a.get(Calendar.YEAR),mm=z.get(Calendar.MONTH)-a.get(Calendar.MONTH),dd=z.get(Calendar.DAY_OF_MONTH)-a.get(Calendar.DAY_OF_MONTH);if(dd<0){z.add(Calendar.MONTH,-1);dd+=z.getActualMaximum(Calendar.DAY_OF_MONTH);}if(mm<0){mm+=12;yy--;}new AlertDialog.Builder(this).setTitle("نتیجه سن").setMessage(yy+" سال و "+mm+" ماه و "+dd+" روز\\n\\n"+dateSummary(new Date(b))).setPositiveButton("بستن",null).show();}catch(Exception ex){error(ex.getMessage());}}).setNegativeButton("انصراف",null).show();
    }
    void showDifference(){
        LinearLayout box=form();Spinner type=spinner(new String[]{"شمسی","میلادی","قمری"});box.addView(type);
        final DateParts[] first={dateParts("شمسی",new Date())},second={dateParts("شمسی",new Date())};final TimeParts[] t1={timeParts(0,0)},t2={timeParts(0,0)};
        box.addView(txt("تاریخ شروع",13,cyan));box.addView(first[0].view);box.addView(txt("زمان شروع",13,cyan));box.addView(t1[0].view);box.addView(txt("تاریخ پایان",13,cyan));box.addView(second[0].view);box.addView(txt("زمان پایان",13,cyan));box.addView(t2[0].view);
        type.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener(){public void onItemSelected(android.widget.AdapterView<?> a,View v,int pos,long id){String t=type.getSelectedItem().toString();for(DateParts p:new DateParts[]{first[0],second[0]})box.removeView(p.view);first[0]=dateParts(t,new Date());second[0]=dateParts(t,new Date());box.removeView(t1[0].view);box.removeView(t2[0].view);t1[0]=timeParts(0,0);t2[0]=timeParts(0,0);int n=box.getChildCount();box.addView(first[0].view,2);box.addView(t1[0].view,4);box.addView(second[0].view,6);box.addView(t2[0].view,8);}public void onNothingSelected(android.widget.AdapterView<?> a){}});
        new AlertDialog.Builder(this).setTitle("فاصله بین دو تاریخ").setView(box).setPositiveButton("محاسبه",(d,w)->{try{long a=dateValue(first[0],t1[0].hour.getSelectedItemPosition(),t1[0].minute.getSelectedItemPosition());long b=dateValue(second[0],t2[0].hour.getSelectedItemPosition(),t2[0].minute.getSelectedItemPosition());long delta=Math.abs(b-a)/1000L;long days=delta/86400,hours=(delta%86400)/3600,mins=(delta%3600)/60,secs=delta%60;new AlertDialog.Builder(this).setTitle("فاصله زمانی").setMessage(days+" روز، "+hours+" ساعت، "+mins+" دقیقه و "+secs+" ثانیه").setPositiveButton("بستن",null).show();}catch(Exception ex){error(ex.getMessage());}}).setNegativeButton("انصراف",null).show();
    }
    LinearLayout form(){LinearLayout l=new LinearLayout(this);l.setOrientation(1);l.setPadding(12,12,12,10);return l;}
    Spinner spinner(String[] values){Spinner s=list(values);return s;}
    void error(String m){new AlertDialog.Builder(this).setMessage(m==null?"اطلاعات واردشده معتبر نیست":m).setPositiveButton("باشه",null).show();}
}