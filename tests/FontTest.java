// SPDX-License-Identifier: Apache-2.0
package kiosk.lcars;

import java.io.File;
import java.nio.file.Files;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;
import me.jxl.kiosk.plugins.OverlayFactory;
import me.jxl.kiosk.plugins.PluginHost;

/**
 * Fonts from Home Assistant: listed and read a piece at a time from a stand-in for the LCARS Fonts integration, kept in
 * storage, and offered in the Font picker.
 */
public final class FontTest {
    static int checks;

    static void check(boolean ok, String what) {
        if (!ok) throw new AssertionError(what);
        checks++;
    }

    /**
     * The LCARS Fonts integration as Kiosk Satellite's connection reaches it: lcars_fonts/list and lcars_fonts/read,
     * answering on a thread of its own, as Home Assistant does.
     */
    static final class FakeHa implements HaFonts.Ha {
        /** The folder, sorted as the integration sorts it. */
        final Map<String, byte[]> files = Collections.synchronizedMap(new TreeMap<>(String.CASE_INSENSITIVE_ORDER));
        final List<Map<String, Object>> skipped = Collections.synchronizedList(new ArrayList<>());
        final List<String> asked = Collections.synchronizedList(new ArrayList<>());
        volatile boolean installed = true, added = true, reachable = true, async = true;
        /** Read calls Kiosk Satellite refuses as over its limit before taking one. */
        volatile int busy;
        /** Runs after the first piece of a read is answered, once. */
        volatile Runnable afterPiece;
        /** Answers held back until released, to look at a look underway. */
        volatile boolean holding;
        final LinkedBlockingQueue<Runnable> held = new LinkedBlockingQueue<>();
        final ExecutorService answers = Executors.newSingleThreadExecutor(r -> {
            Thread thread = new Thread(r, "fake-ha");
            thread.setDaemon(true);
            return thread;
        });

        @Override public void call(Map<String, Object> message, PluginHost.CommandCallback callback) {
            String type = String.valueOf(message.get("type"));
            if ("lcars_fonts/read".equals(type) && busy > 0) {
                busy--;
                throw new IllegalStateException("At most 20 KS commands per second");
            }
            asked.add(type + ("lcars_fonts/read".equals(type) ? " " + message.get("file") + "@" + message.get("offset") : ""));
            Runnable answer = () -> answer(type, message, callback);
            if (holding) held.add(answer);
            else if (async) answers.execute(answer);
            else answer.run();
        }

        void release() {
            holding = false;
            Runnable each;
            while ((each = held.poll()) != null) answers.execute(each);
        }

        private void answer(String type, Map<String, Object> message, PluginHost.CommandCallback callback) {
            if (!reachable) {
                callback.onResult(false, LcarsTest.map("code", "unreachable", "message", "Home Assistant did not answer"), "unreachable");
                return;
            }
            if (!installed) {
                callback.onResult(false, LcarsTest.map("code", "unknown_command", "message", "Unknown command."), "unknown_command");
                return;
            }
            if (!added) {
                callback.onResult(false, LcarsTest.map("code", "not_set_up", "message", "Not added"), "not_set_up");
                return;
            }
            if ("lcars_fonts/list".equals(type)) {
                List<Object> fonts = new ArrayList<>();
                synchronized (files) {
                    for (Map.Entry<String, byte[]> each : files.entrySet()) {
                        String file = each.getKey();
                        fonts.add(LcarsTest.map("file", file, "name", file.substring(0, file.lastIndexOf('.')),
                            "size", each.getValue().length, "stamp", stamp(each.getValue())));
                    }
                }
                callback.onResult(true, LcarsTest.map("folder", "lcars_fonts", "fonts", fonts, "skipped", new ArrayList<>(skipped)), null);
                return;
            }
            String file = String.valueOf(message.get("file"));
            int offset = ((Number) message.get("offset")).intValue();
            byte[] bytes = files.get(file);
            if (bytes == null) {
                callback.onResult(false, LcarsTest.map("code", "not_found", "message", "No such font"), "not_found");
                return;
            }
            int end = Math.min(bytes.length, offset + 22528);
            byte[] piece = Arrays.copyOfRange(bytes, Math.min(offset, bytes.length), end);
            callback.onResult(true, LcarsTest.map("file", file, "size", bytes.length, "stamp", stamp(bytes), "offset", offset,
                "data", java.util.Base64.getEncoder().encodeToString(piece)), null);
            Runnable after = afterPiece;
            afterPiece = null;
            if (after != null) after.run();
        }

