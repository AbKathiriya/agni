package com.akash.agni.player

import com.akash.agni.data.Block
import com.akash.agni.data.Intervals
import com.akash.agni.data.Kind
import com.akash.agni.data.Workout

internal const val T0 = 1_800_000_000_000L
internal fun sec(n: Long) = n * 1000
internal fun sec(n: Int) = n * 1000L

internal val warmupCardio = Block("bike_warmup", Kind.CARDIO, sets = 1, seconds = 300, restSec = 0, swaps = listOf("treadmill_warmup"))
internal val squat = Block("goblet_squat", repsMin = 10, repsMax = 15, restSec = 75, warmupSet = true, swaps = listOf("leg_press"))
internal val curl = Block("leg_curl", sets = 2, repsMin = 12, repsMax = 15, restSec = 60, swaps = listOf("glute_bridge"))
internal val plank = Block("plank", Kind.TIMED, sets = 3, seconds = 30, restSec = 45)
internal val sidePlank = Block("side_plank", Kind.TIMED, sets = 2, seconds = 25, perSide = true, restSec = 45)
internal val bike = Block("bike_intervals", Kind.CARDIO, sets = 1, seconds = 600, restSec = 0, intervals = Intervals(30, 60))
internal val walk = Block("long_walk", Kind.CARDIO, sets = 1, seconds = 1800, restSec = 0)

internal fun workout(vararg blocks: Block, cardioOnly: Boolean = false) =
    Workout("lower_core", "Test day", 30, 10, blocks.toList(), cardioOnly = cardioOnly)

internal val starts: (Block) -> SetStart = { SetStart(reps = 0, weightKg = 20.0, warmupWeightKg = 10.0) }

internal fun begin(vararg blocks: Block, cardioOnly: Boolean = false) =
    SessionEngine.start(workout(*blocks, cardioOnly = cardioOnly), "lower_core", T0, starts)

internal fun Session.after(now: Long) = SessionEngine.advance(this, now).session
