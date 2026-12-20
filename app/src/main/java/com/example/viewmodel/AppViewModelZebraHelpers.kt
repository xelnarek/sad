package com.example.viewmodel

import com.example.data.AwbValidator
import com.example.data.BannerVisualStyle
import com.example.data.CustomLabelDesign
import com.example.data.LabelBlock
import com.example.data.LabelBlockType
import com.example.data.LabelBorderStyle
import com.example.data.LabelDensityPreset
import com.example.data.LabelFontSize
import com.example.data.LabelTemplateConfig
import com.example.data.LabelTextAlign
import com.example.data.PackageModel
import com.example.data.PrintLabelDraft
import com.example.data.ZebraDefaultTemplates
import com.example.gate.GateDispatch
import com.example.gate.GateDispatchUnitItem
import com.example.service.BarcodeSymbology
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

internal object AppViewModelZebraHelpers {

    fun detectCarrierLabel(awb: String): String = when {
        AwbValidator.isDhl(awb) -> "DHL"
        AwbValidator.isFedEx(awb) -> "FEDEX"
        else -> "KURIER"
    }

    private fun currentTimestamp(): String =
        SimpleDateFormat("dd.MM.yyyy HH:mm", Locale.getDefault()).format(Date())

    fun buildPrintDraftFromScan(
        status: ScanStatus,
        inbound: List<PackageModel>,
        history: List<PackageModel>,
        templates: List<LabelTemplateConfig>,
        activeUser: String
    ): PrintLabelDraft {
        val awb = status.awb.trim()
        val matchedPkg = inbound.find { it.awb == awb } ?: history.find { it.awb == awb }
        val defaultTpl = if (status.dest == "ZOSTAJE") {
            templates.find { it.id == "zostaje_buffer_100x150" } ?: templates.first()
        } else if (status.colliTotal > 1) {
            templates.find { it.id == "multi_colli_100x150" } ?: templates.first()
        } else {
            templates.first()
        }
        return PrintLabelDraft(
            awb = awb,
            carrier = detectCarrierLabel(awb),
            sector = status.dest.ifBlank { matchedPkg?.dest ?: "BRAK" },
            colliIndex = maxOf(1, status.colliScanned),
            colliTotal = maxOf(1, status.colliTotal.takeIf { it > 0 } ?: (matchedPkg?.colli ?: 1)),
            weightKg = matchedPkg?.weight,
            operatorName = activeUser,
            timestamp = currentTimestamp(),
            note = defaultTpl.defaultNote,
            locationSlot = defaultTpl.defaultLocationSlot,
            isPriority = defaultTpl.defaultPriority,
            isFragile = defaultTpl.defaultFragile,
            headerText = defaultTpl.headerText,
            copies = 1,
            printAllMultiColliSeries = false,
            templateId = defaultTpl.id,
            layoutStyle = defaultTpl.layoutStyle,
            barcodeType = defaultTpl.barcodeType,
            showCarrierBadge = defaultTpl.showCarrierBadge,
            showSectorBanner = defaultTpl.showSectorBanner,
            showColliBox = defaultTpl.showColliBox,
            showWeightBox = defaultTpl.showWeightBox,
            showTimestamp = defaultTpl.showTimestamp,
            useCustomRawZpl = defaultTpl.customRawZplOverride.isNotBlank(),
            rawZplOverride = defaultTpl.customRawZplOverride,
            isCustomBlockMode = defaultTpl.isCustomBlockMode,
            customDesign = defaultTpl.customDesign ?: ZebraDefaultTemplates.defaultCustomDesign()
        )
    }

