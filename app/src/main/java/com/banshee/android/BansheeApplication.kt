package com.banshee.android

import android.app.Application
import dagger.hilt.android.HiltAndroidApp
import timber.log.Timber

/**
 * Punto de entrada de la aplicación BANSHEE.
 *
 * Sistema de baliza acústica sísmica para rescate en desastres.
 * Convierte el smartphone de la víctima en un transceptor sísmico
 * utilizando el actuador resonante lineal (LRA) como bocina sísmica
 * y el acelerómetro MEMS como geófono de contacto.
 */
@HiltAndroidApp
class BansheeApplication : Application() {

    override fun onCreate() {
        super.onCreate()

        // Habilitar logging en debug
        if (BuildConfig.DEBUG) {
            Timber.plant(Timber.DebugTree())
        }

        Timber.i("BANSHEE iniciado — sistema de baliza sísmica activo")
    }
}
