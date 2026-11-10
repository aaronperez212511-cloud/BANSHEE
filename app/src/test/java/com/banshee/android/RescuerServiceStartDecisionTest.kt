package com.banshee.android

import com.banshee.android.service.BansheeRescuerService
import com.banshee.android.service.BansheeRescuerService.StartDecision
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Un doble toque en "iniciar escucha" no debe reiniciar el geofono: la trama que se esta
 * recibiendo dura 23 s y se perderia. Solo el primer START arranca.
 */
class RescuerServiceStartDecisionTest {

    @Test
    fun firstStartRuns() {
        assertEquals(StartDecision.START, BansheeRescuerService.decideStart(sessionActive = false))
    }

    @Test
    fun startWithActiveSessionIsIgnored() {
        assertEquals(StartDecision.IGNORE, BansheeRescuerService.decideStart(sessionActive = true))
    }
}
