package ir.chosenone.qrsaver;

import android.Manifest;
import android.app.AlarmManager;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.os.Build;
import androidx.core.app.NotificationCompat;
import java.util.ArrayList;
import java.util.Date;
import java.util.Locale;

public final class CalendarNotificationHelper {
    private static final String CHANNEL_ID = "qc_bank_daily_calendar";
    private static final int NOTIFICATION_ID = 14051;
    private static final int ALARM_REQUEST = 14052;
    public static final String ACTION_NOTIFICATION_DISMISSED = "ir.chosenone.qrsaver.CALENDAR_NOTIFICATION_DISMISSED";

    private CalendarNotificationHelper() {}

    public static void initialize(Context context) {
        createChannel(context);
        scheduleNextMidnight(context);
        update(context);
    }

    private static void createChannel(Context context) {
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationManager manager = (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
            if (manager != null && manager.getNotificationChannel(CHANNEL_ID) == null) {
                NotificationChannel channel = new NotificationChannel(
                    CHANNEL_ID, "تقویم روزانه QC BANK", NotificationManager.IMPORTANCE_LOW);
                channel.setDescription("تاریخ امروز و وقایع روز در اعلان دائمی");
                channel.setShowBadge(false);
                manager.createNotificationChannel(channel);
            }
        }
    }

    public static void update(Context context) {
        if (Build.VERSION.SDK_INT >= 33 &&
            context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            return;
        }

        Date now = new Date();
        com.ibm.icu.util.Calendar p = CalendarActivity.persian(now);
        String[] months = {"فروردین","اردیبهشت","خرداد","تیر","مرداد","شهریور","مهر","آبان","آذر","دی","بهمن","اسفند"};
        String date = p.get(com.ibm.icu.util.Calendar.DAY_OF_MONTH) + " " +
            months[p.get(com.ibm.icu.util.Calendar.MONTH)] + " " + p.get(com.ibm.icu.util.Calendar.YEAR);

        ArrayList<String> events = CalendarActivity.events(now);
        MainActivity.DB db = new MainActivity.DB(context.getApplicationContext());
        Cursor cursor = db.getReadableDatabase().rawQuery(
            "SELECT title FROM calendar_events WHERE event_date=? ORDER BY id",
            new String[]{CalendarActivity.eventKey(now)});
        try {
            while (cursor.moveToNext()) events.add(cursor.getString(0));
        } finally {
            cursor.close();
            db.close();
        }

        StringBuilder expanded = new StringBuilder();
        if (events.isEmpty()) {
            expanded.append("امروز رویداد ثبت‌شده‌ای وجود ندارد.");
        } else {
            for (String event : events) {
                if (expanded.length() > 0) expanded.append("\n");
                expanded.append("• ").append(event);
            }
        }

        Intent openCalendar = new Intent(context, CalendarActivity.class);
        openCalendar.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent content = PendingIntent.getActivity(context, NOTIFICATION_ID, openCalendar,
            PendingIntent.FLAG_UPDATE_CURRENT | (Build.VERSION.SDK_INT >= 23 ? PendingIntent.FLAG_IMMUTABLE : 0));

        Intent dismissed = new Intent(context, CalendarAlarmReceiver.class);
        dismissed.setAction(ACTION_NOTIFICATION_DISMISSED);
        PendingIntent deleteIntent = PendingIntent.getBroadcast(context, NOTIFICATION_ID + 1, dismissed,
            PendingIntent.FLAG_UPDATE_CURRENT | (Build.VERSION.SDK_INT >= 23 ? PendingIntent.FLAG_IMMUTABLE : 0));

        NotificationCompat.Builder notification = new NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_menu_my_calendar)
            .setContentTitle("امروز: " + date)
            .setContentText(events.isEmpty() ? "مناسبت یا برنامه‌ای برای امروز ثبت نشده" : events.get(0))
            .setStyle(new NotificationCompat.BigTextStyle().bigText(expanded.toString()).setBigContentTitle("وقایع امروز"))
            .setSubText("تقویم QC BANK")
            .setContentIntent(content)
            .setDeleteIntent(deleteIntent)
            .setCategory(NotificationCompat.CATEGORY_EVENT)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setShowWhen(false)
            .setOnlyAlertOnce(true)
            .setOngoing(true)
            .setAutoCancel(false);

        NotificationManager manager = (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
        if (manager != null) manager.notify(NOTIFICATION_ID, notification.build());
    }

    public static void scheduleNextMidnight(Context context) {
        AlarmManager alarmManager = (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
        if (alarmManager == null) return;
        Intent intent = new Intent(context, CalendarAlarmReceiver.class);
        PendingIntent pending = PendingIntent.getBroadcast(context, ALARM_REQUEST, intent,
            PendingIntent.FLAG_UPDATE_CURRENT | (Build.VERSION.SDK_INT >= 23 ? PendingIntent.FLAG_IMMUTABLE : 0));
        java.util.Calendar next = java.util.Calendar.getInstance();
        next.add(java.util.Calendar.DAY_OF_YEAR, 1);
        next.set(java.util.Calendar.HOUR_OF_DAY, 0);
        next.set(java.util.Calendar.MINUTE, 2);
        next.set(java.util.Calendar.SECOND, 0);
        next.set(java.util.Calendar.MILLISECOND, 0);
        if (Build.VERSION.SDK_INT >= 23) {
            alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next.getTimeInMillis(), pending);
        } else {
            alarmManager.set(AlarmManager.RTC_WAKEUP, next.getTimeInMillis(), pending);
        }
    }
}
