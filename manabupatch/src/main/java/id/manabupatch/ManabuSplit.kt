package id.manabupatch

import android.content.Context
import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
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
    var learningShown by remember(systemId, coreId) { mutableStateOf(true) }
    var screenPosition by remember(systemId, coreId) {
        mutableStateOf(ManabuPrefs.getString(context, "gba_ds_screen_position", "left_right"))
    }
    val showLearning = patchEnabled && learningShown
    var roiShown by remember {
        mutableStateOf(ManabuPrefs.getBoolean(context, "roi_overlay_show", false))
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
                "screen_position" ->
                    screenPosition =
                        ManabuPrefs.getString(context, "gba_ds_screen_position", "left_right")
                "roi_overlay" ->
                    roiShown = ManabuPrefs.getBoolean(context, "roi_overlay_show", false)
            }
        }
    }

    // GBA DS halves mirror: the GL view cannot be cropped without
    // displacing Alpha's floating touch controls, so the game view
    // stays full-screen (controls float over it) and both frame
    // halves are shown as capture mirrors for non-Up-Down modes.
    val mirrorActive = stackedDual && screenPosition != "up_down"
    var secondBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var gameBitmap by remember { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(mirrorActive) {
        while (mirrorActive) {
            captureFrame { bmp ->
                if (bmp != null && bmp.height > 2) {
                    runCatching {
                        secondBitmap =
                            Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height / 2)
                        gameBitmap = Bitmap.createBitmap(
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
                    onHeightChange = { fh = it.coerceIn(0.18f, 0.95f) },
                    onPinch = { zoom ->
                        fw = (fw * zoom).coerceIn(0.22f, 1f - fx)
                        fh = (fh * zoom).coerceIn(0.22f, 1f - fy)
                    },
                    onGestureEnd = { persistFloat() },
                )
            }
            Box(modifier = Modifier.fillMaxSize().background(Color.Black)) {
                gameBitmap?.let { bmp ->
                    Image(
                        bitmap = bmp.asImageBitmap(),
                        contentDescription = "Game screen",
                        contentScale = ContentScale.FillBounds,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
            Box(modifier = Modifier.fillMaxSize().background(Color.Black)) {
                secondBitmap?.let { bmp ->
                    Image(
                        bitmap = bmp.asImageBitmap(),
                        contentDescription = "Second screen",
                        contentScale = ContentScale.FillBounds,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
            // OCR ROI outline over the primary game area.
            Box(
                modifier = Modifier.fillMaxSize()
                    .border(2.dp, Color(0xFFFFD479)),
            ) {
                Text(
                    text = "AREA OCR",
                    color = Color(0xFFFFD479),
                    fontSize = 10.sp,
                    modifier = Modifier.align(Alignment.TopStart),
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

        // Game view always full-screen: Alpha touch buttons float over
        // the game in every mode, never displaced onto black.
        val aspect = profile.contentAspect
        var gameMirrorW = 0
        var gameMirrorH = 0
        var gameMirrorX = 0
        var gameMirrorY = 0
        var secondW = 0
        var secondH = 0
        var secondX = 0
        var secondY = 0
        if (mirrorActive) {
            if (screenPosition == "single") {
                var w = (width * 0.72f).toInt()
                var h = (w / aspect).toInt()
                if (h > height - 32) { h = height - 32; w = (h * aspect).toInt() }
                gameMirrorW = w; gameMirrorH = h
                gameMirrorX = (width - w) / 2; gameMirrorY = (height - h) / 2
            } else {
                // Two halves side by side in the center, pads stay visible.
                var w = (width * 0.36f).toInt()
                var h = (w / aspect).toInt()
                if (h > height - 32) { h = height - 32; w = (h * aspect).toInt() }
                val totalW = w * 2 + 12
                val startX = (width - totalW) / 2
                val y = (height - h) / 2
                if (screenPosition == "right_left") {
                    secondX = startX; gameMirrorX = startX + w + 12
                } else {
                    gameMirrorX = startX; secondX = startX + w + 12
                }
                gameMirrorW = w; gameMirrorH = h; gameMirrorY = y
                secondW = w; secondH = h; secondY = y
            }
        }

        val learnW = if (showLearning) (fw * width).toInt().coerceAtLeast(1) else 0
        val learnH = if (showLearning) (fh * height).toInt().coerceAtLeast(1) else 0
        val learnX = (fx * width).toInt().coerceIn(0, (width - learnW).coerceAtLeast(0))
        val learnY = (fy * height).toInt().coerceIn(0, (height - learnH).coerceAtLeast(0))

        // ROI outline: focus mode = lower 55% of primary area.
        val focusRoi = ManabuPrefs.getBoolean(context, "ocr_focus_roi", true)
        val roiW = if (roiShown) (width * 0.72f).toInt() else 0
        val roiFullH = (roiW / aspect).toInt().coerceAtMost(height - 32)
        val roiH = if (roiShown) {
            if (focusRoi) (roiFullH * 0.55f).toInt() else roiFullH
        } else {
            0
        }
        val roiX = (width - roiW) / 2
        val roiY = (height - roiFullH) / 2 + (roiFullH - roiH)

        val game = measurables[0].measure(Constraints.fixed(width, height))
        val learning = measurables[1].measure(Constraints.fixed(learnW, learnH))
        val gameMirror = measurables[2].measure(Constraints.fixed(gameMirrorW, gameMirrorH))
        val secondMirror = measurables[3].measure(Constraints.fixed(secondW, secondH))
        val roi = measurables[4].measure(Constraints.fixed(roiW, roiH))
        val label = measurables[5].measure(Constraints(maxWidth = width, maxHeight = height))
        val icon = measurables[6].measure(Constraints(maxWidth = width, maxHeight = height))

        layout(width, height) {
            game.placeRelative(0, 0)
            gameMirror.placeRelative(gameMirrorX, gameMirrorY)
            secondMirror.placeRelative(secondX, secondY)
            roi.placeRelative(roiX, roiY)
            learning.placeRelative(learnX, learnY)
            label.placeRelative(8, 6)
            icon.placeRelative(width - icon.width - 8, height - icon.height - 8)
        }
    }
}
