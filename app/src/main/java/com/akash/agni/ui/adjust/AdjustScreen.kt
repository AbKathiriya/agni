package com.akash.agni.ui.adjust

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.akash.agni.coach.Energy
import com.akash.agni.container
import com.akash.agni.data.DayKind
import com.akash.agni.ui.AppNav
import com.akash.agni.ui.LocalDark
import com.akash.agni.ui.poster.Choice
import com.akash.agni.ui.poster.ChoiceTiles
import com.akash.agni.ui.poster.ListRow
import com.akash.agni.ui.poster.PillButton
import com.akash.agni.ui.poster.PosterIcons
import com.akash.agni.ui.poster.PosterScaffold
import com.akash.agni.ui.poster.PosterTheme
import com.akash.agni.ui.poster.PosterTitle
import com.akash.agni.ui.poster.PosterTopBar
import com.akash.agni.ui.poster.PosterType
import com.akash.agni.ui.poster.RoundIconButton
import com.akash.agni.ui.poster.SheetHeading
import com.akash.agni.ui.poster.StartButton
import com.akash.agni.ui.week.ChangeDaySheet
import com.akash.agni.ui.workout.LogActivityDialog

/** "Make it fit": say how much time and energy you have and see the workout change. */
@Composable
fun AdjustScreen(nav: AppNav) {
    val c = LocalContext.current.container
    val vm: AdjustViewModel = viewModel { AdjustViewModel(c) }
    val state by vm.state.collectAsStateWithLifecycle()
    val weight by vm.weightKg.collectAsStateWithLifecycle()
    val activity by vm.activityName.collectAsStateWithLifecycle()
    val dark = LocalDark.current
    var changing by rememberSaveable { mutableStateOf(false) }
    var logging by rememberSaveable { mutableStateOf(false) }

    val ui = state
    if (ui == null) {
        PosterTheme(DayKind.LEGS, dark) { Box(Modifier.fillMaxSize().background(PosterTheme.colors.sheet)) }
        return
    }
    AdjustContent(
        ui, dark,
        AdjustActions(
            back = nav::back,
            minutes = vm::minutes,
            energy = vm::energy,
            go = {
                if (ui.action == AdjustAction.LOG) logging = true
                else {
                    vm.keep(ui)
                    nav.back()
                    nav.player(ui.planValue)
                }
            },
            changeDay = { changing = true },
            logActivity = { logging = true },
        ),
    )
    if (changing) ChangeDaySheet(c.today.now(), onDismiss = { changing = false })
    if (logging) LogActivityDialog(activity, weight, onDismiss = { logging = false })
}

class AdjustActions(
    val back: () -> Unit = {},
    val minutes: (Int) -> Unit = {},
    val energy: (Energy) -> Unit = {},
    val go: () -> Unit = {},
    val changeDay: () -> Unit = {},
    val logActivity: () -> Unit = {},
)

/** How many moves are listed before "and N more", so that the Start button stays in sight. */
private const val SHOWN_MOVES = 5

@Composable
fun AdjustContent(ui: AdjustUi, dark: Boolean, actions: AdjustActions = AdjustActions()) {
    var all by rememberSaveable { mutableStateOf(false) }
    PosterTheme(ui.kind, dark) {
        val c = PosterTheme.colors
        PosterScaffold(
            topBar = { PosterTopBar(leading = { RoundIconButton(PosterIcons.Back, "Back", actions.back) }) },
            title = { PosterTitle("Make it fit.", size = 76.sp, maxLines = 1, lineHeight = .86f) },
            titleTop = 4.dp,
            text = { Spacer(Modifier.height(6.dp)) },
            sheetFills = true,
            sheetPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 22.dp, bottom = 20.dp),
            sheet = {
                SheetHeading("How much time do you have?")
                ChoiceTiles(MINUTE_CHOICES.map { Choice(it, "$it", "minutes") }, ui.minutes, actions.minutes)
                SheetHeading("How do you feel?", Modifier.padding(top = 6.dp))
                ChoiceTiles(
                    listOf(
                        Choice(Energy.TIRED, "Tired", "lighter day"),
                        Choice(Energy.OKAY, "Okay", "as planned"),
                        Choice(Energy.STRONG, "Strong", "one set more"),
                    ),
                    ui.energy, actions.energy,
                )
                Column(Modifier.padding(top = 6.dp)) {
                    SheetHeading(ui.heading)
                    ui.note?.let {
                        Text(it, Modifier.padding(vertical = 4.dp), color = c.onSheetVariant, style = PosterType.detail)
                    }
                    val short = !all && ui.moves.size > SHOWN_MOVES
                    ui.moves.take(if (short) SHOWN_MOVES - 1 else ui.moves.size).forEach { ListRow(it.name, it.amount) }
                    if (short) {
                        ListRow("and ${ui.moves.size - SHOWN_MOVES + 1} more moves", null, onClick = { all = true })
                    }
                }
                Spacer(Modifier.weight(1f))
                if (ui.action != AdjustAction.NONE) {
                    if (ui.action == AdjustAction.START) StartButton(ui.button, actions.go, Modifier.fillMaxWidth())
                    else PillButton(ui.button, actions.go, Modifier.fillMaxWidth())
                }
            },
            below = {
                Column(Modifier.padding(start = 20.dp, end = 20.dp, bottom = 24.dp).navigationBarsPadding()) {
                    SheetHeading("Do something else today")
                    ListRow("Swap days, play a sport or rest", null, onClick = actions.changeDay)
                    ListRow("Log an activity you did", null, onClick = actions.logActivity)
                }
            },
        )
    }
}
