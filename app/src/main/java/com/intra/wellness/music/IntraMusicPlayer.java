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

import androidx.core.app.NotificationCompat;
import androidx.media.app.NotificationCompat.MediaStyle;

import org.json.JSONObject;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicLong;

/**
 * YouTube embed player with auto-start + background survival.
 *
 * Manifest (required):
 *
 * <uses-permission android:name="android.permission.FOREGROUND_SERVICE" />
 * <uses-permission android:name="android.permission.FOREGROUND_SERVICE_MEDIA_PLAYBACK" />
 * <uses-permission android:name="android.permission.POST_NOTIFICATIONS" />
 * <uses-permission android:name="android.permission.WAKE_LOCK" />
 *
 * <service
 *     android:name="com.intra.wellness.music.IntraMusicPlayer$KeepAliveService"
 *     android:exported="false"
 *     android:foregroundServiceType="mediaPlayback" />
 */
public final class IntraMusicPlayer {

    public static final String ACTION_TOGGLE   = "com.intra.wellness.music.ACTION_TOGGLE";
    public static final String ACTION_NEXT     = "com.intra.wellness.music.ACTION_NEXT";
    public static final String ACTION_PREVIOUS = "com.intra.wellness.music.ACTION_PREVIOUS";

    private static final String PLAYER_ORIGIN             = "https://com.intra.wellness";
    private static final String KEEP_ALIVE_CHANNEL_ID     = "intra_music_keepalive";
    private static final int    KEEP_ALIVE_NOTIFICATION_ID = 4242;

    private static IntraMusicPlayer instance;

    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private BackgroundPlayWebView playbackWebView;
    private final List<PlayerListener> listeners = new ArrayList<>();
    private List<YouTubeTrack> currentPlaylist = new ArrayList<>();
    private int currentIndex = -1;
    private int searchGeneration;
    private YouTubeTrack currentTrack;
    private boolean playerReady;
    private boolean isPlaying;
    private Boolean pendingPlaybackState;
    private boolean keepPlayingInBackground = false;
    private Context appContext;

    private final AtomicLong currentPositionMs = new AtomicLong(0);
    private final AtomicLong durationMs = new AtomicLong(0);
    private static final long POSITION_POLL_INTERVAL_MS = 1000L;

    private AudioManager audioManager;
    private AudioFocusRequest audioFocusRequest;

    private final Runnable positionPoller = new Runnable() {
        @Override
        public void run() {
            if (playbackWebView != null && playerReady && isPlaying) {
                playbackWebView.evaluateJavascript(
                        "if(window.intraPlayer){" +
                                "  IntraBridge.onPosition(" +
                                "    window.intraPlayer.getCurrentTime()*1000," +
                                "    window.intraPlayer.getDuration()*1000);" +
                                "}", null);
            }
            if (isPlaying) {
                mainHandler.postDelayed(this, POSITION_POLL_INTERVAL_MS);
            }
        }
    };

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

    // -------------------------------------------------------------------------
    // WebView that never pauses media
    // -------------------------------------------------------------------------
    public static class BackgroundPlayWebView extends WebView {
        public BackgroundPlayWebView(Context context) {
            super(context);
        }

        @Override
        public void onPause() {
            // Intentionally empty – never pause media
        }

        @Override
        public void onResume() {
            super.onResume();
        }

        @Override
        protected void onWindowVisibilityChanged(int visibility) {
            // Always report VISIBLE to Chromium
            if (visibility != View.GONE) {
                super.onWindowVisibilityChanged(View.VISIBLE);
            }
        }
    }

