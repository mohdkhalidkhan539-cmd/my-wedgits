import bpy,math,sys,os
D=os.getcwd()+'/'
def scene(name,W,H,px,items,samples=96,rot=False,far=1):
    bpy.ops.wm.read_factory_settings(use_empty=True); s=bpy.context.scene
    s.render.engine='CYCLES'; s.cycles.samples=samples; s.cycles.use_denoising=True; s.cycles.device='CPU'; s.cycles.max_bounces=6
    s.render.film_transparent=True; s.view_settings.view_transform='Standard'; s.render.resolution_x=round(W*px); s.render.resolution_y=round(H*px); s.render.image_settings.color_mode='RGBA'
    w=bpy.data.worlds.new('w'); s.world=w; w.use_nodes=True; w.node_tree.nodes['Background'].inputs[0].default_value=(.93,.95,1,1); w.node_tree.nodes['Background'].inputs[1].default_value=.36
    cam=bpy.data.cameras.new('c'); cam.type='ORTHO'; cam.ortho_scale=max(W,H); cam.clip_end=1000; co=bpy.data.objects.new('c',cam); co.location=(W/2,-H/2,200); s.collection.objects.link(co); s.camera=co
    def area(x,y,z,sx,sy,e,col=(1,1,1)):
        l=bpy.data.lights.new('a','AREA'); l.shape='RECTANGLE'; x=W/2+(x-W/2)*far; y=-H/2+(y+H/2)*far; z*=far; l.size=sx*far; l.size_y=sy*far; l.energy=e*far*far; l.color=col; o=bpy.data.objects.new('a',l); o.location=(x,y,z); s.collection.objects.link(o)
        from mathutils import Vector
        o.rotation_euler=(Vector((W/2,-H/2,0))-o.location).to_track_quat('-Z','Y').to_euler()
    area(W/2-80,-H/2+88,165,46,46,370000,(1,.97,.92)); area(W/2+130,-H/2+20,70,26,150,42000,(.86,.93,1))
    def mat(n,col=None,img=None,metal=0,rough=.4,coat=0,alpha=False):
        m=bpy.data.materials.new(n); m.use_nodes=True; b=m.node_tree.nodes['Principled BSDF']; b.inputs['Metallic'].default_value=metal; b.inputs['Roughness'].default_value=rough; b.inputs['Coat Weight'].default_value=coat; b.inputs['Coat Roughness'].default_value=.12
        if col: b.inputs['Base Color'].default_value=(*col,1)
        if img:
            t=m.node_tree.nodes.new('ShaderNodeTexImage'); t.image=bpy.data.images.load(D+'tex/'+img+'.png'); m.node_tree.links.new(t.outputs[0],b.inputs['Base Color'])
            if alpha: m.node_tree.links.new(t.outputs[1],b.inputs['Alpha'])
        return m
    steel=mat('steel',(.80,.79,.76),metal=1,rough=.24); black=mat('black',(.012,.012,.012),rough=.32); felt=mat('felt',(.006,.006,.006),rough=1)
    # brushed look and small knocks on the metal
    nt=steel.node_tree; n=nt.nodes.new('ShaderNodeTexNoise'); n.inputs['Scale'].default_value=.55; r=nt.nodes.new('ShaderNodeMapRange'); r.inputs[3].default_value=.16; r.inputs[4].default_value=.40; nt.links.new(n.outputs[0],r.inputs[0]); nt.links.new(r.outputs[0],nt.nodes['Principled BSDF'].inputs['Roughness'])
    def mesh(n,v,f,m,uv=None,smooth=True):
        me=bpy.data.meshes.new(n); me.from_pydata(v,[],f); me.materials.append(m)
        if uv:
            l=me.uv_layers.new()
            for lo in me.loops: l.data[lo.index].uv=uv[lo.vertex_index]
        if smooth: me.polygons.foreach_set('use_smooth',[True]*len(me.polygons))
        o=bpy.data.objects.new(n,me); s.collection.objects.link(o); return o
    def lathe(prof,m,N=160):
        v=[(r*math.sin(2*math.pi*i/N),y,r*math.cos(2*math.pi*i/N)) for r,y in prof for i in range(N)]
        f=[(a*N+i,a*N+(i+1)%N,(a+1)*N+(i+1)%N,(a+1)*N+i) for a in range(len(prof)-1) for i in range(N)]
        return mesh('l',v,f,m)
    for it in items:
        parts=[]; lab=mat('lab',img=it['label'],rough=.36,coat=.25)
        N=200; v=[];uv=[]
        for y in(-21,21):
            for i in range(N+1):
                a=-math.pi+2*math.pi*i/N; v.append((12.5*math.sin(a),y,12.5*math.cos(a))); uv.append((i/N,(y+21)/42))
        parts.append(mesh('body',v,[(i,i+1,N+2+i,N+1+i) for i in range(N)],lab,uv))
        for sg in(1,-1):
            pr=[(12.45,19.6),(12.95,19.8),(13.25,20.3),(13.3,21.4),(13.15,22.0),(12.7,22.3),(12.1,22.2),(11.8,21.7),(11.6,21.0),(6.6,21.0),(6.3,21.5),(5.6,21.6),(5.5,20)]
            parts.append(lathe([(r,y*sg) for r,y in pr],steel))
        parts.append(lathe([(0,25.9),(4.6,25.9),(5.1,25.5),(5.15,20)],black)); parts.append(lathe([(0,-23.1),(4.8,-23.1),(5.1,-22.8),(5.15,-20)],black))
        P=[(9,8.6),(11.6,8.9),(12.6,7.6),(13.8,6.5),(15.4,5.8),(18.4,5.3),(18.6,5.1),(18.6,3.2),(18.4,3.0),(9,1.6)]; c=13.3
        L=[(x,y,z-c) for y in(-19.4,19.4) for x,z in P]; n0=len(P); uvl=[(.62,(y+21)/42) for x,y,z in L]
        parts.append(mesh('lip',L,[(i,(i+1)%n0,n0+(i+1)%n0,n0+i) for i in range(n0)]+[tuple(range(n0)),tuple(range(n0,2*n0))],lab,uvl,False))
        F=[(14,3.75),(18.75,3.85),(18.75,4.55),(14,4.7)]; L=[(x,y,z-c) for y in(-18.6,18.6) for x,z in F]
        parts.append(mesh('felt',L,[(0,1,2,3),(4,5,6,7),(0,1,5,4),(1,2,6,5),(2,3,7,6)],felt,None,False))
        if it.get('film'):
            fm=mat('film',img=it['film'],rough=.36,coat=.12,alpha=True); im=[i for i in bpy.data.images if it['film'] in i.name][0]; up=it.get('up'); Ln=(im.size[1] if up else im.size[0])/24
            u0=15+it['shift']; NX=400;NY=16; v=[];uv=[]; end=it.get('curl',0)
            for i in range(NX+1):
                u=u0+(Ln-u0)*i/NX; x=u-it['shift']; t=max(0,x-18)
                z=.5+3.6*math.exp(-(t/16)**2)+ .6*(1-math.cos(t/19))*(1-math.exp(-t/20)) 
                e=max(0,1-(Ln-u)/26); z+=end*e*e
                for j in range(NY+1):
                    y=-17.5+35*j/NY; v.append((x,y,z+.55*(y/17.5)**2*(1-math.exp(-t/8))-c)); a=(y+17.5)/35; uv.append((a,1-u/Ln) if up else (u/Ln,a))
            parts.append(mesh('film',v,[(i*(NY+1)+j,(i+1)*(NY+1)+j,(i+1)*(NY+1)+j+1,i*(NY+1)+j+1) for i in range(NX) for j in range(NY)],fm,uv))
        for o in parts:
            o.location=(it['x'],-it['y'],c); o.rotation_euler=(0,0,-math.pi/2 if rot else it.get('a',0))
    bpy.ops.mesh.primitive_plane_add(size=2000,location=(0,0,0)); pl=bpy.context.object; pl.is_shadow_catcher=True; g=mat('g',(.72,.70,.66),rough=1); pl.data.materials.append(g)
    s.render.filepath=D+'out/'+name+'.png'; bpy.ops.render.render(write_still=True)
