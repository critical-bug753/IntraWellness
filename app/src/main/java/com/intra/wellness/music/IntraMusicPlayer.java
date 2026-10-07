package com.intra.wellness.music;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.support.v4.media.session.MediaSessionCompat;
import android.view.View;
import android.webkit.JavascriptInterface;
import android.webkit.WebChromeClient;
import android.webkit.WebSettings;
import android.webkit.WebView;

import androidx.annotation.NonNull;
import androidx.core.app.NotificationCompat;
import androidx.media.app.NotificationCompat.MediaStyle;

import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/**
 * YouTube Data API search plus an official embedded player controlled by native buttons.
 * Supports background survival via a foreground service with full media controls.
 */
public final class IntraMusicPlayer {

    public static final String ACTION_TOGGLE = "com.intra.wellness.music.ACTION_TOGGLE";
    public static final String ACTION_NEXT = "com.intra.wellness.music.ACTION_NEXT";
    public static final String ACTION_PREVIOUS = "com.intra.wellness.music.ACTION_PREVIOUS";

    private static final String PLAYER_ORIGIN = "https://com.intra.wellness";
    private static final String KEEP_ALIVE_CHANNEL_ID = "intra_music_keepalive";
    private static final int KEEP_ALIVE_NOTIFICATION_ID = 4242;

    private static IntraMusicPlayer instance;

    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private WebView playbackWebView;
    private final List<PlayerListener> listeners = new ArrayList<>();
    private List<YouTubeTrack> currentPlaylist = new ArrayList<>();
    private int currentIndex = -1;
    private int searchGeneration;
    private YouTubeTrack currentTrack;
    private boolean playerReady;
    private boolean isPlaying;
    private Boolean pendingPlaybackState;

    /** When true, onPause does NOT destroy the WebView / stop playback. */
    private boolean keepPlayingInBackground = false;

    private Context appContext; 

    public interface PlayerListener {
        void onSearchResults(String query, List<YouTubeTrack> tracks);
        void onSearchError(String query, String error);
        void onTrackChanged(YouTubeTrack track);
        void onPlaybackStateChanged(boolean isPlaying);
    }

    private IntraMusicPlayer() { }

    public static synchronized IntraMusicPlayer getInstance() {
        if (instance == null) instance = new IntraMusicPlayer();
        return instance;
    }

    public void initPlayer(Context context) {
        if (playbackWebView != null) return;

        appContext = context.getApplicationContext();

        playbackWebView = new WebView(context);
        WebSettings settings = playbackWebView.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setMediaPlaybackRequiresUserGesture(false);
        settings.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
        playbackWebView.setWebChromeClient(new WebChromeClient());
        playbackWebView.setBackgroundColor(android.graphics.Color.BLACK);
        playbackWebView.addJavascriptInterface(new Object() {
            @JavascriptInterface
            public void onPlayerReady() {
                mainHandler.post(() -> {
                    playerReady = true;
                    if (pendingPlaybackState != null) {
                        boolean shouldPlay = pendingPlaybackState;
                        pendingPlaybackState = null;
                        applyPlaybackState(shouldPlay);
                    }
                });
            }

            @JavascriptInterface
            public void onPlaybackState(int state) {
                mainHandler.post(() -> {
                    boolean playing = state == 1;
                    if (isPlaying != playing) {
                        isPlaying = playing;
                        if (isPlaying) {
                            startBackgroundKeepAlive();
                        }
                        for (PlayerListener listener : new ArrayList<>(listeners)) {
                            listener.onPlaybackStateChanged(isPlaying);
                        }
                    }
                });
            }
        }, "IntraBridge");
    }

    public View getPlayerView() {
        return playbackWebView;
    }

