'use strict';
const {chromium}=require('playwright');
const assert=require('node:assert/strict'),fs=require('node:fs'),path=require('node:path');
const html=fs.readFileSync(path.join(__dirname,'../index.html'),'utf8');
const origin='https://appassets.androidplatform.net:8765';
const evidence=path.join(__dirname,'evidence');fs.mkdirSync(evidence,{recursive:true});
(async()=>{const browser=await chromium.launch({headless:true});const report=[];
try{for(const width of [1920,3840]){
const page=await browser.newPage({viewport:{width,height:width*9/16}});const errors=[];page.on('pageerror',e=>errors.push(e.message));
await page.route('**/*',async r=>{const u=new URL(r.request().url());if(u.origin!==origin)return r.abort();return r.fulfill({status:200,contentType:u.pathname.startsWith('/_catalog/')?'application/json':'text/html',body:u.pathname.startsWith('/_catalog/')?'{}':html})});
await page.goto(origin+'/index.html?tv=1');await page.locator('.hero').waitFor();
assert.equal(await page.evaluate(()=>isPackagedTv()),true);
assert.equal(await page.evaluate(()=>document.documentElement.classList.contains('packaged-tv')),true);
async function assertHomeShelf(){await page.waitForFunction(()=>document.body.classList.contains('home')&&document.querySelector('.hero')&&document.querySelector('[data-row-key="Актуальные релизы"] .tile'));const layout=await page.evaluate(()=>{const g=document.querySelector('[data-row-key="Актуальные релизы"]'),tiles=[...g.querySelectorAll(':scope > .tile')].slice(0,3).map(t=>{const r=t.getBoundingClientRect();return {x:r.x,y:r.y,w:r.width}});return {tiles,scrollWidth:g.scrollWidth,clientWidth:g.clientWidth}});assert.ok(layout.tiles.length>=2,'home shelf must have multiple cards');for(let i=1;i<layout.tiles.length;i++){assert.ok(Math.abs(layout.tiles[i].y-layout.tiles[0].y)<2,'home shelf must not wrap');assert.ok(layout.tiles[i].x>layout.tiles[i-1].x,'home shelf must advance horizontally')}assert.ok(layout.scrollWidth>layout.clientWidth,'home shelf must scroll horizontally')}
await assertHomeShelf();
const times=[];for(let i=0;i<30;i++){
const label=i%2?'Главная':'Настройки';
const elapsed=await page.evaluate(async label=>{const b=[...document.querySelectorAll('#nav button')].find(x=>x.getAttribute('aria-label')===label);const t=performance.now();b.click();for(let i=0;i<120;i++){await new Promise(requestAnimationFrame);if(document.querySelector('.search-intro h1').textContent===label){await new Promise(requestAnimationFrame);return performance.now()-t}}throw Error('Navigation timeout: '+label)},label);
times.push(elapsed);
}
await assertHomeShelf();
times.sort((a,b)=>a-b);
await page.evaluate(()=>{const buttons=[...document.querySelectorAll('#nav button')];for(const label of ['Фильмы','Настройки','Фильмы'])buttons.find(b=>b.getAttribute('aria-label')===label).click()});
await page.waitForFunction(()=>document.querySelector('.search-intro h1').textContent==='Фильмы');
await page.locator('.poster').first().waitFor();await page.locator('#nav button[aria-label="Настройки"]').click();await page.locator('#restartApp').waitFor();assert.deepEqual(errors,[]);
report.push({width,samples:times.length,p50_ms:times[14],p95_ms:times[28],max_ms:times[29],scope:'click to subsequent RAF after section DOM update; mocked network, not physical TV frame presentation',rapid_navigation:'PASS',restart_control:'PASS'});
// Deterministic ru2ch search regression: synthetic metadata, not proof of actual availability.
const cid='32181632', queries=[['рик и морти','Рик и Морти — серия 1',1320],['человек паук','Человек-паук',7200],['гарфилд','Гарфилд',5400]];
await page.evaluate(id=>{myChannels=[{id,name:'Фильмач',alias:'ru2ch'}]},cid);
await page.route('**/_catalog/rutube?*',async route=>{
 const upstream=new URL(new URL(route.request().url()).searchParams.get('url'));
 const q=upstream.searchParams.get('query'),author=upstream.searchParams.get('author_id');
 const found=queries.find(x=>x[0]===q);
 const body=upstream.pathname==='/api/search/video/'&&author===cid&&found?{results:[{id:'a'.repeat(32),title:found[1],duration:found[2],author:{id:cid}},{id:'b'.repeat(32),title:found[1],duration:found[2],author:{id:'999'}},{id:'c'.repeat(32),title:found[1]+' трейлер',duration:120,author:{id:cid}}],has_next:false}:{results:[],has_next:false};
 await route.fulfill({status:200,contentType:'application/json',body:JSON.stringify(body)});
});
await page.locator('#nav button[aria-label="RUTUBE"]').click();
await page.locator('#channelHub').click();
await page.locator('#channelOpen-'+cid).click();
await page.waitForFunction(()=>!channelBusy);
for(const [query,title] of queries){
 await page.locator('#channelMovieQuery').fill(query);
 await page.locator('#channelSearch').click();
 await page.waitForFunction(()=>channelCards.length===1&&!channelBusy);
 await page.waitForFunction(()=>document.querySelector('[data-row-key="Фильмы каналов"] .poster'));
 const cards=await page.evaluate(()=>channelCards.map(f=>({id:f.id,title:f.rawTitle||f.name})));
 assert.deepEqual(cards,[{id:'rt:'+'a'.repeat(32),title}]);
 await page.waitForFunction(()=>!channelBusy&&channelNext.length===0,{},{timeout:10000});
}
assert.deepEqual(errors,[]);
report[report.length-1].ru2ch_search_fixture='PASS: three queries, episode, hyphen, foreign author and trailer rejection';
await page.close();
}}finally{await browser.close();fs.writeFileSync(path.join(evidence,'packaged-tv.json'),JSON.stringify(report,null,2));console.log(JSON.stringify(report,null,2))}})().catch(e=>{console.error(e);process.exitCode=1});
