#!/usr/bin/env python3
"""A pretend ELM327 Wi-Fi OBD adapter in a running petrol hybrid, for testing the Engine page without a car.

    python3 fake_elm.py [--port 35000] [--coolant 108] [--volts 11.6] [--many] [--quiet]

Listens on TCP (default 35000, like real Wi-Fi adapters; the emulator reaches the Mac at 10.0.2.2). Answers like
an ELM327 v1.5 on CAN 11-bit 500k (protocol 6):
  - ATZ / ATE0 / ATL0 / ATS0 / ATS1 / ATH0 / ATH1 / ATSP0 / ATDPN / ATRV / ATI; other AT commands: OK
  - the first 0100 says SEARCHING... first; 0100 is answered by two control units (engine and hybrid), so the
    supported bitmaps have to be merged
  - supported: 04 05 06 07 0C 0D 0E 0F 10 11 2F 42 46; not supported: 0B (intake pressure; this engine has an
    air-flow meter). 0146 (ambient) is in the bitmap but answers NO DATA, to exercise a missing reading
  - RPM drops to 0 now and then (the engine stops: electric driving), speed swings 0 to 70 km/h, coolant warms
    from 40 to 88 C; --coolant and --volts fix those (to test the warnings)
  - mode 03: P0420 and P0A80 stored (--many adds three more: a multi-frame answer); mode 07: P0171 pending;
    mode 04 clears both
  - unknown commands: ?
"""
import argparse
import math
import socket
import threading
import time

SUPPORTED = [0x04, 0x05, 0x06, 0x07, 0x0C, 0x0D, 0x0E, 0x0F, 0x10, 0x11, 0x20, 0x2F, 0x40, 0x42, 0x46]


def bitmap(base):
    bits = 0
    for p in SUPPORTED:
        if base < p <= base + 32:
            bits |= 1 << (32 - (p - base))
    return [(bits >> s) & 0xFF for s in (24, 16, 8, 0)]


