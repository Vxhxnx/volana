package io.github.vxhxnx.volana;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.view.View;

/** Grande lune du jour, avec un halo et quelques étoiles. */
final class HeroView extends View {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Bitmap texture;
    private boolean south;
    private int tint, style;
    private boolean red;
    private Bitmap image;

    HeroView(Context context, Bitmap texture, boolean south, int tint, int style) {
        super(context);
        this.texture = texture;
        this.south = south;
        this.tint = tint;
        this.style = style;
    }

    void update(boolean south, int tint, int style, boolean red) {
        this.south = south;
        this.tint = tint;
        this.style = style;
        this.red = red;
        image = null;
        invalidate();
    }

    @Override protected void onDraw(Canvas canvas) {
        float cx = getWidth() / 2f, cy = getHeight() / 2f;
        float r = getHeight() * 0.36f;
        paint.setShader(null);
        paint.setColor(0x99FFFFFF);
        for (int i = 1; i <= 40; i++) {
            float x = (i * 0.618034f % 1) * getWidth();
            float y = (i * 0.414214f % 1) * getHeight();
            if (Math.hypot(x - cx, y - cy) > r * 1.3f) canvas.drawCircle(x, y, 1 + i % 3, paint);
        }
        paint.setColor(0xFFFFFFFF);
        paint.setShader(new RadialGradient(cx, cy, r * 1.38f,
                new int[]{0x55FFECBE, 0x55FFECBE, 0x00FFECBE},
                new float[]{0f, 0.72f, 1f}, Shader.TileMode.CLAMP));
        canvas.drawCircle(cx, cy, r * 1.38f, paint);
        paint.setShader(null);
        int size = Math.round(2 * r);
        if (image == null || image.getWidth() != size) {
            image = MoonRender.render(texture, size, red ? 0.5 : Moon.phase(System.currentTimeMillis()),
                    south, tint, style, red);
        }
        canvas.drawBitmap(image, cx - size / 2f, cy - size / 2f, null);
    }
}
