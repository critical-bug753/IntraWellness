package com.intra.wellness.ui;

import android.Manifest;
import android.animation.ObjectAnimator;
import android.animation.PropertyValuesHolder;
import android.animation.ValueAnimator;
import android.content.Context;
import android.content.pm.PackageManager;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.os.Bundle;
import android.view.View;
import android.view.animation.AccelerateDecelerateInterpolator;
import android.widget.ImageButton;
import android.widget.TextView;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;

import com.intra.wellness.R;
import com.intra.wellness.music.IntraAudioPlayer;
import com.intra.wellness.music.Mood;
import com.intra.wellness.utils.HapticHelper;

import java.util.Locale;

public class SomaticWalkActivity extends AppCompatActivity implements SensorEventListener {

    private static final int PERMISSION_REQUEST_ACTIVITY_RECOGNITION = 101;
    private View viewWalkOuterRing;
    private View llWalkCore;
    private TextView tvStepCount;
    private TextView tvDistancePace;
    private TextView tvSensorStatus;
    private ImageButton btnPlayPauseWalk;
    private ImageButton btnCloseWalk;

    private SensorManager sensorManager;
    private Sensor stepSensor;
    private Sensor accelSensor;

    private boolean isTracking = true;
    private int stepCount = 0;
    private int initialStepCount = -1;
    private ObjectAnimator haloPulseAnimator;
    private IntraAudioPlayer audioPlayer;

    // High-sensitivity peak detection for accelerometer fallback
    private float lastAccelMagnitude = 0;
    private boolean isPeak = false;
    private long lastStepTime = 0;
    private static final float STEP_THRESHOLD = 1.15f; 

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_somatic_walk);

        // Request Activity Recognition Permission for Step Sensor
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.ACTIVITY_RECOGNITION) != PackageManager.PERMISSION_GRANTED) {
            ActivityCompat.requestPermissions(this, new String[]{Manifest.permission.ACTIVITY_RECOGNITION}, PERMISSION_REQUEST_ACTIVITY_RECOGNITION);
        }

        audioPlayer = IntraAudioPlayer.getInstance();

        viewWalkOuterRing = findViewById(R.id.viewWalkOuterRing);
        llWalkCore = findViewById(R.id.llWalkCore);
        tvStepCount = findViewById(R.id.tvStepCount);
        tvDistancePace = findViewById(R.id.tvDistancePace);
        tvSensorStatus = findViewById(R.id.tvSensorStatus);
        btnPlayPauseWalk = findViewById(R.id.btnPlayPauseWalk);
        btnCloseWalk = findViewById(R.id.btnCloseWalk);

        setupHaloAnimation();
        setupSensors();

        if (btnCloseWalk != null) {
            btnCloseWalk.setOnClickListener(v -> {
                HapticHelper.performTactileFeedback(v);
                finish();
            });
        }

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

    private void setupHaloAnimation() {
        if (viewWalkOuterRing != null) {
            PropertyValuesHolder scaleX = PropertyValuesHolder.ofFloat(View.SCALE_X, 0.92f, 1.10f);
            PropertyValuesHolder scaleY = PropertyValuesHolder.ofFloat(View.SCALE_Y, 0.92f, 1.10f);
            PropertyValuesHolder alpha = PropertyValuesHolder.ofFloat(View.ALPHA, 0.45f, 0.95f);

            haloPulseAnimator = ObjectAnimator.ofPropertyValuesHolder(viewWalkOuterRing, scaleX, scaleY, alpha);
            haloPulseAnimator.setDuration(3000);
            haloPulseAnimator.setRepeatCount(ValueAnimator.INFINITE);
            haloPulseAnimator.setRepeatMode(ValueAnimator.REVERSE);
            haloPulseAnimator.setInterpolator(new AccelerateDecelerateInterpolator());
            haloPulseAnimator.start();
        }
    }

    private void setupSensors() {
        sensorManager = (SensorManager) getSystemService(Context.SENSOR_SERVICE);
        if (sensorManager != null) {
            stepSensor = sensorManager.getDefaultSensor(Sensor.TYPE_STEP_COUNTER);
            accelSensor = sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER);
        }
        registerSensors();
    }

    private void registerSensors() {
        if (sensorManager == null) return;
        // Always register Accelerometer for live, permission-independent detection
        if (accelSensor != null) {
            sensorManager.registerListener(this, accelSensor, SensorManager.SENSOR_DELAY_GAME);
        }
        // Register Step Counter if permission is granted
        if (stepSensor != null && ContextCompat.checkSelfPermission(this, Manifest.permission.ACTIVITY_RECOGNITION) == PackageManager.PERMISSION_GRANTED) {
            sensorManager.registerListener(this, stepSensor, SensorManager.SENSOR_DELAY_UI);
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
            if (initialStepCount < 0) initialStepCount = total;
            stepCount = Math.max(0, total - initialStepCount);
            updateStepDisplay();
        } else if (event.sensor.getType() == Sensor.TYPE_ACCELEROMETER) {
            // High-accuracy fallback peak detection based on threshold
            float x = event.values[0], y = event.values[1], z = event.values[2];
            float magnitude = (float) Math.sqrt(x * x + y * y + z * z);
            float delta = Math.abs(magnitude - lastAccelMagnitude);
            lastAccelMagnitude = magnitude;

            long now = System.currentTimeMillis();
            if (delta > STEP_THRESHOLD && !isPeak && (now - lastStepTime > 300)) {
                isPeak = true;
                lastStepTime = now;
                stepCount++;
                updateStepDisplay();
            } else if (delta < 0.2f) {
                isPeak = false;
            }
        }
    }

    @Override public void onAccuracyChanged(Sensor sensor, int accuracy) {}

    private void updateStepDisplay() {
        runOnUiThread(() -> {
            if (tvStepCount != null) {
                tvStepCount.setText(String.valueOf(stepCount));
                tvStepCount.animate().scaleX(1.10f).scaleY(1.10f).setDuration(80)
                        .withEndAction(() -> tvStepCount.animate().scaleX(1.0f).scaleY(1.0f).setDuration(80).start())
                        .start();
            }
            if (tvDistancePace != null) {
                double distanceKm = (stepCount * 0.75) / 1000.0;
                tvDistancePace.setText(String.format(Locale.US, "%.2f km • Gentle Pace", distanceKm));
            }
        });
    }

    private void toggleTracking() {
        isTracking = !isTracking;
        if (isTracking) {
            registerSensors();
            if (btnPlayPauseWalk != null) btnPlayPauseWalk.setImageResource(R.drawable.ic_pause);
            if (haloPulseAnimator != null && !haloPulseAnimator.isRunning()) haloPulseAnimator.start();
            if (audioPlayer != null && !audioPlayer.isPlaying()) audioPlayer.togglePlayPause();
            if (tvSensorStatus != null) tvSensorStatus.setText("Harmonizing cadence • Active Walking");
        } else {
            unregisterSensors();
            if (btnPlayPauseWalk != null) btnPlayPauseWalk.setImageResource(R.drawable.ic_play);
            if (haloPulseAnimator != null) haloPulseAnimator.cancel();
            if (audioPlayer != null && audioPlayer.isPlaying()) audioPlayer.togglePlayPause();
            if (tvSensorStatus != null) tvSensorStatus.setText("Paused • Rest in awareness");
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (isTracking) registerSensors();
    }

    @Override
    protected void onPause() {
        super.onPause();
        unregisterSensors();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        unregisterSensors();
        if (haloPulseAnimator != null) haloPulseAnimator.cancel();
        if (audioPlayer != null && audioPlayer.isPlaying()) audioPlayer.togglePlayPause();
    }
}
