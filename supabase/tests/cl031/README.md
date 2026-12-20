# CL-031 Hosted Development Regression Harness

`hosted_postgrest_matrix.py` is a **development-only** check against the hosted Supabase project configured in untracked repo-root `local.properties`. It uses the synthetic demo fixtures from `supabase/seeds/seed_dev.py` and the demo credentials documented in `supabase/seeds/README.md`.

Run from the repository root:

```bash
python3 supabase/tests/cl031/hosted_postgrest_matrix.py
```

Expected final marker: `HOSTED_CL031_RLS_MATRIX_OK (18 checks)`.

It checks anonymous denial, two-business read/write isolation, Owner read-only trip mutation, submitted-trip immutability, Captain role-escalation denial, unassigned-user denial, and deletes the disposable unassigned Auth account through the deployed `delete-account` function. It prints only pass/fail markers and never prints tokens or keys. Never run it against production data.
