package com.banshee.android

import com.banshee.android.service.BansheeBeaconService
import com.banshee.android.service.BansheeBeaconService.BeaconMode
import com.banshee.android.service.BansheeBeaconService.StartDecision
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * D5: un START real (FCM de sismo) nunca se ignora porque corra un demo.
 * Solo se ignora el duplicado del mismo modo, y un demo jamas tapa una alerta real.
 */
class BeaconStartDecisionTest {

    @Test
    fun realStartReplacesRunningDemo() {
        assertEquals(StartDecision.PREEMPT_DEMO, BansheeBeaconService.decideStart(BeaconMode.DEMO, BeaconMode.REAL))
    }

    @Test
    fun realThenRealIsIgnored() {
        assertEquals(StartDecision.IGNORE, BansheeBeaconService.decideStart(BeaconMode.REAL, BeaconMode.REAL))
    }

    @Test
    fun demoThenDemoIsIgnored() {
        assertEquals(StartDecision.IGNORE, BansheeBeaconService.decideStart(BeaconMode.DEMO, BeaconMode.DEMO))
    }

    @Test
    fun demoNeverReplacesRealAlert() {
        assertEquals(StartDecision.IGNORE, BansheeBeaconService.decideStart(BeaconMode.REAL, BeaconMode.DEMO))
    }

    @Test
    fun firstStartRuns() {
        assertEquals(StartDecision.START, BansheeBeaconService.decideStart(BeaconMode.NONE, BeaconMode.REAL))
        assertEquals(StartDecision.START, BansheeBeaconService.decideStart(BeaconMode.NONE, BeaconMode.DEMO))
    }
}
