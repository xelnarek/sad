package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material.icons.filled.AccountTree
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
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
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aistudio.kapikluska.kf5f.R
import com.example.ui.theme.*

private data class CommercialComparator(
    val name: String,
    val tier: String,
    val pricingSummary: String,
    val pros: String,
    val cons: String,
    val source: String,
    val accent: Color
)

private data class FeatureMatrixRow(
    val name: String,
    val offlineFirst: Boolean,
    val gateCfs: Boolean,
    val aiVision: Boolean,
    val zebraZpl: Boolean,
    val fullErp: Boolean,
    val priceModel: String
)

private data class PotentialDimension(
    val title: String,
    val score: Float,
    val badge: String,
    val summary: String,
    val nextStep: String,
    val accent: Color
)

private data class AuditSourceEntry(
    val category: String,
    val citation: String,
    val scopeNote: String
)

@Composable
internal fun AuditSchemasPane() {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        // 1. Vector System Topology Diagram (Compose Canvas)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(DarkBackground.copy(alpha = 0.78f), RoundedCornerShape(12.dp))
                .border(1.dp, BorderLight, RoundedCornerShape(12.dp))
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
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
                    Icon(Icons.Filled.AccountTree, contentDescription = null, tint = ChromePlatinum, modifier = Modifier.size(15.dp))
                    Text(
                        "SCHEMAT TOPOLOGII SYSTEMU (FULL SUITE v1.4)",
                        color = ChromePlatinum,
                        fontSize = 9.5.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
                AuditTagBadge("4 WARSTWY", ChromePlatinum)
            }

            AuditTopologyCanvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(176.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(DarkBackground)
                    .border(1.dp, BorderDark, RoundedCornerShape(10.dp))
            )

            // Crisp legend mapping Canvas nodes to actual code modules
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                SchemaLegendRow("1. WARSTWA UI", "LoginScreen (wybór modułu) -> GateScreen (Pulpit + <- MENU) | Paczki (MainScreen) | T1/MRN", MonochromeTier1)
                SchemaLegendRow("2. BUFOR OFFLINE", "GateStore (SQLite WAL + gate_outbox) | Room SyncQueue + PackageOfflineSnapshotMerger", MonochromeTier2)
                SchemaLegendRow("3. CHMURA & AI", "Firestore LIVE (8 kol. Gate + Paczki + T1), Storage <5MB, Browser OAuth, Firebase AI Logic", MonochromeTier3)
                SchemaLegendRow("4. HALA & IO", "CameraX 720p/1080p + ML Kit, Zebra ZPL II (TCP 9100), HTTP :8080 (/vendor/*), Audio 6-PCM", MonochromeTier2)
            }
        }

        // 2. Data & Scanner/AI/Print Flow Pipeline Diagram
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(DarkBackground.copy(alpha = 0.78f), RoundedCornerShape(12.dp))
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
                    "PRZEPŁYW SKAN / AI OCR -> OUTBOX -> ZEBRA / CHMURA",
                    color = ChromePlatinum,
                    fontSize = 9.5.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f)
                )
                AuditTagBadge("RPO = 0s", ChromeSilver)
            }

            AuditDataFlowCanvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(110.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(DarkBackground)
                    .border(1.dp, BorderDark, RoundedCornerShape(10.dp))
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                PipelineStepPill("KROK 1", "CameraX 720p/1080p\nML Kit <45ms / AI OCR", MonochromeTier1, Modifier.weight(1f))
                PipelineStepPill("KROK 2", "AwbValidator + WAL\nRPO=0s przed sync", MonochromeTier2, Modifier.weight(1f))
                PipelineStepPill("KROK 3", "Firestore (!fromCache)\n+ ZPL TCP 9100 / :8080", MonochromeTier3, Modifier.weight(1f))
            }
        }

        // 3. Tech Stack Graphic Card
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
                contentDescription = "Grafika architektury stosu KapiKluska",
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(width = 104.dp, height = 82.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .border(1.dp, BorderLight, RoundedCornerShape(8.dp))
            )
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text("IZOLACJA INSTANCJI DUAL APP & SECUREVAULT", color = ChromePlatinum, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                Text(
                    "DeviceInstallationIdentity rozróżnia klony Xiaomi Dual App (userHandleId + hash katalogu), a Keystore AES-256-GCM izoluje sekrety od kopii chmurowych.",
                    color = TextSecondary,
                    fontSize = 9.5.sp,
                    lineHeight = 13.5.sp
                )
            }
        }
    }
}

