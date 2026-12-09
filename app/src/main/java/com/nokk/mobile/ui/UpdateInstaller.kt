package com.nokk.mobile.ui

import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import java.io.File
import java.security.MessageDigest

/** L'APK scaricato è in cache: va esposto con FileProvider al pacchetto di sistema. */
fun installApk(context: Context, file: File) {
    val uri: Uri = FileProvider.getUriForFile(context, "${context.packageName}.updates", file)
    val intent = Intent(Intent.ACTION_VIEW).apply {
        setDataAndType(uri, "application/vnd.android.package-archive")
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    context.startActivity(intent)
}

/** Da Android 8 l'utente deve consentire l'installazione da questa app. */
fun canInstallApk(context: Context): Boolean = context.packageManager.canRequestPackageInstalls()

fun openInstallPermission(context: Context) {
    val intent = Intent(
        Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
        Uri.parse("package:${context.packageName}"),
    ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    context.startActivity(intent)
}

/** Impronte SHA-256 delle firme dell'app installata. */
fun installedSignatureDigests(context: Context): List<String> {
    val info = runCatching {
        context.packageManager.getPackageInfo(context.packageName, signatureFlags())
    }.getOrNull() ?: return emptyList()
    return signatureDigests(info)
}

/** Impronte SHA-256 delle firme dell'APK scaricato. */
fun archiveSignatureDigests(context: Context, file: File): List<String> {
    val info = runCatching {
        context.packageManager.getPackageArchiveInfo(file.absolutePath, signatureFlags())
    }.getOrNull() ?: return emptyList()
    return signatureDigests(info)
}

@Suppress("DEPRECATION")
private fun signatureFlags(): Int =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        PackageManager.GET_SIGNING_CERTIFICATES
    } else {
        PackageManager.GET_SIGNATURES
    }

@Suppress("DEPRECATION")
private fun signatureDigests(info: PackageInfo): List<String> {
    val signatures = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        info.signingInfo?.apkContentsSigners?.map { it.toByteArray() } ?: emptyList()
    } else {
        info.signatures?.map { it.toByteArray() } ?: emptyList()
    }
    return signatures.map { bytes ->
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
    }
}
