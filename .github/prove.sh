#!/bin/bash
mkdir -p esiti
adb install -r app/build/outputs/apk/debug/*.apk; adb install -r app/build/outputs/apk/androidTest/debug/*.apk
adb shell pm grant it.peppecut android.permission.POST_NOTIFICATIONS
adb logcat -c
P="it.peppecut.test/it.peppecut.Prova"
prova(){ timeout 900 adb shell am instrument -w -e solo $1 $P > esiti/$1.txt 2>&1; }
prova motore
adb shell wm size 1080x2340; adb shell wm density 420; sleep 4; prova telefono
adb shell wm size 1600x2560; adb shell wm density 320; sleep 4; prova tabletverticale
adb shell wm size 2560x1600; sleep 4; prova tablet
adb shell wm size 2340x1080; adb shell wm density 420; sleep 4; prova telefonogirato
adb pull /sdcard/Android/data/it.peppecut/files/prove esiti/ 
adb logcat -d -v time | grep -E "PROVA|AndroidRuntime|FATAL|peppecut|GLConsumer|MediaCodec.*rror" | tail -400 > esiti/log.txt
true
