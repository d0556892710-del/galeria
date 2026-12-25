#!/usr/bin/env python3
"""Walks through Photos on the virtual phone in the same order as the iPhone screen recording
(Library → photo → Info → … menu → share → Edit: crop / filters / adjust → Collections → settings →
Recently Deleted / Hidden → Search), Hebrew and dark like the recording, and saves a screenshot of each
step in tour/ for a side-by-side with the iPhone. Labels come from strings.xml, so renames don't break it.
Nothing is published."""
import os, re, subprocess, sys, time, xml.etree.ElementTree as ET

PKG = "com.galeria.app"; OUT = "tour"; os.makedirs(OUT, exist_ok=True)
R = open("tour.txt", "w")
def say(*a): print(*a, flush=True); R.write(" ".join(str(x) for x in a) + "\n"); R.flush()

def strings(path):
    d = {}
    try:
        for m in re.finditer(r'<string name="([^"]+)"[^>]*>(.*?)</string>', open(path, encoding="utf-8").read(), re.S):
            d[m.group(1)] = m.group(2).replace("\\'", "'").replace("&amp;", "&").replace('\\"', '"')
    except Exception: pass
    return d
HE = strings("app/src/main/res/values-iw/strings.xml")
def k(key): return HE.get(key, key)

def adb(*a, timeout=120):
    try: return subprocess.run(["adb", *a], capture_output=True, timeout=timeout).stdout
    except subprocess.TimeoutExpired: return b""
def sh(c, timeout=120): return adb("shell", c, timeout=timeout).decode("utf-8", "ignore")
n = [0]
def shot(name, wait=1.0):
    time.sleep(wait); n[0] += 1
    png = adb("exec-out", "screencap", "-p"); open(f"{OUT}/{n[0]:02d}_{name}.png", "wb").write(png); say("shot", f"{n[0]:02d}_{name}")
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
            if t.strip() in ("Close app", "סגירת האפליקציה") and len(b) == 4: sh(f"input tap {(b[0]+b[2])//2} {(b[1]+b[3])//2}"); break
        time.sleep(1.5)
    return dump()
def labels():
    ns = nodes(); say("   on screen:", sorted({(t or d).strip()[:28] for t, d, b in ns if (t or d).strip()})[:60])
