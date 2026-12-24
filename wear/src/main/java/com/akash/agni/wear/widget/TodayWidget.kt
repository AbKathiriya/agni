@file:SuppressLint("RestrictedApi")

package com.akash.agni.wear.widget

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.compose.remote.creation.compose.action.rememberPendingIntentAction
import androidx.compose.remote.creation.compose.layout.RemoteAlignment
import androidx.compose.remote.creation.compose.layout.RemoteArrangement
import androidx.compose.remote.creation.compose.layout.RemoteBox
import androidx.compose.remote.creation.compose.layout.RemoteColumn
import androidx.compose.remote.creation.compose.layout.RemoteImage
import androidx.compose.remote.creation.compose.modifier.RemoteModifier
import androidx.compose.remote.creation.compose.modifier.background
import androidx.compose.remote.creation.compose.modifier.clickable
import androidx.compose.remote.creation.compose.modifier.fillMaxSize
import androidx.compose.remote.creation.compose.modifier.height
import androidx.compose.remote.creation.compose.modifier.width
import androidx.compose.remote.creation.compose.state.RemoteImageBitmap
import androidx.compose.remote.creation.compose.state.rc
import androidx.compose.remote.creation.compose.state.rdp
import androidx.compose.remote.creation.compose.state.rs
import androidx.compose.ui.graphics.asImageBitmap
import androidx.glance.wear.AssociateWithGlanceWearWidget
import androidx.glance.wear.GlanceWearWidget
import androidx.glance.wear.GlanceWearWidgetService
import androidx.glance.wear.WearWidgetData
import androidx.glance.wear.WearWidgetDocument
import androidx.glance.wear.core.ContainerInfo
import androidx.glance.wear.core.WearWidgetParams
import com.akash.agni.wear.MainActivity
import com.akash.agni.wear.ui.hue
import java.time.LocalDate

/**
 * Today's workout on the watch's widget page (Wear OS 7), or as a tile on Wear OS 4 to 6. It is redrawn when
 * a plan arrives, a workout starts or ends, and after midnight (see WidgetUpdates).
 */
class TodayWidget : GlanceWearWidget() {

    override suspend fun provideWidgetData(context: Context, params: WearWidgetParams): WearWidgetData {
        val state = WidgetUpdates.read(context)
        WidgetUpdates.scheduleMidnight(context)
        return document(context, params, state)
    }

    fun document(context: Context, params: WearWidgetParams, state: WidgetState): WearWidgetData {
        val small = params.containerType == ContainerInfo.CONTAINER_TYPE_SMALL
        val face = face(state, small)
        val width = (params.widthDp - 2 * params.horizontalPaddingDp).toInt()
        val height = (params.heightDp - 2 * params.verticalPaddingDp).toInt()
        val pieces = WidgetArt.pieces(context, face, width, height)
        val start = (state as? WidgetState.Ready)?.planValue
        val day = LocalDate.now().toEpochDay()
        val color = state.kind.hue
        val spoken = listOf(face.title, face.detail).filter { it.isNotEmpty() }.joinToString(", ")

        return WearWidgetDocument(
            background = { RemoteBox(modifier = RemoteModifier.fillMaxSize().background(color.rc)) },
        ) {
            val open = rememberPendingIntentAction { openApp(it) }
            val press = if (start == null) open else rememberPendingIntentAction { startWorkout(it, start, day) }
            RemoteColumn(
                modifier = RemoteModifier.fillMaxSize().clickable(open),
                verticalArrangement = RemoteArrangement.Center,
                horizontalAlignment = RemoteAlignment.CenterHorizontally,
            ) {
                pieces.forEachIndexed { i, piece ->
                    if (i > 0) RemoteBox(modifier = RemoteModifier.height(WidgetArt.GAP.rdp))
                    val size = RemoteModifier.width(piece.width.rdp).height(piece.height.rdp)
                    RemoteImage(
                        bitmap = RemoteImageBitmap(piece.bitmap.asImageBitmap()),
                        contentDescription = (if (piece.isButton) face.button.orEmpty() else spoken).rs,
                        modifier = if (piece.isButton) size.clickable(press) else size,
                    )
                }
            }
        }
    }

    private fun openApp(context: Context): PendingIntent =
        activity(context, 0, Intent(context, MainActivity::class.java))

    private fun startWorkout(context: Context, planValue: String, day: Long): PendingIntent = activity(
        context,
        1,
        Intent(context, MainActivity::class.java).setAction(MainActivity.ACTION_START_TODAY)
            .putExtra(MainActivity.EXTRA_PLAN, planValue).putExtra(MainActivity.EXTRA_DAY, day),
    )

    private fun activity(context: Context, code: Int, intent: Intent): PendingIntent = PendingIntent.getActivity(
        context,
        code,
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )
}

@AssociateWithGlanceWearWidget(TodayWidget::class)
class TodayWidgetService : GlanceWearWidgetService() {
    override val widget: GlanceWearWidget = TodayWidget()
}
