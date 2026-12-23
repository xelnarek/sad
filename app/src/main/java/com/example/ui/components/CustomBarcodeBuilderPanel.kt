package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.ArrowDownward
import androidx.compose.material.icons.outlined.ArrowUpward
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextFieldColors
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.BannerVisualStyle
import com.example.data.CustomLabelDesign
import com.example.data.LabelBlock
import com.example.data.LabelBlockType
import com.example.data.LabelBorderStyle
import com.example.data.LabelDensityPreset
import com.example.data.LabelFontSize
import com.example.data.LabelTextAlign
import com.example.data.PrintLabelDraft
import com.example.data.ZebraPrinterConfig
import com.example.service.BarcodeEncoder
import com.example.service.BarcodeSymbology
import com.example.service.ZebraZplService
import com.example.ui.theme.BorderDark
import com.example.ui.theme.BorderLight
import com.example.ui.theme.ChromePlatinum
import com.example.ui.theme.ChromeSilver
import com.example.ui.theme.SteelAccent
import com.example.ui.theme.SteelOnAccent
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.MicroStatusError
import com.example.ui.theme.MicroStatusLive
import com.example.ui.theme.MicroStatusWarning
import com.example.ui.theme.OnNeonInk
import com.example.ui.theme.SurfaceDark
import com.example.ui.theme.SurfaceDarkElevated
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.kapiSwitchColors

val variableTokens: List<Pair<String, String>> = listOf(
    "{{AWB}}" to "AWB",
    "{{SECTOR}}" to "Sektor",
    "{{CARRIER}}" to "Kurier",
    "{{COLLI}}" to "Sztuki",
    "{{WEIGHT}}" to "Waga",
    "{{TIME}}" to "Czas",
    "{{OPERATOR}}" to "Operator",
    "{{NOTE}}" to "Uwagi",
    "{{SEQ}}" to "Seria"
)

val barcodeContentPresets: List<Pair<String, String>> = listOf(
    "AWB" to "{{AWB}}",
    "GS1 / Sektor" to "{{CARRIER}}|{{AWB}}|{{SECTOR}}",
    "Pełny WMS" to "WMS|{{AWB}}|{{SECTOR}}|{{COLLI}}|{{WEIGHT}}",
    "Seria" to "{{AWB}}-{{SEQ}}"
)

@Composable
fun darkFieldColors(): TextFieldColors = OutlinedTextFieldDefaults.colors(
    focusedTextColor = TextPrimary,
    unfocusedTextColor = TextPrimary,
    focusedBorderColor = SteelAccent,
    unfocusedBorderColor = BorderLight,
    focusedLabelColor = SteelAccent,
    unfocusedLabelColor = TextSecondary,
    cursorColor = SteelAccent
)

