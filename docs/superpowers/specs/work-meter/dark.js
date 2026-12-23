const {chromium}=require('playwright'),fs=require('fs');
const F='/home/user/my-wedgits/app/src/main/res/font/';
const b=n=>`url(data:font/ttf;base64,${fs.readFileSync(F+n).toString('base64')})`;
const css=`@font-face{font-family:M;src:${b('dmmono_medium.ttf')}}@font-face{font-family:J;src:${b('jakarta_medium.ttf')}}@font-face{font-family:S;src:${b('jakarta_semibold.ttf')}}body{margin:0}svg{display:block}`;
const RED='#E8442A';let D=false,uid=0;
const P=()=>D?{bg:'#2B2A26',ink:'#EFEDE6',mut:'#B0ADA2',hair:'#403E38',key:'#3E3C36',dot:'#fff',lip:'#4a4841',lipd:'#121110'}:{bg:'#E4E1D8',ink:'#26251F',mut:'#5F5C52',hair:'#D3D0C6',key:'#F4F2EC',dot:'#26251F',lip:'#fff',lipd:'#B9B5A9'};
const T=(x,y,s,t,c,f='M',a='start',ls=0,o='')=>`<text x="${x}" y="${y}" font-family="${f},J" font-size="${s}" fill="${c}" text-anchor="${a}" letter-spacing="${ls}" ${o}>${t}</text>`;
const L=(x,y,t,c,a='start',s=9.5)=>T(x,y,s,t,c,'M',a,1.1);
const R=(x,y,w,h,r,f,o='')=>`<rect x="${x}" y="${y}" width="${w}" height="${h}" rx="${r}" fill="${f}" ${o}/>`;
const defs=`<defs>
<linearGradient id="gl" x1="0" y1="0" x2="0" y2="1"><stop offset="0" stop-color="#170605"/><stop offset=".5" stop-color="#240907"/><stop offset="1" stop-color="#1a0605"/></linearGradient>
<linearGradient id="shine" x1="0" y1="0" x2="1" y2="1"><stop offset="0" stop-color="#fff" stop-opacity=".17"/><stop offset=".38" stop-color="#fff" stop-opacity=".05"/><stop offset=".385" stop-color="#fff" stop-opacity="0"/></linearGradient>
<radialGradient id="warm" cx=".5" cy=".5" r=".6"><stop offset="0" stop-color="#ff2a12" stop-opacity=".2"/><stop offset="1" stop-color="#ff2a12" stop-opacity="0"/></radialGradient>
<filter id="g1" x="-30%" y="-60%" width="160%" height="220%"><feGaussianBlur stdDeviation="5"/></filter>
<filter id="g2" x="-30%" y="-60%" width="160%" height="220%"><feGaussianBlur stdDeviation="1.5"/></filter>
<filter id="ss" x="-30%" y="-30%" width="160%" height="180%"><feDropShadow dx="0" dy="1.6" stdDeviation="1.5" flood-color="#000" flood-opacity=".3"/></filter>
<filter id="cs" x="-20%" y="-20%" width="140%" height="140%"><feGaussianBlur stdDeviation="3"/></filter></defs>`;
// seven-segment signs, leaning a little like the real ones
const ON={0:'abcdef',1:'bc',2:'abged',3:'abgcd',4:'fgbc',5:'afgcd',6:'afgedc',7:'abc',8:'abcdefg',9:'abcdfg'};
function sg(h){const w=h*.56,t=h*.115,g=h*.018,m=h/2;const H=(y)=>`M${t*.55+g} ${y} l${t/2} ${-t/2} H${w-t*1.05-g} l${t/2} ${t/2} l${-t/2} ${t/2} H${t*1.05+g} Z`;
 const V=(x,y0,y1)=>`M${x} ${y0+g} l${t/2} ${t/2} V${y1-t/2-g} l${-t/2} ${t/2} l${-t/2} ${-t/2} V${y0+t/2+g} Z`;const l=t/2,r=w-t/2;
 return {w,a:H(l),d:H(h-l),g:H(m),f:V(l,l,m),e:V(l,m,h-l),b:V(r,l,m),c:V(r,m,h-l)};}
