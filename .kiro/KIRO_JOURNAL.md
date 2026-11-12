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
