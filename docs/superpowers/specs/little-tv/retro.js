const {chromium}=require('playwright'),fs=require('fs');
const F='/home/user/my-wedgits/app/src/main/res/font/',ff=(n,p)=>`@font-face{font-family:${n};src:url(data:font/ttf;base64,${fs.readFileSync(F+p).toString('base64')})}`;
const css=ff('M','dmmono_medium.ttf')+ff('J','jakarta_medium.ttf')+ff('S','jakarta_semibold.ttf')+`@font-face{font-family:P;src:url(data:font/woff2;base64,${fs.readFileSync('f/package/files/silkscreen-latin-400-normal.woff2').toString('base64')})}`+'body{margin:0}svg{display:block}';
const COL={wall:'#E3D2B3',wall2:'#DBC8A6',skirt:'#F3EAD6',floor:'#B98A5E',floor2:'#A87A50',rug:'#7C9A92',rug2:'#A9BFB4',wood:'#96643E',woodD:'#704629',cloth:'#5F7FA6',clothD:'#7F9CC0',pillow:'#FFFDF6',sheet:'#EFE6D4',sofa:'#5E8C6A',sofaD:'#4A7355',frame:'#7A4E2E',paper:'#FBF6E8',black:'#26231F',metal:'#B9B4A8',glass:'#3A0F0B',ledoff:'#6E221A',led:'#FF4A30',sky:'#9CD0EA',sun:'#FFD65A',cloud:'#FFFFFF',vinyl:'#1D1B19',label:'#E8A33D',pink:'#F0A0A8',pinkD:'#D67E88',hair:'#2B211B',skin:'#E8B48C',shirt:'#E8A33D',pants:'#3F4E6B',shoe:'#2B2723',eye:'#1B1512',red:'#E8442A',gold:'#F0B840',blue:'#4C93C9',green:'#69A257',purple:'#8E6BB0',white:'#FFFFFF',line:'#8B8577',tick:'#4A7355',steam:'#FFFFFF',shade:'#C6543A'};
const MAN=['hair','skin','shirt','pants','shoe'],OWN=['red','gold','blue','green','purple','pink','pinkD','led','ledoff','glass','label','sun','tick'],EMIT=['led','sun','bulb'];
const hex=h=>[1,3,5].map(i=>parseInt(h.substr(i,2),16)),mix=(a,b,t)=>a.map((v,i)=>v+(b[i]-v)*t),str=a=>'#'+a.map(v=>Math.max(0,Math.min(255,Math.round(v))).toString(16).padStart(2,'0')).join(''),lum=a=>(a[0]*.3+a[1]*.59+a[2]*.11)/255;
const LET={h:'hair',s:'skin',c:'shirt',p:'pants',f:'shoe',e:'eye',W:'white',k:'line',r:'red',g:'gold',b:'blue',m:'metal',o:'paper'};
const RW=82,RH=32;
const SP={stand:["..hhh..","..hse..","..sss..","..ccc..",".cccc..",".c.ccc.","..ccc..","..ppp..","..p.p..","..p.p..",".ff.ff."],
 cheer:["..hhh..","s.hse.s","c.sss.c",".ccccc.","..ccc..","..ccc..","..ccc..","..ppp..",".pp.pp.",".p...p.","ff...ff"],
 dance:["..hhh.s","..hse.c","..sssc.",".cccc..","c.ccc..","s.ccc..","..ccc..","..ppp..",".p..pp.",".p...p.","ff...ff"],
 wave:["..hhh.s","..hse.c","..sssc.",".cccc..",".cccc..",".c.cc..","..ccc..","..ppp..","..p.p..","..p.p..",".ff.ff."],
 cup:["..hhh...","..hse...","..sss...","..cccsoo","..cccsoo","..ccc...","..ccc...","..ppp...","..p.p...","..p.p...",".ff.ff.."],
 bill:["..hhh....","..hse....","..sss....","..cccsWWW","..cccsWkW","..ccc.WWW","..ccc.WkW","..ppp.WWW","..p.p.WkW","..p.p.WWW",".ff.ff.WW"],
 reach:["..hhh..s","..hse.c.","..sssc..",".cccc...",".cccc...",".c.cc...","..ccc...","..ppp...","..p.p...","..p.p...",".ff.ff.."],
 cross:["..hhh..","..hse..","..sss..","..ccc..",".ccccc.","c.ccc.c",".sccc s","..ppp..","..p.p..","..p.p..",".ff.ff."],
 sit:["..hhh..","..hse..","..sss..","..ccc..","..cccss","..ccc..","..ccc..","..ppppp","......p","......p","......p","......ff"],
 lie:["hsss............","hheeccccccpppppf","hhssccccccppppff"]};
