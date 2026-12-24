package com.akash.agni.ui.player

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.akash.agni.data.Exercises
import com.akash.agni.data.PainAdvice
import com.akash.agni.ui.poster.PillButton
import com.akash.agni.ui.poster.PillStyle
import com.akash.agni.ui.poster.PosterIcons
import com.akash.agni.ui.poster.PosterTheme
import com.akash.agni.ui.poster.PosterType
import com.akash.agni.ui.poster.RoundIconButton
import com.akash.agni.ui.poster.SheetCard
import com.akash.agni.ui.poster.SheetHeading

/**
 * A panel over the workout, closed with its X, a tap beside it or Back. [pinned] stays in view above the part
 * that scrolls.
 */
@Composable
fun PlayerSheet(
    title: String,
    onClose: () -> Unit,
    pinned: (@Composable ColumnScope.() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val c = PosterTheme.colors
    BackHandler(onBack = onClose)
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val tallest = maxHeight - 48.dp
        Box(
            Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = .55f))
                .clickable(remember { MutableInteractionSource() }, indication = null, onClick = onClose)
                .clearAndSetSemantics {},
        )
        CompositionLocalProvider(LocalContentColor provides c.onSheet) {
            Column(
                Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .heightIn(max = tallest)
                    .background(c.sheet, RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
                    // Taps on the panel must not reach the scrim behind it.
                    .clickable(remember { MutableInteractionSource() }, indication = null, onClick = {})
                    .semantics { paneTitle = title }
                    .navigationBarsPadding()
                    .padding(start = 20.dp, end = 20.dp, top = 10.dp, bottom = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    SheetHeading(title, Modifier.weight(1f))
                    RoundIconButton(PosterIcons.Close, "Close", onClose, size = 56.dp)
                }
                pinned?.invoke(this)
                Column(
                    Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    content = content,
                )
            }
        }
    }
}

@Composable
private fun SheetButton(text: String, onClick: () -> Unit, style: PillStyle = PillStyle.Mist) {
    PillButton(text, onClick, Modifier.fillMaxWidth(), style, height = 56.dp)
}

class MenuActions(
    val pause: () -> Unit = {},
    val undo: () -> Unit = {},
    val previous: () -> Unit = {},
    val skip: () -> Unit = {},
    val finish: () -> Unit = {},
)

@Composable
fun MenuSheet(
    paused: Boolean,
    canUndo: Boolean,
    canGoBack: Boolean,
    actions: MenuActions,
    elapsedSec: Int = 0,
    onClose: () -> Unit,
) {
    fun then(action: () -> Unit) = {
        onClose()
        action()
    }
    PlayerSheet("Workout", onClose) {
        Text(
            "%d:%02d so far".format(elapsedSec / 60, elapsedSec % 60),
            color = PosterTheme.colors.onSheetVariant, style = PosterType.label,
        )
        SheetButton(if (paused) "Resume" else "Pause", then(actions.pause))
        if (canUndo) SheetButton("Undo last set", then(actions.undo))
        if (canGoBack) SheetButton("Previous exercise", then(actions.previous))
        SheetButton("Skip this exercise", then(actions.skip))
        SheetButton("Finish early", then(actions.finish))
    }
}

/** "Machine is busy": the other exercises for the same muscles. */
@Composable
fun SwapSheet(swaps: List<String>, onPick: (String) -> Unit, onClose: () -> Unit) {
    PlayerSheet("Do this instead", onClose) {
        swaps.forEach { id ->
            val e = Exercises.byId[id] ?: return@forEach
            SheetCard(Modifier.fillMaxWidth().heightIn(min = 72.dp), onClick = { onPick(id) }) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    ExerciseGlyph(id, LocalContentColor.current, Modifier.size(52.dp))
                    Column(Modifier.weight(1f)) {
                        Text(e.name, style = PosterType.strong)
                        Text(e.equipment, color = PosterTheme.colors.onSheetVariant, style = PosterType.detail)
                    }
                }
            }
        }
    }
}

class HurtActions(
    val choose: (String) -> Unit = {},
    val useSafe: (String) -> Unit = {},
    val skip: () -> Unit = {},
    val mistake: () -> Unit = {},
    val close: () -> Unit = {},
)

@Composable
private fun Bullets(title: String, lines: List<String>) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        SheetHeading(title)
        lines.forEach { Text(it, style = PosterType.row) }
    }
}

/** Stop, what to do now, a safe exercise, and when to get help. The emergency line never scrolls away. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HurtSheet(ui: HurtUi, actions: HurtActions) {
    PlayerSheet(
        "Something hurts",
        actions.close,
        pinned = {
            SheetCard(Modifier.fillMaxWidth(), color = Color(0xFFFFD9CF), contentColor = Color(0xFF7E1C0D)) {
                Text(ui.emergency, style = PosterType.strong)
            }
        },
    ) {
        val area = ui.chosen
        if (area == null) {
            SheetHeading("Where does it hurt?")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                ui.areas.forEach { PillButton(it.label, { actions.choose(it.area) }, style = PillStyle.Mist, height = 56.dp) }
            }
        } else {
            Bullets("${area.label}: do this now", area.now)
            ui.safe?.let { id ->
                val name = Exercises.byId[id]?.name?.lowercase() ?: id
                SheetButton("Do $name instead", { actions.useSafe(id) }, PillStyle.Primary)
            }
            SheetButton("Skip this exercise", actions.skip, if (ui.safe == null) PillStyle.Primary else PillStyle.Mist)
            Bullets("When to get medical help", area.help)
            SheetButton("It was nothing", actions.mistake)
        }
        Text(ui.disclaimer, color = PosterTheme.colors.onSheetVariant, style = PosterType.text(15.sp, 500, 1.3f))
    }
}
