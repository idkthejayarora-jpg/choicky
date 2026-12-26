// The reels' stage. A real camera (three.js) moves through layers: the street, a canvas for graphics
// behind the presenter, the presenter cut out of the street, phones showing the app's own screens,
// a canvas in front. What the camera sees then goes through liquid glass: the lens in
// ../liquid-glass.js, bending the live picture instead of a still one, with a little frost so that
// captions read over anything.
//
// One unit is one pixel of the 1080 x 1920 frame on the plane z = 0. Every frame is a function of t.
import * as THREE from "/_a/three/three.module.js";
import { C, font, text, measure, clamp, lerp, seg, spring, rgba, rr } from "./draw.js";

export const W = 1080, H = 1920, FPS = 30, DIST = 2600;
THREE.ColorManagement.enabled = false;
const canvas = document.getElementById("gl");
export const renderer = new THREE.WebGLRenderer({ canvas, antialias: false, preserveDrawingBuffer: true, alpha: false });
renderer.outputColorSpace = THREE.LinearSRGBColorSpace; renderer.setPixelRatio(1); renderer.setSize(W, H, false); renderer.autoClear = false;
export const scene = new THREE.Scene();
const camera = new THREE.PerspectiveCamera((2 * Math.atan(H / 2 / DIST) * 180) / Math.PI, W / H, 50, 12000);
const rt = new THREE.WebGLRenderTarget(W, H, { samples: 4, generateMipmaps: true, minFilter: THREE.LinearMipmapLinearFilter, magFilter: THREE.LinearFilter, depthBuffer: false });

// ---------------------------------------------------------------- pictures
const cache = new Map();
export function load(url) {
  if (!cache.has(url)) cache.set(url, fetch(url).then((r) => { if (!r.ok) throw new Error(url); return r.blob(); }).then((b) => createImageBitmap(b, { premultiplyAlpha: "premultiply", colorSpaceConversion: "none" })));
  if (cache.size > 90) { const k = cache.keys().next().value; const old = cache.get(k); cache.delete(k); old.then((b) => b._keep || setTimeout(() => b.close(), 4000)); }
  return cache.get(url);
}
function tex(img, mips = true) {
  const t = new THREE.Texture(img); t.colorSpace = THREE.NoColorSpace; t.flipY = false; t.premultiplyAlpha = false; t.generateMipmaps = mips;
  t.minFilter = mips ? THREE.LinearMipmapLinearFilter : THREE.LinearFilter; t.magFilter = THREE.LinearFilter; t.anisotropy = 4; if (img) t.needsUpdate = true; return t;
}
/** Put a picture on a texture; storage is fixed-size, so a new size starts afresh. */
function put(t, im) { if (t.image && (t.image.width !== im.width || t.image.height !== im.height)) t.dispose(); t.image = im; t.needsUpdate = true; }
const VERT = `varying vec2 vUv; varying vec3 vN; varying vec3 vP; void main(){ vUv=vec2(uv.x,1.-uv.y); vN=normalize(normalMatrix*normal); vec4 p=modelViewMatrix*vec4(position,1.); vP=p.xyz; gl_Position=projectionMatrix*p; }`;
const mat = (frag, uniforms, o = {}) => new THREE.ShaderMaterial({ vertexShader: VERT, fragmentShader: `varying vec2 vUv; varying vec3 vN; varying vec3 vP;\n${frag}`, uniforms, transparent: true, depthTest: false, depthWrite: false, side: THREE.DoubleSide, blending: THREE.CustomBlending, blendSrc: THREE.OneFactor, blendDst: THREE.OneMinusSrcAlphaFactor, ...o });
const quad = new THREE.PlaneGeometry(1, 1);
/** From the top-left of the frame, in pixels, to the stage. */
export const at = (x, y, z = 0) => [x - W / 2, H / 2 - y, z];

// ---------------------------------------------------------------- layers
/** A canvas standing in the scene, redrawn every frame it's shown. */
export class Sheet {
  constructor({ pad = 0, z = 0, order = 0, res = 1 }) {
    const w = W + pad * 2, h = H + pad * 2 * (H / W); this.px = pad; this.py = pad * (H / W);
    this.cv = document.createElement("canvas"); this.cv.width = Math.round(w * res); this.cv.height = Math.round(h * res); this.c = this.cv.getContext("2d"); this.res = res;
    this.t = tex(this.cv, false); this.t.premultiplyAlpha = true; this.u = { t: { value: this.t }, a: { value: 1 } };
    this.m = new THREE.Mesh(quad, mat(`uniform sampler2D t; uniform float a; void main(){ gl_FragColor=texture2D(t,vUv)*a; }`, this.u));
    const k = (DIST - z) / DIST; this.m.scale.set(w * k, h * k, 1); this.m.position.z = z; this.m.renderOrder = order; scene.add(this.m);
  }
  begin() { const c = this.c; c.setTransform(1, 0, 0, 1, 0, 0); c.clearRect(0, 0, this.cv.width, this.cv.height); c.setTransform(this.res, 0, 0, this.res, this.px * this.res, this.py * this.res); c.globalAlpha = 1; return c; }
  end() { this.t.needsUpdate = true; }
  show(on) { this.m.visible = on; }
}

