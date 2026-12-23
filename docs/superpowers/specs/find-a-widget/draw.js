const {chromium}=require('playwright'),fs=require('fs');const R='/home/user/my-wedgits/app/src/main/res/';
const b64=f=>fs.readFileSync(f).toString('base64');
const fonts=[['Mono','dmmono_medium'],['Sans','jakarta_semibold'],['Med','jakarta_medium']].map(([n,f])=>`@font-face{font-family:${n};src:url(data:font/ttf;base64,${b64(R+'font/'+f+'.ttf')})}`).join('');
const W=[['sticker','Sticker','ONE STICKER, SHUFFLED FOR YOU',170,178,1,'c'],['tasks','Tasks','TICK TASKS OFF RIGHT THERE',264,178,1,'d'],['steps','Steps',"TODAY'S STEPS AND YOUR GOAL",170,84,1,'d'],['spend','Spend','TAP WHAT YOU SPENT, SEE TODAY',264,178,1,'d'],['work','Work','TAP TO START, TAP TO STOP',356,178,0,'d'],['tickets','Tickets','THE FILMS YOU HAVE SEEN',356,178,0,'c'],['film','Film roll','ONE PHOTO A DAY, ON A FILM',356,178,0,'c'],['tv','TV','TAP HIM, OR TURN THE KNOB',356,178,1,'c'],['music','Music',"WHAT'S PLAYING IN ANY APP",170,178,0,'m'],['vinyl','Vinyl','TAP THE RECORD TO PLAY OR PAUSE',170,178,1,'m']].map(([id,name,tip,w,h,on,g])=>({id,name,tip,w,h,on,g}));
const by=id=>W.find(w=>w.id==id);
const pic={};for(const w of W)for(const d of[0,1])pic[w.id+d]='data:image/webp;base64,'+b64(R+(d?'drawable-night-nodpi':'drawable-nodpi')+`/picker_${w.id}.webp`);
const img=(w,d,wd,st='')=>`<img src="${pic[w.id+d]}" style="width:${wd}px;height:${wd*w.h/w.w}px;display:block;${st}">`;
const css=`${fonts}*{box-sizing:border-box;margin:0}body{background:#000}
.sheet{width:828px;height:930px;background:#4a2f1a;position:relative;overflow:hidden}.sheet>h1{position:absolute;left:24px;top:20px;font:23px Sans;color:#fff}.sheet>p{position:absolute;left:24px;top:53px;font:10px Mono;letter-spacing:.7px;color:#e2cdb8}
.lab{position:absolute;top:84px;font:9px Mono;letter-spacing:.8px;color:#d9bfa5}
.ph{position:absolute;top:108px;width:374px;height:814px;border-radius:44px;background:#0d0c0b;padding:7px;box-shadow:0 8px 14px #0005}
.sc{position:relative;width:360px;height:800px;border-radius:37px;overflow:hidden;background-color:var(--bg);background-image:radial-gradient(circle at 10px 10px,var(--dot) .8px,transparent 1.1px);background-size:20px 20px;color:var(--ink)}
.l{--bg:#e4e1d8;--paper:#efede6;--ink:#26251f;--mut:#5f5c52;--hair:#d3d0c6;--track:#d3d0c6;--knob:#f4f2ec;--dot:#26251f2e;--btn:#26251f;--bt:#efede6;--sh:#0003}
.d{--bg:#2b2a26;--paper:#34332e;--ink:#efede6;--mut:#b0ada2;--hair:#403e38;--track:#1c1b18;--knob:#4a4841;--dot:#efede61c;--btn:#efede6;--bt:#26251f;--sh:#0008}
.m{font-family:Mono;letter-spacing:.09em;color:var(--mut)}.a{position:absolute}
.btn{height:52px;border-radius:26px;background:var(--btn);color:var(--bt);font:12px/52px Mono;letter-spacing:.1em;text-align:center}
.bar{position:absolute;left:26px;top:12px;font:12px Sans}.bat{position:absolute;right:33px;top:15px;width:24px;height:11px;border:1.1px solid var(--ink);border-radius:3.5px}.bat:after{content:'';position:absolute;left:1px;top:1px;width:15px;bottom:1px;background:var(--ink);border-radius:1.5px}
.nav{position:absolute;left:125px;bottom:7px;width:110px;height:4px;border-radius:2px;background:var(--ink);opacity:.5}
.dot{width:5px;height:5px;border-radius:3px;background:var(--ink);display:inline-block}`;
const sc=(d,x,h)=>`<div class="ph" style="left:${x}px"><div class="sc ${d?'d':'l'}">${h}<div class="bar">9:41</div><div class="bat"></div><div class="nav"></div></div></div>`;
const sheet=(id,t,s,a,b,la,lb)=>`<div class="sheet" id="${id}"><h1>${t}</h1><p>${s}</p><div class="lab" style="left:34px">${la}</div><div class="lab" style="left:434px">${lb}</div>${sc(0,24,a)}${sc(1,424,b)}</div>`;
const head=(t,s)=>`<div class="a" style="left:24px;top:46px"><div style="font:27px Sans;letter-spacing:-.4px">${t}</div><div class="m" style="font-size:10px;margin-top:2px">${s}</div></div>`;
// ---- 1: all ten at once, in their real shapes
const plus=`<span style="width:26px;height:26px;border-radius:13px;background:var(--knob);box-shadow:0 2px 5px var(--sh);display:flex;align-items:center;justify-content:center"><svg width="12" height="12"><path d="M6 1v10M1 6h10" stroke="var(--ink)" stroke-width="1.9" stroke-linecap="round"/></svg></span>`;
const wall=d=>{const rows=[['tasks','spend',98],['steps','work',75],['sticker','tickets',98],['film','tv',75],['music','vinyl',98]];let y=112,h='';
 for(const [a,b,rh] of rows){[a,b].forEach((id,i)=>{const w=by(id),k=Math.min(148/w.w,rh/w.h);h+=`<div class="a" style="left:${24+i*164}px;top:${y}px;width:148px"><div style="height:${rh}px;display:flex;align-items:flex-end">${img(w,d,w.w*k)}</div><div style="display:flex;align-items:center;justify-content:space-between;height:26px;margin-top:3px"><span style="font:13.5px Sans">${w.name}</span>${w.on?'<span class="m" style="font-size:8.5px">ON HOME</span>':plus}</div></div>`});y+=rh+3+26+9}
 return head('Widgets','10 WIDGETS · 6 ON YOUR HOME SCREEN')+h};
