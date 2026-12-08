package com.adaa.studio.core;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/** The colour-grade presets (grouped in packs) and the engine that suggests the right ones for a photo. */
public final class Grades {

    public static final class Grade {
        public final String id, name, pack, about;
        public final Look look;
        public final boolean trending;

        Grade(String id, String name, String pack, String about, boolean trending, Look look) {
            this.id = id;
            this.name = name;
            this.pack = pack;
            this.about = about;
            this.trending = trending;
            this.look = look;
        }
    }

    public static final class Suggestion {
        public final Grade grade;
        public final float score;
        public final String reason;

        Suggestion(Grade grade, float score, String reason) {
            this.grade = grade;
            this.score = score;
            this.reason = reason;
        }
    }

    public static final List<Grade> ALL;

    static {
        List<Grade> g = new ArrayList<>();
        // Golden
        g.add(new Grade("warm_film", "Warm Film", "Golden", "Warmer tones, softer highlights, fine grain.", true,
                look(new Init() { @Override public void set(Look l) { l.warmth = .45f; l.contrast = .08f; l.highlights = -.25f; l.fade = .05f; l.grain = .35f; l.saturation = -.05f;
                    l.shadowTone = t(.02f, 0, -.03f); l.highlightTone = t(.04f, .02f, -.02f); } })));
        g.add(new Grade("honey", "Honey", "Golden", "Glowing amber light, open shadows.", false,
                look(new Init() { @Override public void set(Look l) { l.warmth = .6f; l.tint = .1f; l.saturation = .05f; l.shadows = .2f; l.contrast = .05f;
                    l.highlightTone = t(.06f, .04f, -.03f); } })));
        g.add(new Grade("sunset_glow", "Sunset Glow", "Golden", "Pink-orange sky, punchy colour, soft vignette.", false,
                look(new Init() { @Override public void set(Look l) { l.warmth = .5f; l.tint = .2f; l.vibrance = .3f; l.contrast = .12f; l.vignette = .35f;
                    l.highlightTone = t(.07f, .02f, 0); l.shadowTone = t(.02f, -.01f, .04f); } })));
        // Moody
        g.add(new Grade("teal_orange", "Teal & Orange", "Moody", "Cinema look: teal shadows, warm skin.", true,
                look(new Init() { @Override public void set(Look l) { l.contrast = .15f; l.saturation = .05f; l.vignette = .3f;
                    l.shadowTone = t(-.05f, .02f, .07f); l.highlightTone = t(.07f, .02f, -.05f); } })));
        g.add(new Grade("cinematic_fade", "Cinematic Fade", "Moody", "Muted colour, matte blacks, film grain.", false,
                look(new Init() { @Override public void set(Look l) { l.contrast = .1f; l.fade = .12f; l.saturation = -.2f; l.highlights = -.3f; l.vignette = .4f; l.grain = .2f;
                    l.shadowTone = t(-.02f, .01f, .04f); } })));
        g.add(new Grade("monsoon_blue", "Monsoon Blue", "Moody", "Cool, rainy-day blues and soft contrast.", false,
                look(new Init() { @Override public void set(Look l) { l.warmth = -.45f; l.saturation = -.15f; l.fade = .06f; l.highlights = -.2f; l.contrast = .05f;
                    l.shadowTone = t(-.03f, 0, .06f); } })));
        // Clean
        g.add(new Grade("bright_airy", "Bright Airy", "Clean", "Light and clean, brighter shadows.", true,
                look(new Init() { @Override public void set(Look l) { l.exposure = .25f; l.shadows = .35f; l.highlights = -.2f; l.contrast = -.08f; l.saturation = -.1f;
                    l.warmth = .05f; l.fade = .03f; } })));
        g.add(new Grade("soft_pastel", "Soft Pastel", "Clean", "Low contrast, gentle pastel colours.", false,
                look(new Init() { @Override public void set(Look l) { l.exposure = .15f; l.contrast = -.15f; l.saturation = -.25f; l.fade = .1f; l.tint = .1f;
                    l.highlightTone = t(.03f, 0, .04f); l.shadowTone = t(.02f, .03f, .04f); } })));
        g.add(new Grade("crisp_natural", "Crisp Natural", "Clean", "True colours with a little extra pop.", false,
                look(new Init() { @Override public void set(Look l) { l.contrast = .1f; l.vibrance = .25f; l.highlights = -.15f; l.shadows = .15f; } })));
        // Desi Rich
        g.add(new Grade("wedding_gold", "Wedding Gold", "Desi Rich", "Rich golds and reds, warm glow.", true,
                look(new Init() { @Override public void set(Look l) { l.warmth = .35f; l.vibrance = .3f; l.contrast = .12f; l.vignette = .25f;
                    l.highlightTone = t(.06f, .04f, -.02f); l.shadowTone = t(.03f, 0, -.02f); } })));
        g.add(new Grade("festive_red", "Festive Red", "Desi Rich", "Deep reds and marigold, festival energy.", false,
                look(new Init() { @Override public void set(Look l) { l.vibrance = .35f; l.saturation = .12f; l.contrast = .12f; l.warmth = .15f; l.vignette = .2f;
                    l.highlightTone = t(.05f, .01f, -.01f); } })));
        g.add(new Grade("royal_jewel", "Royal Jewel", "Desi Rich", "Deep jewel tones and a regal contrast.", false,
                look(new Init() { @Override public void set(Look l) { l.contrast = .2f; l.saturation = .18f; l.vignette = .35f; l.highlights = -.15f;
                    l.shadowTone = t(0, 0, .05f); l.highlightTone = t(.04f, .03f, 0); } })));
        // Vintage
        g.add(new Grade("faded_90s", "Faded 90s", "Vintage", "Faded film, warm cast, heavy grain.", true,
                look(new Init() { @Override public void set(Look l) { l.fade = .18f; l.saturation = -.2f; l.warmth = .25f; l.tint = .1f; l.contrast = -.05f; l.grain = .5f;
                    l.highlightTone = t(.03f, .02f, -.04f); } })));
        g.add(new Grade("kodak_warm", "Classic Film", "Vintage", "Warm film colours with natural skin.", false,
                look(new Init() { @Override public void set(Look l) { l.warmth = .35f; l.contrast = .12f; l.saturation = .1f; l.grain = .3f;
                    l.highlightTone = t(.05f, .03f, -.03f); l.shadowTone = t(0, .02f, -.02f); } })));
        g.add(new Grade("bw_classic", "B&W Classic", "Vintage", "Black and white with strong contrast.", false,
                look(new Init() { @Override public void set(Look l) { l.mono = true; l.contrast = .22f; l.grain = .35f; l.vignette = .3f; } })));
        ALL = Collections.unmodifiableList(g);
    }

