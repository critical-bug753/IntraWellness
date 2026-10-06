package com.intra.wellness.music;

import android.content.Context;
import android.media.AudioAttributes;
import android.media.MediaPlayer;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

public class IntraAudioPlayer {
    private static final String TAG = "IntraAudioPlayer";
    private static IntraAudioPlayer instance;

    public interface PlaybackListener {
        void onTrackChanged(LofiTrack track);
        void onPlaybackStateChanged(boolean isPlaying);
        void onProgress(int currentPositionMs, int durationMs);
    }

    private MediaPlayer mediaPlayer;
    private LofiTrack currentTrack;
    private List<LofiTrack> playlist = new ArrayList<>();
    private int currentTrackIndex = 0;
    private boolean isPrepared = false;
    private final List<PlaybackListener> listeners = new ArrayList<>();
    private final Handler progressHandler = new Handler(Looper.getMainLooper());
    private final Runnable progressRunnable = new Runnable() {
        @Override
        public void run() {
            if (mediaPlayer != null && isPrepared && mediaPlayer.isPlaying()) {
                int pos = mediaPlayer.getCurrentPosition();
                int dur = mediaPlayer.getDuration();
                notifyProgress(pos, dur);
            }
            progressHandler.postDelayed(this, 500);
        }
    };

    private IntraAudioPlayer() {
        playlist = new ArrayList<>(LofiMusicClient.getAllTracks());
        initMediaPlayer();
    }

    public static synchronized IntraAudioPlayer getInstance() {
        if (instance == null) {
            instance = new IntraAudioPlayer();
        }
        return instance;
    }

    private void initMediaPlayer() {
        if (mediaPlayer != null) {
            mediaPlayer.release();
        }
        mediaPlayer = new MediaPlayer();
        mediaPlayer.setAudioAttributes(
                new AudioAttributes.Builder()
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .build()
        );

        mediaPlayer.setOnPreparedListener(mp -> {
            isPrepared = true;
            mp.start();
            notifyPlaybackState(true);
            progressHandler.post(progressRunnable);
        });

        mediaPlayer.setOnCompletionListener(mp -> {
            notifyPlaybackState(false);
            playNext();
        });

        mediaPlayer.setOnErrorListener((mp, what, extra) -> {
            Log.e(TAG, "MediaPlayer error: what=" + what + ", extra=" + extra);
            isPrepared = false;
            notifyPlaybackState(false);
            return true;
        });
    }

    public void addListener(PlaybackListener listener) {
        if (listener != null && !listeners.contains(listener)) {
            listeners.add(listener);
            if (currentTrack != null) {
                listener.onTrackChanged(currentTrack);
                listener.onPlaybackStateChanged(isPlaying());
            }
        }
    }

    public void removeListener(PlaybackListener listener) {
        listeners.remove(listener);
    }

    public void setPlaylist(List<LofiTrack> newPlaylist) {
        if (newPlaylist != null && !newPlaylist.isEmpty()) {
            this.playlist = new ArrayList<>(newPlaylist);
            this.currentTrackIndex = 0;
        }
    }

    public void playTrack(LofiTrack track) {
        if (track == null) return;
        Log.d(TAG, "Playing track: " + track.getTitle() + " URL: " + track.getStreamUrl());
        this.currentTrack = track;
        for (int i = 0; i < playlist.size(); i++) {
            if (playlist.get(i).getId().equals(track.getId())) {
                currentTrackIndex = i;
                break;
            }
        }

        try {
            isPrepared = false;
            mediaPlayer.reset();
            mediaPlayer.setDataSource(track.getStreamUrl());
            mediaPlayer.prepareAsync();
            notifyTrackChanged(track);
        } catch (IOException e) {
            Log.e(TAG, "Error playing track: " + track.getTitle(), e);
        }
    }

    public void playMood(Mood mood) {
        Log.d(TAG, "Requesting mood playback: " + (mood != null ? mood.name() : "null"));
        List<LofiTrack> tracks = LofiMusicClient.getTracksForMood(mood);
        if (!tracks.isEmpty()) {
            setPlaylist(tracks);
            playTrack(tracks.get(0));
        } else {
            Log.w(TAG, "No tracks found for mood: " + mood);
            // Fallback to random track if mood tracks are empty
            if (!LofiMusicClient.getAllTracks().isEmpty()) {
                playTrack(LofiMusicClient.getAllTracks().get(0));
            }
        }
    }

    public void togglePlayPause() {
        if (mediaPlayer == null) return;
        if (currentTrack == null && !playlist.isEmpty()) {
            playTrack(playlist.get(0));
            return;
        }

        if (mediaPlayer.isPlaying()) {
            mediaPlayer.pause();
            notifyPlaybackState(false);
        } else {
            if (isPrepared) {
                mediaPlayer.start();
                notifyPlaybackState(true);
            } else if (currentTrack != null) {
                playTrack(currentTrack);
            }
        }
    }

    public void playNext() {
        if (playlist.isEmpty()) return;
        currentTrackIndex = (currentTrackIndex + 1) % playlist.size();
        playTrack(playlist.get(currentTrackIndex));
    }

    public void playPrevious() {
        if (playlist.isEmpty()) return;
        currentTrackIndex = (currentTrackIndex - 1 + playlist.size()) % playlist.size();
        playTrack(playlist.get(currentTrackIndex));
    }

    public void seekTo(int positionMs) {
        if (mediaPlayer != null && isPrepared) {
            mediaPlayer.seekTo(positionMs);
        }
    }

    public boolean isPlaying() {
        return mediaPlayer != null && isPrepared && mediaPlayer.isPlaying();
    }

    public LofiTrack getCurrentTrack() {
        return currentTrack != null ? currentTrack : (!playlist.isEmpty() ? playlist.get(0) : null);
    }

    private void notifyTrackChanged(LofiTrack track) {
        for (PlaybackListener listener : listeners) {
            listener.onTrackChanged(track);
        }
    }

    private void notifyPlaybackState(boolean isPlaying) {
        for (PlaybackListener listener : listeners) {
            listener.onPlaybackStateChanged(isPlaying);
        }
    }

    private void notifyProgress(int currentPos, int duration) {
        for (PlaybackListener listener : listeners) {
            listener.onProgress(currentPos, duration);
        }
    }
}
