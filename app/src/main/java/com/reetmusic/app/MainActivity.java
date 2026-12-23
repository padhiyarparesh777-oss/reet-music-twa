package com.reetmusic.app;

import android.Manifest;
import android.annotation.SuppressLint;
import android.app.Activity;
import android.content.ClipData;
import android.content.ContentResolver;
import android.content.ContentUris;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.res.AssetFileDescriptor;
import android.content.res.ColorStateList;
import android.database.Cursor;
import android.graphics.Color;
import android.graphics.Typeface;
import android.media.MediaMetadataRetriever;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.MediaStore;
import android.provider.Settings;
import android.util.Log;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.webkit.ConsoleMessage;
import android.webkit.JavascriptInterface;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Reet Music — self-contained Android shell.
 *
 * <p>The whole PWA (HTML/CSS/JS/demo assets) is bundled in {@code assets/www} and served to a
 * full-screen WebView from a synthetic HTTPS origin ({@code https://appassets.androidplatform.net})
 * by intercepting requests in {@link WebViewClient#shouldInterceptRequest}. Nothing needs the
 * network, a specific browser, Chrome, Play Services or Digital Asset Links, so the app always
 * opens — even offline on first launch.</p>
 */
public class MainActivity extends Activity {
    private static final String TAG = "ReetMusic";
    private static final String APP_HOST = "appassets.androidplatform.net";
    private static final String START_URL = "https://appassets.androidplatform.net/index.html";
    private static final String WEB_URL = "https://padhiyarparesh777-oss.github.io/";
    private static final String ASSET_ROOT = "www";
    private static final int BG_COLOR = 0xFF04080E;
    private static final int ACCENT_COLOR = 0xFF5CC8F5;
    private static final int REQ_FILE_CHOOSER = 1001;
    private static final int REQ_AUDIO_PERMISSION = 1002;
    private static final long SPLASH_TIMEOUT_MS = 9000L;
    private static final String NATIVE_AUDIO_PREFIX = "/__native/audio/";
    private static final String NATIVE_ART_PREFIX = "/__native/art/";
    private static final int SCAN_CHUNK_CHARS = 32000;
    private static final int ART_CACHE_MAX = 24;

    private FrameLayout root;
    private WebView webView;
    private View splashView;
    private View errorView;
    private ValueCallback<Uri[]> filePathCallback;
    private boolean pageFinished;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final ExecutorService scanExecutor = Executors.newSingleThreadExecutor();
    private final AtomicInteger scanSeq = new AtomicInteger(0);
    private final Map<String, byte[]> artCache = new HashMap<>();
    private final Object artLock = new Object();
    private final Runnable splashTimeoutRunnable = new Runnable() {
        @Override
        public void run() {
            if (webView != null && !pageFinished && errorView == null) {
                revealApp();
            }
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().setStatusBarColor(BG_COLOR);
        getWindow().setNavigationBarColor(BG_COLOR);

        root = new FrameLayout(this);
        root.setBackgroundColor(BG_COLOR);
        setContentView(root);

        if (!createWebView()) return;
        showSplash();
        webView.loadUrl(START_URL);
    }

    @SuppressLint("SetJavaScriptEnabled")
    private boolean createWebView() {
        try {
            webView = new WebView(this);
            webView.setBackgroundColor(BG_COLOR);
            webView.setOverScrollMode(View.OVER_SCROLL_NEVER);
            webView.setVerticalScrollBarEnabled(false);
            webView.setHorizontalScrollBarEnabled(false);
            webView.setVisibility(View.INVISIBLE);
            webView.setLayoutParams(new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

            WebSettings s = webView.getSettings();
            s.setJavaScriptEnabled(true);
            s.setDomStorageEnabled(true);
            s.setMediaPlaybackRequiresUserGesture(false);
            s.setAllowFileAccess(false);
            s.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
            s.setSupportZoom(false);
            s.setBuiltInZoomControls(false);
            s.setDisplayZoomControls(false);
            s.setTextZoom(100);
            s.setJavaScriptCanOpenWindowsAutomatically(false);
            s.setSupportMultipleWindows(false);
            s.setLoadsImagesAutomatically(true);
            s.setCacheMode(WebSettings.LOAD_DEFAULT);
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                s.setSafeBrowsingEnabled(false);
            }

            webView.setWebViewClient(new LocalClient());
            webView.setWebChromeClient(new AppChromeClient());
            webView.addJavascriptInterface(new NativeBridge(), "ReetNative");
            root.addView(webView);
            return true;
        } catch (Throwable t) {
            Log.e(TAG, "Unable to create WebView", t);
            webView = null;
            showErrorOverlay(
                    getString(R.string.webview_unavailable_title),
                    getString(R.string.webview_unavailable_message),
                    false, true);
            return false;
        }
    }

    /* ------------------------------------------------------------------ */
    /* native splash + error screens                                       */
    /* ------------------------------------------------------------------ */

    private void showSplash() {
        if (root == null) return;
        removeSplash();

        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER);
        box.setBackgroundColor(BG_COLOR);
        box.setClickable(true);
        box.setLayoutParams(new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        ImageView logo = new ImageView(this);
        logo.setImageResource(R.drawable.splash);
        logo.setScaleType(ImageView.ScaleType.FIT_CENTER);
        int iconSize = dp(124);
        box.addView(logo, new LinearLayout.LayoutParams(iconSize, iconSize));

        TextView title = new TextView(this);
        title.setText(R.string.app_name);
        title.setTextColor(Color.WHITE);
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 22f);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tlp.topMargin = dp(16);
        box.addView(title, tlp);

        TextView sub = new TextView(this);
        sub.setText(R.string.splash_loading);
        sub.setTextColor(0xFF9FB3C8);
        sub.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        slp.topMargin = dp(6);
        box.addView(sub, slp);

        splashView = box;
        root.addView(box);
        mainHandler.postDelayed(splashTimeoutRunnable, SPLASH_TIMEOUT_MS);
    }

    private void removeSplash() {
        mainHandler.removeCallbacks(splashTimeoutRunnable);
        View splash = splashView;
        splashView = null;
        if (splash != null && splash.getParent() instanceof ViewGroup) {
            ((ViewGroup) splash.getParent()).removeView(splash);
        }
    }

    private void revealApp() {
        mainHandler.removeCallbacks(splashTimeoutRunnable);
        if (webView != null) {
            webView.setVisibility(View.VISIBLE);
        }
        final View splash = splashView;
        if (splash != null) {
            splashView = null;
            splash.animate()
                    .alpha(0f)
                    .setDuration(280)
                    .withEndAction(new Runnable() {
                        @Override
                        public void run() {
                            if (splash.getParent() instanceof ViewGroup) {
                                ((ViewGroup) splash.getParent()).removeView(splash);
                            }
                        }
                    })
                    .start();
        }
    }

    private void showErrorOverlay(String titleText, String messageText, boolean retry, boolean openInBrowser) {
        if (root == null) return;
        removeSplash();
        if (webView != null) webView.setVisibility(View.INVISIBLE);
        if (errorView != null && errorView.getParent() instanceof ViewGroup) {
            ((ViewGroup) errorView.getParent()).removeView(errorView);
        }

        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER_HORIZONTAL | Gravity.CENTER_VERTICAL);
        box.setBackgroundColor(BG_COLOR);
        box.setPadding(dp(28), dp(24), dp(28), dp(24));
        box.setClickable(true);
        box.setLayoutParams(new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        TextView title = new TextView(this);
        title.setText(titleText);
        title.setTextColor(Color.WHITE);
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 21f);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setGravity(Gravity.CENTER);
        box.addView(title);

        TextView msg = new TextView(this);
        msg.setText(messageText);
        msg.setTextColor(0xFFB8C7D6);
        msg.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f);
        msg.setGravity(Gravity.CENTER);
        msg.setLineSpacing(dp(2), 1.25f);
        LinearLayout.LayoutParams mlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        mlp.topMargin = dp(10);
        box.addView(msg, mlp);

        boolean first = true;
        if (retry) {
            Button retryButton = makeButton(getString(R.string.retry));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, dp(48));
            lp.topMargin = dp(22);
            box.addView(retryButton, lp);
            retryButton.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    retryLoad();
                }
            });
            first = false;
        }
        if (openInBrowser) {
            Button browserButton = makeButton(getString(R.string.open_in_browser));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, dp(48));
            lp.topMargin = first ? dp(22) : dp(10);
            box.addView(browserButton, lp);
            browserButton.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    openExternal(Uri.parse(WEB_URL));
                }
            });
        }

        errorView = box;
        root.addView(box);
    }

    private Button makeButton(String label) {
        Button button = new Button(this);
        button.setText(label);
        button.setAllCaps(false);
        button.setTextColor(0xFF03121C);
        button.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f);
        button.setTypeface(Typeface.DEFAULT_BOLD);
        button.setBackgroundTintList(ColorStateList.valueOf(ACCENT_COLOR));
        button.setPadding(dp(24), 0, dp(24), 0);
        return button;
    }

    private void retryLoad() {
        if (errorView != null && errorView.getParent() instanceof ViewGroup) {
            ((ViewGroup) errorView.getParent()).removeView(errorView);
        }
        errorView = null;
        pageFinished = false;
        if (webView == null) {
            if (!createWebView()) return;
            showSplash();
            webView.loadUrl(START_URL);
            return;
        }
        showSplash();
        webView.loadUrl(START_URL);
    }

    /* ------------------------------------------------------------------ */
    /* bundled asset server                                               */
    /* ------------------------------------------------------------------ */

    private WebResourceResponse serveAsset(String path) {
        if (path == null || path.isEmpty() || "/".equals(path)) {
            path = "/index.html";
        }
        if ("/sw.js".equals(path)) {
            // The bundle is already local: keep the service worker disabled so it can never
            // intercept requests with an empty cache. The PWA handles a rejected registration.
            return textResponse(404, "Not Found", "/* bundled app: service worker not used */");
        }
        String rel = path;
        while (rel.startsWith("/")) rel = rel.substring(1);
        if (rel.isEmpty()) rel = "index.html";
        if (rel.contains("..") || rel.contains("\\") || rel.indexOf('\0') >= 0) {
            return textResponse(404, "Not Found", "Not found");
        }
        try {
            InputStream in = getAssets().open(ASSET_ROOT + "/" + rel);
            String mime = mimeFor(rel);
            String encoding = isTextMime(mime) ? "utf-8" : null;
            Map<String, String> headers = new HashMap<>();
            headers.put("Cache-Control", "no-cache");
            headers.put("X-Content-Type-Options", "nosniff");
            return new WebResourceResponse(mime, encoding, 200, "OK", headers, in);
        } catch (IOException e) {
            return textResponse(404, "Not Found", "Not found");
        }
    }

    private static WebResourceResponse textResponse(int code, String reason, String body) {
        Map<String, String> headers = new HashMap<>();
        headers.put("Cache-Control", "no-store");
        return new WebResourceResponse("text/plain", "utf-8", code, reason, headers,
                new ByteArrayInputStream(body.getBytes(StandardCharsets.UTF_8)));
    }

    private static boolean isTextMime(String mime) {
        return mime.startsWith("text/")
                || "application/json".equals(mime)
                || "application/manifest+json".equals(mime)
                || "image/svg+xml".equals(mime);
    }

    private static String mimeFor(String path) {
        String p = path.toLowerCase(Locale.ROOT);
        if (p.endsWith(".html") || p.endsWith(".htm")) return "text/html";
        if (p.endsWith(".js") || p.endsWith(".mjs")) return "text/javascript";
        if (p.endsWith(".css")) return "text/css";
        if (p.endsWith(".json") || p.endsWith(".map")) return "application/json";
        if (p.endsWith(".webmanifest") || p.endsWith(".manifest")) return "application/manifest+json";
        if (p.endsWith(".svg")) return "image/svg+xml";
        if (p.endsWith(".png")) return "image/png";
        if (p.endsWith(".jpg") || p.endsWith(".jpeg")) return "image/jpeg";
        if (p.endsWith(".webp")) return "image/webp";
        if (p.endsWith(".gif")) return "image/gif";
        if (p.endsWith(".ico")) return "image/x-icon";
        if (p.endsWith(".mp3")) return "audio/mpeg";
        if (p.endsWith(".m4a") || p.endsWith(".aac")) return "audio/mp4";
        if (p.endsWith(".ogg") || p.endsWith(".oga") || p.endsWith(".opus")) return "audio/ogg";
        if (p.endsWith(".wav")) return "audio/wav";
        if (p.endsWith(".flac")) return "audio/flac";
        if (p.endsWith(".woff2")) return "font/woff2";
        if (p.endsWith(".woff")) return "font/woff";
        if (p.endsWith(".ttf")) return "font/ttf";
        if (p.endsWith(".txt") || p.endsWith(".lrc")) return "text/plain";
        return "application/octet-stream";
    }

    /* ------------------------------------------------------------------ */
    /* phone music library: permissions, scan bridge, streaming + art     */
    /* ------------------------------------------------------------------ */

    private static String requiredAudioPermission() {
        return Build.VERSION.SDK_INT >= 33
                ? Manifest.permission.READ_MEDIA_AUDIO
                : Manifest.permission.READ_EXTERNAL_STORAGE;
    }

    private boolean hasAudioPermission() {
        try {
            return checkSelfPermission(requiredAudioPermission()) == PackageManager.PERMISSION_GRANTED;
        } catch (Throwable t) {
            return false;
        }
    }

    private void requestAudioPermissionOnUi() {
        runOnUiThread(new Runnable() {
            @Override
            public void run() {
                if (hasAudioPermission()) {
                    notifyNativePermission(true, false);
                    return;
                }
                try {
                    requestPermissions(new String[] { requiredAudioPermission() }, REQ_AUDIO_PERMISSION);
                } catch (Throwable t) {
                    Log.w(TAG, "Unable to request audio permission", t);
                    notifyNativePermission(false, false);
                }
            }
        });
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        if (requestCode == REQ_AUDIO_PERMISSION) {
            boolean granted = grantResults != null && grantResults.length > 0
                    && grantResults[0] == PackageManager.PERMISSION_GRANTED;
            boolean permanent = false;
            if (!granted) {
                try {
                    permanent = !shouldShowRequestPermissionRationale(requiredAudioPermission());
                } catch (Throwable ignored) {
                    permanent = false;
                }
            }
            notifyNativePermission(granted, permanent);
            return;
        }
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
    }

    private void notifyNativePermission(boolean granted, boolean permanent) {
        callJs("window.__reetNative&&window.__reetNative._permission&&window.__reetNative._permission("
                + (granted ? "true" : "false") + "," + (permanent ? "true" : "false") + ")");
    }

    private void callJs(final String script) {
        mainHandler.post(new Runnable() {
            @Override
            public void run() {
                WebView w = webView;
                if (w == null) return;
                try {
                    w.evaluateJavascript(script, null);
                } catch (Throwable t) {
                    Log.w(TAG, "evaluateJavascript failed", t);
                }
            }
        });
    }

    public final class NativeBridge {
        @JavascriptInterface
        public boolean isAvailable() {
            return true;
        }

        @JavascriptInterface
        public boolean hasAudioPermission() {
            return MainActivity.this.hasAudioPermission();
        }

        @JavascriptInterface
        public void requestAudioPermission() {
            requestAudioPermissionOnUi();
        }

        @JavascriptInterface
        public String scanAudio() {
            final String id = "s" + scanSeq.incrementAndGet() + "-" + System.currentTimeMillis();
            try {
                scanExecutor.execute(new Runnable() {
                    @Override
                    public void run() {
                        runAudioScan(id);
                    }
                });
            } catch (Throwable t) {
                Log.w(TAG, "scan executor rejected", t);
                callJs("window.__reetNative&&window.__reetNative._scanDone&&window.__reetNative._scanDone("
                        + JSONObject.quote(id) + ",0," + JSONObject.quote("scan_failed") + ")");
            }
            return id;
        }

        @JavascriptInterface
        public void openAppSettings() {
            runOnUiThread(new Runnable() {
                @Override
                public void run() {
                    try {
                        Intent intent = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                Uri.fromParts("package", getPackageName(), null));
                        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                        startActivity(intent);
                    } catch (Throwable t) {
                        Log.w(TAG, "Unable to open app settings", t);
                    }
                }
            });
        }
    }

    private void runAudioScan(String scanId) {
        JSONArray rows = new JSONArray();
        String error = null;
        if (!hasAudioPermission()) {
            error = "permission";
        } else {
            Cursor cursor = null;
            try {
                ContentResolver resolver = getContentResolver();
                Uri collection = MediaStore.Audio.Media.EXTERNAL_CONTENT_URI;
                String[] fullProjection = {
                        MediaStore.Audio.Media._ID,
                        MediaStore.Audio.Media.DISPLAY_NAME,
                        MediaStore.Audio.Media.TITLE,
                        MediaStore.Audio.Media.ARTIST,
                        MediaStore.Audio.Media.ALBUM,
                        MediaStore.Audio.Media.ALBUM_ID,
                        MediaStore.Audio.Media.DURATION,
                        MediaStore.Audio.Media.SIZE,
                        MediaStore.Audio.Media.MIME_TYPE,
                        MediaStore.Audio.Media.DATE_ADDED,
                        MediaStore.Audio.Media.YEAR,
                };
                String[] basicProjection = {
                        MediaStore.Audio.Media._ID,
                        MediaStore.Audio.Media.DISPLAY_NAME,
                        MediaStore.Audio.Media.TITLE,
                        MediaStore.Audio.Media.ARTIST,
                        MediaStore.Audio.Media.ALBUM,
                        MediaStore.Audio.Media.DURATION,
                        MediaStore.Audio.Media.SIZE,
                        MediaStore.Audio.Media.MIME_TYPE,
                        MediaStore.Audio.Media.DATE_ADDED,
                };
                String selection = MediaStore.Audio.Media.IS_MUSIC + " != 0 AND "
                        + MediaStore.Audio.Media.DURATION + " >= 1000 AND "
                        + MediaStore.Audio.Media.SIZE + " > 0";
                String order = MediaStore.Audio.Media.DATE_ADDED + " ASC";
                try {
                    cursor = resolver.query(collection, fullProjection, selection, null, order);
                } catch (SecurityException denied) {
                    throw denied;
                } catch (RuntimeException schemaIssue) {
                    Log.w(TAG, "Full MediaStore projection unavailable, retrying basic", schemaIssue);
                    cursor = resolver.query(collection, basicProjection, selection, null, order);
                }
                if (cursor != null) {
                    int idIdx = cursor.getColumnIndex(MediaStore.Audio.Media._ID);
                    int nameIdx = cursor.getColumnIndex(MediaStore.Audio.Media.DISPLAY_NAME);
                    int titleIdx = cursor.getColumnIndex(MediaStore.Audio.Media.TITLE);
                    int artistIdx = cursor.getColumnIndex(MediaStore.Audio.Media.ARTIST);
                    int albumIdx = cursor.getColumnIndex(MediaStore.Audio.Media.ALBUM);
                    int albumIdIdx = cursor.getColumnIndex(MediaStore.Audio.Media.ALBUM_ID);
                    int durationIdx = cursor.getColumnIndex(MediaStore.Audio.Media.DURATION);
                    int sizeIdx = cursor.getColumnIndex(MediaStore.Audio.Media.SIZE);
                    int mimeIdx = cursor.getColumnIndex(MediaStore.Audio.Media.MIME_TYPE);
                    int dateIdx = cursor.getColumnIndex(MediaStore.Audio.Media.DATE_ADDED);
                    int yearIdx = cursor.getColumnIndex(MediaStore.Audio.Media.YEAR);
                    while (cursor.moveToNext()) {
                        long mediaId = cursorLong(cursor, idIdx);
                        long size = cursorLong(cursor, sizeIdx);
                        long duration = cursorLong(cursor, durationIdx);
                        if (mediaId <= 0 || size <= 0 || duration < 1000) continue;
                        try {
                            JSONObject o = new JSONObject();
                            o.put("mediaId", String.valueOf(mediaId));
                            o.put("fileName", cursorString(cursor, nameIdx));
                            o.put("title", cursorString(cursor, titleIdx));
                            o.put("artist", cursorString(cursor, artistIdx));
                            o.put("album", cursorString(cursor, albumIdx));
                            long albumId = cursorLong(cursor, albumIdIdx);
                            o.put("albumId", albumId > 0 ? String.valueOf(albumId) : "");
                            o.put("duration", duration);
                            o.put("size", size);
                            o.put("mime", cursorString(cursor, mimeIdx));
                            o.put("dateAdded", cursorLong(cursor, dateIdx));
                            long year = cursorLong(cursor, yearIdx);
                            o.put("year", year > 1800 && year < 2200 ? year : 0);
                            rows.put(o);
                        } catch (Throwable rowError) {
                            Log.w(TAG, "Skipping unreadable media row", rowError);
                        }
                    }
                }
            } catch (SecurityException denied) {
                error = "permission";
            } catch (Throwable t) {
                Log.e(TAG, "MediaStore scan failed", t);
                error = "scan_failed";
            } finally {
                if (cursor != null) {
                    try {
                        cursor.close();
                    } catch (Throwable ignored) {
                        // nothing to do
                    }
                }
            }
        }

        if (error != null) {
            callJs("window.__reetNative&&window.__reetNative._scanDone&&window.__reetNative._scanDone("
                    + JSONObject.quote(scanId) + ",0," + JSONObject.quote(error) + ")");
            return;
        }
        String json = rows.toString();
        for (int start = 0; start < json.length(); start += SCAN_CHUNK_CHARS) {
            String chunk = json.substring(start, Math.min(json.length(), start + SCAN_CHUNK_CHARS));
            callJs("window.__reetNative&&window.__reetNative._scanChunk&&window.__reetNative._scanChunk("
                    + JSONObject.quote(scanId) + "," + JSONObject.quote(chunk) + ")");
        }
        callJs("window.__reetNative&&window.__reetNative._scanDone&&window.__reetNative._scanDone("
                + JSONObject.quote(scanId) + "," + rows.length() + ",null)");
    }

    private static String cursorString(Cursor cursor, int index) {
        if (cursor == null || index < 0) return "";
        try {
            if (cursor.isNull(index)) return "";
            String value = cursor.getString(index);
            if (value == null || "<unknown>".equalsIgnoreCase(value)) return "";
            return value;
        } catch (Throwable t) {
            return "";
        }
    }

    private static long cursorLong(Cursor cursor, int index) {
        if (cursor == null || index < 0) return 0L;
        try {
            if (cursor.isNull(index)) return 0L;
            return cursor.getLong(index);
        } catch (Throwable t) {
            try {
                String value = cursor.getString(index);
                return value != null ? Long.parseLong(value.trim()) : 0L;
            } catch (Throwable ignored) {
                return 0L;
            }
        }
    }

    private static boolean isValidDigits(String value) {
        if (value == null || value.isEmpty()) return false;
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            if (c < '0' || c > '9') return false;
        }
        return true;
    }

    private Uri audioContentUri(long mediaId) {
        return ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, mediaId);
    }

    private String queryAudioMime(long mediaId) {
        Cursor cursor = null;
        try {
            cursor = getContentResolver().query(audioContentUri(mediaId),
                    new String[] { MediaStore.Audio.Media.MIME_TYPE }, null, null, null);
            if (cursor != null && cursor.moveToFirst() && !cursor.isNull(0)) {
                String mime = cursor.getString(0);
                if (mime != null && !mime.trim().isEmpty()) return mime.trim();
            }
        } catch (Throwable ignored) {
            // fall through to a safe default
        } finally {
            if (cursor != null) {
                try {
                    cursor.close();
                } catch (Throwable ignored) {
                    // nothing to do
                }
            }
        }
        return "audio/mpeg";
    }

    private static String headerIgnoreCase(Map<String, String> headers, String name) {
        if (headers == null || name == null) return null;
        for (Map.Entry<String, String> entry : headers.entrySet()) {
            if (entry.getKey() != null && entry.getKey().equalsIgnoreCase(name)) {
                return entry.getValue();
            }
        }
        return null;
    }

    /** Returns null when no Range header was sent, {-1,-1} when it is unsatisfiable. */
    private static long[] parseRangeHeader(String header, long total) {
        if (header == null) return null;
        String value = header.trim();
        if (!value.toLowerCase(Locale.ROOT).startsWith("bytes=")) return new long[] { -1L, -1L };
        String spec = value.substring(6);
        int comma = spec.indexOf(',');
        if (comma >= 0) spec = spec.substring(0, comma);
        spec = spec.trim();
        int dash = spec.indexOf('-');
        if (dash < 0) return new long[] { -1L, -1L };
        String left = spec.substring(0, dash).trim();
        String right = spec.substring(dash + 1).trim();
        try {
            long start;
            long end;
            if (left.isEmpty()) {
                long suffix = Long.parseLong(right);
                if (suffix <= 0) return new long[] { -1L, -1L };
                start = Math.max(0L, total - suffix);
                end = total - 1L;
            } else {
                start = Long.parseLong(left);
                end = right.isEmpty() ? total - 1L : Long.parseLong(right);
            }
            if (start < 0 || start >= total) return new long[] { -1L, -1L };
            if (end >= total) end = total - 1L;
            if (end < start) return new long[] { -1L, -1L };
            return new long[] { start, end };
        } catch (NumberFormatException e) {
            return new long[] { -1L, -1L };
        }
    }

    private static boolean skipFully(InputStream in, long bytes) throws IOException {
        long remaining = bytes;
        while (remaining > 0) {
            long skipped = in.skip(remaining);
            if (skipped <= 0) {
                if (in.read() < 0) return false;
                skipped = 1;
            }
            remaining -= skipped;
        }
        return true;
    }

    private static void closeQuietly(AssetFileDescriptor afd) {
        if (afd == null) return;
        try {
            afd.close();
        } catch (Throwable ignored) {
            // nothing to do
        }
    }

    private static final class BoundedInputStream extends InputStream {
        private final InputStream in;
        private long remaining;

        BoundedInputStream(InputStream in, long length) {
            this.in = in;
            this.remaining = length;
        }

        @Override
        public int read() throws IOException {
            if (remaining <= 0) return -1;
            int b = in.read();
            if (b >= 0) remaining--;
            return b;
        }

        @Override
        public int read(byte[] buffer, int offset, int length) throws IOException {
            if (remaining <= 0) return -1;
            if (length <= 0) return 0;
            int allowed = (int) Math.min((long) length, remaining);
            int read = in.read(buffer, offset, allowed);
            if (read > 0) remaining -= read;
            return read;
        }

        @Override
        public long skip(long n) throws IOException {
            if (n <= 0 || remaining <= 0) return 0;
            long skipped = in.skip(Math.min(n, remaining));
            if (skipped > 0) remaining -= skipped;
            return skipped;
        }

        @Override
        public void close() throws IOException {
            // AssetFileDescriptor.createInputStream() owns and closes the underlying descriptor.
            in.close();
        }
    }

    private WebResourceResponse serveNativeAudio(String idPart, Map<String, String> requestHeaders) {
        String clean = idPart != null ? idPart.trim() : "";
        int slash = clean.indexOf('/');
        if (slash >= 0) clean = clean.substring(0, slash);
        if (!isValidDigits(clean)) return textResponse(404, "Not Found", "Not found");
        final long mediaId;
        try {
            mediaId = Long.parseLong(clean);
        } catch (NumberFormatException e) {
            return textResponse(404, "Not Found", "Not found");
        }
        if (mediaId <= 0) return textResponse(404, "Not Found", "Not found");

        AssetFileDescriptor afd = null;
        InputStream source = null;
        boolean handedOff = false;
        try {
            ContentResolver resolver = getContentResolver();
            afd = resolver.openAssetFileDescriptor(audioContentUri(mediaId), "r");
            if (afd == null) return textResponse(404, "Not Found", "Not found");
            long total = afd.getLength();
            if (total < 0 && afd.getParcelFileDescriptor() != null) {
                total = afd.getParcelFileDescriptor().getStatSize();
            }
            if (total <= 0) {
                closeQuietly(afd);
                return textResponse(404, "Not Found", "Not found");
            }

            String rangeHeader = headerIgnoreCase(requestHeaders, "Range");
            long[] range = parseRangeHeader(rangeHeader, total);
            if (range != null && range[0] < 0) {
                closeQuietly(afd);
                Map<String, String> headers = new HashMap<>();
                headers.put("Content-Range", "bytes */" + total);
                headers.put("Accept-Ranges", "bytes");
                headers.put("Content-Length", "0");
                headers.put("Cache-Control", "no-store");
                return new WebResourceResponse("text/plain", "utf-8", 416, "Range Not Satisfiable",
                        headers, new ByteArrayInputStream(new byte[0]));
            }

            long start = range != null ? range[0] : 0L;
            long end = range != null ? range[1] : total - 1L;
            int status = range != null ? 206 : 200;
            long length = end - start + 1L;
            // createInputStream() starts at afd.getStartOffset() and owns/closes the descriptor.
            source = afd.createInputStream();
            afd = null;
            if (start > 0 && !skipFully(source, start)) {
                try {
                    source.close();
                } catch (Throwable ignored) {
                    // nothing to do
                }
                return textResponse(404, "Not Found", "Not found");
            }
            String mime = queryAudioMime(mediaId);
            Map<String, String> headers = new HashMap<>();
            headers.put("Content-Type", mime);
            headers.put("Accept-Ranges", "bytes");
            headers.put("Content-Length", String.valueOf(length));
            if (status == 206) {
                headers.put("Content-Range", "bytes " + start + "-" + end + "/" + total);
            }
            headers.put("Cache-Control", "no-store");
            headers.put("X-Content-Type-Options", "nosniff");
            InputStream body = new BoundedInputStream(source, length);
            handedOff = true;
            return new WebResourceResponse(mime, null, status,
                    status == 206 ? "Partial Content" : "OK", headers, body);
        } catch (Throwable t) {
            if (!handedOff) {
                if (source != null) {
                    try {
                        source.close();
                    } catch (Throwable ignored) {
                        // nothing to do
                    }
                }
                closeQuietly(afd);
            }
            Log.w(TAG, "Unable to stream audio " + mediaId, t);
            return textResponse(404, "Not Found", "Not found");
        }
    }

    private static byte[] readLimited(InputStream in, int maxBytes) throws IOException {
        try (InputStream stream = in; ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            byte[] buffer = new byte[8192];
            int total = 0;
            int read;
            while ((read = stream.read(buffer)) >= 0) {
                if (read == 0) continue;
                int allowed = Math.min(read, maxBytes - total);
                if (allowed > 0) out.write(buffer, 0, allowed);
                total += allowed;
                if (total >= maxBytes) break;
            }
            return out.toByteArray();
        }
    }

    private long findMediaIdForAlbum(String albumId) {
        Cursor cursor = null;
        try {
            cursor = getContentResolver().query(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                    new String[] { MediaStore.Audio.Media._ID },
                    MediaStore.Audio.Media.ALBUM_ID + " = ?",
                    new String[] { albumId }, null);
            if (cursor != null && cursor.moveToFirst()) return cursor.getLong(0);
        } catch (Throwable ignored) {
            // album id may not be queryable on this device
        } finally {
            if (cursor != null) {
                try {
                    cursor.close();
                } catch (Throwable ignored) {
                    // nothing to do
                }
            }
        }
        return 0L;
    }

    private byte[] embeddedArt(long mediaId) {
        if (mediaId <= 0) return null;
        MediaMetadataRetriever mmr = new MediaMetadataRetriever();
        try {
            mmr.setDataSource(MainActivity.this, audioContentUri(mediaId));
            byte[] picture = mmr.getEmbeddedPicture();
            if (picture != null && picture.length > 0 && picture.length <= 4 * 1024 * 1024) {
                return picture;
            }
        } catch (Throwable ignored) {
            // no embedded art or unreadable file
        } finally {
            try {
                mmr.release();
            } catch (Throwable ignored) {
                // nothing to do
            }
        }
        return null;
    }

    private byte[] loadNativeArt(char kind, String idPart) {
        if (kind == 'a') {
            try {
                Uri albumUri = ContentUris.withAppendedId(
                        Uri.parse("content://media/external/audio/albumart"), Long.parseLong(idPart));
                InputStream in = getContentResolver().openInputStream(albumUri);
                if (in != null) {
                    byte[] data = readLimited(in, 2 * 1024 * 1024);
                    if (data.length > 0) return data;
                }
            } catch (Throwable ignored) {
                // fall back to embedded art from a song in this album
            }
            long mediaId = findMediaIdForAlbum(idPart);
            return embeddedArt(mediaId);
        }
        return embeddedArt(Long.parseLong(idPart));
    }

    private static String imageMime(byte[] data) {
        if (data == null || data.length < 4) return "image/jpeg";
        int b0 = data[0] & 0xFF;
        int b1 = data[1] & 0xFF;
        int b2 = data[2] & 0xFF;
        int b3 = data[3] & 0xFF;
        if (b0 == 0x89 && b1 == 0x50 && b2 == 0x4E && b3 == 0x47) return "image/png";
        if (b0 == 0x52 && b1 == 0x49 && b2 == 0x46 && b3 == 0x46) return "image/webp";
        if (b0 == 0x47 && b1 == 0x49 && b2 == 0x46) return "image/gif";
        return "image/jpeg";
    }

    private WebResourceResponse serveNativeArt(String keyPart) {
        String key = keyPart != null ? keyPart.trim() : "";
        if (key.length() < 2) return textResponse(404, "Not Found", "Not found");
        char kind = key.charAt(0);
        String idPart = key.substring(1);
        if ((kind != 'a' && kind != 'm') || !isValidDigits(idPart)) {
            return textResponse(404, "Not Found", "Not found");
        }
        byte[] data;
        synchronized (artLock) {
            data = artCache.get(key);
        }
        if (data == null) {
            data = loadNativeArt(kind, idPart);
            if (data == null) data = new byte[0];
            synchronized (artLock) {
                if (artCache.size() >= ART_CACHE_MAX) artCache.clear();
                artCache.put(key, data);
            }
        }
        if (data.length == 0) return textResponse(404, "Not Found", "Not found");
        String mime = imageMime(data);
        Map<String, String> headers = new HashMap<>();
        headers.put("Cache-Control", "private, max-age=86400");
        headers.put("X-Content-Type-Options", "nosniff");
        return new WebResourceResponse(mime, null, 200, "OK", headers, new ByteArrayInputStream(data));
    }

    /* ------------------------------------------------------------------ */
    /* WebView clients                                                    */
    /* ------------------------------------------------------------------ */

    private class LocalClient extends WebViewClient {
        @Override
        public WebResourceResponse shouldInterceptRequest(WebView view, WebResourceRequest request) {
            Uri uri = request != null ? request.getUrl() : null;
            if (uri != null && "https".equals(uri.getScheme()) && APP_HOST.equals(uri.getHost())) {
                String path = uri.getPath();
                if (path != null) {
                    if (path.startsWith(NATIVE_AUDIO_PREFIX)) {
                        return serveNativeAudio(path.substring(NATIVE_AUDIO_PREFIX.length()),
                                request.getRequestHeaders());
                    }
                    if (path.startsWith(NATIVE_ART_PREFIX)) {
                        return serveNativeArt(path.substring(NATIVE_ART_PREFIX.length()));
                    }
                }
                return serveAsset(path);
            }
            return null;
        }

        @Override
        public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
            Uri uri = request != null ? request.getUrl() : null;
            if (uri == null) return true;
            String scheme = uri.getScheme();
            if ("https".equals(scheme) && APP_HOST.equals(uri.getHost())) return false;
            if ("about".equals(scheme) || "blob".equals(scheme) || "data".equals(scheme)) return false;
            openExternal(uri);
            return true;
        }

        @Override
        public void onPageFinished(WebView view, String url) {
            pageFinished = true;
            if (errorView == null) revealApp();
            callJs("window.__reetNative&&window.__reetNative._ready&&window.__reetNative._ready()");
        }

        @Override
        public void onReceivedError(WebView view, WebResourceRequest request, WebResourceError error) {
            if (request != null && request.isForMainFrame()) {
                pageFinished = false;
                Log.e(TAG, "Main frame failed: " + request.getUrl() + " — "
                        + (error != null ? error.getDescription() : "unknown"));
                showErrorOverlay(
                        getString(R.string.load_error_title),
                        getString(R.string.load_error_message),
                        true, true);
            }
        }

        @Override
        public void onReceivedHttpError(WebView view, WebResourceRequest request, WebResourceResponse errorResponse) {
            if (request != null && request.isForMainFrame()) {
                int status = errorResponse != null ? errorResponse.getStatusCode() : 0;
                if (status >= 400) {
                    pageFinished = false;
                    Log.e(TAG, "Main frame HTTP " + status + ": " + request.getUrl());
                    showErrorOverlay(
                            getString(R.string.load_error_title),
                            getString(R.string.load_error_message),
                            true, true);
                }
            }
        }
    }

    private class AppChromeClient extends WebChromeClient {
        @Override
        public boolean onShowFileChooser(WebView view, ValueCallback<Uri[]> callback, FileChooserParams params) {
            if (filePathCallback != null) {
                filePathCallback.onReceiveValue(null);
                filePathCallback = null;
            }
            try {
                Intent intent = params != null ? params.createIntent() : null;
                if (intent == null) {
                    intent = new Intent(Intent.ACTION_GET_CONTENT);
                    intent.addCategory(Intent.CATEGORY_OPENABLE);
                    intent.setType("*/*");
                }
                if (params != null && params.getMode() == FileChooserParams.MODE_OPEN_MULTIPLE) {
                    intent.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
                }
                configurePickerMimeTypes(intent, params != null ? params.getAcceptTypes() : null);
                filePathCallback = callback;
                startActivityForResult(Intent.createChooser(intent, getString(R.string.choose_file)), REQ_FILE_CHOOSER);
                return true;
            } catch (Exception e) {
                Log.w(TAG, "File chooser unavailable", e);
                filePathCallback = null;
                if (callback != null) callback.onReceiveValue(null);
                Toast.makeText(MainActivity.this, R.string.no_file_picker, Toast.LENGTH_SHORT).show();
                return true;
            }
        }

        @Override
        public boolean onConsoleMessage(ConsoleMessage consoleMessage) {
            if (consoleMessage != null) {
                Log.d(TAG, "console: " + consoleMessage.message() + " ("
                        + consoleMessage.sourceId() + ":" + consoleMessage.lineNumber() + ")");
            }
            return true;
        }
    }

    /* ------------------------------------------------------------------ */
    /* intents, back button, lifecycle                                    */
    /* ------------------------------------------------------------------ */

    private void openExternal(Uri uri) {
        try {
            Intent intent = new Intent(Intent.ACTION_VIEW, uri);
            intent.addCategory(Intent.CATEGORY_BROWSABLE);
            startActivity(intent);
        } catch (Exception e) {
            Toast.makeText(this, R.string.no_app_to_open_link, Toast.LENGTH_SHORT).show();
        }
    }

    private static void configurePickerMimeTypes(Intent intent, String[] acceptTypes) {
        if (acceptTypes == null || acceptTypes.length == 0) {
            intent.setType("*/*");
            intent.removeExtra(Intent.EXTRA_MIME_TYPES);
            return;
        }
        boolean wantsImage = false;
        boolean wantsAudio = false;
        boolean wantsOtherExtension = false;
        for (String raw : acceptTypes) {
            if (raw == null) continue;
            for (String part : raw.split(",")) {
                String token = part.trim().toLowerCase(Locale.ROOT);
                if (token.isEmpty()) continue;
                if (token.startsWith("image/")) {
                    wantsImage = true;
                } else if (token.startsWith("audio/")) {
                    wantsAudio = true;
                } else if (token.startsWith(".mp3") || token.startsWith(".m4a")
                        || token.startsWith(".aac") || token.startsWith(".flac")
                        || token.startsWith(".wav") || token.startsWith(".ogg")
                        || token.startsWith(".oga") || token.startsWith(".opus")) {
                    wantsAudio = true;
                } else {
                    wantsOtherExtension = true;
                }
            }
        }
        if (wantsImage && !wantsAudio && !wantsOtherExtension) {
            intent.setType("image/*");
            intent.removeExtra(Intent.EXTRA_MIME_TYPES);
        } else if (wantsAudio && !wantsImage && !wantsOtherExtension) {
            intent.setType("*/*");
            intent.putExtra(Intent.EXTRA_MIME_TYPES, new String[] { "audio/*", "application/ogg" });
        } else {
            // Keep */* for mixed types or custom extensions like .lrc so Android doesn't grey them out.
            intent.setType("*/*");
            intent.removeExtra(Intent.EXTRA_MIME_TYPES);
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        if (requestCode == REQ_FILE_CHOOSER) {
            ValueCallback<Uri[]> callback = filePathCallback;
            filePathCallback = null;
            if (callback == null) return;
            Uri[] result = null;
            if (resultCode == RESULT_OK && data != null) {
                ClipData clip = data.getClipData();
                if (clip != null && clip.getItemCount() > 0) {
                    int count = clip.getItemCount();
                    Uri[] collected = new Uri[count];
                    int valid = 0;
                    for (int i = 0; i < count; i++) {
                        Uri itemUri = clip.getItemAt(i) != null ? clip.getItemAt(i).getUri() : null;
                        if (itemUri != null) {
                            collected[valid++] = itemUri;
                        }
                    }
                    if (valid == count) {
                        result = collected;
                    } else if (valid > 0) {
                        result = new Uri[valid];
                        System.arraycopy(collected, 0, result, 0, valid);
                    }
                } else if (data.getData() != null) {
                    result = new Uri[] { data.getData() };
                }
            }
            callback.onReceiveValue(result);
            return;
        }
        super.onActivityResult(requestCode, resultCode, data);
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (webView != null && pageFinished) {
            mainHandler.postDelayed(new Runnable() {
                @Override
                public void run() {
                    callJs("window.__reetNative&&window.__reetNative._resume&&window.__reetNative._resume()");
                }
            }, 200L);
        }
    }

    @Override
    @SuppressWarnings("deprecation")
    public void onBackPressed() {
        if (webView != null && webView.canGoBack()) {
            webView.goBack();
        } else {
            super.onBackPressed();
        }
    }

    @Override
    protected void onDestroy() {
        mainHandler.removeCallbacksAndMessages(null);
        scanExecutor.shutdownNow();
        if (filePathCallback != null) {
            filePathCallback.onReceiveValue(null);
            filePathCallback = null;
        }
        if (webView != null) {
            if (webView.getParent() instanceof ViewGroup) {
                ((ViewGroup) webView.getParent()).removeView(webView);
            }
            webView.stopLoading();
            webView.destroy();
            webView = null;
        }
        super.onDestroy();
    }

    private int dp(int value) {
        return (int) (getResources().getDisplayMetrics().density * value + 0.5f);
    }
}
