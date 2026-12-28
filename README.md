# Agni — personal fitness app

Kotlin + Jetpack Compose, Android 8.0+ (minSdk 26). Built for one person: no accounts, no server, everything stays on the phone.

## Build and install

1. Install the latest **Android Studio** and open this folder (File › Open › `agni`).
2. Let Gradle sync. If Studio offers to upgrade the Android Gradle Plugin or libraries, see "Versions" below before accepting.
3. On your phone: Settings › About phone › Software information › tap **Build number** 7 times, then Settings › Developer options › turn on **USB debugging** (or Wireless debugging).
4. Plug the phone in, pick it in the device dropdown and press **Run**.

For a standalone APK: Build › Build App Bundle(s) / APK(s) › Build APK(s).

## Cloud builds and signing

Every push to `main` builds an APK and a Play bundle (.aab) on GitHub Actions and publishes them as a release. Builds are signed with `signing/agni-upload.jks` when the repo secret `AGNI_KEYSTORE_PASSWORD` is set (Settings › Secrets and variables › Actions). Android only installs an update over an existing app when it trusts the signature.

**Key rotation.** `signing/agni-upload.jks` has been in this public repo since October 2026, so anybody can try to guess its password offline. Run `signing/new-key.sh` once on your computer. It makes a new key and saves it as the secrets `AGNI_NEW_KEYSTORE_B64` and `AGNI_NEW_KEYSTORE_PASSWORD`. From the next build, `signing/sign.sh` signs both apps with the new key and adds the proof that it replaces the old one. Android 9+ installs that build over the old app and keeps your data. After that, the phone refuses a build that has only the old key.

- Keep the old key file, its secret and both new secrets. Each build needs all of them.
- Keep a copy of the new key. If you lose it, you must uninstall Agni to update it, and that deletes your data.
- Update the watch app too. The phone and the watch need the same key to see each other.
- The Play bundle (.aab) still uses the old key as the upload key. If you publish on Google Play, change that first.
- `.github/workflows/key-rotation-test.yml` tests this on an emulator with throwaway keys.

## First launch

1. Today › the settings button › **Allow** under Health Connect, and allow all permissions.
2. In **Samsung Health**: Settings › Health Connect › allow sharing of steps, heart rate, active calories, exercise and weight.
3. You › log your weight and measurements once to set your baseline (waist at the navel, hips and thigh at the widest point).
4. After your first workout, or from the second day, Agni asks if you want gym alerts. They stay off until you say yes.

## What's in it

| Area | What it does |
| --- | --- |
| Today | The workout for today and the reason for it, one Start button, calories left, the week, protein, steps, bank and streak |
| Adjust | You have 20, 30 or 45 minutes, and you are tired, okay or strong: the workout changes at once |
| Player | How to do the move before the first set, reps and weights from your last session, the next goal, rest timer, coach voice, swaps for a busy machine, "Something hurts". It goes on after a call, a restart or an update |
| Feel | Each exercise says in one line where you feel it when it is right and in one line where it must not hurt, with a body picture of the target muscles. During the set, the rest and in the guide, on both devices |
| Form guide | Setup, steps, breathing, common mistakes and an easier version of each exercise, with a figure that you move with a slider |
| Camera check | A test, off by default (Settings): films a set of six moves from the side, counts the reps and looks for large faults. No video is saved or sent |
| Widgets | Phone: today's workout with Start, and the calories left with Log food. Watch: today's workout with Start (a widget on Wear OS 7, a tile on Wear OS 4 to 6) |
| Week | The plan with your usual times; move or swap a day, log an activity, history |
| Food | Type or say "3 rotli, dal, chai" and confirm the list; undo; quick meals; your own recipes per katori; 101 foods in home portions |
| You | Month, weight and waist trend, journal, check-ins, weekly review, rewards, tips |
| Settings | Goals, units, gym coach, voice, theme, Health Connect, export and weekly backup, updates |

### How the gym coach decides

The first line that applies wins (`shared/.../coach/DayAdvice.kt`): pain or sickness, less than 5 hours of sleep, muscles that worked in the last 40 hours, no strength workout for 10 days, less than 6 hours of sleep or tired, little time, a missed strength day, the planned workout. The limits are a judgement, not a medical rule. The weekly plan changes its sets and reps over six weeks, with one easier week.

