package com.example.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

enum class GradingStatus(val label: String) {
    BELUM_DIKOREKSI("Belum Dikoreksi"),
    PERLU_VERIFIKASI("Perlu Verifikasi Guru"),
    SELESAI("Selesai Dikoreksi");

    companion object {
        fun fromRaw(raw: String?): GradingStatus =
            entries.firstOrNull { it.name == raw } ?: BELUM_DIKOREKSI
    }
}

enum class EssayCorrectionStatus(val label: String) {
    OTOMATIS("Otomatis"),
    PERLU_VERIFIKASI("Perlu Verifikasi Guru");

    companion object {
        fun fromRaw(raw: String?): EssayCorrectionStatus =
            entries.firstOrNull { it.name == raw } ?: PERLU_VERIFIKASI
    }
}

enum class LjkDirection(val label: String) {
    VERTIKAL("Vertikal (Atas ke Bawah)"),
    HORIZONTAL("Horizontal (Kiri ke Kanan)");

    companion object {
        fun fromRaw(raw: String?): LjkDirection =
            entries.firstOrNull { it.name == raw } ?: VERTIKAL
    }
}

@Keep
@IgnoreExtraProperties
data class TeacherSettings(
    @DocumentId val id: String = "default",
    val userId: String = "",
    val teacherName: String = "Tifa Wisanti, S.Pd., M.Pd.",
    val schoolName: String = "SMP Islam Bustanul Ulum Pakusari",
    val academicYear: String = "2026/2027",
    val kktp: Double = 75.0,
    val kktpConfirmedByTeacher: Boolean = false,
    val ljkColumns: Long = 4L,
    val ljkDirection: String = LjkDirection.VERTIKAL.name,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class EssayComponentRubric(
    val id: String = "",
    val label: String = "",
    val maxScore: Double = 1.0
)

@Keep
@IgnoreExtraProperties
data class EssayRubric(
    val number: Long = 41L,
    val topic: String = "",
    val prompt: String = "",
    val keyAnswer: String = "",
    val maxScore: Double = 4.0,
    val components: List<EssayComponentRubric> = emptyList()
)

@Keep
@IgnoreExtraProperties
data class Assessment(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "Asesmen Sumatif Akhir Semester Ganjil IPS IX",
    val subject: String = "Ilmu Pengetahuan Sosial (IPS)",
    val gradeClass: String = "IX (Sembilan)",
    val academicYear: String = "2026/2027",
    val teacherName: String = "Tifa Wisanti, S.Pd., M.Pd.",
    val durationMinutes: Long = 120L,
    val sourceSoalFileName: String = "",
    val sourceKisiFileName: String = "",
    val pgKeys: List<String> = List(40) { "" },
    val pgTopics: List<String> = List(40) { "" },
    val pgQuestionSummaries: List<String> = List(40) { "" },
    val essayRubrics: List<EssayRubric> = emptyList(),
    val extractionWarnings: List<String> = emptyList(),
    val confirmedByTeacher: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class Student(
    @DocumentId val id: String = "",
    val userId: String = "",
    val name: String = "",
    val className: String = "IX A",
    val absentNumber: Long = 1L,
    val nisn: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class EssayComponentScore(
    val id: String = "",
    val label: String = "",
    val maxScore: Double = 1.0,
    val score: Double = 0.0,
    val reason: String = ""
)

@Keep
@IgnoreExtraProperties
data class EssayQuestionResult(
    val number: Long = 41L,
    val studentAnswerText: String = "",
    val components: List<EssayComponentScore> = emptyList(),
    val feedback: String = "",
    val status: String = EssayCorrectionStatus.PERLU_VERIFIKASI.name,
    val verifiedByTeacher: Boolean = false
) {
    fun sumScore(maxQuestionScore: Double): Double =
        components.sumOf { it.score.coerceIn(0.0, it.maxScore) }.coerceIn(0.0, maxQuestionScore)
}

@Keep
@IgnoreExtraProperties
data class Submission(
    @DocumentId val id: String = "",
    val userId: String = "",
    val assessmentId: String = "",
    val studentId: String = "",
    val studentName: String = "",
    val studentClass: String = "",
    val absentNumber: Long = 1L,
    val pgAnswers: List<String> = List(40) { "" },
    val pgCorrectCount: Long = 0L,
    val essayResults: List<EssayQuestionResult> = emptyList(),
    val essayTotalScore: Double = 0.0,
    val totalScore: Double = 0.0,
    val finalGrade: Double = 0.0,
    val teacherNote: String = "",
    val pgPhotoPath: String = "",
    val essayPhotoPaths: List<String> = emptyList(),
    val gradingStatus: String = GradingStatus.BELUM_DIKOREKSI.name,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)
