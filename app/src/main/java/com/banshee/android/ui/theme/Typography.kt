package com.banshee.android.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/**
 * Tipografía de BANSHEE.
 *
 * Fundamento de diseño: en una herramienta de rescate la lectura debe ser
 * inequívoca. Se emplean dos familias con roles distintos:
 *  - SansSerif para títulos y texto de lectura humana (onboarding, mensajes).
 *  - Monospace para datos técnicos y métricas (frecuencias en Hz, SNR, tiempos
 *    en ms, distancias en km), donde el ancho fijo evita saltos visuales entre
 *    valores que cambian en tiempo real y refuerza la legibilidad numérica.
 */
val BansheeTypography: Typography = Typography(
    // Títulos y lectura humana — SansSerif
    titleLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 22.sp,
        lineHeight = 28.sp,
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 18.sp,
        lineHeight = 24.sp,
    ),
    bodyLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 16.sp,
        lineHeight = 24.sp,
    ),

    // Datos técnicos y métricas — Monospace (ancho fijo)
    labelLarge = TextStyle(
        fontFamily = FontFamily.Monospace,
        fontWeight = FontWeight.Medium,
        fontSize = 14.sp,
        lineHeight = 20.sp,
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.Monospace,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp,
    ),
    labelSmall = TextStyle(
        fontFamily = FontFamily.Monospace,
        fontWeight = FontWeight.Normal,
        fontSize = 11.sp,
        lineHeight = 16.sp,
    ),
)
