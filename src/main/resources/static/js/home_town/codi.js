import * as THREE from "/vendor/three-r170/three.module.min.js";
// 코디 3D. 기준 그림(1024px)에서 잰 숫자로 계산한다. 100px = 1, 가운데 x=512, 바닥 y=962
const px=(x,y)=>[(x-512)/100,(962-y)/100];
// 몸: [그림의 y, 반너비 px]
const BODY=[[236,0],[239,42],[248,80],[272,132],[296,166],[320,194],[344,215],[368,234],[392,249],[416,262],[440,274],[464,284],[488,293],[512,300],[536,306],[560,311],[584,314.5],[608,317],[632,318],[656,317.5],[680,316],[704,312.5],[728,307],[752,298],[776,287],[800,274],[824,256],[848,233],[872,205],[896,166],[914,122],[926,72],[931,32],[932,0]];
const DEPTH=.95; // 앞뒤 두께 비율
const HAND={x:303,y:687,rx:55,ry:81,rz:62},FOOT={x:98,y:910,rx:76,ry:52,rz:94,z:.18};
const LEAF=[[512,164],[470,122],[412,96],[379,102],[371,150],[384,205],[410,235],[452,225],[492,200],[512,164]];
const COL={hi:'#66d2b6',mid:'#229276',low:'#0b4237',ink:'#06251e'};
const lin=h=>new THREE.Color(h);
const GL=`
uniform vec3 cHi,cMid,cLow;uniform vec3 key;
vec3 skinRamp(vec3 n){float d=dot(n,normalize(key))*.5+.5;d=clamp(d,0.,1.);
 d+=.20*smoothstep(.35,1.,vV.x)*(1.-abs(vV.y));vec3 c=mix(cLow,cMid,smoothstep(.22,.74,d));return mix(c,cHi,smoothstep(.76,1.10,d));}
float fill(float d){return clamp(.5-d/max(fwidth(d),1e-4),0.,1.);}
float oval(vec2 p,vec2 s){float k=length(p/s);return k<.01?-min(s.x,s.y):k*(k-1.)/length(p/(s*s));}
float soft(vec2 p,vec2 s){float k=length(p/s);return smoothstep(1.,0.,k);}
float seg(vec2 p,vec2 a,vec2 b){vec2 q=p-a,d=b-a;return length(q-d*clamp(dot(q,d)/dot(d,d),0.,1.));}
float bez(vec2 p,vec2 a,vec2 b,vec2 c){float m=1e9;vec2 q=a;for(int i=1;i<=14;i++){float t=float(i)/14.;vec2 r=mix(mix(a,b,t),mix(b,c,t),t);m=min(m,seg(p,q,r));q=r;}return m;}
`;
const VS=`varying vec3 vN,vW,vL;varying vec3 vV,vC;uniform float grow;uniform float pixel;
void main(){vec3 p=position;vL=position;vC=(modelMatrix*vec4(0.,3.2,0.,1.)).xyz;vec4 w=modelMatrix*vec4(p,1.);vN=normalize(mat3(modelMatrix)*normal);
 if(grow>0.){float d=distance(cameraPosition,w.xyz);w.xyz+=vN*clamp(d*pixel*grow,.004,.09);}
 vW=w.xyz;vV=normalize(mat3(viewMatrix)*vN);gl_Position=projectionMatrix*viewMatrix*w;}`;
