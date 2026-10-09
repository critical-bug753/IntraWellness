package com.intra.wellness.ui.custom;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.SweepGradient;
import android.util.AttributeSet;
import android.view.View;
import android.view.animation.LinearInterpolator;

import androidx.annotation.Nullable;

import java.util.Locale;

/** Self-contained animated step ring and runner; no external animation assets are required. */
public final class ConcentricWalkingView extends View {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF arcBounds = new RectF();
    private int steps;
    private int goal = 1000;
    private float displayedProgress;
    /** Gait angle in radians; one 0..2π trip is a complete walk cycle. */
    private float phase;
    private boolean animating = true;
    private ValueAnimator gaitAnimator;
    private ValueAnimator progressAnimator;

    public ConcentricWalkingView(Context context, @Nullable AttributeSet attrs) { super(context, attrs); }

    public void setSteps(int value) {
        steps = Math.max(0, value);
        float target = Math.min(1f, steps / (float) Math.max(1, goal));
        if (progressAnimator != null) progressAnimator.cancel();
        progressAnimator = ValueAnimator.ofFloat(displayedProgress, target);
        progressAnimator.setDuration(450L);
        progressAnimator.setInterpolator(new LinearInterpolator());
        progressAnimator.addUpdateListener(a -> { displayedProgress = (float) a.getAnimatedValue(); invalidate(); });
        progressAnimator.start();
        invalidate();
    }

    public void setGoal(int value) { goal = Math.max(1, value); setSteps(steps); }

    public void setAnimating(boolean value) {
        if (animating == value) return;
        animating = value;
        if (value) startGaitAnimation();
        else if (gaitAnimator != null) gaitAnimator.cancel();
        invalidate();
    }

    private void startGaitAnimation() {
        if (!isAttachedToWindow()) return;
        if (gaitAnimator == null) {
            gaitAnimator = ValueAnimator.ofFloat(0f, (float) (Math.PI * 2.0));
            gaitAnimator.setDuration(1050L);
            gaitAnimator.setInterpolator(new LinearInterpolator());
            gaitAnimator.setRepeatCount(ValueAnimator.INFINITE);
            gaitAnimator.setRepeatMode(ValueAnimator.RESTART);
            gaitAnimator.addUpdateListener(animation -> {
                phase = (float) animation.getAnimatedValue();
                invalidate();
            });
        }
        if (!gaitAnimator.isStarted()) gaitAnimator.start();
    }

