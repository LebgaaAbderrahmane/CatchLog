# Project Definition

## 1. Final title

**CatchLog — Offline Fishing Trip Records and Profitability**

CatchLog is a working product name. Trademark, store listing, domain, and competitor checks are business-validation tasks, not assumptions made by this document.

## 2. Overview

CatchLog helps small fishing businesses replace fragmented paper notes and messages with structured trip records. The Captain can work without connectivity, while the Owner receives synchronized operational and financial information after the trip.

The application is a native Android product with a local-first architecture. It is not a fishing marketplace, navigation aid, regulatory logbook, weather service, or complete accounting system.

## 3. Problem statement

Small boat operators may know their sales total without knowing the result after fuel, bait, ice, and other operating costs. Paper records are difficult to search, compare, back up, and share. Existing generic accounting tools may not match trip-based work or function reliably at sea.

CatchLog addresses this narrower problem:

> How can a Captain capture reliable trip data offline and give an Owner an understandable estimate of trip performance without requiring expensive hardware or a complex ERP?

## 4. Objectives

The four-week project aims to:

1. Provide a usable offline trip record on an Android phone.
2. Keep catches, expenses, and sales connected to the correct trip and business.
3. Calculate an explainable estimated trip result from recorded values.
4. Synchronize changes without duplicating records after retries.
5. Protect each business's data with server-enforced authorization.
6. Demonstrate every mandatory assignment requirement in one coherent workflow.
7. Give both students substantial, independently testable technical ownership.

## 5. Target users and roles

### Owner

A boat owner or small-business manager who manages vessels, invites Captains, reviews trips, and accesses financial summaries.

### Captain

A Captain assigned to an Owner's business who creates and edits their own trips, catches, expenses, and sales while offline, then submits them for Owner review.

### Explicitly excluded from the MVP

Crew members, buyers, accountants, cooperative administrators, and public consumers may be considered later. They are not hidden half-implemented roles in the MVP.

## 6. Scope

### Included in the MVP

- Email/password registration, login, logout, and persistent session.
- Owner business creation and Captain invitation code.
- Owner and Captain permissions enforced by Supabase RLS.
- Profile viewing/editing, password change, and real account deletion.
- Vessel management by Owners.
- Full fishing-trip CRUD by Captains.
- Trip states: Draft, Active, and Submitted.
- Catch, expense, and sale records linked to trips.
- Offline Room persistence and process-death recovery.
- Search, filtering, and sorting of trips.
- Estimated trip revenue, operating costs, and result.
- Manual sync plus connectivity-constrained background sync.
- One Captain writer per trip; no simultaneous multi-device editing.
- CSV trip export.
- Required validation, errors, confirmations, and empty/offline states.
- Automated domain/data tests and manual security/offline validation.

### Optional after the MVP

- PDF reports, photographs, maps, approximate fishing zones, and weather.
- Maintenance records and engine-hour reminders.
- Crew-share calculations and payroll support.
- Cooperative dashboards and advanced comparisons.
- Realtime updates and multi-device conflict resolution.
- Regulatory electronic logbooks and vessel hardware integrations.

A feature is optional only after all mandatory project requirements and the offline/sync demonstration are stable.

## 7. Functional workflow

1. An Owner registers and creates a business with one display currency.
2. The Owner registers vessels and generates a Captain invitation.
3. A Captain registers with the invitation code.
4. Before departure, the Captain creates a trip and adds initial expenses.
5. During the trip, the Captain records catches and additional expenses offline.
6. After landing, the Captain records sales and submits the trip.
7. CatchLog displays revenue, costs, and estimated result.
8. When online, pending data synchronizes with Supabase.
9. The Owner reviews the synchronized trip and exports a CSV report.

## 8. Non-functional scope

- Work on Android 8.0/API 26 or newer.
- Preserve local work if the app process is killed.
- Use large, readable XML layouts with `dp`, `sp`, and accessibility content descriptions.
- Use one business currency and kilograms as the only catch-weight unit in the MVP.
- Store monetary values as integer minor units and weights as integer grams.
- Avoid sensitive values in logs and never ship a service-role key.
- Keep screens responsive by moving database/network operations off the main thread.

## 9. Expected deliverables

- Native Android application and debug APK.
- Organized Kotlin source and XML resources.
- Room schema and Supabase migration/RLS scripts.
- Setup, architecture, user, testing, and contribution documentation.
- Detailed epics, stories, tasks, and acceptance criteria.
- Automated test reports and a completed manual-validation checklist.
- Final presentation and offline-to-online demonstration.
- Individual contribution record linked to issues and pull requests.

## 10. Success criteria

The MVP is successful when a new Owner and Captain can complete the workflow above using synthetic data; an interrupted offline trip loses no saved entries; repeated synchronization does not create duplicates; a second business cannot read or modify the first business's records; and all mandatory account/CRUD/search/filter/sort/form requirements pass the validation checklist.

Commercial adoption, paid subscriptions, and production regulatory compliance are not claims made by the university MVP.

## 11. Business hypothesis and validation

The business hypothesis is a subscription per boat or small fleet, distributed through direct pilots and later cooperatives. Before a real launch, the team should interview approximately five Owners or Captains using their latest real workflow as evidence. Interviews must establish current records, trip-cost calculation, device sharing, connectivity, privacy expectations, units, language, and willingness to pilot. The academic MVP can proceed with synthetic data while this research runs in parallel.
