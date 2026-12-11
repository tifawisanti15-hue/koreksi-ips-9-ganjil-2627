package com.example.ui.screens

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.TableView
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.domain.ScoringEngine
import com.example.model.Assessment
import com.example.model.Student
import com.example.model.Submission
import com.example.model.TeacherSettings
import com.example.ui.theme.EmeraldAccent
import com.example.ui.theme.ErrorCrimson
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.NavyPrimary
import com.example.util.ExcelHelper
import com.example.util.PdfReportHelper
import java.io.FileOutputStream

private enum class RecapSortMode(val label: String) {
    ABSEN("No. Absen"),
    NAMA("Nama A–Z"),
    NILAI_TINGGI("Nilai Tertinggi"),
    NILAI_RENDAH("Nilai Terendah")
}

@Composable
fun RecapScreen(
    settings: TeacherSettings,
    assessment: Assessment?,
    students: List<Student>,
    submissions: List<Submission>,
    onEditStudentGrading: (String) -> Unit
) {
    val context = LocalContext.current
    var query by remember { mutableStateOf("") }
    var classFilter by remember { mutableStateOf("Semua") }
    var sortMode by remember { mutableStateOf(RecapSortMode.ABSEN) }

    val subByStudent = remember(submissions, assessment?.id) {
        submissions
            .filter { assessment == null || it.assessmentId == assessment.id }
            .associateBy { it.studentId }
    }
    val rubrics = assessment?.essayRubrics?.ifEmpty { ScoringEngine.defaultIpsClassIxRubrics() }
        ?: ScoringEngine.defaultIpsClassIxRubrics()

    val classes = remember(students) { listOf("Semua") + students.map { it.className }.distinct().sorted() }

    val sortedRows = remember(students, subByStudent, query, classFilter, sortMode) {
        val q = query.trim().lowercase()
        val filtered = students.filter { st ->
            (classFilter == "Semua" || st.className == classFilter) &&
                (q.isEmpty() || st.name.lowercase().contains(q) || st.className.lowercase().contains(q))
        }
        when (sortMode) {
            RecapSortMode.ABSEN -> filtered.sortedWith(compareBy({ it.className }, { it.absentNumber }))
            RecapSortMode.NAMA -> filtered.sortedBy { it.name.lowercase() }
            RecapSortMode.NILAI_TINGGI -> filtered.sortedByDescending { subByStudent[it.id]?.finalGrade ?: -1.0 }
            RecapSortMode.NILAI_RENDAH -> filtered.sortedBy { subByStudent[it.id]?.finalGrade ?: Double.MAX_VALUE }
        }
    }

    val hScroll = rememberScrollState()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        Surface(color = MaterialTheme.colorScheme.surface, tonalElevation = 2.dp) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = {
                            try {
                                val file = PdfReportHelper.createExportFile(context, "Rekap_Nilai_IPS_IX.xlsx")
                                FileOutputStream(file).use { out ->
                                    ExcelHelper.exportRecapToXlsx(out, assessment, sortedRows, subByStudent.values.toList(), settings.kktp)
                                }
                                PdfReportHelper.shareExportedFile(
                                    context,
                                    file,
                                    "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                                    "Unduh / Bagikan Rekap Excel"
                                )
                            } catch (e: Exception) {
                                Toast.makeText(context, "Gagal ekspor Excel: ${e.localizedMessage}", Toast.LENGTH_LONG).show()
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = EmeraldAccent, contentColor = Color.White),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("export_excel_button")
                    ) {
                        Icon(Icons.Default.TableView, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Unduh Excel")
                    }

                    OutlinedButton(
                        onClick = {
                            try {
                                val file = PdfReportHelper.createExportFile(context, "Rekap_Nilai_IPS_IX.pdf")
                                FileOutputStream(file).use { out ->
                                    PdfReportHelper.generateClassRecapPdf(out, settings, assessment, sortedRows, subByStudent.values.toList())
                                }
                                PdfReportHelper.shareExportedFile(
                                    context,
                                    file,
                                    "application/pdf",
                                    "Cetak / Bagikan Rekap PDF"
                                )
                            } catch (e: Exception) {
                                Toast.makeText(context, "Gagal cetak PDF: ${e.localizedMessage}", Toast.LENGTH_LONG).show()
                            }
                        },
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("export_recap_pdf_button")
                    ) {
                        Icon(Icons.Default.PictureAsPdf, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Cetak PDF")
                    }
                }

                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text("Cari nama peserta didik...") },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )

                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(classes) { cls ->
                        FilterChip(
                            selected = classFilter == cls,
                            onClick = { classFilter = cls },
                            label = { Text(cls) }
                        )
                    }
                    items(RecapSortMode.entries) { mode ->
                        FilterChip(
                            selected = sortMode == mode,
                            onClick = { sortMode = mode },
                            label = { Text(mode.label) }
                        )
                    }
                }
            }
        }

        // Scrollable 12-Column Recap Table
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .horizontalScroll(hScroll),
            contentPadding = PaddingValues(12.dp)
        ) {
            item {
                Row(
                    modifier = Modifier
                        .background(NavyPrimary, RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp))
                        .padding(vertical = 10.dp, horizontal = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    HeaderCell("No", 40.dp)
                    HeaderCell("Abs", 46.dp)
                    HeaderCell("Nama Peserta Didik", 170.dp, TextAlign.Start)
                    HeaderCell("Skor PG", 64.dp)
                    HeaderCell("41", 46.dp)
                    HeaderCell("42", 46.dp)
                    HeaderCell("43", 46.dp)
                    HeaderCell("44", 46.dp)
                    HeaderCell("45", 46.dp)
                    HeaderCell("Uraian", 64.dp)
                    HeaderCell("Total", 64.dp)
                    HeaderCell("Nilai Akhir", 84.dp)
                    HeaderCell("Edit", 48.dp)
                }
            }

            itemsIndexed(sortedRows, key = { _, st -> st.id }) { idx, student ->
                val sub = subByStudent[student.id]
                val essayNums = (41L..45L).map { num ->
                    val r = rubrics.firstOrNull { it.number == num }
                    val res = sub?.essayResults?.firstOrNull { it.number == num }
                    if (res != null) ScoringEngine.formatScore(ScoringEngine.scoreSingleEssay(res, r)) else "-"
                }
                val finalGrade = sub?.finalGrade ?: 0.0
                val gradeColor = when {
                    sub == null -> MaterialTheme.colorScheme.onSurfaceVariant
                    finalGrade >= settings.kktp -> EmeraldAccent
                    else -> ErrorCrimson
                }

                Column {
                    Row(
                        modifier = Modifier
                            .background(MaterialTheme.colorScheme.surface)
                            .clickable { onEditStudentGrading(student.id) }
                            .padding(vertical = 10.dp, horizontal = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        BodyCell("${idx + 1}", 40.dp)
                        BodyCell("${student.absentNumber}", 46.dp)
                        BodyCell(student.name, 170.dp, TextAlign.Start, bold = true)
                        BodyCell(sub?.pgCorrectCount?.toString() ?: "-", 64.dp, mono = true)
                        essayNums.forEach { scoreStr ->
                            BodyCell(scoreStr, 46.dp, mono = true)
                        }
                        BodyCell(if (sub != null) ScoringEngine.formatScore(sub.essayTotalScore) else "-", 64.dp, mono = true)
                        BodyCell(if (sub != null) ScoringEngine.formatScore(sub.totalScore) else "-", 64.dp, mono = true)
                        Text(
                            text = if (sub != null) ScoringEngine.formatGrade(finalGrade) else "-",
                            style = MaterialTheme.typography.bodyMedium.copy(
                                fontFamily = JetBrainsMonoFamily,
                                fontWeight = FontWeight.Bold
                            ),
                            color = gradeColor,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.width(84.dp)
                        )
                        Icon(
                            Icons.Default.Edit,
                            contentDescription = "Edit nilai ${student.name}",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier
                                .width(48.dp)
                                .size(18.dp)
                        )
                    }
                    HorizontalDivider()
                }
            }
        }
    }
}

@Composable
private fun HeaderCell(text: String, width: Dp, align: TextAlign = TextAlign.Center) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelMedium,
        color = Color.White,
        fontWeight = FontWeight.Bold,
        textAlign = align,
        maxLines = 1,
        modifier = Modifier.width(width)
    )
}

@Composable
private fun BodyCell(
    text: String,
    width: Dp,
    align: TextAlign = TextAlign.Center,
    bold: Boolean = false,
    mono: Boolean = false
) {
    Text(
        text = text,
        style = if (mono) {
            MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFamily)
        } else {
            MaterialTheme.typography.bodySmall
        },
        fontWeight = if (bold) FontWeight.SemiBold else FontWeight.Normal,
        textAlign = align,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.width(width)
    )
}
