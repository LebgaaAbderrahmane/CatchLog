# Android Workers

Role A owns WorkManager scheduling and account handoff here through `CL-028`. Role B owns manual sync controls and visible status in the UI.

The MVP uses one unique connectivity-constrained synchronization worker with retry/backoff and the same sync engine as manual sync. No continuous GPS, foreground tracking service, periodic polling, or unrelated background tasks are planned.
