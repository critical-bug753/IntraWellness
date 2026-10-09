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

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.Calendar;

/** Schedules independent alarms and silences each notification after 60 seconds. */
public class WellnessAlarmReceiver extends BroadcastReceiver {
    public static final String ACTION_ALARM = "com.intra.wellness.action.ALARM";
    public static final String ACTION_SILENCE = "com.intra.wellness.action.SILENCE";
    private static final String PREFS = "intra_clock_alarm";
    private static final String KEY_ALARMS = "alarms_json";
    private static final String CHANNEL = "intra_user_alarms";
    private static final int NOTIFICATION_BASE = 43121;

    @Override public void onReceive(Context context, Intent intent) {
        int id = intent.getIntExtra("alarm_id", 0);
        if (ACTION_SILENCE.equals(intent.getAction())) {
            NotificationManagerCompat.from(context).cancel(notificationId(id));
            return;
        }
        if (!ACTION_ALARM.equals(intent.getAction())) return;
        JSONObject alarm = find(readAlarms(context), id);
        if (alarm == null || !alarm.optBoolean("active")) return;
        show(context, id, alarm.optString("label", "Intra alarm"));
        scheduleSilence(context, id);
        if (alarm.optBoolean("repeat")) schedule(context, alarm);
        else setActive(context, id, false);
    }

    public static JSONArray readAlarms(Context context) {
        String json = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_ALARMS, "[]");
        try { return new JSONArray(json); } catch (Exception ignored) { return new JSONArray(); }
    }
    public static void writeAlarms(Context context, JSONArray alarms) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY_ALARMS, alarms.toString()).apply();
    }
    public static void schedule(Context context, JSONObject alarm) {
        int id = alarm.optInt("id");
        AlarmManager manager = (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
        if (manager == null || !alarm.optBoolean("active")) return;
        Calendar time = Calendar.getInstance();
        time.set(Calendar.HOUR_OF_DAY, alarm.optInt("hour", 8)); time.set(Calendar.MINUTE, alarm.optInt("minute", 0));
        time.set(Calendar.SECOND, 0); time.set(Calendar.MILLISECOND, 0);
        if (time.getTimeInMillis() <= System.currentTimeMillis()) time.add(Calendar.DAY_OF_YEAR, 1);
        try {
            PendingIntent pending = pending(context, id, ACTION_ALARM);
            if (Build.VERSION.SDK_INT >= 23) manager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, time.getTimeInMillis(), pending);
            else manager.setExact(AlarmManager.RTC_WAKEUP, time.getTimeInMillis(), pending);
        } catch (SecurityException ignored) {
            manager.set(AlarmManager.RTC_WAKEUP, time.getTimeInMillis(), pending(context, id, ACTION_ALARM));
        }
    }
    public static void cancel(Context context, int id) {
        AlarmManager manager = (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
        if (manager != null) manager.cancel(pending(context, id, ACTION_ALARM));
        NotificationManagerCompat.from(context).cancel(notificationId(id));
        PendingIntent silence = pending(context, id, ACTION_SILENCE);
        if (manager != null) manager.cancel(silence);
        silence.cancel();
    }
    public static void restoreDailyAlarm(Context context) {
        JSONArray alarms = readAlarms(context);
        for (int i = 0; i < alarms.length(); i++) { JSONObject a = alarms.optJSONObject(i); if (a != null && a.optBoolean("active")) schedule(context, a); }
        HydrationReminderScheduler.schedule(context);
    }
    private static void setActive(Context context, int id, boolean active) {
        JSONArray list = readAlarms(context);
        for (int i = 0; i < list.length(); i++) { JSONObject a = list.optJSONObject(i); if (a != null && a.optInt("id") == id) { a.remove("active"); try { a.put("active", active); } catch (Exception ignored) {} } }
        writeAlarms(context, list);
    }
    private static JSONObject find(JSONArray list, int id) { for (int i=0;i<list.length();i++){JSONObject o=list.optJSONObject(i);if(o!=null&&o.optInt("id")==id)return o;}return null; }
    private static PendingIntent pending(Context c, int id, String action) {
        Intent intent = new Intent(c, WellnessAlarmReceiver.class).setAction(action).putExtra("alarm_id", id);
        int flags = PendingIntent.FLAG_UPDATE_CURRENT; if (Build.VERSION.SDK_INT >= 23) flags |= PendingIntent.FLAG_IMMUTABLE;
        return PendingIntent.getBroadcast(c, id ^ action.hashCode(), intent, flags);
    }
    private static int notificationId(int id) { return NOTIFICATION_BASE + (id & 0x3fffffff); }
    private static void scheduleSilence(Context c, int id) {
        AlarmManager manager = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
        if (manager == null) return;
        PendingIntent silence = pending(c, id, ACTION_SILENCE);
        try {
            if (Build.VERSION.SDK_INT >= 23) manager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, System.currentTimeMillis() + 60_000L, silence);
            else manager.setExact(AlarmManager.RTC_WAKEUP, System.currentTimeMillis() + 60_000L, silence);
        } catch (SecurityException ignored) {
            if (Build.VERSION.SDK_INT >= 23) manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, System.currentTimeMillis() + 60_000L, silence);
            else manager.set(AlarmManager.RTC_WAKEUP, System.currentTimeMillis() + 60_000L, silence);
        }
    }
    private static void show(Context context, int id, String label) {
        createChannel(context);
        Intent open = new Intent(context, AlarmActivity.class);
        int flags = PendingIntent.FLAG_UPDATE_CURRENT; if (Build.VERSION.SDK_INT >= 23) flags |= PendingIntent.FLAG_IMMUTABLE;
        PendingIntent content = PendingIntent.getActivity(context, notificationId(id), open, flags);
        NotificationCompat.Builder notification = new NotificationCompat.Builder(context, CHANNEL)
                .setSmallIcon(android.R.drawable.ic_lock_idle_alarm).setContentTitle(label)
                .setContentText("It’s time.").setCategory(NotificationCompat.CATEGORY_ALARM)
                .setPriority(NotificationCompat.PRIORITY_MAX).setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
                .setContentIntent(content).setAutoCancel(false).setOngoing(true)
                .setTimeoutAfter(60_000L)
                .setVibrate(new long[]{0, 500, 250, 500, 250, 800});
        try { NotificationManagerCompat.from(context).notify(notificationId(id), notification.build()); } catch (SecurityException ignored) { }
    }
    private static void createChannel(Context context) {
        if (Build.VERSION.SDK_INT < 26) return;
        NotificationManager manager = context.getSystemService(NotificationManager.class);
        if (manager == null || manager.getNotificationChannel(CHANNEL) != null) return;
        AudioAttributes audio = new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build();
        NotificationChannel channel = new NotificationChannel(CHANNEL, "Intra alarms", NotificationManager.IMPORTANCE_HIGH);
        channel.setDescription("Notifications for alarms you set in Intra");
        channel.setSound(Settings.System.DEFAULT_ALARM_ALERT_URI, audio); channel.enableVibration(true);
        channel.setVibrationPattern(new long[]{0, 500, 250, 500, 250, 800}); manager.createNotificationChannel(channel);
    }
}
