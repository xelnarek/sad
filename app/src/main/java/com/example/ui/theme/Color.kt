package com.example.ui.theme

import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor

// Architectural Anthracite, Obsidian & Pure White HD palette:
// Deep toned anthracite workspace backdrop, obsidian-black navigation chrome,
// crisp pure white floating cards/dialogs/sub-menus with 1dp borders and subtle tonal shadow.

// Layer 1: Anthracite Workspace Canvas (behind cards)
val DarkBackground = Color(0xFF1B2028)         // Głębokie antracytowe tło robocze
val CanvasBackdropTop = Color(0xFF151920)      // Górny ton głębi antracytu
val CanvasBackdropBottom = Color(0xFF222833)   // Dolny ton przejścia HD
val DarkBackgroundElevated = Color(0xFF252C38) // Podniesiona powierzchnia antracytowa na płótnie
val BorderOnCanvas = Color(0xFF313A49)         // Wyraźna linia separacji bezpośrednio na antracycie

// Typography rendered directly on the dark anthracite canvas (outside white cards)
val CanvasTextPrimary = Color(0xFFF4F6FA)      // Czysta biel typografii na antracycie
val CanvasTextSecondary = Color(0xFFC2CBD8)    // Chłodny łupek podtytułów na antracycie
val CanvasTextMuted = Color(0xFF8E9BB0)        // Stonowana etykieta meta na antracycie

// Layer 2: Pure White Cards, Dialogs, Forms & Sub-Menus
val SurfaceDark = Color(0xFFFFFFFF)            // Karty / panele / dialogi / podmenu (czysta biel HD)
val SurfaceCard = SurfaceDark
val SurfaceGlass = SurfaceDark
val SurfaceObsidianGlass = DarkBackground
val SurfaceVariantDark = Color(0xFFEFF2F7)     // Chłodny porcelanowy łupek (sub-panele, nagłówki tabel, wybrane kafle)
val SurfaceDarkElevated = Color(0xFFF4F6FA)    // Delikatnie wyniesiona sekcja wewnątrz białej karty
val SurfaceCardHighlight = Color(0xFFE3E8F0)   // Aktywne tło / wyróżniony wiersz / chip
val SurfaceInput = Color(0xFFF4F6FA)           // Pola tekstowe i formularze

// High-contrast obsidian & steel accents (for white surfaces)
val ChromePlatinum = Color(0xFF131820)         // Główny obsydianowy akcent na bieli
val ChromeSilver = Color(0xFF475569)           // Wtórny stalowy łupek
val ChromeMuted = Color(0xFF647082)            // Stonowany szary techniczny
val AccentBlue = Color(0xFF131820)
val AccentCyan = Color(0xFF475569)

// Crisp 1dp architectural borders (razor-sharp separation)
val BorderDark = Color(0xFFCBD3DF)             // Obramowanie 1dp kart i separatorów
val BorderSecondary = Color(0xFFB3BDCC)        // Obrys drugiego przycisku / formularzy
val BorderLight = Color(0xFF99A5B8)            // Wzmocniony neutralny obrys
val BorderActive = Color(0xFF0F131A)           // Aktywny obrys (obsydianowa czerń 1.5dp)
val BorderGlow = BorderActive
val BorderSpecular = BorderLight
val BorderAmber = BorderLight
val BorderGreen = BorderLight
val BorderPurple = BorderLight

// High-contrast typography on white cards (WCAG AAA)
val TextPrimary = Color(0xFF0F131A)            // Tekst główny (głęboki obsydian >17:1)
val TextSecondary = Color(0xFF394252)          // Tekst poboczny (ciemny grafit >9:1)
val TextMuted = Color(0xFF5A6577)              // Tekst meta (stalowy >5.5:1)
val TextAccent = Color(0xFF10141B)
val OnNeonInk = Color(0xFFFFFFFF)              // Biały atrament na ciemnych przyciskach CTA i badge'ach

// Explicit button tokens
val ButtonPrimaryBg = Color(0xFF10141B)        // Główny przycisk CTA (głęboka czerń obsydianu)
val ButtonPrimaryText = Color(0xFFFFFFFF)      // Biała etykieta na CTA
val ButtonSecondaryBg = Color(0xFFFFFFFF)      // Drugi przycisk (czysta biel)
val ButtonSecondaryBorder = Color(0xFFB3BDCC)  // Wyraźna ramka 1dp
val ButtonSecondaryText = Color(0xFF10141B)    // Obsydianowa etykieta

// Layer 0: Dedicated Deep Obsidian Navigation Chrome tokens (TopBar, BottomBar, NavigationRail)
val ChromeBarSurface = Color(0xFF101318)       // Głęboka obsydianowa czerń-grafit ramy nawigacji
val ChromeBarElevated = Color(0xFF1C212B)      // Aktywna pigułka statusu na pasku
val ChromeBarIndicator = Color(0xFF2B3340)     // Wskaźnik aktywnej zakładki
val ChromeBarBorder = Color(0xFF282F3C)        // Ostra linia 1dp na ramie
val ChromeBarBorderLight = Color(0xFF3E4859)   // Wyraźniejszy obrys pigułki
val ChromeBarText = Color(0xFFF8FAFC)          // Czysta biała typografia i ikony na ramie
val ChromeBarSecondary = Color(0xFFD0D7E2)     // Srebrzysto-popielaty tekst poboczny na ramie
val ChromeBarMuted = Color(0xFF919DAE)         // Stonowane nieaktywne ikony i etykiety

