# edit.json + align.json -> cues.json : each word with its time in the reel
import os, json
R=os.environ["REELS"]; D=os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
al=json.load(open(f"{R}/work/align.json")); ed=json.load(open(f"{D}/edit.json"))
out={}
for reel in ("chores","app"):
    segs=[]
    for clip,a,b,t in ed[reel]:
        ws=[(w["s"],w["e"],w["w"]) for s in al if s["clip"]==clip for w in s["words"] if w["s"]>=a-.03 and w["e"]<=b+.06]
        ws=sorted(set(ws)); segs.append(dict(clip=clip,a=a,b=b,t=t,words=[[w,round(s-a+t,3),round(e-a+t,3)] for s,e,w in ws]))
        print(reel,f"{t:.2f}-{t+b-a:.2f}"," ".join(f"{w}@{s-a+t:.2f}" for s,e,w in ws))
    out[reel]=segs
json.dump(out,open(f"{D}/cues.json","w"),ensure_ascii=False,separators=(",",":"))
