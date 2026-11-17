// SPDX-License-Identifier: Apache-2.0
package kiosk.lcars;

import android.content.Context;
import android.view.MotionEvent;
import android.view.View;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import me.jxl.kiosk.plugins.KioskPlugin;
import me.jxl.kiosk.plugins.KsTheme;
import me.jxl.kiosk.plugins.OverlayFactory;
import me.jxl.kiosk.plugins.OverlaySpec;
import me.jxl.kiosk.plugins.PluginHost;

/**
 * LCARS, a voice skin and a screensaver. Pick it in Voice Satellite > Appearance > Assistant 1 skin or Assistant 2
 * skin and it draws the turn as a starship computer console: elbows and bars framing what was said and the answer,
 * with bracket meters that follow the voice. Full screen it covers the kiosk; docked it is a slim LCARS bar at the
 * bottom that leaves the dashboard in view. Pick LCARS console as the screensaver and the same console shows the
 * time, the stardate and a sensor monitor or the weather. Either can be used without the other.
 */
public final class LcarsPlugin implements KioskPlugin {
    static final String KEY = "lcars";
    /**
     * The touch area laid over the reply while it has more than fits. The skin's overlay takes no touches, so a double
     * tap anywhere else still dismisses the turn; this one takes them over the reply alone and hands them to the page.
     */
    static final String SCROLL_KEY = "lcars_scroll";
    static final String PAGE = "hud/index.html";
    /** The turn's events, followed only while the skin is picked, so it costs nothing while another skin draws. */
    static final String[] TURN = {"voice.overlay", "voice.state", "voice.level", "voice.text", "voice.appearance"};
    /** The docked bar: its widest, its height at Text size 1 and its gap from the bottom edge, in dp. */
    static final int DOCK_WIDTH = 760, DOCK_HEIGHT = 132, DOCK_INSET = 24;

    private PluginHost host;
    /** Package-private for the tests. */
    final SkinState state = new SkinState();
    private int generation;
    /** What it draws: null, "full" or "docked". Guarded by this. */
    private String drawn;
    /** The look the overlay is built for, kept between turns, and the look of the last turn. Guarded by this. */
    private String built;
    private String lastLook = "full";
    /** The next overlay built replaces one on screen, so it shows at once. Guarded by this. */
    private boolean quietBuild;
    /** The actions last handed to the page on their own. Guarded by this. */
    private String toolsSent = "[]";
    /** The showing view. Set and cleared on the main thread, read anywhere. */
    private volatile HudView view;
    /** Where the touch area is, in dp ("x,y,w,h"), or empty while there is none. Guarded by this. */
    private String scrollShown = "";
    /** Whether the turn's events are subscribed. Guarded by this. */
    private boolean following;
    /** What the room was last looked up for (device name and Kiosk entity), or null. Guarded by this. */
    private String roomAsked;

