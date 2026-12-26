#!/usr/bin/env bash
# Everything the reels need that isn't in the repo, made from the three clips.
#   REELS=/some/dir web/film/reels/prep/prep.sh      with a.mp4, b.mp4, c.mp4 in $REELS/raw
# Needs ffmpeg, node, and Python with numpy, scipy, "opencv-python-headless<5", onnxruntime, pillow, soundfile.
# The footage stays in $REELS: this repo is public.
set -euo pipefail
: "${REELS:?set REELS to a working folder}"; export REELS; here=$(cd "$(dirname "$0")" && pwd); site="$here/../../../site"; P="${PYTHON:-python3}"; cd "$REELS"; mkdir -p work models assets/ui assets/three
rvm=models/rvm_resnet50_fp32.onnx; [ -f $rvm ] || curl -fsSL -o $rvm https://github.com/PeterL1n/RobustVideoMatting/releases/download/v1.0.0/rvm_resnet50_fp32.onnx
[ -f assets/three/three.module.js ] || (cd work && npm pack three@0.170.0 >/dev/null && tar xzf three-0.170.0.tgz && cp package/build/three.module.js ../assets/three/)
for c in asking came hobbies plans; do mkdir -p assets/ui/$c; ffmpeg -v error -y -i "$site/clip/$c.mp4" -vf fps=30 -q:v 2 assets/ui/$c/%04d.jpg; done
while read -r c a b; do $P "$here/matte.py" $c $a $b 4 </dev/null; done <<'R'
a 5.2 9.3
a 17.0 20.5
a 24.3 25.7
c 8.7 13.0
c 20.3 22.9
c 26.0 28.3
c 28.5 31.1
c 36.1 38.4
c 39.6 45.2
c 55.1 60.6
c 60.6 62.5
c 63.0 64.3
c 70.5 73.8
c 75.0 76.4
c 76.4 80.6
c 85.4 88.2
R
$P "$here/track.py"; $P "$here/clean.py"; $P "$here/plate.py"; ln -sfn "$REELS/work/fg2" assets/fg
for r in chores app; do node "$here/../render.js" $r --assets assets --frames work/first --stills 0 --cues assets/$r.cues.json; $P "$here/../sound.py" $r assets/$r.cues.json raw assets/$r.wav; done
echo "Now: node web/film/reels/render.js chores --assets $REELS/assets --out chores.mp4"
