package com.intra.wellness.music;

import android.annotation.SuppressLint;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Intent;
import android.os.Binder;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.support.v4.media.session.MediaSessionCompat;
import android.webkit.JavascriptInterface;
import android.webkit.WebChromeClient;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;

import androidx.annotation.Nullable;
import androidx.core.app.NotificationCompat;

import com.intra.wellness.R;

import java.util.ArrayList;
import java.util.List;

public class SpotifyMusicService extends Service {

    private static final String CHANNEL_ID = "intra_music_channel";
    private static final int NOTIFY_ID = 1010;

    public static final String ACTION_PLAY_PAUSE = "com.intra.wellness.ACTION_PLAY_PAUSE";
    public static final String ACTION_NEXT = "com.intra.wellness.ACTION_NEXT";
    public static final String ACTION_PREV = "com.intra.wellness.ACTION_PREV";

    private WebView headlessWebView;
    private MediaSessionCompat mediaSession;

    private List<YouTubeTrack> currentPlaylist = new ArrayList<>();
    private int currentTrackIndex = 0;
    private YouTubeTrack currentTrack;
    private boolean isPlaying = false;

    private final IBinder binder = new LocalBinder();
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final List<PlayerListener> listeners = new ArrayList<>();

    public interface PlayerListener {
        void onSearchResults(List<YouTubeTrack> tracks);
        void onRelatedResults(String json);
        void onPlaybackStarted(String title);
        void onTrackChanged(YouTubeTrack track);
        void onPlaybackStateChanged(boolean isPlaying);
    }

    public class LocalBinder extends Binder {
        public SpotifyMusicService getService() {
            return SpotifyMusicService.this;
        }
    }

    @Nullable
    @Override
    public IBinder onBind(Intent intent) {
        return binder;
    }

    public void setListener(PlayerListener listener) {
        if (listener == null) {
            listeners.clear();
        } else if (!listeners.contains(listener)) {
            listeners.add(listener);
            if (currentTrack != null) {
                listener.onTrackChanged(currentTrack);
                listener.onPlaybackStateChanged(isPlaying);
            }
        }
    }

