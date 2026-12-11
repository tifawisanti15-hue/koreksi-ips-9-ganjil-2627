package com.example.util

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import androidx.core.content.FileProvider
import com.example.domain.ScoringEngine
import com.example.model.Assessment
import com.example.model.Student
import com.example.model.Submission
import com.example.model.TeacherSettings
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStream

object PdfReportHelper {

    private const val PAGE_W = 595 // A4 width in points (72 dpi)
    private const val PAGE_H = 842 // A4 height in points
    private const val MARGIN = 36f

    fun generateStudentReportPdf(
        output: OutputStream,
        settings: TeacherSettings,
        assessment: Assessment,
        student: Student,
        submission: Submission
    ) {
        val doc = PdfDocument()
        var pageNumber = 1
        var page = doc.startPage(PdfDocument.PageInfo.Builder(PAGE_W, PAGE_H, pageNumber).create())
        var canvas = page.canvas
        var y = MARGIN

        val titlePaint = Paint().apply {
            color = Color.parseColor("#0F294A")
            textSize = 14f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val subtitlePaint = Paint().apply {
            color = Color.parseColor("#1E4476")
            textSize = 11f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val bodyPaint = Paint().apply {
            color = Color.parseColor("#111827")
            textSize = 9.5f
        }
        val mutedPaint = Paint().apply {
            color = Color.parseColor("#4B5563")
            textSize = 8.5f
        }
        val greenPaint = Paint().apply {
            color = Color.parseColor("#0F9D68")
            textSize = 9.5f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val redPaint = Paint().apply {
            color = Color.parseColor("#DC2626")
            textSize = 9.5f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val linePaint = Paint().apply {
            color = Color.parseColor("#CBD5E1")
            strokeWidth = 1f
        }

        fun ensureSpace(needed: Float) {
            if (y + needed > PAGE_H - MARGIN) {
                doc.finishPage(page)
                pageNumber++
                page = doc.startPage(PdfDocument.PageInfo.Builder(PAGE_W, PAGE_H, pageNumber).create())
                canvas = page.canvas
                y = MARGIN
            }
        }

        fun drawWrapped(text: String, x: Float, maxWidth: Float, paint: Paint, lineHeight: Float = 13f) {
            val words = text.split(" ")
            var line = ""
            for (w in words) {
                val test = if (line.isEmpty()) w else "$line $w"
                if (paint.measureText(test) > maxWidth) {
                    ensureSpace(lineHeight)
                    canvas.drawText(line, x, y, paint)
                    y += lineHeight
                    line = w
                } else {
                    line = test
                }
            }
            if (line.isNotEmpty()) {
                ensureSpace(lineHeight)
                canvas.drawText(line, x, y, paint)
                y += lineHeight
            }
        }

        // Header
        canvas.drawText("LAPORAN HASIL KOREKSI ASESMEN IPS KELAS IX", MARGIN, y, titlePaint)
        y += 16f
        canvas.drawText("${settings.schoolName} | Tahun Pelajaran ${assessment.academicYear}", MARGIN, y, mutedPaint)
        y += 13f
        canvas.drawText("Mata Pelajaran: ${assessment.subject} | Guru: ${settings.teacherName}", MARGIN, y, mutedPaint)
        y += 10f
        canvas.drawLine(MARGIN, y, PAGE_W - MARGIN, y, linePaint)
        y += 16f

        // Student Identity & Final Score Summary
        canvas.drawText("Nama Peserta Didik : ${student.name}", MARGIN, y, subtitlePaint)
        canvas.drawText("Nilai Akhir: ${ScoringEngine.formatGrade(submission.finalGrade)}", 390f, y, titlePaint)
        y += 15f
        canvas.drawText("Kelas / No. Absen  : ${student.className} / ${student.absentNumber}   NISN: ${student.nisn.ifBlank { "-" }}", MARGIN, y, bodyPaint)
        y += 14f
        canvas.drawText(
            "Skor PG: ${submission.pgCorrectCount}/40  |  Skor Uraian: ${ScoringEngine.formatScore(submission.essayTotalScore)}/30  |  Total Skor: ${ScoringEngine.formatScore(submission.totalScore)}/70",
            MARGIN, y, bodyPaint
        )
        y += 16f
        canvas.drawLine(MARGIN, y, PAGE_W - MARGIN, y, linePaint)
        y += 16f

        // PG Grid (1-40 in 4 columns x 10 rows)
        canvas.drawText("A. RINCIAN JAWABAN PILIHAN GANDA (NOMOR 1–40)", MARGIN, y, subtitlePaint)
        y += 14f
        val colW = (PAGE_W - 2 * MARGIN) / 4f
        for (row in 0 until 10) {
            ensureSpace(14f)
            for (col in 0 until 4) {
                val num = col * 10 + row + 1
                val idx = num - 1
                val ans = submission.pgAnswers.getOrNull(idx).orEmpty().ifBlank { "-" }
                val key = assessment.pgKeys.getOrNull(idx).orEmpty().ifBlank { "-" }
                val isCorrect = ans != "-" && ans == key
                val statusLabel = if (isCorrect) "Benar" else "Salah"
                val x = MARGIN + col * colW
                canvas.drawText("$num. $ans (K:$key) $statusLabel", x, y, if (isCorrect) greenPaint else redPaint)
            }
            y += 13f
        }
        y += 10f
        canvas.drawLine(MARGIN, y, PAGE_W - MARGIN, y, linePaint)
        y += 16f

        // Essay Breakdown
        canvas.drawText("B. RINCIAN KOREKSI SOAL URAIAN (NOMOR 41–45)", MARGIN, y, subtitlePaint)
        y += 16f

        val rubrics = assessment.essayRubrics.ifEmpty { ScoringEngine.defaultIpsClassIxRubrics() }
        rubrics.forEach { rubric ->
            val res = submission.essayResults.firstOrNull { it.number == rubric.number }
            val qScore = res?.let { ScoringEngine.scoreSingleEssay(it, rubric) } ?: 0.0
            ensureSpace(45f)
            canvas.drawText(
                "Nomor ${rubric.number} - ${rubric.topic} (Skor: ${ScoringEngine.formatScore(qScore)} / ${ScoringEngine.formatScore(rubric.maxScore)})",
                MARGIN, y, subtitlePaint
            )
            y += 13f
            drawWrapped("Jawaban Siswa: ${res?.studentAnswerText?.ifBlank { "-" } ?: "-"}", MARGIN, PAGE_W - 2 * MARGIN, bodyPaint)
            res?.components?.forEach { comp ->
                drawWrapped(
                    "  • ${comp.label}: ${ScoringEngine.formatScore(comp.score)}/${ScoringEngine.formatScore(comp.maxScore)} — ${comp.reason}",
                    MARGIN + 6f, PAGE_W - 2 * MARGIN - 6f, mutedPaint
                )
            }
            if (!res?.feedback.isNullOrBlank()) {
                drawWrapped("Catatan Umpan Balik: ${res.feedback}", MARGIN, PAGE_W - 2 * MARGIN, mutedPaint)
            }
            y += 8f
        }

        if (submission.teacherNote.isNotBlank()) {
            ensureSpace(30f)
            canvas.drawText("Catatan Guru:", MARGIN, y, subtitlePaint)
            y += 13f
            drawWrapped(submission.teacherNote, MARGIN, PAGE_W - 2 * MARGIN, bodyPaint)
        }

        doc.finishPage(page)
        doc.writeTo(output)
        doc.close()
    }

    fun generateClassRecapPdf(
        output: OutputStream,
        settings: TeacherSettings,
        assessment: Assessment?,
        students: List<Student>,
        submissions: List<Submission>
    ) {
        val doc = PdfDocument()
        var pageNumber = 1
        var page = doc.startPage(PdfDocument.PageInfo.Builder(PAGE_W, PAGE_H, pageNumber).create())
        var canvas = page.canvas
        var y = MARGIN

        val titlePaint = Paint().apply {
            color = Color.parseColor("#0F294A")
            textSize = 13f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val headerPaint = Paint().apply {
            color = Color.parseColor("#0F294A")
            textSize = 8f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val cellPaint = Paint().apply {
            color = Color.parseColor("#111827")
            textSize = 8f
        }
        val linePaint = Paint().apply {
            color = Color.parseColor("#CBD5E1")
            strokeWidth = 0.8f
        }

        fun drawHeader() {
            canvas.drawText("REKAPITULASI NILAI ASESMEN SUMATIF IPS KELAS IX", MARGIN, y, titlePaint)
            y += 14f
            canvas.drawText("${settings.schoolName} | ${assessment?.title ?: "Asesmen IPS IX"} | KKTP: ${ScoringEngine.formatGrade(settings.kktp)}", MARGIN, y, cellPaint)
            y += 14f
            val cols = listOf("No", "Abs", "Nama Peserta Didik", "Kls", "PG", "41", "42", "43", "44", "45", "Uraian", "Total", "Nilai")
            val xs = listOf(36f, 54f, 76f, 210f, 240f, 266f, 290f, 314f, 338f, 362f, 390f, 434f, 480f)
            cols.forEachIndexed { idx, label -> canvas.drawText(label, xs[idx], y, headerPaint) }
            y += 6f
            canvas.drawLine(MARGIN, y, PAGE_W - MARGIN, y, linePaint)
            y += 12f
        }

        drawHeader()
        val subByStudent = submissions.associateBy { it.studentId }
        val sorted = students.sortedWith(compareBy({ it.className }, { it.absentNumber }, { it.name }))
        val rubrics = assessment?.essayRubrics?.ifEmpty { ScoringEngine.defaultIpsClassIxRubrics() }
            ?: ScoringEngine.defaultIpsClassIxRubrics()
        val xs = listOf(36f, 54f, 76f, 210f, 240f, 266f, 290f, 314f, 338f, 362f, 390f, 434f, 480f)

        sorted.forEachIndexed { idx, student ->
            if (y > PAGE_H - MARGIN - 20f) {
                doc.finishPage(page)
                pageNumber++
                page = doc.startPage(PdfDocument.PageInfo.Builder(PAGE_W, PAGE_H, pageNumber).create())
                canvas = page.canvas
                y = MARGIN
                drawHeader()
            }
            val sub = subByStudent[student.id]
            val eScores = (41L..45L).map { num ->
                val res = sub?.essayResults?.firstOrNull { it.number == num }
                val r = rubrics.firstOrNull { it.number == num }
                if (res != null) ScoringEngine.formatScore(ScoringEngine.scoreSingleEssay(res, r)) else "-"
            }
            val vals = listOf(
                (idx + 1).toString(),
                student.absentNumber.toString(),
                student.name.take(24),
                student.className.take(5),
                sub?.pgCorrectCount?.toString() ?: "-",
                eScores[0], eScores[1], eScores[2], eScores[3], eScores[4],
                if (sub != null) ScoringEngine.formatScore(sub.essayTotalScore) else "-",
                if (sub != null) ScoringEngine.formatScore(sub.totalScore) else "-",
                if (sub != null) ScoringEngine.formatGrade(sub.finalGrade) else "-"
            )
            vals.forEachIndexed { i, v -> canvas.drawText(v, xs[i], y, cellPaint) }
            y += 14f
        }

        doc.finishPage(page)
        doc.writeTo(output)
        doc.close()
    }

    fun shareExportedFile(context: Context, file: File, mimeType: String, chooserTitle: String) {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, chooserTitle))
    }

    fun createExportFile(context: Context, fileName: String): File {
        val dir = File(context.filesDir, "exports")
        if (!dir.exists()) dir.mkdirs()
        return File(dir, fileName)
    }
}
