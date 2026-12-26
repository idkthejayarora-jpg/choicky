# The street without him or anyone else: the median of the frames, with him masked out.
import sys, os, glob, json, numpy as np, cv2, subprocess
from scipy.ndimage import gaussian_filter1d
R=os.environ["REELS"]
def frame_rgb(clip,idx):
    p=subprocess.run(["ffmpeg","-v","error","-ss",str(idx/30),"-i",f"{R}/raw/{clip}.mp4","-frames:v","1","-f","rawvideo","-pix_fmt","bgr24","-"],capture_output=True).stdout
    return np.frombuffer(p,np.uint8).reshape(1080,1920,3)
for clip in "ac":
    fs=sorted(glob.glob(f"{R}/work/fg/{clip}/*.webp")); ids=[int(os.path.basename(f)[:5]) for f in fs]
    pick=ids[::max(1,len(ids)//26)]; ims=[];ms=[]
    for i in pick:
        a=cv2.imread(f"{R}/work/fg/{clip}/{i:05d}.webp",cv2.IMREAD_UNCHANGED)[...,3]; m=cv2.dilate((a>8).astype(np.uint8),np.ones((41,41)))
        ims.append(cv2.resize(frame_rgb(clip,i),(960,540),interpolation=cv2.INTER_AREA)); ms.append(cv2.resize(m,(960,540),interpolation=cv2.INTER_NEAREST))
    ims=np.array(ims).astype(np.float32); ms=np.array(ms); ims[ms>0]=np.nan
    med=np.nanmedian(ims,0); hole=np.isnan(med[...,0]).astype(np.uint8); med=np.nan_to_num(med).astype(np.uint8)
    out=cv2.inpaint(med,cv2.dilate(hole,np.ones((5,5))),9,cv2.INPAINT_TELEA); print(clip,len(ids),"hole",hole.mean())
    cv2.imwrite(f"{R}/assets/plate_{clip}.jpg",cv2.resize(out,(1920,1080),interpolation=cv2.INTER_CUBIC),[1,93])
