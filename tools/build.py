import re,glob,os,shutil,subprocess,json,html
S=os.environ['SNAPKEY_WORK'].rstrip('/')+'/'; W=S+'w3/'; B=W+'out/'
PK='io/github/damienllado/snapkeymapper/'; L='Lio/github/damienllado/snapkeymapper/'
def sh(*a,**k):
    r=subprocess.run(a,capture_output=True,text=True,**k); o='\n'.join(l for l in (r.stdout+r.stderr).splitlines() if 'Picked up' not in l)
    if r.returncode: raise SystemExit(' '.join(a)[:200]+'\n'+o[-3000:])
    return o
shutil.rmtree(B,ignore_errors=True); shutil.copytree(S+'full/dec',B+'apk'); shutil.rmtree(B+'apk/unknown',ignore_errors=True); A=B+'apk/'; D=A+'smali/'+PK
# ---- strings
NEW={
'values':("No access to the log","The key can't be detected: Android isn't giving the log to the app. Wait a minute, tap “%s”, then choose Allow.","This line can't be used: it doesn't come from the Android system. Pick another line that comes back with each press.","Key saved. On this phone the long press can't be detected."),
'values-it':("Nessun accesso ai log","Il tasto non può essere rilevato: Android non sta dando i log all'app. Aspetta un minuto, tocca «%s», poi scegli Consenti.","Questa riga non si può usare: non viene dal sistema Android. Scegli un'altra riga che ricompare a ogni pressione.","Tasto salvato. Su questo telefono la pressione lunga non può essere rilevata."),
'values-fr':("Pas d'accès au journal","La touche ne peut pas être détectée : Android ne donne pas le journal à l'app. Attendez une minute, touchez « %s », puis choisissez Autoriser.","Cette ligne est inutilisable : elle ne vient pas du système Android. Choisissez une autre ligne qui revient à chaque appui.","Touche enregistrée. Sur ce téléphone, l'appui long ne peut pas être détecté."),
'values-es':("Sin acceso al registro","No se puede detectar la tecla: Android no da el registro a la app. Espera un minuto, toca «%s» y elige Permitir.","Esta línea no sirve: no viene del sistema Android. Elige otra línea que reaparezca con cada pulsación.","Tecla guardada. En este teléfono no se puede detectar la pulsación larga."),
'values-de':("Kein Zugriff auf das Protokoll","Die Taste kann nicht erkannt werden: Android gibt der App das Protokoll nicht. Warte eine Minute, tippe auf „%s“ und wähle Zulassen.","Diese Zeile ist nicht nutzbar: Sie stammt nicht vom Android-System. Wähle eine andere Zeile, die bei jedem Druck wiederkommt.","Taste gespeichert. Auf diesem Telefon kann langes Drücken nicht erkannt werden."),
'values-nl':("Geen toegang tot het logboek","De toets kan niet worden herkend: Android geeft het logboek niet aan de app. Wacht een minuut, tik op ‘%s’ en kies Toestaan.","Deze regel is niet bruikbaar: hij komt niet van het Android-systeem. Kies een andere regel die bij elke druk terugkomt.","Toets opgeslagen. Op deze telefoon kan lang drukken niet worden herkend."),
'values-pt-rBR':("Sem acesso ao registro","Não é possível detectar a tecla: o Android não está dando o registro ao app. Espere um minuto, toque em “%s” e escolha Permitir.","Esta linha não pode ser usada: não vem do sistema Android. Escolha outra linha que reaparece a cada toque.","Tecla salva. Neste telefone não é possível detectar o toque longo."),
'values-in':("Tidak ada akses ke log","Tombol tidak dapat dideteksi: Android tidak memberikan log ke aplikasi. Tunggu satu menit, ketuk “%s”, lalu pilih Izinkan.","Baris ini tidak dapat dipakai: bukan dari sistem Android. Pilih baris lain yang muncul setiap kali tombol ditekan.","Tombol disimpan. Di ponsel ini, tekan lama tidak dapat dideteksi."),
'values-vi':("Không có quyền đọc nhật ký","Không thể nhận ra phím: Android không cấp nhật ký cho ứng dụng. Chờ một phút, chạm “%s”, rồi chọn Cho phép.","Không dùng được dòng này: nó không đến từ hệ thống Android. Hãy chọn dòng khác xuất hiện lại mỗi lần nhấn.","Đã lưu phím. Trên điện thoại này không thể nhận ra nhấn giữ."),
'values-hi':("लॉग की अनुमति नहीं है","बटन पहचाना नहीं जा सकता: Android ऐप को लॉग नहीं दे रहा है। एक मिनट रुकें, “%s” पर टैप करें, फिर अनुमति दें चुनें।","यह लाइन काम नहीं करेगी: यह Android सिस्टम से नहीं आती। कोई दूसरी लाइन चुनें जो हर बार दबाने पर आती है।","बटन सेव हो गया। इस फ़ोन पर देर तक दबाना पहचाना नहीं जा सकता।"),
'values-th':("ไม่มีสิทธิ์เข้าถึงบันทึก","ตรวจจับปุ่มไม่ได้: Android ไม่ให้บันทึกแก่แอป รอหนึ่งนาที แตะ “%s” แล้วเลือกอนุญาต","ใช้บรรทัดนี้ไม่ได้: ไม่ได้มาจากระบบ Android เลือกบรรทัดอื่นที่ปรากฏทุกครั้งที่กด","บันทึกปุ่มแล้ว โทรศัพท์นี้ตรวจจับการกดค้างไม่ได้"),
'values-ru':("Нет доступа к журналу","Кнопку нельзя распознать: Android не даёт приложению журнал. Подождите минуту, нажмите «%s» и выберите «Разрешить».","Эта строка не подходит: она не от системы Android. Выберите другую строку, которая появляется при каждом нажатии.","Кнопка сохранена. На этом телефоне долгое нажатие распознать нельзя."),
'values-ja':("ログにアクセスできません","キーを検出できません。Android がアプリにログを渡していません。1分待ってから「%s」をタップし、許可を選んでください。","この行は使えません。Android システムの行ではありません。押すたびに現れる別の行を選んでください。","キーを保存しました。このスマートフォンでは長押しを検出できません。"),
'values-zh-rCN':("无法读取日志","无法检测按键：Android 没有向应用提供日志。请等待一分钟，点按“%s”，然后选择允许。","此行无法使用：它不是来自 Android 系统。请选择每次按键都会出现的另一行。","按键已保存。此手机无法检测长按。"),
}
SWAP={'values': ('Swap single and long', 'Turn on if a short press does what you chose for the long one, and the other way round.'), 'values-it': ('Inverti singola e lunga', 'Attiva se la pressione breve fa quello che hai scelto per la lunga, e viceversa.'), 'values-fr': ('Inverser simple et long', "Activez si l'appui court fait ce que vous avez choisi pour l'appui long, et inversement."), 'values-es': ('Invertir simple y larga', 'Actívalo si la pulsación corta hace lo que elegiste para la larga, y al revés.'), 'values-de': ('Einfach und lang tauschen', 'Einschalten, wenn kurzes Drücken das tut, was du für langes gewählt hast, und umgekehrt.'), 'values-nl': ('Enkel en lang omwisselen', 'Zet aan als kort drukken doet wat je voor lang drukken koos, en omgekeerd.'), 'values-pt-rBR': ('Inverter simples e longo', 'Ative se o toque curto faz o que você escolheu para o longo, e vice-versa.'), 'values-in': ('Tukar sekali dan lama', 'Aktifkan jika tekan singkat menjalankan pilihan untuk tekan lama, dan sebaliknya.'), 'values-vi': ('Đổi nhấn một lần và nhấn giữ', 'Bật nếu nhấn ngắn lại làm việc bạn chọn cho nhấn giữ, và ngược lại.'), 'values-hi': ('“एक बार” और “लंबा” को आपस में बदलें', 'चालू करें अगर छोटा दबाना वह करता है जो आपने देर तक दबाने के लिए चुना, और इसका उल्टा।'), 'values-th': ('สลับกดครั้งเดียวกับกดค้าง', 'เปิดหากการกดสั้นทำสิ่งที่คุณเลือกไว้สำหรับการกดค้าง และกลับกัน'), 'values-ru': ('Поменять одиночное и долгое', 'Включите, если короткое нажатие делает то, что выбрано для долгого, и наоборот.'), 'values-ja': ('1回押しと長押しを入れ替え', '短く押すと長押しの動作になり、その逆も起きる場合にオンにします。'), 'values-zh-rCN': ('交换单按和长按', '如果短按执行了为长按选择的操作（反之亦然），请开启。')}
THEME={'values': ('Theme: automatic', 'Theme: day', 'Theme: night'), 'values-it': ('Tema: automatico', 'Tema: giorno', 'Tema: notte'), 'values-fr': ('Thème : automatique', 'Thème : jour', 'Thème : nuit'), 'values-es': ('Tema: automático', 'Tema: día', 'Tema: noche'), 'values-de': ('Design: automatisch', 'Design: Tag', 'Design: Nacht'), 'values-nl': ('Thema: automatisch', 'Thema: dag', 'Thema: nacht'), 'values-pt-rBR': ('Tema: automático', 'Tema: dia', 'Tema: noite'), 'values-in': ('Tema: otomatis', 'Tema: siang', 'Tema: malam'), 'values-vi': ('Giao diện: tự động', 'Giao diện: ngày', 'Giao diện: đêm'), 'values-hi': ('थीम: ऑटोमैटिक', 'थीम: दिन', 'थीम: रात'), 'values-th': ('ธีม: อัตโนมัติ', 'ธีม: กลางวัน', 'ธีม: กลางคืน'), 'values-ru': ('Тема: авто', 'Тема: день', 'Тема: ночь'), 'values-ja': ('テーマ: 自動', 'テーマ: 昼', 'テーマ: 夜'), 'values-zh-rCN': ('主题：自动', '主题：白天', '主题：夜间')}
HOLD={'values': ('Hold for %1$s seconds', 'How long to keep the key down before the action opens.'), 'values-it': ('Tieni premuto %1$s secondi', "Quanto tenere premuto il tasto prima che parta l'azione."), 'values-fr': ('Maintenir %1$s seconde(s)', "Durée de l'appui avant que l'action s'ouvre."), 'values-es': ('Mantener %1$s segundos', 'Cuánto mantener pulsada la tecla antes de que se abra la acción.'), 'values-de': ('%1$s Sekunden halten', 'Wie lange die Taste gedrückt bleibt, bevor die Aktion startet.'), 'values-nl': ('%1$s seconden vasthouden', 'Hoe lang je de toets ingedrukt houdt voordat de actie start.'), 'values-pt-rBR': ('Segurar por %1$s segundos', 'Quanto tempo segurar a tecla antes de a ação abrir.'), 'values-in': ('Tahan %1$s detik', 'Berapa lama tombol ditahan sebelum tindakan dibuka.'), 'values-vi': ('Giữ %1$s giây', 'Giữ phím bao lâu trước khi hành động mở.'), 'values-hi': ('%1$s सेकंड दबाए रखें', 'कार्रवाई खुलने से पहले बटन कितनी देर दबाए रखना है।'), 'values-th': ('กดค้าง %1$s วินาที', 'ต้องกดปุ่มค้างนานเท่าใดก่อนที่การทำงานจะเปิด'), 'values-ru': ('Удерживать %1$s с', 'Сколько держать кнопку, прежде чем откроется действие.'), 'values-ja': ('%1$s 秒長押し', '動作が開くまでキーを押し続ける時間です。'), 'values-zh-rCN': ('按住 %1$s 秒', '按住按键多久后打开操作。')}
OTHER={'values': 'Do Not Disturb was turned on from the phone: tap to turn it off there', 'values-it': 'Non disturbare è stato attivato dal telefono: tocca per disattivarlo da lì', 'values-fr': 'Ne pas déranger a été activé depuis le téléphone : touchez pour le couper là-bas', 'values-es': 'No molestar se activó desde el teléfono: toca para desactivarlo allí', 'values-de': '„Bitte nicht stören“ wurde am Telefon eingeschaltet: tippe, um es dort auszuschalten', 'values-nl': 'Niet storen is op de telefoon aangezet: tik om het daar uit te zetten', 'values-pt-rBR': 'O Não perturbe foi ativado pelo telefone: toque para desativar por lá', 'values-in': 'Jangan Ganggu diaktifkan dari ponsel: ketuk untuk mematikannya di sana', 'values-vi': 'Không làm phiền được bật từ điện thoại: chạm để tắt tại đó', 'values-hi': 'परेशान न करें फ़ोन से चालू किया गया है: वहीं बंद करने के लिए टैप करें', 'values-th': 'ห้ามรบกวนถูกเปิดจากตัวโทรศัพท์: แตะเพื่อไปปิดที่นั่น', 'values-ru': '«Не беспокоить» включён на телефоне: нажмите, чтобы выключить его там', 'values-ja': 'サイレントモード（DND）は本体側でオンにされています。タップしてそこでオフにしてください', 'values-zh-rCN': '勿扰模式是在手机上开启的：点按前往关闭'}
import sys; sys.path[:0]=[W]
import texts,icons
for k in NEW: NEW[k]+=THEME[k]+(OTHER[k],)+HOLD[k]+texts.T[k]
KEYS=['log_denied_title','log_denied','finder_unusable','finder_simple','theme_auto','theme_day','theme_night','fail_dnd_other','hold_title','hold_help']+texts.KEYS
# ---- texts of 2.0
TR=S+'v2/tr3/'; SRC2=json.load(open(TR+'source.json')); LISTS=json.load(open(TR+'keys.json')); T2={}
for k in NEW:
    q=k[7:] or 'en'; own={} if q in('en','it') else json.load(open(TR+q+'.json')); g=q if q in('en','it') else None
    T2[k]=dict(strings={n:(v[g] if g else own['strings'].get(n) or v['en']) for n,v in SRC2['strings'].items()},
        steps=(SRC2['steps_finder'][g] if isinstance(SRC2['steps_finder'],dict) else [x[g] for x in SRC2['steps_finder']]) if g else own['steps_finder'],
        recipes=own.get('recipes') if not g else {i:{f[:-3]:w for f,w in v.items() if f.endswith('_'+g)} for i,v in SRC2['recipes'].items()})
