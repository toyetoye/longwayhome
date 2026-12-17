"""Author the original Long Way Home vehicle kit in Blender and export mobile meshes.

Run with Blender 4.3+: blender --background --python art/build_vehicles.py
All geometry and materials are original. No downloaded art is used.
Logical vehicle coordinates are X=right, Y=up, Z=front, metres approximately.
Blender coordinates use X=right, Y=back, Z=up. JSON exports restore logical axes.
"""
import bpy
import bmesh
import json
import math
from pathlib import Path
from mathutils import Vector

ROOT = Path(__file__).resolve().parents[1]
OUT = ROOT / 'assets' / 'vehicles'
OUT.mkdir(parents=True, exist_ok=True)
ART = ROOT / 'art'

bpy.ops.object.select_all(action='SELECT')
bpy.ops.object.delete(use_global=False)
for block in list(bpy.data.materials):
    bpy.data.materials.remove(block)

def xyz(p):
    return Vector((p[0], -p[2], p[1]))

def logical(p):
    return (p.x, p.z, -p.y)

def rgba(code):
    return [int(code[i:i+2], 16) / 255.0 for i in (0, 2, 4)] + [1.0]

COLORS = {
    'trim': ('29343a', .16, 18),
    'glass': ('294b59', .72, 96),
    'chrome': ('c2c9c3', .72, 72),
    'headlight': ('f9edcb', .30, 32),
    'brake': ('c54632', .30, 24),
    'rubber': ('252b2c', .04, 8),
    'alloy': ('afb9b7', .62, 64),
}
MATERIALS = {}
DEFS = {}

def material(key, color, spec, shine):
    m = bpy.data.materials.new(key)
    m.diffuse_color = rgba(color)
    m.use_nodes = True
    bsdf = m.node_tree.nodes.get('Principled BSDF')
    bsdf.inputs['Base Color'].default_value = rgba(color)
    bsdf.inputs['Roughness'].default_value = .28 if key == 'paint' else (.19 if key == 'glass' else .45)
    bsdf.inputs['Metallic'].default_value = .5 if key in ('chrome', 'alloy') else .1
    if key in ('headlight', 'brake'):
        bsdf.inputs['Emission Color'].default_value = rgba(color)
        bsdf.inputs['Emission Strength'].default_value = .12
    MATERIALS[key] = m
    DEFS[key] = {'id': key, 'diffuse': rgba(color), 'specular': [spec,spec,spec,1],
                 'shininess': shine,
                 'emissive': [v * (.18 if key in ('headlight','brake') else 0) for v in rgba(color)[:3]] + [1]}

def own(obj, mat, collection, wheel_id=None, pivot=(0,0,0)):
    for c in list(obj.users_collection):
        c.objects.unlink(obj)
    collection.objects.link(obj)
    obj.data.materials.append(MATERIALS[mat])
    obj['material_id'] = mat
    obj['wheel_id'] = wheel_id or ''
    obj['pivot'] = pivot
    return obj

def bevel(obj, width=.045, segments=2):
    mod = obj.modifiers.new('Soft manufactured edges', 'BEVEL')
    mod.width = width
    mod.segments = segments
    mod.affect = 'EDGES'
    normal = obj.modifiers.new('Weighted panel normals', 'WEIGHTED_NORMAL')
    normal.keep_sharp = True
    return obj

def cube(name, p, dims, mat, col, radius=.035, wheel_id=None, pivot=(0,0,0)):
    bpy.ops.mesh.primitive_cube_add(size=1, location=xyz(p))
    obj = bpy.context.object
    obj.name = name
    obj.dimensions = (dims[0], dims[2], dims[1])
    bpy.ops.object.transform_apply(location=False, rotation=False, scale=True)
    own(obj, mat, col, wheel_id, pivot)
    if radius:
        bevel(obj, radius, 1 if radius <= .025 else 2)
    return obj

def mesh(name, vertices, faces, mat, col):
    data = bpy.data.meshes.new(name)
    data.from_pydata([xyz(p) for p in vertices], [], faces)
    data.update()
    bm = bmesh.new()
    bm.from_mesh(data)
    bmesh.ops.recalc_face_normals(bm, faces=bm.faces)
    bm.to_mesh(data)
    bm.free()
    obj = bpy.data.objects.new(name, data)
    col.objects.link(obj)
    own(obj, mat, col)
    return obj

