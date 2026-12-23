const {chromium}=require('playwright'),fs=require('fs');
const F='/home/user/my-wedgits/app/src/main/res/font/',b64=p=>fs.readFileSync(p).toString('base64');
const ff=(n,p,t='ttf')=>`@font-face{font-family:${n};src:url(data:font/${t};base64,${b64(p)})}`;
const css=ff('M',F+'dmmono_medium.ttf')+ff('J',F+'jakarta_medium.ttf')+ff('S',F+'jakarta_semibold.ttf')+ff('A','f-alfa-slab-one/package/files/alfa-slab-one-latin-400-normal.woff2','woff2')+ff('O','f-oswald/package/files/oswald-latin-600-normal.woff2','woff2')+ff('H',F+'caveat_bold.ttf')+'body{margin:0}svg{display:block}';
const img=i=>`data:image/webp;base64,${b64(i+'.jpg')}`;
const FILMS={i:{id:'tt0816692',t:['Interstellar'],y:2014,l:'2h 49m',d:'20 DEC 26',s:5,by:'Christopher Nolan',n:'024',c:'#E7B9A8',px:.5,py:.62},
 y:{id:'tt5311514',t:['Your Name'],y:2016,l:'1h 46m',d:'14 DEC 26',s:5,by:'Makoto Shinkai',n:'023',c:'#E5C77C',py:.62},
 r:{id:'tt8178634',t:['RRR'],y:2022,l:'3h 07m',d:'06 DEC 26',s:4,by:'S. S. Rajamouli',n:'022',c:'#AFC4A6',py:.2},
 d:{id:'tt15239678',t:['Dune:','Part Two'],y:2024,l:'2h 46m',d:'29 NOV 26',s:4,by:'Denis Villeneuve',n:'021',c:'#E7B9A8',py:.9}};
