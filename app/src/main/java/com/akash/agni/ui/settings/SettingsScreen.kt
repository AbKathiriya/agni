package com.akash.agni.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.akash.agni.data.LengthUnit
import com.akash.agni.data.Settings
import com.akash.agni.data.ThemeMode
import com.akash.agni.data.WeightUnit
import com.akash.agni.ui.poster.Choice
import com.akash.agni.ui.poster.ChoiceTiles
import com.akash.agni.ui.poster.PillButton
import com.akash.agni.ui.poster.PillStyle
import com.akash.agni.ui.poster.PosterIcons
import com.akash.agni.ui.poster.PosterPage
import com.akash.agni.ui.poster.PosterTheme
import com.akash.agni.ui.poster.PosterTitle
import com.akash.agni.ui.poster.PosterTopBar
import com.akash.agni.ui.poster.PosterType
import com.akash.agni.ui.poster.RoundIconButton
import com.akash.agni.ui.poster.SegmentedTabs
import com.akash.agni.ui.poster.SheetCard
import com.akash.agni.ui.poster.SheetHeading

/**
 * Settings as one page, ordered by how often you need a thing: the coach, your goals, you, units, the
 * voice, the theme, Health Connect, your data, updates, the watch and the licenses. [coach], [data] and [updates]
 * read their own state, so that the page itself can be drawn without the app.
 */
@Composable
fun SettingsContent(
    ui: SettingsUi,
    health: HealthRow?,
    onBack: () -> Unit,
    onChange: ((Settings) -> Settings) -> Unit,
    onHealth: (HealthAction) -> Unit,
    modifier: Modifier = Modifier,
    voiceOn: Boolean = true,
    onVoice: (Boolean) -> Unit = {},
    coach: @Composable () -> Unit = {},
    camera: @Composable () -> Unit = {},
    data: @Composable () -> Unit = {},
    updates: @Composable () -> Unit = {},
) {
    val s = ui.settings
    val number: (NumberKind, Double) -> Unit = { kind, value -> onChange { applyNumber(it, kind, value) } }
    PosterPage(
        // Padded outside the scroll: the page must not slide under the clock and the battery.
        modifier = modifier.background(PosterTheme.colors.sheet).statusBarsPadding(),
        header = {
            PosterTopBar(leading = { RoundIconButton(PosterIcons.Back, "Back", onBack) })
            PosterTitle("Settings.", Modifier.padding(start = 20.dp, end = 20.dp, bottom = 12.dp), size = 72.sp, maxLines = 1)
        },
    ) {
        coach()

        Section("Goals") {
            SettingNumber(
                "Calories a day", ui.targetText, NumberKind.TARGET_KCAL, number,
                suffix = "kcal", note = ui.targetNote, emptyMeans = 0.0,
            )
            Quiet("Your target now is ${grouped(ui.target)} kcal. You burn about ${grouped(ui.maintenance)} kcal a day.")
            Label("Eat this much less than you burn")
            ChoiceTiles(
                listOf(Choice(300, "300", "kcal"), Choice(500, "500", "kcal"), Choice(750, "750", "kcal")),
                s.deficit, { d -> onChange { it.copy(deficit = d) } },
            )
            Quiet(ui.paceNote)
            SettingNumber("Protein a day", s.proteinTarget.toString(), NumberKind.PROTEIN_G, number, suffix = "g")
            SettingNumber("Step goal", s.stepGoal.toString(), NumberKind.STEPS, number, suffix = "steps")
            SettingText("Weekly treat", s.treatName, { name -> onChange { it.copy(treatName = name) } })
            SettingNumber(
                "Size of the treat", s.treatKcal.toString(), NumberKind.TREAT_KCAL, number,
                suffix = "kcal", note = "The extra calories it needs.",
            )
        }

        Section("About you") {
            SettingNumber(
                "Height", ui.heightText,
                if (s.lengthUnit == LengthUnit.CM) NumberKind.HEIGHT_CM else NumberKind.HEIGHT_IN, number,
                suffix = s.lengthUnit.name.lowercase(), note = ui.heightNote,
            )
            SettingNumber("Age", s.age.toString(), NumberKind.AGE, number, suffix = "years")
            SettingNumber(
                "Starting weight", ui.startWeightText,
                if (s.weightUnit == WeightUnit.KG) NumberKind.WEIGHT_KG else NumberKind.WEIGHT_LB, number,
                suffix = s.weightUnit.label, last = true,
            )
            Label("Sex, for the calorie formula")
            SegmentedTabs(listOf("Male", "Female"), if (s.male) 0 else 1, { i -> onChange { it.copy(male = i == 0) } })
            Label("A normal day")
            ChoiceTiles(
                listOf(Choice(1.2, "Desk", "mostly sitting"), Choice(1.375, "Light", "some walking"), Choice(1.55, "Active", "on your feet")),
                s.activity, { a -> onChange { it.copy(activity = a) } },
            )
        }

        Section("Units") {
            Label("Body and lifting weights")
            SegmentedTabs(
                listOf("Kilograms", "Pounds"), WeightUnit.entries.indexOf(s.weightUnit),
                { i -> onChange { it.copy(weightUnit = WeightUnit.entries[i]) } },
            )
            Label("Height and body measurements")
            val lengths = listOf(LengthUnit.IN, LengthUnit.CM)
            SegmentedTabs(
                listOf("Inches", "Centimeters"), lengths.indexOf(s.lengthUnit),
                { i -> onChange { it.copy(lengthUnit = lengths[i]) } },
            )
            Quiet("Past entries are converted for you.")
        }

        Section("Voice and camera") {
            Row(
                Modifier.fillMaxWidth().toggleable(voiceOn, role = Role.Switch, onValueChange = onVoice).heightIn(min = 56.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text("Coach voice", Modifier.weight(1f), style = PosterType.strong)
                Switch(checked = voiceOn, onCheckedChange = null)
            }
            Quiet("Says the set and one cue in a workout. Your music gets quieter while it speaks.")
            camera()
        }

        Section("Theme") {
            SegmentedTabs(
                listOf("System", "Light", "Dark"), ThemeMode.entries.indexOf(s.themeMode),
                { i -> onChange { it.copy(themeMode = ThemeMode.entries[i]) } },
            )
        }

        if (health != null) {
            Section("Health Connect") {
                SheetCard(Modifier.fillMaxWidth()) {
                    Text(health.title, style = PosterType.strong)
                    Quiet(health.detail)
                }
                health.action?.let { action ->
                    PillButton(
                        action.label, { onHealth(action) }, Modifier.fillMaxWidth(),
                        style = if (action == HealthAction.MANAGE) PillStyle.Mist else PillStyle.Primary,
                    )
                }
            }
        }

        Section("Your data") { data() }
        Section("App updates") { updates() }
        Section("Watch app") { WatchInstall() }
        Section("About") { About() }
    }
}

@Composable
private fun Section(title: String, content: @Composable () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 6.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        SheetHeading(title)
        content()
    }
}

