# Project Setup

This guide separates the **working Gradle foundation** from the later Supabase feature setup. The placeholder Android app compiles without backend credentials; authentication and synchronization cannot work until their backlog issues and migrations are complete.

## 1. Required software

| Software | Required version/configuration |
|---|---|
| Android Studio | Current stable version compatible with AGP 8.13 |
| JDK | 17 for Gradle; on this machine use `/usr/lib/jvm/java-17-openjdk` |
| Android SDK Platform | `android-36` |
| Android SDK Build Tools | `36.0.0` |
| Android Platform Tools | Current stable, for `adb` |
| Git | Current stable |
| Node.js/npm | Only if using Supabase CLI through `npx`; current LTS recommended |

Do not accept Android Studio's automatic AGP/Kotlin upgrade prompts without a dedicated compatibility issue.

## 2. Clone and inspect

```bash
git clone https://github.com/LebgaaAbderrahmane/CatchLog.git
cd CatchLog
git remote -v
java -version
```

Expected project root entries include `settings.gradle.kts`, `gradlew`, `app/`, `docs/`, and `supabase/`.

## 3. Android SDK setup in Android Studio

1. Open **Settings/Preferences → Languages & Frameworks → Android SDK**.
2. Under **SDK Platforms**, install **Android 16 / API 36** if absent.
3. Under **SDK Tools**, install:
   - Android SDK Build-Tools 36.0.0.
   - Android SDK Platform-Tools.
   - Android Emulator if using an emulator.
4. Create an API 26+ emulator, preferably API 36 for final verification.

The command-line alternative, with `sdkmanager` already on PATH, is:

```bash
sdkmanager "platforms;android-36" "build-tools;36.0.0" "platform-tools"
```

## 4. Open the Gradle project

1. Select **File → Open**.
2. Choose the `CatchLog` directory containing `settings.gradle.kts`, not the parent course-material directory and not only the `app` subdirectory.
3. Select **Trust Project** only after reviewing the source.
4. Under **Settings → Build, Execution, Deployment → Build Tools → Gradle → Gradle JDK**, choose **Add JDK** and select `/usr/lib/jvm/java-17-openjdk`, then select that JDK 17 entry. Android Studio's own embedded runtime is newer on this machine; it runs the IDE and is not the project's verified Gradle JDK. You do not need to download JDK 21.
5. Let Android Studio use `./gradlew`; do not replace the wrapper with an arbitrary system Gradle.
6. Run **Sync Project with Gradle Files**.
7. Select the `app` run configuration and launch the placeholder screen.

If `local.properties` does not exist, Android Studio can generate the SDK path automatically. The build also recognizes `ANDROID_HOME` or `ANDROID_SDK_ROOT`.

## 5. Local configuration

For command-line builds or Supabase feature work:

```bash
cp local.properties.example local.properties
```

Edit `local.properties`:

```properties
sdk.dir=/absolute/path/to/Android/Sdk
supabase.url=
supabase.publishableKey=
```

- Change `sdk.dir` to your own path or let Android Studio manage it.
- Empty Supabase values are valid only for the placeholder build.
- `local.properties` is ignored by Git; never commit it.
- Environment variables `SUPABASE_URL` and `SUPABASE_PUBLISHABLE_KEY` can be used instead of the two Supabase properties.
- The Android app never needs `SUPABASE_SERVICE_ROLE_KEY`.

## 6. Verify the foundation

```bash
chmod +x gradlew                 # normally already executable
./gradlew --version
./gradlew :app:assembleDebug
./gradlew :app:testDebugUnitTest
./gradlew :app:lintDebug
```

Expected outputs:

- Gradle 8.13 and JVM 17 in `./gradlew --version`.
- `BUILD SUCCESSFUL` for each task.
- Debug APK at `app/build/outputs/apk/debug/app-debug.apk`.

For instrumented tests, start an emulator or connect a device with USB debugging, then run:

```bash
adb devices
./gradlew :app:connectedDebugAndroidTest
```

The initial repository has no product-feature tests; this command becomes meaningful as test issues are completed.

## 7. Important files and directories

