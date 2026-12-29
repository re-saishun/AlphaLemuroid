package id.manabupatch

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp

private val AI_PROVIDERS = listOf("Gemini", "Groq", "Offline (ML Kit)")

/** Hotkey scopes: "umum" applies to every core, per-core overrides it. */
val MANABU_HOTKEY_SCOPES =
    listOf("umum", "gba_ds", "mgba", "melonds", "desmume", "azahar", "ppsspp", "vita3k")

private val HOTKEY_ACTIONS =
    listOf(
        "toggle_second" to "Toggle Second (Learning ⇄ layar kedua)",
        "scan" to "Scan teks",
        "cursor_up" to "Kursor Learning naik",
        "cursor_down" to "Kursor Learning turun",
        "confirm" to "Pilih / jalankan",
    )
private val HOTKEY_CHOICES =
    listOf("L1", "L2", "R1", "R2", "Select", "L1+A", "L1+B", "L1+Up", "L1+Down", "R1+A")

private fun defaultCombo(action: String): String =
    when (action) {
        "toggle_second" -> "L1"
        "scan" -> "L1+A"
        "cursor_up" -> "L1+Up"
        "cursor_down" -> "L1+Down"
        else -> "L1+A"
    }

/**
 * Patch > Learning screen settings, styled like Alpha's other settings
 * pages (card groups, Material typography): AI provider/model/key/
 * endpoint, daily quota, OCR options, Anki deck. Hotkeys live in the
 * Controller menu (ManabuHotkeySettings).
 */
@Composable
fun LearningSettingsScreen(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    var patchEnabled by remember { mutableStateOf(ManabuPrefs.isEnabled(context)) }
    var provider by remember {
        mutableStateOf(ManabuPrefs.getString(context, "ai_provider", "Gemini"))
    }
    var model by remember {
        mutableStateOf(ManabuPrefs.getString(context, "ai_model", "gemini-2.5-flash"))
    }
    var apiKey by remember {
        mutableStateOf(ManabuPrefs.getString(context, "ai_api_key", ""))
    }
    var endpoint by remember {
        mutableStateOf(ManabuPrefs.getString(context, "ai_endpoint", ""))
    }
    var quota by remember {
        mutableStateOf(ManabuPrefs.getString(context, "ai_daily_quota", "100"))
    }
    var focusRoi by remember {
        mutableStateOf(ManabuPrefs.getBoolean(context, "ocr_focus_roi", true))
    }
    var ankiDeck by remember {
        mutableStateOf(ManabuPrefs.getString(context, "anki_deck", "ManabuPatch"))
    }

    var settingsTab by remember { mutableStateOf(0) }
    Column(
        modifier =
            modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("API & OCR", "Saved Decks").forEachIndexed { index, label ->
                Card(
                    shape = RoundedCornerShape(10.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = if (settingsTab == index) {
                            MaterialTheme.colorScheme.primaryContainer
                        } else {
                            MaterialTheme.colorScheme.surfaceVariant
                        },
                    ),
                    modifier = Modifier.clickable { settingsTab = index },
                ) {
                    Text(
                        label, style = MaterialTheme.typography.labelLarge,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    )
                }
            }
        }
        if (settingsTab == 1) {
            SavedDecksSection()
        } else {
        SettingsGroup("Umum") {
            ToggleRow("ManabuPatch aktif", "Learning Screen di slot Secondary", patchEnabled) {
                patchEnabled = it
                ManabuPrefs.setEnabled(context, it)
            }
        }
        SettingsGroup("AI") {
            CycleRow("Provider", provider, AI_PROVIDERS) {
                provider = it
                ManabuPrefs.setString(context, "ai_provider", it)
            }
            TextRow("Model", model) {
                model = it
                ManabuPrefs.setString(context, "ai_model", it)
            }
            TextRow("API key", apiKey, password = true) {
                apiKey = it
                ManabuPrefs.setString(context, "ai_api_key", it)
            }
            TextRow("Endpoint (kosong = bawaan provider)", endpoint) {
                endpoint = it
                ManabuPrefs.setString(context, "ai_endpoint", it)
            }
            TextRow("Kuota harian (dihitung saat sukses saja)", quota) {
                quota = it.filter { c -> c.isDigit() }
                ManabuPrefs.setString(context, "ai_daily_quota", quota)
            }
        }
        SettingsGroup("OCR") {
            ToggleRow("Focus Mode", "Scan area teks saja (bagian bawah layar)", focusRoi) {
                focusRoi = it
                ManabuPrefs.setBoolean(context, "ocr_focus_roi", it)
            }
            Note("OCR offline ML Kit Jepang selalu tersedia sebagai cadangan.")
        }
        SettingsGroup("Anki") {
            TextRow("Nama deck ekspor", ankiDeck) {
                ankiDeck = it
                ManabuPrefs.setString(context, "anki_deck", it)
            }
            Note("Ekspor dari tab Deck di Learning Screen (CSV).")
        }
        SettingsGroup("GBA DS") {
            ManabuCoreSettingsSection()
        }
        Note("Hotkey Learning diatur di Settings > Controls > Hotkey ManabuPatch.")
        }
    }
}

