package com.example.ui.screens

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.domain.ScoringEngine
import com.example.model.Assessment
import com.example.model.Student
import com.example.model.Submission
import com.example.model.TeacherSettings
import com.example.ui.components.StatusPill
import com.example.ui.theme.EmeraldAccent
import com.example.ui.theme.EmeraldContainer
import com.example.ui.theme.ErrorContainerLight
import com.example.ui.theme.ErrorCrimson
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.NavyPrimary
import com.example.ui.theme.OnEmeraldContainer
import com.example.ui.theme.OnErrorContainerLight
import com.example.util.PdfReportHelper
import java.io.FileOutputStream

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StudentResultScreen(
    settings: TeacherSettings,
    assessment: Assessment?,
    students: List<Student>,
    selectedStudentId: String?,
    submissions: List<Submission>,
    onSelectStudent: (String) -> Unit
) {
    val context = LocalContext.current
    val activeStudent = students.firstOrNull { it.id == selectedStudentId } ?: students.firstOrNull()
    val submission = remember(activeStudent?.id, assessment?.id, submissions) {
        if (activeStudent != null && assessment != null) {
            submissions.firstOrNull { it.studentId == activeStudent.id && it.assessmentId == assessment.id }
        } else null
    }
    val rubrics = assessment?.essayRubrics?.ifEmpty { ScoringEngine.defaultIpsClassIxRubrics() }
        ?: ScoringEngine.defaultIpsClassIxRubrics()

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
            val isTuntas = submission.finalGrade >= settings.kktp

            // Identity + Grade Card + Print PDF Button
            item {
                Card(
                    shape = RoundedCornerShape(20.dp),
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
                            verticalAlignment = Alignment.Top
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(activeStudent.name, style = MaterialTheme.typography.titleLarge, color = NavyPrimary)
                                Text(
                                    "Kelas ${activeStudent.className} • Absen ${activeStudent.absentNumber} • NISN: ${activeStudent.nisn.ifBlank { "-" }}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    text = ScoringEngine.formatGrade(submission.finalGrade),
                                    style = MaterialTheme.typography.displaySmall.copy(
                                        fontFamily = JetBrainsMonoFamily,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = if (isTuntas) EmeraldAccent else ErrorCrimson
                                )
                                StatusPill(
                                    text = if (isTuntas) "Tuntas KKTP" else "Belum Tuntas",
                                    containerColor = if (isTuntas) EmeraldContainer else ErrorContainerLight,
                                    contentColor = if (isTuntas) OnEmeraldContainer else OnErrorContainerLight
                                )
                            }
                        }

                        HorizontalDivider()

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("Skor PG: ${submission.pgCorrectCount}/40", style = MaterialTheme.typography.titleSmall)
                            Text("Uraian: ${ScoringEngine.formatScore(submission.essayTotalScore)}/30", style = MaterialTheme.typography.titleSmall)
                            Text("Total: ${ScoringEngine.formatScore(submission.totalScore)}/70", style = MaterialTheme.typography.titleSmall)
                        }

                        if (submission.teacherNote.isNotBlank()) {
                            Surface(
                                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Text(
                                    text = "Catatan Guru: ${submission.teacherNote}",
                                    style = MaterialTheme.typography.bodySmall,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(10.dp)
                                )
                            }
                        }

                        Button(
                            onClick = {
                                try {
                                    val safeName = activeStudent.name.replace(Regex("[^a-zA-Z0-9]"), "_")
                                    val pdfFile = PdfReportHelper.createExportFile(context, "Hasil_${safeName}.pdf")
                                    FileOutputStream(pdfFile).use { out ->
                                        PdfReportHelper.generateStudentReportPdf(out, settings, assessment, activeStudent, submission)
                                    }
                                    PdfReportHelper.shareExportedFile(
                                        context,
                                        pdfFile,
                                        "application/pdf",
                                        "Cetak / Bagikan Laporan PDF ${activeStudent.name}"
                                    )
                                } catch (e: Exception) {
                                    Toast.makeText(context, "Gagal membuat PDF: ${e.localizedMessage}", Toast.LENGTH_LONG).show()
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = NavyPrimary, contentColor = Color.White),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("print_student_pdf_button")
                        ) {
                            Icon(Icons.Default.PictureAsPdf, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text("Cetak / Ekspor Hasil Koreksi PDF")
                        }
                    }
                }
            }

            // PG 1-40 Comparison Grid
            item {
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text("Rincian Pilihan Ganda (Nomor 1–40)", style = MaterialTheme.typography.titleMedium)
                        FlowRow(
                            maxItemsInEachRow = 4,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            for (i in 0 until 40) {
                                val ans = submission.pgAnswers.getOrNull(i).orEmpty().ifBlank { "-" }
                                val key = assessment.pgKeys.getOrNull(i).orEmpty().ifBlank { "-" }
                                val correct = ans != "-" && ans == key
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (correct) EmeraldContainer else ErrorContainerLight,
                                    modifier = Modifier.width(74.dp)
                                ) {
                                    Column(
                                        modifier = Modifier.padding(6.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally
                                    ) {
                                        Text(
                                            text = "No.${i + 1}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (correct) OnEmeraldContainer else OnErrorContainerLight
                                        )
                                        Text(
                                            text = "$ans / $key",
                                            style = MaterialTheme.typography.labelMedium.copy(
                                                fontFamily = JetBrainsMonoFamily,
                                                fontWeight = FontWeight.Bold
                                            ),
                                            color = if (correct) OnEmeraldContainer else OnErrorContainerLight
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Essay 41-45 Breakdown
            item {
                Text("Rincian Uraian (Nomor 41–45)", style = MaterialTheme.typography.titleMedium)
            }
            items(rubrics, key = { it.number }) { rubric ->
                val res = submission.essayResults.firstOrNull { it.number == rubric.number }
                val qScore = res?.let { ScoringEngine.scoreSingleEssay(it, rubric) } ?: 0.0
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("Nomor ${rubric.number} • ${rubric.topic}", style = MaterialTheme.typography.titleSmall)
                            Text(
                                "${ScoringEngine.formatScore(qScore)} / ${ScoringEngine.formatScore(rubric.maxScore)}",
                                style = MaterialTheme.typography.titleSmall.copy(
                                    fontFamily = JetBrainsMonoFamily,
                                    fontWeight = FontWeight.Bold
                                ),
                                color = EmeraldAccent
                            )
                        }
                        Text(
                            text = "Jawaban: ${res?.studentAnswerText?.ifBlank { "-" } ?: "-"}",
                            style = MaterialTheme.typography.bodySmall
                        )
                        res?.components?.forEach { comp ->
                            Text(
                                text = "• ${comp.label}: ${ScoringEngine.formatScore(comp.score)}/${ScoringEngine.formatScore(comp.maxScore)} — ${comp.reason}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        } else if (activeStudent != null) {
            item {
                Card(shape = RoundedCornerShape(16.dp)) {
                    Text(
                        text = "Belum ada hasil koreksi untuk ${activeStudent.name}. Silakan unggah jawaban dan jalankan koreksi terlebih dahulu.",
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            }
        }
    }
}
