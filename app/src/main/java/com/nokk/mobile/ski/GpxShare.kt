package com.nokk.mobile.ski

import android.content.ClipData
import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import java.io.File

/** Salva il GPX nella cache dell'app e apre il selettore «Condividi con» di Android. */
object GpxShare {
    /** Cartella della cache esposta dal FileProvider (vedi `update_paths.xml`). */
    private const val EXPORTS_DIR = "exports"

    /** Circa [MAX_KEPT] file bastano per le condivisioni recenti. */
    private const val MAX_KEPT = 4

    fun share(context: Context, outing: SkiOuting) {
        val dir = File(context.cacheDir, EXPORTS_DIR).apply { mkdirs() }
        dir.listFiles()
            ?.sortedByDescending { it.lastModified() }
            ?.drop(MAX_KEPT)
            ?.forEach { runCatching { it.delete() } }
        val file = File(dir, SkiGpx.fileName(outing))
        file.writeText(SkiGpx.build(outing))
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.updates", file)
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "application/gpx+xml"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, "NOKK · Uscita sci")
            clipData = ClipData.newUri(context.contentResolver, "Uscita sci GPX", uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(send, "Condividi GPX con").apply {
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(chooser)
    }
}