const adv=(c,h)=>c==':'?h*.3:h*.74;const width=(t,h)=>[...t].reduce((a,c)=>a+adv(c,h),0)-h*.18;
/** right edge at x */
function led(x,y,h,txt,level){const s=sg(h);let off='',on='',cx=x-width(txt,h);for(const c of txt){
  if(c==':'){const q=h*.062,k=cx+h*.02;const p=`<circle cx="${k+q}" cy="${h*.31}" r="${q}"/><circle cx="${k+q}" cy="${h*.69}" r="${q}"/>`;on+=p;}
  else for(const k of 'abcdefg'){const p=`<path transform="translate(${cx} 0)" d="${s[k]}"/>`;if(c!=' '&&ON[c].includes(k))on+=p;else off+=p;}
  cx+=adv(c,h);}
 const tr=`transform="translate(${h*.1} ${y}) translate(${x} 0) skewX(-6) translate(${-x} 0)"`;
 return `<g ${tr}><g fill="#ff3a20" opacity=".075">${off}</g>`+(level==1?`<g fill="#ff1e08" opacity=".75" filter="url(#g1)">${on}</g><g fill="#ff2a12" opacity=".9" filter="url(#g2)">${on}</g><g fill="#ff4a30">${on}</g><g fill="#ffb09c" opacity=".35" filter="url(#g2)">${on}</g>`:`<g fill="#ff3a20" opacity=".5">${on}</g>`)+`</g>`;}
function glass(x,y,w,h,r,inner,on){const p=P(),id='clip'+uid++;return R(x-2,y-2.5,w+4,h+4,r+2,p.lipd)+R(x-2,y-.5,w+4,h+4,r+2,p.lip)+R(x-1.5,y-1.5,w+3,h+3,r+1.5,'#0b0a09')
 +`<clipPath id="${id}">${R(x,y,w,h,r,'#000')}</clipPath><g clip-path="url(#${id})">`+R(x,y,w,h,0,'url(#gl)')+(on?R(x,y,w,h,0,'url(#warm)'):'')+inner+R(x,y,w,5,0,'#000','opacity=".4" filter="url(#g2)"')+R(x,y,w,h,0,'url(#shine)')+'</g>';}
const gp='#C9897C';// printing on the glass
function lamp(x,y,on){const p=P();return on?`<circle cx="${x}" cy="${y}" r="7" fill="${RED}" opacity=".45" filter="url(#g2)"/><circle cx="${x}" cy="${y}" r="4" fill="#ff4a30"/><circle cx="${x-1.1}" cy="${y-1.2}" r="1.2" fill="#fff" opacity=".75"/>`:`<circle cx="${x}" cy="${y}" r="4" fill="${D?'#151412':'#4a2a24'}"/><circle cx="${x-1.1}" cy="${y-1.2}" r="1" fill="#fff" opacity=".3"/>`;}
function key(x,y,w,h,on,s=13){const p=P(),f=on?p.key:p.ink,c=on?p.ink:p.bg;const r=Math.min(w,h)/2>30?20:h/2;return `<g filter="url(#ss)">${R(x,y,w,h,r,f)}</g>`+T(x+w/2+.7,y+h/2+s*.35,s,on?'STOP':'START',c,'M','middle',1.4);}
function card(w,h){const p=P();let s=R(3,6,w-6,h-2,24,'#000','opacity=".3" filter="url(#cs)"')+R(0,0,w,h,26,p.bg);for(let y=8;y<h-3;y+=14)for(let x=8;x<w-3;x+=14)if(!((x<16||x>w-16)&&(y<16||y>h-16)))s+=`<circle cx="${x}" cy="${y}" r=".6" fill="${p.dot}" opacity="${D?.06:.14}"/>`;return s+`<rect x=".5" y=".5" width="${w-1}" height="${h-1}" rx="25.5" fill="none" stroke="${p.hair}"/>`;}

