package com.sumit.galla;

import android.content.*;
import android.os.PowerManager;
import java.util.*;

/** Every alert, from an app or an SMS, ends up here: decide, save once, speak once. */
final class Inbox {
    private static final LinkedHashMap<String, Long> seen = new LinkedHashMap<String, Long>() {
        @Override protected boolean removeEldestEntry(Map.Entry<String, Long> e) { return size() > 400; }
    };
    static synchronized void sms(Context c, String from, String body) {
        from = from == null ? "" : from; long now = System.currentTimeMillis();
        Store.prefs(c).edit().putLong("lastAt", now).putString("lastApp", "SMS from " + from).apply();
        // the same SMS arrives here directly and again as the messaging app's alert, whose text may be cut short
        String k = "sms|" + Parser.clean(body).replaceAll("\\s+", " ").replaceAll("(\\.\\.\\.|\u2026)$", "");
        for (Map.Entry<String, Long> e : seen.entrySet()) if (now - e.getValue() < 120000 && e.getKey().startsWith("sms|") && Ledger.sameText(e.getKey(), k)) return;
        seen.put(k, now);
        decide(c, "SMS from " + from, from, "sms", "", body, Parser.trustedSms(from) ? "" : "SMS is not from a bank sender ID", false);
    }
    static synchronized void alert(Context c, String app, String pkg, String title, String body, long when, boolean test) {
        if (seen.put(pkg + "|" + title + "|" + when + "|" + body, when) != null) return;
        decide(c, app, app, pkg, title, body, "", test);
    }
    /** A payment passed on by the linked phone. */
    static synchronized void linked(Context c, org.json.JSONObject o) {
        long now = System.currentTimeMillis(); String id = "link|" + o.optString("i");
        if (seen.put(id, now) != null) return;
        Ledger.Pay p = new Ledger.Pay();
        p.paise = o.optLong("p"); p.payer = o.optString("w"); p.ref = o.optString("r"); p.app = o.optString("a"); p.kind = o.optInt("k") == 1 ? 1 : 0; p.pkg = "link";
        long t = o.optLong("t"); p.time = t > now || t <= 0 ? now : t;
        if (p.paise <= 0) return;
        Store.prefs(c).edit().putLong("linkHeard", now).apply();
        save(c, p, "link", now - p.time < 15 * 60000L ? null : "Listed only: it arrived late from the linked phone");
    }
    private static void decide(Context c, String shown, String app, String src, String title, String body, String block, boolean test) {
        Parser.Result r = Parser.parse(title, body);
        if (!r.hasAmount) return;
        Store st = Store.get(c);
        if ((r.ok || r.sent) && block.length() > 0) { r.ok = r.sent = false; r.why = block; }
        if (!r.ok && !r.sent) { android.util.Log.i("Galla", "skipped from " + src + ": " + r.why); st.skipped(shown, (title + "\n" + body).trim(), r.why); Listener.changed(); return; }
        Ledger.Pay p = new Ledger.Pay();
        p.paise = r.paise; p.payer = r.payer; p.ref = r.ref; p.app = app; p.pkg = src; p.kind = test ? 1 : r.sent ? 2 : 0; p.time = System.currentTimeMillis();
        save(c, p, src.equals("sms") ? "sms|" + app : src, null);
    }
    private static void save(Context c, Ledger.Pay p, String source, String hush) {
        boolean fresh = Store.get(c).record(p, source);
        android.util.Log.i("Galla", (p.kind == 2 ? "sent" : "payment") + " new=" + fresh + " paise=" + p.paise + " from " + p.pkg);
        if (fresh) {
            SharedPreferences s = Store.prefs(c);
            if (!p.pkg.equals("link")) Link.send(c, p);
            if (hush != null) Speaker.note(c, hush);
            else if (p.kind == 1 || s.getBoolean("on", true) && (p.kind != 2 || s.getBoolean("sayout", true))) {
                ((PowerManager) c.getSystemService(Context.POWER_SERVICE)).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "galla:say").acquire(40000);
                Speaker.get(c).say(p);
            } else Speaker.note(c, "Kept quiet: turned off in Settings");
            Web.check(c, null);
        }
        Listener.changed();
    }
}