@Composable
internal fun AuditMarketAndSourcesPane() {
    val matrixRows = remember {
        listOf(
            FeatureMatrixRow("KapiKluska v1.4", true, true, true, true, false, "0 zł/stan.*"),
            FeatureMatrixRow("Base.com (BaseLinker)", false, false, false, true, false, "279zł+0,99/zam"),
            FeatureMatrixRow("InsERT Sello NX", false, false, false, true, false, "299zł/rok+pkt"),
            FeatureMatrixRow("Odoo Enterprise", false, false, false, true, true, "~25–61$/uż/mc"),
            FeatureMatrixRow("Comarch WMS", true, false, false, true, true, "Wycena ERP"),
            FeatureMatrixRow("Streamsoft Verto/Prestiż", true, false, false, true, true, "50–150k+ wdr."),
            FeatureMatrixRow("Qguar / Asseco WMS", true, true, false, true, true, "100–500k+ wdr."),
            FeatureMatrixRow("SAP EWM (S/4HANA)", true, true, false, true, true, "Enterprise EUR")
        )
    }

    val comparators = remember {
        listOf(
            CommercialComparator(
                name = "KapiKluska WMS & Global v1.4",
                tier = "WŁASNE OPROGRAMOWANIE",
                pricingSummary = "0 zł licencji/stan. • orientacyjna estymacja wdrożenia i TCO (bez oferty dostawcy)",
                pros = "Gate CFS (alejki, waga, plomby, C.I.R.), Paczki + T1/MRN, offline SQLite WAL + Room, ZPL II TCP 9100, HTTP :8080, Firebase AI Logic OCR.",
                cons = "Wyłącznie Android, brak dwukierunkowego API ERP (tylko CSV/SMTPS), brak jeszcze testów halowych 8h i zewnętrznego pentestu 3P.",
                source = "Źródło: porównanie repozytorium ed32174 → 9cdea5a; CI run 50435194671. Ceny poza kodem są estymacjami.",
                accent = ChromePlatinum
            ),
            CommercialComparator(
                name = "Base.com (dawniej BaseLinker)",
                tier = "E-COMMERCE SaaS",
                pricingSummary = "Freemium 0 zł (<=100 zam.) • Business: 279 zł + 0,99 zł netto/zam. (np. 2 500 zam. = ~2 754 zł/mc)",
                pros = "Gotowe setki integracji kurierskich i marketplace, szybki Asystent Pakowania, brak kosztów utrzymania własnego kodu.",
                cons = "Koszt rośnie liniowo z paczkami; brak obsługi kontenerów Gate CFS, rejestrów celnych T1/MRN i prawdziwej bazy offline na rampie.",
                source = "Źródło: Oficjalny cennik Base.com / publikacje partnerskie (openlinker.io, easyitem.com, 2025/2026).",
                accent = ChromeSilver
            ),
            CommercialComparator(
                name = "InsERT Sello NX",
                tier = "MIKRO / MŚP HANDEL",
                pricingSummary = "299 zł netto/rok za stanowisko + rozliczenie InsPunktami (0,5 pkt / zamówienie wysyłkowe)",
                pros = "Najniższy próg wejścia cenowego w Polsce dla małego handlu paczkowego i ścisła integracja z Subiekt nexo.",
                cons = "Brak mobilnego trybu halowego Gate CFS (kontenery/rampy/plomby/zdjęcia Storage), zależność od ekosystemu Windows/InsERT.",
                source = "Źródło: Oficjalny cennik InsERT (insert.com.pl, sello.pl, 2025/2026).",
                accent = ChromeSilver
            ),
            CommercialComparator(
                name = "Odoo Enterprise (Inventory + Barcode)",
                tier = "MODUŁOWY ERP + WMS",
                pricingSummary = "Standard ~24,90–31,10 USD/uż./mc • Custom ~49–61 USD/uż./mc (Light User ~8,90 USD) • TCO 3l.: ~95–160 tys. zł",
                pros = "Aplikacja Inventory Barcode w cenie licencji, kompletny ERP/księgowość w jednym systemie, otwarta rozbudowa w Pythonie.",
                cons = "Wymaga płatnych dni wdrożeniowych partnera przy logice CFS/T1, słabsza autonomia bez internetu niż natywny SQLite WAL.",
                source = "Źródło: Oficjalny cennik i dokumentacja Odoo (odoo.com/pricing, odoo.com/documentation, 2025/2026).",
                accent = ChromeSilver
            ),
            CommercialComparator(
                name = "Comarch WMS (Zarządzanie + Magazynier)",
                tier = "POLSKI STANDARD MŚP",
                pricingSummary = "Pakiety chmurowe od ok. 500–600 zł netto/mc + wdrożenie zwykle 60–130 tys. zł (TCO 3 lata: ~130–220 tys. zł)",
                pros = "Natywna integracja z Comarch ERP Optima/XL, GS1/SSCC, kompletacja falowa, rozbudowana sieć certyfikowanych wdrożeniowców PL.",
                cons = "Zamknięcie w ekosystemie Comarch ERP, wysokie koszty modyfikacji niestandardowych procesów (np. dedykowany Gate CFS).",
                source = "Źródło: Dokumentacja pomoc.comarch.pl/wms + szacunki partnerów wdrożeniowych PL (systemy-mobilne.pl, kotrak.com, 2025/2026).",
                accent = ChromePlatinum
            ),
            CommercialComparator(
                name = "Streamsoft Verto / Prestiż WMS",
                tier = "ŚREDNI ERP + WMS",
                pricingSummary = "Wycena indywidualna; typowe wdrożenia MŚP/średnie 50–150+ tys. zł netto + opieka (TCO 3l.: ~160–290 tys. zł)",
                pros = "Wspólna baza danych ERP i WMS bez replikacji, aplikacja Android, wsparcie dla RTLS i automatyki magazynowej.",
                cons = "Opłacalne głównie przy wymianie całego ERP w firmie; za ciężkie wdrożeniowo jako punktowe narzędzie 6-stanowiskowe.",
                source = "Źródło: Specyfikacja producenta (streamsoft.pl) + orientacyjne widełki integratorów w Polsce (2025/2026).",
                accent = ChromeSilver
            ),
            CommercialComparator(
                name = "Qguar WMS Pro / Asseco Softlab WMS",
                tier = "HIGH-BAY / 3PL ENTERPRISE",
                pricingSummary = "Qguar start typowo od ~100–150 tys. zł netto • Asseco ~60–500+ tys. zł (TCO 3 lata: ~300–550+ tys. zł)",
                pros = "Zaawansowane algorytmy high-bay, automatyka przenośników, rozliczenia 3PL, ścisłe FEFO/partie i wysoka niezawodność.",
                cons = "Budżet i wielomiesięczny projekt całkowicie nieadekwatne dla zespołu 6 stanowisk na magazynie CFS.",
                source = "Źródło: Dokumentacja Quantum Software (quantum-software.com) & Asseco BS (assecobs.pl) + rynek integratorów PL (2025/2026).",
                accent = MicroStatusError
            ),
            CommercialComparator(
                name = "Zebra TC22 + DNA Cloud MDM & SAP EWM",
                tier = "SPRZĘT AIDC / KORPORACJA",
                pricingSummary = "Zebra TC22: ~3 200–4 500 zł netto/szt. (+DNA Cloud ~50–65 USD/3l.) • SAP EWM Advanced: osobna licencja korporacyjna",
                pros = "Zebra TC22 daje laserowy skaner 1D/2D i odporność IP65/68; SAP EWM Basic działa w cenie core S/4HANA dla grup kapitałowych.",
                cons = "Flota Zebra + MDM podnosi próg sprzętu o ok. 25–35 tys. zł; SAP EWM Advanced to budżet korporacyjny (setki tys. EUR).",
                source = "Źródło: Dystrybutorzy PL (zebrasklep.pl, bcmarket.pl, ers-online.co.uk) oraz oficjalna dokumentacja SAP (sap.com, 2025/2026).",
                accent = ChromeSilver
            )
        )
    }

    val sources = remember {
        listOf(
            AuditSourceEntry("Kod KapiKluska", "Baseline ed32174 → wdrożony 9cdea5a; 17 commitów, 39 plików; CI run 50435194671: success.", "Fakt repo/CI"),
            AuditSourceEntry("Google Cloud / AI", "firebase.google.com/pricing (Firestore Free: 50k odczytów/20k zapisów/dzień; Blaze pay-as-you-go) & ai.google.dev/pricing.", "Cennik publiczny"),
            AuditSourceEntry("SaaS / E-Commerce", "base.com / openlinker.io / easyitem.com (Base.com 279 zł + 0,99 zł/zam.), insert.com.pl / sello.pl (Sello NX 299 zł/rok), odoo.com/pricing.", "Cennik publiczny"),
            AuditSourceEntry("WMS Polska (MŚP/Ent.)", "pomoc.comarch.pl/wms, streamsoft.pl, quantum-software.com, assecobs.pl, sap.com — brak cenników detalicznych; podano widełki partnerów.", "Estymacja partnerów"),
            AuditSourceEntry("Sprzęt Zebra AIDC", "zebrasklep.pl, bcmarket.pl, ers-online.co.uk — orientacyjne ceny TC22 (3,2–4,5 tys. zł netto) i DNA Cloud (50–65 USD / 3 lata).", "Ceny katalogowe PL/EU")
        )
    }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        // 1. Visual Feature Matrix Graphic (8 systems x 5 key dimensions)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(DarkBackground.copy(alpha = 0.78f), RoundedCornerShape(12.dp))
                .border(1.dp, BorderLight, RoundedCornerShape(12.dp))
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("MATRYCA FUNKCJI: KAPIKLUSKA VS 7 SYSTEMÓW", color = ChromePlatinum, fontSize = 9.5.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                AuditTagBadge("8 PLATFORM", ChromeSilver)
            }

            // Header columns
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(SurfaceInput, RoundedCornerShape(6.dp))
                    .padding(horizontal = 6.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("SYSTEM", color = TextMuted, fontSize = 8.8.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1.7f))
                MatrixHeaderCell("OFF", Modifier.weight(0.55f))
                MatrixHeaderCell("CFS", Modifier.weight(0.55f))
                MatrixHeaderCell("AI", Modifier.weight(0.55f))
                MatrixHeaderCell("ZPL", Modifier.weight(0.55f))
                MatrixHeaderCell("ERP", Modifier.weight(0.55f))
                Text("MODEL", color = TextMuted, fontSize = 8.8.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1.1f))
            }

            matrixRows.forEachIndexed { idx, row ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            if (idx == 0) SurfaceCardHighlight
                            else if (idx % 2 == 1) SurfaceDark.copy(alpha = 0.55f)
                            else Color.Transparent,
                            RoundedCornerShape(6.dp)
                        )
                        .padding(horizontal = 6.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        row.name,
                        color = ChromePlatinum,
                        fontSize = 9.2.sp,
                        fontWeight = if (idx == 0) FontWeight.Bold else FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1.7f)
                    )
                    MatrixDotCell(row.offlineFirst, Modifier.weight(0.55f))
                    MatrixDotCell(row.gateCfs, Modifier.weight(0.55f))
                    MatrixDotCell(row.aiVision, Modifier.weight(0.55f))
                    MatrixDotCell(row.zebraZpl, Modifier.weight(0.55f))
                    MatrixDotCell(row.fullErp, Modifier.weight(0.55f))
                    Text(
                        row.priceModel,
                        color = if (idx == 0) ChromePlatinum else TextSecondary,
                        fontSize = 8.8.sp,
                        fontFamily = JetBrainsMonoFontFamily,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1.1f)
                    )
                }
            }
            Text(
                "Legenda: OFF = pełny zapis offline (WAL/Room) • CFS = kontenery/plomby/alejki • AI = OCR Gemini • ZPL = druk etykiet • ERP = księgowość/faktury.",
                color = TextMuted,
                fontSize = 9.sp,
                lineHeight = 12.5.sp
            )
        }

        // 2. Detailed Commercial Comparator Cards with Sources
        comparators.forEach { item ->
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(DarkBackground.copy(alpha = 0.72f), RoundedCornerShape(10.dp))
                    .border(1.dp, BorderDark, RoundedCornerShape(10.dp))
                    .padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(item.name, color = TextPrimary, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                    AuditTagBadge(item.tier, item.accent)
                }
                Text(item.pricingSummary, color = item.accent, fontFamily = JetBrainsMonoFontFamily, fontSize = 9.5.sp, fontWeight = FontWeight.SemiBold)
                Text("PLUSY: ${item.pros}", color = TextSecondary, fontSize = 9.5.sp, lineHeight = 13.5.sp)
                Text("MINUSY: ${item.cons}", color = TextSecondary, fontSize = 9.5.sp, lineHeight = 13.5.sp)
                Text(item.source, color = TextMuted, fontSize = 9.sp, lineHeight = 12.5.sp)
            }
        }

        // 3. Dedicated Verified Sources Card
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(SurfaceInput, RoundedCornerShape(12.dp))
                .border(1.dp, BorderLight, RoundedCornerShape(12.dp))
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(Icons.Filled.Public, contentDescription = null, tint = ChromePlatinum, modifier = Modifier.size(14.dp))
                Text("REJESTR ŹRÓDEŁ I METODOLOGIA RZETELNOŚCI", color = ChromePlatinum, fontSize = 9.8.sp, fontWeight = FontWeight.Bold)
            }
            sources.forEach { s ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(DarkBackground.copy(alpha = 0.6f), RoundedCornerShape(8.dp))
                        .padding(7.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    AuditTagBadge(s.scopeNote, ChromeSilver)
                    Column(modifier = Modifier.weight(1f)) {
                        Text(s.category, color = TextPrimary, fontSize = 9.5.sp, fontWeight = FontWeight.Bold)
                        Text(s.citation, color = TextSecondary, fontSize = 9.sp, lineHeight = 13.sp)
                    }
                }
            }
        }
    }
}

