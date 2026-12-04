package com.akash.agni.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.akash.agni.ui.theme.Agni
import java.text.NumberFormat
import kotlin.math.abs
import kotlin.math.roundToInt

private val CardShape = RoundedCornerShape(24.dp)

/** The app's card: generous radius, a hairline edge in dark mode, flat (no shadow). */
@Composable
fun AgniCard(
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.surface,
    padding: Dp = 18.dp,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val border = BorderStroke(1.dp, Agni.colors.cardBorder)
    val inner: @Composable () -> Unit = {
        Column(Modifier.padding(padding), verticalArrangement = Arrangement.spacedBy(12.dp), content = content)
    }
    if (onClick != null) {
        val interaction = remember { MutableInteractionSource() }
        val pressed by interaction.collectIsPressedAsState()
        val scale by animateFloatAsState(if (pressed) 0.985f else 1f, label = "card press")
        Surface(
            onClick = onClick, modifier = modifier.scale(scale), shape = CardShape, color = color,
            border = border, interactionSource = interaction, content = inner,
        )
    } else {
        Surface(modifier = modifier, shape = CardShape, color = color, border = border, content = inner)
    }
}

/** Soft palette-colored glow at the top of a screen; stays put while content scrolls over it. */
@Composable
fun Modifier.topGlow(): Modifier {
    val glow = Agni.colors.glow
    return drawBehind {
        drawRect(
            Brush.radialGradient(
                listOf(glow, Color.Transparent),
                center = Offset(size.width * 0.75f, -size.width * 0.15f),
                radius = size.width * 1.05f,
            )
        )
    }
}

/** Small uppercase label above a section or inside a card. */
@Composable
fun SectionLabel(text: String, modifier: Modifier = Modifier, color: Color = MaterialTheme.colorScheme.onSurfaceVariant) {
    Text(text.uppercase(), modifier, style = MaterialTheme.typography.labelSmall, color = color)
}

/** An icon in a softly tinted circle. */
@Composable
fun IconBadge(icon: ImageVector, tint: Color, modifier: Modifier = Modifier, size: Dp = 36.dp) {
    Box(
        modifier.size(size).clip(CircleShape).background(tint.copy(alpha = 0.14f)),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(size * 0.5f))
    }
}

/** Primary call to action: full-width pill filled with the ember gradient, with a light press squash. */
@Composable
fun EmberButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    height: Dp = 56.dp,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.97f else 1f, label = "button press")
    val c = Agni.colors
    Row(
        modifier.fillMaxWidth().height(height).scale(scale).clip(CircleShape).background(c.ember)
            .clickable(interactionSource = interaction, indication = null, role = Role.Button, onClick = onClick),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, tint = c.onEmber, modifier = Modifier.size(22.dp))
            Spacer(Modifier.width(8.dp))
        }
        Text(text, color = c.onEmber, style = MaterialTheme.typography.titleMedium)
    }
}

/**
 * Animated progress bar. With no [color] it uses the ember gradient; pass a color for metric bars
 * (protein blue, steps green…).
 */
@Composable
fun ProgressBar(
    fraction: Float,
    modifier: Modifier = Modifier,
    color: Color = Color.Unspecified,
    height: Dp = 8.dp,
) {
    val animated by animateFloatAsState(
        fraction.coerceIn(0f, 1f), tween(700, easing = FastOutSlowInEasing), label = "progress",
    )
    val fill: Brush = if (color == Color.Unspecified) Brush.horizontalGradient(Agni.colors.emberColors)
    else Brush.horizontalGradient(listOf(color.copy(alpha = 0.75f), color))
    Box(
        modifier.fillMaxWidth().height(height).clip(CircleShape)
            .background(MaterialTheme.colorScheme.surfaceVariant)
    ) {
        if (animated > 0.001f) {
            Box(Modifier.fillMaxWidth(animated.coerceAtLeast(0.04f)).height(height).clip(CircleShape).background(fill))
        }
    }
}

/**
 * Animated ring. With no [color] it draws an ember sweep gradient that brightens toward the tip.
 */
