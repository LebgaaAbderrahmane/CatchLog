# CatchLog Documentation

This documentation is organized so the team can understand the product before implementing it, then use the same documents as review and demonstration references.

## Recommended reading order

1. [Project Definition](01_PROJECT_DEFINITION.md) — problem, users, objectives, scope, and deliverables.
2. [Requirements and Acceptance Criteria](02_REQUIREMENTS.md) — mandatory behavior and assignment traceability.
3. [System Architecture](03_ARCHITECTURE.md) — components, responsibilities, data flow, and design decisions.
4. [MVP Contract](16_MVP_CONTRACT.md) — canonical field names, permissions, repository interfaces, and result/error types.
5. [Data Model and Synchronization](04_DATA_AND_SYNC.md) — persistence relationships, state transitions, calculations, and sync rules.
6. [Security and Privacy](05_SECURITY.md) — authentication, RLS, account deletion, secrets, and threat controls.
7. [Technology Stack](06_TECHNOLOGY_STACK.md) — selected versions, alternatives, trade-offs, and learning requirements.
8. [Project Setup](07_SETUP.md) — Android Studio, Gradle, environment variables, and Supabase initialization.
9. [Testing and Validation](08_TESTING.md) — automated tests, manual scenarios, and release gates.
10. [Git and Collaboration Workflow](09_GIT_WORKFLOW.md) — branches, commits, reviews, and integration.
11. [User Guide](10_USER_GUIDE.md) — expected Owner and Captain workflows.
12. [Final Demonstration](11_DEMONSTRATION.md) — presentation sequence, contributions, and likely questions.
13. [Research and Technical References](12_RESEARCH.md) — official references and topics requiring independent learning.
14. [Individual Contribution Records](13_CONTRIBUTIONS.md) — role selection, issue/PR evidence, and shared work.
15. [Validation Log](14_VALIDATION_LOG.md) — build, security, and manual acceptance evidence.
16. [Foundation Verification](15_FOUNDATION_VERIFICATION.md) — exact local Android Studio/Gradle verification results.
17. [CL-008 Room Foundation](17_CL-008_IMPLEMENTATION.md) — contract implementation, schema summary, fakes, and verified tests.
18. [CL-015 Vessel Repository](18_CL-015_IMPLEMENTATION.md) — Room vessel repository, validation, membership boundary, and verified tests.
19. [CL-017 Trip Repository](19_CL-017_IMPLEMENTATION.md) — Room trip repository, query rules, transition validation, and verified tests.
20. [CL-024 Financial Summary](20_CL-024_FINANCIAL_SUMMARY.md) — pure trip calculator, Room aggregates, report repository, and verified tests.
21. [CL-007 Android Baseline](21_CL-007_IMPLEMENTATION.md) — Fragment/ViewModel baseline and debug Supabase configuration.
22. [CL-009 Supabase Schema](22_CL-009_IMPLEMENTATION.md) — ordered migrations, RLS baseline, and membership RPCs.
23. [CL-010 XML Shell](23_CL-010_IMPLEMENTATION.md) — navigation shell and reusable XML form patterns.
24. [CL-011 Auth and Session](24_CL-011_IMPLEMENTATION.md) — Supabase Auth adapter, session routing, and logout warning.
25. [CL-012 Business Setup and Invite Join](25_CL-012_IMPLEMENTATION.md) — Owner business setup, Captain invite/join, membership cache, and verified RPC/RLS fixtures.
26. [CL-020 Trip Entry Repository](26_CL-020_TRIP_ENTRY_REPOSITORY.md) — entry validators, Room entry repository, single-writer rules, and verified tests.
27. [CL-026 Operational RLS](27_CL-026_OPERATIONAL_RLS.md) — operational RLS policies, lifecycle/immutability triggers, and PostgreSQL/PostgREST matrices.
28. [Branding and Splash](28_BRANDING_AND_SPLASH.md) — vector mark, adaptive launcher icon, and animated session-gate splash.
29. [CL-027 Sync Engine](29_CL-027_SYNC_ENGINE.md) — dirty-flag push order, full authorized pull merge, conflicts, and status store.
30–36. Role B workflow implementation records: profile/password, vessels, trips, search/filter, catches, expenses, sales.
37. [CL-028 Sync Controls](37_CL-028_SYNC_CONTROLS.md) — WorkManager scheduling, manual sync action, visible status, and connectivity handling.
38. [CL-029 Conflict Recovery](38_CL-029_CONFLICT_RECOVERY.md) — whole-trip Keep local / Use server recovery, or deleted local/remote state handling.
39. [CL-014 Account Deletion](39_CL-014_ACCOUNT_DELETION.md) — secured Edge Function, local cleanup, and online confirmation flow.
40. [CL-020 / CL-024 Verification](40_CL-020_CL_024_VERIFICATION.md) — lifecycle guards, sync-state honesty, and financial estimate closure.
41. [CL-031 MVP Regression](41_CL-031_MVP_REGRESSION.md) — end-to-end/offline/security matrix, hosted RLS evidence, and go/no-go.
42. [CL-032 Demo & Production Hardening](42_CL-032_DEMO_AND_PRODUCTION_HARDENING.md) — timed demo script, reset/recovery steps, API 37 rehearsal evidence, known limitations, and production checklist.
43. [CL-030 UI Polish & Accessibility](43_CL-030_UI_POLISH_ACCESSIBILITY.md) — SavedState restoration without password persistence, error focus, keyboard actions, TalkBack labels, distinct empty states, and spot-check evidence.
44. [Harbor Ledger UI Redesign](44_HARBOR_LEDGER_UI_REDESIGN.md) — Harbor Ledger visual system, bundled fonts, navy/sea-glass/teal theme, dashboard home, card lists and redesigned forms.
45. [Harbor Ledger Nav, Home Stats & Filter Sheet](45_HARBOR_LEDGER_NAV_HOME_FILTERS.md) — bottom navigation, stats-driven Home dashboard, Owner invite in Profile, filter bottom sheet and date pickers.
46. [Harbor Ledger Follow-up 2](46_HARBOR_LEDGER_POLISH_DATEPICKERS_PERF_TRIPDETAIL.md) — global date/time pickers, performance fixes, Owner money card, currency dropdown, Trip detail top card + tabs + app-bar/bottom actions.
47. [Fish Species Dropdown](47_FISH_SPECIES_DROPDOWN.md) — catalog-backed catch species dropdown, catch-filtered sale species dropdown, cached icons, and PR #64 follow-up fixes.

## Working documents

- [Project Management Guide](project-management/README.md)
- [Team Roles](project-management/ROLES.md)
- [Four-week Plan](project-management/FOUR_WEEK_PLAN.md)
- [Epic and Issue Backlog](project-management/BACKLOG.md)
- [Published GitHub Issue Mapping](project-management/GITHUB_ISSUES.md)
- [Individual Issue Specifications](project-management/issues/)

## Documentation rules

- Update the relevant document in the same pull request as a behavior or architecture change.
- Mark proposed behavior as **planned** and verified behavior as **implemented**.
- Record important deviations from the MVP instead of silently expanding scope.
- Never place credentials, personal fishing data, or production exports in documentation.
- Keep examples synthetic and clearly labeled.
