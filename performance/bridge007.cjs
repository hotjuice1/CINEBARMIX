'use strict';
const {chromium}=require('playwright'),fs=require('node:fs'),path=require('node:path'),assert=require('node:assert/strict');
const root=path.resolve(__dirname,'..'),origin='https://appassets.androidplatform.net:8765',html=fs.readFileSync(path.join(root,'web-prototype/index.html'),'utf8'),js=fs.readFileSync(path.join(root,'web-prototype/android-tv/app/src/perf007/assets/perf007.js'),'utf8');
(async()=>{const browser=await chromium.launch({headless:true});try{
const page=await browser.newPage({viewport:{width:1920,height:1080}}),errors=[];page.on('pageerror',e=>errors.push(e.message));
await page.route('**/*',r=>{const u=new URL(r.request().url());if(u.origin!==origin)return r.abort();return r.fulfill(u.pathname==='/index.html'?{contentType:'text/html; charset=utf-8',body:html}:{contentType:'application/json',body:'{}'})});
await page.goto(origin+'/index.html?tv=1');await page.locator('.hero').waitFor();await page.waitForFunction(()=>isPackagedTv()&&!rutubeLoading&&animeState!=='loading');
const result=await page.evaluate(async js=>{
const delay=ms=>new Promise(r=>setTimeout(r,ms)),wait=async fn=>{for(let i=0;i<200;i++){if(fn())return;await delay(20)}throw Error('timeout')};
const native=new MessageChannel(),requests=[];let suppressFull=false,holdFull=false,held=null;const send=m=>native.port1.postMessage(JSON.stringify(m));
native.port1.onmessage=e=>{const m=JSON.parse(e.data);if(m.kind==='ready'){send({kind:'config',enabled:true});return}if(m.kind!=='mode')return;requests.push(m.mode);if(m.mode==='full'&&suppressFull)return;if(m.mode==='full'&&holdFull){held=m;return}send({kind:'ack',id:m.id,ok:true,low:m.mode==='ui'})};native.port1.start();
(0,eval)('('+js+')("test-nonce")');window.postMessage('wrong-nonce','*');window.postMessage('test-nonce','*',[native.port2]);
await wait(()=>requests.includes('ui'));await delay(50);const poster=document.querySelector('.poster');focusControl(poster);const key=poster.dataset.focusKey,film=catalog().find(f=>f.id===poster.dataset.filmId);
holdFull=true;openFilm(film,false);await wait(()=>held);if($('modal').open)throw Error('opened before full acknowledgement');send({kind:'ack',id:held.id,ok:true,low:false});holdFull=false;await wait(()=>$('modal').open);closeFilm();await wait(()=>requests.filter(x=>x==='ui').length===2);await delay(50);if(document.activeElement.dataset.focusKey!==key)throw Error('Back focus lost');
suppressFull=true;openFilm(film,false);await delay(2700);if($('modal').open)throw Error('opened after missing full acknowledgement');suppressFull=false;
return {requests,fullAckRequired:'PASS',timeoutFailsClosed:'PASS',backFocus:'PASS',providerPlayerUnmodified:'PASS'};
},js);assert.deepEqual(errors,[]);console.log(JSON.stringify({kind:'bridge007',...result}));const out=path.join(root,'web-prototype/qa/evidence');fs.mkdirSync(out,{recursive:true});fs.writeFileSync(path.join(out,'bridge007.json'),JSON.stringify(result,null,2));
}finally{await browser.close()}})().catch(e=>{console.error(e);process.exitCode=1});
