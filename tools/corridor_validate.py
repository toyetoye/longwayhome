#!/usr/bin/env python3
"""
Geographic continuity, Schema v2 invariant, digest, and ODbL notice validator
for The Long Way Home corridor packs and manifests.
"""

from __future__ import annotations

import argparse
import json
import math
import re
import statistics
import sys
from pathlib import Path
from typing import Any, Dict, List, Optional, Tuple

TOOLS_DIR = Path(__file__).resolve().parent
if str(TOOLS_DIR) not in sys.path:
    sys.path.insert(0, str(TOOLS_DIR))

import corridor_digest  # noqa: E402

EARTH_RADIUS_M = 6378137.0
HEX64_RE = re.compile(r"^[0-9a-f]{64}$")
ALLOWED_SPAN_KINDS = {"road", "bridge", "viaduct", "tunnel", "overpass"}
ALLOWED_HEIGHT_SOURCES = {"osm_height", "osm_levels", "type_default"}
MAX_SEAM_GAP_M = 0.5
MAX_CENTRELINE_ERROR_M = 0.25


def _is_finite_num(value: Any) -> bool:
    return isinstance(value, (int, float)) and not isinstance(value, bool) and math.isfinite(float(value))


def latlon_to_meters(lat: float, lon: float, ref_lat: float, ref_lon: float) -> Tuple[float, float]:
    cos_lat = math.cos(math.radians(ref_lat))
    east = math.radians(lon - ref_lon) * EARTH_RADIUS_M * cos_lat
    north = math.radians(lat - ref_lat) * EARTH_RADIUS_M
    return east, north


def angle_diff(a: float, b: float) -> float:
    return math.atan2(math.sin(a - b), math.cos(a - b))


def audit_legacy_anchors(corridors: Dict[str, List[dict]], max_seam_gap_m: float = MAX_SEAM_GAP_M) -> Dict[str, Any]:
    """Check whether hand-typed anchor segments meet continuously within max_seam_gap_m."""
    report_cities: Dict[str, Any] = {}
    all_passed = True

    for city, segments in corridors.items():
        seams: List[Dict[str, Any]] = []
        failures: List[Dict[str, Any]] = []
        max_gap = 0.0

        for idx in range(len(segments)):
            cur = segments[idx]
            nxt = segments[(idx + 1) % len(segments)]
            end_lat, end_lon = cur["anchors"][-1]
            start_lat, start_lon = nxt["anchors"][0]
            dx, dy = latlon_to_meters(start_lat, start_lon, end_lat, end_lon)
            gap_m = round(math.hypot(dx, dy), 3)
            passed = gap_m <= max_seam_gap_m
            seam_entry = {
                "from_segment": cur.get("name", f"segment_{idx}"),
                "to_segment": nxt.get("name", f"segment_{(idx + 1) % len(segments)}"),
                "is_closing_wrap": idx == len(segments) - 1,
                "gap_m": gap_m,
                "passed": passed,
            }
            seams.append(seam_entry)
            if gap_m > max_gap:
                max_gap = gap_m
            if not passed:
                failures.append(seam_entry)
                all_passed = False

        report_cities[city] = {
            "segment_count": len(segments),
            "max_gap_m": round(max_gap, 3),
            "seams": seams,
            "failures": failures,
            "passed": len(failures) == 0,
        }

    return {
        "passed": all_passed,
        "max_seam_gap_m": max_seam_gap_m,
        "cities": report_cities,
    }