@Composable
fun CustomBarcodeBuilderPanel(
    draft: PrintLabelDraft,
    config: ZebraPrinterConfig,
    selectedBlockId: String?,
    previewSerialIndex: Int,
    onSelectBlock: (String?) -> Unit,
    onUpdateDraft: (PrintLabelDraft) -> Unit
) {
    val design = draft.customDesign

    fun updateDesign(transform: (CustomLabelDesign) -> CustomLabelDesign) {
        onUpdateDraft(draft.copy(customDesign = transform(design)))
    }

    fun updateBlock(blockId: String, transform: (LabelBlock) -> LabelBlock) {
        updateDesign { cur ->
            cur.copy(blocks = cur.blocks.map { if (it.id == blockId) transform(it) else it })
        }
    }

    fun addBlock(type: LabelBlockType) {
        val newId = "blk_${System.currentTimeMillis()}_${design.blocks.size}"
        val newBlock = when (type) {
            LabelBlockType.HEADER_BANNER -> LabelBlock(
                id = newId,
                type = LabelBlockType.HEADER_BANNER,
                text = "{{SECTOR}}",
                align = LabelTextAlign.CENTER,
                fontSize = LabelFontSize.L,
                bannerStyle = BannerVisualStyle.INVERTED_SOLID
            )
            LabelBlockType.BARCODE -> LabelBlock(
                id = newId,
                type = LabelBlockType.BARCODE,
                secondaryLabel = "NOWY KOD",
                barcodeSymbology = BarcodeSymbology.CODE_128,
                barcodeData = "{{AWB}}"
            )
            LabelBlockType.TEXT -> LabelBlock(
                id = newId,
                type = LabelBlockType.TEXT,
                text = "OPIS: {{NOTE}}",
                fontSize = LabelFontSize.S
            )
            LabelBlockType.KEY_VALUE_ROW -> LabelBlock(
                id = newId,
                type = LabelBlockType.KEY_VALUE_ROW,
                text = "COLLI",
                secondaryLabel = "{{COLLI}}",
                secondaryValue = "WAGA | {{WEIGHT}}"
            )
            LabelBlockType.DIVIDER -> LabelBlock(
                id = newId,
                type = LabelBlockType.DIVIDER,
                dividerThicknessDots = 3
            )
        }
        updateDesign { cur -> cur.copy(blocks = cur.blocks + newBlock) }
        onSelectBlock(newId)
    }

    fun moveBlock(index: Int, delta: Int) {
        val target = index + delta
        if (index !in design.blocks.indices || target !in design.blocks.indices) return
        val mutable = design.blocks.toMutableList()
        val moved = mutable.removeAt(index)
        mutable.add(target, moved)
        updateDesign { it.copy(blocks = mutable) }
    }

    fun duplicateBlock(index: Int) {
        val src = design.blocks.getOrNull(index) ?: return
        val copyId = "blk_${System.currentTimeMillis()}_cp"
        val mutable = design.blocks.toMutableList()
        mutable.add(index + 1, src.copy(id = copyId))
        updateDesign { it.copy(blocks = mutable) }
        onSelectBlock(copyId)
    }

    fun deleteBlock(blockId: String) {
        updateDesign { cur -> cur.copy(blocks = cur.blocks.filterNot { it.id == blockId }) }
        if (selectedBlockId == blockId) onSelectBlock(null)
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Border & Density settings
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(SurfaceDarkElevated, RoundedCornerShape(12.dp))
                .border(1.dp, BorderDark, RoundedCornerShape(12.dp))
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text("UKŁAD I RAMKA ETYKIETY", color = ChromeSilver, fontSize = 10.sp, fontWeight = FontWeight.Bold)
            @OptIn(ExperimentalLayoutApi::class)
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                LabelBorderStyle.entries.forEach { st ->
                    val sel = design.borderStyle == st
                    Box(
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (sel) ChromePlatinum.copy(alpha = 0.16f) else SurfaceDark)
                            .border(1.dp, if (sel) ChromePlatinum else BorderDark, RoundedCornerShape(8.dp))
                            .clickable { updateDesign { it.copy(borderStyle = st) } }
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(st.label, color = if (sel) ChromePlatinum else TextSecondary, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                LabelDensityPreset.entries.forEach { dens ->
                    val sel = design.density == dens
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (sel) SteelAccent else SurfaceDark)
                            .border(1.dp, if (sel) SteelAccent else BorderDark, RoundedCornerShape(8.dp))
                            .clickable { updateDesign { it.copy(density = dens) } }
                            .padding(vertical = 6.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(dens.label, color = if (sel) SteelOnAccent else TextSecondary, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        // Add block bar
        @OptIn(ExperimentalLayoutApi::class)
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            LabelBlockType.entries.forEach { type ->
                Row(
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(SurfaceDarkElevated)
                        .border(1.dp, BorderLight, RoundedCornerShape(8.dp))
                        .clickable { addBlock(type) }
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(Icons.Outlined.Add, contentDescription = null, tint = ChromePlatinum, modifier = Modifier.size(13.dp))
                    Text(type.label, color = TextPrimary, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                }
            }
        }

        // Blocks stack
        design.blocks.forEachIndexed { idx, block ->
            val selected = selectedBlockId == block.id
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(if (selected) SurfaceDarkElevated else SurfaceDark)
                    .border(
                        width = if (selected) 1.5.dp else 1.dp,
                        color = if (selected) ChromePlatinum else BorderDark,
                        shape = RoundedCornerShape(12.dp)
                    )
                    .clickable { onSelectBlock(if (selected) null else block.id) }
                    .padding(10.dp)
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = "${idx + 1}. ${block.type.label}",
                            color = if (selected) ChromePlatinum else TextPrimary,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                        val summary = if (block.type == LabelBlockType.BARCODE) {
                            "${block.barcodeSymbology.title} • ${block.barcodeData}"
                        } else {
                            block.text.ifBlank { block.secondaryLabel }
                        }
                        if (summary.isNotBlank()) {
                            Text(
                                text = summary,
                                color = TextSecondary,
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 9.5.sp,
                                maxLines = 1
                            )
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = { updateBlock(block.id) { it.copy(isVisible = !it.isVisible) } },
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(
                                if (block.isVisible) Icons.Outlined.Visibility else Icons.Outlined.VisibilityOff,
                                contentDescription = "Widoczność bloku",
                                tint = if (block.isVisible) ChromePlatinum else TextSecondary,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                        IconButton(
                            onClick = { moveBlock(idx, -1) },
                            enabled = idx > 0,
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(Icons.Outlined.ArrowUpward, contentDescription = "Przesuń w górę", tint = TextSecondary, modifier = Modifier.size(16.dp))
                        }
                        IconButton(
                            onClick = { moveBlock(idx, 1) },
                            enabled = idx < design.blocks.lastIndex,
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(Icons.Outlined.ArrowDownward, contentDescription = "Przesuń w dół", tint = TextSecondary, modifier = Modifier.size(16.dp))
                        }
                        IconButton(
                            onClick = { duplicateBlock(idx) },
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(Icons.Outlined.ContentCopy, contentDescription = "Duplikuj blok", tint = TextSecondary, modifier = Modifier.size(15.dp))
                        }
                        IconButton(
                            onClick = { deleteBlock(block.id) },
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(Icons.Outlined.Delete, contentDescription = "Usuń blok", tint = MicroStatusError, modifier = Modifier.size(16.dp))
                        }
                    }
                }

                if (selected) {
                    Spacer(modifier = Modifier.height(8.dp))
                    BlockPropertiesEditor(
                        block = block,
                        draft = draft,
                        config = config,
                        previewSerialIndex = previewSerialIndex,
                        onUpdateBlock = { updated -> updateBlock(block.id) { updated } }
                    )
                }
            }
        }
    }
}

@Composable
fun BlockPropertiesEditor(
    block: LabelBlock,
    draft: PrintLabelDraft,
    config: ZebraPrinterConfig,
    previewSerialIndex: Int,
    onUpdateBlock: (LabelBlock) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        when (block.type) {
            LabelBlockType.HEADER_BANNER, LabelBlockType.TEXT -> {
                OutlinedTextField(
                    value = block.text,
                    onValueChange = { onUpdateBlock(block.copy(text = it)) },
                    label = { Text("Treść bloku (obsługuje zmienne {{...}})", fontSize = 11.sp) },
                    colors = darkFieldColors(),
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )
                TokenInsertRow(
                    current = block.text,
                    onInsert = { onUpdateBlock(block.copy(text = it)) }
                )
                FontSizeSelectorRow(
                    selected = block.fontSize,
                    onSelect = { onUpdateBlock(block.copy(fontSize = it)) }
                )
                AlignSelectorRow(
                    selected = block.align,
                    onSelect = { onUpdateBlock(block.copy(align = it)) }
                )
                if (block.type == LabelBlockType.HEADER_BANNER) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        BannerVisualStyle.entries.forEach { bs ->
                            val sel = block.bannerStyle == bs
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (sel) SteelAccent else SurfaceDark)
                                    .border(1.dp, if (sel) SteelAccent else BorderDark, RoundedCornerShape(8.dp))
                                    .clickable { onUpdateBlock(block.copy(bannerStyle = bs)) }
                                    .padding(vertical = 6.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(bs.label, color = if (sel) SteelOnAccent else TextSecondary, fontSize = 9.5.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
            LabelBlockType.BARCODE -> {
                @OptIn(ExperimentalLayoutApi::class)
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    BarcodeSymbology.entries.forEach { sym ->
                        val sel = block.barcodeSymbology == sym
                        Box(
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (sel) ChromePlatinum.copy(alpha = 0.16f) else SurfaceDark)
                                .border(1.dp, if (sel) ChromePlatinum else BorderDark, RoundedCornerShape(8.dp))
                                .clickable { onUpdateBlock(block.copy(barcodeSymbology = sym)) }
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(sym.title, color = if (sel) ChromePlatinum else TextSecondary, fontSize = 9.5.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
                OutlinedTextField(
                    value = block.secondaryLabel,
                    onValueChange = { onUpdateBlock(block.copy(secondaryLabel = it)) },
                    label = { Text("Nagłówek nad kodem", fontSize = 11.sp) },
                    colors = darkFieldColors(),
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )
                OutlinedTextField(
                    value = block.barcodeData,
                    onValueChange = { onUpdateBlock(block.copy(barcodeData = it)) },
                    label = { Text("Dane kodu kreskowego", fontSize = 11.sp) },
                    colors = darkFieldColors(),
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )
                TokenInsertRow(
                    current = block.barcodeData,
                    onInsert = { onUpdateBlock(block.copy(barcodeData = it)) }
                )
                val resolvedVal = ZebraZplService.resolveTokens(
                    block.barcodeData,
                    draft,
                    config.useUtf8Polish,
                    if (draft.serialEnabled) previewSerialIndex + 1 else null,
                    if (draft.serialEnabled) draft.serialCount else null
                )
                val validation = BarcodeEncoder.validateBarcodePayload(
                    symbology = block.barcodeSymbology,
                    data = resolvedVal,
                    moduleWidth = block.barcodeModuleWidth,
                    labelWidthMm = config.labelWidthMm,
                    dpi = config.dpi
                )
                Text(
                    text = validation.statusMessage,
                    color = if (!validation.isValid) MicroStatusError else if (validation.isDensityWarning) MicroStatusWarning else MicroStatusLive,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Pokaż podpis pod kodem", color = TextPrimary, fontSize = 11.sp)
                    Switch(
                        checked = block.barcodeShowHumanText,
                        onCheckedChange = { onUpdateBlock(block.copy(barcodeShowHumanText = it)) },
                        colors = kapiSwitchColors()
                    )
                }
            }
            LabelBlockType.KEY_VALUE_ROW -> {
                OutlinedTextField(
                    value = block.text,
                    onValueChange = { onUpdateBlock(block.copy(text = it)) },
                    label = { Text("Lewa etykieta", fontSize = 11.sp) },
                    colors = darkFieldColors(),
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )
                OutlinedTextField(
                    value = block.secondaryLabel,
                    onValueChange = { onUpdateBlock(block.copy(secondaryLabel = it)) },
                    label = { Text("Lewa wartość", fontSize = 11.sp) },
                    colors = darkFieldColors(),
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )
                OutlinedTextField(
                    value = block.secondaryValue,
                    onValueChange = { onUpdateBlock(block.copy(secondaryValue = it)) },
                    label = { Text("Prawa kolumna (Etykieta | Wartość)", fontSize = 11.sp) },
                    colors = darkFieldColors(),
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )
            }
            LabelBlockType.DIVIDER -> {
                Text(
                    text = "Grubość linii: ${block.dividerThicknessDots} px",
                    color = TextSecondary,
                    fontSize = 11.sp
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(2, 3, 5, 8).forEach { th ->
                        val sel = block.dividerThicknessDots == th
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (sel) ChromePlatinum.copy(alpha = 0.16f) else SurfaceDark)
                                .border(1.dp, if (sel) ChromePlatinum else BorderDark, RoundedCornerShape(8.dp))
                                .clickable { onUpdateBlock(block.copy(dividerThicknessDots = th)) }
                                .padding(vertical = 6.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text("${th}px", color = if (sel) ChromePlatinum else TextSecondary, fontSize = 10.sp)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun FontSizeSelectorRow(
    selected: LabelFontSize,
    onSelect: (LabelFontSize) -> Unit
) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        LabelFontSize.entries.forEach { sz ->
            val sel = selected == sz
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(8.dp))
                    .background(if (sel) ChromePlatinum.copy(alpha = 0.16f) else SurfaceDark)
                    .border(1.dp, if (sel) ChromePlatinum else BorderDark, RoundedCornerShape(8.dp))
                    .clickable { onSelect(sz) }
                    .padding(vertical = 6.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(sz.label, color = if (sel) ChromePlatinum else TextSecondary, fontSize = 10.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
fun AlignSelectorRow(
    selected: LabelTextAlign,
    onSelect: (LabelTextAlign) -> Unit
) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        LabelTextAlign.entries.forEach { al ->
            val sel = selected == al
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(8.dp))
                    .background(if (sel) ChromePlatinum.copy(alpha = 0.16f) else SurfaceDark)
                    .border(1.dp, if (sel) ChromePlatinum else BorderDark, RoundedCornerShape(8.dp))
                    .clickable { onSelect(al) }
                    .padding(vertical = 6.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(al.label, color = if (sel) ChromePlatinum else TextSecondary, fontSize = 10.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TokenInsertRow(
    current: String,
    onInsert: (String) -> Unit
) {
    FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        variableTokens.forEach { (token, label) ->
            Box(
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(SurfaceDarkElevated)
                    .border(1.dp, BorderLight, RoundedCornerShape(6.dp))
                    .clickable {
                        val next = if (current.isBlank()) token else "$current $token"
                        onInsert(next)
                    }
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                contentAlignment = Alignment.Center
            ) {
                Text("+$label", color = ChromePlatinum, fontFamily = JetBrainsMonoFontFamily, fontSize = 9.5.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}