    /**
     * The kiosk's area, by a Home Assistant template so the answer is just the name: the Kiosk entity's area if one is
     * set (an entity's own area, else its device's), else the area of the device with this kiosk's name.
     */
    static final String ROOM_TEMPLATE = "{% set a = area_name(entity) if entity else none %}"
        + "{% if not a and name %}{% set d = device_id(name) %}{% set a = area_name(d) if d else none %}{% endif %}"
        + "{{ a or '' }}";
    static final String ROOM_KEY = "room";
    /** The Home Assistant select for the alert level, and the screensaver's key and title in the mode picker. */
    static final String ALERT = "alert", SAVER_KEY = "console", SAVER_TITLE = "LCARS console";
    static final String[] ALERTS = {"Off", "Yellow alert", "Red alert", "Blue alert"};
    /** Screensaver rebuilds for readings and weather are spaced at least this far apart. */
    static final long SAVER_EVERY = 60 * 1000L;
    private long saverAt;
    private boolean saverQueued;
    private ScheduledExecutorService timer;
    /** The screensaver options last published, to skip republishing the same ones. Guarded by this. */
    private String saverPublished;
    /** The era entity followed, or empty. Guarded by this. */
    private String eraFollowed = "";
    /** Every Home Assistant entity followed (era, weather, sidebar readings), each subscribed once. Guarded by this. */
    private final Set<String> entitiesFollowed = new HashSet<>();
    /** Whether the light sensor is followed, for Dim below. Guarded by this. */
    private boolean lightFollowed;
    /** The weather entity followed for the screensaver, or empty, and when its forecast was last asked for. */
    private String weatherFollowed = "";
    private long forecastAsked;
    static final long FORECAST_EVERY = 30 * 60 * 1000L;
    /** The Room light sensor in Home Assistant, so Dim below can be chosen by looking at the readings. */
    static final String ROOM_LIGHT = "room_light";
    static final String HINT = "Pick LCARS in Voice Satellite > Appearance, or LCARS console as the screensaver";
    /** Draw picture frames early: follows Home Assistant's conversation log. Package-private for the tests. */
    ConversationWatch watcher = new ConversationWatch(new Watching(0));
    /** Draw picture frames early, from LLM Tool Call Helper's entity. Package-private for the tests. */
    HelperWatch helper = new HelperWatch(new Watching(0));
    /** The helper's entity while followed, or empty. Guarded by this. */
    private String helperFollowed = "";
    /** Where the turn was, to tell a new one, and the status line about the conversation log. Guarded by this. */
    private String phaseWas = "";
    private String watchNote = "";

    @Override
    public synchronized void start(PluginHost host, Map<String, Object> settings) {
        this.host = host;
        int current = ++generation;
        state.readSettings(settings);
        if (host.isHeadless()) return;
        try {
            host.subscribe("voice.skin");
        } catch (IllegalArgumentException | UnsupportedOperationException olderHost) {
            host.status("This Kiosk Satellite version has no voice skins", true);
            return;
        }
        watcher = new ConversationWatch(new Watching(current));
        helper = new HelperWatch(new Watching(current));
        helperFollowed = "";
        watchNote = "";
        phaseWas = "";
        showStatus();
        saverPublished = null;
        publishAlert();
        watch();
        roomAsked = null;
        readDevice(current);
        // Events win over this read: they are newer.
        host.executeCommand("getVoiceState", Collections.<String, Object>emptyMap(), (ok, data, error) -> {
            if (!ok || !(data instanceof Map)) return;
            synchronized (this) {
                if (current != generation) return;
                state.readState((Map<?, ?>) data);
                follow(false);
                update();
            }
        });
    }

    /** The alert select, with its confirmed choice. Kiosk Satellite versions without entities skip it. */
    private void publishAlert() {
        try {
            host.publishSelect(ALERT, "Alert", ALERTS, state.alert());
        } catch (UnsupportedOperationException | IllegalArgumentException | IllegalStateException unavailable) {
            host.log("Alert select unavailable: " + unavailable.getMessage());
        }
    }

    /**
     * The screensaver: the same page as the skin, opened in its screensaver look. It is only offered in Screensaver
     * mode, and nothing shows until the user picks it there, so the skin and the screensaver are each optional.
     * Rendering options are republished only when they change, since that rebuilds the page.
     */
    private void publishScreensaver() {
        publishScreensaver(true);
    }

    /**
     * A rebuild for a setting, the room or an alert happens at once. One for a sensor reading or the weather waits until
     * a minute after the last, so a busy sensor doesn't keep reloading the screensaver.
     */
    private void publishScreensaver(boolean now) {
        if (host == null) return;
        Map<String, Object> options = state.screensaverOptions();
        String signature = Json.write(options);
        if (signature.equals(saverPublished)) return;
        long wait = saverAt + SAVER_EVERY - System.currentTimeMillis();
        if (!now && wait > 0) {
            if (saverQueued) return;
            saverQueued = true;
            int current = generation;
            if (timer == null) timer = Executors.newSingleThreadScheduledExecutor(r -> {
                Thread thread = new Thread(r, "lcars-screensaver");
                thread.setDaemon(true);
                return thread;
            });
            timer.schedule(() -> {
                synchronized (this) {
                    saverQueued = false;
                    if (current == generation) publishScreensaver(true);
                }
            }, wait, TimeUnit.MILLISECONDS);
            return;
        }
        try {
            host.publishScreensaverAsset(SAVER_KEY, SAVER_TITLE, PAGE, options);
            saverPublished = signature;
            saverAt = System.currentTimeMillis();
        } catch (UnsupportedOperationException | IllegalArgumentException | IllegalStateException unavailable) {
            host.log("Screensaver unavailable: " + unavailable.getMessage());
        }
    }

