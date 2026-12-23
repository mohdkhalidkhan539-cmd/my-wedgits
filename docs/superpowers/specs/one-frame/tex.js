const {chromium}=require('playwright'),fs=require('fs');const F='/home/user/my-wedgits/app/src/main/res/font/';
const files=fs.readdirSync(F);const pick=r=>files.find(f=>r.test(f));
const ff=(n,r)=>{const f=pick(r);if(!f)throw n;return `@font-face{font-family:${n};src:url(data:font/ttf;base64,${fs.readFileSync(F+f).toString('base64')})}`};
const css=ff('Mono',/mono.*(medium|regular)|mono/i)+ff('Sans',/jakarta.*semi|semibold(?<!oswald_semibold)|jakarta/i)+ff('Hand',/caveat/i);
const page=()=>{
const K=3;let R=7;const rnd=()=>(R=(R*16807)%2147483647)/2147483647;
const lg=(c,x0,y0,x1,y1,...s)=>{const g=c.createLinearGradient(x0,y0,x1,y1);s.forEach((v,i)=>g.addColorStop(i/(s.length-1),v));return g};
const rg=(c,x,y,r,...s)=>{const g=c.createRadialGradient(x,y,0,x,y,r);s.forEach((v,i)=>g.addColorStop(i/(s.length-1),v));return g};
const rr=(c,x,y,w,h,r)=>{c.beginPath();c.roundRect(x,y,w,h,r)};
const cir=(c,x,y,r,f)=>{c.beginPath();c.arc(x,y,r,0,7);c.fillStyle=f;c.fill()};
// painted stand-in photos, 300x200
const ph={
 sea(c){c.fillStyle=lg(c,0,0,0,120,'#3b4a7c','#d97b66','#ffd08a');c.fillRect(0,0,300,120);cir(c,190,104,60,rg(c,190,104,60,'#fff3c4cc','#ffd08a00'));cir(c,190,104,17,'#fff2c9');c.fillStyle=lg(c,0,118,0,200,'#c9785f','#2f3a5f');c.fillRect(0,118,300,82);for(let i=0;i<60;i++){const y=120+rnd()*78;c.fillStyle='rgba(255,226,170,'+(.6-(y-120)/160)+')';c.fillRect(190+(rnd()-.5)*(20+(y-118)*1.1)-9,y,18*rnd()+4,1.6)}c.fillStyle='#1b2038';c.beginPath();c.moveTo(0,200);c.lineTo(0,150);c.quadraticCurveTo(60,150,110,200);c.fill();c.fillRect(48,118,5,40);cir(c,50.5,113,7,'#1b2038')},
 chai(c){c.fillStyle=lg(c,0,0,300,200,'#a9714a','#6d4227');c.fillRect(0,0,300,200);for(let i=0;i<26;i++){c.strokeStyle='rgba(40,18,6,'+rnd()*.22+')';c.lineWidth=1+rnd()*2;c.beginPath();const y=rnd()*200;c.moveTo(0,y);c.bezierCurveTo(100,y+8,200,y-8,300,y+4);c.stroke()}cir(c,152,112,74,'rgba(20,8,0,.35)');cir(c,146,100,72,'#efe7da');cir(c,146,100,60,'#dcd1bf');cir(c,146,100,44,'#fbf7ef');cir(c,146,100,38,rg(c,136,90,46,'#dba06a','#b06f3c'));cir(c,130,88,6,'#f0c493');c.fillStyle='#fbf7ef';rr(c,186,88,28,22,10);c.fill();c.fillStyle='#d9a95f';c.save();c.translate(236,150);c.rotate(-.4);rr(c,-26,-14,52,28,6);c.fill();c.fillStyle='#b98540';for(let i=0;i<8;i++)c.fillRect(-20+i%4*12,-7+(i>>2)*11,3,3);c.restore()},
 night(c){c.fillStyle=lg(c,0,0,0,200,'#0d1330','#2b1f45','#120d1e');c.fillRect(0,0,300,200);for(let i=0;i<46;i++){const x=rnd()*300,y=50+rnd()*85,r=4+rnd()*13;cir(c,x,y,r,['#ffb84d','#ff6a4a','#7ad0ff','#ffe39a','#ff8ab0'][i%5]+(i%3?'66':'99'))}c.fillStyle=lg(c,0,140,0,200,'#1a1430','#5b3b3b');c.fillRect(0,140,300,60);c.fillStyle='#f6c414';rr(c,96,108,92,46,10);c.fill();c.fillStyle='#1c7a45';c.fillRect(96,134,92,14);c.fillStyle='#1a1a22';rr(c,108,114,28,20,4);c.fill();rr(c,142,114,34,20,4);c.fill();cir(c,116,156,9,'#0b0b10');cir(c,170,156,9,'#0b0b10');cir(c,190,142,24,rg(c,190,142,24,'#fff6c8','#fff6c800'))},
 hills(c){c.fillStyle=lg(c,0,0,0,150,'#8fc3dc','#e6efe6');c.fillRect(0,0,300,200);['#9db8bd','#6f979b','#4b7a6a','#2f5a45'].forEach((k,i)=>{c.fillStyle=k;c.beginPath();c.moveTo(0,200);const b=78+i*28;for(let x=0;x<=300;x+=6)c.lineTo(x,b+Math.sin(x/(34-i*3)+i*2)*13-Math.sin(x/70+i)*17);c.lineTo(300,200);c.fill()});cir(c,60,42,15,'#fff8dc')},
 cat(c){c.fillStyle='#e8c9a6';c.fillRect(0,0,300,200);c.fillStyle='#8db0bf';rr(c,40,-20,220,150,6);c.fill();c.fillStyle='#cfe5ea';c.fillRect(52,0,94,120);c.fillRect(154,0,94,120);c.fillStyle='#b9835a';c.fillRect(0,130,300,70);c.fillStyle='#d98436';c.beginPath();c.ellipse(158,128,52,34,0,0,7);c.fill();cir(c,110,98,25,'#d98436');c.beginPath();c.moveTo(90,84);c.lineTo(92,58);c.lineTo(108,76);c.moveTo(114,76);c.lineTo(130,60);c.lineTo(131,86);c.fill();c.strokeStyle='#b9641f';c.lineWidth=5;for(let i=0;i<4;i++){c.beginPath();c.arc(150+i*15,100,16,.4,1.7);c.stroke()}c.strokeStyle='#d98436';c.lineWidth=13;c.lineCap='round';c.beginPath();c.moveTo(204,142);c.quadraticCurveTo(250,152,240,112);c.stroke();c.strokeStyle='#5a2d10';c.lineWidth=2.5;for(const x of[101,118]){c.beginPath();c.arc(x,97,4.5,.2,2.9);c.stroke()}cir(c,109,106,2.6,'#7a3520')},
 rain(c){c.fillStyle=lg(c,0,0,0,200,'#59717d','#9fb0ae','#47565a');c.fillRect(0,0,300,200);for(let i=0;i<14;i++)cir(c,rnd()*300,60+rnd()*110,14+rnd()*20,['#ffcf7a55','#ff866655','#c7e4ef44'][i%3]);for(let i=0;i<130;i++){const x=rnd()*300,y=rnd()*200,r=1+rnd()*3.4;cir(c,x,y,r,'rgba(235,245,248,.55)');cir(c,x+r*.3,y+r*.4,r*.6,'rgba(50,70,80,.35)')}c.fillStyle='#d9483b';c.beginPath();c.arc(160,140,44,Math.PI,0);c.fill();c.fillRect(158,140,4,44)},
 fruit(c){c.fillStyle='#2f7d74';c.fillRect(0,0,300,200);[[90,110,'#f5a623'],[160,86,'#f7b733'],[216,128,'#ef8f1c'],[146,150,'#f9c24d']].forEach(([x,y,k])=>{c.fillStyle='rgba(0,30,30,.3)';c.beginPath();c.ellipse(x+7,y+10,46,34,-.4,0,7);c.fill();c.fillStyle=rg(c,x-12,y-14,60,'#ffe28a',k);c.beginPath();c.ellipse(x,y,44,33,-.4,0,7);c.fill()});c.fillStyle='#8fc65a';c.beginPath();c.ellipse(196,58,30,9,-.5,0,7);c.fill()},
 bike(c){c.fillStyle='#e3b34f';c.fillRect(0,0,300,150);c.fillStyle='#c4933a';for(let y=0;y<150;y+=18)for(let x=(y/18%2)*22;x<300;x+=44)c.fillRect(x,y,42,1.2);c.fillStyle='#7f7466';c.fillRect(0,150,300,50);c.fillStyle='#2f6f8c';rr(c,16,18,58,132,3);c.fill();c.strokeStyle='#22201f';c.lineWidth=5;for(const x of[124,226]){c.beginPath();c.arc(x,132,33,0,7);c.stroke()}c.strokeStyle='#c73a2c';c.lineWidth=6;c.beginPath();c.moveTo(124,132);c.lineTo(154,86);c.lineTo(206,86);c.lineTo(172,132);c.lineTo(124,132);c.moveTo(154,86);c.lineTo(172,132);c.moveTo(226,132);c.lineTo(202,70);c.stroke();c.fillStyle='#22201f';rr(c,138,74,32,8,4);c.fill();rr(c,196,62,26,7,3);c.fill()}};
const names=Object.keys(ph),imgs={};
for(const n of names){const v=document.createElement('canvas');v.width=600;v.height=400;const c=v.getContext('2d');c.scale(2,2);R=11+n.length*37;ph[n](c);c.globalCompositeOperation='soft-light';c.fillStyle=lg(c,0,0,300,200,'#ffd9a0','#7a6a9a');c.globalAlpha=.4;c.fillRect(0,0,300,200);c.globalAlpha=1;c.globalCompositeOperation='source-over';c.fillStyle=rg(c,150,100,190,'#0000','#0000','#0000','#00000066');c.fillRect(0,0,300,200);for(let i=0;i<9000;i++){c.fillStyle=rnd()>.5?'rgba(255,255,255,.05)':'rgba(0,0,0,.06)';c.fillRect(rnd()*300,rnd()*200,1,1)}imgs[n]=v}

const FX={sea:190,chai:148,night:142,hills:75,cat:120,rain:160,fruit:150,bike:175};
const photo=(c,n,x,y,w,h,r=0)=>{c.save();rr(c,x,y,w,h,r);c.clip();c.imageSmoothingQuality='high';const s=Math.max(w/600,h/400);let ox=w/2-FX[n]*2*s;ox=Math.min(0,Math.max(w-600*s,ox));c.drawImage(imgs[n],x+ox,y+(h-400*s)/2,600*s,400*s);c.restore()};
const T=(c,s,x,y,z,f,col,al='left',sp=0)=>{c.font=z+'px '+f;c.letterSpacing=sp+'px';c.textAlign=al;c.fillStyle=col;c.fillText(s,x,y);c.letterSpacing='0px'};

const mk=(id,w,h)=>{const v=document.createElement('canvas');v.width=w;v.height=h;v.id=id;document.body.append(v);return v.getContext('2d')};
const RED='#e8442a',AMB='#f2a23c';
// film, 24 px a mm; frames run along its length. up: the pictures stand upright on a film that hangs down
const film=(id,list,no,up,lead,tail)=>{const M=24,P=38,Lm=lead+list.length*P+tail,W=Lm*M,H=35*M;const c=mk(id,up?H:W,up?W:H);
 // u along, v across
 const q=(u,v,l,w)=>up?[v*M,u*M,w*M,l*M]:[u*M,v*M,l*M,w*M];
 c.fillStyle='#1c1310';c.fillRect(0,0,c.canvas.width,c.canvas.height);
 list.forEach((n,i)=>{const [x,y,w,h]=q(lead+i*P+1,5.5,36,24);if(n)photo(c,n,x,y,w,h,14);else{rr(c,x,y,w,h,14);c.fillStyle=rg(c,x+w/2,y+h/2,Math.max(w,h)*.7,'#fdf6e6','#efdcb6');c.fill();const X=x+w/2,Y=y+h/2,r=up?100:112;cir(c,X,Y,r,RED);c.strokeStyle='#fff';c.lineWidth=r*.17;c.lineCap='round';c.beginPath();c.moveTo(X-r*.42,Y);c.lineTo(X+r*.42,Y);c.moveTo(X,Y-r*.42);c.lineTo(X,Y+r*.42);c.stroke()}});
 // printing along the edge, always along the film
 c.save();if(up){c.translate(H,0);c.rotate(Math.PI/2)}
 list.forEach((n,i)=>{const X=(lead+i*P)*M;T(c,String(no+i),X+40,H-8,42,'Mono',AMB);T(c,'▸ '+(no+i)+'A',X+490,H-8,38,'Mono',AMB);T(c,'STICKERBOOK  SAFETY FILM',X+60,30,28,'Mono',AMB,'left',2);for(let k=0;k<13;k++){c.fillStyle=AMB;c.fillRect(X+300+k*7,H-34,(k*7%3)+2,26)}});c.restore();
 // the holes: through
 c.globalCompositeOperation='destination-out';for(let u=1.2;u<Lm;u+=4.75)for(const v of[2.01,30.2]){const [x,y,w,h]=q(u,v,1.98,2.8);rr(c,x,y,w,h,11);c.fill()}
 c.globalCompositeOperation='source-over'};
film('film_wide',['sea','chai','hills',null],20,false,2,30);film('film_wide_done',['sea','chai','hills','cat'],20,false,2,30);
film('film_small',['chai','hills',null],21,false,2,30);film('film_small_done',['chai','hills','cat'],21,false,2,30);
film('film_app',['sea','chai','hills',null],20,true,2,7);film('film_app_done',['sea','chai','hills','rain'],20,true,2,7);
// label, 24 px a mm: round the can (78.5) by its height (42); what faces us is the middle
const lab=(id,mon,day,of,base,ink,side)=>{const c=mk(id,1884,1008);c.fillStyle=base;c.fillRect(0,0,1884,1008);
 c.fillStyle='#1d1b18';if(!side)c.fillRect(0,716,1884,292);else c.fillRect(0,0,1884,0);
 const X=942;
 if(!side){T(c,mon,X,215,132,'Sans',ink,'center',4);T(c,day,X,560,330,'Sans',ink,'center',-6);T(c,of,X,850,74,'Mono','#f4efe2','center',6);T(c,'35 MM · 31 EXP',X,935,40,'Mono','#b9b3a4','center',3)}
 else{// read along the can
  c.fillRect(0,700,1884,308);c.save();c.translate(X,0);c.rotate(-Math.PI/2);T(c,day,-650,92,270,'Sans',ink,'left',-6);T(c,mon,-318,8,96,'Sans',ink,'left',3);T(c,of,-312,88,50,'Mono',ink,'left',3);T(c,'35 MM',-945,-6,48,'Mono','#f4efe2','left',4);T(c,'31 EXP',-945,66,38,'Mono','#b9b3a4','left',4);c.restore()}
 // the checkered code on the far side, wear
 for(let i=0;i<12;i++){c.fillStyle=(i*5%3)?'#b9b6ae':'#16140f';c.fillRect(1380+(i%2)*110,120+(i>>1)*90,108,88)}
 for(let i=0;i<500;i++){c.fillStyle=rnd()>.5?'rgba(255,255,255,.05)':'rgba(0,0,0,.05)';c.fillRect(rnd()*1884,rnd()*1008,rnd()*40,1.5)}};
lab('lab_dec','DEC','23','OF 31','#f0b323','#231d10');lab('lab_app','DEC','23','OF 31','#f0b323','#231d10',true);
[['JUL','31','#5b8f86'],['AUG','29','#d98a3d'],['SEP','30','#7d9bb8'],['OCT','27','#a8563f'],['NOV','30','#8c9a5b']].forEach(([m,d,k])=>lab('lab_'+m,m,d,'OF '+({SEP:30,NOV:30}[m]||31),k,'#1f1b14'));
lab('lab_DEC2','DEC','22','OF 31','#f0b323','#231d10');
names.forEach(n=>{const c=mk('ph_'+n,600,400);c.drawImage(imgs[n],0,0)});
};
(async()=>{const b=await chromium.launch(),p=await b.newPage({viewport:{width:1300,height:900}});p.on('pageerror',e=>console.log(e));await p.setContent(`<style>${css}body{margin:0}</style><i style="font-family:Mono">a</i><i style="font-family:Sans">a</i><i style="font-family:Hand">a</i>`);await p.evaluate(()=>document.fonts.ready);await p.evaluate(page);const ids=await p.evaluate(()=>[...document.querySelectorAll('canvas')].map(v=>v.id));for(const k of ids){const d=await p.evaluate(k=>document.getElementById(k)?.toDataURL('image/png'),k);if(d)fs.writeFileSync(`tex/${k}.png`,Buffer.from(d.split(',')[1],'base64'))}await b.close()})()
