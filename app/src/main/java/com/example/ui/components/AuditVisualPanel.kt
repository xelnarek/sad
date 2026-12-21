package com.example.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.TrendingUp
import androidx.compose.material.icons.outlined.AccountTree
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aistudio.kapikluska.kf5f.R
import com.example.ui.theme.*
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

internal data class AuditChartBar(
    val label: String,
    val subLabel: String,
    val value: Float,
    val displayValue: String,
    val color: Color
)

private data class AuditTechHighlight(
    val title: String,
    val subtitle: String,
    val badge: String,
    val accent: Color,
    val isWarning: Boolean = false
)

@Composable
fun AuditVisualSection(
    modifier: Modifier = Modifier
) {
    var selectedSubTab by remember { mutableIntStateOf(0) }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Hero Architecture Banner Image
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(136.dp)
                .clip(RoundedCornerShape(12.dp))
                .border(1.dp, BorderLight, RoundedCornerShape(12.dp))
        ) {
            Image(
                painter = painterResource(id = R.drawable.img_audit_hero_architecture),
                contentDescription = "Wizualizacja architektury systemu KapiKluska WMS i Gate CFS",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                ChromeBarSurface.copy(alpha = 0.20f),
                                ChromeBarSurface.copy(alpha = 0.70f),
                                ChromeBarSurface.copy(alpha = 0.94f)
                            )
                        )
                    )
            )
            HudReticleCornerOverlay(
                accentColor = ChromeBarText.copy(alpha = 0.75f),
                cornerLength = 12.dp,
                strokeWidth = 1.4.dp,
                modifier = Modifier.matchParentSize()
            )
            Column(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(11.dp),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    AuditTagBadge("STAN 21.12.2026", ChromeBarText)
                    AuditTagBadge("BUILD PASS", ChromeBarSecondary)
                    AuditTagBadge("18 STRON", ChromeBarSecondary)
                }
                Text(
                    text = "KapiKluska WMS • po co i jak działa aplikacja",
                    color = ChromeBarText,
                    fontFamily = SpaceGroteskFontFamily,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "Baseline ed32174 → 9cdea5a (hist. CI 50435194671) • pages.yml usunięty",
                    color = ChromeBarSecondary,
                    fontSize = 9.2.sp
                )
            }
        }

        // Verified repository delta and current status
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            AuditStatTile("WERSJA", "v1.4 (5)", ChromePlatinum, Modifier.weight(1.05f))
            AuditStatTile("BAZY", "SQLite v7", ChromeSilver, Modifier.weight(1.1f))
            AuditStatTile("REGUŁY 21.12", "7/7 PASS", TextPrimary, Modifier.weight(1.2f))
            AuditStatTile("PAGES.YML", "USUNIĘTY", MicroStatusWarning, Modifier.weight(1.15f))
        }

        // Interactive Sub-Tab Switcher (2 clean rows so text never clips on 360dp phones)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(SurfaceInput, RoundedCornerShape(10.dp))
                .border(1.dp, BorderDark, RoundedCornerShape(10.dp))
                .padding(4.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            val topTabs = listOf(
                Triple(0, "WYKRESY & TCO", Icons.Outlined.BarChart),
                Triple(1, "SCHEMATY", Icons.Outlined.AccountTree),
                Triple(2, "RYNEK & ŹRÓDŁA", Icons.Outlined.Public)
            )
            val bottomTabs = listOf(
                Triple(3, "ZADATKI & KOSZT", Icons.AutoMirrored.Outlined.TrendingUp),
                Triple(4, "FAKTY & BRAKI", Icons.Outlined.AutoAwesome)
            )
            listOf(topTabs, bottomTabs).forEach { rowTabs ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    rowTabs.forEach { (idx, label, icon) ->
                        val selected = selectedSubTab == idx
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                                .heightIn(min = 48.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (selected) ChromePlatinum else SurfaceDark)
                                .clickable { selectedSubTab = idx }
                                .testTag("audit_subtab_$idx")
                                .padding(horizontal = 4.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = icon,
                                contentDescription = null,
                                tint = if (selected) OnNeonInk else TextSecondary,
                                modifier = Modifier.size(13.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = label,
                                color = if (selected) OnNeonInk else TextSecondary,
                                fontSize = 9.5.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }

        AnimatedContent(
            targetState = selectedSubTab,
            label = "auditSubTabTransition"
        ) { tab ->
            when (tab) {
                0 -> AuditChartsPane()
                1 -> AuditSchemasPane()
                2 -> AuditMarketAndSourcesPane()
                3 -> AuditPotentialAndCostPane()
                else -> AuditNewTechnologiesPane()
            }
        }
    }
}

@Composable
private fun AuditChartsPane() {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        // 1. Realistic 3-Year TCO Comparison Bar Chart (6 stations, Poland 12.2026)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(SurfaceDark, RoundedCornerShape(12.dp))
                .border(1.dp, BorderDark, RoundedCornerShape(12.dp))
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "ORIENTACYJNE TCO 3 LATA (6 STANOWISK, 12.2026)",
                    color = ChromePlatinum,
                    fontSize = 9.5.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f)
                )
                AuditTagBadge("SZACUNEK RYNKOWY PL", ChromeSilver)
            }

            val tcoBars = remember {
                listOf(
                    AuditChartBar(
                        "Base.com Business (e-com, 2.5k zam/mc)",
                        "279 zł + 0,99 zł/zam. (~99k/3l., BEZ logiki Gate CFS)",
                        115f,
                        "~99–120 tys.",
                        MonochromeTier3
                    ),
                    AuditChartBar(
                        "Odoo Enterprise (6 stan. + Barcode)",
                        "~25–61$/uż/mc + wdrożenie partnera + sprzęt (3 lata)",
                        132f,
                        "~95–160 tys.",
                        MonochromeTier2
                    ),
                    AuditChartBar(
                        "KapiKluska (AI + Utrzymanie + Sprzęt)",
                        "~75k kod AI + ~15k tel./Zebra + ~68k serwis/API (3 lata)",
                        158f,
                        "~158 tys. zł",
                        MonochromeTier1
                    ),
                    AuditChartBar(
                        "Comarch WMS (MŚP, 6 stan.)",
                        "60–130k wdrożenie/licencje + sprzęt + ~15–20% opieki/rok",
                        175f,
                        "~130–220 tys.",
                        MonochromeTier2
                    ),
                    AuditChartBar(
                        "Streamsoft Verto/Prestiż + sprzęt",
                        "Wdrożenie ERP+WMS 50–150k + terminale + serwis 3 lata",
                        225f,
                        "~160–290 tys.",
                        MonochromeTier3
                    ),
                    AuditChartBar(
                        "Kolektory Zebra TC22 + DNA Cloud + WMS",
                        "6x TC22 (~3.2–4.5k/szt.) + MDM + licencje/wdrożenie",
                        235f,
                        "~190–270 tys.",
                        MonochromeTier3
                    ),
                    AuditChartBar(
                        "KapiKluska (gdyby pisał Soft. House)",
                        "~250k ręczne kodowanie (~1 250 h) + sprzęt + utrzymanie",
                        320f,
                        "~320 tys. zł",
                        MonochromeTier4
                    ),
                    AuditChartBar(
                        "Qguar / Asseco / SAP EWM (Enterprise)",
                        "Wdrożenia >50 tys. m², automatyka (przewymiarowane)",
                        420f,
                        "300–550+ tys.",
                        MicroStatusError
                    )
                )
            }
            AuditHorizontalBarChart(bars = tcoBars, maxValue = 460f)
            Text(
                "Źródła: Cenniki publiczne (base.com, odoo.com/pricing, firebase.google.com/pricing, zebrasklep.pl) oraz widełki partnerów WMS PL (comarch/streamsoft/qguar/asseco 2025/2026).",
                color = TextMuted,
                fontSize = 9.5.sp,
                lineHeight = 13.5.sp
            )
        }

        // 2. Honest Self-Assessment Radar Chart (5 Axes)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(SurfaceDark, RoundedCornerShape(12.dp))
                .border(1.dp, BorderDark, RoundedCornerShape(12.dp))
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "SAMOOCENA TECHNICZNA (BEZ AUDYTU 3P)",
                    color = ChromePlatinum,
                    fontSize = 9.5.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f)
                )
                AuditTagBadge("ŚR. 8.0 / 10", ChromePlatinum)
            }

            val radarScores = remember {
                listOf(
                    "Bezpieczeństwo kodu" to 0.85f,
                    "Firebase AI + ML Kit" to 0.85f,
                    "Sync & Dual App" to 0.82f,
                    "UX/Menu, ZPL & :8080" to 0.83f,
                    "Testy w hali / E2E" to 0.65f
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                AuditRadarCanvas(
                    axes = radarScores,
                    modifier = Modifier
                        .size(142.dp)
                        .padding(4.dp)
                )
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    radarScores.forEach { (label, score) ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(label, color = TextSecondary, fontSize = 9.8.sp)
                            Text(
                                text = String.format(java.util.Locale.US, "%.1f", score * 10f),
                                color = if (score >= 0.80f) ChromePlatinum else MicroStatusWarning,
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 10.5.sp
                            )
                        }
                    }
                }
            }
        }

        // 3. Real Verification Coverage vs Missing Field Tests
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(SurfaceDark, RoundedCornerShape(12.dp))
                .border(1.dp, BorderDark, RoundedCornerShape(12.dp))
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                "CO ZWERYFIKOWANO vs CO WYMAGA TESTÓW W HALI",
                color = ChromePlatinum,
                fontSize = 9.5.sp,
                fontWeight = FontWeight.Bold
            )
            val verificationBars = remember {
                listOf(
                    AuditChartBar("Build & reguły lokalnie (21.12.2026)", "build-web-panels, validate-firestore-config (7/7), compile_applet i testy JVM", 100f, "PASS", MonochromeTier1),
                    AuditChartBar("Hist. CI dla SHA 9cdea5a (50435194671)", "Testy JVM, lint, build debug i testy reguł — archiwalny dowód CI", 100f, "HIST. PASS", MonochromeTier2),
                    AuditChartBar("Workflow GitHub Pages (pages.yml)", "Plik .github/workflows/pages.yml usunięto z repozytorium", 0f, "USUNIĘTY", MicroStatusWarning),
                    AuditChartBar("Testy sprzętowe w hali", "Brak testów na fizycznej Zebra ZM600 i pełnej zmianie 8h", 0f, "BRAK", MicroStatusWarning),
                    AuditChartBar("Pentest 3P / Audyt RODO", "Brak zewnętrznej certyfikacji bezpieczeństwa", 4f, "BRAK 3P", MicroStatusError)
                )
            }
            AuditHorizontalBarChart(bars = verificationBars, maxValue = 100f)
        }
    }
}

