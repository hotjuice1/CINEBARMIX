'use strict';
const {chromium}=require('playwright'),fs=require('node:fs'),path=require('node:path'),assert=require('node:assert/strict');
const {execFileSync}=require('node:child_process');
const root=path.resolve(__dirname,'../..'),base=process.env.BASE_SHA||'f31fa4d7008053613b3218ed6edb0999440d8510';
const before=execFileSync('git',['show',base+':web-prototype/index.html'],{cwd:root,encoding:'utf8',maxBuffer:2*1024*1024});
const after=fs.readFileSync(path.join(__dirname,'../index.html'),'utf8');
assert.equal(before.split('</head>')[0],after.split('</head>')[0]);
const origin='https://appassets.androidplatform.net:8765',width=Number(process.env.WIDTH||1920),profile=process.env.PROFILE||'plain',images=profile!=='plain',rate=profile==='images-cpu4'?4:1;
const sizes=(process.env.SIZES||'100,200,256,500,1000,10000').split(',').map(Number),evidence=path.join(__dirname,'evidence');fs.mkdirSync(evidence,{recursive:true});
const summary=v=>{const a=[...v].sort((a,b)=>a-b);return {p50:a[Math.ceil(a.length*.5)-1],p95:a[Math.ceil(a.length*.95)-1],p99:a[Math.ceil(a.length*.99)-1],max:a.at(-1),samples:a.length}};
const flush=page=>page.evaluate(()=>new Promise(r=>requestAnimationFrame(()=>requestAnimationFrame(()=>requestAnimationFrame(r)))));
async function setup(browser,html){
 const page=await browser.newPage({viewport:{width,height:width*9/16},deviceScaleFactor:1});
 const errors=[];page.on('pageerror',e=>errors.push(e.message));
 const png=await page.evaluate(()=>{const c=document.createElement('canvas');c.width=320;c.height=480;const x=c.getContext('2d');const g=x.createLinearGradient(0,0,320,480);g.addColorStop(0,'#2d2418');g.addColorStop(1,'#e5af53');x.fillStyle=g;x.fillRect(0,0,320,480);for(let i=0;i<80;i++){x.fillStyle='rgba(255,255,255,.1)';x.fillRect(i*17%320,i*31%480,30,30)}return c.toDataURL('image/png').split(',')[1]});
 await page.route('**/*',r=>{const u=new URL(r.request().url());if(u.origin!==origin)return r.abort();if(u.pathname.startsWith('/poster/'))return r.fulfill({contentType:'image/png',body:Buffer.from(png,'base64')});return r.fulfill(u.pathname==='/index.html'?{contentType:'text/html; charset=utf-8',body:html}:{contentType:'application/json',body:'{}'})});
 await page.goto(origin+'/index.html?tv=1');await page.locator('.hero').waitFor();
 await page.waitForFunction(()=>isPackagedTv()&&!rutubeLoading&&animeState!=='loading');
 const cdp=await page.context().newCDPSession(page);await cdp.send('Emulation.setCPUThrottlingRate',{rate});
 return {page,errors,cdp};
}
async function run(browser,html,variant,size){
 const {page,errors,cdp}=await setup(browser,html);
 const heap=async()=>{await cdp.send('HeapProfiler.collectGarbage');return (await cdp.send('Runtime.getHeapUsage')).usedSize};
 const count=()=>page.evaluate(()=>({dom:document.querySelectorAll('#content *').length,mounted:document.querySelectorAll('#content .poster').length,images:document.querySelectorAll('#content .poster img').length}));
 try{
 const startHeap=await heap();
 const result=await page.evaluate(({size,images})=>{films.length=0;animeItems=[];rutubeItems=[];for(let i=0;i<size;i++)films.push({id:'perf-'+i,name:'Fixture movie '+i,original:'Fixture',year:2020,type:'Фильмы',genre:'Драма',desc:'Synthetic fixture',available:false,color:'#444',symbol:'x',poster:images?location.origin+'/poster/'+i+'.png':''});page='Поиск';resetFilters();$('search').value='';const start=performance.now();render({resetScroll:true,restoreFocus:false});void $('content').offsetHeight;return {ms:performance.now()-start,dom:document.querySelectorAll('#content *').length,mounted:document.querySelectorAll('#content .poster').length,logical:document.querySelector('.grid')._virtual?.list.length||document.querySelectorAll('#content .poster').length,gridHeight:document.querySelector('.grid').getBoundingClientRect().height,firstRect:(()=>{const r=document.querySelector('.poster').getBoundingClientRect();return [r.x,r.y,r.width,r.height]})()}},{size,images});
 assert.equal(result.logical,size);
 await flush(page);if(images)await page.waitForFunction(()=>!!document.querySelector('#content .poster img'),{},{timeout:20000});
 const settled=await count(),heapDelta=await heap()-startHeap;
 const nav=await page.evaluate(async({size,variant})=>{
 const raf=()=>new Promise(r=>requestAnimationFrame(r));const wait=async()=>{await raf();await raf();await raf()};
 const grid=document.querySelector('.grid'),get=i=>grid._virtual?virtualPoster(grid._virtual,i):grid.querySelectorAll('.poster')[i];
 const first=get(0);focusControl(first);await wait();
 const sync=[],rafIntervals=[],long=[],inputToRaf=[],mounted=[],observer=typeof PerformanceObserver==='function'&&PerformanceObserver.supportedEntryTypes.includes('longtask')?new PerformanceObserver(l=>long.push(...l.getEntries().map(e=>e.duration))):null;
 observer?.observe({entryTypes:['longtask']});let last=await raf();
 for(let i=0;i<24;i++){const key=i<16?(i%4===0?'ArrowRight':i%4===1?'ArrowDown':i%4===2?'ArrowLeft':'ArrowDown'):(i%2?'ArrowUp':'ArrowDown');const t=performance.now();document.activeElement.dispatchEvent(new KeyboardEvent('keydown',{key,bubbles:true,cancelable:true}));void document.activeElement.getBoundingClientRect();sync.push(performance.now()-t);const a=await raf();inputToRaf.push(a-t);rafIntervals.push(a-last);last=a;const b=await raf();rafIntervals.push(b-last);last=b;mounted.push(document.querySelectorAll('#content .poster').length)}
 const tail=get(size-1);focusControl(tail);await wait();const tailKey=tail.dataset.focusKey,scroll=window.scrollY,tailRect=tail.getBoundingClientRect(),tailGeometry=[tailRect.x,tailRect.y,tailRect.width,tailRect.height],tailMounted=document.querySelectorAll('#content .poster').length;
 const focusBefore=tail===document.activeElement,heart=tail.closest('.tile').querySelector('.card-favorite');heart.click();const saved=fav.includes(tail.dataset.filmId);heart.click();
 tail.click();const opened=$('modal').open;closeFilm();await wait();const restored=document.activeElement.dataset.focusKey===tailKey,scrollDelta=Math.abs(window.scrollY-scroll);
 const newGrid=document.querySelector('.grid'),retained=document.activeElement;render();await wait();const reused=retained===document.activeElement,refreshFocus=document.activeElement.dataset.focusKey===tailKey;
 observer?.takeRecords().forEach(e=>long.push(e.duration));observer?.disconnect();
 return {sync,rafIntervals,inputToRaf,long,mounted,tailMounted,tailGeometry,focusBefore,saved,opened,restored,scrollDelta,reused,refreshFocus,logical:newGrid._virtual?.list.length||size};
 },{size,variant});
 assert.equal(nav.focusBefore,true);assert.equal(nav.saved,true);assert.equal(nav.opened,true);assert.equal(nav.restored,true);assert.equal(nav.refreshFocus,true);assert.ok(nav.scrollDelta<=2,'scroll drift '+nav.scrollDelta);
 if(variant==='after'){if(size>=200)assert.ok(Math.max(settled.mounted,nav.tailMounted,...nav.mounted)<=100,'unbounded mounted cards');assert.equal(nav.reused,true,'unchanged catalog lost focused node')}
 assert.deepEqual(errors,[]);
 return {size,width,profile,rate,variant,render:result,settled,heap_delta_bytes:heapDelta,nav_handler_layout_ms:summary(nav.sync),raf_interval_ms:summary(nav.rafIntervals),input_to_next_raf_ms:summary(nav.inputToRaf),long_task_ms:nav.long,max_mounted:Math.max(settled.mounted,nav.tailMounted,...nav.mounted),tailGeometry:nav.tailGeometry,focus_restored:nav.restored,scroll_delta_px:nav.scrollDelta,reused_on_refresh:nav.reused};
 }finally{await page.close()}
}
(async()=>{const browser=await chromium.launch({headless:true,args:['--enable-precise-memory-info']});const rows=[];try{for(const size of sizes){let pair=[];for(const [variant,html] of [['before',before],['after',after]]){const row=await run(browser,html,variant,size);rows.push(row);pair.push(row);console.log(JSON.stringify(row));fs.writeFileSync(path.join(evidence,'window-'+width+'-'+profile+'.json'),JSON.stringify({base,width,profile,rate,rows},null,2))}
 const [a,b]=pair;assert.ok(Math.abs(a.render.gridHeight-b.render.gridHeight)<=Math.max(4,size/100),'grid height drift '+a.render.gridHeight+' vs '+b.render.gridHeight);for(let i=0;i<4;i++){assert.ok(Math.abs(a.render.firstRect[i]-b.render.firstRect[i])<=2,'first geometry changed');assert.ok(Math.abs(a.tailGeometry[i]-b.tailGeometry[i])<=Math.max(3,size/100),'tail geometry changed')}
 }}finally{await browser.close()}})().catch(e=>{console.error(e);process.exitCode=1});
