package com.banshee.android.di

import android.content.Context
import com.banshee.android.core.acoustic.LraTransmitter
import com.banshee.android.core.seismic.SeismicReceiver
import com.banshee.android.core.triage.TriageEngine
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

/**
 * Módulo Hilt principal — provee los singletons del núcleo DSP de BANSHEE.
 *
 * LraTransmitter, SeismicReceiver y TriageEngine son singletons porque:
 *   - Solo existe un LRA por dispositivo
 *   - El acelerómetro MEMS tiene un único listener registrado
 *   - El TriageEngine mantiene estado de sesión entre preguntas
 */
@Module
@InstallIn(SingletonComponent::class)
object AppModule {

    @Provides
    @Singleton
    fun provideLraTransmitter(
        @ApplicationContext context: Context
    ): LraTransmitter = LraTransmitter(context)

    @Provides
    @Singleton
    fun provideSeismicReceiver(
        @ApplicationContext context: Context
    ): SeismicReceiver = SeismicReceiver(context)

    @Provides
    @Singleton
    fun provideTriageEngine(
        @ApplicationContext context: Context
    ): TriageEngine = TriageEngine(context)
}
