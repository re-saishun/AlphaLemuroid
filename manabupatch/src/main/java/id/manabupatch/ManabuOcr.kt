package id.manabupatch

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.util.Base64
import com.google.mlkit.common.MlKit
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.japanese.JapaneseTextRecognizerOptions
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

data class ScanResult(
    val sourceText: String,
    val translation: String,
    val note: String,
    val tokens: List<KotobaToken> = emptyList(),
)

data class ScanEntry(
    val time: Long,
    val sourceText: String,
    val translation: String,
)

/** OCR + AI translation + History/Deck storage for the Learning Screen. */
object ManabuOcr {

    suspend fun scan(context: Context, frame: Bitmap): ScanResult {
        val prepared = prepare(context, frame)
        val provider = ManabuPrefs.getString(context, "ai_provider", "Gemini")
        val apiKey = ManabuPrefs.getString(context, "ai_api_key", "")
        // Retro pixel text: ML Kit on upscaled original AND on a
        // thresholded variant; keep whichever reads more Japanese.
        val offlineText = bestOfflineText(context, prepared)
        ManabuBridge.lastOfflineText = offlineText

        if (provider.startsWith("Offline") || apiKey.isBlank()) {
            val note =
                if (provider.startsWith("Offline")) {
                    "OCR offline ML Kit."
                } else {
                    "API key kosong, hasil OCR offline saja. Isi di Patch > Learning screen."
                }
            return ScanResult(offlineText, "", note, offlineTokens(offlineText))
        }
        if (!quotaLeft(context)) {
            return ScanResult(
                offlineText, "", "Kuota AI harian habis, hasil OCR offline saja.",
                offlineTokens(offlineText),
            )
        }
        return try {
            val raw =
                when (provider) {
                    "Groq" -> translateGroq(context, offlineText)
                    else -> translateGemini(context, prepared)
                }
            consumeQuota(context) // counted only on success
            parseStructured(offlineText, raw, provider)
        } catch (t: Throwable) {
            ScanResult(
                offlineText, "", "AI gagal (${t.message}), hasil OCR offline saja.",
                offlineTokens(offlineText),
            )
        }
    }

    /** System prompt: base + game/console info + OCR hint + custom prompt. */
    private fun buildPrompt(context: Context, offlineText: String): String {
        val sb = StringBuilder()
        sb.append(
            "Kamu penerjemah game retro Jepang ke Indonesia. " +
                "Baca teks Jepang berfont pixel pada gambar/teks dengan sangat teliti, " +
                "persis seperti tertulis, jangan mengarang. ",
        )
        if (ManabuBridge.gameTitle.isNotBlank()) {
            sb.append("Game: ").append(ManabuBridge.gameTitle).append(". ")
        }
        if (ManabuBridge.systemName.isNotBlank()) {
            sb.append("Konsol/sistem: ").append(ManabuBridge.systemName).append(". ")
        }
        if (offlineText.isNotBlank()) {
            sb.append("Hasil OCR awal (mungkin ada salah baca, koreksi dari gambar): ")
                .append(offlineText).append(" ")
        }
        val custom = ManabuPrefs.getString(context, "ai_custom_prompt", "")
        if (custom.isNotBlank()) {
            sb.append("Instruksi tambahan pengguna: ").append(custom).append(" ")
        }
        sb.append(JSON_PROMPT)
        return sb.toString()
    }

    private const val JSON_PROMPT =
        "Balas HANYA JSON valid tanpa code fence: " +
            "{\"source_text\":\"...\",\"full_translation\":\"terjemahan Indonesia kalimat utuh\"," +
            "\"tokens\":[{\"surface\":\"kata asli\",\"reading\":\"hiragana\"," +
            "\"base_form\":\"bentuk kamus\",\"meaning\":\"arti dalam konteks (Indonesia)\"," +
            "\"pos\":\"jenis kata\"}]}. Pecah semua kata penting jadi tokens berurutan."

    private fun offlineTokens(text: String): List<KotobaToken> =
        text.split(Regex("\\s+")).filter { it.isNotBlank() }
            .map { KotobaToken(surface = it) }

    /** Parse the structured AI JSON; fall back to plain text honestly. */
    private fun parseStructured(offlineText: String, raw: String, provider: String): ScanResult {
        val cleaned = raw.trim()
            .removePrefix("```json").removePrefix("```").removeSuffix("```").trim()
        val start = cleaned.indexOf('{')
        val end = cleaned.lastIndexOf('}')
        if (start >= 0 && end > start) {
            runCatching {
                val o = JSONObject(cleaned.substring(start, end + 1))
                val arr = o.optJSONArray("tokens") ?: JSONArray()
                val tokens = (0 until arr.length()).map {
                    val t = arr.getJSONObject(it)
                    KotobaToken(
                        surface = t.optString("surface"),
                        reading = t.optString("reading"),
                        baseForm = t.optString("base_form"),
                        meaning = t.optString("meaning"),
                        pos = t.optString("pos"),
                    )
                }.filter { it.surface.isNotBlank() }
                return ScanResult(
                    sourceText = o.optString("source_text").ifBlank { offlineText },
                    translation = o.optString("full_translation"),
                    note = "",
                    tokens = tokens.ifEmpty { offlineTokens(offlineText) },
                )
            }
        }
        return ScanResult(offlineText, raw, "", offlineTokens(offlineText))
    }

