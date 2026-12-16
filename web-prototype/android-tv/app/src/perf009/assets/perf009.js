(()=>{if(window.__cine009)return;window.__cine009=true;
const emit=(kind,data={})=>console.info('CINE009 '+JSON.stringify({kind,t:Math.round(performance.now()),...data})),nav=document.getElementById('nav'),heading=document.querySelector('.search-intro h1'),modal=document.getElementById('modal');
const index=()=>[...nav.querySelectorAll('button')].indexOf(document.activeElement);
const active=()=>[...nav.querySelectorAll('button')].findIndex(x=>x.classList.contains('active'));
const viewport=()=>emit('viewport',{w:innerWidth,h:innerHeight,dpr:devicePixelRatio,visualW:visualViewport?.width,visualH:visualViewport?.height,screenW:screen.width,screenH:screen.height});
let click=null,lastInput=0,longN=0,longTotal=0,longMax=0,frameN=0,frames=[],framePending=false,remaining=0;
function sampleFrames(){remaining=8;if(framePending)return;framePending=true;let prev=0;const tick=t=>{if(prev){frames.push(t-prev);frameN++;if(frames.length>512)frames.shift()}prev=t;if(--remaining>0)requestAnimationFrame(tick);else framePending=false};requestAnimationFrame(tick)}
document.addEventListener('keydown',e=>{if(e.isTrusted&&['ArrowUp','ArrowDown','ArrowLeft','ArrowRight','Enter',' '].includes(e.key)){lastInput=performance.now();sampleFrames()}},true);
nav.addEventListener('click',e=>{const b=e.target.closest('button');if(!b)return;click={at:performance.now(),from:active(),to:[...nav.querySelectorAll('button')].indexOf(b),input:lastInput};sampleFrames()},true);
document.addEventListener('focusin',()=>emit('focus',{nav:index(),active:active()}));
new MutationObserver(()=>{const c=click;click=null;const committed=performance.now(),to=active();requestAnimationFrame(()=>requestAnimationFrame(()=>{const now=performance.now();emit('section',{to,commit_ms:c&&c.to===to?+(committed-c.at).toFixed(2):null,raf_ms:c&&c.to===to?+(now-c.at).toFixed(2):null,input_raf_ms:c&&c.to===to&&c.input&&c.at-c.input<500?+(now-c.input).toFixed(2):null})}))}).observe(heading,{childList:true,characterData:true,subtree:true});
try{new PerformanceObserver(l=>{for(const e of l.getEntries()){longN++;longTotal+=e.duration;longMax=Math.max(longMax,e.duration)}}).observe({entryTypes:['longtask']})}catch{}
const q=(a,p)=>a.length?+a[Math.ceil(a.length*p)-1].toFixed(2):null;
setInterval(()=>{const a=frames.sort((x,y)=>x-y);emit('periodic',{longN,longTotal:+longTotal.toFixed(1),longMax:+longMax.toFixed(1),frameN,raf_p95:q(a,.95),raf_p99:q(a,.99),heap:performance.memory?.usedJSHeapSize??null,nodes:document.getElementsByTagName('*').length,video:[...document.querySelectorAll('video')].filter(v=>v.videoWidth>0).map(v=>{const q=v.getVideoPlaybackQuality?.();return {w:v.videoWidth,h:v.videoHeight,paused:v.paused,time:Math.round(v.currentTime),total:q?.totalVideoFrames??null,dropped:q?.droppedVideoFrames??null}}),iframe:!!modal.querySelector('iframe')});longN=longTotal=longMax=frameN=0;frames=[]},10000);

let imageCount=0,imageDuration=0,imageMax=0,bytesKnown=0,bytesTotal=0;
try{new PerformanceObserver(l=>{for(const e of l.getEntries()){if(e.initiatorType!=='img')continue;imageCount++;imageDuration+=e.duration;imageMax=Math.max(imageMax,e.duration);if(e.transferSize>0){bytesKnown++;bytesTotal+=e.transferSize}}}).observe({entryTypes:['resource']})}catch{}
setInterval(()=>{
 // Bounded idle-only sample; do not force layout during an active key/section transition.
 if(document.hidden||modal.open||performance.now()-lastInput<1500||click)return;
 const imgs=[...document.querySelectorAll('#content .poster img')].slice(0,32),dpr=devicePixelRatio,rows=[];
 for(const im of imgs){if(!im.naturalWidth||!im.naturalHeight)continue;const r=im.getBoundingClientRect();if(r.bottom<=0||r.top>=innerHeight||r.right<=0||r.left>=innerWidth||!r.width||!r.height)continue;const targetW=Math.ceil(r.width*dpr),targetH=Math.ceil(r.height*dpr);rows.push({sourcePixels:im.naturalWidth*im.naturalHeight,displayPixels:targetW*targetH,ratio:+(im.naturalWidth*im.naturalHeight/(targetW*targetH)).toFixed(2)})}
 emit('images',{sampled:rows.length,sourcePixels:rows.reduce((n,x)=>n+x.sourcePixels,0),displayPixels:rows.reduce((n,x)=>n+x.displayPixels,0),over2x:rows.filter(x=>x.ratio>2).length,requests:imageCount,requestDurationMs:+imageDuration.toFixed(1),requestMaxMs:+imageMax.toFixed(1),positiveTransferCount:bytesKnown,positiveTransferBytes:bytesTotal});
 imageCount=imageDuration=imageMax=bytesKnown=bytesTotal=0
},30000);
window.addEventListener('resize',viewport);viewport();emit('ready',{nav:index(),active:active()})})()
