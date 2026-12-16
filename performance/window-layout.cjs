'use strict';
const {chromium}=require('playwright'),fs=require('node:fs'),path=require('node:path'),assert=require('node:assert/strict');
const {execFileSync}=require('node:child_process');
const root=path.resolve(__dirname,'..'),base='f31fa4d7008053613b3218ed6edb0999440d8510',origin='https://appassets.androidplatform.net:8765';
const before=execFileSync('git',['show',base+':web-prototype/index.html'],{cwd:root,encoding:'utf8',maxBuffer:2*1024*1024}),after=fs.readFileSync(path.join(root,'web-prototype/index.html'),'utf8');
const evidence=path.join(root,'web-prototype/qa/evidence');fs.mkdirSync(evidence,{recursive:true});
const flush=page=>page.evaluate(()=>new Promise(r=>requestAnimationFrame(()=>requestAnimationFrame(()=>requestAnimationFrame(r)))));
async function test(browser,html,variant,width){
 const page=await browser.newPage({viewport:{width,height:width*9/16}}),errors=[];page.on('pageerror',e=>errors.push(e.message));
 await page.route('**/*',r=>{const u=new URL(r.request().url());if(u.origin!==origin)return r.abort();return r.fulfill(u.pathname==='/index.html'?{contentType:'text/html; charset=utf-8',body:html}:{contentType:'application/json',body:'{}'})});
 await page.goto(origin+'/index.html?tv=1');await page.locator('.hero').waitFor();
 await page.waitForFunction(()=>isPackagedTv()&&!rutubeLoading&&animeState!=='loading');
 try{
 await page.evaluate(()=>{for(let i=0;i<1000;i++)films.push({id:'shelf-'+i,name:'Fixture '+i,original:'Fixture',year:2020,type:'Фильмы',genre:'Драма',desc:'Synthetic',available:false,color:'#444',symbol:'x'});render({resetScroll:true,restoreFocus:false})});
 await flush(page);
 const info=await page.evaluate(async()=>{const grid=[...document.querySelectorAll('.grid')].find(x=>x.dataset.rowKey==='Остальная коллекция'),count=grid._virtual?.list.length||grid.querySelectorAll('.poster').length,get=i=>grid._virtual?virtualPoster(grid._virtual,i):grid.querySelectorAll('.poster')[i],wait=()=>new Promise(r=>requestAnimationFrame(()=>requestAnimationFrame(r)));const first=get(0),lastIndex=count-1;focusControl(first);await wait();const r=first.getBoundingClientRect(),initial={x:r.x,y:r.y,w:r.width,h:r.height,scrollWidth:grid.scrollWidth,clientWidth:grid.clientWidth};const last=get(lastIndex);focusControl(last);await wait();const key=last.dataset.focusKey,scroll=grid.scrollLeft,lastRect=last.getBoundingClientRect(),lastGeometry={x:lastRect.x,y:lastRect.y,w:lastRect.width,h:lastRect.height,scroll};const mounted=grid.querySelectorAll('.poster').length;document.activeElement.dispatchEvent(new KeyboardEvent('keydown',{key:'ArrowLeft',bubbles:true,cancelable:true}));await wait();const previous=document.activeElement.dataset.focusKey;document.activeElement.dispatchEvent(new KeyboardEvent('keydown',{key:'ArrowRight',bubbles:true,cancelable:true}));await wait();const back=document.activeElement.dataset.focusKey===key;render();await wait();const restored=document.activeElement.dataset.focusKey===key;return {count,initial,lastGeometry,mounted,back,restored,previousDifferent:previous!==key,scrollDelta:Math.abs([...document.querySelectorAll('.grid')].find(x=>x.dataset.rowKey==='Остальная коллекция').scrollLeft-scroll)}});
 assert.ok(info.count>=1000);assert.ok(info.initial.scrollWidth>info.initial.clientWidth);assert.equal(info.previousDifferent,true);assert.equal(info.back,true);assert.equal(info.restored,true);assert.ok(info.scrollDelta<=2);
 if(variant==='after')assert.ok(info.mounted<=100);
 await page.setViewportSize({width:width===1920?1600:2560,height:width===1920?900:1440});await flush(page);
 const resized=await page.evaluate(()=>{const grid=[...document.querySelectorAll('.grid')].find(x=>x.dataset.rowKey==='Остальная коллекция');const active=document.activeElement;return {focused:active.dataset.focusKey||null,mounted:grid.querySelectorAll('.poster').length,scrollWidth:grid.scrollWidth,clientWidth:grid.clientWidth}});
 assert.ok(resized.focused);assert.ok(resized.scrollWidth>resized.clientWidth);
 assert.deepEqual(errors,[]);
 return {width,variant,horizontal:info,resized};
 }finally{await page.close()}
}
(async()=>{const browser=await chromium.launch({headless:true});const rows=[];try{for(const width of [1920,3840]){const a=await test(browser,before,'before',width),b=await test(browser,after,'after',width);rows.push(a,b);console.log(JSON.stringify(a));console.log(JSON.stringify(b));fs.writeFileSync(path.join(evidence,'window-layout.json'),JSON.stringify(rows,null,2));for(const k of ['x','y','w','h'])assert.ok(Math.abs(a.horizontal.initial[k]-b.horizontal.initial[k])<=3,'initial horizontal geometry '+k);assert.ok(Math.abs(a.horizontal.initial.scrollWidth-b.horizontal.initial.scrollWidth)<=20,'horizontal scroll extent');for(const k of ['x','y','w','h'])assert.ok(Math.abs(a.horizontal.lastGeometry[k]-b.horizontal.lastGeometry[k])<=3,'tail horizontal geometry '+k);}}finally{await browser.close()}})().catch(e=>{console.error(e);process.exitCode=1});
