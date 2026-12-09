package com.adaa.studio.ui;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import com.adaa.studio.core.Grades;
import com.adaa.studio.core.Recommender;
import com.adaa.studio.core.Shot;
import com.adaa.studio.core.ShotLibrary;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;

/** Discover: "what should I shoot right now?" */
public class MainActivity extends Activity {
    private static final int PICK_PHOTO = 41;
    /** Open Discover already filtered to a place (used by Find inspiration). */
    static final String EXTRA_PLACE = "place";
    private static final java.util.concurrent.ExecutorService THUMBS = java.util.concurrent.Executors.newFixedThreadPool(2);

    private final Recommender.Query query = new Recommender.Query();
    private boolean savedOnly;
    private LinearLayout results;
    private TextView countLine;
    private final List<TextView> subjectChips = new ArrayList<>();
    private TextView navDiscover, navSaved;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().setStatusBarColor(Ui.BG);
        getWindow().setNavigationBarColor(Ui.SURFACE);

        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(Ui.BG);

        ScrollView scroll = new ScrollView(this);
        scroll.setClipToPadding(false);
        scroll.setPadding(0, 0, 0, Ui.dp(this, 84));
        LinearLayout col = Ui.column(this);
        scroll.addView(col);

        // header
        LinearLayout head = Ui.column(this);
        head.setPadding(Ui.dp(this, 20), Ui.dp(this, 28), Ui.dp(this, 20), Ui.dp(this, 8));
        TextView logo = Ui.text(this, "Adaa", 30, Ui.TEXT, true);
        head.addView(logo);
        int hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY);
        query.hour = hour;
        String light = Recommender.lightNow(hour);
        String lightLabel = light.equals(Shot.GOLDEN) ? "It's golden hour - perfect light right now."
                : light.equals(Shot.NIGHT) ? "Night time - ideas that shine after dark come first."
                : "Daylight - ideas for bright, even light come first.";
        head.addView(Ui.text(this, "What should you shoot today?", 16, Ui.MUTED, false));
        TextView lightTv = Ui.text(this, lightLabel, 13, Ui.ACCENT_2, false);
        lightTv.setPadding(0, Ui.dp(this, 6), 0, 0);
        head.addView(lightTv);
        col.addView(head);

        // search
        EditText search = new EditText(this);
        search.setHint("Search: saree temple, couple beach, group...");
        search.setHintTextColor(Ui.MUTED);
        search.setTextColor(Ui.TEXT);
        search.setSingleLine(true);
        search.setImeOptions(EditorInfo.IME_ACTION_SEARCH);
        search.setBackground(Ui.round(Ui.SURFACE, Ui.dp(this, 14)));
        search.setPadding(Ui.dp(this, 16), Ui.dp(this, 12), Ui.dp(this, 16), Ui.dp(this, 12));
        search.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int c, int d) {}
            public void onTextChanged(CharSequence s, int a, int c, int d) {}
            public void afterTextChanged(Editable e) {
                query.search = e.toString();
                refresh();
            }
        });
        col.addView(search, Ui.margins(this, 16, 8, 16, 8));

        // Find inspiration banner
        LinearLayout banner = Ui.column(this);
        banner.setPadding(Ui.dp(this, 16), Ui.dp(this, 14), Ui.dp(this, 16), Ui.dp(this, 14));
        Ui.ripple(banner, Ui.accentGradient(Ui.dp(this, 18)));
        banner.setContentDescription("Find inspiration");
        banner.addView(Ui.text(this, "\u2728  Find aesthetic photos & Reels", 16, Color.WHITE, true));
        banner.addView(Ui.text(this, "Search any place - beach, cafe, fort, jungle, Hampi, Goa - on Instagram, YouTube and Pinterest", 13, 0xEEFFFFFF, false));
        banner.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) {
            startActivity(new Intent(MainActivity.this, InspireActivity.class));
        } });
        col.addView(banner, Ui.margins(this, 16, 4, 16, 4));

        // who is in the photo
        col.addView(label("Who's in the photo?"));
        LinearLayout subjects = Ui.row(this, 8);
        addSubjectChip(subjects, "Everyone", null);
        addSubjectChip(subjects, "Men", Shot.MEN);
        addSubjectChip(subjects, "Women", Shot.WOMEN);
        addSubjectChip(subjects, "Couple", Shot.COUPLE);
        addSubjectChip(subjects, "2 friends", Shot.FRIENDS);
        addSubjectChip(subjects, "Group", Shot.GROUP);
        subjectChips.get(0).setSelected(true);
        col.addView(Ui.hscroll(this, subjects));

        col.addView(label("Where are you?"));
        query.place = getIntent().getStringExtra(EXTRA_PLACE);
        col.addView(filterRow(ShotLibrary.PLACES, "Anywhere", query.place, new Setter() { @Override public void set(String v) { query.place = v; } }));
        col.addView(label("Occasion"));
        col.addView(filterRow(ShotLibrary.OCCASIONS, "Any", null, new Setter() { @Override public void set(String v) { query.occasion = v; } }));
        col.addView(label("Outfit"));
        col.addView(filterRow(ShotLibrary.OUTFITS, "Any", null, new Setter() { @Override public void set(String v) { query.outfit = v; } }));

        LinearLayout trendRow = Ui.row(this, 8);
        TextView trending = Ui.chip(this, "Trending only");
        trending.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) {
            query.trendingOnly = !query.trendingOnly;
            v.setSelected(query.trendingOnly);
            refresh();
        } });
        Ui.addTo(trendRow, trending);
        LinearLayout.LayoutParams tlp = Ui.margins(this, 0, 12, 0, 0);
        col.addView(Ui.hscroll(this, trendRow), tlp);

        countLine = Ui.text(this, "", 13, Ui.MUTED, false);
        countLine.setPadding(Ui.dp(this, 20), Ui.dp(this, 18), Ui.dp(this, 20), Ui.dp(this, 4));
        col.addView(countLine);

        results = Ui.column(this);
        results.setPadding(Ui.dp(this, 16), 0, Ui.dp(this, 16), 0);
        col.addView(results);

        root.addView(scroll, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        root.addView(bottomBar(), new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, 68), Gravity.BOTTOM));
        setContentView(root);
        refresh();
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        if (intent.hasExtra(EXTRA_PLACE)) {
            setIntent(intent);
            recreate();
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        refresh(); // saved hearts may have changed
    }

    private TextView label(String s) {
        TextView t = Ui.text(this, s, 14, Ui.TEXT, true);
        t.setPadding(Ui.dp(this, 20), Ui.dp(this, 14), Ui.dp(this, 20), Ui.dp(this, 8));
        return t;
    }

    private void addSubjectChip(LinearLayout row, String label, String subject) {
        TextView c = Ui.chip(this, label);
        c.setContentDescription("subject " + label);
        c.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) {
            for (TextView o : subjectChips) o.setSelected(false);
            v.setSelected(true);
            query.subject = subject;
            refresh();
        } });
        subjectChips.add(c);
        Ui.addTo(row, c);
    }

    private interface Setter { void set(String v); }

    private View filterRow(String[] values, String anyLabel, String initial, Setter setter) {
        LinearLayout row = Ui.row(this, 8);
        List<TextView> chips = new ArrayList<>();
        TextView any = Ui.chip(this, anyLabel);
        any.setSelected(initial == null);
        chips.add(any);
        Ui.addTo(row, any);
        any.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) {
            for (TextView o : chips) o.setSelected(false);
            v.setSelected(true);
            setter.set(null);
            refresh();
        } });
        for (String val : values) {
            TextView c = Ui.chip(this, Ui.cap(val));
            c.setSelected(val.equals(initial));
            chips.add(c);
            Ui.addTo(row, c);
            c.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) {
                boolean wasOn = v.isSelected();
                for (TextView o : chips) o.setSelected(false);
                if (wasOn) {
                    any.setSelected(true);
                    setter.set(null);
                } else {
                    v.setSelected(true);
                    setter.set(val);
                }
                refresh();
            } });
        }
        return Ui.hscroll(this, row);
    }

    private View bottomBar() {
        LinearLayout bar = Ui.row(this, 0);
        bar.setBackgroundColor(Ui.SURFACE);
        bar.setElevation(Ui.dp(this, 8));
        navDiscover = navItem("Discover");
        TextView edit = navItem("+  Edit a photo");
        edit.setTextColor(Color.WHITE);
        edit.setBackground(Ui.accentGradient(Ui.dp(this, 22)));
        navSaved = navItem("Saved");
        LinearLayout.LayoutParams side = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f);
        LinearLayout.LayoutParams mid = new LinearLayout.LayoutParams(0, Ui.dp(this, 44), 1.3f);
        bar.addView(navDiscover, side);
        bar.addView(edit, mid);
        bar.addView(navSaved, side);
        navDiscover.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { savedOnly = false; refresh(); } });
        navSaved.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { savedOnly = true; refresh(); } });
        edit.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { pickPhoto(); } });
        return bar;
    }

    private TextView navItem(String s) {
        TextView t = Ui.text(this, s, 14, Ui.MUTED, true);
        t.setGravity(Gravity.CENTER);
        t.setClickable(true);
        return t;
    }

    private void pickPhoto() {
        Intent i = new Intent(Intent.ACTION_GET_CONTENT);
        i.setType("image/*");
        i.addCategory(Intent.CATEGORY_OPENABLE);
        try {
            startActivityForResult(Intent.createChooser(i, "Pick a photo to edit"), PICK_PHOTO);
        } catch (Exception e) {
            startActivity(new Intent(this, EditorActivity.class).putExtra(EditorActivity.EXTRA_SAMPLE, true));
        }
    }

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req == PICK_PHOTO && res == RESULT_OK && data != null && data.getData() != null) {
            Intent e = new Intent(this, EditorActivity.class);
            e.setData(data.getData());
            e.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            startActivity(e);
        }
    }

    private void refresh() {
        if (results == null) return;
        navDiscover.setTextColor(savedOnly ? Ui.MUTED : Ui.ACCENT);
        navSaved.setTextColor(savedOnly ? Ui.ACCENT : Ui.MUTED);
        query.saved = Ui.saved(this);
        List<Recommender.Ranked> ranked = Recommender.rank(ShotLibrary.all(), query);
        results.removeAllViews();
        int shown = 0;
        for (Recommender.Ranked r : ranked) {
            if (savedOnly && !query.saved.contains(r.shot.id)) continue;
            results.addView(card(r), Ui.margins(this, 0, 0, 0, 12));
            shown++;
        }
        countLine.setText(savedOnly
                ? (shown == 0 ? "No saved ideas yet - tap the heart on any idea." : shown + " saved ideas")
                : shown == 0 ? "No ideas match - try fewer filters." : shown + " ideas, best match first");
    }

    private View card(Recommender.Ranked r) {
        Shot s = r.shot;
        LinearLayout card = Ui.row(this, 0);
        card.setGravity(Gravity.TOP);
        card.setPadding(Ui.dp(this, 10), Ui.dp(this, 10), Ui.dp(this, 14), Ui.dp(this, 10));
        Ui.ripple(card, Ui.round(Ui.SURFACE, Ui.dp(this, 18)));
        card.setContentDescription("idea " + s.title);

        final View thumb;
        if (ShotPhotos.has(this, s.id)) {
            final ImageView iv = new ImageView(this);
            iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
            iv.setBackgroundColor(Ui.SURFACE_2);
            iv.setContentDescription("photo " + s.title);
            final String id = s.id;
            THUMBS.execute(new Runnable() { @Override public void run() {
                final android.graphics.Bitmap bm = ShotPhotos.load(MainActivity.this, id, 360);
                iv.post(new Runnable() { @Override public void run() { iv.setImageBitmap(bm); } });
            } });
            thumb = iv;
        } else {
            PoseView pv = new PoseView(this);
            pv.setShot(s, false);
            thumb = pv;
        }
        thumb.setClipToOutline(true);
        thumb.setOutlineProvider(new android.view.ViewOutlineProvider() {
            @Override
            public void getOutline(View view, android.graphics.Outline o) {
                o.setRoundRect(0, 0, view.getWidth(), view.getHeight(), Ui.dp(MainActivity.this, 12));
            }
        });
        card.addView(thumb, new LinearLayout.LayoutParams(Ui.dp(this, 96), Ui.dp(this, 128)));

        LinearLayout info = Ui.column(this);
        info.setPadding(Ui.dp(this, 14), Ui.dp(this, 2), 0, 0);
        LinearLayout titleRow = Ui.row(this, 6);
        TextView title = Ui.text(this, s.title, 16, Ui.TEXT, true);
        titleRow.addView(title, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        if (query.saved.contains(s.id)) titleRow.addView(Ui.text(this, "♥", 16, Ui.ACCENT, true));
        info.addView(titleRow);
        info.addView(Ui.text(this, s.subjectLabel() + " · " + Ui.cap(String.join(", ", s.places)), 13, Ui.MUTED, false));
        if (!r.why().isEmpty()) {
            TextView why = Ui.text(this, Ui.cap(r.why()), 13, Ui.ACCENT_2, false);
            why.setPadding(0, Ui.dp(this, 6), 0, 0);
            info.addView(why);
        }
        TextView tip = Ui.text(this, s.angle, 13, Ui.TEXT, false);
        tip.setPadding(0, Ui.dp(this, 6), 0, 0);
        tip.setMaxLines(2);
        info.addView(tip);
        Grades.Grade g = Grades.byId(s.gradeId);
        if (g != null) {
            TextView gr = Ui.text(this, "Grade: " + g.name, 12, Ui.MUTED, false);
            gr.setPadding(0, Ui.dp(this, 6), 0, 0);
            info.addView(gr);
        }
        card.addView(info, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        card.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { startActivity(new Intent(MainActivity.this, ShotActivity.class).putExtra(ShotActivity.EXTRA_ID, s.id)); } });
        return card;
    }
}
