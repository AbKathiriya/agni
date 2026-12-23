package com.akash.agni.ui

import android.app.Application
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.akash.agni.backup.AutoBackupState
import com.akash.agni.data.DayKind
import com.akash.agni.data.Settings
import com.akash.agni.data.WeightUnit
import com.akash.agni.health.RationaleContent
import com.akash.agni.ui.form.CameraCheckSettingContent
import com.akash.agni.ui.poster.LocalReducedMotion
import com.akash.agni.ui.poster.PosterTheme
import com.akash.agni.ui.settings.BackupContent
import com.akash.agni.ui.settings.BackupActions
import com.akash.agni.ui.settings.BackupUi
import com.akash.agni.ui.settings.HealthState
import com.akash.agni.ui.settings.RestoreDialog
import com.akash.agni.ui.settings.SettingsContent
import com.akash.agni.ui.settings.healthRow
import com.akash.agni.ui.settings.settingsUi
import com.akash.agni.update.InstalledApp
import com.akash.agni.update.Release
import com.akash.agni.update.UpdateContent
import com.akash.agni.update.UpdateState
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDate

/** The whole Settings page on a tall screen, then what a phone shows of it, and the Material pieces. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w390dp-h844dp-xhdpi", application = Application::class)
class SettingsScreenshotTest {

    @get:Rule
    val compose = createComposeRule()

    private fun show(dark: Boolean = false, fontScale: Float = 1f, content: @Composable () -> Unit) {
        compose.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(
                LocalReducedMotion provides true,
                LocalDensity provides Density(density.density, fontScale),
            ) {
                PosterTheme(DayKind.REST, dark, content)
            }
        }
    }

    private fun shoot(name: String) = compose.onRoot().captureRoboImage("src/test/screenshots/$name.png")

    @Composable
    private fun Page() {
        val settings = Settings(startDay = 0, weightUnit = WeightUnit.LB, treatName = "Saturday thali at home with everyone")
        SettingsContent(
            settingsUi(settings, 78.0), healthRow(HealthState.AVAILABLE, 7, 10),
            onBack = {}, onChange = {}, onHealth = {},
            camera = { CameraCheckSettingContent(on = false, summary = emptyList(), onChange = {}) },
            data = {
                BackupContent(
                    BackupUi(
                        lastExport = "20 December", canUndo = true,
                        weekly = AutoBackupState(on = true, folder = "x", folderName = "Documents/Agni", error = "the folder is gone."),
                    ),
                    BackupActions(),
                )
            },
            updates = {
                UpdateContent(
                    UpdateState.Available(Release(31, "", 17_200_000, null, null)),
                    InstalledApp("0.1.30", 30, null, true), manual = true, onCheck = {}, onDownload = {}, onInstall = {},
                )
            },
        )
    }

    @Test
    @Config(qualifiers = "w390dp-h3300dp-xhdpi")
    fun wholePageLight() {
        show { Page() }
        shoot("settings_full_light")
    }

    @Test
    @Config(qualifiers = "w390dp-h3300dp-xhdpi")
    fun wholePageDark() {
        show(dark = true) { Page() }
        shoot("settings_full_dark")
    }

    @Test
    fun phoneLight() {
        show { Page() }
        shoot("settings_phone")
    }

    @Test
    @Config(qualifiers = "w360dp-h4500dp-xhdpi")
    fun wholePageLargeFont() {
        show(fontScale = 1.5f) { Page() }
        shoot("settings_360_font150")
    }

    @Test
    fun focusedField() {
        show { Page() }
        compose.onNode(hasSetTextAction() and hasText("Protein a day")).performScrollTo().performClick()
        compose.waitForIdle()
        // The cursor handle is a window of its own; the page is the first one.
        compose.onAllNodes(isRoot())[0].captureRoboImage("src/test/screenshots/settings_focused.png")
    }

    @Test
    fun rationaleLight() {
        show { RationaleContent(onClose = {}) }
        shoot("rationale_light")
    }

    @Test
    @Config(qualifiers = "w390dp-h1500dp-xhdpi")
    fun rationaleDark() {
        show(dark = true) { RationaleContent(onClose = {}) }
        shoot("rationale_dark")
    }

    @Test
    fun dialog() {
        show {
            RestoreDialog("Restore?", "Export of 20 December: 214 food entries, 31 workouts, 9 weigh-ins. This replaces everything in the app now.", {}, {})
        }
        compose.onNode(isDialog()).captureRoboImage("src/test/screenshots/material_dialog.png")
    }

    @OptIn(ExperimentalMaterial3Api::class)
    @Test
    fun datePicker() {
        show {
            val day = LocalDate.of(2026, 12, 23).toEpochDay() * 86_400_000
            DatePickerDialog(onDismissRequest = {}, confirmButton = { TextButton(onClick = {}) { Text("OK") } }) {
                DatePicker(rememberDatePickerState(initialSelectedDateMillis = day, initialDisplayedMonthMillis = day))
            }
        }
        compose.onNode(isDialog()).captureRoboImage("src/test/screenshots/material_date_picker.png")
    }

    @Test
    fun snackbarAndUpdateStates() {
        show {
            val app = InstalledApp("0.1.30", 30, null, false)
            val release = Release(31, "", 17_200_000, null, null)
            Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                // Coloured as SnackbarHost does it for an action label.
                Snackbar(
                    action = {
                        TextButton(onClick = {}, colors = ButtonDefaults.textButtonColors(contentColor = SnackbarDefaults.actionColor)) {
                            Text("Undo")
                        }
                    },
                ) { Text("Rotli added") }
                UpdateContent(UpdateState.Downloading(release, .4f), app, false, {}, {}, {})
                UpdateContent(UpdateState.Ready(release, java.io.File("x"), false), app, false, {}, {}, {})
                UpdateContent(UpdateState.Idle, app, true, {}, {}, {})
                // Quiet on Today: this one draws nothing.
                UpdateContent(UpdateState.Idle, app, false, {}, {}, {})
            }
        }
        shoot("material_snackbar_updates")
    }
}
