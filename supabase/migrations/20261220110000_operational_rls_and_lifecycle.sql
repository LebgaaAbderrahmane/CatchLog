-- CL-026: operational RLS policies, least-privilege grants, and server-side
-- lifecycle/tombstone invariants for vessels, trips, catches, expenses, sales.
-- Forward migration after CL-009/CL-011/CL-012. Canonical rules:
-- docs/16_MVP_CONTRACT.md sections 3-6.

-- ---------------------------------------------------------------------------
-- Stable, nonrecursive membership/trip helpers
-- ---------------------------------------------------------------------------

create or replace function public.vessel_is_active_in_business(
    p_vessel_id uuid,
    p_business_id uuid
)
returns boolean
language sql
stable
security definer
set search_path = ''
as $$
    select exists (
        select 1
        from public.vessels as v
        where v.id = p_vessel_id
          and v.business_id = p_business_id
          and v.deleted_at is null
    )
$$;

comment on function public.vessel_is_active_in_business(uuid, uuid) is
    'True when the vessel exists in the given business and is not tombstoned.';

create or replace function public.trip_is_assigned_to_current_captain(p_trip_id uuid)
returns boolean
language sql
stable
security definer
set search_path = ''
as $$
    select exists (
        select 1
        from public.trips as t
        where t.id = p_trip_id
          and t.business_id = public.current_business_id()
          and t.captain_id = auth.uid()
          and public.current_business_role() = 'CAPTAIN'
    )
$$;

comment on function public.trip_is_assigned_to_current_captain(uuid) is
    'True when auth.uid() is the assigned Captain of the trip in the same business.';

create or replace function public.trip_is_editable_by_current_captain(p_trip_id uuid)
returns boolean
language sql
stable
security definer
set search_path = ''
as $$
    select exists (
        select 1
        from public.trips as t
        where t.id = p_trip_id
          and t.business_id = public.current_business_id()
          and t.captain_id = auth.uid()
          and public.current_business_role() = 'CAPTAIN'
          and t.deleted_at is null
          and t.status in ('DRAFT', 'ACTIVE')
    )
$$;

comment on function public.trip_is_editable_by_current_captain(uuid) is
    'True when the trip is a non-tombstoned Draft/Active trip assigned to auth.uid().';

-- ---------------------------------------------------------------------------
-- Server-managed updated_at: inserts always get server time; identical no-op
-- updates (e.g. idempotent sync retries) keep the previous updated_at so they
-- do not create false remote-version changes for conflict detection.
-- ---------------------------------------------------------------------------

create or replace function public.set_updated_at()
returns trigger
language plpgsql
set search_path = ''
as $$
begin
    if tg_op = 'UPDATE' then
        if (to_jsonb(new) - 'updated_at') is not distinct from (to_jsonb(old) - 'updated_at') then
            new.updated_at := old.updated_at;
            return new;
        end if;
    end if;
    new.updated_at := now();
    return new;
end;
$$;

create trigger set_businesses_updated_at_insert
    before insert on public.businesses
    for each row execute function public.set_updated_at();

create trigger set_profiles_updated_at_insert
    before insert on public.profiles
    for each row execute function public.set_updated_at();

create trigger set_captain_invites_updated_at_insert
    before insert on public.captain_invites
    for each row execute function public.set_updated_at();

create trigger set_vessels_updated_at_insert
    before insert on public.vessels
    for each row execute function public.set_updated_at();

create trigger set_trips_updated_at_insert
    before insert on public.trips
    for each row execute function public.set_updated_at();

create trigger set_catch_entries_updated_at_insert
    before insert on public.catch_entries
    for each row execute function public.set_updated_at();

create trigger set_expenses_updated_at_insert
    before insert on public.expenses
    for each row execute function public.set_updated_at();

create trigger set_sales_updated_at_insert
    before insert on public.sales
    for each row execute function public.set_updated_at();

-- ---------------------------------------------------------------------------
-- Row invariants and lifecycle triggers
-- ---------------------------------------------------------------------------

create or replace function public.enforce_vessel_immutability()
returns trigger
language plpgsql
security definer
set search_path = ''
as $$
begin
    if new.id is distinct from old.id
       or new.business_id is distinct from old.business_id
       or new.created_at is distinct from old.created_at then
        raise exception using errcode = '23514', message = 'immutable_field';
    end if;

    if old.deleted_at is not null then
        -- Tombstoned rows are final; identical retries are allowed as no-ops.
        if new.deleted_at is null
           or (to_jsonb(new) - 'updated_at') is distinct from (to_jsonb(old) - 'updated_at') then
            raise exception using errcode = '23514', message = 'tombstone_immutable';
        end if;
    end if;
    return new;