    fun buildPrintDraftForPackage(
        pkg: PackageModel,
        templates: List<LabelTemplateConfig>,
        activeUser: String
    ): PrintLabelDraft {
        val defaultTpl = when {
            pkg.status == "ZOSTAJE" && (pkg.dest == "BRAK" || pkg.dest == "ZOSTAJE") ->
                templates.find { it.id == "zostaje_buffer_100x150" } ?: templates.first()
            (pkg.colli ?: 1) > 1 ->
                templates.find { it.id == "multi_colli_100x150" } ?: templates.first()
            else -> templates.first()
        }
        return PrintLabelDraft(
            awb = pkg.awb,
            carrier = detectCarrierLabel(pkg.awb),
            sector = pkg.dest.ifBlank { pkg.status },
            colliIndex = maxOf(1, pkg.scanned.takeIf { it > 0 } ?: 1),
            colliTotal = maxOf(1, pkg.colli ?: 1),
            weightKg = pkg.weight,
            operatorName = activeUser,
            timestamp = currentTimestamp(),
            note = defaultTpl.defaultNote,
            locationSlot = defaultTpl.defaultLocationSlot,
            isPriority = defaultTpl.defaultPriority,
            isFragile = defaultTpl.defaultFragile,
            headerText = defaultTpl.headerText,
            copies = 1,
            printAllMultiColliSeries = false,
            templateId = defaultTpl.id,
            layoutStyle = defaultTpl.layoutStyle,
            barcodeType = defaultTpl.barcodeType,
            showCarrierBadge = defaultTpl.showCarrierBadge,
            showSectorBanner = defaultTpl.showSectorBanner,
            showColliBox = defaultTpl.showColliBox,
            showWeightBox = defaultTpl.showWeightBox,
            showTimestamp = defaultTpl.showTimestamp,
            useCustomRawZpl = defaultTpl.customRawZplOverride.isNotBlank(),
            rawZplOverride = defaultTpl.customRawZplOverride,
            isCustomBlockMode = defaultTpl.isCustomBlockMode,
            customDesign = defaultTpl.customDesign ?: ZebraDefaultTemplates.defaultCustomDesign()
        )
    }

    fun buildManualPrintDraft(
        status: ScanStatus,
        templates: List<LabelTemplateConfig>,
        activeUser: String
    ): PrintLabelDraft {
        val defaultTpl = templates.first()
        return PrintLabelDraft(
            awb = status.awb,
            carrier = if (status.awb.isNotBlank()) detectCarrierLabel(status.awb) else "DHL",
            sector = status.dest.takeIf { it.isNotBlank() && it != "ERROR" } ?: "PATON",
            colliIndex = 1,
            colliTotal = 1,
            weightKg = null,
            operatorName = activeUser,
            timestamp = currentTimestamp(),
            note = defaultTpl.defaultNote,
            locationSlot = defaultTpl.defaultLocationSlot,
            isPriority = defaultTpl.defaultPriority,
            isFragile = defaultTpl.defaultFragile,
            headerText = defaultTpl.headerText,
            copies = 1,
            templateId = defaultTpl.id,
            layoutStyle = defaultTpl.layoutStyle,
            barcodeType = defaultTpl.barcodeType,
            showCarrierBadge = defaultTpl.showCarrierBadge,
            showSectorBanner = defaultTpl.showSectorBanner,
            showColliBox = defaultTpl.showColliBox,
            showWeightBox = defaultTpl.showWeightBox,
            showTimestamp = defaultTpl.showTimestamp,
            useCustomRawZpl = defaultTpl.customRawZplOverride.isNotBlank(),
            rawZplOverride = defaultTpl.customRawZplOverride,
            isCustomBlockMode = defaultTpl.isCustomBlockMode,
            customDesign = defaultTpl.customDesign ?: ZebraDefaultTemplates.defaultCustomDesign()
        )
    }

