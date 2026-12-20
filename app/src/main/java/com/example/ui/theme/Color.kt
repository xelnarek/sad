package com.example.ui.theme

import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor

// Industrial dark graphite palette: matte black, graphite cards, white primary ink — zero neon/rainbow.
val DarkBackground = Color(0xFF0B0C0E)         // Tło główne (mat czerń)
val DarkBackgroundElevated = Color(0xFF101215) // Pośrednie tło techniczne
val SurfaceDark = Color(0xFF141619)            // Karty / panele (grafit)
val SurfaceCard = SurfaceDark
val SurfaceGlass = SurfaceDark
val SurfaceObsidianGlass = DarkBackground
val SurfaceVariantDark = Color(0xFF1D2025)     // Hover / aktywne / przycisk drugi
val SurfaceDarkElevated = Color(0xFF1D2025)
val SurfaceCardHighlight = Color(0xFF23272E)   // Lekko jaśniejszy aktywny grafit
val SurfaceInput = Color(0xFF0F1114)

// Neutral monochrome highlights and button tokens
val ChromePlatinum = Color(0xFFF4F5F6)
val ChromeSilver = Color(0xFF9CA3AF)
val ChromeMuted = Color(0xFF6B7280)
val AccentBlue = Color(0xFFF4F5F6)
val AccentCyan = Color(0xFF9CA3AF)

// Flat 1dp industrial borders (no glow, no rainbow gradients)
val BorderDark = Color(0xFF272B31)             // Obramowanie 1dp
val BorderSecondary = Color(0xFF2F353D)        // Obrys drugiego przycisku
val BorderLight = Color(0xFF3E444D)            // Aktywny obrys (grafitowy)
val BorderActive = Color(0xFFE5E7EB)           // Aktywny obrys (biały)
val BorderGlow = BorderActive
val BorderSpecular = BorderLight
val BorderAmber = BorderLight
val BorderGreen = BorderLight
val BorderPurple = BorderLight

// High-contrast monochrome typography
val TextPrimary = Color(0xFFF4F5F6)            // Tekst główny (biel)
val TextSecondary = Color(0xFF9CA3AF)          // Tekst poboczny (popiel)
val TextMuted = Color(0xFF6B7280)              // Tekst meta (ciemny szary)
val TextAccent = Color(0xFFF4F5F6)
val OnNeonInk = Color(0xFF0B0C0E)              // Ciemny tekst na białym przycisku

// Explicit button tokens
val ButtonPrimaryBg = Color(0xFFF4F5F6)
val ButtonPrimaryText = Color(0xFF0B0C0E)
val ButtonSecondaryBg = Color(0xFF1D2025)
val ButtonSecondaryBorder = Color(0xFF2F353D)
val ButtonSecondaryText = Color(0xFFF4F5F6)

// Neutral graphite scale
val MonochromeTier1 = Color(0xFFF4F5F6)
val MonochromeTier2 = Color(0xFFE5E7EB)
val MonochromeTier3 = Color(0xFF9CA3AF)
val MonochromeTier4 = Color(0xFF6B7280)
val MonochromeTier5 = Color(0xFF3E444D)

// Semantic status colors — strictly for small 6-8dp dots, icons, or thin badges
val MicroStatusLive = Color(0xFF22C55E)        // OK / online (stonowany)
val MicroStatusWarning = Color(0xFFD97706)     // Uwaga / czeka (bursztyn)
val MicroStatusError = Color(0xFFEF4444)       // Błąd / SLA / usuń (czerwień)

// Compatibility aliases mapped strictly to industrial graphite + restrained semantic dots
val SegmentEmerald = MicroStatusLive
val SegmentCyan = ChromePlatinum
val SegmentAmber = MicroStatusWarning
val SegmentViolet = ChromeSilver
val SegmentCoral = MicroStatusError
val SegmentOrchid = ChromeSilver

// Navigation/module surfaces unified to flat graphite (eliminates rainbow cards across stages)
val BarScanObsidian = SurfaceDark
val BarScanGraphite = SurfaceVariantDark
val BarScanGleam = ChromePlatinum

val BarImportObsidian = SurfaceDark
val BarImportGraphite = SurfaceVariantDark
val BarImportGleam = ChromePlatinum

val BarT1Obsidian = SurfaceDark
val BarT1Graphite = SurfaceVariantDark
val BarT1Gleam = ChromePlatinum

val BarDbObsidian = SurfaceDark
val BarDbGraphite = SurfaceVariantDark
val BarDbGleam = ChromePlatinum

val BarReportObsidian = SurfaceDark
val BarReportGraphite = SurfaceVariantDark
val BarReportGleam = ChromePlatinum

val BarWebObsidian = SurfaceDark
val BarWebGraphite = SurfaceVariantDark
val BarWebGleam = ChromePlatinum

val BarPlatinumObsidian = SurfaceDark
val BarPlatinumGraphite = SurfaceVariantDark
val BarPlatinumGleam = ChromePlatinum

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

// Carrier accents restrained to industrial monochrome / semantic indicators
val CarrierDhlYellow = MicroStatusWarning
val CarrierDhlRed = MicroStatusError
val CarrierFedExPurple = ChromeSilver
val CarrierFedExOrange = MicroStatusWarning

// Flat brushes replacing multi-stop gradients and neon glows for smooth 120 Hz rendering
val CardGradientDark: Brush = SolidColor(SurfaceDark)
val SurfaceGradientCard: Brush = SolidColor(SurfaceDark)
val GlowGradientCyan: Brush = SolidColor(SurfaceVariantDark)
val GlowGradientGreen: Brush = SolidColor(SurfaceVariantDark)
val GlowGradientAmber: Brush = SolidColor(SurfaceVariantDark)
val GlowGradientViolet: Brush = SolidColor(SurfaceVariantDark)
val HeaderGradient: Brush = SolidColor(DarkBackground)
val SpecularBorderBrush: Brush = SolidColor(BorderDark)
