#!/usr/bin/env python3
"""
G02 Offline City Pack Bake & Continuity Verification Gate (PR #4).

Verifies:
1. Legacy hand-typed anchors fail continuity validation (`--validate-only`, > 0.5m seams).
2. Shipped Schema v1 packs fail geography verification (`GEOGRAPHY_UNVERIFIABLE`) and
   disconnected Schema v2 seams fail (`DISCONNECTED_SEAM`).
3. Connected synthetic OSM extract bakes deterministically twice (`--offline`) with
   byte-identical output and identical canonical SHA-256 digest.
4. Baked Schema v2 chapter passes `corridor_validate.py --strict` (`<= 0.25m` error,
   `<= 0.5m` seams, explicit non-silent `clamps[]` count, spans/crossings/stops/buildings).
5. Numeric mutation and element reordering trigger `DIGEST_MISMATCH`.
6. Corrupted pinned extract SHA-256 fails `--offline` bake loudly.
7. Root and packaged `THIRD_PARTY_NOTICES.md` are byte-identical and include ODbL-1.0.
"""

from __future__ import annotations

import argparse
import json
import shutil
import subprocess
import sys
from pathlib import Path
from typing import Any, Dict, List

REPO_ROOT = Path(__file__).resolve().parent.parent
TOOLS_DIR = REPO_ROOT / "tools"
if str(TOOLS_DIR) not in sys.path:
    sys.path.insert(0, str(TOOLS_DIR))

import corridor_validate  # noqa: E402


def _run_py(script: Path, args: List[str]) -> subprocess.CompletedProcess[str]:
    return subprocess.run(
        [sys.executable, str(script), *args],
        cwd=str(REPO_ROOT),
        capture_output=True,
        text=True,
        encoding="utf-8",
        check=False,
    )


