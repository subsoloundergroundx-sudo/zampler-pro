package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.NativeEngine
import com.example.project.AutomationTargetType
import com.example.ui.theme.LocalPadForgeVisuals
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun ParamSlider(
    paramId: Int,
    label: String,
    valueRange: ClosedFloatingPointRange<Float>,
    initial: Float,
    defaultValue: Float = initial,
    displayFormatter: (Float) -> String = { "%.0f%%".format(it * 100f) },
    accentColor: Color = LocalPadForgeVisuals.current.accentPrimary,
    steps: Int = 0,
    modifier: Modifier = Modifier,
    automationSpec: AutomationTargetSpec? = null,
    onValueChangeFinished: ((Float) -> Unit)? = null,
    onCustomChange: ((Float) -> Unit)? = null
) {
    val visuals = LocalPadForgeVisuals.current
    var localValue by remember(initial) { mutableFloatStateOf(initial.coerceIn(valueRange.start, valueRange.endInclusive)) }
    val autoCreator = LocalAutomationCreator.current
    val autoRecorder = LocalAutomationRecorder.current
    val xyzLauncher = LocalXyzPadLauncher.current
    val liveAuto = LocalLiveAutomationValues.current
    var showContextMenu by remember { mutableStateOf(false) }

    val resolvedSpec = automationSpec ?: if (paramId >= 0) {
        AutomationTargetSpec(
            label = label,
            targetType = AutomationTargetType.GLOBAL_PARAM,
            targetId = paramId,
            minValue = valueRange.start,
            maxValue = valueRange.endInclusive,
            currentValue = localValue
        )
    } else null
    val displayValue = resolvedSpec?.let { liveAuto[it.key()] }?.coerceIn(valueRange.start, valueRange.endInclusive) ?: localValue

    Box(modifier = modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("param_slider_$paramId")
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .pointerInput(defaultValue, paramId, resolvedSpec) {
                        detectTapGestures(
                            onDoubleTap = {
                                localValue = defaultValue
                                if (paramId >= 0) {
                                    NativeEngine.setParam(paramId, defaultValue)
                                }
                                onCustomChange?.invoke(defaultValue)
                                onValueChangeFinished?.invoke(defaultValue)
                            },
                            onLongPress = {
                                if (resolvedSpec != null && autoCreator != null) {
                                    showContextMenu = true
                                }
                            }
                        )
                    },
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = label,
                    fontFamily = visuals.bodyFont,
                    fontSize = 8.sp,
                    color = visuals.textSecondary,
                    letterSpacing = 0.5.sp
                )
                Text(
                    text = displayFormatter(displayValue),
                    fontFamily = visuals.bodyFont,
                    fontWeight = FontWeight.Bold,
                    fontSize = 8.sp,
                    color = accentColor
                )
            }

            Slider(
                value = displayValue,
                onValueChange = { newVal ->
                    localValue = newVal
                    if (paramId >= 0) {
                        NativeEngine.setParam(paramId, newVal)
                    }
                    onCustomChange?.invoke(newVal)
                    if (resolvedSpec != null && autoRecorder != null) {
                        autoRecorder(resolvedSpec.copy(currentValue = newVal))
                    }
                },
                onValueChangeFinished = {
                    onValueChangeFinished?.invoke(localValue)
                },
                valueRange = valueRange,
                steps = steps,
                colors = SliderDefaults.colors(
                    thumbColor = accentColor,
                    activeTrackColor = accentColor,
                    inactiveTrackColor = visuals.borderColor
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize()
                    .height(36.dp)
            )
        }

        DropdownMenu(
            expanded = showContextMenu,
            onDismissRequest = { showContextMenu = false },
            containerColor = visuals.bgPopup
        ) {
            if (resolvedSpec != null && autoCreator != null) {
                DropdownMenuItem(
                    text = {
                        Text(
                            "CRIAR AUTO CLIPE: $label",
                            fontFamily = visuals.bodyFont,
                            fontWeight = FontWeight.Bold,
                            fontSize = 11.sp,
                            color = accentColor
                        )
                    },
                    onClick = {
                        showContextMenu = false
                        autoCreator(resolvedSpec.copy(currentValue = localValue))
                    }
                )
            }
            if (resolvedSpec != null && xyzLauncher != null) {
                DropdownMenuItem(
                    text = {
                        Text(
                            "XYZ DYNAMIC PAD: $label",
                            fontFamily = visuals.bodyFont,
                            fontWeight = FontWeight.Bold,
                            fontSize = 11.sp,
                            color = visuals.accentSecondary
                        )
                    },
                    onClick = {
                        showContextMenu = false
                        xyzLauncher(resolvedSpec.copy(currentValue = localValue))
                    }
                )
            }
            DropdownMenuItem(
                text = {
                    Text(
                        "RESETAR PADRAO",
                        fontFamily = visuals.bodyFont,
                        fontSize = 11.sp,
                        color = visuals.textPrimary
                    )
                },
                onClick = {
                    showContextMenu = false
                    localValue = defaultValue
                    if (paramId >= 0) NativeEngine.setParam(paramId, defaultValue)
                    onCustomChange?.invoke(defaultValue)
                    onValueChangeFinished?.invoke(defaultValue)
                }
            )
        }
    }
}

