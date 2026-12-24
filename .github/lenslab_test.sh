#!/usr/bin/env bash
# Lens Lab on a virtual phone (Android 13, so AGSL runs): screenshots of the lens at rest, held,
# in slow motion (1/20 speed, to catch frames in the middle of a move), dragged, dark and light,
# Hebrew (right to left, as on the iPhone screenshots) and English. Results in lens-result.txt.
set -u
PKG=com.galeria.lenslab
ACT=$PKG/.MainActivity
R=lens-result.txt
mkdir -p lshots
: > $R
for i in 1 2 3 4 5 6; do adb wait-for-device; adb shell true >/dev/null 2>&1 && break; sleep 5; done
adb shell settings put global hide_error_dialogs 1 >/dev/null 2>&1 || true
timeout 300 adb install -r apk/LensLab.apk 2>&1 | tail -1 | tee -a $R
for p in READ_EXTERNAL_STORAGE READ_MEDIA_IMAGES; do adb shell pm grant $PKG android.permission.$p >/dev/null 2>&1 || true; done
adb shell mkdir -p /sdcard/DCIM/Camera
for f in testphotos/*.jpg; do
  b=$(basename "$f")
  adb push "$f" /sdcard/DCIM/Camera/$b >/dev/null
  adb shell am broadcast -a android.intent.action.MEDIA_SCANNER_SCAN_FILE -d file:///sdcard/DCIM/Camera/$b >/dev/null
done
sleep 6

shot() { adb exec-out screencap -p > lshots/$1.png; echo "shot $1" >> $R; }
start() {
  adb logcat -c
  adb shell am start -S -W -n $ACT --ez stats false "$@" >/dev/null 2>&1
  sleep 5
  G=$(adb logcat -d -s LensLab:I | grep "geom bar=" | tail -1)
  echo "$G" >> $R
  T0=$(echo "$G" | sed -n 's/.*tab0=\([0-9]*\).*/\1/p')
  T1=$(echo "$G" | sed -n 's/.*tab1=\([0-9]*\).*/\1/p')
  CY=$(echo "$G" | sed -n 's/.*cy=\([0-9]*\).*/\1/p')
  if [ -z "$T0" ]; then T0=0; T1=0; CY=0; echo "no geometry line" >> $R; fi
}
down() { adb shell input motionevent DOWN $1 $CY; }
move() { adb shell input motionevent MOVE $1 $CY; }
up() { adb shell input motionevent UP $1 $CY; }

# ---- Dark, Hebrew: the iPhone screenshots' setting ----
adb shell cmd uimode night yes >/dev/null 2>&1
start --es lang he --ei tab 1
shot 01_he_dark_rest_collections
down $T0; sleep 1.5; shot 02_he_dark_hold_library
up $T0; sleep 2; shot 03_he_dark_rest_library
down $T1; sleep 1.5; shot 04_he_dark_hold_collections
up $T1; sleep 2

# White headings right above the bar (as in the iPhone shots): scroll Collections a little.
start --es lang he --ei tab 1
adb shell input swipe 540 1500 540 1180 900; sleep 1.5
shot 04b_he_heading_rest
down $T0; sleep 1.5; shot 04c_he_heading_hold_library; up $T0; sleep 2
start --es lang he --ei tab 1 --ef timescale 0.05
adb shell input swipe 540 1500 540 1180 900; sleep 1.5
down $T0; up $T0
for i in 01 02 03 04 05 06 07 08; do shot 04d_he_heading_slow_$i; sleep 0.45; done

# Slow motion (1/20 speed): tap Library and photograph the trip.
start --es lang he --ei tab 1 --ef timescale 0.05
down $T0; up $T0
for i in 01 02 03 04 05 06 07 08 09 10 11 12; do shot 05_he_slow_$i; sleep 0.35; done
sleep 4; shot 05_he_slow_end

# Drag from Library to Collections in steps, photographed half-way while still held.
start --es lang he --ei tab 0
STEPS=8
down $T0; sleep 0.6
for s in $(seq 1 $STEPS); do
  X=$(( T0 + (T1 - T0) * s / STEPS ))
  move $X
  if [ $s -eq $((STEPS / 2)) ]; then shot 06_he_drag_half; fi
done
sleep 0.8; shot 07_he_drag_end_held
up $T1; sleep 2; shot 08_he_after_drag

# Dragged past the end: rubber band.
down $T1; sleep 0.5; move $(( T1 + (T1 - T0) )); sleep 0.6; shot 09_he_rubber; up $T1; sleep 1.5

# ---- Light ----
adb shell cmd uimode night no >/dev/null 2>&1
start --es lang he --ei tab 1
shot 10_he_light_rest
down $T0; sleep 1.5; shot 11_he_light_hold; up $T0; sleep 1.5
start --es lang he --ei tab 0
shot 12_he_light_library_rest
down $T1; sleep 1.5; shot 13_he_light_library_hold; up $T1; sleep 1.5

# ---- English, left to right, dark ----
adb shell cmd uimode night yes >/dev/null 2>&1
start --es lang en --ei tab 0
shot 14_en_dark_rest
down $T1; sleep 1.5; shot 15_en_dark_hold; up $T1; sleep 1.5

# ---- The panel (diagnostics) ----
start --es lang he --ei tab 0 --ez panel true
shot 16_panel

adb logcat -d -s LensLab:* AndroidRuntime:E > lshots/logcat.txt 2>/dev/null
adb shell dumpsys gfxinfo $PKG | head -30 >> $R
if grep -q "AGSL failed" lshots/logcat.txt; then echo "AGSL: FAILED" >> $R; grep "AGSL failed" lshots/logcat.txt >> $R; fi
if grep -q "FATAL EXCEPTION" lshots/logcat.txt; then
  echo "RESULT: FAIL (crash)" >> $R
  grep -A20 "FATAL EXCEPTION" lshots/logcat.txt >> $R
elif grep -q "agsl=true" $R; then
  echo "RESULT: PASS" >> $R
else
  echo "RESULT: FAIL (no AGSL or no geometry)" >> $R
fi
exit 0
