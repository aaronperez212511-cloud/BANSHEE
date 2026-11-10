# BANSHEE 🔊📡

> 🌐 English: [README.md](README.md) · Privacidad: [PRIVACY.es.md](PRIVACY.es.md)

> **Resurrection Category — Kiroween 2026**
>
> Reviviendo los módems acústicos de los años 70 para salvar vidas bajo escombros.

---

## ¿Qué es BANSHEE?

BANSHEE transforma smartphones Android comerciales en **transcetores sísmicos interactivos** para rescate en desastres. Cuando un edificio colapsa, las víctimas quedan incomunicadas en segundos. BANSHEE resuelve el problema desde la física: convierte el **vibrador LRA** en una bocina sísmica de baja frecuencia que transmite a través de la estructura de escombros.

## La Resurrección

| Tecnología resucitada | Origen | Uso en BANSHEE |
|----------------------|--------|----------------|
| Módems acústicos FSK | 1970s | Principio base: datos via ondas mecánicas |
| Modulación OOK (encendido/apagado) | Telégrafo, 1840s | Datos como presencia/ausencia de vibración del LRA |
| Código Barker | Radar militar 1950s | Sincronización de paquetes en ruido sísmico |
| Codificación Manchester | 1949 (memoria de tambor de la Manchester Mark 1) | Cada bit es vibra+silencio o silencio+vibra: los datos nunca imitan al preámbulo |
| Detección de errores CRC | 1961 (W. W. Peterson) | Un paquete mal leído se descarta, nunca se muestra como triaje real |

## Por qué funciona donde otros fallan

Un altavoz convencional pierde **99.9% de su energía** al intentar penetrar concreto (Z_aire = 415 Rayls vs Z_concreto = 8×10⁶ Rayls). BANSHEE usa el **LRA** del smartphone a 150–250 Hz con acoplamiento estructural directo — sin pasar por el aire.

Un diseño anterior usaba un chirp (CSS) de 100→250 Hz y lo descartamos: el LRA no puede barrer frecuencia con la API de Android en teléfonos comunes, y un acelerómetro que muestrea a 200 Hz solo ve hasta 100 Hz (Nyquist), así que la vibración de 150–250 Hz llega aliasada; por eso BANSHEE ahora transmite encendido/apagado (vibra o silencio) y el receptor mide energía, que sobrevive al aliasing salvo si el LRA resuena a ~5 Hz de 200 Hz (el alias cae cerca de 0 Hz y lo borra el filtro pasa-altos; revisa `LRA: resonancia=` en Logcat).

## Arquitectura

```
BANSHEE-OPS Backend
    ↓ USGS GeoJSON feed (M≥4.5, cada 1 min)
    ↓ FCM Data Message priority=HIGH
    ↓
BANSHEE App (ForegroundService + WakeLock 72h)
    ↓ TTS árbol de triaje + detección de golpes físicos
    ↓ LRA: Barker-13 + OOK en la resonancia del LRA + payload Manchester + CRC-16
    ↓ ~~~ ondas sísmicas en estructura ~~~
    ↓ Acelerómetro MEMS como geófono de contacto
    ↓ Detector de energía + sincronía Barker-13 + comparación de mitades Manchester + verificación CRC-16
    ↓ Decode → estado de triaje de la víctima
```

## Interfaz sin visibilidad

> 🔊 "¿Puedes escucharme? Golpea el teléfono UNA vez para SÍ, DOS veces para NO."

Sin pantalla. Sin visión. Sin red. Un golpe en el suelo es suficiente.

## Stack

- **Android:** Kotlin + Jetpack Compose + Hilt · minSdk 26
- **DSP:** SeismicFrame, BarkerCode, LraTransmitter, OokFrameReceiver, SeismicReceiver
- **Backend:** Firebase Cloud Functions + Firestore + FCM

## Privacidad

BANSHEE recopila solo los datos mínimos necesarios para coordinar un rescate. Consulta la [Política de Privacidad](PRIVACY.es.md) completa.

## Licencia

MIT License — Copyright (c) 2026 Aaron Perez