KEYS+=LISTS['new']
OURS=('ListenService','PhoneView','Ui','AppPickerActivity','MainActivity','LibraryActivity','RecipeActivity','ReportActivity','FinderActivity','Diagnostic','HistoryActivity','BootReceiver','ListenTile')
for f in [x for n in OURS for x in glob.glob(D+n+'.smali')+glob.glob(D+n+'$*.smali')]+[D+'Actions$1.smali']: os.remove(f)
code=''.join(open(f).read() for f in glob.glob(D+'*.smali'))+''.join(re.sub(r'R\.string\.(\w+)',r'R$string;->\1:I',open(f).read()) for f in glob.glob(W+'src/'+PK+'*.java'))
man=open(A+'AndroidManifest.xml').read()
base=re.findall(r'<string name="(\w+)"',open(A+'res/values/strings.xml').read())
keep={'app_name'}
unused=[n for n in base if f'R$string;->{n}:I' not in code and '@string/'+n not in man and n not in keep]
EDIT={'values':'Edit','values-it':'Modifica','values-fr':'Modifier','values-es':'Editar','values-de':'Bearbeiten','values-nl':'Bewerken','values-pt-rBR':'Editar','values-in':'Ubah','values-vi':'Sửa','values-hi':'बदलें','values-th':'แก้ไข','values-ru':'Изменить','values-ja':'編集','values-zh-rCN':'编辑'}
KEYS0=list(KEYS); KEYS=[n for n in KEYS if f'R$string;->{n}:I' in code]; print('testi nuovi non usati',[n for n in KEYS0 if n not in KEYS])
esc=lambda v:v.replace('&','&amp;').replace('<','&lt;').replace('\n','\\n')
for d,t in NEW.items():
    t=dict(zip(KEYS0,t)); t['island_edit']=EDIT[d]; t.update({n:esc(v) for n,v in T2[d]['strings'].items()}); f=A+f'res/{d}/strings.xml'; s=open(f).read()
    for n in LISTS['change']:
        if n in KEYS or n in unused: continue
        s,c=re.subn(r'(<string name="%s">).*?(</string>)'%n,lambda m:m[1]+'"'+t[n]+'"'+m[2],s,flags=re.S); assert c==1,(d,n,c)
    a=A+f'res/{d}/arrays.xml'; x=open(a).read(); x,c=re.subn(r'(<string-array name="steps_finder">).*?(\s*</string-array>)',lambda m:m[1]+''.join('\n        <item>"%s"</item>'%esc(v) for v in T2[d]['steps'])+m[2],x,flags=re.S); assert c==1; open(a,'w').write(x)
    assert s.count('</resources>')==1
    for n in unused: s=re.sub(r'\n    <string name="%s">.*?</string>'%n,'',s,flags=re.S)
    r=re.search(r'<string name="listen_restart">"?(.*?)"?</string>',s)[1]
    add=''.join('    <string name="%s">"%s"</string>\n'%(k,t[k].replace('%s',r) if k=='log_denied' else t[k]) for k in KEYS)
    open(f,'w').write(s.replace('</resources>',add+'</resources>'))
