// SPDX-License-Identifier: Apache-2.0
package kiosk.lcars;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * What the console knows: the voice turn (whether the skin is picked, which overlay KS wants, the voice level, the
 * words and the Appearance settings), the plugin's settings, and what it reads from Home Assistant and the light
 * sensor. Plain data, so it can be tested without Android. Events are newer than the reads made at start, so a read
 * never overwrites one.
 */
final class SkinState {
    enum Change { NONE, MODE, WORDS, LEVEL, APPEARANCE }

    private boolean selected;
    private boolean skinHeard;
    private String overlay = "hidden";
    /** idle, listening, processing or responding. Null until KS says, or on versions without it. */
    private String voice;
    private boolean voiceHeard;
    private float level;
    private String command = "";
    private String answer = "";
    private List<String> tools = new ArrayList<>();
    private boolean streaming;
    private boolean announcement;
    private boolean wordsHeard;
    /** The frame for Kiosk Satellite's coming panel, from LLM Tool Call Helper: "wide", "card", "none" or "". */
    private String ahead = "";
    /** Whether a coming panel is heard of ahead: Draw picture frames early is on and the helper's entity is there. */
    private boolean early;
    /** Null for Skin default. */
    private Float background;
    private float textScale = 1;
    private boolean reactive = true;
    private boolean appearanceHeard;
    /** The plugin's own settings from Plugin Manager, as the page reads them. */
    private Map<String, Object> settings = new LinkedHashMap<>();
    /** The kiosk's area in Home Assistant, and its name in Kiosk Satellite. Empty until found. */
    private String room = "", device = "";
    /** The era entity's state, for Color era: Follow Home Assistant. */
    private String eraState = "";
    /** The picked Home Assistant font's stamp while it's in storage, or empty: the page loads it again when it changes. */
    private String userFont = "";
    /** The light sensor's latest reading in lux, or null for none yet, and whether that reads as dark. */
    private Double lux;
    private boolean dark;

    /** Applies an event from KS and says what it changed. */
    synchronized Change onEvent(String event, Map<String, Object> payload) {
        switch (event) {
            case "ks.voice.skin":
                skinHeard = true;
                selected = Boolean.TRUE.equals(payload.get("selected"));
                return Change.MODE;
            case "ks.voice.overlay":
                overlay = text(payload.get("overlay"), "hidden");
                return Change.MODE;
            case "ks.voice.state":
                voiceHeard = true;
                voice = text(payload.get("state"), null);
                return Change.WORDS;
            case "ks.voice.level":
                Object value = payload.get("level");
                level = value instanceof Number ? clamp(((Number) value).floatValue(), 0, 1) : 0;
                return Change.LEVEL;
            case "ks.voice.text":
                wordsHeard = true;
                words(payload);
                return Change.WORDS;
            case "ks.voice.appearance":
                appearanceHeard = true;
                appearance(payload);
                return Change.APPEARANCE;
            default:
                return Change.NONE;
        }
    }

    /** The getVoiceState read at start, unless events already said more. */
    synchronized void readState(Map<?, ?> state) {
        if (!skinHeard) selected = Boolean.TRUE.equals(state.get("skinSelected"));
        if ("hidden".equals(overlay) && state.get("overlay") instanceof String) overlay = (String) state.get("overlay");
        if (!voiceHeard && state.get("state") instanceof String) voice = (String) state.get("state");
    }

    synchronized void readAppearance(Map<?, ?> settings) {
        if (!appearanceHeard) appearance(settings);
    }

    synchronized void readWords(Map<?, ?> text) {
        if (!wordsHeard) words(text);
    }

    /** Whether the skin is picked for the assistant on screen. */
    synchronized boolean selected() {
        return selected;
    }

    /** What to draw now: null, "full" or "docked". */
    synchronized String drawn() {
        if (!selected) return null;
        return "full".equals(overlay) || "docked".equals(overlay) ? overlay : null;
    }