/** o: what is true right now */
function scene(o){const g=Array.from({length:RH},()=>Array(RW).fill('wall'));const r=(x,y,w,h,m)=>{for(let j=y;j<y+h;j++)for(let i=x;i<x+w;i++)if(g[j]&&i>=0&&i<RW)g[j][i]=m;},p=(x,y,m)=>r(x,y,1,1,m);
 const sp=(x,y,n)=>(Array.isArray(n)?n:SP[n]).forEach((row,j)=>[...row].forEach((c,i)=>{if(LET[c])p(x+i,y+j,LET[c]);}));
 for(let x=2;x<RW;x+=6)r(x,0,1,25,'wall2');r(0,25,RW,1,'skirt');r(0,26,RW,6,'floor');for(let x=5;x<RW;x+=13){r(x,26,1,2,'floor2');r(x+6,29,1,3,'floor2');}r(0,28,RW,1,'floor2');
 r(37,29,24,2,'rug');r(38,30,22,1,'rug2');for(let i=37;i<61;i+=2)p(i,31,'rug');
 // window
 r(4,2,13,12,'frame');r(5,3,11,10,'sky');if(o.night){r(11,4,3,3,'cloud');p(11,4,'sky');p(12,5,'sky');p(11,5,'sky');p(7,5,'cloud');p(8,10,'cloud');p(14,9,'cloud');}else{r(12,4,3,3,o.eve?'label':'sun');r(6,9,4,1,'cloud');r(7,8,2,1,'cloud');}r(10,3,1,10,'frame');r(5,8,11,1,'frame');r(3,14,15,1,'frame');
 // bed
 r(1,18,1,9,'woodD');r(2,22,17,3,'sheet');r(2,25,18,1,'wood');r(2,26,1,1,'woodD');r(2,20,4,2,'pillow');r(7,21,12,4,'cloth');r(7,21,2,4,'clothD');r(19,20,1,7,'woodD');
 // cabinet: record player, money pig, tickets above
 r(23,20,13,6,'wood');r(22,19,15,1,'woodD');r(29,20,1,6,'woodD');p(28,22,'metal');p(30,22,'metal');r(23,26,1,1,'woodD');r(35,26,1,1,'woodD');
 r(23,17,9,2,'black');r(24,16,6,1,'vinyl');r(26,16,2,1,'label');p(31,15,'metal');p(30,o.music?16:15,'metal');if(o.music)p(24,18,'led');
 r(33,16,4,2,'pink');p(36,16,'pinkD');p(33,18,'pinkD');p(35,18,'pinkD');p(35,15,'pinkD');p(35,16,'eye');
 [['blue',23],['green',28],['gold',33]].forEach(([m,x],i)=>{if(i<2||o.ticket!==0){r(x,5,4,4,m);r(x,9,4,2,'white');r(x+1,10,2,1,'black');p(x+1,4,'red');}});r(23,3,14,1,'line');[24,29,34].forEach(x=>p(x,4,'line'));
 // moodboard and sofa
 r(42,2,15,12,'frame');r(43,3,13,10,'paper');r(44,4,3,4,'blue');r(48,4,3,3,'red');r(52,4,3,4,'gold');r(44,9,4,3,'green');r(49,8,2,4,'purple');if(!o.sticker)r(52,9,3,3,'pink');
 r(41,17,16,6,'sofa');r(39,20,3,6,'sofa');r(56,20,3,6,'sofa');r(42,22,14,3,'sofaD');r(49,17,1,5,'sofaD');r(40,26,1,1,'woodD');r(57,26,1,1,'woodD');
 // lamp
 r(63,0,1,3,'black');r(61,3,5,2,'shade');r(62,5,3,1,o.lamp?'bulb':'sheet');
 // desk: the list above it, the meter on it
 r(69,2,9,11,'paper');r(69,2,9,1,'line');for(let i=0;i<4;i++){const d=i<(o.done??2);p(70,4+i*2,d?'tick':'red');r(72,4+i*2,[5,4,5,3][i],1,d?'metal':'line');}
 r(67,19,14,1,'woodD');r(68,20,1,7,'woodD');r(79,20,1,7,'woodD');r(74,20,5,3,'wood');p(76,21,'metal');
 r(72,14,9,5,'black');r(73,15,7,3,'glass');[73,75,77,79].forEach((x,i)=>{if(i<4){p(x,15+(i%2),o.work?'led':'ledoff');p(x,17,o.work?'led':'ledoff');p(x,15,o.work?'led':'ledoff');}});
 r(61,22,5,1,'woodD');r(61,17,1,5,'woodD');r(61,23,1,4,'woodD');r(65,23,1,4,'woodD');
 if(o.pose=='sleep'){r(2,18,3,1,'hair');sp(2,18,["hhss","hhes"]);r(2,20,4,2,'pillow');sp(3,19,["hhss","hses"]);r(6,20,12,1,'cloth');sp(8,15,["WWW",".W.","WWW"].map((q,i)=>i==1?".W.":q));sp(13,10+4,["WWWW","..W.",".W..","WWWW"]);}
 else if(o.pose=='lie'){sp(41,19,'lie');sp(49,26,["ff.ff"]);p(45,17,'blue');p(43,16,'blue');}
 else if(o.pose)sp(o.x,o.y??18,o.pose);
 const hx=o.x+2,hy=(o.y??18);if(o.phones){r(hx,hy-1,3,1,'red');p(hx-1,hy,'red');r(hx-1,hy+1,2,1,'red');}
 (o.fx||[]).forEach(([x,y,rows])=>sp(x,y,rows));return g;}