f=A+'res/values/public.xml'; s=open(f).read()
for n in unused: s=re.sub(r'\n    <public type="string" name="%s" [^\n]*'%n,'',s)
# renumber strings densely: ids live in R$string only
names=sorted([n for n in base if n not in unused]+KEYS); ids={n:0x7f040000+i for i,n in enumerate(names)}
s=re.sub(r'\n    <public type="string"[^\n]*','',s)
s=s.replace('</resources>',''.join('    <public type="string" name="%s" id="0x%08x" />\n'%(n,ids[n]) for n in names)+'</resources>'); open(f,'w').write(s)
rs=D+'R$string.smali'; s=open(rs).read()
s=re.sub(r'\n\.field public static[^\n]*:I = [^\n]*\n?','\n',s)
s=re.sub(r'\n{3,}','\n\n',s).replace('# direct methods','\n'.join('.field public static final %s:I = 0x%08x\n'%(n,ids[n]) for n in names)+'\n# direct methods',1)
assert s.count('.field')==len(names); open(rs,'w').write(s)
assert not re.search(r'0x7f0400',''.join(open(f).read() for f in glob.glob(D+'*.smali') if not f.endswith('R$string.smali'))),'inlined id'
# ---- dialogs and menus in the same material
def w(p,t): os.makedirs(os.path.dirname(A+'res/'+p),exist_ok=True); open(A+'res/'+p,'w').write('<?xml version="1.0" encoding="utf-8"?>\n'+t)
X='xmlns:android="http://schemas.android.com/apk/res/android"'
for q,face,line,par,acc,sky in (('','#fbf4f8fb','#ffffffff','Light.','#ff08664e','#ffeff5f9'),('-night','#fa172431','#33ffffff','','#ff6be3b8','#ff0b1420')):
    lay=lambda i:'<inset %s android:insetLeft="%ddp" android:insetRight="%ddp" android:insetTop="%ddp" android:insetBottom="%ddp"><shape><solid android:color="%s"/><stroke android:width="1dp" android:color="%s"/><corners android:radius="28dp"/></shape></inset>'%(X,i,i,i,i,face,line)
    w('drawable%s/glass_dialog.xml'%q,lay(16)); w('drawable%s/glass_menu.xml'%q,lay(2))
    w('values%s/styles.xml'%q,'<resources><style name="Glass" parent="@android:style/Theme.DeviceDefault.DayNight"><item name="android:alertDialogTheme">@style/GlassDialog</item><item name="android:popupMenuStyle">@style/GlassMenu</item><item name="android:colorAccent">%s</item><item name="android:windowBackground">%s</item><item name="android:windowSplashScreenBackground">%s</item></style><style name="GlassDialog" parent="@android:style/Theme.DeviceDefault.%sDialog.Alert"><item name="android:windowBackground">@drawable/glass_dialog</item><item name="android:colorAccent">%s</item></style><style name="GlassMenu" parent="@android:style/Widget.DeviceDefault.PopupMenu"><item name="android:popupBackground">@drawable/glass_menu</item></style><style name="Bubbles" parent="@android:style/Theme.Translucent.NoTitleBar"><item name="android:windowAnimationStyle">@null</item></style></resources>'%(acc,sky,sky,par,acc))
