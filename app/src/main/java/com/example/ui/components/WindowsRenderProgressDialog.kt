package com.example.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.ui.theme.LocalPadForgeVisuals
import kotlin.math.roundToInt

/**
 * Classic Windows Explorer-inspired file transfer / audio render progress popup,
 * fully styled using the active app theme palette (`LocalPadForgeVisuals.current`).
 */
@Composable
fun WindowsRenderProgressDialog(
    fileName: String,
    formatLabel: String,
    stageLabel: String,
    progress: Float,
    elapsedSeconds: Int,
    onCancel: () -> Unit
) {
    val v = LocalPadForgeVisuals.current
    val clampedProgress = progress.coerceIn(0f, 1f)
    val percent = (clampedProgress * 100f).roundToInt()

    val infiniteTransition = rememberInfiniteTransition(label = "win_render_anim")
    val sheenOffset by infiniteTransition.animateFloat(
        initialValue = -0.35f,
        targetValue = 1.35f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1500, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "win_bar_sheen"
    )
    val flyT by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "win_flying_file"
    )

    val etaSeconds = if (clampedProgress > 0.04f && clampedProgress < 0.999f && elapsedSeconds > 0) {
        ((elapsedSeconds / clampedProgress) * (1f - clampedProgress)).roundToInt().coerceAtLeast(1)
    } else {
        -1
    }

    Dialog(
        onDismissRequest = {},
        properties = DialogProperties(
            dismissOnBackPress = false,
            dismissOnClickOutside = false,
            usePlatformDefaultWidth = false
        )
    ) {
        val outerShape = RoundedCornerShape(v.cornerRadiusDp.coerceAtMost(10.dp))
        Column(
            modifier = Modifier
                .fillMaxWidth(0.90f)
                .widthIn(max = 420.dp)
                .clip(outerShape)
                .background(v.bgPrimary)
                .border(1.5.dp, v.accentPrimary.copy(alpha = 0.85f), outerShape)
                .testTag("windows_render_progress_dialog")
        ) {
            // Classic Window Title Bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.horizontalGradient(
                            colors = listOf(v.accentPrimary.copy(alpha = 0.34f), v.bgSurface)
                        )
                    )
                    .border(width = 0.5.dp, color = v.borderColor, shape = outerShape)
                    .padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Filled.AudioFile,
                        contentDescription = null,
                        tint = v.accentPrimary,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "$percent% concluído — Renderizando $formatLabel",
                        color = v.textPrimary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        fontFamily = v.titleFont
                    )
                }
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .clickable { onCancel() }
                        .testTag("windows_render_close_btn"),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = "Cancelar renderização",
                        tint = v.textSecondary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            // Body
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Classic Windows file-transfer banner: Audio Engine -> Exports Folder
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(v.bgPanelDeep)
                        .border(1.dp, v.borderColor, RoundedCornerShape(6.dp))
                        .padding(horizontal = 14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(v.accentPrimary.copy(alpha = 0.22f))
                            .border(1.dp, v.accentPrimary.copy(alpha = 0.6f), RoundedCornerShape(6.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Filled.AudioFile, contentDescription = null, tint = v.accentPrimary, modifier = Modifier.size(20.dp))
                    }

                    // Flying note/file packet animation
                    Canvas(
                        modifier = Modifier
                            .weight(1f)
                            .height(34.dp)
                            .padding(horizontal = 8.dp)
                    ) {
                        val cy = size.height * 0.5f
                        // Subtle dotted transfer rail
                        val dashCount = 10
                        for (i in 0 until dashCount) {
                            val x = (i + 0.5f) * (size.width / dashCount)
                            drawCircle(
                                color = v.textSecondary.copy(alpha = 0.35f),
                                radius = 1.6.dp.toPx(),
                                center = Offset(x, cy)
                            )
                        }
                        // Two arched flying packets
                        for (k in 0..1) {
                            val t = (flyT + k * 0.5f) % 1f
                            val px = t * (size.width - 14.dp.toPx()) + 7.dp.toPx()
                            val arcY = cy - kotlin.math.sin(t * Math.PI).toFloat() * 10.dp.toPx()
                            val packetColor = if (k == 0) v.accentPrimary else v.accentSecondary
                            val path = Path().apply {
                                moveTo(px - 6.dp.toPx(), arcY - 4.dp.toPx())
                                lineTo(px + 3.dp.toPx(), arcY - 4.dp.toPx())
                                lineTo(px + 6.dp.toPx(), arcY - 1.dp.toPx())
                                lineTo(px + 6.dp.toPx(), arcY + 5.dp.toPx())
                                lineTo(px - 6.dp.toPx(), arcY + 5.dp.toPx())
                                close()
                            }
                            drawPath(path, color = packetColor.copy(alpha = 0.9f))
                            drawPath(path, color = v.textPrimary.copy(alpha = 0.4f), style = Stroke(width = 0.8.dp.toPx()))
                        }
                    }

                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(v.accentSecondary.copy(alpha = 0.22f))
                            .border(1.dp, v.accentSecondary.copy(alpha = 0.6f), RoundedCornerShape(6.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Filled.FolderOpen, contentDescription = null, tint = v.accentSecondary, modifier = Modifier.size(20.dp))
                    }
                }

                // File & stage info
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = stageLabel,
                        color = v.textPrimary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "Destino: Exports/$fileName",
                        color = v.textSecondary,
                        fontSize = 10.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                // Classic Glossy Windows Explorer Segmented Progress Bar
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(22.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(v.bgPanelDeep)
                        .border(1.dp, v.borderColor, RoundedCornerShape(4.dp))
                ) {
                    val fillW = (size.width * clampedProgress).coerceAtLeast(if (clampedProgress > 0f) 6.dp.toPx() else 0f)
                    if (fillW > 0f) {
                        // Top glossy highlight + rich theme accent fill
                        drawRoundRect(
                            brush = Brush.verticalGradient(
                                colors = listOf(
                                    v.accentPrimary.copy(alpha = 0.92f),
                                    v.accentPrimary,
                                    v.accentPrimary.copy(alpha = 0.72f)
                                )
                            ),
                            topLeft = Offset.Zero,
                            size = Size(fillW, size.height),
                            cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx())
                        )
                        // Upper glass band
                        drawRect(
                            color = Color.White.copy(alpha = 0.22f),
                            topLeft = Offset.Zero,
                            size = Size(fillW, size.height * 0.42f)
                        )
                        // Classic subtle vertical block dividers
                        val segW = 10.dp.toPx()
                        var sx = segW
                        while (sx < fillW) {
                            drawLine(
                                color = v.bgPanelDeep.copy(alpha = 0.28f),
                                start = Offset(sx, 0f),
                                end = Offset(sx, size.height),
                                strokeWidth = 1.dp.toPx()
                            )
                            sx += segW
                        }
                        // Sweeping glossy sheen
                        val sheenX = size.width * sheenOffset
                        val sheenW = size.width * 0.26f
                        drawRect(
                            brush = Brush.horizontalGradient(
                                colors = listOf(Color.Transparent, Color.White.copy(alpha = 0.35f), Color.Transparent),
                                startX = sheenX,
                                endX = sheenX + sheenW
                            ),
                            topLeft = Offset(0f, 0f),
                            size = Size(fillW, size.height)
                        )
                    }
                }

                // Bottom row: ETA + Elapsed + Cancel button
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column {
                        Text(
                            text = if (etaSeconds > 0) "Tempo restante: ~${etaSeconds}s" else "Calculando tempo restante...",
                            color = v.textSecondary,
                            fontSize = 10.sp
                        )
                        Text(
                            text = "Decorrido: ${elapsedSeconds}s • $percent%",
                            color = v.textSecondary.copy(alpha = 0.80f),
                            fontSize = 9.sp
                        )
                    }
                    Box(
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .widthIn(min = 96.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(v.bgSurface)
                            .border(1.dp, v.borderColor, RoundedCornerShape(6.dp))
                            .clickable { onCancel() }
                            .padding(horizontal = 16.dp)
                            .testTag("windows_render_cancel_btn"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "Cancelar",
                            color = v.textPrimary,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}
