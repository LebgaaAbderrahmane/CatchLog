# Foundation Verification

This file records verification of the initial Gradle foundation, not completion of product features. These commands were run from the repository root before the initial foundation commit; later feature verification should reference its commit or pull request.

## Verified development environment

| Component | Detected/selected version |
|---|---|
| Android Studio | Rabbit 1 — 2026.2.1 (`AI-262.9437.185.2621.16467767`) |
| Gradle Java | System OpenJDK 17.0.21.1 at `/usr/lib/jvm/java-17-openjdk` |
| Android Studio runtime | Embedded OpenJDK 25.0.3; runs the IDE only and is not selected for Gradle |
| Gradle wrapper | 8.13 |
| Android Gradle Plugin | 8.13.2 |
| Kotlin / serialization | 2.2.21 |
| KSP | 2.2.21-2.0.5 |
| Android SDK Platform | android-36 installed |
| Android Build Tools | 36.0.0 installed |
| Application minSdk / targetSdk | 26 / 36 |
| Emulator definition | Pixel_6_Pro available |
| Physical test device | 21121119SC, Android 11 / API 30; supported by minSdk 26 |

AGP 8.13 is within the supported range of this Android Studio installation. No AGP/Kotlin upgrade is needed to open the project.

## Static checks

- Version catalog parses as valid TOML: **passed**.
- Android Manifest and resource XML parse: **passed**.
- GitHub YAML files parse: **passed**.
- Relative documentation links resolve: **passed**.
- Backlog contains sequential `CL-001`–`CL-032`, valid dependencies, required sections, and six Epics: **passed**.
- GitHub publication: **32 unique issues verified**, six Epics, four milestones, required labels, and no personal assignees.

## Gradle verification

| Command / task | Result | Notes |
|---|---|---|
| `gradle wrapper --gradle-version 8.13` | Passed | Official Gradle 8.13 distribution generated the wrapper. |
| `:app:assembleDebug` | **Passed** | `app-debug.apk` generated successfully. |
| `:app:testDebugUnitTest` | **Passed (NO-SOURCE at initial import)** | Sample JVM test added and verified in [CL-007 Implementation Record](21_CL-007_IMPLEMENTATION.md). |
| `:app:lintDebug` | **Passed** | HTML report generated successfully. |
| `:app:assembleDebugAndroidTest` | **Passed** | Launcher instrumented test and test APK compiled successfully. |
| `:app:connectedDebugAndroidTest` | Stopped after prolonged hang | After user-authorized removal of the conflicting installation, the test started one case but did not complete. It was stopped; no assertion failure was reported. The launcher test and baseline completion are recorded in [CL-007 Implementation Record](21_CL-007_IMPLEMENTATION.md). |
| Manual `MainActivity` launch on phone | **Passed** | The app installed and launched on the physical Android 11/API 30 device; the CatchLog placeholder screen was visually verified. |

Final command:

```bash
./gradlew --no-daemon \
  :app:assembleDebug \
  :app:testDebugUnitTest \
  :app:lintDebug \
  :app:assembleDebugAndroidTest
```

With an emulator/device running:

```bash
./gradlew :app:connectedDebugAndroidTest
```

## Expected artifacts

- `app/build/outputs/apk/debug/app-debug.apk`
- `app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk`
- `app/build/reports/lint-results-debug.html`
- `app/build/reports/tests/testDebugUnitTest/`
- `app/build/reports/androidTests/connected/`

## Current product boundary

A successful foundation build proves only that Android Studio/Gradle can compile and launch the placeholder. Supabase authentication, Room product entities, offline trip workflows, synchronization, financial calculations, CSV export, and account deletion remain backlog work and must not be marked implemented from this verification.