const wallOpen=d=>{const w=by('film');return wall(d)+`<div class="a" style="inset:0;background:#000000a0"></div><div class="a" style="left:0;right:0;bottom:0;height:374px;border-radius:28px 28px 0 0;background:var(--bg)"><div class="a" style="left:24px;top:24px;font:24px Sans;letter-spacing:-.3px">${w.name}</div><div class="a m" style="left:24px;top:57px;font-size:10px">${w.tip}</div><div class="a" style="left:18px;top:92px">${img(w,d,324)}</div><div class="a btn" style="left:24px;right:24px;bottom:44px">+ ADD TO HOME SCREEN</div></div>`};
// ---- 2: the slider folded into a pad with every name on it
const pad=(d,id)=>{const w=by(id),order=['tasks','steps','spend','work','sticker','tickets','film','tv','music','vinyl'],bw=Math.min(312,300*w.w/w.h*.8,w.w/w.h<1.2?230:312);
 return head(w.name,w.tip)+`<div class="a" style="left:0;width:360px;top:112px;height:270px;display:flex;align-items:center;justify-content:center">${img(w,d,bw)}</div>
 <div class="a m" style="left:30px;top:396px;font-size:9px;display:flex;align-items:center;gap:7px"><i class="dot"></i>ON YOUR HOME SCREEN</div>
 <div class="a" style="left:24px;top:416px;width:312px;height:266px;border-radius:28px;background:var(--track);box-shadow:inset 0 1px 3px var(--sh);padding:8px">${order.map((o,i)=>{const q=by(o),on=o==id;return `<div class="a" style="left:${8+(i%2)*150}px;top:${8+(i>>1)*50}px;width:146px;height:50px;border-radius:25px;display:flex;align-items:center;padding:0 16px 0 18px;${on?'background:var(--knob);box-shadow:0 3px 8px var(--sh)':''}"><span style="font:14.5px Sans;flex:1;color:var(--ink);opacity:${on?1:.82}">${q.name}</span>${q.on?'<i class="dot"></i>':''}</div>`}).join('')}</div>
 <div class="a btn" style="left:24px;right:24px;top:698px">${w.on?'+ ADD ANOTHER':'+ ADD TO HOME SCREEN'}</div>`};
