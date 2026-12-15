/* CINEBARMIX 0.5 — original outline SVG icons, no external dependencies. */
(()=>{
const icons={
'Главная':'<path d="m3 10 9-7 9 7v10H3z M9 20v-7h6v7"/>',
'Поиск':'<circle cx="10.5" cy="10.5" r="6.5"/><path d="m16 16 5 5"/>',
'Фильмы':'<rect x="3" y="4" width="18" height="16" rx="3"/><path d="M7 4v16M17 4v16M3 9h4M3 15h4M17 9h4M17 15h4"/>',
'Сериалы':'<rect x="3" y="5" width="18" height="14" rx="3"/><path d="M7 9h10M7 12h10M7 15h6"/>',
'Новинки':'<path d="M12 2c1 6 4 9 10 10-6 1-9 4-10 10C11 16 8 13 2 12 8 11 11 8 12 2Z"/>',
'Популярное':'<path d="M12 22c-5 0-8-3-8-7 0-4 3-6 5-9 0 3 1 4 2 4 2-2 3-5 2-8 5 4 7 8 7 13 0 4-3 7-8 7Z"/>',
'RUTUBE':'<path d="M5 4a1 1 0 0 1 1.5-.9l14 8a1 1 0 0 1 0 1.8l-14 8A1 1 0 0 1 5 20Z"/>',
'Избранное':'<path d="M12 21 4.5 13.5C-2 6.5 7 1 12 7c5-6 14-.5 7.5 6.5Z"/>',
'История':'<circle cx="12" cy="12" r="9"/><path d="M12 6v6l4 2"/>',
'Настройки':'<circle cx="12" cy="12" r="3"/><path d="M12 2v3M12 19v3M2 12h3M19 12h3M5 5l2 2M17 17l2 2M5 19l2-2M17 7l2-2"/><circle cx="12" cy="12" r="7"/>'};
const style=document.createElement('style');style.textContent=`
aside .foot{display:none!important}
nav{gap:7px;padding:7px;overflow:auto;scrollbar-width:none}
nav::-webkit-scrollbar{display:none}
nav button{position:relative;box-sizing:border-box;min-width:0;gap:12px;padding:10px 12px;border:1px solid transparent;border-radius:20px;outline:none!important;box-shadow:none;background:transparent;font-weight:600;transition:background .16s,box-shadow .16s,border-color .16s}
nav button span{display:flex;align-items:center;justify-content:center;flex:0 0 1.45em;width:1.45em;color:#f6e8d1}
nav svg{display:block;width:100%;height:auto;overflow:visible}
nav button.active{background:radial-gradient(ellipse at 12% 105%,#d99a4866,transparent 72%),linear-gradient(155deg,#d9a85d44,#b17a3022 60%,#ffffff0d);border-color:#e8bc78a6;box-shadow:inset 0 1px 2px #fff3,inset 0 -2px 9px #e9a54944,0 3px 14px #bd802b25}
nav button:focus,nav button:focus-visible,body.remote nav button:focus{outline:none!important;border-color:#f6e6c6c9;background:linear-gradient(145deg,#ffffff24,#ffffff0c 55%,#c2a37122);box-shadow:inset 0 1px 2px #fff5,inset 0 -1px 6px #fff2,0 0 10px #e7cda32b;transform:none}
nav button.active:focus{border-color:#ffdd9e;background:radial-gradient(ellipse at 14% 105%,#e8ad6577,transparent 75%),linear-gradient(155deg,#d9a85d55,#b17a3033 60%,#fff1);box-shadow:inset 0 1px 2px #fff5,inset 0 -2px 9px #e9a54955,0 0 12px #e9a54938}
.poster:focus,.poster:focus-visible,body.remote button.poster:focus{outline:none!important;box-shadow:0 0 0 2px #f7ddb3,0 0 14px #e6b66e55,0 12px 24px #000b}
@media(min-width:701px){aside{padding:clamp(10px,1vw,22px)}nav button{font-size:clamp(15px,1.12vw,28px);min-height:clamp(40px,6.1vh,88px)}}
@media(max-width:700px){nav{padding:3px;gap:3px}nav button{padding:8px;gap:0}nav button span{width:24px;flex-basis:24px}}
`;document.head.append(style);
const nav=document.getElementById('nav');if(!nav)return;
function decorate(){for(const b of nav.querySelectorAll('button')){const name=b.getAttribute('aria-label'),span=b.querySelector('span');if(!span||!icons[name]||span.querySelector('svg'))continue;span.innerHTML='<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.7" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true">'+icons[name]+'</svg>';span.setAttribute('aria-hidden','true');}}
document.querySelector('aside .foot')?.remove();decorate();new MutationObserver(decorate).observe(nav,{childList:true});
})();
