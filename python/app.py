#!/usr/bin/env python3
"""Read TPMS pressure, temperature and sensor IDs from a 2014 Toyota Camry
through an ELM327 adapter (Python port of Camry-TPMS.ps1).

Run while parked, ignition ON. Close other OBD apps first.
    python camry_tpms.py --port COM6 --log scan.txt
Temporary adapter settings only. No code clearing or sensor registration.
"""
import argparse
import re
import sys
import time
from datetime import datetime

import serial  # pip install pyserial


class Elm:
    def __init__(self, port, log=None, verbose=False, baud=38400):
        self.ser = serial.Serial(port, baud, timeout=6, write_timeout=2)
        self.log = log
        self.verbose = verbose

    def write_result(self, line):
        print(line)
        if self.log:
            with open(self.log, "a", encoding="utf-8") as f:
                f.write(line + "\n")

    def query(self, command):
        start = time.monotonic()
        self.ser.write((command + "\r").encode("ascii"))
        raw = self.ser.read_until(b">")
        if not raw.endswith(b">"):
            raise TimeoutError(f"No prompt after {command!r}")
        answer = raw[:-1].decode("ascii", errors="ignore").strip().upper()
        ms = int((time.monotonic() - start) * 1000)
        trace = f"{command:<18} {ms:>5} ms  {' '.join(answer.split())}"
        if self.verbose:
            print(trace)
        if self.log:
            with open(self.log, "a", encoding="utf-8") as f:
                f.write(trace + "\n")
        return answer

    def set_adapter(self, *commands):
        for c in commands:
            reply = self.query(c)
            if not re.search(r"(^|\s)OK$", reply):
                raise RuntimeError(f"Adapter rejected {c} ({reply})")

    def read_tire_block(self, data_code, attempts):
        """Return the 5-byte block (10 hex chars) for a data code, or a partial."""
        partial = None
        request = f"2A0221{data_code}00000000"
        for _ in range(attempts):
            first = None
            for cmd in (request, "2A30000000000000", "2A30000000000000"):
                raw = self.query(cmd)
                if re.search(r"ERROR|UNABLE|STOPPED|\?", raw):
                    raise RuntimeError(f"{cmd} returned {raw}")
                for line in re.split(r"[\r\n]+", raw):
                    hexs = re.sub(r"\s", "", line)
                    m = re.fullmatch(rf"7582A100761{data_code}([0-9A-F]{{6}})", hexs)
                    if m:
                        first = partial = m.group(1)
                        continue
                    m = re.fullmatch(r"7582A21([0-9A-F]{4})[0-9A-F]{0,8}", hexs)
                    if m and first:
                        return first + m.group(1)
                    if hexs.startswith("7582A10"):
                        first = None
        return partial

    def read_sensor_ids(self, attempts):
        ids = {}
        for _ in range(attempts):
            if len(ids) >= 4:
                break
            for pid in ("0F", "10", "11", "12"):
                if pid in ids:
                    continue
                raw = self.query(f"2A0221{pid}00000000")
                for line in re.split(r"[\r\n]+", raw):
                    m = re.fullmatch(r"7582A0661(0F|10|11|12)([0-9A-F]{8})",
                                     re.sub(r"\s", "", line))
                    if m:
                        ids[m.group(1)] = m.group(2)[1:]
        return ids


def format_sample(block, index, kind):
    if not block or len(block) < 2 * (index + 1):
        return "no reply"
    n = int(block[2 * index:2 * index + 2], 16)
    if n in (0, 255):
        return f"unavailable ({n:02X})"
    if kind == "psi":
        return f"{(n / 58.0 - 0.5) * 14.50377:.1f} psi"
    return f"{(n - 40) * 1.8 + 32:.1f} F"


def main():
    ap = argparse.ArgumentParser(description=__doc__,
                                 formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("--port", default="COM6", help="COM port (default COM6)")
    ap.add_argument("--attempts", type=int, default=12, choices=range(1, 25),
                    metavar="1-24", help="retries per read (default 12)")
    ap.add_argument("--log", help="append a trace to this file")
    ap.add_argument("-v", "--verbose", action="store_true",
                    help="print every adapter command and reply")
    args = ap.parse_args()
    if not re.fullmatch(r"COM[0-9]+", args.port):
        ap.error("port must look like COM6")

    elm = Elm(args.port, args.log, args.verbose)
    identified = False
    try:
        elm.write_result(f"Camry TPMS   {datetime.now().isoformat(timespec='seconds')}   {args.port}")
        if "ELM327" not in elm.query("ATI"):
            raise RuntimeError("Unexpected adapter response to ATI")
        identified = True
        elm.query("ATZ")
        elm.set_adapter("ATE0")
        elm.write_result(elm.query("ATI") + "   " + elm.query("ATRV"))
        elm.set_adapter("ATTP6", "ATH1", "ATS1")
        if not re.search(r"7E8\s+06\s+41\s+00", elm.query("0100")):
            raise RuntimeError("Engine did not respond on CAN. Check ignition and connection.")

        # Verify raw CAN mode and the receive filter before talking to the TPMS ECU.
        elm.set_adapter("ATAL", "ATCAF0", "ATCFC0", "ATSH7E0", "ATCRA758")
        blocked = elm.query("0201000000000000")
        elm.set_adapter("ATCRA7E8")
        allowed = elm.query("0201000000000000")
        if "NO DATA" not in blocked or not re.search(r"7E8\s+06\s+41\s+00", allowed):
            raise RuntimeError("Raw CAN or receive filter test failed.")
        elm.write_result("Engine response, raw CAN and receive filter verified.")

        elm.set_adapter("ATSH750", "ATCRA758", "ATAT0", "ATST32")
        elm.write_result("Reading pressure, temperature and sensor IDs...")
        pressure = elm.read_tire_block("30", args.attempts)
        time.sleep(0.8)
        temperature = elm.read_tire_block("16", args.attempts)
        ids = elm.read_sensor_ids(args.attempts)

        elm.write_result(f"Raw pressure [{pressure}]   temperature [{temperature}]")
        elm.write_result("Slot   Sensor ID    Pressure             Temperature")
        for j in range(4):
            label = ids.get(f"{15 + j:02X}", "no reply")
            elm.write_result(f"{j + 1:<7}{label:<13}"
                             f"{format_sample(pressure, j, 'psi'):<21}"
                             f"{format_sample(temperature, j, 'temp')}")
        elm.write_result("Slots are registration order. Check cold pressures with a gauge against the door placard.")
        if not pressure or len(pressure) < 10 or not temperature or len(temperature) < 10:
            elm.write_result("Incomplete frames. Retry with --attempts 24.")
    finally:
        if identified and elm.ser.is_open:
            try:
                elm.ser.write(b"ATZ\r")
                elm.ser.read_until(b">")
            except Exception:
                print("Warning: adapter reset unconfirmed.", file=sys.stderr)
        elm.ser.close()


if __name__ == "__main__":
    try:
        main()
    except Exception as e:
        sys.exit(f"Error: {e}")
