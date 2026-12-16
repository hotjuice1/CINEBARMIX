'use strict';
const {chromium}=require('playwright'),fs=require('node:fs'),path=require('node:path'),assert=require('node:assert/strict');
const {execFileSync}=require('node:child_process');
const root=path.resolve(__dirname,'..'),base='14ca9cbcff2630642bcdff8e8274f808be48d815',origin='https://appassets.androidplatform.net:8765';
const before=execFileSync('git',['show',base+':web-prototype/index.html'],{cwd:root,encoding:'utf8',maxBuffer:2*1024*1024}),after=fs.readFileSync(path.join(root,'web-prototype/index.html'),'utf8');
const evidence=path.join(root,'web-prototype/qa/evidence');fs.mkdirSync(evidence,{recursive:true});
const quant=(a,q)=>[...a].sort((a,b)=>a-b)[Math.ceil(a.length*q)-1];
async function run(browser,html,variant){
 const page=await browser.newPage({viewport:{width:3840,height:2160}}),errors=[];page.on('pageerror',e=>errors.push(e.message));
 await page.route('**/*',r=>{const u=new URL(r.request().url());if(u.origin!==origin)return r.abort();return r.fulfill(u.pathname==='/index.html'?{contentType:'text/html; charset=utf-8',body:html}:{contentType:'application/json',body:'{}'})});
 await page.goto(origin+'/index.html?tv=1');await page.locator('.hero').waitFor();await page.waitForFunction(()=>isPackagedTv()&&!rutubeLoading&&animeState!=='loading');
 const cdp=await page.context().newCDPSession(page);await cdp.send('Emulation.setCPUThrottlingRate',{rate:4});
 try{
 const result=await page.evaluate(variant=>{
 const results=[];
 for(const n of [100,200,1000,10000]){
 films.length=0;animeItems=[];rutubeItems=[];for(let i=0;i<n;i++)films.push({id:'cache-'+i,name:'Fixture '+i,original:'Fixture',year:2020,type:'Фильмы',genre:'Драма',desc:'Synthetic',available:false,color:'#444',symbol:'x'});
 const coldStart=performance.now(),first=catalog(),cold=performance.now()-coldStart,hot=[],same=[];
 for(let i=0;i<30;i++){const t=performance.now(),items=catalog();hot.push(performance.now()-t);same.push(items===first)}
 if(first.length!==n)throw Error('catalog count');if(variant==='after'&&!same.every(Boolean))throw Error('cache miss on stable catalog');
 const old=films[0];films[0]={...old,name:'Updated fixture'};const changed=catalog();if(changed[0].name!=='Updated fixture')throw Error('film update stale');
 animeItems=[{...old,id:'ani-fixture',name:'Anime fixture',type:'Аниме',anime:true}];const anime=catalog();if(!anime.some(x=>x.id==='ani-fixture'))throw Error('anime update stale');
 rutubeItems=[{...old,id:'rt-fixture',name:'RUTUBE fixture',rutube:['0123456789abcdef0123456789abcdef']}];const rutube=catalog();if(!rutube.some(x=>x.id==='rt-fixture'))throw Error('RUTUBE update stale');
 artworkCache.set(old.id,{poster:'https://image.tmdb.org/t/p/w500/test.jpg'});if(variant==='after')artworkRevision++;const artwork=catalog();if(artwork.find(x=>x.id===old.id)?.poster!=='https://image.tmdb.org/t/p/w500/test.jpg')throw Error('artwork stale');
 artworkCache.delete(old.id);if(variant==='after')artworkRevision++;
 let alias={...films[0],id:'alias-'+n};films.push(alias);fav=[alias.id];history={[alias.id]:123};const merged=catalog();if(merged.some(x=>x.id===alias.id)||!fav.includes(old.id)||history[old.id]!==123)throw Error('alias state stale');
 // Alias migration must also run on cache hit.
 fav=[alias.id];history={[alias.id]:456};catalog();if(!fav.includes(old.id)||history[old.id]!==456)throw Error('cached alias reconciliation stale');
 let dynamic=0;registerVideoProvider('test.dynamic',{catalog:()=>[{...old,id:'d',name:'Dynamic '+(++dynamic)}],streams:()=>[]});const d1=catalog().find(f=>f.id==='provider:test.dynamic:d'),d2=catalog().find(f=>f.id==='provider:test.dynamic:d');if(!d1||!d2||d1.name===d2.name)throw Error('dynamic extension cached');videoProviders.delete('test.dynamic');
 fav=[];history={};results.push({n,cold,hot,same:same.filter(Boolean).length,invalidations:'PASS'});
 }return results;
 },variant);
 assert.deepEqual(errors,[]);return {variant,rows:result.map(r=>({...r,hot_p50:quant(r.hot,.5),hot_p95:quant(r.hot,.95),hot_p99:quant(r.hot,.99)}))};
 }finally{await page.close()}
}
(async()=>{const browser=await chromium.launch({headless:true});try{const results=[await run(browser,before,'before'),await run(browser,after,'after')];const data={kind:'catalog-cache',width:3840,rate:4,results};console.log(JSON.stringify(data));fs.writeFileSync(path.join(evidence,'catalog-cache-004.json'),JSON.stringify(data,null,2))}finally{await browser.close()}})().catch(e=>{console.error(e);process.exitCode=1});
