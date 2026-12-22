#!/bin/bash
mkdir -p esiti
adb install -r app/build/outputs/apk/debug/*.apk; adb install -r app/build/outputs/apk/androidTest/debug/*.apk
adb shell pm grant it.peppecut android.permission.POST_NOTIFICATIONS
adb logcat -c
P="it.peppecut.test/it.peppecut.Prova"
prova(){ timeout 600 adb shell am instrument -w -e solo $1 $P > esiti/$1.txt 2>&1; }
prova motore
adb shell wm size 1080x2340; adb shell wm density 420; sleep 4; prova telefono
adb shell ls -laR /sdcard/Android/data/it.peppecut > esiti/ls.txt; adb pull /sdcard/Android/data/it.peppecut/files/prove esiti/ 
adb logcat -d -v time | grep -v AppsFilter | grep -iE 'PROVA|AndroidRuntime|FATAL|GLConsumer|Codec|OMX|C2|BufferQueue|SurfaceTexture|EGL|goldfish|gralloc' | head -1500 > esiti/log.txt
true
