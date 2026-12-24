package com.sumit.galla;

import android.content.*;
import android.net.*;
import android.os.PowerManager;
import android.util.Base64;
import android.util.Log;
import java.io.*;
import java.net.*;
import java.security.*;
import javax.crypto.Cipher;
import javax.crypto.spec.*;
import org.json.*;

/**
 * The phone that gets the bank SMS passes each payment to another phone.
 * Messages travel through ntfy.sh, locked with a key only the two phones have. The relay sees neither amounts nor names.
 */
final class Link {
    private static final String HOST = "https://ntfy.sh/", ABC = "ABCDEFGHIJKLMNOPQRSTUVWXYZ234567";
    static volatile boolean open;
    private static final Object bell = new Object();
    private static Thread in, out; private static HttpURLConnection live; private static boolean watching;
    private static PowerManager.WakeLock awake;

    static String newCode() {
        byte[] r = new byte[26]; new SecureRandom().nextBytes(r); StringBuilder b = new StringBuilder();
        for (byte x : r) b.append(ABC.charAt(x & 31));
        return b.toString();
    }
    static String tidy(String s) {
        s = s == null ? "" : s.toUpperCase(java.util.Locale.ROOT).replaceFirst("^GALLA-LINK:", "").replaceAll("[^A-Z2-7]", "");
        return s.length() == 26 ? s : null;
    }
    private static byte[] hash(String s) throws GeneralSecurityException, IOException { return MessageDigest.getInstance("SHA-256").digest(s.getBytes("UTF-8")); }
    static String topic(String code) throws GeneralSecurityException, IOException {
        StringBuilder b = new StringBuilder("galla"); byte[] h = hash("topic:" + code);
        for (int i = 0; i < 16; i++) b.append(String.format("%02x", h[i]));
        return b.toString();
    }
    static String lock(String code, String text) throws GeneralSecurityException, IOException {
        byte[] iv = new byte[12]; new SecureRandom().nextBytes(iv);
        Cipher c = Cipher.getInstance("AES/GCM/NoPadding"); c.init(Cipher.ENCRYPT_MODE, new SecretKeySpec(hash("key:" + code), "AES"), new GCMParameterSpec(128, iv));
        byte[] e = c.doFinal(text.getBytes("UTF-8")), a = new byte[12 + e.length];
        System.arraycopy(iv, 0, a, 0, 12); System.arraycopy(e, 0, a, 12, e.length);
        return Base64.encodeToString(a, Base64.NO_WRAP);
    }
    static String unlock(String code, String s) throws GeneralSecurityException, IOException {
        byte[] a = Base64.decode(s, Base64.NO_WRAP);
        Cipher c = Cipher.getInstance("AES/GCM/NoPadding"); c.init(Cipher.DECRYPT_MODE, new SecretKeySpec(hash("key:" + code), "AES"), new GCMParameterSpec(128, a, 0, 12));
        return new String(c.doFinal(a, 12, a.length - 12), "UTF-8");
    }

    // ---- sending phone ----
    static void send(Context c, Ledger.Pay p) { String code = Store.prefs(c).getString("linkOut", ""); if (code.length() > 0 && p.kind != 2) put(c, code, p); }
    static void put(Context c, String code, Ledger.Pay p) {
        try {
            JSONObject o = new JSONObject().put("i", newCode().substring(0, 12)).put("p", p.paise).put("w", p.payer).put("r", p.ref).put("a", p.app).put("t", p.time).put("k", p.kind);
            Store.get(c).queue(topic(code), lock(code, o.toString()));
        } catch (Exception e) { Log.e("Galla", "link", e); return; }
        flush(c);
    }
    /** Sends what is waiting, oldest first, and keeps trying until the internet is back. */
    static synchronized void flush(Context x) {
        final Context c = x.getApplicationContext(); watch(c); ring();
        if (out != null && out.isAlive()) return;
        out = new Thread(new Runnable() { @Override public void run() {
            int bad = 0;
            while (true) {
                String[] m; synchronized (Link.class) { m = Store.get(c).nextQueued(); if (m == null) { out = null; Listener.changed(); return; } }
                int code = 0;
                try {
                    HttpURLConnection u = (HttpURLConnection) new URL(HOST + m[1]).openConnection();
                    u.setConnectTimeout(15000); u.setReadTimeout(20000); u.setDoOutput(true); u.setRequestMethod("POST"); u.setRequestProperty("X-Firebase", "no");
                    try { u.getOutputStream().write(m[2].getBytes("UTF-8")); code = u.getResponseCode(); } finally { u.disconnect(); }
                } catch (IOException e) { Log.w("Galla", "link send: " + e); }
                if (code == 200) { Store.get(c).delete("outq", Long.parseLong(m[0])); bad = 0; Log.i("Galla", "link sent"); Listener.changed(); }
                else { Log.w("Galla", "link send waits, " + code); Listener.changed(); pause(++bad); }
            }
        } }, "galla-out");
        out.start();
    }

