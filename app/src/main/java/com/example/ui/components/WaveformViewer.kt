package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.HelveticaFontFamily
import com.example.ui.theme.PastelPink
import com.example.ui.theme.RetroBorder
import com.example.ui.theme.RetroDarkBg
import com.example.ui.theme.RetroPlayGreen

@Composable
fun WaveformViewer(
    waveformPoints: List<Float>,
    cropStart: Float,
    cropEnd: Float,
    onCropChange: (Float, Float) -> Unit,
    activeColor: Color,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(110.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(RetroDarkBg)
            .border(1.dp, RetroBorder, RoundedCornerShape(6.dp))
            .testTag("waveform_viewer")
    ) {
        val currentCropStart = androidx.compose.runtime.rememberUpdatedState(cropStart)
        val currentCropEnd = androidx.compose.runtime.rememberUpdatedState(cropEnd)
        val currentOnCropChange = androidx.compose.runtime.rememberUpdatedState(onCropChange)
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 4.dp, vertical = 6.dp)
                .pointerInput(Unit) {
                    var draggingStart = true
                    var accumStart = 0f
                    var accumEnd = 1f
                    detectDragGestures(
                        onDragStart = { startOffset ->
                            val widthPx = size.width.toFloat().coerceAtLeast(1f)
                            val touchXNorm = (startOffset.x / widthPx).coerceIn(0f, 1f)
                            accumStart = currentCropStart.value
                            accumEnd = currentCropEnd.value
                            val distStart = kotlin.math.abs(touchXNorm - accumStart)
                            val distEnd = kotlin.math.abs(touchXNorm - accumEnd)
                            draggingStart = distStart <= distEnd
                        }
                    ) { change, dragAmount ->
                        change.consume()
                        val widthPx = size.width.toFloat().coerceAtLeast(1f)
                        val deltaNorm = dragAmount.x / widthPx
                        if (draggingStart) {
                            accumStart = (accumStart + deltaNorm).coerceIn(0f, (accumEnd - 0.05f).coerceAtLeast(0f))
                        } else {
                            accumEnd = (accumEnd + deltaNorm).coerceIn((accumStart + 0.05f).coerceAtMost(1f), 1f)
                        }
                        currentOnCropChange.value(accumStart, accumEnd)
                    }
                }
        ) {
            val w = size.width
            val h = size.height
            val midY = h / 2f

            // 1. Draw 8-bit oscilloscope grid lines
            val gridColor = Color(0x1A7EE787)
            val numGridLines = 8
            for (i in 1..numGridLines) {
                val gx = (w / numGridLines) * i
                drawLine(gridColor, Offset(gx, 0f), Offset(gx, h), strokeWidth = 1f)
            }
            drawLine(gridColor, Offset(0f, midY), Offset(w, midY), strokeWidth = 1f)

            // 2. Draw Waveform Peaks (zero allocations inside loop)
            val points = if (waveformPoints.isNotEmpty()) waveformPoints else List(64) { 0.2f }
            val step = w / points.size.toFloat()
            val waveStrokePx = 2.dp.toPx()
            val waveColor = activeColor.copy(alpha = 0.85f)
            val dimColor = Color.Black.copy(alpha = 0.55f)
            val maxPeakH = (midY - 4f).coerceAtLeast(2f)

            for (i in points.indices) {
                val px = i * step
                val peakH = (points[i] * maxPeakH).coerceIn(2f, maxPeakH)
                drawLine(
                    color = waveColor,
                    start = Offset(px, midY - peakH),
                    end = Offset(px, midY + peakH),
                    strokeWidth = waveStrokePx
                )
            }

            // 3. Dim out cropped regions
            val startPx = cropStart * w
            val endPx = cropEnd * w

            // Left dimmed region
            drawRect(
                color = dimColor,
                topLeft = Offset(0f, 0f),
                size = androidx.compose.ui.geometry.Size(startPx, h)
            )

            // Right dimmed region
            drawRect(
                color = dimColor,
                topLeft = Offset(endPx, 0f),
                size = androidx.compose.ui.geometry.Size(w - endPx, h)
            )

            // 4. Crop Handles with Visual Arrow Icons
            // Start Handle (Left Marker) with cyan/green line
            drawLine(
                color = RetroPlayGreen,
                start = Offset(startPx, 0f),
                end = Offset(startPx, h),
                strokeWidth = 3.dp.toPx()
            )

            // End Handle (Right Marker) with pink line
            drawLine(
                color = PastelPink,
                start = Offset(endPx, 0f),
                end = Offset(endPx, h),
                strokeWidth = 3.dp.toPx()
            )
        }

        // Overlay Arrow Icons on crop boundaries
        Box(
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(start = 6.dp, top = 4.dp)
        ) {
            Text(
                text = "◄ CROP",
                fontFamily = HelveticaFontFamily,
                fontSize = 10.sp,
                color = RetroPlayGreen
            )
        }

        Box(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(end = 6.dp, top = 4.dp)
        ) {
            Text(
                text = "CROP ►",
                fontFamily = HelveticaFontFamily,
                fontSize = 10.sp,
                color = PastelPink
            )
        }
    }
}
