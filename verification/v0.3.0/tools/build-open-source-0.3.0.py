#!/usr/bin/env python3
"""Compile/package this project with independently distributed open-source tools.

No Android SDK package is installed, no SDK acceptance is written, and no key is
read by this script. It creates an UNSIGNED APK only when --package is supplied.
"""
import argparse
import hashlib
import json
import os
from pathlib import Path
import re
import shutil
import struct
import subprocess
import xml.etree.ElementTree as ET
import zipfile

TOOL = Path(__file__).resolve().parent
parser = argparse.ArgumentParser()
parser.add_argument('--project', type=Path, default=TOOL.parent/'world-update/LongWayHome-0.3.0')
parser.add_argument('--package', action='store_true')
parser.add_argument('--skip-tests', action='store_true')
args = parser.parse_args()
PROJECT = args.project.resolve()
INPUTS = TOOL/'android-inputs'
AOSP = TOOL/'aosp-research'
JAVA = str(TOOL/'jdk21/bin/java')
JAVAC = str(TOOL/'jdk21/bin/javac')
AAPT = str(AOSP/'aapt2')
FRAMEWORK = AOSP/'android-all-16.jar'
ANDROID = 'http://schemas.android.com/apk/res/android'
ET.register_namespace('android', ANDROID)
ET.register_namespace('tools', 'http://schemas.android.com/tools')

def run(command):
    # Only fixed public tool paths and source filenames are used; no credentials.
    result = subprocess.run([str(v) for v in command])
    if result.returncode:
        raise SystemExit('Build command failed ('+str(result.returncode)+'): '+str(command[0]))
    return result

def digest(path):
    return hashlib.sha256(path.read_bytes()).hexdigest()

input_files = [PROJECT/'build.gradle', PROJECT/'core/build.gradle', PROJECT/'android/build.gradle',
               PROJECT/'android/src/main/AndroidManifest.xml']
input_files.extend((PROJECT/'verification').rglob('*.java'))
for directory in ('core/src/main/java', 'android/src/main/java', 'android/src/test/java',
                  'android/src/main/res', 'assets'):
    input_files.extend(p for p in (PROJECT/directory).rglob('*') if p.is_file()
                       and not (directory == 'assets' and p.relative_to(PROJECT/directory).parts[0] == '.lwjgl'))
input_hashes = {str(p.relative_to(PROJECT)):digest(p) for p in sorted(input_files)}
gradle = (PROJECT/'android/build.gradle').read_text()
app_id = re.search(r'applicationId\s+[\'"]([^\'"]+)', gradle).group(1)
version_code = int(re.search(r'versionCode\s+(\d+)', gradle).group(1))
version_name = re.search(r'versionName\s+[\'"]([^\'"]+)', gradle).group(1)
if version_name != '0.3.0' or version_code != 6:
    raise SystemExit('This build expects the frozen 0.3.0 / code 6 project')
OUT = TOOL/('manual-build-'+version_name)
if OUT.exists(): shutil.rmtree(OUT)
OUT.mkdir()
minimum = int(re.search(r'minSdk\s+(\d+)', gradle).group(1))
target = int(re.search(r'targetSdk\s+(\d+)', gradle).group(1))
dependencies = json.loads((INPUTS/'dependencies.json').read_text())
library_manifests, resource_dirs, packages, program_jars, natives, aar_assets = [], [], set(), [], [], []
for dep in dependencies:
    artifact = Path(dep['file'])
    if dep['coordinate'].startswith('com.sprocky.longwayhome:core:'):
        continue  # Compile the current sources; never reuse a stale project JAR.
    if dep['configuration'] == 'natives':
        natives.append((dep['classifier'].removeprefix('natives-'), artifact))
        continue
    if dep['type'] == 'jar':
        program_jars.append(artifact)
        continue
    directory = OUT/'libraries'/artifact.stem
    directory.mkdir(parents=True)
    with zipfile.ZipFile(artifact) as archive:
        for name in archive.namelist():
            if not (directory/name).resolve().is_relative_to(directory.resolve()):
                raise ValueError('Unsafe dependency archive path')
        archive.extractall(directory)
    manifest = directory/'AndroidManifest.xml'
    if manifest.exists():
        library_manifests.append(manifest)
        package = ET.parse(manifest).getroot().get('package')
        if package: packages.add(package)
    if (directory/'classes.jar').exists(): program_jars.append(directory/'classes.jar')
    if (directory/'libs').exists(): program_jars.extend(sorted((directory/'libs').glob('*.jar')))
    if (directory/'res').exists() and any((directory/'res').rglob('*.*')):
        resource_dirs.append((artifact.stem, directory/'res'))
    if (directory/'assets').exists(): aar_assets.append(directory/'assets')

