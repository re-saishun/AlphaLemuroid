package id.manabupatch

import android.content.Context
import java.io.File
import org.json.JSONArray
import org.json.JSONObject

/** One analysed word (kotoba) from the translation JSON. */
data class KotobaToken(
    val surface: String,
    val reading: String = "",
    val baseForm: String = "",
    val meaning: String = "",
    val pos: String = "",
)

/** Deck entry; old mp5/mp6 entries (src/tr only) stay readable. */
data class DeckEntry(
    val time: Long,
    val surface: String,
    val reading: String = "",
    val baseForm: String = "",
    val meaning: String = "",
    val pos: String = "",
    val context: String = "",
    val translation: String = "",
    val deck: String = "Default",
)

object ManabuDeck {
    private const val KEY = "deck_json"

    fun load(context: Context): List<DeckEntry> {
        val raw = ManabuPrefs.getString(context, KEY, "[]")
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).map {
                val o = arr.getJSONObject(it)
                DeckEntry(
                    time = o.optLong("t"),
                    surface = o.optString("surface").ifBlank { o.optString("src") },
                    reading = o.optString("reading"),
                    baseForm = o.optString("base"),
                    meaning = o.optString("meaning"),
                    pos = o.optString("pos"),
                    context = o.optString("context"),
                    translation = o.optString("tr"),
                    deck = o.optString("deck").ifBlank { "Default" },
                )
            }
        }.getOrDefault(emptyList())
    }

    fun save(context: Context, entries: List<DeckEntry>) {
        val arr = JSONArray()
        entries.take(500).forEach { e ->
            arr.put(
                JSONObject()
                    .put("t", e.time)
                    .put("surface", e.surface)
                    .put("reading", e.reading)
                    .put("base", e.baseForm)
                    .put("meaning", e.meaning)
                    .put("pos", e.pos)
                    .put("context", e.context)
                    .put("src", e.surface)
                    .put("tr", e.translation)
                    .put("deck", e.deck),
            )
        }
        ManabuPrefs.setString(context, KEY, arr.toString())
    }

    fun add(context: Context, entry: DeckEntry) =
        save(context, listOf(entry) + load(context))

    fun remove(context: Context, entry: DeckEntry) =
        save(context, load(context).filterNot { it.time == entry.time && it.surface == entry.surface })
}

/** Modular deck export; add a format by adding an implementation. */
interface DeckExporter {
    val extension: String
    fun export(context: Context, deckName: String, entries: List<DeckEntry>): File
}

object CsvDeckExporter : DeckExporter {
    override val extension = "csv"
    override fun export(context: Context, deckName: String, entries: List<DeckEntry>): File {
        val dir = context.getExternalFilesDir(null) ?: context.filesDir
        val file = File(dir, "$deckName.$extension")
        file.bufferedWriter().use { w ->
            entries.forEach { e ->
                val front = listOf(e.surface, e.reading, e.context)
                    .filter { it.isNotBlank() }.joinToString("<br>")
                val back = listOf(e.meaning, e.baseForm, e.pos, e.translation)
                    .filter { it.isNotBlank() }.joinToString("<br>")
                w.write(
                    "\"${front.replace("\"", "\"\"")}\";" +
                        "\"${back.replace("\"", "\"\"")}\"\n",
                )
            }
        }
        return file
    }
}

object JsonDeckExporter : DeckExporter {
    override val extension = "json"
    override fun export(context: Context, deckName: String, entries: List<DeckEntry>): File {
        val dir = context.getExternalFilesDir(null) ?: context.filesDir
        val file = File(dir, "$deckName.$extension")
        val arr = JSONArray()
        entries.forEach { e ->
            arr.put(
                JSONObject()
                    .put("surface", e.surface).put("reading", e.reading)
                    .put("base_form", e.baseForm).put("meaning", e.meaning)
                    .put("pos", e.pos).put("context", e.context)
                    .put("translation", e.translation).put("deck", e.deck)
                    .put("time", e.time),
            )
        }
        file.writeText(JSONObject().put("deck", deckName).put("entries", arr).toString(2))
        return file
    }
}
