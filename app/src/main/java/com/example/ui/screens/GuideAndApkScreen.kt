package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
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
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Android
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.ui.components.StatusPill
import com.example.ui.theme.EmeraldAccent
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.NavyPrimary
import com.example.ui.theme.NavySecondary
import com.example.ui.theme.OnWarningContainer
import com.example.ui.theme.WarningContainer
import com.example.util.ApkExportHelper
import java.util.Locale

private const val PREF_NAME = "cerdas_ips_distribution"
private const val KEY_CUSTOM_APK_URL = "custom_apk_url"

@Composable
fun GuideAndApkScreen() {
    val context = LocalContext.current
    val apkInfo = remember { ApkExportHelper.inspectInstalledApk(context) }
    val prefs = remember { context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE) }

    var distributionUrl by remember {
        mutableStateOf(prefs.getString(KEY_CUSTOM_APK_URL, "").orEmpty())
    }
    var urlError by remember { mutableStateOf<String?>(null) }

    val saveApkLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/vnd.android.package-archive")
    ) { uri: Uri? ->
        uri?.let {
            val res = ApkExportHelper.copyApkToUri(context, it)
            if (res.isSuccess) {
                Toast.makeText(context, "File APK berhasil disimpan ke perangkat.", Toast.LENGTH_LONG).show()
            } else {
                Toast.makeText(
                    context,
                    res.exceptionOrNull()?.localizedMessage ?: "Gagal menyimpan file APK.",
                    Toast.LENGTH_LONG
                ).show()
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
        // Hero Header
        item {
            Card(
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
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        StatusPill(
                            text = "Versi Android ${apkInfo.versionName} • CERDAS IPS",
                            containerColor = EmeraldAccent.copy(alpha = 0.25f),
                            contentColor = Color(0xFFD1FAE5)
                        )
                        Text(
                            text = "Panduan & Unduh APK",
                            style = MaterialTheme.typography.headlineSmall,
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.testTag("guide_screen_title")
                        )
                        Text(
                            text = "Ekspor salinan file .apk terpasang, kelola tautan unduhan resmi sekolah/guru, serta pelajari langkah pemasangan dan penggunaan CERDAS IPS di HP Android.",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = 0.88f)
                        )
                    }
                }
            }
        }

        // Card 1: Direct APK Save & Share from Installed Device
        item {
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(Icons.Default.Android, contentDescription = null, tint = EmeraldAccent)
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Unduh / Bagikan File APK Terpasang",
                                style = MaterialTheme.typography.titleMedium,
                                color = NavyPrimary
                            )
                            Text(
                                text = if (apkInfo.available) {
                                    "Ukuran paket: ${String.format(Locale.US, "%.1f", apkInfo.fileSizeMb)} MB"
                                } else {
                                    "Gunakan Android Studio setelah ekspor proyek untuk membangun file APK."
                                },
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Text(
                        text = "Anda dapat menyimpan salinan file CERDAS_IPS.apk langsung ke penyimpanan perangkat atau mengirimkannya ke HP lain melalui WhatsApp/Google Drive.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    if (apkInfo.available && !apkInfo.isStandaloneApk) {
                        Surface(
                            color = WarningContainer,
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text(
                                text = "Perangkat ini menjalankan paket split APK. Untuk membagikan ke HP lain dengan tipe berbeda, bangun APK tunggal melalui Android Studio (Build APK).",
                                style = MaterialTheme.typography.bodySmall,
                                color = OnWarningContainer,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = {
                                saveApkLauncher.launch("CERDAS_IPS_v${apkInfo.versionName}.apk")
                            },
                            enabled = apkInfo.available,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = EmeraldAccent,
                                contentColor = Color.White
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("export_apk_button")
                        ) {
                            Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Simpan APK")
                        }
                        OutlinedButton(
                            onClick = {
                                val res = ApkExportHelper.shareInstalledApk(context)
                                if (res.isFailure) {
                                    Toast.makeText(
                                        context,
                                        res.exceptionOrNull()?.localizedMessage ?: "Gagal membagikan APK.",
                                        Toast.LENGTH_LONG
                                    ).show()
                                }
                            },
                            enabled = apkInfo.available,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("share_apk_button")
                        ) {
                            Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Bagikan APK")
                        }
                    }
                }
            }
        }

        // Card 2: Verified School/Teacher Distribution Link (Google Drive / GitHub Releases)
        item {
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "Tautan Unduhan Langsung Sekolah / Guru",
                        style = MaterialTheme.typography.titleMedium,
                        color = NavyPrimary
                    )
                    Text(
                        text = "Jika Anda telah mengunggah file CERDAS_IPS.apk ke Google Drive atau GitHub Releases, tempel tautannya (https://) di bawah agar mudah dibuka atau dibagikan ke perangkat lain.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    OutlinedTextField(
                        value = distributionUrl,
                        onValueChange = {
                            distributionUrl = it
                            urlError = null
                        },
                        label = { Text("Tautan File APK (https://...)") },
                        placeholder = { Text("https://drive.google.com/...") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("apk_distribution_url_input")
                    )

                    if (!urlError.isNullOrBlank()) {
                        Text(
                            text = urlError!!,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = {
                                val trimmed = distributionUrl.trim()
                                if (!trimmed.startsWith("https://")) {
                                    urlError = "Masukkan tautan valid yang diawali https://"
                                    return@Button
                                }
                                prefs.edit().putString(KEY_CUSTOM_APK_URL, trimmed).apply()
                                try {
                                    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(trimmed))
                                    context.startActivity(intent)
                                } catch (_: Exception) {
                                    Toast.makeText(context, "Tidak ada browser untuk membuka tautan.", Toast.LENGTH_SHORT).show()
                                }
                            },
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("open_apk_link_button")
                        ) {
                            Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Buka Tautan")
                        }

                        OutlinedButton(
                            onClick = {
                                val trimmed = distributionUrl.trim()
                                if (!trimmed.startsWith("https://")) {
                                    urlError = "Masukkan tautan valid yang diawali https://"
                                    return@OutlinedButton
                                }
                                prefs.edit().putString(KEY_CUSTOM_APK_URL, trimmed).apply()
                                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                cm.setPrimaryClip(ClipData.newPlainText("Tautan APK CERDAS IPS", trimmed))
                                Toast.makeText(context, "Tautan disalin ke papan klip.", Toast.LENGTH_SHORT).show()
                            },
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("copy_apk_link_button")
                        ) {
                            Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Salin")
                        }
                    }
                }
            }
        }

        // Card 3: Step-by-Step Guide to Build & Install APK on Android Phone
        item {
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "Langkah demi Langkah Memasang APK di HP Android",
                        style = MaterialTheme.typography.titleMedium,
                        color = NavyPrimary
                    )
                    GuideStepItem(
                        number = "1",
                        title = "Dapatkan File CERDAS_IPS.apk",
                        detail = "Tekan tombol Simpan/Bagikan APK di atas dari perangkat yang sudah terpasang, atau buka Google AI Studio di laptop → Export ZIP / Push to GitHub → buka proyek di Android Studio → pilih Build → Build App Bundle(s) / APK(s) → Build APK(s)."
                    )
                    GuideStepItem(
                        number = "2",
                        title = "Pindahkan File APK ke HP",
                        detail = "Kirim file .apk hasil build ke HP Android Anda melalui kabel USB, WhatsApp, atau Google Drive."
                    )
                    GuideStepItem(
                        number = "3",
                        title = "Izinkan Pemasangan Aplikasi",
                        detail = "Buka file .apk di HP lewat File Manager atau Unduhan. Jika diminta izin keamanan, ketuk Setelan lalu aktifkan 'Izinkan dari sumber ini' untuk aplikasi pembuka file."
                    )
                    GuideStepItem(
                        number = "4",
                        title = "Pasang & Masuk Akun Google Guru",
                        detail = "Ketuk Pasang (Instal), tunggu hingga selesai, buka CERDAS IPS, lalu masuk menggunakan akun Google guru Anda."
                    )
                }
            }
        }

        // Card 4: Step-by-Step Teacher Workflow Guide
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
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Default.Info, contentDescription = null, tint = NavyPrimary)
                        Text(
                            text = "Alur Koreksi Otomatis CERDAS IPS",
                            style = MaterialTheme.typography.titleMedium,
                            color = NavyPrimary
                        )
                    }
                    HorizontalDivider()
                    GuideStepItem(
                        number = "1",
                        title = "Unggah Soal & Kisi-kisi (Menu Data Asesmen)",
                        detail = "Unggah dokumen PDF/DOCX/Gambar soal dan pedoman penskoran (atau ekstrak paket resmi terlampir), periksa kunci PG nomor 1–40, lalu tekan Konfirmasi & Kunci."
                    )
                    GuideStepItem(
                        number = "2",
                        title = "Siapkan Daftar Peserta Didik",
                        detail = "Tambahkan siswa secara manual atau impor massal dari file Excel (.xlsx / .csv) di menu Data Peserta Didik."
                    )
                    GuideStepItem(
                        number = "3",
                        title = "Input atau Foto Lembar Jawaban",
                        detail = "Pilih siswa aktif di menu Unggah Lembar Jawaban, scan foto LJK PG (atau isi manual 1–40) dan foto jawaban uraian 41–45 untuk transkripsi AI."
                    )
                    GuideStepItem(
                        number = "4",
                        title = "Koreksi Otomatis & Verifikasi Guru",
                        detail = "Jalankan koreksi AI berbasis rubrik resmi (maks. 40 PG + 30 Uraian = 70), tinjau skor tiap komponen, ubah jika perlu, dan tambahkan catatan guru."
                    )
                    GuideStepItem(
                        number = "5",
                        title = "Rekapitulasi Excel/PDF & Analisis KKTP",
                        detail = "Unduh laporan individu PDF di menu Hasil Koreksi, tabel 12+ kolom Excel/PDF di Rekapitulasi Nilai, serta pantau ketuntasan KKTP di Analisis Hasil."
                    )
                }
            }
        }
    }
}

@Composable
private fun GuideStepItem(
    number: String,
    title: String,
    detail: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Surface(
            color = MaterialTheme.colorScheme.primaryContainer,
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier.size(32.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Text(
                    text = number,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Bold
                )
            }
        }
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(text = title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            Text(
                text = detail,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