/** Screen Position section, also hooked into Alpha Core Settings. */
@Composable
fun ManabuCoreSettingsSection(modifier: Modifier = Modifier) {
    Column(modifier = modifier.fillMaxWidth()) {
        ScreenPositionRow()
    }
}

@Composable
private fun SavedDecksSection() {
    val context = LocalContext.current
    var entries by remember { mutableStateOf(ManabuDeck.load(context)) }
    var exportStatus by remember { mutableStateOf<String?>(null) }
    val deckName = ManabuPrefs.getString(context, "anki_deck", "ManabuPatch")
    if (entries.isEmpty()) {
        Note("Deck kosong. Scan teks lalu ketuk kotoba > + Tambah ke Deck.")
        return
    }
    entries.groupBy { it.deck }.forEach { (deck, items) ->
        SettingsGroup("$deck (${items.size})") {
            items.forEach { entry ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            entry.surface +
                                if (entry.reading.isNotBlank()) " (${entry.reading})" else "",
                            style = MaterialTheme.typography.bodyLarge,
                        )
                        Text(
                            listOf(entry.meaning, entry.context)
                                .filter { it.isNotBlank() }.joinToString(" — "),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Text(
                        "Hapus",
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.labelMedium,
                        modifier = Modifier.clickable {
                            ManabuDeck.remove(context, entry)
                            entries = ManabuDeck.load(context)
                        }.padding(8.dp),
                    )
                }
            }
        }
    }
    SettingsGroup("Ekspor") {
        CycleRow("Format CSV (Anki)", "Ekspor", listOf("Ekspor")) {
            exportStatus = "CSV: " +
                CsvDeckExporter.export(context, deckName, entries).absolutePath
        }
        CycleRow("Format JSON (backup)", "Ekspor", listOf("Ekspor")) {
            exportStatus = "JSON: " +
                JsonDeckExporter.export(context, deckName, entries).absolutePath
        }
        exportStatus?.let { Note(it) }
    }
}

/**
 * General + per-core Learning hotkeys, shown inside Alpha's Controller
 * (Controls) settings. "Umum" is the fallback for every core.
 */
@Composable
fun ManabuHotkeySettings(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    var scope by remember { mutableStateOf(MANABU_HOTKEY_SCOPES.first()) }
    var tick by remember { mutableStateOf(0) }

    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            MANABU_HOTKEY_SCOPES.forEach { item ->
                val selected = item == scope
                Card(
                    shape = RoundedCornerShape(8.dp),
                    colors =
                        CardDefaults.cardColors(
                            containerColor =
                                if (selected) {
                                    MaterialTheme.colorScheme.primaryContainer
                                } else {
                                    MaterialTheme.colorScheme.surfaceVariant
                                },
                        ),
                    modifier = Modifier.clickable { scope = item },
                ) {
                    Text(
                        text = if (item == "umum") "Umum" else item,
                        style = MaterialTheme.typography.labelMedium,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
        key(scope, tick) {
            HOTKEY_ACTIONS.forEach { (action, label) ->
                val prefKey = "hotkey_${scope}_$action"
                val fallback =
                    if (scope == "umum") {
                        defaultCombo(action)
                    } else {
                        ManabuPrefs.getString(
                            context,
                            "hotkey_umum_$action",
                            defaultCombo(action),
                        )
                    }
                val current = ManabuPrefs.getString(context, prefKey, fallback)
                CycleRow(label, current, HOTKEY_CHOICES) {
                    ManabuPrefs.setString(context, prefKey, it)
                    tick++
                }
            }
        }
        Note("Ketuk nilai untuk mengganti. Per-core menimpa pengaturan Umum.")
    }
}

@Composable
private fun SettingsGroup(
    title: String,
    content: @Composable () -> Unit,
) {
    Column {
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(start = 4.dp, bottom = 8.dp),
        )
        Card(
            shape = RoundedCornerShape(16.dp),
            colors =
                CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant,
                ),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) { content() }
        }
    }
}

@Composable
private fun Note(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
private fun ToggleRow(
    label: String,
    subtitle: String,
    value: Boolean,
    onChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(text = label, style = MaterialTheme.typography.bodyLarge)
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Switch(checked = value, onCheckedChange = onChange)
    }
}

@Composable
private fun CycleRow(
    label: String,
    value: String,
    choices: List<String>,
    onChange: (String) -> Unit,
) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .clickable {
                    val next = (choices.indexOf(value) + 1).mod(choices.size)
                    onChange(choices[next])
                }
                .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.primary,
        )
    }
}

@Composable
private fun TextRow(
    label: String,
    value: String,
    password: Boolean = false,
    onChange: (String) -> Unit,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        singleLine = true,
        label = { Text(label) },
        visualTransformation =
            if (password) PasswordVisualTransformation() else VisualTransformation.None,
        modifier = Modifier.fillMaxWidth(),
    )
}
