#!/usr/bin/env python3
"""Capture the real shared renderer; desktop evidence is not phone profiling."""
import argparse
from concurrent.futures import ThreadPoolExecutor, as_completed
import hashlib
import json
from pathlib import Path
import subprocess
import time

parser = argparse.ArgumentParser()
parser.add_argument('--java', default='java')
parser.add_argument('--video', action='store_true')
args = parser.parse_args()
project = Path(__file__).resolve().parents[1]
previews = project / 'previews' / 'v0.2.0'
evidence = project / 'verification' / 'v0.2.0'
previews.mkdir(parents=True, exist_ok=True)
evidence.mkdir(parents=True, exist_ok=True)

cases = [
    ('tourer-portrait', dict(width=720, height=1280, advance=11, car=0, paused=True)),
    ('compact-refuelling', dict(width=720, height=1280, advance=30, car=1, charging=True, media=True, paused=True)),
    ('trail-bridge-landscape', dict(width=1280, height=720, advance=65, car=2, paused=True)),
    ('trail-night-rain', dict(width=720, height=1280, advance=135, car=2, time=22, weather=2, paused=True)),
    ('depth16-portrait', dict(width=720, height=1280, advance=11, car=0, depth=16, paused=True)),
    ('recovery-and-rotation', dict(width=720, height=1280, advance=44, car=2, paused=True, contextLossCount=3, rotate=True)),
    ('streaming-ten-minutes', dict(width=480, height=854, car=0, paused=True, sweepSeconds=600)),
]
if args.video:
    cases = [
        ('video-tourer', dict(width=540, height=960, advance=5, car=0, frames=300)),
        ('video-compact', dict(width=540, height=960, advance=18, car=1, charging=True, media=True, frames=330)),
        ('video-trail', dict(width=540, height=960, advance=54, car=2, frames=390)),
    ]


def run(case):
    name, settings = case
    settings = dict(settings)
    if args.video:
        settings['frameDir'] = str(project / 'desktop' / 'build' / 'review-video' / name)
    output = previews / (name + '.png')
    settings['capture'] = str(output)
    command = [args.java, '-XX:-UsePerfData', '-cp', str(project / 'desktop' / 'build' / 'install' / 'desktop' / 'lib' / '*')]
    command += ['-Djourney.' + key + '=' + (str(value).lower() if isinstance(value, bool) else str(value)) for key, value in settings.items()]
    command += ['com.sprocky.longwayhome.desktop.OffscreenCapture']
    started = time.monotonic()
    result = subprocess.run(command, cwd=project / 'assets', capture_output=True, text=True)
    log = result.stdout + result.stderr
    (evidence / (name + '.log')).write_text(log)
    if result.returncode:
        raise RuntimeError(name + ': ' + log[-4000:])
    diagnostics = json.loads(next(line.removeprefix('RENDER_DIAGNOSTICS ') for line in log.splitlines() if line.startswith('RENDER_DIAGNOSTICS ')))
    if 'UNSAFE_MESH_BYTES 0' not in log:
        raise RuntimeError(name + ': unsafe mesh memory allocated')
    if name == 'depth16-portrait' and diagnostics['depthBits'] != 16:
        raise RuntimeError('The intended 16-bit fallback was not exercised')
    if name == 'streaming-ten-minutes' and diagnostics['maxLoadedChunks'] > 10:
        raise RuntimeError('Streaming retained an unexpected number of chunks')
    if name == 'recovery-and-rotation':
        from PIL import Image, ImageChops
        before = Image.open(previews / (name + '-before-recovery.png')).convert('RGB')
        after = Image.open(output).convert('RGB')
        if ImageChops.difference(before, after).getbbox() is not None:
            raise RuntimeError('Paused scene changed after rotation/context recovery')
        if log.count('CONTEXT_RECREATED ') != 3 or log.count('RESIZED ') != 2:
            raise RuntimeError('Incomplete context/orientation exercise')
    record = dict(name=name, settings=settings, exitCode=0, diagnostics=diagnostics,
                  elapsedSeconds=round(time.monotonic() - started, 2),
                  sha256=hashlib.sha256(output.read_bytes()).hexdigest(),
                  capture=str(output.relative_to(project)))
    print('PASS ' + name + ' ' + json.dumps(diagnostics), flush=True)
    return record


records = {}
with ThreadPoolExecutor(max_workers=2) as pool:
    futures = {pool.submit(run, case): case[0] for case in cases}
    for future in as_completed(futures):
        record = future.result()
        records[record['name']] = record
ordered = [records[name] for name, _ in cases]
result = dict(version='0.2.0', backend='Mesa desktop OpenGL through surfaceless EGL',
              limitations='Not Android GLES device, lifecycle, thermal, frame-time or battery validation. Elapsed tool time is not a phone benchmark.',
              cases=ordered)
(evidence / ('video-evidence.json' if args.video else 'render-evidence.json')).write_text(json.dumps(result, indent=2) + '\n')
