// SPDX-License-Identifier: Apache-2.0
package kiosk.lcars;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Draw picture frames early, against a made-up Home Assistant. The messages are shaped as Home Assistant's
 * conversation websocket commands send them (conversation/chat_log/subscribe_index and conversation/chat_log/subscribe)
 * and as Kiosk Satellite hands subscription events to a plugin.
 */
public final class ConversationTest {
    static Map<String, Object> map(Object... pairs) {
        Map<String, Object> out = new LinkedHashMap<>();
        for (int i = 0; i < pairs.length; i += 2) out.put((String) pairs[i], pairs[i + 1]);
        return out;
    }

    /** The plugin's side: what was subscribed, and each frame asked for. */
    static final class Fake implements ConversationWatch.Link {
        final List<String> calls = new ArrayList<>();
        final List<String> frames = new ArrayList<>();
        String note = "";
        public void subscribe(String key, Map<String, Object> message) {
            calls.add("sub " + key + " " + (message.containsKey("conversation_id") ? message.get("conversation_id") : message.get("type")));
        }
        public void unsubscribe(String key) { calls.add("unsub " + key); }
        public void ahead(String kind) { frames.add(kind); }
        public void note(String line) { note = line; }
        String last() { return frames.isEmpty() ? "" : frames.get(frames.size() - 1); }
    }

    // Kiosk Satellite's subscription payloads.
    static Map<String, Object> event(Map<String, Object> event) { return map("type", "event", "event", event, "time", 0); }
    static Map<String, Object> tooLarge() { return map("type", "too_large", "time", 0); }

    // Home Assistant's chat log entries.
    static Map<String, Object> user(String text) { return map("role", "user", "content", text, "created", "2026-11-11T18:00:00Z"); }
    static Map<String, Object> call(String id, String tool, Map<String, Object> args) {
        return map("role", "assistant", "agent_id", "conversation.openai", "created", "2026-11-11T18:00:01Z",
            "tool_calls", Arrays.asList(map("tool_name", tool, "tool_args", args, "id", id, "external", false)));
    }
    static Map<String, Object> result(String id, String tool, Map<String, Object> data) {
        boolean error = data.containsKey("error");
        return map("role", "tool_result", "agent_id", "conversation.openai", "tool_call_id", id, "tool_name", tool,
            "result", map("data", data, "error", error), "tool_result", data, "created", "2026-11-11T18:00:02Z");
    }
    static Map<String, Object> answer(String text) { return map("role", "assistant", "agent_id", "conversation.openai", "content", text); }
    static Map<String, Object> chatLog(String id, Object... content) {
        List<Object> items = new ArrayList<>();
        items.add(map("role", "system", "content", ""));
        items.addAll(Arrays.asList(content));
        return map("conversation_id", id, "continue_conversation", false, "content", items, "created", "2026-11-11T18:00:00Z");
    }
    static Map<String, Object> created(String id, String text) {
        return event(map("conversation_id", id, "event_type", "created", "data", map("chat_log", chatLog(id, user(text)))));
    }
    static Map<String, Object> deleted(String id) { return event(map("conversation_id", id, "event_type", "deleted", "data", map())); }
    static Map<String, Object> added(String id, Map<String, Object> content) {
        return event(map("conversation_id", id, "event_type", "content_added", "data", map("content", content)));
    }
    static Map<String, Object> initial(Map<String, Object> chatLog) {
        return event(map("event_type", "initial_state", "data", chatLog));
    }

    // The tools' results, as Voice Satellite LLM Tools returns them.
    static Map<String, Object> images() {
        return map("query", "pangolin", "auto_display", true, "results", Arrays.asList(
            map("image_url", "https://example.org/pangolin.jpg", "title", "Pangolin", "thumbnail_url", "https://example.org/t.jpg")));
    }
    static Map<String, Object> videos() {
        return map("query", "mrbeast", "auto_play", true, "results", Arrays.asList(map("video_id", "abc", "title", "Video")));
    }
    static Map<String, Object> wiki(String thumbnail) {
        return map("title", "Harrison Ford", "summary", "American actor.", "featured_image", thumbnail);
    }
    static Map<String, Object> forecast() {
        return map("range", "tomorrow", "forecast", Arrays.asList(map("condition", "rainy", "temperature", 14)));
    }
    static Map<String, Object> web(String image) {
        return map("results", Arrays.asList(map("title", "Super Bowl", "url", "https://example.org", "snippet", "...")), "featured_image", image);
    }