// ---- 3: a card box
const G={d:['#e3b341','#c79a33'],c:['#6b9d94','#4f7f77'],m:['#8a9fc0','#6b80a0']};
const box=(d,id)=>{const w=by(id),order=['tasks','steps','spend','work','sticker','tickets','film','tv','music','vinyl'];const card=d?['#e9e4d6','#cfc9b8']:['#f7f3e8','#e6e0cf'];const y0=392,st=31;let h='';
 h+=`<div class="a" style="left:14px;top:372px;width:332px;height:428px;background:${d?'#171613':'#8d897c'};border-radius:10px 10px 0 0;box-shadow:inset 0 14px 18px #0007"></div>`;
 order.forEach((o,i)=>{const q=by(o),out=o==id,x=[24,128,232][i%3],y=y0+i*st;
  if(out){h+=`<div class="a" style="left:26px;top:${y+22}px;width:308px;height:5px;border-radius:3px;background:#2b2820;box-shadow:0 1px 0 #fff9"></div>`;return}
  h+=`<div class="a" style="left:${x}px;top:${y-3}px;width:104px;height:34px;border-radius:9px 9px 0 0;background:linear-gradient(${G[q.g][0]},${G[q.g][1]});box-shadow:0 -1px 3px #0004,inset 0 1px 0 #fff5"></div><div class="a" style="left:22px;top:${y+22}px;width:316px;height:${700-y}px;background:linear-gradient(${card[0]},${card[1]} 60px);border-radius:3px;box-shadow:0 -2px 5px #0005,inset 0 1px 0 #fff"></div><div class="a" style="left:${x}px;top:${y-3}px;width:104px;height:26px;font:13px/27px Sans;color:#26221a;text-align:center">${q.name}</div>`});
 // the box's front
 h+=`<div class="a" style="left:8px;top:706px;width:344px;height:94px;border-radius:9px 9px 34px 34px;background:linear-gradient(${d?'#45433c,#36342e':'#d5d1c5,#bfbbae'});box-shadow:0 -5px 12px #0006,inset 0 1.5px 0 ${d?'#fff2':'#fffc'}"></div><div class="a btn" style="left:24px;right:24px;top:722px">${w.on?'+ ADD ANOTHER':'+ ADD TO HOME SCREEN'}</div>`;
 // the card that was pulled out
 const bw=w.w/w.h<1.2?176:280,x=[24,128,232][order.indexOf(id)%3];
 h+=`<div class="a" style="left:${x}px;top:106px;width:104px;height:34px;border-radius:9px 9px 0 0;background:linear-gradient(${G[w.g][0]},${G[w.g][1]});box-shadow:inset 0 1px 0 #fff5"></div><div class="a" style="left:18px;top:132px;width:324px;height:228px;border-radius:4px;background:linear-gradient(${card[0]},${card[1]});box-shadow:0 14px 26px #0006,0 2px 4px #0003,inset 0 1px 0 #fff"></div><div class="a" style="left:${x}px;top:106px;width:104px;font:13px/27px Sans;color:#26221a;text-align:center">${w.name}</div>
 <div class="a" style="left:18px;width:324px;top:140px;height:188px;display:flex;align-items:center;justify-content:center">${img(w,d,bw,'filter:drop-shadow(0 3px 5px #0004)')}</div><div class="a" style="left:18px;width:324px;top:334px;text-align:center;font:9px Mono;letter-spacing:.09em;color:#5f5c52">${w.tip}</div>`;
 return head('Widgets','10 CARDS · 6 ON YOUR HOME SCREEN')+h};
const html=`<style>${css}</style>`+sheet('one','1 · Everything at once','SEE ALL TEN ON ONE SCREEN, NO SLIDING',wall(0),wallOpen(1),'OPEN THE APP','DARK, AFTER TAPPING FILM ROLL')
+sheet('two','2 · Name pad','EVERY NAME IN REACH OF YOUR THUMB, THE BIG PICTURE STAYS',pad(0,'film'),pad(1,'vinyl'),'FILM ROLL CHOSEN','DARK, VINYL CHOSEN')
+sheet('three','3 · Card box','EVERY WIDGET IS A CARD WITH ITS NAME ON THE TAB',box(0,'film'),box(1,'tv'),'FILM ROLL PULLED OUT','DARK, TV PULLED OUT');
(async()=>{const b=await chromium.launch();const p=await b.newPage({viewport:{width:828,height:2800},deviceScaleFactor:2});await p.setContent(html);await p.evaluate(()=>document.fonts.ready);for(const i of['one','two','three'])await p.locator('#'+i).screenshot({path:`${i}.jpg`,type:'jpeg',quality:92});await b.close()})();
