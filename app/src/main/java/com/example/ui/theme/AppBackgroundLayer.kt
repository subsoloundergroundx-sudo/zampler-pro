package com.example.ui.theme

import android.content.Context
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.graphics.drawable.AnimatedImageDrawable
import android.graphics.drawable.Drawable
import android.net.Uri
import android.os.Build
import android.webkit.MimeTypeMap
import android.widget.ImageView
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.viewinterop.AndroidView
import com.example.core.AppDispatchers
import kotlinx.coroutines.withContext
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

private fun decodeSampledBitmap(file: File, maxDimPx: Int = 1920): ImageBitmap? = runCatching {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(file.absolutePath, bounds)
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@runCatching null

    var sampleSize = 1
    while (bounds.outWidth / sampleSize > maxDimPx || bounds.outHeight / sampleSize > maxDimPx) {
        sampleSize *= 2
    }
    val opts = BitmapFactory.Options().apply {
        inSampleSize = sampleSize
        inPreferredConfig = android.graphics.Bitmap.Config.RGB_565
    }
    BitmapFactory.decodeFile(file.absolutePath, opts)?.asImageBitmap()
}.getOrNull()

@Composable
fun AppBackgroundLayer(
    imagePath: String?,
    scaleMode: BgScaleMode,
    modifier: Modifier = Modifier,
    paused: Boolean = false
) {
    if (imagePath.isNullOrBlank()) return
    val file = remember(imagePath) { File(imagePath) }
    val isGif = remember(imagePath) {
        imagePath.lowercase().endsWith(".gif")
    }

    if (isGif && Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        val gifDrawable by produceState<Drawable?>(initialValue = null, key1 = imagePath) {
            value = withContext(AppDispatchers.Media) {
                if (!file.exists()) return@withContext null
                runCatching {
                    val source = ImageDecoder.createSource(file)
                    ImageDecoder.decodeDrawable(source) { decoder, info, _ ->
                        val maxSide = maxOf(info.size.width, info.size.height)
                        if (maxSide > 1280) {
                            val scale = 1280f / maxSide.toFloat()
                            decoder.setTargetSize(
                                (info.size.width * scale).toInt().coerceAtLeast(1),
                                (info.size.height * scale).toInt().coerceAtLeast(1)
                            )
                        }
                    }
                }.getOrNull()
            }
        }
        val activeDrawable = gifDrawable ?: return
        AndroidView(
            modifier = modifier
                .fillMaxSize()
                .clipToBounds(),
            factory = { ctx ->
                ImageView(ctx).apply {
                    adjustViewBounds = false
                    setLayerType(ImageView.LAYER_TYPE_HARDWARE, null)
                }
            },
            update = { view ->
                view.scaleType = when (scaleMode) {
                    BgScaleMode.EXPAND -> ImageView.ScaleType.FIT_XY
                    BgScaleMode.CROP -> ImageView.ScaleType.CENTER_CROP
                    BgScaleMode.WIDE -> ImageView.ScaleType.CENTER_CROP
                    BgScaleMode.FIT -> ImageView.ScaleType.FIT_CENTER
                }
                if (view.drawable !== activeDrawable) {
                    (view.drawable as? AnimatedImageDrawable)?.stop()
                    view.setImageDrawable(activeDrawable)
                }
                if (activeDrawable is AnimatedImageDrawable) {
                    activeDrawable.repeatCount = AnimatedImageDrawable.REPEAT_INFINITE
                    if (paused) {
                        if (activeDrawable.isRunning) activeDrawable.stop()
                    } else {
                        if (!activeDrawable.isRunning) activeDrawable.start()
                    }
                }
            },
            onRelease = { view ->
                (view.drawable as? AnimatedImageDrawable)?.stop()
                view.setImageDrawable(null)
            }
        )
    } else {
        val imageBitmap by produceState<ImageBitmap?>(initialValue = null, key1 = imagePath) {
            value = withContext(AppDispatchers.Media) {
                if (!file.exists()) null else decodeSampledBitmap(file, maxDimPx = 1920)
            }
        }
        val bitmap = imageBitmap ?: return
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
                bitmap = bitmap,
                contentDescription = "Fundo personalizado do app",
                contentScale = contentScale,
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}
