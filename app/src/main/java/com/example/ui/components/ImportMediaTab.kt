package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.DragIndicator
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.media.ImportLinkKind
import com.example.media.classifyImportUrl
import com.example.media.extractFirstUrl
import com.example.ui.theme.LocalPadForgeVisuals
import java.io.File

enum class MediaImportDestination(val label: String) {
    TRAY_ONLY("ARRASTAR"),
    PAD_EDITOR("PAD (EDITOR)"),
    SEQUENCE("SEQUENCE"),
    TIMELINE("TIMELINE")
}

@Composable
fun ImportMediaTab(
    selectedPadNumber: Int,
    recentImports: List<File>,
    isBusy: Boolean,
    progress: Float,
    statusMessage: String,
    initialSharedUrl: String = "",
    onConsumeSharedUrl: () -> Unit = {},
    onPickLocalVideo: (MediaImportDestination) -> Unit,
    onImportUrl: (String, MediaImportDestination) -> Unit,
    onLoadExistingFile: (File, MediaImportDestination) -> Unit,
    onStartAudioDrag: (File, Offset) -> Unit = { _, _ -> },
    onAudioDragMove: (Offset) -> Unit = {},
    onAudioDragEnd: () -> Unit = {},
    onAudioDragCancel: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val v = LocalPadForgeVisuals.current
    val haptic = LocalHapticFeedback.current
    var destination by remember { mutableStateOf(MediaImportDestination.TIMELINE) }
    var urlText by remember { mutableStateOf("") }

    LaunchedEffect(initialSharedUrl) {
        if (initialSharedUrl.isNotBlank()) {
            urlText = initialSharedUrl
            onConsumeSharedUrl()
        }
    }

    val linkKind = remember(urlText) { classifyImportUrl(urlText) }
    val extractedPreview = remember(urlText) { extractFirstUrl(urlText) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(v.bgPrimary)
            .verticalScroll(rememberScrollState())
            .padding(10.dp)
            .testTag("import_media_tab"),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(
            text = "IMPORTAR ÁUDIO, VÍDEO & LINKS",
            fontFamily = v.titleFont,
            fontWeight = FontWeight.Black,
            fontSize = 14.sp,
            color = v.textPrimary
        )
        Text(
            text = "Converta vídeos locais ou links do SoundCloud (mobile/app), Bandcamp e YouTube para áudio (MP3/M4A/WAV) e segure + arraste para SAMPLE, SEQUENCE ou TIMELINE.",
            fontFamily = v.bodyFont,
            fontSize = 10.sp,
            color = v.textSecondary
        )

        // Destination toggle
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            MediaImportDestination.entries.forEach { dest ->
                val sel = destination == dest
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(v.cornerRadiusDp))
                        .background(if (sel) v.accentPrimary else v.bgSurface)
                        .border(1.dp, if (sel) v.accentPrimary else v.borderColor, RoundedCornerShape(v.cornerRadiusDp))
                        .clickable { destination = dest }
                        .padding(horizontal = 2.dp)
                        .testTag("import_dest_${dest.name.lowercase()}"),
                    contentAlignment = Alignment.Center
                ) {
                    val text = when (dest) {
                        MediaImportDestination.TRAY_ONLY -> "BANDEJA"
                        MediaImportDestination.PAD_EDITOR -> "PAD %02d".format(selectedPadNumber)
                        MediaImportDestination.SEQUENCE -> "SEQ"
                        MediaImportDestination.TIMELINE -> "TIMELINE"
                    }
                    Text(
                        text = text,
                        fontFamily = v.titleFont,
                        fontWeight = FontWeight.Bold,
                        fontSize = 9.sp,
                        color = if (sel) v.onAccentPrimary else v.textPrimary,
                        maxLines = 1
                    )
                }
            }
        }

        // Local Video -> Audio Card
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(v.cornerRadiusDp))
                .background(v.bgPanel)
                .border(1.dp, v.borderColor, RoundedCornerShape(v.cornerRadiusDp))
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Filled.Movie, contentDescription = null, tint = v.accentPrimary, modifier = Modifier.size(18.dp))
                Text(
                    text = "VÍDEO LOCAL → ÁUDIO WAV",
                    fontFamily = v.titleFont,
                    fontWeight = FontWeight.Bold,
                    fontSize = 11.sp,
                    color = v.textPrimary
                )
            }
            Text(
                text = "Extrai a trilha de áudio de MP4, MOV, MKV ou WebM direto no aparelho.",
                fontFamily = v.bodyFont,
                fontSize = 9.sp,
                color = v.textSecondary
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(v.cornerRadiusDp))
                    .background(v.accentPrimary)
                    .clickable(enabled = !isBusy) { onPickLocalVideo(destination) }
                    .testTag("import_pick_video_btn"),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "ESCOLHER VÍDEO E CONVERTER",
                    fontFamily = v.titleFont,
                    fontWeight = FontWeight.Black,
                    fontSize = 11.sp,
                    color = v.onAccentPrimary
                )
            }
        }

        // Link / URL Import Card (SoundCloud mobile, Bandcamp, YouTube/Shorts, Direct)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(v.cornerRadiusDp))
                .background(v.bgPanel)
                .border(1.dp, v.borderColor, RoundedCornerShape(v.cornerRadiusDp))
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Filled.Link, contentDescription = null, tint = v.accentSecondary, modifier = Modifier.size(18.dp))
                Text(
                    text = "IMPORTAR POR LINK (SC / BC / YT / DIRETO)",
                    fontFamily = v.titleFont,
                    fontWeight = FontWeight.Bold,
                    fontSize = 11.sp,
                    color = v.textPrimary
                )
            }
            OutlinedTextField(
                value = urlText,
                onValueChange = { urlText = it },
                singleLine = false,
                maxLines = 3,
                placeholder = { Text("Cole link ou texto compartilhado (on.soundcloud.com, bandcamp, youtu.be, .mp3/.m4a)", fontSize = 10.sp) },
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = v.accentSecondary,
                    unfocusedBorderColor = v.borderColor,
                    focusedTextColor = v.textPrimary,
                    unfocusedTextColor = v.textPrimary
                ),
                modifier = Modifier.fillMaxWidth().testTag("import_url_field")
            )
            if (urlText.isNotBlank()) {
                val hintColor = if (linkKind != ImportLinkKind.INVALID) v.statusPositive else v.statusWarning
                val hintText = when (linkKind) {
                    ImportLinkKind.INVALID -> "Cole uma URL válida começando com http:// ou https://"
                    ImportLinkKind.SOUNDCLOUD_PAGE -> "Detectado: SOUNDCLOUD (link mobile/web) — tentará extrair MP3"
                    ImportLinkKind.BANDCAMP_PAGE -> "Detectado: BANDCAMP — tentará extrair MP3 público"
                    ImportLinkKind.YOUTUBE_PAGE -> "Detectado: YOUTUBE / SHORTS / MUSIC — tentará extrair M4A"
                    ImportLinkKind.DIRECT_MEDIA -> "Detectado: ${linkKind.label}"
                }
                Text(hintText, fontFamily = v.bodyFont, fontSize = 9.sp, color = hintColor)
                if (extractedPreview != null && extractedPreview != urlText.trim()) {
                    Text(
                        text = "URL extraída: ${extractedPreview.take(72)}",
                        fontFamily = v.bodyFont,
                        fontSize = 8.sp,
                        color = v.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(v.cornerRadiusDp))
                    .background(if (!isBusy && linkKind != ImportLinkKind.INVALID) v.accentSecondary else v.bgSurface)
                    .clickable(enabled = !isBusy && linkKind != ImportLinkKind.INVALID) {
                        onImportUrl(urlText.trim(), destination)
                    }
                    .testTag("import_url_btn"),
                contentAlignment = Alignment.Center
            ) {
                val ctaLabel = when (destination) {
                    MediaImportDestination.TRAY_ONLY -> "EXTRAIR ÁUDIO P/ ARRASTAR"
                    MediaImportDestination.PAD_EDITOR -> "EXTRAIR E ENVIAR P/ PAD"
                    MediaImportDestination.SEQUENCE -> "EXTRAIR E ENVIAR P/ SEQUENCE"
                    MediaImportDestination.TIMELINE -> "EXTRAIR E ENVIAR P/ TIMELINE"
                }
                Text(
                    text = ctaLabel,
                    fontFamily = v.titleFont,
                    fontWeight = FontWeight.Black,
                    fontSize = 10.sp,
                    color = if (!isBusy && linkKind != ImportLinkKind.INVALID) v.onAccentSecondary else v.textSecondary
                )
            }
        }

        if (isBusy || statusMessage.isNotBlank()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(v.cornerRadiusDp))
                    .background(v.bgSurface)
                    .padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (isBusy) {
                    LinearProgressIndicator(
                        progress = { progress.coerceIn(0f, 1f) },
                        color = v.accentPrimary,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                Text(statusMessage, fontFamily = v.bodyFont, fontSize = 10.sp, color = v.textPrimary)
            }
        }

        if (recentImports.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "ÁUDIOS EXTRAÍDOS / RECENTES",
                    fontFamily = v.titleFont,
                    fontWeight = FontWeight.Bold,
                    fontSize = 10.sp,
                    color = v.accentPrimary
                )
                Text(
                    text = "Segure e arraste qualquer áudio para a aba SAMPLE, SEQUENCE ou TIMELINE.",
                    fontFamily = v.bodyFont,
                    fontSize = 9.sp,
                    color = v.textSecondary
                )
            }
            recentImports.forEach { file ->
                var rowOrigin by remember { mutableStateOf(Offset.Zero) }
                var lastDragPos by remember { mutableStateOf(Offset.Zero) }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(v.cornerRadiusDp))
                        .background(v.bgPanel)
                        .border(1.dp, v.borderColor, RoundedCornerShape(v.cornerRadiusDp))
                        .onGloballyPositioned { coords ->
                            rowOrigin = coords.positionInRoot()
                        }
                        .pointerInput(file.absolutePath) {
                            detectDragGesturesAfterLongPress(
                                onDragStart = { localOffset ->
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    val root = rowOrigin + localOffset
                                    lastDragPos = root
                                    onStartAudioDrag(file, root)
                                },
                                onDrag = { change, _ ->
                                    change.consume()
                                    val root = rowOrigin + change.position
                                    lastDragPos = root
                                    onAudioDragMove(root)
                                },
                                onDragEnd = {
                                    onAudioDragMove(lastDragPos)
                                    onAudioDragEnd()
                                },
                                onDragCancel = {
                                    onAudioDragCancel()
                                }
                            )
                        }
                        .padding(horizontal = 8.dp, vertical = 6.dp)
                        .testTag("imported_audio_item_${file.name}"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        Icons.Filled.DragIndicator,
                        contentDescription = "Segure e arraste",
                        tint = v.accentPrimary,
                        modifier = Modifier.size(18.dp)
                    )
                    Icon(
                        Icons.Filled.AudioFile,
                        contentDescription = null,
                        tint = v.accentSecondary,
                        modifier = Modifier.size(16.dp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = file.name,
                            fontFamily = v.bodyFont,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = v.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${file.extension.uppercase()} • segure p/ arrastar",
                            fontFamily = v.bodyFont,
                            fontSize = 8.sp,
                            color = v.textSecondary,
                            maxLines = 1
                        )
                    }
                    Box(
                        modifier = Modifier
                            .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(v.accentPrimary)
                            .clickable { onLoadExistingFile(file, MediaImportDestination.PAD_EDITOR) }
                            .padding(horizontal = 6.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("PAD", fontSize = 9.sp, fontWeight = FontWeight.Bold, color = v.onAccentPrimary)
                    }
                    Box(
                        modifier = Modifier
                            .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(v.bgSurface)
                            .border(1.dp, v.accentPrimary, RoundedCornerShape(4.dp))
                            .clickable { onLoadExistingFile(file, MediaImportDestination.SEQUENCE) }
                            .padding(horizontal = 6.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("SEQ", fontSize = 9.sp, fontWeight = FontWeight.Bold, color = v.accentPrimary)
                    }
                    Box(
                        modifier = Modifier
                            .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(v.accentSecondary)
                            .clickable { onLoadExistingFile(file, MediaImportDestination.TIMELINE) }
                            .padding(horizontal = 6.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("TL", fontSize = 9.sp, fontWeight = FontWeight.Bold, color = v.onAccentSecondary)
                    }
                }
            }
        }
    }
}
