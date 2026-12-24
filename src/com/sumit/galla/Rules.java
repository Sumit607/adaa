package com.sumit.galla;

import java.util.*;
import java.util.regex.Pattern;

/** What counts as a payment. Comes from rules.txt, which updates from the web without a new install. */
public final class Rules {
    private static final String[] NEED = {"amt", "balance", "in", "out", "notyet", "promo", "ref", "who1", "who2", "who3", "header", "brand", "generic"};
    public static volatile Rules now;
    private final Map<String, Pattern> p = new HashMap<String, Pattern>();
    public final List<String> sms, chat;
    public final Map<String, String> names = new HashMap<String, String>();

    /** Throws if anything is missing or malformed, so a bad download can never replace good rules. */
    public Rules(String text) {
        if (!text.startsWith("galla-rules")) throw new IllegalArgumentException("not rules");
        Map<String, String> m = new HashMap<String, String>();
        for (String l : text.split("\r?\n")) { int i = l.indexOf('='); if (i > 0) m.put(l.substring(0, i), l.substring(i + 1)); }
        for (String k : NEED) {
            int f = k.equals("header") ? 0 : Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE | (k.startsWith("who") ? Pattern.MULTILINE : 0);
            p.put(k, Pattern.compile(m.get(k), f));
        }
        sms = Arrays.asList(m.get("sms").split(",")); chat = Arrays.asList(m.get("chat").split(","));
        for (String n : m.get("names").split(",")) names.put(n.substring(0, n.indexOf(':')), n.substring(n.indexOf(':') + 1));
    }
    public Pattern get(String k) { return p.get(k); }
    public boolean isChat(String pkg) { for (String c : chat) if (pkg.equals(c) || pkg.startsWith(c + ".")) return true; return false; }
}
