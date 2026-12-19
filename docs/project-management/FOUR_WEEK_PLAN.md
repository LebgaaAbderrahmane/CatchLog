# Four-Week MVP Plan

The plan optimizes for one integrated, demonstrable Android app, not two separate halves. Dates are relative to the project start. Shared issues receive a named lead during Monday planning without changing their role labels.

## Week 1 — M1 Foundation

**Goal:** both roles can build the same app, authenticate against the development Supabase project, and rely on agreed local/cloud contracts.

| Role | Planned issues and outcomes |
|---|---|
| Role A | Lead `CL-008` Room foundation and sync metadata. Co-lead `CL-009` table/UUID/version alignment. Define repository, trip-state, money, and error contracts for `CL-007`; provide fakes/stubs as soon as schemas stabilize. |
| Role B | Lead `CL-010` XML/ViewBinding shell and `CL-011` signup/login/logout/session. Co-lead `CL-007` app bootstrap and `CL-009` Auth/development configuration. Wire placeholders through real navigation rather than isolated demo screens. |
| Shared | Agree package/module boundaries, one business per user for MVP, entity IDs, UTC/money formats, RLS deny-by-default approach, and test fixtures. Keep email confirmation disabled only in the development project and record this decision. |

**Dependency sequence:** `CL-007` unblocks `CL-008`–`CL-010`; `CL-008`/`CL-009` stabilize contracts; `CL-009` + `CL-010` unblock `CL-011`. UI work can proceed against repository/auth fakes, but not against invented field names.

**Completion gate:**

- [ ] Clean build and basic unit/instrumentation test tasks run.
- [ ] A user can sign up, log in, retain/refresh a session, and log out with useful errors.
- [ ] Room creates all MVP tables; development Supabase migrations apply with RLS enabled.
- [ ] Both roles demonstrate the same navigation shell and agree on repository/domain contracts.
- [ ] No service key is in app configuration/source and production email-confirmation hardening is recorded.

## Week 2 — M2 Offline Core

**Goal:** with airplane mode enabled after membership is cached, the team can demonstrate the operational logbook from business data through trip finances.

| Role | Planned issues and outcomes |
|---|---|
| Role A | Lead `CL-015` vessel repository, `CL-017` trip repository/state machine, `CL-020` lifecycle/writer rules, and `CL-024` financial calculation contract. Implement local data/validation portions of `CL-021`–`CL-023`; add DAO/domain tests as each vertical slice lands. |
| Role B | Lead `CL-012` online Owner business creation and Captain invite/join, `CL-016` vessel UI, `CL-018` trip CRUD UI, and `CL-019` search/filter/sort. Implement XML/ViewModel portions of `CL-021`–`CL-023` and display `CL-024` summary. |
| Shared | Complete `CL-021` catches, `CL-022` expenses, and `CL-023` sales as thin vertical slices, not separate data/UI phases. Test draft/active/submitted permissions and local tombstones together. Midweek, integrate one complete Captain trip before adding remaining polish. |

**Dependency sequence:** membership (`CL-012`) supplies business context; vessel/trip data (`CL-015`, `CL-017`) unblocks screens; trip CRUD and writer rules (`CL-018`, `CL-020`) unblock entries; all entry types unblock `CL-024`. Search (`CL-019`) can follow a stable trip list while other entry work continues.

**Completion gate:**

- [ ] Owner creates a business and invites a Captain; Captain joins online with a valid code and cannot use an invalid one.
- [ ] Both roles see only their cached business context; vessel CRUD and Captain draft-trip CRUD work offline with Owner read-only trip access.
- [ ] Active trips have one Captain writer; submitted trips and all children are read-only, including for the Owner.
- [ ] Catch, expense, and sale CRUD survive process restart in airplane mode and respect trip permissions.
- [ ] Search/filter/sort and sales-minus-expenses estimate update from local data without duplicate/deleted rows.
- [ ] No realtime, GPS, photos, crew shares, payment, or multi-device editor work displaced MVP tasks.

## Week 3 — M3 Connected MVP

**Goal:** secure cloud synchronization and complete the account/reporting lifecycle without weakening the offline core.

| Role | Planned issues and outcomes |
|---|---|
| Role A | Co-lead `CL-026` schema/RLS verification, then lead `CL-027` dirty-flag push, stable UUID upserts, full authorized pull, clean/dirty merge, tombstones, retry-safe writes, and conflict detection. Lead `CL-028` Worker scheduling/account handoff and co-lead `CL-029` server lifecycle/conflict recovery. Supply stable report rows for `CL-025` and local cleanup for `CL-014`. |
| Role B | Lead `CL-013` profile/password and `CL-025` CSV. Implement `CL-028` manual controls/status XML with Role A. Lead `CL-014` Edge Function/deletion UX with shared security review. Test direct client authorization for `CL-026` and role-aware connected UI for `CL-029`. |
| Shared | Use two businesses and both roles for RLS tests; test invalid/expired join codes and delete-account tokens. Integrate sync before adding secondary report formatting. Verify Owner read-only behavior using network requests, not just hidden buttons. |

