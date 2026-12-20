package com.youstudio.app;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.webkit.PermissionRequest;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;
import android.widget.TextView;
import android.graphics.Color;

import com.chaquo.python.Python;
import com.chaquo.python.android.AndroidPlatform;

public class MainActivity extends Activity {
    private static final int FILE_CHOOSER_REQUEST = 4101;
    private static final int MIC_PERMISSION_REQUEST = 4102;
    private static final int SAVE_FILE_REQUEST = 4103;

    private WebView webView;
    private TextView statusView;
    private ValueCallback<Uri[]> fileCallback;
    private PermissionRequest pendingPermission;
    private java.io.OutputStream exportStream;
    private final Handler handler = new Handler(Looper.getMainLooper());

    @Override
    public void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().setStatusBarColor(Color.rgb(24, 29, 35));
        getWindow().setNavigationBarColor(Color.rgb(24, 29, 35));

        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(Color.rgb(24, 29, 35));
        webView = new WebView(this);
        statusView = new TextView(this);
        statusView.setTextColor(Color.WHITE);
        statusView.setTextSize(16);
        statusView.setText("Starting You Studio offline audio engine…");
        statusView.setGravity(android.view.Gravity.CENTER);
        root.addView(webView, new FrameLayout.LayoutParams(-1, -1));
        root.addView(statusView, new FrameLayout.LayoutParams(-1, -1));
        setContentView(root);

        WebSettings settings = webView.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setDatabaseEnabled(true);
        settings.setMediaPlaybackRequiresUserGesture(true);
        settings.setAllowFileAccess(false);
        settings.setAllowContentAccess(true);
        settings.setSupportZoom(false);
        settings.setBuiltInZoomControls(false);
        settings.setDisplayZoomControls(false);
        settings.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
        settings.setJavaScriptCanOpenWindowsAutomatically(false);
        settings.setLoadsImagesAutomatically(true);