    /** The frame for the coming panel: "wide", "card" or "". */
    synchronized void ahead(String kind) {
        ahead = kind == null ? "" : kind;
    }

    synchronized void early(boolean on) {
        early = on;
    }

    /** The words heard this turn. */
    synchronized String command() {
        return command;
    }

    /** The Font setting's choice: a built-in font's name, Custom, or ha: and a font's file name in Home Assistant. */
    synchronized String font() {
        Object value = settings.get("answerFont");
        return value instanceof String ? (String) value : "Antonio";
    }

    /** Whether a font from Home Assistant is picked and in storage, so the page can use it. */
    synchronized boolean usesUserFont() {
        return HaFonts.custom(font()) && !userFont.isEmpty();
    }

    /** The picked font from Home Assistant's stamp, or empty without one. Whether it changed. */
    synchronized boolean userFont(String stamp) {
        String value = stamp == null ? "" : stamp;
        if (value.equals(userFont)) return false;
        userFont = value;
        return true;
    }

    /** Draw picture frames early: follows LLM Tool Call Helper's entity. On unless turned off. */
    synchronized boolean framesEarly() {
        return !Boolean.FALSE.equals(settings.get("framesEarly"));
    }

    /** LLM Tool Call Helper's entity. */
    synchronized String toolCallEntity() {
        Object value = settings.get("toolCallEntity");
        String entity = value instanceof String ? ((String) value).trim() : "";
        return entity.isEmpty() ? "sensor.llm_tool_call" : entity;
    }

    /** The actions in the turn so far, as a JSON list. */
    synchronized String toolsJson() {
        return Json.write(new ArrayList<>(tools));
    }

    /** The voice level the page follows: 0 while Reactive activity bar is off. */
    synchronized float level() {
        return reactive ? level : 0;
    }

    /**
     * Where the turn is: listening, thinking, answering while the answer plays, or done once it
     * has played and stays on screen. The clips only run while answering. KS reports the voice
     * state; without it, the words tell. With no words and no turn, as for Preview or before the
     * state catches up with the wake word, it listens, so the clip never starts early.
     */
    synchronized String phase() {
        if (voice != null) {
            switch (voice) {
                case "responding": return "answering";
                case "processing": return "thinking";
                case "listening": return "listening";
                default:
                    return command.isEmpty() && answer.isEmpty() && !announcement ? "listening" : "done";
            }
        }
        if (announcement || !answer.isEmpty()) return "answering";
        if (!command.isEmpty()) return "thinking";
        return "listening";
    }

    /** Everything the page shows except the level, as JSON for its update call. */
    synchronized String json() {
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("phase", phase());
        out.put("command", command);
        out.put("answer", answer);
        out.put("tools", new ArrayList<>(tools));
        out.put("streaming", streaming);
        out.put("ahead", ahead);
        out.put("early", early);
        // Whether the console is on screen: the page rests while it isn't.
        out.put("visible", drawn() != null);
        out.put("background", background);
        out.put("textScale", textScale);
        out.put("reactive", reactive);
        out.put("settings", new LinkedHashMap<>(settings));
        out.put("room", room);
        out.put("device", device);
        out.put("eraState", eraState);
        out.put("userFont", usesUserFont() ? userFont : "");
        out.put("sidebar", sidebarTexts());
        out.put("night", night());
        return Json.write(out);
    }

