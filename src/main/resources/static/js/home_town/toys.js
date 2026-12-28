// 과목 무대와 작은 3D 장식. 그리는 기계 하나가 보이는 칸만 차례로 그린다.
import * as THREE from '/vendor/three-r170/three.module.min.js';
const PI=Math.PI,cl=(v,a=0,b=1)=>Math.min(b,Math.max(a,v)),calm=matchMedia('(prefers-reduced-motion: reduce)').matches;
const M=(c,o={})=>new THREE.MeshLambertMaterial({color:c,...o});
const put=(p,g,m,x=0,y=0,z=0)=>{const q=new THREE.Mesh(g,m);q.position.set(x,y,z);p.add(q);return q};
const B=(w,h,d)=>new THREE.BoxGeometry(w,h,d),Sp=(r,a=32)=>new THREE.SphereGeometry(r,a,Math.round(a*.7));
const pic=(w,h,f)=>{const e=document.createElement('canvas');e.width=w;e.height=h;f(e.getContext('2d'),w,h);const t=new THREE.CanvasTexture(e);t.colorSpace=THREE.SRGBColorSpace;t.anisotropy=4;return t};
const glyph=(s,bg,fg)=>M('#fff',{map:pic(160,160,(x,w)=>{x.fillStyle=bg;x.fillRect(0,0,w,w);x.strokeStyle='#ffffff';x.lineWidth=10;x.strokeRect(8,8,w-16,w-16);x.fillStyle=fg;x.font='800 100px NanumSquareRound,"Malgun Gothic",sans-serif';x.textAlign='center';x.textBaseline='middle';x.fillText(s,w/2,w/2+6)})});
export const starGeo=(r=1,d=.32)=>{const s=new THREE.Shape();for(let i=0;i<10;i++){const a=PI/2+i*PI/5,q=i%2?r*.5:r;s[i?'lineTo':'moveTo'](Math.cos(a)*q,Math.sin(a)*q)}s.closePath();const g=new THREE.ExtrudeGeometry(s,{depth:d,bevelEnabled:true,bevelSize:r*.09,bevelThickness:r*.09,bevelSegments:3});g.translate(0,0,-d/2);return g};
const T={
 math(g){const c=['#27459f','#ffd84f','#e4684a','#1b7a65'];[[0,0,0],[1,0,0],[0,0,1],[0,1,0]].forEach(([x,y,z],i)=>{const q=put(g,B(.92,.92,.92),M(c[i]),x-.4,y-.5,z-.4);q.u=i});return t=>g.children.forEach((q,i)=>q.scale.setScalar(1+.05*Math.sin(t*2+i)))},
 science(g){put(g,Sp(.85),M('#f0a45a',{map:pic(64,128,(x,w,h)=>{['#ffe2b0','#f6b36c','#ffd394','#e88f55','#ffe2b0','#f2a767','#ffd394'].forEach((c,i)=>{x.fillStyle=c;x.fillRect(0,i*h/7,w,h/7+1)})})}));g.children[0].material.color.set('#fff');const r=put(g,new THREE.TorusGeometry(1.38,.13,12,64),M('#8ec7de'));r.rotation.x=PI/2;r.scale.z=.35;const m=put(g,Sp(.2,20),M('#fff'));g.rotation.z=.35;return t=>{m.position.set(Math.cos(t*1.3)*1.9,0,Math.sin(t*1.3)*1.9)}},
 social(g){put(g,Sp(1.05,48),M('#5fb9dc'));[[.3,.35,.55],[2.2,-.1,.62],[4.1,.45,.5],[5.2,-.5,.42],[1.3,-.75,.3]].forEach(([a,y,r])=>{const q=put(g,Sp(r,20),M('#6cc062'),Math.cos(a)*(1.05-r*.72)*Math.cos(y),Math.sin(y)*(1.05-r*.5),Math.sin(a)*(1.05-r*.72)*Math.cos(y))});const p=put(g,new THREE.ConeGeometry(.17,.42,16),M('#e4684a'),.1,1.25,.1);p.rotation.x=PI;put(g,Sp(.2,20),M('#e4684a'),.1,1.5,.1)},
 korean(g){[['ㄱ','#e4684a','#fff',-.62,-.45,0],['가','#ffd84f','#17223a',.52,-.45,.1],['말','#27459f','#fff',-.05,.6,0]].forEach(([s,b,f,x,y,z],i)=>{const q=put(g,B(1,1,1),glyph(s,b,f),x,y,z);q.rotation.y=(i-1)*.3})},
 english(g){[['A','#27459f','#fff',-.62,-.45,0],['B','#1b7a65','#fff',.52,-.45,.1],['C','#e4684a','#fff',-.05,.6,0]].forEach(([s,b,f,x,y,z],i)=>{const q=put(g,B(1,1,1),glyph(s,b,f),x,y,z);q.rotation.y=(1-i)*.3})},
 coin(g){const f=glyph('P','#ffd84f','#a86a00'),s=M('#e9a820');for(const [y,r]of[[-.75,.15],[-.42,-.2],[-.09,.1]]){put(g,new THREE.CylinderGeometry(1,1,.26,48),[s,M('#ffd84f'),s],Math.sin(r)*.6,y,0)}const c=put(g,new THREE.CylinderGeometry(.85,.85,.2,48).rotateX(PI/2),[s,f,f],0,.95,0);return t=>{c.rotation.y=t*1.6}},
 check(g){put(g,B(1.7,2.1,.16),M('#ffffff'));for(const y of[.6,.2,-.2])put(g,B(1.1,.12,.05),M('#b9c9d8'),0,y,.1);const c=new THREE.Group();g.add(c);c.position.set(.45,-.55,.3);const a=put(c,B(.2,.6,.18),M('#e4684a'),-.28,0,0);a.rotation.z=.8;const b=put(c,B(.2,1.15,.18),M('#e4684a'),.25,.2,0);b.rotation.z=-.6;return t=>c.scale.setScalar(1+.08*Math.sin(t*3))},
 bubble(g){const b=put(g,Sp(1.1),M('#fff'));b.scale.set(1.15,.8,.55);const k=put(g,new THREE.ConeGeometry(.28,.75,16),M('#fff'),-.5,-.95,0);k.rotation.z=2.75;const d=[-1,0,1].map(i=>put(g,Sp(.15,16),M('#17120f'),i*.46,0,.58));return t=>d.forEach((q,i)=>q.position.y=.12*Math.max(0,Math.sin(t*4-i*.8)))},
 pencil(g){g.rotation.z=-.5;const n=c=>M(c,{flatShading:true});put(g,new THREE.CylinderGeometry(.36,.36,1.7,6),n('#ffd84f'),0,.1,0);put(g,new THREE.CylinderGeometry(.36,.36,.36,24),M('#e4684a'),0,1.12,0);put(g,new THREE.ConeGeometry(.36,.62,6),n('#f3d3a8'),0,-1.06,0).rotation.x=PI;put(g,new THREE.ConeGeometry(.13,.23,6),M('#17223a'),0,-1.27,0).rotation.x=PI},
 play(g){put(g,B(2.3,1.55,.3),M('#17223a'));const p=put(g,new THREE.CylinderGeometry(.5,.5,.24,3),M('#ffd84f'),-.04,0,.2);p.rotation.set(PI/2,PI/2,0);return t=>p.scale.setScalar(1+.08*Math.sin(t*3))},
 star(g){put(g,starGeo(1.25),M('#ffc93a'))}};