    @Override
    public void onCreate() {
        super.onCreate();
        createNotificationChannel();
        mediaSession = new MediaSessionCompat(this, "IntraMusicSession");
        initHeadlessWebView();
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null && intent.getAction() != null) {
            switch (intent.getAction()) {
                case ACTION_PLAY_PAUSE:
                    togglePlayPause();
                    break;
                case ACTION_NEXT:
                    playNext();
                    break;
                case ACTION_PREV:
                    playPrevious();
                    break;
            }
        }
        return START_NOT_STICKY;
    }

    @SuppressLint("SetJavaScriptEnabled")
    private void initHeadlessWebView() {
        mainHandler.post(() -> {
            headlessWebView = new WebView(getApplicationContext());
            WebSettings settings = headlessWebView.getSettings();
            settings.setJavaScriptEnabled(true);
            settings.setDomStorageEnabled(true);
            settings.setMediaPlaybackRequiresUserGesture(false);
            settings.setUserAgentString("Mozilla/5.0 (Linux; Android 14; Mobile) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Mobile Safari/537.36");
            settings.setCacheMode(WebSettings.LOAD_DEFAULT);

            headlessWebView.addJavascriptInterface(new Object() {
                @JavascriptInterface
                public void onTrackEnded() {
                    mainHandler.post(() -> playNext());
                }

                @JavascriptInterface
                public void onPlaybackState(boolean playing) {
                    mainHandler.post(() -> {
                        isPlaying = playing;
                        updateNotification();
                        notifyPlaybackState(isPlaying);
                    });
                }
            }, "AndroidBridge");

            headlessWebView.setWebViewClient(new WebViewClient());
            headlessWebView.setWebChromeClient(new WebChromeClient());
        });
    }

    public void search(String query) {
        YouTubeWebSearchEngine.searchWeb(query, new YouTubeWebSearchEngine.SearchCallback() {
            @Override
            public void onResults(List<YouTubeTrack> tracks) {
                notifySearchResults(tracks);
            }

            @Override
            public void onError(String error) {
                List<MusicTrack> repoMatches = MusicRepository.searchTracks(query);
                List<YouTubeTrack> fallback = new ArrayList<>();
                for (MusicTrack m : repoMatches) {
                    fallback.add(new YouTubeTrack(m.getYoutubeVideoId(), m.getTitle(), m.getArtist(), m.getDuration(), m.getThumbnailUrl()));
                }
                notifySearchResults(fallback);
            }
        });
    }

    public void playTrack(List<YouTubeTrack> playlist, int position) {
        if (playlist == null || playlist.isEmpty() || position < 0 || position >= playlist.size()) return;
        this.currentPlaylist = new ArrayList<>(playlist);
        this.currentTrackIndex = position;
        this.currentTrack = currentPlaylist.get(currentTrackIndex);
        this.isPlaying = true;

        mainHandler.post(() -> {
            if (headlessWebView != null) {
                String html = YouTubeJsPayloads.buildPlayerHtml(currentTrack.getId());
                headlessWebView.loadDataWithBaseURL("https://www.youtube.com", html, "text/html", "UTF-8", null);
            }
            updateNotification();
            notifyTrackChanged(currentTrack);
            notifyPlaybackState(true);
        });
    }

    public void togglePlayPause() {
        if (headlessWebView == null || currentTrack == null) return;
        isPlaying = !isPlaying;
        mainHandler.post(() -> {
            String js = isPlaying ? YouTubeJsPayloads.PLAY_AUDIO : YouTubeJsPayloads.PAUSE_AUDIO;
            headlessWebView.evaluateJavascript(js, null);
            updateNotification();
            notifyPlaybackState(isPlaying);
        });
    }

    public void playNext() {
        if (currentPlaylist.isEmpty()) return;
        int nextIndex = (currentTrackIndex + 1) % currentPlaylist.size();
        playTrack(currentPlaylist, nextIndex);
    }

    public void playPrevious() {
        if (currentPlaylist.isEmpty()) return;
        int prevIndex = (currentTrackIndex - 1 + currentPlaylist.size()) % currentPlaylist.size();
        playTrack(currentPlaylist, prevIndex);
    }

    public YouTubeTrack getCurrentTrack() { return currentTrack; }
    public boolean isPlaying() { return isPlaying; }

    private void notifySearchResults(List<YouTubeTrack> tracks) {
        for (PlayerListener l : listeners) l.onSearchResults(tracks);
    }

    private void notifyTrackChanged(YouTubeTrack track) {
        for (PlayerListener l : listeners) l.onTrackChanged(track);
    }

    private void notifyPlaybackState(boolean playing) {
        for (PlayerListener l : listeners) l.onPlaybackStateChanged(playing);
    }

    private void createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel channel = new NotificationChannel(
                    CHANNEL_ID,
                    "Intra Sanctuary Playback",
                    NotificationManager.IMPORTANCE_LOW
            );
            channel.setDescription("Background audio for Intra soundscapes.");
            NotificationManager manager = getSystemService(NotificationManager.class);
            if (manager != null) manager.createNotificationChannel(channel);
        }
    }

    private void updateNotification() {
        if (currentTrack == null) return;

        Intent playPauseIntent = new Intent(this, SpotifyMusicService.class);
        playPauseIntent.setAction(ACTION_PLAY_PAUSE);
        PendingIntent piPlayPause = PendingIntent.getService(this, 1, playPauseIntent, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        Intent nextIntent = new Intent(this, SpotifyMusicService.class);
        nextIntent.setAction(ACTION_NEXT);
        PendingIntent piNext = PendingIntent.getService(this, 2, nextIntent, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        Intent prevIntent = new Intent(this, SpotifyMusicService.class);
        prevIntent.setAction(ACTION_PREV);
        PendingIntent piPrev = PendingIntent.getService(this, 3, prevIntent, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        Notification notification = new NotificationCompat.Builder(this, CHANNEL_ID)
                .setContentTitle(currentTrack.getTitle())
                .setContentText(currentTrack.getArtist())
                .setSmallIcon(R.drawable.ic_nav_practices)
                .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
                .addAction(R.drawable.ic_skip_previous, "Previous", piPrev)
                .addAction(isPlaying ? R.drawable.ic_pause : R.drawable.ic_play, "Play/Pause", piPlayPause)
                .addAction(R.drawable.ic_skip_next, "Next", piNext)
                .setStyle(new androidx.media.app.NotificationCompat.MediaStyle()
                        .setShowActionsInCompactView(0, 1, 2)
                        .setMediaSession(mediaSession.getSessionToken()))
                .setPriority(NotificationCompat.PRIORITY_LOW)
                .setOngoing(isPlaying)
                .build();

        startForeground(NOTIFY_ID, notification);
    }

    @Override
    public void onDestroy() {
        super.onDestroy();
        if (headlessWebView != null) {
            mainHandler.post(() -> {
                headlessWebView.destroy();
                headlessWebView = null;
            });
        }
        if (mediaSession != null) {
            mediaSession.release();
        }
    }
}