const note=["..r","..r","rrr","rr."],bang=["r","r","r",".","r"];
function theme(k,dark,o){const cardBg=dark?'#2B2A26':'#E4E1D8',ink=dark?'#EFEDE6':'#26251F',b=hex(cardBg),i=hex(ink);
 return (m,x,y)=>{if(m=='bulb')m='sun';const c0=COL[m];let c=hex(c0);
  if(k=='B'){if(m=='sky'&&o.eve)return '#F2B27A';if(m=='sky'&&o.night)return '#22305C';if(o.night&&!EMIT.includes(m)&&!(m=='cloud'&&y<14)&&!(m=='white'&&!o.lamp&&y<18&&x<20)){let l=.34;const add=(lx,ly,r,s)=>{const d=Math.hypot((x-lx),(y-ly)*1.15);const q=Math.min(1,Math.max(0,1.25-d/r));l=Math.max(l,.34+(s-.34)*Math.round(q*7)/7);};if(o.lamp)add(63,9,38,1);if(o.work)add(76,16,11,.95);if(!o.lamp)add(9,20,17,.6);const n=mix(c,[40,52,110],l>.9?0:.32*(1-l)+.06);return str(n.map((v,j)=>v*(l>.95?1:l+.1)));}return c0;}
  if(k=='A'){if(m=='wall')return null;if(m=='wall2')return null;if(MAN.includes(m))return ink;if(m=='eye')return cardBg;if(m=='floor')return str(mix(b,i,.1));if(m=='floor2')return str(mix(b,i,.15));if(OWN.includes(m))return c0;if(m=='sky')return str(mix(b,i,o.night?.55:.05));if(m=='cloud')return str(mix(b,i,o.night?.05:.18));if(m=='white'||m=='paper'||m=='pillow')return dark?'#D9D5C9':'#FBF9F3';return str(mix(b,i,.12+.62*(1-lum(c))));}
  // C: a small grey-green screen, four shades
  const S=dark?['#8E9A7C','#7C886B','#56614A','#1F261B']:['#B4BF9F','#A3AF8D','#6F7C60','#242C1F'];if(m=='wall'||m=='wall2')return null;if(MAN.includes(m)||m=='led')return S[3];if(m=='eye'||m=='white'||m=='paper'||m=='pillow'||m=='sheet')return S[0];if(m=='floor'||m=='skirt')return S[1];if(m=='sky')return o.night?S[2]:S[0];if(m=='cloud')return o.night?S[0]:S[1];const L=lum(c);return L>.62?S[1]:L>.24?S[2]:S[3];};}