def beam(name, start, end, width, depth, mat, col, radius=.012):
    a,b = xyz(start),xyz(end)
    bpy.ops.mesh.primitive_cube_add(size=1, location=(a+b)*.5)
    obj=bpy.context.object
    obj.name=name
    obj.dimensions=(width,depth,(b-a).length)
    bpy.ops.object.transform_apply(location=False, rotation=False, scale=True)
    obj.rotation_mode='QUATERNION'
    obj.rotation_quaternion=(b-a).to_track_quat('Z','Y')
    own(obj,mat,col)
    if radius: bevel(obj,radius,2)
    return obj

def cylinder(name,p,radius,depth,mat,col,vertices=20,wheel_id=None,pivot=(0,0,0)):
    bpy.ops.mesh.primitive_cylinder_add(vertices=vertices, radius=radius, depth=depth,
                                      end_fill_type='NGON', location=xyz(p), rotation=(0,math.pi/2,0))
    obj=bpy.context.object
    obj.name=name
    own(obj,mat,col,wheel_id,pivot)
    for face in obj.data.polygons:
        face.use_smooth = len(face.vertices)==4
    return obj

def panel(name, corners, mat, col, normal):
    # Each glass panel is a shallow solid with a predictable outward normal.
    n=Vector(normal).normalized()*.014
    vertices=[tuple(Vector(p)+n) for p in corners]+[tuple(Vector(p)-n) for p in corners]
    size=len(corners)
    faces=[tuple(range(size)),tuple(range(size,2*size))]
    faces += [(i,(i+1)%size,(i+1)%size+size,i+size) for i in range(size)]
    return mesh(name,vertices,faces,mat,col)

def hull(col, length, width, base, shoulder, front_axle, rear_axle, radius, suv):
    half=length/2
    # A shaped bonnet and boot with rounded plan corners, not a rectangular block.
    sections=[(-half,.79,shoulder-.12),(-half+.18,.94,shoulder-.035),
              (-half+.46,1,shoulder),(-1,1,shoulder+.025),
              (.4,1,shoulder+.025),(half-.66,.97,shoulder-.02),
              (half-.18,.91,shoulder-.12),(half,.73,shoulder-.20)]
    if suv:
        sections=[(-half,.86,shoulder-.03),(-half+.17,.97,shoulder),
                  (-half+.45,1,shoulder+.015),(-.6,1,shoulder+.025),
                  (.8,1,shoulder+.02),(half-.4,.98,shoulder-.02),
                  (half,.86,shoulder-.09)]
    verts=[]
    for z,scale,top in sections:
        w=width*.5*scale
        verts.extend([(x,y,z) for x,y in [(-w*.84,base),(-w,base+.16),(-w,top-.11),
                      (-w*.91,top),(w*.91,top),(w,top-.11),(w,base+.16),(w*.84,base)]])
    faces=[tuple(range(7,-1,-1))]
    for i in range(len(sections)-1):
        for j in range(8):
            faces.append((i*8+j,i*8+(j+1)%8,(i+1)*8+(j+1)%8,(i+1)*8+j))
    faces.append(tuple(range((len(sections)-1)*8,len(sections)*8)))
    body=mesh('Sculpted body shell',verts,faces,'paint',col)
    # Actual wheel openings cut through the shell leave a believable fender silhouette.
    for z in (front_axle,rear_axle):
        cut=cylinder('Wheel arch cutter',(0,radius+.015,z),radius+.105,width+1,'trim',col,28)
        mod=body.modifiers.new('Wheel arch', 'BOOLEAN')
        mod.operation='DIFFERENCE'
        mod.solver='EXACT'
        mod.object=cut
        bpy.context.view_layer.objects.active=body
        bpy.ops.object.modifier_apply(modifier=mod.name)
        bpy.data.objects.remove(cut,do_unlink=True)
    bevel(body,.045 if not suv else .055,2)
    return body

