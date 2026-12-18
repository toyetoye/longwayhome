#!/usr/bin/env python3
"""PR #20 Commercial Integration Baseline & Canonical ODbL Audit (G18 policy)."""

from __future__ import annotations

import argparse
import hashlib
import json
import re
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent


def sha256_file(path: Path) -> str:
    return hashlib.sha256(path.read_bytes()).hexdigest()


def main() -> int:
    parser = argparse.ArgumentParser(description="Verify v1.0 commercial policy, ODbL notice parity, and flag hygiene.")
    parser.add_argument("--output", type=Path, default=ROOT / "build" / "reports" / "release-policy.json")
    args = parser.parse_args()

    errors: list[str] = []

    root_notice = ROOT / "THIRD_PARTY_NOTICES.md"
    packaged_notice = ROOT / "assets" / "licenses" / "THIRD_PARTY_NOTICES.md"
    if not root_notice.is_file() or not packaged_notice.is_file():
        errors.append("Missing canonical THIRD_PARTY_NOTICES.md or assets/licenses/THIRD_PARTY_NOTICES.md")
    else:
        root_sha = sha256_file(root_notice)
        pkg_sha = sha256_file(packaged_notice)
        if root_sha != pkg_sha:
            errors.append(f"Notice mismatch: root={root_sha[:12]} vs assets/licenses={pkg_sha[:12]}")
        notice_txt = packaged_notice.read_text(encoding="utf-8", errors="replace")
        for token in (
            "© OpenStreetMap contributors",
            "ODbL",
            "Natural Earth",
            "Google Play Billing",
            "assets/routes/",
            "assets/proprietary/",
        ):
            if token not in notice_txt:
                errors.append(f"Canonical THIRD_PARTY_NOTICES.md missing required token: {token}")

    main_activity = (ROOT / "android" / "src" / "main" / "java" / "com" / "sprocky" / "longwayhome" / "MainActivity.java").read_text(
        encoding="utf-8", errors="replace"
    )
    for token in ("© OpenStreetMap contributors", "ODbL", "licenses/THIRD_PARTY_NOTICES.md"):
        if token not in main_activity:
            errors.append(f"Companion MainActivity legal screen missing attribution token: {token}")

    # Physical separation between ODbL routes and proprietary assets.
    routes_dir = ROOT / "assets" / "routes"
    proprietary_dir = ROOT / "assets" / "proprietary"
    if routes_dir.is_dir():
        for p in routes_dir.rglob("*"):
            if p.is_file() and p.name in ("slots.json", "moments.json", "anchors.json"):
                errors.append(f"Proprietary descriptor leaked into ODbL assets/routes/: {p}")
    if proprietary_dir.is_dir():
        for p in proprietary_dir.rglob("*.v2.json"):
            errors.append(f"ODbL corridor pack leaked into assets/proprietary/: {p}")

    # Feature flags must all default false before Wave gates pass, and no sponsor/exhibit flags in v1.0.
    flags_txt = (ROOT / "core" / "src" / "main" / "java" / "com" / "sprocky" / "longwayhome" / "core" / "FlagSet.java").read_text(
        encoding="utf-8", errors="replace"
    )
    if re.search(r"newBuilder\([^)]*\)", flags_txt) and "Boolean.TRUE" in flags_txt:
        errors.append("FlagSet.java must not default any flag to true in defaults()")

    # Manifest privacy: no location permissions.
    manifest_txt = (ROOT / "android" / "src" / "main" / "AndroidManifest.xml").read_text(encoding="utf-8", errors="replace")
    for perm in ("ACCESS_FINE_LOCATION", "ACCESS_COARSE_LOCATION", "ACCESS_BACKGROUND_LOCATION"):
        if perm in manifest_txt:
            errors.append(f"AndroidManifest.xml must not request {perm}")

    # Companion-only BillingClient isolation.
    service_txt = (ROOT / "android" / "src" / "main" / "java" / "com" / "sprocky" / "longwayhome" / "JourneyWallpaperService.java").read_text(
        encoding="utf-8", errors="replace"
    )
    platform_txt = (ROOT / "android" / "src" / "main" / "java" / "com" / "sprocky" / "longwayhome" / "AndroidJourneyPlatform.java").read_text(
        encoding="utf-8", errors="replace"
    )
    if "BillingClient" in service_txt or "BillingClient" in platform_txt:
        errors.append("BillingClient must stay strictly in the companion app, not WallpaperService/AndroidJourneyPlatform")

    # Strip removed live-hourly weather promises.
    for rel in (
        "desktop/src/main/java/com/sprocky/longwayhome/desktop/Tray.java",
        "desktop/build.gradle",
        "docs/RELEASE_CHECKLIST.md",
    ):
        txt = (ROOT / rel).read_text(encoding="utf-8", errors="replace")
        if "live hourly" in txt.lower():
            errors.append(f"Prohibited 'live hourly' weather claim present in {rel}")

    report = {
        "passed": len(errors) == 0,
        "errors": errors,
    }
    args.output.parent.mkdir(parents=True, exist_ok=True)
    args.output.write_text(json.dumps(report, indent=2) + "\n", encoding="utf-8")

    if errors:
        print("FAIL release_policy:\n  - " + "\n  - ".join(errors))
        return 1
    print(f"PASS release_policy: canonical ODbL notices, billing isolation & release policy verified -> {args.output}")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
