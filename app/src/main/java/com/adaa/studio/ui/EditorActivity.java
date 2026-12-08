package com.adaa.studio.ui;

import android.app.Activity;
import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.ImageDecoder;
import android.net.Uri;
import android.os.Bundle;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.provider.MediaStore;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import com.adaa.studio.core.Enhancer;
import com.adaa.studio.core.Grades;
import com.adaa.studio.core.ImageStats;
import com.adaa.studio.core.Look;
import com.adaa.studio.core.Px;
import com.adaa.studio.core.Shot;
import com.adaa.studio.core.ShotLibrary;

import java.io.File;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Editor: AI Enhance, colour-grade suggestions, adjustments, Instagram crops, save and share. */
public class EditorActivity extends Activity {
    static final String EXTRA_FILE = "file";
    static final String EXTRA_SAMPLE = "sample";
    /** Long side of the photo we work on and export. Instagram shows 1080 px; this leaves headroom. */
    static final int WORK_SIDE = 2048;
    static final int PREVIEW_SIDE = 1080;

    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private final Handler main = new Handler(Looper.getMainLooper());
    private volatile int generation;

    private Px original, small;
    private ImageStats stats;
    private String placeHint;
    private Enhancer.Mode mode;
    private float enhanceStrength = 1f;
    private final Map<Enhancer.Mode, Px> enhanceCache = new EnumMap<>(Enhancer.Mode.class);
    private Grades.Grade grade;
    private float gradeStrength = 0.8f;
    private final Look adjust = new Look();
    private float cropRatio; // 0 = original
    private Uri savedUri;
    private boolean dirtySinceSave = true;

    private ImageView image;
    private Bitmap shown, before;
    private ProgressBar busy;
    private TextView status;
    private FrameLayout panelHost;
    private final List<View> panels = new ArrayList<>();
    private final List<TextView> tabs = new ArrayList<>();
    private LinearLayout enhancePanel, gradePanel;
    private final List<TextView> modeChips = new ArrayList<>();
    private final List<View> gradeTiles = new ArrayList<>();

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().setStatusBarColor(Ui.BG);
        getWindow().setNavigationBarColor(Ui.SURFACE);
        Shot shot = ShotLibrary.byId(getIntent().getStringExtra(ShotActivity.EXTRA_ID));
        if (shot != null) {
            grade = Grades.byId(shot.gradeId);
            placeHint = shot.places.isEmpty() ? null : shot.places.get(0);
        }

        LinearLayout root = Ui.column(this);
        root.setBackgroundColor(Ui.BG);

