package com.example.domain

import com.example.model.Assessment
import com.example.model.EssayComponentRubric
import com.example.model.EssayComponentScore
import com.example.model.EssayCorrectionStatus
import com.example.model.EssayQuestionResult
import com.example.model.EssayRubric
import com.example.model.GradingStatus
import com.example.model.Submission
import java.util.Locale
import kotlin.math.roundToInt

object ScoringEngine {

    const val MAX_PG_SCORE = 40
    const val MAX_ESSAY_SCORE = 30.0
    const val MAX_TOTAL_SCORE = 70.0

    fun normalizeChoice(raw: String?): String {
        val clean = raw?.trim()?.uppercase(Locale.ROOT).orEmpty()
        return if (clean in listOf("A", "B", "C", "D")) clean else ""
    }

    /**
     * Menghitung jumlah jawaban benar Pilihan Ganda nomor 1-40.
     * Benar = 1, Salah = 0, Kosong = 0. Tidak ada pengurangan nilai.
     */
    fun scoreMultipleChoice(answers: List<String>, keys: List<String>): Int {
        var correct = 0
        for (i in 0 until MAX_PG_SCORE) {
            val studentAns = normalizeChoice(answers.getOrNull(i))
            val keyAns = normalizeChoice(keys.getOrNull(i))
            if (studentAns.isNotEmpty() && keyAns.isNotEmpty() && studentAns == keyAns) {
                correct++
            }
        }
        return correct
    }

    /**
     * Menghitung skor per soal uraian tanpa membulatkan skor komponen sebelum dijumlahkan.
     */
    fun scoreSingleEssay(result: EssayQuestionResult, rubric: EssayRubric?): Double {
        val maxQ = rubric?.maxScore ?: result.components.sumOf { it.maxScore }
        return result.components
            .sumOf { it.score.coerceIn(0.0, it.maxScore) }
            .coerceIn(0.0, maxQ)
    }

    /**
     * Total skor uraian nomor 41-45 (maksimal 30 poin).
     */
    fun computeEssayTotal(
        results: List<EssayQuestionResult>,
        rubrics: List<EssayRubric> = defaultIpsClassIxRubrics()
    ): Double {
        val total = results.sumOf { res ->
            val rubric = rubrics.firstOrNull { it.number == res.number }
            scoreSingleEssay(res, rubric)
        }
        return total.coerceIn(0.0, MAX_ESSAY_SCORE)
    }

    /**
     * Total skor keseluruhan = Skor PG + Skor Uraian (maksimal 70).
     */
    fun computeTotalScore(pgScore: Int, essayScore: Double): Double {
        return (pgScore.coerceIn(0, MAX_PG_SCORE).toDouble() +
            essayScore.coerceIn(0.0, MAX_ESSAY_SCORE)).coerceIn(0.0, MAX_TOTAL_SCORE)
    }

    /**
     * Nilai akhir = (Total skor / 70) * 100.
     * Tidak dibulatkan pada komponen soal; pembulatan 2 desimal dilakukan pada nilai akhir.
     */
    fun computeFinalGrade(totalScore: Double): Double {
        val raw = (totalScore.coerceIn(0.0, MAX_TOTAL_SCORE) / MAX_TOTAL_SCORE) * 100.0
        return ((raw * 100.0).roundToInt()) / 100.0
    }

    fun formatGrade(grade: Double, useComma: Boolean = true): String {
        val formatted = String.format(Locale.US, "%.2f", grade)
        return if (useComma) formatted.replace('.', ',') else formatted
    }

    fun formatScore(score: Double): String {
        val rounded = ((score * 100.0).roundToInt()) / 100.0
        return if (rounded % 1.0 == 0.0) {
            rounded.toInt().toString()
        } else {
            String.format(Locale.US, "%.2f", rounded).trimEnd('0').trimEnd('.').replace('.', ',')
        }
    }

