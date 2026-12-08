package com.adaa.studio.core;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;

import org.junit.Test;

public class ImageEngineTest {

    // ---------------------------------------------------------------- synthetic test scenes

    /** Sky gradient, a skin-tone face, sharp black/white bars and a flat grey patch. */
    static Px scene(int w, int h) {
        Px p = new Px(w, h);
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                int c;
                float fx = x / (float) w, fy = y / (float) h;
                float dx = (fx - 0.3f) / 0.14f, dy = (fy - 0.45f) / 0.2f;
                if (dx * dx + dy * dy < 1) c = Px.pack(255, 196, 140, 112);                 // face
                else if (fx > 0.6f && fy > 0.2f && fy < 0.5f) c = ((x / 6) % 2 == 0) ? 0xff181818 : 0xffe8e8e8; // bars
                else if (fx > 0.6f && fy > 0.6f && fy < 0.9f) c = 0xff808080;                 // flat patch
                else c = Px.pack(255, 90 + (int) (60 * fy), 140 + (int) (60 * fy), 210);        // sky
                p.p[y * w + x] = c;
            }
        }
        return p;
    }

    static Px addNoise(Px src, float sigma, long seed) {
        Random rnd = new Random(seed);
        Px out = new Px(src.w, src.h);
        for (int i = 0; i < src.p.length; i++) {
            int c = src.p[i];
            int n = (int) Math.round(rnd.nextGaussian() * sigma);
            out.p[i] = Px.pack(255, Px.r(c) + n, Px.g(c) + n, Px.b(c) + n);
        }
        return out;
    }

    static Px solid(int w, int h, int r, int g, int b) {
        Px p = new Px(w, h);
        for (int i = 0; i < p.p.length; i++) p.p[i] = Px.pack(255, r, g, b);
        return p;
    }

    /** Std-dev of luma in the flat grey patch. */
    static double flatNoise(Px p) {
        double s = 0, s2 = 0;
        int n = 0;
        for (int y = (int) (p.h * 0.65f); y < p.h * 0.85f; y++)
            for (int x = (int) (p.w * 0.65f); x < p.w * 0.95f; x++) {
                int l = Px.luma(p.p[y * p.w + x]);
                s += l;
                s2 += l * l;
                n++;
            }
        double m = s / n;
        return Math.sqrt(s2 / n - m * m);
    }

    /** RMS horizontal gradient across the bar pattern = edge sharpness (drops when blurred). */
    static double barEdges(Px p) {
        double g = 0;
        int n = 0;
        for (int y = (int) (p.h * 0.25f); y < p.h * 0.45f; y++)
            for (int x = (int) (p.w * 0.62f); x < p.w * 0.98f; x++) {
                double d = Px.luma(p.p[y * p.w + x]) - Px.luma(p.p[y * p.w + x - 1]);
                g += d * d;
                n++;
            }
        return Math.sqrt(g / n);
    }

    static double psnr(Px a, Px b) {
        double se = 0;
        for (int i = 0; i < a.p.length; i++) {
            int x = a.p[i], y = b.p[i];
            double dr = Px.r(x) - Px.r(y), dg = Px.g(x) - Px.g(y), db = Px.b(x) - Px.b(y);
            se += (dr * dr + dg * dg + db * db) / 3;
        }
        double mse = se / a.p.length;
        return 10 * Math.log10(255.0 * 255.0 / Math.max(mse, 1e-9));
    }

    static double meanAbsDiff(Px a, Px b) {
        double d = 0;
        for (int i = 0; i < a.p.length; i++) {
            d += Math.abs(Px.r(a.p[i]) - Px.r(b.p[i])) + Math.abs(Px.g(a.p[i]) - Px.g(b.p[i])) + Math.abs(Px.b(a.p[i]) - Px.b(b.p[i]));
        }
        return d / (3.0 * a.p.length);
    }

    // ---------------------------------------------------------------- enhance

    @Test
    public void denoiseRemovesNoiseButKeepsEdges() {
        Px clean = scene(320, 240);
        Px noisy = addNoise(clean, 14, 1);
        Px out = Enhancer.denoise(noisy, 2, 26f);
        assertTrue("noise " + flatNoise(noisy) + " -> " + flatNoise(out), flatNoise(out) < flatNoise(noisy) * 0.6);
        assertTrue("edges kept", barEdges(out) > barEdges(clean) * 0.75);
        assertTrue("closer to the clean image", psnr(out, clean) > psnr(noisy, clean) + 2);
    }

    @Test
    public void unsharpRestoresBlurredEdges() {
        Px blurred = Enhancer.blur(scene(320, 240), 1.4f);
        Px sharp = Enhancer.unsharp(blurred, 1.2f, 1.2f, 2);
        assertTrue(barEdges(sharp) > barEdges(blurred) * 1.15);
    }

    @Test
    public void naturalModeCleansSoftNoisyPhoto() {
        Px clean = scene(320, 240);
        Px bad = addNoise(Enhancer.blur(clean, 1.2f), 10, 2);
        Px out = Enhancer.enhance(bad, Enhancer.Mode.NATURAL, 1f);
        assertEquals(bad.w, out.w);
        assertTrue("less noise", flatNoise(out) < flatNoise(bad));
        assertTrue("sharper edges", barEdges(out) > barEdges(bad));
        ImageStats a = ImageStats.of(bad), b = ImageStats.of(out);
        assertTrue("brightness roughly kept", Math.abs(a.meanL - b.meanL) < 0.08f);
    }

    @Test
    public void naturalKeepsSkinTone() {
        Px face = solid(64, 64, 196, 140, 112);
        Px out = Enhancer.enhance(addNoise(face, 6, 3), Enhancer.Mode.NATURAL, 1f);
        float[] h0 = new float[3], h1 = new float[3];
        ImageStats.hsv(196, 140, 112, h0);
        int c = out.p[32 * 64 + 32];
        ImageStats.hsv(Px.r(c), Px.g(c), Px.b(c), h1);
        assertTrue("hue drift " + h0[0] + " -> " + h1[0], Math.abs(h0[0] - h1[0]) < 6);
    }

    @Test
    public void hdBoostUpscalesSmallPhotosBetterThanPixels() {
        Px truth = Enhancer.blur(scene(480, 360), 1.0f); // real photos have soft edges, not pixel-perfect bars
        Px small = new Px(240, 180);
        for (int y = 0; y < 180; y++)
            for (int x = 0; x < 240; x++) {
                // 2x2 box downscale
                int a = truth.p[(2 * y) * 480 + 2 * x], b = truth.p[(2 * y) * 480 + 2 * x + 1];
                int c = truth.p[(2 * y + 1) * 480 + 2 * x], d = truth.p[(2 * y + 1) * 480 + 2 * x + 1];
                small.p[y * 240 + x] = Px.pack(255, (Px.r(a) + Px.r(b) + Px.r(c) + Px.r(d)) / 4,
                        (Px.g(a) + Px.g(b) + Px.g(c) + Px.g(d)) / 4, (Px.b(a) + Px.b(b) + Px.b(c) + Px.b(d)) / 4);
            }
        Px up = Enhancer.upscale2x(small);
        assertEquals(480, up.w);
        assertEquals(360, up.h);
        Px nearest = new Px(480, 360);
        for (int y = 0; y < 360; y++) for (int x = 0; x < 480; x++) nearest.p[y * 480 + x] = small.p[(y / 2) * 240 + x / 2];
        assertTrue("bicubic beats pixel doubling", psnr(up, truth) > psnr(nearest, truth));
        Px hd = Enhancer.enhance(small, Enhancer.Mode.HD_BOOST, 1f);
        assertEquals(480, hd.w);
        assertTrue("HD Boost output is sharper than plain upscale", barEdges(hd) > barEdges(up));
        Px big = scene(1800, 1200);
        assertEquals("large photos are not upscaled", 1800, Enhancer.enhance(big.shrink(1800), Enhancer.Mode.HD_BOOST, 0.5f).w);
    }

    @Test
    public void nightFixBrightensDarkPhotos() {
        Px dark = addNoise(scene(200, 150), 4, 4);
        for (int i = 0; i < dark.p.length; i++) {
            int c = dark.p[i];
            dark.p[i] = Px.pack(255, Px.r(c) / 5, Px.g(c) / 5, Px.b(c) / 4);
        }
        ImageStats before = ImageStats.of(dark);
        assertEquals(Enhancer.Mode.NIGHT_FIX, Enhancer.suggest(before));
        ImageStats after = ImageStats.of(Enhancer.enhance(dark, Enhancer.Mode.NIGHT_FIX, 1f));
        assertTrue(before.meanL + " -> " + after.meanL, after.meanL > before.meanL + 0.15f);
    }

    @Test
    public void oldPhotoRemovesDustAndRestoresContrast() {
        Px faded = scene(200, 150);
        for (int i = 0; i < faded.p.length; i++) {
            int c = faded.p[i];
            int l = Px.luma(c);
            int v = 110 + (l - 128) / 4; // washed out, sepia-grey
            faded.p[i] = Px.pack(255, v + 12, v + 4, v - 6);
        }
        Random rnd = new Random(5);
        Set<Integer> dust = new HashSet<>();
        for (int k = 0; k < 120; k++) {
            int i = rnd.nextInt(faded.p.length);
            dust.add(i);
            faded.p[i] = 0xffffffff;
        }
        ImageStats before = ImageStats.of(faded);
        assertEquals(Enhancer.Mode.OLD_PHOTO, Enhancer.suggest(before));
        Px out = Enhancer.enhance(faded, Enhancer.Mode.OLD_PHOTO, 1f);
        assertTrue("contrast restored", ImageStats.of(out).stdL > before.stdL * 1.5f);
        int left = 0;
        for (int i : dust) if (Px.luma(out.p[i]) > 245) left++;
        assertTrue("dust left: " + left, left < dust.size() / 10);
    }

    @Test
    public void strengthZeroChangesNothing() {
        Px src = addNoise(scene(120, 90), 8, 6);
        for (Enhancer.Mode m : new Enhancer.Mode[]{Enhancer.Mode.NATURAL, Enhancer.Mode.NIGHT_FIX, Enhancer.Mode.OLD_PHOTO}) {
            assertArrayEquals(m.name(), src.p, Enhancer.enhance(src, m, 0f).p);
        }
    }

    @Test
    public void noiseEstimateTracksRealNoise() {
        Px clean = Enhancer.blur(scene(400, 300), 1f);
        assertTrue(Enhancer.estimateNoise(clean) < 3);
        float est = Enhancer.estimateNoise(addNoise(clean, 12, 9));
        assertTrue("estimated " + est, est > 8 && est < 16);
    }

    @Test
    public void suggestsHdForSmallSharpPhotos() {
        assertEquals(Enhancer.Mode.HD_BOOST, Enhancer.suggest(ImageStats.of(scene(400, 300))));
        assertTrue(Enhancer.suggestReason(ImageStats.of(scene(400, 300))).contains("400"));
    }

    @Test
    public void cropToInstagramRatios() {
        Px p = scene(400, 300);
        Px c45 = p.cropToRatio(4f / 5f);
        assertEquals(240, c45.w);
        assertEquals(300, c45.h);
        Px c916 = p.cropToRatio(9f / 16f);
        assertEquals(169, c916.w);
        Px c1 = scene(300, 400).cropToRatio(1f);
        assertEquals(300, c1.w);
        assertEquals(300, c1.h);
    }

    // ---------------------------------------------------------------- grades

    @Test
    public void allGradesAreDistinctAndVisible() {
        assertEquals(15, Grades.ALL.size());
        Set<String> ids = new HashSet<>();
        Px base = scene(160, 120);
        for (Grades.Grade g : Grades.ALL) {
            assertTrue(ids.add(g.id));
            assertTrue(g.name, Grades.PACKS.contains(g.pack));
            assertNotNull(Grades.byId(g.id));
            double d = meanAbsDiff(base, g.look.apply(base, 1f));
            assertTrue(g.name + " barely changes the photo: " + d, d > 2);
            assertTrue(g.name + " too strong: " + d, d < 70);
        }
    }

    @Test
    public void blackAndWhiteHasNoColour() {
        Px out = Grades.byId("bw_classic").look.apply(scene(80, 60), 1f);
        for (int c : out.p) {
            assertTrue(Math.abs(Px.r(c) - Px.g(c)) <= 6 && Math.abs(Px.g(c) - Px.b(c)) <= 6);
        }
    }

    @Test
    public void skinIsProtectedFromColourShifts() {
        Look teal = Grades.byId("teal_orange").look;
        Px skin = solid(8, 8, 196, 140, 112);
        Px wall = solid(8, 8, 150, 150, 150); // same-ish brightness, not skin
        Look unprotected = teal.copy();
        unprotected.protectSkin = false;
        double protectedShift = meanAbsDiff(skin, teal.apply(skin, 1f));
        double rawShift = meanAbsDiff(skin, unprotected.apply(skin, 1f));
        assertTrue(protectedShift + " vs " + rawShift, protectedShift < rawShift);
        assertTrue(meanAbsDiff(wall, teal.apply(wall, 1f)) > 0);
    }

    @Test
    public void lookStrengthFades() {
        Px base = scene(80, 60);
        Look l = Grades.byId("sunset_glow").look;
        double half = meanAbsDiff(base, l.apply(base, 0.5f)), full = meanAbsDiff(base, l.apply(base, 1f));
        assertTrue(half < full);
        assertTrue(base == l.apply(base, 0f));
        assertTrue(new Look().isIdentity());
    }

    private static List<String> top(Px img, String hint, int n) {
        List<Grades.Suggestion> s = Grades.suggest(ImageStats.of(img), hint, n);
        List<String> ids = new java.util.ArrayList<>();
        for (Grades.Suggestion x : s) {
            ids.add(x.grade.id);
            assertTrue(x.reason.length() > 5);
        }
        return ids;
    }

    @Test
    public void suggestionsMatchTheScene() {
        Px golden = solid(100, 100, 222, 150, 80);
        List<String> g = top(golden, null, 3);
        assertTrue(g.toString(), g.contains("warm_film") || g.contains("honey"));

        Px festive = solid(100, 100, 190, 25, 35);
        for (int i = 0; i < 4000; i++) festive.p[i] = Px.pack(255, 225, 185, 40); // gold band
        List<String> f = top(festive, null, 2);
        assertTrue(f.toString(), f.contains("wedding_gold") || f.contains("festive_red"));

        Px night = solid(100, 100, 30, 28, 40);
        List<String> n = top(night, null, 3);
        assertTrue(n.toString(), n.contains("cinematic_fade") || n.contains("bw_classic") || n.contains("royal_jewel"));

        Px sea = solid(100, 100, 50, 120, 200);
        assertTrue(top(sea, null, 3).contains("teal_orange"));

        Px neutral = solid(100, 100, 120, 120, 118);
        assertTrue(top(neutral, "wedding", 3).contains("wedding_gold"));
        assertEquals(3, Grades.suggest(ImageStats.of(neutral), null, 1).size());
    }
}
