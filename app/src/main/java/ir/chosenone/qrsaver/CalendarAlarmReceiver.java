package ir.chosenone.qrsaver;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

public class CalendarAlarmReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context context, Intent intent) {
        CalendarNotificationHelper.update(context);
        CalendarNotificationHelper.scheduleNextMidnight(context);
    }
}
