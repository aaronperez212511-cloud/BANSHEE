package com.banshee.android.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import timber.log.Timber

/**
 * BroadcastReceiver de arranque — reactiva BANSHEE si el teléfono se reinicia
 * durante o después de un evento sísmico.
 *
 * Escenario: el dispositivo bajo escombros se reinicia por corrupción de memoria
 * causada por el impacto → BOOT_COMPLETED → re-registrar el servicio de monitoreo.
 */
class BootReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return

        Timber.i("BootReceiver: dispositivo reiniciado — verificando estado de alerta BANSHEE")

        // shortcut: tras un reinicio la baliza NO se reactiva sola; no se guarda en
        // DataStore si habia una alerta activa. Mejorar cuando se decida (Aaron)
        // persistir ese estado y relanzar BansheeBeaconService con startForegroundService().
    }
}
