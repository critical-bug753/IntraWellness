package com.intra.wellness.ui;

import android.Manifest;
import android.app.AlarmManager;
import android.app.TimePickerDialog;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.materialswitch.MaterialSwitch;
import com.google.android.material.textfield.TextInputEditText;
import com.intra.wellness.R;
import com.intra.wellness.alarm.WellnessAlarmReceiver;

import java.util.Locale;

public class AlarmActivity extends AppCompatActivity {
    private static final int REQUEST_NOTIFICATIONS = 810;
    private static final String PREFS = "intra_clock_alarm";
    private int hour = 8;
    private int minute = 0;
    private TextView timeText;
    private TextView statusText;
    private TextInputEditText labelInput;
    private MaterialSwitch repeatSwitch;
    private boolean waitingForExactAlarmAccess;

    @Override protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_alarm);
        androidx.appcompat.widget.Toolbar toolbar = findViewById(R.id.toolbarAlarm);
        toolbar.setNavigationOnClickListener(v -> finish());
        timeText = findViewById(R.id.tvAlarmTime);
        statusText = findViewById(R.id.tvAlarmStatus);
        labelInput = findViewById(R.id.etAlarmLabel);
        repeatSwitch = findViewById(R.id.switchRepeatDaily);
        SharedPreferences prefs = getSharedPreferences(PREFS, MODE_PRIVATE);
        hour = prefs.getInt("hour", 8);
        minute = prefs.getInt("minute", 0);
        labelInput.setText(prefs.getString("label", ""));
        repeatSwitch.setChecked(prefs.getBoolean("repeat_daily", false));
        updateTime();
        updateStatus();

        findViewById(R.id.btnChooseAlarmTime).setOnClickListener(v ->
                new TimePickerDialog(this, (picker, selectedHour, selectedMinute) -> {
                    hour = selectedHour;
                    minute = selectedMinute;
                    updateTime();
                }, hour, minute, false).show());

        MaterialButton save = findViewById(R.id.btnSaveAlarm);
        save.setOnClickListener(v -> saveAlarm());
        findViewById(R.id.btnCancelAlarm).setOnClickListener(v -> cancelAlarm());
    }

    private void saveAlarm() {
        String label = labelInput.getText() == null ? "" : labelInput.getText().toString().trim();
        if (label.isEmpty()) label = "Your alarm";
        SharedPreferences prefs = getSharedPreferences(PREFS, MODE_PRIVATE);
        prefs.edit().putInt("hour", hour).putInt("minute", minute)
                .putString("label", label).putBoolean("repeat_daily", repeatSwitch.isChecked())
                .putBoolean("active", true).apply();

        if (Build.VERSION.SDK_INT >= 31) {
            AlarmManager manager = getSystemService(AlarmManager.class);
            if (manager != null && !manager.canScheduleExactAlarms()) {
                waitingForExactAlarmAccess = true;
                try {
                    Intent settings = new Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
                            Uri.parse("package:" + getPackageName()));
                    startActivity(settings);
                } catch (Exception e) {
                    Toast.makeText(this, "Allow alarms and reminders for Intra in system settings.", Toast.LENGTH_LONG).show();
                }
                return;
            }
        }
        scheduleSavedAlarm();
    }

    private void scheduleSavedAlarm() {
        SharedPreferences prefs = getSharedPreferences(PREFS, MODE_PRIVATE);
        WellnessAlarmReceiver.schedule(this, prefs.getInt("hour", hour), prefs.getInt("minute", minute));
        if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
                != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, REQUEST_NOTIFICATIONS);
        }
        Toast.makeText(this, "Alarm set for " + timeString(hour, minute), Toast.LENGTH_SHORT).show();
        updateStatus();
    }

    private void cancelAlarm() {
        AlarmManager manager = (AlarmManager) getSystemService(ALARM_SERVICE);
        if (manager != null) {
            int flags = android.app.PendingIntent.FLAG_UPDATE_CURRENT;
            if (Build.VERSION.SDK_INT >= 23) flags |= android.app.PendingIntent.FLAG_IMMUTABLE;
            Intent intent = new Intent(this, WellnessAlarmReceiver.class).setAction(WellnessAlarmReceiver.ACTION_ALARM);
            android.app.PendingIntent pending = android.app.PendingIntent.getBroadcast(this, 43120, intent, flags);
            manager.cancel(pending);
            pending.cancel();
        }
        getSharedPreferences(PREFS, MODE_PRIVATE).edit().putBoolean("active", false).apply();
        updateStatus();
        Toast.makeText(this, "Alarm cancelled", Toast.LENGTH_SHORT).show();
    }

    @Override protected void onResume() {
        super.onResume();
        if (waitingForExactAlarmAccess && Build.VERSION.SDK_INT >= 31) {
            AlarmManager manager = getSystemService(AlarmManager.class);
            if (manager != null && manager.canScheduleExactAlarms()) {
                waitingForExactAlarmAccess = false;
                scheduleSavedAlarm();
            }
        }
        updateStatus();
    }

    private void updateTime() { timeText.setText(timeString(hour, minute)); }

    private void updateStatus() {
        SharedPreferences prefs = getSharedPreferences(PREFS, MODE_PRIVATE);
        if (prefs.getBoolean("active", false)) {
            String label = prefs.getString("label", "Your alarm");
            statusText.setText(label + " · " + timeString(prefs.getInt("hour", 8), prefs.getInt("minute", 0))
                    + (prefs.getBoolean("repeat_daily", false) ? " · repeats daily" : " · next occurrence"));
        } else {
            statusText.setText("No alarm set");
        }
    }

    private static String timeString(int hour, int minute) {
        return String.format(Locale.getDefault(), "%02d:%02d", hour, minute);
    }
}
