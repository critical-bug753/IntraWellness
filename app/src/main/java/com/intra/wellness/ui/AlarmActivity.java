package com.intra.wellness.ui;

import android.Manifest;
import android.app.AlarmManager;
import android.app.TimePickerDialog;
import android.content.Intent;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.materialswitch.MaterialSwitch;
import com.google.android.material.textfield.TextInputEditText;
import com.intra.wellness.R;
import com.intra.wellness.alarm.WellnessAlarmReceiver;
import com.intra.wellness.utils.HapticHelper;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.Calendar;
import java.util.Locale;

public class AlarmActivity extends AppCompatActivity {
    private int hour = 8, minute;
    private TextView timeText;
    private TextInputEditText labelInput;
    private MaterialSwitch repeatSwitch;
    private LinearLayout alarmList;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        setContentView(R.layout.activity_alarm);
        ((androidx.appcompat.widget.Toolbar) findViewById(R.id.toolbarAlarm)).setNavigationOnClickListener(v -> finish());
        timeText = findViewById(R.id.tvAlarmTime);
        labelInput = findViewById(R.id.etAlarmLabel);
        repeatSwitch = findViewById(R.id.switchRepeatDaily);
        alarmList = findViewById(R.id.alarmList);
        updateTime();
        findViewById(R.id.btnChooseAlarmTime).setOnClickListener(v -> {
            HapticHelper.performTactileFeedback(v);
            new TimePickerDialog(this, (picker, h, m) -> {
                HapticHelper.performSubtleFeedback(findViewById(R.id.tvAlarmTime));
                hour = h; minute = m; updateTime();
            }, hour, minute, false).show();
        });
        findViewById(R.id.btnSaveAlarm).setOnClickListener(v -> { HapticHelper.performTactileFeedback(v); addAlarm(); });
        repeatSwitch.setOnCheckedChangeListener((button, checked) -> HapticHelper.performSubtleFeedback(button));
        renderAlarms();
    }

    private void addAlarm() {
        try {
            JSONArray alarms = WellnessAlarmReceiver.readAlarms(this);
            JSONObject alarm = new JSONObject();
            int id = (int) (System.currentTimeMillis() & 0x7fffffff);
            alarm.put("id", id); alarm.put("hour", hour); alarm.put("minute", minute);
            String label = labelInput.getText() == null ? "" : labelInput.getText().toString().trim();
            alarm.put("label", label.isEmpty() ? "Intra alarm" : label);
            alarm.put("repeat", repeatSwitch.isChecked()); alarm.put("active", true);
            alarms.put(alarm);
            WellnessAlarmReceiver.writeAlarms(this, alarms);
            WellnessAlarmReceiver.schedule(this, alarm);
            requestNotificationsIfNeeded();
            AlarmManager manager = (AlarmManager) getSystemService(ALARM_SERVICE);
            if (Build.VERSION.SDK_INT >= 31 && manager != null && !manager.canScheduleExactAlarms()) {
                try { startActivity(new Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, android.net.Uri.parse("package:" + getPackageName()))); }
                catch (Exception ignored) { }
            }
            labelInput.setText("");
            renderAlarms();
        } catch (Exception e) { Toast.makeText(this, "Could not save this alarm.", Toast.LENGTH_SHORT).show(); }
    }

    private void requestNotificationsIfNeeded() {
        if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
                != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 810);
        }
    }

    private void renderAlarms() {
        alarmList.removeAllViews();
        JSONArray alarms = WellnessAlarmReceiver.readAlarms(this);
        for (int i = 0; i < alarms.length(); i++) {
            JSONObject alarm = alarms.optJSONObject(i);
            if (alarm == null) continue;
            int id = alarm.optInt("id"), h = alarm.optInt("hour"), m = alarm.optInt("minute");
            LinearLayout row = new LinearLayout(this);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(dp(16), dp(10), dp(8), dp(10));
            row.setBackgroundResource(R.drawable.bg_glass_card);
            LinearLayout words = new LinearLayout(this); words.setOrientation(LinearLayout.VERTICAL);
            TextView time = new TextView(this); time.setText(String.format(Locale.getDefault(), "%02d:%02d", h, m)); time.setTextSize(24); time.setTextColor(ContextCompat.getColor(this, R.color.intra_text_headline));
            TextView label = new TextView(this); label.setText(alarm.optString("label", "Alarm") + (alarm.optBoolean("repeat") ? " · Daily" : " · Once")); label.setTextColor(ContextCompat.getColor(this, R.color.intra_text_body));
            words.addView(time); words.addView(label);
            LinearLayout.LayoutParams wordsParams = new LinearLayout.LayoutParams(0, -2, 1); row.addView(words, wordsParams);
            MaterialSwitch enabled = new MaterialSwitch(this); enabled.setChecked(alarm.optBoolean("active"));
            enabled.setOnCheckedChangeListener((button, checked) -> { HapticHelper.performSubtleFeedback(button); setActive(id, checked); }); row.addView(enabled);
            MaterialButton remove = new MaterialButton(this, null, com.google.android.material.R.attr.materialButtonOutlinedStyle);
            remove.setText("Remove"); remove.setOnClickListener(v -> { HapticHelper.performTactileFeedback(v); removeAlarm(id); }); row.addView(remove);
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2); params.topMargin = dp(10); alarmList.addView(row, params);
        }
        TextView empty = findViewById(R.id.tvAlarmEmpty);
        empty.setVisibility(alarms.length() == 0 ? android.view.View.VISIBLE : android.view.View.GONE);
    }

    private void setActive(int id, boolean active) {
        JSONArray items = WellnessAlarmReceiver.readAlarms(this);
        for (int i = 0; i < items.length(); i++) {
            JSONObject alarm = items.optJSONObject(i);
            if (alarm != null && alarm.optInt("id") == id) {
                alarm.remove("active"); try { alarm.put("active", active); } catch (Exception ignored) {}
                if (active) WellnessAlarmReceiver.schedule(this, alarm); else WellnessAlarmReceiver.cancel(this, id);
                break;
            }
        }
        WellnessAlarmReceiver.writeAlarms(this, items);
    }

    private void removeAlarm(int id) {
        JSONArray old = WellnessAlarmReceiver.readAlarms(this), kept = new JSONArray();
        for (int i = 0; i < old.length(); i++) { JSONObject item = old.optJSONObject(i); if (item != null && item.optInt("id") != id) kept.put(item); }
        WellnessAlarmReceiver.cancel(this, id); WellnessAlarmReceiver.writeAlarms(this, kept); renderAlarms();
    }

    private void updateTime() { timeText.setText(String.format(Locale.getDefault(), "%02d:%02d", hour, minute)); }
    private int dp(int value) { return (int) (value * getResources().getDisplayMetrics().density + .5f); }

    @Override protected void onResume() {
        super.onResume();
        AlarmManager manager = (AlarmManager) getSystemService(ALARM_SERVICE);
        if (Build.VERSION.SDK_INT >= 31 && manager != null && manager.canScheduleExactAlarms()) {
            JSONArray alarms = WellnessAlarmReceiver.readAlarms(this);
            for (int i = 0; i < alarms.length(); i++) {
                JSONObject alarm = alarms.optJSONObject(i);
                if (alarm != null && alarm.optBoolean("active")) WellnessAlarmReceiver.schedule(this, alarm);
            }
        }
    }
}
