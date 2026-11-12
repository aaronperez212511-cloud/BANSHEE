# Building BANSHEE with Kiro

> Write-up on how Kiro was used to build BANSHEE — Kiroween 2026, Resurrection category.

BANSHEE is a two-repository system (`BANSHEE` — the Android app; `BANSHEE-OPS` — the cloud backend) that turns commodity Android phones into interactive seismic transceivers for disaster rescue. It resurrects 1970s acoustic modems, driving the phone's Linear Resonant Actuator (LRA) as a structure-borne seismic transmitter at its own 150–250 Hz resonance, using on-off keying (OOK) at the actuator's own resonance, Barker-13 synchronization, a Manchester-coded payload and a CRC-16 check, and receiving with the MEMS accelerometer as a contact geophone.

This document explains, honestly and specifically, how Kiro shaped that build.

---

## Which Kiro surfaces I used, and in what order

| Surface | How it was used in BANSHEE |
|---|---|
| **Kiro IDE** | Where the build started, right away. The specs, steering and hooks in `.kiro/` were written here, and the two workflow runs (`banshee-ui-polish`, `i18n-privacy`) are tracked in the IDE. Evidence: `.kiro/` and `.agents/tasks/`. |
| **Kiro Crew** | After the first phase, day-to-day work moved to Kiro Crew. It keeps long sessions with memory, and it can run `adb`, Gradle, `git` and `gh`. It was used for the receiver fixes, the measurements on two phones, the data audit, issue triage and the documents. The handoff file `.kiro/SESSION-STATE.md` carries the project state between sessions. |
| **Kiro CLI** | Signed up for it after starting with the IDE and Crew. |

What differed in practice: the IDE is where specs, steering and hooks sit next to the code while you edit. Crew is where long, tool-heavy work ran without losing context between sessions. The state a Crew session needs is written down in `SESSION-STATE.md` on purpose, so any session can continue from it.

### Kiro Powers

The IDE Powers panel lists none installed for this project. The role of add-on capabilities was filled by apps from the Kiro Crew Library. These left a trace in this build:

