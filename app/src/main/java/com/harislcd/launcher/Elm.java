package com.harislcd.launcher;

import java.io.IOException;
import java.io.InputStream;
import java.io.InterruptedIOException;
import java.io.OutputStream;
import java.net.SocketTimeoutException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The ELM327 protocol, in plain Java (no Android), so it can be tested on the Mac against tools/test/fake_elm.py.
 * An ELM327 is the cheap adapter that plugs into the car's OBD port: it takes text commands ("010C") and answers
 * in hex ("41 0C 1A F8"), then a '>' prompt. This class sets the adapter up, learns which readings the car
 * reports (the supported-PID bitmaps) and asks only for those, decodes the answers, and reads and clears trouble
 * codes. A reading the car does not report, or that does not come back, is NaN: nothing is ever made up.
 */
final class Elm {

    /** One command out, the adapter's answer back (everything before the '>' prompt). */
    interface Link {
        String send(String cmd, long timeoutMs) throws IOException;
    }

    /** The adapter answers, but the car does not (ignition off, or no protocol found). */
    static final class NoCar extends IOException {
        private static final long serialVersionUID = 1L;
        NoCar(String m) { super(m); }
    }

    /** A Link over any pair of streams: a Bluetooth socket or a TCP socket (Wi-Fi adapters, the fake on the Mac). */
    static final class StreamLink implements Link {
        private final InputStream in;
        private final OutputStream out;
        private final byte[] buf = new byte[256];

        StreamLink(InputStream in, OutputStream out) { this.in = in; this.out = out; }

        @Override
        public String send(String cmd, long timeoutMs) throws IOException {
            // whatever is left of an answer that came too late belongs to an earlier command
            while (in.available() > 0) { if (in.read(buf, 0, Math.min(buf.length, in.available())) < 0) throw new IOException("closed"); }
            out.write((cmd + "\r").getBytes(StandardCharsets.US_ASCII));
            out.flush();
            StringBuilder sb = new StringBuilder();
            long end = System.currentTimeMillis() + timeoutMs;
            while (true) {
                int n = in.available();
                if (n > 0) {
                    n = in.read(buf, 0, Math.min(buf.length, n));
                    if (n < 0) throw new IOException("closed");
                    for (int i = 0; i < n; i++) {
                        char ch = (char) (buf[i] & 0xFF);
                        if (ch == '>') return sb.toString();
                        if (ch != 0) sb.append(ch);   // some clones send NUL bytes
                    }
                    continue;
                }
                if (System.currentTimeMillis() > end) throw new SocketTimeoutException("no answer to " + cmd);
                try { Thread.sleep(5); }
                catch (InterruptedException e) { Thread.currentThread().interrupt(); throw new InterruptedIOException(); }
            }
        }
    }

    /** The readings, in the order the Engine page shows them. "volts" is the battery (ATRV, else PID 42). */
    static final String[] KEYS = {"rpm", "speed", "coolant", "load", "throttle", "iat", "map", "maf",
            "stft", "ltft", "timing", "fuel", "ambient", "volts"};

    static int pid(String key) {
        switch (key) {
            case "rpm": return 0x0C;
            case "speed": return 0x0D;
            case "coolant": return 0x05;
            case "load": return 0x04;
            case "throttle": return 0x11;
            case "iat": return 0x0F;
            case "map": return 0x0B;
            case "maf": return 0x10;
            case "stft": return 0x06;
            case "ltft": return 0x07;
            case "timing": return 0x0E;
            case "fuel": return 0x2F;
            case "ambient": return 0x46;
            case "volts": return 0x42;
            default: return -1;
        }
    }

    /** How many data bytes an answer to this PID carries. */
    static int size(int pid) {
        switch (pid) {
            case 0x0C: case 0x10: case 0x42: return 2;
            case 0x00: case 0x20: case 0x40: case 0x60: return 4;
            default: return 1;
        }
    }

