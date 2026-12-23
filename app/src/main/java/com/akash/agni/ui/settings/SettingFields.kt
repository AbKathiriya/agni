package com.akash.agni.ui.settings

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.akash.agni.ui.poster.PosterTheme
import com.akash.agni.ui.poster.PosterType

/**
 * A text box that saves when the entry is finished (Next or Done on the keyboard, focus lost or the screen
 * left), not on each key press: typing 1800 must not save 1, 18 and 180. [check] returns why a text can't
 * be saved, or null; a refused text stays in the box with the reason under it.
 */
@Composable
private fun CommitField(
    label: String,
    value: String,
    onCommit: (String) -> Unit,
    check: (String) -> String?,
    clean: (String) -> String,
    keyboard: KeyboardType,
    last: Boolean,
    modifier: Modifier = Modifier,
    suffix: String? = null,
    note: String? = null,
) {
    var text by remember(value) { mutableStateOf(value) }
    var edited by remember(value) { mutableStateOf(false) }
    var problem by remember(value) { mutableStateOf<String?>(null) }
    val focus = LocalFocusManager.current
    val saved by rememberUpdatedState(value)
    val commit by rememberUpdatedState<() -> Unit> {
        if (edited) {
            problem = check(text)
            if (problem == null) {
                edited = false
                onCommit(text)
                // What was typed may have been corrected to the value already saved, which changes nothing
                // here by itself: go back to the saved one. A new value replaces it as it arrives.
                text = saved
            }
        }
    }
    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) { commit() }
    DisposableEffect(Unit) { onDispose { commit() } }
    val c = PosterTheme.colors
    val help = problem ?: note
    TextField(
        value = text,
        onValueChange = {
            text = clean(it)
            edited = true
            problem = null
        },
        label = { Text(label) },
        suffix = suffix?.let { { Text(it, style = PosterType.row) } },
        supportingText = help?.let { { Text(it, style = PosterType.text(14.sp, 500, 1.3f)) } },
        isError = problem != null,
        singleLine = true,
        textStyle = PosterType.strong,
        shape = RoundedCornerShape(20.dp),
        colors = TextFieldDefaults.colors(
            focusedContainerColor = c.mist,
            unfocusedContainerColor = c.mist,
            errorContainerColor = c.mist,
            focusedIndicatorColor = Color.Transparent,
            unfocusedIndicatorColor = Color.Transparent,
            errorIndicatorColor = Color.Transparent,
        ),
        keyboardOptions = KeyboardOptions(
            capitalization = if (keyboard == KeyboardType.Text) KeyboardCapitalization.Sentences else KeyboardCapitalization.None,
            keyboardType = keyboard,
            imeAction = if (last) ImeAction.Done else ImeAction.Next,
        ),
        keyboardActions = KeyboardActions(
            onNext = { commit(); focus.moveFocus(FocusDirection.Down) },
            onDone = { commit(); focus.clearFocus() },
        ),
        modifier = modifier.fillMaxWidth().onFocusChanged { if (!it.isFocused) commit() },
    )
}

/** A number of [kind]. With [emptyMeans], an emptied box saves that value; otherwise it shows the old one. */
@Composable
fun SettingNumber(
    label: String,
    value: String,
    kind: NumberKind,
    onNumber: (NumberKind, Double) -> Unit,
    modifier: Modifier = Modifier,
    suffix: String? = null,
    note: String? = null,
    emptyMeans: Double? = null,
    last: Boolean = false,
) {
    // A new round after an empty entry brings the old number back.
    var round by remember { mutableIntStateOf(0) }
    key(kind, round) {
        CommitField(
            label, value,
            onCommit = { text ->
                if (text.isEmpty()) {
                    if (emptyMeans != null) onNumber(kind, emptyMeans) else round++
                } else (kind.check(text) as? NumberCheck.Ok)?.let { onNumber(kind, it.value) }
            },
            check = { text -> if (text.isEmpty()) null else (kind.check(text) as? NumberCheck.Bad)?.reason },
            clean = NumberKind::clean,
            keyboard = if (kind.whole) KeyboardType.Number else KeyboardType.Decimal,
            last = last,
            modifier = modifier,
            suffix = suffix,
            note = note,
        )
    }
}

@Composable
fun SettingText(label: String, value: String, onText: (String) -> Unit, modifier: Modifier = Modifier) {
    CommitField(
        label, value,
        onCommit = { onText(it.trim()) },
        check = { if (it.isBlank()) "Give it a name." else null },
        clean = { it.take(40) },
        keyboard = KeyboardType.Text,
        last = false,
        modifier = modifier,
    )
}
