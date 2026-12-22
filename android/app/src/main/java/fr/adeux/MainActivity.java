package fr.adeux;

import android.app.Activity;
import android.appwidget.AppWidgetManager;
import android.content.ComponentName;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Rect;
import android.os.Bundle;
import android.view.WindowManager;
import android.webkit.JavascriptInterface;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import java.io.IOException;

/** Fenêtre transparente posée par-dessus l'accueil : la toile s'ouvre à la place exacte du widget. */
public class MainActivity extends Activity {
    static volatile boolean visible;
    private static final String ORIGIN = "https://appassets.androidplatform.net/";
    private WebView web;
    private volatile String bounds = "";

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        WindowManager.LayoutParams p = getWindow().getAttributes();
        p.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS;
        p.setBlurBehindRadius(60);
        getWindow().setAttributes(p);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND);
        getWindow().setDecorFitsSystemWindows(false);

        Rect r = getIntent().getSourceBounds();
        if (r != null && "draw".equals(getIntent().getAction())) {
            float d = getResources().getDisplayMetrics().density, s = Math.min(r.width(), r.height()) / d;
            if (s >= 100) bounds = (r.exactCenterX() / d - s / 2) + "," + (r.exactCenterY() / d - s / 2) + "," + s;
        }

        web = new WebView(this);
        web.setBackgroundColor(Color.TRANSPARENT);
        web.setOverScrollMode(WebView.OVER_SCROLL_NEVER);
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setTextZoom(100);
        s.setAllowFileAccess(false);
        web.addJavascriptInterface(new Bridge(), "Android");
        web.setWebViewClient(new WebViewClient() {
            @Override public WebResourceResponse shouldInterceptRequest(WebView v, WebResourceRequest q) {
                String u = q.getUrl().toString();
                if (!u.startsWith(ORIGIN)) return null;
                String f = q.getUrl().getLastPathSegment();
                try { return new WebResourceResponse("icon.png".equals(f) ? "image/png" : "text/html", "utf-8", getAssets().open("icon.png".equals(f) ? f : "index.html")); }
                catch (IOException e) { return null; }
            }
            @Override public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest q) { return !q.getUrl().toString().startsWith(ORIGIN); }
        });
        setContentView(web);
        web.loadUrl(ORIGIN + "index.html");
    }

    @Override protected void onStart() { super.onStart(); visible = true; SyncService.start(this); }

    @Override protected void onStop() {
        super.onStop();
        visible = false;
        SyncService.changed(this);
        if (!isChangingConfigurations()) finish();
    }

    @Override protected void onDestroy() { web.destroy(); super.onDestroy(); }

    private final class Bridge {
        @JavascriptInterface public String bounds() { return bounds; }
        @JavascriptInterface public String code() { return Store.code(MainActivity.this); }
        @JavascriptInterface public String load() { return Store.text(MainActivity.this); }
        @JavascriptInterface public void save(String s) {
            if (Store.merge(MainActivity.this, s)) { DrawWidget.refresh(MainActivity.this); SyncService.changed(MainActivity.this); }
        }
        @JavascriptInterface public void setCode(String c) {
            if (Store.setCode(MainActivity.this, c)) { DrawWidget.refresh(MainActivity.this); SyncService.newCode(MainActivity.this); }
        }
        /** Propose d'ajouter le widget à l'accueil s'il n'y est pas encore. */
        @JavascriptInterface public void pin() {
            AppWidgetManager m = getSystemService(AppWidgetManager.class);
            if (DrawWidget.ids(MainActivity.this).length == 0 && m.isRequestPinAppWidgetSupported())
                runOnUiThread(() -> m.requestPinAppWidget(new ComponentName(MainActivity.this, DrawWidget.class), null, null));
        }
        @JavascriptInterface public void share(String c) {
            Intent i = new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, "Dessine avec moi. Code : " + c);
            runOnUiThread(() -> startActivity(Intent.createChooser(i, "Code : " + c)));
        }
        @JavascriptInterface public void close() { runOnUiThread(MainActivity.this::finish); }
    }
}
