package com.banshee.android.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.ui.unit.dp

/**
 * Formas de BANSHEE.
 *
 * Fundamento de diseño: esquinas refinadas y contenidas que transmiten la
 * solidez de un equipo profesional de rescate, evitando redondeos excesivos
 * que restarían seriedad a la interfaz.
 */
val BansheeShapes: Shapes = Shapes(
    small  = RoundedCornerShape(6.dp),
    medium = RoundedCornerShape(10.dp),
    large  = RoundedCornerShape(16.dp),
)
