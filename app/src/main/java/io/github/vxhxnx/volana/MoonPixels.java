package io.github.vxhxnx.volana;

/** Dessin pixel par pixel des trois styles en couleur. Sans dépendance Android. */
final class MoonPixels {
    static final int CURRENT = 1, BRIGHT = 2, FLAT = 3;
    private static final int[][] TINTS = { // argent, ivoire, dorée pour chaque style
            {0xE1E8F5, 0xFFF4DA, 0xFFD078},
            {0xF0F5FF, 0xFFF7E3, 0xFFD885},
            {0xE1E8F5, 0xFFF0C8, 0xFFD06E},
    };
    private static final int RED = 0xD0553A;
    private static final float MEAN = 185f;
    private static final float[][] SPOTS = {{.36f, .34f, .13f}, {.62f, .56f, .17f}, {.38f, .70f, .08f}};

    private MoonPixels() {}

    /** tex : image carrée d x d du disque (nord en haut) ; renvoie des pixels ARGB. */
    static int[] render(int[] tex, int d, double phase, boolean south, int tint, int style,
                        boolean red, float contrast) {
        int[] out = new int[d * d];
        int color = red ? RED : TINTS[Math.max(1, Math.min(style, 3)) - 1][Math.max(0, Math.min(tint, 2))];
        float tr = color >> 16 & 255, tg = color >> 8 & 255, tb = color & 255;
        float sx = (float) Math.sin(2 * Math.PI * phase) * (south ? -1 : 1);
        float sz = (float) -Math.cos(2 * Math.PI * phase);
        boolean soft = style == CURRENT;
        // Partie dans l'ombre : grise au croissant (lumière de la Terre), presque noire ensuite.
        float part = (float) (1 - Math.cos(2 * Math.PI * phase)) / 2;
        float earth = 7 + 75 * (1 - part) * (1 - part) * (0.45f + 0.55f * Math.min(1, part / 0.14f));
        for (int j = 0; j < d; j++) {
            float y = (j + 0.5f) / d * 2 - 1;
            for (int i = 0; i < d; i++) {
                float x = (i + 0.5f) / d * 2 - 1;
                float r = (float) Math.sqrt(x * x + y * y);
                float alpha = Math.max(0f, Math.min(1f, (1 - r) * d / 2f + 0.5f));
                if (alpha == 0) continue;
                float z = (float) Math.sqrt(Math.max(0f, 1 - r * r));
                // Vue du sud : le disque apparaît retourné de 180 degrés.
                int source = south ? d * d - 1 - (j * d + i) : j * d + i;
                float value = tex[source] & 255;
                float shade; // 1 = pleine couleur de la teinte
                if (style == FLAT) {
                    shade = 1;
                    for (float[] s : SPOTS) {
                        double distance = Math.hypot((x + 1) / 2 - s[0], (y + 1) / 2 - s[1]);
                        float inside = (float) Math.max(0, Math.min(1, (s[2] - distance) * d / 2 + 0.5));
                        shade = Math.min(shade, 1 - 0.13f * inside);
                    }
                } else if (style == BRIGHT) {
                    float scale = d <= 96 ? 1.2f : 1.6f;
                    shade = Math.max(0f, Math.min(1f, ((value - MEAN) * scale + 222) / 255f));
                } else {
                    float v = Math.max(0f, Math.min(255f, MEAN + (value - MEAN) * contrast));
                    shade = v / 255f;
                }
                float edge = soft ? 0.10f : 0.08f;
                float t = Math.max(0f, Math.min(1f, (x * sx + z * sz + edge) / (soft ? 0.22f : 0.16f)));
                float lit = t * t * (3 - 2 * t);
                float limb = soft ? 0.86f + 0.14f * z : 1f;
                float night = soft ? shade * earth : 0.6f * earth;
                float nr = night, ng = night * 1.03f, nb = night * 1.12f;
                if (red) {
                    nr = 90;
                    ng = 34;
                    nb = 26;
                }
                out[j * d + i] = Math.round(alpha * 255) << 24
                        | mix(nr, shade * tr * limb, lit) << 16
                        | mix(ng, shade * tg * limb, lit) << 8
                        | mix(nb, shade * tb * limb, lit);
            }
        }
        return out;
    }

    private static int mix(float night, float day, float lit) {
        return Math.max(0, Math.min(255, Math.round(night + (day - night) * lit)));
    }
}
