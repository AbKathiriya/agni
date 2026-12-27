package com.akash.agni.wear.workout

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.os.Build
import android.os.PowerManager
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import androidx.health.services.client.data.ExerciseType
import androidx.lifecycle.LifecycleService
import androidx.lifecycle.lifecycleScope
import androidx.wear.ongoing.OngoingActivity
import androidx.wear.ongoing.Status
import com.akash.agni.R
import com.akash.agni.data.Plan
import com.akash.agni.data.WeightUnit
import com.akash.agni.player.Phase
import com.akash.agni.player.Session
import com.akash.agni.player.SessionEngine
import com.akash.agni.player.SetStart
import com.akash.agni.player.warmupWeightKg
import com.akash.agni.sync.Device
import com.akash.agni.sync.EndedWorkouts
import com.akash.agni.sync.ExerciseHint
import com.akash.agni.sync.LiveState
import com.akash.agni.sync.LiveSync
import com.akash.agni.sync.LiveSync.Decision
import com.akash.agni.wear.MainActivity
import com.akash.agni.wear.PhoneSync
import com.akash.agni.wear.widget.WidgetUpdates
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File
import kotlin.math.roundToInt

data class Summary(
    val minutes: Int,
    val sets: Int,
    val avgHr: Int?,
    val maxHr: Int?,
    val kcal: Int?,
    val completed: Boolean,
    val discarded: Boolean,
    /** Kept on the watch until the phone confirms it. */
    val kept: Boolean,
)

/** What the screens show of the workout. */
data class WorkoutUi(
    val session: Session,
    val unit: WeightUnit,
    val hints: Map<String, ExerciseHint>,
    val heartRate: Int? = null,
    val heartMissing: Boolean = false,
    /** A message to show until he taps OK. */
    val notice: String? = null,
    val summary: Summary? = null,
)

/**
 * Owns the running workout: the shared [SessionEngine] session, stored after every change. A foreground
 * service with an Ongoing Activity, so the timer, buzzes and heart rate keep going with the screen off.
 * If the system kills it, it comes back (START_STICKY, or the alarm for the next cue) and continues from
 * the stored session.
 *
 * The phone can show and change the same workout: every change here is sent, and [receive] takes the phone's
 * changes (see LiveSync for which one wins). A workout that started on the phone is [offered] first and runs
 * here from the moment the app is open.
 *
 * Battery: the watch's CPU sleeps a few seconds after the wrist goes down, and a sleeping CPU runs no
 * timer. A partial wake lock is held only while a timer runs (rest, timed set, cardio), never in rep sets or
 * pauses. A strength day is about 15 minutes of rest plus 15 of cardio; keeping the CPU up then (screen off,
 * with the heart sensor running anyway) costs an estimated few percent of the Ultra's battery. The exact
 * alarm is the second line, for when the system takes the wake lock or the process away.
 */
class WorkoutService : LifecycleService() {

