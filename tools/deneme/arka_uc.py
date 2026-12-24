#!/usr/bin/env python3
"""Deneme arka ucu: canlı sunucuya hiç dokunmadan oyunu uçtan uca oynatmak için Supabase'in yerine geçer.

  python3 tools/deneme/arka_uc.py kur            boş veritabanı (zx_oyna) + depodaki bütün göçler + deneme ayarları
  python3 tools/deneme/arka_uc.py calis [port]   /rest/v1/rpc/<işlev> isteklerini o veritabanına iletir

Yalnız standart kütüphane ve psql kullanır. Bağlantı PGHOST / PGUSER / PGPASSWORD ortam değişkenlerinden gelir.
Hatalar PostgREST gibi döner: {"message": "..."} ve 400. Günlük: istek sayısı, süre ve hatalar (artifacts için).
"""
import json, os, secrets, subprocess, sys, threading, time
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from pathlib import Path

DB = os.environ.get("ZX_DB", "zx_oyna")
ROOT = Path(__file__).resolve().parents[2]

ON_HAZIRLIK = """
do $$ declare r text; begin foreach r in array array['anon', 'authenticated', 'service_role'] loop
  if not exists (select 1 from pg_roles where rolname = r) then execute 'create role ' || r; end if; end loop; end $$;
create schema extensions; create schema storage;
create table storage.buckets (id text primary key, name text, public boolean, file_size_limit bigint, allowed_mime_types text[]);
create table storage.objects (id uuid, bucket_id text, name text, owner uuid, created_at timestamptz);
"""

# PostgREST'in yaptığı: adlandırılmış argümanlar, türe çevirme, izin (anon) ve sonuç gövdesi
KOPRU = r"""
create schema if not exists deneme;
create or replace function deneme.rpc(fn text, a jsonb, rol text) returns text language plpgsql as $$
declare p record; q text := ''; i int; ad text; r text; ret text;
begin
  select o.oid, o.proname, o.proargnames, o.proargtypes::oid[] t, o.pronargs, o.pronargdefaults, o.prorettype, o.proretset
    into p from pg_proc o join pg_namespace n on n.oid = o.pronamespace
    where n.nspname = 'public' and o.proname = fn
      and (select count(*) from jsonb_object_keys(a) k where not k = any(coalesce(o.proargnames[1:o.pronargs], '{}'))) = 0
      and (select count(*) from unnest(o.proargnames[1:o.pronargs - o.pronargdefaults]) z where not a ? z) = 0
    order by o.pronargs limit 1;
  if p.oid is null then raise exception 'PGRST202 %', fn using errcode = 'P0404'; end if;
  if not has_function_privilege(rol, p.oid, 'execute') then raise exception 'permission denied for function %', fn using errcode = '42501'; end if;
  for i in 1..p.pronargs loop
    ad := p.proargnames[i];
    if a ? ad then
      q := q || case when q = '' then '' else ', ' end || format('%I := ', ad)
        || case when p.t[i - 1] in ('json'::regtype, 'jsonb'::regtype) then format('($1->%L)::%s', ad, p.t[i - 1]::regtype)
                when (p.t[i - 1]::regtype)::text like '%[]' then format('(select array_agg(x)::%s from jsonb_array_elements_text($1->%L) x)', p.t[i - 1]::regtype, ad)
                else format('($1->>%L)::%s', ad, p.t[i - 1]::regtype) end;
    end if;
  end loop;
  if p.prorettype = 'void'::regtype then
    execute format('select public.%I(%s)', fn, q) using a; return '';
  elsif p.proretset then
    execute format('select coalesce(jsonb_agg(to_jsonb(x)), ''[]''::jsonb)::text from public.%I(%s) x', fn, q) into r using a;
  else
    execute format('select to_jsonb(public.%I(%s))::text', fn, q) into r using a;
  end if;
  return coalesce(r, 'null');
end $$;
"""


def psql(sql, db=DB, tek=False):
    c = ["psql", "-X", "-q", "-A", "-t", "-v", "ON_ERROR_STOP=1", "-v", "VERBOSITY=verbose", "-d", db]
    if tek:
        c.append("-1")
    return subprocess.run(c + ["-f", "-"], input=sql, capture_output=True, text=True,
                          env={**os.environ, "PGOPTIONS": "-c client_min_messages=warning"})