const bar=(x,y,w,h,lv)=>lv==2?`<rect x="${x}" y="${y}" width="${w}" height="${h}" rx="1" fill="#ff2a12" filter="url(#g2)" opacity=".8"/>`+R(x,y,w,h,1,'#ff4a30'):R(x,y,w,h,1,'#ff3a20',`opacity="${lv==1?.5:.1}"`);
/** ten lights that fill up to the day's goal */
const goal=(x,y,w,n,on,h=5)=>{let s='';const g=2.4,c=(w-9*g)/10;for(let i=0;i<10;i++)s+=bar(x+i*(c+g),y,c,h,i<n?(on?2:1):0);return s;};
/** the week, a column a day, a light an hour and a half */
const week=(x,y,w,n,on,today,lab=true)=>{let s='';const v=[5,5,today,0,0,0,0],p=w/7,cw=p-4.5;[...'MTWTFSS'].forEach((d,i)=>{for(let j=0;j<n;j++)s+=bar(x+i*p+2,y+(n-1-j)*4.6,cw,3,j<v[i]?(i==2&&on?2:1):0);if(lab)s+=T(x+i*p+2+cw/2,y+n*4.6+8,7.5,d,i==2?'#FFB3A4':gp,'M','middle');});return s;};
function side(k,x,r,on){const row=(y,l,t,lv)=>L(x,y+16.5,l,gp,'start',8.5)+led(r,y+2,20,t,lv);
 if(k=='A')return L(x,31,'LEFT',gp,'start',8.5)+led(r,22,21,on?' 2:20':' 3:40',on?1:0)+goal(x,49,r-x+2,on?7:5,on)+R(x-14,63,130,1,0,'#000','opacity=".5"')+L(x,86,on?'TODAY':'WEEK',gp,'start',8.5)+led(r,76,21,on?' 4:40':'17:05',on?1:0);
 if(k=='B')return L(x,37,'BREAK',gp,'start',8.5)+led(r,27,21,on?' 0:35':'12:40',on?0:1)+R(x-14,60,130,1,0,'#000','opacity=".5"')+L(x,84,on?'TODAY':'WEEK',gp,'start',8.5)+led(r,74,21,on?' 4:40':'17:05',on?1:0);
 return L(x,34,on?'TODAY':'WEEK',gp,'start',8.5)+led(r,24,20,on?' 4:40':'17:05',on?1:0)+week(x-1,56,r-x+4,7,on,on?3:2);}
function wide(k,on){const p=P();let s=card(348,170);const x=13,w=322,m=192;
 s+=glass(x,13,w,94,14,L(x+14,31,on?'TIME':'TODAY',gp,'start',8.5)+led(x+m-17,46,41,on?'1:20:45':'3:20:00',on?1:0)+R(x+m,13,1,94,0,'#000','opacity=".5"')+side(k,x+m+14,x+w-15,on),on);
 s+=lamp(24,138,on)+T(36,136.5,12.5,on?'WORKING':'ON BREAK',p.ink,'M','start',1.1)+L(36,150,on?'SINCE 4:10':'SINCE 5:30',p.mut,'start',8.5);
 return s+key(185,119,150,39,on);}
function small(k,on){let s=card(162,170);let low=k=='A'?L(23,91,'LEFT',gp,'start',8.5)+led(138,80,17,on?' 2:20':' 3:40',on?1:0):k=='B'?L(23,91,'BREAK',gp,'start',8.5)+led(138,80,17,on?' 0:35':'12:40',on?0:1):week(22,78,120,5,on,on?3:2,false);
 s+=glass(12,12,138,94,12,L(23,29,on?'TIME':'TODAY',gp,'start',8.5)+led(138,39,27.5,on?'1:20:45':'3:20:00',on?1:0)+low,on);return s+key(12,117,138,42,on);}
const at=(x,y,s)=>`<g transform="translate(${x} ${y})">${s}</g>`;


const W=400,H=860,I=INK2(),pap='#EFEDE6',trk='#D3D0C6';function INK2(){return '#26251F'}const MU='#5F5C52',HA='#CFCCC1';
const hm=m=>`${Math.floor(m/60)}h ${String(m%60).padStart(2,'0')}m`,cl=m=>`${Math.floor(m/60)}:${String(m%60).padStart(2,'0')}`;
const line=(y,x0=22,x1=378)=>`<line x1="${x0}" x2="${x1}" y1="${y}" y2="${y}" stroke="${HA}"/>`;
const J=(x,y,s,t,c=I,a='start',f='J')=>T(x,y,s,t,c,f,a,s>30?-1:0);
function frame(sel,right,body,k){let s=R(0,0,W,H,0,'#E4E1D8');for(let y=10;y<H;y+=20)for(let x=10;x<W;x+=20)s+=`<circle cx="${x}" cy="${y}" r=".7" fill="#26251F" opacity=".12"/>`;
 s+=J(22,56,18,'Work',I,'start','S')+L(378,54,right,MU,'end')+R(22,76,356,40,20,trk);['TODAY','WEEK','MONTH'].forEach((t,i)=>{const x=25+i*116.7;if(i==sel)s+=`<g filter="url(#ss)">${R(x,79,116.7,34,17,'#F4F2EC')}</g>`;s+=L(x+58.8,99.5,t,i==sel?I:MU,'middle');});
 return s+body+(k||'');}
