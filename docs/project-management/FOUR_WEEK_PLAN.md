# Four-Week MVP Plan

The plan optimizes for one integrated, demonstrable Android app. Every child issue has one accountable owner as defined in [Team Roles](ROLES.md); the other member reviews and supplies evidence, but does not co-own the issue. Epics are unowned summaries. Dates are relative to project start. The canonical contract was merged before Week 1 implementation (`docs/16_MVP_CONTRACT.md`).

## Week 1 — M1 Foundation

**Goal:** both members can build the same app, authenticate against the development Supabase project, and rely on the merged contract and stable fakes.

| Owner | Planned issues and outcomes |
|---|---|
| **Role A** | Lead `CL-008` Room database/repository foundation and deterministic fakes. Review `CL-007` dependency/package compatibility, `CL-009` schema mapping against the contract, and publish the initial repository contracts/fakes to unblock UI. |
| **Role B** | Lead `CL-007` baseline shell/tests, `CL-009` Supabase development environment/schema/Auth configuration, `CL-010` XML shell/form patterns, and `CL-011` signup/login/logout/session restoration. Complete the pending baseline tests and make the auth route compile against fakes. |
| **Shared work (not an issue)** | Agree fake construction and integration points at repository boundaries; keep `local.properties` untracked; confirm schema field mapping; inspect one another's PRs. No shared issue ownership. |

**Dependency sequence:** `CL-007` is the common baseline; `CL-008` Room work can begin on the agreed contract while the remaining shell/tests finish because the Gradle build and launcher already exist—record this interface-first exception in `CL-008`. `CL-009` follows `CL-007`/`CL-008` conceptually but can draft SQL from the frozen contract; reconcile the mapping before merge. `CL-010` and `CL-011` follow the baseline and Supabase Auth configuration.

**Completion gate:**

- [ ] Clean build and basic unit/instrumentation test tasks run.
- [ ] A user can sign up, sign in, restore a session, and sign out with useful errors.
- [ ] Room creates all contract tables with repositories/fakes compiling; Supabase migrations apply with RLS enabled.
- [ ] Both members can run the same navigation shell and use the repository fakes.
- [ ] No service-role key is in app config/source; development-only email-confirmation setting is documented.

## Week 2 — M2 Offline Core

**Goal:** with airplane mode enabled after membership is cached, the team can demonstrate the operational logbook from business data through trip finances.

| Owner | Planned issues and outcomes |
|---|---|
| **Role A** | Lead `CL-015` vessel repository/domain, `CL-017` trip repository/lifecycle, `CL-020` start/submit/writer guards, and `CL-024` financial calculation/summary. Write pure state/money tests first; provide deterministic repository fakes and coordinate interface-first exceptions where UI/entry issues are still open. |
| **Role B** | Lead `CL-012` Owner business/Captain invite flow early (unblocks A), `CL-016` vessel screens, `CL-018` trip screens, and `CL-021`–`CL-023` catch/expense/sale vertical slices end-to-end over repository contracts. Consume A's fakes while Room implementations are pending. |
| **Shared work (not an issue)** | Integrate one complete Captain trip midweek. Review contracts/denial errors in each other's PRs. Coordinate changes to trip detail layouts or data fields via the contract. |

**Dependency sequence:** `CL-012` supplies membership context and should land early. `CL-015` depends on `CL-008`/`CL-012`; `CL-017` follows `CL-015`; `CL-018` consumes `CL-017`; `CL-020` follows `CL-017`/`CL-018` (domain/repository guards can be tested before UI wiring). `CL-021`–`CL-023` follow `CL-018`/`CL-020`; `CL-024` follows the entry slices but its pure calculator and aggregate queries can be tested first against Room fixtures.

**Completion gate:**

- [ ] Owner creates a business and invites a Captain; Captain joins online with a valid code and invalid/expired/reused codes fail safely.
- [ ] Owner can manage vessels; Captain sees only active assigned-business vessels and cannot mutate them.
- [ ] Captain Draft/Active metadata editing and Draft deletion work offline; Owner views are read-only; another Captain cannot access the trip.
- [ ] Catch, expense, and sale CRUD survive process restart in airplane mode and respect contract owners/roles.
- [ ] Search/filter/sort and sales-minus-expenses estimate update from local data without duplicate/deleted rows.
- [ ] No realtime, GPS, photos, crew shares, payments, or multi-device editor work displaced MVP tasks.

## Week 3 — M3 Connected MVP

**Goal:** secure cloud synchronization and complete the account/reporting lifecycle without weakening the offline core.

| Owner | Planned issues and outcomes |
|---|---|
| **Role A** | Lead `CL-026` RLS/lifecycle policy verification, `CL-027` sync engine/full pull/merge, `CL-028` WorkManager/manual-sync status integration, `CL-029` connected lifecycle/conflict recovery, and `CL-014` secure account-deletion Edge Function/cleanup/minimal confirmation flow. Supply deterministic report data/tests to B. |
| **Role B** | Lead `CL-019` trip search/filter/sort UI if not finished in Week 2, `CL-013` profile/password flows, and `CL-025` CSV export using `ReportRepository`. Review RLS attack cases, conflict/status UI, account-deletion UX copy, and API/field integration; report/fix issues in owned modules. |
| **Shared work (not an issue)** | Use two businesses and both roles for RLS tests; reproduce deletion/conflict cases; coordinate manual sync UI statuses and migration order. Integrate sync before any secondary report formatting. |

