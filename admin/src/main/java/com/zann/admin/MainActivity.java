package com.zann.admin;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.view.ViewGroup;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;

import androidx.swiperefreshlayout.widget.SwipeRefreshLayout;

/** Pembungkus panel admin ZANN MUSIC: memuat halaman /admin langsung dari server, jadi tiap
 *  pembaruan panel langsung ikut tanpa perlu membangun APK ulang. Token admin diingat di dalam app. */
public class MainActivity extends Activity {
    private static final int BG = 0xFF0B0B10;

    private WebView web;
    private SwipeRefreshLayout swipe;
    private String home;
    private boolean showingError;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        home = getString(R.string.admin_url);

        web = new WebView(this);
        web.setBackgroundColor(BG);

        swipe = new SwipeRefreshLayout(this);
        swipe.setColorSchemeColors(0xFFFF4D5E);
        swipe.setProgressBackgroundColorSchemeColor(0xFF16161D);
        swipe.addView(web, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        swipe.setOnRefreshListener(this::reload);
        setContentView(swipe);

        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true); // token admin disimpan di localStorage halaman
        s.setAllowFileAccess(false);
        s.setAllowContentAccess(false);
        s.setSaveFormData(false);

        web.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) {
                Uri u = r.getUrl();
                Uri h = Uri.parse(home);
                if (u.getHost() != null && u.getHost().equals(h.getHost())) return false;
                try {
                    startActivity(new Intent(Intent.ACTION_VIEW, u));
                } catch (ActivityNotFoundException ignored) {
                }
                return true;
            }

            @Override
            public void onPageFinished(WebView v, String url) {
                swipe.setRefreshing(false);
            }

            @Override
            public void onReceivedError(WebView v, WebResourceRequest r, WebResourceError e) {
                if (!r.isForMainFrame()) return;
                swipe.setRefreshing(false);
                showError("Tidak bisa terhubung ke panel. Periksa internet lalu tarik layar ke bawah.");
            }
        });

        if (home == null || home.length() < 12) {
            showError("Alamat panel belum diisi. Isi ANALYTICS_URL di gradle.properties lalu build ulang.");
            return;
        }
        if (state != null && web.restoreState(state) != null) return;
        web.loadUrl(home);
    }

    private void showError(String msg) {
        showingError = true;
        String html = "<html><body style='background:#0b0b10;color:#f2f2f7;font:16px system-ui;"
                + "display:flex;align-items:center;justify-content:center;height:100vh;margin:0;"
                + "text-align:center;padding:24px;box-sizing:border-box'><div>" + msg + "</div></body></html>";
        web.loadDataWithBaseURL(null, html, "text/html", "utf-8", null);
    }

    private void reload() {
        if (home == null || home.length() < 12) {
            swipe.setRefreshing(false);
            return;
        }
        if (showingError) {
            showingError = false;
            web.loadUrl(home);
        } else {
            web.reload();
        }
    }

    @Override
    protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        web.saveState(out);
    }

    @Override
    protected void onPause() {
        web.onPause();
        super.onPause();
    }

    @Override
    protected void onResume() {
        super.onResume();
        web.onResume();
    }

    @Override
    @SuppressWarnings("deprecation")
    public void onBackPressed() {
        if (web.canGoBack() && !showingError) web.goBack();
        else super.onBackPressed();
    }

    @Override
    protected void onDestroy() {
        swipe.removeView(web);
        web.destroy();
        super.onDestroy();
    }
}
