#!/usr/bin/env python3
"""
Canonical deterministic SHA-256 digest computation and verification for
Schema v2 city corridor packs (sha256-canonical-json-v1).
"""

from __future__ import annotations

import argparse
import hashlib
import json
import sys
from pathlib import Path
from typing import Any, Dict, List, Tuple

CANONICAL_SECTIONS: Tuple[str, ...] = (
    "schema",
    "city",
    "chapter",
    "source",
    "origin",
    "length",
    "closed",
    "centreline",
    "spans",
    "streets",
    "lanes",
    "crossings",
    "stops",
    "buildings",
    "clamps",
    "metrics",
    "next",
)


def canonical_payload_bytes(pack: Dict[str, Any]) -> bytes:
    """Serialize all non-digest fields into canonical deterministic UTF-8 JSON bytes."""
    if not isinstance(pack, dict):
        raise TypeError("Corridor pack must be a JSON object")

    ordered_pairs: List[List[Any]] = []
    seen = {"digest"}
    for key in CANONICAL_SECTIONS:
        if key in pack:
            ordered_pairs.append([key, pack[key]])
            seen.add(key)

    for extra_key in sorted(k for k in pack.keys() if k not in seen):
        ordered_pairs.append([extra_key, pack[extra_key]])

    payload_text = json.dumps(
        ordered_pairs,
        sort_keys=True,
        separators=(",", ":"),
        ensure_ascii=False,
        allow_nan=False,
    )
    return payload_text.encode("utf-8")


def compute_digest(pack: Dict[str, Any]) -> str:
    """Compute canonical 64-character lowercase SHA-256 hex digest excluding `digest`."""
    return hashlib.sha256(canonical_payload_bytes(pack)).hexdigest()


def verify_digest(pack: Dict[str, Any]) -> Tuple[bool, str, str]:
    """Return (matches, actual_digest, expected_digest)."""
    actual = pack.get("digest") if isinstance(pack.get("digest"), str) else ""
    expected = compute_digest(pack)
    return actual == expected, actual, expected


def main(argv: List[str] | None = None) -> int:
    parser = argparse.ArgumentParser(description="Compute or check canonical SHA-256 digest of a Schema v2 corridor pack.")
    parser.add_argument("pack", type=Path, help="Path to Schema v2 corridor pack JSON file.")
    parser.add_argument("--check", action="store_true", help="Verify embedded `digest` matches computed canonical digest.")
    args = parser.parse_args(argv)

    pack = json.loads(args.pack.read_text(encoding="utf-8"))
    computed = compute_digest(pack)
    if args.check:
        ok, actual, expected = verify_digest(pack)
        if not ok:
            print(f"FAIL {args.pack}: digest mismatch (actual={actual!r}, expected={expected})")
            return 1
        print(f"OK {args.pack}: {expected}")
        return 0

    print(computed)
    return 0


if __name__ == "__main__":
    sys.exit(main())
