package com.akash.agni.ui.poster

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layoutId
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.akash.agni.data.DayKind
import com.akash.agni.figure.FigureColors
import com.akash.agni.figure.Motion
import com.akash.agni.figure.Pose
import com.akash.agni.figure.Prop
import com.akash.agni.figure.ViewBox

/**
 * The large athlete of a poster. It stands on the floor line. [originX] is where the point between the feet
 * goes, as a fraction of the width, and [dpPerUnit] the size on a 390 dp wide screen; the athlete gets smaller
 * when the title would cover it. Give [motion] to move it (with [animate]) or to scrub it (with [t]).
 *
 * `HeroFigure.forDay(DayKind.LEGS, dark = false, description = "A man doing a goblet squat")`
 */
@Immutable
class HeroFigure(
    val pose: Pose = PosterPoses.stand,
    val contentDescription: String?,
    val colors: FigureColors = FigureColors.Default,
    val still: List<Prop> = emptyList(),
    val originX: Float = .69f,
    val dpPerUnit: Float = 3.95f,
    val motion: Motion? = null,
    val animate: Boolean = false,
    val t: (() -> Float)? = null,
    val mirror: Boolean = false,
) {
    companion object {
        /** The picture of a kind of day as the design has it. */
        fun forDay(kind: DayKind, dark: Boolean, description: String?): HeroFigure {
            val base = figureColorsFor(kind, dark)
            // The box takes the day's color at night; on the peacock field that would vanish, so it stays dark.
            val colors = if (kind == DayKind.FULL && dark) base.copy(box = 0xFF2BA3A0.toInt()) else base
            val (x, scale) = when (kind) {
                DayKind.LEGS -> .687f to 3.95f
                DayKind.UPPER -> .64f to 3.35f
                DayKind.FULL -> .67f to 3.1f
                DayKind.WALK -> .67f to 3.55f
                DayKind.REST -> .49f to 3.75f
            }
            return HeroFigure(PosterPoses.of(kind), description, colors, PosterPoses.propsOf(kind), x, scale)
        }
    }
}

/**
 * The frame of every screen: a color field with [title], [text] and the athlete, a floor band with [actions],
 * a white [sheet] with round corners, and the [bottomBar]. It keeps clear of the system bars, and the content
 * above the bottom bar scrolls when it does not fit (large fonts, small phones).
 *
 * - [topBar] is usually a [PosterTopBar]; [title] a [PosterTitle]; [text] a [PosterBody].
 * - [sheetFills] false: the sheet is as tall as its content and the field takes the rest (Today).
 *   True: the sheet takes the rest of the screen (Adjust, Learn, Done); push buttons down with
 *   `Spacer(Modifier.weight(1f))`. Only give weight to spacers there.
 * - [below] comes after the sheet, on the same color, and starts under the first screen: the field keeps the size
 *   it would have without it, so you only see it when you scroll.
 * - [fieldHeight] fixes the field's height (from the top of the screen) when the sheet fills.
 * - [overlay] draws above everything (confetti).
 */
