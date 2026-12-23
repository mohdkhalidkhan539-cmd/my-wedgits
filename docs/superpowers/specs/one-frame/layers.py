import numpy as np, sys, os
from PIL import Image
import cv2
D='lay/'
def rd(n):
    a=cv2.imread(D+n+'.png',cv2.IMREAD_UNCHANGED).astype(np.float64)/65535
    return a[...,[2,1,0,3]]  # straight alpha, sRGB
def pre(a): b=a.copy(); b[...,:3]*=a[...,3:]; return b
G=.7354  # sRGB of the grey .5 the parts were lit with
def info(n,x): print(n, x.shape, 'min',x.min((0,1)).round(3),'max',x.max((0,1)).round(3))
def overlay(half,zero,mask=None):
    """one see-through picture: under it a flat colour looks as lit in the scene. m: how much brighter than itself a colour gets at most"""
    h,z=pre(rd(half)),pre(rd(zero)); A=h[...,3]
    S=((h-z)[...,:3].mean(-1)/G).clip(0)
    if mask is not None:
        k=rd(mask)[...,0]*rd(mask)[...,3]; k=(k>.5).astype(float); k=cv2.erode(k,np.ones((2,2))); 
    else: k=(A>.5).astype(float)
    m=np.percentile(S[k>.5],99.5); print(half,'brightest',round(m,3),'sheen',z[...,:3][k>.5].max().round(3))
    S=(S/m).clip(0,1)*k
    K=z[...,:3]*k[...,None]+h[...,:3]*(1-k[...,None])
    a=np.maximum(A-S,K.max(-1)).clip(0,1)
    out=np.dstack([np.where(a[...,None]>1e-4,K/np.maximum(a,1e-4)[...,None],0),a])
    return out.clip(0,1),m
def save(o,n): Image.fromarray((o*255+.5).astype(np.uint8),'RGBA').save('lay/'+n+'.png'); info(n,o)
if __name__=='__main__':
    for s in sys.argv[1:]:
        if s=='shelf': o,m=overlay('shelf_both_half','shelf_both_zero','shelf_both_mask'); save(o,'L_shelf'); continue
        g=rd(s+'_ground'); info(s+' ground',g)
        save(np.dstack([g[...,:3]*0,g[...,3]]),'L_'+s+'_ground')
        o,m=overlay(s+'_film_half',s+'_film_zero'); save(o,'L_'+s+'_film')
        o,m=overlay(s+'_can_half',s+'_can_zero',s+'_can_mask'); save(o,'L_'+s+'_can')
