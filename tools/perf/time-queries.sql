-- Times the reads the app's heavy screens call, on the large test group «Casa grande» (Sobre-IO-DB,
-- `tools/demo-seed.sh --big`), as the demo user, three runs each (docs/plan-rendimiento.md, phase 0).
--   docker exec -i supabase_db_sobre_io_db psql -U postgres -X < tools/perf/time-queries.sql
-- Views are read as whole rows (sum of length(t::text)) so the planner cannot skip their columns. Local stack only.
\set QUIET on
SELECT g.id AS g FROM public.account_groups g WHERE g.name='Casa grande' AND g.purge_requested_at IS NULL \gset
SELECT id AS marta FROM auth.users WHERE email='marta.demo@sobre-io.test' \gset
SELECT id AS tag FROM public.tags WHERE group_id=:'g' AND name='Comer fuera' \gset
SELECT id AS comida FROM public.envelopes WHERE group_id=:'g' AND name='Comida' \gset
SELECT set_config('bench.g', :'g', false), set_config('bench.tag', :'tag', false), set_config('bench.comida', :'comida', false) AS _ \gset
SET ROLE authenticated;
SELECT set_config('request.jwt.claim.sub', :'marta', false) AS _ \gset
SELECT set_config('request.jwt.claims', json_build_object('sub', :'marta', 'role', 'authenticated')::text, false) AS _ \gset
CREATE TEMP TABLE bench (name text, ms numeric[]);
DO $$
DECLARE
    g uuid := current_setting('bench.g')::uuid; tag uuid := current_setting('bench.tag')::uuid; env uuid := current_setting('bench.comida')::uuid;
    q record; t0 timestamptz; runs numeric[]; i int; n bigint;
BEGIN
  FOR q IN SELECT * FROM (VALUES
    ('group_outlook_current',             format('SELECT sum(length(t::text)) FROM public.group_outlook_current t WHERE group_id = %L', g)),
    ('account_balances',                  format('SELECT sum(length(t::text)) FROM public.account_balances t WHERE group_id = %L', g)),
    ('envelope_balances',                 format('SELECT sum(length(t::text)) FROM public.envelope_balances t WHERE group_id = %L', g)),
    ('envelope_progress',                 format('SELECT count(*) FROM public.envelope_progress(%L)', g)),
    ('envelopes_summary',                 format('SELECT count(*) FROM public.envelopes_summary(%L)', g)),
    ('account_forecast',                  format('SELECT count(*) FROM public.account_forecast(%L, NULL)', g)),
    ('group_period_flows (6)',            format('SELECT count(*) FROM public.group_period_flows(%L, 6)', g)),
    ('transfer_plan',                     format('SELECT count(*) FROM public.transfer_plan(%L)', g)),
    ('group_free_projection',             format('SELECT count(*) FROM public.group_free_projection(%L, NULL)', g)),
    ('search_movements p1',               format('SELECT count(*) FROM public.search_movements(%L,NULL,NULL,NULL,NULL,NULL,NULL,NULL,NULL,50,0)', g)),
    ('search_movements p20',              format('SELECT count(*) FROM public.search_movements(%L,NULL,NULL,NULL,NULL,NULL,NULL,NULL,NULL,50,950)', g)),
    ('search_movements p200',             format('SELECT count(*) FROM public.search_movements(%L,NULL,NULL,NULL,NULL,NULL,NULL,NULL,NULL,50,9950)', g)),
    ('search_movements tag p1',           format('SELECT count(*) FROM public.search_movements(%L,NULL,NULL,NULL,NULL,NULL,ARRAY[%L]::uuid[],NULL,NULL,50,0)', g, tag)),
    ('search_movements envelope p1',      format('SELECT count(*) FROM public.search_movements(%L,NULL,%L,NULL,NULL,NULL,NULL,NULL,NULL,50,0)', g, env)),
    ('search_movements text p1',          format('SELECT count(*) FROM public.search_movements(%L,NULL,NULL,NULL,NULL,NULL,NULL,NULL,%L,50,0)', g, 'mercadona')),
    ('search_movements_count',            format('SELECT count(*) FROM public.search_movements_count(%L,NULL,NULL,NULL,NULL,NULL,NULL,NULL,NULL)', g)),
    ('search_movements_summary',          format('SELECT count(*) FROM public.search_movements_summary(%L,NULL,NULL,NULL,NULL,NULL,NULL,NULL,NULL)', g)),
    ('search_movements_summary tag',      format('SELECT count(*) FROM public.search_movements_summary(%L,NULL,NULL,NULL,NULL,NULL,ARRAY[%L]::uuid[],NULL,NULL)', g, tag)),
    ('group_balance_series',              format('SELECT count(*) FROM public.group_balance_series(%L, (CURRENT_DATE - 365), CURRENT_DATE, 30)', g))
  ) t(name, sql) LOOP
    runs := '{}';
    FOR i IN 1..3 LOOP
      t0 := clock_timestamp(); EXECUTE q.sql INTO n;
      runs := runs || round(extract(epoch FROM clock_timestamp() - t0) * 1000, 1);
    END LOOP;
    INSERT INTO bench VALUES (q.name, runs);
  END LOOP;
END $$;
RESET ROLE;
\pset footer off
SELECT name, ms[1] AS first, (SELECT percentile_cont(0.5) WITHIN GROUP (ORDER BY x) FROM unnest(ms) x) AS median FROM bench;
