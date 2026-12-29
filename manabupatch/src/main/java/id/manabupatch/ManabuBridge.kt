package id.manabupatch

import android.content.Context
import android.graphics.Bitmap
import android.view.KeyEvent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow

/**
 * Bridge between AlphaLemuroid hooks (input) and ManabuPatch UI.
 * Hotkey combos are configured per core in Patch > Learning screen.
 */
object ManabuBridge {
    private val _events = MutableSharedFlow<String>(extraBufferCapacity = 16)
    val events: SharedFlow<String> = _events

    fun emit(event: String) { _events.tryEmit(event) }

    // Current game info for the AI prompt, set by the game-screen hook.
    var gameTitle: String = ""
    var systemName: String = ""
    var lastOfflineText: String = ""

    // GBA DS mirror state, drawn by ManabuMirrorLayer inside Alpha's
    // game screen (above the GL view, below the touch pads) so the
    // floating controller buttons always render on top.
    var mirrorActive by mutableStateOf(false)
    var mirrorMode by mutableStateOf("left_right")
    var mirrorSingleHack by mutableStateOf(false)
    var mirrorWidescreen by mutableStateOf(false)
    var mirrorAspect by mutableStateOf(1.5f)
    var mirrorGame by mutableStateOf<Bitmap?>(null)
    var mirrorSecond by mutableStateOf<Bitmap?>(null)

    private val pressed = mutableSetOf<Int>()

    private val KEY_CODES =
        mapOf(
            "L1" to KeyEvent.KEYCODE_BUTTON_L1,
            "L2" to KeyEvent.KEYCODE_BUTTON_L2,
            "R1" to KeyEvent.KEYCODE_BUTTON_R1,
            "R2" to KeyEvent.KEYCODE_BUTTON_R2,
            "Select" to KeyEvent.KEYCODE_BUTTON_SELECT,
            "A" to KeyEvent.KEYCODE_BUTTON_A,
            "B" to KeyEvent.KEYCODE_BUTTON_B,
            "Up" to KeyEvent.KEYCODE_DPAD_UP,
            "Down" to KeyEvent.KEYCODE_DPAD_DOWN,
        )

    private val ACTIONS =
        listOf("toggle_second", "scan", "cursor_up", "cursor_down", "confirm")

    private fun defaultCombo(action: String): String =
        when (action) {
            "toggle_second" -> "L1"
            "scan" -> "L1+A"
            "cursor_up" -> "L1+Up"
            "cursor_down" -> "L1+Down"
            else -> "L1+A"
        }

    /**
     * Feed one button event. Returns true when a hotkey combo fired and the
     * event should be swallowed instead of reaching the game.
     */
    fun onButton(
        context: Context,
        coreId: String?,
        keyCode: Int,
        isPressed: Boolean,
    ): Boolean {
        if (!ManabuPrefs.isEnabled(context)) return false
        if (isPressed) {
            pressed.add(keyCode)
        } else {
            pressed.remove(keyCode)
            return false
        }
        val core = coreId ?: return false
        // Longest combos first so L1+A wins over plain L1.
        val combos =
            ACTIONS.map { action ->
                action to ManabuPrefs.getString(
                    context,
                    "hotkey_${core}_$action",
                    ManabuPrefs.getString(
                        context,
                        "hotkey_umum_$action",
                        defaultCombo(action),
                    ),
                )
            }.sortedByDescending { it.second.count { c -> c == '+' } }
        for ((action, combo) in combos) {
            val codes = combo.split("+").mapNotNull { KEY_CODES[it.trim()] }
            if (codes.isNotEmpty() && pressed.containsAll(codes) && keyCode in codes) {
                _events.tryEmit(action)
                return true
            }
        }
        return false
    }
}
