package id.manabupatch

import android.content.Context
import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

/** ManabuPatch preferences, own file (`manabupatch`) so Alpha prefs stay clean. */
object ManabuPrefs {
    private const val FILE = "manabupatch"
    private const val KEY_ENABLED = "enabled"

    fun isEnabled(context: Context): Boolean =
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE)
            .getBoolean(KEY_ENABLED, true)

    fun setEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE)
            .edit().putBoolean(KEY_ENABLED, enabled).apply()
    }

    fun getString(context: Context, key: String, default: String): String =
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE)
            .getString(key, default) ?: default

    fun setString(context: Context, key: String, value: String) {
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE)
            .edit().putString(key, value).apply()
    }

    fun getBoolean(context: Context, key: String, default: Boolean): Boolean =
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE)
            .getBoolean(key, default)

    fun setBoolean(context: Context, key: String, value: Boolean) {
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE)
            .edit().putBoolean(key, value).apply()
    }

    fun getFloat(context: Context, key: String, default: Float): Float =
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE)
            .getFloat(key, default)

    fun setFloat(context: Context, key: String, value: Float) {
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE)
            .edit().putFloat(key, value).apply()
    }
}

/**
 * Floating Learning overlay + GBA DS screen positions.
 *
 * Game, Learning, second-screen mirror, label and ⇄ icon are always the
 * same children of one Layout; only measured sizes/positions change.
 * Switching composition structure would dispose the GLRetroView and
 * Alpha then throws "Game is not loaded" on rotation/toggle.
 *
 * GBA DS frame is stacked (second screen top, game bottom) and the core
 * has no left-right option, so positions are done with view crops:
 * Single = game half only, Up-Down = stock stacked frame,
 * Left-Right/Right-Left = game half cropped into one slot and the
 * second half mirrored (periodic frame capture) into the other slot.
 */
