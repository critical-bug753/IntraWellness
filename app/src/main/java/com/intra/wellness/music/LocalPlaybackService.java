package com.intra.wellness.music;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Intent;
import android.media.AudioAttributes;
import android.media.MediaPlayer;
import android.os.Binder;
import android.os.Build;
import android.os.IBinder;
import android.support.v4.media.session.MediaSessionCompat;
import android.support.v4.media.session.PlaybackStateCompat;

import androidx.annotation.Nullable;
import androidx.core.app.NotificationCompat;

import com.intra.wellness.R;
import com.intra.wellness.ui.SpotifyHubActivity;

import java.util.ArrayList;
import java.util.List;

public class LocalPlaybackService extends Service {
    public static final String ACTION_TOGGLE = "com.intra.wellness.music.TOGGLE";
    public static final String ACTION_NEXT = "com.intra.wellness.music.NEXT";
    public static final String ACTION_PREVIOUS = "com.intra.wellness.music.PREVIOUS";
    private static final String CHANNEL = "intra_local_music";
    private static final int NOTIFICATION_ID = 2026;
    private final IBinder binder = new LocalBinder();
    private final List<LocalAudioTrack> queue = new ArrayList<>();
    private MediaPlayer player;
    private MediaSessionCompat session;
    private LocalAudioTrack current;
    private int index;
    private boolean preparing;
    private boolean shuffle;
    private boolean repeat = true;

    public class LocalBinder extends Binder { public LocalPlaybackService getService() { return LocalPlaybackService.this; } }
    @Nullable @Override public IBinder onBind(Intent intent) { return binder; }

