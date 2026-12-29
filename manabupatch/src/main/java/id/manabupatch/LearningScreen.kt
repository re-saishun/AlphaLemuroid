package id.manabupatch

import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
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
import androidx.compose.runtime.mutableFloatStateOf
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

@Composable
private fun jpPixelFont(): FontFamily = FontFamily(Font(R.font.dot_gothic_16))

private enum class LearningTab(val icon: String) {
    CURRENT("⌂"),
    HISTORY("▤"),
    DECK("▦"),
    SETTINGS("⚙"),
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
    heightFraction: Float = 0.62f,
    boxWidthFraction: Float = 0.44f,
    onHeightChange: (Float) -> Unit = {},
) {
    val context = LocalContext.current
    // Proportional auto-scale with box width; header title stays constant.
    val sc = (boxWidthFraction / 0.44f).coerceIn(0.55f, 1.6f)
    val scope = rememberCoroutineScope()
    var tab by remember { mutableStateOf(LearningTab.CURRENT) }
    var cursor by remember { mutableStateOf(0) }
    var status by remember { mutableStateOf<String?>(null) }
    var scanning by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<ScanResult?>(null) }
    var selected by remember { mutableStateOf<KotobaToken?>(null) }
    var history by remember { mutableStateOf(ManabuOcr.loadEntries(context, "history_json")) }
    var deckCount by remember { mutableStateOf(ManabuDeck.load(context).size) }
    var floatOpacity by remember {
        mutableFloatStateOf(ManabuPrefs.getFloat(context, "float_opacity", 0.92f))
    }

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
            .background(CalmBg.copy(alpha = floatOpacity.coerceIn(0.25f, 1f)), RoundedCornerShape(14.dp))
            .border(1.dp, CalmAccent.copy(alpha = 0.55f), RoundedCornerShape(14.dp)),
    ) {
        Column(modifier = Modifier.fillMaxSize().padding((10 * sc).dp)) {
            // Drag header: distinct accent band, one drag gesture only
            // (pinch here used to swallow the drag, box could not move).
            Row(
                modifier = Modifier.fillMaxWidth()
                    .background(Color(0xFF1F3D2E), RoundedCornerShape(8.dp))
                    .border(1.dp, CalmAccent, RoundedCornerShape(8.dp))
                    .pointerInput(Unit) {
                        detectDragGestures(
                            onDragEnd = onGestureEnd,
                            onDragCancel = onGestureEnd,
                        ) { change, drag -> change.consume(); onDrag(drag) }
                    }
                    .padding(horizontal = 10.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("⠿⠿ MANABUPATCH ⠿⠿", color = CalmText, fontSize = 10.sp, fontFamily = pixelFont())
            }
            Spacer(Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                LearningTab.entries.forEachIndexed { index, entry ->
                    Box(
                        modifier = Modifier.weight(1f)
                            .background(
                                if (entry == tab) CalmAccent else Color.Transparent,
                                RoundedCornerShape(6.dp),
                            )
                            .border(1.dp, CalmAccent.copy(alpha = 0.5f), RoundedCornerShape(6.dp))
                            .clickable { tab = entry; cursor = index }
                            .padding(vertical = 6.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = entry.icon,
                            color = if (entry == tab) CalmBg else CalmAccent,
                            fontSize = (14 * sc).sp, fontFamily = pixelFont(),
                        )
                    }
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
                            Text(if (scanning) "Memindai…" else "Scan teks", fontSize = (6 * sc).sp, fontFamily = pixelFont())
                        }
                        status?.let {
                            Spacer(Modifier.height(4.dp))
                            Text(it, color = CalmDim, fontSize = (5.5f * sc).sp, fontFamily = pixelFont(), lineHeight = (9 * sc).sp)
                        }
                        result?.let { r ->
                            Spacer(Modifier.height(8.dp))
                            if (r.sourceText.isBlank()) {
                                BodyText("Tidak ada teks terbaca. Coba saat dialog tampil.", sc)
                            } else {
                                // Tappable underlined kotoba with furigana above.
                                if (r.tokens.isEmpty()) {
                                    BodyText(r.sourceText, sc)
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
                                                    fontSize = (6 * sc).sp, maxLines = 1,
                                                    fontFamily = pixelFont(),
                                                )
                                                Text(
                                                    token.surface, color = CalmText,
                                                    fontSize = (20 * sc).sp, fontFamily = jpPixelFont(),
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
                                    ) { BodyText(r.translation, sc) }
                                }
                            }
                        }
                    }
                    LearningTab.HISTORY -> {
                        if (history.isEmpty()) BodyText("Belum ada riwayat scan.", sc)
                        history.forEach { entry ->
                            EntryRow(entry.sourceText, entry.translation) {
                                result = ScanResult(entry.sourceText, entry.translation, "")
                                tab = LearningTab.CURRENT
                            }
                        }
                    }
                    LearningTab.DECK -> {
                        BodyText("Deck tersimpan: $deckCount kata.", sc)
                        Spacer(Modifier.height(6.dp))
                        Button(
                            onClick = { status = "CSV: " + ManabuOcr.exportDeckCsv(context) },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = CalmAccent, contentColor = CalmBg,
                            ),
                        ) { Text("Ekspor Anki CSV", fontSize = (6 * sc).sp, fontFamily = pixelFont()) }
                        status?.let { Text(it, color = CalmDim, fontSize = (5.5f * sc).sp, fontFamily = pixelFont(), lineHeight = (9 * sc).sp) }
                        BodyText("Kelola deck lengkap: Patch > Learning screen > Saved Decks.", sc)
                    }
                    LearningTab.SETTINGS -> {
                        var roiEditing by remember { mutableStateOf(false) }
                        BodyText("Focus Mode OCR + opacity kotak:", sc)
                        Spacer(Modifier.height(6.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                        Button(
                            onClick = {
                                roiEditing = !roiEditing
                                ManabuBridge.emit("roi_edit")
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (roiEditing) CalmAccent else CalmPanel,
                                contentColor = if (roiEditing) CalmBg else CalmText,
                            ),
                        ) {
                            Text(
                                if (roiEditing) "Focus: Selesai" else "Focus Mode: Atur",
                                fontSize = (6 * sc).sp, fontFamily = pixelFont(),
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            BodyText("Opacity", sc)
                            androidx.compose.material3.Slider(
                                value = floatOpacity,
                                onValueChange = {
                                    floatOpacity = it
                                    ManabuPrefs.setFloat(context, "float_opacity", it)
                                },
                                valueRange = 0.25f..1f,
                            )
                        }
                        }
                        Spacer(Modifier.height(14.dp))
                        BodyText("Tinggi kotak Learning:", sc)
                        androidx.compose.material3.Slider(
                            value = heightFraction,
                            onValueChange = onHeightChange,
                            valueRange = 0.18f..0.95f,
                            onValueChangeFinished = onGestureEnd,
                        )
                        BodyText(
                            "Slider hanya mengubah tinggi (isi bisa discroll). " +
                                "Tarik pojok kanan bawah untuk ubah ukuran ikut aspek.",
                            sc,
                        )
                    }
                }
            }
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
                    Text(token.surface, color = CalmText, fontSize = (28 * sc).sp, fontFamily = jpPixelFont())
                    if (token.reading.isNotBlank()) {
                        Text(token.reading, color = CalmAccent, fontSize = (8 * sc).sp, fontFamily = pixelFont())
                    }
                    if (token.pos.isNotBlank()) {
                        Text(token.pos, color = CalmDim, fontSize = (6 * sc).sp, fontFamily = pixelFont())
                    }
                    if (token.baseForm.isNotBlank() && token.baseForm != token.surface) {
                        Spacer(Modifier.height(6.dp))
                        Text("Bentuk dasar: ${token.baseForm}", color = CalmDim, fontSize = (6 * sc).sp, fontFamily = pixelFont(), lineHeight = (9 * sc).sp)
                    }
                    Spacer(Modifier.height(8.dp))
                    Text("Arti", color = CalmAccent, fontSize = (7 * sc).sp, fontFamily = pixelFont())
                    Text(
                        token.meaning.ifBlank { "(offline: arti belum ada, isi API key)" },
                        color = CalmText, fontSize = (7.5f * sc).sp, fontFamily = pixelFont(),
                        lineHeight = (11 * sc).sp,
                    )
                    Spacer(Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        TextButton(onClick = { selected = null }) {
                            Text("Tutup", color = CalmAccent, fontSize = (6 * sc).sp, fontFamily = pixelFont())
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
                        ) { Text("+ Tambah ke Deck", fontSize = (6 * sc).sp, fontFamily = pixelFont()) }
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
        Text("Screen Position", fontSize = 16.sp)
        Spacer(Modifier.height(4.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            modes.forEach { (value, label) ->
                Text(
                    label,
                    color = if (mode == value) CalmBg else CalmPanel,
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
            "Berlaku langsung saat game berjalan.",
            color = CalmPanel, fontSize = 12.sp,
        )
    }
}

@Composable
private fun BodyText(text: String, sc: Float = 1f) =
    Text(
        text, color = CalmText, fontSize = (6.5f * sc).sp,
        lineHeight = (11 * sc).sp, fontFamily = pixelFont(),
    )

@Composable
private fun EntryRow(title: String, subtitle: String, onClick: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxWidth().clickable { onClick() }
            .background(CalmPanel, RoundedCornerShape(8.dp)).padding(8.dp),
    ) {
        Text(title.lineSequence().firstOrNull().orEmpty(), color = CalmText, fontSize = 10.sp, fontFamily = pixelFont(), lineHeight = 16.sp)
        if (subtitle.isNotBlank()) {
            Text(
                subtitle.lineSequence().firstOrNull().orEmpty(),
                color = CalmDim, fontSize = 9.sp, fontFamily = pixelFont(), lineHeight = 15.sp,
            )
        }
    }
    Spacer(Modifier.height(4.dp))
}
