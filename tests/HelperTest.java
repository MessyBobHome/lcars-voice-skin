// SPDX-License-Identifier: Apache-2.0
package kiosk.lcars;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;

/**
 * Draw picture frames early from LLM Tool Call Helper, with snapshots of sensor.llm_tool_call shaped as Kiosk
 * Satellite delivers an entity: status, state and attributes.
 */
public final class HelperTest {
    static Map<String, Object> map(Object... pairs) {
        Map<String, Object> out = new java.util.LinkedHashMap<>();
        for (int i = 0; i < pairs.length; i += 2) out.put((String) pairs[i], pairs[i + 1]);
        return out;
    }

    static final class Fake implements HelperWatch.Link {
        final List<String> frames = new ArrayList<>();
        String note = "";
        public void ahead(String kind) { frames.add(kind); }
        public void note(String line) { note = line; }
    }

    static final long NOW = 1_794_422_527_000L; // 2026-11-11T18:42:07Z

    static String iso(long ms) {
        java.text.SimpleDateFormat f = new java.text.SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'+00:00'");
        f.setTimeZone(java.util.TimeZone.getTimeZone("UTC"));
        return f.format(new java.util.Date(ms));
    }

    static Map<String, Object> snap(String api, boolean display, String words, long at) {
        return map("status", "available", "state", api,
            "attributes", map("display", display, "words", words, "time", iso(at), "friendly_name", "LLM tool call"), "time", 0);
    }

    static int checks;
    static void check(boolean ok, String what) {
        checks++;
        if (!ok) throw new AssertionError(what);
        System.out.println("  ok  " + what);
    }

