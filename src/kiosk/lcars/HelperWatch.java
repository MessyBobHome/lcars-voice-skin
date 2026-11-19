// SPDX-License-Identifier: Apache-2.0
package kiosk.lcars;

import java.util.Calendar;
import java.util.Locale;
import java.util.Map;
import java.util.TimeZone;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Draw picture frames early, from LLM Tool Call Helper. The helper is a small Home Assistant integration whose entity
 * (sensor.llm_tool_call) changes as soon as an AI conversation agent's tool returns, seconds before the answer is
 * finished and Kiosk Satellite shows its panel:
 *
 * <ul>
 * <li>state: the LLM API the tool belongs to, such as "Voice Satellite: Image Search";
 * <li>display: whether the result has something Kiosk Satellite puts in a panel;
 * <li>words: what was said to start that turn;
 * <li>time: when the result came back.
 * </ul>
 *
 * One entity serves every speaker in the house, so a change is this kiosk's only when its words are the ones heard
 * here this turn. It's also only taken when its time is newer than the last one taken and within 30 seconds of the
 * kiosk's clock, so a state sent again (after a reconnect, or when the plugin starts) never draws a frame. Not
 * thread-safe: the plugin calls it under its lock.
 */
final class HelperWatch {
    interface Link {
        /** The frame for Kiosk Satellite's coming panel: "wide", "card", "none" (nothing to show) or "" (no word). */
        void ahead(String kind);
        /** A line for the plugin's status, or "" when all is well. */
        void note(String line);
    }

    static final long RECENT_MS = 30_000;
    /** API names whose panel is a card: the weather and quotes. Anything else with something to show is a picture. */
    static final Pattern CARD = Pattern.compile("weather|forecast|financial|stock", Pattern.CASE_INSENSITIVE);
    private static final Pattern TIME = Pattern.compile(
        "(\\d{4})-(\\d{2})-(\\d{2})T(\\d{2}):(\\d{2}):(\\d{2})(?:\\.(\\d{1,9}))?(Z|([+-])(\\d{2}):?(\\d{2}))?");

    private final Link link;
    private boolean ready;
    private String heard;
    private long taken = Long.MIN_VALUE;
    /** The latest snapshot, kept in case it arrives before the words are heard. */
    private Map<?, ?> latest;
    private String ahead = "";

    HelperWatch(Link link) {
        this.link = link;
    }

    void newTurn() {
        heard = null;
        setAhead("");
    }

    void heard(String words, long now) {
        String text = normal(words);
        if (text.isEmpty() || text.equals(heard)) return;
        heard = text;
        setAhead("");
        if (latest != null) take(latest, now);
    }

    /** A snapshot of the helper's entity, as Kiosk Satellite delivers it. */
    void onState(Map<?, ?> snapshot, long now) {
        Object status = snapshot.get("status");
        // The entity is there: "unknown" until the first tool call.
        ready = status == null || "available".equals(status) || "unknown".equals(status);
        if ("missing".equals(status)) {
            link.note("Optional: install LLM Tool Call Helper (github.com/MessyBobHome/llm-tool-call-helper) in Home Assistant to draw picture frames early");
            return;
        }
        if (ready) link.note("");
        latest = snapshot;
        take(snapshot, now);
    }

    private void take(Map<?, ?> snapshot, long now) {
        if (heard == null) return;
        Object state = snapshot.get("state");
        Map<?, ?> a = snapshot.get("attributes") instanceof Map ? (Map<?, ?>) snapshot.get("attributes") : null;
        if (!(state instanceof String) || a == null) return;
        if (!heard.equals(normal(a.get("words") instanceof String ? (String) a.get("words") : ""))) return;
        long time = parseTime(a.get("time"));
        if (time == Long.MIN_VALUE || time <= taken || Math.abs(now - time) > RECENT_MS) return;
        taken = time;
        // "none": a tool returned with nothing to show. Within a turn a card beats that, and the wide frame a card.
        String kind = !Boolean.TRUE.equals(a.get("display")) ? "none"
            : CARD.matcher((String) state).find() ? "card" : "wide";
        if (rank(kind) > rank(ahead)) setAhead(kind);
    }

    /** Whether the helper's entity is there, so a turn without its word has no panel coming. */
    boolean ready() {
        return ready;
    }

    String ahead() {
        return ahead;
    }

    private void setAhead(String kind) {
        if (kind.equals(ahead)) return;
        ahead = kind;
        link.ahead(kind);
    }

    /** Milliseconds since 1970 from an ISO 8601 time such as 2026-11-11T18:42:07.315+00:00, or MIN_VALUE. */
    static long parseTime(Object value) {
        if (!(value instanceof String)) return Long.MIN_VALUE;
        Matcher m = TIME.matcher(((String) value).trim());
        if (!m.matches()) return Long.MIN_VALUE;
        Calendar c = Calendar.getInstance(TimeZone.getTimeZone("UTC"));
        c.clear();
        c.set(Integer.parseInt(m.group(1)), Integer.parseInt(m.group(2)) - 1, Integer.parseInt(m.group(3)),
            Integer.parseInt(m.group(4)), Integer.parseInt(m.group(5)), Integer.parseInt(m.group(6)));
        long ms = c.getTimeInMillis();
        if (m.group(7) != null) ms += Integer.parseInt((m.group(7) + "00").substring(0, 3));
        if (m.group(9) != null) {
            long offset = (Integer.parseInt(m.group(10)) * 60L + Integer.parseInt(m.group(11))) * 60_000L;
            ms -= "+".equals(m.group(9)) ? offset : -offset;
        }
        return ms;
    }

    /** How much room a frame takes: a picture's more than a card's, and a card's more than none. */
    static int rank(String kind) {
        return "wide".equals(kind) ? 3 : "card".equals(kind) ? 2 : "none".equals(kind) ? 1 : 0;
    }

    /** Words as compared: lower case, letters and digits only, single spaces. */
    static String normal(String words) {
        if (words == null) return "";
        return words.toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{N}]+", " ").trim();
    }
}