const items=[];let R,raf=0,last=0;const big=720;
function item(cv,kind,img){const S=new THREE.Scene(),cam=new THREE.PerspectiveCamera(img?30:28,1,.1,60);S.add(new THREE.HemisphereLight(0xffffff,0xb6c4b0,2.2));const L=new THREE.DirectionalLight(0xfff3dc,2.3);L.position.set(-3,5,5);S.add(L);
 const toy=new THREE.Group(),in_=new THREE.Group();toy.add(in_);S.add(toy);const tick=T[kind](in_);const it={cv,x:cv.getContext('2d'),S,cam,toy,tick,img,vis:false,spin:0,vy:0,px:0,py:0,tx:0,ty:0,s0:Math.random()*6,win:0};
 if(img){ // 그림을 무대처럼 세운다: 아래쪽은 앞으로 휘어 바닥이 된다
  const g=new THREE.PlaneGeometry(6.4,3.6,1,36),p=g.attributes.position;for(let i=0;i<p.count;i++){const v=(p.getY(i)+1.8)/3.6;const b=Math.max(0,.34-v)/.34;p.setZ(i,b*b*1.5);p.setY(i,p.getY(i)+b*b*.28)}g.computeVertexNormals();
  const t=new THREE.TextureLoader().load(img,()=>{it.ready=1;paint(it,performance.now())});t.colorSpace=THREE.SRGBColorSpace;t.anisotropy=4;S.add(new THREE.Mesh(g,new THREE.MeshBasicMaterial({map:t})));
  put(S,B(6.4,3.3,.16),M('#ffffff'),0,.18,-.1);toy.position.set(1.75,-.72,1.55);toy.scale.setScalar(.72);
  const s=put(S,new THREE.CircleGeometry(.95,32).rotateX(-PI/2),new THREE.MeshBasicMaterial({color:'#0b1a18',transparent:true,opacity:.3,depthWrite:false}),1.75,-1.42,1.6);it.sh=s;
  it.st=[...Array(9)].map((_,i)=>{const q=put(S,starGeo(.17,.06),M('#ffd23f'));q.visible=false;q.a=i/9*2*PI;return q});cam.position.set(0,.5,8.6)}
 else{toy.position.y=.05;cam.position.set(0,.5,7);it.ready=1}
 const w=cv.parentElement;w.addEventListener('pointermove',e=>{const r=cv.getBoundingClientRect();it.tx=cl((e.clientX-r.left)/r.width*2-1,-1,1);it.ty=cl((e.clientY-r.top)/r.height*2-1,-1,1)});w.addEventListener('pointerleave',()=>it.tx=it.ty=0);
 cv.addEventListener('click',()=>{it.vy=9;go()});items.push(it);io.observe(cv);return it}
