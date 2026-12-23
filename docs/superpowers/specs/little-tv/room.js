const {chromium}=require('playwright'),fs=require('fs');
const F='/home/user/my-wedgits/app/src/main/res/font/',ff=(n,p)=>`@font-face{font-family:${n};src:url(data:font/ttf;base64,${fs.readFileSync(F+p).toString('base64')})}`;
const css=ff('M','dmmono_medium.ttf')+ff('J','jakarta_medium.ttf')+ff('S','jakarta_semibold.ttf')+'body{margin:0}svg{display:block}';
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
const defs='<defs><filter id="cs" x="-20%" y="-20%" width="140%" height="140%"><feGaussianBlur stdDeviation="3"/></filter></defs>',lab=(y,t)=>T(24,y,9.5,t,'#D9C7B2','M','start',1.1),at=(x,y,s,z=1)=>`<g transform="translate(${x} ${y}) scale(${z})">${s}</g>`;
const wrap=(h,s)=>`<svg xmlns="http://www.w3.org/2000/svg" width="396" height="${h}">${defs}<rect width="396" height="${h}" fill="#4A2F1A"/>${s}</svg>`;
const look=(k,n)=>wrap(880,T(24,42,20,n,'#fff','S')+lab(72,'YOU START WORKING')+at(24,84,card(k,O.work))+lab(284,'YOUR MUSIC PLAYS')+at(24,296,card(k,O.music))+lab(496,'NIGHT, DARK MODE')+at(24,508,card(k,O.late))+lab(708,'SMALL SIZE')+at(24,720,card(k,O.work,162,68),.8)+at(24+348-162*.8,720,card(k,O.sleep,162,10),.8));
const list=(n,L)=>wrap(84+L.length*206,T(24,42,20,n,'#fff','S')+L.map(([t,o],i)=>lab(72+i*206,t)+at(24,84+i*206,card(PICK,O[o]))).join(''));const PICK='B';
(async()=>{const br=await chromium.launch();const p=await br.newPage({deviceScaleFactor:3});const go=async(n,s)=>{const h=+s.match(/height="(\d+)"/)[1];await p.setViewportSize({width:396,height:h});await p.setContent(`<style>${css}</style>${s}`);await p.evaluate(()=>document.fonts.ready);await p.waitForTimeout(120);await p.screenshot({path:`../out/man-${n}.png`});};
 await go('look-A',look('A','A · Ink'));await go('look-B',look('B','B · Colour'));await go('look-C',look('C','C · Old handheld'));
 await go('react-1',list('How he reacts · 1',[['WORK METER: YOU START','work'],['WORK METER: YOU STOP','brk'],['MUSIC AND VINYL: A SONG PLAYS','music'],['WORK AND MUSIC TOGETHER','both']]));
 await go('react-2',list('How he reacts · 2',[['STEPS: YOU REACH YOUR GOAL','steps'],['STEPS: HARDLY ANY BY EVENING','lazy'],['SPEND: A COSTLY DAY','spend'],['TASKS: ALL DONE','tasks']]));
 await go('react-3',list('How he reacts · 3',[['TICKETS: A FILM YOU WATCHED','film'],['MOODBOARD: A NEW STICKER','board'],['YOU KEEP TAPPING HIM','poke'],['NIGHT','sleep']]));await br.close();})();
