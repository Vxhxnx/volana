package io.github.vxhxnx.volana;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.view.View;

import java.util.Calendar;

/** One month, with each evening's moon (9 pm, phone time). */
final class CalendarView extends View {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Bitmap texture;
    private final Calendar month = Calendar.getInstance();
    private final Bitmap[] moons = new Bitmap[32];
    private boolean south;
    private int tint, style;
    private int selected;
    private java.util.Set<String> marked = new java.util.HashSet<>();
    private java.util.function.Consumer<Calendar> onDay;

    void onDay(java.util.function.Consumer<Calendar> listener) { onDay = listener; }

    void marked(java.util.Set<String> dates) {
        marked = dates;
        invalidate();
    }

    void select(int day) {
        selected = day;
        invalidate();
    }

    @Override public boolean onTouchEvent(android.view.MotionEvent e) {
        if (e.getAction() == android.view.MotionEvent.ACTION_UP) {
            float cell = getWidth() / 7f, y = e.getY() - cell * 0.5f;
            if (y >= 0) {
                int d = (int) (y / (cell * 1.2f)) * 7 + Math.min(6, (int) (e.getX() / cell))
                        - offset() + 1;
                if (d >= 1 && d <= month.getActualMaximum(Calendar.DAY_OF_MONTH) && onDay != null) {
                    select(d);
                    Calendar day = month();
                    day.set(Calendar.DAY_OF_MONTH, d);
                    onDay.accept(day);
                    performClick();
                }
            }
        }
        return true;
    }

    @Override public boolean performClick() { return super.performClick(); }

    CalendarView(Context context, Bitmap texture, boolean south, int tint, int style) {
        super(context);
        this.texture = texture;
        this.south = south;
        this.tint = tint;
        this.style = style;
        month.set(Calendar.DAY_OF_MONTH, 1);
        month.set(Calendar.HOUR_OF_DAY, 21);
        month.set(Calendar.MINUTE, 0);
    }

    Calendar month() { return (Calendar) month.clone(); }

    void move(int delta) {
        month.add(Calendar.MONTH, delta);
        selected = 0;
        clear();
        requestLayout();
    }

    void update(boolean south, int tint, int style) {
        this.south = south;
        this.tint = tint;
        this.style = style;
        clear();
    }

    private void clear() {
        java.util.Arrays.fill(moons, null);
        invalidate();
    }

    /** Cell of the 1st of the month: 0 = Monday. */
    private int offset() {
        return (month.get(Calendar.DAY_OF_WEEK) + 5) % 7;
    }

    private int rows() {
        return (offset() + month.getActualMaximum(Calendar.DAY_OF_MONTH) + 6) / 7;
    }

    @Override protected void onMeasure(int widthSpec, int heightSpec) {
        int width = MeasureSpec.getSize(widthSpec);
        float cell = width / 7f;
        setMeasuredDimension(width, Math.round(cell * 0.5f + rows() * cell * 1.2f));
    }

    @Override protected void onDraw(Canvas canvas) {
        float cell = getWidth() / 7f;
        paint.setTextAlign(Paint.Align.CENTER);
        paint.setStyle(Paint.Style.FILL);
        paint.setTextSize(cell * 0.24f);
        paint.setColor(0xFF78809A);
        String[] names = (L.en ? "M T W T F S S" : "L M M J V S D").split(" ");
        for (int i = 0; i < 7; i++) canvas.drawText(names[i], (i + 0.5f) * cell, cell * 0.33f, paint);

        Calendar now = Calendar.getInstance();
        boolean current = now.get(Calendar.YEAR) == month.get(Calendar.YEAR)
                && now.get(Calendar.MONTH) == month.get(Calendar.MONTH);
        int size = Math.max(1, Math.round(cell * 0.64f));
        Calendar day = month();
        for (int d = 1; d <= month.getActualMaximum(Calendar.DAY_OF_MONTH); d++) {
            day.set(Calendar.DAY_OF_MONTH, d);
            int index = offset() + d - 1;
            float cx = (index % 7 + 0.5f) * cell;
            float top = cell * 0.5f + (index / 7) * cell * 1.2f;
            if (moons[d] == null || moons[d].getWidth() != size) {
                moons[d] = MoonRender.render(texture, size, Moon.phase(day.getTimeInMillis()),
                        south, tint, style, false);
            }
            canvas.drawBitmap(moons[d], cx - size / 2f, top + cell * 0.1f, null);
            long night = Events.night(day.getTimeInMillis());
            EventIcons.draw(canvas, paint, Events.of(night), cx + cell * 0.14f, top, cell * 0.32f);
            paint.setStyle(Paint.Style.FILL);
            if (marked.contains(Notes.date(day))) {
                paint.setColor(0xFF78DCB4);
                canvas.drawCircle(cx - cell * 0.28f, top + cell * 0.15f, cell * 0.07f, paint);
            }
            if (d == selected) {
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(cell * 0.025f);
                paint.setColor(0xFFB4C4FA);
                canvas.drawRoundRect(cx - cell * 0.44f, top + cell * 0.01f, cx + cell * 0.44f,
                        top + cell * 1.14f, cell * 0.16f, cell * 0.16f, paint);
                paint.setStyle(Paint.Style.FILL);
            }
            paint.setColor(0xFFC8CDDC);
            canvas.drawText(String.valueOf(d), cx, top + cell * 1.02f, paint);
            if (current && d == now.get(Calendar.DAY_OF_MONTH)) {
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(cell * 0.025f);
                paint.setColor(0xFFFFD68C);
                canvas.drawRoundRect(cx - cell * 0.44f, top + cell * 0.01f, cx + cell * 0.44f,
                        top + cell * 1.14f, cell * 0.16f, cell * 0.16f, paint);
            }
        }
    }
}
