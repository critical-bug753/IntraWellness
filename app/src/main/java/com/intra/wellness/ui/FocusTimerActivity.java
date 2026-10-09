package com.intra.wellness.ui;

import android.os.Bundle;
import android.os.CountDownTimer;
import android.widget.ImageButton;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.progressindicator.CircularProgressIndicator;
import com.intra.wellness.R;
import com.intra.wellness.utils.HapticHelper;

import java.util.Locale;

public class FocusTimerActivity extends AppCompatActivity {
    private static final long SESSION_MILLIS = 5 * 60 * 1000L;
    private long remainingMillis = SESSION_MILLIS;
    private CountDownTimer timer;
    private boolean running;
    private TextView title, prompt, timerLabel, statusLabel;
    private CircularProgressIndicator progress;
    private MaterialButton startButton;
    private boolean energyMode;

    @Override protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_practice_focus);
        energyMode = "ENERGY_BOOST".equals(getIntent().getStringExtra("practice_type"));
        title = findViewById(R.id.tvFocusTitle);
        prompt = findViewById(R.id.tvFocusPrompt);
        timerLabel = findViewById(R.id.tvFocusTimer);
        statusLabel = findViewById(R.id.tvFocusStatus);
        progress = findViewById(R.id.progressFocusRing);
        startButton = findViewById(R.id.btnFocusStart);

        if (energyMode) {
            title.setText("A gentle energy reset");
            prompt.setText("Choose one tiny action that helps you feel a little more awake.");
            startButton.setText("Start 5-Min Energy Reset");
        } else {
            title.setText("5 Minutes Meditate");
            prompt.setText("Settle into this moment and let your mind find some quiet.");
            startButton.setText("Start 5 minutes meditation");
            statusLabel.setText("A QUIET MOMENT");
        }
        ImageButton close = findViewById(R.id.btnClosePractice);
        close.setOnClickListener(v -> { HapticHelper.performTactileFeedback(v); finish(); });
        startButton.setOnClickListener(v -> {
            HapticHelper.performTactileFeedback(v);
            if (running) pauseTimer(); else startTimer();
        });
        updateDisplay();
    }

    private void startTimer() {
        running = true;
        startButton.setText("Pause session");
        statusLabel.setText(energyMode ? "ONE SMALL RESET" : "FOCUS gently");
        timer = new CountDownTimer(remainingMillis, 250L) {
            @Override public void onTick(long millisUntilFinished) {
                remainingMillis = millisUntilFinished;
                updateDisplay();
            }
            @Override public void onFinish() {
                remainingMillis = 0L;
                running = false;
                updateDisplay();
                statusLabel.setText("WELL DONE");
                startButton.setText("Session complete");
                startButton.setEnabled(false);
            }
        }.start();
    }

    private void pauseTimer() {
        running = false;
        if (timer != null) timer.cancel();
        startButton.setText("Continue session");
        statusLabel.setText("PAUSED • TAKE YOUR TIME");
    }

    private void updateDisplay() {
        long seconds = (remainingMillis + 999L) / 1000L;
        timerLabel.setText(String.format(Locale.getDefault(), "%02d:%02d", seconds / 60L, seconds % 60L));
        progress.setProgress((int) ((SESSION_MILLIS - remainingMillis) * 300L / SESSION_MILLIS));
    }

    @Override protected void onDestroy() {
        if (timer != null) timer.cancel();
        super.onDestroy();
    }
}
