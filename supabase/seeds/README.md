# Synthetic Development Seed

`seed_dev.py` creates clearly synthetic development fixtures in a linked Supabase project:

- Business A — **Atlantic Fleet** (`DZD`), Owner A and Captain A
- Business B — **Harbor Trawlers** (`MAD`), Owner B and Captain B
- Vessels, Draft/Active/Submitted trips, catches, expenses, and sales

It is **development/demo-only** and must never be run against production customer data.

## Requirements

- Migrations pushed (`npx supabase@latest db push --remote --yes`)
- Environment variables:
  - `SUPABASE_URL`
  - `SUPABASE_SERVICE_ROLE_KEY` (server/admin key only; never commit or place in Android)

## Run

```bash
SUPABASE_URL="https://YOUR_PROJECT_REF.supabase.co" \
SUPABASE_SERVICE_ROLE_KEY="YOUR_SERVICE_ROLE_KEY" \
python3 supabase/seeds/seed_dev.py
```

The script removes/recreates only the fixed synthetic demo accounts and businesses by their demo emails/ids. It prints the synthetic demo login credentials; do not use these credentials against any real deployment.

Reset order matters: the script deletes the fixed demo businesses first so cascades remove their trips/entries before Auth users are deleted. This preserves the CL-026 lifecycle guard that blocks deleting a Captain while assigned DRAFT/ACTIVE trips exist, while keeping fixture reset idempotent even on an already-seeded project. Verified twice consecutively against the hosted development project on 2026-12-20.

## Demo credentials

- Owner A: `owner.a@catchlog.test` / `CatchLogDemo123!`
- Captain A: `captain.a@catchlog.test` / `CatchLogDemo123!`
- Owner B: `owner.b@catchlog.test` / `CatchLogDemo123!`
- Captain B: `captain.b@catchlog.test` / `CatchLogDemo123!`
