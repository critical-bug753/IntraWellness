package com.intra.wellness.ui;

import android.animation.ObjectAnimator;
import android.animation.ValueAnimator;
import android.content.ComponentName;
import android.content.Intent;
import android.content.ServiceConnection;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.view.View;
import android.widget.ImageButton;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;

import com.bumptech.glide.Glide;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.slider.Slider;
import com.intra.wellness.R;
import com.intra.wellness.music.LocalAudioTrack;
import com.intra.wellness.music.LocalPlaybackService;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class NowPlayingActivity extends AppCompatActivity {
    private static final Pattern LRC_LINE = Pattern.compile("\\[(\\d{1,2}):(\\d{2})(?:\\.(\\d{1,3}))?\\](.*)");
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable ticker = new Runnable() { @Override public void run() { update(); handler.postDelayed(this, 350); } };
    private LocalPlaybackService service;
    private boolean bound;
    private LocalAudioTrack displayedTrack;
    private Slider seek;
    private TextView title, artist, lyrics, position, duration, license;
    private MaterialButton play, shuffle, repeat;
    private View vinyl;
    private ObjectAnimator rotation;
    private boolean lastPlaying;
    private List<TimedLine> timedLyrics = new ArrayList<>();
    private boolean staticLyrics;

    private final ServiceConnection connection = new ServiceConnection() {
        @Override public void onServiceConnected(ComponentName name, IBinder binder) {
            service = ((LocalPlaybackService.LocalBinder) binder).getService(); bound = true; update();
        }
        @Override public void onServiceDisconnected(ComponentName name) { service = null; bound = false; }
    };

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        setContentView(R.layout.activity_now_playing);
        title = findViewById(R.id.tvPlayerTitle); artist = findViewById(R.id.tvPlayerArtist);
        lyrics = findViewById(R.id.tvPlayerLyrics); position = findViewById(R.id.tvPlayerPosition);
        duration = findViewById(R.id.tvPlayerDuration); license = findViewById(R.id.tvPlayerLicense);
        seek = findViewById(R.id.playerSeekBar); play = findViewById(R.id.btnPlayerPlayPause);
        shuffle = findViewById(R.id.btnPlayerShuffle); repeat = findViewById(R.id.btnPlayerRepeat);
        vinyl = findViewById(R.id.vinylDisc);
        findViewById(R.id.btnPlayerBack).setOnClickListener(v -> finish());
        findViewById(R.id.btnPlayerBrowse).setOnClickListener(v -> startActivity(new Intent(this, SpotifyHubActivity.class)));
        findViewById(R.id.btnPlayerPrevious).setOnClickListener(v -> { if (service != null) service.previous(); });
        findViewById(R.id.btnPlayerNext).setOnClickListener(v -> { if (service != null) service.next(); });
        play.setOnClickListener(v -> { if (service != null) service.toggle(); update(); });
        shuffle.setOnClickListener(v -> { if (service != null) service.toggleShuffle(); update(); });
        repeat.setOnClickListener(v -> { if (service != null) service.toggleRepeat(); update(); });
        seek.addOnChangeListener((slider, value, fromUser) -> {
            if (fromUser && service != null && service.getDuration() > 0) service.seekTo((int) (value / 1000f * service.getDuration()));
        });
    }

    @Override protected void onStart() {
        super.onStart(); bindService(new Intent(this, LocalPlaybackService.class), connection, BIND_AUTO_CREATE);
        handler.post(ticker);
    }
    @Override protected void onStop() {
        handler.removeCallbacks(ticker);
        if (bound) { unbindService(connection); bound = false; }
        stopRotation(); super.onStop();
    }

    private void update() {
        if (service == null) return;
        LocalAudioTrack track = service.getCurrent();
        if (track != null && (displayedTrack == null || displayedTrack.id != track.id || displayedTrack.remote != track.remote)) {
            displayedTrack = track; bindTrack(track);
        }
        boolean isPlaying = service.isPlaying();
        play.setIconResource(isPlaying ? R.drawable.ic_pause : R.drawable.ic_play);
        if (lastPlaying != isPlaying) { lastPlaying = isPlaying; if (isPlaying) startRotation(); else stopRotation(); }
        shuffle.setAlpha(service.isShuffle() ? 1f : 0.55f);
        repeat.setAlpha(service.isRepeat() ? 1f : 0.55f);
        int total = service.getDuration(), now = service.getPosition();
        if (total > 0) {
            seek.setEnabled(true);
            if (Math.abs(seek.getValueTo() - total) > 1f) { seek.setValue(0); seek.setValueTo(total); }
            if (!seek.isPressed()) seek.setValue(Math.min(now, total));
        }
        position.setText(time(now)); duration.setText(time(total));
        updateLyrics(now);
    }

    private void bindTrack(LocalAudioTrack track) {
        title.setText(track.title); artist.setText(track.artist + (track.album.isEmpty() ? "" : "  •  " + track.album));
        Glide.with(this).load(track.artworkUri).placeholder(R.drawable.ic_nav_sanctuary).into((android.widget.ImageView) findViewById(R.id.ivPlayerArtwork));
        findViewById(R.id.tvPlayerSource).setVisibility(View.VISIBLE);
        ((TextView) findViewById(R.id.tvPlayerSource)).setText(track.remote ? "JAMENDO • ONLINE" : "LOCAL LIBRARY");
        if (track.remote && track.licenseUrl != null && !track.licenseUrl.isEmpty()) {
            license.setVisibility(View.VISIBLE); license.setText("Track license · tap for details");
            license.setOnClickListener(v -> startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(track.licenseUrl))));
        } else license.setVisibility(View.GONE);
        timedLyrics.clear(); staticLyrics = false; lyrics.setText("No lyrics found");
        if (track.remote && track.lyrics != null && !track.lyrics.trim().isEmpty()) {
            parseTimedLyrics(track.lyrics);
            if (timedLyrics.isEmpty()) { staticLyrics = true; lyrics.setText(track.lyrics.trim()); }
        } else {
            String uri = getSharedPreferences("local_lyrics", MODE_PRIVATE).getString(lyricsKey(track), null);
            if (uri != null) readLyrics(Uri.parse(uri));
        }
    }

    private String lyricsKey(LocalAudioTrack track) { return (track.remote ? "jamendo_" : "local_") + "track_" + track.id; }
    private void readLyrics(Uri uri) {
        try (java.io.BufferedReader reader = new java.io.BufferedReader(new java.io.InputStreamReader(getContentResolver().openInputStream(uri), java.nio.charset.StandardCharsets.UTF_8))) {
            StringBuilder all = new StringBuilder(); String row;
            while ((row = reader.readLine()) != null) { if (all.length() > 0) all.append('\n'); all.append(row); }
            String content = all.toString(); parseTimedLyrics(content);
            if (timedLyrics.isEmpty() && !content.trim().isEmpty()) { staticLyrics = true; lyrics.setText(content.trim()); }
        } catch (Exception ignored) { lyrics.setText("No lyrics found"); }
    }
    private void parseTimedLyrics(String text) {
        for (String row : text.split("\\R")) {
            Matcher m = LRC_LINE.matcher(row);
            if (!m.matches()) continue;
            int mins = Integer.parseInt(m.group(1)), secs = Integer.parseInt(m.group(2));
            String frac = m.group(3) == null ? "0" : m.group(3);
            int ms = frac.length() == 1 ? Integer.parseInt(frac) * 100 : frac.length() == 2 ? Integer.parseInt(frac) * 10 : Integer.parseInt(frac);
            timedLyrics.add(new TimedLine((mins * 60 + secs) * 1000 + ms, m.group(4).trim()));
        }
        timedLyrics.sort((a, b) -> Integer.compare(a.timeMs, b.timeMs));
    }
    private void updateLyrics(int currentMs) {
        if (timedLyrics.isEmpty() || staticLyrics) return;
        int current = -1;
        for (int i = 0; i < timedLyrics.size(); i++) { if (timedLyrics.get(i).timeMs <= currentMs) current = i; else break; }
        if (current < 0) return;
        StringBuilder text = new StringBuilder();
        for (int i = Math.max(0, current - 1); i < Math.min(timedLyrics.size(), current + 3); i++) {
            if (text.length() > 0) text.append('\n');
            text.append(i == current ? "♪  " : "   ").append(timedLyrics.get(i).text);
        }
        lyrics.setText(text);
    }
    private String time(int ms) { return String.format(Locale.getDefault(), "%d:%02d", ms / 60000, (ms / 1000) % 60); }
    private void startRotation() {
        if (rotation != null) rotation.cancel();
        rotation = ObjectAnimator.ofFloat(vinyl, View.ROTATION, vinyl.getRotation(), vinyl.getRotation() + 360f);
        rotation.setDuration(18000); rotation.setRepeatCount(ValueAnimator.INFINITE); rotation.setInterpolator(input -> input); rotation.start();
    }
    private void stopRotation() { if (rotation != null) { rotation.cancel(); rotation = null; } }
    private static class TimedLine { final int timeMs; final String text; TimedLine(int timeMs, String text) { this.timeMs = timeMs; this.text = text; } }
}
