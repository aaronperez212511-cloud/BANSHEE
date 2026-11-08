# BANSHEE 🔊📡

> 🌐 Español: [README.es.md](README.es.md) · Privacy: [PRIVACY.md](PRIVACY.md)

> **Resurrection Category — Kiroween 2026**
>
> Reviving the acoustic modems of the 1970s to save lives under the rubble.

---

## What is BANSHEE?

BANSHEE turns commercial Android smartphones into **interactive seismic transceivers** for disaster rescue. When a building collapses, victims are cut off in seconds. BANSHEE solves the problem through physics: it turns the **LRA vibration motor** into a low-frequency seismic horn that transmits through the rubble structure.

## The Resurrection

| Resurrected technology | Origin | Use in BANSHEE |
|------------------------|--------|----------------|
| FSK acoustic modems | 1970s | Base principle: data via mechanical waves |
| Chirp Spread Spectrum | Cold War pulse-compression radar | Multipath resilience in rubble |
| Barker code | 1950s military radar | Packet synchronization in seismic noise |
| Chirp communication | Cetacean bioacoustics | Low-frequency modulation in dense media |

## Why it works where others fail

A conventional loudspeaker loses **99.9% of its energy** trying to penetrate concrete (Z_air = 415 Rayls vs Z_concrete = 8×10⁶ Rayls). BANSHEE uses the smartphone's **LRA** at 150–250 Hz with direct structural coupling — never going through the air.

## Architecture

```
BANSHEE-OPS Backend
    ↓ USGS GeoJSON feed (M≥4.5, every 1 min)
    ↓ FCM Data Message priority=HIGH
    ↓
BANSHEE App (ForegroundService + WakeLock 72h)
    ↓ TTS triage tree + physical knock detection
    ↓ LRA: Barker-13 + CSS chirp 100→250 Hz
    ↓ ~~~ seismic waves through structure ~~~
    ↓ MEMS accelerometer as contact geophone
    ↓ Matched filter + cross-correlation
    ↓ Decode → victim triage status
```

## Eyes-free interface

> 🔊 "Can you hear me? Knock the phone ONCE for YES, TWICE for NO."

No screen. No sight. No network. A knock on the floor is enough.

## Stack

- **Android:** Kotlin + Jetpack Compose + Hilt · minSdk 26
- **DSP:** ChirpGenerator, BarkerCode, LraTransmitter, SeismicReceiver
- **Backend:** Firebase Cloud Functions + Firestore + FCM

## Privacy

BANSHEE collects only the minimal data needed to coordinate a rescue. See the full [Privacy Policy](PRIVACY.md).

## License

MIT License — Copyright (c) 2026 Aaron Perez
