package com.akash.agni.ui.form

import com.akash.agni.form.BodyFrame
import com.akash.agni.form.CheckLog
import com.akash.agni.form.Joints
import com.akash.agni.form.Move
import com.akash.agni.form.Pt
import com.akash.agni.form.Stage
import java.io.File
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Robolectric for the JSON of the check log. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class FormViewModelTest {
    private val file = File.createTempFile("checks", ".jsonl").apply { delete() }
    private val log = CheckLog(file)
    private val vm = FormViewModel(Move.GOBLET_SQUAT, log)
    private val ui get() = vm.ui.value

    @After fun tearDown() { file.delete() }

    private fun empty(ms: Long, width: Float = .75f) = BodyFrame(ms, emptyList(), width)

    /** Somebody standing side-on, still. */
    private fun standing(ms: Long, width: Float = .75f): BodyFrame {
        val points = MutableList(Joints.COUNT) { Pt(.4f, .2f, .9f) }
        for ((joint, y) in listOf(Joints.SHOULDER to .3f, Joints.HIP to .5f, Joints.KNEE to .65f, Joints.ANKLE to .8f)) {
            points[joint] = Pt(.4f, y, .9f)
            points[joint + 1] = Pt(.41f, y, .6f)
        }
        return BodyFrame(ms, points, width)
    }

    private fun record() {
        vm.start()
        vm.startCountdown()
        for (i in 0..140) vm.onFrame(standing(i * 50L), 0)
        assertEquals(Stage.RECORDING, ui.live.stage)
    }

    @Test fun framingEndsAfterItsTimeLimit() {
        vm.start()
        vm.onFrame(empty(0), 0)
        vm.framingTimedOut()
        assertEquals(FormScreenName.SETUP, ui.screen)
        assertNotNull(ui.notice)
    }

    @Test fun theTimeLimitDoesNotEndARecording() {
        record()
        vm.framingTimedOut()
        assertEquals(FormScreenName.LIVE, ui.screen)
    }

    @Test fun startingWithoutFramesSaysSoUntilOneArrives() {
        vm.start()
        vm.startCountdown()
        assertTrue(ui.cameraFailed)
        vm.onFrame(empty(0), 0)
        assertEquals(false, ui.cameraFailed)
        assertEquals(Stage.COUNTDOWN, ui.live.stage)
    }

    @Test fun turningThePhoneWhileRecordingShowsTheResult() {
        record()
        vm.onFrame(standing(8000, width = 1.33f), 0)
        assertEquals(FormScreenName.RESULT, ui.screen)
        assertNotNull(ui.result)
    }

    @Test fun nothingIsStoredUntilBothAnswersAndSave() {
        // Standing still gives no judgement, so make the reps: down and up, twice.
        record()
        var ms = 7100L
        repeat(2) {
            for (i in 0..80) {
                val down = if (i < 40) i / 40f else (80 - i) / 40f
                val f = standing(ms)
                val p = f.points.toMutableList()
                for (n in listOf(Joints.SHOULDER, Joints.HIP)) for (j in n..n + 1) {
                    p[j] = p[j].copy(x = p[j].x - .14f * down, y = p[j].y + .14f * down)
                }
                vm.onFrame(BodyFrame(ms, p, f.width), 0)
                ms += 50
            }
        }
        vm.finish()
        assertNull(ui.result!!.cantTell)
        assertNull("the app's count is not offered as yours", ui.real)
        vm.save()
        vm.setRight(false)
        vm.save()
        assertTrue(log.read().isEmpty())
        vm.setReal(3)
        assertTrue(log.read().isEmpty())
        vm.save()
        vm.save()
        assertEquals(listOf(3 to false), log.read().map { it.real to it.right })
    }
}
