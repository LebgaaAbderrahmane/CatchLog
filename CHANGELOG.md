# Changelog

All notable CatchLog changes will be recorded here. The format is based on Keep a Changelog, and releases should use semantic versioning once the MVP is tagged.

## [Unreleased]

### Added

- Product definition, requirements, architecture, security, data/sync, setup, testing, workflow, user, demonstration, and research documentation.
- Two selectable team responsibility roles and a detailed four-week epic/story/task backlog.
- GitHub issue/pull-request templates and Android CI configuration.
- Native Android Kotlin/XML Gradle foundation with ViewBinding, package boundaries, baseline tests, and XML navigation shell with reusable form/state patterns (`CL-007`, `CL-010`).
- Room local schema and deterministic repository fakes (`CL-008`), plus operational vessel/trip repositories and financial summary calculations (`CL-015`, `CL-017`, `CL-024`).
- Supabase ordered schema, RLS baseline, membership RPCs, and development Auth configuration (`CL-009`).
- Supabase Auth/session adapter with validated login/signup screens, session restoration/routing, check-email state, and pending-change logout warning (`CL-011`).
- Owner business setup and Captain invite/join flows with Owner invite generation, copy/share plain-text behavior, membership caching, and membership SQL/RLS verification (`CL-012`).

### Not yet implemented

- Vessel/trip/entry XML screens, search/filter/sort, trip lifecycle UI, CSV export, operational RLS/sync/WorkManager, profile/password screens, account deletion Edge Function, and final validation/regression documentation.
