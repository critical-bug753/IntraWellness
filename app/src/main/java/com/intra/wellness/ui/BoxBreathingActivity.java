package com.intra.wellness.ui;

import android.animation.ObjectAnimator;
import android.animation.PropertyValuesHolder;
import android.animation.ValueAnimator;
import android.os.Bundle;
import android.os.CountDownTimer;
import android.view.View;
import android.view.animation.AccelerateDecelerateInterpolator;
import android.widget.ImageButton;
import android.widget.TextView;
import androidx.appcompat.app.AppCompatActivity;

import com.intra.wellness.R;
import com.intra.wellness.music.IntraAudioPlayer;
import com.intra.wellness.music.Mood;
import com.intra.wellness.utils.HapticHelper;

public class BoxBreathingActivity extends AppCompatActivity {

    public enum BreathStyle {
        BOX(4, 4, 4, 4, "BREATHE, CALM, REPEAT"),
        RELAX_478(4, 7, 8, 0, "4-7-8 SLEEP"),
        EQUAL(4, 0, 4, 0, "EQUAL CALM"),
        PRANAYAMA(4, 2, 4, 2, "PRANAYAMA");

        public final int inhale;
        public final int holdIn;
        public final int exhale;
        public final int holdOut;
        public final String title;

        BreathStyle(int inhale, int holdIn, int exhale, int holdOut, String title) {
            this.inhale = inhale;
            this.holdIn = holdIn;
            this.exhale = exhale;
            this.holdOut = holdOut;
            this.title = title;
        }
    }

    private enum BreathPhase { INHALE, HOLD_IN, EXHALE, HOLD_OUT }

    private View viewBreathingOuterRing;
    private View llBreathingCore;
    private TextView tvBreathePhase;
    private TextView tvBreatheSeconds;
    private TextView tvBreatheStyleTitle;
    private ImageButton btnPlayPauseBreathing;
    private ImageButton btnClosePlayer;

    private TextView chipStyleBox;
    private TextView chipStyle478;
    private TextView chipStyleEqual;
    private TextView chipStylePranayama;

