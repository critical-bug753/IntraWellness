package com.intra.wellness.ui;

import android.Manifest;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.ServiceConnection;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.bumptech.glide.Glide;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.slider.Slider;
import com.google.android.material.textfield.TextInputEditText;
import com.intra.wellness.R;
import com.intra.wellness.music.LocalAudioCatalog;
import com.intra.wellness.music.LocalAudioTrack;
import com.intra.wellness.music.LocalPlaybackService;
import com.intra.wellness.music.JamendoMusicRepository;
import com.intra.wellness.utils.HapticHelper;
import com.intra.wellness.utils.NavigationHelper;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class SpotifyHubActivity extends AppCompatActivity {
    private static final int REQUEST_AUDIO_PERMISSION = 41;
    private static final Pattern LRC_LINE = Pattern.compile("\\[(\\d{1,2}):(\\d{2})(?:\\.(\\d{1,3}))?\\](.*)");
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final ExecutorService io = Executors.newSingleThreadExecutor();
    private final List<LocalAudioTrack> library = new ArrayList<>();
    private final Map<Long, List<LrcLine>> lyricCache = new TreeMap<>();
    private final Runnable progressUpdater = new Runnable() {
        @Override public void run() { updatePlaybackUi(); handler.postDelayed(this, 400); }
    };
    private TextInputEditText etSearch;
    private ProgressBar pbLoading;
    private TextView tvStatus, tvEmpty, tvTitle, tvArtist, tvLyrics;
    private TextView tvJamendoStatus;
    private ImageView ivThumb;
    private ImageButton btnPlayPause, btnNext, btnPrevious;
    private Slider seekBar;
    private View nowPlaying;
    private RecyclerView rvResults, rvSimilar, rvJamendo, rvOnlineSimilar;
    private TrackAdapter resultAdapter, similarAdapter, jamendoAdapter, onlineSimilarAdapter;
    private LocalPlaybackService service;
    private boolean bound;
    private LocalAudioTrack selected;
    private List<LocalAudioTrack> visibleTracks = new ArrayList<>();
    private List<LocalAudioTrack> pendingQueue;
    private int pendingPosition;
    private List<LrcLine> currentLyrics = Collections.emptyList();
    private boolean staticLyrics;
    private long loadedLyricsTrack = Long.MIN_VALUE;
    private final ServiceConnection connection = new ServiceConnection() {
        @Override public void onServiceConnected(ComponentName name, IBinder binder) {
            service = ((LocalPlaybackService.LocalBinder) binder).getService(); bound = true;
            if (pendingQueue != null) { service.playQueue(pendingQueue, pendingPosition); pendingQueue = null; }
            updatePlaybackUi();
        }
        @Override public void onServiceDisconnected(ComponentName name) { bound = false; service = null; }
    };
    private final ActivityResultLauncher<String[]> lyricPicker = registerForActivityResult(
            new ActivityResultContracts.OpenDocument(), this::onLyricsSelected);

    @Override protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_spotify_hub);
        etSearch = findViewById(R.id.etSearch); pbLoading = findViewById(R.id.pbLoading);
        tvStatus = findViewById(R.id.tvLibraryStatus); tvEmpty = findViewById(R.id.tvEmptyLibrary);
        rvResults = findViewById(R.id.rvSearchResults); rvSimilar = findViewById(R.id.rvPlaylists);
        rvJamendo = findViewById(R.id.rvJamendoResults); rvOnlineSimilar = findViewById(R.id.rvOnlineSimilar);
        tvJamendoStatus = findViewById(R.id.tvJamendoStatus);
        // Jamendo is temporarily disabled; keep its existing repository and UI code for easy re-enable.
        findViewById(R.id.tvSectionJamendo).setVisibility(View.GONE);
        tvJamendoStatus.setVisibility(View.GONE);
        findViewById(R.id.tvOnlineSimilar).setVisibility(View.GONE);
        rvOnlineSimilar.setVisibility(View.GONE);
        rvJamendo.setVisibility(View.GONE);
        findViewById(R.id.tvSectionPlaylists).setVisibility(View.GONE);
        rvResults.setLayoutManager(new LinearLayoutManager(this));
        rvSimilar.setLayoutManager(new LinearLayoutManager(this, LinearLayoutManager.HORIZONTAL, false));
        rvJamendo.setLayoutManager(new LinearLayoutManager(this));
        rvOnlineSimilar.setLayoutManager(new LinearLayoutManager(this, LinearLayoutManager.HORIZONTAL, false));
        resultAdapter = new TrackAdapter(false); similarAdapter = new TrackAdapter(true);
        jamendoAdapter = new TrackAdapter(false); onlineSimilarAdapter = new TrackAdapter(true);
        rvResults.setAdapter(resultAdapter); rvSimilar.setAdapter(similarAdapter);
        rvJamendo.setAdapter(jamendoAdapter); rvOnlineSimilar.setAdapter(onlineSimilarAdapter);
        nowPlaying = findViewById(R.id.cardNowPlayingBar);
        ivThumb = findViewById(R.id.ivNowPlayingThumb); tvTitle = findViewById(R.id.tvNowPlayingTitle);
        tvArtist = findViewById(R.id.tvNowPlayingArtist); btnPlayPause = findViewById(R.id.btnNowPlayingPlayPause);
        btnNext = findViewById(R.id.btnNowPlayingNext); tvLyrics = findViewById(R.id.tvLyrics);
        seekBar = findViewById(R.id.musicSeekBar);
        nowPlaying.setOnClickListener(v -> {
            if (service == null || service.getCurrent() == null) {
                Toast.makeText(this, "Choose a song to open the player", Toast.LENGTH_SHORT).show();
                return;
            }
            startActivity(new Intent(this, NowPlayingActivity.class));
        });
        findViewById(R.id.btnBackSpotify).setOnClickListener(v -> { HapticHelper.performTactileFeedback(v); NavigationHelper.finishBottomUp(this); });
        findViewById(R.id.btnLoadLyrics).setOnClickListener(v -> {
            if (selected == null) { Toast.makeText(this, "Choose a song first", Toast.LENGTH_SHORT).show(); return; }
            lyricPicker.launch(new String[]{"text/*", "application/octet-stream"});
        });
        btnPlayPause.setOnClickListener(v -> { HapticHelper.performTactileFeedback(v); if (service != null) service.toggle(); updatePlaybackUi(); });
        btnNext.setOnClickListener(v -> { HapticHelper.performTactileFeedback(v); if (service != null) service.next(); });
        ImageButton previous = findViewById(R.id.btnNowPlayingPrevious);
        previous.setOnClickListener(v -> { HapticHelper.performTactileFeedback(v); if (service != null) service.previous(); });
        seekBar.addOnChangeListener((slider, value, fromUser) -> {
            if (fromUser && service != null && service.getDuration() > 0) service.seekTo((int) (value / 1000f * service.getDuration()));
        });
        String initialQuery = getIntent().getStringExtra(MusicPlayerActivity.EXTRA_INITIAL_SEARCH_QUERY);
        if (initialQuery != null && !initialQuery.trim().isEmpty()) etSearch.setText(initialQuery.trim());
        setupSearch();
        if (initialQuery != null && !initialQuery.trim().isEmpty()) {
            filter(initialQuery.trim());
        } else {
            // Jamendo startup search temporarily disabled; music searches route to YouTube below.
        }
        requestLibraryPermission();
    }

    @Override protected void onStart() {
        super.onStart();
        bindService(new Intent(this, LocalPlaybackService.class), connection, Context.BIND_AUTO_CREATE);
        handler.post(progressUpdater);
    }
    @Override protected void onStop() { handler.removeCallbacks(progressUpdater); if (bound) { unbindService(connection); bound = false; } super.onStop(); }

    private void requestLibraryPermission() {
        String permission = Build.VERSION.SDK_INT >= 33 ? "android.permission.READ_MEDIA_AUDIO" : Manifest.permission.READ_EXTERNAL_STORAGE;
        if (ContextCompat.checkSelfPermission(this, permission) == PackageManager.PERMISSION_GRANTED) loadLibrary();
        else requestPermissions(new String[]{permission}, REQUEST_AUDIO_PERMISSION);
    }
    @Override public void onRequestPermissionsResult(int requestCode, @NonNull String[] permissions, @NonNull int[] results) {
        super.onRequestPermissionsResult(requestCode, permissions, results);
        if (requestCode == REQUEST_AUDIO_PERMISSION) {
            if (results.length > 0 && results[0] == PackageManager.PERMISSION_GRANTED) loadLibrary();
            else { tvStatus.setText("Allow audio access to browse music stored on this device."); tvEmpty.setVisibility(View.VISIBLE); }
        }
    }
    private void loadLibrary() {
        pbLoading.setVisibility(View.VISIBLE);
        io.execute(() -> {
            List<LocalAudioTrack> loaded = LocalAudioCatalog.load(getApplicationContext());
            runOnUiThread(() -> {
                library.clear(); library.addAll(loaded); visibleTracks = new ArrayList<>(loaded);
                resultAdapter.update(visibleTracks); similarAdapter.update(Collections.emptyList());
                pbLoading.setVisibility(View.GONE); tvEmpty.setVisibility(loaded.isEmpty() ? View.VISIBLE : View.GONE);
                tvStatus.setText(loaded.size() + " songs available offline from your device");
            });
        });
    }
    private void setupSearch() {
        MaterialButton search = findViewById(R.id.btnTriggerSearch);
        search.setOnClickListener(v -> {
            searchNow();
            openYouTubeSearch(etSearch.getText() == null ? "" : etSearch.getText().toString());
        });
        etSearch.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_SEARCH || actionId == EditorInfo.IME_ACTION_DONE) {
                searchNow();
                openYouTubeSearch(etSearch.getText() == null ? "" : etSearch.getText().toString());
                return true;
            }
            return false;
        });
        etSearch.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) { }
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                filter(s.toString());
                // Jamendo live search temporarily disabled; keep local library filtering responsive.
            }
            @Override public void afterTextChanged(Editable s) { }
        });
    }
    private void openYouTubeSearch(String query) {
        if (query == null || query.trim().isEmpty()) return;
        Intent intent = new Intent(this, MusicPlayerActivity.class);
        intent.putExtra(MusicPlayerActivity.EXTRA_INITIAL_SEARCH_QUERY, query.trim());
        startActivity(intent);
    }

    // Jamendo request methods are retained but intentionally have no active callers while YouTube is prioritized.
    private int jamendoRequestId;
    private void searchJamendo(String query) {
        searchJamendo(query, false);
    }
    private void searchJamendo(String query, boolean youtubeFallback) {
        if (query == null) query = "";
        final String requestedQuery = query.trim();
        final int requestId = ++jamendoRequestId;
        tvJamendoStatus.setText(youtubeFallback ? "No YouTube matches. Searching Jamendo…"
                : requestedQuery.isEmpty() ? "Loading Jamendo discoveries…" : "Searching Jamendo…");
        JamendoMusicRepository.search(requestedQuery, new JamendoMusicRepository.CallbackResult() {
            @Override public void onSuccess(List<LocalAudioTrack> tracks) {
                if (requestId != jamendoRequestId) return;
                jamendoAdapter.update(tracks);
                tvJamendoStatus.setText(tracks.isEmpty() ? "No Jamendo tracks found for this search."
                        : tracks.size() + " Jamendo tracks • streaming online");
            }
            @Override public void onError(String message) {
                if (requestId != jamendoRequestId) return;
                jamendoAdapter.update(Collections.emptyList());
                tvJamendoStatus.setText(message);
            }
        });
    }
    private void searchNow() {
        View focus = getCurrentFocus();
        if (focus != null) ((InputMethodManager) getSystemService(INPUT_METHOD_SERVICE)).hideSoftInputFromWindow(focus.getWindowToken(), 0);
        filter(etSearch.getText() == null ? "" : etSearch.getText().toString());
    }
    private void filter(String query) {
        visibleTracks = LocalAudioCatalog.search(library, query);
        resultAdapter.update(visibleTracks);
        tvEmpty.setVisibility(visibleTracks.isEmpty() ? View.VISIBLE : View.GONE);
        if (!library.isEmpty()) tvEmpty.setText(visibleTracks.isEmpty() ? "No songs match that search." : "");
        tvStatus.setText(visibleTracks.size() + " matching songs on this device");
    }
    private void playTrack(List<LocalAudioTrack> list, int position) {
        if (list == null || list.isEmpty()) return;
        selected = list.get(position);
        Intent start = new Intent(this, LocalPlaybackService.class);
        try {
            if (Build.VERSION.SDK_INT >= 26) ContextCompat.startForegroundService(this, start); else startService(start);
        } catch (Exception e) { Toast.makeText(this, "Could not start music playback", Toast.LENGTH_SHORT).show(); return; }
        pendingQueue = new ArrayList<>(list); pendingPosition = position;
        if (service != null) { service.playQueue(pendingQueue, pendingPosition); pendingQueue = null; }
        updateSelectedUi();
    }
    private void updateSelectedUi() {
        if (selected == null) return;
        nowPlaying.setVisibility(View.VISIBLE); tvTitle.setText(selected.title); tvArtist.setText(selected.artist);
        Glide.with(this).load(selected.artworkUri).placeholder(R.drawable.ic_nav_sanctuary).into(ivThumb);
        similarAdapter.update(LocalAudioCatalog.similar(library, selected));
        if (selected.remote) {
            findViewById(R.id.tvSectionPlaylists).setVisibility(View.GONE);
            rvSimilar.setVisibility(View.GONE);
            findViewById(R.id.tvOnlineSimilar).setVisibility(View.GONE);
            rvOnlineSimilar.setVisibility(View.GONE);
            onlineSimilarAdapter.update(Collections.emptyList());
            // Jamendo similar-track lookup temporarily disabled with Jamendo playback/search.
        } else {
            findViewById(R.id.tvSectionPlaylists).setVisibility(View.VISIBLE);
            rvSimilar.setVisibility(View.VISIBLE);
            findViewById(R.id.tvOnlineSimilar).setVisibility(View.GONE);
            rvOnlineSimilar.setVisibility(View.GONE);
            onlineSimilarAdapter.update(Collections.emptyList());
        }
        loadLyricsForSelected();
    }
    private void updatePlaybackUi() {
        if (!bound || service == null) return;
        LocalAudioTrack current = service.getCurrent();
        if (current != null && (selected == null || current.id != selected.id || current.remote != selected.remote)) { selected = current; updateSelectedUi(); }
        btnPlayPause.setImageResource(service.isPlaying() ? R.drawable.ic_pause : R.drawable.ic_play);
        int duration = service.getDuration(), position = service.getPosition();
        if (duration > 0) {
            seekBar.setEnabled(true);
            if (Math.abs(seekBar.getValueTo() - duration) > 1f) {
                seekBar.setValue(0);
                seekBar.setValueTo(duration);
            }
            if (!seekBar.isPressed()) seekBar.setValue(Math.min(position, duration));
            tvArtist.setText(selected == null ? "On this device" : selected.artist + "  •  " + time(position) + " / " + time(duration));
        }
        updateLiveLyrics(position);
    }
    private String time(int ms) { return String.format(Locale.getDefault(), "%d:%02d", ms / 60000, (ms / 1000) % 60); }
    private void onLyricsSelected(Uri uri) {
        if (uri == null || selected == null) return;
        try {
            getContentResolver().takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION);
            getSharedPreferences("local_lyrics", MODE_PRIVATE).edit().putString(lyricsKey(selected), uri.toString()).apply();
            lyricCache.remove(selected.id); loadedLyricsTrack = Long.MIN_VALUE; loadLyricsForSelected();
        } catch (Exception e) { Toast.makeText(this, "Could not open that lyrics file", Toast.LENGTH_SHORT).show(); }
    }
    private void loadLyricsForSelected() {
        if (selected == null || loadedLyricsTrack == selected.id) return;
        loadedLyricsTrack = selected.id; currentLyrics = Collections.emptyList();
        tvLyrics.setText("No lyrics found");
        staticLyrics = false;
        if (selected.remote && selected.lyrics != null && !selected.lyrics.trim().isEmpty()) {
            currentLyrics = parseLyricsText(selected.lyrics);
            if (currentLyrics.isEmpty()) { staticLyrics = true; tvLyrics.setText(selected.lyrics.trim()); }
            return;
        }
        String value = getSharedPreferences("local_lyrics", MODE_PRIVATE).getString(lyricsKey(selected), null);
        if (value == null) return;
        Uri uri = Uri.parse(value); long trackId = selected.id;
        io.execute(() -> {
            List<LrcLine> parsed = parseLyrics(uri);
            runOnUiThread(() -> {
                if (selected == null || selected.id != trackId) return;
                currentLyrics = parsed;
                lyricCache.put(trackId, parsed);
                if (!parsed.isEmpty()) updateLiveLyrics(service == null ? 0 : service.getPosition());
                else tvLyrics.setText("No lyrics found");
            });
        });
    }
    private List<LrcLine> parseLyrics(Uri uri) {
        List<LrcLine> lines = new ArrayList<>();
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(getContentResolver().openInputStream(uri), StandardCharsets.UTF_8))) {
            String row;
            StringBuilder text = new StringBuilder();
            while ((row = reader.readLine()) != null) { if (text.length() > 0) text.append('\n'); text.append(row); }
            lines.addAll(parseLyricsText(text.toString()));
        } catch (Exception ignored) { }
        return lines;
    }
    private List<LrcLine> parseLyricsText(String text) {
        List<LrcLine> lines = new ArrayList<>();
        for (String row : text.split("\\R")) {
            Matcher m = LRC_LINE.matcher(row);
            if (!m.matches()) continue;
            int min = Integer.parseInt(m.group(1)), sec = Integer.parseInt(m.group(2));
            String fraction = m.group(3) == null ? "0" : m.group(3);
            int millis = fraction.length() == 1 ? Integer.parseInt(fraction) * 100 : fraction.length() == 2 ? Integer.parseInt(fraction) * 10 : Integer.parseInt(fraction);
            lines.add(new LrcLine((min * 60 + sec) * 1000 + millis, m.group(4).trim()));
        }
        lines.sort(Comparator.comparingInt(line -> line.atMs));
        return lines;
    }
    private String lyricsKey(LocalAudioTrack track) { return (track.remote ? "jamendo_track_" : "local_track_") + track.id; }
    private void updateLiveLyrics(int positionMs) {
        if (currentLyrics.isEmpty() || staticLyrics) return;
        int active = -1;
        for (int i = 0; i < currentLyrics.size(); i++) { if (currentLyrics.get(i).atMs <= positionMs) active = i; else break; }
        if (active >= 0) {
            StringBuilder display = new StringBuilder();
            for (int i = Math.max(0, active - 1); i < Math.min(currentLyrics.size(), active + 3); i++) {
                if (display.length() > 0) display.append('\n');
                display.append(i == active ? "♪ " : "  ").append(currentLyrics.get(i).text);
            }
            tvLyrics.setText(display.toString());
        }
    }
    @Override public void onBackPressed() { NavigationHelper.finishBottomUp(this); }
    @Override protected void onDestroy() { io.shutdownNow(); super.onDestroy(); }

    private static class LrcLine { final int atMs; final String text; LrcLine(int atMs, String text) { this.atMs = atMs; this.text = text; } }
    private class TrackAdapter extends RecyclerView.Adapter<TrackAdapter.Holder> {
        private final boolean horizontal;
        private List<LocalAudioTrack> tracks = new ArrayList<>();
        TrackAdapter(boolean horizontal) { this.horizontal = horizontal; }
        void update(List<LocalAudioTrack> data) { tracks = new ArrayList<>(data); notifyDataSetChanged(); }
        @NonNull @Override public Holder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            return new Holder(LayoutInflater.from(parent.getContext()).inflate(horizontal ? R.layout.item_local_similar : R.layout.item_song_result, parent, false));
        }
        @Override public void onBindViewHolder(@NonNull Holder holder, int position) {
            LocalAudioTrack track = tracks.get(position); holder.title.setText(track.title);
            holder.artist.setText(track.artist + (track.album.isEmpty() ? "" : " • " + track.album));
            Glide.with(holder.itemView.getContext()).load(track.artworkUri).placeholder(R.drawable.ic_nav_sanctuary).into(holder.image);
            holder.itemView.setOnClickListener(v -> { HapticHelper.performTactileFeedback(v); playTrack(tracks, holder.getBindingAdapterPosition()); });
        }
        @Override public int getItemCount() { return tracks.size(); }
        class Holder extends RecyclerView.ViewHolder {
            final ImageView image; final TextView title, artist;
            Holder(View item) { super(item); image = item.findViewById(horizontal ? R.id.ivLocalSimilar : R.id.ivThumbnail);
                title = item.findViewById(horizontal ? R.id.tvLocalSimilarTitle : R.id.tvTitle);
                artist = item.findViewById(horizontal ? R.id.tvLocalSimilarArtist : R.id.tvArtist); }
        }
    }
}
