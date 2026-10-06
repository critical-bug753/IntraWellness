package com.intra.wellness.ui;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.view.View;
import android.view.animation.DecelerateInterpolator;

import androidx.annotation.Nullable;

public class WaterGlassView extends View {
    private final Paint waterPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint glassPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path waterPath = new Path();
    private float fillFraction;
    private float waveOffset;

    public WaterGlassView(Context context) { super(context); init(); }
    public WaterGlassView(Context context, @Nullable AttributeSet attrs) { super(context, attrs); init(); }
    public WaterGlassView(Context context, @Nullable AttributeSet attrs, int defStyleAttr) { super(context, attrs, defStyleAttr); init(); }

    private void init() {
        waterPaint.setColor(0x9900B4D8);
        waterPaint.setStyle(Paint.Style.FILL);
        glassPaint.setColor(0xCCFFFFFF);
        glassPaint.setStyle(Paint.Style.STROKE);
        glassPaint.setStrokeWidth(dp(4));
    }

    public void animateFillTo(float targetFraction) {
        ValueAnimator animator = ValueAnimator.ofFloat(fillFraction, Math.max(0f, Math.min(1f, targetFraction)));
        animator.setDuration(650L);
        animator.setInterpolator(new DecelerateInterpolator());
        animator.addUpdateListener(valueAnimator -> {
            fillFraction = (float) valueAnimator.getAnimatedValue();
            waveOffset += 0.12f;
            invalidate();
        });
        animator.start();
    }

    @Override protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float inset = dp(12);
        RectF glass = new RectF(inset, inset, getWidth() - inset, getHeight() - inset);
        float bottom = glass.bottom - dp(4);
        float waterTop = bottom - (glass.height() - dp(12)) * fillFraction;
        canvas.save();
        Path clip = new Path();
        clip.addRoundRect(glass, dp(24), dp(24), Path.Direction.CW);
        canvas.clipPath(clip);
        if (fillFraction > 0f) {
            waterPath.reset();
            waterPath.moveTo(glass.left, waterTop);
            for (int x = 0; x <= (int) glass.width(); x += dp(4)) {
                float y = waterTop + (float) Math.sin((x * 0.045f) + waveOffset) * dp(4);
                waterPath.lineTo(glass.left + x, y);
            }
            waterPath.lineTo(glass.right, bottom);
            waterPath.lineTo(glass.left, bottom);
            waterPath.close();
            canvas.drawPath(waterPath, waterPaint);
        }
        canvas.restore();
        canvas.drawRoundRect(glass, dp(24), dp(24), glassPaint);
        canvas.drawLine(glass.left + dp(10), glass.top + dp(10), glass.right - dp(10), glass.top + dp(10), glassPaint);
    }

    private float dp(float value) { return value * getResources().getDisplayMetrics().density; }
}