let far = null;
/** The street behind him, without him or the people walking by (plate.py), out of focus and lit as told. */
export class Street {
  constructor() {
    this.u = { t: { value: null }, lod: { value: 3 }, lum: { value: .5 }, tint: { value: new THREE.Color(1, 1, 1) }, off: { value: new THREE.Vector2(.455, .5) }, k: { value: 1 }, a: { value: 1 }, sat: { value: .7 }, floor_: { value: new THREE.Color(0, 0, 0) } };
    this.m = new THREE.Mesh(quad, mat(`uniform sampler2D t; uniform float lod,lum,k,a,sat; uniform vec3 tint,floor_; uniform vec2 off;
      void main(){ vec2 uv=clamp(off+(vUv-.5)*vec2(.3164,1.)*1.16/k,.004,.996); vec3 c=vec3(0.); float n=0.; for(int i=0;i<12;i++){ float g=float(i)*2.4; vec2 d=vec2(cos(g),sin(g)*1.78)*sqrt(float(i)/12.)*lod*.0022; c+=textureLod(t,uv+d,max(0.,lod-1.)).rgb; n+=1.; } c/=n;
      float l=dot(c,vec3(.3,.59,.11)); c=mix(vec3(l),c,sat); c=pow(c,vec3(1.18))*lum*tint; float v=smoothstep(1.25,.25,length((vUv-vec2(.5,.36))*vec2(1.1,1.25))); c*=mix(.25,1.,v)*(1.-smoothstep(.55,.86,vUv.y)*.85); vec2 fp=(vUv-vec2(.5,1.02))*vec2(1.0,1.9); c+=floor_*exp(-dot(fp,fp)*3.2); gl_FragColor=vec4(c*a,a); }`, this.u));
    const z = -900, k = (DIST - z) / DIST * 1.3; this.m.scale.set(W * k, H * k, 1); this.m.position.z = z; this.m.renderOrder = 0; scene.add(this.m); this.plates = {}; far = this.m;
  }
  async use(clip) { if (!this.plates[clip]) { const b = await load(`/_a/plate_${clip}.jpg`); b._keep = 1; this.plates[clip] = tex(b); } this.u.t.value = this.plates[clip]; }
}

/** The presenter, cut out (matte.py), held steady by track.json: his head's top centre sits at (x, y), `s` stage px per source px. */
export class Presenter {
  constructor(track) {
    this.track = track; this.t = tex(null); this.t.premultiplyAlpha = false;
    this.u = { t: { value: this.t }, a: { value: 1 }, exp: { value: 1 }, tint: { value: new THREE.Color(1, 1, 1) }, rim: { value: new THREE.Color(0, 0, 0) }, dir: { value: new THREE.Vector2(.006, -.004) }, fade: { value: new THREE.Vector2(.7, .98) }, sat: { value: .92 } };
    this.m = new THREE.Mesh(quad, mat(`uniform sampler2D t; uniform float a,exp_,sat; uniform vec3 tint,rim; uniform vec2 dir,fade;
      void main(){ vec4 s=texture2D(t,vUv); if(s.a<.002) discard; vec3 c=s.rgb/max(s.a,.001); float l=dot(c,vec3(.3,.59,.11)); c=mix(vec3(l),c,sat);
      c=mix(c,c*c*(3.-2.*c),.35); c=c*exp_*tint; c-=max(c-.82,0.)*.45;
      float near=1.-texture2D(t,vUv+dir).a, wide=1.-textureLod(t,vUv+dir*2.6,2.5).a; c+=rim*(near*.75+wide*.55)*(.35+l);
      float f=1.-smoothstep(fade.x,fade.y,vUv.y); c*=mix(.30,1.,f); float al=s.a*a*(1.-smoothstep(mix(fade.x,fade.y,.12),fade.y,vUv.y)); gl_FragColor=vec4(c*al,al); }`, { ...this.u, exp_: this.u.exp }));
    this.m.renderOrder = 20; scene.add(this.m); this.m.visible = false;
  }
  async show(clip, time, { x = 540, y = 190, s = 1.45, z = 0, alpha = 1, exp = .9, rot = 0, top = false, fade = [.76, 1] } = {}) {
    const f = Math.round(time * FPS), k = String(f).padStart(5, "0");
    const b = await load(`/_a/fg/${clip}/${k}.webp`); put(this.t, b);
    const [hx, hy, hw] = this.track[clip][f] || this.last || [880, 150, 390]; this.last = [hx, hy, hw]; s *= 390 / hw; // he leans in and out: his face stays one size
   
    if (top) y = Math.min(y, hy * s - 16); // he leaned out of the top of the shot: keep its edge out of ours
    const w = 1920 * s, h = 1080 * s, kz = (DIST - z) / DIST; this.m.scale.set(w * kz, h * kz, 1);
    this.m.position.set(...at(x + (960 - hx) * s, y + (540 - hy) * s, 0).map((v, i) => (i < 2 ? v * kz : z))); this.m.rotation.z = rot;
    this.u.a.value = alpha; this.u.exp.value = exp; this.u.fade.value.set(...fade); this.m.visible = alpha > .003;
    /** Where his face is on the stage, for graphics that go round it. */
    this.face = [x, y + .7 * hw * s]; return this.face;
  }
  hide() { this.m.visible = false; }
}