    /** Pushes to the skin and the screensaver. */
    private void refresh() {
        push();
        publishScreensaver();
    }

    /** Pushes to the skin at once, and to the screensaver within the minute. */
    private void refreshSoon() {
        push();
        publishScreensaver(false);
    }

    /** The kiosk's name in Kiosk Satellite, for {device} and to find its room. */
    private void readDevice(int current) {
        try {
            host.executeCommand("getDeviceInfo", Collections.<String, Object>emptyMap(), (ok, data, error) -> {
                synchronized (this) {
                    if (current != generation || host == null) return;
                    if (ok && data instanceof Map && ((Map<?, ?>) data).get("name") instanceof String) {
                        state.device((String) ((Map<?, ?>) data).get("name"));
                        push();
                    }
                    // The screensaver is offered once its device name is known, so it isn't built twice.
                    publishScreensaver();
                    askRoom();
                }
            });
        } catch (UnsupportedOperationException olderHost) {
            publishScreensaver();
            askRoom();
        }
    }

    /** Asks Home Assistant for the room when the banner needs it and what to ask has changed. */
    private void askRoom() {
        if (host == null || !state.needsRoom()) return;
        String name = state.deviceName(), entity = state.roomEntity();
        String asked = name + "|" + entity;
        if (asked.equals(roomAsked)) return;
        roomAsked = asked;
        Map<String, Object> variables = new HashMap<>();
        variables.put("name", name);
        variables.put("entity", entity);
        Map<String, Object> message = new HashMap<>();
        message.put("type", "render_template");
        message.put("template", ROOM_TEMPLATE);
        message.put("variables", variables);
        int current = generation;
        try {
            host.haUnsubscribe(ROOM_KEY);
            host.haSubscribe(ROOM_KEY, message, (ok, data, error) -> {
                if (ok) return;
                synchronized (this) {
                    if (current != generation || host == null) return;
                    // No Home Assistant, or it refused: the banner falls back to the device name.
                    host.log("Room lookup: " + error);
                    roomAsked = null;
                }
            });
        } catch (UnsupportedOperationException | IllegalArgumentException | IllegalStateException unavailable) {
            host.log("Room lookup unavailable: " + unavailable.getMessage());
        }
    }

    /**
     * Follows the turn while the skin is picked and lets it go when another skin is, as the SDK's demo does. Picked,
     * it reads where the turn is, unless that was just read.
     */
    private void follow(boolean readState) {
        boolean want = state.selected();
        if (host == null || want == following) return;
        following = want;
        for (String event : TURN) {
            try {
                if (want) host.subscribe(event);
                else host.unsubscribe(event);
            } catch (IllegalArgumentException | UnsupportedOperationException olderHost) {
                // An event this Kiosk Satellite doesn't have, or no unsubscribe: the events are ignored then.
            }
        }
        watch();
        watchConversations();
        if (want) {
            // Built ahead, out of sight, so the first turn shows a page that's already loaded.
            build(drawn != null ? drawn : lastLook);
            read(generation, readState);
        } else if (built != null) {
            built = null;
            host.hideOverlay(KEY);
        }
    }

