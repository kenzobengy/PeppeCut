#!/bin/bash
mkdir -p esiti
adb install -r app/build/outputs/apk/debug/*.apk; adb install -r app/build/outputs/apk/androidTest/debug/*.apk
adb shell pm grant it.peppecut android.permission.POST_NOTIFICATIONS
for x in READ_EXTERNAL_STORAGE READ_MEDIA_VIDEO READ_MEDIA_IMAGES READ_MEDIA_AUDIO; do adb shell pm grant it.peppecut android.permission.$x 2>/dev/null; done
adb shell settings put secure immersive_mode_confirmations confirmed
adb shell cmd overlay enable com.android.internal.systemui.navbar.threebutton; sleep 2
adb logcat -c
P="it.peppecut.test/it.peppecut.Prova"
prova(){ timeout 600 adb shell am instrument -w -e solo $1 $P > esiti/$1.txt 2>&1; }
if git log -1 --format=%s | grep -q rapida; then adb shell wm size 1080x2340; adb shell wm density 420; sleep 4; prova nuove
else
prova motore
adb shell wm size 1080x2340; adb shell wm density 420; sleep 4; prova telefono
if [ "$1" != 30 ]; then
adb shell wm size 1600x2560; adb shell wm density 320; sleep 4; prova tabletverticale
adb shell wm size 2560x1600; sleep 4; prova tablet
adb shell wm size 2340x1080; adb shell wm density 420; sleep 4; prova telefonogirato
fi
fi
adb root; sleep 3; adb shell ls -laR /sdcard/Android/data/it.peppecut > esiti/ls.txt; adb pull /sdcard/Android/data/it.peppecut/files/prove esiti/ 
adb logcat -d -v time | grep -v AppsFilter | grep -iE 'PROVA|AndroidRuntime|FATAL|GLConsumer|Codec|OMX|C2|BufferQueue|SurfaceTexture|EGL|goldfish|gralloc' | grep -E 'PROVA|AndroidRuntime|FATAL' | tail -500 > esiti/log.txt
adb logcat -b crash -d -v time | tail -300 > esiti/crash.txt; adb logcat -d -v time | grep -E 'F/DEBUG|F/libc|MPEG4Writer|MediaMuxer|ActivityManager.*peppecut' | tail -200 >> esiti/crash.txt
true
