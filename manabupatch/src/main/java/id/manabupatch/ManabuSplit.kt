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
            }
        }
    }

    // Second-screen mirror for GBA DS left/right modes (top half capture).
    val mirrorActive = stackedDual && !showLearning &&
        (screenPosition == "left_right" || screenPosition == "right_left")
    var mirrorBitmap by remember { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(mirrorActive) {
        while (mirrorActive) {
            captureFrame { bmp ->
                if (bmp != null && bmp.height > 2) {
                    runCatching {
                        mirrorBitmap =
                            Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height / 2)
                    }
                }
            }
            delay(400)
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
                        fw = (fw + drag.x / screenW).coerceIn(0.22f, 1f - fx)
                        fh = (fh + drag.y / screenH).coerceIn(0.22f, 1f - fy)
                    },
                    onPinch = { zoom ->
                        fw = (fw * zoom).coerceIn(0.22f, 1f - fx)
                        fh = (fh * zoom).coerceIn(0.22f, 1f - fy)
                    },
                    onGestureEnd = { persistFloat() },
                )
            }
            Box(modifier = Modifier.fillMaxSize().background(Color.Black)) {
                mirrorBitmap?.let { bmp ->
                    Image(
                        bitmap = bmp.asImageBitmap(),
                        contentDescription = "Second screen",
                        contentScale = ContentScale.FillBounds,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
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

        // One GBA screen content rect fitted in a half-screen slot.
        val aspect = profile.contentAspect
        val slotW = width / 2
        var contentW = slotW - 32
        var contentH = (contentW / aspect).toInt()
        if (contentH > height - 32) {
            contentH = height - 32
            contentW = (contentH * aspect).toInt()
        }
        val leftX = (slotW - contentW) / 2
        val rightX = slotW + (slotW - contentW) / 2
        val centerY = (height - contentH) / 2

        var gameX = 0
        var gameY = 0
        var gameW = width
        var gameH = height
        var mirrorX = 0
        var mirrorY = 0
        var mirrorW = 0
        var mirrorH = 0
        if (stackedDual) {
            when (screenPosition) {
                "single" -> {
                    // Game half only, centered and as large as fits.
                    var w = width - 32
                    var h = (w / aspect).toInt()
                    if (h > height - 32) { h = height - 32; w = (h * aspect).toInt() }
                    gameW = w; gameH = h * 2
                    gameX = (width - w) / 2; gameY = (height - h) / 2 - h
                }
                "up_down" -> Unit // stock stacked frame, full view
                "right_left" -> {
                    gameW = contentW; gameH = contentH * 2
                    gameX = rightX; gameY = centerY - contentH
                    if (mirrorActive) {
                        mirrorX = leftX; mirrorY = centerY
                        mirrorW = contentW; mirrorH = contentH
                    }
                }
                else -> { // left_right
                    gameW = contentW; gameH = contentH * 2
                    gameX = leftX; gameY = centerY - contentH
                    if (mirrorActive) {
                        mirrorX = rightX; mirrorY = centerY
                        mirrorW = contentW; mirrorH = contentH
                    }
                }
            }
        }

        val learnW = if (showLearning) (fw * width).toInt().coerceAtLeast(1) else 0
        val learnH = if (showLearning) (fh * height).toInt().coerceAtLeast(1) else 0
        val learnX = (fx * width).toInt().coerceIn(0, (width - learnW).coerceAtLeast(0))
        val learnY = (fy * height).toInt().coerceIn(0, (height - learnH).coerceAtLeast(0))

        val game = measurables[0].measure(Constraints.fixed(gameW, gameH))
        val learning = measurables[1].measure(Constraints.fixed(learnW, learnH))
        val mirror = measurables[2].measure(Constraints.fixed(mirrorW, mirrorH))
        val label = measurables[3].measure(Constraints(maxWidth = width, maxHeight = height))
        val icon = measurables[4].measure(Constraints(maxWidth = width, maxHeight = height))

        layout(width, height) {
            game.placeRelative(gameX, gameY)
            mirror.placeRelative(mirrorX, mirrorY)
            learning.placeRelative(learnX, learnY)
            label.placeRelative(8, 6)
            icon.placeRelative(width - icon.width - 8, height - icon.height - 8)
        }
    }
}
