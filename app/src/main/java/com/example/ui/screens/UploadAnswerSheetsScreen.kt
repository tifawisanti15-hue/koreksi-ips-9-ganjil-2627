package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.ai.EssayOcrResult
import com.example.ai.PgOcrResult
import com.example.domain.ScoringEngine
import com.example.model.Assessment
import com.example.model.LjkDirection
import com.example.model.Student
import com.example.model.Submission
import com.example.model.TeacherSettings
import com.example.model.UiState
import com.example.ui.components.StatusPill
import com.example.ui.components.rememberCameraCaptureLauncher
import com.example.ui.theme.EmeraldAccent
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.OnWarningContainer
import com.example.ui.theme.WarningAmber
import com.example.ui.theme.WarningContainer
import java.io.File

@Composable
fun UploadAnswerSheetsScreen(
    settings: TeacherSettings,
    assessment: Assessment?,
    students: List<Student>,
    selectedStudentId: String?,
    submissions: List<Submission>,
    pgOcrState: UiState<PgOcrResult>?,
    essayOcrState: UiState<EssayOcrResult>?,
    onSelectStudent: (String) -> Unit,
    onRunPgOcr: (Assessment, Student, Submission?, Uri, Int, String) -> Unit,
    onSaveManualPg: (Assessment, Student, Submission?, List<String>) -> Unit,
    onRunEssayOcr: (Assessment, Student, Submission?, List<Uri>) -> Unit,
    onSaveEssayTranscripts: (Assessment, Student, Submission?, Map<Long, String>) -> Unit,
    onProceedToGrading: () -> Unit,
    onCameraDenied: () -> Unit
) {
    val activeStudent = students.firstOrNull { it.id == selectedStudentId } ?: students.firstOrNull()
    val existingSubmission = remember(activeStudent?.id, assessment?.id, submissions) {
        if (activeStudent != null && assessment != null) {
            submissions.firstOrNull { it.studentId == activeStudent.id && it.assessmentId == assessment.id }
        } else null
    }

    var pgMethodIndex by remember { mutableIntStateOf(0) } // 0 = Foto OCR, 1 = Manual
    var ljkColumns by remember(settings.ljkColumns) { mutableIntStateOf(settings.ljkColumns.toInt().coerceIn(1, 4)) }
    var ljkDirection by remember(settings.ljkDirection) { mutableStateOf(settings.ljkDirection) }

    val pgAnswers = remember(activeStudent?.id, existingSubmission?.pgAnswers) {
        mutableStateListOf<String>().apply {
            addAll(List(40) { idx -> existingSubmission?.pgAnswers?.getOrNull(idx).orEmpty() })
        }
    }
    val uncertainNumbers = remember(pgOcrState) {
        if (pgOcrState is UiState.Success) pgOcrState.data.uncertainNumbers.toSet() else emptySet()
    }

    val essayTexts = remember(activeStudent?.id, existingSubmission?.essayResults) {
        mutableStateMapOf<Long, String>().apply {
            (41L..45L).forEach { num ->
                put(num, existingSubmission?.essayResults?.firstOrNull { it.number == num }?.studentAnswerText.orEmpty())
            }
        }
    }

    LaunchedEffect(pgOcrState) {
        if (pgOcrState is UiState.Success) {
            pgOcrState.data.answers.forEachIndexed { idx, ans ->
                if (idx < 40) pgAnswers[idx] = ans
            }
        }
    }
    LaunchedEffect(essayOcrState) {
        if (essayOcrState is UiState.Success) {
            essayOcrState.data.answersByNumber.forEach { (num, text) ->
                essayTexts[num.toLong()] = text
            }
        }
    }

    val pgPhotoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null && assessment != null && activeStudent != null) {
            onRunPgOcr(assessment, activeStudent, existingSubmission, uri, ljkColumns, ljkDirection)
        }
    }
    val pgCameraLauncher = rememberCameraCaptureLauncher(
        onCaptured = { uri ->
            if (assessment != null && activeStudent != null) {
                onRunPgOcr(assessment, activeStudent, existingSubmission, uri, ljkColumns, ljkDirection)
            }
        },
        onPermissionDenied = onCameraDenied
    )

    val essayPhotoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 5)
    ) { uris ->
        if (uris.isNotEmpty() && assessment != null && activeStudent != null) {
            onRunEssayOcr(assessment, activeStudent, existingSubmission, uris)
        }
    }
    val essayCameraLauncher = rememberCameraCaptureLauncher(
        onCaptured = { uri ->
            if (assessment != null && activeStudent != null) {
                onRunEssayOcr(assessment, activeStudent, existingSubmission, listOf(uri))
            }
        },
        onPermissionDenied = onCameraDenied
    )

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Guard if assessment missing/unconfirmed or no students
        if (assessment == null || !assessment.confirmedByTeacher) {
            item {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = WarningContainer)
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(Icons.Default.Warning, contentDescription = null, tint = WarningAmber)
                        Text(
                            text = "Kunci jawaban dan pedoman penskoran belum dikonfirmasi di menu Data Asesmen. Silakan konfirmasi terlebih dahulu agar koreksi akurat.",
                            style = MaterialTheme.typography.bodySmall,
                            color = OnWarningContainer
                        )
                    }
                }
            }
        }

        // Student Selector Card
        item {
            StudentPickerCard(
                students = students,
                selectedStudent = activeStudent,
                onSelectStudent = onSelectStudent
            )
        }

        if (activeStudent != null && assessment != null) {
            // Section A: Pilihan Ganda 1-40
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
                        val livePgScore = ScoringEngine.scoreMultipleChoice(pgAnswers, assessment.pgKeys)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                "Bagian A: Pilihan Ganda (1–40)",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                            StatusPill(
                                text = "Skor PG: $livePgScore / 40",
                                containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                        }

                        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                            SegmentedButton(
                                selected = pgMethodIndex == 0,
                                onClick = { pgMethodIndex = 0 },
                                shape = SegmentedButtonDefaults.itemShape(0, 2)
                            ) { Text("Foto LJK (OCR)") }
                            SegmentedButton(
                                selected = pgMethodIndex == 1,
                                onClick = { pgMethodIndex = 1 },
                                shape = SegmentedButtonDefaults.itemShape(1, 2)
                            ) { Text("Input Manual 1–40") }
                        }

                        if (pgMethodIndex == 0) {
                            // LJK Format config
                            Text(
                                "Pengaturan Format Lembar Jawaban PG",
                                style = MaterialTheme.typography.labelLarge
                            )
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Kolom:", style = MaterialTheme.typography.bodySmall)
                                listOf(1, 2, 4).forEach { col ->
                                    FilterChip(
                                        selected = ljkColumns == col,
                                        onClick = { ljkColumns = col },
                                        label = { Text("$col") }
                                    )
                                }
                                Spacer(Modifier.width(4.dp))
                                FilterChip(
                                    selected = ljkDirection == LjkDirection.VERTIKAL.name,
                                    onClick = { ljkDirection = LjkDirection.VERTIKAL.name },
                                    label = { Text("Vertikal") }
                                )
                                FilterChip(
                                    selected = ljkDirection == LjkDirection.HORIZONTAL.name,
                                    onClick = { ljkDirection = LjkDirection.HORIZONTAL.name },
                                    label = { Text("Horiz.") }
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Button(
                                    onClick = { pgCameraLauncher() },
                                    enabled = pgOcrState !is UiState.Loading,
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("camera_pg_button")
                                ) {
                                    Icon(Icons.Default.CameraAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Kamera PG")
                                }
                                OutlinedButton(
                                    onClick = {
                                        pgPhotoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                                    },
                                    enabled = pgOcrState !is UiState.Loading,
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("gallery_pg_button")
                                ) {
                                    Icon(Icons.Default.PhotoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Galeri PG")
                                }
                            }

                            if (pgOcrState is UiState.Loading) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                                    Text("AI Vision sedang membaca lembar jawaban PG...", style = MaterialTheme.typography.bodySmall)
                                }
                            } else if (pgOcrState is UiState.Error) {
                                Text(pgOcrState.message, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                            } else if (pgOcrState is UiState.Success && pgOcrState.data.notes.isNotBlank()) {
                                Text("Catatan OCR: ${pgOcrState.data.notes}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }

                        existingSubmission?.pgPhotoPath?.takeIf { it.isNotBlank() }?.let { photoPath ->
                            val file = File(photoPath)
                            if (file.exists()) {
                                AsyncImage(
                                    model = file,
                                    contentDescription = "Foto lembar jawaban PG siswa",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(140.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                )
                            }
                        }

                        Text(
                            "Tabel Jawaban Nomor 1–40 (Ketuk A/B/C/D atau Kosong untuk koreksi manual):",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        // Interactive 1-40 grid
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            for (i in 0 until 40) {
                                val num = i + 1
                                val cur = pgAnswers[i]
                                val key = assessment.pgKeys.getOrNull(i).orEmpty()
                                val isUncertain = num in uncertainNumbers
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .background(
                                            if (isUncertain) WarningContainer.copy(alpha = 0.6f)
                                            else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                                            RoundedCornerShape(10.dp)
                                        )
                                        .padding(horizontal = 10.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(
                                            text = String.format("%02d", num),
                                            style = MaterialTheme.typography.labelLarge.copy(
                                                fontFamily = JetBrainsMonoFamily,
                                                fontWeight = FontWeight.Bold
                                            ),
                                            modifier = Modifier.width(28.dp)
                                        )
                                        if (key.isNotEmpty()) {
                                            Text(
                                                text = "K:$key",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }

                                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                        listOf("A", "B", "C", "D", "").forEach { opt ->
                                            val selected = cur == opt
                                            Surface(
                                                shape = RoundedCornerShape(8.dp),
                                                color = when {
                                                    selected && opt.isEmpty() -> MaterialTheme.colorScheme.outline
                                                    selected && key.isNotEmpty() && opt == key -> EmeraldAccent
                                                    selected -> MaterialTheme.colorScheme.primary
                                                    else -> MaterialTheme.colorScheme.surface
                                                },
                                                modifier = Modifier
                                                    .height(34.dp)
                                                    .clickable { pgAnswers[i] = opt }
                                            ) {
                                                Box(
                                                    contentAlignment = Alignment.Center,
                                                    modifier = Modifier.padding(horizontal = if (opt.isEmpty()) 8.dp else 11.dp)
                                                ) {
                                                    Text(
                                                        text = if (opt.isEmpty()) "-" else opt,
                                                        style = MaterialTheme.typography.labelMedium,
                                                        color = if (selected) Color.White else MaterialTheme.colorScheme.onSurface,
                                                        fontWeight = FontWeight.Bold
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        Button(
                            onClick = { onSaveManualPg(assessment, activeStudent, existingSubmission, pgAnswers.toList()) },
                            colors = ButtonDefaults.buttonColors(containerColor = EmeraldAccent, contentColor = Color.White),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("save_pg_answers_button")
                        ) {
                            Icon(Icons.Default.Save, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text("Simpan Jawaban Pilihan Ganda ($livePgScore/40)")
                        }
                    }
                }
            }

            // Section B: Uraian 41-45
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
                            "Bagian B: Lembar Jawaban Uraian (41–45)",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            "Unggah foto tulisan tangan uraian siswa. Sistem membaca dan mengelompokkan ke nomor 41–45 agar dapat diperiksa guru sebelum dikoreksi AI.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Button(
                                onClick = { essayCameraLauncher() },
                                enabled = essayOcrState !is UiState.Loading,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("camera_essay_button")
                            ) {
                                Icon(Icons.Default.CameraAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Kamera Uraian")
                            }
                            OutlinedButton(
                                onClick = {
                                    essayPhotoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                                },
                                enabled = essayOcrState !is UiState.Loading,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("gallery_essay_button")
                            ) {
                                Icon(Icons.Default.PhotoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Galeri Uraian")
                            }
                        }

                        if (essayOcrState is UiState.Loading) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                                Text("OCR AI Vision sedang membaca tulisan tangan nomor 41–45...", style = MaterialTheme.typography.bodySmall)
                            }
                        } else if (essayOcrState is UiState.Error) {
                            Text(essayOcrState.message, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                        }

                        val paths = existingSubmission?.essayPhotoPaths.orEmpty().filter { File(it).exists() }
                        if (paths.isNotEmpty()) {
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(paths) { p ->
                                    AsyncImage(
                                        model = File(p),
                                        contentDescription = "Foto jawaban uraian",
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .size(110.dp)
                                            .clip(RoundedCornerShape(12.dp))
                                    )
                                }
                            }
                        }

                        (41L..45L).forEach { num ->
                            val rubric = assessment.essayRubrics.firstOrNull { it.number == num }
                            OutlinedTextField(
                                value = essayTexts[num].orEmpty(),
                                onValueChange = { essayTexts[num] = it },
                                label = { Text("Jawaban Nomor $num (${rubric?.topic ?: "Uraian"})") },
                                minLines = 2,
                                maxLines = 6,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("essay_transcript_$num")
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OutlinedButton(
                                onClick = {
                                    onSaveEssayTranscripts(assessment, activeStudent, existingSubmission, essayTexts.toMap())
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                            ) {
                                Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Simpan Teks")
                            }
                            Button(
                                onClick = {
                                    onSaveEssayTranscripts(assessment, activeStudent, existingSubmission, essayTexts.toMap())
                                    onProceedToGrading()
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("proceed_to_grading_button")
                            ) {
                                Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Koreksi AI")
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun StudentPickerCard(
    students: List<Student>,
    selectedStudent: Student?,
    onSelectStudent: (String) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = "Identitas Peserta Didik Aktif",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary
            )
            if (students.isEmpty()) {
                Text(
                    text = "Belum ada peserta didik. Tambahkan siswa di menu Data Peserta Didik terlebih dahulu.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            } else {
                Box {
                    OutlinedButton(
                        onClick = { expanded = true },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("student_picker_button")
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = selectedStudent?.let {
                                    "Absen ${it.absentNumber} • ${it.name} (${it.className})"
                                } ?: "Pilih Peserta Didik...",
                                style = MaterialTheme.typography.titleSmall
                            )
                            Icon(Icons.Default.ArrowDropDown, contentDescription = "Pilih siswa")
                        }
                    }
                    DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                        students.forEach { st ->
                            DropdownMenuItem(
                                text = { Text("Absen ${st.absentNumber} • ${st.name} (${st.className})") },
                                onClick = {
                                    onSelectStudent(st.id)
                                    expanded = false
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}
