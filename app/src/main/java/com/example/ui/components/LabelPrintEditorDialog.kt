package com.example.ui.components

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Print
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.LabelBarcodeType
import com.example.data.LabelLayoutStyle
import com.example.data.LabelTemplateConfig
import com.example.data.PrintLabelDraft
import com.example.data.PrinterConnectionState
import com.example.data.PrinterStatusKind
import com.example.data.ZebraDefaultTemplates
import com.example.data.ZebraPrinterConfig
import com.example.ui.theme.BorderDark
import com.example.ui.theme.BorderLight
import com.example.ui.theme.ChromePlatinum
import com.example.ui.theme.ChromeSilver
import com.example.ui.theme.DarkBackground
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.MicroStatusError
import com.example.ui.theme.OnNeonInk
import com.example.ui.theme.SpaceGroteskFontFamily
import com.example.ui.theme.SurfaceDark
import com.example.ui.theme.SurfaceDarkElevated
import com.example.ui.theme.SurfaceVariantDark
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.kapiSwitchColors

val quickNotePresets: List<String> = listOf(
    "ZOSTAJE W BUFORZE",
    "UWAGA SZKŁO / DELIKATNE",
    "DO WYJAŚNIENIA / BRAK SEKTORA",
    "PRIORYTET PORANNY",
    "PALETA / REGAŁ GÓRNY"
)

@Composable
fun EditorToggleRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(text = label, color = TextPrimary, fontSize = 11.5.sp)
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = kapiSwitchColors()
        )
    }
}

