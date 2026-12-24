"""V22: Cephe karargâhının helikopter pisti sahnenin açısına yatırılır (dik daire gibi duruyordu). Uygulandı; kayıt için durur."""
import os, sys
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from atlas_patch import Atlas
from PIL import Image
import numpy as np
a=Atlas(); v=a.m['sprites']['s/l_front_1']; im=a.page(v[0]).crop((v[1],v[2],v[1]+v[3],v[2]+v[4])).convert('RGBA')
n=np.asarray(im).copy().astype(int); h,w,_=n.shape; yy,xx=np.mgrid[0:h,0:w]
cx,cy,r=227.5,201.5,64.5
d=np.hypot(xx-cx,yy-cy)
sat=n[...,:3].max(-1)-n[...,:3].min(-1)
disc=(d<=r)&(sat<16)&(n[...,3]>0)
ring=(d<=r)&(d>r-6)
disc|=ring&(n[...,3]>0)
# yalnız sağdaki daire: kum torbası ve çadıra değen köşe kalsın
lum=n[...,:3].mean(-1); disc|=(d<=68.5)&(n[...,3]>0)&(sat<16)&((xx>172)|(yy<140))
keep=((xx<172)&(sat>=16))|((xx<202)&(yy>228)&((sat>=16)|(lum<70)))
disc&=~keep
di=n.copy(); di[~disc]=0
di[d>r]=0
mir=di[:, np.clip((2*cx-np.arange(w)).round().astype(int),0,w-1)]
di=np.where((di[...,3:]==0)&(d<=r)[...,None],mir,di)
box=(int(cx-r)-1,int(cy-r)-1,int(cx+r)+2,int(cy+r)+2)
D=Image.fromarray(di.astype('uint8'),'RGBA').crop(box)
D2=D.resize((D.width,int(D.height*0.56)),Image.LANCZOS)
q=np.asarray(D2).copy(); q[...,3]=np.where(q[...,3]>110,255,0); D2=Image.fromarray(q,'RGBA')
rest=n.copy(); rest[disc]=0
rest[(d<=70)&(sat<16)&(lum<60)&(xx>200)]=0
out=Image.new('RGBA',im.size)
# alt kenarda ince beton kalınlığı
edge=np.asarray(D2).copy(); edge[...,:3]=(52,52,50); E=Image.fromarray(edge,'RGBA')
px,py=box[0],int(cy-D2.height/2)+6
out.alpha_composite(E,(px,py+4)); out.alpha_composite(D2,(px,py))
out.alpha_composite(Image.fromarray(rest.astype('uint8'),'RGBA'))
W=Image.new('RGBA',(w*4+40,h*2),(90,90,90,255)); W.alpha_composite(im.resize((w*2,h*2),0),(0,0)); W.alpha_composite(out.resize((w*2,h*2),0),(w*2+20,0)); W.save('/tmp/ik/heli.png'); out.save('/tmp/ik/heli_new.png'); print(v)