    private fun prepare(context: Context, frame: Bitmap): Bitmap {
        var bmp = frame
        // Focus Mode always active: crop to the user rectangle.
        runCatching {
            val fx = ManabuPrefs.getFloat(context, "focus_x", 0.14f)
            val fy = ManabuPrefs.getFloat(context, "focus_y", 0.45f)
            val fw = ManabuPrefs.getFloat(context, "focus_w", 0.72f)
            val fh = ManabuPrefs.getFloat(context, "focus_h", 0.50f)
            val x = (fx * bmp.width).toInt().coerceIn(0, bmp.width - 1)
            val y = (fy * bmp.height).toInt().coerceIn(0, bmp.height - 1)
            val w = (fw * bmp.width).toInt().coerceIn(1, bmp.width - x)
            val h = (fh * bmp.height).toInt().coerceIn(1, bmp.height - y)
            bmp = Bitmap.createBitmap(bmp, x, y, w, h)
        }
        // Pixel text reads better big: upscale to ~1600px wide
        // (max 4x), nearest-neighbour keeps pixel edges hard.
        val scale = (1600 / bmp.width.coerceAtLeast(1)).coerceIn(1, 4)
        return if (scale > 1) {
            Bitmap.createScaledBitmap(bmp, bmp.width * scale, bmp.height * scale, false)
        } else {
            bmp
        }
    }

    private suspend fun bestOfflineText(context: Context, bitmap: Bitmap): String {
        val plain = runCatching { recognizeOffline(context, bitmap) }.getOrDefault("")
        val processed = runCatching { threshold(bitmap) }.getOrNull()
        val second = if (processed != null) {
            runCatching { recognizeOffline(context, processed) }.getOrDefault("")
        } else {
            ""
        }
        fun score(t: String) = t.count { it.code in 0x3040..0x30FF || it.code in 0x4E00..0x9FFF } * 2 +
            t.count { !it.isWhitespace() }
        return if (score(second) > score(plain)) second else plain
    }

    /** Grayscale + adaptive threshold + white padding for pixel fonts. */
    private fun threshold(src: Bitmap): Bitmap {
        val w = src.width
        val h = src.height
        val px = IntArray(w * h)
        src.getPixels(px, 0, w, 0, 0, w, h)
        val gray = IntArray(w * h)
        for (i in px.indices) {
            val c = px[i]
            gray[i] = (Color.red(c) * 299 + Color.green(c) * 587 + Color.blue(c) * 114) / 1000
        }
        // Integral image for local mean.
        val integral = LongArray((w + 1) * (h + 1))
        for (y in 0 until h) {
            var rowSum = 0L
            for (x in 0 until w) {
                rowSum += gray[y * w + x]
                integral[(y + 1) * (w + 1) + x + 1] =
                    integral[y * (w + 1) + x + 1] + rowSum
            }
        }
        val radius = 16
        val out = IntArray(w * h)
        for (y in 0 until h) {
            val y0 = (y - radius).coerceAtLeast(0)
            val y1 = (y + radius).coerceAtMost(h - 1)
            for (x in 0 until w) {
                val x0 = (x - radius).coerceAtLeast(0)
                val x1 = (x + radius).coerceAtMost(w - 1)
                val sum = integral[(y1 + 1) * (w + 1) + x1 + 1] -
                    integral[y0 * (w + 1) + x1 + 1] -
                    integral[(y1 + 1) * (w + 1) + x0] +
                    integral[y0 * (w + 1) + x0]
                val mean = sum / ((x1 - x0 + 1) * (y1 - y0 + 1))
                out[y * w + x] =
                    if (gray[y * w + x] < mean - 12) Color.BLACK else Color.WHITE
            }
        }
        val bw = Bitmap.createBitmap(out, w, h, Bitmap.Config.ARGB_8888)
        val pad = 24
        val padded = Bitmap.createBitmap(w + pad * 2, h + pad * 2, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(padded)
        canvas.drawColor(Color.WHITE)
        canvas.drawBitmap(bw, pad.toFloat(), pad.toFloat(), null)
        return padded
    }

    private suspend fun recognizeOffline(context: Context, bitmap: Bitmap): String =
        suspendCancellableCoroutine { cont ->
            // AlphaLemuroid has no ML Kit init provider; initialize lazily.
            runCatching { MlKit.initialize(context.applicationContext) }
            val recognizer =
                TextRecognition.getClient(JapaneseTextRecognizerOptions.Builder().build())
            recognizer.process(InputImage.fromBitmap(bitmap, 0))
                .addOnSuccessListener { cont.resume(it.text.trim()) }
                .addOnFailureListener { cont.resumeWithException(it) }
        }

    private fun quotaLeft(context: Context): Boolean {
        val today = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
        val day = ManabuPrefs.getString(context, "ai_quota_day", "")
        if (day != today) {
            ManabuPrefs.setString(context, "ai_quota_day", today)
            ManabuPrefs.setString(context, "ai_quota_used", "0")
            return true
        }
        val limit = ManabuPrefs.getString(context, "ai_daily_quota", "100").toIntOrNull() ?: 100
        val used = ManabuPrefs.getString(context, "ai_quota_used", "0").toIntOrNull() ?: 0
        return used < limit
    }

    private fun consumeQuota(context: Context) {
        val used = ManabuPrefs.getString(context, "ai_quota_used", "0").toIntOrNull() ?: 0
        ManabuPrefs.setString(context, "ai_quota_used", (used + 1).toString())
    }

    private suspend fun translateGemini(context: Context, bitmap: Bitmap): String =
        withContext(Dispatchers.IO) {
            val model = ManabuPrefs.getString(context, "ai_model", "gemini-2.5-flash")
            val key = ManabuPrefs.getString(context, "ai_api_key", "")
            val custom = ManabuPrefs.getString(context, "ai_endpoint", "")
            val url =
                if (custom.isNotBlank()) {
                    custom
                } else {
                    "https://generativelanguage.googleapis.com/v1beta/models/" +
                        "$model:generateContent?key=$key"
                }
            val png = ByteArrayOutputStream()
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, png)
            val body =
                JSONObject().put(
                    "contents",
                    JSONArray().put(
                        JSONObject().put(
                            "parts",
                            JSONArray()
                                .put(
                                    JSONObject().put(
                                        "text",
                                        buildPrompt(context, ManabuBridge.lastOfflineText),
                                    ),
                                )
                                .put(
                                    JSONObject().put(
                                        "inline_data",
                                        JSONObject()
                                            .put("mime_type", "image/png")
                                            .put(
                                                "data",
                                                Base64.encodeToString(
                                                    png.toByteArray(),
                                                    Base64.NO_WRAP,
                                                ),
                                            ),
                                    ),
                                ),
                        ),
                    ),
                )
            val response = postJson(url, body.toString(), null)
            JSONObject(response)
                .getJSONArray("candidates").getJSONObject(0)
                .getJSONObject("content").getJSONArray("parts")
                .getJSONObject(0).getString("text").trim()
        }

