// SPDX-License-Identifier: Apache-2.0
package kiosk.lcars;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import me.jxl.kiosk.plugins.OverlayFactory;
import me.jxl.kiosk.plugins.OverlaySpec;
import me.jxl.kiosk.plugins.PluginHost;

/** Exercises when the skin shows and what it tells the page, without Android views. */
public final class LcarsTest {
    static Map<String, Object> map(Object... pairs) {
        Map<String, Object> out = new HashMap<>();
        for (int i = 0; i < pairs.length; i += 2) out.put((String) pairs[i], pairs[i + 1]);
        return out;
    }

    static class Host implements PluginHost {
        final List<String> calls = Collections.synchronizedList(new ArrayList<>());
        final Map<String, Object> voiceState = map("skinSelected", true, "overlay", "hidden");
        public void showWindow(String title, String message, String button) {}
        public void hideWindow() {}
        public void log(String message) {}
        public void status(String message, boolean error) {}
        public void subscribe(String event) { calls.add("subscribe " + event); }
        public void executeCommand(String command, Map<String, Object> arguments, CommandCallback callback) {
            calls.add("read " + command);
            if ("getVoiceState".equals(command)) callback.onResult(true, voiceState, null);
            else if ("getDeviceInfo".equals(command)) callback.onResult(true, map("name", "Kitchen Kiosk"), null);
            else callback.onResult(true, Collections.emptyMap(), null);
        }
        final List<OverlaySpec> specs = new ArrayList<>();
        public void haCall(Map<String, Object> message, CommandCallback callback) {
            calls.add("ha-call " + message.get("domain") + "." + message.get("service"));
        }
        public void showOverlay(String key, OverlaySpec spec, OverlayFactory factory) {
            specs.add(spec);
            calls.add("show " + key + (spec.width() == OverlaySpec.FILL ? " full" : " " + spec.anchor()));
        }
        public void hideOverlay(String key) { calls.add("hide " + key); }
        public void unsubscribe(String event) { calls.add("unsubscribe " + event); }
        final List<Map<String, Object>> templates = new ArrayList<>();
        public void haSubscribe(String key, Map<String, Object> message, CommandCallback callback) {
            calls.add("ha " + key);
            templates.add(message);
            callback.onResult(true, null, null);
        }
        public void haUnsubscribe(String key) { calls.add("ha-off " + key); }
        final List<Map<String, Object>> savers = new ArrayList<>();
        public void publishSwitch(String key, String name, boolean on) { calls.add("switch " + key + " " + on); }
        public void publishSelect(String key, String name, String[] options, String state) { calls.add("select " + key + " " + state); }
        public void publishScreensaverAsset(String key, String title, String entry, Map<String, Object> data) {
            calls.add("saver " + key + " " + entry);
            savers.add(data);
        }
        public void updateSettings(Map<String, Object> values) { calls.add("save " + values); }
        public void publishSensor(String key, String name, Map<String, Object> metadata, Double state) { calls.add("sensor " + key + " " + state); }
    }

