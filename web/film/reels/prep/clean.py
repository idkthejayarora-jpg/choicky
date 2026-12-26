# keep only him: refill holes in his silhouette, drop people walking behind
import os,glob,json,subprocess,sys,numpy as np,cv2
from multiprocessing import Pool
from scipy.ndimage import binary_fill_holes
R=os.environ["REELS"]; tr=json.load(open(f"{R}/assets/track.json")); W,H=1920,1080
yy,xx=np.mgrid[0:H,0:W].astype(np.float32)
def one(im,src,x,top,w,clip,i):
    a=im[...,3].copy(); rgb=im[...,:3]; cy=top+.70*w; chin=cy+.52*w; dx=(xx-x)/w; bad=np.zeros(a.shape,np.uint8)
    # Where someone walks behind him: on that side, past his head, only the hoodie is his.
    side=None
    if clip=="c" and 1226<=i<1262: side=((dx>(.52 if i<1242 else .46))|((i>=1243)&(dx>.33)&(yy>cy+.12*w)&(yy<chin)))&(yy<chin+1.1*w)
    if clip=="c" and 1262<=i<=1298: side=((dx<(-.52 if i>1272 else -.46))|((i<=1270)&(dx<-.405)&(yy>cy-.05*w)&(yy<chin)))&(yy<chin+1.1*w)
    if clip=="c" and 1118<=i<=1151: side=(dx>.72)&(yy<chin+1.1*w)
    if clip=="c" and 609<=i<=645: side=(dx<-.55)&(yy<chin+.6*w)
    if side is not None:
        hs=cv2.cvtColor(cv2.GaussianBlur(rgb,(0,0),1.5),cv2.COLOR_BGR2HSV); not_hoodie=(hs[...,1]>70)|(hs[...,2]<95)
        if 1243<=i<1262: not_hoodie&=(dx>.46)|((hs[...,1]>135)&((hs[...,0]>170)|(hs[...,0]<4)))
        if i<=645: yc=cv2.cvtColor(cv2.GaussianBlur(rgb,(0,0),4),cv2.COLOR_BGR2YCrCb).astype(int); not_hoodie=(yc[...,2]>yc[...,1]+1)|(hs[...,2]<85) # a blue shirt, and his own hand is there too
        m=cv2.morphologyEx((side&not_hoodie&(a>8)).astype(np.uint8),cv2.MORPH_OPEN,np.ones((5,5))); m=cv2.morphologyEx(m,cv2.MORPH_CLOSE,np.ones((25,25))); bad|=cv2.dilate(m,np.ones((9,9)))&side.astype(np.uint8)
    if clip=="c" and 1256<=i<=1267: bad|=((dx<-.415)&(yy>cy-.12*w)&(yy<cy+.28*w)).astype(np.uint8)
    b2=((a>12)&(bad==0)).astype(np.uint8)[::2,::2]; b2=cv2.morphologyEx(b2,cv2.MORPH_OPEN,np.ones((3,3))); n,lab,st,_=cv2.connectedComponentsWithStats(b2,connectivity=4); solid=a[::2,::2]>200; gone=np.zeros_like(b2)
    for k in range(1,n):
        ar=st[k,4]
        if ar<(4500 if side is not None else 1500): gone[lab==k]=1
        elif ar<40000 and solid[lab==k].mean()<.5: gone[lab==k]=1
    if gone.any(): bad|=cv2.resize(cv2.dilate(gone,np.ones((5,5))),(W,H),interpolation=cv2.INTER_NEAREST)
    if bad.any(): a=(a*(1-cv2.GaussianBlur(bad.astype(np.float32),(0,0),1.8))).astype(np.uint8)
    # Holes the matte left in the headphones: only ones closed in by him.
    s=np.pad(a[::2,::2]>150,((0,40),(0,0))); cols=np.where(a[-1,::2]>150)[0]
    if len(cols): s[H//2:,cols.min():cols.max()+1]=True
    f=binary_fill_holes(cv2.morphologyEx(s.astype(np.uint8),cv2.MORPH_CLOSE,np.ones((7,7)))>0)[:H//2]&((yy>chin+.05*w)&(np.abs(dx)<.62))[::2,::2]
    fk=cv2.GaussianBlur(cv2.resize(cv2.erode(f.astype(np.uint8),np.ones((3,3))).astype(np.float32),(W,H)),(0,0),1.5)[...,None]
    out=rgb*(1-fk)+src*fk; a=np.maximum(a,(fk[...,0]*255)).astype(np.uint8); return np.dstack([out.astype(np.uint8),a])
def run(job):
    cv2.setNumThreads(1); clip,ids=job; os.makedirs(f"{R}/work/fg2/{clip}",exist_ok=True)
    p=subprocess.Popen(["ffmpeg","-v","error","-threads","1","-ss",str(ids[0]/30),"-i",f"{R}/raw/{clip}.mp4","-vf","fps=30","-frames:v",str(len(ids)),"-f","rawvideo","-pix_fmt","bgr24","-"],stdout=subprocess.PIPE)
    for i in ids:
        b=p.stdout.read(W*H*3); q=f"{R}/work/fg/{clip}/{i:05d}.webp"; im=cv2.imread(q,cv2.IMREAD_UNCHANGED); src=np.frombuffer(b,np.uint8).reshape(H,W,3) if len(b)==W*H*3 else im[...,:3]
        cv2.imwrite(f"{R}/work/fg2/{clip}/{i:05d}.webp",one(im,src,*tr[clip][str(i)],clip,i),[cv2.IMWRITE_WEBP_QUALITY,92])
    return len(ids)
if __name__=="__main__":
    jobs=[]
    for clip in "ac":
        ids=[int(os.path.basename(f)[:5]) for f in sorted(glob.glob(f"{R}/work/fg/{clip}/*.webp"))]; cur=[]
        for i in ids:
            if cur and (i!=cur[-1]+1 or len(cur)>=60): jobs.append((clip,cur)); cur=[]
            cur.append(i)
        jobs.append((clip,cur))
    if len(sys.argv)>2: jobs=[j for j in jobs if j[0]==sys.argv[1] and int(sys.argv[2])<=j[1][0]<=int(sys.argv[3])] # ONLY these
    with Pool(4) as p: print(sum(p.imap_unordered(run,jobs)))
