#!/usr/bin/env python3
import os, shlex, subprocess, sys, urllib.parse
from pathlib import Path
root=Path(__file__).resolve().parent
proxy=urllib.parse.urlsplit(os.environ.get("HTTPS_PROXY") or os.environ.get("https_proxy") or "")
env=os.environ.copy()
opts=shlex.split(env.get("GRADLE_OPTS", ""))
keys=("-Dhttp.proxy", "-Dhttps.proxy", "-DsocksProxy")
opts=[s for s in opts if not s.startswith(keys)]
if proxy.hostname:
    port=proxy.port or (443 if proxy.scheme=="https" else 80)
    for proto in ("http", "https"):
        opts.extend([f"-D{proto}.proxyHost={proxy.hostname}",f"-D{proto}.proxyPort={port}"])
        if proxy.username:
            opts.append(f"-D{proto}.proxyUser={urllib.parse.unquote(proxy.username)}")
        if proxy.password:
            opts.append(f"-D{proto}.proxyPassword={urllib.parse.unquote(proxy.password)}")
env["GRADLE_OPTS"]=shlex.join(opts)
env["JAVA_HOME"]=str(root/"jdk21")
env["ANDROID_HOME"]=str(root/"android-sdk")
env["PATH"]=str(root/"jdk21/bin")+os.pathsep+env.get("PATH", "")
command=[str(root/"gradle-8.14.8/bin/gradle"),"--no-daemon",*sys.argv[1:]]
raise SystemExit(subprocess.call(command,env=env))
