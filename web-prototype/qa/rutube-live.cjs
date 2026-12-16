// Live integration: real provider responses, no request mocks and no synthetic player events.
const {chromium}=require('playwright');
const assert=require('node:assert/strict');
const fs=require('node:fs');
const path=require('node:path');
const {spawn}=require('node:child_process');
const root='http://127.0.0.1:8765';
const packagedOrigin='https://appassets.androidplatform.net:8765';
const appOrigin=process.env.CINE_LIVE_MODE==='web'?root:packagedOrigin;
const report={started:new Date().toISOString(),metadata:[],runs:[],status:'INCONCLUSIVE'};
const out=path.join(__dirname,'evidence','rutube-live.json');
const server=spawn('python',['-u','web-prototype/server.py'],{stdio:['ignore','ignore','inherit'],env:{...process.env,BROWSER:'true'}});
let browser;
const delay=ms=>new Promise(r=>setTimeout(r,ms));
async function api(url){const u=root+'/_catalog/rutube?url='+encodeURIComponent('https://rutube.ru'+url);const r=await fetch(u,{signal:AbortSignal.timeout(25000)});if(!r.ok)throw Error('Live metadata HTTP '+r.status+' '+url.split('?')[0]);return r.json()}
function summary(raw){const x=raw?.object||raw;return {id:String(x?.id||''),title:String(x?.title||''),author:String(x?.author?.id||x?.owner?.id||x?.channel_id||''),duration:Number(x?.duration)||null,licensed:typeof x?.is_licensed==='boolean'?x.is_licensed:null,embedAllowed:x?.is_embed_allowed??x?.is_embeddable??null}}
(async()=>{try{
 for(let i=0;i<30;i++){try{if((await fetch(root+'/index.html',{signal:AbortSignal.timeout(1000)})).ok)break}catch{}if(i===29)throw Error('Local server unavailable');await delay(500)}
 browser=await chromium.launch({headless:true});
 const page=await browser.newPage({viewport:{width:1920,height:1080}});
 // Only the app-owned origin is bridged to the real local metadata server. No provider traffic is intercepted or mocked.
 if(appOrigin===packagedOrigin)await page.route(packagedOrigin+'/**',async route=>{try{const u=new URL(route.request().url());const res=await fetch(root+u.pathname+u.search,{signal:AbortSignal.timeout(65000)});await route.fulfill({status:res.status,contentType:res.headers.get('content-type')||'application/octet-stream',body:Buffer.from(await res.arrayBuffer())})}catch(e){await route.abort('failed').catch(()=>{})}});
 await page.goto(appOrigin+'/index.html?tv=1');
 report.environment={mode:appOrigin===packagedOrigin?'packaged-origin Chromium approximation':'web Chromium',origin:appOrigin,packaged:await page.evaluate(()=>isPackagedTv()),userAgent:await page.evaluate(()=>navigator.userAgent)};
 assert.equal(report.environment.packaged,appOrigin===packagedOrigin);
 const nav=label=>page.locator('#nav button[aria-label="'+label+'"]');
 const known=await page.evaluate(()=>films.filter(f=>f.original==='Мосфильм'&&f.rutube?.length===1).map(f=>({cardId:f.id,id:f.rutube[0],title:f.name})));
 const visible=await page.locator('#content .poster').evaluateAll(es=>es.map(e=>e.dataset.filmId));
 const target=known.find(f=>visible.includes(f.cardId))||known.find(f=>f.cardId==='sannikov');
 assert.ok(target,'Known official film missing');
 report.target=target;
 const actual=summary(await api('/api/video/'+target.id+'/'));report.metadata.push({source:'catalog-video',...actual});
 assert.equal(actual.id,target.id);assert.equal(actual.author,'25963146','Official author identity not verified');
 // Compare metadata for the user-reported channel; do not play unverified publications.
 try{const data=await api('/api/search/video/?'+new URLSearchParams({query:target.title,author_id:'32181632',page:'1',limit:'20'}));report.metadata.push({source:'ru2ch-search',rows:(data.results||[]).map(summary).filter(x=>x.author==='32181632')})}catch(e){report.metadata.push({source:'ru2ch-search',error:String(e)})}
 await page.evaluate(()=>{myChannels=[{id:'25963146',name:'Мосфильм',alias:'mosfilmofficial'}];save('myRutubeChannels',myChannels)});
 const network={},playerNetwork={},failures={},httpErrors={};let recording=false;
 function playerRequest(r){try{let f=r.frame();while(f){if(f.url().startsWith('https://rutube.ru/play/embed/'))return true;f=f.parentFrame()}return false}catch{return false}}
 function countHost(map,r){try{const u=new URL(r.url());const k=u.hostname+' '+r.resourceType();map[k]=(map[k]||0)+1}catch{}}
 page.on('requestfailed',r=>{if(recording&&playerRequest(r)){const k=new URL(r.url()).hostname+' '+r.resourceType()+' '+(r.failure()?.errorText||'unknown');failures[k]=(failures[k]||0)+1}});
 page.on('response',r=>{if(recording&&r.status()>=400&&playerRequest(r.request())){const k=new URL(r.url()).hostname+' '+r.status();httpErrors[k]=(httpErrors[k]||0)+1}});
 async function cookieCounts(){const c=await page.context().cookies();const firstParty=c.filter(x=>/(^|\.)rutube\.ru$/.test(x.domain.replace(/^\./,'')));return {total:c.length,rutube:firstParty.length};}
 page.on('request',r=>{if(!recording)return;try{const u=new URL(r.url());if(u.origin!==appOrigin){countHost(network,r);if(playerRequest(r))countHost(playerNetwork,r)}}catch{}});
 async function observe(section,open){
   await page.evaluate(()=>{adShieldEvents.length=0});
   for(const map of [network,playerNetwork,failures,httpErrors])for(const k of Object.keys(map))delete map[k];const cookiesBefore=await cookieCounts();recording=true;
   try{await open();const frame=page.locator('#embedSlot iframe');await frame.waitFor({state:'attached',timeout:20000});
     const src=await frame.getAttribute('src');assert.equal(new URL(src).pathname.split('/')[3],target.id);
     const frameConfig=await frame.evaluate(f=>({sandbox:f.getAttribute('sandbox'),allow:f.getAttribute('allow'),referrer:f.getAttribute('referrerpolicy')}));
     if(report.environment.packaged){assert.equal(frameConfig.sandbox,'allow-scripts allow-same-origin allow-forms allow-presentation');assert.equal(frameConfig.allow,"autoplay; fullscreen 'none'; picture-in-picture 'none'")}
     await page.waitForTimeout(10000);
     let playRetry='not-needed';if(!await page.evaluate(()=>rutubeTime>0||rutubeAd||rutubePlaying)){playRetry='app-play-button';await page.locator('#cinemaPlay').click().catch(()=>{});}
     await page.waitForTimeout(5000);
     if(!await page.evaluate(()=>rutubeTime>0||rutubeAd||rutubePlaying)){const play=page.frameLocator('#embedSlot iframe').getByRole('button',{name:/^(play|play video|воспроизвести|смотреть)$/i}).first();if(await play.isVisible().catch(()=>false)){playRetry='provider-play-button';await play.click({timeout:3000}).catch(()=>{})}}
     await page.waitForTimeout(20000);
     const state=await page.evaluate(()=>({events:adShieldEvents.slice(),time:rutubeTime,duration:rutubeDuration,ad:rutubeAd,ready:!!document.querySelector('#embedSlot iframe')?._ready}));
     report.runs.push({section,src,frameConfig,playRetry,cookiesBefore,cookiesAfter:await cookieCounts(),network:{...network},playerNetwork:{...playerNetwork},failures:{...failures},httpErrors:{...httpErrors},...state,playbackObserved:state.time>0,adObserved:state.events.some(e=>e.kind==='player:adStart'||e.kind==='roll:play')});
   }finally{recording=false;await page.evaluate(()=>closeFilm()).catch(()=>{})}
 }
 async function catalogue(){
   await nav('Главная').click();let card=page.locator('.poster[data-film-id="'+target.cardId+'"]').first();
   if(!await card.count()){await nav('Фильмы').click();card=page.locator('.poster[data-film-id="'+target.cardId+'"]').first()}
   await card.focus();await page.keyboard.press('Enter');await page.keyboard.press('Enter');
 }
 await observe('catalogue A',catalogue);
 await observe('official channel B',async()=>{
   await nav('RUTUBE').click();await page.locator('#channelHub').click();
   await page.locator('#channelOpen-25963146').click();
   await page.locator('#channelMovieQuery').fill(target.title);await page.locator('#channelSearch').click();
   const card=page.locator('.poster[data-film-id="rt:'+target.id+'"]').first();await card.waitFor({timeout:60000});
   const provenance=await page.evaluate(id=>channelCards.find(f=>f.rutube?.includes(id)),target.id);
   report.metadata.push({source:'official-channel-result',id:provenance?.rutube?.[0],author:provenance?.rtAuthorId,licensed:provenance?.rtLicensed});
   assert.equal(provenance?.rtAuthorId,'25963146');
   await card.focus();await page.keyboard.press('Enter');await page.keyboard.press('Enter');
 });
 await observe('catalogue A repeat',catalogue);
 assert.equal(new Set(report.runs.map(r=>r.src)).size,1,'Embed URL differs');
 assert.equal(new Set(report.runs.map(r=>JSON.stringify(r.frameConfig))).size,1,'Embed configuration differs');
 assert.ok(report.runs.every(r=>r.playbackObserved),'Live content progression not observed in every run');
 report.status='PASS_PARITY'; // No ads in a sample is NOT a guarantee of no ads.
}catch(e){report.error=String(e);process.exitCode=1}finally{await browser?.close();server.kill();fs.mkdirSync(path.dirname(out),{recursive:true});fs.writeFileSync(out,JSON.stringify(report,null,2));console.log(JSON.stringify(report,null,2))}})();