    companion object {
        private const val ACTION_START = "com.akash.agni.START"
        private const val ACTION_RESUME = "com.akash.agni.RESUME"
        private const val ACTION_FOLLOW = "com.akash.agni.FOLLOW"
        private const val ACTION_CUE = "com.akash.agni.CUE"
        private const val EXTRA_PLAN = "plan"
        private const val EXTRA_MEASURE = "measure"
        private const val EXTRA_TAKE_OVER = "takeOver"
        private const val CHANNEL = "workout"
        private const val NOTIFICATION_ID = 7

        private val _ui = MutableStateFlow<WorkoutUi?>(null)
        val ui: StateFlow<WorkoutUi?> = _ui.asStateFlow()
        private var instance: WorkoutService? = null

        private val _offered = MutableStateFlow<LiveState?>(null)
        /** A workout that runs on the phone and not here yet. */
        val offered: StateFlow<LiveState?> = _offered.asStateFlow()

        /** Outlives the service, so that ending the exercise is not cancelled by stopping the service. */
        private val cleanup = CoroutineScope(SupervisorJob() + Dispatchers.Main)

        fun has(context: Context, permission: String) =
            ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED

        /** Sensors or activity permission: needed to measure and for a "health" foreground service. */
        fun canMeasure(context: Context) = mayRunAsHealthService(
            has(context, heartPermission(Build.VERSION.SDK_INT)),
            has(context, Manifest.permission.ACTIVITY_RECOGNITION),
        )

        fun vault(context: Context) = SessionVault(context.filesDir)

        fun start(context: Context, planValue: String, measure: Boolean, takeOver: Boolean) =
            launch(context, intent(context, ACTION_START, measure, takeOver).putExtra(EXTRA_PLAN, planValue))

        fun resume(context: Context, measure: Boolean, takeOver: Boolean) =
            launch(context, intent(context, ACTION_RESUME, measure, takeOver))

        /** Runs the [offered] workout here too. Only from the open app: the service needs that to start. */
        fun follow(context: Context) {
            runCatching { launch(context, intent(context, ACTION_FOLLOW, measure = true, takeOver = false)) }
        }

        private fun ended(context: Context) = EndedWorkouts(File(context.filesDir, "ended-workouts.txt"))

        private fun send(context: Context, state: LiveState) {
            val app = context.applicationContext
            cleanup.launch { PhoneSync.sendLive(app, state) }
        }

        /** The phone's state of the workout. On the main thread. */
        fun receive(context: Context, remote: LiveState) {
            val service = instance
            if (service?.live != null) {
                service.receive(remote)
                return
            }
            // No workout runs here, but one may have been cut off.
            val vault = vault(context)
            val outbox = PhoneSync.outbox(context)
            val cut = recover(vault, outbox, PhoneSync.unit()) as? Recovery.Interrupted
            val now = System.currentTimeMillis()
            val id = remote.session.startedAt
            when (LiveSync.decide(cut?.session, remote, now) { it in ended(context) }) {
                Decision.TAKE -> if (remote.session.phase == Phase.DONE) {
                    ended(context).add(id)
                    withdraw(context, id)
                    handOver(remote.session, cut?.meta, vault, outbox)
                } else {
                    _offered.value = remote
                }
                Decision.REPLACE -> if (cut != null && saveInterrupted(cut, vault, outbox, now)) {
                    ended(context).add(cut.session.startedAt)
                    _offered.value = remote
                }
                Decision.DROP -> {
                    ended(context).add(id)
                    withdraw(context, id)
                    vault.clear()
                }
                // Over on the phone before it was ever shown here.
                Decision.KEEP -> if (remote.discarded || remote.session.phase == Phase.DONE) withdraw(context, id)
            }
        }

        private fun withdraw(context: Context, startedAt: Long) {
            if (_offered.value?.session?.startedAt != startedAt) return
            _offered.value = null
            FollowNotice.cancel(context)
        }

        /** "Save" or "Discard" for a workout that was cut off; on the phone it ends too. False if the disk refused. */
        fun endInterrupted(context: Context, cut: Recovery.Interrupted, discard: Boolean): Boolean {
            val done = LiveSync.stamp(cut.session, SessionEngine.finish(cut.session, System.currentTimeMillis()), auto = false)
            if (discard) vault(context).clear()
            else if (!handOver(done, cut.meta, vault(context), PhoneSync.outbox(context))) return false
            ended(context).add(done.startedAt)
            send(context, LiveState(Device.WATCH, done, discarded = discard))
            return true
        }

        private fun intent(context: Context, action: String, measure: Boolean, takeOver: Boolean) =
            Intent(context, WorkoutService::class.java).setAction(action)
                .putExtra(EXTRA_MEASURE, measure).putExtra(EXTRA_TAKE_OVER, takeOver)

        private fun launch(context: Context, intent: Intent) {
            if (canMeasure(context)) ContextCompat.startForegroundService(context, intent) else context.startService(intent)
        }

        /** Every button: a change from the engine. */
        fun act(change: (Session, Long) -> Session) {
            val service = instance ?: return
            val now = System.currentTimeMillis()
            val live = service.live ?: return
            service.apply(change(live.session, now), now)
        }

        fun swap(exerciseId: String) {
            val meta = instance?.live?.meta ?: return
            act { s, now ->
                SessionEngine.swapExercise(s, exerciseId, { startFor(it.exerciseId, meta.hints, meta.unit) }, now)
            }
        }

        fun discard() {
            instance?.discardWorkout()
        }

        fun dismissNotice() {
            instance?.live?.update(System.currentTimeMillis()) { it.copy(told = true) }
            _ui.value = _ui.value?.copy(notice = null)
        }

        /** After the summary: forget the workout and stop the service. */
        fun close(context: Context) {
            _ui.value = null
            context.stopService(Intent(context, WorkoutService::class.java))
        }

        private fun startFor(exerciseId: String, hints: Map<String, ExerciseHint>, unit: WeightUnit): SetStart {
            val kg = hints[exerciseId]?.weightKg ?: 0.0
            return SetStart(weightKg = kg, warmupWeightKg = unit.warmupWeightKg(kg))
        }
    }