    @Override public void onCreate() {
        super.onCreate();
        createChannel();
        session = new MediaSessionCompat(this, "IntraLocalMusic");
        session.setCallback(new MediaSessionCompat.Callback() {
            @Override public void onPlay() { toggle(); }
            @Override public void onPause() { toggle(); }
            @Override public void onSkipToNext() { next(); }
            @Override public void onSkipToPrevious() { previous(); }
        });
        session.setFlags(MediaSessionCompat.FLAG_HANDLES_MEDIA_BUTTONS | MediaSessionCompat.FLAG_HANDLES_TRANSPORT_CONTROLS);
        session.setActive(true);
        player = new MediaPlayer();
        player.setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build());
        player.setOnPreparedListener(mp -> { preparing = false; mp.start(); updateNotification(); });
        player.setOnCompletionListener(mp -> next());
        player.setOnErrorListener((mp, what, extra) -> { preparing = false; updateNotification(); return true; });
    }

    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null && intent.getAction() != null) {
            switch (intent.getAction()) {
                case ACTION_TOGGLE: toggle(); break;
                case ACTION_NEXT: next(); break;
                case ACTION_PREVIOUS: previous(); break;
            }
        }
        return START_NOT_STICKY;
    }

    public void playQueue(List<LocalAudioTrack> tracks, int position) {
        if (tracks == null || tracks.isEmpty() || position < 0 || position >= tracks.size()) return;
        queue.clear(); queue.addAll(tracks); index = position; playCurrent();
    }
    public void toggle() {
        if (player == null) return;
        if (preparing) return;
        if (player.isPlaying()) { player.pause(); updateNotification(); }
        else if (current != null && player.getDuration() > 0) { player.start(); updateNotification(); }
        else if (!queue.isEmpty()) playCurrent();
    }
    public void next() {
        if (queue.isEmpty()) return;
        if (shuffle && queue.size() > 1) {
            int next; do { next = (int) (Math.random() * queue.size()); } while (next == index);
            index = next;
        } else if (index + 1 < queue.size()) index++;
        else if (repeat) index = 0;
        else { if (player != null) player.pause(); updateNotification(); return; }
        playCurrent();
    }
    public void previous() { if (!queue.isEmpty()) { if (player != null && getPosition() > 3000) seekTo(0); else { index = (index - 1 + queue.size()) % queue.size(); playCurrent(); } } }
    public void toggleShuffle() { shuffle = !shuffle; }
    public boolean isShuffle() { return shuffle; }
    public void toggleRepeat() { repeat = !repeat; }
    public boolean isRepeat() { return repeat; }
    public void seekTo(int ms) { if (player != null && !preparing && current != null) player.seekTo(Math.max(0, ms)); }
    public int getPosition() { try { return player == null || preparing ? 0 : player.getCurrentPosition(); } catch (IllegalStateException e) { return 0; } }
    public int getDuration() { try { return player == null || preparing ? 0 : player.getDuration(); } catch (IllegalStateException e) { return 0; } }
    public boolean isPlaying() { try { return player != null && player.isPlaying(); } catch (IllegalStateException e) { return false; } }
    public LocalAudioTrack getCurrent() { return current; }

    private void playCurrent() {
        current = queue.get(index);
        try {
            preparing = true;
            player.reset();
            if (current.remote) player.setDataSource(current.streamUrl);
            else player.setDataSource(this, current.uri);
            player.prepareAsync();
            startForeground(NOTIFICATION_ID, notification());
            session.setMetadata(new android.support.v4.media.MediaMetadataCompat.Builder()
                    .putString(android.support.v4.media.MediaMetadataCompat.METADATA_KEY_TITLE, current.title)
                    .putString(android.support.v4.media.MediaMetadataCompat.METADATA_KEY_ARTIST, current.artist)
                    .build());
            updateNotification();
        } catch (Exception e) { preparing = false; stopForeground(STOP_FOREGROUND_REMOVE); }
    }
    private void updateNotification() {
        if (current == null) return;
        session.setPlaybackState(new PlaybackStateCompat.Builder().setActions(
                PlaybackStateCompat.ACTION_PLAY | PlaybackStateCompat.ACTION_PAUSE | PlaybackStateCompat.ACTION_PLAY_PAUSE
                        | PlaybackStateCompat.ACTION_SKIP_TO_NEXT | PlaybackStateCompat.ACTION_SKIP_TO_PREVIOUS | PlaybackStateCompat.ACTION_SEEK_TO)
                .setState(player != null && player.isPlaying() ? PlaybackStateCompat.STATE_PLAYING : PlaybackStateCompat.STATE_PAUSED,
                        getPosition(), 1f).build());
        NotificationManager manager = getSystemService(NotificationManager.class);
        if (manager != null) manager.notify(NOTIFICATION_ID, notification());
    }
    private Notification notification() {
        Intent open = new Intent(this, SpotifyHubActivity.class);
        PendingIntent content = PendingIntent.getActivity(this, 0, open, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        return new NotificationCompat.Builder(this, CHANNEL).setSmallIcon(R.drawable.ic_nav_sanctuary)
                .setContentTitle(current == null ? "Intra Music" : current.title)
                .setContentText(current == null ? "Local music" : current.artist)
                .setContentIntent(content).setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
                .addAction(R.drawable.ic_skip_previous, "Previous", serviceIntent(ACTION_PREVIOUS, 1))
                .addAction(player != null && player.isPlaying() ? R.drawable.ic_pause : R.drawable.ic_play,
                        "Play or pause", serviceIntent(ACTION_TOGGLE, 2))
                .addAction(R.drawable.ic_skip_next, "Next", serviceIntent(ACTION_NEXT, 3))
                .setStyle(new androidx.media.app.NotificationCompat.MediaStyle().setMediaSession(session.getSessionToken())
                        .setShowActionsInCompactView(0, 1, 2)).setOngoing(player != null && player.isPlaying()).build();
    }
    private PendingIntent serviceIntent(String action, int requestCode) {
        Intent intent = new Intent(this, LocalPlaybackService.class).setAction(action);
        return PendingIntent.getService(this, requestCode, intent, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }
    private void createChannel() {
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationChannel channel = new NotificationChannel(CHANNEL, "Intra music playback", NotificationManager.IMPORTANCE_LOW);
            NotificationManager manager = getSystemService(NotificationManager.class);
            if (manager != null) manager.createNotificationChannel(channel);
        }
    }
    @Override public void onDestroy() {
        if (player != null) { player.release(); player = null; }
        if (session != null) { session.setActive(false); session.release(); }
        super.onDestroy();
    }
}
