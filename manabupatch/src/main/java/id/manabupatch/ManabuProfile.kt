package id.manabupatch

/**
 * ManabuPatch screen profile per system.
 *
 * Libretro cores output one combined frame, so the frontend cannot ask the
 * core where the second screen is. ManabuPatch therefore keeps a registry:
 * known systems get a split layout with a Learning slot, unknown systems
 * disable the patch and the game runs exactly like stock AlphaLemuroid.
 */
enum class ManabuLayout {
    /** Game in Primary, Learning in Secondary (single-screen systems). */
    GAME_PLUS_LEARNING,

    /** Dual-screen system: game screens in Primary, Learning in Secondary.
     *  True top/bottom crop into separate slots comes in a later milestone. */
    DUAL_PLUS_LEARNING,
}

data class ManabuProfile(
    val systemId: String,
    val layout: ManabuLayout,
    /** True when the core itself renders a second screen (NDS/3DS, GBA-DS core). */
    val coreHasSecondScreen: Boolean,
    /** Aspect ratio (w/h) of one screen's content, for slot content sizing. */
    val contentAspect: Float,
)

object ManabuProfiles {
    private val profiles =
        mapOf(
            // GBA: stock core is mGBA (single screen); the gba-ds core adds a
            // second screen and is registered separately.
            "gba" to ManabuProfile("gba", ManabuLayout.GAME_PLUS_LEARNING, false, 240f / 160f),
            "gb" to ManabuProfile("gb", ManabuLayout.GAME_PLUS_LEARNING, false, 160f / 144f),
            "gbc" to ManabuProfile("gbc", ManabuLayout.GAME_PLUS_LEARNING, false, 160f / 144f),
            "nds" to ManabuProfile("nds", ManabuLayout.DUAL_PLUS_LEARNING, true, 256f / 192f),
            "3ds" to ManabuProfile("3ds", ManabuLayout.DUAL_PLUS_LEARNING, true, 320f / 240f),
            "psp" to ManabuProfile("psp", ManabuLayout.GAME_PLUS_LEARNING, false, 480f / 272f),
            "psvita" to ManabuProfile("psvita", ManabuLayout.GAME_PLUS_LEARNING, false, 960f / 544f),
            "vita" to ManabuProfile("vita", ManabuLayout.GAME_PLUS_LEARNING, false, 960f / 544f),
        )

    /** Null means: patch stays off, game runs stock. Never blocks boot. */
    fun forSystem(systemId: String?): ManabuProfile? =
        systemId?.lowercase()?.let { profiles[it] }
}
