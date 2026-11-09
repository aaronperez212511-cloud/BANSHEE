package com.banshee.android

import com.banshee.android.service.SeismicAlertData
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * D11: los datos del FCM que faltan o no se pueden leer quedan como null.
 * Antes se inventaban 0.0 (magnitud, profundidad, epicentro) y "MODERATE".
 */
class SeismicAlertDataTest {

    @Test
    fun missingFieldsStayUnknown() {
        assertEquals(SeismicAlertData(null, null, null, null, null), SeismicAlertData.from(emptyMap()))
    }

    @Test
    fun unreadableFieldsStayUnknown() {
        val alert = SeismicAlertData.from(
            mapOf("magnitude" to "abc", "depth" to "", "epicenter_lat" to "x", "alert_level" to " ")
        )
        assertEquals(SeismicAlertData(null, null, null, null, null), alert)
    }

    @Test
    fun presentFieldsAreKept() {
        val alert = SeismicAlertData.from(
            mapOf(
                "magnitude" to "6.8", "depth" to "10.0",
                "epicenter_lat" to "19.43", "epicenter_lon" to "-99.13", "alert_level" to "HIGH"
            )
        )
        assertEquals(SeismicAlertData(6.8, 10.0, 19.43, -99.13, "HIGH"), alert)
    }
}
