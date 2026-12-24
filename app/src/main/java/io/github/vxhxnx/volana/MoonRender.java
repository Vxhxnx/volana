package io.github.vxhxnx.volana;

import android.graphics.Bitmap;

final class MoonRender {
    private MoonRender() {}

    // Downscaling by halves, to avoid flickering at small sizes.
    private static Bitmap shrink(Bitmap source, int size) {
        Bitmap current = source;
        while (current.getWidth() / 2 >= size) {
            current = Bitmap.createScaledBitmap(current, current.getWidth() / 2,
                    current.getHeight() / 2, true);
        }
        return Bitmap.createScaledBitmap(current, size, size, true);
    }

    static Bitmap render(Bitmap texture, int size, double phase, boolean south, int tint,
                         int style, boolean red) {
        int[] pixels = new int[size * size];
        shrink(texture, size).getPixels(pixels, 0, size, 0, 0, size, size);
        // At small sizes, the dark seas are softened so they don't draw a false silhouette.
        float contrast = size <= 96 ? 0.6f : 1.3f;
        return Bitmap.createBitmap(
                MoonPixels.render(pixels, size, phase, south, tint, style, red, contrast),
                size, size, Bitmap.Config.ARGB_8888);
    }
}
