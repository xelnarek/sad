package com.example.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.MeasureResult
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.node.LayoutModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.invalidatePlacement
import androidx.compose.ui.platform.InspectorInfo
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.SteelAccent
import com.example.ui.theme.SteelBorder
import com.example.ui.theme.SteelBorderOverlay
import com.example.ui.theme.SteelCanvas
import com.example.ui.theme.SteelSurface1
import com.example.ui.theme.SteelSurface2
import com.example.ui.theme.SteelTextMuted
import com.example.ui.theme.SteelTextPrimary
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

// Flat Obsidian Steel canvas backdrop — zero gradients, zero glow, zero blur.
@Suppress("UNUSED_PARAMETER")
fun Modifier.uhdAmbientBackdrop(
    primaryGlow: Color = Color.Transparent,
    secondaryGlow: Color = Color.Transparent,
    tertiaryGlow: Color = Color.Transparent
): Modifier = this.background(SteelCanvas)

// Dimensional Obsidian Steel card surface — subtle vertical graphite depth + crisp top specular rim + optional accent border.
fun Modifier.uhdGlassSurface(
    shape: Shape = RoundedCornerShape(14.dp),
    accentColor: Color? = null,
    highlighted: Boolean = false,
    borderWidth: Dp = 1.dp
): Modifier {
    val surfaceBrush = if (highlighted) {
        androidx.compose.ui.graphics.Brush.verticalGradient(
            listOf(com.example.ui.theme.SteelSurface3, com.example.ui.theme.SteelSurface2)
        )
    } else {
        androidx.compose.ui.graphics.Brush.verticalGradient(
            listOf(com.example.ui.theme.SteelSurfaceTop, com.example.ui.theme.SteelSurface1)
        )
    }
    val hasSemanticAccent = accentColor != null &&
        accentColor != SteelBorder &&
        accentColor != SteelBorderOverlay &&
        accentColor != com.example.ui.theme.SteelTextSecondary &&
        accentColor != com.example.ui.theme.SteelTextMuted &&
        accentColor != com.example.ui.theme.SteelTextPrimary
    val borderBrush = when {
        highlighted -> androidx.compose.ui.graphics.Brush.verticalGradient(
            listOf(SteelAccent.copy(alpha = 0.85f), SteelAccent.copy(alpha = 0.35f))
        )
        hasSemanticAccent && accentColor != null -> androidx.compose.ui.graphics.Brush.verticalGradient(
            listOf(accentColor.copy(alpha = 0.58f), SteelBorder)
        )
        else -> androidx.compose.ui.graphics.Brush.verticalGradient(
            listOf(com.example.ui.theme.SteelTopEdgeSpecular, SteelBorder)
        )
    }
    val resolvedBorderWidth = if (highlighted && borderWidth < 1.5.dp) 1.5.dp else borderWidth
    return this
        .clip(shape)
        .background(surfaceBrush)
        .border(resolvedBorderWidth, borderBrush, shape)
}

fun Modifier.tactilePressScale(
    interactionSource: InteractionSource,
    pressedScale: Float = 0.98f
): Modifier = this then TactilePressScaleElement(
    interactionSource = interactionSource,
    pressedScale = pressedScale
)

private data class TactilePressScaleElement(
    val interactionSource: InteractionSource,
    val pressedScale: Float
) : ModifierNodeElement<TactilePressScaleNode>() {
    override fun create(): TactilePressScaleNode = TactilePressScaleNode(interactionSource, pressedScale)

    override fun update(node: TactilePressScaleNode) {
        node.updateParams(interactionSource, pressedScale)
    }

    override fun InspectorInfo.inspectableProperties() {
        name = "tactilePressScale"
        properties["pressedScale"] = pressedScale
    }
}

private class TactilePressScaleNode(
    private var interactionSource: InteractionSource,
    private var pressedScale: Float
) : Modifier.Node(), LayoutModifierNode {
    private val scaleAnim = Animatable(1f)
    private var collectJob: Job? = null
    private val pressSpring = spring<Float>(
        dampingRatio = Spring.DampingRatioNoBouncy,
        stiffness = 950f
    )

    override fun onAttach() {
        startCollecting()
    }

    override fun onDetach() {
        collectJob?.cancel()
        collectJob = null
    }

    fun updateParams(newSource: InteractionSource, newPressedScale: Float) {
        val sourceChanged = interactionSource !== newSource
        interactionSource = newSource
        pressedScale = newPressedScale
        if (sourceChanged && isAttached) {
            startCollecting()
        }
    }

    private fun startCollecting() {
        collectJob?.cancel()
        collectJob = coroutineScope.launch {
            var activePressCount = 0
            interactionSource.interactions.collectLatest { interaction ->
                when (interaction) {
                    is PressInteraction.Press -> {
                        activePressCount++
                        scaleAnim.animateTo(pressedScale, pressSpring) {
                            invalidatePlacement()
                        }
                    }
                    is PressInteraction.Release, is PressInteraction.Cancel -> {
                        activePressCount = (activePressCount - 1).coerceAtLeast(0)
                        if (activePressCount == 0) {
                            scaleAnim.animateTo(1f, pressSpring) {
                                invalidatePlacement()
                            }
                        }
                    }
                }
            }
        }
    }

    override fun MeasureScope.measure(
        measurable: Measurable,
        constraints: Constraints
    ): MeasureResult {
        val placeable = measurable.measure(constraints)
        return layout(placeable.width, placeable.height) {
            val scale = scaleAnim.value
            if (scale == 1f) {
                placeable.place(0, 0)
            } else {
                placeable.placeWithLayer(0, 0) {
                    scaleX = scale
                    scaleY = scale
                }
            }
        }
    }
}

@Composable
fun UhdTelemetryPill(
    label: String,
    accentColor: Color = SteelTextMuted,
    modifier: Modifier = Modifier,
    showDot: Boolean = true
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(SteelSurface2)
            .border(1.dp, SteelBorderOverlay, RoundedCornerShape(8.dp))
            .padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        if (showDot) {
            Box(
                modifier = Modifier
                    .size(6.dp)
                    .background(accentColor, CircleShape)
            )
        }
        Text(
            text = label,
            color = SteelTextPrimary,
            fontFamily = JetBrainsMonoFontFamily,
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium
        )
    }
}