@Composable
fun PosterScaffold(
    modifier: Modifier = Modifier,
    topBar: @Composable () -> Unit = {},
    title: @Composable () -> Unit = {},
    text: @Composable () -> Unit = {},
    hero: HeroFigure? = null,
    actions: (@Composable ColumnScope.() -> Unit)? = null,
    titleTop: Dp = 2.dp,
    floorGap: Dp = 30.dp,
    actionsBottom: Dp = 20.dp,
    sheet: (@Composable ColumnScope.() -> Unit)? = null,
    sheetPadding: PaddingValues = PaddingValues(20.dp),
    sheetArrangement: Arrangement.Vertical = Arrangement.spacedBy(12.dp),
    sheetFills: Boolean = false,
    fieldHeight: Dp? = null,
    bottomBar: (@Composable () -> Unit)? = null,
    overlay: @Composable BoxScope.() -> Unit = {},
    /** Height kept free under [text] for a wide (lying) athlete, which stands below all text. */
    heroRoom: Dp = 0.dp,
    below: (@Composable ColumnScope.() -> Unit)? = null,
) {
    val c = PosterTheme.colors
    val hasFloor = hero != null || actions != null
    val behind = if (hasFloor) c.field.floor else c.field.field
    Box(modifier.fillMaxSize().background(behind)) {
        Column(Modifier.fillMaxSize().imePadding()) {
            BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
                val viewport = constraints.maxHeight
                val floorTop = remember { mutableIntStateOf(0) }
                val titleBottom = remember { mutableIntStateOf(0) }
                val textBottom = remember { mutableIntStateOf(0) }
                // Unknown (a title that is not a PosterTitle) counts as the full width.
                val titleEnd = remember { mutableFloatStateOf(Float.MAX_VALUE) }
                val onTitleEnd = remember { { x: Float -> titleEnd.floatValue = x } }
                val last = if (bottomBar == null) Modifier.navigationBarsPadding() else Modifier
                Layout(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .drawBehind {
                            if (hasFloor) drawRect(c.field.field, size = Size(size.width, floorTop.intValue.toFloat()))
                        },
                    content = {
                        Box(Modifier.layoutId(HERO)) {
                            if (hero != null) {
                                Hero(
                                    hero, { floorTop.intValue }, { titleBottom.intValue }, { textBottom.intValue },
                                    { titleEnd.floatValue },
                                )
                            }
                        }
                        CompositionLocalProvider(LocalContentColor provides c.field.on) {
                            Box(Modifier.layoutId(BAR).statusBarsPadding()) { topBar() }
                            Box(Modifier.layoutId(TITLE).padding(horizontal = 20.dp)) {
                                CompositionLocalProvider(LocalTitleEnd provides onTitleEnd, content = title)
                            }
                            Box(Modifier.layoutId(TEXT).padding(start = 20.dp, end = 20.dp, top = 12.dp)) { text() }
                        }
                        CompositionLocalProvider(LocalContentColor provides c.field.onFloor) {
                            Column(Modifier.layoutId(ACTIONS)) {
                                if (actions != null) {
                                    Column(
                                        (if (sheet == null) last else Modifier)
                                            .padding(start = 20.dp, end = 20.dp, bottom = actionsBottom),
                                        verticalArrangement = Arrangement.spacedBy(12.dp),
                                        content = actions,
                                    )
                                }
                            }
                        }
                        if (sheet != null) {
                            CompositionLocalProvider(LocalContentColor provides c.onSheet) {
                                Column(
                                    Modifier
                                        .layoutId(SHEET)
                                        .fillMaxWidth()
                                        .background(c.sheet, RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
                                        .then(last)
                                        .padding(sheetPadding),
                                    verticalArrangement = sheetArrangement,
                                    content = sheet,
                                )
                            }
                        }
                        if (below != null) {
                            CompositionLocalProvider(LocalContentColor provides c.onSheet) {
                                Column(Modifier.layoutId(BELOW).fillMaxWidth().background(c.sheet), content = below)
                            }
                        }
                    },
                ) { measurables, constraints ->
                    val width = constraints.maxWidth
                    val loose = Constraints(minWidth = width, maxWidth = width)
                    fun one(id: String) = measurables.first { it.layoutId == id }
                    val bar = one(BAR).measure(loose)
                    val head = one(TITLE).measure(loose)
                    // Negative titleTop pulls a title up beside a lone close button.
                    val headY = bar.height + titleTop.roundToPx()
                    val headBottom = headY + head.height
                    val body = one(TEXT).measure(Constraints(maxWidth = width))
                    val act = one(ACTIONS).measure(loose)
                    // The floor band reaches floorGap above the buttons; without buttons it is a thin strip.
                    val band = when {
                        !hasFloor -> 0
                        actions != null -> act.height + floorGap.roundToPx()
                        else -> 32.dp.roundToPx()
                    }
                    val need = headBottom + body.height + heroRoom.roundToPx() + band + if (hasFloor) 8.dp.roundToPx() else 0
                    val field: Int
                    val sheetPlaced = if (sheet == null) {
                        field = maxOf(viewport, need)
                        null
                    } else if (!sheetFills) {
                        val s = one(SHEET).measure(loose)
                        field = maxOf(viewport - s.height, need)
                        s
                    } else {
                        field = maxOf(fieldHeight?.roundToPx() ?: need, need)
                        val rest = (viewport - field).coerceAtLeast(0)
                        one(SHEET).measure(Constraints(minWidth = width, maxWidth = width, minHeight = rest))
                    }
                    val after = if (below == null) null else one(BELOW).measure(loose)
                    floorTop.intValue = field - band
                    titleBottom.intValue = headBottom
                    textBottom.intValue = headBottom + body.height
                    val figure = one(HERO).measure(Constraints.fixed(width, field))
                    val first = field + (sheetPlaced?.height ?: 0)
                    layout(width, maxOf(first + (after?.height ?: 0), viewport)) {
                        figure.place(0, 0)
                        bar.place(0, 0)
                        head.place(0, headY)
                        body.place(0, headBottom)
                        act.place(0, field - act.height)
                        sheetPlaced?.place(0, field)
                        after?.place(0, first)
                    }
                }
            }
            bottomBar?.invoke()
        }
        overlay()
    }
}

private const val HERO = "hero"
private const val BAR = "bar"
private const val TITLE = "title"
private const val TEXT = "text"
private const val ACTIONS = "actions"
private const val SHEET = "sheet"
private const val BELOW = "below"

