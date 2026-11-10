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
| On-off keying (OOK) | 1840s telegraph | Data as presence/absence of LRA vibration |
| Barker code | 1950s military radar | Packet synchronization in seismic noise |
| Manchester coding | 1949 (Manchester Mark 1 drum memory) | Each bit is vibrate+silence or silence+vibrate: data can never mimic the preamble |
| CRC error detection | 1961 (W. W. Peterson) | A misread packet is discarded, never shown as real triage |

## Why it works where others fail

A conventional loudspeaker loses **99.9% of its energy** trying to penetrate concrete (Z_air = 415 Rayls vs Z_concrete = 8×10⁶ Rayls). BANSHEE uses the smartphone's **LRA** at 150–250 Hz with direct structural coupling — never going through the air.

An earlier design used a 100→250 Hz chirp (CSS), and we dropped it: the LRA cannot sweep frequency through Android's API on common phones, and an accelerometer sampled at 200 Hz only sees up to 100 Hz (Nyquist), so the 150–250 Hz vibration arrives aliased; that is why BANSHEE now sends on-off keying (vibrate or silence) and the receiver measures energy, which survives aliasing unless the LRA resonates within ~5 Hz of 200 Hz (the alias then falls near 0 Hz and the high-pass filter removes it; check `LRA: resonancia=` in Logcat).

## Architecture

```
BANSHEE-OPS Backend
    ↓ USGS GeoJSON feed (M≥4.5, every 1 min)
    ↓ FCM Data Message priority=HIGH
    ↓
BANSHEE App (ForegroundService + WakeLock 72h)
    ↓ TTS triage tree + physical knock detection
    ↓ LRA: Barker-13 + OOK at the LRA resonance + Manchester payload + CRC-16
    ↓ ~~~ seismic waves through structure ~~~
    ↓ MEMS accelerometer as contact geophone
    ↓ Energy detector + Barker-13 sync + Manchester half-slot compare + CRC-16 check
    ↓ Decode → victim triage status
```

## Eyes-free interface

> 🔊 "Can you hear me? Knock the phone ONCE for YES, TWICE for NO."

No screen. No sight. No network. A knock on the floor is enough.

## Stack

- **Android:** Kotlin + Jetpack Compose + Hilt · minSdk 26
- **DSP:** SeismicFrame, BarkerCode, LraTransmitter, OokFrameReceiver, SeismicReceiver
- **Backend:** Firebase Cloud Functions + Firestore + FCM

## Privacy

BANSHEE collects only the minimal data needed to coordinate a rescue. See the full [Privacy Policy](PRIVACY.md).

## License

MIT License — Copyright (c) 2026 Aaron Perez
