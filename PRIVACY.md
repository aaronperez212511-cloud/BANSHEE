# BANSHEE — Privacy Policy

> 🌐 Español: [PRIVACY.es.md](PRIVACY.es.md) · Back to [README.md](README.md)

**Last updated:** 2026

BANSHEE is a seismic rescue beacon that turns a commercial Android phone into an interactive seismic transceiver. To coordinate rescue during a disaster, the app collects a small amount of data strictly tied to that purpose. This document explains, for each type of data, **what** is collected, **why**, **where** it is stored, and **how long** it is retained.

> ⚠️ **Disclaimer:** This document is provided for transparency and is **not legal advice**. A real production deployment requires professional legal review to ensure compliance with applicable privacy laws (GDPR, CCPA, local data-protection regulations, etc.).

---

## Data we collect

### 1. GPS location
- **What:** The approximate geographic coordinates of the device.
- **Why:** To perform a geographic intersection against incoming seismic alerts (USGS feeds) so the app only activates its beacon when the device is inside an affected area, and so rescuers can locate a trapped victim.
- **Where:** Stored in Google Firestore (Google Cloud Platform), associated with the device's anonymous identity.
- **Retention:** Kept only while an alert is active and for the duration of the rescue operation. It should be purged once the operation closes.

### 2. FCM push token
- **What:** The Firebase Cloud Messaging registration token assigned to the device.
- **Why:** To deliver high-priority seismic alert push messages that wake the app and start the beacon service in the background.
- **Where:** Stored in Firestore (GCP), associated with the device's anonymous identity.
- **Retention:** Kept while the app is installed and registered; refreshed by FCM and removed when the device unregisters.

### 3. Health triage data
- **What:** The answers to the victim triage questions — conscious (yes/no), breathing without difficulty (yes/no), chest pain (yes/no), can move limbs (yes/no), others nearby (yes/no) — and the resulting priority classification (RED / YELLOW / GREEN / BLACK) plus status flags.
- **Why:** This is **emergency data shared with rescuers** so they can prioritize and coordinate the rescue of trapped victims. It exists solely to help save lives.
- **Where:** Stored in Firestore (GCP), associated with the device's anonymous identity, and made available to authorized rescuers.
- **Retention:** Kept only for the duration of the active rescue operation and purged afterward.

### 4. Firebase anonymous authentication
- **What:** An anonymous Firebase authentication identity (no name, email, phone number, or personal account is required).
- **Why:** To associate the above data with a single device during a rescue operation without collecting personally identifying account information.
- **Where:** Managed by Firebase Authentication (GCP).
- **Retention:** Exists while the app is installed and the anonymous session is valid.

### 5. Storage in Firestore / GCP
- **What:** The data described above (location, FCM token, triage) is persisted in Google Firestore on Google Cloud Platform.
- **Why:** To let the backend process seismic alerts and relay victim status to rescuers in near real time.
- **Where:** Google Cloud Platform (Firestore), subject to Google's infrastructure security and the project's access rules.
- **Retention:** Governed by the per-data retention described above; data tied to a rescue operation should be purged once the operation concludes.

---

## What we do NOT collect

- No name, email address, or phone number.
- No contacts, photos, or media.
- No continuous audio recording. The device microphone/accelerometer is used only for seismic signal processing on-device.
- No advertising or analytics tracking identifiers.

## Your data, your emergency

BANSHEE is designed for life-saving coordination during disasters. All collected data is minimized, tied to the active rescue operation, and intended to be purged when that operation ends.

---

> This is a hackathon prototype (Kiroween 2026). It is **not** a certified medical or emergency device. Do not rely on it as a substitute for official emergency services.