    // ---- hearing phone ----
    static synchronized void listen(Context x) {
        final Context c = x.getApplicationContext();
        if (Store.prefs(c).getString("linkIn", "").length() == 0) return;
        watch(c);
        if (awake == null) awake = ((PowerManager) c.getSystemService(Context.POWER_SERVICE)).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "galla:link");
        if (!awake.isHeld()) awake.acquire();
        if (in != null && in.isAlive()) return;
        in = new Thread(new Runnable() { @Override public void run() {
            int bad = 0;
            while (true) {
                String code = Store.prefs(c).getString("linkIn", "");
                if (code.length() == 0) { synchronized (Link.class) { if (awake.isHeld()) awake.release(); in = null; } open = false; Listener.changed(); return; }
                try { stream(c, code); bad = 0; } catch (Exception e) { if (open) bad = 0; Log.w("Galla", "link: " + e); }
                open = false; Listener.changed(); pause(++bad);
            }
        } }, "galla-in");
        in.start();
    }
    private static void stream(Context c, String code) throws Exception {
        SharedPreferences s = Store.prefs(c);
        HttpURLConnection u = (HttpURLConnection) new URL(HOST + topic(code) + "/json?since=" + s.getString("linkSince", "" + System.currentTimeMillis() / 1000)).openConnection();
        u.setConnectTimeout(15000); u.setReadTimeout(100000); live = u;        // the relay says hello every 45 seconds, so 100 of silence means the line is dead
        try {
            if (u.getResponseCode() != 200) throw new IOException("relay " + u.getResponseCode());
            BufferedReader r = new BufferedReader(new InputStreamReader(u.getInputStream(), "UTF-8")); String l;
            while ((l = r.readLine()) != null) {
                if (l.length() == 0) continue;
                JSONObject o = new JSONObject(l); String ev = o.optString("event");
                if (!open) { open = true; Log.i("Galla", "link open"); Listener.changed(); }
                if (!ev.equals("message")) continue;
                try { Inbox.linked(c, new JSONObject(unlock(code, o.optString("message")))); } catch (GeneralSecurityException | JSONException | IllegalArgumentException e) { Log.w("Galla", "link: not ours"); }
                s.edit().putString("linkSince", o.getString("id")).commit();
            }
        } finally { live = null; u.disconnect(); }
    }
    static void stop(Context c, String which) {
        SharedPreferences.Editor e = Store.prefs(c).edit().remove(which); if (which.equals("linkIn")) e.remove("linkSince"); e.commit(); cut();
    }
    static void cut() { final HttpURLConnection u = live; if (u != null) new Thread(new Runnable() { @Override public void run() { u.disconnect(); } }).start(); ring(); }

    private static void ring() { synchronized (bell) { bell.notifyAll(); } }
    private static void pause(int bad) { synchronized (bell) { try { bell.wait(Math.min(60, 1L << Math.min(bad, 6)) * 1000); } catch (InterruptedException e) { } } }
    private static synchronized void watch(Context c) {
        if (watching) return; watching = true;
        try {
            ((ConnectivityManager) c.getSystemService(Context.CONNECTIVITY_SERVICE)).registerDefaultNetworkCallback(new ConnectivityManager.NetworkCallback() {
                private Network was;
                @Override public void onAvailable(Network n) { if (was != null && !n.equals(was)) cut(); else ring(); was = n; }
            });
        } catch (RuntimeException e) { Log.w("Galla", "network watch: " + e); }
    }
}