@Composable
fun ManabuSplit(
    systemId: String?,
    coreId: String? = null,
    captureFrame: ((Bitmap?) -> Unit) -> Unit = { it(null) },
    gameTitle: String = "",
    gameContent: @Composable () -> Unit,
) {
    val profile = remember(systemId) { ManabuProfiles.forSystem(systemId) }
    if (profile == null) {
        gameContent()
        return
    }

    val context = LocalContext.current
    var patchEnabled by remember(systemId) { mutableStateOf(ManabuPrefs.isEnabled(context)) }
    val stackedDual = coreId == "gba_ds"
    var learningShown by remember(systemId, coreId) {
        mutableStateOf(ManabuPrefs.getBoolean(context, "learning_visible", true))
    }
    var singleHack by remember {
        mutableStateOf(ManabuPrefs.getBoolean(context, "gba_ds_single_hack", false))
    }
    var widescreenHack by remember {
        mutableStateOf(ManabuPrefs.getBoolean(context, "gba_ds_widescreen_hack", false))
    }
    var screenPosition by remember(systemId, coreId) {
        mutableStateOf(ManabuPrefs.getString(context, "gba_ds_screen_position", "left_right"))
    }
    val showLearning = patchEnabled && learningShown
    var roiEditing by remember { mutableStateOf(false) }
    // Focus OCR rectangle, screen fractions, persisted. Always active.
    var roiX by remember { mutableFloatStateOf(ManabuPrefs.getFloat(context, "focus_x", 0.14f)) }
    var roiY by remember { mutableFloatStateOf(ManabuPrefs.getFloat(context, "focus_y", 0.45f)) }
    var roiW by remember { mutableFloatStateOf(ManabuPrefs.getFloat(context, "focus_w", 0.72f)) }
    var roiH by remember { mutableFloatStateOf(ManabuPrefs.getFloat(context, "focus_h", 0.50f)) }
    fun persistRoi() {
        ManabuPrefs.setFloat(context, "focus_x", roiX)
        ManabuPrefs.setFloat(context, "focus_y", roiY)
        ManabuPrefs.setFloat(context, "focus_w", roiW)
        ManabuPrefs.setFloat(context, "focus_h", roiH)
    }

    // Floating geometry as screen fractions, persisted.
    var fx by remember { mutableFloatStateOf(ManabuPrefs.getFloat(context, "float_x", 0.52f)) }
    var fy by remember { mutableFloatStateOf(ManabuPrefs.getFloat(context, "float_y", 0.08f)) }
    var fw by remember { mutableFloatStateOf(ManabuPrefs.getFloat(context, "float_w", 0.44f)) }
    var fh by remember { mutableFloatStateOf(ManabuPrefs.getFloat(context, "float_h", 0.62f)) }
    var screenW by remember { mutableStateOf(1) }
    var screenH by remember { mutableStateOf(1) }

    fun persistFloat() {
        ManabuPrefs.setFloat(context, "float_x", fx)
        ManabuPrefs.setFloat(context, "float_y", fy)
        ManabuPrefs.setFloat(context, "float_w", fw)
        ManabuPrefs.setFloat(context, "float_h", fh)
    }

    LaunchedEffect(Unit) {
        ManabuBridge.events.collect { event ->
            when (event) {
                "toggle_second" -> {
                    if (!patchEnabled) {
                        ManabuPrefs.setEnabled(context, true)
                        patchEnabled = true
                        learningShown = true
                    } else {
                        learningShown = !learningShown
                    }
                    screenPosition =
                        ManabuPrefs.getString(context, "gba_ds_screen_position", "left_right")
                }
                "screen_position" -> {
                    screenPosition =
                        ManabuPrefs.getString(context, "gba_ds_screen_position", "left_right")
                    singleHack = ManabuPrefs.getBoolean(context, "gba_ds_single_hack", false)
                    widescreenHack =
                        ManabuPrefs.getBoolean(context, "gba_ds_widescreen_hack", false)
                }
                "roi_edit" -> roiEditing = !roiEditing
                "toggle_learning" -> {
                    learningShown = ManabuPrefs.getBoolean(context, "learning_visible", true)
                    if (learningShown) {
                        ManabuPrefs.setEnabled(context, true)
                        patchEnabled = true
                    }
                }
            }
        }
    }

    // GBA DS halves mirror: drawn by ManabuMirrorLayer inside Alpha's
    // game screen, above the GL view but below the touch pads, so the
    // floating controller buttons always stay on top and no stock
    // stacked-frame strip can show behind the halves.
    val mirrorActive = stackedDual && (screenPosition != "up_down" || singleHack)
    LaunchedEffect(gameTitle, systemId) {
        ManabuBridge.gameTitle = gameTitle
        ManabuBridge.systemName = systemId.orEmpty()
    }
    LaunchedEffect(mirrorActive, screenPosition, singleHack, widescreenHack) {
        ManabuBridge.mirrorActive = mirrorActive
        ManabuBridge.mirrorMode = screenPosition
        ManabuBridge.mirrorSingleHack = singleHack
        ManabuBridge.mirrorWidescreen = widescreenHack
        ManabuBridge.mirrorAspect = profile.contentAspect
        if (!mirrorActive) {
            ManabuBridge.mirrorGame = null
            ManabuBridge.mirrorSecond = null
        }
    }
    LaunchedEffect(mirrorActive) {
        while (mirrorActive) {
            captureFrame { bmp ->
                if (bmp != null && bmp.height > 2) {
                    runCatching {
                        ManabuBridge.mirrorSecond =
                            Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height / 2)
                        ManabuBridge.mirrorGame = Bitmap.createBitmap(
                            bmp, 0, bmp.height / 2, bmp.width, bmp.height - bmp.height / 2,
                        )
                    }
                }
            }
            delay(200)
        }
    }

    Layout(
        modifier = Modifier.fillMaxSize().background(Color.Black),
        content = {
            Box(modifier = Modifier.fillMaxSize()) { gameContent() }
            // Placeholder: cover+mirrors live in ManabuMirrorLayer.
            Box(modifier = Modifier.fillMaxSize())
            Box(modifier = Modifier.fillMaxSize()) {
                LearningScreen(
                    profile = profile,
                    captureFrame = captureFrame,
                    onDisable = {
                        ManabuPrefs.setEnabled(context, false)
                        patchEnabled = false
                    },
                    onDrag = { drag ->
                        fx = (fx + drag.x / screenW).coerceIn(0f, 1f - fw)
                        fy = (fy + drag.y / screenH).coerceIn(0f, 1f - fh)
                    },
                    onResize = { drag ->
                        // Corner drag scales keeping the box aspect ratio.
                        val scale = 1f + drag.x / (fw * screenW).coerceAtLeast(1f)
                        fw = (fw * scale).coerceIn(0.22f, 1f - fx)
                        fh = (fh * scale).coerceIn(0.18f, 1f - fy)
                    },
                    heightFraction = fh,
                    boxWidthFraction = fw,
                    onHeightChange = { fh = it.coerceIn(0.18f, 0.95f) },
                    onPinch = { zoom ->
                        fw = (fw * zoom).coerceIn(0.22f, 1f - fx)
                        fh = (fh * zoom).coerceIn(0.22f, 1f - fy)
                    },
                    onGestureEnd = { persistFloat() },
                )
            }
            Box(modifier = Modifier.fillMaxSize())
            Box(modifier = Modifier.fillMaxSize())
            // Focus OCR rectangle: drag to move, corner to resize.
            Box(
                modifier = Modifier.fillMaxSize()
                    .border(2.dp, Color(0xFFFFD479))
                    .background(Color(0x22FFD479))
                    .pointerInput(Unit) {
                        detectDragGestures(
                            onDragEnd = { persistRoi() },
                            onDragCancel = { persistRoi() },
                        ) { change, drag ->
                            change.consume()
                            roiX = (roiX + drag.x / screenW).coerceIn(0f, 1f - roiW)
                            roiY = (roiY + drag.y / screenH).coerceIn(0f, 1f - roiH)
                        }
                    },
            ) {
                Text(
                    text = "AREA OCR - geser / tarik pojok",
                    color = Color(0xFFFFD479),
                    fontSize = 10.sp,
                    modifier = Modifier.align(Alignment.TopStart)
                        .background(Color(0xCC121E1A)).padding(4.dp),
                )
                Box(
                    modifier = Modifier.align(Alignment.BottomEnd).size(34.dp)
                        .background(Color(0xCCFFD479))
                        .pointerInput(Unit) {
                            detectDragGestures(
                                onDragEnd = { persistRoi() },
                                onDragCancel = { persistRoi() },
                            ) { change, drag ->
                                change.consume()
                                roiW = (roiW + drag.x / screenW).coerceIn(0.1f, 1f - roiX)
                                roiH = (roiH + drag.y / screenH).coerceIn(0.08f, 1f - roiY)
                            }
                        },
                    contentAlignment = Alignment.Center,
                ) { Text("⤡", color = Color.Black, fontSize = 16.sp) }
                Text(
                    text = "Selesai",
                    color = Color.Black,
                    fontSize = 11.sp,
                    modifier = Modifier.align(Alignment.TopEnd)
                        .background(Color(0xFFFFD479))
                        .clickable { roiEditing = false; persistRoi() }
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                )
            }
            Text(
                text = if (stackedDual) screenPosition.uppercase() else "SECONDARY",
                color = Color(0xB34CAF82),
                fontSize = 9.sp,
            )
            Box(
                modifier = Modifier.size(26.dp)
                    .background(Color(0xB31A2B25))
                    .border(1.dp, CalmAccent)
                    .clickable {
                        if (!patchEnabled) {
                            ManabuPrefs.setEnabled(context, true)
                            patchEnabled = true
                            learningShown = true
                        } else {
                            learningShown = !learningShown
                        }
                        screenPosition = ManabuPrefs.getString(
                            context, "gba_ds_screen_position", "left_right",
                        )
                    },
                contentAlignment = Alignment.Center,
            ) {
                Text(text = "⇄", color = CalmText, fontSize = 11.sp)
            }
        },
    ) { measurables, constraints ->
        val width = constraints.maxWidth
        val height = constraints.maxHeight
        screenW = width.coerceAtLeast(1)
        screenH = height.coerceAtLeast(1)

        val learnW = if (showLearning) (fw * width).toInt().coerceAtLeast(1) else 0
        val learnH = if (showLearning) (fh * height).toInt().coerceAtLeast(1) else 0
        val learnX = (fx * width).toInt().coerceIn(0, (width - learnW).coerceAtLeast(0))
        val learnY = (fy * height).toInt().coerceIn(0, (height - learnH).coerceAtLeast(0))

        val roiPxW = if (roiEditing) (roiW * width).toInt().coerceAtLeast(1) else 0
        val roiPxH = if (roiEditing) (roiH * height).toInt().coerceAtLeast(1) else 0
        val roiPxX = (roiX * width).toInt()
        val roiPxY = (roiY * height).toInt()

        val game = measurables[0].measure(Constraints.fixed(width, height))
        val cover = measurables[1].measure(Constraints.fixed(0, 0))
        val learning = measurables[2].measure(Constraints.fixed(learnW, learnH))
        val gameMirror = measurables[3].measure(Constraints.fixed(0, 0))
        val secondMirror = measurables[4].measure(Constraints.fixed(0, 0))
        val roi = measurables[5].measure(Constraints.fixed(roiPxW, roiPxH))
        val label = measurables[6].measure(Constraints(maxWidth = width, maxHeight = height))
        val icon = measurables[7].measure(Constraints(maxWidth = width, maxHeight = height))

        layout(width, height) {
            game.placeRelative(0, 0)
            cover.placeRelative(0, 0)
            gameMirror.placeRelative(0, 0)
            secondMirror.placeRelative(0, 0)
            roi.placeRelative(roiPxX, roiPxY)
            learning.placeRelative(learnX, learnY)
            label.placeRelative(8, 6)
            icon.placeRelative(width - icon.width - 8, height - icon.height - 8)
        }
    }
}

