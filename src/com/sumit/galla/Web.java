package com.sumit.galla;

import android.content.Context;
import java.io.*;
import java.net.*;

/** Fetches newer screens and payment rules. Only downloads; nothing from the phone is sent. */
final class Web {
    static final String BASE = "https://galla-sumit.vercel.app/";
    private static long last; private static boolean going;

    static String page(Context c) { return read(c, "app.html"); }
    static void load(Context c) {
        if (Rules.now != null) return;
        try { Rules.now = new Rules(read(c, "rules.txt")); } catch (RuntimeException e) { Rules.now = new Rules(asset(c, "rules.txt")); }
    }
    static synchronized void check(Context x, final Runnable changed) {
        if (going || System.currentTimeMillis() - last < 10 * 60000L) return;
        going = true; final Context c = x.getApplicationContext();
        new Thread(new Runnable() { @Override public void run() {
            boolean page = false;
            try {
                String r = get("rules.txt");
                if (version(r) >= version(asset(c, "rules.txt"))) { Rules n = new Rules(r); if (!r.equals(read(c, "rules.txt"))) write(c, "rules.txt", r); Rules.now = n; }
                String p = get("app.html");
                if (p.contains("<!--galla-app-->") && version(p) >= version(asset(c, "app.html")) && p.trim().endsWith("</html>") && !p.equals(page(c))) { write(c, "app.html", p); page = true; }
                last = System.currentTimeMillis();
            } catch (Exception e) { android.util.Log.w("Galla", "update: " + e); }
            going = false;
            if (page && changed != null) changed.run();
        } }).start();
    }
    /** An older page or older rules must never replace the ones this app came with. */
    static int version(String s) {
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("<!--v(\\d+)-->|^galla-rules (\\d+)").matcher(s.length() > 300 ? s.substring(0, 300) : s);
        return m.find() ? Integer.parseInt(m.group(1) != null ? m.group(1) : m.group(2)) : 0;
    }
    private static String get(String f) throws IOException {
        HttpURLConnection u = (HttpURLConnection) new URL(BASE + f).openConnection();
        u.setConnectTimeout(10000); u.setReadTimeout(15000); u.setUseCaches(false); u.setInstanceFollowRedirects(false);
        try { if (u.getResponseCode() != 200) throw new IOException("" + u.getResponseCode()); return all(u.getInputStream()); } finally { u.disconnect(); }
    }
    private static String read(Context c, String f) {
        File x = new File(c.getFilesDir(), f);
        // files saved by an older install must not hide newer ones packed in this app
        try { if (x.lastModified() > c.getPackageManager().getPackageInfo(c.getPackageName(), 0).lastUpdateTime) return all(new FileInputStream(x)); } catch (Exception e) { }
        return asset(c, f);
    }
    private static String asset(Context c, String f) { try { return all(c.getAssets().open(f)); } catch (IOException e) { throw new RuntimeException(e); } }
    private static void write(Context c, String f, String s) throws IOException {
        File t = new File(c.getFilesDir(), f + ".new"); FileOutputStream o = new FileOutputStream(t); o.write(s.getBytes("UTF-8")); o.close();
        if (!t.renameTo(new File(c.getFilesDir(), f))) throw new IOException("save");
    }
    private static String all(InputStream i) throws IOException {
        try { ByteArrayOutputStream o = new ByteArrayOutputStream(); byte[] b = new byte[16384]; int n; while ((n = i.read(b)) > 0) o.write(b, 0, n); return o.toString("UTF-8"); } finally { i.close(); }
    }
}