/** The athlete across the whole field; where it stands comes from the layout, read while drawing. */
@Composable
private fun Hero(
    hero: HeroFigure,
    floorTop: () -> Int,
    titleBottom: () -> Int,
    textBottom: () -> Int,
    titleEnd: () -> Float,
) {
    val painter = remember(hero.motion) { FigurePainter() }
    val playing = rememberMotionTime(hero.motion, hero.animate && hero.t == null)
    val bounds = remember(hero.motion, hero.pose, hero.still) {
        val motion = hero.motion
        if (motion == null) figureBounds(listOf(hero.pose), hero.still)
        else figureBounds(listOf(motion.pose(0f), motion.pose(.5f), motion.pose(1f)), motion.props)
    }
    // Where the head and shoulders begin, to see whether they pass the end of the title.
    val headLeft = remember(bounds, hero.mirror) {
        val pose = hero.motion?.pose?.invoke(1f) ?: hero.pose
        upperEdge(pose, bounds.top + 30f, hero.mirror)
    }
    val density = LocalDensity.current
    val description = hero.contentDescription
    Canvas(
        Modifier.fillMaxSize().then(
            if (description == null) Modifier else Modifier.semantics {
                contentDescription = description
                role = Role.Image
            },
        ),
    ) {
        val motion = hero.motion
        val pose = motion?.pose?.invoke((hero.t?.invoke() ?: playing.floatValue).coerceIn(0f, 1f)) ?: hero.pose
        val still = motion?.props ?: hero.still
        val feet = floorTop() + with(density) { 8.dp.toPx() }
        val box = if (hero.mirror) ViewBox(-bounds.left - bounds.width, bounds.top, bounds.width, bounds.height) else bounds
        // A wide pose (sitting, lying) goes below all text. A tall one stands beside it, and its head may rise
        // past the end of a short last line of the title, never into it.
        val wide = box.width > box.height * 1.1f
        val screens = (size.width / with(density) { 390.dp.toPx() }).coerceAtMost(1.15f)
        var k = with(density) { hero.dpPerUnit.dp.toPx() } * screens
        val headAt = size.width * hero.originX + headLeft * k
        val clear = with(density) { 20.dp.toPx() + 4.dp.toPx() } + titleEnd() < headAt
        val roof = when {
            wide -> textBottom().toFloat()
            clear -> titleBottom() - with(density) { 64.dp.toPx() }
            else -> titleBottom() + with(density) { 4.dp.toPx() }
        }
        k = minOf(k, (feet - roof).coerceAtLeast(1f) / -box.top, size.width / box.width)
        val rightmost = size.width - (box.left + box.width) * k
        val origin = maxOf(-box.left * k, minOf(size.width * hero.originX, rightmost))
        with(painter) { paint(pose, still, hero.colors, origin, feet, k, hero.mirror) }
    }
}

/**
 * The row at the top of a poster: a day name or back button on the left, one action on the right.
 *
 * `PosterTopBar(label = "Monday") { RoundIconButton(PosterIcons.Gear, "Settings", onSettings) }`
 */
@Composable
fun PosterTopBar(
    modifier: Modifier = Modifier,
    label: String? = null,
    leading: (@Composable () -> Unit)? = null,
    center: (@Composable () -> Unit)? = null,
    trailing: @Composable RowScope.() -> Unit = {},
) {
    Box(
        modifier
            .fillMaxWidth()
            .padding(top = 12.dp, start = if (leading == null) 20.dp else 8.dp, end = 8.dp)
            .heightIn(min = 48.dp),
    ) {
        Row(Modifier.fillMaxWidth().align(Alignment.Center), verticalAlignment = Alignment.CenterVertically) {
            leading?.invoke()
            if (label != null) Text(label, style = PosterType.day)
            Spacer(Modifier.weight(1f))
            trailing()
        }
        if (center != null) Box(Modifier.align(Alignment.Center)) { center() }
    }
}

/**
 * The text under a title. [widthFraction] keeps it left of the athlete (176 of 390 dp in the design).
 *
 * `PosterBody("They last worked on Friday. You slept 7 hours.")`
 */
@Composable
fun PosterBody(
    text: String,
    modifier: Modifier = Modifier,
    widthFraction: Float = .5f,
    color: Color = LocalContentColor.current,
    weight: Int = 550,
    size: TextUnit = 18.sp,
) {
    Text(text, modifier.fillMaxWidth(widthFraction), color = color, style = PosterType.text(size, weight, 1.25f))
}

/**
 * A plain page in the sheet color for Week and You: [header], then [content] that scrolls, then the [bottomBar].
 * The header has no padding of its own.
 *
 * `PosterPage(header = { PosterTitle("Your week", size = 58.sp) }, bottomBar = { PosterNavBar(PosterTab.WEEK, go) }) { ... }`
 */
@Composable
fun PosterPage(
    modifier: Modifier = Modifier,
    header: @Composable ColumnScope.() -> Unit = {},
    bottomBar: (@Composable () -> Unit)? = null,
    contentPadding: PaddingValues = PaddingValues(horizontal = 20.dp),
    contentArrangement: Arrangement.Vertical = Arrangement.spacedBy(14.dp),
    content: @Composable ColumnScope.() -> Unit,
) {
    val c = PosterTheme.colors
    Column(modifier.fillMaxSize().background(c.sheet).imePadding()) {
        Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).statusBarsPadding()) {
            header()
            Column(
                Modifier
                    .fillMaxWidth()
                    .then(if (bottomBar == null) Modifier.navigationBarsPadding() else Modifier)
                    .padding(contentPadding),
                verticalArrangement = contentArrangement,
                content = content,
            )
        }
        bottomBar?.invoke()
    }
}