art=icons.all_icons(S+'icons/package/icons'); f=A+'res/values/public.xml'; s=open(f).read(); top=max(int(x,16) for x in re.findall(r'type="drawable" name="\w+" id="(0x\w+)"',s))
for n,(k,v) in enumerate(sorted(art.items())): w('drawable/%s.xml'%k,v); s=s.replace('</resources>','    <public type="drawable" name="%s" id="0x%08x" />\n</resources>'%(k,top+1+n))
open(f,'w').write(s)
s=open(A+'AndroidManifest.xml').read(); s2=s.replace('android:theme="@android:style/Theme.DeviceDefault.DayNight"','android:theme="@style/Glass"'); assert s!=s2; open(A+'AndroidManifest.xml','w').write(s2)
# ---- compile java
os.makedirs(B+'stub/'+PK); os.makedirs(B+'cls')
open(B+'stub/'+PK+'R.java','w').write('package io.github.damienllado.snapkeymapper; final class R { static final class string {'+''.join('static final int %s=0x%08x;'%(n,ids[n]) for n in names)+'} static final class drawable {'+''.join('static final int %s=%s;'%(n,v) for n,v in re.findall(r'type="drawable" name="(ic?_\w+)" id="(0x\w+)"',open(A+'res/values/public.xml').read()))+'} static final class array {static final int steps_finder=%s;} static final class mipmap {static final int ic_launcher=%s;}}'%(re.search(r'type="array" name="steps_finder" id="(0x\w+)"',open(A+'res/values/public.xml').read())[1],re.search(r'type="mipmap" name="ic_launcher" id="(0x\w+)"',open(A+'res/values/public.xml').read())[1]))
sh('javac','--release','8','-Xlint:-options','-nowarn','-d',B+'cls','-cp',W+'lib/orig.jar:'+W+'lib/android.jar','-sourcepath',B+'stub',*glob.glob(W+'src/'+PK+'*.java'),B+'stub/'+PK+'R.java')
for f in [B+'cls/'+PK+'R.class']+glob.glob(B+'cls/'+PK+'R$*.class'): os.remove(f)
os.makedirs(B+'d8'); sh('java','-cp',S+'tools/r8.jar','com.android.tools.r8.D8','--release','--min-api','30','--lib',W+'lib/android.jar','--classpath',W+'lib/orig.jar','--output',B+'d8',*glob.glob(B+'cls/'+PK+'*.class')); shutil.move(B+'d8/classes.dex',B+'new.dex')
import zipfile as Z
with Z.ZipFile(S+'apk_in.zip','w') as z:
    z.write(B+'new.dex','classes.dex'); z.write(S+'apk/AndroidManifest.xml','AndroidManifest.xml')