**Dependency sequence:** `CL-026` is the security gate for `CL-027`; `CL-027` unblocks `CL-028` and `CL-029`. `CL-013`, `CL-014`, and `CL-025` can proceed in parallel once their Week 1/2 dependencies are Done. Do not test sync with RLS disabled.

**Completion gate:**

- [ ] Cross-business and unauthorized same-business reads/writes fail through Postgrest; valid Owner/Captain access succeeds.
- [ ] Every business write is atomically dirty; all dirty creates/updates/tombstones push by UUID before a full authorized pull; clean merges are idempotent, dirty rows are preserved, and pending/failed/conflicted states are visible.
- [ ] Manual sync and connectivity-constrained unique WorkManager jobs call the same engine without duplicate workers.
- [ ] Server rules enforce assigned-Captain active writes and submitted immutability after reconnect.
- [ ] Profile edit, password change, logout, and secure account deletion work; no service key ships in the APK.
- [ ] A properly escaped UTF-8 CSV containing trip details, entries, and totals exports through a user-selected document URI.

## Week 4 — M4 Validation and Demo Buffer

**Goal:** stop feature expansion, integrate continuously, prove required behavior, and retain time for failures and rehearsal.

| Role | Planned issues and outcomes |
|---|---|
| Role A | Co-lead `CL-031` offline/sync/RLS regression matrix and migration/data repairs. Prepare deterministic business/trip fixtures, verify conflict and deletion cleanup, and support `CL-030` corrections that originate in repositories. |
| Role B | Lead `CL-030` form/accessibility/state audit and fixes. Co-lead `CL-031` critical UI journeys and `CL-032` demo script, setup verification, APK/test evidence, and release checklist. |
| Shared | Freeze schema and features after the first full rehearsal unless fixing a release blocker. Run two complete rehearsals: one connected and one with offline creation followed by sync. Reserve at least 1.5 days total for integration defects, retesting, and demo buffer. |

**Dependency sequence:** `CL-030` and `CL-031` can run in parallel after Week 3 features; `CL-032` closes only after both pass. Every fix returns through the relevant acceptance tests and cross-role review.

**Completion gate:**

- [ ] All high-priority acceptance criteria and the end-to-end role/business/offline matrix pass on the selected device/API level.
- [ ] No open crash, data-loss, cross-business access, unauthorized write, or secret-exposure defect remains.
- [ ] The demo shows Owner setup/invite, Captain join, offline trip and finance entries, sync, Owner submitted read-only view, and CSV export.
- [ ] Setup/test evidence and known limitations are accurate; a fresh development environment can reproduce the demo.
- [ ] Production hardening explicitly includes enabling email confirmation, final RLS/function review, secret rotation, backups, and release configuration.

## Scope-cut guidance

Cut in this order when a gate is at risk, while preserving every essential assignment feature:

1. **Visual polish:** animations, elaborate dashboards, extra themes, nonessential icons, and perfect tablet layout.
2. **Convenience options:** extra sort orders, secondary filters, report filename preferences, and optional profile fields. Keep one useful search, status/date filtering, and deterministic sorting.
3. **Report extras:** do not implement PDF, charts, batch exports, or sharing integrations. Keep one complete, correct CSV per trip.
4. **Sync sophistication:** no realtime, background polling, automatic multi-device merge, rich diff editor, separate outbox table, incremental/cursor-overlap protocol, or full-pull pagination; these are post-MVP. Keep atomic dirty flags, dependency-ordered UUID upserts, a full authorized pull for the small dataset, idempotent clean merge, dirty preservation, manual/unique connectivity sync, visible trip-level conflict choices, retry, and tombstones.
5. **Domain extras:** no inventory reconciliation, crew-share calculations, recurring expenses, multi-currency, or advanced analytics. Keep accurate integer-money totals and the simple estimate.

**Never cut:** full required account lifecycle, Owner business/Captain invite join, per-business RLS isolation, vessel/trip/entry CRUD, offline persistence, single active-trip Captain writer, submitted immutability, financial estimate, basic search/filter/sort, CSV, or account deletion through an Edge Function. If the schedule still fails, reduce demo data and polish—not authorization or data safety—and record any incomplete acceptance criterion honestly.
