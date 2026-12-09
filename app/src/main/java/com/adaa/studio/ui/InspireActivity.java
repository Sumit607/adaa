package com.adaa.studio.ui;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Bundle;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import com.adaa.studio.core.Inspiration;

import java.util.ArrayList;
import java.util.List;

/**
 * "Find inspiration": type a place (Hampi, Goa beach, a cafe, a jungle...) and Adaa opens
 * aesthetic photos and Reels for it on Instagram, YouTube and Pinterest, with hashtags to copy.
 */
public class InspireActivity extends Activity {
    static final String EXTRA_WHERE = "where";

    private EditText where;
    private String placeType, who, style;
    private LinearLayout results, recentRow;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().setStatusBarColor(Ui.BG);
        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(Ui.BG);
        LinearLayout col = Ui.column(this);
        col.setPadding(0, 0, 0, Ui.dp(this, 32));
        scroll.addView(col);

        LinearLayout bar = Ui.row(this, 10);
        bar.setPadding(Ui.dp(this, 14), Ui.dp(this, 16), Ui.dp(this, 14), 0);
        TextView back = Ui.text(this, "←", 22, Ui.TEXT, true);
        back.setContentDescription("Back");
        back.setPadding(Ui.dp(this, 6), 0, Ui.dp(this, 10), 0);
        back.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { finish(); }
        });
        bar.addView(back);
        bar.addView(Ui.text(this, "Find inspiration", 22, Ui.TEXT, true));
        col.addView(bar);
        TextView sub = Ui.text(this, "Type any place. Adaa opens the best aesthetic photos and Reels for it on Instagram, YouTube and Pinterest.", 14, Ui.MUTED, false);
        sub.setPadding(Ui.dp(this, 20), Ui.dp(this, 6), Ui.dp(this, 20), Ui.dp(this, 10));
        col.addView(sub);

        where = new EditText(this);
        where.setHint("e.g. Hampi, Goa beach, Coorg, Marine Drive");
        where.setContentDescription("place to search");
        where.setHintTextColor(Ui.MUTED);
        where.setTextColor(Ui.TEXT);
        where.setSingleLine(true);
        where.setImeOptions(EditorInfo.IME_ACTION_SEARCH);
        where.setBackground(Ui.round(Ui.SURFACE, Ui.dp(this, 14)));
        where.setPadding(Ui.dp(this, 16), Ui.dp(this, 12), Ui.dp(this, 16), Ui.dp(this, 12));
        where.setOnEditorActionListener(new TextView.OnEditorActionListener() {
            @Override public boolean onEditorAction(TextView v, int actionId, KeyEvent e) {
                search();
                return true;
            }
        });
        String initial = getIntent().getStringExtra(EXTRA_WHERE);
        if (initial != null) where.setText(initial);
        col.addView(where, Ui.margins(this, 16, 4, 16, 4));

        recentRow = Ui.row(this, 8);
        col.addView(Ui.hscroll(this, recentRow), Ui.margins(this, 0, 6, 0, 0));
        showRecent();

        col.addView(label("Kind of place"));
        col.addView(choiceRow(Inspiration.PLACE_TYPES, new Pick() { public void set(String v) { placeType = v; } }));
        col.addView(label("Who's in it"));
        col.addView(choiceRow(Inspiration.WHO, new Pick() { public void set(String v) { who = v; } }));
        col.addView(label("Style"));
        col.addView(choiceRow(Inspiration.STYLES, new Pick() { public void set(String v) { style = v; } }));

        TextView go = Ui.button(this, "Find photos & reels", true);
        go.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { search(); }
        });
        col.addView(go, Ui.margins(this, 16, 20, 16, 4));

        results = Ui.column(this);
        results.setPadding(Ui.dp(this, 16), 0, Ui.dp(this, 16), 0);
        col.addView(results);
        setContentView(scroll);
        if (initial != null) search();
    }

    private TextView label(String s) {
        TextView t = Ui.text(this, s, 14, Ui.TEXT, true);
        t.setPadding(Ui.dp(this, 20), Ui.dp(this, 16), Ui.dp(this, 20), Ui.dp(this, 8));
        return t;
    }

    private interface Pick { void set(String v); }

    /** A row of chips where tapping the selected chip again clears it. */
    private View choiceRow(String[] values, final Pick pick) {
        LinearLayout row = Ui.row(this, 8);
        final List<TextView> chips = new ArrayList<>();
        for (final String val : values) {
            final TextView c = Ui.chip(this, Ui.cap(val));
            chips.add(c);
            Ui.addTo(row, c);
            c.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    boolean wasOn = v.isSelected();
                    for (TextView o : chips) o.setSelected(false);
                    v.setSelected(!wasOn);
                    pick.set(wasOn ? null : val);
                }
            });
        }
        return Ui.hscroll(this, row);
    }

    private void search() {
        String w = where.getText().toString().trim();
        InputMethodManager imm = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
        if (imm != null) imm.hideSoftInputFromWindow(where.getWindowToken(), 0);
        if (w.isEmpty() && placeType == null) {
            Toast.makeText(this, "Type a place or pick a kind of place", Toast.LENGTH_SHORT).show();
            return;
        }
        if (!w.isEmpty()) remember(w);
        show(Inspiration.build(w, placeType, who, style));
    }

    private void show(final Inspiration.Result r) {
        results.removeAllViews();
        TextView title = Ui.text(this, "Inspiration for " + r.title, 18, Ui.TEXT, true);
        title.setPadding(0, Ui.dp(this, 24), 0, Ui.dp(this, 10));
        results.addView(title);
        for (final Inspiration.Search s : r.searches) results.addView(searchRow(s), Ui.margins(this, 0, 0, 0, 10));

        TextView tagsTitle = Ui.text(this, "Hashtags to explore and use", 13, Ui.ACCENT_2, true);
        tagsTitle.setAllCaps(true);
        tagsTitle.setPadding(0, Ui.dp(this, 14), 0, Ui.dp(this, 8));
        results.addView(tagsTitle);
        TextView tags = Ui.text(this, r.hashtagLine(), 14, Ui.TEXT, false);
        tags.setTextIsSelectable(true);
        results.addView(tags);
        TextView copy = Ui.button(this, "Copy hashtags", false);
        copy.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
                if (cm != null) cm.setPrimaryClip(ClipData.newPlainText("hashtags", r.hashtagLine()));
                Toast.makeText(InspireActivity.this, "Hashtags copied", Toast.LENGTH_SHORT).show();
            }
        });
        results.addView(copy, Ui.margins(this, 0, 10, 0, 0));

        if (r.adaaPlace != null) {
            TextView ideas = Ui.button(this, "Pose ideas in Adaa for a " + r.adaaPlace, true);
            ideas.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    startActivity(new Intent(InspireActivity.this, MainActivity.class)
                            .putExtra(MainActivity.EXTRA_PLACE, r.adaaPlace)
                            .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP));
                }
            });
            results.addView(ideas, Ui.margins(this, 0, 10, 0, 0));
        }
        TextView note = Ui.text(this, "Results open in the Instagram, YouTube or Pinterest app (or your browser). Adaa doesn't copy anyone's posts.", 12, Ui.MUTED, false);
        note.setPadding(0, Ui.dp(this, 14), 0, 0);
        results.addView(note);
    }

    private View searchRow(final Inspiration.Search s) {
        LinearLayout row = Ui.row(this, 12);
        row.setPadding(Ui.dp(this, 14), Ui.dp(this, 12), Ui.dp(this, 14), Ui.dp(this, 12));
        Ui.ripple(row, Ui.round(Ui.SURFACE, Ui.dp(this, 16)));
        row.setContentDescription("open " + s.label);
        int color = s.app.equals("Instagram") ? 0xFFE1306C : s.app.equals("YouTube") ? 0xFFFF0033 : 0xFFE60023;
        TextView badge = Ui.text(this, s.app.equals("Instagram") ? "IG" : s.app.equals("YouTube") ? "▶" : "P", 15, 0xFFFFFFFF, true);
        badge.setGravity(Gravity.CENTER);
        badge.setBackground(Ui.round(color, Ui.dp(this, 12)));
        row.addView(badge, new LinearLayout.LayoutParams(Ui.dp(this, 42), Ui.dp(this, 42)));
        LinearLayout text = Ui.column(this);
        text.addView(Ui.text(this, s.label, 15, Ui.TEXT, true));
        TextView q = Ui.text(this, s.query, 13, Ui.MUTED, false);
        q.setMaxLines(2);
        text.addView(q);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        lp.leftMargin = Ui.dp(this, 12);
        row.addView(text, lp);
        row.addView(Ui.text(this, "↗", 18, Ui.MUTED, true));
        row.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { open(s); }
        });
        return row;
    }

    /** Opens in the app when it is installed, otherwise in the browser. */
    private void open(Inspiration.Search s) {
        Intent i = new Intent(Intent.ACTION_VIEW, Uri.parse(s.url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        String pkg = s.app.equals("Instagram") ? "com.instagram.android"
                : s.app.equals("YouTube") ? "com.google.android.youtube" : "com.pinterest";
        if (getPackageManager().getLaunchIntentForPackage(pkg) != null) i.setPackage(pkg);
        try {
            startActivity(i);
        } catch (Exception e) {
            try {
                startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(s.url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            } catch (Exception e2) {
                Toast.makeText(this, "No app can open this link", Toast.LENGTH_SHORT).show();
            }
        }
    }

    // ------------------------------------------------------------------ recent searches

    private SharedPreferences prefs() {
        return getSharedPreferences("adaa", MODE_PRIVATE);
    }

    private void remember(String w) {
        List<String> list = recent();
        list.remove(w);
        list.add(0, w);
        while (list.size() > 6) list.remove(list.size() - 1);
        prefs().edit().putString("recent_places", String.join("\n", list)).apply();
        showRecent();
    }

    private List<String> recent() {
        List<String> out = new ArrayList<>();
        for (String s : prefs().getString("recent_places", "").split("\n")) if (!s.trim().isEmpty()) out.add(s.trim());
        return out;
    }

    private void showRecent() {
        recentRow.removeAllViews();
        for (final String s : recent()) {
            TextView c = Ui.chip(this, "↺ " + s);
            c.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    where.setText(s);
                    search();
                }
            });
            Ui.addTo(recentRow, c);
        }
    }
}