    /**
     * Follows what the settings ask for: the Home Assistant entities (era, weather and sidebar readings) and the light
     * sensor for Dim below. The skin and the screensaver both use them, so this runs whichever is picked.
     */
    private void watch() {
        if (host == null) return;
        // Home Assistant entities: the era, the weather and the sidebar readings, each subscribed once even when
        // two of them name the same entity. The subscription brings the current state first, then each change.
        String era = state.eraEntity(), weather = state.weatherEntity();
        Set<String> want = new HashSet<>(state.sidebarEntities());
        // LLM Tool Call Helper's entity, while the skin is picked and early frames come from it.
        helperFollowed = following && "helper".equals(state.frameSource()) ? state.toolCallEntity() : "";
        if (!helperFollowed.isEmpty()) want.add(helperFollowed);
        if (!era.isEmpty()) want.add(era);
        if (!weather.isEmpty()) want.add(weather);
        for (String entity : new ArrayList<>(entitiesFollowed)) {
            if (want.contains(entity)) continue;
            try {
                host.unsubscribe("ha.entity." + entity);
            } catch (IllegalArgumentException | UnsupportedOperationException ignored) {
                // Nothing to let go.
            }
            entitiesFollowed.remove(entity);
        }
        for (String entity : want) {
            if (entitiesFollowed.contains(entity)) continue;
            try {
                host.subscribe("ha.entity." + entity);
                entitiesFollowed.add(entity);
            } catch (IllegalArgumentException | UnsupportedOperationException refused) {
                host.log("Entity " + entity + ": " + refused.getMessage());
            }
        }
        if (!era.equals(eraFollowed)) {
            eraFollowed = era;
            state.eraState("");
        }
        if (!weather.equals(weatherFollowed)) {
            weatherFollowed = weather;
            state.clearWeather();
            forecastAsked = 0;
            askForecast();
        }
        state.keepReadings(want);
        // Dim in a dark room: the light sensor, for the skin and the screensaver alike.
        boolean light = state.dimNight();
        if (light != lightFollowed) {
            lightFollowed = light;
            try {
                if (light) {
                    host.subscribe("device.light");
                    int current = generation;
                    host.executeCommand("getLightLevel", Collections.<String, Object>emptyMap(), (ok, data, error) -> {
                        if (!ok || !(data instanceof Map)) return;
                        synchronized (this) {
                            if (current != generation || host == null) return;
                            Map<?, ?> level = (Map<?, ?>) data;
                            if (Boolean.FALSE.equals(level.get("present"))) {
                                host.log("No light sensor: Dim below can't tell when the room is dark.");
                            }
                            onLux(level.get("lux"));
                        }
                    });
                } else {
                    host.unsubscribe("device.light");
                    try {
                        host.removeSensor(ROOM_LIGHT);
                    } catch (UnsupportedOperationException | IllegalArgumentException | IllegalStateException ignored) {
                        // No entities on this Kiosk Satellite.
                    }
                }
            } catch (IllegalArgumentException | UnsupportedOperationException olderHost) {
                // No light readings here: the console stays at full brightness.
            }
        } else {
            // The threshold may have changed.
            boolean was = state.night();
            state.judge();
            if (was != state.night()) refresh();
        }
    }

    /** Reads the turn so far: where it is, the Appearance settings and the words. */
    private void read(int current, boolean readState) {
        // Events win over these reads: they are newer.
        if (readState) {
            host.executeCommand("getVoiceState", Collections.<String, Object>emptyMap(), (ok, data, error) -> {
                if (!ok || !(data instanceof Map)) return;
                synchronized (this) {
                    if (current != generation) return;
                    state.readState((Map<?, ?>) data);
                    update();
                }
            });
        }
        host.executeCommand("getVoiceAppearance", Collections.<String, Object>emptyMap(), (ok, data, error) -> {
            if (!ok || !(data instanceof Map)) return;
            synchronized (this) {
                if (current != generation) return;
                state.readAppearance((Map<?, ?>) data);
                push();
            }
        });
        host.executeCommand("getVoiceText", Collections.<String, Object>emptyMap(), (ok, data, error) -> {
            if (!ok || !(data instanceof Map)) return;
            synchronized (this) {
                if (current != generation) return;
                state.readWords((Map<?, ?>) data);
                push();
            }
        });
    }

    @Override
    public synchronized void configure(Map<String, Object> settings) {
        float dock = state.dockTextScale();
        String alert = state.alert();
        state.readSettings(settings);
        if (!alert.equals(state.alert())) publishAlert();
        askRoom();
        watch();
        watchConversations();
        publishScreensaver();
        if (dock != state.dockTextScale()) {
            // The docked bar's height follows its text size, so it is laid out again.
            rebuildDock();
        } else {
            push();
        }
    }

