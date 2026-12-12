// SPDX-License-Identifier: Apache-2.0
package kiosk.lcars;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import me.jxl.kiosk.plugins.PluginHost;

/**
 * Custom fonts: the fonts in the lcars_fonts folder of Home Assistant's config, which the LCARS Fonts integration
 * lists and hands out a piece at a time over Kiosk Satellite's own signed-in connection. The picked font is downloaded
 * once into the plugin's storage and used from there, so it keeps working while Home Assistant is away, and only
 * downloaded again when its contents change.
 *
 * Plain Java with no Android, so the tests run it against a Home Assistant of their own. One look at a time: a look
 * asked for while one is underway runs once it ends, with the latest choice.
 */
final class HaFonts {
    /** The Font setting's choice for the first font in Home Assistant, and the start of a named font's choice. */
    static final String CHOICE = "Custom", PREFIX = "ha:";
    /** The integration's folder, as Home Assistant users see it. */
    static final String FOLDER = "lcars_fonts";
    /** Bigger than any font LCARS needs, so a wrong file can't fill the kiosk. The integration has the same limit. */
    static final int MAX_BYTES = 2 * 1024 * 1024;
    /** Pieces are asked for this far apart, so a big font stays well inside Kiosk Satellite's 20 commands a second. */
    static final long PIECE_GAP_MS = 100;
    /** When Kiosk Satellite is busy, a piece is asked for again after this, up to this many times. */
    static final long BUSY_MS = 1000;
    static final int BUSY_TRIES = 10;

    /** What a look found. */
    enum Result {
        /** The picked font is ready, just downloaded. */
        NEW,
        /** The picked font is ready, unchanged. */
        READY,
        /** A built-in font is picked: Home Assistant's fonts were listed, and nothing was downloaded. */
        LISTED,
        /** There are no fonts in the folder. */
        NONE,
        /** The picked font isn't in the folder any more. */
        GONE,
        /** The picked font isn't one LCARS can use. */
        BAD,
        /** LCARS Fonts isn't installed in Home Assistant. */
        MISSING,
        /** LCARS Fonts is installed but not added under Devices & services. */
        NOT_ADDED,
        /** Home Assistant didn't answer, or Kiosk Satellite isn't connected to it. */
        UNREACHABLE
    }

    /** A font in Home Assistant's folder. */
    static final class Listed {
        final String file, name, stamp;
        final long size;

        Listed(String file, String name, long size, String stamp) {
            this.file = file;
            this.name = name;
            this.size = size;
            this.stamp = stamp;
        }

        String choice() {
            return PREFIX + file;
        }
    }

    /** Sends a WebSocket command over Kiosk Satellite's connection to Home Assistant: host.haCall. */
    interface Ha {
        void call(Map<String, Object> message, PluginHost.CommandCallback callback);
    }

    /** Runs a task after a delay, off the caller's thread. */
    interface Later {
        void run(Runnable task, long delayMs);
    }

    /** Hears how a look ended. */
    interface Done {
        void looked(Result result);
    }

    private final File dir;
    private final Ha ha;
    private final Later later;

    /** The copy in storage: its file name, display name and stamp in Home Assistant. Guarded by this. */
    private String file = "", name = "", stamp = "";
    private File copy;
    /** What Home Assistant listed last, and the files it left out, as "name (why)". Guarded by this. */
    private List<Listed> listed = Collections.emptyList();
    private List<String> skipped = Collections.emptyList();
    /** The look underway, the choice to look for once it ends, and who's waiting to hear. Guarded by this. */
    private boolean looking;
    private String again;
    private List<Done> waiting = new ArrayList<>(), waitingAgain = new ArrayList<>();
    private int look;
    private volatile boolean stopped;
    /** The font that a look found to be unusable, so the plugin page can name it. Guarded by this. */
    private String badName = "";

    /** Keeps its copy in a folder of its own under the plugin's storage, or none (null) where there's no storage. */
    HaFonts(File storage, Ha ha, Later later) {
        dir = storage == null ? null : new File(storage, "font");
        this.ha = ha;
        this.later = later;
        load();
    }

    /** Whether a Font choice is one of Home Assistant's. */
    static boolean custom(String choice) {
        return CHOICE.equals(choice) || choice != null && choice.startsWith(PREFIX) && choice.length() > PREFIX.length();
    }

