package com.intra.wellness.ui;

import android.Manifest;
import android.content.Context;
import android.content.pm.PackageManager;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.os.Bundle;
import android.view.View;
import android.widget.ImageButton;
import android.widget.TextView;
import android.widget.LinearLayout;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;

import com.intra.wellness.R;
import com.intra.wellness.data.WalkingHistorySync;
import com.intra.wellness.ui.custom.ConcentricWalkingView;
import com.intra.wellness.music.IntraAudioPlayer;
import com.intra.wellness.music.Mood;
import com.intra.wellness.utils.HapticHelper;

import java.util.Locale;
import java.util.TreeMap;
import java.util.Map;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Calendar;

public class SomaticWalkActivity extends AppCompatActivity implements SensorEventListener {

    private static final int PERMISSION_REQUEST_ACTIVITY_RECOGNITION = 101;
    private ConcentricWalkingView walkHud;
    private LinearLayout walkHistory;
    private TextView tvWalkHistoryEmpty;
    private TextView tvSensorStatus;
    private TextView tvSensorDetail;
    private ImageButton btnPlayPauseWalk;
    private WalkingHistorySync walkingHistorySync;

    private SensorManager sensorManager;
    private Sensor stepSensor;
    private Sensor stepDetectorSensor;
    private Sensor accelSensor;

    private boolean isTracking = true;
    private int stepCount = 0;
    private int accumulatedStepsToday;
    private String activeDateKey;
    private int lastCounterReading = -1;
    private int goalSteps = 1000;
    private int selectedGoalChipId = R.id.chipWalkDaily;
    private IntraAudioPlayer audioPlayer;

    // High-sensitivity peak detection for accelerometer fallback
    private float lastAccelMagnitude = 0;
    private boolean isPeak = false;
    private long lastStepTime = 0;
    private static final float STEP_THRESHOLD = 1.15f; 

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        WindowCompat.setDecorFitsSystemWindows(getWindow(), false);
        setContentView(R.layout.activity_somatic_walk);
        View walkRoot = findViewById(R.id.walkRoot);
        int initialLeft = walkRoot.getPaddingLeft();
        int initialTop = walkRoot.getPaddingTop();
        int initialRight = walkRoot.getPaddingRight();
        int initialBottom = walkRoot.getPaddingBottom();
        ViewCompat.setOnApplyWindowInsetsListener(walkRoot, (view, insets) -> {
            androidx.core.graphics.Insets bars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            view.setPadding(initialLeft, initialTop + bars.top, initialRight, initialBottom + bars.bottom);
            return insets;
        });
        ViewCompat.requestApplyInsets(walkRoot);

