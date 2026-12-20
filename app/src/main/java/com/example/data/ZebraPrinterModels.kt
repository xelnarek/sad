package com.example.data

import com.example.service.BarcodeSymbology
import kotlinx.serialization.Serializable

@Serializable
enum class LabelLayoutStyle(
    val label: String,
    val subtitle: String
) {
    STANDARD("STANDARD 100x150", "Zrównoważony układ kurierski"),
    EXPRESS_BOLD("WIELKI SEKTOR", "Maksymalny blok sektora z daleka"),
    PALLET_FULL("PALETA / REGAŁ", "Dodatkowe pola daty, godziny i zlecenia")
}

@Serializable
enum class LabelBarcodeType(val label: String) {
    CODE128("CODE 128"),
    QR("QR CODE"),
    DATA_MATRIX("DATA MATRIX"),
    BOTH("128 + QR"),
    CODE128_DATA_MATRIX("128 + DM")
}

@Serializable
enum class LabelBlockType(val label: String) {
    HEADER_BANNER("Baner / Nagłówek"),
    BARCODE("Kod kreskowy"),
    TEXT("Tekst / Opis"),
    KEY_VALUE_ROW("Para pól (2 kol.)"),
    DIVIDER("Linia / Pasek")
}

@Serializable
enum class LabelBorderStyle(val label: String) {
    NONE("Brak"),
    THIN("Ramka"),
    DOUBLE("Podwójna"),
    CORNERS_ONLY("Narożniki")
}

@Serializable
enum class LabelDensityPreset(
    val spacingDots: Int,
    val label: String
) {
    COMPACT(8, "Kompakt"),
    STANDARD(14, "Standard"),
    RELAXED(24, "Luźny")
}

@Serializable
enum class LabelFontSize(
    val heightDots: Int,
    val widthDots: Int,
    val previewSp: Float,
    val label: String
) {
    XS(22, 20, 8.5f, "XS"),
    S(30, 28, 10.5f, "S"),
    M(44, 40, 13.5f, "M"),
    L(72, 66, 19f, "L"),
    XL(128, 118, 28f, "XL")
}

@Serializable
enum class LabelTextAlign(
    val zplCode: String,
    val label: String
) {
    LEFT("L", "Lewo"),
    CENTER("C", "Środek"),
    RIGHT("R", "Prawo")
}

@Serializable
enum class BannerVisualStyle(val label: String) {
    INVERTED_SOLID("Czarny blok"),
    BORDERED_BOX("Ramka"),
    PLAIN_BOLD("Sam tekst")
}

enum class PrinterStatusKind {
    IDLE,
    CHECKING,
    ONLINE,
    PRINTING,
    ERROR
}

data class PrinterConnectionState(
    val status: PrinterStatusKind = PrinterStatusKind.IDLE,
    val message: String = "Drukarka gotowa do konfiguracji",
    val details: String = "",
    val lastCheckedAt: String = ""
)

@Serializable
data class LabelBlock(
    val id: String = "blk_${System.currentTimeMillis()}",
    val type: LabelBlockType = LabelBlockType.TEXT,
    val isVisible: Boolean = true,
    val text: String = "",
    val secondaryLabel: String = "",
    val secondaryValue: String = "",
    val align: LabelTextAlign = LabelTextAlign.LEFT,
    val fontSize: LabelFontSize = LabelFontSize.M,
    val bannerStyle: BannerVisualStyle = BannerVisualStyle.INVERTED_SOLID,
    val barcodeSymbology: BarcodeSymbology = BarcodeSymbology.CODE_128,
    val barcodeData: String = "{{AWB}}",
    val barcodeHeightDots: Int = 110,
    val barcodeModuleWidth: Int = 2,
    val barcodeShowHumanText: Boolean = true,
    val barcodeBearerFrame: Boolean = false,
    val dividerThicknessDots: Int = 3,
    val isHazardStrip: Boolean = false
)

