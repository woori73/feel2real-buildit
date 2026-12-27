// 코디 몸짓(2026-12-28 원장이 보낸 3D 코디 영상의 동작). 시각 u초의 자세만 계산하고 그리기는 town.js가 한다.
const sm=x=>{x=Math.min(1,Math.max(0,x));return x*x*(3-2*x)};
const LEN={cheer:1.9,spin:1.7,surprise:2,fight:2.3};
// 코디를 누를 때마다 차례로 나온다
export const TAPS=['cheer','spin','surprise','fight'];
export const PLAIN={y:0,turn:0,arms:[0,0],smile:0,open:0,eye:1,mouth:1,brow:[0,100,0]};

/** 몸짓 이름과 지난 시간 → 자세. 끝났거나 모르는 이름이면 null */
export function pose(name,u){
 const n=LEN[name];if(!n||u<0||u>=n)return null;
 const on=sm(u/.18)*sm((n-u)/.22);            // 들어가고 나오는 동안은 부드럽게
 if(name==='cheer'){const h=u/(n/2)%1;return{...PLAIN,y:4*2.3*h*(1-h),arms:[2.1*on,2.1*on],smile:1,open:.9*on}}
 if(name==='spin')return{...PLAIN,turn:2*Math.PI*sm(u/n),y:4*.5*(u/n)*(1-u/n),arms:[.9*on,.9*on],smile:0,open:.6*on};
 if(name==='surprise')return{...PLAIN,y:u<.3?4*.7*(u/.3)*(1-u/.3):0,arms:[.45*on,.45*on],eye:1+.13*on,mouth:0,open:.6*on,brow:[on,100,0]};
 return{...PLAIN,arms:[0,(2.15+.22*Math.sin(u*14))*on],brow:[on,88,.85]};
}

/** 걷는 동안의 발·팔·몸. p는 걸음 위상(한 바퀴 = 두 걸음) */
export function step(p){
 const s=Math.sin(p),c=Math.cos(p);
 return{foot:[{z:.55*s,y:.30*Math.max(0,c)},{z:-.55*s,y:.30*Math.max(0,-c)}],arm:[-.6*s,.6*s],roll:.08*c,y:.10*Math.abs(c)};
}

/** 한 자리에서 목표로 dt초 동안 speed로 걷는다. 다 왔으면 moving=false */
export function walk(x,z,tx,tz,dt,speed){
 const dx=tx-x,dz=tz-z,d=Math.hypot(dx,dz),m=speed*dt;
 if(d<=Math.max(m,1e-3))return{x:tx,z:tz,moving:false,face:0};
 return{x:x+dx/d*m,z:z+dz/d*m,moving:true,face:Math.atan2(dx,dz)};
}
