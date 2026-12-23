package com.akash.agni.wear.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.rotary.onRotaryScrollEvent
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.foundation.lazy.TransformingLazyColumn
import androidx.wear.compose.foundation.lazy.TransformingLazyColumnScope
import androidx.wear.compose.foundation.lazy.rememberTransformingLazyColumnState
import androidx.wear.compose.material3.Button
import androidx.wear.compose.material3.ButtonDefaults
import androidx.wear.compose.material3.EdgeButton
import androidx.wear.compose.material3.EdgeButtonSize
import androidx.wear.compose.material3.ScreenScaffold
import androidx.wear.compose.material3.Text
import kotlinx.coroutines.launch

/** Bezel pixels for one step, in dp: well below one click of the Galaxy bezel. */
private val RotaryStepDp = 24.dp

/**
 * One whole screen ([hero]) with less used actions below it ([more], reached by swiping up).
 * With [onStep] the bezel or crown changes a value while the hero is in view; else it scrolls.
 */
@Composable
fun HeroPage(
    modifier: Modifier = Modifier,
    onStep: ((Int) -> Unit)? = null,
    indicator: Boolean = true,
    more: @Composable ColumnScope.() -> Unit = {},
    hero: @Composable BoxScope.(Dp) -> Unit,
) {
    val scroll: ScrollState = rememberScrollState()
    val scope = rememberCoroutineScope()
    val focus = remember { FocusRequester() }
    val haptic = LocalHapticFeedback.current
    val threshold = with(LocalDensity.current) { RotaryStepDp.toPx() }
    val steps = remember(threshold) { RotarySteps(threshold) }
    val page: @Composable BoxScope.(PaddingValues) -> Unit = { _ ->
        BoxWithConstraints(modifier.fillMaxSize().onGloballyPositioned {
            android.util.Log.i("AGNIDBG", "page size=${it.size} at=${it.boundsInWindow()} step=${onStep != null} ind=$indicator")
        }) {
            val screen = maxHeight
            // In here: the column exists only once this is composed.
            LaunchedEffect(Unit) { focus.requestFocus() }
            Column(
                Modifier
                    .fillMaxSize()
                    .onRotaryScrollEvent { event ->
                        if (onStep != null && scroll.value == 0) {
                            val step = steps.add(event.verticalScrollPixels)
                            if (step != 0) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onStep(step)
                            }
                        } else {
                            scope.launch { scroll.scrollBy(event.verticalScrollPixels) }
                        }
                        true
                    }
                    .focusRequester(focus)
                    .focusable()
                    .verticalScroll(scroll),
            ) {
                Box(Modifier.fillMaxWidth().height(screen)) { hero(screen) }
                Column(
                    Modifier.fillMaxWidth().padding(horizontal = 18.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) { more() }
                Box(Modifier.height(48.dp))
            }
        }
    }
    // The ring screens have no scroll bar: it would lie on the ring.
    if (indicator) ScreenScaffold(scrollState = scroll, content = page)
    else ScreenScaffold(scrollState = scroll, scrollIndicator = {}, content = page)
}

/**
 * [text] as large as [style] says, or smaller so that it fits the space, but never below [minSize].
 * Words are not broken in two.
 */