@Composable
internal fun AuditPotentialAndCostPane() {
    val potentialDims = remember {
        listOf(
            PotentialDimension(
                title = "Architektura Offline-First & Odporność Edge",
                score = 0.90f,
                badge = "9.0 / 10",
                summary = "SQLite WAL Outbox (Gate) + Room SyncQueue z exponential backoff i merge (Paczki) daje realną przewagę nad chmurowymi SaaS przy zanikach Wi-Fi na rampie.",
                nextStep = "Dalszy rozwój: testy 8h pełnej zmiany z symulacją utraty zasięgu na 6 urządzeniach.",
                accent = MonochromeTier1
            ),
            PotentialDimension(
                title = "Ekonomia Skalowania na Stanowiska (Zero Per-Seat)",
                score = 0.92f,
                badge = "9.2 / 10",
                summary = "Brak opłat per użytkownik ani prowizji od paczki. Darmowy próg Firestore (50k odczytów/20k zapisów/dzień) wystarcza dla małej brygady, wyżej płatność tylko za ruch.",
                nextStep = "Dalszy rozwój: kontrola budżetu Google Cloud Alerts i archiwizacja starych dokumentów.",
                accent = MonochromeTier1
            ),
            PotentialDimension(
                title = "Integracje Sprzętowe IoT, ZPL II & Sieć LAN",
                score = 0.84f,
                badge = "8.4 / 10",
                summary = "Własny kompilator ZPL II (TCP 9100, ~HS, 7 symbologii) oraz lokalny HTTP :8080 bez zewnętrznego WWW tworzą świetną bazę pod wagi BLE GATT i bramy RFID UHF.",
                nextStep = "Dalszy rozwój: próbne wydruki na docelowej drukarce Zebra ZM600 oraz profil wagi BLE.",
                accent = MonochromeTier2
            ),
            PotentialDimension(
                title = "AI Vision (Firebase AI Logic) & Izolacja Dual App",
                score = 0.85f,
                badge = "8.5 / 10",
                summary = "Pipeline gemini-helium -> 3.5-flash-lite + Schema JSON + 720p/1080p CameraX oraz unikalne ID klonów Xiaomi Dual App dają unikalną elastyczność operacyjną.",
                nextStep = "Dalszy rozwój: ekstrakcja pełnych dokumentów CMR/AWB i kalibracja pewności na prawdziwych etykietach.",
                accent = MonochromeTier2
            ),
            PotentialDimension(
                title = "Gotowość Komercyjna SaaS / Multi-Tenant & ERP API",
                score = 0.58f,
                badge = "5.8 / 10",
                summary = "Największa luka rozwojowa: obecny schemat jest pod 1 organizację (brak izolacji tenantId) i łączy się z ERP wyłącznie przez CSV/IMAP/SMTPS.",
                nextStep = "Dalszy rozwój: dodać konektor REST/API do Subiekt/Optima/ERP oraz warstwę multi-warehouse.",
                accent = MicroStatusWarning
            )
        )
    }

    val potentialBars = remember(potentialDims) {
        potentialDims.map {
            AuditChartBar(
                label = it.title,
                subLabel = it.nextStep,
                value = it.score * 10f,
                displayValue = it.badge,
                color = it.accent
            )
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        // 1. Potential Score Summary Banner + Gauges
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(DarkBackground.copy(alpha = 0.78f), RoundedCornerShape(12.dp))
                .border(1.dp, BorderLight, RoundedCornerShape(12.dp))
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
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
                    Icon(Icons.AutoMirrored.Filled.TrendingUp, contentDescription = null, tint = ChromePlatinum, modifier = Modifier.size(16.dp))
                    Text("OCENA ZADATKÓW I POTENCJAŁU ROZWOJOWEGO", color = ChromePlatinum, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                }
                AuditTagBadge("POTENCJAŁ 8.2/10", ChromePlatinum)
            }
            Text(
                "Kod ma bardzo mocne zadatki na produkt wewnętrzny dla magazynów CFS/przeładunkowych oraz wyspecjalizowany system niszowy — po domknięciu testów na hali i integracji ERP API.",
                color = TextSecondary,
                fontSize = 9.8.sp,
                lineHeight = 13.5.sp
            )
            AuditHorizontalBarChart(bars = potentialBars, maxValue = 10f)
        }

        // 2. Detailed Dimension Cards (Strengths vs Barriers)
        potentialDims.forEach { dim ->
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(DarkBackground.copy(alpha = 0.72f), RoundedCornerShape(10.dp))
                    .border(1.dp, if (dim.score < 0.75f) dim.accent.copy(alpha = 0.45f) else BorderDark, RoundedCornerShape(10.dp))
                    .padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = if (dim.score >= 0.75f) Icons.Filled.Verified else Icons.Filled.Warning,
                            contentDescription = null,
                            tint = dim.accent,
                            modifier = Modifier.size(13.dp)
                        )
                        Text(dim.title, color = TextPrimary, fontSize = 10.2.sp, fontWeight = FontWeight.Bold)
                    }
                    AuditTagBadge(dim.badge, dim.accent)
                }
                Text(dim.summary, color = TextSecondary, fontSize = 9.5.sp, lineHeight = 13.5.sp)
                Text(dim.nextStep, color = dim.accent, fontSize = 9.2.sp, fontWeight = FontWeight.SemiBold)
            }
        }

        // 3. Include existing honest WBS Valuation Card directly underneath so users keep cost context
        AuditValuationWbsPane()
    }
}

