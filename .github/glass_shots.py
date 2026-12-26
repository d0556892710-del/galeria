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
def drag(x, y0, y1, steps=6, gap=.35):
    """A finger drag as separate events: on this slow emulator `input swipe` can arrive as a tap."""
    sh(f"input motionevent DOWN {int(x)} {int(y0)}"); time.sleep(gap)
    for i in range(1, steps + 1):
        sh(f"input motionevent MOVE {int(x)} {int(y0 + (y1 - y0) * i / steps)}"); time.sleep(gap)
    sh(f"input motionevent UP {int(x)} {int(y1)}"); time.sleep(1.5)
def launch():
    sh(f"am force-stop {PKG}"); sh(f"monkey -p {PKG} -c android.intent.category.LAUNCHER 1"); time.sleep(7)
sh("cmd uimode night yes")
launch(); sh(f"cmd locale set-app-locales {PKG} --user 0 --locales he"); launch()
W, H = [int(v) for v in re.search(r"(\d+)x(\d+)", sh("wm size")).groups()]
# Into older photos (the bar shrinks), then back a little (it grows again): the bar sits over photos.
drag(W//2, int(H*.35), int(H*.70)); time.sleep(1.2)
drag(W//2, int(H*.62), int(H*.48)); time.sleep(1.5)
shot("library_bar", wait=1.5)
# A slow drag (no fling) moves the photos up by exactly the finger's travel: what was under the glass
# in the last shot is now in the open, so the glass can be measured against what is behind it.
drag(W//2, int(H*.62), int(H*.45)); shot("scroll_ref", wait=1.5)
# hold the tab bar (the lens lifts) over photos, then let go
tx, ty = int(W * .72), int(H * .915)
sh(f"input motionevent DOWN {tx} {ty}"); time.sleep(.5); shot("lens_held", wait=.2)
# the bubble carried between the tabs: halfway, then three quarters of the way
for k, name in ((.78, "lens_between"), (.66, "lens_edge"), (.60, "lens_other")):
    sh(f"input motionevent MOVE {int(W * k)} {ty}"); shot(name, wait=1.2)
sh(f"input motionevent UP {int(W * .60)} {ty}"); time.sleep(2); sh(f"input tap {int(W * .80)} {ty}"); time.sleep(3)
drag(W//2, int(H*.30), int(H*.72)); shot("library_compact", wait=1.8)   # older photos: compact bar
cy = int(H * .9396)
sh(f"input motionevent DOWN {int(W*.36)} {cy}"); time.sleep(.6); shot("segment_held", wait=1)
sh(f"input motionevent MOVE {int(W*.42)} {cy}"); shot("segment_between", wait=1.2)
sh(f"input motionevent MOVE {int(W*.32)} {cy}"); time.sleep(.8); sh(f"input motionevent UP {int(W*.32)} {cy}"); time.sleep(3)
# Months and Years (the compact bar's segments: Years · Months · All, right to left)
cy = int(H * .9396)
sh(f"input tap {int(W*.50)} {cy}"); shot("months", wait=2.2)
sh(f"input tap {int(W*.68)} {cy}"); shot("years", wait=2.2)
sh(f"input tap {int(W*.32)} {cy}"); time.sleep(2)
drag(W//2, int(H*.60), int(H*.50)); time.sleep(1.5)                    # grows back
sh(f"input tap {int(W*.58)} {ty}"); shot("collections_bar", wait=2.5)
shot("collections_bar_late", wait=3)   # the lens must have landed by now
# How fast the emulator draws (slow frames slow the lens down, it runs on frame time)
g = sh(f"dumpsys gfxinfo {PKG}")
for line in g.splitlines():
    if any(k in line for k in ("Total frames", "Janky frames", "50th percentile", "90th percentile", "99th percentile")): say("gfx", line.strip())
# back to the library: search mode, then select mode
sh(f"input tap {int(W*.80)} {ty}"); time.sleep(2)
sh(f"input tap {int(W*.12)} {ty}"); shot("search_bar", wait=2.5)
sh("input keyevent KEYCODE_BACK"); time.sleep(.8); sh("input keyevent KEYCODE_BACK"); time.sleep(1.5)
sh(f"input tap {int(W*.13)} {int(H*.075)}"); time.sleep(1.5)          # Select (top corner)
sh(f"input tap {int(W*.5)} {int(H*.5)}"); sh(f"input tap {int(W*.83)} {int(H*.5)}"); shot("select_bar", wait=1.5)
sh("input keyevent KEYCODE_BACK"); time.sleep(1); launch(); sh(f"input tap {int(W*.31)} {int(H*.075)}"); shot("menu", wait=2)
say("RESULT: DONE")

# ---- the "before" glass (Settings › Glass style › Before), for the side-by-side ----
def tap_text(*texts):
    sh("uiautomator dump /sdcard/ui.xml"); x = adb("exec-out", "cat", "/sdcard/ui.xml").decode("utf-8", "ignore")
    for t in texts:
        m = re.search(r'text="' + re.escape(t) + r'"[^>]*?bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', x)
        if m:
            a, b, c, d = map(int, m.groups()); sh(f"input tap {(a + c) // 2} {(b + d) // 2}"); return True
    return False
sh(f"am start -a android.intent.action.APPLICATION_PREFERENCES -p {PKG}"); time.sleep(3)
found = False
for i in range(8):
    if tap_text("לפני", "Before"): found = True; break
    sh(f"input swipe {W//2} {int(H*.75)} {W//2} {int(H*.35)} 400"); time.sleep(.8)
say("before style set:", found)
shot("settings_glass_style", wait=1)
launch()
shot("before_library_bar", wait=2)
sh(f"input tap {int(W*.58)} {int(H*.915)}"); shot("before_collections_bar", wait=4)
