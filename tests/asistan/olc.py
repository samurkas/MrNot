"""Bir modeli uydurma defterdeki sorularla ölçer (llama.cpp sunucusu, işlemci). Kullanım: olc.py <ad> <llama-server yolu> <soru dosyası> <dilim> <dilim sayısı>"""
import json,os,re,subprocess,sys,time,urllib.request,urllib.parse
ad,sunucu,seti,dilim,dilimler=sys.argv[1:6];bitis=time.time()+100*60;kok=os.path.abspath(os.path.join(os.path.dirname(__file__),'../..'));kutu=os.path.join(kok,'olcum-is');os.makedirs(kutu,exist_ok=True)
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
print('model',depo,bilgi.get('sha'),f['path'],f['size'],(f.get('lfs') or {}).get('oid'),lisans,flush=True)
yol=os.path.join(kutu,'model.gguf');subprocess.run(['curl','-sfL','--retry','3','-o',yol,HF+depo+'/resolve/main/'+f['path']],check=True)
p=subprocess.Popen([sunucu,'-m',yol,'-c','6144','-t','4','-np','1','--jinja','--port','8080','--no-webui'],stdout=open(kutu+'/sunucu.log','w'),stderr=subprocess.STDOUT)
for i in range(120):
    try:
        if al('http://127.0.0.1:8080/health').get('status')=='ok':break
    except Exception:time.sleep(2)
BICIM=open(os.path.join(kok,'app/src/main/assets/asistan.gbnf'),encoding='utf-8').read()   # telefondakiyle aynı dosya
# 4. alan "telefon" ise istek, uygulamanın kurduğu metnin aynısıyla gönderilir (AskPack'teki işaretler); değilse modelin kendi şablonuyla.
ham=len(satir)>3 and satir[3]=='telefon'
if ham:
    j=open(os.path.join(kok,'app/src/main/java/app/katman/notes/AskPack.java'),encoding='utf-8').read();BAS,ORTA,SON=[json.loads('"'+re.search(k+r'="((?:[^"\\]|\\.)*)"',j).group(1)+'"') for k in ('HEAD','MID','TAIL')];print('işaretler',[BAS,ORTA,SON],flush=True)
cevap=open(kutu+'/cevaplar.jsonl','w',encoding='utf-8');sure=[];giris=cikis=0;setler=[seti];sonuc={}
def puan(s):
    e=dict(os.environ,CEVAPLAR=kutu,SORULAR=s,SECENEK=f'-Ddilim={dilim} -Ddilimler={dilimler}');r=subprocess.run(['sh',kok+'/tests/jvm/calistir.sh','CardScore' if 'kart' in s else 'AskScore'],env=e,capture_output=True,text=True)
    if r.returncode:print(r.stderr[-1500:],flush=True);sys.exit(1)
    return r.stdout
for s in setler:
    for tur in range(5):
        sonuc[s]=puan(s);ist=[json.loads(l) for l in open(kutu+'/istekler.jsonl',encoding='utf-8')]
        if not ist:break
        for x in ist:
            if time.time()>bitis:break
            t=time.time();g={'messages':[{'role':'system','content':x['kurallar']},{'role':'user','content':x['girdi']}],'temperature':0,'max_tokens':1000 if x['is'].startswith('kart') else 700,'cache_prompt':True,'chat_template_kwargs':{'enable_thinking':False},'grammar':BICIM+'\nroot ::= '+x['is']+'\n'}
            yer='/v1/chat/completions'
            if ham:yer='/completion';g={'prompt':BAS+x['kurallar']+ORTA+x['girdi']+SON,'temperature':0,'n_predict':1000 if x['is'].startswith('kart') else 700,'cache_prompt':True,'grammar':g['grammar']}
            try:
                r=json.load(urllib.request.urlopen(urllib.request.Request('http://127.0.0.1:8080'+yer,json.dumps(g).encode(),{'Content-Type':'application/json'}),timeout=600))
                m=r['content'] if ham else r['choices'][0]['message']['content'] or '';giris+=r['tokens_evaluated'] if ham else r['usage']['prompt_tokens'];cikis+=r['tokens_predicted'] if ham else r['usage']['completion_tokens']
            except Exception as e:m='';print('HATA',e,flush=True)
            sure.append(time.time()-t);cevap.write(json.dumps({'no':x['no'],'cevap':m},ensure_ascii=False)+'\n');cevap.flush()
        print(s,'tur',tur,len(ist),'istek',round(sum(sure)),'sn',flush=True)
        if time.time()>bitis:sonuc[s]='SÜRE BİTTİ, yarım sonuç\n'+puan(s);break
bellek=int(re.search(r'VmHWM:\s+(\d+)',open(f'/proc/{p.pid}/status').read()).group(1))//1024;p.terminate()
os.makedirs(kok+'/olcum',exist_ok=True);sure.sort()
with open(f'{kok}/olcum/{ad}-{seti[:-4]}-{dilim}.txt','w',encoding='utf-8') as o:
    o.write(f"{ad}: {depo} {f['path']} {f['size']} bayt {(f.get('lfs') or {}).get('oid')} sürüm {bilgi.get('sha')} {lisans}\nistek {len(sure)}, ortalama giriş {giris//max(1,len(sure))} çıkış {cikis//max(1,len(sure))} birim, ortanca {sure[len(sure)//2]:.1f} sn, en uzun {sure[-1]:.0f} sn (GitHub sunucusu, 4 işlemci), bellek {bellek} MB\n\n")
    for s in setler:o.write('== '+s+'\n'+sonuc[s]+'\n')
