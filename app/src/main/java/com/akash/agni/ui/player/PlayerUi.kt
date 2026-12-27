package com.akash.agni.ui.player

import com.akash.agni.coach.NextWeight
import com.akash.agni.coach.RepAim
import com.akash.agni.coach.SetDone
import com.akash.agni.data.Block
import com.akash.agni.data.DayKind
import com.akash.agni.data.Exercises
import com.akash.agni.data.Feel
import com.akash.agni.data.Feels
import com.akash.agni.data.Guide
import com.akash.agni.data.Kind
import com.akash.agni.data.Load
import com.akash.agni.data.Plan
import com.akash.agni.data.WeightUnit
import com.akash.agni.data.oneDp
import com.akash.agni.player.Phase
import com.akash.agni.player.Session
import com.akash.agni.voice.VoiceMoment
import java.time.DayOfWeek
import java.time.LocalDate
import kotlin.math.roundToInt

/** Everything the player knows at one moment; the screens are made from this by the functions below. */
data class Moment(
    val session: Session,
    val secondsLeft: Int,
    val partSecondsLeft: Int,
    val hard: Boolean,
    val unit: WeightUnit,
    val history: List<Past>,
    /** Why the coach suggests this weight, and the rep goal. */
    val coaching: RepAim.Coaching?,
    val heartRate: Int?,
    /** Body areas you reported as hurting. */
    val pain: Set<String> = emptySet(),
)

/** The same set of the last day you did it; its last set when there were fewer. */
private fun before(history: List<Past>, exerciseId: String, set: Int): RepAim.Before? {
    val sets = lastSets(history, exerciseId)
    val like = sets.firstOrNull { it.setIndex == set } ?: sets.lastOrNull() ?: return null
    return RepAim.Before(like.reps, like.weightKg, like.rir)
}

/** [RepAim]'s number for set [set] of [b] with [weightKg]; a warm-up stays at the bottom of the range. */
private fun aimFor(m: Moment, b: Block, set: Int, weightKg: Double): Int {
    if (set <= 0) return b.repsMin
    val goal = m.coaching?.goal?.takeIf { it > 0 } ?: maxOf(b.repsMax, b.repsMin)
    return RepAim.aim(before(m.history, b.exerciseId, set), weightKg, b.repsMin, goal, m.coaching?.easy == true)
}

fun dayKindOf(planValue: String): DayKind = Plan.fromValue(planValue)?.dayKind ?: DayKind.WALK

/** The set shown: in a rest the one that comes. */
private val Session.shownSet get() = if (phase == Phase.REST) nextSet else set

private fun setText(set: Int, sets: Int) = when {
    set == 0 -> "Warm-up set"
    sets <= 1 -> null
    else -> "Set $set of $sets"
}

private fun weightText(unit: WeightUnit, kg: Double) = "${((unit.fromKg(kg) * 2).roundToInt() / 2.0).oneDp()}"

private fun painNote(m: Moment, guide: Guide, exerciseId: String): String? {
    val area = guide.pain.firstOrNull { it.area in m.pain && exerciseId in it.avoid } ?: return null
    return "You reported ${area.label.lowercase()} pain. Skip this if it hurts."
}

enum class LiveMode { REPS, HOLD, INTERVALS, CARDIO }

data class LiveUi(
    val mode: LiveMode,
    val exerciseId: String,
    val name: String,
    val move: Int,
    val moves: Int,
    /** "Set 2 of 3. Last time you did 11." */
    val subtitle: String,
    val target: Int,
    val perSide: Boolean,
    val cue: String?,
    val reps: Int,
    /** Null when nothing is lifted that you could change. */
    val weight: String?,
    val weightLabel: String,
    val coach: String?,
    val secondsLeft: Int,
    val partSecondsLeft: Int,
    val hard: Boolean,
    /** "First side", "Switch sides", ... for timed sets. */
    val phaseWord: String?,
    val paused: Boolean,
    val heartRate: Int?,
    val canSwap: Boolean,
    val painNote: String?,
    /** Where you feel it when it is right, and where it must not hurt. */
    val feel: Feel? = null,
)

