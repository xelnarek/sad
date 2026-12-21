package com.example.ui.theme

import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor

// Obsidian Steel Design System (60/30/10, WCAG AA):
// Dimensional dark graphite hierarchy with subtle top-edge specular border and vertical surface depth — zero white cards, zero neon glow.
// Compose alpha format is 0xAARRGGBB (alpha first).

// --- Canonical Obsidian Steel Tokens ---
val SteelCanvas = Color(0xFF0B0E12)
val SteelChrome = Color(0xFF0F1318)
val SteelSurface1 = Color(0xFF141920)
val SteelSurfaceTop = Color(0xFF1A212B)
val SteelSurfaceBottom = Color(0xFF11161D)
val SteelSurface2 = Color(0xFF1B222C)
val SteelSurface3 = Color(0xFF232C38)
val SteelBorder = Color(0xFF26303D)
val SteelBorderOverlay = Color(0xFF313E50)
val SteelBorderFocus = Color(0xFF465870)
val SteelTopEdgeSpecular = Color(0x26E3E8EF)

val SteelTextPrimary = Color(0xFFE3E8EF)    // ~15% (titles, KPI values, active input text, secondary btn label)
val SteelTextSecondary = Color(0xFF97A3B4)  // ~55% (menus, rows, descriptions, standard icons)
val SteelTextMuted = Color(0xFF8896AA)      // ~30% (labels, units, dates, hints, inactive icons)
val SteelTextDisabled = Color(0xFF6E7D92)   // >= 3.4:1 contrast even on #232C38

val SteelAccent = Color(0xFF6B9EC8)         // Steel blue accent
val SteelAccentHover = Color(0xFF82B0D6)
val SteelOnAccent = Color(0xFF0B0E12)
val SteelAccentSoft = Color(0x1F6B9EC8)     // 12% alpha
val SteelAccentBorder = Color(0x666B9EC8)   // 40% alpha
val SteelScrim = Color(0xA6000000)          // 65% alpha

val SteelSuccess = Color(0xFF3BB273)        // Noble Emerald
val SteelSuccessSoft = Color(0x1F3BB273)
val SteelWarning = Color(0xFFD6983A)        // Noble Amber
val SteelWarningSoft = Color(0x1FD6983A)
val SteelViolet = Color(0xFF9B86DB)         // Noble Amethyst Violet
val SteelVioletSoft = Color(0x1F9B86DB)
val SteelDanger = Color(0xFFE06C6C)         // Noble Coral
val SteelDangerSoft = Color(0x1FE06C6C)
val SteelInfo = Color(0xFF6B9EC8)
val SteelInfoSoft = Color(0x1F6B9EC8)

// Dedicated thermal label paper exception (Zebra 100x150mm preview & barcode ONLY)
val ThermalPaperWhite = Color(0xFFF6F6F2)
val ThermalInkBlack = Color(0xFF101318)
val ThermalInkMuted = Color(0xFF4B5563)

// --- Layer 1: Workspace Canvas ---
val DarkBackground = SteelCanvas
val CanvasBackdropTop = SteelCanvas
val CanvasBackdropBottom = SteelCanvas
val DarkBackgroundElevated = SteelSurface2
val BorderOnCanvas = SteelBorder

// Typography rendered directly on the dark canvas
val CanvasTextPrimary = SteelTextPrimary
val CanvasTextSecondary = SteelTextSecondary
val CanvasTextMuted = SteelTextMuted

// --- Layer 2: Dimensional Graphite Surfaces (Cards, Modals, Forms, Sub-menus) ---
val SurfaceDark = SteelSurface1
val SurfaceCard = SteelSurface1
val SurfaceGlass = SteelSurface1
val SurfaceObsidianGlass = SteelCanvas
val SurfaceVariantDark = SteelSurface2
val SurfaceDarkElevated = SteelSurface2
val SurfaceCardHighlight = SteelSurface3
val SurfaceInput = SteelSurface2

// --- Steel Accent Aliases ---
val ChromePlatinum = SteelTextPrimary
val ChromeSilver = SteelTextSecondary
val ChromeMuted = SteelTextMuted
val AccentBlue = SteelAccent
val AccentCyan = SteelAccentHover

// --- Crisp 1dp Structural Borders ---
val BorderDark = SteelBorder
val BorderSecondary = SteelBorderOverlay
val BorderLight = SteelBorderOverlay
val BorderActive = SteelAccent
val BorderGlow = SteelAccentBorder
val BorderSpecular = SteelBorderOverlay
val BorderAmber = SteelWarning
val BorderGreen = SteelSuccess
val BorderPurple = SteelViolet.copy(alpha = 0.55f)

// --- Typography Tokens (WCAG AA) ---
val TextPrimary = SteelTextPrimary
val TextSecondary = SteelTextSecondary
val TextMuted = SteelTextMuted
val TextDisabled = SteelTextDisabled
val TextAccent = SteelAccent
val OnNeonInk = SteelOnAccent