    private var live: LiveWorkout? = null
    private var tracker: ExerciseTracker? = null
    private var loop: Job? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private var wakeFor: Long? = null
    private var alarmAt: Long? = null

    override fun onCreate() {
        super.onCreate()
        instance = this
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        super.onStartCommand(intent, flags, startId)
        // First of all: after startForegroundService (also from the alarm) there are only seconds for this.
        if (canMeasure(this)) goForeground(live?.session?.title ?: "Workout")
        if (live != null && _ui.value?.summary == null) {
            tick()
            return START_STICKY
        }

        val action = intent?.action
        val now = System.currentTimeMillis()
        val vault = vault(this)
        val stored = recover(vault, PhoneSync.outbox(this), PhoneSync.unit())
        val measure = intent?.getBooleanExtra(EXTRA_MEASURE, true) ?: true
        val takeOver = intent?.getBooleanExtra(EXTRA_TAKE_OVER, false) ?: false
        val offer = _offered.value
        // Also for Start: the workout that runs on the phone goes on, instead of a second one beside it.
        if (offer != null && (action == ACTION_FOLLOW || action == ACTION_START)) {
            val same = (stored as? Recovery.Interrupted)?.takeIf { it.session.startedAt == offer.session.startedAt }
            val id = offer.session.startedAt
            val meta = same?.meta?.copy(measure = measure) ?: Meta(id, PhoneSync.unit(), hints(), measure = measure)
            run(vault, LiveSync.adopt(same?.session, offer.session), meta, resumed = same != null, takeOver = takeOver)
            return START_STICKY
        }
        if (stored is Recovery.Interrupted) {
            // Never start over an unfinished workout. A restart by the system keeps what he had chosen.
            val byHim = action == ACTION_RESUME || action == ACTION_START
            val meta = if (byHim) stored.meta.copy(measure = measure) else stored.meta
            run(vault, stored.session, meta, resumed = true, takeOver = byHim && takeOver)
            return START_STICKY
        }

        val planValue = intent?.getStringExtra(EXTRA_PLAN)
        val workout = if (action == ACTION_START && planValue != null) workoutFor(planValue, PhoneSync.todayPlan()) else null
        if (planValue == null || workout == null) {
            stopForegroundAndSelf()
            return START_NOT_STICKY
        }
        val unit = PhoneSync.unit()
        val hints = hints()
        val fresh = SessionEngine.start(workout, planValue, now) { startFor(it.exerciseId, hints, unit) }
        val session = LiveSync.stamp(null, fresh, auto = false)
        run(vault, session, Meta(session.startedAt, unit, hints, measure = measure), resumed = false, takeOver = takeOver)
        return START_STICKY
    }

    private fun hints() = PhoneSync.todayPlan()?.hints ?: PhoneSync.plan.value?.hints.orEmpty()