@Composable
fun LabelPrintEditorDialog(
    draft: PrintLabelDraft,
    templates: List<LabelTemplateConfig>,
    printerConfig: ZebraPrinterConfig,
    connectionState: PrinterConnectionState,
    onUpdateDraft: (PrintLabelDraft) -> Unit,
    onApplyTemplate: (LabelTemplateConfig) -> Unit,
    onSaveTemplate: (String) -> Unit,
    onDeleteTemplate: (String) -> Unit,
    onOpenPrinterConfig: () -> Unit,
    onPrint: () -> Unit,
    onDismiss: () -> Unit
) {
    var selectedTab by remember { mutableIntStateOf(if (draft.isCustomBlockMode) 2 else 0) }
    var selectedBlockId by remember { mutableStateOf<String?>(null) }
    var previewSerialIndex by remember { mutableIntStateOf(0) }
    var templateNameInput by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = SurfaceDark,
        shape = RoundedCornerShape(18.dp),
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Outlined.Print, contentDescription = null, tint = ChromePlatinum, modifier = Modifier.size(20.dp))
                    Column {
                        Text(
                            text = "EDYTOR ETYKIETY ZEBRA",
                            fontFamily = SpaceGroteskFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.5.sp,
                            color = TextPrimary
                        )
                        Text(
                            text = "${printerConfig.ipAddress}:${printerConfig.port} • ${printerConfig.labelWidthMm}×${printerConfig.labelHeightMm}mm",
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 9.5.sp,
                            color = if (connectionState.status == PrinterStatusKind.ERROR) MicroStatusError else TextSecondary
                        )
                    }
                }
                IconButton(
                    onClick = onOpenPrinterConfig,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("open_printer_config_button")
                ) {
                    Icon(Icons.Outlined.Settings, contentDescription = "Ustawienia drukarki", tint = ChromeSilver)
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("close_print_editor_button")
                ) {
                    Icon(Icons.Outlined.Close, contentDescription = "Zamknij edytor", tint = TextSecondary)
                }
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 480.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Templates strip
                @OptIn(ExperimentalLayoutApi::class)
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    templates.forEach { tpl ->
                        val active = draft.templateId == tpl.id
                        Row(
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (active) ChromePlatinum.copy(alpha = 0.16f) else SurfaceDarkElevated)
                                .border(1.dp, if (active) ChromePlatinum else BorderDark, RoundedCornerShape(8.dp))
                                .clickable {
                                    onApplyTemplate(tpl)
                                    if (tpl.isCustomBlockMode) selectedTab = 2
                                }
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(tpl.name, color = if (active) ChromePlatinum else TextPrimary, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                            if (!tpl.isBuiltIn) {
                                Box(
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .size(32.dp)
                                        .clip(RoundedCornerShape(6.dp))
                                        .clickable { onDeleteTemplate(tpl.id) },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        Icons.Outlined.Delete,
                                        contentDescription = "Usuń szablon",
                                        tint = MicroStatusError,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                // Live Preview
                LabelCanvasPreview(
                    draft = draft,
                    config = printerConfig,
                    previewSerialIndex = previewSerialIndex,
                    onOpenDesigner = {
                        onUpdateDraft(
                            draft.copy(
                                isCustomBlockMode = true,
                                customDesign = if (draft.customDesign.blocks.isEmpty()) {
                                    ZebraDefaultTemplates.buildCustomFromClassicDraft(draft)
                                } else draft.customDesign
                            )
                        )
                        selectedTab = 2
                    }
                )

                // Sub-tabs: Dane / Układ / Kreator
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(0 to "DANE", 1 to "UKŁAD", 2 to "KREATOR").forEach { (idx, label) ->
                        val sel = selectedTab == idx
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (sel) ChromePlatinum else SurfaceDarkElevated)
                                .clickable {
                                    selectedTab = idx
                                    if (idx == 2 && !draft.isCustomBlockMode) {
                                        onUpdateDraft(
                                            draft.copy(
                                                isCustomBlockMode = true,
                                                customDesign = ZebraDefaultTemplates.buildCustomFromClassicDraft(draft)
                                            )
                                        )
                                    } else if (idx != 2 && draft.isCustomBlockMode) {
                                        onUpdateDraft(draft.copy(isCustomBlockMode = false))
                                    }
                                }
                                .padding(vertical = 8.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = label,
                                color = if (sel) OnNeonInk else TextPrimary,
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                        }
                    }
                }

                when (selectedTab) {
                    0 -> {
                        OutlinedTextField(
                            value = draft.awb,
                            onValueChange = { onUpdateDraft(draft.copy(awb = it)) },
                            label = { Text("Numer przesyłki / Kod AWB", fontSize = 11.sp) },
                            colors = darkFieldColors(),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = draft.sector,
                                onValueChange = { onUpdateDraft(draft.copy(sector = it.uppercase())) },
                                label = { Text("Sektor", fontSize = 11.sp) },
                                colors = darkFieldColors(),
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = draft.carrier,
                                onValueChange = { onUpdateDraft(draft.copy(carrier = it.uppercase())) },
                                label = { Text("Kurier", fontSize = 11.sp) },
                                colors = darkFieldColors(),
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = draft.colliTotal.toString(),
                                onValueChange = {
                                    val c = it.filter(Char::isDigit).toIntOrNull()?.coerceAtLeast(1) ?: 1
                                    onUpdateDraft(draft.copy(colliTotal = c))
                                },
                                label = { Text("Sztuk (Colli)", fontSize = 11.sp) },
                                colors = darkFieldColors(),
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = draft.copies.toString(),
                                onValueChange = {
                                    val c = it.filter(Char::isDigit).toIntOrNull()?.coerceIn(1, 50) ?: 1
                                    onUpdateDraft(draft.copy(copies = c))
                                },
                                label = { Text("Kopie", fontSize = 11.sp) },
                                colors = darkFieldColors(),
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        OutlinedTextField(
                            value = draft.note,
                            onValueChange = { onUpdateDraft(draft.copy(note = it)) },
                            label = { Text("Uwagi / Adnotacja", fontSize = 11.sp) },
                            colors = darkFieldColors(),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        @OptIn(ExperimentalLayoutApi::class)
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            quickNotePresets.forEach { preset ->
                                Box(
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(SurfaceDarkElevated)
                                        .border(1.dp, BorderLight, RoundedCornerShape(6.dp))
                                        .clickable { onUpdateDraft(draft.copy(note = preset)) }
                                        .padding(horizontal = 10.dp, vertical = 6.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(preset, color = TextSecondary, fontSize = 9.5.sp)
                                }
                            }
                        }
                        EditorToggleRow("Priorytet", draft.isPriority) {
                            onUpdateDraft(draft.copy(isPriority = it))
                        }
                        EditorToggleRow("Ostrożnie / Szkło", draft.isFragile) {
                            onUpdateDraft(draft.copy(isFragile = it))
                        }
                        if (draft.colliTotal > 1) {
                            EditorToggleRow("Drukuj serię Multi-Colli (1..${draft.colliTotal})", draft.printAllMultiColliSeries) {
                                onUpdateDraft(draft.copy(printAllMultiColliSeries = it))
                            }
                        }
                    }
                    1 -> {
                        Text("STYL UKŁADU", color = TextSecondary, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            LabelLayoutStyle.entries.forEach { st ->
                                val sel = draft.layoutStyle == st
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(if (sel) ChromePlatinum.copy(alpha = 0.16f) else SurfaceDarkElevated)
                                        .border(1.dp, if (sel) ChromePlatinum else BorderDark, RoundedCornerShape(8.dp))
                                        .clickable { onUpdateDraft(draft.copy(layoutStyle = st)) }
                                        .padding(vertical = 7.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(st.label, color = if (sel) ChromePlatinum else TextPrimary, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }

                        Text("KOD KRESKOWY", color = TextSecondary, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                        @OptIn(ExperimentalLayoutApi::class)
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            LabelBarcodeType.entries.forEach { bt ->
                                val sel = draft.barcodeType == bt
                                Box(
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(if (sel) ChromePlatinum else SurfaceDarkElevated)
                                        .border(1.dp, if (sel) ChromePlatinum else BorderDark, RoundedCornerShape(8.dp))
                                        .clickable { onUpdateDraft(draft.copy(barcodeType = bt)) }
                                        .padding(horizontal = 10.dp, vertical = 6.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(bt.label, color = if (sel) OnNeonInk else TextPrimary, fontSize = 9.5.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }

                        EditorToggleRow("Odznaka przewoźnika", draft.showCarrierBadge) {
                            onUpdateDraft(draft.copy(showCarrierBadge = it))
                        }
                        EditorToggleRow("Baner sektora", draft.showSectorBanner) {
                            onUpdateDraft(draft.copy(showSectorBanner = it))
                        }
                        EditorToggleRow("Blok sztuk (Colli)", draft.showColliBox) {
                            onUpdateDraft(draft.copy(showColliBox = it))
                        }
                        EditorToggleRow("Blok wagi", draft.showWeightBox) {
                            onUpdateDraft(draft.copy(showWeightBox = it))
                        }
                        EditorToggleRow("Stopka czasu i operatora", draft.showTimestamp) {
                            onUpdateDraft(draft.copy(showTimestamp = it))
                        }
                    }
                    else -> {
                        CustomBarcodeBuilderPanel(
                            draft = draft,
                            config = printerConfig,
                            selectedBlockId = selectedBlockId,
                            previewSerialIndex = previewSerialIndex,
                            onSelectBlock = { selectedBlockId = it },
                            onUpdateDraft = onUpdateDraft
                        )
                    }
                }

                // Save custom template quick row
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    OutlinedTextField(
                        value = templateNameInput,
                        onValueChange = { templateNameInput = it },
                        label = { Text("Zapisz jako szablon", fontSize = 11.sp) },
                        colors = darkFieldColors(),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedButton(
                        onClick = {
                            if (templateNameInput.isNotBlank()) {
                                onSaveTemplate(templateNameInput.trim())
                                templateNameInput = ""
                            }
                        },
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) {
                        Icon(Icons.Outlined.Save, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("ZAPISZ", fontSize = 10.sp)
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onPrint,
                colors = ButtonDefaults.buttonColors(
                    containerColor = com.example.ui.theme.ButtonPrimaryBg,
                    contentColor = com.example.ui.theme.ButtonPrimaryText
                ),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("print_label_confirm_button")
            ) {
                Icon(Icons.Outlined.Print, contentDescription = null, tint = com.example.ui.theme.ButtonPrimaryText, modifier = Modifier.size(17.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("DRUKUJ ZPL", color = com.example.ui.theme.ButtonPrimaryText, fontWeight = FontWeight.ExtraBold, fontSize = 12.sp)
            }
        },
        dismissButton = {
            OutlinedButton(
                onClick = onDismiss,
                border = BorderStroke(1.dp, BorderLight),
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text("ZAMKNIJ", color = TextSecondary, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
            }
        }
    )
}