    @Override
    public void execute(String command, Map<String, Object> arguments) {}

    @Override
    public synchronized void onEvent(String event, Map<String, Object> payload) {
        if (host == null) return;
        if (("ks.ha.subscription." + ROOM_KEY).equals(event)) {
            onRoom(payload);
            return;
        }
        if (("ks.ha.subscription." + ConversationWatch.INDEX).equals(event)) {
            watcher.onIndex(payload, System.currentTimeMillis());
            return;
        }
        if (("ks.ha.subscription." + ConversationWatch.LOG).equals(event)) {
            watcher.onLog(payload, System.currentTimeMillis());
            return;
        }
        if (("select." + ALERT).equals(event)) {
            onAlert(payload);
            return;
        }
        if (event.startsWith("ks.ha.entity.")) {
            onEntity(event.substring("ks.ha.entity.".length()), payload);
            return;
        }
        if ("ks.device.light".equals(event)) {
            onLux(payload.get("lux"));
            return;
        }
        switch (state.onEvent(event, payload)) {
            case MODE:
                if ("ks.voice.skin".equals(event)) follow(true);
                update();
                break;
            case LEVEL:
                HudView current = view;
                if (current != null) current.level(state.level());
                break;
            case WORDS:
                heardTurn();
                // A new action may bring Kiosk Satellite's picture or weather panel: the page hears of it first, on a
                // path of its own, ahead of the words, so it makes way as soon as it can.
                String tools = state.toolsJson();
                HudView hud = view;
                if (!tools.equals(toolsSent) && hud != null && drawn != null) hud.actions(tools);
                toolsSent = tools;
                push();
                break;
            case APPEARANCE:
                // Text size changes the docked bar's height, so it is laid out again.
                rebuildDock();
                break;
            default:
                break;
        }
    }

    /** The conversation log is followed while the skin is picked and Draw picture frames early is on. */
    private void watchConversations() {
        if (host == null) return;
        watcher.want(following && "log".equals(state.frameSource()));
    }

    /** Tells the watcher where the turn is: a new one once the kiosk listens, and the words once they're heard. */
    private void heardTurn() {
        String phase = state.phase();
        if ("listening".equals(phase)) {
            if (!"listening".equals(phaseWas)) {
                watcher.newTurn();
                helper.newTurn();
            }
        } else if (!"listening".equals(phaseWas) || !phase.equals(phaseWas)) {
            String command = state.command();
            if (!command.isEmpty()) {
                long now = System.currentTimeMillis();
                watcher.heard(command, now);
                helper.heard(command, now);
            }
        }
        phaseWas = phase;
    }

    private void showStatus() {
        if (host == null) return;
        host.status(watchNote.isEmpty() ? HINT : HINT + "\n" + watchNote, false);
    }

    /** The watcher's requests, carried out while this plugin session lasts. Called under the plugin's lock. */
    private final class Watching implements ConversationWatch.Link, HelperWatch.Link {
        private final int session;

        Watching(int session) {
            this.session = session;
        }

        private boolean live() {
            return host != null && session == generation;
        }

        @Override public void subscribe(String key, Map<String, Object> message) {
            if (!live()) return;
            try {
                host.haUnsubscribe(key);
                host.haSubscribe(key, message, (ok, data, error) -> {
                    if (ok) return;
                    synchronized (LcarsPlugin.this) {
                        if (live()) watcher.refused(key, String.valueOf(error));
                    }
                });
            } catch (UnsupportedOperationException | IllegalArgumentException | IllegalStateException unavailable) {
                watcher.refused(key, String.valueOf(unavailable.getMessage()));
            }
        }

        @Override public void unsubscribe(String key) {
            if (!live()) return;
            try {
                host.haUnsubscribe(key);
            } catch (UnsupportedOperationException | IllegalArgumentException | IllegalStateException ignored) {
                // Nothing to let go.
            }
        }