    /** The copy from an earlier session, if it's still whole. */
    private synchronized void load() {
        if (dir == null) return;
        File meta = new File(dir, "font.txt"), bin = new File(dir, "font.bin");
        if (!meta.isFile() || !bin.isFile()) return;
        try {
            String[] lines = new String(read(new FileInputStream(meta), 4096), StandardCharsets.UTF_8).split("\n", -1);
            if (lines.length != 3 || lines[0].isEmpty() || !lines[2].matches("[0-9a-f]{16}")) return;
            if (!isFont(read(new FileInputStream(bin), 4))) return;
            file = lines[0];
            name = lines[1];
            stamp = lines[2];
            copy = bin;
        } catch (IOException unreadable) {
            forget();
        }
    }

    /** The fonts Home Assistant listed last: empty until a list works. */
    synchronized List<Listed> listed() {
        return listed;
    }

    /** The files LCARS Fonts left out last, as "name (why)". */
    synchronized List<String> skipped() {
        return skipped;
    }

    /** The name of the font found unusable, for the page. */
    synchronized String badName() {
        return badName;
    }

    /** The file to serve, or null. */
    synchronized File file() {
        return copy != null && copy.isFile() ? copy : null;
    }

    /** The copy's name, such as Helvetica Ultra Compressed, or empty. */
    synchronized String name() {
        return file() != null ? name : "";
    }

    /**
     * The stamp of the copy if it's the font this choice uses, or empty. Changes whenever the font does, so the page
     * loads the new one. Custom takes whichever font was kept, for while Home Assistant is away.
     */
    synchronized String stampFor(String choice) {
        if (file() == null || !custom(choice)) return "";
        if (CHOICE.equals(choice)) {
            Listed first = listed.isEmpty() ? null : listed.get(0);
            return first == null || first.file.equals(file) ? stamp : "";
        }
        return choice.substring(PREFIX.length()).equals(file) ? stamp : "";
    }

    /** The font's type, for serving it. */
    synchronized String mime() {
        String n = file.toLowerCase(Locale.ROOT);
        return n.endsWith(".ttf") ? "font/ttf" : n.endsWith(".woff2") ? "font/woff2" : n.endsWith(".woff") ? "font/woff" : "font/otf";
    }

    /**
     * Lists Home Assistant's fonts, then downloads the one the choice uses if it's new or changed. A built-in choice
     * only lists them, for the picker. Done hears once, on whichever thread the last answer came on.
     */
    void look(String choice, Done done) {
        synchronized (this) {
            if (looking) {
                again = choice;
                if (done != null) waitingAgain.add(done);
                return;
            }
            if (done != null) waiting.add(done);
            looking = true;
        }
        list(choice, 0);
    }

    /** Ends any look underway, for the plugin stopping. Any thread. */
    void stop() {
        stopped = true;
    }

    private void list(String choice, int tries) {
        int current;
        synchronized (this) { current = ++look; }
        Map<String, Object> message = new HashMap<>();
        message.put("type", "lcars_fonts/list");
        send(message, (ok, data, error) -> {
            if (!ok) {
                end(current, failure(data));
                return;
            }
            List<Listed> found = new ArrayList<>();
            List<String> left = new ArrayList<>();
            Map<?, ?> result = data instanceof Map ? (Map<?, ?>) data : Collections.emptyMap();
            if (result.get("fonts") instanceof List) {
                for (Object each : (List<?>) result.get("fonts")) {
                    Listed font = listed(each);
                    if (font != null) found.add(font);
                }
            }
            if (result.get("skipped") instanceof List) {
                for (Object each : (List<?>) result.get("skipped")) {
                    if (!(each instanceof Map)) continue;
                    Object f = ((Map<?, ?>) each).get("file"), why = ((Map<?, ?>) each).get("reason");
                    if (f instanceof String) left.add(f + " (" + reason(why) + ")");
                }
            }
            Listed target;
            Result now;
            synchronized (this) {
                listed = Collections.unmodifiableList(found);
                skipped = Collections.unmodifiableList(left);
                target = custom(choice) ? target(choice, found) : null;
                now = settle(choice, found, target);
            }
            // Ended outside the lock: whoever hears may take a lock of its own.
            if (now != null) {
                end(current, now);
                return;
            }
            piece(current, choice, target, new ByteArrayOutputStream((int) target.size), 0, tries);
        });
    }

    /**
     * What a list means for the choice without downloading anything, or null if its font must be downloaded. Called
     * under the lock.
     */
    private Result settle(String choice, List<Listed> found, Listed target) {
        if (!custom(choice)) return Result.LISTED;
        if (target == null) {
            boolean gone = choice.startsWith(PREFIX) && choice.substring(PREFIX.length()).equals(file);
            if (gone || found.isEmpty()) forget();
            return found.isEmpty() && CHOICE.equals(choice) ? Result.NONE : Result.GONE;
        }
        if (target.stamp.equals(stamp) && file() != null) {
            // The same font, perhaps renamed: kept as it is, under its new name.
            if (!target.file.equals(file) || !target.name.equals(name)) {
                file = target.file;
                name = target.name;
                try {
                    writeMeta();
                } catch (IOException ignored) {
                    // The copy still works; the next session finds it by its stamp again.
                }
            }
            return Result.READY;
        }
        if (target.size <= 0 || target.size > MAX_BYTES) {
            badName = target.name;
            return Result.BAD;
        }
        return null;
    }