@Serializable
data class CustomLabelDesign(
    val borderStyle: LabelBorderStyle = LabelBorderStyle.THIN,
    val marginDots: Int = 24,
    val density: LabelDensityPreset = LabelDensityPreset.STANDARD,
    val showGridInPreview: Boolean = false,
    val blocks: List<LabelBlock> = emptyList()
)

@Serializable
data class ZebraPrinterProfile(
    val id: String = "zm600_main",
    val name: String = "Zebra ZM600 (Główna)",
    val ipAddress: String = "192.168.1.50",
    val port: Int = 9100
)

@Serializable
data class ZebraPrinterConfig(
    val activeProfileId: String = "zm600_main",
    val printerName: String = "Zebra ZM600 (203 DPI)",
    val ipAddress: String = "192.168.1.50",
    val port: Int = 9100,
    val labelWidthMm: Int = 100,
    val labelHeightMm: Int = 150,
    val dpi: Int = 203,
    val darkness: Int = 18,
    val printSpeed: Int = 4,
    val offsetX: Int = 0,
    val offsetY: Int = 0,
    val invertOrientation: Boolean = false,
    val useUtf8Polish: Boolean = true,
    val profiles: List<ZebraPrinterProfile> = listOf(
        ZebraPrinterProfile(
            id = "zm600_main",
            name = "Zebra ZM600 (Główna)",
            ipAddress = "192.168.1.50",
            port = 9100
        )
    )
)

@Serializable
data class LabelTemplateConfig(
    val id: String = "std_100x150",
    val name: String = "Standard Sektor 100×150",
    val isBuiltIn: Boolean = false,
    val layoutStyle: LabelLayoutStyle = LabelLayoutStyle.STANDARD,
    val headerText: String = "KAPIKLUSKA WMS",
    val showCarrierBadge: Boolean = true,
    val showSectorBanner: Boolean = true,
    val barcodeType: LabelBarcodeType = LabelBarcodeType.BOTH,
    val showColliBox: Boolean = true,
    val showWeightBox: Boolean = true,
    val showTimestamp: Boolean = true,
    val defaultNote: String = "",
    val defaultLocationSlot: String = "",
    val defaultPriority: Boolean = false,
    val defaultFragile: Boolean = false,
    val sectorBannerScale: Float = 1.0f,
    val customRawZplOverride: String = "",
    val isCustomBlockMode: Boolean = false,
    val customDesign: CustomLabelDesign? = null
)

data class PrintLabelDraft(
    val awb: String = "",
    val carrier: String = "DHL",
    val sector: String = "PATON",
    val colliIndex: Int = 1,
    val colliTotal: Int = 1,
    val weightKg: Double? = null,
    val operatorName: String = "OPERATOR",
    val timestamp: String = "",
    val note: String = "",
    val locationSlot: String = "",
    val referenceCode: String = "",
    val isPriority: Boolean = false,
    val isFragile: Boolean = false,
    val headerText: String = "KAPIKLUSKA WMS",
    val copies: Int = 1,
    val printAllMultiColliSeries: Boolean = false,
    val templateId: String = "std_100x150",
    val layoutStyle: LabelLayoutStyle = LabelLayoutStyle.STANDARD,
    val barcodeType: LabelBarcodeType = LabelBarcodeType.BOTH,
    val showCarrierBadge: Boolean = true,
    val showSectorBanner: Boolean = true,
    val showColliBox: Boolean = true,
    val showWeightBox: Boolean = true,
    val showTimestamp: Boolean = true,
    val useCustomRawZpl: Boolean = false,
    val rawZplOverride: String = "",
    val isCustomBlockMode: Boolean = false,
    val customDesign: CustomLabelDesign = ZebraDefaultTemplates.defaultCustomDesign(),
    val serialEnabled: Boolean = false,
    val serialStart: Int = 1,
    val serialStep: Int = 1,
    val serialCount: Int = 1,
    val serialPadDigits: Int = 4
)

