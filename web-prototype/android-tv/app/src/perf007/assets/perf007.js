function(nonce){
 if(window.__cinePerf007Installed)return;window.__cinePerf007Installed=true;
 const modal=document.getElementById('modal'),nativeOpen=openFilm;
 let port=null,enabled=false,low=false,wantLow=false,nextId=0,pending=null,opening=false,timer=0;
 const metrics=()=>({cssW:innerWidth,cssH:innerHeight,dpr:devicePixelRatio,visualW:visualViewport?.width,visualH:visualViewport?.height,visualScale:visualViewport?.scale,screenW:screen.width,screenH:screen.height,modal:modal.open,video:[...document.querySelectorAll('video')].map(v=>({id:v.id,w:v.videoWidth,h:v.videoHeight,paused:v.paused}))});
 const send=obj=>{try{port?.postMessage(JSON.stringify(obj))}catch{}};
 const report=()=>send({kind:'metrics',metrics:metrics()});
 function request(mode){wantLow=mode==='ui';if(pending){clearTimeout(pending.timer);pending.resolve(false);pending=null}return new Promise(resolve=>{const id=++nextId;pending={id,resolve,timer:setTimeout(()=>{if(pending?.id!==id)return;pending=null;wantLow=false;send({kind:'mode',mode:'full',id:++nextId});console.warn('CinePerf007 layout timeout; playback request cancelled');resolve(false)},2500)};send({kind:'mode',mode,id})})}
 async function returnUi(){if(enabled&&!modal.open&&!opening){await request('ui');report()}}
 function onMessage(event){let m;try{m=JSON.parse(event.data)}catch{return}if(m.kind==='config'){enabled=!!m.enabled;if(enabled&&!modal.open)returnUi();else report()}else if(m.kind==='ack'){low=!!m.low;if(pending?.id===m.id){const p=pending;pending=null;clearTimeout(p.timer);p.resolve(!!m.ok)}report()}}
 function attach(event){if(event.data!==nonce||event.ports?.length!==1)return;window.removeEventListener('message',attach);port=event.ports[0];port.onmessage=onMessage;port.start?.();send({kind:'ready',metrics:metrics()})}
 window.addEventListener('message',attach);
 openFilm=function(...args){
   if(!enabled||(!low&&!wantLow&&!pending))return nativeOpen.apply(this,args);
   if(opening||modal.open)return;opening=true;clearTimeout(timer);const key=focusKey(document.activeElement),ctx=this;
   request('full').then(async ok=>{if(!ok)return;await new Promise(r=>requestAnimationFrame(()=>requestAnimationFrame(r)));const target=findControl(key);if(target)focusControl(target);if(!modal.open)nativeOpen.apply(ctx,args)}).finally(()=>{opening=false;if(!modal.open&&enabled){clearTimeout(timer);timer=setTimeout(returnUi,500)}});
 };
 new MutationObserver(()=>{clearTimeout(timer);if(modal.open){if(low||wantLow)request('full');report()}else if(enabled&&!opening)timer=setTimeout(returnUi,500)}).observe(modal,{attributes:true,attributeFilter:['open','class']});
 window.addEventListener('resize',()=>{clearTimeout(window.__cinePerf007ResizeTimer);window.__cinePerf007ResizeTimer=setTimeout(report,200)});
 for(const v of document.querySelectorAll('video'))v.addEventListener('loadedmetadata',report);
}