def main(argv: List[str] | None = None) -> int:
    parser = argparse.ArgumentParser(description="Run G02 offline city pack bake verification.")
    parser.add_argument(
        "--output",
        type=Path,
        default=REPO_ROOT / "build" / "reports" / "city-packs-bake.json",
        help="Output JSON report path.",
    )
    args = parser.parse_args(argv)

    fetcher = TOOLS_DIR / "fetch_osm_corridor.py"
    validator = TOOLS_DIR / "corridor_validate.py"
    fixture_dir = REPO_ROOT / "verification" / "fixtures" / "corridors" / "connected_bake_fixture"
    disc_dir = REPO_ROOT / "verification" / "fixtures" / "corridors" / "disconnected"
    tmp_root = REPO_ROOT / "build" / "tmp" / "corridor-bake-check"
    if tmp_root.exists():
        shutil.rmtree(tmp_root)
    tmp_root.mkdir(parents=True, exist_ok=True)

    report: Dict[str, Any] = {"gate": "G02_BAKE", "passed": True, "checks": {}}

    def record(name: str, passed: bool, details: Dict[str, Any]) -> None:
        report["checks"][name] = {"passed": passed, **details}
        if not passed:
            report["passed"] = False
        status = "PASS" if passed else "FAIL"
        print(f"[{status}] {name}")

    # 1. Legacy anchors must fail red on --validate-only (zero network)
    val_proc = _run_py(fetcher, ["--validate-only"])
    lagos_snap = json.loads((disc_dir / "legacy_lagos_anchors.json").read_text(encoding="utf-8"))
    nyc_snap = json.loads((disc_dir / "legacy_nyc_anchors.json").read_text(encoding="utf-8"))
    snap_audit = corridor_validate.audit_legacy_anchors(
        {"lagos": lagos_snap["segments"], "nyc": nyc_snap["segments"]}
    )
    c1_ok = (
        val_proc.returncode != 0
        and not snap_audit["passed"]
        and snap_audit["cities"]["lagos"]["max_gap_m"] > 8000.0
        and snap_audit["cities"]["nyc"]["max_gap_m"] > 7000.0
    )
    record(
        "legacy_anchors_fail_red",
        c1_ok,
        {
            "exitCode": val_proc.returncode,
            "lagosMaxGapM": snap_audit["cities"]["lagos"]["max_gap_m"],
            "nycMaxGapM": snap_audit["cities"]["nyc"]["max_gap_m"],
        },
    )

    # 2. Shipped v1 packs rejected as GEOGRAPHY_UNVERIFIABLE; disconnected v2 rejected as DISCONNECTED_SEAM
    v1_results = []
    v1_ok = True
    for rel in ("assets/routes/lagos_corridor.json", "assets/routes/nyc_corridor.json"):
        data = json.loads((REPO_ROOT / rel).read_text(encoding="utf-8"))
        res = corridor_validate.validate_pack(data, rel)
        codes = [e["code"] for e in res["errors"]]
        if res["passed"] or "GEOGRAPHY_UNVERIFIABLE" not in codes:
            v1_ok = False
        v1_results.append({"path": rel, "codes": codes})

    disc_v2_path = disc_dir / "disconnected_seam.v2.json"
    disc_v2_res = corridor_validate.validate_pack(
        json.loads(disc_v2_path.read_text(encoding="utf-8")), str(disc_v2_path)
    )
    disc_codes = [e["code"] for e in disc_v2_res["errors"]]
    c2_ok = (
        v1_ok
        and (not disc_v2_res["passed"])
        and "DISCONNECTED_SEAM" in disc_codes
        and "DIGEST_MISMATCH" not in disc_codes
    )
    record(
        "negative_geography_fixtures_rejected",
        c2_ok,
        {"v1": v1_results, "disconnectedV2Codes": disc_codes},
    )

    # 3. Deterministic offline double-bake
    run1_dir = tmp_root / "run1"
    run2_dir = tmp_root / "run2"
    manifest_path = fixture_dir / "manifest.json"
    b1 = _run_py(
        fetcher,
        ["--offline", "--manifest", str(manifest_path), "--extract-dir", str(fixture_dir), "--output", str(run1_dir)],
    )
    b2 = _run_py(
        fetcher,
        ["--offline", "--manifest", str(manifest_path), "--extract-dir", str(fixture_dir), "--output", str(run2_dir)],
    )
    out1 = run1_dir / "lagos" / "fixture_connected.v2.json"
    out2 = run2_dir / "lagos" / "fixture_connected.v2.json"
    golden_path = fixture_dir / "expected_connected.v2.json"
    bytes_match = out1.is_file() and out2.is_file() and (out1.read_bytes() == out2.read_bytes())
    golden_match = golden_path.is_file() and out1.is_file() and (out1.read_bytes() == golden_path.read_bytes())
    c3_ok = b1.returncode == 0 and b2.returncode == 0 and bytes_match and golden_match
    record(
        "deterministic_offline_double_bake",
        c3_ok,
        {
            "exitCodes": [b1.returncode, b2.returncode],
            "byteIdentical": bytes_match,
            "matchesCheckedInGolden": golden_match,
            "byteLength": out1.stat().st_size if out1.is_file() else 0,
        },
    )

    # 4. Connected baked pack passes strict validator & geometry bounds
    val_cli = _run_py(validator, ["--packs", str(out1), "--strict", "--check-notices"])
    baked = json.loads(out1.read_text(encoding="utf-8")) if out1.is_file() else {}
    metrics = baked.get("metrics", {})
    clamps = baked.get("clamps", [])
    has_height_clamp = any(c.get("feature") == "building:2003" and c.get("field") == "height" for c in clamps)
    c4_ok = (
        val_cli.returncode == 0
        and metrics.get("maxSeamGapM", 999.0) <= 0.5
        and metrics.get("maxCentrelineErrorM", 999.0) <= 0.25
        and len(clamps) >= 1
        and has_height_clamp
        and len(baked.get("spans", [])) >= 2
        and len(baked.get("crossings", [])) == 1
        and len(baked.get("stops", [])) == 1
        and len(baked.get("buildings", [])) == 3
    )
    record(
        "connected_v2_bake_valid",
        c4_ok,
        {
            "validatorExitCode": val_cli.returncode,
            "digest": baked.get("digest"),
            "lengthM": baked.get("length"),
            "metrics": metrics,
            "clamps": clamps,
            "spanCount": len(baked.get("spans", [])),
            "crossingCount": len(baked.get("crossings", [])),
            "stopCount": len(baked.get("stops", [])),
            "buildingCount": len(baked.get("buildings", [])),
        },
    )

    # 5. Digest tampering & reordering controls
    mutated = json.loads(out1.read_text(encoding="utf-8"))
    mutated["length"] = round(float(mutated["length"]) + 1.0, 3)
    mut_res = corridor_validate.validate_pack(mutated, "<mutated>")
    mut_codes = [e["code"] for e in mut_res["errors"]]

    reordered = json.loads(out1.read_text(encoding="utf-8"))
    reordered["buildings"] = [reordered["buildings"][1], reordered["buildings"][0], *reordered["buildings"][2:]]
    reo_res = corridor_validate.validate_pack(reordered, "<reordered>")
    reo_codes = [e["code"] for e in reo_res["errors"]]
    c5_ok = "DIGEST_MISMATCH" in mut_codes and "DIGEST_MISMATCH" in reo_codes
    record(
        "digest_tampering_controls",
        c5_ok,
        {"mutationCodes": mut_codes, "reorderCodes": reo_codes},
    )

    # 6. Corrupted extract SHA-256 rejection
    bad_manifest_obj = json.loads(manifest_path.read_text(encoding="utf-8"))
    orig_sha = bad_manifest_obj["chapters"][0]["extractSha256"]
    flipped_char = "0" if orig_sha[-1] != "0" else "1"
    bad_manifest_obj["chapters"][0]["extractSha256"] = orig_sha[:-1] + flipped_char
    bad_manifest = tmp_root / "bad_manifest.json"
    bad_manifest.write_text(json.dumps(bad_manifest_obj, indent=2) + "\n", encoding="utf-8")
    bad_proc = _run_py(
        fetcher,
        ["--offline", "--manifest", str(bad_manifest), "--extract-dir", str(fixture_dir), "--output", str(tmp_root / "bad_out")],
    )
    bad_combined = (bad_proc.stdout + "\n" + bad_proc.stderr)
    c6_ok = bad_proc.returncode != 0 and "SHA-256 mismatch" in bad_combined
    record(
        "corrupt_extract_sha_rejected",
        c6_ok,
        {"exitCode": bad_proc.returncode},
    )

    # 7. Canonical unified ODbL notices
    notice_res = corridor_validate.validate_notices(REPO_ROOT)
    record("canonical_odbl_notices", notice_res["passed"], notice_res)

    # 8. Shipped Lagos & NYC Schema v2 chapters strictly pass corridor_validate
    shipped_cli = _run_py(
        validator,
        [
            "--packs",
            str(REPO_ROOT / "assets" / "routes" / "lagos"),
            str(REPO_ROOT / "assets" / "routes" / "nyc"),
            "--strict",
            "--check-notices",
        ],
    )
    shipped_packs = sorted(
        list((REPO_ROOT / "assets" / "routes" / "lagos").glob("*.v2.json"))
        + list((REPO_ROOT / "assets" / "routes" / "nyc").glob("*.v2.json"))
    )
    record(
        "shipped_v2_chapters_valid",
        shipped_cli.returncode == 0 and len(shipped_packs) >= 4,
        {"exitCode": shipped_cli.returncode, "chapterCount": len(shipped_packs)},
    )

    args.output.parent.mkdir(parents=True, exist_ok=True)
    args.output.write_text(json.dumps(report, indent=2) + "\n", encoding="utf-8")

    return 0 if report["passed"] else 1


if __name__ == "__main__":
    sys.exit(main())