@Composable
internal fun AuditValuationWbsPane() {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        // Tech Stack Illustration Card + Honest Dual Pricing
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(SurfaceDark, RoundedCornerShape(12.dp))
                .border(1.dp, BorderLight, RoundedCornerShape(12.dp))
                .padding(10.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Image(
                painter = painterResource(id = R.drawable.img_audit_tech_stack),
                contentDescription = "Stos technologiczny KapiKluska: skaner, Gemini AI, chmura Firebase i drukarka Zebra",
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(width = 112.dp, height = 88.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .border(1.dp, BorderLight, RoundedCornerShape(10.dp))
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    "ORIENTACYJNA ESTYMACJA POLSKA 12.2026",
                    color = ChromeSilver,
                    fontSize = 9.5.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    "Z AI: ~335 h • ~75 000 zł netto",
                    color = TextPrimary,
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    "Tradycyjny Software House: ~1 250 h • ~250 000 zł (śr. 200 zł/h; widełki PL 160–240 zł/h). Odtworzenie z AI przez 1 seniora (200–250 zł/h): 52–115 tys. zł.",
                    color = TextSecondary,
                    fontSize = 9.sp,
                    lineHeight = 12.5.sp
                )
            }
        }

        // Real AI-Assisted Effort Breakdown (~335 h / ~75 000 PLN)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(SurfaceDark, RoundedCornerShape(12.dp))
                .border(1.dp, BorderDark, RoundedCornerShape(12.dp))
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                "ORIENTACYJNY NAKŁAD (SCENARIUSZ, NIE OFERTA)",
                color = ChromePlatinum,
                fontSize = 9.5.sp,
                fontWeight = FontWeight.Bold
            )

            val wbsPillars = remember {
                listOf(
                    AuditChartBar("Chmura LIVE, Dual App & Outbox", "Firestore, Browser OAuth, Room SyncQueue, SQLite WAL", 20.45f, "20 450 zł (90h)", MonochromeTier1),
                    AuditChartBar("Gate CFS, Paczki & T1/MRN", "Menu Pulpit, <- MENU, Alejki, Wagi, AwbValidator, T1", 19.80f, "19 800 zł (90h)", MonochromeTier2),
                    AuditChartBar("Firebase AI, UX 48dp, ML Kit & Audio", "AI Logic (25s/30s/60s), OcrEnhancer, FlowRow, 7-PCM + TTS", 15.65f, "15 650 zł (70h)", MonochromeTier3),
                    AuditChartBar("Zebra ZPL II, LAN :8080 & Web", "TCP 9100, ~HS, LocalWebServer + admin_panel.html", 9.90f, "9 900 zł (45h)", MonochromeTier4),
                    AuditChartBar("Vault AES-GCM, Reguły & Testy", "Keystore, weryfikacja projektu, testy JVM i emulatora Firestore", 9.20f, "9 200 zł (40h)", MonochromeTier5)
                )
            }

            // Segmented proportional bar
            val totalK = remember(wbsPillars) { wbsPillars.sumOf { it.value.toDouble() }.toFloat().coerceAtLeast(1f) }
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(14.dp)
                    .clip(CircleShape)
            ) {
                var offsetX = 0f
                wbsPillars.forEach { item ->
                    val segW = (item.value / totalK) * size.width
                    drawRect(
                        color = item.color,
                        topLeft = Offset(offsetX, 0f),
                        size = Size((segW - 2f).coerceAtLeast(2f), size.height)
                    )
                    offsetX += segW
                }
            }

            AuditHorizontalBarChart(bars = wbsPillars, maxValue = 22f)
            Text(
                "Wskazówka: Samo napisanie kodu z AI to tylko start. Do pełnego wdrożenia trzeba doliczyć 10–20% rocznie na utrzymanie, poprawki na hali i aktualizacje Android/Firebase.",
                color = TextMuted,
                fontSize = 9.5.sp,
                lineHeight = 13.5.sp
            )
        }
    }
}

