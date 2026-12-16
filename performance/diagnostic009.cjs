'use strict';
const {chromium}=require('playwright'),fs=require('node:fs'),path=require('node:path'),assert=require('node:assert/strict');
const root=path.resolve(__dirname,'..'),origin='https://appassets.androidplatform.net:8765';
const html=fs.readFileSync(path.join(root,'web-prototype/index.html'),'utf8'),js=fs.readFileSync(path.join(root,'web-prototype/android-tv/app/src/perf009/assets/perf009.js'),'utf8');
(async()=>{const browser=await chromium.launch({headless:true});try{
 const page=await browser.newPage({viewport:{width:1920,height:1080}}),events=[],errors=[];
 page.on('console',m=>{if(m.text().startsWith('CINE009 '))events.push(JSON.parse(m.text().slice(8)))});page.on('pageerror',e=>errors.push(e.message));
 await page.route('**/*',r=>{const u=new URL(r.request().url());if(u.origin!==origin)return r.abort();return r.fulfill(u.pathname==='/index.html'?{contentType:'text/html; charset=utf-8',body:html}:{contentType:'application/json',body:'{}'})});
 await page.goto(origin+'/index.html?tv=1');await page.locator('.hero').waitFor();
 await page.evaluate(js);await page.waitForTimeout(100);
 assert.ok(events.some(e=>e.kind==='ready'&&e.nav===0));
 const seq=[9,0,5,0];let current=0;for(const to of seq){const key=to>current?'ArrowDown':'ArrowUp';for(let i=0;i<Math.abs(to-current);i++){await page.keyboard.press(key);await page.waitForTimeout(20)}await page.waitForFunction(to=>[...document.querySelectorAll('#nav button')].indexOf(document.activeElement)===to,to);await page.keyboard.press('Enter');await page.waitForFunction(to=>[...document.querySelectorAll('#nav button')].findIndex(x=>x.classList.contains('active'))===to,to);await page.waitForTimeout(200);assert.ok(events.some(e=>e.kind==='section'&&e.to===to&&typeof e.raf_ms==='number'));current=to}
 assert.ok(events.some(e=>e.kind==='section'&&typeof e.input_raf_ms==='number'));assert.ok(events.some(e=>e.kind==='viewport'&&e.w===1920));
 await page.waitForTimeout(10500);assert.ok(events.some(e=>e.kind==='periodic'&&e.nodes>0));assert.deepEqual(errors,[]);
 console.log(JSON.stringify({kind:'diagnostic009',sections:events.filter(e=>e.kind==='section'&&typeof e.raf_ms==='number').length,keyboard:'PASS',viewport:'PASS',periodic:'PASS',errors}));
 }finally{await browser.close()}})().catch(e=>{console.error(e);process.exitCode=1});