# Build settings ordinarily inserted by AGP are applied to a temporary manifest.
manifest = ET.parse(PROJECT/'android/src/main/AndroidManifest.xml')
root = manifest.getroot()
root.set('package', app_id)
root.set('{'+ANDROID+'}versionCode', str(version_code))
root.set('{'+ANDROID+'}versionName', version_name)
sdk = root.find('uses-sdk')
if sdk is not None: root.remove(sdk)
application = root.find('application')
application.set('{'+ANDROID+'}debuggable', 'true')
application.set('{'+ANDROID+'}extractNativeLibs', 'false')
prepared_manifest = OUT/'main-manifest.xml'
manifest.write(prepared_manifest, encoding='utf-8', xml_declaration=True)
tool_classpath = (INPUTS/'tool-classpath.txt').read_text()
helpers = OUT/'helpers'
helpers.mkdir()
run([JAVAC, '-source', '17', '-target', '17', '-cp', tool_classpath,
     '-d', helpers, TOOL/'MergeManifest.java', TOOL/'MakeMockableFramework.java'])
merged_manifest = OUT/'AndroidManifest.xml'
run([JAVA, '-cp', str(helpers)+os.pathsep+tool_classpath, 'MergeManifest',
     prepared_manifest, merged_manifest, app_id, str(minimum), str(target), *library_manifests])

resources = []
for name, directory in reversed(resource_dirs):
    output = OUT/(name+'-res.zip')
    run([AAPT, 'compile', '--dir', directory, '-o', output])
    resources.append(output)
app_resources = OUT/'app-res.zip'
run([AAPT, 'compile', '--dir', PROJECT/'android/src/main/res', '-o', app_resources])
resources.append(app_resources)
generated = OUT/'generated'
generated.mkdir()
resource_apk = OUT/'resources.apk'
link = [AAPT, 'link', '-o', resource_apk, '--manifest', merged_manifest,
        '-I', FRAMEWORK, '--java', generated, '--custom-package', app_id,
        '--extra-packages', ':'.join(sorted(packages)), '--auto-add-overlay',
        '--min-sdk-version', str(minimum), '--target-sdk-version', str(target),
        '--version-code', str(version_code), '--version-name', version_name,
        '--compile-sdk-version-code', str(target), '--compile-sdk-version-name', '16',
        '--output-text-symbols', OUT/'R.txt']
for resource in resources: link.extend(['-R', resource])
run(link)

classes, test_classes = OUT/'classes', OUT/'test-classes'
classes.mkdir()
test_classes.mkdir()
classpath = os.pathsep.join(str(p) for p in [FRAMEWORK, *program_jars])
sources = sorted((PROJECT/'core/src/main/java').rglob('*.java'))
sources += sorted((PROJECT/'android/src/main/java').rglob('*.java'))
sources += sorted(generated.rglob('*.java'))
argfile = OUT/'main-sources.txt'
argfile.write_text('\n'.join('"'+str(p)+'"' for p in sources)+'\n')
run([JAVAC, '-source', '17', '-target', '17', '-encoding', 'UTF-8',
     '-cp', classpath, '-d', classes, '@'+str(argfile)])
mockable = AOSP/'android-all-16-mockable-tests.jar'
if not mockable.exists():
    run([JAVA, '-Xmx2048m', '-cp', str(helpers)+os.pathsep+tool_classpath,
         'MakeMockableFramework', FRAMEWORK, mockable])
test_classpath = os.pathsep.join(str(p) for p in [test_classes, classes, mockable, *program_jars])
(OUT/'android-classpath.txt').write_text(test_classpath)
test_sources = sorted((PROJECT/'android/src/test/java').rglob('*.java'))
if test_sources:
    run([JAVAC, '-source', '17', '-target', '17', '-encoding', 'UTF-8',
         '-cp', str(classes)+os.pathsep+classpath, '-d', test_classes, *test_sources])
if not args.skip_tests:
    for name in ('WallpaperStartupVerification', 'WallpaperResumeVerification', 'WallpaperDiagnosticsVerification'):
        if (test_classes/('com/sprocky/longwayhome/'+name+'.class')).exists():
            run([JAVA, '-cp', test_classpath, 'com.sprocky.longwayhome.'+name])
print('ANDROID_COMPILE_AND_TESTS_OK', flush=True)
if not args.package:
    raise SystemExit(0)

compiled_jar = OUT/'application-classes.jar'
with zipfile.ZipFile(compiled_jar, 'w', compression=zipfile.ZIP_DEFLATED) as archive:
    for file in sorted(classes.rglob('*.class')):
        archive.write(file, file.relative_to(classes).as_posix())
dex = OUT/'dex'
dex.mkdir()
run([JAVA, '-Xmx2048m', '-cp', AOSP/'r8.jar', 'com.android.tools.r8.D8',
     '--debug', '--min-api', str(minimum), '--lib', FRAMEWORK,
     '--lib', '/usr/lib/jvm/java-21-openjdk-amd64',
     '--output', dex, compiled_jar, *program_jars])

entries = {}
with zipfile.ZipFile(resource_apk) as archive:
    for info in archive.infolist():
        if not info.is_dir(): entries[info.filename] = (archive.read(info), info.compress_type)
