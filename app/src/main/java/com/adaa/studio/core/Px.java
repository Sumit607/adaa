package com.adaa.studio.core;

/**
 * A plain ARGB pixel buffer. All image maths in Adaa runs on this class so it
 * works (and is tested) on any JVM, not only on Android.
 */
public final class Px {
    public final int w;
    public final int h;
    public final int[] p;

    public Px(int w, int h) {
        this(w, h, new int[w * h]);
    }

    public Px(int w, int h, int[] p) {
        if (w <= 0 || h <= 0) throw new IllegalArgumentException("empty image");
        if (p.length != w * h) throw new IllegalArgumentException("size mismatch");
        this.w = w;
        this.h = h;
        this.p = p;
    }

    public Px copy() {
        return new Px(w, h, p.clone());
    }

    public static int a(int c) { return c >>> 24; }
    public static int r(int c) { return (c >> 16) & 0xff; }
    public static int g(int c) { return (c >> 8) & 0xff; }
    public static int b(int c) { return c & 0xff; }

    public static int clamp(int v) {
        return v < 0 ? 0 : (v > 255 ? 255 : v);
    }

    public static int clamp(float v) {
        int i = Math.round(v);
        return i < 0 ? 0 : (i > 255 ? 255 : i);
    }

    public static int pack(int a, int r, int g, int b) {
        return (a << 24) | (clamp(r) << 16) | (clamp(g) << 8) | clamp(b);
    }

    /** Rec. 601 luma, 0..255. */
    public static int luma(int c) {
        return (r(c) * 299 + g(c) * 587 + b(c) * 114) / 1000;
    }

    /** Blend two same-sized images: result = from + t * (to - from). */
    public static Px mix(Px from, Px to, float t) {
        if (from.w != to.w || from.h != to.h) throw new IllegalArgumentException("size mismatch");
        if (t >= 0.999f) return to;
        Px out = new Px(from.w, from.h);
        for (int i = 0; i < from.p.length; i++) {
            int x = from.p[i], y = to.p[i];
            out.p[i] = pack(a(y),
                    Math.round(r(x) + t * (r(y) - r(x))),
                    Math.round(g(x) + t * (g(y) - g(x))),
                    Math.round(b(x) + t * (b(y) - b(x))));
        }
        return out;
    }

    /** Nearest-neighbour downscale so the long side is at most maxSide (used for fast analysis). */
    public Px shrink(int maxSide) {
        int longSide = Math.max(w, h);
        if (longSide <= maxSide) return this;
        float s = maxSide / (float) longSide;
        int nw = Math.max(1, Math.round(w * s)), nh = Math.max(1, Math.round(h * s));
        Px out = new Px(nw, nh);
        for (int y = 0; y < nh; y++) {
            int sy = Math.min(h - 1, (int) (y / s));
            for (int x = 0; x < nw; x++) {
                out.p[y * nw + x] = p[sy * w + Math.min(w - 1, (int) (x / s))];
            }
        }
        return out;
    }

    /** Centre crop to an aspect ratio (width / height). Returns this when already at the ratio. */
    public Px cropToRatio(float ratio) {
        float cur = w / (float) h;
        int nw = w, nh = h;
        if (Math.abs(cur - ratio) < 0.005f) return this;
        if (cur > ratio) nw = Math.max(1, Math.round(h * ratio));
        else nh = Math.max(1, Math.round(w / ratio));
        int x0 = (w - nw) / 2, y0 = (h - nh) / 2;
        Px out = new Px(nw, nh);
        for (int y = 0; y < nh; y++) System.arraycopy(p, (y + y0) * w + x0, out.p, y * nw, nw);
        return out;
    }
}
