package com.example.ui

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.ai.EssayOcrResult
import com.example.ai.ExtractedAssessmentData
import com.example.ai.GeminiAiService
import com.example.ai.PgOcrResult
import com.example.data.CerdasIpsRepository
import com.example.domain.ScoringEngine
import com.example.model.Assessment
import com.example.model.EssayCorrectionStatus
import com.example.model.EssayQuestionResult
import com.example.model.EssayRubric
import com.example.model.Student
import com.example.model.Submission
import com.example.model.TeacherSettings
import com.example.model.UiState
import com.example.util.BackupHelper
import com.example.util.BackupPayload
import com.example.util.DocumentFileHelper
import com.example.util.ExcelHelper
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainViewModel(
    private val repository: CerdasIpsRepository,
    private val aiService: GeminiAiService,
    private val currentUserId: String
) : ViewModel() {

    companion object {
        private const val TAG = "MainViewModel"
        private const val STOP_TIMEOUT_MS = 5000L
    }

    val settingsState: StateFlow<UiState<TeacherSettings>> = repository.observeSettings(currentUserId)
        .map<TeacherSettings, UiState<TeacherSettings>> { UiState.Success(it) }
        .catch { error -> handleStreamError(error, "gagal memuat pengaturan") }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), UiState.Loading)

    val assessmentsState: StateFlow<UiState<List<Assessment>>> = repository.observeAssessments(currentUserId)
        .map<List<Assessment>, UiState<List<Assessment>>> { UiState.Success(it) }
        .catch { error -> handleStreamError(error, "gagal memuat data asesmen") }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), UiState.Loading)

    val studentsState: StateFlow<UiState<List<Student>>> = repository.observeStudents(currentUserId)
        .map<List<Student>, UiState<List<Student>>> { UiState.Success(it) }
        .catch { error -> handleStreamError(error, "gagal memuat data peserta didik") }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), UiState.Loading)

    val submissionsState: StateFlow<UiState<List<Submission>>> = repository.observeSubmissions(currentUserId)
        .map<List<Submission>, UiState<List<Submission>>> { UiState.Success(it) }
        .catch { error -> handleStreamError(error, "gagal memuat hasil koreksi") }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), UiState.Loading)

    private val _selectedAssessmentId = MutableStateFlow<String?>(null)
    val selectedAssessmentId: StateFlow<String?> = _selectedAssessmentId.asStateFlow()

    private val _selectedStudentId = MutableStateFlow<String?>(null)
    val selectedStudentId: StateFlow<String?> = _selectedStudentId.asStateFlow()

    private val _extractionState = MutableStateFlow<UiState<ExtractedAssessmentData>?>(null)
    val extractionState: StateFlow<UiState<ExtractedAssessmentData>?> = _extractionState.asStateFlow()

    private val _pgOcrState = MutableStateFlow<UiState<PgOcrResult>?>(null)
    val pgOcrState: StateFlow<UiState<PgOcrResult>?> = _pgOcrState.asStateFlow()

    private val _essayOcrState = MutableStateFlow<UiState<EssayOcrResult>?>(null)
    val essayOcrState: StateFlow<UiState<EssayOcrResult>?> = _essayOcrState.asStateFlow()

    private val _gradingBusy = MutableStateFlow(false)
    val gradingBusy: StateFlow<Boolean> = _gradingBusy.asStateFlow()

    private val _actionMessage = MutableStateFlow<String?>(null)
    val actionMessage: StateFlow<String?> = _actionMessage.asStateFlow()

    fun selectAssessment(assessmentId: String) {
        _selectedAssessmentId.value = assessmentId
    }

    fun selectStudent(studentId: String) {
        _selectedStudentId.value = studentId
    }

    fun clearMessage() {
        _actionMessage.value = null
    }

    fun clearExtractionState() {
        _extractionState.value = null
    }

    fun clearOcrStates() {
        _pgOcrState.value = null
        _essayOcrState.value = null
    }

    private suspend fun <T> kotlinx.coroutines.flow.FlowCollector<UiState<T>>.handleStreamError(
        error: Throwable,
        fallbackLabel: String
    ) {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val rootError = firestoreError ?: error
        Log.w(TAG, "Stream error: $fallbackLabel", rootError)
        emit(UiState.Error(rootError.localizedMessage ?: fallbackLabel))
    }

    fun saveSettings(settings: TeacherSettings) {
        viewModelScope.launch {
            val res = repository.saveSettings(currentUserId, settings)
            _actionMessage.value = if (res.isSuccess) {
                "Pengaturan berhasil disimpan."
            } else {
                "Gagal menyimpan pengaturan: ${res.exceptionOrNull()?.localizedMessage ?: "Kesalahan"}"
            }
        }
    }

    fun saveStudent(student: Student) {
        viewModelScope.launch {
            val res = repository.saveStudent(currentUserId, student)
            _actionMessage.value = if (res.isSuccess) {
                "Data peserta didik ${student.name} tersimpan."
            } else {
                "Gagal menyimpan data peserta didik: ${res.exceptionOrNull()?.localizedMessage ?: "Kesalahan"}"
            }
        }
    }

    fun deleteStudent(student: Student) {
        viewModelScope.launch {
            val res = repository.deleteStudent(currentUserId, student.id)
            _actionMessage.value = if (res.isSuccess) {
                "Peserta didik ${student.name} dihapus."
            } else {
                "Gagal menghapus: ${res.exceptionOrNull()?.localizedMessage}"
            }
        }
    }

    fun importStudentsFromExcel(context: Context, uri: Uri) {
        viewModelScope.launch {
            try {
                val drafts = withContext(Dispatchers.IO) {
                    ExcelHelper.importStudentsFromUri(context, uri)
                }
                if (drafts.isEmpty()) {
                    _actionMessage.value = "Tidak ada data peserta didik valid ditemukan di file Excel/CSV."
                    return@launch
                }
                val res = repository.importStudentsBatch(currentUserId, drafts)
                _actionMessage.value = if (res.isSuccess) {
                    "Berhasil mengimpor ${res.getOrDefault(0)} peserta didik ke database."
                } else {
                    "Gagal mengimpor peserta didik: ${res.exceptionOrNull()?.localizedMessage}"
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Import Excel error", e)
                _actionMessage.value = "Gagal membaca file Excel: ${e.localizedMessage}"
            }
        }
    }

    fun extractAssessmentDocuments(
        context: Context,
        soalUri: Uri?,
        kisiUri: Uri?,
        useBundledOfficialPdfs: Boolean = false
    ) {
        viewModelScope.launch {
            _extractionState.value = UiState.Loading
            try {
                val (soalDoc, kisiDoc) = withContext(Dispatchers.IO) {
                    if (useBundledOfficialPdfs) {
                        val s = DocumentFileHelper.extractFromAssetPdf(context, "soal_ips_ix.pdf")
                        val k = DocumentFileHelper.extractFromAssetPdf(context, "kisi_kisi_ips_ix.pdf")
                        s to k
                    } else {
                        val s = soalUri?.let { DocumentFileHelper.extractFromUri(context, it) }
                        val k = kisiUri?.let { DocumentFileHelper.extractFromUri(context, it) }
                        s to k
                    }
                }
                if (soalDoc == null && kisiDoc == null) {
                    _extractionState.value = UiState.Error("Unggah minimal satu dokumen soal atau kisi-kisi terlebih dahulu.")
                    return@launch
                }
                val extracted = aiService.extractAssessmentFromDocuments(
                    soalImages = soalDoc?.images.orEmpty(),
                    soalText = soalDoc?.extractedText.orEmpty(),
                    kisiImages = kisiDoc?.images.orEmpty(),
                    kisiText = kisiDoc?.extractedText.orEmpty()
                )
                _extractionState.value = UiState.Success(extracted)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Document extraction error", e)
                _extractionState.value = UiState.Error(
                    "Gagal mengekstrak dokumen: ${e.localizedMessage ?: "Kesalahan layanan AI"}"
                )
            }
        }
    }

    fun saveAndConfirmAssessment(assessment: Assessment) {
        viewModelScope.launch {
            val res = repository.saveAssessment(currentUserId, assessment)
            if (res.isSuccess) {
                val id = res.getOrNull()
                if (!id.isNullOrBlank()) _selectedAssessmentId.value = id
                _extractionState.value = null
                _actionMessage.value = if (assessment.confirmedByTeacher) {
                    "Asesmen & pedoman penskoran resmi telah dikonfirmasi."
                } else {
                    "Draf asesmen disimpan. Harap konfirmasi kunci jawaban sebelum koreksi."
                }
            } else {
                _actionMessage.value = "Gagal menyimpan asesmen: ${res.exceptionOrNull()?.localizedMessage}"
            }
        }
    }

    fun deleteAssessment(assessmentId: String) {
        viewModelScope.launch {
            val res = repository.deleteAssessment(currentUserId, assessmentId)
            _actionMessage.value = if (res.isSuccess) {
                "Data asesmen dihapus."
            } else {
                "Gagal menghapus asesmen: ${res.exceptionOrNull()?.localizedMessage}"
            }
        }
    }

    fun runPgOcr(
        context: Context,
        assessment: Assessment,
        student: Student,
        existingSubmission: Submission?,
        imageUri: Uri,
        ljkColumns: Int,
        ljkDirection: String
    ) {
        viewModelScope.launch {
            _pgOcrState.value = UiState.Loading
            try {
                val (bitmap, savedPath) = withContext(Dispatchers.IO) {
                    val bmp = DocumentFileHelper.decodeBitmapFromUri(context, imageUri, 1600)
                        ?: error("Foto lembar jawaban PG tidak dapat dibuka.")
                    val path = DocumentFileHelper.saveAnswerSheetPhoto(
                        context, currentUserId, assessment.id, student.id, "pg", bmp
                    )
                    bmp to path
                }
                val result = aiService.recognizePgSheet(listOf(bitmap), ljkColumns, ljkDirection)
                _pgOcrState.value = UiState.Success(result)

                val base = existingSubmission ?: Submission(
                    userId = currentUserId,
                    assessmentId = assessment.id,
                    studentId = student.id,
                    studentName = student.name,
                    studentClass = student.className,
                    absentNumber = student.absentNumber
                )
                val updated = ScoringEngine.recalculateSubmission(
                    base.copy(
                        studentName = student.name,
                        studentClass = student.className,
                        absentNumber = student.absentNumber,
                        pgAnswers = result.answers,
                        pgPhotoPath = savedPath
                    ),
                    assessment
                )
                repository.saveSubmission(currentUserId, updated)
                _actionMessage.value = "Pembacaan LJK PG selesai. Periksa nomor 1–40 jika ada koreksi."
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "PG OCR failed", e)
                _pgOcrState.value = UiState.Error("Gagal membaca lembar PG: ${e.localizedMessage}")
            }
        }
    }

    fun updateManualPgAnswers(
        assessment: Assessment,
        student: Student,
        existingSubmission: Submission?,
        answers: List<String>
    ) {
        viewModelScope.launch {
            val base = existingSubmission ?: Submission(
                userId = currentUserId,
                assessmentId = assessment.id,
                studentId = student.id,
                studentName = student.name,
                studentClass = student.className,
                absentNumber = student.absentNumber
            )
            val updated = ScoringEngine.recalculateSubmission(
                base.copy(
                    studentName = student.name,
                    studentClass = student.className,
                    absentNumber = student.absentNumber,
                    pgAnswers = answers
                ),
                assessment
            )
            val res = repository.saveSubmission(currentUserId, updated)
            _actionMessage.value = if (res.isSuccess) {
                "Jawaban PG tersimpan (Skor PG: ${updated.pgCorrectCount}/40)."
            } else {
                "Gagal menyimpan jawaban PG: ${res.exceptionOrNull()?.localizedMessage}"
            }
        }
    }

    fun runEssayOcr(
        context: Context,
        assessment: Assessment,
        student: Student,
        existingSubmission: Submission?,
        imageUris: List<Uri>
    ) {
        viewModelScope.launch {
            _essayOcrState.value = UiState.Loading
            try {
                val (bitmaps, savedPaths) = withContext(Dispatchers.IO) {
                    val bmps = mutableListOf<Bitmap>()
                    val paths = mutableListOf<String>()
                    imageUris.forEachIndexed { idx, uri ->
                        val bmp = DocumentFileHelper.decodeBitmapFromUri(context, uri, 1600)
                        if (bmp != null) {
                            bmps.add(bmp)
                            paths.add(
                                DocumentFileHelper.saveAnswerSheetPhoto(
                                    context, currentUserId, assessment.id, student.id, "uraian_$idx", bmp
                                )
                            )
                        }
                    }
                    bmps to paths
                }
                if (bitmaps.isEmpty()) {
                    _essayOcrState.value = UiState.Error("Tidak ada foto lembar uraian yang terbaca.")
                    return@launch
                }

                val ocr = aiService.recognizeEssayHandwriting(bitmaps)
                _essayOcrState.value = UiState.Success(ocr)

                val base = existingSubmission ?: Submission(
                    userId = currentUserId,
                    assessmentId = assessment.id,
                    studentId = student.id,
                    studentName = student.name,
                    studentClass = student.className,
                    absentNumber = student.absentNumber
                )
                val rubrics = assessment.essayRubrics.ifEmpty { ScoringEngine.defaultIpsClassIxRubrics() }
                val mergedEssays = rubrics.map { rubric ->
                    val existingItem = base.essayResults.firstOrNull { it.number == rubric.number }
                    val transcribed = ocr.answersByNumber[rubric.number.toInt()].orEmpty()
                    (existingItem ?: EssayQuestionResult(number = rubric.number)).copy(
                        studentAnswerText = transcribed,
                        status = if (rubric.number.toInt() in ocr.unreadableNumbers || transcribed.isBlank()) {
                            EssayCorrectionStatus.PERLU_VERIFIKASI.name
                        } else {
                            existingItem?.status ?: EssayCorrectionStatus.PERLU_VERIFIKASI.name
                        }
                    )
                }
                val updated = ScoringEngine.recalculateSubmission(
                    base.copy(
                        studentName = student.name,
                        studentClass = student.className,
                        absentNumber = student.absentNumber,
                        essayResults = mergedEssays,
                        essayPhotoPaths = (base.essayPhotoPaths + savedPaths).distinct().take(10)
                    ),
                    assessment
                )
                repository.saveSubmission(currentUserId, updated)
                _actionMessage.value = "Transkripsi tulisan tangan uraian selesai. Silakan periksa teks sebelum koreksi AI."
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Essay OCR failed", e)
                _essayOcrState.value = UiState.Error("Gagal membaca foto uraian: ${e.localizedMessage}")
            }
        }
    }

    fun updateEssayTranscripts(
        assessment: Assessment,
        student: Student,
        existingSubmission: Submission?,
        transcripts: Map<Long, String>
    ) {
        viewModelScope.launch {
            val base = existingSubmission ?: Submission(
                userId = currentUserId,
                assessmentId = assessment.id,
                studentId = student.id,
                studentName = student.name,
                studentClass = student.className,
                absentNumber = student.absentNumber
            )
            val rubrics = assessment.essayRubrics.ifEmpty { ScoringEngine.defaultIpsClassIxRubrics() }
            val updatedEssays = rubrics.map { r ->
                val cur = base.essayResults.firstOrNull { it.number == r.number }
                    ?: EssayQuestionResult(number = r.number)
                cur.copy(studentAnswerText = transcripts[r.number] ?: cur.studentAnswerText)
            }
            val recalculated = ScoringEngine.recalculateSubmission(
                base.copy(essayResults = updatedEssays),
                assessment
            )
            val res = repository.saveSubmission(currentUserId, recalculated)
            _actionMessage.value = if (res.isSuccess) {
                "Teks jawaban uraian diperbarui."
            } else {
                "Gagal menyimpan teks: ${res.exceptionOrNull()?.localizedMessage}"
            }
        }
    }

    fun runAiEssayGrading(
        assessment: Assessment,
        student: Student,
        submission: Submission,
        overrideTexts: Map<Int, String>? = null
    ) {
        if (!assessment.confirmedByTeacher) {
            _actionMessage.value = "Harap konfirmasi kunci jawaban dan rubrik di menu Data Asesmen terlebih dahulu."
            return
        }
        viewModelScope.launch {
            _gradingBusy.value = true
            try {
                val rubrics = assessment.essayRubrics.ifEmpty { ScoringEngine.defaultIpsClassIxRubrics() }
                val answerMap = (41..45).associateWith { num ->
                    overrideTexts?.get(num)
                        ?: submission.essayResults.firstOrNull { it.number == num.toLong() }?.studentAnswerText.orEmpty()
                }
                val gradedEssays = aiService.gradeEssayAnswers(rubrics, answerMap)
                val updated = ScoringEngine.recalculateSubmission(
                    submission.copy(
                        studentName = student.name,
                        studentClass = student.className,
                        absentNumber = student.absentNumber,
                        essayResults = gradedEssays
                    ),
                    assessment
                )
                val res = repository.saveSubmission(currentUserId, updated)
                _actionMessage.value = if (res.isSuccess) {
                    "Koreksi AI selesai! Nilai akhir: ${ScoringEngine.formatGrade(updated.finalGrade)}."
                } else {
                    "Gagal menyimpan hasil koreksi: ${res.exceptionOrNull()?.localizedMessage}"
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Essay grading failed", e)
                _actionMessage.value = "Koreksi AI gagal: ${e.localizedMessage ?: "Coba lagi"}"
            } finally {
                _gradingBusy.value = false
            }
        }
    }

    fun updateTeacherOverride(
        assessment: Assessment,
        submission: Submission,
        updatedEssays: List<EssayQuestionResult>,
        teacherNote: String
    ) {
        viewModelScope.launch {
            val recalculated = ScoringEngine.recalculateSubmission(
                submission.copy(
                    essayResults = updatedEssays,
                    teacherNote = teacherNote
                ),
                assessment
            )
            val res = repository.saveSubmission(currentUserId, recalculated)
            _actionMessage.value = if (res.isSuccess) {
                "Perubahan skor & catatan guru tersimpan (Nilai akhir: ${ScoringEngine.formatGrade(recalculated.finalGrade)})."
            } else {
                "Gagal menyimpan perubahan: ${res.exceptionOrNull()?.localizedMessage}"
            }
        }
    }

    fun exportBackupJson(
        settings: TeacherSettings?,
        assessments: List<Assessment>,
        students: List<Student>,
        submissions: List<Submission>
    ): String = BackupHelper.exportToJson(BackupPayload(settings, assessments, students, submissions))

    fun restoreBackupJson(json: String) {
        viewModelScope.launch {
            try {
                val payload = BackupHelper.parseFromJson(json)
                val res = repository.restoreBackup(currentUserId, payload)
                _actionMessage.value = if (res.isSuccess) {
                    "Pencadangan berhasil dipulihkan (${payload.students.size} siswa, ${payload.submissions.size} koreksi)."
                } else {
                    "Gagal memulihkan cadangan: ${res.exceptionOrNull()?.localizedMessage}"
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _actionMessage.value = "Format file cadangan tidak valid: ${e.localizedMessage}"
            }
        }
    }
}