    /**
     * Call this when you want the process to stay alive
     * even after the Activity is backgrounded.
     */
    public void startBackgroundKeepAlive() {
        keepPlayingInBackground = true;
        if (appContext == null) return;

        Intent i = new Intent(appContext, KeepAliveService.class);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            appContext.startForegroundService(i);
        } else {
            appContext.startService(i);
        }
    }

    public void stopBackgroundKeepAlive() {
        keepPlayingInBackground = false;
        if (appContext == null) return;
        appContext.stopService(new Intent(appContext, KeepAliveService.class));
    }

    public boolean isKeepAliveActive() {
        return keepPlayingInBackground;
    }

    public void search(String query) {
        String requestedQuery = query == null ? "" : query.trim();
        int generation = ++searchGeneration;
        YouTubeWebSearchEngine.searchWeb(requestedQuery, new YouTubeWebSearchEngine.SearchCallback() {
            @Override public void onResults(List<YouTubeTrack> tracks) {
                if (generation != searchGeneration) return;
                List<YouTubeTrack> results = tracks == null ? new ArrayList<>() : new ArrayList<>(tracks);
                currentPlaylist = results;
                currentIndex = -1;
                for (PlayerListener listener : new ArrayList<>(listeners)) {
                    listener.onSearchResults(requestedQuery, results);
                }
            }

            @Override public void onError(String error) {
                if (generation != searchGeneration) return;
                for (PlayerListener listener : new ArrayList<>(listeners)) {
                    listener.onSearchError(requestedQuery, error);
                }
            }
        });
    }

    public void playTrack(YouTubeTrack track) {
        if (track == null || track.getId().isEmpty() || playbackWebView == null) return;
        currentTrack = track;
        currentIndex = -1;
        for (int i = 0; i < currentPlaylist.size(); i++) {
            if (currentPlaylist.get(i).getId().equals(track.getId())) {
                currentIndex = i;
                break;
            }
        }
        loadCurrentTrack();
        for (PlayerListener listener : new ArrayList<>(listeners)) {
            listener.onTrackChanged(track);
        }
        publishPlaybackState(false);
    }

    private void loadCurrentTrack() {
        if (playbackWebView == null || currentTrack == null) return;
        playerReady = false;
        pendingPlaybackState = null;
        String html = buildPlayerHtml(currentTrack.getId());
        playbackWebView.loadDataWithBaseURL(PLAYER_ORIGIN + "/", html, "text/html", "UTF-8", null);
    }

    private String buildPlayerHtml(String videoId) {
        String safeId = JSONObject.quote(videoId);
        return "<!doctype html><html><head><meta name='viewport' content='width=device-width,initial-scale=1,maximum-scale=1'>"
                + "<style>html,body,#player{width:100%;height:100%;margin:0;background:#000;overflow:hidden}</style></head><body>"
                + "<div id='player'></div><script>var intraPlayer;"
                + "function onYouTubeIframeAPIReady(){intraPlayer=new YT.Player('player',{height:'100%',width:'100%',videoId:" + safeId
                + ",playerVars:{autoplay:0,controls:1,playsinline:1,enablejsapi:1,rel:0,origin:'" + PLAYER_ORIGIN + "'},"
                + "events:{onReady:function(){IntraBridge.onPlayerReady();},onStateChange:function(e){IntraBridge.onPlaybackState(e.data);}}});}"
                + "</script><script src='https://www.youtube.com/iframe_api'></script></body></html>";
    }

    public void togglePlayPause() {
        boolean currentOrPending = pendingPlaybackState == null ? isPlaying : pendingPlaybackState;
        boolean desiredState = !currentOrPending;
        if (!playerReady) {
            pendingPlaybackState = desiredState;
            publishPlaybackState(desiredState);
        } else {
            applyPlaybackState(desiredState);
        }
    }

    private void applyPlaybackState(boolean shouldPlay) {
        if (playbackWebView == null || !playerReady) return;
        playbackWebView.evaluateJavascript(shouldPlay
                ? "if(window.intraPlayer){window.intraPlayer.playVideo();}"
                : "if(window.intraPlayer){window.intraPlayer.pauseVideo();}", null);
        publishPlaybackState(shouldPlay);
    }

    private void publishPlaybackState(boolean playing) {
        isPlaying = playing;
        if (playing) {
            startBackgroundKeepAlive();
        }
        for (PlayerListener listener : new ArrayList<>(listeners)) {
            listener.onPlaybackStateChanged(playing);
        }
    }

    public void onPause() {
        if (keepPlayingInBackground) {
            return;
        }
        if (playbackWebView != null) {
            playerReady = false;
            isPlaying = false;
            playbackWebView.onPause();
            playbackWebView.loadUrl("about:blank");
        }
    }

    public void onResume() {
        if (playbackWebView != null) {
            playbackWebView.onResume();
        }
        if (!keepPlayingInBackground && playbackWebView != null && currentTrack != null) {
            loadCurrentTrack();
        }
    }

    public void nextTrack() {
        if (currentPlaylist.isEmpty()) return;
        int next = currentIndex < 0 ? 0 : (currentIndex + 1) % currentPlaylist.size();
        playTrack(currentPlaylist.get(next));
    }

    public void previousTrack() {
        if (currentPlaylist.isEmpty()) return;
        int previous = currentIndex <= 0 ? currentPlaylist.size() - 1 : currentIndex - 1;
        playTrack(currentPlaylist.get(previous));
    }

    public void addListener(PlayerListener listener) {
        if (!listeners.contains(listener)) listeners.add(listener);
        listener.onPlaybackStateChanged(isPlaying);
        if (currentTrack != null) listener.onTrackChanged(currentTrack);
    }

    public void removeListener(PlayerListener listener) {
        listeners.remove(listener);
    }

    public YouTubeTrack getCurrentTrack() { return currentTrack; }
    public boolean isPlaying() { return isPlaying; }

    public static class KeepAliveService extends Service implements PlayerListener {

        private MediaSessionCompat mediaSession;

        @Override
        public void onCreate() {
            super.onCreate();
            mediaSession = new MediaSessionCompat(this, "IntraMusicPlayer");
            createNotificationChannel();
            IntraMusicPlayer.getInstance().addListener(this);
            startForeground(KEEP_ALIVE_NOTIFICATION_ID, buildNotification());
        }

        private void createNotificationChannel() {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                NotificationChannel channel = new NotificationChannel(
                        KEEP_ALIVE_CHANNEL_ID,
                        "Music / Connection Keep-Alive",
                        NotificationManager.IMPORTANCE_LOW
                );
                channel.setDescription("Keeps the app process alive while music plays");
                NotificationManager nm = getSystemService(NotificationManager.class);
                if (nm != null) nm.createNotificationChannel(channel);
            }
        }

        private Notification buildNotification() {
            IntraMusicPlayer player = IntraMusicPlayer.getInstance();
            YouTubeTrack track = player.getCurrentTrack();
            boolean playing = player.isPlaying();

            Intent toggleIntent = new Intent(this, KeepAliveService.class).setAction(ACTION_TOGGLE);
            PendingIntent togglePending = PendingIntent.getService(this, 1, toggleIntent, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

            Intent nextIntent = new Intent(this, KeepAliveService.class).setAction(ACTION_NEXT);
            PendingIntent nextPending = PendingIntent.getService(this, 2, nextIntent, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

            Intent prevIntent = new Intent(this, KeepAliveService.class).setAction(ACTION_PREVIOUS);
            PendingIntent prevPending = PendingIntent.getService(this, 3, prevIntent, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

            int playPauseIcon = playing ? android.R.drawable.ic_media_pause : android.R.drawable.ic_media_play;

            return new NotificationCompat.Builder(this, KEEP_ALIVE_CHANNEL_ID)
                    .setContentTitle(track != null ? track.getTitle() : "Intra Music")
                    .setContentText(track != null ? track.getArtist() : "Streaming...")
                    .setSmallIcon(android.R.drawable.ic_media_play)
                    .setOngoing(true)
                    .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
                    .addAction(android.R.drawable.ic_media_previous, "Previous", prevPending)
                    .addAction(playPauseIcon, "Toggle", togglePending)
                    .addAction(android.R.drawable.ic_media_next, "Next", nextPending)
                    .setStyle(new androidx.media.app.NotificationCompat.MediaStyle()
                            .setShowActionsInCompactView(0, 1, 2)
                            .setMediaSession(mediaSession.getSessionToken()))
                    .build();
        }

        @Override
        public int onStartCommand(Intent intent, int flags, int startId) {
            if (intent != null && intent.getAction() != null) {
                switch (intent.getAction()) {
                    case ACTION_TOGGLE:
                        IntraMusicPlayer.getInstance().togglePlayPause();
                        break;
                    case ACTION_NEXT:
                        IntraMusicPlayer.getInstance().nextTrack();
                        break;
                    case ACTION_PREVIOUS:
                        IntraMusicPlayer.getInstance().previousTrack();
                        break;
                }
            }
            return START_STICKY;
        }

        @Override public void onSearchResults(String query, List<YouTubeTrack> tracks) {}
        @Override public void onSearchError(String query, String error) {}
        @Override public void onTrackChanged(YouTubeTrack track) { updateNotification(); }
        @Override public void onPlaybackStateChanged(boolean isPlaying) { updateNotification(); }

        private void updateNotification() {
            NotificationManager nm = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm != null) {
                nm.notify(KEEP_ALIVE_NOTIFICATION_ID, buildNotification());
            }
        }

        @Override
        public void onDestroy() {
            IntraMusicPlayer.getInstance().removeListener(this);
            if (mediaSession != null) {
                mediaSession.release();
            }
            super.onDestroy();
        }

        @Override
        public IBinder onBind(Intent intent) {
            return null;
        }
    }
}
