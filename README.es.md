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
| Chirp Spread Spectrum | Radares de pulso-compresión Guerra Fría | Resiliencia al multitrayecto en escombros |
| Código Barker | Radar militar 1950s | Sincronización de paquetes en ruido sísmico |
| Comunicación por chirp | Bioacústica de cetáceos | Modulación de baja frecuencia en medios densos |

## Por qué funciona donde otros fallan

Un altavoz convencional pierde **99.9% de su energía** al intentar penetrar concreto (Z_aire = 415 Rayls vs Z_concreto = 8×10⁶ Rayls). BANSHEE usa el **LRA** del smartphone a 150–250 Hz con acoplamiento estructural directo — sin pasar por el aire.

## Arquitectura

```
BANSHEE-OPS Backend
    ↓ USGS GeoJSON feed (M≥4.5, cada 1 min)
    ↓ FCM Data Message priority=HIGH
    ↓
BANSHEE App (ForegroundService + WakeLock 72h)
    ↓ TTS árbol de triaje + detección de golpes físicos
    ↓ LRA: Barker-13 + CSS chirp 100→250 Hz
    ↓ ~~~ ondas sísmicas en estructura ~~~
    ↓ Acelerómetro MEMS como geófono de contacto
    ↓ Filtro adaptado + cross-correlación
    ↓ Decode → estado de triaje de la víctima
```

## Interfaz sin visibilidad

> 🔊 "¿Puedes escucharme? Golpea el teléfono UNA vez para SÍ, DOS veces para NO."

Sin pantalla. Sin visión. Sin red. Un golpe en el suelo es suficiente.

## Stack

- **Android:** Kotlin + Jetpack Compose + Hilt · minSdk 26
- **DSP:** ChirpGenerator, BarkerCode, LraTransmitter, SeismicReceiver
- **Backend:** Firebase Cloud Functions + Firestore + FCM

## Privacidad

BANSHEE recopila solo los datos mínimos necesarios para coordinar un rescate. Consulta la [Política de Privacidad](PRIVACY.es.md) completa.

## Licencia

MIT License — Copyright (c) 2026 Aaron Perez
