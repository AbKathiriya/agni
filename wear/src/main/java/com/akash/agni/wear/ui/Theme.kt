package com.akash.agni.wear.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.wear.compose.material.Colors
import androidx.wear.compose.material.MaterialTheme
import androidx.wear.compose.material.Typography
import com.akash.agni.R

/** The phone's "Pulse" palette on a true-black watch background (black pixels are off on the OLED). */
object AgniColors {
    val Orange = Color(0xFFFF9F45)
    val Pink = Color(0xFFFF5C93)
    val Magenta = Color(0xFFFF3D7F)
    val Purple = Color(0xFFB04DFF)
    val Mint = Color(0xFF2EE6A8)
    val Surface = Color(0xFF1C1D20)
    val Muted = Color(0xFFA3A7AD)
    val Hero = Brush.linearGradient(listOf(Orange, Magenta, Purple))
}

val Display = FontFamily(
    Font(R.font.space_grotesk_semibold, FontWeight.SemiBold),
    Font(R.font.space_grotesk_bold, FontWeight.Bold),
)

val Body = FontFamily(
    Font(R.font.inter_regular, FontWeight.Normal),
    Font(R.font.inter_medium, FontWeight.Medium),
)

/** Big timers and counts: Space Grotesk with tabular digits so they don't jitter. */
val NumberStyle = TextStyle(fontFamily = Display, fontWeight = FontWeight.Bold, fontFeatureSettings = "tnum", letterSpacing = (-0.5).sp)

private val colors = Colors(
    primary = AgniColors.Pink,
    primaryVariant = AgniColors.Purple,
    secondary = AgniColors.Orange,
    secondaryVariant = AgniColors.Magenta,
    background = Color.Black,
    surface = AgniColors.Surface,
    onPrimary = Color.White,
    onSecondary = Color.Black,
    onBackground = Color.White,
    onSurface = Color.White,
    onSurfaceVariant = AgniColors.Muted,
)

@Composable
fun AgniWearTheme(content: @Composable () -> Unit) {
    MaterialTheme(colors = colors, typography = Typography(defaultFontFamily = Body), content = content)
}
