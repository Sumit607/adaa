package com.adaa.studio.ui;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import com.adaa.studio.core.Grades;
import com.adaa.studio.core.Shot;
import com.adaa.studio.core.ShotLibrary;

/** One Shot Card in full: the pose, how to stand, where to hold the phone, what to wear, light and grade. */
public class ShotActivity extends Activity {
    static final String EXTRA_ID = "shot_id";
    private static final int PICK_PHOTO = 42;
    private Shot shot;
    private TextView saveBtn;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().setStatusBarColor(Ui.BG);
        shot = ShotLibrary.byId(getIntent().getStringExtra(EXTRA_ID));
        if (shot == null) {
            finish();
            return;
        }
        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(Ui.BG);
        LinearLayout col = Ui.column(this);
        col.setPadding(0, 0, 0, Ui.dp(this, 32));
        scroll.addView(col);

        FrameLayout hero = new FrameLayout(this);
        final boolean hasPhoto = ShotPhotos.has(this, shot.id);
        if (hasPhoto) {
            // the real reference photo, with the pose outline as a small inset
            android.widget.ImageView photo = new android.widget.ImageView(this);
            photo.setScaleType(android.widget.ImageView.ScaleType.CENTER_CROP);
            photo.setContentDescription("reference photo");
            photo.setImageBitmap(ShotPhotos.load(this, shot.id, 1080));
            hero.addView(photo, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
            PoseView inset = new PoseView(this);
            inset.setShot(shot, false);
            inset.setContentDescription("pose outline");
            inset.setClipToOutline(true);
            inset.setOutlineProvider(new android.view.ViewOutlineProvider() {
                @Override public void getOutline(View view, android.graphics.Outline o) {
                    o.setRoundRect(0, 0, view.getWidth(), view.getHeight(), Ui.dp(ShotActivity.this, 10));
                }
            });
            inset.setElevation(Ui.dp(this, 6));
            FrameLayout.LayoutParams ilp = new FrameLayout.LayoutParams(Ui.dp(this, 70), Ui.dp(this, 96), Gravity.END | Gravity.BOTTOM);
            ilp.setMargins(0, 0, Ui.dp(this, 14), Ui.dp(this, 14));
            hero.addView(inset, ilp);
            String credit = ShotPhotos.credit(this, shot.id);
            if (credit != null) {
                TextView cr = Ui.text(this, credit, 11, 0xFFFFFFFF, false);
                cr.setPadding(Ui.dp(this, 8), Ui.dp(this, 3), Ui.dp(this, 8), Ui.dp(this, 3));
                cr.setBackground(Ui.round(0x88000000, Ui.dp(this, 8)));
                cr.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) {
                    String link = ShotPhotos.link(ShotActivity.this, shot.id);
                    if (link != null) {
                        try { startActivity(new Intent(Intent.ACTION_VIEW, android.net.Uri.parse(link))); } catch (Exception ignored) { }
                    }
                } });
                FrameLayout.LayoutParams clp = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.START | Gravity.BOTTOM);
                clp.setMargins(Ui.dp(this, 12), 0, 0, Ui.dp(this, 12));
                hero.addView(cr, clp);
            }
        } else {
            PoseView pv = new PoseView(this);
            pv.setShot(shot, false);
            hero.addView(pv, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        }
        TextView back = Ui.text(this, "←", 22, 0xFFFFFFFF, true);
        back.setGravity(Gravity.CENTER);
        back.setContentDescription("Back");
        Ui.ripple(back, Ui.round(0x55000000, Ui.dp(this, 22)));
        back.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { finish(); } });
        FrameLayout.LayoutParams blp = new FrameLayout.LayoutParams(Ui.dp(this, 44), Ui.dp(this, 44));
        blp.setMargins(Ui.dp(this, 14), Ui.dp(this, 14), 0, 0);
        hero.addView(back, blp);
        if (shot.trending) {
            TextView tr = Ui.text(this, "Trending", 12, 0xFFFFFFFF, true);
            tr.setPadding(Ui.dp(this, 10), Ui.dp(this, 4), Ui.dp(this, 10), Ui.dp(this, 4));
            tr.setBackground(Ui.accentGradient(Ui.dp(this, 12)));
            FrameLayout.LayoutParams tlp = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.END | Gravity.TOP);
            tlp.setMargins(0, Ui.dp(this, 24), Ui.dp(this, 16), 0);
            hero.addView(tr, tlp);
        }
        col.addView(hero, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, hasPhoto ? 440 : 340)));

        LinearLayout body = Ui.column(this);
        body.setPadding(Ui.dp(this, 20), Ui.dp(this, 18), Ui.dp(this, 20), 0);
        body.addView(Ui.text(this, shot.title, 24, Ui.TEXT, true));
        TextView meta = Ui.text(this, shot.subjectLabel() + " · " + Ui.cap(String.join(", ", shot.places))
                + (shot.occasions.isEmpty() ? "" : " · " + String.join(", ", shot.occasions)), 14, Ui.MUTED, false);
        meta.setPadding(0, Ui.dp(this, 4), 0, Ui.dp(this, 12));
        body.addView(meta);

        LinearLayout actions = Ui.row(this, 10);
        TextView tryBtn = Ui.button(this, "Try this shot", true);
        tryBtn.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { startActivity(new Intent(ShotActivity.this, CameraActivity.class).putExtra(EXTRA_ID, shot.id)); } });
        saveBtn = Ui.button(this, "", false);
        updateSave();
        saveBtn.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) {
            Ui.toggleSaved(ShotActivity.this, shot.id);
            updateSave();
        } });
        actions.addView(tryBtn, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.4f));
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        slp.leftMargin = Ui.dp(this, 10);
        actions.addView(saveBtn, slp);
        body.addView(actions);

        section(body, "How to pose", null);
        for (int i = 0; i < shot.steps.size(); i++) {
            LinearLayout step = Ui.row(this, 12);
            step.setGravity(Gravity.TOP);
            TextView n = Ui.text(this, String.valueOf(i + 1), 14, 0xFFFFFFFF, true);
            n.setGravity(Gravity.CENTER);
            n.setBackground(Ui.accentGradient(Ui.dp(this, 13)));
            step.addView(n, new LinearLayout.LayoutParams(Ui.dp(this, 26), Ui.dp(this, 26)));
            TextView st = Ui.text(this, shot.steps.get(i), 15, Ui.TEXT, false);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            lp.leftMargin = Ui.dp(this, 12);
            step.addView(st, lp);
            body.addView(step, Ui.margins(this, 0, 0, 0, 10));
        }
        section(body, "Camera angle", shot.angle);
        section(body, "Framing", shot.framing);
        section(body, "Outfit", shot.outfitTip);
        section(body, "Light", shot.lightTip);
        Grades.Grade g = Grades.byId(shot.gradeId);
        if (g != null) section(body, "Colour grade: " + g.name, g.about);
        section(body, "Post it as", shot.format);
        if (!shot.reelIdea.isEmpty()) section(body, "Reel idea", shot.reelIdea);

        TextView editBtn = Ui.button(this, "Edit a photo with this look", false);
        editBtn.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) {
            Intent i = new Intent(Intent.ACTION_GET_CONTENT);
            i.setType("image/*");
            i.addCategory(Intent.CATEGORY_OPENABLE);
            startActivityForResult(Intent.createChooser(i, "Pick a photo"), PICK_PHOTO);
        } });
        body.addView(editBtn, Ui.margins(this, 0, 22, 0, 0));
        col.addView(body);
        setContentView(scroll);
    }

    private void updateSave() {
        boolean on = Ui.saved(this).contains(shot.id);
        saveBtn.setText(on ? "♥ Saved" : "♡ Save");
        saveBtn.setTextColor(on ? Ui.ACCENT : Ui.TEXT);
    }

    private void section(LinearLayout body, String title, String text) {
        TextView t = Ui.text(this, title, 13, Ui.ACCENT_2, true);
        t.setAllCaps(true);
        t.setLetterSpacing(0.06f);
        t.setPadding(0, Ui.dp(this, 22), 0, Ui.dp(this, 8));
        body.addView(t);
        if (text != null) body.addView(Ui.text(this, text, 15, Ui.TEXT, false));
    }

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req == PICK_PHOTO && res == RESULT_OK && data != null && data.getData() != null) {
            Intent e = new Intent(this, EditorActivity.class);
            e.setData(data.getData());
            e.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            e.putExtra(EXTRA_ID, shot.id);
            startActivity(e);
        }
    }
}
