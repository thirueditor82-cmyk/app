"""Walks through onboarding and every main screen on an emulator (CI only)."""
import sys, time
sys.path.insert(0, "scripts")
from ui_lib import *

adb("logcat", "-c")
adb("shell", "am", "start", "-W", "-n", f"{PKG}/.MainActivity")
time.sleep(6)
shot("launch")                          # onboarding starts with the language
tap("English"); time.sleep(3); shot("intro1")
tap("Next"); shot("intro2")
tap("Next"); shot("intro3")
tap("Get started"); shot("profile")
if tap_class("android.widget.EditText"):
    adb("shell", "input", "text", "Thiru")
    adb("shell", "input", "keyevent", "111")  # hide keyboard
tap("Class 8", required=False)          # a school class: the parent-pairing step comes next
shot("profile-filled")
tap("Next"); time.sleep(2); shot("parent-pair")
print("PARENT PAIRING STEP SHOWN" if find("Pair with a parent's phone") else "!!! NO PARENT PAIRING STEP")
tap("Next", required=False); shot("after-profile")
for i in range(3):
    if not tap("Skip for now", required=False):
        tap("Next", required=False)
    shot(f"perm-{i + 1}")
shot("pin-step")
for _ in range(2):                      # choose the parent PIN, then confirm it
    for d in "1234":
        tap(d, required=False, tries=2)
    time.sleep(1)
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
