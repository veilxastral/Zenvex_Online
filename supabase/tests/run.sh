#!/usr/bin/env bash
# Göçleri boş bir veritabanında sırayla uygular ve sunucu kurallarını dener (canlı sunucuya dokunmaz).
# Kullanım: PGHOST=localhost PGUSER=postgres PGPASSWORD=… bash supabase/tests/run.sh   (zx_test adlı veritabanı yeniden kurulur)
set -euo pipefail
cd "$(dirname "$0")/.."
DB=zx_test
q() { psql -X -q -v ON_ERROR_STOP=1 -d "$1" "${@:2}"; }
q postgres -c "drop database if exists $DB" -c "create database $DB"
q $DB <<'SQL'
do $$ declare r text; begin foreach r in array array['anon', 'authenticated', 'service_role'] loop
  if not exists (select 1 from pg_roles where rolname = r) then execute 'create role ' || r; end if; end loop; end $$;
create schema extensions; create schema storage;
create table storage.buckets (id text primary key, name text, public boolean, file_size_limit bigint, allowed_mime_types text[]);
create table storage.objects (id uuid, bucket_id text, name text, owner uuid, created_at timestamptz);
SQL
for f in migrations/*.sql; do
  echo "göç: $(basename "$f")"
  PGOPTIONS='-c client_min_messages=warning' q $DB -1 -f "$f"
done
# göçler iki kez uygulanınca da bozulmamalı (son göçler)
PGOPTIONS='-c client_min_messages=warning' q $DB -1 -f migrations/20261222_seasons_2027.sql -f migrations/20261224_clan_quests.sql
for f in tests/*_test.sql; do
  t=$(basename "$f" _test.sql)
  echo "== $t"
  { echo 'begin;'; cat tests/00_helpers.sql "tests/${t}_test.sql"; echo 'rollback;'; } | q $DB -f - 2>&1 | sed 's/^psql:[^ ]* NOTICE: */  /'
done
echo "Hepsi geçti."