const ROUND = `float box(vec2 p, vec2 b, float r){ vec2 q=abs(p)-b+r; return length(max(q,0.))+min(max(q.x,q.y),0.)-r; }`;
/** A phone with the app on it. The screen shows real captures: frames of web/site/clip, or stills from web/site/img. */
export class Phone {
  constructor(order = 30) {
    this.g = new THREE.Group(); scene.add(this.g); const w = 680, h = 1470, B = 17, R = 98, D = 44;
    const s = new THREE.Shape(), x0 = -w / 2 - B, y0 = -h / 2 - B, x1 = -x0, y1 = -y0, r = R + B;
    s.moveTo(x0 + r, y0); s.lineTo(x1 - r, y0); s.absarc(x1 - r, y0 + r, r, -Math.PI / 2, 0); s.lineTo(x1, y1 - r); s.absarc(x1 - r, y1 - r, r, 0, Math.PI / 2); s.lineTo(x0 + r, y1); s.absarc(x0 + r, y1 - r, r, Math.PI / 2, Math.PI); s.lineTo(x0, y0 + r); s.absarc(x0 + r, y0 + r, r, Math.PI, Math.PI * 1.5);
    const geo = new THREE.ExtrudeGeometry(s, { depth: D, bevelEnabled: true, bevelThickness: 7, bevelSize: 6, bevelSegments: 4, curveSegments: 20 }); geo.translate(0, 0, -D - 8);
    this.ua = { value: 1 }; this.rim = { value: new THREE.Color(.92, .78, .64) };
    this.sh = new THREE.Mesh(quad, mat(`uniform float a; ${ROUND} void main(){ vec2 p=(vUv-.5)*vec2(1300.,2100.); float d=box(p-vec2(0.,30.),vec2(340.,735.),110.); float s=exp(-max(d,0.)/120.)*.75; gl_FragColor=vec4(0.,0.,0.,s*a); }`, { a: this.ua }));
    this.sh.scale.set(1300, 2100, 1); this.sh.position.z = -70; this.sh.renderOrder = order; this.g.add(this.sh);
    // The body needs depth against itself only, so it is drawn back faces first, then front.
    const bm = (side) => mat(`uniform float a; uniform vec3 rim; void main(){ vec3 n=normalize(vN); if(!gl_FrontFacing) n=-n; float e=pow(1.-abs(n.z),1.5); float l=max(dot(n,normalize(vec3(-.5,.7,.45))),0.), l2=max(dot(n,normalize(vec3(.8,.1,.35))),0.); vec3 c=vec3(.05,.048,.046)+rim*(l*l*.55+l2*l2*.35)*(.25+e)+vec3(.9)*pow(l,14.)*.5; gl_FragColor=vec4(c*a,a); }`, { a: this.ua, rim: this.rim }, { side });
    const b1 = new THREE.Mesh(geo, bm(THREE.BackSide)), b2 = new THREE.Mesh(geo, bm(THREE.FrontSide)); b1.renderOrder = order + 1; b2.renderOrder = order + 2; this.g.add(b1, b2);
    this.A = tex(null); this.Bt = tex(null);
    this.u = { A: { value: this.A }, B: { value: this.Bt }, mixv: { value: 0 }, a: this.ua, sheen: { value: -1 }, lum: { value: 1 }, sa: { value: 0 }, sb: { value: 0 }, tap: { value: new THREE.Vector4(0, 0, 0, 0) }, tint: { value: new THREE.Color(1, 1, 1) } };
    this.s = new THREE.Mesh(quad, mat(`uniform sampler2D A,B; uniform float mixv,a,sheen,lum,sa,sb; uniform vec4 tap; uniform vec3 tint; ${ROUND}
      void main(){ vec2 p=(vUv-.5)*vec2(680.,1470.); float d=box(p,vec2(340.,735.),98.); float m=clamp(.5-d,0.,1.);
      vec3 ca=texture2D(A,vUv+vec2(mixv*.3,sa)).rgb*(1.-mixv*.6), cb=texture2D(B,vec2(vUv.x-(1.-mixv),vUv.y+sb)).rgb; vec3 c=vUv.x>1.-mixv? cb: ca; c*=lum*tint;
      vec2 q=vUv*vec2(680.,1470.)-tap.xy; float rr=length(q); c+=vec3(1.,.96,.9)*(exp(-pow((rr-tap.z*150.)/9.,2.))*tap.w*.9+smoothstep(46.,30.,rr)*tap.w*(1.-tap.z)*.5);
      float s=vUv.x*.8+vUv.y*.45-sheen*1.9+.35; c+=vec3(1.,.95,.88)*exp(-s*s*60.)*.16; c+=vec3(.03)*smoothstep(-8.,0.,d);
      c=mix(c,vec3(.02),clamp(.5-(length(p-vec2(0.,-697.))-11.),0.,1.)); gl_FragColor=vec4(c*m*a,m*a); }`, this.u));
    this.s.scale.set(w, h, 1); this.s.position.z = 1.5; this.s.renderOrder = order + 3; this.g.add(this.s); this.g.visible = false;
  }
  /** `p` = {x, y, z, s, rx, ry, rz, a}, x and y from the frame's top left. `a`, `b` are picture URLs; `slide` 0..1 brings b in over a from the right, as the app does. */
  async show(p, a, { b = null, slide = 0, sheen = -1, lum = 1, tap = null, tint = null, sa = 0 } = {}) {
    const g = this.g; g.visible = (p.a ?? 1) > .003; if (!g.visible) return;
    g.position.set(...at(p.x, p.y, p.z || 0)); g.scale.setScalar(p.s ?? 1); g.rotation.set(p.rx || 0, p.ry || 0, p.rz || 0); this.ua.value = p.a ?? 1;
    const on = async (t, url) => { if (t._u === url) return; put(t, await load(url)); t._u = url; };
    await on(this.A, a); await on(this.Bt, b || a);
    this.u.mixv.value = slide; this.u.sheen.value = sheen; this.u.lum.value = lum; this.u.sa.value = sa; this.u.tap.value.set(...(tap || [0, 0, 0, 0])); this.u.tint.value.setRGB(...(tint || [1, 1, 1]));
  }
  hide() { this.g.visible = false; }
}
/** Frame `sec` of one of the site's clips of the app, or a still. */
export const clip = (name, sec, n) => `/_a/ui/${name}/${String(clamp(Math.round(sec * 30) + 1, 1, n)).padStart(4, "0")}.jpg`;
export const still = (name) => `/web/site/img/app-${name}.webp`;