function paint(o,now,dt=0){if(!o.ready)return;const t=now/1000+o.s0,w=o.cv.clientWidth,h=o.cv.clientHeight,d=Math.min(devicePixelRatio||1,2,big/Math.max(w,h,1));const W=Math.round(w*d),H=Math.round(h*d);if(!W||!H)return;if(o.cv.width!==W||o.cv.height!==H){o.cv.width=W;o.cv.height=H}
 o.px+=(o.tx-o.px)*Math.min(1,dt*6);o.py+=(o.ty-o.py)*Math.min(1,dt*6);o.spin+=o.vy*dt;o.vy*=Math.exp(-dt*2);if(calm){o.spin=0;o.vy=0}
 const q=calm?0:t;o.toy.rotation.y=.35+Math.sin(q*.7)*.45+o.spin;const hop=Math.abs(Math.sin(cl(o.vy/9)*PI))*.35;const y=Math.sin(q*1.6)*.06+hop;
 if(o.img){o.toy.position.y=-.62+y;o.sh.scale.setScalar(1-hop*.5);const a=o.px*.26+Math.sin(q*.45)*.13;o.cam.position.set(Math.sin(a)*8.8,.55-o.py*.6,Math.cos(a)*8.8);o.cam.lookAt(0,.05,.2);
  if(o.win){const e=(now-o.win)/1300;o.st.forEach((s,i)=>{s.visible=e<1;const r=.5+2.3*(1-(1-e)**3);s.position.set(1.4+Math.cos(s.a)*r,-.3+Math.sin(s.a)*r*.8+e*.6-1.6*e*e,2);s.rotation.set(0,e*8,s.a+e*4);s.scale.setScalar(Math.max(.01,1.35*(1-e*e)))});if(e>=1)o.win=0}}
 else{o.toy.position.y=.05+y*1.3;o.cam.lookAt(0,0,0)}
 o.tick?.(q);o.cam.aspect=W/H;o.cam.updateProjectionMatrix();R.setViewport(0,0,W,H);R.setScissor(0,0,W,H);R.setScissorTest(true);R.clear();R.render(o.S,o.cam);o.x.clearRect(0,0,W,H);o.x.drawImage(R.domElement,0,big-H,W,H,0,0,W,H)}
const io=new IntersectionObserver(es=>{es.forEach(e=>{const o=items.find(i=>i.cv===e.target);o.vis=e.isIntersecting});go()},{rootMargin:'80px'});
const loop=n=>{raf=0;const on=items.filter(o=>o.vis);if(!on.length||document.hidden)return;raf=requestAnimationFrame(loop);if(n-last<30)return;const dt=Math.min(.06,(n-last)/1000);last=n;on.forEach(o=>paint(o,n,dt))};const go=()=>{if(!raf)raf=requestAnimationFrame(loop)};
export function startToys(){R=new THREE.WebGLRenderer({antialias:true,alpha:true,preserveDrawingBuffer:true});R.setPixelRatio(1);R.setSize(big,big,false);R.autoClear=false;document.addEventListener('visibilitychange',go);
 document.querySelectorAll('canvas[data-t]').forEach(c=>c.toy=item(c,c.dataset.t,c.dataset.img));go();
 return{win(c){c.toy.win=performance.now();c.toy.vy=11;go()}}}
