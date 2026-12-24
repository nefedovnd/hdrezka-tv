"""Run in an empty build folder after APKTool 3.0.3 decode to 'decoded'. Only for the supplied v1.4.0."""
from pathlib import Path
import hashlib,sys,subprocess,zipfile,os

version = '1.4.2'
code = 12
tools = Path(os.environ['ANDROID_HOME'])/'build-tools'/'36.0.0'/'lib'

src = Path(__file__).resolve().parent
root = Path("decoded")
smali = root / "smali"
digest = "f4211fd5e2e9fd4c801b41b9051be6f23d88c689c03dc21fbf008b87a9ed3268"
if hashlib.sha256(Path(sys.argv[1]).read_bytes()).hexdigest() != digest:
    raise SystemExit("Package differs from tested build")

# Compile-only signatures for existing DEX types. Only quick/*.class is packaged.
api = {
    'C5.k': 'interface k {Object b(Object v);}',
    'C5.n': 'interface n {Object o(Object x,Object y);}',
    'y0.b': 'class b {public android.view.KeyEvent a;}',
    'h0.p': 'interface p {}',
    'androidx.compose.ui.input.key.a': 'class a {public static native h0.p b(h0.p m,C5.k k);}',
    'd8.n': 'class n {public int k; public String n;}',
    'd8.a': 'class a {public String b,c;}',
    'androidx.lifecycle.T':'class T {}',
    'androidx.lifecycle.N':'class N {public static native S1.a i(T t);}',
    'X6.y':'interface y {}', 'X6.z':'class z {}', 'X6.s0':'class s0 {}',
    'X6.A':'class A {public static native s0 x(y scope,q5.h h,z mode,C5.n n,int flags);}',
    'S1.a':'class a implements X6.y {}',
    'q5.c':'interface c {}','q5.h':'interface h {}',
    's5.c':'class c implements q5.c {}',
    's5.i':'class i extends c { public i(int n,q5.c c){} }',
    'r5.a':'class a {public static a k;}',
    'm5.B':'class B {public static B a;}',
    'm5.a':'class a {public static native void f(Object value);}',
    'm5.o':'class o {public Object k;}',
    'a7.g':'interface g {}',
    'a7.c0':'class c0 {public static native Object n(g flow,s5.c c);}',
    'a7.o0':'class o0 {public native Object getValue();}',
    'B8.q0':'class q0 implements a7.g {}',
    'n9.n':'class n {public B8.q0 f;}',
    'e8.j':'class j {public native Object b(int movie,String source,String folder,s5.c c);}',
    'T8.s':'''class s extends androidx.lifecycle.T {
        public e8.j b; public n9.n c; public a7.o0 f;
        public native Object i(s5.i c); public native Object j(s5.i c);
    }'''
}
def compile_code():
    stubs=[]
    for f, body in api.items():
        name,cls=f.rsplit('.',1)
        path=Path('stubs',*name.split('.'),cls+'.java')
        path.parent.mkdir(parents=True,exist_ok=True)
        path.write_text(f'package {name}; public {body}',encoding='utf-8')
        stubs.append(path)
    Path('classes').mkdir(exist_ok=True)
    for old in Path('classes/quick').glob('*.class'):
        old.unlink()
    subprocess.run(['javac','-encoding','UTF-8','--release','8','-classpath','android.jar','-d','classes',
                    *stubs,*(src/f'{c}.java' for c in ('Shelf','Change','Release','Ota'))],check=True)
    with zipfile.ZipFile('quick.jar','w') as archive:
        for cls in Path('classes/quick').glob('*.class'):
            archive.write(cls,cls.relative_to('classes'))
    Path('dex').mkdir(exist_ok=True)
    subprocess.run(['java','-cp',tools/'d8.jar','com.android.tools.r8.D8',
                    '--min-api','24','--lib','android.jar','--classpath','classes',
                    '--output','dex','quick.jar'],check=True)
    (root/'classes2.dex').write_bytes(Path('dex/classes.dex').read_bytes())

def change(file,before,after):
    s=file.read_text(encoding='utf-8')
    if s.count(before)!=1: raise RuntimeError(f'Unexpected match count for {file} {before}')
    file.write_text(s.replace(before,after),encoding='utf-8')

compile_code()
if '--compile-only' in sys.argv: sys.exit()

manifest=root/'AndroidManifest.xml'
s=manifest.read_text(encoding='utf-8')
app='ru.astroapps.hdrezka'
s=s.replace(f'package="{app}"',f'package="{app}.quick"')
for suffix in ('.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION','.provider','.androidx-startup'):
    s=s.replace(app+suffix,app+'.quick'+suffix)
