package com.example.mytimetable;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.view.View;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Custom Canvas-drawn green-themed Bar Chart and Donut Chart views (zero external dependencies).
 */
final class StatsCharts {

    static final int[] GREEN_SHADES = new int[]{
            Color.parseColor("#047857"),
            Color.parseColor("#059669"),
            Color.parseColor("#10B981"),
            Color.parseColor("#34D399"),
            Color.parseColor("#6EE7B7"),
            Color.parseColor("#A7F3D0")
    };

    private static final String[] DAY_LABELS = {"T2", "T3", "T4", "T5", "T6", "T7", "CN"};

    private StatsCharts() {
    }

    static String formatHours(float hours) {
        if (hours <= 0.001f) return "0h";
        if (Math.abs(hours - Math.round(hours)) < 0.05f) {
            return Math.round(hours) + "h";
        }
        return String.format(Locale.US, "%.1fh", hours);
    }

    static final class Slice {
        final String label;
        final float value;
        final int color;

        Slice(String label, float value, int color) {
            this.label = label;
            this.value = value;
            this.color = color;
        }
    }

    static final class WeeklyBarChartView extends View {
        private final float[] values = new float[7];
        private boolean isHoursMode = true;
        private boolean isDark = false;
        private int textPrimary = Color.parseColor("#0F172A");
        private int textMuted = Color.parseColor("#64748B");
        private int gridColor = Color.parseColor("#E6ECF5");

        private final Paint gridPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint trackPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint barPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint valuePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint dayPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

        WeeklyBarChartView(Context context) {
            super(context);
            gridPaint.setStyle(Paint.Style.STROKE);
            trackPaint.setStyle(Paint.Style.FILL);
            barPaint.setStyle(Paint.Style.FILL);

            valuePaint.setTextAlign(Paint.Align.CENTER);
            valuePaint.setTypeface(Typeface.DEFAULT_BOLD);

            dayPaint.setTextAlign(Paint.Align.CENTER);
        }

        void setData(float[] weekValues, boolean isHoursMode, boolean isDark,
                     int textPrimary, int textMuted, int gridColor) {
            for (int i = 0; i < 7; i++) {
                this.values[i] = (weekValues != null && i < weekValues.length) ? Math.max(0f, weekValues[i]) : 0f;
            }
            this.isHoursMode = isHoursMode;
            this.isDark = isDark;
            this.textPrimary = textPrimary;
            this.textMuted = textMuted;
            this.gridColor = gridColor;
            invalidate();
        }

        @Override
        protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
            float d = getResources().getDisplayMetrics().density;
            int desiredH = Math.round(196f * d);
            int w = resolveSize(Math.round(300f * d), widthMeasureSpec);
            int h = resolveSize(desiredH, heightMeasureSpec);
            setMeasuredDimension(w, h);
        }

        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            float d = getResources().getDisplayMetrics().density;
            float w = getWidth();
            float h = getHeight();
            if (w <= 0 || h <= 0) return;

            float topPad = 24f * d;
            float bottomPad = 26f * d;
            float sidePad = 6f * d;
            float chartTop = topPad;
            float chartBottom = h - bottomPad;
            float chartHeight = Math.max(1f, chartBottom - chartTop);

            // Subtle horizontal gridlines
            gridPaint.setColor(gridColor);
            gridPaint.setStrokeWidth(1f * d);
            for (int i = 0; i <= 3; i++) {
                float y = chartTop + (chartHeight * i / 3f);
                canvas.drawLine(sidePad, y, w - sidePad, y, gridPaint);
            }

            // Compute max value with nice floor
            float maxVal = isHoursMode ? 4f : 2f;
            for (float v : values) {
                if (v > maxVal) maxVal = v;
            }

            float slotW = (w - sidePad * 2f) / 7f;
            float barW = Math.min(26f * d, slotW * 0.56f);
            float radius = 8f * d;

            trackPaint.setColor(isDark ? Color.parseColor("#132B23") : Color.parseColor("#ECFDF5"));
            valuePaint.setColor(isDark ? Color.parseColor("#34D399") : Color.parseColor("#059669"));
            valuePaint.setTextSize(10.5f * d);
            dayPaint.setTextSize(11.5f * d);

            float[] topRadii = new float[]{radius, radius, radius, radius, 3f * d, 3f * d, 3f * d, 3f * d};