        @Override public void ahead(String kind) {
            state.ahead(kind);
            if (!live()) return;
            HudView hud = view;
            if (hud != null && drawn != null) hud.ahead(kind);
            // Any state still waiting for the page is replaced by one that says so too.
            push();
        }

        @Override public void note(String line) {
            if (!live() || line.equals(watchNote)) return;
            watchNote = line;
            if (!line.isEmpty()) host.log(line);
            showStatus();
            // Whether panels are heard of ahead may have changed with it.
            push();
        }
    }

    /**
     * The daily forecast. Weather entities no longer carry it as an attribute, so it is asked for with the
     * weather.get_forecasts action, at most every 30 minutes, and only when the panel shows the forecast.
     */
    private void askForecast() {
        if (host == null || weatherFollowed.isEmpty() || !state.forecastWanted()) return;
        long now = System.currentTimeMillis();
        if (forecastAsked != 0 && now - forecastAsked < FORECAST_EVERY) return;
        forecastAsked = now;
        String entity = weatherFollowed;
        Map<String, Object> message = new HashMap<>();
        message.put("type", "call_service");
        message.put("domain", "weather");
        message.put("service", "get_forecasts");
        message.put("service_data", Collections.singletonMap("type", "daily"));
        message.put("target", Collections.singletonMap("entity_id", entity));
        message.put("return_response", true);
        int current = generation;
        try {
            host.haCall(message, (ok, data, error) -> {
                synchronized (this) {
                    if (current != generation || host == null || !entity.equals(weatherFollowed)) return;
                    if (!ok) {
                        // Some weather integrations have no daily forecast: the panel shows today alone.
                        host.log("Forecast: " + error);
                        return;
                    }
                    state.forecast(data, entity);
                    refreshSoon();
                }
            });
        } catch (UnsupportedOperationException | IllegalArgumentException | IllegalStateException unavailable) {
            host.log("Forecast unavailable: " + unavailable.getMessage());
        }
    }

    /** A light reading: kept, shown as Room light, and the console dimmed or brightened when dark changes. */
    private void onLux(Object lux) {
        boolean was = state.night();
        state.lux(lux);
        Double reading = state.luxReading();
        try {
            Map<String, Object> metadata = new HashMap<>();
            metadata.put("unit", "lx");
            metadata.put("deviceClass", "illuminance");
            metadata.put("stateClass", "measurement");
            metadata.put("accuracyDecimals", 0);
            host.publishSensor(ROOM_LIGHT, "Room light", metadata, reading);
        } catch (UnsupportedOperationException | IllegalArgumentException | IllegalStateException unavailable) {
            // No entities on this Kiosk Satellite: the dimming still works.
        }
        if (was != state.night()) refresh();
    }

    /** Home Assistant picked an alert: save it as the setting, then confirm the select. */
    private void onAlert(Map<String, Object> payload) {
        Object option = payload.get("option");
        if (!(option instanceof String) || !Arrays.asList(ALERTS).contains(option)) return;
        state.alert((String) option);
        try {
            host.updateSettings(Collections.<String, Object>singletonMap("alert", option));
        } catch (UnsupportedOperationException | IllegalArgumentException | IllegalStateException unsaved) {
            // Older Kiosk Satellite: it holds until the plugin restarts.
            host.log("Alert not saved: " + unsaved.getMessage());
        }
        publishAlert();
        refresh();
    }

    /** A followed entity changed: the era, the weather or a sidebar reading, or more than one of them. */
    private void onEntity(String entity, Map<String, Object> payload) {
        if (!entitiesFollowed.contains(entity)) return;
        if (entity.equals(helperFollowed)) {
            boolean was = helper.ready();
            helper.onState(payload, System.currentTimeMillis());
            if (helper.ready() != was) push();
            // Only the helper's entity: nothing else to do.
            if (!entity.equals(eraFollowed) && !entity.equals(weatherFollowed) && !state.sidebarEntities().contains(entity)) return;
        }
        boolean now = false;
        if (entity.equals(eraFollowed)) {
            state.eraState(payload.get("state"));
            now = true;
        }
        if (entity.equals(weatherFollowed)) {
            state.weatherNow(payload);
            askForecast();
        }
        state.reading(entity, payload);
        if (now) refresh();
        else refreshSoon();
    }

