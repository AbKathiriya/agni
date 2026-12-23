package com.akash.agni.ui

import android.app.Application
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.akash.agni.data.DayKind
import com.akash.agni.figure.Props
import com.akash.agni.ui.poster.*
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Baselines of the poster kit, in src/test/screenshots. Each poster copies a picture of the design, so the two
 * can be compared side by side.
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w390dp-h844dp-xhdpi", application = Application::class)
class PosterScreenshotTest {

    @get:Rule
    val compose = createComposeRule()

    private fun shoot(
        name: String,
        kind: DayKind,
        dark: Boolean = false,
        fontScale: Float = 1f,
        content: @Composable () -> Unit,
    ) {
        compose.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(
                LocalReducedMotion provides true,
                LocalDensity provides Density(density.density, fontScale),
            ) {
                PosterTheme(kind, dark, content)
            }
        }
        compose.onRoot().captureRoboImage("src/test/screenshots/$name.png")
    }

    @Test fun todayLegs() = shoot("poster_today_legs", DayKind.LEGS) { LegsToday() }

    @Test fun todayUpper() = shoot("poster_today_upper", DayKind.UPPER) {
        Today(
            "Wednesday", "Time\nto pull.", "Back and chest are fresh. Same weights, one more rep.", "640",
            strip("Thu walk", "Fri full", "Sat walk", "Sun rest", "Mon legs", "Tue walk", "Wed upper"),
        )
    }

    @Test fun todayFullDark() = shoot("poster_today_full_dark", DayKind.FULL, dark = true) {
        Today(
            "Friday", "Whole\nbody.", "Legs, back and core together. You did this in 43 min last week.", "520",
            strip("Sat walk", "Sun rest", "Mon legs", "Tue walk", "Wed upper", "Thu walk", "Fri full"),
        )
    }

    @Test fun todayFull() = shoot("poster_today_full", DayKind.FULL) {
        Today(
            "Friday", "Whole\nbody.", "Legs, back and core together. You did this in 43 min last week.", "520",
            strip("Sat walk", "Sun rest", "Mon legs", "Tue walk", "Wed upper", "Thu walk", "Fri full"),
        )
    }

    @Test fun todayWalk() = shoot("poster_today_walk", DayKind.WALK) {
        Today(
            "Thursday", "Just\nwalk.", "You slept 4 h 50 min. A 25-minute walk still counts.", "820",
            strip("Fri full", "Sat walk", "Sun rest", "Mon legs", "Tue walk", "Wed upper", "Thu walk"),
            start = "Start, 25 min",
        )
    }

    @Test fun todayRest() = shoot("poster_today_rest", DayKind.REST) {
        Today(
            "Sunday", "Rest\nwell.", "Six days done this week. Next up: legs, tomorrow at 6:40.", "1,130",
            strip("Mon legs", "Tue walk", "Wed upper", "Thu walk", "Fri full", "Sat walk", "Sun rest"),
            start = "Plan next week", rest = true,
        )
    }

    @Test
    @Config(qualifiers = "w360dp-h740dp-xhdpi")
    fun todayLargeFont() = shoot("poster_today_360_font150", DayKind.LEGS, fontScale = 1.5f) { LegsToday() }

    @Composable
    private fun LegsToday() = Today(
        "Monday", "Legs are\nready.", "They last worked on Friday. You slept 7 hours.", "410",
        strip("Tue walk", "Wed upper", "Thu walk", "Fri full", "Sat walk", "Sun rest", "Mon legs"),
    )

    private fun strip(vararg days: String): List<WeekDay> = days.mapIndexed { i, d ->
        val (label, kind) = d.split(" ")
        WeekDay(label, label, DayKind.valueOf(kind.uppercase()), if (i == days.lastIndex) DayState.TODAY else DayState.DONE)
    }

    @Composable
    private fun Today(
        day: String,
        title: String,
        why: String,
        left: String,
        week: List<WeekDay>,
        start: String = "Start, 45 min",
        rest: Boolean = false,
    ) {
        val c = PosterTheme.colors
        PosterScaffold(
            topBar = { PosterTopBar(label = day) { RoundIconButton(PosterIcons.Gear, "Settings", {}) } },
            title = { PosterTitle(title) },
            text = { PosterBody(why, widthFraction = if (rest) .75f else if (c.kind == DayKind.LEGS) .5f else .45f) },
            hero = HeroFigure.forDay(c.kind, c.dark, "Today's move"),
            actions = {
                if (rest) {
                    PillButton(start, {}, Modifier.fillMaxWidth())
                } else {
                    PosterActions(
                        { StartButton(start, {}, it) },
                        { PillButton("Adjust", {}, it, style = PillStyle.Soft) },
                    )
                }
            },
            sheet = {
                FoodLeftRow(left, {})
                WeekStrip(week)
            },
            sheetPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 12.dp),
            sheetArrangement = Arrangement.spacedBy(20.dp),
            bottomBar = { PosterNavBar(PosterTab.TODAY, {}) },
        )
    }

    @Test fun adjust() = shoot("poster_adjust", DayKind.LEGS) {
        PosterScaffold(
            topBar = { PosterTopBar(leading = { RoundIconButton(PosterIcons.Back, "Back", {}) }) },
            title = { PosterTitle("Make it fit.", size = 76.sp, maxLines = 1, lineHeight = .86f) },
            titleTop = 4.dp,
            text = { Spacer(Modifier.height(6.dp)) },
            sheetFills = true,
            sheetPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 22.dp, bottom = 20.dp),
            sheet = {
                SheetHeading("How much time do you have?")
                ChoiceTiles(listOf(Choice(20, "20", "minutes"), Choice(30, "30", "minutes"), Choice(45, "45", "minutes")), 20, {})
                SheetHeading("How do you feel?")
                ChoiceTiles(
                    listOf(Choice(0, "Tired", "lighter day"), Choice(1, "Okay", "as planned"), Choice(2, "Strong", "one rep more")),
                    1, {},
                )
                Column {
                    SheetHeading("4 moves. Big ones first.")
                    ListRow("Easy bike", "3 min")
                    ListRow("Goblet squat", "2 × 10")
                    ListRow("Romanian deadlift", "2 × 10")
                    ListRow("Plank", "2 × 30 s")
                }
                Spacer(Modifier.weight(1f))
                StartButton("Start, 20 min", {}, Modifier.fillMaxWidth())
            },
        )
    }

    @Test fun learn() = shoot("poster_learn", DayKind.LEGS) {
        PosterScaffold(
            topBar = {
                PosterTopBar(
                    leading = { RoundIconButton(PosterIcons.Back, "Back", {}) },
                    trailing = { RoundIconButton(PosterIcons.Voice, "Hear the steps", {}) },
                )
            },
            title = { PosterTitle("Goblet squat", size = 54.sp, maxLines = 1, lineHeight = .9f) },
            text = { PosterBody("Chest up, elbows down", Modifier.padding(top = 40.dp), .5f) },
            hero = HeroFigure(PosterPoses.squat, "Bottom of the squat", originX = .765f, dpPerUnit = 3.3f),
            actions = {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Stand", style = PosterType.label)
                    PosterSlider(1f, {}, "Move through the rep", Modifier.weight(1f))
                    Text("Sit", style = PosterType.label)
                }
            },
            floorGap = 20.dp,
            actionsBottom = 4.dp,
            sheetFills = true,
            fieldHeight = 436.dp,
            sheetPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 18.dp, bottom = 20.dp),
            sheet = {
                SegmentedTabs(listOf("How", "Mistakes", "Easier"), 0, {})
                Column {
                    Text("Brace your stomach.", style = PosterType.strong)
                    Text("Hold one dumbbell upright at your chest.", color = PosterTheme.colors.onSheetVariant, style = PosterType.detail)
                }
                Spacer(Modifier.weight(1f))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    StartButton("Start sets", {}, Modifier.weight(1f))
                    PillButton("Check my form", {}, style = PillStyle.Accent, icon = PosterIcons.Camera, fontSize = 17.sp, padding = 16.dp)
                }
            },
        )
    }

    @Test fun live() = shoot("poster_live", DayKind.LEGS) { Live() }

    @Test fun liveFullBody() = shoot("poster_live_full", DayKind.FULL) { Live() }

    @Composable
    private fun Live() {
        PosterScaffold(
            topBar = {
                PosterTopBar(
                    leading = { RoundIconButton(PosterIcons.Close, "End workout", {}) },
                    center = {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                            androidx.compose.material3.Icon(PosterIcons.Heart, "Heart rate", Modifier.size(22.dp))
                            Text("128", style = PosterType.text(17.sp, 600, 1f))
                        }
                    },
                    trailing = { RoundIconButton(PosterIcons.Voice, "Coach voice is on", {}) },
                )
            },
            title = {
                Column {
                    ProgressSegments(2, 8, Modifier.padding(top = 4.dp, bottom = 14.dp))
                    PosterTitle("Goblet squat", size = 40.sp, maxLines = 1, lineHeight = .95f)
                    Text("Set 2 of 3. Last time you did 11.", style = PosterType.body)
                }
            },
            text = {
                Column {
                    BigNumber("12", Modifier.padding(top = 17.dp).fillMaxWidth(.5f), size = 210.sp, lineHeight = .8f)
                    Text("reps to aim for", Modifier.padding(top = 8.dp), style = PosterType.text(20.sp, 600, 1.15f))
                    PosterBody("Knees out. Push the floor away.", Modifier.padding(top = 30.dp), .42f, weight = 700, size = 20.sp)
                }
            },
            hero = HeroFigure(PosterPoses.squat, "Bottom of the squat", originX = .713f, dpPerUnit = 3.3f),
            actions = {
                Stepper("12", "reps done", {}, {}, "Fewer reps", "More reps")
                Stepper("12.5", "kilograms", {}, {}, "Less weight", "More weight")
                PillButton("Set done", {}, Modifier.fillMaxWidth(), icon = PosterIcons.Check, height = 76.dp, fontSize = 24.sp)
                FloorTextButton("Something hurts", {}, Modifier.align(Alignment.CenterHorizontally))
            },
            floorGap = 28.dp,
            actionsBottom = 4.dp,
        )
    }

    @Test fun rest() = shoot("poster_rest", DayKind.LEGS, dark = true) {
        val c = PosterTheme.colors
        Column(Modifier.fillMaxSize().background(c.sheet).padding(horizontal = 20.dp).padding(bottom = 28.dp)) {
            Spacer(Modifier.height(68.dp))
            Text("Rest", color = c.onSheetVariant, style = PosterType.text(22.sp, 700, 1.2f))
            BigTimer(48)
            RestBar(48, 75)
            Spacer(Modifier.weight(1f))
            PosterTitle("How many more\ncould you do?", size = 38.sp, lineHeight = .98f)
            EffortTiles(2, {}, Modifier.padding(top = 16.dp, bottom = 16.dp))
            SheetCard(radius = 24.dp) {
                InfoLine("Set 3: 12 reps, 12.5 kg", "Just right. Next time, aim for 13 reps.") {
                    DayTile(DayKind.LEGS, DayState.DONE, Modifier.size(60.dp), 60.dp)
                }
            }
            Row(Modifier.padding(top = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                PillButton("+15 s", {}, style = PillStyle.Mist, height = 64.dp)
                PillButton("Start set 3", {}, Modifier.weight(1f), icon = PosterIcons.Play, height = 64.dp)
            }
        }
    }

    @Test fun done() = shoot("poster_done", DayKind.LEGS) {
        PosterScaffold(
            topBar = { PosterTopBar { RoundIconButton(PosterIcons.Close, "Close", {}) } },
            title = { PosterTitle("Legs,\ndone.", size = 118.sp, lineHeight = .82f) },
            titleTop = (-26).dp,
            text = { PosterBody("12 reps in every squat set. Aim for 13 next Monday.", Modifier.padding(top = 22.dp), .45f, weight = 650, size = 20.sp) },
            hero = HeroFigure(PosterPoses.cheer, "A man with both arms up", originX = .744f, dpPerUnit = 2.55f),
            sheetFills = true,
            fieldHeight = 494.dp,
            sheetPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 22.dp, bottom = 20.dp),
            sheetArrangement = Arrangement.spacedBy(18.dp),
            sheet = {
                StatRow(listOf(Stat("44", "minutes"), Stat("19", "sets"), Stat("128", "average pulse"), Stat("+60", "XP")))
                WeekStrip(strip("Tue walk", "Wed upper", "Thu walk", "Fri full", "Sat walk", "Sun rest", "Mon legs").map { it.copy(state = DayState.DONE) })
                Spacer(Modifier.weight(1f))
                Text("Dinner idea: dal fry and dahi give you 14 g of protein.", style = PosterType.row)
                PillButton("See you Tuesday", {}, Modifier.fillMaxWidth())
            },
            overlay = { ConfettiBurst() },
        )
    }

    @Test fun week() = shoot("poster_week", DayKind.LEGS) {
        PosterPage(
            header = {
                Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 22.dp, bottom = 16.dp)) {
                    Column(Modifier.weight(1f)) {
                        PosterTitle("Your week", size = 58.sp, maxLines = 1, lineHeight = .88f)
                        Text("Times come from your last 8 weeks.", Modifier.padding(top = 6.dp), style = PosterType.detail, color = PosterTheme.colors.onSheetVariant)
                    }
                    PillButton("Edit", {}, style = PillStyle.Mist, height = 44.dp, fontSize = 17.sp)
                }
            },
            bottomBar = { PosterNavBar(PosterTab.WEEK, {}) },
            contentPadding = PaddingValues(0.dp),
            contentArrangement = Arrangement.spacedBy((-24).dp),
        ) {
            DayBand(DayKind.LEGS, "Mon", "Legs and core", "6:40", detail = "45 min, 8 moves. Squat with 12.5 kg.", first = true)
            DayBand(DayKind.WALK, "Tue", "Incline walk", "7:10")
            DayBand(DayKind.UPPER, "Wed", "Back and chest", "6:40")
            DayBand(DayKind.WALK, "Thu", "Incline walk", "7:10")
            DayBand(DayKind.FULL, "Fri", "Whole body", "6:15")
            DayBand(DayKind.WALK, "Sat", "Long walk", "10:00")
            DayBand(DayKind.REST, "Sun", "Rest", "", detail = "One minute to plan next week.", height = 210.dp)
        }
    }

    @Test
    @Config(qualifiers = "w390dp-h1500dp-xhdpi")
    fun galleryLight() = shoot("poster_gallery_light", DayKind.LEGS) { Gallery() }

    @Test
    @Config(qualifiers = "w390dp-h1500dp-xhdpi")
    fun galleryDark() = shoot("poster_gallery_dark", DayKind.LEGS, dark = true) { Gallery() }

    @OptIn(ExperimentalLayoutApi::class)
    @Composable
    private fun Gallery() {
        val c = PosterTheme.colors
        Column(Modifier.fillMaxSize().background(c.sheet).padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            PosterTitle("22 workouts\nin 4 weeks", size = 58.sp, lineHeight = .9f)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                PillButton("Start", {})
                PillButton("Log food", {}, style = PillStyle.Accent, height = 44.dp, fontSize = 17.sp)
                PillButton("Edit", {}, style = PillStyle.Mist, height = 44.dp, fontSize = 17.sp)
                PillButton("Something hurts", {}, style = PillStyle.Danger, height = 44.dp, fontSize = 17.sp)
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                for (icon in listOf(
                    PosterIcons.Today, PosterIcons.Week, PosterIcons.Food, PosterIcons.You, PosterIcons.Gear, PosterIcons.Play,
                    PosterIcons.Pause, PosterIcons.Back, PosterIcons.Close, PosterIcons.Minus, PosterIcons.Plus, PosterIcons.Voice,
                    PosterIcons.Heart, PosterIcons.Check, PosterIcons.Camera, PosterIcons.Video, PosterIcons.Mic,
                )) androidx.compose.material3.Icon(icon, null, Modifier.size(24.dp))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                for (state in DayState.entries) DayTile(DayKind.LEGS, state, Modifier.weight(1f))
                for (kind in DayKind.entries) DayTile(kind, DayState.DONE, Modifier.weight(1f))
            }
            EffortTiles(null, {})
            SegmentedTabs(listOf("How", "Mistakes", "Easier"), 1, {})
            ProgressSegments(2, 8)
            MeterBar(.73f, "1,120 of 1,530 kcal eaten")
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                StatTile("77.6 kg", "2.4 kg down since October", Modifier.weight(1f))
                StatTile("−1.5 in", "off your waist", Modifier.weight(1f))
            }
            ListRow("Rotli", "140 kcal", badge = "2")
            ListRow("Gujarati dal, katori", "140 kcal", badge = "1")
            SheetCard(color = c.accent, contentColor = c.onAccent) { Text("Half an inch more unlocks a reward", style = PosterType.strong) }
            FoodLeftRow("410", {})
            Stepper("12", "reps done", {}, {}, "Fewer reps", "More reps", minusEnabled = false)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Switch(true, {})
                Switch(false, {})
                androidx.compose.material3.Button({}) { Text("Material") }
                androidx.compose.material3.TextButton({}) { Text("Cancel") }
            }
            androidx.compose.material3.OutlinedTextField("2 rotli, dal, chai", {}, Modifier.fillMaxWidth(), label = { Text("What did you eat?") })
            Row(Modifier.fillMaxWidth().height(110.dp)) {
                for (pose in listOf(PosterPoses.stand, PosterPoses.squat, PosterPoses.walk, PosterPoses.cheer)) {
                    FigureView(pose, null, Modifier.weight(1f).height(110.dp))
                }
                FigureView(PosterPoses.row, null, Modifier.weight(1f).height(110.dp), still = Props.bench(-16f, 25f, 40f))
            }
            FigureView(null, "No motion yet", Modifier.size(90.dp))
        }
    }
}
