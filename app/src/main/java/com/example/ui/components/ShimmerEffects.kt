package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.BorderActive
import com.example.ui.theme.BorderDark
import com.example.ui.theme.ChromePlatinum
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.SpaceGroteskFontFamily
import com.example.ui.theme.SurfaceDark
import com.example.ui.theme.SurfaceVariantDark
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@Suppress("UNUSED_PARAMETER")
fun Modifier.shimmerLoading(
    isLoading: Boolean = true,
    shimmerColors: List<Color> = listOf(Color.Transparent, Color.Transparent),
    durationMillis: Int = 0
): Modifier = this

@Suppress("UNUSED_PARAMETER")
fun Modifier.opticalSweepSheen(
    enabled: Boolean = true,
    accentColor: Color = ChromePlatinum,
    cycleDurationMillis: Int = 0
): Modifier = this

@Suppress("UNUSED_PARAMETER")
fun Modifier.pulseLoading(
    isPulsing: Boolean = true,
    minScale: Float = 1f,
    maxScale: Float = 1f,
    minAlpha: Float = 1f,
    maxAlpha: Float = 1f,
    durationMillis: Int = 0
): Modifier = this

@Suppress("UNUSED_PARAMETER")
fun Modifier.pulseGlowBorder(
    isPulsing: Boolean = true,
    glowColor: Color = BorderActive,
    minWidth: Dp = 1.dp,
    maxWidth: Dp = 1.dp,
    shape: Shape = RoundedCornerShape(12.dp),
    durationMillis: Int = 0
): Modifier {
    if (!isPulsing) return this
    return this.border(1.dp, glowColor, shape)
}

@Composable
fun ShimmerSkeletonBar(
    modifier: Modifier = Modifier,
    height: Dp = 14.dp,
    shape: Shape = RoundedCornerShape(6.dp),
    baseColor: Color = SurfaceVariantDark
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .clip(shape)
            .background(baseColor)
    )
}

@Composable
fun ShimmerSkeletonCard(
    modifier: Modifier = Modifier,
    height: Dp = 96.dp,
    shape: Shape = RoundedCornerShape(12.dp)
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .clip(shape)
            .background(SurfaceDark)
            .border(1.dp, BorderDark, shape)
            .padding(14.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            ShimmerSkeletonBar(modifier = Modifier.fillMaxWidth(0.55f), height = 12.dp)
            ShimmerSkeletonBar(modifier = Modifier.fillMaxWidth(0.85f), height = 10.dp)
        }
    }
}

@Composable
fun ProcessingHUDIndicator(
    text: String,
    detail: String = "",
    accentColor: Color = ChromePlatinum,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(SurfaceVariantDark)
            .border(1.dp, BorderDark, RoundedCornerShape(10.dp))
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Box(contentAlignment = Alignment.Center) {
            CircularProgressIndicator(
                color = ChromePlatinum,
                strokeWidth = 2.dp,
                modifier = Modifier.size(20.dp)
            )
            Box(
                modifier = Modifier
                    .size(6.dp)
                    .background(accentColor, CircleShape)
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = text,
                color = TextPrimary,
                fontFamily = SpaceGroteskFontFamily,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Bold
            )
            if (detail.isNotBlank()) {
                Text(
                    text = detail,
                    color = TextSecondary,
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 10.sp
                )
            }
        }
    }
}
