'use strict';
const {chromium}=require('playwright');
const assert=require('node:assert/strict'),fs=require('node:fs'),path=require('node:path');
const html=fs.readFileSync(path.join(__dirname,'../index.html'),'utf8');
const origin='https://appassets.androidplatform.net:8765';
const evidence=path.join(__dirname,'evidence');fs.mkdirSync(evidence,{recursive:true});
(async()=>{const browser=await chromium.launch({headless:true});const report=[];
try{for(const width of [1920,3840]){
const page=await browser.newPage({viewport:{width,height:width*9/16}});const errors=[];page.on('pageerror',e=>errors.push(e.message));
await page.route('**/*',async r=>{const u=new URL(r.request().url());if(u.origin!==origin)return r.abort();return r.fulfill({status:200,contentType:u.pathname.startsWith('/_catalog/')?'application/json':'text/html',body:u.pathname.startsWith('/_catalog/')?'{}':html})});
await page.goto(origin+'/index.html?tv=1');await page.locator('.hero').waitFor();
assert.equal(await page.evaluate(()=>isPackagedTv()),true);
assert.equal(await page.evaluate(()=>document.documentElement.classList.contains('packaged-tv')),true);
const times=[];for(let i=0;i<30;i++){
const label=i%2?'Главная':'Настройки';
const elapsed=await page.evaluate(async label=>{const b=[...document.querySelectorAll('#nav button')].find(x=>x.getAttribute('aria-label')===label);const t=performance.now();b.click();for(let i=0;i<120;i++){await new Promise(requestAnimationFrame);if(document.querySelector('.search-intro h1').textContent===label){await new Promise(requestAnimationFrame);return performance.now()-t}}throw Error('Navigation timeout: '+label)},label);
times.push(elapsed);
}
times.sort((a,b)=>a-b);
await page.evaluate(()=>{const buttons=[...document.querySelectorAll('#nav button')];for(const label of ['Фильмы','Настройки','Фильмы'])buttons.find(b=>b.getAttribute('aria-label')===label).click()});
await page.waitForFunction(()=>document.querySelector('.search-intro h1').textContent==='Фильмы');
await page.locator('.poster').first().waitFor();await page.locator('#nav button[aria-label="Настройки"]').click();await page.locator('#restartApp').waitFor();assert.deepEqual(errors,[]);
report.push({width,samples:times.length,p50_ms:times[14],p95_ms:times[28],max_ms:times[29],scope:'click to subsequent RAF after section DOM update; mocked network, not physical TV frame presentation',rapid_navigation:'PASS',restart_control:'PASS'});
await page.close();
}}finally{await browser.close();fs.writeFileSync(path.join(evidence,'packaged-tv.json'),JSON.stringify(report,null,2));console.log(JSON.stringify(report,null,2))}})().catch(e=>{console.error(e);process.exitCode=1});
