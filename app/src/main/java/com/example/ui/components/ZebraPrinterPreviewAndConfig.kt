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
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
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
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Print
import androidx.compose.material.icons.outlined.WifiFind
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.Text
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.LabelBarcodeType
import com.example.data.LabelLayoutStyle
import com.example.data.LabelTextAlign
import com.example.data.PrintLabelDraft
import com.example.data.PrinterConnectionState
import com.example.data.PrinterStatusKind
import com.example.data.ZebraPrinterConfig
import com.example.data.ZebraPrinterProfile
import com.example.service.BarcodeSymbology
import com.example.ui.theme.BorderDark
import com.example.ui.theme.BorderLight
import com.example.ui.theme.ChromePlatinum
import com.example.ui.theme.ChromeSilver
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.MicroStatusError
import com.example.ui.theme.MicroStatusLive
import com.example.ui.theme.MicroStatusWarning
import com.example.ui.theme.OnNeonInk
import com.example.ui.theme.SpaceGroteskFontFamily
import com.example.ui.theme.SurfaceDark
import com.example.ui.theme.SurfaceDarkElevated
import com.example.ui.theme.SurfaceInput
import com.example.ui.theme.SurfaceVariantDark
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.ThermalInkBlack
import com.example.ui.theme.ThermalInkMuted
import com.example.ui.theme.ThermalPaperWhite
import com.example.ui.theme.kapiSwitchColors
import java.util.Locale

data class LabelSizePreset(
    val title: String,
    val widthMm: Int,
    val heightMm: Int
)

val labelSizePresets: List<LabelSizePreset> = listOf(
    LabelSizePreset("Kurierska 100×150", 100, 150),
    LabelSizePreset("Paczkomat / A6 100×100", 100, 100),
    LabelSizePreset("Logistyczna 105×148", 105, 148),
    LabelSizePreset("Regałowa 80×50", 80, 50),
    LabelSizePreset("Produktowa 50×30", 50, 30)
)

