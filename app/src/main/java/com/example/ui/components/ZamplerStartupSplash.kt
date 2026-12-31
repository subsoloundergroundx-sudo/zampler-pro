package com.example.ui.components

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.R
import com.example.ui.theme.LocalPadForgeVisuals

private val SplashEaseInOut = CubicBezierEasing(0.42f, 0f, 0.58f, 1f)
private val SplashFadeOutEasing = CubicBezierEasing(0.16f, 1f, 0.3f, 1f)

/**
 * FL Studio-style dead-center floating ZamPLER splash and project-restore overlay.
 *
 * Uses the true-alpha transparent cutout drawable (R.drawable.img_zampler_splash) loaded
 * asynchronously via Coil 2 AsyncImage, animating only GPU layer transforms (translationY,
 * rotationZ, alpha) to keep startup smooth. Once [visible] becomes false, touch interception
 * is removed immediately so interactions pass straight through during the 320ms fade-out.
 */
@Composable
fun ZamplerStartupSplashOverlay(
    visible: Boolean,
    progress: Float? = null,
    statusText: String = "",
    modifier: Modifier = Modifier
) {
    val splashAlpha by animateFloatAsState(
        targetValue = if (visible) 1f else 0f,
        animationSpec = tween(
            durationMillis = 320,
            easing = SplashFadeOutEasing
        ),
        label = "zampler_splash_alpha"
    )

    // Detach entirely once hidden so the infinite float animation stops consuming CPU/GPU.
    if (!visible && splashAlpha <= 0.005f) return

    val visuals = LocalPadForgeVisuals.current
    val density = LocalDensity.current
    val floatAmplitudePx = remember(density) { with(density) { 6.dp.toPx() } }
    val interactionSource = remember { MutableInteractionSource() }

    val infiniteTransition = rememberInfiniteTransition(label = "zampler_splash_float")
    val floatYPx by infiniteTransition.animateFloat(
        initialValue = -floatAmplitudePx,
        targetValue = floatAmplitudePx,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1800, easing = SplashEaseInOut),
            repeatMode = RepeatMode.Reverse
        ),
        label = "zampler_float_y"
    )
    val microRotationDeg by infiniteTransition.animateFloat(
        initialValue = -0.75f,
        targetValue = 0.75f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1800, easing = SplashEaseInOut),
            repeatMode = RepeatMode.Reverse
        ),
        label = "zampler_micro_rot"
    )

    val previewPainter = if (LocalInspectionMode.current) {
        painterResource(R.drawable.img_zampler_splash)
    } else {
        null
    }

    val touchBlockerModifier = if (visible) {
        Modifier.clickable(
            interactionSource = interactionSource,
            indication = null,
            onClick = {}
        )
    } else {
        Modifier
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .graphicsLayer { alpha = splashAlpha }
            .background(visuals.bgPrimary.copy(alpha = 0.90f))
            .then(touchBlockerModifier)
            .testTag("zampler_startup_splash_overlay"),
        contentAlignment = Alignment.Center
    ) {
        val artSize = minOf(maxWidth * 0.72f, maxHeight * 0.52f, 310.dp).coerceAtLeast(120.dp)

        // Artwork stays mathematically dead-center (x: 50%, y: 50%) on every launch and DPI.
        AsyncImage(
            model = R.drawable.img_zampler_splash,
            contentDescription = stringResource(R.string.splash_zampler_content_description),
            placeholder = previewPainter,
            error = previewPainter,
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .size(artSize)
                .graphicsLayer {
                    translationY = floatYPx
                    rotationZ = microRotationDeg
                }
                .testTag("zampler_startup_splash_image")
        )

        if (progress != null && statusText.isNotBlank()) {
            val hudOffsetY = minOf((artSize / 2) + 40.dp, (maxHeight / 2) - 48.dp)
            Column(
                modifier = Modifier
                    .align(Alignment.Center)
                    .offset(y = hudOffsetY)
                    .padding(horizontal = 32.dp)
                    .widthIn(max = 260.dp)
                    .fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = stringResource(R.string.splash_restoring_project),
                    fontFamily = visuals.titleFont,
                    fontWeight = FontWeight.Bold,
                    fontSize = 11.sp,
                    color = visuals.statusPositive,
                    textAlign = TextAlign.Center
                )
                LinearProgressIndicator(
                    progress = { progress.coerceIn(0f, 1f) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(RoundedCornerShape(3.dp)),
                    color = visuals.statusPositive,
                    trackColor = visuals.bgSurface
                )
                Text(
                    text = statusText,
                    fontFamily = visuals.bodyFont,
                    fontSize = 10.sp,
                    color = visuals.textSecondary,
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}