let u=0;const T=(x,y,s,t,c,f='M',a='start',ls=0)=>`<text x="${x}" y="${y}" font-family="${f},J" font-size="${s}" fill="${c}" text-anchor="${a}" letter-spacing="${ls}">${t}</text>`;
function card(k,o,W=348,cx){const H=170,dark=!!o.dark,bg=dark?'#2B2A26':'#E4E1D8',ink=dark?'#EFEDE6':'#26251F',mut=dark?'#B0ADA2':'#5F5C52',px=4,cols=Math.floor((W-20)/px),x0=cols>=RW?0:Math.max(0,Math.min(RW-cols,cx-Math.floor(cols/2))),g=scene(o),t=theme(k,dark,o),id='r'+u++,rw=cols*px,ox=(W-rw)/2;
 let s=`<rect x="3" y="6" width="${W-6}" height="168" rx="24" fill="#000" opacity=".3" filter="url(#cs)"/><rect width="${W}" height="${H}" rx="26" fill="${bg}"/>`;
 const base=k=='C'?(dark?'#8E9A7C':'#B4BF9F'):k=='A'?(dark?'#302F2A':'#EAE7DF'):'#E3D2B3';
 s+=`<rect x="${ox-1}" y="9" width="${rw+2}" height="${RH*px+2.5}" rx="17" fill="${dark?'#151412':'#C4C0B4'}"/><clipPath id="${id}"><rect x="${ox}" y="10" width="${rw}" height="${RH*px}" rx="16"/></clipPath><g clip-path="url(#${id})" shape-rendering="crispEdges"><rect x="${ox}" y="10" width="${rw}" height="${RH*px}" fill="${base}"/>`;
 for(let y=0;y<RH;y++){let x=0;while(x<cols){const c=t(g[y][x+x0],x+x0,y);let n=1;while(x+n<cols&&t(g[y][x+x0+n],x+x0+n,y)===c)n++;if(c)s+=`<rect x="${ox+x*px}" y="${10+y*px}" width="${n*px}" height="${px}" fill="${c}"/>`;x+=n;}}
 if(k=='C'){for(let x=0;x<=cols;x++)s+=`<rect x="${ox+x*px-.35}" y="10" width=".7" height="128" fill="${base}" opacity=".55"/>`;for(let y=0;y<=RH;y++)s+=`<rect x="${ox}" y="${10+y*px-.35}" width="${rw}" height=".7" fill="${base}" opacity=".55"/>`;}
 s+='</g>';if(W>200)s+=T(18,158.5,14,o.say,ink,'S')+T(W-18,158,9.5,o.val,mut,'M','end',1);else s+=T(W/2,158.5,12,o.short||o.say,ink,'S','middle');
 return s+`<rect x=".5" y=".5" width="${W-1}" height="169" rx="25.5" fill="none" stroke="${dark?'#403E38':'#D3D0C6'}"/>`;}
