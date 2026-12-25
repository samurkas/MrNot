import base64, json, time, urllib.request as req, urllib.error, uuid
project='demo-mrnot'
base='http://127.0.0.1:8182/v1/projects/'+project+'/databases/(default)/documents'
alice,bob,eve='alice','bob','eve'
def b64(v):return base64.urlsafe_b64encode(json.dumps(v).encode()).decode().rstrip('=')
MAIL={alice:'alice@gmail.com',bob:'bob@gmail.com',eve:'eve@gmail.com'}
def token(uid):
 n=int(time.time());return b64({'alg':'none','typ':'JWT'})+'.'+b64({'aud':project,'iss':'https://securetoken.google.com/'+project,'sub':uid,'user_id':uid,'iat':n,'exp':n+3600,'email':MAIL[uid],'email_verified':True,'firebase':{'sign_in_provider':'google.com'}})+'.'
def call(uid,method,url,payload=None,want=200):
 r=req.Request(url,method=method,data=None if payload is None else json.dumps(payload).encode(),headers={'Authorization':'Bearer '+token(uid),'Content-Type':'application/json'})
 try:
  with req.urlopen(r) as res:status=res.status; data=res.read()
 except urllib.error.HTTPError as e:status=e.code;data=e.read()
 assert status==want,(uid,method,url,status,data[:500],want)
 return json.loads(data or b'{}')
def val(s):
 if isinstance(s,dict):return {'mapValue':{'fields':{k:val(v) for k,v in s.items()}}}
 if isinstance(s,list):return {'arrayValue':{'values':[val(x) for x in s]}}
 if isinstance(s,bool):return {'booleanValue':s}
 if isinstance(s,int):return {'integerValue':str(s)}
 return {'stringValue':s}
def put(uid,path,fields,want=200,clock=False):
 doc={'name':base.split('/v1/')[1]+'/'+path,'fields':{k:val(v) for k,v in fields.items()}}
 w={'update':doc}
 if clock:w['updateTransforms']=[{'fieldPath':'time','setToServerValue':'REQUEST_TIME'}]
 return call(uid,'POST',base+':commit',{'writes':[w]},want)
t='teams/'+uuid.uuid4().hex;p=t+'/posts/p';n=t+'/posts/n'
# Ekip oluşturma: sahip tek üye, e-postası joined içinde, davetliler e-postayla.
tm={'owner':alice,'name':'Tasarım','members':[alice],'invited':[MAIL[bob]],'joined':{alice:MAIL[alice]}}
put(alice,t,{**tm,'joined':{alice:'baska@gmail.com'}},403)          # başkasının e-postasıyla kurulamaz
put(alice,t,{**tm,'members':[alice,bob]},403)                        # üyeleri doğrudan ekleyerek kurulamaz
put(alice,t,tm);call(eve,'GET',base+'/'+t,want=403)
def q(uid,field,value,want=200):
 return call(uid,'POST',base+':runQuery',{'structuredQuery':{'from':[{'collectionId':'teams'}],'where':{'fieldFilter':{'field':{'fieldPath':field},'op':'ARRAY_CONTAINS','value':val(value)}}}},want)
# Davetli, davet sorgusunu görebilir; davet edilmeyen göremez.
assert any(r.get('document',{}).get('name','').endswith(t) for r in q(bob,'invited',MAIL[bob]))
q(eve,'invited',MAIL[bob],403)
call(bob,'GET',base+'/'+t)                                           # davetli ekip adını okuyabilir
call(bob,'GET',base+'/'+t+'/posts/x',want=403)                       # ama katılmadan içerik okuyamaz
# Davet edilmeyen kendini ekleyemez.
put(eve,t,{**tm,'members':[alice,eve],'joined':{alice:MAIL[alice],eve:MAIL[eve]}},403)
# Davetli yanlış e-postayla veya başkasını ekleyerek katılamaz.
put(bob,t,{**tm,'members':[alice,bob],'invited':[],'joined':{alice:MAIL[alice],bob:MAIL[eve]}},403)
put(bob,t,{**tm,'members':[alice,bob,eve],'invited':[],'joined':{alice:MAIL[alice],bob:MAIL[bob]}},403)
# Davetli kendi e-postasıyla katılır.
tm={**tm,'members':[alice,bob],'invited':[],'joined':{alice:MAIL[alice],bob:MAIL[bob]}}
put(bob,t,tm)
assert any(r.get('document',{}).get('name','').endswith(t) for r in q(bob,'members',bob))
q(eve,'members',bob,403)
# Üye, yönetici olmadan başkalarını davet edemez; yönetici davet eder.
put(bob,t,{**tm,'invited':[MAIL[eve]]},403)
put(alice,t,{**tm,'invited':[MAIL[eve]]});tm['invited']=[MAIL[eve]]
# Davetli daveti reddedebilir.
put(eve,t,{**tm,'invited':[]});tm['invited']=[]
rep=t+'/reports/r';report={'reporter':bob,'target':'posts/p','reason':'İncelensin'}
put(bob,rep,report,clock=True);call(bob,'GET',base+'/'+rep,want=403)
put(eve,t+'/reports/x',{**report,'reporter':eve},403,True)

