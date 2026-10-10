package com.intra.wellness.ui;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.bumptech.glide.Glide;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;
import com.intra.wellness.R;
import com.intra.wellness.music.IntraMusicPlayer;
import com.intra.wellness.music.YouTubeTrack;
import com.intra.wellness.utils.HapticHelper;
import com.intra.wellness.utils.NavigationHelper;

import java.util.ArrayList;
import java.util.List;

public class MusicPlayerActivity extends AppCompatActivity implements IntraMusicPlayer.PlayerListener {
    public static final String EXTRA_INITIAL_SEARCH_QUERY = "initial_youtube_search_query";
    public static final String EXTRA_INITIAL_VIDEO_ID = "initial_youtube_video_id";

    private IntraMusicPlayer musicPlayer;
    private RecyclerView rvSearchResults;
    private SearchResultAdapter adapter;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_music_player);

        musicPlayer = IntraMusicPlayer.getInstance();
        musicPlayer.initPlayer(this);
        musicPlayer.addListener(this);

        attachPlayerView();

        rvSearchResults = findViewById(R.id.rvSearchResults);
        rvSearchResults.setLayoutManager(new LinearLayoutManager(this));
        adapter = new SearchResultAdapter(new ArrayList<>());
        rvSearchResults.setAdapter(adapter);

        findViewById(R.id.btnCloseMusicPlayer).setOnClickListener(v -> {
            HapticHelper.performTactileFeedback(v);
            NavigationHelper.finishBottomUp(this);
        });

        TextInputLayout tilSearch = findViewById(R.id.tilSearchMusic);
        TextInputEditText etSearch = findViewById(R.id.etSearchMusic);
        View btnSearch = findViewById(R.id.btnTriggerSearchMusic);

        if (btnSearch != null) {
            btnSearch.setOnClickListener(v -> {
                HapticHelper.performTactileFeedback(v);
                String query = etSearch.getText() != null ? etSearch.getText().toString().trim() : "";
                if (!query.isEmpty()) {
                    searchYouTubeFirst(query);
                }
            });
        }

        etSearch.setOnEditorActionListener((v, actionId, event) -> {
            String query = v.getText() == null ? "" : v.getText().toString().trim();
            if (!query.isEmpty()) searchYouTubeFirst(query);
            return true;
        });

        setupMoodChips();

        findViewById(R.id.btnYouTubePlayPause).setOnClickListener(v -> {
            HapticHelper.performTactileFeedback(v);
            musicPlayer.togglePlayPause();
        });
        findViewById(R.id.btnYouTubePrevious).setOnClickListener(v -> {
            HapticHelper.performTactileFeedback(v);
            musicPlayer.previousTrack();
        });
        findViewById(R.id.btnYouTubeNext).setOnClickListener(v -> {
            HapticHelper.performTactileFeedback(v);
            musicPlayer.nextTrack();
        });

        String initialVideoId = getIntent().getStringExtra(EXTRA_INITIAL_VIDEO_ID);
        if (initialVideoId != null && initialVideoId.matches("[A-Za-z0-9_-]{11}")) {
            musicPlayer.playTrack(new YouTubeTrack(initialVideoId, "Healing music", "YouTube", "",
                    "https://img.youtube.com/vi/" + initialVideoId + "/hqdefault.jpg"));
        } else {
            String initialQuery = getIntent().getStringExtra(EXTRA_INITIAL_SEARCH_QUERY);
            if (initialQuery != null && !initialQuery.trim().isEmpty()) {
            etSearch.setText(initialQuery.trim());
            searchYouTubeFirst(initialQuery.trim());
            }
        }

        YouTubeTrack current = musicPlayer.getCurrentTrack();
        if (current != null) {
            onTrackChanged(current);
        }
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
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
            }
        }
    }

    private String activeSearchQuery = "";

    private void searchYouTubeFirst(String query) {
        activeSearchQuery = query == null ? "" : query.trim();
        if (activeSearchQuery.isEmpty()) return;
        ((TextView) findViewById(R.id.tvResultsHeader)).setText("Searching YouTube first…");
        adapter.updateData(new ArrayList<>());
        musicPlayer.search(activeSearchQuery);
    }

    private void setupMoodChips() {
        View.OnClickListener chipListener = v -> {
            HapticHelper.performTactileFeedback(v);
            String query = "";
            int id = v.getId();
            if (id == R.id.chipAll) query = "lofi hip hop";
            else if (id == R.id.chipCalm) query = "ocean waves ambient";
            else if (id == R.id.chipRain) query = "gentle rain forest";
            else if (id == R.id.chipFocus) query = "deep focus lofi study";
            else if (id == R.id.chipSleep) query = "sleep sanctuary delta waves";

            if (!query.isEmpty()) {
                searchYouTubeFirst(query);
                ((TextInputEditText)findViewById(R.id.etSearchMusic)).setText("");
            }
        };

        findViewById(R.id.chipAll).setOnClickListener(chipListener);
        findViewById(R.id.chipCalm).setOnClickListener(chipListener);
        findViewById(R.id.chipRain).setOnClickListener(chipListener);
        findViewById(R.id.chipFocus).setOnClickListener(chipListener);
        findViewById(R.id.chipSleep).setOnClickListener(chipListener);
    }

    @Override
    public void onSearchResults(String query, List<YouTubeTrack> tracks) {
        runOnUiThread(() -> {
            if (!query.equalsIgnoreCase(activeSearchQuery)) return;
            if (tracks.isEmpty()) {
                adapter.updateData(new ArrayList<>());
                ((TextView) findViewById(R.id.tvResultsHeader)).setText("No YouTube results found.");
                return;
            }
            adapter.updateData(tracks);
            ((TextView) findViewById(R.id.tvResultsHeader)).setText("YouTube results");
        });
    }

    @Override
    public void onSearchError(String query, String error) {
        runOnUiThread(() -> {
            if (!query.equalsIgnoreCase(activeSearchQuery)) return;
            ((TextView) findViewById(R.id.tvResultsHeader)).setText("YouTube search failed: " + error);
        });
    }

    @Override
    public void onTrackChanged(YouTubeTrack track) {
        runOnUiThread(() -> {
            View playerCard = findViewById(R.id.cardActivePlayer);
            if (playerCard != null) {
                playerCard.setVisibility(View.VISIBLE);
                ((TextView) findViewById(R.id.tvCurrentTitle)).setText(track.getTitle());
                ((TextView) findViewById(R.id.tvCurrentArtist)).setText(track.getArtist());
                Glide.with(this).load(track.getThumbnail()).into((ImageView) findViewById(R.id.ivCurrentThumbnail));
                onPlaybackStateChanged(musicPlayer.isPlaying());
            }
        });
    }

    @Override
    public void onPlaybackStateChanged(boolean isPlaying) {
        runOnUiThread(() -> {
            ImageButton playPause = findViewById(R.id.btnYouTubePlayPause);
            if (playPause == null) return;
            playPause.setImageResource(isPlaying ? R.drawable.ic_pause : R.drawable.ic_play);
            playPause.setContentDescription(isPlaying ? "Pause YouTube track" : "Play YouTube track");
        });
    }

    @Override
    protected void onResume() {
        super.onResume();
        attachPlayerView();
        musicPlayer.onResume();
    }

    @Override
    protected void onPause() {
        super.onPause();
        musicPlayer.onPause();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        musicPlayer.removeListener(this);
    }

    private class SearchResultAdapter extends RecyclerView.Adapter<SearchResultAdapter.ViewHolder> {
        private List<YouTubeTrack> tracks;
        public SearchResultAdapter(List<YouTubeTrack> tracks) { this.tracks = tracks; }
        public void updateData(List<YouTubeTrack> newTracks) { this.tracks = newTracks; notifyDataSetChanged(); }

        @NonNull
        @Override
        public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            return new ViewHolder(LayoutInflater.from(parent.getContext()).inflate(R.layout.item_song_result, parent, false));
        }

        @Override
        public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
            YouTubeTrack track = tracks.get(position);
            holder.tvTitle.setText(track.getTitle());
            holder.tvArtist.setText(track.getArtist());
            Glide.with(holder.itemView).load(track.getThumbnail()).into(holder.ivThumbnail);
            holder.itemView.setOnClickListener(v -> {
                HapticHelper.performTactileFeedback(v);
                musicPlayer.playTrack(track);
            });
        }

        @Override
        public int getItemCount() { return tracks.size(); }

        class ViewHolder extends RecyclerView.ViewHolder {
            ImageView ivThumbnail;
            TextView tvTitle, tvArtist;
            ViewHolder(View v) {
                super(v);
                ivThumbnail = v.findViewById(R.id.ivThumbnail);
                tvTitle = v.findViewById(R.id.tvTitle);
                tvArtist = v.findViewById(R.id.tvArtist);
            }
        }
    }
}