@Composable
private fun AuditTopologyCanvas(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val pad = w * 0.03f
        val colGap = w * 0.035f
        val colW = (w - pad * 2f - colGap * 2f) / 3f

        // Layer bands
        val topY = h * 0.07f
        val topH = h * 0.24f
        val midY = h * 0.39f
        val midH = h * 0.24f
        val botY = h * 0.71f
        val botH = h * 0.22f

        // Draw connecting vertical arrows (Top -> Mid -> Bot)
        for (col in 0..2) {
            val cx = pad + col * (colW + colGap) + colW / 2f
            drawFlowArrow(Offset(cx, topY + topH), Offset(cx, midY), MonochromeTier2.copy(alpha = 0.85f))
            drawFlowArrow(Offset(cx, midY + midH), Offset(cx, botY), MonochromeTier1.copy(alpha = 0.85f))
        }
        // Horizontal sync bridge in middle layer
        drawFlowArrow(
            Offset(pad + colW, midY + midH / 2f),
            Offset(pad + colW + colGap, midY + midH / 2f),
            MonochromeTier3
        )
        drawFlowArrow(
            Offset(pad + colW * 2f + colGap, midY + midH / 2f),
            Offset(pad + colW * 2f + colGap * 2f, midY + midH / 2f),
            MonochromeTier3
        )

        // Top row: UI Modules (Stepped Neutral Graphite + Crisp Borders)
        drawSchemaNode(pad, topY, colW, topH, MonochromeTier1, SurfaceCardHighlight)
        drawSchemaNode(pad + colW + colGap, topY, colW, topH, MonochromeTier2, SurfaceDarkElevated)
        drawSchemaNode(pad + (colW + colGap) * 2f, topY, colW, topH, MonochromeTier3, SurfaceVariantDark)

        // Mid row: Local Persistence & Outbox
        drawSchemaNode(pad, midY, colW, midH, MonochromeTier2, SurfaceDarkElevated)
        drawSchemaNode(pad + colW + colGap, midY, colW, midH, MonochromeTier1, SurfaceCardHighlight)
        drawSchemaNode(pad + (colW + colGap) * 2f, midY, colW, midH, MonochromeTier2, SurfaceDarkElevated)

        // Bottom row: Cloud + Hardware I/O
        drawSchemaNode(pad, botY, colW, botH, MonochromeTier3, SurfaceVariantDark)
        drawSchemaNode(pad + colW + colGap, botY, colW, botH, MonochromeTier1, SurfaceCardHighlight)
        drawSchemaNode(pad + (colW + colGap) * 2f, botY, colW, botH, MonochromeTier3, SurfaceVariantDark)
    }
}

