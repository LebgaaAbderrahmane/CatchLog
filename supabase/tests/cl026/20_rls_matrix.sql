\set ON_ERROR_STOP on
-- ===========================================================================
-- Actor: Owner A
-- ===========================================================================
BEGIN;
SET ROLE authenticated;
SELECT set_config('request.jwt.claim.sub', '00000000-0000-0000-0000-0000000000a1', false);
DO $$
DECLARE
    v_count integer;
    v_msg text;
BEGIN
    IF (SELECT count(*) FROM public.vessels) <> 4 THEN RAISE EXCEPTION 'Owner A vessels count'; END IF;
    IF EXISTS (SELECT 1 FROM public.vessels WHERE id = '30000000-0000-0000-0000-0000000000b1') THEN RAISE EXCEPTION 'Owner A saw Business B vessel'; END IF;
    IF (SELECT count(*) FROM public.trips) <> 5 THEN RAISE EXCEPTION 'Owner A trips count'; END IF;
    IF (SELECT count(*) FROM public.catch_entries) <> 5 THEN RAISE EXCEPTION 'Owner A catches count'; END IF;
    IF (SELECT count(*) FROM public.expenses) <> 1 THEN RAISE EXCEPTION 'Owner A expenses count'; END IF;
    IF (SELECT count(*) FROM public.sales) <> 2 THEN RAISE EXCEPTION 'Owner A sales count'; END IF;
    IF (SELECT count(*) FROM public.businesses) <> 1 THEN RAISE EXCEPTION 'Owner A businesses count'; END IF;
    IF (SELECT count(*) FROM public.profiles) <> 1 THEN RAISE EXCEPTION 'Owner A profiles count'; END IF;
    IF (SELECT count(*) FROM public.captain_invites) <> 1 THEN RAISE EXCEPTION 'Owner A invites count'; END IF;

    -- Own profile full_name/phone update succeeds; role/business writes are denied by grants/trigger.
    UPDATE public.profiles SET full_name = 'Owner A Edited' WHERE id = auth.uid();
    GET DIAGNOSTICS v_count = ROW_COUNT;
    IF v_count <> 1 THEN RAISE EXCEPTION 'Owner A own profile update failed'; END IF;
    BEGIN
        UPDATE public.profiles SET role = 'CAPTAIN' WHERE id = auth.uid();
        RAISE EXCEPTION 'expected profile role denial';
    EXCEPTION WHEN insufficient_privilege THEN NULL;
    END;
    BEGIN
        UPDATE public.profiles SET business_id = NULL WHERE id = auth.uid();
        RAISE EXCEPTION 'expected profile business_id denial';
    EXCEPTION WHEN insufficient_privilege THEN NULL;
    END;

    BEGIN
        INSERT INTO public.captain_invites (business_id, code, expires_at)
        VALUES ('10000000-0000-0000-0000-0000000000a1', 'CL-DIRECTDIRECTDIRECT12', now() + interval '1 day');
        RAISE EXCEPTION 'expected invite insert denial';
    EXCEPTION WHEN insufficient_privilege THEN NULL;
    END;
    BEGIN
        UPDATE public.captain_invites SET used_at = now();
        RAISE EXCEPTION 'expected invite update denial';
    EXCEPTION WHEN insufficient_privilege THEN NULL;
    END;
    BEGIN
        UPDATE public.businesses SET name = 'Hacked' WHERE id = '10000000-0000-0000-0000-0000000000a1';
        RAISE EXCEPTION 'expected business update denial';
    EXCEPTION WHEN insufficient_privilege THEN NULL;
    END;

    -- Owner manages own-business vessels.
    INSERT INTO public.vessels (id, business_id, name)
    VALUES ('30000000-0000-0000-0000-0000000000a6', '10000000-0000-0000-0000-0000000000a1', 'Owner New Vessel');
    GET DIAGNOSTICS v_count = ROW_COUNT;
    IF v_count <> 1 THEN RAISE EXCEPTION 'Owner A vessel insert failed'; END IF;
    UPDATE public.vessels SET name = 'Vessel A2 Renamed'
    WHERE id = '30000000-0000-0000-0000-0000000000a2';
    GET DIAGNOSTICS v_count = ROW_COUNT;
    IF v_count <> 1 THEN RAISE EXCEPTION 'Owner A vessel update failed'; END IF;

    BEGIN
        INSERT INTO public.vessels (business_id, name)
        VALUES ('10000000-0000-0000-0000-0000000000b1', 'Cross Business');
        RAISE EXCEPTION 'expected cross-business vessel insert denial';
    EXCEPTION WHEN insufficient_privilege THEN NULL;
    END;

    -- Vessel deletion guard: referenced by active trips -> vessel_in_use.
    BEGIN
        UPDATE public.vessels SET deleted_at = now()
        WHERE id = '30000000-0000-0000-0000-0000000000a1';
        RAISE EXCEPTION 'expected vessel_in_use';
    EXCEPTION WHEN foreign_key_violation THEN
        GET STACKED DIAGNOSTICS v_msg = MESSAGE_TEXT;
        IF v_msg <> 'vessel_in_use' THEN RAISE EXCEPTION 'wrong vessel guard message: %', v_msg; END IF;
    END;

    -- Unreferenced vessel can be tombstoned; tombstone is immutable/final.
    UPDATE public.vessels SET deleted_at = now()
    WHERE id = '30000000-0000-0000-0000-0000000000a3';
    GET DIAGNOSTICS v_count = ROW_COUNT;
    IF v_count <> 1 THEN RAISE EXCEPTION 'Owner A unreferenced vessel delete failed'; END IF;
    BEGIN
        UPDATE public.vessels SET notes = 'mutate' WHERE id = '30000000-0000-0000-0000-0000000000a3';
        RAISE EXCEPTION 'expected tombstone mutation denial';
    EXCEPTION WHEN check_violation THEN
        GET STACKED DIAGNOSTICS v_msg = MESSAGE_TEXT;
        IF v_msg <> 'tombstone_immutable' THEN RAISE EXCEPTION 'wrong tombstone message: %', v_msg; END IF;
    END;
    BEGIN
        UPDATE public.vessels SET deleted_at = NULL WHERE id = '30000000-0000-0000-0000-0000000000a3';
        RAISE EXCEPTION 'expected tombstone resurrection denial';
    EXCEPTION WHEN check_violation THEN
        GET STACKED DIAGNOSTICS v_msg = MESSAGE_TEXT;
        IF v_msg <> 'tombstone_immutable' THEN RAISE EXCEPTION 'wrong tombstone message: %', v_msg; END IF;
    END;

    -- No hard DELETE grant for synchronized history.
    BEGIN
        DELETE FROM public.vessels WHERE id = '30000000-0000-0000-0000-0000000000a3';
        RAISE EXCEPTION 'expected vessel delete denial';
    EXCEPTION WHEN insufficient_privilege THEN NULL;
    END;
    BEGIN
        DELETE FROM public.trips WHERE id = '40000000-0000-0000-0000-0000000000a1';
        RAISE EXCEPTION 'expected trip delete denial';
    EXCEPTION WHEN insufficient_privilege THEN NULL;
    END;

    -- Owner is read-only for trips and children.
    BEGIN
        INSERT INTO public.trips (
            business_id, trip_reference, vessel_id, captain_id,
            captain_name_snapshot, status, departure_at
        ) VALUES (
            '10000000-0000-0000-0000-0000000000a1', 'TR-20261220-0000F1',
            '30000000-0000-0000-0000-0000000000a2', '00000000-0000-0000-0000-0000000000c1',
            'Captain A1', 'DRAFT', now()
        );
        RAISE EXCEPTION 'expected Owner trip insert denial';
    EXCEPTION WHEN insufficient_privilege THEN NULL;
    END;
    UPDATE public.trips SET notes = 'owner edit' WHERE id = '40000000-0000-0000-0000-0000000000a1';
    GET DIAGNOSTICS v_count = ROW_COUNT;
    IF v_count <> 0 THEN RAISE EXCEPTION 'Owner mutated trip'; END IF;

    BEGIN
        INSERT INTO public.catch_entries (business_id, trip_id, species, weight_grams)
        VALUES ('10000000-0000-0000-0000-0000000000a1', '40000000-0000-0000-0000-0000000000a1', 'Hack', 10);
        RAISE EXCEPTION 'expected Owner catch insert denial';
    EXCEPTION WHEN insufficient_privilege THEN NULL;
    END;
    UPDATE public.expenses SET note = 'owner edit' WHERE id = '60000000-0000-0000-0000-0000000000a1';
    GET DIAGNOSTICS v_count = ROW_COUNT;
    IF v_count <> 0 THEN RAISE EXCEPTION 'Owner mutated expense'; END IF;
    UPDATE public.sales SET buyer_name = 'owner edit' WHERE id = '70000000-0000-0000-0000-0000000000a1';
    GET DIAGNOSTICS v_count = ROW_COUNT;
    IF v_count <> 0 THEN RAISE EXCEPTION 'Owner mutated sale'; END IF;
    BEGIN
        DELETE FROM public.catch_entries WHERE id = '50000000-0000-0000-0000-0000000000a1';
        RAISE EXCEPTION 'expected Owner catch delete denial';
    EXCEPTION WHEN insufficient_privilege THEN NULL;
    END;
