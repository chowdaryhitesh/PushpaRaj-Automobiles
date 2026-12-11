package com.example.util

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.core.content.FileProvider
import com.example.R
import java.io.File
import java.io.FileOutputStream

object MediaHelper {

    fun openPhoneDialer(context: Context, phoneNumber: String) {
        val cleaned = phoneNumber.trim()
        if (cleaned.isEmpty()) return
        val intent = Intent(Intent.ACTION_DIAL).apply {
            data = Uri.parse("tel:$cleaned")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(intent) }
    }

    fun resolveDrawableResId(uri: String): Int? {
        if (!uri.startsWith("drawable:")) return null
        return when (uri.removePrefix("drawable:")) {
            "img_inspection_checklist_1796963513292" -> R.drawable.img_inspection_checklist_1796963513292
            "img_vehicle_exterior_1796963514091" -> R.drawable.img_vehicle_exterior_1796963514091
            "img_damage_bumper_1796963514195" -> R.drawable.img_damage_bumper_1796963514195
            "img_engine_repair_1796963515125" -> R.drawable.img_engine_repair_1796963515125
            "img_launcher_badge_1796963512112" -> R.drawable.img_launcher_badge_1796963512112
            else -> null
        }
    }

    fun createCameraOutputUri(context: Context): Pair<File, Uri> {
        val dir = File(context.filesDir, "photos").apply { mkdirs() }
        val file = File(dir, "cap_${System.currentTimeMillis()}.jpg")
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file
        )
        return file to uri
    }

    fun persistPickedImage(context: Context, sourceUri: Uri): String? {
        return runCatching {
            val dir = File(context.filesDir, "photos").apply { mkdirs() }
            val destFile = File(dir, "gal_${System.currentTimeMillis()}.jpg")
            context.contentResolver.openInputStream(sourceUri)?.use { input ->
                FileOutputStream(destFile).use { output ->
                    input.copyTo(output)
                }
            }
            Uri.fromFile(destFile).toString()
        }.getOrNull()
    }

    fun loadScaledBitmap(context: Context, uriString: String, maxDim: Int = 360): Bitmap? {
        return runCatching {
            val drawableId = resolveDrawableResId(uriString)
            val raw = if (drawableId != null) {
                BitmapFactory.decodeResource(context.resources, drawableId)
            } else {
                val parsed = Uri.parse(uriString)
                if (parsed.scheme == "file") {
                    BitmapFactory.decodeFile(parsed.path)
                } else {
                    context.contentResolver.openInputStream(parsed)?.use {
                        BitmapFactory.decodeStream(it)
                    }
                }
            } ?: return null

            val ratio = minOf(maxDim.toFloat() / raw.width, maxDim.toFloat() / raw.height, 1f)
            if (ratio < 1f) {
                val scaled = Bitmap.createScaledBitmap(
                    raw,
                    (raw.width * ratio).toInt().coerceAtLeast(1),
                    (raw.height * ratio).toInt().coerceAtLeast(1),
                    true
                )
                if (scaled !== raw) raw.recycle()
                scaled
            } else {
                raw
            }
        }.getOrNull()
    }
}
