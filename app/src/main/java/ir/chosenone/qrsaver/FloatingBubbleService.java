package ir.chosenone.qrsaver;

import android.app.*;
import android.content.*;
import android.graphics.PixelFormat;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.*;
import android.provider.Settings;
import android.view.*;
import android.widget.*;
import android.graphics.Color;

public class FloatingBubbleService extends Service {
    public static final String ACTION_STOP="ir.chosenone.qrsaver.STOP_BUBBLE";
    private static final String CHANNEL="qc_background_bubble";
    private static final int NOTIFICATION_ID=7101;
    private WindowManager windowManager;
    private LinearLayout root,panel;
    private TextView bubble;
    private WindowManager.LayoutParams params;
    private boolean attached=false,expanded=false,dragged=false;
    private float downX,downY,startX,startY;

    @Override public void onCreate(){
        super.onCreate();
        createChannel();
        windowManager=(WindowManager)getSystemService(WINDOW_SERVICE);
    }

    @Override public int onStartCommand(Intent intent,int flags,int startId){
        if(intent!=null&&ACTION_STOP.equals(intent.getAction())){
            getSharedPreferences("qrsaver",MODE_PRIVATE).edit().putBoolean("bubble_enabled",false).apply();
            stopSelf();return START_NOT_STICKY;
        }
        if(Build.VERSION.SDK_INT>=23&&!Settings.canDrawOverlays(this)){stopSelf();return START_NOT_STICKY;}
        Notification notification=makeNotification();
        if(Build.VERSION.SDK_INT>=34){
            startForeground(NOTIFICATION_ID,notification,android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
        }else startForeground(NOTIFICATION_ID,notification);
        if(!attached)showBubble();
        return START_STICKY;
    }

    private void createChannel(){
        if(Build.VERSION.SDK_INT>=26){
            NotificationChannel channel=new NotificationChannel(CHANNEL,"QC من · حباب شناور",NotificationManager.IMPORTANCE_LOW);
            channel.setDescription("اعلان دائمی برای دسترسی سریع به حباب شناور QC من");
            NotificationManager manager=(NotificationManager)getSystemService(NOTIFICATION_SERVICE);
            manager.createNotificationChannel(channel);
        }
    }

    private Notification makeNotification(){
        Intent open=new Intent(this,MainActivity.class);
        open.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TOP|Intent.FLAG_ACTIVITY_SINGLE_TOP);
        PendingIntent content=PendingIntent.getActivity(this,7102,open,PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
        Intent stop=new Intent(this,FloatingBubbleService.class);stop.setAction(ACTION_STOP);
        PendingIntent stopAction=PendingIntent.getService(this,7103,stop,PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
        Notification.Builder b=Build.VERSION.SDK_INT>=26?new Notification.Builder(this,CHANNEL):new Notification.Builder(this);
        b.setSmallIcon(android.R.drawable.ic_menu_camera).setContentTitle("QC من در پس‌زمینه فعال است")
         .setContentText("برای تقویم، اسکن یا آرشیو، حباب شناور را لمس کن")
         .setOngoing(true).setContentIntent(content).addAction(android.R.drawable.ic_menu_close_clear_cancel,"خاموش کردن حباب",stopAction);
        return b.build();
    }

    private GradientDrawable shape(int color,int radius){
        GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(radius);return d;
    }

    private TextView menuButton(String title){
        TextView t=new TextView(this);t.setText(title);t.setTextColor(Color.WHITE);t.setTextSize(13);
        t.setTypeface(Typeface.DEFAULT,Typeface.BOLD);t.setGravity(Gravity.CENTER);
        t.setPadding(16,12,16,12);t.setBackground(shape(0xff20364f,18));
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.bottomMargin=6;panel.addView(t,lp);return t;
    }

    private void showBubble(){
        try{
            root=new LinearLayout(this);root.setOrientation(LinearLayout.HORIZONTAL);root.setGravity(Gravity.CENTER_VERTICAL);
            root.setPadding(7,7,7,7);root.setBackground(shape(0xee10243a,24));
            panel=new LinearLayout(this);panel.setOrientation(LinearLayout.VERTICAL);panel.setPadding(7,7,7,7);
            panel.setVisibility(View.GONE);
            TextView calendar=menuButton("تقویم امروز");
            calendar.setOnClickListener(v->launchCalendar());
            TextView open=menuButton("باز کردن QC BANK");
            open.setOnClickListener(v->launch(false));
            TextView scan=menuButton("اسکن سریع QR / بارکد");
            scan.setOnClickListener(v->launch(true));
            TextView close=menuButton("خاموش کردن حباب");
            close.setOnClickListener(v->{getSharedPreferences("qrsaver",MODE_PRIVATE).edit().putBoolean("bubble_enabled",false).apply();stopSelf();});
            root.addView(panel,new LinearLayout.LayoutParams(220,-2));
            bubble=new TextView(this);bubble.setText("QC");bubble.setTextColor(0xff06202a);bubble.setTextSize(16);
            bubble.setTypeface(Typeface.DEFAULT,Typeface.BOLD);bubble.setGravity(Gravity.CENTER);
            bubble.setBackground(shape(0xff35d6c1,100));root.addView(bubble,new LinearLayout.LayoutParams(54,54));
            bubble.setOnTouchListener((v,event)->{
                switch(event.getAction()){
                    case MotionEvent.ACTION_DOWN:
                        dragged=false;downX=event.getRawX();downY=event.getRawY();startX=params.x;startY=params.y;return true;
                    case MotionEvent.ACTION_MOVE:
                        float dx=event.getRawX()-downX,dy=event.getRawY()-downY;
                        if(Math.abs(dx)>7||Math.abs(dy)>7)dragged=true;
                        if(dragged){params.x=(int)(startX-dx);params.y=(int)(startY+dy);try{windowManager.updateViewLayout(root,params);}catch(Exception ignored){}}
                        return true;
                    case MotionEvent.ACTION_UP:
                        if(!dragged)toggleMenu();return true;
                }
                return true;
            });
            int type=Build.VERSION.SDK_INT>=26?WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY:WindowManager.LayoutParams.TYPE_PHONE;
            params=new WindowManager.LayoutParams(WindowManager.LayoutParams.WRAP_CONTENT,WindowManager.LayoutParams.WRAP_CONTENT,type,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE|WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT);
            params.gravity=Gravity.TOP|Gravity.RIGHT;params.x=18;params.y=280;
            windowManager.addView(root,params);attached=true;
        }catch(Exception e){stopSelf();}
    }

    private void toggleMenu(){
        expanded=!expanded;
        if(panel!=null)panel.setVisibility(expanded?View.VISIBLE:View.GONE);
    }

    private void launchCalendar(){
        Intent i=new Intent(this,CalendarActivity.class);
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TOP);
        startActivity(i);
        if(panel!=null){expanded=false;panel.setVisibility(View.GONE);}
    }

    private void launch(boolean scan){
        Intent i=new Intent(this,MainActivity.class);
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TOP|Intent.FLAG_ACTIVITY_SINGLE_TOP);
        if(scan)i.putExtra("quick_scan",true);
        startActivity(i);
    }

    @Override public void onDestroy(){
        if(attached&&root!=null){try{windowManager.removeView(root);}catch(Exception ignored){}}
        attached=false;stopForeground(true);super.onDestroy();
    }
    @Override public IBinder onBind(Intent intent){return null;}
}
