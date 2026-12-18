"""Emulator-only fixture. No HTTP request is made by the bookmark service. Never distribute fixture.apk."""
from pathlib import Path
import subprocess,re,sys

root=Path("decoded/smali")
router=root/"A8/d.smali"
service=root/"m8.1/p.1.smali"
reply=root/"QuickReply.smali"
assert not reply.exists()
original={f:f.read_bytes() for f in (router,service)}
def method(text, name, body):
    result,count=re.subn(r'(?ms)(^\.method public final '+name+r'\([^\n]*\n).*?^\.end method',
        lambda m:m[1]+body+'\n.end method',text)
    assert count==1
    return result
try:
    reply.write_text('''.class public final LQuickReply;
.super Ljava/lang/Object;
.implements Ljava/lang/Runnable;
.field public callback:Lq5/c;
.field public result:Ljava/lang/Object;
.method public constructor <init>(Lq5/c;Ljava/lang/Object;)V
    .locals 0
    invoke-direct {p0}, Ljava/lang/Object;-><init>()V
    iput-object p1,p0,LQuickReply;->callback:Lq5/c;
    iput-object p2,p0,LQuickReply;->result:Ljava/lang/Object;
    return-void
.end method
.method public run()V
    .locals 3
    iget-object v0,p0,LQuickReply;->callback:Lq5/c;
    iget-object v1,p0,LQuickReply;->result:Ljava/lang/Object;
    new-instance v2,Lm5/o;
    invoke-direct {v2,v1},Lm5/o;-><init>(Ljava/lang/Object;)V
    invoke-interface {v0,v2},Lq5/c;->u(Ljava/lang/Object;)V
    return-void
.end method
''',encoding='utf-8')
    s=router.read_text(encoding="utf-8")
    router.write_text(s.replace('packed-switch v1, :pswitch_data_0','const/16 v1, 0xe\n    packed-switch v1, :pswitch_data_0'),encoding='utf-8')
    data=service.read_text(encoding='utf-8').replace('# instance fields','.field private static removed:I\n\n# instance fields')
    data=method(data,'b','''
    .locals 10
    new-instance v0, Ld8/a;
    const/4 v1, 0
    const-string v2, "301"
    const-string v3, "Посмотреть позже"
    const-string v4, "3"
    sget v8, Lm8/p;->removed:I
    if-eqz v8, :original
    const-string v4, "2"
    :original
    const-string v5, "/test/"
    const/4 v6, 0
    const/4 v7, 0
    invoke-direct/range {v0 .. v7}, Ld8/a;-><init>(ILjava/lang/String;Ljava/lang/String;Ljava/lang/String;Ljava/lang/String;ZZ)V
    invoke-static {v0}, Ljava/util/Collections;->singletonList(Ljava/lang/Object;)Ljava/util/List;
    move-result-object v0
    return-object v0
''')
    page='''
    .locals 13
    new-instance v10, Ljava/util/ArrayList;
    invoke-direct {v10}, Ljava/util/ArrayList;-><init>()V
    sget v11, Lm8/p;->removed:I
'''
    for n,name in enumerate(["Северный ветер","Дальний берег","Тихий океан"],1):
        page+=f'''
    const/16 v1, {n}
    if-eq v1, v11, :skip{n}
    new-instance v0, Ld8/n;
    const-string v2, "https://example.invalid/{n}.html"
    const-string v3, ""
    const-string v4, "{name}"
    const-string v5, "Тестовый фильм"
    const/4 v6, 0
    const/4 v7, 0
    const/4 v8, 0
    const/4 v9, 0
    invoke-direct/range {{v0 .. v9}}, Ld8/n;-><init>(ILjava/lang/String;Ljava/lang/String;Ljava/lang/String;Ljava/lang/String;Ljava/lang/String;Ljava/lang/String;ZZ)V
    invoke-virtual {{v10,v0}}, Ljava/util/ArrayList;->add(Ljava/lang/Object;)Z
    :skip{n}
'''
    data=method(data,'c',page+'''
    new-instance v1, Lru/astroapps/hdrezka/network/model/MoviePageResponse;
    const/4 v2, 0
    invoke-direct {v1,v10,v2,v2}, Lru/astroapps/hdrezka/network/model/MoviePageResponse;-><init>(Ljava/util/List;Ljava/lang/Integer;Ljava/lang/Integer;)V
    return-object v1
''')
    data=method(data,'d','''
    .locals 5
    const-string v0, "QuickFixture"
    invoke-static {p1}, Ljava/lang/String;->valueOf(I)Ljava/lang/String;
    move-result-object v1
    invoke-static {v0,v1}, Landroid/util/Log;->i(Ljava/lang/String;Ljava/lang/String;)I
    const-string v1, "301"
    invoke-virtual {v1,p3}, Ljava/lang/String;->equals(Ljava/lang/Object;)Z
    move-result v1
    if-eqz v1, :error
    const/4 v1, 3
    if-eq v1, p1, :error
    sput p1, Lm8/p;->removed:I
    sget-object v0, Ljava/lang/Boolean;->TRUE:Ljava/lang/Boolean;
    goto :reply
    :error
    const-string v0, "Fixture: offline"
    invoke-static {v0}, LU1/X;->u(Ljava/lang/String;)Lm5/n;
    move-result-object v0
    :reply
    new-instance v1, LQuickReply;
    invoke-direct {v1,p4,v0},LQuickReply;-><init>(Lq5/c;Ljava/lang/Object;)V
    new-instance v2,Landroid/os/Handler;
    invoke-static {},Landroid/os/Looper;->getMainLooper()Landroid/os/Looper;
    move-result-object v0
    invoke-direct {v2,v0},Landroid/os/Handler;-><init>(Landroid/os/Looper;)V
    const-wide/16 v3, 750
    invoke-virtual {v2,v1,v3,v4},Landroid/os/Handler;->postDelayed(Ljava/lang/Runnable;J)Z
    sget-object v0,Lr5/a;->k:Lr5/a;
    return-object v0
''')
    service.write_text(data,encoding='utf-8')
    subprocess.run(['java','-jar','apktool.jar','b','-p','framework','decoded','-o','fixture-unsigned.apk'],check=True)
finally:
    reply.unlink(missing_ok=True)
    for f,body in original.items():f.write_bytes(body)