const O={work:{pose:'sit',x:61,y:14,work:1,say:'Working with you',val:'WORK · 1H 20M',short:'Working'},
 both:{pose:'sit',x:61,y:14,work:1,music:1,phones:1,say:'Do not disturb us',val:'WORK + MUSIC',fx:[[26,12,note]]},
 brk:{pose:'cup',x:61,say:'Chai break for me too',val:'BREAK · 12 MIN',fx:[[67,17,["W."]],[68,15,["W"]],[67,13,["W"]]]},
 music:{pose:'dance',x:38,music:1,phones:0,say:'I love this song',val:'MUSIC PLAYING',fx:[[26,12,note],[46,15,note]]},
 steps:{pose:'lie',say:'My legs are finished',val:'10,240 STEPS',eve:1},
 lazy:{pose:'wave',x:45,eve:1,say:'Shall we go for a walk?',val:'1,200 STEPS'},
 spend:{pose:'bill',x:39,say:'We bought WHAT?',val:'₹2,340 TODAY',fx:[[42,12,bang]]},
 tasks:{pose:'cheer',x:61,done:4,say:'All of them. Done!',val:'TASKS · 4/4',fx:[[60,13,["g"]],[68,15,["b"]],[65,14,["r"]],[59,19,["b"]],[69,20,["g"]]]},
 film:{pose:'sit',x:44,y:14,eve:1,say:'What a film!',val:'TICKET NO. 024',fx:[[50,15,["WgW","rWr","rWr"]]]},
 board:{pose:'reach',x:36,y:12,sticker:1,say:'Where should this go?',val:'NEW STICKER',fx:[[36,23,["mmmmmmm"]],[36,24,["m.....m"]],[36,25,["m.....m"]],[36,26,["m.....m"]],[43,9,["bbb","bWb","bbb"]]]},
 poke:{pose:'cross',x:46,say:'Please stop poking me',val:'3 POKES',fx:[[53,13,["WWWWWWW","WkWkWkW","WWWWWWW",".W....."]]]},
 sleep:{pose:'sleep',night:1,dark:1,say:'Zzz. Not now',val:'11:48 PM',short:'Asleep'},
 late:{pose:'sit',x:61,y:14,work:1,night:1,lamp:1,dark:1,say:'Still going? Me too',val:'WORK · 2H 05M'}};