    // -------------------------------------------------------------------------
    // Init – creates a 0×0 WebView
    // -------------------------------------------------------------------------
    public void initPlayer(Context context) {
        if (playbackWebView != null) return;

        appContext = context.getApplicationContext();
        audioManager = (AudioManager) appContext.getSystemService(Context.AUDIO_SERVICE);

        playbackWebView = new BackgroundPlayWebView(appContext);

        // Force 0×0 so the surface is invisible
        ViewGroup.LayoutParams zero = new ViewGroup.LayoutParams(0, 0);
        playbackWebView.setLayoutParams(zero);
        playbackWebView.measure(
                View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.EXACTLY));
        playbackWebView.layout(0, 0, 0, 0);

        WebSettings settings = playbackWebView.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setMediaPlaybackRequiresUserGesture(false);   // required for autoplay
        settings.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
        settings.setAllowFileAccess(true);
        settings.setAllowContentAccess(true);
        settings.setOffscreenPreRaster(true);

        playbackWebView.setWebChromeClient(new WebChromeClient());
        playbackWebView.setBackgroundColor(android.graphics.Color.TRANSPARENT);

        playbackWebView.setWebViewClient(new WebViewClient() {
            @Override
            public void onPageFinished(WebView view, String url) {
                injectVisibilitySpoof(view);
            }
        });