Object.assign(FILMS,{t:{id:'tt1187043',t:['3 Idiots'],y:2009,l:'2h 50m',d:'21 NOV 26',s:5,n:'020',py:.62},s:{id:'tt0245429',t:['Spirited Away'],y:2001,l:'2h 05m',d:'08 NOV 26',s:5,n:'019',py:.5},
n:{id:'tt1375666',t:['Inception'],y:2010,l:'2h 28m',d:'25 OCT 26',s:4,n:'018',py:.5},g:{id:'tt5074352',t:['Dangal'],y:2016,l:'2h 41m',d:'17 OCT 26',s:5,n:'017',py:.3},v:{id:'tt4633694',t:['Spider-Verse'],y:2018,l:'1h 57m',d:'04 OCT 26',s:4,n:'016',py:.4}});
let D=false,u=0;
const P=()=>D?{bg:'#2B2A26',ink:'#EFEDE6',mut:'#B0ADA2',hair:'#403E38',key:'#4A4841',pap:'#3B3A35'}:{bg:'#E4E1D8',ink:'#26251F',mut:'#5F5C52',hair:'#D3D0C6',key:'#F4F2EC',pap:'#F6F4EE'};
const T=(x,y,s,t,c,f='M',a='start',ls=0,o='')=>`<text x="${x}" y="${y}" font-family="${f},J" font-size="${s}" fill="${c}" text-anchor="${a}" letter-spacing="${ls}" ${o}>${t}</text>`;
const R=(x,y,w,h,r,f,o='')=>`<rect x="${x}" y="${y}" width="${w}" height="${h}" rx="${r}" fill="${f}" ${o}/>`;
const defs=`<defs><filter id="ts" x="-20%" y="-20%" width="140%" height="150%"><feDropShadow dx="0" dy="2.4" stdDeviation="2.4" flood-color="#000" flood-opacity=".34"/></filter><filter id="cs" x="-20%" y="-20%" width="140%" height="140%"><feGaussianBlur stdDeviation="3"/></filter>
<filter id="gray"><feColorMatrix type="saturate" values="0"/><feComponentTransfer><feFuncR type="linear" slope="1.35" intercept="-.02"/><feFuncG type="linear" slope="1.35" intercept="-.02"/><feFuncB type="linear" slope="1.35" intercept="-.02"/></feComponentTransfer></filter>
<filter id="paper" x="0" y="0" width="1" height="1"><feTurbulence type="fractalNoise" baseFrequency=".35 .5" numOctaves="4" seed="8"/><feColorMatrix values="0 0 0 0 .25  0 0 0 0 .17  0 0 0 0 .1  0 0 0 1.1 -.42"/></filter>
<filter id="ink"><feTurbulence type="fractalNoise" baseFrequency=".9" numOctaves="2" seed="3" result="n"/><feColorMatrix in="n" values="0 0 0 0 0 0 0 0 0 0 0 0 0 0 0 0 0 0 -1.7 1.75" result="m"/><feComposite in="SourceGraphic" in2="m" operator="in"/></filter>
<linearGradient id="fade" x1="0" y1="0" x2="0" y2="1"><stop offset=".3" stop-color="#000" stop-opacity="0"/><stop offset="1" stop-color="#000" stop-opacity=".85"/></linearGradient>
<linearGradient id="gloss" x1="0" y1="0" x2="1" y2="1"><stop offset="0" stop-color="#fff" stop-opacity=".22"/><stop offset=".45" stop-color="#fff" stop-opacity=".04"/><stop offset=".46" stop-color="#fff" stop-opacity="0"/></linearGradient></defs>`;
const stars=(x,y,n,s,c,off)=>[0,1,2,3,4].map(i=>{let p='';for(let k=0;k<10;k++){const r=k%2?s*.42:s,a=-Math.PI/2+k*Math.PI/5;p+=(k?'L':'M')+(x+s+i*s*2.35+r*Math.cos(a)).toFixed(2)+' '+(y+r*Math.sin(a)).toFixed(2);}return `<path d="${p}Z" fill="${i<n?c:off}"/>`;}).join('');
// ticket outline. torn: a ragged right (or bottom) edge; bites: little half circles where it folds
function shape(w,h,cut,k,tall){let p='';const n=5,r=k=='1'?3:9;const L=tall?h:w,S=tall?w:h;// along L, across S
 const pt=(a,c)=>tall?`${(S-c).toFixed(2)} ${a.toFixed(2)}`:`${a.toFixed(2)} ${c.toFixed(2)}`;
 let seed=7;const rnd=()=>{seed=(seed*16807)%2147483647;return seed/2147483647;};
 p=`M${pt(r,0)} L${pt(cut-n,0)} A${n} ${n} 0 0 0 ${pt(cut+n,0)} `;
 if(k=='1'){p+=`L${pt(L-2,0)} `;for(let c=3;c<S-1;c+=3.2)p+=`L${pt(L-2-rnd()*4,c)} `;p+=`L${pt(L-2,S)} `;}
 else p+=`L${pt(L-r,0)} A${r} ${r} 0 0 1 ${pt(L,r)} L${pt(L,S-r)} A${r} ${r} 0 0 1 ${pt(L-r,S)} `;
 p+=`L${pt(cut+n,S)} A${n} ${n} 0 0 0 ${pt(cut-n,S)} `;
 if(k=='1'){p+=`L${pt(0,S)} `;const m=Math.round(S/8),q=S/m;for(let i=m;i>0;i--)p+=`L${pt(0,i*q-q/2+2.4)} A2.4 2.4 0 0 0 ${pt(0,i*q-q/2-2.4)} `;p+=`L${pt(0,0)} `;}
 else p+=`L${pt(r,S)} A${r} ${r} 0 0 1 ${pt(0,S-r)} L${pt(0,r)} A${r} ${r} 0 0 1 ${pt(r,0)} `;return p+'Z';}
