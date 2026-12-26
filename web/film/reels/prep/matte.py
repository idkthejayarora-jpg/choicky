# Cuts the presenter out of a clip (Robust Video Matting, ResNet50): matte.py CLIP START END [threads]
# Writes work/fg/CLIP/FRAME.webp, frames counted at 30 fps from the start of the clip.
import sys, subprocess, numpy as np, onnxruntime as ort, os, time
from PIL import Image
clip,s,e=sys.argv[1],float(sys.argv[2]),float(sys.argv[3]); thr=int(sys.argv[4]) if len(sys.argv)>4 else 1
R=os.environ["REELS"]; od=f"{R}/work/fg/{clip}"; os.makedirs(od,exist_ok=True)
so=ort.SessionOptions(); so.intra_op_num_threads=thr
S=ort.InferenceSession(f"{R}/models/rvm_resnet50_fp32.onnx",so)
W,H=1920,1080
f0=int(round(s*30)); n=int(round((e-s)*30)); pre=24
st=max(0,f0-pre)
p=subprocess.Popen(["ffmpeg","-v","error","-ss",str(st/30),"-i",f"{R}/raw/{clip}.mp4","-vf","fps=30","-frames:v",str(f0-st+n),"-f","rawvideo","-pix_fmt","rgb24","-"],stdout=subprocess.PIPE)
rec=[np.zeros([1,1,1,1],np.float32)]*4; dr=np.array([0.35],np.float32); i=st; t0=time.time()
while True:
    b=p.stdout.read(W*H*3)
    if len(b)<W*H*3: break
    src=np.frombuffer(b,np.uint8).reshape(H,W,3)
    x=src.astype(np.float32).transpose(2,0,1)[None]/255
    fgr,pha,*rec=S.run(None,dict(src=x,r1i=rec[0],r2i=rec[1],r3i=rec[2],r4i=rec[3],downsample_ratio=dr))
    if i>=f0:
        a=pha[0,0]; a=np.clip((a-0.06)/0.88,0,1)
        f=np.where(a[...,None]>0.95,src,(np.clip(fgr[0].transpose(1,2,0),0,1)*255)).astype(np.uint8)
        im=np.dstack([f,(a*255).astype(np.uint8)])
        Image.fromarray(im,"RGBA").save(f"{od}/{i:05d}.webp",quality=90,method=1,exact=True)
    i+=1
print(clip,s,e,n,f"{time.time()-t0:.1f}s")
