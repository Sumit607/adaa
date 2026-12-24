package com.sumit.galla;

import android.graphics.*;
import com.google.zxing.*;
import com.google.zxing.common.*;
import com.google.zxing.qrcode.*;
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel;
import java.util.*;

final class Qr {
    static BitMatrix make(String text) throws WriterException {
        Map<EncodeHintType, Object> h = new HashMap<EncodeHintType, Object>();
        h.put(EncodeHintType.MARGIN, 0); h.put(EncodeHintType.ERROR_CORRECTION, ErrorCorrectionLevel.M); h.put(EncodeHintType.CHARACTER_SET, "UTF-8");
        return new QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, 1, 1, h);
    }
    static String rows(String text) throws WriterException {
        BitMatrix m = make(text); StringBuilder b = new StringBuilder();
        for (int y = 0; y < m.getHeight(); y++) { if (y > 0) b.append('/'); for (int x = 0; x < m.getWidth(); x++) b.append(m.get(x, y) ? '1' : '0'); }
        return b.toString();
    }
    static String read(Bitmap src) {
        Map<DecodeHintType, Object> h = new HashMap<DecodeHintType, Object>();
        h.put(DecodeHintType.TRY_HARDER, true); h.put(DecodeHintType.POSSIBLE_FORMATS, Collections.singletonList(BarcodeFormat.QR_CODE));
        int big = Math.max(src.getWidth(), src.getHeight());
        for (int side : new int[]{1600, 1000, 640, 400}) {
            float k = Math.min(1f, side / (float) big);
            int w = Math.max(1, Math.round(src.getWidth() * k)), ht = Math.max(1, Math.round(src.getHeight() * k));
            Bitmap b = Bitmap.createScaledBitmap(src, w, ht, true); int[] px = new int[w * ht]; b.getPixels(px, 0, w, 0, 0, w, ht);
            LuminanceSource s = new RGBLuminanceSource(w, ht, px);
            for (int i = 0; i < 2; i++) try {
                return new QRCodeReader().decode(new BinaryBitmap(i == 0 ? new HybridBinarizer(s) : new GlobalHistogramBinarizer(s)), h).getText();
            } catch (Exception e) { }
        }
        return null;
    }
    /** A clean card to print or share. */
    static Bitmap card(String text, String label, String id) throws WriterException {
        BitMatrix m = make(text); int n = m.getWidth(), cell = 800 / n, q = cell * n, W = 1080, H = 1360;
        Bitmap b = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888); Canvas c = new Canvas(b); c.drawColor(Color.WHITE);
        Paint p = new Paint(); p.setColor(0xFF8E1B2B); c.drawRect(0, 0, W, 210, p);
        Paint t = new Paint(Paint.ANTI_ALIAS_FLAG); t.setTextAlign(Paint.Align.CENTER); t.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
        t.setColor(Color.WHITE); t.setTextSize(76); while (t.measureText(label) > 960 && t.getTextSize() > 24) t.setTextSize(t.getTextSize() - 2);
        c.drawText(label, W / 2f, 132, t);
        p.setColor(Color.BLACK); int ox = (W - q) / 2, oy = 290;
        for (int y = 0; y < n; y++) for (int x = 0; x < n; x++) if (m.get(x, y)) c.drawRect(ox + x * cell, oy + y * cell, ox + (x + 1) * cell, oy + (y + 1) * cell, p);
        t.setColor(0xFF2A1418); t.setTextSize(46); while (t.measureText(id) > 960 && t.getTextSize() > 20) t.setTextSize(t.getTextSize() - 2);
        c.drawText(id, W / 2f, 1200, t);
        t.setTypeface(Typeface.DEFAULT); t.setTextSize(34); c.drawText("Scan with any UPI app", W / 2f, 1265, t);
        return b;
    }
}
