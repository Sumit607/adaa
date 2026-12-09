package com.adaa.studio.core;

import java.io.UnsupportedEncodingException;
import java.net.URLEncoder;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Builds Instagram / YouTube / Pinterest searches and hashtags for a place the user types
 * ("Hampi", "Goa beach", "Coorg") plus the kind of place, who is in the photo and the style.
 * The app opens these searches in the Instagram, YouTube or Pinterest app - it never copies
 * other people's posts into Adaa.
 */
public final class Inspiration {

    public static final String[] PLACE_TYPES = {"beach", "cafe", "mountain", "monument", "jungle", "temple", "street",
            "rooftop", "lake", "waterfall", "desert", "garden", "palace", "hill station"};
    public static final String[] WHO = {"solo girl", "solo boy", "couple", "friends", "group", "family"};
    public static final String[] STYLES = {"aesthetic", "candid", "cinematic", "traditional", "golden hour", "night"};

    /** One search the user can open. */
    public static final class Search {
        public final String app;    // "Instagram", "YouTube", "Pinterest"
        public final String label;  // what the user sees
        public final String query;  // the words searched
        public final String url;    // opens in the app if installed, else the browser

        Search(String app, String label, String query, String url) {
            this.app = app;
            this.label = label;
            this.query = query;
            this.url = url;
        }
    }

    public static final class Result {
        public final String title;
        public final List<Search> searches;
        public final List<String> hashtags;
        public final String adaaPlace;   // closest Shot Card place, for "ideas in Adaa"

        Result(String title, List<Search> searches, List<String> hashtags, String adaaPlace) {
            this.title = title;
            this.searches = searches;
            this.hashtags = hashtags;
            this.adaaPlace = adaaPlace;
        }

        public String hashtagLine() {
            return String.join(" ", hashtags);
        }
    }

    private Inspiration() {}

    /**
     * @param where     free text the user typed, e.g. "Hampi" or "Marine Drive" (may be empty)
     * @param placeType one of PLACE_TYPES or null
     * @param who       one of WHO or null
     * @param style     one of STYLES or null
     */
    public static Result build(String where, String placeType, String who, String style) {
        String w = clean(where);
        String type = placeType == null ? "" : placeType;
        String st = style == null ? "aesthetic" : style;
        String person = who == null ? "" : who;
        if (w.isEmpty() && type.isEmpty()) type = "travel";

        // "Hampi" + "monument" -> "Hampi"; "" + "cafe" -> "cafe"; "Coorg" + "jungle" -> "Coorg jungle"
        String subject = w.isEmpty() ? type : (type.isEmpty() || w.toLowerCase(Locale.ROOT).contains(type) ? w : w + " " + type);
        String forWho = person.isEmpty() ? "" : " " + person;

        String photoQ = join(subject, st, "photoshoot", forWho.trim());
        String posesQ = join(subject, forWho.trim(), "photo poses ideas");
        String reelQ = join(subject, st, "reels");
        String shortsQ = join(subject, forWho.trim(), st, "photoshoot shorts");
        String vlogQ = join(subject, "cinematic reel transitions");
        String pinQ = join(subject, st, "photography poses", forWho.trim());

        List<Search> s = new ArrayList<>();
        s.add(new Search("Instagram", "Reels & posts on Instagram", reelQ, instagramSearch(reelQ)));
        String mainTag = tag(w.isEmpty() ? subject : w);
        if (!mainTag.isEmpty()) s.add(new Search("Instagram", "#" + mainTag + " on Instagram", "#" + mainTag, instagramTag(mainTag)));
        s.add(new Search("YouTube", "Photoshoot Shorts on YouTube", shortsQ, youtube(shortsQ)));
        s.add(new Search("YouTube", "Pose ideas on YouTube", posesQ, youtube(posesQ)));
        s.add(new Search("YouTube", "Reel transitions on YouTube", vlogQ, youtube(vlogQ)));
        s.add(new Search("Pinterest", "Photo ideas on Pinterest", pinQ, pinterest(pinQ)));
        s.add(new Search("Instagram", "Photoshoots on Instagram", photoQ, instagramSearch(photoQ)));

        return new Result(Character.toUpperCase(subject.charAt(0)) + subject.substring(1), s,
                hashtags(w, type, person, st), adaaPlace(type, w));
    }

