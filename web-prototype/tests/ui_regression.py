"""Deterministic CINEBARMIX UI regression tests (Python Playwright + Chromium).
External posters and RUTUBE frames are mocked; this does not verify video delivery.
The browser loads the exact HTML into an in-memory document. Local storage is simulated
so tests also work in environments where local-file navigation is restricted.
"""
from pathlib import Path
import argparse, sys
from playwright.sync_api import sync_playwright

parser=argparse.ArgumentParser()
parser.add_argument('html', nargs='?', default=str(Path(__file__).resolve().parents[1]/'index.html'))
parser.add_argument('--browser', default=None, help='Chromium executable path (optional)')
parser.add_argument('--size', action='append', help='Viewport WIDTHxHEIGHT, repeatable')
parser.add_argument('--test', action='append', help='Run named scenarios only, repeatable')
args=parser.parse_args()
HTML=Path(args.html).read_text(encoding='utf-8')
SIZES=[tuple(map(int,s.split('x'))) for s in (args.size or ['1280x720','1920x1080','3840x2160','390x844'])]

def check(value, msg):
    if not value: raise AssertionError(msg)

def active(p): return p.evaluate("""() => ({tag:document.activeElement?.tagName,id:document.activeElement?.id,label:document.activeElement?.getAttribute('aria-label'),key:document.activeElement?.dataset.focusKey,grid:[...document.querySelectorAll('.grid')].indexOf(document.activeElement?.closest('.grid')),y:scrollY})""")
def nav(p,label): p.locator('#nav button').filter(has_text=label).first.click()
def press(p,*keys):
    for key in keys: p.keyboard.press(key)
def cards(p): return p.locator('.poster')
def focus(p,loc): loc.focus()
def film_name(p): return p.locator('#details h2').inner_text()
def close(p):
    p.evaluate("window.__closed=false;document.getElementById('modal').addEventListener('close',()=>{window.__closed=true},{once:true})")
    press(p,'Escape');p.wait_for_function("window.__closed && !document.getElementById('modal').open && !document.activeElement.closest('dialog')")
def visible_card(p):
    return p.evaluate("""() => {let e=document.activeElement,g=e.closest('.grid');if(!g)return false;let r=e.getBoundingClientRect(),q=g.getBoundingClientRect();return r.left>=q.left-1&&r.right<=q.right+1&&r.top>=-1&&r.bottom<=innerHeight+1}""")

def startup(p,w,h):
    check(p.title()=='CINEBARMIX','Wrong title');check(p.locator('#nav button').count()==10,'Missing menu item');check(active(p)['label']=='Главная','Initial focus');check(cards(p).count()>0,'Catalog empty');check(p.locator('.hero').count()==1,'Hero missing')

def sidebar(p,w,h):
    if w<=700:
        press(p,'ArrowRight','ArrowRight');check(active(p)['label']=='Фильмы',f'Mobile sidebar {active(p)}');press(p,'ArrowLeft');check(active(p)['label']=='Поиск','Mobile previous menu');press(p,'ArrowUp');check(p.evaluate("document.activeElement.closest('main')!==null"),'Mobile menu cannot enter content')
    else:
        press(p,'ArrowDown','ArrowDown');check(active(p)['label']=='Фильмы',f'Sidebar skipped items {active(p)}');press(p,'ArrowUp','ArrowUp');check(active(p)['label']=='Главная','Sidebar did not return');press(p,'ArrowRight');check(active(p)['id']=='heroPlay',f'Sidebar to hero {active(p)}')

def hero_return(p,w,h):
    p.locator('.grid').last.locator('.poster').first.focus();p.evaluate('window.scrollTo(0,document.documentElement.scrollHeight)');
    for _ in range(12):
        if p.evaluate("!!document.activeElement.closest('.hero')"):break
        press(p,'ArrowUp')
    check(p.evaluate("!!document.activeElement.closest('.hero')"),f'Cannot return to hero: {active(p)}');check(p.evaluate('scrollY')<=1,f'Hero top clipped {active(p)}')

def carousel(p,w,h):
    if w<1000:return 'skip'
    row=p.locator('.grid').first; items=row.locator('.poster');items.first.focus()
    for _ in range(items.count()-1):press(p,'ArrowRight')
    check(active(p)['label']==items.last.get_attribute('aria-label'),f'Horizontal movement failed {active(p)}');check(row.evaluate('(e)=>e.scrollLeft')>0,'Row never scrolled');check(visible_card(p),'Focused last poster clipped')
    for _ in range(items.count()-1):press(p,'ArrowLeft')
    check(active(p)['label']==items.first.get_attribute('aria-label'),'First poster not restored');check(row.evaluate('(e)=>e.scrollLeft')<=1,'First poster scrolled off');press(p,'ArrowLeft');check(active(p)['label']=='Главная',f'Left did not enter active sidebar {active(p)}');press(p,'ArrowRight');check(active(p)['label']==items.first.get_attribute('aria-label'),'Right did not return to same poster')

