# Git and Collaboration Workflow

The workflow is intentionally lightweight for two people. Its purpose is traceability and conflict prevention, not process bureaucracy.

## 1. Branch model

After the initial foundation is imported to `main`, all work uses short-lived branches:

```text
feature/CL-123-short-description
fix/CL-124-short-description
docs/CL-125-short-description
test/CL-126-short-description
```

- `main` always represents reviewable, buildable work.
- One branch addresses one issue or a very small coherent part of an issue.
- Do not commit directly to `main` after the foundation import.
- Rebase policy is not required for this small team; update branches by merging `main` if needed and avoid rewriting shared history.

## 2. Issue-first work

Before coding:

1. Select an unassigned issue and confirm its dependencies are complete.
2. Assign yourself and move it to **In progress**.
3. Check the linked data/API contract and role boundary.
4. If scope changes, update the issue and notify the other member before implementation.

Role A and Role B are responsibility labels, not permission to modify shared contracts unilaterally.

## 3. Commit convention

Use concise Conventional Commits with the issue ID:

```text
feat(trips): create offline draft trip (CL-010)
fix(sync): preserve dirty rows during pull (CL-021)
test(finance): cover negative trip results (CL-016)
docs(setup): explain Supabase publishable key (CL-003)
```

Common types: `feat`, `fix`, `docs`, `test`, `refactor`, `build`, and `chore`. Commits should compile and contain related changes only. Do not commit generated build outputs or secrets.

## 4. Pull requests

- Open a PR when the issue is ready for review; use a draft only for early integration discussion.
- Fill in purpose, issue link, changes, test evidence, screenshots for UI, and known limitations.
- Keep PRs small enough for the other person to understand in one sitting.
- The non-author reviews correctness, scope, error handling, security, and test evidence.
- Use **squash merge** after approval and passing checks to keep `main` readable.
- Close or explicitly update the issue after merge; never mark incomplete acceptance criteria as done.

## 5. Review responsibilities

### Role A reviews

Auth/membership data access, local/remote mapper usage, lifecycle correctness, reports, and whether UI behavior violates domain rules.

### Role B reviews

Room relationships, migration safety, calculations, dirty-record push ordering, sync retry behavior, RLS policies, and whether the UI accurately exposes sync states.

Both review shared DTOs, database migrations, destructive behavior, and demonstration-critical changes.

## 6. Conflict prevention

- Role A primarily owns `data/local`, `data/sync`, `domain`, sync workers, and operational database tests.
- Role B primarily owns `ui`, XML resources, auth/profile flows, report export, and UI tests.
- Shared models, repository interfaces, application wiring, Supabase migrations, and shared string resources require coordination.
- Agree on DTO/model and repository contracts before parallel implementation.
- Use feature-specific XML file prefixes and resource names.
- Run a build before pushing and integrate small changes frequently rather than waiting until Week 4.

## 7. Shared configuration and documentation

- Only example configuration is committed. Actual `local.properties` and `.env` files remain local.
- Dependency upgrades happen in a dedicated issue, not inside unrelated feature PRs.
- Supabase migration names are coordinated before creation; never edit an already-applied migration silently.
- Update architecture, user guide, setup, or testing docs in the same PR as the relevant behavior change.
- Record role decisions and account-deletion/data-policy changes in documentation visible to both members.

## 8. Handling build or integration failures

1. Reproduce from a clean state using the wrapper.
2. Identify whether the failure belongs to configuration, contracts, local data, backend policy, or UI.
3. The owner of that area creates a focused fix linked to an issue.
4. If `main` is broken, fixing it takes priority over new features.
5. Never hide a failing test or weaken an RLS rule merely to make the demo pass.

## 9. Initial repository state

The foundation prepared before team implementation was reviewed and imported as one initial commit after explicit authorization. The branch/PR rules above apply to subsequent feature work.