END $$;
ROLLBACK;
RESET ROLE;

-- ===========================================================================
-- Actor: Captain A1 (assigned Captain)
-- ===========================================================================
BEGIN;
SET ROLE authenticated;
SELECT set_config('request.jwt.claim.sub', '00000000-0000-0000-0000-0000000000c1', false);
DO $$
DECLARE
    v_count integer;
    v_msg text;
    v_now timestamptz := now();
    v_updated_before timestamptz;
BEGIN
    IF (SELECT count(*) FROM public.vessels) <> 4 THEN RAISE EXCEPTION 'Captain A1 vessels count'; END IF;
    IF EXISTS (SELECT 1 FROM public.vessels WHERE id = '30000000-0000-0000-0000-0000000000b1') THEN RAISE EXCEPTION 'Captain A1 saw Business B vessel'; END IF;
    IF (SELECT count(*) FROM public.trips) <> 4 THEN RAISE EXCEPTION 'Captain A1 trips count'; END IF;
    IF EXISTS (SELECT 1 FROM public.trips WHERE id = '40000000-0000-0000-0000-0000000000a4') THEN RAISE EXCEPTION 'Captain A1 saw Captain A2 trip'; END IF;
    IF EXISTS (SELECT 1 FROM public.trips WHERE id = '40000000-0000-0000-0000-0000000000b1') THEN RAISE EXCEPTION 'Captain A1 saw Business B trip'; END IF;
    IF (SELECT count(*) FROM public.catch_entries) <> 4 THEN RAISE EXCEPTION 'Captain A1 catches count'; END IF;
    IF EXISTS (SELECT 1 FROM public.catch_entries WHERE id = '50000000-0000-0000-0000-0000000000a4') THEN RAISE EXCEPTION 'Captain A1 saw Captain A2 catch'; END IF;
    IF EXISTS (SELECT 1 FROM public.catch_entries WHERE id = '50000000-0000-0000-0000-0000000000a6') THEN RAISE EXCEPTION 'Captain A1 saw Business B catch'; END IF;
    IF (SELECT count(*) FROM public.expenses) <> 1 THEN RAISE EXCEPTION 'Captain A1 expenses count'; END IF;
    IF (SELECT count(*) FROM public.sales) <> 2 THEN RAISE EXCEPTION 'Captain A1 sales count'; END IF;
    IF (SELECT count(*) FROM public.businesses) <> 1 THEN RAISE EXCEPTION 'Captain A1 businesses count'; END IF;
    IF (SELECT count(*) FROM public.profiles) <> 1 THEN RAISE EXCEPTION 'Captain A1 profiles count'; END IF;
    IF (SELECT count(*) FROM public.captain_invites) <> 0 THEN RAISE EXCEPTION 'Captain A1 invite readable'; END IF;

    -- Captain cannot write vessels.
    BEGIN
        INSERT INTO public.vessels (business_id, name)
        VALUES ('10000000-0000-0000-0000-0000000000a1', 'Captain Vessel');
        RAISE EXCEPTION 'expected Captain vessel insert denial';
    EXCEPTION WHEN insufficient_privilege THEN NULL;
    END;
    UPDATE public.vessels SET name = 'Captain Rename'
    WHERE id = '30000000-0000-0000-0000-0000000000a1';
    GET DIAGNOSTICS v_count = ROW_COUNT;
    IF v_count <> 0 THEN RAISE EXCEPTION 'Captain mutated vessel'; END IF;
    BEGIN
        DELETE FROM public.vessels WHERE id = '30000000-0000-0000-0000-0000000000a3';
        RAISE EXCEPTION 'expected Captain vessel delete denial';
    EXCEPTION WHEN insufficient_privilege THEN NULL;
    END;

    -- Captain creates a valid Draft trip assigned to self.
    INSERT INTO public.trips (
        id, business_id, trip_reference, vessel_id, captain_id,
        captain_name_snapshot, status, departure_at
    ) VALUES (
        '40000000-0000-0000-0000-0000000000f1',
        '10000000-0000-0000-0000-0000000000a1', 'TR-20261220-0000F1',
        '30000000-0000-0000-0000-0000000000a2', auth.uid(),
        'Captain A1', 'DRAFT', now()
    );
    GET DIAGNOSTICS v_count = ROW_COUNT;
    IF v_count <> 1 THEN RAISE EXCEPTION 'Captain A1 trip insert failed'; END IF;

    -- Invalid direct trip inserts are rejected by RLS.
    BEGIN
        INSERT INTO public.trips (
            business_id, trip_reference, vessel_id, captain_id,
            captain_name_snapshot, status, departure_at
        ) VALUES (
            '10000000-0000-0000-0000-0000000000b1', 'TR-20261220-0000F2',
            '30000000-0000-0000-0000-0000000000b1', auth.uid(),
            'Captain A1', 'DRAFT', now()
        );
        RAISE EXCEPTION 'expected cross-business trip insert denial';
    EXCEPTION WHEN insufficient_privilege THEN NULL;
    END;
    BEGIN
        INSERT INTO public.trips (
            business_id, trip_reference, vessel_id, captain_id,
            captain_name_snapshot, status, departure_at
        ) VALUES (
            '10000000-0000-0000-0000-0000000000a1', 'TR-20261220-0000F3',
            '30000000-0000-0000-0000-0000000000a2', '00000000-0000-0000-0000-0000000000c2',
            'Captain A2', 'DRAFT', now()
        );
        RAISE EXCEPTION 'expected other-captain trip insert denial';
    EXCEPTION WHEN insufficient_privilege THEN NULL;
    END;
    BEGIN
        INSERT INTO public.trips (
            business_id, trip_reference, vessel_id, captain_id,
            captain_name_snapshot, status, departure_at
        ) VALUES (
            '10000000-0000-0000-0000-0000000000a1', 'TR-20261220-0000F4',
            '30000000-0000-0000-0000-0000000000a2', auth.uid(),
            'Captain A1', 'ACTIVE', now()
        );
        RAISE EXCEPTION 'expected non-Draft trip insert denial';
    EXCEPTION WHEN insufficient_privilege THEN NULL;
    END;
    BEGIN
        INSERT INTO public.trips (
            business_id, trip_reference, vessel_id, captain_id,
            captain_name_snapshot, status, departure_at, submitted_at
        ) VALUES (
            '10000000-0000-0000-0000-0000000000a1', 'TR-20261220-0000F5',
            '30000000-0000-0000-0000-0000000000a2', auth.uid(),
            'Captain A1', 'SUBMITTED', now(), now()
        );
        RAISE EXCEPTION 'expected Submitted trip insert denial';
    EXCEPTION WHEN insufficient_privilege THEN NULL;
    END;
    BEGIN
        INSERT INTO public.trips (
            business_id, trip_reference, vessel_id, captain_id,
            captain_name_snapshot, status, departure_at
        ) VALUES (
            '10000000-0000-0000-0000-0000000000a1', 'TR-20261220-0000F6',
            '30000000-0000-0000-0000-0000000000a4', auth.uid(),
            'Captain A1', 'DRAFT', now()
        );
        RAISE EXCEPTION 'expected deleted-vessel trip insert denial';
    EXCEPTION WHEN insufficient_privilege THEN NULL;
    END;

    -- Editable trip metadata, vessel validation, and lifecycle.
    UPDATE public.trips SET notes = 'first edit'
    WHERE id = '40000000-0000-0000-0000-0000000000f1';
    GET DIAGNOSTICS v_count = ROW_COUNT;
    IF v_count <> 1 THEN RAISE EXCEPTION 'Captain trip metadata update failed'; END IF;
    UPDATE public.trips SET vessel_id = '30000000-0000-0000-0000-0000000000a1'
    WHERE id = '40000000-0000-0000-0000-0000000000f1';
    GET DIAGNOSTICS v_count = ROW_COUNT;
    IF v_count <> 1 THEN RAISE EXCEPTION 'Captain trip vessel update failed'; END IF;

    BEGIN
        UPDATE public.trips SET vessel_id = '30000000-0000-0000-0000-0000000000a4'
        WHERE id = '40000000-0000-0000-0000-0000000000f1';
        RAISE EXCEPTION 'expected deleted vessel rejection';
    EXCEPTION WHEN check_violation THEN
        GET STACKED DIAGNOSTICS v_msg = MESSAGE_TEXT;
        IF v_msg <> 'invalid_vessel' THEN RAISE EXCEPTION 'wrong invalid_vessel message: %', v_msg; END IF;
    END;
    BEGIN
        UPDATE public.trips SET vessel_id = '30000000-0000-0000-0000-0000000000b1'
        WHERE id = '40000000-0000-0000-0000-0000000000f1';
        RAISE EXCEPTION 'expected cross-business vessel rejection';
    EXCEPTION WHEN check_violation THEN
        GET STACKED DIAGNOSTICS v_msg = MESSAGE_TEXT;
        IF v_msg <> 'invalid_vessel' THEN RAISE EXCEPTION 'wrong invalid_vessel message: %', v_msg; END IF;
    END;

    UPDATE public.trips SET status = 'ACTIVE'
    WHERE id = '40000000-0000-0000-0000-0000000000f1';
    GET DIAGNOSTICS v_count = ROW_COUNT;
    IF v_count <> 1 THEN RAISE EXCEPTION 'Captain start trip failed'; END IF;
    BEGIN
        UPDATE public.trips SET status = 'DRAFT'
        WHERE id = '40000000-0000-0000-0000-0000000000f1';
        RAISE EXCEPTION 'expected backward transition rejection';
    EXCEPTION WHEN check_violation THEN
        GET STACKED DIAGNOSTICS v_msg = MESSAGE_TEXT;
        IF v_msg <> 'invalid_trip_transition' THEN RAISE EXCEPTION 'wrong backward message: %', v_msg; END IF;
    END;
    BEGIN
        UPDATE public.trips SET status = 'SUBMITTED'
        WHERE id = '40000000-0000-0000-0000-0000000000f1';
        RAISE EXCEPTION 'expected submission_requires_entries';
    EXCEPTION WHEN check_violation THEN
        GET STACKED DIAGNOSTICS v_msg = MESSAGE_TEXT;
        IF v_msg <> 'submission_requires_entries' THEN RAISE EXCEPTION 'wrong empty-submit message: %', v_msg; END IF;
    END;

    INSERT INTO public.catch_entries (business_id, trip_id, species, weight_grams)
    VALUES ('10000000-0000-0000-0000-0000000000a1', '40000000-0000-0000-0000-0000000000f1', 'Sardine', 1000);
    INSERT INTO public.expenses (business_id, trip_id, category, amount_minor, incurred_at)
    VALUES ('10000000-0000-0000-0000-0000000000a1', '40000000-0000-0000-0000-0000000000f1', 'FUEL', 500, now());
    INSERT INTO public.sales (business_id, trip_id, species, weight_grams, total_amount_minor, sold_at)
    VALUES ('10000000-0000-0000-0000-0000000000a1', '40000000-0000-0000-0000-0000000000f1', 'Sardine', 1000, 1500, now());

    UPDATE public.trips SET status = 'SUBMITTED'
    WHERE id = '40000000-0000-0000-0000-0000000000f1';
    GET DIAGNOSTICS v_count = ROW_COUNT;
    IF v_count <> 1 THEN RAISE EXCEPTION 'Captain submit trip failed'; END IF;
    IF (SELECT submitted_at FROM public.trips WHERE id = '40000000-0000-0000-0000-0000000000f1') IS NULL
       OR (SELECT status FROM public.trips WHERE id = '40000000-0000-0000-0000-0000000000f1') <> 'SUBMITTED' THEN
        RAISE EXCEPTION 'Submitted trip state invalid';
    END IF;

    BEGIN
        UPDATE public.trips SET notes = 'after submit'
        WHERE id = '40000000-0000-0000-0000-0000000000f1';
        RAISE EXCEPTION 'expected submitted trip freeze';
    EXCEPTION WHEN check_violation THEN
        GET STACKED DIAGNOSTICS v_msg = MESSAGE_TEXT;
        IF v_msg <> 'submitted_trip_immutable' THEN RAISE EXCEPTION 'wrong submitted freeze message: %', v_msg; END IF;
    END;
    BEGIN
        UPDATE public.trips SET status = 'ACTIVE'
        WHERE id = '40000000-0000-0000-0000-0000000000f1';
        RAISE EXCEPTION 'expected submitted transition rejection';
    EXCEPTION WHEN check_violation THEN
        GET STACKED DIAGNOSTICS v_msg = MESSAGE_TEXT;
        IF v_msg <> 'submitted_trip_immutable' THEN RAISE EXCEPTION 'wrong submitted transition message: %', v_msg; END IF;
    END;
    -- Identical update is an accepted idempotent no-op for sync retries and
    -- keeps the server updated_at stable so it does not create false conflicts.
    SELECT updated_at INTO v_updated_before FROM public.trips
    WHERE id = '40000000-0000-0000-0000-0000000000f1';
    UPDATE public.trips SET notes = notes
    WHERE id = '40000000-0000-0000-0000-0000000000f1';
    GET DIAGNOSTICS v_count = ROW_COUNT;
    IF v_count <> 1 THEN RAISE EXCEPTION 'idempotent submitted no-op failed'; END IF;
    IF (SELECT updated_at FROM public.trips WHERE id = '40000000-0000-0000-0000-0000000000f1')
       IS DISTINCT FROM v_updated_before THEN
        RAISE EXCEPTION 'no-op update changed updated_at';
    END IF;

    -- Entry inserts: assigned editable trip succeeds; others rejected by RLS.
    INSERT INTO public.catch_entries (business_id, trip_id, species, weight_grams)
    VALUES ('10000000-0000-0000-0000-0000000000a1', '40000000-0000-0000-0000-0000000000a1', 'Herring', 500);
    GET DIAGNOSTICS v_count = ROW_COUNT;
    IF v_count <> 1 THEN RAISE EXCEPTION 'Captain A1 catch insert failed'; END IF;
    BEGIN
        INSERT INTO public.catch_entries (business_id, trip_id, species, weight_grams)
        VALUES ('10000000-0000-0000-0000-0000000000b1', '40000000-0000-0000-0000-0000000000a1', 'Cross', 500);
        RAISE EXCEPTION 'expected cross-business entry insert denial';
    EXCEPTION WHEN insufficient_privilege OR foreign_key_violation THEN NULL;
    END;
    BEGIN
        INSERT INTO public.catch_entries (business_id, trip_id, species, weight_grams)
        VALUES ('10000000-0000-0000-0000-0000000000a1', '40000000-0000-0000-0000-0000000000a4', 'Other Captain', 500);
        RAISE EXCEPTION 'expected other-captain entry insert denial';
    EXCEPTION WHEN insufficient_privilege THEN NULL;
    END;
    BEGIN
        INSERT INTO public.catch_entries (business_id, trip_id, species, weight_grams)
        VALUES ('10000000-0000-0000-0000-0000000000a1', '40000000-0000-0000-0000-0000000000a3', 'Submitted', 500);
        RAISE EXCEPTION 'expected submitted-trip entry insert denial';
    EXCEPTION WHEN insufficient_privilege THEN NULL;
    END;
    BEGIN
        INSERT INTO public.catch_entries (business_id, trip_id, species, weight_grams)
        VALUES ('10000000-0000-0000-0000-0000000000a1', '40000000-0000-0000-0000-0000000000a5', 'Deleted Trip', 500);
        RAISE EXCEPTION 'expected tombstoned-trip entry insert denial';
    EXCEPTION WHEN insufficient_privilege THEN NULL;
    END;

    -- Entry updates and immutability/tombstones.
    UPDATE public.catch_entries SET notes = 'fresh'
    WHERE id = '50000000-0000-0000-0000-0000000000a1';
    GET DIAGNOSTICS v_count = ROW_COUNT;
    IF v_count <> 1 THEN RAISE EXCEPTION 'Captain catch update failed'; END IF;
    BEGIN
        UPDATE public.catch_entries SET trip_id = '40000000-0000-0000-0000-0000000000a2'
        WHERE id = '50000000-0000-0000-0000-0000000000a1';
        RAISE EXCEPTION 'expected entry trip move denial';
    EXCEPTION WHEN check_violation THEN
        GET STACKED DIAGNOSTICS v_msg = MESSAGE_TEXT;
        IF v_msg <> 'immutable_field' THEN RAISE EXCEPTION 'wrong entry move message: %', v_msg; END IF;
    END;
    UPDATE public.catch_entries SET deleted_at = v_now
    WHERE id = '50000000-0000-0000-0000-0000000000a1';
    GET DIAGNOSTICS v_count = ROW_COUNT;
    IF v_count <> 1 THEN RAISE EXCEPTION 'Captain catch tombstone failed'; END IF;
    BEGIN
        UPDATE public.catch_entries SET notes = 'mutate tombstone'
        WHERE id = '50000000-0000-0000-0000-0000000000a1';
        RAISE EXCEPTION 'expected entry tombstone mutation denial';
    EXCEPTION WHEN check_violation THEN
        GET STACKED DIAGNOSTICS v_msg = MESSAGE_TEXT;
        IF v_msg <> 'tombstone_immutable' THEN RAISE EXCEPTION 'wrong entry tombstone message: %', v_msg; END IF;
    END;
    BEGIN
        UPDATE public.catch_entries SET deleted_at = NULL
        WHERE id = '50000000-0000-0000-0000-0000000000a1';
        RAISE EXCEPTION 'expected entry resurrection denial';
    EXCEPTION WHEN check_violation THEN
        GET STACKED DIAGNOSTICS v_msg = MESSAGE_TEXT;
        IF v_msg <> 'tombstone_immutable' THEN RAISE EXCEPTION 'wrong entry resurrection message: %', v_msg; END IF;
    END;

    UPDATE public.catch_entries SET notes = 'active edit'
    WHERE id = '50000000-0000-0000-0000-0000000000a2';
    GET DIAGNOSTICS v_count = ROW_COUNT;
    IF v_count <> 1 THEN RAISE EXCEPTION 'Captain active catch update failed'; END IF;
    BEGIN
        UPDATE public.catch_entries SET notes = 'submitted hack'
        WHERE id = '50000000-0000-0000-0000-0000000000a3';
        RAISE EXCEPTION 'expected submitted catch freeze';
    EXCEPTION WHEN check_violation THEN
        GET STACKED DIAGNOSTICS v_msg = MESSAGE_TEXT;
        IF v_msg <> 'submitted_entry_immutable' THEN RAISE EXCEPTION 'wrong submitted entry message: %', v_msg; END IF;
    END;
    UPDATE public.catch_entries SET notes = 'other captain hack'
    WHERE id = '50000000-0000-0000-0000-0000000000a4';
    GET DIAGNOSTICS v_count = ROW_COUNT;
    IF v_count <> 0 THEN RAISE EXCEPTION 'Captain mutated other Captain catch'; END IF;
    BEGIN
        DELETE FROM public.catch_entries WHERE id = '50000000-0000-0000-0000-0000000000a2';
        RAISE EXCEPTION 'expected catch delete denial';
    EXCEPTION WHEN insufficient_privilege THEN NULL;
    END;

    UPDATE public.expenses SET note = 'fuel edit'
    WHERE id = '60000000-0000-0000-0000-0000000000a1';
    GET DIAGNOSTICS v_count = ROW_COUNT;
    IF v_count <> 1 THEN RAISE EXCEPTION 'Captain expense update failed'; END IF;
    UPDATE public.sales SET weight_grams = 1500
    WHERE id = '70000000-0000-0000-0000-0000000000a1';
    GET DIAGNOSTICS v_count = ROW_COUNT;
    IF v_count <> 1 THEN RAISE EXCEPTION 'Captain sale update failed'; END IF;
    BEGIN
        UPDATE public.sales SET weight_grams = 3500
        WHERE id = '70000000-0000-0000-0000-0000000000a2';
        RAISE EXCEPTION 'expected submitted sale freeze';
    EXCEPTION WHEN check_violation THEN
        GET STACKED DIAGNOSTICS v_msg = MESSAGE_TEXT;
        IF v_msg <> 'submitted_entry_immutable' THEN RAISE EXCEPTION 'wrong submitted sale message: %', v_msg; END IF;
    END;

    -- Other Captain / other business direct edits affect 0 rows.
    UPDATE public.trips SET notes = 'other hack'
    WHERE id = '40000000-0000-0000-0000-0000000000a4';
    GET DIAGNOSTICS v_count = ROW_COUNT;
    IF v_count <> 0 THEN RAISE EXCEPTION 'Captain mutated other Captain trip'; END IF;
    UPDATE public.trips SET notes = 'cross hack'
    WHERE id = '40000000-0000-0000-0000-0000000000b1';
    GET DIAGNOSTICS v_count = ROW_COUNT;
    IF v_count <> 0 THEN RAISE EXCEPTION 'Captain mutated Business B trip'; END IF;
    BEGIN
        DELETE FROM public.trips WHERE id = '40000000-0000-0000-0000-0000000000a1';
        RAISE EXCEPTION 'expected trip delete denial';
    EXCEPTION WHEN insufficient_privilege THEN NULL;
    END;

    -- Draft trip tombstone cascades to all nondeleted children in one transaction.
    UPDATE public.trips SET deleted_at = v_now
    WHERE id = '40000000-0000-0000-0000-0000000000a1';
    GET DIAGNOSTICS v_count = ROW_COUNT;
    IF v_count <> 1 THEN RAISE EXCEPTION 'Captain draft trip tombstone failed'; END IF;
    IF (SELECT count(*) FROM public.catch_entries
        WHERE trip_id = '40000000-0000-0000-0000-0000000000a1' AND deleted_at IS NULL) <> 0 THEN
        RAISE EXCEPTION 'catch cascade failed';
    END IF;
    IF (SELECT count(*) FROM public.expenses
        WHERE trip_id = '40000000-0000-0000-0000-0000000000a1' AND deleted_at IS NULL) <> 0 THEN
        RAISE EXCEPTION 'expense cascade failed';
    END IF;
    IF (SELECT count(*) FROM public.sales
        WHERE trip_id = '40000000-0000-0000-0000-0000000000a1' AND deleted_at IS NULL) <> 0 THEN
        RAISE EXCEPTION 'sale cascade failed';
    END IF;
    BEGIN
        UPDATE public.trips SET notes = 'mutate tombstone'
        WHERE id = '40000000-0000-0000-0000-0000000000a1';
        RAISE EXCEPTION 'expected trip tombstone mutation denial';
    EXCEPTION WHEN check_violation THEN
        GET STACKED DIAGNOSTICS v_msg = MESSAGE_TEXT;
        IF v_msg <> 'tombstone_immutable' THEN RAISE EXCEPTION 'wrong trip tombstone message: %', v_msg; END IF;
    END;
    BEGIN
        UPDATE public.trips SET deleted_at = NULL
        WHERE id = '40000000-0000-0000-0000-0000000000a1';
        RAISE EXCEPTION 'expected trip resurrection denial';
    EXCEPTION WHEN check_violation THEN
        GET STACKED DIAGNOSTICS v_msg = MESSAGE_TEXT;
        IF v_msg <> 'tombstone_immutable' THEN RAISE EXCEPTION 'wrong trip resurrection message: %', v_msg; END IF;
    END;
    BEGIN
        INSERT INTO public.catch_entries (business_id, trip_id, species, weight_grams)
        VALUES ('10000000-0000-0000-0000-0000000000a1', '40000000-0000-0000-0000-0000000000a1', 'Late', 500);
        RAISE EXCEPTION 'expected tombstoned trip child insert denial';
    EXCEPTION WHEN insufficient_privilege THEN NULL;
    END;