    fun recalculateSubmission(
        submission: Submission,
        assessment: Assessment
    ): Submission {
        val normalizedPg = List(MAX_PG_SCORE) { idx -> normalizeChoice(submission.pgAnswers.getOrNull(idx)) }
        val pgCorrect = scoreMultipleChoice(normalizedPg, assessment.pgKeys)
        val rubrics = assessment.essayRubrics.ifEmpty { defaultIpsClassIxRubrics() }
        val sanitizedEssays = rubrics.map { rubric ->
            val existing = submission.essayResults.firstOrNull { it.number == rubric.number }
            if (existing != null && existing.components.isNotEmpty()) {
                val alignedComponents = rubric.components.map { compRubric ->
                    val existingComp = existing.components.firstOrNull { it.id == compRubric.id }
                        ?: existing.components.firstOrNull { it.label == compRubric.label }
                    EssayComponentScore(
                        id = compRubric.id,
                        label = compRubric.label,
                        maxScore = compRubric.maxScore,
                        score = (existingComp?.score ?: 0.0).coerceIn(0.0, compRubric.maxScore),
                        reason = existingComp?.reason.orEmpty()
                    )
                }
                existing.copy(components = alignedComponents)
            } else {
                EssayQuestionResult(
                    number = rubric.number,
                    studentAnswerText = existing?.studentAnswerText.orEmpty(),
                    components = rubric.components.map {
                        EssayComponentScore(
                            id = it.id,
                            label = it.label,
                            maxScore = it.maxScore,
                            score = 0.0,
                            reason = ""
                        )
                    },
                    feedback = existing?.feedback.orEmpty(),
                    status = existing?.status ?: EssayCorrectionStatus.PERLU_VERIFIKASI.name,
                    verifiedByTeacher = existing?.verifiedByTeacher ?: false
                )
            }
        }
        val essayTotal = computeEssayTotal(sanitizedEssays, rubrics)
        val total = computeTotalScore(pgCorrect, essayTotal)
        val finalGrade = computeFinalGrade(total)

        val hasAnyInput = normalizedPg.any { it.isNotEmpty() } ||
            sanitizedEssays.any { it.studentAnswerText.isNotBlank() || it.components.any { c -> c.score > 0.0 } }
        val needsVerification = sanitizedEssays.any {
            it.status == EssayCorrectionStatus.PERLU_VERIFIKASI.name && !it.verifiedByTeacher
        }
        val status = when {
            !hasAnyInput -> GradingStatus.BELUM_DIKOREKSI.name
            needsVerification -> GradingStatus.PERLU_VERIFIKASI.name
            else -> GradingStatus.SELESAI.name
        }

        return submission.copy(
            pgAnswers = normalizedPg,
            pgCorrectCount = pgCorrect.toLong(),
            essayResults = sanitizedEssays,
            essayTotalScore = essayTotal,
            totalScore = total,
            finalGrade = finalGrade,
            gradingStatus = status
        )
    }

