#!/usr/bin/env python3
"""Compile actual exported shader strings with Mesa EGL's GLES compiler.
This exercises a real desktop GLES driver, not Android or a physical phone.
"""
import ctypes as C
import hashlib
import json
from pathlib import Path
P=Path(__file__).resolve().parent
EGL=C.CDLL('libEGL.so.1')
def egl(name,restype,argtypes):
    f=getattr(EGL,name);f.restype=restype;f.argtypes=argtypes;return f
get_proc=egl('eglGetProcAddress',C.c_void_p,[C.c_char_p])
def proc(name,restype,*argtypes):
    address=get_proc(name.encode())
    assert address,name+' unavailable'
    return C.CFUNCTYPE(restype,*argtypes)(address)
get_display=proc('eglGetPlatformDisplayEXT',C.c_void_p,C.c_uint,C.c_void_p,C.POINTER(C.c_int))
initialize=egl('eglInitialize',C.c_uint,[C.c_void_p,C.POINTER(C.c_int),C.POINTER(C.c_int)])
bind=egl('eglBindAPI',C.c_uint,[C.c_uint])
choose=egl('eglChooseConfig',C.c_uint,[C.c_void_p,C.POINTER(C.c_int),C.POINTER(C.c_void_p),C.c_int,C.POINTER(C.c_int)])
create_surface=egl('eglCreatePbufferSurface',C.c_void_p,[C.c_void_p,C.c_void_p,C.POINTER(C.c_int)])
create_context=egl('eglCreateContext',C.c_void_p,[C.c_void_p,C.c_void_p,C.c_void_p,C.POINTER(C.c_int)])
make_current=egl('eglMakeCurrent',C.c_uint,[C.c_void_p,C.c_void_p,C.c_void_p,C.c_void_p])
destroy_context=egl('eglDestroyContext',C.c_uint,[C.c_void_p,C.c_void_p])
destroy_surface=egl('eglDestroySurface',C.c_uint,[C.c_void_p,C.c_void_p])
terminate=egl('eglTerminate',C.c_uint,[C.c_void_p])
display=get_display(0x31DD,None,None)
major,minor=C.c_int(),C.c_int()
assert display and initialize(display,C.byref(major),C.byref(minor))
assert bind(0x30A0) # EGL_OPENGL_ES_API
attrs=(C.c_int*15)(0x3033,1,0x3040,4,0x3024,8,0x3023,8,0x3022,8,0x3021,8,0x3025,16,0x3038)
config=C.c_void_p();count=C.c_int()
assert choose(display,attrs,C.byref(config),1,C.byref(count)) and count.value
surface=create_surface(display,config,(C.c_int*5)(0x3057,16,0x3056,16,0x3038))
context=create_context(display,config,None,(C.c_int*3)(0x3098,2,0x3038))
assert surface and context and make_current(display,surface,surface,context)
get_string=proc('glGetString',C.c_char_p,C.c_uint)
create_shader=proc('glCreateShader',C.c_uint,C.c_uint)
shader_source=proc('glShaderSource',None,C.c_uint,C.c_int,C.POINTER(C.c_char_p),C.POINTER(C.c_int))
compile_shader=proc('glCompileShader',None,C.c_uint)
get_shader=proc('glGetShaderiv',None,C.c_uint,C.c_uint,C.POINTER(C.c_int))
shader_log=proc('glGetShaderInfoLog',None,C.c_uint,C.c_int,C.POINTER(C.c_int),C.c_char_p)
create_program=proc('glCreateProgram',C.c_uint)
attach=proc('glAttachShader',None,C.c_uint,C.c_uint)
link=proc('glLinkProgram',None,C.c_uint)
get_program=proc('glGetProgramiv',None,C.c_uint,C.c_uint,C.POINTER(C.c_int))
program_log=proc('glGetProgramInfoLog',None,C.c_uint,C.c_int,C.POINTER(C.c_int),C.c_char_p)
delete_shader=proc('glDeleteShader',None,C.c_uint)
delete_program=proc('glDeleteProgram',None,C.c_uint)
get_error=proc('glGetError',C.c_uint)

def compile(kind,source):
    shader=create_shader(kind)
    text=C.c_char_p(source.encode());length=C.c_int(len(text.value))
    shader_source(shader,1,C.byref(text),C.byref(length));compile_shader(shader)
    okay=C.c_int();get_shader(shader,0x8B81,C.byref(okay))
    log=C.create_string_buffer(32768);shader_log(shader,len(log),None,log)
    assert okay.value,log.value.decode()
    return shader,log.value.decode()

sources={name:(P/name).read_text() for name in ('scenic.vert','scenic.frag')}
base='#define positionFlag\n#define normalFlag\n#define diffuseColorFlag\n'
lighting='#define lightingFlag\n#define ambientCubemapFlag\n#define numDirectionalLights 1\n#define numPointLights 1\n#define numSpotLights 0\n#define fogFlag\n'
specular='#define specularColorFlag\n#define shininessFlag\n'
cases=[('scenery-shadow',base+lighting+specular+'#define shadowMapFlag\n#define journeySurfaceFlag\n'),
       ('scenery-no-shadow',base+lighting+specular+'#define journeySurfaceFlag\n'),
       ('scenery-unlit',base+'#define journeySurfaceFlag\n'),
       ('untagged-shadow',base+lighting+specular+'#define shadowMapFlag\n'),
       ('untagged-emissive',base+lighting+specular+'#define shadowMapFlag\n#define emissiveColorFlag\n'),
       ('untagged-blended',base+lighting+specular+'#define shadowMapFlag\n#define blendedFlag\n')]
evidence={'scope':'Actual shader compile/link with desktop Mesa EGL GLES driver; not Android instrumentation or phone testing',
          'eglVersion':str(major.value)+'.'+str(minor.value),
          'glVersion':get_string(0x1F02).decode(),'glRenderer':get_string(0x1F01).decode(),
          'shaderSha256':{name:hashlib.sha256(source.encode()).hexdigest() for name,source in sources.items()},'cases':[]}
try:
    for name,prefix in cases:
        vs,vlog=compile(0x8B31,prefix+sources['scenic.vert'])
        fs,flog=compile(0x8B30,prefix+sources['scenic.frag'])
        program=create_program();attach(program,vs);attach(program,fs);link(program)
        okay=C.c_int();get_program(program,0x8B82,C.byref(okay))
        log=C.create_string_buffer(32768);program_log(program,len(log),None,log)
        assert okay.value,name+': '+log.value.decode()
        assert get_error()==0,name+': GL error'
        evidence['cases'].append({'name':name,'compiled':True,'linked':True,'vertexLog':vlog,'fragmentLog':flog,'linkLog':log.value.decode()})
        delete_program(program);delete_shader(vs);delete_shader(fs)
        print('PASS '+name)
    evidence['result']='PASS'
    (P/'gles-compile-evidence.json').write_text(json.dumps(evidence,indent=2)+'\n')
    print(evidence['glVersion']+' / '+evidence['glRenderer'])
finally:
    make_current(display,None,None,None);destroy_context(display,context);destroy_surface(display,surface);terminate(display)