END $$;
ROLLBACK;
RESET ROLE;

-- ===========================================================================
-- Actor: Captain A2 (other Captain in Business A)
-- ===========================================================================
BEGIN;
SET ROLE authenticated;
SELECT set_config('request.jwt.claim.sub', '00000000-0000-0000-0000-0000000000c2', false);
DO $$
DECLARE
    v_count integer;
BEGIN
    IF (SELECT count(*) FROM public.vessels) <> 4 THEN RAISE EXCEPTION 'Captain A2 vessels count'; END IF;
    IF (SELECT count(*) FROM public.trips) <> 1 THEN RAISE EXCEPTION 'Captain A2 trips count'; END IF;
    IF (SELECT id FROM public.trips) <> '40000000-0000-0000-0000-0000000000a4' THEN RAISE EXCEPTION 'Captain A2 trip scope'; END IF;
    IF (SELECT count(*) FROM public.catch_entries) <> 1 THEN RAISE EXCEPTION 'Captain A2 catches count'; END IF;
    IF (SELECT id FROM public.catch_entries) <> '50000000-0000-0000-0000-0000000000a4' THEN RAISE EXCEPTION 'Captain A2 catch scope'; END IF;
    IF (SELECT count(*) FROM public.expenses) <> 0 THEN RAISE EXCEPTION 'Captain A2 expenses scope'; END IF;
    IF (SELECT count(*) FROM public.sales) <> 0 THEN RAISE EXCEPTION 'Captain A2 sales scope'; END IF;
    IF (SELECT count(*) FROM public.captain_invites) <> 0 THEN RAISE EXCEPTION 'Captain A2 invites visible'; END IF;
    UPDATE public.trips SET notes = 'captain A2 edit'
    WHERE id = '40000000-0000-0000-0000-0000000000a1';
    GET DIAGNOSTICS v_count = ROW_COUNT;
    IF v_count <> 0 THEN RAISE EXCEPTION 'Captain A2 mutated Captain A1 trip'; END IF;
    INSERT INTO public.catch_entries (business_id, trip_id, species, weight_grams)
    VALUES ('10000000-0000-0000-0000-0000000000a1', '40000000-0000-0000-0000-0000000000a4', 'Tuna', 500);
    GET DIAGNOSTICS v_count = ROW_COUNT;
    IF v_count <> 1 THEN RAISE EXCEPTION 'Captain A2 own catch insert failed'; END IF;
