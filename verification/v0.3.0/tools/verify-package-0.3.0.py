#!/usr/bin/env python3
"""Read-only verification of the signed 0.3.0 APK; never reads signing keys."""
import argparse
import hashlib
import json
import shutil
import struct
import subprocess
import zipfile
from pathlib import Path

TOOL=Path(__file__).resolve().parent
parser=argparse.ArgumentParser()
parser.add_argument('apk',type=Path)
parser.add_argument('--sha256',required=True)
parser.add_argument('--project',type=Path,default=TOOL.parent/'world-update/LongWayHome-0.3.0')
args=parser.parse_args()
project=args.project.resolve()
apk=args.apk.resolve()
build=TOOL/'manual-build-0.3.0'
out=project/'verification/v0.3.0/android-package'
cert='376a6233f63be56bff32ad553fed1c9539a971af018aa34872ac0313ece3de97'

def digest(p): return hashlib.sha256(p.read_bytes()).hexdigest()
def require(condition,message):
    if not condition: raise AssertionError(message)

def command_output(command,path):
    result=subprocess.run([str(v) for v in command],capture_output=True,text=True)
    text=result.stdout+result.stderr
    path.write_text(text)
    require(result.returncode==0,'Command failed; see '+str(path))
    return text

require(digest(apk)==args.sha256,'Signed APK hash differs from parent handoff')
report=json.loads((build/'build-evidence.json').read_text())
require(report['version_name']=='0.3.0' and report['version_code']==6,'Wrong frozen build version')
unsigned=Path(report['unsigned_apk'])
require(digest(unsigned)==report['sha256'],'Unsigned APK changed after build')
for name,expected in report['source_sha256'].items():
    require(digest(project/name)==expected,'Source changed after build: '+name)
out.mkdir(parents=True,exist_ok=True)
signature=command_output([TOOL/'jdk21/bin/java','-cp',str(TOOL/'signed-check-0.2.2-classes')+':'+str(TOOL/'aosp-research/apksig-9.5.3.jar'),
              'VerifySignedApk022',apk,cert],out/'signature-check.txt')
aapt=TOOL/'aosp-research/aapt2'
badging=command_output([aapt,'dump','badging',apk],out/'package-badging.txt')
require("name='com.sprocky.longwayhome' versionCode='6' versionName='0.3.0'" in badging,'Package or version differs')
require("minSdkVersion:'26'" in badging and "targetSdkVersion:'36'" in badging,'Android API metadata differs')
manifest=command_output([aapt,'dump','xmltree',apk,'--file','AndroidManifest.xml'],out/'compiled-manifest.txt')
wallpaper=command_output([aapt,'dump','xmltree',apk,'--file','res/xml/wallpaper.xml'],out/'compiled-wallpaper.txt')

alignment=[]
native=[]
dex_classes=[]

def classes_in_dex(data):
    string_count,string_offset=struct.unpack_from('<II',data,56)
    type_count,type_offset=struct.unpack_from('<II',data,64)
    class_count,class_offset=struct.unpack_from('<II',data,96)
    def string(index):
        require(index<string_count,'DEX string bounds')
        offset=struct.unpack_from('<I',data,string_offset+index*4)[0]
        while data[offset]&128: offset+=1
        offset+=1
        return data[offset:data.index(b'\0',offset)].decode('utf-8',errors='replace')
    def descriptor(index):
        require(index<type_count,'DEX type bounds')
        return string(struct.unpack_from('<I',data,type_offset+index*4)[0])
    return [descriptor(struct.unpack_from('<I',data,class_offset+index*32)[0]) for index in range(class_count)]

