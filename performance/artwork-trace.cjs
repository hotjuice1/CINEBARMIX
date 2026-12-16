'use strict';
const {chromium}=require('playwright'),{PNG}=require('pngjs'),fs=require('node:fs'),path=require('node:path'),assert=require('node:assert/strict');
const {execFileSync}=require('node:child_process');
const root=path.resolve(__dirname,'..'),base='14ca9cbcff2630642bcdff8e8274f808be48d815',origin='https://appassets.androidplatform.net:8765';
const before=execFileSync('git',['show',base+':web-prototype/index.html'],{cwd:root,encoding:'utf8',maxBuffer:2*1024*1024}),after=fs.readFileSync(path.join(root,'web-prototype/index.html'),'utf8'),width=Number(process.env.WIDTH||1920);
const evidence=path.join(root,'web-prototype/qa/evidence');fs.mkdirSync(evidence,{recursive:true});
const quant=(a,q)=>a.length?[...a].sort((a,b)=>a-b)[Math.ceil(a.length*q)-1]:null;
async function trace(browser,html,variant){
 const page=await browser.newPage({viewport:{width,height:width*9/16},deviceScaleFactor:1}),errors=[];page.on('pageerror',e=>errors.push(e.message));
 const png=await page.evaluate(()=>{const c=document.createElement('canvas');c.width=320;c.height=480;const x=c.getContext('2d');const g=x.createLinearGradient(0,0,320,480);g.addColorStop(0,'#1a2233');g.addColorStop(1,'#c38d44');x.fillStyle=g;x.fillRect(0,0,320,480);for(let i=0;i<80;i++){x.fillStyle='rgba(255,255,255,.1)';x.fillRect(i*17%320,i*31%480,30,30)}return c.toDataURL('image/png').split(',')[1]});
 await page.route('**/*',r=>{const u=new URL(r.request().url());if(u.origin!==origin)return r.abort();if(u.pathname.startsWith('/poster/'))return r.fulfill({contentType:'image/png',body:Buffer.from(png,'base64')});return r.fulfill(u.pathname==='/index.html'?{contentType:'text/html; charset=utf-8',body:html}:{contentType:'application/json',body:'{}'})});
 await page.goto(origin+'/index.html?tv=1');await page.locator('.hero').waitFor();await page.waitForFunction(()=>isPackagedTv()&&!rutubeLoading&&animeState!=='loading');
 const cdp=await page.context().newCDPSession(page);await cdp.send('Emulation.setCPUThrottlingRate',{rate:4});
 const visibleImages=()=>page.waitForFunction(()=>{const p=[...document.querySelectorAll('#content .poster')].filter(e=>{const r=e.getBoundingClientRect();return r.width>0&&r.height>0&&r.right>0&&r.left<innerWidth&&r.bottom>0&&r.top<innerHeight});return p.length&&p.every(e=>{const im=e.querySelector('img');return im&&im.complete&&im.naturalWidth>0})},{},{timeout:20000});
 const screenshot=async suffix=>{await page.waitForTimeout(400);const buf=await page.screenshot({animations:'disabled'});fs.writeFileSync(path.join(evidence,'trace-'+width+'-'+variant+'-'+suffix+'.png'),buf);return buf};
 try{
 const complete=new Promise(resolve=>cdp.once('Tracing.tracingComplete',resolve));
 await cdp.send('Tracing.start',{categories:'devtools.timeline,disabled-by-default-devtools.timeline,blink.user_timing,cc,gpu,toplevel',transferMode:'ReturnAsStream'});
 const t=await page.evaluate(()=>{films.length=0;animeItems=[];rutubeItems=[];for(let i=0;i<1000;i++)films.push({id:'trace-'+i,name:'Fixture movie '+i,original:'Fixture',year:2020,type:'Фильмы',genre:'Драма',desc:'Synthetic',available:false,color:'#444',symbol:'x',poster:location.origin+'/poster/'+i+'.png'});page='Поиск';resetFilters();$('search').value='';const t=performance.now();render({resetScroll:true,restoreFocus:false});focusControl(document.querySelector('.poster'));return t});
 await visibleImages();const firstMs=await page.evaluate(t=>performance.now()-t,t);
 const first=await screenshot('first');
 const tailStart=await page.evaluate(()=>{const g=document.querySelector('.grid'),b=g._virtual?virtualPoster(g._virtual,999):g.querySelectorAll('.poster')[999],t=performance.now();focusControl(b);return t});
 await visibleImages();const tailMs=await page.evaluate(t=>performance.now()-t,tailStart);
 const tail=await screenshot('tail');
 const backStart=await page.evaluate(()=>{const g=document.querySelector('.grid'),b=g._virtual?virtualPoster(g._virtual,0):g.querySelectorAll('.poster')[0],t=performance.now();focusControl(b);return t});
 await visibleImages();const backMs=await page.evaluate(t=>performance.now()-t,backStart);
 const tailCheck=await page.evaluate(()=>({key:document.activeElement.dataset.focusKey,images:document.querySelectorAll('#content .poster img').length}));
 assert.ok(tailCheck.key.endsWith('trace-0'));assert.deepEqual(errors,[]);
 await cdp.send('Tracing.end');const stream=(await complete).stream;let raw='';for(;;){const r=await cdp.send('IO.read',{handle:stream});raw+=r.base64Encoded?Buffer.from(r.data,'base64').toString('utf8'):r.data;if(r.eof)break}await cdp.send('IO.close',{handle:stream});
 const events=JSON.parse(raw).traceEvents,groups={decode:/^(Decode Image|ImageDecodeTask|DecodeImage|Image Decode)$/i,raster:/^RasterTask$/i,paint:/^Paint$/i,layout:/^Layout$/i,composite:/^(CompositeLayers|UpdateLayerTree|Commit)$/i};
 const metrics={};for(const [k,re] of Object.entries(groups)){const ds=events.filter(e=>e.ph==='X'&&re.test(e.name)&&typeof e.dur==='number').map(e=>e.dur/1000);metrics[k]={count:ds.length,total_ms:ds.reduce((a,b)=>a+b,0),p95_ms:quant(ds,.95),max_ms:ds.length?Math.max(...ds):null}}
 fs.writeFileSync(path.join(evidence,'trace-'+width+'-'+variant+'.json'),raw);
 return {result:{width,variant,first_visible_images_ms:firstMs,tail_visible_images_ms:tailMs,return_visible_images_ms:backMs,all_visible_images:'PASS',trace:metrics,trace_events:events.length},first,tail};
 }finally{await page.close()}
}
function diff(a,b){const x=PNG.sync.read(a),y=PNG.sync.read(b);assert.equal(x.width,y.width);assert.equal(x.height,y.height);let n=0,large=0;for(let i=0;i<x.data.length;i+=4){const d=Math.max(Math.abs(x.data[i]-y.data[i]),Math.abs(x.data[i+1]-y.data[i+1]),Math.abs(x.data[i+2]-y.data[i+2]));if(d)n++;if(d>10)large++}return {pixels:x.width*x.height,different:n,channel_delta_over_10:large,fraction_over_10:large/(x.width*x.height)}}
(async()=>{const browser=await chromium.launch({headless:true});try{const a=await trace(browser,before,'before'),b=await trace(browser,after,'after'),result={kind:'artwork-trace',width,profile:'images-cpu4',before:a.result,after:b.result,screenshot_diff:{first:diff(a.first,b.first),tail:diff(a.tail,b.tail)},scope:'headless Chromium trace; events may overlap across threads; no physical GPU or decode proof from missing events'};fs.writeFileSync(path.join(evidence,'artwork-trace-'+width+'.json'),JSON.stringify(result,null,2));console.log(JSON.stringify(result))}finally{await browser.close()}})().catch(e=>{console.error(e);process.exitCode=1});
