package com.akash.agni.ui.poster

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * The fill of a [PillButton]. Primary: the one main action. Soft: beside it on the field. Accent: lilac.
 * Mist: a quiet action in a sheet. Danger: something hurts.
 */
enum class PillStyle { Primary, Soft, Accent, Mist, Danger }

@Composable
private fun PillStyle.colors(): Pair<Color, Color> {
    val c = PosterTheme.colors
    return when (this) {
        PillStyle.Primary -> c.action to c.onAction
        PillStyle.Soft -> c.soft to c.onSoft
        PillStyle.Accent -> c.accent to c.onAccent
        PillStyle.Mist -> c.mist to c.onSheet
        PillStyle.Danger -> Color(0xFFFFD9CF) to Color(0xFF7E1C0D)
    }
}

/**
 * A round-ended button. Give it `Modifier.weight(1f)` or `fillMaxWidth()` to stretch it.
 *
 * `PillButton("Log food", onLog, style = PillStyle.Accent, height = 44.dp, fontSize = 17.sp)`
 */
@Composable
fun PillButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    style: PillStyle = PillStyle.Primary,
    icon: ImageVector? = null,
    height: Dp = 60.dp,
    fontSize: TextUnit = 19.sp,
    enabled: Boolean = true,
    padding: Dp = 20.dp,
) {
    val (fill, content) = style.colors()
    Row(
        modifier
            .minimumInteractiveComponentSize()
            .alpha(if (enabled) 1f else .45f)
            .heightIn(min = height)
            .clip(RoundedCornerShape(percent = 50))
            .background(fill)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = padding, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) Icon(icon, null, Modifier.size(24.dp), tint = content)
        Text(text, color = content, style = PosterType.button.copy(fontSize = fontSize), textAlign = TextAlign.Center)
    }
}

/** The one big button that starts the workout. `StartButton("Start, 45 min", onStart, Modifier.weight(1f))` */
@Composable
fun StartButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    PillButton(text, onClick, modifier, icon = PosterIcons.Play, enabled = enabled)
}

/**
 * A plain text button on the floor. Where the floor color is too strong for small text it gets a soft pill.
 *
 * `FloorTextButton("Something hurts", onHurts, Modifier.align(Alignment.CenterHorizontally))`
 */
@Composable
fun FloorTextButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val c = PosterTheme.colors
    val safe = c.field.floorTextSafe
    Box(
        modifier
            .heightIn(min = 48.dp)
            .widthIn(min = 48.dp)
            .clip(RoundedCornerShape(percent = 50))
            .background(if (safe) Color.Transparent else c.soft)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, color = if (safe) c.field.onFloor else c.onSoft, style = PosterType.text(17.sp, 700, 1.1f))
    }
}

/**
 * A round icon button with a 48 dp touch area.
 *
 * `RoundIconButton(PosterIcons.Back, "Back", onBack)`
 */
@Composable
fun RoundIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 48.dp,
    iconSize: Dp = 24.dp,
    container: Color = Color.Transparent,
    tint: Color = LocalContentColor.current,
) {
    Box(
        modifier
            .minimumInteractiveComponentSize()
            .size(size)
            .clip(CircleShape)
            .background(container)
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription, Modifier.size(iconSize), tint = tint)
    }
}