const R=(x,y,w,h,r,f,o='')=>`<rect x="${x}" y="${y}" width="${w}" height="${h}" rx="${r}" fill="${f}" ${o}/>`;
const defs=`<defs><filter id="cs" x="-20%" y="-20%" width="140%" height="140%"><feGaussianBlur stdDeviation="3"/></filter><filter id="b2"><feGaussianBlur stdDeviation="2"/></filter><filter id="ks" x="-40%" y="-40%" width="180%" height="190%"><feDropShadow dx="0" dy="2" stdDeviation="1.8" flood-color="#000" flood-opacity=".45"/></filter>
<linearGradient id="gl" x1="0" y1="0" x2="1" y2="1"><stop offset="0" stop-color="#fff" stop-opacity=".2"/><stop offset=".3" stop-color="#fff" stop-opacity=".05"/><stop offset=".305" stop-color="#fff" stop-opacity="0"/></linearGradient>
<radialGradient id="vig" cx=".5" cy=".5" r=".72"><stop offset=".62" stop-color="#000" stop-opacity="0"/><stop offset="1" stop-color="#000" stop-opacity=".62"/></radialGradient>
<radialGradient id="tvs" cx=".3" cy=".12" r=".6"><stop offset="0" stop-color="#fff" stop-opacity=".26"/><stop offset="1" stop-color="#fff" stop-opacity="0"/></radialGradient>
<linearGradient id="wd" x1="0" y1="0" x2="0" y2="1"><stop offset="0" stop-color="#8A5836"/><stop offset=".5" stop-color="#744628"/><stop offset="1" stop-color="#57331C"/></linearGradient>
<filter id="grain" x="0" y="0" width="1" height="1"><feTurbulence type="fractalNoise" baseFrequency=".012 .32" numOctaves="3" seed="11"/><feColorMatrix values="0 0 0 0 .12  0 0 0 0 .05  0 0 0 0 .02  0 0 0 1.8 -.7"/></filter>
<linearGradient id="pn" x1="0" y1="0" x2="0" y2="1"><stop offset="0" stop-color="#3A3732"/><stop offset="1" stop-color="#24221E"/></linearGradient>
<radialGradient id="kn" cx=".35" cy=".28" r=".85"><stop offset="0" stop-color="#fdfcf8"/><stop offset=".5" stop-color="#BDB9AE"/><stop offset="1" stop-color="#6B685F"/></radialGradient></defs>`;
// the colours an old colour screen could show: few steps, a little washed out
const lcd=(c,n)=>{let a=hex(c).map(v=>Math.round(v/15)*15);a=mix(a,n?[70,84,96]:[206,212,176],n?.1:.17);return str(a);};
const crt=(c)=>{const a=hex(c),l=lum(a)*255;return str(a.map(v=>l+(v-l)*1.22+4));};
function pixels(o,ox,oy,px,cols,x0,f){const g=scene(o),t=theme('B',false,o);let s='';for(let y=0;y<RH;y++){let x=0;while(x<cols){const c=t(g[y][x+x0],x+x0,y);let n=1;while(x+n<cols&&t(g[y][x+x0+n],x+x0+n,y)===c)n++;s+=`<rect x="${ox+x*px}" y="${oy+y*px}" width="${n*px+.02}" height="${px+.02}" fill="${f(c)}"/>`;x+=n;}}return s;}
const cam=(o,cols)=>Math.max(0,Math.min(RW-cols,Math.round((o.cx??o.x+4)-cols/2)));
const shell=(W,dark,inner)=>R(3,6,W-6,168,24,'#000','opacity=".3" filter="url(#cs)"')+R(0,0,W,170,26,dark?'#2B2A26':'#E4E1D8')+inner+`<rect x=".5" y=".5" width="${W-1}" height="169" rx="25.5" fill="none" stroke="${dark?'#403E38':'#D3D0C6'}"/>`;
const lamp=(x,y)=>`<circle cx="${x}" cy="${y}" r="5" fill="#E8442A" opacity=".6" filter="url(#b2)"/><circle cx="${x}" cy="${y}" r="2.7" fill="#FF5A3C"/><circle cx="${x-.8}" cy="${y-.9}" r=".8" fill="#fff" opacity=".8"/>`;
function hand(o,W=348){const d=!!o.dark,ink=d?'#EFEDE6':'#26251F',mut=d?'#B0ADA2':'#5F5C52',wide=W>200,px=wide?10/3:11/3,cols=wide?82:33,sw=cols*px,sh=RH*px,bx=10,bw=W-20,bh=sh+(wide?16:14),ox=wide?bx+(bw-sw)/2+13:bx+(bw-sw)/2,oy=10+(bh-sh)/2,id='h'+u++;
 let s=R(bx-1,9,bw+2,bh+3,18,d?'#46443D':'#fff')+R(bx,10,bw,bh,17,d?'#121210':'#2C2B29');
 s+=`<clipPath id="${id}">${R(ox,oy,sw,sh,3,'#000')}</clipPath><g clip-path="url(#${id})"><g shape-rendering="crispEdges">${pixels(o,ox,oy,px,cols,wide?0:cam(o,cols),c=>lcd(c,o.night))}</g>`;
 for(let x=0;x<=cols;x++)s+=R(ox+x*px-.28,oy,.56,sh,0,'#E9EDCF',`opacity="${o.night?.07:.2}"`);for(let y=0;y<=RH;y++)s+=R(ox,oy+y*px-.28,sw,.56,0,'#E9EDCF',`opacity="${o.night?.07:.2}"`);
 s+=R(ox,oy,sw,3,0,'#000','opacity=".3" filter="url(#b2)"')+'</g>'+`<clipPath id="${id}g">${R(bx,10,bw,bh,17,'#000')}</clipPath><g clip-path="url(#${id}g)">${R(bx,10,bw,bh,0,'url(#gl)','opacity=".75"')}</g>`;
 if(wide){s+=lamp(25,56)+T(25,72,6.5,'ON','#A8A499','M','middle',.8);const cy=10+bh+(160-10-bh)/2+5;s+=T(18,cy+4.5,14,o.say,ink,'S')+T(W-18,cy+4,9.5,o.val,mut,'M','end',1);}
 else s+=T(W/2,155,12,o.short||o.say,ink,'S','middle');return shell(W,d,s);}
