package com.allview.app

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import java.util.Locale

enum class FileCategory {
    PDF, TEXT, CSV, PARQUET, DOCX, XLSX, PPTX, IMAGE, UNKNOWN
}

object FileUtils {
    fun getFileName(context: Context, uri: Uri): String {
        var result: String? = null
        if (uri.scheme == "content") {
            context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (index >= 0) result = cursor.getString(index)
                }
            }
        }
        if (result == null) {
            result = uri.path?.substringAfterLast('/') ?: "Unknown File"
        }
        return result!!
    }

    fun getExtension(fileName: String): String {
        return fileName.substringAfterLast('.', "").lowercase(Locale.ROOT)
    }

    fun getCategory(fileName: String, mimeType: String?): FileCategory {
        val ext = getExtension(fileName)
        return when {
            ext == "pdf" || mimeType == "application/pdf" -> FileCategory.PDF
            ext == "csv" || mimeType == "text/csv" -> FileCategory.CSV
            ext == "parquet" || mimeType == "application/vnd.apache.parquet" -> FileCategory.PARQUET
            ext == "docx" || mimeType?.contains("wordprocessingml") == true -> FileCategory.DOCX
            ext == "xlsx" || mimeType?.contains("spreadsheetml") == true -> FileCategory.XLSX
            ext == "pptx" || mimeType?.contains("presentationml") == true -> FileCategory.PPTX
            ext in listOf("jpg", "jpeg", "png", "webp", "gif", "bmp") || mimeType?.startsWith("image/") == true -> FileCategory.IMAGE
            ext in listOf("txt", "md", "json", "xml", "log", "kt", "java", "py", "html", "css", "js", "yaml", "yml", "ini", "conf") || mimeType?.startsWith("text/") == true -> FileCategory.TEXT
            else -> FileCategory.UNKNOWN
        }
    }

    fun getMimeTypeForExt(ext: String): String {
        return when (ext.lowercase(Locale.ROOT)) {
            "pdf" -> "application/pdf"
            "csv" -> "text/csv"
            "txt", "md", "log" -> "text/plain"
            "json" -> "application/json"
            "docx" -> "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
            "xlsx" -> "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
            "pptx" -> "application/vnd.openxmlformats-officedocument.presentationml.presentation"
            "parquet" -> "application/vnd.apache.parquet"
            "jpg", "jpeg" -> "image/jpeg"
            "png" -> "image/png"
            "webp" -> "image/webp"
            else -> "*/*"
        }
    }
}
