#!/usr/bin/env python3
"""PR #1 Local Source Audit: resolves unread Round 2-3 seams and records evidence."""

from __future__ import annotations

import json
import os
import re
import subprocess
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
OUT_DIR = ROOT / "build" / "reports" / "source-audit"


def run_git(args: list[str]) -> str:
    res = subprocess.run(
        ["git", *args],
        cwd=ROOT,
        capture_output=True,
        text=True,
        encoding="utf-8",
        errors="replace",
        check=True,
    )
    return res.stdout.strip()


def grep_lines(path: Path, pattern: str) -> list[str]:
    regex = re.compile(pattern)
    matches: list[str] = []
    for idx, line in enumerate(path.read_text(encoding="utf-8", errors="replace").splitlines(), start=1):
        if regex.search(line):
            matches.append(f"{idx}: {line.rstrip()}")
    return matches


def read_slice(path: Path, start: int, end: int) -> list[str]:
    lines = path.read_text(encoding="utf-8", errors="replace").splitlines()
    start_idx = max(1, start)
    end_idx = min(len(lines), end)
    return [f"{i}: {lines[i - 1].rstrip()}" for i in range(start_idx, end_idx + 1)]


def inspect_gradle_libgdx() -> dict:
    gradle_home = Path(os.environ.get("GRADLE_USER_HOME", Path.home() / ".gradle"))
    files_root = gradle_home / "caches" / "modules-2" / "files-2.1" / "com.badlogicgames.gdx" / "gdx-backend-android" / "1.14.2"
    found: list[str] = []
    if files_root.is_dir():
        for p in sorted(files_root.rglob("*.jar")):
            found.append(str(p))
    return {
        "cache_root": str(files_root),
        "cache_exists": files_root.is_dir(),
        "jars_found": found,
        "status": "VERIFIED_LOCAL_CACHE" if found else "NOT_CACHED_LOCALLY_NO_ANDROID_SDK_REQUIRES_CI",
    }


