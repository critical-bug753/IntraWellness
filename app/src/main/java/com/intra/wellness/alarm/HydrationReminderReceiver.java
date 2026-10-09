package com.intra.wellness.alarm;

import android.Manifest;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;

import androidx.core.app.NotificationCompat;
import androidx.core.app.NotificationManagerCompat;
import androidx.core.content.ContextCompat;

import com.intra.wellness.R;

public class HydrationReminderReceiver extends BroadcastReceiver {
    private static final String CHANNEL = "hydration_reminders";
    @Override public void onReceive(Context context, Intent intent) {
        ensureChannel(context);
        if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return;
        NotificationCompat.Builder notification = new NotificationCompat.Builder(context, CHANNEL)
                .setSmallIcon(R.drawable.ic_metric_hydration)
                .setContentTitle("Hydration Check-in")
                .setContentText("Time to drink water and take a mindful breath")
                .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                .setAutoCancel(true);
        try { NotificationManagerCompat.from(context).notify(54271, notification.build()); }
        catch (SecurityException ignored) { }
    }
    private void ensureChannel(Context context) {
        if (Build.VERSION.SDK_INT < 26) return;
        NotificationManager manager = context.getSystemService(NotificationManager.class);
        if (manager == null || manager.getNotificationChannel(CHANNEL) != null) return;
        NotificationChannel channel = new NotificationChannel(CHANNEL, "Hydration reminders", NotificationManager.IMPORTANCE_DEFAULT);
        channel.setDescription("A gentle reminder every two hours to drink water.");
        manager.createNotificationChannel(channel);
    }
}
