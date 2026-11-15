# BANSHEE - Kiro journal

One entry per task: what changed, how it was verified, and what is still open. Every figure comes
from a command, a file or a cited source.

---

## 2026-11-11 - Task 1: Goertzel-Reinsch check as a JVM test

Branch: `test/goertzel-reinsch-jvm` (from `origin/main`).

Changed
- `app/src/main/java/com/banshee/android/core/seismic/Goertzel.kt` (new): classic and Reinsch Goertzel
  magnitude, float64 or float32 (rounding every intermediate like `Math.fround`). `requireStableEpsilon`
  rejects eps outside [0, 4] and NaN. Not wired into the receiver; the default receiver is unchanged.
- `app/src/test/java/com/banshee/android/dsp/GoertzelReinschTest.kt` (new): port of sections 1 and 2 of
  `docs/dsp/check-equations.js`, with the script's own LCG so the noise realization is the same.
- `docs/investigacion-vibracion.md` §10.2: link to the test. `docs/dsp/check-equations.js`: header note;
  the script stays as the readable reference. Section 3 (Monte Carlo of §10.3) is not ported.

Verified
- `gradlew testDebugUnitTest --tests "com.banshee.android.dsp.GoertzelReinschTest"`: 4 tests, 0 failures.
- Measured (test stdout), all matching the §10.2 table:
  - A: DFT 499.9763455970101, classic 499.97634559700987, Reinsch 499.9763455970096.
  - B: float32 relative error classic 0.3905, Reinsch 2.81e-6.
  - C: v[n] overflows to -Infinity at sample index 11; eps 4202, -1e-9, 4 + 1e-9 and NaN are rejected.
  - D (N = 30, classic float32): 150 Hz 5.15e-8, 175 Hz 2.22e-8, 235 Hz 5.39e-8. All < 1e-7.
    N = 300 (printed, not asserted): 1.24e-7, 2.77e-7, 5.39e-7. 200 Hz (alias 0 Hz, not asserted):
    1.29e-6 at N = 30.

Open
- The full unit suite was not run for this task (only this test was requested).
- Language: `.kiro/steering/project.md` asks for Spanish comments; the owner asked for English in
  everything added to the repo from this task on. New code follows the owner.

---

## 2026-11-11 - Task 2: DSP guardrail also runs GoertzelReinschTest

