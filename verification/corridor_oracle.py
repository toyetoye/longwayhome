#!/usr/bin/env python3
"""G01 Independent Corridor Parser Oracle.

1. Documents the pre-PR#2 legacy NUM_FIELD regex bug as a red-on-legacy control.
2. Invokes Java CityPackParserVerification --dump and compares every decoded header,
   sample, and building field against Python's standard json.loads().
"""

from __future__ import annotations

import argparse
import json
import math
import os
import re
import subprocess
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
LEGACY_NUM_FIELD = re.compile(r'"([a-zA-Z0-9_]+)"\s*:\s*(-?\d+(?:\.\d+)?)')


def clamp(v: float, lo: float, hi: float) -> float:
    return max(lo, min(hi, v))


def unescape_dump_field(s: str) -> str:
    out: list[str] = []
    i = 0
    while i < len(s):
        ch = s[i]
        if ch == "\\" and i + 1 < len(s):
            nxt = s[i + 1]
            if nxt == "\\":
                out.append("\\")
            elif nxt == "p":
                out.append("|")
            elif nxt == "n":
                out.append("\n")
            elif nxt == "r":
                out.append("\r")
            else:
                out.append(nxt)
            i += 2
        else:
            out.append(ch)
            i += 1
    return "".join(out)


def audit_legacy_regex_bug(path: Path) -> dict:
    raw = path.read_text(encoding="utf-8")
    truth = json.loads(raw)
    # Reproduce legacy extractArray("samples") + per-object NUM_FIELD regex match on "k"
    idx = raw.find('"samples"')
    lb = raw.find("[", idx)
    depth = 0
    in_str = False
    esc = False
    arr_body = ""
    for i in range(lb, len(raw)):
        c = raw[i]
        if esc:
            esc = False
            continue
        if in_str:
            if c == "\\":
                esc = True
            elif c == '"':
                in_str = False
            continue
        if c == '"':
            in_str = True
        elif c == "[":
            depth += 1
        elif c == "]":
            depth -= 1
            if depth == 0:
                arr_body = raw[lb + 1 : i]
                break

    objs: list[str] = []
    depth = 0
    in_str = False
    esc = False
    start = -1
    for i, c in enumerate(arr_body):
        if esc:
            esc = False
            continue
        if in_str:
            if c == "\\":
                esc = True
            elif c == '"':
                in_str = False
            continue
        if c == '"':
            in_str = True
        elif c == "{":
            if depth == 0:
                start = i
            depth += 1
        elif c == "}":
            depth -= 1
            if depth == 0 and start >= 0:
                objs.append(arr_body[start : i + 1])
                start = -1

    corrupted = 0
    legacy_heading_100m = 0.0
    true_heading_100m = 0.0
    for sample, obj in zip(truth["samples"], objs):
        k_legacy = 0.0
        for m in LEGACY_NUM_FIELD.finditer(obj):
            if m.group(1) == "k":
                k_legacy = float(m.group(2))
                break
        k_legacy_clamped = clamp(k_legacy, -0.01, 0.01)
        k_true_clamped = clamp(float(sample.get("k", 0.0)), -0.01, 0.01)
        if abs(k_legacy_clamped - k_true_clamped) > 1e-12:
            corrupted += 1
        if float(sample["s"]) < 100.0:
            legacy_heading_100m += k_legacy_clamped * 20.0 * 180.0 / math.pi
            true_heading_100m += k_true_clamped * 20.0 * 180.0 / math.pi

    return {
        "file": str(path.relative_to(ROOT)).replace("\\", "/"),
        "total_samples": len(truth["samples"]),
        "legacy_corrupted_k_samples": corrupted,
        "legacy_first_100m_heading_swing_deg": round(legacy_heading_100m, 4),
        "true_first_100m_heading_swing_deg": round(true_heading_100m, 4),
    }


def run_java_dump(classpath: str, file_path: Path) -> list[str]:
    res = subprocess.run(
        [
            "java",
            "-Dfile.encoding=UTF-8",
            "-cp",
            classpath,
            "verification.CityPackParserVerification",
            "--dump",
            str(file_path),
        ],
        cwd=ROOT,
        capture_output=True,
    )
    if res.returncode != 0:
        err = res.stderr.decode("utf-8", errors="replace")
        raise RuntimeError(f"Java dump failed for {file_path}: {err}")
    return res.stdout.decode("utf-8").splitlines()