def arch(col,side,x,z,radius,wheel_height):
    # A slim unpainted arch lip, useful on the SUV and visually separating tyre/body.
    verts=[]
    steps=16
    for i in range(steps+1):
        a=math.pi*i/steps
        for r in (radius+.075,radius+.13):
            verts.append((side*x,wheel_height+math.sin(a)*r,z+math.cos(a)*r))
    faces=[(2*i,2*i+1,2*i+3,2*i+2) for i in range(steps)]
    o=mesh('Wheel arch trim',verts,faces,'trim',col)
    sol=o.modifiers.new('Arch trim depth','SOLIDIFY');sol.thickness=.045

def wheel(col,wheel_id,p,r,side,suv):
    tire=cylinder(wheel_id+' tyre',p,r,.24,'rubber',col,28,wheel_id,p)
    bevel(tire,.042,2)
    outer=p[0]+side*.132
    ring=cylinder(wheel_id+' rim',(outer,p[1],p[2]),r*.69,.032,'alloy',col,24,wheel_id,p)
    bevel(ring,.018,2)
    cylinder(wheel_id+' spoke recess',(outer+side*.019,p[1],p[2]),r*.55,.018,'trim',col,24,wheel_id,p)
    for i in range(5):
        a=i*math.tau/5
        mid=(outer+side*.032,p[1]+math.cos(a)*r*.29,p[2]+math.sin(a)*r*.29)
        o=cube(wheel_id+' spoke',mid,(.025,r*.49,.055 if not suv else .075),'alloy',col,.012,wheel_id,p)
        # Rotate the spoke in its wheel plane, around logical X.
        o.rotation_euler.x=-a
    cylinder(wheel_id+' hub',(outer+side*.055,p[1],p[2]),r*.17,.04,'alloy',col,16,wheel_id,p)