end;
$$;

create or replace function public.guard_vessel_delete()
returns trigger
language plpgsql
security definer
set search_path = ''
as $$
begin
    if old.deleted_at is null and new.deleted_at is not null then
        if exists (
            select 1
            from public.trips as t
            where t.vessel_id = new.id
              and t.business_id = new.business_id
              and t.deleted_at is null
        ) then
            raise exception using errcode = '23503', message = 'vessel_in_use';
        end if;
    end if;
    return new;
end;
$$;

create or replace function public.enforce_entry_immutability()
returns trigger
language plpgsql
security definer
set search_path = ''
as $$
declare
    v_trip_status text;
    v_trip_deleted_at timestamptz;
begin
    if new.id is distinct from old.id
       or new.business_id is distinct from old.business_id
       or new.trip_id is distinct from old.trip_id
       or new.created_at is distinct from old.created_at then
        raise exception using errcode = '23514', message = 'immutable_field';
    end if;

    if old.deleted_at is not null then
        if new.deleted_at is null
           or (to_jsonb(new) - 'updated_at') is distinct from (to_jsonb(old) - 'updated_at') then
            raise exception using errcode = '23514', message = 'tombstone_immutable';
        end if;
        return new;
    end if;

    select t.status, t.deleted_at
    into v_trip_status, v_trip_deleted_at
    from public.trips as t
    where t.id = old.trip_id;

    -- Submitted or tombstoned parent trips freeze all child content.
    -- Identical updates (e.g. idempotent sync retries) remain no-ops.
    if v_trip_status is null
       or v_trip_status = 'SUBMITTED'
       or v_trip_deleted_at is not null then
        if (to_jsonb(new) - 'updated_at') is distinct from (to_jsonb(old) - 'updated_at') then
            raise exception using errcode = '23514', message = 'submitted_entry_immutable';
        end if;
    end if;
    return new;
end;
$$;

create or replace function public.enforce_trip_invariants()
returns trigger
language plpgsql
security definer
set search_path = ''
as $$
begin
    if new.id is distinct from old.id
       or new.business_id is distinct from old.business_id
       or new.trip_reference is distinct from old.trip_reference
       or new.captain_name_snapshot is distinct from old.captain_name_snapshot
       or new.created_at is distinct from old.created_at then
        raise exception using errcode = '23514', message = 'immutable_field';
    end if;

    if new.captain_id is distinct from old.captain_id then
        -- Captain assignment is immutable; only the auth.users FK action may
        -- clear captain_id on already-submitted history.
        if not (
            old.status = 'SUBMITTED'
            and old.captain_id is not null
            and new.captain_id is null
        ) then
            raise exception using errcode = '23514', message = 'captain_immutable';
        end if;
    end if;

    -- Tombstoned trip: only identical no-op updates are tolerated.
    if old.deleted_at is not null then
        if new.deleted_at is null
           or (to_jsonb(new) - 'updated_at') is distinct from (to_jsonb(old) - 'updated_at') then
            raise exception using errcode = '23514', message = 'tombstone_immutable';
        end if;
        return new;
    end if;

    -- Submitted trip: immutable, except FK ON DELETE SET NULL clearing captain_id.
    if old.status = 'SUBMITTED' then
        if new.captain_id is distinct from old.captain_id then
            if (to_jsonb(new) - 'updated_at' - 'captain_id')
               is distinct from (to_jsonb(old) - 'updated_at' - 'captain_id') then
                raise exception using errcode = '23514', message = 'submitted_trip_immutable';
            end if;
        elsif (to_jsonb(new) - 'updated_at') is distinct from (to_jsonb(old) - 'updated_at') then
            raise exception using errcode = '23514', message = 'submitted_trip_immutable';
        end if;
        return new;
    end if;

    -- Status may only move forward: DRAFT -> ACTIVE -> SUBMITTED.
    if old.status = 'DRAFT' then
        if new.status = 'SUBMITTED' then
            raise exception using errcode = '23514', message = 'invalid_trip_transition';
        end if;
    elsif old.status = 'ACTIVE' then
        if new.status = 'DRAFT' then
            raise exception using errcode = '23514', message = 'invalid_trip_transition';
        end if;
        if new.status = 'SUBMITTED' then
            if not exists (
                select 1
                from public.catch_entries as c
                where c.trip_id = new.id
                  and c.deleted_at is null
            ) or not exists (
                select 1
                from public.sales as s
                where s.trip_id = new.id
                  and s.deleted_at is null
            ) then
                raise exception using errcode = '23514', message = 'submission_requires_entries';
            end if;
            new.submitted_at := now();
        end if;
    end if;

    -- Draft/Active trips must reference an active vessel in the same business.
    if new.status in ('DRAFT', 'ACTIVE') then
        if not public.vessel_is_active_in_business(new.vessel_id, new.business_id) then
            raise exception using errcode = '23514', message = 'invalid_vessel';
        end if;
    end if;

    -- Tombstoning a Draft trip tombstones all nondeleted children atomically.
    if old.deleted_at is null and new.deleted_at is not null then
        update public.catch_entries
        set deleted_at = new.deleted_at
        where trip_id = new.id
          and deleted_at is null;

        update public.expenses
        set deleted_at = new.deleted_at
        where trip_id = new.id
          and deleted_at is null;

        update public.sales
        set deleted_at = new.deleted_at
        where trip_id = new.id
          and deleted_at is null;
    end if;

    return new;
