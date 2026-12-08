package com.adaa.studio.core;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** A Shot Card: one photo idea plus exactly how to recreate it. */
public final class Shot {
    public static final String MEN = "men", WOMEN = "women", COUPLE = "couple", FRIENDS = "friends", GROUP = "group";
    public static final String GOLDEN = "golden", DAY = "day", NIGHT = "night", INDOOR = "indoor", ANY = "any";

    public final String id, subject, title;
    public final List<String> places = new ArrayList<>();
    public final List<String> occasions = new ArrayList<>();
    public final List<String> outfits = new ArrayList<>();
    public String light = ANY;
    public boolean trending;
    public final List<String> steps = new ArrayList<>();
    public String angle = "", framing = "", outfitTip = "", lightTip = "", gradeId = "crisp_natural", format = "Single post", reelIdea = "";
    public final List<Pose.Figure> figures = new ArrayList<>();

    Shot(String id, String subject, String title) {
        this.id = id;
        this.subject = subject;
        this.title = title;
    }

    // fluent setters used by ShotLibrary
    Shot at(String... p) { places.addAll(Arrays.asList(p)); return this; }
    Shot occ(String... o) { occasions.addAll(Arrays.asList(o)); return this; }
    Shot wear(String... o) { outfits.addAll(Arrays.asList(o)); return this; }
    Shot light(String l) { light = l; return this; }
    Shot trend() { trending = true; return this; }
    Shot steps(String... s) { steps.addAll(Arrays.asList(s)); return this; }
    Shot angle(String a) { angle = a; return this; }
    Shot frame(String f) { framing = f; return this; }
    Shot outfitTip(String t) { outfitTip = t; return this; }
    Shot lightTip(String t) { lightTip = t; return this; }
    Shot grade(String g) { gradeId = g; return this; }
    Shot format(String f) { format = f; return this; }
    Shot reel(String r) { reelIdea = r; return this; }
    Shot fig(Pose p, float cx, float scale, boolean mirror) { figures.add(new Pose.Figure(p, cx, scale, mirror)); return this; }

    public String subjectLabel() {
        switch (subject) {
            case MEN: return "Men";
            case WOMEN: return "Women";
            case COUPLE: return "Couple";
            case FRIENDS: return "2 friends";
            default: return "Group";
        }
    }

    /** Lower-case text used by search. */
    public String searchText() {
        return (title + " " + subject + " " + String.join(" ", places) + " " + String.join(" ", occasions) + " "
                + String.join(" ", outfits) + " " + light + " " + angle + " " + outfitTip).toLowerCase();
    }
}