@Composable
fun Ring(
    fraction: Float,
    size: Dp,
    stroke: Dp,
    modifier: Modifier = Modifier,
    color: Color = Color.Unspecified,
    content: @Composable BoxScope.() -> Unit = {},
) {
    val track = MaterialTheme.colorScheme.surfaceVariant
    val stops = Agni.colors.emberColors
    val animated by animateFloatAsState(
        fraction.coerceIn(0f, 1f), tween(900, easing = FastOutSlowInEasing), label = "ring",
    )
    Box(modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize().rotate(-90f)) {
            val s = stroke.toPx()
            val arcSize = Size(this.size.width - s, this.size.height - s)
            val topLeft = Offset(s / 2, s / 2)
            drawArc(track, 0f, 360f, false, topLeft, arcSize, style = Stroke(s))
            if (animated <= 0.001f) return@Canvas
            val gradient = color == Color.Unspecified
            val brush: Brush = if (gradient) {
                val end = animated.coerceAtLeast(0.02f)
                Brush.sweepGradient(
                    0f to stops[0], end * 0.55f to stops[1], end to stops[2], 1f to stops[2],
                    center = center,
                )
            } else SolidColor(color)
            // Soft halo under the arc, then the arc itself.
            val haloColor = if (gradient) stops[1] else color
            drawArc(haloColor.copy(alpha = 0.10f), 0f, 360f * animated, false, topLeft, arcSize, style = Stroke(s * 1.9f, cap = StrokeCap.Round))
            drawArc(brush, 0f, 360f * animated, false, topLeft, arcSize, style = Stroke(s, cap = StrokeCap.Round))
            // The sweep gradient wraps at 0°, which would tint the rounded start cap with the end color.
            if (gradient) {
                val r = arcSize.width / 2
                drawCircle(stops[0], radius = s / 2, center = Offset(center.x + r, center.y))
            }
        }
        content()
    }
}

/** A number that counts up/down to its new value. */
@Composable
fun AnimatedCount(value: Int, style: TextStyle, modifier: Modifier = Modifier, color: Color = Color.Unspecified, format: (Int) -> String = { it.commas() }) {
    val shown by animateIntAsState(value, tween(700, easing = FastOutSlowInEasing), label = "count")
    Text(format(shown), modifier, style = style, color = color)
}

@Composable
fun Muted(text: String, modifier: Modifier = Modifier, style: TextStyle = MaterialTheme.typography.bodyMedium) {
    Text(text, modifier, color = MaterialTheme.colorScheme.onSurfaceVariant, style = style)
}

@Composable
fun StatTile(
    label: String,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    tint: Color = MaterialTheme.colorScheme.primary,
    content: @Composable ColumnScope.() -> Unit,
) {
    AgniCard(modifier, padding = 16.dp) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            if (icon != null) IconBadge(icon, tint, size = 30.dp)
            SectionLabel(label)
        }
        content()
    }
}

@Composable
fun <T> ChipRow(options: List<T>, selected: T, label: (T) -> String, onSelect: (T) -> Unit, modifier: Modifier = Modifier) {
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEach { o ->
            FilterChip(
                selected = o == selected, onClick = { onSelect(o) }, label = { Text(label(o)) },
                shape = CircleShape,
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                    selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                ),
            )
        }
    }
}

@Composable
fun NumberField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    suffix: String? = null,
) {
    OutlinedTextField(
        value = value,
        onValueChange = { v -> onValueChange(v.filter { it.isDigit() || it == '.' }) },
        label = { Text(label) },
        suffix = if (suffix != null) { { Text(suffix) } } else null,
        singleLine = true,
        shape = RoundedCornerShape(14.dp),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        modifier = modifier,
    )
}

@Composable
fun KeyValue(key: String, value: String, modifier: Modifier = Modifier, dot: Color? = null) {
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        if (dot != null) {
            Box(Modifier.size(8.dp).clip(CircleShape).background(dot))
            Spacer(Modifier.width(8.dp))
        }
        Muted(key, Modifier.weight(1f))
        Text(value, style = MaterialTheme.typography.titleSmall)
    }
}

fun Int.commas(): String = NumberFormat.getIntegerInstance().format(this)
fun Long.commas(): String = NumberFormat.getIntegerInstance().format(this)
fun Double.kcal(): String = roundToInt().commas()

/** 2.0 -> "2", 2.5 -> "2.5", 0.333 -> "0.3" */
fun Double.short(): String {
    val r = (this * 10).roundToInt() / 10.0
    return if (abs(r - r.roundToInt()) < 1e-9) r.roundToInt().toString() else r.toString()
}

fun Double.signed(unit: String = ""): String = (if (this > 0) "+" else if (this < 0) "−" else "") + abs(this).short() + unit
