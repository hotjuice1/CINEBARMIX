'use strict';
const fs=require('node:fs'),path=require('node:path'),assert=require('node:assert/strict');
const {execFileSync}=require('node:child_process');

function test(html){
 const src=html.split('\n').filter(l=>l.startsWith('let navRenderGeneration=')||l.startsWith('function syncNav()')).join('\n');
 if(!src.includes('function syncNav()'))throw Error('syncNav not found');
 const run=new Function(src+`
let page='Главная',genreFilter='',renders=0,focused=null;const pages=[['','Главная'],['','Фильмы'],['','Настройки'],['','Поиск']];const queue=[],buttons=[],search={value:''},nav={querySelector:()=>buttons[0],querySelectorAll:()=>buttons,append:b=>buttons.push(b)};
const $=id=>id==='nav'?nav:id==='search'?search:{};const document={createElement:()=>({dataset:{},attrs:{},classList:{add(){},toggle(){}},setAttribute(k,v){this.attrs[k]=v},getAttribute(k){return this.attrs[k]},hasAttribute(k){return k in this.attrs},removeAttribute(k){delete this.attrs[k]}})};
let channelPanel=false,channelMode='browse',channelScope='',channelQuery='';const channelReset=()=>{};
const noteUiInput=()=>{},menuIcon=()=>'',advancedCount=()=>0,resetFilters=()=>{},isPackagedTv=()=>true,focusControl=b=>{focused=b},placeNavLens=()=>{},requestAnimationFrame=cb=>queue.push(cb),render=()=>{renders++},uiAnimate=()=>{};
syncNav();const select=label=>buttons.find(b=>b.dataset.focusKey==='nav:'+label).onclick();const flush=()=>{while(queue.length){const frame=queue.splice(0);for(const cb of frame)cb()}};
select('Фильмы');select('Настройки');select('Фильмы');flush();const burst=renders;renders=0;select('Поиск');flush();const single=renders;renders=0;select('Поиск');flush();const same=renders;return {burst,single,same,finalPage:page,searchFocus:focused===search};
`);return run();
}

const root=path.resolve(__dirname,'../..');
const base=process.argv[2]||'9bac091eacf89cf28109249ba6adea1e7ffa053a';
const beforeHTML=execFileSync('git',['show',base+':web-prototype/index.html'],{cwd:root,encoding:'utf8',maxBuffer:2*1024*1024});
const afterHTML=fs.readFileSync(path.join(__dirname,'../index.html'),'utf8');
const before=test(beforeHTML),after=test(afterHTML);
assert.deepEqual(before,{burst:2,single:1,same:0,finalPage:'Поиск',searchFocus:true});
assert.deepEqual(after,{burst:1,single:1,same:0,finalPage:'Поиск',searchFocus:true});
// Design changes are reviewed separately; this test asserts scheduler behavior only.
console.log(JSON.stringify({base,before,after,headIdentical:beforeHTML.split('</head>')[0]===afterHTML.split('</head>')[0],scope:'mocked RAF and render counts; not browser timing'},null,2));