END $$;
ROLLBACK;
RESET ROLE;

-- ===========================================================================
-- Actor: Unassigned Captain
-- ===========================================================================
BEGIN;
SET ROLE authenticated;
SELECT set_config('request.jwt.claim.sub', '00000000-0000-0000-0000-0000000000d1', false);
DO $$
DECLARE
    v_count integer;
BEGIN
    IF (SELECT count(*) FROM public.vessels) <> 0 THEN RAISE EXCEPTION 'Unassigned vessels visible'; END IF;
    IF (SELECT count(*) FROM public.trips) <> 0 THEN RAISE EXCEPTION 'Unassigned trips visible'; END IF;
    IF (SELECT count(*) FROM public.catch_entries) <> 0 THEN RAISE EXCEPTION 'Unassigned catches visible'; END IF;
    IF (SELECT count(*) FROM public.expenses) <> 0 THEN RAISE EXCEPTION 'Unassigned expenses visible'; END IF;
    IF (SELECT count(*) FROM public.sales) <> 0 THEN RAISE EXCEPTION 'Unassigned sales visible'; END IF;
    IF (SELECT count(*) FROM public.businesses) <> 0 THEN RAISE EXCEPTION 'Unassigned business visible'; END IF;
    IF (SELECT count(*) FROM public.captain_invites) <> 0 THEN RAISE EXCEPTION 'Unassigned invites visible'; END IF;
    IF (SELECT count(*) FROM public.profiles) <> 1 THEN RAISE EXCEPTION 'Unassigned own profile not visible'; END IF;
    UPDATE public.profiles SET full_name = 'Captain U Edited' WHERE id = auth.uid();
    GET DIAGNOSTICS v_count = ROW_COUNT;
    IF v_count <> 1 THEN RAISE EXCEPTION 'Unassigned own profile edit failed'; END IF;
    UPDATE public.trips SET notes = 'x' WHERE id = '40000000-0000-0000-0000-0000000000a1';
    GET DIAGNOSTICS v_count = ROW_COUNT;
    IF v_count <> 0 THEN RAISE EXCEPTION 'Unassigned mutated trip'; END IF;
    BEGIN
        INSERT INTO public.vessels (business_id, name)
        VALUES ('10000000-0000-0000-0000-0000000000a1', 'Unassigned');
        RAISE EXCEPTION 'expected unassigned vessel insert denial';
    EXCEPTION WHEN insufficient_privilege THEN NULL;
    END;
    BEGIN
        INSERT INTO public.trips (
            business_id, trip_reference, vessel_id, captain_id,
            captain_name_snapshot, status, departure_at
        ) VALUES (
            '10000000-0000-0000-0000-0000000000a1', 'TR-20261220-0000D1',
            '30000000-0000-0000-0000-0000000000a2', auth.uid(),
            'Captain Unassigned', 'DRAFT', now()
        );
        RAISE EXCEPTION 'expected unassigned trip insert denial';
    EXCEPTION WHEN insufficient_privilege THEN NULL;
    END;
