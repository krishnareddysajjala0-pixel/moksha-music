package com.thraitha.granthalu.data

import android.util.Base64
import com.thraitha.granthalu.model.AskResult
import com.thraitha.granthalu.model.BookReference
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit

class SarvamClient {

    private val client = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(45, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .build()

    private val v4Speakers = setOf(
        "tarun_te_narration",
        "kavitha_te_narration",
        "kavitha_te_conversation",
        "pooja_te_conversation"
    )

    fun synthesizeTeluguSpeech(
        text: String,
        speaker: String,
        apiKey: String
    ): Pair<ByteArray, String> {
        val cleanKey = apiKey.trim()
        if (cleanKey.isEmpty()) throw IllegalArgumentException("Sarvam AI API Key ఇవ్వలేదు.")
        val clean = text.replace(Regex("[*#_`]+"), " ")
            .replace(Regex("\\[REF\\s*\\d+]"), "")
            .replace(Regex("\\s+"), " ")
            .trim()
            .take(2400)
        if (clean.isEmpty()) throw IllegalArgumentException("Empty text")

        val sp = speaker.lowercase().trim().ifBlank { "tarun_te_narration" }
        val safeSpeaker = if (sp in v4Speakers || sp in setOf("shubh", "priya", "ishita")) sp else "tarun_te_narration"
        val model = if (safeSpeaker in setOf("shubh", "priya", "ishita")) "bulbul:v3" else "bulbul:v4-flash"

        val bodyJson = JSONObject()
            .put("text", clean)
            .put("language_code", "te-IN")
            .put("model", model)
            .put("speaker", safeSpeaker)
            .put("output_audio_codec", "mp3")
            .put("enable_cached_responses", true)

        val req = Request.Builder()
            .url("https://api.sarvam.ai/text-to-speech")
            .addHeader("api-subscription-key", cleanKey)
            .post(bodyJson.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
            .build()

        client.newCall(req).execute().use { resp ->
            val raw = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                throw ApiHttpException(resp.code, raw.take(220))
            }
            val audios = JSONObject(raw).optJSONArray("audios")
                ?: throw IOException("Sarvam TTS ఆడియో రాలేదు.")
            if (audios.length() == 0) throw IOException("Sarvam TTS ఖాళీ ఆడియో.")
            val bytes = Base64.decode(audios.getString(0), Base64.DEFAULT)
            return bytes to "mp3"
        }
    }

    fun transcribeTeluguAudio(
        audioBytes: ByteArray,
        mimeType: String,
        apiKey: String
    ): String {
        val cleanKey = apiKey.trim()
        if (cleanKey.isEmpty()) throw IllegalArgumentException("Sarvam AI API Key ఇవ్వలేదు.")
        val ext = when {
            mimeType.contains("wav", ignoreCase = true) -> "wav"
            mimeType.contains("mp3", ignoreCase = true) || mimeType.contains("mpeg", ignoreCase = true) -> "mp3"
            mimeType.contains("ogg", ignoreCase = true) -> "ogg"
            mimeType.contains("mp4", ignoreCase = true) || mimeType.contains("m4a", ignoreCase = true) -> "m4a"
            else -> "webm"
        }
        val body = MultipartBody.Builder()
            .setType(MultipartBody.FORM)
            .addFormDataPart(
                "file",
                "question.$ext",
                audioBytes.toRequestBody(mimeType.ifBlank { "audio/wav" }.toMediaType())
            )
            .addFormDataPart("model", "saaras:v3")
            .addFormDataPart("mode", "transcribe")
            .addFormDataPart("language_code", "te-IN")
            .build()

        val req = Request.Builder()
            .url("https://api.sarvam.ai/speech-to-text")
            .addHeader("api-subscription-key", cleanKey)
            .post(body)
            .build()

        client.newCall(req).execute().use { resp ->
            val raw = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                throw ApiHttpException(resp.code, raw.take(220))
            }
            return JSONObject(raw).optString("transcript", "").trim()
        }
    }