def verify_against_python(classpath: str, file_path: Path) -> dict:
    truth = json.loads(file_path.read_text(encoding="utf-8"))
    lines = run_java_dump(classpath, file_path)
    if not lines or not lines[0].startswith("HEADER|"):
        raise AssertionError(f"Missing HEADER line for {file_path}")

    _, h_city, h_len, h_closed, h_sc, h_bc = lines[0].split("|", 5)
    h_city = unescape_dump_field(h_city)
    expected_samples = truth["samples"]
    expected_buildings = truth.get("buildings", [])
    expected_length = float(truth.get("totalLength", float(expected_samples[-1]["s"]) + 20.0))
    expected_closed = bool(truth.get("closed", True))

    mismatches: list[str] = []
    if h_city != str(truth.get("city", "")):
        mismatches.append(f"city mismatch: {h_city!r} vs {truth.get('city', '')!r}")
    if abs(float(h_len) - expected_length) > 1e-12:
        mismatches.append(f"totalLength mismatch: {h_len} vs {expected_length}")
    if (h_closed == "true") != expected_closed:
        mismatches.append(f"closed mismatch: {h_closed} vs {expected_closed}")
    if int(h_sc) != len(expected_samples):
        mismatches.append(f"sampleCount mismatch: {h_sc} vs {len(expected_samples)}")
    if int(h_bc) != len(expected_buildings):
        mismatches.append(f"buildingCount mismatch: {h_bc} vs {len(expected_buildings)}")

    dumped_samples = [ln for ln in lines[1:] if ln.startswith("S|")]
    dumped_buildings = [ln for ln in lines[1:] if ln.startswith("B|")]

    for i, (ln, exp) in enumerate(zip(dumped_samples, expected_samples)):
        _, s_str, k_str, b_str, st_str = ln.split("|", 4)
        st = unescape_dump_field(st_str)
        if abs(float(s_str) - float(exp["s"])) > 1e-12:
            mismatches.append(f"sample[{i}].s: {s_str} vs {exp['s']}")
        exp_k = clamp(float(exp.get("k", 0.0)), -0.01, 0.01)
        if abs(float(k_str) - exp_k) > 1e-12:
            mismatches.append(f"sample[{i}].k: {k_str} vs {exp_k}")
        if (b_str == "true") != bool(exp.get("bridge", False)):
            mismatches.append(f"sample[{i}].bridge: {b_str} vs {exp.get('bridge', False)}")
        if st != str(exp.get("street", "")):
            mismatches.append(f"sample[{i}].street: {st!r} vs {exp.get('street', '')!r}")

    for i, (ln, exp) in enumerate(zip(dumped_buildings, expected_buildings)):
        _, s_str, side_str, off_str, w_str, d_str, fl_str, sh_str, nm_str = ln.split("|", 8)
        nm = unescape_dump_field(nm_str)
        if abs(float(s_str) - float(exp["s"])) > 1e-12:
            mismatches.append(f"building[{i}].s: {s_str} vs {exp['s']}")
        if int(side_str) != int(exp.get("side", 1)):
            mismatches.append(f"building[{i}].side: {side_str} vs {exp.get('side', 1)}")
        for lbl, actual_s, key, default in [
            ("offset", off_str, "offset", 18.0),
            ("w", w_str, "w", 12.0),
            ("d", d_str, "d", 10.0),
        ]:
            if abs(float(actual_s) - float(exp.get(key, default))) > 1e-4:
                mismatches.append(f"building[{i}].{lbl}: {actual_s} vs {exp.get(key, default)}")
        exp_floors = max(1, round(float(exp.get("floors", 2))))
        if int(fl_str) != exp_floors:
            mismatches.append(f"building[{i}].floors: {fl_str} vs {exp_floors}")
        if (sh_str == "true") != bool(exp.get("shops", False)):
            mismatches.append(f"building[{i}].shops: {sh_str} vs {exp.get('shops', False)}")
        if nm != str(exp.get("name", "")):
            mismatches.append(f"building[{i}].name: {nm!r} vs {exp.get('name', '')!r}")

    return {
        "file": str(file_path.relative_to(ROOT)).replace("\\", "/"),
        "samples_checked": len(expected_samples),
        "buildings_checked": len(expected_buildings),
        "mismatch_count": len(mismatches),
        "mismatches": mismatches[:20],
    }


def main() -> int:
    parser = argparse.ArgumentParser(description="Independent Python oracle for MapCorridor.")
    default_cp = os.pathsep.join([
        str(ROOT / "core" / "build" / "classes" / "java" / "main"),
        str(ROOT / "core" / "build" / "classes" / "java" / "verification"),
    ])
    parser.add_argument("--classpath", default=default_cp)
    parser.add_argument("--output", type=Path, default=ROOT / "build" / "reports" / "corridor-oracle.json")
    args = parser.parse_args()

    legacy_controls = [
        audit_legacy_regex_bug(ROOT / "assets" / "routes" / "lagos_corridor.json"),
        audit_legacy_regex_bug(ROOT / "assets" / "routes" / "nyc_corridor.json"),
    ]
    targets = [
        ROOT / "assets" / "routes" / "lagos_corridor.json",
        ROOT / "assets" / "routes" / "nyc_corridor.json",
        ROOT / "verification" / "fixtures" / "corridors" / "valid_exponents_unicode.json",
        ROOT / "verification" / "fixtures" / "corridors" / "open_chapter.json",
    ]
    parity_results = [verify_against_python(args.classpath, t) for t in targets]
    total_mismatches = sum(r["mismatch_count"] for r in parity_results)

    report = {
        "passed": total_mismatches == 0 and all(c["legacy_corrupted_k_samples"] > 0 for c in legacy_controls),
        "red_on_legacy_controls": legacy_controls,
        "post_fix_parity": parity_results,
        "total_mismatches": total_mismatches,
    }
    args.output.parent.mkdir(parents=True, exist_ok=True)
    args.output.write_text(json.dumps(report, indent=2) + "\n", encoding="utf-8")

    if not report["passed"]:
        print(f"FAIL corridor_oracle: mismatches={total_mismatches}")
        return 1
    nyc_ctrl = legacy_controls[1]
    lagos_ctrl = legacy_controls[0]
    print(
        f"PASS corridor_oracle: 0 mismatches across {len(parity_results)} files "
        f"(legacy control reproduced bugs: lagos={lagos_ctrl['legacy_corrupted_k_samples']} samples, "
        f"nyc={nyc_ctrl['legacy_corrupted_k_samples']} samples, FifthAve swing={nyc_ctrl['legacy_first_100m_heading_swing_deg']} deg -> {nyc_ctrl['true_first_100m_heading_swing_deg']} deg)."
    )
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
