package com.akash.agni.ui.player

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.akash.agni.figure.ExercisePoses
import com.akash.agni.ui.guide.boxAround
import com.akash.agni.ui.poster.GlyphView
import com.akash.agni.ui.poster.PosterIcons
import com.akash.agni.ui.poster.PosterPoses
import com.akash.agni.ui.poster.PosterTopBar
import com.akash.agni.ui.poster.PosterType
import com.akash.agni.ui.poster.RoundIconButton

/** The heart rate, or nothing when the watch sends none. */
@Composable
fun HeartRate(bpm: Int?) {
    if (bpm == null) return
    Row(
        Modifier.clearAndSetSemantics { contentDescription = "Heart rate $bpm" },
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(PosterIcons.Heart, null, Modifier.size(22.dp))
        Text("$bpm", style = PosterType.text(17.sp, 600, 1f))
    }
}

/** The coach voice switch: the loudspeaker, struck through when off. */
@Composable
fun VoiceButton(on: Boolean, onClick: () -> Unit) {
    val color = LocalContentColor.current
    Box(contentAlignment = Alignment.Center) {
        RoundIconButton(
            PosterIcons.Voice, if (on) "Coach voice is on. Turn it off" else "Coach voice is off. Turn it on", onClick,
            size = 56.dp, iconSize = 26.dp,
        )
        if (!on) Canvas(Modifier.size(28.dp)) {
            drawLine(color, Offset(0f, 0f), Offset(size.width, size.height), 2.5.dp.toPx(), StrokeCap.Round)
        }
    }
}

/** Close on the left, pulse in the middle, voice and the menu on the right. */
@Composable
fun PlayerTopBar(
    heartRate: Int?,
    voiceOn: Boolean,
    onClose: () -> Unit,
    onVoice: () -> Unit,
    onMenu: () -> Unit,
) {
    PosterTopBar(
        leading = { RoundIconButton(PosterIcons.Close, "End workout", onClose, size = 56.dp) },
        center = { HeartRate(heartRate) },
    ) {
        VoiceButton(voiceOn, onVoice)
        MoreButton(onMenu)
    }
}

/** Three dots: undo, previous, skip, pause and finish early. */
@Composable
private fun MoreButton(onClick: () -> Unit) {
    val color = LocalContentColor.current
    Box(contentAlignment = Alignment.Center) {
        RoundIconButton(PosterIcons.Gear, "Pause, skip, undo or finish", onClick, size = 56.dp, tint = Color.Transparent)
        Canvas(Modifier.size(24.dp)) {
            for (i in 0..2) drawCircle(color, 2.4.dp.toPx(), Offset(size.width * (.2f + .3f * i), size.height / 2))
        }
    }
}

/** Says [text] once to a screen reader each time it changes. It takes no room. */
@Composable
fun Announce(text: String) {
    Box(
        Modifier.size(1.dp).semantics {
            liveRegion = LiveRegionMode.Polite
            contentDescription = text
        },
    )
}

/** The small stick figure of an exercise. */
@Composable
fun ExerciseGlyph(exerciseId: String, color: Color, modifier: Modifier = Modifier) {
    val motion = remember(exerciseId) { ExercisePoses.motion(exerciseId) }
    val pose = remember(motion) { motion?.pose?.invoke(1f) ?: PosterPoses.stand }
    val box = remember(motion) { motion?.let { boxAround(it, listOf(pose)) } }
    if (box == null) GlyphView(pose, color, modifier) else GlyphView(pose, color, modifier, box)
}
