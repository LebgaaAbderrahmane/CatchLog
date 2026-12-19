# CatchLog Project Management

CatchLog is a four-week, two-student Android MVP. This directory is the planning source of truth: it contains six epics and 26 stories/tasks (`CL-001` through `CL-032`). The same specifications are published as GitHub issues; see [Published GitHub Issues](GITHUB_ISSUES.md) for the ID/number mapping. Personal assignees remain pending role selection.

## How the backlog works

- **Epic** — a business/technical outcome spanning several issues. Its body lists every child ID and its milestone is the epic's final completion target.
- **Story** — user-visible behavior with observable acceptance criteria.
- **Task** — enabling technical work, integration, security, or verification.
- Every issue has a stable `CL-###` ID, exactly one parent `epic` (except epics), one accountable `role`, one milestone, dependencies, and a size. IDs are never reused or renumbered.
- **Dependencies** are blocking issue IDs, not a suggested reading order. An issue is ready only when blockers are Done, or when the team records a deliberate interface-first exception with a stable stub and test contract.
- **Size** is relative effort: **S** = up to half a day, **M** = roughly 1–2 days, **L** = roughly 3–4 days. Shared L issues require both roles and must be divided explicitly during planning.

## Labels

Apply one label from each relevant group:

| Group | Labels | Rule |
|---|---|---|
| Type | `epic`, `story`, `task`, `bug` | `bug` is for regression reports only. |
| Ownership | `role-a`, `role-b`, `shared` | Role A = Offline Data, Domain and Sync; Role B = Identity, Android Workflows and Reporting. Shared work still names a lead during weekly planning. |
| Release | `mvp` | All planned `CL-001`–`CL-032` issues are MVP. Excluded ideas stay out of these issues. |
| Priority | `priority-high`, `priority-medium`, `priority-low` | High = milestone/security blocker; medium = required but can follow a blocker; low = polish that may be cut without breaking the MVP. |
| Domain | `foundation`, `data`, `cloud`, `ui`, `auth`, `business`, `account`, `vessels`, `trips`, `finance`, `reporting`, `sync`, `security`, `testing`, `demo`, `production-hardening` | Add only useful domain labels. |

Role labels describe accountability, not personal assignment. Do not add personal names or GitHub assignees to the source documents.

## Milestones

| Milestone | Target | Exit outcome |
|---|---|---|
| **M1 Foundation** | Week 1 | Buildable XML/ViewBinding shell, shared contracts, Room and Supabase schemas, and a working authentication/session path. |
| **M2 Offline Core** | Week 2 | Business membership plus offline vessel, trip, catch, expense, sale, search, lifecycle, and financial-estimate workflows. |
| **M3 Connected MVP** | Week 3 | RLS-verified bidirectional sync, manual/connectivity triggers, account maintenance/deletion, and CSV reports. |
| **M4 Validation** | Week 4 | Integrated role/security/offline regression pass, accessible validated UI, rehearsed demo, and production-hardening handoff. |

An epic can have children in earlier milestones than the epic itself. The milestone gate is not complete until every required child is Done and its integration checks pass.

## Weekly board

Use one GitHub Projects board with these columns, filtered by milestone each week:

1. **Backlog** — future or not yet actionable work. Do not pull directly from here.
2. **Ready** — Definition of Ready is met and dependencies are satisfied.
3. **In Progress** — active implementation. WIP limit: one major issue per role, plus at most one small/shared issue per pair.
4. **Blocked** — work cannot proceed. Add a comment naming the blocker, owner of the next action, and date; pause rather than silently starting unrelated scope.
5. **Review / Verification** — implementation is complete and another person is checking acceptance criteria, tests, UX, and security.
6. **Done — Week N** — acceptance criteria and Definition of Done are met. Keep separate weekly views or use the milestone to preserve burndown history.

At Monday planning, select only the current milestone and name a lead for each shared issue. Hold short contract check-ins, integrate at least midweek, and demonstrate the vertical slice on Friday. A column move is not progress unless working behavior or a verified contract accompanies it.

## Definition of Ready (DoR)

An issue can enter **Ready** when:

- [ ] Its ID, type, parent epic, role, milestone, labels, dependencies, and size are present.
- [ ] Context, in-scope behavior, explicit exclusions, and user/security impact are understood.
- [ ] Dependencies are Done, or an agreed repository/API/schema stub makes parallel work safe.
- [ ] Shared models, navigation entry points, error states, and ownership boundaries are agreed before cross-role work starts.
- [ ] Acceptance criteria are observable, including role restrictions and offline behavior where applicable.
- [ ] Test data and the required unit, instrumentation, SQL/RLS, or manual checks are identified.
- [ ] The work fits its size estimate; otherwise it is split without dropping required MVP behavior.
- [ ] No excluded feature (realtime, GPS, photos, advanced analytics, multi-device editing, and so on) has crept into scope.

## Definition of Done (DoD)

An issue is Done only when:

- [ ] Every acceptance checkbox is demonstrated against a debug build, local database, SQL test, or Supabase development project as appropriate.
- [ ] Kotlin/XML, Room migrations/DAOs, Edge Function, and SQL changes follow the agreed contracts and are reviewed by the other role when cross-cutting.
- [ ] Required automated tests pass; manual test steps, device/API level, and relevant results are recorded on the issue.
- [ ] Forms handle invalid input, loading, empty, error, rotation/process restoration where relevant, and offline state without losing entered data silently.
- [ ] Business isolation, role permissions, submitted-trip immutability, and single-Captain writer rules remain enforced server-side where applicable.
- [ ] Every synchronized Room record follows `docs/16_MVP_CONTRACT.md`: stable UUID, UTC timestamps, `syncState`, optional safe `lastSyncError`, and operational tombstones; each business write and `syncState` update commit atomically; no service-role key or other secret is shipped in the app.
- [ ] Sync pushes all dirty rows/tombstones in dependency order with stable UUID upserts, then full-pulls the authorized business/own-Captain scope; clean rows merge idempotently and dirty rows are never silently overwritten. Last successful sync is UI-only, not a cursor.
- [ ] No new crash, data-loss, security, or high-severity regression remains. Deviations are explicitly accepted and linked rather than hidden.
- [ ] User-facing/setup notes and the backlog index are updated if behavior or dependencies changed.
- [ ] The change is integrated into the team’s main development line and the issue is moved to the weekly Done column.

## Scope rule

CSV is the MVP report format. Email confirmation may be disabled **only in the development Supabase project** to simplify testing; enabling and verifying it is a mandatory production-hardening checklist item in `CL-032`, not permission to omit account verification in production.
