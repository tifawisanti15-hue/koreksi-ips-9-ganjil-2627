package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.domain.ScoringEngine
import com.example.model.Assessment
import com.example.model.EssayCorrectionStatus
import com.example.model.EssayQuestionResult
import com.example.model.Student
import com.example.model.Submission
import com.example.ui.components.StatusPill
import com.example.ui.theme.EmeraldAccent
import com.example.ui.theme.EmeraldContainer
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.NavyPrimary
import com.example.ui.theme.OnEmeraldContainer
import com.example.ui.theme.OnWarningContainer
import com.example.ui.theme.WarningAmber
import com.example.ui.theme.WarningContainer

@Composable
fun AutoGradingScreen(
    assessment: Assessment?,
    students: List<Student>,
    selectedStudentId: String?,
    submissions: List<Submission>,
    gradingBusy: Boolean,
    onSelectStudent: (String) -> Unit,
    onRunAiEssayGrading: (Assessment, Student, Submission, Map<Int, String>) -> Unit,
    onSaveTeacherOverrides: (Assessment, Submission, List<EssayQuestionResult>, String) -> Unit,
    onOpenFullResult: () -> Unit
) {
    val activeStudent = students.firstOrNull { it.id == selectedStudentId } ?: students.firstOrNull()
    val submission = remember(activeStudent?.id, assessment?.id, submissions) {
        if (activeStudent != null && assessment != null) {
            submissions.firstOrNull { it.studentId == activeStudent.id && it.assessmentId == assessment.id }
                ?: Submission(
                    assessmentId = assessment.id,
                    studentId = activeStudent.id,
                    studentName = activeStudent.name,
                    studentClass = activeStudent.className,
                    absentNumber = activeStudent.absentNumber
                )
        } else null
    }

    val rubrics = remember(assessment?.id) {
        assessment?.essayRubrics?.ifEmpty { ScoringEngine.defaultIpsClassIxRubrics() }
            ?: ScoringEngine.defaultIpsClassIxRubrics()
    }

    val editableEssays = remember(submission?.studentId, submission?.updatedAt, submission?.essayResults) {
        mutableStateListOf<EssayQuestionResult>().apply {
            rubrics.forEach { r ->
                val found = submission?.essayResults?.firstOrNull { it.number == r.number }
                if (found != null && found.components.isNotEmpty()) {
                    add(found)
                } else {
                    add(
                        EssayQuestionResult(
                            number = r.number,
                            studentAnswerText = found?.studentAnswerText.orEmpty(),
                            components = r.components.map { cr ->
                                com.example.model.EssayComponentScore(
                                    id = cr.id,
                                    label = cr.label,
                                    maxScore = cr.maxScore,
                                    score = 0.0,
                                    reason = ""
                                )
                            },
                            feedback = found?.feedback.orEmpty(),
                            status = EssayCorrectionStatus.PERLU_VERIFIKASI.name,
                            verifiedByTeacher = false
                        )
                    )
                }
            }
        }
    }

    var teacherNote by remember(submission?.studentId, submission?.teacherNote) {
        mutableStateOf(submission?.teacherNote.orEmpty())
    }

    val livePgScore = submission?.pgCorrectCount?.toInt() ?: 0
    val liveEssayTotal = ScoringEngine.computeEssayTotal(editableEssays, rubrics)
    val liveTotalScore = ScoringEngine.computeTotalScore(livePgScore, liveEssayTotal)
    val liveFinalGrade = ScoringEngine.computeFinalGrade(liveTotalScore)

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            StudentPickerCard(
                students = students,
                selectedStudent = activeStudent,
                onSelectStudent = onSelectStudent
            )
        }

        if (activeStudent != null && assessment != null && submission != null) {
            // Live Score Summary Banner
            item {
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = NavyPrimary)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(
                                    text = "Rekapitulasi Skor Langsung",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = Color.White.copy(alpha = 0.8f)
                                )
                                Text(
                                    text = activeStudent.name,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    text = ScoringEngine.formatGrade(liveFinalGrade),
                                    style = MaterialTheme.typography.headlineMedium.copy(
                                        fontFamily = JetBrainsMonoFamily,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = Color(0xFF6EE7B7)
                                )
                                Text(
                                    text = "Nilai Akhir (0–100)",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White.copy(alpha = 0.75f)
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            ScorePill("PG: $livePgScore / 40")
                            ScorePill("Uraian: ${ScoringEngine.formatScore(liveEssayTotal)} / 30")
                            ScorePill("Total: ${ScoringEngine.formatScore(liveTotalScore)} / 70")
                        }

                        Button(
                            onClick = {
                                val textMap = editableEssays.associate { it.number.toInt() to it.studentAnswerText }
                                onRunAiEssayGrading(assessment, activeStudent, submission, textMap)
                            },
                            enabled = !gradingBusy,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = EmeraldAccent,
                                contentColor = Color.White
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("run_ai_grading_button")
                        ) {
                            if (gradingBusy) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(20.dp),
                                    color = Color.White,
                                    strokeWidth = 2.dp
                                )
                                Spacer(Modifier.width(8.dp))
                                Text("AI Sedang Mengoreksi Rubrik...")
                            } else {
                                Icon(Icons.Default.AutoAwesome, contentDescription = null)
                                Spacer(Modifier.width(8.dp))
                                Text("Jalankan Koreksi AI Berbasis Rubrik")
                            }
                        }
                    }
                }
            }

            // Essay 41-45 Rubric Cards
            items(editableEssays.indices.toList(), key = { editableEssays[it].number }) { idx ->
                val item = editableEssays[idx]
                val rubric = rubrics.firstOrNull { it.number == item.number }
                val qScore = ScoringEngine.scoreSingleEssay(item, rubric)
                val qMax = rubric?.maxScore ?: 0.0
                val needsVerif = item.status == EssayCorrectionStatus.PERLU_VERIFIKASI.name && !item.verifiedByTeacher

                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Soal Uraian Nomor ${item.number}",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = rubric?.topic.orEmpty(),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    text = "${ScoringEngine.formatScore(qScore)} / ${ScoringEngine.formatScore(qMax)}",
                                    style = MaterialTheme.typography.titleMedium.copy(
                                        fontFamily = JetBrainsMonoFamily,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = EmeraldAccent
                                )
                                StatusPill(
                                    text = if (needsVerif) "Perlu Verifikasi Guru" else if (item.verifiedByTeacher) "Terverifikasi Guru" else "Otomatis",
                                    containerColor = if (needsVerif) WarningContainer else EmeraldContainer,
                                    contentColor = if (needsVerif) OnWarningContainer else OnEmeraldContainer
                                )
                            }
                        }

                        OutlinedTextField(
                            value = item.studentAnswerText,
                            onValueChange = { newText ->
                                editableEssays[idx] = item.copy(studentAnswerText = newText)
                            },
                            label = { Text("Teks Jawaban Siswa (Dapat Diedit)") },
                            minLines = 2,
                            maxLines = 5,
                            modifier = Modifier.fillMaxWidth()
                        )

                        HorizontalDivider()
                        Text("Komponen Rubrik Penskoran:", style = MaterialTheme.typography.labelLarge)

                        item.components.forEachIndexed { cIdx, comp ->
                            Surface(
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(10.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = "${comp.label} (Maks ${ScoringEngine.formatScore(comp.maxScore)})",
                                            style = MaterialTheme.typography.bodySmall,
                                            fontWeight = FontWeight.SemiBold,
                                            modifier = Modifier.weight(1f)
                                        )
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            IconButton(
                                                onClick = {
                                                    val next = (comp.score - 0.5).coerceIn(0.0, comp.maxScore)
                                                    val newComps = item.components.toMutableList()
                                                    newComps[cIdx] = comp.copy(score = next)
                                                    editableEssays[idx] = item.copy(components = newComps, verifiedByTeacher = true)
                                                },
                                                modifier = Modifier.size(36.dp)
                                            ) {
                                                Icon(Icons.Default.Remove, contentDescription = "Kurangi skor")
                                            }
                                            Text(
                                                text = ScoringEngine.formatScore(comp.score),
                                                style = MaterialTheme.typography.titleSmall.copy(
                                                    fontFamily = JetBrainsMonoFamily,
                                                    fontWeight = FontWeight.Bold
                                                ),
                                                modifier = Modifier.padding(horizontal = 6.dp)
                                            )
                                            IconButton(
                                                onClick = {
                                                    val next = (comp.score + 0.5).coerceIn(0.0, comp.maxScore)
                                                    val newComps = item.components.toMutableList()
                                                    newComps[cIdx] = comp.copy(score = next)
                                                    editableEssays[idx] = item.copy(components = newComps, verifiedByTeacher = true)
                                                },
                                                modifier = Modifier.size(36.dp)
                                            ) {
                                                Icon(Icons.Default.Add, contentDescription = "Tambah skor")
                                            }
                                        }
                                    }
                                    if (comp.reason.isNotBlank()) {
                                        Text(
                                            text = "Alasan: ${comp.reason}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }

                        if (item.feedback.isNotBlank()) {
                            Text(
                                text = "Umpan Balik: ${item.feedback}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        if (!item.verifiedByTeacher) {
                            OutlinedButton(
                                onClick = {
                                    editableEssays[idx] = item.copy(
                                        verifiedByTeacher = true,
                                        status = EssayCorrectionStatus.OTOMATIS.name
                                    )
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(Icons.Default.VerifiedUser, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Verifikasi & Setujui Skor Nomor ${item.number}")
                            }
                        }
                    }
                }
            }

            // Teacher Note & Save
            item {
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        OutlinedTextField(
                            value = teacherNote,
                            onValueChange = { teacherNote = it },
                            label = { Text("Catatan Guru untuk Peserta Didik") },
                            minLines = 2,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Button(
                                onClick = {
                                    onSaveTeacherOverrides(assessment, submission, editableEssays.toList(), teacherNote)
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = EmeraldAccent, contentColor = Color.White),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(50.dp)
                                    .testTag("save_teacher_override_button")
                            ) {
                                Icon(Icons.Default.Save, contentDescription = null)
                                Spacer(Modifier.width(6.dp))
                                Text("Simpan Skor")
                            }
                            OutlinedButton(
                                onClick = onOpenFullResult,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(50.dp)
                            ) {
                                Icon(Icons.Default.CheckCircle, contentDescription = null)
                                Spacer(Modifier.width(6.dp))
                                Text("Lihat Hasil")
                            }
                        }
                    }
                }
                Spacer(Modifier.height(16.dp))
            }
        }
    }
}

@Composable
private fun ScorePill(text: String) {
    Surface(
        color = Color.White.copy(alpha = 0.14f),
        shape = RoundedCornerShape(10.dp)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFamily),
            color = Color.White,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
        )
    }
}
