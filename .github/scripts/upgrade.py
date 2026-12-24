"""Installs one release APK over another on a running emulator, the way his phone updates, and checks that
nothing he entered is lost.

usage: upgrade.py phone|watch <old.apk> <new.apk>

Unit tests cover each migration on its own. Only this runs the old app, then the new one on the same files.
Both APKs must be signed with the same key. The taps that enter data run on the OLD app, so they must match
its texts: when a branch renames a button that they use, keep both texts in the pattern.
"""
import json
import os
import sqlite3
import subprocess
import sys
import tempfile
import time

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))  # "python3 -I" leaves it out
import smoke
from smoke import PKG, adb, check_alive, fail, find, on_screen, screenshot, tap

DATA = f"/data/data/{PKG}"
# Wednesday 30 December 2026, 12:00 in California: two days after smoke.py's Monday, so there is a second
# strength workout to leave unfinished.
SECOND_DAY = "1798660800000"
# Rows that the app may rewrite when it starts: each day's record is worked out again.
REWRITTEN = {"day_records"}
SKIPPED = {"android_metadata", "room_master_table", "sqlite_sequence"}


def root():
    """Reading the files of a release app needs root; without it every read would come back empty."""
    adb("root", check=False)
    adb("wait-for-device")
    if "uid=0" not in adb("shell", "id"):
        fail("This emulator image gives no root.")


def install(apk):
    print(adb("install", "-r", apk))


def first_start(activity):
    """A first start that only creates the files. The old app may die in it: DataStore before 1.1.3 could
    crash while the settings file did not exist yet. An update never meets that, and smoke.yml starts a fresh
    install of the new one."""
    adb("shell", "am", "start", "-W", "-n", f"{PKG}/{activity}", check=False)
    time.sleep(10)
    adb("shell", "am", "force-stop", PKG)
    adb("logcat", "-b", "all", "-c")


def type_weight(kg):
    """Into the first field of the check-in dialog, which is the weight. The emulator sometimes drops the
    text, so it is read back."""
    for _ in range(3):
        fields = [n for n in smoke.nodes() if n.get("class") == "android.widget.EditText"]
        if not fields:
            break
        smoke.tap_node(fields[0])
        adb("shell", "input", "text", kg)
        time.sleep(2)
        if find(kg) is not None:
            return
    fail(f"Could not type the weight. On screen: {on_screen()}")


def read_file(path):
    return adb("shell", f"cat {DATA}/{path} 2>/dev/null || true")


def database():
    """(user_version, {table: (key columns, [row as a dict])}) of a stopped app, after an integrity check."""
    with tempfile.TemporaryDirectory() as folder:
        for name in adb("shell", "ls", f"{DATA}/databases").split():
            if name.startswith("agni.db"):
                adb("pull", f"{DATA}/databases/{name}", os.path.join(folder, name))
        db = sqlite3.connect(os.path.join(folder, "agni.db"))
        db.row_factory = sqlite3.Row
        integrity = [row[0] for row in db.execute("PRAGMA integrity_check")]
        if integrity != ["ok"]:
            fail(f"The database is damaged: {integrity[:5]}")
        version = db.execute("PRAGMA user_version").fetchone()[0]
        tables = {}
        for (table,) in db.execute("SELECT name FROM sqlite_master WHERE type = 'table'").fetchall():
            if table in SKIPPED:
                continue
            columns = db.execute(f"PRAGMA table_info(`{table}`)").fetchall()
            key = [c["name"] for c in sorted(columns, key=lambda c: c["pk"]) if c["pk"]]
            tables[table] = (key, [dict(row) for row in db.execute(f"SELECT * FROM `{table}`")])
        db.close()
    return version, tables


