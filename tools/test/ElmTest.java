package com.harislcd.launcher;

import java.io.IOException;
import java.net.Socket;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Plain-Java checks of Elm (the ELM327 protocol) and ObdCodes, no Android needed. Parser cases for tricky answers,
 * then (if fake_elm.py runs) a live session over TCP. From the repo root:
 *
 *   python3 tools/test/fake_elm.py --quiet --many &
 *   J=/opt/homebrew/opt/openjdk@17/bin; S=app/src/main/java/com/harislcd/launcher
 *   $J/javac -d /tmp/elmtest $S/Elm.java $S/ObdCodes.java tools/test/ElmTest.java
 *   $J/java -cp /tmp/elmtest com.harislcd.launcher.ElmTest [port]
 */
public class ElmTest {
    static int pass, fail;

    static void check(String what, boolean ok) {
        if (ok) pass++; else fail++;
        System.out.println((ok ? "  ok   " : "  FAIL ") + what);
    }

    static void near(String what, double got, double want) {
        check(what + " = " + got + " (want " + want + ")", Math.abs(got - want) < 0.01 || (Double.isNaN(want) && Double.isNaN(got)));
    }

    static List<String> L(String raw, String cmd) { return Elm.lines(raw, cmd); }

    /** A scripted adapter: answers by command, for cases the fake does not produce. */
    static Elm.Link script(String... pairs) {
        return (cmd, t) -> {
            for (int i = 0; i + 1 < pairs.length; i += 2) if (pairs[i].equals(cmd)) return pairs[i + 1];
            return "?\r\r";
        };
    }

