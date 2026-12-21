package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.BannerVisualStyle
import com.example.data.CustomLabelDesign
import com.example.data.LabelBlock
import com.example.data.LabelBlockType
import com.example.data.LabelBorderStyle
import com.example.data.LabelTextAlign
import com.example.data.PrintLabelDraft
import com.example.data.ZebraPrinterConfig
import com.example.service.BarcodeEncoder
import com.example.service.BarcodeSymbology
import com.example.service.ZebraZplService
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.ThermalInkBlack
import com.example.ui.theme.ThermalInkMuted
import com.example.ui.theme.ThermalPaperWhite

val CustomThermalPaper = ThermalPaperWhite
val CustomThermalInk = ThermalInkBlack
val CustomThermalMuted = ThermalInkMuted

@Composable
fun StandardBarcodeCanvas(
    symbology: BarcodeSymbology,
    value: String,
    showHumanText: Boolean = true,
    bearerFrame: Boolean = false,
    align: LabelTextAlign = LabelTextAlign.CENTER,
    modifier: Modifier = Modifier
) {
    val sanitized = remember(symbology, value) { BarcodeEncoder.sanitizeForZpl(symbology, value) }
    val horizontalAlign = when (align) {
        LabelTextAlign.LEFT -> Alignment.Start
        LabelTextAlign.CENTER -> Alignment.CenterHorizontally
        LabelTextAlign.RIGHT -> Alignment.End
    }

    Column(
        modifier = modifier
            .then(
                if (bearerFrame) {
                    Modifier
                        .border(2.dp, CustomThermalInk, RoundedCornerShape(3.dp))
                        .padding(4.dp)
                } else Modifier
            ),
        horizontalAlignment = horizontalAlign
    ) {
        if (symbology.is2D) {
            val matrix = remember(symbology, sanitized) { BarcodeEncoder.build2DMatrix(symbology, sanitized) }
            val rows = matrix.size.coerceAtLeast(1)
            val cols = matrix.firstOrNull()?.size?.coerceAtLeast(1) ?: 1
            val canvasModifier = if (symbology == BarcodeSymbology.PDF417) {
                Modifier
                    .fillMaxWidth(0.92f)
                    .height(42.dp)
            } else {
                Modifier.size(72.dp)
            }
            Canvas(modifier = canvasModifier) {
                val cellW = size.width / cols.toFloat()
                val cellH = size.height / rows.toFloat()
                for (r in 0 until rows) {
                    for (c in 0 until cols) {
                        if (matrix[r][c]) {
                            drawRect(
                                color = CustomThermalInk,
                                topLeft = Offset(c * cellW, r * cellH),
                                size = Size(cellW + 0.5f, cellH + 0.5f)
                            )
                        }
                    }
                }
            }
        } else {
            val bars = remember(symbology, sanitized) { BarcodeEncoder.encode1DBars(symbology, sanitized) }
            val totalUnits = remember(bars) { bars.sum().coerceAtLeast(1) }
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(44.dp)
            ) {
                val unitW = size.width / totalUnits.toFloat()
                var x = 0f
                bars.forEachIndexed { idx, widthUnits ->
                    val w = widthUnits * unitW
                    if (idx % 2 == 0) {
                        drawRect(
                            color = CustomThermalInk,
                            topLeft = Offset(x, 0f),
                            size = Size(w, size.height)
                        )
                    }
                    x += w
                }
            }
        }
        if (showHumanText) {
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = sanitized,
                color = CustomThermalInk,
                fontFamily = JetBrainsMonoFontFamily,
                fontSize = 9.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun RenderPreviewBlock(
    block: LabelBlock,
    draft: PrintLabelDraft,
    previewSerialIndex: Int = 0
) {
    if (!block.isVisible) return
    val textAlign = when (block.align) {
        LabelTextAlign.LEFT -> TextAlign.Start
        LabelTextAlign.CENTER -> TextAlign.Center
        LabelTextAlign.RIGHT -> TextAlign.End
    }
    val batchIndex = if (draft.serialEnabled) previewSerialIndex + 1 else null
    val batchTotal = if (draft.serialEnabled) draft.serialCount.coerceAtLeast(1) else null
    val fontSize = block.fontSize.previewSp.sp

    when (block.type) {
        LabelBlockType.HEADER_BANNER -> {
            val resolved = ZebraZplService.resolveTokens(
                block.text.ifBlank { "NAGŁÓWEK" },
                draft,
                useUtf8Polish = true,
                batchIndex = batchIndex,
                batchTotal = batchTotal
            )
            when (block.bannerStyle) {
                BannerVisualStyle.INVERTED_SOLID -> {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(CustomThermalInk, RoundedCornerShape(3.dp))
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = resolved,
                            color = CustomThermalPaper,
                            fontSize = fontSize,
                            fontWeight = FontWeight.ExtraBold,
                            textAlign = textAlign,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
                BannerVisualStyle.BORDERED_BOX -> {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.5.dp, CustomThermalInk, RoundedCornerShape(3.dp))
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = resolved,
                            color = CustomThermalInk,
                            fontSize = fontSize,
                            fontWeight = FontWeight.ExtraBold,
                            textAlign = textAlign,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
                BannerVisualStyle.PLAIN_BOLD -> {
                    Text(
                        text = resolved,
                        color = CustomThermalInk,
                        fontSize = fontSize,
                        fontWeight = FontWeight.ExtraBold,
                        textAlign = textAlign,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
        LabelBlockType.BARCODE -> {
            val caption = ZebraZplService.resolveTokens(
                block.secondaryLabel,
                draft,
                useUtf8Polish = true,
                batchIndex = batchIndex,
                batchTotal = batchTotal
            )
            val data = ZebraZplService.resolveTokens(
                block.barcodeData.ifBlank { "{{AWB}}" },
                draft,
                useUtf8Polish = true,
                batchIndex = batchIndex,
                batchTotal = batchTotal
            )
            Column(modifier = Modifier.fillMaxWidth()) {
                if (caption.isNotBlank()) {
                    Text(
                        text = caption,
                        color = CustomThermalMuted,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold,
                        textAlign = textAlign,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                }
                StandardBarcodeCanvas(
                    symbology = block.barcodeSymbology,
                    value = data,
                    showHumanText = block.barcodeShowHumanText,
                    bearerFrame = block.barcodeBearerFrame,
                    align = block.align,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
        LabelBlockType.TEXT -> {
            val resolved = ZebraZplService.resolveTokens(
                block.text,
                draft,
                useUtf8Polish = true,
                batchIndex = batchIndex,
                batchTotal = batchTotal
            )
            if (resolved.isNotBlank()) {
                Text(
                    text = resolved,
                    color = CustomThermalInk,
                    fontSize = fontSize,
                    fontWeight = FontWeight.SemiBold,
                    textAlign = textAlign,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
        LabelBlockType.KEY_VALUE_ROW -> {
            val leftLbl = ZebraZplService.resolveTokens(block.text, draft, true, batchIndex, batchTotal)
            val leftVal = ZebraZplService.resolveTokens(block.secondaryLabel, draft, true, batchIndex, batchTotal)
            val rightParts = block.secondaryValue.split("|", limit = 2)
            val rightLbl = ZebraZplService.resolveTokens(rightParts.getOrNull(0)?.trim().orEmpty(), draft, true, batchIndex, batchTotal)
            val rightVal = ZebraZplService.resolveTokens(rightParts.getOrNull(1)?.trim().orEmpty(), draft, true, batchIndex, batchTotal)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(leftLbl, color = CustomThermalMuted, fontSize = 8.5.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(leftVal, color = CustomThermalInk, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                if (rightLbl.isNotBlank() || rightVal.isNotBlank()) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(rightLbl, color = CustomThermalMuted, fontSize = 8.5.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(rightVal, color = CustomThermalInk, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
        LabelBlockType.DIVIDER -> {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(block.dividerThicknessDots.coerceIn(1, 6).dp)
                    .background(CustomThermalInk)
            )
        }
    }
}

@Composable
fun CustomDesignLabelPreview(
    draft: PrintLabelDraft,
    config: ZebraPrinterConfig,
    previewSerialIndex: Int = 0,
    selectedBlockId: String? = null,
    onSelectBlock: ((String) -> Unit)? = null,
    onOpenDesignerMode: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val design: CustomLabelDesign = draft.customDesign
    val ratio = (config.labelWidthMm.toFloat() / config.labelHeightMm.coerceAtLeast(20).toFloat()).coerceIn(0.45f, 2.2f)
    val borderStroke = when (design.borderStyle) {
        LabelBorderStyle.NONE -> null
        LabelBorderStyle.THIN -> BorderStroke(1.5.dp, CustomThermalInk)
        LabelBorderStyle.DOUBLE -> BorderStroke(3.dp, CustomThermalInk)
        LabelBorderStyle.CORNERS_ONLY -> BorderStroke(1.dp, CustomThermalMuted.copy(alpha = 0.45f))
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .aspectRatio(ratio)
            .then(if (onOpenDesignerMode != null) Modifier.clickable { onOpenDesignerMode() } else Modifier),
        color = CustomThermalPaper,
        shape = RoundedCornerShape(6.dp),
        border = borderStroke,
        shadowElevation = 4.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(
                when (design.density) {
                    com.example.data.LabelDensityPreset.COMPACT -> 4.dp
                    com.example.data.LabelDensityPreset.STANDARD -> 7.dp
                    com.example.data.LabelDensityPreset.RELAXED -> 11.dp
                }
            )
        ) {
            design.blocks.forEach { block ->
                if (!block.isVisible) return@forEach
                val isSelected = selectedBlockId != null && selectedBlockId == block.id
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(4.dp))
                        .then(
                            if (isSelected) Modifier.border(1.5.dp, CustomThermalInk, RoundedCornerShape(4.dp)).padding(2.dp)
                            else Modifier
                        )
                        .then(
                            if (onSelectBlock != null) Modifier.clickable { onSelectBlock(block.id) }
                            else Modifier
                        )
                ) {
                    RenderPreviewBlock(
                        block = block,
                        draft = draft,
                        previewSerialIndex = previewSerialIndex
                    )
                }
            }
        }
    }
}
