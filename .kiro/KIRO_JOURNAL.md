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
