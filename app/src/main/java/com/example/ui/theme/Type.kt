package com.example.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

// =======================================================================
// NEXUS — iOS / SF PRO INSPIRED GEOMETRIC SANS TYPOGRAPHY
// =======================================================================

val NexusFontFamily = FontFamily.SansSerif

val Typography = Typography(
    // 32sp - Display / Greeting
    displaySmall = TextStyle(
        fontFamily = NexusFontFamily,
        fontWeight = FontWeight.ExtraBold,
        fontSize = 32.sp,
        lineHeight = 38.sp,
        letterSpacing = (-0.8).sp
    ),
    // 28sp - Brand & Screen Hero Titles
    headlineLarge = TextStyle(
        fontFamily = NexusFontFamily,
        fontWeight = FontWeight.ExtraBold,
        fontSize = 28.sp,
        lineHeight = 34.sp,
        letterSpacing = (-0.6).sp
    ),
    // 22sp - Section / Empty State Titles
    headlineMedium = TextStyle(
        fontFamily = NexusFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 22.sp,
        lineHeight = 28.sp,
        letterSpacing = (-0.3).sp
    ),
    // 18sp - Page & Card Titles
    titleLarge = TextStyle(
        fontFamily = NexusFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 18.sp,
        lineHeight = 24.sp,
        letterSpacing = (-0.2).sp
    ),
    // 16sp - Group Headers
    titleMedium = TextStyle(
        fontFamily = NexusFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp,
        lineHeight = 22.sp,
        letterSpacing = (-0.1).sp
    ),
    // 16sp - Body & Search Input
    bodyLarge = TextStyle(
        fontFamily = NexusFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 16.sp,
        lineHeight = 23.sp,
        letterSpacing = 0.sp
    ),
    // 14sp - Action Labels
    labelLarge = TextStyle(
        fontFamily = NexusFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        letterSpacing = 0.sp
    ),
    // 14sp - Secondary Body Copy
    bodyMedium = TextStyle(
        fontFamily = NexusFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        letterSpacing = 0.1.sp
    ),
    // 13sp - Sub-labels
    labelMedium = TextStyle(
        fontFamily = NexusFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 13.sp,
        lineHeight = 18.sp,
        letterSpacing = 0.1.sp
    ),
    // 12sp - Badges & Pills
    labelSmall = TextStyle(
        fontFamily = NexusFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.15.sp
    ),
    // 12sp - Captions & URLs
    bodySmall = TextStyle(
        fontFamily = NexusFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.15.sp
    )
)
