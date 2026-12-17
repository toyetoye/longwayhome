#!/usr/bin/env python3
"""Capture the current shared renderer from explicit source-generated scenes.

Input is a JSON list of {name, settings, videoSeconds?} cases. Settings become
journey.* system properties. The offscreen harness advances at 1/30 s per frame;
this encodes continuous simulation time, not a measurement of phone frame rate.
"""
import argparse
import hashlib
import json
import re
import subprocess
import time
from pathlib import Path
from PIL import Image, ImageChops

TOOL = Path(__file__).resolve().parent
parser = argparse.ArgumentParser(description=__doc__)
parser.add_argument('--project', type=Path, default=TOOL.parent/'world-update/LongWayHome-0.3.0')
parser.add_argument('--cases', type=Path, required=True)
parser.add_argument('--java', type=Path, default=TOOL/'jdk21/bin/java')
parser.add_argument('--only', action='append', default=[])
parser.add_argument('--output-dir', type=Path)
parser.add_argument('--evidence-dir', type=Path)
args = parser.parse_args()
project = args.project.resolve()
previews = args.output_dir.resolve() if args.output_dir else project/'previews/v0.3.0'
evidence = args.evidence_dir.resolve() if args.evidence_dir else project/'verification/v0.3.0/render'
frames_root = project/'desktop/build/review-video-v0.3.0'
lib = project/'desktop/build/install/desktop/lib'
if not lib.is_dir() or not list(lib.glob('desktop-*.jar')):
    raise SystemExit('Run :desktop:installDist for this project before rendering')
previews.mkdir(parents=True, exist_ok=True)
evidence.mkdir(parents=True, exist_ok=True)

def digest(path):
    return hashlib.sha256(path.read_bytes()).hexdigest()

def artifact_path(path):
    return str(path.relative_to(project)) if path.is_relative_to(project) else str(path)

def hashes():
    files = [project/'build.gradle', project/'core/build.gradle', project/'desktop/build.gradle']
    for directory in ('core/src/main/java', 'desktop/src/main/java', 'assets'):
        files.extend(p for p in (project/directory).rglob('*') if p.is_file()
                     and not (directory == 'assets' and p.relative_to(project/directory).parts[0] == '.lwjgl'))
    files.extend(lib.glob('*.jar'))
    return {str(p.relative_to(project)): digest(p) for p in sorted(files)}

source_hashes = hashes()
raw_cases = json.loads(args.cases.read_text())
if not isinstance(raw_cases, list):
    raise SystemExit('Case file must contain a JSON list')
if args.only:
    raw_cases = [item for item in raw_cases if item['name'] in args.only]
if not raw_cases:
    raise SystemExit('No render cases selected')