    /** The standard SAE J1979 formulas. */
    static double decode(int pid, int[] d) {
        if (d == null || d.length < size(pid)) return Double.NaN;
        int a = d[0], b = d.length > 1 ? d[1] : 0;
        switch (pid) {
            case 0x0C: return (256 * a + b) / 4.0;            // rpm
            case 0x0D: return a;                               // km/h
            case 0x05: case 0x0F: case 0x46: return a - 40;    // °C
            case 0x04: case 0x11: case 0x2F: return a * 100.0 / 255.0;   // %
            case 0x0B: return a;                               // kPa
            case 0x10: return (256 * a + b) / 100.0;           // g/s
            case 0x06: case 0x07: return (a - 128) * 100.0 / 128.0;      // %
            case 0x0E: return a / 2.0 - 64;                    // ° before top dead centre
            case 0x42: return (256 * a + b) / 1000.0;          // V
            default: return Double.NaN;
        }
    }

    private final Link link;
    private final boolean[] supported = new boolean[0x100];
    private boolean atrv;              // the adapter reads the battery itself
    private String version = "", protocol = "";

    Elm(Link link) { this.link = link; }

    String version() { return version; }

    String protocol() { return protocol; }

    boolean supports(int pid) { return pid >= 0 && pid < supported.length && supported[pid]; }

    /** Does the car (or, for volts, the adapter) report this reading. Known after init(). */
    boolean reports(String key) {
        if (key.equals("volts")) return atrv || supports(0x42);
        return supports(pid(key));
    }

    /**
     * Resets the adapter, sets it to plain answers (no echo, no line feeds, no spaces, no headers), lets it find the
     * car's protocol by itself and reads which PIDs the car supports. Returns the adapter's version line.
     */
    String init() throws IOException {
        String banner = "";
        try { banner = String.join(" ", lines(link.send("ATZ", 4000), "ATZ")); }
        catch (SocketTimeoutException e) { /* some clones say nothing after a reset; ATE0 tells */ }
        if (!ok("ATE0")) {
            if (!ok("ATE0")) throw new IOException("No ELM327 adapter answers");
        }
        ok("ATL0");
        ok("ATS0");
        ok("ATH0");
        ok("ATSP0");
        Matcher m = Pattern.compile("ELM327\\s*V?([0-9.]+)", Pattern.CASE_INSENSITIVE).matcher(banner);
        version = m.find() ? "ELM327 v" + m.group(1) : banner.isEmpty() ? "ELM327" : banner;
        // the first OBD command makes the adapter search for the protocol: give it time
        List<String> first = query("0100", 12000);
        if (payloads(first, "4100", 4).isEmpty()) {
            List<String> again = query("0100", 8000);
            if (payloads(again, "4100", 4).isEmpty()) throw new NoCar(problem(again, "The car does not answer"));
            first = again;
        }
        bitmap(first, 0x00);
        for (int base = 0x20; base <= 0x40; base += 0x20) {
            if (!supported[base]) break;
            try { bitmap(query(String.format(Locale.US, "01%02X", base), 3000), base); }
            catch (SocketTimeoutException e) { break; }
        }
        try {
            String dp = String.join("", lines(link.send("ATDPN", 2000), "ATDPN"));
            protocol = dp.replace("A", "").trim();
        } catch (SocketTimeoutException ignored) { }
        try { atrv = !Double.isNaN(volts(link.send("ATRV", 2000))); }
        catch (SocketTimeoutException e) { atrv = false; }
        return version;
    }

    /** Is the car on a CAN bus (protocols 6 to C): one header byte, trouble codes come with a count. */
    boolean can() {
        if (protocol.isEmpty()) return true;
        char p = protocol.charAt(protocol.length() - 1);
        return (p >= '6' && p <= '9') || (p >= 'A' && p <= 'C');
    }

    /** One reading, or NaN when the car does not report it or did not answer this time. */
    double read(String key) throws IOException {
        if (key.equals("volts") && atrv) {
            double v = volts(link.send("ATRV", 2000));
            if (!Double.isNaN(v)) return v;
        }
        int pid = pid(key);
        if (!supports(pid)) return Double.NaN;
        List<String> l = query(String.format(Locale.US, "01%02X", pid), 2000);
        return decode(pid, first(payloads(l, String.format(Locale.US, "41%02X", pid), size(pid))));
    }

    /** Trouble codes: mode 3 = stored (the ones that light the check-engine lamp), mode 7 = pending. */
    List<String> codes(int mode) throws IOException {
        List<String> l = query(String.format(Locale.US, "%02X", mode), 6000);
        return dtcs(l, 0x40 + mode, can());
    }

