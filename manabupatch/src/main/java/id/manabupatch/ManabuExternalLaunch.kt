package id.manabupatch

import android.content.Intent
import android.net.Uri
import java.io.File

/**
 * ManabuPatch: terima panggilan dari frontend emulator lain
 * (Daijisho, ES-DE, RetroArch-style launcher, dll).
 *
 * Konvensi yang diterima:
 * - ACTION_VIEW dengan data file:// atau content:// ke file ROM
 * - action khusus id.manabupatch.action.LAUNCH_GAME
 * - extras path ROM: ROM/rom/romPath/path/file/uri/gamePath (String atau Uri)
 * - extras sistem: system/platform/core/emulator
 */
object ManabuExternalLaunch {
    const val ACTION_LAUNCH_GAME = "id.manabupatch.action.LAUNCH_GAME"

    private val ROM_KEYS = listOf("ROM", "rom", "romPath", "PATH", "path", "filePath", "file", "uri", "gamePath")
    private val SYSTEM_KEYS = listOf("system", "platform", "core", "emulator")

    sealed interface Result {
        /** Shortcut lama Alpha: lemuroid://<pkg>/play-game/id/<gameId> */
        data class Shortcut(val gameId: Int) : Result

        /** ROM dari frontend: uri/path + systemId dbname (boleh null). */
        data class Rom(val uri: Uri, val systemId: String?) : Result

        data object Unknown : Result
    }

    fun parse(intent: Intent?): Result {
        if (intent == null) return Result.Unknown
        val data = intent.data
        if (data?.scheme == "lemuroid") {
            val id = data.pathSegments?.lastOrNull()?.toIntOrNull()
            return if (id != null) Result.Shortcut(id) else Result.Unknown
        }
        val systemId = SYSTEM_KEYS.firstNotNullOfOrNull { key ->
            intent.getStringExtra(key)?.let { mapSystem(it) }
        }
        // 1) extras path ROM (Daijisho: --es ROM /path; ES-DE mirip)
        for (key in ROM_KEYS) {
            val extra = intent.extras?.get(key) ?: continue
            val uri = when (extra) {
                is Uri -> extra
                is String -> stringToUri(extra)
                else -> null
            }
            if (uri != null) return Result.Rom(uri, systemId)
        }
        // 2) data URI ACTION_VIEW file:// atau content://
        if (data != null && (data.scheme == "file" || data.scheme == "content")) {
            return Result.Rom(data, systemId)
        }
        return Result.Unknown
    }

    private fun stringToUri(value: String): Uri? {
        val v = value.trim()
        if (v.isEmpty()) return null
        return when {
            v.startsWith("content://") || v.startsWith("file://") -> Uri.parse(v)
            v.startsWith("/") -> Uri.fromFile(File(v))
            else -> null
        }
    }

    /** Nama sistem/core dari frontend -> SystemID dbname Alpha. */
    // Semua SystemID dbname Alpha (46 sistem) diterima apa adanya.
    private val ALL_DB_NAMES = setOf(
        "nes", "snes", "md", "gb", "gbc", "gba", "n64", "sms", "psp", "nds",
        "gg", "atari2600", "psx", "fbneo", "mame2003plus", "pce", "lynx",
        "atari7800", "scd", "ngp", "ngc", "ws", "wsc", "dos", "3ds", "32x",
        "sg1000", "sgx", "vb", "pokemini", "vectrex", "dreamcast", "saturn",
        "coleco", "atari5200", "3do", "atarijaguar", "atari800", "pcecd",
        "msx", "msx2", "gc", "wii", "psvita", "ps2", "j2me",
    )

    fun mapSystem(raw: String): String? {
        val s = raw.lowercase().replace(Regex("[^a-z0-9]"), "")
        if (s in ALL_DB_NAMES) return s
        return when (s) {
            "gba", "gameboyadvance", "nintendogameboyadvance", "mgba", "gbads" -> "gba"
            "gb", "gameboy", "nintendogameboy" -> "gb"
            "gbc", "gameboycolor", "nintendogameboycolor" -> "gbc"
            "nds", "ds", "nintendods", "melonds", "desmume" -> "nds"
            "3ds", "nintendo3ds", "azahar", "citra" -> "3ds"
            "psp", "playstationportable", "ppsspp" -> "psp"
            "psvita", "vita", "playstationvita", "vita3k" -> "psvita"
            "nes", "famicom", "nintendoentertainmentsystem" -> "nes"
            "snes", "superfamicom", "supernintendo" -> "snes"
            "n64", "nintendo64" -> "n64"
            "psx", "ps1", "playstation", "playstation1" -> "psx"
            "ps2", "playstation2" -> "ps2"
            "md", "genesis", "megadrive", "segagenesis", "segamegadrive" -> "md"
            "sms", "mastersystem", "segamastersystem" -> "sms"
            "gg", "gamegear", "segagamegear" -> "gg"
            "dreamcast", "dc", "segadreamcast" -> "dreamcast"
            "saturn", "segasaturn" -> "saturn"
            "ngc", "gc", "gamecube", "nintendogamecube" -> "gc"
            "wii", "nintendowii" -> "wii"
            "pce", "pcengine", "turbografx16" -> "pce"
            "lynx", "atarilynx" -> "lynx"
            "ws", "wonderswan" -> "ws"
            "wsc", "wonderswancolor" -> "wsc"
            "ngp", "neogeopocket" -> "ngp"
            "vb", "virtualboy" -> "vb"
            "dos", "msdos" -> "dos"
            "msx" -> "msx"
            "msx2" -> "msx2"
            "j2me", "java" -> "j2me"
            else -> null
        }
    }

    /** Tebak sistem dari ekstensi file ROM. */
    fun systemFromExtension(fileName: String): String? {
        val ext = fileName.substringAfterLast('.', "").lowercase()
        return when (ext) {
            "gba" -> "gba"
            // RetroHrai: GB/GBC juga lewat core GBA DS (dual-screen patch)
            "gb", "gbc" -> "gba"
            "nds", "dsi", "ids" -> "nds"
            "3ds", "cci", "cxi", "cia" -> "3ds"
            "cso", "pbp" -> "psp"
            "vpk" -> "psvita"
            "nes", "fds" -> "nes"
            "sfc", "smc" -> "snes"
            "n64", "z64", "v64" -> "n64"
            "md", "gen", "smd" -> "md"
            "sms" -> "sms"
            "gg" -> "gg"
            "pce" -> "pce"
            "lnx" -> "lynx"
            "ws" -> "ws"
            "wsc" -> "wsc"
            "ngp" -> "ngp"
            "ngc" -> "ngp"
            "vb" -> "vb"
            "min" -> "pokemini"
            "vec" -> "vectrex"
            "a26" -> "atari2600"
            "a78" -> "atari7800"
            "j64", "jag" -> "atarijaguar"
            "32x" -> "32x"
            "sg" -> "sg1000"
            "jar" -> "j2me"
            else -> null
        }
    }

    /** Nama file dari uri/path, untuk cari di library + judul. */
    fun fileNameOf(uri: Uri): String {
        val raw = uri.lastPathSegment ?: uri.toString()
        return Uri.decode(raw).substringAfterLast('/')
    }
}
