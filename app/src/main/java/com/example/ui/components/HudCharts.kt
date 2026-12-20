package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.BorderDark
import com.example.ui.theme.ChromeMuted
import com.example.ui.theme.ChromePlatinum
import com.example.ui.theme.ChromeSilver
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.NeonB10
import com.example.ui.theme.NeonB25
import com.example.ui.theme.NeonPaton
import com.example.ui.theme.NeonWc
import com.example.ui.theme.NeonZostaje
import com.example.ui.theme.SegmentEmerald
import com.example.ui.theme.SurfaceDark
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private val RING_TICK_UNIT_VECTORS: List<Pair<Float, Float>> = (0 until 12).map { idx ->
    val rad = (idx * 30.0) * (PI / 180.0)
    cos(rad).toFloat() to sin(rad).toFloat()
}

@Composable
fun HudReticleCornerOverlay(
    accentColor: Color = ChromeSilver,
    modifier: Modifier = Modifier,
    cornerLength: Dp = 12.dp,
    strokeWidth: Dp = 1.5.dp
) {
    Canvas(modifier = modifier) {
        val len = cornerLength.toPx()
        val stroke = strokeWidth.toPx()
        val w = size.width
        val h = size.height
        val color = accentColor.copy(alpha = 0.85f)

        // Top-left
        drawLine(color, Offset(0f, 0f), Offset(len, 0f), strokeWidth = stroke, cap = StrokeCap.Round)
        drawLine(color, Offset(0f, 0f), Offset(0f, len), strokeWidth = stroke, cap = StrokeCap.Round)
        // Top-right
        drawLine(color, Offset(w, 0f), Offset(w - len, 0f), strokeWidth = stroke, cap = StrokeCap.Round)
        drawLine(color, Offset(w, 0f), Offset(w, len), strokeWidth = stroke, cap = StrokeCap.Round)
        // Bottom-left
        drawLine(color, Offset(0f, h), Offset(len, h), strokeWidth = stroke, cap = StrokeCap.Round)
        drawLine(color, Offset(0f, h), Offset(0f, h - len), strokeWidth = stroke, cap = StrokeCap.Round)
        // Bottom-right
        drawLine(color, Offset(w, h), Offset(w - len, h), strokeWidth = stroke, cap = StrokeCap.Round)
        drawLine(color, Offset(w, h), Offset(w, h - len), strokeWidth = stroke, cap = StrokeCap.Round)
    }
}

@Composable
fun SectorRingGauge(
    progress: Float,
    accentColor: Color = ChromePlatinum,
    centerLabel: String,
    modifier: Modifier = Modifier,
    size: Dp = 44.dp,
    strokeWidth: Dp = 4.dp,
    isComplete: Boolean = false
) {
    val clamped = progress.coerceIn(0f, 1f)
    val ringColor = if (isComplete) SegmentEmerald else accentColor
    Box(
        modifier = modifier.size(size),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val strokePx = strokeWidth.toPx()
            val inset = strokePx / 2f
            val arcSize = Size(this.size.width - strokePx, this.size.height - strokePx)
            drawArc(
                color = BorderDark,
                startAngle = 0f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = Offset(inset, inset),
                size = arcSize,
                style = Stroke(width = strokePx, cap = StrokeCap.Round)
            )
            if (clamped > 0f) {
                drawArc(
                    color = ringColor,
                    startAngle = -90f,
                    sweepAngle = 360f * clamped,
                    useCenter = false,
                    topLeft = Offset(inset, inset),
                    size = arcSize,
                    style = Stroke(width = strokePx, cap = StrokeCap.Round)
                )
            }
            val cx = this.size.width / 2f
            val cy = this.size.height / 2f
            val rOuter = (this.size.minDimension / 2f) - strokePx - 1f
            val rInner = rOuter - 2.5f
            if (rInner > 4f) {
                RING_TICK_UNIT_VECTORS.forEach { (ux, uy) ->
                    drawLine(
                        color = ChromeMuted.copy(alpha = 0.35f),
                        start = Offset(cx + ux * rInner, cy + uy * rInner),
                        end = Offset(cx + ux * rOuter, cy + uy * rOuter),
                        strokeWidth = 1f
                    )
                }
            }
        }
        Text(
            text = centerLabel,
            color = TextPrimary,
            fontFamily = JetBrainsMonoFontFamily,
            fontSize = if (size < 42.dp) 9.sp else 10.sp,
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
fun ShiftSectorDonutChart(
    sectorCounts: Map<String, Int>,
    totalIssued: Int,
    modifier: Modifier = Modifier
) {
    val sectorOrder = listOf("PATON", "B25", "B10", "WC", "ZOSTAJE")
    val entries = sectorOrder.mapNotNull { key ->
        val c = sectorCounts[key] ?: 0
        if (c > 0) key to c else null
    }
    val total = maxOf(1, entries.sumOf { it.second }.takeIf { it > 0 } ?: totalIssued)

    fun colorFor(sector: String): Color = when (sector) {
        "PATON" -> NeonPaton
        "B25" -> NeonB25
        "B10" -> NeonB10
        "WC" -> NeonWc
        "ZOSTAJE" -> NeonZostaje
        else -> ChromeSilver
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(SurfaceDark, RoundedCornerShape(14.dp))
            .border(1.dp, BorderDark, RoundedCornerShape(14.dp))
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Box(
            modifier = Modifier.size(92.dp),
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val stroke = 14.dp.toPx()
                val inset = stroke / 2f
                val arcSize = Size(size.width - stroke, size.height - stroke)
                if (entries.isEmpty()) {
                    drawArc(
                        color = BorderDark,
                        startAngle = 0f,
                        sweepAngle = 360f,
                        useCenter = false,
                        topLeft = Offset(inset, inset),
                        size = arcSize,
                        style = Stroke(width = stroke)
                    )
                } else {
                    var startAngle = -90f
                    entries.forEach { (sector, count) ->
                        val sweep = (count.toFloat() / total.toFloat()) * 360f
                        drawArc(
                            color = colorFor(sector),
                            startAngle = startAngle,
                            sweepAngle = maxOf(2f, sweep - 2f),
                            useCenter = false,
                            topLeft = Offset(inset, inset),
                            size = arcSize,
                            style = Stroke(width = stroke, cap = StrokeCap.Butt)
                        )
                        startAngle += sweep
                    }
                }
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = totalIssued.toString(),
                    color = TextPrimary,
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.ExtraBold
                )
                Text(
                    text = "WYDANE",
                    color = TextSecondary,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (entries.isEmpty()) {
                Text(
                    text = "Brak wydań na tej zmianie",
                    color = TextSecondary,
                    fontSize = 11.5.sp
                )
            } else {
                entries.forEach { (sector, count) ->
                    val pct = (count * 100f / total.toFloat()).toInt()
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .background(colorFor(sector), CircleShape)
                                    .border(0.5.dp, BorderDark, CircleShape)
                            )
                            Text(
                                text = sector,
                                color = TextPrimary,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Text(
                            text = "$count ($pct%)",
                            color = TextSecondary,
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}
