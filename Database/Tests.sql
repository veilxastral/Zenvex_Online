-- Sunucu kurallarının denemesi (Tools/Local_Backend.py test). Her bölüm kendi işleminde çalışır ve geri alınır.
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

\echo == clan
begin;
-- 20261224_clan_quests: ekranda yazan haftalık klan ödülleri gerçekten ve bir kez verilir
do $$
declare u t.u; c bigint; i int; w date := public._zx_week(); xp0 bigint; b bigint;
begin
  perform t.new('Lider');
  select * into u from t.u where name = 'Lider';
  perform public.zx_clan_create(u.id, u.key, 'Görevli Klan', 0);
  select clan_id into c from public.accounts where id = u.id;
  insert into public.clan_xp (clan_id, account_id, week, xp, kills) values (c, u.id, w, 100, 999);
  perform t.ok(not exists (select 1 from public.clan_quest_paid where clan_id = c), 'hedeften önce ödül yok');
  select xp_total into xp0 from public.clans where id = c;
  update public.clan_xp set kills = 1000 where clan_id = c;
  perform t.ok((select xp_total from public.clans where id = c) = xp0 + 5000, '1000 zombi: 5.000 klan XP');
  update public.clan_xp set kills = 1500 where clan_id = c;
  perform t.ok((select xp_total from public.clans where id = c) = xp0 + 5000, 'aynı hafta ikinci kez verilmez');
  update public.clan_xp set xp = 50000 where clan_id = c;
  perform t.ok((select gold from public.clans where id = c) = 2000, '50.000 XP: depoya 2.000 altın');
  for i in 1..9 loop
    perform t.new('Uye' || i);
    select id into b from t.u where name = 'Uye' || i;
    insert into public.clan_xp (clan_id, account_id, week, xp, kills) values (c, b, w, 1, 0);
  end loop;
  perform t.ok((select n from public.clan_depot where clan_id = c and item = 'potion_heal') = 5, '10 aktif üye: depoya 5 Can İksiri');
  insert into public.clan_xp (clan_id, account_id, week, xp, kills) values (c, u.id, w + 7, 10, 1200);
  perform t.ok((select count(*) from public.clan_quest_paid where clan_id = c) = 4, 'yeni haftada yeniden kazanılır');
end $$;
rollback;

