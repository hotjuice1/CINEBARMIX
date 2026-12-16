'use strict';
const {chromium}=require('playwright'),{PNG}=require('pngjs'),assert=require('node:assert/strict'),fs=require('node:fs'),path=require('node:path');
const {execFileSync}=require('node:child_process');
const root=path.resolve(__dirname,'..'),origin='https://appassets.androidplatform.net:8765',base='b0e07292882edbcdbcf268aaf50b0e0d83972a1f',width=Number(process.env.WIDTH||3840);
const before=execFileSync('git',['show',base+':web-prototype/index.html'],{cwd:root,encoding:'utf8',maxBuffer:2*1024*1024}),after=fs.readFileSync(path.join(root,'web-prototype/index.html'),'utf8'),out=path.join(root,'web-prototype/qa/evidence');fs.mkdirSync(out,{recursive:true});
const variants=[['before',before],['fragment',after],['root',after.replace('const SCREEN_REUSE_ROOT=false;','const SCREEN_REUSE_ROOT=true;')]];
const quant=(v,q)=>v.length?[...v].sort((a,b)=>a-b)[Math.ceil(v.length*q)-1]:null;
async function collect(cdp,fn){const done=new Promise(r=>cdp.once('Tracing.tracingComplete',r));await cdp.send('Tracing.start',{categories:'devtools.timeline,disabled-by-default-devtools.timeline,cc,gpu,blink.user_timing',transferMode:'ReturnAsStream'});const value=await fn();await cdp.send('Tracing.end');const stream=(await done).stream;let raw='';for(;;){const r=await cdp.send('IO.read',{handle:stream});raw+=r.base64Encoded?Buffer.from(r.data,'base64').toString('utf8'):r.data;if(r.eof)break}await cdp.send('IO.close',{handle:stream});const groups={style:/^(UpdateLayoutTree|RecalculateStyles|RecalculateStyle)$/i,layout:/^Layout$/i,paint:/^Paint$/i,raster:/^RasterTask$/i,composite:/^(CompositeLayers|UpdateLayerTree|Commit)$/i},result={};const events=JSON.parse(raw).traceEvents;for(const [k,re] of Object.entries(groups)){const ds=events.filter(e=>e.ph==='X'&&re.test(e.name)&&typeof e.dur==='number').map(e=>e.dur/1000);result[k]={count:ds.length,total_ms:ds.reduce((a,b)=>a+b,0),p95:quant(ds,.95)}}return {value,events:result}}
async function run(browser,html,variant){
 const page=await browser.newPage({viewport:{width,height:width*9/16},deviceScaleFactor:1}),errors=[];page.on('pageerror',e=>errors.push(e.message));
 await page.route('**/*',r=>{const u=new URL(r.request().url());if(u.origin!==origin)return r.abort();return r.fulfill(u.pathname==='/index.html'?{contentType:'text/html; charset=utf-8',body:html}:{contentType:'application/json',body:'{}'})});
 await page.goto(origin+'/index.html?tv=1');await page.locator('.hero').waitFor();await page.waitForFunction(()=>isPackagedTv()&&!rutubeLoading&&animeState!=='loading');
 const cdp=await page.context().newCDPSession(page);await cdp.send('Emulation.setCPUThrottlingRate',{rate:4});
 try{
 await page.evaluate(()=>{animeItems=[];rutubeItems=[];for(let i=0;i<1000;i++)films.push({id:'animation-'+i,name:'Fixture '+i,original:'Fixture',year:2020+i%5,type:'Фильмы',genre:'Драма',desc:'Synthetic',available:i<120,color:'#444',symbol:'x',quality:'HD'});fav=Array.from({length:30},(_,i)=>'animation-'+i);page='Главная';render({resetScroll:true,restoreFocus:false});focusControl(activeNav());window.__go006=async label=>{const b=[...$('nav').querySelectorAll('button')].find(x=>x.getAttribute('aria-label')===label);focusControl(b);b.click();for(let i=0;i<120;i++){await new Promise(r=>requestAnimationFrame(r));if(document.querySelector('.search-intro h1').textContent===label){await new Promise(r=>requestAnimationFrame(r));return}}throw Error('section timeout')}});
 await page.evaluate(async()=>{await __go006('Избранное');await __go006('Главная');await __go006('Избранное')});
 await page.waitForTimeout(500);
 // Isolate normal existing animation on an already laid-out screen vs idle; do not disable effects in app.
 const idle=await collect(cdp,()=>page.evaluate(async()=>{const t=performance.now(),a=[];while(performance.now()-t<750)a.push(await new Promise(r=>requestAnimationFrame(r)));return a.slice(1).map((x,i)=>x-a[i])}));
 const animation=await collect(cdp,()=>page.evaluate(async()=>{const t=performance.now(),a=[];uiAnimate($('content'),'ui-section-enter');const animations=$('content').getAnimations().map(x=>({duration:x.effect.getTiming().duration,keyframes:x.effect.getKeyframes().map(k=>({offset:k.offset,opacity:k.opacity,transform:k.transform}))}));while(performance.now()-t<750)a.push(await new Promise(r=>requestAnimationFrame(r)));return {intervals:a.slice(1).map((x,i)=>x-a[i]),animations}}));
 await page.waitForTimeout(500);
 // Pin only the existing animations at a known timeline for visual comparison (test only).
 await page.evaluate(async()=>{await __go006('Главная');for(const a of document.getAnimations()){a.pause();a.currentTime=120}});
 const mid=await page.screenshot();await page.evaluate(()=>{for(const a of document.getAnimations()){a.currentTime=240}});const end=await page.screenshot();
 fs.writeFileSync(path.join(out,'006-'+width+'-'+variant+'-mid.png'),mid);fs.writeFileSync(path.join(out,'006-'+width+'-'+variant+'-end.png'),end);
 assert.deepEqual(errors,[]);
 return {variant,idle,animation,mid,end};
 }finally{await page.close()}
}
function diff(a,b){const x=PNG.sync.read(a),y=PNG.sync.read(b);assert.equal(x.width,y.width);assert.equal(x.height,y.height);let changed=0,over10=0;for(let i=0;i<x.data.length;i+=4){const d=Math.max(Math.abs(x.data[i]-y.data[i]),Math.abs(x.data[i+1]-y.data[i+1]),Math.abs(x.data[i+2]-y.data[i+2]));if(d)changed++;if(d>10)over10++}return {pixels:x.width*x.height,changed,over10,fraction:over10/(x.width*x.height)}}
(async()=>{const browser=await chromium.launch({headless:true});try{const results=[];for(const [v,h] of variants)results.push(await run(browser,h,v));const baseline=results[0];const data={kind:'animation006',width,profile:'cpu4',rows:results.map(r=>({variant:r.variant,idle:{events:r.idle.events,raf_p95:quant(r.idle.value,.95)},animation:{events:r.animation.events,raf_p95:quant(r.animation.value.intervals,.95),keyframes:r.animation.value.animations},midDiff:diff(baseline.mid,r.mid),endDiff:diff(baseline.end,r.end)}))};console.log(JSON.stringify(data));fs.writeFileSync(path.join(out,'animation006-'+width+'.json'),JSON.stringify(data,null,2));}finally{await browser.close()}})().catch(e=>{console.error(e);process.exitCode=1});
