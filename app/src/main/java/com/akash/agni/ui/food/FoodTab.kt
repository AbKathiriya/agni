package com.akash.agni.ui.food

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.speech.RecognizerIntent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.akash.agni.container
import com.akash.agni.data.DayKind
import com.akash.agni.ui.AppNav
import com.akash.agni.ui.LocalDark
import com.akash.agni.ui.poster.PosterNavBar
import com.akash.agni.ui.poster.PosterTab
import com.akash.agni.ui.poster.PosterTheme
import kotlinx.coroutines.Dispatchers

/**
 * The system's own speech screen. It records only while that screen is open and this app gets back text,
 * so the app needs no microphone permission and never listens in the background. The phone's speech
 * service may send the audio over the network (usually Google's servers) when it has no offline model;
 * "prefer offline" asks it not to. English (India) writes Gujarati and Hindi food names in Latin letters,
 * which is what the text reader understands.
 */
private fun speechIntent() = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
    .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
    .putExtra(RecognizerIntent.EXTRA_LANGUAGE, "en-IN")
    .putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
    .putExtra(RecognizerIntent.EXTRA_PROMPT, "What did you eat?")

@Composable
fun FoodTab(nav: AppNav) {
    val container = LocalContext.current.container
    val vm: FoodViewModel = viewModel { FoodViewModel(container) }
    val state by vm.state.collectAsStateWithLifecycle()
    // Immediate, so that fast typing never loses the cursor.
    val text by vm.text.collectAsStateWithLifecycle(context = Dispatchers.Main.immediate)
    val actions = remember(vm) { vm.actions() }
    var panel by remember { mutableStateOf<FoodPanel?>(null) }
    var notice by remember { mutableStateOf<String?>(null) }

    val speech = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val heard = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()
        if (result.resultCode == Activity.RESULT_OK && !heard.isNullOrBlank()) {
            val before = vm.text.value.trim().trimEnd(',')
            vm.setText(if (before.isEmpty()) heard else "$before, $heard")
        }
    }
    val keyboardUp = WindowInsets.ime.getBottom(LocalDensity.current) > 0

    PosterTheme(DayKind.REST, LocalDark.current) {
        FoodContent(
            state, text, actions,
            keyboardUp = keyboardUp,
            panel = panel,
            onPanel = { panel = it },
            onSpeak = {
                notice = null
                try {
                    speech.launch(speechIntent())
                } catch (_: ActivityNotFoundException) {
                    notice = "This phone has no speech input. Type it instead."
                }
            },
            notice = notice,
            bottomBar = { PosterNavBar(PosterTab.FOOD, nav::tab) },
        )
    }
}
