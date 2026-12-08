package com.adaa.studio.core;

/**
 * Adaa's quality engine: denoise, sharpen, upscale, auto-levels and shadow recovery.
 * It never changes geometry or face shape - it only cleans and sharpens what is there,
 * which is what the PRD calls the "Natural" promise.
 */
public final class Enhancer {

    public enum Mode {
        NATURAL("Natural", "Light clean-up. Keeps the face exactly as it is."),
        HD_BOOST("HD Boost", "Upscales small photos 2x and sharpens detail."),
        NIGHT_FIX("Night Fix", "Lifts dark areas, removes noise and colour cast."),
        OLD_PHOTO("Old Photo", "Removes dust and fading, restores contrast and colour.");

        public final String label;
        public final String about;

        Mode(String label, String about) {
            this.label = label;
            this.about = about;
        }
    }

    /** Photos with a long side below this get a real 2x upscale in HD Boost. */
    public static final int UPSCALE_BELOW = 1600;

    private Enhancer() {}

    /** Full pipeline for a mode. strength 0..1 blends with the original. */
    public static Px enhance(Px src, Mode mode, float strength) {
        return enhance(src, mode, strength, true);
    }

    /**
     * allowUpscale=false is used for live previews: HD Boost then sharpens at the same size,
     * and the real 2x upscale happens only when the photo is saved.
     */
    public static Px enhance(Px src, Mode mode, float strength, boolean allowUpscale) {
        strength = Math.max(0f, Math.min(1f, strength));
        Px base = src;
        Px out;
        float noise = estimateNoise(src);
        switch (mode) {
            case HD_BOOST: {
                Px work = keepTexture(src, denoise(src, 2, Math.max(12f, 2.2f * noise)), 0.2f);
                if (allowUpscale && Math.max(src.w, src.h) < UPSCALE_BELOW) {
                    work = upscale2x(work);
                    base = upscale2x(src);
                }
                work = stretch(work, 0.4f, 99.6f, false, 0.7f);
                work = unsharp(work, 1.1f, 1.1f, 2);
                work = clarity(work, 0.22f);
                out = vibrance(work, 0.12f);
                break;
            }
            case NIGHT_FIX: {
                Px work = stretch(src, 1.0f, 99.5f, true, 0.8f);
                work = liftShadows(work, 0.62f);
                work = denoise(work, 3, Math.max(26f, 3f * noise));
                out = unsharp(work, 1.0f, 0.55f, 4);
                break;
            }
            case OLD_PHOTO: {
                Px work = median3(src);
                work = denoise(work, 2, Math.max(18f, 2.6f * noise));
                work = stretch(work, 1.0f, 99.0f, true, 1.0f);
                work = unsharp(work, 1.2f, 0.9f, 3);
                out = vibrance(work, 0.18f);
                break;
            }
            case NATURAL:
            default: {
                // denoise as hard as the photo needs, then sharpen only real edges
                Px work = keepTexture(src, denoise(src, 2, Math.max(8f, Math.min(32f, 2.2f * noise))), 0.25f);
                work = stretch(work, 0.3f, 99.7f, false, 0.55f);
                work = unsharp(work, 1.0f, 0.65f, Math.max(3, Math.round(noise)));
                out = vibrance(work, 0.08f);
                break;
            }
        }
        return Px.mix(base, out, strength);
    }

    /** Picks the mode that fits the photo best, with a one-line reason. */
    public static Mode suggest(ImageStats s) {
        if (s.meanL < 0.26f) return Mode.NIGHT_FIX;
        boolean noTrueBlacksOrWhites = s.darkFrac < 0.02f && s.brightFrac < 0.02f;
        if ((s.meanSat < 0.12f && s.stdL < 0.17f) || (s.stdL < 0.12f && noTrueBlacksOrWhites && s.meanSat < 0.3f)) return Mode.OLD_PHOTO;
        if (s.longSide < UPSCALE_BELOW || s.sharpness < 60f) return Mode.HD_BOOST;
        return Mode.NATURAL;
    }

    public static String suggestReason(ImageStats s) {
        switch (suggest(s)) {
            case NIGHT_FIX: return "This photo is dark - Night Fix will lift it.";
            case OLD_PHOTO: return "Looks faded - Old Photo will restore it.";
            case HD_BOOST:
                return s.longSide < UPSCALE_BELOW
                        ? "Small photo (" + s.longSide + " px) - HD Boost will upscale it."
                        : "Looks a little soft - HD Boost will sharpen it.";
            default: return "Looks good - Natural will just polish it.";
        }
    }

    // ---------------------------------------------------------------- building blocks

