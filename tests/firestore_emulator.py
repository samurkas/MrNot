import base64, json, time, urllib.request as req, urllib.error, uuid
project='demo-mrnot'
base='http://127.0.0.1:8182/v1/projects/'+project+'/databases/(default)/documents'
alice,bob,eve='alice','bob','eve'
def b64(v):return base64.urlsafe_b64encode(json.dumps(v).encode()).decode().rstrip('=')
def token(uid):
 n=int(time.time());return b64({'alg':'none','typ':'JWT'})+'.'+b64({'aud':project,'iss':'https://securetoken.google.com/'+project,'sub':uid,'user_id':uid,'iat':n,'exp':n+3600,'firebase':{'sign_in_provider':'google.com'}})+'.'
def call(uid,method,url,payload=None,want=200):
 r=req.Request(url,method=method,data=None if payload is None else json.dumps(payload).encode(),headers={'Authorization':'Bearer '+token(uid),'Content-Type':'application/json'})
 try:
  with req.urlopen(r) as res:status=res.status; data=res.read()
 except urllib.error.HTTPError as e:status=e.code;data=e.read()
 assert status==want,(uid,method,url,status,data[:500],want)
 return json.loads(data or b'{}')
def val(s):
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
tm={'owner':alice,'name':'Tasarım','members':[alice]}
put(alice,t,tm);call(eve,'GET',base+'/'+t,want=403)
tm['members']=[alice,bob];put(bob,t,tm,403);put(alice,t,tm)
call(bob,'GET',base+'/'+t)
def list_teams(uid,scope):
 return call(uid,'POST',base+':runQuery',{'structuredQuery':{'from':[{'collectionId':'teams'}],'where':{'fieldFilter':{'field':{'fieldPath':'members'},'op':'ARRAY_CONTAINS','value':val(scope)}}}},200 if scope==uid else 403)
assert any(row.get('document',{}).get('name','').endswith(t) for row in list_teams(bob,bob))
list_teams(eve,bob)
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
call(eve,'GET',base+'/'+p,want=403);tm['members']=[alice];put(alice,t,tm)
call(bob,'GET',base+'/'+n,want=403);put(bob,p+'/votes/bob',{'choice':0},403)
call(eve,'GET',base+'/users/alice/records/n',want=403)
print('PASS: authenticated team create, invitations, shared note, marking, comments, edit ownership, poll voting and revocation')
