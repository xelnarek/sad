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
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material.icons.filled.AccountTree
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Warning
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
                                DarkBackground.copy(alpha = 0.18f),
                                DarkBackground.copy(alpha = 0.70f),
                                DarkBackground.copy(alpha = 0.96f)
                            )
                        )
                    )
            )
            HudReticleCornerOverlay(
                accentColor = ChromePlatinum,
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
                    AuditTagBadge("BASELINE ed32174", ChromePlatinum)
                    AuditTagBadge("CI PASS", ChromeSilver)
                    AuditTagBadge("18 STRON", ChromeSilver)
                }
                Text(
                    text = "KapiKluska WMS • porównanie baseline i wdrożenia",
                    color = TextPrimary,
                    fontFamily = SpaceGroteskFontFamily,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "Wdrożony SHA 9cdea5a • CI run 50435194671 • testy GATE: PASS",
                    color = TextSecondary,
                    fontSize = 9.2.sp
                )
            }
        }

        // Verified repository delta and CI status
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            AuditStatTile("ZMIANY", "17 commitów", ChromePlatinum, Modifier.weight(1.15f))
            AuditStatTile("ZAKRES", "39 plików", ChromeSilver, Modifier.weight(1.2f))
            AuditStatTile("CI 9cdea5a", "PASS", TextPrimary, Modifier.weight(1.15f))
            AuditStatTile("GATE TESTY", "PASS (CI)", TextPrimary, Modifier.weight(1.0f))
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
                Triple(0, "WYKRESY & TCO", Icons.Filled.BarChart),
                Triple(1, "SCHEMATY", Icons.Filled.AccountTree),
                Triple(2, "RYNEK & ŹRÓDŁA", Icons.Filled.Public)
            )
            val bottomTabs = listOf(
                Triple(3, "ZADATKI & KOSZT", Icons.AutoMirrored.Filled.TrendingUp),
                Triple(4, "FAKTY & BRAKI", Icons.Filled.AutoAwesome)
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
                                .heightIn(min = 48.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (selected) ChromePlatinum else SurfaceDark.copy(alpha = 0.45f))
                                .clickable { selectedSubTab = idx }
                                .minimumInteractiveComponentSize()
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
                .background(DarkBackground.copy(alpha = 0.72f), RoundedCornerShape(12.dp))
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
                .background(DarkBackground.copy(alpha = 0.72f), RoundedCornerShape(12.dp))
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
                .background(DarkBackground.copy(alpha = 0.72f), RoundedCornerShape(12.dp))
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
                    AuditChartBar("CI dla wdrożonego SHA 9cdea5a", "Run 50435194671: testy JVM, Android Lint i build debug APK zakończone powodzeniem", 100f, "PASS (CI)", MonochromeTier1),
                    AuditChartBar("Reguły Firestore + GitHub Pages", "Emulator reguł i deploy Pages zakończyły się powodzeniem w tym samym workflow", 100f, "PASS (CI)", MonochromeTier2),
                    AuditChartBar("Walidacja GATE", "Zmiana GateStore i testy regresji przeszły w CI; wymagany test pełnego obiegu na hali", 100f, "PASS (CI)", MonochromeTier2),
                    AuditChartBar("Testy sprzętowe", "Brak testów na fizycznej Zebra i pełnej zmianie magazynowej", 0f, "BRAK", MicroStatusWarning),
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
                .background(DarkBackground.copy(alpha = 0.72f), RoundedCornerShape(12.dp))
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
                .background(DarkBackground.copy(alpha = 0.72f), RoundedCornerShape(12.dp))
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
                    AuditChartBar("Firebase AI, UX 48dp, ML Kit & Audio", "AI Logic, Zwijany Header, FlowRow, 6-PCM + TTS", 15.65f, "15 650 zł (70h)", MonochromeTier3),
                    AuditChartBar("Zebra ZPL II, LAN :8080 & Web", "TCP 9100, ~HS, LocalWebServer + admin_panel.html", 9.90f, "9 900 zł (45h)", MonochromeTier4),
                    AuditChartBar("Vault AES-GCM, Reguły & Testy", "Keystore, App Check, testy JVM i emulatora Firestore w CI", 9.20f, "9 200 zł (40h)", MonochromeTier5)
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
                title = "Fakt: Skaner 720p/1080p, KSP 2.3.6 & Stabilny HUD",
                subtitle = "Ujednolicony odstęp skanów 1–5s (usunięty duplikat), ResolutionSelector 720p/1080p HD, aktualizacja KSP 2.3.6 oraz wyłączone migotanie/fale świetlne w ShimmerEffects.kt.",
                badge = "FAKT v1.4",
                accent = ChromePlatinum,
                isWarning = false
            ),
            AuditTechHighlight(
                title = "Fakt: Sync Multi-User (allowPrune), Dual-App & IMAP STARTTLS",
                subtitle = "Propagacja usunięć Gate/Dispatch (allowPrune + ochrona Outbox), tłumienie wyczyszczonych paczek (clearCutoffTimestamp), oddzielne isImapSyncing, literały IMAP {bytes} + STARTTLS 143 oraz Firebase AI Logic (gemini-helium -> 3.5-flash-lite + ML Kit offline).",
                badge = "WDROŻONO",
                accent = ChromeSilver,
                isWarning = false
            ),
            AuditTechHighlight(
                title = "Fakt: Bazy Offline, Zebra ZPL II, :8080 i Keystore",
                subtitle = "Room SyncQueue, SQLite WAL Outbox, kompilator ZPL II TCP 9100, serwer :8080 (/vendor/*), AES-256-GCM oraz usunięcie GitHub OTA i RECORD_AUDIO.",
                badge = "FAKT W KODZIE",
                accent = ChromeSilver,
                isWarning = false
            ),
            AuditTechHighlight(
                title = "Luka: Brak testów na fizycznej hali (sprzęt Zebra/Dual App)",
                subtitle = "Testy przechodzą w Robolectric/JVM (Gate allowPrune, IMAP, OCR, 360x640/780, PDF), ale brak logów z fizycznej Zebra ZM600/Dual App na hali. AI online działa w 100% bez klucza przez Firebase AI Logic.",
                badge = "WYMAGANE TESTY",
                accent = MicroStatusWarning,
                isWarning = true
            ),
            AuditTechHighlight(
                title = "Ograniczenia biznesowe, ERP i brak audytu 3P",
                subtitle = "Wyłącznie Android, brak dwukierunkowego API do ERP (jedynie CSV/SMTPS), schemat pod pojedynczego tenanta i brak zewnętrznego pentestu / audytu RODO.",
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
                    .background(DarkBackground.copy(alpha = 0.72f), RoundedCornerShape(10.dp))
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
                            imageVector = if (item.isWarning) Icons.Filled.Warning else Icons.Filled.CheckCircle,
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

    Canvas(modifier = modifier) {
        val count = axes.size.coerceAtLeast(3)
        val center = Offset(size.width / 2f, size.height / 2f)
        val radius = (minOf(size.width, size.height) / 2f) * 0.84f
        val stepAngle = (2.0 * PI / count).toFloat()
        val startAngle = (-PI / 2.0).toFloat()

        listOf(0.35f, 0.68f, 1.0f).forEach { level ->
            val ringPath = Path()
            for (i in 0 until count) {
                val angle = startAngle + i * stepAngle
                val pt = Offset(
                    center.x + radius * level * cos(angle),
                    center.y + radius * level * sin(angle)
                )
                if (i == 0) ringPath.moveTo(pt.x, pt.y) else ringPath.lineTo(pt.x, pt.y)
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
        val points = mutableListOf<Offset>()
        axes.forEachIndexed { idx, (_, value) ->
            val clamped = value.coerceIn(0.1f, 1.0f)
            val angle = startAngle + idx * stepAngle
            val pt = Offset(
                center.x + radius * clamped * cos(angle),
                center.y + radius * clamped * sin(angle)
            )
            points.add(pt)
            if (idx == 0) dataPath.moveTo(pt.x, pt.y) else dataPath.lineTo(pt.x, pt.y)
        }
        dataPath.close()
        drawPath(dataPath, color = polygonFill)
        drawPath(dataPath, color = polygonStroke, style = Stroke(width = 3f, cap = StrokeCap.Round))

        points.forEach { pt ->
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
