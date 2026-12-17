#!/usr/bin/env python3
"""Encode three clearly labelled actual-renderer clips into the 0.2.0 preview."""
from pathlib import Path
import subprocess
root=Path(__file__).resolve().parents[1]
work=root/'desktop/build/review-video'
output=root/'previews/v0.2.0/LongWayHome-0.2.0-preview.mp4'
font='/usr/share/fonts/truetype/dejavu/DejaVuSans.ttf'
cases=[('video-tourer','TOURER / town lights',10),('video-compact','COMPACT / refuelling',11),('video-trail','TRAIL SUV / country to bridge',13)]
clips=[]
for name,title,duration in cases:
    clip=work/(name+'.mp4')
    filters=f"drawbox=x=14:y=16:w=512:h=50:color=0x18342b@0.75:t=fill,drawtext=fontfile={font}:text='{title}':fontcolor=white:fontsize=22:x=28:y=29,fade=t=in:st=0:d=0.2,fade=t=out:st={duration-.2}:d=0.2"
    subprocess.run(['ffmpeg','-y','-hide_banner','-loglevel','error','-framerate','30','-i',str(work/name/'frame-%05d.png'),'-vf',filters,'-c:v','libx264','-preset','medium','-crf','20','-pix_fmt','yuv420p','-an',str(clip)],check=True)
    clips.append(clip)
manifest=work/'concat.txt'
manifest.write_text(''.join("file '"+str(p)+"'\n" for p in clips))
subprocess.run(['ffmpeg','-y','-hide_banner','-loglevel','error','-f','concat','-safe','0','-i',str(manifest),'-c','copy','-movflags','+faststart',str(output)],check=True)
print(output)
