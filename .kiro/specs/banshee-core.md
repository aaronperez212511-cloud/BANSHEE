# Spec: BANSHEE Core — Sistema de Baliza Sísmica

## Overview

Especificación técnica completa del pipeline de transmisión/recepción sísmica y el motor de triaje interactivo de BANSHEE.

---

## Requirements

### R1 — Transmisión Sísmica via LRA

**User Story:** Como víctima atrapada bajo escombros sin conectividad, quiero que mi teléfono transmita mi ubicación y estado de salud a través de los escombros de concreto para que los rescatistas puedan encontrarme.

**Acceptance Criteria:**
- [ ] El sistema usa `VibrationEffect.createWaveform()` (API 26+) para modular el LRA
- [ ] La transmisión usa Chirp Spread Spectrum con barrido 100→250 Hz
- [ ] El preámbulo Barker-13 precede cada paquete de datos
- [ ] El paquete de triaje completo cabe en 3 bytes
- [ ] La transmisión se repite cada 30 segundos (conservar batería)
- [ ] El LRA se detiene inmediatamente al llamar `stopTransmission()`
- [ ] NO se usa el altavoz bajo ninguna circunstancia para transmisión sísmica

### R2 — Recepción Sísmica via Acelerómetro MEMS

**User Story:** Como rescatista en la superficie con el teléfono apoyado sobre los escombros, quiero que mi dispositivo detecte señales sísmicas de víctimas enterradas y me muestre su estado de triaje.

**Acceptance Criteria:**
- [ ] El acelerómetro se muestrea a `SENSOR_DELAY_FASTEST` (~200 Hz)
- [ ] El detector de Barker-13 identifica el inicio del paquete con correlación normalizada ≥ 0.65
- [ ] El filtro adaptado CSS demodula el payload con SNR negativo
- [ ] El resultado de triaje se decodifica correctamente desde los 3 bytes recibidos
- [ ] El receptor muestra fuerza de señal (SNR estimado) en la UI

### R3 — Motor de Triaje Interactivo

**User Story:** Como víctima consciente en oscuridad absoluta con posibles heridas, quiero poder comunicar mi estado de salud a los rescatistas sin necesitar ver la pantalla ni escribir nada.

**Acceptance Criteria:**
- [ ] El TTS inicia en español (es-MX), fallback al idioma del sistema
- [ ] La velocidad de habla es 0.85x (más lento para condiciones de estrés)
- [ ] 1 golpe físico = SÍ, 2 golpes = NO (detectado via acelerómetro)
- [ ] Timeout de 10 segundos por pregunta (sin respuesta = NO, peor caso seguro)
- [ ] El árbol cubre las 5 preguntas de triaje START simplificado
- [ ] El resultado mapea a 4 niveles de prioridad: GREEN/YELLOW/RED/BLACK
- [ ] Al final anuncia el resultado por voz: "Prioridad roja. Rescatistas alertados."

### R4 — ForegroundService y WakeLock

**User Story:** Como víctima cuyo teléfono fue activado antes del sismo, quiero que el sistema continúe operando aunque el teléfono quede enterrado y sin red.

**Acceptance Criteria:**
- [ ] El `BansheeBeaconService` se inicia con `startForegroundService()` al recibir FCM push
- [ ] El WakeLock `PARTIAL_WAKE_LOCK` se adquiere con timeout de 72 horas
- [ ] El servicio usa `START_STICKY` para sobrevivir muertes del proceso
- [ ] La notificación del foreground service es de categoría `CATEGORY_ALARM` con `PRIORITY_MAX`
- [ ] El servicio sobrevive pérdida de conectividad (no depende de red para operar)

### R5 — Activación via FCM Push

**User Story:** Como usuario registrado en BANSHEE-OPS, quiero recibir una alerta y que mi teléfono se active automáticamente cuando se detecte un sismo en mi zona.

**Acceptance Criteria:**
- [ ] El `BansheeMessagingService` procesa mensajes con `type: "SEISMIC_ALERT"`
- [ ] El FCM Data Message (no Notification) despierta la app en Doze mode
- [ ] Al recibir el push, inicia `BansheeBeaconService` inmediatamente
- [ ] Los datos del sismo (magnitud, profundidad, epicentro) se pasan al servicio

---

## Design

### Flujo de transmisión completo

```
[TriageEngine] → TriageResult.toBytes() → [LraTransmitter]
                                               ↓
                              BarkerCode.toVibrationSequence()
                                               ↓
                              ChirpGenerator.generateWaveform()
                                               ↓
                              VibrationEffect.createWaveform()
                                               ↓
                                    LRA motor del dispositivo
                                               ↓
                              ~~~ ondas sísmicas en estructura ~~~
                                               ↓
                                    Acelerómetro MEMS receptor
                                               ↓
                              [SeismicReceiver.CircularBuffer]
                                               ↓
                              BarkerCode.detect() → timestamp sync
                                               ↓
                              crossCorrelate(signal, chirpTemplate)
                                               ↓
                              demodulatePayload() → TriageResult
```

### Formato del paquete (3 bytes)

```
Byte 0: [conscious:1][breathing:1][chestPain:1][canMove:1][othersNearby:1][000]
Byte 1: [priority:2][timestamp_hi:6]
Byte 2: [timestamp_lo:8]
```

---

## Tasks

- [ ] T1: Implementar `ChirpGenerator.generateWaveform()` y validar con osciloscopio de audio
- [ ] T2: Implementar `BarkerCode.toVibrationSequence()` y `BarkerCode.detect()`
- [ ] T3: Implementar `LraTransmitter.transmitPacket()` y `transmitBeacon()`
- [ ] T4: Implementar `SeismicReceiver` con buffer circular y pipeline de correlación
- [ ] T5: Implementar `TriageEngine` con TTS + detección de golpes
- [ ] T6: Implementar `BansheeBeaconService` (ForegroundService + WakeLock)
- [ ] T7: Implementar `BansheeMessagingService` (FCM receiver)
- [ ] T8: Test físico — transmisión LRA → recepción acelerómetro en tabla de madera
- [ ] T9: Test físico — concreto sin malla de acero
- [ ] T10: Test físico — concreto con malla de acero (jaula de Faraday sísmica)
