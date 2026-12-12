// SPDX-License-Identifier: Apache-2.0
package kiosk.lcars;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Color;
import android.net.Uri;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewPropertyAnimator;
import android.view.animation.AccelerateInterpolator;
import android.view.animation.DecelerateInterpolator;
import android.webkit.JavascriptInterface;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;
import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.util.Collections;
import java.util.Locale;

/**
 * The LCARS page from the plugin's assets in a WebView. The page draws everything: the frame,
 * the meters and the words. Java only hands it the turn as it changes. The page loads from the
 * verified package, and the font from Home Assistant in the plugin's storage; every other request is refused, so it never reaches the
 * network.
 *
 * The view stays built between turns, out of sight, so a turn shows a page that has already loaded its fonts and laid
 * itself out. Java slides or fades it in and out itself (present), once the page is drawn as it should look.
 */
final class HudView extends FrameLayout {
    private final WebView web;
    private final String mode;
    private boolean loaded;
    /** The latest state and level, sent once the page has loaded. Main thread only. */
    private String state;
    private float level;
    private boolean levelQueued;
    /**
     * One call into the page at a time, each kind: while one runs, only the newest state or level waits behind it, so
     * a busy page never falls behind on a queue of old ones. Main thread only.
     */
    private boolean stateInFlight, levelInFlight, levelWaiting;
    private String stateWaiting;
    /** Runs once the page has taken every state sent so far. Main thread only. */
    private Runnable afterSync;
    /** Whether the page has drawn itself as it will look, and whether it should be on screen. Main thread only. */
    private boolean ready, wanted;
    private boolean slide = true;
    private int duration;
    /** The docked bar's size in pixels, or 0 to fill the overlay. */
    private int fixedWidth, fixedHeight;
    /** Told where the reply is while it has more than fits, so it can be scrolled. Main thread only. */
    private ScrollListener scrollListener;

    /** Hears where the page's reply is, as shares of the view ("left,top,right,bottom"), or "" for nowhere. */
    interface ScrollListener {
        void scrollArea(HudView hud, String area);
    }

    /** What the page may call: where its reply is, and that it's ready to be seen. */
    private final class Bridge {
        @JavascriptInterface public void ready() {
            post(() -> {
                ready = true;
                if (wanted) whenSynced(HudView.this::comeIn);
            });
        }

        @JavascriptInterface public void scrollArea(String area) {
            String value = area == null ? "" : area;
            post(() -> {
                if (scrollListener != null) scrollListener.scrollArea(HudView.this, value);
            });
        }
    }

    /** The page's address for the font from Home Assistant. Its query only changes when the font does. */
    static final String FONT_PATH = "/fonts/user-font";

    /**
     * Lets the page's own files load, serves the font from Home Assistant from storage, and refuses everything else. For the skin's view
     * and the screensaver's.
     */
    static WebResourceResponse filter(WebResourceRequest request, HaFonts font) {
        Uri url = request.getUrl();
        if ("file".equals(url.getScheme())) {
            String path = url.getPath();
            if (path == null || !path.endsWith(FONT_PATH)) return null;
            File file = font == null ? null : font.file();
            if (file != null) {
                try {
                    return new WebResourceResponse(font.mime(), null, 200, "OK",
                        Collections.singletonMap("Access-Control-Allow-Origin", "*"), new FileInputStream(file));
                } catch (IOException gone) {
                    // Cleared from storage while the page was up: as if there were none.
                }
            }
            return new WebResourceResponse("text/plain", "utf-8", 404, "Not found", null, new ByteArrayInputStream(new byte[0]));
        }
        // Only the packaged page, its files and the font from Home Assistant load.
        return new WebResourceResponse("text/plain", "utf-8", 403, "Blocked", null, new ByteArrayInputStream(new byte[0]));
    }

    @SuppressLint("SetJavaScriptEnabled")
    HudView(Context context, String page, String mode, HaFonts font) {
        super(context);
        this.mode = mode;
        setVisibility(INVISIBLE);
        web = new WebView(context);
        web.setBackgroundColor(Color.TRANSPARENT);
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
                return filter(request, font);
            }