    /** A render of the room template: the area's name, or empty when it has none. */
    private void onRoom(Map<String, Object> payload) {
        Object type = payload.get("type");
        if ("event".equals(type) && payload.get("event") instanceof Map) {
            Object result = ((Map<?, ?>) payload.get("event")).get("result");
            state.room(result == null ? "" : String.valueOf(result));
            refresh();
        } else if ("ended".equals(type)) {
            roomAsked = null;
        }
    }

    /**
     * Shows the look KS wants while the skin is picked, and nothing otherwise. The overlay stays built between turns,
     * out of sight and taking no touches, and the view slides or fades itself in and out: built afresh for each turn,
     * a page shows only once it has loaded, after KS's own slide would be over.
     */
    private void update() {
        String want = state.drawn();
        if (want == null ? drawn == null : want.equals(drawn)) return;
        drawn = want;
        hideScroll();
        if (want != null) {
            lastLook = want;
            build(want);
        }
        push();
        HudView current = view;
        if (current != null && (want == null || want.equals(current.mode()))) current.present(want != null, slides(), moveTime());
    }

    /** The docked bar always slides; the full screen look slides unless Entrance says Fade. */
    private boolean slides() {
        return "docked".equals(drawn) || "docked".equals(built) || state.slideIn();
    }

    private int moveTime() {
        return "docked".equals(built) ? 250 : state.slideIn() ? 450 : 300;
    }

    /** Builds the overlay for a look, unless it's built already. It appears out of sight. */
    private void build(String look) {
        if (host == null || look.equals(built)) return;
        built = look;
        // The full screen look fills the screen; the docked one is an LCARS bar at the bottom, with touches reaching
        // the dashboard around and under it.
        OverlaySpec spec = "docked".equals(look) ? OverlaySpec.at(OverlaySpec.BOTTOM).inset(DOCK_INSET) : OverlaySpec.fullScreen();
        host.showOverlay(KEY, spec.onTop(true).touchable(false).closeOnBack(false), new Hud(look));
    }

    /** Builds the docked bar again, for a new height, showing it at once if it's on screen. */
    private void rebuildDock() {
        if (!"docked".equals(built)) {
            push();
            return;
        }
        built = null;
        quietBuild = true;
        build("docked");
    }

    /**
     * The page says where its reply is while it has more than fits, as shares of the overlay, which fills the kiosk
     * area. A touch area goes over it, so it can be scrolled.
     */
    void scrollArea(String area, float widthDp, float heightDp) {
        PluginHost current = host;
        int[] rect = scrollRect(area, widthDp, heightDp);
        if (current == null || rect == null || !"full".equals(drawn)) {
            hideScroll();
            return;
        }
        // A new overlay is slow to build on an Echo, so a few dp of drift as the answer settles keeps the one shown.
        if (near(rect, scrollShown)) return;
        String key = rect[0] + "," + rect[1] + "," + rect[2] + "," + rect[3];
        try {
            current.showOverlay(SCROLL_KEY, OverlaySpec.at(OverlaySpec.TOP_LEFT).size(rect[2], rect[3]).offset(rect[0], rect[1])
                .onTop(true).closeOnBack(false), new ScrollFactory());
            scrollShown = key;
        } catch (LinkageError olderHost) {
            // No offsets on this Kiosk Satellite: the reply follows the answer but can't be scrolled by hand.
        }
    }

    /** The touch area in dp, x, y, width and height, from the page's shares, or null for none. */
    static int[] scrollRect(String area, float widthDp, float heightDp) {
        if (area == null || area.isEmpty() || widthDp <= 0 || heightDp <= 0) return null;
        String[] parts = area.split(",");
        if (parts.length != 4) return null;
        try {
            float l = Float.parseFloat(parts[0]), t = Float.parseFloat(parts[1]), r = Float.parseFloat(parts[2]), b = Float.parseFloat(parts[3]);
            int x = Math.max(0, Math.round(l * widthDp)), y = Math.max(0, Math.round(t * heightDp));
            int w = Math.round(Math.min(1, r) * widthDp) - x, h = Math.round(Math.min(1, b) * heightDp) - y;
            return w < 24 || h < 24 ? null : new int[] {x, y, w, h};
        } catch (NumberFormatException bad) {
            return null;
        }
    }

