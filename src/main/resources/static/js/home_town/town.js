// 평평한 지도가 3D 마을로 솟는 첫 화면. 건물 하나가 메뉴 하나다.
import {THREE,makeCodi,SHARED} from './codi.js';
import {starGeo} from './toys.js';
import {TAPS,PLAIN,pose,step,walk} from './moves.js';
// 한 장 그리는 데 평균 0.07초(초당 약 14장)보다 오래 걸리면 느린 기기로 본다
export const SLOW_FRAME=.07;
const PI=Math.PI,cl=(v,a=0,b=1)=>Math.min(b,Math.max(a,v)),sm=v=>{v=cl(v);return v*v*(3-2*v)},mix=(a,b,k)=>a+(b-a)*k;
const back=v=>{v=cl(v);const c=1.5,x=v-1;return 1+(c+1)*x*x*x+c*x*x};
const calm=matchMedia('(prefers-reduced-motion: reduce)').matches;
export const PLACES={
 study:{x:-7.6,z:-4.6,w:4.4,d:3.4,h:4.2,c:'#f6f1e4',r:'#27459f'},
 parent:{x:0,z:-9,w:4,d:3.2,h:6.2,c:'#fbe3d2',r:'#e4684a'},
 lecture:{x:7.6,z:-4.8,w:4.6,d:3.4,h:4.8,c:'#eef0fb',r:'#17342d'},
 student:{x:-7,z:4.2,w:4.2,d:3.2,h:3,c:'#fdf0c4',r:'#e9a820'},
 teacher:{x:7.2,z:4,w:4.2,d:3.2,h:3.4,c:'#dff0e6',r:'#1b7a65'}};
