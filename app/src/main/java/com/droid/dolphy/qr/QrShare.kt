package com.droid.dolphy.qr

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import androidx.core.content.FileProvider
import com.droid.dolphy.R
import java.io.File
import java.io.FileOutputStream

/**
 * Shares a generated QR code as a PNG image through the system share sheet.
 * The image is written to the cache directory, which the app's FileProvider
 * already exposes (see whisperpair_file_paths.xml).
 */
object QrShare {

    fun shareQrImage(context: Context, content: String) {
        val bitmap = QrGenerator.generateQrCode(content, 512) ?: return
        val file = File(context.cacheDir, "qr-share-${content.hashCode()}.png")
        FileOutputStream(file).use { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
        }
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.provider", file)
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "image/png"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(send, context.getString(R.string.common_share)))
    }
}