object ZebraDefaultTemplates {
    fun defaultCustomDesign(): CustomLabelDesign = CustomLabelDesign(
        borderStyle = LabelBorderStyle.THIN,
        marginDots = 24,
        density = LabelDensityPreset.STANDARD,
        showGridInPreview = false,
        blocks = listOf(
            LabelBlock(
                id = "blk_hdr",
                type = LabelBlockType.HEADER_BANNER,
                text = "{{HEADER}}",
                align = LabelTextAlign.CENTER,
                fontSize = LabelFontSize.M,
                bannerStyle = BannerVisualStyle.BORDERED_BOX
            ),
            LabelBlock(
                id = "blk_sec",
                type = LabelBlockType.HEADER_BANNER,
                text = "{{SECTOR}}",
                align = LabelTextAlign.CENTER,
                fontSize = LabelFontSize.XL,
                bannerStyle = BannerVisualStyle.INVERTED_SOLID
            ),
            LabelBlock(
                id = "blk_bc1",
                type = LabelBlockType.BARCODE,
                secondaryLabel = "KOD PRZESYŁKI / INDEKS",
                barcodeSymbology = BarcodeSymbology.CODE_128,
                barcodeData = "{{AWB}}",
                barcodeHeightDots = 120,
                barcodeModuleWidth = 2,
                barcodeShowHumanText = true
            ),
            LabelBlock(
                id = "blk_kv",
                type = LabelBlockType.KEY_VALUE_ROW,
                text = "SZTUKI (COLLI)",
                secondaryLabel = "{{COLLI}}",
                secondaryValue = "WAGA | {{WEIGHT}}",
                fontSize = LabelFontSize.M
            ),
            LabelBlock(
                id = "blk_bc2",
                type = LabelBlockType.BARCODE,
                secondaryLabel = "KOD SZYBKIEGO SKANU 2D",
                barcodeSymbology = BarcodeSymbology.QR_CODE,
                barcodeData = "{{AWB}}",
                barcodeHeightDots = 120,
                barcodeModuleWidth = 4,
                align = LabelTextAlign.CENTER,
                barcodeShowHumanText = false
            ),
            LabelBlock(
                id = "blk_dt",
                type = LabelBlockType.TEXT,
                text = "DATA: {{TIME}} • OP: {{OPERATOR}}",
                align = LabelTextAlign.LEFT,
                fontSize = LabelFontSize.XS
            )
        )
    )

