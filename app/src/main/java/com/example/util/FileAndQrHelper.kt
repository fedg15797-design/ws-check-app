package com.example.util

import android.content.ClipData
import android.content.ClipboardManager
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.provider.OpenableColumns
import androidx.core.content.FileProvider
import com.google.zxing.BarcodeFormat
import com.google.zxing.qrcode.QRCodeWriter
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.MultipartBody
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object PhoneNumberParser {
    private val splitRegex = Regex("[\\r\\n,;\\s]+")
    private val nonDigitRegex = Regex("[^0-9]")

    fun parseNumbers(input: String): List<String> {
        if (input.isBlank()) return emptyList()
        val result = LinkedHashSet<String>()
        input.split(splitRegex).forEach { token ->
            var digits = token.replace(nonDigitRegex, "")
            if (digits.startsWith("00")) {
                digits = digits.drop(2)
            }
            if (digits.length in 5..15) {
                result.add(digits)
            }
        }
        return result.toList()
    }

    fun formatForExport(numbers: List<String>): String {
        return numbers.joinToString("\n") { num ->
            val clean = num.trim().removePrefix("+")
            "+$clean"
        }
    }

    fun normalizeForPairing(input: String): String {
        var digits = input.replace(nonDigitRegex, "")
        if (digits.startsWith("00")) {
            digits = digits.drop(2)
        }
        if (Regex("^01[3-9]\\d{8}$").matches(digits)) {
            return "88$digits"
        }
        if (Regex("^881[3-9]\\d{8}$").matches(digits)) {
            return "880${digits.drop(2)}"
        }
        return digits
    }
}

object QrGenerator {
    fun generateQrBitmap(content: String, sizePx: Int = 720): Bitmap? {
        return runCatching {
            val matrix = QRCodeWriter().encode(content, BarcodeFormat.QR_CODE, sizePx, sizePx)
            val width = matrix.width
            val height = matrix.height
            val pixels = IntArray(width * height)
            for (y in 0 until height) {
                val offset = y * width
                for (x in 0 until width) {
                    pixels[offset + x] = if (matrix.get(x, y)) Color.BLACK else Color.WHITE
                }
            }
            Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).apply {
                setPixels(pixels, 0, width, 0, 0, width, height)
            }
        }.getOrNull()
    }
}

object FileHelper {
    private const val MAX_FILE_BYTES = 10 * 1024 * 1024 // 10 MB

    fun copyToClipboard(context: Context, label: String, text: String) {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText(label, text))
    }

    fun getFileName(context: Context, uri: Uri): String {
        var name = "upload"
        context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
            val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (nameIdx >= 0 && cursor.moveToFirst()) {
                name = cursor.getString(nameIdx) ?: name
            }
        }
        return name
    }

    fun isValidNumberFileExtension(fileName: String): Boolean {
        val ext = fileName.substringAfterLast('.', "").lowercase(Locale.US)
        return ext in setOf("txt", "csv", "xlsx", "xls")
    }

    fun readUriBytes(
        context: Context,
        uri: Uri,
        maxBytes: Int = 25 * 1024 * 1024
    ): Result<ByteArray> {
        return runCatching {
            val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                ?: error("Unable to open file")
            if (bytes.size > maxBytes) {
                error("File exceeds size limit")
            }
            bytes
        }
    }

    fun readUriAsMultipart(
        context: Context,
        uri: Uri,
        fieldName: String = "file"
    ): Result<Pair<String, MultipartBody.Part>> {
        return runCatching {
            val fileName = getFileName(context, uri)
            val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                ?: error("Unable to open file")
            if (bytes.size > MAX_FILE_BYTES) {
                error("File exceeds 10 MB limit")
            }
            val mime = context.contentResolver.getType(uri) ?: "application/octet-stream"
            val body = bytes.toRequestBody(mime.toMediaTypeOrNull())
            fileName to MultipartBody.Part.createFormData(fieldName, fileName, body)
        }
    }

    fun timestampTag(): String {
        return SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
    }

    fun saveToDownloads(
        context: Context,
        fileName: String,
        mimeType: String,
        bytes: ByteArray
    ): Result<String> {
        return runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.Downloads.DISPLAY_NAME, fileName)
                    put(MediaStore.Downloads.MIME_TYPE, mimeType)
                    put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
                }
                val resolver = context.contentResolver
                val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                    ?: error("Cannot create Downloads entry")
                resolver.openOutputStream(uri)?.use { it.write(bytes) }
                    ?: error("Cannot write to Downloads")
                fileName
            } else {
                @Suppress("DEPRECATION")
                val dir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
                if (!dir.exists()) dir.mkdirs()
                val file = File(dir, fileName)
                FileOutputStream(file).use { it.write(bytes) }
                file.name
            }
        }
    }

    fun shareBytesAsFile(
        context: Context,
        fileName: String,
        mimeType: String,
        bytes: ByteArray,
        chooserTitle: String
    ) {
        val shareDir = File(context.cacheDir, "shared").apply { mkdirs() }
        val file = File(shareDir, fileName)
        FileOutputStream(file).use { it.write(bytes) }
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file
        )
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(intent, chooserTitle).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(chooser)
    }

    fun openExternalUrl(context: Context, url: String) {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }
}
