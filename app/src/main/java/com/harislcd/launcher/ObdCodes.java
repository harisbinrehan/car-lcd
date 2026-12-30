package com.harislcd.launcher;

import java.util.HashMap;
import java.util.Locale;

/**
 * Trouble codes in plain words, one short sentence each, written for the driver rather than a mechanic: what is
 * wrong and, where it matters, whether it is urgent. The common generic codes plus the Toyota hybrid ones a
 * Vitz / Aqua hybrid can show. Anything else gets a general line from its letter and group. Plain Java.
 */
final class ObdCodes {
    private ObdCodes() {}

    private static final String[] T = {
            // ---- valve timing and oxygen-sensor heaters
            "P0010", "The intake valve-timing control has an electrical fault; the engine may run rough or lack power.",
            "P0011", "The intake valve timing is more advanced than the engine asked for; often low or old oil.",
            "P0012", "The intake valve timing is later than the engine asked for; often low or old oil.",
            "P0016", "The crankshaft and camshaft sensors disagree; the timing chain may have stretched.",
            "P0030", "The heater of the front oxygen sensor has an electrical fault.",
            "P0031", "The heater of the front oxygen sensor reads too low: usually a failed sensor or its fuse.",
            "P0032", "The heater of the front oxygen sensor reads too high: a wiring short or a failed sensor.",
            "P0036", "The heater of the rear oxygen sensor has an electrical fault.",
            "P0037", "The heater of the rear oxygen sensor reads too low: usually a failed sensor.",
            "P0038", "The heater of the rear oxygen sensor reads too high: a wiring short or a failed sensor.",
            // ---- fuel and air metering
            "P0100", "The air-flow sensor, which measures air going into the engine, has an electrical fault.",
            "P0101", "The air-flow sensor reads air that does not fit the engine's load: a dirty sensor or an air leak.",
            "P0102", "The air-flow sensor signal is too low: a loose plug, broken wire or failed sensor.",
            "P0103", "The air-flow sensor signal is too high: a wiring short or failed sensor.",
            "P0104", "The air-flow sensor signal keeps dropping out: check its plug.",
            "P0105", "The intake pressure sensor has an electrical fault.",
            "P0106", "The intake pressure reading does not fit the engine's load: a vacuum leak or a bad sensor.",
            "P0107", "The intake pressure sensor signal is too low.",
            "P0108", "The intake pressure sensor signal is too high.",
            "P0109", "The intake pressure sensor signal keeps dropping out.",
            "P0110", "The intake air temperature sensor has an electrical fault.",
            "P0111", "The intake air temperature reading is not believable.",
            "P0112", "The intake air temperature sensor reads too hot: a wiring short or failed sensor.",
            "P0113", "The intake air temperature sensor reads too cold: often an unplugged sensor.",
            "P0114", "The intake air temperature signal keeps dropping out.",
            "P0115", "The engine coolant temperature sensor has an electrical fault; the fan may run all the time.",
            "P0116", "The coolant temperature reading is not believable for how long the engine has run.",
            "P0117", "The coolant temperature sensor reads too hot: a wiring short or failed sensor.",
            "P0118", "The coolant temperature sensor reads too cold: often an unplugged or failed sensor.",
            "P0119", "The coolant temperature signal keeps dropping out.",
            "P0120", "The throttle position sensor has an electrical fault; the car may limit power.",
            "P0121", "The throttle position reading does not fit the other sensors.",
            "P0122", "The throttle position sensor signal is too low.",
            "P0123", "The throttle position sensor signal is too high.",
            "P0124", "The throttle position signal keeps dropping out.",
            "P0125", "The engine takes too long to warm up enough for fuel control: often a thermostat stuck open.",
            "P0126", "The engine does not stay warm enough: often a thermostat stuck open.",
            "P0128", "The engine runs cooler than it should: the thermostat is most likely stuck open.",
            "P0130", "The front oxygen sensor has an electrical fault.",
            "P0131", "The front oxygen sensor reads too low.",
            "P0132", "The front oxygen sensor reads too high.",
            "P0133", "The front oxygen sensor answers too slowly: it is getting old.",
            "P0134", "The front oxygen sensor shows no signal.",
            "P0135", "The heater of the front oxygen sensor does not work: usually the sensor needs replacing.",
            "P0136", "The rear oxygen sensor, after the catalytic converter, has an electrical fault.",
            "P0137", "The rear oxygen sensor reads too low: an exhaust leak or failed sensor.",
            "P0138", "The rear oxygen sensor reads too high.",
            "P0139", "The rear oxygen sensor answers too slowly: it is getting old.",
            "P0140", "The rear oxygen sensor shows no signal.",
            "P0141", "The heater of the rear oxygen sensor does not work: usually the sensor needs replacing.",
            "P0150", "The front oxygen sensor on the second bank has an electrical fault.",
            "P0151", "The front oxygen sensor on the second bank reads too low.",
            "P0152", "The front oxygen sensor on the second bank reads too high.",
            "P0153", "The front oxygen sensor on the second bank answers too slowly.",
            "P0154", "The front oxygen sensor on the second bank shows no signal.",
            "P0155", "The heater of the second bank's front oxygen sensor does not work.",
            "P0156", "The rear oxygen sensor on the second bank has an electrical fault.",
            "P0157", "The rear oxygen sensor on the second bank reads too low.",
            "P0158", "The rear oxygen sensor on the second bank reads too high.",
            "P0159", "The rear oxygen sensor on the second bank answers too slowly.",
            "P0160", "The rear oxygen sensor on the second bank shows no signal.",
            "P0161", "The heater of the second bank's rear oxygen sensor does not work.",
            "P0170", "The engine has to correct its fuel mixture more than it should.",
            "P0171", "The engine runs too lean (too much air): an air leak, a dirty air-flow sensor or weak fuel pump.",
            "P0172", "The engine runs too rich (too much fuel): a leaking injector, dirty air filter or bad sensor.",
            "P0173", "The second bank has to correct its fuel mixture more than it should.",
            "P0174", "The second bank runs too lean: an air leak or weak fuel supply.",
            "P0175", "The second bank runs too rich.",
            "P0190", "The fuel pressure sensor has an electrical fault.",
            // ---- injectors, fuel pump
            "P0200", "An injector circuit has an electrical fault.",
            "P0201", "The fuel injector of cylinder 1 has an electrical fault; that cylinder may misfire.",
            "P0202", "The fuel injector of cylinder 2 has an electrical fault; that cylinder may misfire.",
            "P0203", "The fuel injector of cylinder 3 has an electrical fault; that cylinder may misfire.",
            "P0204", "The fuel injector of cylinder 4 has an electrical fault; that cylinder may misfire.",
            "P0220", "The second throttle position sensor has an electrical fault; the car may limit power.",
            "P0222", "The second throttle position sensor signal is too low.",
            "P0223", "The second throttle position sensor signal is too high.",
            "P0230", "The fuel pump circuit has an electrical fault; the engine may not start.",
            // ---- misfires
            "P0300", "The engine is misfiring in more than one cylinder; a flashing check-engine light means slow down now.",
            "P0301", "Cylinder 1 is misfiring: usually its spark plug or ignition coil.",
            "P0302", "Cylinder 2 is misfiring: usually its spark plug or ignition coil.",
            "P0303", "Cylinder 3 is misfiring: usually its spark plug or ignition coil.",
            "P0304", "Cylinder 4 is misfiring: usually its spark plug or ignition coil.",
            "P0305", "Cylinder 5 is misfiring: usually its spark plug or ignition coil.",
            "P0306", "Cylinder 6 is misfiring: usually its spark plug or ignition coil.",
            "P0307", "Cylinder 7 is misfiring: usually its spark plug or ignition coil.",
            "P0308", "Cylinder 8 is misfiring: usually its spark plug or ignition coil.",
            "P0325", "The knock sensor has an electrical fault; the engine may lose a little power.",
            "P0327", "The knock sensor signal is too low: often its plug or wiring.",
            "P0328", "The knock sensor signal is too high.",
            "P0335", "The crankshaft position sensor has a fault; the engine may stall or not start.",
            "P0336", "The crankshaft position signal is irregular; the engine may stall.",
            "P0340", "The camshaft position sensor has a fault; starting may take longer.",
            "P0341", "The camshaft position signal does not fit the crankshaft's.",
            "P0351", "Ignition coil 1 has an electrical fault; cylinder 1 may misfire.",
            "P0352", "Ignition coil 2 has an electrical fault; cylinder 2 may misfire.",
            "P0353", "Ignition coil 3 has an electrical fault; cylinder 3 may misfire.",
            "P0354", "Ignition coil 4 has an electrical fault; cylinder 4 may misfire.",
            // ---- emission controls
            "P0400", "The exhaust gas recirculation (EGR) flow is not right.",
            "P0401", "Too little exhaust gas is recirculated: the EGR valve or passages are often clogged with soot.",
            "P0402", "Too much exhaust gas is recirculated: the EGR valve may be stuck open.",
            "P0403", "The EGR valve circuit has an electrical fault.",
            "P0420", "The catalytic converter is not cleaning the exhaust well enough; not urgent, but it fails emissions tests.",
            "P0421", "The catalytic converter is slow to start working when cold.",
            "P0430", "The second catalytic converter is not cleaning the exhaust well enough.",
            "P0440", "The fuel vapour system has a fault: first check the fuel cap is tight.",
            "P0441", "The fuel vapour purge flow is not right: often the purge valve.",
            "P0442", "A small leak in the fuel vapour system: check the fuel cap and its seal.",
            "P0443", "The fuel vapour purge valve has an electrical fault.",
            "P0446", "The fuel vapour system's vent valve is not working.",
            "P0450", "The fuel tank pressure sensor has a fault.",
            "P0451", "The fuel tank pressure reading is not believable.",
            "P0452", "The fuel tank pressure sensor signal is too low.",
            "P0453", "The fuel tank pressure sensor signal is too high.",
            "P0455", "A large leak in the fuel vapour system: the fuel cap is most likely loose or missing.",
            "P0456", "A very small leak in the fuel vapour system: check the fuel cap seal first.",
            "P0460", "The fuel level sensor has an electrical fault; the fuel gauge may be wrong.",
            "P0461", "The fuel level reading is not believable; the fuel gauge may be wrong.",
            "P0462", "The fuel level sensor signal is too low; the fuel gauge may read empty.",
            "P0463", "The fuel level sensor signal is too high; the fuel gauge may read full.",
            "P0480", "The radiator fan control has an electrical fault: watch the engine temperature.",
            "P0481", "The second radiator fan control has an electrical fault: watch the engine temperature.",
            // ---- speed, idle and supply voltage
            "P0500", "The vehicle speed sensor has a fault; the speedometer or cruise control may not work.",
            "P0501", "The vehicle speed reading is not believable.",
            "P0503", "The vehicle speed signal keeps dropping out.",
            "P0505", "The idle speed control has a fault; the engine may idle unevenly or stall.",
            "P0506", "The engine idles slower than it should: often a dirty throttle body.",
            "P0507", "The engine idles faster than it should: often an air leak or dirty throttle body.",
            "P0560", "The 12-volt supply to the engine computer is not right.",
            "P0562", "The 12-volt supply is too low: a weak battery or charging fault.",
            "P0563", "The 12-volt supply is too high: the charging is overcharging the battery.",
            // ---- computer
            "P0600", "Two of the car's computers cannot talk to each other properly.",
            "P0601", "The engine computer's memory failed its self-check.",
            "P0603", "The engine computer lost its learned settings, often after the battery was disconnected.",
            "P0604", "The engine computer's memory has a fault.",
            "P0606", "The engine computer's processor has a fault.",
            "P0607", "The engine computer is not working as it should.",
            "P0617", "The starter circuit is on when it should not be.",
            "P0630", "The car's identity number (VIN) is not programmed in the engine computer.",
            // ---- transmission
            "P0700", "The gearbox computer has found a fault; it may hold one gear to protect itself.",
            "P0705", "The gear selector position sensor has a fault.",
            "P0710", "The gearbox oil temperature sensor has a fault.",
            "P0711", "The gearbox oil temperature reading is not believable.",
            "P0715", "The gearbox input speed sensor has a fault; shifts may be harsh.",
            "P0720", "The gearbox output speed sensor has a fault; shifts may be harsh.",
            "P0725", "The gearbox does not get a good engine speed signal.",
            "P0730", "The gearbox is in the wrong gear ratio: slipping or a valve fault.",
            "P0740", "The torque converter lock-up has an electrical fault.",
            "P0741", "The torque converter lock-up is stuck off; fuel use goes up.",
            "P0750", "Gearbox shift valve A has an electrical fault.",
            "P0755", "Gearbox shift valve B has an electrical fault.",
            "P0760", "Gearbox shift valve C has an electrical fault.",
            "P0770", "Gearbox shift valve E has an electrical fault.",
            // ---- newer generic codes that Toyotas use often
            "P2195", "The front air-fuel sensor is stuck reading lean: a failing sensor or an air leak.",
            "P2196", "The front air-fuel sensor is stuck reading rich: a failing sensor or too much fuel.",
            "P2237", "The front air-fuel sensor's circuit has an electrical fault.",
            "P2238", "The front air-fuel sensor's circuit reads too low.",
            "P2239", "The front air-fuel sensor's circuit reads too high.",
            "P2401", "The fuel vapour leak-check pump has an electrical fault.",
            "P2419", "The fuel vapour switching valve has an electrical fault.",
            "P2420", "The fuel vapour switching valve circuit reads too high.",
            "P2610", "The engine computer's switched-off timer is not right.",
            "P2A00", "The front air-fuel sensor's reading is out of range: it is getting old.",
            // ---- Toyota hybrid system (Vitz / Aqua hybrid, Prius family)
            "P0A08", "The hybrid system's 12-volt converter is not working: the 12-volt battery is not being charged.",
            "P0A09", "The hybrid system's 12-volt converter reports a low signal: the 12-volt battery may not be charged.",
            "P0A0D", "A safety interlock on the high-voltage system is open: a cover or plug is not seated.",
            "P0A0F", "The hybrid system tried to start the engine and it did not start: fuel, spark or an engine fault.",
            "P0A1A", "The hybrid system's generator control has a fault; the car may limit power.",
            "P0A1D", "The hybrid control computer has an internal fault; have it checked soon.",
            "P0A1F", "The hybrid battery's monitoring computer has a fault.",
            "P0A3F", "The drive motor's position sensor has a fault; the car may not move or may limit power.",
            "P0A4B", "The generator's position sensor has a fault; the car may limit power.",
            "P0A78", "The inverter for the drive motor reports a fault; the car may limit power or stop.",
            "P0A7A", "The inverter for the generator reports a fault; the car may limit power.",
            "P0A7F", "The hybrid battery has worn and holds less charge; fuel use goes up and it may soon need replacing.",
            "P0A80", "One part of the hybrid battery has weakened: the battery needs repair or replacing soon.",
            "P0A81", "The hybrid battery's cooling fan has a fault: keep the air vent under the rear seat clear.",
            "P0A84", "The hybrid battery's cooling fan signal is too low.",
            "P0A85", "The hybrid battery's cooling fan signal is too high.",
            "P0A90", "The drive motor is not performing as it should; the car may limit power.",
            "P0A92", "The hybrid generator is not performing as it should.",
            "P0A93", "The inverter cooling is not working well: often the inverter coolant pump or low coolant. Get it checked soon.",
            "P0A94", "The hybrid voltage booster is not working properly; the car may limit power.",
            "P0A95", "The high-voltage fuse has blown; the car may not drive in READY mode.",
            "P0A9B", "The hybrid battery's temperature sensor has a fault.",
            "P0AA1", "A main relay of the hybrid battery is stuck closed.",
            "P0AA6", "High voltage is leaking to the car body: unsafe, have it checked at once and do not touch orange cables.",
            "P0ABF", "The hybrid battery's current sensor has a fault.",
            "P0AC0", "The hybrid battery's current sensor reading is not believable.",
            "P0AFA", "The hybrid battery voltage is too low.",
            "P3000", "The hybrid battery control system has found a fault; look for other P0A codes for the detail.",
            "P3004", "A high-voltage power cable fault was found.",
            "P3009", "High voltage is leaking to the car body: have it checked at once and do not touch orange cables.",
            "P3100", "The hybrid control computer has found a fault.",
            "P3125", "The inverter and converter unit has found a fault; the car may limit power.",
            "P3190", "The engine is making less power than the hybrid system expects: often low fuel or a dirty air filter.",
            "P3191", "The engine did not start when the hybrid system asked: check the fuel first.",
            "P3193", "The engine stopped because the fuel ran out: fill up, then the light goes off after a few drives.",
            // ---- network
            "U0001", "The car's main data network between computers has a fault.",
            "U0073", "A computer's link to the data network has switched off.",
            "U0100", "Other computers lost contact with the engine computer.",
            "U0101", "Other computers lost contact with the gearbox computer.",
            "U0121", "Other computers lost contact with the ABS brake computer.",
            "U0140", "Other computers lost contact with the body computer.",
            "U0155", "Other computers lost contact with the instrument cluster.",
            "U0293", "Other computers lost contact with the hybrid control computer.",
            // ---- chassis (Toyota)
            "C1201", "The stability control is switched off because the engine or hybrid system has a fault.",
            "C1241", "The brake computer saw a low 12-volt supply: check the 12-volt battery.",
            "C1259", "The hybrid system's regenerative braking reported a fault; normal brakes still work.",
            "C1310", "The stability control saw a hybrid system fault.",
    };

