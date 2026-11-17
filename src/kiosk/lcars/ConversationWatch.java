// SPDX-License-Identifier: Apache-2.0
package kiosk.lcars;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Draw picture frames early. Kiosk Satellite reads Home Assistant's conversation log once the answer is finished, and
 * only then shows its picture or weather panel. Home Assistant adds each tool call and each tool result to that log as
 * it happens, so following the log tells what Kiosk Satellite will show while the answer is still being written.
 *
 * <ol>
 * <li>While the skin is picked, it follows the list of conversations, which says when one is created or deleted.
 * <li>A new conversation carries the words it began with. Matched with the words Kiosk Satellite heard on this kiosk,
 * within a few seconds either way, it is this kiosk's turn, and that conversation's log is followed. A follow-up turn
 * in the same conversation is matched the same way, by the words it adds.
 * <li>Each tool result in the turn is read with Kiosk Satellite's own rules for its panels. A result it would show
 * makes the frame: a card for the weather or a quote, the wide frame for pictures and videos.
 * </ol>
 *
 * Anything unclear (no access, two kiosks hearing the same words, a result too large to be passed on) leaves the turn
 * as it was: the frame follows the actions Kiosk Satellite reports. Not thread-safe: the plugin calls it under its lock.
 */
final class ConversationWatch {
    /** What it asks of the plugin. */
    interface Link {
        /** Starts a Home Assistant subscription under the key. Refusals come back through {@link #refused}. */
        void subscribe(String key, Map<String, Object> message);
        void unsubscribe(String key);
        /** The frame for Kiosk Satellite's coming panel: "wide", "card", "none" (nothing to show) or "" (no word). */
        void ahead(String kind);
        /** A line for the plugin's status, or "" when all is well. */
        void note(String line);
    }

    static final String INDEX = "conversations", LOG = "conversation";
    /** How far apart the words Kiosk Satellite heard and the new conversation can be and still be the same turn. */
    static final long MATCH_MS = 5000;

    private final Link link;
    private boolean on, indexAsked;
    /** The conversation followed, or null. */
    private String followed;
    /** The words heard this turn, normalized, and when; null until heard. */
    private String heard;
    private long heardAt;
    /** Whether the followed conversation is this turn's, and whether the turn was left to Kiosk Satellite. */
    private boolean matched, unsure;
    /** Conversations created lately: id, words and when. */
    private final List<Object[]> created = new ArrayList<>();
    /** The followed conversation's latest words from the user, normalized, and when they came. */
    private String lastUser;
    private long lastUserAt;
    /** This turn's tool calls without a result yet: id to tool name, in order. */
    private final Map<String, String> pending = new LinkedHashMap<>();
    private String ahead = "";

    ConversationWatch(Link link) {
        this.link = link;
    }

    /** Follows the list of conversations while wanted (the skin picked and the setting on), and lets go otherwise. */
    void want(boolean want) {
        if (want == on) return;
        on = want;
        if (want) {
            indexAsked = true;
            Map<String, Object> message = new HashMap<>();
            message.put("type", "conversation/chat_log/subscribe_index");
            link.subscribe(INDEX, message);
            link.note("");
        } else {
            if (indexAsked) link.unsubscribe(INDEX);
            indexAsked = false;
            drop();
            created.clear();
            newTurn();
            link.note("");
        }
    }

    boolean on() {
        return on;
    }

    /** Home Assistant refused a subscription, or ended it after a reconnect. */
    void refused(String key, String error) {
        if (INDEX.equals(key)) {
            indexAsked = false;
            on = false;
            drop();
            link.note("Can't draw picture frames early: Home Assistant won't share its conversations (" + error + ")");
        } else if (LOG.equals(key)) {
            followed = null;
            matched = false;
        }
    }

    /** A new turn: the kiosk is listening again. */
    void newTurn() {
        heard = null;
        heardAt = 0;
        matched = false;
        unsure = false;
        pending.clear();
        setAhead("");
    }

