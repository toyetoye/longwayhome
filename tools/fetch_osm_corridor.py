#!/usr/bin/env python3
"""
Build-time OpenStreetMap corridor extractor for The Long Way Home.

Fetches real road geometry, street names, bridges, and building footprints/heights
for iconic Lagos and NYC corridors using the public OpenStreetMap 0.6 map.json API
(ODbL), then exports compact game-ready JSON files into assets/routes/.
"""

from __future__ import annotations

import json
import math
import time
import urllib.error
import urllib.request
from pathlib import Path
from typing import Dict, List, Optional, Tuple

USER_AGENT = "LongWayHomeCorridorBuilder/1.0 (https://github.com/toyetoye/longwayhome)"
OSM_MAP_URL = "https://api.openstreetmap.org/api/0.6/map.json?bbox={min_lon:.6f},{min_lat:.6f},{max_lon:.6f},{max_lat:.6f}"
SAMPLE_SPACING = 20.0
EARTH_RADIUS_M = 6378137.0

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


def fetch_bbox(
    min_lon: float,
    min_lat: float,
    max_lon: float,
    max_lat: float,
    nodes: Dict[int, Tuple[float, float]],
    ways: Dict[int, dict],
    depth: int = 0,
) -> None:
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
                    fetch_bbox(sub[0], sub[1], sub[2], sub[3], nodes, ways, depth + 1)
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


def interpolate_polyline(anchors: List[Tuple[float, float]], step_m: float) -> List[Tuple[float, float]]:
    pts: List[Tuple[float, float]] = [anchors[0]]
    for i in range(len(anchors) - 1):
        lat0, lon0 = anchors[i]
        lat1, lon1 = anchors[i + 1]
        dx, dy = latlon_to_meters(lat1, lon1, lat0, lon0)
        dist = math.hypot(dx, dy)
        steps = max(1, int(round(dist / step_m)))
        for k in range(1, steps + 1):
            u = k / steps
            pts.append((lat0 + (lat1 - lat0) * u, lon0 + (lon1 - lon0) * u))
    return pts


def tile_centers_for_segment(anchors: List[Tuple[float, float]], spacing_m: float = 240.0) -> List[Tuple[float, float]]:
    return interpolate_polyline(anchors, spacing_m)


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
            # Right-hand signed lateral offset (+1 right of heading, -1 left)
            tx = vx / seg_len
            ty = vy / seg_len
            # Right normal of (tx, ty) in (east, north) is (ty, -tx)
            best_across = dx * ty - dy * tx
    return best_s, best_across, math.sqrt(best_dist_sq)


def parse_floors(tags: dict, city: str) -> int:
    max_floors = 16 if city == "nyc" else 10
    levels = tags.get("building:levels")
    if levels:
        try:
            val = int(round(float(str(levels).split(";")[0].strip())))
            return int(clamp(val, 1, max_floors))
        except ValueError:
            pass
    height = tags.get("height")
    if height:
        cleaned = str(height).lower().replace("m", "").strip().split(";")[0]
        try:
            val = int(round(float(cleaned) / 3.4))
            return int(clamp(val, 1, max_floors))
        except ValueError:
            pass
    btype = tags.get("building", "yes").lower()
    if btype in ("skyscraper", "tower", "office"):
        return 10 if city == "nyc" else 6
    if btype in ("commercial", "hotel", "retail", "public"):
        return 6 if city == "nyc" else 4
    if btype in ("apartments", "residential"):
        return 5 if city == "nyc" else 3
    return 3 if city == "nyc" else 2


def has_shops(tags: dict) -> bool:
    if tags.get("shop") or tags.get("amenity"):
        return True
    return tags.get("building", "").lower() in ("commercial", "retail", "supermarket", "bank", "hotel")


