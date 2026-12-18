#!/usr/bin/env python3
"""
Deterministic offline Schema v2 OpenStreetMap corridor baker and anchor auditor
for The Long Way Home.

Sign & unit conventions (locked Execution Blueprint v1.0):
  - World coordinates: x = East (m), y = North (m), s = cumulative distance (m), z = elevation (m).
  - Heading: atan2(east, north) in radians (0 = North, +pi/2 = East).
  - Curvature k: rad/m, positive k increases heading (right-hand turn).
  - Lateral offset / side: positive = right of travel direction, negative = left.
"""

from __future__ import annotations

import argparse
import hashlib
import json
import math
import sys
import time
from pathlib import Path
from typing import Any, Dict, List, Optional, Tuple

TOOLS_DIR = Path(__file__).resolve().parent
if str(TOOLS_DIR) not in sys.path:
    sys.path.insert(0, str(TOOLS_DIR))

import corridor_digest  # noqa: E402
import corridor_validate  # noqa: E402

USER_AGENT = "LongWayHomeCorridorBuilder/2.0 (https://github.com/toyetoye/longwayhome)"
OSM_MAP_URL = "https://api.openstreetmap.org/api/0.6/map.json?bbox={min_lon:.6f},{min_lat:.6f},{max_lon:.6f},{max_lat:.6f}"
SAMPLE_SPACING = 20.0
EARTH_RADIUS_M = 6378137.0
MAX_SEAM_GAP_M = 0.5
RDP_EPSILON_M = 0.20
MAX_CENTRELINE_ERROR_M = 0.25

# Legacy pre-v2 anchor table retained specifically as the permanent disconnected-anchor
# regression target (`--validate-only` must report > 0.5m gaps on these anchors).
CORRIDORS = {
    "lagos": [
        {
            "name": "Victoria Island - Ahmadu Bello Way",
            "default_street": "Ahmadu Bello Way",
            "bridge": False,
            "anchors": [(6.4272, 3.4160), (6.4302, 3.4240), (6.4338, 3.4318)],
        },
        {
            "name": "Ikoyi - Bourdillon Road",
            "default_street": "Bourdillon Road",
            "bridge": False,
            "anchors": [(6.4430, 3.4335), (6.4472, 3.4385), (6.4508, 3.4422)],
        },
        {
            "name": "Lekki-Ikoyi Link Bridge",
            "default_street": "Lekki-Ikoyi Link Bridge",
            "bridge": True,
            "anchors": [(6.4508, 3.4422), (6.4490, 3.4490), (6.4472, 3.4558)],
        },
        {
            "name": "Lekki Phase 1 - Admiralty Way",
            "default_street": "Admiralty Way",
            "bridge": False,
            "anchors": [(6.4472, 3.4558), (6.4446, 3.4638), (6.4420, 3.4712)],
        },
        {
            "name": "Third Mainland Bridge",
            "default_street": "Third Mainland Bridge",
            "bridge": True,
            "anchors": [(6.4690, 3.3970), (6.4865, 3.3978), (6.5040, 3.3985)],
        },
    ],
    "nyc": [
        {
            "name": "Midtown - Fifth Avenue",
            "default_street": "Fifth Avenue",
            "bridge": False,
            "anchors": [(40.7615, -73.9752), (40.7548, -73.9801), (40.7484, -73.9848)],
        },
        {
            "name": "Flatiron - Broadway",
            "default_street": "Broadway",
            "bridge": False,
            "anchors": [(40.7410, -73.9896), (40.7310, -73.9930), (40.7215, -74.0000)],
        },
        {
            "name": "Brooklyn Bridge",
            "default_street": "Brooklyn Bridge",
            "bridge": True,
            "anchors": [(40.7126, -74.0052), (40.7065, -73.9978), (40.7003, -73.9904)],
        },
        {
            "name": "DUMBO - Adams Street",
            "default_street": "Adams Street",
            "bridge": False,
            "anchors": [(40.7003, -73.9904), (40.6968, -73.9908), (40.6935, -73.9912)],
        },
    ],
}


def latlon_to_meters(lat: float, lon: float, ref_lat: float, ref_lon: float) -> Tuple[float, float]:
    cos_lat = math.cos(math.radians(ref_lat))
    east = math.radians(lon - ref_lon) * EARTH_RADIUS_M * cos_lat
    north = math.radians(lat - ref_lat) * EARTH_RADIUS_M
    return east, north


def clamp(v: float, lo: float, hi: float) -> float:
    return max(lo, min(hi, v))


DEFAULT_HALF_RAMP_M = 20.0