    /** The words Kiosk Satellite heard this turn. */
    void heard(String words, long now) {
        if (!on) return;
        String text = normal(words);
        if (text.isEmpty() || text.equals(heard)) return;
        heard = text;
        heardAt = now;
        matched = false;
        unsure = false;
        pending.clear();
        setAhead("");
        // A follow-up in the conversation already followed.
        if (followed != null && text.equals(lastUser) && Math.abs(now - lastUserAt) <= MATCH_MS) {
            matched = true;
            return;
        }
        prune(now);
        String id = null;
        for (Object[] entry : created) {
            if (!text.equals(entry[1])) continue;
            if (id != null) {
                // Two kiosks heard the same words at once: this turn is left as it was.
                unsure = true;
                return;
            }
            id = (String) entry[0];
        }
        if (id != null) follow(id);
    }

    /** An event from the list of conversations. */
    void onIndex(Map<?, ?> payload, long now) {
        if (!on) return;
        Object type = payload.get("type");
        if ("ended".equals(type)) {
            Object error = payload.get("error");
            refused(INDEX, error instanceof Map ? String.valueOf(((Map<?, ?>) error).get("message")) : "ended");
            return;
        }
        if (!"event".equals(type) || !(payload.get("event") instanceof Map)) return;
        Map<?, ?> event = (Map<?, ?>) payload.get("event");
        Object kind = event.get("event_type"), id = event.get("conversation_id");
        if (!(id instanceof String)) return;
        if ("deleted".equals(kind)) {
            if (id.equals(followed)) drop();
            return;
        }
        if (!"created".equals(kind)) return;
        Map<?, ?> data = map(event.get("data"));
        String text = normal(lastUserWords(list(map(data.get("chat_log")).get("content"))));
        if (text.isEmpty()) return;
        prune(now);
        created.add(new Object[] {id, text, now});
        if (heard == null || !text.equals(heard) || Math.abs(now - heardAt) > MATCH_MS || unsure) return;
        if (matched && !id.equals(followed)) {
            // A second conversation with the same words: another kiosk heard them too.
            unsure = true;
            matched = false;
            setAhead("");
            return;
        }
        follow((String) id);
    }

    /** An event from the followed conversation's log. */
    void onLog(Map<?, ?> payload, long now) {
        if (!on || followed == null) return;
        Object type = payload.get("type");
        if ("too_large".equals(type)) {
            tooLarge();
            return;
        }
        if ("ended".equals(type)) {
            followed = null;
            matched = false;
            return;
        }
        if (!"event".equals(type) || !(payload.get("event") instanceof Map)) return;
        Map<?, ?> event = (Map<?, ?>) payload.get("event");
        Object kind = event.get("event_type");
        Map<?, ?> data = map(event.get("data"));
        if ("deleted".equals(kind)) {
            drop();
        } else if ("initial_state".equals(kind)) {
            // Caught up on what happened before the log was followed: this turn starts after the last words.
            List<?> content = list(data.get("content"));
            int start = 0;
            for (int i = content.size() - 1; i >= 0; i--) {
                if ("user".equals(map(content.get(i)).get("role"))) {
                    start = i + 1;
                    break;
                }
            }
            for (int i = start; i < content.size(); i++) add(map(content.get(i)), now);
        } else if ("content_added".equals(kind)) {
            add(map(data.get("content")), now);
        }
    }

    /** One entry of the log. */
    private void add(Map<?, ?> content, long now) {
        Object role = content.get("role");
        if ("user".equals(role)) {
            lastUser = normal(content.get("content") instanceof String ? (String) content.get("content") : "");
            lastUserAt = now;
            pending.clear();
            if (heard != null && heard.equals(lastUser) && Math.abs(now - heardAt) <= MATCH_MS && !unsure) {
                matched = true;
            } else {
                // Someone else's turn in this conversation, or a turn not heard here.
                matched = false;
            }
            return;
        }
        if (!matched || unsure) return;
        if ("assistant".equals(role)) {
            for (Object call : list(content.get("tool_calls"))) {
                Map<?, ?> c = map(call);
                Object name = c.get("tool_name") != null ? c.get("tool_name") : c.get("name");
                if (name == null || Boolean.TRUE.equals(c.get("external"))) continue;
                pending.put(String.valueOf(c.get("id")), String.valueOf(name));
            }
        } else if ("tool_result".equals(role)) {
            String id = String.valueOf(content.get("tool_call_id"));
            Object name = content.get("tool_name");
            String tool = name != null ? String.valueOf(name) : pending.get(id);
            pending.remove(id);
            Object result = content.get("tool_result") != null ? content.get("tool_result") : content.get("result");
            String kind = panelFor(tool == null ? "" : tool, result);
            raise(kind.isEmpty() ? "none" : kind);
        }
    }

