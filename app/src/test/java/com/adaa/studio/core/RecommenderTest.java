package com.adaa.studio.core;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.util.Collections;
import java.util.List;

import org.junit.Test;

public class RecommenderTest {

    private static Recommender.Query q(String subject) {
        Recommender.Query q = new Recommender.Query();
        q.subject = subject;
        return q;
    }

    @Test
    public void subjectFilterIsStrict() {
        for (String subject : ShotLibrary.SUBJECTS) {
            List<Recommender.Ranked> r = Recommender.rank(ShotLibrary.all(), q(subject));
            assertFalse(subject, r.isEmpty());
            for (Recommender.Ranked x : r) assertEquals(subject, x.shot.subject);
        }
        assertEquals(ShotLibrary.all().size(), Recommender.rank(ShotLibrary.all(), q(null)).size());
    }

    @Test
    public void placeAndOccasionWin() {
        Recommender.Query q = q(Shot.COUPLE);
        q.place = "beach";
        q.occasion = "date";
        Recommender.Ranked top = Recommender.rank(ShotLibrary.all(), q).get(0);
        assertTrue(top.shot.places.contains("beach"));
        assertTrue(top.shot.occasions.contains("date"));
        assertTrue(top.why().contains("beach"));
    }

    @Test
    public void everyPlaceHasAtLeastOneIdea() {
        for (String place : ShotLibrary.PLACES) {
            Recommender.Query q = q(null);
            q.place = place;
            assertTrue(place, Recommender.rank(ShotLibrary.all(), q).get(0).shot.places.contains(place));
        }
    }

    @Test
    public void nightRanksNightShotsHigher() {
        Recommender.Query q = q(Shot.MEN);
        q.hour = 21;
        assertEquals(Shot.NIGHT, Recommender.lightNow(21));
        Recommender.Ranked top = Recommender.rank(ShotLibrary.all(), q).get(0);
        assertEquals(Shot.NIGHT, top.shot.light);
        assertEquals(Shot.GOLDEN, Recommender.lightNow(17));
        assertEquals(Shot.DAY, Recommender.lightNow(12));
    }

    @Test
    public void searchFindsSareeAtTemple() {
        Recommender.Query q = q(null);
        q.search = "saree temple";
        List<Recommender.Ranked> r = Recommender.rank(ShotLibrary.all(), q);
        assertFalse(r.isEmpty());
        assertTrue(r.get(0).shot.searchText().contains("saree"));
        assertTrue(r.get(0).shot.searchText().contains("temple"));
        q.search = "zzzz-nothing";
        assertTrue(Recommender.rank(ShotLibrary.all(), q).isEmpty());
    }

    @Test
    public void trendingOnlyAndSaved() {
        Recommender.Query q = q(null);
        q.trendingOnly = true;
        for (Recommender.Ranked r : Recommender.rank(ShotLibrary.all(), q)) assertTrue(r.shot.trending);
        Recommender.Query s = q(Shot.WOMEN);
        String last = Recommender.rank(ShotLibrary.all(), s).get(5).shot.id;
        float before = score(Recommender.rank(ShotLibrary.all(), s), last);
        s.saved = Collections.singleton(last);
        assertEquals(before + 0.5f, score(Recommender.rank(ShotLibrary.all(), s), last), 0.001f);
    }

    private static float score(List<Recommender.Ranked> r, String id) {
        for (Recommender.Ranked x : r) if (x.shot.id.equals(id)) return x.score;
        throw new AssertionError(id);
    }
}
