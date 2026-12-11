package com.example.util

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.core.content.FileProvider
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream

data class InstalledApkInfo(
    val available: Boolean,
    val isStandaloneApk: Boolean,
    val fileSizeMb: Double,
    val versionName: String,
    val sourcePath: String
)

object ApkExportHelper {

    fun inspectInstalledApk(context: Context): InstalledApkInfo {
        val appInfo = context.applicationInfo
        val sourcePath = appInfo.sourceDir.orEmpty()
        val sourceFile = if (sourcePath.isNotBlank()) File(sourcePath) else null
        val exists = sourceFile != null && sourceFile.exists() && sourceFile.canRead()
        val isStandalone = appInfo.splitSourceDirs.isNullOrEmpty()
        val sizeMb = if (sourceFile != null && exists) sourceFile.length().toDouble() / (1024.0 * 1024.0) else 0.0

        val versionName = try {
            val pm = context.packageManager
            val pkgInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getPackageInfo(
                    context.packageName,
                    android.content.pm.PackageManager.PackageInfoFlags.of(0)
                )
            } else {
                @Suppress("DEPRECATION")
                pm.getPackageInfo(context.packageName, 0)
            }
            pkgInfo.versionName ?: "1.0"
        } catch (_: Exception) {
            "1.0"
        }

        return InstalledApkInfo(
            available = exists,
            isStandaloneApk = isStandalone,
            fileSizeMb = sizeMb,
            versionName = versionName,
            sourcePath = sourcePath
        )
    }

    fun copyApkToUri(context: Context, destinationUri: Uri): Result<Long> = runCatching {
        val info = inspectInstalledApk(context)
        require(info.available) {
            "Berkas APK tidak tersedia pada lingkungan pratinjau/uji ini."
        }
        val sourceFile = File(info.sourcePath)
        var copied = 0L
        context.contentResolver.openOutputStream(destinationUri)?.use { out ->
            FileInputStream(sourceFile).use { input ->
                copied = input.copyTo(out)
            }
        } ?: error("Tidak dapat membuka tujuan penyimpanan APK.")
        copied
    }

    fun shareInstalledApk(context: Context): Result<Unit> = runCatching {
        val info = inspectInstalledApk(context)
        require(info.available) {
            "Berkas APK tidak tersedia pada lingkungan pratinjau/uji ini."
        }
        val exportFile = PdfReportHelper.createExportFile(
            context,
            "CERDAS_IPS_v${info.versionName}.apk"
        )
        FileInputStream(File(info.sourcePath)).use { input ->
            FileOutputStream(exportFile).use { out ->
                input.copyTo(out)
            }
        }
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", exportFile)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "application/vnd.android.package-archive"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, "Aplikasi CERDAS IPS v${info.versionName} (Android APK)")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, "Bagikan File APK CERDAS IPS"))
    }
}
