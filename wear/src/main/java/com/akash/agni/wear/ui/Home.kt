package com.akash.agni.wear.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.material3.Text
import com.akash.agni.data.DayKind
import com.akash.agni.data.Workout

data class HomeState(
    /** Null on a rest day. */
    val today: Today?,
    /** The title of the running workout, if one runs. */
    val running: String? = null,
    val doneToday: Boolean = false,
    val synced: Boolean = true,
    val others: List<Workout> = emptyList(),
)

/** Today as a poster: the day's color, its athlete and Start. Today's moves and other workouts are below. */
@Composable
fun HomeContent(state: HomeState, onStart: (Workout) -> Unit, onResume: () -> Unit) {
    val today = state.today
    val kind = today?.kind ?: DayKind.REST
    HeroPage(
        modifier = Modifier.background(WatchColors.Night),
        more = {
            if (today != null) {
                Header("Today")
                today.workout.blocks.forEach { block ->
                    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(block.exercise.name, style = WatchType.text(16.sp, 600), color = WatchColors.White)
                        Text(block.prescription, style = WatchType.text(14.sp, 500), color = WatchColors.Lilac)
                    }
                }
            }
            if (state.running == null) {
                Header("Other workouts")
                state.others.forEach { w ->
                    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                        PillButton(w.title, { onStart(w) }, Modifier.fillMaxWidth())
                        Text("${w.minutes} min", style = WatchType.text(14.sp, 500), color = WatchColors.Lilac)
                    }
                }
            }
            Text(
                if (state.synced) "Synced with your phone" else "Open Agni on your phone to sync your plan.",
                style = WatchType.text(14.sp, 500),
                color = WatchColors.Lilac,
            )
        },
    ) {
        Box(Modifier.fillMaxSize().background(kind.hue))
        Box(Modifier.fillMaxWidth().fillMaxHeight(.34f).align(Alignment.BottomCenter).background(kind.floor))
        when {
            state.running != null -> {
                Poster(kind, state.running, "In progress")
                MainButton("Resume", WatchColors.Ink, Color.White, onResume)
            }
            today == null -> RestDay()
            else -> {
                Poster(kind, if (state.doneToday) "${today.name} done" else today.name, "${today.minutes} min")
                MainButton(if (state.doneToday) "Again" else "Start", WatchColors.Ink, Color.White) {
                    onStart(today.workout)
                }
            }
        }
    }
}

@Composable
private fun Header(text: String) {
    Text(
        text,
        modifier = Modifier.padding(top = 10.dp).semantics { heading() },
        style = WatchType.text(14.sp, 700),
        color = WatchColors.Genda,
    )
}

/** "Legs, 40 min" on one line when it fits; else the name with the time under it. */
@Composable
private fun BoxScope.Poster(kind: DayKind, name: String, detail: String) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val top = maxHeight * .07f
        val side = maxWidth * .17f
        val measurer = rememberTextMeasurer()
        val density = LocalDensity.current
        val oneLine = "$name, $detail"
        val fits = measurer.measure(oneLine, WatchType.poster(27.sp), softWrap = false, density = density)
            .size.width <= with(density) { (maxWidth - side * 2).toPx() }
        val larger = (density.fontScale - 1f).coerceAtLeast(0f) * .2f
        Athlete(kind, topAt = (if (fits) .27f else .33f) + larger, floorAt = .72f, modifier = Modifier.fillMaxSize())
        Column(
            Modifier.align(Alignment.TopCenter).padding(top = top, start = side, end = side)
                .semantics(mergeDescendants = true) { heading() },
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            if (fits) {
                FitText(oneLine, WatchType.poster(34.sp), Modifier.fillMaxWidth().height(36.dp), WatchColors.Ink)
            } else {
                FitText(name, WatchType.poster(30.sp), Modifier.fillMaxWidth().height(32.dp), WatchColors.Ink, 20.sp)
                Text(detail, style = WatchType.text(16.sp, 700), color = WatchColors.Ink, maxLines = 1)
            }
        }
    }
}

@Composable
private fun BoxScope.RestDay() {
    Column(
        Modifier.align(Alignment.Center).padding(horizontal = 24.dp).semantics(mergeDescendants = true) { heading() },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text("Rest day", style = WatchType.poster(40.sp), color = WatchColors.Ink)
        Text("Recover well.", style = WatchType.text(16.sp), color = WatchColors.Ink)
        Text("Swipe up for workouts", style = WatchType.text(14.sp, 500), color = WatchColors.Ink)
    }
}