@Composable
private fun AuditNewTechnologiesPane() {
    val highlights = remember {
        listOf(
            AuditTechHighlight(
                title = "Fakt: Utwardzenia 21.12.2026 (CSV, Backup, XSS, URL)",
                subtitle = "Wspólny escapeCsvCell (BOM + ochrona formuł), wykluczenie ustawień/paczek/T1/baz DB (-wal/-shm) z backupu, escaping HTML w Web Admin, percent-encoding URL DHL/FedEx oraz tokeny Obsidian Steel.",
                badge = "21.12.2026",
                accent = ChromePlatinum,
                isWarning = false
            ),
            AuditTechHighlight(
                title = "Fakt: Skaner, Gemini AI, AwbValidator & Audio 7-PCM",
                subtitle = "CameraX 1.5 + ML Kit, OcrImageEnhancer (kontrast 1.32f), Gemini helium/3.5-flash-lite (25s/30s, cooldown 429: 60s), AwbValidator (DHL/FedEx/GS1), 7-PCM AudioTrack i IMAP STARTTLS 143 / SSL 993 (15s).",
                badge = "ZWERYFIK.",
                accent = ChromeSilver,
                isWarning = false
            ),
            AuditTechHighlight(
                title = "Fakt: Bazy Offline, Zebra ZPL II, :8080 & Vault",
                subtitle = "GateStore SQLite v7 WAL, Room 2.7 SyncQueue, ZPL II TCP 9100, serwer :8080 (Chart.js 4.4.4, JsBarcode 3.11.5, Lucide 1.79.0 offline), AES-256-GCM; brak RECORD_AUDIO i GitHub OTA.",
                badge = "FAKT W KODZIE",
                accent = ChromeSilver,
                isWarning = false
            ),
            AuditTechHighlight(
                title = "Luka: pages.yml usunięty i brak testów halowych",
                subtitle = "Plik .github/workflows/pages.yml został usunięty (hist. CI 50435194671 jest archiwalny). Brak jeszcze logów z fizycznej Zebra ZM600, pełnej zmiany 8h oraz release keystore.",
                badge = "DO DOMKNIĘCIA",
                accent = MicroStatusWarning,
                isWarning = true
            ),
            AuditTechHighlight(
                title = "Ograniczenia biznesowe, ERP i brak audytu 3P",
                subtitle = "Wyłącznie Android, brak dwukierunkowego API do ERP (jedynie CSV/IMAP), schemat pod pojedynczego tenanta i brak zewnętrznego pentestu / audytu RODO.",
                badge = "OGRANICZENIA",
                accent = MicroStatusError,
                isWarning = true
            )
        )
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        highlights.forEach { item ->
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(SurfaceDark, RoundedCornerShape(10.dp))
                    .border(1.dp, if (item.isWarning) item.accent.copy(alpha = 0.45f) else BorderDark, RoundedCornerShape(10.dp))
                    .padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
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
                        Icon(
                            imageVector = if (item.isWarning) Icons.Outlined.Warning else Icons.Outlined.CheckCircle,
                            contentDescription = null,
                            tint = item.accent,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = item.title,
                            color = TextPrimary,
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    AuditTagBadge(item.badge, item.accent)
                }
                Text(
                    text = item.subtitle,
                    color = TextSecondary,
                    fontSize = 9.5.sp,
                    lineHeight = 13.5.sp
                )
            }
        }
    }
}

