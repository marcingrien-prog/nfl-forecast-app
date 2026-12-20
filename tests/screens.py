import re, subprocess as sp, time, xml.etree.ElementTree as ET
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
nodes=capture('list')
if tap(nodes,lambda n:n['class']=='android.widget.LinearLayout' and n['content-desc']=='' and int(re.findall(r'\d+',n['bounds'])[3])-int(re.findall(r'\d+',n['bounds'])[1])>160):
    details=capture('game')
    if tap(details,lambda n:n['content-desc'].startswith('Rozwiń ')):
        capture('roster')
    adb('shell','input','keyevent','4')
    time.sleep(1)
if tap(nodes,lambda n:n['content-desc'] in ['Informacje','Info']):
    capture('info')