@Composable
fun LabelCanvasPreview(
    draft: PrintLabelDraft,
    config: ZebraPrinterConfig,
    modifier: Modifier = Modifier,
    previewSerialIndex: Int = 0,
    onOpenDesigner: (() -> Unit)? = null
) {
    if (draft.isCustomBlockMode) {
        CustomDesignLabelPreview(
            draft = draft,
            config = config,
            previewSerialIndex = previewSerialIndex,
            onOpenDesignerMode = onOpenDesigner,
            modifier = modifier
        )
        return
    }

    val ratio = (config.labelWidthMm.toFloat() / config.labelHeightMm.coerceAtLeast(20).toFloat()).coerceIn(0.45f, 2.2f)
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .aspectRatio(ratio)
            .then(if (onOpenDesigner != null) Modifier.clickable { onOpenDesigner() } else Modifier),
        color = ThermalPaperWhite,
        shape = RoundedCornerShape(6.dp),
        border = BorderStroke(1.5.dp, ThermalInkBlack),
        shadowElevation = 4.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(10.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = draft.headerText.ifBlank { "KAPIKLUSKA WMS" },
                    color = ThermalInkBlack,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.ExtraBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                if (draft.showCarrierBadge) {
                    Box(
                        modifier = Modifier
                            .border(1.dp, ThermalInkBlack, RoundedCornerShape(3.dp))
                            .padding(horizontal = 5.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = draft.carrier.ifBlank { "WMS" },
                            color = ThermalInkBlack,
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }
                }
            }

            if (draft.isPriority || draft.isFragile) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(ThermalInkBlack, RoundedCornerShape(2.dp))
                        .padding(vertical = 2.dp),
                    contentAlignment = Alignment.Center
                ) {
                    val flags = buildList {
                        if (draft.isPriority) add("PRIORYTET")
                        if (draft.isFragile) add("OSTROŻNIE")
                    }.joinToString(" • ")
                    Text(flags, color = ThermalPaperWhite, fontSize = 9.sp, fontWeight = FontWeight.ExtraBold)
                }
            }

            if (draft.showSectorBanner) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(ThermalInkBlack, RoundedCornerShape(4.dp))
                        .padding(vertical = if (draft.layoutStyle == LabelLayoutStyle.EXPRESS_BOLD) 14.dp else 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = draft.sector.ifBlank { "BRAK" },
                        color = ThermalPaperWhite,
                        fontSize = if (draft.layoutStyle == LabelLayoutStyle.EXPRESS_BOLD) 26.sp else 20.sp,
                        fontWeight = FontWeight.Black,
                        textAlign = TextAlign.Center,
                        maxLines = 1
                    )
                }
            }

            // Barcodes
            val awbText = draft.awb.ifBlank { "1234567890" }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (draft.barcodeType != LabelBarcodeType.QR && draft.barcodeType != LabelBarcodeType.DATA_MATRIX) {
                    StandardBarcodeCanvas(
                        symbology = BarcodeSymbology.CODE_128,
                        value = awbText,
                        showHumanText = true,
                        align = LabelTextAlign.CENTER,
                        modifier = Modifier.weight(1f)
                    )
                }
                if (draft.barcodeType == LabelBarcodeType.QR || draft.barcodeType == LabelBarcodeType.BOTH) {
                    StandardBarcodeCanvas(
                        symbology = BarcodeSymbology.QR_CODE,
                        value = awbText,
                        showHumanText = false,
                        modifier = Modifier.weight(if (draft.barcodeType == LabelBarcodeType.QR) 1f else 0.42f)
                    )
                } else if (draft.barcodeType == LabelBarcodeType.DATA_MATRIX || draft.barcodeType == LabelBarcodeType.CODE128_DATA_MATRIX) {
                    StandardBarcodeCanvas(
                        symbology = BarcodeSymbology.DATA_MATRIX,
                        value = awbText,
                        showHumanText = false,
                        modifier = Modifier.weight(if (draft.barcodeType == LabelBarcodeType.DATA_MATRIX) 1f else 0.42f)
                    )
                }
            }

            // Colli / Weight
            if (draft.showColliBox || draft.showWeightBox) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, ThermalInkMuted.copy(alpha = 0.5f), RoundedCornerShape(3.dp))
                        .padding(6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    if (draft.showColliBox) {
                        Column {
                            Text("COLLI / SZTUKI", color = ThermalInkMuted, fontSize = 8.5.sp, fontWeight = FontWeight.Bold)
                            Text("${draft.colliIndex}/${draft.colliTotal} szt.", color = ThermalInkBlack, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold)
                        }
                    }
                    if (draft.showWeightBox) {
                        Column(horizontalAlignment = Alignment.End) {
                            Text("WAGA", color = ThermalInkMuted, fontSize = 8.5.sp, fontWeight = FontWeight.Bold)
                            val wTxt = draft.weightKg?.takeIf { it > 0.0 }?.let { String.format(Locale.US, "%.1f kg", it) } ?: "---"
                            Text(wTxt, color = ThermalInkBlack, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold)
                        }
                    }
                }
            }

            if (draft.note.isNotBlank()) {
                Text(
                    text = "UWAGI: ${draft.note}",
                    color = ThermalInkBlack,
                    fontSize = 9.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (draft.showTimestamp) {
                Text(
                    text = "OP: ${draft.operatorName} • LOC: ${draft.locationSlot.ifBlank { "---" }} • ${draft.timestamp}",
                    color = ThermalInkMuted,
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 8.5.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
fun ZebraPrinterConfigDialog(
    config: ZebraPrinterConfig,
    connectionState: PrinterConnectionState,
    onDismiss: () -> Unit,
    onSaveConfig: (ZebraPrinterConfig) -> Unit,
    onAddProfile: (String, String, Int) -> Unit,
    onSelectProfile: (ZebraPrinterProfile) -> Unit,
    onDeleteProfile: (String) -> Unit,
    onTestConnection: (String, Int) -> Unit,
    onPrintTestLabel: (ZebraPrinterConfig) -> Unit
) {
    var printerName by remember(config) { mutableStateOf(config.printerName) }
    var ipAddress by remember(config) { mutableStateOf(config.ipAddress) }
    var port by remember(config) { mutableIntStateOf(config.port) }
    var widthMm by remember(config) { mutableIntStateOf(config.labelWidthMm) }
    var heightMm by remember(config) { mutableIntStateOf(config.labelHeightMm) }
    var dpi by remember(config) { mutableIntStateOf(config.dpi) }
    var darkness by remember(config) { mutableIntStateOf(config.darkness) }
    var speed by remember(config) { mutableIntStateOf(config.printSpeed) }
    var offsetX by remember(config) { mutableIntStateOf(config.offsetX) }
    var offsetY by remember(config) { mutableIntStateOf(config.offsetY) }
    var invertOrientation by remember(config) { mutableStateOf(config.invertOrientation) }
    var useUtf8 by remember(config) { mutableStateOf(config.useUtf8Polish) }
    var newProfileName by remember { mutableStateOf("") }

    fun currentConfigSnapshot(): ZebraPrinterConfig = config.copy(
        printerName = printerName.trim().ifBlank { "Zebra ZM600" },
        ipAddress = ipAddress.trim(),
        port = port.coerceIn(1, 65535),
        labelWidthMm = widthMm.coerceIn(30, 200),
        labelHeightMm = heightMm.coerceIn(20, 300),
        dpi = dpi,
        darkness = darkness.coerceIn(5, 30),
        printSpeed = speed.coerceIn(2, 12),
        offsetX = offsetX.coerceIn(-150, 150),
        offsetY = offsetY.coerceIn(-150, 150),
        invertOrientation = invertOrientation,
        useUtf8Polish = useUtf8
    )

    val statusColor = when (connectionState.status) {
        PrinterStatusKind.ONLINE -> MicroStatusLive
        PrinterStatusKind.ERROR -> MicroStatusError
        PrinterStatusKind.CHECKING, PrinterStatusKind.PRINTING -> MicroStatusWarning
        PrinterStatusKind.IDLE -> ChromeSilver
    }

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
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Outlined.Print, contentDescription = null, tint = ChromePlatinum, modifier = Modifier.size(20.dp))
                    Text("KONFIGURACJA ZEBRA TCP/ZPL", fontFamily = SpaceGroteskFontFamily, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = TextPrimary)
                }
                IconButton(onClick = onDismiss, modifier = Modifier.size(48.dp)) {
                    Icon(Icons.Outlined.Close, contentDescription = "Zamknij konfigurację", tint = TextSecondary)
                }
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 460.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Status card
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(SurfaceInput, RoundedCornerShape(10.dp))
                        .border(
                            1.dp,
                            if (connectionState.status == PrinterStatusKind.ERROR) MicroStatusError.copy(alpha = 0.5f) else BorderDark,
                            RoundedCornerShape(10.dp)
                        )
                        .padding(10.dp)
                ) {
                    Text(
                        connectionState.message,
                        color = if (connectionState.status == PrinterStatusKind.ERROR) MicroStatusError else TextPrimary,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Bold
                    )
                    if (connectionState.details.isNotBlank()) {
                        Text(connectionState.details, color = TextSecondary, fontSize = 10.sp)
                    }
                }

                // Saved Profiles
                if (config.profiles.isNotEmpty()) {
                    Text("ZAPISANE DRUKARKI", color = TextSecondary, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    @OptIn(ExperimentalLayoutApi::class)
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        config.profiles.forEach { prof ->
                            val active = config.activeProfileId == prof.id
                            Row(
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (active) ChromePlatinum.copy(alpha = 0.16f) else SurfaceDarkElevated)
                                    .border(1.dp, if (active) ChromePlatinum else BorderDark, RoundedCornerShape(8.dp))
                                    .clickable { onSelectProfile(prof) }
                                    .padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(prof.name, color = if (active) ChromePlatinum else TextPrimary, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                if (config.profiles.size > 1) {
                                    Box(
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .size(32.dp)
                                            .clip(RoundedCornerShape(6.dp))
                                            .clickable { onDeleteProfile(prof.id) },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            Icons.Outlined.Delete,
                                            contentDescription = "Usuń profil",
                                            tint = MicroStatusError,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                OutlinedTextField(
                    value = printerName,
                    onValueChange = { printerName = it },
                    label = { Text("Nazwa drukarki", fontSize = 11.sp) },
                    colors = darkFieldColors(),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = ipAddress,
                        onValueChange = { ipAddress = it },
                        label = { Text("Adres IP (Wi-Fi/LAN)", fontSize = 11.sp) },
                        colors = darkFieldColors(),
                        singleLine = true,
                        modifier = Modifier
                            .weight(1.6f)
                            .testTag("zebra_ip_input")
                    )
                    OutlinedTextField(
                        value = port.toString(),
                        onValueChange = { port = it.filter(Char::isDigit).toIntOrNull() ?: 9100 },
                        label = { Text("Port", fontSize = 11.sp) },
                        colors = darkFieldColors(),
                        singleLine = true,
                        modifier = Modifier.weight(0.8f)
                    )
                }

                // Label size presets
                Text("ROZMIAR ETYKIETY (MM)", color = TextSecondary, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                @OptIn(ExperimentalLayoutApi::class)
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    labelSizePresets.forEach { preset ->
                        val sel = widthMm == preset.widthMm && heightMm == preset.heightMm
                        Box(
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (sel) ChromePlatinum else SurfaceDarkElevated)
                                .border(1.dp, if (sel) ChromePlatinum else BorderDark, RoundedCornerShape(8.dp))
                                .clickable {
                                    widthMm = preset.widthMm
                                    heightMm = preset.heightMm
                                }
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(preset.title, color = if (sel) OnNeonInk else TextPrimary, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = widthMm.toString(),
                        onValueChange = { widthMm = it.filter(Char::isDigit).toIntOrNull() ?: 100 },
                        label = { Text("Szer. mm", fontSize = 11.sp) },
                        colors = darkFieldColors(),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = heightMm.toString(),
                        onValueChange = { heightMm = it.filter(Char::isDigit).toIntOrNull() ?: 150 },
                        label = { Text("Wys. mm", fontSize = 11.sp) },
                        colors = darkFieldColors(),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = dpi.toString(),
                        onValueChange = { dpi = it.filter(Char::isDigit).toIntOrNull() ?: 203 },
                        label = { Text("DPI", fontSize = 11.sp) },
                        colors = darkFieldColors(),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = darkness.toString(),
                        onValueChange = { darkness = it.filter(Char::isDigit).toIntOrNull() ?: 18 },
                        label = { Text("Zaczernienie (5-30)", fontSize = 11.sp) },
                        colors = darkFieldColors(),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = speed.toString(),
                        onValueChange = { speed = it.filter(Char::isDigit).toIntOrNull() ?: 4 },
                        label = { Text("Prędkość (2-12)", fontSize = 11.sp) },
                        colors = darkFieldColors(),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Polskie znaki UTF-8 (^CI28)", color = TextPrimary, fontSize = 11.5.sp)
                    Switch(checked = useUtf8, onCheckedChange = { useUtf8 = it }, colors = kapiSwitchColors())
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Odwróć etykietę o 180° (^POI)", color = TextPrimary, fontSize = 11.5.sp)
                    Switch(checked = invertOrientation, onCheckedChange = { invertOrientation = it }, colors = kapiSwitchColors())
                }

                // Add new profile quick row
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    OutlinedTextField(
                        value = newProfileName,
                        onValueChange = { newProfileName = it },
                        label = { Text("Nowy profil", fontSize = 11.sp) },
                        colors = darkFieldColors(),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedButton(
                        onClick = {
                            if (newProfileName.isNotBlank() && ipAddress.isNotBlank()) {
                                onAddProfile(newProfileName.trim(), ipAddress.trim(), port)
                                newProfileName = ""
                            }
                        },
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) {
                        Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("DODAJ", fontSize = 10.sp)
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(
                        onClick = { onTestConnection(ipAddress.trim(), port) },
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("zebra_test_connection_button")
                    ) {
                        Icon(Icons.Outlined.WifiFind, contentDescription = null, tint = ChromePlatinum, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("TEST IP", color = ChromePlatinum, fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
                    }
                    OutlinedButton(
                        onClick = { onPrintTestLabel(currentConfigSnapshot()) },
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("zebra_print_test_button")
                    ) {
                        Icon(Icons.Outlined.Print, contentDescription = null, tint = ChromeSilver, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("DRUK TEST", color = ChromeSilver, fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onSaveConfig(currentConfigSnapshot()) },
                colors = ButtonDefaults.buttonColors(
                    containerColor = com.example.ui.theme.ButtonPrimaryBg,
                    contentColor = com.example.ui.theme.ButtonPrimaryText
                ),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("zebra_save_config_button")
            ) {
                Icon(Icons.Outlined.CheckCircle, contentDescription = null, tint = com.example.ui.theme.ButtonPrimaryText, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("ZAPISZ", color = com.example.ui.theme.ButtonPrimaryText, fontWeight = FontWeight.ExtraBold, fontSize = 12.sp)
            }
        },
        dismissButton = {
            OutlinedButton(
                onClick = onDismiss,
                border = BorderStroke(1.dp, BorderLight),
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text("ANULUJ", color = TextSecondary, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
            }
        }
    )
}