**Dependency sequence:** `CL-026` is the security gate for `CL-027`; `CL-027` unblocks `CL-028` and `CL-029`. `CL-013`, `CL-014`, and `CL-025` can proceed once their auth/membership/report prerequisites are available. Do not treat sync as working while RLS is disabled. `CL-014` Edge Function work can begin after the development Auth/project configuration from `CL-009` is stable and `CL-011`/`CL-012` flows exist.

**Completion gate:**

- [ ] Cross-business, unassigned-Captain, role-tampering, and submitted-write requests fail through PostgREST; valid Owner/Captain access succeeds.
- [ ] Every local business write is atomically `PENDING`; eligible dirty creates/updates/tombstones push by UUID before a full authorized pull; clean merges are idempotent, dirty rows are preserved, and errors/conflicts use contract states/codes.
- [ ] Manual sync and connectivity-constrained unique WorkManager jobs call the same engine without duplicate workers or records.
- [ ] Server rules enforce assigned-Captain active writes and submitted immutability after reconnect; `CL-029` whole-trip Keep local/Use server behavior matches the contract.
- [ ] Owner/Captain account deletion works through the verified-JWT Edge Function with documented cleanup rules; no service key ships in the APK.
- [ ] A properly escaped UTF-8 CSV containing trip details, entries, and totals exports through `ACTION_CREATE_DOCUMENT`.

## Week 4 — M4 Validation and Demo Buffer

**Goal:** stop feature expansion, integrate continuously, prove required behavior, and retain time for failures and rehearsal.

| Owner | Planned issues and outcomes |
|---|---|
| **Role A** | Lead `CL-031` end-to-end offline/sync/RLS regression and `CL-032` demo rehearsal/hardening handover. Maintain deterministic fixtures, verify two-business/two-role evidence, fix data/security/sync defects found, and prepare the final APK/setup/demo verification. |
| **Role B** | Lead `CL-030` validated form/accessibility/UI-state polish and fixes on owned screens. Provide journey/report evidence for `CL-031`, review final UX, fix defects in B-owned modules, and rehearse the demo with A. |
| **Shared work (not an issue)** | Run two complete rehearsals (connected and offline-create-then-sync); prepare synthetic two-business fixtures; review final known limitations and presentation questions. Role A is accountable for `CL-031`/`CL-032` completion; both present their owned contributions. |

**Completion gate:**

- [ ] All high-priority acceptance criteria and the end-to-end role/business/offline matrix pass on the selected device/API level.
- [ ] No open crash, data-loss, cross-business access, unauthorized write, or secret-exposure defect remains.
- [ ] The demo shows Owner setup/invite, Captain join, offline trip and finance entries, sync, Owner submitted read-only view, and CSV export.
- [ ] Setup/test evidence and known limitations are accurate; a fresh development environment can reproduce the demo.
- [ ] Production hardening explicitly includes enabling email confirmation, final RLS/function review, secret rotation, backups, and release configuration.

## Scope-cut guidance

Cut in this order when a gate is at risk, while preserving every essential assignment feature:

1. **Visual polish:** animations, elaborate dashboards, extra themes, nonessential icons, and perfect tablet layout.
2. **Convenience options:** optional vessel filter, secondary sort orders, report filename preferences, and optional profile fields. Keep one useful search, status/date filtering, and deterministic sorting.
3. **Report extras:** no PDF, charts, batch exports, or email-sharing integrations. Keep one complete, correct CSV per trip through the document picker.
4. **Sync sophistication:** no realtime, background polling, automatic multi-device merge, rich diff editor, separate outbox table, incremental/cursor-overlap protocol, or full-pull pagination. Keep atomic `syncState = PENDING` writes, dependency-ordered UUID upserts, full authorized pull for the small dataset, idempotent clean merge, dirty preservation, manual/unique connectivity sync, whole-trip Keep local/Use server, retry, and tombstones.
5. **Domain extras:** no inventory reconciliation, crew shares, recurring expenses, multi-currency, or advanced analytics. Keep exact integer money totals and the simple estimate.

**Never cut:** full required account lifecycle, Owner business/Captain invite join, per-business RLS isolation, vessel/trip/entry CRUD, offline persistence, single active-trip Captain writer, submitted immutability, financial estimate, basic search/filter/sort, CSV, or account deletion through an Edge Function. If the schedule still fails, reduce demo data and polish—not authorization or data safety—and record any incomplete acceptance criterion honestly.

## Schedule and ownership notes

- The plan is intentionally ambitious for four weeks. If a task slips, the issue owner cuts scope in the order above and records the decision in the issue; the other member does not silently absorb the issue.
- When a dependency is not finished, the owner proceeds with the contract-defined interface/fake and records the interface-first exception. Integration follows as soon as the dependency merges.
- The non-owner still reviews PRs and provides high-risk test/reproduction evidence; this is collaboration, not co-ownership.
- Contract changes discovered during implementation require agreement from both members and a doc/contract PR before code that depends on the change merges.
