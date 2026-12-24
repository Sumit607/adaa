package com.sumit.galla;

import android.app.Notification;
import android.content.pm.ApplicationInfo;
import android.os.*;
import android.provider.Telephony;
import android.service.notification.*;

public class Listener extends NotificationListenerService {
    static volatile boolean connected; static volatile Runnable onChange;
    static final String TEST = "test";
    static void changed() { Runnable r = onChange; if (r != null) r.run(); }

    @Override public void onCreate() { super.onCreate(); Web.load(this); }
    @Override public void onListenerConnected() {
        connected = true; Speaker.get(this); Keep.start(this); Web.check(this, null);
        try {   // payments that arrived while the phone had Galla paused
            long from = Math.max(Store.prefs(this).getLong("lastAt", System.currentTimeMillis() - 60000), System.currentTimeMillis() - 10 * 60000L);
            StatusBarNotification[] a = getActiveNotifications();
            if (a != null) for (StatusBarNotification s : a) if (s.getPostTime() > from) onNotificationPosted(s);
        } catch (RuntimeException e) { android.util.Log.e("Galla", "catch up", e); }
        changed();
    }
    @Override public void onListenerDisconnected() { connected = false; changed(); }
    @Override public void onDestroy() { connected = false; super.onDestroy(); }
    @Override public void onNotificationPosted(StatusBarNotification s) {
        try { handle(s); } catch (RuntimeException e) { android.util.Log.e("Galla", "notification", e); }
    }

    private void handle(StatusBarNotification s) {
        Notification n = s.getNotification(); String pkg = s.getPackageName();
        if (n == null || n.extras == null) return;
        Bundle x = n.extras; boolean test = pkg.equals(getPackageName());
        if (test && !TEST.equals(n.getChannelId())) return;
        if (!s.isOngoing()) Store.prefs(this).edit().putLong("lastAt", s.getPostTime()).putString("lastApp", name(pkg, x)).apply();
        if (!test && Rules.now.isChat(pkg)) return;
        boolean sms = Rules.now.sms.contains(pkg) || pkg.equals(Telephony.Sms.getDefaultSmsPackage(this));
        String title = str(x.getCharSequence(Notification.EXTRA_TITLE));
        long when = n.when > 0 ? n.when : s.getPostTime();

        Parcelable[] ms = x.getParcelableArray(Notification.EXTRA_MESSAGES);
        if (ms != null && ms.length > 0) {
            if (!sms) return;
            for (int i = 0; i < ms.length; i++) {
                if (!(ms[i] instanceof Bundle)) continue;
                Bundle b = (Bundle) ms[i]; long t = b.getLong("time");
                if (i < ms.length - 1 && t < s.getPostTime() - 120000) continue;        // older messages shown again in the same thread
                one(pkg, x, title, str(b.getCharSequence("text")), t, true, false);
            }
            return;
        }
        String big = str(x.getCharSequence(Notification.EXTRA_BIG_TEXT)), body = str(x.getCharSequence(Notification.EXTRA_TEXT));
        if (big.length() > body.length()) body = big;
        if (title.length() == 0) title = str(x.getCharSequence(Notification.EXTRA_TITLE_BIG));
        if (body.length() == 0) {
            CharSequence[] ls = x.getCharSequenceArray(Notification.EXTRA_TEXT_LINES);
            body = ls != null && ls.length > 0 ? str(ls[0]) : str(n.tickerText);
        }
        one(pkg, x, title, body, when, sms, test);
    }
    private void one(String pkg, Bundle x, String title, String body, long when, boolean sms, boolean test) {
        if (sms) { String[] a = Parser.sms(title, body); Inbox.sms(this, a[0], a[1]); }
        else Inbox.alert(this, name(pkg, x), pkg, title, body, when, test);
    }
    private String name(String pkg, Bundle x) {
        String s = Rules.now.names.get(pkg); if (s != null) return s;
        try {
            Object o = x.get("android.appInfo");
            ApplicationInfo i = o instanceof ApplicationInfo ? (ApplicationInfo) o : getPackageManager().getApplicationInfo(pkg, 0);
            return i.loadLabel(getPackageManager()).toString();
        } catch (Exception e) { return pkg; }
    }
    private static String str(CharSequence c) { return c == null ? "" : c.toString().trim(); }
}
