create role anon nologin;
create role authenticated nologin;
create role authenticator noinherit login password 'authpass';
grant anon, authenticated to authenticator;
create schema auth;
create table auth.users (id uuid primary key, email text);
create or replace function auth.uid() returns uuid
language sql stable
as $$
    select nullif(coalesce(
        nullif(current_setting('request.jwt.claim.sub', true), ''),
        nullif(current_setting('request.jwt.claims', true), '')::jsonb ->> 'sub'
    ), '')::uuid;
$$;
grant usage on schema auth to anon, authenticated;
grant execute on function auth.uid() to anon, authenticated;
grant usage on schema public to anon, authenticated;