Weights go up by the smallest step of the equipment (dumbbells 5 lb), and only after you reach the top of the rep range. If the next dumbbell is a big jump, you do more reps first.

**Alerts** (`AlertPlanner.kt`): one 45 minutes before your usual time, which Agni learns from the last 8 weeks, and one later alert for a 20-minute workout. Never on rest days, in quiet hours or after a workout, and never more than two alerts a day in total. If you ignore them, they become fewer and then stop.

The guide and the coach do not replace a trainer or a doctor.

### How the motivation system works

- **Weekly calorie bank**: a day with food in two or more meals and at least 1,000 kcal banks what is left under the target, at most 200 kcal a day (Mon–Sun). Eating over the target comes out of the bank. When the bank reaches your treat's calories, the treat fits your week.
- **Streak**: a day is on track when that food is logged, the calories are within the target (or covered by the bank), and the day's workout is done. A walk day also counts with the step goal; a rest day needs no workout. Today never breaks the streak until it is over.
- **Freezes**: start with 1, earn 1 for each 7 on-track days (max 3). A missed day uses a freeze and keeps the streak.
- **XP** for workouts, food, on-track days, protein, steps, the journal, weekly measurements, 7-day streaks, and for coming back after a missed workout.

## Things to know

- **Your data** is only on your phone. Settings › Your data exports everything to one file and restores it. The weekly backup writes to a folder that you choose. A folder on the phone is lost with the phone, so export to Drive now and then.
- **Heart rate during workouts**: the phone reads it from Health Connect, which Samsung Health fills in batches, so it can lag a few minutes. When the watch runs the same workout, the phone shows its live heart rate instead.
- **Exercise photos** come from [free-exercise-db](https://github.com/yuhonas/free-exercise-db) (public domain). The figures are drawn by the app.
- **Food values are home-cooking averages.** Adjust a food in the app, or make a recipe from its ingredients.
- **Speech** for food uses the phone's speech service in Indian English.
- **Versions** are pinned in `gradle/libs.versions.toml`: AGP 9.5.3, Gradle 9.6.1, Kotlin 2.3.21, target SDK 36, compile SDK 36 for the phone and 37 for the watch (its widget library, alpha, needs it). Release builds are shrunk with R8; a push to a branch also starts both apps on emulators ("Smoke test"), because R8 can remove code that is only found at run time. Add a keep rule in `proguard-rules.pro` when that happens.

## Tips

You › Tips shows what the last 7 finished days suggest: calories, protein, sweet chai, late dinners, weekends, strength sessions, steps, weight pace and sleep. The rules are in `domain/Coach.kt`.

## Tests and release gate

`./gradlew testDebugUnitTest` runs the unit tests of every module, screenshot tests included. GitHub Actions runs them on every branch ("Check branch") and again on `main` before a release ("Build APK"). If a test fails, nothing is released. A release also stops if the `AGNI_KEYSTORE_PASSWORD` secret is empty.

Branch builds do not get the signing secret. Their APKs are signed with a temporary debug key, so they can't be installed over the app from a release. Do not uninstall Agni to try one: that deletes your data.

## Units

Settings › Units switches body and lifting weight between kg and lb, and height and measurements between inches and cm. The check-in dialog has its own unit chips, converts anything already typed and remembers your choice. Everything is stored as kg / inches / cm underneath, so switching never changes your history.

## Watch workouts and steps

Workouts recorded on the Galaxy Watch (or anything else that writes to Health Connect) are imported into the history on Week with duration, calories, average heart rate, steps and distance. Each one is imported once; deleting it here hides it without touching Samsung Health. If it overlaps a workout run in Agni, its watch stats are merged into that workout instead of creating a duplicate. An imported session counts for the day's plan when it lasts 20+ minutes, and on strength days only when it's a strength-type session.

## Galaxy Watch app

`wear/` is Agni for Wear OS (built for the Galaxy Watch Ultra, works on any Wear OS 3+ watch). Run the whole workout from your wrist:

- Opens on today's workout from the phone (including swaps and activities); other workouts are one swipe down. Without the phone nearby it falls back to the default weekly plan.
- Same player as the phone: reps and weight steppers pre-filled from your last session with the same progression hint, rest timer with buzzes, timed sets with "switch sides", cardio countdowns.
- Live heart rate about once a second from the watch sensors (Health Services), plus total calories.
- **Phone and watch show the same workout.** Start on either one: the other shows the same exercise, set and timer, and buttons on both work. A workout that starts on the phone opens Agni on the watch (or shows a notification there). Ending or discarding it on one ends it on the other. Out of reach, each goes on alone, and the newer state wins when they meet again. The rules are in `shared/.../sync/LiveSync.kt`.
- Keeps running with the screen off; an icon on the watch face brings you back.
- When you finish, the workout goes to the phone app: sets and weights (so next time's pre-fill is right), average heart rate, active calories, XP, streak and the Health Connect exercise entry. If the phone isn't connected, the watch holds it and sends it later.

### Install it on the watch

The watch app isn't on Google Play, so you install it once with `adb` (later builds install the same way, over the old one).

1. Update the phone app to the same build first. Both must be signed with the same key (see "Cloud builds and signing"), or the watch and phone can't see each other.
2. Watch: Settings › About watch › Software information › tap **Software version** 5 times. Then Settings › Developer options › turn on **ADB debugging** and **Wireless debugging**. Keep the watch on the same Wi-Fi as your computer.
3. In Wireless debugging, tap **Pair new device**. On the computer: `adb pair <ip>:<pairing port>` and type the code, then `adb connect <ip>:<port>` (the port on the main Wireless debugging screen).
4. Download `agni-wear-N.apk` from the latest release and run `adb install -r agni-wear-N.apk`.
5. Open Agni on the phone once, then Agni on the watch. The bottom line says "Synced with your phone" when the plan has arrived. Allow the sensor and physical activity permissions when you start the first workout.

Turn ADB debugging off afterwards to save battery. Branch builds (the "Check branch" workflow) put both APKs in the run's artifacts instead of a release.

## Updates

The app checks GitHub for a newer build when you open Today, and Settings has a "Check for updates" button. Tap **Update now**, then **Install**. Before the install, Agni examines the file's app name, version and signature. The first time, Android asks you to allow Agni to install apps; allow it, come back and tap Install again. Your data is kept.

## Changing things

- Workout plan and exercises: `shared/src/main/java/com/akash/agni/data/Training.kt`
- Food list: `assets/foods.json` (seeded on first launch only; uninstall/clear data to reseed)
- Streak, bank and step rules: `domain/DayRules.kt`; XP values: `domain/Engine.kt`
- Camera check: `shared/.../form/` (angles, reps, faults), `ui/form/` (screens)
- Widgets: `widget/`
- Exercise guide: `assets/guide.json`; figures: `shared/.../figure/`
- Where you feel each exercise: `shared/.../data/Feel.kt`; the body picture: `shared/.../figure/BodyMap.kt`
- Coach rules: `shared/src/main/java/com/akash/agni/coach/`
- Colors, type and shared screen parts: `ui/poster/`
- App icon: `res/drawable/ic_launcher_foreground.xml`
- Watch screens: `wear/src/main/java/com/akash/agni/wear/ui/`; phone ↔ watch sync format: `shared/.../sync/WearProtocol.kt`
- The workout plan and units live in `shared/` because both apps use them

## Not built yet

Progress photos, barcode scanning, watch face complications.

## Fonts

Anek Latin (a variable font) is bundled under `res/font`. It is licensed under the SIL Open Font License 1.1.

## Screenshots

`./gradlew recordRoborazziDebug` renders key screens (Roborazzi + Robolectric, no device needed). Baselines live in the repo under `app/src/test/screenshots/`; images that a test writes to `app/build/outputs/roborazzi/` stay local. To record baselines without a local Android SDK, push a branch commit with `[record]` in its message: the "Record generated files" workflow renders them (and the Room schemas in `app/schemas/`) and commits them to the branch.
