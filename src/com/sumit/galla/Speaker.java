package com.sumit.galla;

import android.content.*;
import android.content.pm.PackageManager;
import android.media.*;
import android.os.*;
import android.speech.tts.*;
import android.util.Log;
import java.io.*;
import java.util.*;

/** Chime first (needs no voice engine), then the amount. One payment after another. */
final class Speaker {
    private static Speaker me;
    static synchronized Speaker get(Context c) { if (me == null) me = new Speaker(c.getApplicationContext()); return me; }
    /** Remembers how the last announcement went, so the app can show it. */
    static void note(Context c, String s) {
        Log.i("Galla", "say: " + s);
        Store.prefs(c).edit().putString("lastSay", s).putLong("lastSayAt", System.currentTimeMillis()).apply(); Listener.changed();
    }
    private static final String GOOGLE = "com.google.android.tts";
    private final Context c; private final AudioManager am; private final Handler h = new Handler(Looper.getMainLooper());
    private final ArrayDeque<Ledger.Pay> queue = new ArrayDeque<Ledger.Pay>();
    private final AudioAttributes attr = new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build();
    private TextToSpeech tts; private boolean ready, busy, second; private int gen, turn, fails; private AudioFocusRequest focus; private File chime;

    private Speaker(Context c) {
        this.c = c; am = (AudioManager) c.getSystemService(Context.AUDIO_SERVICE);
        try { chime = makeChime(new File(c.getFilesDir(), "chime.wav")); } catch (IOException e) { Log.e("Galla", "chime", e); }
        restore(); connect();
    }
    private boolean hasGoogle() { try { c.getPackageManager().getPackageInfo(GOOGLE, 0); return true; } catch (PackageManager.NameNotFoundException e) { return false; } }
    /** Google's voices cover Hindi and Marathi, so try them first, then whatever the phone uses. */
    private void connect() {
        if (tts != null) try { tts.shutdown(); } catch (RuntimeException e) { }
        ready = false; final int g = ++gen;
        TextToSpeech.OnInitListener l = new TextToSpeech.OnInitListener() { @Override public void onInit(final int s) { h.post(new Runnable() { @Override public void run() {
            if (g != gen) return;
            if (s != TextToSpeech.SUCCESS) { Log.w("Galla", "voice engine failed"); second = !second;      // try the other engine, then Google's again
                if (++fails < 8) h.postDelayed(new Runnable() { @Override public void run() { if (g == gen) connect(); } }, 1000 * fails); return; }
            tts.setAudioAttributes(attr); ready = true; fails = 0; Log.i("Galla", "voice ready " + tts.getDefaultEngine());
        } }); } };
        tts = !second && hasGoogle() ? new TextToSpeech(c, l, GOOGLE) : new TextToSpeech(c, l);
    }

    void say(final Ledger.Pay p) { h.post(new Runnable() { @Override public void run() { queue.add(p); next(); } }); }

    private void next() {
        if (busy) return;
        final Ledger.Pay p = queue.poll();
        if (p == null) { quiet(); return; }
        if (am.getMode() == AudioManager.MODE_IN_CALL || am.getMode() == AudioManager.MODE_IN_COMMUNICATION) { note(c, "Kept quiet: you were on a call"); next(); return; }
        busy = true; Keep.start(c); loud();
        final int t = ++turn;
        final Runnable voice = new Runnable() { boolean done; @Override public void run() { if (done || t != turn) return; done = true; voice(p, t, 0); } };
        try {
            final MediaPlayer m = new MediaPlayer();
            m.setAudioAttributes(attr); m.setDataSource(chime.getPath()); m.prepare();
            m.setOnCompletionListener(new MediaPlayer.OnCompletionListener() { @Override public void onCompletion(MediaPlayer x) { x.release(); voice.run(); } });
            m.start();
        } catch (Exception e) { Log.e("Galla", "chime", e); }
        h.postDelayed(voice, 1500);
    }
    private void voice(final Ledger.Pay p, final int t, final int tries) {
        if (t != turn) return;
        if (!ready) {
            if (tries == 0 && fails >= 8) { fails = 0; connect(); }
            if (tries < 50) h.postDelayed(new Runnable() { @Override public void run() { voice(p, t, tries + 1); } }, 500);
            else end(t, "Chime only: the phone's voice did not start");
            return;
        }
        SharedPreferences s = Store.prefs(c); String lang = s.getString("lang", "en");
        boolean have = tts.setLanguage(new Locale(lang, "IN")) >= TextToSpeech.LANG_AVAILABLE;
        s.edit().putBoolean("voiceMissing", !have).apply();
        if (!have) { lang = "en"; tts.setLanguage(new Locale("en", "IN")); }
        tts.setSpeechRate(0.95f);
        String text = p.kind == 2 ? Words.sent(lang, p.paise) : Words.line(lang, p.paise, s.getBoolean("name", true) ? p.payer : "");
        final boolean[] started = {false};
        tts.setOnUtteranceProgressListener(new UtteranceProgressListener() {
            @Override public void onStart(String id) { started[0] = true; }
            @Override public void onDone(String id) { if (id.equals("last" + t)) later("Spoken aloud"); }
            @Override public void onError(String id) { later("Chime only: the phone's voice gave an error"); }
            private void later(final String w) { h.post(new Runnable() { @Override public void run() { end(t, w); } }); }
        });
        int ok = 0;
        if (s.getBoolean("twice", false)) ok = tts.speak(text, TextToSpeech.QUEUE_ADD, null, "first" + t);
        if (ok == 0) ok = tts.speak(text, TextToSpeech.QUEUE_ADD, null, "last" + t);
        if (ok != TextToSpeech.SUCCESS) {                                   // engine was closed in the background: reconnect once
            if (tries < 12) { ready = false; connect(); h.postDelayed(new Runnable() { @Override public void run() { voice(p, t, Math.max(1, tries + 1)); } }, 700); }
            else end(t, "Chime only: the phone's voice did not start");
            return;
        }
        h.postDelayed(new Runnable() { @Override public void run() { if (!started[0]) { if (t == turn && busy) connect(); end(t, "Chime only: the phone's voice did not start"); } } }, 7000);
        h.postDelayed(new Runnable() { @Override public void run() { end(t, "Voice did not finish"); } }, 25000);
    }
    private void end(int t, String how) {
        if (t != turn || !busy) return;
        busy = false; turn++;
        if (how.equals("Spoken aloud") && am.getStreamVolume(AudioManager.STREAM_MUSIC) == 0) how = "Media volume was zero";
        note(c, how); next();
    }

