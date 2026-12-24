"""Starts a release APK on a running emulator, taps through it and fails on any crash of the app.

usage: smoke.py phone|watch <apk>

R8 can remove code that is found only at run time. The build stays green and the app dies, so this
runs the screens that read the database, the settings and the bundled files.
"""
import os
import re
import subprocess
import sys
import tempfile
import time
import xml.etree.ElementTree as ET
import zipfile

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


def start_workout():
    """Opens today's workout from the Today screen and logs a set. The player is left open."""
    tap(r"Start, \d+ min")
    time.sleep(3)
    screenshot("learn")
    print(f"learn: {on_screen()}")
    play_to_first_set()
    # The first one can be a warm-up set, which is not saved. Log one more.
    tap(r"Start (set \d+|warm-up|now)", scrolls=0)
    play_to_first_set()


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
    # One tap on a saved meal. Typing into the food line arrived only some of the time on the emulator.
    tap("My usual lunch")
    screenshot("food-logged")
    if "Nothing logged yet." in on_screen():
        fail("The meal was not logged.")
    # The player reads the guide and draws the figures; finishing writes a workout session.
    tap("Today", scrolls=0)
    start_workout()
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


def check_native_alignment(apk):
    """A phone with 16 KB memory pages cannot load a library whose LOAD segments are aligned to less."""
    bad = []
    with zipfile.ZipFile(apk) as z, tempfile.TemporaryDirectory() as folder:
        libs = [n for n in z.namelist() if n.startswith("lib/") and n.endswith(".so")]
        for name in libs:
            out = subprocess.run(["readelf", "-lW", z.extract(name, folder)], capture_output=True, text=True, check=True)
            aligns = {int(line.split()[-1], 16) for line in out.stdout.splitlines() if line.split()[:1] == ["LOAD"]}
            print(f"{name}: LOAD alignment {', '.join(hex(a) for a in sorted(aligns))}")
            if not aligns or min(aligns) < 0x4000:
                bad.append(name)
    if not libs or bad:
        fail(f"Native libraries not aligned for 16 KB pages: {bad or 'none found'}")


def camera_check():
    """ML Kit is found by name at run time and runs native code, so R8 can break it without a build error."""
    adb("shell", "am", "force-stop", PKG)
    launch(".MainActivity", "camera-start")
    tap("Today", scrolls=0)
    tap("Settings", scrolls=0)
    tap(r"Camera form check \(test\)", scrolls=8)
    screenshot("camera-setting")
    tap("Back", scrolls=8)
    tap("Week", scrolls=0)
    tap("Thighs", scrolls=10)
    tap("Goblet squat", scrolls=10)
    tap("Check my form", scrolls=6)
    adb("shell", "pm", "grant", PKG, "android.permission.CAMERA")
    tap("Open camera", scrolls=0)
    # A hint is shown only once a frame from the camera has been through the pose detector.
    hints = "Step into the picture|Step back|Show your whole side|Turn side-on"
    for _ in range(20):
        if find(hints) is not None:
            break
        time.sleep(3)
    else:
        fail(f"No frame from the camera was read. On screen: {on_screen()}")
    # A detector that fails on every frame reports itself after a while.
    time.sleep(10)
    screenshot("camera-live")
    print(f"camera: {on_screen()}")
    if find("No picture\\.") is not None or find(hints) is None:
        fail(f"The camera check stopped reading frames. On screen: {on_screen()}")
    check_alive("camera check")
    tap("Start the countdown", scrolls=0)
    for _ in range(10):
        if find("Stop") is not None:
            break
        time.sleep(2)
    tap("Stop", scrolls=0)
    time.sleep(3)
    screenshot("camera-result")
    print(f"camera result: {on_screen()}")
    check_alive("camera result")
    log = adb("logcat", "-d", check=False)
    broken = [line for line in log.splitlines()
              if re.search(r"UnsatisfiedLinkError|JNI DETECTED ERROR|Invalid component registrar"
                           r"| E .*(?i:mlkit|xeno|PoseDetect|ComponentDiscovery)", line)]
    if broken:
        print("\n".join(broken[:30]))
        fail("The log has ML Kit or JNI errors.")


def watch_log_a_set():
    """Goes past timed blocks and rests until a set can be logged."""
    for _ in range(8):
        # The emulator has no heart rate sensor to start, and the app says so.
        tap("OK", required=False, scrolls=0)
        if tap("Set done|Done set", required=False, scrolls=0):
            return
        if not (tap("Done", required=False, scrolls=0) or tap("Skip( exercise)?", required=False, scrolls=2)):
            break
    fail("The watch player did not reach a block with a set.")


def watch_start_workout():
    """From the watch's first screen into the player of a strength workout."""
    # A strength day, whatever today is: its row below, or today's button when it is today's workout.
    # The first start asks for the sensor permissions, like on a new watch.
    if not tap(r"Legs \+ core", required=False, scrolls=8):
        tap("Start|Again", scrolls=0)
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


def watch():
    # A plugged-in watch shows its charging screen over the app.
    adb("shell", "dumpsys", "battery", "unplug", check=False)
    launch(".wear.MainActivity", "first-start")
    watch_start_workout()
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


def watch_tile():
    """Asks the watch to show today's tile. Not every emulator image can (it needs renderer 1.6), so only a
    crash fails; what was on screen is in the log and the screenshot."""
    service = f"{PKG}/.wear.widget.TodayWidgetService"
    surface = ["shell", "am", "broadcast", "-a"]
    print(adb(*surface, "com.google.android.wearable.app.DEBUG_SURFACE", "--es", "operation", "add-tile",
              "--ecn", "component", service, check=False))
    print(adb(*surface, "com.google.android.wearable.app.DEBUG_SYSUI", "--es", "operation", "show-tile",
              "--ei", "index", "0", check=False))
    time.sleep(8)
    screenshot("tile")
    print(f"tile: {on_screen()}")
    crashes = adb("logcat", "-d", "-b", "crash", check=False)
    if PKG in crashes:
        fail("The app crashed (tile).")


def wake():
    adb("wait-for-device")
    # A watch turns its screen off after seconds, and the taps then go to the watch face.
    adb("shell", "svc", "power", "stayon", "true", check=False)
    adb("shell", "settings", "put", "system", "screen_off_timeout", "1800000", check=False)
    adb("shell", "input", "keyevent", "KEYCODE_WAKEUP", check=False)


def main():
    kind, apk = sys.argv[1], sys.argv[2]
    os.makedirs(OUT, exist_ok=True)
    wake()
    adb("install", "-r", apk)
    adb("logcat", "-c")
    if kind == "phone":
        prepare_phone()
        check_native_alignment(apk)
        phone()
        camera_check()
    else:
        watch()
        watch_tile()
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