Branch: `chore/hook-goertzel-test` (from `main` after PR #24).

Changed
- `.kiro/hooks/dsp-physics-check.json`: added a second hook, `Goertzel-Reinsch numerics test`.
  - trigger `PostFileSave`, matcher `core[/\\](seismic|acoustic)[/\\].+\.(kt|java)$` (accepts `/` and `\` separators), `timeout` 600 s.
  - action `type: "command"`, command `.\gradlew.bat testDebugUnitTest --tests "com.banshee.android.dsp.GoertzelReinschTest" --no-configuration-cache`.
  - The existing `DSP Physics Guardrail` hook (agent action, 5 physics checks) is untouched; the diff against `main` has 11 added lines and no removed lines.

Why a command hook
- Kiro's hooks schema (https://kiro.dev/docs/hooks/) supports `action.type: "command"` next to `"agent"`. A command runs in the project root. Exit code 0 adds stdout to the agent's context; any other exit code sends stderr to the agent and flags the hook as failed. Default timeout is 60 s; `timeout` is in seconds. So no workaround was needed.

Verified
- The JSON parses (2 hooks). The command string was read back from the file and executed as written: `BUILD SUCCESSFUL in 19s`, exit 0, `GoertzelReinschTest` 4 tests, 0 failures, 0 errors.
- Matcher checked with PowerShell's regex engine: matches `core/seismic/OokFrameReceiver.kt` and `...\core\acoustic\SeismicFrame.kt`; does not match `core/triage/TriageEngine.kt`, a `.txt` under core/seismic, or the test file itself.

Not verified
- The hook was not fired by an actual save in Kiro IDE or CLI. This session cannot trigger `PostFileSave`. First real check: save a file under `core/seismic` and look for the Gradle run.
- Kiro's docs do not say which shell runs command hooks on Windows. `.\gradlew.bat` works in cmd and PowerShell, not in bash. The repo only has `gradlew.bat` (no `gradlew`), so it is Windows-only already.
- The docs describe `PostFileSave` as firing when the agent saves or modifies files; they do not say whether a save typed by hand fires it.
- The matcher is tested against paths written both ways, but the docs do not say whether Kiro passes absolute or relative paths.

Open
- A Gradle run on every save of a core DSP file costs about 20 s on a warm daemon here (1 min 16 s on the first run in Task 1).

---

## 2026-11-12 - Task 3: Goertzel bank behind a flag, measured against the energy detector

Branch: `study/goertzel-bank-vs-energy` (from `origin/main` at `a080acf`, after PR #24).

Changed
- `OokFrameReceiver`: new constructor parameter `useGoertzel: Boolean = false`. When true, the per-slot, per-axis scalar
  is the maximum over a 19-bin bank (5 to 95 Hz, 5 Hz steps, `Goertzel.omega(f, 200)`, `Goertzel.classicMagnitude`) of
  |X|^2 / N on the high-pass samples of the slot's decision window. A parallel buffer keeps those samples only when the
  flag is on. Synchronisation stays on 25 ms energy bins (too short for a Goertzel window); axis-weight formula,
  Manchester rule, erasures and CRC-16 are the same code.
- `PipelineSimulator.simulate(..., useGoertzel = false)` passes the flag through.
- `app/src/test/java/com/banshee/android/GoertzelVsEnergySweepTest.kt` (new, 5 tests): the same sweep as `PipelineSweepTest`
  with both variants, a finer SNR scan, a clean-channel check, a 10-minute noise check and a bank-definition check.
- `docs/investigacion-vibracion.md` §10.3: measured block added; ideal-bound rows kept and labelled as the bound.
- `docs/evidencia/2026-11-12-goertzel-vs-energy-sweep.txt` and `...-snr-scan.txt`: outputs of the new test.

Verified
- Default path unchanged: `PipelineSweepTest` 8 of 8 pass and its `sweep-result.txt` and `noise-only-result.txt` are
  byte-identical to the ones produced on the unmodified code (baseline taken with the two source files stashed).
- Full unit suite: 74 tests (65 before + 4 from task 1 + 5 new), 0 failures.
- Same sweep (224 cells x 5 trials = 1120 per variant): exact packets energy 215, bank 216; synced 216 in both; bit errors
  over synced trials 1 of 8640 against 0 of 8640. One cell differs (f_r 175 Hz, slab 10 cm, best source, r 0.5 m).
- SNR scan (150/175/235 Hz, wood 19 mm, r = 0, -12 to +12 dB, 100 seeds per point, 7500 trials per variant): SNR for 50 % and
  90 % exact packets differs by at most 0.1 dB between variants (50 %: 2.0/1.8/1.9 dB energy, 2.0/1.7/1.9 bank; 90 %:
  7.6/6.4/7.5 energy, 7.7/6.4/7.5 bank). Exact packets 2959 against 2973 of 7500, 2974 synced. Paired on the same
  recording: only the bank decodes 15, only energy decodes 1. Bit errors over synced trials 16 against 1.
- Undetected errors: 0 in both variants in every trial of both studies. Ten minutes of noise through the bank variant:
  0 false syncs, 0 packets.

Finding
- The ideal bound said 0.8 dB for an unknown frequency. In the simulated full pipeline the threshold gain is not
  measurable (<= 0.1 dB). Synchronisation (energy, identical in both variants) sets the exact-packet threshold: the energy
  receiver already decodes 99.5 % of the frames that synchronise. The bank only reduces the few post-sync bit errors.
  The energy detector stays the default.

Not done / not measured
- Simulation only. No hardware value used or needed; the two-phone test is still the authority.
- A Goertzel-based synchroniser was not tried. The cause of the synchronisation gap (echoes, axis sum, r >= 0.6) was not
  isolated. CPU and battery cost of the bank not measured. Effect of a real sampling-rate error on the bank not evaluated.
- A first build left a stale `PipelineSweepTest.class` (NoSuchMethodError on the changed constructor signature). It is an
  incremental-build artefact, not a source problem; `cleanCompileDebugUnitTestKotlin` with `--no-build-cache` fixed it.
  Anyone pulling this branch may need the same once.
- PR #25 (task 2) was still open when this branch was cut, so this branch does not contain the hook change. Both PRs append
  to `.kiro/KIRO_JOURNAL.md` and `.kiro/SESSION-STATE.md`; expect a trivial conflict on whichever merges second.

---

## 2026-11-12 - Task 4: honesty audit of the materials (no rewrite of what already complies)

Branch: `docs/honesty-audit-materials` (from `origin/main` at `ec2f065`, after PRs #24 and #25; PR #26 still open).

Method
- Rules taken from `docs/investigacion-vibracion.md` §10.4 on `main`, plus the product-honesty rules of the task (rescuer accounts and
  the prototype unit are future work; anonymous read access is stated plainly).
- Every tracked `.md`, `.xml`, `.kt`, `.html`, `.json` and `.ts` file (without `docs/evidencia`) was scanned for the forbidden words
  (unbreakable/guarantee/absolute, through-concrete, 10 m, stochastic, infrasound, chirp/CSS) and the listed files were read in full.
- The privacy statements were checked against `BANSHEE-OPS/firestore.rules` (local clone, `main` at `4cebf65`), the app's Firestore calls
  (`git grep`) and the exported functions of the backend.

Changed (only what overshot)
- `PRIVACY.md`, `PRIVACY.es.md`: "available to authorized rescuers" replaced by the real access (any installation with an anonymous
  session reads the victim map); new section "Current limits of this prototype" (no rescuer accounts, no automatic deletion);
  health retention now says "should be ... purged" like the GPS line already did.
- `app/src/main/res/values/strings.xml`, `values-es/strings.xml` (`privacy_body`): same two facts in the in-app policy text. Key parity
  unchanged (122 strings each).
- `docs/entrega/video-script.md` (English voice-over): "a dedicated unit that can reach farther" -> "aims to reach farther" (the unit is not built
  and its reach is unmeasured).
- `docs/entrega/checklist.md`, blocker 4: marked resolved by this change.

Already complied, left unchanged: `README.md`, `README.es.md`, `docs/entrega/whats-next.md`, `KIRO.md`.

Findings left for the owner (not changed)
- TTS announcements say "Help is on the way" (green, yellow) and "Rescuers alerted" (red). The app cannot know either. Product and life-safety wording.
- "Device protected" / "Protect your device" / "Enable protection" in onboarding mean alert registration, not victim privacy; the word can be misread.
- README heading "Why it works where others fail" sits above the explanation of the speaker loss and reads as a result; the status table below it says the range through concrete is not measured.
- `checklist.md` blocker 2 still says the README, script and checklist are in an unpushed local commit (`95a6a8a`); they are in `main`.
- `KIRO.md` says no equation is in the receiver yet; true on `main` today, stale if PR #26 (optional Goertzel flag, off by default) merges. It also does not
  mention that the hook now runs `GoertzelReinschTest` (PR #25).
- Backend deletion: `firestore.rules` on `main` forbid client deletes, and no function deletes records. The rules deployed on 7 Nov were not re-read.

Not audited (not in the repo): Devpost description, blog post, Social Blitz post, the recorded video, the BANSHEE-OPS README.

Not run: Gradle (host memory was critically low and only text and string resources changed). Strings were checked as well-formed XML with key parity.

---

## 2026-11-12 - Task 5: audit that nothing claims BANSHEE "uses stochastic resonance"

Branch: `docs/stochastic-resonance-audit`, **stacked on `study/goertzel-bank-vs-energy` (PR #26)**, not on `main`. PR #26 was still open when
this ran, and the KIRO.md correction (Goertzel bank exists behind a flag) is only true on that branch. The PR targets that branch; after #26
merges, retarget it to `main` (`gh pr edit <number> --base main`) or let GitHub do it when the branch is deleted.

Method
- Searched every tracked text file (code, comments, docs, UI strings, scripts, HTML) for "estocástic", "stochastic", "bistab" and "dither", and the
  file names for the same words; and for "goertzel" / "reinsch" plus "close the gap", "cierra la brecha", "arregla", "recupera la señal".

Findings
- Nothing in the repo claims BANSHEE uses, applies, implements or is based on stochastic resonance. It appears only in `KIRO.md` (evaluated, needs a
  bistable element, the receiver has none) and in `docs/investigacion-vibracion.md` §10 (intro, §10.1 with the Gammaitoni model and the measured
  quantisation step and noise). No code, UI string or file name mentions it. The only other hits are this journal and `SESSION-STATE.md`, which record the audit itself.
- Nothing says that the Goertzel or Goertzel-Reinsch "fixes" or "recovers the lost signal". `KIRO.md` says it does not close the gap, §10.2/§10.3
  conclude no, and §10.4 forbids presenting it that way.
- Changed one sentence in `KIRO.md`: "None of them is in the receiver yet." was no longer exact after PR #26. Now it says stochastic resonance and
  the Reinsch recurrence are not in the receiver, the Goertzel bank exists behind a flag that is off by default and that nothing in the app turns on
  (`useGoertzel = true` appears only in tests), the active path stays the energy detector, and the bank gave no measurable threshold gain
  (at most 0.1 dB, §10.3). The "does not close the gap" bullet is untouched.

Left as is, for the owner
- §10.1 says the quantiser dither "hoy no se puede evaluar" and then, two bullets later, evaluates it with the measured step and noise (0.6 steps in
  X and Y, 2.8 in Z). The sentence predates the measurement. The conclusion that adding noise only costs SNR is already in the text. Not changed: it
  is a technical passage.
- `KIRO.md` says "the sensor's smallest step was not known at the time". True as history; the step is now measured (0.976 mg NOTE 60, 0.244 mg Realme).

Not in the repo, not audited: Devpost description, blog post, Social Blitz post, the video, the BANSHEE-OPS README.

---

## 2026-11-12 - Extra task: UI strings that promised more than the app can know

Branch: `fix/ui-overpromise-strings` (from `origin/main` at `7ea38b5`, after PR #26 merged).

Changed (string values only, keys untouched, both `values/` and `values-es/`)
- `triage_announce_green`, `triage_announce_yellow`, `triage_announce_red`: "Help is on the way" and "Rescuers alerted" removed. The app cannot know
  that anyone heard the signal or is coming. They now say the beacon is active, which is true (the beacon service transmits the triage priority
  after the assessment). Colour word, "Do not move" (yellow) and the calm closing are kept.
- `onboarding_registered_title`, `onboarding_register_action`: "Device protected" / "Enable protection" -> "Alerts enabled" / "Enable alerts" (ES "Alertas
  activadas" / "Activar alertas"). Checked in `OnboardingViewModel` and `DeviceRegistrationRepository`: the registration signs in anonymously, reads
  the last location and calls `registerDevice` with the FCM token so the backend can send seismic alerts. It is optional for beacon and rescuer mode, so
  it is not what makes the phone a beacon. "Alerts active" was avoided because it can read as "an alert is active now".

Verified
- XML well-formed, 122 strings in each file, key sets identical, only the 10 values above differ.
- `testDebugUnitTest`: 74 tests, 0 failures. `assembleDebug` (no build cache): BUILD SUCCESSFUL.

Same or similar claims found elsewhere, reported and NOT changed
- `triage_announce_black` ("BANSHEE active. Transmitting location." / "Transmitiendo ubicación."): the beacon transmits the triage priority, not the
  location; GPS goes to Firestore only with a network.
- `onboarding_register_title` ("Protect your device" / "Protege tu dispositivo") and `consent_body` ("before enabling protection" / "antes de activar la
  protección") still say protection and now read oddly next to "Enable alerts".
- `.kiro/specs/banshee-core.md` line 48 still lists the old spoken line "Prioridad roja. Rescatistas alertados."
- `docs/diseno/inicio-opciones.html` (three mock-ups) shows "Protege tu dispositivo".
- Code comments that say "protección" (`BansheeIcons.kt`, `OnboardingScreen.kt`, `OnboardingViewModel.kt`, `PrivacyConsentScreen.kt`), and historical files under `.agents/tasks/`.
- `.kiro/steering/project.md` line 93 calls anonymous sign-in "protección inmediata" (it is the architecture note, not user-facing).

---

## 2026-11-12 - Extra task: "For judges" section in both READMEs

Branch: `docs/readme-for-judges` (from `origin/main` at `c9ee118`, after PR #29).

Changed: `README.md` ("For judges: how to try it") and `README.es.md` ("Para los jueces: cómo probarla"), inserted right after "What is BANSHEE?" and before
"The Resurrection" (line 17 in both). 13 lines added to each, nothing else touched. Same 8 points in both files, so the section lists match.

Checked in the repo, not assumed
- minSdk 26 = Android 8.0: `app/build.gradle.kts`. Anonymous sign-in, no credentials: `DeviceRegistrationRepository` (`signInAnonymously`) and `docs/entrega/checklist.md` row 12.
- "DSP simulation mode" / "Modo simulación DSP" is the home-screen button text (`onboarding_simulation`); the README already says the simulator works without the backend.
- Single-phone self-test only has decoded frames: README status table (10 of 11 frames, NOTE 60).
- Demo alert reaches every active device in the zone: `docs/entrega/video-script.md` and BANSHEE-OPS issue #7.
- `gh api repos/.../releases` returns 0 releases.

Wording choices that differ from the request
- Point 7 says the backend is "planned to stay deployed until 29 Jan 2027, the date until which the contest rules require the project to stay available", not "stays deployed and
  testable". `docs/entrega/checklist.md` says the billing plan and budget alerts were not verified.
- Point 5 adds that only a single-phone self-test has decoded frames and that the two-phone link and any range through a surface are not measured, pointing to the status table.
- Point 1 says the APK "is attached to a release". That is not true yet: **no Release exists**. It must be published (checklist row 5) before the repositories go public on 3 Dec.
