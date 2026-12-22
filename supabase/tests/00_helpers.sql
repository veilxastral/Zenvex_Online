-- Test yardımcıları: gerçek istemcinin attığı çağrıların aynısını yapar (imzalı kayıt, oturum).
create schema if not exists t;
create table if not exists t.u (name text primary key, id bigint, key text, sid uuid, secret text, seq bigint default 0, d jsonb, lv int default 1, kills int default 0, xp bigint default 0);
create or replace function t.ok(c boolean, m text) returns void language plpgsql as $$ begin
  if c is distinct from true then raise exception 'TEST KALDI: %', m; end if; raise notice 'geçti: %', m; end $$;
create or replace function t.fails(q text, pat text, m text) returns void language plpgsql as $$
declare hata text; begin
  begin execute q; exception when others then hata := sqlerrm; end;
  if hata is null then raise exception 'TEST KALDI (hata bekleniyordu): %', m; end if;
  if hata !~ pat then raise exception 'TEST KALDI: % — beklenen "%", gelen "%"', m, pat, hata; end if;
  raise notice 'geçti: %', m; end $$;
create or replace function t.new(n text) returns void language plpgsql as $$
declare r jsonb; begin
  r := public.zx_register(n);
  insert into t.u (name, id, key, d) values (n, (r ->> 'id')::bigint, r ->> 'key',
    '{"level":1,"gold":50,"gems":0,"xp":0,"play_time":0,"inv":{"slots":[]},"chests":[],"pass":{"xp":0,"season":0},"char_cards":[1,0,0,0]}');
  insert into public.sessions (account_id, sid, secret, server) values ((r ->> 'id')::bigint, gen_random_uuid(), encode(extensions.gen_random_bytes(16), 'hex'), 'n1');
  update t.u set sid = s.sid, secret = s.secret from public.sessions s where s.account_id = u.id and u.name = n;
end $$;
-- kayıt: verilen alanları değiştirip imzalar; dönen yanıt sunucununki
create or replace function t.save(n text, ch jsonb default '{}', lv int default null, kills int default null, xp bigint default null) returns jsonb language plpgsql as $$
declare u t.u; nd jsonb; r jsonb; begin
  update t.u set seq = seq + 1 where name = n returning * into u;
  nd := u.d || ch; if lv is not null then nd := nd || jsonb_build_object('level', lv); end if;
  r := public.zx_save3(u.id, u.key, u.sid, u.seq, encode(extensions.hmac(u.seq || ':' || nd::text, u.secret, 'sha256'), 'hex'),
    coalesce(lv, u.lv), nd::text, coalesce(kills, u.kills), coalesce(xp, u.xp));
  if coalesce((r ->> 'ok')::boolean, true) then update t.u x set d = nd, lv = coalesce(save.lv, x.lv), kills = coalesce(save.kills, x.kills), xp = coalesce(save.xp, x.xp) where x.name = n;
  elsif r ->> 'rollback' <> '' then update t.u x set d = (r ->> 'rollback')::jsonb where x.name = n; end if;
  return r; end $$;
create or replace function t.good(r jsonb) returns boolean language sql as $$ select coalesce((r ->> 'ok')::boolean, true) $$;
create or replace function t.inv(variadic p int[]) returns jsonb language sql as $$   -- (eşya, adet) çiftleri
  select jsonb_build_object('inv', jsonb_build_object('slots', coalesce((select jsonb_agg(jsonb_build_object('item', p[i], 'count', p[i + 1], 'dur', 1000)) from generate_series(1, array_length(p, 1), 2) i), '[]'))) $$;
-- zamanı ileri sar (dakika): defter ve kayıt saatleri geri alınır
create or replace function t.pass_time(n text, m int) returns void language plpgsql as $$
declare i bigint := (select id from t.u where name = n); d interval := make_interval(mins => m); begin
  update public.save_ledger set at = at - d, c_at = c_at - d where account_id = i;
  update public.characters set updated_at = updated_at - d where account_id = i;
  update public.grants set created_at = created_at - d where account_id = i;
end $$;
create or replace function t.trade_ready(n text, tid bigint, items jsonb, nd jsonb, expect jsonb default null) returns jsonb language plpgsql as $$
declare u t.u; r jsonb; begin
  update t.u set seq = seq + 1 where name = n returning * into u; nd := u.d || nd;
  r := public.zx_trade_ready(u.id, u.key, u.sid, tid, items, u.seq, encode(extensions.hmac(u.seq || ':' || nd::text, u.secret, 'sha256'), 'hex'), u.lv, nd::text, u.kills, u.xp, expect);
  update t.u set d = nd where name = n; return r; end $$;
create or replace function t.deposit(n text, item text, k int, nd jsonb) returns jsonb language plpgsql as $$
declare u t.u; r jsonb; begin
  update t.u set seq = seq + 1 where name = n returning * into u; nd := u.d || nd;
  r := public.zx_clan_deposit2(u.id, u.key, u.sid, item, k, u.seq, encode(extensions.hmac(u.seq || ':' || nd::text, u.secret, 'sha256'), 'hex'), u.lv, nd::text, u.kills, u.xp);
  update t.u set d = nd where name = n; return r; end $$;
