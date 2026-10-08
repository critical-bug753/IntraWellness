package com.intra.wellness.alarm;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** Restores only a user's enabled repeating alarm after reboot. */
public class AlarmBootReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context context, Intent intent) {
        if (Intent.ACTION_BOOT_COMPLETED.equals(intent.getAction())) {
            WellnessAlarmReceiver.restoreDailyAlarm(context);
        }
    }
}
