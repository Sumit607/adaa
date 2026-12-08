package com.adaa.studio.core;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Set;

/** Ranks Shot Cards for who is in the photo, where, what occasion, what outfit and what time it is. */
public final class Recommender {

    public static final class Query {
        public String subject;   // null = everyone
        public String place;     // null = anywhere
        public String occasion;  // null = any
        public String outfit;    // null = any
        public int hour = 12;    // 0..23, local time
        public String search;    // free text, optional
        public Set<String> saved = Collections.emptySet();
        public boolean trendingOnly;
    }

    public static final class Ranked {
        public final Shot shot;
        public final float score;
        public final List<String> reasons;

        Ranked(Shot shot, float score, List<String> reasons) {
            this.shot = shot;
            this.score = score;
            this.reasons = reasons;
        }

        public String why() {
            return reasons.isEmpty() ? "" : String.join(" · ", reasons);
        }
    }

    private Recommender() {}

    public static String lightNow(int hour) {
        if ((hour >= 6 && hour <= 8) || (hour >= 16 && hour <= 18)) return Shot.GOLDEN;
        if (hour >= 19 || hour <= 5) return Shot.NIGHT;
        return Shot.DAY;
    }

    public static List<Ranked> rank(Collection<Shot> shots, Query q) {
        String nowLight = lightNow(q.hour);
        String[] words = q.search == null ? new String[0] : q.search.toLowerCase().trim().split("\\s+");
        List<Ranked> out = new ArrayList<>();
        for (Shot s : shots) {
            if (q.subject != null && !q.subject.equals(s.subject)) continue;
            if (q.trendingOnly && !s.trending) continue;
            float score = 0;
            List<String> why = new ArrayList<>();
            if (words.length > 0 && !words[0].isEmpty()) {
                String text = s.searchText();
                int hits = 0;
                for (String w : words) if (text.contains(w)) hits++;
                if (hits == 0) continue;
                score += 3f * hits / words.length;
                why.add("matches your search");
            }
            if (q.place != null) {
                if (s.places.contains(q.place)) {
                    score += 3f;
                    why.add("great at a " + q.place);
                } else {
                    score -= 1f;
                }
            }
            if (q.occasion != null) {
                if (s.occasions.contains(q.occasion)) {
                    score += 2f;
                    why.add("fits " + q.occasion);
                } else {
                    score -= 0.5f;
                }
            }
            if (q.outfit != null && s.outfits.contains(q.outfit)) {
                score += 1.5f;
                why.add("works with " + q.outfit);
            }
            if (s.light.equals(nowLight)) {
                score += 1f;
                why.add(nowLight.equals(Shot.GOLDEN) ? "golden hour now" : nowLight.equals(Shot.NIGHT) ? "made for night" : "good for daylight");
            } else if (s.light.equals(Shot.GOLDEN) && nowLight.equals(Shot.NIGHT)) {
                score -= 0.5f;
            } else if (s.light.equals(Shot.INDOOR) || s.light.equals(Shot.ANY)) {
                score += 0.3f;
            }
            if (s.trending) {
                score += 1f;
                why.add("trending");
            }
            if (q.saved.contains(s.id)) score += 0.5f;
            out.add(new Ranked(s, score, why));
        }
        // stable sort keeps the library's hand-picked order among ties
        Collections.sort(out, new java.util.Comparator<Ranked>() { @Override public int compare(Ranked a, Ranked b) { return Float.compare(b.score, a.score); } });
        return out;
    }
}
