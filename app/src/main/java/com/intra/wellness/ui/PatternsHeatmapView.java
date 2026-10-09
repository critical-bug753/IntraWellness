package com.intra.wellness.ui;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.view.View;

import androidx.annotation.Nullable;

import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/** One month of check-in history, drawn with consistent 20dp tiles. */
public class PatternsHeatmapView extends View {
    private final Paint tile = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint empty = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint label = new Paint(Paint.ANTI_ALIAS_FLAG);
    private Map<String, String> colors = new HashMap<>();
    private int year;
    private int month;
    private float cell;
    private float gap;
    private float header;
    private final String[] weekdays = {"S", "M", "T", "W", "T", "F", "S"};

    public PatternsHeatmapView(Context context) { super(context); init(); }
    public PatternsHeatmapView(Context context, @Nullable AttributeSet attrs) { super(context, attrs); init(); }

    private void init() {
        float density = getResources().getDisplayMetrics().density;
        cell = 20f * density;
        gap = 7f * density;
        header = 30f * density;
        empty.setColor(0xFF223C4A);
        label.setColor(0xFF9DB2BC);
        label.setTextSize(11f * density);
        label.setTextAlign(Paint.Align.CENTER);
    }

    public void setData(Map<String, String> data, int selectedYear, int selectedMonth) {
        colors = data == null ? new HashMap<>() : new HashMap<>(data);
        year = selectedYear;
        month = selectedMonth;
        requestLayout();
        invalidate();
    }

    @Override protected void onMeasure(int widthSpec, int heightSpec) {
        int width = MeasureSpec.getSize(widthSpec);
        float size = cell * 7f + gap * 6f + getPaddingLeft() + getPaddingRight();
        if (width == 0) width = (int) size;
        int height = (int) (getPaddingTop() + header + gap + 6 * cell + 5 * gap + getPaddingBottom());
        setMeasuredDimension(width, height);
    }

    @Override protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float density = getResources().getDisplayMetrics().density;
        float left = getPaddingLeft() + Math.max(0f, (getWidth() - getPaddingLeft() - getPaddingRight() - (7 * cell + 6 * gap)) / 2f);
        float y = getPaddingTop();
        for (int col = 0; col < 7; col++) canvas.drawText(weekdays[col], left + col * (cell + gap) + cell / 2f, y + 12f * density, label);
        Calendar date = Calendar.getInstance();
        date.set(year, month, 1);
        int first = date.get(Calendar.DAY_OF_WEEK) - 1;
        int days = date.getActualMaximum(Calendar.DAY_OF_MONTH);
        RectF rect = new RectF();
        SimpleDateFormat format = new SimpleDateFormat("yyyy-MM-dd", Locale.US);
        for (int day = 1; day <= days; day++) {
            date.set(year, month, day);
            int position = first + day - 1;
            float x = left + (position % 7) * (cell + gap);
            float top = y + header + (position / 7) * (cell + gap);
            String value = colors.get(format.format(date.getTime()));
            Paint p = empty;
            if (value != null) {
                try { tile.setColor(Color.parseColor(value)); p = tile; } catch (IllegalArgumentException ignored) { p = empty; }
            }
            rect.set(x, top, x + cell, top + cell);
            canvas.drawRoundRect(rect, 5f * density, 5f * density, p);
        }
    }
}
