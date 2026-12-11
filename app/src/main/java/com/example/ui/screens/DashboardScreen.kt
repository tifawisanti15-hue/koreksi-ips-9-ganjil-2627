package com.example.ui.screens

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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.automirrored.filled.Assignment
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Equalizer
import androidx.compose.material.icons.filled.HourglassTop
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.domain.AssessmentAnalytics
import com.example.domain.ScoringEngine
import com.example.model.Assessment
import com.example.model.Student
import com.example.model.Submission
import com.example.model.TeacherSettings
import com.example.ui.components.AppDestination
import com.example.ui.components.GradeDistributionBarChart
import com.example.ui.components.StatMetricCard
import com.example.ui.components.StatusPill
import com.example.ui.theme.EmeraldAccent
import com.example.ui.theme.ErrorCrimson
import com.example.ui.theme.NavyPrimary
import com.example.ui.theme.NavySecondary
import com.example.ui.theme.OnWarningContainer
import com.example.ui.theme.WarningAmber
import com.example.ui.theme.WarningContainer

@Composable
fun DashboardScreen(
    settings: TeacherSettings,
    activeAssessment: Assessment?,
    students: List<Student>,
    submissions: List<Submission>,
    onNavigate: (AppDestination) -> Unit
) {
    val report = AssessmentAnalytics.analyze(
        assessment = activeAssessment,
        students = students,
        submissions = submissions,
        kktp = settings.kktp
    )

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Hero Identity Banner
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = Color.Transparent)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.linearGradient(listOf(NavyPrimary, NavySecondary)),
                            shape = RoundedCornerShape(22.dp)
                        )
                        .padding(20.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            StatusPill(
                                text = "IPS Kelas IX • ${settings.academicYear}",
                                containerColor = EmeraldAccent.copy(alpha = 0.25f),
                                contentColor = Color(0xFFD1FAE5)
                            )
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    Icons.Default.Schedule,
                                    contentDescription = null,
                                    tint = Color.White.copy(alpha = 0.85f),
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    text = "${activeAssessment?.durationMinutes ?: 120} Menit",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = Color.White.copy(alpha = 0.9f)
                                )
                            }
                        }

                        Text(
                            text = activeAssessment?.title ?: "Asesmen Sumatif Akhir Semester Ganjil IPS",
                            style = MaterialTheme.typography.headlineSmall,
                            color = Color.White,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Guru: ${settings.teacherName} • ${settings.schoolName}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color.White.copy(alpha = 0.88f)
                        )
                        Text(
                            text = "Struktur: 40 Pilihan Ganda (Maks 40) + 5 Uraian (Maks 30) • Total Skor 70",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = 0.78f)
                        )

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.padding(top = 4.dp)
                        ) {
                            Button(
                                onClick = { onNavigate(AppDestination.UNGGAH_JAWABAN) },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = EmeraldAccent,
                                    contentColor = Color.White
                                ),
                                modifier = Modifier.testTag("dashboard_upload_btn")
                            ) {
                                Icon(Icons.Default.UploadFile, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Unggah Jawaban")
                            }
                            OutlinedButton(
                                onClick = { onNavigate(AppDestination.DATA_ASESMEN) },
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White)
                            ) {
                                Text(if (activeAssessment == null) "Unggah Soal & Kunci" else "Pedoman Soal")
                            }
                        }
                    }
                }
            }
        }

        // Warnings if Assessment or KKTP not yet confirmed
        if (activeAssessment == null || !activeAssessment.confirmedByTeacher) {
            item {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onNavigate(AppDestination.DATA_ASESMEN) },
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = WarningContainer)
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(Icons.Default.Warning, contentDescription = null, tint = WarningAmber)
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (activeAssessment == null) {
                                    "Langkah 1: Unggah Dokumen Soal & Kisi-kisi"
                                } else {
                                    "Kunci Jawaban & Rubrik Belum Dikonfirmasi"
                                },
                                style = MaterialTheme.typography.titleSmall,
                                color = OnWarningContainer
                            )
                            Text(
                                text = "Ketuk untuk mengunggah PDF/DOCX/Foto soal & kisi-kisi lalu konfirmasi kunci nomor 1–40 dan rubrik uraian.",
                                style = MaterialTheme.typography.bodySmall,
                                color = OnWarningContainer
                            )
                        }
                    }
                }
            }
        }

        if (!settings.kktpConfirmedByTeacher) {
            item {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onNavigate(AppDestination.PENGATURAN) },
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(Icons.Default.Verified, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Konfirmasi KKTP oleh Guru",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                            Text(
                                text = "KKTP saat ini ${ScoringEngine.formatGrade(settings.kktp)}. Buka Pengaturan untuk menetapkan & menyetujui KKTP resmi.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                    }
                }
            }
        }

        // KPI Metrics Grid (2 columns)
        item {
            Text(
                text = "Ringkasan Koreksi Kelas",
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onBackground
            )
            Spacer(Modifier.height(10.dp))
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    StatMetricCard(
                        label = "Sudah Dikoreksi",
                        value = "${report.gradedCount + report.needsVerificationCount}",
                        subtitle = if (report.needsVerificationCount > 0) "${report.needsVerificationCount} perlu verifikasi" else "Dari ${report.totalStudents} siswa",
                        icon = Icons.Default.CheckCircle,
                        accentColor = EmeraldAccent,
                        modifier = Modifier.weight(1f)
                    )
                    StatMetricCard(
                        label = "Belum Dikoreksi",
                        value = "${report.ungradedCount}",
                        subtitle = "Total peserta: ${report.totalStudents}",
                        icon = Icons.Default.HourglassTop,
                        accentColor = WarningAmber,
                        modifier = Modifier.weight(1f)
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    StatMetricCard(
                        label = "Rata-rata Kelas",
                        value = ScoringEngine.formatGrade(report.averageGrade),
                        subtitle = "Skala 0,00 – 100,00",
                        icon = Icons.Default.Equalizer,
                        accentColor = NavyPrimary,
                        modifier = Modifier.weight(1f)
                    )
                    StatMetricCard(
                        label = "Ketuntasan KKTP",
                        value = "${ScoringEngine.formatGrade(report.passRatePercent)}%",
                        subtitle = "${report.passedKktpCount} tuntas (KKTP ${ScoringEngine.formatGrade(report.kktp)})",
                        icon = Icons.Default.Verified,
                        accentColor = EmeraldAccent,
                        modifier = Modifier.weight(1f)
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    StatMetricCard(
                        label = "Nilai Tertinggi",
                        value = ScoringEngine.formatGrade(report.highestGrade),
                        subtitle = "Capaian maksimal kelas",
                        icon = Icons.Default.ArrowUpward,
                        accentColor = EmeraldAccent,
                        modifier = Modifier.weight(1f)
                    )
                    StatMetricCard(
                        label = "Nilai Terendah",
                        value = ScoringEngine.formatGrade(report.lowestGrade),
                        subtitle = "${report.failedKktpCount} belum tuntas",
                        icon = Icons.Default.ArrowDownward,
                        accentColor = ErrorCrimson,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        // Distribution Chart
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Grafik Distribusi Nilai",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        StatusPill(
                            text = "${report.gradedCount + report.needsVerificationCount} data",
                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                    if (report.gradedCount + report.needsVerificationCount == 0) {
                        Text(
                            text = "Belum ada nilai tersimpan. Unggah soal/kisi-kisi, tambahkan data peserta didik, dan mulai koreksi untuk melihat grafik distribusi.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        GradeDistributionBarChart(buckets = report.distributionBuckets)
                    }
                }
            }
        }

        // Alur Cepat Guru
        item {
            Text(
                text = "Alur Cepat Guru",
                style = MaterialTheme.typography.titleLarge
            )
            Spacer(Modifier.height(10.dp))
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                QuickStepTile(
                    step = "1",
                    title = "Data Asesmen & Kunci Jawaban",
                    desc = "Unggah soal & kisi-kisi, konfirmasi kunci PG 1–40 & rubrik uraian",
                    icon = Icons.AutoMirrored.Filled.Assignment,
                    onClick = { onNavigate(AppDestination.DATA_ASESMEN) }
                )
                QuickStepTile(
                    step = "2",
                    title = "Data Peserta Didik",
                    desc = "Kelola nama, kelas, absen, NISN, atau impor dari Excel (.xlsx/.csv)",
                    icon = Icons.Default.People,
                    onClick = { onNavigate(AppDestination.PESERTA_DIDIK) }
                )
                QuickStepTile(
                    step = "3",
                    title = "Unggah & Koreksi Jawaban",
                    desc = "Scan foto PG & tulisan tangan uraian atau input manual",
                    icon = Icons.Default.UploadFile,
                    onClick = { onNavigate(AppDestination.UNGGAH_JAWABAN) }
                )
                QuickStepTile(
                    step = "?",
                    title = "Panduan & Unduh APK",
                    desc = "Langkah pemasangan aplikasi di HP Android, salin APK, dan panduan guru",
                    icon = Icons.AutoMirrored.Filled.HelpOutline,
                    onClick = { onNavigate(AppDestination.PANDUAN) }
                )
            }
        }
    }
}

@Composable
private fun QuickStepTile(
    step: String,
    title: String,
    desc: String,
    icon: ImageVector,
    onClick: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Surface(
                color = MaterialTheme.colorScheme.primary,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.size(40.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        text = step,
                        style = MaterialTheme.typography.titleMedium,
                        color = Color.White,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(text = title, style = MaterialTheme.typography.titleSmall)
                Text(
                    text = desc,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.secondary
            )
        }
    }
}