const SHARED={key:{value:new THREE.Vector3(-.32,.75,.62)},pixel:{value:.0003}};
function mat(frag,extra={},o={}){return new THREE.ShaderMaterial({vertexShader:VS,fragmentShader:'varying vec3 vN,vW,vL,vV,vC;'+GL+frag+'\n',uniforms:{cHi:{value:lin(COL.hi)},cMid:{value:lin(COL.mid)},cLow:{value:lin(COL.low)},grow:{value:0},...SHARED,...extra},extensions:{derivatives:true},...o})}
const INK=w=>new THREE.ShaderMaterial({vertexShader:VS,fragmentShader:'uniform vec3 ink;void main(){gl_FragColor=vec4(ink,1.);\n#include <colorspace_fragment>\n}',uniforms:{grow:{value:w},ink:{value:lin(COL.ink)},...SHARED},side:THREE.BackSide});
const GLOSS=`
 vec3 D=mat3(viewMatrix)*(vW-vC);vec2 o=D.xy*100.;                 // 보는 쪽에서 본 자리(px). 빛은 몸이 돌아도 제자리
 vec2 h=o-vec2(-143.,241.);h=mat2(cos(.60),-sin(.60),sin(.60),cos(.60))*h;
 c=mix(c,vec3(.80,.95,.89),smoothstep(1.,.62,length(h/vec2(98.,60.)))*.66);
 c=mix(c,vec3(1.),fill(length(o-vec2(-184.5,202.))-15.5)*.95);
 c=mix(c,vec3(.27,.55,.46),smoothstep(24.,2.,bez(o,vec2(254.,150.),vec2(318.,-20.),vec2(240.,-175.)))*.42*smoothstep(-190.,-90.,o.y)*smoothstep(165.,60.,o.y));`;
