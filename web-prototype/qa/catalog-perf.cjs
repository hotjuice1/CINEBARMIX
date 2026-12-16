'use strict';
const {chromium}=require('playwright'),fs=require('node:fs'),path=require('node:path'),assert=require('node:assert/strict');
const {execFileSync}=require('node:child_process');
const root=path.resolve(__dirname,'../..'),base=process.argv[2]||'36d11a54119b0891924892ea44212848e35d7d28';
const before=execFileSync('git',['show',base+':web-prototype/index.html'],{cwd:root,encoding:'utf8',maxBuffer:2*1024*1024});
const after=fs.readFileSync(path.join(__dirname,'../index.html'),'utf8');
assert.equal(before.split('</head>')[0],after.split('</head>')[0],'Design head changed');
const evidence=path.join(__dirname,'evidence');fs.mkdirSync(evidence,{recursive:true});
const origin='https://appassets.androidplatform.net:8765',sizes=[100,500,1000,2000,5000],widths=[1920,3840];
const summary=v=>{const a=[...v].sort((a,b)=>a-b);return {p50:a[Math.ceil(a.length*.5)-1],p95:a[Math.ceil(a.length*.95)-1],max:a.at(-1),samples:a.length}};
async function setup(browser,html,width){
 const page=await browser.newPage({viewport:{width,height:width*9/16},deviceScaleFactor:1});
 const errors=[];page.on('pageerror',e=>errors.push(e.message));
 await page.route('**/*',r=>{const u=new URL(r.request().url());if(u.origin!==origin)return r.abort();return r.fulfill(u.pathname==='/index.html'?{contentType:'text/html; charset=utf-8',body:html}:{contentType:'application/json',body:'{}'})});
 await page.goto(origin+'/index.html?tv=1');await page.locator('.hero').waitFor();
 await page.waitForFunction(()=>isPackagedTv()&&!rutubeLoading&&animeState!=='loading');
 return {page,errors};
}
async function heroCheck(browser,html,width,variant){
 const {page,errors}=await setup(browser,html,width);
 try{
 const result=await page.evaluate(()=>{const first=document.querySelector('.poster'),dot=document.querySelector('.dots button:nth-child(2)');if(!first||!dot)return {skipped:'not enough seeded banners'};dot.focus();const start=performance.now();dot.click();const end=performance.now();return {sameCard:first===document.querySelector('.poster'),selected:document.querySelector('.dots button:nth-child(2)').classList.contains('selected'),focused:document.activeElement.getAttribute('aria-label'),duration_ms:end-start}});
 if(!result.skipped){assert.equal(result.selected,true);assert.equal(result.focused,'Баннер 2');if(variant==='after')assert.equal(result.sameCard,true)}
 assert.deepEqual(errors,[]);return result;
 }finally{await page.close()}
}
async function measure(browser,html,width,size,variant){
 const {page,errors}=await setup(browser,html,width);const cdp=await page.context().newCDPSession(page);
 const readHeap=async()=>{await cdp.send('HeapProfiler.collectGarbage');const m=await cdp.send('Runtime.getHeapUsage');return m.usedSize};
 try{
 const initialHeap=await readHeap();
 const render=await page.evaluate(n=>{films.length=0;animeItems=[];rutubeItems=[];for(let i=0;i<n;i++)films.push({id:'perf-'+i,name:'Fixture movie '+i,original:'Fixture',year:2020,type:'Фильмы',genre:'Драма',desc:'Synthetic fixture',available:false,color:'#444',symbol:'x'});page='Поиск';resetFilters();$('search').value='';const start=performance.now();render({resetScroll:true,restoreFocus:false});document.querySelector('.poster:last-child')?.getBoundingClientRect();void $('content').offsetHeight;return {ms:performance.now()-start,posters:document.querySelectorAll('#content .poster').length,dom:document.querySelectorAll('#content *').length,hydrated:document.querySelectorAll('#content .poster-info').length}},size);
 assert.equal(render.posters,size);
 await page.evaluate(()=>new Promise(r=>requestAnimationFrame(()=>requestAnimationFrame(r))));
 const settled=await page.evaluate(()=>({dom:document.querySelectorAll('#content *').length,hydrated:document.querySelectorAll('#content .poster-info').length,visibleMissing:[...document.querySelectorAll('#content .poster')].filter(e=>{const r=e.getBoundingClientRect();return r.bottom>0&&r.top<innerHeight&&r.right>0&&r.left<innerWidth&&!e.querySelector('.poster-info')}).length}));
 assert.equal(settled.visibleMissing,0);
 const heap=await readHeap();
 const navigation=await page.evaluate(async()=>{const cards=document.querySelectorAll('#content .poster'),first=cards[0];focusControl(first);const sync=[],frame=[],long=[];const observer=typeof PerformanceObserver==='function'&&PerformanceObserver.supportedEntryTypes.includes('longtask')?new PerformanceObserver(l=>long.push(...l.getEntries().map(e=>e.duration))):null;observer?.observe({entryTypes:['longtask']});const raf=()=>new Promise(r=>requestAnimationFrame(r));for(let i=0;i<30;i++){const key=i<20?(i%2?'ArrowLeft':'ArrowRight'):(i%2?'ArrowUp':'ArrowDown');const t=performance.now();document.activeElement.dispatchEvent(new KeyboardEvent('keydown',{key,bubbles:true,cancelable:true}));void document.activeElement.getBoundingClientRect();sync.push(performance.now()-t);const a=await raf(),b=await raf();frame.push(b-a)}observer?.disconnect();const last=cards[cards.length-1];focusControl(last);const lastKey=last.dataset.focusKey,hydrated=!!last.querySelector('.poster-info');const scroll=window.scrollY;last.click();const opened=$('modal').open;closeFilm();return {sync,frame,long,lastKey,hydrated,opened,restored:document.activeElement.dataset.focusKey===lastKey,scrollDelta:Math.abs(window.scrollY-scroll)}});
 assert.equal(navigation.hydrated,true);assert.equal(navigation.opened,true);assert.equal(navigation.restored,true);
 assert.deepEqual(errors,[]);
 return {size,width,variant,render,settled,heap_delta_bytes:heap-initialHeap,nav_handler_layout_ms:summary(navigation.sync),raf_interval_ms:summary(navigation.frame),long_task_ms:navigation.long,focus_restored:navigation.restored,scroll_delta_px:navigation.scrollDelta};
 }finally{await page.close()}
}
(async()=>{const browser=await chromium.launch({headless:true,args:['--enable-precise-memory-info']});const results=[],heroes=[];try{for(const width of widths){for(const [variant,html] of [['before',before],['after',after]]){heroes.push({width,variant,...await heroCheck(browser,html,width,variant)});for(const size of sizes){const row=await measure(browser,html,width,size,variant);results.push(row);console.log(JSON.stringify(row));fs.writeFileSync(path.join(evidence,'catalog-perf.json'),JSON.stringify({base,results,heroes},null,2))}}}console.log(JSON.stringify({heroes}));}finally{await browser.close()}})().catch(e=>{console.error(e);process.exitCode=1});
