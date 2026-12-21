package com.example.ui

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.AdminPanelSettings
import androidx.compose.material.icons.outlined.CheckBox
import androidx.compose.material.icons.outlined.CheckBoxOutlineBlank
import androidx.compose.material.icons.outlined.Checklist
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.Print
import androidx.compose.material.icons.outlined.Scale
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.SelectAll
import androidx.compose.material.icons.outlined.Warning
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.AwbValidator
import com.example.data.PackageModel
import com.example.ui.components.uhdGlassSurface
import com.example.ui.theme.*
import com.example.util.WarehouseFormatters
import com.example.viewmodel.AppViewModel
import java.util.Locale

private val DB_STATUS_OPTIONS = listOf("ZOSTAJE", "OCZEKIWANIE", "WYDANE")
private val DB_SECTOR_OPTIONS = listOf("BRAK", "PATON", "B25", "B10", "WC")
private val DB_VALID_DESTS = setOf("PATON", "B25", "B10", "WC", "ZOSTAJE")

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun DatabaseTab(viewModel: AppViewModel) {
    var searchQuery by remember { mutableStateOf("") }
    var selectedTab by remember { mutableIntStateOf(0) } // 0: Inbound, 1: History
    var selectedSectorFilter by remember { mutableStateOf("WSZYSTKIE") }
    var showClearConfirm by remember { mutableStateOf(false) }
    var showBatchPrintConfirm by remember { mutableStateOf(false) }
    var expandBatchMultiColli by remember { mutableStateOf(true) }
    var isSelectionMode by remember { mutableStateOf(false) }
    var selectedIds by remember { mutableStateOf(setOf<String>()) }
    var showBulkDeleteConfirm by remember { mutableStateOf(false) }
    var activeDetailPkg by remember { mutableStateOf<PackageModel?>(null) }
    var activeTrackingPkg by remember { mutableStateOf<PackageModel?>(null) }

    val context = LocalContext.current
    val inboundPackages by viewModel.inboundPackages.collectAsStateWithLifecycle()
    val historyPackages by viewModel.historyPackages.collectAsStateWithLifecycle()
    val zebraConfig by viewModel.zebraConfig.collectAsStateWithLifecycle()
    val isAdmin by viewModel.isAdminState.collectAsStateWithLifecycle()
    val hasAdminAccess = isAdmin || viewModel.isAdmin()

    val currentList = if (selectedTab == 0) inboundPackages else historyPackages
    val filteredList = remember(currentList, searchQuery, selectedSectorFilter) {
        val q = searchQuery.trim()
        currentList.filter {
            val matchesQuery = q.isEmpty() ||
                it.awb.contains(q, ignoreCase = true) ||
                it.dest.contains(q, ignoreCase = true) ||
                it.status.contains(q, ignoreCase = true) ||
                it.source.contains(q, ignoreCase = true) ||
                it.dateIn.contains(q, ignoreCase = true)
            val matchesSector = when (selectedSectorFilter) {
                "WSZYSTKIE" -> true
                "DHL" -> WarehouseFormatters.normalizeCarrier(awb = it.awb) == WarehouseFormatters.CARRIER_DHL
                "FEDEX" -> WarehouseFormatters.normalizeCarrier(awb = it.awb) == WarehouseFormatters.CARRIER_FEDEX
                "INNE" -> WarehouseFormatters.normalizeCarrier(awb = it.awb) == WarehouseFormatters.CARRIER_OTHER
                "OCZEKIWANIE" -> it.status == "OCZEKIWANIE"
                "WYMAGA POTWIERDZENIA" -> it.status == "WYMAGA POTWIERDZENIA"
                "ZOSTAJE" -> it.dest == "ZOSTAJE" || it.status == "ZOSTAJE"
                else -> it.dest == selectedSectorFilter
            }
            matchesQuery && matchesSector
        }
    }

    val (totalInboundWeight, totalInboundColli) = remember(inboundPackages) {
        var weight = 0.0
        var colli = 0
        for (pkg in inboundPackages) {
            weight += pkg.weight ?: 0.0
            colli += pkg.colli ?: 1
        }
        weight to colli
    }
    val (totalHistoryWeight, totalHistoryColli) = remember(historyPackages) {
        var weight = 0.0
        var colli = 0
        for (pkg in historyPackages) {
            weight += pkg.weight ?: 0.0
            colli += pkg.colli ?: 1
        }
        weight to colli
    }
    val filteredColli = remember(filteredList) { filteredList.sumOf { it.colli ?: 1 } }

    val stats = remember(currentList) {
        var dhl = 0
        var fedex = 0
        var otherCarrier = 0
        var paton = 0
        var b25 = 0
        var b10 = 0
        var wc = 0
        var zostaje = 0
        var oczekiwanie = 0
        var review = 0
        for (pkg in currentList) {
            when (WarehouseFormatters.normalizeCarrier(awb = pkg.awb)) {
                WarehouseFormatters.CARRIER_DHL -> dhl++
                WarehouseFormatters.CARRIER_FEDEX -> fedex++
                else -> otherCarrier++
            }
            when (pkg.dest) {
                "PATON" -> paton++
                "B25" -> b25++
                "B10" -> b10++
                "WC" -> wc++
            }
            if (pkg.dest == "ZOSTAJE" || pkg.status == "ZOSTAJE") zostaje++
            if (pkg.status == "OCZEKIWANIE") oczekiwanie++
            if (pkg.status == "WYMAGA POTWIERDZENIA") review++
        }
        intArrayOf(dhl, fedex, otherCarrier, paton, b25, b10, wc, zostaje, oczekiwanie, review)
    }
    val dhlCount = stats[0]
    val fedexCount = stats[1]
    val otherCarrierCount = stats[2]
    val patonCount = stats[3]
    val b25Count = stats[4]
    val b10Count = stats[5]
    val wcCount = stats[6]
    val zostajeCount = stats[7]
    val oczekiwanieCount = stats[8]
    val reviewCount = stats[9]

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .imePadding(),
        contentPadding = PaddingValues(start = 10.dp, end = 10.dp, top = 8.dp, bottom = 28.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        item(key = "db_header") {
            // Header Card
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 10.dp)
                    .uhdGlassSurface(
                        shape = RoundedCornerShape(16.dp),
                        accentColor = SegmentViolet
                    )
            ) {
                Column(modifier = Modifier.padding(13.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .background(SegmentViolet, CircleShape)
                            )
                            Text(
                                "REJESTR BAZY PRZESYŁEK",
                                color = TextPrimary,
                                fontFamily = SpaceGroteskFontFamily,
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 0.4.sp
                            )
                        }
                        if (hasAdminAccess) {
                            Box(
                                modifier = Modifier
                                    .background(SegmentViolet.copy(alpha = 0.14f), RoundedCornerShape(6.dp))
                                    .border(1.dp, SegmentViolet.copy(alpha = 0.55f), RoundedCornerShape(6.dp))
                                    .padding(horizontal = 7.dp, vertical = 3.dp)
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Icon(Icons.Outlined.AdminPanelSettings, contentDescription = null, tint = SegmentViolet, modifier = Modifier.size(11.dp))
                                    Text("PEŁNY DOSTĘP", color = ChromePlatinum, fontSize = 9.5.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .background(SurfaceInput, RoundedCornerShape(10.dp))
                                .border(1.dp, SegmentViolet.copy(alpha = 0.35f), RoundedCornerShape(10.dp))
                                .padding(horizontal = 10.dp, vertical = 8.dp)
                        ) {
                            Column {
                                Text("W BUFORZE", color = TextMuted, fontSize = 9.5.sp, fontWeight = FontWeight.Bold)
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    WarehouseFormatters.formatPolishPackageCount(inboundPackages.size),
                                    color = SegmentViolet,
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1
                                )
                                Text(
                                    "$totalInboundColli colli • ${WarehouseFormatters.formatCleanWeightKg(totalInboundWeight)}",
                                    color = TextSecondary,
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .background(SurfaceInput, RoundedCornerShape(10.dp))
                                .border(1.dp, SegmentEmerald.copy(alpha = 0.35f), RoundedCornerShape(10.dp))
                                .padding(horizontal = 10.dp, vertical = 8.dp)
                        ) {
                            Column {
                                Text("WYDANE DZISIAJ", color = TextMuted, fontSize = 9.5.sp, fontWeight = FontWeight.Bold)
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    WarehouseFormatters.formatPolishPackageCount(historyPackages.size),
                                    color = SegmentEmerald,
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1
                                )
                                Text(
                                    "$totalHistoryColli colli • ${WarehouseFormatters.formatCleanWeightKg(totalHistoryWeight)}",
                                    color = TextSecondary,
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }

        item(key = "db_search") {
            // Crisp Search Bar
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .uhdGlassSurface(
                        shape = RoundedCornerShape(24.dp),
                        accentColor = if (searchQuery.isNotBlank()) SegmentViolet else BorderDark,
                        highlighted = searchQuery.isNotBlank()
                    )
                    .padding(horizontal = 14.dp),
                contentAlignment = Alignment.CenterStart
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        Icons.Outlined.Search,
                        contentDescription = "Szukaj",
                        tint = if (searchQuery.isNotBlank()) TextPrimary else TextMuted,
                        modifier = Modifier.size(18.dp)
                    )
                    Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                        if (searchQuery.isEmpty()) {
                            Text(
                                "Szukaj po AWB, sektorze, statusie lub dacie...",
                                color = TextMuted,
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        BasicTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            singleLine = true,
                            textStyle = TextStyle(
                                color = TextPrimary,
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = JetBrainsMonoFontFamily
                            ),
                            cursorBrush = SolidColor(TextPrimary),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    if (searchQuery.isNotBlank()) {
                        IconButton(
                            onClick = { searchQuery = "" },
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(Icons.Outlined.Close, contentDescription = "Wyczyść", tint = TextSecondary, modifier = Modifier.size(16.dp))
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))
        }

        item(key = "db_filters") {
            // Sector & Carrier Filter Chips (FlowRow - full visibility without horizontal scroll)
            Column(modifier = Modifier.fillMaxWidth()) {
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    val filterChips = buildList {
                        add(Triple("WSZYSTKIE", "WSZYSTKIE", currentList.size))
                        if (reviewCount > 0) add(Triple("WYMAGA POTWIERDZENIA", "DO WERYF.", reviewCount))
                        add(Triple("DHL", "DHL", dhlCount))
                        add(Triple("FEDEX", "FEDEX", fedexCount))
                        add(Triple("INNE", "INNE", otherCarrierCount))
                        add(Triple("PATON", "PATON", patonCount))
                        add(Triple("B25", "B25", b25Count))
                        add(Triple("B10", "B10", b10Count))
                        add(Triple("WC", "WC", wcCount))
                        add(Triple("ZOSTAJE", "ZOSTAJE", zostajeCount))
                        add(Triple("OCZEKIWANIE", "OCZEKIWANIE", oczekiwanieCount))
                    }

                    filterChips.forEach { (filterKey, label, count) ->
                        val isSelected = selectedSectorFilter == filterKey
                        val isWarningFilter = filterKey == "WYMAGA POTWIERDZENIA"
                        val chipAccent = when (filterKey) {
                            "DHL" -> CarrierDhlYellow
                            "FEDEX" -> CarrierFedExPurple
                            "PATON" -> NeonPaton
                            "B25" -> NeonB25
                            "B10" -> NeonB10
                            "WC" -> NeonWc
                            "ZOSTAJE" -> NeonZostaje
                            "OCZEKIWANIE" -> SegmentAmber
                            "WYMAGA POTWIERDZENIA" -> MicroStatusWarning
                            else -> SteelAccent
                        }

                        val chipBg = when {
                            isSelected -> chipAccent.copy(alpha = 0.16f)
                            isWarningFilter -> SurfaceDark
                            else -> SurfaceDark
                        }
                        val chipBorder = when {
                            isSelected -> chipAccent.copy(alpha = 0.85f)
                            isWarningFilter -> MicroStatusWarning.copy(alpha = 0.55f)
                            else -> BorderDark
                        }
                        val chipLabelColor = when {
                            isSelected -> TextPrimary
                            isWarningFilter -> MicroStatusWarning
                            else -> TextSecondary
                        }
                        val chipBadgeBg = if (isSelected) chipAccent.copy(alpha = 0.22f) else SurfaceInput

                        Box(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .heightIn(min = 42.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(chipBg)
                                .border(
                                    BorderStroke(if (isSelected) 1.2.dp else 1.dp, chipBorder),
                                    RoundedCornerShape(10.dp)
                                )
                                .clickable { selectedSectorFilter = filterKey }
                                .testTag("db_filter_${filterKey.lowercase().replace(" ", "_")}")
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                if (filterKey != "WSZYSTKIE") {
                                    Box(
                                        modifier = Modifier
                                            .size(6.dp)
                                            .background(chipAccent, CircleShape)
                                    )
                                }
                                Text(
                                    text = label,
                                    color = chipLabelColor,
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Box(
                                    modifier = Modifier
                                        .background(chipBadgeBg, CircleShape)
                                        .padding(horizontal = 6.dp, vertical = 1.5.dp)
                                ) {
                                    Text(
                                        text = "$count",
                                        color = if (isSelected) chipAccent else TextSecondary,
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))
        }

        item(key = "db_subtabs") {
            // Segmented Sub-Tab Switcher (2-line crisp layout, >= 48dp touch height)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 52.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(SurfaceDark)
                    .border(BorderStroke(1.dp, BorderDark), RoundedCornerShape(12.dp))
                    .padding(3.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                val inboundBg = if (selectedTab == 0) SurfaceDarkElevated else Color.Transparent
                val inboundBorder = if (selectedTab == 0) SegmentViolet.copy(alpha = 0.72f) else Color.Transparent
                val inboundTitleColor = if (selectedTab == 0) TextPrimary else TextMuted
                val inboundSubColor = if (selectedTab == 0) SegmentViolet else TextMuted
                val historyBg = if (selectedTab == 1) SurfaceDarkElevated else Color.Transparent
                val historyBorder = if (selectedTab == 1) SegmentEmerald.copy(alpha = 0.72f) else Color.Transparent
                val historyTitleColor = if (selectedTab == 1) TextPrimary else TextMuted
                val historySubColor = if (selectedTab == 1) SegmentEmerald else TextMuted

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(9.dp))
                        .background(inboundBg)
                        .border(
                            BorderStroke(1.dp, inboundBorder),
                            RoundedCornerShape(9.dp)
                        )
                        .clickable { selectedTab = 0 }
                        .testTag("db_subtab_inbound")
                        .padding(horizontal = 6.dp, vertical = 5.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            "DO ROZDZIELENIA",
                            fontWeight = FontWeight.Bold,
                            fontSize = 10.5.sp,
                            color = inboundTitleColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            "${WarehouseFormatters.formatPolishPackageCount(inboundPackages.size)} • $totalInboundColli colli",
                            fontFamily = JetBrainsMonoFontFamily,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 9.5.sp,
                            color = inboundSubColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(9.dp))
                        .background(historyBg)
                        .border(
                            BorderStroke(1.dp, historyBorder),
                            RoundedCornerShape(9.dp)
                        )
                        .clickable { selectedTab = 1 }
                        .testTag("db_subtab_history")
                        .padding(horizontal = 6.dp, vertical = 5.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            "HISTORIA WYDANYCH",
                            fontWeight = FontWeight.Bold,
                            fontSize = 10.5.sp,
                            color = historyTitleColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            "${WarehouseFormatters.formatPolishPackageCount(historyPackages.size)} • $totalHistoryColli colli",
                            fontFamily = JetBrainsMonoFontFamily,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 9.5.sp,
                            color = historySubColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))
        }

        // Admin Copy Packages Bar
        if (hasAdminAccess) {
            item(key = "db_admin_copy") {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 8.dp)
                        .uhdGlassSurface(
                            shape = RoundedCornerShape(14.dp),
                            accentColor = SegmentViolet
                        )
                ) {
                    Column(modifier = Modifier.padding(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                Icon(Icons.Outlined.AdminPanelSettings, contentDescription = null, tint = SegmentViolet, modifier = Modifier.size(13.dp))
                                Text(
                                    "KOPIOWANIE AWB DLA ADMINISTRATORA",
                                    color = ChromeSilver,
                                    fontFamily = SpaceGroteskFontFamily,
                                    fontSize = 9.5.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Text(
                                "${filteredList.size} przesyłek ($filteredColli szt)",
                                color = TextSecondary,
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Button(
                                onClick = {
                                    viewModel.copyAwbListToClipboard(context, filteredList, includeDetails = false)
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = SurfaceDarkElevated),
                                border = BorderStroke(1.dp, SegmentViolet.copy(alpha = 0.72f)),
                                modifier = Modifier.weight(1.3f).heightIn(min = 48.dp),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Icon(Icons.Outlined.ContentCopy, "Kopiuj", tint = SegmentViolet, modifier = Modifier.size(13.dp))
                                Spacer(modifier = Modifier.width(5.dp))
                                Text("KOPIUJ NUMERY (${filteredList.size})", color = TextPrimary, fontSize = 9.5.sp, fontWeight = FontWeight.Bold)
                            }

                            Button(
                                onClick = {
                                    viewModel.copyAwbListToClipboard(context, filteredList, includeDetails = true)
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = SurfaceDark),
                                border = BorderStroke(1.dp, BorderLight),
                                modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 4.dp),
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Text("+ SEKTORY", color = ChromeSilver, fontSize = 9.5.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }

        item(key = "db_actions") {
            // Export & Action Row (48dp touch targets)
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = { viewModel.copyReportToClipboard(context) },
                        colors = ButtonDefaults.buttonColors(containerColor = SurfaceVariantDark),
                        border = BorderStroke(1.dp, BorderLight),
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Icon(Icons.Outlined.Description, contentDescription = null, tint = SegmentCoral, modifier = Modifier.size(14.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("RAPORT", color = TextPrimary, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    }

                    if (filteredList.isNotEmpty()) {
                        Button(
                            onClick = {
                                if (isSelectionMode) {
                                    isSelectionMode = false
                                    selectedIds = emptySet()
                                } else {
                                    isSelectionMode = true
                                }
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (isSelectionMode) SegmentViolet else SurfaceVariantDark
                            ),
                            border = BorderStroke(
                                1.dp,
                                if (isSelectionMode) SegmentViolet else BorderLight
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("db_bulk_select_toggle"),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Icon(
                                Icons.Outlined.Checklist,
                                contentDescription = "Tryb zaznaczania zbiorczego",
                                tint = if (isSelectionMode) OnNeonInk else SegmentViolet,
                                modifier = Modifier.size(15.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = if (isSelectionMode) "GOTOWE" else "ZAZNACZ",
                                color = if (isSelectionMode) OnNeonInk else TextPrimary,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                        }

                        Button(
                            onClick = { showBatchPrintConfirm = true },
                            colors = ButtonDefaults.buttonColors(containerColor = ButtonPrimaryBg, contentColor = ButtonPrimaryText),
                            modifier = Modifier.weight(1.15f).heightIn(min = 48.dp),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Icon(Icons.Outlined.Print, contentDescription = "Drukuj serię etykiet", tint = ButtonPrimaryText, modifier = Modifier.size(15.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("DRUK (${filteredList.size})", color = ButtonPrimaryText, fontSize = 10.sp, fontWeight = FontWeight.ExtraBold)
                        }
                    }

                    if (hasAdminAccess) {
                        Button(
                            onClick = { showClearConfirm = true },
                            colors = ButtonDefaults.buttonColors(containerColor = SurfaceDark),
                            border = BorderStroke(1.dp, MicroStatusError.copy(alpha = 0.7f)),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("db_clear_all_button"),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Icon(Icons.Outlined.Warning, contentDescription = null, tint = MicroStatusError, modifier = Modifier.size(14.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("WYCZYŚĆ", color = MicroStatusError, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }

                if (isSelectionMode) {
                    val visibleIds = remember(filteredList) { filteredList.map { it.id }.toSet() }
                    val selectedVisibleCount = selectedIds.count { it in visibleIds }
                    val allVisibleSelected = visibleIds.isNotEmpty() && selectedVisibleCount == visibleIds.size
                    var bulkSectorExpanded by remember { mutableStateOf(false) }
                    var bulkStatusExpanded by remember { mutableStateOf(false) }

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .uhdGlassSurface(
                                shape = RoundedCornerShape(12.dp),
                                accentColor = SegmentViolet,
                                highlighted = selectedIds.isNotEmpty()
                            )
                            .padding(horizontal = 10.dp, vertical = 8.dp)
                            .testTag("db_bulk_action_bar"),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "ZAZNACZONO: ${selectedIds.size} SZT.",
                                color = SegmentViolet,
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                            OutlinedButton(
                                onClick = {
                                    selectedIds = if (allVisibleSelected) {
                                        selectedIds - visibleIds
                                    } else {
                                        selectedIds + visibleIds
                                    }
                                },
                                border = BorderStroke(1.dp, SegmentViolet.copy(alpha = 0.65f)),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("db_bulk_select_all")
                            ) {
                                Icon(Icons.Outlined.SelectAll, contentDescription = null, tint = SegmentViolet, modifier = Modifier.size(14.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    text = if (allVisibleSelected) "ODZNACZ WIDOCZNE" else "ZAZNACZ WIDOCZNE",
                                    color = ChromePlatinum,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }

                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Box {
                                Button(
                                    enabled = selectedIds.isNotEmpty(),
                                    onClick = { bulkSectorExpanded = true },
                                    colors = ButtonDefaults.buttonColors(containerColor = SurfaceDarkElevated),
                                    border = BorderStroke(1.dp, SegmentCyan.copy(alpha = 0.6f)),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("db_bulk_sector_btn")
                                ) {
                                    Text("ZMIEŃ SEKTOR", color = SegmentCyan, fontSize = 10.sp, fontWeight = FontWeight.ExtraBold)
                                }
                                DropdownMenu(
                                    expanded = bulkSectorExpanded,
                                    onDismissRequest = { bulkSectorExpanded = false },
                                    containerColor = SurfaceDark,
                                    border = androidx.compose.foundation.BorderStroke(1.dp, BorderDark)
                                ) {
                                    DB_SECTOR_OPTIONS.forEach { sector ->
                                        DropdownMenuItem(
                                            text = { Text("Sektor: $sector", fontWeight = FontWeight.Bold) },
                                            onClick = {
                                                viewModel.bulkUpdatePackages(selectedIds, newDest = sector)
                                                bulkSectorExpanded = false
                                                selectedIds = emptySet()
                                            }
                                        )
                                    }
                                }
                            }

                            Box {
                                Button(
                                    enabled = selectedIds.isNotEmpty(),
                                    onClick = { bulkStatusExpanded = true },
                                    colors = ButtonDefaults.buttonColors(containerColor = SurfaceDarkElevated),
                                    border = BorderStroke(1.dp, SegmentEmerald.copy(alpha = 0.6f)),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("db_bulk_status_btn")
                                ) {
                                    Text("ZMIEŃ STATUS", color = SegmentEmerald, fontSize = 10.sp, fontWeight = FontWeight.ExtraBold)
                                }
                                DropdownMenu(
                                    expanded = bulkStatusExpanded,
                                    onDismissRequest = { bulkStatusExpanded = false },
                                    containerColor = SurfaceDark,
                                    border = androidx.compose.foundation.BorderStroke(1.dp, BorderDark)
                                ) {
                                    DB_STATUS_OPTIONS.forEach { status ->
                                        DropdownMenuItem(
                                            text = { Text("Status: $status", fontWeight = FontWeight.Bold) },
                                            onClick = {
                                                viewModel.bulkUpdatePackages(selectedIds, newStatus = status)
                                                bulkStatusExpanded = false
                                                selectedIds = emptySet()
                                            }
                                        )
                                    }
                                }
                            }

                            if (hasAdminAccess) {
                                Button(
                                    enabled = selectedIds.isNotEmpty(),
                                    onClick = { showBulkDeleteConfirm = true },
                                    colors = ButtonDefaults.buttonColors(containerColor = MicroStatusError.copy(alpha = 0.16f)),
                                    border = BorderStroke(1.dp, MicroStatusError.copy(alpha = 0.7f)),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("db_bulk_delete_btn")
                                ) {
                                    Icon(Icons.Outlined.Delete, contentDescription = null, tint = MicroStatusError, modifier = Modifier.size(14.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("USUŃ (${selectedIds.size})", color = MicroStatusError, fontSize = 10.sp, fontWeight = FontWeight.ExtraBold)
                                }
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))
        }

        if (filteredList.isEmpty()) {
            item(key = "db_empty_state") {
                val hasActiveFilters = searchQuery.isNotBlank() || selectedSectorFilter != "WSZYSTKIE"
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 8.dp)
                        .uhdGlassSurface(
                            shape = RoundedCornerShape(14.dp),
                            accentColor = BorderDark
                        )
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = if (hasActiveFilters) Icons.Outlined.Search else Icons.Outlined.Inventory2,
                            contentDescription = null,
                            tint = TextMuted,
                            modifier = Modifier.size(28.dp)
                        )
                        Text(
                            text = if (hasActiveFilters) "Brak przesyłek pasujących do filtrów" else "Brak przesyłek w wybranym widoku",
                            color = TextSecondary,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = if (hasActiveFilters) "Zmień zapytanie lub zresetuj aktywne filtry." else "Dodaj lub zeskanuj pierwszą paczkę, aby zobaczyć ją na liście.",
                            color = TextMuted,
                            fontSize = 11.sp
                        )
                        if (hasActiveFilters) {
                            OutlinedButton(
                                onClick = {
                                    searchQuery = ""
                                    selectedSectorFilter = "WSZYSTKIE"
                                },
                                border = BorderStroke(1.dp, BorderLight),
                                modifier = Modifier.heightIn(min = 48.dp)
                            ) {
                                Icon(Icons.Outlined.Close, contentDescription = null, tint = ChromePlatinum, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("WYCZYŚĆ FILTRY", color = ChromePlatinum, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        } else {
            itemsIndexed(
                items = filteredList,
                key = { _, pkg -> "${selectedTab}_${pkg.id}_${pkg.awb}" },
                contentType = { _, _ -> "pkg_card" }
            ) { _, pkg ->
                val sectorBarColor = when (pkg.dest) {
                    "PATON" -> NeonPaton
                    "B25" -> NeonB25
                    "B10" -> NeonB10
                    "WC" -> NeonWc
                    "ZOSTAJE" -> NeonZostaje
                    else -> MonochromeTier4
                }
                val normalizedCarrier = remember(pkg.awb) { WarehouseFormatters.normalizeCarrier(awb = pkg.awb) }
                val carrierAccent = when (normalizedCarrier) {
                    WarehouseFormatters.CARRIER_DHL -> CarrierDhlYellow
                    WarehouseFormatters.CARRIER_FEDEX -> CarrierFedExPurple
                    else -> ChromeSilver
                }

                val isSelected = pkg.id in selectedIds
                val railColor = if (isSelected) SegmentViolet else sectorBarColor
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 3.5.dp)
                        .uhdGlassSurface(
                            shape = RoundedCornerShape(14.dp),
                            accentColor = if (isSelected) SegmentViolet else if (sectorBarColor != MonochromeTier4) sectorBarColor else BorderDark,
                            highlighted = isSelected
                        )
                        .drawBehind {
                            drawRect(
                                color = railColor,
                                size = Size(width = 5.dp.toPx(), height = size.height)
                            )
                        }
                        .then(
                            if (isSelectionMode) {
                                Modifier.clickable {
                                    selectedIds = if (isSelected) selectedIds - pkg.id else selectedIds + pkg.id
                                }
                            } else Modifier
                        )
                        .testTag("db_pkg_card_${pkg.id}")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 5.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 9.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    if (isSelectionMode) {
                                        IconButton(
                                            onClick = {
                                                selectedIds = if (isSelected) selectedIds - pkg.id else selectedIds + pkg.id
                                            },
                                            modifier = Modifier
                                                .size(48.dp)
                                                .testTag("db_pkg_checkbox_${pkg.id}")
                                        ) {
                                            Icon(
                                                imageVector = if (isSelected) Icons.Outlined.CheckBox else Icons.Outlined.CheckBoxOutlineBlank,
                                                contentDescription = if (isSelected) "Odznacz ${pkg.awb}" else "Zaznacz ${pkg.awb}",
                                                tint = if (isSelected) SegmentViolet else ChromeSilver,
                                                modifier = Modifier.size(20.dp)
                                            )
                                        }
                                    }
                                    Box(
                                        modifier = Modifier
                                            .background(carrierAccent.copy(alpha = 0.12f), RoundedCornerShape(6.dp))
                                            .border(1.dp, carrierAccent.copy(alpha = 0.45f), RoundedCornerShape(6.dp))
                                            .padding(horizontal = 6.dp, vertical = 2.5.dp)
                                    ) {
                                        Text(
                                            text = normalizedCarrier,
                                            color = carrierAccent,
                                            fontSize = 9.5.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }

                                    Text(
                                        text = pkg.awb,
                                        color = TextPrimary,
                                        style = AwbMonoStyle,
                                        fontSize = 13.5.sp
                                    )

                                    IconButton(
                                        onClick = { viewModel.copySingleAwb(context, pkg.awb) },
                                        modifier = Modifier.size(48.dp)
                                    ) {
                                        Icon(
                                            Icons.Outlined.ContentCopy,
                                            contentDescription = "Kopiuj AWB",
                                            tint = ChromeSilver,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }

                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    var statusExpanded by remember { mutableStateOf(false) }
                                    Box {
                                        val isReviewNeeded = pkg.status == "WYMAGA POTWIERDZENIA"
                                        val statusAccent = when (pkg.status) {
                                            "ZOSTAJE" -> NeonZostaje
                                            "OCZEKIWANIE" -> SegmentAmber
                                            "WYDANE" -> SegmentCyan
                                            "WYMAGA POTWIERDZENIA" -> MicroStatusWarning
                                            else -> ChromeSilver
                                        }
                                        val statusText = if (isReviewNeeded) "DO WERYF." else pkg.status
                                        Box(
                                            modifier = Modifier
                                                .minimumInteractiveComponentSize()
                                                .clip(RoundedCornerShape(6.dp))
                                                .background(statusAccent.copy(alpha = 0.14f))
                                                .border(
                                                    1.dp,
                                                    statusAccent.copy(alpha = 0.55f),
                                                    RoundedCornerShape(6.dp)
                                                )
                                                .clickable { statusExpanded = true }
                                                .padding(horizontal = 7.dp, vertical = 4.dp)
                                        ) {
                                            Text(
                                                text = statusText,
                                                color = statusAccent,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 9.5.sp
                                            )
                                        }

                                        if (statusExpanded) {
                                            DropdownMenu(
                                                expanded = true,
                                                onDismissRequest = { statusExpanded = false },
                                                containerColor = SurfaceDark,
                                                border = androidx.compose.foundation.BorderStroke(1.dp, BorderDark)
                                            ) {
                                                DB_STATUS_OPTIONS.forEach { s ->
                                                    DropdownMenuItem(
                                                        text = { Text(s, fontWeight = FontWeight.Bold) },
                                                        onClick = {
                                                            viewModel.updatePackageStatusAndDest(pkg.id, s, pkg.dest)
                                                            statusExpanded = false
                                                        }
                                                    )
                                                }
                                            }
                                        }
                                    }

                                    var sectorExpanded by remember { mutableStateOf(false) }
                                    val destBadgeColor = if (pkg.dest in DB_VALID_DESTS) sectorBarColor else ChromeSilver
                                    Box {
                                        Box(
                                            modifier = Modifier
                                                .minimumInteractiveComponentSize()
                                                .clip(RoundedCornerShape(6.dp))
                                                .background(if (pkg.dest == "BRAK") SurfaceDarkElevated else destBadgeColor.copy(alpha = 0.16f))
                                                .border(
                                                    1.dp,
                                                    if (pkg.dest == "BRAK") BorderLight else destBadgeColor.copy(alpha = 0.58f),
                                                    RoundedCornerShape(6.dp)
                                                )
                                                .clickable { sectorExpanded = true }
                                                .padding(horizontal = 7.dp, vertical = 4.dp)
                                        ) {
                                            Text(
                                                text = pkg.dest,
                                                color = if (pkg.dest == "BRAK") TextSecondary else destBadgeColor,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 9.5.sp
                                            )
                                        }

                                        if (sectorExpanded) {
                                            DropdownMenu(
                                                expanded = true,
                                                onDismissRequest = { sectorExpanded = false },
                                                containerColor = SurfaceDark,
                                                border = androidx.compose.foundation.BorderStroke(1.dp, BorderDark)
                                            ) {
                                                DB_SECTOR_OPTIONS.forEach { s ->
                                                    DropdownMenuItem(
                                                        text = { Text(s, fontWeight = FontWeight.Bold) },
                                                        onClick = {
                                                            viewModel.updatePackageStatusAndDest(pkg.id, pkg.status, s)
                                                            sectorExpanded = false
                                                        }
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.height(7.dp))

                            val colliText = pkg.colli?.let { "$it szt." } ?: "—"
                            val weightText = pkg.weight?.let { WarehouseFormatters.formatCleanWeightKg(it) } ?: "—"
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .background(SurfaceInput, RoundedCornerShape(6.dp))
                                            .border(1.dp, BorderDark, RoundedCornerShape(6.dp))
                                            .padding(horizontal = 6.dp, vertical = 3.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Icon(Icons.Outlined.Inventory2, contentDescription = null, tint = TextMuted, modifier = Modifier.size(11.dp))
                                        Text("Colli: $colliText", color = TextPrimary, fontFamily = JetBrainsMonoFontFamily, fontSize = 9.5.sp, fontWeight = FontWeight.Bold)
                                    }
                                    Row(
                                        modifier = Modifier
                                            .background(SurfaceInput, RoundedCornerShape(6.dp))
                                            .border(1.dp, BorderDark, RoundedCornerShape(6.dp))
                                            .padding(horizontal = 6.dp, vertical = 3.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Icon(Icons.Outlined.Scale, contentDescription = null, tint = TextMuted, modifier = Modifier.size(11.dp))
                                        Text(weightText, color = TextPrimary, fontFamily = JetBrainsMonoFontFamily, fontSize = 9.5.sp, fontWeight = FontWeight.Bold)
                                    }
                                }

                                Row(horizontalArrangement = Arrangement.spacedBy(0.dp)) {
                                    IconButton(
                                        onClick = { viewModel.openPrintEditorForPackage(pkg) },
                                        modifier = Modifier.size(48.dp)
                                    ) {
                                        Icon(Icons.Outlined.Print, "Drukuj etykietę ${pkg.awb}", tint = SteelAccent, modifier = Modifier.size(18.dp))
                                    }

                                    IconButton(
                                        onClick = { activeTrackingPkg = pkg },
                                        modifier = Modifier.size(48.dp)
                                    ) {
                                        Icon(Icons.AutoMirrored.Outlined.OpenInNew, "Śledź przesyłkę ${pkg.awb}", tint = SteelAccentHover, modifier = Modifier.size(17.dp))
                                    }

                                    IconButton(
                                        onClick = { activeDetailPkg = pkg },
                                        modifier = Modifier.size(48.dp)
                                    ) {
                                        Icon(Icons.Outlined.Info, "Szczegóły paczki ${pkg.awb}", tint = ChromeSilver, modifier = Modifier.size(17.dp))
                                    }

                                    if (hasAdminAccess) {
                                        IconButton(
                                            onClick = { viewModel.deletePackage(pkg.id) },
                                            modifier = Modifier
                                                .size(48.dp)
                                                .testTag("db_delete_pkg_${pkg.id}")
                                        ) {
                                            Icon(Icons.Outlined.Delete, "Usuń paczkę ${pkg.awb}", tint = MicroStatusError, modifier = Modifier.size(17.dp))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (activeDetailPkg != null) {
        val pkg = activeDetailPkg!!
        val colliDisplay = pkg.colli?.let { "$it szt." } ?: "—"
        val weightDisplay = pkg.weight?.let { WarehouseFormatters.formatCleanWeightKg(it) } ?: "—"
        AlertDialog(
            onDismissRequest = { activeDetailPkg = null },
            title = { Text("Szczegóły AWB: ${pkg.awb}", fontWeight = FontWeight.Bold, fontFamily = JetBrainsMonoFontFamily) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Identyfikator: ${pkg.id}")
                    Text("Ilość sztuk (Colli): $colliDisplay")
                    Text("Waga całkowita: $weightDisplay")
                    Text("Sektor docelowy: ${pkg.dest}")
                    Text("Status przepływu: ${pkg.status}")
                    Text("Data wprowadzenia: ${pkg.dateIn}")
                    if (pkg.historyTime != null) {
                        Text("Czas wydania: ${pkg.historyTime}")
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Button(
                        onClick = {
                            val selected = pkg
                            activeDetailPkg = null
                            viewModel.openPrintEditorForPackage(selected)
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = ButtonPrimaryBg, contentColor = ButtonPrimaryText),
                        modifier = Modifier.fillMaxWidth().height(48.dp),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Icon(Icons.Outlined.Print, "Drukuj", tint = ButtonPrimaryText, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("EDYTUJ I DRUKUJ ETYKIETĘ (ZEBRA)", color = ButtonPrimaryText, fontWeight = FontWeight.Bold, fontSize = 11.sp)
                    }
                    if (hasAdminAccess) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Button(
                            onClick = { viewModel.copySingleAwb(context, pkg.awb) },
                            colors = ButtonDefaults.buttonColors(containerColor = SurfaceVariantDark),
                            border = BorderStroke(1.dp, BorderLight),
                            modifier = Modifier.fillMaxWidth().height(48.dp),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Icon(Icons.Outlined.ContentCopy, "Kopiuj", tint = SteelAccent, modifier = Modifier.size(14.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("KOPIUJ TEN NUMER AWB (ADMIN)", color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 11.sp)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = { activeDetailPkg = null },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("ZAMKNIJ", color = SteelAccent, fontWeight = FontWeight.Bold)
                }
            },
            containerColor = SurfaceDark,
            shape = RoundedCornerShape(18.dp)
        )
    }

    if (activeTrackingPkg != null) {
        val pkg = activeTrackingPkg!!
        AlertDialog(
            onDismissRequest = { activeTrackingPkg = null },
            title = { Text("Śledzenie Paczki: ${pkg.awb}", fontWeight = FontWeight.Bold, fontFamily = JetBrainsMonoFontFamily) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Wybierz przewoźnika, aby otworzyć zewnętrzny system śledzenia przesyłki:", fontSize = 13.sp, color = TextSecondary)

                    Button(
                        onClick = {
                            val url = WarehouseFormatters.buildCarrierTrackingUrl(WarehouseFormatters.CARRIER_FEDEX, pkg.awb)
                            runCatching {
                                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                            }.onFailure {
                                Toast.makeText(context, "Brak przeglądarki do otwarcia śledzenia FedEx", Toast.LENGTH_SHORT).show()
                            }
                            activeTrackingPkg = null
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = SurfaceVariantDark),
                        border = BorderStroke(1.dp, CarrierFedExPurple.copy(alpha = 0.65f)),
                        modifier = Modifier.fillMaxWidth().height(48.dp),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text("ŚLEDŹ W FEDEX CARGO", color = CarrierFedExPurple, fontWeight = FontWeight.Bold)
                    }

                    Button(
                        onClick = {
                            val url = WarehouseFormatters.buildCarrierTrackingUrl(WarehouseFormatters.CARRIER_DHL, pkg.awb)
                            runCatching {
                                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                            }.onFailure {
                                Toast.makeText(context, "Brak przeglądarki do otwarcia śledzenia DHL", Toast.LENGTH_SHORT).show()
                            }
                            activeTrackingPkg = null
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = ButtonPrimaryBg, contentColor = ButtonPrimaryText),
                        modifier = Modifier.fillMaxWidth().height(48.dp),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text("ŚLEDŹ W DHL EXPRESS", color = ButtonPrimaryText, fontWeight = FontWeight.Bold)
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = { activeTrackingPkg = null },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("ANULUJ", color = TextSecondary, fontWeight = FontWeight.Bold)
                }
            },
            containerColor = SurfaceDark,
            shape = RoundedCornerShape(18.dp)
        )
    }

    if (showClearConfirm) {
        AlertDialog(
            onDismissRequest = { showClearConfirm = false },
            title = { Text("WYCZYSZCZENIE BAZY I CACHE", color = MicroStatusError, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Wybierz zakres operacji czyszczenia. Spowoduje to bezpowrotne usunięcie danych z pamięci aplikacji oraz chmury Firestore:",
                        fontSize = 12.sp,
                        color = TextPrimary
                    )
                    Text(
                        "• Usuwa wszystkie paczki z bufora (oczekujące i zostające)\n• Usuwa historię wydań i sesji skanowania\n• Czyści pamięć podręczną (Cache) Firestore",
                        fontSize = 11.sp,
                        color = TextSecondary
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.wipeAllSessionAndCache()
                        showClearConfirm = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MicroStatusError, contentColor = OnNeonInk),
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("WYCZYŚĆ BAZĘ I BUFOR", color = OnNeonInk, fontWeight = FontWeight.ExtraBold)
                }
            },
            dismissButton = {
                OutlinedButton(
                    onClick = { showClearConfirm = false },
                    border = BorderStroke(1.dp, BorderLight),
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("ANULUJ", color = TextSecondary, fontWeight = FontWeight.Bold)
                }
            },
            containerColor = SurfaceDark,
            shape = RoundedCornerShape(18.dp)
        )
    }

    if (showBatchPrintConfirm) {
        val labelCount = if (expandBatchMultiColli) filteredColli else filteredList.size
        AlertDialog(
            onDismissRequest = { showBatchPrintConfirm = false },
            title = {
                Text(
                    "WYDRUK SERYJNY ZEBRA ZM600",
                    color = ChromePlatinum,
                    fontFamily = SpaceGroteskFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Przygotowano do druku ${filteredList.size} przesyłek ($filteredColli szt. łącznie) w formacie ${zebraConfig.labelWidthMm}×${zebraConfig.labelHeightMm} mm (${zebraConfig.dpi} DPI).",
                        fontSize = 12.sp,
                        color = TextPrimary
                    )
                    Text(
                        text = if (zebraConfig.ipAddress.isNotBlank()) "Drukarka: ${zebraConfig.printerName} (${zebraConfig.ipAddress}:${zebraConfig.port})"
                        else "Brak zapisanego IP drukarki — przejdziesz do ustawień połączenia.",
                        fontSize = 11.sp,
                        color = TextSecondary,
                        fontFamily = JetBrainsMonoFontFamily
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(SurfaceInput)
                            .border(1.dp, BorderDark, RoundedCornerShape(10.dp))
                            .minimumInteractiveComponentSize()
                            .clickable { expandBatchMultiColli = !expandBatchMultiColli }
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Osobne etykiety dla wielopaczek", color = TextPrimary, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
                            Text("Rozwiń 1/N .. N/N (łącznie $labelCount etykiet)", color = TextSecondary, fontSize = 9.5.sp)
                        }
                        Switch(
                            checked = expandBatchMultiColli,
                            onCheckedChange = { expandBatchMultiColli = it },
                            colors = kapiSwitchColors()
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showBatchPrintConfirm = false
                        viewModel.printFilteredPackagesBatch(filteredList, expandBatchMultiColli)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = ButtonPrimaryBg, contentColor = ButtonPrimaryText),
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Icon(Icons.Outlined.Print, contentDescription = null, tint = ButtonPrimaryText, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("DRUKUJ ($labelCount ETYKIET)", color = ButtonPrimaryText, fontWeight = FontWeight.ExtraBold)
                }
            },
            dismissButton = {
                OutlinedButton(
                    onClick = { showBatchPrintConfirm = false },
                    border = BorderStroke(1.dp, BorderLight),
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("ANULUJ", color = TextSecondary, fontWeight = FontWeight.Bold)
                }
            },
            containerColor = SurfaceDark,
            shape = RoundedCornerShape(18.dp)
        )
    }

    if (showBulkDeleteConfirm && hasAdminAccess && selectedIds.isNotEmpty()) {
        val deleteCount = selectedIds.size
        AlertDialog(
            onDismissRequest = { showBulkDeleteConfirm = false },
            title = {
                Text(
                    text = "Usuń zaznaczone ($deleteCount)",
                    color = MicroStatusError,
                    fontWeight = FontWeight.ExtraBold
                )
            },
            text = {
                Text(
                    text = "Czy na pewno trwale usunąć $deleteCount zaznaczonych przesyłek z bazy lokalnej i kolejki chmury?",
                    color = TextPrimary,
                    fontSize = 13.sp
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.bulkDeletePackages(selectedIds)
                        selectedIds = emptySet()
                        isSelectionMode = false
                        showBulkDeleteConfirm = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MicroStatusError),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("db_bulk_delete_confirm_btn")
                ) {
                    Text("USUŃ ($deleteCount)", color = OnNeonInk, fontWeight = FontWeight.ExtraBold)
                }
            },
            dismissButton = {
                OutlinedButton(
                    onClick = { showBulkDeleteConfirm = false },
                    border = BorderStroke(1.dp, BorderLight),
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("ANULUJ", color = TextSecondary, fontWeight = FontWeight.Bold)
                }
            },
            containerColor = SurfaceDark,
            shape = RoundedCornerShape(18.dp)
        )
    }
}