    /**
     * The plugin's settings from Plugin Manager. KS validates them against the manifest and fills in defaults, so
     * they pass to the page as they are: plain strings, numbers and booleans. The page falls back on its own
     * defaults for anything missing.
     */
    synchronized void readSettings(Map<?, ?> values) {
        Map<String, Object> kept = new LinkedHashMap<>();
        if (values != null) {
            for (Map.Entry<?, ?> entry : values.entrySet()) {
                Object value = entry.getValue();
                if (!(entry.getKey() instanceof String)) continue;
                if (value instanceof String) kept.put((String) entry.getKey(), ((String) value).trim());
                else if (value instanceof Number || value instanceof Boolean) kept.put((String) entry.getKey(), value);
            }
            // Renamed labels arrive as a list of rows; the page reads each as its own key, as before.
            if (values.get("labels") instanceof List) {
                for (Object row : (List<?>) values.get("labels")) {
                    if (!(row instanceof Map)) continue;
                    String key = LABEL_KEYS.get(String.valueOf(((Map<?, ?>) row).get("which")));
                    Object text = ((Map<?, ?>) row).get("text");
                    if (key != null && text instanceof String && !((String) text).trim().isEmpty()) kept.put(key, ((String) text).trim());
                }
            }
        }
        // Text sizes arrive as a list of rows too: each sets the key the page reads for that part, as the percentage of
        // its step. The page spreads Larger and Largest over that part's own range. A later row wins.
        if (values != null && values.get("textSizes") instanceof List) {
            for (Object row : (List<?>) values.get("textSizes")) {
                if (!(row instanceof Map)) continue;
                String part = String.valueOf(((Map<?, ?>) row).get("part"));
                String key = TEXT_KEYS.containsKey(part) ? TEXT_KEYS.get(part) : TEXT_KEYS_BEFORE.get(part);
                Integer size = TEXT_STEPS.get(String.valueOf(((Map<?, ?>) row).get("step")));
                if (key != null && size != null) kept.put(key, size);
            }
        }
        List<String[]> rows = new ArrayList<>();
        if (values != null && values.get("sidebar") instanceof List) {
            for (Object row : (List<?>) values.get("sidebar")) {
                if (!(row instanceof Map)) continue;
                Map<?, ?> r = (Map<?, ?>) row;
                String key = BLOCK_KEYS.get(String.valueOf(r.get("block")));
                if (key == null) continue;
                String entity = r.get("entity") instanceof String ? ((String) r.get("entity")).trim() : "";
                String label = r.get("label") instanceof String ? ((String) r.get("label")).trim() : "";
                if (entity.isEmpty() && label.isEmpty()) continue;
                // A later row for the same block wins.
                rows.removeIf(existing -> existing[0].equals(key));
                rows.add(new String[] {key, entity, label});
            }
        }
        List<String[]> panel = new ArrayList<>();
        if (values != null && values.get("readings") instanceof List) {
            for (Object row : (List<?>) values.get("readings")) {
                if (!(row instanceof Map) || panel.size() >= 6) continue;
                Map<?, ?> r = (Map<?, ?>) row;
                String entity = r.get("entity") instanceof String ? ((String) r.get("entity")).trim() : "";
                String label = r.get("label") instanceof String ? ((String) r.get("label")).trim() : "";
                String warn = "Above".equals(r.get("warn")) || "Below".equals(r.get("warn")) ? (String) r.get("warn") : "";
                String at = r.get("at") instanceof Number ? String.valueOf(((Number) r.get("at")).doubleValue()) : "";
                if (!entity.isEmpty()) panel.add(new String[] {entity, label, warn.isEmpty() || at.isEmpty() ? "" : warn, at});
            }
        }
        settings = kept;
        sidebar = rows;
        readingRows = panel;
    }

