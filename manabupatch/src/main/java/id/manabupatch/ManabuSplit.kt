package id.manabupatch

import android.content.Context
import android.content.res.Configuration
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
    // Dual: start on the real bottom screen. Single: start on Learning.
    var learningShown by remember(systemId) {
        mutableStateOf(!profile.coreHasSecondScreen)
    }
    val landscape =
        LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
    val sideBySide = profile.coreHasSecondScreen || landscape
    val showLearning = patchEnabled && learningShown

    Layout(
        modifier = Modifier.fillMaxSize().background(Color.Black),
        content = {
            Box(modifier = Modifier.fillMaxSize()) { gameContent() }
            Box(modifier = Modifier.fillMaxSize()) {
                LearningScreen(
                    profile = profile,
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
                        .size(22.dp)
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

        val gameConstraints =
            when {
                profile.coreHasSecondScreen || !showLearning ->
                    Constraints.fixed(width, height)
                sideBySide -> Constraints.fixed(secX, height)
                else -> Constraints.fixed(width, secY)
            }
        val learningConstraints =
            if (showLearning) {
                Constraints.fixed(secW, secH)
            } else {
                Constraints.fixed(0, 0)
            }

        val game = measurables[0].measure(gameConstraints)
        val learning = measurables[1].measure(learningConstraints)
        val label = measurables[2].measure(Constraints(maxWidth = secW, maxHeight = secH))
        val icon = measurables[3].measure(Constraints(maxWidth = secW, maxHeight = secH))

        layout(width, height) {
            game.placeRelative(0, 0)
            learning.placeRelative(secX, secY)
            label.placeRelative(secX, secY)
            icon.placeRelative(
                secX + secW - icon.width - 4,
                secY + secH - icon.height - 4,
            )
        }
    }
}
