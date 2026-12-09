package com.adaa.studio.ui;

import android.Manifest;
import android.app.Activity;
import android.content.ContentValues;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.ImageFormat;
import android.graphics.Matrix;
import android.graphics.SurfaceTexture;
import android.hardware.camera2.CameraAccessException;
import android.hardware.camera2.CameraCaptureSession;
import android.hardware.camera2.CameraCharacteristics;
import android.hardware.camera2.CameraDevice;
import android.hardware.camera2.CameraManager;
import android.hardware.camera2.CaptureRequest;
import android.hardware.camera2.params.StreamConfigurationMap;
import android.media.Image;
import android.media.ImageReader;
import android.net.Uri;
import android.os.Bundle;
import android.os.Environment;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.Looper;
import android.provider.MediaStore;
import android.util.Size;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.Surface;
import android.view.TextureView;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;

import com.adaa.studio.core.Shot;
import com.adaa.studio.core.ShotLibrary;

import java.io.File;
import java.io.FileOutputStream;
import java.nio.ByteBuffer;
import java.util.Arrays;

/** Guided camera: live preview with the Shot Card's pose outline on top. */
public class CameraActivity extends Activity implements TextureView.SurfaceTextureListener {
    private static final int REQ_CAMERA = 7;
    private static final int SYSTEM_CAMERA = 8;

    private Shot shot;
    private TextureView texture;
    private PoseView overlay;
    private TextView message, countdown, timerBtn, shutter;
    private View flash;
    private HandlerThread thread;
    private Handler bg;
    private final Handler main = new Handler(Looper.getMainLooper());
    private CameraDevice camera;
    private CameraCaptureSession session;
    private ImageReader reader;
    private Size previewSize;
    private int sensorOrientation = 90;
    private boolean front;
    private int timerSecs;
    private boolean busy;
    private Uri systemCameraUri;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        getWindow().setStatusBarColor(0xFF000000);
        getWindow().setNavigationBarColor(0xFF000000);
        shot = ShotLibrary.byId(getIntent().getStringExtra(ShotActivity.EXTRA_ID));

        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(0xFF000000);
        texture = new TextureView(this);
        root.addView(texture, full());
        overlay = new PoseView(this);
        overlay.setShot(shot, true);
        overlay.setContentDescription("pose outline");
        root.addView(overlay, full());
        flash = new View(this);
        flash.setBackgroundColor(0xFFFFFFFF);
        flash.setAlpha(0f);
        root.addView(flash, full());

