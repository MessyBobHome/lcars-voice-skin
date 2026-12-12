// SPDX-License-Identifier: Apache-2.0
package kiosk.lcars;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Color;
import android.net.Uri;
import android.view.MotionEvent;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;
import java.io.File;

/**
 * The screensaver as a native view: the same page Kiosk Satellite opens for the packaged screensaver, with the same
 * options in its address's fragment, but in a WebView of the plugin's own. New options reach the page in place, and it
 * can load a font from Home Assistant from the plugin's storage. Touches pass through to Kiosk Satellite, which closes
 * the screensaver.
 */
final class SaverView extends FrameLayout {
    private final WebView web;
    private final String page;
    /** The options showing, as JSON, and whether the page has loaded to take new ones in place. Main thread only. */
    private String options;
    private boolean loaded;

    @SuppressLint("SetJavaScriptEnabled")
    SaverView(Context context, String page, HaFonts font, String options) {
        super(context);
        this.page = page;
        setBackgroundColor(Color.BLACK);
        web = new WebView(context);
        web.setBackgroundColor(Color.BLACK);
        web.setVerticalScrollBarEnabled(false);
        web.setHorizontalScrollBarEnabled(false);
        web.setFocusable(false);
        WebSettings settings = web.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setAllowFileAccess(true);
        settings.setAllowContentAccess(false);
        settings.setDomStorageEnabled(false);
        settings.setSupportZoom(false);
        web.setWebViewClient(new WebViewClient() {
            @Override public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                return true;
            }

            @Override public WebResourceResponse shouldInterceptRequest(WebView view, WebResourceRequest request) {
                return HudView.filter(request, font);
            }

            @Override public void onPageFinished(WebView view, String url) {
                if (loaded) return;
                loaded = true;
                // Options that came while it loaded.
                String latest = SaverView.this.options;
                if (latest != null && !latest.equals(opened)) send(latest);
            }
        });
        addView(web, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));
        if (page != null && options != null) {
            this.options = options;
            opened = options;
            web.loadUrl(Uri.fromFile(new File(page)).buildUpon().encodedFragment(Uri.encode(options)).build().toString());
        }
    }

    /** The options the page was opened with. Main thread only. */
    private String opened;

    /**
     * New options: handed to the page in place, so it changes without reloading or going black. Before it has loaded,
     * they wait for it. Main thread.
     */
    void show(String json) {
        if (page == null || json == null || json.equals(options)) return;
        options = json;
        if (opened == null) {
            opened = json;
            web.loadUrl(Uri.fromFile(new File(page)).buildUpon().encodedFragment(Uri.encode(json)).build().toString());
        } else if (loaded) {
            send(json);
        }
    }

    private void send(String json) {
        web.evaluateJavascript("window.lcars&&lcars.screensaver&&lcars.screensaver(" + json + ")", null);
    }

    /** Takes no touches: they stay with Kiosk Satellite. */
    @Override public boolean onInterceptTouchEvent(MotionEvent event) {
        return true;
    }

    @Override public boolean onTouchEvent(MotionEvent event) {
        return false;
    }

    /** Rests while out of sight, such as with the screen off. */
    @Override protected void onWindowVisibilityChanged(int visibility) {
        super.onWindowVisibilityChanged(visibility);
        if (visibility == VISIBLE) web.onResume();
        else web.onPause();
    }

    /** The screensaver is gone. Frees the WebView. Main thread. */
    void release() {
        removeAllViews();
        web.stopLoading();
        web.loadUrl("about:blank");
        web.destroy();
    }
}
