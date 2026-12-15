"""End-to-end Focus Guard check on an emulator (CI only): grant permissions, turn Focus Guard on,
limit the Clock app to 5 minutes, use Clock, and check that the lock screen covers it."""
import re, subprocess, sys, time
sys.path.insert(0, "scripts")
import ui_lib as u

PKG = "com.studybuddy.app"
CLOCK = "com.google.android.deskclock"

u.adb("shell", "appops", "set", PKG, "GET_USAGE_STATS", "allow")
u.adb("shell", "appops", "set", PKG, "SYSTEM_ALERT_WINDOW", "allow")
u.adb("shell", "pm", "grant", PKG, "android.permission.POST_NOTIFICATIONS")
u.adb("logcat", "-c")
u.adb("shell", "am", "force-stop", PKG)
u.adb("shell", "am", "start", "-W", "-n", f"{PKG}/.MainActivity")
time.sleep(5)
u.tap("Chat history"); u.tap("Focus Guard", index=-1); u.shot("fg-open")
u.tap("Turn on to limit distracting apps"); time.sleep(3); u.shot("fg-switched-on")
print(u.adb("shell", "dumpsys", "activity", "services", PKG)[:1500])

u.tap_scrolling("Add apps"); time.sleep(3); u.shot("fg-picker")
if u.tap_class("android.widget.EditText"):
    u.adb("shell", "input", "text", "Clock"); time.sleep(2)
u.tap("Clock", index=-1); time.sleep(2); u.shot("fg-added")
if not any(n.get("class") == "android.widget.SeekBar" for n in u.nodes()):
    u.tap_scrolling("Clock"); time.sleep(2)
u.shot("fg-limit-dialog")
for n in u.nodes():
    if n.get("class") == "android.widget.SeekBar":
        a, b, c, d = map(int, re.findall(r"\d+", n.get("bounds")))
        y = (b + d) // 2
        x = a + int((c - a) * 0.234)
        u.adb("shell", "input", "swipe", str(x), str(y), str(a - 40), str(y), "600")
        break
time.sleep(1); u.shot("fg-limit-5m")
u.tap("Save"); time.sleep(2); u.shot("fg-saved")

# Use the Clock app past its 5-minute limit.
u.adb("shell", "monkey", "-p", CLOCK, "-c", "android.intent.category.LAUNCHER", "1")
for minute in range(1, 8):
    time.sleep(60)
    u.shot(f"clock-minute-{minute}")
    # uiautomator can't read overlay windows, so ask the window manager whether our overlay is up.
    wins = u.adb("shell", "dumpsys", "window", "windows")
    if any("com.studybuddy.app" in block and "APPLICATION_OVERLAY" in block for block in wins.split("Window #")):
        print(f"LOCK SCREEN SHOWN after ~{minute} min")
        break
else:
    print("!!! LOCK SCREEN NEVER SHOWN")
print(u.adb("shell", "dumpsys", "activity", "services", PKG)[:1500])


def overlay_up():
    wins = u.adb("shell", "dumpsys", "window", "windows")
    return any(PKG in block and "APPLICATION_OVERLAY" in block for block in wins.split("Window #"))


# The lock takes audio focus so a video behind it pauses.
focus = u.adb("shell", "dumpsys", "audio")
print("LOCK HOLDS AUDIO FOCUS" if f"pack: {PKG}" in focus else "!!! LOCK DOES NOT HOLD AUDIO FOCUS")

# Going home and opening the app again must bring the lock straight back.
u.adb("shell", "input", "keyevent", "KEYCODE_HOME"); time.sleep(8)
print("LOCK HIDDEN ON HOME SCREEN" if not overlay_up() else "!!! LOCK STILL UP ON HOME SCREEN")
u.adb("shell", "monkey", "-p", CLOCK, "-c", "android.intent.category.LAUNCHER", "1")
for _ in range(10):
    time.sleep(2)
    if overlay_up():
        print("LOCK BACK AFTER REOPENING")
        break
else:
    print("!!! LOCK NOT BACK AFTER REOPENING")
u.shot("clock-reopened")

# Turning Focus Guard off must ask for the parent PIN.
u.adb("shell", "am", "force-stop", PKG)
u.adb("shell", "am", "start", "-W", "-n", f"{PKG}/.MainActivity"); time.sleep(5)
u.tap("Chat history"); u.tap("Focus Guard", index=-1); time.sleep(2)
u.tap("Watching distracting apps and breaks"); time.sleep(2); u.shot("fg-off-asks-pin")
print("PIN ASKED TO TURN OFF" if u.find("Enter parent PIN") else "!!! NO PIN ASKED TO TURN OFF")
for d in "1234":
    u.tap(d, required=False, tries=2)
time.sleep(2); u.shot("fg-off-after-pin")
print("FOCUS GUARD OFF" if u.find("Turn on to limit distracting apps") else "!!! FOCUS GUARD STILL ON")
log = u.adb("logcat", "-d", "-s", "FocusGuard:*", "AndroidRuntime:E")
print("===== FocusGuard log (last 60 lines) =====")
print("\n".join(log.splitlines()[-60:]))