    private fun run(vault: SessionVault, session: Session, meta: Meta, resumed: Boolean, takeOver: Boolean) {
        val now = System.currentTimeMillis()
        val workout = LiveWorkout(vault, session, meta, now)
        live = workout
        _ui.value = WorkoutUi(
            session, meta.unit, meta.hints, heartMissing = meta.heartLost || !meta.measure,
            notice = if (meta.heartLost && !meta.told) LOST else null,
        )
        if (canMeasure(this)) goForeground(session.title)
        record(workout, resumed, takeOver)
        val app = applicationContext
        cleanup.launch { PhoneSync.running(app, session.startedAt, session.planValue) }
        // Also for a workout of the phone's: so it knows that the watch buzzes.
        send(app, LiveState(Device.WATCH, session))
        _offered.value = null
        FollowNotice.cancel(app)
        WidgetUpdates.refresh(app)
        loop?.cancel()
        loop = lifecycleScope.launch {
            while (isActive) {
                tick()
                delay(if (live?.session?.phaseEndsAt != null) 200 else 1000)
            }
        }
        // Late after a kill: the engine ends the timers at their own times.
        tick()
    }

    private fun record(workout: LiveWorkout, resumed: Boolean, takeOver: Boolean) {
        if (!workout.meta.measure || !canMeasure(this)) return
        val t = ExerciseTracker(
            this,
            onHeartRate = { bpm ->
                // Not [workout]: another one can take its place while the measuring goes on (see replaceWith).
                val now = System.currentTimeMillis()
                live?.heartRate(bpm, now)
                if (bpm in 30..230) {
                    _ui.value = _ui.value?.copy(heartRate = bpm)
                    val app = applicationContext
                    if (live != null) cleanup.launch { PhoneSync.sendPulse(app, bpm, now) }
                }
            },
            onCalories = { live?.calories(it, System.currentTimeMillis()) },
            onLost = { superseded -> heartLost(if (superseded) LOST else STOPPED) },
        )
        tracker = t
        lifecycleScope.launch {
            // No answer counts as nobody: measuring starts, and says so itself if it fails.
            val owner = ownerWithin { ExerciseTracker.owner(this@WorkoutService) } ?: Owner.NONE
            val ok = when (recordingAction(owner, resumed, takeOver)) {
                Recording.ATTACH -> t.attach()
                Recording.SKIP -> false.also { heartLost(LOST) }
                Recording.START -> {
                    if (resumed) workout.update(System.currentTimeMillis()) { it.copy(totals = it.totals.newExercise()) }
                    t.start(
                        exerciseType(workout.session),
                        heart = has(this@WorkoutService, heartPermission(Build.VERSION.SDK_INT)),
                        activity = has(this@WorkoutService, Manifest.permission.ACTIVITY_RECOGNITION),
                    )
                }
            }
            // He may have ended the workout while we were starting.
            if (tracker !== t) t.stop() else if (!ok) heartLost(STOPPED)
        }
    }

    private fun heartLost(message: String) {
        val workout = live ?: return
        if (workout.meta.heartLost) return
        workout.update(System.currentTimeMillis()) { it.copy(heartLost = true) }
        _ui.value = _ui.value?.copy(heartRate = null, heartMissing = true, notice = message)
        buzz(400)
    }

    private fun exerciseType(s: Session): ExerciseType = when {
        s.planValue.startsWith("activity:") -> ExerciseType.WORKOUT
        s.cardioOnly -> ExerciseType.WALKING
        else -> ExerciseType.STRENGTH_TRAINING
    }

    private fun tick() {
        val workout = live ?: return
        if (_ui.value?.summary != null) return
        val now = System.currentTimeMillis()
        val step = SessionEngine.advance(workout.session, now)
        step.cues.forEach { cue -> buzzMs(cue)?.let(::buzz) }
        apply(step.session, now, auto = true)
    }

    /** A change made here: the phone gets it too. */
    private fun apply(new: Session, now: Long, auto: Boolean = false) {
        val old = live?.session ?: return
        if (_ui.value?.summary != null) return
        val s = LiveSync.stamp(old, new, auto)
        if (!LiveSync.same(old, s)) {
            send(this, LiveState(Device.WATCH, s, discarded = s.phase == Phase.DONE && s.sets.isEmpty()))
        }
        show(s, now)
    }