def check_database(before, after):
    """Every row of the old app is still there with the same values. New columns and rows are fine."""
    print(f"user_version: {before[0]} -> {after[0]}, integrity_check: ok")
    lost = []
    for table, (key, rows) in sorted(before[1].items()):
        if table not in after[1]:
            lost.append(f"table {table} is gone")
            continue
        new_rows = after[1][table][1]
        print(f"  {table}: {len(rows)} rows -> {len(new_rows)}")
        by_key = {tuple(r[c] for c in key): r for r in new_rows}
        for row in rows:
            found = by_key.get(tuple(row[c] for c in key))
            if found is None:
                lost.append(f"{table}: row gone: {row}")
                continue
            changed = {c: (v, found.get(c)) for c, v in row.items() if c not in found or found[c] != v}
            if changed and table in REWRITTEN:
                print(f"    rewritten by the app: {changed}")
            elif changed:
                lost.append(f"{table} {[row[c] for c in key]}: changed {changed}")
    if lost:
        print("\n".join(lost[:40]))
        fail(f"The update lost or changed data ({len(lost)} differences, see above).")


def settings():
    """The DataStore file as {key: encoded value}. It is a protobuf map: field 1 entries of (key, value)."""
    path = f"{DATA}/files/datastore/settings.preferences_pb"
    data = subprocess.run(["adb", "exec-out", "cat", path], capture_output=True, check=True).stdout

    def fields(chunk):
        i = 0
        while i < len(chunk):
            i += 1  # every tag here is one byte, and every field is length-delimited
            length = shift = 0
            while True:
                byte = chunk[i]
                length |= (byte & 0x7F) << shift
                shift, i = shift + 7, i + 1
                if byte < 0x80:
                    break
            yield chunk[i:i + length]
            i += length

    return {key.decode(): value for key, value in (tuple(fields(entry)) for entry in fields(data))}


def check_settings(before, after):
    # These say what happened last, not what he chose.
    changed = [k for k, v in before.items() if not k.startswith(("backup_", "sleep_")) and after.get(k) != v]
    print(f"settings: {len(before)} keys -> {len(after)}: {', '.join(sorted(after))}")
    if changed:
        fail(f"The update lost or changed settings: {[(k, before[k], after.get(k)) for k in changed]}")


def logged_sets(text):
    """(exercise, set, reps, kg) of every set in a session.json or a watch outbox file."""
    return [(s.get("ex"), s.get("i"), s.get("reps"), s.get("kg")) for s in json.loads(text)["sets"]]


def stop_app():
    adb("shell", "input", "keyevent", "KEYCODE_HOME")
    time.sleep(3)
    adb("shell", "am", "force-stop", PKG)
    time.sleep(2)


# ---------- phone ----------

def enter_phone_data():
    """A finished workout on Monday; on Wednesday a meal, a weight, a setting and an unfinished workout."""
    smoke.launch(".MainActivity", "old-first-start")
    tap("Today", scrolls=0)
    smoke.start_workout()
    tap("End workout", scrolls=0)
    tap("Finish early", scrolls=0)
    time.sleep(5)
    if "Nothing logged." in on_screen():
        fail("The old app did not save the workout.")
    tap("Close", scrolls=0)
    adb("shell", "am", "force-stop", PKG)
    adb("shell", "cmd", "alarm", "set-time", SECOND_DAY)
    smoke.launch(".MainActivity", "old-second-day")
    tap("Settings", scrolls=0)
    tap("Dark", scrolls=8)
    tap("Back", scrolls=8)
    tap("Food", scrolls=0)
    tap("My usual lunch")
    tap("You", scrolls=0)
    tap("Check in", scrolls=8)
    type_weight("81.5")
    tap("Save", scrolls=0)
    screenshot("old-you")
    tap("Today", scrolls=0)
    smoke.start_workout()
    screenshot("old-unfinished")
    stop_app()