fun liveUi(m: Moment, guide: Guide): LiveUi {
    val s = m.session
    val b = s.shownBlock
    val set = s.shownSet
    val e = b.exercise
    val g = guide.exercises[b.exerciseId]
    val mode = when {
        b.kind == Kind.REPS -> LiveMode.REPS
        b.kind == Kind.TIMED -> LiveMode.HOLD
        b.intervals != null -> LiveMode.INTERVALS
        else -> LiveMode.CARDIO
    }
    val warmup = if (set == 0) " Light, it does not count." else ""
    val subtitle = listOfNotNull(
        setText(set, b.sets)?.let { "$it." },
        lastTimeLine(m.history, b.exerciseId, set.coerceAtLeast(1), b.kind),
    ).joinToString(" ").ifEmpty { e.equipment } + warmup
    val weighted = b.kind == Kind.REPS && (e.load == Load.DUMBBELL || e.load == Load.MACHINE || e.load == Load.CABLE)
    val firstTime = timesDone(m.history, b.exerciseId) == 0
    val coach = when {
        b.kind != Kind.REPS || set == 0 -> null
        // The first-time hint already names the weight.
        firstTime && weighted -> m.coaching?.text ?: firstDayWeight(g, m.unit)
        else -> m.coaching?.let {
            RepAim.line(it, before(m.history, b.exerciseId, set), s.weightKg, aimFor(m, b, set, s.weightKg), m.unit)
        }
    }
    val cues = g?.voice?.takeIf { it.isNotEmpty() } ?: e.cues
    val unitWord = if (m.unit == WeightUnit.LB) "pounds" else "kilograms"
    return LiveUi(
        mode = mode,
        exerciseId = b.exerciseId,
        name = e.name,
        move = s.shownBlockIndex + 1,
        moves = s.blocks.size,
        subtitle = subtitle,
        target = if (b.kind == Kind.REPS) aimFor(m, b, set, s.weightKg) else 0,
        perSide = b.perSide,
        // The two interval cues belong to the hard and the easy part.
        cue = cues.takeIf { it.isNotEmpty() }?.let {
            it[(if (mode == LiveMode.INTERVALS) (if (m.hard) 0 else 1) else set.coerceAtLeast(1) - 1) % it.size]
        },
        reps = s.reps,
        weight = if (weighted) weightText(m.unit, s.weightKg) else null,
        weightLabel = if (perHand(b.exerciseId)) "$unitWord each hand" else unitWord,
        coach = coach,
        secondsLeft = m.secondsLeft,
        partSecondsLeft = m.partSecondsLeft,
        hard = m.hard,
        phaseWord = when {
            mode != LiveMode.HOLD -> null
            !b.perSide -> "Hold"
            m.secondsLeft > b.seconds -> "First side"
            else -> "Switch sides. Second side."
        },
        paused = s.isPaused,
        heartRate = m.heartRate,
        canSwap = b.swaps.isNotEmpty(),
        painNote = painNote(m, guide, b.exerciseId),
        feel = Feels.byId[b.exerciseId],
    )
}

/** What the coach concludes from your answer, for the next set of the same exercise. */
data class Conclusion(val text: String, /** A lighter weight you can take with one tap. */ val lighter: String?)

data class RestUi(
    val secondsLeft: Int,
    val totalSeconds: Int,
    /** The answer to "How many more could you do?"; [ask] is false when there is nothing to ask. */
    val ask: Boolean,
    val rir: Int?,
    val conclusion: Conclusion?,
    val nextExerciseId: String,
    val nextTitle: String,
    val nextDetail: String?,
    val startLabel: String,
    val heartRate: Int?,
    val move: Int,
    val moves: Int,
    val paused: Boolean,
    val painNote: String?,
    val nextFeel: Feel? = null,
)

