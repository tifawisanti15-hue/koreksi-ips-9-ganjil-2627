package com.example.ui.screens

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.domain.AssessmentAnalytics
import com.example.domain.ScoringEngine
import com.example.model.Assessment
import com.example.model.LjkDirection
import com.example.model.Student
import com.example.model.Submission
import com.example.model.TeacherSettings
import com.example.ui.components.GradeDistributionBarChart
import com.example.ui.components.StatusPill
import com.example.ui.theme.EmeraldAccent
import com.example.ui.theme.EmeraldContainer
import com.example.ui.theme.ErrorContainerLight
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.OnEmeraldContainer
import com.example.ui.theme.OnErrorContainerLight
import com.example.ui.theme.OnWarningContainer
import com.example.ui.theme.WarningAmber
import com.example.ui.theme.WarningContainer

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AnalyticsScreen(
    settings: TeacherSettings,
    assessment: Assessment?,
    students: List<Student>,
    submissions: List<Submission>,
    onConfirmKktp: (Double) -> Unit
) {
    val report = AssessmentAnalytics.analyze(assessment, students, submissions, settings.kktp)
    var kktpInput by remember(settings.kktp) { mutableStateOf(settings.kktp.toInt().toString()) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Teacher-controlled KKTP Card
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
                        Text("Pengaturan KKTP Analisis", style = MaterialTheme.typography.titleMedium)
                        StatusPill(
                            text = if (settings.kktpConfirmedByTeacher) "Disetujui Guru" else "Perlu Persetujuan",
                            containerColor = if (settings.kktpConfirmedByTeacher) EmeraldContainer else WarningContainer,
                            contentColor = if (settings.kktpConfirmedByTeacher) OnEmeraldContainer else OnWarningContainer
                        )
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedTextField(
                            value = kktpInput,
                            onValueChange = { kktpInput = it.filter { ch -> ch.isDigit() || ch == '.' } },
                            label = { Text("KKTP (0–100)") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier.weight(1f)
                        )
                        Button(
                            onClick = {
                                val parsed = kktpInput.toDoubleOrNull()?.coerceIn(0.0, 100.0) ?: 75.0
                                onConfirmKktp(parsed)
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = EmeraldAccent, contentColor = Color.White),
                            modifier = Modifier.height(52.dp)
                        ) {
                            Text("Terapkan KKTP")
                        }
                    }
                    Text(
                        text = "Tuntas KKTP: ${report.passedKktpCount} siswa • Belum Tuntas: ${report.failedKktpCount} siswa • Ketuntasan: ${ScoringEngine.formatGrade(report.passRatePercent)}%",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        // Distribution & Metrics
        item {
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text("Distribusi & Statistik Nilai Kelas", style = MaterialTheme.typography.titleMedium)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Rata-rata: ${ScoringEngine.formatGrade(report.averageGrade)}", style = MaterialTheme.typography.titleSmall)
                        Text("Tertinggi: ${ScoringEngine.formatGrade(report.highestGrade)}", style = MaterialTheme.typography.titleSmall, color = EmeraldAccent)
                        Text("Terendah: ${ScoringEngine.formatGrade(report.lowestGrade)}", style = MaterialTheme.typography.titleSmall)
                    }
                    GradeDistributionBarChart(buckets = report.distributionBuckets)
                }
            }
        }

        // Topic Mastery Summary
        item {
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text("Identifikasi Penguasaan Materi", style = MaterialTheme.typography.titleMedium)
                    Text("Materi Sudah Dikuasai (≥ 75%):", style = MaterialTheme.typography.labelLarge, color = EmeraldAccent)
                    if (report.masteredTopics.isEmpty()) {
                        Text("Belum ada data cukup untuk pemetaan.", style = MaterialTheme.typography.bodySmall)
                    } else {
                        report.masteredTopics.take(8).forEach { topic ->
                            Text("✓ $topic", style = MaterialTheme.typography.bodySmall)
                        }
                    }

                    Spacer(Modifier.height(4.dp))
                    Text("Materi Perlu Diperkuat (< 75%):", style = MaterialTheme.typography.labelLarge, color = WarningAmber)
                    if (report.reinforcementTopics.isEmpty()) {
                        Text("Tidak ada materi di bawah 75%.", style = MaterialTheme.typography.bodySmall)
                    } else {
                        report.reinforcementTopics.take(8).forEach { topic ->
                            Text("• $topic", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
        }

        // Essay Attainment (41-45)
        item {
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text("Capaian Tiap Soal Uraian (41–45)", style = MaterialTheme.typography.titleMedium)
                    report.essayItemStats.forEach { stat ->
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text("No. ${stat.number} • ${stat.topic}", style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                                Text(
                                    "${ScoringEngine.formatScore(stat.averageScore)}/${ScoringEngine.formatScore(stat.maxScore)} (${ScoringEngine.formatGrade(stat.masteryPercent)}%)",
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            LinearProgressIndicator(
                                progress = { (stat.masteryPercent / 100.0).toFloat().coerceIn(0f, 1f) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(8.dp),
                                color = if (stat.masteryPercent >= 75.0) EmeraldAccent else WarningAmber
                            )
                        }
                    }
                }
            }
        }

        // PG Item Analysis (1-40)
        item {
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text("Ketepatan Jawaban PG per Nomor (1–40)", style = MaterialTheme.typography.titleMedium)
                    FlowRow(
                        maxItemsInEachRow = 4,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        report.pgItemStats.forEach { stat ->
                            val good = stat.accuracyPercent >= 70.0
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = if (stat.totalAttempted == 0) MaterialTheme.colorScheme.surfaceVariant
                                else if (good) EmeraldContainer else ErrorContainerLight,
                                modifier = Modifier.width(74.dp)
                            ) {
                                Column(
                                    modifier = Modifier.padding(6.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Text("No.${stat.number}", style = MaterialTheme.typography.labelSmall)
                                    Text(
                                        text = if (stat.totalAttempted == 0) "-" else "${stat.accuracyPercent.toInt()}%",
                                        style = MaterialTheme.typography.labelMedium.copy(
                                            fontFamily = JetBrainsMonoFamily,
                                            fontWeight = FontWeight.Bold
                                        ),
                                        color = if (stat.totalAttempted == 0) MaterialTheme.colorScheme.onSurface
                                        else if (good) OnEmeraldContainer else OnErrorContainerLight
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun SettingsScreen(
    settings: TeacherSettings,
    userEmail: String?,
    onSaveSettings: (TeacherSettings) -> Unit,
    onExportBackup: () -> String,
    onRestoreBackup: (String) -> Unit,
    onSignOut: () -> Unit
) {
    val context = LocalContext.current

    var teacherName by remember(settings.teacherName) { mutableStateOf(settings.teacherName) }
    var schoolName by remember(settings.schoolName) { mutableStateOf(settings.schoolName) }
    var academicYear by remember(settings.academicYear) { mutableStateOf(settings.academicYear) }
    var kktpStr by remember(settings.kktp) { mutableStateOf(settings.kktp.toInt().toString()) }
    var kktpConfirmed by remember(settings.kktpConfirmedByTeacher) { mutableStateOf(settings.kktpConfirmedByTeacher) }
    var ljkCols by remember(settings.ljkColumns) { mutableIntStateOf(settings.ljkColumns.toInt().coerceIn(1, 4)) }
    var ljkDir by remember(settings.ljkDirection) { mutableStateOf(settings.ljkDirection) }

    val backupExportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri: Uri? ->
        uri?.let {
            try {
                val json = onExportBackup()
                context.contentResolver.openOutputStream(it)?.use { out ->
                    out.write(json.toByteArray(Charsets.UTF_8))
                }
                Toast.makeText(context, "Cadangan data berhasil disimpan.", Toast.LENGTH_SHORT).show()
            } catch (e: Exception) {
                Toast.makeText(context, "Gagal ekspor cadangan: ${e.localizedMessage}", Toast.LENGTH_LONG).show()
            }
        }
    }

    val backupRestoreLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        uri?.let {
            try {
                val json = context.contentResolver.openInputStream(it)?.bufferedReader()?.use { r -> r.readText() }
                if (!json.isNullOrBlank()) {
                    onRestoreBackup(json)
                }
            } catch (e: Exception) {
                Toast.makeText(context, "Gagal membaca cadangan: ${e.localizedMessage}", Toast.LENGTH_LONG).show()
            }
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text("Identitas Guru & Sekolah", style = MaterialTheme.typography.titleMedium)
                    OutlinedTextField(
                        value = teacherName,
                        onValueChange = { teacherName = it },
                        label = { Text("Nama Guru") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = schoolName,
                        onValueChange = { schoolName = it },
                        label = { Text("Nama Sekolah") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = academicYear,
                        onValueChange = { academicYear = it },
                        label = { Text("Tahun Pelajaran") },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }

        item {
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text("Pengaturan KKTP & Format LJK", style = MaterialTheme.typography.titleMedium)
                    OutlinedTextField(
                        value = kktpStr,
                        onValueChange = {
                            kktpStr = it.filter { ch -> ch.isDigit() || ch == '.' }
                            kktpConfirmed = false
                        },
                        label = { Text("Nilai KKTP (0–100)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = kktpConfirmed, onCheckedChange = { kktpConfirmed = it })
                        Text(
                            "Saya menyetujui nilai KKTP ini untuk analisis ketuntasan kelas.",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }

                    Text("Format Pembacaan LJK Pilihan Ganda:", style = MaterialTheme.typography.labelLarge)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(1, 2, 4).forEach { col ->
                            FilterChip(
                                selected = ljkCols == col,
                                onClick = { ljkCols = col },
                                label = { Text("$col Kolom") }
                            )
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        LjkDirection.entries.forEach { dir ->
                            FilterChip(
                                selected = ljkDir == dir.name,
                                onClick = { ljkDir = dir.name },
                                label = { Text(dir.label) }
                            )
                        }
                    }

                    Button(
                        onClick = {
                            onSaveSettings(
                                settings.copy(
                                    teacherName = teacherName,
                                    schoolName = schoolName,
                                    academicYear = academicYear,
                                    kktp = kktpStr.toDoubleOrNull()?.coerceIn(0.0, 100.0) ?: 75.0,
                                    kktpConfirmedByTeacher = kktpConfirmed,
                                    ljkColumns = ljkCols.toLong(),
                                    ljkDirection = ljkDir
                                )
                            )
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = EmeraldAccent, contentColor = Color.White),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("save_settings_button")
                    ) {
                        Icon(Icons.Default.Save, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("Simpan Pengaturan")
                    }
                }
            }
        }

        // Backup & Restore
        item {
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text("Pencadangan & Pemulihan Data", style = MaterialTheme.typography.titleMedium)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = { backupExportLauncher.launch("cadangan_cerdas_ips.json") },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.Backup, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Ekspor JSON")
                        }
                        OutlinedButton(
                            onClick = { backupRestoreLauncher.launch(arrayOf("application/json", "*/*")) },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.Restore, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Pulihkan")
                        }
                    }
                }
            }
        }

        // Account & Sign Out
        item {
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text("Akun Guru Terhubung", style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = userEmail ?: "Akun Google Guru",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedButton(
                        onClick = onSignOut,
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("sign_out_button")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("Keluar dari Akun")
                    }
                }
            }
        }
    }
}