q=float(os.environ.get('Q','1')); sm=int(40*q)
J={
 'wide':lambda:scene('wide',348/2.8,170/2.8,2.8*3,[dict(x=19.6,y=31.4,label='lab_dec',film='film_wide',shift=54.6)],sm),
 'wide_done':lambda:scene('wide_done',348/2.8,170/2.8,2.8*3,[dict(x=19.6,y=31.4,label='lab_dec',film='film_wide_done',shift=54.6)],sm),
 'small':lambda:scene('small',170/2.15,170/2.15,2.15*3,[dict(x=19.2,y=40.8,label='lab_dec',film='film_small',shift=60.2)],sm),
 'small_done':lambda:scene('small_done',170/2.15,170/2.15,2.15*3,[dict(x=19.2,y=40.8,label='lab_dec',film='film_small_done',shift=60.2)],sm),
 'app':lambda:scene('app',360/5.2,800/5.2,5.2*3,[dict(x=33.6,y=32.0,label='lab_app',film='film_app',shift=54.8,up=True,curl=5)],int(sm*.7),True),
 'shelf':lambda:scene('shelf',360/2.85,620/2.85,2.85*3,[dict(x=21.5+39.5*(i%3),y=46+77*(i//3),label='lab_'+m) for i,m in enumerate(['JUL','AUG','SEP','OCT','NOV','DEC2'])],int(sm*.8),far=2.6),
}
for n in sys.argv[1:]: J[n]()
