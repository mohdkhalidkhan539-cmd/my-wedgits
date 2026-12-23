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

const N={A:'A · Time left',B:'B · Break',C:'C · Your week'};
const page=k=>{const c='#D9C7B2';return `<svg xmlns="http://www.w3.org/2000/svg" width="396" height="676" viewBox="0 0 396 676">${defs}<rect width="396" height="676" fill="#4A2F1A"/>`+T(24,42,20,N[k],'#fff','S')+L(24,72,'WORKING',c)+at(24,84,wide(k,true))+L(24,284,'ON A BREAK',c)+at(24,296,wide(k,false))+L(24,496,'SMALL SIZE',c)+at(24,507,`<g transform="scale(.86)">${small(k,true)}</g>`)+at(24+348-162*.86,507,`<g transform="scale(.86)">${small(k,false)}</g>`)+'</svg>';};
(async()=>{const br=await chromium.launch();const p=await br.newPage({viewport:{width:396,height:676},deviceScaleFactor:3});
 for(const k of 'ABC'){await p.setContent(`<style>${css}</style>${page(k)}`);await p.evaluate(()=>document.fonts.ready);await p.waitForTimeout(150);await p.screenshot({path:`../out/swap-${k}.png`});}await br.close();})();
