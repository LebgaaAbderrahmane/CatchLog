-- Include business owner id in membership RPC responses so the Android membership
-- cache can store the complete Business contract without a second network request.
-- Forward migration; CL-011 consumes this response.

create or replace function public.register_owner(
    p_full_name text,
    p_business_name text,
    p_currency_code text
)
returns jsonb
language plpgsql
security definer
set search_path = ''
as $$
declare
    v_uid uuid := auth.uid();
    v_full_name text := btrim(coalesce(p_full_name, ''));
    v_business_name text := btrim(coalesce(p_business_name, ''));
    v_currency text := btrim(coalesce(p_currency_code, ''));
    v_business public.businesses%rowtype;
    v_profile public.profiles%rowtype;
begin
    if v_uid is null then
        raise exception using errcode = '28000', message = 'authentication_required';
    end if;
    if char_length(v_full_name) not between 1 and 80 then
        raise exception using errcode = '22023', message = 'invalid_full_name';
    end if;
    if char_length(v_business_name) not between 1 and 100 then
        raise exception using errcode = '22023', message = 'invalid_business_name';
    end if;
    if v_currency !~ '^[A-Z]{3}$' then
        raise exception using errcode = '22023', message = 'invalid_currency_code';
    end if;
    if exists (select 1 from public.profiles as p where p.id = v_uid) then
        raise exception using errcode = '23505', message = 'already_registered';
    end if;

    insert into public.businesses (owner_id, name, currency_code)
    values (v_uid, v_business_name, v_currency)
    returning * into v_business;

    insert into public.profiles (id, full_name, business_id, role)
    values (v_uid, v_full_name, v_business.id, 'OWNER')
    returning * into v_profile;

    return jsonb_build_object(
        'profile_id', v_profile.id,
        'business_id', v_business.id,
        'full_name', v_profile.full_name,
        'phone', v_profile.phone,
        'role', v_profile.role,
        'business_name', v_business.name,
        'business_owner_id', v_business.owner_id,
        'currency_code', v_business.currency_code,
        'created_at', v_business.created_at,
        'updated_at', v_business.updated_at
    );
end;
$$;

comment on function public.register_owner(text, text, text) is
    'Creates exactly one business and OWNER membership for auth.uid() transactionally.';

create or replace function public.register_captain(
    p_full_name text,
    p_invite_code text
)
returns jsonb
language plpgsql
security definer
set search_path = ''
as $$
declare
    v_uid uuid := auth.uid();
    v_full_name text := btrim(coalesce(p_full_name, ''));
    v_code text := upper(btrim(coalesce(p_invite_code, '')));
    v_invite public.captain_invites%rowtype;
    v_business public.businesses%rowtype;
    v_profile public.profiles%rowtype;
begin
    if v_uid is null then
        raise exception using errcode = '28000', message = 'authentication_required';
    end if;
    if char_length(v_full_name) not between 1 and 80 then
        raise exception using errcode = '22023', message = 'invalid_full_name';
    end if;
    if v_code = '' or char_length(v_code) > 64 then
        raise exception using errcode = '22023', message = 'invalid_invite';
    end if;
    if exists (select 1 from public.profiles as p where p.id = v_uid) then
        raise exception using errcode = '23505', message = 'already_registered';
    end if;

    select i.*
    into v_invite
    from public.captain_invites as i
    where i.code = v_code
    for update;

    if not found or v_invite.used_at is not null or v_invite.expires_at <= now() then
        -- Same generic error for unknown, used, and expired codes.
        raise exception using errcode = '22023', message = 'invalid_invite';
    end if;

    select b.*
    into v_business
    from public.businesses as b
    where b.id = v_invite.business_id;

    if not found then
        raise exception using errcode = '22023', message = 'invalid_invite';
    end if;

    insert into public.profiles (id, full_name, business_id, role)
    values (v_uid, v_full_name, v_business.id, 'CAPTAIN')
    returning * into v_profile;

    update public.captain_invites
    set used_at = now(),
        used_by = v_uid
    where id = v_invite.id
      and used_at is null;

    if not found then
        raise exception using errcode = '22023', message = 'invalid_invite';
    end if;

    return jsonb_build_object(
        'profile_id', v_profile.id,
        'business_id', v_business.id,
        'full_name', v_profile.full_name,
        'phone', v_profile.phone,
        'role', v_profile.role,
        'business_name', v_business.name,
        'business_owner_id', v_business.owner_id,
        'currency_code', v_business.currency_code,
        'created_at', v_business.created_at,
        'updated_at', v_business.updated_at
    );
end;
$$;

comment on function public.register_captain(text, text) is
    'Consumes a valid unused unexpired invite and creates CAPTAIN membership for auth.uid() atomically.';



revoke all on function public.register_owner(text, text, text) from public, anon;
revoke all on function public.register_captain(text, text) from public, anon;
grant execute on function public.register_owner(text, text, text) to authenticated;
grant execute on function public.register_captain(text, text) to authenticated;
