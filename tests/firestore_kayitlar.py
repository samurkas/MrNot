# Kişisel defter kayıtlarının kural testi. Emülatör 8182 portunda, proje demo-mrnot.
import base64, json, time, urllib.request as req, urllib.error, uuid
P='demo-mrnot';B='http://127.0.0.1:8182/v1/projects/'+P+'/databases/(default)/documents'
b64=lambda v:base64.urlsafe_b64encode(json.dumps(v).encode()).decode().rstrip('=')
def token(u):
 n=int(time.time());return b64({'alg':'none','typ':'JWT'})+'.'+b64({'aud':P,'iss':'https://securetoken.google.com/'+P,'sub':u,'user_id':u,'iat':n,'exp':n+3600,'firebase':{'sign_in_provider':'google.com'}})+'.'
def val(v):
 if isinstance(v,bool):return {'booleanValue':v}
 if isinstance(v,int):return {'integerValue':str(v)}
 if isinstance(v,list):return {'arrayValue':{'values':[val(x) for x in v]}}
 return {'stringValue':v}
sayi=0
def put(ad,d,want,u='ali',owner='ali'):
 global sayi
 r=req.Request(B+':commit',method='POST',data=json.dumps({'writes':[{'update':{'name':B.split('/v1/')[1]+'/users/'+owner+'/records/'+d['id'],'fields':{k:val(v) for k,v in d.items()}}}]}).encode(),headers={'Authorization':'Bearer '+token(u),'Content-Type':'application/json'})
 try:s=req.urlopen(r).status
 except urllib.error.HTTPError as e:s=e.code
 assert s==want,(ad,'beklenen',want,'gelen',s);sayi+=1
def rid():return uuid.uuid4().hex
gorev=lambda **k:{'kind':'tasks','id':rid(),'created':1,'updated':2,'title':'Spor','day':'2027-01-05','priority':1,'done':False,**k}
notu=lambda **k:{'kind':'notes','id':rid(),'created':1,'updated':2,'title':'','body':'','tag':'Genel','color':0,'pin':False,**k}
put('1.7.0 görevi',gorev(completedAt=0),200);put('1.7.0 notu',notu(title='x'),200)
for r in ['daily','weekdays','weekly','monthly-01','monthly-31']:put('tekrar '+r,gorev(repeat=r),200)
for r in ['','yearly','monthly','monthly-32','monthly-0','dailyx',5,True]:put('geçersiz tekrar '+str(r),gorev(repeat=r),403)
put('çizimli not',notu(draw='[{"v":1,"s":[]}]'),200);put('en büyük çizim',notu(draw='a'*200000,body='ş'*160000),200)
put('çok büyük çizim',notu(draw='a'*200001),403);put('metin olmayan çizim',notu(draw=3),403)
put('ekler buluta yazılamaz',notu(files=['x']),403);put('görevde çizim olmaz',gorev(draw='x'),403);put('notta tekrar olmaz',notu(repeat='daily'),403)
put('başkasının defteri',gorev(),403,u='veli')
g=gorev(repeat='weekly');put('ekle',g,200);put('tamamla',{**g,'done':True,'completedAt':5},200);del g['repeat'];put('tekrarı kapat',g,200)
print('GEÇTİ:',sayi,'kural denetimi (tekrar, çizim, eski sürüm kayıtları)')