/** A drawn card (a slip, a row) as an object of its own, with a soft shadow. Redrawn only when `key` changes. */
export class Card {
  constructor(w, h, order = 40, { shadow = .55, radius = 30 } = {}) {
    this.w = w; this.h = h; this.g = new THREE.Group(); scene.add(this.g); this.cv = document.createElement("canvas"); this.cv.width = w; this.cv.height = h; this.c = this.cv.getContext("2d");
    this.t = tex(this.cv); this.t.premultiplyAlpha = true; this.ua = { value: 1 }; this.lum = { value: 1 }; this.cut = { value: -1 }; const pw = w + 400, ph = h + 400;
    this.sh = new THREE.Mesh(quad, mat(`uniform float a,cut; ${ROUND} void main(){ if(${H}.-gl_FragCoord.y<cut) discard; vec2 p=(vUv-.5)*vec2(${pw}.,${ph}.); float d=box(p-vec2(0.,34.),vec2(${(w / 2).toFixed(1)},${(h / 2).toFixed(1)}),${radius.toFixed(1)}); gl_FragColor=vec4(0.,0.,0.,exp(-max(d,0.)/62.)*${shadow}*a); }`, { a: this.ua, cut: this.cut }));
    this.sh.scale.set(pw, ph, 1); this.sh.position.z = -20; this.sh.renderOrder = order; this.f = new THREE.Mesh(quad, mat(`uniform sampler2D t; uniform float a,lum,cut; void main(){ if(${H}.-gl_FragCoord.y<cut) discard; vec4 c=texture2D(t,vUv); c.rgb*=lum; gl_FragColor=c*a; }`, { t: { value: this.t }, a: this.ua, lum: this.lum, cut: this.cut }));
    this.f.scale.set(w, h, 1); this.f.renderOrder = order + 1; this.g.add(this.sh, this.f); this.g.visible = false; this.key = null;
  }
  order(n) { this.sh.renderOrder = n; this.f.renderOrder = n + 1; }
  show(p, key, draw) {
    const a = p.a ?? 1; this.g.visible = a > .003; if (!this.g.visible) return;
    if (key !== this.key) { this.key = key; this.c.setTransform(1, 0, 0, 1, 0, 0); this.c.clearRect(0, 0, this.w, this.h); draw(this.c); this.t.needsUpdate = true; }
    this.g.position.set(...at(p.x, p.y, p.z || 0)); this.g.scale.setScalar(p.s ?? 1); this.g.rotation.set(p.rx || 0, p.ry || 0, p.rz || 0); this.ua.value = a; this.lum.value = p.lum ?? 1; this.cut.value = p.cut ?? -1;
  }
  hide() { this.g.visible = false; }
}