@Composable
internal fun AuditHorizontalBarChart(
    bars: List<AuditChartBar>,
    maxValue: Float
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        bars.forEach { bar ->
            val fraction by animateFloatAsState(
                targetValue = (bar.value / maxValue.coerceAtLeast(1f)).coerceIn(0.04f, 1f),
                animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                label = "auditBar_${bar.label}"
            )
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(bar.label, color = TextPrimary, fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold)
                        Text(bar.subLabel, color = TextMuted, fontSize = 9.5.sp, lineHeight = 13.sp)
                    }
                    Text(
                        text = bar.displayValue,
                        color = bar.color,
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 10.sp
                    )
                }
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp)
                ) {
                    drawRoundRect(
                        color = BorderDark.copy(alpha = 0.7f),
                        topLeft = Offset.Zero,
                        size = size,
                        cornerRadius = CornerRadius(6f, 6f)
                    )
                    drawRoundRect(
                        brush = Brush.horizontalGradient(
                            colors = listOf(bar.color.copy(alpha = 0.72f), bar.color)
                        ),
                        topLeft = Offset.Zero,
                        size = Size(size.width * fraction, size.height),
                        cornerRadius = CornerRadius(6f, 6f)
                    )
                }
            }
        }
    }
}

@Composable
private fun AuditRadarCanvas(
    axes: List<Pair<String, Float>>,
    modifier: Modifier = Modifier
) {
    val gridColor = BorderDark
    val polygonFill = ChromePlatinum.copy(alpha = 0.18f)
    val polygonStroke = ChromePlatinum
    val axisStroke = ChromeSilver.copy(alpha = 0.45f)
    val levels = remember { floatArrayOf(0.35f, 0.68f, 1.0f) }

    Canvas(modifier = modifier) {
        val count = axes.size.coerceAtLeast(3)
        val center = Offset(size.width / 2f, size.height / 2f)
        val radius = (minOf(size.width, size.height) / 2f) * 0.84f
        val stepAngle = (2.0 * PI / count).toFloat()
        val startAngle = (-PI / 2.0).toFloat()

        val ringPath = Path()
        for (level in levels) {
            ringPath.reset()
            for (i in 0 until count) {
                val angle = startAngle + i * stepAngle
                val px = center.x + radius * level * cos(angle)
                val py = center.y + radius * level * sin(angle)
                if (i == 0) ringPath.moveTo(px, py) else ringPath.lineTo(px, py)
            }
            ringPath.close()
            drawPath(ringPath, color = gridColor, style = Stroke(width = 1.5f))
        }

        for (i in 0 until count) {
            val angle = startAngle + i * stepAngle
            val end = Offset(center.x + radius * cos(angle), center.y + radius * sin(angle))
            drawLine(color = axisStroke, start = center, end = end, strokeWidth = 1.2f, cap = StrokeCap.Round)
        }

        val dataPath = Path()
        val pointXs = FloatArray(axes.size)
        val pointYs = FloatArray(axes.size)
        axes.forEachIndexed { idx, (_, value) ->
            val clamped = value.coerceIn(0.1f, 1.0f)
            val angle = startAngle + idx * stepAngle
            val px = center.x + radius * clamped * cos(angle)
            val py = center.y + radius * clamped * sin(angle)
            pointXs[idx] = px
            pointYs[idx] = py
            if (idx == 0) dataPath.moveTo(px, py) else dataPath.lineTo(px, py)
        }
        dataPath.close()
        drawPath(dataPath, color = polygonFill)
        drawPath(dataPath, color = polygonStroke, style = Stroke(width = 3f, cap = StrokeCap.Round))

        for (idx in axes.indices) {
            val pt = Offset(pointXs[idx], pointYs[idx])
            drawCircle(color = ChromePlatinum, radius = 5f, center = pt)
            drawCircle(color = SurfaceDark, radius = 2.4f, center = pt)
        }
    }
}

@Composable
private fun AuditStatTile(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .background(SurfaceInput, RoundedCornerShape(8.dp))
            .border(1.dp, BorderDark, RoundedCornerShape(8.dp))
            .padding(horizontal = 7.dp, vertical = 6.dp)
    ) {
        Column {
            Text(label, fontSize = 9.sp, color = TextMuted, fontWeight = FontWeight.Bold, maxLines = 1)
            Spacer(modifier = Modifier.height(2.dp))
            Text(value, fontSize = 10.5.sp, color = accent, fontFamily = JetBrainsMonoFontFamily, fontWeight = FontWeight.Bold, maxLines = 1)
        }
    }
}

@Composable
internal fun AuditTagBadge(
    text: String,
    accent: Color
) {
    Box(
        modifier = Modifier
            .background(SurfaceInput, RoundedCornerShape(5.dp))
            .border(1.dp, accent.copy(alpha = 0.55f), RoundedCornerShape(5.dp))
            .padding(horizontal = 6.dp, vertical = 2.dp)
    ) {
        Text(text, color = accent, fontSize = 9.sp, fontWeight = FontWeight.Bold)
    }
}
