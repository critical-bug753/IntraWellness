package com.intra.wellness.ui;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.LayoutRes;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.constraintlayout.widget.ConstraintLayout;
import androidx.core.widget.NestedScrollView;
import androidx.fragment.app.Fragment;

import com.intra.wellness.R;

/** Inflates an existing tab screen as middle content beneath the activity-owned fixed bars. */
public abstract class CoreTabFragment extends Fragment {
    @LayoutRes protected abstract int contentLayout();

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        View root = inflater.inflate(contentLayout(), container, false);
        root.setFitsSystemWindows(false);
        removeOwnedBars(root);
        return root;
    }

    private void removeOwnedBars(View root) {
        if (!(root instanceof ViewGroup)) return;
        ViewGroup group = (ViewGroup) root;
        View top = root.findViewById(R.id.top_bar);
        View bottom = root.findViewById(R.id.bottom_nav);
        if (top != null && top.getParent() == group) group.removeView(top);
        if (bottom != null && bottom.getParent() == group) group.removeView(bottom);

        View middle = root.findViewById(R.id.chatContentArea);
        if (middle == null) middle = findNestedScroll(root);
        if (middle != null && middle.getLayoutParams() instanceof ConstraintLayout.LayoutParams) {
            ConstraintLayout.LayoutParams params = (ConstraintLayout.LayoutParams) middle.getLayoutParams();
            params.width = ViewGroup.LayoutParams.MATCH_PARENT;
            params.height = ViewGroup.LayoutParams.MATCH_PARENT;
            params.topToTop = ConstraintLayout.LayoutParams.PARENT_ID;
            params.topToBottom = ConstraintLayout.LayoutParams.UNSET;
            params.bottomToBottom = ConstraintLayout.LayoutParams.PARENT_ID;
            params.bottomToTop = ConstraintLayout.LayoutParams.UNSET;
            middle.setLayoutParams(params);
        }
    }

    @Nullable private View findNestedScroll(View root) {
        return root instanceof ViewGroup ? findNestedScroll((ViewGroup) root) : null;
    }

    @Nullable private View findNestedScroll(ViewGroup group) {
        for (int i = 0; i < group.getChildCount(); i++) {
            View child = group.getChildAt(i);
            if (child instanceof NestedScrollView) return child;
            if (child instanceof ViewGroup) {
                View result = findNestedScroll((ViewGroup) child);
                if (result != null) return result;
            }
        }
        return null;
    }
}
