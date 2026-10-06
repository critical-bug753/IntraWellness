package com.intra.wellness.music;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.media.AudioAttributes;
import android.media.AudioFocusRequest;
import android.media.AudioManager;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.PowerManager;
import android.support.v4.media.MediaMetadataCompat;
import android.support.v4.media.session.MediaSessionCompat;
import android.support.v4.media.session.PlaybackStateCompat;
import android.view.View;
import android.view.ViewGroup;
import android.webkit.JavascriptInterface;
import android.webkit.WebChromeClient;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;

import androidx.annotation.NonNull;
import androidx.core.app.NotificationCompat;
import androidx.media.app.NotificationCompat.MediaStyle;

import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/**
 * Robust YouTube Player singleton.
 * Restores sound by aligning origin security and unmuting on load.
 * Maintains background playback through aggressive visibility spoofing and native audio focus.
 */
public final class IntraMusicPlayer {

    public static final String ACTION_TOGGLE = "com.intra.wellness.music.ACTION_TOGGLE";
    public static final String ACTION_NEXT = "com.intra.wellness.music.ACTION_NEXT";
    public static final String ACTION_PREVIOUS = "com.intra.wellness.music.ACTION_PREVIOUS";

    private static final String PLAYER_ORIGIN = "https://www.youtube.com";
    private static final String KEEP_ALIVE_CHANNEL_ID = "intra_music_keepalive";
    private static final int KEEP_ALIVE_NOTIFICATION_ID = 4242;

    private static IntraMusicPlayer instance;

    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private WebView playbackWebView;
    private FrameLayout dummyParent;
    private final List<PlayerListener> listeners = new ArrayList<>();
    private List<YouTubeTrack> currentPlaylist = new ArrayList<>();
    private int currentIndex = -1;
    private int searchGeneration;
    private YouTubeTrack currentTrack;
    private boolean playerReady;
    private boolean isPlaying;
    private boolean desiredPlaying = false;
    private Boolean pendingPlaybackState;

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
        dummyParent = new FrameLayout(appContext);

        playbackWebView = new WebView(appContext);
        WebSettings settings = playbackWebView.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setDatabaseEnabled(true);
        settings.setMediaPlaybackRequiresUserGesture(false);
        
        // Standard Mobile User Agent
        settings.setUserAgentString("Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Mobile Safari/537.36");
        
        playbackWebView.setWebChromeClient(new WebChromeClient());
        playbackWebView.setWebViewClient(new WebViewClient()); 
        playbackWebView.setBackgroundColor(android.graphics.Color.BLACK);
        
        // Attach to dummy parent to keep WebView context active
        dummyParent.addView(playbackWebView, new FrameLayout.LayoutParams(1, 1));
        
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
                    // YT.PlayerState.PLAYING = 1, BUFFERING = 3
                    boolean playing = (state == 1 || state == 3);
                    
                    // If player auto-pauses in background, force it back on
                    if (state == 2 && desiredPlaying && keepPlayingInBackground) {
                        applyPlaybackState(true);
                    }

