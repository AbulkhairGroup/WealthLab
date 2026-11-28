# BUILD_STATE.md — WealthLab «مصنع الثروة»

> Read this FIRST in any new session, verify it against the actual files/build, then continue.
> Prompt source: `docs/MASTER_PROMPT_v1.13.txt` (v1.13). Product of Abulkhair Group by Islam Abulkhair.

## Environment reality (read before running Gradle)

This sandbox has **no Android SDK, no Gradle, and no preinstalled JDK**. Network egress is limited to
`github.com`, `codeload.github.com`, `api.github.com`, `registry.npmjs.org`, `pypi.org`,
`files.pythonhosted.org`. `dl.google.com`, `maven.google.com`, `repo.maven.apache.org` and
`services.gradle.org` are **not reachable**, so `./gradlew :app:assembleDebug` **cannot run here**.
Per Section 14 of the master prompt, the complete source tree and the exact commands are produced and
what remains unverified is stated plainly:

- The **complete source tree, resources, gradle files and tests** live in this repo.
- Every **pure-Kotlin** layer (money, time, domain engine, rules R1–R13, flows F1–F11, assistant,
  Quick Entry, filters, tracker/audit, calculator, calendar reports, export scheduler, drive-sync
  engine, backup crypto, CSV codec, theme catalogue) is **compiled and tested here**.
- The **whole Android source tree** (Room entities/DAOs/store, DataStore prefs, view-model, every
  Compose screen, widget, WorkManager workers, activity) is **type-checked here** against a
  hand-written stub set for the AndroidX APIs (`.uiverify/stubs`), so API misuse, missing imports
  and signature drift fail the build rather than the device.
- What still needs a machine with the Android SDK: **aapt/R8 packaging, Room's annotation processor,
  lint, and instrumented/Compose UI tests**. Nothing in this repo claims those passed.

## Reproduce the verification done here

The toolchain is not part of the repo. It is two public packages:

```bash
pip install jdk4py --target /tmp/jdkpkg            # JDK 25 (pypi)
npm install kotlin-compiler --prefix /tmp          # Kotlin 2.4.x (npm)
# /tmp/kc.sh wraps kotlinc with that JDK and appends kotlin-stdlib to the caller's -cp
```

```bash
# 1. compile the pure layers
/tmp/kc.sh -nowarn -d /tmp/wl/out-core \
  app/src/main/java/com/abulkhair/wealthlab/core \
  app/src/main/java/com/abulkhair/wealthlab/domain \
  app/src/main/java/com/abulkhair/wealthlab/security/PinHasher.kt \
  app/src/main/java/com/abulkhair/wealthlab/security/SessionSecrets.kt \
  app/src/main/java/com/abulkhair/wealthlab/data/backup \
  app/src/main/java/com/abulkhair/wealthlab/data/csv \
  app/src/main/java/com/abulkhair/wealthlab/ui/theme/Themes.kt \
  app/src/main/java/com/abulkhair/wealthlab/ui/theme/SemanticColors.kt

# 2. compile + run the JVM suite (150 tests; JUnit shim + reflective runner)
/tmp/kc.sh -nowarn -cp /tmp/wl/out-core:/tmp/wl/runner.jar -d /tmp/wl/out-test \
  app/src/test/java/com/abulkhair/wealthlab
java -Dfile.encoding=UTF-8 -cp /tmp/wl/out-test:/tmp/wl/out-core:/tmp/wl/runner.jar:\
/tmp/node_modules/kotlin-compiler/lib/kotlin-stdlib.jar RunnerKt /tmp/wl/out-test

# 3. type-check the WHOLE app tree (Android) against the stub set
/tmp/kc.sh -nowarn -d /tmp/wl/out-stubs .uiverify/stubs
/tmp/kc.sh -nowarn -cp /tmp/wl/out-stubs -d /tmp/wl/out-app \
  app/src/main/java/com/abulkhair/wealthlab/{core,domain,security,data,ui,widget,work} \
  app/src/main/java/com/abulkhair/wealthlab/MainActivity.kt \
  app/src/main/java/com/abulkhair/wealthlab/AppContainer.kt \
  app/src/main/java/com/abulkhair/wealthlab/WealthLabApp.kt \
  .uiverify/stubs
```

> `.uiverify/stubs` is a **verification aid only** — it is never compiled into the APK. The Gradle
> build uses the real AndroidX artifacts.

### Build on a machine with the Android SDK

```bash
./gradlew clean :app:assembleDebug :app:testDebugUnitTest
# APK: app/build/outputs/apk/debug/app-debug.apk
# optional flavors (off by default, each with its own manifest):
./gradlew :app:assembleCloudAssistant   # BYOK assistant build (adds INTERNET in its own manifest)
./gradlew :app:assembleDrive            # M28 Google sign-in + Drive sync
```

## Suite status

`150 tests, 0 failures` (last run). Per class:

