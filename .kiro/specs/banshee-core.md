# Spec: BANSHEE Core — Sistema de Baliza Sísmica

## Overview

Especificación técnica completa del pipeline de transmisión/recepción sísmica y el motor de triaje interactivo de BANSHEE.

---

## Requirements

### R1 — Transmisión Sísmica via LRA

**User Story:** Como víctima atrapada bajo escombros sin conectividad, quiero que mi teléfono transmita mi ubicación y estado de salud a través de los escombros de concreto para que los rescatistas puedan encontrarme.

**Acceptance Criteria:**
- [x] El sistema usa `VibrationEffect.createOneShot()` por símbolo (createWaveform se ignora en chips sin control de amplitud)
- [x] La transmisión usa OOK sobre la resonancia del LRA: 200 ms vibra/silencio + 50 ms de guarda por símbolo
- [x] El preámbulo Barker-13 precede cada paquete de datos
- [x] El paquete de triaje cabe en 3 bytes, seguido de CRC-16/CCITT-FALSE, en Manchester (trama de 93 símbolos, 23.25 s)
- [x] Cada símbolo se programa contra el reloj monótono (sin deriva acumulada)
- [ ] La transmisión se repite cada 30 segundos (conservar batería)
- [ ] El LRA se detiene inmediatamente al llamar `stopTransmission()`
- [ ] NO se usa el altavoz bajo ninguna circunstancia para transmisión sísmica

### R2 — Recepción Sísmica via Acelerómetro MEMS

**User Story:** Como rescatista en la superficie con el teléfono apoyado sobre los escombros, quiero que mi dispositivo detecte señales sísmicas de víctimas enterradas y me muestre su estado de triaje.

**Acceptance Criteria:**
- [x] El acelerómetro se muestrea a 5000 µs (200 Hz); el receptor usa los timestamps del sensor, no el conteo de muestras
- [x] El detector de Barker-13 identifica el inicio de la trama con Pearson ≥ 0.6 sobre la envolvente de energía
- [x] Cada bit Manchester se decide comparando la energía de sus dos mitades (sin umbral global); pesos por eje medidos en el preámbulo
- [x] Solo se acepta un paquete con CRC-16 válido; 10 min de ruido puro producen 0 paquetes (test JVM)
- [ ] Verificar en hardware: resonancia real del LRA (log `LRA: resonancia=`) lejos de 200 Hz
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
                              SeismicFrame.symbols() (Barker-13 + datos + CRC-16)
                                               ↓
                              createOneShot(200 ms) por símbolo "1"
                                               ↓
                                    LRA motor del dispositivo
                                               ↓
                              ~~~ ondas sísmicas en estructura ~~~
                                               ↓
                                    Acelerómetro MEMS receptor (200 Hz, aliasado)
                                               ↓
                              SeismicReceiver → OokFrameReceiver.push()
                                               ↓
                              pasa-altos 5 Hz → energía por eje → bins de 25 ms
                                               ↓
                              sincronía Barker-13 (Pearson) → decisión Manchester por mitades (sin umbral global)
                                               ↓
                              CRC-16 válido → TriageDecoder.decode() → TriageResult
```

### Formato del paquete (3 bytes + CRC-16)

```
Byte 0: [000][conscious:1][breathing:1][chestPain:1][canMove:1][othersNearby:1]
Byte 1: [priority:2][timestamp_hi:6]
Byte 2: [timestamp_lo:8]          (timestamp = segundos mod 16384)
Byte 3-4: CRC-16/CCITT-FALSE de los bytes 0-2
```

---

## Tasks

- [x] T1: `SeismicFrame` (trama OOK + CRC-16) — reemplaza ChirpGenerator (el LRA no puede barrer frecuencia)
- [x] T2: `BarkerCode` como constantes; la detección vive en `OokFrameReceiver`
- [x] T3: `LraTransmitter.transmitPacket()` con OOK y temporización absoluta
- [x] T4: `OokFrameReceiver` + `SeismicReceiver`; verificado en JVM con `PipelineSweepTest`
- [ ] T5: Implementar `TriageEngine` con TTS + detección de golpes
- [ ] T6: Implementar `BansheeBeaconService` (ForegroundService + WakeLock)
- [ ] T7: Implementar `BansheeMessagingService` (FCM receiver)
- [ ] T8: Test físico — transmisión LRA → recepción acelerómetro en tabla de madera
- [ ] T9: Test físico — concreto sin malla de acero
- [ ] T10: Test físico — concreto con malla de acero