export function startTown(box,labels,onPick){
 const cv=document.createElement('canvas');const R=new THREE.WebGLRenderer({canvas:cv,antialias:true,alpha:true});
 cv.setAttribute('aria-hidden','true');box.prepend(cv);R.setPixelRatio(Math.min(devicePixelRatio||1,2));R.shadowMap.enabled=true;R.shadowMap.type=THREE.PCFSoftShadowMap;
 const S=new THREE.Scene(),cam=new THREE.PerspectiveCamera(26,1,1,300);
 S.add(new THREE.HemisphereLight(0xffffff,0xa9c9a4,2.1));
 const sun=new THREE.DirectionalLight(0xfff1d6,2.5);sun.position.set(-14,22,14);sun.castShadow=true;sun.shadow.mapSize.set(1536,1536);Object.assign(sun.shadow.camera,{left:-19,right:19,top:19,bottom:-19,near:1,far:70});sun.shadow.bias=-.0006;sun.shadow.normalBias=.04;S.add(sun);
 const M=(c,o={})=>new THREE.MeshLambertMaterial({color:c,...o});
 const put=(p,g,m,x=0,y=0,z=0,sh=1)=>{const q=new THREE.Mesh(g,m);q.position.set(x,y,z);q.castShadow=!!sh;q.receiveShadow=true;p.add(q);return q};
 const Bx=(w,h,d)=>new THREE.BoxGeometry(w,h,d);
 // 땅: 풀밭, 강, 길
 put(S,new THREE.CylinderGeometry(14.6,14,1.1,96),[M('#c79a6b'),M('#a9d99b'),M('#a77a50')],0,-.55,0,0);
 const flat=(shape,c,y)=>{const g=new THREE.ShapeGeometry(shape,40);g.rotateX(-PI/2);return put(S,g,M(c),0,y,0,0)};
 const strip=(pts,w)=>{const c=new THREE.CatmullRomCurve3(pts.map(([x,z])=>new THREE.Vector3(x,0,z))),n=70,a=[],b=[];for(let i=0;i<=n;i++){const p=c.getPoint(i/n),t=c.getTangent(i/n);a.push([p.x-t.z*w,p.z+t.x*w]);b.unshift([p.x+t.z*w,p.z-t.x*w])}const s=new THREE.Shape();[...a,...b].forEach(([x,z],i)=>i?s.lineTo(x,-z):s.moveTo(x,-z));s.curve=c;return s};
 const inR=(x,z)=>Math.sqrt(Math.max(0,14.5*14.5-x*x));
 const river=strip([[-11.6,8.6],[-6,8.7],[0,10.2],[6,8.8],[11.6,8.6]],1.05);flat(river,'#5fb9dc',.03);
 const ring=new THREE.Shape();ring.absellipse(0,0,5.4,4.7,0,PI*2);const hole=new THREE.Path();hole.absellipse(0,0,4.2,3.5,0,PI*2);ring.holes.push(hole);flat(ring,'#fbf4e2',.045);
 const RD=[[[-4.6,-1.6],[-7.6,-2.4]],[[0,-4],[0,-7.2]],[[4.6,-1.6],[7.6,-2.6]],[[-4.4,2],[-7,2.2]],[[4.4,2],[7.2,2]]];
 RD.forEach(([a,b])=>flat(strip([a,[(a[0]+b[0])/2,(a[1]+b[1])/2],b],.55),'#fbf4e2',.04));
 const plaza=new THREE.Shape();plaza.absellipse(0,0,2.5,2.2,0,PI*2);flat(plaza,'#f7d98a',.05);
 const glint=[...Array(9)].map((_,i)=>{const q=put(S,Bx(.9,.02,.07),new THREE.MeshBasicMaterial({color:'#d9f4ff',transparent:true}),0,.06,0,0);q.receiveShadow=false;q.u=i/9;q.s=(i%3-1)*.5;return q});
 // 창문 그림
 const wall=(w,h,c)=>{const k=64,e=document.createElement('canvas');e.width=w*k;e.height=h*k;const x=e.getContext('2d');x.fillStyle=c;x.fillRect(0,0,e.width,e.height);const nx=Math.round(w/1.05),ny=Math.max(1,Math.floor((h-.5)/1.15)),cw=e.width/nx,ch=1.15*k;
  for(let i=0;i<nx;i++)for(let j=0;j<ny;j++){const X=i*cw+cw*.22,Y=j*ch+ch*.28;x.fillStyle='#ffffff';x.fillRect(X-4,Y-4,cw*.56+8,ch*.56+8);x.fillStyle=(i*7+j*5)%3?'#8ec7de':'#ffd978';x.fillRect(X,Y,cw*.56,ch*.56);x.fillStyle='rgba(255,255,255,.45)';x.fillRect(X,Y,cw*.2,ch*.56)}
  const t=new THREE.CanvasTexture(e);t.colorSpace=THREE.SRGBColorSpace;t.anisotropy=4;return new THREE.MeshLambertMaterial({map:t})};
 const grow=[];const spot=(x,z,delay)=>{const g=new THREE.Group();g.position.set(x,.02,z);S.add(g);grow.push({g,d:delay});return g};
 const icon={
  study(g,y){for(const s of[-1,1]){const q=put(g,Bx(1.5,.16,1.5),M('#ffffff'),s*.7,y+.55,0);q.rotation.z=s*.32;const c=put(g,Bx(1.6,.1,1.6),M('#e4684a'),s*.72,y+.43,0);c.rotation.z=s*.32}},
  lecture(g,y){put(g,Bx(2.6,1.7,.25),M('#17223a'),0,y+1.05,0);const t=put(g,new THREE.CylinderGeometry(.52,.52,.2,3),M('#ffd84f'),0,y+1.05,.2);t.rotation.set(PI/2,PI/2,0)},
  student(g,y){const p=new THREE.Group();p.position.set(0,y+1.15,0);p.rotation.z=-.5;g.add(p);put(p,new THREE.CylinderGeometry(.27,.27,1.7,6),M('#ffd84f'));put(p,new THREE.ConeGeometry(.27,.5,6),M('#f3d3a8'),0,-1.1,0).rotation.x=PI;put(p,new THREE.CylinderGeometry(.27,.27,.3,6),M('#e4684a'),0,1,0)},
  teacher(g,y){const a=put(g,Bx(.34,1,.34),M('#27459f'),-.5,y+.75,0);a.rotation.z=.8;const b=put(g,Bx(.34,2,.34),M('#27459f'),.42,y+1.12,0);b.rotation.z=-.62},
  parent(g,y){const b=put(g,new THREE.SphereGeometry(1,32,20),M('#ffffff'),0,y+1.15,0);b.scale.set(1.25,.82,.6);const c=put(g,new THREE.ConeGeometry(.3,.7,16),M('#ffffff'),-.45,y+.35,0);c.rotation.z=2.8;for(const s of[-1,0,1])put(g,new THREE.SphereGeometry(.13,12,10),M('#e4684a'),s*.42,y+1.15,.6)}};
 for(const [id,p]of Object.entries(PLACES)){const g=spot(p.x,p.z,.35+.14*Object.keys(PLACES).indexOf(id));p.g=g;const f=wall(p.w,p.h,p.c),s=wall(p.d,p.h,p.c),t=M(p.r);
  const b=put(g,Bx(p.w,p.h,p.d),[s,s,t,t,f,f],0,p.h/2,0);b.userData.id=id;put(g,Bx(p.w+.35,.32,p.d+.35),t,0,p.h+.16,0).userData.id=id;put(g,Bx(.95,1.05,.1),M(p.r),0,.53,p.d/2+.04).userData.id=id;put(g,Bx(1.5,.14,.7),M('#ffffff'),0,1.16,p.d/2+.3);icon[id](g,p.h+.3)}
 // 작은 집과 나무
 [[-11.3,-.6,'#fff','#e4684a'],[11.4,-.4,'#fff','#27459f'],[-4.4,-10.4,'#fff6df','#1b7a65'],[4.6,-10.6,'#fff6df','#e9a820'],[-3.3,-7.6,'#fff','#27459f'],[3.6,-7.4,'#fff','#e4684a'],[-10.8,-8,'#fff6df','#e9a820'],[11,-7.6,'#fff','#1b7a65'],[10.9,6.3,'#fff','#e4684a'],[-10.9,6.2,'#fff','#27459f']].forEach(([x,z,a,b],i)=>{const g=spot(x,z,.75+i*.05);g.rotation.y=(i%3-1)*.25;put(g,Bx(1.5,1.1,1.3),M(a),0,.55,0);const r=put(g,new THREE.ConeGeometry(1.25,.85,4),M(b),0,1.5,0);r.rotation.y=PI/4;put(g,Bx(.34,.5,.05),M(b),0,.25,.67)});
 let sd=7;const rnd=()=>(sd=(sd*16807)%2147483647)/2147483647;const trees=[];
 const free=(x,z)=>Math.hypot(x,z)<13.6&&Math.hypot(x/6.3,z/5.6)>1&&!(z>7&&z<11.6)&&Object.values(PLACES).every(p=>Math.abs(x-p.x)>p.w/2+.9||Math.abs(z-p.z)>p.d/2+1.5)&&grow.every(o=>Math.hypot(x-o.g.position.x,z-o.g.position.z)>1.5)&&trees.every(o=>Math.hypot(x-o.x,z-o.z)>1.05);
 for(let i=0;i<900&&trees.length<46;i++){const x=(rnd()-.5)*28,z=(rnd()-.5)*28;if(free(x,z))trees.push({x,z,s:.75+rnd()*.55,k:rnd()})}
 const trunk=new THREE.InstancedMesh(new THREE.CylinderGeometry(.09,.13,.7,8),M('#8a5a36'),46),crown=new THREE.InstancedMesh(new THREE.IcosahedronGeometry(.62,2),M('#ffffff'),46);[trunk,crown].forEach(m=>{m.castShadow=m.receiveShadow=true;m.count=trees.length;m.frustumCulled=false;S.add(m)});trees.forEach((o,i)=>crown.setColorAt(i,new THREE.Color(['#4fae5c','#6cc062','#f2a9b8','#3f9a63'][Math.floor(o.k*4)])));
 const mt=new THREE.Matrix4(),qt=new THREE.Quaternion(),eu=new THREE.Euler();
 // 자동차와 구름
 const cars=['#e4684a','#27459f','#ffd84f'].map((c,i)=>{const g=new THREE.Group();S.add(g);put(g,Bx(.85,.28,.45),M(c),0,.25,0);put(g,Bx(.45,.24,.4),M('#fff'),-.03,.5,0);g.u=i/3;return g});
 const clouds=[[-9,8.6,-7,1],[8,9.8,-9,1.25],[1,10.6,-13,.9]].map(([x,y,z,s])=>{const g=new THREE.Group();g.position.set(x,y,z);g.scale.setScalar(s);S.add(g);const m=new THREE.MeshLambertMaterial({color:'#fff',emissive:'#9fb7bd',transparent:true});[[0,0,1],[1,-.15,.75],[-1,-.2,.7],[.4,.45,.7]].forEach(([a,b,r])=>{const q=new THREE.Mesh(new THREE.SphereGeometry(r,20,14),m);q.position.set(a,b,0);q.scale.y=.75;g.add(q)});g.x=x;g.m=m;return g});
 // 코디
 const C=makeCodi({}),K=.43;C.root.scale.setScalar(K);C.root.position.set(0,.05,1.1);S.add(C.root);
 const sh=new THREE.Mesh(new THREE.CircleGeometry(1.45,40).rotateX(-PI/2),new THREE.MeshBasicMaterial({color:'#7a5a17',transparent:true,opacity:.28,depthWrite:false}));sh.position.set(0,.07,1.1);S.add(sh);
 // 모은 별이 코디 둘레를 돈다
 const sg=starGeo(.62,.2),halo=[...Array(5)].map((_,i)=>{const q=put(S,sg,M('#ffd23f',{emissive:'#8a5c00'}),0,0,0);q.visible=false;return q});let sn=0;
 // 상태
 let W=1,H=1,wide=false,want=1,k=calm?1:0,t0=null,az=0,azW=0,pick=null,vis=true,last=0,wave=0,hop=-9,act=null,tap=0,slow=false,busy=false,near=0,cx=0,cz=1.1,ph=0,yaw=0,leafV=0,leafA=0,shK=-1;const tg=new THREE.Vector3(0,1.4,-.8),ds={v:60};let zoom=1;
 const size=()=>{W=box.clientWidth;H=box.clientHeight;wide=W>900;R.setSize(W,H,false);cam.aspect=W/H;draw(performance.now(),0,1)};
 function draw(now,dt,snap){const t=now/1000;if(t0===null)t0=t;
  const goal=want;k+=(goal-k>0?1:-1)*Math.min(Math.abs(goal-k),dt/2.6);const e=k;
  const lift=d=>Math.max(.012,back((e*2.0-d)/.75));
  if(Math.abs(e-shK)>1e-4||snap){shK=e;R.shadowMap.needsUpdate=true;grow.forEach(o=>o.g.scale.y=lift(o.d));
   trees.forEach((o,i)=>{const q=Math.max(.02,back((e*2-.6-o.k*.5)/.6));mt.compose(new THREE.Vector3(o.x,.35*o.s*q,o.z),qt,new THREE.Vector3(o.s,o.s*q,o.s));trunk.setMatrixAt(i,mt);mt.compose(new THREE.Vector3(o.x,(1.05*o.s)*q,o.z),qt,new THREE.Vector3(o.s,o.s*q,o.s));crown.setMatrixAt(i,mt)});trunk.instanceMatrix.needsUpdate=crown.instanceMatrix.needsUpdate=true}
  // 카메라: 바로 위(지도)에서 비스듬히(3D)
  const q=sm(e),P=pick&&PLACES[pick];const f=snap?1:1-Math.exp(-dt*4);near+=((act&&!P&&!calm&&want?1:0)-near)*f;const el=mix(mix(1.5,wide?.52:.62,q),.26,near);
  const drift=calm?0:Math.sin(t*.22)*.10*q;az+=((P?-Math.sign(P.x)*-.22:azW)+(P?0:drift)-az)*f;
  // 코디를 누르면 표정이 보이게 다가간다
  const N=act&&!P&&!calm&&want,zt=N?.36:P?.62:1;tg.x+=((N?cx:P?P.x*.72:0)-tg.x)*f;tg.y+=((N?1.7:P?2.2:1.2*q)-tg.y)*f;tg.z+=((N?cz:P?P.z*.72:-.6*q)-tg.z)*f;zoom+=(zt-zoom)*f;busy=!!act||Math.abs(zt-zoom)>.02;
  const tan=Math.tan(26*PI/360),aw=wide?.60*W/H:W/H;const need=Math.max(15.2/(tan*aw),mix(15.4,12.2,q)/tan);const D=need*zoom;
  cam.position.set(tg.x+Math.sin(az)*Math.cos(el)*D,tg.y+Math.sin(el)*D,tg.z+Math.cos(az)*Math.cos(el)*D);cam.up.set(0,1,0);cam.lookAt(tg);
  if(wide)cam.setViewOffset(W,H,-W*.2,0,W,H);else cam.clearViewOffset();cam.updateProjectionMatrix();cam.updateMatrixWorld();
  // 살아 있는 배경
  glint.forEach(g=>{const u=(g.u+(calm?0:t*.02))%1,p=river.curve.getPoint(u),d=river.curve.getTangent(u);g.position.set(p.x-d.z*g.s,.06,p.z+d.x*g.s);g.rotation.y=-Math.atan2(d.z,d.x);g.material.opacity=Math.sin(PI*u)*.9});
  cars.forEach(g=>{const a=2*PI*(g.u+(calm?0:t*.035));g.position.set(Math.cos(a)*4.8,.05,Math.sin(a)*4.1);g.rotation.y=-Math.atan2(4.1*Math.cos(a),-4.8*Math.sin(a));g.scale.y=Math.max(.05,sm(e*2-.8))});
  clouds.forEach((g,i)=>{g.position.x=g.x+(calm?0:Math.sin(t*.09+i*2)*2.4);g.m.opacity=sm(e*2-1)*(P?0:.95);g.visible=g.m.opacity>.02});
  // 코디 몸짓
  const pop=back((e*2-1.0)/.7);C.root.visible=sh.visible=pop>.02;C.root.scale.setScalar(K*Math.max(.02,pop));sh.scale.setScalar(Math.max(.02,pop));
  const wv=calm?0:Math.max(sm((3.4-Math.abs(((t-t0+1)%9)-4.6)*2.2)/1),0)*(P||act?0:1);wave=wv;
  const br=Math.sin(t*2);let y=0,sq=.008*br;const h=t-hop;if(h<.18)sq=-.12*sm(h/.18);else if(h<.75){const u=(h-.18)/.57;y=4*2.6*u*(1-u);sq=.05*(1-2*u)}else if(h<1.4)sq=-.12*Math.exp(-(h-.75)*7)*Math.cos((h-.75)*17);
  // 누른 건물 쪽으로 걸어가고, 가만히 둘 때는 가끔 광장을 다녀온다
  const n9=(t-t0+1)/9,stroll=!P&&!calm&&!slow&&!act&&k>.99&&Math.floor(n9)%2===1&&n9%1>.62&&n9%1<.8;const pd=P?Math.hypot(P.x,P.z-1.1)||1:1;
  const g=calm||snap?{x:cx,z:cz,moving:false}:walk(cx,cz,P?P.x/pd*1.9:stroll?(Math.floor(n9)%4===1?1.7:-1.7):0,1.1+(P?(P.z-1.1)/pd*1.9:stroll?.7:0),Math.min(dt,.1),1.9);cx=g.x;cz=g.z;busy=busy||g.moving;
  const go_=g.moving?1:0;ph=go_?ph+Math.min(dt,.1)*11:0;const st=step(ph);
  const A=act&&!calm?pose(act.name,t-act.t):null;if(act&&!A)act=null;const po=A||PLAIN;y+=po.y+go_*st.y;
  const wantY=g.moving?g.face:P?Math.atan2(P.x-cx,P.z-cz)*.62+az*.4:az;yaw+=(((wantY-yaw+PI)%(2*PI)+2*PI)%(2*PI)-PI)*(g.moving?Math.min(1,f*2.2):f);const turn=yaw+po.turn;
  C.root.position.x=sh.position.x=cx;C.root.position.z=sh.position.z=cz;sh.material.opacity=.28/(1+Math.max(0,y)*.5);
  C.root.rotation.y=turn;C.rig.position.y=y;C.B.scale.set(1-sq*.5,1+sq,1-sq*.5);C.B.rotation.set(0,0,.07*wv+go_*st.roll);
  [0,1].forEach(i=>{const s=i?1:-1,a=C.arm[i],up=A?Math.max(.06,A.arms[i]):(i?mix(.06,2.25+.32*Math.sin(t*12),wv):.06)+(y>0&&!go_?.9:0),ln=A?.95*sm((A.arms[i]-1)/1.1):i?.95*wv:0;a.rotation.set(go_*st.arm[i],0,s*up);a.hand.position.y=-.55-ln;C.foot[i].position.set(C.foot[i].base.x,C.foot[i].base.y+go_*st.foot[i].y,C.foot[i].base.z+go_*st.foot[i].z)});
  {const dt_=Math.min(dt,.03);leafV+=dt_*((-y*.05-.0-leafA)*190-7*leafV+Math.sin(t*1.7)*4);leafA=cl(leafA+dt_*leafV,-.6,.6)}[0,1].forEach(i=>C.leaf[i].rotation.set(0,0,(i?1:-1)*leafA));
  const b=(t%3.7);const jump=y>0&&!go_;if(A){C.U.lid.value.set(0,A.smile,A.eye,0);C.U.mouth.value.set(A.mouth,A.open,1,0)}else{C.U.lid.value.set(b<.16?1:0,(wv>.8||jump)?1:0,1,0);C.U.mouth.value.set(1,wv>.05?.85*wv:jump?.9:0,1,0)}C.U.brow.value.set(...po.brow);
  let d=((az-turn+PI)%(2*PI)+2*PI)%(2*PI)-PI;C.U.slant.value.set(cl(Math.sin(d)*1.1,-1,1),cl(el*1.2,-1,1));SHARED.key.value.set(-.32,.75,.62);SHARED.pixel.value=2*tan/H;
  halo.forEach((q,i)=>{q.visible=i<sn&&e>.6;const a=(calm?0:t*.6)+i*2*PI/5;q.position.set(cx+Math.cos(a)*2.5,3.6+Math.sin((calm?0:t*2)+i)*.2,cz+Math.sin(a)*2.5);q.rotation.y=(calm?0:t*2)+i});
  R.render(S,cam);
  // 건물 이름표
  const v=new THREE.Vector3();for(const [id,p]of Object.entries(PLACES)){const l=labels[id];v.set(p.x,(p.h+(id=='parent'?2.7:2.5))*lift(p.g?grow.find(o=>o.g==p.g).d:0),p.z).project(cam);const hw=l.offsetWidth/2+6;l.style.transform=`translate(-50%,-100%) translate(${cl((v.x*.5+.5)*W,hw,W-hw).toFixed(1)}px,${Math.max(40,(-v.y*.5+.5)*H).toFixed(1)}px)`;l.classList.toggle('dim',!!N||!!P&&pick!==id)}
 }
 R.shadowMap.autoUpdate=false;
 let raf=0;let cnt=0,sum=0,until=0;const loop=n=>{raf=0;if(!vis||document.hidden)return;const dt=Math.min(1,(n-last)/1000);last=n;draw(n,dt);
  if(!slow&&cnt<90){cnt++;sum+=dt;if(cnt>=20&&sum/cnt>SLOW_FRAME){slow=true;until=n+1500}}
  if((slow||calm)&&k===want&&n>until&&!(busy&&!calm)){box.dataset.rest='1';return}raf=requestAnimationFrame(loop)};
 const go=()=>{until=performance.now()+2500;delete box.dataset.rest;if(!raf){last=performance.now();raf=requestAnimationFrame(loop)}};
 new ResizeObserver(size).observe(box);new IntersectionObserver(([e])=>{vis=e.isIntersecting;vis&&go()}).observe(box);document.addEventListener('visibilitychange',go);
 // 손가락으로 돌리기, 건물 누르기
 let dn=null;const ray=new THREE.Raycaster();cv.style.touchAction='pan-y';
 cv.onpointerdown=e=>{go();dn={x:e.clientX,y:e.clientY,a:azW,m:0};cv.setPointerCapture(e.pointerId)};cv.onpointermove=e=>{if(dn){go();dn.m=Math.max(dn.m,Math.abs(e.clientX-dn.x));if(!pick)azW=cl(dn.a-(e.clientX-dn.x)*.006,-.95,.95)}};
 cv.onpointercancel=()=>dn=null;cv.onpointerup=e=>{if(!dn)return;const m=dn.m;dn=null;if(m>7)return;const r=cv.getBoundingClientRect();ray.setFromCamera(new THREE.Vector2((e.clientX-r.left)/r.width*2-1,1-(e.clientY-r.top)/r.height*2),cam);if(ray.intersectObject(C.body).length){act={name:TAPS[tap++%TAPS.length],t:performance.now()/1000};return}const h=ray.intersectObjects(Object.values(PLACES).map(p=>p.g),true)[0];onPick(h?Object.keys(PLACES).find(i=>{let o=h.object;while(o){if(o==PLACES[i].g)return 1;o=o.parent}}):null)};
 size();go();
 return {stars(n){sn=n;go();if(n)act={name:'cheer',t:performance.now()/1000}},pick(id){pick=id;go();if(id)hop=performance.now()/1000},flat(on){want=on?0:1;if(calm)k=want;go()},seek(v){k=want=v;for(let i=0;i<60;i++)draw(performance.now(),.05)}};
}