    /**
     * Kiosk Satellite left out an entry over its size limit. While a tool call waits for its result, that was the
     * result: a picture, video or weather tool that returns that much has found something to show. Other tools may
     * return a lot with no picture, so those turns are left as they were.
     */
    private void tooLarge() {
        if (!matched || unsure || pending.isEmpty()) return;
        Iterator<Map.Entry<String, String>> first = pending.entrySet().iterator();
        String tool = first.next().getValue();
        first.remove();
        String name = tool.toLowerCase(Locale.ROOT);
        if (name.endsWith("search_images") || name.endsWith("search_videos")) raise("wide");
        else if (name.endsWith("get_weather_forecast")) raise("card");
    }

    /**
     * The frame for the panel Kiosk Satellite makes of a tool result, by its rules: a forecast or a quote makes a card,
     * images, videos and a featured image (Wikipedia's, or a web search's) need the wide frame, anything else none.
     */
    static String panelFor(String tool, Object result) {
        if (!(result instanceof Map)) return "";
        Map<?, ?> data = (Map<?, ?>) result;
        Object error = data.get("error");
        if (error != null && !Boolean.FALSE.equals(error)) return "";
        if (tool.endsWith("get_weather_forecast") && data.get("forecast") != null) return "card";
        if (tool.contains("financial-data__get_financial_data") && data.get("query_type") != null) return "card";
        for (Object item : list(data.get("results"))) {
            Map<?, ?> r = map(item);
            if (r.get("video_id") != null || r.get("image_url") != null) return "wide";
        }
        Object featured = data.get("featured_image");
        if (featured instanceof String && !((String) featured).isEmpty()) return "wide";
        return "";
    }

    /** A frame is only ever raised within a turn: nothing to show, then a card, then the wide frame. */
    private void raise(String kind) {
        if (rank(kind) > rank(ahead)) setAhead(kind);
    }

    static int rank(String kind) {
        return "wide".equals(kind) ? 3 : "card".equals(kind) ? 2 : "none".equals(kind) ? 1 : 0;
    }

    private void setAhead(String kind) {
        if (kind.equals(ahead)) return;
        ahead = kind;
        link.ahead(kind);
    }

    String ahead() {
        return ahead;
    }

    String followed() {
        return followed;
    }

    private void follow(String id) {
        matched = true;
        pending.clear();
        if (id.equals(followed)) return;
        if (followed != null) link.unsubscribe(LOG);
        followed = id;
        lastUser = heard;
        lastUserAt = heardAt;
        Map<String, Object> message = new HashMap<>();
        message.put("type", "conversation/chat_log/subscribe");
        message.put("conversation_id", id);
        link.subscribe(LOG, message);
    }

    private void drop() {
        if (followed != null) link.unsubscribe(LOG);
        followed = null;
        matched = false;
        lastUser = null;
        pending.clear();
    }

    private void prune(long now) {
        created.removeIf(entry -> Math.abs(now - (Long) entry[2]) > MATCH_MS);
    }

    /** Words compared without case, punctuation or spacing, as speech-to-text writes them either way. */
    static String normal(String words) {
        if (words == null) return "";
        return words.toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{N}]+", " ").trim();
    }

    private static String lastUserWords(List<?> content) {
        for (int i = content.size() - 1; i >= 0; i--) {
            Map<?, ?> item = map(content.get(i));
            if ("user".equals(item.get("role")) && item.get("content") instanceof String) return (String) item.get("content");
        }
        return "";
    }

    private static Map<?, ?> map(Object value) {
        return value instanceof Map ? (Map<?, ?>) value : java.util.Collections.emptyMap();
    }

    private static List<?> list(Object value) {
        return value instanceof List ? (List<?>) value : java.util.Collections.emptyList();
    }
}