sh('java','-jar',S+'tools/apktool.jar','d','-f','-r','-o',B+'nd',S+'apk_in.zip'); shutil.move(B+'nd/smali',B+'smali')
for f in glob.glob(B+'smali/'+PK+'*'): shutil.copy(f,D)
# ---- hooks
def edit(name,*subs):
    f=D+name+'.smali'; s=open(f).read()
    for a,b in subs:
        n=len(re.findall(a,s,flags=re.S)); assert n==1,(name,a[:60],n)
        s=re.sub(a,lambda m:m.expand(b) if '\\g' in b else b,s,flags=re.S)
    open(f,'w').write(s)
edit('Actions',
 (r'\.method private static torch\(Landroid/content/Context;\)V.*?\.end method','.method private static torch(Landroid/content/Context;)V\n    .locals 0\n\n    invoke-static {p0}, '+L+'Torch;->toggle(Landroid/content/Context;)V\n\n    return-void\n.end method'),
 (r'\.field private static volatile torchOn:Z\n',''),(r'\.field private static watching:Z\n',''))
s=open(D+'Actions.smali').read()
s=re.sub(r'\.method static bridge synthetic -\$\$Nest\$sfputtorchOn.*?\.end method\n','',s,flags=re.S); assert 'torchOn' not in s and 'watching' not in s; open(D+'Actions.smali','w').write(s)
edit('Prefs',
 (r'(\.method static pattern\(.*?getString\(Ljava/lang/String;Ljava/lang/String;\)Ljava/lang/String;\s+move-result-object p0\n)', '\\g<1>\n    invoke-virtual {p0}, Ljava/lang/String;->isEmpty()Z\n\n    move-result v0\n\n    if-eqz v0, :cond_ok\n\n    return-object v1\n\n    :cond_ok\n'),
 (r'(\.method static run\(Landroid/content/Context;'+re.escape(L)+r'Prefs\$Step;Z\)V.*?)invoke-static \{p0, p1\}, '+re.escape(L)+r'Prefs;->open\(Landroid/content/Context;Ljava/lang/String;\)V','\\g<1>invoke-static {p0, p1, p2}, '+L+'Home;->openLink(Landroid/content/Context;Ljava/lang/String;Z)V'))
s=open(D+'Actions.smali').read()
s,n=re.subn(r'(\.method static known\(Ljava/lang/String;\)Z\n    \.locals )(\d+)\n',lambda m:m[1]+str(max(1,int(m[2])))+'\n\n    invoke-static {p0}, '+L+'Extra;->known(Ljava/lang/String;)Z\n\n    move-result v0\n\n    if-eqz v0, :original\n\n    return v0\n\n    :original\n',s); assert n==1
s,n=re.subn(r'(\.method static run\(Landroid/content/Context;Ljava/lang/String;\)V\n    \.locals \d+\n)',lambda m:m[1]+'\n    invoke-static {p0, p1}, '+L+'Extra;->run(Landroid/content/Context;Ljava/lang/String;)Z\n\n    move-result v0\n\n    if-eqz v0, :original\n\n    return-void\n\n    :original\n',s); assert n==1
open(D+'Actions.smali','w').write(s)
edit('SetupActivity',(r'(\.method private show\(\)V.*?;->removeAllViews\(\)V\n)','\\g<1>\n    iget-object v0, p0, '+L+'SetupActivity;->page:Landroid/widget/LinearLayout;\n\n    invoke-static {p0, v0}, '+L+'Home;->addGuide(Landroid/app/Activity;Landroid/widget/LinearLayout;)V\n'))
edit('SetupService',(r'(\.method public onStartCommand\(Landroid/content/Intent;II\)I\n    \.locals \d+\n)','\\g<1>\n    invoke-static {p0}, '+L+'Home;->endSetup(Landroid/app/Service;)V\n'))
edit('Lang',(r'(invoke-virtual \{(\w+), \w+\}, Landroid/content/res/Configuration;->setLocale\(Ljava/util/Locale;\)V\n)','\\g<1>\n    invoke-static {p0, \\g<2>}, '+L+'Home;->applyTheme(Landroid/content/Context;Landroid/content/res/Configuration;)V\n'))
s=open(D+'Recipes$App.smali').read()
s,n=re.subn(r'(\.method installed\(Landroid/content/Context;\)Z).*?\.end method',lambda m:m[1]+'\n    .locals 2\n\n    iget-boolean v0, p0, '+L+'Recipes$App;->system:Z\n\n    if-nez v0, :yes\n\n    iget-object v0, p0, '+L+'Recipes$App;->pkg:Ljava/lang/String;\n\n    invoke-virtual {v0}, Ljava/lang/String;->isEmpty()Z\n\n    move-result v1\n\n    if-nez v1, :yes\n\n    iget-object v1, p0, '+L+'Recipes$App;->also:Ljava/util/List;\n\n    invoke-static {p1, v0, v1}, '+L+'Fast;->installed(Landroid/content/Context;Ljava/lang/String;Ljava/util/List;)Z\n\n    move-result v0\n\n    return v0\n\n    :yes\n    const/4 v0, 0x1\n\n    return v0\n.end method',s,flags=re.S); assert n==1; open(D+'Recipes$App.smali','w').write(s)
# ---- launcher icon
os.makedirs(A+'res/drawable-xxxhdpi',exist_ok=True)
for n in ('fg','bg'):
    for f in glob.glob(A+'res/drawable*/ic_launcher_'+n+'.*'): os.remove(f)
    shutil.copy(W+'icon/ic_launcher_'+n+'.webp',A+'res/drawable-xxxhdpi/')