END $$;
ROLLBACK;
RESET ROLE;

-- ===========================================================================
-- Actor: Owner B (other business)
-- ===========================================================================
BEGIN;
SET ROLE authenticated;
SELECT set_config('request.jwt.claim.sub', '00000000-0000-0000-0000-0000000000b1', false);
DO $$
DECLARE
    v_count integer;
BEGIN
    IF (SELECT count(*) FROM public.vessels) <> 1 THEN RAISE EXCEPTION 'Owner B vessels scope'; END IF;
    IF (SELECT count(*) FROM public.trips) <> 1 THEN RAISE EXCEPTION 'Owner B trips scope'; END IF;
    IF (SELECT count(*) FROM public.catch_entries) <> 1 THEN RAISE EXCEPTION 'Owner B catches scope'; END IF;
    IF (SELECT count(*) FROM public.expenses) <> 1 THEN RAISE EXCEPTION 'Owner B expenses scope'; END IF;
    IF (SELECT count(*) FROM public.sales) <> 1 THEN RAISE EXCEPTION 'Owner B sales scope'; END IF;
    IF (SELECT count(*) FROM public.businesses) <> 1 THEN RAISE EXCEPTION 'Owner B business scope'; END IF;
    IF (SELECT count(*) FROM public.profiles) <> 1 THEN RAISE EXCEPTION 'Owner B profile scope'; END IF;
    IF (SELECT count(*) FROM public.captain_invites) <> 1 THEN RAISE EXCEPTION 'Owner B invite scope'; END IF;
    IF EXISTS (SELECT 1 FROM public.vessels WHERE id = '30000000-0000-0000-0000-0000000000a1') THEN RAISE EXCEPTION 'Owner B saw A vessel'; END IF;
    IF EXISTS (SELECT 1 FROM public.trips WHERE id = '40000000-0000-0000-0000-0000000000a1') THEN RAISE EXCEPTION 'Owner B saw A trip'; END IF;
    IF EXISTS (SELECT 1 FROM public.catch_entries WHERE id = '50000000-0000-0000-0000-0000000000a1') THEN RAISE EXCEPTION 'Owner B saw A catch'; END IF;
    UPDATE public.vessels SET name = 'cross' WHERE id = '30000000-0000-0000-0000-0000000000a1';
    GET DIAGNOSTICS v_count = ROW_COUNT;
    IF v_count <> 0 THEN RAISE EXCEPTION 'Owner B mutated A vessel'; END IF;
    UPDATE public.trips SET notes = 'cross' WHERE id = '40000000-0000-0000-0000-0000000000a1';
    GET DIAGNOSTICS v_count = ROW_COUNT;
    IF v_count <> 0 THEN RAISE EXCEPTION 'Owner B mutated A trip'; END IF;
    INSERT INTO public.vessels (business_id, name)
    VALUES ('10000000-0000-0000-0000-0000000000b1', 'Owner B Vessel');
    GET DIAGNOSTICS v_count = ROW_COUNT;
    IF v_count <> 1 THEN RAISE EXCEPTION 'Owner B own vessel insert failed'; END IF;
    BEGIN
        INSERT INTO public.vessels (business_id, name)
        VALUES ('10000000-0000-0000-0000-0000000000a1', 'Owner B Cross Insert');
        RAISE EXCEPTION 'expected Owner B cross-business vessel insert denial';
    EXCEPTION WHEN insufficient_privilege THEN NULL;
    END;
