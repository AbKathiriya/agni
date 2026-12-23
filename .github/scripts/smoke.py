"""Starts a release APK on a running emulator, taps through it and fails on any crash of the app.

usage: smoke.py phone|watch <apk>

R8 can remove code that is found only at run time. The build stays green and the app dies, so this
runs the screens that read the database, the settings and the bundled files.
"""
import base64
import os
import re
import subprocess
import sys
import time
import xml.etree.ElementTree as ET

PKG = "com.akash.agni"
OUT = "smoke-out"
shot_number = 0


def adb(*args, check=True):
    r = subprocess.run(["adb", *args], capture_output=True, text=True, errors="replace")
    if check and r.returncode != 0:
        raise SystemExit(f"adb {' '.join(args)} failed: {r.stdout}{r.stderr}")
    return r.stdout


def screenshot(name):
    global shot_number
    shot_number += 1
    png = subprocess.run(["adb", "exec-out", "screencap", "-p"], capture_output=True).stdout
    with open(f"{OUT}/{shot_number:02d}-{name}.png", "wb") as f:
        f.write(png)


def fail(message):
    screenshot("failure")
    print(f"::error::{message}")
    print("--- crash log ---")
    print(adb("logcat", "-d", "-b", "crash", check=False))
    print("--- app and runtime log ---")
    print(adb("logcat", "-d", "-t", "400", "AndroidRuntime:E", "ActivityManager:I", "*:S", check=False))
    sys.exit(1)


def on_screen():
    return sorted({n.get(k, "") for n in nodes() for k in ("text", "content-desc")} - {""})


def check_alive(step):
    crashes = adb("logcat", "-d", "-b", "crash", check=False)
    if PKG in crashes:
        fail(f"The app crashed ({step}).")
    if not adb("shell", "pidof", PKG, check=False).strip():
        fail(f"The app process is gone ({step}).")


def nodes():
    """The nodes on screen. uiautomator needs a quiet moment, so it can need more than one try."""
    for _ in range(6):
        adb("shell", "rm", "-f", "/sdcard/ui.xml", check=False)
        adb("shell", "uiautomator", "dump", "/sdcard/ui.xml", check=False)
        xml = adb("shell", "cat", "/sdcard/ui.xml", check=False)
        if xml.startswith("<?xml"):
            found = list(ET.fromstring(xml.encode()).iter("node"))
            # A slow emulator can report that its own launcher hangs, and the dialog covers the app.
            texts = [n.get("text", "") for n in found]
            if any("isn't responding" in t and "Agni" not in t for t in texts):
                for n in found:
                    if n.get("text") == "Wait":
                        tap_node(n)
                continue
            return found
        time.sleep(2)
    return []


def find(pattern):
    for node in nodes():
        for key in ("text", "content-desc"):
            if re.fullmatch(pattern, node.get(key, "")):
                return node
    return None