def kur():
    for q in (f"drop database if exists {DB} with (force);", f"create database {DB};"):
        r = psql(q, "postgres")
        if r.returncode:
            sys.exit(r.stderr)
    adimlar = [("hazırlık", ON_HAZIRLIK)] + [(f.name, f.read_text()) for f in sorted((ROOT / "supabase/migrations").glob("*.sql"))]
    ek = ROOT / "tools/deneme/ayar.sql"
    adimlar += [("köprü", KOPRU), ("deneme ayarları", ek.read_text() if ek.exists() else "select 1;")]
    for ad, sql in adimlar:
        r = psql(sql, tek=True)
        if r.returncode:
            sys.exit(f"{ad}: {r.stderr}")
    print(f"{DB} kuruldu ({len(adimlar)} adım)")


SAYAC, KILIT = {}, threading.Lock()


class Uc(BaseHTTPRequestHandler):
    protocol_version = "HTTP/1.1"

    def yaz(self, kod, govde):
        b = govde.encode()
        self.send_response(kod)
        self.send_header("content-type", "application/json; charset=utf-8")
        self.send_header("content-length", str(len(b)))
        self.end_headers()
        self.wfile.write(b)

    def do_GET(self):
        with KILIT:
            self.yaz(200, json.dumps(SAYAC, ensure_ascii=False))

    def do_POST(self):
        govde = self.rfile.read(int(self.headers.get("content-length") or 0)).decode() or "{}"
        yol = self.path.split("?")[0]
        if yol == "/deneme/hazirla":
            # yalnız deneme: karakterin kaydını verilen alanlarla değiştirir ({"ad":..., "kayit": {...}, "eq": {...}})
            et = "$h" + secrets.token_hex(6) + "$"
            r = psql(f"with g as (select {et}{govde}{et}::jsonb j) update public.characters c set "
                     "level = coalesce((g.j->'kayit'->>'level')::int, c.level), "
                     "data = ((c.data::jsonb || (g.j->'kayit')) || jsonb_build_object('eq', (c.data::jsonb->'eq') || coalesce(g.j->'eq', '{}'::jsonb)))::text "
                     "from g, public.accounts a where a.id = c.account_id and a.name = g.j->>'ad' and c.data ~ '^\\s*\\{' returning c.account_id;")
            tamam = r.returncode == 0 and r.stdout.strip() != ""
            if not tamam:
                print("HATA hazirla:", r.stderr[:300], flush=True)
            return self.yaz(200 if tamam else 400, json.dumps({"ok": tamam}))
        if not yol.startswith("/rest/v1/rpc/"):
            return self.yaz(404, json.dumps({"error": "Deneme arka ucunda bu işlev yok"}, ensure_ascii=False))
        fn = yol.rsplit("/", 1)[1]
        t0 = time.time()
        rol = "service_role" if self.headers.get("apikey") == "deneme-servis" else "anon"
        et = "$z" + secrets.token_hex(6) + "$"
        r = psql(f"select deneme.rpc({et}{fn}{et}, {et}{govde}{et}::jsonb, '{rol}');")
        ms = (time.time() - t0) * 1000
        hata = None
        if r.returncode:
            s = r.stderr.split("ERROR:", 1)[-1].strip().split("\n")[0]
            kod, _, hata = s.partition(": ")
            hata = hata or s
        with KILIT:
            c = SAYAC.setdefault(fn, {"n": 0, "hata": 0, "ms": 0.0, "enCok": 0.0, "gelen": 0, "giden": 0})
            c["n"] += 1; c["ms"] += ms; c["enCok"] = max(c["enCok"], ms); c["gelen"] += len(govde); c["giden"] += len(r.stdout)
            if hata:
                c["hata"] += 1
        if hata:
            print(f"HATA {fn}: {hata}", flush=True)
            return self.yaz(404 if hata.startswith("PGRST202") else 400, json.dumps({"code": kod, "message": hata}, ensure_ascii=False))
        self.yaz(200, r.stdout.strip() or "null")

    def log_message(self, *a):
        pass


if __name__ == "__main__":
    if sys.argv[1:2] == ["kur"]:
        kur()
    elif sys.argv[1:2] == ["calis"]:
        port = int(sys.argv[2]) if len(sys.argv) > 2 else 8000
        print(f"deneme arka ucu :{port}", flush=True)
        ThreadingHTTPServer(("0.0.0.0", port), Uc).serve_forever()
    else:
        sys.exit(__doc__)
