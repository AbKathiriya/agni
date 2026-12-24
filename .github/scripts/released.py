"""One-off: published release over published release. usage: released.py phone|watch <old.apk> <new.apk>"""
import os
import sys
import time

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import smoke
import upgrade
from smoke import PKG, adb, check_alive, fail, find, on_screen, screenshot, tap


def tab(name):
    """The bottom bar's item. The old food screen has the word "Today" at the top as well."""
    found = [n for n in smoke.nodes() if name in (n.get("text"), n.get("content-desc"))]
    if not found:
        fail(f"No {name} tab. On screen: {on_screen()}")
    smoke.tap_node(max(found, key=lambda n: int(n.get("bounds").split("][")[1].split(",")[1][:-1])))
    check_alive(f"tab {name}")


def old_set():
    for _ in range(14):
        if tap("Done set", required=False, scrolls=1):
            return
        for button in ("Finish this block", "Done", "Skip rest", "(?i)allow"):
            if tap(button, required=False, scrolls=0):
                break
        else:
            time.sleep(3)
    fail(f"No set reached. On screen: {on_screen()}")


def phone(old, new):
    smoke.prepare_phone()
    upgrade.install(old)
    adb("logcat", "-c")
    smoke.launch(".MainActivity", "old-first-start")
    tap("(?i)allow", required=False, scrolls=0)
    screenshot("old-today")
    print(f"old today: {on_screen()}")
    tab("Food")
    tap(r"\+ My usual lunch")
    screenshot("old-food")
    tab("Today")
    tap("Start workout")
    time.sleep(3)
    tap("(?i)allow", required=False, scrolls=0)
    old_set()
    old_set()
    tap("End workout", scrolls=0)
    tap("Save and finish", scrolls=0)
    time.sleep(5)
    screenshot("old-done")
    print(f"old done: {on_screen()}")
    tap("Back to today")
    tab("Progress")
    tap("Log weight & measurements")
    tap("Weight", scrolls=0)
    adb("shell", "input", "text", "81.5")
    time.sleep(1)
    tap("Save", scrolls=0)
    screenshot("old-progress")
    tab("Today")
    tap("Settings", scrolls=0)
    tap("Dark", scrolls=8)
    tap(r"Pounds \(lb\)", scrolls=8)
    screenshot("old-settings")
    tap("Back", scrolls=8)
    upgrade.stop_app()
    upgrade.check_alive_log("old app")
    before, settings = upgrade.database(), upgrade.settings()
    for table in ("workout_sessions", "set_logs", "food_logs", "measurements"):
        if not before[1].get(table, (None, []))[1]:
            fail(f"The old app left {table} empty.")
    upgrade.install(new)
    smoke.launch(".MainActivity", "after-update")
    for name in ("Today", "Week", "Food", "You"):
        tap(name, scrolls=0)
        screenshot(f"new-{name.lower()}")
        print(f"new {name}: {on_screen()}")
        if name == "Food" and "Nothing logged yet." in on_screen():
            fail("The meal does not show after the update.")
    if not tap(".*179[.,]7.*", required=False, scrolls=8):
        fail("The weight (81.5 kg = 179.7 lb) does not show after the update.")
    upgrade.stop_app()
    after = upgrade.database()
    upgrade.check_database(before, after)
    upgrade.check_settings(settings, upgrade.settings())


def watch_start(apk, name):
    """Installs and starts; says whether it runs, and prints the crash if it does not."""
    upgrade.install(apk)
    adb("logcat", "-c")
    adb("shell", "input", "keyevent", "KEYCODE_WAKEUP", check=False)
    print(adb("shell", "am", "start", "-W", "-n", f"{PKG}/.wear.MainActivity", check=False))
    time.sleep(25)
    screenshot(name)
    crash = adb("logcat", "-d", "-b", "crash", check=False)
    alive = adb("shell", "pidof", PKG, check=False).strip()
    ok = bool(alive) and PKG not in crash
    print(f"RESULT {name}: starts={'YES' if ok else 'NO'}; on screen: {on_screen()}")
    print(crash[:6000])
    return ok


def watch(old, new):
    adb("shell", "dumpsys", "battery", "unplug", check=False)
    print(adb("shell", "getprop ro.build.fingerprint; getprop ro.build.version.sdk"))
    print("reduce_motion:", adb("shell", "settings get global reduce_motion", check=False))
    results = [watch_start(old, "wear-18"), watch_start(new, "wear-19")]
    if not all(results):
        sys.exit(1)


if __name__ == "__main__":
    kind, old, new = sys.argv[1:4]
    os.makedirs(smoke.OUT, exist_ok=True)
    smoke.wake()
    (phone if kind == "phone" else watch)(old, new)
    print(f"{kind} released upgrade passed")