/**
 * GBA DS halves, hooked into Alpha's MobileGameScreen between the GL
 * view and the touch pads: full black cover kills every stray strip
 * of the stock stacked frame, halves sit side by side (or single),
 * and Alpha's floating controller buttons draw on top of this.
 */
@Composable
fun ManabuMirrorLayer() {
    if (!ManabuBridge.mirrorActive) return
    val aspect = ManabuBridge.mirrorAspect
    val mode = ManabuBridge.mirrorMode
    androidx.compose.foundation.layout.BoxWithConstraints(
        modifier = Modifier.fillMaxSize().background(Color.Black),
    ) {
        val width = constraints.maxWidth
        val height = constraints.maxHeight
        val density = androidx.compose.ui.platform.LocalDensity.current
        val rects = mutableListOf<Triple<Bitmap?, IntArray, String>>()
        if (mode == "single" || ManabuBridge.mirrorSingleHack) {
            var h = height
            var w = (h * aspect).toInt()
            if (w > width) { w = width; h = (w / aspect).toInt() }
            rects += Triple(
                ManabuBridge.mirrorGame,
                intArrayOf((width - w) / 2, (height - h) / 2, w, h), "Game screen",
            )
        } else {
            var w = (width * 0.44f).toInt()
            var h = (w / aspect).toInt()
            if (h > height - 16) { h = height - 16; w = (h * aspect).toInt() }
            val y = (height - h) / 2
            val leftX: Int
            val rightX: Int
            if (ManabuBridge.mirrorWidescreen) {
                leftX = 0; rightX = width - w
            } else {
                val totalW = w * 2 + 12
                leftX = (width - totalW) / 2; rightX = leftX + w + 12
            }
            val gameX = if (mode == "right_left") rightX else leftX
            val secondX = if (mode == "right_left") leftX else rightX
            rects += Triple(ManabuBridge.mirrorGame, intArrayOf(gameX, y, w, h), "Game screen")
            rects += Triple(
                ManabuBridge.mirrorSecond, intArrayOf(secondX, y, w, h), "Second screen",
            )
        }
        rects.forEach { (bmp, r, desc) ->
            if (bmp != null && r[2] > 0 && r[3] > 0) {
                Image(
                    bitmap = bmp.asImageBitmap(),
                    contentDescription = desc,
                    contentScale = ContentScale.FillBounds,
                    modifier = Modifier
                        .offset(
                            x = with(density) { r[0].toDp() },
                            y = with(density) { r[1].toDp() },
                        )
                        .size(
                            width = with(density) { r[2].toDp() },
                            height = with(density) { r[3].toDp() },
                        ),
                )
            }
        }
    }
}