    private fun receive(remote: LiveState) {
        val workout = live ?: return
        val now = System.currentTimeMillis()
        when (LiveSync.decide(workout.session, remote, now) { it in ended(this) }) {
            Decision.KEEP -> Unit
            Decision.TAKE -> {
                show(LiveSync.adopt(workout.session, remote.session), now)
                // Its timer may have ended while it was on its way.
                tick()
            }
            Decision.REPLACE -> replaceWith(remote.session, workout, now)
            Decision.DROP -> {
                vault(this).clear()
                conclude(workout, discarded = true)
            }
        }
    }

    /** A newer workout was started on the phone: keep what was done in [old] and go on with [new], measuring as before. */
    private fun replaceWith(new: Session, old: LiveWorkout, now: Long) {
        val vault = vault(this)
        val done = SessionEngine.finish(old.session, now)
        if (done.sets.isEmpty()) vault.clear()
        // The disk refused: stay, or the sets are lost.
        else if (!handOver(done, old.meta, vault, PhoneSync.outbox(this))) return
        ended(this).add(done.startedAt)
        val meta = Meta(
            new.startedAt, old.meta.unit, hints(), measure = old.meta.measure,
            // The exercise goes on counting from its own start; that part belongs to the old workout.
            totals = Totals(kcalBase = -(old.meta.totals.kcalNow ?: 0.0)),
            heartLost = old.meta.heartLost, told = old.meta.told,
        )
        live = LiveWorkout(vault, new, meta, now)
        _ui.value = _ui.value?.copy(session = new, hints = meta.hints)
        if (canMeasure(this)) goForeground(new.title)
        val app = applicationContext
        cleanup.launch {
            PhoneSync.running(app, new.startedAt, new.planValue)
            PhoneSync.flush(app)
        }
        send(app, LiveState(Device.WATCH, new))
        WidgetUpdates.refresh(app)
        tick()
    }

    private fun show(new: Session, now: Long) {
        val workout = live ?: return
        workout.apply(new, now)
        _ui.value = _ui.value?.copy(session = new)
        keepTime(new, now)
        if (new.phase != Phase.DONE) return
        // Ended before the first set: there is nothing to keep. A light set alone is kept.
        if (new.sets.isEmpty()) vault(this).clear()
        conclude(workout, discarded = new.sets.isEmpty())
    }

    private fun discardWorkout() {
        val workout = live ?: return
        if (_ui.value?.summary != null) return
        send(this, LiveState(Device.WATCH, workout.session.let { it.copy(rev = it.rev + 1) }, discarded = true))
        vault(this).clear()
        conclude(workout, discarded = true)
    }

    /** The workout is over: keep it for the phone, then release everything. */
    private fun conclude(workout: LiveWorkout, discarded: Boolean) {
        val s = workout.session
        ended(this).add(s.startedAt)
        val kept = !discarded && handOver(s, workout.meta, vault(this), PhoneSync.outbox(this))
        val totals = workout.meta.totals
        val end = s.endedAt ?: System.currentTimeMillis()
        val summary = Summary(
            minutes = ((end - s.startedAt) / 60_000).toInt(), sets = s.sets.size,
            avgHr = totals.avgHr, maxHr = totals.maxHr, kcal = totals.kcal?.roundToInt(),
            completed = SessionEngine.isCompleted(s), discarded = discarded, kept = kept,
        )
        live = null
        loop?.cancel()
        applicationContext.let { cleanup.launch { PhoneSync.running(it, null) } }
        releaseTime()
        tracker?.let { t -> cleanup.launch { t.stop() } }
        tracker = null
        _ui.value = _ui.value?.copy(session = s, summary = summary, notice = null)
        if (summary.completed && !discarded) WidgetUpdates.completed(this, end)
        WidgetUpdates.refresh(this)
        if (kept) {
            val app = applicationContext
            cleanup.launch { PhoneSync.flush(app) }
        }
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
    }

