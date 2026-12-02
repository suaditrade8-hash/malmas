package com.malmas.scanner

import android.content.Context
import android.net.Uri
import androidx.core.content.FileProvider
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** تخزين ملفات PDF داخل مساحة التطبيق الخاصة (لا تُرفع لأي خادم). */
class ScanStore(private val context: Context) {
    private val dir: File get() = File(context.filesDir, "scans").apply { mkdirs() }

    fun list(): List<File> =
        dir.listFiles { f -> f.extension.equals("pdf", true) }
            ?.sortedByDescending { it.lastModified() } ?: emptyList()

    /** ينسخ ملف PDF الناتج من الماسح إلى مجلد التطبيق باسم يحمل التاريخ. */
    fun save(source: Uri): File {
        val stamp = SimpleDateFormat("yyyy-MM-dd_HH-mm-ss", Locale.US).format(Date())
        val target = File(dir, "مستند_$stamp.pdf")
        context.contentResolver.openInputStream(source)!!.use { input ->
            target.outputStream().use { input.copyTo(it) }
        }
        return target
    }

    fun rename(file: File, newName: String): File {
        val clean = newName.trim().replace(Regex("[\\\\/:*?\"<>|]"), "_").removeSuffix(".pdf")
        if (clean.isEmpty()) return file
        val target = File(dir, "$clean.pdf")
        if (target.exists() && target != file) return file
        return if (file.renameTo(target)) target else file
    }

    fun delete(file: File) = file.delete()

    fun uriFor(file: File): Uri =
        FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
}
