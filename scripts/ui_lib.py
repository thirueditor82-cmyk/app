"""Small adb + uiautomator helpers shared by the CI emulator scripts."""
import os, re, subprocess, sys, time, xml.etree.ElementTree as ET

OUT = os.environ.get("SHOTS", "shots")
PKG = "com.studybuddy.app"
n = 0

def adb(*a, check=False):
    return subprocess.run(["adb", *a], capture_output=True, text=True, check=check).stdout

def shot(label):
    global n
    n += 1
    time.sleep(1.5)
    with open(f"{OUT}/{n:02d}-{label}.png", "wb") as f:
        f.write(subprocess.run(["adb", "exec-out", "screencap", "-p"], capture_output=True).stdout)
    print(f"--- screen {n:02d} {label}: texts = {texts()}")

def nodes():
    adb("shell", "uiautomator", "dump", "/sdcard/ui.xml")
    xml = adb("shell", "cat", "/sdcard/ui.xml")
    try:
        return list(ET.fromstring(xml[xml.index("<?xml"):]).iter("node"))
    except Exception:
        return []

def texts():
    return [x.get("text") or x.get("content-desc") for x in nodes() if (x.get("text") or x.get("content-desc"))]

def find(text):
    t = text.lower()
    return [x for x in nodes()
            if (x.get("text") or "").strip().lower() == t or (x.get("content-desc") or "").strip().lower() == t]

def tap(text, required=True, index=0, tries=5):
    """Taps the element whose text (or description) is [text]; index -1 = the last match."""
    for _ in range(tries):
        found = find(text)
        if found:
            a, b, c, d = map(int, re.findall(r"\d+", found[index].get("bounds")))
            adb("shell", "input", "tap", str((a + c) // 2), str((b + d) // 2))
            print(f"tapped '{text}'")
            return True
        time.sleep(1.5)
    print(f"!!! could not find '{text}'")
    if required:
        shot(f"missing-{text.replace(' ', '_')}")
    return False

def tap_class(cls):
    for x in nodes():
        if x.get("class") == cls:
            a, b, c, d = map(int, re.findall(r"\d+", x.get("bounds")))
            adb("shell", "input", "tap", str((a + c) // 2), str((b + d) // 2))
            return True
    return False


def tap_scrolling(text, swipes=6):
    """Finds [text] by scrolling down, then back up."""
    w, h = screen_size()
    for i in range(swipes * 2):
        if tap(text, required=False, tries=2):
            return True
        down = i < swipes
        y1, y2 = (h * 3 // 4, h // 4) if down else (h // 4, h * 3 // 4)
        adb("shell", "input", "swipe", str(w // 2), str(y1), str(w // 2), str(y2), "400")
        time.sleep(1)
    shot("missing-" + text.replace(" ", "_"))
    return False


def screen_size():
    m = re.search(r"(\d+)x(\d+)", adb("shell", "wm", "size"))
    return (int(m.group(1)), int(m.group(2))) if m else (1080, 1920)