    fun buildCustomFromClassicDraft(draft: PrintLabelDraft): CustomLabelDesign {
        val blocks = mutableListOf<LabelBlock>()
        if (draft.headerText.isNotBlank()) {
            blocks += LabelBlock(
                id = "conv_hdr",
                type = LabelBlockType.HEADER_BANNER,
                text = "{{HEADER}} • {{CARRIER}}",
                align = LabelTextAlign.CENTER,
                fontSize = LabelFontSize.S,
                bannerStyle = BannerVisualStyle.BORDERED_BOX
            )
        }
        if (draft.showSectorBanner) {
            blocks += LabelBlock(
                id = "conv_sec",
                type = LabelBlockType.HEADER_BANNER,
                text = "{{SECTOR}}",
                align = LabelTextAlign.CENTER,
                fontSize = LabelFontSize.XL,
                bannerStyle = BannerVisualStyle.INVERTED_SOLID
            )
        }
        blocks += LabelBlock(
            id = "conv_bc1",
            type = LabelBlockType.BARCODE,
            secondaryLabel = "NUMER PRZESYŁKI AWB",
            barcodeSymbology = when (draft.barcodeType) {
                LabelBarcodeType.QR -> BarcodeSymbology.QR_CODE
                LabelBarcodeType.DATA_MATRIX -> BarcodeSymbology.DATA_MATRIX
                else -> BarcodeSymbology.CODE_128
            },
            barcodeData = "{{AWB}}",
            barcodeHeightDots = 125,
            barcodeModuleWidth = 2,
            barcodeShowHumanText = true
        )
        if (draft.barcodeType == LabelBarcodeType.BOTH) {
            blocks += LabelBlock(
                id = "conv_qr",
                type = LabelBlockType.BARCODE,
                secondaryLabel = "QR PRZESYŁKI",
                barcodeSymbology = BarcodeSymbology.QR_CODE,
                barcodeData = "{{AWB}}",
                barcodeHeightDots = 120,
                barcodeModuleWidth = 4,
                align = LabelTextAlign.CENTER,
                barcodeShowHumanText = false
            )
        } else if (draft.barcodeType == LabelBarcodeType.CODE128_DATA_MATRIX) {
            blocks += LabelBlock(
                id = "conv_dm",
                type = LabelBlockType.BARCODE,
                secondaryLabel = "DATA MATRIX PRZESYŁKI",
                barcodeSymbology = BarcodeSymbology.DATA_MATRIX,
                barcodeData = "{{AWB}}",
                barcodeHeightDots = 110,
                barcodeModuleWidth = 5,
                align = LabelTextAlign.CENTER,
                barcodeShowHumanText = false
            )
        }
        if (draft.showColliBox || draft.showWeightBox) {
            blocks += LabelBlock(
                id = "conv_kv",
                type = LabelBlockType.KEY_VALUE_ROW,
                text = "COLLI / SZTUKI",
                secondaryLabel = "{{COLLI}}",
                secondaryValue = "WAGA | {{WEIGHT}}",
                fontSize = LabelFontSize.M
            )
        }
        if (draft.note.isNotBlank()) {
            blocks += LabelBlock(
                id = "conv_note",
                type = LabelBlockType.TEXT,
                text = "UWAGI: {{NOTE}}",
                align = LabelTextAlign.LEFT,
                fontSize = LabelFontSize.S
            )
        }
        blocks += LabelBlock(
            id = "conv_meta",
            type = LabelBlockType.TEXT,
            text = "OP: {{OPERATOR}} • {{TIME}}",
            align = LabelTextAlign.LEFT,
            fontSize = LabelFontSize.XS
        )
        return CustomLabelDesign(
            borderStyle = LabelBorderStyle.THIN,
            marginDots = 24,
            density = LabelDensityPreset.STANDARD,
            blocks = blocks
        )
    }

    val builtInTemplates: List<LabelTemplateConfig> = listOf(
        LabelTemplateConfig(
            id = "std_100x150",
            name = "Standard Sektor 100×150",
            isBuiltIn = true,
            layoutStyle = LabelLayoutStyle.STANDARD,
            headerText = "KAPIKLUSKA WMS",
            barcodeType = LabelBarcodeType.BOTH
        ),
        LabelTemplateConfig(
            id = "zostaje_buffer_100x150",
            name = "Bufor ZOSTAJE (Wielki napis)",
            isBuiltIn = true,
            layoutStyle = LabelLayoutStyle.EXPRESS_BOLD,
            headerText = "BUFOR MAGAZYNOWY",
            barcodeType = LabelBarcodeType.BOTH,
            defaultPriority = true
        ),
        LabelTemplateConfig(
            id = "multi_colli_100x150",
            name = "Wielopaczkowa (Multi-Colli)",
            isBuiltIn = true,
            layoutStyle = LabelLayoutStyle.PALLET_FULL,
            headerText = "PRZESYŁKA WIELOCZĘŚCIOWA",
            barcodeType = LabelBarcodeType.CODE128_DATA_MATRIX
        ),
        LabelTemplateConfig(
            id = "custom_barcode_studio",
            name = "Kreator Własnych Kodów",
            isBuiltIn = true,
            layoutStyle = LabelLayoutStyle.STANDARD,
            headerText = "KAPIKLUSKA STUDIO",
            isCustomBlockMode = true,
            customDesign = defaultCustomDesign()
        )
    )
}
