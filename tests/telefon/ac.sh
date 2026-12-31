#!/bin/bash
# GitHub sunucusunda sanal telefon açar. BELLEK: MB. HIZLI=1: önce sunucu işlemcisinin bütün komutlarıyla dener (model için gerekli).
set -e
echo 'KERNEL=="kvm", GROUP="kvm", MODE="0666", OPTIONS+="static_node=kvm"' | sudo tee /etc/udev/rules.d/99-kvm4all.rules > /dev/null
sudo udevadm control --reload-rules && sudo udevadm trigger --name-match=kvm
B="$ANDROID_HOME/cmdline-tools/latest/bin"; I="system-images;android-35;google_apis;x86_64"; A="$ANDROID_HOME/platform-tools/adb"
yes | "$B/sdkmanager" platform-tools emulator "$I" > /dev/null || true
export ANDROID_AVD_HOME="$HOME/.android/avd"; mkdir -p "$ANDROID_AVD_HOME"
echo no | "$B/avdmanager" create avd -n t -k "$I" -d pixel_6; echo 'disk.dataPartition.size=12G' >> "$ANDROID_AVD_HOME/t.avd/config.ini"
ac() {
  nohup "$ANDROID_HOME/emulator/emulator" -avd t -no-window -no-snapshot -no-boot-anim -camera-back virtualscene -camera-front none -gpu swiftshader_indirect -cores 4 -memory "${BELLEK:-4096}" -partition-size 12288 -timezone Europe/Istanbul "$@" > emulator.log 2>&1 & P=$!
  for i in $(seq 60); do [ "$($A shell getprop sys.boot_completed 2>/dev/null | tr -d '\r')" = 1 ] && return 0; kill -0 $P 2>/dev/null || return 1; sleep 3; done; return 1; }
if [ -n "$HIZLI" ]; then ac -qemu -cpu host || { echo "olağan işlemciyle"; kill $P 2>/dev/null || true; sleep 5; ac; }; else ac; fi
# Galeri denemesi için bir resim; depolama açılıştan biraz sonra hazır olur.
for i in $(seq 40); do $A shell 'mkdir -p /sdcard/Pictures && ls /sdcard/Pictures' > /dev/null 2>&1 && break; sleep 3; done
for i in 1 2 3 4 5; do $A push store/tanitim-1024x500.png /sdcard/Pictures/ornek.png && break; sleep 4; done
$A shell am broadcast -a android.intent.action.MEDIA_SCANNER_SCAN_FILE -d file:///sdcard/Pictures/ornek.png || true
$A shell 'grep MemTotal /proc/meminfo; df -h /data | tail -1'