            for (int i = 0; i < 7; i++) {
                float cx = sidePad + slotW * i + slotW / 2f;
                float left = cx - barW / 2f;
                float right = cx + barW / 2f;

                // Soft green background track
                Path trackPath = new Path();
                trackPath.addRoundRect(new RectF(left, chartTop, right, chartBottom), topRadii, Path.Direction.CW);
                canvas.drawPath(trackPath, trackPaint);

                // Active green gradient bar
                float val = values[i];
                if (val > 0.001f) {
                    float barH = Math.max(8f * d, (val / maxVal) * chartHeight);
                    float barTop = chartBottom - barH;
                    barPaint.setShader(new LinearGradient(
                            0, barTop, 0, chartBottom,
                            Color.parseColor("#34D399"),
                            Color.parseColor("#059669"),
                            Shader.TileMode.CLAMP
                    ));
                    Path barPath = new Path();
                    barPath.addRoundRect(new RectF(left, barTop, right, chartBottom), topRadii, Path.Direction.CW);
                    canvas.drawPath(barPath, barPaint);

                    String valLabel = isHoursMode ? formatHours(val) : String.valueOf(Math.round(val));
                    canvas.drawText(valLabel, cx, barTop - 6f * d, valuePaint);
                }

                // Day label
                dayPaint.setColor(val > 0.001f ? textPrimary : textMuted);
                dayPaint.setTypeface(val > 0.001f ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
                canvas.drawText(DAY_LABELS[i], cx, h - 6f * d, dayPaint);
            }
        }
    }

    static final class GreenDonutChartView extends View {
        private final List<Slice> slices = new ArrayList<>();
        private String centerValue = "0h";
        private String centerSubtitle = "Tổng tuần";
        private boolean isDark = false;
        private int textPrimary = Color.parseColor("#0F172A");
        private int textMuted = Color.parseColor("#64748B");

        private final Paint ringPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint centerValPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint centerSubPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

        GreenDonutChartView(Context context) {
            super(context);
            ringPaint.setStyle(Paint.Style.STROKE);
            ringPaint.setStrokeCap(Paint.Cap.BUTT);

            centerValPaint.setTextAlign(Paint.Align.CENTER);
            centerValPaint.setTypeface(Typeface.DEFAULT_BOLD);

            centerSubPaint.setTextAlign(Paint.Align.CENTER);
        }

        void setData(List<Slice> data, String centerValue, String centerSubtitle,
                     boolean isDark, int textPrimary, int textMuted) {
            this.slices.clear();
            if (data != null) this.slices.addAll(data);
            this.centerValue = centerValue == null ? "0h" : centerValue;
            this.centerSubtitle = centerSubtitle == null ? "Tổng tuần" : centerSubtitle;
            this.isDark = isDark;
            this.textPrimary = textPrimary;
            this.textMuted = textMuted;
            invalidate();
        }

        @Override
        protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
            float d = getResources().getDisplayMetrics().density;
            int size = Math.round(176f * d);
            int w = resolveSize(size, widthMeasureSpec);
            int h = resolveSize(size, heightMeasureSpec);
            int min = Math.min(w, h);
            setMeasuredDimension(min, min);
        }

        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            float d = getResources().getDisplayMetrics().density;
            float size = Math.min(getWidth(), getHeight());
            if (size <= 0) return;

            float strokeW = 24f * d;
            float inset = strokeW / 2f + 4f * d;
            RectF oval = new RectF(inset, inset, size - inset, size - inset);
            ringPaint.setStrokeWidth(strokeW);

            float total = 0f;
            for (Slice s : slices) {
                total += Math.max(0f, s.value);
            }

            if (total <= 0.001f) {
                ringPaint.setColor(isDark ? Color.parseColor("#132B23") : Color.parseColor("#D1FAE5"));
                canvas.drawArc(oval, 0f, 360f, false, ringPaint);
            } else {
                float gapDeg = slices.size() > 1 ? 2.5f : 0f;
                float startAngle = -90f;
                for (Slice s : slices) {
                    float sweep = (s.value / total) * 360f;
                    float drawSweep = Math.max(1f, sweep - gapDeg);
                    ringPaint.setColor(s.color);
                    canvas.drawArc(oval, startAngle + gapDeg / 2f, drawSweep, false, ringPaint);
                    startAngle += sweep;
                }
            }

            // Center text inside donut hole
            float cx = size / 2f;
            float cy = size / 2f;
            centerValPaint.setColor(textPrimary);
            centerValPaint.setTextSize(22f * d);
            canvas.drawText(centerValue, cx, cy + 4f * d, centerValPaint);

            centerSubPaint.setColor(textMuted);
            centerSubPaint.setTextSize(11f * d);
            canvas.drawText(centerSubtitle, cx, cy + 21f * d, centerSubPaint);
        }
    }
}