    /** The Text sizes list's parts, and the key each one sets for the page. */
    static final Map<String, String> TEXT_KEYS = new LinkedHashMap<>();
    static {
        String[][] pairs = {
            {"Assistant: Answer", "textAnswer"}, {"Assistant: What you said (top line)", "textCommand"},
            {"Assistant: Tags and actions", "textTags"}, {"Assistant: Docked bar", "textDocked"},
            {"Both: Banner (top right)", "textBanner"}, {"Both: Status word (bottom right)", "textStatus"},
            {"Both: Sidebar labels and top buttons", "textLabels"}, {"Both: Readout digits", "textData"},
            {"Both: Meter numbers", "textMeter"}, {"Screensaver: Clock", "textClock"},
            {"Screensaver: Date", "textClockInfo"}, {"Screensaver: Right panel", "textWeather"}};
        for (String[] pair : pairs) TEXT_KEYS.put(pair[0], pair[1]);
    }
    /** Parts by the names they had in 1.2.0 to 1.2.2, so rows saved then keep working. */
    static final Map<String, String> TEXT_KEYS_BEFORE = new HashMap<>();
    static {
        String[][] pairs = {
            {"Answer", "textAnswer"}, {"What you said", "textCommand"}, {"Tags and actions", "textTags"},
            {"Banner", "textBanner"}, {"Status word", "textStatus"}, {"Sidebar and buttons", "textLabels"},
            {"Readout digits", "textData"}, {"Meter numbers", "textMeter"}, {"Docked bar", "textDocked"},
            {"Screensaver clock", "textClock"}, {"Screensaver date", "textClockInfo"},
            {"Screensaver right panel", "textWeather"}};
        for (String[] pair : pairs) TEXT_KEYS_BEFORE.put(pair[0], pair[1]);
    }
    /** The Text sizes list's steps, as percentages: above 100, the page reads 200 as as large as the part fits. */
    static final Map<String, Integer> TEXT_STEPS = new LinkedHashMap<>();
    static {
        TEXT_STEPS.put("Smallest", 50); TEXT_STEPS.put("Smaller", 75); TEXT_STEPS.put("Normal", 100);
        TEXT_STEPS.put("Larger", 150); TEXT_STEPS.put("Largest", 200);
    }

    /** The Renamed labels list's choices, and the key each one sets for the page. */
    static final Map<String, String> LABEL_KEYS = new LinkedHashMap<>();
    static {
        String[][] pairs = {
            {"Listening", "labelListening"}, {"Processing", "labelProcessing"}, {"Responding", "labelResponding"},
            {"Standing by", "labelStandby"}, {"Awaiting prompt", "labelPrompt"}, {"Input tag", "labelInput"},
            {"Yellow alert banner", "labelYellowAlert"}, {"Red alert banner", "labelRedAlert"},
            {"Blue alert banner", "labelBlueAlert"}, {"Monitor: listening", "monitorListening"},
            {"Monitor: processing", "monitorProcessing"}, {"Monitor: responding", "monitorResponding"},
            {"Monitor: standing by", "monitorStandby"}, {"Weather caption", "weatherCaption"},
            {"Readings caption", "readingsCaption"}};
        for (String[] pair : pairs) LABEL_KEYS.put(pair[0], pair[1]);
    }

    synchronized void room(String found) {
        room = found == null ? "" : found.trim();
    }

    synchronized void device(String name) {
        device = name == null ? "" : name.trim();
    }

    synchronized String deviceName() {
        return device;
    }

    /**
     * Whether the banner shows the room: picked as the banner, or {room} in the banner's text, and not typed in by
     * hand. Only then is Home Assistant asked.
     */
    synchronized boolean needsRoom() {
        Object typed = settings.get("room");
        if (typed instanceof String && !((String) typed).isEmpty()) return false;
        Object source = settings.get("bannerSource");
        if ("Room".equals(source)) return true;
        if ("Device name".equals(source)) return false;
        Object banner = settings.get("banner");
        return banner instanceof String && ((String) banner).contains("{room}");
    }

    /** The alert: Off, Yellow alert, Red alert or Blue alert. The Alert setting, which Home Assistant's select also sets. */
    synchronized String alert() {
        Object value = settings.get("alert");
        return value instanceof String && !((String) value).isEmpty() ? (String) value : "Off";
    }

    /** An alert picked in Home Assistant: kept with the settings until KS saves and sends them back. */
    synchronized void alert(String option) {
        Map<String, Object> next = new LinkedHashMap<>(settings);
        next.put("alert", option);
        settings = next;
    }

    // ── Sidebar readings ──

