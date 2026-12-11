package com.example

import com.example.domain.AssessmentAnalytics
import com.example.domain.ScoringEngine
import com.example.model.Assessment
import com.example.model.EssayComponentScore
import com.example.model.EssayCorrectionStatus
import com.example.model.EssayQuestionResult
import com.example.model.GradingStatus
import com.example.model.Student
import com.example.model.Submission
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ExampleUnitTest {

    @Test
    fun pgScoring_countsCorrectOnly_ignoresWrongAndBlank() {
        val keys = List(40) { idx ->
            when (idx % 4) {
                0 -> "A"
                1 -> "B"
                2 -> "C"
                else -> "D"
            }
        }
        val answers = MutableList(40) { idx -> keys[idx] }
        // Make 5 wrong and 3 blank -> 32 correct
        answers[0] = "B"
        answers[1] = "C"
        answers[2] = "D"
        answers[3] = "A"
        answers[4] = "C"
        answers[5] = ""
        answers[6] = "  "
        answers[7] = "INVALID"

        val score = ScoringEngine.scoreMultipleChoice(answers, keys)
        assertEquals(32, score)
    }

    @Test
    fun defaultRubrics_matchOfficialMaxScores_total30() {
        val rubrics = ScoringEngine.defaultIpsClassIxRubrics()
        assertEquals(5, rubrics.size)
        assertEquals(4.0, rubrics[0].maxScore, 0.001)  // 41: max 4
        assertEquals(6.0, rubrics[1].maxScore, 0.001)  // 42: max 6
        assertEquals(6.0, rubrics[2].maxScore, 0.001)  // 43: max 6
        assertEquals(7.0, rubrics[3].maxScore, 0.001)  // 44: max 7
        assertEquals(7.0, rubrics[4].maxScore, 0.001)  // 45: max 7
        assertEquals(30.0, rubrics.sumOf { it.maxScore }, 0.001)
    }

    @Test
    fun finalGradeFormula_matchesPromptExample_32PgPlus24EssayEquals80() {
        val total = ScoringEngine.computeTotalScore(pgScore = 32, essayScore = 24.0)
        assertEquals(56.0, total, 0.001)

        val finalGrade = ScoringEngine.computeFinalGrade(total)
        assertEquals(80.0, finalGrade, 0.001)
        assertEquals("80,00", ScoringEngine.formatGrade(finalGrade))
    }

    @Test
    fun essayScoring_clampsComponentMax_andAvoidsIntermediateRounding() {
        val rubrics = ScoringEngine.defaultIpsClassIxRubrics()
        val r41 = EssayQuestionResult(
            number = 41L,
            studentAnswerText = "Mengelola uang saku, menabung, dan menghindari utang.",
            components = rubrics[0].components.mapIndexed { idx, comp ->
                // Try exceeding maxScore on first component
                EssayComponentScore(
                    id = comp.id,
                    label = comp.label,
                    maxScore = comp.maxScore,
                    score = if (idx == 0) 5.0 else 0.5,
                    reason = "Sesuai"
                )
            },
            status = EssayCorrectionStatus.OTOMATIS.name,
            verifiedByTeacher = true
        )
        // Clamped: 1.0 + 0.5 + 0.5 + 0.5 = 2.5 (not rounded to 3 before summation)
        val q41Score = ScoringEngine.scoreSingleEssay(r41, rubrics[0])
        assertEquals(2.5, q41Score, 0.001)

        val essayTotal = ScoringEngine.computeEssayTotal(listOf(r41), rubrics)
        assertEquals(2.5, essayTotal, 0.001)

        val total = ScoringEngine.computeTotalScore(30, essayTotal) // 32.5 / 70
        val expectedGrade = (((32.5 / 70.0) * 100.0) * 100.0).let { kotlin.math.round(it) / 100.0 }
        assertEquals(expectedGrade, ScoringEngine.computeFinalGrade(total), 0.001)
    }

    @Test
    fun recalculateSubmission_updatesTotalsAndStatusCorrectly() {
        val rubrics = ScoringEngine.defaultIpsClassIxRubrics()
        val keys = List(40) { "A" }
        val assessment = Assessment(
            id = "asm_1",
            pgKeys = keys,
            essayRubrics = rubrics,
            confirmedByTeacher = true
        )
        val answers = MutableList(40) { if (it < 32) "A" else "B" }
        // Build 24 points across essays (4 + 6 + 6 + 4 + 4 = 24)
        val essayResults = listOf(
            EssayQuestionResult(
                number = 41L,
                studentAnswerText = "Lengkap",
                components = rubrics[0].components.map { EssayComponentScore(it.id, it.label, it.maxScore, it.maxScore) },
                status = EssayCorrectionStatus.OTOMATIS.name,
                verifiedByTeacher = true
            ),
            EssayQuestionResult(
                number = 42L,
                studentAnswerText = "Lengkap",
                components = rubrics[1].components.map { EssayComponentScore(it.id, it.label, it.maxScore, it.maxScore) },
                status = EssayCorrectionStatus.OTOMATIS.name,
                verifiedByTeacher = true
            ),
            EssayQuestionResult(
                number = 43L,
                studentAnswerText = "Lengkap",
                components = rubrics[2].components.map { EssayComponentScore(it.id, it.label, it.maxScore, it.maxScore) },
                status = EssayCorrectionStatus.OTOMATIS.name,
                verifiedByTeacher = true
            ),
            EssayQuestionResult(
                number = 44L,
                studentAnswerText = "Sebagian",
                components = rubrics[3].components.mapIndexed { idx, c ->
                    EssayComponentScore(c.id, c.label, c.maxScore, if (idx < 4) 1.0 else 0.0)
                },
                status = EssayCorrectionStatus.PERLU_VERIFIKASI.name,
                verifiedByTeacher = false
            ),
            EssayQuestionResult(
                number = 45L,
                studentAnswerText = "Sebagian",
                components = rubrics[4].components.mapIndexed { idx, c ->
                    EssayComponentScore(c.id, c.label, c.maxScore, if (idx < 4) 1.0 else 0.0)
                },
                status = EssayCorrectionStatus.OTOMATIS.name,
                verifiedByTeacher = true
            )
        )

        val submission = Submission(
            assessmentId = "asm_1",
            studentId = "stu_1",
            pgAnswers = answers,
            essayResults = essayResults
        )

        val recalculated = ScoringEngine.recalculateSubmission(submission, assessment)
        assertEquals(32L, recalculated.pgCorrectCount)
        assertEquals(24.0, recalculated.essayTotalScore, 0.001)
        assertEquals(56.0, recalculated.totalScore, 0.001)
        assertEquals(80.0, recalculated.finalGrade, 0.001)
        assertEquals(GradingStatus.PERLU_VERIFIKASI.name, recalculated.gradingStatus)

        // Once teacher verifies item 44, overall gradingStatus becomes SELESAI
        val verifiedEssays = recalculated.essayResults.map { it.copy(verifiedByTeacher = true) }
        val verified = ScoringEngine.recalculateSubmission(recalculated.copy(essayResults = verifiedEssays), assessment)
        assertEquals(GradingStatus.SELESAI.name, verified.gradingStatus)
    }

    @Test
    fun analyticsReport_calculatesClassMetricsAndKktpPassRate() {
        val assessment = Assessment(
            id = "asm_1",
            pgKeys = List(40) { "A" },
            pgTopics = List(40) { if (it < 20) "Perubahan Sosial" else "Ekonomi Digital" },
            essayRubrics = ScoringEngine.defaultIpsClassIxRubrics(),
            confirmedByTeacher = true
        )
        val students = listOf(
            Student(id = "s1", name = "Andi", className = "IX A", absentNumber = 1),
            Student(id = "s2", name = "Budi", className = "IX A", absentNumber = 2),
            Student(id = "s3", name = "Citra", className = "IX A", absentNumber = 3)
        )
        val subs = listOf(
            Submission(
                assessmentId = "asm_1",
                studentId = "s1",
                pgAnswers = List(40) { "A" },
                pgCorrectCount = 35,
                essayTotalScore = 25.0,
                totalScore = 60.0,
                finalGrade = 85.71,
                gradingStatus = GradingStatus.SELESAI.name
            ),
            Submission(
                assessmentId = "asm_1",
                studentId = "s2",
                pgAnswers = List(40) { if (it < 20) "A" else "B" },
                pgCorrectCount = 20,
                essayTotalScore = 15.0,
                totalScore = 35.0,
                finalGrade = 50.0,
                gradingStatus = GradingStatus.PERLU_VERIFIKASI.name
            )
        )

        val report = AssessmentAnalytics.analyze(assessment, students, subs, kktp = 75.0)
        assertEquals(3, report.totalStudents)
        assertEquals(1, report.gradedCount)
        assertEquals(1, report.needsVerificationCount)
        assertEquals(1, report.ungradedCount)
        assertEquals(85.71, report.highestGrade, 0.01)
        assertEquals(50.0, report.lowestGrade, 0.01)
        assertEquals(1, report.passedKktpCount)
        assertEquals(1, report.failedKktpCount)
        assertEquals(50.0, report.passRatePercent, 0.01)
        assertTrue(report.masteredTopics.contains("Perubahan Sosial"))
    }
}