fun restUi(m: Moment, guide: Guide): RestUi {
    val s = m.session
    val next = s.shownBlock
    val set = s.nextSet
    val last = s.sets.lastOrNull()
    val lastBlock = last?.let { s.blocks[it.blockIndex] }
    val ask = last != null && last.setIndex > 0 && last.reps > 0 && lastBlock?.kind == Kind.REPS
    val sameExercise = ask && s.nextBlockIndex == last?.blockIndex
    val sameWeightText = next.kind == Kind.REPS && s.weightKg > 0

    var conclusion: Conclusion? = null
    if (ask && last != null && lastBlock != null && last.rir != null) {
        val advice = NextWeight.afterSet(
            SetDone(last.exerciseId, last.setIndex, last.reps, last.weightKg, last.seconds, last.rir), lastBlock, m.unit,
        )
        conclusion = if (advice.step == NextWeight.Step.DOWN && sameExercise) {
            if (s.weightKg > advice.weightKg + .01) {
                Conclusion(advice.reason, "Use ${weightText(m.unit, advice.weightKg)} ${m.unit.label}")
            } else {
                Conclusion("Lighter weight set. Stop while you can do 2 more.", null)
            }
        } else {
            val aim = if (sameExercise) aimFor(m, next, set, s.weightKg) else 0
            val text = when {
                last.rir == 0 -> "That was your limit. Stop 2 reps earlier next set."
                advice.step == NextWeight.Step.DOWN -> advice.reason
                !sameExercise -> "Noted for next time."
                last.weightKg > 0 -> "Same weight. Try $aim."
                else -> "Try $aim."
            }
            Conclusion(text, null)
        }
    }

    val title = if (s.nextBlockIndex == s.blockIndex) {
        listOfNotNull(
            (setText(set, next.sets) ?: next.exercise.name) + ":",
            when (next.kind) {
                Kind.REPS -> "aim for ${aimFor(m, next, set, s.weightKg)}" + if (sameWeightText) ", ${weightText(m.unit, s.weightKg)} ${m.unit.label}" else ""
                Kind.TIMED -> "${next.seconds} seconds"
                Kind.CARDIO -> "${next.seconds / 60} minutes"
            },
        ).joinToString(" ")
    } else {
        "Next: ${next.exercise.name}"
    }
    val detail = if (s.nextBlockIndex == s.blockIndex) {
        guide.exercises[next.exerciseId]?.voice?.let { if (it.isEmpty()) null else it[(set.coerceAtLeast(1) - 1) % it.size] }
    } else {
        setUpHint(next.exerciseId, if (next.kind == Kind.REPS) s.weightKg else 0.0, m.unit, guide.exercises[next.exerciseId])
    }
    return RestUi(
        secondsLeft = m.secondsLeft,
        totalSeconds = s.phaseTotalSec,
        ask = ask,
        rir = last?.rir,
        conclusion = conclusion,
        nextExerciseId = next.exerciseId,
        nextTitle = title,
        nextDetail = detail,
        startLabel = if (set == 0) "Start warm-up" else if (next.sets > 1) "Start set $set" else "Start now",
        heartRate = m.heartRate,
        move = s.shownBlockIndex + 1,
        moves = s.blocks.size,
        paused = s.isPaused,
        painNote = painNote(m, guide, next.exerciseId),
        nextFeel = Feels.byId[next.exerciseId],
    )
}

/** What the coach voice is told. */
fun voiceMoment(m: Moment, guide: Guide): VoiceMoment {
    val s = m.session
    val b: Block = s.shownBlock
    val resting = s.phase == Phase.REST
    val g = guide.exercises[b.exerciseId]
    return VoiceMoment(
        setKey = "${s.startedAt}:${s.shownBlockIndex}:${s.shownSet}:${b.exerciseId}",
        exerciseId = b.exerciseId,
        name = b.exercise.name,
        set = s.shownSet,
        sets = b.sets,
        resting = resting,
        paused = s.isPaused,
        secondsLeft = m.secondsLeft,
        totalSeconds = s.phaseTotalSec,
        sideSeconds = if (!resting && b.kind == Kind.TIMED && b.perSide) b.seconds else 0,
        hard = if (!resting && b.intervals != null) m.hard else null,
        cues = g?.voice.orEmpty(),
    )
}

/**
 * What a screen reader is told about the timers: only the moments that ask you to act, so that it does not
 * count every second. The text stays the same between two moments, so it is read once.
 */
fun announcement(resting: Boolean, secondsLeft: Int, total: Int, hard: Boolean?, sideSeconds: Int): String = when {
    resting && secondsLeft <= 10 -> "10 seconds of rest left"
    resting -> "Rest"
    hard == true -> "Hard"
    hard == false -> "Easy"
    sideSeconds > 0 && secondsLeft <= sideSeconds -> "Switch sides"
    total > 0 && secondsLeft <= 10 -> "10 seconds left"
    else -> ""
}

/** The next day with a workout after [today], in the plan with your changes; null if the next 2 weeks are free. */
fun nextWorkoutDay(today: LocalDate, overrides: Map<Long, String>): DayOfWeek? =
    (1L..14L).map { today.plusDays(it) }.firstOrNull { Plan.forDate(it, overrides) != null }?.dayOfWeek
