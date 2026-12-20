\set ON_ERROR_STOP on
BEGIN;
-- A Captain with only submitted history can be deleted: FK clears captain_id,
-- trigger permits only that change, submitted snapshot/rows stay readable.
INSERT INTO auth.users (id, email) VALUES ('00000000-0000-0000-0000-0000000000e1', 'captain-hist@example.test');
INSERT INTO public.profiles (id, full_name, business_id, role)
VALUES ('00000000-0000-0000-0000-0000000000e1', 'Captain History', '10000000-0000-0000-0000-0000000000a1', 'CAPTAIN');
INSERT INTO public.trips (
    id, business_id, trip_reference, vessel_id, captain_id, captain_name_snapshot,
    status, departure_at, submitted_at
) VALUES (
    '40000000-0000-0000-0000-0000000000e1', '10000000-0000-0000-0000-0000000000a1',
    'TR-20261220-0000E1', '30000000-0000-0000-0000-0000000000a1',
    '00000000-0000-0000-0000-0000000000e1', 'Captain History',
    'SUBMITTED', now(), now()
);
INSERT INTO public.catch_entries (business_id, trip_id, species, weight_grams)
VALUES ('10000000-0000-0000-0000-0000000000a1', '40000000-0000-0000-0000-0000000000e1', 'Sardine', 1000);
INSERT INTO public.sales (business_id, trip_id, species, weight_grams, total_amount_minor, sold_at)
VALUES ('10000000-0000-0000-0000-0000000000a1', '40000000-0000-0000-0000-0000000000e1', 'Sardine', 1000, 2000, now());
DELETE FROM auth.users WHERE id = '00000000-0000-0000-0000-0000000000e1';
DO $$
BEGIN
    IF NOT EXISTS (
        SELECT 1 FROM public.trips
        WHERE id = '40000000-0000-0000-0000-0000000000e1'
          AND captain_id IS NULL
          AND captain_name_snapshot = 'Captain History'
          AND status = 'SUBMITTED'
    ) THEN RAISE EXCEPTION 'submitted history preservation failed'; END IF;
    IF EXISTS (SELECT 1 FROM public.profiles WHERE id = '00000000-0000-0000-0000-0000000000e1') THEN
        RAISE EXCEPTION 'deleted captain profile remained'; END IF;
END $$;

-- A Captain with open Draft/Active trips is blocked by lifecycle invariants.
DO $$
BEGIN
    BEGIN
        DELETE FROM auth.users WHERE id = '00000000-0000-0000-0000-0000000000b2';
        RAISE EXCEPTION 'expected open-trip captain deletion rejection';
    EXCEPTION WHEN check_violation OR foreign_key_violation THEN NULL;
    END;
    IF NOT EXISTS (SELECT 1 FROM auth.users WHERE id = '00000000-0000-0000-0000-0000000000b2') THEN
        RAISE EXCEPTION 'open-trip captain was deleted';
    END IF;
END $$;

-- Deleting the Owner business cascades operational data and unassigns Captains.
DELETE FROM auth.users WHERE id = '00000000-0000-0000-0000-0000000000a1';
DO $$
BEGIN
    IF EXISTS (SELECT 1 FROM public.businesses WHERE id = '10000000-0000-0000-0000-0000000000a1') THEN
        RAISE EXCEPTION 'owner business not deleted';
    END IF;
    IF EXISTS (SELECT 1 FROM public.trips WHERE business_id = '10000000-0000-0000-0000-0000000000a1') THEN
        RAISE EXCEPTION 'owner trips not deleted';
    END IF;
    IF NOT EXISTS (
        SELECT 1 FROM public.profiles
        WHERE id = '00000000-0000-0000-0000-0000000000c1'
          AND business_id IS NULL AND role IS NULL
    ) THEN RAISE EXCEPTION 'captain not unassigned after owner deletion'; END IF;
    IF NOT EXISTS (SELECT 1 FROM auth.users WHERE id = '00000000-0000-0000-0000-0000000000c1') THEN
        RAISE EXCEPTION 'captain auth account should be preserved';
    END IF;
END $$;
ROLLBACK;
SELECT 'CL026_ACCOUNT_LIFECYCLE_OK' AS result;