/** The app's city map lying in the scene. `lit` is how far its lights have spread from `from` (map px); points are {x, y, c, r, on}. */
export class City {
  constructor(size, base, order = 5) {
    this.g = new THREE.Group(); scene.add(this.g); this.base = tex(base); this.base.premultiplyAlpha = true;
    this.lt = document.createElement("canvas"); this.lt.width = this.lt.height = size; this.lc = this.lt.getContext("2d"); this.ltx = tex(this.lt); this.ltx.premultiplyAlpha = true; this.size = size;
    this.u = { t: { value: this.base }, l: { value: this.ltx }, a: { value: 1 }, reach: { value: 2 }, from: { value: new THREE.Vector2(.5, .5) }, edge: { value: new THREE.Color(C.peach) } };
    this.m = new THREE.Mesh(quad, mat(`uniform sampler2D t,l; uniform float a,reach; uniform vec2 from; uniform vec3 edge; void main(){ float d=length(vUv-from); float on=smoothstep(reach,reach-.05,d); vec4 b=texture2D(t,vUv), g=texture2D(l,vUv); float ring=exp(-pow((d-reach)/.012,2.))*step(.001,reach)*smoothstep(1.1,.3,reach); vec4 c=b*on; c=g+c*(1.-g.a); c.rgb+=edge*ring*(.10+b.a*1.3); float v=smoothstep(.52,.2,length(vUv-.5)); gl_FragColor=c*a*v; }`, this.u));
    this.m.scale.set(size, size, 1); this.m.renderOrder = order; this.g.add(this.m); this.g.visible = false;
  }
  lights(draw) { this.lc.clearRect(0, 0, this.size, this.size); draw(this.lc); this.ltx.needsUpdate = true; }
  show(p, { reach = 2, from = [.5, .5] } = {}) { const a = p.a ?? 1; this.g.visible = a > .003; if (!this.g.visible) return; this.g.position.set(...at(p.x, p.y, p.z || 0)); this.g.scale.setScalar(p.s ?? 1); this.g.rotation.set(p.rx || 0, p.ry || 0, p.rz || 0); this.u.a.value = a; this.u.reach.value = reach; this.u.from.value.set(...from); }
  hide() { this.g.visible = false; }
}

