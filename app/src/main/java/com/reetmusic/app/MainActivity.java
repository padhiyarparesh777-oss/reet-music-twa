package com.reetmusic.app;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.content.ClipData;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.webkit.ConsoleMessage;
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

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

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
    private static final long SPLASH_TIMEOUT_MS = 9000L;

    private FrameLayout root;
    private WebView webView;
    private View splashView;
    private View errorView;
    private ValueCallback<Uri[]> filePathCallback;
    private boolean pageFinished;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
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
    /* WebView clients                                                    */
    /* ------------------------------------------------------------------ */

    private class LocalClient extends WebViewClient {
        @Override
        public WebResourceResponse shouldInterceptRequest(WebView view, WebResourceRequest request) {
            Uri uri = request != null ? request.getUrl() : null;
            if (uri != null && "https".equals(uri.getScheme()) && APP_HOST.equals(uri.getHost())) {
                return serveAsset(uri.getPath());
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