@Composable
private fun AuditDataFlowCanvas(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val padX = w * 0.04f
        val boxW = w * 0.25f
        val boxH = h * 0.56f
        val y = (h - boxH) / 2f
        val gap = (w - padX * 2f - boxW * 3f) / 2f

        val x1 = padX
        val x2 = padX + boxW + gap
        val x3 = padX + (boxW + gap) * 2f

        drawFlowArrow(Offset(x1 + boxW, y + boxH / 2f), Offset(x2, y + boxH / 2f), MonochromeTier1)
        drawFlowArrow(Offset(x2 + boxW, y + boxH / 2f), Offset(x3, y + boxH / 2f), MonochromeTier2)

        drawSchemaNode(x1, y, boxW, boxH, MonochromeTier1, SurfaceCardHighlight)
        drawSchemaNode(x2, y, boxW, boxH, MonochromeTier2, SurfaceDarkElevated)
        drawSchemaNode(x3, y, boxW, boxH, MonochromeTier3, SurfaceVariantDark)

        // Indicator pulses along pipeline nodes
        val cy = y + boxH / 2f
        drawCircle(MonochromeTier1, radius = 5.5f, center = Offset(x1 + boxW * 0.22f, cy))
        drawCircle(MonochromeTier2, radius = 5.5f, center = Offset(x2 + boxW * 0.22f, cy))
        drawCircle(MonochromeTier3, radius = 5.5f, center = Offset(x3 + boxW * 0.22f, cy))
    }
}