// ---------------------------------------------------------------- glass
const MAX = 5;
const post = new THREE.ShaderMaterial({
  glslVersion: THREE.GLSL3, depthTest: false, depthWrite: false,
  uniforms: { s: { value: rt.texture }, over: { value: null }, n: { value: 0 }, rect: { value: Array.from({ length: MAX }, () => new THREE.Vector4()) }, look_: { value: Array.from({ length: MAX }, () => new THREE.Vector4()) }, zb: { value: 0 }, zc: { value: new THREE.Vector2(.5, .5) }, ca: { value: 0 }, flash: { value: new THREE.Vector4(.5, .5, 0, 0) }, flashC: { value: new THREE.Color(1, .95, .87) }, seed: { value: 0 }, light: { value: new THREE.Vector2(300, 200) }, fade: { value: 1 }, vig: { value: .5 }, sheen: { value: -1 } },
  vertexShader: `out vec2 v; void main(){ v=vec2(uv.x,1.-uv.y); gl_Position=vec4(position.xy,0.,1.); }`,
  // The lens is liquid-glass.js's glass(): same bend, rim, rainbow and highlight.
  fragmentShader: `precision highp float; in vec2 v; out vec4 o; uniform sampler2D s,over; uniform int n; uniform vec4 rect[${MAX}], look_[${MAX}]; uniform float zb,ca,seed,fade,vig,sheen; uniform vec2 zc,light; uniform vec4 flash; uniform vec3 flashC;
  const vec2 R=vec2(${W}.,${H}.);
  float sd(vec2 p, vec2 b, float r){ vec2 q=abs(p)-b+r; return length(max(q,0.))+min(max(q.x,q.y),0.)-r; }
  vec3 raw(vec2 p, float l){ vec2 u=p/R; return textureLod(s,vec2(u.x,1.-u.y),l).rgb; }
  float hash(vec2 p){ vec3 q=fract(vec3(p.xyx)*.1031); q+=dot(q,q.yzx+33.33); return fract((q.x+q.y)*q.z); }
  vec3 scene(vec2 p){ if(zb<.002&&ca<.002) return raw(p,0.); vec2 d=p-zc*R; vec3 c=vec3(0.); float w=0.; float j=hash(p+seed)*.9; for(int i=0;i<14;i++){ float f=(float(i)+j)/14.-.5; float k=1.+f*zb; vec3 a=raw(zc*R+d*k,0.); if(ca>.002){ a.r=raw(zc*R+d*(k+ca*.02),0.).r; a.b=raw(zc*R+d*(k-ca*.02),0.).b; } c+=a; w+=1.; } return c/w; }
  vec3 frost(vec2 p, float r){ if(r<.4) return raw(p,0.); vec3 c=vec3(0.); float j=hash(p)*6.283; for(int i=0;i<16;i++){ float g=float(i)*2.39996+j; c+=raw(p+vec2(cos(g),sin(g))*r*sqrt((float(i)+.5)/16.),log2(r*.4+1.)); } return c/16.; }
  vec3 glass(vec2 p, vec2 c, vec2 h, float r, float d, vec4 k){
    vec2 q=p-c; float dist=-d, rim=max(4.,min(46.,min(h.x,h.y)*.9)), t=clamp(dist/rim,0.,1.), m=1.-sqrt(max(0.,1.-(1.-t)*(1.-t))); float sr=min(max(r,rim*1.2),min(h.x,h.y));
    vec2 nn=vec2(sd(q+vec2(1.,0.),h,sr)-sd(q-vec2(1.,0.),h,sr),sd(q+vec2(0.,1.),h,sr)-sd(q-vec2(0.,1.),h,sr)); nn/=max(length(nn),1e-4);
    vec2 off=-nn*m*rim*1.9, at=c+q/1.07; float fr=mix(1.5,k.y,smoothstep(.0,.85,t)); vec3 col=vec3(frost(at+off*.76,fr).r,frost(at+off,fr).g,frost(at+off*1.24,fr).b)*1.03+.012;
    col-=max(col-.5,0.)*.72; float l=dot(col,vec3(.3,.59,.11)); col=mix(vec3(l),col,1.35); col=mix(col,vec3(.045,.043,.042)+col*.2,k.x*smoothstep(0.,.55,t));
    vec2 L=normalize(light-c); float edge=exp(-dist/1.6), band=exp(-dist/(rim*.34)); float s1=pow(max(dot(nn,L),0.),4.), s2=pow(max(dot(nn,-L),0.),5.)*.5; col+=(s1+s2)*(edge*1.1+band*.28); col+=edge*.16;
    float top=smoothstep(h.y,-h.y*1.1,q.y); col+=vec3(1.,.97,.93)*top*top*.045; float sh=(q.x/h.x)*.5+.5-(q.y/h.y)*.06-sheen; col+=vec3(1.,.96,.9)*exp(-sh*sh*90.)*.22*step(-.5,sheen); return col; }
  void main(){ vec2 p=v*R; vec3 c=scene(p); float shade=0.; int hit=-1; float hd=1e9;
    for(int i=0;i<${MAX};i++){ if(i>=n) break; vec2 h=rect[i].zw*.5, m=rect[i].xy+h; float r=min(look_[i].z,min(h.x,h.y)), d=sd(p-m,h,r); shade=max(shade,exp(-max(sd(p-m-vec2(0.,20.),h,r),0.)/34.)*step(0.,d)*look_[i].w); if(d<hd){hd=d;hit=i;} }
    c*=1.-.5*shade; if(hit>=0&&hd<1.){ vec2 h=rect[hit].zw*.5, m=rect[hit].xy+h; c=mix(c,glass(p,m,h,min(look_[hit].z,min(h.x,h.y)),hd,look_[hit]),clamp(.5-hd,0.,1.)*look_[hit].w); }
    vec4 t=texture(over,vec2(v.x,v.y)); float vg=smoothstep(1.18,.42,length((v-.5)*vec2(.92,1.12))); c*=mix(1.,vg,vig);
    c=t.rgb+c*(1.-t.a); if(flash.z>.001){ float d=length((v-flash.xy)*vec2(1.,1.78)); c+=flashC*flash.z*(exp(-d*d*4.)*.8+.35*flash.w); }
    c+=(hash(p+seed*17.)-.5)*.022; o=vec4(c*fade,1.); }`,
});
const over = document.createElement("canvas"); over.width = W; over.height = H; const oc = over.getContext("2d");
const overT = new THREE.CanvasTexture(over); overT.flipY = false; overT.generateMipmaps = false; overT.minFilter = THREE.LinearFilter; overT.colorSpace = THREE.NoColorSpace; overT.premultiplyAlpha = true; post.uniforms.over.value = overT;
const postScene = new THREE.Scene(); postScene.add(new THREE.Mesh(new THREE.PlaneGeometry(2, 2), post)); const postCam = new THREE.Camera();
const U = post.uniforms;

