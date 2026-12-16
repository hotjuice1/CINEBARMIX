'use strict';
const {chromium}=require('playwright'),fs=require('node:fs'),path=require('node:path'),assert=require('node:assert/strict');
const {execFileSync}=require('node:child_process');
const root=path.resolve(__dirname,'..'),base='7ac0c797b486fd2f46c2585ab49e00f0d5a330a4',origin='https://appassets.androidplatform.net:8765';
const before=execFileSync('git',['show',base+':web-prototype/index.html'],{cwd:root,encoding:'utf8',maxBuffer:2*1024*1024}),after=fs.readFileSync(path.join(root,'web-prototype/index.html'),'utf8');
assert.equal(before.split('</head>')[0],after.split('</head>')[0]);
const width=Number(process.env.WIDTH||1920),profile=process.env.PROFILE||'plain',rate=profile==='images-cpu4'?4:1,images=rate===4;
const evidence=path.join(root,'web-prototype/qa/evidence');fs.mkdirSync(evidence,{recursive:true});
const quant=(a,q)=>a.length?[...a].sort((a,b)=>a-b)[Math.ceil(a.length*q)-1]:null,summary=a=>({n:a.length,p50:quant(a,.5),p95:quant(a,.95),p99:quant(a,.99),max:a.length?Math.max(...a):null});
async function run(browser,html,variant){
 const page=await browser.newPage({viewport:{width,height:width*9/16},deviceScaleFactor:1}),errors=[];page.on('pageerror',e=>errors.push(e.message));
 const png=await page.evaluate(()=>{const c=document.createElement('canvas');c.width=320;c.height=480;const x=c.getContext('2d');const g=x.createLinearGradient(0,0,320,480);g.addColorStop(0,'#2d2418');g.addColorStop(1,'#e5af53');x.fillStyle=g;x.fillRect(0,0,320,480);return c.toDataURL('image/png').split(',')[1]});
 await page.route('**/*',r=>{const u=new URL(r.request().url());if(u.origin!==origin)return r.abort();if(u.pathname.startsWith('/poster/'))return r.fulfill({contentType:'image/png',body:Buffer.from(png,'base64')});return r.fulfill(u.pathname==='/index.html'?{contentType:'text/html; charset=utf-8',body:html}:{contentType:'application/json',body:'{}'})});
 await page.goto(origin+'/index.html?tv=1');await page.locator('.hero').waitFor();await page.waitForFunction(()=>isPackagedTv()&&!rutubeLoading&&animeState!=='loading');
 const cdp=await page.context().newCDPSession(page);await cdp.send('Emulation.setCPUThrottlingRate',{rate});
 const heap=async()=>{await cdp.send('HeapProfiler.collectGarbage');return (await cdp.send('Runtime.getHeapUsage')).usedSize};
 try{
 await page.evaluate(images=>{animeItems=[];rutubeItems=[];for(let i=0;i<1000;i++)films.push({id:'s-'+i,name:'Fixture movie '+i,original:'Fixture',year:2020+i%5,type:'Фильмы',genre:i%2?'Драма':'Комедия',desc:'Synthetic fixture',available:i<120,color:'#444',symbol:'x',quality:'HD',poster:images?location.origin+'/poster/'+i+'.png':''});fav=Array.from({length:30},(_,i)=>'s-'+i);history=Object.fromEntries(Array.from({length:20},(_,i)=>['s-'+(i+30),30]));page='Главная';resetFilters();$('search').value='';render({resetScroll:true,restoreFocus:false});focusControl(activeNav())},images);
 const mem=[{switches:0,bytes:await heap()}],rows=[];
 for(let batch=0;batch<5;batch++){
 const result=await page.evaluate(async({batch,variant})=>{
 const raf=()=>new Promise(r=>requestAnimationFrame(r)),long=[],intervals=[],out=[];
 const observer=new PerformanceObserver(l=>long.push(...l.getEntries().map(e=>e.duration)));observer.observe({entryTypes:['longtask']});
 // 20 switches per batch, 100 total; three hot sections plus LRU churn.
 const seq=['Избранное','Главная','Фильмы','Главная','Избранное','Фильмы','Избранное','Главная','Популярное','Новинки','История','Главная','Избранное','Главная','Фильмы','Избранное','Главная','Фильмы','Главная','Фильмы'];
 if(batch===0)window.__seen005=new Set(['Главная']);
 for(const label of seq){const btn=[...$('nav').querySelectorAll('button')].find(x=>x.getAttribute('aria-label')===label);if(!btn)throw Error('missing '+label);focusControl(btn);const hitBefore=typeof screenCacheStats==='undefined'?0:screenCacheStats.hits;const first=!window.__seen005.has(label);window.__seen005.add(label);if(page===label)throw Error('non-switch '+label);const t=performance.now();btn.click();const reaction=performance.now()-t;let last=await raf(),ready=false;for(let j=0;j<120;j++){if(document.querySelector('.search-intro h1').textContent===label){const a=await raf();intervals.push(a-last);ready=true;break}const a=await raf();intervals.push(a-last);last=a}if(!ready)throw Error('section timeout '+label);if(activeNav()!==btn||document.activeElement!==btn)throw Error('nav focus '+label);if(label==='Главная'&&!document.querySelector('.hero'))throw Error('home missing');if(label==='Избранное'&&[...document.querySelectorAll('.poster')].some(b=>!fav.includes(b.dataset.filmId)))throw Error('stale favorite');const elapsed=performance.now()-t;
 let stats=null;if(typeof screenCache!=='undefined'){const entries=[...screenCache.values()];stats={entries:entries.length,nodes:entries.reduce((a,e)=>a+e.fragment.querySelectorAll('*').length,0),posters:entries.reduce((a,e)=>a+e.fragment.querySelectorAll('.poster').length,0)};if(stats.entries>3||stats.nodes>2400||stats.posters>220)throw Error('cache budget exceeded')}
 out.push({label,first,reaction,elapsed,hit:typeof screenCacheStats!=='undefined'&&screenCacheStats.hits>hitBefore,stats});await raf();
 }
 observer.takeRecords().forEach(e=>long.push(e.duration));observer.disconnect();return {out,long,intervals};
 },{batch,variant});rows.push(result);mem.push({switches:(batch+1)*20,bytes:await heap()});}
 const qa=await page.evaluate(async variant=>{
 const raf=()=>new Promise(r=>requestAnimationFrame(r));async function go(label){const b=[...$('nav').querySelectorAll('button')].find(x=>x.getAttribute('aria-label')===label);focusControl(b);b.click();for(let i=0;i<120;i++){await raf();if(document.querySelector('.search-intro h1').textContent===label){await raf();return}}throw Error('go '+label)}
 await go('Главная');const initial=document.querySelector('.poster');await go('Избранное');const favorite=document.querySelector('.poster');await go('Главная');const reused=initial===document.querySelector('.poster');if(variant==='after'&&!reused)throw Error('home identity lost');
 await go('Избранное');const favReused=favorite===document.querySelector('.poster');if(variant==='after'&&!favReused)throw Error('favorite identity lost');
 const remove=document.querySelector('.card-favorite'),id=remove.dataset.favoriteId;remove.click();if(fav.includes(id))throw Error('remove failed');await go('Главная');await go('Избранное');if([...document.querySelectorAll('.poster')].some(b=>b.dataset.filmId===id))throw Error('removed favorite returned');
 await go('Главная');const heart=[...document.querySelectorAll('.card-favorite')].find(b=>!fav.includes(b.dataset.favoriteId));const added=heart.dataset.favoriteId;heart.click();await go('Избранное');if(![...document.querySelectorAll('.poster')].some(b=>b.dataset.filmId===added))throw Error('added favorite missing');
 await go('История');await go('Главная');history['s-999']=1;await go('История');if(![...document.querySelectorAll('.poster')].some(b=>b.dataset.filmId==='s-999'))throw Error('history stale');
 await go('Главная');await go('Фильмы');genreFilter='Драма';render();if([...document.querySelectorAll('.poster')].some(b=>b.dataset.filmId.startsWith('s-')&&Number(b.dataset.filmId.slice(2))%2===0))throw Error('genre mismatch');await go('Главная');await go('Фильмы');if(genreFilter||advancedCount())throw Error('filters not reset');
 await go('Главная');const old=document.querySelector('.hero');films[films.length-1]={...films.at(-1),id:'s-new',name:'New catalog record'};const newBefore=typeof screenCacheStats==='undefined'?0:screenCacheStats.hits;refreshCatalogView();const deferred=old===document.querySelector('.hero');await go('Избранное');await go('Главная');if(typeof screenCacheStats!=='undefined'&&screenCacheStats.hits!==newBefore)throw Error('stale cache hit after catalog update');
 const g=[...document.querySelectorAll('.grid')].find(x=>x.dataset.rowKey==='Остальная коллекция');const ids=g?._virtual?.list.map(f=>f.id)||[...document.querySelectorAll('.poster')].map(b=>b.dataset.filmId);if(!ids.includes('s-new'))throw Error('new data missing');
 // Stable cached screen opens film and restores remote focus after Back.
 const b=document.querySelector('.poster');focusControl(b);const key=b.dataset.focusKey;openFilm(catalog().find(f=>f.id===b.dataset.filmId),false);if(!$('modal').open)throw Error('detail failed');closeFilm();await raf();if(document.activeElement.dataset.focusKey!==key)throw Error('return focus lost');
 return {reused,favReused,providerRefreshDeferred:deferred,favorite:'PASS',history:'PASS',filters:'PASS',catalog:'PASS',detailBack:'PASS',stats:typeof screenCacheStats==='undefined'?null:{...screenCacheStats}};
 },variant);
 assert.deepEqual(errors,[]);
 const all=rows.flatMap(r=>r.out),hits=all.filter(r=>r.hit),long=rows.flatMap(r=>r.long),intervals=rows.flatMap(r=>r.intervals);
 assert.equal(all.length,100);if(variant==='after')assert.ok(hits.length>30,'insufficient actual warm reuse');
 return {kind:'section005',width,profile,rate,variant,metrics:{all:summary(all.map(r=>r.elapsed)),cold:summary(all.filter(r=>r.first).map(r=>r.elapsed)),repeat:summary(all.filter(r=>!r.first).map(r=>r.elapsed)),cacheHits:summary(hits.map(r=>r.elapsed)),reaction:summary(all.map(r=>r.reaction)),raf:summary(intervals),longTasks:long.length,longTaskMax:long.length?Math.max(...long):0},mem,qa,rows:all,long,intervals};
 }finally{await page.close()}
}
(async()=>{const browser=await chromium.launch({headless:true,args:['--enable-precise-memory-info']});try{const results=[];for(const [variant,html] of [['before',before],['after',after]]){const r=await run(browser,html,variant);results.push(r);console.log(JSON.stringify(r));fs.writeFileSync(path.join(evidence,'section005-'+width+'-'+profile+'.json'),JSON.stringify(results,null,2))}}finally{await browser.close()}})().catch(e=>{console.error(e);process.exitCode=1});