    /** Mode 4: clears the codes, turns the check-engine lamp off and resets the readiness monitors. */
    boolean clear() throws IOException {
        for (String s : query("04", 6000)) if (s.replace(" ", "").startsWith("44")) return true;
        return false;
    }

    // ---------------------------------------------------------------- talking

    private boolean ok(String cmd) throws IOException {
        try { return String.join(" ", lines(link.send(cmd, 2000), cmd)).contains("OK"); }
        catch (SocketTimeoutException e) { return false; }
    }

    /** Sends an OBD command; throws NoCar when the bus is not there, repeats once after STOPPED. */
    List<String> query(String cmd, long timeout) throws IOException {
        List<String> l = lines(link.send(cmd, timeout), cmd);
        if (l.contains("STOPPED")) l = lines(link.send(cmd, timeout), cmd);
        boolean data = false;
        for (String s : l) if (hex(s.replace(" ", ""))) { data = true; break; }
        if (!data) {
            for (String s : l) {
                if (s.contains("UNABLE TO CONNECT") || s.contains("CAN ERROR") || s.contains("BUS ERROR")
                        || (s.startsWith("BUS INIT") && s.contains("ERROR")) || s.contains("LV RESET")) throw new NoCar(problem(l, s));
            }
        }
        return l;
    }

    private static String problem(List<String> l, String fallback) {
        for (String s : l) {
            if (s.contains("UNABLE TO CONNECT")) return "The car does not answer: is the ignition on?";
            if (s.contains("CAN ERROR") || s.contains("BUS ERROR") || s.contains("BUS INIT")) return "The adapter cannot talk to the car's bus";
            if (s.contains("LV RESET")) return "The adapter restarted: low voltage";
            if (s.contains("NO DATA")) return "The car does not answer: is the ignition on?";
        }
        return fallback;
    }

    // ---------------------------------------------------------------- parsing (static, unit-tested)

    /**
     * The answer as tidy upper-case lines: no prompt, no "SEARCHING...", no echo of the command (in case ATE0
     * did not take), no empty lines.
     */
    static List<String> lines(String raw, String cmd) {
        List<String> out = new ArrayList<>();
        if (raw == null) return out;
        String echo = cmd == null ? "" : cmd.replace(" ", "").toUpperCase(Locale.US);
        for (String s : raw.split("[\\r\\n]+")) {
            s = s.replace(">", "").trim().toUpperCase(Locale.US);
            if (s.isEmpty() || s.startsWith("SEARCHING")) continue;
            if (s.startsWith("BUS INIT") && !s.contains("ERROR")) {
                // "BUS INIT: ...OK" may share a line with the answer on some clones
                int k = s.lastIndexOf("OK");
                s = k >= 0 ? s.substring(k + 2).trim() : "";
                if (s.isEmpty()) continue;
            }
            if (!echo.isEmpty() && s.replace(" ", "").equals(echo)) continue;
            out.add(s);
        }
        return out;
    }