END $$;
ROLLBACK;
RESET ROLE;

-- ===========================================================================
-- Actor: Captain B1 (other business)
-- ===========================================================================
BEGIN;
SET ROLE authenticated;
SELECT set_config('request.jwt.claim.sub', '00000000-0000-0000-0000-0000000000b2', false);
DO $$
BEGIN
    IF (SELECT count(*) FROM public.vessels) <> 1 THEN RAISE EXCEPTION 'Captain B1 vessels scope'; END IF;
    IF (SELECT count(*) FROM public.trips) <> 1 THEN RAISE EXCEPTION 'Captain B1 trips scope'; END IF;
    IF (SELECT count(*) FROM public.catch_entries) <> 1 THEN RAISE EXCEPTION 'Captain B1 catches scope'; END IF;
    IF (SELECT count(*) FROM public.expenses) <> 1 THEN RAISE EXCEPTION 'Captain B1 expenses scope'; END IF;
    IF (SELECT count(*) FROM public.sales) <> 1 THEN RAISE EXCEPTION 'Captain B1 sales scope'; END IF;
    IF (SELECT count(*) FROM public.captain_invites) <> 0 THEN RAISE EXCEPTION 'Captain B1 invites visible'; END IF;
    IF EXISTS (SELECT 1 FROM public.trips WHERE id = '40000000-0000-0000-0000-0000000000a1') THEN RAISE EXCEPTION 'Captain B1 saw A trip'; END IF;
    IF EXISTS (SELECT 1 FROM public.catch_entries WHERE id = '50000000-0000-0000-0000-0000000000a1') THEN RAISE EXCEPTION 'Captain B1 saw A catch'; END IF;
