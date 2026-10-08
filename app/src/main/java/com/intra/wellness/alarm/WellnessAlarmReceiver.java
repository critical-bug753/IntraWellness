package com.intra.wellness.alarm;

import android.app.AlarmManager;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.media.AudioAttributes;
import android.net.Uri;
import android.os.Build;
import android.provider.Settings;

import androidx.core.app.NotificationCompat;
import androidx.core.app.NotificationManagerCompat;

import com.intra.wellness.R;
import com.intra.wellness.ui.AlarmActivity;

import java.util.Calendar;

/** Delivers the user's clock alarm and restores daily alarms after device restart. */
public class WellnessAlarmReceiver extends BroadcastReceiver {
    public static final String ACTION_ALARM = "com.intra.wellness.action.ALARM";
    private static final String CHANNEL_ID = "intra_user_alarms";
    private static final int ALARM_ID = 43120;
    private static final int NOTIFICATION_ID = 43121;
    private static final String PREFS = "intra_clock_alarm";

    @Override public void onReceive(Context context, Intent intent) {
        if (!ACTION_ALARM.equals(intent.getAction())) return;

        String label = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .getString("label", "Your alarm");
        showAlarmNotification(context, label);

        android.content.SharedPreferences prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        boolean repeat = prefs.getBoolean("repeat_daily", false);
        if (repeat && prefs.getBoolean("active", false)) {
            schedule(context, prefs.getInt("hour", 8), prefs.getInt("minute", 0));
        } else {
            prefs.edit().putBoolean("active", false).apply();
        }
    }

    public static void schedule(Context context, int hour, int minute) {
        AlarmManager manager = (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
        if (manager == null) return;
        PendingIntent pending = alarmPendingIntent(context);
        Calendar trigger = Calendar.getInstance();
        trigger.set(Calendar.HOUR_OF_DAY, hour);
        trigger.set(Calendar.MINUTE, minute);
        trigger.set(Calendar.SECOND, 0);
        trigger.set(Calendar.MILLISECOND, 0);
        if (trigger.getTimeInMillis() <= System.currentTimeMillis()) trigger.add(Calendar.DAY_OF_YEAR, 1);
        try {
            if (Build.VERSION.SDK_INT >= 23) {
                manager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, trigger.getTimeInMillis(), pending);
            } else {
                manager.setExact(AlarmManager.RTC_WAKEUP, trigger.getTimeInMillis(), pending);
            }
        } catch (SecurityException noExactAccess) {
            if (Build.VERSION.SDK_INT >= 23) manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, trigger.getTimeInMillis(), pending);
            else manager.set(AlarmManager.RTC_WAKEUP, trigger.getTimeInMillis(), pending);
        }
    }

    private static PendingIntent alarmPendingIntent(Context context) {
        Intent intent = new Intent(context, WellnessAlarmReceiver.class).setAction(ACTION_ALARM);
        int flags = PendingIntent.FLAG_UPDATE_CURRENT;
        if (Build.VERSION.SDK_INT >= 23) flags |= PendingIntent.FLAG_IMMUTABLE;
        return PendingIntent.getBroadcast(context, ALARM_ID, intent, flags);
    }

    public static void restoreDailyAlarm(Context context) {
        android.content.SharedPreferences prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        if (!prefs.getBoolean("active", false) || !prefs.getBoolean("repeat_daily", false)) return;
        AlarmManager manager = (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
        if (manager != null && (Build.VERSION.SDK_INT < 31 || manager.canScheduleExactAlarms())) {
            schedule(context, prefs.getInt("hour", 8), prefs.getInt("minute", 0));
        }
    }

    private static void showAlarmNotification(Context context, String label) {
        createChannel(context);
        Intent open = new Intent(context, AlarmActivity.class);
        int flags = PendingIntent.FLAG_UPDATE_CURRENT;
        if (Build.VERSION.SDK_INT >= 23) flags |= PendingIntent.FLAG_IMMUTABLE;
        PendingIntent content = PendingIntent.getActivity(context, NOTIFICATION_ID, open, flags);
        NotificationCompat.Builder builder = new NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
                .setContentTitle(label == null || label.trim().isEmpty() ? "Your alarm" : label)
                .setContentText("It’s time.")
                .setCategory(NotificationCompat.CATEGORY_ALARM)
                .setPriority(NotificationCompat.PRIORITY_MAX)
                .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
                .setContentIntent(content)
                .setAutoCancel(true)
                .setVibrate(new long[]{0, 500, 250, 500, 250, 800});
        try {
            NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, builder.build());
        } catch (SecurityException ignored) {
            // Android 13+ notification permission can be denied; the alarm still fires in AlarmManager.
        }
    }

    private static void createChannel(Context context) {
        if (Build.VERSION.SDK_INT < 26) return;
        NotificationManager manager = context.getSystemService(NotificationManager.class);
        if (manager == null || manager.getNotificationChannel(CHANNEL_ID) != null) return;
        Uri alarmSound = Settings.System.DEFAULT_ALARM_ALERT_URI;
        AudioAttributes audio = new AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ALARM)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build();
        NotificationChannel channel = new NotificationChannel(CHANNEL_ID, "Intra alarms", NotificationManager.IMPORTANCE_HIGH);
        channel.setDescription("Notifications for alarms you set in Intra");
        channel.setSound(alarmSound, audio);
        channel.enableVibration(true);
        channel.setVibrationPattern(new long[]{0, 500, 250, 500, 250, 800});
        manager.createNotificationChannel(channel);
    }
}