for file in sorted(dex.glob('*.dex')): entries[file.name] = (file.read_bytes(), zipfile.ZIP_DEFLATED)
for base in [*aar_assets, PROJECT/'assets']:
    for file in sorted(base.rglob('*')):
        if file.is_file() and file.relative_to(base).parts[0] != '.lwjgl':
            entries['assets/'+file.relative_to(base).as_posix()] = (file.read_bytes(), zipfile.ZIP_DEFLATED)
for abi, archive_path in natives:
    with zipfile.ZipFile(archive_path) as archive:
        for info in archive.infolist():
            if info.filename.endswith('.so'):
                entries['lib/'+abi+'/'+Path(info.filename).name] = (archive.read(info), zipfile.ZIP_STORED)

# Preserve runtime Java resources (particularly coroutine service descriptors).
# Duplicate notices are retained with artifact provenance; no signing metadata is copied.
for index, archive_path in enumerate(program_jars):
    with zipfile.ZipFile(archive_path) as archive:
        for info in archive.infolist():
            name = info.filename
            upper = name.upper()
            if info.is_dir() or name.endswith('.class') or name.startswith('META-INF/versions/'):
                continue
            if upper in ('META-INF/MANIFEST.MF', 'META-INF/INDEX.LIST', 'META-INF/DEPENDENCIES'):
                continue
            if upper.startswith('META-INF/') and upper.endswith(('.SF', '.RSA', '.DSA', '.EC')):
                continue
            data = archive.read(info)
            if name in entries:
                if entries[name][0] == data: continue
                if name.startswith('META-INF/services/'):
                    lines = sorted(set(entries[name][0].decode().splitlines()+data.decode().splitlines()))
                    data = ('\n'.join(lines)+'\n').encode()
                elif name.endswith('.pro'):
                    data = entries[name][0]+b'\n'+data
                elif any(x in upper for x in ('LICENSE', 'NOTICE', 'COPYING')):
                    name = 'META-INF/dependency-notices/'+str(index)+'-'+Path(name).name
                else:
                    raise ValueError('Conflicting Java resource: '+name)
            entries[name] = (data, zipfile.ZIP_DEFLATED)

output = OUT/('LongWayHome-'+version_name+'-unsigned.apk')
with zipfile.ZipFile(output, 'w', allowZip64=False) as archive:
    for name in sorted(entries):
        data, compression = entries[name]
        info = zipfile.ZipInfo(name, date_time=(2026, 1, 1, 0, 0, 0))
        info.compress_type = compression
        info.external_attr = 0o100644 << 16
        if compression == zipfile.ZIP_STORED:
            alignment = 16384 if name.startswith('lib/') and name.endswith('.so') else 4
            padding = (-(archive.fp.tell()+30+len(name.encode('utf-8')))) % alignment
            while padding and padding < 6: padding += alignment
            if padding: info.extra = struct.pack('<HHH', 0xD935, padding-4, alignment)+bytes(padding-6)
        archive.writestr(info, data)

aligned = []
with output.open('rb') as raw, zipfile.ZipFile(output) as archive:
    for info in archive.infolist():
        if info.compress_type != zipfile.ZIP_STORED: continue
        raw.seek(info.header_offset)
        header = raw.read(30)
        name_size, extra_size = struct.unpack_from('<HH', header, 26)
        offset = info.header_offset+30+name_size+extra_size
        alignment = 16384 if info.filename.startswith('lib/') and info.filename.endswith('.so') else 4
        if offset % alignment: raise ValueError('Misaligned APK entry '+info.filename)
        aligned.append({'entry':info.filename,'offset':offset,'alignment':alignment})
report = {'package':app_id,'version_name':version_name,'version_code':version_code,
          'unsigned_apk':str(output),'bytes':output.stat().st_size,'sha256':digest(output),
          'alignment':aligned,'framework_sha256':digest(FRAMEWORK),
          'compiled_classes_sha256':digest(compiled_jar),
          'build_script_sha256':digest(Path(__file__).resolve()),
          'source_sha256':input_hashes,
          'generated_asset_exclusions':['.lwjgl/**'],
          'dependencies':[dict(d,sha256=digest(Path(d['file']))) for d in dependencies
                          if not d['coordinate'].startswith('com.sprocky.longwayhome:core:')],
          'build_tool_artifacts':json.loads((AOSP/'artifacts.json').read_text()),
          'test_framework':{'kind':'API-only local JVM fixture; methods throw and static initialization is empty',
                            'sha256':digest(mockable),'generator_sha256':digest(TOOL/'MakeMockableFramework.java'),
                            'packaged':False}}
for name, expected in input_hashes.items():
    if digest(PROJECT/name) != expected: raise ValueError('Source changed during build: '+name)
(OUT/'build-evidence.json').write_text(json.dumps(report,indent=2)+'\n')
print(json.dumps({k:v for k,v in report.items() if k in ('package','version_name','version_code','unsigned_apk','bytes','sha256')},indent=2),flush=True)