        playbackWebView.addJavascriptInterface(new Object() {
            @JavascriptInterface
            public void onPlayerReady() {
                mainHandler.post(() -> {
                    playerReady = true;
                    injectVisibilitySpoof(playbackWebView);

                    // Auto-start
                    applyPlaybackState(true);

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
                    boolean playing = (state == 1);
                    if (isPlaying != playing) {
                        isPlaying = playing;
                        if (isPlaying) {
                            requestAudioFocus();
                            startBackgroundKeepAlive();
                            startPositionPolling();
                        } else {
                            stopPositionPolling();
                        }
                        for (PlayerListener l : new ArrayList<>(listeners)) {
                            l.onPlaybackStateChanged(isPlaying);
                        }
                    }
                    if (state == 0) { // ended
                        nextTrack();
                    }
                });
            }

            @JavascriptInterface
            public void onPosition(double positionMs, double duration) {
                mainHandler.post(() -> {
                    currentPositionMs.set(Math.max(0, (long) positionMs));
                    if (duration > 0) durationMs.set((long) duration);
                });
            }
        }, "IntraBridge");
    }

    /** Spoofs Page Visibility API so YouTube thinks the page is still visible. */
    private void injectVisibilitySpoof(WebView webView) {
        if (webView == null) return;
        String js =
                "(function(){" +
                        "  try {" +
                        "    Object.defineProperty(document,'hidden',{get:function(){return false},configurable:true});" +
                        "    Object.defineProperty(document,'visibilityState',{get:function(){return 'visible'},configurable:true});" +
                        "    document.addEventListener('visibilitychange',function(e){e.stopImmediatePropagation()},true);" +
                        "    window.addEventListener('visibilitychange',function(e){e.stopImmediatePropagation()},true);" +
                        "    Object.defineProperty(document,'webkitHidden',{get:function(){return false},configurable:true});" +
                        "    Object.defineProperty(document,'webkitVisibilityState',{get:function(){return 'visible'},configurable:true});" +
                        "  } catch(e){}" +
                        "})();";
        webView.evaluateJavascript(js, null);
    }

    /**
     * Returns the (0×0) WebView.
     * You can add it to your FrameLayout if you want, but it stays invisible.
     */
    public View getPlayerView() {
        return playbackWebView;
    }

    // -------------------------------------------------------------------------
    // Audio focus
    // -------------------------------------------------------------------------
    private void requestAudioFocus() {
        if (audioManager == null) return;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            if (audioFocusRequest == null) {
                audioFocusRequest = new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
                        .setAudioAttributes(new AudioAttributes.Builder()
                                .setUsage(AudioAttributes.USAGE_MEDIA)
                                .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                                .build())
                        .setOnAudioFocusChangeListener(focusChange -> { /* optional */ })
                        .build();
            }
            audioManager.requestAudioFocus(audioFocusRequest);
        } else {
            audioManager.requestAudioFocus(null, AudioManager.STREAM_MUSIC, AudioManager.AUDIOFOCUS_GAIN);
        }
    }

    // -------------------------------------------------------------------------
    // Keep-alive service
    // -------------------------------------------------------------------------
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
        stopPositionPolling();
        if (appContext == null) return;
        appContext.stopService(new Intent(appContext, KeepAliveService.class));
    }

    public boolean isKeepAliveActive() {
        return keepPlayingInBackground;
    }

    private String lastSearchQuery = "";
    private final Set<String> playedTrackIds = new HashSet<>();
    private boolean isFetchingRelated = false;
    private boolean aiRecommendationsPlaylist = false;

    // -------------------------------------------------------------------------
    // Search
    // -------------------------------------------------------------------------
    public void search(String query) {
        String requestedQuery = query == null ? "" : query.trim();
        if (!requestedQuery.isEmpty()) {
            lastSearchQuery = requestedQuery;
        }
        int generation = ++searchGeneration;
        YouTubeWebSearchEngine.searchWeb(requestedQuery, new YouTubeWebSearchEngine.SearchCallback() {
            @Override public void onResults(List<YouTubeTrack> tracks) {
                if (generation != searchGeneration) return;
                List<YouTubeTrack> results = filterDuplicatesAndPlayed(tracks, null);
                currentPlaylist = results;
                currentIndex = -1;
                aiRecommendationsPlaylist = false;
                for (PlayerListener l : new ArrayList<>(listeners)) {
                    l.onSearchResults(requestedQuery, results);
                }
            }
            @Override public void onError(String error) {
                if (generation != searchGeneration) return;
                for (PlayerListener l : new ArrayList<>(listeners)) {
                    l.onSearchError(requestedQuery, error);
                }
            }
        });
    }

    // -------------------------------------------------------------------------
    // Playback control
    // -------------------------------------------------------------------------
    public void playTrack(YouTubeTrack track) {
        if (track == null || track.getId().isEmpty() || playbackWebView == null) return;

        aiRecommendationsPlaylist = false;
        playedTrackIds.add(track.getId());
        currentTrack = track;

        // Check if track is already at current position in radio queue
        if (currentIndex >= 0 && currentIndex < currentPlaylist.size() && currentPlaylist.get(currentIndex).getId().equals(track.getId())) {
            currentPositionMs.set(0);
            durationMs.set(0);
            loadCurrentTrack();
            for (PlayerListener l : new ArrayList<>(listeners)) {
                l.onTrackChanged(track);
            }
            pendingPlaybackState = true;
            publishPlaybackState(true);
            return;
        }

        // Start a fresh Radio Station Queue for this selected song
        List<YouTubeTrack> radioQueue = new ArrayList<>();
        radioQueue.add(track);
        currentPlaylist = radioQueue;
        currentIndex = 0;

        fetchRecommendedRadioStation(track);

        currentPositionMs.set(0);
        durationMs.set(0);
        loadCurrentTrack();
        for (PlayerListener l : new ArrayList<>(listeners)) {
            l.onTrackChanged(track);
        }
        pendingPlaybackState = true;
        publishPlaybackState(true);
    }

    private void playTrackFromQueue(YouTubeTrack track, int queueIndex) {
        if (track == null || track.getId().isEmpty() || playbackWebView == null) return;

        playedTrackIds.add(track.getId());
        currentTrack = track;
        currentIndex = queueIndex;

        if (!aiRecommendationsPlaylist && currentPlaylist.size() - (currentIndex + 1) <= 3) {
            fetchRecommendedRadioStation(track);
        }

        currentPositionMs.set(0);
        durationMs.set(0);
        loadCurrentTrack();
        for (PlayerListener l : new ArrayList<>(listeners)) {
            l.onTrackChanged(track);
        }
        pendingPlaybackState = true;
        publishPlaybackState(true);
    }

    public List<YouTubeTrack> getCurrentPlaylist() {
        return new ArrayList<>(currentPlaylist);
    }

    /** Replaces the current queue with a set of AI-ranked, playable YouTube tracks. */
    public void setPlaylist(List<YouTubeTrack> tracks) {
        currentPlaylist = tracks == null ? new ArrayList<>() : new ArrayList<>(tracks);
        currentIndex = -1;
        aiRecommendationsPlaylist = true;
    }

    /** Plays a selected track while preserving the AI-ranked queue for Next/Previous. */
    public void playTrackFromPlaylist(List<YouTubeTrack> tracks, int position) {
        setPlaylist(tracks);
        if (position < 0 || position >= currentPlaylist.size()) return;
        playTrackFromQueue(currentPlaylist.get(position), position);
    }

    public boolean isAiRecommendationsPlaylist() {
        return aiRecommendationsPlaylist;
    }

    private void fetchRecommendedRadioStation(YouTubeTrack track) {
        if (isFetchingRelated || track == null) return;
        isFetchingRelated = true;

        String artist = track.getExtractedArtist();
        String title = track.getExtractedTitle();
        String query;
        if (artist != null && !artist.isEmpty() && !"YouTube".equalsIgnoreCase(artist) && !"Artist".equalsIgnoreCase(artist) && !"Unknown Artist".equalsIgnoreCase(artist)) {
            query = artist + " official audio songs";
        } else if (lastSearchQuery != null && !lastSearchQuery.isEmpty()) {
            query = lastSearchQuery + " songs audio";
        } else {
            query = title + " music songs";
        }

        YouTubeWebSearchEngine.searchWeb(query, new YouTubeWebSearchEngine.SearchCallback() {
            @Override
            public void onResults(List<YouTubeTrack> tracks) {
                isFetchingRelated = false;
                if (tracks != null && !tracks.isEmpty()) {
                    List<YouTubeTrack> differentSongs = filterDifferentSongs(tracks, track);
                    if (!differentSongs.isEmpty()) {
                        // Append DIFFERENT songs to current radio queue
                        currentPlaylist.addAll(differentSongs);
                        for (PlayerListener l : new ArrayList<>(listeners)) {
                            l.onSearchResults("RADIO_STATION:" + track.getId(), currentPlaylist);
                        }
                    }
                }
            }

            @Override
            public void onError(String error) {
                isFetchingRelated = false;
            }
        });
    }

    private static String cleanSongTitle(String title) {
        if (title == null) return "";
        return title.replaceAll("(?i)\\(.*?\\)|\\[.*?\\]|official|video|lyric|audio|full song|hd|4k|remix|cover|feat.*", "")
                .trim().toLowerCase();
    }

    private List<YouTubeTrack> filterDifferentSongs(List<YouTubeTrack> incoming, YouTubeTrack baseTrack) {
        String baseTitleClean = baseTrack != null ? cleanSongTitle(baseTrack.getTitle()) : "";
        Set<String> seenIds = new HashSet<>(playedTrackIds);
        if (baseTrack != null) seenIds.add(baseTrack.getId());

        Set<String> seenTitles = new HashSet<>();
        if (!baseTitleClean.isEmpty()) {
            seenTitles.add(baseTitleClean);
        }

        List<YouTubeTrack> filtered = new ArrayList<>();
        if (incoming != null) {
            for (YouTubeTrack t : incoming) {
                if (t == null || t.getId().isEmpty()) continue;
                if (seenIds.contains(t.getId())) continue;

                String tTitleClean = cleanSongTitle(t.getTitle());
                if (!tTitleClean.isEmpty() && seenTitles.contains(tTitleClean)) {
                    continue;
                }

                seenIds.add(t.getId());
                if (!tTitleClean.isEmpty()) seenTitles.add(tTitleClean);
                filtered.add(t);
            }
        }
        return filtered;
    }

    private List<YouTubeTrack> filterDuplicatesAndPlayed(List<YouTubeTrack> incoming, List<YouTubeTrack> existing) {
        Set<String> seenIds = new HashSet<>(playedTrackIds);
        if (existing != null) {
            for (YouTubeTrack t : existing) {
                if (t != null) seenIds.add(t.getId());
            }
        }
        List<YouTubeTrack> filtered = new ArrayList<>();
        if (incoming != null) {
            for (YouTubeTrack t : incoming) {
                if (t != null && !t.getId().isEmpty() && !seenIds.contains(t.getId())) {
                    seenIds.add(t.getId());
                    filtered.add(t);
                }
            }
        }
        return filtered;
    }

    private void loadCurrentTrack() {
        if (playbackWebView == null || currentTrack == null) return;
        playerReady = false;
        pendingPlaybackState = true;   // always auto-play after load
        String html = buildPlayerHtml(currentTrack.getId());
        playbackWebView.loadDataWithBaseURL(PLAYER_ORIGIN + "/", html, "text/html", "UTF-8", null);
    }

    private String buildPlayerHtml(String videoId) {
        String safeId = JSONObject.quote(videoId);

        String spoofScript =
                "Object.defineProperty(document,'hidden',{get:function(){return false},configurable:true});" +
                        "Object.defineProperty(document,'visibilityState',{get:function(){return 'visible'},configurable:true});" +
                        "document.addEventListener('visibilitychange',function(e){e.stopImmediatePropagation()},true);" +
                        "Object.defineProperty(document,'webkitHidden',{get:function(){return false},configurable:true});" +
                        "Object.defineProperty(document,'webkitVisibilityState',{get:function(){return 'visible'},configurable:true});";

        return "<!doctype html><html><head>" +
                "<meta name='viewport' content='width=device-width,initial-scale=1,maximum-scale=1'>" +
                "<style>html,body,#player{width:1px;height:1px;margin:0;padding:0;overflow:hidden;opacity:0;pointer-events:none;}</style>" +
                "<script>" + spoofScript + "</script>" +
                "</head><body>" +
                "<div id='player'></div>" +
                "<script>var intraPlayer;" +
                "function onYouTubeIframeAPIReady(){" +
                "  intraPlayer=new YT.Player('player',{" +
                "    height:'1',width:'1',videoId:" + safeId + "," +
                "    playerVars:{" +
                "      autoplay:1," +
                "      controls:0," +
                "      playsinline:1," +
                "      enablejsapi:1," +
                "      rel:0," +
                "      modestbranding:1," +
                "      origin:'" + PLAYER_ORIGIN + "'" +
                "    }," +
                "    events:{" +
                "      onReady:function(e){" +
                "        IntraBridge.onPlayerReady();" +
                "        try{e.target.playVideo();}catch(ex){}" +
                "      }," +
                "      onStateChange:function(e){IntraBridge.onPlaybackState(e.data);}" +
                "    }" +
                "  });" +
                "}" +
                "</script>" +
                "<script src='https://www.youtube.com/iframe_api'></script>" +
                "</body></html>";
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

    public void play() {
        if (!playerReady) {
            pendingPlaybackState = true;
            publishPlaybackState(true);
        } else {
            applyPlaybackState(true);
        }
    }

    public void pause() {
        if (!playerReady) {
            pendingPlaybackState = false;
            publishPlaybackState(false);
        } else {
            applyPlaybackState(false);
        }
    }

    public void stop() {
        pause();
        stopBackgroundKeepAlive();
    }

    private void applyPlaybackState(boolean shouldPlay) {
        if (playbackWebView == null || !playerReady) return;
        if (shouldPlay) requestAudioFocus();
        playbackWebView.evaluateJavascript(
                shouldPlay
                        ? "if(window.intraPlayer){window.intraPlayer.playVideo();}"
                        : "if(window.intraPlayer){window.intraPlayer.pauseVideo();}",
                null);
        publishPlaybackState(shouldPlay);
    }

    public void seekTo(long positionMs) {
        if (playbackWebView == null || !playerReady) return;
        double seconds = Math.max(0, positionMs) / 1000.0;
        playbackWebView.evaluateJavascript(
                "if(window.intraPlayer){window.intraPlayer.seekTo(" + seconds + ",true);}", null);
        currentPositionMs.set(positionMs);
    }

    public long getCurrentPositionMs() { return currentPositionMs.get(); }
    public long getDurationMs()        { return durationMs.get(); }

    private void publishPlaybackState(boolean playing) {
        isPlaying = playing;
        if (playing) {
            startBackgroundKeepAlive();
            startPositionPolling();
        } else {
            stopPositionPolling();
        }
        for (PlayerListener l : new ArrayList<>(listeners)) {
            l.onPlaybackStateChanged(playing);
        }
    }

    private void startPositionPolling() {
        mainHandler.removeCallbacks(positionPoller);
        mainHandler.post(positionPoller);
    }

    private void stopPositionPolling() {
        mainHandler.removeCallbacks(positionPoller);
    }

    /**
     * CRITICAL: while keep-alive is active we do NOTHING.
     * Never call webView.onPause(), never change size, never destroy.
     */
    public void onPause() {
        if (keepPlayingInBackground) return;
        if (playbackWebView != null) {
            playerReady = false;
            isPlaying = false;
            stopPositionPolling();
            playbackWebView.loadUrl("about:blank");
        }
    }

    public void onResume() {
        if (playbackWebView != null) {
            playbackWebView.onResume();
            injectVisibilitySpoof(playbackWebView);
        }
        if (!keepPlayingInBackground && playbackWebView != null && currentTrack != null) {
            loadCurrentTrack();
        }
    }

    public void nextTrack() {
        if (currentPlaylist.isEmpty()) return;
        int nextIndex = currentIndex + 1;
        if (nextIndex >= currentPlaylist.size()) {
            if (!aiRecommendationsPlaylist && currentTrack != null) {
                fetchRecommendedRadioStation(currentTrack);
            }
            nextIndex = 0;
        }
        if (nextIndex < currentPlaylist.size()) {
            YouTubeTrack nextTrack = currentPlaylist.get(nextIndex);
            playTrackFromQueue(nextTrack, nextIndex);
        }
    }

    public void previousTrack() {
        if (currentPlaylist.isEmpty()) return;
        int prevIndex = currentIndex - 1;
        if (prevIndex < 0) {
            prevIndex = currentPlaylist.size() - 1;
        }
        if (prevIndex < currentPlaylist.size()) {
            playTrackFromQueue(currentPlaylist.get(prevIndex), prevIndex);
        }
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

    // =========================================================================
    // Foreground service
    // =========================================================================
    public static class KeepAliveService extends Service implements PlayerListener {

        private MediaSessionCompat mediaSession;
        private PowerManager.WakeLock wakeLock;
        private Handler serviceHandler;

        @Override
        public void onCreate() {
            super.onCreate();
            serviceHandler = new Handler(Looper.getMainLooper());

            mediaSession = new MediaSessionCompat(this, "IntraMusicPlayer");
            mediaSession.setFlags(
                    MediaSessionCompat.FLAG_HANDLES_MEDIA_BUTTONS
                            | MediaSessionCompat.FLAG_HANDLES_TRANSPORT_CONTROLS);
            mediaSession.setCallback(new MediaSessionCompat.Callback() {
                @Override public void onPlay() {
                    IntraMusicPlayer p = IntraMusicPlayer.getInstance();
                    if (!p.isPlaying()) p.togglePlayPause();
                }
                @Override public void onPause() {
                    IntraMusicPlayer p = IntraMusicPlayer.getInstance();
                    if (p.isPlaying()) p.togglePlayPause();
                }
                @Override public void onSkipToNext()     { IntraMusicPlayer.getInstance().nextTrack(); }
                @Override public void onSkipToPrevious() { IntraMusicPlayer.getInstance().previousTrack(); }
                @Override public void onSeekTo(long pos) { IntraMusicPlayer.getInstance().seekTo(pos); }
                @Override public void onStop() {
                    IntraMusicPlayer.getInstance().stopBackgroundKeepAlive();
                    stopSelf();
                }
            });
            mediaSession.setActive(true);

            createNotificationChannel();
            IntraMusicPlayer.getInstance().addListener(this);

            PowerManager pm = (PowerManager) getSystemService(POWER_SERVICE);
            if (pm != null) {
                wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "IntraMusic:KeepAlive");
                wakeLock.setReferenceCounted(false);
                wakeLock.acquire(12 * 60 * 60 * 1000L);
            }

            Notification n = buildNotification(null);
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(KEEP_ALIVE_NOTIFICATION_ID, n,
                        ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK);
            } else {
                startForeground(KEEP_ALIVE_NOTIFICATION_ID, n);
            }
            updateMediaSession();
        }

        private void createNotificationChannel() {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                NotificationChannel ch = new NotificationChannel(
                        KEEP_ALIVE_CHANNEL_ID,
                        "Music Keep-Alive",
                        NotificationManager.IMPORTANCE_LOW);
                ch.setDescription("Keeps music playing in background");
                ch.setShowBadge(false);
                NotificationManager nm = getSystemService(NotificationManager.class);
                if (nm != null) nm.createNotificationChannel(ch);
            }
        }

        private Notification buildNotification(android.graphics.Bitmap largeIcon) {
            IntraMusicPlayer player = IntraMusicPlayer.getInstance();
            YouTubeTrack track = player.getCurrentTrack();
            boolean playing = player.isPlaying();

            PendingIntent togglePi = PendingIntent.getService(this, 1,
                    new Intent(this, KeepAliveService.class).setAction(ACTION_TOGGLE),
                    PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
            PendingIntent nextPi = PendingIntent.getService(this, 2,
                    new Intent(this, KeepAliveService.class).setAction(ACTION_NEXT),
                    PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
            PendingIntent prevPi = PendingIntent.getService(this, 3,
                    new Intent(this, KeepAliveService.class).setAction(ACTION_PREVIOUS),
                    PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

            int icon = playing ? android.R.drawable.ic_media_pause : android.R.drawable.ic_media_play;

            NotificationCompat.Builder builder = new NotificationCompat.Builder(this, KEEP_ALIVE_CHANNEL_ID)
                    .setContentTitle(track != null ? track.getTitle() : "Intra Music")
                    .setContentText(track != null ? track.getArtist() : "Streaming...")
                    .setSmallIcon(android.R.drawable.ic_media_play)
                    .setOngoing(true)
                    .setOnlyAlertOnce(true)
                    .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
                    .setCategory(NotificationCompat.CATEGORY_TRANSPORT)
                    .addAction(android.R.drawable.ic_media_previous, "Previous", prevPi)
                    .addAction(icon, playing ? "Pause" : "Play", togglePi)
                    .addAction(android.R.drawable.ic_media_next, "Next", nextPi)
                    .setStyle(new MediaStyle()
                            .setShowActionsInCompactView(0, 1, 2)
                            .setMediaSession(mediaSession.getSessionToken()));
                            
            if (largeIcon != null) {
                builder.setLargeIcon(largeIcon);
            }
            
            return builder.build();
        }

        private void updateMediaSession() {
            IntraMusicPlayer player = IntraMusicPlayer.getInstance();
            YouTubeTrack track = player.getCurrentTrack();
            long pos = player.getCurrentPositionMs();
            long dur = player.getDurationMs();
            boolean playing = player.isPlaying();

            MediaMetadataCompat.Builder meta = new MediaMetadataCompat.Builder();
            if (track != null) {
                meta.putString(MediaMetadataCompat.METADATA_KEY_TITLE, track.getTitle());
                meta.putString(MediaMetadataCompat.METADATA_KEY_ARTIST, track.getArtist());
            }
            if (dur > 0) meta.putLong(MediaMetadataCompat.METADATA_KEY_DURATION, dur);
            mediaSession.setMetadata(meta.build());

            long actions = PlaybackStateCompat.ACTION_PLAY
                    | PlaybackStateCompat.ACTION_PAUSE
                    | PlaybackStateCompat.ACTION_PLAY_PAUSE
                    | PlaybackStateCompat.ACTION_SKIP_TO_NEXT
                    | PlaybackStateCompat.ACTION_SKIP_TO_PREVIOUS
                    | PlaybackStateCompat.ACTION_SEEK_TO
                    | PlaybackStateCompat.ACTION_STOP;

            mediaSession.setPlaybackState(new PlaybackStateCompat.Builder()
                    .setActions(actions)
                    .setState(playing ? PlaybackStateCompat.STATE_PLAYING
                                    : PlaybackStateCompat.STATE_PAUSED,
                            pos, playing ? 1.0f : 0f)
                    .build());
        }

        @Override
        public int onStartCommand(Intent intent, int flags, int startId) {
            if (intent != null && intent.getAction() != null) {
                switch (intent.getAction()) {
                    case ACTION_TOGGLE:   IntraMusicPlayer.getInstance().togglePlayPause(); break;
                    case ACTION_NEXT:     IntraMusicPlayer.getInstance().nextTrack(); break;
                    case ACTION_PREVIOUS: IntraMusicPlayer.getInstance().previousTrack(); break;
                }
            }
            NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
            if (nm != null) nm.notify(KEEP_ALIVE_NOTIFICATION_ID, buildNotification(null));
            updateMediaSession();
            return START_STICKY;
        }

        @Override public void onSearchResults(String q, List<YouTubeTrack> t) {}
        @Override public void onSearchError(String q, String e) {}
        @Override public void onTrackChanged(YouTubeTrack t) { updateNotificationAndSession(); }
        @Override public void onPlaybackStateChanged(boolean p) { updateNotificationAndSession(); }

        private void updateNotificationAndSession() {
            serviceHandler.post(() -> {
                updateMediaSession();
                NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
                if (nm != null) {
                    Notification baseNotif = buildNotification(null);
                    nm.notify(KEEP_ALIVE_NOTIFICATION_ID, baseNotif);
                    
                    YouTubeTrack track = IntraMusicPlayer.getInstance().getCurrentTrack();
                    if (track != null && track.getThumbnail() != null) {
                        com.bumptech.glide.Glide.with(this).asBitmap().load(track.getThumbnail()).into(new com.bumptech.glide.request.target.CustomTarget<android.graphics.Bitmap>() {
                            @Override
                            public void onResourceReady(@androidx.annotation.NonNull android.graphics.Bitmap resource, @androidx.annotation.Nullable com.bumptech.glide.request.transition.Transition<? super android.graphics.Bitmap> transition) {
                                nm.notify(KEEP_ALIVE_NOTIFICATION_ID, buildNotification(resource));
                            }
                            @Override
                            public void onLoadCleared(@androidx.annotation.Nullable android.graphics.drawable.Drawable placeholder) {}
                        });
                    }
                }
            });
        }

        @Override
        public void onDestroy() {
            IntraMusicPlayer.getInstance().removeListener(this);
            if (mediaSession != null) {
                mediaSession.setActive(false);
                mediaSession.release();
            }
            if (wakeLock != null && wakeLock.isHeld()) wakeLock.release();
            super.onDestroy();
        }

        @Override public IBinder onBind(Intent intent) { return null; }
    }
}
