package ir.chosenone.qrsaver;

import android.app.*;
import android.os.Bundle;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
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
    final int bg=0xff0b1220,panel=0xff15243a,panel2=0xff1b304c,ink=0xfff1f7ff,muted=0xff9bb0c9,cyan=0xff16e0c2,blue=0xff42c8ff;
    final String[] months={"فروردین","اردیبهشت","خرداد","تیر","مرداد","شهریور","مهر","آبان","آذر","دی","بهمن","اسفند"};
    final String[] weekdays={"ش","ی","د","س","چ","پ","ج"};
    Calendar monthCal;
    Date selected=new Date();
    LinearLayout root,grid,eventsBox,monthHeader;
    TextView monthTitle,selectedTitle,datesText;
    @Override public void onCreate(Bundle b){super.onCreate(b);getWindow().setStatusBarColor(bg);getWindow().setNavigationBarColor(bg);monthCal=persian(new Date());build();}
    Calendar persian(Date d){Calendar c=Calendar.getInstance(new ULocale("fa_IR@calendar=persian"));c.setTime(d);return c;}
    Calendar islamic(Date d){IslamicCalendar c=new IslamicCalendar(new ULocale("ar_SA"));c.setCalculationType(IslamicCalendar.CalculationType.ISLAMIC_UMALQURA);c.setTime(d);return c;}
    Calendar greg(Date d){com.ibm.icu.util.GregorianCalendar c=new com.ibm.icu.util.GregorianCalendar(com.ibm.icu.util.TimeZone.getDefault());c.setTime(d);return c;}
    TextView txt(String s,int size,int color){TextView t=new TextView(this);t.setText(s);t.setTextSize(size);t.setTextColor(color);t.setGravity(Gravity.CENTER);t.setPadding(5,7,5,7);return t;}
    GradientDrawable shape(int color,int stroke){GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(16);if(stroke!=0)d.setStroke(1,stroke);return d;}
    Button button(String s){Button b=new Button(this);b.setText(s);b.setTextColor(ink);b.setTextSize(12);b.setAllCaps(false);b.setMinHeight(0);b.setPadding(7,4,7,4);b.setBackground(shape(panel2,0xff35516d));return b;}
    LinearLayout row(){LinearLayout r=new LinearLayout(this);r.setOrientation(0);r.setGravity(Gravity.CENTER_VERTICAL);return r;}
    void build(){
        root=new LinearLayout(this);root.setOrientation(1);root.setPadding(14,12,14,18);root.setBackgroundColor(bg);
        ScrollView sc=new ScrollView(this);sc.addView(root);setContentView(sc);
        LinearLayout top=row();Button back=button("‹ بازگشت");back.setOnClickListener(v->finish());top.addView(back);TextView title=txt("تقویم هوشمند",20,ink);title.setTypeface(null,Typeface.BOLD);top.addView(title,new LinearLayout.LayoutParams(0,-2,1));root.addView(top);
        TextView sub=txt("تبدیل تاریخ، مناسبت‌ها و محاسبه فاصله زمانی",12,muted);root.addView(sub);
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
        for(int r=0;r<6;r++){LinearLayout line=row();for(int c=0;c<7;c++){int cell=r*7+c;TextView d;if(cell<offset||day>max){d=txt("",12,muted);}else{final int n=day++;d=txt(String.valueOf(n),13,ink);if(n==today&&y==persian(new Date()).get(Calendar.YEAR)&&m==persian(new Date()).get(Calendar.MONTH))d.setBackground(shape(0xff24435a,cyan));d.setOnClickListener(v->{Calendar pick=(Calendar)monthCal.clone();pick.set(Calendar.DAY_OF_MONTH,n);selected=pick.getTime();showSelected();});}line.addView(d,new LinearLayout.LayoutParams(0,42,1));}grid.addView(line);if(day>max)break;}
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
        for(String e:ev){TextView t=txt("• "+e,13,ink);t.setGravity(Gravity.RIGHT|Gravity.CENTER_VERTICAL);eventsBox.addView(t);}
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
    EditText field(String hint){EditText e=new EditText(this);e.setSingleLine(true);e.setTextColor(ink);e.setHintTextColor(muted);e.setHint(hint);e.setTextSize(15);e.setInputType(InputType.TYPE_CLASS_TEXT);e.setPadding(12,7,12,7);e.setBackground(shape(panel2,0xff35516d));return e;}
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
        LinearLayout box=form();Spinner type=spinner(new String[]{"شمسی","میلادی","قمری"});box.addView(type);EditText date=field("مثلاً 1403/01/01");box.addView(date);
        new AlertDialog.Builder(this).setTitle("معادل‌سازی تاریخ").setView(box).setPositiveButton("تبدیل",(d,w)->{try{long ms=parse(date.getText().toString(),type.getSelectedItem().toString(),"");new AlertDialog.Builder(this).setTitle("تاریخ‌های معادل").setMessage(dateSummary(new Date(ms))).setPositiveButton("بستن",null).show();}catch(Exception ex){error(ex.getMessage());}}).setNegativeButton("انصراف",null).show();
    }
    void showAge(){
        LinearLayout box=form();Spinner type=spinner(new String[]{"شمسی","میلادی","قمری"});box.addView(type);EditText birth=field("تاریخ تولد؛ مثال 1375/05/20");box.addView(birth);EditText target=field("تاریخ محاسبه (خالی = امروز)");box.addView(target);
        new AlertDialog.Builder(this).setTitle("محاسبه سن").setView(box).setPositiveButton("محاسبه",(d,w)->{try{String t=type.getSelectedItem().toString();long b=parse(birth.getText().toString(),t,"");long end=target.getText().toString().trim().isEmpty()?System.currentTimeMillis():parse(target.getText().toString(),t,"");if(end<b)throw new IllegalArgumentException("تاریخ محاسبه قبل از تولد است");Calendar a=persian(new Date(b)),z=persian(new Date(end));int yy=z.get(Calendar.YEAR)-a.get(Calendar.YEAR),mm=z.get(Calendar.MONTH)-a.get(Calendar.MONTH),dd=z.get(Calendar.DAY_OF_MONTH)-a.get(Calendar.DAY_OF_MONTH);if(dd<0){z.add(Calendar.MONTH,-1);dd+=z.getActualMaximum(Calendar.DAY_OF_MONTH);}if(mm<0){mm+=12;yy--;}new AlertDialog.Builder(this).setTitle("نتیجه سن").setMessage(yy+" سال و "+mm+" ماه و "+dd+" روز\n\n"+dateSummary(new Date(b))).setPositiveButton("بستن",null).show();}catch(Exception ex){error(ex.getMessage());}}).setNegativeButton("انصراف",null).show();
    }
    void showDifference(){
        LinearLayout box=form();Spinner type=spinner(new String[]{"شمسی","میلادی","قمری"});box.addView(type);EditText d1=field("تاریخ شروع: سال/ماه/روز");box.addView(d1);EditText t1=field("ساعت شروع (اختیاری؛ 00:00)");box.addView(t1);EditText d2=field("تاریخ پایان: سال/ماه/روز");box.addView(d2);EditText t2=field("ساعت پایان (اختیاری؛ 00:00)");box.addView(t2);
        new AlertDialog.Builder(this).setTitle("فاصله بین دو تاریخ").setView(box).setPositiveButton("محاسبه",(d,w)->{try{long a=parse(d1.getText().toString(),type.getSelectedItem().toString(),t1.getText().toString());long b=parse(d2.getText().toString(),type.getSelectedItem().toString(),t2.getText().toString());long delta=Math.abs(b-a)/1000L;long days=delta/86400,hours=(delta%86400)/3600,mins=(delta%3600)/60,secs=delta%60;new AlertDialog.Builder(this).setTitle("فاصله زمانی").setMessage(days+" روز، "+hours+" ساعت، "+mins+" دقیقه و "+secs+" ثانیه").setPositiveButton("بستن",null).show();}catch(Exception ex){error(ex.getMessage());}}).setNegativeButton("انصراف",null).show();
    }
    LinearLayout form(){LinearLayout l=new LinearLayout(this);l.setOrientation(1);l.setPadding(10,8,10,4);return l;}
    Spinner spinner(String[] values){Spinner s=new Spinner(this);ArrayAdapter<String>a=new ArrayAdapter<>(this,android.R.layout.simple_spinner_dropdown_item,values);s.setAdapter(a);return s;}
    void error(String m){new AlertDialog.Builder(this).setMessage(m==null?"اطلاعات واردشده معتبر نیست":m).setPositiveButton("باشه",null).show();}
}