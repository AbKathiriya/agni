@file:SuppressLint("RestrictedApi")

package com.akash.agni.wear.widget

import android.annotation.SuppressLint
import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.compose.ui.graphics.toArgb
import androidx.glance.wear.core.ContainerInfo
import androidx.glance.wear.core.WearWidgetParams
import androidx.glance.wear.core.WidgetInstanceId
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.akash.agni.data.DayKind
import com.akash.agni.wear.ui.hue
import com.github.takahirom.roborazzi.captureRoboImage
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

private val states = mapOf(
    "ready" to WidgetState.Ready(DayKind.UPPER, "Upper", 45, "upper_cond"),
    "rest" to WidgetState.Rest,
    "done" to WidgetState.Done(DayKind.LEGS, "Legs"),
    "running" to WidgetState.Running(DayKind.FULL, "Whole body"),
    "noplan" to WidgetState.NoPlan,
    "long" to WidgetState.Ready(DayKind.WALK, "Badminton with the office team", 45, "activity:x"),
)

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w227dp-h227dp-round-xhdpi", application = Application::class)
class WidgetRenderTest {
    private val context = ApplicationProvider.getApplicationContext<Application>()

    /** The lines stacked and centred on the day's color, as the widget's column does. */
    private fun draw(state: WidgetState, width: Int, height: Int): Bitmap {
        val scale = context.resources.displayMetrics.density
        val pieces = WidgetArt.pieces(context, face(state, height < 100), width, height)
        val used = pieces.sumOf { it.height } + WidgetArt.GAP * (pieces.size - 1)
        assertTrue("$used dp in $height dp", used <= height)
        val bitmap = Bitmap.createBitmap((width * scale).toInt(), (height * scale).toInt(), Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(state.kind.hue.toArgb())
        var top = (height - used) / 2f
        for (p in pieces) {
            canvas.drawBitmap(p.bitmap, (width - p.width) / 2f * scale, top * scale, null)
            top += p.height + WidgetArt.GAP
        }
        return bitmap
    }

    @Test fun eachStateAtBothSizes() {
        for ((name, state) in states) {
            draw(state, 208, 68).captureRoboImage("src/test/screenshots/widget_${name}_small.png")
            draw(state, 216, 128).captureRoboImage("src/test/screenshots/widget_${name}_large.png")
        }
    }

    @Test fun theDocumentSerializesAtBothSizes() = runBlocking {
        for (type in listOf(ContainerInfo.CONTAINER_TYPE_SMALL, ContainerInfo.CONTAINER_TYPE_LARGE)) {
            val params = WearWidgetParams(
                instanceId = WidgetInstanceId(namespace = "test", id = 1),
                containerType = type,
                widthDp = 224f,
                heightDp = if (type == ContainerInfo.CONTAINER_TYPE_SMALL) 84f else 144f,
                horizontalPaddingDp = 8f,
                verticalPaddingDp = 8f,
                cornerRadiusDp = 26f,
            )
            // Each state, without the data layer: Play services never answers here.
            for (state in states.values) {
                val data = TodayWidget().document(context, params, state)
                assertTrue(data.captureRawContent(context, params).rcDocument.isNotEmpty())
            }
        }
    }
}