    /** The font a choice uses among those listed, or null. */
    private static Listed target(String choice, List<Listed> found) {
        if (CHOICE.equals(choice)) return found.isEmpty() ? null : found.get(0);
        String wanted = choice.substring(PREFIX.length());
        for (Listed each : found) if (each.file.equals(wanted)) return each;
        return null;
    }

    /** Asks for the next piece of the font; once all are here, keeps it. */
    private void piece(int current, String choice, Listed target, ByteArrayOutputStream bytes, int busy, int tries) {
        if (stopped || !live(current)) return;
        int offset = bytes.size();
        Map<String, Object> message = new HashMap<>();
        message.put("type", "lcars_fonts/read");
        message.put("file", target.file);
        message.put("offset", offset);
        try {
            ha.call(message, (ok, data, error) -> {
                if (!live(current)) return;
                if (!ok) {
                    // Gone or changed since it was listed: list again, once.
                    if ("not_found".equals(code(data)) && tries == 0) {
                        list(choice, 1);
                    } else {
                        end(current, failure(data));
                    }
                    return;
                }
                Map<?, ?> result = data instanceof Map ? (Map<?, ?>) data : Collections.emptyMap();
                byte[] got = Base64.decode(result.get("data"));
                boolean same = target.stamp.equals(result.get("stamp")) && number(result.get("size")) == target.size
                    && number(result.get("offset")) == offset;
                if (!same || got == null) {
                    if (tries == 0) list(choice, 1); else end(current, Result.UNREACHABLE);
                    return;
                }
                bytes.write(got, 0, got.length);
                if (bytes.size() < target.size && got.length > 0) {
                    later.run(() -> piece(current, choice, target, bytes, 0, tries), PIECE_GAP_MS);
                    return;
                }
                keep(current, target, bytes.toByteArray());
            });
        } catch (IllegalStateException busyNow) {
            // Kiosk Satellite's limit on commands: a little later.
            if (busy < BUSY_TRIES) {
                later.run(() -> piece(current, choice, target, bytes, busy + 1, tries), BUSY_MS);
            } else {
                end(current, Result.UNREACHABLE);
            }
        } catch (RuntimeException unavailable) {
            end(current, Result.UNREACHABLE);
        }
    }

    /** Stores a downloaded font: under a temporary name first, so a cut write never leaves half a font in use. */
    private void keep(int current, Listed target, byte[] bytes) {
        Result result;
        synchronized (this) {
            if (!live(current)) return;
            result = store(target, bytes);
        }
        end(current, result);
    }

    private Result store(Listed target, byte[] bytes) {
        if (bytes.length != target.size || !isFont(bytes)) {
            badName = target.name;
            return Result.BAD;
        }
        if (dir == null) return Result.UNREACHABLE;
        File part = new File(dir, "font.part"), bin = new File(dir, "font.bin");
        try {
            if (!dir.isDirectory() && !dir.mkdirs()) throw new IOException("No storage for the font");
            try (OutputStream out = new FileOutputStream(part)) {
                out.write(bytes);
            }
            if (!part.renameTo(bin)) throw new IOException("Couldn't store the font");
            file = target.file;
            name = target.name;
            stamp = target.stamp;
            copy = bin;
            writeMeta();
            return Result.NEW;
        } catch (IOException noRoom) {
            part.delete();
            forget();
            return Result.UNREACHABLE;
        }
    }

    private void writeMeta() throws IOException {
        File part = new File(dir, "font.txt.part"), meta = new File(dir, "font.txt");
        try (OutputStream out = new FileOutputStream(part)) {
            out.write((file + "\n" + name + "\n" + stamp).getBytes(StandardCharsets.UTF_8));
        }
        if (!part.renameTo(meta)) throw new IOException("Couldn't store the font's details");
    }

    /** Lets go of the copy. Called under the lock. */
    private void forget() {
        copy = null;
        file = "";
        name = "";
        stamp = "";
        if (dir == null) return;
        new File(dir, "font.bin").delete();
        new File(dir, "font.txt").delete();
    }

    private synchronized boolean live(int current) {
        return !stopped && looking && current == look;
    }