const tube=(x,y,w,h)=>{const b=5,q=17;return `M${x+q} ${y+2} Q${x+w/2} ${y-b+2} ${x+w-q} ${y+2} Q${x+w-1} ${y+3} ${x+w-1} ${y+q} Q${x+w+b-2} ${y+h/2} ${x+w-1} ${y+h-q} Q${x+w-1} ${y+h-3} ${x+w-q} ${y+h-2} Q${x+w/2} ${y+h+b-2} ${x+q} ${y+h-2} Q${x+1} ${y+h-3} ${x+1} ${y+h-q} Q${x-b+2} ${y+h/2} ${x+1} ${y+q} Q${x+1} ${y+3} ${x+q} ${y+2}Z`;};
const sub=(x,y,z,t,a='middle')=>`<text x="${x}" y="${y}" font-family="S,J" font-size="${z}" text-anchor="${a}" fill="#fff" stroke="#000" stroke-width="3" stroke-linejoin="round" paint-order="stroke" stroke-opacity=".75">${t}</text>`;
function tv(o,W=348){const d=!!o.dark,wide=W>200,id='v'+u++,px=wide?4:11/3;const bx=8,by=8,bw=W-16,bh=154;let s=`<clipPath id="${id}b">${R(bx,by,bw,bh,20,'#000')}</clipPath>`+R(bx-1,by-1,bw+2,bh+3,21,d?'#151412':'#B4AFA2')+R(bx,by,bw,bh,20,'url(#wd)')+`<g clip-path="url(#${id}b)">${R(bx,by,bw,bh,0,'#000','filter="url(#grain)" opacity=".75"')}</g><rect x="${bx+.7}" y="${by+.7}" width="${bw-1.4}" height="${bh-1.4}" rx="19.3" fill="none" stroke="#fff" stroke-opacity=".16"/>`;
 const X=18,Y=17,w=wide?248:126,h=136,cols=Math.ceil((w+4)/px),k=tube(X,Y,w,h),oy=Y-1;
 s+=R(X-5,Y-5,w+10,h+10,18,'#1A1815')+`<rect x="${X-4.4}" y="${Y-4.4}" width="${w+8.8}" height="${h+8.8}" rx="17.5" fill="none" stroke="#fff" stroke-opacity=".13"/><clipPath id="${id}"><path d="${k}"/></clipPath><g clip-path="url(#${id})">${R(X-3,Y-3,w+6,h+6,0,'#100E0C')}<g shape-rendering="crispEdges">${pixels(o,X-2,oy,px,cols,cam(o,cols),crt)}</g>`;
 s+=R(X-3,oy+RH*px-.5,w+6,30,0,crt(theme('B',false,o)('floor',30,31)));
 for(let y=Y-3;y<Y+h+4;y+=2.17)s+=R(X-3,y,w+6,.85,0,'#000','opacity=".2"');s+=`<text x="${X+13}" y="${Y+21}" font-family="P" font-size="${wide?12:9.5}" fill="#8CFF98" stroke="#06140A" stroke-width="3.4" stroke-linejoin="round" paint-order="stroke" stroke-opacity=".8">${(wide?o.osd:o.osd2||o.osd)}</text>`;
 s+=sub(X+w/2,Y+h-(wide?7.5:9),wide?13.5:11.5,wide?o.say:o.short||o.say)+R(X-3,Y-3,w+6,h+6,0,'url(#vig)')+R(X-3,Y-3,w+6,h+6,0,'url(#tvs)')+'</g>';
 if(wide){const px0=278,pw=54;s+=R(px0,12+3,pw,140,12,'url(#pn)')+`<rect x="${px0+.5}" y="15.5" width="${pw-1}" height="139" rx="11.5" fill="none" stroke="#fff" stroke-opacity=".12"/>`;const kx=px0+pw/2,ky=45;for(let i=0;i<7;i++){const a=(-210+i*40)*Math.PI/180;s+=`<circle cx="${kx+21.5*Math.cos(a)}" cy="${ky+21.5*Math.sin(a)}" r="1.05" fill="${i==o.ch?'#FF5A3C':'#8b877b'}"/>`;}
  s+=`<g filter="url(#ks)"><circle cx="${kx}" cy="${ky}" r="16.5" fill="url(#kn)"/></g><circle cx="${kx}" cy="${ky}" r="12" fill="none" stroke="#000" stroke-opacity=".14"/><g transform="translate(${kx} ${ky}) rotate(${-120+o.ch*40})">${R(-1.3,-15,2.6,11,1.3,'#26251F')}</g>`+T(kx,81,7,'CHANNEL','#B0ADA2','M','middle',.5);
  for(let i=0;i<7;i++)s+=R(px0+11,92+i*5.6,pw-22,2.4,1.2,'#0E0D0B')+R(px0+11,94.3+i*5.6,pw-22,.5,0,'#fff','opacity=".12"');s+=lamp(kx,143);}
 return shell(W,d,s);}