    fun answerGroundedQuestion(
        question: String,
        chunks: List<LocalRetrievedChunk>,
        apiKey: String,
        history: List<Pair<Boolean, String>> = emptyList()
    ): AskResult {
        val cleanKey = apiKey.trim()
        if (cleanKey.isEmpty()) throw IllegalArgumentException("Sarvam AI API Key ఇవ్వలేదు.")

        val contextBlob = chunks.mapIndexed { idx, ch ->
            val loc = listOf(ch.bookTitle, ch.heading, ch.pageLabel).filter { it.isNotBlank() }.joinToString(" | ")
            "[REF $idx] ($loc)\n${ch.content}"
        }.joinToString("\n\n---\n\n")

        val histBlock = if (history.isNotEmpty()) {
            "మునుపటి సంభాషణ:\n" + history.takeLast(4).joinToString("\n") { (isUser, txt) ->
                "${if (isUser) "యూజర్" else "AI"}: ${txt.take(260)}"
            } + "\n\n"
        } else {
            ""
        }

        val prompt = """
            మీరు త్రైత సిద్ధాంత తెలుగు ఆధ్యాత్మిక గ్రంథాలపై లోతైన అవగాహన ఉన్న సహాయక AI గురువు.
            నియమాలు:
            1. కేవలం క్రింద ఇచ్చిన [REF N] గ్రంథ భాగాల ఆధారంగానే ఖచ్చితమైన, స్పష్టమైన తెలుగు సమాధానం (answer_telugu) ఇవ్వండి.
            2. బయటి ఊహలు కలపకండి. సమాధానం ఈ గ్రంథాలలో లేకపోతే లేదని నిజాయితీగా చెప్పండి.
            3. spoken_reply లో markdown (*, #, బ్రాకెట్లు, [REF 0]) లేకుండా సహజమైన తెలుగు వాక్యాలు ఇవ్వండి.
            4. selected_refs లో సమాధానానికి ఆధారమైన REF సంఖ్యలను (ref_index) మరియు ఆ భాగంలోని చిన్న తెలుగు వాక్యాన్ని (quote) ఇవ్వండి.
            5. మునుపటి సంభాషణ ఉంటే దానికి అనుగుణంగా కొనసాగింపు సమాధానం ఇవ్వండి.

            ${histBlock}ప్రశ్న: $question

            గ్రంథ భాగాలు:
            $contextBlob
        """.trimIndent()

        val systemMsg =
            "మీరు త్రైత సిద్ధాంత తెలుగు ఆధ్యాత్మిక గ్రంథాలపై నిపుణుడైన AI గురువు. " +
                "యూజర్ ఇచ్చిన [REF N] భాగాలను మాత్రమే ఆధారం చేసుకుని పూర్తి, స్పష్టమైన తెలుగు సమాధానాన్ని JSON ఆబ్జెక్ట్‌గా మాత్రమే ఇవ్వండి. " +
                "JSON కీలు: answer_telugu (పూర్తి వివరణాత్మక తెలుగు సమాధానం), " +
                "spoken_reply (markdown లేకుండా బిగ్గరగా చదవడానికి సహజ తెలుగు వాక్యాలు), " +
                "selected_refs (integer ref_index మరియు ఆ భాగంలోని అసలు తెలుగు quote ఉన్న జాబితా)."

        val payload = JSONObject()
            .put("model", "sarvam-105b")
            .put("temperature", 0.2)
            .put("max_tokens", 1400)
            .put("response_format", JSONObject().put("type", "json_object"))
            .put(
                "messages",
                JSONArray()
                    .put(JSONObject().put("role", "system").put("content", systemMsg))
                    .put(JSONObject().put("role", "user").put("content", prompt))
            )

        val req = Request.Builder()
            .url("https://api.sarvam.ai/v1/chat/completions")
            .addHeader("api-subscription-key", cleanKey)
            .post(payload.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
            .build()

        client.newCall(req).execute().use { resp ->
            val raw = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                throw ApiHttpException(resp.code, raw.take(220))
            }
            val content = JSONObject(raw)
                .getJSONArray("choices")
                .getJSONObject(0)
                .getJSONObject("message")
                .optString("content", "")
            val parsed = parseJsonLoose(content)
            val answerTe = parsed.optString("answer_telugu", "").trim()
            if (answerTe.length < 12 || answerTe.replace(Regex("[.…\\s]"), "").isEmpty()) {
                throw IOException("Sarvam AI ఖాళీ సమాధానం ఇచ్చింది.")
            }
            val spoken = parsed.optString("spoken_reply", "").trim().ifBlank { answerTe }
            val picks = parsed.optJSONArray("selected_refs") ?: JSONArray()

            val refsOut = mutableListOf<BookReference>()
            val seen = mutableSetOf<Pair<Int, Int>>()
            for (i in 0 until picks.length()) {
                val pick = picks.optJSONObject(i) ?: continue
                val idx = pick.optInt("ref_index", -1)
                if (idx in chunks.indices) {
                    val ch = chunks[idx]
                    val key = ch.bookId to ch.chunkIndex
                    if (seen.add(key)) {
                        refsOut.add(
                            BookReference(
                                bookId = ch.bookId,
                                bookNumber = ch.bookNumber,
                                bookTitle = ch.bookTitle,
                                chunkIndex = ch.chunkIndex,
                                heading = ch.heading,
                                pageLabel = ch.pageLabel,
                                excerpt = pick.optString("quote", "").trim()
                                    .ifBlank { GeminiDirectClient.makeExcerpt(ch.content) }
                            )
                        )
                    }
                }
            }
            if (refsOut.isEmpty()) {
                chunks.take(5).forEach { ch ->
                    refsOut.add(
                        BookReference(
                            bookId = ch.bookId,
                            bookNumber = ch.bookNumber,
                            bookTitle = ch.bookTitle,
                            chunkIndex = ch.chunkIndex,
                            heading = ch.heading,
                            pageLabel = ch.pageLabel,
                            excerpt = GeminiDirectClient.makeExcerpt(ch.content)
                        )
                    )
                }
            }
            return AskResult(
                answerTelugu = answerTe,
                spokenReply = spoken,
                intent = "qa",
                readBookId = null,
                readBookTitle = null,
                readStartChunk = 0,
                references = refsOut,
                usedGemini = true
            )
        }
    }

    private fun parseJsonLoose(raw: String): JSONObject {
        var cleaned = raw.trim()
        if (cleaned.startsWith("```")) {
            cleaned = cleaned.replace(Regex("^```(?:json)?\\s*", RegexOption.IGNORE_CASE), "")
                .replace(Regex("\\s*```$"), "")
        }
        return runCatching { JSONObject(cleaned) }.getOrElse {
            val match = Regex("\\{[\\s\\S]*}").find(cleaned)
                ?: throw IOException("Invalid JSON from Sarvam AI")
            JSONObject(match.value)
        }
    }
}