def build(spec):
    global MATERIALS,DEFS
    MATERIALS={};DEFS={}
    material('paint',spec['paint'],.38,56)
    for key,(color,specular,shine) in COLORS.items(): material(key,color,specular,shine)
    col=bpy.data.collections.new(spec['name'])
    bpy.context.scene.collection.children.link(col)
    L,W,R=spec['length'],spec['width'],spec['radius']
    front,rear=spec['front'],spec['rear']
    shoulder,roof=spec['shoulder'],spec['roof']
    base=.35 if not spec['suv'] else .43
    hull(col,L,W,base,shoulder,front,rear,R,spec['suv'])
    cube('Underbody',(0,.34,0),(W*.74,.20,L*.80),'trim',col,.07)
    fb,ft,rt,rb=spec['cabin']
    bx,tx=W*.445,W*.365
    by,ty=shoulder+.005,roof-.06
    # Four trapezoidal glazing faces, framed by paint and dark B pillars.
    panel('Windscreen',[(-bx,by,fb),(bx,by,fb),(tx,ty,ft),(-tx,ty,ft)],'glass',col,(0,.6,1))
    panel('Rear glass',[(-bx,by,rb),(-tx,ty,rt),(tx,ty,rt),(bx,by,rb)],'glass',col,(0,.5,-1))
    for side in (-1,1):
        panel('Side glass',[(side*bx,by,rb),(side*bx,by,fb),(side*tx,ty,ft),(side*tx,ty,rt)],'glass',col,(side,0,0))
        beam('A pillar',(side*bx,by,fb),(side*tx,ty,ft),.085,.085,'paint',col)
        beam('C pillar',(side*bx,by,rb),(side*tx,ty,rt),.12 if spec['suv'] else .10,.10,'paint',col)
        middle=rt+(ft-rt)*.55
        beam('B pillar',(side*(bx+.009),by,middle),(side*(tx+.014),ty,middle),.075,.075,'trim',col)
        beam('Window sill',(side*(bx+.012),by,rb),(side*(bx+.012),by,fb),.045,.055,'chrome' if spec['id']==0 else 'trim',col)
        # Thin door shut lines and handles read without inflating polygon count.
        beam('Door seam',(side*(W*.5+.004),base+.25,-.28),(side*(W*.5+.004),shoulder-.08,-.28),.014,.014,'trim',col,.003)
        cube('Front door handle',(side*(W*.5+.025),shoulder-.14,.25),(.055,.065,.22),'chrome',col,.023)
        cube('Rear door handle',(side*(W*.5+.025),shoulder-.14,-.96),(.055,.065,.21),'chrome',col,.023)
        cube('Wing mirror',(side*(bx+.19),shoulder+.18,fb-.10),(.32,.17,.23),'paint',col,.06)
        cube('Mirror glass',(side*(bx+.19),shoulder+.18,fb-.221),(.22,.11,.014),'glass',col,.018)
        cube('Rocker trim',(side*(W*.47),base+.08,0),(.07,.12,L*.62),'trim',col,.025)
    # The roof is a softly rounded cap rather than a flat slice.
    cube('Roof panel',(0,roof,(ft+rt)*.5),(2*tx+.08,.13,ft-rt+.17),'paint',col,.075)
    if spec['suv']:
        for side in (-1,1):
            beam('Roof rail',(side*tx*.78,roof+.14,rt+.10),(side*tx*.78,roof+.14,ft-.12),.065,.07,'chrome',col)
        cube('Front skid plate',(0,.52,L*.5-.04),(W*.62,.21,.10),'chrome',col,.04)
        cube('Rear skid plate',(0,.52,-L*.5-.03),(W*.58,.19,.10),'chrome',col,.04)
    # Bumpers and front face, deliberately separate from body panels.
    cube('Front bumper',(0,.65,L*.5-.025),(W*.79,.18,.13),'trim',col,.055)
    cube('Rear bumper',(0,.65,-L*.5-.035),(W*.80,.16,.13),'trim',col,.045)
    cube('Front grille',(0,shoulder-.27,L*.5+.015),(W*.35,.23,.045),'trim',col,.035)
    for k in (-1,0,1):
        cube('Grille slat',(0,shoulder-.27+k*.057,L*.5+.041),(W*.30,.017,.015),'chrome',col,.004)
    cube('Rear registration plate',(0,shoulder-.26,-L*.5-.051),(.44,.17,.018),'chrome',col,.018)
    for side in (-1,1):
        cube('Headlamp',(side*W*.30,shoulder-.22,L*.5-.025),(W*.20,.20,.09),'headlight',col,.055)
        cube('Rear lamp',(side*W*.32,shoulder-.22,-L*.5-.015),(W*.19,.20,.075),'brake',col,.045)
        for z,is_front in ((front,True),(rear,False)):
            p=(side*(W*.5-.015),R,z)
            wid=('front_' if is_front else 'rear_')+('left' if side<0 else 'right')
            wheel(col,wid,p,R,side,spec['suv'])
            if spec['suv']: arch(col,side,W*.5+.01,z,R,R)
    if spec['id']==1:
        cube('Hatch roof spoiler',(0,roof-.015,rt-.10),(W*.82,.095,.20),'paint',col,.04)
    return col,dict(DEFS)