def modal_row(p,w,h):
    row=p.locator('.grid').first;items=row.locator('.poster');items.first.focus()
    for _ in range(items.count()-1):
        if w>=1000:press(p,'ArrowRight')
        else:break
    if w<1000:items.last.focus()
    before=active(p);x=row.evaluate('(e)=>e.scrollLeft');press(p,'Enter');check(p.locator('#modal').evaluate('(e)=>e.open'),'Modal not opened');check(film_name(p)==before['label'],'Wrong film');close(p);after=active(p)
    check(after['label']==before['label'] and after['grid']==before['grid'],f'Wrong return focus {before} -> {after}');check(abs(row.evaluate('(e)=>e.scrollLeft')-x)<=2,'Horizontal scroll lost after modal');check(visible_card(p),'Returned focus is hidden')

def duplicate(p,w,h):
    items=p.locator('.poster[aria-label="Не может быть!"]');check(items.count()==2,'Fixture: expected repeated film in two shelves');items.last.focus();before=active(p);press(p,'Enter');close(p);check(active(p)['grid']==before['grid'],f'Returned to wrong copy of film {before} -> {active(p)}')

def switch_top(p,w,h):
    nav(p,'Главная');p.locator('.grid').last.locator('.poster').last.focus();p.evaluate('window.scrollTo(0,document.documentElement.scrollHeight)');check(p.evaluate('scrollY')>0,'Fixture: no scroll');nav(p,'Фильмы');check(p.evaluate('scrollY')<=1,f'Page switch retained old scroll {active(p)}');check(active(p)['label']=='Фильмы','Wrong sidebar focus')

def filter_genre(p,w,h):
    nav(p,'Фильмы');n=cards(p).count();p.locator('#genreTrigger').focus();press(p,'Enter');check(p.locator('#genrePanel').is_visible(),'Genre menu not open');check(p.locator('#genrePanel').evaluate("e=>{let r=e.getBoundingClientRect();return r.top>=-1&&r.bottom<=innerHeight+1}"),'Genre menu outside viewport');press(p,'ArrowDown','Enter');check(not p.locator('#genrePanel').is_visible(),'Genre menu remains open');check('Комедии' in p.locator('#genreTrigger').inner_text(),'Genre not selected');check(0<cards(p).count()<n,'Genre did not filter');check(active(p)['id']=='genreTrigger','Filter focus lost');press(p,'Enter','Escape');check(not p.locator('#genrePanel').is_visible(),'Escape failed');check(active(p)['id']=='genreTrigger','Escape moved to wrong page');press(p,'Enter','Home','Enter');check(cards(p).count()==n,'Reset genre failed')

def filter_down(p,w,h):
    nav(p,'Фильмы');p.locator('#genreTrigger').focus();press(p,'ArrowDown');check(p.evaluate("document.activeElement.classList.contains('poster')"),f'Down from closed filter should reach catalog, got {active(p)}');check(not p.locator('#genrePanel').is_visible(),'Closed filter reopened by down')

def search(p,w,h):
    nav(p,'Фильмы');p.locator('#genreTrigger').focus();press(p,'Enter','ArrowDown','Enter');p.locator('#search').fill('Санникова');check(cards(p).count()==1 and 'Санникова' in cards(p).first.get_attribute('aria-label'),'Search incorrectly inherits genre filter');check(active(p)['id']=='search','Search input lost focus');p.locator('#search').fill('неттакогофильма123');check(cards(p).count()==0 and p.locator('.empty').is_visible(),'Empty search invalid');p.locator('#search').fill('');check(cards(p).count()>0,'Clear search failed')

def favorite(p,w,h):
    p.locator('#heroFav').click();nav(p,'Избранное');check(cards(p).count()==1,'Favorite not added');cards(p).first.focus();press(p,'Enter');p.locator('#details button').filter(has_text='В избранном').click();close(p);check(cards(p).count()==0,'Favorite removal did not refresh list');check(active(p)['tag']=='BUTTON',f'Focus lost after removed card: {active(p)}');check(p.evaluate("!document.activeElement.closest('dialog')"),'Focus trapped in closed dialog')