const ink=(t,on)=>`<g filter="url(#ss)">${R(22,794,356,50,25,on?'#F4F2EC':I)}</g>`+T(200.7,823.5,12.5,t,on?I:'#E4E1D8','M','middle',1.3);
const head=(y,a,b)=>L(22,y,a,MU)+L(378,y,b,I,'end')+line(y+11);
function row(y,n,t,sub,r,o={}){return (o.red?`<circle cx="27" cy="${y+21}" r="3.8" fill="${RED}"/>`:L(22,y+24.5,n,MU))+J(46,y+(sub?21:26),15,t)+(sub?L(46,y+36,sub,o.redsub?RED:MU,'start',8.5):'')+T(378,y+26,13,r,o.dim?MU:I,'M','end')+line(y+48);}
function today(){let s=glass(22,134,356,196,18,L(38,156,'TIME',gp)+L(362,156,'SINCE 4:10',gp,'end')+led(353,172,67,'1:20:45',1)+R(22,258,356,1,0,'#000','opacity=".55"')+R(200,258,1,72,0,'#000','opacity=".55"')
  +L(38,281,'TODAY',gp)+led(182,268,25,' 4:40',1)+L(216,281,'LEFT',gp)+led(358,268,25,' 2:20',1)+goal(38,308,322,7,true,7),true);
 s+=head(364,'3 SITTINGS','4H 40M');let y=375;
 const br=(y,t)=>L(46,y+17,'BREAK',MU,'start',8.5)+T(378,y+17.5,11,t,MU,'M','end')+line(y+27);
 s+=row(y,'01','10:15 to 11:35','','1h 20m');y+=48;s+=br(y,'2h 10m');y+=27;s+=row(y,'02','1:45 to 3:45','','2h 00m');y+=48;s+=br(y,'25m');y+=27;s+=row(y,'03','4:10 to now','','1h 20m',{red:1});y+=48;
 s+=J(22,y+28,15,'+ Add time I forgot',MU)+line(y+44);y+=78;s+=head(y,'DAY\'S GOAL','');y+=11;
 s+=J(22,y+33,17,'7 hours')+['−','+'].map((c,i)=>`<g filter="url(#ss)">${R(286+i*48,y+10,44,34,17,'#F4F2EC')}</g>`+T(308+i*48,y+32.5,17,c,I,'M','middle')).join('');
 return frame(0,'WED 23 DEC',s,ink('STOP',true));}
function wk(){const v=[410,415,280,0,0,0,0];let b='';const n=14,p=46,x0=44;'MTWTFSS'.split('').forEach((d,i)=>{const k=Math.round(v[i]/30);for(let j=0;j<n;j++)b+=bar(x0+i*p,331-j*7,36,4.4,j<k?(i==2?2:1):0);b+=T(x0+i*p+18,352,9.5,d,i==2?'#FFB3A4':gp,'M','middle');});
 b+=`<line x1="34" x2="366" y1="235.5" y2="235.5" stroke="#ffb09c" stroke-opacity=".55" stroke-dasharray="3 4"/>`+L(363,230,'GOAL 7H',gp,'end',8.5);
 let s=L(22,144,'THIS WEEK',MU)+J(20,186,42,'18h 25m',I,'start','S')+L(378,184,'1H 10M MORE THAN',MU,'end',8.5)+L(378,170,'',MU,'end')+L(378,197,'LAST WEEK BY NOW',MU,'end',8.5)+glass(22,212,356,152,18,`<g>${b}</g>`,true);
 s+=head(398,'DAYS','WORKED');let y=409;
 s+=row(y,'01','Monday','9:30 TO 6:40 · 3 SITTINGS','6h 50m');y+=48;s+=row(y,'02','Tuesday','10:00 TO 7:15 · 4 SITTINGS','6h 55m');y+=48;s+=row(y,'03','Wednesday','10:15 TO NOW · 3 SITTINGS','4h 40m',{red:1});y+=48;
 y+=30;s+=head(y,'GOOD TO KNOW','');y+=11;for(const [a,c] of [['A usual day','6h 03m'],['Longest sitting','2h 45m'],['You mostly start at','10:00']]){s+=J(22,y+26,15,a)+T(378,y+26,13,c,I,'M','end')+line(y+42);y+=42;}
 return frame(1,'21 TO 27 DEC',s,ink('STOP',true));}
