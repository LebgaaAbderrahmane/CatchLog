# Research and Technical References

## 1. Course foundation versus independent learning

### Direct foundations visible in the supplied course

- Activity states/lifecycle, back stack, and component declarations.
- Explicit/implicit intents, extras, bundles, URIs, and safe external actions.
- XML Views/ViewGroups, common input widgets, event listeners, resources, and feedback.
- Layout containers, constraints, margins/padding, and responsive interfaces.
- `dp`, `sp`, density, and device-adaptive UI.
- Adapter/data-binding concepts now implemented with RecyclerView and View Binding.

The supplied Chapter 8 PDF was unreadable, so no specific database technology is attributed to it. The assignment itself explicitly requires database storage and CRUD.

### Independent learning required

| Topic | Why CatchLog needs it | Expected depth for MVP |
|---|---|---|
| Kotlin coroutines/Flow | Non-blocking database/network work and observable state | Suspend functions, structured concurrency, StateFlow/Flow collection |
| MVVM/repositories | Satisfy separation and keep Android components manageable | UI state, dependency direction, repository contracts |
| Room | Local-first persistence | Entities, DAOs, relations, transactions, migrations, tests |
| Supabase Auth | Secure managed identity and sessions | Email/password, update/delete constraints, SDK persistence |
| Postgres/PostgREST | Remote storage and synchronization | UUID keys, upsert, timestamps, queries, DTO mapping |
| Row Level Security | Business isolation and role permissions | Policies, helper functions, anonymous/cross-business tests |
| WorkManager | Deferred sync with network constraints | Unique work, backoff, worker testing |
| Offline-first design | Avoid data loss without connectivity | Dirty flags, tombstones, full authorized pull, idempotence, conflict boundaries |
| Supabase Edge Functions | Privileged account deletion without Android admin keys | JWT verification, server secrets, error handling |
| Numerical modeling | Reliable money/weight calculations | Minor units, grams, decimal parsing, range checks |
| CSV security | Safe user-generated export | Escaping, locale-independent values, formula-injection mitigation |
| Android testing | Evidence rather than demo-only confidence | JUnit, Room tests, UI tests, manual RLS/offline tests |

## 2. Product research plan

The startup hypothesis must be tested independently from the university implementation. Interview approximately five Owners/Captains and ask for evidence from their latest trip:

1. How were catches, expenses, and sales recorded?
2. Who calculates trip results and which costs are excluded?
3. When is connectivity unavailable and which phones are used?
4. Is one device shared, and who is allowed to see financial data?
5. Which units, currencies, languages, and report formats are expected?
6. What data must never be shared with buyers or cooperatives?
7. Would the person pilot a simple version using real workflows?

Do not ask only “Would you use this app?” Record concrete behavior and repeated costs. If nobody will enter minimal data, advanced synchronization cannot rescue adoption.

## 3. Official technical references

Accessed or selected during foundation planning in December 2026:

- Android Gradle Plugin compatibility and releases:
  https://developer.android.com/build/releases/gradle-plugin
- Android app architecture guidance:
  https://developer.android.com/topic/architecture
- Room 2.x release notes:
  https://developer.android.com/jetpack/androidx/releases/room
- Room persistence guide:
  https://developer.android.com/training/data-storage/room
- WorkManager documentation:
  https://developer.android.com/topic/libraries/architecture/workmanager
- RecyclerView guide:
  https://developer.android.com/develop/ui/views/layout/recyclerview
- View Binding guide:
  https://developer.android.com/topic/libraries/view-binding
- Supabase Kotlin quickstart:
  https://supabase.com/docs/guides/getting-started/quickstarts/kotlin
- Supabase Kotlin SDK repository and compatibility notes:
  https://github.com/supabase/supabase-kt
- Supabase Auth:
  https://supabase.com/docs/guides/auth
- Supabase Row Level Security:
  https://supabase.com/docs/guides/database/postgres/row-level-security
- Supabase Edge Functions:
  https://supabase.com/docs/guides/functions
- Android security best practices:
  https://developer.android.com/privacy-and-security/security-tips
- Material accessibility guidance:
  https://m3.material.io/foundations/accessible-design/overview
- OWASP Mobile Application Security Verification Standard:
  https://mas.owasp.net/MASVS/
- RFC 4180 CSV conventions:
  https://www.rfc-editor.org/rfc/rfc4180

## 4. Research conclusions affecting the MVP

- Use stable Supabase Kotlin 3.x coordinates rather than migrating a new student project to the December 2026 4.0 alpha namespace.
- Use Room 2.x rather than Room 3 to avoid an unnecessary major-package migration during a four-week project.
- Use AGP 8.13/Gradle 8.13 rather than adopting AGP 9's newer built-in-Kotlin behavior without a project need.
- API 26 is the practical minimum because Supabase Kotlin otherwise needs additional desugaring consideration.
- Avoid realtime WebSockets; manual/WorkManager synchronization demonstrates the required behavior with fewer moving parts.
- Do not store a service-role key in Android merely to simplify account deletion.
- Keep conflict scope narrow and explicit instead of claiming generic offline collaboration.

## 5. Questions requiring experiments, not assumptions

- Does the selected Supabase SDK restore sessions as expected on the team's minimum Android version?
- How should expired offline sessions be communicated without blocking saved local work?
- At what real dataset size does the MVP's full authorized pull become unacceptable, and when should incremental sync replace it?
- Does Owner deletion meet user expectations without unexpectedly removing Captain accounts?
- Is CSV sufficient for real Captains, or is PDF a validated requirement?
- What is the largest practical trip list on the target test device?

Each experiment should produce a short note linked to its issue, including date, versions, result, and decision.