    @Override protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        if (animating) startGaitAnimation();
    }

    @Override protected void onDetachedFromWindow() {
        if (gaitAnimator != null) gaitAnimator.cancel();
        super.onDetachedFromWindow();
    }

    @Override protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float density = getResources().getDisplayMetrics().density;
        float cx = getWidth() / 2f, cy = getHeight() * .48f;
        float radius = Math.min(getWidth() * .42f, getHeight() * .45f);
        float ringWidth = 7f * density;
        paint.setStyle(Paint.Style.STROKE); paint.setStrokeWidth(ringWidth); paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setColor(0xFFE2EEF1); canvas.drawCircle(cx, cy, radius, paint);
        paint.setShader(new SweepGradient(cx, cy, new int[]{0xFF0B47A9, 0xFF0EB7F5, 0xFF2DD4BF, 0xFF0B47A9}, null));
        arcBounds.set(cx - radius, cy - radius, cx + radius, cy + radius);
        canvas.drawArc(arcBounds, -90f, displayedProgress * 360f, false, paint);
        paint.setShader(null);

        float coreRadius = radius * .78f;
        paint.setStyle(Paint.Style.FILL);
        paint.setShader(new android.graphics.LinearGradient(cx - coreRadius, cy - coreRadius, cx + coreRadius, cy + coreRadius,
                new int[]{0xFF0EB7F5, 0xFF0B47A9}, null, android.graphics.Shader.TileMode.CLAMP));
        canvas.drawCircle(cx, cy, coreRadius, paint); paint.setShader(null);

        // Dotted ground and a softly glowing runner with an opposing arm/leg stride.
        float ground = cy + coreRadius * .20f;
        paint.setStyle(Paint.Style.STROKE); paint.setStrokeWidth(1.5f * density); paint.setColor(0x99BCEEF3);
        paint.setPathEffect(new android.graphics.DashPathEffect(new float[]{2f * density, 4f * density}, 0));
        canvas.drawLine(cx - coreRadius * .70f, ground, cx + coreRadius * .70f, ground, paint); paint.setPathEffect(null);
        drawRunner(canvas, cx, ground, coreRadius, density);

        paint.setStyle(Paint.Style.FILL); paint.setTextAlign(Paint.Align.CENTER);
        paint.setTypeface(android.graphics.Typeface.create("sans-serif", android.graphics.Typeface.BOLD));
        paint.setTextSize(25f * density); paint.setColor(Color.WHITE);
        String stepValue = String.format(Locale.getDefault(), "%d", steps);
        canvas.drawText(stepValue, cx - 16f * density, cy + coreRadius * .51f, paint);
        paint.setTypeface(android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.NORMAL));
        paint.setTextSize(12f * density); paint.setColor(0xFFD8F3FA);
        canvas.drawText("/ " + goal + " STEPS", cx + 36f * density, cy + coreRadius * .51f, paint);
        paint.setTextSize(15f * density); paint.setColor(0xFF8AF4E1);
        canvas.drawText(String.format(Locale.getDefault(), "%.2f km", steps * .00075f), cx, cy + coreRadius * .75f, paint);
    }

    private void drawRunner(Canvas canvas, float x, float ground, float radius, float d) {
        // abs(sin(2φ)) gives two small vertical pulses for every complete gait cycle.
        float bodyBob = (float) Math.abs(Math.sin(phase * 2f)) * radius * .018f;

        // Lean the torso 7° forward (+X); keep this small so the runner stays upright.
        float hipX = x;
        float hipY = ground - radius * .30f + bodyBob;
        float torsoLength = radius * .34f;
        float shoulderX = hipX + (float) Math.tan(Math.toRadians(7.0)) * torsoLength;
        float shoulderY = hipY - torsoLength;
        float headX = shoulderX + radius * .012f;
        float headY = shoulderY - radius * .15f;

        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setStrokeJoin(Paint.Join.ROUND);
        paint.setShadowLayer(5f * d, 0f, 0f, 0xAA66EDE7);

        // Right leg and left arm share φ: they swing forward together.
        // Their opposite-side partners use φ+π and move in the opposite direction.
        float rightLegPhase = phase;
        float leftLegPhase = phase + (float) Math.PI;
        float leftArmPhase = phase;
        float rightArmPhase = phase + (float) Math.PI;

        paint.setColor(0xFFB7F4F2);
        paint.setStrokeWidth(6f * d);
        drawLeg(canvas, hipX - 1.5f * d, hipY, ground, radius, leftLegPhase, d);
        drawArm(canvas, shoulderX - 2f * d, shoulderY + 2f * d, radius, rightArmPhase, d);

        paint.setColor(0xFFF1FFFF);
        paint.setStrokeWidth(7f * d);
        canvas.drawLine(headX, headY + radius * .075f, shoulderX, shoulderY, paint);
        canvas.drawLine(shoulderX, shoulderY, hipX, hipY, paint);

        paint.setStrokeWidth(6f * d);
        drawLeg(canvas, hipX + 1.5f * d, hipY, ground, radius, rightLegPhase, d);
        drawArm(canvas, shoulderX + 2f * d, shoulderY + 2f * d, radius, leftArmPhase, d);

        paint.clearShadowLayer();
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(0xFFE9FFFF);
        canvas.drawCircle(headX, headY, radius * .085f, paint);
        paint.setColor(0xFF75EFE2);
        canvas.drawCircle(shoulderX, shoulderY, 3.2f * d, paint);
        canvas.drawCircle(hipX, hipY, 3.2f * d, paint);
    }

    private void drawLeg(Canvas canvas, float hipX, float hipY, float ground, float radius, float legPhase, float d) {
        // Canvas X grows rightward. Negating sin makes the forward leg swing advance to +X.
        float swing = -(float) Math.sin(legPhase);
        // Stride amplitude is easy to tune here; upper and lower leg are separate segments.
        float thighAngle = swing * .48f;
        float upperLength = radius * .165f;
        float lowerLength = radius * .15f;
        float kneeX = hipX + (float) Math.sin(thighAngle) * upperLength;
        float kneeY = hipY + (float) Math.cos(thighAngle) * upperLength;

        // cos(phase)<0 is the backward swing: bend the knee and lift the heel.
        float kneeBend = Math.max(0f, -(float) Math.cos(legPhase)) * .92f;
        float calfAngle = thighAngle - kneeBend * .72f;
        float heelLift = kneeBend * radius * .085f
                + Math.max(0f, swing) * radius * .018f;
        float ankleX = kneeX + (float) Math.sin(calfAngle) * lowerLength;
        float ankleY = kneeY + (float) Math.cos(calfAngle) * lowerLength - heelLift;
        ankleY = Math.min(ankleY, ground - radius * .008f);

        canvas.drawLine(hipX, hipY, kneeX, kneeY, paint);
        canvas.drawLine(kneeX, kneeY, ankleX, ankleY, paint);
        canvas.drawLine(ankleX, ankleY, ankleX + radius * .075f, ankleY + d, paint);
        paint.setStyle(Paint.Style.FILL);
        canvas.drawCircle(kneeX, kneeY, 2.7f * d, paint);
        paint.setStyle(Paint.Style.STROKE);
    }

    private void drawArm(Canvas canvas, float shoulderX, float shoulderY, float radius, float armPhase, float d) {
        // Arms counter-swing with the opposite leg while retaining the same forward convention.
        float swing = -(float) Math.sin(armPhase);
        float upperLength = radius * .145f;
        float lowerLength = radius * .135f;
        float armAngle = swing * .50f;
        // Keep a small elbow tuck, with a little extra flex at the rear of the swing.
        float elbowFlex = .22f + Math.max(0f, -(float) Math.cos(armPhase)) * .12f;
        float elbowX = shoulderX + (float) Math.sin(armAngle) * upperLength;
        float elbowY = shoulderY + (float) Math.cos(armAngle) * upperLength;
        float forearmAngle = armAngle - Math.signum(swing == 0f ? 1f : swing) * elbowFlex;
        float handX = elbowX + (float) Math.sin(forearmAngle) * lowerLength;
        float handY = elbowY + (float) Math.cos(forearmAngle) * lowerLength;
        canvas.drawLine(shoulderX, shoulderY, elbowX, elbowY, paint);
        canvas.drawLine(elbowX, elbowY, handX, handY, paint);
        paint.setStyle(Paint.Style.FILL);
        canvas.drawCircle(elbowX, elbowY, 2.5f * d, paint);
        canvas.drawCircle(handX, handY, 2.4f * d, paint);
        paint.setStyle(Paint.Style.STROKE);
    }

}
