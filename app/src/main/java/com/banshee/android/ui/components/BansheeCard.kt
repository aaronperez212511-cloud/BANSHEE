package com.banshee.android.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import com.banshee.android.ui.theme.BansheeElevation
import com.banshee.android.ui.theme.BansheeSpacing

/**
 * Tarjeta reutilizable de BANSHEE.
 *
 * Fundamento de diseño: agrupa información relacionada sobre una superficie con
 * elevación sobria (sombra sutil, sin gradientes), usando la forma y el
 * espaciado del sistema de diseño. Unifica el padding interno para que todas
 * las tarjetas respiren igual en las cuatro pantallas.
 */
@Composable
fun BansheeCard(
    modifier: Modifier = Modifier,
    containerColor: Color = MaterialTheme.colorScheme.surface,
    content: @Composable ColumnScope.() -> Unit
) {
    Card(
        modifier = modifier,
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = containerColor),
        elevation = CardDefaults.cardElevation(defaultElevation = BansheeElevation.low)
    ) {
        Column(
            modifier = Modifier.padding(BansheeSpacing.md),
            content = content
        )
    }
}
