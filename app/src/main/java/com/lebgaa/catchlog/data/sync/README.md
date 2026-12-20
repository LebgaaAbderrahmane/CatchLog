# Synchronization Package

Role A implements the simplified MVP sync contract here through `CL-027`, `CL-028`, and `CL-029`: dirty-record push in dependency order, stable UUID upserts, full authorized pull, idempotent clean merge, dirty-row preservation, tombstones, status persistence, and whole-trip conflict behavior.

No separate outbox, incremental cursor, pagination, realtime client, or generalized conflict-merging framework belongs in the MVP. Android Activities/Fragments never invoke this package directly except through ViewModels consuming `SyncRepository`; repositories and the sync worker provide the boundary.