    /** The Sidebar readings rows: block key (sb1 to sb7), entity (or empty) and label. */
    private List<String[]> sidebar = new ArrayList<>();
    /** The latest value of each followed entity, as shown: the state, rounded if a number, and its unit. */
    private final Map<String, String> readings = new LinkedHashMap<>();
    /** The same, in parts for the Readings panel: the value, the unit and the entity's name. */
    private final Map<String, String[]> readingParts = new LinkedHashMap<>();

    static final Map<String, String> BLOCK_KEYS = new LinkedHashMap<>();
    static {
        String[] blocks = {"1 Top", "2 Clock", "3 Stardate", "4 Code", "5 Status", "6 Voice level", "7 Bottom"};
        for (int i = 0; i < blocks.length; i++) BLOCK_KEYS.put(blocks[i], "sb" + (i + 1));
    }

    synchronized Set<String> sidebarEntities() {
        Set<String> out = new LinkedHashSet<>();
        for (String[] row : sidebar) if (!row[1].isEmpty()) out.add(row[1]);
        return out;
    }

    /** What a binary sensor's on and off mean for each device class, as Home Assistant shows them. */
    static final Map<String, String[]> BINARY_WORDS = new LinkedHashMap<>();
    static {
        String[][] classes = {
            {"door", "Open", "Closed"}, {"garage_door", "Open", "Closed"}, {"opening", "Open", "Closed"},
            {"window", "Open", "Closed"}, {"lock", "Unlocked", "Locked"}, {"motion", "Detected", "Clear"},
            {"occupancy", "Detected", "Clear"}, {"presence", "Home", "Away"}, {"moisture", "Wet", "Dry"},
            {"smoke", "Detected", "Clear"}, {"gas", "Detected", "Clear"}, {"carbon_monoxide", "Detected", "Clear"},
            {"sound", "Detected", "Clear"}, {"vibration", "Detected", "Clear"}, {"tamper", "Tampering", "Clear"},
            {"battery", "Low", "Normal"}, {"battery_charging", "Charging", "Not charging"}, {"cold", "Cold", "Normal"},
            {"heat", "Hot", "Normal"}, {"connectivity", "Connected", "Disconnected"}, {"light", "Light", "No light"},
            {"moving", "Moving", "Still"}, {"plug", "Plugged in", "Unplugged"}, {"power", "Power", "No power"},
            {"problem", "Problem", "OK"}, {"running", "Running", "Stopped"}, {"safety", "Unsafe", "Safe"},
            {"update", "Update", "Up to date"}};
        for (String[] c : classes) BINARY_WORDS.put(c[0], new String[] {c[1], c[2]});
    }

    /** A followed entity's state: kept as the text a sidebar block shows, and in parts for the Readings panel. */
    synchronized void reading(String entity, Map<?, ?> snapshot) {
        Object state = snapshot.get("state");
        Map<?, ?> a = snapshot.get("attributes") instanceof Map ? (Map<?, ?>) snapshot.get("attributes") : new LinkedHashMap<>();
        String value = state == null || "unavailable".equals(state) || "unknown".equals(state) ? "--" : String.valueOf(state);
        // A binary sensor's on and off, in the words Home Assistant uses for its kind, such as Open and Closed.
        String[] words = entity.startsWith("binary_sensor.") ? BINARY_WORDS.get(String.valueOf(a.get("device_class"))) : null;
        if (words != null && ("on".equals(value) || "off".equals(value))) value = "on".equals(value) ? words[0] : words[1];
        try {
            double number = Double.parseDouble(value);
            if (!Double.isNaN(number) && !Double.isInfinite(number)) {
                double rounded = Math.round(number * 10) / 10.0;
                value = rounded == Math.rint(rounded) ? String.valueOf((long) rounded) : String.valueOf(rounded);
            }
        } catch (NumberFormatException notANumber) {
            value = value.replace('_', ' ');
        }
        Object unit = a.get("unit_of_measurement");
        String shown = value.length() > 40 ? value.substring(0, 40) : value;
        String units = unit instanceof String && !"--".equals(value) ? cut((String) unit) : "";
        Object name = a.get("friendly_name");
        readingParts.put(entity, new String[] {shown, units, name instanceof String ? cut(((String) name).trim()) : ""});
        if (!units.isEmpty()) value += ("%".equals(units) ? "" : " ") + units;
        readings.put(entity, value.length() > 40 ? value.substring(0, 40) : value);
    }