    private static final HashMap<String, String> MAP = new HashMap<>();
    static {
        for (int i = 0; i + 1 < T.length; i += 2) MAP.put(T[i], T[i + 1]);
    }

    static int count() { return MAP.size(); }

    static boolean known(String code) { return code != null && MAP.containsKey(code.toUpperCase(Locale.US)); }

    /** The code in plain words; a general line from its letter and group when it is not in the list. */
    static String explain(String code) {
        if (code == null || code.length() != 5) return "A trouble code this page cannot read.";
        String c = code.toUpperCase(Locale.US);
        String s = MAP.get(c);
        if (s != null) return s;
        char sys = c.charAt(0), kind = c.charAt(1), group = c.charAt(2);
        // SAE J2012: x1 is the maker's own; so are C2/B2/U2 and P3000-P33FF
        boolean maker = kind == '1' || (sys != 'P' && kind == '2') || (sys == 'P' && kind == '3' && group <= '3');
        String whose = maker ? "specific to this car's maker" : "a standard code";
        switch (sys) {
            case 'P':
                if (maker) return "Engine or drivetrain fault specific to this car's maker; a scanner with the maker's codes can say more.";
                return "Engine or drivetrain fault, a standard code: " + powertrain(kind, group) + ".";
            case 'C': return "Chassis fault (brakes, steering or suspension), " + whose + ".";
            case 'B': return "Body fault (airbags, seats, lights, air conditioning or locks), " + whose + ".";
            case 'U': return "Fault in the data network between the car's computers, " + whose + ".";
            default: return "A trouble code this page cannot read.";
        }
    }

    /** What the third character says about a P code's area. */
    private static String powertrain(char kind, char group) {
        if (kind == '0' && group == 'A') return "hybrid system, emission related";
        if (kind == '0' || kind == '2') {
            switch (group) {
                case '0': return kind == '2' ? "fuel and air control or emissions" : "fuel, air or emission control";
                case '1': case '2': return "fuel and air metering";
                case '3': return "ignition or misfire";
                case '4': return "emission control";
                case '5': return "speed, idle control or supply voltage";
                case '6': return "engine computer or its outputs";
                case '7': case '8': case '9': return "transmission";
                case 'A': case 'B': case 'C': return "hybrid system";
                default: return "emission related";
            }
        }
        return "emission related";
    }
}