def validate_pack(pack: Any, path_label: str = "<memory>", strict: bool = True) -> Dict[str, Any]:
    """Validate a single corridor pack against Schema v2 geography & digest invariants."""
    errors: List[Dict[str, str]] = []

    def fail(code: str, message: str) -> None:
        errors.append({"code": code, "message": message})

    if not isinstance(pack, dict):
        fail("INVALID_ROOT", f"{path_label}: root JSON value must be an object")
        return {"path": path_label, "passed": False, "schema": None, "errors": errors}

    schema = pack.get("schema")
    if schema != 2:
        fail(
            "GEOGRAPHY_UNVERIFIABLE",
            f"{path_label}: pack uses schema={schema!r} (expected schema=2); "
            "world positions (x, y) and continuous way topology cannot be verified",
        )
        return {"path": path_label, "passed": False, "schema": schema, "errors": errors}

    for field in ("city", "chapter"):
        val = pack.get(field)
        if not isinstance(val, str) or not val.strip():
            fail("MISSING_FIELD", f"{path_label}: `{field}` must be a non-empty string")

    source = pack.get("source")
    if not isinstance(source, dict):
        fail("INVALID_SOURCE", f"{path_label}: `source` must be an object")
    else:
        if source.get("provider") != "OpenStreetMap":
            fail("INVALID_SOURCE", f"{path_label}: `source.provider` must be 'OpenStreetMap'")
        if source.get("licence") != "ODbL-1.0":
            fail("INVALID_SOURCE", f"{path_label}: `source.licence` must be 'ODbL-1.0'")
        sha = source.get("extractSha256")
        if not isinstance(sha, str) or not HEX64_RE.match(sha):
            fail("INVALID_SOURCE", f"{path_label}: `source.extractSha256` must be a 64-char lowercase hex SHA-256")
        ts = source.get("timestamp")
        if not isinstance(ts, str) or not ts.strip():
            fail("INVALID_SOURCE", f"{path_label}: `source.timestamp` must be non-empty")

    origin = pack.get("origin")
    if not isinstance(origin, dict):
        fail("INVALID_ORIGIN", f"{path_label}: `origin` must be an object")
    else:
        lat, lon = origin.get("lat"), origin.get("lon")
        if not (_is_finite_num(lat) and -90.0 <= float(lat) <= 90.0):
            fail("INVALID_ORIGIN", f"{path_label}: `origin.lat` out of bounds: {lat!r}")
        if not (_is_finite_num(lon) and -180.0 <= float(lon) <= 180.0):
            fail("INVALID_ORIGIN", f"{path_label}: `origin.lon` out of bounds: {lon!r}")

    length = pack.get("length")
    if not (_is_finite_num(length) and float(length) > 0.0):
        fail("INVALID_LENGTH", f"{path_label}: `length` must be a positive finite number")
        length_f = 0.0
    else:
        length_f = float(length)

    closed = pack.get("closed")
    if not isinstance(closed, bool):
        fail("INVALID_CLOSED", f"{path_label}: `closed` must be boolean")
    elif not closed:
        nxt = pack.get("next")
        if not isinstance(nxt, dict):
            fail("INVALID_NEXT", f"{path_label}: open chapter (`closed=false`) must specify `next` object")
        else:
            if not isinstance(nxt.get("chapter"), str) or not nxt["chapter"].strip():
                fail("INVALID_NEXT", f"{path_label}: `next.chapter` must be a non-empty string")
            if nxt.get("transition") != "cut":
                fail("INVALID_NEXT", f"{path_label}: `next.transition` must be 'cut'")

    centreline = pack.get("centreline")
    if not isinstance(centreline, list) or len(centreline) < 2:
        fail("INVALID_CENTRELINE", f"{path_label}: `centreline` must have at least 2 samples")
        centreline = []

    max_seam_observed = 0.0
    hdg_diffs: List[float] = []
    valid_samples = True
    for i, row in enumerate(centreline):
        if not isinstance(row, list) or len(row) != 6 or not all(_is_finite_num(v) for v in row):
            fail("INVALID_CENTRELINE", f"{path_label}: `centreline[{i}]` must be 6 finite numbers [s,x,y,heading,k,z]")
            valid_samples = False
            break

    if valid_samples and centreline:
        if abs(float(centreline[0][0])) > 1e-3:
            fail("INVALID_CENTRELINE", f"{path_label}: `centreline[0].s` must start at 0 (got {centreline[0][0]})")
        if length_f > 0.0 and abs(float(centreline[-1][0]) - length_f) > 0.05:
            fail(
                "INVALID_CENTRELINE",
                f"{path_label}: `centreline[-1].s` ({centreline[-1][0]}) disagrees with `length` ({length_f})",
            )

        for i in range(1, len(centreline)):
            s0, x0, y0, h0, _, _ = [float(v) for v in centreline[i - 1]]
            s1, x1, y1, h1, _, _ = [float(v) for v in centreline[i]]
            if s1 <= s0:
                fail("NON_MONOTONIC_S", f"{path_label}: `s` not strictly increasing at index {i}: {s0} -> {s1}")
                continue
            ds = s1 - s0
            dx = x1 - x0
            dy = y1 - y0
            chord = math.hypot(dx, dy)
            seam_delta = abs(chord - ds)
            if seam_delta > max_seam_observed:
                max_seam_observed = seam_delta
            if seam_delta > MAX_SEAM_GAP_M:
                fail(
                    "DISCONNECTED_SEAM",
                    f"{path_label}: centreline[{i - 1}->{i}] chord {chord:.3f}m differs from ds {ds:.3f}m by "
                    f"{seam_delta:.3f}m (> {MAX_SEAM_GAP_M}m)",
                )
            if ds > 1.0 and chord > 1e-3:
                seg_hdg = math.atan2(dx, dy)
                mid_hdg = math.atan2(math.sin(h0) + math.sin(h1), math.cos(h0) + math.cos(h1))
                diff = abs(angle_diff(seg_hdg, mid_hdg))
                hdg_diffs.append(diff)
                if diff > 0.85:
                    fail(
                        "HEADING_MISMATCH",
                        f"{path_label}: centreline[{i - 1}->{i}] heading mismatch {diff:.3f} rad (> 0.85 rad)",
                    )

        if strict and hdg_diffs and statistics.median(hdg_diffs) > 0.25:
            fail(
                "HEADING_MISMATCH",
                f"{path_label}: median heading discrepancy {statistics.median(hdg_diffs):.3f} rad (> 0.25 rad)",
            )

        if closed is True:
            close_gap = math.hypot(
                float(centreline[0][1]) - float(centreline[-1][1]),
                float(centreline[0][2]) - float(centreline[-1][2]),
            )
            if close_gap > MAX_SEAM_GAP_M:
                fail(
                    "DISCONNECTED_SEAM",
                    f"{path_label}: closed loop wrap gap is {close_gap:.3f}m (> {MAX_SEAM_GAP_M}m)",
                )

    clamps = pack.get("clamps")
    if not isinstance(clamps, list):
        fail("INVALID_CLAMPS", f"{path_label}: `clamps` must be a list")
        clamps = []
    else:
        for idx, c in enumerate(clamps):
            if not isinstance(c, dict) or not all(k in c for k in ("feature", "field", "from", "to")):
                fail("INVALID_CLAMPS", f"{path_label}: `clamps[{idx}]` missing feature/field/from/to")

    metrics = pack.get("metrics")
    if not isinstance(metrics, dict):
        fail("INVALID_METRICS", f"{path_label}: `metrics` must be an object")
    else:
        seam_m = metrics.get("maxSeamGapM")
        err_m = metrics.get("maxCentrelineErrorM")
        if not (_is_finite_num(seam_m) and 0.0 <= float(seam_m) <= MAX_SEAM_GAP_M):
            fail("METRIC_BOUND", f"{path_label}: `metrics.maxSeamGapM`={seam_m!r} exceeds {MAX_SEAM_GAP_M}m")
        if not (_is_finite_num(err_m) and 0.0 <= float(err_m) <= MAX_CENTRELINE_ERROR_M):
            fail("METRIC_BOUND", f"{path_label}: `metrics.maxCentrelineErrorM`={err_m!r} exceeds {MAX_CENTRELINE_ERROR_M}m")
        if metrics.get("clampCount") != len(clamps):
            fail("METRIC_MISMATCH", f"{path_label}: `metrics.clampCount`={metrics.get('clampCount')!r} != len(clamps)={len(clamps)}")
        if metrics.get("sampleCount") != len(centreline):
            fail(
                "METRIC_MISMATCH",
                f"{path_label}: `metrics.sampleCount`={metrics.get('sampleCount')!r} != len(centreline)={len(centreline)}",
            )

    # Spans, streets, lanes, crossings, stops, buildings
    def check_s_ranges(key: str, require_non_empty: bool = False) -> Optional[List[dict]]:
        arr = pack.get(key)
        if not isinstance(arr, list):
            fail("INVALID_ARRAY", f"{path_label}: `{key}` must be a list")
            return None
        if require_non_empty and len(arr) == 0:
            fail("EMPTY_ARRAY", f"{path_label}: `{key}` must not be empty")
        prev_s0 = -1.0
        for idx, item in enumerate(arr):
            if not isinstance(item, dict):
                fail("INVALID_ITEM", f"{path_label}: `{key}[{idx}]` must be an object")
                continue
            s0, s1 = item.get("s0"), item.get("s1")
            if not (_is_finite_num(s0) and _is_finite_num(s1)):
                fail("INVALID_RANGE", f"{path_label}: `{key}[{idx}]` requires finite s0, s1")
                continue
            if float(s0) < -1e-3 or float(s1) <= float(s0) or (length_f > 0.0 and float(s1) > length_f + 0.05):
                fail("INVALID_RANGE", f"{path_label}: `{key}[{idx}]` range [{s0}, {s1}] outside [0, {length_f}]")
            if float(s0) < prev_s0 - 1e-6:
                fail("UNSORTED_ARRAY", f"{path_label}: `{key}` not sorted by s0 at index {idx}")
            prev_s0 = float(s0)
        return arr

    spans = check_s_ranges("spans", require_non_empty=True)
    if spans:
        for idx, sp in enumerate(spans):
            if isinstance(sp, dict) and sp.get("kind") not in ALLOWED_SPAN_KINDS:
                fail("INVALID_SPAN", f"{path_label}: `spans[{idx}].kind`={sp.get('kind')!r} invalid")

    streets = check_s_ranges("streets", require_non_empty=True)
    if streets:
        for idx, st in enumerate(streets):
            if isinstance(st, dict) and (not isinstance(st.get("name"), str) or not st["name"].strip()):
                fail("INVALID_STREET", f"{path_label}: `streets[{idx}].name` must be non-empty")

    lanes = check_s_ranges("lanes", require_non_empty=True)
    if lanes:
        for idx, ln in enumerate(lanes):
            if isinstance(ln, dict):
                fwd, bwd = ln.get("forward"), ln.get("backward")
                if not isinstance(fwd, int) or isinstance(fwd, bool) or fwd < 1:
                    fail("INVALID_LANES", f"{path_label}: `lanes[{idx}].forward` must be int >= 1")
                if not isinstance(bwd, int) or isinstance(bwd, bool) or bwd < 0:
                    fail("INVALID_LANES", f"{path_label}: `lanes[{idx}].backward` must be int >= 0")

    for point_key in ("crossings", "stops"):
        pts = pack.get(point_key)
        if not isinstance(pts, list):
            fail("INVALID_ARRAY", f"{path_label}: `{point_key}` must be a list")
        else:
            for idx, item in enumerate(pts):
                if not isinstance(item, dict) or not _is_finite_num(item.get("s")):
                    fail("INVALID_ITEM", f"{path_label}: `{point_key}[{idx}].s` must be finite")
                    continue
                if float(item["s"]) < -1e-3 or (length_f > 0.0 and float(item["s"]) > length_f + 0.05):
                    fail("INVALID_RANGE", f"{path_label}: `{point_key}[{idx}].s` outside [0, {length_f}]")
                if point_key == "stops" and item.get("side") not in (-1, 1):
                    fail("INVALID_STOP", f"{path_label}: `stops[{idx}].side` must be -1 or 1")

    buildings = pack.get("buildings")
    if not isinstance(buildings, list):
        fail("INVALID_ARRAY", f"{path_label}: `buildings` must be a list")
    else:
        for idx, b in enumerate(buildings):
            if not isinstance(b, dict):
                fail("INVALID_BUILDING", f"{path_label}: `buildings[{idx}]` must be an object")
                continue
            ring = b.get("ring")
            if not isinstance(ring, list) or len(ring) < 3:
                fail("INVALID_BUILDING", f"{path_label}: `buildings[{idx}].ring` must have >= 3 points")
            else:
                for p_idx, pt in enumerate(ring):
                    if not isinstance(pt, list) or len(pt) != 2 or not all(_is_finite_num(v) for v in pt):
                        fail("INVALID_BUILDING", f"{path_label}: `buildings[{idx}].ring[{p_idx}]` must be [x, y]")
                        break
            if not (_is_finite_num(b.get("height")) and float(b["height"]) > 0.0):
                fail("INVALID_BUILDING", f"{path_label}: `buildings[{idx}].height` must be > 0")
            if b.get("heightSource") not in ALLOWED_HEIGHT_SOURCES:
                fail("INVALID_BUILDING", f"{path_label}: `buildings[{idx}].heightSource` invalid")
            if b.get("side") not in (-1, 1):
                fail("INVALID_BUILDING", f"{path_label}: `buildings[{idx}].side` must be -1 or 1")

    ok_digest, actual_digest, expected_digest = corridor_digest.verify_digest(pack)
    if not ok_digest:
        fail(
            "DIGEST_MISMATCH",
            f"{path_label}: canonical digest mismatch (actual={actual_digest!r}, expected={expected_digest})",
        )

    return {
        "path": path_label,
        "passed": len(errors) == 0,
        "schema": schema,
        "city": pack.get("city"),
        "chapter": pack.get("chapter"),
        "digest": actual_digest,
        "sampleCount": len(centreline),
        "buildingCount": len(buildings) if isinstance(buildings, list) else 0,
        "clampCount": len(clamps),
        "maxChordSeamDeltaM": round(max_seam_observed, 4),
        "errors": errors,
    }