        webView.addJavascriptInterface(new NativeExportBridge(), "YouStudioNative");
        webView.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                Uri uri = request.getUrl();
                return !("http".equals(uri.getScheme())
                        && "127.0.0.1".equals(uri.getHost())
                        && uri.getPort() == 8765);
            }
        });

        webView.setWebChromeClient(new WebChromeClient() {
            @Override
            public boolean onShowFileChooser(WebView view, ValueCallback<Uri[]> callback,
                    FileChooserParams params) {
                if (fileCallback != null) fileCallback.onReceiveValue(null);
                fileCallback = callback;
                Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
                intent.addCategory(Intent.CATEGORY_OPENABLE);
                intent.setType("*/*");
                intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                try {
                    startActivityForResult(intent, FILE_CHOOSER_REQUEST);
                    return true;
                } catch (Exception e) {
                    fileCallback = null;
                    return false;
                }
            }

            @Override
            public void onPermissionRequest(PermissionRequest request) {
                runOnUiThread(() -> {
                    boolean wantsMic = false;
                    for (String resource : request.getResources()) {
                        if (PermissionRequest.RESOURCE_AUDIO_CAPTURE.equals(resource)) wantsMic = true;
                    }
                    if (!wantsMic) {
                        request.deny();
                        return;
                    }
                    if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
                        request.grant(new String[]{PermissionRequest.RESOURCE_AUDIO_CAPTURE});
                    } else {
                        pendingPermission = request;
                        requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, MIC_PERMISSION_REQUEST);
                    }
                });
            }
        });

        try {
            if (!Python.isStarted()) Python.start(new AndroidPlatform(this));
            extractStudioBundle();
            Python.getInstance().getModule("android_bootstrap")
                    .callAttr("start_server", getFilesDir().getAbsolutePath());
            handler.postDelayed(() -> {
                statusView.setVisibility(View.GONE);
                webView.loadUrl("http://127.0.0.1:8765/");
            }, 900);
        } catch (Exception e) {
            statusView.setText("You Studio could not start.\n" + e.getMessage());
        }
    }

    private class NativeExportBridge {
        @android.webkit.JavascriptInterface
        public void requestSave(String name, String mime) {
            runOnUiThread(() -> {
                String safeName = (name == null || name.trim().isEmpty())
                        ? "YouStudio-export.bin" : name.replaceAll("[\\\\/:*?\"<>|]", "_");
                String safeMime = (mime == null || mime.trim().isEmpty())
                        ? "application/octet-stream" : mime;
                Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT);
                intent.addCategory(Intent.CATEGORY_OPENABLE);
                intent.setType(safeMime);
                intent.putExtra(Intent.EXTRA_TITLE, safeName);
                try {
                    startActivityForResult(intent, SAVE_FILE_REQUEST);
                } catch (Exception e) {
                    webView.evaluateJavascript("window.__youStudioSaveReady && window.__youStudioSaveReady(false)", null);
                }
            });
        }

        @android.webkit.JavascriptInterface
        public synchronized void writeChunk(String base64) {
            try {
                if (exportStream == null) throw new IllegalStateException("No save destination.");
                byte[] bytes = android.util.Base64.decode(base64, android.util.Base64.DEFAULT);
                exportStream.write(bytes);
            } catch (Exception e) {
                try { if (exportStream != null) exportStream.close(); } catch (Exception ignored) {}
                exportStream = null;
                runOnUiThread(() -> webView.evaluateJavascript("window.__youStudioSaveReady && window.__youStudioSaveReady(false)", null));
            }
        }

        @android.webkit.JavascriptInterface
        public synchronized void finishSave() {
            try {
                if (exportStream == null) throw new IllegalStateException("No active save.");
                exportStream.flush();
                exportStream.close();
                exportStream = null;
                runOnUiThread(() -> webView.evaluateJavascript("window.__youStudioSaveReady && window.__youStudioSaveReady(true)", null));
            } catch (Exception e) {
                try { if (exportStream != null) exportStream.close(); } catch (Exception ignored) {}
                exportStream = null;
                runOnUiThread(() -> webView.evaluateJavascript("window.__youStudioSaveReady && window.__youStudioSaveReady(false)", null));
            }
        }
    }

    private void extractStudioBundle() throws Exception {
        java.io.File target = new java.io.File(getFilesDir(), "studio/prototype/server.py");
        if (target.isFile()) return;
        java.io.File base = new java.io.File(getFilesDir(), "studio");
        if (!base.exists() && !base.mkdirs()) throw new java.io.IOException("Cannot create app storage.");
        java.util.zip.ZipInputStream zis = new java.util.zip.ZipInputStream(getAssets().open("studio.zip"));
        java.util.zip.ZipEntry entry;
        byte[] buffer = new byte[32768];
        try {
            while ((entry = zis.getNextEntry()) != null) {
                java.io.File out = new java.io.File(base, entry.getName());
                String canonicalBase = base.getCanonicalPath() + java.io.File.separator;
                if (!out.getCanonicalPath().startsWith(canonicalBase)) throw new java.io.IOException("Invalid bundle path.");
                if (entry.isDirectory()) {
                    out.mkdirs();
                } else {
                    java.io.File parent = out.getParentFile();
                    if (parent != null) parent.mkdirs();
                    try (java.io.FileOutputStream fos = new java.io.FileOutputStream(out)) {
                        int n;
                        while ((n = zis.read(buffer)) > 0) fos.write(buffer, 0, n);
                    }
                }
                zis.closeEntry();
            }
        } finally {
            zis.close();
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == SAVE_FILE_REQUEST) {
            if (resultCode == RESULT_OK && data != null && data.getData() != null) {
                try {
                    exportStream = getContentResolver().openOutputStream(data.getData(), "wt");
                    webView.evaluateJavascript("window.__youStudioSaveStart && window.__youStudioSaveStart()", null);
                } catch (Exception e) {
                    exportStream = null;
                    webView.evaluateJavascript("window.__youStudioSaveReady && window.__youStudioSaveReady(false)", null);
                }
            } else {
                webView.evaluateJavascript("window.__youStudioSaveReady && window.__youStudioSaveReady(false)", null);
            }
            return;
        }
        if (requestCode == FILE_CHOOSER_REQUEST && fileCallback != null) {
            Uri[] results = null;
            if (resultCode == RESULT_OK && data != null && data.getData() != null) {
                results = new Uri[]{data.getData()};
            }
            fileCallback.onReceiveValue(results);
            fileCallback = null;
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == MIC_PERMISSION_REQUEST && pendingPermission != null) {
            if (grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                pendingPermission.grant(new String[]{PermissionRequest.RESOURCE_AUDIO_CAPTURE});
            } else {
                pendingPermission.deny();
            }
            pendingPermission = null;
        }
    }

    @Override
    public void onBackPressed() {
        if (webView != null && webView.canGoBack()) webView.goBack();
        else super.onBackPressed();
    }

    @Override
    protected void onDestroy() {
        try {
            if (Python.isStarted()) Python.getInstance().getModule("android_bootstrap").callAttr("stop_server");
        } catch (Exception ignored) {}
        try { if (exportStream != null) exportStream.close(); } catch (Exception ignored) {}
        if (webView != null) {
            webView.stopLoading();
            webView.destroy();
        }
        super.onDestroy();
    }
}