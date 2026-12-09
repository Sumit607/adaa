package com.adaa.studio.ui;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.util.LruCache;

import org.json.JSONObject;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;

/**
 * Real reference photos for Shot Cards, bundled in assets/shots/<shot id>.jpg
 * (free-licence photos from Pexels) with their credits in assets/shots/credits.json.
 * Every card falls back to its pose drawing when it has no photo.
 */
final class ShotPhotos {
    private static final LruCache<String, Bitmap> CACHE = new LruCache<String, Bitmap>(24 * 1024 * 1024) {
        @Override
        protected int sizeOf(String key, Bitmap b) {
            return b.getByteCount();
        }
    };
    private static JSONObject credits;

    private ShotPhotos() {}

    static boolean has(Context c, String shotId) {
        try (InputStream in = c.getAssets().open("shots/" + shotId + ".jpg")) {
            return in != null;
        } catch (Exception e) {
            return false;
        }
    }

    /** Decodes the photo at roughly maxSide pixels on its long side. Returns null when there is none. */
    static Bitmap load(Context c, String shotId, int maxSide) {
        String key = shotId + "@" + maxSide;
        Bitmap hit = CACHE.get(key);
        if (hit != null) return hit;
        try {
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inJustDecodeBounds = true;
            try (InputStream in = c.getAssets().open("shots/" + shotId + ".jpg")) {
                BitmapFactory.decodeStream(in, null, o);
            }
            int sample = 1;
            while (Math.max(o.outWidth, o.outHeight) / (sample * 2) >= maxSide) sample *= 2;
            BitmapFactory.Options d = new BitmapFactory.Options();
            d.inSampleSize = sample;
            Bitmap b;
            try (InputStream in = c.getAssets().open("shots/" + shotId + ".jpg")) {
                b = BitmapFactory.decodeStream(in, null, d);
            }
            if (b != null) CACHE.put(key, b);
            return b;
        } catch (Exception e) {
            return null;
        }
    }

    /** "Photo: Name on Pexels", or null. */
    static String credit(Context c, String shotId) {
        JSONObject j = entry(c, shotId);
        return j == null ? null : "Photo: " + j.optString("photographer") + " on Pexels";
    }

    /** Link to the photo's page on Pexels, or null. */
    static String link(Context c, String shotId) {
        JSONObject j = entry(c, shotId);
        return j == null ? null : j.optString("url", null);
    }

    private static synchronized JSONObject entry(Context c, String shotId) {
        if (credits == null) {
            try (InputStream in = c.getAssets().open("shots/credits.json")) {
                byte[] buf = new byte[in.available() + 4096];
                int n = 0, r;
                while ((r = in.read(buf, n, buf.length - n)) > 0) {
                    n += r;
                    if (n == buf.length) buf = java.util.Arrays.copyOf(buf, buf.length * 2);
                }
                credits = new JSONObject(new String(buf, 0, n, StandardCharsets.UTF_8));
            } catch (Exception e) {
                credits = new JSONObject();
            }
        }
        return credits.optJSONObject(shotId);
    }
}
