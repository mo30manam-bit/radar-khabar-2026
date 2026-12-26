package ir.chosenone.qrsaver;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.Build;

public class CalendarAlarmReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context context, Intent intent) {
        CalendarNotificationHelper.update(context);
        CalendarNotificationHelper.scheduleNextMidnight(context);
        String action = intent == null ? "" : intent.getAction();
        if (Intent.ACTION_BOOT_COMPLETED.equals(action) || Intent.ACTION_MY_PACKAGE_REPLACED.equals(action)) {
            android.content.SharedPreferences prefs = context.getSharedPreferences("qrsaver", Context.MODE_PRIVATE);
            if (prefs.getBoolean("bubble_enabled", false) &&
                (Build.VERSION.SDK_INT < 23 || android.provider.Settings.canDrawOverlays(context))) {
                Intent bubble = new Intent(context, FloatingBubbleService.class);
                try {
                    if (Build.VERSION.SDK_INT >= 26) context.startForegroundService(bubble);
                    else context.startService(bubble);
                } catch (Exception e) {
                    android.util.Log.w("QCBANK", "Could not restore floating bubble", e);
                }
            }
        }
    }
}
