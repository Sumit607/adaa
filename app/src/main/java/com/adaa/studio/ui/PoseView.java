package com.adaa.studio.ui;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Shader;
import android.view.MotionEvent;
import android.view.View;

import com.adaa.studio.core.Grades;
import com.adaa.studio.core.Look;
import com.adaa.studio.core.Pose;
import com.adaa.studio.core.Px;
import com.adaa.studio.core.Shot;

/**
 * Draws a Shot Card's people as pose outlines. Two looks:
 * card mode (graded gradient background, solid figures) and overlay mode
 * (white outline over the live camera, draggable, with adjustable size and opacity).
 */
public class PoseView extends View {
    private Shot shot;
    private boolean overlay;
    private float userScale = 1f, offsetX, offsetY, opacity = 0.75f;
    private int bgTop, bgBottom;
    private final Paint bone = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint glow = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint ground = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private float lastX, lastY;

    public PoseView(Context c) {
        super(c);
        bone.setStyle(Paint.Style.STROKE);
        bone.setStrokeCap(Paint.Cap.ROUND);
        bone.setStrokeJoin(Paint.Join.ROUND);
        glow.setStyle(Paint.Style.STROKE);
        glow.setStrokeCap(Paint.Cap.ROUND);
        glow.setStrokeJoin(Paint.Join.ROUND);
        ground.setStyle(Paint.Style.STROKE);
    }

    public void setShot(Shot s, boolean overlayMode) {
        shot = s;
        overlay = overlayMode;
        if (!overlay && s != null) {
            int[] base = baseColors(s.light);
            Grades.Grade g = Grades.byId(s.gradeId);
            Look look = g == null ? new Look() : g.look;
            Px px = look.apply(new Px(2, 1, new int[]{base[0], base[1]}), 1f);
            bgTop = px.p[0];
            bgBottom = px.p[1];
        }
        invalidate();
    }

    public void setOpacity(float o) { opacity = o; invalidate(); }
    public void setUserScale(float s) { userScale = s; invalidate(); }
    public void resetPosition() { offsetX = 0; offsetY = 0; invalidate(); }

    private static int[] baseColors(String light) {
        switch (light) {
            case Shot.GOLDEN: return new int[]{0xFFF6B46B, 0xFF7A4B8C};
            case Shot.NIGHT: return new int[]{0xFF1B2240, 0xFF5A3470};
            case Shot.INDOOR: return new int[]{0xFFD7B89C, 0xFF6B4F3F};
            case Shot.DAY: return new int[]{0xFF8EC5FC, 0xFF4B6A9B};
            default: return new int[]{0xFF9AA5B8, 0xFF3D4458};
        }
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        if (!overlay) return super.onTouchEvent(e);
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                lastX = e.getX();
                lastY = e.getY();
                return true;
            case MotionEvent.ACTION_MOVE:
                offsetX += e.getX() - lastX;
                offsetY += e.getY() - lastY;
                lastX = e.getX();
                lastY = e.getY();
                invalidate();
                return true;
            default:
                return true;
        }
    }

    @Override
    protected void onDraw(Canvas c) {
        int w = getWidth(), h = getHeight();
        if (w == 0 || h == 0) return;
        if (!overlay) {
            fill.setShader(new LinearGradient(0, 0, 0, h, bgTop, bgBottom, Shader.TileMode.CLAMP));
            fill.setStyle(Paint.Style.FILL);
            c.drawRect(0, 0, w, h, fill);
            fill.setShader(null);
        }
        if (shot == null) return;
        float groundY = h * (overlay ? 0.92f : 0.94f);
        if (!overlay) {
            ground.setColor(0x33FFFFFF);
            ground.setStrokeWidth(Math.max(1f, h * 0.006f));
            c.drawLine(w * 0.06f, groundY, w * 0.94f, groundY, ground);
        }
        c.save();
        c.translate(offsetX, offsetY);
        c.scale(userScale, userScale, w / 2f, groundY);
        // draw the furthest (smallest) people first
        java.util.List<Pose.Figure> figs = new java.util.ArrayList<>(shot.figures);
        java.util.Collections.sort(figs, new java.util.Comparator<Pose.Figure>() { @Override public int compare(Pose.Figure a, Pose.Figure b) { return Float.compare(a.scale, b.scale); } });
        for (Pose.Figure f : figs) drawFigure(c, f, w, h, groundY);
        c.restore();
    }

    private void drawFigure(Canvas c, Pose.Figure f, int w, int h, float groundY) {
        Pose p = f.pose;
        float figH = h * 0.86f * f.scale;
        float figW = figH / 2f;
        float bottom = groundY - (1f - f.scale) * h * 0.16f;
        float left = f.cx * w - figW / 2f;
        float stroke = Math.max(3f, figH * (overlay ? 0.028f : 0.05f));
        float[] xs = new float[Pose.JOINTS], ys = new float[Pose.JOINTS];
        float pb = p.bottom();
        for (int j = 0; j < Pose.JOINTS; j++) {
            xs[j] = left + p.x(j, f.mirror) / 100f * figW;
            ys[j] = bottom - (pb - p.y(j)) / 200f * figH;
        }
        int a = Math.round(255 * opacity);
        if (overlay) {
            glow.setColor((Math.round(a * 0.45f) << 24));
            glow.setStrokeWidth(stroke * 2.4f);
            drawBones(c, xs, ys, glow);
            bone.setColor((a << 24) | 0xFFFFFF);
        } else {
            bone.setColor(0xEEFFFFFF);
        }
        bone.setStrokeWidth(stroke);
        drawBones(c, xs, ys, bone);
        // head
        float headR = figH * 0.055f;
        float hx = xs[0], hy = ys[0];
        if (overlay) {
            glow.setStrokeWidth(stroke * 2.4f);
            c.drawCircle(hx, hy, headR, glow);
            c.drawCircle(hx, hy, headR, bone);
        } else {
            fill.setStyle(Paint.Style.FILL);
            fill.setColor(0xEEFFFFFF);
            c.drawCircle(hx, hy, headR, fill);
        }
        // neck to head
        c.drawLine(xs[1], ys[1], hx, hy + headR * 0.8f, bone);
    }

    private void drawBones(Canvas c, float[] xs, float[] ys, Paint paint) {
        path.reset();
        int[] b = Pose.BONES;
        for (int i = 0; i < b.length; i += 2) {
            path.moveTo(xs[b[i]], ys[b[i]]);
            path.lineTo(xs[b[i + 1]], ys[b[i + 1]]);
        }
        c.drawPath(path, paint);
    }
}
