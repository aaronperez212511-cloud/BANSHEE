---
inclusion: always
---

# BANSHEE — Sistema de Baliza Sísmica de Rescate

## Descripción del proyecto

BANSHEE transforma smartphones Android comerciales en **transcetores sísmicos interactivos** para rescate en desastres. Revive los módems acústicos de los años 70 con física moderna para comunicar a víctimas atrapadas bajo escombros con rescatistas en la superficie.

## Arquitectura técnica

- **App Android (Kotlin + Jetpack Compose)** — APK única con modo Baliza (víctima) y modo Rescatista
- **Backend GCP/Firebase** — Cloud Functions en TypeScript, Firestore, FCM
- **applicationId:** `com.banshee.android`
- **minSdk:** 26 (Android 8.0) — requerido por `VibrationEffect.createWaveform()`

## Principios de diseño del DSP

1. **LRA como bocina sísmica** — el actuador resonante lineal (150–250 Hz) inyecta energía mecánica directamente en la estructura, evitando la pérdida de impedancia aérea del 99.9%
2. **Chirp Spread Spectrum (CSS)** — barrido de frecuencia 100→250 Hz, resiliencia al multitrayecto y desvanecimiento en escombros
3. **Código Barker-13** — preámbulo de sincronización con autocorrelación óptima, distinguible como "aguja en un pajar" sísmico
4. **Acelerómetro MEMS como geófono** — presionado contra la estructura, actúa como sismógrafo de contacto aislado del ruido aéreo
5. **Filtro adaptado + cross-correlación** — recupera señal con SNR negativo

## Árbol de triaje (modo víctima)

Interfaz: síntesis de voz + detección de golpes físicos (1 golpe = SÍ, 2 = NO)
- Q1: ¿Consciente?
- Q2: ¿Respiración sin dificultad?
- Q3: ¿Dolor de pecho?
- Q4: ¿Puede mover extremidades?
- Q5: ¿Hay otros cerca?

Resultado: 3 bytes (prioridad RED/YELLOW/GREEN/BLACK + flags de estado)

## Stack

| Capa | Tecnología |
|------|-----------|
| Android UI | Kotlin, Jetpack Compose, Hilt |
| DSP | Código propio (ChirpGenerator, BarkerCode, SeismicReceiver, LraTransmitter) |
| Servicios | ForegroundService, WakeLock, FCM |
| Backend | Firebase Cloud Functions v2 (TypeScript) |
| DB | Firestore |
| Push | Firebase Cloud Messaging (Data Messages, priority=HIGH) |
| Monitoreo sísmico | USGS GeoJSON feeds |
| Geo | @turf/turf |

## Convenciones de código

- Comentarios en **español**
- Nombres de clases, métodos y variables en **inglés** (convención Kotlin/Android)
- Cada clase debe tener Javadoc/KDoc explicando el fundamento físico
- Los valores de frecuencia siempre en Hz, tiempos en ms, distancias en km

## Archivos clave

- `core/acoustic/ChirpGenerator.kt` — generador CSS
- `core/acoustic/BarkerCode.kt` — preámbulo de sincronización
- `core/acoustic/LraTransmitter.kt` — transmisor LRA
- `core/seismic/SeismicReceiver.kt` — receptor geófono
- `core/triage/TriageEngine.kt` — árbol de triaje por voz + golpes
- `service/BansheeBeaconService.kt` — ForegroundService modo baliza
- `service/BansheeMessagingService.kt` — receptor FCM

## Restricciones críticas

- **NO usar el altavoz** para transmisión sísmica — pérdida de 99.9% en interfaz aire/concreto
- **NO usar FSK convencional** — la ISI en escombros la hace ininteligible
- **NO desactivar el WakeLock** si el estado de la app es "alerta activa"
- El `ForegroundService` debe iniciarse con `startForegroundService()` para garantizar operación en background
