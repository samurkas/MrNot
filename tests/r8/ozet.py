"""AAB'nin R8 oranlarını ve boyutlarını yazar. Kullanım: ozet.py uygulama.aab deneme.apk"""
import json, os, sys, zipfile
z = zipfile.ZipFile(sys.argv[1]); d = json.loads(z.read('BUNDLE-METADATA/com.android.tools/r8.json'))['stats']
print('oran   ', {k[2:-10]: round(100 - v, 2) for k, v in d.items()})
print('dex    ', sum(i.file_size for i in z.infolist() if i.filename.startswith('base/dex/')))
print('aab    ', os.path.getsize(sys.argv[1]), ' deneme apk ', os.path.getsize(sys.argv[2]))
