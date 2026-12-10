package com.adaa.studio;

import android.Manifest;
import android.annotation.SuppressLint;
import android.app.Activity;
import android.content.ContentValues;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.os.Environment;
import android.provider.MediaStore;
import android.util.Base64;
import android.util.Log;
import android.webkit.ConsoleMessage;
import android.webkit.RenderProcessGoneDetail;
import android.webkit.WebResourceResponse;
import android.view.KeyEvent;
import android.webkit.JavascriptInterface;
import android.webkit.PermissionRequest;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;

import java.io.OutputStream;

/**
 * Adaa for Android: a thin app around the live website (like Khabri), so every change to
 * the site reaches the phone by itself. The app adds what a browser tab can't do well:
 * camera permission, photo picking, saving to the gallery, sharing to Instagram,
 * volume-button shutter, and opening Instagram / YouTube links in their own apps.
 */
public class MainActivity extends Activity {
    static final String HOME = "https://adaa-flax.vercel.app/";
    static final String HOST = "adaa-flax.vercel.app";
    static final String TAG = "AdaaWeb";
    private static final int REQ_CAMERA = 1, REQ_FILE = 2;

    private WebView web;
    private PermissionRequest pendingPermission;
    private ValueCallback<Uri[]> pendingFiles;

    @SuppressLint("SetJavaScriptEnabled")
    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().setStatusBarColor(0xFF0F0F14);
        getWindow().setNavigationBarColor(0xFF1B1B24);
        web = new WebView(this);
        web.setBackgroundColor(Color.parseColor("#0F0F14"));
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setDatabaseEnabled(true);
        s.setMediaPlaybackRequiresUserGesture(false);
        s.setAllowFileAccess(false);
        s.setAllowContentAccess(true);
        s.setCacheMode(WebSettings.LOAD_DEFAULT);
        s.setUserAgentString(s.getUserAgentString() + " AdaaAndroid/2.0");
        web.addJavascriptInterface(new Bridge(), "AdaaNative");
        web.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) {
                Uri u = r.getUrl();
                if (HOST.equals(u.getHost())) return false;
                openExternal(u.toString());
                return true;
            }

            @Override
            public void onPageFinished(WebView v, String url) {
                Log.i(TAG, "page finished " + url);
                // report what each screen shows (2.5 s and 7 s after it opens) for the automated phone test
                v.evaluateJavascript("if(!window.__adaaProbe){window.__adaaProbe=1;var f=function(){[2500,7000].forEach(function(t){setTimeout(function(){"
                        + "AdaaNative.logText(location.hash+' | '+document.body.innerText.replace(/\\s+/g,' ').slice(0,500))},t)})};"
                        + "window.addEventListener('hashchange',f);window.addEventListener('click',f);f();}", null);
            }

            @Override
            public void onReceivedHttpError(WebView v, WebResourceRequest r, WebResourceResponse res) {
                Log.w(TAG, "http " + res.getStatusCode() + " " + r.getUrl());
            }

            @Override
            public boolean onRenderProcessGone(WebView v, RenderProcessGoneDetail d) {
                Log.e(TAG, "web page process ended, reloading");
                recreate();
                return true;
            }

            @Override
            public void onReceivedError(WebView v, WebResourceRequest r, WebResourceError e) {
                Log.w(TAG, "load error " + e.getErrorCode() + " " + e.getDescription() + " " + r.getUrl());
                if (r.isForMainFrame()) {
                    v.loadDataWithBaseURL(null, "<body style='background:#0F0F14;color:#F3F3F7;font-family:sans-serif;padding:40px 24px'>"
                            + "<h2>No connection</h2><p>Adaa needs the internet the first time it opens. Connect and tap retry.</p>"
                            + "<p><a style='color:#FF5A7A;font-size:18px' href='" + HOME + "'>Retry</a></p></body>", "text/html", "utf-8", null);
                }
            }
        });
        web.setWebChromeClient(new WebChromeClient() {
            @Override
            public boolean onConsoleMessage(ConsoleMessage m) {
                Log.i(TAG, "console " + m.messageLevel() + ": " + m.message() + " (" + m.sourceId() + ":" + m.lineNumber() + ")");
                return true;
            }

            @Override
            public void onPermissionRequest(PermissionRequest request) {
                for (String res : request.getResources()) {
                    if (PermissionRequest.RESOURCE_VIDEO_CAPTURE.equals(res)) {
                        if (checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
                            request.grant(new String[]{PermissionRequest.RESOURCE_VIDEO_CAPTURE});
                        } else {
                            pendingPermission = request;
                            requestPermissions(new String[]{Manifest.permission.CAMERA}, REQ_CAMERA);
                        }
                        return;
                    }
                }
                request.deny();
            }

            @Override
            public boolean onShowFileChooser(WebView v, ValueCallback<Uri[]> callback, FileChooserParams params) {
                if (pendingFiles != null) pendingFiles.onReceiveValue(null);
                pendingFiles = callback;
                Intent pick = new Intent(Intent.ACTION_GET_CONTENT).setType("image/*").addCategory(Intent.CATEGORY_OPENABLE);
                try {
                    startActivityForResult(Intent.createChooser(pick, "Pick a photo"), REQ_FILE);
                } catch (Exception e) {
                    pendingFiles = null;
                    return false;
                }
                return true;
            }
        });
        setContentView(web);
        String start = HOME;
        Intent in = getIntent();
        if (in != null && in.getData() != null && HOST.equals(in.getData().getHost())) start = in.getData().toString();
        if (b != null) web.restoreState(b);
        else web.loadUrl(start);
    }

    /** An Adaa link opened while the app is already running goes to that page. */
    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        Uri u = intent.getData();
        if (u != null && HOST.equals(u.getHost())) web.loadUrl(u.toString());
    }

    @Override
    protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        web.saveState(out);
    }

    @Override
    public void onRequestPermissionsResult(int req, String[] perms, int[] res) {
        super.onRequestPermissionsResult(req, perms, res);
        if (req == REQ_CAMERA && pendingPermission != null) {
            if (res.length > 0 && res[0] == PackageManager.PERMISSION_GRANTED)
                pendingPermission.grant(new String[]{PermissionRequest.RESOURCE_VIDEO_CAPTURE});
            else pendingPermission.deny();
            pendingPermission = null;
        }
    }

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req == REQ_FILE && pendingFiles != null) {
            Uri u = res == RESULT_OK && data != null ? data.getData() : null;
            pendingFiles.onReceiveValue(u == null ? null : new Uri[]{u});
            pendingFiles = null;
        }
    }

    /** Volume buttons take the photo on the camera screen. */
    @Override
    public boolean dispatchKeyEvent(KeyEvent e) {
        int k = e.getKeyCode();
        boolean volume = k == KeyEvent.KEYCODE_VOLUME_DOWN || k == KeyEvent.KEYCODE_VOLUME_UP || k == KeyEvent.KEYCODE_CAMERA;
        String url = web.getUrl();
        if (volume && url != null && url.contains("#/camera")) {
            if (e.getAction() == KeyEvent.ACTION_DOWN && e.getRepeatCount() == 0)
                web.evaluateJavascript("window.dispatchEvent(new Event('adaa-shutter'))", null);
            return true;
        }
        return super.dispatchKeyEvent(e);
    }

    @Override
    public void onBackPressed() {
        if (web.canGoBack()) web.goBack();
        else super.onBackPressed();
    }

    /** Opens Instagram, YouTube and Pinterest links in their own apps when installed. */
    void openExternal(String url) {
        Intent i = new Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        String host = Uri.parse(url).getHost();
        String pkg = host == null ? null : host.contains("instagram.com") ? "com.instagram.android"
                : host.contains("youtube.com") ? "com.google.android.youtube" : host.contains("pinterest.") ? "com.pinterest" : null;
        if (pkg != null && getPackageManager().getLaunchIntentForPackage(pkg) != null) i.setPackage(pkg);
        try {
            startActivity(i);
        } catch (Exception ex) {
            try {
                startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            } catch (Exception ignored) {
            }
        }
    }

    Uri saveToGallery(String base64, String name) throws Exception {
        byte[] bytes = Base64.decode(base64, Base64.DEFAULT);
        ContentValues v = new ContentValues();
        v.put(MediaStore.Images.Media.DISPLAY_NAME, name);
        v.put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg");
        v.put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/Adaa");
        v.put(MediaStore.Images.Media.IS_PENDING, 1);
        Uri uri = getContentResolver().insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, v);
        if (uri == null) throw new IllegalStateException("gallery refused the file");
        try (OutputStream os = getContentResolver().openOutputStream(uri)) {
            if (os == null) throw new IllegalStateException("could not write");
            os.write(bytes);
        }
        v.clear();
        v.put(MediaStore.Images.Media.IS_PENDING, 0);
        getContentResolver().update(uri, v, null, null);
        return uri;
    }

    /** Called from the website (window.AdaaNative). */
    final class Bridge {
        @JavascriptInterface
        public String saveImage(String base64, String name) {
            try {
                saveToGallery(base64, name);
                return "Saved to Pictures/Adaa";
            } catch (Exception e) {
                return "Couldn't save: " + e.getMessage();
            }
        }

        @JavascriptInterface
        public void shareImage(String base64, String name) {
            try {
                Uri uri = saveToGallery(base64, name);
                Intent send = new Intent(Intent.ACTION_SEND).setType("image/jpeg").putExtra(Intent.EXTRA_STREAM, uri)
                        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                Intent chooser = Intent.createChooser(send, "Share your photo");
                if (getPackageManager().getLaunchIntentForPackage("com.instagram.android") != null)
                    chooser.putExtra(Intent.EXTRA_INITIAL_INTENTS, new Intent[]{new Intent(send).setPackage("com.instagram.android")});
                startActivity(chooser);
            } catch (Exception ignored) {
            }
        }

        @JavascriptInterface
        public void logText(String text) {
            Log.i(TAG, "page text " + text);
        }

        @JavascriptInterface
        public void openExternal(final String url) {
            runOnUiThread(new Runnable() {
                @Override public void run() { MainActivity.this.openExternal(url); }
            });
        }
    }
}
