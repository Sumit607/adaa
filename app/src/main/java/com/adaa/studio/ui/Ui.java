package com.adaa.studio.ui;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;

import java.util.HashSet;
import java.util.Set;

/** Small helpers for building Adaa's screens in code (no XML layouts, no libraries). */
final class Ui {
    static final int BG = 0xFF0F0F14;
    static final int SURFACE = 0xFF1B1B24;
    static final int SURFACE_2 = 0xFF262632;
    static final int TEXT = 0xFFF3F3F7;
    static final int MUTED = 0xFFA3A3B2;
    static final int ACCENT = 0xFFFF5A7A;
    static final int ACCENT_2 = 0xFFFFB347;

    private Ui() {}

    static int dp(Context c, float v) {
        return Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, c.getResources().getDisplayMetrics()));
    }

    static GradientDrawable round(int color, float radiusPx) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(radiusPx);
        return g;
    }

    static GradientDrawable stroke(int fill, int strokeColor, int strokePx, float radiusPx) {
        GradientDrawable g = round(fill, radiusPx);
        g.setStroke(strokePx, strokeColor);
        return g;
    }

    static GradientDrawable accentGradient(float radiusPx) {
        GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, new int[]{ACCENT, ACCENT_2});
        g.setCornerRadius(radiusPx);
        return g;
    }

    static void ripple(View v, android.graphics.drawable.Drawable bg) {
        v.setBackground(new RippleDrawable(ColorStateList.valueOf(0x33FFFFFF), bg, null));
        v.setClickable(true);
        v.setFocusable(true);
    }

    static TextView text(Context c, String s, float sp, int color, boolean bold) {
        TextView t = new TextView(c);
        t.setText(s);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        t.setTextColor(color);
        if (bold) t.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        t.setLineSpacing(0, 1.15f);
        return t;
    }

    static TextView button(Context c, String label, boolean primary) {
        TextView b = text(c, label, 15, primary ? Color.WHITE : TEXT, true);
        b.setGravity(Gravity.CENTER);
        int ph = dp(c, 18), pv = dp(c, 12);
        b.setPadding(ph, pv, ph, pv);
        ripple(b, primary ? accentGradient(dp(c, 24)) : stroke(SURFACE, 0x33FFFFFF, dp(c, 1), dp(c, 24)));
        return b;
    }

    /** A pill chip; call setSelected to toggle its look. */
    static TextView chip(Context c, String label) {
        TextView t = new TextView(c) {
            @Override
            public void setSelected(boolean selected) {
                super.setSelected(selected);
                Ui.ripple(this, selected ? accentGradient(dp(c, 18)) : stroke(SURFACE, 0x22FFFFFF, dp(c, 1), dp(c, 18)));
                setTextColor(selected ? Color.WHITE : TEXT);
            }
        };
        t.setText(label);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        t.setGravity(Gravity.CENTER);
        t.setPadding(dp(c, 14), dp(c, 8), dp(c, 14), dp(c, 8));
        t.setSelected(false);
        return t;
    }

    static HorizontalScrollView hscroll(Context c, LinearLayout row) {
        HorizontalScrollView h = new HorizontalScrollView(c);
        h.setHorizontalScrollBarEnabled(false);
        h.setClipToPadding(false);
        h.setPadding(dp(c, 16), 0, dp(c, 16), 0);
        h.addView(row);
        return h;
    }

    static LinearLayout row(Context c, int gapDp) {
        LinearLayout r = new LinearLayout(c);
        r.setOrientation(LinearLayout.HORIZONTAL);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setTag(gapDp);
        return r;
    }

    /** Adds a child to a horizontal row with the row's gap. */
    static void addTo(LinearLayout row, View v) {
        int gap = row.getTag() instanceof Integer ? (Integer) row.getTag() : 8;
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        if (row.getChildCount() > 0) lp.leftMargin = dp(row.getContext(), gap);
        row.addView(v, lp);
    }

    static LinearLayout column(Context c) {
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(LinearLayout.VERTICAL);
        return l;
    }

    static LinearLayout.LayoutParams matchWrap() {
        return new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
    }

    static LinearLayout.LayoutParams margins(Context c, int l, int t, int r, int b) {
        LinearLayout.LayoutParams lp = matchWrap();
        lp.setMargins(dp(c, l), dp(c, t), dp(c, r), dp(c, b));
        return lp;
    }

    static void styleSeek(SeekBar s) {
        s.setProgressTintList(ColorStateList.valueOf(ACCENT));
        s.setThumbTintList(ColorStateList.valueOf(Color.WHITE));
        s.setProgressBackgroundTintList(ColorStateList.valueOf(0x44FFFFFF));
    }

    static String cap(String s) {
        return s == null || s.isEmpty() ? "" : Character.toUpperCase(s.charAt(0)) + s.substring(1);
    }

    // ------------------------------------------------------------- saved Shot Cards

    private static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences("adaa", Context.MODE_PRIVATE);
    }

    static Set<String> saved(Context c) {
        return new HashSet<>(prefs(c).getStringSet("saved", new HashSet<>()));
    }

    static boolean toggleSaved(Context c, String id) {
        Set<String> s = saved(c);
        boolean now = !s.remove(id);
        if (now) s.add(id);
        prefs(c).edit().putStringSet("saved", s).apply();
        return now;
    }
}
