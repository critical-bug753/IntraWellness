package com.intra.wellness.ui;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.ImageView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.intra.wellness.R;
import com.intra.wellness.utils.HapticHelper;
import com.intra.wellness.utils.NavigationHelper;
import com.intra.wellness.utils.ProfileHelper;

public class PracticeFragment extends CoreTabFragment {
    private ImageView profileAvatar;

    @Override protected int contentLayout() { return R.layout.activity_practices; }

    @Override public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        profileAvatar = view.findViewById(R.id.ivHeaderProfileAvatar);
        ProfileHelper.loadAvatar(requireContext(), profileAvatar);
        if (profileAvatar != null) profileAvatar.setOnClickListener(v -> {
            HapticHelper.performTactileFeedback(v);
            startActivity(new Intent(requireContext(), ProfileDetailsActivity.class));
        });

        bindActivity(view, R.id.cardPracticeVoiceCall, VoiceCallActivity.class);
        bindActivity(view, R.id.cardPracticeAlarm, AlarmActivity.class);
        bindPractice(view, R.id.cardPracticeWalk, SomaticWalkActivity.class, null);
        bindPractice(view, R.id.cardPracticeBreathe, BoxBreathingActivity.class, null);
        bindPractice(view, R.id.cardPracticeFocus, FocusTimerActivity.class, "FOCUS_TIMER");
        View chat = view.findViewById(R.id.cardPracticeChatGuide);
        if (chat != null) chat.setOnClickListener(v -> {
            HapticHelper.performTactileFeedback(v);
            ((MainNavigationActivity) requireActivity()).selectTab(NavigationHelper.TAB_MENTHRA);
        });
    }

    private void bindActivity(View root, int id, Class<?> destination) {
        View card = root.findViewById(id);
        if (card == null) return;
        card.setOnClickListener(v -> {
            HapticHelper.performTactileFeedback(v);
            NavigationHelper.openBottomUp(requireActivity(), new Intent(requireContext(), destination));
        });
    }

    private void bindPractice(View root, int id, Class<?> destination, @Nullable String type) {
        View card = root.findViewById(id);
        if (card == null) return;
        card.setOnClickListener(v -> {
            HapticHelper.performTactileFeedback(v);
            Intent intent = new Intent(requireContext(), destination);
            if (type != null) intent.putExtra("practice_type", type);
            NavigationHelper.openBottomUp(requireActivity(), intent);
        });
    }

    @Override public void onResume() {
        super.onResume();
        if (profileAvatar != null) ProfileHelper.loadAvatar(requireContext(), profileAvatar);
    }
}
