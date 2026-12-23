package com.akash.agni.ui.week

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.akash.agni.ui.poster.PosterTheme
import com.akash.agni.ui.poster.PosterType

/** A choice in a sheet or dialog: a rounded pill, filled when picked. */
@Composable
fun PickChip(text: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier, padding: Dp = 16.dp) {
    val c = PosterTheme.colors
    Box(
        modifier
            .heightIn(min = 48.dp)
            .widthIn(min = 48.dp)
            .clip(RoundedCornerShape(percent = 50))
            .background(if (selected) c.selected else c.mist)
            .selectable(selected, role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = padding, vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, color = if (selected) c.onSelected else c.onSheet, style = PosterType.text(16.sp, 650, 1.15f), textAlign = TextAlign.Center)
    }
}