end;
$$;

create trigger vessels_enforce_immutability
    before update on public.vessels
    for each row execute function public.enforce_vessel_immutability();

create trigger vessels_guard_delete
    before update on public.vessels
    for each row execute function public.guard_vessel_delete();

create trigger trips_enforce_invariants
    before update on public.trips
    for each row execute function public.enforce_trip_invariants();

create trigger catch_entries_enforce_immutability
    before update on public.catch_entries
    for each row execute function public.enforce_entry_immutability();

create trigger expenses_enforce_immutability
    before update on public.expenses
    for each row execute function public.enforce_entry_immutability();

create trigger sales_enforce_immutability
    before update on public.sales
    for each row execute function public.enforce_entry_immutability();

-- ---------------------------------------------------------------------------
-- Least-privilege table grants (no hard DELETE for synchronized history)
-- ---------------------------------------------------------------------------

grant select, insert, update on table public.vessels to authenticated;
grant select, insert, update on table public.trips to authenticated;
grant select, insert, update on table public.catch_entries to authenticated;
grant select, insert, update on table public.expenses to authenticated;
grant select, insert, update on table public.sales to authenticated;

-- ---------------------------------------------------------------------------
-- Operational RLS policies
-- ---------------------------------------------------------------------------

-- Vessels: both roles read own-business rows (including tombstones for sync);
-- only the Owner creates/updates (tombstones), guarded by vessel_in_use.
create policy vessels_select_member
    on public.vessels
    for select
    to authenticated
    using (
        business_id = public.current_business_id()
        and public.current_business_role() in ('OWNER', 'CAPTAIN')
    );

create policy vessels_insert_owner
    on public.vessels
    for insert
    to authenticated
    with check (
        public.current_business_role() = 'OWNER'
        and business_id = public.current_business_id()
    );

create policy vessels_update_owner
    on public.vessels
    for update
    to authenticated
    using (
        public.current_business_role() = 'OWNER'
        and business_id = public.current_business_id()
    )
    with check (
        public.current_business_role() = 'OWNER'
        and business_id = public.current_business_id()
    );

-- Trips: Owner reads all business trips; Captain reads only assigned trips.
-- Captain inserts Draft trips assigned to self; triggers enforce lifecycle,
-- immutable fields, submitted freeze, Draft-only tombstones and child cascade.
create policy trips_select_scoped
    on public.trips
    for select
    to authenticated
    using (
        business_id = public.current_business_id()
        and (
            public.current_business_role() = 'OWNER'
            or (
                public.current_business_role() = 'CAPTAIN'
                and captain_id = auth.uid()
            )
        )
    );

create policy trips_insert_assigned_captain
    on public.trips
    for insert
    to authenticated
    with check (
        public.current_business_role() = 'CAPTAIN'
        and business_id = public.current_business_id()
        and captain_id = auth.uid()
        and status = 'DRAFT'
        and submitted_at is null
        and public.vessel_is_active_in_business(vessel_id, business_id)
    );

