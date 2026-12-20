-- CatchLog initial cloud schema (CL-009).
-- Mirrors docs/16_MVP_CONTRACT.md: UUID ids, UTC timestamptz, integer minor-unit money,
-- integer grams, server-managed updated_at, tombstones on operational tables, and RLS enabled.
-- Forward-only once shared.

-- ---------------------------------------------------------------------------
-- Tables (dependency order)
-- ---------------------------------------------------------------------------

create table public.businesses (
    id uuid primary key default gen_random_uuid(),
    owner_id uuid not null unique references auth.users (id) on delete cascade,
    name text not null,
    currency_code text not null,
    created_at timestamptz not null default now(),
    updated_at timestamptz not null default now(),
    constraint businesses_name_length check (
        char_length(btrim(name)) between 1 and 100
    ),
    constraint businesses_currency_format check (
        currency_code ~ '^[A-Z]{3}$'
    )
);

create table public.profiles (
    id uuid primary key references auth.users (id) on delete cascade,
    full_name text not null,
    phone text,
    business_id uuid references public.businesses (id) on delete set null,
    role text,
    created_at timestamptz not null default now(),
    updated_at timestamptz not null default now(),
    constraint profiles_full_name_length check (
        char_length(btrim(full_name)) between 1 and 80
    ),
    constraint profiles_phone_format check (
        phone is null or (char_length(phone) <= 32 and char_length(btrim(phone)) >= 1)
    ),
    constraint profiles_role_value check (
        role is null or role in ('OWNER', 'CAPTAIN')
    ),
    constraint profiles_membership_pair check (
        (business_id is null and role is null)
        or (business_id is not null and role is not null)
    )
);

create table public.captain_invites (
    id uuid primary key default gen_random_uuid(),
    business_id uuid not null references public.businesses (id) on delete cascade,
    code text not null unique,
    expires_at timestamptz not null,
    used_at timestamptz,
    used_by uuid references auth.users (id) on delete set null,
    created_at timestamptz not null default now(),
    updated_at timestamptz not null default now(),
    constraint captain_invites_code_format check (
        code ~ '^[A-Z0-9-]{12,64}$'
    ),
    constraint captain_invites_expiry_after_creation check (
        expires_at > created_at
    ),
    constraint captain_invites_used_pair check (
        used_by is null or used_at is not null
    )
);

create table public.vessels (
    id uuid primary key default gen_random_uuid(),
    business_id uuid not null references public.businesses (id) on delete cascade,
    name text not null,
    registration_number text,
    notes text,
    created_at timestamptz not null default now(),
    updated_at timestamptz not null default now(),
    deleted_at timestamptz,
    constraint vessels_name_length check (
        char_length(btrim(name)) between 1 and 80
    ),
    constraint vessels_registration_format check (
        registration_number is null
        or (char_length(registration_number) <= 40 and char_length(btrim(registration_number)) >= 1)
    ),
    constraint vessels_notes_format check (
        notes is null or (char_length(notes) <= 500 and char_length(btrim(notes)) >= 1)
    )
);

create table public.trips (
    id uuid primary key default gen_random_uuid(),
    business_id uuid not null references public.businesses (id) on delete cascade,
    trip_reference text not null unique,
    vessel_id uuid not null references public.vessels (id) on delete cascade,
    captain_id uuid references auth.users (id) on delete set null,
    captain_name_snapshot text not null,
    status text not null,
    departure_at timestamptz not null,
    return_at timestamptz,
    general_area text,
    notes text,
    submitted_at timestamptz,
    created_at timestamptz not null default now(),
    updated_at timestamptz not null default now(),
    deleted_at timestamptz,
    constraint trips_id_business_unique unique (id, business_id),
    constraint trips_reference_format check (
        trip_reference ~ '^TR-[0-9]{8}-[0-9A-F]{6}$'
    ),
    constraint trips_captain_name_length check (
        char_length(btrim(captain_name_snapshot)) between 1 and 80
    ),
    constraint trips_status_value check (
        status in ('DRAFT', 'ACTIVE', 'SUBMITTED')
    ),
    constraint trips_departure_positive check (
        departure_at > timestamptz '1970-01-01 00:00:00+00'
    ),
    constraint trips_return_after_departure check (
        return_at is null or return_at >= departure_at
    ),
    constraint trips_general_area_length check (
        general_area is null
        or (char_length(general_area) <= 120 and char_length(btrim(general_area)) >= 1)
    ),
    constraint trips_notes_length check (
        notes is null or (char_length(notes) <= 1000 and char_length(btrim(notes)) >= 1)
    ),
    constraint trips_captain_required_when_open check (
        status = 'SUBMITTED' or captain_id is not null
    ),
    constraint trips_submitted_at_state check (
        (status = 'SUBMITTED') = (submitted_at is not null)
    ),
    constraint trips_deleted_only_draft check (
        deleted_at is null or status = 'DRAFT'
    )
);

