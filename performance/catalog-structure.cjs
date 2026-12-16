'use strict';
const assert=require('node:assert/strict'),{execFileSync}=require('node:child_process'),path=require('node:path');
const root=path.resolve(__dirname,'..'),refs=process.argv.slice(2);
if(refs.length!==2)throw Error('Usage: node performance/catalog-structure.cjs BASE CANDIDATE');
const sizes=[100,500,1000,2000,5000],prelude="\nclass E{constructor(tag){this.tag=tag;this.children=[];this.dataset={};this.style={setProperty(){}};this.classList={contains(){return false}}}append(...els){this.children.push(...els)}setAttribute(){}addEventListener(){}set innerHTML(s){this.children=[...s.matchAll(/<([a-z]+)(?:\\s|>)/gi)].map(m=>new E(m[1]))}}\nconst c=new E('root'),document={createElement:t=>new E(t),body:{classList:{contains:()=>false}}},page='Поиск',q='',isPackagedTv=()=>true,tvMode=true,cardContentObserver={observe(){},unobserve(){}},artworkFor=()=>({}),mountCardArtwork=()=>{},updateCardFavorite=()=>{},artworkObserver=null;\n",suffix="\nsection('Fixture',Array.from({length:size},(_,i)=>({id:'f'+i,name:'Fixture '+i,year:2020,available:false,color:'#444',symbol:'x'})));\nconst grid=c.children.at(-1),count=e=>1+e.children.reduce((n,x)=>n+count(x),0);const snapshot=()=>({nodes:count(c)-1,posters:grid.children.length,hydrated:grid.children.filter(t=>t.children.length===2).length});\nconst initial=snapshot(),last=grid.children.at(-1).children[0];if(last._hydrateCard){const fn=last._hydrateCard;delete last._hydrateCard;fn()}return {size,initial,tail:snapshot()};";
function run(ref){
const h=execFileSync('git',['show',ref+':web-prototype/index.html'],{cwd:root,encoding:'utf8',maxBuffer:2*1024*1024});
const a=h.indexOf("function section(title,list,filters=false)"),b=h.indexOf("c.append(grid)}",a)+"c.append(grid)}".length;
assert.ok(a>=0&&b>a);const test=new Function('size',prelude+h.slice(a,b)+suffix);
return {ref,rows:sizes.map(test)};
}
const [before,after]=refs.map(run);
for(let i=0;i<sizes.length;i++){assert.equal(before.rows[i].initial.posters,sizes[i]);assert.equal(after.rows[i].initial.posters,sizes[i]);assert.equal(before.rows[i].initial.hydrated,sizes[i]);assert.equal(after.rows[i].initial.hydrated,24);assert.equal(after.rows[i].tail.hydrated,25);assert.equal(after.rows[i].tail.nodes-after.rows[i].initial.nodes,8);}
console.log(JSON.stringify({scope:'mock DOM structural counts before IntersectionObserver delivery; no browser timing or RAM claims',before,after},null,2));
