package com.example.ui.theme

import android.content.Context
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.graphics.drawable.AnimatedImageDrawable
import android.net.Uri
import android.os.Build
import android.webkit.MimeTypeMap
import android.widget.ImageView
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.viewinterop.AndroidView
import java.io.File

enum class BgScaleMode(val label: String) {
    EXPAND("EXPANDIR"),
    CROP("CORTE"),
    WIDE("WIDE"),
    FIT("AJUSTAR")
}

object WallpaperStorage {
    private const val FILE_PREFIX = "custom_bg_"

    fun copyFromUri(context: Context, uri: Uri): String? {
        return runCatching {
            val mime = context.contentResolver.getType(uri).orEmpty()
            val extFromMime = MimeTypeMap.getSingleton().getExtensionFromMimeType(mime)
            val ext = when {
                extFromMime.equals("gif", ignoreCase = true) || mime.contains("gif", ignoreCase = true) -> "gif"
                extFromMime.equals("png", ignoreCase = true) || mime.contains("png", ignoreCase = true) -> "png"
                extFromMime.equals("webp", ignoreCase = true) || mime.contains("webp", ignoreCase = true) -> "webp"
                else -> "jpg"
            }

            // Remove old wallpaper files to prevent storage buildup
            context.filesDir.listFiles()?.forEach { f ->
                if (f.name.startsWith(FILE_PREFIX)) {
                    f.delete()
                }
            }

            val destFile = File(context.filesDir, "${FILE_PREFIX}${System.currentTimeMillis()}.$ext")
            context.contentResolver.openInputStream(uri)?.use { input ->
                destFile.outputStream().use { output ->
                    input.copyTo(output)
                }
            } ?: return null

            if (destFile.exists() && destFile.length() > 0L) destFile.absolutePath else null
        }.getOrNull()
    }

    fun clearFiles(context: Context) {
        runCatching {
            context.filesDir.listFiles()?.forEach { f ->
                if (f.name.startsWith(FILE_PREFIX)) {
                    f.delete()
                }
            }
        }
    }
}

@Composable
fun AppBackgroundLayer(
    imagePath: String?,
    scaleMode: BgScaleMode,
    modifier: Modifier = Modifier
) {
    if (imagePath.isNullOrBlank()) return
    val file = remember(imagePath) { File(imagePath) }
    if (!file.exists()) return

    val isGif = remember(imagePath) {
        imagePath.lowercase().endsWith(".gif")
    }

    if (isGif && Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        AndroidView(
            modifier = modifier
                .fillMaxSize()
                .clipToBounds(),
            factory = { ctx ->
                ImageView(ctx).apply {
                    adjustViewBounds = false
                }
            },
            update = { view ->
                view.scaleType = when (scaleMode) {
                    BgScaleMode.EXPAND -> ImageView.ScaleType.FIT_XY
                    BgScaleMode.CROP -> ImageView.ScaleType.CENTER_CROP
                    BgScaleMode.WIDE -> ImageView.ScaleType.CENTER_CROP
                    BgScaleMode.FIT -> ImageView.ScaleType.FIT_CENTER
                }
                val currentTag = view.tag as? String
                if (currentTag != imagePath) {
                    view.tag = imagePath
                    runCatching {
                        val source = ImageDecoder.createSource(file)
                        val drawable = ImageDecoder.decodeDrawable(source)
                        view.setImageDrawable(drawable)
                        if (drawable is AnimatedImageDrawable) {
                            drawable.repeatCount = AnimatedImageDrawable.REPEAT_INFINITE
                            drawable.start()
                        }
                    }
                }
            }
        )
    } else {
        val imageBitmap = remember(imagePath) {
            runCatching {
                BitmapFactory.decodeFile(file.absolutePath)?.asImageBitmap()
            }.getOrNull()
        }
        if (imageBitmap != null) {
            val contentScale = when (scaleMode) {
                BgScaleMode.EXPAND -> ContentScale.FillBounds
                BgScaleMode.CROP -> ContentScale.Crop
                BgScaleMode.WIDE -> ContentScale.FillWidth
                BgScaleMode.FIT -> ContentScale.Fit
            }
            Box(
                modifier = modifier
                    .fillMaxSize()
                    .clipToBounds(),
                contentAlignment = Alignment.Center
            ) {
                Image(
                    bitmap = imageBitmap,
                    contentDescription = "Fundo personalizado do app",
                    contentScale = contentScale,
                    modifier = Modifier.fillMaxSize()
                )
            }
        }
    }
}
