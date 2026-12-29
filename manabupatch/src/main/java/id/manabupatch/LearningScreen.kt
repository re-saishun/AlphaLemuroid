package id.manabupatch

import android.graphics.Bitmap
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
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.res.fontResource
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch

private val PixelGreen = Color(0xFF8FE388)
private val PixelDark = Color(0xFF0A120B)
private val PixelPanel = Color(0xFF101A11)

@Composable
private fun pixelFont(): FontFamily =
    FontFamily(Font(fontResource(R.font.press_start_2p)))

private enum class LearningTab(val label: String) {
    CURRENT("⌂ Current"),
    HISTORY("▤ History"),
    DECK("▦ Deck"),
    SETTINGS("⚙ Settings"),
}

/**
 * Learning Screen living in the Secondary slot content rectangle.
 * Scan captures the game frame, OCRs it (ML Kit Japanese offline, plus
 * Gemini/Groq when configured), and keeps History/Deck with Anki export.
 * Hotkey events arrive through ManabuBridge.
 */
@Composable
fun LearningScreen(
    profile: ManabuProfile,
    onDisable: () -> Unit,
    captureFrame: ((Bitmap?) -> Unit) -> Unit = { it(null) },
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var tab by remember { mutableStateOf(LearningTab.CURRENT) }
    var cursor by remember { mutableStateOf(0) }
    var status by remember { mutableStateOf<String?>(null) }
    var scanning by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<ScanResult?>(null) }
    var history by remember { mutableStateOf(ManabuOcr.loadEntries(context, "history_json")) }
    var deck by remember { mutableStateOf(ManabuOcr.loadEntries(context, "deck_json")) }

    fun scan() {
        if (scanning) return
        scanning = true
        status = "Mengambil frame game…"
        captureFrame { bitmap ->
            if (bitmap == null) {
                scanning = false
                status = "Gagal mengambil frame game."
                return@captureFrame
            }
            scope.launch {
                runCatching { ManabuOcr.scan(context, bitmap) }
                    .onSuccess { scanResult ->
                        result = scanResult
                        status = scanResult.note
                        if (scanResult.sourceText.isNotBlank()) {
                            ManabuOcr.addEntry(
                                context,
                                "history_json",
                                ScanEntry(
                                    System.currentTimeMillis(),
                                    scanResult.sourceText,
                                    scanResult.translation,
                                ),
                            )
                            history = ManabuOcr.loadEntries(context, "history_json")
                        }
                    }
                    .onFailure { status = "OCR gagal: ${it.message}" }
                scanning = false
            }
        }
    }

    LaunchedEffect(Unit) {
        ManabuBridge.events.collect { event ->
            when (event) {
                "scan" -> {
                    tab = LearningTab.CURRENT
                    scan()
                }
                "cursor_up" ->
                    cursor = (cursor - 1).mod(LearningTab.entries.size)
                "cursor_down" ->
                    cursor = (cursor + 1).mod(LearningTab.entries.size)
                "confirm" -> tab = LearningTab.entries[cursor]
            }
        }
    }

    Column(
        modifier =
            Modifier
                .fillMaxSize()
                .background(PixelDark)
                .drawBehind {
                    // CRT scanlines for the retro pixel look.
                    var y = 0f
                    while (y < size.height) {
                        drawLine(
                            color = Color(0x14000000),
                            start = Offset(0f, y),
                            end = Offset(size.width, y),
                            strokeWidth = 2f,
                        )
                        y += 6f
                    }
                }
                .border(3.dp, Color(0xFF2E7D32))
                .padding(3.dp)
                .border(1.dp, PixelGreen)
                .background(PixelPanel)
                .padding(8.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = "MANABUPATCH",
                color = PixelGreen,
                fontSize = 9.sp,
                fontFamily = pixelFont(),
            )
            Text(
                text = profile.systemId.uppercase(),
                color = Color(0xFF9AA7B4),
                fontSize = 10.sp,
                fontFamily = FontFamily.Monospace,
            )
        }

        Spacer(modifier = Modifier.height(4.dp))

        Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            LearningTab.entries.forEachIndexed { index, entry ->
                Text(
                    text = (if (index == cursor) ">" else " ") + entry.label,
                    color = if (entry == tab) PixelDark else PixelGreen,
                    fontSize = 7.sp,
                    fontFamily = pixelFont(),
                    modifier =
                        Modifier
                            .background(if (entry == tab) PixelGreen else Color.Transparent)
                            .border(1.dp, Color(0xFF2E7D32))
                            .clickable {
                                tab = entry
                                cursor = index
                            }
                            .padding(horizontal = 5.dp, vertical = 4.dp),
                )
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        Column(
            modifier =
                Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState()),
        ) {
            when (tab) {
                LearningTab.CURRENT -> {
                    Button(
                        shape = RoundedCornerShape(0.dp),
                        onClick = { scan() },
                        enabled = !scanning,
                    ) {
                        Text(
                            text = if (scanning) "Memindai…" else "Scan teks",
                            fontSize = 8.sp,
                            fontFamily = pixelFont(),
                        )
                    }
                    status?.let {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = it,
                            color = Color(0xFFFFD479),
                            fontSize = 10.sp,
                            fontFamily = FontFamily.Monospace,
                        )
                    }
                    result?.let { scanResult ->
                        Spacer(modifier = Modifier.height(6.dp))
                        if (scanResult.sourceText.isBlank()) {
                            BodyText("Tidak ada teks terbaca. Coba saat dialog tampil.")
                        } else {
                            BodyText(scanResult.sourceText)
                            if (scanResult.translation.isNotBlank()) {
                                Spacer(modifier = Modifier.height(6.dp))
                                BodyText(scanResult.translation)
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            Button(
                                shape = RoundedCornerShape(0.dp),
                                onClick = {
                                    ManabuOcr.addEntry(
                                        context,
                                        "deck_json",
                                        ScanEntry(
                                            System.currentTimeMillis(),
                                            scanResult.sourceText,
                                            scanResult.translation,
                                        ),
                                    )
                                    deck = ManabuOcr.loadEntries(context, "deck_json")
                                    status = "Masuk Deck."
                                },
                            ) {
                                Text(
                                    text = "+ Deck",
                                    fontSize = 11.sp,
                                    fontFamily = FontFamily.Monospace,
                                )
                            }
                        }
                    }
                }

                LearningTab.HISTORY -> {
                    if (history.isEmpty()) {
                        BodyText("Belum ada riwayat scan.")
                    } else {
                        history.forEach { entry ->
                            EntryRow(entry) {
                                result = ScanResult(entry.sourceText, entry.translation, "")
                                tab = LearningTab.CURRENT
                            }
                        }
                    }
                }

                LearningTab.DECK -> {
                    if (deck.isEmpty()) {
                        BodyText("Deck kosong. Scan lalu tekan + Deck.")
                    } else {
                        Button(
                            shape = RoundedCornerShape(0.dp),
                            onClick = {
                                status = "CSV: " + ManabuOcr.exportDeckCsv(context)
                            },
                        ) {
                            Text(
                                text = "Ekspor Anki CSV (${deck.size})",
                                fontSize = 11.sp,
                                fontFamily = FontFamily.Monospace,
                            )
                        }
                        status?.let {
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = it,
                                color = Color(0xFFFFD479),
                                fontSize = 10.sp,
                                fontFamily = FontFamily.Monospace,
                            )
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        deck.forEach { entry -> EntryRow(entry) {} }
                    }
                }

                LearningTab.SETTINGS -> {
                    BodyText(
                        "Pengaturan lengkap ada di menu app: Patch > Learning screen " +
                            "(AI, OCR, Anki, hotkey per core).",
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Button(
                        shape = RoundedCornerShape(0.dp),
                        onClick = onDisable,
                    ) {
                        Text(
                            text = "Matikan ManabuPatch",
                            fontSize = 8.sp,
                            fontFamily = pixelFont(),
                        )
                    }
                }
            }
        }

        Text(
            text = "MANABUPATCH MP6",
            color = Color(0xFF5C6B7A),
            fontSize = 9.sp,
            fontFamily = FontFamily.Monospace,
        )
    }
}

@Composable
private fun BodyText(text: String) {
    Text(
        text = text,
        color = Color(0xFFC7D0DA),
        fontSize = 11.sp,
        fontFamily = FontFamily.Monospace,
    )
}

@Composable
private fun EntryRow(entry: ScanEntry, onClick: () -> Unit) {
    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .clickable { onClick() }
                .border(1.dp, Color(0xFF2E7D32))
                .padding(6.dp),
    ) {
        BodyText(entry.sourceText.lineSequence().firstOrNull().orEmpty())
        if (entry.translation.isNotBlank()) {
            Text(
                text = entry.translation.lineSequence().firstOrNull().orEmpty(),
                color = Color(0xFF9AA7B4),
                fontSize = 10.sp,
                fontFamily = FontFamily.Monospace,
            )
        }
    }
    Spacer(modifier = Modifier.height(4.dp))
}
