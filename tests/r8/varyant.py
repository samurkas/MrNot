"""Derleme öncesi app/build.gradle'ı seçilen varyanta çevirir. Kullanım: varyant.py taban|yeni|recap|kapsiz|robotsuz
taban: 1.9.0 ile aynı kütüphaneler. yeni: Firebase, Credentials ve googleid güncel.
kapsiz: yeni + kütüphanelerin geniş kuralları yok sayılır (yalnızca ölçüm, yayınlanmaz). recap: yeni + en yeni reCAPTCHA ve integrity. robotsuz: yeni + reCAPTCHA paketi çıkarılmış."""
import re, sys, urllib.request
v = sys.argv[1]; p = 'app/build.gradle'; s = open(p).read()
def swap(a, b):
    global s
    assert s.count(a) == 1, a; s = s.replace(a, b)
def newest(group, name):
    x = urllib.request.urlopen(f"https://dl.google.com/dl/android/maven2/{group.replace('.', '/')}/{name}/maven-metadata.xml", timeout=30).read().decode()
    vs = [w for w in re.findall(r'<version>([^<]+)', x) if re.fullmatch(r'[\d.]+', w)]
    print(name, vs[-6:]); return max(vs, key=lambda w: [int(n) for n in w.split('.')])
if v != 'taban':
    swap('firebase-bom:33.16.0', 'firebase-bom:35.3.0')
    s = s.replace('credentials:1.5.0', 'credentials:1.6.0').replace('credentials-play-services-auth:1.5.0', 'credentials-play-services-auth:1.6.0')
    swap('googleid:1.1.1', 'googleid:' + newest('com.google.android.libraries.identity.googleid', 'googleid'))
    swap("compileOptions {", "// Kitaplıkların tanım dosyaları; çalışırken okunmaz.\n    packaging { resources { excludes += '**/*.proto' } }\n    compileOptions {")
if v == 'recap':
    swap("implementation 'androidx.credentials:credentials:", "implementation 'com.google.android.recaptcha:recaptcha:" + newest('com.google.android.recaptcha', 'recaptcha') + "'\n    implementation 'com.google.android.play:integrity:" + newest('com.google.android.play', 'integrity') + "'\n    implementation 'androidx.credentials:credentials:")
if v == 'kapsiz':
    libs = ['com.google.firebase:firebase-auth', 'com.google.android.recaptcha:recaptcha'] + ['com.google.android.gms:play-services-' + n for n in ('auth', 'auth-base', 'auth-api-phone', 'auth-blockstore', 'base', 'basement', 'tasks', 'fido', 'identity-credentials')]
    swap("'proguard-rules.pro' }", "'proguard-rules.pro'\n            optimization.keepRules { " + '; '.join(f"it.ignoreFrom('{l}')" for l in libs) + ' } }')
if v == 'robotsuz':
    swap("implementation 'com.google.firebase:firebase-auth'", "implementation('com.google.firebase:firebase-auth') { exclude group: 'com.google.android.recaptcha' }")
    open('app/proguard-rules.pro', 'a').write('\n-dontwarn com.google.android.recaptcha.**\n')
open('app/proguard-rules.pro', 'a').write('\n-printconfiguration r8-kurallar.txt\n')
open(p, 'w').write(s); print(s[s.index('dependencies'):])