function pic(f,x,y,w,h,r,o=''){const id='q'+u++;const iw=Math.max(w,h/1.5),ih=iw*1.5;return `<clipPath id="${id}">${R(x,y,w,h,r,'#000')}</clipPath><g clip-path="url(#${id})"><image href="${img(f.id)}" x="${x+(w-iw)/2}" y="${y-(ih-h)*(f.py??.5)}" width="${iw}" height="${ih}" preserveAspectRatio="none" ${o}/></g>`;}
const bars=(x,y,w,h,c,v)=>{let s='',a=0,q=5;const L=v?h:w;while(a<L){q=(q*131+17)%97;const t=.8+q%3*.75;if(a+t>L)break;s+=v?R(x,y+a,w,t,0,c):R(x+a,y,t,h,0,c);a+=t+1+q%2*.8;}return s;};
const dash=(x1,y1,x2,y2,c,d='2.5 3')=>`<line x1="${x1}" y1="${y1}" x2="${x2}" y2="${y2}" stroke="${c}" stroke-width="1" stroke-dasharray="${d}"/>`;
function wide(k,f){const w=250,h=124,cut=k=='1'?186:k=='2'?184:182,id='t'+u++,p=P();let s='';const up=f.t.map(x=>x.toUpperCase());
 if(k=='1'){const c='#4A221C';s+=R(0,0,w,h,0,f.c)+`<rect width="${w}" height="${h}" filter="url(#paper)" opacity=".4"/>`;
  s+=`<g style="mix-blend-mode:multiply">${pic(f,13,13,66,98,1,'filter="url(#gray)"')}</g>`+`<rect x="8" y="8" width="172" height="108" fill="none" stroke="${c}" stroke-width="1.6"/><rect x="10.8" y="10.8" width="166.4" height="102.4" fill="none" stroke="${c}" stroke-width=".6"/>`;
  s+=`<g filter="url(#ink)">`+T(132,27,8.5,'ADMIT ONE',c,'M','middle',1.6)+dash(87,33,172,33,c,'1 0');const fs1=Math.min(20,80/(Math.max(...up.map(x=>x.length))*.79));up.forEach((t,i)=>s+=T(130,up.length>1?50+i*17:57+fs1*.12,up.length>1?Math.min(15,fs1):fs1,t,c,'A','middle'));
  s+=T(130,79,8,`${f.y} · ${f.l.toUpperCase()}`,c,'M','middle',.5)+dash(87,86,172,86,c,'1 0')+stars(102,99,f.s,4.8,c,'#4A221C33')+`</g>`;
  s+=dash(cut,6,cut,h-6,c)+`<g filter="url(#ink)" transform="translate(${cut+44} ${h/2}) rotate(90)">`+T(0,9,19,'No '+f.n,'#B3261A','O','middle',1)+`</g><g transform="translate(${cut+20} ${h/2}) rotate(90)" filter="url(#ink)">`+T(0,4,10.5,f.d,'#33417A','M','middle',1)+`</g>`;}
 if(k=='2'){s+=R(0,0,w,h,0,'#F7F5F0')+pic(f,0,0,cut,h,0)+R(0,0,cut,h,0,'url(#fade)')+R(0,0,cut,h,0,'url(#gloss)');
  up.forEach((t,i)=>s+=T(13,h-37-(up.length-1-i)*22,24,t,'#fff','O','start',.4));s+=stars(13,h-24,f.s,5,'#fff','#ffffff55')+T(13,h-8.5,8.5,`${f.y} · ${f.l.toUpperCase()}`,'#ffffffdd','M','start',.6);
  s+=dash(cut,9,cut,h-9,'#26251F88')+`<g transform="translate(${cut+15} ${h/2}) rotate(90)">`+T(0,-1.5,9.5,f.d,'#26251F','M','middle',1)+`</g>`+bars(cut+25,13,20,h-26,'#26251F',true)+`<g transform="translate(${cut+53} ${h/2}) rotate(90)">`+T(0,1.5,9.5,'No. '+f.n,'#26251F','M','middle',1)+`</g>`;}
 if(k=='3'){s+=R(0,0,w,h,0,p.pap)+pic(f,8,8,72,108,7);const fz=Math.min(19,84/(Math.max(...f.t.map(x=>x.length))*.58));f.t.forEach((t,i)=>s+=T(91,31+i*19,fz,t,p.ink,'S','start',-.3));const b=f.t.length>1?19:0;
  s+=T(91,48+b,8.5,`${f.y} · ${f.l.toUpperCase()}`,p.mut,'M','start',.3)+stars(91,105,f.s,5.2,p.ink,D?'#5a5850':'#D3D0C6');s+=dash(cut,9,cut,h-9,D?'#77756c':'#A9A69A');
  s+=T(cut+34,29,8.5,'FILM',p.mut,'M','middle',1.1)+T(cut+34,55,23,f.n.replace(/^0/,''),p.ink,'S','middle',-.4)+T(cut+34,83,8.5,'SEEN',p.mut,'M','middle',1.1)+T(cut+34,97,9.5,f.d.slice(0,6),p.ink,'M','middle',.4)+T(cut+34,109,9.5,"20"+f.d.slice(7),p.ink,'M','middle',.4);}
 const d=shape(w,h,cut,k,false);return `<g filter="url(#ts)"><clipPath id="${id}"><path d="${d}"/></clipPath><path d="${d}" fill="${k=='1'?f.c:p.pap}"/><g clip-path="url(#${id})">${s}</g>${k=='3'&&D?`<path d="${d}" fill="none" stroke="#55534b" stroke-width=".8"/>`:''}</g>`;}