        long count(String prefix) {
            synchronized (asked) {
                return asked.stream().filter(c -> c.startsWith(prefix)).count();
            }
        }
    }

    static String stamp(byte[] bytes) {
        try {
            byte[] hash = MessageDigest.getInstance("SHA-256").digest(bytes);
            StringBuilder hex = new StringBuilder();
            for (int i = 0; i < 8; i++) hex.append(String.format("%02x", hash[i] & 0xff));
            return hex.toString();
        } catch (Exception impossible) {
            throw new AssertionError(impossible);
        }
    }

    static byte[] font(String tag, int size, int seed) {
        byte[] bytes = new byte[size];
        byte[] head = tag.getBytes(java.nio.charset.StandardCharsets.ISO_8859_1);
        System.arraycopy(head, 0, bytes, 0, head.length);
        for (int i = head.length; i < size; i++) bytes[i] = (byte) (i * 31 + seed);
        return bytes;
    }

    static void waitFor(BooleanSupplier done, String what) throws InterruptedException {
        long until = System.currentTimeMillis() + 8000;
        while (!done.getAsBoolean()) {
            if (System.currentTimeMillis() > until) throw new AssertionError("Timed out: " + what);
            Thread.sleep(5);
        }
    }

    /** Looks and waits for the result. */
    static HaFonts.Result look(HaFonts fonts, String choice) throws InterruptedException {
        LinkedBlockingQueue<HaFonts.Result> result = new LinkedBlockingQueue<>();
        fonts.look(choice, result::add);
        HaFonts.Result got = result.poll(8, TimeUnit.SECONDS);
        if (got == null) throw new AssertionError("Timed out looking for " + choice);
        return got;
    }

    /** Runs each later step on a thread at once: the unit tests don't wait out the gaps between pieces. */
    static final ExecutorService STEPS = Executors.newSingleThreadExecutor(r -> {
        Thread thread = new Thread(r, "steps");
        thread.setDaemon(true);
        return thread;
    });
    static final HaFonts.Later NOW = (task, delay) -> STEPS.execute(task);

    /** A kiosk with plugin storage, Home Assistant behind haCall, the Font picker and Refresh runs. */
    static final class Host extends LcarsTest.Host {
        final String storage;
        final FakeHa ha;
        volatile List<Map<String, Object>> fontChoices;
        final List<String> results = Collections.synchronizedList(new ArrayList<>());
        final List<String> statuses = Collections.synchronizedList(new ArrayList<>());

        Host(String storage, FakeHa ha) {
            this.storage = storage;
            this.ha = ha;
        }

        @Override public String dataDirectory() { return storage; }
        @Override public void status(String message, boolean error) { statuses.add(message); }
        @Override public void haCall(Map<String, Object> message, CommandCallback callback) {
            if (String.valueOf(message.get("type")).startsWith("lcars_fonts/")) ha.call(message, callback);
            else super.haCall(message, callback);
        }
        @Override public void setSettingChoices(String key, List<Map<String, Object>> choices) {
            if ("answerFont".equals(key)) fontChoices = new ArrayList<>(choices);
        }
        @Override public boolean setupResult(String run, String state, String message) {
            results.add(run + " " + state + " " + message);
            return true;
        }
        @Override public void publishScreensaverView(String key, String title, OverlayFactory factory) {
            calls.add("saver-view " + key);
        }

        List<String> fontIds() {
            List<String> ids = new ArrayList<>();
            List<Map<String, Object>> list = fontChoices;
            if (list != null) for (Map<String, Object> each : list) ids.add((String) each.get("id"));
            return ids;
        }

        Map<String, Object> choice(String id) {
            for (Map<String, Object> each : fontChoices) if (id.equals(each.get("id"))) return each;
            return null;
        }

        String status() {
            synchronized (statuses) {
                return statuses.isEmpty() ? "" : statuses.get(statuses.size() - 1);
            }
        }

        boolean result(String start) {
            synchronized (results) {
                return results.stream().anyMatch(r -> r.startsWith(start));
            }
        }

        long count(String prefix) {
            synchronized (calls) {
                return calls.stream().filter(c -> c.startsWith(prefix)).count();
            }
        }
    }

