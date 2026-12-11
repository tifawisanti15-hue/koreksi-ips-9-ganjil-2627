package com.example.ai

import android.graphics.Bitmap
import android.util.Log
import com.example.domain.ScoringEngine
import com.example.model.EssayComponentRubric
import com.example.model.EssayComponentScore
import com.example.model.EssayCorrectionStatus
import com.example.model.EssayQuestionResult
import com.example.model.EssayRubric
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import org.json.JSONArray
import org.json.JSONObject

data class ExtractedAssessmentData(
    val title: String,
    val subject: String,
    val gradeClass: String,
    val academicYear: String,
    val teacherName: String,
    val durationMinutes: Long,
    val pgKeys: List<String>,
    val pgTopics: List<String>,
    val pgQuestionSummaries: List<String>,
    val essayRubrics: List<EssayRubric>,
    val warnings: List<String>
)

data class PgOcrResult(
    val answers: List<String>,
    val uncertainNumbers: List<Int>,
    val notes: String
)

data class EssayOcrResult(
    val answersByNumber: Map<Int, String>,
    val unreadableNumbers: List<Int>,
    val notes: String
)

class GeminiAiService {

    companion object {
        private const val TAG = "GeminiAiService"
        private const val PRIMARY_MODEL = "gemini-4-hydrogen"
        private const val FALLBACK_MODEL = "gemini-3.5-flash-lite"
        private const val PRIMARY_TIMEOUT_MS = 25_000L
        private const val FALLBACK_TIMEOUT_MS = 35_000L

        private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
        private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
        private val TRANSIENT_PHRASES = listOf(
            "unavailable", "overloaded", "high demand",
            "resource exhausted", "resource_exhausted",
            "quota", "rate limit", "too many requests", "deadline exceeded"
        )
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) return true
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_PHRASES.any { it in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) throw e
            Log.w(TAG, "Primary model hit transient failure; falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
    }

    private fun createStructuredModel(
        modelName: String,
        level: ThinkingLevel,
        schema: Schema,
        maxTokens: Int = 8192
    ): GenerativeModel = Firebase.ai.generativeModel(
        modelName = modelName,
        generationConfig = generationConfig {
            responseMimeType = "application/json"
            responseSchema = schema
            maxOutputTokens = maxTokens
            thinkingConfig = thinkingConfig {
                thinkingLevel = level
            }
        }
    )

