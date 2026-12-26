# Forced alignment of a given transcript to audio using CTC posteriors (Viterbi). Words may be Latin or Devanagari.
import os, sys, json, numpy as np, soundfile as sf, onnxruntime as ort
M=os.environ["REELS"]+"/models/sherpa-onnx-omnilingual-asr-1600-languages-300M-ctc-int8-2025-11-12"
so=ort.SessionOptions(); so.intra_op_num_threads=4
S=ort.InferenceSession(f"{M}/model.int8.onnx",so)
tok={}
for l in open(f"{M}/tokens.txt",encoding="utf8"):
    l=l.rstrip("\n"); s,i=l.rsplit(" ",1); tok[s]=int(i)
if len(sys.argv)==1:
    print([ (i.name,i.shape,i.type) for i in S.get_inputs()],[(o.name,o.shape) for o in S.get_outputs()],S.get_modelmeta().custom_metadata_map); print(list(tok.items())[:12],len(tok)); print({c:tok.get(c) for c in "aAजभ '"}); sys.exit()
spec=json.load(open(sys.argv[1])); out=[]
blank=tok.get("<s>",0) if "<blank>" not in tok else tok["<blank>"]
for sg in spec:
    x,sr=sf.read(os.environ["REELS"]+f"/work/{sg['clip']}.wav",dtype="float32")
    a,b=sg["a"],sg["b"]; x=x[int(a*sr):int(b*sr)]; x=(x-x.mean())/np.sqrt(x.var()+1e-7)
    lg=S.run(None,{S.get_inputs()[0].name:x[None].astype(np.float32)})[0][0]
    lp=lg-np.log(np.exp(lg-lg.max(-1,keepdims=True)).sum(-1,keepdims=True))-lg.max(-1,keepdims=True)
    T=len(lp); hop=(b-a)/T
    ids=[];own=[]
    for wi,(ph,_) in enumerate(sg["words"]):
        for ch in ph.lower():
            if ch in tok: ids.append(tok[ch]); own.append(wi)
            else: print("no token",repr(ch))
    L=len(ids)*2+1; st=[blank]*L
    for i,k in enumerate(ids): st[2*i+1]=k
    D=np.full((T,L),-1e9); B=np.zeros((T,L),int)
    D[0,0]=lp[0,st[0]]; D[0,1]=lp[0,st[1]]
    for t in range(1,T):
        for j in range(L):
            c=[D[t-1,j]]; 
            if j>0:c.append(D[t-1,j-1])
            if j>1 and j%2==1 and st[j]!=st[j-2]: c.append(D[t-1,j-2])
            k=int(np.argmax(c)); D[t,j]=c[k]+lp[t,st[j]]; B[t,j]=k
    j=L-1 if D[-1,L-1]>D[-1,L-2] else L-2; path=[]
    sc=D[-1,j]/T
    for t in range(T-1,-1,-1): path.append(j); j-=B[t,j]
    path=path[::-1]; W=[[None,None,0,0] for _ in sg["words"]]
    for t,j in enumerate(path):
        if j%2: 
            w=W[own[j//2]]; w[0]=t if w[0] is None else w[0]; w[1]=t; w[2]+=lp[t,st[j]]; w[3]+=1
    r=[dict(w=sg["words"][i][1],s=round(a+W[i][0]*hop,2),e=round(a+(W[i][1]+1)*hop,2),p=round(float(W[i][2]/W[i][3]),1)) for i in range(len(W))]
    out.append(dict(clip=sg["clip"],id=sg["id"],words=r)); print(sg["id"],round(sc,2)," ".join(f"{q['w']}[{q['s']}-{q['e']}|{q['p']}]" for q in r),flush=True)
json.dump(out,open(sys.argv[2],"w"),ensure_ascii=False,indent=0)
