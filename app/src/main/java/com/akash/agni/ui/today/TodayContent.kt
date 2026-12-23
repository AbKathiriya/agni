package com.akash.agni.ui.today

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.akash.agni.data.DayKind
import com.akash.agni.figure.ExercisePoses
import com.akash.agni.ui.poster.FloorTextButton
import com.akash.agni.ui.poster.FoodLeftRow
import com.akash.agni.ui.poster.HeroFigure
import com.akash.agni.ui.poster.ListRow
import com.akash.agni.ui.poster.MeterBar
import com.akash.agni.ui.poster.PillButton
import com.akash.agni.ui.poster.PillStyle
import com.akash.agni.ui.poster.PosterActions
import com.akash.agni.ui.poster.PosterBody
import com.akash.agni.ui.poster.PosterIcons
import com.akash.agni.ui.poster.PosterNavBar
import com.akash.agni.ui.poster.PosterPoses
import com.akash.agni.ui.poster.PosterScaffold
import com.akash.agni.ui.poster.PosterTab
import com.akash.agni.ui.poster.PosterTheme
import com.akash.agni.ui.poster.PosterTitle
import com.akash.agni.ui.poster.PosterTopBar
import com.akash.agni.ui.poster.PosterType
import com.akash.agni.ui.poster.RoundIconButton
import com.akash.agni.ui.poster.SheetCard
import com.akash.agni.ui.poster.SheetHeading
import com.akash.agni.ui.poster.StartButton
import com.akash.agni.ui.poster.StatTile
import com.akash.agni.ui.poster.WeekStrip
import com.akash.agni.workout.DiscardDialog

/** What Today can do. Every one is a no-op by default, for screenshot tests. */
class TodayActions(
    val primary: () -> Unit = {},
    val adjust: () -> Unit = {},
    val extraWalk: () -> Unit = {},
    val saveWorkout: () -> Unit = {},
    val discardWorkout: () -> Unit = {},
    val logFood: () -> Unit = {},
    val logActivity: () -> Unit = {},
    val settings: () -> Unit = {},
    val tips: () -> Unit = {},
    val tab: (PosterTab) -> Unit = {},
)

/**
 * The Today screen with no data loading. [questions] are the coach's (gym alerts, "Is your knee better?") and
 * [update] is the app's update card; each shows only when there is something to ask.
 */
@Composable
fun TodayContent(
    ui: TodayUi,
    dark: Boolean,
    actions: TodayActions = TodayActions(),
    questions: @Composable () -> Unit = {},
    update: @Composable () -> Unit = {},
) {
    var confirmDiscard by remember { mutableStateOf(false) }
    PosterTheme(ui.kind, dark) {
        PosterScaffold(
            topBar = { PosterTopBar(label = ui.day) { RoundIconButton(PosterIcons.Gear, "Settings", actions.settings) } },
            title = { PosterTitle(ui.title) },
            text = { PosterBody(ui.reason, widthFraction = textWidth(ui)) },
            hero = hero(ui, dark),
            actions = { Buttons(ui, actions, onDiscard = { confirmDiscard = true }) },
            sheet = {
                questions()
                FoodLeftRow(ui.foodAmount, actions.logFood, caption = ui.foodCaption)
                WeekStrip(ui.week)
            },
            sheetPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 12.dp),
            sheetArrangement = Arrangement.spacedBy(20.dp),
            below = { More(ui, actions, update) },
            bottomBar = { PosterNavBar(PosterTab.TODAY, actions.tab) },
        )
        if (confirmDiscard) {
            DiscardDialog(ui.setsDone, onDiscard = actions.discardWorkout, onDismiss = { confirmDiscard = false })
        }
    }
}

private fun textWidth(ui: TodayUi) = when {
    ui.kind == DayKind.REST && ui.mode != TodayMode.DONE -> .75f
    ui.kind == DayKind.LEGS -> .5f
    else -> .46f
}