    private static String cut(String text) {
        return text.length() > 40 ? text.substring(0, 40) : text;
    }

    /** Forgets readings of entities no longer followed. */
    synchronized void keepReadings(Set<String> entities) {
        readings.keySet().retainAll(entities);
        readingParts.keySet().retainAll(entities);
    }

    // ── Readings, for the screensaver's right panel ──

    /** The Readings rows: entity, label (or empty for the entity's name), Above, Below or empty, and the warning's value. */
    private List<String[]> readingRows = new ArrayList<>();

    /** The entities to follow for the Readings panel, while the right panel shows it. */
    synchronized Set<String> readingEntities() {
        Set<String> out = new LinkedHashSet<>();
        if (!"Readings".equals(settings.get("screensaverPanel"))) return out;
        for (String[] row : readingRows) out.add(row[0]);
        return out;
    }

    /**
     * What the Readings panel shows, as flat options: r0Label, r0Value and r0Unit to r5, and r0Warn while a number is
     * past its row's warning. The label is the one typed, else the entity's name, else its ID. A value not yet heard is
     * "--".
     */
    synchronized Map<String, Object> readingTexts() {
        Map<String, Object> out = new LinkedHashMap<>();
        if (!"Readings".equals(settings.get("screensaverPanel"))) return out;
        for (int i = 0; i < readingRows.size(); i++) {
            String[] row = readingRows.get(i), parts = readingParts.get(row[0]);
            String label = !row[1].isEmpty() ? row[1] : parts != null && !parts[2].isEmpty() ? parts[2] : row[0];
            out.put("r" + i + "Label", cut(label));
            out.put("r" + i + "Value", parts == null ? "--" : parts[0]);
            out.put("r" + i + "Unit", parts == null ? "" : parts[1]);
            if (!row[2].isEmpty() && parts != null) {
                try {
                    double value = Double.parseDouble(parts[0]), at = Double.parseDouble(row[3]);
                    if ("Above".equals(row[2]) ? value > at : value < at) out.put("r" + i + "Warn", true);
                } catch (NumberFormatException notANumber) {
                    // Words never warn.
                }
            }
        }
        return out;
    }

    /** What each changed sidebar block shows: its label, then its entity's value. Blocks without a row aren't listed. */
    synchronized Map<String, Object> sidebarTexts() {
        Map<String, Object> out = new LinkedHashMap<>();
        for (String[] row : sidebar) {
            String value = row[1].isEmpty() ? "" : readings.containsKey(row[1]) ? readings.get(row[1]) : "--";
            out.put(row[0], (row[2] + " " + value).trim());
        }
        return out;
    }

    /**
     * What the screensaver page needs, as its rendering options: the settings plus the room, the device name and the
     * era entity's state. Only strings, numbers and booleans, under identifier keys, as KS requires.
     */
    synchronized Map<String, Object> screensaverOptions() {
        Map<String, Object> out = new LinkedHashMap<>(settings);
        out.put("mode", "screensaver");
        // Not "room": that's the Room name setting the user types.
        out.put("foundRoom", room);
        out.put("device", device);
        out.put("eraState", eraState);
        out.put("userFont", usesUserFont() ? userFont : "");
        out.put("night", night());
        out.putAll(weather);
        out.putAll(sidebarTexts());
        out.putAll(readingTexts());
        return out;
    }

    /** The entity Color era follows, or empty when it follows none. */
    synchronized String eraEntity() {
        if (!"Follow Home Assistant".equals(settings.get("era"))) return "";
        Object entity = settings.get("eraEntity");
        return entity instanceof String ? (String) entity : "";
    }

