#!/bin/sh
# Defter mantığını Android SDK olmadan dener. ANDROID_JAR: android-all jar dosyası (Maven Central, org.robolectric:android-all).
set -e
kok=$(cd "$(dirname "$0")/../.." && pwd); cikti=${CIKTI:-$(mktemp -d)}; J=$kok/app/src/main/java/app/katman/notes
: "${ANDROID_JAR:?ANDROID_JAR ayarlanmalı}"
javac -nowarn -encoding UTF-8 -cp "$ANDROID_JAR" -d "$cikti" $(find "$kok/tests/jvm" -name '*.java') $J/DeskStore.java $J/Repeat.java $J/Trash.java $J/Backup.java $J/BackupZip.java $J/Media.java $J/Drawing.java $J/Cards.java $J/PdfPages.java $J/PdfWrite.java $J/SmartTask.java $J/SmartDate.java $J/NoteTasks.java $J/PlanTalk.java $J/Dil.java $J/DateEn.java $J/PlanEn.java $J/SmartEn.java $J/ReminderPlan.java $J/Rating.java $J/AccountGate.java $(ls $J/Ask*.java)
java $SECENEK ${CEVAPLAR:+-Dcevaplar=$CEVAPLAR} ${SORULAR:+-Dsorular=$SORULAR} -Dmodel="$kok/app/src/main/assets/akilli-gorev.bin" -Dsesplan="$kok/tests/sesplan" -Dasistan="$kok/tests/asistan" -Dnotlar="$kok/tests/${NOTLAR:-notlar.txt}" -Dstdout.encoding=UTF-8 -Dstderr.encoding=UTF-8 -Dfile.encoding=UTF-8 -cp "$cikti:$ANDROID_JAR" "app.katman.notes.${1:-StoreTest}" 