\echo == economy
begin;
-- 20261223_economy_fixes: her açığın kapandığı ve dürüst oyuncunun etkilenmediği
do $$
declare r jsonb; u t.u; v t.u; tid bigint; i int; cid bigint; g bigint;
begin
  -- yetkiler
  perform t.ok(not has_function_privilege('anon', 'public.zx_save(bigint,text,text,integer,text)', 'execute'), 'zx_save dışarıya kapalı');
  perform t.ok(not has_function_privilege('anon', 'public.zx_save2(bigint,text,text,integer,text,integer,bigint)', 'execute'), 'zx_save2 dışarıya kapalı');
  perform t.ok(has_function_privilege('anon', 'public.zx_save3(bigint,text,uuid,bigint,text,integer,text,integer,bigint)', 'execute'), 'zx_save3 açık');
  perform t.ok(not exists (select 1 from pg_proc where pronamespace = 'public'::regnamespace and proname like '\_zx\_%' and has_function_privilege('anon', oid, 'execute')), 'iç işlevler dışarıya kapalı');

  -- dürüst oyuncu: ilk kayıt, küçük kazançlar, seviye
  perform t.new('Durust');
  perform t.ok(t.good(t.save('Durust')), 'yeni karakterin ilk kaydı geçer');
  perform t.ok(t.good(t.save('Durust', '{"gold":900}', 2, 12, 300)), 'normal kazanç geçer');
  perform t.pass_time('Durust', 5);
  perform t.ok(t.good(t.save('Durust', '{"gold":9000}', 5, 90, 4000)), 'eşya satışı ve seviye geçer');
  perform t.pass_time('Durust', 20);
  perform t.ok(t.good(t.save('Durust', '{"gold":45000}', 6)), 'dolu çanta satışı geçer (eskiden reddedilirdi)');
  perform t.ok(t.good(t.save('Durust', '{"gems":20}')), 'en üst kartın elmasa dönmesi geçer (eskiden reddedilirdi)');

  -- yeni karakterin ilk kaydı da denetlenir
  perform t.new('Hileci');
  perform t.ok(not t.good(t.save('Hileci', '{"gold":9999999}')), 'ilk kayıtta sahte altın reddedilir');
  perform t.ok(not t.good(t.save('Hileci', '{}', 50)), 'ilk kayıtta sahte seviye reddedilir');
  perform t.ok(t.good(t.save('Hileci')), 'reddedilen oyuncu gerçek kayıtla sürer');
  -- art arda kayıt
  for i in 1..40 loop
    select * into u from t.u where name = 'Hileci';
    r := t.save('Hileci', jsonb_build_object('gold', (u.d ->> 'gold')::bigint + 2900, 'gems', (u.d ->> 'gems')::bigint + 3), least(u.lv + 2, 50));
  end loop;
  select gold, gems into g, i from (select (data::jsonb ->> 'gold')::bigint as gold, (data::jsonb ->> 'gems')::int as gems from public.characters where account_id = u.id) x;
  perform t.ok(g <= 15100 and i <= 60, 'art arda 40 kayıt altın ve elması şişiremez (altın ' || g || ', elmas ' || i || ')');
  perform t.ok((select level from public.characters where account_id = u.id) <= 9, 'art arda kayıt seviyeyi şişiremez');
  -- kaydın içindeki seviye ile bildirilen seviye farklı
  select * into u from t.u where name = 'Hileci';
  update t.u set d = d || '{"level":50}' where name = 'Hileci';
  perform t.ok(not t.good(t.save('Hileci')), 'kaydın içinde gizlenen seviye yakalanır');

  -- ödül bir kez sayılır
  select * into u from t.u where name = 'Durust';
  insert into public.grants (account_id, gems, note) values (u.id, 500, 'test');
  perform t.ok(t.good(t.save('Durust', '{"gems":520}')), 'sunucunun verdiği elmas kayda geçer');
  perform t.ok(not t.good(t.save('Durust', '{"gems":1020}')), 'aynı ödül ikinci kez sayılmaz');
  -- yoldaki eski kayıt: ödül verildi, önce ödülsüz kayıt geldi
  insert into public.grants (account_id, gems, note) values (u.id, 300, 'test');
  perform t.ok(t.good(t.save('Durust')) and t.good(t.save('Durust', '{"gems":820}')), 'yoldaki eski kayıt ödülü yakmaz');

  -- sandık: aynı elmasla art arda
  for i in 1..6 loop perform public.zx_crate_open(u.id, u.key, u.sid, 1); end loop;
  perform t.fails(format('select public.zx_crate_open(%s, %L, %L, 1)', u.id, u.key, u.sid), 'Yetersiz elmas', '820 elmasla 6 sandıktan sonrası açılmaz');
  select 820 - 720, coalesce(sum(gold), 0) into i, g from public.grants where account_id = u.id and note like 'elmas sandığı%';
  perform t.ok(t.good(t.save('Durust')), 'harcama kayda yansımadan gelen eski kayıt oyuncuyu geri sarmaz');
  perform t.fails(format('select public.zx_crate_open(%s, %L, %L, 1)', u.id, u.key, u.sid), 'Yetersiz elmas', 'eski kayıt borcu silmez');
  perform t.ok(t.good(t.save('Durust', jsonb_build_object('gems', i, 'gold', 45000 + g))), 'harcama kayda geçer');
  -- hiç düşmeyen istemci
  perform public.zx_mail_claim(u.id, u.key, (select id from public.mail where account_id = u.id and title = 'Hoş geldin!'));
  insert into public.grants (account_id, gems, note) values (u.id, -90, 'test');
  perform t.pass_time('Durust', 2);
  r := t.save('Durust');
  perform t.ok(not t.good(r) and ((r ->> 'rollback')::jsonb ->> 'gems')::int = 10, 'düşülmeyen harcamayı sunucu düşer');
  -- kart açma
  perform t.fails(format('select public.zx_char_pull(%s, %L, %L, 10) from generate_series(1, 5)', u.id, u.key, u.sid), 'Yetersiz altın', 'aynı altınla art arda kart açılamaz');

  -- takas
  perform t.new('Ayse'); perform t.new('Burak');
  perform t.save('Ayse', t.inv(0, 10, 1, 5) || '{"gold":1000}'); perform t.save('Burak', t.inv(2, 4));
  select * into u from t.u where name = 'Ayse'; select * into v from t.u where name = 'Burak';
  tid := public.zx_trade_open(u.id, u.key, u.sid, v.id);
  perform t.fails(format('select t.trade_ready(''Ayse'', %s, ''[{"item":0,"n":10},{"item":0,"n":10}]'', t.inv(1,5))', tid), 'çantanda yok', 'aynı eşya iki satırda iki kez sayılmaz');
  perform t.fails(format('select t.trade_ready(''Ayse'', %s, ''[{"item":0,"n":4}]'', ''{}'')', tid), 'emanete', 'çantadan çıkmayan eşya teklif edilemez');
  perform t.fails(format('select t.trade_ready(''Ayse'', %s, ''[{"item":0,"n":4}]'', t.inv(0,6,1,5) || ''{"gold":90000}'')', tid), 'doğrulanamadı', 'reddedilen kayıtla teklif kilitlenmez');
  perform t.ok(not (select a_ready from public.trades where id = tid), 'teklif açık kaldı');
  perform t.fails(format('select t.trade_ready(''Ayse'', %s, ''[{"item":%s,"n":1}]'', ''{}'')', tid, (select min(idx) from public.game_items where bound)), 'takas edilemez', 'etkinlik ödülü takas edilemez');
  perform t.trade_ready('Ayse', tid, '[{"item":0,"n":3},{"item":0,"n":1},{"item":-1,"n":200}]', t.inv(0, 6, 1, 5) || '{"gold":800}');
  r := t.trade_ready('Burak', tid, '[{"item":2,"n":4}]', t.inv(1, 0));
  perform t.ok(r ->> 'state' = 'done', 'dürüst takas tamamlanır');
  r := public.zx_trade_claim(v.id, v.key, tid);
  perform t.ok(jsonb_array_length(r -> 'items') = 3, 'karşı taraf eşyaları alır');
  perform t.ok(t.good(t.save('Burak', '{"gold":250}')), 'takasla gelen altın kayda geçer');

  -- klan deposu
  perform public.zx_clan_create(u.id, u.key, 'Test Klan', 0);
  perform t.fails(format('select public.zx_clan_deposit(%s, %L, ''coin'', 5000)', u.id, u.key), 'güncelle', 'denetimsiz depo yolu kapalı');
  perform t.fails('select t.deposit(''Ayse'', ''coin'', 5000, ''{"gold":0}'')', 'çantanda yok', 'olmayan altın yatırılamaz');
  perform t.fails('select t.deposit(''Ayse'', ''coin'', 500, ''{}'')', 'emanete', 'kayıttan düşmeyen altın yatırılamaz');
  perform t.deposit('Ayse', 'coin', 500, '{"gold":300}');
  perform t.deposit('Ayse', (select id from public.game_items where idx = 0), 6, t.inv(1, 5));
  select clan_id into cid from public.accounts where id = u.id;
  perform t.ok((select gold from public.clans where id = cid) = 500 and (select n from public.clan_depot where clan_id = cid) = 6, 'gerçek altın ve eşya depoya girer');
  perform t.fails('select t.deposit(''Ayse'', ''gem'', 1, ''{}'')', 'takas edilemez', 'elmas yatırılamaz');

  -- devlet üssü: oyunda olmayan alamaz
  update public.characters set level = 12 where account_id = u.id;
  update public.sessions set last_beat = now() - interval '10 minutes' where account_id = u.id;
  perform t.fails(format('select public.zx_base_capture(%s, %L, ''n1'', 3)', u.id, u.key), 'OTURUM', 'oyunda olmayan üs alamaz');
  update public.sessions set last_beat = now() where account_id = u.id;
  perform t.fails(format('select public.zx_base_capture(%s, %L, ''n2'', 3)', u.id, u.key), 'OTURUM', 'başka sunucunun üssü alınamaz');
  perform public.zx_base_capture(u.id, u.key, 'n1', 3);
  perform t.ok((select owner_clan from public.state_bases where server = 'n1' and id = 3) = cid, 'oyundaki oyuncu üs alır');
  update public.characters set level = 1 where account_id = u.id;

  -- klan XP'si art arda kayıtla şişmez
  for i in 1..10 loop select * into u from t.u where name = 'Ayse'; perform t.save('Ayse', '{}', null, u.kills + 300, u.xp + 20000); end loop;
  perform t.ok((select xp_total from public.characters where account_id = u.id) <= 60000 and (select kills from public.characters where account_id = u.id) <= 300, 'öldürme ve XP sıralaması art arda kayıtla şişmez');

  -- yeni hesap sınırı
  perform set_config('request.headers', '{"cf-connecting-ip":"203.0.113.9"}', true);
  for i in 1..15 loop perform public.zx_register('Yeni' || i); end loop;
  perform t.fails('select public.zx_register(''Yeni16'')', 'Çok fazla yeni hesap', 'aynı IP saatte 15 hesaptan fazlasını açamaz');
  perform set_config('request.headers', '', true);