def smooth_span_elevation(
    spans: List[Dict[str, Any]],
    s: float,
    total_length: Optional[float] = None,
    closed: bool = False,
    half_ramp_m: float = DEFAULT_HALF_RAMP_M,
) -> float:
    """
    Evaluate smooth C1 multi-span elevation matching Java BendTable.ElevationProfile.
    Uses symmetric boundary-centered cubic smoothstep transitions so arbitrary
    sequences of road/bridge/viaduct/tunnel spans never produce step cliffs.
    """
    if not spans or not math.isfinite(s):
        return 0.0
    n = len(spans)
    length = float(total_length) if total_length and total_length > 0.0 else float(spans[-1]["s1"])
    hr = max(0.5, float(half_ramp_m))

    if not closed:
        if s <= 0.0:
            return float(spans[0]["deckZ"])
        if length > 0.0 and s >= length:
            return float(spans[-1]["deckZ"])
        w = s
    else:
        w = (s % length) if length > 0.0 else s

    def _eval_transition(start_s: float, end_s: float, z0: float, z1: float, val: float) -> float:
        u = clamp((val - start_s) / (end_s - start_s), 0.0, 1.0)
        t = u * u * (3.0 - 2.0 * u)
        return z0 + (z1 - z0) * t

    if closed and n >= 2 and length > 0.0:
        z_last = float(spans[-1]["deckZ"])
        z_first = float(spans[0]["deckZ"])
        if z_last != z_first:
            h_wrap = min(
                hr,
                0.45 * max(0.0, float(spans[-1]["s1"]) - float(spans[-1]["s0"])),
                0.45 * max(0.0, float(spans[0]["s1"]) - float(spans[0]["s0"])),
            )
            if h_wrap > 1e-6:
                if w < h_wrap:
                    return _eval_transition(-h_wrap, h_wrap, z_last, z_first, w)
                if w - length > -h_wrap:
                    return _eval_transition(-h_wrap, h_wrap, z_last, z_first, w - length)

    for i in range(n - 1):
        a = spans[i]
        b = spans[i + 1]
        z_a = float(a["deckZ"])
        z_b = float(b["deckZ"])
        if z_a != z_b:
            h = min(
                hr,
                0.45 * max(0.0, float(a["s1"]) - float(a["s0"])),
                0.45 * max(0.0, float(b["s1"]) - float(b["s0"])),
            )
            if h > 1e-6:
                boundary = float(a["s1"])
                if boundary - h <= w <= boundary + h:
                    return _eval_transition(boundary - h, boundary + h, z_a, z_b, w)

    for i, sp in enumerate(spans):
        if w >= float(sp["s0"]) and (w < float(sp["s1"]) or i == n - 1):
            return float(sp["deckZ"])
    return float(spans[-1]["deckZ"])


def evaluate_elevation_profile(
    spans: List[Dict[str, Any]],
    s_values: List[float],
    total_length: Optional[float] = None,
    closed: bool = False,
    half_ramp_m: float = DEFAULT_HALF_RAMP_M,
) -> List[float]:
    return [
        smooth_span_elevation(spans, s, total_length=total_length, closed=closed, half_ramp_m=half_ramp_m)
        for s in s_values
    ]


def sha256_file(path: Path) -> str:
    h = hashlib.sha256()
    with path.open("rb") as f:
        while True:
            chunk = f.read(65536)
            if not chunk:
                break
            h.update(chunk)
    return h.hexdigest()


def point_to_segment_distance(px: float, py: float, ax: float, ay: float, bx: float, by: float) -> float:
    vx = bx - ax
    vy = by - ay
    seg_len_sq = vx * vx + vy * vy
    if seg_len_sq < 1e-12:
        return math.hypot(px - ax, py - ay)
    t = clamp(((px - ax) * vx + (py - ay) * vy) / seg_len_sq, 0.0, 1.0)
    proj_x = ax + t * vx
    proj_y = ay + t * vy
    return math.hypot(px - proj_x, py - proj_y)


def rdp_indices(pts_xy: List[Tuple[float, float]], start_idx: int, end_idx: int, epsilon_m: float) -> List[int]:
    """Return kept indices in [start_idx, end_idx] using Ramer-Douglas-Peucker simplification."""
    if end_idx - start_idx <= 1:
        return [start_idx, end_idx] if end_idx > start_idx else [start_idx]

    ax, ay = pts_xy[start_idx]
    bx, by = pts_xy[end_idx]
    max_dist = -1.0
    max_idx = -1
    for i in range(start_idx + 1, end_idx):
        px, py = pts_xy[i]
        d = point_to_segment_distance(px, py, ax, ay, bx, by)
        if d > max_dist:
            max_dist = d
            max_idx = i

    if max_dist > epsilon_m and max_idx != -1:
        left = rdp_indices(pts_xy, start_idx, max_idx, epsilon_m)
        right = rdp_indices(pts_xy, max_idx, end_idx, epsilon_m)
        return left[:-1] + right
    return [start_idx, end_idx]


def project_point_onto_polyline(px: float, py: float, poly: List[Tuple[float, float]], cum_s: List[float]) -> Tuple[float, float, float]:
    best_dist_sq = float("inf")
    best_s = 0.0
    best_across = 0.0
    for i in range(len(poly) - 1):
        x0, y0 = poly[i]
        x1, y1 = poly[i + 1]
        vx = x1 - x0
        vy = y1 - y0
        seg_len_sq = vx * vx + vy * vy
        if seg_len_sq < 1e-6:
            continue
        seg_len = math.sqrt(seg_len_sq)
        t = clamp(((px - x0) * vx + (py - y0) * vy) / seg_len_sq, 0.0, 1.0)
        proj_x = x0 + t * vx
        proj_y = y0 + t * vy
        dx = px - proj_x
        dy = py - proj_y
        dist_sq = dx * dx + dy * dy
        if dist_sq < best_dist_sq:
            best_dist_sq = dist_sq
            best_s = cum_s[i] + t * seg_len
            tx = vx / seg_len
            ty = vy / seg_len
            # Right normal of (tx, ty) in (east, north) is (ty, -tx)
            best_across = dx * ty - dy * tx
    return best_s, best_across, math.sqrt(best_dist_sq)