| Crew app or feature | What it did here |
|---|---|
| **Research Lab** | One campaign, completed in 14 cycles, on the question: how can a Manchester OOK signal from a phone's LRA motor (about 175 Hz, about 1 N) cross a 10–20 cm concrete slab and be received by another phone's MEMS accelerometer sampled at 200 Hz? It compared options such as a narrow Goertzel filter, faster sampling, the phone's pose on the surface, and sensor quantization. Each finding carries a confidence label (weak, moderate, strong), so they are hypotheses. One relied on a number from our own notes, a 5000 µs minimum sampling delay on the NOTE 60. Measuring on 10 Nov showed the app sees 4000 µs, and the note was corrected ([`docs/evidencia/2026-11-10-mediciones.md`](docs/evidencia/2026-11-10-mediciones.md)). |
| **Code Review Sage** | Reviewed BANSHEE-OPS PR #1, "validations and rules of the backend" (S2, S4, S5, S7 to S9). The review produced 5 draft comments, 4 of them marked "should fix". |
| **Issue Radar** | Issue triage on BANSHEE-OPS. The issues came from the 9 Nov 2026 code review (BANSHEE-OPS #2 to #10; BANSHEE #4 to #21). |
| **Task Runner** | Opened to plan work. No runs are recorded. |
| **Agent Worlds** | A live view of the project's agent sessions. |
| **Scheduler** | A daily summary of the project at 08:00 (Mexico time). |
| **Artifacts** | Saved summaries, for example "BANSHEE: fixes applied (9 Nov 2026)", with the simulator results table. |

### The author's own research

After the Research Lab campaign, the author kept researching and brought equations into the project, among them stochastic resonance and the Goertzel–Reinsch recurrence. They were not taken on faith. They were checked against the app's real numbers (200 Hz sampling, the energy-based receiver) with a script anyone can run, [`docs/dsp/check-equations.js`](docs/dsp/check-equations.js), and the results are in section 10 of [`docs/investigacion-vibracion.md`](docs/investigacion-vibracion.md):

- A Goertzel filter gains at most about 3.7 dB when the frequency is known, and under 1 dB when it must be searched. That does not close the gap through a thick slab.
- Stochastic resonance needs a bistable element. The receiver has none, and the sensor's smallest step was not known at the time.
- "200 Hz sampling needs 400 Hz" does not apply: the receiver undersamples on purpose.

Stochastic resonance and the Reinsch recurrence are not in the receiver. A Goertzel bank now exists in the receiver behind a flag, off by default; nothing in the app turns it on, and the active path stays the energy detector. In the simulator the bank gave no measurable gain at the 50 % and 90 % exact-packet thresholds (at most 0.1 dB, section 10.3). The project rule is no change without evidence from the simulator.

### Property-based testing (PBT)

Kiro's spec flow can turn requirements into executable properties and generate tests from them ([Kiro docs](https://kiro.dev/docs/specs/correctness/)). A property is a rule that must hold for any input, for example "decode(encode(x)) equals x". The tool tries many inputs and reports the smallest one that breaks the rule.

**BANSHEE does not use Kiro's PBT.** No property-testing library is in the project. It does have hand-written tests of the same kind:

- `crcRejectsAnySingleBitError` flips each bit of a packet and requires the CRC-16 to reject it.
- `noiseOnlyNeverProducesAPacket` feeds 10 minutes of seeded random noise and requires zero accepted packets.
- `TriagePacketTest` checks that every priority survives encoding and decoding.

The frame round trip and the CRC rules would be the first real properties to write.

---

## Spec-driven development

We did not vibe-code BANSHEE. The physics came first, then the specs, then the code.

Before writing a line of Kotlin, we captured the full system as specs under `.kiro/specs/`:

- **`banshee-core.md`** — the DSP pipeline and triage engine, written as requirements with explicit acceptance criteria. For example: *"The transmission uses OOK at the LRA resonance: 200 ms vibrate/silence plus a 50 ms guard per symbol"*, *"The triage packet fits in 3 bytes, followed by CRC-16/CCITT-FALSE, in Manchester (93-symbol frame, 23.25 s)"*, *"The Barker-13 detector finds the start of the frame with Pearson ≥ 0.6 on the energy envelope"*. Each requirement maps to a user story grounded in the real scenario (a victim buried under concrete with no network).
- **`banshee-ops-backend.md`** (in the BANSHEE-OPS repo) — the USGS monitoring agent, geographic intersection, and FCM dispatch, with acceptance criteria like *"FCM uses a data message (not a notification) with priority high to wake the app in Doze mode"*.

The spec approach mattered most because BANSHEE is physics-constrained. A normal app can tolerate a vague requirement; here, "use the speaker" versus "use the LRA" is the difference between a working system and one that loses 99.9% of its energy at the air-concrete boundary. Writing acceptance criteria forced those physical decisions to be explicit and testable *before* implementation, so the code never drifted toward the easy-but-wrong path.

**Versus vibe-coding:** we used conversational (vibe) sessions for exploratory UI work and for wiring Firebase, where the cost of a wrong turn is cheap and reversible. We used specs for the DSP core and the backend pipeline, where correctness is non-negotiable. The split was deliberate.

---

## Steering — encoding the laws of physics

The single highest-leverage Kiro feature for this project was steering.

`.kiro/steering/project.md` is an always-included steering file that encodes the **physical constraints of the system** as hard rules the agent must respect in every response:

- Use the LRA via `VibrationEffect`, never the speaker, for seismic transmission.
- Use OOK + Barker-13 + CRC-16, never conventional FSK (inter-symbol interference makes FSK unintelligible through rubble). An earlier chirp (CSS) design was dropped after a root-cause review: the LRA cannot sweep frequency, and a 200 Hz accelerometer cannot see 100-250 Hz without aliasing.
- The payload is Manchester-coded (1 = vibrate then silence, 0 = silence then vibrate). This came from a field log, not theory: on the NOTE 60, plain OOK data happened to contain a near-perfect Barker-13, and the receiver locked 17 symbols late. We compared the vibrator HAL log (sent bits) with the receiver log (read bits) to find it. With Manchester the payload never has more than two equal symbols in a row, so it cannot imitate the preamble. Each bit is decided by comparing its two halves, with no global threshold.
- Only frame data with a valid CRC-16 may reach the rescuer UI.
- The `ForegroundService` must start via `startForegroundService()` to survive backgrounding.
- Comments in Spanish, identifiers in English (team convention).

It also records the architecture, the stack, and the triage decision tree, so every generated file was consistent with the system design without re-explaining it each time.

The strategy that made the biggest difference: **treating steering as a physics contract, not just a style guide.** Because the constraints were written as absolute prohibitions ("NEVER use the speaker for seismic transmission"), the agent proactively avoided the plausible-but-wrong solutions that a general-purpose assistant would otherwise suggest.

---

## Agent hooks — an automated physics guardrail

We built a hook at `.kiro/hooks/dsp-physics-check.json` that fires on every Kotlin/Java file save (`PostFileSave`, matcher `\.(kt|java)$`). It injects a verification prompt that checks the saved file against the five critical physical constraints: no speaker transmission, no FSK, WakeLock not released while an alert is active, `startForegroundService()` for service start, and no triage reaching the rescuer UI without a valid CRC-16.

**The workflow this automated:** during a build session that touches dozens of files, it is easy for a constraint to slip — a convenience call to `startService()`, a stray mention of a 3 kHz tone copied from a generic audio example. The hook turned "remember the physics every time" into an automatic post-save review. In practice, every `.kt` file we wrote was checked the moment it was saved, and the response recorded an explicit pass/fail against each constraint. It caught the class of mistakes that are individually small but collectively fatal to a physics-based system.

A second hook (`post-save-remind-test.json`) fires on DSP core files to remind us to log the field tests (wood → concrete → concrete-with-rebar) and to keep the frame format coming only from `SeismicFrame` (Barker-13 + Manchester + CRC-16) with `PipelineSweepTest` green.

An early version of the guardrail hook used a `PreToolUse` trigger matching the write tools, which fired on *every* file write regardless of path. We corrected it to `PostFileSave` scoped to source files — a good example of iterating on hook configuration to match the real workflow instead of over-firing.

---

## Kiro Crew — the autonomous cloud agent

BANSHEE-OPS is, conceptually, a Kiro Crew agent: an autonomous cloud microservice whose only job is to watch the planet and pre-emptively wake users in a disaster zone. It polls the USGS GeoJSON feeds every minute (GDACS as a second source is planned, not built yet), computes the geographic intersection of a quake with the registered user base, and fires a high-priority, data-only FCM message that bypasses Doze mode to wake the victim's phone before the cellular network collapses.

We used Kiro to design and implement this agent end to end: the scheduled poller, the `@turf/turf` geographic intersection with a magnitude-scaled impact radius, the batched FCM dispatch with per-device error isolation, and the device registry. It runs in production on Cloud Functions (Node 22), verified with live logs.

---

## Workflows and multi-agent review

For the large, cross-cutting UI/UX polish pass, we ran a Kiro **workflow** rather than editing by hand. The workflow decomposed the work into three FEATs (design system + splash + navigation transitions; vectorized iconography + reusable component library; reconnecting the beacon screen to real service state + a scripted demo mode), then ran an implement-and-review loop with an independent semantic reviewer that verified every critical physics constraint in the resulting code before issuing an APPROVED verdict.

This is where custom agents earned their place: a `wf-coder` agent implemented each FEAT, and a `semantic_reviewer` agent independently checked the diff — including confirming zero emoji glyphs, zero occurrences of a physically wrong label for the band (150–250 Hz is low audible/seismic, not below 20 Hz), LRA-only transmission in the demo path, and Spanish-comment/English-identifier conventions. The two-agent split (builder + independent reviewer) caught integration seams a single pass would have missed.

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

## What's next, and roadmap to production (out of scope for the hackathon, documented for honesty)

The next product steps are a rescuer app with its own accounts and a dedicated prototype unit for longer reach. Both are design only and not built: see [`docs/entrega/whats-next.md`](docs/entrega/whats-next.md) and [`docs/plan-cuentas-rescatista-y-reglas.md`](docs/plan-cuentas-rescatista-y-reglas.md). What is measured today and what is not is in the [README](README.md#status-what-is-verified-and-what-is-not).

Some engineering is deliberately *not* done, because it serves production rather than the demo:

- **DSP in native C++ via NDK/JNI.** The current DSP is in Kotlin, which is fully functional at 200 Hz on modern devices. For production, moving the OOK energy detector and 200 Hz sampling loop to native C++ would remove garbage-collection jitter. Documented, not built.
- Hardware FIFO batching of the accelerometer for battery life under rubble.
- Multi-region disaster recovery, CI/CD, and load testing for the backend.

Calling these out is itself part of the engineering: we know where the Kotlin demo ends and where a production system begins.
