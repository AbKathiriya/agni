package com.akash.agni.ui.poster

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp

/** The four tabs of the app. */
enum class PosterTab(val label: String) { TODAY("Today"), WEEK("Week"), FOOD("Food"), YOU("You") }

private fun PosterTab.icon(on: Boolean): ImageVector = when (this) {
    PosterTab.TODAY -> if (on) PosterIcons.TodayOn else PosterIcons.Today
    PosterTab.WEEK -> if (on) PosterIcons.WeekOn else PosterIcons.Week
    PosterTab.FOOD -> if (on) PosterIcons.FoodOn else PosterIcons.Food
    PosterTab.YOU -> if (on) PosterIcons.YouOn else PosterIcons.You
}

/** The bottom navigation; it covers the system navigation area. `PosterNavBar(PosterTab.TODAY, onSelect = go)` */
@Composable
fun PosterNavBar(selected: PosterTab, onSelect: (PosterTab) -> Unit, modifier: Modifier = Modifier) {
    val c = PosterTheme.colors
    Column(modifier.fillMaxWidth().background(c.sheet).navigationBarsPadding()) {
        HorizontalDivider(thickness = 1.dp, color = c.line)
        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Max).selectableGroup()) {
            for (tab in PosterTab.entries) {
                val on = tab == selected
                val color = if (on) c.navSelected else c.navIdle
                Column(
                    Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .heightIn(min = 68.dp)
                        .selectable(on, role = Role.Tab) { onSelect(tab) }
                        .padding(vertical = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically),
                ) {
                    Icon(tab.icon(on), null, Modifier.size(26.dp), tint = color)
                    Text(tab.label, color = color, style = PosterType.text(PosterType.caption.fontSize, if (on) 700 else 500, 1.2f))
                }
            }
        }
    }
}