    /** Ends the look: everyone waiting hears, then a look asked for meanwhile starts. */
    private void end(int current, Result result) {
        List<Done> told;
        String next;
        synchronized (this) {
            if (current != look || !looking) return;
            if (stopped) {
                // Nobody's listening any more.
                looking = false;
                return;
            }
            if (result != Result.BAD) badName = "";
            looking = false;
            told = waiting;
            waiting = waitingAgain;
            waitingAgain = new ArrayList<>();
            next = again;
            again = null;
            if (next != null) looking = true;
        }
        for (Done each : told) each.looked(result);
        if (next != null) list(next, 0);
    }

    /** Sends a command, turning Kiosk Satellite refusing it into an error answer. */
    private void send(Map<String, Object> message, PluginHost.CommandCallback callback) {
        try {
            ha.call(message, callback);
        } catch (RuntimeException refused) {
            Map<String, Object> error = new HashMap<>();
            error.put("code", "unreachable");
            callback.onResult(false, error, String.valueOf(refused.getMessage()));
        }
    }

    /** What an error answer means here. */
    private static Result failure(Object data) {
        String code = code(data);
        if ("unknown_command".equals(code)) return Result.MISSING;
        if ("not_set_up".equals(code)) return Result.NOT_ADDED;
        return Result.UNREACHABLE;
    }

    private static String code(Object data) {
        Object code = data instanceof Map ? ((Map<?, ?>) data).get("code") : null;
        return code instanceof String ? (String) code : "";
    }

    private static Listed listed(Object each) {
        if (!(each instanceof Map)) return null;
        Map<?, ?> font = (Map<?, ?>) each;
        Object f = font.get("file"), n = font.get("name"), s = font.get("stamp");
        if (!(f instanceof String) || ((String) f).isEmpty() || !(s instanceof String) || !((String) s).matches("[0-9a-f]{16}")) {
            return null;
        }
        String file = (String) f;
        String name = n instanceof String && !((String) n).trim().isEmpty() ? ((String) n).trim() : file;
        if (file.contains("\n") || name.contains("\n")) return null;
        return new Listed(file, name, number(font.get("size")), (String) s);
    }

    private static String reason(Object why) {
        if ("too_big".equals(why)) return "over 2 MB";
        if ("too_many".equals(why)) return "over 100 fonts";
        return "not a font";
    }

    private static long number(Object value) {
        return value instanceof Number ? ((Number) value).longValue() : -1;
    }

    /** Whether the bytes start as a font: TrueType, OpenType (CFF), WOFF or WOFF2. */
    static boolean isFont(byte[] bytes) {
        if (bytes == null || bytes.length < 4) return false;
        int tag = (bytes[0] & 0xff) << 24 | (bytes[1] & 0xff) << 16 | (bytes[2] & 0xff) << 8 | bytes[3] & 0xff;
        return tag == 0x00010000 || tag == 0x4f54544f /* OTTO */ || tag == 0x74727565 /* true */
            || tag == 0x774f4646 /* wOFF */ || tag == 0x774f4632 /* wOF2 */;
    }

    /** Reads up to limit bytes, and closes the stream. */
    private static byte[] read(InputStream in, int limit) throws IOException {
        try (InputStream stream = in) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buffer = new byte[16384];
            int n;
            while (out.size() < limit && (n = stream.read(buffer, 0, Math.min(buffer.length, limit - out.size()))) > 0) {
                out.write(buffer, 0, n);
            }
            return out.toByteArray();
        }
    }

    /** Standard base64, without java.util.Base64, which Android only has from API 26. */
    static final class Base64 {
        private static final int[] VALUES = new int[128];
        static {
            java.util.Arrays.fill(VALUES, -1);
            String alphabet = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/";
            for (int i = 0; i < alphabet.length(); i++) VALUES[alphabet.charAt(i)] = i;
        }

        /** The bytes, or null if it isn't base64. */
        static byte[] decode(Object text) {
            if (!(text instanceof String)) return null;
            String s = (String) text;
            int end = s.length();
            while (end > 0 && s.charAt(end - 1) == '=') end--;
            if (s.length() % 4 != 0 || s.length() - end > 2) return null;
            byte[] out = new byte[end * 6 / 8];
            int buffer = 0, bits = 0, at = 0;
            for (int i = 0; i < end; i++) {
                char c = s.charAt(i);
                int v = c < 128 ? VALUES[c] : -1;
                if (v < 0) return null;
                buffer = buffer << 6 | v;
                bits += 6;
                if (bits >= 8) {
                    bits -= 8;
                    out[at++] = (byte) (buffer >> bits);
                }
            }
            return out;
        }
    }
}
