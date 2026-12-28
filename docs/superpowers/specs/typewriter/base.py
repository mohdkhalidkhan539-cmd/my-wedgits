import bpy,math,sys
from mathutils import Vector
F='/home/user/my-wedgits/app/src/main/res/font/'
def start(samples):
    bpy.ops.wm.read_factory_settings(use_empty=True); s=bpy.context.scene; r=s.render
    r.engine='CYCLES'; s.cycles.samples=samples; s.cycles.use_denoising=True; s.cycles.device='CPU'; s.cycles.max_bounces=10; s.cycles.transparent_max_bounces=12
    r.film_transparent=True; s.view_settings.view_transform='Standard'; r.image_settings.color_mode='RGBA'; r.threads_mode='FIXED'; r.threads=2
    w=bpy.data.worlds.new('w'); s.world=w; w.use_nodes=True; b=w.node_tree.nodes['Background']; b.inputs[0].default_value=(1,.98,.95,1); b.inputs[1].default_value=.42
    return s
def add(o): bpy.context.scene.collection.objects.link(o); return o
def mat(n,col,metal=0,rough=.4,coat=0,trans=0,ior=1.45,noise=0):
    m=bpy.data.materials.new(n); m.use_nodes=True; b=m.node_tree.nodes['Principled BSDF']; i=b.inputs
    i['Base Color'].default_value=(*col,1); i['Metallic'].default_value=metal; i['Roughness'].default_value=rough; i['Coat Weight'].default_value=coat; i['Coat Roughness'].default_value=.1; i['Transmission Weight'].default_value=trans; i['IOR'].default_value=ior
    if noise:
        nt=m.node_tree; t=nt.nodes.new('ShaderNodeTexNoise'); t.inputs['Scale'].default_value=noise; t.inputs['Detail'].default_value=6; bp=nt.nodes.new('ShaderNodeBump'); bp.inputs['Strength'].default_value=.12; bp.inputs['Distance'].default_value=.05; nt.links.new(t.outputs[0],bp.inputs['Height']); nt.links.new(bp.outputs[0],i['Normal'])
    return m
def mesh(n,v,f,m,bevel=0,smooth=True,seg=4):
    me=bpy.data.meshes.new(n); me.from_pydata(v,[],f); me.materials.append(m); me.validate(); me.update()
    o=add(bpy.data.objects.new(n,me))
    if bevel: b=o.modifiers.new('b','BEVEL'); b.width=bevel; b.segments=seg; b.limit_method='ANGLE'; b.angle_limit=.5; b.harden_normals=True
    if smooth: me.polygons.foreach_set('use_smooth',[True]*len(me.polygons))
    return o
def box(c,s,m,bevel=.1,seg=4):
    x,y,z=c; a,b,d=[q/2 for q in s]
    v=[(x+i*a,y+j*b,z+k*d) for i in(-1,1) for j in(-1,1) for k in(-1,1)]
    return mesh('box',v,[(0,1,3,2),(4,6,7,5),(0,4,5,1),(2,3,7,6),(0,2,6,4),(1,5,7,3)],m,bevel,seg=seg)
def extr(prof,x0,x1,m,bevel=.3,seg=5):
    n=len(prof); v=[(x0,y,z) for y,z in prof]+[(x1,y,z) for y,z in prof]
    return mesh('ex',v,[tuple(range(n)),tuple(range(2*n-1,n-1,-1))]+[(i,i+n,(i+1)%n+n,(i+1)%n) for i in range(n)],m,bevel,seg=seg)
def slab(outline,z0,z1,m,bevel=.3,seg=4):
    n=len(outline); v=[(x,y,z0) for x,y in outline]+[(x,y,z1) for x,y in outline]
    return mesh('sl',v,[tuple(range(n-1,-1,-1)),tuple(range(n,2*n))]+[(i,(i+1)%n,(i+1)%n+n,i+n) for i in range(n)],m,bevel,seg=seg)
def rrect(cx,cy,w,h,r,k=10):
    p=[]
    for sx,sy,a0 in((1,1,0),(-1,1,90),(-1,-1,180),(1,-1,270)):
        for i in range(k+1):
            a=math.radians(a0+90*i/k); p.append((cx+sx*(w/2-r)+r*math.cos(a),cy+sy*(h/2-r)+r*math.sin(a)))
    return p
def lathe(prof,at,axis,m,N=96):
    """prof: (radius, along)"""
    v=[]
    for r,t in prof:
        for i in range(N):
            a=2*math.pi*i/N; p,q=r*math.cos(a),r*math.sin(a)
            v.append((at[0]+t,at[1]+p,at[2]+q) if axis=='x' else (at[0]+p,at[1]+q,at[2]+t))
    f=[(a*N+i,a*N+(i+1)%N,(a+1)*N+(i+1)%N,(a+1)*N+i) for a in range(len(prof)-1) for i in range(N)]
    o=mesh('la',v,f,m); return o
def disc(r,h,at,axis,m,e=.08,N=96): return lathe([(0.0001,0),(r-e,0),(r,e),(r,h-e),(r-e,h),(0.0001,h)],at,axis,m,N)
def rod(pts,r,m):
    c=bpy.data.curves.new('c','CURVE'); c.dimensions='3D'; c.bevel_depth=r; c.bevel_resolution=6; c.use_fill_caps=True; s=c.splines.new('POLY'); s.points.add(len(pts)-1)
    for p,q in zip(s.points,pts): p.co=(*q,1)
    c.materials.append(m); return add(bpy.data.objects.new('r',c))
def text(t,at,size,m,rot=(0,0,0),font='dmmono_medium.ttf',ex=.01):
    c=bpy.data.curves.new('t','FONT'); c.body=t; c.size=size; c.align_x='CENTER'; c.align_y='CENTER'; c.extrude=ex; c.font=bpy.data.fonts.load(F+font,check_existing=True); c.materials.append(m); o=add(bpy.data.objects.new('t',c)); o.location=at; o.rotation_euler=rot; return o
def cut(o,k):
    b=o.modifiers.new('x','BOOLEAN'); b.object=k; b.operation='DIFFERENCE'; b.solver='EXACT'; k.hide_render=True; k.hide_viewport=True
    ms=o.modifiers
    if len(ms)>1: ms.move(len(ms)-1,0)
def area(at,to,sx,sy,e,col=(1,1,1)):
    l=bpy.data.lights.new('a','AREA'); l.shape='RECTANGLE'; l.size=sx; l.size_y=sy; l.energy=e; l.color=col; o=add(bpy.data.objects.new('a',l)); o.location=at; o.rotation_euler=(Vector(to)-Vector(at)).to_track_quat('-Z','Y').to_euler(); return o
def camera(target,d,up,W,H,px):
    s=bpy.context.scene; c=bpy.data.cameras.new('c'); c.type='ORTHO'; c.ortho_scale=max(W,H); c.clip_end=2000; o=add(bpy.data.objects.new('c',c))
    d=Vector(d).normalized(); up=Vector(up).normalized(); z=-d; x=up.cross(z).normalized(); y=z.cross(x)
    from mathutils import Matrix
    o.matrix_world=Matrix.Translation(Vector(target)-d*300)@Matrix((x,y,z)).transposed().to_4x4(); s.camera=o; s.render.resolution_x=round(W*px); s.render.resolution_y=round(H*px)
def out(p): bpy.context.scene.render.filepath=p; bpy.ops.render.render(write_still=True)