    private boolean isRunning = true;
    private CountDownTimer boxTimer;
    private ObjectAnimator haloPulseAnimator;
    private BreathStyle currentStyle = BreathStyle.BOX;
    private BreathPhase currentPhase = BreathPhase.INHALE;
    private int phaseCountdown = 4;
    private IntraAudioPlayer audioPlayer;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_breathing_player);

        audioPlayer = IntraAudioPlayer.getInstance();

        viewBreathingOuterRing = findViewById(R.id.viewBreathingOuterRing);
        llBreathingCore = findViewById(R.id.llBreathingCore);
        tvBreathePhase = findViewById(R.id.tvBreathePhase);
        tvBreatheSeconds = findViewById(R.id.tvBreatheSeconds);
        tvBreatheStyleTitle = findViewById(R.id.tvBreatheStyleTitle);
        btnPlayPauseBreathing = findViewById(R.id.btnPlayPauseBreathing);
        btnClosePlayer = findViewById(R.id.btnClosePlayer);

        chipStyleBox = findViewById(R.id.chipStyleBox);
        chipStyle478 = findViewById(R.id.chipStyle478);
        chipStyleEqual = findViewById(R.id.chipStyleEqual);
        chipStylePranayama = findViewById(R.id.chipStylePranayama);

        setupHaloAnimation();
        setupStyleChips();

        if (btnClosePlayer != null) {
            btnClosePlayer.setOnClickListener(v -> {
                HapticHelper.performTactileFeedback(v);
                finish();
            });
        }

        if (btnPlayPauseBreathing != null) {
            btnPlayPauseBreathing.setOnClickListener(v -> {
                HapticHelper.performTactileFeedback(v);
                if (isRunning) {
                    stopBreathing();
                } else {
                    startBreathing();
                }
            });
        }

        // Start breathwork and background calming soundscape
        startBreathing();
        try {
            audioPlayer.playMood(Mood.CALM);
        } catch (Exception ignored) {}
    }

    private void setupStyleChips() {
        if (chipStyleBox != null) {
            chipStyleBox.setOnClickListener(v -> {
                HapticHelper.performTactileFeedback(v);
                switchStyle(BreathStyle.BOX);
            });
        }
        if (chipStyle478 != null) {
            chipStyle478.setOnClickListener(v -> {
                HapticHelper.performTactileFeedback(v);
                switchStyle(BreathStyle.RELAX_478);
            });
        }
        if (chipStyleEqual != null) {
            chipStyleEqual.setOnClickListener(v -> {
                HapticHelper.performTactileFeedback(v);
                switchStyle(BreathStyle.EQUAL);
            });
        }
        if (chipStylePranayama != null) {
            chipStylePranayama.setOnClickListener(v -> {
                HapticHelper.performTactileFeedback(v);
                switchStyle(BreathStyle.PRANAYAMA);
            });
        }
    }

    private void switchStyle(BreathStyle style) {
        currentStyle = style;
        updateChipStyles();
        if (tvBreatheStyleTitle != null) tvBreatheStyleTitle.setText(style.title);

        currentPhase = BreathPhase.INHALE;
        phaseCountdown = style.inhale;

        if (boxTimer != null) boxTimer.cancel();
        if (isRunning) startBreathing();
    }

    private void updateChipStyles() {
        setChipActive(chipStyleBox, currentStyle == BreathStyle.BOX);
        setChipActive(chipStyle478, currentStyle == BreathStyle.RELAX_478);
        setChipActive(chipStyleEqual, currentStyle == BreathStyle.EQUAL);
        setChipActive(chipStylePranayama, currentStyle == BreathStyle.PRANAYAMA);
    }

    private void setChipActive(TextView chip, boolean isActive) {
        if (chip == null) return;
        chip.setBackgroundResource(isActive ? R.drawable.bg_pill_chip_active : R.drawable.bg_pill_chip_inactive);
        chip.setTextColor(isActive ? 0xFFFFFFFF : 0xFF0D1E3A);
    }

    private void setupHaloAnimation() {
        if (viewBreathingOuterRing != null) {
            PropertyValuesHolder scaleX = PropertyValuesHolder.ofFloat(View.SCALE_X, 0.92f, 1.10f);
            PropertyValuesHolder scaleY = PropertyValuesHolder.ofFloat(View.SCALE_Y, 0.92f, 1.10f);
            PropertyValuesHolder alpha = PropertyValuesHolder.ofFloat(View.ALPHA, 0.45f, 0.95f);

            haloPulseAnimator = ObjectAnimator.ofPropertyValuesHolder(viewBreathingOuterRing, scaleX, scaleY, alpha);
            haloPulseAnimator.setDuration(4000);
            haloPulseAnimator.setRepeatCount(ValueAnimator.INFINITE);
            haloPulseAnimator.setRepeatMode(ValueAnimator.REVERSE);
            haloPulseAnimator.setInterpolator(new AccelerateDecelerateInterpolator());
            haloPulseAnimator.start();
        }
    }

    private void startBreathing() {
        isRunning = true;
        if (btnPlayPauseBreathing != null) btnPlayPauseBreathing.setImageResource(R.drawable.ic_pause);
        if (haloPulseAnimator != null && !haloPulseAnimator.isRunning()) haloPulseAnimator.start();

        if (audioPlayer != null && !audioPlayer.isPlaying()) {
            audioPlayer.togglePlayPause();
        }

        boxTimer = new CountDownTimer(300000, 1000) {
            @Override
            public void onTick(long millisUntilFinished) {
                updateCadence();
            }

            @Override
            public void onFinish() {
                stopBreathing();
            }
        }.start();
    }

    private void updateCadence() {
        phaseCountdown--;
        if (phaseCountdown <= 0) {
            advancePhase();
        }

        if (tvBreathePhase != null) {
            String phaseText = currentPhase == BreathPhase.INHALE ? "Inhale softly" :
                    currentPhase == BreathPhase.HOLD_IN ? "Hold & rest" :
                    currentPhase == BreathPhase.EXHALE ? "Exhale gently" : "Hold in stillness";
            tvBreathePhase.setText(phaseText);
        }

        if (tvBreatheSeconds != null) {
            tvBreatheSeconds.setText(String.valueOf(Math.max(1, phaseCountdown)));
        }

        if (llBreathingCore != null && phaseCountdown == getPhaseDuration(currentPhase)) {
            float targetScale = currentPhase == BreathPhase.INHALE ? 1.10f : (currentPhase == BreathPhase.EXHALE ? 0.90f : 1.0f);
            llBreathingCore.animate().scaleX(targetScale).scaleY(targetScale).setDuration(getPhaseDuration(currentPhase) * 1000L - 200L).start();
        }
    }

    private void advancePhase() {
        switch (currentPhase) {
            case INHALE:
                if (currentStyle.holdIn > 0) {
                    currentPhase = BreathPhase.HOLD_IN;
                    phaseCountdown = currentStyle.holdIn;
                } else {
                    currentPhase = BreathPhase.EXHALE;
                    phaseCountdown = currentStyle.exhale;
                }
                break;
            case HOLD_IN:
                currentPhase = BreathPhase.EXHALE;
                phaseCountdown = currentStyle.exhale;
                break;
            case EXHALE:
                if (currentStyle.holdOut > 0) {
                    currentPhase = BreathPhase.HOLD_OUT;
                    phaseCountdown = currentStyle.holdOut;
                } else {
                    currentPhase = BreathPhase.INHALE;
                    phaseCountdown = currentStyle.inhale;
                }
                break;
            case HOLD_OUT:
                currentPhase = BreathPhase.INHALE;
                phaseCountdown = currentStyle.inhale;
                break;
        }
    }

    private int getPhaseDuration(BreathPhase phase) {
        switch (phase) {
            case INHALE: return currentStyle.inhale;
            case HOLD_IN: return currentStyle.holdIn;
            case EXHALE: return currentStyle.exhale;
            case HOLD_OUT: return currentStyle.holdOut;
        }
        return 4;
    }

    private void stopBreathing() {
        isRunning = false;
        if (btnPlayPauseBreathing != null) btnPlayPauseBreathing.setImageResource(R.drawable.ic_play);
        if (boxTimer != null) boxTimer.cancel();
        if (haloPulseAnimator != null) haloPulseAnimator.cancel();

        if (audioPlayer != null && audioPlayer.isPlaying()) {
            audioPlayer.togglePlayPause();
        }
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        stopBreathing();
    }
}
