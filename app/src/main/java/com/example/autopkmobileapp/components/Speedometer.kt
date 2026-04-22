package com.example.autopkmobileapp.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

private const val START_ANGLE_DEG = 135f
private const val SWEEP_DEG = 270f
private const val MAJOR_TICKS = 10

/**
 * Analog speedometer. Sweeps from 135 (lower-left) through 360 back to 45 (lower-right) for
 * a friendly 270 sweep. Colors follow the Material scheme so both themes work.
 */
@Composable
fun Speedometer(
    speed: Float,
    maxSpeed: Float,
    unitLabel: String,
    modifier: Modifier = Modifier,
) {
    val safeMax = if (maxSpeed <= 0f) 1f else maxSpeed
    val clamped = speed.coerceIn(0f, safeMax)
    val animatedSpeed by animateFloatAsState(
        targetValue = clamped,
        animationSpec = tween(durationMillis = 450),
        label = "speedometerNeedle"
    )

    val trackColor = MaterialTheme.colorScheme.surfaceVariant
    val fillColor = MaterialTheme.colorScheme.primary
    val tickColor = MaterialTheme.colorScheme.onSurfaceVariant
    val needleColor = MaterialTheme.colorScheme.primary
    val hubColor = MaterialTheme.colorScheme.onSurface
    val readoutColor = MaterialTheme.colorScheme.onSurface
    val unitColor = MaterialTheme.colorScheme.onSurfaceVariant

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(240.dp)
            .padding(16.dp),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxWidth().height(220.dp)) {
            val diameter = min(size.width, size.height)
            val strokeWidth = diameter * 0.08f
            val arcSize = Size(diameter - strokeWidth, diameter - strokeWidth)
            val topLeft = Offset(
                x = (size.width - arcSize.width) / 2f,
                y = (size.height - arcSize.height) / 2f
            )

            drawArc(
                color = trackColor,
                startAngle = START_ANGLE_DEG,
                sweepAngle = SWEEP_DEG,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
            )

            val fillSweep = SWEEP_DEG * (animatedSpeed / safeMax)
            if (fillSweep > 0f) {
                drawArc(
                    color = fillColor,
                    startAngle = START_ANGLE_DEG,
                    sweepAngle = fillSweep,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
                )
            }

            val center = Offset(size.width / 2f, size.height / 2f)
            val outerRadius = (diameter - strokeWidth) / 2f
            val tickInner = outerRadius - strokeWidth * 1.1f
            val tickOuter = outerRadius - strokeWidth * 0.55f
            for (i in 0..MAJOR_TICKS) {
                val t = i.toFloat() / MAJOR_TICKS.toFloat()
                val angleDeg = START_ANGLE_DEG + SWEEP_DEG * t
                val angleRad = Math.toRadians(angleDeg.toDouble()).toFloat()
                val cosA = cos(angleRad)
                val sinA = sin(angleRad)
                drawLine(
                    color = tickColor,
                    start = Offset(center.x + cosA * tickInner, center.y + sinA * tickInner),
                    end = Offset(center.x + cosA * tickOuter, center.y + sinA * tickOuter),
                    strokeWidth = max(2f, strokeWidth * 0.12f),
                    cap = StrokeCap.Round
                )
            }

            val needleAngleDeg = START_ANGLE_DEG + SWEEP_DEG * (animatedSpeed / safeMax)
            val needleRad = Math.toRadians(needleAngleDeg.toDouble()).toFloat()
            val needleLen = outerRadius - strokeWidth * 1.8f
            drawLine(
                color = needleColor,
                start = center,
                end = Offset(
                    center.x + cos(needleRad) * needleLen,
                    center.y + sin(needleRad) * needleLen
                ),
                strokeWidth = strokeWidth * 0.35f,
                cap = StrokeCap.Round
            )

            drawCircle(
                color = hubColor,
                radius = strokeWidth * 0.45f,
                center = center
            )
        }

        Box(
            modifier = Modifier.padding(top = 70.dp),
            contentAlignment = Alignment.Center
        ) {
            androidx.compose.foundation.layout.Column(
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = String.format("%.1f", clamped),
                    style = MaterialTheme.typography.displayMedium.copy(
                        fontWeight = FontWeight.Bold
                    ),
                    color = readoutColor
                )
                Text(
                    text = unitLabel,
                    style = MaterialTheme.typography.labelLarge,
                    color = unitColor
                )
            }
        }
    }
}
