# Building BANSHEE with Kiro

> Write-up on how Kiro was used to build BANSHEE — Kiroween 2026, Resurrection category.

BANSHEE is a two-repository system (`BANSHEE` — the Android app; `BANSHEE-OPS` — the cloud backend) that turns commodity Android phones into interactive seismic transceivers for disaster rescue. It resurrects 1970s acoustic modems, driving the phone's Linear Resonant Actuator (LRA) as a structure-borne seismic transmitter at 100–250 Hz, using Chirp Spread Spectrum and Barker-code synchronization, and receiving with the MEMS accelerometer as a contact geophone.

This document explains, honestly and specifically, how Kiro shaped that build.

---

## Spec-driven development

We did not vibe-code BANSHEE. The physics came first, then the specs, then the code.

Before writing a line of Kotlin, we captured the full system as specs under `.kiro/specs/`:

- **`banshee-core.md`** — the DSP pipeline and triage engine, written as requirements with explicit acceptance criteria. For example: *"The transmission uses Chirp Spread Spectrum with a 100→250 Hz sweep"*, *"The Barker-13 preamble is detected with normalized correlation ≥ 0.65"*, *"The complete triage packet fits in 3 bytes"*. Each requirement maps to a user story grounded in the real scenario (a victim buried under concrete with no network).
- **`banshee-ops-backend.md`** (in the BANSHEE-OPS repo) — the USGS monitoring agent, geographic intersection, and FCM dispatch, with acceptance criteria like *"FCM uses a data message (not a notification) with priority high to wake the app in Doze mode"*.

The spec approach mattered most because BANSHEE is physics-constrained. A normal app can tolerate a vague requirement; here, "use the speaker" versus "use the LRA" is the difference between a working system and one that loses 99.9% of its energy at the air-concrete boundary. Writing acceptance criteria forced those physical decisions to be explicit and testable *before* implementation, so the code never drifted toward the easy-but-wrong path.

**Versus vibe-coding:** we used conversational (vibe) sessions for exploratory UI work and for wiring Firebase, where the cost of a wrong turn is cheap and reversible. We used specs for the DSP core and the backend pipeline, where correctness is non-negotiable. The split was deliberate.

---

## Steering — encoding the laws of physics

The single highest-leverage Kiro feature for this project was steering.

`.kiro/steering/project.md` is an always-included steering file that encodes the **physical constraints of the system** as hard rules the agent must respect in every response:

- Use the LRA via `VibrationEffect`, never the speaker, for seismic transmission.
- Use CSS chirp + Barker, never conventional FSK (inter-symbol interference makes FSK unintelligible through rubble).
- Chirp frequencies stay in the 100–250 Hz LRA band.
- The `ForegroundService` must start via `startForegroundService()` to survive backgrounding.
- Comments in Spanish, identifiers in English (team convention).

It also records the architecture, the stack, and the triage decision tree, so every generated file was consistent with the system design without re-explaining it each time.

The strategy that made the biggest difference: **treating steering as a physics contract, not just a style guide.** Because the constraints were written as absolute prohibitions ("NEVER use the speaker for seismic transmission"), the agent proactively avoided the plausible-but-wrong solutions that a general-purpose assistant would otherwise suggest.

---

## Agent hooks — an automated physics guardrail

We built a hook at `.kiro/hooks/dsp-physics-check.json` that fires on every Kotlin/Java file save (`PostFileSave`, matcher `\.(kt|java)$`). It injects a verification prompt that checks the saved file against the five critical physical constraints: no speaker transmission, no FSK, WakeLock not released while an alert is active, `startForegroundService()` for service start, and chirp frequencies kept in 100–250 Hz.

**The workflow this automated:** during a build session that touches dozens of files, it is easy for a constraint to slip — a convenience call to `startService()`, a stray mention of a 3 kHz tone copied from a generic audio example. The hook turned "remember the physics every time" into an automatic post-save review. In practice, every `.kt` file we wrote was checked the moment it was saved, and the response recorded an explicit pass/fail against each constraint. It caught the class of mistakes that are individually small but collectively fatal to a physics-based system.

A second hook (`post-save-remind-test.json`) fires on DSP core files to remind us to log the field tests (wood → concrete → concrete-with-rebar) and to keep `FREQ_START_HZ`/`FREQ_END_HZ` within the LRA band.

