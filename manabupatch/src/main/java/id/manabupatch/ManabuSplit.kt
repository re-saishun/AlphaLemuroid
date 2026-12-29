package id.manabupatch

import android.content.Context
import android.content.res.Configuration
import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** ManabuPatch preferences, kept in its own file so upstream prefs stay untouched. */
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
}

/**
 * Primary / Secondary slot model, same concept as ManandEmu.
 *
 * Dual-screen systems (NDS, 3DS): the core is forced to a left/right frame
 * layout, so the top screen lands exactly in the Primary slot and the
 * bottom screen exactly in the Secondary slot. Learning occupies the
 * Secondary slot itself, replacing the bottom screen; the tiny change icon
 * in the Secondary slot's bottom-right corner swaps bottom screen and
 * Learning back and forth. Primary never changes.
 *
 * Single-screen systems (GBA and friends): game in Primary, Learning in
 * Secondary; the change icon hides/shows Learning.
 *
 * Game, Learning, label and icon are always the same children of one
 * Layout; only measured sizes change. Switching composition structure
 * would dispose the GLRetroView AndroidView and AlphaLemuroid then throws
 * "Game is not loaded" on rotation/toggle.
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
    var patchEnabled by remember(systemId) {
        mutableStateOf(ManabuPrefs.isEnabled(context))
    }
    // The gba-ds core renders a stacked dual frame (second screen on top,
    // game below), so GBA with that core is a dual system too.
    val stackedDual = coreId == "gba_ds"
    val dual = profile.coreHasSecondScreen || stackedDual
    // Dual: start on the real second screen. Single + GBA DS: Learning,
    // so GBA is always left/right (game | Learning), never stacked.
    var learningShown by remember(systemId, coreId) {
        mutableStateOf(!dual || stackedDual)
    }
    val landscape =
        LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
    val sideBySide = dual || landscape || profile.systemId == "gba"
    // Follow Alpha's Display settings (aspect ratio mode + alignment).
    val displayPrefs = remember(context) {
        runCatching {
            context.getSharedPreferences("harmony_options", Context.MODE_PRIVATE)
        }.getOrNull()
    }
    val aspectMode = displayPrefs?.getString("aspect_ratio_mode", "original") ?: "original"
    val viewportAlignment =
        displayPrefs?.getString("viewport_alignment", "center") ?: "center"
    val showLearning = patchEnabled && learningShown

    androidx.compose.runtime.LaunchedEffect(Unit) {
        ManabuBridge.events.collect { event ->
            if (event == "toggle_second") {
                if (!patchEnabled) {
                    ManabuPrefs.setEnabled(context, true)
                    patchEnabled = true
                    learningShown = true
                } else {
                    learningShown = !learningShown
                }
            }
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
                )
            }
            Text(
                text = "SECONDARY",
                color = Color(0xB381C784),
                fontSize = 9.sp,
                fontFamily = FontFamily.Monospace,
                modifier = Modifier.padding(start = 6.dp, top = 4.dp),
            )
            Box(
                modifier =
                    Modifier
                        .size(26.dp)
                        .background(Color(0xB31B5E20))
                        .border(1.dp, Color(0xFF66BB6A))
                        .clickable {
                            if (!patchEnabled) {
                                ManabuPrefs.setEnabled(context, true)
                                patchEnabled = true
                                learningShown = true
                            } else {
                                learningShown = !learningShown
                            }
                        },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "⇄",
                    color = Color(0xFFE8F5E9),
                    fontSize = 11.sp,
                    fontFamily = FontFamily.Monospace,
                )
            }
        },
    ) { measurables, constraints ->
        val width = constraints.maxWidth
        val height = constraints.maxHeight

        // Secondary slot rectangle.
        val secX: Int
        val secY: Int
        val secW: Int
        val secH: Int
        if (sideBySide) {
            secX = width / 2
            secY = 0
            secW = width - secX
            secH = height
        } else {
            secX = 0
            secY = height * 55 / 100
            secW = width
            secH = height - secY
        }

        // Content rectangle follows the Display menu: aspect ratio mode
        // (original / 4:3 / 16:9 / stretch) fitted inside the slot with a
        // margin, aligned like the game viewport. Never full-slot.
        val margin = 24 // px, keeps a visible frame around Learning
        val availW = (secW - margin * 2).coerceAtLeast(1)
        val availH = (secH - margin * 2).coerceAtLeast(1)
        val aspect =
            when (aspectMode) {
                "4_3" -> 4f / 3f
                "16_9" -> 16f / 9f
                "stretch" -> availW.toFloat() / availH.toFloat()
                else -> profile.contentAspect
            }
        var contentW = availW
        var contentH = (availW / aspect).toInt()
        if (contentH > availH) {
            contentH = availH
            contentW = (availH * aspect).toInt()
        }
        val contentX = secX + (secW - contentW) / 2
        val contentY =
            secY +
                when (viewportAlignment) {
                    "top" -> margin
                    "bottom" -> secH - margin - contentH
                    else -> (secH - contentH) / 2
                }
        // Primary content rectangle mirrors Secondary's size/margins.
        val primContentX =
            if (sideBySide) (secX - contentW) / 2 else contentX
        val primContentY =
            if (sideBySide) contentY else (secY - contentH) / 2

        val gameConstraints: Constraints
        var gameX = 0
        var gameY = 0
        when {
            stackedDual && showLearning -> {
                // Frame is second screen (top) + game (bottom), stacked.
                // Size it to the content width and shift up so the game half
                // lands exactly in the Primary content rectangle; Learning
                // takes the Secondary content rectangle. No third screen.
                gameConstraints = Constraints.fixed(contentW, contentH * 2)
                gameX = primContentX
                gameY = primContentY - contentH
            }
            dual || !showLearning ->
                gameConstraints = Constraints.fixed(width, height)
            sideBySide -> gameConstraints = Constraints.fixed(secX, height)
            else -> gameConstraints = Constraints.fixed(width, secY)
        }
        val learningConstraints =
            if (showLearning) {
                Constraints.fixed(contentW, contentH)
            } else {
                Constraints.fixed(0, 0)
            }

        val game = measurables[0].measure(gameConstraints)
        val learning = measurables[1].measure(learningConstraints)
        val label = measurables[2].measure(Constraints(maxWidth = contentW, maxHeight = contentH))
        val icon = measurables[3].measure(Constraints(maxWidth = contentW, maxHeight = contentH))

        layout(width, height) {
            game.placeRelative(gameX, gameY)
            learning.placeRelative(contentX, contentY)
            label.placeRelative(contentX, contentY)
            icon.placeRelative(
                contentX + contentW - icon.width - 4,
                contentY + contentH - icon.height - 4,
            )
        }
    }
}