    private fun stopForegroundAndSelf() {
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    // ---------- awake and on time ----------

    /** Wake lock and alarm follow the running timer; both change only when its end changes. */
    private fun keepTime(s: Session, now: Long) {
        val ms = wakeMs(s, now)
        if (ms == null) {
            releaseWakeLock()
        } else if (wakeFor != s.phaseEndsAt || wakeLock?.isHeld != true) {
            val lock = wakeLock ?: getSystemService(PowerManager::class.java)
                .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "agni:timer")
                .apply { setReferenceCounted(false) }
                .also { wakeLock = it }
            lock.acquire(ms)
            wakeFor = s.phaseEndsAt
        }
        val next = SessionEngine.nextCueAt(s, now)
        if (next == alarmAt) return
        alarmAt = next
        val alarms = getSystemService(AlarmManager::class.java)
        if (next == null) {
            alarms.cancel(cueIntent())
        } else if (Build.VERSION.SDK_INT < 31 || alarms.canScheduleExactAlarms()) {
            runCatching { alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next, cueIntent()) }
        } else {
            alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next, cueIntent())
        }
    }

    private fun cueIntent(): PendingIntent {
        val intent = Intent(this, WorkoutService::class.java).setAction(ACTION_CUE)
        val flags = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        return if (canMeasure(this)) PendingIntent.getForegroundService(this, 1, intent, flags)
        else PendingIntent.getService(this, 1, intent, flags)
    }

    private fun releaseWakeLock() {
        wakeLock?.let { if (it.isHeld) it.release() }
        wakeFor = null
    }

    private fun releaseTime() {
        releaseWakeLock()
        getSystemService(AlarmManager::class.java).cancel(cueIntent())
        alarmAt = null
    }

    private fun goForeground(title: String) {
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CHANNEL, "Workout", NotificationManager.IMPORTANCE_DEFAULT))
        val open = PendingIntent.getActivity(
            this, 0,
            Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val builder = NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_agni)
            .setContentTitle(title)
            .setContentText("Workout in progress")
            .setCategory(NotificationCompat.CATEGORY_WORKOUT)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOngoing(true)
            .setSilent(true)
            .setContentIntent(open)
        OngoingActivity.Builder(applicationContext, NOTIFICATION_ID, builder)
            .setStaticIcon(R.drawable.ic_stat_agni)
            .setTouchIntent(open)
            .setStatus(Status.Builder().addTemplate(title).build())
            .build()
            .apply(applicationContext)
        val type = if (Build.VERSION.SDK_INT >= 34) ServiceInfo.FOREGROUND_SERVICE_TYPE_HEALTH else 0
        // A restart from the background may be refused; the workout then runs on, woken by the alarm.
        runCatching { ServiceCompat.startForeground(this, NOTIFICATION_ID, builder.build(), type) }
    }

    /**
     * The exercise is left running on purpose when the system stops us in a workout: we attach to it again.
     * The stored session stays too.
     */
    override fun onDestroy() {
        loop?.cancel()
        releaseWakeLock()
        if (_ui.value?.summary == null) _ui.value = null
        if (instance === this) instance = null
        super.onDestroy()
    }

    /** Haptics only. As an alarm, so that it is felt with the screen off and in do-not-disturb. */
    private fun buzz(ms: Long) {
        val v: Vibrator = (
            if (Build.VERSION.SDK_INT >= 31) getSystemService(VibratorManager::class.java)?.defaultVibrator
            else @Suppress("DEPRECATION") (getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator)
            ) ?: return
        val effect = VibrationEffect.createOneShot(ms, VibrationEffect.DEFAULT_AMPLITUDE)
        if (Build.VERSION.SDK_INT >= 33) {
            v.vibrate(effect, VibrationAttributes.createForUsage(VibrationAttributes.USAGE_ALARM))
        } else {
            @Suppress("DEPRECATION")
            v.vibrate(effect, AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).build())
        }
    }
}

private const val LOST = "Another app is recording now. Your workout goes on without heart rate."
private const val STOPPED = "Heart rate stopped. Your workout goes on without it."
