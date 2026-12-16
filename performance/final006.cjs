'use strict';
const {chromium}=require('playwright'),fs=require('node:fs'),path=require('node:path'),assert=require('node:assert/strict');
const root=path.resolve(__dirname,'..'),origin='https://appassets.androidplatform.net:8765',html=fs.readFileSync(path.join(root,'web-prototype/index.html'),'utf8');
(async()=>{const browser=await chromium.launch({headless:true});try{
const page=await browser.newPage({viewport:{width:3840,height:2160}}),errors=[];page.on('pageerror',e=>errors.push(e.message));
await page.route('**/*',r=>{const u=new URL(r.request().url());if(u.origin!==origin)return r.abort();return r.fulfill(u.pathname==='/index.html'?{contentType:'text/html; charset=utf-8',body:html}:{contentType:'application/json',body:'{}'})});
await page.goto(origin+'/index.html?tv=1');await page.locator('.hero').waitFor();await page.waitForFunction(()=>isPackagedTv()&&!rutubeLoading&&animeState!=='loading');
const results=[];for(const width of [3840,1920,3840]){
await page.setViewportSize({width,height:width*9/16});
const r=await page.evaluate(async width=>{
const raf=()=>new Promise(r=>requestAnimationFrame(r));await raf();await raf();focusControl(activeNav());const expect=width>=3000?'opacity':'',hint=()=>$('content').style.willChange;
if(hint()!==expect)throw Error('wrong initial hint '+hint());
const start=page;const elapsed=[];for(let i=0;i<20;i++){const label=page==='Главная'?'Избранное':'Главная',b=[...$('nav').querySelectorAll('button')].find(x=>x.getAttribute('aria-label')===label);focusControl(b);const s=performance.now();b.click();for(let j=0;j<120;j++){await raf();if(document.querySelector('.search-intro h1').textContent===label){await raf();break}}if(document.querySelector('.search-intro h1').textContent!==label||document.activeElement!==b||hint()!==expect)throw Error('navigation/hint regression');elapsed.push(performance.now()-s)}
if(page!=='Главная'){const b=[...$('nav').querySelectorAll('button')].find(x=>x.getAttribute('aria-label')==='Главная');focusControl(b);b.click();await raf();await raf()}
const trigger=$('genreTrigger');focusControl(trigger);if(hint())throw Error('hint not cleared on content focus');trigger.click();if(document.querySelector('.genre-panel').hidden)throw Error('filter not open');if(hint())throw Error('hint active during filter');trigger.click();focusControl(activeNav());if(hint()!==expect)throw Error('hint not restored');
const poster=document.querySelector('.poster');focusControl(poster);if(hint())throw Error('hint active on poster focus');const key=poster.dataset.focusKey;openFilm(catalog().find(f=>f.id===poster.dataset.filmId),false);if(!$('modal').open||hint())throw Error('detail/hint regression');closeFilm();await raf();if(document.activeElement.dataset.focusKey!==key||hint())throw Error('Back/focus regression');
focusControl(activeNav());return {width,transitions:elapsed.length,hint:hint(),filter:'PASS',detailBack:'PASS',animationCSS:getComputedStyle($('content')).animationDuration};
},width);results.push(r)}
assert.deepEqual(errors,[]);const out=path.join(root,'web-prototype/qa/evidence');fs.mkdirSync(out,{recursive:true});fs.writeFileSync(path.join(out,'006-final-qa.json'),JSON.stringify(results,null,2));console.log(JSON.stringify({kind:'final006',results}));
}finally{await browser.close()}})().catch(e=>{console.error(e);process.exitCode=1});
