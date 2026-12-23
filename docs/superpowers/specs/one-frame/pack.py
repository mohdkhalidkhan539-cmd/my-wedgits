import numpy as np
from PIL import Image
R=__import__('os').environ.get('RES','app/src/main/res/drawable-nodpi/')
def ld(n): return np.asarray(Image.open('lay/'+n+'.png').convert('RGBA')).astype(np.float64)/255
def fade(a,px,mm):
    h,w=a.shape; e=mm*px; f=lambda n:np.clip(np.minimum(np.arange(n)+.5,n-np.arange(n)-.5)/e,0,1)
    s=lambda t:t*t*(3-2*t); return a*s(f(h))[:,None]*s(f(w))[None]
def ground(n,px,mm,far,sides=True):
    a=ld(n)[...,3]; b=np.median(a[far]); print(n,'far',b.round(3)); a=np.clip((a-b-.012)/(1-b-.012),0,1); return fade(a,px,mm) if sides else a
def out(o,n,q=90):
    im=Image.fromarray((np.clip(o,0,1)*255+.5).astype(np.uint8),'RGBA'); im.save(R+n+'.webp',quality=q,method=6,exact=False)
    import os; print(n,im.size,os.path.getsize(R+n+'.webp')//1024,'KB')
def sheen(o): # less of the white shine, or colours look washed out
    K=o[...,:3]*o[...,3:]; S=1-o[...,3]; K=K*.5; S=S**.6; a=np.maximum(1-S,K.max(-1)); return np.dstack([K/np.maximum(a,1e-4)[...,None],a])
def clear(o,d=.10): # the even white veil on the printed label (not the metal, which is all picture) comes off, or its colours look faded
    a=o[...,3]; K=o[...,:3]*a[...,None]; v=np.minimum(K.min(-1),d)*np.clip((1-a)/.1,0,1); K=K-v[...,None]; a=np.maximum(a-v,K.max(-1)); return np.dstack([K/np.maximum(a,1e-4)[...,None],a])
def black(a): return np.dstack([a*0,a*0,a*0,a])
g=ground('L_widget_ground',6,8,np.s_[-60:,400:700]); # to the right the film goes on for ever: no fading there
a=ld('L_widget_ground')[...,3]; h,w=g.shape
g0=ground('L_widget_ground',6,8,np.s_[-60:,400:700],False); s=lambda t:t*t*(3-2*t); fy=s(np.clip(np.minimum(np.arange(h)+.5,h-np.arange(h)-.5)/48,0,1)); fx=s(np.clip((np.arange(w)+.5)/24,0,1)); g=g0*fy[:,None]*fx[None]
out(black(g),'film_ground')
g0=ground('L_app_ground',5,8,np.s_[500:700,-40:],False); h,w=g0.shape; fy=s(np.clip((np.arange(h)+.5)/40,0,1)); out(black(g0*fy[:,None]),'roll_ground')
f=ld('L_widget_film'); x=lambda mm:round((mm-30)*6); y=lambda mm:round((mm-13)*6); out(sheen(f[y(14.2):y(48.6),x(37.6):x(151.4)]),'film_sheen')
f=ld('L_app_film'); x=lambda mm:round((mm-14)*5); y=lambda mm:round((mm-42)*5); out(sheen(f[y(50):y(177),x(16.5):x(50.7)]),'roll_sheen')
out(clear(ld('L_widget_can')),'film_can'); out(clear(ld('L_app_can')),'roll_can')
o=ld('L_shelf'); m=np.asarray(Image.open('lay/shelf_both_mask.png').convert('RGBA'))[...,3]/255. # the can itself
b=np.median(o[-60:,:80,3]); a=fade(np.clip((o[...,3]-b-.012)/(1-b-.012),0,1),10,8); o[...,3]=np.where(m>.02,o[...,3],a); out(clear(o),'shelf_can')