function tall(k,f){const w=98,h=142,cut=104,id='t'+u++,p=P();let s='';const up=f.t.join(' ').toUpperCase();
 if(k=='1'){const c='#4A221C';s+=R(0,0,w,h,0,f.c)+`<rect width="${w}" height="${h}" filter="url(#paper)" opacity=".4"/><g style="mix-blend-mode:multiply">${pic(f,9,9,80,68,1,'filter="url(#gray)"')}</g><rect x="6" y="6" width="86" height="92" fill="none" stroke="${c}" stroke-width="1.4"/><g filter="url(#ink)">`+T(49,92,Math.min(12.5,76/(up.length*.79)),up,c,'A','middle')+dash(6,cut,92,cut,c)+T(49,121,15,'No '+f.n,'#B3261A','O','middle',1)+T(49,133,8,f.d,'#33417A','M','middle',.8)+'</g>';}
 if(k=='2'){s+=R(0,0,w,h,0,'#F7F5F0')+pic(f,0,0,w,cut,0)+R(0,0,w,cut,0,'url(#fade)')+R(0,0,w,cut,0,'url(#gloss)')+T(9,cut-19,Math.min(17,78/(up.length*.5)),up,'#fff','O','start',.3)+stars(9,cut-9.5,f.s,4,'#fff','#ffffff55')+dash(8,cut,w-8,cut,'#26251F88')+bars(11,cut+9,76,14,'#26251F',false)+T(49,cut+33,8,`${f.n} · ${f.d.slice(0,6)}`,'#26251F','M','middle',.6);}
 if(k=='3'){s+=R(0,0,w,h,0,p.pap)+pic(f,6,6,86,92,7)+dash(8,cut,w-8,cut,D?'#77756c':'#A9A69A')+T(9,cut+17,Math.min(12.5,80/(f.t.join(' ').length*.56)),f.t.join(' '),p.ink,'S','start',-.2)+T(9,cut+30,8,f.d.slice(0,6),p.mut,'M','start',.3)+T(w-9,cut+30,8,f.n,p.mut,'M','end',.3);}
 const d=shape(w,h,cut,k,true);return `<g filter="url(#ts)"><clipPath id="${id}"><path d="${d}"/></clipPath><path d="${d}" fill="${k=='1'?f.c:p.pap}"/><g clip-path="url(#${id})">${s}</g>${k=='3'&&D?`<path d="${d}" fill="none" stroke="#55534b" stroke-width=".8"/>`:''}</g>`;}
