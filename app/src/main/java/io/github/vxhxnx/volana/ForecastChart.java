package io.github.vxhxnx.volana;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.view.View;

/** Columns of hours or days: label, weather drawing, one or two curves, rain chance. */
final class ForecastChart extends View {
    private static final int COLUMN = 46, TEXT = 0xFFE4E6EF, HIGH = 0xFFFFC13D,
            LOW = 0xFF8EA6E8, RAIN = 0xFF5FB4FF;

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final float unit, textUnit;
    private String[] labels = {}, bottom;
    private int[] codes;
    private boolean[] nights;
    private double[] high = {}, low;
    private String suffix = "", markLabel;
    private int mark = -1;
    private final int sunStyle, icons;

    ForecastChart(Context context) {
        super(context);
        sunStyle = context.getSharedPreferences(Config.PREFS, Context.MODE_PRIVATE)
                .getInt(Config.SUN_STYLE, 0);
        icons = context.getSharedPreferences(Config.PREFS, Context.MODE_PRIVATE)
                .getInt(Config.ICONS, 0);
        BreezyArt.init(context);
        unit = getResources().getDisplayMetrics().density;
        textUnit = getResources().getDisplayMetrics().scaledDensity;
    }

    /** The column of the present hour or day, or -1. */
    void mark(int index, String label) {
        mark = index;
        markLabel = label;
        invalidate();
    }

    /** codes, nights, low and bottom may be null. */
    void set(String[] labels, int[] codes, boolean[] nights, double[] high, double[] low,
             String suffix, String[] bottom) {
        this.labels = labels;
        this.codes = codes;
        this.nights = nights;
        this.high = high;
        this.low = low;
        this.suffix = suffix;
        this.bottom = bottom;
        requestLayout();
        invalidate();
    }

    @Override protected void onMeasure(int widthSpec, int heightSpec) {
        int width = Math.round(labels.length * COLUMN * unit);
        // A short week spreads over the whole card.
        if (MeasureSpec.getMode(widthSpec) == MeasureSpec.EXACTLY) {
            width = Math.max(width, MeasureSpec.getSize(widthSpec));
        }
        setMeasuredDimension(width, Math.round(182 * unit));
    }

    private void write(Canvas canvas, String value, float x, float y, int size, int color) {
        paint.setStyle(Paint.Style.FILL);
        paint.setTextAlign(Paint.Align.CENTER);
        paint.setTextSize(size * textUnit);
        paint.setColor(color);
        canvas.drawText(value, x, y * unit, paint);
    }

    @Override protected void onDraw(Canvas canvas) {
        double min = Double.MAX_VALUE, max = -Double.MAX_VALUE;
        for (double[] series : new double[][]{high, low}) {
            if (series == null) continue;
            for (double v : series) {
                if (Double.isNaN(v)) continue;
                min = Math.min(min, v);
                max = Math.max(max, v);
            }
        }
        float column = (float) getWidth() / Math.max(1, labels.length);
        for (int i = 0; i < labels.length; i++) {
            float x = i * column + column / 2;
            if (i == mark) {
                paint.setStyle(Paint.Style.FILL);
                paint.setColor(0x26B9C6EE);
                canvas.drawRoundRect(x - column / 2 + unit, 0, x + column / 2 - unit, getHeight(),
                        12 * unit, 12 * unit, paint);
            }
            paint.setFakeBoldText(i == mark);
            write(canvas, i == mark ? markLabel : labels[i], x, 14, 12,
                    i == mark ? ScreenActivity.ACCENT : TEXT);
            paint.setFakeBoldText(false);
            if (codes != null && codes[i] >= 0) {
                canvas.save();
                canvas.translate(x - 14 * unit, 22 * unit);
                SkyArt.weather(canvas, 28 * unit, codes[i], nights != null && nights[i],
                        0xFFFFFFFF, -1, sunStyle, icons);
                canvas.restore();
            }
            if (bottom != null) write(canvas, bottom[i], x, 176, 11, RAIN);
        }
        // Without drawings, the curve has more room.
        float top = codes == null ? 40 : 72, end = 140;
        curve(canvas, high, min, max, top, end, HIGH, -8);
        if (low != null) curve(canvas, low, min, max, top, end, LOW, 17);
    }

    private void curve(Canvas canvas, double[] values, double min, double max, float top,
                       float end, int color, int labelShift) {
        float column = (float) getWidth() / Math.max(1, labels.length), lastX = 0, lastY = 0;
        boolean drawn = false;
        for (int i = 0; i < values.length; i++) {
            if (Double.isNaN(values[i])) {
                drawn = false;
                write(canvas, "—", i * column + column / 2, (top + end) / 2, 11, TEXT);
                continue;
            }
            float x = i * column + column / 2;
            float y = max - min < 0.001 ? (top + end) / 2
                    : (float) (top + (max - values[i]) / (max - min) * (end - top));
            paint.setColor(color);
            paint.setStrokeWidth(2.5f * unit);
            if (drawn) canvas.drawLine(lastX, lastY * unit, x, y * unit, paint);
            paint.setStyle(Paint.Style.FILL);
            canvas.drawCircle(x, y * unit, 3 * unit, paint);
            write(canvas, Math.round(values[i]) + suffix, x, y + labelShift, 11, TEXT);
            lastX = x;
            lastY = y;
            drawn = true;
        }
    }
}