GL='<path android:fillColor="#ffffffff" android:fillType="evenOdd" android:pathData="M11.5,2h7a2.5,2.5 0 0 1 2.5,2.5v15a2.5,2.5 0 0 1 -2.5,2.5h-7a2.5,2.5 0 0 1 -2.5,-2.5v-15a2.5,2.5 0 0 1 2.5,-2.5zM11.5,3.8a0.7,0.7 0 0 0 -0.7,0.7v15a0.7,0.7 0 0 0 0.7,0.7h7a0.7,0.7 0 0 0 0.7,-0.7v-15a0.7,0.7 0 0 0 -0.7,-0.7z"/><path android:fillColor="#ffffffff" android:pathData="M6.5,6.2a0.9,0.9 0 0 1 1.8,0v4.6a0.9,0.9 0 0 1 -1.8,0z"/><path android:strokeColor="#ffffffff" android:strokeWidth="1.5" android:strokeLineCap="round" android:pathData="M4.5,5.3a5.2,5.2 0 0 0 0,6.4"/>'
w('drawable/ic_tile.xml','<vector %s android:width="24dp" android:height="24dp" android:viewportWidth="24" android:viewportHeight="24">%s</vector>'%(X,GL))
w('drawable/ic_launcher_mono.xml','<vector %s android:width="108dp" android:height="108dp" android:viewportWidth="108" android:viewportHeight="108"><group android:scaleX="2.3" android:scaleY="2.3" android:translateX="27" android:translateY="26.4">%s</group></vector>'%(X,GL))
for f in glob.glob(A+'res/mipmap-anydpi*/ic_launcher.xml'): open(f,'w').write('<?xml version="1.0" encoding="utf-8"?>\n<adaptive-icon %s><background android:drawable="@drawable/ic_launcher_bg"/><foreground android:drawable="@drawable/ic_launcher_fg"/><monochrome android:drawable="@drawable/ic_launcher_mono"/></adaptive-icon>'%X)
# ---- lighter: system bold instead of the 400 KB font, compact json
os.remove(A+'assets/bricolage.ttf')
open(A+'assets/licenses.txt','w').write(open(W+'licenses.txt').read())
RX={'dnd': {'en': ('Do Not Disturb on or off', 'Each press turns Do Not Disturb on or off; priority calls still get through. Needs the access given with "Allow silent mode".'), 'it': ('Non disturbare sì o no', "Ogni pressione attiva o disattiva Non disturbare; le chiamate prioritarie passano comunque. Serve l'accesso dato con la scorciatoia per il silenzioso."), 'fr': ('Ne pas déranger oui ou non', "Chaque appui active ou coupe Ne pas déranger ; les appels prioritaires passent. Nécessite l'accès au mode silencieux."), 'es': ('No molestar sí o no', 'Cada pulsación activa o desactiva No molestar; las llamadas prioritarias pasan. Requiere el acceso al modo silencio.'), 'de': ('Bitte nicht stören an/aus', 'Jeder Druck schaltet Bitte nicht stören um; wichtige Anrufe kommen durch. Braucht den Zugriff für den Lautlosmodus.'), 'nl': ('Niet storen aan of uit', 'Elke druk zet Niet storen aan of uit; prioriteitsoproepen komen door. Vereist de toegang voor de stille modus.'), 'pt': ('Não perturbe sim ou não', 'Cada toque ativa ou desativa o Não perturbe; chamadas prioritárias passam. Requer o acesso ao modo silencioso.'), 'id': ('Jangan Ganggu aktif/nonaktif', 'Setiap tekan mengubah Jangan Ganggu; panggilan prioritas tetap masuk. Perlu akses mode senyap.'), 'vi': ('Bật/tắt Không làm phiền', 'Mỗi lần nhấn bật hoặc tắt Không làm phiền; cuộc gọi ưu tiên vẫn đến. Cần quyền cho chế độ im lặng.'), 'hi': ('परेशान न करें चालू/बंद', 'हर बार दबाने पर परेशान न करें बदलता है; ज़रूरी कॉल आती रहती हैं। साइलेंट मोड की अनुमति चाहिए।'), 'th': ('เปิด/ปิดห้ามรบกวน', 'กดแต่ละครั้งเพื่อเปิดหรือปิดห้ามรบกวน สายสำคัญยังเข้าได้ ต้องให้สิทธิ์โหมดเงียบก่อน'), 'ru': ('Не беспокоить вкл/выкл', 'Каждое нажатие включает или выключает режим; важные звонки проходят. Нужен доступ для беззвучного режима.'), 'ja': ('サイレントモード(DND)の切り替え', '押すたびにオン・オフします。優先する通話は届きます。サイレントモードの許可が必要です。'), 'zh': ('勿扰模式开/关', '每次按下切换勿扰模式；优先来电仍会响。需要静音模式的权限。')}, 'volume': {'en': ('Show the volume', 'Opens the volume slider on the screen, without the volume keys.'), 'it': ('Mostra il volume', 'Apre il cursore del volume sullo schermo, senza usare i tasti volume.'), 'fr': ('Afficher le volume', "Ouvre le curseur du volume à l'écran, sans les touches de volume."), 'es': ('Mostrar el volumen', 'Abre el control de volumen en pantalla, sin las teclas de volumen.'), 'de': ('Lautstärke anzeigen', 'Öffnet den Lautstärkeregler auf dem Bildschirm, ohne die Lautstärketasten.'), 'nl': ('Volume tonen', 'Opent de volumeschuif op het scherm, zonder de volumetoetsen.'), 'pt': ('Mostrar o volume', 'Abre o controle de volume na tela, sem os botões de volume.'), 'id': ('Tampilkan volume', 'Membuka penggeser volume di layar, tanpa tombol volume.'), 'vi': ('Hiện âm lượng', 'Mở thanh âm lượng trên màn hình, không cần phím âm lượng.'), 'hi': ('वॉल्यूम दिखाएँ', 'वॉल्यूम बटन के बिना स्क्रीन पर वॉल्यूम स्लाइडर खोलता है।'), 'th': ('แสดงระดับเสียง', 'เปิดแถบปรับเสียงบนหน้าจอโดยไม่ใช้ปุ่มเสียง'), 'ru': ('Показать громкость', 'Открывает ползунок громкости на экране без кнопок громкости.'), 'ja': ('音量を表示', '音量キーを使わずに画面に音量スライダーを表示します。'), 'zh': ('显示音量', '无需音量键即可在屏幕上打开音量滑块。')}}
DX={'en': 'On Android 15 and later it only turns off what this shortcut turned on, not what was turned on from the phone.', 'it': 'Da Android 15 in poi disattiva solo quello attivato da questa scorciatoia, non quello attivato dal telefono.', 'fr': "À partir d'Android 15, il ne coupe que celui activé par ce raccourci, pas celui activé depuis le téléphone.", 'es': 'Desde Android 15 solo desactiva el que activó este atajo, no el activado desde el teléfono.', 'de': 'Ab Android 15 wird nur ausgeschaltet, was diese Verknüpfung eingeschaltet hat, nicht was am Telefon eingeschaltet wurde.', 'nl': 'Vanaf Android 15 gaat alleen uit wat deze snelkoppeling heeft aangezet, niet wat op de telefoon is aangezet.', 'pt': 'A partir do Android 15, só desativa o que este atalho ativou, não o que foi ativado pelo telefone.', 'id': 'Mulai Android 15, hanya mematikan yang diaktifkan oleh pintasan ini, bukan yang diaktifkan dari ponsel.', 'vi': 'Từ Android 15, chỉ tắt được khi chính lối tắt này đã bật, không tắt được nếu bật từ điện thoại.', 'hi': 'Android 15 और उसके बाद यह सिर्फ़ वही बंद करता है जो इस शॉर्टकट ने चालू किया हो, फ़ोन से चालू किया हुआ नहीं।', 'th': 'ตั้งแต่ Android 15 ปิดได้เฉพาะที่ทางลัดนี้เปิดไว้ ไม่รวมที่เปิดจากตัวโทรศัพท์', 'ru': 'На Android 15 и новее выключается только то, что включил этот ярлык, а не сам телефон.', 'ja': 'Android 15 以降では、このショートカットでオンにしたものだけをオフにできます。', 'zh': '在 Android 15 及更高版本上，只能关闭由此快捷方式开启的勿扰，不能关闭在手机上开启的勿扰。'}
L2={'values':'en','values-it':'it','values-fr':'fr','values-es':'es','values-de':'de','values-nl':'nl','values-pt-rBR':'pt','values-in':'id','values-vi':'vi','values-hi':'hi','values-th':'th','values-ru':'ru','values-ja':'ja','values-zh-rCN':'zh'}
RX['island']={L2[k]:('-','-') for k in NEW}
assert set(RX['island'])==set(RX['dnd']),(set(RX['island'])^set(RX['dnd']))
RX['dnd']={k:(v[0],v[1]+('' if k in('ja','zh','th') else ' ')+DX[k]) for k,v in RX['dnd'].items()}
SRC={'island':'app/Activity','dnd':'app/NotificationManager#setInterruptionFilter(int)','volume':'media/AudioManager#adjustSuggestedStreamVolume(int,%20int,%20int)'}
for f in glob.glob(A+'assets/recipes/**/*.json',recursive=True): 
    j=json.load(open(f)); lang=os.path.basename(f)[:-5]
    for k,v in RX.items():
        if lang=='recipes':
            a=[x for x in j['apps'] if x['id']=='actions'][0]; a['recipes'].insert(-1,dict(id='actions-'+k,title=v['en'][0],desc=v['en'][1],link='snapkey:'+k,vars=[],tested='',level='untested',source='https://developer.android.com/reference/android/'+SRC[k]))
        else: j['recipes']['actions-'+k]=dict(title=v[lang][0],desc=v[lang][1])
    k={v:k for k,v in L2.items()}['en' if lang=='recipes' else lang]
    for i,v in T2[k]['recipes'].items():
        if lang=='recipes': [x for x in a['recipes'] if x['id']==i][0].update(v)
        else: j['recipes'][i].update(v)
    json.dump(j,open(f,'w'),ensure_ascii=False,separators=(',',':'))