    fun buildPrintDraftForGate(
        code: String,
        unitType: String,
        sector: String,
        weightKg: Double?,
        note: String,
        templates: List<LabelTemplateConfig>,
        activeUser: String
    ): PrintLabelDraft {
        val defaultTpl = templates.first()
        return PrintLabelDraft(
            awb = code.trim(),
            carrier = unitType.trim().ifBlank { "GATE" },
            sector = sector.trim().ifBlank { "GATE" },
            colliIndex = 1,
            colliTotal = 1,
            weightKg = weightKg,
            operatorName = activeUser,
            timestamp = currentTimestamp(),
            note = note.trim(),
            locationSlot = sector.trim(),
            isPriority = defaultTpl.defaultPriority,
            isFragile = defaultTpl.defaultFragile,
            headerText = "GATE / E-BRAMA",
            copies = 1,
            templateId = defaultTpl.id,
            layoutStyle = defaultTpl.layoutStyle,
            barcodeType = defaultTpl.barcodeType,
            showCarrierBadge = true,
            showSectorBanner = true,
            showColliBox = false,
            showWeightBox = weightKg != null,
            showTimestamp = true,
            useCustomRawZpl = defaultTpl.customRawZplOverride.isNotBlank(),
            rawZplOverride = defaultTpl.customRawZplOverride,
            isCustomBlockMode = defaultTpl.isCustomBlockMode,
            customDesign = defaultTpl.customDesign ?: ZebraDefaultTemplates.defaultCustomDesign()
        )
    }

    fun buildPrintDraftForGateDispatch(
        dispatch: GateDispatch,
        units: List<GateDispatchUnitItem>,
        activeUser: String
    ): PrintLabelDraft {
        val codesList = units.map { item ->
            val mark = if (item.loadedAt != null) "[OK]" else "[  ]"
            "$mark ${item.unit.externalCode} (${item.unit.unitType})"
        }
        val manifestQr = buildString {
            append("GATE|WYD:${dispatch.reference}|POJ:${dispatch.vehicle}")
            if (dispatch.carrier.isNotBlank()) append("|PRZEW:${dispatch.carrier}")
            append("|SZT:${dispatch.loadedCount}/${dispatch.unitCount}|")
            append(units.joinToString(",") { it.unit.externalCode }.take(180))
        }
        val blocks = mutableListOf(
            LabelBlock(
                id = "gd_hdr",
                type = LabelBlockType.HEADER_BANNER,
                text = "ETYKIETA ZBIORCZA WYDANIA GATE",
                align = LabelTextAlign.LEFT,
                fontSize = LabelFontSize.S,
                bannerStyle = BannerVisualStyle.PLAIN_BOLD
            ),
            LabelBlock(
                id = "gd_ref",
                type = LabelBlockType.HEADER_BANNER,
                text = "{{AWB}}",
                align = LabelTextAlign.CENTER,
                fontSize = LabelFontSize.L,
                bannerStyle = BannerVisualStyle.INVERTED_SOLID
            ),
            LabelBlock(
                id = "gd_kv1",
                type = LabelBlockType.KEY_VALUE_ROW,
                text = "POJAZD / KONTENER",
                secondaryLabel = "{{SECTOR}}",
                secondaryValue = "PRZEWOŹNIK | ${dispatch.carrier.ifBlank { "---" }}"
            ),
            LabelBlock(
                id = "gd_kv2",
                type = LabelBlockType.KEY_VALUE_ROW,
                text = "ZAŁADUNEK",
                secondaryLabel = "${dispatch.loadedCount}/${dispatch.unitCount} szt.",
                secondaryValue = "STATUS | ${if (dispatch.completedAt != null) "ZAMKNIĘTE" else "AKTYWNE"}"
            ),
            LabelBlock(
                id = "gd_qr",
                type = LabelBlockType.BARCODE,
                secondaryLabel = "MANIFEST WYDANIA (QR)",
                barcodeSymbology = BarcodeSymbology.QR_CODE,
                barcodeData = manifestQr,
                barcodeModuleWidth = 4,
                align = LabelTextAlign.CENTER,
                barcodeShowHumanText = false
            )
        )
        codesList.chunked(2).take(5).forEachIndexed { idx, chunk ->
            blocks += LabelBlock(
                id = "gd_u_$idx",
                type = LabelBlockType.TEXT,
                text = chunk.joinToString("  •  "),
                align = LabelTextAlign.LEFT,
                fontSize = LabelFontSize.XS
            )
        }
        if (codesList.size > 10) {
            blocks += LabelBlock(
                id = "gd_more",
                type = LabelBlockType.TEXT,
                text = "... oraz ${codesList.size - 10} kolejnych jednostek",
                align = LabelTextAlign.LEFT,
                fontSize = LabelFontSize.XS
            )
        }
        blocks += LabelBlock(
            id = "gd_meta",
            type = LabelBlockType.TEXT,
            text = "OP: {{OPERATOR}} • {{TIME}}",
            align = LabelTextAlign.LEFT,
            fontSize = LabelFontSize.XS
        )

        val customDesign = CustomLabelDesign(
            borderStyle = LabelBorderStyle.THIN,
            marginDots = 22,
            density = LabelDensityPreset.COMPACT,
            blocks = blocks
        )
        return PrintLabelDraft(
            awb = dispatch.reference,
            carrier = "WYDANIE",
            sector = dispatch.vehicle,
            colliIndex = maxOf(1, dispatch.loadedCount),
            colliTotal = maxOf(1, dispatch.unitCount),
            weightKg = null,
            operatorName = activeUser,
            timestamp = currentTimestamp(),
            note = "Pojazd: ${dispatch.vehicle} • ${dispatch.loadedCount}/${dispatch.unitCount} jedn.",
            locationSlot = dispatch.vehicle,
            referenceCode = dispatch.reference,
            headerText = "GATE • WYDANIE ZBIORCZE",
            copies = 1,
            templateId = "custom_barcode_studio",
            isCustomBlockMode = true,
            customDesign = customDesign
        )
    }