    /**
     * Rubrik resmi soal uraian nomor 41-45 (Total maksimal = 30 poin) sesuai pedoman penskoran.
     */
    fun defaultIpsClassIxRubrics(): List<EssayRubric> = listOf(
        EssayRubric(
            number = 41L,
            topic = "Pentingnya literasi finansial",
            prompt = "Sebutkan tiga alasan mengapa literasi finansial penting dimiliki oleh remaja!",
            keyAnswer = "Tiga dari: mengelola uang saku/penghasilan secara bijak; membentuk kebiasaan menabung dan merencanakan keuangan; membedakan kebutuhan (needs) dan keinginan (wants); menghindari perilaku konsumtif/boros/utang tidak sehat; mempersiapkan kemandirian finansial.",
            maxScore = 4.0,
            components = listOf(
                EssayComponentRubric("41_a1", "Alasan 1 yang benar & relevan", 1.0),
                EssayComponentRubric("41_a2", "Alasan 2 yang benar & relevan", 1.0),
                EssayComponentRubric("41_a3", "Alasan 3 yang benar & relevan", 1.0),
                EssayComponentRubric("41_bonus", "Kelengkapan & ketepatan 3 alasan sekaligus", 1.0)
            )
        ),
        EssayRubric(
            number = 42L,
            topic = "Bentuk-bentuk perubahan sosial",
            prompt = "Tentukan bentuk perubahan sosial pada fenomena (1) dan (2) berdasarkan perencanaan, serta fenomena (3) berdasarkan arah perkembangannya, disertai alasan masing-masing!",
            keyAnswer = "(1) Perubahan direncanakan (planned change) karena digerakkan agen perubahan (pemda/sekolah); (2) Perubahan tidak direncanakan (unplanned change) karena bencana alam tanpa kehendak masyarakat; (3) Perubahan regress (kemunduran) karena merusak lingkungan/merugikan masyarakat.",
            maxScore = 6.0,
            components = listOf(
                EssayComponentRubric("42_1_bentuk", "Fenomena (1): Bentuk perubahan direncanakan", 1.0),
                EssayComponentRubric("42_1_alasan", "Fenomena (1): Alasan agen perubahan / disengaja", 1.0),
                EssayComponentRubric("42_2_bentuk", "Fenomena (2): Bentuk perubahan tidak direncanakan", 1.0),
                EssayComponentRubric("42_2_alasan", "Fenomena (2): Alasan bencana alam tanpa disengaja", 1.0),
                EssayComponentRubric("42_3_bentuk", "Fenomena (3): Bentuk perubahan regress (kemunduran)", 1.0),
                EssayComponentRubric("42_3_alasan", "Fenomena (3): Alasan membawa kerugian/kerusakan", 1.0)
            )
        ),
        EssayRubric(
            number = 43L,
            topic = "Prinsip Respect, Educate, Protect (REP)",
            prompt = "Tentukan prinsip Respect, Educate, atau Protect yang dilanggar pada perilaku (a) Raisa, (b) Tono, dan (c) Bima, disertai alasannya!",
            keyAnswer = "(a) Respect: tidak bersikap sopan/menghargai orang lain meski di dunia maya; (b) Protect: tidak menjaga keamanan data pribadi & kata sandi; (c) Educate: tidak memahami & memverifikasi informasi sebelum menyebarkan.",
            maxScore = 6.0,
            components = listOf(
                EssayComponentRubric("43_a_prinsip", "Perilaku (a): Prinsip Respect", 1.0),
                EssayComponentRubric("43_a_alasan", "Perilaku (a): Alasan menghargai & tidak menghina", 1.0),
                EssayComponentRubric("43_b_prinsip", "Perilaku (b): Prinsip Protect", 1.0),
                EssayComponentRubric("43_b_alasan", "Perilaku (b): Alasan melindungi data pribadi/sandi", 1.0),
                EssayComponentRubric("43_c_prinsip", "Perilaku (c): Prinsip Educate", 1.0),
                EssayComponentRubric("43_c_alasan", "Perilaku (c): Alasan literasi/verifikasi sebelum berbagi", 1.0)
            )
        ),
        EssayRubric(
            number = 44L,
            topic = "Modernisasi, globalisasi, dan konsumerisme",
            prompt = "Berdasarkan kasus: a. Analisis keterkaitan globalisasi, modernisasi, dan konsumerisme; b. Dampak pada nilai dan norma; c. Satu sikap bijak beserta alasan!",
            keyAnswer = "a. Globalisasi memasukkan produk/gaya hidup asing, modernisasi mendorong memilih produk modern, memicu konsumerisme berdasar gengsi bukan kegunaan; b. Pergeseran nilai kesederhanaan->gengsi/merek dan gotong royong->individualistis; c. Sikap bijak kritis/membeli sesuai kebutuhan beserta alasan menjaga nilai luhur.",
            maxScore = 7.0,
            components = listOf(
                EssayComponentRubric("44_a_glob", "Bagian a: Konsep globalisasi dan modernisasi", 1.0),
                EssayComponentRubric("44_a_kons", "Bagian a: Konsep konsumerisme", 1.0),
                EssayComponentRubric("44_a_kaitan", "Bagian a: Keterkaitan logis ketiganya", 1.0),
                EssayComponentRubric("44_b_1", "Bagian b: Pergeseran nilai kesederhanaan ke gengsi/merek", 1.0),
                EssayComponentRubric("44_b_2", "Bagian b: Pergeseran gotong royong ke individualistis", 1.0),
                EssayComponentRubric("44_c_sikap", "Bagian c: Contoh sikap bijak yang relevan", 1.0),
                EssayComponentRubric("44_c_alasan", "Bagian c: Alasan yang sesuai menjaga nilai luhur", 1.0)
            )
        ),
        EssayRubric(
            number = 45L,
            topic = "Dampak ekonomi digital terhadap UMKM",
            prompt = "Berdasarkan kasus Ibu Maya: a. Dua dampak positif; b. Risiko beserta penyebabnya; c. Dua langkah pengamanan terkait prinsip REP atau literasi keuangan digital!",
            keyAnswer = "a. Memperluas pasar luar kota, mempermudah pembayaran/pencatatan rapi, efisiensi biaya; b. Risiko penipuan bukti transfer palsu karena transaksi tidak tatap muka & literasi keuangan digital masih rendah; c. Cek mutasi rekening resmi (Educate), jaga sandi/data pribadi (Protect), pakai fintech berizin OJK.",
            maxScore = 7.0,
            components = listOf(
                EssayComponentRubric("45_a_1", "Bagian a: Dampak positif 1 disertai analisis", 1.0),
                EssayComponentRubric("45_a_2", "Bagian a: Dampak positif 2 disertai analisis", 1.0),
                EssayComponentRubric("45_b_risiko", "Bagian b: Identifikasi risiko penipuan/transfer palsu", 1.0),
                EssayComponentRubric("45_b_sebab", "Bagian b: Penyebab (tidak tatap muka / literasi kurang)", 1.0),
                EssayComponentRubric("45_c_l1", "Bagian c: Langkah pengamanan 1 yang tepat", 1.0),
                EssayComponentRubric("45_c_l2", "Bagian c: Langkah pengamanan 2 yang tepat", 1.0),
                EssayComponentRubric("45_c_kaitan", "Bagian c: Keterkaitan dengan prinsip REP / literasi keuangan digital", 1.0)
            )
        )
    )
}