create table public.catch_entries (
    id uuid primary key default gen_random_uuid(),
    business_id uuid not null references public.businesses (id) on delete cascade,
    trip_id uuid not null,
    species text not null,
    weight_grams bigint not null,
    quality_grade text,
    notes text,
    created_at timestamptz not null default now(),
    updated_at timestamptz not null default now(),
    deleted_at timestamptz,
    constraint catch_entries_trip_business_fk
        foreign key (trip_id, business_id)
        references public.trips (id, business_id)
        on delete cascade,
    constraint catch_entries_species_length check (
        char_length(btrim(species)) between 1 and 80
    ),
    constraint catch_entries_weight_positive check (
        weight_grams > 0
    ),
    constraint catch_entries_quality_grade_length check (
        quality_grade is null
        or (char_length(quality_grade) <= 32 and char_length(btrim(quality_grade)) >= 1)
    ),
    constraint catch_entries_notes_length check (
        notes is null or (char_length(notes) <= 500 and char_length(btrim(notes)) >= 1)
    )
);

create table public.expenses (
    id uuid primary key default gen_random_uuid(),
    business_id uuid not null references public.businesses (id) on delete cascade,
    trip_id uuid not null,
    category text not null,
    amount_minor bigint not null,
    note text,
    incurred_at timestamptz not null,
    created_at timestamptz not null default now(),
    updated_at timestamptz not null default now(),
    deleted_at timestamptz,
    constraint expenses_trip_business_fk
        foreign key (trip_id, business_id)
        references public.trips (id, business_id)
        on delete cascade,
    constraint expenses_category_value check (
        category in ('FUEL', 'BAIT', 'ICE', 'OTHER')
    ),
    constraint expenses_amount_positive check (
        amount_minor > 0
    ),
    constraint expenses_note_length check (
        note is null or (char_length(note) <= 300 and char_length(btrim(note)) >= 1)
    ),
    constraint expenses_incurred_positive check (
        incurred_at > timestamptz '1970-01-01 00:00:00+00'
    )
);

create table public.sales (
    id uuid primary key default gen_random_uuid(),
    business_id uuid not null references public.businesses (id) on delete cascade,
    trip_id uuid not null,
    species text not null,
    weight_grams bigint not null,
    buyer_name text,
    total_amount_minor bigint not null,
    sold_at timestamptz not null,
    created_at timestamptz not null default now(),
    updated_at timestamptz not null default now(),
    deleted_at timestamptz,
    constraint sales_trip_business_fk
        foreign key (trip_id, business_id)
        references public.trips (id, business_id)
        on delete cascade,
    constraint sales_species_length check (
        char_length(btrim(species)) between 1 and 80
    ),
    constraint sales_weight_positive check (
        weight_grams > 0
    ),
    constraint sales_buyer_name_length check (
        buyer_name is null
        or (char_length(buyer_name) <= 80 and char_length(btrim(buyer_name)) >= 1)
    ),
    constraint sales_total_positive check (
        total_amount_minor > 0
    ),
    constraint sales_sold_positive check (
        sold_at > timestamptz '1970-01-01 00:00:00+00'
    )
);

-- ---------------------------------------------------------------------------
-- Shared helpers
-- ---------------------------------------------------------------------------

create or replace function public.set_updated_at()
returns trigger
language plpgsql
set search_path = ''
as $$
begin
    new.updated_at = now();
    return new;
end;
$$;

comment on function public.set_updated_at() is
    'Server-managed remote updated_at trigger used for conflict checks during sync.';

create or replace function public.current_business_id()
returns uuid
language sql
stable
security definer
set search_path = ''
as $$
    select p.business_id
    from public.profiles as p
    where p.id = auth.uid()
$$;

comment on function public.current_business_id() is
    'Returns the authenticated caller business id from their cached membership; never accepts caller input.';

create or replace function public.current_business_role()
returns text
language sql
stable
security definer
set search_path = ''
as $$
    select p.role
    from public.profiles as p
    where p.id = auth.uid()
$$;

comment on function public.current_business_role() is
    'Returns OWNER or CAPTAIN for the authenticated caller from their membership row.';

create or replace function public.unassign_profiles_on_business_delete()
returns trigger
language plpgsql
security definer
set search_path = ''
as $$
begin
    update public.profiles
    set business_id = null,
        role = null
    where business_id = old.id;
    return old;
end;
$$;

create or replace function public.enforce_business_immutable_fields()
returns trigger
language plpgsql
set search_path = ''
as $$
begin
    if new.id is distinct from old.id then
        raise exception using errcode = '23514', message = 'business_id_immutable';
    end if;
    if new.owner_id is distinct from old.owner_id then
        raise exception using errcode = '23514', message = 'business_owner_immutable';
    end if;
    if new.currency_code is distinct from old.currency_code then
        raise exception using errcode = '23514', message = 'business_currency_immutable';
    end if;
    return new;
end;
$$;

-- ---------------------------------------------------------------------------
-- Indices
-- ---------------------------------------------------------------------------