for f in glob.glob(D+'*.smali'):
    s=open(f).read(); open(f,'w').write(re.sub(r'\n    \.line \d+','',s))
s=open(A+'apktool.yml').read(); s=s.replace('versionCode: 19','versionCode: '+os.environ.get('CODE','25')).replace('versionName: 1.0.18','versionName: '+os.environ.get('NAME','2.0.0')); open(A+'apktool.yml','w').write(s)
import sys; sys.path.insert(0,S)
from shake import shake
_,_,gone,_=shake(A+'smali',('io/github/damienllado/','io/github/muntashirakon/','org/conscrypt/','android/sun/'))
for c in gone: os.remove(A+'smali/'+c+'.smali')
s=open(D+'SetupService.smali').read(); s,n=re.subn(r'const v(\d+), 0x1080050\b',lambda m:'sget v'+m[1]+', '+L+'R$drawable;->ic_tile:I',s); print('icona notifica',n); open(D+'SetupService.smali','w').write(s)
s=open(A+'AndroidManifest.xml').read(); P_='    <uses-permission android:name="android.permission.%s"/>\n'; Q='io.github.damienllado.snapkeymapper.'
def m(a,c):
    global s; assert s.count(a)==1,(a,s.count(a)); s=s.replace(a,c)
m('    <queries>\n',''.join(P_%n for n in ('WAKE_LOCK','POST_PROMOTED_NOTIFICATIONS','REQUEST_INSTALL_PACKAGES','UPDATE_PACKAGES_WITHOUT_USER_ACTION'))+'    <queries>\n')
m('        <activity android:exported="false" android:name="%sHistoryActivity"/>\n'%Q,''.join('        <activity android:exported="false" android:name="%s%s"/>\n'%(Q,n) for n in ('SettingsActivity','PressActivity','IslandPageActivity','KeyActivity','AboutActivity')))
m('%sFinderActivity" android:windowSoftInputMode="adjustPan"/>'%Q,'%sFinderActivity" android:configChanges="orientation|screenSize|smallestScreenSize|screenLayout"/>'%Q)
m('%sRecipeActivity"/>'%Q,'%sRecipeActivity" android:windowSoftInputMode="adjustResize"/>'%Q)
m('    </application>','''        <activity android:configChanges="keyboard|keyboardHidden" android:excludeFromRecents="true" android:exported="false" android:launchMode="singleInstance" android:name="%sIslandActivity" android:taskAffinity="" android:theme="@style/Bubbles"/>
        <activity android:excludeFromRecents="true" android:exported="false" android:name="%sCameraActivity" android:taskAffinity="" android:theme="@android:style/Theme.Translucent.NoTitleBar"/>
        <activity android:excludeFromRecents="true" android:exported="false" android:name="%sCapsule$Open" android:taskAffinity="" android:theme="@android:style/Theme.NoDisplay"/>
        <receiver android:exported="false" android:name="%sCapsule$Tap"/>
        <receiver android:exported="false" android:name="%sUpdater$Receiver">
            <intent-filter android:priority="-1">
                <action android:name="android.intent.action.MY_PACKAGE_REPLACED"/>
            </intent-filter>
        </receiver>
    </application>'''%(Q,Q,Q,Q,Q))