    // 1. Extraction Schema & Models
    private val extractionSchema = Schema.obj(
        properties = mapOf(
            "title" to Schema.string("Judul asesmen dari dokumen"),
            "subject" to Schema.string("Nama mata pelajaran"),
            "gradeClass" to Schema.string("Kelas sasaran"),
            "academicYear" to Schema.string("Tahun pelajaran"),
            "teacherName" to Schema.string("Nama guru"),
            "durationMinutes" to Schema.integer("Alokasi waktu dalam menit"),
            "pgItems" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "number" to Schema.integer("Nomor soal 1-40"),
                        "key" to Schema.string("Kunci jawaban A, B, C, D, atau kosong jika tidak terbaca"),
                        "topic" to Schema.string("Materi pokok soal"),
                        "summary" to Schema.string("Ringkasan singkat soal")
                    )
                ),
                description = "Daftar kunci jawaban dan materi PG nomor 1-40"
            ),
            "essayItems" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "number" to Schema.integer("Nomor soal uraian 41-45"),
                        "topic" to Schema.string("Materi soal uraian"),
                        "prompt" to Schema.string("Teks pertanyaan uraian"),
                        "keyAnswer" to Schema.string("Kunci jawaban resmi uraian dari dokumen"),
                        "maxScore" to Schema.double("Skor maksimal soal uraian"),
                        "components" to Schema.array(
                            items = Schema.obj(
                                properties = mapOf(
                                    "id" to Schema.string("ID komponen singkat"),
                                    "label" to Schema.string("Indikator/komponen yang dinilai"),
                                    "maxScore" to Schema.double("Skor maksimal komponen")
                                )
                            )
                        )
                    )
                ),
                description = "Daftar soal uraian nomor 41-45 beserta rubrik dari dokumen"
            ),
            "warnings" to Schema.array(
                items = Schema.string(),
                description = "Daftar peringatan jika ada kunci tidak terbaca, kurang dari 40 PG, atau tidak konsisten"
            )
        )
    )

    private val primaryExtractModel by lazy {
        createStructuredModel(PRIMARY_MODEL, ThinkingLevel.LOW, extractionSchema, maxTokens = 8192)
    }
    private val fallbackExtractModel by lazy {
        createStructuredModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL, extractionSchema, maxTokens = 8192)
    }

    // 2. PG OCR Schema & Models
    private val pgOcrSchema = Schema.obj(
        properties = mapOf(
            "answers" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "number" to Schema.integer("Nomor soal 1-40"),
                        "choice" to Schema.string("Pilihan A, B, C, D, atau kosong jika tidak dijawab/ragu"),
                        "uncertain" to Schema.boolean("true jika coretan/tanda kurang jelas")
                    )
                ),
                description = "Jawaban terbaca untuk nomor 1 sampai 40"
            ),
            "notes" to Schema.string("Catatan pembacaan lembar jawaban")
        )
    )

    private val primaryPgOcrModel by lazy {
        createStructuredModel(PRIMARY_MODEL, ThinkingLevel.LOW, pgOcrSchema, maxTokens = 4096)
    }
    private val fallbackPgOcrModel by lazy {
        createStructuredModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL, pgOcrSchema, maxTokens = 4096)
    }

    // 3. Essay OCR Schema & Models
    private val essayOcrSchema = Schema.obj(
        properties = mapOf(
            "essays" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "number" to Schema.integer("Nomor soal 41-45"),
                        "text" to Schema.string("Transkripsi persis tulisan tangan siswa untuk nomor tersebut"),
                        "unreadable" to Schema.boolean("true jika tulisan tidak terbaca atau terpotong")
                    )
                )
            ),
            "notes" to Schema.string("Catatan keterbacaan tulisan tangan")
        )
    )

    private val primaryEssayOcrModel by lazy {
        createStructuredModel(PRIMARY_MODEL, ThinkingLevel.LOW, essayOcrSchema, maxTokens = 4096)
    }
    private val fallbackEssayOcrModel by lazy {
        createStructuredModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL, essayOcrSchema, maxTokens = 4096)
    }

    // 4. Essay Grading Schema & Models
    private val essayGradingSchema = Schema.obj(
        properties = mapOf(
            "results" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "number" to Schema.integer("Nomor soal 41-45"),
                        "components" to Schema.array(
                            items = Schema.obj(
                                properties = mapOf(
                                    "id" to Schema.string("ID komponen sesuai rubrik"),
                                    "score" to Schema.double("Skor diperoleh untuk komponen ini (0..maxScore)"),
                                    "reason" to Schema.string("Alasan pemberian skor secara spesifik")
                                )
                            )
                        ),
                        "feedback" to Schema.string("Umpan balik konstruktif untuk siswa/guru"),
                        "status" to Schema.enumeration(
                            values = listOf("OTOMATIS", "PERLU_VERIFIKASI"),
                            description = "PERLU_VERIFIKASI jika jawaban tidak terbaca, ambigu, atau meragukan"
                        )
                    )
                )
            )
        )
    )

    private val primaryGradingModel by lazy {
        createStructuredModel(PRIMARY_MODEL, ThinkingLevel.LOW, essayGradingSchema, maxTokens = 8192)
    }
    private val fallbackGradingModel by lazy {
        createStructuredModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL, essayGradingSchema, maxTokens = 8192)
    }

    suspend fun extractAssessmentFromDocuments(
        soalImages: List<Bitmap>,
        soalText: String,
        kisiImages: List<Bitmap>,
        kisiText: String
    ): ExtractedAssessmentData {
        val promptContent = content {
            text(
                """
                Anda adalah ahli penilaian IPS SMP. Ekstrak seluruh informasi resmi dari dokumen SOAL dan KISI-KISI/PEDOMAN PENSKORAN yang diunggah guru.
                ATURAN WAJIB:
                1. JANGAN mengarang atau menebak kunci jawaban. Gunakan HANYA kunci jawaban PG 1-40 dan rubrik uraian 41-45 yang tertulis di dokumen.
                2. Jika ada nomor yang kunci jawabannya hilang, tidak terbaca, atau tidak konsisten antara dokumen soal dan kisi-kisi, biarkan "key" kosong ("") dan tuliskan penjelasannya ke dalam array "warnings".
                3. Untuk soal uraian 41-45, ekstrak kunci jawaban dan rincian komponen skor persis sesuai pedoman penskoran pada dokumen.
                4. Untuk setiap item PG 1-40, sertakan nomor, huruf kunci (A/B/C/D huruf kapital), materi, dan ringkasan pertanyaan.
                """.trimIndent()
            )
            if (soalText.isNotBlank()) {
                text("=== TEKS DOKUMEN SOAL ===\n${soalText.take(24000)}")
            }
            if (kisiText.isNotBlank()) {
                text("=== TEKS DOKUMEN KISI-KISI & KUNCI JAWABAN ===\n${kisiText.take(32000)}")
            }
            if (soalImages.isNotEmpty()) {
                text("=== GAMBAR/HALAMAN DOKUMEN SOAL ===")
                soalImages.take(8).forEach { image(it) }
            }
            if (kisiImages.isNotEmpty()) {
                text("=== GAMBAR/HALAMAN DOKUMEN KISI-KISI, KUNCI & PEDOMAN PENSKORAN ===")
                kisiImages.take(14).forEach { image(it) }
            }
        }

        val jsonStr = runWithFallback(primaryExtractModel, fallbackExtractModel) { model ->
            val buffer = StringBuilder()
            model.generateContentStream(promptContent).collect { chunk ->
                buffer.append(chunk.text.orEmpty())
            }
            buffer.toString()
        }

        val root = JSONObject(jsonStr)
        val keys = MutableList(40) { "" }
        val topics = MutableList(40) { "" }
        val summaries = MutableList(40) { "" }

        val pgArray = root.optJSONArray("pgItems") ?: JSONArray()
        for (i in 0 until pgArray.length()) {
            val obj = pgArray.optJSONObject(i) ?: continue
            val num = obj.optInt("number", 0)
            if (num in 1..40) {
                keys[num - 1] = ScoringEngine.normalizeChoice(obj.optString("key"))
                topics[num - 1] = obj.optString("topic").trim()
                summaries[num - 1] = obj.optString("summary").trim()
            }
        }

        val rubrics = mutableListOf<EssayRubric>()
        val essayArray = root.optJSONArray("essayItems") ?: JSONArray()
        for (i in 0 until essayArray.length()) {
            val obj = essayArray.optJSONObject(i) ?: continue
            val num = obj.optLong("number", 0L)
            if (num !in 41L..45L) continue
            val compsJson = obj.optJSONArray("components") ?: JSONArray()
            val comps = (0 until compsJson.length()).mapNotNull { cIdx ->
                val cObj = compsJson.optJSONObject(cIdx) ?: return@mapNotNull null
                EssayComponentRubric(
                    id = cObj.optString("id").ifBlank { "${num}_c${cIdx + 1}" },
                    label = cObj.optString("label").ifBlank { "Komponen ${cIdx + 1}" },
                    maxScore = cObj.optDouble("maxScore", 1.0).coerceAtLeast(0.5)
                )
            }
            val defaultMatching = ScoringEngine.defaultIpsClassIxRubrics().firstOrNull { it.number == num }
            val resolvedComps = comps.ifEmpty { defaultMatching?.components.orEmpty() }
            val maxScore = obj.optDouble("maxScore", resolvedComps.sumOf { it.maxScore })
            rubrics.add(
                EssayRubric(
                    number = num,
                    topic = obj.optString("topic").ifBlank { defaultMatching?.topic.orEmpty() },
                    prompt = obj.optString("prompt").ifBlank { defaultMatching?.prompt.orEmpty() },
                    keyAnswer = obj.optString("keyAnswer").ifBlank { defaultMatching?.keyAnswer.orEmpty() },
                    maxScore = maxScore,
                    components = resolvedComps
                )
            )
        }

        val warnings = mutableListOf<String>()
        val warnArray = root.optJSONArray("warnings") ?: JSONArray()
        for (i in 0 until warnArray.length()) {
            val w = warnArray.optString(i).trim()
            if (w.isNotBlank()) warnings.add(w)
        }

        val missingKeys = (1..40).filter { keys[it - 1].isEmpty() }
        if (missingKeys.isNotEmpty()) {
            warnings.add("Kunci jawaban PG belum lengkap/tidak terbaca untuk nomor: ${missingKeys.joinToString(", ")}")
        }
        val missingEssays = (41L..45L).filter { num -> rubrics.none { it.number == num } }
        if (missingEssays.isNotEmpty()) {
            warnings.add("Rubrik uraian belum lengkap untuk nomor: ${missingEssays.joinToString(", ")}. Mohon periksa dokumen pedoman penskoran.")
        }

        val finalRubrics = (41L..45L).map { num ->
            rubrics.firstOrNull { it.number == num }
                ?: ScoringEngine.defaultIpsClassIxRubrics().first { it.number == num }
        }

        return ExtractedAssessmentData(
            title = root.optString("title").ifBlank { "Asesmen Sumatif Akhir Semester Ganjil IPS IX" },
            subject = root.optString("subject").ifBlank { "Ilmu Pengetahuan Sosial (IPS)" },
            gradeClass = root.optString("gradeClass").ifBlank { "IX (Sembilan)" },
            academicYear = root.optString("academicYear").ifBlank { "2026/2027" },
            teacherName = root.optString("teacherName").ifBlank { "Tifa Wisanti, S.Pd., M.Pd." },
            durationMinutes = root.optLong("durationMinutes", 120L).coerceIn(1L, 600L),
            pgKeys = keys,
            pgTopics = topics,
            pgQuestionSummaries = summaries,
            essayRubrics = finalRubrics,
            warnings = warnings.distinct()
        )
    }

    suspend fun recognizePgSheet(
        bitmaps: List<Bitmap>,
        ljkColumns: Int,
        ljkDirection: String
    ): PgOcrResult {
        val promptContent = content {
            text(
                """
                Anda adalah ahli OCR lembar jawaban pilihan ganda (LJK/tabel jawaban manual).
                Baca jawaban siswa nomor 1 sampai 40 dari foto lembar jawaban berikut.
                Pengaturan tata letak LJK dari guru:
                - Jumlah kolom soal: $ljkColumns kolom
                - Arah urutan nomor: $ljkDirection
                ATURAN:
                1. Kembalikan jawaban A, B, C, atau D untuk setiap nomor 1–40.
                2. Jika siswa tidak menjawab, ada dua silangan/bulatan tanpa coretan pembatalan, atau tidak jelas terbaca, set choice = "" dan uncertain = true.
                3. Jangan menebak jawaban yang tidak terbaca.
                """.trimIndent()
            )
            bitmaps.forEach { image(it) }
        }

        val jsonStr = runWithFallback(primaryPgOcrModel, fallbackPgOcrModel) { model ->
            val buffer = StringBuilder()
            model.generateContentStream(promptContent).collect { chunk ->
                buffer.append(chunk.text.orEmpty())
            }
            buffer.toString()
        }

        val root = JSONObject(jsonStr)
        val answers = MutableList(40) { "" }
        val uncertain = mutableListOf<Int>()
        val arr = root.optJSONArray("answers") ?: JSONArray()
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val num = obj.optInt("number", 0)
            if (num in 1..40) {
                val choice = ScoringEngine.normalizeChoice(obj.optString("choice"))
                answers[num - 1] = choice
                if (obj.optBoolean("uncertain", false) || choice.isEmpty()) {
                    uncertain.add(num)
                }
            }
        }
        return PgOcrResult(
            answers = answers,
            uncertainNumbers = uncertain.distinct().sorted(),
            notes = root.optString("notes").trim()
        )
    }

    suspend fun recognizeEssayHandwriting(bitmaps: List<Bitmap>): EssayOcrResult {
        val promptContent = content {
            text(
                """
                Anda adalah ahli OCR tulisan tangan berbahasa Indonesia untuk lembar jawaban uraian IPS kelas IX (nomor 41, 42, 43, 44, dan 45).
                ATURAN:
                1. Transkripsikan teks tulisan tangan siswa apa adanya dan kelompokkan ke nomor 41, 42, 43, 44, dan 45.
                2. Pertahankan sub-poin (a, b, c atau 1, 2, 3) jika siswa menuliskannya.
                3. Jika suatu bagian atau nomor tulisan tidak terbaca/terpotong/kosong, beri tanda "[Tidak terbaca / kosong]" dan set unreadable = true.
                4. JANGAN mengarang atau memperbaiki isi konsep jawaban siswa saat transkripsi.
                """.trimIndent()
            )
            bitmaps.forEach { image(it) }
        }

        val jsonStr = runWithFallback(primaryEssayOcrModel, fallbackEssayOcrModel) { model ->
            val buffer = StringBuilder()
            model.generateContentStream(promptContent).collect { chunk ->
                buffer.append(chunk.text.orEmpty())
            }
            buffer.toString()
        }

        val root = JSONObject(jsonStr)
        val map = mutableMapOf<Int, String>()
        val unreadable = mutableListOf<Int>()
        val arr = root.optJSONArray("essays") ?: JSONArray()
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val num = obj.optInt("number", 0)
            if (num in 41..45) {
                map[num] = obj.optString("text").trim()
                if (obj.optBoolean("unreadable", false)) {
                    unreadable.add(num)
                }
            }
        }
        for (num in 41..45) {
            if (!map.containsKey(num)) {
                map[num] = ""
                unreadable.add(num)
            }
        }
        return EssayOcrResult(
            answersByNumber = map,
            unreadableNumbers = unreadable.distinct().sorted(),
            notes = root.optString("notes").trim()
        )
    }

    suspend fun gradeEssayAnswers(
        rubrics: List<EssayRubric>,
        studentAnswers: Map<Int, String>
    ): List<EssayQuestionResult> {
        val rubricSpecText = buildString {
            rubrics.sortedBy { it.number }.forEach { r ->
                appendLine("=== SOAL NOMOR ${r.number} (Skor Maksimal: ${r.maxScore}) ===")
                appendLine("Topik: ${r.topic}")
                appendLine("Pertanyaan: ${r.prompt}")
                appendLine("Kunci Jawaban Resmi: ${r.keyAnswer}")
                appendLine("Komponen Penilaian:")
                r.components.forEach { c ->
                    appendLine("  - id=\"${c.id}\" | indikator=\"${c.label}\" | maxScore=${c.maxScore}")
                }
                appendLine()
            }
        }

        val studentAnswerText = buildString {
            (41..45).forEach { num ->
                val ans = studentAnswers[num].orEmpty().ifBlank { "[KOSONG / TIDAK DIJAWAB]" }
                appendLine("Jawaban Siswa Nomor $num:\n$ans\n")
            }
        }

        val promptContent = content {
            text(
                """
                Anda adalah ahli penilaian pembelajaran IPS SMP. Koreksi jawaban uraian siswa nomor 41–45 secara ketat berdasarkan RUBRIK RESMI guru di bawah ini.

                KETENTUAN WAJIB KOREKSI:
                1. Gunakan kunci jawaban dan rubrik guru sebagai sumber utama. Jangan mengubah substansi rubrik.
                2. Nilai berdasarkan makna, ketepatan konsep, alasan, dan keterpenuhan indikator pada pertanyaan. Beri toleransi terhadap variasi kalimat siswa selama maknanya tepat.
                3. JANGAN memberi nilai penuh hanya karena ada kata kunci yang terpisah tanpa penjelasan/alasan yang sesuai tuntutan pertanyaan.
                4. Berikan skor TERPISAH untuk setiap ID komponen yang tercantum di rubrik. JANGAN PERNAH melebihi maxScore setiap komponen maupun skor maksimal soal.
                5. Jika jawaban siswa kosong, tidak terbaca, mengandung catatan "[Tidak terbaca]", ambigu, atau tidak dapat dipastikan kebenarannya, tetapkan status = "PERLU_VERIFIKASI" dan jelaskan pada alasan/umpan balik. Jangan menebak maksud siswa.
                6. Jika jawaban terbaca jelas dan dapat dinilai pasti menurut rubrik, tetapkan status = "OTOMATIS".
                7. Khusus Soal 41: komponen bonus kelengkapan ("41_bonus") hanya bernilai 1.0 jika ketiga alasan benar (3 komponen alasan terpenuhi penuh).

                $rubricSpecText

                === JAWABAN SISWA ===
                $studentAnswerText
                """.trimIndent()
            )
        }

        val jsonStr = runWithFallback(primaryGradingModel, fallbackGradingModel) { model ->
            val buffer = StringBuilder()
            model.generateContentStream(promptContent).collect { chunk ->
                buffer.append(chunk.text.orEmpty())
            }
            buffer.toString()
        }

        val root = JSONObject(jsonStr)
        val resultArr = root.optJSONArray("results") ?: JSONArray()
        val parsedByNum = mutableMapOf<Long, JSONObject>()
        for (i in 0 until resultArr.length()) {
            val obj = resultArr.optJSONObject(i) ?: continue
            parsedByNum[obj.optLong("number", 0L)] = obj
        }

        return rubrics.sortedBy { it.number }.map { rubric ->
            val studentRaw = studentAnswers[rubric.number.toInt()].orEmpty()
            val aiObj = parsedByNum[rubric.number]
            val aiCompArr = aiObj?.optJSONArray("components") ?: JSONArray()
            val aiCompMap = mutableMapOf<String, Pair<Double, String>>()
            for (c in 0 until aiCompArr.length()) {
                val cObj = aiCompArr.optJSONObject(c) ?: continue
                val cid = cObj.optString("id")
                val score = cObj.optDouble("score", 0.0)
                val reason = cObj.optString("reason")
                aiCompMap[cid] = score to reason
            }

            val components = rubric.components.map { compRubric ->
                val pair = aiCompMap[compRubric.id]
                val clampedScore = (pair?.first ?: 0.0).coerceIn(0.0, compRubric.maxScore)
                EssayComponentScore(
                    id = compRubric.id,
                    label = compRubric.label,
                    maxScore = compRubric.maxScore,
                    score = clampedScore,
                    reason = pair?.second?.ifBlank { "Belum ada catatan alasan." }
                        ?: "Perlu pemeriksaan guru."
                )
            }

            val isBlankOrUnreadable = studentRaw.isBlank() ||
                studentRaw.contains("tidak terbaca", ignoreCase = true)
            val statusStr = if (isBlankOrUnreadable) {
                EssayCorrectionStatus.PERLU_VERIFIKASI.name
            } else {
                EssayCorrectionStatus.fromRaw(aiObj?.optString("status")).name
            }

            EssayQuestionResult(
                number = rubric.number,
                studentAnswerText = studentRaw,
                components = components,
                feedback = aiObj?.optString("feedback").orEmpty().ifBlank {
                    if (isBlankOrUnreadable) "Jawaban kosong atau kurang jelas terbaca, mohon verifikasi guru." else ""
                },
                status = statusStr,
                verifiedByTeacher = false
            )
        }
    }
}
