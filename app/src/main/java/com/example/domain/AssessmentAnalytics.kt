package com.example.domain

import com.example.model.Assessment
import com.example.model.GradingStatus
import com.example.model.Student
import com.example.model.Submission

data class GradeBucket(
    val label: String,
    val count: Int
)

data class PgItemStat(
    val number: Int,
    val topic: String,
    val key: String,
    val correctCount: Int,
    val totalAttempted: Int,
    val accuracyPercent: Double
)

data class EssayItemStat(
    val number: Long,
    val topic: String,
    val maxScore: Double,
    val averageScore: Double,
    val masteryPercent: Double
)

data class AssessmentAnalyticsReport(
    val totalStudents: Int,
    val gradedCount: Int,
    val needsVerificationCount: Int,
    val ungradedCount: Int,
    val averageGrade: Double,
    val highestGrade: Double,
    val lowestGrade: Double,
    val kktp: Double,
    val passedKktpCount: Int,
    val failedKktpCount: Int,
    val passRatePercent: Double,
    val distributionBuckets: List<GradeBucket>,
    val pgItemStats: List<PgItemStat>,
    val essayItemStats: List<EssayItemStat>,
    val masteredTopics: List<String>,
    val reinforcementTopics: List<String>
)

object AssessmentAnalytics {

    fun analyze(
        assessment: Assessment?,
        students: List<Student>,
        submissions: List<Submission>,
        kktp: Double
    ): AssessmentAnalyticsReport {
        val relevantSubs = if (assessment != null) {
            submissions.filter { it.assessmentId == assessment.id }
        } else {
            submissions
        }

        val studentIds = students.map { it.id }.toSet()
        val activeSubs = relevantSubs.filter { it.studentId in studentIds }

        val gradedSubs = activeSubs.filter {
            it.gradingStatus == GradingStatus.SELESAI.name ||
                it.gradingStatus == GradingStatus.PERLU_VERIFIKASI.name
        }
        val needsVerifCount = activeSubs.count { it.gradingStatus == GradingStatus.PERLU_VERIFIKASI.name }
        val gradedDoneCount = activeSubs.count { it.gradingStatus == GradingStatus.SELESAI.name }
        val ungradedCount = (students.size - gradedSubs.size).coerceAtLeast(0)

        val grades = gradedSubs.map { it.finalGrade }
        val average = if (grades.isNotEmpty()) grades.average() else 0.0
        val highest = grades.maxOrNull() ?: 0.0
        val lowest = grades.minOrNull() ?: 0.0

        val passed = grades.count { it >= kktp }
        val failed = grades.count { it < kktp }
        val passRate = if (grades.isNotEmpty()) (passed.toDouble() / grades.size) * 100.0 else 0.0

        val buckets = listOf(
            GradeBucket("< 60", grades.count { it < 60.0 }),
            GradeBucket("60–69", grades.count { it >= 60.0 && it < 70.0 }),
            GradeBucket("70–79", grades.count { it >= 70.0 && it < 80.0 }),
            GradeBucket("80–89", grades.count { it >= 80.0 && it < 90.0 }),
            GradeBucket("90–100", grades.count { it >= 90.0 })
        )

        val pgStats = (0 until ScoringEngine.MAX_PG_SCORE).map { index ->
            val key = assessment?.pgKeys?.getOrNull(index).orEmpty()
            val topic = assessment?.pgTopics?.getOrNull(index)?.ifBlank { "Soal PG #${index + 1}" }
                ?: "Soal PG #${index + 1}"
            val attempted = gradedSubs.size
            val correct = gradedSubs.count {
                val ans = ScoringEngine.normalizeChoice(it.pgAnswers.getOrNull(index))
                ans.isNotEmpty() && key.isNotEmpty() && ans == key
            }
            val pct = if (attempted > 0) (correct.toDouble() / attempted) * 100.0 else 0.0
            PgItemStat(
                number = index + 1,
                topic = topic,
                key = key,
                correctCount = correct,
                totalAttempted = attempted,
                accuracyPercent = pct
            )
        }

        val rubrics = assessment?.essayRubrics?.ifEmpty { ScoringEngine.defaultIpsClassIxRubrics() }
            ?: ScoringEngine.defaultIpsClassIxRubrics()

        val essayStats = rubrics.map { rubric ->
            val scores = gradedSubs.mapNotNull { sub ->
                sub.essayResults.firstOrNull { it.number == rubric.number }?.let {
                    ScoringEngine.scoreSingleEssay(it, rubric)
                }
            }
            val avgScore = if (scores.isNotEmpty()) scores.average() else 0.0
            val mastery = if (rubric.maxScore > 0) (avgScore / rubric.maxScore) * 100.0 else 0.0
            EssayItemStat(
                number = rubric.number,
                topic = rubric.topic,
                maxScore = rubric.maxScore,
                averageScore = avgScore,
                masteryPercent = mastery
            )
        }

        val topicMastery = mutableMapOf<String, MutableList<Double>>()
        pgStats.filter { it.totalAttempted > 0 && it.key.isNotEmpty() }.forEach { stat ->
            topicMastery.getOrPut(stat.topic) { mutableListOf() }.add(stat.accuracyPercent)
        }
        if (gradedSubs.isNotEmpty()) {
            essayStats.forEach { stat ->
                topicMastery.getOrPut(stat.topic) { mutableListOf() }.add(stat.masteryPercent)
            }
        }

        val averagedTopics = topicMastery.mapValues { (_, list) -> list.average() }
        val mastered = averagedTopics.filter { it.value >= 75.0 }.keys.toList()
        val reinforcement = averagedTopics.filter { it.value < 75.0 }.keys.toList()

        return AssessmentAnalyticsReport(
            totalStudents = students.size,
            gradedCount = gradedDoneCount,
            needsVerificationCount = needsVerifCount,
            ungradedCount = ungradedCount,
            averageGrade = average,
            highestGrade = highest,
            lowestGrade = lowest,
            kktp = kktp,
            passedKktpCount = passed,
            failedKktpCount = failed,
            passRatePercent = passRate,
            distributionBuckets = buckets,
            pgItemStats = pgStats,
            essayItemStats = essayStats,
            masteredTopics = mastered,
            reinforcementTopics = reinforcement
        )
    }
}