def tap_node(node):
    x1, y1, x2, y2 = map(int, re.findall(r"\d+", node.get("bounds")))
    adb("shell", "input", "tap", str((x1 + x2) // 2), str((y1 + y2) // 2))
    time.sleep(2)


def scroll(down=True):
    size = re.findall(r"(\d+)x(\d+)", adb("shell", "wm", "size"))[-1]
    w, h = int(size[0]), int(size[1])
    start, end = (h * 3 // 4, h // 3) if down else (h // 3, h * 3 // 4)
    adb("shell", "input", "swipe", str(w // 2), str(start), str(w // 2), str(end), "300")
    time.sleep(1)


def tap(pattern, required=True, scrolls=4):
    """Taps the node whose text or description matches. Looks further down, then back up."""
    moves = [True] * scrolls + [False] * (scrolls * 2)
    for move in [None, *moves]:
        if move is not None:
            scroll(move)
        node = find(pattern)
        if node is not None:
            tap_node(node)
            check_alive(f"after a tap on {pattern}")
            print(f"tapped {pattern}")
            return True
    if required:
        fail(f"Not found on screen: {pattern}. On screen: {on_screen()}")
    print(f"not on screen: {pattern}")
    return False


def log_a_set():
    """Skips timed blocks (warm-up, cardio) until a block with sets, then logs one set."""
    for _ in range(4):
        if tap("Done set", required=False, scrolls=2):
            return
        tap("Skip exercise")
    fail("No block with a set was reached.")


def launch(activity, step):
    print(adb("shell", "am", "start", "-W", "-n", f"{PKG}/{activity}"))
    for _ in range(10):
        time.sleep(4)
        texts = on_screen()
        # Wait out the splash screen.
        if len(texts) > 1 and "Starting…" not in texts:
            break
    check_alive(step)
    screenshot(step)
    # The log is the record of the run: it says which app is in front and what it shows.
    print(adb("shell", "dumpsys activity activities | grep -E 'ResumedActivity' || true", check=False))
    print(f"{step}: {on_screen()}")


def phone():
    launch(".MainActivity", "first-start")
    for name in ("Workout", "Food", "Progress", "Rewards", "Today"):
        tap(name, scrolls=0)
        screenshot(name.lower())
    # Settings writes to DataStore.
    tap("Settings", scrolls=0)
    tap("Dark")
    screenshot("settings")
    tap("Back", required=False, scrolls=0) or adb("shell", "input", "keyevent", "BACK")
    time.sleep(2)
    # Food writes to Room and reads the bundled food list.
    tap("Food", scrolls=0)
    tap("Search thepla.*")
    adb("shell", "input", "text", "dal")
    time.sleep(2)
    adb("shell", "input", "keyevent", "BACK")  # closes the keyboard
    time.sleep(1)
    tap("(?i).*dal.+")
    tap("Add")
    screenshot("food-logged")
    # The player loads the photos; finishing writes a workout session.
    tap("Workout", scrolls=0)
    tap("Start .+")
    time.sleep(3)
    screenshot("player")
    log_a_set()
    tap("End workout")
    tap("Save and finish", scrolls=0)
    time.sleep(3)
    screenshot("workout-saved")
    # A second start reads back everything written above.
    adb("shell", "am", "force-stop", PKG)
    launch(".MainActivity", "second-start")
    for name in ("Workout", "Food", "Progress"):
        tap(name, scrolls=0)
        screenshot(f"{name.lower()}-again")


def watch_log_a_set():
    """Goes past timed blocks and rests until a set can be logged."""
    for _ in range(8):
        if tap("Set done", required=False, scrolls=0):
            return
        if not (tap("Done", required=False, scrolls=0) or tap("Skip( exercise)?", required=False, scrolls=2)):
            break
    fail("The watch player did not reach a block with a set.")


def watch():
    # A plugged-in watch shows its charging screen over the app.
    adb("shell", "dumpsys", "battery", "unplug", check=False)
    launch(".wear.MainActivity", "first-start")
    # A strength day, whatever today is: its row below, or today's button when it is today's workout.
    # The first start asks for the sensor permissions, like on a new watch.
    if not tap(r"Legs \+ core", required=False, scrolls=8):
        tap("Start|Again", scrolls=0)
    for _ in range(8):
        screenshot("permission")
        if not tap("(?i)(allow|while using( the)? app|allow all the time|only this time)", required=False, scrolls=1):
            break
    time.sleep(5)
    check_alive("workout started")
    screenshot("player")
    print(f"player: {on_screen()}")
    if not on_screen():
        # Temporary: say why the dump is empty and show the screen.
        print(adb("shell", "uiautomator", "dump", "/sdcard/ui.xml", check=False))
        print(adb("shell", "dumpsys window | grep -E 'mCurrentFocus|mAwake' ; dumpsys power | grep mWakefulness=", check=False))
        png = subprocess.run(["adb", "exec-out", "screencap", "-p"], capture_output=True).stdout
        print("PNG " + base64.b64encode(png).decode())
        time.sleep(8)
        print(adb("shell", "cat", "/sdcard/ui.xml", check=False)[:3000])
        print(f"later: {on_screen()}")
        print(adb("logcat", "-d", "-s", "AGNIDBG", check=False)[:6000])
        print(adb("shell", "logcat -d | grep -iE 'whs|health|Exercise|BODY_SENSORS|GrantPerm' | tail -40", check=False))
    watch_log_a_set()
    screenshot("after-set")
    print(f"after set: {on_screen()}")
    tap("End( workout)?", scrolls=6)
    screenshot("after-end")
    print(f"after end: {on_screen()}")
    adb("shell", "am", "force-stop", PKG)
    launch(".wear.MainActivity", "second-start")


def main():
    kind, apk = sys.argv[1], sys.argv[2]
    os.makedirs(OUT, exist_ok=True)
    adb("wait-for-device")
    # A watch turns its screen off after seconds, and the taps then go to the watch face.
    adb("shell", "svc", "power", "stayon", "true", check=False)
    adb("shell", "settings", "put", "system", "screen_off_timeout", "1800000", check=False)
    adb("shell", "input", "keyevent", "KEYCODE_WAKEUP", check=False)
    adb("install", "-r", apk)
    adb("logcat", "-c")
    {"phone": phone, "watch": watch}[kind]()
    check_alive("end")
    print("--- reflection errors that the app caught, if any ---")
    log = adb("logcat", "-d", "--pid", adb("shell", "pidof", PKG).split()[0], check=False)
    for line in log.splitlines():
        if re.search(r"ClassNotFoundException|NoSuchMethod|NoSuchField|InstantiationException", line):
            print(line)
    print(f"{kind} smoke test passed")


if __name__ == "__main__":
    main()
