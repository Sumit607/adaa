package com.adaa.studio.core;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.Test;

public class ShotLibraryTest {

    @Test
    public void everyShotCardIsComplete() {
        List<Shot> all = ShotLibrary.all();
        assertTrue("library too small: " + all.size(), all.size() >= 40);
        Set<String> ids = new HashSet<>();
        Set<String> places = new HashSet<>(Arrays.asList(ShotLibrary.PLACES));
        Set<String> occasions = new HashSet<>(Arrays.asList(ShotLibrary.OCCASIONS));
        Set<String> outfits = new HashSet<>(Arrays.asList(ShotLibrary.OUTFITS));
        for (Shot s : all) {
            assertTrue("duplicate id " + s.id, ids.add(s.id));
            assertTrue(s.id + " needs 3 steps", s.steps.size() >= 3);
            assertFalse(s.id + " angle", s.angle.isEmpty());
            assertFalse(s.id + " framing", s.framing.isEmpty());
            assertFalse(s.id + " outfit tip", s.outfitTip.isEmpty());
            assertFalse(s.id + " light tip", s.lightTip.isEmpty());
            assertNotNull(s.id + " has unknown grade " + s.gradeId, Grades.byId(s.gradeId));
            assertFalse(s.id + " needs a pose outline", s.figures.isEmpty());
            assertFalse(s.id + " needs a place", s.places.isEmpty());
            for (String p : s.places) assertTrue(s.id + " unknown place " + p, places.contains(p));
            for (String o : s.occasions) assertTrue(s.id + " unknown occasion " + o, occasions.contains(o));
            for (String o : s.outfits) assertTrue(s.id + " unknown outfit " + o, outfits.contains(o));
            for (Pose.Figure f : s.figures) {
                assertTrue(s.id + " figure off-frame", f.cx >= 0 && f.cx <= 1);
                assertTrue(s.id + " figure scale", f.scale > 0.2f && f.scale <= 1f);
            }
            if (s.subject.equals(Shot.COUPLE) || s.subject.equals(Shot.FRIENDS)) assertEquals(s.id, 2, s.figures.size());
            if (s.subject.equals(Shot.GROUP)) assertTrue(s.id, s.figures.size() >= 3);
            if (s.subject.equals(Shot.MEN) || s.subject.equals(Shot.WOMEN)) assertEquals(s.id, 1, s.figures.size());
        }
    }

    @Test
    public void everySubjectIsWellCovered() {
        Map<String, Integer> count = new HashMap<>();
        for (Shot s : ShotLibrary.all()) count.merge(s.subject, 1, Integer::sum);
        for (String subject : ShotLibrary.SUBJECTS) {
            assertTrue(subject + " has only " + count.get(subject), count.getOrDefault(subject, 0) >= 7);
        }
        int multi = count.get(Shot.COUPLE) + count.get(Shot.FRIENDS) + count.get(Shot.GROUP);
        assertTrue("couples and groups should be at least 25%", multi * 4 >= ShotLibrary.all().size());
    }

    @Test
    public void indianOutfitsAndPlacesAreCovered() {
        int indian = 0;
        for (Shot s : ShotLibrary.all()) {
            boolean ethnic = s.outfits.contains("saree") || s.outfits.contains("kurta") || s.outfits.contains("lehenga") || s.outfits.contains("sherwani");
            boolean place = s.places.contains("temple") || s.places.contains("monument") || s.places.contains("wedding");
            if (ethnic || place || s.occasions.contains("festival")) indian++;
        }
        assertTrue("India-first content too thin: " + indian, indian * 10 >= ShotLibrary.all().size() * 4);
    }

    @Test
    public void posesAreInsideTheirBox() {
        for (Pose p : Pose.values()) {
            for (int j = 0; j < Pose.JOINTS; j++) {
                assertTrue(p + " x", p.x(j, false) >= 0 && p.x(j, false) <= 100);
                assertTrue(p + " y", p.y(j) >= 0 && p.y(j) <= 200);
                assertEquals(100 - p.x(j, false), p.x(j, true), 0.001);
            }
            assertTrue(p + " bottom", p.bottom() > 140);
        }
    }
}
