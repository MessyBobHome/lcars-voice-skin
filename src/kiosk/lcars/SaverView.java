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
 * The screensaver as a native view, while a font from Home Assistant is used: the same page Kiosk Satellite opens for the packaged
 * screensaver, with the same options in its address's fragment, but in a WebView of the plugin's own, so the page can
 * load the font from the plugin's storage. Touches pass through to Kiosk Satellite, which closes the screensaver.
 */
final class SaverView extends FrameLayout {
    private final WebView web;
    private final String page;
    /** The options showing, as JSON, and how many times the page has been opened. Main thread only. */
    private String options;
    private int loads;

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
        });
        addView(web, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));
        show(options);
    }

    /** Opens the page with new options, as Kiosk Satellite does when packaged ones change. Main thread. */
    void show(String json) {
        if (page == null || json == null || json.equals(options)) return;
        options = json;
        // A new query each time, so the page loads afresh: a new fragment alone wouldn't reload it.
        web.loadUrl(Uri.fromFile(new File(page)).buildUpon().encodedQuery("load=" + (++loads))
            .encodedFragment(Uri.encode(json)).build().toString());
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