    public static void main(String[] args) {
        System.out.println("Reading the time");
        check(HelperWatch.parseTime("2026-11-11T18:42:07.315+00:00") == NOW + 315, "Home Assistant's time, with milliseconds");
        check(HelperWatch.parseTime("2026-11-11T13:42:07-05:00") == NOW, "Another time zone");
        check(HelperWatch.parseTime("2026-11-11T18:42:07Z") == NOW, "Z for UTC");
        check(HelperWatch.parseTime("yesterday") == Long.MIN_VALUE && HelperWatch.parseTime(null) == Long.MIN_VALUE, "Anything else: no time");

        System.out.println("This kiosk's turn");
        {
            Fake out = new Fake();
            HelperWatch w = new HelperWatch(out);
            w.newTurn();
            w.heard("What does a pangolin look like?", NOW);
            w.onState(snap("Voice Satellite: Image Search", true, "what does a pangolin look like", NOW + 1800), NOW + 1900);
            check("wide".equals(w.ahead()), "Image Search with something to show, words match: wide frame");
            w.onState(snap("Voice Satellite: Weather Forecast", true, "what does a pangolin look like", NOW + 2500), NOW + 2600);
            check("wide".equals(w.ahead()), "A card after a picture in the same turn: still wide");
            w.newTurn();
            check("".equals(w.ahead()), "Next turn: cleared");
            w.heard("turn on the porch light and show me a pangolin", NOW + 20_000);
            w.onState(snap("Assist", false, "turn on the porch light and show me a pangolin", NOW + 21_000), NOW + 21_100);
            check("none".equals(w.ahead()), "A tool with nothing to show: \"none\", so the answer can have the whole width");
            w.onState(snap("Voice Satellite: Image Search", true, "turn on the porch light and show me a pangolin", NOW + 22_000), NOW + 22_100);
            check("wide".equals(w.ahead()), "Then a picture in the same turn: wide frame");
        }
        String[][] cases = {
            {"Voice Satellite: Weather Forecast", "true", "card"},
            {"Voice Satellite: Financial Data", "true", "card"},
            {"Voice Satellite: Wikipedia", "true", "wide"},
            {"Voice Satellite: Wikipedia", "false", "none"},
            {"Voice Satellite: Web Search", "false", "none"},
            {"Voice Satellite: Video Search", "true", "wide"},
            {"Assist", "false", "none"},
            {"Device control", "false", "none"},
        };
        for (String[] c : cases) {
            Fake out = new Fake();
            HelperWatch w = new HelperWatch(out);
            w.heard("question", NOW);
            w.onState(snap(c[0], Boolean.parseBoolean(c[1]), "question", NOW + 2000), NOW + 2100);
            check(c[2].equals(w.ahead()), c[0] + ", display " + c[1] + " -> " + ("none".equals(c[2]) ? "nothing to show" : c[2] + " frame"));
        }

        System.out.println("Other speakers, and old or repeated states");
        {
            Fake out = new Fake();
            HelperWatch w = new HelperWatch(out);
            w.heard("what's the weather tomorrow", NOW);
            w.onState(snap("Voice Satellite: Image Search", true, "show me a picture of the moon", NOW + 1000), NOW + 1100);
            check("".equals(w.ahead()), "Another speaker's words: ignored");
            w.onState(snap("Voice Satellite: Weather Forecast", true, "What's the weather tomorrow?", NOW - 60_000), NOW + 1200);
            check("".equals(w.ahead()), "Words match but the time is a minute old: ignored");
            w.onState(snap("Voice Satellite: Weather Forecast", true, "What's the weather tomorrow?", NOW + 2000), NOW + 2100);
            check("card".equals(w.ahead()), "Then this turn's own result: card");
            // The same question again: the entity is sent again on a reconnect, then the new turn's result.
            w.newTurn();
            w.heard("What's the weather tomorrow?", NOW + 10_000);
            w.onState(snap("Voice Satellite: Weather Forecast", true, "What's the weather tomorrow?", NOW + 2000), NOW + 10_500);
            check("".equals(w.ahead()), "Same words, but the state already taken (sent again): ignored");
            w.onState(snap("Voice Satellite: Weather Forecast", true, "What's the weather tomorrow?", NOW + 12_000), NOW + 12_100);
            check("card".equals(w.ahead()), "Same question asked again: its new time makes it this turn's");
        }
        {
            Fake out = new Fake();
            HelperWatch w = new HelperWatch(out);
            w.onState(snap("Voice Satellite: Image Search", true, "what does a pangolin look like", NOW + 2000), NOW + 2100);
            check("".equals(w.ahead()), "Before anything's heard: nothing");
            w.heard("What does a pangolin look like", NOW + 2200);
            check("wide".equals(w.ahead()), "Words heard a moment after the state: still matched");
        }
        {
            Fake out = new Fake();
            HelperWatch w = new HelperWatch(out);
            w.heard("what does a pangolin look like", NOW);
            w.onState(snap("Voice Satellite: Image Search", true, "what does a pangolin look like", NOW + 45_000), NOW);
            check("".equals(w.ahead()), "Clocks 45 seconds apart: left as it was");
        }
        {
            Fake out = new Fake();
            HelperWatch w = new HelperWatch(out);
            w.onState(map("status", "missing", "state", null, "attributes", map(), "time", 0), NOW);
            check(out.note.contains("install LLM Tool Call Helper"), "Helper not installed: the plugin's page says so");
            w.onState(snap("Assist", false, "x", NOW), NOW);
            check(out.note.isEmpty(), "Once it's there, the note goes");
        }

        System.out.println("In the plugin");
        {
            LcarsTest.Host host = new LcarsTest.Host();
            LcarsPlugin plugin = new LcarsPlugin();
            plugin.start(host, map());
            plugin.onEvent("ks.voice.skin", map("selected", true));
            check(host.calls.contains("subscribe ha.entity.sensor.llm_tool_call") && host.calls.stream().noneMatch(c -> c.startsWith("ha conversation")),
                "By default: follows sensor.llm_tool_call, and never the conversation log");
            plugin.onEvent("ks.voice.state", map("state", "listening"));
            plugin.onEvent("ks.voice.text", map("command", "What does a pangolin look like?", "answer", "", "tools", Collections.emptyList(), "streaming", false));
            plugin.onEvent("ks.voice.state", map("state", "processing"));
            long now = System.currentTimeMillis();
            plugin.onEvent("ks.ha.entity.sensor.llm_tool_call", snap("Voice Satellite: Image Search", true, "what does a pangolin look like", now));
            Map<?, ?> page = (Map<?, ?>) JsonReader.parse(plugin.state.json());
            check("wide".equals(page.get("ahead")), "The helper's state reaches the page as the wide frame");
            check(Boolean.TRUE.equals(page.get("early")), "With the helper's entity there, the page knows panels are heard of ahead");
            plugin.onEvent("ks.ha.entity.sensor.llm_tool_call", map("status", "missing", "state", null, "attributes", map(), "time", 0));
            page = (Map<?, ?>) JsonReader.parse(plugin.state.json());
            check(Boolean.FALSE.equals(page.get("early")), "Helper missing: the page keeps to the safe zone");
            plugin.configure(map("framesEarly", true, "toolCallEntity", "sensor.my_tool_call"));
            check(host.calls.contains("unsubscribe ha.entity.sensor.llm_tool_call") && host.calls.contains("subscribe ha.entity.sensor.my_tool_call"),
                "Another entity named: follows that one instead");
            plugin.configure(map("framesEarly", false));
            check(host.calls.contains("unsubscribe ha.entity.sensor.my_tool_call"), "Off: lets it go");
            plugin.onEvent("ks.voice.skin", map("selected", false));
        }
        System.out.println(checks + " checks passed");
    }
}