const D12=[380,425,0,445,350,120,0,430,390,460,310,425,0,0,395,440,365,430,280,150,410,415,280];
function mon(){const tot=D12.reduce((a,b)=>a+b),days=D12.filter(x=>x).length,hit=D12.filter(x=>x>=420).length;let s=L(22,144,'THIS MONTH',MU)+J(20,186,42,hm(tot),I,'start','S')+L(378,184,`${hit} DAYS REACHED 7H`,MU,'end',8.5);
 'MTWTFSS'.split('').forEach((d,i)=>s+=L(45.5+i*51.4,218,d,MU,'middle'));
 for(let d=1;d<=31;d++){const c=d,x=22+(c%7)*51.4,y=230+Math.floor(c/7)*53,v=D12[d-1],now=d==23,sel=now;const has=d<=23;if(has)s+=R(x,y,47,47,11,sel?I:pap);const ic=sel?'#E4E1D8':has?I:MU;s+=J(x+23.5,y+(has?21:28),14,d,ic,'middle');if(has)s+=T(x+23.5,y+34,9,v?cl(v):'·',sel?'#E4E1D8':MU,'M','middle');if(v>=420)s+=R(x+14.5,y+39.5,18,2.6,1.3,I);}
 s+=R(22,508,18,2.6,1.3,I)+L(48,512.5,'REACHED YOUR GOAL',MU,'start',8.5);
 let y=544;s+=head(y,'WED 23','4H 40M');y+=11;s+=row(y,'01','10:15 to 11:35','','1h 20m')+row(y+48,'02','1:45 to 3:45','','2h 00m')+row(y+96,'03','4:10 to now','','1h 20m',{red:1});
 return frame(2,'‹  DECEMBER  ›',s,ink('STOP',true));}
function fix(){let s=today()+R(0,0,W,H,0,'#000','opacity=".42"')+R(0,452,W,H,28,'#E4E1D8')+R(180,464,40,4,2,trk);
 s+=J(22,506,18,'Fix this sitting',I,'start','S')+L(378,504,'02 · TODAY',MU,'end');
 const t=(y,l,v)=>L(22,y+34,l,MU)+T(200,y+38,24,v,I,'M','middle')+[['−5',270],['+5',326]].map(([c,x])=>`<g filter="url(#ss)">${R(x,y+10,52,38,19,'#F4F2EC')}</g>`+T(x+26,y+33.5,13,c,I,'M','middle')).join('')+line(y+60);
 s+=line(526)+t(527,'STARTED','1:45 PM')+t(588,'STOPPED','3:45 PM')+L(22,684,'WORKED',MU)+T(378,686,17,'2h 00m',I,'M','end')+line(706);
 s+=`<g filter="url(#ss)">${R(22,736,112,50,25,'#F4F2EC')}</g>`+T(78.5,765.5,12.5,'DELETE',RED,'M','middle',1.2)+`<g filter="url(#ss)">${R(146,736,232,50,25,I)}</g>`+T(262.5,765.5,12.5,'SAVE','#E4E1D8','M','middle',1.3);return s;}

const MAP={'#26251F':'#EFEDE6','#E4E1D8':'#2B2A26','#5F5C52':'#B0ADA2','#CFCCC1':'#45433C','#D3D0C6':'#1C1B18','#F4F2EC':'#4A4841','#EFEDE6':'#383731','#E8442A':'#FF5A3C'};
const dark=t=>t.replace(/#[0-9A-F]{6}\b/g,c=>MAP[c]||c).replace(/opacity="\.12"/g,'opacity=".055"');
const c='#D9C7B2';
const widget=()=>{D=true;const s=`<svg xmlns="http://www.w3.org/2000/svg" width="396" height="676" viewBox="0 0 396 676">${defs}<rect width="396" height="676" fill="#4A2F1A"/>`+T(24,42,20,'Widget in dark mode','#fff','S')+L(24,72,'WORKING',c)+at(24,84,wide('C',true))+L(24,284,'ON A BREAK',c)+at(24,296,wide('C',false))+L(24,496,'SMALL SIZE',c)+at(24,507,`<g transform="scale(.86)">${small('C',true)}</g>`)+at(24+348-162*.86,507,`<g transform="scale(.86)">${small('C',false)}</g>`)+'</svg>';return s;};
(async()=>{const br=await chromium.launch();const p=await br.newPage({viewport:{width:W,height:H},deviceScaleFactor:3});
 const go=async(n,svg,w,h)=>{await p.setViewportSize({width:w,height:h});await p.setContent(`<style>${css}</style>${svg}`);await p.evaluate(()=>document.fonts.ready);await p.waitForTimeout(150);await p.screenshot({path:`../out/dark-${n}.png`});};
 await go('0-widget',widget(),396,676);D=true;
 for(const [n,f] of [['1-today',today],['2-week',wk],['3-month',mon],['4-fix',fix]])await go(n,`<svg xmlns="http://www.w3.org/2000/svg" width="400" height="860">${defs}${dark(f())}</svg>`,W,H);await br.close();})();