            @Override public void onPageFinished(WebView view, String url) {
                loaded = true;
                if (state != null) send(state);
                sendLevel();
            }
        });
        web.addJavascriptInterface(new Bridge(), "lcarsHost");
        addView(web, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));
        web.loadUrl(Uri.fromFile(new File(page)).buildUpon()
            .appendQueryParameter("mode", mode)
            .build().toString());
    }

    /** Gives the view a size of its own, for the docked bar, whose overlay wraps its content. */
    void fixSize(int width, int height) {
        fixedWidth = width;
        fixedHeight = height;
        requestLayout();
    }

    @Override protected void onMeasure(int widthSpec, int heightSpec) {
        if (fixedWidth > 0 && fixedHeight > 0) {
            widthSpec = MeasureSpec.makeMeasureSpec(fixedWidth, MeasureSpec.EXACTLY);
            heightSpec = MeasureSpec.makeMeasureSpec(fixedHeight, MeasureSpec.EXACTLY);
        }
        super.onMeasure(widthSpec, heightSpec);
    }

    void onScrollArea(ScrollListener listener) {
        scrollListener = listener;
    }

    /**
     * A touch on the plugin's touch area over the reply, handed to the page as if it landed there, so the page scrolls
     * with the finger and flings as usual. Main thread.
     */
    void forwardTouch(MotionEvent event, View from) {
        int[] at = new int[2], page = new int[2];
        from.getLocationOnScreen(at);
        web.getLocationOnScreen(page);
        MotionEvent moved = MotionEvent.obtain(event);
        moved.offsetLocation(at[0] - page[0], at[1] - page[1]);
        web.dispatchTouchEvent(moved);
        moved.recycle();
    }

    String mode() {
        return mode;
    }

    /** New words or Appearance settings, as JSON. Any thread. */
    void update(String json) {
        post(() -> {
            state = json;
            if (!loaded) return;
            if (stateInFlight) stateWaiting = json;
            else send(json);
        });
    }

    /**
     * The turn's actions, as a JSON list, sent straight away rather than behind a waiting state: the page makes way for
     * Kiosk Satellite's panel from them. Any thread.
     */
    void actions(String json) {
        post(() -> {
            if (loaded) web.evaluateJavascript("window.lcars&&lcars.actions&&lcars.actions(" + json + ")", null);
        });
    }

    /** The frame for Kiosk Satellite's coming panel, ahead of the next state. Any thread. */
    void ahead(String kind) {
        String quoted = Json.write(kind == null ? "" : kind);
        post(() -> {
            if (loaded) web.evaluateJavascript("window.lcars&&lcars.ahead&&lcars.ahead(" + quoted + ")", null);
        });
    }

    /** The latest voice level. Any thread. Readings arrive 30 times a second, so they're coalesced. */
    void level(float value) {
        post(() -> {
            level = value;
            if (levelQueued) return;
            levelQueued = true;
            postOnAnimation(this::sendLevel);
        });
    }

    private void sendLevel() {
        levelQueued = false;
        if (!loaded) return;
        if (levelInFlight) {
            levelWaiting = true;
            return;
        }
        levelInFlight = true;
        web.evaluateJavascript(String.format(Locale.ROOT, "window.lcars&&lcars.level(%.3f)", level), done -> {
            levelInFlight = false;
            if (levelWaiting) {
                levelWaiting = false;
                sendLevel();
            }
        });
    }

    private void send(String json) {
        stateInFlight = true;
        web.evaluateJavascript("window.lcars&&lcars.update(" + json + ")", done -> {
            stateInFlight = false;
            if (stateWaiting != null) {
                String next = stateWaiting;
                stateWaiting = null;
                send(next);
            } else if (afterSync != null) {
                Runnable then = afterSync;
                afterSync = null;
                then.run();
            }
        });
    }

    private void whenSynced(Runnable then) {
        if (stateInFlight || stateWaiting != null) afterSync = then;
        else then.run();
    }

    /**
     * Brings the console on screen or takes it off: sliding up from the bottom edge and back down, or fading, over
     * the given milliseconds (0 at once). It comes on once the page has drawn itself and taken the latest state. Any
     * thread.
     */
    void present(boolean show, boolean slideIn, int ms) {
        post(() -> {
            wanted = show;
            slide = slideIn;
            duration = ms;
            if (!show) goOut();
            else if (ready) whenSynced(this::comeIn);
        });
    }

    /** How far down the console goes to be off the screen. */
    private float offScreen() {
        int[] at = new int[2];
        getLocationOnScreen(at);
        int top = at[1] - Math.round(getTranslationY());
        return Math.max(getHeight(), getResources().getDisplayMetrics().heightPixels - top);
    }

    private void comeIn() {
        if (!wanted) return;
        animate().cancel();
        boolean wasHidden = getVisibility() != VISIBLE;
        web.onResume();
        setVisibility(VISIBLE);
        if (duration <= 0 || !wasHidden && getTranslationY() == 0 && getAlpha() == 1) {
            setTranslationY(0);
            setAlpha(1);
            return;
        }
        ViewPropertyAnimator move = animate().setDuration(duration);
        if (slide) {
            setAlpha(1);
            if (wasHidden) setTranslationY(offScreen());
            move.translationY(0).setInterpolator(new DecelerateInterpolator());
        } else {
            setTranslationY(0);
            if (wasHidden) setAlpha(0);
            move.alpha(1);
        }
        move.start();
    }

    private void goOut() {
        animate().cancel();
        if (getVisibility() != VISIBLE) return;
        Runnable gone = () -> {
            if (wanted) return;
            setVisibility(INVISIBLE);
            setTranslationY(0);
            setAlpha(1);
            web.onPause();
        };
        if (duration <= 0) {
            gone.run();
            return;
        }
        ViewPropertyAnimator move = animate().setDuration(duration).withEndAction(gone);
        if (slide) move.translationY(offScreen()).setInterpolator(new AccelerateInterpolator());
        else move.alpha(0);
        move.start();
    }

    /** KS removed the overlay. Frees the WebView. Main thread. */
    void release() {
        loaded = false;
        wanted = false;
        afterSync = null;
        animate().cancel();
        scrollListener = null;
        removeAllViews();
        web.stopLoading();
        web.loadUrl("about:blank");
        web.destroy();
    }
}
