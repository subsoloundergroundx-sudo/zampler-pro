package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import com.example.ui.theme.LocalPadForgeVisuals
import kotlin.math.roundToInt

/**
 * Tracks the screen/window position of the last tapped trigger so every pop-up
 * opens as a compact floating mini-window anchored right next to where it was invoked.
 */
object PopupAnchorRegistry {
    private val keyBounds = HashMap<String, IntRect>()

    var activeAnchor: IntRect? by mutableStateOf(null)
        private set

    fun recordTap(xWindowPx: Float, yWindowPx: Float) {
        val x = xWindowPx.roundToInt()
        val y = yWindowPx.roundToInt()
        activeAnchor = IntRect(x - 12, y - 12, x + 12, y + 12)
    }

    fun registerBounds(key: String, bounds: IntRect) {
        keyBounds[key] = bounds
    }

    fun activateKey(key: String) {
        keyBounds[key]?.let { activeAnchor = it }
    }

    fun clearKey(key: String) {
        keyBounds.remove(key)
    }

    fun resetForTest() {
        keyBounds.clear()
        activeAnchor = null
    }
}

/**
 * Records this composable's bounds in window coordinates so pop-ups opened from it
 * know exactly where to anchor.
 */
fun Modifier.registerPopupAnchor(key: String): Modifier = this.onGloballyPositioned { coords ->
    if (coords.isAttached) {
        val r = coords.boundsInWindow()
        PopupAnchorRegistry.registerBounds(
            key,
            IntRect(r.left.roundToInt(), r.top.roundToInt(), r.right.roundToInt(), r.bottom.roundToInt())
        )
    }
}

/**
 * Pure placement helper: positions a floating mini pop-up immediately beside [anchor]
 * (prefers right edge, then left edge, then below/above) and clamps safely within [windowSize].
 */
fun computeAnchoredPopupOffset(
    anchor: IntRect?,
    popupSize: IntSize,
    windowSize: IntSize,
    gapPx: Int = 8,
    marginPx: Int = 8
): IntOffset {
    val maxX = (windowSize.width - popupSize.width - marginPx).coerceAtLeast(marginPx)
    val maxY = (windowSize.height - popupSize.height - marginPx).coerceAtLeast(marginPx)
    if (anchor == null) {
        val cx = ((windowSize.width - popupSize.width) / 2).coerceIn(marginPx, maxX)
        val cy = ((windowSize.height - popupSize.height) / 3).coerceIn(marginPx, maxY)
        return IntOffset(cx, cy)
    }

    val roomRight = windowSize.width - anchor.right - marginPx
    val roomLeft = anchor.left - marginPx

    val x = when {
        roomRight >= popupSize.width + gapPx -> anchor.right + gapPx
        roomLeft >= popupSize.width + gapPx -> anchor.left - popupSize.width - gapPx
        else -> (anchor.center.x - popupSize.width / 2).coerceIn(marginPx, maxX)
    }

    val roomBelow = windowSize.height - anchor.bottom - marginPx
    val y = when {
        anchor.top + popupSize.height <= windowSize.height - marginPx -> anchor.top.coerceIn(marginPx, maxY)
        roomBelow >= popupSize.height + gapPx -> anchor.bottom + gapPx
        else -> (anchor.bottom - popupSize.height).coerceIn(marginPx, maxY)
    }

    return IntOffset(x.coerceIn(marginPx, maxX), y.coerceIn(marginPx, maxY))
}

@Composable
fun GlassPopupSurface(
    modifier: Modifier = Modifier,
    accentColor: Color = LocalPadForgeVisuals.current.accentPrimary,
    content: @Composable ColumnScope.() -> Unit
) {
    val visuals = LocalPadForgeVisuals.current
    val shape = RoundedCornerShape(visuals.cornerRadiusDp.coerceAtLeast(4.dp))
    Surface(
        modifier = modifier,
        shape = shape,
        color = visuals.bgPopup,
        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.65f)),
        tonalElevation = 0.dp,
        shadowElevation = 0.dp
    ) {
        Column(
            modifier = Modifier.padding(6.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
            content = content
        )
    }
}

/**
 * Compact, minimized, non-blocking floating pop-up anchored right beside the tapped element.
 * Supports collapsing to a tiny pill header (`–` / `▾`), dragging, and tapping outside to dismiss.
 */
