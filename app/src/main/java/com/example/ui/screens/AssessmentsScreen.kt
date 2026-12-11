package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.ai.ExtractedAssessmentData
import com.example.domain.ScoringEngine
import com.example.model.Assessment
import com.example.model.EssayRubric
import com.example.model.TeacherSettings
import com.example.model.UiState
import com.example.ui.components.StatusPill
import com.example.ui.theme.EmeraldAccent
import com.example.ui.theme.EmeraldContainer
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.OnEmeraldContainer
import com.example.ui.theme.OnWarningContainer
import com.example.ui.theme.WarningAmber
import com.example.ui.theme.WarningContainer
import com.example.util.DocumentFileHelper

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AssessmentsScreen(
    settings: TeacherSettings,
    assessments: List<Assessment>,
    activeAssessment: Assessment?,
    extractionState: UiState<ExtractedAssessmentData>?,
    onSelectAssessment: (String) -> Unit,
    onExtractDocuments: (Uri?, Uri?, Boolean) -> Unit,
    onSaveAssessment: (Assessment) -> Unit,
    onDeleteAssessment: (String) -> Unit
) {
    val context = LocalContext.current

    var soalUri by remember { mutableStateOf<Uri?>(null) }
    var kisiUri by remember { mutableStateOf<Uri?>(null) }
    var soalFileName by remember { mutableStateOf(activeAssessment?.sourceSoalFileName.orEmpty()) }
    var kisiFileName by remember { mutableStateOf(activeAssessment?.sourceKisiFileName.orEmpty()) }

    var title by remember(activeAssessment?.id) {
        mutableStateOf(activeAssessment?.title ?: "Asesmen Sumatif Akhir Semester Ganjil IPS IX")
    }
    var subject by remember(activeAssessment?.id) {
        mutableStateOf(activeAssessment?.subject ?: "Ilmu Pengetahuan Sosial (IPS)")
    }
    var gradeClass by remember(activeAssessment?.id) {
        mutableStateOf(activeAssessment?.gradeClass ?: "IX (Sembilan)")
    }
    var academicYear by remember(activeAssessment?.id) {
        mutableStateOf(activeAssessment?.academicYear ?: settings.academicYear)
    }
    var teacherName by remember(activeAssessment?.id) {
        mutableStateOf(activeAssessment?.teacherName ?: settings.teacherName)
    }

    val pgKeys = remember(activeAssessment?.id) {
        mutableStateListOf<String>().apply {
            addAll(List(40) { idx -> activeAssessment?.pgKeys?.getOrNull(idx).orEmpty() })
        }
    }
    var pgTopics by remember(activeAssessment?.id) {
        mutableStateOf(activeAssessment?.pgTopics ?: List(40) { "" })
    }
    var pgSummaries by remember(activeAssessment?.id) {
        mutableStateOf(activeAssessment?.pgQuestionSummaries ?: List(40) { "" })
    }
    var essayRubrics by remember(activeAssessment?.id) {
        mutableStateOf<List<EssayRubric>>(
            activeAssessment?.essayRubrics?.ifEmpty { ScoringEngine.defaultIpsClassIxRubrics() }
                ?: ScoringEngine.defaultIpsClassIxRubrics()
        )
    }
    var warnings by remember(activeAssessment?.id) {
        mutableStateOf(activeAssessment?.extractionWarnings.orEmpty())
    }
    var confirmed by remember(activeAssessment?.id) {
        mutableStateOf(activeAssessment?.confirmedByTeacher ?: false)
    }

    // Apply extracted data when extraction succeeds
    LaunchedEffect(extractionState) {
        if (extractionState is UiState.Success) {
            val data = extractionState.data
            title = data.title
            subject = data.subject
            gradeClass = data.gradeClass
            academicYear = data.academicYear
            teacherName = data.teacherName
            for (i in 0 until 40) {
                pgKeys[i] = data.pgKeys.getOrNull(i).orEmpty()
            }
            pgTopics = data.pgTopics
            pgSummaries = data.pgQuestionSummaries
            essayRubrics = data.essayRubrics
            warnings = data.warnings
            confirmed = false
        }
    }

    val soalPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        uri?.let {
            soalUri = it
            soalFileName = DocumentFileHelper.getFileName(context, it)
        }
    }

    val kisiPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        uri?.let {
            kisiUri = it
            kisiFileName = DocumentFileHelper.getFileName(context, it)
        }
    }

    val filledKeysCount = pgKeys.count { it in listOf("A", "B", "C", "D") }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Saved Assessments Switcher
        if (assessments.isNotEmpty()) {
            item {
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text("Asesmen Tersimpan", style = MaterialTheme.typography.titleMedium)
                        assessments.forEach { asm ->
                            val selected = asm.id == activeAssessment?.id
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onSelectAssessment(asm.id) }
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(asm.title, style = MaterialTheme.typography.titleSmall)
                                        Text(
                                            text = if (asm.confirmedByTeacher) "Terkonfirmasi • ${asm.pgKeys.count { it.isNotBlank() }}/40 Kunci PG" else "Perlu Konfirmasi Guru",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = if (asm.confirmedByTeacher) EmeraldAccent else WarningAmber
                                        )
                                    }
                                    IconButton(onClick = { onDeleteAssessment(asm.id) }) {
                                        Icon(Icons.Default.Delete, contentDescription = "Hapus asesmen", tint = MaterialTheme.colorScheme.error)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Document Upload & AI Extraction Card
        item {
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "Unggah Dokumen Sumber (PDF / DOCX / Gambar)",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = "Sistem membaca kunci jawaban PG nomor 1–40 dan pedoman penskoran uraian 41–45 langsung dari dokumen guru tanpa mengarang jawaban.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                soalPicker.launch(
                                    arrayOf(
                                        "application/pdf",
                                        "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
                                        "image/*"
                                    )
                                )
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("upload_soal_button")
                        ) {
                            Icon(Icons.Default.Description, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(if (soalFileName.isBlank()) "1. File Soal" else soalFileName, maxLines = 1)
                        }

                        OutlinedButton(
                            onClick = {
                                kisiPicker.launch(
                                    arrayOf(
                                        "application/pdf",
                                        "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
                                        "image/*"
                                    )
                                )
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("upload_kisi_button")
                        ) {
                            Icon(Icons.AutoMirrored.Filled.MenuBook, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(if (kisiFileName.isBlank()) "2. Kisi-kisi & Kunci" else kisiFileName, maxLines = 1)
                        }
                    }

                    Button(
                        onClick = { onExtractDocuments(soalUri, kisiUri, false) },
                        enabled = (soalUri != null || kisiUri != null) && extractionState !is UiState.Loading,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("extract_uploaded_docs_btn")
                    ) {
                        Icon(Icons.Default.AutoAwesome, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("Baca & Ekstrak Dokumen Terpilih")
                    }

                    OutlinedButton(
                        onClick = {
                            soalFileName = "IPS_9_resmi.pdf"
                            kisiFileName = "Kisi-kisi_IPS_IX_resmi.pdf"
                            onExtractDocuments(null, null, true)
                        },
                        enabled = extractionState !is UiState.Loading,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("load_bundled_docs_btn")
                    ) {
                        Icon(Icons.Default.UploadFile, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("Ekstrak Paket PDF Resmi Terlampir (IPS IX)")
                    }

                    when (extractionState) {
                        is UiState.Loading -> {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                                Text(
                                    "Membaca halaman PDF/DOCX dan mengekstrak kunci & rubrik...",
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                        }
                        is UiState.Error -> {
                            Surface(
                                color = MaterialTheme.colorScheme.errorContainer,
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Text(
                                    text = extractionState.message,
                                    color = MaterialTheme.colorScheme.onErrorContainer,
                                    style = MaterialTheme.typography.bodySmall,
                                    modifier = Modifier.padding(12.dp)
                                )
                            }
                        }
                        else -> Unit
                    }
                }
            }
        }

        // Warnings Banner if inconsistent or incomplete
        if (warnings.isNotEmpty() || filledKeysCount < 40) {
            item {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = WarningContainer)
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Warning, contentDescription = null, tint = WarningAmber)
                            Spacer(Modifier.width(8.dp))
                            Text(
                                "Peringatan Kelengkapan Dokumen",
                                style = MaterialTheme.typography.titleSmall,
                                color = OnWarningContainer
                            )
                        }
                        if (filledKeysCount < 40) {
                            Text(
                                "• Baru $filledKeysCount dari 40 kunci PG terisi. Lengkapi nomor yang masih kosong sebelum konfirmasi.",
                                style = MaterialTheme.typography.bodySmall,
                                color = OnWarningContainer
                            )
                        }
                        warnings.forEach { w ->
                            Text("• $w", style = MaterialTheme.typography.bodySmall, color = OnWarningContainer)
                        }
                    }
                }
            }
        }

        // Metadata Form
        item {
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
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
                        Text("Identitas Asesmen", style = MaterialTheme.typography.titleMedium)
                        StatusPill(
                            text = if (confirmed) "Terkonfirmasi" else "Menunggu Konfirmasi",
                            containerColor = if (confirmed) EmeraldContainer else WarningContainer,
                            contentColor = if (confirmed) OnEmeraldContainer else OnWarningContainer
                        )
                    }
                    OutlinedTextField(
                        value = title,
                        onValueChange = { title = it; confirmed = false },
                        label = { Text("Judul Asesmen") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(
                            value = subject,
                            onValueChange = { subject = it; confirmed = false },
                            label = { Text("Mata Pelajaran") },
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = gradeClass,
                            onValueChange = { gradeClass = it; confirmed = false },
                            label = { Text("Kelas") },
                            modifier = Modifier.weight(0.6f)
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(
                            value = academicYear,
                            onValueChange = { academicYear = it; confirmed = false },
                            label = { Text("Tahun Pelajaran") },
                            modifier = Modifier.weight(0.7f)
                        )
                        OutlinedTextField(
                            value = teacherName,
                            onValueChange = { teacherName = it; confirmed = false },
                            label = { Text("Nama Guru") },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }

        // PG Answer Key Grid 1-40 (Editable & Inspectable)
        item {
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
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
                        Text(
                            "Kunci Jawaban PG Nomor 1–40",
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            "$filledKeysCount / 40",
                            style = MaterialTheme.typography.titleSmall.copy(fontFamily = JetBrainsMonoFamily),
                            color = if (filledKeysCount == 40) EmeraldAccent else WarningAmber
                        )
                    }
                    Text(
                        "Ketuk kotak nomor untuk memeriksa atau memperbaiki huruf kunci (A, B, C, D).",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    FlowRow(
                        maxItemsInEachRow = 5,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        for (idx in 0 until 40) {
                            PgKeyCell(
                                number = idx + 1,
                                currentKey = pgKeys[idx],
                                onSelect = { newKey ->
                                    pgKeys[idx] = newKey
                                    confirmed = false
                                }
                            )
                        }
                    }
                }
            }
        }

        // Essay Rubrics 41-45 Preview
        item {
            Text(
                "Pedoman Penskoran Uraian (Nomor 41–45 • Maksimal 30 Poin)",
                style = MaterialTheme.typography.titleMedium
            )
        }
        items(essayRubrics, key = { it.number }) { rubric ->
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
                        Text(
                            "Nomor ${rubric.number} • ${rubric.topic}",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                        StatusPill(
                            text = "Maks ${ScoringEngine.formatScore(rubric.maxScore)} poin",
                            containerColor = MaterialTheme.colorScheme.secondaryContainer,
                            contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                    }
                    Text(
                        text = rubric.keyAnswer,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    rubric.components.forEach { comp ->
                        Text(
                            text = "• ${comp.label} (maks ${ScoringEngine.formatScore(comp.maxScore)})",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        }

        // Confirm & Save Button
        item {
            Button(
                onClick = {
                    val toSave = (activeAssessment ?: Assessment()).copy(
                        title = title,
                        subject = subject,
                        gradeClass = gradeClass,
                        academicYear = academicYear,
                        teacherName = teacherName,
                        durationMinutes = 120L,
                        sourceSoalFileName = soalFileName,
                        sourceKisiFileName = kisiFileName,
                        pgKeys = pgKeys.toList(),
                        pgTopics = pgTopics,
                        pgQuestionSummaries = pgSummaries,
                        essayRubrics = essayRubrics,
                        extractionWarnings = warnings,
                        confirmedByTeacher = filledKeysCount == 40
                    )
                    confirmed = filledKeysCount == 40
                    onSaveAssessment(toSave)
                },
                enabled = filledKeysCount > 0,
                colors = ButtonDefaults.buttonColors(
                    containerColor = EmeraldAccent,
                    contentColor = Color.White
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
                    .testTag("confirm_assessment_button")
            ) {
                Icon(Icons.Default.CheckCircle, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text(
                    if (filledKeysCount == 40) {
                        "Konfirmasi & Kunci Kunci Jawaban + Rubrik"
                    } else {
                        "Simpan Draf Asesmen ($filledKeysCount/40 Kunci)"
                    }
                )
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
private fun PgKeyCell(
    number: Int,
    currentKey: String,
    onSelect: (String) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    val isFilled = currentKey in listOf("A", "B", "C", "D")
    Box {
        Surface(
            shape = RoundedCornerShape(10.dp),
            color = if (isFilled) MaterialTheme.colorScheme.primaryContainer else WarningContainer,
            modifier = Modifier
                .width(58.dp)
                .height(48.dp)
                .clickable { expanded = true }
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Text(
                    text = "$number",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = if (isFilled) currentKey else "-",
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontFamily = JetBrainsMonoFamily,
                        fontWeight = FontWeight.Bold
                    ),
                    color = if (isFilled) MaterialTheme.colorScheme.primary else WarningAmber
                )
            }
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            listOf("A", "B", "C", "D", "").forEach { opt ->
                DropdownMenuItem(
                    text = { Text(if (opt.isEmpty()) "Kosong (-)" else "Kunci $opt") },
                    onClick = {
                        onSelect(opt)
                        expanded = false
                    }
                )
            }
        }
    }
}
