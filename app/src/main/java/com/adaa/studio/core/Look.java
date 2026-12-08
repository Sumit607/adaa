package com.adaa.studio.core;

/**
 * A colour look: used both for the editor's sliders and for the colour-grade presets.
 * All values are 0 at "no change".
 */
public final class Look {
    public float exposure;     // stops, -1..1
    public float contrast;     // -0.5..0.5
    public float highlights;   // -1..1
    public float shadows;      // -1..1
    public float saturation;   // -1..1 (-1 = black and white)
    public float vibrance;     // -1..1
    public float warmth;       // -1..1
    public float tint;         // -1..1 (+ = magenta, - = green)
    public float fade;         // 0..0.35, lifts the blacks
    public float vignette;     // 0..1
    public float grain;        // 0..1
    public float[] shadowTone = {0, 0, 0};    // added to shadows (r,g,b, roughly -0.2..0.2)
    public float[] highlightTone = {0, 0, 0}; // added to highlights
    public boolean mono;
    public boolean protectSkin = true;

    public Look copy() {
        Look l = new Look();
        l.exposure = exposure; l.contrast = contrast; l.highlights = highlights; l.shadows = shadows;
        l.saturation = saturation; l.vibrance = vibrance; l.warmth = warmth; l.tint = tint;
        l.fade = fade; l.vignette = vignette; l.grain = grain;
        l.shadowTone = shadowTone.clone(); l.highlightTone = highlightTone.clone();
        l.mono = mono; l.protectSkin = protectSkin;
        return l;
    }

    public boolean isIdentity() {
        return exposure == 0 && contrast == 0 && highlights == 0 && shadows == 0 && saturation == 0
                && vibrance == 0 && warmth == 0 && tint == 0 && fade == 0 && vignette == 0 && grain == 0
                && !mono && shadowTone[0] == 0 && shadowTone[1] == 0 && shadowTone[2] == 0
                && highlightTone[0] == 0 && highlightTone[1] == 0 && highlightTone[2] == 0;
    }

    /** Apply the look; strength 0..1 fades it in. */
    public Px apply(Px src, float strength) {
        if (strength <= 0.001f || isIdentity()) return src;
        Px out = new Px(src.w, src.h);
        float expMul = (float) Math.pow(2, exposure);
        float cx = src.w / 2f, cy = src.h / 2f;
        float maxD2 = cx * cx + cy * cy;
        float[] c = new float[3];
        for (int y = 0; y < src.h; y++) {
            for (int x = 0; x < src.w; x++) {
                int i = y * src.w + x;
                int px = src.p[i];
                int r0 = Px.r(px), g0 = Px.g(px), b0 = Px.b(px);
                boolean skin = protectSkin && ImageStats.isSkin(r0, g0, b0);
                float colorK = skin ? 0.45f : 1f;
                c[0] = r0 / 255f * expMul;
                c[1] = g0 / 255f * expMul;
                c[2] = b0 / 255f * expMul;

                // white balance
                c[0] *= 1f + 0.12f * warmth * colorK;
                c[2] *= 1f - 0.12f * warmth * colorK;
                c[1] *= 1f - 0.08f * tint * colorK;

                // highlights and shadows
                float l = lum(c);
                float hw = smooth(0.45f, 1f, l), sw = 1f - smooth(0f, 0.55f, l);
                float d = 0.28f * (highlights * hw + shadows * sw);
                c[0] += d; c[1] += d; c[2] += d;

                // contrast around mid grey
                if (contrast != 0) for (int k = 0; k < 3; k++) c[k] = (c[k] - 0.5f) * (1f + contrast) + 0.5f;

                // saturation and vibrance
                l = lum(c);
                float mx = Math.max(c[0], Math.max(c[1], c[2])), mn = Math.min(c[0], Math.min(c[1], c[2]));
                float sat = mx <= 0 ? 0 : (mx - mn) / mx;
                float satK = 1f + (mono ? -1f : saturation) + vibrance * (1f - sat) * colorK;
                if (mono) satK = 0;
                for (int k = 0; k < 3; k++) c[k] = l + (c[k] - l) * Math.max(0f, satK);

                // split toning
                l = clamp01(lum(c));
                float sT = (1f - l) * (1f - l) * colorK, hT = l * l * colorK;
                for (int k = 0; k < 3; k++) c[k] += shadowTone[k] * sT + highlightTone[k] * hT;

                // fade (matte blacks)
                if (fade > 0) for (int k = 0; k < 3; k++) c[k] = fade + c[k] * (1f - fade * 0.9f);

                // vignette
                if (vignette > 0) {
                    float dx = x - cx, dy = y - cy;
                    float v = 1f - vignette * 0.55f * (float) Math.pow((dx * dx + dy * dy) / maxD2, 1.1);
                    for (int k = 0; k < 3; k++) c[k] *= v;
                }

                // film grain (deterministic, so previews do not flicker)
                if (grain > 0) {
                    int hsh = (x * 73856093) ^ (y * 19349663);
                    hsh ^= hsh >>> 13;
                    hsh *= 0x5bd1e995;
                    hsh ^= hsh >>> 15;
                    float nz = ((hsh & 0xffff) / 65535f - 0.5f) * grain * 0.10f;
                    for (int k = 0; k < 3; k++) c[k] += nz;
                }

                int r = Px.clamp(c[0] * 255f), g = Px.clamp(c[1] * 255f), b = Px.clamp(c[2] * 255f);
                if (strength < 0.999f) {
                    r = Math.round(r0 + strength * (r - r0));
                    g = Math.round(g0 + strength * (g - g0));
                    b = Math.round(b0 + strength * (b - b0));
                }
                out.p[i] = Px.pack(Px.a(px), r, g, b);
            }
        }
        return out;
    }

    private static float lum(float[] c) {
        return 0.299f * c[0] + 0.587f * c[1] + 0.114f * c[2];
    }

    private static float clamp01(float v) {
        return v < 0 ? 0 : (v > 1 ? 1 : v);
    }

    private static float smooth(float e0, float e1, float x) {
        float t = clamp01((x - e0) / (e1 - e0));
        return t * t * (3 - 2 * t);
    }
}