@Composable
fun ParamKnob(
    paramId: Int,
    label: String,
    valueRange: ClosedFloatingPointRange<Float>,
    initial: Float,
    defaultValue: Float = initial,
    displayFormatter: (Float) -> String = { "%.0f%%".format(it * 100f) },
    accentColor: Color = LocalPadForgeVisuals.current.accentSecondary,
    sizeDp: Dp = 54.dp,
    modifier: Modifier = Modifier,
    automationSpec: AutomationTargetSpec? = null,
    onValueChangeFinished: ((Float) -> Unit)? = null,
    onCustomChange: ((Float) -> Unit)? = null
) {
    val visuals = LocalPadForgeVisuals.current
    var localValue by remember(initial) { mutableFloatStateOf(initial.coerceIn(valueRange.start, valueRange.endInclusive)) }
    val dragValueHolder = remember { floatArrayOf(localValue) }
    SideEffect {
        dragValueHolder[0] = localValue
    }
    val density = LocalDensity.current
    val autoCreator = LocalAutomationCreator.current
    val autoRecorder = LocalAutomationRecorder.current
    val xyzLauncher = LocalXyzPadLauncher.current
    val liveAuto = LocalLiveAutomationValues.current
    var showContextMenu by remember { mutableStateOf(false) }

    val resolvedSpec = automationSpec ?: if (paramId >= 0) {
        AutomationTargetSpec(
            label = label,
            targetType = AutomationTargetType.GLOBAL_PARAM,
            targetId = paramId,
            minValue = valueRange.start,
            maxValue = valueRange.endInclusive,
            currentValue = localValue
        )
    } else null

    val displayValue = resolvedSpec?.let { liveAuto[it.key()] }?.coerceIn(valueRange.start, valueRange.endInclusive) ?: localValue
    val rangeSpan = (valueRange.endInclusive - valueRange.start).coerceAtLeast(0.0001f)
    val normalized = ((displayValue - valueRange.start) / rangeSpan).coerceIn(0.0f, 1.0f)

    Box(modifier = modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp)) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                .testTag("param_knob_$paramId")
        ) {
            Text(
                text = label,
                fontFamily = visuals.bodyFont,
                fontSize = 7.sp,
                color = visuals.textSecondary,
                maxLines = 1
            )

            Spacer(modifier = Modifier.height(2.dp))

            Box(
                modifier = Modifier
                    .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                    .pointerInput(paramId, defaultValue, valueRange) {
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            var isDrag = false
                            val startTime = down.uptimeMillis
                            var currentVal = dragValueHolder[0]

                            while (true) {
                                val event = awaitPointerEvent()
                                val change = event.changes.firstOrNull { it.id == down.id } ?: break

                                if (change.pressed) {
                                    val positionChange = change.positionChange()
                                    if (positionChange.y != 0f || positionChange.x != 0f) {
                                        isDrag = true
                                        change.consume()

                                        val deltaPixels = -positionChange.y + (positionChange.x * 0.35f)
                                        val deltaDp = deltaPixels / density.density
                                        val deltaVal = (deltaDp / 160f) * rangeSpan
                                        val clamped = (currentVal + deltaVal).coerceIn(valueRange.start, valueRange.endInclusive)

                                        if (clamped != currentVal) {
                                            currentVal = clamped
                                            dragValueHolder[0] = clamped
                                            localValue = clamped
                                            if (paramId >= 0) {
                                                NativeEngine.setParam(paramId, clamped)
                                            }
                                            onCustomChange?.invoke(clamped)
                                            if (resolvedSpec != null && autoRecorder != null) {
                                                autoRecorder(resolvedSpec.copy(currentValue = clamped))
                                            }
                                        }
                                    }
                                } else {
                                    val duration = change.uptimeMillis - startTime
                                    if (!isDrag && duration < 300L) {
                                        // Double tap / long press handled cleanly
                                    }
                                    onValueChangeFinished?.invoke(currentVal)
                                    break
                                }
                            }
                        }
                    }
                    .pointerInput(defaultValue, paramId, resolvedSpec) {
                        detectTapGestures(
                            onDoubleTap = {
                                dragValueHolder[0] = defaultValue
                                localValue = defaultValue
                                if (paramId >= 0) {
                                    NativeEngine.setParam(paramId, defaultValue)
                                }
                                onCustomChange?.invoke(defaultValue)
                                onValueChangeFinished?.invoke(defaultValue)
                            },
                            onLongPress = {
                                if (resolvedSpec != null && autoCreator != null) {
                                    showContextMenu = true
                                }
                            }
                        )
                    },
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(sizeDp)
                        .clip(CircleShape)
                        .background(visuals.bgPrimary)
                        .border(1.dp, visuals.borderColor, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Canvas(modifier = Modifier.size(sizeDp)) {
                        val center = Offset(size.width / 2f, size.height / 2f)
                        val strokeWidth = 3.dp.toPx()
                        val radius = (size.minDimension - strokeWidth * 2.5f) / 2f

                        val startAngle = 135f
                        val sweepAngleTotal = 270f
                        val activeSweep = normalized * sweepAngleTotal

                        drawArc(
                            color = visuals.borderColor,
                            startAngle = startAngle,
                            sweepAngle = sweepAngleTotal,
                            useCenter = false,
                            topLeft = Offset(center.x - radius, center.y - radius),
                            size = Size(radius * 2f, radius * 2f),
                            style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
                        )

                        if (activeSweep > 0.5f) {
                            drawArc(
                                color = accentColor,
                                startAngle = startAngle,
                                sweepAngle = activeSweep,
                                useCenter = false,
                                topLeft = Offset(center.x - radius, center.y - radius),
                                size = Size(radius * 2f, radius * 2f),
                                style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
                            )
                        }

                        val innerRadius = radius * 0.72f
                        drawCircle(
                            color = visuals.bgSurface,
                            radius = innerRadius,
                            center = center
                        )
                        drawCircle(
                            color = visuals.borderColor,
                            radius = innerRadius,
                            center = center,
                            style = Stroke(width = 1.dp.toPx())
                        )

                        val currentAngleRad = Math.toRadians((startAngle + activeSweep).toDouble())
                        val pointerStartX = center.x + (innerRadius * 0.25f * cos(currentAngleRad)).toFloat()
                        val pointerStartY = center.y + (innerRadius * 0.25f * sin(currentAngleRad)).toFloat()
                        val pointerEndX = center.x + (innerRadius * 0.85f * cos(currentAngleRad)).toFloat()
                        val pointerEndY = center.y + (innerRadius * 0.85f * sin(currentAngleRad)).toFloat()

                        drawLine(
                            color = accentColor,
                            start = Offset(pointerStartX, pointerStartY),
                            end = Offset(pointerEndX, pointerEndY),
                            strokeWidth = 2.dp.toPx(),
                            cap = StrokeCap.Round
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(2.dp))

            Text(
                text = displayFormatter(displayValue),
                fontFamily = visuals.bodyFont,
                fontWeight = FontWeight.Bold,
                fontSize = 8.sp,
                color = accentColor
            )
        }

        DropdownMenu(
            expanded = showContextMenu,
            onDismissRequest = { showContextMenu = false },
            containerColor = visuals.bgPopup
        ) {
            if (resolvedSpec != null && autoCreator != null) {
                DropdownMenuItem(
                    text = {
                        Text(
                            "CRIAR AUTO CLIPE: $label",
                            fontFamily = visuals.bodyFont,
                            fontWeight = FontWeight.Bold,
                            fontSize = 11.sp,
                            color = accentColor
                        )
                    },
                    onClick = {
                        showContextMenu = false
                        autoCreator(resolvedSpec.copy(currentValue = dragValueHolder[0]))
                    }
                )
            }
            if (resolvedSpec != null && xyzLauncher != null) {
                DropdownMenuItem(
                    text = {
                        Text(
                            "XYZ DYNAMIC PAD: $label",
                            fontFamily = visuals.bodyFont,
                            fontWeight = FontWeight.Bold,
                            fontSize = 11.sp,
                            color = visuals.accentSecondary
                        )
                    },
                    onClick = {
                        showContextMenu = false
                        xyzLauncher(resolvedSpec.copy(currentValue = dragValueHolder[0]))
                    }
                )
            }
            DropdownMenuItem(
                text = {
                    Text(
                        "RESETAR PADRAO",
                        fontFamily = visuals.bodyFont,
                        fontSize = 11.sp,
                        color = visuals.textPrimary
                    )
                },
                onClick = {
                    showContextMenu = false
                    dragValueHolder[0] = defaultValue
                    localValue = defaultValue
                    if (paramId >= 0) NativeEngine.setParam(paramId, defaultValue)
                    onCustomChange?.invoke(defaultValue)
                    onValueChangeFinished?.invoke(defaultValue)
                }
            )
        }
    }
}