    fun applyTemplateToDraft(
        current: PrintLabelDraft,
        template: LabelTemplateConfig
    ): PrintLabelDraft = current.copy(
        templateId = template.id,
        layoutStyle = template.layoutStyle,
        headerText = template.headerText,
        showCarrierBadge = template.showCarrierBadge,
        showSectorBanner = template.showSectorBanner,
        barcodeType = template.barcodeType,
        showColliBox = template.showColliBox,
        showWeightBox = template.showWeightBox,
        showTimestamp = template.showTimestamp,
        note = template.defaultNote.ifBlank { current.note },
        locationSlot = template.defaultLocationSlot.ifBlank { current.locationSlot },
        isPriority = template.defaultPriority,
        isFragile = template.defaultFragile,
        useCustomRawZpl = template.customRawZplOverride.isNotBlank(),
        rawZplOverride = template.customRawZplOverride,
        isCustomBlockMode = template.isCustomBlockMode,
        customDesign = template.customDesign
            ?: if (template.isCustomBlockMode) ZebraDefaultTemplates.defaultCustomDesign() else current.customDesign
    )

    fun buildBatchPackageDrafts(
        packages: List<PackageModel>,
        baseTpl: LabelTemplateConfig,
        activeUser: String,
        expandMultiColli: Boolean
    ): List<PrintLabelDraft> {
        val nowTime = currentTimestamp()
        return packages.map { pkg ->
            val totalColli = maxOf(1, pkg.colli ?: 1)
            PrintLabelDraft(
                awb = pkg.awb,
                carrier = detectCarrierLabel(pkg.awb),
                sector = pkg.dest.ifBlank { pkg.status },
                colliIndex = maxOf(1, pkg.scanned.takeIf { it > 0 } ?: 1),
                colliTotal = totalColli,
                weightKg = pkg.weight,
                operatorName = activeUser,
                timestamp = nowTime,
                note = baseTpl.defaultNote,
                locationSlot = baseTpl.defaultLocationSlot,
                headerText = baseTpl.headerText,
                copies = 1,
                printAllMultiColliSeries = expandMultiColli && totalColli > 1,
                templateId = baseTpl.id,
                layoutStyle = baseTpl.layoutStyle,
                barcodeType = baseTpl.barcodeType,
                showCarrierBadge = baseTpl.showCarrierBadge,
                showSectorBanner = baseTpl.showSectorBanner,
                showColliBox = baseTpl.showColliBox,
                showWeightBox = baseTpl.showWeightBox,
                showTimestamp = baseTpl.showTimestamp
            )
        }
    }
}