// Dedicated Dark Live Camera Viewfinder tokens (maksymalny kontrast dla lasera i HUD)
val ScannerViewfinderBg = Color(0xFF0D1015)
val ScannerViewfinderHudBg = Color(0xD90D1015)
val ScannerViewfinderBorder = Color(0xFF384152)
val ScannerViewfinderLaser = Color(0xFFF8FAFC)
val ScannerViewfinderText = Color(0xFFF8FAFC)

// Classy translucent modal backdrop scrim (used behind sheets & full-screen overlays)
val ModalScrimColor = Color(0xFF090B0F)

// Neutral graphite scale
val MonochromeTier1 = Color(0xFF0F131A)
val MonochromeTier2 = Color(0xFF272E3A)
val MonochromeTier3 = Color(0xFF434D5D)
val MonochromeTier4 = Color(0xFF647082)
val MonochromeTier5 = Color(0xFFCBD3DF)

// Semantic status colors — refined, crisp & high-contrast on white and obsidian surfaces
val MicroStatusLive = Color(0xFF15803D)        // OK / online / ZOSTAJE (głęboki szmaragd)
val MicroStatusWarning = Color(0xFFC25E00)     // Uwaga / czeka / DHL (stonowany bursztyn)
val MicroStatusError = Color(0xFFC81E1E)       // Błąd / SLA / WC / usuń (wyraźny karmazyn)

// Compatibility aliases mapped strictly to graphite + restrained semantic dots
val SegmentEmerald = MicroStatusLive
val SegmentCyan = ChromePlatinum
val SegmentAmber = MicroStatusWarning
val SegmentViolet = ChromeSilver
val SegmentCoral = MicroStatusError
val SegmentOrchid = ChromeSilver

// Navigation/module surfaces unified to architectural obsidian chrome
val BarScanObsidian = ChromeBarSurface
val BarScanGraphite = ChromeBarElevated
val BarScanGleam = ChromeBarText

val BarImportObsidian = ChromeBarSurface
val BarImportGraphite = ChromeBarElevated
val BarImportGleam = ChromeBarText

val BarT1Obsidian = ChromeBarSurface
val BarT1Graphite = ChromeBarElevated
val BarT1Gleam = ChromeBarText

val BarDbObsidian = ChromeBarSurface
val BarDbGraphite = ChromeBarElevated
val BarDbGleam = ChromeBarText

val BarReportObsidian = ChromeBarSurface
val BarReportGraphite = ChromeBarElevated
val BarReportGleam = ChromeBarText

val BarWebObsidian = ChromeBarSurface
val BarWebGraphite = ChromeBarElevated
val BarWebGleam = ChromeBarText

val BarPlatinumObsidian = ChromeBarSurface
val BarPlatinumGraphite = ChromeBarElevated
val BarPlatinumGleam = ChromeBarText

// Semantic domain aliases
val NeonPaton = ChromeSilver
val NeonB25 = ChromeSilver
val SectorB25 = ChromeSilver
val NeonB10 = ChromeSilver
val NeonWc = MicroStatusError
val NeonZostaje = MicroStatusLive
val NeonError = MicroStatusError
val NeonIssued = MicroStatusLive
val StatusWarning = MicroStatusWarning
val ZoneViolet = ChromeSilver
val AdrAmber = MicroStatusWarning
val GlobalAmberGold = MicroStatusWarning
val GlobalAmberBright = MicroStatusWarning

// Carrier accents restrained to crisp high-contrast industrial tones
val CarrierDhlYellow = MicroStatusWarning
val CarrierDhlRed = MicroStatusError
val CarrierFedExPurple = ChromeSilver
val CarrierFedExOrange = MicroStatusWarning

// Clean HD tonal brushes for canvas & crisp surface fills
val CanvasBackdropBrush: Brush = Brush.verticalGradient(
    colors = listOf(CanvasBackdropTop, DarkBackground, CanvasBackdropBottom)
)
val CardGradientDark: Brush = SolidColor(SurfaceDark)
val SurfaceGradientCard: Brush = SolidColor(SurfaceDark)
val GlowGradientCyan: Brush = SolidColor(SurfaceVariantDark)
val GlowGradientGreen: Brush = SolidColor(SurfaceVariantDark)
val GlowGradientAmber: Brush = SolidColor(SurfaceVariantDark)
val GlowGradientViolet: Brush = SolidColor(SurfaceVariantDark)
val HeaderGradient: Brush = SolidColor(ChromeBarSurface)
val SpecularBorderBrush: Brush = SolidColor(BorderDark)
