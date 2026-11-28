# BUILD_STATE.md — WealthLab «مصنع الثروة»

> Read this FIRST in any new session, verify it against the actual files/build, then continue.
> Prompt source: `wealthlab-master-prompt-v1.7` (v1.5, 2026-11-28). Product of Abulkhair Group by Islam Abulkhair.

## Environment reality (IMPORTANT — read before running Gradle)

This sandbox has **no Android SDK, no Gradle, and no JDK**, and its network egress is limited to
`github.com`, `codeload.github.com`, `api.github.com`, `registry.npmjs.org`, `pypi.org`,
`files.pythonhosted.org`. `dl.google.com`, `maven.google.com`, `repo.maven.apache.org`,
`services.gradle.org` are **not reachable**, so `./gradlew :app:assembleDebug` **cannot run here**.
Per Section 14 of the master prompt ("If the environment cannot run Gradle, still produce the
complete source tree and the exact commands, and state clearly what remains unverified"):

- The **complete source tree, resources, gradle files and tests are produced** in this repo.
- Every **pure-Kotlin** layer (money, time, domain engine, rules R1–R13, flows F1–F11, assistant,
  Quick Entry, filters, backup crypto, CSV codec, theme catalogue) **is compiled and tested here**
  with a real Kotlin compiler (2.4.21, from the JetBrains-published npm package) + JDK 25 (from the
  `jdk4py` wheel), using a sandbox-only JUnit shim + runner (never shipped).
- Android-only code (Room/Compose/WorkManager/widget) is written to spec and **statically checked**
  as far as possible, but needs a machine with the Android SDK to compile/package.

### Reproduce the verification done in this sandbox

```bash
# one-time toolchain used in the sandbox (not part of the repo)
#   /tmp/jdkpkg/x/jdk4py/java-runtime            -> JDK 25
#   /tmp/npmk/kc2/package/bin/kotlinc            -> Kotlin 2.4.21
#   /tmp/wl/stubs.jar (JUnit shim) + /tmp/wl/runner.jar
# compile pure layers
kotlinc -d out $(find app/src/main/java/com/abulkhair/wealthlab/core \
  app/src/main/java/com/abulkhair/wealthlab/domain app/src/main/java/com/abulkhair/wealthlab/ui/theme \
  -name '*.kt')
# compile + run the JVM test suite
kotlinc -cp out:stubs.jar -d test-out app/src/test/java/com/abulkhair/wealthlab/*.kt
java -cp test-out:out:stubs.jar:runner.jar:kotlin-stdlib.jar RunnerKt test-out
```

### Build on a machine with the Android SDK

```bash
./gradlew clean :app:assembleDebug :app:testDebugUnitTest
# APK: app/build/outputs/apk/debug/app-debug.apk
# optional BYOK cloud assistant build (adds INTERNET permission in ITS OWN manifest only):
./gradlew :app:assembleCloudAssistant
```

## Step status

| Step | Name | Status | Checkpoint result |
|---|---|---|---|
| — | Toolchain discovery | done | No SDK/JDK/Gradle reachable; recorded in DECISIONS.md; pure-JVM verification harness built instead |
| 1 | Foundations (project, theme, DB, money/i18n, models) | in progress | Domain/theme/money/i18n compiled + tested (see latest suite run) |
| 2 | Core models + accounting engine (R1–R13, F1–F6) | done (JVM-verified) | `FlowsTest` 24/24 incl. F1–F11, R7, R10–R13, 1M-txn scale check |
| 3 | Ledger & entry UI | not started | — |
| 4 | Users/profiles/accounts, switcher, isolation | not started | — |
| 5 | Budgets/goals/projects linking | not started | — |
| 6 | Debts/loans/assets/gold/investments | not started | — |
| 7 | Interlinked modules + tap-anything details/edit | not started | — |
| 8 | Calendar + reminders + recurring | not started | — |
| 9 | Automation: recurring engine, reminders, widget | not started | — |
| 10 | Reports/calendar/dashboard/assistant/filters | in progress | Assistant + Quick Entry + Q1–Q12 verified; FilterEngine + matrix test verified |
| 11 | Data safety: CSV, encrypted backup, app lock, cloud flavor | in progress | Crypto, backup/restore drill (D1/F7) and CSV verified; app lock + SAF UI still to write |
| 12 | Polish, demo data, docs | in progress | DemoSeeder verified; theme catalogue 59 themes verified |
| 13 | Final gate | not started | — |

## Last successful commands

- `kotlinc` (2.4.21) compile of `core/` + `domain/` + `ui/theme/` → **OK**
- Test suite `FlowsTest` + `AssistantTest` + `DataSafetyTest` + `ThemeCatalogueTest` → **72 passed / 0 failed**

## Deferred items (tracked honestly)

- Android SDK compile/assemble: **unverified in this sandbox** (see above). Exact commands provided.
- Emulator/instrumented UI tests (R13 tap-and-edit, catalogue-600 sweep): written as far as possible
  as Robolectric/Compose tests; running them needs the Android SDK.

## Open questions

- None blocking. Data-model choices follow Section 9 verbatim.

## Next action (one line)

Room entities/DAOs + RoomAccountingStore, DataStore prefs, repositories, then Compose UI (onboarding → 5 tabs) and WorkManager/widget.
