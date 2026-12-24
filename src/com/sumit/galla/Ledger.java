package com.sumit.galla;

import java.util.List;

/** One payment often arrives three ways: UPI app, bank app and bank SMS. This joins them so it is announced once. */
public final class Ledger {
    public static final long WINDOW = 3 * 60 * 1000L;
    public static final class Pay {
        public long id, paise, time;
        public String payer = "", app = "", pkg = "", ref = "", sources = "";
        public int kind;   // 0 received, 1 test, 2 sent from this phone
    }
    /** @return the earlier payment this is a second copy of, or null when it is new. recent = oldest first. */
    public static Pay sameAs(List<Pay> recent, Pay in, String source) {
        if (in.ref.length() > 0)
            for (Pay p : recent) if (p.kind == in.kind && p.ref.equals(in.ref) && p.paise == in.paise) return p;
        for (Pay p : recent) {
            if (p.paise != in.paise || p.kind != in.kind || Math.abs(in.time - p.time) > WINDOW) continue;
            if (has(p, source)) {                                          // same app told us twice: two payments...
                boolean refsClash = p.ref.length() > 0 && in.ref.length() > 0;
                if (!refsClash && in.payer.equals(p.payer) && Math.abs(in.time - p.time) < 3000) return p;  // ...unless it only refreshed its alert
                continue;
            }
            if (p.ref.length() > 0 && in.ref.length() > 0) continue;       // different bank references: two payments
            return p;
        }
        return null;
    }
    /** Same SMS seen twice, even if one copy was cut short. */
    public static boolean sameText(String a, String b) {
        return a.equals(b) || Math.min(a.length(), b.length()) >= 40 && (a.startsWith(b) || b.startsWith(a));
    }
    public static boolean has(Pay p, String source) { return ("\n" + p.sources + "\n").contains("\n" + source + "\n"); }
}
