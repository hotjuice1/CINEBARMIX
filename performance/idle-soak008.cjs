'use strict';
const {chromium}=require('playwright'),fs=require('node:fs'),path=require('node:path'),assert=require('node:assert/strict');
const {execFileSync}=require('node:child_process');
const root=path.resolve(__dirname,'..'),origin='https://appassets.androidplatform.net:8765',base='f171e74be54ada8b6eb8fec34e0f5cee4b6a01a8';
const before=execFileSync('git',['show',base+':web-prototype/index.html'],{cwd:root,encoding:'utf8',maxBuffer:2*1024*1024}),experimental=execFileSync('git',['show','6f1af7eddd766663d179cd11e19509fa4c766bb3:web-prototype/index.html'],{cwd:root,encoding:'utf8',maxBuffer:2*1024*1024});
const width=Number(process.env.WIDTH||3840),profile=process.env.PROFILE||'images-cpu4',rate=profile==='plain'?1:4;
const out=path.join(root,'web-prototype/qa/evidence');fs.mkdirSync(out,{recursive:true});
const p=(a,q)=>a.length?[...a].sort((a,b)=>a-b)[Math.ceil(a.length*q)-1]:null,summary=a=>({n:a.length,p50:p(a,.5),p95:p(a,.95),p99:p(a,.99),max:a.length?Math.max(...a):null});
async function run(browser,html,variant){
 const page=await browser.newPage({viewport:{width,height:width*9/16}}),errors=[];page.on('pageerror',e=>errors.push(e.message));
 await page.route('**/*',r=>{const u=new URL(r.request().url());if(u.origin!==origin)return r.abort();return r.fulfill(u.pathname==='/index.html'?{contentType:'text/html; charset=utf-8',body:html}:{contentType:'application/json',body:'{}'})});
 await page.goto(origin+'/index.html?tv=1');await page.locator('.hero').waitFor();await page.waitForFunction(()=>isPackagedTv()&&!rutubeLoading&&animeState!=='loading');
 const cdp=await page.context().newCDPSession(page);await cdp.send('Emulation.setCPUThrottlingRate',{rate});
 const memory=async()=>{await cdp.send('HeapProfiler.collectGarbage');const h=await cdp.send('Runtime.getHeapUsage'),d=await cdp.send('Memory.getDOMCounters');return {heap:h.usedSize,documents:d.documents,nodes:d.nodes,listeners:d.jsEventListeners}};
 try{
 await page.evaluate(()=>{films.length=0;animeItems=[];rutubeItems=[];for(let i=0;i<350;i++)films.push({id:'idle-'+i,name:'Fixture '+i,original:'Fixture',year:2020+i%5,type:'Фильмы',genre:'Драма',desc:'Synthetic',available:i<250,color:'#444',symbol:'x',quality:'HD'});fav=Array.from({length:25},(_,i)=>'idle-'+i);history={};page='Главная';resetFilters();render({resetScroll:true,restoreFocus:false});focusControl(activeNav());window.__go008=async label=>{const raf=()=>new Promise(r=>requestAnimationFrame(r)),b=[...$('nav').querySelectorAll('button')].find(x=>x.getAttribute('aria-label')===label);focusControl(b);const s=performance.now();b.click();for(let j=0;j<120;j++){await raf();if(document.querySelector('.search-intro h1').textContent===label){await raf();return performance.now()-s}}throw Error('go '+label)}});
 const idle=await page.evaluate(async variant=>{const delay=ms=>new Promise(r=>setTimeout(r,ms)),long=[],out=[];const po=new PerformanceObserver(l=>long.push(...l.getEntries().map(e=>e.duration)));po.observe({entryTypes:['longtask']});for(let i=0;i<10;i++){await __go008('Фильмы');sectionOrderCache=null; // simulate a cold order cache without changing source
 if(typeof scheduleIdle008!=='undefined'){noteUiInput();idleTimer008=setTimeout(()=>{idleTimer008=0;scheduleIdle008()},600)}
 await delay(1100);out.push(await __go008('Популярное'));await __go008('Главная')}
 po.takeRecords().forEach(e=>long.push(e.duration));po.disconnect();const stats=typeof perf008Stats==='undefined'?null:{...perf008Stats};return {out,long,stats}},variant);
 if(variant==='idle'){assert.ok(idle.stats.idleRuns+idle.stats.idleSkipped>0,'no idle decisions observed');idle.opportunity=idle.stats.idleRuns>0?'executed':'no safe opportunity'}
 // Soak repeated section navigation with source and favorite changes.
 const mem=[{switches:0,...await memory()}],batches=[];
 for(let b=0;b<6;b++){
 const batch=await page.evaluate(async b=>{const out=[],long=[],po=new PerformanceObserver(l=>long.push(...l.getEntries().map(e=>e.duration)));po.observe({entryTypes:['longtask']});const labels=['Избранное','Главная','Фильмы','Популярное','История','Главная'];for(let i=0;i<50;i++){if(i%10===0){const f={...films.at(-1),id:'bg008-'+b+'-'+i,name:'Provider update '+b+' '+i};rutubeItems=[f];refreshCatalogView();fav=[...fav.filter(x=>x!=='idle-0'),'idle-0'];}let label=labels[i%labels.length];if(page===label)label='Избранное';if(page===label)label='Главная';out.push(await __go008(label));const entries=[...screenCache.values()];if(entries.length>3||entries.reduce((a,e)=>a+e.fragment.querySelectorAll('*').length,0)>2400||entries.reduce((a,e)=>a+e.fragment.querySelectorAll('.poster').length,0)>220)throw Error('cache bound');}
 po.takeRecords().forEach(e=>long.push(e.duration));po.disconnect();return {out,long}},b);
 batches.push(batch);mem.push({switches:(b+1)*50,...await memory()});
 }
 assert.deepEqual(errors,[]);return {kind:'idle-soak008',variant,width,profile,rate,idle:{...idle,metrics:summary(idle.out)},soak:{metrics:summary(batches.flatMap(b=>b.out)),longTasks:batches.flatMap(b=>b.long).length,mem,batches},cacheBounds:'PASS'};
 }finally{await page.close()}
}
(async()=>{const browser=await chromium.launch({headless:true});try{const results=[];for(const [v,h] of [['before',before],['idle',experimental.replace('PERF008_IDLE=false','PERF008_IDLE=true')]]){const r=await run(browser,h,v);results.push(r);console.log(JSON.stringify(r));fs.writeFileSync(path.join(out,'idle-soak008-'+width+'-'+profile+'.json'),JSON.stringify(results,null,2))}}finally{await browser.close()}})().catch(e=>{console.error(e);process.exitCode=1});