end $$;
rollback;

\echo == seasons
begin;
-- 20261222_seasons_2027: takvim, sezon geçişi, bilet ödülleri, etkinliğin kendiliğinden başlayıp bitmesi
do $$
declare r jsonb; u t.u; i int; n int; n0 int; e public.events; sh interval;
begin
  perform t.ok((select count(*) from public.seasons where id between 2 and 13) = 12, '12 aylık sezon');
  perform t.ok(not exists (select 1 from public.seasons a join public.seasons b on b.id = a.id + 1 where a.ends_at <> b.starts_at), 'sezonlar arasında boşluk yok');
  perform t.ok((select count(*) from public.events where scheduled) = 4, 'yılda 4 etkinlik');
  perform t.ok(not exists (select 1 from public.events where scheduled and public._zx_event_title(kind) <> title), 'etkinlik adları doğru');
  perform t.ok(public._zx_pass_xp_for(1, 30) = 80000 and public._zx_pass_xp_for(2, 30) = 50000 and public._zx_pass_xp_for(2, 10) = 10000, 'kademe eşikleri');

  perform t.new('Sezoncu');
  select * into u from t.u where name = 'Sezoncu';
  perform t.save('Sezoncu', '{"pass":{"xp":60000,"season":1}}');
  insert into public.pass_owned (account_id, server, season) values (u.id, 'n1', 1);
  r := public.zx_pass_claim(u.id, u.key, u.sid, 5, false);
  perform t.ok((r ->> 'gems')::int = 15, '1. sezon ödülü alınır');

  -- takvimi öne çek: 2. sezon bir dakika önce başlamış olsun
  sh := (select starts_at from public.seasons where id = 2) - now() + interval '1 minute';
  update public.seasons set starts_at = starts_at - sh, ends_at = ends_at - sh;
  update public.events set starts_at = starts_at - sh, ends_at = ends_at - sh where scheduled;
  select count(*) into n0 from public.mail where title = 'Yeni Sezon Başladı';
  r := public.zx_pass_state(u.id, u.key, u.sid);
  perform t.ok((r ->> 'season')::int = 2 and not (r ->> 'normal')::boolean, 'sezon kendiliğinden 2 olur, bilet sıfırlanır');
  perform public.zx_pass_state(u.id, u.key, u.sid);
  select count(*) - n0 into n from public.mail where title = 'Yeni Sezon Başladı' and account_id = u.id;
  perform t.ok((select count(*) from public.mail where title = 'Yeni Sezon Başladı' and account_id = u.id) = 1, 'yeni sezon postası bir kez gider');
  perform t.fails(format('select public.zx_pass_claim(%s, %L, %L, 25, false)', u.id, u.key, u.sid), 'Yeni sezon başladı', 'eski sezonun XP''si yeni sezonda ödül açmaz');
  perform t.save('Sezoncu', '{"pass":{"xp":50000,"season":2}}');
  perform t.fails(format('select public.zx_pass_claim(%s, %L, %L, 25, true)', u.id, u.key, u.sid), 'Bileti gerekli', 'eski bilet yeni sezonda geçmez');
  insert into public.pass_owned (account_id, server, season) values (u.id, 'n1', 2);
  perform t.ok(public.zx_pass_claim(u.id, u.key, u.sid, 25, true) ->> 'skin' = 'sk_s02', 'sezon karakter kaplaması verilir');
  perform t.ok(public.zx_pass_claim(u.id, u.key, u.sid, 19, true) ->> 'skin' = 'vs_s02', 'sezon araç kaplaması verilir');
  perform t.ok((public.zx_pass_claim(u.id, u.key, u.sid, 30, true) ->> 'gems')::int = 200, '30. kademenin 200 elması alınır (eskiden hata verirdi)');
  perform t.fails(format('select public.zx_pass_claim(%s, %L, %L, 30, true)', u.id, u.key, u.sid), 'Zaten', 'ödül iki kez alınmaz');
  perform t.ok((select count(*) from public.skins_owned where account_id = u.id) = 2, 'kaplamalar hesaba geçti');
  perform t.ok(public._zx_frames(u.id) ? 'season1' and public._zx_frames(u.id) ? 'season2', 'alınan her biletin çerçevesi açılır');
  perform public.zx_profile_set(u.id, u.key, 1, 'season2');
  perform t.fails(format('select public.zx_profile_set(%s, %L, 1, ''season7'')', u.id, u.key), 'Sezon #7 bileti', 'alınmayan sezonun çerçevesi kapalı');

  -- etkinlik: 14 gün sonra başlar
  r := public.zx_event_current();
  perform t.ok(not (r ->> 'active')::boolean and r ->> 'next_kind' = 'base_storm', 'sıradaki etkinlik gösterilir');
  update public.events set starts_at = starts_at - interval '14 days', ends_at = ends_at - interval '14 days' where scheduled;
  r := public.zx_event_current();
  perform t.ok((r ->> 'active')::boolean and r ->> 'kind' = 'base_storm', 'etkinlik kendiliğinden başlar');
  perform public.zx_event_current();
  perform t.ok((select count(*) from public.mail where account_id = u.id and title = 'Yeni Etkinlik: Üs Fırtınası') = 1, 'etkinlik postası bir kez gider');
  perform t.ok((public.zx_event_score(u.id, u.key, u.sid, 200) ->> 'ok')::boolean, 'puan yazılır');
  update public.events set starts_at = starts_at - interval '14 days', ends_at = ends_at - interval '14 days' where kind = 'base_storm' and scheduled;
  r := public.zx_event_current();
  perform t.ok(not (r ->> 'active')::boolean and r ->> 'next_kind' = 'pack_leader', 'etkinlik kendiliğinden biter, sıradaki görünür');
  perform t.ok((select gems from public.mail where account_id = u.id and title like 'Üs Fırtınası: 1. Sıra%') = 1000, 'birincinin ödülü postaya düşer');
  -- yöneticinin etkinliği sürerken takvimdeki bekler
  insert into public.events (kind, title, ends_at) values ('scavengers', 'Hurdacılar', now() + interval '2 days');
  update public.events set starts_at = now() - interval '1 hour', ends_at = now() + interval '13 days' where kind = 'pack_leader' and scheduled;
  perform t.ok(public.zx_event_current() ->> 'kind' = 'scavengers', 'yöneticinin etkinliği bölünmez');
  perform public._zx_event_finalize(true);
  perform t.ok(public.zx_event_current() ->> 'kind' = 'pack_leader', 'bitince takvimdeki başlar');
  perform t.ok((public.zx_notify(u.id, u.key, 0) -> 'event' ->> 'kind') = 'pack_leader', 'telefon bildirimi etkinliği görür');

  -- sezon bitiş uyarısı ve yılın sonu
  update public.seasons set ends_at = now() + interval '2 days' where id = 2;
  perform public.zx_pass_state(u.id, u.key, u.sid); perform public.zx_pass_state(u.id, u.key, u.sid);
  perform t.ok((select count(*) from public.mail where account_id = u.id and title = 'Sezon Bitiyor') = 1, 'bitiş uyarısı bir kez gider');
  update public.seasons set ends_at = now() - interval '1 day', starts_at = least(starts_at, now() - interval '2 days');
  perform t.ok((public.zx_pass_state(u.id, u.key, u.sid) ->> 'season')::int = 0, 'takvim bitince açık sezon yok');
end $$;
rollback;
