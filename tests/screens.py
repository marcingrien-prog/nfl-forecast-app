import sys, re, subprocess as sp, time, xml.etree.ElementTree as ET
def adb(*args):
    return sp.check_output(['adb',*map(str,args)])
def capture(name):
    time.sleep(1)
    adb('shell','uiautomator','dump','/sdcard/views.xml')
    tree=ET.fromstring(adb('exec-out','cat','/sdcard/views.xml'))
    nodes=[n.attrib for n in tree.iter('node') if n.get('package')=='pl.nflforecastlab']
    if not nodes:
        print(adb('logcat','-d','AndroidRuntime:E','*:S').decode()[-1600:])
        raise RuntimeError('No app in foreground')
    print(name,[n['text'] for n in nodes if n['text']][:15])
    with open('screen-'+name+'.png','wb') as f:f.write(adb('exec-out','screencap','-p'))
    return nodes
def tap(nodes,match):
    for n in nodes:
        if n['clickable']=='true' and match(n):
            x,y,r,b=map(int,re.findall(r'\d+',n['bounds']))
            adb('shell','input','tap',(x+r)//2,(y+b)//2)
            return True
    return False
def swipe():
    adb('shell','input','swipe','355','1260','355','540','650')
def findgame(nodes,team):
    for n in nodes:
        if n['text'].upper()==team:
            x,y,r,b=map(int,re.findall(r'\d+',n['bounds']))
            adb('shell','input','tap',(x+r)//2,(y+b)//2)
            return True
    return False
if '--offline' in sys.argv:
    nodes=capture('calendar')
    visible=[n['text'] for n in nodes if n['text']]
    assert any('czekamy na prognozy' in t for t in visible), 'expected schedule without forecasts'
    assert any(re.fullmatch(r'\d\d:\d\d',t) for t in visible), 'expected kickoff'
    assert not any('TYP' in t or '%' in t for t in visible), 'calendar must not invent picks'
    assert any('KOLEJKA' in t for t in visible), 'missing round'
    if any('16. KOLEJKA' in t for t in visible):
        assert {'TEXANS','EAGLES','02:15'} <= set(visible), 'check Warsaw date conversion'
    sys.exit(0)

nodes=capture('reconnect')
assert tap(nodes,lambda n:n['content-desc']=='Odśwież prognozy i wyniki'), 'missing refresh'
for attempt in range(12):
    time.sleep(3)
    nodes=capture('list')
    if any('Prognozy ·' in n['text'] and 'Ostatnia kontrola składów ·' in n['text'] for n in nodes):
        break
    if attempt in (3,7):
        tap(nodes,lambda n:n['content-desc']=='Odśwież prognozy i wyniki')
else:
    raise RuntimeError('missing forecast after reconnect')
assert any('%' in n['text'] for n in nodes), 'missing live probabilities'
assert not any('czekamy na prognozy' in n['text'] for n in nodes), 'calendar did not give way to forecast'
for label,name in [('Wyniki','results'),('Skuteczność','performance'),('Informacje','info'),('Mecze','schedule')]:
    assert tap(nodes,lambda n:n['content-desc']==label),label
    nodes=capture(name)
    if name=='info':
        assert tap(nodes,lambda n:'Korekta punktowa' in n['text'] and 'Wyłączona' in n['text']), 'expected opt-in'
        nodes=capture('confirm96')
        assert tap(nodes,lambda n:n['text'].casefold()=='włącz test'), 'enable comparison'
        time.sleep(6)
        nodes=capture('enabled96')
        assert any('Korekta punktowa' in n['text'] and 'Włączona' in n['text'] for n in nodes), 'missing active mode'
    if name=='performance':
        if any(n['text']=='Ostatni typ' for n in nodes):
            for source,screen,description in [('Ostatni typ','last','Ostatni zapis'),('Pierwszy typ','first','Pierwszy zapis'),('Baza','base','Model bazowy')]:
                assert tap(nodes,lambda n:n['text']==source),source
                nodes=capture(screen)
                assert any(description in n['text'] for n in nodes),description
        seen=set()
        for step in range(4):
            seen.update(n['text'] for n in nodes)
            if {'✓ Trafiony', '✕ Nietrafiony'} <= seen:
                break
            swipe()
            nodes=capture('outcomes'+str(step))
        assert {'✓ Trafiony', '✕ Nietrafiony'} <= seen, 'expected settled picks'
for i in range(5):
    if any(findgame(nodes,n['text'].upper()) for n in nodes if re.fullmatch(r'\d{2}:\d{2}',n['text'])):break
    swipe()
    nodes=capture('next'+str(i))
else:
    raise RuntimeError('No test match')
time.sleep(1)
details=capture('game')
swipe()
capture('stats')
swipe()
capture('votes')
swipe()
capture('footer')
adb('shell','input','keyevent','4')
time.sleep(1)
adb('shell','wm','size','640x1440')
time.sleep(1)
adb('shell','input','swipe','320','410','320','1230','300')
capture('small')
