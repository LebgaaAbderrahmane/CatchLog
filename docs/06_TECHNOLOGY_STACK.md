# Technology Stack

## 1. Selection principles

The stack is chosen for course alignment, offline reliability, security, and a four-week two-person scope—not for popularity. Versions are pinned in `gradle/libs.versions.toml`; an upgrade is a dedicated task rather than an incidental change inside a feature.

## 2. Verified compatibility lock

| Component | Selected version | Purpose and rationale |
|---|---:|---|
| Android Gradle Plugin | 8.13.2 | Stable AGP 8 line, supports the installed API 36 toolchain and avoids AGP 9 built-in-Kotlin migration behavior. Requires Gradle 8.13 and JDK 17. |
| Gradle wrapper | 8.13 | Reproducible version matched to AGP; no system Gradle dependency. |
| JDK / JVM target | 17 | Required by AGP and available in current Android Studio. |
| Kotlin Android / serialization | 2.2.21 | One compiler baseline for source and Supabase DTO serialization. |
| KSP | 2.2.21-2.0.5 | Plugin release matched exactly to Kotlin 2.2.21 for Room compilation. |
| compileSdk / targetSdk | 36 | Uses installed platform/build tools and avoids extension-SDK requirements. |
| minSdk | 26 | Matches Supabase Kotlin's no-extra-desugaring baseline and keeps modern Android APIs available. |
| AndroidX Core KTX | 1.17.0 | Deliberately held before newer Core releases with higher compile-SDK requirements. |
| AppCompat | 1.8.0 | Activity compatibility and XML theme support. |
| ConstraintLayout | 2.2.2 | Adaptive XML interfaces aligned with the course. |
| Lifecycle KTX | 2.11.1 | ViewModel and lifecycle-aware coroutine support. |
| Navigation | 2.10.2 | Planned authenticated/main navigation; explicit intents remain where useful for course concepts. |
| Room | 2.8.5 | Stable `androidx.room` line for offline entities/DAOs/transactions; avoids Room 3's breaking package/plugin model. |
| WorkManager | 2.12.0 | Connectivity-constrained unique sync with retry/backoff. |
| DataStore Preferences | 1.3.0 | Small local preferences and sync-display status; not passwords, data cursors, or custom Auth-token storage. |
| Material | 1.14.0 | Material 3 XML theme and accessible standard widgets. |
| Supabase Kotlin BOM | 3.2.2 | Stable 3.x Auth/PostgREST modules compatible with this Kotlin baseline; no 4.0 alpha migration. |
| Ktor Android client | 3.2.2 | Matched to Supabase 3.2.2's published Kotlin/Ktor compatibility line. |
| Coroutines Android | 1.10.2 | Main-safe suspend/Flow support. |
| Kotlinx Serialization JSON | 1.9.0 | DTO serialization compatible with the selected Kotlin/Supabase line. |
| JUnit | 4.13.2 | Local domain/data test foundation. |
| AndroidX JUnit / Espresso | 1.3.0 / 3.7.0 | Instrumented Android workflow tests. |

### Important compatibility decisions

- **Supabase 3.2.2 is intentional.** Newer 3.x branches move to newer Kotlin/Ktor baselines. Do not replace only the Supabase or Ktor version. A future upgrade must rebaseline the complete set and run all tests.
- **Do not use Supabase 4.0.0-alpha-1.** It changes Maven coordinates/imports to `io.supabase`; mixing 3.x and 4.x is invalid.
- **Do not accept an automatic AGP 9 upgrade.** AGP 9 changes built-in Kotlin behavior and can conflict with the existing Kotlin plugin setup.
- **Do not migrate to Room 3 during the MVP.** Room 3 uses `androidx.room3` artifacts/packages and a different plugin model.
- **Do not upgrade AndroidX Core casually.** Newer releases can require compileSdk 36.1/37 or newer AGP; the selected Core works with plain compileSdk 36.

## 3. Technology trade-offs and learning needs

### Kotlin

**Why:** Native Android support, null safety, coroutines/Flow, concise domain models, and course examples. Java would also satisfy the course but would require mixing styles or more boilerplate.

**Costs:** Coroutine cancellation and Flow collection require independent learning.

**Course status:** Introduced; advanced coroutines are independent.

### XML Views + View Binding

**Why:** Direct alignment with Chapters 2–7 and easy inspection of layouts/resources. View Binding reduces unsafe repetitive `findViewById` calls.

**Alternative:** Jetpack Compose is modern and powerful but adds a new declarative UI paradigm and reduces direct use of the supplied XML material.

**Course status:** XML and View Binding are covered; production state management is independent.

### MVVM + repositories

**Why:** Separates UI, domain, and data as the assignment requires; enables parallel ownership and JVM tests.

**Alternative:** Putting logic in Activities is faster initially but untestable and conflicts with the assignment. A multi-module Clean Architecture would add unnecessary setup.

**Course status:** Independent architecture learning.

### Room 2.8.5

**Why:** Typed SQLite access, observable queries, transactions, migrations, and test support make it suitable for offline-first records.

**Disadvantages:** Schema and mapper work, migration responsibility, no built-in cloud synchronization or encryption.

**Alternative:** Raw SQLite is more manual; Supabase alone cannot provide reliable offline work.

**Course status:** Not attributed to the unreadable database chapter; learn independently.

### Supabase Auth + Postgres/PostgREST

**Why:** Managed email/password identity, useful relational persistence, direct Kotlin SDK, and RLS for per-business security. It avoids building and hosting a custom API during four weeks.

**Disadvantages:** RLS can be difficult, hosted configuration is part of the deliverable, account deletion needs a server function, and the app remains dependent on an external service for sync.

**Alternatives:** Firebase offers mature mobile integration but a different data model and custom local/remote duplication; a custom REST backend provides control but exceeds the MVP.

**Course status:** Independent.

### WorkManager

**Why:** Correct Android abstraction for deferrable synchronization with network constraints and retry.

**Alternative:** A permanent Service would create battery/lifecycle/policy complexity without benefiting occasional sync.

**Course status:** Services are covered; WorkManager is independent.

### CSV export

**Why:** Small, deterministic, testable, and sufficient for the first business report.

**Alternative:** PDF is more polished but adds layout/rendering and device-specific testing. It is a post-MVP enhancement.

**Course status:** Storage Access Framework/document APIs require independent learning; implicit intents are covered.

## 4. Not selected

- Jetpack Compose, Hilt, Room 3, Supabase Realtime, Firebase, custom backend, SQLCipher, Maps/GPS, camera libraries, PDF renderer, and multi-module Gradle.
- Hilt may help larger projects, but manual application-level wiring is easier for two students to understand initially. If dependency graphs become difficult, introduce Hilt through a dedicated architecture issue.
- SQLCipher is not included in the academic MVP. Production local-data hardening must be reviewed rather than claiming app-private Room storage protects against a compromised device.

## 5. Learning plan

Before or during the relevant epic, each member should work through official documentation and create a tiny disposable experiment—not a second app deliverable:

1. Kotlin suspend/Flow and ViewModel lifecycle.
2. Room entity/DAO/transaction and migration test.
3. Supabase email Auth and an RLS-protected two-user table.
4. WorkManager unique network-constrained worker.
5. DTO upsert/mapping and repeated-sync idempotence.
6. For Role B, Edge Function JWT verification and Android CSV `ACTION_CREATE_DOCUMENT` export.

The repository's `docs/12_RESEARCH.md` links official references. Version upgrades require repeating the clean build and compatibility review.
