package com.razdeli.app.sync

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import java.io.File

object RazdeliFileShare {

    fun shareBundleFile(
        context: Context,
        groupName: String,
        fileBytes: ByteArray,
    ) {
        val exportsDir = File(context.cacheDir, "exports").apply { mkdirs() }
        val safeName = groupName
            .lowercase()
            .replace(Regex("[^a-zа-я0-9]+"), "-")
            .trim('-')
            .ifEmpty { "razdeli" }
        val file = File(exportsDir, "$safeName.razdeli")
        file.writeBytes(fileBytes)

        val uri: Uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file,
        )

        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = "application/octet-stream"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, "Весёлый перекус: $groupName")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(sendIntent, "Поделиться файлом .razdeli")
        chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(chooser)
    }

    fun readBytesFromUri(context: Context, uri: Uri): ByteArray? = runCatching {
        context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
    }.getOrNull()
}