    static boolean hex(String s) {
        if (s.isEmpty()) return false;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (!((c >= '0' && c <= '9') || (c >= 'A' && c <= 'F'))) return false;
        }
        return true;
    }

    /**
     * Every answer in these lines that starts with prefix ("410C") and carries n data bytes after it. Works with
     * or without spaces and with headers left on (the prefix is looked for anywhere in a line). Several lines =
     * several control units answering (a hybrid has an engine and a hybrid unit): each one that fits is returned.
     */
    static List<int[]> payloads(List<String> lines, String prefix, int n) {
        List<int[]> out = new ArrayList<>();
        for (String line : lines) {
            String s = line.replace(" ", "");
            if (s.length() > 2 && s.charAt(1) == ':' && hex(s.substring(0, 1))) s = s.substring(2);   // "0:4100BE3E..."
            if (!hex(s)) continue;
            int i = s.indexOf(prefix);
            while (i >= 0) {
                int from = i + prefix.length();
                if (s.length() >= from + 2 * n) {
                    int[] d = new int[n];
                    for (int k = 0; k < n; k++) d[k] = Integer.parseInt(s.substring(from + 2 * k, from + 2 * k + 2), 16);
                    out.add(d);
                    break;
                }
                i = s.indexOf(prefix, i + 1);
            }
        }
        return out;
    }

    static int[] first(List<int[]> l) { return l.isEmpty() ? null : l.get(0); }

    /** ORs every answering unit's bitmap for PIDs base+1 .. base+32 into supported[]. */
    private void bitmap(List<String> l, int base) {
        for (int[] d : payloads(l, String.format(Locale.US, "41%02X", base), 4)) mark(supported, base, d);
    }

    static void mark(boolean[] supported, int base, int[] d) {
        long bits = ((long) d[0] << 24) | (d[1] << 16) | (d[2] << 8) | d[3];
        for (int k = 0; k < 32; k++) if ((bits & (1L << (31 - k))) != 0) supported[base + k + 1] = true;
    }

    /** ATRV's "12.6V"; NaN if it is not a believable battery voltage. */
    static double volts(String raw) {
        if (raw == null) return Double.NaN;
        Matcher m = Pattern.compile("(\\d{1,2}(?:\\.\\d+)?)\\s*V").matcher(raw.toUpperCase(Locale.US));
        if (!m.find()) return Double.NaN;
        double v = Double.parseDouble(m.group(1));
        return v >= 3 && v <= 25 ? v : Double.NaN;
    }

    /** Two bytes to "P0420": the top two bits give P/C/B/U, then the digits. */
    static String dtc(int a, int b) {
        char sys = "PCBU".charAt((a >> 6) & 3);
        return String.format(Locale.US, "%c%d%X%X%X", sys, (a >> 4) & 3, a & 0xF, (b >> 4) & 0xF, b & 0xF);
    }

    /**
     * Trouble codes from a mode 3 / 7 answer (resp = 0x43 / 0x47). On CAN each unit answers "43 NN" then NN pairs,
     * long answers come in numbered frames ("00A", "0:43...", "1:..."); on the older protocols each line is "43" and
     * three pairs, padded with 0000. "NO DATA" means no codes. Codes from several units are merged, each once.
     */
    static List<String> dtcs(List<String> lines, int resp, boolean can) {
        List<String> frames = new ArrayList<>();
        StringBuilder cur = null;
        int want = -1;
        for (String line : lines) {
            String s = line.replace(" ", "");
            if (s.length() >= 2 && s.charAt(1) == ':' && hex(s.substring(0, 1)) && (s.length() == 2 || hex(s.substring(2)))) {
                if (s.charAt(0) == '0' && cur != null && cur.length() > 0) { frames.add(cut(cur, want)); want = -1; cur = null; }
                if (cur == null) cur = new StringBuilder();
                cur.append(s.substring(2));
                continue;
            }
            if (cur != null) { frames.add(cut(cur, want)); cur = null; want = -1; }
            if (s.length() == 3 && hex(s)) { want = Integer.parseInt(s, 16); cur = new StringBuilder(); continue; }
            if (hex(s)) frames.add(s);
        }
        if (cur != null && cur.length() > 0) frames.add(cut(cur, want));

        String prefix = String.format(Locale.US, "%02X", resp);
        LinkedHashSet<String> out = new LinkedHashSet<>();
        for (String f : frames) {
            int i = f.startsWith(prefix) ? 0 : f.indexOf(prefix);   // not at the start: headers were left on
            if (i < 0) continue;
            String data = f.substring(i + 2);
            int n = data.length() / 2;
            int[] d = new int[n];
            for (int k = 0; k < n; k++) d[k] = Integer.parseInt(data.substring(2 * k, 2 * k + 2), 16);
            int start = 0, pairs = n / 2;
            if (can && n % 2 == 1) { start = 1; pairs = Math.min(d[0], (n - 1) / 2); }
            for (int p = 0; p < pairs; p++) {
                int a = d[start + 2 * p], b = d[start + 2 * p + 1];
                if (a == 0 && b == 0) continue;
                out.add(dtc(a, b));
            }
        }
        return Collections.unmodifiableList(new ArrayList<>(out));
    }

    private static String cut(StringBuilder sb, int bytes) {
        String s = sb.toString();
        return bytes > 0 && s.length() > bytes * 2 ? s.substring(0, bytes * 2) : s;
    }
}