function card(w,h,inner){const p=P(),id='k'+u++;let s=R(3,6,w-6,h-2,24,'#000','opacity=".3" filter="url(#cs)"')+R(0,0,w,h,26,p.bg)+`<clipPath id="${id}">${R(0,0,w,h,26,'#000')}</clipPath><g clip-path="url(#${id})">`;for(let y=8;y<h;y+=14)for(let x=8;x<w;x+=14)s+=`<circle cx="${x}" cy="${y}" r=".6" fill="${p.ink}" opacity="${D?.06:.14}"/>`;return s+inner+`</g><rect x=".5" y=".5" width="${w-1}" height="${h-1}" rx="25.5" fill="none" stroke="${p.hair}"/>`;}
const key=(x,y,r)=>{const p=P(),q=r*.17,g=r*.25;return `<circle cx="${x}" cy="${y}" r="${r}" fill="${p.key}" filter="url(#ts)"/>`+[[-1,-1],[1,-1],[-1,1],[1,1]].map(([a,b])=>R(x+a*g-q,y+b*g-q,2*q,2*q,1.2,p.ink)).join('');};
const pile=(k,fs,fn,cx,cy,w,h,rot)=>fs.map((f,i)=>{const [r,dx,dy]=rot[fs.length-1-i];return `<g transform="translate(${cx+dx} ${cy+dy}) rotate(${r}) translate(${-w/2} ${-h/2})">${fn(k,FILMS[f])}</g>`;}).join('');
function W(k,fs,n){const p=P();return card(348,170,pile(k,fs,wide,143,84,250,124,[[-2.2,0,0],[3.6,3,1],[-6,-2,2]])+T(332,40,25,n||'24',p.ink,'S','end',-.5)+T(333,54,8.5,'FILMS',p.mut,'M','end',1)+key(312,137,20));}
const Sm=(k,fs)=>card(162,170,pile(k,fs,tall,62,84,98,142,[[-3,0,0],[5,3,0],[-8,-1,1]])+T(149,33,18,'24',P().ink,'S','end',-.3)+key(140,146,14.5));
const at=(x,y,s,z=1)=>`<g transform="translate(${x} ${y}) scale(${z})">${s}</g>`;

const WW=400,HH=860;const L=(x,y,t,c,a='start',z=9.5)=>T(x,y,z,t,c,'M',a,1.1);
function base(right,body,sel=0,slider=true){const p=P();let s=R(0,0,WW,HH,0,p.bg);for(let y=10;y<HH;y+=20)for(let x=10;x<WW;x+=20)s+=`<circle cx="${x}" cy="${y}" r=".7" fill="${p.ink}" opacity="${D?.055:.12}"/>`;
 s+=body;s+=T(22,56,18,'Tickets',p.ink,'S')+L(378,54,right,p.mut,'end');
 if(slider){s+=R(22,76,356,40,20,D?'#1C1B18':'#D3D0C6');['LATEST','BEST'].forEach((t,i)=>{const x=25+i*175;if(i==sel)s+=`<g filter="url(#ts)">${R(x,79,175,34,17,p.key)}</g>`;s+=L(x+87.5,99.5,t,i==sel?p.ink:p.mut,'middle');});}
 return s;}
const month=(y,n,r)=>{const p=P();return T(22,y,15,n,p.ink,'S')+L(378,y,r,p.mut,'end');};
function stack(){let s='';const z=356/250;const grp=(y,fs,rot)=>fs.map((f,i)=>`<g transform="translate(200 ${y+88+i*88}) rotate(${rot[i]}) scale(${z}) translate(-125 -62)">${wide('2',FILMS[f])}</g>`).reverse().join('');
 s+=month(150,'December','3 FILMS · 7H 42M')+grp(166,['i','y','r'],[-.6,.8,-.9])+month(556,'November','3 FILMS · 7H 41M')+grp(572,['d','t','s'],[.7,-.8,.6]);return base('24 FILMS',s);}
