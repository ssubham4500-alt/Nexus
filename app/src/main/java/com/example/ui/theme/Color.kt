package com.example.ui.theme

import androidx.compose.ui.graphics.Color

// =======================================================================
// NEXUS — CLEAN WHITE THEME + REAL iOS 26 LIQUID GLASS + GOOGLE PALETTE
// =======================================================================

// Pure White to Ultra-Light Neutral Canvas
val GlassCanvasTop = Color(0xFFFFFFFF)
val GlassCanvasMid = Color(0xFFFCFDFF)
val GlassCanvasBottom = Color(0xFFF6F8FC)

// Soft Colorful Ambient Blobs for Glass Refraction (15–25% opacity)
val GlassBlobBlue = Color(0x366BB8FF)       // ~21% sky blue
val GlassBlobPink = Color(0x2EFF9ED8)       // ~18% blossom pink
val GlassBlobLavender = Color(0x33B5A6FF)   // ~20% lavender
val GlassBlobAqua = Color(0x267CE8FF)       // ~15% soft aqua

// Real Liquid Glass Translucent Tints (8–18% white over live blurred backdrop; 72% fallback)
val GlassSurfacePrimary = Color(0x24FFFFFF)     // ~14% transparent glass tint
val GlassSurfaceElevated = Color(0x2BFFFFFF)    // ~17% transparent glass tint
val GlassSurfaceSecondary = Color(0x1CFFFFFF)   // ~11% ultra-clear glass tint
val GlassSurfaceSubtle = Color(0x1FFFFFFF)      // ~12% pill track tint
val GlassSurfaceSheet = Color(0xECFFFFFF)       // ~92% frosted modal sheet
val GlassFallbackSurface = Color(0xB8FFFFFF)    // ~72% fallback when blur unsupported

// Chromatic Glass Rim Palette (White -> Light Blue -> Pink -> Lavender -> White)
val GlassBorderSpecularTop = Color(0xEBFFFFFF)
val GlassRimBlue = Color(0xFFB3E0FF)
val GlassRimPink = Color(0xFFFFC6E8)
val GlassRimLavender = Color(0xFFC9C2FF)
val GlassBorderHairline = Color(0x24FFFFFF)
val GlassBorderSubtle = Color(0x180F172A)
val GlassDivider = Color(0x160F172A)

// Wide Soft Diffuse Drop Shadow (8–10% black, 24dp blur, offset y=6dp)
val GlassShadowAmbient = Color(0x17000000)      // ~9% black
val GlassShadowBlue = Color(0x1E007AFF)

// Typography Colors (dark & crisp on transparent light glass)
val GlassTextPrimary = Color(0xFF0F172A)
val GlassTextSecondary = Color(0xFF475569)
val GlassTextTertiary = Color(0xFF64748B)
val GoogleLinkBlue = Color(0xFF1A0DAB)

// iOS Blue & Vibrant Google-Style Multi-Color Palette
val NexusCobalt = Color(0xFF007AFF)
val NexusGoogleBlue = Color(0xFF1A73E8)
val NexusGoogleRed = Color(0xFFEA4335)
val NexusGoogleYellow = Color(0xFFFBBC05)
val NexusGoogleGreen = Color(0xFF34A853)
val NexusVibrantPurple = Color(0xFF8B5CF6)
val NexusVibrantTeal = Color(0xFF0D9488)
val NexusVibrantOrange = Color(0xFFF97316)
val NexusVibrantPink = Color(0xFFEC4899)

val NexusMultiColorStops = listOf(
    NexusGoogleBlue,
    NexusVibrantPurple,
    NexusGoogleRed,
    NexusGoogleYellow,
    NexusGoogleGreen
)

val NexusAzure = Color(0xFF0A84FF)
val NexusCyan = Color(0xFF32ADE6)
val NexusSuccess = NexusGoogleGreen
val NexusWarning = NexusVibrantOrange
val NexusError = NexusGoogleRed
val NexusPurple = NexusVibrantPurple

// Compatibility aliases
val GlassAuraCobalt = GlassBlobBlue
val GlassAuraCyan = GlassBlobAqua
val GlassAuraSoftWhite = Color(0x4DFFFFFF)
val NexusBluePrimary = NexusCobalt
val NexusCyanAccent = NexusCyan
val NexusNavyDark = GlassTextPrimary
val NexusSlateMuted = GlassTextSecondary