| Class | Tests | Covers |
|---|---|---|
| `FlowsTest` | 24 | F1–F11, R7, R10–R13, 1M-transaction scale |
| `AssistantTest` | 25 | Q1–Q12, Quick Entry parsing, confirmation safety |
| `DataSafetyTest` | 17 | encrypted backup/restore drill, CSV round-trip, PIN/session, profile isolation |
| `CalendarReportTest` | 10 | M25 nine ranges, per-day cells, net-worth-as-of, valuation basis |
| `ExportScheduleTest` | 10 | M30 naming, rotation, Doze/clamp honesty, run outcomes |
| `CalcTest` | 8 | M29 precedence, parentheses, Eastern digits, both separators, div-by-zero |
| `SemanticColorTest` | 8 | R14 fixed semantic text + badge colours per object type |
| `AutomationTest` | 7 | recurring engine, reminders, widget payload |
| `TrackerTest` | 7 | M26 append-only trail, ordering, filters, digest |
| `ThemeCatalogueTest` | 6 | 59 themes apply; string catalogue completeness + bilingual |
| `InterfaceModeTest` | 6 | M27 policies, hidden-but-running, module visibility |
| `CatalogueAdminTest` | 4 | M20 tag/rate/label CRUD through the store: real deletes, profile isolation, rate edit keeps identity + as-of date |
| `ModeConsistencyTest` | 4 | M27 mode-consistency: totals identical in all four modes, hidden modules still counted |
| `EngineTrackerTest` | 4 | engine writes the trail on create/edit/delete, no-op edits stay silent |
| `AssistantTrackerTest` | 4 | «إيه اللي اتغير الأسبوع ده؟» answers from the Tracker |
| `DriveSyncTest` | 6 | M28 ciphertext-only, wrong passphrase, conflict preview, tracker events |

## Module status (M1–M30)

| Module | Status | Evidence |
|---|---|---|
| M1 onboarding | done | `Onboarding.kt` (4 screens: language/digits, space, mode, disclaimer+fresh-or-demo; resumable) |
| M2 home/dashboard | done | `Home.kt` (reorderable sections, privacy eye, demo banner) |
| M3 ledger | done | `Ledger.kt` + `TransactionEditor.kt` (types, tags, receipts, swipe, paging) |
| M4 categories | done | `CategoriesScreen` (2 levels, icon + palette colour) |
| M5 users/profiles/accounts | done | `SpacesScreen`, `AccountsScreen`, isolation in `FlowsTest` |
| M6 budgets | done | name + type (7 kinds), remaining bar amount+%, overspend |
| M7 debts/loans | done | two tabs, linked transactions, full history |
| M8 assets/investments/gold | done | manual price history, karat/workmanship math |
| M9 goals + deposit plan | done | `depositPlanTotalMinor`, shortfall flag, round-up derivation |
| M10 projects | done | linked budget/goal/transactions |
| M11 gameya | done | rounds, members, linked transactions, reminders |
| M12 recurring | done | `RecurringEngine` + worker |
| M13 reminders | done | notification channel + `ReminderScheduler` |
| M14 reports | done | `Reports.kt` + `ReportEngine` (R7 buckets never merged) |
| M15 widget | done | `WealthWidgetProvider` + `WidgetRefresh` (throttled) |
| M16 assistant | done | `AssistantEngine` Q1–Q12, EN/AR, confirmation cards |
| M17 quick entry | done | free-text parsing incl. M29 expressions |
| M18 backup | done | AES-256-GCM envelope, restore drill test |
| M19 CSV import/export | done | UTF-8 BOM, Excel-safe, Arabic-comma safe |
| M20 settings control centre | done | sections → the same manage screens the modules use; tag/label and currency-rate CRUD added (`deleteTag`/`deleteAlias`/`deleteExchangeRate` on the store) |
| M21 quick add | done | `QuickEntryBox` / `QuickEntryScreen` |
| M22 universal filter | done | `FilterEngine` + saved filter groups |
| M23 gameya tracker | done | see M11 |
| M24 filter panels | done | `FilterScreen` (expanded in Full mode) |
| M25 calendar reports | done | `Calendar.kt` + `CalendarReportEngine` (9 ranges) |
| M26 tracker | done | `AuditTrail.kt`, `RoomAuditStore`, `Tracker.kt` screen |
| M27 interface modes | done | `InterfaceModes.kt`, `ModeSwitcher`, onboarding/home/settings |
| M28 Drive flavor | **engine + gated UI done; SDK/OAuth unbuilt** | `DriveSync.kt`, `DriveSyncTest`, `DriveSyncScreen` |
| M29 inline calculator | done | `ExpressionEvaluator`, `AmountField`, `Calculator.kt` |
| M30 scheduled exports | done | `ExportScheduler`, `ScheduledExports.kt`, worker wiring |

## Deferred items (tracked honestly)

- **M28 network half**: the OAuth flow, Drive transport and WorkManager scheduling for the `drive`
  flavor are described by `DriveTransport`/`DriveSyncEngine` but not implemented — the default build
  must stay offline (no login, no INTERNET permission). The decision layer, encryption and the four
  mandatory disclosures are implemented and tested.
- Android SDK compile/assemble/lint/Room-codegen: **unverified in this sandbox** (exact commands above).
- Instrumented/Compose UI tests: not run here.
- Biometric unlock: PIN fallback path implemented; the biometric prompt needs a device.

## Open questions

- None blocking. Data-model choices follow Section 9; schema v2 is additive-only with a migration.

## Last verified commands

- pure-layer compile → OK
- whole-app type check against `.uiverify/stubs` → OK (0 errors)
- suite → **150 passed / 0 failed**

## Next action (one line)

Wire the remaining M28 flavor (OAuth + Drive transport + WorkManager) behind `DriveTransport`, then
run the on-device UI sweep (R13 tap-and-edit, CATALOGUE-700) on a machine with the Android SDK.
