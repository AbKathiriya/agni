package com.akash.agni.ui.coach

// Only the old Today screen uses this. Delete the file with it.

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.DirectionsWalk
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.Restaurant
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.akash.agni.domain.Tip
import com.akash.agni.domain.TipKind
import com.akash.agni.ui.components.AgniCard
import com.akash.agni.ui.components.Muted

fun TipKind.icon(): ImageVector = when (this) {
    TipKind.FOOD -> Icons.Rounded.Restaurant
    TipKind.ACTIVITY -> Icons.Rounded.DirectionsWalk
    TipKind.HABIT -> Icons.Rounded.Bedtime
    TipKind.WIN -> Icons.Rounded.EmojiEvents
}

@Composable
fun TipRow(tip: Tip) {
    val tint = when (tip.kind) {
        TipKind.WIN -> com.akash.agni.ui.theme.Agni.colors.success
        TipKind.ACTIVITY -> com.akash.agni.ui.theme.Agni.colors.steps
        TipKind.HABIT -> com.akash.agni.ui.theme.Agni.colors.protein
        TipKind.FOOD -> MaterialTheme.colorScheme.primary
    }
    Row(verticalAlignment = Alignment.Top) {
        com.akash.agni.ui.components.IconBadge(tip.kind.icon(), tint, Modifier.padding(end = 12.dp), size = 34.dp)
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(tip.title, style = MaterialTheme.typography.titleSmall)
            Muted(tip.detail, style = MaterialTheme.typography.bodyMedium)
        }
    }
}

/** Compact version for the Today screen: the top few suggestions and a link to all of them. */
@Composable
fun CoachCard(tips: List<Tip>, onSeeAll: () -> Unit) {
    val top = tips.filter { it.kind != TipKind.WIN }.take(2).ifEmpty { tips.take(1) }
    if (top.isEmpty()) return
    AgniCard(padding = 20.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            com.akash.agni.ui.components.IconBadge(Icons.Rounded.Lightbulb, com.akash.agni.ui.theme.Agni.colors.gold, size = 30.dp)
            com.akash.agni.ui.components.SectionLabel("Coach", Modifier.weight(1f).padding(start = 10.dp))
            if (tips.size > top.size) TextButton(onClick = onSeeAll) { Text("See all ${tips.size}") }
        }
        top.forEach { TipRow(it) }
    }
}