private fun DrawScope.drawSchemaNode(
    x: Float,
    y: Float,
    w: Float,
    h: Float,
    border: Color,
    fill: Color
) {
    drawRoundRect(
        brush = Brush.verticalGradient(listOf(fill.copy(alpha = 0.95f), DarkBackgroundElevated)),
        topLeft = Offset(x, y),
        size = Size(w, h),
        cornerRadius = CornerRadius(12f, 12f)
    )
    drawRoundRect(
        color = border.copy(alpha = 0.85f),
        topLeft = Offset(x, y),
        size = Size(w, h),
        cornerRadius = CornerRadius(12f, 12f),
        style = Stroke(width = 2f)
    )
    // Top accent bar inside node
    drawRoundRect(
        color = border.copy(alpha = 0.7f),
        topLeft = Offset(x + 8f, y + 6f),
        size = Size((w - 16f).coerceAtLeast(8f), 4f),
        cornerRadius = CornerRadius(4f, 4f)
    )
}

private fun DrawScope.drawFlowArrow(
    start: Offset,
    end: Offset,
    color: Color
) {
    drawLine(
        color = color,
        start = start,
        end = end,
        strokeWidth = 2.4f,
        cap = StrokeCap.Round
    )
    val dx = end.x - start.x
    val dy = end.y - start.y
    val path = Path()
    if (kotlin.math.abs(dx) >= kotlin.math.abs(dy)) {
        val dir = if (dx >= 0f) 1f else -1f
        path.moveTo(end.x, end.y)
        path.lineTo(end.x - 8f * dir, end.y - 4.5f)
        path.lineTo(end.x - 8f * dir, end.y + 4.5f)
    } else {
        val dir = if (dy >= 0f) 1f else -1f
        path.moveTo(end.x, end.y)
        path.lineTo(end.x - 4.5f, end.y - 8f * dir)
        path.lineTo(end.x + 4.5f, end.y - 8f * dir)
    }
    path.close()
    drawPath(path, color = color)
}