def validate_notices(repo_root: Path) -> Dict[str, Any]:
    """Verify root THIRD_PARTY_NOTICES.md and packaged asset copy are byte-identical and complete."""
    root_notice = repo_root / "THIRD_PARTY_NOTICES.md"
    asset_notice = repo_root / "assets" / "licenses" / "THIRD_PARTY_NOTICES.md"
    errors: List[Dict[str, str]] = []

    if not root_notice.is_file():
        errors.append({"code": "NOTICE_MISSING", "message": f"Missing {root_notice}"})
    if not asset_notice.is_file():
        errors.append({"code": "NOTICE_MISSING", "message": f"Missing {asset_notice}"})

    if not errors:
        root_bytes = root_notice.read_bytes()
        asset_bytes = asset_notice.read_bytes()
        if root_bytes != asset_bytes:
            errors.append(
                {
                    "code": "NOTICE_DRIFT",
                    "message": "THIRD_PARTY_NOTICES.md and assets/licenses/THIRD_PARTY_NOTICES.md are not byte-identical",
                }
            )
        text = root_bytes.decode("utf-8")
        for token in ("OpenStreetMap", "ODbL-1.0", "Natural Earth", "DejaVu Sans Bold", "JourneyLiveWallpaper", "assets/proprietary/"):
            if token not in text:
                errors.append(
                    {
                        "code": "NOTICE_INCOMPLETE",
                        "message": f"Canonical notice missing required attribution/isolation token `{token}`",
                    }
                )

    return {
        "passed": len(errors) == 0,
        "rootNotice": str(root_notice),
        "assetNotice": str(asset_notice),
        "errors": errors,
    }