def mid(b): return ((b[0] + b[2]) // 2, (b[1] + b[3]) // 2)
def find(*names, lowest=False):
    ns = nodes()
    for name in names:
        hits = [b for t, d, b in ns if name and (t.strip() == name or d.strip() == name) and len(b) == 4]
        if hits: return max(hits, key=lambda b: b[1]) if lowest else hits[0]
    return None
def tap_xy(x, y, wait=1.5): sh(f"input tap {x} {y}"); time.sleep(wait)
def tap(*names, lowest=False, wait=1.5):
    b = find(*names, lowest=lowest)
    if b: tap_xy(*mid(b), wait=wait); return True
    say("   not found:", names); return False
def tapk(*keys, lowest=False, wait=1.5): return tap(*[k(x) for x in keys], lowest=lowest, wait=wait)
def back(wait=1.5): sh("input keyevent KEYCODE_BACK"); time.sleep(wait)
def swipe(x1, y1, x2, y2, ms=400, wait=1.4): sh(f"input swipe {x1} {y1} {x2} {y2} {ms}"); time.sleep(wait)

def first_thumb():
    """A colourful pixel in the grid: the test photos are vivid, the chrome is grey/white."""
    try:
        from PIL import Image
        import io
        im = Image.open(io.BytesIO(adb("exec-out", "screencap", "-p"))).convert("RGB")
        w, h = im.size
        for y in range(int(h * .12), int(h * .86), 12):
            for x in range(20, w - 20, 24):
                r, g, b = im.getpixel((x, y))
                if max(r, g, b) - min(r, g, b) > 70: return x + 40, y + 60
    except Exception as e: say("   thumb scan failed:", e)
    return None

def launch():
    sh(f"am force-stop {PKG}"); sh(f"monkey -p {PKG} -c android.intent.category.LAUNCHER 1"); time.sleep(7)
    tapk("cancel")  # first-run prompts, if any

adb("logcat", "-c")
sh("cmd uimode night yes")
launch()
sh(f"cmd locale set-app-locales {PKG} --user 0 --locales he")
launch()

# ── Library ──
shot("library"); labels()
swipe(540, 900, 540, 1900, 300); shot("library_top")

# ── Long press: the photo lifted out with its menu ──
t0 = first_thumb()
if t0:
    sh(f"input swipe {t0[0]} {t0[1]} {t0[0]} {t0[1]} 900"); time.sleep(1.4); shot("peek_menu"); labels()
    back(1.2)
# ── Filter menu ──
if tapk("filter"):
    shot("filter_menu"); labels(); back(1.2)

# ── Select (as on the iPhone) ──
if tapk("select"):
    shot("select_mode"); labels()
    t0 = first_thumb()
    if t0: tap_xy(*t0, wait=1.0); shot("select_one")
    if tapk("more"): shot("select_more_menu"); labels(); back(1.2)
    tapk("cancel")

# ── Viewer ──
t = first_thumb()
if t:
    tap_xy(*t, wait=0.25); shot("viewer_opening", wait=0); shot("viewer", wait=1.6); labels()
    # Info: swipe up (as on the iPhone); the ⓘ button if the swipe does nothing
    swipe(540, 1500, 540, 700, 300); shot("info_swipe", wait=1.4); labels()
    if not find(k("add_caption")):
        tapk("info", lowest=True); shot("info"); labels()
    swipe(540, 1900, 540, 1200, 450); shot("info_scrolled")
    swipe(540, 1900, 540, 1100, 450); shot("info_scrolled_more")
    # pull the photo back down: the list goes to its top first, then Info closes
    for _ in range(3):
        if not find(k("add_caption")): break
        swipe(540, 300, 540, 1500, 400)   # on the photo, above Info
    shot("info_closed")
    # … menu
    if tapk("more"): shot("viewer_more_menu"); labels(); back()
    # heart
    if tapk("favourite"): shot("viewer_favourited"); tapk("unfavourite")
    # share
    if tapk("share", wait=2.5): shot("share_sheet"); labels(); back(2)
    # ── Editor ──
    if tapk("edit", wait=3):
        shot("editor_open"); labels()
        if tapk("tab_crop", wait=2): shot("edit_crop"); labels()
        if tapk("aspect_ratio"): shot("edit_crop_aspect"); labels(); back()
        b = find(k("straighten"))
        if b: x, y = mid(b); swipe(x, y + 160, x - 260, y + 160, 600); shot("edit_crop_straightened")
        if tapk("more", lowest=False): shot("edit_more_menu"); labels(); tap_xy(540, 1200)
        if tapk("tab_filters", wait=2): shot("edit_filters"); labels(); swipe(800, 1880, 300, 1880, 500); shot("edit_filters_swiped")
        if tapk("tab_adjust", wait=2): shot("edit_adjust"); labels(); swipe(540, 2000, 300, 2000, 500); shot("edit_adjust_dragged")
        if tapk("cancel"): shot("edit_cancel_prompt"); labels()
        if not tapk("discard_changes"): back()
        time.sleep(1.5); shot("edit_closed")
    back(2); shot("back_in_library")
else:
    say("   no thumbnail found")

# ── Collections ──
launch()
if tapk("tab_collections", lowest=True, wait=2):
    shot("collections"); labels()
    for i in range(4): swipe(540, 1900, 540, 800, 500); shot(f"collections_scroll_{i}")
    labels()
    for i in range(6): swipe(540, 800, 540, 1900, 250, wait=0.6)
    if tapk("more"): shot("collections_more_menu"); labels(); back()
    if tapk("customize_reorder"): shot("collections_customize"); labels(); back()
    # profile sheet (as on the iPhone)
    if tapk("profile", "settings", wait=2):
        shot("profile_sheet"); labels()
        if tapk("theme_light", wait=2.5): shot("profile_light")
        tapk("theme_system", wait=2.5); shot("profile_automatic")
        for i in range(3): swipe(540, 1900, 540, 900, 500); shot(f"profile_scroll_{i}")
        back(2)
    # Recently Deleted / Hidden
    for key in ("recently_deleted", "hidden"):
        for _ in range(6):
            if find(k(key)): break
            swipe(540, 1900, 540, 900, 500)
        if tapk(key, wait=2.5): shot(f"page_{key}"); labels(); back(2)

# ── The app's own settings: long-press the icon › Settings ──
sh(f"am start -a com.galeria.app.SETTINGS -n {PKG}/.MainActivity"); time.sleep(3); shot("app_settings_shortcut"); labels()
sh("cmd shortcut get-shortcuts --user 0 com.galeria.app 2>/dev/null | head -5 || true")
say("   shortcuts:", sh("dumpsys shortcut | grep -A2 'Package: com.galeria.app' | head -8"))

# ── Search ──
launch()
if tapk("search", lowest=True, wait=2):
    shot("search"); labels()
    sh("input text IMG"); time.sleep(2); shot("search_typed"); labels()
    sh("input keyevent KEYCODE_ENTER"); time.sleep(2); shot("search_results")
    for _ in range(3): sh("input keyevent KEYCODE_DEL")
    sh("input text zzqq"); time.sleep(2); sh("input keyevent KEYCODE_ENTER"); time.sleep(2); shot("search_no_results")

log = adb("logcat", "-d").decode("utf-8", "ignore")
open(f"{OUT}/logcat_info.txt", "w").write("\n".join(l for l in log.splitlines() if "PhotosInfo" in l))
open(f"{OUT}/logcat_errors.txt", "w").write("\n".join(l for l in log.splitlines() if "FATAL" in l or "AndroidRuntime" in l))
say("RESULT:", "FAIL (crash)" if ("FATAL EXCEPTION" in log and PKG in log) else "PASS")
R.close()