po={'by':'Alice','author':alice,'type':'poll','options':['A','B'],'title':'Gün?','body':'','marked':False}
put(alice,p,po,clock=True);call(bob,'GET',base+'/'+p)
put(bob,p+'/votes/bob',{'choice':0});put(bob,p+'/votes/bob',{'choice':1})
put(bob,p+'/votes/alice',{'choice':0},403);put(bob,p+'/votes/bob',{'choice':2},403)
put(alice,n,{**po,'type':'note','body':'Ortak not','options':[]},clock=True)
put(bob,n+'/comments/c',{'by':'Bob','author':bob,'text':'Tamam'},clock=True)
put(bob,n+'/comments/fake',{'by':'Alice','author':alice,'text':'X'},403,True)
call(eve,'GET',base+'/'+n+'/comments/c',want=403)
call(alice,'GET',base+'/'+n+'/comments/c')
def patch(uid,path,key,value,want=200):call(uid,'PATCH',base+'/'+path+'?updateMask.fieldPaths='+key,{'fields':{key:val(value)}},want)
patch(bob,n,'marked',True);patch(bob,n,'body','değişti',403);patch(alice,n,'body','ikinci sürüm')
call(eve,'GET',base+'/'+p,want=403)
put(bob,t,{**tm,'members':[bob],'joined':{bob:MAIL[bob]}},403)       # üye sahibi çıkaramaz
put(bob,t,{**tm,'members':[alice],'joined':{alice:MAIL[alice]}})     # üye ayrılabilir
tm={**tm,'members':[alice],'joined':{alice:MAIL[alice]}}
put(alice,t,{**tm,'invited':[MAIL[bob]]});tm['invited']=[MAIL[bob]]
put(bob,t,{**tm,'members':[alice,bob],'invited':[],'joined':{alice:MAIL[alice],bob:MAIL[bob]}})
put(alice,t,{**tm,'invited':[]});tm['invited']=[]                     # yönetici üyeyi çıkarır (ve daveti temizler)
put(alice,t,tm)
call(bob,'GET',base+'/'+n,want=403);put(bob,p+'/votes/bob',{'choice':0},403)
call(eve,'GET',base+'/users/alice/records/n',want=403)
# Saatli görev: saat isteğe bağlıdır, biçimi SS:DD olmalıdır.
rt='users/alice/records/a';task={'kind':'tasks','id':'a','created':1,'updated':2,'title':'x','day':'2026-12-26','priority':1,'done':False}
put(alice,rt,task);put(alice,rt,{**task,'time':'19:00'});put(alice,rt,task)
for bad in ('24:00','9:00','',7):put(alice,rt,{**task,'time':bad},403)

# Ekip ayarları: yalnızca kurucu adı değiştirir ve ekibi siler.
t2='teams/'+uuid.uuid4().hex;tm2={'owner':alice,'name':'Silinecek','members':[alice,bob],'invited':[],'joined':{alice:MAIL[alice],bob:MAIL[bob]}}
put(alice,t2,{**tm2,'members':[alice],'joined':{alice:MAIL[alice]}});put(alice,t2,tm2)
put(bob,t2,{**tm2,'name':'Bob değiştirdi'},403)
put(alice,t2,{**tm2,'name':'Yeni ad'});tm2['name']='Yeni ad'
put(alice,t2+'/posts/a',{'by':'Alice','author':alice,'type':'poll','options':['X','Y'],'title':'?','body':'','marked':False},clock=True)
put(bob,t2+'/posts/a/votes/bob',{'choice':0})
call(bob,'DELETE',base+'/'+t2+'/posts/a/votes/bob',want=403)          # üye başkasının oyunu silemez... kendi oyu da silinemez
call(alice,'DELETE',base+'/'+t2+'/posts/a/votes/bob')                  # kurucu oyları silebilir
call(alice,'DELETE',base+'/'+t2+'/posts/a')
call(bob,'DELETE',base+'/'+t2,want=403)                                # üye ekibi silemez
call(alice,'DELETE',base+'/'+t2)                                       # kurucu siler
call(bob,'GET',base+'/'+t2,want=403)
print('PASS: e-posta ile davet, otomatik katılma, reddetme, ayrılma, ortak not, işaret, yorum, düzenleme yetkisi, anket, üyelik iptali, ekip adı değiştirme ve ekip silme')