s=s.replace('android:host="hdrezka"','android:host="hdrezka-quick"')
s=s.replace('android:banner="@mipmap/app_banner"','android:banner="@drawable/quick_banner"')
manifest.write_text(s,encoding='utf-8')
for file in ['A8/f.smali','c6.1/b.smali','d.1/o.smali']:
    path=smali/file
    change(path,'app://hdrezka/movie','app://hdrezka-quick/movie')
change(root/'apktool.yml','versionName: 1.4.0',f'versionName: {version}')
change(root/'apktool.yml','versionCode: 10',f'versionCode: {code}')
change(smali/'P8/d.smali','"1.4.0"',f'"{version}"')
change(root/'res/xml/file_paths.xml','</paths>','    <cache-path name="updates" path="updates/" />\n</paths>')
for lang, text in [('-ru','Версия %s • ОК — обновления GitHub'), ('','Version %s • OK — GitHub updates')]:
    strings = root/f'res/values{lang}/strings.xml'
    change(strings, 'HDrezka for Android TV<', 'HDrezka TV+<')
    prefix = '<string name="app_version_summary">'
    original = strings.read_text(encoding='utf-8').split(prefix)[1].split('</string>')[0]
    change(strings,prefix+original,prefix+text)

# Reuse the existing isAutoCheckUpdate branch, and replace the old About dialog.
path=smali/'a8.1/L.smali'
body=path.read_text(encoding='utf-8')
header='.method public static final e(La8/L;Ls5/c;)Ljava/lang/Object;'
original=body[body.index(header):].split('.end method')[0]
assert 'LV7/c;->a(' in original
change(path,original,header+'''
    .locals 0
    invoke-static {}, Lquick/Ota;->auto()V
    sget-object p0, Lm5/B;->a:Lm5/B;
    return-object p0
''')
path=smali/'C8/B.smali'
body=path.read_text(encoding='utf-8').split('const-string v2, "appVersion"')[1]
original=body[body.index(':cond_8\n    sget-object'):].split('goto :goto_6')[0]
assert 'invoke-interface {v4, v0}, LV/X;->setValue' in original
change(path,original,''' :cond_8
    invoke-static {}, Lquick/Ota;->show()V
    ''')
change(root/'res/values/strings.xml','name="app_name">HDrezka TV<','name="app_name">HDrezka TV+<')
change(root/'res/values/strings.xml','Watch your favorites or scheduled movies bookmarked earlier','Hold OK on a poster to remove it from this folder')
change(root/'res/values-ru/strings.xml','Смотрите избранные и отложенные картины, сохраненные ранее','Удерживайте ОК на постере, чтобы убрать фильм из этой папки')
(root/'res/drawable/quick_banner.xml').write_text('''<layer-list xmlns:android="http://schemas.android.com/apk/res/android">
    <item android:drawable="@mipmap/app_banner"/>
    <item android:gravity="right|top" android:width="25dp" android:height="25dp" android:top="3dp" android:right="3dp">
        <shape android:shape="oval"><solid android:color="#008DB5"/></shape>
    </item>
    <item android:gravity="right|top" android:width="15dp" android:height="3dp" android:top="14dp" android:right="8dp" android:drawable="@android:color/white"/>
    <item android:gravity="right|top" android:width="3dp" android:height="15dp" android:top="8dp" android:right="14dp" android:drawable="@android:color/white"/>
</layer-list>''',encoding='utf-8')

hook='invoke-virtual {p0, p1}, Lru/astroapps/hdrezka/MainActivity;->u(Landroid/os/Bundle;)V'
change(smali/'ru/astroapps/hdrezka/MainActivity.smali',hook,hook+'''
    invoke-static {p0}, Lquick/Shelf;->attach(Landroid/app/Activity;)V''')
grid='invoke-static/range {v0 .. v9}, Lv8/c;->t(Lm3/c;LC5/k;ILC5/n;LC5/k;Lh0/p;LC5/n;LV/o;II)V'
change(smali/'T8/t.smali',grid,'''move-object/from16 v12, p1
    move-object/from16 v13, p4
    new-instance v14, Lquick/Shelf;
    invoke-direct {v14, v1, v12, v13}, Lquick/Shelf;-><init>(LC5/k;Ld8/a;LT8/s;)V
    move-object v1, v14
    '''+grid)
render='invoke-static {p0, p1, v4, p3, v3}, Lv8/c;->B(Ld8/n;LC5/k;Lh0/p;LV/o;I)V'
change(smali/'v8.1/c.smali',render,'''invoke-static {v4, p1, p0}, Lquick/Shelf;->keys(Lh0/p;LC5/k;Ld8/n;)Lh0/p;
    move-result-object v4
    '''+render)
