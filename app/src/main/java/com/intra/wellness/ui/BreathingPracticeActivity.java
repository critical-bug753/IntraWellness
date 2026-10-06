package com.intra.wellness.ui;

import android.animation.ObjectAnimator;
import android.animation.ValueAnimator;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.view.animation.AccelerateDecelerateInterpolator;
import android.widget.ImageButton;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.button.MaterialButton;
import com.intra.wellness.R;
import com.intra.wellness.utils.HapticHelper;

public class BreathingPracticeActivity extends AppCompatActivity {
    private static final int[] PHASE_SECONDS = {4, 7, 8};
    private static final String[] BREATH_PHASES = {"Breathe in", "Rest softly", "Breathe out"};
    private static final String[] GROUNDING_CUES = {
            "Name five things you can see, one at a time.",
            "Notice four things you can feel around you.",
            "Listen for three sounds, near or far.",
            "Notice two scents, or two slow breaths.",
            "Name one small thing that feels steady."
    };

    private final Handler handler = new Handler(Looper.getMainLooper());
    private TextView phaseLabel, secondsLabel, promptLabel, titleLabel;
    private MaterialButton toggleButton;
    private View breathOrb, breathHalo;
    private ObjectAnimator breathAnimator;
    private boolean groundingMode;
    private boolean running = true;
    private int phaseIndex = 0;
    private int secondsLeft = PHASE_SECONDS[0];
    private int groundingIndex = 0;

    private final Runnable ticker = new Runnable() {
        @Override public void run() {
            if (!running) return;
            secondsLeft--;
            if (secondsLeft <= 0) {
                phaseIndex = (phaseIndex + 1) % PHASE_SECONDS.length;
                secondsLeft = PHASE_SECONDS[phaseIndex];
                animateForPhase();
                if (groundingMode && phaseIndex == 0) {
                    groundingIndex = (groundingIndex + 1) % GROUNDING_CUES.length;
                    promptLabel.setText(GROUNDING_CUES[groundingIndex]);
                }
            }
            renderPhase();
            handler.postDelayed(this, 1000L);
        }
    };

    @Override protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_practice_breathe);

        groundingMode = "STRESS_GROUNDING".equals(getIntent().getStringExtra("practice_type"));
        titleLabel = findViewById(R.id.tvBreathTitle);
        promptLabel = findViewById(R.id.tvBreathPrompt);
        phaseLabel = findViewById(R.id.tvBreathPhase);
        secondsLabel = findViewById(R.id.tvBreathSeconds);
        toggleButton = findViewById(R.id.btnBreathToggle);
        breathOrb = findViewById(R.id.viewBreathOrb);
        breathHalo = findViewById(R.id.viewBreathHalo);

        if (groundingMode) {
            titleLabel.setText("Find a steady point");
            promptLabel.setText(GROUNDING_CUES[0]);
        }
        ImageButton close = findViewById(R.id.btnClosePractice);
        close.setOnClickListener(v -> { HapticHelper.performTactileFeedback(v); finish(); });
        toggleButton.setOnClickListener(v -> {
            HapticHelper.performTactileFeedback(v);
            setRunning(!running);
        });
        renderPhase();
        animateForPhase();
        handler.postDelayed(ticker, 1000L);
    }

    private void renderPhase() {
        phaseLabel.setText(BREATH_PHASES[phaseIndex]);
        secondsLabel.setText(String.valueOf(secondsLeft));
    }

    private void animateForPhase() {
        if (breathAnimator != null) breathAnimator.cancel();
        float scale = phaseIndex == 0 ? 1.12f : (phaseIndex == 1 ? 1.12f : 0.88f);
        breathAnimator = ObjectAnimator.ofFloat(breathOrb, View.SCALE_X, breathOrb.getScaleX(), scale);
        breathAnimator.setDuration(PHASE_SECONDS[phaseIndex] * 1000L);
        breathAnimator.setInterpolator(new AccelerateDecelerateInterpolator());
        breathAnimator.start();
        breathOrb.animate().scaleY(scale).setDuration(PHASE_SECONDS[phaseIndex] * 1000L)
                .setInterpolator(new AccelerateDecelerateInterpolator()).start();
        breathHalo.animate().alpha(phaseIndex == 1 ? 0.55f : 0.95f)
                .setDuration(PHASE_SECONDS[phaseIndex] * 1000L).start();
    }

    private void setRunning(boolean shouldRun) {
        running = shouldRun;
        toggleButton.setText(running ? "Pause practice" : "Continue practice");
        if (running) {
            animateForPhase();
            handler.postDelayed(ticker, 1000L);
        } else {
            handler.removeCallbacks(ticker);
            if (breathAnimator != null) breathAnimator.pause();
            breathOrb.animate().cancel();
        }
    }

    @Override protected void onDestroy() {
        handler.removeCallbacksAndMessages(null);
        if (breathAnimator != null) breathAnimator.cancel();
        super.onDestroy();
    }
}