def check_resume():
    """The workout that was running at the update goes on with its sets, and saves them."""
    before = logged_sets(read_file("files/session.json"))
    if not before:
        fail("The old app left no unfinished workout with sets.")

    def check():
        screenshot("new-today")
        print(f"today: {on_screen()}")
        now = logged_sets(read_file("files/session.json") or '{"sets": []}')
        if now != before:
            fail(f"The running workout changed with the update: {before} -> {now}")
        tap("Resume workout")
        time.sleep(3)
        screenshot("new-resumed")
        print(f"resumed: {on_screen()}")
        tap("End workout", scrolls=0)
        tap("Finish early", scrolls=0)
        time.sleep(5)
        screenshot("new-done")
        print(f"done: {on_screen()}")
        tap("Close", scrolls=0)

    return before, check


def phone(old, new):
    root()
    install(old)
    first_start(".MainActivity")
    smoke.prepare_phone()  # after the first start, right before the data: the clock can drift back
    if "Dec 28" not in adb("shell", "date"):
        fail("The emulator's date did not stay on Monday 28 December.")
    enter_phone_data()
    check_alive_log("old app")
    db_before, settings_before = database(), settings()
    sets, resume = check_resume()
    for table in ("workout_sessions", "set_logs", "food_logs", "measurements"):
        if not db_before[1].get(table, (None, []))[1]:
            fail(f"No data to lose: the old app left {table} empty. Tables: {sorted(db_before[1])}")
    install(new)
    smoke.launch(".MainActivity", "after-update")
    resume()
    for name in ("Week", "Food", "You", "Today"):
        tap(name, scrolls=0)
        screenshot(f"new-{name.lower()}")
        print(f"{name}: {on_screen()}")
        if name == "Food" and "Nothing logged yet." in on_screen():
            fail("The meal does not show after the update.")
    stop_app()
    db_after = database()
    check_database(db_before, db_after)
    check_settings(settings_before, settings())
    saved = [(r["exerciseId"], r["setIndex"], r["reps"], r["weightKg"]) for r in db_after[1]["set_logs"][1]]
    missing = [s for s in sets if not any(s[:3] == row[:3] and abs(s[3] - row[3]) < 0.01 for row in saved)]
    if missing:
        fail(f"Sets of the resumed workout were not saved: {missing} not in {saved}")
    print(f"the {len(sets)} sets of the unfinished workout were resumed and saved")


# ---------- watch ----------

def watch(old, new):
    root()
    adb("shell", "dumpsys", "battery", "unplug", check=False)
    install(old)
    adb("logcat", "-c")
    smoke.launch(".wear.MainActivity", "old-first-start")
    smoke.watch_start_workout()
    smoke.watch_log_a_set()
    screenshot("old-unfinished")
    stop_app()
    check_alive_log("old app")
    before = logged_sets(read_file("files/session.json"))
    if not before:
        fail("The old watch app left no unfinished workout with sets.")
    install(new)
    smoke.launch(".wear.MainActivity", "after-update")
    time.sleep(5)
    screenshot("new-first")
    print(f"after update: {on_screen()}")
    now = logged_sets(read_file("files/session.json") or '{"sets": []}')
    if now != before:
        fail(f"The running workout changed with the update: {before} -> {now}")
    tap("Resume( workout)?", required=False, scrolls=2)
    tap("End( workout)?", scrolls=6)
    tap("Save and end")
    time.sleep(5)
    screenshot("new-after-end")
    saved = [logged_sets(read_file(f"files/outbox/{name}")) for name in
             adb("shell", f"ls {DATA}/files/outbox", check=False).split() if name.endswith(".json")]
    if not any(all(s in sets for s in before) for sets in saved):
        fail(f"The sets of the resumed workout are not in the outbox for the phone: {before} not in {saved}")
    print(f"the {len(before)} sets of the unfinished workout were resumed and saved")


def check_alive_log(step):
    if PKG in adb("logcat", "-d", "-b", "crash", check=False):
        fail(f"The app crashed ({step}).")


def main():
    kind, old, new = sys.argv[1:4]
    os.makedirs(smoke.OUT, exist_ok=True)
    smoke.wake()
    (phone if kind == "phone" else watch)(old, new)
    check_alive_log("end")
    print(f"{kind} upgrade test passed")


if __name__ == "__main__":
    main()