records = []
for case in raw_cases:
    name = case['name']
    if not re.fullmatch(r'[a-z0-9][a-z0-9-]*', name):
        raise SystemExit('Case name must be a safe lowercase filename')
    settings = dict(case['settings'])
    width, height = int(settings['width']), int(settings['height'])
    seconds = float(case.get('videoSeconds', 0))
    checkpoint = settings.get('checkpoint')
    checkpoint_hash = None
    if checkpoint:
        checkpoint = Path(checkpoint)
        if not checkpoint.is_absolute():
            checkpoint = (project/checkpoint).resolve()
        if not checkpoint.is_file():
            raise SystemExit('Missing checkpoint: '+str(checkpoint))
        checkpoint_hash = digest(checkpoint)
        settings['checkpoint'] = str(checkpoint)
    output = previews/(name+'.png')
    settings['capture'] = str(output)
    if seconds:
        if seconds < 1 or not (seconds*30).is_integer():
            raise SystemExit('Video duration must yield a positive integral count at 30 fps')
        if settings.get('paused'):
            raise SystemExit('Continuous scene video must advance simulation')
        frame_dir = frames_root/name
        if frame_dir.exists() and any(frame_dir.iterdir()):
            raise SystemExit('Preserving existing frames; select a new case name or explicitly remove old frames: '+str(frame_dir))
        settings['frames'] = int(seconds*30)
        settings['frameDir'] = str(frame_dir)
    command = [str(args.java), '-XX:-UsePerfData',
               '-Dorg.lwjgl.system.SharedLibraryExtractPath='+str(project/'desktop/build/native-cache'),
               '-cp', str(lib/'*')]
    command += ['-Djourney.'+key+'='+(str(value).lower() if isinstance(value, bool) else str(value))
                for key, value in settings.items()]
    command += ['com.sprocky.longwayhome.desktop.OffscreenCapture']
    print('RENDER '+name+' '+str(width)+'x'+str(height), flush=True)
    started = time.monotonic()
    result = subprocess.run(command, cwd=project/'assets', capture_output=True, text=True)
    log = result.stdout+result.stderr
    log_file = evidence/(name+'.log')
    log_file.write_text(log)
    if result.returncode:
        raise RuntimeError(name+' failed; see '+str(log_file)+'\n'+log[-3000:])
    if 'FINAL_GL_NO_ERROR' not in log or 'UNSAFE_MESH_BYTES 0' not in log:
        raise RuntimeError(name+': GL or managed-mesh verification was incomplete')
    diagnostics = json.loads(next(line.removeprefix('RENDER_DIAGNOSTICS ')
                            for line in log.splitlines() if line.startswith('RENDER_DIAGNOSTICS ')))
    with Image.open(output) as image:
        if image.size != (width, height):
            raise RuntimeError(name+': unexpected output dimensions')
        extrema = image.convert('RGB').getextrema()
        if not any(high > low for low, high in extrema):
            raise RuntimeError(name+': uniform render')
    recovery = None
    cycles = int(settings.get('transitionCycles', 1 if settings.get('rotate') else 0))
    context_count = int(settings.get('contextLossCount', 1 if settings.get('contextLoss') else 0))
    if cycles or context_count:
        if log.count('CONTEXT_RECREATED ') != context_count or log.count('SURFACE_TRANSITION ') != cycles*2:
            raise RuntimeError(name+': incomplete surface/context exercise')
        recovery = {'surfaceRoundTrips':cycles, 'contextRecreations':context_count,
                    'glErrors':0, 'pausedPixelsIdentical':None}
        if settings.get('paused') and not settings.get('sweepSeconds'):
            before = Image.open(previews/(name+'-before-recovery.png')).convert('RGB')
            after = Image.open(output).convert('RGB')
            same = ImageChops.difference(before, after).getbbox() is None
            before.close()
            after.close()
            if not same:
                raise RuntimeError(name+': paused pixels changed after recovery')
            recovery['pausedPixelsIdentical'] = True
    record = {'name':name,'settings':settings,'exitCode':0,'diagnostics':diagnostics,
              'capture':artifact_path(output),'captureSha256':digest(output),
              'checkpointSha256':checkpoint_hash,'recovery':recovery,
              'renderToolWallSeconds':round(time.monotonic()-started,2)}
    if seconds:
        frames = sorted(frame_dir.glob('frame-*.png'))
        if len(frames) != int(seconds*30):
            raise RuntimeError(name+': missing or excess continuous frames')
        video = previews/(name+'.mp4')
        subprocess.run(['ffmpeg','-y','-hide_banner','-loglevel','error','-framerate','30',
                        '-i',str(frame_dir/'frame-%05d.png'),'-frames:v',str(len(frames)),
                        '-c:v','libx264','-preset','medium','-crf','20','-pix_fmt','yuv420p',
                        '-an','-movflags','+faststart',str(video)],check=True)
        probe = json.loads(subprocess.check_output(['ffprobe','-v','error','-count_frames',
                            '-select_streams','v:0','-show_entries',
                            'stream=width,height,codec_name,pix_fmt,r_frame_rate,nb_read_frames,duration',
                            '-of','json',str(video)],text=True))['streams'][0]
        if (int(probe['width']),int(probe['height'])) != (width,height) or int(probe['nb_read_frames']) != len(frames):
            raise RuntimeError(name+': encoded frame count or dimensions changed')
        if probe['r_frame_rate'] != '30/1' or abs(float(probe['duration'])-seconds)>0.04:
            raise RuntimeError(name+': encoded video timing changed')
        record['video'] = {'path':artifact_path(video),'sha256':digest(video),
                           'continuousSimulationSeconds':seconds,'editedCuts':0,
                           'frames':len(frames),'encoding':probe}
    if hashes() != source_hashes:
        raise RuntimeError('Renderer inputs changed during capture; rerun from a stable source')
    (evidence/(name+'-evidence.json')).write_text(json.dumps(record,indent=2)+'\n')
    records.append(record)
    print('PASS '+name,flush=True)
report = {'version':'0.3.0','backend':'Mesa desktop OpenGL through surfaceless EGL',
          'scope':'Actual shared renderer, fixed simulation timestep 1/30 second. Not Android instrumentation, physical phone FPS, power, thermal, host or lifecycle validation.',
          'sourceAndRuntimeSha256':source_hashes,'runnerSha256':digest(Path(__file__).resolve()),
          'cases':records}
(evidence/'render-evidence.json').write_text(json.dumps(report,indent=2)+'\n')
print('RENDER_REVIEW_OK '+str(evidence/'render-evidence.json'),flush=True)
