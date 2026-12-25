#!/usr/bin/env python3
"""Close shots of Photos' glass over a full library (Hebrew, dark, like the iPhone recording):
the bottom bar, the compact bar, the lens held down, the Collections bar, the select bar."""
import os, re, subprocess, time
PKG = "com.galeria.app"; OUT = "glass"; os.makedirs(OUT, exist_ok=True)
R = open("glass.txt", "w")
def say(*a): print(*a, flush=True); R.write(" ".join(map(str, a)) + "\n"); R.flush()
def adb(*a, t=60):
    try: return subprocess.run(["adb", *a], capture_output=True, timeout=t).stdout
    except subprocess.TimeoutExpired: return b""
def sh(c): return adb("shell", c).decode("utf-8", "ignore")
n = [0]
def shot(name, wait=1.2):
    time.sleep(wait); n[0] += 1
    open(f"{OUT}/{n[0]:02d}_{name}.png", "wb").write(adb("exec-out", "screencap", "-p")); say("shot", name)
def launch():
    sh(f"am force-stop {PKG}"); sh(f"monkey -p {PKG} -c android.intent.category.LAUNCHER 1"); time.sleep(7)
sh("cmd uimode night yes")
launch(); sh(f"cmd locale set-app-locales {PKG} --user 0 --locales he"); launch()
W, H = [int(v) for v in re.search(r"(\d+)x(\d+)", sh("wm size")).groups()]
shot("library_bar")                       # newest end, full bar over photos
sh(f"input swipe {W//2} {int(H*.30)} {W//2} {int(H*.72)} 220"); shot("library_compact", wait=1.8)   # into older photos: compact bar
sh(f"input swipe {W//2} {int(H*.72)} {W//2} {int(H*.20)} 220"); time.sleep(1.5)
for _ in range(3): sh(f"input swipe {W//2} {int(H*.75)} {W//2} {int(H*.15)} 150"); time.sleep(.6)
# hold the tab bar (the lens lifts), then let go
tx, ty = int(W * .72), int(H * .915)
sh(f"input motionevent DOWN {tx} {ty}"); time.sleep(.5); shot("lens_held", wait=.2)
sh(f"input motionevent UP {tx} {ty}"); time.sleep(1)
sh(f"input tap {int(W*.58)} {ty}"); shot("collections_bar", wait=2.5)
# back to the library: search mode, then select mode
sh(f"input tap {int(W*.80)} {ty}"); time.sleep(2)
sh(f"input tap {int(W*.12)} {ty}"); shot("search_bar", wait=2.5)
sh("input keyevent KEYCODE_BACK"); time.sleep(.8); sh("input keyevent KEYCODE_BACK"); time.sleep(1.5)
sh(f"input tap {int(W*.13)} {int(H*.075)}"); time.sleep(1.5)          # Select (top corner)
sh(f"input tap {int(W*.5)} {int(H*.5)}"); sh(f"input tap {int(W*.83)} {int(H*.5)}"); shot("select_bar", wait=1.5)
say("RESULT: DONE")