def parse_lanes(tags: dict) -> Tuple[int, int, str]:
    oneway = str(tags.get("oneway", "")).lower() in ("yes", "true", "1")
    source = "highway_default"
    fwd: Optional[int] = None
    bwd: Optional[int] = None

    if "lanes:forward" in tags:
        try:
            fwd = max(1, int(round(float(str(tags["lanes:forward"]).split(";")[0].strip()))))
            source = "osm_tag"
        except ValueError:
            pass
    if "lanes:backward" in tags:
        try:
            bwd = max(0, int(round(float(str(tags["lanes:backward"]).split(";")[0].strip()))))
            source = "osm_tag"
        except ValueError:
            pass
    if fwd is None and "lanes" in tags:
        try:
            total = max(1, int(round(float(str(tags["lanes"]).split(";")[0].strip()))))
            source = "osm_tag"
            if oneway:
                fwd = total
                bwd = 0
            else:
                fwd = max(1, (total + 1) // 2)
                bwd = max(0, total - fwd)
        except ValueError:
            pass

    if fwd is None:
        hw = str(tags.get("highway", "residential")).lower()
        default_total = 4 if hw in ("motorway", "trunk", "primary") else 2
        if oneway:
            fwd = max(1, default_total // 2)
            bwd = 0
        else:
            fwd = max(1, default_total // 2)
            bwd = max(1, default_total - fwd)
    if bwd is None:
        bwd = 0 if oneway else fwd

    return fwd, bwd, source


def parse_span_kind_and_deck_z(tags: dict) -> Tuple[str, float]:
    if str(tags.get("tunnel", "")).lower() in ("yes", "true", "1"):
        return "tunnel", -4.5
    bridge_val = str(tags.get("bridge", "")).lower()
    if bridge_val in ("yes", "true", "1", "viaduct", "cable_stayed", "suspension"):
        kind = "viaduct" if bridge_val == "viaduct" else "bridge"
        deck_z = 6.5
        if "deck_z" in tags:
            try:
                deck_z = float(tags["deck_z"])
            except ValueError:
                pass
        elif "layer" in tags:
            try:
                deck_z = clamp(float(tags["layer"]) * 4.5, 3.0, 24.0)
            except ValueError:
                pass
        return kind, deck_z
    return "road", 0.0


def resolve_building_height(tags: dict, city: str, way_id: int, clamps: List[dict]) -> Tuple[float, str]:
    raw_h: Optional[float] = None
    source = "type_default"

    if "height" in tags:
        cleaned = str(tags["height"]).lower().replace("m", "").strip().split(";")[0]
        try:
            raw_h = float(cleaned)
            source = "osm_height"
        except ValueError:
            raw_h = None

    if raw_h is None and "building:levels" in tags:
        cleaned = str(tags["building:levels"]).strip().split(";")[0]
        try:
            levels = float(cleaned)
            raw_h = levels * 3.4
            source = "osm_levels"
        except ValueError:
            raw_h = None

    if raw_h is None:
        btype = str(tags.get("building", "yes")).lower()
        if btype in ("skyscraper", "tower", "office"):
            floors = 10 if city == "nyc" else 6
        elif btype in ("commercial", "hotel", "retail", "public"):
            floors = 6 if city == "nyc" else 4
        elif btype in ("apartments", "residential"):
            floors = 5 if city == "nyc" else 3
        else:
            floors = 3 if city == "nyc" else 2
        raw_h = floors * 3.4
        source = "type_default"

    clamped_h = round(clamp(raw_h, 3.0, 120.0), 3)
    if abs(clamped_h - round(raw_h, 3)) > 1e-6:
        clamps.append(
            {
                "feature": f"building:{way_id}",
                "field": "height",
                "from": round(raw_h, 3),
                "to": clamped_h,
            }
        )
    return clamped_h, source


def has_shops(tags: dict) -> bool:
    if tags.get("shop") or tags.get("amenity"):
        return True
    return str(tags.get("building", "")).lower() in ("commercial", "retail", "supermarket", "bank", "hotel")


def parse_osm_extract(extract_path: Path) -> Tuple[Dict[int, Tuple[float, float, dict]], Dict[int, dict], str]:
    data = json.loads(extract_path.read_text(encoding="utf-8"))
    nodes: Dict[int, Tuple[float, float, dict]] = {}
    ways: Dict[int, dict] = {}
    for el in data.get("elements", []):
        el_type = el.get("type")
        eid = el.get("id")
        if eid is None:
            continue
        eid_int = int(eid)
        if el_type == "node" and "lat" in el and "lon" in el:
            nodes[eid_int] = (float(el["lat"]), float(el["lon"]), dict(el.get("tags", {})))
        elif el_type == "way":
            ways[eid_int] = {
                "id": eid_int,
                "nodes": [int(n) for n in el.get("nodes", [])],
                "tags": dict(el.get("tags", {})),
            }
    ts = str(data.get("osm3s", {}).get("timestamp_osm_base") or data.get("timestamp") or "pinned-offline")
    return nodes, ways, ts


def _slice_way_nodes(way_nodes: List[int], direction: str, from_node: Optional[int], to_node: Optional[int]) -> List[int]:
    seq = list(way_nodes)
    if direction == "reverse":
        seq.reverse()
    elif direction != "forward":
        raise ValueError(f"Unsupported directedWay direction: {direction!r}")

    is_closed_loop = len(seq) >= 3 and seq[0] == seq[-1]
    if from_node is not None:
        if from_node not in seq:
            raise ValueError(f"fromNode {from_node} not present in way sequence")
        if is_closed_loop and to_node is not None and to_node in seq:
            ring = seq[:-1]
            start_idx = ring.index(from_node)
            rotated = ring[start_idx:] + ring[:start_idx]
            if to_node == from_node:
                return rotated + [from_node]
            end_idx = rotated.index(to_node)
            return rotated[: end_idx + 1]
        seq = seq[seq.index(from_node) :]
    if to_node is not None:
        if to_node not in seq:
            raise ValueError(f"toNode {to_node} not present in sliced way sequence")
        seq = seq[: seq.index(to_node) + 1]
    if len(seq) < 2:
        raise ValueError("Directed way slice must contain at least 2 nodes")
    return seq


def _merge_contiguous_ranges(records: List[dict], key_fields: Tuple[str, ...]) -> List[dict]:
    if not records:
        return []
    merged = [dict(records[0])]
    for rec in records[1:]:
        prev = merged[-1]
        if all(prev.get(k) == rec.get(k) for k in key_fields) and abs(prev["s1"] - rec["s0"]) <= 1e-4:
            prev["s1"] = rec["s1"]
        else:
            merged.append(dict(rec))
    return merged


def bake_chapter_offline(chapter_spec: dict, extract_dir: Path) -> dict:
    city = str(chapter_spec["city"])
    chapter = str(chapter_spec["chapter"])
    extract_file = str(chapter_spec["extractFile"])
    expected_sha = str(chapter_spec["extractSha256"])
    directed_ways = list(chapter_spec.get("directedWays", []))
    if not directed_ways:
        raise ValueError(f"{city}/{chapter}: manifest chapter has empty directedWays")

    extract_path = extract_dir / extract_file
    if not extract_path.is_file():
        raise FileNotFoundError(f"{city}/{chapter}: pinned extract missing at {extract_path}")

    actual_sha = sha256_file(extract_path)
    if actual_sha != expected_sha:
        raise ValueError(
            f"{city}/{chapter}: SHA-256 mismatch on {extract_path} (expected {expected_sha}, got {actual_sha})"
        )

    nodes, ways, timestamp = parse_osm_extract(extract_path)

    # 1. Trace connected directedWays along shared OSM topology
    dense_vertices: List[dict] = []
    max_seam_gap_m = 0.0
    for w_idx, wspec in enumerate(directed_ways):
        way_id = int(wspec["wayId"])
        if way_id not in ways:
            raise ValueError(f"{city}/{chapter}: directedWay wayId={way_id} not found in extract")
        way = ways[way_id]
        nd_seq = _slice_way_nodes(
            way["nodes"],
            str(wspec.get("direction", "forward")),
            wspec.get("fromNode"),
            wspec.get("toNode"),
        )
        missing = [nid for nid in nd_seq if nid not in nodes]
        if missing:
            raise ValueError(f"{city}/{chapter}: way {way_id} references missing nodes {missing[:5]}")

        tags = dict(way["tags"])
        if "deckZ" in wspec:
            tags["deckZ"] = wspec["deckZ"]
        span_kind, deck_z = parse_span_kind_and_deck_z(tags)
        street_name = str(tags.get("name") or tags.get("ref") or chapter_spec.get("defaultStreet") or "Unnamed Road")
        fwd_lanes, bwd_lanes, lane_src = parse_lanes(tags)

        start_offset = 0
        if w_idx > 0:
            prev = dense_vertices[-1]
            first_nid = nd_seq[0]
            first_lat, first_lon, _ = nodes[first_nid]
            dx, dy = latlon_to_meters(first_lat, first_lon, prev["lat"], prev["lon"])
            seam_gap = math.hypot(dx, dy)
            max_seam_gap_m = max(max_seam_gap_m, seam_gap)
            if seam_gap > MAX_SEAM_GAP_M:
                raise ValueError(
                    f"{city}/{chapter}: disconnected way seam after way {prev['wayId']} -> {way_id}: {seam_gap:.3f}m"
                )
            if first_nid == prev["nodeId"] or seam_gap < 1e-4:
                prev["featureBoundary"] = True
                prev["outgoing"] = {
                    "wayId": way_id,
                    "spanKind": span_kind,
                    "deckZ": deck_z,
                    "street": street_name,
                    "forwardLanes": fwd_lanes,
                    "backwardLanes": bwd_lanes,
                    "laneSource": lane_src,
                }
                start_offset = 1

        for nid in nd_seq[start_offset:]:
            lat, lon, ntags = nodes[nid]
            if dense_vertices:
                prev_v = dense_vertices[-1]
                dx_dup, dy_dup = latlon_to_meters(lat, lon, prev_v["lat"], prev_v["lon"])
                if math.hypot(dx_dup, dy_dup) < 0.05:
                    continue
            is_crossing = ntags.get("highway") == "crossing" or "crossing" in ntags
            dense_vertices.append(
                {
                    "nodeId": nid,
                    "lat": lat,
                    "lon": lon,
                    "nodeTags": ntags,
                    "wayId": way_id,
                    "spanKind": span_kind,
                    "deckZ": deck_z,
                    "street": street_name,
                    "forwardLanes": fwd_lanes,
                    "backwardLanes": bwd_lanes,
                    "laneSource": lane_src,
                    "isCrossing": is_crossing,
                    "featureBoundary": len(dense_vertices) == 0 or is_crossing,
                }
            )

    if len(dense_vertices) < 2:
        raise ValueError(f"{city}/{chapter}: traced way path has fewer than 2 vertices")
    dense_vertices[-1]["featureBoundary"] = True

    origin_spec = chapter_spec.get("origin") or {"lat": dense_vertices[0]["lat"], "lon": dense_vertices[0]["lon"]}
    ref_lat = float(origin_spec["lat"])
    ref_lon = float(origin_spec["lon"])

    dense_xy: List[Tuple[float, float]] = [
        latlon_to_meters(v["lat"], v["lon"], ref_lat, ref_lon) for v in dense_vertices
    ]

    # Mark feature transitions on dense vertex indices (spans, streets, lanes, crossings, way boundaries)
    must_keep = {0, len(dense_vertices) - 1}
    for i, v in enumerate(dense_vertices):
        if v["featureBoundary"] or v["isCrossing"]:
            must_keep.add(i)
        if i > 0:
            prev = dense_vertices[i - 1]
            prev_out = prev.get("outgoing", prev)
            if (
                prev_out["spanKind"] != v["spanKind"]
                or prev_out["street"] != v["street"]
                or prev_out["forwardLanes"] != v["forwardLanes"]
                or prev_out["backwardLanes"] != v["backwardLanes"]
            ):
                must_keep.add(i)

    ordered_must_keep = sorted(must_keep)

    # 2. Adaptive feature-preserving RDP sampling (<= 0.25m geometric error)
    kept_set = set(ordered_must_keep)
    for k_idx in range(len(ordered_must_keep) - 1):
        a = ordered_must_keep[k_idx]
        b = ordered_must_keep[k_idx + 1]
        for kept in rdp_indices(dense_xy, a, b, RDP_EPSILON_M):
            kept_set.add(kept)
    kept_indices = sorted(kept_set)

    # Measure worst-case lateral error of every dense vertex relative to the kept polyline
    max_centreline_error = 0.0
    for j in range(len(kept_indices) - 1):
        ia = kept_indices[j]
        ib = kept_indices[j + 1]
        ax, ay = dense_xy[ia]
        bx, by = dense_xy[ib]
        for idx in range(ia + 1, ib):
            px, py = dense_xy[idx]
            err = point_to_segment_distance(px, py, ax, ay, bx, by)
            if err > max_centreline_error:
                max_centreline_error = err

    if max_centreline_error > MAX_CENTRELINE_ERROR_M:
        raise ValueError(
            f"{city}/{chapter}: centreline approximation error {max_centreline_error:.4f}m > {MAX_CENTRELINE_ERROR_M}m"
        )

    # Compute exact cumulative arc length along kept chords so s matches chord steps consistently
    kept_s: List[float] = [0.0]
    for j in range(1, len(kept_indices)):
        p0 = dense_xy[kept_indices[j - 1]]
        p1 = dense_xy[kept_indices[j]]
        kept_s.append(kept_s[-1] + math.hypot(p1[0] - p0[0], p1[1] - p0[1]))
    total_length = round(kept_s[-1], 3)

    dense_to_kept_s = {idx: round(kept_s[pos], 3) for pos, idx in enumerate(kept_indices)}

    # Build edge headings, vertex headings, curvature k, and elevation z
    edge_hdg: List[float] = []
    edge_ds: List[float] = []
    for j in range(len(kept_indices) - 1):
        p0 = dense_xy[kept_indices[j]]
        p1 = dense_xy[kept_indices[j + 1]]
        dx = p1[0] - p0[0]
        dy = p1[1] - p0[1]
        edge_hdg.append(math.atan2(dx, dy))
        edge_ds.append(math.hypot(dx, dy))

    clamps: List[dict] = []
    centreline: List[List[float]] = []
    for j, d_idx in enumerate(kept_indices):
        x_val, y_val = dense_xy[d_idx]
        if j == 0:
            hdg = edge_hdg[0]
            k_val = 0.0
        elif j == len(kept_indices) - 1:
            hdg = edge_hdg[-1]
            k_val = 0.0
        else:
            h_in = edge_hdg[j - 1]
            h_out = edge_hdg[j]
            hdg = math.atan2(math.sin(h_in) + math.sin(h_out), math.cos(h_in) + math.cos(h_out))
            dhdg = corridor_validate.angle_diff(h_out, h_in)
            avg_ds = max(1.0, 0.5 * (edge_ds[j - 1] + edge_ds[j]))
            raw_k = dhdg / avg_ds
            k_clamped = clamp(raw_k, -0.08, 0.08)
            if abs(k_clamped - raw_k) > 1e-6:
                clamps.append(
                    {
                        "feature": f"centreline:{j}",
                        "field": "k",
                        "from": round(raw_k, 6),
                        "to": round(k_clamped, 6),
                    }
                )
            k_val = k_clamped

        z_val = float(dense_vertices[d_idx]["deckZ"])
        centreline.append(
            [
                round(kept_s[j], 3),
                round(x_val, 3),
                round(y_val, 3),
                round(hdg, 6),
                round(k_val, 6),
                round(z_val, 3),
            ]
        )

    # 3. Extract contiguous spans, streets, lanes over kept segments
    raw_spans: List[dict] = []
    raw_streets: List[dict] = []
    raw_lanes: List[dict] = []
    for j in range(len(kept_indices) - 1):
        d0 = kept_indices[j]
        d1 = kept_indices[j + 1]
        s0 = round(kept_s[j], 3)
        s1 = round(kept_s[j + 1], 3)
        # Segment attributes are owned by the ending vertex of dense steps inside [d0+1..d1]
        attr_v = dense_vertices[min(d0 + 1, d1)]
        raw_spans.append({"s0": s0, "s1": s1, "kind": attr_v["spanKind"], "deckZ": round(attr_v["deckZ"], 3)})
        raw_streets.append({"s0": s0, "s1": s1, "name": attr_v["street"]})
        raw_lanes.append(
            {
                "s0": s0,
                "s1": s1,
                "forward": attr_v["forwardLanes"],
                "backward": attr_v["backwardLanes"],
                "source": attr_v["laneSource"],
            }
        )

    spans = _merge_contiguous_ranges(raw_spans, ("kind", "deckZ"))
    streets = _merge_contiguous_ranges(raw_streets, ("name",))
    lanes = _merge_contiguous_ranges(raw_lanes, ("forward", "backward", "source"))

    # 4. Crossings and nearby transit stops
    crossings: List[dict] = []
    for d_idx in ordered_must_keep:
        v = dense_vertices[d_idx]
        if v["isCrossing"]:
            ntags = v["nodeTags"]
            crossings.append(
                {
                    "s": dense_to_kept_s[d_idx],
                    "kind": str(ntags.get("crossing") or "marked"),
                    "signalized": str(ntags.get("crossing", "")).lower() == "traffic_signals",
                }
            )

    kept_xy = [dense_xy[i] for i in kept_indices]
    stops: List[dict] = []
    for nid, (lat, lon, ntags) in sorted(nodes.items()):
        is_stop = (
            ntags.get("highway") == "bus_stop"
            or ntags.get("public_transport") in ("platform", "stop_position")
        )
        if not is_stop:
            continue
        px, py = latlon_to_meters(lat, lon, ref_lat, ref_lon)
        s_pos, across, dist = project_point_onto_polyline(px, py, kept_xy, kept_s)
        if dist <= 30.0:
            stops.append(
                {
                    "s": round(s_pos, 3),
                    "side": 1 if across >= 0.0 else -1,
                    "kind": "bus_stop",
                    "name": str(ntags.get("name", ""))[:48],
                }
            )
    stops.sort(key=lambda item: (item["s"], item["side"], item["name"]))

    # 5. Extract non-overlapping buildings within [8m, 58m] laterally + clamp log
    candidate_buildings: List[Tuple[dict, List[dict]]] = []
    for way_id in sorted(ways.keys()):
        way = ways[way_id]
        tags = way["tags"]
        if not tags.get("building"):
            continue
        nd_refs = list(way["nodes"])
        if len(nd_refs) >= 2 and nd_refs[0] == nd_refs[-1]:
            nd_refs = nd_refs[:-1]
        coords = [nodes[nid] for nid in nd_refs if nid in nodes]
        if len(coords) < 3:
            continue

        b_xy = [latlon_to_meters(lt, ln, ref_lat, ref_lon) for lt, ln, _ in coords]
        cx = sum(p[0] for p in b_xy) / len(b_xy)
        cy = sum(p[1] for p in b_xy) / len(b_xy)
        c_s, c_across, c_dist = project_point_onto_polyline(cx, cy, kept_xy, kept_s)
        if c_s < 0.0 or c_s > total_length or c_dist < 8.0 or c_dist > 58.0:
            continue

        # Skip buildings adjacent to bridges unless far enough from the deck
        sp_at_b = None
        for sp in spans:
            if sp["s0"] <= c_s <= sp["s1"]:
                sp_at_b = sp
                break
        if sp_at_b is not None and sp_at_b["kind"] in ("bridge", "viaduct", "overpass"):
            continue

        s_vals: List[float] = []
        a_vals: List[float] = []
        for px, py in b_xy:
            ps, pa, _ = project_point_onto_polyline(px, py, kept_xy, kept_s)
            s_vals.append(ps)
            a_vals.append(pa)

        local_clamps: List[dict] = []
        raw_w = max(s_vals) - min(s_vals)
        raw_d = max(a_vals) - min(a_vals)
        w_clamped = round(clamp(raw_w, 5.0, 55.0), 3)
        d_clamped = round(clamp(raw_d, 4.0, 45.0), 3)
        if abs(w_clamped - round(raw_w, 3)) > 1e-6:
            local_clamps.append({"feature": f"building:{way_id}", "field": "w", "from": round(raw_w, 3), "to": w_clamped})
        if abs(d_clamped - round(raw_d, 3)) > 1e-6:
            local_clamps.append({"feature": f"building:{way_id}", "field": "d", "from": round(raw_d, 3), "to": d_clamped})

        height_m, height_src = resolve_building_height(tags, city, way_id, local_clamps)
        side = 1 if c_across >= 0.0 else -1
        b_obj = {
            "id": way_id,
            "ring": [[round(px, 3), round(py, 3)] for px, py in b_xy],
            "s": round(c_s, 3),
            "side": side,
            "offset": round(abs(c_across), 3),
            "w": w_clamped,
            "d": d_clamped,
            "height": height_m,
            "heightSource": height_src,
            "shops": has_shops(tags),
            "name": str(tags.get("name", ""))[:48],
        }
        candidate_buildings.append((b_obj, local_clamps))

    candidate_buildings.sort(key=lambda item: (-item[0]["height"], -(1 if item[0]["name"] else 0), item[0]["s"], item[0]["id"]))
    kept_buildings: List[Tuple[dict, List[dict]]] = []
    for cand, cand_clamps in candidate_buildings:
        conflict = False
        for ex, _ in kept_buildings:
            if ex["side"] == cand["side"] and abs(ex["s"] - cand["s"]) < (ex["w"] + cand["w"]) * 0.5 + 1.5:
                conflict = True
                break
        if not conflict:
            kept_buildings.append((cand, cand_clamps))

    kept_buildings.sort(key=lambda item: (item[0]["s"], item[0]["side"], item[0]["id"]))
    buildings: List[dict] = []
    for b_obj, b_clamps in kept_buildings:
        buildings.append(b_obj)
        clamps.extend(b_clamps)

    closed = bool(chapter_spec.get("closed", False))
    pack: Dict[str, Any] = {
        "schema": 2,
        "city": city,
        "chapter": chapter,
        "source": {
            "provider": "OpenStreetMap",
            "extractSha256": actual_sha,
            "timestamp": timestamp,
            "licence": "ODbL-1.0",
        },
        "origin": {
            "lat": ref_lat,
            "lon": ref_lon,
        },
        "length": total_length,
        "closed": closed,
        "centreline": centreline,
        "spans": spans,
        "streets": streets,
        "lanes": lanes,
        "crossings": crossings,
        "stops": stops,
        "buildings": buildings,
        "clamps": clamps,
        "metrics": {
            "maxSeamGapM": round(max_seam_gap_m, 4),
            "maxCentrelineErrorM": round(max_centreline_error, 4),
            "clampCount": len(clamps),
            "sampleCount": len(centreline),
        },
    }
    if not closed:
        pack["next"] = dict(chapter_spec["next"])

    pack["digest"] = corridor_digest.compute_digest(pack)
    return pack


def validate_manifest_structure(manifest: dict) -> List[str]:
    errors: List[str] = []
    if not isinstance(manifest, dict) or manifest.get("manifestVersion") != 2:
        errors.append("Manifest must be a JSON object with manifestVersion=2")
        return errors
    chapters = manifest.get("chapters")
    if not isinstance(chapters, list) or not chapters:
        errors.append("Manifest `chapters` must be a non-empty array")
        return errors
    for idx, ch in enumerate(chapters):
        for req in ("city", "chapter", "extractFile", "extractSha256", "origin"):
            if req not in ch:
                errors.append(f"chapters[{idx}] missing required key `{req}`")
    return errors


def run_offline_bake(manifest_path: Path, extract_dir: Path, out_dir: Path) -> int:
    manifest = json.loads(manifest_path.read_text(encoding="utf-8"))
    manifest_errors = validate_manifest_structure(manifest)
    if manifest_errors:
        for err in manifest_errors:
            print(f"[ERROR] {err}")
        return 1

    chapters = manifest["chapters"]
    for ch in chapters:
        pack = bake_chapter_offline(ch, extract_dir)
        dest = out_dir / pack["city"] / f"{pack['chapter']}.v2.json"
        dest.parent.mkdir(parents=True, exist_ok=True)
        dest.write_text(json.dumps(pack, separators=(",", ":"), ensure_ascii=False) + "\n", encoding="utf-8")
        print(
            f"[OK] baked {dest} (length={pack['length']}m, samples={len(pack['centreline'])}, "
            f"buildings={len(pack['buildings'])}, clamps={len(pack['clamps'])}, digest={pack['digest'][:12]})"
        )
    return 0


def run_validate_only(manifest_path: Optional[Path], skip_legacy: bool) -> int:
    ok = True
    if manifest_path is not None and manifest_path.is_file():
        manifest = json.loads(manifest_path.read_text(encoding="utf-8"))
        m_errors = validate_manifest_structure(manifest)
        if m_errors:
            ok = False
            for err in m_errors:
                print(f"[FAIL] manifest {manifest_path}: {err}")
        else:
            print(f"[OK] manifest schema v2 valid ({len(manifest['chapters'])} chapters): {manifest_path}")

    if not skip_legacy:
        legacy_audit = corridor_validate.audit_legacy_anchors(CORRIDORS, max_seam_gap_m=MAX_SEAM_GAP_M)
        for city, c_res in legacy_audit["cities"].items():
            status = "PASS" if c_res["passed"] else "FAIL"
            print(f"[{status}] legacy CORRIDORS '{city}': max_gap_m={c_res['max_gap_m']}m (threshold <= {MAX_SEAM_GAP_M}m)")
            for f in c_res["failures"]:
                wrap = " [wrap]" if f["is_closing_wrap"] else ""
                print(f"  - seam '{f['from_segment']}' -> '{f['to_segment']}'{wrap}: gap={f['gap_m']}m")
        if not legacy_audit["passed"]:
            ok = False

    return 0 if ok else 1


def fetch_bbox_legacy(
    min_lon: float,
    min_lat: float,
    max_lon: float,
    max_lat: float,
    nodes: Dict[int, Tuple[float, float]],
    ways: Dict[int, dict],
    depth: int = 0,
) -> None:
    import urllib.error
    import urllib.request

    url = OSM_MAP_URL.format(min_lon=min_lon, min_lat=min_lat, max_lon=max_lon, max_lat=max_lat)
    req = urllib.request.Request(url, headers={"User-Agent": USER_AGENT, "Accept": "application/json"})
    for attempt in range(3):
        try:
            with urllib.request.urlopen(req, timeout=20) as resp:
                data = json.loads(resp.read().decode("utf-8"))
            for el in data.get("elements", []):
                t = el.get("type")
                eid = el.get("id")
                if t == "node" and eid is not None and "lat" in el and "lon" in el:
                    nodes[eid] = (float(el["lat"]), float(el["lon"]))
                elif t == "way" and eid is not None:
                    ways[eid] = el
            time.sleep(0.35)
            return
        except urllib.error.HTTPError as err:
            if err.code == 400 and depth < 2:
                mid_lon = 0.5 * (min_lon + max_lon)
                mid_lat = 0.5 * (min_lat + max_lat)
                for sub in (
                    (min_lon, min_lat, mid_lon, mid_lat),
                    (mid_lon, min_lat, max_lon, mid_lat),
                    (min_lon, mid_lat, mid_lon, max_lat),
                    (mid_lon, mid_lat, max_lon, max_lat),
                ):
                    fetch_bbox_legacy(sub[0], sub[1], sub[2], sub[3], nodes, ways, depth + 1)
                return
            if attempt < 2:
                time.sleep(1.0 + attempt)
            else:
                raise RuntimeError(f"HTTP {err.code} fetching {url}") from err
        except (urllib.error.URLError, TimeoutError) as err:
            if attempt < 2:
                time.sleep(1.0 + attempt)
            else:
                raise RuntimeError(f"Network error fetching {url}: {err}") from err


def main(argv: List[str] | None = None) -> int:
    parser = argparse.ArgumentParser(description="Deterministic offline Schema v2 OSM corridor baker and auditor.")
    parser.add_argument("--validate-only", action="store_true", help="Audit manifest structure and legacy anchor seams offline (zero network).")
    parser.add_argument("--skip-legacy", action="store_true", help="Skip legacy CORRIDORS anchor audit during --validate-only.")
    parser.add_argument("--offline", action="store_true", help="Bake Schema v2 packs strictly offline from pinned OSM extracts.")
    parser.add_argument("--manifest", type=Path, default=TOOLS_DIR / "corridor_manifest.json", help="Path to corridor manifest JSON.")
    parser.add_argument("--extract-dir", type=Path, default=TOOLS_DIR.parent / "build" / "map-input", help="Directory holding pinned OSM extracts.")
    parser.add_argument("--output", type=Path, default=TOOLS_DIR.parent / "build" / "baked-routes", help="Output directory for baked Schema v2 packs.")
    args = parser.parse_args(argv)

    if args.validate_only:
        return run_validate_only(args.manifest, skip_legacy=args.skip_legacy)

    if args.offline:
        return run_offline_bake(args.manifest, args.extract_dir, args.output)

    parser.print_help()
    print("\nError: specify --validate-only or --offline (routine network access is disabled).")
    return 2


if __name__ == "__main__":
    sys.exit(main())
