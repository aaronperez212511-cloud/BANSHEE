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
- **minSdk:** 26 (Android 8.0) — requerido por `VibrationEffect` (el transmisor usa `createOneShot` por símbolo; `createWaveform` se ignora en chips sin control de amplitud)

## Principios de diseño del DSP

1. **LRA como bocina sísmica** — el actuador resonante lineal (150–250 Hz) inyecta energía mecánica directamente en la estructura, evitando la pérdida de impedancia aérea del 99.9%
2. **OOK sobre la resonancia del LRA** — cada símbolo es "vibra" o "silencio" (200 ms + 50 ms de guarda). El payload va en **Manchester** (1 = vibra+silencio, 0 = silencio+vibra) para que los datos nunca imiten al preámbulo. El LRA no puede barrer frecuencia con la API de Android en hardware común, así que NO se usa chirp/CSS
3. **Código Barker-13** — preámbulo de sincronización con autocorrelación óptima, distinguible como "aguja en un pajar" sísmico
4. **Acelerómetro MEMS como geófono** — presionado contra la estructura, actúa como sismógrafo de contacto aislado del ruido aéreo. Muestrea a ~200 Hz (Nyquist 100 Hz): la resonancia del LRA llega aliasada, por eso se demodula por ENERGÍA. Límite conocido: si la resonancia está a ~5 Hz de 200 Hz, el alias cae cerca de 0 Hz y el pasa-altos lo quita; hay que medir la resonancia de cada teléfono (`LRA: resonancia=` en Logcat)
5. **Detector de energía + CRC-16** — sincronía por Pearson (≥ 0.6) con la envolvente de Barker-13; pesos por eje medidos en el propio preámbulo; cada bit Manchester se decide comparando la energía de sus dos mitades (sin umbral global); CRC-16/CCITT-FALSE descarta cualquier paquete mal leído
6. **Trama:** Barker-13 (13 slots) + 3 bytes + CRC-16 en Manchester (80 slots) = 93 slots × 250 ms = 23.25 s; la baliza repite cada 30 s
7. **Un solo formato de trama** (`SeismicFrame`) y un solo receptor (`OokFrameReceiver`) para app y simulador: el simulador valida el mismo código que corre en el teléfono

## Árbol de triaje (modo víctima)

Interfaz: síntesis de voz + detección de golpes físicos (1 golpe = SÍ, 2 = NO)
- Q1: ¿Consciente?
- Q2: ¿Respiración sin dificultad?
- Q3: ¿Dolor de pecho?
- Q4: ¿Puede mover extremidades?
- Q5: ¿Hay otros cerca?

Resultado: 3 bytes (prioridad RED/YELLOW/GREEN/BLACK + flags de estado + timestamp de 14 bits) + CRC-16 en la trama

## Stack

| Capa | Tecnología |
|------|-----------|
| Android UI | Kotlin, Jetpack Compose, Hilt |
| DSP | Código propio (SeismicFrame, BarkerCode, LraTransmitter, OokFrameReceiver, SeismicReceiver) |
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

- `core/acoustic/SeismicFrame.kt` — formato de trama (Barker-13 + datos + CRC-16), tiempos de símbolo
- `core/acoustic/BarkerCode.kt` — preámbulo de sincronización
- `core/acoustic/LraTransmitter.kt` — transmisor LRA (OOK, temporización contra reloj monótono)
- `core/seismic/OokFrameReceiver.kt` — receptor OOK en Kotlin puro (app y simulador)
- `core/seismic/SeismicReceiver.kt` — puente acelerómetro → OokFrameReceiver
- `core/triage/TriageEngine.kt` — árbol de triaje por voz + golpes
- `service/BansheeBeaconService.kt` — ForegroundService modo baliza
- `service/BansheeMessagingService.kt` — receptor FCM

## Restricciones críticas

- **NO usar el altavoz** para transmisión sísmica — pérdida de 99.9% en interfaz aire/concreto
- **NO usar FSK convencional** — la ISI en escombros la hace ininteligible
- **NO afirmar chirp/CSS** en código, UI, docs ni video — el LRA no lo produce y el receptor de 200 Hz no lo vería
- **NO mostrar triaje sin CRC-16 válido** — un paquete mal leído se descarta y se espera la siguiente trama
- **NO desactivar el WakeLock** si el estado de la app es "alerta activa"
- El `ForegroundService` debe iniciarse con `startForegroundService()` para garantizar operación en background

## Principio inquebrantable: razonamiento progresivo evolutivo (NO MVP)

Regla estricta que gobierna TODAS las decisiones del proyecto:

- Queda **estrictamente prohibido** dirigir cualquier solucion hacia un "MVP" o version minima. La vision del proyecto NO es un MVP en ningun sentido.
- Cuando aparezca un bug, un fallo o algo se rompa, **se resuelve en su raiz**. Prohibido parchear con atajos, placeholders o respuestas genericas.
- Ante cada problema, el diseno debe **evolucionar hacia un resultado mejor**, no hacia lo minimo que "ya funciona".
- Prohibido producir **datos genericos, asumidos o inventados** — sobre todo en la logica de seguridad de vida (triaje, deteccion de golpes, decodificacion). Si no hay evidencia real, el sistema repite/reintenta; nunca inventa.
- Toda correccion se verifica con evidencia real (hardware fisico cuando aplique) antes de darse por buena.

## Arquitectura de autenticacion (decision registrada)

Patron: **anonimo primero + vinculacion opcional de credencial** (NO email-first, NO anonimo-solo).

- **Base permanente:** autenticacion anonima de Firebase al instalar -> proteccion inmediata, cero friccion. NO es un atajo MVP: es el cimiento correcto incluso en produccion, coherente con que la victima no configura nada bajo escombros y "olvida que la app existe".
- **Evolucion (feature propia):** vinculacion opcional y NO bloqueante de email/telefono via linkWithCredential, conservando el mismo UID y sus datos, para ganar recuperacion y continuidad entre dispositivos.
- Razon: email/password no mejora la seguridad del modelo (las reglas de Firestore ya aislan por uid == userId) ni la funcion central (interseccion geografica + token FCM). Un muro de registro seria una regresion de diseno para una app de emergencia.