    synchronized void eraState(Object state) {
        eraState = state instanceof String ? (String) state : "";
    }

    /** Whether dimming is on: Dim below above 0. */
    synchronized boolean dimNight() {
        return dimBelow() > 0;
    }

    /** Dark below this many lux: the Dim below setting. 0 turns dimming off. */
    synchronized double dimBelow() {
        Object value = settings.get("dimBelow");
        return value instanceof Number ? Math.max(0, ((Number) value).doubleValue()) : 8;
    }

    /** Slide up, unless the Entrance setting says Fade. */
    synchronized boolean slideIn() {
        return !"Fade".equals(settings.get("entrance"));
    }

    // ── Weather, for the screensaver's right panel ──

    /** The weather on show: flat values the screensaver page reads (w* now, f0* to f4* for the forecast). */
    private Map<String, Object> weather = new LinkedHashMap<>();

    /** The weather entity to follow: the Weather entity setting while the right panel shows the weather. */
    synchronized String weatherEntity() {
        if (!"Weather".equals(settings.get("screensaverPanel"))) return "";
        Object entity = settings.get("weatherEntity");
        return entity instanceof String ? (String) entity : "";
    }

    /** The weather entity's state and attributes, as KS's ha.entity event or getHaEntityState read gives them. */
    synchronized void weatherNow(Map<?, ?> snapshot) {
        Map<String, Object> next = new LinkedHashMap<>();
        for (Map.Entry<String, Object> entry : weather.entrySet()) if (entry.getKey().startsWith("f")) next.put(entry.getKey(), entry.getValue());
        Object state = snapshot.get("state");
        Map<?, ?> a = snapshot.get("attributes") instanceof Map ? (Map<?, ?>) snapshot.get("attributes") : new LinkedHashMap<>();
        if (state instanceof String && !"unavailable".equals(state) && !"unknown".equals(state)) next.put("wCond", state);
        put(next, "wTemp", a.get("temperature"), 0);
        put(next, "wFeels", a.get("apparent_temperature"), 0);
        put(next, "wHumidity", a.get("humidity"), 0);
        put(next, "wWind", a.get("wind_speed"), 0);
        put(next, "wBearing", a.get("wind_bearing"), 0);
        put(next, "wVis", a.get("visibility"), 1);
        text(next, "wTempUnit", a.get("temperature_unit"));
        text(next, "wWindUnit", a.get("wind_speed_unit"));
        text(next, "wVisUnit", a.get("visibility_unit"));
        text(next, "wName", a.get("friendly_name"));
        weather = next;
    }

    /**
     * A weather.get_forecasts response: {entity_id: {forecast: [{datetime, condition, temperature, templow}, ...]}},
     * possibly under "response". The next five days, flattened.
     */
    synchronized void forecast(Object result, String entity) {
        Object response = result instanceof Map && ((Map<?, ?>) result).get("response") != null ? ((Map<?, ?>) result).get("response") : result;
        Object forEntity = response instanceof Map ? ((Map<?, ?>) response).get(entity) : null;
        Object days = forEntity instanceof Map ? ((Map<?, ?>) forEntity).get("forecast") : null;
        Map<String, Object> next = new LinkedHashMap<>();
        for (Map.Entry<String, Object> entry : weather.entrySet()) if (entry.getKey().startsWith("w")) next.put(entry.getKey(), entry.getValue());
        if (days instanceof List) {
            int n = 0;
            for (Object day : (List<?>) days) {
                if (!(day instanceof Map) || n >= 5) continue;
                Map<?, ?> d = (Map<?, ?>) day;
                text(next, "f" + n + "Date", d.get("datetime"));
                text(next, "f" + n + "Cond", d.get("condition"));
                put(next, "f" + n + "Hi", d.get("temperature"), 0);
                put(next, "f" + n + "Lo", d.get("templow"), 0);
                n++;
            }
        }
        weather = next;
    }

