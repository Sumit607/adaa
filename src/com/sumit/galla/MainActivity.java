package com.sumit.galla;

import android.app.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.graphics.*;
import android.net.Uri;
import android.os.*;
import android.provider.*;
import android.service.notification.NotificationListenerService;
import android.speech.tts.TextToSpeech;
import android.view.WindowManager;
import android.webkit.*;
import android.widget.Toast;
import java.io.*;
import java.util.*;
import org.json.*;

public class MainActivity extends Activity {
    private WebView w; private Uri shot; private boolean shown; private final Handler h = new Handler(Looper.getMainLooper());

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        if (b != null) shot = b.getParcelable("shot");
        Web.load(this); screen(); Speaker.get(this);
    }
    private void screen() {
        w = new WebView(this); w.setBackgroundColor(0xFF8E1B2B); w.setOverScrollMode(android.view.View.OVER_SCROLL_NEVER);
        w.getSettings().setJavaScriptEnabled(true); w.getSettings().setTextZoom(100); w.getSettings().setAllowFileAccess(false);
        w.setWebViewClient(new WebViewClient() {
            @Override public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) { return true; }
            // Android may close the screen part to free memory. Without this it would take the listener down with it.
            @Override public boolean onRenderProcessGone(WebView v, RenderProcessGoneDetail d) {
                android.util.Log.w("Galla", "screen closed by Android"); if (v != w) return true;
                w = null; setContentView(new android.view.View(MainActivity.this)); v.destroy();
                if (shown) h.postDelayed(new Runnable() { @Override public void run() { if (shown && w == null) screen(); } }, 3000);
                return true;
            }
        });
        w.addJavascriptInterface(new Bridge(), "Galla");
        w.getSettings().setBlockNetworkLoads(true);      // the screens can read payments, so they get no network at all
        setContentView(w); show();
    }
    private void show() { if (w != null) w.loadDataWithBaseURL("https://galla.local/", Web.page(this), "text/html", "utf-8", null); }
    @Override protected void onSaveInstanceState(Bundle b) { super.onSaveInstanceState(b); b.putParcelable("shot", shot); }
    @Override protected void onResume() {
        super.onResume(); shown = true; if (w == null) screen();
        Listener.onChange = new Runnable() { @Override public void run() { js("window.onChange&&onChange()"); } };
        if (access() || Store.prefs(this).contains("linkIn") || Store.prefs(this).contains("linkOut")) Keep.start(this);
        if (access()) { if (!Listener.connected) { NotificationListenerService.requestRebind(new ComponentName(this, Listener.class)); h.removeCallbacks(kick); h.postDelayed(kick, 4000); } }
        Web.check(this, new Runnable() { @Override public void run() { h.post(new Runnable() { @Override public void run() {
            if (w == null) return;
            w.evaluateJavascript("!window.busy||!busy()", new ValueCallback<String>() { @Override public void onReceiveValue(String v) { if ("true".equals(v)) show(); } });
        } }); } });
        js("window.onChange&&onChange()");
    }
    /** Some phones forget to reconnect the listener after an update. Turning the component off and on makes them do it. */
    private final Runnable kick = new Runnable() { @Override public void run() {
        if (Listener.connected || !access()) return;
        ComponentName n = new ComponentName(MainActivity.this, Listener.class); PackageManager pm = getPackageManager();
        pm.setComponentEnabledSetting(n, PackageManager.COMPONENT_ENABLED_STATE_DISABLED, PackageManager.DONT_KILL_APP);
        pm.setComponentEnabledSetting(n, PackageManager.COMPONENT_ENABLED_STATE_ENABLED, PackageManager.DONT_KILL_APP);
    } };
    @Override protected void onPause() { super.onPause(); shown = false; Listener.onChange = null; }
    @Override public void onBackPressed() {
        if (w == null) { moveTaskToBack(true); return; }
        w.evaluateJavascript("window.goBack&&goBack()", new ValueCallback<String>() { @Override public void onReceiveValue(String v) { if (!"true".equals(v)) moveTaskToBack(true); } });
    }
    private void js(final String s) { runOnUiThread(new Runnable() { @Override public void run() { if (w != null) w.evaluateJavascript(s, null); } }); }
    private void toast(final String s) { runOnUiThread(new Runnable() { @Override public void run() { Toast.makeText(MainActivity.this, s, Toast.LENGTH_LONG).show(); } }); }
    private boolean access() { return ((NotificationManager) getSystemService(NOTIFICATION_SERVICE)).isNotificationListenerAccessGranted(new ComponentName(this, Listener.class)); }
    private boolean battery() { return ((PowerManager) getSystemService(POWER_SERVICE)).isIgnoringBatteryOptimizations(getPackageName()); }
    private boolean smsOk() { return checkSelfPermission("android.permission.RECEIVE_SMS") == PackageManager.PERMISSION_GRANTED; }
    private boolean go(Intent i) { try { startActivity(i); return true; } catch (Exception e) { return false; } }
    private Uri self() { return Uri.parse("package:" + getPackageName()); }

    @Override protected void onActivityResult(int rq, int rs, final Intent d) {
        final Uri mine = shot; final Uri u = rq == 1 && d != null ? d.getData() : rq == 2 ? mine : null; final boolean camera = rq == 2;
        if (camera) shot = null;
        if (rs != RESULT_OK || u == null) { if (camera && mine != null) try { getContentResolver().delete(mine, null, null); } catch (Exception e) { } return; }
        new Thread(new Runnable() { @Override public void run() {
            String t = null;
            try {
                BitmapFactory.Options o = new BitmapFactory.Options(); o.inJustDecodeBounds = true;
                InputStream a = getContentResolver().openInputStream(u); BitmapFactory.decodeStream(a, null, o); a.close();
                int m = Math.max(o.outWidth, o.outHeight), k = 1; while (m / (k * 2) >= 1600) k *= 2;
                o = new BitmapFactory.Options(); o.inSampleSize = k;
                a = getContentResolver().openInputStream(u); Bitmap b = BitmapFactory.decodeStream(a, null, o); a.close();
                if (b != null) t = Qr.read(b);
            } catch (Exception e) { }
            if (camera) try { getContentResolver().delete(u, null, null); } catch (Exception e) { }
            js("onQr(" + (t == null ? "null" : JSONObject.quote(t)) + ")");
        } }).start();
    }
    @Override public void onRequestPermissionsResult(int c, String[] p, int[] g) {
        if (c == 6) { if (!smsOk()) toast("SMS was not allowed. Open App info, Permissions, SMS."); js("window.onChange&&onChange()"); return; }
        if (g.length > 0 && g[0] == PackageManager.PERMISSION_GRANTED) postTest(); else toast("Allow notifications so Galla can send itself a test");
    }
    private void postTest() {
        NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        nm.createNotificationChannel(new NotificationChannel(Listener.TEST, "Test alerts", NotificationManager.IMPORTANCE_LOW));
        nm.notify(7, new Notification.Builder(this, Listener.TEST).setSmallIcon(R.drawable.stat).setContentTitle("Galla Test paid you ₹101")
            .setContentText("Test alert, no real money").setWhen(System.currentTimeMillis()).setAutoCancel(true).setTimeoutAfter(8000).build());
    }

    final class Bridge {
        @JavascriptInterface public String state() {
            try {
                Store st = Store.get(MainActivity.this); SharedPreferences s = Store.prefs(MainActivity.this); JSONObject o = new JSONObject();
                o.put("access", access()).put("connected", Listener.connected).put("battery", battery());
                o.put("on", s.getBoolean("on", true)).put("lang", s.getString("lang", "en")).put("name", s.getBoolean("name", true))
                 .put("loud", s.getBoolean("loud", true)).put("twice", s.getBoolean("twice", false)).put("voiceMissing", s.getBoolean("voiceMissing", false)).put("auto", s.getBoolean("auto", false))
                 .put("lastApp", s.getString("lastApp", "")).put("lastAt", s.getLong("lastAt", 0)).put("lastSay", s.getString("lastSay", "")).put("lastSayAt", s.getLong("lastSayAt", 0))
                 .put("keep", Keep.running).put("phone", Build.MANUFACTURER + " " + Build.MODEL + ", Android " + Build.VERSION.RELEASE).put("ver", 4).put("here", s.getBoolean("here", false)).put("linkIn", s.getString("linkIn", "")).put("linkOut", s.getString("linkOut", "")).put("linkOk", Link.open).put("linkHeard", s.getLong("linkHeard", 0)).put("waiting", st.rows("SELECT id FROM outq").size()).put("sms", smsOk()).put("sayout", s.getBoolean("sayout", true))
                 .put("vol", ((android.media.AudioManager) getSystemService(AUDIO_SERVICE)).getStreamVolume(android.media.AudioManager.STREAM_MUSIC));
                Calendar c = Calendar.getInstance(); c.set(Calendar.HOUR_OF_DAY, 0); c.set(Calendar.MINUTE, 0); c.set(Calendar.SECOND, 0); c.set(Calendar.MILLISECOND, 0);
                long d0 = c.getTimeInMillis(); c.add(Calendar.DATE, -1); long y0 = c.getTimeInMillis();
                long[] t = st.sum(d0, Long.MAX_VALUE), y = st.sum(y0, d0);
                o.put("today", t[0]).put("todayN", t[1]).put("yday", y[0]).put("ydayN", y[1]);
                JSONArray a = new JSONArray();
                for (Ledger.Pay p : st.pays("1", "time DESC,id DESC", 300))
                    a.put(new JSONObject().put("id", p.id).put("paise", p.paise).put("time", p.time).put("payer", p.payer).put("app", p.app).put("ref", p.ref).put("test", p.kind == 1).put("sent", p.kind == 2).put("n", p.sources.split("\n").length));
                o.put("pays", a); a = new JSONArray();
                for (String[] r : st.rows("SELECT id,label,link FROM qr ORDER BY id")) a.put(new JSONObject().put("id", r[0]).put("label", r[1]).put("link", r[2]));
                o.put("qrs", a); a = new JSONArray();
                for (String[] r : st.rows("SELECT time,app,txt,why FROM skip ORDER BY id DESC")) a.put(new JSONObject().put("time", Long.parseLong(r[0])).put("app", r[1]).put("txt", r[2]).put("why", r[3]));
                return o.put("skips", a).toString();
            } catch (JSONException e) { return "{}"; }
        }
        @JavascriptInterface public void set(String k, String v) {
            SharedPreferences.Editor e = Store.prefs(MainActivity.this).edit();
            if (k.equals("lang")) e.putString(k, v); else e.putBoolean(k, v.equals("true"));
            e.commit();
        }
        @JavascriptInterface public void test() {
            runOnUiThread(new Runnable() { @Override public void run() {
                if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission("android.permission.POST_NOTIFICATIONS") != PackageManager.PERMISSION_GRANTED)
                    requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}, 5);
                else postTest();
            } });
        }
        @JavascriptInterface public void askSms() { runOnUiThread(new Runnable() { @Override public void run() { requestPermissions(new String[]{"android.permission.RECEIVE_SMS"}, 6); } }); }
        /** This phone will speak what another phone hears. */
        @JavascriptInterface public String linkMake() {
            String k = Link.newCode(); Store.prefs(MainActivity.this).edit().putString("linkIn", k).putString("linkSince", "" + System.currentTimeMillis() / 1000).commit();
            Link.cut(); link(); return k;
        }
        /** This phone passes on what it hears, starting with a test. */
        @JavascriptInterface public boolean linkJoin(String t) {
            String k = Link.tidy(t); if (k == null) return false;
            Store.prefs(MainActivity.this).edit().putString("linkOut", k).commit(); link(); linkTest(); return true;
        }
        @JavascriptInterface public void linkTest() {
            SharedPreferences s = Store.prefs(MainActivity.this); String k = s.getString("linkOut", s.getString("linkIn", ""));
            Ledger.Pay p = new Ledger.Pay(); p.paise = 10100; p.payer = "Galla Test"; p.app = "Linked phone"; p.kind = 1; p.time = System.currentTimeMillis();
            if (k.length() > 0) Link.put(MainActivity.this, k, p);
        }
        @JavascriptInterface public void linkStop(String which) { if (which.equals("linkIn") || which.equals("linkOut")) Link.stop(MainActivity.this, which); }
        private void link() { runOnUiThread(new Runnable() { @Override public void run() { Keep.start(MainActivity.this); } }); }
        @JavascriptInterface public void sample() { Ledger.Pay p = new Ledger.Pay(); p.paise = 25000; p.payer = "Ramesh Patil"; Speaker.get(MainActivity.this).say(p); }
        @JavascriptInterface public void replay(String id) { for (Ledger.Pay p : Store.get(MainActivity.this).pays("id=" + Long.parseLong(id), "id", 1)) Speaker.get(MainActivity.this).say(p); }
        @JavascriptInterface public void del(String table, String id) { if (table.equals("pay") || table.equals("qr")) Store.get(MainActivity.this).delete(table, Long.parseLong(id)); }
        @JavascriptInterface public void openAccess() {
            Intent i = new Intent("android.settings.NOTIFICATION_LISTENER_DETAIL_SETTINGS").putExtra("android.provider.extra.NOTIFICATION_LISTENER_COMPONENT_NAME", new ComponentName(MainActivity.this, Listener.class).flattenToString());
            if (Build.VERSION.SDK_INT < 30 || !go(i)) go(new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS));
        }
        @JavascriptInterface public void openSite() { go(new Intent(Intent.ACTION_VIEW, Uri.parse(Web.BASE))); }
        @JavascriptInterface public void openInfo() { go(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, self())); }
        @JavascriptInterface public void openBattery() { if (!go(new Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, self()))) go(new Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)); }
        @JavascriptInterface public void openAuto() {
            if (!go(new Intent().setComponent(new ComponentName("com.vivo.permissionmanager", "com.vivo.permissionmanager.activity.BgStartUpManagerActivity")))) openInfo();
        }
        @JavascriptInterface public void openVoice() { if (!go(new Intent(TextToSpeech.Engine.ACTION_INSTALL_TTS_DATA))) go(new Intent("com.android.settings.TTS_SETTINGS")); }
        @JavascriptInterface public void pick() { runOnUiThread(new Runnable() { @Override public void run() {
            try { startActivityForResult(new Intent(Intent.ACTION_GET_CONTENT).setType("image/*").addCategory(Intent.CATEGORY_OPENABLE), 1); } catch (Exception e) { toast("No photo picker found"); }
        } }); }
        @JavascriptInterface public void shoot() { runOnUiThread(new Runnable() { @Override public void run() {
            try {
                ContentValues v = new ContentValues(); v.put(MediaStore.Images.Media.DISPLAY_NAME, "galla-scan-" + System.currentTimeMillis() + ".jpg"); v.put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg");
                shot = getContentResolver().insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, v);
                Intent i = new Intent(MediaStore.ACTION_IMAGE_CAPTURE).putExtra(MediaStore.EXTRA_OUTPUT, shot).addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION | Intent.FLAG_GRANT_READ_URI_PERMISSION);
                i.setClipData(ClipData.newRawUri("", shot)); startActivityForResult(i, 2);
            } catch (Exception e) { toast("Could not open the camera. Choose a photo instead."); }
        } }); }
        @JavascriptInterface public void addQr(String label, String link) { Store.get(MainActivity.this).addQr(label, link); }
        @JavascriptInterface public String matrix(String t) { try { return Qr.rows(t); } catch (Exception e) { return ""; } }
        @JavascriptInterface public void saveQr(String link, String label, String id) {
            try {
                ContentValues v = new ContentValues(); v.put(MediaStore.Images.Media.DISPLAY_NAME, "QR " + label.replaceAll("[^\\p{L}\\p{N} _-]", "") + ".png");
                v.put(MediaStore.Images.Media.MIME_TYPE, "image/png"); v.put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/Galla");
                Uri u = getContentResolver().insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, v);
                OutputStream o = getContentResolver().openOutputStream(u); Qr.card(link, label, id).compress(Bitmap.CompressFormat.PNG, 100, o); o.close();
                toast("Saved in Photos, album Galla");
            } catch (Exception e) { toast("Could not save the picture"); }
        }
        @JavascriptInterface public void copy(final String t) { runOnUiThread(new Runnable() { @Override public void run() {
            ((ClipboardManager) getSystemService(CLIPBOARD_SERVICE)).setPrimaryClip(ClipData.newPlainText("Galla", t)); toast("Copied");
        } }); }
        @JavascriptInterface public void bright(final boolean on) { runOnUiThread(new Runnable() { @Override public void run() {
            WindowManager.LayoutParams p = getWindow().getAttributes(); p.screenBrightness = on ? 1f : -1f; getWindow().setAttributes(p);
            if (on) getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON); else getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        } }); }
    }
}
