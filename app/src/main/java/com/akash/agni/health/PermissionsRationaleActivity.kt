package com.akash.agni.health

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.akash.agni.container
import com.akash.agni.data.DayKind
import com.akash.agni.data.ThemeMode
import com.akash.agni.ui.poster.PillButton
import com.akash.agni.ui.poster.PosterPage
import com.akash.agni.ui.poster.PosterTheme
import com.akash.agni.ui.poster.PosterTitle
import com.akash.agni.ui.poster.PosterType
import com.akash.agni.ui.poster.SheetCard
import com.akash.agni.ui.poster.SheetHeading

/** Shown by Health Connect when you tap "privacy policy" for this app. Required by Health Connect. */
class PermissionsRationaleActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val settings = container.settings.settings
        setContent {
            val stored by settings.collectAsStateWithLifecycle(initialValue = null)
            val dark = when (stored?.themeMode) {
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
                else -> isSystemInDarkTheme()
            }
            PosterTheme(DayKind.REST, dark) { RationaleContent(onClose = ::finish) }
        }
    }
}

@Composable
fun RationaleContent(onClose: () -> Unit, modifier: Modifier = Modifier) {
    PosterPage(
        modifier = modifier.background(PosterTheme.colors.sheet).statusBarsPadding(),
        header = {
            PosterTitle("Your health\ndata.", Modifier.padding(start = 20.dp, end = 20.dp, top = 24.dp), size = 58.sp)
        },
    ) {
        Text("Agni is a personal app with no account and no server. It asks Health Connect for this:", style = PosterType.row)
        for (use in HEALTH_DATA_USES) {
            SheetCard(Modifier.fillMaxWidth()) {
                Text(use.title, style = PosterType.strong)
                Text(use.why, color = PosterTheme.colors.onSheetVariant, style = PosterType.detail)
            }
        }
        SheetHeading("When data leaves this phone")
        for (line in LEAVES_THE_PHONE) Text(line, style = PosterType.detail)
        SheetHeading("Other use of the internet")
        for (line in OTHER_NETWORK_USE) Text(line, style = PosterType.detail)
        PillButton("Close", onClose, Modifier.fillMaxWidth().padding(vertical = 12.dp))
    }
}