m('android:extractNativeLibs="false"','android:extractNativeLibs="true"'); open(A+'AndroidManifest.xml','w').write(s)
print('unused removed',len(unused)); print(sh('java','-jar',S+'tools/apktool.jar','b','-o',B+'raw.apk',A)[-600:])
KS=os.environ['SNAPKEY_KEY']; PW=os.environ['SNAPKEY_KEY_PASS']
if not os.path.exists(KS): raise SystemExit('manca key.jks: con una chiave nuova nessuna copia installata si aggiornerebbe')
# recompress at max level, keep arsc stored
import zipfile,zlib,zopfli.zlib
class Zc:
    def __init__(s): s.b=b''
    def compress(s,d): s.b+=d; return b''
    def flush(s): return zopfli.zlib.compress(s.b,numiterations=10)[2:-4]
_g=zipfile._get_compressor
zipfile._get_compressor=lambda t,l=None: Zc() if t==8 else _g(t,l)
zi=zipfile.ZipFile(B+'raw.apk'); zo=zipfile.ZipFile(B+'z.apk','w')
for i in zi.infolist():
    if i.filename.startswith('META-INF') : continue
    raw=zi.read(i); st=i.filename=='resources.arsc' or i.filename.endswith('.webp')
    zo.writestr(i.filename,raw,compress_type=0 if st else 8,compresslevel=9)
zo.close()
sh('zipalign','-f','-p','4',B+'z.apk',B+'al.apk')
sh('apksigner','sign','--ks',KS,'--ks-pass','pass:'+PW,'--v1-signing-enabled','false','--v4-signing-enabled','false','--out',B+'final.apk',B+'al.apk')
CERT='f8a8473fa4e5eb22233c762e6845bff64d4d2c371ffc7e1ee6c5a8b82dcda0f3'
assert CERT in subprocess.run(['apksigner','verify','--print-certs',B+'final.apk'],capture_output=True,text=True).stdout,'firmata con un\'altra chiave'
print(sh('apksigner','verify','-v',B+'final.apk')[:300]); print(os.path.getsize(B+'final.apk'))
sh('bash',S+'tools/d2j/dex-tools-v2.4/d2j-dex2jar.sh','-f','-o',B+'new.jar',B+'final.apk')
