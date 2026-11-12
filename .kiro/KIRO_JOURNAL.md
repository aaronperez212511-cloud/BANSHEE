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