        // Request Activity Recognition Permission for Step Sensor
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.ACTIVITY_RECOGNITION) != PackageManager.PERMISSION_GRANTED) {
            ActivityCompat.requestPermissions(this, new String[]{Manifest.permission.ACTIVITY_RECOGNITION}, PERMISSION_REQUEST_ACTIVITY_RECOGNITION);
        }

        audioPlayer = IntraAudioPlayer.getInstance();

        walkHud = findViewById(R.id.walkHud);
        walkHistory = findViewById(R.id.walkHistory);
        tvWalkHistoryEmpty = findViewById(R.id.tvWalkHistoryEmpty);
        tvSensorStatus = findViewById(R.id.tvSensorStatus);
        tvSensorDetail = findViewById(R.id.tvSensorDetail);
        btnPlayPauseWalk = findViewById(R.id.btnPlayPauseWalk);
        activeDateKey = new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(new Date());
        accumulatedStepsToday = getSharedPreferences("intra_walk_history", MODE_PRIVATE).getInt(activeDateKey, 0);
        walkingHistorySync = new WalkingHistorySync(this);

        ((androidx.appcompat.widget.Toolbar) findViewById(R.id.toolbarWalk)).setNavigationOnClickListener(v -> { HapticHelper.performTactileFeedback(v); finish(); });
        walkHud.setGoal(goalSteps);
        walkHud.setSteps(accumulatedStepsToday);
        setupGoalChips();
        renderWalkHistory();
        setupSensors();
        walkingHistorySync.loadAndMerge(history -> runOnUiThread(() -> {
            if (isFinishing()) return;
            String today = new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(new Date());
            accumulatedStepsToday = history.getOrDefault(today, 0);
            if (walkHud != null) walkHud.setSteps(accumulatedStepsToday + stepCount);
            renderWalkHistory();
        }));
        if (walkHud != null) walkHud.setAnimating(isTracking);

        if (btnPlayPauseWalk != null) {
            btnPlayPauseWalk.setOnClickListener(v -> {
                HapticHelper.performTactileFeedback(v);
                toggleTracking();
            });
        }

        try {
            audioPlayer.playMood(Mood.ENERGETIC);
        } catch (Exception ignored) {}
    }

    private void setupSensors() {
        sensorManager = (SensorManager) getSystemService(Context.SENSOR_SERVICE);
        if (sensorManager != null) {
            stepSensor = sensorManager.getDefaultSensor(Sensor.TYPE_STEP_COUNTER);
            stepDetectorSensor = sensorManager.getDefaultSensor(Sensor.TYPE_STEP_DETECTOR);
            accelSensor = sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER);
        }
        registerSensors();
    }

    private void registerSensors() {
        if (sensorManager == null) return;
        boolean hasRecognitionPermission = ContextCompat.checkSelfPermission(this, Manifest.permission.ACTIVITY_RECOGNITION) == PackageManager.PERMISSION_GRANTED;
        boolean registered = false;
        if (hasRecognitionPermission && stepSensor != null) {
            registered = sensorManager.registerListener(this, stepSensor, SensorManager.SENSOR_DELAY_UI);
            if (tvSensorDetail != null) tvSensorDetail.setText("Step counter connected · Counting your movement");
        }
        if (!registered && hasRecognitionPermission && stepDetectorSensor != null) {
            registered = sensorManager.registerListener(this, stepDetectorSensor, SensorManager.SENSOR_DELAY_UI);
            if (tvSensorDetail != null) tvSensorDetail.setText("Step detector connected · Counting your movement");
        }
        if (!registered && accelSensor != null) {
            registered = sensorManager.registerListener(this, accelSensor, SensorManager.SENSOR_DELAY_GAME);
            if (registered && tvSensorDetail != null) tvSensorDetail.setText("Motion sensor connected · Estimating steps while this screen is open");
        }
        if (!registered && tvSensorDetail != null) {
            tvSensorDetail.setText("No step or motion sensor is available on this device.");
        }
    }

    private void unregisterSensors() {
        if (sensorManager != null) {
            sensorManager.unregisterListener(this);
        }
    }

    @Override
    public void onSensorChanged(SensorEvent event) {
        if (!isTracking) return;

        if (event.sensor.getType() == Sensor.TYPE_STEP_COUNTER) {
            int total = (int) event.values[0];
            if (lastCounterReading < 0) {
                lastCounterReading = total;
                return;
            }
            int delta = Math.max(0, total - lastCounterReading);
            lastCounterReading = total;
            stepCount += delta;
            if (delta == 0) return;
            updateStepDisplay();
        } else if (event.sensor.getType() == Sensor.TYPE_STEP_DETECTOR) {
            stepCount += Math.max(1, Math.round(event.values[0]));
            updateStepDisplay();
        } else if (event.sensor.getType() == Sensor.TYPE_ACCELEROMETER) {
            // High-pass peak detection keeps the fallback responsive on devices without a pedometer.
            float x = event.values[0], y = event.values[1], z = event.values[2];
            float magnitude = (float) Math.sqrt(x * x + y * y + z * z);
            float delta = Math.abs(magnitude - lastAccelMagnitude);
            lastAccelMagnitude = magnitude;

            long now = System.currentTimeMillis();
            if (delta > STEP_THRESHOLD && !isPeak && (now - lastStepTime > 320)) {
                isPeak = true;
                lastStepTime = now;
                stepCount++;
                updateStepDisplay();
            } else if (delta < 0.35f) {
                isPeak = false;
            }
        }
    }

    @Override public void onAccuracyChanged(Sensor sensor, int accuracy) {}

    private void updateStepDisplay() {
        runOnUiThread(() -> {
            saveWalkForToday();
        });
    }

    private void saveWalkForToday() {
        String date = new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(new Date());
        if (!date.equals(activeDateKey)) {
            activeDateKey = date;
            accumulatedStepsToday = getSharedPreferences("intra_walk_history", MODE_PRIVATE).getInt(date, 0);
        }
        int total = accumulatedStepsToday + stepCount;
        if (total > 0) getSharedPreferences("intra_walk_history", MODE_PRIVATE).edit().putInt(date, total).apply();
        if (walkingHistorySync != null) walkingHistorySync.saveDay(date, total, false);
        accumulatedStepsToday = total;
        stepCount = 0;
        if (walkHud != null) walkHud.setSteps(total);
        renderWalkHistory();
    }

    private void setupGoalChips() {
        int[][] options = {{R.id.chipWalkDaily, 1000}, {R.id.chipWalk1000, 1000}, {R.id.chipWalk5000, 5000}, {R.id.chipWalk10000, 10000}};
        for (int[] option : options) {
            View chip = findViewById(option[0]);
            if (chip == null) continue;
            chip.setOnClickListener(v -> {
                HapticHelper.performTactileFeedback(v);
                goalSteps = option[1];
                selectedGoalChipId = option[0];
                walkHud.setGoal(goalSteps);
                updateGoalChipStyles(options);
            });
        }
        updateGoalChipStyles(options);
    }

    private void updateGoalChipStyles(int[][] options) {
        for (int[] candidate : options) {
            View item = findViewById(candidate[0]);
            if (item instanceof com.google.android.material.button.MaterialButton) {
                boolean selected = candidate[0] == selectedGoalChipId;
                ((com.google.android.material.button.MaterialButton) item).setBackgroundTintList(android.content.res.ColorStateList.valueOf(
                        ContextCompat.getColor(this, selected ? R.color.intra_primary : R.color.intra_card_bg)));
                ((com.google.android.material.button.MaterialButton) item).setTextColor(ContextCompat.getColor(this,
                        selected ? R.color.intra_text_white : R.color.intra_text_headline));
            }
        }
    }

    private void renderWalkHistory() {
        if (walkHistory == null) return;
        walkHistory.removeAllViews();
        Map<String, ?> stored = getSharedPreferences("intra_walk_history", MODE_PRIVATE).getAll();
        TreeMap<String, Integer> sorted = new TreeMap<>((a, b) -> b.compareTo(a));
        for (Map.Entry<String, ?> entry : stored.entrySet()) if (entry.getValue() instanceof Integer) sorted.put(entry.getKey(), (Integer) entry.getValue());
        if (tvWalkHistoryEmpty != null) tvWalkHistoryEmpty.setVisibility(sorted.isEmpty() ? View.VISIBLE : View.GONE);
        SimpleDateFormat in = new SimpleDateFormat("yyyy-MM-dd", Locale.US);
        SimpleDateFormat out = new SimpleDateFormat("d MMMM", Locale.getDefault());
        for (Map.Entry<String, Integer> entry : sorted.entrySet()) {
            String dateLabel = entry.getKey();
            try { dateLabel = out.format(in.parse(entry.getKey())); } catch (Exception ignored) { }
            int count = entry.getValue();
            com.google.android.material.card.MaterialCardView card = new com.google.android.material.card.MaterialCardView(this);
            card.setCardBackgroundColor(ContextCompat.getColor(this, R.color.intra_card_bg));
            card.setRadius(dp(16)); card.setStrokeWidth(dp(1));
            card.setStrokeColor(ContextCompat.getColor(this, R.color.intra_stroke_subtle));
            LinearLayout content = new LinearLayout(this); content.setOrientation(LinearLayout.VERTICAL); content.setPadding(dp(16), dp(12), dp(16), dp(12));
            TextView dateText = new TextView(this); dateText.setText(dateLabel); dateText.setTextSize(15); dateText.setTextColor(ContextCompat.getColor(this, R.color.intra_text_headline)); dateText.setTypeface(null, android.graphics.Typeface.BOLD);
            TextView summary = new TextView(this); summary.setText(String.format(Locale.getDefault(), "%d steps  ·  %.1f km", count, count * 0.75 / 1000d)); summary.setTextSize(13); summary.setTextColor(ContextCompat.getColor(this, R.color.intra_text_body));
            content.addView(dateText); content.addView(summary); card.addView(content);
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2); params.topMargin = dp(10); walkHistory.addView(card, params);
        }
    }

    private int dp(int value) { return (int) (value * getResources().getDisplayMetrics().density + .5f); }

    private void toggleTracking() {
        isTracking = !isTracking;
        if (walkHud != null) walkHud.setAnimating(isTracking);
        if (isTracking) {
            registerSensors();
            if (btnPlayPauseWalk != null) btnPlayPauseWalk.setImageResource(R.drawable.ic_pause);
            if (audioPlayer != null && !audioPlayer.isPlaying()) audioPlayer.togglePlayPause();
            if (tvSensorStatus != null) tvSensorStatus.setText("WALKING TRACKER ACTIVE");
        } else {
            unregisterSensors();
            if (btnPlayPauseWalk != null) btnPlayPauseWalk.setImageResource(R.drawable.ic_play);
            if (audioPlayer != null && audioPlayer.isPlaying()) audioPlayer.togglePlayPause();
            if (tvSensorStatus != null) tvSensorStatus.setText("WALKING TRACKER PAUSED");
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == PERMISSION_REQUEST_ACTIVITY_RECOGNITION) {
            if (isTracking) {
                unregisterSensors();
                registerSensors();
            }
            if (grantResults.length == 0 || grantResults[0] != PackageManager.PERMISSION_GRANTED) {
                if (tvSensorDetail != null) tvSensorDetail.setText(accelSensor == null
                        ? "Allow physical activity access to count your steps."
                        : "Motion sensor fallback active · Step accuracy may vary.");
            }
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (walkHud != null) walkHud.setAnimating(isTracking);
        if (isTracking) registerSensors();
    }

    @Override
    protected void onPause() {
        super.onPause();
        if (walkHud != null) walkHud.setAnimating(false);
        saveWalkForToday();
        if (walkingHistorySync != null) walkingHistorySync.saveDay(activeDateKey, accumulatedStepsToday, true);
        unregisterSensors();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        unregisterSensors();
        if (audioPlayer != null && audioPlayer.isPlaying()) audioPlayer.togglePlayPause();
    }
}
