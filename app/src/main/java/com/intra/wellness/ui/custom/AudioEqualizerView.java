package com.intra.wellness.ui.custom;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.os.Build;
import android.provider.Settings;
import android.util.AttributeSet;
import android.view.View;
import android.view.animation.LinearInterpolator;

import androidx.annotation.Nullable;

/** Gentle idle preview that becomes more energetic while actual playback is active. */
public final class AudioEqualizerView extends View {
    private static final float[] BASE = {.26f, .48f, .68f, .38f, .82f, .53f, .32f, .7f, .44f, .62f};
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF bar = new RectF();
    private ValueAnimator animator;
    private float phase;
    private boolean playing;

    public AudioEqualizerView(Context context, @Nullable AttributeSet attrs) { super(context, attrs); }

    public void setPlaying(boolean value) {
        if (playing == value) {
            if (isAttachedToWindow()) startAnimatorIfAllowed();
            return;
        }
        playing = value;
        if (isAttachedToWindow()) startAnimatorIfAllowed();
        invalidate();
    }

    private void startAnimatorIfAllowed() {
        if (!animationsEnabled() || (animator != null && animator.isStarted())) return;
        animator = ValueAnimator.ofFloat(0f, (float) (Math.PI * 2));
        animator.setDuration(playing ? 1500L : 2600L);
        animator.setRepeatCount(ValueAnimator.INFINITE);
        animator.setInterpolator(new LinearInterpolator());
        animator.addUpdateListener(a -> { phase = (float) a.getAnimatedValue(); invalidate(); });
        animator.start();
    }

    private boolean animationsEnabled() {
        if (Build.VERSION.SDK_INT >= 26) return ValueAnimator.areAnimatorsEnabled();
        try { return Settings.Global.getFloat(getContext().getContentResolver(), Settings.Global.ANIMATOR_DURATION_SCALE, 1f) > 0f; }
        catch (Exception ignored) { return true; }
    }

    @Override protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        startAnimatorIfAllowed();
    }

    @Override protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float d = getResources().getDisplayMetrics().density;
        float gap = 5f * d;
        float barWidth = Math.max(2.5f * d, (getWidth() - gap * (BASE.length - 1)) / BASE.length);
        float maxHeight = Math.max(12f * d, getHeight());
        paint.setStyle(Paint.Style.FILL);
        for (int i = 0; i < BASE.length; i++) {
            float oscillation = Math.abs((float) Math.sin(phase * (1.0f + (i % 4) * .17f) + i * .79f));
            float wave = animationsEnabled()
                    ? (playing ? .32f + .68f * oscillation : .38f + .46f * oscillation)
                    : (playing ? .72f : .58f);
            float h = Math.max(3f * d, maxHeight * BASE[i] * wave);
            float left = i * (barWidth + gap);
            bar.set(left, (getHeight() - h) / 2f, left + barWidth, (getHeight() + h) / 2f);
            int color = i % 3 == 0 ? 0xFF32C9CF : i % 3 == 1 ? 0xFF1AA9D5 : 0xFF43D6B9;
            paint.setColor(color);
            paint.setAlpha(playing ? 255 : 190);
            canvas.drawRoundRect(bar, barWidth / 2f, barWidth / 2f, paint);
        }
    }

    @Override protected void onDetachedFromWindow() {
        if (animator != null) { animator.cancel(); animator = null; }
        super.onDetachedFromWindow();
    }
}