        // top bar
        LinearLayout bar = Ui.row(this, 10);
        bar.setPadding(Ui.dp(this, 12), Ui.dp(this, 10), Ui.dp(this, 12), Ui.dp(this, 10));
        TextView back = Ui.text(this, "←", 22, Ui.TEXT, true);
        back.setContentDescription("Back");
        back.setPadding(Ui.dp(this, 6), 0, Ui.dp(this, 6), 0);
        back.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { finish(); } });
        bar.addView(back);
        TextView title = Ui.text(this, "Edit", 18, Ui.TEXT, true);
        bar.addView(title, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView save = Ui.button(this, "Save", false);
        save.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { export(false); } });
        Ui.addTo(bar, save);
        TextView share = Ui.button(this, "Share", true);
        share.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { export(true); } });
        Ui.addTo(bar, share);
        root.addView(bar, Ui.matchWrap());

        // image
        FrameLayout stage = new FrameLayout(this);
        image = new ImageView(this);
        image.setScaleType(ImageView.ScaleType.FIT_CENTER);
        image.setContentDescription("photo - hold to compare with the original");
        image.setOnTouchListener(new View.OnTouchListener() { @Override public boolean onTouch(View v, MotionEvent e) {
            if (before == null || shown == null) return false;
            if (e.getActionMasked() == MotionEvent.ACTION_DOWN) {
                image.setImageBitmap(before);
                status.setText("Original");
            } else if (e.getActionMasked() == MotionEvent.ACTION_UP || e.getActionMasked() == MotionEvent.ACTION_CANCEL) {
                image.setImageBitmap(shown);
                status.setText("Hold the photo to compare");
            }
            return true;
        } });
        stage.addView(image, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        busy = new ProgressBar(this);
        stage.addView(busy, new FrameLayout.LayoutParams(Ui.dp(this, 48), Ui.dp(this, 48), Gravity.CENTER));
        status = Ui.text(this, "Loading photo...", 12, Ui.MUTED, false);
        status.setPadding(Ui.dp(this, 10), Ui.dp(this, 4), Ui.dp(this, 10), Ui.dp(this, 4));
        status.setBackground(Ui.round(0x99000000, Ui.dp(this, 10)));
        FrameLayout.LayoutParams slp = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        slp.bottomMargin = Ui.dp(this, 8);
        stage.addView(status, slp);
        root.addView(stage, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        // tabs
        LinearLayout tabRow = Ui.row(this, 0);
        tabRow.setBackgroundColor(Ui.SURFACE);
        String[] names = {"Enhance", "Grade", "Adjust", "Crop"};
        for (int i = 0; i < names.length; i++) {
            final int idx = i;
            TextView t = Ui.text(this, names[i], 15, Ui.MUTED, true);
            t.setGravity(Gravity.CENTER);
            t.setPadding(0, Ui.dp(this, 12), 0, Ui.dp(this, 12));
            t.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { showTab(idx); } });
            tabs.add(t);
            tabRow.addView(t, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        }
        root.addView(tabRow, Ui.matchWrap());

        panelHost = new FrameLayout(this);
        panelHost.setBackgroundColor(Ui.SURFACE);
        root.addView(panelHost, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, 250)));
        setContentView(root);
        load();
    }

    @Override
    protected void onDestroy() {
        worker.shutdownNow();
        super.onDestroy();
    }

    // ------------------------------------------------------------------ loading

    private void load() {
        Intent in = getIntent();
        Uri uri = in.getData();
        if (uri == null && Intent.ACTION_SEND.equals(in.getAction())) uri = in.getParcelableExtra(Intent.EXTRA_STREAM);
        final Uri source = uri;
        final String file = in.getStringExtra(EXTRA_FILE);
        final boolean sample = in.getBooleanExtra(EXTRA_SAMPLE, false) || (source == null && file == null);
        worker.execute(new Runnable() { @Override public void run() {
            try {
                ImageDecoder.Source src = file != null ? ImageDecoder.createSource(new File(file))
                        : !sample ? ImageDecoder.createSource(getContentResolver(), source)
                        : ImageDecoder.createSource(getAssets(), "sample.jpg");
                Bitmap bmp = ImageDecoder.decodeBitmap(src, new ImageDecoder.OnHeaderDecodedListener() { @Override public void onHeaderDecoded(ImageDecoder decoder, ImageDecoder.ImageInfo info, ImageDecoder.Source s) {
                    decoder.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE);
                    int w = info.getSize().getWidth(), h = info.getSize().getHeight();
                    int l = Math.max(w, h);
                    if (l > WORK_SIDE) {
                        float k = WORK_SIDE / (float) l;
                        decoder.setTargetSize(Math.max(1, Math.round(w * k)), Math.max(1, Math.round(h * k)));
                    }
                } });
                Px px = toPx(bmp);
                bmp.recycle();
                Px sm = px.shrink(PREVIEW_SIDE);
                ImageStats st = ImageStats.of(px);
                main.post(new Runnable() { @Override public void run() { onLoaded(px, sm, st, sample); } });
            } catch (Exception | OutOfMemoryError e) {
                main.post(new Runnable() { @Override public void run() {
                    busy.setVisibility(View.GONE);
                    status.setText("Couldn't open EditorActivity.this photo: " + e.getMessage());
                } });
            }
        } });
    }

    private void onLoaded(Px px, Px sm, ImageStats st, boolean sample) {
        original = px;
        small = sm;
        stats = st;
        buildPanels();
        showTab(0);
        render();
        if (sample) Toast.makeText(this, "Sample photo (NASA, public domain). Pick your own from Discover.", Toast.LENGTH_LONG).show();
    }

    static Px toPx(Bitmap b) {
        Px p = new Px(b.getWidth(), b.getHeight());
        b.getPixels(p.p, 0, p.w, 0, 0, p.w, p.h);
        return p;
    }

    static Bitmap toBitmap(Px p) {
        return Bitmap.createBitmap(p.p, p.w, p.h, Bitmap.Config.ARGB_8888);
    }

    // ------------------------------------------------------------------ rendering

    /** The full edit recipe applied to any size of the photo. */
    private Px pipeline(Px src, Px enhanced, boolean forExport) {
        Px x = src;
        if (mode != null) {
            Px e = enhanced != null ? enhanced : Enhancer.enhance(src, mode, 1f, forExport);
            Px base = e.w == src.w ? src : Enhancer.upscale2x(src);
            x = Px.mix(base, e, enhanceStrength);
        }
        if (grade != null) x = grade.look.apply(x, gradeStrength);
        adjust.protectSkin = false;
        x = adjust.apply(x, 1f);
        if (cropRatio > 0) x = x.cropToRatio(cropRatio);
        return x;
    }

    private void render() {
        if (small == null) return;
        final int gen = ++generation;
        busy.setVisibility(View.VISIBLE);
        dirtySinceSave = true;
        final Enhancer.Mode m = mode;
        worker.execute(new Runnable() { @Override public void run() {
            if (gen != generation) return;
            try {
                Px enh = null;
                if (m != null) {
                    enh = enhanceCache.get(m);
                    if (enh == null) {
                        enh = Enhancer.enhance(small, m, 1f, false);
                        enhanceCache.put(m, enh);
                    }
                }
                if (gen != generation) return;
                Px out = pipeline(small, enh, false);
                Px orig = cropRatio > 0 ? small.cropToRatio(cropRatio) : small;
                Bitmap ob = toBitmap(out), bb = toBitmap(orig);
                main.post(new Runnable() { @Override public void run() {
                    if (gen != generation) return;
                    shown = ob;
                    before = bb;
                    image.setImageBitmap(ob);
                    busy.setVisibility(View.GONE);
                    status.setText("Hold the photo to compare");
                } });
            } catch (OutOfMemoryError e) {
                main.post(new Runnable() { @Override public void run() { status.setText("Not enough memory for EditorActivity.this edit."); } });
            }
        } });
    }

    // ------------------------------------------------------------------ panels

    private void showTab(int idx) {
        for (int i = 0; i < tabs.size(); i++) tabs.get(i).setTextColor(i == idx ? Ui.ACCENT : Ui.MUTED);
        for (int i = 0; i < panels.size(); i++) panels.get(i).setVisibility(i == idx ? View.VISIBLE : View.GONE);
    }

    private void buildPanels() {
        panelHost.removeAllViews();
        panels.clear();
        panels.add(scroll(enhancePanel = buildEnhance()));
        panels.add(scroll(gradePanel = buildGrade()));
        panels.add(scroll(buildAdjust()));
        panels.add(scroll(buildCrop()));
        for (View p : panels) panelHost.addView(p, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
    }

    private View scroll(LinearLayout content) {
        ScrollView s = new ScrollView(this);
        content.setPadding(0, Ui.dp(this, 12), 0, Ui.dp(this, 16));
        s.addView(content);
        return s;
    }

    private TextView note(String s) {
        TextView t = Ui.text(this, s, 13, Ui.MUTED, false);
        t.setPadding(Ui.dp(this, 16), Ui.dp(this, 4), Ui.dp(this, 16), Ui.dp(this, 8));
        return t;
    }

    private LinearLayout buildEnhance() {
        LinearLayout p = Ui.column(this);
        Enhancer.Mode suggested = Enhancer.suggest(stats);
        TextView sug = Ui.text(this, "★ " + Enhancer.suggestReason(stats), 14, Ui.ACCENT_2, true);
        sug.setPadding(Ui.dp(this, 16), 0, Ui.dp(this, 16), Ui.dp(this, 10));
        p.addView(sug);
        LinearLayout row = Ui.row(this, 8);
        modeChips.clear();
        addModeChip(row, "Off", null);
        for (Enhancer.Mode m : Enhancer.Mode.values()) addModeChip(row, (m == suggested ? "★ " : "") + m.label, m);
        p.addView(Ui.hscroll(this, row));
        TextView about = note(Enhancer.Mode.NATURAL.about);
        about.setTag("about");
        p.addView(about);
        p.addView(slider("Strength", 0, 100, Math.round(enhanceStrength * 100), new IntSet() { @Override public void set(int v) {
            enhanceStrength = v / 100f;
            if (mode != null) render();
        } }));
        p.addView(note("Runs on your phone - no upload, works offline. Cleans noise and sharpens without changing faces. "
                + "HD Boost doubles photos under " + Enhancer.UPSCALE_BELOW + " px when you save."));
        syncModeChips();
        return p;
    }

    private void addModeChip(LinearLayout row, String label, Enhancer.Mode m) {
        TextView c = Ui.chip(this, label);
        c.setContentDescription("enhance " + (m == null ? "off" : m.label));
        c.setTag(m);
        c.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) {
            mode = m;
            syncModeChips();
            render();
        } });
        modeChips.add(c);
        Ui.addTo(row, c);
    }

    private void syncModeChips() {
        for (TextView c : modeChips) c.setSelected(c.getTag() == mode);
        if (enhancePanel != null) {
            TextView about = enhancePanel.findViewWithTag("about");
            if (about != null) about.setText(mode == null ? "Pick a mode to clean up and sharpen your photo." : mode.about);
        }
    }

    private LinearLayout buildGrade() {
        LinearLayout p = Ui.column(this);
        TextView scene = Ui.text(this, "Adaa sees: " + stats.describe(), 14, Ui.ACCENT_2, true);
        scene.setPadding(Ui.dp(this, 16), 0, Ui.dp(this, 16), Ui.dp(this, 6));
        p.addView(scene);
        p.addView(note("Suggested for this photo"));
        LinearLayout sugRow = Ui.row(this, 10);
        List<Grades.Suggestion> sug = Grades.suggest(stats, placeHint, 5);
        Px thumb = small.shrink(200);
        for (Grades.Suggestion s : sug) Ui.addTo(sugRow, gradeTile(s.grade, s.reason, thumb));
        p.addView(Ui.hscroll(this, sugRow));
        p.addView(note("All grades"));
        LinearLayout allRow = Ui.row(this, 10);
        Ui.addTo(allRow, gradeTile(null, "No grade", thumb));
        for (String pack : Grades.PACKS)
            for (Grades.Grade g : Grades.ALL) if (g.pack.equals(pack)) Ui.addTo(allRow, gradeTile(g, g.pack, thumb));
        p.addView(Ui.hscroll(this, allRow));
        p.addView(slider("Strength", 0, 100, Math.round(gradeStrength * 100), new IntSet() { @Override public void set(int v) {
            gradeStrength = v / 100f;
            if (grade != null) render();
        } }));
        syncGradeTiles();
        return p;
    }

    private View gradeTile(Grades.Grade g, String caption, Px thumb) {
        LinearLayout t = Ui.column(this);
        t.setTag(g);
        t.setPadding(Ui.dp(this, 6), Ui.dp(this, 6), Ui.dp(this, 6), Ui.dp(this, 8));
        t.setContentDescription("grade " + (g == null ? "none" : g.name));
        ImageView iv = new ImageView(this);
        iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
        iv.setClipToOutline(true);
        iv.setBackground(Ui.round(Ui.SURFACE_2, Ui.dp(this, 10)));
        t.addView(iv, new LinearLayout.LayoutParams(Ui.dp(this, 110), Ui.dp(this, 84)));
        worker.execute(new Runnable() { @Override public void run() {
            Bitmap tb = toBitmap(g == null ? thumb : g.look.apply(thumb, 1f));
            main.post(new Runnable() { @Override public void run() { iv.setImageBitmap(tb); } });
        } });
        TextView name = Ui.text(this, g == null ? "None" : g.name, 13, Ui.TEXT, true);
        name.setPadding(0, Ui.dp(this, 6), 0, 0);
        t.addView(name);
        TextView cap = Ui.text(this, caption, 11, Ui.MUTED, false);
        cap.setMaxLines(3);
        t.addView(cap, new LinearLayout.LayoutParams(Ui.dp(this, 110), ViewGroup.LayoutParams.WRAP_CONTENT));
        t.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) {
            grade = g;
            syncGradeTiles();
            render();
        } });
        gradeTiles.add(t);
        return t;
    }

    private void syncGradeTiles() {
        for (View v : gradeTiles) {
            boolean on = v.getTag() == grade;
            Ui.ripple(v, on ? Ui.stroke(Ui.SURFACE_2, Ui.ACCENT, Ui.dp(this, 2), Ui.dp(this, 14)) : Ui.round(Ui.SURFACE, Ui.dp(this, 14)));
        }
    }

    private interface FloatSet { void set(float v); }

    private LinearLayout buildAdjust() {
        LinearLayout p = Ui.column(this);
        List<SeekBar> bars = new ArrayList<>();
        addAdjust(p, bars, "Exposure", new FloatSet() { @Override public void set(float v) { adjust.exposure = v * 1f; } });
        addAdjust(p, bars, "Contrast", new FloatSet() { @Override public void set(float v) { adjust.contrast = v * 0.5f; } });
        addAdjust(p, bars, "Highlights", new FloatSet() { @Override public void set(float v) { adjust.highlights = v; } });
        addAdjust(p, bars, "Shadows", new FloatSet() { @Override public void set(float v) { adjust.shadows = v; } });
        addAdjust(p, bars, "Saturation", new FloatSet() { @Override public void set(float v) { adjust.saturation = v; } });
        addAdjust(p, bars, "Warmth", new FloatSet() { @Override public void set(float v) { adjust.warmth = v; } });
        addAdjust(p, bars, "Tint", new FloatSet() { @Override public void set(float v) { adjust.tint = v; } });
        addAdjust(p, bars, "Fade", new FloatSet() { @Override public void set(float v) { adjust.fade = Math.max(0, v) * 0.35f; } });
        addAdjust(p, bars, "Vignette", new FloatSet() { @Override public void set(float v) { adjust.vignette = Math.max(0, v); } });
        addAdjust(p, bars, "Grain", new FloatSet() { @Override public void set(float v) { adjust.grain = Math.max(0, v); } });
        TextView reset = Ui.button(this, "Reset adjustments", false);
        reset.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) {
            for (SeekBar s : bars) s.setProgress(100);
            render();
        } });
        p.addView(reset, Ui.margins(this, 16, 8, 16, 0));
        return p;
    }

    private void addAdjust(LinearLayout p, List<SeekBar> bars, String label, FloatSet set) {
        LinearLayout r = Ui.row(this, 8);
        r.setPadding(Ui.dp(this, 16), Ui.dp(this, 2), Ui.dp(this, 16), Ui.dp(this, 2));
        TextView t = Ui.text(this, label, 13, Ui.TEXT, false);
        r.addView(t, new LinearLayout.LayoutParams(Ui.dp(this, 86), ViewGroup.LayoutParams.WRAP_CONTENT));
        SeekBar s = new SeekBar(this);
        s.setContentDescription(label);
        s.setMax(200);
        s.setProgress(100);
        Ui.styleSeek(s);
        TextView val = Ui.text(this, "0", 12, Ui.MUTED, false);
        val.setGravity(Gravity.END);
        s.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            public void onProgressChanged(SeekBar sb, int pr, boolean user) {
                set.set((pr - 100) / 100f);
                val.setText(String.valueOf(pr - 100));
            }
            public void onStartTrackingTouch(SeekBar sb) {}
            public void onStopTrackingTouch(SeekBar sb) { render(); }
        });
        bars.add(s);
        r.addView(s, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        r.addView(val, new LinearLayout.LayoutParams(Ui.dp(this, 36), ViewGroup.LayoutParams.WRAP_CONTENT));
        p.addView(r);
    }

    private LinearLayout buildCrop() {
        LinearLayout p = Ui.column(this);
        p.addView(note("Instagram sizes - the photo is cropped from the centre."));
        String[] labels = {"Original", "4:5 Portrait post", "1:1 Square", "9:16 Story / Reel", "1.91:1 Landscape"};
        float[] ratios = {0f, 4f / 5f, 1f, 9f / 16f, 1.91f};
        LinearLayout col = Ui.column(this);
        List<TextView> chips = new ArrayList<>();
        for (int i = 0; i < labels.length; i++) {
            final float r = ratios[i];
            TextView c = Ui.chip(this, labels[i]);
            c.setSelected(r == cropRatio);
            c.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) {
                for (TextView o : chips) o.setSelected(false);
                v.setSelected(true);
                cropRatio = r;
                render();
            } });
            chips.add(c);
            col.addView(c, Ui.margins(this, 16, 0, 16, 8));
        }
        p.addView(col);
        return p;
    }

    private interface IntSet { void set(int v); }

    private View slider(String label, int min, int max, int start, IntSet cb) {
        LinearLayout r = Ui.row(this, 8);
        r.setPadding(Ui.dp(this, 16), Ui.dp(this, 10), Ui.dp(this, 16), 0);
        r.addView(Ui.text(this, label, 13, Ui.TEXT, false), new LinearLayout.LayoutParams(Ui.dp(this, 70), ViewGroup.LayoutParams.WRAP_CONTENT));
        SeekBar s = new SeekBar(this);
        s.setContentDescription(label);
        s.setMax(max - min);
        s.setProgress(start - min);
        Ui.styleSeek(s);
        s.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            public void onProgressChanged(SeekBar sb, int pr, boolean user) {}
            public void onStartTrackingTouch(SeekBar sb) {}
            public void onStopTrackingTouch(SeekBar sb) { cb.set(sb.getProgress() + min); }
        });
        r.addView(s, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        return r;
    }

    // ------------------------------------------------------------------ save and share

    private void export(boolean thenShare) {
        if (original == null) return;
        if (!dirtySinceSave && savedUri != null) {
            if (thenShare) share(savedUri);
            return;
        }
        busy.setVisibility(View.VISIBLE);
        status.setText("Saving full-quality photo...");
        final int gen = generation;
        worker.execute(new Runnable() { @Override public void run() {
            try {
                Px out = pipeline(original, null, true);
                Bitmap bmp = toBitmap(out);
                ContentResolver cr = getContentResolver();
                ContentValues v = new ContentValues();
                v.put(MediaStore.Images.Media.DISPLAY_NAME, "Adaa_" + System.currentTimeMillis() + ".jpg");
                v.put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg");
                v.put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/Adaa");
                v.put(MediaStore.Images.Media.IS_PENDING, 1);
                Uri uri = cr.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, v);
                if (uri == null) throw new IllegalStateException("gallery refused the file");
                try (OutputStream os = cr.openOutputStream(uri)) {
                    if (os == null || !bmp.compress(Bitmap.CompressFormat.JPEG, 95, os)) throw new IllegalStateException("could not write");
                }
                v.clear();
                v.put(MediaStore.Images.Media.IS_PENDING, 0);
                cr.update(uri, v, null, null);
                final String size = out.w + " x " + out.h;
                main.post(new Runnable() { @Override public void run() {
                    busy.setVisibility(View.GONE);
                    savedUri = uri;
                    if (gen == generation) dirtySinceSave = false;
                    status.setText("Saved to Pictures/Adaa · " + size);
                    Toast.makeText(EditorActivity.this, "Saved to Pictures/Adaa (" + size + ")", Toast.LENGTH_SHORT).show();
                    if (thenShare) share(uri);
                } });
            } catch (Exception | OutOfMemoryError e) {
                main.post(new Runnable() { @Override public void run() {
                    busy.setVisibility(View.GONE);
                    status.setText("Couldn't save: " + e.getMessage());
                } });
            }
        } });
    }

    private void share(Uri uri) {
        Intent send = new Intent(Intent.ACTION_SEND);
        send.setType("image/jpeg");
        send.putExtra(Intent.EXTRA_STREAM, uri);
        send.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        boolean hasInstagram = getPackageManager().getLaunchIntentForPackage("com.instagram.android") != null;
        if (hasInstagram) {
            Intent ig = new Intent(send).setPackage("com.instagram.android");
            Intent chooser = Intent.createChooser(send, "Share your photo");
            chooser.putExtra(Intent.EXTRA_INITIAL_INTENTS, new Intent[]{ig});
            startActivity(chooser);
        } else {
            startActivity(Intent.createChooser(send, "Share your photo"));
        }
    }
}
