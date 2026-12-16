'use strict';
const {chromium}=require('playwright'),fs=require('node:fs'),path=require('node:path'),assert=require('node:assert/strict');
const root=path.resolve(__dirname,'..'),origin='https://appassets.androidplatform.net:8765',html=fs.readFileSync(path.join(root,'web-prototype/index.html'),'utf8');
(async()=>{const browser=await chromium.launch({headless:true});try{
const page=await browser.newPage({viewport:{width:1920,height:1080}}),errors=[];page.on('pageerror',e=>errors.push(e.message));
await page.route('**/*',r=>{const u=new URL(r.request().url());if(u.origin!==origin)return r.abort();return r.fulfill(u.pathname==='/index.html'?{contentType:'text/html; charset=utf-8',body:html}:{contentType:'application/json',body:'{}'})});
await page.goto(origin+'/index.html?tv=1');await page.locator('.hero').waitFor();await page.waitForFunction(()=>isPackagedTv()&&!rutubeLoading&&animeState!=='loading');
const result=await page.evaluate(async()=>{
const delay=ms=>new Promise(r=>setTimeout(r,ms)),raf=()=>new Promise(r=>requestAnimationFrame(r));
const go=async label=>{const b=[...$('nav').querySelectorAll('button')].find(x=>x.getAttribute('aria-label')===label);focusControl(b);b.click();for(let i=0;i<120;i++){await raf();if(document.querySelector('.search-intro h1').textContent===label){await raf();return}}throw Error('section timeout')};
await go('Избранное');await go('Главная');
const original=document.querySelector('.hero'),refreshStart=screenCacheStats.refreshes,stamp=performance.now(),fixture={id:'provider005-a',name:'Provider test A',original:'Fixture',year:2024,type:'Фильмы',genre:'Драма',desc:'Fixture',available:false,color:'#444',symbol:'x'};
rutubeItems=[fixture];noteUiInput();refreshCatalogView();animeItems=[{...fixture,id:'provider005-b',name:'Provider test B',type:'Аниме',anime:true}];refreshCatalogView();
if(original!==document.querySelector('.hero'))throw Error('synchronous refresh');
await delay(100);noteUiInput();if(original!==document.querySelector('.hero'))throw Error('refresh during quiet interval');
await delay(100);noteUiInput();if(original!==document.querySelector('.hero'))throw Error('refresh before final input');
for(let i=0;i<100&&screenCacheStats.refreshes===refreshStart;i++)await delay(25);
if(screenCacheStats.refreshes!==refreshStart+1)throw Error('coalescing failed');
const elapsed=performance.now()-stamp,logical=[...document.querySelectorAll('.grid')].flatMap(g=>g._virtual?g._virtual.list.map(f=>f.id):[...g.querySelectorAll('.poster')].map(b=>b.dataset.filmId));if(!logical.includes('provider005-a')||!logical.includes('provider005-b'))throw Error('provider data missing');
const hits=screenCacheStats.hits;await go('Избранное');if(screenCacheStats.hits!==hits)throw Error('old favorites cache survived provider change');
await go('Главная');const first=document.querySelector('.hero');const g=$('genreTrigger');g.click();if(document.querySelector('.genre-panel').hidden)throw Error('filter not open');rutubeItems=[{...fixture,id:'provider005-c',name:'Provider test C'}];const blockedStart=screenCacheStats.refreshes;refreshCatalogView();await delay(400);if(screenCacheStats.refreshes!==blockedStart||first!==document.querySelector('.hero'))throw Error('refresh interrupted filter');
g.click();focusControl(activeNav());for(let i=0;i<100&&screenCacheStats.refreshes===blockedStart;i++)await delay(25);if(screenCacheStats.refreshes!==blockedStart+1)throw Error('refresh did not resume');
return {coalescedRefresh:'PASS',deferredDuringInput:'PASS',providerAAndB:'PASS',staleScreenRejected:'PASS',filterBlockedRefresh:'PASS',refreshAfterFilter:'PASS',elapsed_ms:elapsed,stats:{...screenCacheStats}};
});assert.deepEqual(errors,[]);const out=path.join(root,'web-prototype/qa/evidence');fs.mkdirSync(out,{recursive:true});fs.writeFileSync(path.join(out,'section005-invalidation.json'),JSON.stringify(result,null,2));console.log(JSON.stringify({kind:'section005-invalidation',...result}));
}finally{await browser.close()}})().catch(e=>{console.error(e);process.exitCode=1});
