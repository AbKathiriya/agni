package com.akash.agni.widget

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceModifier
import androidx.glance.LocalContext
import androidx.glance.LocalSize
import androidx.glance.action.Action
import androidx.glance.action.clickable
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.appWidgetBackground
import androidx.glance.appwidget.cornerRadius
import androidx.glance.background
import androidx.glance.color.ColorProvider
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextAlign
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.akash.agni.ui.poster.PosterScheme
import com.akash.agni.ui.poster.posterScheme

/** The poster colors of the day, for the phone's light and dark theme. */
private class WidgetColors(val light: PosterScheme, val dark: PosterScheme) {
    fun of(color: (PosterScheme) -> Color): ColorProvider = ColorProvider(day = color(light), night = color(dark))

    val field = of { it.field.field }
    val onField = of { it.field.on }
    val action = of { it.action }
    val onAction = of { it.onAction }
    val sheet = of { it.sheet }
    val onSheet = of { it.onSheet }
    val quiet = of { it.onSheetVariant }
    val accent = of { it.accent }
    val onAccent = of { it.onAccent }
}

private fun colors(state: WidgetState) = WidgetColors(posterScheme(state.kind, false), posterScheme(state.kind, true))

/** "Agni today": the workout on the day's color, and below it the food that is left, as on the Today screen. */
@Composable
fun TodayWidgetContent(state: WidgetState) {
    val context = LocalContext.current
    val size = LocalSize.current
    val shape = widgetShape(size.width.value, size.height.value)
    val c = colors(state)
    val button = state.button
    val tap = button?.let {
        actionStartActivity(
            when (it.action) {
                WidgetAction.OPEN -> openApp(context)
                WidgetAction.TODAY -> openToday(context)
                else -> startWorkout(context, state)
            },
        )
    }
    Column(
        GlanceModifier.fillMaxSize().appWidgetBackground().background(c.field).cornerRadius(24.dp)
            .clickable(actionStartActivity(openApp(context))),
    ) {
        val side = if (shape.tiny) 8.dp else 12.dp
        val space = if (shape.tiny) 2.dp else 6.dp
        val top = GlanceModifier.fillMaxWidth().defaultWeight().padding(horizontal = side, vertical = space)
        if (shape.wide) {
            Row(top, verticalAlignment = Alignment.CenterVertically) {
                Column(GlanceModifier.defaultWeight()) { Headline(state, shape, c) }
                if (button != null && tap != null) {
                    Spacer(GlanceModifier.width(8.dp))
                    Pill(button.label, tap, c.action, c.onAction, shape.buttonDp.dp)
                }
            }
        } else {
            Column(top, verticalAlignment = Alignment.CenterVertically) {
                // In the smallest size the button stands for the headline.
                if (!shape.tiny || button == null) Headline(state, shape, c)
                if (button != null && tap != null) {
                    if (!shape.tiny) Spacer(GlanceModifier.height(4.dp))
                    Pill(button.label, tap, c.action, c.onAction, shape.buttonDp.dp, GlanceModifier.fillMaxWidth())
                }
            }
        }
        val food = state.food ?: return@Column
        val logFood = actionStartActivity(openFood(context))
        val sheet = GlanceModifier.fillMaxWidth().background(c.sheet).padding(horizontal = side, vertical = space)
        if (shape.wide) {
            Row(sheet, verticalAlignment = Alignment.CenterVertically) {
                Column(GlanceModifier.defaultWeight()) {
                    Line(food.left, c.onSheet, 16.sp, FontWeight.Bold)
                    if (shape.protein) Line(food.protein, c.quiet, 12.sp)
                }
                Spacer(GlanceModifier.width(8.dp))
                Pill("Log food", logFood, c.accent, c.onAccent, shape.buttonDp.dp)
            }
        } else {
            Column(sheet) {
                Line(food.left, c.onSheet, if (shape.tiny) 11.sp else 13.sp, FontWeight.Bold, lines = 2)
                if (shape.protein) Line(food.protein, c.quiet, 12.sp, lines = 2)
                if (!shape.tiny) Spacer(GlanceModifier.height(2.dp))
                Pill("Log food", logFood, c.accent, c.onAccent, shape.buttonDp.dp, GlanceModifier.fillMaxWidth())
            }
        }
    }
}

@Composable
private fun Headline(state: WidgetState, shape: WidgetShape, c: WidgetColors) {
    Line(state.title, c.onField, shape.titleSp.sp, FontWeight.Bold, lines = shape.titleLines)
    // Without a button there is room for the second line even in a small widget.
    if (state.detail != null && (shape.detail || (state.button == null && !shape.tiny))) {
        Line(state.detail, c.onField, 12.sp, lines = if (shape.wide) 1 else 2)
    }
}

/** "Log food", 2 x 1: the calories left and one button. */
@Composable
fun FoodWidgetContent(state: WidgetState) {
    val context = LocalContext.current
    val tall = LocalSize.current.height >= 70.dp
    val c = colors(state)
    val food = state.food
    val root = GlanceModifier.fillMaxSize().appWidgetBackground().background(c.sheet).cornerRadius(24.dp)
        .padding(horizontal = 10.dp, vertical = 4.dp)
        .clickable(actionStartActivity(openApp(context)))
    // No food to show: the first run, or a lock screen.
    if (food == null) {
        Box(root, contentAlignment = Alignment.Center) { Line(state.title, c.onSheet, 14.sp, FontWeight.Bold) }
        return
    }
    val logFood = actionStartActivity(openFood(context))
    if (tall) {
        Column(root, verticalAlignment = Alignment.CenterVertically, horizontalAlignment = Alignment.CenterHorizontally) {
            Line(food.left, c.onSheet, 13.sp, FontWeight.Bold, lines = 2, align = TextAlign.Center)
            Spacer(GlanceModifier.height(4.dp))
            Pill("Log food", logFood, c.accent, c.onAccent, 32.dp, GlanceModifier.fillMaxWidth())
        }
    } else {
        Row(root, verticalAlignment = Alignment.CenterVertically) {
            Column(GlanceModifier.defaultWeight()) { Line(food.left, c.onSheet, 12.sp, FontWeight.Bold, lines = 2) }
            Spacer(GlanceModifier.width(4.dp))
            Pill("Log food", logFood, c.accent, c.onAccent, 28.dp)
        }
    }
}

@Composable
private fun Line(
    text: String,
    color: ColorProvider,
    size: TextUnit,
    weight: FontWeight = FontWeight.Normal,
    lines: Int = 1,
    align: TextAlign = TextAlign.Start,
) = Text(text, style = TextStyle(color = color, fontSize = size, fontWeight = weight, textAlign = align), maxLines = lines)

@Composable
private fun Pill(
    label: String,
    onTap: Action,
    fill: ColorProvider,
    ink: ColorProvider,
    height: Dp,
    modifier: GlanceModifier = GlanceModifier,
) = Box(
    modifier.height(height).background(fill).cornerRadius(height / 2).clickable(onTap).padding(horizontal = 12.dp),
    contentAlignment = Alignment.Center,
) {
    Line(label, ink, 13.sp, FontWeight.Bold)
}
