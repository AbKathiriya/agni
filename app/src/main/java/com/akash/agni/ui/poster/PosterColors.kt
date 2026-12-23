package com.akash.agni.ui.poster

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import com.akash.agni.data.DayKind

/** The colors of the poster design. Use [PosterTheme.colors] on screens; these are the raw values. */
object PosterColors {
    val Ink = Color(0xFF1C1646)
    val Ink2 = Color(0xFF4A4470)
    val Genda = Color(0xFFFFB21A)
    val GendaDeep = Color(0xFFF7A000)
    val Sindoor = Color(0xFFF4664C)
    val SindoorDeep = Color(0xFFE4523A)
    val Peacock = Color(0xFF2BA3A0)
    val PeacockDeep = Color(0xFF1E8C8A)
    val Sky = Color(0xFF9ED2FF)
    val SkyDeep = Color(0xFF83C2F7)
    val Lilac = Color(0xFFCFC6F2)
    val LilacDeep = Color(0xFFBDB2E8)
    val Mist = Color(0xFFF3F1FA)
    val Indigo = Color(0xFF3B2FB5)
    val Line = Color(0xFFE2DEF0)
    val White = Color(0xFFFFFFFF)

    /** Dark theme, from the "Today at night" picture. */
    val Night = Color(0xFF120E2E)
    val NightFloor = Color(0xFF1A1540)
    val NightCard = Color(0xFF2A2358)
    val NightSoft = Color(0xFF2E2760)
    val NightTrack = Color(0xFF3A3470)

    internal val NavIdle = Color(0xFF645E8A)
    internal val NavIdleNight = Color(0xFFA79FD6)
    internal val Muted = Color(0xFF837CA8)
    internal val MutedNight = Color(0xFF8F86C4)
}

/** The color of a kind of day: tiles, week bands and marks. Text on it is always [PosterColors.Ink]. */
val DayKind.hue: Color
    get() = when (this) {
        DayKind.LEGS -> PosterColors.Genda
        DayKind.UPPER -> PosterColors.Sindoor
        DayKind.FULL -> PosterColors.Peacock
        DayKind.WALK -> PosterColors.Sky
        DayKind.REST -> PosterColors.Lilac
    }

/**
 * The poster of one kind of day. [field] is the color field, [floor] the band the athlete stands on, [on] the
 * text color on the field and [onFloor] on the floor. [accent] is the day's hue for marks.
 */
@Immutable
data class FieldColors(
    val field: Color,
    val floor: Color,
    val on: Color,
    val onFloor: Color,
    val accent: Color,
) {
    /** False where small text directly on the floor is too faint; put it in a pill there ([FloorTextButton]). */
    val floorTextSafe: Boolean get() = contrastRatio(onFloor, floor) >= 4.5f
}

/** `DayKind.LEGS.field(dark)`: the poster colors of that day. In the dark theme every day is a night sky. */
fun DayKind.field(dark: Boolean = false): FieldColors =
    if (dark) {
        FieldColors(PosterColors.Night, PosterColors.NightFloor, PosterColors.White, PosterColors.White, hue)
    } else {
        val floor = when (this) {
            DayKind.LEGS -> PosterColors.GendaDeep
            DayKind.UPPER -> PosterColors.SindoorDeep
            DayKind.FULL -> PosterColors.PeacockDeep
            DayKind.WALK -> PosterColors.SkyDeep
            DayKind.REST -> PosterColors.LilacDeep
        }
        FieldColors(hue, floor, PosterColors.Ink, PosterColors.Ink, hue)
    }

/** Every color a screen needs, for one kind of day and one theme. Read it from [PosterTheme.colors]. */
@Immutable
data class PosterScheme(
    val kind: DayKind,
    val dark: Boolean,
    val field: FieldColors,
    /** The main button (Start, Set done). */
    val action: Color,
    val onAction: Color,
    /** The second button on the field or floor (Adjust). Translucent in the light theme. */
    val soft: Color,
    val onSoft: Color,
    /** The white sheet, its text, its quiet text, its tiles and its hairlines. */
    val sheet: Color,
    val onSheet: Color,
    val onSheetVariant: Color,
    val mist: Color,
    val line: Color,
    /** Lilac pills and cards (Log food, reward). */
    val accent: Color,
    val onAccent: Color,
    /** The picked tile or tab. */
    val selected: Color,
    val onSelected: Color,
    val navSelected: Color,
    val navIdle: Color,
    /** The glyph of a day that is not done yet. */
    val muted: Color,
)

fun posterScheme(kind: DayKind, dark: Boolean): PosterScheme = with(PosterColors) {
    if (dark) {
        PosterScheme(
            kind, true, kind.field(true),
            action = Genda, onAction = Ink, soft = NightSoft, onSoft = White,
            sheet = Ink, onSheet = White, onSheetVariant = Lilac, mist = NightCard, line = NightSoft,
            accent = Indigo, onAccent = White, selected = Genda, onSelected = Ink,
            navSelected = White, navIdle = NavIdleNight, muted = MutedNight,
        )
    } else {
        PosterScheme(
            kind, false, kind.field(false),
            action = Ink, onAction = White, soft = White.copy(alpha = .4f), onSoft = Ink,
            sheet = White, onSheet = Ink, onSheetVariant = Ink2, mist = Mist, line = Line,
            accent = Lilac, onAccent = Ink, selected = Ink, onSelected = White,
            navSelected = Ink, navIdle = NavIdle, muted = Muted,
        )
    }
}

/** WCAG contrast of [fg] on the opaque [bg]; a translucent [fg] is blended first. */
fun contrastRatio(fg: Color, bg: Color): Float {
    val a = fg.compositeOver(bg).luminance() + .05f
    val b = bg.luminance() + .05f
    return if (a > b) a / b else b / a
}

/** One text or icon color on one background that the kit offers. [min] is the contrast it must reach. */
data class ColorPair(val name: String, val fg: Color, val bg: Color, val min: Float)

/** All pairs that the components draw, so that a test can check each of them. */
fun PosterScheme.colorPairs(): List<ColorPair> = buildList {
    val id = "$kind ${if (dark) "dark" else "light"}"
    fun pair(name: String, fg: Color, bg: Color, min: Float = 4.5f) = add(ColorPair("$id $name", fg, bg, min))
    pair("text on field", field.on, field.field)
    // Where the floor is not safe for small text, the kit draws only large text and icons on it.
    pair("text on floor", field.onFloor, field.floor, if (field.floorTextSafe) 4.5f else 3f)
    pair("action", onAction, action)
    pair("soft on field", onSoft, soft.compositeOver(field.field))
    pair("soft on floor", onSoft, soft.compositeOver(field.floor))
    pair("sheet", onSheet, sheet)
    pair("sheet quiet", onSheetVariant, sheet)
    pair("tile", onSheet, mist)
    pair("tile quiet", onSheetVariant, mist)
    pair("accent", onAccent, accent)
    pair("selected", onSelected, selected)
    pair("nav selected", navSelected, sheet)
    pair("nav idle", navIdle, sheet)
    pair("glyph not done", muted, mist, 3f)
    pair("today outline", if (dark) kind.hue else onSheet, sheet, 3f)
    pair("highlight card", PosterColors.Ink, PosterColors.Genda)
    pair("lilac title on night card", PosterColors.Lilac, PosterColors.NightCard)
    for (k in DayKind.entries) pair("on ${k.name} tile", PosterColors.Ink, k.hue)
}
