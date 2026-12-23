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
