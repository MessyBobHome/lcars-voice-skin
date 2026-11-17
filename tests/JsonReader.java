// SPDX-License-Identifier: Apache-2.0
package kiosk.lcars;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** A small JSON reader, for the tests to read what the plugin writes. */
final class JsonReader {
    private final String text;
    private int pos;

    private JsonReader(String text, int pos) {
        this.text = text;
        this.pos = pos;
    }

    /** Parses one complete JSON value. Throws IllegalArgumentException on anything else. */
    static Object parse(String text) {
        JsonReader json = new JsonReader(text, 0);
        Object value = json.value(0);
        json.space();
        if (json.pos != text.length()) throw json.error("Trailing data");
        return value;
    }

    private IllegalArgumentException error(String message) {
        return new IllegalArgumentException(message + " at " + pos);
    }

    private void space() {
        while (pos < text.length()) {
            char c = text.charAt(pos);
            if (c != ' ' && c != '\n' && c != '\r' && c != '\t') break;
            pos++;
        }
    }

    private Object value(int depth) {
        if (depth > 200) throw error("Too deep");
        space();
        if (pos >= text.length()) throw error("Unexpected end");
        char c = text.charAt(pos);
        switch (c) {
            case '{': return object(depth);
            case '[': return array(depth);
            case '"': return string();
            case 't': return literal("true", Boolean.TRUE);
            case 'f': return literal("false", Boolean.FALSE);
            case 'n': return literal("null", null);
            default: return number();
        }
    }

    private Object literal(String word, Object value) {
        if (!text.startsWith(word, pos)) throw error("Unexpected token");
        pos += word.length();
        return value;
    }

    private Map<String, Object> object(int depth) {
        Map<String, Object> map = new LinkedHashMap<>();
        pos++;
        space();
        if (pos < text.length() && text.charAt(pos) == '}') { pos++; return map; }
        while (true) {
            space();
            if (pos >= text.length() || text.charAt(pos) != '"') throw error("Expected key");
            String key = string();
            space();
            if (pos >= text.length() || text.charAt(pos) != ':') throw error("Expected colon");
            pos++;
            map.put(key, value(depth + 1));
            space();
            if (pos >= text.length()) throw error("Unexpected end");
            char c = text.charAt(pos++);
            if (c == '}') return map;
            if (c != ',') throw error("Expected comma");
        }
    }

    private List<Object> array(int depth) {
        List<Object> list = new ArrayList<>();
        pos++;
        space();
        if (pos < text.length() && text.charAt(pos) == ']') { pos++; return list; }
        while (true) {
            list.add(value(depth + 1));
            space();
            if (pos >= text.length()) throw error("Unexpected end");
            char c = text.charAt(pos++);
            if (c == ']') return list;
            if (c != ',') throw error("Expected comma");
        }
    }

    private String string() {
        pos++;
        StringBuilder out = new StringBuilder();
        while (pos < text.length()) {
            char c = text.charAt(pos++);
            if (c == '"') return out.toString();
            if (c != '\\') { out.append(c); continue; }
            if (pos >= text.length()) break;
            char e = text.charAt(pos++);
            switch (e) {
                case '"': case '\\': case '/': out.append(e); break;
                case 'b': out.append('\b'); break;
                case 'f': out.append('\f'); break;
                case 'n': out.append('\n'); break;
                case 'r': out.append('\r'); break;
                case 't': out.append('\t'); break;
                case 'u':
                    if (pos + 4 > text.length()) throw error("Bad escape");
                    try {
                        out.append((char) Integer.parseInt(text.substring(pos, pos + 4), 16));
                    } catch (NumberFormatException ex) {
                        throw error("Bad escape");
                    }
                    pos += 4;
                    break;
                default: throw error("Bad escape");
            }
        }
        throw error("Unterminated string");
    }

    private Number number() {
        int start = pos;
        while (pos < text.length() && "+-0123456789.eE".indexOf(text.charAt(pos)) >= 0) pos++;
        if (start == pos) throw error("Unexpected token");
        String raw = text.substring(start, pos);
        try {
            if (raw.indexOf('.') < 0 && raw.indexOf('e') < 0 && raw.indexOf('E') < 0) {
                long value = Long.parseLong(raw);
                return value;
            }
            return Double.parseDouble(raw);
        } catch (NumberFormatException ex) {
            throw error("Bad number");
        }
    }
}
