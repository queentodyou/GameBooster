package com.adblock.app;

import android.app.Activity;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.os.Bundle;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.webkit.CookieManager;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.Switch;
import android.widget.TextView;
import androidx.webkit.WebViewCompat;
import androidx.webkit.WebViewFeature;
import java.io.ByteArrayInputStream;
import java.util.Collections;
import java.util.concurrent.atomic.AtomicInteger;

/** Browser bawaan yang memblokir permintaan iklan dan menyaring iklan YouTube dan Facebook versi web. */
public class BrowserActivity extends Activity {
    private static final String[] BAD_PATHS = {"/pagead/", "/api/stats/ads", "/ptracking", "/get_midroll_",
            "&adformat=", "/pcs/activeview", "/ads/measurement/", "doubleclick.net/"};
    private static final String SCRIPT = Scripts.YOUTUBE + Scripts.FACEBOOK;

    private WebView web;
    private EditText bar;
    private TextView count;
    private final AtomicInteger blocked = new AtomicInteger();
    private volatile boolean filter = true;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        if (!Blocklist.loaded()) new Thread(() -> Blocklist.reload(this)).start();

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(0xFF0B0F1A);
        root.setFitsSystemWindows(true);

        LinearLayout top = new LinearLayout(this);
        top.setGravity(Gravity.CENTER_VERTICAL);
        bar = new EditText(this);
        bar.setSingleLine(true);
        bar.setHint("Cari atau ketik alamat");
        bar.setTextColor(Color.WHITE);
        bar.setHintTextColor(0xFF8A93A6);
        bar.setImeOptions(EditorInfo.IME_ACTION_GO);
        bar.setOnEditorActionListener((v, a, e) -> { go(bar.getText().toString()); return true; });
        top.addView(bar, new LinearLayout.LayoutParams(0, -2, 1));
        Button goBtn = small("Buka", v -> go(bar.getText().toString()));
        top.addView(goBtn);
        root.addView(top);

        LinearLayout quick = new LinearLayout(this);
        quick.addView(small("YouTube", v -> go("https://m.youtube.com")), new LinearLayout.LayoutParams(0, -2, 1));
        quick.addView(small("Facebook", v -> go("https://m.facebook.com")), new LinearLayout.LayoutParams(0, -2, 1));
        quick.addView(small("Google", v -> go("https://www.google.com")), new LinearLayout.LayoutParams(0, -2, 1));
        root.addView(quick);

        web = new WebView(this);
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setMediaPlaybackRequiresUserGesture(false);
        CookieManager.getInstance().setAcceptCookie(true);
        CookieManager.getInstance().setAcceptThirdPartyCookies(web, true);
        if (WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)) {
            WebViewCompat.addDocumentStartJavaScript(web, SCRIPT, Collections.singleton("*"));
        }
        web.setWebViewClient(new WebViewClient() {
            @Override public WebResourceResponse shouldInterceptRequest(WebView v, WebResourceRequest r) {
                if (filter && !r.isForMainFrame() && isBad(r)) {
                    blocked.incrementAndGet();
                    return new WebResourceResponse("text/plain", "utf-8", new ByteArrayInputStream(new byte[0]));
                }
                return null;
            }

            @Override public void onPageStarted(WebView v, String url, Bitmap icon) {
                bar.setText(url);
                if (filter && !WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)) {
                    v.evaluateJavascript(SCRIPT, null);
                }
            }

            @Override public void onPageFinished(WebView v, String url) {
                if (filter) v.evaluateJavascript(SCRIPT, null);
                count.setText("Diblokir: " + blocked.get());
            }
        });

        LinearLayout nav = new LinearLayout(this);
        nav.setGravity(Gravity.CENTER_VERTICAL);
        nav.addView(small("←", v -> { if (web.canGoBack()) web.goBack(); }));
        nav.addView(small("→", v -> { if (web.canGoForward()) web.goForward(); }));
        nav.addView(small("⟳", v -> web.reload()));
        count = new TextView(this);
        count.setTextColor(0xFF2ED47A);
        count.setText("Diblokir: 0");
        count.setGravity(Gravity.CENTER);
        nav.addView(count, new LinearLayout.LayoutParams(0, -2, 1));
        Switch sw = new Switch(this);
        sw.setText("Filter ");
        sw.setTextColor(Color.WHITE);
        sw.setChecked(true);
        sw.setOnCheckedChangeListener((v, on) -> { filter = on; web.reload(); });
        nav.addView(sw);

        root.addView(web, new LinearLayout.LayoutParams(-1, 0, 1));
        root.addView(nav);
        setContentView(root);
        go("https://m.youtube.com");
    }

    private boolean isBad(WebResourceRequest r) {
        String host = r.getUrl().getHost();
        if (host != null && Blocklist.isBlocked(host)) return true;
        String u = r.getUrl().toString();
        for (String p : BAD_PATHS) if (u.contains(p)) return true;
        return false;
    }

    private Button small(String t, View.OnClickListener l) {
        Button b = new Button(this);
        b.setText(t);
        b.setAllCaps(false);
        b.setOnClickListener(l);
        return b;
    }

    private void go(String in) {
        String s = in.trim();
        if (s.isEmpty()) return;
        if (!s.startsWith("http://") && !s.startsWith("https://")) {
            s = (s.contains(" ") || !s.contains(".")) ? "https://www.google.com/search?q=" + android.net.Uri.encode(s) : "https://" + s;
        }
        web.loadUrl(s);
    }

    @Override public boolean onKeyDown(int code, KeyEvent e) {
        if (code == KeyEvent.KEYCODE_BACK && web.canGoBack()) {
            web.goBack();
            return true;
        }
        return super.onKeyDown(code, e);
    }

    @Override protected void onDestroy() {
        web.destroy();
        super.onDestroy();
    }
}
