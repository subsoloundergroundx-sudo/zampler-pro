package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.ui.theme.KoalaCoral
import com.example.ui.theme.KoalaCyan
import com.example.ui.theme.LocalPadForgeVisuals
import com.example.ui.theme.PastelMint
import com.example.ui.theme.PastelPink

fun padBankSymbol(bank: Int): String = when (bank.coerceIn(0, 3)) {
    0 -> "□"
    1 -> "×"
    2 -> "○"
    else -> "△"
}

fun padBankColor(bank: Int): Color = when (bank.coerceIn(0, 3)) {
    0 -> PastelPink
    1 -> KoalaCyan
    2 -> KoalaCoral
    else -> PastelMint
}

fun padBankRangeLabel(bank: Int): String = when (bank.coerceIn(0, 3)) {
    0 -> "1-16"
    1 -> "17-32"
    2 -> "33-48"
    else -> "49-64"
}

fun padSymbolLabel(padIndex: Int): String {
    val safe = padIndex.coerceIn(0, 63)
    val bank = safe / 16
    val local = (safe % 16) + 1
    return "${padBankSymbol(bank)}%02d".format(local)
}

@Composable
fun PlayStationGlyph(
    bank: Int,
    tint: Color,
    glyphSize: Dp = 14.dp,
    strokeWidthDp: Dp = 2.dp
) {
    Canvas(modifier = Modifier.size(glyphSize)) {
        val w = size.width
        val h = size.height
        val pad = w * 0.14f
        val stroke = Stroke(
            width = strokeWidthDp.toPx(),
            cap = StrokeCap.Square,
            join = StrokeJoin.Miter
        )
        when (bank.coerceIn(0, 3)) {
            0 -> {
                drawRect(
                    color = tint,
                    topLeft = Offset(pad, pad),
                    size = Size(w - pad * 2f, h - pad * 2f),
                    style = stroke
                )
            }
            1 -> {
                drawLine(
                    color = tint,
                    start = Offset(pad, pad),
                    end = Offset(w - pad, h - pad),
                    strokeWidth = stroke.width,
                    cap = StrokeCap.Round
                )
                drawLine(
                    color = tint,
                    start = Offset(w - pad, pad),
                    end = Offset(pad, h - pad),
                    strokeWidth = stroke.width,
                    cap = StrokeCap.Round
                )
            }
            2 -> {
                drawCircle(
                    color = tint,
                    radius = (minOf(w, h) * 0.5f) - pad,
                    center = Offset(w * 0.5f, h * 0.5f),
                    style = stroke
                )
            }
            else -> {
                val path = Path().apply {
                    moveTo(w * 0.5f, pad)
                    lineTo(w - pad, h - pad)
                    lineTo(pad, h - pad)
                    close()
                }
                drawPath(path = path, color = tint, style = stroke)
            }
        }
    }
}

@Composable
fun PlayStationBankBar(
    activeBank: Int,
    loadedCounts: IntArray,
    onSelectBank: (Int) -> Unit,
    modifier: Modifier = Modifier,
    highlightedBank: Int? = null,
    onBankBoundsChanged: ((Int, Rect) -> Unit)? = null
) {
    val visuals = LocalPadForgeVisuals.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .testTag("pad_bank_bar"),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        for (bank in 0 until 4) {
            val isSelected = bank == activeBank
            val isDragHover = bank == highlightedBank
            val shapeColor = when (bank) {
                0 -> visuals.accentPrimary
                1 -> visuals.accentSecondary
                2 -> visuals.accentRecord
                else -> visuals.textPrimary
            }
            val tint = when {
                isSelected -> shapeColor
                isDragHover -> visuals.textPrimary
                loadedCounts.getOrElse(bank) { 0 } > 0 -> shapeColor.copy(alpha = 0.85f)
                else -> shapeColor.copy(alpha = 0.52f)
            }
            val tileShape = RoundedCornerShape(visuals.cornerRadiusDp)

            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .onGloballyPositioned { coords ->
                        onBankBoundsChanged?.invoke(bank, coords.boundsInRoot())
                    }
                    .clip(tileShape)
                    .background(
                        when {
                            isDragHover -> shapeColor.copy(alpha = 0.34f)
                            isSelected -> shapeColor.copy(alpha = 0.22f)
                            else -> visuals.bgPanel.copy(alpha = 0.88f)
                        }
                    )
                    .border(
                        width = if (isSelected || isDragHover) 1.75.dp else 1.dp,
                        color = when {
                            isDragHover -> visuals.textPrimary
                            isSelected -> shapeColor
                            else -> visuals.borderColor
                        },
                        shape = tileShape
                    )
                    .clickable { onSelectBank(bank) }
                    .semantics { contentDescription = "Bank ${padBankSymbol(bank)}" }
                    .testTag("pad_bank_$bank"),
                contentAlignment = Alignment.Center
            ) {
                PlayStationGlyph(
                    bank = bank,
                    tint = tint,
                    glyphSize = 19.dp,
                    strokeWidthDp = if (isSelected) 2.4.dp else 2.0.dp
                )
            }
        }
    }
}