with zipfile.ZipFile(unsigned) as baseline, zipfile.ZipFile(apk) as signed, apk.open('rb') as raw:
    require(signed.testzip() is None,'Signed ZIP CRC error')
    require(not any(name.startswith('assets/.lwjgl/') for name in signed.namelist()),'Desktop native extraction cache packaged')
    require(not any(name.endswith('.so') and not name.startswith('lib/') for name in signed.namelist()),'Native binary packaged outside Android lib directory')
    require(baseline.testzip() is None,'Unsigned ZIP CRC error')
    unchanged=0
    for info in baseline.infolist():
        require(signed.read(info.filename)==baseline.read(info.filename),'Payload changed during signing: '+info.filename)
        unchanged+=1
    for info in signed.infolist():
        if info.compress_type==zipfile.ZIP_STORED:
            raw.seek(info.header_offset)
            header=raw.read(30)
            name_size,extra_size=struct.unpack_from('<HH',header,26)
            offset=info.header_offset+30+name_size+extra_size
            required=16384 if info.filename.startswith('lib/') and info.filename.endswith('.so') else 4
            require(offset%required==0,'Stored ZIP alignment: '+info.filename)
            alignment.append({'entry':info.filename,'offset':offset,'alignment':required})
        if info.filename.startswith('lib/') and info.filename.endswith('.so'):
            require(info.compress_type==zipfile.ZIP_STORED,'Native lib was compressed')
            data=signed.read(info)
            require(data[:6]==b'\x7fELF\x02\x01','Expected little-endian ELF64 native lib')
            phoff=struct.unpack_from('<Q',data,32)[0]
            phsize,phcount=struct.unpack_from('<HH',data,54)
            segments=[]
            for index in range(phcount):
                position=phoff+index*phsize
                if struct.unpack_from('<I',data,position)[0]!=1: continue
                offset,vaddr=struct.unpack_from('<QQ',data,position+8)
                align=struct.unpack_from('<Q',data,position+48)[0]
                require(align>=16384 and offset%16384==vaddr%16384,'ELF load segment alignment: '+info.filename)
                segments.append({'offset':offset,'virtualAddress':vaddr,'alignment':align})
            require(segments,'No native load segments')
            native.append({'entry':info.filename,'sha256':hashlib.sha256(data).hexdigest(),'loadSegments':segments})
        if info.filename.endswith('.dex'):
            dex_classes.extend(classes_in_dex(signed.read(info)))
    require({n['entry'] for n in native}=={'lib/arm64-v8a/libgdx.so','lib/x86_64/libgdx.so'},'Unexpected native ABI inventory')
    for model in ('tourer','compact','trail'):
        require(any(name.startswith('assets/vehicles/'+model) for name in signed.namelist()),'Missing car asset '+model)
required_classes={
    'Lcom/sprocky/longwayhome/JourneyWallpaperService;',
    'Lcom/sprocky/longwayhome/JourneyLiveWallpaper;',
    'Lcom/sprocky/longwayhome/WallpaperDiagnostics;',
    'Lcom/sprocky/longwayhome/core/JourneyApplication;',
    'Lcom/sprocky/longwayhome/core/JourneySimulation;',
    'Lcom/sprocky/longwayhome/core/TrafficSimulation;',
    'Lcom/sprocky/longwayhome/core/JourneyDirector;',
    'Lcom/sprocky/longwayhome/core/StreetLifeSimulation;',
    'Lcom/sprocky/longwayhome/core/ScenicShaderProvider;',
    'Landroidx/core/app/CoreComponentFactory;',
    'Landroidx/startup/InitializationProvider;'}
require(required_classes.issubset(set(dex_classes)),'Required APK classes missing: '+str(required_classes-set(dex_classes)))
require(not any(name.startswith('Ljava/') or (name.startswith('Landroid/') and not name.startswith('Landroid/support/')) for name in dex_classes),'Framework classes packaged')
require(not any('Verification' in name or name.startswith('Lverification/') or name.startswith('Lcom/sprocky/longwayhome/desktop/') for name in dex_classes),'Desktop or verification fixture packaged')
result={'package':report['package'],'versionName':'0.3.0','versionCode':6,'minSdk':26,'targetSdk':36,
        'signedApk':apk.name,'bytes':apk.stat().st_size,'sha256':digest(apk),
        'certificateSha256':cert,'signatureScope':'apksig 9.5.3 requested Android API 26..37 rules; no device runtime test',
        'v2':True,'v3':True,'signatureWarnings':[],
        'unchangedUnsignedPayloadEntries':unchanged,'storedEntryAlignment':alignment,'nativeLibraries':native,
        'dexClassCount':len(dex_classes),'requiredClasses':sorted(required_classes),'frameworkOrTestClassesPackaged':False,
        'frozenSourceHashCount':len(report['source_sha256']),'allFrozenSourceHashesMatched':True}
(out/'signed-package-evidence.json').write_text(json.dumps(result,indent=2)+'\n')
for source,name in ((build/'build-evidence.json','open-source-build-evidence.json'),
                    (TOOL/'aosp-research/artifacts.json','open-source-tool-artifacts.json'),
                    (TOOL/'aosp-research/apksig-9.5.3-provenance.json','signature-tool-provenance.json'),
                    (TOOL/'manual-build-0.3.0.log','android-build-and-tests.log'),
                    (TOOL/'core-desktop-0.3.0.log','core-desktop-build.log')):
    if source.exists(): shutil.copyfile(source,out/name)
print(json.dumps({key:result[key] for key in ('signedApk','bytes','sha256','dexClassCount','unchangedUnsignedPayloadEntries','allFrozenSourceHashesMatched')},indent=2))
print('SIGNED_PACKAGE_VERIFIED '+str(out),flush=True)