@Composable
internal fun Label(text: String) {
    Text(text, style = PosterType.label)
}

@Composable
internal fun Quiet(text: String, modifier: Modifier = Modifier) {
    Text(text, modifier, color = PosterTheme.colors.onSheetVariant, style = PosterType.detail)
}

private val WATCH_STEPS = listOf(
    "Update this phone app to the newest build first.",
    "On the watch, open Settings, About watch, Software information. Tap Software version 5 times.",
    "In Developer options, turn on ADB debugging and Wireless debugging. Use the same Wi-Fi as your computer.",
    "Tap Pair new device. On the computer, run adb pair with the address shown, type the code, then run adb connect.",
    "Download the agni-wear file of the latest release from github.com/AbKathiriya/agni and run adb install -r with its name.",
    "Open Agni on the phone once, then on the watch.",
)

@Composable
private fun WatchInstall() {
    var open by rememberSaveable { mutableStateOf(false) }
    Quiet("The watch app is installed from a computer, once. Later builds install the same way.")
    if (open) {
        SheetCard(Modifier.fillMaxWidth()) {
            WATCH_STEPS.forEachIndexed { i, step ->
                Text("${i + 1}. $step", Modifier.padding(vertical = 4.dp), style = PosterType.detail)
            }
        }
    }
    PillButton(if (open) "Hide steps" else "Show steps", { open = !open }, style = PillStyle.Mist, height = 48.dp)
}

@Composable
private fun About() {
    val context = LocalContext.current
    var license by remember { mutableStateOf<String?>(null) }
    Quiet("Agni has no account and no server of its own.")
    Quiet("Type: Anek Latin, by the Anek Project Authors, SIL Open Font License 1.1.")
    Quiet("Exercise photos: free-exercise-db by yuhonas, public domain.")
    PillButton(
        "Font license",
        { license = context.assets.open("licenses/AnekLatin-OFL.txt").bufferedReader().use { it.readText() } },
        style = PillStyle.Mist, height = 48.dp,
    )
    license?.let { text ->
        AlertDialog(
            onDismissRequest = { license = null },
            title = { Text("Font license") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    Text(text, style = PosterType.text(14.sp, 450, 1.35f))
                }
            },
            confirmButton = { TextButton(onClick = { license = null }) { Text("Close") } },
        )
    }
}