    private void loud() {
        if (focus == null) {
            focus = new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK).setAudioAttributes(attr).build();
            am.requestAudioFocus(focus);
        }
        SharedPreferences s = Store.prefs(c);
        if (!s.getBoolean("loud", true) || onEars() || s.contains("vol")) return;
        try {
            s.edit().putInt("vol", am.getStreamVolume(AudioManager.STREAM_MUSIC)).commit();
            am.setStreamVolume(AudioManager.STREAM_MUSIC, am.getStreamMaxVolume(AudioManager.STREAM_MUSIC), 0);
        } catch (RuntimeException e) { s.edit().remove("vol").apply(); }
    }
    /** Never force full volume when anything other than the phone's own speaker is connected. */
    private boolean onEars() {
        for (AudioDeviceInfo d : am.getDevices(AudioManager.GET_DEVICES_OUTPUTS)) {
            int t = d.getType();
            if (t != AudioDeviceInfo.TYPE_BUILTIN_SPEAKER && t != AudioDeviceInfo.TYPE_BUILTIN_EARPIECE && t != AudioDeviceInfo.TYPE_TELEPHONY && t != 24 && t != 25) return true;
        }
        return false;
    }
    private void restore() {
        SharedPreferences s = Store.prefs(c);
        if (!s.contains("vol")) return;
        try { am.setStreamVolume(AudioManager.STREAM_MUSIC, s.getInt("vol", 5), 0); } catch (RuntimeException e) { }
        s.edit().remove("vol").apply();
    }
    private void quiet() { restore(); if (focus != null) { am.abandonAudioFocusRequest(focus); focus = null; } }

    private static File makeChime(File f) throws IOException {
        int sr = 22050, n = sr * 3 / 4; byte[] b = new byte[44 + n * 2];
        java.nio.ByteBuffer w = java.nio.ByteBuffer.wrap(b).order(java.nio.ByteOrder.LITTLE_ENDIAN);
        w.put("RIFF".getBytes()).putInt(36 + n * 2).put("WAVEfmt ".getBytes()).putInt(16).putShort((short) 1).putShort((short) 1).putInt(sr).putInt(sr * 2).putShort((short) 2).putShort((short) 16).put("data".getBytes()).putInt(n * 2);
        for (int i = 0; i < n; i++) {
            double v = 0, t = i / (double) sr;
            for (int k = 0; k < 2; k++) {
                double u = t - k * 0.11, q = 2 * Math.PI * (k == 0 ? 1318.5 : 1975.5) * u;
                if (u >= 0) v += Math.exp(-u * 7) * Math.min(1, u * 400) * (Math.sin(q) + 0.35 * Math.sin(q * 2.76) * Math.exp(-u * 9));
            }
            w.putShort((short) (Math.max(-1, Math.min(1, v * 0.5)) * 32000 * Math.min(1, (n - i) / 600.0)));
        }
        FileOutputStream o = new FileOutputStream(f); o.write(b); o.close(); return f;
    }
}