END $$;
ROLLBACK;
RESET ROLE;

-- ===========================================================================
-- Actor: Anonymous
-- ===========================================================================
SET ROLE anon;
DO $$
BEGIN
    BEGIN PERFORM count(*) FROM public.vessels; RAISE EXCEPTION 'anon read vessels'; EXCEPTION WHEN insufficient_privilege THEN NULL; END;
    BEGIN PERFORM count(*) FROM public.trips; RAISE EXCEPTION 'anon read trips'; EXCEPTION WHEN insufficient_privilege THEN NULL; END;
    BEGIN PERFORM count(*) FROM public.catch_entries; RAISE EXCEPTION 'anon read catches'; EXCEPTION WHEN insufficient_privilege THEN NULL; END;
    BEGIN PERFORM count(*) FROM public.expenses; RAISE EXCEPTION 'anon read expenses'; EXCEPTION WHEN insufficient_privilege THEN NULL; END;
    BEGIN PERFORM count(*) FROM public.sales; RAISE EXCEPTION 'anon read sales'; EXCEPTION WHEN insufficient_privilege THEN NULL; END;
    BEGIN PERFORM count(*) FROM public.captain_invites; RAISE EXCEPTION 'anon read invites'; EXCEPTION WHEN insufficient_privilege THEN NULL; END;
    BEGIN PERFORM count(*) FROM public.profiles; RAISE EXCEPTION 'anon read profiles'; EXCEPTION WHEN insufficient_privilege THEN NULL; END;
    BEGIN PERFORM count(*) FROM public.businesses; RAISE EXCEPTION 'anon read businesses'; EXCEPTION WHEN insufficient_privilege THEN NULL; END;
    BEGIN
        INSERT INTO public.vessels (business_id, name)
        VALUES ('10000000-0000-0000-0000-0000000000a1', 'Anon');
        RAISE EXCEPTION 'anon insert vessel';
    EXCEPTION WHEN insufficient_privilege THEN NULL;
    END;
    BEGIN
        PERFORM public.vessel_is_active_in_business(
            '30000000-0000-0000-0000-0000000000a1',
            '10000000-0000-0000-0000-0000000000a1'
        );
        RAISE EXCEPTION 'anon helper execute';
    EXCEPTION WHEN insufficient_privilege THEN NULL;
    END;
    BEGIN
        PERFORM public.create_captain_invite();
        RAISE EXCEPTION 'anon RPC execute';
    EXCEPTION WHEN insufficient_privilege THEN NULL;
    END;
END $$;
RESET ROLE;

SELECT 'CL026_OPERATIONAL_RLS_MATRIX_OK' AS result;
