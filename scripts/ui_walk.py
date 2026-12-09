"""Walks through Study Buddy's onboarding on a running emulator with adb, saving a screenshot per step.
Used only by the CI 'UI check' workflow to find problems without a real phone."""
import re, subprocess, sys, time, xml.etree.ElementTree as ET

OUT = sys.argv[1]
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

def tap(text, required=True):
    for _ in range(5):
        for x in nodes():
            if (x.get("text") or "").strip().lower() == text.lower() or (x.get("content-desc") or "").strip().lower() == text.lower():
                a, b, c, d = map(int, re.findall(r"\d+", x.get("bounds")))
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

adb("logcat", "-c")
adb("shell", "am", "start", "-W", "-n", f"{PKG}/.MainActivity")
time.sleep(6)
shot("launch")
tap("Next"); shot("intro2")
tap("Next"); shot("intro3")
tap("Get started"); shot("after-get-started")
tap("English"); time.sleep(3); shot("after-language")
if tap_class("android.widget.EditText"):
    adb("shell", "input", "text", "Thiru")
    adb("shell", "input", "keyevent", "111")  # hide keyboard
shot("profile-filled")
tap("Next"); shot("after-profile")
for i in range(3):
    if not tap("Skip for now", required=False):
        tap("Next", required=False)
    shot(f"perm-{i + 1}")
time.sleep(4); shot("final")
# Restart the app to check it opens on chat, not onboarding again.
adb("shell", "am", "force-stop", PKG)
adb("shell", "am", "start", "-W", "-n", f"{PKG}/.MainActivity")
time.sleep(6); shot("relaunch")

# ---- Tour of the main screens (each opened, screenshotted, then closed with Back) ----
def back():
    adb("shell", "input", "keyevent", "4"); time.sleep(1.5)

if tap_class("android.widget.EditText"):
    adb("shell", "input", "text", "hello")
    adb("shell", "input", "keyevent", "111")
    tap("Send", required=False); time.sleep(4); shot("chat-sent")

tap("Chat history"); shot("drawer")
tap("Study Tools"); shot("tools")
for tool in ["Problem Solver", "Quiz Maker", "Flashcards", "Summariser", "Study Planner", "Exam Prep", "Writing Helper", "Study Tips"]:
    if tap(tool, required=False):
        shot("tool-" + tool.replace(" ", "_"))
        back()
back()
for screen in ["Focus Guard", "Reports", "Settings"]:
    tap("Chat history", required=False)
    if tap(screen, required=False):
        shot(screen.replace(" ", "_"))
        back()
shot("end")