def export(col,spec,materials):
    groups={}
    depsgraph=bpy.context.evaluated_depsgraph_get()
    for obj in col.objects:
        if obj.type!='MESH': continue
        mid=obj['material_id'];wid=obj['wheel_id'];p=tuple(obj['pivot'])
        key=(wid,mid)
        if key not in groups:
            groups[key]={'id':(wid+'_' if wid else 'body_')+mid,'material':mid,'wheelId':wid or None,
                         'wheel':bool(wid),'front':wid.startswith('front_'),'pivot':list(p),'vertices':[],'indices':[]}
        out=groups[key]
        evaluated=obj.evaluated_get(depsgraph)
        me=evaluated.to_mesh()
        me.calc_loop_triangles()
        normal_matrix=obj.matrix_world.to_3x3().inverted().transposed()
        # Index by position and split normal, retaining correct hard/smooth edges.
        unique={}
        for i in range(0,len(out['vertices']),6): unique[tuple(out['vertices'][i:i+6])]=i//6
        for tri in me.loop_triangles:
            for li in tri.loops:
                loop=me.loops[li]
                v=logical(obj.matrix_world @ me.vertices[loop.vertex_index].co)
                n=logical((normal_matrix @ me.corner_normals[li].vector).normalized())
                values=tuple(round(x,6) for x in (v[0]-p[0],v[1]-p[1],v[2]-p[2],*n))
                index=unique.get(values)
                if index is None:
                    index=len(out['vertices'])//6;unique[values]=index;out['vertices'].extend(values)
                out['indices'].append(index)
        evaluated.to_mesh_clear()
    parts=list(groups.values())
    positions=[tuple(part['vertices'][i+j]+part['pivot'][j] for j in range(3))
               for part in parts for i in range(0,len(part['vertices']),6)]
    low=[min(p[j] for p in positions) for j in range(3)]
    high=[max(p[j] for p in positions) for j in range(3)]
    data={'version':1,'model':spec['key'],'name':spec['name'],'wheelRadius':spec['radius'],
          'dimensions':[round(high[j]-low[j],6) for j in range(3)],
          'bounds':{'min':low,'max':high},
          'materials':list(materials.values()),'parts':parts}
    path=OUT/(spec['key']+'.json')
    path.write_text(json.dumps(data,separators=(',',':')))
    stats={'file':path.name,'parts':len(parts),'vertices':sum(len(p['vertices'])//6 for p in parts),
           'triangles':sum(len(p['indices'])//3 for p in parts),'bytes':path.stat().st_size}
    print('VEHICLE_EXPORT '+json.dumps(stats))
    return stats

SPECS=[
    {'id':0,'key':'tourer','name':'Tourer','paint':'e5ad4d','length':4.9,'width':2.23,'radius':.47,
     'front':1.52,'rear':-1.50,'shoulder':1.20,'roof':2.00,'cabin':(.91,.22,-.97,-1.58),'suv':False},
    {'id':1,'key':'compact','name':'Compact','paint':'368b91','length':4.05,'width':2.12,'radius':.44,
     'front':1.28,'rear':-1.23,'shoulder':1.16,'roof':2.04,'cabin':(.78,.21,-1.13,-1.49),'suv':False},
    {'id':2,'key':'trail','name':'Trail SUV','paint':'ac6449','length':4.95,'width':2.36,'radius':.53,
     'front':1.53,'rear':-1.51,'shoulder':1.44,'roof':2.38,'cabin':(.91,.40,-1.49,-1.87),'suv':True}
]

stats=[]
for i,spec in enumerate(SPECS):
    col,mats=build(spec)
    stats.append(export(col,spec,mats))
    for obj in col.objects: obj.location.x += (i-1)*6

# A presentation stage is retained in the .blend for future art changes.
floor=bpy.data.materials.new('Studio floor')
floor.diffuse_color=(.19,.24,.22,1)
bpy.ops.mesh.primitive_plane_add(size=200)
bpy.context.object.name='Review stage'
bpy.context.object.data.materials.append(floor)
bpy.ops.object.camera_add(location=(11,14,14))
camera=bpy.context.object
camera.rotation_euler=(Vector((0,0,1))-camera.location).to_track_quat('-Z','Y').to_euler()
camera.data.type='ORTHO';camera.data.ortho_scale=19
bpy.context.scene.camera=camera
bpy.ops.object.light_add(type='AREA', location=(-5,3,12))
bpy.context.object.data.energy=1900;bpy.context.object.data.shape='DISK';bpy.context.object.data.size=10
bpy.ops.object.light_add(type='AREA', location=(7,-7,9))
bpy.context.object.data.energy=1600;bpy.context.object.data.size=8
scene=bpy.context.scene
scene.render.engine='CYCLES';scene.cycles.samples=24;scene.cycles.use_denoising=False
scene.render.resolution_x=1440;scene.render.resolution_y=880;scene.render.resolution_percentage=100
scene.world.color=(.35,.35,.35)
scene.view_settings.view_transform='AgX'
scene.render.filepath=str(ART/'vehicle-kit-review.png')
bpy.ops.wm.save_as_mainfile(filepath=str(ART/'LongWayHome-Vehicle-Kit.blend'))
(OUT/'manifest.json').write_text(json.dumps({'version':1,'originalArt':True,'models':stats},indent=2))
bpy.ops.render.render(write_still=True)