// --- Explicit Button Tokens (Primary: Steel Blue #6B9EC8, zero harsh white CTA) ---
val ButtonPrimaryBg = SteelAccent
val ButtonPrimaryPressed = SteelAccentHover
val ButtonPrimaryText = SteelOnAccent
val ButtonSecondaryBg = SteelSurface2
val ButtonSecondaryBorder = SteelBorderOverlay
val ButtonSecondaryText = SteelTextPrimary

// --- Layer 0: Dedicated Chrome Tokens (TopBar, BottomBar, NavigationRail) ---
val ChromeBarSurface = SteelChrome
val ChromeBarElevated = SteelSurface2
val ChromeBarIndicator = SteelAccent
val ChromeBarBorder = SteelBorder
val ChromeBarBorderLight = SteelBorderOverlay
val ChromeBarText = SteelTextPrimary
val ChromeBarSecondary = SteelTextSecondary
val ChromeBarMuted = SteelTextMuted

// --- Live Camera Viewfinder Tokens ---
val ScannerViewfinderBg = SteelCanvas
val ScannerViewfinderHudBg = Color(0xCC0B0E12)
val ScannerViewfinderBorder = SteelBorderOverlay
val ScannerViewfinderLaser = SteelAccent
val ScannerViewfinderText = SteelTextPrimary

// Modal backdrop scrim
val ModalScrimColor = SteelScrim

// Neutral graphite scale
val MonochromeTier1 = SteelTextPrimary
val MonochromeTier2 = SteelTextSecondary
val MonochromeTier3 = SteelTextMuted
val MonochromeTier4 = SteelTextDisabled
val MonochromeTier5 = SteelBorderOverlay

// Semantic status tokens
val MicroStatusLive = SteelSuccess
val MicroStatusWarning = SteelWarning
val MicroStatusError = SteelDanger

// Distinct 5-accent segment mapping (Emerald, SteelBlue, Amber, Violet, Coral)
val SegmentEmerald = SteelSuccess
val SegmentCyan = SteelAccent
val SegmentAmber = SteelWarning
val SegmentViolet = SteelViolet
val SegmentCoral = SteelDanger
val SegmentOrchid = SteelAccentHover

val BarScanObsidian = SteelChrome
val BarScanGraphite = SteelSurface2
val BarScanGleam = SteelSuccess

val BarImportObsidian = SteelChrome
val BarImportGraphite = SteelSurface2
val BarImportGleam = SteelAccent

val BarT1Obsidian = SteelChrome
val BarT1Graphite = SteelSurface2
val BarT1Gleam = SteelWarning

val BarDbObsidian = SteelChrome
val BarDbGraphite = SteelSurface2
val BarDbGleam = SteelViolet

val BarReportObsidian = SteelChrome
val BarReportGraphite = SteelSurface2
val BarReportGleam = SteelDanger

val BarWebObsidian = SteelChrome
val BarWebGraphite = SteelSurface2
val BarWebGleam = SteelAccentHover

val BarPlatinumObsidian = SteelChrome
val BarPlatinumGraphite = SteelSurface2
val BarPlatinumGleam = SteelAccent

// Distinct Sector & Courier Semantic Aliases (so adjacent badges never blend together)
val NeonPaton = SteelSuccess
val NeonB25 = SteelAccent
val SectorB25 = SteelAccent
val NeonB10 = SteelViolet
val NeonWc = SteelDanger
val NeonZostaje = SteelSuccess
val NeonError = SteelDanger
val NeonIssued = SteelAccent
val StatusWarning = SteelWarning
val ZoneViolet = SteelViolet
val AdrAmber = SteelWarning
val GlobalAmberGold = SteelWarning
val GlobalAmberBright = SteelWarning

val CarrierDhlYellow = SteelWarning
val CarrierDhlRed = SteelDanger
val CarrierFedExPurple = SteelViolet
val CarrierFedExOrange = SteelWarning

// Subtle dimensional card brushes (no harsh neon glow)
val CanvasBackdropBrush: Brush = SolidColor(SteelCanvas)
val CardGradientDark: Brush = Brush.verticalGradient(listOf(SteelSurfaceTop, SteelSurfaceBottom))
val SurfaceGradientCard: Brush = Brush.verticalGradient(listOf(SteelSurfaceTop, SteelSurface1))
val GlowGradientCyan: Brush = SolidColor(SteelSurface2)
val GlowGradientGreen: Brush = SolidColor(SteelSurface2)
val GlowGradientAmber: Brush = SolidColor(SteelSurface2)
val GlowGradientViolet: Brush = SolidColor(SteelSurface2)
val HeaderGradient: Brush = SolidColor(SteelChrome)
val SpecularBorderBrush: Brush = SolidColor(SteelBorder)
