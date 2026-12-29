package id.manabupatch

import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch

// Calm Dark Green theme.
val CalmBg = Color(0xE6121E1A)
val CalmPanel = Color(0xFF1A2B25)
val CalmText = Color(0xFFE8F0EC)
val CalmAccent = Color(0xFF4CAF82)
val CalmDim = Color(0xFF9DB8AB)

@Composable
private fun pixelFont(): FontFamily = FontFamily(Font(R.font.press_start_2p))

private enum class LearningTab(val label: String) {
    CURRENT("Current"),
    HISTORY("History"),
    DECK("Deck"),
    SETTINGS("Settings"),
}

/**
 * Floating Learning Screen: drag by header, pinch header or pull the
 * corner handle to resize (geometry owned/persisted by ManabuSplit).
 * Japanese tokens are tappable/underlined; tap opens an in-box kotoba
 * popup. Full translation sits below a divider in an accent box.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LearningScreen(
    profile: ManabuProfile,
    onDisable: () -> Unit,
    captureFrame: ((Bitmap?) -> Unit) -> Unit = { it(null) },
    onDrag: (Offset) -> Unit = {},
    onResize: (Offset) -> Unit = {},
    onPinch: (Float) -> Unit = {},
    onGestureEnd: () -> Unit = {},
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var tab by remember { mutableStateOf(LearningTab.CURRENT) }
    var cursor by remember { mutableStateOf(0) }
    var status by remember { mutableStateOf<String?>(null) }
    var scanning by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<ScanResult?>(null) }
    var selected by remember { mutableStateOf<KotobaToken?>(null) }
    var history by remember { mutableStateOf(ManabuOcr.loadEntries(context, "history_json")) }
    var deckCount by remember { mutableStateOf(ManabuDeck.load(context).size) }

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
                        selected = null
                        status = scanResult.note
                        if (scanResult.sourceText.isNotBlank()) {
                            ManabuOcr.addEntry(
                                context, "history_json",
                                ScanEntry(
                                    System.currentTimeMillis(),
                                    scanResult.sourceText, scanResult.translation,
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
                "scan" -> { tab = LearningTab.CURRENT; scan() }
                "cursor_up" -> cursor = (cursor - 1).mod(LearningTab.entries.size)
                "cursor_down" -> cursor = (cursor + 1).mod(LearningTab.entries.size)
                "confirm" -> tab = LearningTab.entries[cursor]
            }
        }
    }

    Box(
        modifier = Modifier.fillMaxSize()
            .background(CalmBg, RoundedCornerShape(14.dp))
            .border(1.dp, CalmAccent.copy(alpha = 0.55f), RoundedCornerShape(14.dp)),
    ) {
        Column(modifier = Modifier.fillMaxSize().padding(10.dp)) {
            // Drag + pinch header.
            Row(
                modifier = Modifier.fillMaxWidth()
                    .pointerInput(Unit) {
                        detectDragGestures(
                            onDragEnd = onGestureEnd,
                            onDragCancel = onGestureEnd,
                        ) { change, drag -> change.consume(); onDrag(drag) }
                    }
                    .pointerInput(Unit) {
                        detectTransformGestures { _, _, zoom, _ ->
                            if (zoom != 1f) onPinch(zoom)
                        }
                    }
                    .padding(vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("⠿ MANABUPATCH", color = CalmAccent, fontSize = 9.sp, fontFamily = pixelFont())
                Text(profile.systemId.uppercase(), color = CalmDim, fontSize = 10.sp)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                LearningTab.entries.forEachIndexed { index, entry ->
                    Text(
                        text = (if (index == cursor) ">" else "") + entry.label,
                        color = if (entry == tab) CalmBg else CalmAccent,
                        fontSize = 7.sp, fontFamily = pixelFont(),
                        modifier = Modifier
                            .background(
                                if (entry == tab) CalmAccent else Color.Transparent,
                                RoundedCornerShape(6.dp),
                            )
                            .border(1.dp, CalmAccent.copy(alpha = 0.5f), RoundedCornerShape(6.dp))
                            .clickable { tab = entry; cursor = index }
                            .padding(horizontal = 6.dp, vertical = 4.dp),
                    )
                }
            }
            Spacer(Modifier.height(6.dp))
            Column(
                modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()),
            ) {
                when (tab) {
                    LearningTab.CURRENT -> {
                        Button(
                            onClick = { scan() }, enabled = !scanning,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = CalmAccent, contentColor = CalmBg,
                            ),
                        ) {
                            Text(if (scanning) "Memindai…" else "Scan teks", fontSize = 12.sp)
                        }
                        status?.let {
                            Spacer(Modifier.height(4.dp))
                            Text(it, color = CalmDim, fontSize = 10.sp)
                        }
                        result?.let { r ->
                            Spacer(Modifier.height(8.dp))
                            if (r.sourceText.isBlank()) {
                                BodyText("Tidak ada teks terbaca. Coba saat dialog tampil.")
                            } else {
                                // Tappable underlined kotoba with furigana above.
                                if (r.tokens.isEmpty()) {
                                    BodyText(r.sourceText)
                                } else {
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalArrangement = Arrangement.spacedBy(4.dp),
                                    ) {
                                        r.tokens.forEach { token ->
                                            Column(
                                                horizontalAlignment = Alignment.CenterHorizontally,
                                                modifier = Modifier.clickable { selected = token },
                                            ) {
                                                Text(
                                                    token.reading, color = CalmDim,
                                                    fontSize = 9.sp, maxLines = 1,
                                                )
                                                Text(
                                                    token.surface, color = CalmText,
                                                    fontSize = 16.sp,
                                                    textDecoration = TextDecoration.Underline,
                                                )
                                            }
                                        }
                                    }
                                }
                                Spacer(Modifier.height(8.dp))
                                HorizontalDivider(color = CalmAccent.copy(alpha = 0.4f))
                                Spacer(Modifier.height(8.dp))
                                if (r.translation.isNotBlank()) {
                                    Box(
                                        modifier = Modifier.fillMaxWidth()
                                            .background(CalmPanel, RoundedCornerShape(10.dp))
                                            .border(
                                                1.dp, CalmAccent.copy(alpha = 0.35f),
                                                RoundedCornerShape(10.dp),
                                            )
                                            .padding(10.dp),
                                    ) { BodyText(r.translation) }
                                }
                            }
                        }
                    }
                    LearningTab.HISTORY -> {
                        if (history.isEmpty()) BodyText("Belum ada riwayat scan.")
                        history.forEach { entry ->
                            EntryRow(entry.sourceText, entry.translation) {
                                result = ScanResult(entry.sourceText, entry.translation, "")
                                tab = LearningTab.CURRENT
                            }
                        }
                    }
                    LearningTab.DECK -> {
                        BodyText("Deck tersimpan: $deckCount kata.")
                        Spacer(Modifier.height(6.dp))
                        Button(
                            onClick = { status = "CSV: " + ManabuOcr.exportDeckCsv(context) },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = CalmAccent, contentColor = CalmBg,
                            ),
                        ) { Text("Ekspor Anki CSV", fontSize = 12.sp) }
                        status?.let { Text(it, color = CalmDim, fontSize = 10.sp) }
                        BodyText("Kelola deck lengkap: Patch > Learning screen > Saved Decks.")
                    }
                    LearningTab.SETTINGS -> {
                        BodyText(
                            "Pengaturan: Patch > Learning screen. Hotkey: Settings > Controls. " +
                                "Geser kotak dari header, cubit header / tarik pojok kanan bawah " +
                                "untuk mengubah ukuran.",
                        )
                        Spacer(Modifier.height(8.dp))
                        ScreenPositionRow()
                        Spacer(Modifier.height(8.dp))
                        Button(
                            onClick = onDisable,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = CalmPanel, contentColor = CalmText,
                            ),
                        ) { Text("Matikan ManabuPatch", fontSize = 12.sp) }
                    }
                }
            }
            Text("MANABUPATCH MP7", color = CalmDim, fontSize = 8.sp)
        }

        // In-box kotoba popup.
        selected?.let { token ->
            Box(
                modifier = Modifier.fillMaxSize()
                    .background(Color(0xAA0B1512), RoundedCornerShape(14.dp))
                    .clickable { selected = null },
                contentAlignment = Alignment.Center,
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth(0.88f)
                        .background(CalmPanel, RoundedCornerShape(16.dp))
                        .border(1.dp, CalmAccent.copy(alpha = 0.5f), RoundedCornerShape(16.dp))
                        .clickable { }
                        .padding(16.dp),
                ) {
                    Text(token.surface, color = CalmText, fontSize = 26.sp)
                    if (token.reading.isNotBlank()) {
                        Text(token.reading, color = CalmAccent, fontSize = 14.sp)
                    }
                    if (token.pos.isNotBlank()) {
                        Text(token.pos, color = CalmDim, fontSize = 11.sp)
                    }
                    if (token.baseForm.isNotBlank() && token.baseForm != token.surface) {
                        Spacer(Modifier.height(6.dp))
                        Text("Bentuk dasar: ${token.baseForm}", color = CalmDim, fontSize = 12.sp)
                    }
                    Spacer(Modifier.height(8.dp))
                    Text("Arti", color = CalmAccent, fontSize = 12.sp)
                    Text(
                        token.meaning.ifBlank { "(offline: arti belum ada, isi API key)" },
                        color = CalmText, fontSize = 16.sp,
                    )
                    Spacer(Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        TextButton(onClick = { selected = null }) {
                            Text("Tutup", color = CalmAccent)
                        }
                        Button(
                            onClick = {
                                ManabuDeck.add(
                                    context,
                                    DeckEntry(
                                        time = System.currentTimeMillis(),
                                        surface = token.surface,
                                        reading = token.reading,
                                        baseForm = token.baseForm,
                                        meaning = token.meaning,
                                        pos = token.pos,
                                        context = result?.sourceText.orEmpty(),
                                        translation = result?.translation.orEmpty(),
                                        deck = ManabuPrefs.getString(
                                            context, "anki_deck", "Default",
                                        ),
                                    ),
                                )
                                deckCount = ManabuDeck.load(context).size
                                status = "Masuk Deck: ${token.surface}"
                                selected = null
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = CalmAccent, contentColor = CalmBg,
                            ),
                        ) { Text("+ Tambah ke Deck", fontSize = 12.sp) }
                    }
                }
            }
        }

        // Resize handle, bottom-right corner.
        Box(
            modifier = Modifier.align(Alignment.BottomEnd).size(30.dp)
                .pointerInput(Unit) {
                    detectDragGestures(
                        onDragEnd = onGestureEnd,
                        onDragCancel = onGestureEnd,
                    ) { change, drag -> change.consume(); onResize(drag) }
                },
            contentAlignment = Alignment.Center,
        ) { Text("⤡", color = CalmAccent, fontSize = 16.sp) }
    }
}

/** GBA DS screen position picker, shared by settings surfaces. */
@Composable
fun ScreenPositionRow() {
    val context = LocalContext.current
    var mode by remember {
        mutableStateOf(ManabuPrefs.getString(context, "gba_ds_screen_position", "left_right"))
    }
    val modes = listOf(
        "single" to "Single", "up_down" to "Up-Down",
        "left_right" to "Left-Right", "right_left" to "Right-Left",
    )
    Column {
        Text("GBA DS Screen Position", color = CalmText, fontSize = 12.sp)
        Spacer(Modifier.height(4.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            modes.forEach { (value, label) ->
                Text(
                    label,
                    color = if (mode == value) CalmBg else CalmAccent,
                    fontSize = 10.sp,
                    modifier = Modifier
                        .background(
                            if (mode == value) CalmAccent else Color.Transparent,
                            RoundedCornerShape(6.dp),
                        )
                        .border(1.dp, CalmAccent.copy(alpha = 0.5f), RoundedCornerShape(6.dp))
                        .clickable {
                            mode = value
                            ManabuPrefs.setString(context, "gba_ds_screen_position", value)
                            ManabuBridge.emit("screen_position")
                        }
                        .padding(horizontal = 6.dp, vertical = 4.dp),
                )
            }
        }
        Text(
            "Berlaku langsung di game GBA DS berikutnya / saat toggle ⇄.",
            color = CalmDim, fontSize = 9.sp,
        )
    }
}

@Composable
private fun BodyText(text: String) =
    Text(text, color = CalmText, fontSize = 13.sp, lineHeight = 18.sp)

@Composable
private fun EntryRow(title: String, subtitle: String, onClick: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxWidth().clickable { onClick() }
            .background(CalmPanel, RoundedCornerShape(8.dp)).padding(8.dp),
    ) {
        Text(title.lineSequence().firstOrNull().orEmpty(), color = CalmText, fontSize = 12.sp)
        if (subtitle.isNotBlank()) {
            Text(
                subtitle.lineSequence().firstOrNull().orEmpty(),
                color = CalmDim, fontSize = 11.sp,
            )
        }
    }
    Spacer(Modifier.height(4.dp))
}