@Composable
fun FitText(
    text: String,
    style: TextStyle,
    modifier: Modifier = Modifier,
    color: Color = Color.White,
    minSize: TextUnit = 14.sp,
    maxLines: Int = 1,
) {
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    BoxWithConstraints(modifier, contentAlignment = Alignment.Center) {
        val width = constraints.maxWidth
        val height = constraints.maxHeight
        val size = remember(text, style, width, height, maxLines, density) {
            var size = style.fontSize.value
            while (size > minSize.value) {
                val sized = style.copy(fontSize = size.sp)
                val all = measurer.measure(
                    text, sized, softWrap = maxLines > 1, maxLines = maxLines,
                    constraints = Constraints(maxWidth = width),
                )
                val wordsFit = text.split(' ').all { measurer.measure(it, sized, softWrap = false).size.width <= width }
                if (wordsFit && !all.hasVisualOverflow && all.size.height <= height) break
                size -= 1f
            }
            size.coerceAtLeast(minSize.value).sp
        }
        BasicText(
            text,
            style = style.copy(fontSize = size, color = color),
            softWrap = maxLines > 1,
            maxLines = maxLines,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** A button with its label centred, at least 48 dp high. */
@Composable
fun PillButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    container: Color = WatchColors.NightCard,
    content: Color = WatchColors.White,
) {
    Button(
        onClick = onClick,
        modifier = modifier.heightIn(min = 48.dp),
        colors = ButtonDefaults.buttonColors(containerColor = container, contentColor = content),
        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 4.dp),
    ) {
        Text(
            label,
            modifier = Modifier.fillMaxWidth(),
            style = WatchType.text(16.sp, 700),
            color = content,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** The main action of a screen, hugging the bottom edge. */
@Composable
fun BoxScope.MainButton(label: String, container: Color, content: Color, onClick: () -> Unit) {
    EdgeButton(
        onClick = onClick,
        modifier = Modifier.align(Alignment.BottomCenter),
        buttonSize = EdgeButtonSize.Small,
        colors = ButtonDefaults.buttonColors(containerColor = container, contentColor = content),
    ) {
        // A small watch with large text has no room for the label at full size.
        val tight = LocalConfiguration.current.screenWidthDp < 210 && LocalDensity.current.fontScale > 1.1f
        Text(label, style = WatchType.text(if (tight) 15.sp else 18.sp, 700), color = content, maxLines = 1)
    }
}

/** The outline heart of the design. */
@Composable
fun Heart(color: Color, size: Dp = 16.dp) {
    val path = remember {
        PathParser().parsePathString(
            "M12 19.5S4.5 15 4.5 9.8A3.9 3.9 0 0 1 12 8a3.9 3.9 0 0 1 7.5 1.8c0 5.2-7.5 9.7-7.5 9.7z"
        ).toPath()
    }
    Canvas(Modifier.size(size)) {
        scale(this.size.width / 24f, androidx.compose.ui.geometry.Offset.Zero) {
            drawPath(path, color, style = Stroke(2.4f))
        }
    }
}

/** A title with a list below it, for questions, choices and the summary. */
@Composable
fun ListPage(title: String, titleColor: Color = WatchColors.White, content: TransformingLazyColumnScope.() -> Unit) {
    val state = rememberTransformingLazyColumnState()
    ScreenScaffold(scrollState = state) { padding ->
        TransformingLazyColumn(
            state = state,
            contentPadding = padding,
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            item {
                Text(
                    title,
                    modifier = Modifier.fillMaxWidth().padding(start = 18.dp, end = 18.dp, top = 8.dp),
                    style = WatchType.text(18.sp, 700),
                    color = titleColor,
                )
            }
            content()
        }
    }
}

/** A question or message with its answers below. */
@Composable
fun AskScreen(text: String, choices: TransformingLazyColumnScope.() -> Unit) = ListPage(text, content = choices)

fun TransformingLazyColumnScope.Choice(label: String, primary: Boolean = false, secondary: String? = null, onClick: () -> Unit) {
    item {
        Button(
            onClick = onClick,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp),
            colors = if (primary) {
                ButtonDefaults.buttonColors(
                    containerColor = WatchColors.Genda, contentColor = WatchColors.Ink,
                    secondaryContentColor = WatchColors.Ink,
                )
            } else {
                ButtonDefaults.buttonColors(
                    containerColor = WatchColors.NightCard, contentColor = WatchColors.White,
                    secondaryContentColor = WatchColors.Lilac,
                )
            },
            secondaryLabel = secondary?.let {
                { Text(it, style = WatchType.text(14.sp, 500), maxLines = 2, overflow = TextOverflow.Ellipsis) }
            },
            label = { Text(label, style = WatchType.text(16.sp, 700), maxLines = 2, overflow = TextOverflow.Ellipsis) },
        )
    }
}