class Car:
    def __init__(self, coolant=None, volts=None):
        self.t0 = time.time()
        self.coolant_fixed = coolant
        self.volts_fixed = volts
        self.stored = ["P0420", "P0A80"]
        self.pending = ["P0171"]
        self.lock = threading.Lock()

    def t(self):
        return time.time() - self.t0

    def speed(self):
        return max(0.0, 35 + 35 * math.sin(self.t() / 9.0))

    def rpm(self):
        t = self.t()
        if (t % 20) < 6:       # the engine rests: electric driving
            return 0.0
        return 1100 + 1300 * abs(math.sin(t / 4.0)) + self.speed() * 6

    def coolant(self):
        if self.coolant_fixed is not None:
            return self.coolant_fixed
        return min(88.0, 40 + self.t() * 2)

    def volts(self):
        if self.volts_fixed is not None:
            return self.volts_fixed
        return 14.1 + 0.1 * math.sin(self.t())

    def pid(self, p):
        """Data bytes for mode 01 PID p, or None for NO DATA."""
        if p in (0x00, 0x20, 0x40):
            return bitmap(p)
        if p not in SUPPORTED or p == 0x46:
            return None
        rpm = self.rpm()
        if p == 0x0C:
            v = int(rpm * 4)
            return [v >> 8, v & 0xFF]
        if p == 0x0D:
            return [int(self.speed())]
        if p == 0x05:
            return [int(self.coolant() + 40)]
        if p == 0x04:
            return [int(0 if rpm == 0 else 30 + 40 * abs(math.sin(self.t() / 3)) ) * 255 // 100]
        if p == 0x11:
            return [int(0 if rpm == 0 else 12 + 25 * abs(math.sin(self.t() / 5))) * 255 // 100]
        if p == 0x0F:
            return [32 + 40]
        if p == 0x10:
            v = int((0 if rpm == 0 else 2.5 + rpm / 400) * 100)
            return [v >> 8, v & 0xFF]
        if p == 0x06:
            return [128 + int(3 * math.sin(self.t()) * 1.28)]
        if p == 0x07:
            return [128 + int(4.7 * 1.28)]          # +4.7 %
        if p == 0x0E:
            return [int((12 + 64) * 2)]             # 12 degrees
        if p == 0x2F:
            return [int(55 * 255 / 100)]
        if p == 0x42:
            v = int(self.volts() * 1000)
            return [v >> 8, v & 0xFF]
        return None

    @staticmethod
    def code_bytes(code):
        sys = "PCBU".index(code[0])
        a = (sys << 6) | (int(code[1]) << 4) | int(code[2], 16)
        b = int(code[3:5], 16)
        return [a, b]


def handle(conn, car, quiet):
    echo, spaces, headers, searched = True, True, False, False
    buf = b""

    def fmt(bs):
        return (" " if spaces else "").join("%02X" % b for b in bs)

    def frame(bs, ecu="7E8"):
        body = fmt(bs)
        if headers:
            return ecu + (" " if spaces else "") + fmt([len(bs)]) + (" " if spaces else "") + body
        return body

    try:
        while True:
            data = conn.recv(256)
            if not data:
                return
            buf += data
            while b"\r" in buf:
                raw, buf = buf.split(b"\r", 1)
                cmd = raw.decode("ascii", "replace").strip().upper().replace(" ", "")
                if not cmd:
                    continue
                out = []
                if echo:
                    out.append(raw.decode("ascii", "replace").strip())
                if cmd.startswith("AT"):
                    a = cmd[2:]
                    if a == "Z":
                        echo, spaces, headers, searched = True, True, False, False
                        out = ["", "", "ELM327 v1.5"]
                    elif a in ("I",):
                        out.append("ELM327 v1.5")
                    elif a == "E0":
                        echo = False
                        out.append("OK")
                    elif a == "E1":
                        echo = True
                        out.append("OK")
                    elif a in ("S0", "S1"):
                        spaces = a == "S1"
                        out.append("OK")
                    elif a in ("H0", "H1"):
                        headers = a == "H1"
                        out.append("OK")
                    elif a == "DPN":
                        out.append("A6")
                    elif a == "RV":
                        out.append("%.1fV" % car.volts())
                    else:
                        out.append("OK")
                elif all(c in "0123456789ABCDEF" for c in cmd) and len(cmd) >= 2:
                    mode = int(cmd[:2], 16)
                    if mode == 0x01 and len(cmd) >= 4:
                        p = int(cmd[2:4], 16)
                        if not searched:
                            out.append("SEARCHING...")
                            searched = True
                            time.sleep(0.3)
                        d = car.pid(p)
                        if d is None:
                            out.append("NO DATA")
                        else:
                            out.append(frame([0x41, p] + d))
                            if p == 0x00:      # the hybrid control unit answers too, with its own bitmap
                                out.append(frame([0x41, 0x00, 0x80, 0x18, 0x00, 0x01], "7EA"))
                    elif mode in (0x03, 0x07):
                        with car.lock:
                            codes = list(car.stored if mode == 0x03 else car.pending)
                        bs = [0x40 + mode, len(codes)]
                        for c in codes:
                            bs += Car.code_bytes(c)
                        if len(bs) <= 7:
                            out.append(frame(bs))
                        else:              # an ISO-TP multi-frame answer, as the ELM prints it with headers off
                            out.append("%03X" % len(bs))
                            rest = bs[6:]
                            chunks = [bs[:6]] + [rest[i:i + 7] for i in range(0, len(rest), 7)]
                            for i, ch in enumerate(chunks):
                                pad = ch + [0xAA] * ((6 if i == 0 else 7) - len(ch))
                                out.append("%X:%s%s" % (i % 16, " " if spaces else "", fmt(pad)))
                    elif mode == 0x04:
                        with car.lock:
                            car.stored, car.pending = [], []
                        out.append(frame([0x44]))
                    else:
                        out.append("NO DATA")
                else:
                    out.append("?")
                reply = "\r".join(out) + "\r\r>"
                if not quiet:
                    print("<", cmd, "->", " | ".join(o for o in out if o))
                conn.sendall(reply.encode("ascii"))
    except (ConnectionResetError, BrokenPipeError):
        pass
    finally:
        conn.close()


def main():
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("--port", type=int, default=35000)
    ap.add_argument("--host", default="0.0.0.0")
    ap.add_argument("--coolant", type=float, help="fix the coolant temperature (C)")
    ap.add_argument("--volts", type=float, help="fix the battery voltage")
    ap.add_argument("--many", action="store_true", help="store five codes (a multi-frame answer)")
    ap.add_argument("--quiet", action="store_true")
    a = ap.parse_args()
    car = Car(a.coolant, a.volts)
    if a.many:
        car.stored += ["P0301", "P3190", "C1241"]
    s = socket.socket(socket.AF_INET, socket.SOCK_STREAM)
    s.setsockopt(socket.SOL_SOCKET, socket.SO_REUSEADDR, 1)
    s.bind((a.host, a.port))
    s.listen(4)
    print("fake ELM327 on port %d" % a.port, flush=True)
    while True:
        c, _ = s.accept()
        threading.Thread(target=handle, args=(c, car, a.quiet), daemon=True).start()


if __name__ == "__main__":
    main()
