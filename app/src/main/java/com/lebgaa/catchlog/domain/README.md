# Domain Layer

This package is reserved for plain Kotlin models, repository interfaces, validators, trip-state rules, financial calculations, and query specifications (Role A, with shared contract review).

Domain code must not import Android, Room, Ktor, or Supabase classes. Keeping these rules platform-independent makes them testable with local JVM tests and prevents UI or backend frameworks from controlling business behavior.