An early version of the guardrail hook used a `PreToolUse` trigger matching the write tools, which fired on *every* file write regardless of path. We corrected it to `PostFileSave` scoped to source files — a good example of iterating on hook configuration to match the real workflow instead of over-firing.

---

## Kiro Crew — the autonomous cloud agent

BANSHEE-OPS is, conceptually, a Kiro Crew agent: an autonomous cloud microservice whose only job is to watch the planet and pre-emptively wake users in a disaster zone. It polls the USGS GeoJSON feed (with GDACS as a second source), computes the geographic intersection of a quake with the registered user base, and fires a high-priority, data-only FCM message that bypasses Doze mode to wake the victim's phone before the cellular network collapses.

We used Kiro to design and implement this agent end to end: the scheduled poller, the `@turf/turf` geographic intersection with a magnitude-scaled impact radius, the batched FCM dispatch with per-device error isolation, and the device registry. It runs in production on Cloud Functions (Node 22), verified with live logs.

---

## Workflows and multi-agent review

For the large, cross-cutting UI/UX polish pass, we ran a Kiro **workflow** rather than editing by hand. The workflow decomposed the work into three FEATs (design system + splash + navigation transitions; vectorized iconography + reusable component library; reconnecting the beacon screen to real service state + a scripted demo mode), then ran an implement-and-review loop with an independent semantic reviewer that verified every critical physics constraint in the resulting code before issuing an APPROVED verdict.

This is where custom agents earned their place: a `wf-coder` agent implemented each FEAT, and a `semantic_reviewer` agent independently checked the diff — including confirming zero emoji glyphs, zero occurrences of the physically incorrect term "infrasound", LRA-only transmission in the demo path, and Spanish-comment/English-identifier conventions. The two-agent split (builder + independent reviewer) caught integration seams a single pass would have missed.

### Evidence in the repository

We committed the workflow artifacts so the process is inspectable, not just described. Under `.agents/tasks/` you can see, for each workflow run:

- **`plan.md`** — the planner agent's exploration findings and the decomposition of the work into FEATs.
- **`task.json` / `context.json`** — the scoped brief and context each coder agent received.
- **`verdict.json`** — the independent reviewer's final verdict (APPROVED) with the constraints it verified.

Two runs are recorded: `banshee-ui-polish` (the design-system/iconography/beacon-state pass) and `i18n-privacy` (the bilingual internationalization, consent gating, and privacy documentation pass). These files are the ground truth behind the prose above — a judge can open them and confirm exactly how the multi-agent loop decomposed, built, and reviewed each change.

---

## MCP

MCP was used for retrieving up-to-date external documentation during development (current Android `VibrationEffect` / sensor APIs, Firebase Functions v2 migration notes when Node 20 was decommissioned mid-build, and `@turf/turf` v7 type changes). This mattered because the project straddles fast-moving platform surfaces — mid-build, the Node 20 runtime was decommissioned and we had to migrate to Node 22, and the turf v7 API had moved its geometry types to the `geojson` package. Being able to pull current, authoritative information instead of relying on stale training data prevented several dead ends.

---

## What Kiro changed about the build

The honest summary: BANSHEE is a hard project because the physics are unforgiving and the surface area is large (native sensors, DSP, Android service lifecycle, cloud agent, real-time Firestore sync, multilingual UI). Kiro's spec + steering + hook combination let us hold the physics invariant across all of it. The steering file was the system's conscience; the hook was its automated reviewer; the specs were its blueprint. The workflow let us polish to product quality without losing that discipline.

---

## Roadmap to production (out of scope for the hackathon, documented for honesty)

Some engineering is deliberately *not* done, because it serves production rather than the demo:

- **DSP in native C++ via NDK/JNI.** The current DSP is in Kotlin, which is fully functional at 200 Hz on modern devices. For production, moving the matched filter and 200 Hz sampling loop to native C++ would remove garbage-collection jitter. Documented, not built.
- Hardware FIFO batching of the accelerometer for battery life under rubble.
- Multi-region disaster recovery, CI/CD, and load testing for the backend.

Calling these out is itself part of the engineering: we know where the Kotlin demo ends and where a production system begins.
