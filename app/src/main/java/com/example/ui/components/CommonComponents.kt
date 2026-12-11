package com.example.ui.components

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.Assessment
import androidx.compose.material.icons.automirrored.filled.Assignment
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.automirrored.filled.FactCheck
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import com.example.domain.GradeBucket
import com.example.ui.theme.EmeraldAccent
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.NavyPrimary
import java.io.File

const val ROUTE_DASHBOARD = "dashboard"
const val ROUTE_PESERTA_DIDIK = "peserta_didik"
const val ROUTE_DATA_ASESMEN = "data_asesmen"
const val ROUTE_UNGGAH_JAWABAN = "unggah_jawaban"
const val ROUTE_KOREKSI_OTOMATIS = "koreksi_otomatis"
const val ROUTE_HASIL_KOREKSI = "hasil_koreksi"
const val ROUTE_REKAPITULASI = "rekapitulasi"
const val ROUTE_ANALISIS = "analisis"
const val ROUTE_PENGATURAN = "pengaturan"
const val ROUTE_PANDUAN = "panduan"

enum class AppDestination(
    val route: String,
    val title: String,
    val shortTitle: String,
    val icon: ImageVector
) {
    DASHBOARD(ROUTE_DASHBOARD, "Dashboard", "Beranda", Icons.Default.Dashboard),
    PESERTA_DIDIK(ROUTE_PESERTA_DIDIK, "Data Peserta Didik", "Siswa", Icons.Default.People),
    DATA_ASESMEN(ROUTE_DATA_ASESMEN, "Data Asesmen", "Asesmen", Icons.AutoMirrored.Filled.Assignment),
    UNGGAH_JAWABAN(ROUTE_UNGGAH_JAWABAN, "Unggah Lembar Jawaban", "Unggah", Icons.Default.UploadFile),
    KOREKSI_OTOMATIS(ROUTE_KOREKSI_OTOMATIS, "Koreksi Otomatis", "Koreksi", Icons.Default.AutoAwesome),
    HASIL_KOREKSI(ROUTE_HASIL_KOREKSI, "Hasil Koreksi", "Hasil", Icons.AutoMirrored.Filled.FactCheck),
    REKAPITULASI(ROUTE_REKAPITULASI, "Rekapitulasi Nilai", "Rekap", Icons.Default.Assessment),
    ANALISIS(ROUTE_ANALISIS, "Analisis Hasil", "Analisis", Icons.Default.Analytics),
    PENGATURAN(ROUTE_PENGATURAN, "Pengaturan", "Setelan", Icons.Default.Settings),
    PANDUAN(ROUTE_PANDUAN, "Panduan & Unduh APK", "Panduan", Icons.AutoMirrored.Filled.HelpOutline)
}

@Composable
fun StatMetricCard(
    label: String,
    value: String,
    subtitle: String,
    icon: ImageVector,
    accentColor: Color = MaterialTheme.colorScheme.primary,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Surface(
                    color = accentColor.copy(alpha = 0.12f),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = accentColor,
                        modifier = Modifier
                            .padding(6.dp)
                            .size(18.dp)
                    )
                }
            }
            Text(
                text = value,
                style = MaterialTheme.typography.headlineSmall.copy(
                    fontFamily = JetBrainsMonoFamily,
                    fontWeight = FontWeight.Bold
                ),
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun StatusPill(
    text: String,
    containerColor: Color,
    contentColor: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        color = containerColor,
        shape = RoundedCornerShape(999.dp)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = contentColor,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
        )
    }
}

@Composable
fun GradeDistributionBarChart(
    buckets: List<GradeBucket>,
    modifier: Modifier = Modifier
) {
    val maxCount = (buckets.maxOfOrNull { it.count } ?: 0).coerceAtLeast(1)
    val barColor = EmeraldAccent
    val navyColor = NavyPrimary
    val trackColor = MaterialTheme.colorScheme.surfaceVariant

    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(140.dp)
        ) {
            if (buckets.isEmpty()) return@Canvas
            val spacing = 16.dp.toPx()
            val barWidth = ((size.width - spacing * (buckets.size + 1)) / buckets.size).coerceAtLeast(16f)
            val usableH = size.height - 12.dp.toPx()

            buckets.forEachIndexed { index, bucket ->
                val x = spacing + index * (barWidth + spacing)
                drawRoundRect(
                    color = trackColor,
                    topLeft = Offset(x, 6.dp.toPx()),
                    size = Size(barWidth, usableH),
                    cornerRadius = CornerRadius(10.dp.toPx(), 10.dp.toPx())
                )
                val fraction = bucket.count.toFloat() / maxCount.toFloat()
                val h = (usableH * fraction).coerceAtLeast(if (bucket.count > 0) 10f else 0f)
                if (h > 0f) {
                    val color = if (index >= 2) barColor else navyColor
                    drawRoundRect(
                        color = color,
                        topLeft = Offset(x, 6.dp.toPx() + (usableH - h)),
                        size = Size(barWidth, h),
                        cornerRadius = CornerRadius(10.dp.toPx(), 10.dp.toPx())
                    )
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceAround
        ) {
            buckets.forEach { bucket ->
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = "${bucket.count}",
                        style = MaterialTheme.typography.titleSmall.copy(
                            fontFamily = JetBrainsMonoFamily,
                            fontWeight = FontWeight.Bold
                        ),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = bucket.label,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
fun rememberCameraCaptureLauncher(
    onCaptured: (Uri) -> Unit,
    onPermissionDenied: () -> Unit
): () -> Unit {
    val context = LocalContext.current
    var pendingUri by remember { mutableStateOf<Uri?>(null) }

    val takePictureLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { success ->
        if (success) {
            pendingUri?.let(onCaptured)
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            val uri = createTempImageUri(context)
            pendingUri = uri
            takePictureLauncher.launch(uri)
        } else {
            onPermissionDenied()
        }
    }

    return remember {
        {
            val hasPerm = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.CAMERA
            ) == PackageManager.PERMISSION_GRANTED
            if (hasPerm) {
                val uri = createTempImageUri(context)
                pendingUri = uri
                takePictureLauncher.launch(uri)
            } else {
                permissionLauncher.launch(Manifest.permission.CAMERA)
            }
        }
    }
}

private fun createTempImageUri(context: Context): Uri {
    val file = File(context.cacheDir, "cam_${System.currentTimeMillis()}.jpg")
    return FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
}

@Composable
fun EmptyPlaceholderCard(
    icon: ImageVector,
    title: String,
    description: String,
    action: (@Composable () -> Unit)? = null
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .background(MaterialTheme.colorScheme.primaryContainer, RoundedCornerShape(16.dp)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(28.dp)
                )
            }
            Text(text = title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Text(
                text = description,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (action != null) {
                Spacer(Modifier.height(4.dp))
                action()
            }
        }
    }
}
