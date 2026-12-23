"""Starts a release APK on a running emulator, taps through it and fails on any crash of the app.

usage: smoke.py phone|watch <apk>

R8 can remove code that is found only at run time. The build stays green and the app dies, so this
runs the screens that read the database, the settings and the bundled files.
"""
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
    print("--- front activity ---")
    print(adb("shell", "dumpsys activity activities | grep -E 'ResumedActivity' || true", check=False))
    print("--- the app's own log ---")
    pid = adb("shell", "pidof", PKG, check=False).split()
    if pid:
        print(adb("logcat", "-d", "-t", "80", "--pid", pid[0], "*:I", check=False))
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


def app_in_front():
    """True when the app itself draws the screen, past the splash screen."""
    found = nodes()
    texts = [n.get("text", "") for n in found]
    return any(n.get("package") == PKG for n in found) and any(texts) and "Starting…" not in texts


def launch(activity, step):
    # A new watch emulator can put its watch face back over an app that was just started.
    for attempt in range(4):
        print(adb("shell", "am", "start", "-W", "-n", f"{PKG}/{activity}"))
        for _ in range(5):
            time.sleep(4)
            if app_in_front():
                break
        check_alive(step)
        if app_in_front():
            break
    else:
        fail(f"The app never came to the front ({step}). On screen: {on_screen()}")
    screenshot(step)
    # The log is the record of the run.
    print(f"{step}: {on_screen()}")


def prepare_phone():
    """A fixed Monday, so that there is always a strength workout to start, and no soft keyboard."""
    adb("root", check=False)
    adb("wait-for-device")
    adb("shell", "settings", "put", "global", "auto_time", "0")
    adb("shell", "cmd", "alarm", "set-time", "1798488000000")  # Monday 28 December 2026, 12:00 in California
    print(adb("shell", "date"))
    # Swipes across a soft keyboard type words of their own. "input text" works without one.
    for ime in adb("shell", "ime", "list", "-s").split():
        adb("shell", "ime", "disable", ime, check=False)


def play_to_first_set():
    """The player opens on how to do a move. Goes past that and the warm-up, then logs one set."""
    for _ in range(14):
        if tap("Set done", required=False, scrolls=0):
            return
        # In this order: a dialog covers the rest; the warm-up has "Done", a new move has "Start".
        for button in ("Not now", "Start sets", "Start", r"Start (set \d+|warm-up|now)", "Done"):
            if tap(button, required=False, scrolls=0):
                break
        else:
            time.sleep(3)
    fail(f"The player did not reach a set. On screen: {on_screen()}")


def log_food():
    """Types into the food line. No scrolling here: a swipe across a keyboard types words of its own."""
    for _ in range(3):
        tap("3 rotli, dal, chai", scrolls=0)
        time.sleep(2)
        adb("shell", "input", "text", "dal")
        time.sleep(3)
        if tap(r"Add \d+ foods?", required=False, scrolls=0):
            return
        tap("Clear", required=False, scrolls=0)
    fail(f"The food line did not offer to add the food. On screen: {on_screen()}")


def phone():
    launch(".MainActivity", "first-start")
    for name in ("Week", "Food", "You", "Today"):
        tap(name, scrolls=0)
        screenshot(name.lower())
    # Settings writes to DataStore.
    tap("Settings", scrolls=0)
    tap("Dark", scrolls=8)
    screenshot("settings")
    tap("Back", scrolls=8)
    # Food reads the bundled food list and writes to Room.
    tap("Food", scrolls=0)
    log_food()
    screenshot("food-logged")
    # The tab bar is away while the keyboard is up. Back closes it.
    adb("shell", "input", "keyevent", "BACK")
    time.sleep(2)
    # The player reads the guide and draws the figures; finishing writes a workout session.
    tap("Today", scrolls=0)
    tap(r"Start, \d+ min")
    time.sleep(3)
    screenshot("learn")
    print(f"learn: {on_screen()}")
    play_to_first_set()
    # The first one can be a warm-up set, which is not saved. Log one more.
    tap(r"Start (set \d+|warm-up|now)", scrolls=0)
    play_to_first_set()
    screenshot("rest")
    print(f"rest: {on_screen()}")
    tap("End workout", scrolls=0)
    tap("Finish early", scrolls=0)
    time.sleep(5)
    screenshot("done")
    done = on_screen()
    print(f"done: {done}")
    if "Nothing logged." in done:
        fail("The workout was not saved.")
    tap("Close", scrolls=0)
    # A second start reads back everything written above.
    adb("shell", "am", "force-stop", PKG)
    launch(".MainActivity", "second-start")
    for name in ("Week", "Food", "You"):
        tap(name, scrolls=0)
        screenshot(f"{name.lower()}-again")
    tap("Coach tips", scrolls=8)
    screenshot("tips")


def watch_log_a_set():
    """Goes past timed blocks and rests until a set can be logged."""
    for _ in range(8):
        if tap("Done set", required=False, scrolls=2):
            return
        if not (tap("Done", required=False, scrolls=0) or tap("Skip( exercise| rest)?", required=False, scrolls=2)):
            break
    fail("The watch player did not reach a block with a set.")


def watch():
    launch(".wear.MainActivity", "first-start")
    # The first tap on a workout asks for the sensor permissions, like on a new watch.
    tap(r"\d+ min.*", scrolls=6)
    for _ in range(8):
        screenshot("permission")
        if not tap("(?i)(allow|while using( the)? app|allow all the time|only this time)", required=False, scrolls=1):
            break
    for _ in range(10):
        time.sleep(5)
        if find("Done( set)?|Skip( exercise| rest)?") is not None:
            break
    check_alive("workout started")
    screenshot("player")
    print(f"player: {on_screen()}")
    watch_log_a_set()
    screenshot("after-set")
    print(f"after set: {on_screen()}")
    tap("End( workout)?", scrolls=6)
    tap("Save and end")
    time.sleep(5)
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
    if kind == "phone":
        prepare_phone()
        phone()
    else:
        watch()
    check_alive("end")
    # A library that R8 broke can catch its own error, and then only the log shows it.
    log = adb("logcat", "-d", check=False)
    broken = [line for line in log.splitlines()
              if re.search(r"Field \w+ for \S+ not found|(ClassNotFoundException|NoSuchMethod|NoSuchField).*com\.akash", line)]
    if broken:
        print("\n".join(broken[:20]))
        fail("R8 removed something that is used by name.")
    print(f"{kind} smoke test passed")


if __name__ == "__main__":
    main()
