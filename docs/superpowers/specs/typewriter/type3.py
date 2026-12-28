import sys; sys.path.insert(0,'/tmp/claude-0/s/224648246952/scratchpad/voice2')
from base import *
mode,px,sp,to=sys.argv[-4],float(sys.argv[-3]),int(sys.argv[-2]),sys.argv[-1]
sheet=mode[-1] if 'sheet' in mode else ''; live='live' in mode; front='front' in mode
s=start(sp); e=math.radians(42)
en=mat('enamel',(.50,.465,.395),rough=.42,coat=.35,noise=9); dark=mat('dark',(.02,.018,.015),rough=.45,noise=6); keym=mat('key',(.022,.02,.018),rough=.22,coat=.6); steel=mat('steel',(.75,.74,.71),metal=1,rough=.2); dull=mat('dull',(.33,.32,.30),metal=1,rough=.38)
rub=mat('rub',(.014,.014,.014),rough=.62); cream=mat('cream',(.83,.79,.68),rough=.5); bar=mat('bar',(.80,.055,.022) if live else (.80,.75,.63),rough=.32,coat=.4); floor=mat('floor',(.008,.007,.006),rough=.9)
back=[]
# body
extr([(0,0),(0,1.7),(.5,2.1),(12.5,4.5),(20,4.5),(20,0)],-15,15,en,.45)
box((0,6.5,3.15),(25.2,10.6,.4),floor,.15).rotation_euler[0]=0
w=extr([(.9,1.0),(.9,2.32),(12.1,4.56),(12.1,1.0)],-12.9,12.9,floor,.05)
for q in(-1,1): extr([(-.25,-.2),(-.25,2.6),(.9,3.5),(11.4,5.9),(13.2,8.3),(14.6,8.9),(20,8.9),(20,-.2)],min(q*13,q*15.4),max(q*13,q*15.4),en,.6,7)
hood=extr([(11.9,2),(11.9,6.0),(13.4,8.2),(14.5,8.7),(16.4,8.7),(16.4,2)],-13.3,13.3,en,.5,6)
o=[(6.4*math.cos(a),16.9+3.7*math.sin(a)) for a in [math.pi+math.pi*i/48 for i in range(49)]]+[(6.4,18),(-6.4,18)]
cut(hood,slab(o,0,20,floor,0))
box((0,15,6.2),(13,4,.3),floor,0)
rod([(6.4*math.cos(a),16.9+3.7*math.sin(a),8.62-.42*max(0,(-math.sin(a)*3.7-2.4))) for a in [math.pi+math.pi*i/48 for i in range(49)]],.13,steel)
N=39
for i in range(N):
    a=math.radians(188+164*i/(N-1)); x,y=math.cos(a),math.sin(a); up=(sheet=='A' and i==13) or (sheet=='B' and i==24)
    if up: rod([(3.2*x,16.7+1.6*y,7.4),(.25,17.0,9.9)],.10,steel); box((.2,17.02,10.0),(.5,.35,.75),steel,.08); continue
    rod([(5.9*x,16.8+3.3*y,8.35),(2.4*x,16.6+1.1*y,7.3)],.09,steel); b=box((0,0,0),(.62,.2,.42),steel,.05); b.location=(5.6*x,16.75+3.05*y,8.5); b.rotation_euler[2]=a
# ribbon and its spools
for q in(-1,1):
    disc(2.15,.55,(q*9.7,14.5,8.72),'z',dull,.1); disc(1.9,.5,(q*9.7,14.5,9.05),'z',rub,.12); disc(.75,.75,(q*9.7,14.5,9.1),'z',steel,.12)
    mesh('rib',[(q*8.0,15.6,9.0),(q*1.0,16.75,9.35),(q*1.0,16.75,10.0),(q*8.0,15.6,9.6)],[(0,1,2,3)],rub)
for q in(-1,1): box((q*1.0,16.8,9.5),(.22,.2,1.7),steel,.06)
# platen, knobs, carriage
def B(o): back.append(o); return o
P=(18.9,10.2)
B(disc(2.0,25,(-12.5,*P),'x',rub,.1))
for q in(-1,1):
    B(box((q*12.9,19.2,9.9),(.5,4.2,4.4),en,.25)); B(disc(.7,2,(q*13+(-2 if q<0 else 0),*P),'x',steel,.05))
    x=q*14.2 if q>0 else -16.4
    B(lathe([(.001,0),(1.5,0),(1.75,.25),(1.75,1.95),(1.5,2.2),(.001,2.2)],(x,*P),'x',rub))
    for i in range(30): a=2*math.pi*i/30; B(rod([(x+.3,P[0]+1.75*math.cos(a),P[1]+1.75*math.sin(a)),(x+1.9,P[0]+1.75*math.cos(a),P[1]+1.75*math.sin(a))],.07,rub))
    B(disc(.8,.12,(x+(2.2 if q>0 else -.12),*P),'x',steel,.03))
B(extr([(20.6,9.5),(22.8,14.2),(23.3,14.0),(21.2,9.0)],-11.6,11.6,en,.2)); B(box((0,20.6,8.6),(26,1.4,1.0),dull,.15))
lev=[(-13.4,18.6,12.0),(-14.4,18.0,12.6),(-15.4,17.0,12.8),(-16.1,15.6,12.7),(-16.5,14.0,12.3)]; rod(lev,.2,steel); box((-16.5,13.8,12.25),(.75,1.2,.45),steel,.18)
# keys
rows=[('23456789-',4.35+6.3,-8.55),('QWERTYUIOP',4.35+4.2,-9.55),('ASDFGHJKL',4.35+2.1,-8.7),('ZXCVBNM,.',4.35,-7.9)]
tilt=.19
for rn,(t,y,x0) in enumerate(rows):
    for i,ch in enumerate(t):
        x=x0+i*2.12; down=(sheet=='A' and rn%2==0) or (sheet=='B' and rn%2==1); z=2.3+.2*y+(1.0 if down else 1.75)
        L=[]
        L.append(lathe([(.001,0),(.86,0),(.95,.12),(.95,.34),(.86,.44),(.80,.42)],(0,0,0),'z',steel)); L.append(lathe([(.82,.36),(.8,.42),(.45,.33),(.001,.29)],(0,0,0),'z',keym))
        L.append(text(ch,(0,0,.36),1.02,cream))
        for o in L: o.location=Vector((x,y,z))+(Vector((0,0,.36)) if o is L[2] else Vector()); o.rotation_euler[0]=tilt
        rod([(x,y,2),(x,y,z)],.16,dull)
for y,x,ww in((4.35,-10.9,2.6),(4.35,11.6,1.6),(6.45,-11.3,2.4),(6.45,11.2,2.2),(10.65,11.3,1.9),(10.65,-11.1,2.2),(8.55,-11.8,1.3)):
    box((x,y,2.3+.2*y+1.85),(ww,1.6,.5),keym,.24,6).rotation_euler[0]=0
b=slab(rrect(0,0,17,2.35,1.05),0,.75,bar,.22,6); b.location=(0,1.95,3.3 if live else 3.75); b.rotation_euler[0]=.12
area((-16,-12,40),(0,10,5),16,16,9500,(1,.96,.9)); area((22,6,34),(0,10,5),8,26,3600,(.9,.95,1)); area((0,40,30),(0,16,8),34,8,3600)
if front:
    for o in back: o.hide_render=True
W,H=35,26.5
up=(0,math.sin(e),math.cos(e)); d=(0,math.cos(e),-math.sin(e)); v=12.2
camera((0,v*up[1],v*up[2]),d,up,W,H,px); out(to)
