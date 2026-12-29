package id.manabupatch

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val RetroBg = Color(0xFF0B0F0C)
private val RetroGreen = Color(0xFF8FE388)
private val RetroDim = Color(0xFF9AA7B4)
private val RetroText = Color(0xFFC7D0DA)

private val AI_PROVIDERS = listOf("Gemini", "Groq", "Offline (ML Kit)")
private val HOTKEY_CORES =
    listOf("gba_ds", "mgba", "melonds", "desmume", "azahar", "ppsspp", "vita3k")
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

/**
 * Patch > Learning screen settings, same contents as ManandEmu's Learning
 * settings: AI provider/model/key/endpoint, daily quota, OCR options, Anki
 * deck, and per-core Learning hotkeys. Values persist in ManabuPrefs and
 * are consumed by the Learning Screen / OCR milestone.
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
    var hotkeyCore by remember { mutableStateOf(HOTKEY_CORES.first()) }
    var hotkeyTick by remember { mutableStateOf(0) }

    Column(
        modifier =
            modifier
                .fillMaxSize()
                .background(RetroBg)
                .verticalScroll(rememberScrollState())
                .padding(12.dp),
    ) {
        Text(
            text = "PATCH",
            color = RetroDim,
            fontSize = 10.sp,
            fontFamily = FontFamily.Monospace,
        )
        Text(
            text = "Learning screen",
            color = RetroGreen,
            fontSize = 16.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace,
        )
        Spacer(modifier = Modifier.height(10.dp))

        SectionTitle("Umum")
        ToggleRow("ManabuPatch aktif", patchEnabled) {
            patchEnabled = it
            ManabuPrefs.setEnabled(context, it)
        }

        SectionTitle("AI")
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

        SectionTitle("OCR")
        ToggleRow("Focus Mode (area teks saja)", focusRoi) {
            focusRoi = it
            ManabuPrefs.setBoolean(context, "ocr_focus_roi", it)
        }
        Note("OCR offline ML Kit Jepang selalu tersedia sebagai cadangan.")

        SectionTitle("Anki")
        TextRow("Nama deck ekspor", ankiDeck) {
            ankiDeck = it
            ManabuPrefs.setString(context, "anki_deck", it)
        }
        Note("Ekspor dari tab Deck di Learning Screen (CSV).")

        SectionTitle("Hotkey Learning per core")
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            HOTKEY_CORES.forEach { core ->
                Text(
                    text = core,
                    color = if (core == hotkeyCore) RetroBg else RetroGreen,
                    fontSize = 10.sp,
                    fontFamily = FontFamily.Monospace,
                    modifier =
                        Modifier
                            .background(
                                if (core == hotkeyCore) RetroGreen else Color.Transparent,
                            )
                            .border(1.dp, RetroGreen)
                            .clickable { hotkeyCore = core }
                            .padding(horizontal = 6.dp, vertical = 3.dp),
                )
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
        // hotkeyTick forces re-read after a value cycles.
        key(hotkeyCore, hotkeyTick) {
            HOTKEY_ACTIONS.forEach { (action, label) ->
                val prefKey = "hotkey_${hotkeyCore}_$action"
                val current =
                    ManabuPrefs.getString(
                        context,
                        prefKey,
                        when (action) {
                            "toggle_second" -> "L1"
                            "scan" -> "L1+A"
                            "cursor_up" -> "L1+Up"
                            "cursor_down" -> "L1+Down"
                            else -> "L1+A"
                        },
                    )
                CycleRow(label, current, HOTKEY_CHOICES) {
                    ManabuPrefs.setString(context, prefKey, it)
                    hotkeyTick++
                }
            }
        }
        Note("Ketuk nilai untuk mengganti. Hotkey berlaku per core.")
        Spacer(modifier = Modifier.height(16.dp))
    }
}

@Composable
private fun key(vararg keys: Any?, block: @Composable () -> Unit) {
    androidx.compose.runtime.key(*keys) { block() }
}

@Composable
private fun SectionTitle(text: String) {
    Spacer(modifier = Modifier.height(14.dp))
    Text(
        text = text.uppercase(),
        color = RetroGreen,
        fontSize = 11.sp,
        fontWeight = FontWeight.Bold,
        fontFamily = FontFamily.Monospace,
        modifier =
            Modifier
                .fillMaxWidth()
                .border(1.dp, Color(0xFF2E7D32))
                .padding(horizontal = 8.dp, vertical = 4.dp),
    )
    Spacer(modifier = Modifier.height(6.dp))
}

@Composable
private fun Note(text: String) {
    Text(
        text = text,
        color = RetroDim,
        fontSize = 10.sp,
        fontFamily = FontFamily.Monospace,
        modifier = Modifier.padding(vertical = 4.dp),
    )
}

@Composable
private fun ToggleRow(
    label: String,
    value: Boolean,
    onChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = label,
            color = RetroText,
            fontSize = 11.sp,
            fontFamily = FontFamily.Monospace,
            modifier = Modifier.weight(1f),
        )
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
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = label,
            color = RetroText,
            fontSize = 11.sp,
            fontFamily = FontFamily.Monospace,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = "‹ $value ›",
            color = RetroGreen,
            fontSize = 11.sp,
            fontFamily = FontFamily.Monospace,
            modifier =
                Modifier
                    .border(1.dp, Color(0xFF2E7D32))
                    .clickable {
                        val next = (choices.indexOf(value) + 1).mod(choices.size)
                        onChange(choices[next])
                    }
                    .padding(horizontal = 8.dp, vertical = 4.dp),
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
    Column(modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
        Text(
            text = label,
            color = RetroDim,
            fontSize = 10.sp,
            fontFamily = FontFamily.Monospace,
        )
        OutlinedTextField(
            value = value,
            onValueChange = onChange,
            singleLine = true,
            shape = RoundedCornerShape(0.dp),
            visualTransformation =
                if (password) {
                    PasswordVisualTransformation()
                } else {
                    androidx.compose.ui.text.input.VisualTransformation.None
                },
            textStyle =
                androidx.compose.ui.text.TextStyle(
                    color = RetroText,
                    fontSize = 11.sp,
                    fontFamily = FontFamily.Monospace,
                ),
            modifier = Modifier.fillMaxWidth(),
        )
    }
}