const FACE=`
uniform vec4 lid;uniform vec4 mouth;uniform vec2 look;uniform vec3 brow;uniform float blush;uniform vec2 slant;
// lid: x 눈 감김, y 웃는 눈, z 눈 크기, w 눈꺼풀(차분)   mouth: x 웃음, y 벌림, z 너비, w 비뚤   brow: x 진하기, y 높이, z 기울기
const vec3 DARK=vec3(.041,.020,.013);
vec3 face(vec3 c,vec3 L,vec3 n){
 vec2 p=(L.xy*100.)-vec2(0.,317.);if(L.z<0.)return c;            // 얼굴 가운데가 (0,0), px
 float e=oval(p,vec2(205.,164.));
 c*=1.-.30*smoothstep(26.,0.,e)*step(0.,e);                      // 얼굴 둘레의 그늘
 vec3 f=mix(vec3(.93,.83,.70),vec3(1.,.985,.94),soft(p-vec2(-30.,60.),vec2(190.,150.)));
 f=mix(f,vec3(.78,.62,.40),smoothstep(-70.,-175.,p.y+.10*abs(p.x))*.62);
 f*=mix(vec3(.80,.72,.66),vec3(1.),smoothstep(-26.,-3.,e)*0.+1.);
 f*=1.-.16*smoothstep(-20.,0.,e)*smoothstep(-20.,60.,p.y);
 for(int i=0;i<2;i++){float s=i==0?-1.:1.;vec2 q=p-vec2(142.*s,-56.);f=mix(f,vec3(.93,.30,.30),pow(soft(q,vec2(56.,40.)),1.1)*.72*blush);}
 for(int i=0;i<2;i++){float s=i==0?-1.:1.;vec2 q=p-vec2(72.*s,31.)-look*vec2(9.,7.);
  float open=1.-lid.x;vec2 sz=vec2(41.,46.)*lid.z;
  float o=oval(q,vec2(sz.x,max(sz.y*open,.5)));
  // 뜬 눈
  vec3 b=mix(vec3(.006,.004,.003),vec3(.060,.042,.036),smoothstep(-40.,40.,q.y));
  vec2 g=q-slant*vec2(10.,8.);
  b=mix(b,vec3(1.),fill(length(g-vec2(16.,18.)*lid.z)-17.*lid.z));
  b=mix(b,vec3(.72),fill(length(g-vec2(-13.,-21.)*lid.z)-7.5*lid.z));
  float cut=q.y-mix(60.,6.+.10*q.x*s,lid.w);                     // 차분한 눈꺼풀
  vec3 u=mix(b,f,fill(-cut)*step(.01,lid.w));
  float on=(1.-lid.y)*step(.12,open);
  f=mix(f,u,fill(o)*on);
  f=mix(f,DARK,fill(max(abs(cut)-4.5,abs(q.x)-47.))*step(.01,lid.w)*on);
  f=mix(f,DARK,fill(bez(q,vec2(-38.,0.),vec2(0.,-14.),vec2(38.,0.))-6.)*(1.-step(.12,open))*(1.-lid.y));
  f=mix(f,DARK,fill(bez(q,vec2(-38.,-12.),vec2(0.,44.),vec2(38.,-12.))-7.5)*step(.5,lid.y));
  vec2 w=p-vec2(72.*s,brow.y);f=mix(f,mix(cLow,DARK,step(.05,abs(brow.z))),fill(bez(w,vec2(-38.*s,-brow.z*14.),vec2(0.,16.*(1.-abs(brow.z))),vec2(38.*s,brow.z*14.))-5.)*brow.x);
 }
 vec2 m=p-vec2(mouth.w,-57.);float W=41.*mouth.z;
 if(mouth.y>.02){float H=52.*mouth.y;float top=m.y-(mouth.x*4.);float o=mouth.x>.3?max(top,oval(m-vec2(0.,2.),vec2(W*1.12,H))):oval(m+vec2(0.,8.),vec2(W*.45,H*.42+3.));
  vec3 in_=mix(vec3(.20,.035,.025),vec3(.86,.20,.20),fill(oval(m-vec2(0.,-H*.86),vec2(W*.55,H*.34)))*step(.3,mouth.x));f=mix(f,in_,fill(o));}
 else f=mix(f,DARK,fill(bez(m,vec2(-W,mouth.x*0.),vec2(0.,-mouth.x*40.),vec2(W,0.))-8.5));
 return mix(c,f,fill(e));}
`;
function smoothCurve(pts){const c=new THREE.CatmullRomCurve3(pts.map(([a,b])=>new THREE.Vector3(a,b,0)),false,'centripetal');return c.getPoints(150)}
function makeCodi(o={}){
 const ink=o.ink||0,R=new THREE.Group(),rig=new THREE.Group(),B=new THREE.Group();R.add(rig);rig.add(B);
 const add=(p,g,m)=>{const q=new THREE.Mesh(g,m);p.add(q);if(ink)q.add(new THREE.Mesh(g,INK(ink)));return q};
 const prof=smoothCurve(BODY.map(([y,r])=>[r/100,(962-y)/100]).reverse()).map(v=>new THREE.Vector2(Math.max(0,v.x),v.y));
 const g=new THREE.LatheGeometry(prof,160);g.scale(1,1,DEPTH);
 { // 매끈한 법선: 단면 곡선에서 바로 계산
  const P=g.attributes.position,N=g.attributes.normal,n=prof.length;const tn=prof.map((_,j)=>{let sx=0,sy=0;for(let q=-14;q<=14;q++){const a=Math.max(0,Math.min(n-1,j+q-1)),b=Math.max(0,Math.min(n-1,j+q+1)),w=Math.exp(-q*q/70)*(j+q>=0&&j+q<n?1:0);sx+=w*(prof[b].y-prof[a].y);sy-=w*(prof[b].x-prof[a].x)}const l=Math.hypot(sx,sy)||1;return[sx/l,sy/l]});for(let i=0;i<P.count;i++){const j=i%n,_=0;let [nx,ny]=tn[j];if(j==0){nx=0;ny=-1}if(j==n-1){nx=0;ny=1}
   const x=P.getX(i),z=P.getZ(i)/DEPTH,r=Math.hypot(x,z)||1;const v=new THREE.Vector3(nx*x/r,ny,nx*z/r/DEPTH).normalize();N.setXYZ(i,v.x,v.y,v.z)}}
 const U={lid:{value:new THREE.Vector4(0,0,1,0)},mouth:{value:new THREE.Vector4(1,0,1,0)},look:{value:new THREE.Vector2()},brow:{value:new THREE.Vector3(0,100,0)},blush:{value:1},slant:{value:new THREE.Vector2()}};
 const body=add(B,g,mat(FACE+`void main(){vec3 n=normalize(vN);vec3 c=skinRamp(n);c*=mix(.80,1.,smoothstep(.2,1.9,vL.y));${GLOSS}c=face(c,vL,n);gl_FragColor=vec4(c,1.);
#include <colorspace_fragment>
}`,U));
 const plain=`void main(){vec3 n=normalize(vN);vec3 c=skinRamp(n)*.93;gl_FragColor=vec4(c,1.);
#include <colorspace_fragment>
}`;
 const ball=(rx,ry,rz)=>{const s=new THREE.SphereGeometry(1,48,32);s.scale(rx,ry,rz);return s};
 const arm=[-1,1].map(s=>{const p=new THREE.Group();p.position.set(s*2.72,(962-687)/100+.55,0);B.add(p);const q=add(p,ball(HAND.rx/100,HAND.ry/100,HAND.rz/100),mat(plain));q.position.set(s*(HAND.x/100-2.72),-.55,0);p.hand=q;return p});
 const foot=[-1,1].map(s=>{const p=new THREE.Group();rig.add(p);p.base=new THREE.Vector3(s*FOOT.x/100,(962-FOOT.y)/100,FOOT.z);p.position.copy(p.base);add(p,ball(FOOT.rx/100,FOOT.ry/100,FOOT.rz/100),mat(plain));return p});
 // 줄기와 잎: 잎마다 뼈 하나(스프링)
 const top=new THREE.Group();top.position.set(0,(962-250)/100,0);B.add(top);
 const green=mat(`uniform vec3 gc;void main(){vec3 n=normalize(vN);float d=dot(n,normalize(key))*.5+.5;gl_FragColor=vec4(gc*mix(.55,1.15,smoothstep(.1,.95,d)),1.);
#include <colorspace_fragment>
}`,{gc:{value:lin('#2f8f38')}});
 const st=add(top,new THREE.CapsuleGeometry(.18,.78,8,24),green);st.position.y=.50;
 const sh=new THREE.Shape(),L=LEAF.map(([x,y])=>[(x-512)/100,(164-y)/100]);sh.moveTo(...L[0]);for(let i=1;i<10;i+=3)sh.bezierCurveTo(...L[i],...L[i+1],...L[i+2]);
 const leafM=()=>mat(`uniform float side;void main(){vec3 n=normalize(vN);vec2 p=vec2(-abs(vL.x),vL.y)*100.;float d=dot(n,normalize(key))*.5+.5;
 vec3 c=mix(vec3(.030,.23,.020),vec3(.40,.78,.17),clamp(smoothstep(.15,1.,d)*.55+soft(p-vec2(-75.,20.),vec2(105.,85.))*.55,0.,1.));
 float v=bez(p,vec2(-108.,21.),vec2(-60.,18.),vec2(-11.,-5.))-4.;c=mix(c,vec3(.62,.93,.40),fill(v)*.95);gl_FragColor=vec4(c,1.);
#include <colorspace_fragment>
}`,{side:{value:1}});
 const leaf=[-1,1].map(s=>{const e=new THREE.ExtrudeGeometry(sh,{depth:.02,bevelEnabled:true,bevelThickness:.07,bevelSize:.02,bevelSegments:5,curveSegments:28,steps:1});
  e.translate(0,0,-.01);if(s>0){e.scale(-1,1,1);const ix=e.index;if(ix)for(let i=0;i<ix.count;i+=3){const a=ix.getX(i);ix.setX(i,ix.getX(i+1));ix.setX(i+1,a)}else{for(const k of ['position','uv']){const A=e.attributes[k],z=A.itemSize;for(let i=0;i<A.count;i+=3)for(let j=0;j<z;j++){const a=A.array[i*z+j];A.array[i*z+j]=A.array[(i+1)*z+j];A.array[(i+1)*z+j]=a}}}}
  const P=e.attributes.position;for(let i=0;i<P.count;i++){const x=Math.abs(P.getX(i)),y=P.getY(i);P.setZ(i,P.getZ(i)+.16*x*x-.10*y*y*Math.min(1,x))}e.computeVertexNormals();
  const p=new THREE.Group();p.position.set(0,(250-164)/100,.0);top.add(p);const q=add(p,e,leafM());q.material.side=THREE.DoubleSide;return p});
 return {root:R,rig,B,body,arm,foot,top,leaf,U};
}
export {THREE,makeCodi,SHARED,lin};
