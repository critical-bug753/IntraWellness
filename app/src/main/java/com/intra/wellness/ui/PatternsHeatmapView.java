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

public class PatternsHeatmapView extends View {

    private Map<String, String> dateToColorMap = new HashMap<>();
    private int currentYear;

    private Paint paintTextMonth;
    private Paint paintTextDayHeader;
    private Paint paintEmpty;
    private Paint paintDynamic;

    private float cellSize = 38f;
    private float cellMargin = 8f;
    private float monthHeaderHeight = 44f;
    private float monthSpacing = 32f;
    private float dayHeaderHeight = 24f;

    private final String[] monthNames = new String[]{
            "January", "February", "March", "April", "May", "June",
            "July", "August", "September", "October", "November", "December"
    };

    private final String[] dayHeaders = new String[]{"S", "M", "T", "W", "T", "F", "S"};

    public PatternsHeatmapView(Context context) {
        super(context);
        init();
    }

    public PatternsHeatmapView(Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        init();
    }

    private void init() {
        currentYear = Calendar.getInstance().get(Calendar.YEAR);

        paintTextMonth = new Paint(Paint.ANTI_ALIAS_FLAG);
        paintTextMonth.setColor(0xFF0D54C8);
        paintTextMonth.setTextSize(34f);
        paintTextMonth.setFakeBoldText(true);

        paintTextDayHeader = new Paint(Paint.ANTI_ALIAS_FLAG);
        paintTextDayHeader.setColor(0xFF8A9AA8);
        paintTextDayHeader.setTextSize(22f);
        paintTextDayHeader.setTextAlign(Paint.Align.CENTER);

        paintEmpty = new Paint(Paint.ANTI_ALIAS_FLAG);
        paintEmpty.setColor(0xFFF1F4F3);

        paintDynamic = new Paint(Paint.ANTI_ALIAS_FLAG);
    }

    public void setData(Map<String, String> data, int year) {
        if (data != null) {
            this.dateToColorMap = data;
        } else {
            this.dateToColorMap = new HashMap<>();
        }
        this.currentYear = year;
        requestLayout();
        invalidate();
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        int width = MeasureSpec.getSize(widthMeasureSpec);
        if (width <= 0) width = 800;

        float availableWidth = width - getPaddingLeft() - getPaddingRight();
        cellSize = (availableWidth - (6 * cellMargin)) / 7f;

        float totalHeight = getPaddingTop() + getPaddingBottom();
        Calendar cal = Calendar.getInstance();

        for (int m = 0; m < 12; m++) {
            cal.set(currentYear, m, 1);
            int daysInMonth = cal.getActualMaximum(Calendar.DAY_OF_MONTH);
            int startDayOfWeek = cal.get(Calendar.DAY_OF_WEEK) - 1; // 0..6
            int numRows = (int) Math.ceil((daysInMonth + startDayOfWeek) / 7.0);

            totalHeight += monthHeaderHeight + dayHeaderHeight + (numRows * (cellSize + cellMargin)) + monthSpacing;
        }

        setMeasuredDimension(width, (int) totalHeight);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);

        float currentY = getPaddingTop();
        float startX = getPaddingLeft();
        RectF cellRect = new RectF();
        Calendar cal = Calendar.getInstance();
        SimpleDateFormat sdf = new SimpleDateFormat("yyyy-MM-dd", Locale.US);

        for (int m = 0; m < 12; m++) {
            // Month Title
            canvas.drawText(monthNames[m] + " " + currentYear, startX, currentY + 30f, paintTextMonth);
            currentY += monthHeaderHeight;

            // S M T W T F S Day Headers
            for (int d = 0; d < 7; d++) {
                float cellCenterX = startX + (d * (cellSize + cellMargin)) + (cellSize / 2f);
                canvas.drawText(dayHeaders[d], cellCenterX, currentY + 16f, paintTextDayHeader);
            }
            currentY += dayHeaderHeight;

            // Month Grid
            cal.set(currentYear, m, 1);
            int daysInMonth = cal.getActualMaximum(Calendar.DAY_OF_MONTH);
            int startDayOfWeek = cal.get(Calendar.DAY_OF_WEEK) - 1;

            for (int day = 1; day <= daysInMonth; day++) {
                int index = (day - 1) + startDayOfWeek;
                int col = index % 7;
                int row = index / 7;

                float x = startX + (col * (cellSize + cellMargin));
                float y = currentY + (row * (cellSize + cellMargin));

                cal.set(currentYear, m, day);
                String dateStr = sdf.format(cal.getTime());
                String colorHex = dateToColorMap.get(dateStr);

                Paint p = paintEmpty;
                if (colorHex != null && !colorHex.isEmpty()) {
                    try {
                        paintDynamic.setColor(Color.parseColor(colorHex));
                        p = paintDynamic;
                    } catch (Exception ignored) {
                        p = paintEmpty;
                    }
                }

                cellRect.set(x, y, x + cellSize, y + cellSize);
                canvas.drawRoundRect(cellRect, 8f, 8f, p);
            }

            int totalRows = (int) Math.ceil((daysInMonth + startDayOfWeek) / 7.0);
            currentY += (totalRows * (cellSize + cellMargin)) + monthSpacing;
        }
    }
}