create index profiles_business_id_idx
    on public.profiles (business_id);

create index captain_invites_business_expiry_idx
    on public.captain_invites (business_id, expires_at);

create unique index vessels_business_active_name_uidx
    on public.vessels (business_id, lower(name))
    where deleted_at is null;

create index vessels_business_deleted_idx
    on public.vessels (business_id, deleted_at);

create index trips_business_idx
    on public.trips (business_id);

create index trips_vessel_id_idx
    on public.trips (vessel_id);

create index trips_captain_id_idx
    on public.trips (captain_id);

create index trips_business_status_departure_idx
    on public.trips (business_id, status, departure_at);

create index trips_business_captain_deleted_idx
    on public.trips (business_id, captain_id, deleted_at);

create index catch_entries_business_idx
    on public.catch_entries (business_id);

create index catch_entries_trip_deleted_idx
    on public.catch_entries (trip_id, deleted_at);

create index expenses_business_idx
    on public.expenses (business_id);

create index expenses_trip_deleted_idx
    on public.expenses (trip_id, deleted_at);

create index sales_business_idx
    on public.sales (business_id);

create index sales_trip_deleted_idx
    on public.sales (trip_id, deleted_at);

-- ---------------------------------------------------------------------------
-- Server-managed timestamps and lifecycle triggers
-- ---------------------------------------------------------------------------

create trigger set_businesses_updated_at
    before update on public.businesses
    for each row execute function public.set_updated_at();

create trigger enforce_businesses_immutable_fields
    before update on public.businesses
    for each row execute function public.enforce_business_immutable_fields();

create trigger unassign_profiles_before_business_delete
    before delete on public.businesses
    for each row execute function public.unassign_profiles_on_business_delete();

create trigger set_profiles_updated_at
    before update on public.profiles
    for each row execute function public.set_updated_at();

create trigger set_captain_invites_updated_at
    before update on public.captain_invites
    for each row execute function public.set_updated_at();

create trigger set_vessels_updated_at
    before update on public.vessels
    for each row execute function public.set_updated_at();

create trigger set_trips_updated_at
    before update on public.trips
    for each row execute function public.set_updated_at();

create trigger set_catch_entries_updated_at
    before update on public.catch_entries
    for each row execute function public.set_updated_at();

create trigger set_expenses_updated_at
    before update on public.expenses
    for each row execute function public.set_updated_at();

create trigger set_sales_updated_at
    before update on public.sales
    for each row execute function public.set_updated_at();

-- ---------------------------------------------------------------------------
-- RLS baseline: enabled everywhere, deny-by-default grants/policies
-- ---------------------------------------------------------------------------

alter table public.businesses enable row level security;
alter table public.profiles enable row level security;
alter table public.captain_invites enable row level security;
alter table public.vessels enable row level security;
alter table public.trips enable row level security;
alter table public.catch_entries enable row level security;
alter table public.expenses enable row level security;
alter table public.sales enable row level security;

-- Supabase grants broad API privileges by default; remove them and grant only the
-- narrow identity reads needed before CL-026 adds operational sync policies.
revoke all on table public.businesses from public, anon, authenticated;
revoke all on table public.profiles from public, anon, authenticated;
revoke all on table public.captain_invites from public, anon, authenticated;
revoke all on table public.vessels from public, anon, authenticated;
revoke all on table public.trips from public, anon, authenticated;
revoke all on table public.catch_entries from public, anon, authenticated;
revoke all on table public.expenses from public, anon, authenticated;
revoke all on table public.sales from public, anon, authenticated;

grant select on table public.profiles to authenticated;
grant update (full_name, phone) on table public.profiles to authenticated;

grant select on table public.businesses to authenticated;
grant select on table public.captain_invites to authenticated;

revoke all on function public.set_updated_at() from public, anon, authenticated;
revoke all on function public.unassign_profiles_on_business_delete() from public, anon, authenticated;
revoke all on function public.enforce_business_immutable_fields() from public, anon, authenticated;
revoke all on function public.current_business_id() from public, anon;
revoke all on function public.current_business_role() from public, anon;
grant execute on function public.current_business_id() to authenticated;
grant execute on function public.current_business_role() to authenticated;

-- Own-profile read/update baseline (role and membership remain server-controlled).
create policy profiles_select_own
    on public.profiles
    for select
    to authenticated
    using (id = auth.uid());

create policy profiles_update_own
    on public.profiles
    for update
    to authenticated
    using (id = auth.uid())
    with check (id = auth.uid());

-- Assigned-business read baseline. Operational policies are completed in CL-026.
create policy businesses_select_member
    on public.businesses
    for select
    to authenticated
    using (id = public.current_business_id());

-- Only the Owner of the business may retrieve an invite code; no public enumeration.
create policy captain_invites_select_owner
    on public.captain_invites
    for select
    to authenticated
    using (
        business_id = public.current_business_id()
        and public.current_business_role() = 'OWNER'
    );
