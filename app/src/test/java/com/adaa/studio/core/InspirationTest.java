package com.adaa.studio.core;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.util.HashSet;

import org.junit.Test;

public class InspirationTest {

    @Test
    public void placeWithTypeWhoAndStyle() {
        Inspiration.Result r = Inspiration.build("  Hampi ", "monument", "couple", "golden hour");
        assertEquals("Hampi monument", r.title);
        assertEquals("#hampi", r.hashtags.get(0));
        assertTrue(r.hashtags.contains("#hampidiaries"));
        assertTrue(r.hashtags.contains("#couplegoals"));
        assertTrue(r.hashtags.contains("#goldenhour"));
        assertTrue(r.hashtags.size() <= 15);
        assertEquals("no duplicate tags", r.hashtags.size(), new HashSet<>(r.hashtags).size());
        assertEquals("monument", r.adaaPlace);
        boolean ig = false, yt = false, pin = false;
        for (Inspiration.Search s : r.searches) {
            assertTrue(s.url, s.url.startsWith("https://"));
            assertFalse(s.url, s.url.contains(" "));
            ig |= s.app.equals("Instagram");
            yt |= s.app.equals("YouTube");
            pin |= s.app.equals("Pinterest");
        }
        assertTrue(ig && yt && pin);
        assertTrue(r.searches.get(0).query.contains("Hampi"));
        assertTrue(r.searches.get(0).query.contains("reels"));
    }

    @Test
    public void typeOnlyAndEmptyInput() {
        Inspiration.Result cafe = Inspiration.build("", "cafe", null, null);
        assertEquals("Cafe", cafe.title);
        assertEquals("cafe", cafe.adaaPlace);
        assertTrue(cafe.hashtags.contains("#cafevibes"));
        Inspiration.Result none = Inspiration.build(null, null, null, null);
        assertFalse(none.searches.isEmpty());
        assertEquals("Travel", none.title);
    }

    @Test
    public void placeAlreadyNamesTheType() {
        Inspiration.Result r = Inspiration.build("Goa beach", "beach", "friends", "candid");
        assertEquals("Goa beach", r.title);
        assertEquals("#goabeach", r.hashtags.get(0));
        assertTrue(r.hashtags.contains("#squadgoals"));
    }

    @Test
    public void urlsAreEncodedAndTagsClean() {
        assertEquals("marinedrive", Inspiration.tag("Marine Drive!"));
        assertEquals("https://www.youtube.com/results?search_query=caf%C3%A9+%26+books", Inspiration.youtube("café & books"));
        assertEquals("https://www.instagram.com/explore/tags/coorg/", Inspiration.instagramTag("coorg"));
        assertEquals("mountain", Inspiration.build("Coorg", "jungle", null, null).adaaPlace);
        assertEquals("monument", Inspiration.build("Amer Fort", null, null, null).adaaPlace);
    }
}
