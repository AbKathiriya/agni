package com.akash.agni.ui.guide

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.akash.agni.container
import com.akash.agni.data.DayKind
import com.akash.agni.data.Exercises
import com.akash.agni.data.Load
import com.akash.agni.data.Muscle
import com.akash.agni.data.WeightUnit
import com.akash.agni.ui.AppNav
import com.akash.agni.ui.LocalDark
import com.akash.agni.ui.form.formCheckAction
import com.akash.agni.ui.player.Past
import com.akash.agni.ui.poster.PosterTheme
import com.akash.agni.ui.workout.VideoDialog
import kotlinx.coroutines.flow.map

/** The day color an exercise belongs to, for its guide outside a workout. */
fun guideKind(exerciseId: String): DayKind {
    val e = Exercises.byId[exerciseId] ?: return DayKind.LEGS
    return when {
        e.load == Load.CARDIO -> DayKind.WALK
        e.works.any { it == Muscle.BACK || it == Muscle.CHEST || it == Muscle.SHOULDERS } -> DayKind.UPPER
        else -> DayKind.LEGS
    }
}

/** How to do one exercise, outside a workout. */
@Composable
fun GuideScreen(exerciseId: String, nav: AppNav) {
    val c = LocalContext.current.container
    val unit by remember { c.settings.settings.map { it.weightUnit } }.collectAsStateWithLifecycle(WeightUnit.LB)
    // Only whether you ever did it matters here; null while it loads, so that no first-day line flashes up.
    val history by produceState<List<Past>?>(null, exerciseId) {
        val ids = listOfNotNull(exerciseId, c.guide.exercises[exerciseId]?.learnFirst)
        value = ids.flatMap { id ->
            c.db.workouts().recentSets(id).map { Past(id, it.day, it.setIndex, it.reps, it.weightKg, it.seconds) }
        }
    }
    var video by rememberSaveable { mutableStateOf(false) }
    val url = Exercises.byId[exerciseId]?.youtubeUrl
    PosterTheme(guideKind(exerciseId), LocalDark.current) {
        val loaded = history ?: return@PosterTheme
        GuideContent(
            guideUi(exerciseId, c.guide, loaded, unit),
            onBack = nav::back,
            onVideo = { video = true },
            onUse = {},
            onOffer = nav::guide,
            onCheckForm = formCheckAction(exerciseId) { nav.form(exerciseId) },
        )
        if (video && url != null) VideoDialog(url, onClose = { video = false })
    }
}
