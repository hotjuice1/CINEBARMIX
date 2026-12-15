import fs from 'node:fs'
import {spawn} from 'node:child_process'
import {once} from 'node:events'
const chrome=spawn('google-chrome',['--headless','--disable-background-networking','--host-resolver-rules=MAP * ~NOTFOUND','--remote-debugging-pipe','--user-data-dir='+process.env.RUNNER_TEMP+'/chrome','--window-size=1920,1080','--no-first-run','about:blank'],{stdio:['ignore','ignore','inherit','pipe','pipe']})
let id=0,buf='',sessionId
const pending=new Map()
chrome.stdio[4].setEncoding('utf8').on('data',data=>{
 buf+=data
 let i
 while((i=buf.indexOf('\0'))>=0){
 const m=JSON.parse(buf.slice(0,i));buf=buf.slice(i+1)
 if(m.id){pending.get(m.id)?.(m);pending.delete(m.id)}
 }
})
function call(method,params={}){return new Promise(resolve=>{pending.set(++id,resolve);chrome.stdio[3].write(JSON.stringify({id,method,params,sessionId})+'\0')}).then(m=>{if(m.error||m.result.exceptionDetails)throw Error(JSON.stringify(m).slice(-600));return m.result})}
const ev=async expression=>(await call('Runtime.evaluate',{expression,returnByValue:true})).result.value
const wait=ms=>new Promise(r=>setTimeout(r,ms))
try{
const target=await call('Target.createTarget',{url:'about:blank'})
sessionId=(await call('Target.attachToTarget',{...target,flatten:true})).sessionId
await call('Emulation.setDeviceMetricsOverride',{width:1920,height:1080,deviceScaleFactor:1,mobile:false})
await call('Network.enable')
await call('Network.setBlockedURLs',{urls:['http://*','https://*','ws://*','wss://*']})
await call('Page.navigate',{url:'file://'+process.cwd()+'/approved.html?tv=1'})
await wait(1500)
async function shot(name){
 await wait(600)
 const r=await call('Page.captureScreenshot',{format:'png'})
 fs.writeFileSync('shots/'+name+'.png',Buffer.from(r.data,'base64'))
 const info=await ev(`[...document.querySelectorAll('aside,.logo,nav button,nav svg,#navLens,main,header,.search-glass,.hero,.hero *, .section,.section *, .grid, .tile:first-child,.tile:first-child *,dialog[open],dialog[open] *')].filter(a=>a.offsetWidth&&a.getBoundingClientRect().top<1400).slice(0,120).map(a=>{let r=a.getBoundingClientRect(),s=getComputedStyle(a);return [a.tagName+'.'+a.className+'#'+a.id,...[r.x,r.y,r.width,r.height].map(Math.round),s.fontSize,s.fontWeight,s.borderRadius,s.color,s.backgroundColor,a.innerText.slice(0,22),s.backgroundImage.slice(0,350),s.boxShadow,s.border,s.padding]})`)
 fs.writeFileSync('shots/'+name+'.json',JSON.stringify(info))
}
await shot('original')
const names=fs.readdirSync('art')
const art=k=>{let n=names.find(v=>v.startsWith(k));return 'data:image/'+(n.endsWith('.png')?'png':'jpeg')+';base64,'+fs.readFileSync('art/'+n).toString('base64')}
const data=[['Большой Бак',2008,'Анимация','Big.B','500px-B','4K*','Лесные хулиганы обижают бабочек. Обычно миролюбивый кролик Бак решает проучить обидчиков.'],['Слёзы стали',2012,'Фантастика','Blendert','500px-T','1280×534','В Амстердаме будущего учёные и военные пытаются воссоздать разговор двух влюблённых, чтобы остановить войну с роботами.'],['Мечта слонов',2006,'Анимация','Eleph','500px-E','1024×576','Пруг ведёт Эмо по лабиринтам гигантской машины.']].map(([name,year,genre,b,p,quality,desc],i)=>({id:i?'open'+i:'bunny',name,year,genre,type:'Фильмы',available:true,backdrop:art(b),poster:art(p),quality,desc,color:'#333',symbol:'▶'}))
await ev('films.splice(0,films.length,...'+JSON.stringify(data)+');render();document.querySelector("nav button").focus();true')
await shot('home')
await ev('document.querySelector(".poster").focus({preventScroll:true});true')
await shot('card')
await ev('document.querySelector("#heroInfo").click();true')
await shot('details')
await ev('document.querySelector("#close").click();document.querySelectorAll("nav button")[1].click();true')
await shot('search')
}finally{chrome.kill()}