    /** Up to 15 hashtags: the place's own tags first, then the kind of place, people and style. */
    static List<String> hashtags(String where, String type, String who, String style) {
        Set<String> t = new LinkedHashSet<>();
        String base = tag(where);
        if (!base.isEmpty()) {
            t.add(base);
            for (String suf : new String[]{"diaries", "clicks", "vibes", "photography", "trip", "gram"}) t.add(base + suf);
        }
        String ty = tag(type);
        if (!ty.isEmpty() && !ty.equals("travel")) {
            t.add(ty + "vibes");
            t.add(ty + "photography");
            t.add(ty + "aesthetic");
        }
        switch (who) {
            case "couple": t.add("couplegoals"); t.add("couplephotography"); break;
            case "friends": t.add("friendsforever"); t.add("squadgoals"); break;
            case "group": t.add("squad"); t.add("groupphoto"); break;
            case "family": t.add("familytime"); break;
            case "solo girl": t.add("girlsthattravel"); break;
            case "solo boy": t.add("menstyle"); break;
            default: break;
        }
        String s = tag(style);
        if (!s.isEmpty()) t.add(s.equals("goldenhour") ? "goldenhour" : s + "photography");
        t.add("instagood");
        t.add("reelsinstagram");
        t.add("incredibleindia");
        List<String> out = new ArrayList<>();
        for (String x : t) {
            if (out.size() == 15) break;
            out.add("#" + x);
        }
        return out;
    }

    /** Closest Adaa Shot Card place for a place type. */
    static String adaaPlace(String type, String where) {
        String w = where.toLowerCase(Locale.ROOT);
        switch (type) {
            case "beach": case "lake": return "beach";
            case "cafe": return "cafe";
            case "mountain": case "hill station": case "waterfall": case "jungle": return "mountain";
            case "monument": case "palace": case "desert": return "monument";
            case "temple": return "temple";
            case "street": return "street";
            case "rooftop": return "rooftop";
            case "garden": return "garden";
            default:
                if (w.contains("beach") || w.contains("goa")) return "beach";
                if (w.contains("cafe") || w.contains("coffee")) return "cafe";
                if (w.contains("fort") || w.contains("mahal") || w.contains("palace")) return "monument";
                if (w.contains("temple") || w.contains("mandir")) return "temple";
                return null;
        }
    }

    // ---------------------------------------------------------------- URLs

    public static String instagramTag(String tag) {
        return "https://www.instagram.com/explore/tags/" + tag + "/";
    }

    public static String instagramSearch(String q) {
        return "https://www.instagram.com/explore/search/keyword/?q=" + enc(q);
    }

    public static String youtube(String q) {
        return "https://www.youtube.com/results?search_query=" + enc(q);
    }

    public static String pinterest(String q) {
        return "https://www.pinterest.com/search/pins/?q=" + enc(q);
    }

    // ---------------------------------------------------------------- helpers

    /** Lower-case letters and digits only (keeps Hindi and other scripts' letters). */
    public static String tag(String s) {
        if (s == null) return "";
        StringBuilder b = new StringBuilder();
        for (char c : s.toLowerCase(Locale.ROOT).toCharArray()) if (Character.isLetterOrDigit(c)) b.append(c);
        return b.toString();
    }

    static String clean(String s) {
        return s == null ? "" : s.trim().replaceAll("\\s+", " ");
    }

    private static String join(String... parts) {
        StringBuilder b = new StringBuilder();
        for (String p : parts) {
            if (p == null || p.trim().isEmpty()) continue;
            if (b.length() > 0) b.append(' ');
            b.append(p.trim());
        }
        return b.toString();
    }

    private static String enc(String q) {
        try {
            return URLEncoder.encode(q, "UTF-8");
        } catch (UnsupportedEncodingException e) {
            throw new IllegalStateException(e);
        }
    }
}