create policy trips_update_assigned_captain
    on public.trips
    for update
    to authenticated
    using (
        public.current_business_role() = 'CAPTAIN'
        and business_id = public.current_business_id()
        and captain_id = auth.uid()
    )
    with check (
        public.current_business_role() = 'CAPTAIN'
        and business_id = public.current_business_id()
        and captain_id = auth.uid()
    );

-- Catch entries
create policy catch_entries_select_scoped
    on public.catch_entries
    for select
    to authenticated
    using (
        business_id = public.current_business_id()
        and (
            public.current_business_role() = 'OWNER'
            or (
                public.current_business_role() = 'CAPTAIN'
                and public.trip_is_assigned_to_current_captain(trip_id)
            )
        )
    );

create policy catch_entries_insert_editable_trip
    on public.catch_entries
    for insert
    to authenticated
    with check (
        public.current_business_role() = 'CAPTAIN'
        and business_id = public.current_business_id()
        and public.trip_is_editable_by_current_captain(trip_id)
    );

create policy catch_entries_update_assigned_trip
    on public.catch_entries
    for update
    to authenticated
    using (
        public.current_business_role() = 'CAPTAIN'
        and business_id = public.current_business_id()
        and public.trip_is_assigned_to_current_captain(trip_id)
    )
    with check (
        public.current_business_role() = 'CAPTAIN'
        and business_id = public.current_business_id()
        and public.trip_is_assigned_to_current_captain(trip_id)
    );

-- Expenses
create policy expenses_select_scoped
    on public.expenses
    for select
    to authenticated
    using (
        business_id = public.current_business_id()
        and (
            public.current_business_role() = 'OWNER'
            or (
                public.current_business_role() = 'CAPTAIN'
                and public.trip_is_assigned_to_current_captain(trip_id)
            )
        )
    );

create policy expenses_insert_editable_trip
    on public.expenses
    for insert
    to authenticated
    with check (
        public.current_business_role() = 'CAPTAIN'
        and business_id = public.current_business_id()
        and public.trip_is_editable_by_current_captain(trip_id)
    );

create policy expenses_update_assigned_trip
    on public.expenses
    for update
    to authenticated
    using (
        public.current_business_role() = 'CAPTAIN'
        and business_id = public.current_business_id()
        and public.trip_is_assigned_to_current_captain(trip_id)
    )
    with check (
        public.current_business_role() = 'CAPTAIN'
        and business_id = public.current_business_id()
        and public.trip_is_assigned_to_current_captain(trip_id)
    );

-- Sales
create policy sales_select_scoped
    on public.sales
    for select
    to authenticated
    using (
        business_id = public.current_business_id()
        and (
            public.current_business_role() = 'OWNER'
            or (
                public.current_business_role() = 'CAPTAIN'
                and public.trip_is_assigned_to_current_captain(trip_id)
            )
        )
    );

create policy sales_insert_editable_trip
    on public.sales
    for insert
    to authenticated
    with check (
        public.current_business_role() = 'CAPTAIN'
        and business_id = public.current_business_id()
        and public.trip_is_editable_by_current_captain(trip_id)
    );

create policy sales_update_assigned_trip
    on public.sales
    for update
    to authenticated
    using (
        public.current_business_role() = 'CAPTAIN'
        and business_id = public.current_business_id()
        and public.trip_is_assigned_to_current_captain(trip_id)
    )
    with check (
        public.current_business_role() = 'CAPTAIN'
        and business_id = public.current_business_id()
        and public.trip_is_assigned_to_current_captain(trip_id)
    );

-- ---------------------------------------------------------------------------
-- Function privileges
-- ---------------------------------------------------------------------------

revoke all on function public.vessel_is_active_in_business(uuid, uuid) from public, anon;
revoke all on function public.trip_is_assigned_to_current_captain(uuid) from public, anon;
revoke all on function public.trip_is_editable_by_current_captain(uuid) from public, anon;
grant execute on function public.vessel_is_active_in_business(uuid, uuid) to authenticated;
grant execute on function public.trip_is_assigned_to_current_captain(uuid) to authenticated;
grant execute on function public.trip_is_editable_by_current_captain(uuid) to authenticated;

revoke all on function public.set_updated_at() from public, anon, authenticated;
revoke all on function public.enforce_vessel_immutability() from public, anon, authenticated;
revoke all on function public.guard_vessel_delete() from public, anon, authenticated;
revoke all on function public.enforce_entry_immutability() from public, anon, authenticated;
revoke all on function public.enforce_trip_invariants() from public, anon, authenticated;