/** Everything that sits on the picture rather than in it. Reset every frame. */
export const fx = {
  c: oc, panes: [],
  reset(t) { oc.setTransform(1, 0, 0, 1, 0, 0); oc.clearRect(0, 0, W, H); oc.globalAlpha = 1; this.panes = []; U.zb.value = 0; U.ca.value = 0; U.flash.value.set(.5, .5, 0, 0); U.flashC.value.setRGB(1, .95, .87); U.fade.value = 1; U.vig.value = .5; U.seed.value = Math.round(t * FPS) % 211; U.sheen.value = -1; U.light.value.set(300, 200); },
  /** A pane of glass, x and y its centre. `dark` is how much it's tinted, `frost` how far it blurs. */
  pane(x, y, w, h, { r = h / 2, dark = .55, frost = 13, a = 1 } = {}) { if (w > 6 && h > 6 && a > .01) this.panes.push([x - w / 2, y - h / 2, w, h, dark, frost, r, a]); },
  flash(x, y, k, all = 1, col = null) { if (k > U.flash.value.z) { U.flash.value.set(x / W, y / H, k, all); if (col) U.flashC.value.set(col); } },
  zoomBlur(k, x = W / 2, y = 760) { U.zb.value = k; U.zc.value.set(x / W, y / H); }, split(k) { U.ca.value = k; }, fade(k) { U.fade.value = k; }, sheen(k) { U.sheen.value = k; }, light(x, y) { U.light.value.set(x, y); },
};

// ---------------------------------------------------------------- captions
/**
 * Captions on one pane of glass in the middle of the frame. `lines` are [{words: [[text, from, to]], out}], from
 * caption(). Words wait dim, come up as they're said, and keep the light while they're being said. The pane
 * flows from the width of one line to the next, and closes when nobody is speaking.
 */
export class Captions {
  constructor(lines, { y = 1015, size = 86, accent = C.peach, max = 990 } = {}) {
    Object.assign(this, { lines, y, accent, max }); const c = oc; if (lines[0].in < .5) lines[0].in = -1; // open on the first frame: it's the one people see before it plays
   
    for (const l of lines) {
      let s = l.size || size; const width = () => { l.x = []; let x = 0; for (const [w] of l.words) { const m = measure(c, w, s, 700, undefined, -.03); l.x.push([x, m]); x += m + s * .27; } return x - s * .27; };
      let w = width(); if (w > max - 96) { s *= (max - 96) / w; w = width(); } l.s = s; l.w = w;
    }
  }
  draw(t, { dy = 0, dx = 0 } = {}) {
    const L = this.lines; let i = -1; for (let k = 0; k < L.length; k++) if (t >= L[k].in - .12) i = k; if (i < 0) return;
    const l = L[i], prev = L[i - 1], open = prev && l.in - prev.out < .5, t0 = l.in - .12, end = L[i + 1] && L[i + 1].in - l.out < .5 ? 1e9 : l.out;
    const p = spring(t, t0, 3.0, .7), shut = seg(t, end, end + .2, "in"); if (shut >= 1) return;
    const w0 = open ? prev.w + 112 : 130, w = lerp(lerp(w0, l.w + 112, p), 100, shut), h = 164 * (open ? 1 + .05 * Math.sin(Math.PI * clamp((t - t0) / .22)) : .55 + .45 * p) * (1 - .35 * shut), a = open ? 1 - shut : clamp((t - t0) / .1) * (1 - shut), y = this.y + dy, x = W / 2 + dx;
    fx.pane(x, y, w, h, { r: Math.min(62, h / 2), dark: .6, frost: 15, a }); const c = oc; c.save(); c.globalAlpha = a;
    rr(c, x - w / 2 + 8, y - h / 2, w - 16, h, 50); c.clip();
    const pop = 1 + .06 * (1 - clamp((t - t0) / .18)); c.translate(x, y); c.scale(pop, pop);
    l.words.forEach(([s, a0, b0], k) => {
      const [wx, wm] = l.x[k], on = Math.max(i ? 0 : .8 - t * 2, clamp((t - a0 + .05) / .09)), said = clamp((t - b0 - .05) / .16), hot = on * (1 - said); const lift = Math.sin(Math.PI * clamp((t - a0 + .05) / .24)) * 7;
      c.save(); c.translate(wx - l.w / 2 + wm / 2, l.s * .35 - lift); const k2 = 1 + .055 * hot; c.scale(k2, k2); c.shadowColor = hot > .05 ? rgba(this.accent, .55 * hot) : "rgba(0,0,0,.45)"; c.shadowBlur = hot > .05 ? 26 : 10;
      const key = l.key && l.key.includes(k); text(c, s, 0, 0, { size: l.s, w: 700, track: -.03, align: "center", color: key ? this.accent : mixc(C.label, this.accent, hot), alpha: (key ? .58 : .46) + (key ? .42 : .54) * on }); c.restore();
    }); c.restore();
  }
}
const mixc = (a, b, k) => { const p = (h) => [1, 3, 5].map((i) => parseInt(h.slice(i, i + 2), 16)), A = p(a), B = p(b); return `rgb(${A.map((v, i) => Math.round(lerp(v, B[i], k))).join(",")})`; };
/**
 * Splits what was said into lines. `script` has one string per piece of speech: words in the order they're
 * said, "/" between lines, "~" for a word that isn't shown, *stars* on the ones that matter.
 */
