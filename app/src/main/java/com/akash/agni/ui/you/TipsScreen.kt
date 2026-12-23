package com.akash.agni.ui.you

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.akash.agni.AppContainer
import com.akash.agni.container
import com.akash.agni.data.DayKind
import com.akash.agni.domain.Tip
import com.akash.agni.domain.TipKind
import com.akash.agni.ui.AppNav
import com.akash.agni.ui.LocalDark
import com.akash.agni.ui.poster.PosterIcons
import com.akash.agni.ui.poster.PosterPage
import com.akash.agni.ui.poster.PosterTheme
import com.akash.agni.ui.poster.PosterTitle
import com.akash.agni.ui.poster.PosterTopBar
import com.akash.agni.ui.poster.PosterType
import com.akash.agni.ui.poster.RoundIconButton
import com.akash.agni.ui.poster.SheetCard
import com.akash.agni.ui.poster.SheetHeading
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class TipsViewModel(private val c: AppContainer) : ViewModel() {
    private val _tips = MutableStateFlow<List<Tip>?>(null)
    val tips = _tips.asStateFlow()

    fun refresh() = viewModelScope.launch {
        val snap = c.engine.snapshot().filterNotNull().first()
        _tips.value = c.coach.tips(snap.settings, snap)
    }
}

/** All the coach's tips. */
@Composable
fun TipsScreen(nav: AppNav) {
    val c = LocalContext.current.container
    val vm: TipsViewModel = viewModel { TipsViewModel(c) }
    val tips by vm.tips.collectAsStateWithLifecycle()
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { vm.refresh() }
    PosterTheme(DayKind.REST, LocalDark.current) { TipsContent(tips, nav::back) }
}

/** [tips] is null while they are worked out. */
@Composable
fun TipsContent(tips: List<Tip>?, onBack: () -> Unit) {
    val c = PosterTheme.colors
    PosterPage(
        header = {
            PosterTopBar(leading = { RoundIconButton(PosterIcons.Back, "Back", onBack) })
            Column(Modifier.padding(start = 20.dp, end = 20.dp, bottom = 16.dp)) {
                PosterTitle("Coach tips", size = 58.sp, maxLines = 1, lineHeight = .9f)
                Text(
                    "From your last 7 days of food, workouts, steps, weight and sleep. General fitness guidance, not medical advice.",
                    Modifier.padding(top = 6.dp), style = PosterType.detail, color = c.onSheetVariant,
                )
            }
        },
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 24.dp),
        contentArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (tips == null) {
            Text("Looking at your week.", style = PosterType.row)
        } else if (tips.isEmpty()) {
            Text("Nothing to change right now. Keep logging and check back in a few days.", style = PosterType.row)
        } else {
            TipKind.entries.forEach { kind ->
                val group = tips.filter { it.kind == kind }
                if (group.isNotEmpty()) {
                    SheetHeading(kind.label, Modifier.padding(top = 8.dp))
                    group.forEach { tip ->
                        SheetCard(Modifier.fillMaxWidth()) {
                            Text(tip.title, style = PosterType.strong)
                            Text(tip.detail, style = PosterType.detail, color = c.onSheetVariant)
                        }
                    }
                }
            }
        }
    }
}
