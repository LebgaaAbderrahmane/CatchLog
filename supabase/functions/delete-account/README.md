# delete-account Edge Function

Verifies the caller's Supabase JWT server-side, blocks Captain deletion while DRAFT/ACTIVE trips are assigned, then deletes the Auth user with the service-only Admin client. FK cascades/triggers handle Owner business deletion/Captain unassignment and submitted-history preservation.

Deploy from a shell logged into Supabase CLI (never commit tokens/keys):

```bash
npx supabase@latest functions deploy delete-account --project-ref YOUR_PROJECT_REF
```

Runtime env: `SUPABASE_URL`, `SUPABASE_SERVICE_ROLE_KEY` (provided by Supabase Functions secrets); optional `ALLOWED_ORIGIN` for browser CORS only. Native Android calls require no CORS.
