package com.example.data

import android.content.Context
import com.example.R
import com.example.domain.ScoringEngine
import com.example.model.Assessment
import com.example.model.EssayRubric
import com.example.model.EssayQuestionResult
import com.example.model.LjkDirection
import com.example.model.Student
import com.example.model.Submission
import com.example.model.TeacherSettings
import com.example.util.BackupPayload
import com.example.util.ImportedStudentDraft
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.util.UUID

class CerdasIpsRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("Guru harus masuk dengan akun Google terlebih dahulu.")

    private fun sanitizeDocId(raw: String): String =
        raw.replace(Regex("[^a-zA-Z0-9_\\-]"), "_")
            .take(120)
            .ifBlank { UUID.randomUUID().toString().replace("-", "") }

    // --- SETTINGS ---

    fun observeSettings(userId: String): Flow<TeacherSettings> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Sesi pengguna tidak cocok." }
        val path = "users/$uid/settings/default"
        emitAll(
            db.collection("users").document(uid).collection("settings").document("default")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObject(TeacherSettings::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        ?: TeacherSettings(userId = uid)
                }
                .catch { error ->
                    handleFlowError(error, OperationType.GET, path, uid)
                    throw error
                }
        )
    }

    suspend fun saveSettings(userId: String, settings: TeacherSettings): Result<Unit> {
        val docPath = "users/$userId/settings/default"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Sesi pengguna tidak cocok." }
            val docRef = db.collection("users").document(uid).collection("settings").document("default")
            val existing = docRef.get().await()
            val dir = if (settings.ljkDirection == LjkDirection.HORIZONTAL.name) "HORIZONTAL" else "VERTIKAL"
            if (existing.exists()) {
                docRef.update(
                    mapOf(
                        "teacherName" to settings.teacherName.trim().ifBlank { "Tifa Wisanti, S.Pd., M.Pd." }.take(120),
                        "schoolName" to settings.schoolName.trim().ifBlank { "SMP Islam Bustanul Ulum Pakusari" }.take(160),
                        "academicYear" to settings.academicYear.trim().ifBlank { "2026/2027" }.take(30),
                        "kktp" to settings.kktp.coerceIn(0.0, 100.0),
                        "kktpConfirmedByTeacher" to settings.kktpConfirmedByTeacher,
                        "ljkColumns" to settings.ljkColumns.coerceIn(1L, 4L),
                        "ljkDirection" to dir,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                docRef.set(
                    mapOf(
                        "userId" to uid,
                        "teacherName" to settings.teacherName.trim().ifBlank { "Tifa Wisanti, S.Pd., M.Pd." }.take(120),
                        "schoolName" to settings.schoolName.trim().ifBlank { "SMP Islam Bustanul Ulum Pakusari" }.take(160),
                        "academicYear" to settings.academicYear.trim().ifBlank { "2026/2027" }.take(30),
                        "kktp" to settings.kktp.coerceIn(0.0, 100.0),
                        "kktpConfirmedByTeacher" to settings.kktpConfirmedByTeacher,
                        "ljkColumns" to settings.ljkColumns.coerceIn(1L, 4L),
                        "ljkDirection" to dir,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    // --- ASSESSMENTS ---

    fun observeAssessments(userId: String): Flow<List<Assessment>> = flow {
        val uid = requireUserId()
        check(uid == userId)
        val path = "users/$uid/assessments"
        emitAll(
            db.collection("users").document(uid).collection("assessments")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(Assessment::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    handleFlowError(error, OperationType.LIST, path, uid)
                    throw error
                }
        )
    }

    suspend fun saveAssessment(userId: String, assessment: Assessment): Result<String> {
        val isNew = assessment.id.isBlank()
        val docId = if (isNew) sanitizeDocId("asm_${System.currentTimeMillis()}") else sanitizeDocId(assessment.id)
        val docPath = "users/$userId/assessments/$docId"
        return try {
            val uid = requireUserId()
            check(uid == userId)
            val docRef = db.collection("users").document(uid).collection("assessments").document(docId)
            val rubricsMaps = assessment.essayRubrics.take(10).map { rubricToMap(it) }
            val pgKeys = assessment.pgKeys.take(40).map { ScoringEngine.normalizeChoice(it) }
            val pgTopics = assessment.pgTopics.take(40).map { it.take(120) }
            val pgSummaries = assessment.pgQuestionSummaries.take(40).map { it.take(300) }
            val warnings = assessment.extractionWarnings.take(50).map { it.take(300) }

            val existing = if (!isNew) docRef.get().await() else null
            if (existing != null && existing.exists()) {
                docRef.update(
                    mapOf(
                        "title" to assessment.title.trim().ifBlank { "Asesmen IPS IX" }.take(200),
                        "subject" to assessment.subject.trim().ifBlank { "Ilmu Pengetahuan Sosial (IPS)" }.take(120),
                        "gradeClass" to assessment.gradeClass.trim().ifBlank { "IX" }.take(40),
                        "academicYear" to assessment.academicYear.trim().ifBlank { "2026/2027" }.take(30),
                        "teacherName" to assessment.teacherName.trim().ifBlank { "Tifa Wisanti, S.Pd., M.Pd." }.take(120),
                        "durationMinutes" to assessment.durationMinutes.coerceIn(1L, 600L),
                        "sourceSoalFileName" to assessment.sourceSoalFileName.take(200),
                        "sourceKisiFileName" to assessment.sourceKisiFileName.take(200),
                        "pgKeys" to pgKeys,
                        "pgTopics" to pgTopics,
                        "pgQuestionSummaries" to pgSummaries,
                        "essayRubrics" to rubricsMaps,
                        "extractionWarnings" to warnings,
                        "confirmedByTeacher" to assessment.confirmedByTeacher,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                docRef.set(
                    mapOf(
                        "userId" to uid,
                        "title" to assessment.title.trim().ifBlank { "Asesmen IPS IX" }.take(200),
                        "subject" to assessment.subject.trim().ifBlank { "Ilmu Pengetahuan Sosial (IPS)" }.take(120),
                        "gradeClass" to assessment.gradeClass.trim().ifBlank { "IX" }.take(40),
                        "academicYear" to assessment.academicYear.trim().ifBlank { "2026/2027" }.take(30),
                        "teacherName" to assessment.teacherName.trim().ifBlank { "Tifa Wisanti, S.Pd., M.Pd." }.take(120),
                        "durationMinutes" to assessment.durationMinutes.coerceIn(1L, 600L),
                        "sourceSoalFileName" to assessment.sourceSoalFileName.take(200),
                        "sourceKisiFileName" to assessment.sourceKisiFileName.take(200),
                        "pgKeys" to pgKeys,
                        "pgTopics" to pgTopics,
                        "pgQuestionSummaries" to pgSummaries,
                        "essayRubrics" to rubricsMaps,
                        "extractionWarnings" to warnings,
                        "confirmedByTeacher" to assessment.confirmedByTeacher,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(docId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteAssessment(userId: String, assessmentId: String): Result<Unit> {
        val docPath = "users/$userId/assessments/$assessmentId"
        return try {
            val uid = requireUserId()
            check(uid == userId)
            require(assessmentId.isNotBlank())
            db.collection("users").document(uid).collection("assessments").document(assessmentId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    // --- STUDENTS ---

    fun observeStudents(userId: String): Flow<List<Student>> = flow {
        val uid = requireUserId()
        check(uid == userId)
        val path = "users/$uid/students"
        emitAll(
            db.collection("users").document(uid).collection("students")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(Student::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedWith(compareBy({ it.className }, { it.absentNumber }, { it.name }))
                }
                .catch { error ->
                    handleFlowError(error, OperationType.LIST, path, uid)
                    throw error
                }
        )
    }

    suspend fun saveStudent(userId: String, student: Student): Result<String> {
        val isNew = student.id.isBlank()
        val docId = if (isNew) sanitizeDocId("stu_${System.currentTimeMillis()}_${(100..999).random()}") else sanitizeDocId(student.id)
        val docPath = "users/$userId/students/$docId"
        return try {
            val uid = requireUserId()
            check(uid == userId)
            val cleanName = student.name.trim().take(120)
            require(cleanName.isNotEmpty()) { "Nama peserta didik wajib diisi." }
            val cleanClass = student.className.trim().ifBlank { "IX A" }.take(40)
            val cleanAbsent = student.absentNumber.coerceIn(1L, 200L)
            val cleanNisn = student.nisn.trim().take(40)

            val docRef = db.collection("users").document(uid).collection("students").document(docId)
            val existing = if (!isNew) docRef.get().await() else null
            if (existing != null && existing.exists()) {
                docRef.update(
                    mapOf(
                        "name" to cleanName,
                        "className" to cleanClass,
                        "absentNumber" to cleanAbsent,
                        "nisn" to cleanNisn,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                docRef.set(
                    mapOf(
                        "userId" to uid,
                        "name" to cleanName,
                        "className" to cleanClass,
                        "absentNumber" to cleanAbsent,
                        "nisn" to cleanNisn,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(docId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun importStudentsBatch(userId: String, drafts: List<ImportedStudentDraft>): Result<Int> {
        val colPath = "users/$userId/students"
        return try {
            val uid = requireUserId()
            check(uid == userId)
            val validDrafts = drafts.filter { it.name.isNotBlank() }
            if (validDrafts.isEmpty()) return Result.success(0)

            val batch = db.batch()
            validDrafts.forEachIndexed { idx, draft ->
                val docId = sanitizeDocId("stu_${System.currentTimeMillis()}_$idx")
                val docRef = db.collection("users").document(uid).collection("students").document(docId)
                batch.set(
                    docRef,
                    mapOf(
                        "userId" to uid,
                        "name" to draft.name.trim().take(120),
                        "className" to draft.className.trim().ifBlank { "IX A" }.take(40),
                        "absentNumber" to draft.absentNumber.coerceIn(1L, 200L),
                        "nisn" to draft.nisn.trim().take(40),
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            batch.commit().await()
            Result.success(validDrafts.size)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, colPath)
            Result.failure(e)
        }
    }

    suspend fun deleteStudent(userId: String, studentId: String): Result<Unit> {
        val docPath = "users/$userId/students/$studentId"
        return try {
            val uid = requireUserId()
            check(uid == userId)
            require(studentId.isNotBlank())
            db.collection("users").document(uid).collection("students").document(studentId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    // --- SUBMISSIONS ---

    fun observeSubmissions(userId: String): Flow<List<Submission>> = flow {
        val uid = requireUserId()
        check(uid == userId)
        val path = "users/$uid/submissions"
        emitAll(
            db.collection("users").document(uid).collection("submissions")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(Submission::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    handleFlowError(error, OperationType.LIST, path, uid)
                    throw error
                }
        )
    }

    suspend fun saveSubmission(userId: String, submission: Submission): Result<String> {
        val docId = sanitizeDocId("${submission.assessmentId}__${submission.studentId}")
        val docPath = "users/$userId/submissions/$docId"
        return try {
            val uid = requireUserId()
            check(uid == userId)
            val safeAssessmentId = sanitizeDocId(submission.assessmentId)
            val safeStudentId = sanitizeDocId(submission.studentId)
            val docRef = db.collection("users").document(uid).collection("submissions").document(docId)
            val existing = docRef.get().await()

            val pgAnswers = List(40) { i -> ScoringEngine.normalizeChoice(submission.pgAnswers.getOrNull(i)) }
            val essayMaps = submission.essayResults.take(10).map { essayResultToMap(it) }
            val pgCount = submission.pgCorrectCount.coerceIn(0L, 40L)
            val essayTotal = submission.essayTotalScore.coerceIn(0.0, 30.0)
            val totalScore = submission.totalScore.coerceIn(0.0, 70.0)
            val finalGrade = submission.finalGrade.coerceIn(0.0, 100.0)

            if (existing.exists()) {
                docRef.update(
                    mapOf(
                        "studentName" to submission.studentName.trim().ifBlank { "Peserta Didik" }.take(120),
                        "studentClass" to submission.studentClass.trim().ifBlank { "IX A" }.take(40),
                        "absentNumber" to submission.absentNumber.coerceIn(1L, 200L),
                        "pgAnswers" to pgAnswers,
                        "pgCorrectCount" to pgCount,
                        "essayResults" to essayMaps,
                        "essayTotalScore" to essayTotal,
                        "totalScore" to totalScore,
                        "finalGrade" to finalGrade,
                        "teacherNote" to submission.teacherNote.take(1000),
                        "pgPhotoPath" to submission.pgPhotoPath.take(300),
                        "essayPhotoPaths" to submission.essayPhotoPaths.take(10).map { it.take(300) },
                        "gradingStatus" to submission.gradingStatus,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                docRef.set(
                    mapOf(
                        "userId" to uid,
                        "assessmentId" to safeAssessmentId,
                        "studentId" to safeStudentId,
                        "studentName" to submission.studentName.trim().ifBlank { "Peserta Didik" }.take(120),
                        "studentClass" to submission.studentClass.trim().ifBlank { "IX A" }.take(40),
                        "absentNumber" to submission.absentNumber.coerceIn(1L, 200L),
                        "pgAnswers" to pgAnswers,
                        "pgCorrectCount" to pgCount,
                        "essayResults" to essayMaps,
                        "essayTotalScore" to essayTotal,
                        "totalScore" to totalScore,
                        "finalGrade" to finalGrade,
                        "teacherNote" to submission.teacherNote.take(1000),
                        "pgPhotoPath" to submission.pgPhotoPath.take(300),
                        "essayPhotoPaths" to submission.essayPhotoPaths.take(10).map { it.take(300) },
                        "gradingStatus" to submission.gradingStatus,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(docId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteSubmission(userId: String, submissionId: String): Result<Unit> {
        val docPath = "users/$userId/submissions/$submissionId"
        return try {
            val uid = requireUserId()
            check(uid == userId)
            require(submissionId.isNotBlank())
            db.collection("users").document(uid).collection("submissions").document(submissionId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun restoreBackup(userId: String, payload: BackupPayload): Result<Unit> {
        return try {
            val uid = requireUserId()
            check(uid == userId)
            payload.settings?.let { saveSettings(uid, it).getOrThrow() }
            payload.assessments.forEach { saveAssessment(uid, it).getOrThrow() }
            payload.students.forEach { saveStudent(uid, it).getOrThrow() }
            payload.submissions.forEach { saveSubmission(uid, it).getOrThrow() }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "users/$userId")
            Result.failure(e)
        }
    }

    private fun rubricToMap(r: EssayRubric): Map<String, Any> = mapOf(
        "number" to r.number,
        "topic" to r.topic,
        "prompt" to r.prompt,
        "keyAnswer" to r.keyAnswer,
        "maxScore" to r.maxScore,
        "components" to r.components.map { c ->
            mapOf(
                "id" to c.id,
                "label" to c.label,
                "maxScore" to c.maxScore
            )
        }
    )

    private fun essayResultToMap(e: EssayQuestionResult): Map<String, Any> = mapOf(
        "number" to e.number,
        "studentAnswerText" to e.studentAnswerText,
        "feedback" to e.feedback,
        "status" to e.status,
        "verifiedByTeacher" to e.verifiedByTeacher,
        "components" to e.components.map { c ->
            mapOf(
                "id" to c.id,
                "label" to c.label,
                "maxScore" to c.maxScore,
                "score" to c.score,
                "reason" to c.reason
            )
        }
    )

    private fun handleFlowError(error: Throwable, op: OperationType, path: String, uid: String) {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val exceptionToLog = firestoreError ?: (error as? Exception)
        if (exceptionToLog != null && auth.currentUser?.uid == uid) {
            handleFirestoreError(exceptionToLog, op, path)
        }
    }
}
