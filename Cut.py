import os, sys, json, glob, numpy as np, torch, cv2
from PIL import Image
from transformers import pipeline, Sam2Model, Sam2Processor
P=json.load(open('Boxes.json')); os.makedirs('Out',exist_ok=True)
which=sys.argv[1:] or list(P)
def rain(a,low):
    # çizilmiş yağmur çizgileri: sağ üstten sol alta inen ince, açık çizgiler
    g=cv2.cvtColor(a,cv2.COLOR_RGB2LAB)[...,0].astype(np.float32); hi=g-cv2.GaussianBlur(g,(0,0),5)
    best=np.zeros_like(g)
    for deg in range(58,84,3):
        n=33; ker=np.zeros((n,n),np.float32); r=np.deg2rad(deg); dx,dy=np.cos(r)*15,np.sin(r)*15
        cv2.line(ker,(int(round(16-dx)),int(round(16+dy))),(int(round(16+dx)),int(round(16-dy))),1,1); ker/=ker.sum()
        side=np.zeros((n,n),np.float32); sx,sy=np.sin(r)*5,np.cos(r)*5
        for s in (-1,1): cv2.line(side,(int(round(16-dx+s*sx)),int(round(16+dy+s*sy))),(int(round(16+dx+s*sx)),int(round(16-dy+s*sy))),1,1)
        side/=side.sum(); best=np.maximum(best,cv2.filter2D(g,-1,ker)-cv2.filter2D(g,-1,side))
    m=((best>low)&(hi>low*0.6)).astype(np.uint8); m=cv2.morphologyEx(m,cv2.MORPH_CLOSE,np.ones((5,3),np.uint8))
    n,lab,st,_=cv2.connectedComponentsWithStats(m,connectivity=8); out=np.zeros_like(m)
    for i in range(1,n):
        x,y,w,h,s=st[i]
        if h<12 or s<14: continue
        ys,xs=np.where(lab[y:y+h,x:x+w]==i); p=np.polyfit(ys,xs,1); wide=np.abs(xs-np.polyval(p,ys)).mean()
        if -0.75<p[0]<-0.08 and wide<2.6: out[lab==i]=1
    return cv2.dilate(out,np.ones((5,5),np.uint8))
def fill(a,u):
    with torch.no_grad(): r=lama(torch.from_numpy(a).permute(2,0,1)[None].float()/255,torch.from_numpy(u)[None,None].float())
    return (r[0].permute(1,2,0).clamp(0,1).numpy()*255).astype(np.uint8)
dep=pipeline('depth-estimation',model='depth-anything/Depth-Anything-V2-Small-hf')
name='facebook/sam2.1-hiera-large'; sam=Sam2Model.from_pretrained(name).eval(); pro=Sam2Processor.from_pretrained(name)
lama=torch.jit.load('big-lama.pt',map_location='cpu').eval() if os.path.exists('big-lama.pt') else None
for k in which:
    im=Image.open(glob.glob(f'In/{k}_*.jpg')[0]).convert('RGB'); W,H=im.size
    a=np.array(im)
    if k in ('197','199'):
        s=cv2.resize(a,(1360,768),interpolation=cv2.INTER_AREA); u=rain(s,5.0); r=fill(s,u)
        r=np.where(u[...,None]>0,r,s); Image.fromarray(r).save(f'Out/{k}_Dry.jpg',quality=95); cv2.imwrite(f'Out/{k}_Streak.png',u*255)
        U=cv2.resize(u,(W,H),interpolation=cv2.INTER_NEAREST)[...,None]; a=np.where(U>0,cv2.resize(r,(W,H),interpolation=cv2.INTER_CUBIC),a); im=Image.fromarray(a)
    d=np.array(dep(im)['predicted_depth'].squeeze() if 'predicted_depth' in dep(im) else dep(im)['depth']).astype(np.float32)
    d=(d-d.min())/(d.max()-d.min()); cv2.imwrite(f'Out/{k}_Depth.png',(cv2.resize(d,(960,540))*255).astype(np.uint8))
    union=np.zeros((H,W),np.uint8); got={}
    for n,b in P[k].items():
        box=b['box']; pts=b.get('in',[]); neg=b.get('out',[])
        kw=dict(images=im,input_boxes=[[box]],return_tensors='pt')
        if pts or neg: kw.update(input_points=[[pts+neg]],input_labels=[[[1]*len(pts)+[0]*len(neg)]])
        i=pro(**kw)
        with torch.no_grad(): o=sam(**i,multimask_output=False)
        m=pro.post_process_masks(o.pred_masks,i['original_sizes'])[0][0,0].numpy().astype(np.uint8)
        x0,y0,x1,y1=box; keep=np.zeros_like(m); keep[max(0,y0-20):y1+20,max(0,x0-20):x1+20]=1; m*=keep
        print(k,n,float(o.iou_scores.flatten()[0]),int(m.sum()),flush=True)
        if b.get('with'):
            n=b['with']; m=got[n]|m
            for o in got:
                if o=='Presenter' and n=='Desk': m&=1-got[o]
        got[n]=m
        cv2.imwrite(f'Out/{k}_{n}.png',cv2.resize(m*255,(1360,765),interpolation=cv2.INTER_AREA))
        if not b.get('keep'): union|=m
    if lama is not None and union.any():
        w,h=1360,768
        s=cv2.resize(a,(w,h),interpolation=cv2.INTER_AREA); u=cv2.dilate(cv2.resize(union,(w,h),interpolation=cv2.INTER_NEAREST),np.ones((13,13),np.uint8))
        r=fill(s,u)
        Image.fromarray(r).save(f'Out/{k}_Back.jpg',quality=93)
