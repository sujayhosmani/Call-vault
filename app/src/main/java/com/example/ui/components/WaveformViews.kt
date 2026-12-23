package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

@Composable
fun MiniWaveformPreview(
    peaks: List<Float>,
    progress: Float,
    modifier: Modifier = Modifier,
    activeColor: Color = MaterialTheme.colorScheme.primary,
    inactiveColor: Color = MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)
) {
    Canvas(modifier = modifier.height(22.dp)) {
        val barCount = peaks.size.coerceAtLeast(1)
        val totalWidth = size.width
        val height = size.height
        val gap = (totalWidth * 0.022f).coerceIn(2f, 5f)
        val barWidth = ((totalWidth - gap * (barCount - 1)) / barCount).coerceAtLeast(2f)

        for (i in 0 until barCount) {
            val amp = peaks[i].coerceIn(0.12f, 1f)
            val barHeight = (height * amp).coerceAtLeast(4f)
            val left = i * (barWidth + gap)
            val top = (height - barHeight) / 2f
            val barFraction = (i + 0.5f) / barCount
            val color = if (progress > 0f && barFraction <= progress) activeColor else inactiveColor
            drawRoundRect(
                color = color,
                topLeft = Offset(left, top),
                size = Size(barWidth, barHeight),
                cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f)
            )
        }
    }
}

@Composable
fun LiveRecordingWaveform(
    samples: List<Float>,
    isPaused: Boolean,
    modifier: Modifier = Modifier,
    activeColor: Color = MaterialTheme.colorScheme.tertiary,
    idleColor: Color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
) {
    val barCount = 44
    val paddedSamples = if (samples.size >= barCount) {
        samples.takeLast(barCount)
    } else {
        List(barCount - samples.size) { 0.08f } + samples
    }

    Canvas(modifier = modifier.fillMaxWidth().height(42.dp)) {
        val totalWidth = size.width
        val height = size.height
        val gap = 4.dp.toPx()
        val barWidth = ((totalWidth - gap * (barCount - 1)) / barCount).coerceAtLeast(2.dp.toPx())

        paddedSamples.forEachIndexed { index, raw ->
            val amp = if (isPaused) (raw * 0.35f).coerceAtLeast(0.08f) else raw.coerceIn(0.08f, 1f)
            val barHeight = (height * amp).coerceAtLeast(4.dp.toPx())
            val x = index * (barWidth + gap)
            val y = (height - barHeight) / 2f
            val isLiveSample = index >= (barCount - samples.size)
            val alpha = if (isLiveSample) {
                (0.45f + 0.55f * (index.toFloat() / barCount)).coerceIn(0.4f, 1f)
            } else {
                0.28f
            }
            drawRoundRect(
                color = if (isLiveSample) activeColor.copy(alpha = alpha) else idleColor,
                topLeft = Offset(x, y),
                size = Size(barWidth, barHeight),
                cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f)
            )
        }
    }
}

@Composable
fun InteractiveWaveformScrubber(
    peaks: List<Float>,
    progress: Float,
    onSeek: (Float) -> Unit,
    contentDescriptionText: String,
    modifier: Modifier = Modifier,
    height: Dp = 84.dp,
    playedColor: Color = MaterialTheme.colorScheme.primary,
    unplayedColor: Color = MaterialTheme.colorScheme.outline.copy(alpha = 0.42f),
    playheadColor: Color = MaterialTheme.colorScheme.onSurface
) {
    val safeProgress = progress.coerceIn(0f, 1f)

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .semantics { contentDescription = contentDescriptionText }
            .pointerInput(peaks) {
                detectTapGestures { offset ->
                    val fraction = (offset.x / size.width.toFloat()).coerceIn(0f, 1f)
                    onSeek(fraction)
                }
            }
            .pointerInput(peaks) {
                detectHorizontalDragGestures { change, _ ->
                    change.consume()
                    val fraction = (change.position.x / size.width.toFloat()).coerceIn(0f, 1f)
                    onSeek(fraction)
                }
            }
    ) {
        val barCount = peaks.size.coerceAtLeast(1)
        val totalWidth = size.width
        val canvasHeight = size.height
        val gap = 3.dp.toPx()
        val barWidth = ((totalWidth - gap * (barCount - 1)) / barCount).coerceAtLeast(2.dp.toPx())

        for (i in 0 until barCount) {
            val amp = peaks[i].coerceIn(0.08f, 1f)
            val barHeight = (canvasHeight * 0.82f * amp).coerceAtLeast(6.dp.toPx())
            val x = i * (barWidth + gap)
            val y = (canvasHeight - barHeight) / 2f
            val fraction = (i + 0.5f) / barCount
            drawRoundRect(
                color = if (fraction <= safeProgress) playedColor else unplayedColor,
                topLeft = Offset(x, y),
                size = Size(barWidth, barHeight),
                cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f)
            )
        }

        // Crisp vertical playhead needle with glowing anchor dot
        val playheadX = (totalWidth * safeProgress).coerceIn(2.dp.toPx(), totalWidth - 2.dp.toPx())
        drawLine(
            color = playheadColor,
            start = Offset(playheadX, 4.dp.toPx()),
            end = Offset(playheadX, canvasHeight - 4.dp.toPx()),
            strokeWidth = 2.dp.toPx()
        )
        drawCircle(
            color = playedColor,
            radius = 5.dp.toPx(),
            center = Offset(playheadX, canvasHeight / 2f)
        )
        drawCircle(
            color = playheadColor,
            radius = 2.5.dp.toPx(),
            center = Offset(playheadX, canvasHeight / 2f)
        )
    }
}