def main() -> int:
    OUT_DIR.mkdir(parents=True, exist_ok=True)

    head_sha = run_git(["rev-parse", "HEAD"])
    branch = run_git(["rev-parse", "--abbrev-ref", "HEAD"])
    status_short = run_git(["status", "--short"])

    (OUT_DIR / "revision.txt").write_text(
        f"head_sha={head_sha}\nbranch={branch}\nstatus:\n{status_short}\n",
        encoding="utf-8",
    )

    journey_app = ROOT / "core" / "src" / "main" / "java" / "com" / "sprocky" / "longwayhome" / "core" / "JourneyApplication.java"
    app_lines = grep_lines(
        journey_app,
        r"\b(CARLOT|MATCH|EVENT_HOSTS|eventPlots|FORCED_EVENT|eventTurn|eventKind|eventLife|hawkerAt|hawkersSelling|hawkerSaleFrames|frameDelta)\b",
    )
    app_sections = (
        ["=== Matching Hooks in JourneyApplication.java ==="]
        + app_lines
        + ["", "=== Event Selector & Render Delta Cap Excerpts ==="]
        + read_slice(journey_app, 6085, 6116)
        + ["---"]
        + read_slice(journey_app, 6463, 6505)
        + ["---"]
        + read_slice(journey_app, 8290, 8395)
        + ["---"]
        + read_slice(journey_app, 9228, 9282)
    )
    (OUT_DIR / "journey-events.txt").write_text("\n".join(app_sections) + "\n", encoding="utf-8")

    journey_sim = ROOT / "core" / "src" / "main" / "java" / "com" / "sprocky" / "longwayhome" / "core" / "JourneySimulation.java"
    sim_lines = grep_lines(
        journey_sim,
        r"\b(fares|fareStop|nextFareSpot|kerbDwell|KERB_APPROACH|REFUELLING|charging|following|advance)\b",
    )
    sim_sections = (
        ["=== Matching Hooks in JourneySimulation.java ==="]
        + sim_lines
        + ["", "=== Fares, Following, Charging & Advance Excerpts ==="]
        + read_slice(journey_sim, 330, 440)
        + ["---"]
        + read_slice(journey_sim, 750, 870)
    )
    (OUT_DIR / "hero-stops.txt").write_text("\n".join(sim_sections) + "\n", encoding="utf-8")

    svc = ROOT / "android" / "src" / "main" / "java" / "com" / "sprocky" / "longwayhome" / "JourneyWallpaperService.java"
    lw = ROOT / "android" / "src" / "main" / "java" / "com" / "sprocky" / "longwayhome" / "JourneyLiveWallpaper.java"
    host = ROOT / "core" / "src" / "main" / "java" / "com" / "sprocky" / "longwayhome" / "core" / "CityHost.java"
    libgdx_info = inspect_gradle_libgdx()

    dispatch_sections = (
        ["=== JourneyWallpaperService.java hooks ==="]
        + grep_lines(svc, r"ObservedJourney|requestFrameIfReady|onSurfaceDestroyed|onVisibilityChanged|onOffsetsChanged|onCommand")
        + ["", "=== JourneyLiveWallpaper.java hooks ==="]
        + grep_lines(lw, r"onResume|onPause|resumeInputAndSurface|Gdx\.")
        + ["", "=== CityHost.java hooks ==="]
        + grep_lines(host, r"implements|change\(|open\(")
        + ["", "=== libGDX 1.14.2 gdx-backend-android local cache status ===", json.dumps(libgdx_info, indent=2)]
    )
    (OUT_DIR / "wallpaper-dispatch.txt").write_text("\n".join(dispatch_sections) + "\n", encoding="utf-8")

    gradle_files = [
        ROOT / "build.gradle",
        ROOT / "settings.gradle",
        ROOT / "core" / "build.gradle",
        ROOT / "android" / "build.gradle",
        ROOT / "desktop" / "build.gradle",
    ]
    task_lines: list[str] = []
    for gf in gradle_files:
        task_lines.append(f"=== {gf.relative_to(ROOT)} ===")
        task_lines.extend(grep_lines(gf, r"tasks\.register|tasks\.named|include\s"))
    (OUT_DIR / "gradle-tasks.txt").write_text("\n".join(task_lines) + "\n", encoding="utf-8")

    # Parse exact frameDelta cap from JourneyApplication.java for machine-readable reporting
    ja_text = journey_app.read_text(encoding="utf-8", errors="replace")
    m_android_dt = re.search(r"Math\.min\(\(float\)\(now - this\.lastAndroidFrameNanos\) \* 1\.0E-9F,\s*([0-9.]+F?)\)", ja_text)
    m_desktop_dt = re.search(r"Math\.min\(Gdx\.graphics\.getDeltaTime\(\),\s*([0-9.]+F?)\)", ja_text)

    summary = {
        "head_sha": head_sha,
        "branch": branch,
        "journey_application_line_count": len(ja_text.splitlines()),
        "journey_events_matches": len(app_lines),
        "journey_simulation_stop_matches": len(sim_lines),
        "frame_delta_caps": {
            "android_cap": m_android_dt.group(1) if m_android_dt else "UNKNOWN",
            "desktop_cap": m_desktop_dt.group(1) if m_desktop_dt else "UNKNOWN",
        },
        "libgdx_android_backend": libgdx_info,
        "reports": [
            "revision.txt",
            "journey-events.txt",
            "hero-stops.txt",
            "wallpaper-dispatch.txt",
            "gradle-tasks.txt",
        ],
    }
    (OUT_DIR / "summary.json").write_text(json.dumps(summary, indent=2) + "\n", encoding="utf-8")
    print(f"PASS source_audit: HEAD={head_sha[:12]} matches(app={len(app_lines)}, sim={len(sim_lines)}) libgdx_cache={libgdx_info['status']}")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