    /**
     * Estimates sensor noise (std-dev in 0..255 units) from the median absolute
     * high-pass residual of brightness. Robust to edges because it uses the median.
     */
    public static float estimateNoise(Px src) {
        Px s = src; // full resolution: noise is a per-pixel property
        int w = s.w, h = s.h;
        if (w < 3 || h < 3) return 0;
        int[] hist = new int[256];
        int n = 0;
        int step = Math.max(1, (w * h) / 400_000); // sample at most ~400k pixels
        for (int i = w + 1; i < w * h - w - 1; i += step) {
            int x = i % w;
            if (x == 0 || x == w - 1) continue;
            int sum = 0;
            for (int dy = -w; dy <= w; dy += w)
                for (int dx = -1; dx <= 1; dx++) sum += Px.luma(s.p[i + dy + dx]);
            int res = Math.abs(Px.luma(s.p[i]) - Math.round(sum / 9f));
            hist[Math.min(255, res)]++;
            n++;
        }
        int acc = 0, med = 0;
        for (int v = 0; v < 256; v++) {
            acc += hist[v];
            if (acc * 2 >= n) { med = v; break; }
        }
        return 1.4826f * med / 0.943f;
    }

    /** Edge-preserving denoise (bilateral filter). sigmaRange is in 0..255 colour units. */
    public static Px denoise(Px src, int radius, float sigmaRange) {
        int w = src.w, h = src.h;
        int[] in = src.p;
        Px out = new Px(w, h);
        float[] rangeW = new float[256];
        for (int d = 0; d < 256; d++) rangeW[d] = (float) Math.exp(-(d * d) / (2.0 * sigmaRange * sigmaRange));
        int k = 2 * radius + 1;
        float[] spatial = new float[k * k];
        float sigmaS = Math.max(1f, radius * 0.75f);
        for (int dy = -radius; dy <= radius; dy++)
            for (int dx = -radius; dx <= radius; dx++)
                spatial[(dy + radius) * k + dx + radius] = (float) Math.exp(-(dx * dx + dy * dy) / (2.0 * sigmaS * sigmaS));
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                int c = in[y * w + x];
                int cr = Px.r(c), cg = Px.g(c), cb = Px.b(c);
                float sr = 0, sg = 0, sb = 0, sw = 0;
                for (int dy = -radius; dy <= radius; dy++) {
                    int yy = y + dy;
                    if (yy < 0) yy = 0; else if (yy >= h) yy = h - 1;
                    int row = yy * w;
                    int srow = (dy + radius) * k + radius;
                    for (int dx = -radius; dx <= radius; dx++) {
                        int xx = x + dx;
                        if (xx < 0) xx = 0; else if (xx >= w) xx = w - 1;
                        int n = in[row + xx];
                        int nr = Px.r(n), ng = Px.g(n), nb = Px.b(n);
                        int d = (Math.abs(nr - cr) + Math.abs(ng - cg) + Math.abs(nb - cb)) / 3;
                        float wt = spatial[srow + dx] * rangeW[d];
                        sr += nr * wt;
                        sg += ng * wt;
                        sb += nb * wt;
                        sw += wt;
                    }
                }
                out.p[y * w + x] = Px.pack(Px.a(c), Px.clamp(sr / sw), Px.clamp(sg / sw), Px.clamp(sb / sw));
            }
        }
        return out;
    }

    /** Adds back a fraction of the fine detail removed by denoising, so skin does not look waxy. */
    public static Px keepTexture(Px original, Px denoised, float amount) {
        Px out = new Px(original.w, original.h);
        for (int i = 0; i < original.p.length; i++) {
            int o = original.p[i], d = denoised.p[i];
            out.p[i] = Px.pack(Px.a(o), Math.round(Px.r(d) + amount * (Px.r(o) - Px.r(d))),
                    Math.round(Px.g(d) + amount * (Px.g(o) - Px.g(d))), Math.round(Px.b(d) + amount * (Px.b(o) - Px.b(d))));
        }
        return out;
    }

    /** 3x3 median per channel: removes dust specks and thin scratches. */
    public static Px median3(Px src) {
        int w = src.w, h = src.h;
        Px out = new Px(w, h);
        int[] rr = new int[9], gg = new int[9], bb = new int[9];
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                int i = 0;
                for (int dy = -1; dy <= 1; dy++) {
                    int yy = Math.min(h - 1, Math.max(0, y + dy));
                    for (int dx = -1; dx <= 1; dx++) {
                        int xx = Math.min(w - 1, Math.max(0, x + dx));
                        int n = src.p[yy * w + xx];
                        rr[i] = Px.r(n);
                        gg[i] = Px.g(n);
                        bb[i] = Px.b(n);
                        i++;
                    }
                }
                out.p[y * w + x] = Px.pack(Px.a(src.p[y * w + x]), med9(rr), med9(gg), med9(bb));
            }
        }
        return out;
    }

    private static int med9(int[] v) {
        for (int i = 1; i < 9; i++) {
            int t = v[i], j = i - 1;
            while (j >= 0 && v[j] > t) { v[j + 1] = v[j]; j--; }
            v[j + 1] = t;
        }
        return v[4];
    }

    /**
     * Levels stretch between two percentiles. perChannel=true also removes colour casts
     * (good for night and old photos); false keeps colours and only fixes contrast.
     */
    public static Px stretch(Px src, float lowPct, float highPct, boolean perChannel, float strength) {
        int[][] hist = new int[4][256];
        for (int c : src.p) {
            hist[0][Px.r(c)]++;
            hist[1][Px.g(c)]++;
            hist[2][Px.b(c)]++;
            hist[3][Px.luma(c)]++;
        }
        int n = src.p.length;
        int[] lo = new int[4], hi = new int[4];
        for (int ch = 0; ch < 4; ch++) {
            lo[ch] = percentile(hist[ch], n, lowPct);
            hi[ch] = percentile(hist[ch], n, highPct);
            if (hi[ch] - lo[ch] < 32) { // nearly flat channel: do not blow it up
                lo[ch] = Math.max(0, Math.min(lo[ch], 0));
                hi[ch] = 255;
            }
        }
        int[][] lut = new int[3][256];
        for (int ch = 0; ch < 3; ch++) {
            int l = perChannel ? lo[ch] : lo[3];
            int hgh = perChannel ? hi[ch] : hi[3];
            float scale = 255f / Math.max(1, hgh - l);
            for (int v = 0; v < 256; v++) {
                float target = (v - l) * scale;
                lut[ch][v] = Px.clamp(v + strength * (target - v));
            }
        }
        Px out = new Px(src.w, src.h);
        for (int i = 0; i < n; i++) {
            int c = src.p[i];
            out.p[i] = Px.pack(Px.a(c), lut[0][Px.r(c)], lut[1][Px.g(c)], lut[2][Px.b(c)]);
        }
        return out;
    }

    private static int percentile(int[] hist, int n, float pct) {
        long target = (long) Math.ceil(n * pct / 100.0);
        long acc = 0;
        for (int v = 0; v < 256; v++) {
            acc += hist[v];
            if (acc >= target) return v;
        }
        return 255;
    }

    /** Brightens shadows with a luma gamma (gamma below 1 = brighter), keeping colours. */
    public static Px liftShadows(Px src, float gamma) {
        float[] ratio = new float[256];
        for (int l = 0; l < 256; l++) {
            float nl = (float) (255 * Math.pow(l / 255.0, gamma));
            ratio[l] = l == 0 ? 1f : Math.min(3f, nl / l);
        }
        Px out = new Px(src.w, src.h);
        for (int i = 0; i < src.p.length; i++) {
            int c = src.p[i];
            int l = Px.luma(c);
            float k = ratio[l];
            int add = l == 0 ? Math.round(255 * (float) Math.pow(1 / 255.0, gamma)) : 0;
            out.p[i] = Px.pack(Px.a(c), Px.clamp(Px.r(c) * k + add), Px.clamp(Px.g(c) * k + add), Px.clamp(Px.b(c) * k + add));
        }
        return out;
    }

    /** Separable Gaussian blur of the three colour channels. */
    public static Px blur(Px src, float sigma) {
        int w = src.w, h = src.h;
        int radius = Math.max(1, (int) Math.ceil(sigma * 2.5f));
        float[] kern = new float[2 * radius + 1];
        float sum = 0;
        for (int i = -radius; i <= radius; i++) {
            kern[i + radius] = (float) Math.exp(-(i * i) / (2.0 * sigma * sigma));
            sum += kern[i + radius];
        }
        for (int i = 0; i < kern.length; i++) kern[i] /= sum;
        float[] tr = new float[w * h], tg = new float[w * h], tb = new float[w * h];
        for (int y = 0; y < h; y++) {
            int row = y * w;
            for (int x = 0; x < w; x++) {
                float r = 0, g = 0, b = 0;
                for (int k = -radius; k <= radius; k++) {
                    int xx = Math.min(w - 1, Math.max(0, x + k));
                    int c = src.p[row + xx];
                    float wt = kern[k + radius];
                    r += Px.r(c) * wt;
                    g += Px.g(c) * wt;
                    b += Px.b(c) * wt;
                }
                tr[row + x] = r;
                tg[row + x] = g;
                tb[row + x] = b;
            }
        }
        Px out = new Px(w, h);
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                float r = 0, g = 0, b = 0;
                for (int k = -radius; k <= radius; k++) {
                    int yy = Math.min(h - 1, Math.max(0, y + k));
                    int j = yy * w + x;
                    float wt = kern[k + radius];
                    r += tr[j] * wt;
                    g += tg[j] * wt;
                    b += tb[j] * wt;
                }
                out.p[y * w + x] = Px.pack(Px.a(src.p[y * w + x]), Px.clamp(r), Px.clamp(g), Px.clamp(b));
            }
        }
        return out;
    }

    /**
     * Unsharp mask on brightness only (no colour fringes). threshold skips tiny
     * differences so flat skin and sky stay smooth.
     */
    public static Px unsharp(Px src, float sigma, float amount, int threshold) {
        Px bl = blur(src, sigma);
        Px out = new Px(src.w, src.h);
        for (int i = 0; i < src.p.length; i++) {
            int c = src.p[i];
            int d = Px.luma(c) - Px.luma(bl.p[i]);
            if (Math.abs(d) <= threshold) {
                out.p[i] = c;
                continue;
            }
            int add = Math.round(d * amount);
            out.p[i] = Px.pack(Px.a(c), Px.r(c) + add, Px.g(c) + add, Px.b(c) + add);
        }
        return out;
    }

    /** Local contrast on mid-tones ("clarity"), radius scales with the photo. */
    public static Px clarity(Px src, float amount) {
        float sigma = Math.max(3f, Math.max(src.w, src.h) / 120f);
        Px bl = blur(src, sigma);
        Px out = new Px(src.w, src.h);
        for (int i = 0; i < src.p.length; i++) {
            int c = src.p[i];
            int l = Px.luma(c);
            float mid = 1f - Math.abs(l - 128) / 128f; // strongest in mid-tones
            int add = Math.round((l - Px.luma(bl.p[i])) * amount * mid);
            out.p[i] = Px.pack(Px.a(c), Px.r(c) + add, Px.g(c) + add, Px.b(c) + add);
        }
        return out;
    }

    /** Raises saturation of dull colours more than already-vivid ones (protects skin). */
    public static Px vibrance(Px src, float amount) {
        Px out = new Px(src.w, src.h);
        for (int i = 0; i < src.p.length; i++) {
            int c = src.p[i];
            int r = Px.r(c), g = Px.g(c), b = Px.b(c);
            int mx = Math.max(r, Math.max(g, b)), mn = Math.min(r, Math.min(g, b));
            float sat = mx == 0 ? 0 : (mx - mn) / (float) mx;
            float k = 1f + amount * (1f - sat);
            float l = Px.luma(c);
            out.p[i] = Px.pack(Px.a(c), Px.clamp(l + (r - l) * k), Px.clamp(l + (g - l) * k), Px.clamp(l + (b - l) * k));
        }
        return out;
    }

    /** 2x upscale with Catmull-Rom bicubic interpolation. */
    public static Px upscale2x(Px src) {
        int w = src.w, h = src.h, nw = w * 2, nh = h * 2;
        // horizontal pass into float planes
        float[][] tmp = new float[3][nw * h];
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < nw; x++) {
                float fx = (x + 0.5f) / 2f - 0.5f;
                int ix = (int) Math.floor(fx);
                float t = fx - ix;
                float[] wts = cubic(t);
                float r = 0, g = 0, b = 0;
                for (int k = -1; k <= 2; k++) {
                    int xx = Math.min(w - 1, Math.max(0, ix + k));
                    int c = src.p[y * w + xx];
                    float wt = wts[k + 1];
                    r += Px.r(c) * wt;
                    g += Px.g(c) * wt;
                    b += Px.b(c) * wt;
                }
                tmp[0][y * nw + x] = r;
                tmp[1][y * nw + x] = g;
                tmp[2][y * nw + x] = b;
            }
        }
        Px out = new Px(nw, nh);
        for (int y = 0; y < nh; y++) {
            float fy = (y + 0.5f) / 2f - 0.5f;
            int iy = (int) Math.floor(fy);
            float[] wts = cubic(fy - iy);
            int srcRow = Math.min(h - 1, Math.max(0, iy));
            for (int x = 0; x < nw; x++) {
                float r = 0, g = 0, b = 0;
                for (int k = -1; k <= 2; k++) {
                    int yy = Math.min(h - 1, Math.max(0, iy + k));
                    int j = yy * nw + x;
                    float wt = wts[k + 1];
                    r += tmp[0][j] * wt;
                    g += tmp[1][j] * wt;
                    b += tmp[2][j] * wt;
                }
                out.p[y * nw + x] = Px.pack(Px.a(src.p[srcRow * w + Math.min(w - 1, x / 2)]), Px.clamp(r), Px.clamp(g), Px.clamp(b));
            }
        }
        return out;
    }

    private static float[] cubic(float t) {
        float t2 = t * t, t3 = t2 * t;
        return new float[]{
                -0.5f * t3 + t2 - 0.5f * t,
                1.5f * t3 - 2.5f * t2 + 1f,
                -1.5f * t3 + 2f * t2 + 0.5f * t,
                0.5f * t3 - 0.5f * t2
        };
    }
}
