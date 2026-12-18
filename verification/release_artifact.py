#!/usr/bin/env python3
"""PR #1 Release Artifact & Config Verification (G18 artifact subset)."""

from __future__ import annotations

import argparse
import json
import os
import re
import shutil
import subprocess
import zipfile
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
MAX_APK_BYTES = 40_000_000


def categorize_zip_entry(name: str) -> str:
    if name.endswith(".dex"):
        return "dex"
    if name.startswith("lib/") and name.endswith(".so"):
        return "native_libs"
    if name.startswith("assets/routes/"):
        return "routes"
    if name.startswith("assets/"):
        return "assets_other"
    if name.startswith("res/") or name == "resources.arsc" or name == "AndroidManifest.xml":
        return "resources"
    if name.startswith("META-INF/"):
        return "meta"
    return "other"


def check_static_config() -> tuple[list[str], dict]:
    errors: list[str] = []
    android_gradle = ROOT / "android" / "build.gradle"
    proguard = ROOT / "android" / "proguard-rules.pro"
    billing = ROOT / "android" / "src" / "main" / "java" / "com" / "sprocky" / "longwayhome" / "PlayBillingBridge.java"

    gradle_txt = android_gradle.read_text(encoding="utf-8", errors="replace")
    billing_txt = billing.read_text(encoding="utf-8", errors="replace")

    has_build_config = bool(re.search(r"buildConfig\s+true", gradle_txt))
    has_release_minify = bool(re.search(r"release\s*\{[^}]*minifyEnabled\s+true", gradle_txt, re.S))
    has_release_proguard = bool(re.search(r"release\s*\{[^}]*proguard-rules\.pro", gradle_txt, re.S))
    has_release_preview_false = bool(
        re.search(r"release\s*\{[^}]*buildConfigField\s+['\"]boolean['\"]\s*,\s*['\"]PREVIEW_UNLOCK_ALL['\"]\s*,\s*['\"]false['\"]", gradle_txt, re.S)
    )
    proguard_ok = proguard.is_file() and proguard.stat().st_size > 0
    uses_build_config = "BuildConfig.PREVIEW_UNLOCK_ALL" in billing_txt
    hardcoded_true = bool(re.search(r"PREVIEW_UNLOCK_ALL\s*=\s*true", billing_txt))

    if not has_build_config:
        errors.append("android/build.gradle must enable buildFeatures { buildConfig true }")
    if not has_release_minify:
        errors.append("android/build.gradle release buildType must set minifyEnabled true")
    if not has_release_proguard:
        errors.append("android/build.gradle release buildType must reference proguard-rules.pro")
    if not has_release_preview_false:
        errors.append("android/build.gradle release buildType must set PREVIEW_UNLOCK_ALL = false")
    if not proguard_ok:
        errors.append("android/proguard-rules.pro missing or empty")
    if not uses_build_config or hardcoded_true:
        errors.append("PlayBillingBridge.java must read BuildConfig.PREVIEW_UNLOCK_ALL (not hardcoded true)")

    return errors, {
        "has_build_config": has_build_config,
        "has_release_minify": has_release_minify,
        "has_release_proguard": has_release_proguard,
        "has_release_preview_false": has_release_preview_false,
        "proguard_rules_exists": proguard_ok,
        "billing_uses_build_config": uses_build_config and not hardcoded_true,
    }


def find_apksigner() -> str | None:
    on_path = shutil.which("apksigner")
    if on_path:
        return on_path
    sdk = os.environ.get("ANDROID_HOME") or os.environ.get("ANDROID_SDK_ROOT")
    if sdk:
        bt = Path(sdk) / "build-tools"
        if bt.is_dir():
            for d in sorted(bt.iterdir(), reverse=True):
                cand = d / ("apksigner.bat" if os.name == "nt" else "apksigner")
                if cand.is_file():
                    return str(cand)
    return None


def inspect_apk(apk_path: Path) -> tuple[list[str], dict]:
    errors: list[str] = []
    if not apk_path.is_file():
        return [f"APK file not found: {apk_path}"], {}

    total_bytes = apk_path.stat().st_size
    if total_bytes >= MAX_APK_BYTES:
        errors.append(f"APK size {total_bytes} bytes >= {MAX_APK_BYTES} limit")

    categories: dict[str, dict[str, int]] = {}
    has_sf = False
    has_cert = False
    entry_count = 0

    with zipfile.ZipFile(apk_path, "r") as zf:
        for info in zf.infolist():
            entry_count += 1
            if info.filename.startswith("META-INF/") and info.filename.endswith(".SF"):
                has_sf = True
            if info.filename.startswith("META-INF/") and re.search(r"\.(RSA|DSA|EC)$", info.filename):
                has_cert = True
            cat = categorize_zip_entry(info.filename)
            bucket = categories.setdefault(cat, {"files": 0, "compressed_bytes": 0, "uncompressed_bytes": 0})
            bucket["files"] += 1
            bucket["compressed_bytes"] += info.compress_size
            bucket["uncompressed_bytes"] += info.file_size

    v1_signed = has_sf and has_cert
    apksigner = find_apksigner()
    apksigner_verified = None
    if apksigner:
        res = subprocess.run([apksigner, "verify", str(apk_path)], capture_output=True, text=True)
        apksigner_verified = res.returncode == 0
        if not apksigner_verified:
            errors.append(f"apksigner verify failed: {res.stderr.strip() or res.stdout.strip()}")
    elif not v1_signed:
        errors.append("APK lacks v1 signature files (META-INF/*.SF + *.RSA/*.DSA/*.EC) and apksigner is unavailable")

    return errors, {
        "apk_path": str(apk_path),
        "apk_bytes": total_bytes,
        "max_apk_bytes": MAX_APK_BYTES,
        "entry_count": entry_count,
        "v1_signature_present": v1_signed,
        "apksigner_verified": apksigner_verified,
        "categories": categories,
    }


def main() -> int:
    parser = argparse.ArgumentParser(description="Verify release artifact config and APK constraints.")
    parser.add_argument("--static-only", action="store_true", help="Only run static Gradle/proguard/Billing config checks")
    parser.add_argument("--apk", type=Path, help="Path to signed release APK to inspect")
    parser.add_argument("--output", type=Path, default=ROOT / "build" / "reports" / "release-artifact.json")
    args = parser.parse_args()

    if not args.static_only and args.apk is None:
        parser.error("Provide --static-only or --apk <path>")

    static_errors, static_report = check_static_config()
    apk_errors: list[str] = []
    apk_report: dict = {}

    if args.apk is not None:
        apk_errors, apk_report = inspect_apk(args.apk)

    all_errors = static_errors + apk_errors
    report = {
        "passed": len(all_errors) == 0,
        "mode": "static-only" if args.apk is None else "apk+static",
        "static_config": static_report,
        "apk": apk_report,
        "errors": all_errors,
    }
    args.output.parent.mkdir(parents=True, exist_ok=True)
    args.output.write_text(json.dumps(report, indent=2) + "\n", encoding="utf-8")

    if all_errors:
        print("FAIL release_artifact:\n  - " + "\n  - ".join(all_errors))
        return 1
    print(f"PASS release_artifact ({report['mode']}): output={args.output}")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
