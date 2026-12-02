package com.intra.wellness.ui;

import android.os.Bundle;
import android.os.CountDownTimer;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageButton;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.progressindicator.CircularProgressIndicator;
import com.intra.wellness.R;
import com.intra.wellness.music.IntraMusicPlayer;
import com.intra.wellness.music.YouTubeTrack;
import com.intra.wellness.utils.HapticHelper;

import java.util.List;
import java.util.Locale;

public class FocusTimerActivity extends AppCompatActivity implements IntraMusicPlayer.PlayerListener {
    private static final long SESSION_MILLIS = 5 * 60 * 1000L;
    private long remainingMillis = SESSION_MILLIS;
    private CountDownTimer timer;
    private boolean running;
    private TextView title, prompt, timerLabel, statusLabel;
    private CircularProgressIndicator progress;
    private MaterialButton startButton;
    private boolean energyMode;
    private IntraMusicPlayer musicPlayer;
    private boolean meditationMusicStarted = false;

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
        close.setOnClickListener(v -> {
            HapticHelper.performTactileFeedback(v);
            stopMeditationMusic();
            finish();
        });
        startButton.setOnClickListener(v -> {
            HapticHelper.performTactileFeedback(v);
            if (running) pauseTimer(); else startTimer();
        });
        
        musicPlayer = IntraMusicPlayer.getInstance();
        musicPlayer.initPlayer(this);
        musicPlayer.addListener(this);
        attachPlayerView();

        updateDisplay();
    }

    private void attachPlayerView() {
        View playerView = musicPlayer.getPlayerView();
        if (playerView != null) {
            ViewGroup parent = (ViewGroup) playerView.getParent();
            FrameLayout playerContainer = findViewById(R.id.youtubePlayerContainer);
            if (playerContainer != null && parent != playerContainer) {
                if (parent != null) {
                    parent.removeView(playerView);
                }
                playerContainer.addView(playerView, new FrameLayout.LayoutParams(
                        FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
            }
        }
    }

    @Override
    public void onSearchResults(String query, List<YouTubeTrack> tracks) {
        if (!energyMode && !meditationMusicStarted && "5 minutes meditation".equalsIgnoreCase(query)) {
            if (tracks != null && !tracks.isEmpty()) {
                meditationMusicStarted = true;
                musicPlayer.playTrack(tracks.get(0));
            }
        }
    }

    @Override
    public void onTrackChanged(YouTubeTrack track) {}

    @Override
    public void onPlaybackStateChanged(boolean isPlaying) {}
    
    @Override
    public void onSearchError(String query, String error) {}

    private void startTimer() {
        running = true;
        startButton.setText("Pause session");
        statusLabel.setText(energyMode ? "ONE SMALL RESET" : "FOCUS gently");
        
        if (!energyMode && !meditationMusicStarted) {
            musicPlayer.search("5 minutes meditation");
        } else if (!energyMode && musicPlayer != null) {
            musicPlayer.play();
        }
        
        timer = new CountDownTimer(remainingMillis, 250L) {
            @Override public void onTick(long millisUntilFinished) {
                remainingMillis = millisUntilFinished;
                updateDisplay();
            }
            @Override public void onFinish() {
                remainingMillis = 0L;
                running = false;
                if (!energyMode) stopMeditationMusic();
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
        if (!energyMode && musicPlayer != null) {
            musicPlayer.pause();
        }
        startButton.setText("Continue session");
        statusLabel.setText("PAUSED • TAKE YOUR TIME");
    }

    private void stopMeditationMusic() {
        if (musicPlayer != null) {
            musicPlayer.stop();
        }
    }

    private void updateDisplay() {
        long seconds = (remainingMillis + 999L) / 1000L;
        timerLabel.setText(String.format(Locale.getDefault(), "%02d:%02d", seconds / 60L, seconds % 60L));
        progress.setProgress((int) ((SESSION_MILLIS - remainingMillis) * 300L / SESSION_MILLIS));
    }

    @Override protected void onPause() {
        super.onPause();
        if (running) {
            pauseTimer();
        }
    }

    @Override protected void onDestroy() {
        if (timer != null) timer.cancel();
        if (!energyMode) {
            stopMeditationMusic();
        }
        if (musicPlayer != null) {
            musicPlayer.removeListener(this);
        }
        super.onDestroy();
    }
}
