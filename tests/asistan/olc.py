"""Bir modeli uydurma defterdeki sorularla ölçer (llama.cpp sunucusu, işlemci). Kullanım: olc.py <ad> <llama-server yolu>"""
import json,os,re,subprocess,sys,time,urllib.request,urllib.parse
ad,sunucu=sys.argv[1:3];kok=os.path.abspath(os.path.join(os.path.dirname(__file__),'../..'));kutu=os.path.join(kok,'olcum-is');os.makedirs(kutu,exist_ok=True)
satir=[l.strip().split('|') for l in open(os.path.join(kok,'tests/asistan/modeller.txt'),encoding='utf-8') if l.startswith(ad+'|')][0]
def al(u):
    with urllib.request.urlopen(urllib.request.Request(u,headers={'User-Agent':'mrnot-olcum'}),timeout=60) as r:return json.load(r)
HF='https://huggingface.co/'
def dosya(depo,kalip):
    f=[x for x in al(HF+'api/models/'+depo+'/tree/main') if x['path'].endswith(kalip) and 'mmproj' not in x['path']];return f[0] if f else None
if satir[1]:depo,f=satir[1],dosya(satir[1],satir[2])
else:
    depo=f=None
    for m in al(HF+'api/models?'+urllib.parse.urlencode({'search':satir[2],'filter':'gguf','sort':'downloads','limit':20})):
        if re.search('(?i)thinking|ablit|uncensored|base',m['id']):continue
        f=dosya(m['id'],satir[3])
        if f:depo=m['id'];break
bilgi=al(HF+'api/models/'+depo);lisans=[t for t in bilgi.get('tags',[]) if t.startswith('license:')]
print('model',depo,f['path'],round(f['size']/1e6),'MB',lisans,flush=True)
yol=os.path.join(kutu,'model.gguf');subprocess.run(['curl','-sfL','--retry','3','-o',yol,HF+depo+'/resolve/main/'+f['path']],check=True)
p=subprocess.Popen([sunucu,'-m',yol,'-c','8192','-t','4','-np','1','--jinja','--port','8080','--no-webui'],stdout=open(kutu+'/sunucu.log','w'),stderr=subprocess.STDOUT)
for i in range(120):
    try:
        if al('http://127.0.0.1:8080/health').get('status')=='ok':break
    except Exception:time.sleep(2)
S={'type':'string'}
def nesne(**k):return {'type':'object','properties':k,'required':list(k),'additionalProperties':False}
def dizi(x,n):return {'type':'array','items':x,'maxItems':n}
def bicim(r):
    if '"sozcukler"' in r:return nesne(sozcukler=dizi(S,10))
    if '"maddeler"' in r:return nesne(maddeler=dizi(S,5))
    if '"metin":"..."' in r:return nesne(metin=S)
    if '"gorevler"' in r:return nesne(gorevler=dizi(nesne(baslik=S,gun=S,saat=S),10))
    return nesne(alinti=dizi(nesne(kaynak=S,metin=S),6),durum={'enum':['cevap','yok']},cevap=S)
cevap=open(kutu+'/cevaplar.jsonl','w',encoding='utf-8');sure=[];giris=cikis=0;setler=['sorular.txt','sorular2.txt','sorular3.txt'];sonuc={}
def puan(s):
    e=dict(os.environ,CEVAPLAR=kutu,SORULAR=s,SECENEK='-Dtelefonda=true');r=subprocess.run(['sh',kok+'/tests/jvm/calistir.sh','AskScore'],env=e,capture_output=True,text=True)
    if r.returncode:print(r.stderr[-1500:],flush=True);sys.exit(1)
    return r.stdout
for s in setler:
    for tur in range(5):
        sonuc[s]=puan(s);ist=[json.loads(l) for l in open(kutu+'/istekler.jsonl',encoding='utf-8')]
        if not ist:break
        for x in ist:
            t=time.time();g={'messages':[{'role':'system','content':x['kurallar']},{'role':'user','content':x['girdi']}],'temperature':0,'max_tokens':900,'cache_prompt':True,'chat_template_kwargs':{'enable_thinking':False},'response_format':{'type':'json_schema','json_schema':{'name':'c','schema':bicim(x['kurallar'])}}}
            try:
                r=json.load(urllib.request.urlopen(urllib.request.Request('http://127.0.0.1:8080/v1/chat/completions',json.dumps(g).encode(),{'Content-Type':'application/json'}),timeout=600))
                m=r['choices'][0]['message']['content'] or '';giris+=r['usage']['prompt_tokens'];cikis+=r['usage']['completion_tokens']
            except Exception as e:m='';print('HATA',e,flush=True)
            sure.append(time.time()-t);cevap.write(json.dumps({'no':x['no'],'cevap':m},ensure_ascii=False)+'\n');cevap.flush()
        print(s,'tur',tur,len(ist),'istek',round(sum(sure)),'sn',flush=True)
bellek=int(re.search(r'VmHWM:\s+(\d+)',open(f'/proc/{p.pid}/status').read()).group(1))//1024;p.terminate()
os.makedirs(kok+'/olcum',exist_ok=True);sure.sort()
with open(f'{kok}/olcum/{ad}.txt','w',encoding='utf-8') as o:
    o.write(f"{ad}: {depo} {f['path']} {round(f['size']/1e6)} MB {lisans}\nistek {len(sure)}, ortalama giriş {giris//max(1,len(sure))} çıkış {cikis//max(1,len(sure))} birim, ortanca {sure[len(sure)//2]:.1f} sn, en uzun {sure[-1]:.0f} sn (GitHub sunucusu, 4 işlemci), bellek {bellek} MB\n\n")
    for s in setler:o.write('== '+s+'\n'+sonuc[s]+'\n')
