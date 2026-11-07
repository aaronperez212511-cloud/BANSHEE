package com.banshee.android.ui.theme

import androidx.compose.ui.unit.dp

/**
 * Tokens de espaciado y elevación de BANSHEE.
 *
 * Fundamento de diseño: una escala consistente de márgenes y alturas de capa
 * da jerarquía y profundidad a la interfaz usando sombras sobrias, sin recurrir
 * a gradientes chillones que distraerían en una situación de emergencia.
 */
object BansheeSpacing {
    val xs = 4.dp
    val sm = 8.dp
    val md = 16.dp
    val lg = 24.dp
    val xl = 32.dp
}

/**
 * Tokens de elevación — profundidad sutil para separar capas de la UI.
 */
object BansheeElevation {
    val none  = 0.dp
    val low   = 2.dp
    val medium = 6.dp
    val high  = 12.dp
}
