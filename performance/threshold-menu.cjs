'use strict';
const {chromium}=require('playwright'),fs=require('node:fs'),path=require('node:path'),assert=require('node:assert/strict');
const {execFileSync}=require('node:child_process');
const root=path.resolve(__dirname,'..'),base='14ca9cbcff2630642bcdff8e8274f808be48d815',origin='https://appassets.androidplatform.net:8765';
const before=execFileSync('git',['show',base+':web-prototype/index.html'],{cwd:root,encoding:'utf8',maxBuffer:2*1024*1024}),after=fs.readFileSync(path.join(root,'web-prototype/index.html'),'utf8');
const width=Number(process.env.WIDTH||1920),profile=process.env.PROFILE||'plain',rate=profile==='images-cpu4'?4:1,images=rate===4,sizes=[100,160,200,256,320,500],evidence=path.join(root,'web-prototype/qa/evidence');fs.mkdirSync(evidence,{recursive:true});
const quant=(v,q)=>[...v].sort((a,b)=>a-b)[Math.ceil(v.length*q)-1],summary=v=>({p50:quant(v,.5),p95:quant(v,.95),p99:quant(v,.99),samples:v.length});
async function setup(browser,html){
 const page=await browser.newPage({viewport:{width,height:width*9/16},deviceScaleFactor:1}),errors=[];page.on('pageerror',e=>errors.push(e.message));
 const png=await page.evaluate(()=>{const c=document.createElement('canvas');c.width=320;c.height=480;const x=c.getContext('2d');const g=x.createLinearGradient(0,0,320,480);g.addColorStop(0,'#2d2418');g.addColorStop(1,'#e5af53');x.fillStyle=g;x.fillRect(0,0,320,480);return c.toDataURL('image/png').split(',')[1]});
 await page.route('**/*',r=>{const u=new URL(r.request().url());if(u.origin!==origin)return r.abort();if(u.pathname.startsWith('/poster/'))return r.fulfill({contentType:'image/png',body:Buffer.from(png,'base64')});return r.fulfill(u.pathname==='/index.html'?{contentType:'text/html; charset=utf-8',body:html}:{contentType:'application/json',body:'{}'})});
 await page.goto(origin+'/index.html?tv=1');await page.locator('.hero').waitFor();await page.waitForFunction(()=>isPackagedTv()&&!rutubeLoading&&animeState!=='loading');
 const cdp=await page.context().newCDPSession(page);await cdp.send('Emulation.setCPUThrottlingRate',{rate});return {page,errors};
}
async function threshold(browser,mode){
 const html=after.replace(/const VIRTUAL_CATALOG_MIN=\d+;/,'const VIRTUAL_CATALOG_MIN='+(mode==='window'?100:999999)+';');assert.notEqual(html,after);
 const {page,errors}=await setup(browser,html);try{
 const trials=[];
 for(let rep=0;rep<3;rep++)for(const size of (rep%2?[...sizes].reverse():sizes)){
 const row=await page.evaluate(async({size,images,rep,mode})=>{
 const raf=()=>new Promise(r=>requestAnimationFrame(r));const wait=async()=>{await raf();await raf();await raf()};
 films.length=0;animeItems=[];rutubeItems=[];for(let i=0;i<size;i++)films.push({id:'sweep-'+i,name:'Fixture '+i,original:'Fixture',year:2020,type:'Фильмы',genre:'Драма',desc:'Synthetic',available:false,color:'#444',symbol:'x',poster:images?location.origin+'/poster/'+i+'.png':''});page='Поиск';resetFilters();$('search').value='';const t=performance.now();render({resetScroll:true,restoreFocus:false});void $('content').offsetHeight;const renderMs=performance.now()-t;await wait();const grid=document.querySelector('.grid'),first=grid.querySelector('.poster');focusControl(first);await wait();
 const sync=[],intervals=[];let last=await raf();for(let i=0;i<8;i++){const key=i%2?'ArrowUp':'ArrowDown',s=performance.now();document.activeElement.dispatchEvent(new KeyboardEvent('keydown',{key,bubbles:true,cancelable:true}));void document.activeElement.getBoundingClientRect();sync.push(performance.now()-s);const a=await raf();intervals.push(a-last);last=a;const b=await raf();intervals.push(b-last);last=b}
 return {size,rep,mode,render_ms:renderMs,sync,intervals,dom:document.querySelectorAll('#content *').length,mounted:grid.querySelectorAll('.poster').length,windowed:!!grid._virtual,logical:grid._virtual?.list.length||grid.querySelectorAll('.poster').length};
 },{size,images,rep,mode});
 assert.equal(row.logical,size);assert.equal(row.windowed,mode==='window');trials.push(row);
 }assert.deepEqual(errors,[]);return trials;
 }finally{await page.close()}
}
async function menu(browser,html,variant){
 const {page,errors}=await setup(browser,html);try{
 const r=await page.evaluate(async images=>{
 for(let i=0;i<1000;i++)films.push({id:'menu-'+i,name:'Menu fixture '+i,original:'Fixture',year:2020,type:'Фильмы',genre:'Драма',desc:'Synthetic',available:false,color:'#444',symbol:'x',poster:images?location.origin+'/poster/'+i+'.png':''});render({resetScroll:true,restoreFocus:false});const raf=()=>new Promise(r=>requestAnimationFrame(r)),arrows=[],switches=[],rafIntervals=[],long=[];const po=new PerformanceObserver(l=>long.push(...l.getEntries().map(e=>e.duration)));po.observe({entryTypes:['longtask']});const buttons=[...$('nav').querySelectorAll('button')];
 for(let round=0;round<12;round++){
 const down=round%2===0,from=down?buttons[0]:buttons.at(-1),to=down?buttons.at(-1):buttons[0];focusControl(from);let last=await raf();
 for(let i=0;i<buttons.length-1;i++){const t=performance.now();document.activeElement.dispatchEvent(new KeyboardEvent('keydown',{key:down?'ArrowDown':'ArrowUp',bubbles:true,cancelable:true}));void document.activeElement.getBoundingClientRect();arrows.push(performance.now()-t);const a=await raf();rafIntervals.push(a-last);last=a}
 if(document.activeElement!==to)throw Error('wrong sidebar focus');const label=to.getAttribute('aria-label'),start=performance.now();to.click();let seen=false;for(let i=0;i<120;i++){await raf();if(document.querySelector('.search-intro h1').textContent===label){await raf();seen=true;break}}if(!seen)throw Error('section timeout');if(activeNav()!==to)throw Error('active section mismatch');switches.push({label,ms:performance.now()-start});await raf();
 }po.takeRecords().forEach(e=>long.push(e.duration));po.disconnect();return {arrows,switches,rafIntervals,long};
 },images);assert.deepEqual(errors,[]);return {variant,arrow_ms:summary(r.arrows),switch_ms:summary(r.switches.map(x=>x.ms)),switches:r.switches,raf_ms:summary(r.rafIntervals),long_tasks:r.long,raw:r};
 }finally{await page.close()}
}
(async()=>{const browser=await chromium.launch({headless:true});try{
 const modes=width===1920?['partial','window']:['window','partial'],trials=[];
 for(const mode of modes)trials.push(...await threshold(browser,mode));
 const thresholds=[];for(const size of sizes)for(const mode of ['partial','window']){const r=trials.filter(x=>x.size===size&&x.mode===mode);thresholds.push({size,mode,render_ms:summary(r.map(x=>x.render_ms)),nav_ms:summary(r.flatMap(x=>x.sync)),raf_ms:summary(r.flatMap(x=>x.intervals)),dom:summary(r.map(x=>x.dom)),mounted:Math.max(...r.map(x=>x.mounted))})}
 const menus=[];for(const [variant,html] of [['before',before],['after',after]])menus.push(await menu(browser,html,variant));
 const result={width,profile,rate,thresholds,trials,menus};fs.writeFileSync(path.join(evidence,'threshold-'+width+'-'+profile+'.json'),JSON.stringify(result,null,2));console.log(JSON.stringify({kind:'threshold-menu',...result}));
 }finally{await browser.close()}})().catch(e=>{console.error(e);process.exitCode=1});
