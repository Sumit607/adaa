package com.sumit.galla;

import java.util.regex.*;

/** Decides whether a notification says money came IN, and how much. */
public final class Parser {
    public static final class Result { public boolean ok, sent, hasAmount; public long paise; public String payer = "", ref = "", why = ""; }

    private static Matcher m(String k, String s) { return Rules.now.get(k).matcher(s); }
    private static Result no(Result r, String why) { r.why = why; return r; }

    public static Result parse(String title, String text) {
        title = clean(title); text = clean(text);
        String all = title + "\n" + text;
        Result r = new Result();
        r.hasAmount = m("amt", all).find();
        if (!r.hasAmount) return no(r, "No amount");
        Matcher f = m("ref", all);
        if (f.find()) r.ref = f.group(1);
        if (m("notyet", all).find()) return no(r, "A request, or not completed");
        boolean in = m("in", all).find(), out = m("out", all).find();
        if (!in && !out) return no(r, "Does not say money was received");
        if (r.ref.length() == 0 && m("promo", all).find()) return no(r, "Looks like an offer or bill");
        // The app writes the title; the text can carry a note typed by the payer. Trust the title first.
        long p = m("in", title).find() ? amountNear("in", title) : 0;
        if (p > 0 ? m("out", title).find() : out) {
            r.paise = amountNear("out", all); r.sent = r.paise > 0;
            return no(r, "Money going out");
        }
        if (p <= 0) p = amountNear("in", all);
        if (p <= 0) return no(r, "Could not read the amount");
        r.paise = p; r.payer = who(all); r.ok = true;
        return r;
    }
    /** The amount closest to the word that says money moved, ignoring balances. */
    private static long amountNear(String word, String s) {
        s = m("balance", s).replaceAll(" ");
        Matcher c = m(word, s), a = m("amt", s);
        boolean w = c.find(); int cs = w ? c.start() : 0, ce = w ? c.end() : 0, bestD = Integer.MAX_VALUE; long best = 0;
        while (a.find()) {
            int d = Math.max(0, a.start() >= ce ? a.start() - ce : cs - a.end());
            if (d < bestD) { long v = paise(a); if (v > 0) { best = v; bestD = d; } }
        }
        return best;
    }
    private static long paise(Matcher a) {
        try {
            java.math.BigDecimal d = new java.math.BigDecimal((a.group(1) != null ? a.group(1) : a.group(2)).replace(",", "")).movePointRight(2);
            return d.precision() - d.scale() > 13 ? 0 : d.longValue();
        } catch (Exception e) { return 0; }
    }
    private static String who(String s) {
        for (String k : new String[]{"who1", "who2", "who3"}) {
            Matcher a = m(k, s);
            if (!a.find()) continue;
            String n = a.group(1).trim().replaceAll("[\\s.,:;-]+$", "");
            if (n.length() < 2 || m("amt", n).find() || !n.matches(".*\\p{L}.*") || n.matches("(?i).*(x{2,}\\d+|\\*{2,}).*")) continue;
            return n;
        }
        return "";
    }
    static String clean(String s) {
        if (s == null) return "";
        s = java.text.Normalizer.normalize(s, java.text.Normalizer.Form.NFKC);
        StringBuilder b = new StringBuilder();
        for (char ch : s.toCharArray()) {
            int t = Character.getType(ch);
            if (ch >= 0x966 && ch <= 0x96F) b.append((char) ('0' + ch - 0x966));
            else if (t == Character.SPACE_SEPARATOR) b.append(' ');
            else if (t != Character.FORMAT) b.append(ch);
        }
        return b.toString().trim();
    }
    /** Finds the SMS sender and text, whichever way the messaging app lays them out. */
    public static String[] sms(String title, String body) {
        String t = clean(title).replaceAll("\\s*[(\\[][^)\\]]*[)\\]]", "").replaceAll("(?i)[\\s\\-:|]*\\bsim ?[12]\\b[\\s\\-:|]*", "").trim();
        if (t.length() == 0 || m("generic", t).matches()) {
            int i = body.indexOf(':');
            if (i > 0 && i < 30) return new String[]{body.substring(0, i).trim(), body.substring(i + 1).trim()};
        }
        return new String[]{t, body};
    }
    /** Anyone can text "Rs 5000 credited" from an ordinary number. Only registered bank or business sender IDs are believed. */
    public static boolean trustedSms(String s) {
        s = clean(s);
        if (s.replaceAll("[\\s()+-]", "").matches("[0-9]{7,15}")) return false;
        Matcher a = m("header", s);
        return a.matches() ? !"P".equals(a.group(1)) : m("brand", s).find();
    }
}