export function caption(segs, script) {
  const lines = []; script.forEach((s, i) => {
    let k = 0, cur = null; const ws = segs[i].words;
    for (const tok of s.split(/\s+/)) {
      if (tok === "/") { cur = null; continue; } const w = ws[k++]; if (!w) throw new Error(`piece ${i}: more words than were said, at "${tok}"`); if (tok === "~") continue;
      if (!cur) { cur = { words: [], key: [], in: w[1] }; lines.push(cur); } if (tok.startsWith("*")) cur.key.push(cur.words.length); cur.words.push([tok.replace(/\*/g, "").replace(/_/g, " "), w[1], w[2]]); cur.out = w[2] + .12;
    } if (k !== ws.length) throw new Error(`piece ${i}: ${ws.length} words said, ${k} written`);
  }); return lines;
}
/** A line nobody says: it comes up quickly, a word at a time. */
export const card = (s, a, b, o = {}) => { const w = s.split(" "), d = Math.min(.11, .5 / w.length); return { words: w.map((x, i) => [x.replace(/\*/g, "").replace(/_/g, " "), a + i * d, a + i * d + d]), key: w.map((x, i) => (x.startsWith("*") ? i : -1)).filter((i) => i >= 0), in: a, out: b, ...o }; };

// ---------------------------------------------------------------- camera
/** A camera key that pushes in on a frame point and leaves it where it is. */
export const on = (ax, ay, z, roll = 0, ox = 0, oy = 0) => [ax + (W / 2 - ax) / z, ay + (H / 2 - ay) / z, z, roll, ox, oy];
/** [x, y, zoom, roll, orbitX, orbitY]: looks at frame point (x, y), dollied in by `zoom`; the orbit swings round it, in radians. */
export function look(t, [x, y, zoom, roll = 0, ox = 0, oy = 0], shake = 0) {
  const n = (s, f) => Math.sin(t * f + s) * .6 + Math.sin(t * f * 2.3 + s * 2.1) * .4, hx = n(1, 1.3) * 5 + n(5, 31) * shake * 16, hy = n(3, 1.1) * 6 + n(8, 37) * shake * 16;
  const [px, py] = at(x + hx, y + hy), d = DIST / zoom; camera.up.set(Math.sin(roll + n(4, .9) * .003 + n(2, 29) * shake * .012), Math.cos(roll), 0);
  camera.position.set(px + Math.sin(oy) * d, py + Math.sin(ox) * d, Math.cos(oy) * Math.cos(ox) * d); camera.lookAt(px, py, 0); camera.updateMatrixWorld();
  if (far) far.position.set(px * .8, py * .8, far.position.z); // it's a long way off, so it hardly moves, and its edges never show
}
const v3 = new THREE.Vector3();
/** Where a stage point lands in the frame, in pixels. */
export function project(x, y, z = 0) { v3.set(...at(x, y, z)).project(camera); return [(v3.x * .5 + .5) * W, (.5 - v3.y * .5) * H]; }

export function render() {
  fx.panes.slice(0, MAX).forEach((p, i) => { U.rect.value[i].set(p[0], p[1], p[2], p[3]); U.look_.value[i].set(p[4], p[5], p[6], p[7]); }); U.n.value = Math.min(MAX, fx.panes.length); overT.needsUpdate = true;
  renderer.setRenderTarget(rt); renderer.setClearColor(0x0a0a09, 1); renderer.clear(); renderer.render(scene, camera); renderer.setRenderTarget(null); renderer.clear(); renderer.render(postScene, postCam);
}