/** The athlete: in the pose of the day's move, moving gently unless animations are off. */
@Composable
private fun hero(ui: TodayUi, dark: Boolean): HeroFigure = remember(ui.kind, ui.heroExercise, ui.heroDescription, ui.mode, dark) {
    val day = HeroFigure.forDay(ui.kind, dark, ui.heroDescription)
    val motion = ui.heroExercise?.let(ExercisePoses::motion)
    when {
        ui.mode == TodayMode.DONE ->
            HeroFigure(PosterPoses.cheer, ui.heroDescription, day.colors, originX = .74f, dpPerUnit = 2.55f)
        motion != null -> HeroFigure(
            motion.pose(1f), ui.heroDescription, day.colors, originX = day.originX, dpPerUnit = day.dpPerUnit,
            motion = motion, animate = true,
        )
        else -> day
    }
}

@Composable
private fun androidx.compose.foundation.layout.ColumnScope.Buttons(ui: TodayUi, actions: TodayActions, onDiscard: () -> Unit) {
    val wide = Modifier.fillMaxWidth()
    when (ui.mode) {
        TodayMode.WORKOUT -> PosterActions(
            { StartButton(ui.primary.orEmpty(), actions.primary, it) },
            { PillButton("Adjust", actions.adjust, it, style = PillStyle.Soft) },
        )
        TodayMode.ACTIVITY -> PosterActions(
            { PillButton(ui.primary.orEmpty(), actions.primary, it) },
            { PillButton("Adjust", actions.adjust, it, style = PillStyle.Soft) },
        )
        TodayMode.REST -> PillButton(ui.primary.orEmpty(), actions.primary, wide)
        TodayMode.DONE -> Box(wide, contentAlignment = Alignment.Center) { FloorTextButton("Add an easy walk", actions.extraWalk) }
        TodayMode.RESUME, TodayMode.UNSAVED -> {
            if (ui.mode == TodayMode.RESUME) StartButton(ui.primary.orEmpty(), actions.primary, wide)
            else PillButton(ui.primary.orEmpty(), actions.primary, wide)
            @OptIn(ExperimentalLayoutApi::class)
            FlowRow(wide, horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)) {
                if (ui.mode == TodayMode.RESUME) FloorTextButton("Save what I did", actions.saveWorkout)
                FloorTextButton("Discard", onDiscard)
            }
        }
    }
}

/** Below the first screen: the rest of today's numbers. */
@Composable
private fun More(ui: TodayUi, actions: TodayActions, update: @Composable () -> Unit) {
    val m = ui.more
    val c = PosterTheme.colors
    Column(
        Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        update()
        if (ui.connectHealth) {
            SheetCard(Modifier.fillMaxWidth(), color = c.accent, contentColor = c.onAccent, onClick = actions.settings) {
                Text("Connect Samsung Health", style = PosterType.strong)
                Text("Steps, heart rate and calories from your watch.", style = PosterType.detail)
            }
        }
        SheetHeading("Today so far")
        Text(m.eaten, style = PosterType.detail, color = c.onSheetVariant)
        Row(Modifier.height(IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            StatTile(m.protein, m.proteinDetail, Modifier.weight(1f).fillMaxHeight())
            if (m.steps != null) StatTile(m.steps, m.stepsDetail.orEmpty(), Modifier.weight(1f).fillMaxHeight())
        }
        SheetCard(Modifier.fillMaxWidth()) {
            Text(m.bank, style = PosterType.strong)
            MeterBar(m.treatProgress, m.treat, Modifier.padding(vertical = 8.dp), track = c.line)
            Text(m.treat, style = PosterType.detail, color = c.onSheetVariant)
        }
        SheetCard(Modifier.fillMaxWidth()) {
            Text(m.streak ?: "No streak yet", style = PosterType.strong)
            Text(m.freezes, style = PosterType.detail, color = c.onSheetVariant)
        }
        val tip = m.tip
        if (tip != null) {
            SheetHeading("One thing to try", Modifier.padding(top = 8.dp))
            SheetCard(Modifier.fillMaxWidth()) {
                Text(tip.title, style = PosterType.strong)
                Text(tip.detail, style = PosterType.detail, color = c.onSheetVariant)
            }
            PillButton("All tips", actions.tips, style = PillStyle.Mist, height = 48.dp, fontSize = 17.sp)
        }
        Column(Modifier.padding(top = 8.dp)) {
            if (ui.mode == TodayMode.REST) ListRow("Do something else today", null, onClick = actions.adjust)
            ListRow("Log an activity", null, onClick = actions.logActivity)
        }
    }
}