@Composable
private fun SchemaLegendRow(tag: String, text: String, accent: Color) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(SurfaceDark.copy(alpha = 0.65f), RoundedCornerShape(7.dp))
            .padding(horizontal = 8.dp, vertical = 5.dp),
        horizontalArrangement = Arrangement.spacedBy(7.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        AuditTagBadge(tag, accent)
        Text(text, color = TextSecondary, fontSize = 9.2.sp, lineHeight = 13.sp, modifier = Modifier.weight(1f))
    }
}

@Composable
private fun PipelineStepPill(step: String, detail: String, accent: Color, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .background(SurfaceInput, RoundedCornerShape(8.dp))
            .border(1.dp, accent.copy(alpha = 0.45f), RoundedCornerShape(8.dp))
            .padding(7.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(step, color = accent, fontSize = 9.sp, fontWeight = FontWeight.Bold)
        Text(detail, color = TextSecondary, fontSize = 8.8.sp, lineHeight = 12.sp)
    }
}

@Composable
private fun MatrixHeaderCell(label: String, modifier: Modifier = Modifier) {
    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        Text(label, color = TextMuted, fontSize = 8.8.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun MatrixDotCell(supported: Boolean, modifier: Modifier = Modifier) {
    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        Icon(
            imageVector = if (supported) Icons.Filled.CheckCircle else Icons.Filled.Warning,
            contentDescription = if (supported) "Wspierane" else "Brak",
            tint = if (supported) ChromePlatinum else TextMuted.copy(alpha = 0.55f),
            modifier = Modifier.size(11.dp)
        )
    }
}
