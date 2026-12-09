"""Uses each feature once on the emulator (CI only) so crashes show up in the log:
settings, theme, language, parent PIN, planner, Pomodoro, tools, camera, reports, delete data."""
import sys, time
sys.path.insert(0, "scripts")
from ui_lib import *

def restart():
    adb("shell", "am", "force-stop", PKG)
    adb("shell", "am", "start", "-W", "-n", f"{PKG}/.MainActivity")
    time.sleep(4)

def open_screen(name):
    restart()
    tap("Chat history", required=False)
    return tap(name, index=-1, required=False)

def type_into_first_field(text):
    if tap_class("android.widget.EditText"):
        adb("shell", "input", "text", text.replace(" ", "%s"))
        adb("shell", "input", "keyevent", "111")
        time.sleep(1)

def back():
    adb("shell", "input", "keyevent", "4"); time.sleep(1.5)

adb("shell", "pm", "grant", PKG, "android.permission.CAMERA")
adb("shell", "pm", "grant", PKG, "android.permission.RECORD_AUDIO")

# Settings: theme, language, PIN, reminders
if open_screen("Settings"):
    shot("set-open")
    tap_scrolling("Dark"); shot("set-dark")
    tap_scrolling("Light"); shot("set-light")
    tap_scrolling("System")
    tap_scrolling("Study reminders"); shot("set-reminders")
    tap_scrolling("Parent PIN"); time.sleep(1); shot("set-pin-dialog")
    for _ in range(2):
        for d in "1234":
            tap(d, required=False, tries=1)
        time.sleep(1)
    shot("set-pin-done")
    tap_scrolling("Language"); time.sleep(1); shot("set-language-dialog")
    tap("Español", required=False); time.sleep(5); shot("set-spanish")
    adb("shell", "cmd", "locale", "set-app-locales", PKG, "--locales", "en"); time.sleep(3)
    restart(); shot("after-english-again")

# Planner (works without AI)
if open_screen("Study Tools"):
    tap("Study Planner")
    type_into_first_field("Maths")
    tap("Add exam", required=False); time.sleep(1)
    tap_scrolling("Make my timetable"); time.sleep(3); shot("planner-made")
    print("TIMETABLE VISIBLE" if find("Your timetable") or find("YOUR TIMETABLE") else "!!! TIMETABLE NOT VISIBLE")

# Pomodoro on the Focus Guard screen
if open_screen("Focus Guard"):
    tap_scrolling("Start"); time.sleep(4); shot("pomodoro-running")
    tap("Pause", required=False); tap("Skip", required=False); shot("pomodoro-skipped")

# Tools that need AI: they must show a friendly message, not crash
for tool, field_text, button in [
    ("Problem Solver", "2x+5=15", "Solve it"),
    ("Quiz Maker", "Plants", "Start quiz"),
    ("Flashcards", "Atoms", "Make flashcards"),
    ("Summariser", "Plants make food from sunlight.", "Summarise"),
    ("Exam Prep", "Fractions", "Important topics & tips"),
    ("Writing Helper", "My holiday", None),
    ("Study Tips", None, None),
]:
    if not open_screen("Study Tools"):
        continue
    if not tap_scrolling(tool):
        continue
    time.sleep(1)
    if field_text:
        type_into_first_field(field_text)
    if button:
        tap_scrolling(button); time.sleep(4)
    shot("tool-" + tool.replace(" ", "_"))

# Camera (Problem Solver → Take photo)
if open_screen("Study Tools") and tap("Problem Solver", required=False):
    tap("Take photo", required=False); time.sleep(5); shot("camera")
    back()

# Reports
if open_screen("Reports"):
    time.sleep(2); shot("reports")

# Delete all data (needs the PIN set above) → app should return to onboarding
if open_screen("Settings"):
    tap_scrolling("Privacy & data"); time.sleep(1)
    tap_scrolling("Delete all my data"); time.sleep(1); shot("delete-confirm")
    tap("Delete", index=-1, required=False); time.sleep(1)
    for d in "1234":
        tap(d, required=False, tries=1)
    time.sleep(4); shot("after-delete")
    restart(); shot("after-delete-relaunch")