@Composable
fun AnchoredMiniPopup(
    title: String,
    subtitle: String? = null,
    accentColor: Color = LocalPadForgeVisuals.current.accentPrimary,
    testTag: String,
    anchorRect: IntRect? = PopupAnchorRegistry.activeAnchor,
    minWidthDp: Int = 184,
    maxWidthDp: Int = 236,
    initialMinimized: Boolean = false,
    onDismiss: () -> Unit,
    content: @Composable ColumnScope.() -> Unit
) {
    val visuals = LocalPadForgeVisuals.current
    val density = LocalDensity.current
    val gapPx = with(density) { 6.dp.roundToPx() }
    val marginPx = with(density) { 8.dp.roundToPx() }
    var isMinimized by remember(testTag, initialMinimized) { mutableStateOf(initialMinimized) }
    var dragOffsetXPx by remember(testTag) { mutableIntStateOf(0) }
    var dragOffsetYPx by remember(testTag) { mutableIntStateOf(0) }

    val capturedAnchor = remember(testTag, anchorRect) { anchorRect ?: PopupAnchorRegistry.activeAnchor }

    val positionProvider = remember(capturedAnchor, dragOffsetXPx, dragOffsetYPx, gapPx, marginPx) {
        object : PopupPositionProvider {
            override fun calculatePosition(
                anchorBounds: IntRect,
                windowSize: IntSize,
                layoutDirection: LayoutDirection,
                popupContentSize: IntSize
            ): IntOffset {
                val base = computeAnchoredPopupOffset(
                    anchor = capturedAnchor,
                    popupSize = popupContentSize,
                    windowSize = windowSize,
                    gapPx = gapPx,
                    marginPx = marginPx
                )
                val maxX = (windowSize.width - popupContentSize.width - marginPx).coerceAtLeast(marginPx)
                val maxY = (windowSize.height - popupContentSize.height - marginPx).coerceAtLeast(marginPx)
                return IntOffset(
                    (base.x + dragOffsetXPx).coerceIn(marginPx, maxX),
                    (base.y + dragOffsetYPx).coerceIn(marginPx, maxY)
                )
            }
        }
    }

    Popup(
        popupPositionProvider = positionProvider,
        onDismissRequest = onDismiss,
        properties = PopupProperties(
            focusable = true,
            dismissOnBackPress = true,
            dismissOnClickOutside = true,
            clippingEnabled = true
        )
    ) {
        GlassPopupSurface(
            modifier = Modifier
                .widthIn(min = minWidthDp.dp, max = maxWidthDp.dp)
                .testTag(testTag),
            accentColor = accentColor
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .pointerInput(Unit) {
                        var rawX = dragOffsetXPx.toFloat()
                        var rawY = dragOffsetYPx.toFloat()
                        detectDragGestures { change, dragAmount ->
                            change.consume()
                            rawX += dragAmount.x
                            rawY += dragAmount.y
                            val nextX = (rawX / 2f).roundToInt() * 2
                            val nextY = (rawY / 2f).roundToInt() * 2
                            if (nextX != dragOffsetXPx) dragOffsetXPx = nextX
                            if (nextY != dragOffsetYPx) dragOffsetYPx = nextY
                        }
                    }
                    .padding(horizontal = 4.dp, vertical = 1.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(1.dp)
                ) {
                    Text(
                        text = title,
                        fontFamily = visuals.titleFont,
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.sp,
                        color = accentColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (!isMinimized && !subtitle.isNullOrBlank()) {
                        Text(
                            text = subtitle,
                            fontFamily = visuals.bodyFont,
                            fontSize = 8.sp,
                            color = visuals.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .size(28.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .clickable { isMinimized = !isMinimized }
                            .testTag("${testTag}_minimize_btn"),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (isMinimized) Icons.Filled.KeyboardArrowDown else Icons.Filled.KeyboardArrowUp,
                            contentDescription = if (isMinimized) "Expand popup" else "Minimize popup",
                            tint = visuals.textPrimary,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                    Box(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .size(28.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .clickable(onClick = onDismiss)
                            .testTag("${testTag}_close_btn"),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = "Close popup",
                            tint = visuals.textPrimary,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }
            }
            if (!isMinimized) {
                content()
            }
        }
    }
}

@Composable
fun DarkGlassPopupDialog(
    title: String,
    subtitle: String? = null,
    accentColor: Color = LocalPadForgeVisuals.current.accentPrimary,
    testTag: String,
    onDismiss: () -> Unit,
    content: @Composable ColumnScope.() -> Unit
) {
    AnchoredMiniPopup(
        title = title,
        subtitle = subtitle,
        accentColor = accentColor,
        testTag = testTag,
        minWidthDp = 188,
        maxWidthDp = 236,
        onDismiss = onDismiss,
        content = content
    )
}

@Composable
fun DarkGlassActionRow(
    label: String,
    icon: ImageVector,
    tint: Color,
    testTag: String,
    onClick: () -> Unit
) {
    val visuals = LocalPadForgeVisuals.current
    val rowShape = RoundedCornerShape(visuals.cornerRadiusDp.coerceAtLeast(3.dp))
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .sizeIn(minHeight = 48.dp)
            .clip(rowShape)
            .background(visuals.bgPanelElevated)
            .border(1.dp, visuals.borderColor, rowShape)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Icon(imageVector = icon, contentDescription = label, tint = tint, modifier = Modifier.size(16.dp))
        Text(
            text = label,
            fontFamily = visuals.bodyFont,
            fontWeight = FontWeight.SemiBold,
            fontSize = 11.sp,
            color = visuals.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
