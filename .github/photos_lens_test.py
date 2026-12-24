#!/usr/bin/env python3
"""Photos with the glass lens on a virtual phone (Android 13, AGSL): the tab bar at rest and held, a drag
between tabs, Years / Months / All with its lens, and Settings › Glass & Lens with an open ⓘ. Dark and
light, English and Hebrew. Screenshots in lens_shots/, verdict in lens-photos.txt."""
import os, re, subprocess, time, xml.etree.ElementTree as ET

PKG = "com.galeria.app"; OUT = "lens_shots"; os.makedirs(OUT, exist_ok=True)
R = open("lens-photos.txt", "w")
def say(*a): print(*a, flush=True); R.write(" ".join(str(x) for x in a) + "\n"); R.flush()
def adb(*a, timeout=120):
    try: return subprocess.run(["adb", *a], capture_output=True, timeout=timeout).stdout
    except subprocess.TimeoutExpired: return b""
def sh(c, timeout=120): return adb("shell", c, timeout=timeout).decode("utf-8", "ignore")
def shot(name):
    png = adb("exec-out", "screencap", "-p"); open(f"{OUT}/{name}.png", "wb").write(png); say("shot", name)
def dump():
    sh("uiautomator dump /sdcard/ui.xml"); x = adb("exec-out", "cat", "/sdcard/ui.xml")
    try: root = ET.fromstring(x)
    except Exception: return []
    return [(e.get("text", ""), e.get("content-desc", ""), [int(v) for v in re.findall(r"\d+", e.get("bounds", ""))]) for e in root.iter("node")]
def nodes():
    for _ in range(3):
        ns = dump()
        if not any("isn't responding" in t or "isn’t responding" in t for t, d, b in ns): return ns
        for t, d, b in ns:
            if t.strip() == "Close app" and len(b) == 4: sh(f"input tap {(b[0]+b[2])//2} {(b[1]+b[3])//2}"); break
        time.sleep(1.5)
    return dump()
def find(*labels):
    ns = nodes()
    for label in labels:
        for t, d, b in ns:
            if (t.strip() == label or d.strip() == label) and len(b) == 4: return b
    return None
def mid(b): return ((b[0] + b[2]) // 2, (b[1] + b[3]) // 2)
def find_bar(label):
    """The bar item: the lowest node with this description (the page title can share the word)."""
    hits = [b for t, d, b in nodes() if d.strip() == label and len(b) == 4]
    return max(hits, key=lambda b: b[1]) if hits else None
def tap(*labels):
    b = find(*labels)
    if b: x, y = mid(b); sh(f"input tap {x} {y}"); time.sleep(1.5); return True
    say("not found:", labels); return False
def hold(b, name, secs=1.4):
    x, y = mid(b); sh(f"input motionevent DOWN {x} {y}"); time.sleep(secs); shot(name); sh(f"input motionevent UP {x} {y}"); time.sleep(1.8)
def drag(b1, b2, name):
    x1, y = mid(b1); x2, _ = mid(b2)
    sh(f"input motionevent DOWN {x1} {y}"); time.sleep(.5)
    for s in range(1, 7):
        sh(f"input motionevent MOVE {x1 + (x2 - x1) * s // 6} {y}")
        if s == 3: shot(name + "_half")
    time.sleep(.5); shot(name + "_end_held"); sh(f"input motionevent UP {x2} {y}"); time.sleep(1.8); shot(name + "_after")
def launch():
    sh(f"am force-stop {PKG}"); sh(f"monkey -p {PKG} -c android.intent.category.LAUNCHER 1"); time.sleep(7); tap("Cancel", "ביטול")

def tour(tag, lib, col, months, settings, glass, info):
    launch(); time.sleep(1); shot(f"{tag}_01_library")
    b = find_bar(col)
    if b: hold(b, f"{tag}_02_hold_collections")
    else: say("no tab", col)
    shot(f"{tag}_03_after_tap")
    bl, bc = find_bar(lib), find_bar(col)
    if bl and bc: drag(bc, bl, f"{tag}_04_drag")
    # Years / Months / All: scroll the library until the bar shrinks.
    for i, sw in enumerate(("540 800 540 1800 250", "540 1800 540 800 250", "540 800 540 1800 250", "540 1000 540 1900 600")):
        if find_bar(months): break
        sh(f"input swipe {sw}"); time.sleep(1.8); shot(f"{tag}_05_swipe_{i}")
        say("  descs:", [d for t, d, b in nodes() if d][:14])
    bm = find_bar(months)
    if bm:
        shot(f"{tag}_05_compact"); hold(bm, f"{tag}_06_hold_months"); shot(f"{tag}_07_months")
    else: say("no compact bar")
    # Settings › Glass & Lens
    launch(); tap(col); time.sleep(1.5)
    if tap(settings):
        for _ in range(6):
            if tap(glass): break
            sh("input swipe 540 1700 540 800 400"); time.sleep(1)
        time.sleep(2); shot(f"{tag}_08_glass_page")
        if tap(info): shot(f"{tag}_09_glass_info")
        # Scroll through the three groups; each one's preview should stay pinned at the top.
        for i in range(7):
            sh("input swipe 900 1900 900 1100 700"); time.sleep(1.6); shot(f"{tag}_10_glass_scroll_{i}")

adb("logcat", "-c")
sh("cmd uimode night yes")
tour("en_dark", "Library", "Collections", "Months", "Settings", "Glass & Lens", "What does this do?")
sh(f"cmd locale set-app-locales {PKG} --user 0 --locales he")
tour("he_dark", "ספרייה", "אוספים", "חודשים", "הגדרות", "זכוכית ועדשה", "מה זה עושה?")
sh("cmd uimode night no")
launch(); shot("he_light_01_library")
b = find_bar("אוספים")
if b: hold(b, "he_light_02_hold_collections")

log = adb("logcat", "-d").decode("utf-8", "ignore")
open(f"{OUT}/logcat_errors.txt", "w").write("\n".join(l for l in log.splitlines() if "GlassLens" in l or "FATAL" in l or "AndroidRuntime" in l))
if "FATAL EXCEPTION" in log and PKG in log: say("RESULT: FAIL (crash)")
elif "AGSL failed" in log: say("RESULT: FAIL (AGSL)")
else: say("RESULT: PASS")
R.close()
