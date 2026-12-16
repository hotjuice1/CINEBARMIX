const { chromium } = require('playwright');
const assert = require('node:assert/strict');
const fs=require('node:fs');
const http=require('node:http');
const path=require('node:path');
const html=fs.readFileSync(path.join(__dirname,'../index.html'));
const evidence=path.join(__dirname,'evidence');fs.mkdirSync(evidence,{recursive:true});
const server=http.createServer((req,res)=>{if(req.url.startsWith('/_catalog/')){res.setHeader('Content-Type','application/json');res.end('{}')}else{res.setHeader('Content-Type','text/html; charset=utf-8');res.end(html)}});
(async()=>{await new Promise(r=>server.listen(8765,'127.0.0.1',r));const browser=await chromium.launch({headless:true});let failures=0;const report=[];
try{for(const viewport of [{width:1920,height:1080},{width:3840,height:2160}]){
 const page=await browser.newPage({viewport,deviceScaleFactor:1});const errors=[];page.on('pageerror',e=>errors.push(e.message));await page.route('**/*',r=>r.request().url().startsWith('http://127.0.0.1:8765/')?r.continue():r.abort());
 const check=async(name,fn)=>{try{await fn();report.push({viewport,name,status:'PASS'})}catch(e){failures++;report.push({viewport,name,status:'FAIL',error:String(e)});await page.screenshot({path:path.join(evidence,viewport.width+'-'+report.length+'.png')}).catch(()=>{})}};
 const nav=label=>page.locator('#nav button[aria-label="'+label+'"]');const active=()=>page.evaluate(()=>document.activeElement?.outerHTML?.slice(0,200));
 await page.goto('http://127.0.0.1:8765/index.html?tv=1');
 await check('startup',async()=>{await page.locator('.hero').waitFor();assert.equal(await nav('Главная').getAttribute('aria-current'),'page');assert.deepEqual(errors,[])});
 await check('remote sidebar',async()=>{await nav('Главная').focus();await page.keyboard.press('ArrowDown');assert.match(await active(),/Поиск/);await page.keyboard.press('Enter');assert.equal(await nav('Поиск').getAttribute('aria-current'),'page')});
 await check('search exact and typo',async()=>{const search=page.locator('#search');await search.fill('Бриллиантовая рука');await page.waitForTimeout(250);assert.ok(await page.locator('.poster').count()>0);await search.fill('Брилиантовая рука');await page.waitForTimeout(250);assert.ok(await page.locator('.poster').count()>0)});
 await check('search empty result',async()=>{await page.locator('#search').fill('zzzzqqqqxxxx');await page.waitForTimeout(250);assert.equal(await page.locator('.poster').count(),0)});
 await check('TV OK details and favorite',async()=>{await nav('Фильмы').click();const card=page.locator('.poster').first();await card.focus();const id=await card.getAttribute('data-film-id');await page.keyboard.press('Enter');await page.locator('#details .detail-heart').waitFor();assert.equal(await page.locator('#modal').evaluate(e=>e.classList.contains('playing')),false);await page.keyboard.press('ArrowRight');assert.match(await active(),/detail-heart/);await page.keyboard.press('Enter');assert.equal(await page.locator('.detail-heart').getAttribute('aria-pressed'),'true');assert.ok(await page.evaluate(id=>JSON.parse(localStorage.getItem('cineweb.fav')).includes(id),id));await page.keyboard.press('Escape');assert.equal(await page.locator('#modal').evaluate(e=>e.open),false);assert.equal(await page.evaluate(()=>document.activeElement.dataset.filmId),id)});
 await check('favorites persistence',async()=>{await page.reload();await nav('Избранное').click();assert.ok(await page.locator('.poster').count()>0)});
 await check('remove favorite',async()=>{const card=page.locator('.poster').first();await card.focus();await page.keyboard.press('Enter');await page.keyboard.press('ArrowRight');assert.match(await active(),/detail-heart/);await page.keyboard.press('Enter');assert.equal(await page.locator('.detail-heart').getAttribute('aria-pressed'),'false');assert.deepEqual(await page.evaluate(()=>JSON.parse(localStorage.getItem('cineweb.fav'))),[]);await page.keyboard.press('Escape');await page.locator('#modal').waitFor({state:'hidden'});await page.waitForFunction(()=>document.querySelectorAll('#content .poster').length===0,{},{timeout:3000});assert.equal(await page.locator('.poster').count(),0)});
 await check('filters open close',async()=>{await nav('Фильмы').click();await page.locator('#genreTrigger').focus();await page.keyboard.press('Enter');await page.locator('#genrePanel').waitFor({state:'visible'});await page.keyboard.press('Escape');await page.locator('#genrePanel').waitFor({state:'hidden'});assert.match(await active(),/genreTrigger/)});
 await check('no horizontal document overflow',async()=>{assert.ok(await page.evaluate(()=>document.documentElement.scrollWidth<=innerWidth+2))});
 await check('RUTUBE embed and Back cleanup',async()=>{await nav('Фильмы').click();const card=page.locator('.poster[data-film-id="sannikov"]').first();await card.focus();await page.keyboard.press('Enter');await page.keyboard.press('Enter');await page.locator('#embedSlot iframe').waitFor({state:'attached'});assert.match(await page.locator('#embedSlot iframe').getAttribute('src'),/^https:\/\/rutube\.ru\/play\/embed\/[a-f0-9]{32}\//);await page.locator('#cinemaQuality').focus();await page.keyboard.press('Enter');await page.locator('#cinemaMenu').waitFor({state:'visible'});await page.keyboard.press('Escape');await page.locator('#cinemaMenu').waitFor({state:'hidden'});assert.equal(await page.evaluate(()=>document.activeElement.id),'cinemaQuality');await page.keyboard.press('Escape');assert.equal(await page.locator('#modal').evaluate(e=>e.open&&e.classList.contains('anime-controls-hidden')),true);await page.keyboard.press('Enter');assert.equal(await page.locator('#modal').evaluate(e=>e.classList.contains('anime-controls-hidden')),false);assert.equal(await page.evaluate(()=>document.activeElement.id),'cinemaQuality');await page.keyboard.press('Escape');assert.equal(await page.locator('#modal').evaluate(e=>e.open&&e.classList.contains('anime-controls-hidden')),true);await page.keyboard.press('Escape');await page.locator('#modal').waitFor({state:'hidden'});await page.waitForFunction(()=>!document.querySelector('#embedSlot iframe'));assert.equal(await page.evaluate(()=>document.activeElement.dataset.filmId),'sannikov')});
 await check('saved provider overrides navigation and survives exact video aliases',async()=>{
   const result=await page.evaluate(()=>{
     const id='a'.repeat(32),f={id:'fixture-provider',rutube:[id],anime:true,aniSourceId:'ani:fixture-provider'};
     const previous=page;try{
       page='RUTUBE';rememberProvider(f,'AniLiberty');
       const first=preferredProvider(f);
       page='Поиск';const second=preferredProvider({...f,id:'rt:'+id});
       rememberProvider(f,'RUTUBE');page='AniLiberty';
       const third=preferredProvider(f);
       const fourth=preferredProvider({id:'rt:'+id,rutube:[id]});
       return [first,second,third,fourth];
     }finally{page=previous;for(const key of playbackIdentityKeys(f))localStorage.removeItem('cineweb.'+key)}
   });
   assert.deepEqual(result,['AniLiberty','AniLiberty','RUTUBE','RUTUBE']);
 });
 await check('Explicit provider filter selects matching source instead of stale preference',async()=>{
   const r=await page.evaluate(()=>{const f={id:'fixture-filter-provider',rutube:['a'.repeat(32)],anime:true,aniSourceId:'ani:fixture-filter-provider'},before={...advanced},keys=playbackIdentityKeys(f),saved=keys.map(k=>[k,localStorage.getItem('cineweb.'+k)]);try{rememberProvider(f,'RUTUBE');advanced.provider='AniLiberty';const filtered=preferredProvider(f);advanced.provider='';return [filtered,preferredProvider(f)]}finally{advanced=before;for(const [k,v] of saved){if(v===null)localStorage.removeItem('cineweb.'+k);else localStorage.setItem('cineweb.'+k,v)}}});
   assert.deepEqual(r,['AniLiberty','RUTUBE']);
 });
 await check('catalog never merges distinct video ids by title and year',async()=>{
   const result=await page.evaluate(()=>{
     const old=rutubeItems,snapshot=renderCatalogSnapshot;
     const a='b'.repeat(32),b='c'.repeat(32);
     const fixture=id=>({id:'rt:'+id,rutube:[id],name:'Exact identity fixture',year:1999,type:'Фильмы',available:true});
     try{renderCatalogSnapshot=null;normalizedCatalogCache=null;rutubeItems=[fixture(a),fixture(b),{...fixture(a),id:'fixture-alias'}];
       return catalog().filter(f=>f.name==='Exact identity fixture').map(f=>f.rutube);
     }finally{rutubeItems=old;renderCatalogSnapshot=snapshot;normalizedCatalogCache=null}
   });
   assert.deepEqual(result,[['b'.repeat(32)],['c'.repeat(32)]]);
 });
 await check('AdShield prefers known open streams without overriding explicit selection',async()=>{
   const result=await page.evaluate(()=>{
     const f={id:'bunny',rutube:['d'.repeat(32)]},before=page,keys=playbackIdentityKeys(f),saved=keys.map(k=>[k,localStorage.getItem('cineweb.'+k)]);
     try{keys.forEach(k=>localStorage.removeItem('cineweb.'+k));page='RUTUBE';const preferred=preferredProvider(f);rememberProvider(f,'RUTUBE');return [preferred,preferredProvider(f)]}
     finally{page=before;for(const [k,v] of saved){if(v===null)localStorage.removeItem('cineweb.'+k);else localStorage.setItem('cineweb.'+k,v)}}
   });assert.deepEqual(result,['FAU','RUTUBE']);
 });
 await check('Search preserves curated catalogue video on equal title relevance',async()=>{
   const result=await page.evaluate(()=>{
     const original=films.find(f=>f.id==='sannikov');
     const duplicate={...original,id:'rt:'+'e'.repeat(32),rutube:['e'.repeat(32)]};
     return {ids:smartSearch([duplicate,original],original.name).map(f=>f.id),original:original.rutube[0]};
   });
   assert.deepEqual(result.ids,['sannikov','rt:'+'e'.repeat(32)]);
   await nav('Главная').click();
   await page.evaluate(()=>openFilm(catalog().find(f=>f.id==='sannikov'),true));
   const frame=page.locator('#embedSlot iframe');await frame.waitFor({state:'attached'});
   const home=await frame.getAttribute('src');assert.ok(home.includes(result.original));
   await page.evaluate(()=>closeFilm());
   await nav('Поиск').click();await page.locator('#search').fill('Земля Санникова');await page.keyboard.press('Enter');
   const card=page.locator('.poster[data-film-id="sannikov"]').first();await card.focus();await page.keyboard.press('Enter');await page.keyboard.press('Enter');
   await frame.waitFor({state:'attached'});assert.equal(await frame.getAttribute('src'),home);
   await page.evaluate(()=>closeFilm());
 });
 await check('RUTUBE real API card normalizes video identity and retains author provenance',async()=>{
   const r=await page.evaluate(()=>{const id='A'.repeat(32),f=channelVideoCard({id,title:'Public video',duration:3600,author:{id:25963146},is_licensed:true},'Official');return [f.id,f.rutube[0],f.rtAuthorId,f.rtLicensed]});
   assert.deepEqual(r,['rt:'+'a'.repeat(32),'a'.repeat(32),'25963146',true]);
 });
 await check('Channel background pagination pauses in modal and resumes after close',async()=>{
   await nav('RUTUBE').click();await page.locator('#channelHub').click();
   const state=await page.evaluate(async()=>{
     const original=rutubeJson;let calls=0;
     try{
       channelReset();channelQuery='fixture';channelNext=[{id:'123',url:'/api/video/person/123/?page=1&limit=20',search:false}];
       rutubeJson=async()=>{calls++;return {results:[]}};
       scheduleChannelPage(10);openFilm(films.find(f=>f.id==='sannikov'),false);
       await nextChannelPage();await new Promise(r=>setTimeout(r,40));
       const paused=[calls,channelNext.length,channelPageDeferred];
       closeFilm();await new Promise(r=>setTimeout(r,1300));
       return {paused,resumed:[calls,channelNext.length,channelPageDeferred]};
     }finally{rutubeJson=original;channelReset();if($('modal').open)closeFilm()}
   });
   assert.deepEqual(state,{paused:[0,1,true],resumed:[1,0,false]});
 });
 await check('RUTUBE identical embed path and ad event isolation',async()=>{
   await nav('Фильмы').click();
   const card=page.locator('.poster[data-film-id="sannikov"]').first();
   await card.focus();await page.keyboard.press('Enter');await page.keyboard.press('Enter');
   const frame=page.locator('#embedSlot iframe');await frame.waitFor({state:'attached'});
   const regular=await frame.evaluate(f=>({src:f.getAttribute('src'),sandbox:f.getAttribute('sandbox'),allow:f.getAttribute('allow'),referrer:f.referrerPolicy}));
   const id=new URL(regular.src).pathname.split('/')[3];
   await page.evaluate(()=>closeFilm());
   await nav('RUTUBE').click();await page.locator('#channelHub').click();
   await page.evaluate(id=>{channelCards=[{id:'rt:'+id,rutube:[id],name:'Playback parity fixture',type:'Фильмы',original:'RUTUBE',genre:'Не указан',quality:'Не проверено',available:true,color:'#49382f',symbol:'▷'}];channelScope='123';channelQuery='Playback parity fixture';focusControl($('channelSearch'));channelRender();},id);
   const item=page.locator('.poster[data-film-id="rt:'+id+'"]').first();await item.waitFor();await item.focus();await page.keyboard.press('Enter');await page.keyboard.press('Enter');await frame.waitFor({state:'attached'});
   assert.deepEqual(await frame.evaluate(f=>({src:f.getAttribute('src'),sandbox:f.getAttribute('sandbox'),allow:f.getAttribute('allow'),referrer:f.referrerPolicy})),regular);
   const result=await page.evaluate(()=>{
     const f=document.querySelector('#embedSlot iframe');
     const emit=(type,data={},origin='https://rutube.ru',source=f.contentWindow)=>window.dispatchEvent(new MessageEvent('message',{origin,source,data:JSON.stringify({type,data})}));
     emit('player:durationChange',{duration:7200});emit('player:currentTime',{time:120});
     const before={time:rutubeTime,duration:rutubeDuration};const logStart=adShieldEvents.length;
     emit('player:rollState',{state:'play'},'https://example.org');const rejectedOrigin=!rutubeAd;
     emit('player:rollState',{state:'play'},'https://rutube.ru',window);const rejectedSource=!rutubeAd;
     emit('player:rollState',{state:'play'});emit('player:currentTime',{time:5});emit('player:durationChange',{duration:30});
     const during={ad:rutubeAd,disabled:$('cinemaSeek').disabled,seekRejected:!rutubeSeek(300),time:rutubeTime,duration:rutubeDuration};
     emit('player:rollState',{state:'complete'});emit('player:currentTime',{time:121});
     const after={ad:rutubeAd,disabled:$('cinemaSeek').disabled,time:rutubeTime,duration:rutubeDuration};
     emit('player:adStart');const aliasStart=rutubeAd;emit('player:adEnd');const aliasEnd=!rutubeAd;
     return {before,during,after,rejectedOrigin,rejectedSource,aliasStart,aliasEnd,log:adShieldEvents.slice(logStart).map(x=>x.kind)};
   });
   assert.deepEqual(result,{before:{time:120,duration:7200},during:{ad:true,disabled:true,seekRejected:true,time:120,duration:7200},after:{ad:false,disabled:false,time:121,duration:7200},rejectedOrigin:true,rejectedSource:true,aliasStart:true,aliasEnd:true,log:['roll:play','roll:complete','player:adStart','player:adEnd']});
   await page.evaluate(()=>closeFilm());
 });
 await check('Playback diagnostics retain exact video and distinguish observed ad events',async()=>{
   await nav('Настройки').click();await page.locator('#playbackTraceOpen').click();
   const r=await page.evaluate(()=>{const last=playbackTrace.at(-1),stored=load(playbackTraceKey,[]).at(-1);return {id:last?.videoId,section:last?.section,ad:last?.events.includes('roll:play'),stored:JSON.stringify(last)===JSON.stringify(stored),visible:$('playbackTraceOutput').textContent.includes('Реклама зафиксирована')}});
   assert.match(r.id,/^[a-f0-9]{32}$/);assert.equal(r.section,'Каналы');assert.equal(r.ad,true);assert.equal(r.stored,true);assert.equal(r.visible,true);
   await page.locator('#playbackTraceClear').click();assert.equal(await page.evaluate(()=>playbackTrace.length),0);
 });
 await check('direct player volume initialization and adjustment',async()=>{await nav('Фильмы').click();await page.evaluate(()=>localStorage.setItem('cineweb.cinemaVolume','0.35'));const card=page.locator('.poster[data-film-id="bunny"]').first();await card.focus();await page.keyboard.press('Enter');await page.keyboard.press('Enter');await page.locator('#modal.playing').waitFor();await page.waitForTimeout(300);assert.equal(await page.locator('#cinemaVolumeWrap').evaluate(e=>e.classList.contains('volume-feedback')),false);assert.equal(await page.locator('#video').evaluate(e=>e.volume),0.35);await page.locator('#cinemaMute').focus();await page.keyboard.press('Enter');assert.equal(await page.evaluate(()=>document.activeElement.id),'cinemaVolume');await page.keyboard.press('ArrowUp');assert.equal(await page.locator('#video').evaluate(e=>e.volume),0.4);assert.equal(await page.locator('#cinemaVolumeWrap').evaluate(e=>e.classList.contains('volume-feedback')),true);await page.keyboard.press('Escape');assert.equal(await page.locator('#modal').evaluate(e=>e.open),true);await page.keyboard.press('Escape');await page.locator('#modal').waitFor({state:'hidden'})});
 await check('direct player quality menu',async()=>{await nav('Фильмы').click();await page.locator('.poster[data-film-id="bunny"]').first().focus();await page.keyboard.press('Enter');await page.keyboard.press('Enter');await page.locator('#cinemaQuality').focus();await page.keyboard.press('Enter');await page.locator('#cinemaMenu').waitFor({state:'visible'});assert.ok(await page.locator('#cinemaMenu [role=menuitemradio]').count()>=2);await page.keyboard.press('Escape');await page.locator('#cinemaMenu').waitFor({state:'hidden'});await page.keyboard.press('Escape');await page.locator('#modal').waitFor({state:'hidden'})});
 await check('repeated detail navigation',async()=>{await nav('Фильмы').click();for(let i=0;i<10;i++){await page.locator('.poster[data-film-id="sannikov"]').first().focus();await page.keyboard.press('Enter');await page.locator('#details .detail-heart').waitFor();await page.keyboard.press('Escape');await page.locator('#modal').waitFor({state:'hidden'});await page.waitForFunction(()=>document.activeElement.dataset.filmId==='sannikov')}}); 
 await check('no uncaught exceptions',async()=>assert.deepEqual(errors,[]));
 await page.screenshot({path:path.join(evidence,viewport.width+'-final.png')});await page.close();
 }}finally{await browser.close();server.close();fs.writeFileSync(path.join(evidence,'results.json'),JSON.stringify(report,null,2));console.log(JSON.stringify(report,null,2));process.exitCode=failures?1:0}})().catch(e=>{console.error(e);server.close();process.exitCode=1});