    public static void main(String[] args) throws Exception {
        check(HaFonts.isFont(new byte[] {0, 1, 0, 0}) && HaFonts.isFont("OTTO".getBytes()) && HaFonts.isFont("wOF2".getBytes())
            && HaFonts.isFont("wOFF".getBytes()) && HaFonts.isFont("true".getBytes()), "Font files are recognized");
        check(!HaFonts.isFont("<htm".getBytes()) && !HaFonts.isFont(new byte[] {0, 1}) && !HaFonts.isFont(null), "Other files aren't");
        check(HaFonts.custom("Custom") && HaFonts.custom("ha:Helvetica.otf") && !HaFonts.custom("ha:") && !HaFonts.custom("Antonio")
            && !HaFonts.custom(null) && !HaFonts.custom(""), "Which choices are Home Assistant's");

        java.util.Random random = new java.util.Random(7);
        for (int size : new int[] {0, 1, 2, 3, 4, 5, 100, 22527, 22528}) {
            byte[] bytes = new byte[size];
            random.nextBytes(bytes);
            check(Arrays.equals(HaFonts.Base64.decode(java.util.Base64.getEncoder().encodeToString(bytes)), bytes), "Base64 of " + size + " bytes");
        }
        for (Object bad : new Object[] {"abc", "ab=c", "a===", "ab$d", "abéd", 12, null}) {
            check(HaFonts.Base64.decode(bad) == null, "Not base64: " + bad);
        }

        FakeHa ha = new FakeHa();
        File storage = Files.createTempDirectory("lcars-font").toFile();

        // Without the integration, or Home Assistant.
        HaFonts fonts = new HaFonts(storage, ha, NOW);
        ha.installed = false;
        check(look(fonts, "Custom") == HaFonts.Result.MISSING && fonts.listed().isEmpty(), "Not installed");
        ha.installed = true;
        ha.added = false;
        check(look(fonts, "Custom") == HaFonts.Result.NOT_ADDED, "Installed, not added");
        ha.added = true;
        ha.reachable = false;
        check(look(fonts, "Custom") == HaFonts.Result.UNREACHABLE, "Home Assistant away");
        ha.reachable = true;
        HaFonts refused = new HaFonts(storage, (m, c) -> { throw new UnsupportedOperationException("no ha"); }, NOW);
        check(look(refused, "Custom") == HaFonts.Result.UNREACHABLE, "No connection to Home Assistant at all");

        // An empty folder.
        check(look(fonts, "Custom") == HaFonts.Result.NONE && fonts.file() == null, "No fonts yet");
        check(look(fonts, "Antonio") == HaFonts.Result.LISTED, "A built-in font: listed only");

        // A font, read in pieces.
        byte[] helvetica = font("OTTO", 50000, 1);
        ha.files.put("Helvetica Ultra Compressed.otf", helvetica);
        ha.asked.clear();
        check(look(fonts, "Antonio") == HaFonts.Result.LISTED && ha.count("lcars_fonts/read") == 0, "Listed, not downloaded, for a built-in font");
        check(fonts.listed().size() == 1 && "Helvetica Ultra Compressed".equals(fonts.listed().get(0).name)
            && "ha:Helvetica Ultra Compressed.otf".equals(fonts.listed().get(0).choice()), "It's listed by name");
        check(look(fonts, "Custom") == HaFonts.Result.NEW, "Custom: the first font is downloaded");
        check(ha.count("lcars_fonts/read") == 3 && ha.asked.contains("lcars_fonts/read Helvetica Ultra Compressed.otf@45056"),
            "In three pieces: " + ha.asked);
        check(Arrays.equals(Files.readAllBytes(fonts.file().toPath()), helvetica), "Byte for byte");
        String first = stamp(helvetica);
        check(first.equals(fonts.stampFor("Custom")) && first.equals(fonts.stampFor("ha:Helvetica Ultra Compressed.otf")), "Its stamp, for either choice");
        check(fonts.stampFor("ha:other.otf").isEmpty() && fonts.stampFor("Antonio").isEmpty(), "Not for other choices");
        check("Helvetica Ultra Compressed".equals(fonts.name()) && "font/otf".equals(fonts.mime()), "Its name and type");

        ha.asked.clear();
        check(look(fonts, "ha:Helvetica Ultra Compressed.otf") == HaFonts.Result.READY && ha.count("lcars_fonts/read") == 0, "Unchanged: not read again");

        HaFonts again = new HaFonts(storage, ha, NOW);
        check(again.file() != null && first.equals(again.stampFor("ha:Helvetica Ultra Compressed.otf")) && first.equals(again.stampFor("Custom")),
            "A new session finds the copy before Home Assistant answers");

        // Another font picked, then renamed.
        byte[] small = font("wOF2", 1000, 2);
        ha.files.put("b.woff2", small);
        check(look(fonts, "ha:b.woff2") == HaFonts.Result.NEW && "font/woff2".equals(fonts.mime()), "Another font: downloaded in its place");
        check(fonts.stampFor("ha:Helvetica Ultra Compressed.otf").isEmpty(), "The first one no longer");
        check(fonts.stampFor("Custom").equals(stamp(small)), "Custom follows the first by name, now b.woff2");
        ha.files.remove("b.woff2");
        ha.files.put("c.woff2", small);
        ha.asked.clear();
        check(look(fonts, "ha:c.woff2") == HaFonts.Result.READY && ha.count("lcars_fonts/read") == 0 && "c".equals(fonts.name()),
            "Renamed: kept as it is, under its new name");
        check(new HaFonts(storage, ha, NOW).stampFor("ha:c.woff2").equals(stamp(small)), "And remembered so");

        // Changed while it was being read.
        byte[] before = font("OTTO", 30000, 3), after = font("OTTO", 30000, 4);
        ha.files.put("d.otf", before);
        ha.afterPiece = () -> ha.files.put("d.otf", after);
        check(look(fonts, "ha:d.otf") == HaFonts.Result.NEW && Arrays.equals(Files.readAllBytes(fonts.file().toPath()), after),
            "Changed while read: read again from the start");

        // Kiosk Satellite busy for a moment.
        byte[] e = font("true", 25000, 5);
        ha.files.put("e.ttf", e);
        ha.busy = 3;
        check(look(fonts, "ha:e.ttf") == HaFonts.Result.NEW && Arrays.equals(Files.readAllBytes(fonts.file().toPath()), e), "Busy: asked again a little later");
        ha.busy = HaFonts.BUSY_TRIES + 1;
        ha.files.put("e.ttf", font("true", 25000, 6));
        check(look(fonts, "ha:e.ttf") == HaFonts.Result.UNREACHABLE && Arrays.equals(Files.readAllBytes(fonts.file().toPath()), e),
            "Busy too long: given up, the copy kept");
        ha.busy = 0;

        // Not fonts.
        ha.files.put("f.otf", "<html>not a font</html>".getBytes());
        check(look(fonts, "ha:f.otf") == HaFonts.Result.BAD && "f".equals(fonts.badName()), "Not a font: refused, named");
        check(fonts.file() != null && fonts.stampFor("ha:e.ttf").length() == 16, "And the copy kept");
        ha.files.remove("f.otf");
        ha.files.put("g.otf", font("OTTO", HaFonts.MAX_BYTES + 1, 7));
        ha.asked.clear();
        check(look(fonts, "ha:g.otf") == HaFonts.Result.BAD && ha.count("lcars_fonts/read") == 0, "Over 2 MB: not read");
        ha.files.remove("g.otf");

        // Gone.
        ha.files.remove("e.ttf");
        check(look(fonts, "ha:e.ttf") == HaFonts.Result.GONE && fonts.file() == null, "The picked font taken away: let go of");
        check(!new File(storage, "font/font.bin").exists() && new HaFonts(storage, ha, NOW).file() == null, "Its copy is deleted");
        check(look(fonts, "ha:nothing.otf") == HaFonts.Result.GONE, "A font that was never there");
        check(new HaFonts(null, ha, NOW).file() == null && look(new HaFonts(null, ha, NOW), "Custom") == HaFonts.Result.UNREACHABLE,
            "No storage: no font");

        // Answers that make no sense are left out.
        HaFonts.Ha odd = (message, callback) -> callback.onResult(true, LcarsTest.map("fonts", Arrays.asList(
            LcarsTest.map("file", "x.otf", "name", "X", "size", 10, "stamp", "nothex"),
            LcarsTest.map("file", "", "stamp", "0123456789abcdef"), "junk",
            LcarsTest.map("file", "y.otf", "size", 10, "stamp", "0123456789abcdef"))), null);
        HaFonts oddFonts = new HaFonts(null, odd, NOW);
        check(look(oddFonts, "Antonio") == HaFonts.Result.LISTED && oddFonts.listed().size() == 1
            && "y.otf".equals(oddFonts.listed().get(0).name), "Only whole entries, named by file without a name: " + oddFonts.listed());

        // A look asked for while one is underway runs after it, for its own choice, and each hears its own.
        ha.files.clear();
        ha.files.put("a.otf", font("OTTO", 500, 8));
        ha.holding = true;
        LinkedBlockingQueue<String> heard = new LinkedBlockingQueue<>();
        fonts.look("Antonio", r -> heard.add("first " + r));
        fonts.look("Oswald", r -> heard.add("second " + r));
        fonts.look("ha:a.otf", r -> heard.add("third " + r));
        check(ha.count("lcars_fonts/list") > 0 && ha.held.size() == 1, "One look at a time");
        ha.release();
        check("first LISTED".equals(heard.poll(5, TimeUnit.SECONDS)), "The first hears its own");
        String second = heard.poll(5, TimeUnit.SECONDS), third = heard.poll(5, TimeUnit.SECONDS);
        check("second NEW".equals(second) && "third NEW".equals(third), "The rest wait for the latest choice: " + second + ", " + third);

        HaFonts stopped = new HaFonts(storage, ha, NOW);
        ha.holding = true;
        stopped.look("Custom", r -> heard.add("stopped " + r));
        stopped.stop();
        ha.release();
        Thread.sleep(200);
        check(heard.isEmpty(), "Stopped: nobody hears, nothing more is done: " + heard);
        ha.files.clear();
        new File(storage, "font/font.bin").delete();
        new File(storage, "font/font.txt").delete();

        // In the plugin: nothing is asked of Home Assistant at start while a built-in font is picked.
        File pluginStorage = Files.createTempDirectory("lcars-plugin").toFile();
        ha.installed = false;
        ha.asked.clear();
        Host plain = new Host(pluginStorage.getPath(), ha);
        LcarsPlugin other = new LcarsPlugin();
        other.start(plain, LcarsTest.map("answerFont", "Oswald"));
        Thread.sleep(150);
        check(ha.asked.isEmpty() && plain.fontChoices == null, "Started on a built-in font: Home Assistant isn't asked, the kept list stays");
        check(plain.status().indexOf("Custom font") < 0, "And no note about it");
        other.onEvent("settings.page", LcarsTest.map("open", true));
        waitFor(() -> plain.fontChoices != null, "the picker after the settings page opens");
        check(ha.count("lcars_fonts/list") == 1, "The settings page lists Home Assistant's fonts");
        check(plain.fontIds().size() == 10 && plain.fontIds().get(0).equals("Antonio") && plain.fontIds().get(9).equals("Custom"),
            "Antonio first, Custom last: " + plain.fontIds());
        check("Install LCARS Fonts in Home Assistant to add your own fonts".equals(plain.choice("Custom").get("detail"))
            && "From Home Assistant".equals(plain.choice("Custom").get("group")), "Custom says to install LCARS Fonts: " + plain.choice("Custom"));
        other.onEvent("settings.choices", LcarsTest.map("key", "answerFont", "run", "r0"));
        waitFor(() -> plain.result("r0 success"), "the Refresh run");
        check(plain.results.contains("r0 running Looking in Home Assistant's lcars_fonts folder")
            && plain.result("r0 success LCARS Fonts isn't installed in Home Assistant. Install it from HACS"), "Refresh says so, but it's no error: " + plain.results);
        check(plain.calls.stream().noneMatch(c -> c.contains("getDashboardState")), "No address asked for: everything goes through Kiosk Satellite");
        ha.installed = true;
        ha.added = false;
        other.onEvent("settings.choices", LcarsTest.map("key", "answerFont", "run", "r1"));
        waitFor(() -> plain.result("r1 success"), "the Refresh run, not added");
        check("Add LCARS Fonts in Home Assistant under Settings > Devices & services".equals(plain.choice("Custom").get("detail")), "Custom says to add it");
        ha.added = true;
        other.onEvent("settings.choices", LcarsTest.map("key", "answerFont", "run", "r2"));
        waitFor(() -> plain.result("r2 success"), "the Refresh run, empty");
        check(plain.result("r2 success No fonts in Home Assistant's lcars_fonts folder yet"), "Nothing there yet: " + plain.results);
        check("Put fonts in the lcars_fonts folder of your Home Assistant config".equals(plain.choice("Custom").get("detail")), "Custom says where they go");
        other.stop();

        // Two fonts in Home Assistant.
        byte[] alpha = font("OTTO", 30000, 9), beta = font("wOF2", 2000, 10);
        ha.files.put("Alpha Condensed.otf", alpha);
        ha.files.put("beta.woff2", beta);
        ha.skipped.add(LcarsTest.map("file", "photo.otf", "reason", "not_a_font"));
        Host host = new Host(pluginStorage.getPath(), ha);
        LcarsPlugin plugin = new LcarsPlugin();
        plugin.start(host, LcarsTest.map("answerFont", "Antonio"));
        plugin.onEvent("settings.choices", LcarsTest.map("key", "answerFont", "run", "r3"));
        waitFor(() -> host.result("r3 success"), "the Refresh run with fonts");
        check(host.result("r3 success Found 2 fonts in Home Assistant, listed under From Home Assistant"), "Refresh counts them: " + host.results);
        check(host.fontIds().equals(Arrays.asList("Antonio", "Atkinson Hyperlegible", "Oswald", "League Gothic", "Barlow Condensed",
            "Saira Condensed", "Fjalla One", "Roboto Condensed", "Big Shoulders Display", "ha:Alpha Condensed.otf", "ha:beta.woff2")),
            "Each listed by name, with no Custom while they're there: " + host.fontIds());
        check("Alpha Condensed".equals(host.choice("ha:Alpha Condensed.otf").get("label"))
            && "Alpha Condensed.otf".equals(host.choice("ha:Alpha Condensed.otf").get("detail")), "Labelled by name, detailed by file");
        check(ha.count("lcars_fonts/read") == 0, "Nothing downloaded for Antonio");

        // Every font uses the plugin's own screensaver: Antonio's is up already.
        check(host.count("saver-view") >= 1 && host.count("saver ") == 0, "Antonio: the plugin's own screensaver, not the packaged one");
        long firstViews = host.count("saver-view");
        plugin.configure(LcarsTest.map("answerFont", "ha:beta.woff2"));
        waitFor(() -> host.status().endsWith("Custom font: beta from Home Assistant"), "beta in use");
        check(host.statuses.stream().anyMatch(st -> st.endsWith("Custom font: looking in Home Assistant. Antonio until it's here")), "Looking first");
        waitFor(() -> host.count("saver-view") > firstViews && stamp(beta).equals(plugin.state.screensaverOptions().get("userFont")), "the screensaver with the font");
        long withFont = host.count("saver-view");
        check(plugin.state.json().contains("\"userFont\":\"" + stamp(beta) + "\""), "The page is told of it: " + plugin.state.json());
        check(plugin.state.screensaverOptions().get("userFont").equals(stamp(beta)), "And the screensaver");

        plugin.onEvent("settings.button", LcarsTest.map("id", "findFont", "run", "b1"));
        waitFor(() -> host.result("b1 success"), "Look again's outcome");
        check(host.result("b1 success Using beta from Home Assistant"), "Look again says what's in use: " + host.results);
        check(host.count("saver-view") == withFont, "An unchanged font changes nothing");

        plugin.configure(LcarsTest.map("answerFont", "Oswald"));
        check(host.count("saver-view") == withFont + 1 && host.count("saver ") == 0 && plugin.state.json().contains("\"userFont\":\"\""),
            "A built-in font: the plugin's own screensaver still, without the font");
        check(host.status().indexOf("Custom font") < 0, "And no note");
        long reads = ha.count("lcars_fonts/read");
        plugin.configure(LcarsTest.map("answerFont", "ha:beta.woff2"));
        check(plugin.state.json().contains(stamp(beta)) && host.count("saver-view") == withFont + 2, "Back to it: at once, from the copy kept");
        waitFor(() -> host.status().endsWith("Custom font: beta from Home Assistant"), "the look after picking it");
        check(ha.count("lcars_fonts/read") == reads, "And not downloaded again");

        // Settings and alerts while it's in use reach the screensaver: its native view is published again with them.
        long views = host.count("saver-view");
        plugin.configure(LcarsTest.map("answerFont", "ha:beta.woff2", "clockFormat", "12-hour"));
        check(host.count("saver-view") == views + 1 && "12-hour".equals(plugin.state.screensaverOptions().get("clockFormat")),
            "A setting changed with the font in use: the screensaver again, with it");
        plugin.onEvent("select.alert", LcarsTest.map("option", "Red alert"));
        check(host.count("saver-view") == views + 2 && "Red alert".equals(plugin.state.screensaverOptions().get("alert")),
            "An alert from Home Assistant with the font in use: the screensaver again, on alert");
        plugin.configure(LcarsTest.map("answerFont", "ha:beta.woff2", "clockFormat", "12-hour", "alert", "Red alert"));
        long settled = host.count("saver-view");
        plugin.configure(LcarsTest.map("answerFont", "ha:beta.woff2", "clockFormat", "12-hour", "alert", "Red alert"));
        check(host.count("saver-view") == settled, "Nothing changed: not published again");
        // A sensor reading waits until 10 seconds after the last update, not a minute, and isn't sent at once.
        check(LcarsPlugin.SAVER_EVERY_NATIVE == 10000L, "Readings every 10 seconds on the plugin's own screensaver");
        plugin.configure(LcarsTest.map("answerFont", "ha:beta.woff2", "clockFormat", "12-hour", "alert", "Red alert",
            "sidebar", Arrays.asList(LcarsTest.map("block", "4 Code", "entity", "sensor.power", "label", "Power"))));
        long beforeReading = host.count("saver-view");
        plugin.onEvent("ks.ha.entity.sensor.power", LcarsTest.map("state", "3.2", "attributes", LcarsTest.map()));
        check(host.count("saver-view") == beforeReading, "A busy sensor waits a moment before the screensaver updates");

        // Custom: the first font.
        plugin.configure(LcarsTest.map("answerFont", "Custom"));
        waitFor(() -> plugin.state.json().contains(stamp(alpha)), "Alpha Condensed in use");
        check(host.status().endsWith("Custom font: Alpha Condensed from Home Assistant"), "The plugin page names it: " + host.status());
        waitFor(() -> host.choice("Custom") != null, "Custom in the picker while picked");
        check("Uses Alpha Condensed, the first font in lcars_fonts".equals(host.choice("Custom").get("detail")), "It says which: " + host.choice("Custom"));

        // Home Assistant away: the copy stays, and the picker keeps its list.
        ha.reachable = false;
        List<Map<String, Object>> picker = host.fontChoices;
        plugin.onEvent("settings.button", LcarsTest.map("id", "findFont", "run", "b2"));
        waitFor(() -> host.result("b2 error"), "Look again with Home Assistant away");
        check(host.result("b2 error Couldn't reach Home Assistant, so the font stays as it was") && plugin.state.json().contains(stamp(alpha)),
            "Away: the font stays: " + host.results);
        check(host.fontChoices == picker, "The picker isn't emptied");
        ha.reachable = true;

        // Taken away.
        long shown = host.count("saver-view");
        ha.files.clear();
        plugin.onEvent("settings.page", LcarsTest.map("open", true));
        waitFor(() -> plugin.state.json().contains("\"userFont\":\"\""), "the font let go of");
        waitFor(() -> host.count("saver-view") > shown && "".equals(plugin.state.screensaverOptions().get("userFont")), "the screensaver without it once it's gone");
        check(host.status().contains("Custom font: put a font in the lcars_fonts folder of your Home Assistant config. Antonio until then"),
            "The plugin page says where fonts go: " + host.status());
        check(host.status().endsWith("Left out: photo.otf (not a font)"), "And what was left out: " + host.status());
        check("Put fonts in the lcars_fonts folder of your Home Assistant config".equals(host.choice("Custom").get("detail")), "So does Custom");
        plugin.onEvent("settings.button", LcarsTest.map("id", "findFont", "run", "b3"));
        waitFor(() -> host.result("b3 error"), "the empty look's outcome");
        check(host.result("b3 error No fonts in Home Assistant's lcars_fonts folder yet. Left out: photo.otf (not a font)"), "Says so: " + host.results);

        ha.files.put("beta.woff2", beta);
        plugin.configure(LcarsTest.map("answerFont", "ha:Alpha Condensed.otf"));
        waitFor(() -> host.status().endsWith("Custom font: the picked font is gone from lcars_fonts. Antonio until you pick another"), "gone");
        plugin.configure(LcarsTest.map("answerFont", "ha:beta.woff2"));
        waitFor(() -> plugin.state.json().contains(stamp(beta)), "beta again");

        plugin.stop();
        System.out.println(checks + " font checks passed");
    }
}
