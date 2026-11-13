# BANSHEE 🔊📡

> 🌐 Español: [README.es.md](README.es.md) · Privacy: [PRIVACY.md](PRIVACY.md) · Built with Kiro: [KIRO.md](KIRO.md)

> **Resurrection Category — Kiroween 2026**
>
> Reviving the acoustic modems of the 1970s to save lives under the rubble.

---

## What is BANSHEE?

BANSHEE turns commercial Android smartphones into **interactive seismic transceivers** for disaster rescue. When a building collapses, victims are cut off in seconds. BANSHEE solves the problem through physics: it turns the **LRA vibration motor** into a low-frequency seismic horn that transmits through the rubble structure.

Version 0.3.0 · Android (Kotlin, Jetpack Compose) · cloud backend in a second repository: [BANSHEE-OPS](https://github.com/aaronperez212511-cloud/BANSHEE-OPS).

## For judges: how to try it

1. **Fastest path (recommended): the prebuilt debug APK.** It is attached to a release on this repository's [Releases page](https://github.com/aaronperez212511-cloud/BANSHEE/releases). Download it and install it on an Android phone.
2. **Requirements.** Android 8.0 (API 26) or newer. Allow "install from unknown sources" for the app you use to open the file.
3. **No account or credentials.** The app signs in anonymously.
4. **With one phone you can try:**
   - The DSP simulator screen ("DSP simulation mode" on the home screen). It runs fully offline and needs no backend.
   - The victim triage flow (beacon mode). The phone asks by voice and you answer by knocking on it: one knock is yes, two knocks are no.
5. **The full link through a structure needs two phones:** one as the beacon (victim), one as the rescuer, both in contact with the same hard surface. So far only a single-phone self-test has decoded frames. The two-phone link and any range through a surface are not measured yet; see [Status: what is verified and what is not](#status-what-is-verified-and-what-is-not).
6. **Do not trigger the demo earthquake except with your own test devices.** The demo alert is delivered to every active device in the affected zone.
7. **Backend.** The cloud backend ([BANSHEE-OPS](https://github.com/aaronperez212511-cloud/BANSHEE-OPS)) is planned to stay deployed until 29 Jan 2027, the date until which the contest rules require the project to stay available.
8. **Building from source** needs your own Firebase configuration (`app/google-services.json`, which is not in the repository); see [Build and run](#build-and-run). Prefer the prebuilt APK.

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

One frame is Barker-13 + 3 bytes + CRC-16 in Manchester: 93 symbols × 250 ms = 23.25 s. The beacon repeats it every 30 s.

## Eyes-free interface

> 🔊 "Can you hear me? Knock the phone ONCE for YES, TWICE for NO."

No screen. No sight. No network. A knock on the floor is enough.

## Status: what is verified and what is not

We separate measurements from estimates. Nothing below is a guess presented as a result.

| Area | Status | Evidence |
|------|--------|----------|
| Frame, receiver, triage decoding | **Verified** in JVM unit tests (65 passed on 10 Nov 2026) | `app/src/test` |
| Vibration motor → accelerometer → valid CRC-16 | **Verified on one phone** (self-test: the same phone transmits and listens). 10 of 11 frames decoded with a valid CRC | NOTE 60 |
| Listening with the screen off | **Measured**: longest gap 2.0 s with the foreground service, 87.1 s without it | [`docs/evidencia/2026-11-10-mediciones.md`](docs/evidencia/2026-11-10-mediciones.md) |
| Cloud pipeline (USGS poll every minute → FCM wake-up) | **Running** in production on Cloud Functions | BANSHEE-OPS |
| One phone transmitting, another phone receiving through a surface | **Not measured yet** | Plan: [`docs/investigacion-vibracion.md`](docs/investigacion-vibracion.md) §9 |
| Range through concrete | **Not measured.** The estimate for a 10–20 cm slab with today's phone hardware is about 0 m | Same document, §6 |

In the channel simulator, wood reaches the 6 m tested (model not calibrated on real concrete). We do not claim any range through concrete.

Every number in this repository is either measured (with its log in `docs/evidencia/`), calculated (with its source), or labelled *design, not measured*. The audit is in [`docs/auditoria-datos-genericos.md`](docs/auditoria-datos-genericos.md).

## What's next

BANSHEE is a prototype. The next steps, in order of how much they are already designed:

1. **Measure it for real.** Two phones, then wood, then a 10 cm slab, then 15–20 cm. Success means 3 of 3 frames with a valid CRC on each surface ([plan](docs/investigacion-vibracion.md)).
2. **Rescuer app with its own accounts.** Today every phone signs in anonymously and any signed-in install can read the shared victim map. The next version gives rescuers a separate sign-in, lets only approved rescuer accounts read and update the map, and keeps health details in a private document. Victims stay anonymous. Design: [`docs/plan-cuentas-rescatista-y-reglas.md`](docs/plan-cuentas-rescatista-y-reglas.md).
3. **A dedicated prototype unit** built from what BANSHEE already proved: the same frame format, with a stronger actuator and a lower-noise sensor sampled fast enough not to alias the carrier, to detect a beacon sooner and from farther away. **Not built.** Details and limits: [`docs/entrega/whats-next.md`](docs/entrega/whats-next.md).

## Build and run

You need Android Studio (or the Android SDK and a JDK) and, for the physical test, two Android phones (minSdk 26) with a vibration motor and an accelerometer.

`app/google-services.json` is **not** in the repository (it is git-ignored), and the build needs it because the Google services Gradle plugin is applied. Before building:

1. Create a Firebase project and register the package `com.banshee.android`.
2. Enable Anonymous sign-in in Authentication.
3. Download `google-services.json` and put it in `app/`.
4. Deploy the backend from [BANSHEE-OPS](https://github.com/aaronperez212511-cloud/BANSHEE-OPS) (`firebase deploy`).

Then:

```
.\gradlew.bat testDebugUnitTest --no-configuration-cache
.\gradlew.bat assembleDebug --no-configuration-cache
```

The APK is written to `app/build/outputs/apk/debug/app-debug.apk`. The DSP simulator screen works without a connection to the backend.

## Stack

- **Android:** Kotlin + Jetpack Compose + Hilt · minSdk 26
- **DSP:** SeismicFrame, BarkerCode, LraTransmitter, OokFrameReceiver, SeismicReceiver
- **Backend:** Firebase Cloud Functions + Firestore + FCM + anonymous Authentication

## Privacy

BANSHEE collects only the minimal data needed to coordinate a rescue. See the full [Privacy Policy](PRIVACY.md).

## License

MIT License — Copyright (c) 2026 Aaron Perez