    private suspend fun translateGroq(context: Context, text: String): String =
        withContext(Dispatchers.IO) {
            val key = ManabuPrefs.getString(context, "ai_api_key", "")
            var model = ManabuPrefs.getString(context, "ai_model", "")
            if (model.isBlank() || model.contains("gemini", ignoreCase = true)) {
                model = "llama-3.3-70b-versatile"
            }
            val custom = ManabuPrefs.getString(context, "ai_endpoint", "")
            val url =
                custom.ifBlank { "https://api.groq.com/openai/v1/chat/completions" }
            val body =
                JSONObject()
                    .put("model", model)
                    .put(
                        "messages",
                        JSONArray().put(
                            JSONObject()
                                .put("role", "user")
                                .put(
                                    "content",
                                    buildPrompt(context, text) + "\nTeks Jepang dari game:\n$text",
                                ),
                        ),
                    )
            val response = postJson(url, body.toString(), "Bearer $key")
            JSONObject(response)
                .getJSONArray("choices").getJSONObject(0)
                .getJSONObject("message").getString("content").trim()
        }

    private fun postJson(url: String, body: String, auth: String?): String {
        val conn = URL(url).openConnection() as HttpURLConnection
        conn.requestMethod = "POST"
        conn.connectTimeout = 20000
        conn.readTimeout = 60000
        conn.doOutput = true
        conn.setRequestProperty("Content-Type", "application/json")
        if (auth != null) conn.setRequestProperty("Authorization", auth)
        conn.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
        val code = conn.responseCode
        val stream = if (code in 200..299) conn.inputStream else conn.errorStream
        val text = stream?.bufferedReader()?.readText().orEmpty()
        if (code !in 200..299) throw IllegalStateException("HTTP $code")
        return text
    }

    // ---- History / Deck ----

    fun loadEntries(context: Context, key: String): List<ScanEntry> {
        val raw = ManabuPrefs.getString(context, key, "[]")
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).map {
                val o = arr.getJSONObject(it)
                ScanEntry(o.optLong("t"), o.optString("src"), o.optString("tr"))
            }
        }.getOrDefault(emptyList())
    }

    fun addEntry(context: Context, key: String, entry: ScanEntry) {
        val entries = (listOf(entry) + loadEntries(context, key)).take(100)
        val arr = JSONArray()
        entries.forEach {
            arr.put(
                JSONObject()
                    .put("t", it.time)
                    .put("src", it.sourceText)
                    .put("tr", it.translation),
            )
        }
        ManabuPrefs.setString(context, key, arr.toString())
    }

    /** Export deck as Anki-importable CSV; returns the file path. */
    fun exportDeckCsv(context: Context): String {
        val deckName = ManabuPrefs.getString(context, "anki_deck", "ManabuPatch")
        return CsvDeckExporter.export(context, deckName, ManabuDeck.load(context)).absolutePath
    }
}
