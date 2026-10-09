package com.intra.wellness.alarm;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.os.Build;

public final class HydrationReminderScheduler {
    private static final int REQUEST_CODE = 54271;
    private HydrationReminderScheduler() { }
    public static void schedule(Context context) {
        AlarmManager manager = (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
        if (manager == null) return;
        Intent intent = new Intent(context, HydrationReminderReceiver.class);
        int flags = PendingIntent.FLAG_UPDATE_CURRENT;
        if (Build.VERSION.SDK_INT >= 23) flags |= PendingIntent.FLAG_IMMUTABLE;
        int noCreateFlags = PendingIntent.FLAG_NO_CREATE;
        if (Build.VERSION.SDK_INT >= 23) noCreateFlags |= PendingIntent.FLAG_IMMUTABLE;
        if (PendingIntent.getBroadcast(context, REQUEST_CODE, intent, noCreateFlags) != null) return;
        PendingIntent pending = PendingIntent.getBroadcast(context, REQUEST_CODE, intent, flags);
        long first = System.currentTimeMillis() + AlarmManager.INTERVAL_HOUR * 2L;
        manager.setInexactRepeating(AlarmManager.RTC_WAKEUP, first, AlarmManager.INTERVAL_HOUR * 2L, pending);
    }
}
