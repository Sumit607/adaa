package com.adaa.studio.core;

/** What the app "sees" in a photo: light, colour, skin, scene hints and sharpness. */
public final class ImageStats {
    public final int longSide;
    public final float meanL;      // 0..1 brightness
    public final float stdL;       // 0..1 contrast
    public final float meanSat;    // 0..1
    public final float warmth;     // -1..1, mean (R - B)
    public final float greenFrac;  // foliage / grass
    public final float blueFrac;   // sky / sea
    public final float skinFrac;   // skin-tone pixels (all skin tones)
    public final float redFrac;    // strong reds / maroons (lehenga, sindoor, festive decor)
    public final float goldFrac;   // yellow-gold tones (jewellery, marigold, golden light)
    public final float darkFrac;
    public final float brightFrac;
    public final float sharpness;  // variance of Laplacian on an 800 px copy

    private ImageStats(int longSide, float meanL, float stdL, float meanSat, float warmth,
                       float greenFrac, float blueFrac, float skinFrac, float redFrac, float goldFrac,
                       float darkFrac, float brightFrac, float sharpness) {
        this.longSide = longSide;
        this.meanL = meanL;
        this.stdL = stdL;
        this.meanSat = meanSat;
        this.warmth = warmth;
        this.greenFrac = greenFrac;
        this.blueFrac = blueFrac;
        this.skinFrac = skinFrac;
        this.redFrac = redFrac;
        this.goldFrac = goldFrac;
        this.darkFrac = darkFrac;
        this.brightFrac = brightFrac;
        this.sharpness = sharpness;
    }

    public static ImageStats of(Px img) {
        Px s = img.shrink(256);
        int n = s.p.length;
        double sumL = 0, sumL2 = 0, sumSat = 0, sumWarm = 0;
        int green = 0, blue = 0, skin = 0, red = 0, gold = 0, dark = 0, bright = 0;
        float[] hsv = new float[3];
        for (int c : s.p) {
            int r = Px.r(c), g = Px.g(c), b = Px.b(c);
            float l = Px.luma(c) / 255f;
            sumL += l;
            sumL2 += l * l;
            hsv(r, g, b, hsv);
            float hue = hsv[0], sat = hsv[1], val = hsv[2];
            sumSat += sat;
            sumWarm += (r - b) / 255f;
            if (l < 0.2f) dark++;
            if (l > 0.8f) bright++;
            if (isSkin(r, g, b)) skin++;
            else if (sat > 0.2f && val > 0.15f) {
                if (hue >= 70 && hue < 170) green++;
                else if (hue >= 180 && hue < 255) blue++;
                else if ((hue < 12 || hue >= 335) && sat > 0.45f) red++;
                else if (hue >= 35 && hue < 60 && sat > 0.4f) gold++;
            }
        }
        float meanL = (float) (sumL / n);
        float var = (float) (sumL2 / n - meanL * meanL);
        return new ImageStats(Math.max(img.w, img.h), meanL, (float) Math.sqrt(Math.max(0, var)),
                (float) (sumSat / n), (float) (sumWarm / n),
                green / (float) n, blue / (float) n, skin / (float) n, red / (float) n, gold / (float) n,
                dark / (float) n, bright / (float) n, laplacianVariance(img.shrink(800)));
    }

    /** Broad skin rule (Kovac et al.), tuned to cover light to deep skin tones. */
    public static boolean isSkin(int r, int g, int b) {
        int mx = Math.max(r, Math.max(g, b)), mn = Math.min(r, Math.min(g, b));
        return r > 60 && g > 30 && b > 15 && (mx - mn) > 12 && Math.abs(r - g) > 10 && r > g && r > b
                && r - b < 170 && g > b * 0.85f;
    }

    static float laplacianVariance(Px s) {
        int w = s.w, h = s.h;
        if (w < 3 || h < 3) return 0;
        double sum = 0, sum2 = 0;
        int n = 0;
        for (int y = 1; y < h - 1; y++) {
            for (int x = 1; x < w - 1; x++) {
                int i = y * w + x;
                int lap = 4 * Px.luma(s.p[i]) - Px.luma(s.p[i - 1]) - Px.luma(s.p[i + 1])
                        - Px.luma(s.p[i - w]) - Px.luma(s.p[i + w]);
                sum += lap;
                sum2 += (double) lap * lap;
                n++;
            }
        }
        double mean = sum / n;
        return (float) (sum2 / n - mean * mean);
    }

    /** hue 0..360, sat 0..1, value 0..1 */
    public static void hsv(int r, int g, int b, float[] out) {
        int mx = Math.max(r, Math.max(g, b)), mn = Math.min(r, Math.min(g, b));
        float d = mx - mn;
        float hue;
        if (d == 0) hue = 0;
        else if (mx == r) hue = 60f * (((g - b) / d) % 6f);
        else if (mx == g) hue = 60f * ((b - r) / d + 2f);
        else hue = 60f * ((r - g) / d + 4f);
        if (hue < 0) hue += 360f;
        out[0] = hue;
        out[1] = mx == 0 ? 0 : d / mx;
        out[2] = mx / 255f;
    }

    /** Short human description used in the UI. */
    public String describe() {
        StringBuilder sb = new StringBuilder();
        if (meanL < 0.28f) sb.append("Low light");
        else if (warmth > 0.09f && meanL < 0.75f) sb.append("Warm, golden light");
        else if (meanL > 0.62f) sb.append("Bright, airy light");
        else sb.append("Even light");
        if (greenFrac > 0.22f) sb.append(" · greenery");
        if (blueFrac > 0.22f) sb.append(" · sky or water");
        if (redFrac + goldFrac > 0.08f) sb.append(" · rich festive colours");
        if (skinFrac > 0.06f) sb.append(" · people");
        return sb.toString();
    }
}