    static int checks;
    static void check(boolean ok, String what) {
        checks++;
        if (!ok) throw new AssertionError(what);
        System.out.println("  ok  " + what);
    }

    /** A kiosk heard the words and Home Assistant created a conversation for them, a beat later. */
    static Fake turn(ConversationWatch watch, String id, String words) {
        return turn(watch, id, words, 1000);
    }
    static Fake turn(ConversationWatch watch, String id, String words, long at) {
        watch.newTurn();
        watch.heard(words, at);
        watch.onIndex(created(id, words), at + 120);
        return null;
    }

    public static void main(String[] args) {
        System.out.println("Matching the conversation to this kiosk");
        {
            Fake out = new Fake();
            ConversationWatch w = new ConversationWatch(out);
            w.want(true);
            check(out.calls.equals(Collections.singletonList("sub conversations conversation/chat_log/subscribe_index")),
                "Follows the list of conversations once the skin is picked");
            w.newTurn();
            w.heard("What does a pangolin look like?", 1000);
            w.onIndex(created("01A", "what does a pangolin look like"), 1150);
            check(out.calls.contains("sub conversation 01A") && "01A".equals(w.followed()),
                "Words heard first, conversation created 150 ms later: followed (case and punctuation ignored)");
            out.calls.clear();
            w.onIndex(created("01B", "turn off the kitchen lights"), 1300);
            check(out.calls.isEmpty(), "Another kiosk's conversation, other words: ignored");
        }
        {
            Fake out = new Fake();
            ConversationWatch w = new ConversationWatch(out);
            w.want(true);
            w.newTurn();
            w.onIndex(created("02A", "What's the weather tomorrow?"), 1000);
            w.heard("What's the weather tomorrow?", 1400);
            check(out.calls.contains("sub conversation 02A"), "Conversation created first, words heard 400 ms later: followed");
        }
        {
            Fake out = new Fake();
            ConversationWatch w = new ConversationWatch(out);
            w.want(true);
            w.newTurn();
            w.onIndex(created("03A", "what time is it"), 1000);
            w.heard("what time is it", 7000);
            check(!out.calls.contains("sub conversation 03A"), "Six seconds apart: not the same turn");
        }
        {
            Fake out = new Fake();
            ConversationWatch w = new ConversationWatch(out);
            w.want(true);
            w.newTurn();
            w.onIndex(created("04A", "tell me about harrison ford"), 1000);
            w.onIndex(created("04B", "tell me about harrison ford"), 1050);
            w.heard("Tell me about Harrison Ford.", 1100);
            check(w.followed() == null, "Two kiosks heard the same words at once: neither followed");
        }
        {
            Fake out = new Fake();
            ConversationWatch w = new ConversationWatch(out);
            w.want(true);
            turn(w, "05A", "show me a picture of a pangolin");
            w.onIndex(created("05B", "show me a picture of a pangolin"), 1300);
            w.onLog(added("05A", call("c1", "search_images", map("query", "pangolin"))), 1800);
            w.onLog(added("05A", result("c1", "search_images", images())), 2400);
            check("".equals(w.ahead()), "The same words from a second kiosk after following: the turn is left as it was");
        }

        System.out.println("Reading the results with Kiosk Satellite's rules");
        String[][] cases = {
            {"search_images", "images", "wide"},
            {"search_videos", "videos", "wide"},
            {"get_weather_forecast", "forecast", "card"},
            {"search_wikipedia", "wiki", "wide"},
            {"search_wikipedia", "wiki-none", "none"},
            {"search_web", "web", "wide"},
            {"search_web", "web-none", "none"},
            {"search_images", "error", "none"},
            {"HassTurnOn", "plain", "none"},
            {"show_entity_card", "card-entity", "none"},
            {"get_financial_data", "quote", "none"},
            {"voice_satellite_llm_tools_financial-data__get_financial_data", "quote", "card"},
        };
        for (String[] c : cases) {
            Map<String, Object> data;
            switch (c[1]) {
                case "images": data = images(); break;
                case "videos": data = videos(); break;
                case "forecast": data = forecast(); break;
                case "wiki": data = wiki("https://upload.wikimedia.org/ford.jpg"); break;
                case "wiki-none": data = wiki(null); break;
                case "web": data = web("https://example.org/sb.jpg"); break;
                case "web-none": data = web(null); break;
                case "error": data = map("error", "Brave search failed"); break;
                case "card-entity": data = map("success", true, "entities", Arrays.asList("camera.front_door")); break;
                case "quote": data = map("query_type", "stock", "symbol", "TSLA", "price", 251.2); break;
                default: data = map("success", true); break;
            }
            Fake out = new Fake();
            ConversationWatch w = new ConversationWatch(out);
            w.want(true);
            turn(w, "10A", "question");
            w.onLog(added("10A", call("c1", c[0], map())), 1500);
            check("".equals(w.ahead()), c[0] + " called: nothing drawn until its result");
            w.onLog(added("10A", result("c1", c[0], data)), 2100);
            check(c[2].equals(w.ahead()), c[0] + " with " + c[1] + " -> " + ("none".equals(c[2]) ? "nothing to show" : c[2] + " frame"));
        }
        {
            Fake out = new Fake();
            ConversationWatch w = new ConversationWatch(out);
            w.want(true);
            turn(w, "11A", "weather and a picture of rain");
            w.onLog(added("11A", call("c1", "get_weather_forecast", map("range", "today"))), 1500);
            w.onLog(added("11A", result("c1", "get_weather_forecast", forecast())), 1900);
            w.onLog(added("11A", call("c2", "search_images", map("query", "rain"))), 2300);
            w.onLog(added("11A", result("c2", "search_images", images())), 2800);
            check(out.frames.equals(Arrays.asList("card", "wide")), "A card, then a picture: the wide frame wins " + out.frames);
            w.onLog(added("11A", call("c3", "get_weather_forecast", map("range", "week"))), 3000);
            w.onLog(added("11A", result("c3", "get_weather_forecast", forecast())), 3200);
            check("wide".equals(w.ahead()), "A card after a picture leaves the wide frame");
            w.onLog(added("11A", answer("It's raining.")), 4000);
            check("wide".equals(w.ahead()), "The answer finishing keeps it for Kiosk Satellite's panel");
        }

        System.out.println("Messages Kiosk Satellite leaves out (over 30 KB)");
        {
            Fake out = new Fake();
            ConversationWatch w = new ConversationWatch(out);
            w.want(true);
            turn(w, "20A", "tell me about the eiffel tower");
            w.onLog(tooLarge(), 1300);
            check("".equals(w.ahead()), "The AI's instructions (too large, before any call): ignored");
            w.onLog(added("20A", call("c1", "search_wikipedia", map("query", "Eiffel Tower"))), 1600);
            w.onLog(tooLarge(), 2200);
            check("".equals(w.ahead()), "A Wikipedia result too large: left to Kiosk Satellite, as it may have no picture");
        }
        {
            Fake out = new Fake();
            ConversationWatch w = new ConversationWatch(out);
            w.want(true);
            turn(w, "21A", "show me pictures of sunsets");
            w.onLog(added("21A", call("c1", "search_images", map("query", "sunsets"))), 1600);
            w.onLog(tooLarge(), 2200);
            check("wide".equals(w.ahead()), "An image search result too large: it found pictures, so the wide frame");
        }

        System.out.println("Following late, and follow-up turns");
        {
            Fake out = new Fake();
            ConversationWatch w = new ConversationWatch(out);
            w.want(true);
            turn(w, "30A", "what does a pangolin look like");
            w.onLog(initial(chatLog("30A", user("what does a pangolin look like"),
                call("c1", "search_images", map("query", "pangolin")), result("c1", "search_images", images()))), 2500);
            check("wide".equals(w.ahead()), "Subscribed after the result: the catch-up copy of the log has it");
        }
        {
            Fake out = new Fake();
            ConversationWatch w = new ConversationWatch(out);
            w.want(true);
            turn(w, "31A", "what does a pangolin look like");
            w.onLog(added("31A", call("c1", "search_images", map())), 1500);
            w.onLog(added("31A", result("c1", "search_images", images())), 2000);
            check("wide".equals(w.ahead()), "First turn: wide frame");
            // The follow-up, without the wake word, in the same conversation.
            w.newTurn();
            check("".equals(w.ahead()), "Listening again clears it");
            w.heard("and what's the weather tomorrow", 20000);
            w.onLog(added("31A", user("And what's the weather tomorrow?")), 20100);
            w.onLog(added("31A", call("c2", "get_weather_forecast", map("range", "tomorrow"))), 20600);
            w.onLog(added("31A", result("c2", "get_weather_forecast", forecast())), 21000);
            check("card".equals(w.ahead()) && out.calls.stream().filter(s -> s.startsWith("sub conversation ")).count() == 1,
                "Follow-up in the same conversation: matched by its words, no new subscription, card frame");
            w.newTurn();
            w.onLog(added("31A", user("And a video of one?")), 40000);
            w.heard("and a video of one", 40200);
            w.onLog(added("31A", call("c3", "search_videos", map("query", "pangolin"))), 40500);
            w.onLog(added("31A", result("c3", "search_videos", videos())), 40700);
            check("wide".equals(w.ahead()), "Words reaching the log before they're heard here: still matched, wide frame");
            w.newTurn();
            w.onLog(added("31A", user("show me a picture of the moon")), 60000);
            w.onLog(added("31A", call("c4", "search_images", map())), 60500);
            w.onLog(added("31A", result("c4", "search_images", images())), 61000);
            check("".equals(w.ahead()), "A turn in the log that this kiosk didn't hear: ignored");
            w.onIndex(deleted("31A"), 400000);
            check(out.calls.contains("unsub conversation") && w.followed() == null, "Conversation deleted: let go");
        }
        {
            Fake out = new Fake();
            ConversationWatch w = new ConversationWatch(out);
            w.want(true);
            turn(w, "32A", "what does a pangolin look like");
            w.newTurn();
            w.onLog(added("32A", result("c1", "search_images", images())), 30000);
            check("".equals(w.ahead()), "A result arriving after the kiosk moved on to a new turn: ignored");
            turn(w, "32B", "what's the weather", 50000);
            check(out.calls.contains("unsub conversation") && "32B".equals(w.followed()), "A new conversation replaces the old one");
        }

        System.out.println("Access and the setting");
        {
            Fake out = new Fake();
            ConversationWatch w = new ConversationWatch(out);
            w.want(true);
            w.refused(ConversationWatch.INDEX, "unauthorized: Unauthorized");
            check(!w.on() && out.note.contains("won't share"), "Refused (no admin access): stops, and says so");
            turn(w, "40A", "what does a pangolin look like");
            check(w.followed() == null, "Refused: turns are left as they were");
        }
        {
            Fake out = new Fake();
            ConversationWatch w = new ConversationWatch(out);
            w.want(true);
            turn(w, "41A", "what does a pangolin look like");
            w.onLog(added("41A", call("c1", "search_images", map())), 1500);
            w.onLog(added("41A", result("c1", "search_images", images())), 2000);
            w.want(false);
            check(out.calls.contains("unsub conversations") && out.calls.contains("unsub conversation") && "".equals(w.ahead()),
                "Setting off (or the skin unpicked): lets go of both, frame cleared");
        }

        System.out.println("In the plugin");
        {
            LcarsTest.Host host = new LcarsTest.Host();
            LcarsPlugin plugin = new LcarsPlugin();
            plugin.start(host, map("earlyFrames", "Conversation log"));
            plugin.onEvent("ks.voice.skin", map("selected", true));
            check(host.calls.contains("ha conversations"), "Skin picked: the list of conversations is followed");
            plugin.onEvent("ks.voice.state", map("state", "listening"));
            plugin.onEvent("ks.voice.text", map("command", "What does a pangolin look like?", "answer", "", "tools", Collections.emptyList(), "streaming", false));
            plugin.onEvent("ks.voice.state", map("state", "processing"));
            plugin.onEvent("ks.ha.subscription.conversations", created("50A", "what does a pangolin look like"));
            check(host.calls.contains("ha conversation"), "Words heard and the conversation created: its log is followed");
            plugin.onEvent("ks.ha.subscription.conversation", added("50A", call("c1", "search_images", map("query", "pangolin"))));
            plugin.onEvent("ks.ha.subscription.conversation", added("50A", result("c1", "search_images", images())));
            Map<?, ?> page = (Map<?, ?>) JsonReader.parse(plugin.state.json());
            check("wide".equals(page.get("ahead")) && ((List<?>) page.get("tools")).isEmpty(),
                "The page hears of the wide frame before any action is reported");
            plugin.onEvent("ks.voice.state", map("state", "listening"));
            page = (Map<?, ?>) JsonReader.parse(plugin.state.json());
            check("".equals(page.get("ahead")), "Next turn: cleared");
            plugin.configure(map("earlyFrames", "Off"));
            check(host.calls.contains("ha-off conversations"), "Setting off: let go");
        }
        System.out.println(checks + " checks passed");
    }
}