    /** Whether the Forecast toggle is on (the default). */
    synchronized boolean forecastWanted() {
        return !Boolean.FALSE.equals(settings.get("weatherForecast"));
    }

    synchronized void clearWeather() {
        weather = new LinkedHashMap<>();
    }

    private static void put(Map<String, Object> out, String key, Object value, int decimals) {
        if (!(value instanceof Number)) return;
        double scale = Math.pow(10, decimals), rounded = Math.round(((Number) value).doubleValue() * scale) / scale;
        if (!Double.isNaN(rounded) && !Double.isInfinite(rounded)) out.put(key, rounded);
    }

    private static void text(Map<String, Object> out, String key, Object value) {
        if (value instanceof String && !((String) value).isEmpty()) out.put(key, ((String) value).length() > 80 ? ((String) value).substring(0, 80) : value);
    }

    /**
     * A light sensor reading. Dark below the threshold, light again only above half as much again (and at least 3 lux
     * more), so a room right at the threshold, or the screen's own glow on the sensor, doesn't make it flicker.
     */
    synchronized void lux(Object reading) {
        lux = reading instanceof Number ? ((Number) reading).doubleValue() : null;
        judge();
    }

    synchronized Double luxReading() {
        return lux;
    }

    /** Applies the reading to the current threshold, also when the threshold changes. */
    synchronized void judge() {
        if (lux == null) {
            dark = false;
            return;
        }
        double below = dimBelow();
        if (dark) dark = lux < Math.max(below * 1.5, below + 3);
        else dark = lux < below;
    }

    /** Dim now: dimming is on and the room reads as dark. */
    synchronized boolean night() {
        return dimNight() && dark;
    }

    /** The Kiosk entity setting, or empty. */
    synchronized String roomEntity() {
        Object entity = settings.get("roomEntity");
        return entity instanceof String ? (String) entity : "";
    }

    /** The Docked bar text size setting as a factor, 0.5 to 2. */
    synchronized float dockTextScale() {
        Object value = settings.get("textDocked");
        return value instanceof Number ? clamp(((Number) value).floatValue() / 100f, 0.5f, 2) : 1;
    }

    synchronized float textScale() {
        return textScale;
    }

    synchronized void reset() {
        selected = skinHeard = streaming = announcement = wordsHeard = appearanceHeard = voiceHeard = false;
        voice = null;
        overlay = "hidden";
        level = 0;
        command = answer = "";
        tools = new ArrayList<>();
        background = null;
        textScale = 1;
        reactive = true;
        // What came from Home Assistant and the light sensor is read again at the next start.
        room = device = eraState = "";
        lux = null;
        dark = false;
        readings.clear();
        weather = new LinkedHashMap<>();
    }

    private void words(Map<?, ?> text) {
        command = text(text.get("command"), "");
        answer = text(text.get("answer"), "");
        List<String> lines = new ArrayList<>();
        if (text.get("tools") instanceof List) {
            for (Object line : (List<?>) text.get("tools")) if (line != null) lines.add(String.valueOf(line));
        }
        tools = lines;
        streaming = Boolean.TRUE.equals(text.get("streaming"));
        announcement = Boolean.TRUE.equals(text.get("announcement"));
    }

    private void appearance(Map<?, ?> settings) {
        background = settings.get("background") instanceof Number
            ? clamp(((Number) settings.get("background")).floatValue(), 0, 1) : null;
        textScale = settings.get("textScale") instanceof Number
            ? clamp(((Number) settings.get("textScale")).floatValue(), 0.5f, 2) : 1;
        reactive = !Boolean.FALSE.equals(settings.get("reactive"));
    }

    private static String text(Object value, String fallback) {
        return value instanceof String ? (String) value : fallback;
    }

    private static float clamp(float value, float min, float max) {
        if (Float.isNaN(value)) return min;
        return Math.max(min, Math.min(max, value));
    }
}