    public static final List<String> PACKS = Arrays.asList("Golden", "Moody", "Clean", "Desi Rich", "Vintage");

    public static Grade byId(String id) {
        for (Grade g : ALL) if (g.id.equals(id)) return g;
        return null;
    }

    /**
     * Rank all grades for this photo. placeHint is optional (e.g. "beach", "cafe", "wedding")
     * and comes from the Shot Card the user is shooting.
     */
    public static List<Suggestion> suggest(ImageStats s, String placeHint, int max) {
        boolean golden = s.warmth > 0.06f && s.meanL > 0.3f && s.meanL < 0.78f;
        boolean low = s.meanL < 0.3f;
        boolean bright = s.meanL > 0.6f;
        boolean green = s.greenFrac > 0.2f;
        boolean blue = s.blueFrac > 0.2f;
        boolean festive = s.redFrac + s.goldFrac > 0.08f;
        boolean people = s.skinFrac > 0.05f;
        boolean dull = s.meanSat < 0.18f;
        boolean punchy = s.stdL > 0.27f;
        boolean cool = s.warmth < 0f;
        String hint = placeHint == null ? "" : placeHint.toLowerCase();

        List<Suggestion> out = new ArrayList<>();
        for (Grade g : ALL) {
            Scorer sc = new Scorer();
            switch (g.id) {
                case "warm_film":
                    sc.add(golden, 3f, "golden light");
                    sc.add(people, 1f, "keeps skin warm and natural");
                    sc.add(blue, -1f, null);
                    sc.add(is(hint, "beach", "temple", "trip"), 1.5f, "made for " + hint + " shots");
                    break;
                case "honey":
                    sc.add(golden, 2.5f, "glowing warm light");
                    sc.add(people, 1.5f, "flattering on skin");
                    sc.add(low, -1f, null);
                    break;
                case "sunset_glow":
                    sc.add(golden, 2f, "warm evening tones");
                    sc.add(s.blueFrac > 0.12f, 0.5f, "turns the sky pink-orange");
                    sc.add(s.meanL < 0.5f && !low, 1f, "evening light");
                    sc.add(is(hint, "beach", "rooftop", "mountain"), 1.5f, "sunset spot");
                    break;
                case "teal_orange":
                    sc.add(blue, 2f, "sky and water turn teal");
                    sc.add(people, 1.5f, "skin stays warm against it");
                    sc.add(low, 1f, "city-night mood");
                    sc.add(is(hint, "street", "rooftop", "beach"), 1.5f, "cinematic " + hint + " look");
                    break;
                case "cinematic_fade":
                    sc.add(low, 2f, "moody low light");
                    sc.add(punchy, 1f, "strong contrast to tame");
                    sc.add(dull, 0.5f, "muted colours suit it");
                    sc.add(is(hint, "street", "rooftop", "cafe"), 1f, "film-still " + hint + " vibe");
                    break;
                case "monsoon_blue":
                    sc.add(blue, 1.5f, "lots of blue");
                    sc.add(cool, 2f, "cool, overcast light");
                    sc.add(golden, -2f, null);
                    sc.add(people && !cool, -0.5f, null);
                    break;
                case "bright_airy":
                    sc.add(bright, 2.5f, "already bright - keeps it airy");
                    sc.add(s.meanL > 0.45f && s.meanL <= 0.6f, 1f, "lifts the shadows");
                    sc.add(low, -2f, null);
                    sc.add(is(hint, "cafe", "home", "campus"), 1.5f, "clean " + hint + " aesthetic");
                    break;
                case "soft_pastel":
                    sc.add(bright, 1.5f, "light scene");
                    sc.add(dull, 1.5f, "soft colours already");
                    sc.add(festive, -1f, null);
                    sc.add(is(hint, "cafe", "garden"), 1f, "pastel " + hint + " feed");
                    break;
                case "crisp_natural":
                    sc.add(true, 1.5f, "safe all-rounder");
                    sc.add(green, 1.2f, "keeps greens fresh");
                    sc.add(is(hint, "mountain", "garden", "campus"), 1f, "true-to-life " + hint);
                    break;
                case "wedding_gold":
                    sc.add(festive, 3f, "rich reds and gold");
                    sc.add(s.goldFrac > 0.04f, 1f, "makes gold glow");
                    sc.add(people, 0.8f, "warm, glowing skin");
                    sc.add(is(hint, "wedding", "temple", "festival"), 2f, "made for " + hint + " photos");
                    break;
                case "festive_red":
                    sc.add(s.redFrac > 0.06f, 3f, "deep reds to bring out");
                    sc.add(festive, 1f, "festive colours");
                    sc.add(is(hint, "festival", "wedding"), 1.5f, hint + " energy");
                    break;
                case "royal_jewel":
                    sc.add(festive, 1.5f, "jewel-tone colours");
                    sc.add(low, 1f, "rich in low light");
                    sc.add(punchy, 1f, "strong contrast");
                    sc.add(is(hint, "monument", "wedding"), 1.5f, "regal " + hint + " look");
                    break;
                case "faded_90s":
                    sc.add(dull, 1.5f, "soft colours for a film look");
                    sc.add(s.meanL > 0.35f && s.meanL < 0.7f, 0.5f, "mid-tone scene");
                    sc.add(is(hint, "street", "cafe", "monument"), 1.5f, "retro " + hint + " vibe");
                    break;
                case "kodak_warm":
                    sc.add(green, 1f, "film greens");
                    sc.add(golden, 1f, "warm light");
                    sc.add(people, 1f, "classic film skin tones");
                    sc.add(is(hint, "monument", "mountain", "trip"), 1.5f, "timeless " + hint + " shot");
                    break;
                case "bw_classic":
                    sc.add(punchy, 2f, "strong contrast suits B&W");
                    sc.add(low, 1f, "hides low-light noise");
                    sc.add(dull, 1f, "colour adds little here");
                    sc.add(people, 0.5f, "timeless portrait");
                    break;
                default:
                    break;
            }
            if (g.trending) sc.add(true, 0.3f, null);
            out.add(new Suggestion(g, sc.score, sc.reason(g)));
        }
        Collections.sort(out, new java.util.Comparator<Suggestion>() { @Override public int compare(Suggestion a, Suggestion b) { return Float.compare(b.score, a.score); } });
        return out.subList(0, Math.min(Math.max(3, max), out.size()));
    }

    private static boolean is(String hint, String... any) {
        if (hint.isEmpty()) return false;
        for (String a : any) if (hint.equals(a)) return true;
        return false;
    }

    private static final class Scorer {
        float score;
        final List<String> why = new ArrayList<>();

        void add(boolean cond, float pts, String reason) {
            if (!cond) return;
            score += pts;
            if (reason != null && pts > 0) why.add(reason);
        }

        String reason(Grade g) {
            if (why.isEmpty()) return g.about;
            String r = why.size() == 1 ? why.get(0) : why.get(0) + ", " + why.get(1);
            return Character.toUpperCase(r.charAt(0)) + r.substring(1) + ".";
        }
    }

    private interface Init { void set(Look l); }

    private static Look look(Init init) {
        Look l = new Look();
        init.set(l);
        return l;
    }

    private static float[] t(float r, float g, float b) {
        return new float[]{r, g, b};
    }
}