def _collect_pack_paths(inputs: List[Path]) -> List[Path]:
    found: List[Path] = []
    for p in inputs:
        if p.is_file():
            found.append(p)
        elif p.is_dir():
            found.extend(sorted(p.rglob("*.json")))
        else:
            found.append(p)
    return found


def main(argv: List[str] | None = None) -> int:
    parser = argparse.ArgumentParser(description="Validate Schema v2 corridor packs, digest integrity, and ODbL notices.")
    parser.add_argument("--packs", nargs="*", type=Path, default=[], help="Pack JSON files or directories to validate.")
    parser.add_argument("--strict", action="store_true", help="Enable strict median heading checks.")
    parser.add_argument("--check-notices", action="store_true", help="Verify unified ODbL third-party notices.")
    parser.add_argument("--audit-legacy-anchors", action="store_true", help="Audit legacy CORRIDORS anchor continuity.")
    parser.add_argument("--report", type=Path, default=None, help="Optional JSON report output path.")
    args = parser.parse_args(argv)

    repo_root = Path(__file__).resolve().parent.parent
    report: Dict[str, Any] = {"passed": True, "packs": []}

    for pack_path in _collect_pack_paths(args.packs):
        if not pack_path.is_file():
            res = {
                "path": str(pack_path),
                "passed": False,
                "errors": [{"code": "FILE_NOT_FOUND", "message": f"Missing file {pack_path}"}],
            }
        else:
            try:
                data = json.loads(pack_path.read_text(encoding="utf-8"))
                res = validate_pack(data, str(pack_path), strict=args.strict)
            except json.JSONDecodeError as exc:
                res = {
                    "path": str(pack_path),
                    "passed": False,
                    "errors": [{"code": "INVALID_JSON", "message": str(exc)}],
                }
        report["packs"].append(res)
        if not res["passed"]:
            report["passed"] = False

    if args.check_notices:
        notices_res = validate_notices(repo_root)
        report["notices"] = notices_res
        if not notices_res["passed"]:
            report["passed"] = False

    if args.audit_legacy_anchors:
        import fetch_osm_corridor  # noqa: E402

        legacy_res = audit_legacy_anchors(fetch_osm_corridor.CORRIDORS)
        report["legacyAnchors"] = legacy_res
        if not legacy_res["passed"]:
            report["passed"] = False

    if args.report:
        args.report.parent.mkdir(parents=True, exist_ok=True)
        args.report.write_text(json.dumps(report, indent=2) + "\n", encoding="utf-8")

    for p in report["packs"]:
        status = "PASS" if p["passed"] else "FAIL"
        print(f"[{status}] pack {p['path']} (errors={len(p['errors'])})")
        for err in p["errors"]:
            print(f"  - {err['code']}: {err['message']}")

    if "notices" in report:
        status = "PASS" if report["notices"]["passed"] else "FAIL"
        print(f"[{status}] notices parity check")
        for err in report["notices"]["errors"]:
            print(f"  - {err['code']}: {err['message']}")

    if "legacyAnchors" in report:
        status = "PASS" if report["legacyAnchors"]["passed"] else "FAIL"
        print(f"[{status}] legacy anchors audit")
        for city, c_res in report["legacyAnchors"]["cities"].items():
            print(f"  - {city}: max_gap_m={c_res['max_gap_m']}m, failures={len(c_res['failures'])}")

    return 0 if report["passed"] else 1


if __name__ == "__main__":
    sys.exit(main())
