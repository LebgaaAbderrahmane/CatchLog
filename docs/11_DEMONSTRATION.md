# Final Demonstration and Presentation

## 1. Presentation objective

The demonstration should prove a coherent offline business workflow and the assignment requirements—not merely show attractive screens. Target approximately 15–20 minutes, with time for questions.

> For the finalized rehearsal/runbook, fixture reset commands, recovery steps, and production-hardening checklist, use [CL-032 Demo and Production Hardening](42_CL-032_DEMO_AND_PRODUCTION_HARDENING.md). This document remains the presentation narrative and Q&A reference.

## 2. Preparation

- Use two synthetic businesses and at least Owner A/Captain A test accounts.
- Seed a small set of realistic trips, catches, expenses, and sales.
- Verify Supabase development settings and migrations the day before.
- Test airplane-mode behavior, process restart, account deletion, and CSV sharing twice.
- Build the debug APK from the exact demonstration commit.
- Prepare a local fallback recording only as backup; live behavior remains the primary evidence.
- Remove tokens, invite codes, personal emails, and real financial data from screenshots.

## 3. Recommended demonstration sequence

### Step 1 — Problem and product (1 minute)

Explain that sales alone do not show whether a fishing trip was worthwhile. CatchLog connects offline operational records with trip costs and estimated result.

### Step 2 — Architecture and roles (2 minutes)

Show the Android → domain/repository → Room ↔ Supabase diagram. Explain Owner versus Captain and why one Captain writer avoids unnecessary conflict complexity.

### Step 3 — Owner setup (2 minutes)

Register/sign in as Owner, create a business and vessel, and generate a Captain invitation. Explain that role/business membership is server-controlled.

### Step 4 — Captain offline trip (4 minutes)

1. Sign in as Captain before enabling airplane mode.
2. Enable airplane mode visibly.
3. Create a Draft and start the trip.
4. Add catches and fuel/bait/ice expenses.
5. Rotate or background the app, then force-stop and reopen it.
6. Show that records and pending-sync state remain.

This is the most important technical demonstration.

### Step 5 — Sales and financial calculation (2 minutes)

Add sales, show revenue/cost/result, and explain minor-unit money and gram-based weight storage. State clearly why this is an estimate rather than complete accounting profit.

### Step 6 — Submit and synchronize (3 minutes)

1. Submit the complete trip and show that it is read-only.
2. Disable airplane mode and select **Sync now**.
3. Show pending records completing without duplicates.
4. Open the Owner view and show the same trip and financial summary.

### Step 7 — Assignment requirements (2 minutes)

Demonstrate trip search, combined filters, sorting, edit/delete on a separate Draft, profile editing, and CSV export. Do not waste time repeating identical forms.

### Step 8 — Security and validation (2 minutes)

Show a validation error, an invalid invite, and summarize the cross-business RLS tests. Explain why privileged account deletion is server-side and why hiding UI buttons is not authorization.

### Step 9 — Contributions and limitations (1–2 minutes)

Each member presents their own technical decisions and test evidence. End with limitations: one writer per trip, no realtime collaboration, no GPS/regulatory compliance, and development-only email-confirmation settings.

## 4. Individual presentation responsibilities

### Role A — Offline Data, Domain and Sync

Explain:

- Why Room is the local read source.
- UUID/tombstone/dirty-record design.
- State transitions and financial precision.
- Push/pull ordering, retries, and dirty-row protection.
- The most difficult sync test and its result.

### Role B — Identity, Android Workflows and Reporting

Explain:

- Owner/Captain onboarding and invitation flow.
- Persistent session and account lifecycle.
- XML navigation, validation, accessibility, and lifecycle handling.
- RLS-visible UI behavior and server-side account deletion.
- CSV sanitization/export and UI/integration tests.

Both should be able to explain the shared data contracts and answer questions about the whole workflow.

## 5. Likely teacher questions

### Why both Room and Supabase?

Room guarantees offline use and immediate local reads; Supabase provides identity, backup/synchronization, and Owner access. Room alone would not provide cross-device business sharing; Supabase alone would not provide reliable work at sea.

### How do you prevent duplicate records?

Records receive UUIDs locally before their first sync. Upserts use those stable IDs, unique WorkManager prevents parallel sync, and retries never generate new identities. Tests repeat the same operations and inspect record counts.

### What happens if two users edit together?

The MVP intentionally prohibits normal collaborative editing through one assigned Captain writer and read-only Owners/Submitted trips. Remaining version anomalies preserve dirty local data and surface a conflict. Recovery is limited to an authorized whole-trip **Keep local** or **Use server** choice; field-level/general collaborative merging is future work.

### Is role-based access secure?

Only because Postgres RLS derives identity and membership from the authenticated user and is tested across businesses. Android visibility checks are only usability features.

### How is account deletion implemented without exposing admin keys?

A Supabase Edge Function verifies the caller's normal JWT, applies the documented business-data policy, and performs admin deletion server-side. The service-role key is stored only in function secrets.

### Why integer minor units and grams?

They avoid common binary floating-point errors and make calculations exactly testable. Conversion and formatting occur at the boundaries.

### Why WorkManager instead of a permanent Service?

Synchronization is deferrable network work, not a continuous user-visible foreground task. WorkManager provides network constraints, retry/backoff, and unique execution without an unnecessary persistent service.

### Which course concepts are visible?

Activities/lifecycle, explicit and implicit intents, extras/URIs, XML Views and layouts, `dp`/`sp`, adapters/RecyclerView concepts, input controls, event listeners, resources, and user feedback.

### What is original compared with a CRUD application?

Offline-first trip economics, local/remote consistency, single-writer synchronization, business-isolated roles, and the airplane-mode/process-restart workflow. CRUD remains necessary but is not the only technical contribution.

### What would you improve with more time?

Prioritize measured user needs: post-submission corrections, production session/local-data hardening, incremental/paginated sync when dataset size justifies it, PDF reports, and carefully designed collaborative editing—not a random collection of advanced features.

## 6. Questions the team should ask itself before presenting

- Can both members explain every formula and trip state?
- Can we prove RLS denial, not just allowed access?
- Does offline data survive a real process kill?
- Do we handle account deletion honestly if the server fails?
- Does the demo still make sense if synchronization is temporarily unavailable?
- Are all claims matched by implemented behavior and test evidence?