Object.assign(O.work,{osd:'WORK 1:20',osd2:'1:20',ch:0});Object.assign(O.music,{osd:'MUSIC',ch:1});Object.assign(O.spend,{osd:'TODAY RS 2340',ch:3});Object.assign(O.late,{osd:'WORK 2:05',ch:0});Object.assign(O.film,{osd:'TICKET 024',ch:4});Object.assign(O.sleep,{osd:'11:48 PM',cx:14,ch:6});
const at=(x,y,s,z=1)=>`<g transform="translate(${x} ${y}) scale(${z})">${s}</g>`,lab=(y,t)=>T(24,y,9.5,t,'#D9C7B2','M','start',1.1);
const page=(n,f)=>{const rows=[['YOU START WORKING','work'],['YOUR MUSIC PLAYS','music'],['A COSTLY DAY','spend'],['NIGHT, DARK MODE','late']],h=72+rows.length*206+176;return `<svg xmlns="http://www.w3.org/2000/svg" width="396" height="${h}">${defs}${R(0,0,396,h,0,'#4A2F1A')}`+T(24,42,20,n,'#fff','S')+rows.map(([t,k],i)=>lab(72+i*206,t)+at(24,84+i*206,f(O[k]))).join('')+lab(72+rows.length*206,'SMALL SIZE')+at(24,84+rows.length*206,f(O.work,162),.8)+at(24+348-162*.8,84+rows.length*206,f(O.sleep,162),.8)+'</svg>';};
(async()=>{const br=await chromium.launch();const p=await br.newPage({deviceScaleFactor:3});for(const [n,t,f] of [['1','1 · Colour handheld',hand],['2','2 · Little TV',tv]]){const s=page(t,f),h=+s.match(/height="(\d+)"/)[1];await p.setViewportSize({width:396,height:h});await p.setContent(`<style>${css}</style>${s}`);await p.evaluate(()=>document.fonts.ready);await p.waitForTimeout(250);await p.screenshot({path:`../out/retro-${n}.png`});}await br.close();})();
