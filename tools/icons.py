import re,os
N={'i_apps':'layout-grid','i_library':'zap','i_link':'link','i_menu':'settings','i_power':'power','i_restart':'rotate-cw','i_test':'play','i_remove':'trash-2','i_add':'plus','i_close':'x','i_history':'history','i_day':'sun','i_night':'moon','i_auto':'sun-moon','i_lang':'languages','i_find':'search','i_help':'circle-help','i_heart':'heart','i_copy':'copy','i_paste':'clipboard-paste','i_setup':'wrench','i_bug':'bug','i_next':'chevron-right','i_back':'arrow-left','i_lock':'lock','i_drag':'grip-vertical','i_info':'info','i_update':'refresh-cw','i_auto_update':'cloud-download','i_save':'hard-drive-download','i_load':'hard-drive-upload','i_warn':'triangle-alert','i_check':'check','i_buzz':'vibrate','i_paper':'file-text','i_key':'pointer','i_do_torch':'flashlight','i_do_play':'play','i_do_next':'skip-forward','i_do_previous':'skip-back','i_do_ring':'bell','i_do_ring_vibrate':'bell-ring','i_do_ringer':'bell-dot','i_do_silent':'bell-off','i_do_vibrate':'vibrate','i_do_dnd':'circle-minus','i_do_volume':'volume-2','i_do_unlocked':'lock-open'}
def f(v): return ('%.3f'%float(v)).rstrip('0').rstrip('.')
def convert(svg):
    out=[]
    for tag,attrs in re.findall(r'<(path|circle|rect|line|polyline|polygon|ellipse)\b([^>]*)/?>',svg):
        a=dict(re.findall(r'([\w-]+)="([^"]*)"',attrs)); g=lambda k,d=0: float(a.get(k,d))
        if tag=='path': d=a['d']
        elif tag in('circle','ellipse'):
            cx,cy=g('cx'),g('cy'); rx=g('r') or g('rx'); ry=g('r') or g('ry'); d='M%s,%sa%s,%s 0 1,0 %s,0a%s,%s 0 1,0 %s,0'%tuple(map(f,(cx-rx,cy,rx,ry,2*rx,rx,ry,-2*rx)))
        elif tag=='rect':
            x,y,w,h=g('x'),g('y'),g('width'),g('height'); r=g('rx') or g('ry'); d='M%s,%sh%sa%s,%s 0 0 1 %s,%sv%sa%s,%s 0 0 1 %s,%sh%sa%s,%s 0 0 1 %s,%sv%sa%s,%s 0 0 1 %s,%sz'%tuple(map(f,(x+r,y,w-2*r,r,r,r,r,h-2*r,r,r,-r,r,-(w-2*r),r,r,-r,-r,-(h-2*r),r,r,r,-r)))
        elif tag=='line': d='M%s,%sL%s,%s'%tuple(map(f,(g('x1'),g('y1'),g('x2'),g('y2'))))
        else:
            p=re.split(r'[\s,]+',a['points'].strip()); d='M'+' L'.join(p[i]+','+p[i+1] for i in range(0,len(p),2))+('z' if tag=='polygon' else '')
        out.append('<path android:pathData="%s" android:strokeColor="#ff000000" android:strokeWidth="2" android:strokeLineCap="round" android:strokeLineJoin="round"/>'%d)
    return '<vector xmlns:android="http://schemas.android.com/apk/res/android" android:width="24dp" android:height="24dp" android:viewportWidth="24" android:viewportHeight="24">'+''.join(out)+'</vector>'
def all_icons(src):
    a={k:convert(open(os.path.join(src,v+'.svg')).read()) for k,v in N.items()}
    # the island is ours: a bar with the camera in it
    head=a['i_check'][:a['i_check'].index('<path')]
    bar='<path android:pathData="M7,7h10a5,5 0 0 1 0,10h-10a5,5 0 0 1 0,-10z" android:strokeColor="#ff000000" android:strokeWidth="2" android:strokeLineJoin="round"/>'
    a['i_island']=head+bar+'<path android:fillColor="#ff000000" android:pathData="M12,10.2a1.8,1.8 0 1 0 0.01,0z"/></vector>'
    # in the status bar the phone wants it white, small and full
    a['ic_island']=head+'<path android:fillColor="#ffffffff" android:fillType="evenOdd" android:pathData="M7.5,7h9a5,5 0 0 1 0,10h-9a5,5 0 0 1 0,-10zM12,10a2,2 0 1 0 0.01,0z"/></vector>'
    return a