| Path | Purpose |
|---|---|
| `settings.gradle.kts` | Names the project, configures repositories, includes `:app`. |
| `build.gradle.kts` | Declares plugins shared by the build without applying them globally. |
| `gradle/libs.versions.toml` | Single source of pinned plugin/dependency versions. |
| `gradle.properties` | Gradle memory, AndroidX, and Kotlin settings. |
| `gradlew` / `gradlew.bat` | Wrapper launchers for Unix/Windows. |
| `gradle/wrapper/` | Wrapper JAR and Gradle 8.13 distribution configuration. |
| `app/build.gradle.kts` | Android SDK, application ID, BuildConfig, View Binding, and dependencies. |
| `app/src/main/AndroidManifest.xml` | Permissions, application theme, and exported launcher Activity. |
| `app/src/main/java/` | Kotlin packages for UI, domain, and data. |
| `app/src/main/res/layout/` | XML screen layouts. |
| `app/src/main/res/values/` | Strings, colors, and themes. |
| `docs/` | Product/technical specifications and project-management source. |
| `supabase/` | Future migrations and server-side functions. |

## 8. Supabase development setup (during backend issues)

### Create and connect a project

The repository now includes the `CL-009` schema migrations and `supabase/config.jsonc` development Auth baseline. See [CL-009 Implementation Record](22_CL-009_IMPLEMENTATION.md).

1. Create a development Supabase project in the dashboard.
2. Enable email/password Auth and set minimum password length 8.
3. For the university development environment only, email confirmation may be disabled to simplify registration. Production requires a deliberate confirmation flow.
4. Copy only the project URL and publishable/anon key into untracked `local.properties`.
5. Do not copy the service-role key into Android.

With Node.js available, Supabase CLI can be used without a global package installation:

```bash
npx supabase@latest --version
npx supabase@latest login
npx supabase@latest link --project-ref YOUR_PROJECT_REF
```

After migration issues create the SQL files:

```bash
npx supabase@latest db push
```

After the account-deletion function issue is implemented and reviewed:

```bash
npx supabase@latest functions deploy delete-account --project-ref YOUR_PROJECT_REF
```

Function secrets are configured through Supabase's secret-management interface. Never place them in Android `local.properties`, Git, issue text, or command output shared in presentations.

### Current backend boundary

`CL-009` adds the ordered migrations for tables, RLS baseline, registration/invite RPCs, and the development Auth config. `CL-026` adds the full operational RLS policies and cross-business matrix; `CL-014` adds the account-deletion Edge Function. Until those land, do not claim the connected MVP or account deletion is implemented.

## 9. Git repository workflow

The repository already exists on GitHub, so use `git clone`, not `git init`. After reviewing the initial uncommitted foundation, explicitly decide when to create its first commit. Subsequent work follows `docs/09_GIT_WORKFLOW.md` using issue-linked feature branches and pull requests.

## 10. Initial implementation sequence

1. Choose Role A or Role B as described in `docs/project-management/ROLES.md`.
2. Assign the first unblocked foundation issues.
3. Agree on shared models/repository contracts before parallel feature work.
4. Complete identity and Room foundations before relying on remote sync.
5. Integrate small issue branches frequently rather than waiting for Week 4.

Exact tasks and acceptance criteria are in `docs/project-management/BACKLOG.md` and `docs/project-management/issues/`.

## 11. Troubleshooting

### `SDK location not found`

Set `sdk.dir` in `local.properties` or configure `ANDROID_HOME`/`ANDROID_SDK_ROOT`, then verify API 36 is installed. Do not edit source files to work around a missing SDK.

### Unsupported class-file version or JDK error

Select JDK 17 for Gradle and confirm `java -version`/`./gradlew --version`. Do not downgrade source compatibility randomly.

### KSP/Kotlin incompatibility

Keep KSP `2.2.21-2.0.5` with Kotlin `2.2.21`. Upgrade both only through a dedicated dependency issue.

### Supabase package/artifact not found

Use the 3.x group `io.github.jan-tennert.supabase` and BOM `3.2.2`; do not mix it with the 4.x `io.supabase` namespace. Keep Ktor `3.2.2` for this lock.

### An AndroidX dependency requests newer compileSdk/AGP

Restore the pinned catalog version, especially Core `1.17.0`. Do not jump to compileSdk 37 or AGP 9 merely to silence a dependency update.

### Gradle wrapper is not executable

Run `chmod +x gradlew` on Linux/macOS, or use `gradlew.bat` on Windows.

### Placeholder works but Auth/sync does not

Expected until those issues and Supabase migrations are complete. Then verify development URL/publishable key, Auth settings, RLS migrations, network state, and the actual error category. Never solve it by inserting a service-role key or disabling RLS.