                    if (isPlaying != playing) {
                        isPlaying = playing;
                        if (isPlaying) {
                            startBackgroundKeepAlive();
                        }
                        for (PlayerListener listener : new ArrayList<>(listeners)) {
                            listener.onPlaybackStateChanged(isPlaying);
                        }
                    }
                    if (state == 0) { // ENDED
                        nextTrack();
                    }
                });
            }
        }, "IntraBridge");
    }

    public View getPlayerView() {
        return playbackWebView;
    }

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
        applyPlaybackState(true);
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
                + "<style>html,body,#player{width:100%;height:100%;margin:0;background:#000;overflow:hidden}</style>"
                + "<script>"
                + "(function() {"
                + "  function mockVisibility() {"
                + "    var getter = { get: function() { return 'visible'; }, configurable: true };"
                + "    var hiddenGetter = { get: function() { return false; }, configurable: true };"
                + "    try {"
                + "      Object.defineProperty(document, 'visibilityState', getter);"
                + "      Object.defineProperty(document, 'webkitVisibilityState', getter);"
                + "      Object.defineProperty(document, 'hidden', hiddenGetter);"
                + "      Object.defineProperty(document, 'webkitHidden', hiddenGetter);"
                + "      Object.defineProperty(document, 'hasFocus', { get: function() { return function() { return true; }; }, configurable: true });"
                + "    } catch(e) {}"
                + "  }"
                + "  mockVisibility();"
                + "  document.addEventListener('visibilitychange', function(e) { e.stopImmediatePropagation(); mockVisibility(); }, true);"
                + "  window.addEventListener('blur', function(e) { e.stopImmediatePropagation(); }, true);"
                + "  window.onblur = function() { mockVisibility(); };"
                + "  window.onfocus = function() { mockVisibility(); };"
                + "})();"
                + "</script>"
                + "</head><body>"
                + "<div id='player'></div><script>var intraPlayer;"
                + "function onYouTubeIframeAPIReady(){"
                + "  intraPlayer = new YT.Player('player',{"
                + "    height:'100%',width:'100%',videoId:" + safeId + ","
                + "    playerVars:{autoplay:1,controls:1,playsinline:1,enablejsapi:1,rel:0,origin:'" + PLAYER_ORIGIN + "'},"
                + "    events:{'onReady':function(e){ e.target.unMute(); e.target.playVideo(); IntraBridge.onPlayerReady();},'onStateChange':function(e){IntraBridge.onPlaybackState(e.data);}}"
                + "  });"
                + "}"
                + "</script><script src='https://www.youtube.com/iframe_api'></script></body></html>";
    }

    public void togglePlayPause() {
        applyPlaybackState(!isPlaying);
    }

    private void applyPlaybackState(boolean shouldPlay) {
        desiredPlaying = shouldPlay;
        if (playbackWebView == null || !playerReady) {
            pendingPlaybackState = shouldPlay;
            publishPlaybackState(shouldPlay);
            return;
        }
        if (shouldPlay) requestAudioFocus();
        playbackWebView.evaluateJavascript(shouldPlay
                ? "if(window.intraPlayer){window.intraPlayer.playVideo(); window.intraPlayer.unMute();}"
                : "if(window.intraPlayer){window.intraPlayer.pauseVideo();}", null);
        publishPlaybackState(shouldPlay);
    }

    private void publishPlaybackState(boolean playing) {
        isPlaying = playing;
        if (playing) {
            startBackgroundKeepAlive();
        }
        for (PlayerListener listener : new ArrayList<>(listeners)) {
            listener.onPlaybackStateChanged(isPlaying);
        }
    }

    private void requestAudioFocus() {
        AudioManager am = (AudioManager) appContext.getSystemService(Context.AUDIO_SERVICE);
        if (am == null) return;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            AudioAttributes attrs = new AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build();
            AudioFocusRequest focusRequest = new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
                    .setAudioAttributes(attrs)
                    .setOnAudioFocusChangeListener(i -> {})
                    .build();
            am.requestAudioFocus(focusRequest);
        } else {
            am.requestAudioFocus(i -> {}, AudioManager.STREAM_MUSIC, AudioManager.AUDIOFOCUS_GAIN);
        }
    }

    public void onPause() {
        if (keepPlayingInBackground) {
            if (playbackWebView != null) {
                // Ensure WebView remains attached to dummy parent when Activity is backgrounded
                mainHandler.post(() -> {
                    if (playbackWebView.getParent() != null && playbackWebView.getParent() != dummyParent) {
                        ((ViewGroup) playbackWebView.getParent()).removeView(playbackWebView);
                    }
                    if (playbackWebView.getParent() == null) {
                        dummyParent.addView(playbackWebView, new FrameLayout.LayoutParams(1, 1));
                    }
                });
                
                // Forcibly resume playback multiple times to override transition auto-pause
                for (int delay : new int[]{400, 1200, 2500}) {
                    mainHandler.postDelayed(() -> {
                        if (desiredPlaying && playbackWebView != null) {
                            playbackWebView.evaluateJavascript("if(window.intraPlayer) { window.intraPlayer.playVideo(); window.intraPlayer.unMute(); }", null);
                        }
                    }, delay);
                }
            }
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

    public void search(String query) {
        int generation = ++searchGeneration;
        YouTubeWebSearchEngine.searchWeb(query, new YouTubeWebSearchEngine.SearchCallback() {
            @Override public void onResults(List<YouTubeTrack> tracks) {
                if (generation != searchGeneration) return;
                currentPlaylist = tracks == null ? new ArrayList<>() : new ArrayList<>(tracks);
                for (PlayerListener listener : new ArrayList<>(listeners)) listener.onSearchResults(query, currentPlaylist);
            }
            @Override public void onError(String error) {
                if (generation != searchGeneration) return;
                for (PlayerListener listener : new ArrayList<>(listeners)) listener.onSearchError(query, error);
            }
        });
    }

    public static class KeepAliveService extends Service implements PlayerListener {
        private MediaSessionCompat mediaSession;
        private PowerManager.WakeLock wakeLock;

        @Override
        public void onCreate() {
            super.onCreate();
            mediaSession = new MediaSessionCompat(this, "IntraMusicPlayer");
            mediaSession.setCallback(new MediaSessionCompat.Callback() {
                @Override public void onPlay() { IntraMusicPlayer.getInstance().togglePlayPause(); }
                @Override public void onPause() { IntraMusicPlayer.getInstance().togglePlayPause(); }
                @Override public void onSkipToNext() { IntraMusicPlayer.getInstance().nextTrack(); }
                @Override public void onSkipToPrevious() { IntraMusicPlayer.getInstance().previousTrack(); }
            });
            mediaSession.setActive(true);

            PowerManager pm = (PowerManager) getSystemService(Context.POWER_SERVICE);
            wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "Intra:MusicWakeLock");
            wakeLock.acquire();

            createNotificationChannel();
            IntraMusicPlayer.getInstance().addListener(this);
            
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(KEEP_ALIVE_NOTIFICATION_ID, buildNotification(), ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK);
            } else {
                startForeground(KEEP_ALIVE_NOTIFICATION_ID, buildNotification());
            }
        }

        private void createNotificationChannel() {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                NotificationChannel channel = new NotificationChannel(
                        KEEP_ALIVE_CHANNEL_ID, "Music Playback", NotificationManager.IMPORTANCE_LOW);
                getSystemService(NotificationManager.class).createNotificationChannel(channel);
            }
        }

        private Notification buildNotification() {
            IntraMusicPlayer player = IntraMusicPlayer.getInstance();
            YouTubeTrack track = player.getCurrentTrack();
            boolean playing = player.isPlaying();

            PlaybackStateCompat.Builder stateBuilder = new PlaybackStateCompat.Builder()
                    .setActions(PlaybackStateCompat.ACTION_PLAY | PlaybackStateCompat.ACTION_PAUSE | PlaybackStateCompat.ACTION_SKIP_TO_NEXT | PlaybackStateCompat.ACTION_SKIP_TO_PREVIOUS)
                    .setState(playing ? PlaybackStateCompat.STATE_PLAYING : PlaybackStateCompat.STATE_PAUSED, PlaybackStateCompat.PLAYBACK_POSITION_UNKNOWN, 1.0f);
            mediaSession.setPlaybackState(stateBuilder.build());

            if (track != null) {
                mediaSession.setMetadata(new MediaMetadataCompat.Builder()
                        .putString(MediaMetadataCompat.METADATA_KEY_TITLE, track.getTitle())
                        .putString(MediaMetadataCompat.METADATA_KEY_ARTIST, track.getArtist()).build());
            }

            PendingIntent togglePending = PendingIntent.getService(this, 1, new Intent(this, KeepAliveService.class).setAction(ACTION_TOGGLE), PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
            PendingIntent nextPending = PendingIntent.getService(this, 2, new Intent(this, KeepAliveService.class).setAction(ACTION_NEXT), PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
            PendingIntent prevPending = PendingIntent.getService(this, 3, new Intent(this, KeepAliveService.class).setAction(ACTION_PREVIOUS), PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

            return new NotificationCompat.Builder(this, KEEP_ALIVE_CHANNEL_ID)
                    .setContentTitle(track != null ? track.getTitle() : "Intra Music")
                    .setContentText(track != null ? track.getArtist() : "Playing...")
                    .setSmallIcon(android.R.drawable.ic_media_play)
                    .setOngoing(playing)
                    .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
                    .addAction(android.R.drawable.ic_media_previous, "Previous", prevPending)
                    .addAction(playing ? android.R.drawable.ic_media_pause : android.R.drawable.ic_media_play, "Toggle", togglePending)
                    .addAction(android.R.drawable.ic_media_next, "Next", nextPending)
                    .setStyle(new MediaStyle().setShowActionsInCompactView(0, 1, 2).setMediaSession(mediaSession.getSessionToken()))
                    .build();
        }

        @Override
        public int onStartCommand(Intent intent, int flags, int startId) {
            if (intent != null && intent.getAction() != null) {
                switch (intent.getAction()) {
                    case ACTION_TOGGLE: IntraMusicPlayer.getInstance().togglePlayPause(); break;
                    case ACTION_NEXT: IntraMusicPlayer.getInstance().nextTrack(); break;
                    case ACTION_PREVIOUS: IntraMusicPlayer.getInstance().previousTrack(); break;
                }
            }
            return START_STICKY;
        }

        @Override public void onSearchResults(String q, List<YouTubeTrack> t) {}
        @Override public void onSearchError(String q, String e) {}
        @Override public void onTrackChanged(YouTubeTrack t) { updateNotification(); }
        @Override public void onPlaybackStateChanged(boolean p) { updateNotification(); }
        private void updateNotification() { getSystemService(NotificationManager.class).notify(KEEP_ALIVE_NOTIFICATION_ID, buildNotification()); }
        @Override public void onDestroy() { IntraMusicPlayer.getInstance().removeListener(this); if (mediaSession != null) mediaSession.release(); if (wakeLock != null && wakeLock.isHeld()) wakeLock.release(); super.onDestroy(); }
        @Override public IBinder onBind(Intent intent) { return null; }
    }
}