    static boolean near(int[] rect, String shown) {
        String[] was = shown.split(",");
        if (was.length != 4) return false;
        for (int i = 0; i < 4; i++) if (Math.abs(Integer.parseInt(was[i]) - rect[i]) > 12) return false;
        return true;
    }

    private void hideScroll() {
        PluginHost current = host;
        if (scrollShown.isEmpty() || current == null) return;
        scrollShown = "";
        current.hideOverlay(SCROLL_KEY);
    }

    private void push() {
        String source = state.frameSource();
        state.early(following && ("helper".equals(source) ? helper.ready() : "log".equals(source) && watcher.on()));
        HudView current = view;
        if (current != null) current.update(state.json());
    }

    @Override
    public synchronized void stop() {
        if (host != null && (built != null || drawn != null)) {
            try {
                host.hideOverlay(KEY);
                if (!scrollShown.isEmpty()) host.hideOverlay(SCROLL_KEY);
            } catch (RuntimeException ignored) {
                // KS removes a stopped plugin's overlays itself.
            }
        }
        scrollShown = "";
        host = null;
        following = false;
        roomAsked = null;
        eraFollowed = "";
        entitiesFollowed.clear();
        saverQueued = false;
        saverAt = 0;
        if (timer != null) {
            timer.shutdownNow();
            timer = null;
        }
        lightFollowed = false;
        weatherFollowed = "";
        forecastAsked = 0;
        saverPublished = null;
        generation++;
        drawn = null;
        built = null;
        quietBuild = false;
        state.reset();
    }

    /** Builds the HUD for one look. KS may build it again, for example after a UI scale change. */
    private final class Hud implements OverlayFactory {
        private final String mode;

        Hud(String mode) { this.mode = mode; }

        @Override public View create(Context context, KsTheme theme) {
            PluginHost current = host;
            String page = current == null ? null : current.assetPath(PAGE);
            HudView hud = new HudView(context, page, mode);
            if ("docked".equals(mode)) {
                int screen = context.getResources().getDisplayMetrics().widthPixels;
                int width = Math.min(theme.px(DOCK_WIDTH), screen - theme.px(DOCK_INSET * 2));
                int height = theme.px(DOCK_HEIGHT * Math.max(1, state.textScale() * state.dockTextScale()));
                hud.fixSize(width, height);
            } else {
                hud.onScrollArea((from, area) -> {
                    if (from != view) return;
                    float density = from.getResources().getDisplayMetrics().density;
                    synchronized (LcarsPlugin.this) {
                        scrollArea(area, from.getWidth() / density, from.getHeight() / density);
                    }
                });
            }
            hud.update(state.json());
            hud.level(state.level());
            synchronized (LcarsPlugin.this) {
                // Built while its look is on screen: it comes in as soon as the page is ready, at once if it replaces one
                // already showing.
                if (mode.equals(drawn)) hud.present(true, slides(), quietBuild ? 0 : moveTime());
                quietBuild = false;
            }
            view = hud;
            return hud;
        }

        @Override public void onDestroy(View destroyed) {
            if (view == destroyed) view = null;
            ((HudView) destroyed).release();
        }
    }

    /** The touch area over the reply: clear, handing each touch to the page under it. */
    private final class ScrollFactory implements OverlayFactory {
        @Override public View create(Context context, KsTheme theme) {
            return new View(context) {
                @Override public boolean onTouchEvent(MotionEvent event) {
                    try {
                        HudView hud = view;
                        if (hud != null) hud.forwardTouch(event, this);
                    } catch (RuntimeException ignored) {
                        // A touch that can't be handed on is dropped, never a crash.
                    }
                    return true;
                }
            };
        }
    }
}