        // top: back + the shot's key tip
        LinearLayout top = Ui.column(this);
        top.setPadding(Ui.dp(this, 14), Ui.dp(this, 14), Ui.dp(this, 14), Ui.dp(this, 14));
        top.setBackgroundColor(0x66000000);
        LinearLayout topRow = Ui.row(this, 12);
        TextView back = Ui.text(this, "←", 22, 0xFFFFFFFF, true);
        back.setContentDescription("Back");
        back.setPadding(Ui.dp(this, 6), 0, Ui.dp(this, 12), 0);
        back.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { finish(); } });
        topRow.addView(back);
        topRow.addView(Ui.text(this, shot == null ? "Camera" : shot.title, 16, 0xFFFFFFFF, true));
        top.addView(topRow);
        if (shot != null) {
            TextView tip = Ui.text(this, shot.angle + "\nDrag the outline to move it. Tap the shutter or press a volume button.", 13, 0xFFEDEDED, false);
            tip.setPadding(0, Ui.dp(this, 6), 0, 0);
            top.addView(tip);
        }
        root.addView(top, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP));

        // the reference photo in a corner; tap to make it bigger or smaller
        if (shot != null && ShotPhotos.has(this, shot.id)) {
            final android.widget.ImageView ref = new android.widget.ImageView(this);
            ref.setScaleType(android.widget.ImageView.ScaleType.CENTER_CROP);
            ref.setImageBitmap(ShotPhotos.load(this, shot.id, 540));
            ref.setContentDescription("reference photo");
            ref.setBackground(Ui.stroke(0xFF000000, 0xFFFFFFFF, Ui.dp(this, 2), Ui.dp(this, 10)));
            ref.setPadding(Ui.dp(this, 2), Ui.dp(this, 2), Ui.dp(this, 2), Ui.dp(this, 2));
            ref.setClipToOutline(true);
            final FrameLayout.LayoutParams rlp = new FrameLayout.LayoutParams(Ui.dp(this, 84), Ui.dp(this, 112), Gravity.END | Gravity.TOP);
            rlp.setMargins(0, Ui.dp(this, 150), Ui.dp(this, 12), 0);
            ref.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) {
                boolean big = rlp.width < Ui.dp(CameraActivity.this, 150);
                rlp.width = Ui.dp(CameraActivity.this, big ? 180 : 84);
                rlp.height = Ui.dp(CameraActivity.this, big ? 240 : 112);
                ref.setLayoutParams(rlp);
            } });
            root.addView(ref, rlp);
        }

        message = Ui.text(this, "", 16, 0xFFFFFFFF, false);
        message.setGravity(Gravity.CENTER);
        message.setPadding(Ui.dp(this, 32), 0, Ui.dp(this, 32), 0);
        root.addView(message, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER));
        countdown = Ui.text(this, "", 96, 0xFFFFFFFF, true);
        countdown.setGravity(Gravity.CENTER);
        root.addView(countdown, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER));

        // bottom controls
        LinearLayout bottom = Ui.column(this);
        bottom.setBackgroundColor(0x88000000);
        bottom.setPadding(Ui.dp(this, 18), Ui.dp(this, 10), Ui.dp(this, 18), Ui.dp(this, 22));
        if (shot != null) {
            bottom.addView(slider("Outline", 75, new OnValue() { @Override public void set(int p) { overlay.setOpacity(p / 100f); } }));
            bottom.addView(slider("Size", 50, new OnValue() { @Override public void set(int p) { overlay.setUserScale(0.5f + p / 100f); } }));
        }
        LinearLayout controls = Ui.row(this, 0);
        controls.setGravity(Gravity.CENTER);
        TextView flip = Ui.button(this, "Flip", false);
        flip.setContentDescription("Switch camera");
        flip.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) {
            front = !front;
            closeCamera();
            openCamera();
        } });
        shutter = new TextView(this);
        shutter.setContentDescription("Shutter");
        shutter.setBackground(Ui.stroke(0xFFFFFFFF, 0x88FF5A7A, Ui.dp(this, 5), Ui.dp(this, 40)));
        shutter.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { onShutter(); } });
        timerBtn = Ui.button(this, "Timer off", false);
        timerBtn.setContentDescription("Timer");
        timerBtn.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) {
            timerSecs = timerSecs == 0 ? 3 : timerSecs == 3 ? 10 : 0;
            timerBtn.setText(timerSecs == 0 ? "Timer off" : "Timer " + timerSecs + "s");
        } });
        controls.addView(flip, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(Ui.dp(this, 76), Ui.dp(this, 76));
        slp.setMargins(Ui.dp(this, 20), 0, Ui.dp(this, 20), 0);
        controls.addView(shutter, slp);
        controls.addView(timerBtn, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        bottom.addView(controls, Ui.margins(this, 0, 10, 0, 0));
        root.addView(bottom, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM));
        setContentView(root);
    }

    /** Volume buttons (or a hardware camera key) take the photo - easy for selfies and groups. */
    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        if (keyCode == KeyEvent.KEYCODE_VOLUME_DOWN || keyCode == KeyEvent.KEYCODE_VOLUME_UP || keyCode == KeyEvent.KEYCODE_CAMERA) {
            if (event.getRepeatCount() == 0) onShutter();
            return true;
        }
        return super.onKeyDown(keyCode, event);
    }

    private static FrameLayout.LayoutParams full() {
        return new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
    }

    private interface OnValue { void set(int p); }

    private View slider(String label, int start, OnValue cb) {
        LinearLayout r = Ui.row(this, 10);
        TextView t = Ui.text(this, label, 13, 0xFFFFFFFF, false);
        r.addView(t, new LinearLayout.LayoutParams(Ui.dp(this, 64), ViewGroup.LayoutParams.WRAP_CONTENT));
        SeekBar s = new SeekBar(this);
        s.setMax(100);
        s.setProgress(start);
        Ui.styleSeek(s);
        s.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            public void onProgressChanged(SeekBar sb, int p, boolean user) { cb.set(p); }
            public void onStartTrackingTouch(SeekBar sb) {}
            public void onStopTrackingTouch(SeekBar sb) {}
        });
        r.addView(s, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        return r;
    }

    // ------------------------------------------------------------------ lifecycle

    @Override
    protected void onResume() {
        super.onResume();
        busy = false;
        thread = new HandlerThread("adaa-camera");
        thread.start();
        bg = new Handler(thread.getLooper());
        if (checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.CAMERA}, REQ_CAMERA);
            return;
        }
        if (texture.isAvailable()) openCamera();
        else texture.setSurfaceTextureListener(this);
    }

    @Override
    protected void onPause() {
        closeCamera();
        main.removeCallbacksAndMessages(null);
        countdown.setText("");
        if (thread != null) {
            thread.quitSafely();
            thread = null;
            bg = null;
        }
        super.onPause();
    }

    @Override
    public void onRequestPermissionsResult(int req, String[] perms, int[] res) {
        super.onRequestPermissionsResult(req, perms, res);
        if (req != REQ_CAMERA) return;
        if (res.length > 0 && res[0] == PackageManager.PERMISSION_GRANTED) {
            if (texture.isAvailable()) openCamera();
            else texture.setSurfaceTextureListener(this);
        } else {
            showProblem("Adaa needs the camera to show the pose guide live.");
        }
    }

    @Override public void onSurfaceTextureAvailable(SurfaceTexture st, int w, int h) { openCamera(); }
    @Override public void onSurfaceTextureSizeChanged(SurfaceTexture st, int w, int h) { configureTransform(); }
    @Override public boolean onSurfaceTextureDestroyed(SurfaceTexture st) { return true; }
    @Override public void onSurfaceTextureUpdated(SurfaceTexture st) {}

    // ------------------------------------------------------------------ camera

    private void openCamera() {
        if (bg == null || camera != null) return;
        message.setText("");
        CameraManager mgr = (CameraManager) getSystemService(CAMERA_SERVICE);
        try {
            String id = null;
            for (String c : mgr.getCameraIdList()) {
                Integer facing = mgr.getCameraCharacteristics(c).get(CameraCharacteristics.LENS_FACING);
                if (facing != null && facing == (front ? CameraCharacteristics.LENS_FACING_FRONT : CameraCharacteristics.LENS_FACING_BACK)) {
                    id = c;
                    break;
                }
            }
            if (id == null && mgr.getCameraIdList().length > 0) id = mgr.getCameraIdList()[0];
            if (id == null) {
                showProblem("No camera found on this phone.");
                return;
            }
            CameraCharacteristics ch = mgr.getCameraCharacteristics(id);
            Integer so = ch.get(CameraCharacteristics.SENSOR_ORIENTATION);
            sensorOrientation = so == null ? 90 : so;
            StreamConfigurationMap map = ch.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP);
            if (map == null) {
                showProblem("This camera can't be used here.");
                return;
            }
            Size jpeg = pick(map.getOutputSizes(ImageFormat.JPEG), 4096);
            previewSize = pick(map.getOutputSizes(SurfaceTexture.class), 1920);
            reader = ImageReader.newInstance(jpeg.getWidth(), jpeg.getHeight(), ImageFormat.JPEG, 2);
            reader.setOnImageAvailableListener(new ImageReader.OnImageAvailableListener() {
                @Override public void onImageAvailable(ImageReader r) { onJpeg(r); }
            }, bg);
            mgr.openCamera(id, new CameraDevice.StateCallback() {
                @Override public void onOpened(CameraDevice d) { camera = d; startPreview(); }
                @Override public void onDisconnected(CameraDevice d) { d.close(); camera = null; }
                @Override public void onError(CameraDevice d, int e) {
                    d.close();
                    camera = null;
                    showProblem("The camera is busy or unavailable (error " + e + ").");
                }
            }, bg);
        } catch (CameraAccessException | SecurityException | IllegalArgumentException e) {
            showProblem("Couldn't open the camera: " + e.getMessage());
        }
    }

    /** Largest 4:3 size whose long side is at most maxLong; falls back to the largest size. */
    private static Size pick(Size[] sizes, int maxLong) {
        Size best = null, any = null;
        for (Size s : sizes) {
            int l = Math.max(s.getWidth(), s.getHeight()), sh = Math.min(s.getWidth(), s.getHeight());
            if (any == null || (long) s.getWidth() * s.getHeight() > (long) any.getWidth() * any.getHeight()) any = s;
            if (l > maxLong) continue;
            if (Math.abs(l / (float) sh - 4f / 3f) > 0.02f) continue;
            if (best == null || (long) s.getWidth() * s.getHeight() > (long) best.getWidth() * best.getHeight()) best = s;
        }
        return best != null ? best : any;
    }

    private void startPreview() {
        try {
            SurfaceTexture st = texture.getSurfaceTexture();
            if (st == null || camera == null) return;
            st.setDefaultBufferSize(previewSize.getWidth(), previewSize.getHeight());
            Surface surface = new Surface(st);
            runOnUiThread(new Runnable() { @Override public void run() { configureTransform(); } });
            CaptureRequest.Builder pb = camera.createCaptureRequest(CameraDevice.TEMPLATE_PREVIEW);
            pb.addTarget(surface);
            camera.createCaptureSession(Arrays.asList(surface, reader.getSurface()), new CameraCaptureSession.StateCallback() {
                @Override
                public void onConfigured(CameraCaptureSession s) {
                    if (camera == null) return;
                    session = s;
                    try {
                        pb.set(CaptureRequest.CONTROL_AF_MODE, CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_PICTURE);
                        pb.set(CaptureRequest.CONTROL_AE_MODE, CaptureRequest.CONTROL_AE_MODE_ON);
                        s.setRepeatingRequest(pb.build(), null, bg);
                    } catch (CameraAccessException | IllegalStateException e) {
                        showProblem("Preview stopped: " + e.getMessage());
                    }
                }

                @Override
                public void onConfigureFailed(CameraCaptureSession s) {
                    showProblem("This phone's camera didn't accept the preview settings.");
                }
            }, bg);
        } catch (CameraAccessException | IllegalStateException e) {
            showProblem("Couldn't start the preview: " + e.getMessage());
        }
    }

    /** Centre-crop the preview to fill the screen without stretching. */
    private void configureTransform() {
        if (previewSize == null) return;
        int vw = texture.getWidth(), vh = texture.getHeight();
        if (vw == 0 || vh == 0) return;
        boolean swap = sensorOrientation == 90 || sensorOrientation == 270;
        float cw = swap ? previewSize.getHeight() : previewSize.getWidth();
        float chh = swap ? previewSize.getWidth() : previewSize.getHeight();
        float scale = Math.max(vw / cw, vh / chh);
        Matrix m = new Matrix();
        m.setScale(cw * scale / vw, chh * scale / vh, vw / 2f, vh / 2f);
        texture.setTransform(m);
    }

    private void onShutter() {
        if (busy) return;
        if (camera == null || session == null) {
            openSystemCamera();
            return;
        }
        if (timerSecs == 0) {
            takePicture();
            return;
        }
        busy = true;
        for (int i = timerSecs; i >= 1; i--) {
            final int n = i;
            main.postDelayed(new Runnable() { @Override public void run() { countdown.setText(String.valueOf(n)); } }, (timerSecs - i) * 1000L);
        }
        main.postDelayed(new Runnable() { @Override public void run() {
            countdown.setText("");
            busy = false;
            takePicture();
        } }, timerSecs * 1000L);
    }

    private void takePicture() {
        if (camera == null || session == null || busy) return;
        busy = true;
        try {
            CaptureRequest.Builder cb = camera.createCaptureRequest(CameraDevice.TEMPLATE_STILL_CAPTURE);
            cb.addTarget(reader.getSurface());
            cb.set(CaptureRequest.CONTROL_AF_MODE, CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_PICTURE);
            cb.set(CaptureRequest.JPEG_ORIENTATION, sensorOrientation % 360);
            cb.set(CaptureRequest.JPEG_QUALITY, (byte) 95);
            session.capture(cb.build(), null, bg);
            flash.setAlpha(0.8f);
            flash.animate().alpha(0f).setDuration(250).start();
        } catch (CameraAccessException | IllegalStateException e) {
            busy = false;
            showProblem("Couldn't take the photo: " + e.getMessage());
        }
    }

    private void onJpeg(ImageReader r) {
        Image img = r.acquireLatestImage();
        if (img == null) return;
        File out = new File(getCacheDir(), "adaa_" + System.currentTimeMillis() + ".jpg");
        try {
            ByteBuffer buf = img.getPlanes()[0].getBuffer();
            byte[] bytes = new byte[buf.remaining()];
            buf.get(bytes);
            try (FileOutputStream fo = new FileOutputStream(out)) {
                fo.write(bytes);
            }
        } catch (Exception e) {
            showProblem("Couldn't save the photo: " + e.getMessage());
            return;
        } finally {
            img.close();
        }
        runOnUiThread(new Runnable() { @Override public void run() {
            Intent e = new Intent(CameraActivity.this, EditorActivity.class);
            e.putExtra(EditorActivity.EXTRA_FILE, out.getAbsolutePath());
            if (shot != null) e.putExtra(ShotActivity.EXTRA_ID, shot.id);
            startActivity(e);
        } });
    }

    private void closeCamera() {
        try {
            if (session != null) session.close();
        } catch (Exception ignored) {
        }
        session = null;
        if (camera != null) camera.close();
        camera = null;
        if (reader != null) reader.close();
        reader = null;
    }

    private void showProblem(String why) {
        runOnUiThread(new Runnable() { @Override public void run() {
            busy = false;
            message.setText(why + "\n\nTap the shutter to use your phone's own camera instead.");
        } });
    }

    // ------------------------------------------------------------------ fallback: phone's camera app

    private void openSystemCamera() {
        try {
            ContentValues v = new ContentValues();
            v.put(MediaStore.Images.Media.DISPLAY_NAME, "adaa_" + System.currentTimeMillis() + ".jpg");
            v.put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg");
            v.put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/Adaa");
            systemCameraUri = getContentResolver().insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, v);
            Intent i = new Intent(MediaStore.ACTION_IMAGE_CAPTURE);
            i.putExtra(MediaStore.EXTRA_OUTPUT, systemCameraUri);
            i.addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
            startActivityForResult(i, SYSTEM_CAMERA);
        } catch (Exception e) {
            message.setText("No camera app is available.");
        }
    }

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req != SYSTEM_CAMERA || systemCameraUri == null) return;
        if (res == RESULT_OK) {
            Intent e = new Intent(this, EditorActivity.class);
            e.setData(systemCameraUri);
            if (shot != null) e.putExtra(ShotActivity.EXTRA_ID, shot.id);
            startActivity(e);
        } else {
            getContentResolver().delete(systemCameraUri, null, null);
        }
        systemCameraUri = null;
    }
}
