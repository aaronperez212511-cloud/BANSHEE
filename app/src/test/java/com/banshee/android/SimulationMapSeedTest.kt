package com.banshee.android

import com.banshee.android.core.seismic.SeismicChannelSimulator
import com.banshee.android.ui.simulation.SimulationViewModel
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * El mapa de casos de la pantalla debe reproducir app/sweep-result.txt en las distancias que el
 * barrido cubre: PipelineSweepTest usa la semilla (indice de la distancia * 1000 + intento).
 */
class SimulationMapSeedTest {

    @Test
    fun seedsMatchTheSweepForItsDistances() {
        val enteras = SeismicChannelSimulator.SWEEP_DISTANCES_M.withIndex().filter { it.value % 1.0 == 0.0 }
        // 0, 1, 2, 4 y 6 m son enteras: la pantalla solo elige metros enteros
        assertEquals(listOf(0.0, 1.0, 2.0, 4.0, 6.0), enteras.map { it.value })
        for ((i, d) in enteras) {
            for (t in 0 until SimulationViewModel.MAP_TRIALS) {
                assertEquals("distancia $d m, intento $t", i * 1000L + t, SimulationViewModel.mapSeed(d.toInt(), t))
            }
        }
    }

    @Test
    fun distancesOutsideTheSweepGetTheirOwnSeeds() {
        // 3 y 5 m no estan en el barrido: no deben chocar con ninguna de sus semillas
        val delBarrido = SeismicChannelSimulator.SWEEP_DISTANCES_M.indices.flatMap { i -> (0 until 5).map { t -> i * 1000L + t } }.toSet()
        for (d in listOf(3, 5)) for (t in 0 until SimulationViewModel.MAP_TRIALS) {
            val s = SimulationViewModel.mapSeed(d, t)
            assertEquals("semilla de $d m, intento $t fuera del barrido", false, s in delBarrido)
        }
    }

    @Test
    fun mapUsesFiveTrialsLikeTheSweep() {
        assertEquals(5, SimulationViewModel.MAP_TRIALS)
    }
}