def history_rutube(p,w,h):
    nav(p,'RUTUBE');cards(p).first.focus();name=active(p)['label'];press(p,'Enter');p.locator('#details button.primary').click();check(p.locator('#rutubePanel').is_visible(),'RUTUBE panel not visible');check(p.locator('#embedSlot iframe').count()==1,'Embed missing');check(p.locator('#embedSlot iframe').get_attribute('src').startswith('https://rutube.ru/play/embed/'),'Wrong embed URL');close(p);check(p.locator('#embedSlot iframe').count()==0,'Embed left running');nav(p,'История');check(cards(p).count()==1 and cards(p).first.get_attribute('aria-label')==name,'History not updated');nav(p,'Настройки');p.locator('#clear').click();nav(p,'История');check(cards(p).count()==0,'Clear history failed')

def only4k(p,w,h):
    nav(p,'Настройки');p.locator('[id="4k"]').check();nav(p,'Фильмы');check(cards(p).count()==1,'4K catalog contains unverified source');nav(p,'Главная');check(p.locator('.hero h1').inner_text()==cards(p).first.get_attribute('aria-label'),'4K hero advertises blocked source');p.locator('#heroInfo').click();check(not p.locator('#details button.primary').is_disabled(),'4K hero source blocked');close(p)

def banner(p,w,h):
    p.locator('.dots button').nth(1).focus();press(p,'Enter');check(active(p)['label']=='Баннер 2','Banner switch lost focus');check('selected' in p.locator('.dots button').nth(1).get_attribute('class'),'Wrong banner selected')

def unavailable(p,w,h):
    nav(p,'Фильмы');p.locator('.poster[aria-label="Мечта слонов"]').focus();press(p,'Enter');check(p.locator('#details button.primary').is_disabled(),'Unavailable film is playable');check(active(p)['tag']=='BUTTON' and p.evaluate('!document.activeElement.disabled'),'Focus on unavailable action');close(p)

def back(p,w,h):
    nav(p,'Фильмы');cards(p).last.focus();press(p,'Escape');check(p.locator('.hero').count()==1,'Back did not return home');check(p.evaluate('scrollY')<=1,'Back did not reset scroll');check(active(p)['label']=='Главная','Back lost menu focus')

def primary_focus(p,w,h):
    p.locator('#heroPlay').focus();p.wait_for_timeout(200);style=p.locator('#heroPlay').evaluate("e=>({bg:getComputedStyle(e).backgroundImage,outline:getComputedStyle(e).outlineStyle,offset:getComputedStyle(e).outlineOffset})");check('gradient' in style['bg'] and style['outline']=='none',f'Primary action loses glass design on focus: {style}')

TESTS=[startup,sidebar,hero_return,carousel,modal_row,duplicate,switch_top,filter_genre,filter_down,search,favorite,history_rutube,only4k,banner,unavailable,back,primary_focus]
MOCK_SVG='<svg xmlns="http://www.w3.org/2000/svg" width="300" height="450"><rect width="300" height="450" fill="#405057"/></svg>'

def mock(route):
    if route.request.resource_type=='image':route.fulfill(status=200,content_type='image/svg+xml',body=MOCK_SVG)
    elif route.request.resource_type=='document':route.fulfill(status=200,content_type='text/html',body='<html><body>RUTUBE test frame</body></html>')
    else:route.abort()

with sync_playwright() as pw:
    kw={'headless':True,'args':['--no-sandbox','--disable-dev-shm-usage']}
    if args.browser:kw['executable_path']=args.browser
    browser=pw.chromium.launch(**kw);passed=failed=skipped=0
    for w,h in SIZES:
        ctx=browser.new_context(viewport={'width':w,'height':h});ctx.route('https://**/*',mock)
        for test in TESTS:
            if args.test and test.__name__ not in args.test:continue
            p=ctx.new_page();p.set_default_timeout(2000);errs=[];p.on('pageerror',lambda e:errs.append(str(e)))
            try:
                p.evaluate("""() => {const store=new Map();Object.defineProperty(window,'localStorage',{configurable:true,value:{getItem:k=>store.has(k)?store.get(k):null,setItem:(k,v)=>store.set(k,String(v)),removeItem:k=>store.delete(k),clear:()=>store.clear()}})}""")
                p.set_content(HTML,wait_until='domcontentloaded');result=test(p,w,h);check(not errs,'JS errors: '+str(errs))
                if result=='skip':skipped+=1;print(f'SKIP {w}x{h} {test.__name__}',flush=True)
                else:passed+=1;print(f'PASS {w}x{h} {test.__name__}',flush=True)
            except Exception as e:
                failed+=1;print(f'FAIL {w}x{h} {test.__name__}: {str(e).splitlines()[0]}',flush=True)
            finally:p.close()
        ctx.close()
    browser.close();print(f'TOTAL passed={passed} failed={failed} skipped={skipped}',flush=True)
    sys.exit(bool(failed))
