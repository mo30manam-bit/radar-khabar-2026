package ir.chosenone.qrsaver;

import android.app.*;
import android.os.Bundle;
import android.content.ContentValues;
import android.database.Cursor;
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
    MainActivity.DB db;
    LinearLayout customEventsBox;
    @Override public void onCreate(Bundle b){super.onCreate(b);applyCalendarTheme();db=new MainActivity.DB(this);db.getWritableDatabase();monthCal=persian(new Date());build();CalendarNotificationHelper.initialize(this);requestCalendarNotificationPermission();} void requestCalendarNotificationPermission(){
        if(android.os.Build.VERSION.SDK_INT>=33 && checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)!=android.content.pm.PackageManager.PERMISSION_GRANTED){
            requestPermissions(new String[]{android.Manifest.permission.POST_NOTIFICATIONS},1405);
        }
    }
    @Override public void onRequestPermissionsResult(int requestCode,String[] permissions,int[] grantResults){
        super.onRequestPermissionsResult(requestCode,permissions,grantResults);
        if(requestCode==1405 && grantResults.length>0 && grantResults[0]==android.content.pm.PackageManager.PERMISSION_GRANTED){
            CalendarNotificationHelper.update(this);
        }
    }
    void applyCalendarTheme(){boolean light=getSharedPreferences("qrsaver",MODE_PRIVATE).getBoolean("theme_light",false);if(light){bg=0xfff3f6fa;panel=0xffffffff;panel2=0xffe4edf6;ink=0xff172536;muted=0xff52677e;cyan=0xff087f78;blue=0xff1769aa;}else{bg=0xff080f1b;panel=0xff14243a;panel2=0xff1d3550;ink=0xfff4f8ff;muted=0xffb3c2d4;cyan=0xff21e6c5;blue=0xff55c8ff;}getWindow().setStatusBarColor(bg);getWindow().setNavigationBarColor(bg);getWindow().getDecorView().setSystemUiVisibility(light?(View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR|View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR):0);}
    static Calendar persian(Date d){Calendar c=Calendar.getInstance(new ULocale("fa_IR@calendar=persian"));c.setTime(d);return c;}
    Calendar islamic(Date d){IslamicCalendar c=new IslamicCalendar(new ULocale("ar_SA"));c.setCalculationType(IslamicCalendar.CalculationType.ISLAMIC_UMALQURA);c.setTime(d);return c;}
    static Calendar greg(Date d){com.ibm.icu.util.GregorianCalendar c=new com.ibm.icu.util.GregorianCalendar(com.ibm.icu.util.TimeZone.getDefault());c.setTime(d);return c;}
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
        TextView customTitle=txt("برنامه‌ها و رویدادهای من",16,cyan);customTitle.setTypeface(null,Typeface.BOLD);root.addView(customTitle);
        LinearLayout customEntry=row();
        EditText eventInput=new EditText(this);eventInput.setSingleLine(true);eventInput.setHint("مثلاً بازدید دستگاه خودپرداز");eventInput.setTextColor(ink);eventInput.setHintTextColor(muted);eventInput.setTextSize(14);eventInput.setInputType(InputType.TYPE_CLASS_TEXT);customEntry.addView(eventInput,new LinearLayout.LayoutParams(0,dp(48),1));
        Button addEvent=button("ثبت");addEvent.setOnClickListener(v->{String titleText=eventInput.getText().toString().trim();if(titleText.isEmpty()){error("عنوان رویداد را وارد کن");return;}ContentValues values=new ContentValues();values.put("event_date",eventKey(selected));values.put("title",titleText);db.getWritableDatabase().insert("calendar_events",null,values);eventInput.setText("");showSelected();});customEntry.addView(addEvent,new LinearLayout.LayoutParams(dp(76),dp(48)));root.addView(customEntry);
        customEventsBox=new LinearLayout(this);customEventsBox.setOrientation(1);customEventsBox.setPadding(8,8,8,8);customEventsBox.setBackground(shape(panel,0));root.addView(customEventsBox);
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
        customEventsBox.removeAllViews();
        Cursor userEvents=db.getReadableDatabase().rawQuery("SELECT id,title FROM calendar_events WHERE event_date=? ORDER BY id",new String[]{eventKey(selected)});
        boolean hasCustom=false;
        while(userEvents.moveToNext()){
            hasCustom=true;long eventId=userEvents.getLong(0);String title=userEvents.getString(1);
            LinearLayout line=row();TextView eventText=txt("• "+title,14,ink);eventText.setGravity(Gravity.RIGHT|Gravity.CENTER_VERTICAL);line.addView(eventText,new LinearLayout.LayoutParams(0,-2,1));
            Button remove=button("حذف");remove.setOnClickListener(v->{db.getWritableDatabase().delete("calendar_events","id=?",new String[]{String.valueOf(eventId)});showSelected();});line.addView(remove,new LinearLayout.LayoutParams(dp(70),dp(40)));customEventsBox.addView(line);
        }
        userEvents.close();
        CalendarNotificationHelper.update(this);
        if(!hasCustom)customEventsBox.addView(txt("برای این روز هنوز برنامه‌ای ثبت نشده است.",13,muted));
    }
    static String eventKey(Date d){Calendar p=persian(d);return String.format(Locale.US,"%04d-%02d-%02d",p.get(Calendar.YEAR),p.get(Calendar.MONTH)+1,p.get(Calendar.DAY_OF_MONTH));}
    static java.util.ArrayList<String> events(Date d){
        java.util.ArrayList<String> e=new java.util.ArrayList<>();
        Calendar p=persian(d),g=greg(d);
        int year=p.get(Calendar.YEAR),pm=p.get(Calendar.MONTH)+1,pd=p.get(Calendar.DAY_OF_MONTH);
        int gm=g.get(Calendar.MONTH)+1,gd=g.get(Calendar.DAY_OF_MONTH);
        // Official Iranian calendar data: year 1405, prepared by the Calendar Center
        // of the Institute of Geophysics, University of Tehran.
        if(year==1405){
            int key=pm*100+pd;
            switch(key){
                case 101: e.add("آغاز نوروز و عید سعید فطر (تعطیل)"); break;
                case 102: e.add("عید نوروز و تعطیل عید سعید فطر"); e.add("هجوم مأموران رژیم پهلوی به مدرسه فیضیه قم"); break;
                case 103: e.add("عید نوروز (تعطیل)"); break;
                case 104: e.add("عید نوروز (تعطیل)"); break;
                case 106: e.add("زادروز زرتشت پیامبر"); break;
                case 107: e.add("روز هنرهای نمایشی"); break;
                case 112: e.add("روز جمهوری اسلامی ایران (تعطیل)"); break;
                case 113: e.add("روز طبیعت؛ سیزده‌بدر (تعطیل)"); break;
                case 120: e.add("روز ملی فناوری هسته‌ای؛ شهادت سید مرتضی آوینی؛ روز هنر انقلاب اسلامی"); break;
                case 121: e.add("شهادت امیر سپهبد علی صیاد شیرازی؛ سالروز تأسیس بنیاد مسکن"); break;
                case 125: e.add("شهادت امام جعفر صادق (تعطیل)؛ بزرگداشت عطار نیشابوری"); break;
                case 129: e.add("روز ارتش جمهوری اسلامی و نیروی زمینی"); break;
                case 130: e.add("ولادت حضرت معصومه؛ روز دختران؛ آغاز دهه کرامت"); break;
                case 201: e.add("روز بزرگداشت سعدی؛ روز نثر فارسی؛ روز شهدای ورزشکار"); break;
                case 202: e.add("تأسیس سپاه پاسداران انقلاب اسلامی؛ سالروز اعلام انقلاب فرهنگی"); break;
                case 203: e.add("شهادت سپهبد قرنی؛ بزرگداشت شیخ بهایی؛ روز معمار"); break;
                case 209: e.add("ولادت امام رضا؛ روز شوراها"); break;
                case 210: e.add("روز ملی خلیج فارس"); break;
                case 211: e.add("روز جهانی کار و کارگر"); break;
                case 212: e.add("شهادت استاد مرتضی مطهری؛ روز معلم"); break;
                case 225: e.add("روز پاسداشت زبان فارسی و بزرگداشت فردوسی"); break;
                case 227: e.add("شهادت امام محمدتقی جوادالائمه"); break;
                case 228: e.add("روز ازدواج؛ بزرگداشت حکیم عمر خیام"); break;
                case 230: e.add("روز ملی جمعیت؛ روز شهدای خدمت"); break;
                case 301: e.add("روز بهره‌وری و بهینه‌سازی مصرف؛ بزرگداشت ملاصدرا"); break;
                case 303: e.add("فتح خرمشهر؛ روز مقاومت، ایثار و پیروزی"); break;
                case 304: e.add("روز مقاومت و پایداری؛ روز دزفول"); break;
                case 305: e.add("روز عرفه"); break;
                case 306: e.add("عید سعید قربان (تعطیل)؛ آغاز دهه امامت و ولایت"); break;
                case 311: e.add("ولادت امام علی‌النقی الهادی"); break;
                case 314: e.add("عید غدیر خم (تعطیل)؛ رحلت امام خمینی (تعطیل)"); break;
                case 315: e.add("قیام ۱۵ خرداد (تعطیل)؛ روز جهانی محیط زیست"); break;
                case 320: e.add("روز مباهله؛ روز صنایع دستی و روز ملی فرش"); break;
                case 323: e.add("روز شهدای اقتدار و اتحاد ملی ایران"); break;
                case 326: e.add("آغاز سال ۱۴۴۸ قمری؛ روز شعر و ادبیات آیینی"); break;
                case 327: e.add("روز امر به معروف و نهی از منکر؛ روز جهاد کشاورزی"); break;
                case 329: e.add("درگذشت دکتر علی شریعتی"); break;
                case 331: e.add("شهادت دکتر مصطفی چمران؛ روز بسیج استادان"); break;
                case 401: e.add("روز تبلیغ و اطلاع‌رسانی دینی؛ روز اصناف"); break;
                case 403: e.add("تاسوعای حسینی (تعطیل)"); break;
                case 404: e.add("عاشورای حسینی (تعطیل)"); break;
                case 407: e.add("شهادت آیت‌الله دکتر بهشتی و ۷۲ تن از یاران؛ روز قوه قضائیه"); break;
                case 410: e.add("روز صنعت و معدن"); break;
                case 411: e.add("شهادت آیت‌الله صدوقی"); break;
                case 412: e.add("روز افشای حقوق بشر آمریکایی"); break;
                case 414: e.add("روز قلم"); break;
                case 421: e.add("روز عفاف و حجاب"); break;
                case 422: e.add("روز بزرگداشت خوارزمی؛ روز فناوری اطلاعات"); break;
                case 425: e.add("روز بهزیستی و تأمین اجتماعی"); break;
                case 426: e.add("سالروز تأسیس شورای نگهبان"); break;
                case 431: e.add("شهادت امام حسن مجتبی به روایتی؛ بزرگداشت سلمان فارسی"); break;
                case 504: e.add("بزرگداشت شیخ صفی‌الدین اردبیلی"); break;
                case 505: e.add("سالروز عملیات مرصاد"); break;
                case 508: e.add("بزرگداشت شیخ شهاب‌الدین سهروردی"); break;
                case 509: e.add("روز اهدای خون"); break;
                case 513: e.add("اربعین حسینی (تعطیل)"); break;
                case 514: e.add("صدور فرمان مشروطیت؛ روز حقوق بشر اسلامی و کرامت انسانی"); break;
                case 516: e.add("تشکیل جهاد دانشگاهی"); break;
                case 517: e.add("روز خبرنگار"); break;
                case 518: e.add("روز بزرگداشت شهدای مدافع حرم"); break;
                case 521: e.add("رحلت پیامبر اکرم و شهادت امام حسن مجتبی (تعطیل)"); break;
                case 522: e.add("شهادت امام رضا (تعطیل)"); break;
                case 526: e.add("آغاز بازگشت آزادگان به میهن"); break;
                case 528: e.add("کودتای ۲۸ مرداد"); break;
                case 530: e.add("شهادت امام حسن عسکری و آغاز امامت حضرت ولی‌عصر (تعطیل)"); break;
                case 601: e.add("روز بزرگداشت ابوعلی سینا؛ روز پزشک"); break;
                case 602: e.add("آغاز هفته دولت"); break;
                case 603: e.add("ولادت پیامبر اکرم به روایت اهل سنت؛ آغاز هفته وحدت"); break;
                case 604: e.add("روز کارمند"); break;
                case 605: e.add("بزرگداشت محمدبن زکریای رازی؛ روز داروسازی"); break;
                case 608: e.add("ولادت پیامبر اکرم و امام جعفر صادق؛ روز مبارزه با تروریسم (تعطیل)"); break;
                case 612: e.add("شهادت رئیسعلی دلواری؛ روز مبارزه با استعمار انگلیس"); break;
                case 613: e.add("روز تعاون؛ بزرگداشت ابوریحان بیرونی"); break;
                case 614: e.add("شهادت آیت‌الله قدوسی و سرتیپ وحید دستجردی"); break;
                case 617: e.add("قیام ۱۷ شهریور"); break;
                case 619: e.add("وفات آیت‌الله سیدمحمود طالقانی"); break;
                case 620: e.add("شهادت آیت‌الله مدنی"); break;
                case 621: e.add("روز سینما"); break;
                case 627: e.add("روز شعر و ادب فارسی؛ بزرگداشت شهریار"); break;
                case 631: e.add("وفات حضرت معصومه؛ آغاز جنگ تحمیلی و هفته دفاع مقدس"); break;
                case 701: e.add("روز پرچم"); break;
                case 702: e.add("روز بزرگداشت شهدای منا"); break;
                case 704: e.add("روز سرباز"); break;
                case 705: e.add("شکست حصر آبادان؛ روز گردشگری"); break;
                case 707: e.add("شهادت سرداران دفاع مقدس؛ روز آتش‌نشانی و ایمنی"); break;
                case 708: e.add("روز بزرگداشت مولوی"); break;
                case 713: e.add("هجرت امام خمینی به پاریس؛ روز نیروی انتظامی"); break;
                case 715: e.add("روز روستا و عشایر"); break;
                case 720: e.add("روز بزرگداشت حافظ"); break;
                case 722: e.add("روز جهانی استاندارد"); break;
                case 723: e.add("شهادت آیت‌الله اشرفی اصفهانی؛ روز جهانی نابینایان"); break;
                case 724: e.add("ولادت حضرت زینب؛ روز پرستار"); break;
                case 726: e.add("روز تربیت بدنی و ورزش"); break;
                case 729: e.add("روز صادرات"); break;
                case 801: e.add("روز بزرگداشت ابوالفضل بیهقی"); break;
                case 802: e.add("شهادت حضرت فاطمه زهرا به روایتی"); break;
                case 804: e.add("اعتراض امام خمینی به پذیرش کاپیتولاسیون"); break;
                case 808: e.add("شهادت محمدحسین فهمیده؛ روز نوجوان و بسیج دانش‌آموزی"); break;
                case 810: e.add("شهادت آیت‌الله قاضی طباطبایی"); break;
                case 813: e.add("تسخیر لانه جاسوسی؛ روز دانش‌آموز و مبارزه با استکبار جهانی"); break;
                case 814: e.add("روز فرهنگ عمومی"); break;
                case 819: e.add("روز جهانی علم در خدمت صلح و توسعه"); break;
                case 821: e.add("روز هوافضا"); break;
                case 822: e.add("شهادت حضرت فاطمه زهرا (تعطیل)"); break;
                case 824: e.add("روز کتاب، کتاب‌خوانی و کتابدار؛ بزرگداشت علامه طباطبایی"); break;
                case 830: e.add("روز بزرگداشت ابونصر فارابی؛ روز حکمت و فلسفه"); break;
                case 902: e.add("وفات حضرت ام‌البنین؛ روز تکریم مادران و همسران شهدا"); break;
                case 905: e.add("روز بسیج مستضعفان"); break;
                case 907: e.add("روز نیروی دریایی"); break;
                case 909: e.add("ولادت حضرت فاطمه زهرا؛ روز زن؛ تولد امام خمینی"); break;
                case 910: e.add("شهادت آیت‌الله سید حسن مدرس؛ روز مجلس"); break;
                case 911: e.add("شهادت میرزا کوچک‌خان جنگلی"); break;
                case 912: e.add("روز قانون اساسی جمهوری اسلامی ایران"); break;
                case 916: e.add("روز دانشجو"); break;
                case 919: e.add("تشکیل شورای عالی انقلاب فرهنگی"); break;
                case 920: e.add("ولادت امام محمد باقر؛ شهادت آیت‌الله دستغیب"); break;
                case 922: e.add("شهادت امام علی‌النقی الهادی"); break;
                case 925: e.add("روز پژوهش"); break;
                case 927: e.add("شهادت آیت‌الله محمد مفتح؛ روز وحدت حوزه و دانشگاه"); break;
                case 929: e.add("ولادت امام محمدتقی جوادالائمه"); break;
                case 930: e.add("شب یلدا"); break;
                case 1002: e.add("ولادت امام علی؛ روز پدر (تعطیل)"); break;
                case 1004: e.add("ولادت حضرت عیسی مسیح؛ بزرگداشت رودکی"); break;
                case 1005: e.add("روز ایمنی در برابر زلزله"); break;
                case 1007: e.add("تشکیل نهضت سوادآموزی"); break;
                case 1009: e.add("روز بصیرت و میثاق امت با ولایت"); break;
                case 1011: e.add("آغاز سال میلادی ۲۰۲۷"); break;
                case 1013: e.add("روز جهانی مقاومت؛ شهادت قاسم سلیمانی"); break;
                case 1014: e.add("شهادت امام موسی کاظم"); break;
                case 1016: e.add("مبعث پیامبر اکرم (تعطیل)؛ روز شهدای دانشجو"); break;
                case 1019: e.add("قیام خونین مردم قم"); break;
                case 1020: e.add("شهادت امیرکبیر"); break;
                case 1022: e.add("ولادت امام حسین؛ روز پاسدار"); break;
                case 1023: e.add("ولادت حضرت ابوالفضل؛ روز جانباز"); break;
                case 1024: e.add("ولادت امام زین‌العابدین؛ روز صحیفه سجادیه"); break;
                case 1026: e.add("فرار شاه"); break;
                case 1027: e.add("شهادت نواب صفوی و یاران"); break;
                case 1030: e.add("ولادت حضرت علی‌اکبر؛ روز جوان"); break;
                case 1104: e.add("ولادت حضرت قائم (عج)؛ روز جهانی مستضعفان"); break;
                case 1106: e.add("حماسه مردم آمل؛ بزرگداشت صفی‌الدین ارموی"); break;
                case 1112: e.add("بازگشت امام خمینی به ایران؛ آغاز دهه فجر"); break;
                case 1119: e.add("روز نیروی هوایی"); break;
                case 1122: e.add("پیروزی انقلاب اسلامی ایران و سقوط نظام شاهنشاهی (تعطیل)"); break;
                case 1128: e.add("وفات حضرت خدیجه"); break;
                case 1129: e.add("قیام مردم تبریز"); break;
                case 1203: e.add("ولادت امام حسن مجتبی"); break;
                case 1205: e.add("روز بزرگداشت خواجه نصیرالدین طوسی؛ روز مهندسی"); break;
                case 1206: e.add("شب قدر"); break;
                case 1207: e.add("ضربت خوردن امام علی؛ روز نهج‌البلاغه"); break;
                case 1208: e.add("شب قدر"); break;
                case 1209: e.add("شهادت امام علی (تعطیل)"); break;
                case 1210: e.add("شب قدر"); break;
                case 1214: e.add("روز جهانی قدس"); break;
                case 1215: e.add("روز درختکاری"); break;
                case 1219: e.add("عید سعید فطر (تعطیل)"); break;
                case 1220: e.add("تعطیل عید سعید فطر"); break;
                case 1222: e.add("تأسیس بنیاد شهید؛ روز بزرگداشت شهدا"); break;
                case 1225: e.add("روز بزرگداشت پروین اعتصامی"); break;
                case 1229: e.add("روز ملی شدن صنعت نفت ایران (تعطیل)"); break;
            }
        } else {
            // Do not guess movable religious dates or display an unverified annual list.
            if(pm==1&&pd==1)e.add("نوروز؛ آغاز سال نو خورشیدی");
            if(pm==1&&pd==12)e.add("روز جمهوری اسلامی ایران");
            if(pm==1&&pd==13)e.add("روز طبیعت (سیزده‌بدر)");
            if(pm==3&&pd==14)e.add("رحلت امام خمینی");
            if(pm==3&&pd==15)e.add("قیام ۱۵ خرداد");
            if(pm==6&&pd==31)e.add("آغاز هفته دفاع مقدس");
            if(pm==11&&pd==22)e.add("پیروزی انقلاب اسلامی ایران");
        }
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