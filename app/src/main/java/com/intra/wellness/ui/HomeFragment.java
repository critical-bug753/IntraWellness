package com.intra.wellness.ui;

import android.content.Intent;
import android.os.Build;
import android.os.Bundle;
import android.view.View;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;

import com.google.android.material.button.MaterialButton;
import com.intra.wellness.R;
import com.intra.wellness.data.CheckinDatabaseHelper;
import com.intra.wellness.models.AiRecommendation;
import com.intra.wellness.music.IntraMusicPlayer;
import com.intra.wellness.music.YouTubeTrack;
import com.intra.wellness.ui.custom.AudioEqualizerView;
import com.intra.wellness.utils.HapticHelper;
import com.intra.wellness.utils.NavigationHelper;
import com.intra.wellness.utils.ProfileHelper;

public class HomeFragment extends CoreTabFragment implements
        HabitEntryModalBottomSheet.OnCheckinCompletedListener, IntraMusicPlayer.PlayerListener {
    private CheckinDatabaseHelper dbHelper;
    private ImageView profileAvatar;
    private View checkinCard;
    private MaterialButton startCheckin;
    private ImageButton tuneInButton;
    private AudioEqualizerView equalizer;
    private IntraMusicPlayer musicPlayer;

    @Override protected int contentLayout() { return R.layout.activity_home; }

    @Nullable @Override public View onCreateView(@NonNull android.view.LayoutInflater inflater,
                                                 @Nullable android.view.ViewGroup container,
                                                 @Nullable Bundle savedInstanceState) {
        return super.onCreateView(inflater, container, savedInstanceState);
    }

    @Override public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        dbHelper = CheckinDatabaseHelper.getInstance(requireContext());
        musicPlayer = IntraMusicPlayer.getInstance();
        profileAvatar = view.findViewById(R.id.ivHeaderProfileAvatar);
        checkinCard = view.findViewById(R.id.cardTriggerCheckin);
        startCheckin = view.findViewById(R.id.btnStartDailyCheckin);
        tuneInButton = view.findViewById(R.id.btnTuneInPlayPause);
        equalizer = view.findViewById(R.id.tuneInEqualizer);

        if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(requireContext(),
                android.Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{android.Manifest.permission.POST_NOTIFICATIONS}, 812);
        }

        View.OnClickListener openCheckin = v -> {
            HapticHelper.performTactileFeedback(v);
            if (dbHelper.isCheckinAvailable()) {
                HabitEntryModalBottomSheet modal = new HabitEntryModalBottomSheet();
                modal.setOnCheckinCompletedListener(this);
                modal.show(getParentFragmentManager(), "HabitEntryModal");
            } else {
                long hours = dbHelper.getHoursUntilNextCheckin();
                Toast.makeText(requireContext(), "Today's check-in is complete! Next check-in in " + hours + " hours.", Toast.LENGTH_LONG).show();
            }
        };
        if (startCheckin != null) startCheckin.setOnClickListener(openCheckin);
        if (checkinCard != null) checkinCard.setOnClickListener(openCheckin);

        View.OnClickListener openMusic = v -> {
            HapticHelper.performTactileFeedback(v);
            NavigationHelper.openBottomUp(requireActivity(), new Intent(requireContext(), MusicPlayerActivity.class));
        };
        View tuneInCard = view.findViewById(R.id.cardTuneInAudio);
        if (tuneInCard != null) tuneInCard.setOnClickListener(openMusic);
        if (tuneInButton != null) tuneInButton.setOnClickListener(openMusic);
        if (profileAvatar != null) profileAvatar.setOnClickListener(v -> {
            HapticHelper.performTactileFeedback(v);
            startActivity(new Intent(requireContext(), ProfileDetailsActivity.class));
        });
        if (equalizer != null) equalizer.setPlaying(musicPlayer.isPlaying());
        musicPlayer.addListener(this);
        updateCheckinButtonState();
    }

    private void updateCheckinButtonState() {
        if (!isAdded() || getView() == null) return;
        if (startCheckin != null) {
            if (dbHelper.isCheckinAvailable()) {
                startCheckin.setText("Start Daily Check-in →");
                startCheckin.setAlpha(1f);
            } else {
                startCheckin.setText("Check-in Done (" + dbHelper.getHoursUntilNextCheckin() + "h left) ✓");
                startCheckin.setAlpha(.85f);
            }
        }
        ProfileHelper.loadAvatar(requireContext(), profileAvatar);
    }

    @Override public void onRecommendationReceived(AiRecommendation recommendation) {
        updateCheckinButtonState();
        if (recommendation != null && recommendation.treatmentTitle != null && isAdded()) {
            Toast.makeText(requireContext(), "AI Soundscape Harmonized: " + recommendation.treatmentTitle, Toast.LENGTH_LONG).show();
        }
    }

    @Override public void onSearchResults(String query, java.util.List<YouTubeTrack> tracks) { }
    @Override public void onSearchError(String query, String error) { }
    @Override public void onTrackChanged(YouTubeTrack track) { }
    @Override public void onPlaybackStateChanged(boolean isPlaying) {
        if (!isAdded()) return;
        requireActivity().runOnUiThread(() -> {
            if (equalizer != null && getView() != null) equalizer.setPlaying(isPlaying);
        });
    }

    @Override public void onResume() { super.onResume(); updateCheckinButtonState(); }
    @Override public void onDestroyView() {
        if (musicPlayer != null) musicPlayer.removeListener(this);
        profileAvatar = null;
        startCheckin = null;
        tuneInButton = null;
        equalizer = null;
        super.onDestroyView();
    }
}
