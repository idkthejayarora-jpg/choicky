# head track: face detection every 3rd frame, outliers dropped, interpolated and smoothed per continuous run
import os, glob, json, numpy as np, cv2
from multiprocessing import Pool
from scipy.ndimage import gaussian_filter1d, median_filter
R=os.environ["REELS"]
def det(f):
    cv2.setNumThreads(1); cc=cv2.CascadeClassifier(cv2.data.haarcascades+"haarcascade_frontalface_alt2.xml")
    im=cv2.imread(f,cv2.IMREAD_UNCHANGED); a=im[...,3:]/255.; g=cv2.cvtColor((im[...,:3]*a+90*(1-a)).astype(np.uint8),cv2.COLOR_BGR2GRAY); g=cv2.resize(g,(960,540))
    r=cc.detectMultiScale(g,1.05,4,minSize=(110,110),maxSize=(300,300))
    if len(r)==0: return None
    x,y,w,h=max(r,key=lambda q:q[2]); return [(x+w/2)*2,(y+h/2)*2,w*2]
if __name__=="__main__":
    out={}
    for clip in "ac":
        fs=sorted(glob.glob(f"{R}/work/fg/{clip}/*.webp")); ids=[int(os.path.basename(f)[:5]) for f in fs]; runs=[]
        for i,f in zip(ids,fs):
            if runs and i==runs[-1][-1][0]+1: runs[-1].append((i,f))
            else: runs.append([(i,f)])
        out[clip]={}
        with Pool(4) as p:
            for run in runs:
                pick=run[::3]; d=p.map(det,[f for _,f in pick]); ok=[(i,v) for (i,_),v in zip(pick,d) if v]
                xi=np.array([i for i,_ in ok]); v=np.array([q for _,q in ok]); keep=(np.abs(v[:,2]-np.median(v[:,2]))<70)&(np.abs(v[:,1]-np.median(v[:,1]))<110); xi=xi[keep]; v=v[keep]; k=min(5,len(v)|1)
                m=np.stack([median_filter(v[:,j],k,mode="nearest") for j in range(3)],1); good=np.abs(v-m).max(1)<60; xi=xi[good]; v=v[good]
                al=np.arange(run[0][0],run[-1][0]+1); w=np.median(v[:,2]); s=[gaussian_filter1d(np.interp(al,xi,v[:,j]),7 if j<2 else 16,mode="nearest") for j in (0,1,2)]
                if clip=="c" and run[0][0]==2562: # LEAN: he tilts his head, so follow the top of it in the matte
                    h=[]
                    for _,f in run:
                        a=cv2.imread(f,cv2.IMREAD_UNCHANGED)[::4,::4,3]>150; t0=np.where(a.sum(1)>12)[0][0]; c0=np.where(a[t0:t0+3].any(0))[0].mean(); b=a[t0:t0+60,max(0,int(c0)-48):int(c0)+48]; h.append((np.where(b)[1].mean()*4+max(0,int(c0)-48)*4,t0*4))
                    h=np.array(h); h[57:]=h[56]; s=[gaussian_filter1d(h[:,0],11,mode="nearest"),gaussian_filter1d(h[:,1],9,mode="nearest")+.70*370,np.full(len(h),370.)]; print("lean",h[::12].round())
                for i,x,y,q in zip(al,*s): out[clip][int(i)]=[round(float(x),1),round(float(y-.70*q),1),round(float(q),1)]
                print(clip,run[0][0],run[-1][0],f"det {len(ok)}/{len(pick)} w={w:.0f} x {s[0].min():.0f}-{s[0].max():.0f} y {s[1].min():.0f}-{s[1].max():.0f}")
    json.dump(out,open(f"{R}/assets/track.json","w"))