function grid(){let s='';const z=1.15,r=[-1.8,1.2,-1,1.6,-1.4,.9,-.8,1.5,-1.7];const G=[['December','3 FILMS · 7H 42M','iyr'],['November','3 FILMS · 7H 41M','dts'],['October','3 FILMS · 7H 06M','ngv']];
 G.forEach(([n,t,fs],g)=>{const y=150+g*226;s+=month(y,n,t);[...fs].forEach((f,i)=>s+=`<g transform="translate(${78+i*122} ${y+16+82}) rotate(${r[g*3+i]}) scale(${z}) translate(-49 -71)">${tall('2',FILMS[f])}</g>`);});return base('24 FILMS',s);}
const btn=(x,w,t,ink)=>{const p=P();return `<g filter="url(#ts)">${R(x,778,w,50,25,ink?p.ink:p.key)}</g>`+T(x+w/2+.7,807.5,12.5,t,ink?p.bg:p.ink,'M','middle',1.3);};
const tz=3.25,put=(inner)=>`<g transform="translate(200 390) rotate(-1.2) scale(${tz}) translate(-49 -71)">${inner}</g>`;
const front=()=>base('NO. 024',put(tall('2',FILMS.i))+btn(22,172,'SEE FILM')+btn(206,172,'TURN OVER',true),0,false);
function back(){const f=FILMS.i,w=98,h=142,d=shape(w,h,104,'2',true),I='#26251F',M='#6b675c',id='b'+u++;let s=`<g filter="url(#ts)"><path d="${d}" fill="#F3EFE4"/></g><clipPath id="${id}"><path d="${d}"/></clipPath><g clip-path="url(#${id})"><rect width="98" height="142" filter="url(#paper)" opacity=".12"/></g>`;
 s+=T(9,14,5.6,'Interstellar',I,'S')+T(9,21,2.9,'CHRISTOPHER NOLAN · 2014 · 2H 49M',M,'M','start',.15)+`<line x1="9" x2="89" y1="26" y2="26" stroke="#CFC9B8" stroke-width=".4"/>`+T(9,34,2.9,'WHAT I THOUGHT',M,'M','start',.3);
 ['The docking scene again','with the volume all the','way up. Still the best.'].forEach((t,i)=>{s+=T(9,45.5+i*11,9.2,t,'#2C3A73','H')+`<line x1="9" x2="89" y1="${48.2+i*11}" y2="${48.2+i*11}" stroke="#CFC9B8" stroke-width=".35"/>`;});
 s+=T(9,82,2.9,'MY STARS',M,'M','start',.3)+stars(9,90.5,5,4.4,I,'#D3D0C6')+dash(8,104,90,104,'#26251F88','1.6 1.6')+T(9,113,2.9,'SEEN ON',M,'M','start',.3)+T(9,122.5,6,'20 Dec 2026',I,'S')+T(9,130,2.9,'SUNDAY · FILM 24',M,'M','start',.3);
 s+=`<g><rect x="63" y="113" width="26" height="12" rx="6" fill="#fff" stroke="#CFC9B8" stroke-width=".4"/></g>`+T(76.2,120.3,3.3,'CHANGE',I,'M','middle',.35);
 return base('NO. 024',put(s)+btn(22,172,'SEE FILM')+btn(206,172,'TURN OVER',true),0,false);}
(async()=>{const br=await chromium.launch();const p=await br.newPage({viewport:{width:WW,height:HH},deviceScaleFactor:3});
 for(const [n,f,d] of [['A-stack',stack,0],['A-stack-dark',stack,1],['B-grid',grid,0],['B-grid-dark',grid,1],['front',front,0],['back',back,0]]){D=!!d;await p.setContent(`<style>${css}</style><svg xmlns="http://www.w3.org/2000/svg" width="400" height="860">${defs}${f()}</svg>`);await p.evaluate(()=>document.fonts.ready);await p.waitForTimeout(500);await p.screenshot({path:`../out/box-${n}.png`});}await br.close();})();
