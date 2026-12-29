package id.manabupatch

import android.content.Context
import android.content.res.Configuration
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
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
 * The single hook point into AlphaLemuroid's game screen.
 *
 * Game, Learning and the re-open button are always the same three children
 * of one Layout; only their measured sizes change. This matters: switching
 * composition structure (Row <-> Column, or dropping the game branch) makes
 * Compose dispose the GLRetroView AndroidView and recreate it, and
 * AlphaLemuroid then throws "Game is not loaded" on rotation/toggle.
 * Keeping node identity stable lets the core surface survive.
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
    var enabled by remember(systemId) { mutableStateOf(ManabuPrefs.isEnabled(context)) }
    val landscape =
        LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE

    Layout(
        modifier = Modifier.fillMaxSize().background(Color.Black),
        content = {
            Box(modifier = Modifier.fillMaxSize()) { gameContent() }
            Box(modifier = Modifier.fillMaxSize()) {
                LearningScreen(
                    profile = profile,
                    onDisable = {
                        ManabuPrefs.setEnabled(context, false)
                        enabled = false
                    },
                )
            }
            Box(modifier = Modifier.padding(8.dp)) {
                Button(
                    onClick = {
                        ManabuPrefs.setEnabled(context, true)
                        enabled = true
                    },
                ) {
                    Text(text = "Manabu", fontSize = 11.sp)
                }
            }
        },
    ) { measurables, constraints ->
        val width = constraints.maxWidth
        val height = constraints.maxHeight
        val gameConstraints: Constraints
        val learningConstraints: Constraints
        val learningX: Int
        val learningY: Int
        when {
            !enabled -> {
                gameConstraints = Constraints.fixed(width, height)
                learningConstraints = Constraints.fixed(0, 0)
                learningX = width
                learningY = 0
            }
            landscape -> {
                val half = width / 2
                gameConstraints = Constraints.fixed(half, height)
                learningConstraints = Constraints.fixed(width - half, height)
                learningX = half
                learningY = 0
            }
            else -> {
                val gameHeight = height * 55 / 100
                gameConstraints = Constraints.fixed(width, gameHeight)
                learningConstraints = Constraints.fixed(width, height - gameHeight)
                learningX = 0
                learningY = gameHeight
            }
        }
        val game = measurables[0].measure(gameConstraints)
        val learning = measurables[1].measure(learningConstraints)
        val button =
            measurables[2].measure(
                if (enabled) {
                    Constraints.fixed(0, 0)
                } else {
                    Constraints(maxWidth = width, maxHeight = height)
                },
            )
        layout(width, height) {
            game.placeRelative(0, 0)
            learning.placeRelative(learningX, learningY)
            if (!enabled) {
                button.placeRelative(width - button.width, 0)
            }
        }
    }
}