def build_corridor(city: str, segments: List[dict]) -> dict:
    nodes: Dict[int, Tuple[float, float]] = {}
    ways: Dict[int, dict] = {}
    for seg in segments:
        centers = tile_centers_for_segment(seg["anchors"], 250.0)
        # Skip tiles over deep open lagoon/river water where a bridge span exceeds 1.5 km to save unnecessary traffic,
        # while still sampling bridge ends and intermediate points for highway names & shapes.
        for idx, (lat, lon) in enumerate(centers):
            if seg["bridge"] and 1 < idx < len(centers) - 2 and idx % 2 == 1:
                continue
            half_lat = 0.0014
            half_lon = 0.0015
            fetch_bbox(lon - half_lon, lat - half_lat, lon + half_lon, lat + half_lat, nodes, ways)

    # Index named drivable highways for street names & curvature alignment
    highways = []
    for way in ways.values():
        tags = way.get("tags", {})
        hw = tags.get("highway")
        if not hw or hw in ("footway", "path", "steps", "cycleway", "pedestrian", "service"):
            continue
        nd_refs = way.get("nodes", [])
        coords = [nodes[nid] for nid in nd_refs if nid in nodes]
        if len(coords) >= 2:
            highways.append((tags, coords))

    samples: List[dict] = []
    buildings: List[dict] = []
    cursor_s = 0.0

    for seg in segments:
        anchors = seg["anchors"]
        ref_lat, ref_lon = anchors[0]
        raw_pts = interpolate_polyline(anchors, SAMPLE_SPACING)
        poly_xy = [latlon_to_meters(lat, lon, ref_lat, ref_lon) for lat, lon in raw_pts]
        cum_s = [0.0]
        for i in range(1, len(poly_xy)):
            cum_s.append(cum_s[-1] + math.hypot(poly_xy[i][0] - poly_xy[i - 1][0], poly_xy[i][1] - poly_xy[i - 1][1]))
        seg_len = cum_s[-1]

        # Build heading at each anchor-interpolated sample, nudged softly by nearest parallel OSM highway tangent
        headings: List[float] = []
        seg_sample_meta: List[Tuple[float, bool, str]] = []
        steps = max(2, int(round(seg_len / SAMPLE_SPACING)))
        for i in range(steps):
            local_s = i * SAMPLE_SPACING
            # Locate interpolated anchor position
            idx = 0
            while idx < len(cum_s) - 2 and cum_s[idx + 1] < local_s:
                idx += 1
            span = max(1e-6, cum_s[idx + 1] - cum_s[idx])
            t = clamp((local_s - cum_s[idx]) / span, 0.0, 1.0)
            px = poly_xy[idx][0] + (poly_xy[idx + 1][0] - poly_xy[idx][0]) * t
            py = poly_xy[idx][1] + (poly_xy[idx + 1][1] - poly_xy[idx][1]) * t
            anchor_hdg = math.atan2(poly_xy[idx + 1][0] - poly_xy[idx][0], poly_xy[idx + 1][1] - poly_xy[idx][1])

            best_dist = 45.0
            best_name = seg["default_street"]
            best_bridge = bool(seg["bridge"])
            best_hdg = anchor_hdg

            for htags, hcoords in highways:
                h_xy = [latlon_to_meters(lt, ln, ref_lat, ref_lon) for lt, ln in hcoords]
                for hi in range(len(h_xy) - 1):
                    ax, ay = h_xy[hi]
                    bx, by = h_xy[hi + 1]
                    vx, vy = bx - ax, by - ay
                    sl2 = vx * vx + vy * vy
                    if sl2 < 1e-3:
                        continue
                    ht = clamp(((px - ax) * vx + (py - ay) * vy) / sl2, 0.0, 1.0)
                    dist = math.hypot(px - (ax + ht * vx), py - (ay + ht * vy))
                    if dist < best_dist:
                        way_hdg = math.atan2(vx, vy)
                        # Prefer carriageways pointing roughly along the corridor
                        diff = math.atan2(math.sin(way_hdg - anchor_hdg), math.cos(way_hdg - anchor_hdg))
                        if abs(diff) < 0.7:
                            best_dist = dist
                            best_hdg = way_hdg
                            if htags.get("name"):
                                best_name = htags["name"]
                            if htags.get("bridge") == "yes":
                                best_bridge = True

            headings.append(best_hdg)
            seg_sample_meta.append((cursor_s + local_s, best_bridge, best_name))

        # Curvature from heading differences, smoothed and tapered at segment ends
        raw_k = [0.0] * steps
        for i in range(1, steps - 1):
            dhdg = math.atan2(math.sin(headings[i + 1] - headings[i - 1]), math.cos(headings[i + 1] - headings[i - 1]))
            raw_k[i] = clamp(dhdg / (2.0 * SAMPLE_SPACING), -0.008, 0.008)

        for i in range(steps):
            lo = max(0, i - 1)
            hi = min(steps - 1, i + 1)
            k_smooth = sum(raw_k[lo : hi + 1]) / (hi - lo + 1)
            edge_taper = min(i / 2.0, (steps - 1 - i) / 2.0, 1.0)
            k_final = round(clamp(k_smooth * edge_taper, -0.008, 0.008), 6)
            s_val, is_bridge, st_name = seg_sample_meta[i]
            samples.append(
                {
                    "s": round(s_val, 2),
                    "k": k_final,
                    "bridge": is_bridge,
                    "street": st_name,
                }
            )

        # Extract OSM buildings along this non-bridge segment
        if not seg["bridge"]:
            seg_buildings: List[dict] = []
            for way in ways.values():
                tags = way.get("tags", {})
                if not tags.get("building"):
                    continue
                nd_refs = way.get("nodes", [])
                coords = [nodes[nid] for nid in nd_refs if nid in nodes]
                if len(coords) < 3:
                    continue
                b_xy = [latlon_to_meters(lt, ln, ref_lat, ref_lon) for lt, ln in coords]
                cx = sum(p[0] for p in b_xy) / len(b_xy)
                cy = sum(p[1] for p in b_xy) / len(b_xy)
                c_s, c_across, c_dist = project_point_onto_polyline(cx, cy, poly_xy, cum_s)
                if c_s < 10.0 or c_s > seg_len - 10.0 or c_dist < 12.0 or c_dist > 62.0:
                    continue
                s_vals = []
                a_vals = []
                for px, py in b_xy:
                    ps, pa, _ = project_point_onto_polyline(px, py, poly_xy, cum_s)
                    s_vals.append(ps)
                    a_vals.append(pa)
                along_span = max(s_vals) - min(s_vals)
                across_span = max(a_vals) - min(a_vals)
                w = round(clamp(along_span, 8.0, 26.0), 2)
                d = round(clamp(across_span, 7.0, 20.0), 2)
                side = 1 if c_across >= 0.0 else -1
                offset = round(max(14.8 + d * 0.5, min(46.0, abs(c_across))), 2)
                floors = parse_floors(tags, city)
                seg_buildings.append(
                    {
                        "s": round(cursor_s + c_s, 2),
                        "side": side,
                        "offset": offset,
                        "w": w,
                        "d": d,
                        "floors": floors,
                        "shops": has_shops(tags),
                        "name": str(tags.get("name", ""))[:48],
                    }
                )

            # Deduplicate overlapping footprints on the same side (keep taller/named building)
            seg_buildings.sort(key=lambda b: (-b["floors"], -(1 if b["name"] else 0), b["s"]))
            kept: List[dict] = []
            for cand in seg_buildings:
                conflict = False
                for ex in kept:
                    if ex["side"] == cand["side"] and abs(ex["s"] - cand["s"]) < (ex["w"] + cand["w"]) * 0.5 + 1.5:
                        conflict = True
                        break
                if not conflict:
                    kept.append(cand)
            kept.sort(key=lambda b: b["s"])
            buildings.extend(kept)

        cursor_s += seg_len

    return {
        "version": 1,
        "city": city,
        "source": "OpenStreetMap contributors (ODbL)",
        "totalLength": round(cursor_s, 2),
        "sampleSpacing": SAMPLE_SPACING,
        "samples": samples,
        "buildings": buildings,
    }


def main() -> None:
    repo_root = Path(__file__).resolve().parent.parent
    out_dir = repo_root / "assets" / "routes"
    out_dir.mkdir(parents=True, exist_ok=True)
    for city, segments in CORRIDORS.items():
        print(f"Fetching OSM corridor for {city}...")
        corridor = build_corridor(city, segments)
        out_path = out_dir / f"{city}_corridor.json"
        out_path.write_text(json.dumps(corridor, separators=(",", ":")), encoding="utf-8")
        print(
            f"  -> {out_path} ({corridor['totalLength']}m, "
            f"{len(corridor['samples'])} samples, {len(corridor['buildings'])} buildings)"
        )


if __name__ == "__main__":
    main()
