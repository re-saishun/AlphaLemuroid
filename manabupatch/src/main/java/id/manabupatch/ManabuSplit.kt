package id.manabupatch

import android.content.Context
import android.content.res.Configuration
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext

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
 * Supported system + patch enabled: game and Learning share the screen
 * side by side (landscape) or stacked (portrait), each in its own slot.
 * Anything else: the game content is rendered untouched, stock behaviour.
 */
@Composable
fun ManabuSplit(
    systemId: String?,
    gameContent: @Composable () -> Unit,
) {
    val context = LocalContext.current
    var enabled by remember(systemId) { mutableStateOf(ManabuPrefs.isEnabled(context)) }
    val profile = remember(systemId) { ManabuProfiles.forSystem(systemId) }

    if (profile == null || !enabled) {
        gameContent()
        return
    }

    val landscape =
        LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE

    val learning: @Composable () -> Unit = {
        LearningScreen(
            profile = profile,
            onDisable = {
                ManabuPrefs.setEnabled(context, false)
                enabled = false
            },
        )
    }

    if (landscape) {
        Row(modifier = Modifier.fillMaxSize().background(Color.Black)) {
            Box(modifier = Modifier.weight(1f).fillMaxSize()) { gameContent() }
            Box(modifier = Modifier.weight(1f).fillMaxSize()) { learning() }
        }
    } else {
        Column(modifier = Modifier.fillMaxSize().background(Color.Black)) {
            Box(modifier = Modifier.weight(1f).fillMaxSize()) { gameContent() }
            Box(modifier = Modifier.weight(1f).fillMaxSize()) { learning() }
        }
    }
}