    public static void main(String[] args) throws Exception {
        // The state alone.
        SkinState state = new SkinState();
        assert state.drawn() == null;
        state.onEvent("ks.voice.overlay", map("overlay", "full"));
        assert state.drawn() == null : "Not picked yet";
        assert state.onEvent("ks.voice.skin", map("selected", true)) == SkinState.Change.MODE;
        assert "full".equals(state.drawn());
        state.onEvent("ks.voice.overlay", map("overlay", "docked"));
        assert "docked".equals(state.drawn());
        state.onEvent("ks.voice.overlay", map("overlay", "bogus"));
        assert state.drawn() == null;
        state.onEvent("ks.voice.overlay", map("overlay", "hidden"));
        // A read never undoes an event: the skin stays picked, and the overlay was only hidden.
        state.readState(map("skinSelected", false, "overlay", "full"));
        assert "full".equals(state.drawn()) : "Overlay from the read, selection from the event";

        assert state.onEvent("ks.voice.level", map("level", 1.7)) == SkinState.Change.LEVEL;
        assert state.level() == 1f;
        assert "listening".equals(state.phase());
        state.onEvent("ks.voice.text", map("command", "What time is it?", "answer", "", "tools", Arrays.asList("Got the time"), "streaming", false));
        assert "thinking".equals(state.phase());
        state.onEvent("ks.voice.text", map("command", "What time is it?", "answer", "It's <noon>", "streaming", true));
        assert "answering".equals(state.phase());
        String json = state.json();
        assert json.contains("\"settings\":{}") : json;
        Map<String, Object> picked = new HashMap<>();
        picked.put("banner", " USS ENTERPRISE ");
        picked.put("era", "Voyager");
        picked.put("textSizes", Arrays.asList(map("part", "Docked bar", "step", "Larger")));
        picked.put("frameRate", "20 fps");
        SkinState custom = new SkinState();
        custom.readSettings(picked);
        Map<?, ?> chosen = (Map<?, ?>) ((Map<?, ?>) JsonReader.parse(custom.json())).get("settings");
        assert "USS ENTERPRISE".equals(chosen.get("banner")) && "Voyager".equals(chosen.get("era")) && "20 fps".equals(chosen.get("frameRate")) : chosen;
        assert custom.dockTextScale() == 1.5f && new SkinState().dockTextScale() == 1f;
        assert json.contains("\"answer\":\"It's \\u003cnoon\\u003e\"") || json.contains("\"answer\":\"It's \\u003Cnoon\\u003E\"") : json;
        assert json.contains("\"streaming\":true") && json.contains("\"tools\":[]") && json.contains("\"background\":null") : json;
        assert ((Map<?, ?>) JsonReader.parse(json)).get("command").equals("What time is it?");

        // Appearance: Reactive off silences the level, settings are clamped, reads don't undo events.
        state.onEvent("ks.voice.appearance", map("theme", "dark", "background", 0.5, "textScale", 9, "reactive", false));
        assert state.level() == 0f && state.textScale() == 2f;
        state.readAppearance(map("textScale", 1));
        assert state.textScale() == 2f;
        assert ((Map<?, ?>) JsonReader.parse(state.json())).get("background").equals(0.5);
        state.onEvent("ks.voice.text", map("announcement", true));
        assert "answering".equals(state.phase());
        // With the voice state, the clips wait for the answer to play.
        state.onEvent("ks.voice.text", map("command", "Play some Bowie", "answer", "Playing Starman", "streaming", false));
        state.onEvent("ks.voice.state", map("state", "processing"));
        assert "thinking".equals(state.phase()) : "Answer text alone doesn't start the clips";
        state.onEvent("ks.voice.state", map("state", "responding"));
        assert "answering".equals(state.phase());
        state.onEvent("ks.voice.state", map("state", "idle"));
        assert "done".equals(state.phase()) : "The answer stays on screen, still";
        state.onEvent("ks.voice.text", map());
        assert "listening".equals(state.phase()) : "No turn: the still, so the clip never starts early";
        state.readState(map("state", "responding"));
        assert "listening".equals(state.phase()) : "An event beats the read";
        state.lux(2);
        state.room("Bridge");
        assert state.night() : "Dark below the default 8 lx";
        state.reset();
        assert state.drawn() == null && "listening".equals(state.phase()) && state.level() == 0f;
        assert !state.night() && state.screensaverOptions().get("foundRoom").equals("") : "Stopped: nothing read before is kept";

        // The plugin shows, switches and hides the overlay as KS asks.
        Host host = new Host();
        // Not picked: only the skin choice is followed, and nothing else is read.
        Host idle = new Host();
        idle.voiceState.put("skinSelected", false);
        new LcarsPlugin().start(idle, Collections.<String, Object>emptyMap());
        assert idle.calls.get(0).equals("subscribe voice.skin") && idle.calls.contains("read getVoiceState") : idle.calls;
        for (String event : LcarsPlugin.TURN) assert !idle.calls.contains("subscribe " + event) : "Not picked: the turn isn't followed " + idle.calls;
        assert idle.calls.stream().filter(c -> c.startsWith("saver ")).count() == 1 : "The screensaver is built once " + idle.calls;

        LcarsPlugin plugin = new LcarsPlugin();
        plugin.start(host, Collections.<String, Object>emptyMap());
        assert host.calls.get(0).equals("subscribe voice.skin") : "The skin choice first, alone: " + host.calls;
        for (String event : LcarsPlugin.TURN) assert host.calls.contains("subscribe " + event) : "Picked, so it follows the turn: " + host.calls;
        assert host.calls.contains("read getVoiceState") && host.calls.contains("read getVoiceText") && host.calls.contains("read getVoiceAppearance");
        assert host.calls.stream().filter(c -> c.equals("read getVoiceState")).count() == 1 : "Where the turn is, read once at start " + host.calls;
        assert host.calls.stream().filter(c -> c.startsWith("show lcars")).count() == 1 && host.calls.contains("show lcars full")
            : "Picked: the full screen look is built ahead, out of sight " + host.calls;
        int shown = host.calls.size();
        plugin.onEvent("ks.voice.overlay", map("overlay", "full"));
        plugin.onEvent("ks.voice.level", map("level", 0.4));
        plugin.onEvent("ks.voice.text", map("command", "Hi"));
        plugin.onEvent("ks.voice.overlay", map("overlay", "hidden"));
        plugin.onEvent("ks.voice.overlay", map("overlay", "full"));
        assert host.calls.size() == shown : "Turns come and go on the overlay built ahead: no new one, none hidden " + host.calls;
        assert Boolean.TRUE.equals(((java.util.Map<?, ?>) JsonReader.parse(plugin.state.json())).get("visible")) : "The page knows it's on screen";
        plugin.onEvent("ks.voice.overlay", map("overlay", "docked"));
        assert host.calls.get(host.calls.size() - 1).equals("show lcars bottom") : host.calls;
        // Text size lays the docked bar out again.
        plugin.onEvent("ks.voice.appearance", map("textScale", 1.5));
        assert host.calls.get(host.calls.size() - 1).equals("show lcars bottom") && host.calls.size() == shown + 2 : host.calls;
        plugin.onEvent("ks.voice.overlay", map("overlay", "hidden"));
        assert host.calls.size() == shown + 2 && Boolean.FALSE.equals(((java.util.Map<?, ?>) JsonReader.parse(plugin.state.json())).get("visible")) : "Hidden, but kept built";
        plugin.onEvent("ks.voice.skin", map("selected", false));
        assert host.calls.get(host.calls.size() - 1).equals("hide lcars") : "Another skin picked: the overlay goes " + host.calls;
        assert host.calls.contains("unsubscribe voice.level") : "Another skin draws: the turn is let go " + host.calls;
        int before = host.calls.size();
        plugin.onEvent("ks.voice.skin", map("selected", true));
        List<String> after = host.calls.subList(before, host.calls.size());
        assert after.contains("subscribe voice.level") && after.contains("show lcars bottom") : "Picked again: follows and shows " + after;
        plugin.stop();
        assert host.calls.get(host.calls.size() - 1).equals("hide lcars");
        int stopped = host.calls.size();
        plugin.onEvent("ks.voice.overlay", map("overlay", "full"));
        assert host.calls.size() == stopped : "Stopped plugins ignore events";
        // The banner's room: only asked for when the banner shows it, by the kiosk's name or Kiosk entity.
        SkinState banner = new SkinState();
        assert !banner.needsRoom() : "Custom text without {room}";
        banner.readSettings(map("bannerSource", "Custom text", "banner", "DECK 5 {room}"));
        assert banner.needsRoom();
        banner.readSettings(map("bannerSource", "Room", "room", "Ready room"));
        assert !banner.needsRoom() : "Typed in by hand";
        banner.readSettings(map("bannerSource", "Device name"));
        assert !banner.needsRoom();

        Host roomHost = new Host();
        LcarsPlugin roomPlugin = new LcarsPlugin();
        roomPlugin.start(roomHost, map("bannerSource", "Room"));
        assert roomHost.calls.contains("ha room") : roomHost.calls;
        Map<String, Object> asked = null;
        for (Map<String, Object> m : roomHost.templates) if ("render_template".equals(m.get("type"))) asked = m;
        assert "render_template".equals(asked.get("type")) && ((Map<?, ?>) asked.get("variables")).get("name").equals("Kitchen Kiosk") : asked;
        int subs = roomHost.templates.size();
        roomPlugin.configure(map("bannerSource", "Room", "banner", "LCARS ACCESS 47"));
        assert roomHost.templates.size() == subs : "Same question, not asked again";
        roomPlugin.configure(map("bannerSource", "Room", "roomEntity", "sensor.kitchen_kiosk_battery"));
        assert roomHost.templates.size() == subs + 1 && ((Map<?, ?>) roomHost.templates.get(subs).get("variables")).get("entity").equals("sensor.kitchen_kiosk_battery");
        roomPlugin.onEvent("ks.ha.subscription.room", map("type", "event", "event", map("result", "Kitchen")));
        Map<?, ?> page = (Map<?, ?>) JsonReader.parse(roomPlugin.state.json());
        assert "Kitchen".equals(page.get("room")) && "Kitchen Kiosk".equals(page.get("device")) : page;
        Host plain = new Host();
        new LcarsPlugin().start(plain, map("bannerSource", "Custom text", "banner", "LCARS ACCESS 47"));
        assert !plain.calls.contains("ha room") : "No room in the banner, no Home Assistant";

        // Dim in a dark room: dark below the threshold, light again only well above it.
        SkinState room = new SkinState();
        room.readSettings(map("dimNight", true, "dimBelow", 10));
        assert !room.night() : "No reading yet";
        room.lux(25.0);
        assert !room.night();
        room.lux(9.0);
        assert room.night() : "Below 10 lx";
        room.lux(14.0);
        assert room.night() : "Not yet light: under 15 lx, half as bright again";
        room.lux(16.0);
        assert !room.night() : "Light again";
        room.lux(9.0);
        room.readSettings(map("dimBelow", 0));
        assert !room.night() : "Toggle off";
        room.readSettings(map("dimNight", true, "dimBelow", 5));
        room.judge();
        assert !room.night() : "9 lx isn't dark below 5";

        // The era entity and Night mode are followed only while picked, and only when the settings ask.
        Host eraHost = new Host();
        LcarsPlugin eraPlugin = new LcarsPlugin();
        eraPlugin.start(eraHost, map("era", "Follow Home Assistant", "eraEntity", "input_select.lcars_era", "dimNight", true));
        assert eraHost.calls.contains("subscribe ha.entity.input_select.lcars_era") && eraHost.calls.contains("subscribe device.light") : eraHost.calls;
        eraHost.calls.clear();
        eraPlugin.onEvent("ks.device.light", map("lux", 2.0));
        assert eraHost.calls.contains("sensor room_light 2.0") : "Room light reading " + eraHost.calls;
        assert Boolean.TRUE.equals(((Map<?, ?>) JsonReader.parse(eraPlugin.state.json())).get("night"));
        assert Boolean.TRUE.equals(eraHost.savers.get(eraHost.savers.size() - 1).get("night")) : "The screensaver dims too";
        eraPlugin.onEvent("ks.ha.entity.input_select.lcars_era", map("state", "Lower Decks"));
        assert "Lower Decks".equals(((Map<?, ?>) JsonReader.parse(eraPlugin.state.json())).get("eraState"));
        eraPlugin.configure(map("era", "Picard", "dimBelow", 0));
        assert eraHost.calls.contains("unsubscribe ha.entity.input_select.lcars_era") && eraHost.calls.contains("unsubscribe device.light") : eraHost.calls;
        assert Boolean.FALSE.equals(((Map<?, ?>) JsonReader.parse(eraPlugin.state.json())).get("night")) : "Toggled off: full brightness";
        Host notPicked = new Host();
        notPicked.voiceState.put("skinSelected", false);
        new LcarsPlugin().start(notPicked, map("era", "Follow Home Assistant", "eraEntity", "input_select.lcars_era"));
        assert notPicked.calls.contains("subscribe device.light") : "The screensaver dims without the skin " + notPicked.calls;

        // Alerts: a select in Home Assistant, saved as the setting, shown on the skin and the screensaver.
        Host alertHost = new Host();
        alertHost.voiceState.put("skinSelected", false);
        LcarsPlugin alertPlugin = new LcarsPlugin();
        alertPlugin.start(alertHost, map("bannerSource", "Custom text"));
        assert alertHost.calls.contains("select alert Off") : alertHost.calls;
        assert alertHost.calls.contains("saver console hud/index.html") : "The screensaver is offered even with no skin picked: " + alertHost.calls;
        assert "screensaver".equals(alertHost.savers.get(0).get("mode"));
        int published = alertHost.savers.size();
        alertPlugin.configure(map("bannerSource", "Custom text"));
        assert alertHost.savers.size() == published : "Same options, not rebuilt";
        alertPlugin.onEvent("select.alert", map("option", "Yellow alert"));
        assert alertHost.calls.contains("save {alert=Yellow alert}") && alertHost.calls.contains("select alert Yellow alert") : alertHost.calls;
        assert "Yellow alert".equals(alertHost.savers.get(alertHost.savers.size() - 1).get("alert")) : "The screensaver goes to alert at once";
        alertPlugin.onEvent("select.alert", map("option", "Purple alert"));
        assert !alertHost.calls.contains("select alert Purple alert") : "Only the four levels";
        alertPlugin.configure(map("alert", "Red alert"));
        assert alertHost.calls.contains("select alert Red alert") : "A change in the plugin settings reaches Home Assistant";

        // Sidebar readings: blocks keep their defaults unless a row changes them, and an entity shared with the
        // weather panel is subscribed once.
        Host sideHost = new Host();
        sideHost.voiceState.put("skinSelected", false);
        LcarsPlugin sidePlugin = new LcarsPlugin();
        sidePlugin.start(sideHost, map("screensaverPanel", "Weather", "weatherEntity", "weather.home", "dimBelow", 0,
            "sidebar", Arrays.asList(map("block", "4 Code", "entity", "sensor.solar_power", "label", "Warp core"),
                map("block", "7 Bottom", "entity", "", "label", "Deck 5"),
                map("block", "1 Top", "entity", "weather.home", "label", "Outside"))));
        assert sideHost.calls.stream().filter(c -> c.equals("subscribe ha.entity.weather.home")).count() == 1 : sideHost.calls;
        assert sideHost.calls.contains("subscribe ha.entity.sensor.solar_power");
        Map<?, ?> blocks = (Map<?, ?>) ((Map<?, ?>) JsonReader.parse(sidePlugin.state.json())).get("sidebar");
        assert "Warp core --".equals(blocks.get("sb4")) && "Deck 5".equals(blocks.get("sb7")) && !blocks.containsKey("sb2") : blocks;
        sidePlugin.onEvent("ks.ha.entity.sensor.solar_power", map("state", "3.2456", "attributes", map("unit_of_measurement", "kW")));
        sidePlugin.onEvent("ks.ha.entity.weather.home", map("state", "sunny", "attributes", map("temperature", 70.0)));
        blocks = (Map<?, ?>) ((Map<?, ?>) JsonReader.parse(sidePlugin.state.json())).get("sidebar");
        assert "Warp core 3.2 kW".equals(blocks.get("sb4")) && "Outside sunny".equals(blocks.get("sb1")) : blocks;
        assert "sunny".equals(sidePlugin.state.screensaverOptions().get("wCond")) : "The weather still gets it";
        int rebuilds = sideHost.savers.size();
        assert rebuilds > 0 : "Without native screensavers: the packaged one";
        sidePlugin.onEvent("ks.ha.entity.sensor.solar_power", map("state", "3.9", "attributes", map("unit_of_measurement", "kW")));
        assert sideHost.savers.size() == rebuilds : "A busy sensor waits a minute before the screensaver is rebuilt";
        sidePlugin.configure(map("dimBelow", 0));
        assert sideHost.calls.contains("unsubscribe ha.entity.sensor.solar_power") && sideHost.calls.contains("unsubscribe ha.entity.weather.home") : sideHost.calls;
        sidePlugin.stop();

        // The era entity is followed for the screensaver even when the skin isn't picked.
        Host saverOnly = new Host();
        saverOnly.voiceState.put("skinSelected", false);
        new LcarsPlugin().start(saverOnly, map("era", "Follow Home Assistant", "eraEntity", "input_select.lcars_era"));
        assert saverOnly.calls.contains("subscribe ha.entity.input_select.lcars_era") : saverOnly.calls;

        // Renamed labels: a list of rows, read by the page as one key each.
        SkinState named = new SkinState();
        named.readSettings(map("labels", Arrays.asList(map("which", "Listening", "text", " Awaiting command "),
            map("which", "Weather caption", "text", "Atmospheric conditions"), map("which", "Input tag", "text", ""))));
        Map<?, ?> namedSet = (Map<?, ?>) ((Map<?, ?>) JsonReader.parse(named.json())).get("settings");
        assert "Awaiting command".equals(namedSet.get("labelListening")) && "Atmospheric conditions".equals(namedSet.get("weatherCaption")) : namedSet;
        assert !namedSet.containsKey("labelInput") && !namedSet.containsKey("labels") : "Empty rows keep the default " + namedSet;

        // Text sizes: a list of rows, each read by the page as the key of its part, as its step's percentage. A later row
        // for a part wins; an unknown part or step, or a number left from a version before steps, is skipped.
        SkinState sized = new SkinState();
        sized.readSettings(map("textSizes", Arrays.asList(map("part", "Assistant: Docked bar", "step", "Smallest"),
            map("part", "Screensaver clock", "step", "Largest"), map("part", "Docked bar", "step", "Larger"),
            map("part", "Nothing", "step", "Larger"), map("part", "Banner", "step", "Huge"), map("part", "Answer", "size", 150),
            map("part", "Both: Status word (bottom right)", "step", "Smaller"), map("part", "Sidebar and buttons", "step", "Larger"))));
        Map<?, ?> sizedSet = (Map<?, ?>) ((Map<?, ?>) JsonReader.parse(sized.json())).get("settings");
        assert Double.valueOf(150).equals(Double.valueOf(String.valueOf(sizedSet.get("textDocked"))))
            && Double.valueOf(200).equals(Double.valueOf(String.valueOf(sizedSet.get("textClock"))))
            && Double.valueOf(75).equals(Double.valueOf(String.valueOf(sizedSet.get("textStatus"))))
            && Double.valueOf(150).equals(Double.valueOf(String.valueOf(sizedSet.get("textLabels")))) : "A part's name from before still works " + sizedSet;
        assert !sizedSet.containsKey("textSizes") && !sizedSet.containsKey("textAnswer") && !sizedSet.containsKey("textBanner")
            : "Parts without a usable row stay out " + sizedSet;
        assert Math.abs(sized.dockTextScale() - 1.5f) < 0.001f : sized.dockTextScale();
        assert Integer.valueOf(200).equals(sized.screensaverOptions().get("textClock")) : "The screensaver gets it too";
        // The manifest's parts are exactly the ones the plugin knows.
        Map<?, ?> manifest = (Map<?, ?>) JsonReader.parse(new String(java.nio.file.Files.readAllBytes(
            java.nio.file.Paths.get("kiosk-satellite-plugin.json")), java.nio.charset.StandardCharsets.UTF_8));
        Object parts = null;
        for (Object setting : (List<?>) manifest.get("settings"))
            if ("textSizes".equals(((Map<?, ?>) setting).get("key"))) parts = ((Map<?, ?>) ((List<?>) ((Map<?, ?>) setting).get("fields")).get(0)).get("options");
        assert new ArrayList<>(SkinState.TEXT_KEYS.keySet()).equals(parts) : parts;
        Object steps = null;
        for (Object setting : (List<?>) manifest.get("settings"))
            if ("textSizes".equals(((Map<?, ?>) setting).get("key"))) steps = ((Map<?, ?>) ((List<?>) ((Map<?, ?>) setting).get("fields")).get(1)).get("options");
        assert new ArrayList<>(SkinState.TEXT_STEPS.keySet()).equals(steps) : steps;
        for (Map.Entry<String, String> oldName : SkinState.TEXT_KEYS_BEFORE.entrySet())
            assert !SkinState.TEXT_KEYS.containsKey(oldName.getKey()) && SkinState.TEXT_KEYS.containsValue(oldName.getValue()) : oldName;
        // Kiosk Satellite's own limits on every setting and list field (PluginManifest.kt), which the official check
        // doesn't test: a longer one stops the plugin installing.
        List<Object> fields = new ArrayList<>((List<?>) manifest.get("settings"));
        while (!fields.isEmpty()) {
            Map<?, ?> field = (Map<?, ?>) fields.remove(0);
            Object description = field.get("description"), title = field.get("title");
            assert description == null || ((String) description).length() <= 400 : field.get("key") + " description is over 400 characters";
            assert title == null || ((String) title).length() <= 80 : field.get("key") + " title is over 80 characters";
            if (field.get("fields") instanceof List) fields.addAll((List<?>) field.get("fields"));
        }

        // Weather for the screensaver: the entity's state and attributes, then the forecast, as flat options.
        Host wxHost = new Host();
        wxHost.voiceState.put("skinSelected", false);
        LcarsPlugin wxPlugin = new LcarsPlugin();
        wxPlugin.start(wxHost, map("screensaverPanel", "Weather", "weatherEntity", "weather.home", "dimBelow", 0));
        assert wxHost.calls.contains("subscribe ha.entity.weather.home") && wxHost.calls.contains("ha-call weather.get_forecasts") : wxHost.calls;
        wxPlugin.onEvent("ks.ha.entity.weather.home", map("state", "partlycloudy", "attributes",
            map("temperature", 77.6, "temperature_unit", "°F", "humidity", 29, "wind_speed", 9.4, "wind_bearing", 225.0, "friendly_name", "Home")));
        // Weather waits up to a minute before rebuilding the screensaver; the options already have it.
        Map<String, Object> wx = wxPlugin.state.screensaverOptions();
        assert "partlycloudy".equals(wx.get("wCond")) && Double.valueOf(78).equals(wx.get("wTemp")) && "°F".equals(wx.get("wTempUnit")) : wx;
        wxPlugin.state.forecast(map("response", map("weather.home", map("forecast", Arrays.asList(
            map("datetime", "2026-11-10T12:00:00+00:00", "condition", "rainy", "temperature", 70.2, "templow", 55.0))))), "weather.home");
        Map<?, ?> withForecast = wxPlugin.state.screensaverOptions();
        assert "rainy".equals(withForecast.get("f0Cond")) && Double.valueOf(70).equals(withForecast.get("f0Hi")) && "partlycloudy".equals(withForecast.get("wCond")) : withForecast;
        for (Object value : withForecast.values()) assert value == null || value instanceof String || value instanceof Number || value instanceof Boolean : "Options must be flat: " + value;
        wxPlugin.configure(map("screensaverPanel", "Sensor monitor", "dimBelow", 0));
        assert wxHost.calls.contains("unsubscribe ha.entity.weather.home") && !wxPlugin.state.screensaverOptions().containsKey("wCond") : wxHost.calls;

        // Readings for the screensaver: the entities followed while the right panel shows them, as flat options in
        // order, labelled as typed or by the entity's name. An entity also in the sidebar is subscribed once.
        Host rdHost = new Host();
        rdHost.voiceState.put("skinSelected", false);
        LcarsPlugin rdPlugin = new LcarsPlugin();
        Map<String, Object> rdSet = map("screensaverPanel", "Readings", "dimBelow", 0,
            "readings", Arrays.asList(map("entity", "sensor.lounge_temp", "label", ""),
                map("entity", "sensor.power", "label", "Warp core"), map("entity", " ", "label", "Empty")),
            "sidebar", Arrays.asList(map("block", "4 Code", "entity", "sensor.power", "label", "Power")));
        rdPlugin.start(rdHost, rdSet);
        assert rdHost.calls.contains("subscribe ha.entity.sensor.lounge_temp") : rdHost.calls;
        assert rdHost.calls.stream().filter(c -> c.equals("subscribe ha.entity.sensor.power")).count() == 1 : rdHost.calls;
        Map<String, Object> rd = rdPlugin.state.screensaverOptions();
        assert "sensor.lounge_temp".equals(rd.get("r0Label")) && "--".equals(rd.get("r0Value")) && "Warp core".equals(rd.get("r1Label"))
            && !rd.containsKey("r2Label") : "Not heard yet, and a row without an entity is skipped " + rd;
        rdPlugin.onEvent("ks.ha.entity.sensor.lounge_temp", map("state", "21.43", "attributes",
            map("unit_of_measurement", "°C", "friendly_name", "Lounge temperature")));
        rdPlugin.onEvent("ks.ha.entity.sensor.power", map("state", "unavailable", "attributes", map("unit_of_measurement", "kW")));
        rd = rdPlugin.state.screensaverOptions();
        assert "Lounge temperature".equals(rd.get("r0Label")) && "21.4".equals(rd.get("r0Value")) && "°C".equals(rd.get("r0Unit")) : rd;
        assert "--".equals(rd.get("r1Value")) && "".equals(rd.get("r1Unit")) : "Unavailable shows -- without a unit " + rd;
        Map<?, ?> rdBlocks = (Map<?, ?>) ((Map<?, ?>) JsonReader.parse(rdPlugin.state.json())).get("sidebar");
        assert "Power --".equals(rdBlocks.get("sb4")) : "The sidebar still gets it " + rdBlocks;
        for (Object value : rd.values()) assert value == null || value instanceof String || value instanceof Number || value instanceof Boolean : "Options must be flat: " + value;
        // A binary sensor's on and off in its kind's words; without a known kind, or not a binary sensor, as they are.
        SkinState words = new SkinState();
        words.readSettings(map("screensaverPanel", "Readings", "readings", Arrays.asList(map("entity", "binary_sensor.front_door"),
            map("entity", "binary_sensor.hall_motion"), map("entity", "binary_sensor.thing"), map("entity", "switch.kettle")),
            "sidebar", Arrays.asList(map("block", "1 Top", "entity", "binary_sensor.front_door", "label", "Door"))));
        words.reading("binary_sensor.front_door", map("state", "on", "attributes", map("device_class", "door")));
        words.reading("binary_sensor.hall_motion", map("state", "off", "attributes", map("device_class", "motion")));
        words.reading("binary_sensor.thing", map("state", "on", "attributes", map()));
        words.reading("switch.kettle", map("state", "off", "attributes", map("device_class", "door")));
        Map<String, Object> said = words.readingTexts();
        assert "Open".equals(said.get("r0Value")) && "Clear".equals(said.get("r1Value")) && "on".equals(said.get("r2Value"))
            && "off".equals(said.get("r3Value")) : said;
        assert "Door Open".equals(words.sidebarTexts().get("sb1")) : "The sidebar gets the words too " + words.sidebarTexts();

        // Warnings: a number past its row's value, above or below, warns; words and Never don't.
        SkinState warned = new SkinState();
        warned.readSettings(map("screensaverPanel", "Readings", "readings", Arrays.asList(
            map("entity", "sensor.freezer", "warn", "Above", "at", -15.0), map("entity", "sensor.fridge", "warn", "Above", "at", 5),
            map("entity", "sensor.battery", "warn", "Below", "at", 20), map("entity", "sensor.lounge", "warn", "Never", "at", 0),
            map("entity", "binary_sensor.door", "warn", "Above", "at", 0))));
        warned.reading("sensor.freezer", map("state", "-12.5", "attributes", map("unit_of_measurement", "°C")));
        warned.reading("sensor.fridge", map("state", "4", "attributes", map()));
        warned.reading("sensor.battery", map("state", "15", "attributes", map("unit_of_measurement", "%")));
        warned.reading("sensor.lounge", map("state", "40", "attributes", map()));
        warned.reading("binary_sensor.door", map("state", "on", "attributes", map("device_class", "door")));
        Map<String, Object> w = warned.readingTexts();
        assert Boolean.TRUE.equals(w.get("r0Warn")) && !w.containsKey("r1Warn") && Boolean.TRUE.equals(w.get("r2Warn"))
            && !w.containsKey("r3Warn") && !w.containsKey("r4Warn") : w;

        rdSet.put("screensaverPanel", "Sensor monitor");
        rdPlugin.configure(rdSet);
        assert rdHost.calls.contains("unsubscribe ha.entity.sensor.lounge_temp") && !rdHost.calls.contains("unsubscribe ha.entity.sensor.power")
            && !rdPlugin.state.screensaverOptions().containsKey("r0Label") : "Another panel: only the sidebar's entity stays " + rdHost.calls;
        rdPlugin.stop();

        // Entrance: the full screen skin slides up from the bottom unless set to fade.
        Host slideHost = new Host();
        LcarsPlugin slidePlugin = new LcarsPlugin();
        slidePlugin.start(slideHost, Collections.<String, Object>emptyMap());
        slidePlugin.onEvent("ks.voice.overlay", map("overlay", "full"));
        // The view slides itself in once its page is ready, so the overlay has no transition of its own.
        assert slidePlugin.state.slideIn() && slideHost.specs.get(slideHost.specs.size() - 1).enter().equals(OverlaySpec.NONE)
            && slideHost.specs.get(slideHost.specs.size() - 1).width() == OverlaySpec.FILL : "Slides up";
        Host fadeHost = new Host();
        LcarsPlugin fadePlugin = new LcarsPlugin();
        fadePlugin.start(fadeHost, map("entrance", "Fade"));
        fadePlugin.onEvent("ks.voice.overlay", map("overlay", "full"));
        assert !fadePlugin.state.slideIn();

        // A reply with more than fits gets a touch area over it alone, in dp, and loses it when it fits again.
        int[] rect = LcarsPlugin.scrollRect("0.1797,0.5988,0.6172,0.9625", 1280, 800);
        assert rect != null && rect[0] == 230 && rect[1] == 479 && rect[2] == 560 && rect[3] == 291 : java.util.Arrays.toString(rect);
        assert LcarsPlugin.scrollRect("", 1280, 800) == null && LcarsPlugin.scrollRect("0,0,0.01,0.01", 1280, 800) == null
            && LcarsPlugin.scrollRect("x,1,2,3", 1280, 800) == null;
        fadeHost.calls.clear();
        fadePlugin.scrollArea("0.1797,0.5988,0.6172,0.9625", 1280, 800);
        fadePlugin.scrollArea("0.1797,0.5950,0.6172,0.9625", 1280, 800);
        OverlaySpec pad = fadeHost.specs.get(fadeHost.specs.size() - 1);
        assert fadeHost.calls.stream().filter(c -> c.startsWith("show " + LcarsPlugin.SCROLL_KEY)).count() == 1 : "Shown once " + fadeHost.calls;
        assert pad.anchor().equals(OverlaySpec.TOP_LEFT) && pad.offsetX() == 230 && pad.offsetY() == 479 && pad.width() == 560 && pad.touchable();
        fadePlugin.scrollArea("", 1280, 800);
        assert fadeHost.calls.contains("hide " + LcarsPlugin.SCROLL_KEY) : fadeHost.calls;

        System.out.println("LcarsTest passed");
    }
}
