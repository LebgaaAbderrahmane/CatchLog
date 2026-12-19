# CatchLog Documentation

This documentation is organized so the team can understand the product before implementing it, then use the same documents as review and demonstration references.

## Recommended reading order

1. [Project Definition](01_PROJECT_DEFINITION.md) — problem, users, objectives, scope, and deliverables.
2. [Requirements and Acceptance Criteria](02_REQUIREMENTS.md) — mandatory behavior and assignment traceability.
3. [System Architecture](03_ARCHITECTURE.md) — components, responsibilities, data flow, and design decisions.
4. [Data Model and Synchronization](04_DATA_AND_SYNC.md) — local/remote records, state transitions, calculations, and sync rules.
5. [Security and Privacy](05_SECURITY.md) — authentication, RLS, account deletion, secrets, and threat controls.
6. [Technology Stack](06_TECHNOLOGY_STACK.md) — selected versions, alternatives, trade-offs, and learning requirements.
7. [Project Setup](07_SETUP.md) — Android Studio, Gradle, environment variables, and Supabase initialization.
8. [Testing and Validation](08_TESTING.md) — automated tests, manual scenarios, and release gates.
9. [Git and Collaboration Workflow](09_GIT_WORKFLOW.md) — branches, commits, reviews, and integration.
10. [User Guide](10_USER_GUIDE.md) — expected Owner and Captain workflows.
11. [Final Demonstration](11_DEMONSTRATION.md) — presentation sequence, contributions, and likely questions.
12. [Research and Technical References](12_RESEARCH.md) — official references and topics requiring independent learning.
13. [Individual Contribution Records](13_CONTRIBUTIONS.md) — role selection, issue/PR evidence, and shared work.
14. [Validation Log](14_VALIDATION_LOG.md) — build, security, and manual acceptance evidence.
15. [Foundation Verification](15_FOUNDATION_VERIFICATION.md) — exact local Android Studio/Gradle verification results.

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