    public static void main(String[] a) throws Exception {
        System.out.println("parser");
        // values, with and without spaces, with headers, echo, SEARCHING
        near("RPM no spaces", Elm.decode(0x0C, Elm.first(Elm.payloads(L("410C1AF8\r\r", "010C"), "410C", 2))), 1726);
        near("RPM with spaces", Elm.decode(0x0C, Elm.first(Elm.payloads(L("41 0C 1A F8 \r\r", "010C"), "410C", 2))), 1726);
        near("RPM with CAN header", Elm.decode(0x0C, Elm.first(Elm.payloads(L("7E8 04 41 0C 0F A0\r", "010C"), "410C", 2))), 1000);
        near("speed after SEARCHING and echo", Elm.decode(0x0D, Elm.first(Elm.payloads(L("010D\rSEARCHING...\r41 0D 3C\r\r", "010D"), "410D", 1))), 60);
        near("speed ISO 9141 header + checksum", Elm.decode(0x0D, Elm.first(Elm.payloads(L("48 6B 10 41 0D 32 A1\r", "010D"), "410D", 1))), 50);
        near("NO DATA is NaN", Elm.decode(0x05, Elm.first(Elm.payloads(L("NO DATA\r\r", "0105"), "4105", 1))), Double.NaN);
        near("too short is NaN", Elm.decode(0x0C, Elm.first(Elm.payloads(L("410C1A\r", "010C"), "410C", 2))), Double.NaN);
        near("multi-ECU: first valid", Elm.decode(0x05, Elm.first(Elm.payloads(L("NO DATA\r4105\r41057B\r41058C\r", "0105"), "4105", 1))), 83);
        near("BUS INIT on the same line", Elm.decode(0x0D, Elm.first(Elm.payloads(L("BUS INIT: ...OK41 0D 14\r", "010D"), "410D", 1))), 20);
        near("coolant", Elm.decode(0x05, new int[]{0x7B}), 83);
        near("load", Elm.decode(0x04, new int[]{255}), 100);
        near("short trim -", Elm.decode(0x06, new int[]{0x70}), -12.5);
        near("long trim +", Elm.decode(0x07, new int[]{0x86}), 4.6875);
        near("timing", Elm.decode(0x0E, new int[]{0x98}), 12);
        near("MAF", Elm.decode(0x10, new int[]{0x01, 0x2C}), 3.0);
        near("module volts", Elm.decode(0x42, new int[]{0x37, 0x14}), 14.1);
        near("fuel", Elm.decode(0x2F, new int[]{0x80}), 50.2);
        near("ATRV 12.6V", Elm.volts("12.6V\r\r"), 12.6);
        near("ATRV garbage", Elm.volts("?\r"), Double.NaN);
        // supported bitmaps merged across units
        boolean[] sup = new boolean[256];
        for (int[] d : Elm.payloads(L("4100BE1FA813\r4100 80 18 00 01\r", "0100"), "4100", 4)) Elm.mark(sup, 0, d);
        check("bitmap: 01 04 05 0C 0D 20 supported", sup[1] && sup[4] && sup[5] && sup[0x0C] && sup[0x0D] && sup[0x20]);
        check("bitmap: 02 0A not supported", !sup[2] && !sup[0x0A]);
        // trouble codes
        check("DTC bytes", Elm.dtc(0x04, 0x20).equals("P0420") && Elm.dtc(0x0A, 0x80).equals("P0A80")
                && Elm.dtc(0x41, 0x23).equals("C0123") && Elm.dtc(0x81, 0x00).equals("B0100") && Elm.dtc(0xC1, 0x00).equals("U0100")
                && Elm.dtc(0x30, 0x00).equals("P3000"));
        check("CAN mode 03, two codes", Elm.dtcs(L("4302 0420 0A80\r", "03"), 0x43, true).equals(Arrays.asList("P0420", "P0A80")));
        check("CAN mode 03, none", Elm.dtcs(L("4300\r", "03"), 0x43, true).isEmpty());
        check("NO DATA = none", Elm.dtcs(L("NO DATA\r", "03"), 0x43, true).isEmpty());
        check("CAN multi-frame",
                Elm.dtcs(L("00C\r0:4305 0420 0A80\r1:0301 3190 4124 AA\r", "03"), 0x43, true)
                        .equals(Arrays.asList("P0420", "P0A80", "P0301", "P3190", "C0124")));
        check("CAN two units, same code merged", Elm.dtcs(L("4301 0420\r4302 0420 0A80\r", "03"), 0x43, true).equals(Arrays.asList("P0420", "P0A80")));
        check("ISO mode 03 padded", Elm.dtcs(L("43 01 33 00 00 00 00\r43 02 34 00 00 00 00\r", "03"), 0x43, false).equals(Arrays.asList("P0133", "P0234")));
        check("CAN with headers", Elm.dtcs(L("7E8 06 43 02 04 20 0A 80\r", "03"), 0x43, true).equals(Arrays.asList("P0420", "P0A80")));
        check("mode 07 pending", Elm.dtcs(L("47010171\r", "07"), 0x47, true).equals(Arrays.asList("P0171")));
        // errors
        try {
            new Elm(script("ATZ", "ELM327 v2.1\r\r", "ATE0", "ATE0\rOK\r\r", "ATL0", "OK", "ATS0", "OK", "ATH0", "OK", "ATSP0", "OK",
                    "0100", "SEARCHING...\rUNABLE TO CONNECT\r\r")).init();
            check("UNABLE TO CONNECT throws NoCar", false);
        } catch (Elm.NoCar e) { check("UNABLE TO CONNECT throws NoCar: " + e.getMessage(), true); }
        try {
            new Elm(script("ATZ", "\r\r", "ATE0", "?\r\r")).init();
            check("no ELM throws", false);
        } catch (Elm.NoCar e) { check("no ELM throws IOException (not NoCar)", false); }
        catch (IOException e) { check("no ELM throws: " + e.getMessage(), true); }
        Elm s = new Elm(script("ATZ", "ELM327 v1.5\r\r", "ATE0", "OK", "ATL0", "OK", "ATS0", "OK", "ATH0", "OK", "ATSP0", "OK",
                "0100", "SEARCHING...\r4100 98 18 00 00\r\r", "ATDPN", "A3", "ATRV", "?",
                "010C", "STOPPED\r", "0105", "?\r", "0104", "CAN ERROR"));
        s.init();
        check("ISO protocol is not CAN", !s.can());
        check("no ATRV, no PID 42: volts not reported", !s.reports("volts"));
        near("STOPPED twice = NaN", s.read("rpm"), Double.NaN);
        near("? = NaN", s.read("coolant"), Double.NaN);
        try { s.read("load"); check("CAN ERROR throws NoCar", false); }
        catch (Elm.NoCar e) { check("CAN ERROR throws NoCar", true); }
        near("unsupported key not asked (map)", s.read("map"), Double.NaN);

        System.out.println("codes: " + ObdCodes.count() + " explained");
        check("at least 120 codes", ObdCodes.count() >= 120);
        for (String c : new String[]{"P0420", "P0A80", "P0A7F", "P0A93", "P0A0F", "P3000", "P3190", "P3191", "P0300", "P0171", "P0455"})
            check(c + " known", ObdCodes.known(c));
        System.out.println("    P0A80: " + ObdCodes.explain("P0A80"));
        System.out.println("    P1349 (fallback): " + ObdCodes.explain("P1349"));
        System.out.println("    P0198 (fallback): " + ObdCodes.explain("P0198"));
        System.out.println("    B1650 (fallback): " + ObdCodes.explain("B1650"));
        System.out.println("    U0402 (fallback): " + ObdCodes.explain("U0402"));
        check("fallback by letter", ObdCodes.explain("C0999").startsWith("Chassis") && ObdCodes.explain("U1234").contains("maker"));

        int port = a.length > 0 ? Integer.parseInt(a[0]) : 35000;
        System.out.println("live session with fake_elm.py on port " + port);
        Socket sock;
        try { sock = new Socket("127.0.0.1", port); }
        catch (IOException e) { System.out.println("  (fake_elm.py not running: skipped)"); summary(); return; }
        sock.setTcpNoDelay(true);
        Elm elm = new Elm(new Elm.StreamLink(sock.getInputStream(), sock.getOutputStream()));
        long t0 = System.currentTimeMillis();
        String v = elm.init();
        System.out.println("  init " + (System.currentTimeMillis() - t0) + " ms: " + v + ", protocol " + elm.protocol());
        check("version", v.equals("ELM327 v1.5"));
        check("CAN", elm.can());
        List<String> rep = new ArrayList<>(), not = new ArrayList<>();
        for (String k : Elm.KEYS) (elm.reports(k) ? rep : not).add(k);
        System.out.println("  reports " + rep + "; not " + not);
        check("map not reported", !elm.reports("map"));
        check("rpm/speed/coolant/fuel/volts reported", elm.reports("rpm") && elm.reports("speed") && elm.reports("coolant") && elm.reports("fuel") && elm.reports("volts"));
        for (int round = 0; round < 3; round++) {
            StringBuilder sb = new StringBuilder("  ");
            t0 = System.currentTimeMillis();
            for (String k : Elm.KEYS) sb.append(k).append('=').append(fmt(elm.read(k))).append(' ');
            System.out.println(sb + "(" + (System.currentTimeMillis() - t0) + " ms)");
            Thread.sleep(700);
        }
        near("ambient: in bitmap but NO DATA", elm.read("ambient"), Double.NaN);
        double fuel = elm.read("fuel");
        check("fuel ~55%", Math.abs(fuel - 54.9) < 0.5);
        List<String> stored = elm.codes(3), pending = elm.codes(7);
        System.out.println("  stored " + stored + ", pending " + pending);
        check("stored has P0420 and P0A80", stored.contains("P0420") && stored.contains("P0A80"));
        check("pending P0171", pending.equals(Arrays.asList("P0171")));
        for (String c : stored) System.out.println("    " + c + ": " + ObdCodes.explain(c));
        check("clear accepted", elm.clear());
        check("no codes after clear", elm.codes(3).isEmpty() && elm.codes(7).isEmpty());
        sock.close();
        summary();
    }

    static String fmt(double v) { return Double.isNaN(v) ? "NaN" : String.format(java.util.Locale.US, "%.1f", v); }

    static void summary() {
        System.out.println(pass + " passed, " + fail + " failed");
        if (fail > 0) System.exit(1);
    }
}
