#!/usr/bin/env python3
"""Exercise production restore regexes in native ICU, independently of OpenJDK.

Requires Python 3 and native libicui18n/libicuuc. No pip packages are needed.
Run from any directory: python3 path/to/verify_icu_patterns.py
The saved checkpoint and Java-evaluated patterns were emitted by
CheckpointFixture.java.txt from the production simulation and source expressions.
This verifies ICU parsing/matching, not Android or Samsung engine integration.
"""

import ctypes
import ctypes.util
import hashlib
import json
import re
from pathlib import Path


HERE = Path(__file__).resolve().parent
PROJECT = HERE.parent.parent
CORE = PROJECT / "core/src/main/java/com/sprocky/longwayhome/core"
FLAGS = 512  # UREGEX_ERROR_ON_UNKNOWN_ESCAPES, also enabled by Android's bridge.
LITERAL = r'"(?:[^"\\]|\\.)*"'


def sha256(data):
    return hashlib.sha256(data).hexdigest()


class NativeIcu:
    def __init__(self):
        self.library = ctypes.util.find_library("icui18n")
        common = ctypes.util.find_library("icuuc")
        if not self.library or not common:
            raise RuntimeError("Native ICU libraries are required; no Java/Python fallback is used")
        self.icu = ctypes.CDLL(self.library)
        self.common = ctypes.CDLL(common)
        match = re.search(r"(?:\.so\.|\.)(\d+)(?:\.dylib)?$", self.library)
        self.suffix = "_" + match.group(1) if match else ""
        error_ptr = ctypes.POINTER(ctypes.c_int32)
        self.open = self.bind(self.icu, "uregex_openC", ctypes.c_void_p,
                              ctypes.c_char_p, ctypes.c_uint32, ctypes.c_void_p, error_ptr)
        self.close = self.bind(self.icu, "uregex_close", None, ctypes.c_void_p)
        self.set_text = self.bind(self.icu, "uregex_setText", None,
                                  ctypes.c_void_p, ctypes.POINTER(ctypes.c_uint16), ctypes.c_int32, error_ptr)
        self.find_next = self.bind(self.icu, "uregex_findNext", ctypes.c_int8, ctypes.c_void_p, error_ptr)
        self.matches = self.bind(self.icu, "uregex_matches", ctypes.c_int8,
                                 ctypes.c_void_p, ctypes.c_int32, error_ptr)
        self.start = self.bind(self.icu, "uregex_start", ctypes.c_int32,
                               ctypes.c_void_p, ctypes.c_int32, error_ptr)
        self.end = self.bind(self.icu, "uregex_end", ctypes.c_int32,
                             ctypes.c_void_p, ctypes.c_int32, error_ptr)
        self.error_name = self.bind(self.common, "u_errorName", ctypes.c_char_p, ctypes.c_int32)
        get_version = self.bind(self.common, "u_getVersion", None, ctypes.POINTER(ctypes.c_uint8))
        version = (ctypes.c_uint8 * 4)()
        get_version(version)
        self.version = ".".join(str(n) for n in version)

    def bind(self, library, name, restype, *args):
        function = getattr(library, name + self.suffix, None) or getattr(library, name)
        function.restype = restype
        function.argtypes = list(args)
        return function

    def checked(self, status):
        if status.value > 0:
            raise AssertionError(self.error_name(status.value).decode("ascii"))

    def compile(self, pattern):
        status = ctypes.c_int32(0)
        handle = self.open(pattern.encode("utf-8"), FLAGS, None, ctypes.byref(status))
        evidence = {"pattern": pattern, "status": status.value,
                    "error": self.error_name(status.value).decode("ascii"), "compiled": bool(handle)}
        return handle, evidence

    def attach(self, handle, text):
        # ICU keeps a reference to the UTF-16 text; caller retains the buffer.
        encoded = text.encode("utf-16-le")
        buffer = (ctypes.c_uint16 * (len(encoded) // 2)).from_buffer_copy(encoded)
        status = ctypes.c_int32(0)
        self.set_text(handle, buffer, len(buffer), ctypes.byref(status))
        self.checked(status)
        return encoded, buffer

    def find(self, handle, text, group=0):
        encoded, buffer = self.attach(handle, text)
        status, found = ctypes.c_int32(0), []
        while self.find_next(handle, ctypes.byref(status)):
            self.checked(status)
            start = self.start(handle, group, ctypes.byref(status))
            end = self.end(handle, group, ctypes.byref(status))
            self.checked(status)
            found.append(encoded[start * 2:end * 2].decode("utf-16-le"))
        self.checked(status)
        return found

    def full_match(self, handle, text):
        encoded, buffer = self.attach(handle, text)
        status = ctypes.c_int32(0)
        result = bool(self.matches(handle, 0, ctypes.byref(status)))
        self.checked(status)
        return result


def main():
    source = (CORE / "TrafficSimulation.java").read_bytes()
    exported = json.loads((HERE / "patterns.json").read_text())
    assert sha256(source) == exported["source_sha256"], "Re-export Java patterns after changing TrafficSimulation.java"
    traffic_text = source.decode()
    for item in exported["patterns"].values():
        assert "Pattern.compile(" + item["java_expression"] + ").matcher(json)" in traffic_text

    checkpoint_bytes = (HERE / "checkpoint35.3.json").read_bytes()
    checkpoint = checkpoint_bytes.decode()
    parsed = json.loads(checkpoint)
    icu = NativeIcu()
    evidence = {"scope": "Native ICU C API; not Android instrumentation or physical phone validation",
                "library": icu.library, "icu_version": icu.version, "flags": FLAGS,
                "source_sha256": sha256(source), "checkpoint_sha256": sha256(checkpoint_bytes),
                "checkpoint_provenance": "Production JourneySimulation advanced 35.3 seconds at 1/60-second steps",
                "legacy_negative_controls": {}, "production_patterns": {}, "checks_passed": 0}

    # Negative controls are the original released regex strings. The native ICU
    # compiler must reject them, while current source-derived patterns must pass.
    for kind, key, array in (("vehicle", "vId", "trafficVehicles"),
                             ("junction", "jId", "trafficJunctions")):
        original = r'\{\"' + key + r'\":[^{}]+}'
        handle, result = icu.compile(original)
        try:
            assert not handle and result["error"] == "U_REGEX_RULE_SYNTAX", result
        finally:
            if handle:
                icu.close(handle)
        evidence["legacy_negative_controls"][kind] = result
        evidence["checks_passed"] += 1
        current = exported["patterns"][kind]["runtime"]
        handle, result = icu.compile(current)
        assert handle and result["status"] <= 0, result
        evidence["checks_passed"] += 1
        try:
            matches = [json.loads(entry) for entry in icu.find(handle, checkpoint)]
            assert parsed[array] and matches == parsed[array], (kind, matches)
            result.update({"match_count": len(matches), "matched_complete_objects_in_order": True,
                           "ids": [entry[key] for entry in matches]})
            evidence["checks_passed"] += 1
        finally:
            icu.close(handle)
        evidence["production_patterns"][kind] = result

    # The remaining production patterns are read from their current source
    # literals. These Java literals use JSON-compatible escapes; no evaluation
    # of arbitrary source is performed. The numeric pattern has one key slot.
    journey = (CORE / "JourneySimulation.java").read_text()
    expression = next(line for line in journey.splitlines() if "Pattern.compile(" in line)
    parts = re.findall(LITERAL, expression)
    assert len(parts) == 2 and " + key + " in expression, "Numeric regex shape changed; review test extraction"
    numeric = json.loads(parts[0]) + "vZ" + json.loads(parts[1])
    profile = (CORE / "WorldProfile.java").read_text()
    profile_patterns = re.findall(r"\.matches\((" + LITERAL + r")\)", profile)
    assert len(profile_patterns) == 2, "Profile regex inventory changed; review test"
    patterns = {"number": numeric, "profile_id": json.loads(profile_patterns[0]),
                "rgb_color": json.loads(profile_patterns[1])}
    for kind, pattern in patterns.items():
        handle, result = icu.compile(pattern)
        assert handle and result["status"] <= 0, result
        evidence["checks_passed"] += 1
        try:
            if kind == "number":
                matches = [float(value) for value in icu.find(handle, checkpoint, group=1)]
                assert matches == [entry["vZ"] for entry in parsed["trafficVehicles"]]
                assert icu.find(handle, '{"vZ": -1.25e+2}', group=1) == ["-1.25e+2"]
                result["cases"] = {"fixture_vehicle_positions": len(matches), "signed_exponent": True}
                evidence["checks_passed"] += 2
            else:
                cases = ({"riverside": True, "city_2": True, "City!": False, "": False}
                         if kind == "profile_id" else
                         {"8c9d70": True, "ABCDEF": True, "12345": False, "GGGGGG": False})
                for value, expected in cases.items():
                    assert icu.full_match(handle, value) == expected, (kind, value)
                    evidence["checks_passed"] += 1
                result["cases"] = cases
        finally:
            icu.close(handle)
        evidence["production_patterns"][kind] = result

    # Street-life persistence introduces no regex of its own. It uses literal
    # array/object delimiters and the same production numeric parser. Exercise
    # that parser with an actual pedestrian key and checkpoint values as well.
    street_source = (CORE / "StreetLifeSimulation.java").read_bytes()
    assert "Pattern.compile(" not in street_source.decode()
    pedestrian_numeric = json.loads(parts[0]) + "pZ" + json.loads(parts[1])
    handle, result = icu.compile(pedestrian_numeric)
    assert handle and result["status"] <= 0, result
    evidence["checks_passed"] += 1
    try:
        matches = [float(value) for value in icu.find(handle, checkpoint, group=1)]
        assert parsed["streetPeople"] and matches == [entry["pZ"] for entry in parsed["streetPeople"]]
        result["matched_pedestrian_positions"] = len(matches)
        evidence["checks_passed"] += 1
    finally:
        icu.close(handle)
    evidence["production_patterns"]["pedestrian_numeric_key"] = result
    evidence["street_life_source_sha256"] = sha256(street_source)
    evidence["street_life_parser"] = "Bounded literal delimiters; shared numeric parser, no new regular expressions"

    evidence["result"] = "PASS"
    (HERE / "native-icu-evidence.json").write_text(json.dumps(evidence, indent=2) + "\n")
    print(json.dumps(evidence, indent=2))


if __name__ == "__main__":
    main()
