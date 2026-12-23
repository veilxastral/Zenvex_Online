-- Emülatör turunun (Demo.kt) hazır sunucu yanıtları: gerçek sunucu işlevleri, uydurma oyuncularla. Canlı sunucuya dokunmaz.
-- Kullanım: supabase/tests/run.sh'ten sonra kopya bir veritabanında:
--   psql -d zx_demo -At -f supabase/tests/00_helpers.sql -f tools/demo/canned.sql | tail -1 > android/app/src/debug/assets/demo/canned.json
\set ON_ERROR_STOP 1
\o /dev/null
set client_min_messages = warning;
-- Sezon 2 ve ilk etkinlik "şu an" açık olsun
update public.seasons set starts_at = starts_at - interval '400 days', ends_at = ends_at - interval '400 days' where id = 1;
update public.seasons set starts_at = now() - interval '9 days', ends_at = now() + interval '22 days', announced = true, warned = true where id = 2;
update public.events set starts_at = now() - interval '3 days', ends_at = now() + interval '11 days', active = true where id = 1;
do $$
declare n text; i int := 0; u t.u; c bigint; c2 bigint; ids bigint[] := '{}'; w date := public._zx_week();
begin
  foreach n in array array['Karanlık', 'Bozkurt', 'Gölge', 'Yılmaz', 'Toprak', 'Ayaz', 'Demirhan', 'Poyraz', 'Kuzgun', 'Mira'] loop
    i := i + 1; perform t.new(n);
    ids := ids || (select id from t.u where name = n);
    update public.accounts set avatar = 1 + (i % 6), frame = (array['', 'lv25', 'season2', 'lv10', ''])[1 + i % 5] where name = n;
    insert into public.characters (account_id, server, level, kills, xp_total, play_seconds, titan_kills, soldier_kills, base_caps, dog_kills, crafted, pvp_kills, data)
    values (ids[i], 'n1', 48 - i * 4, 9200 - i * 740, 900000 - i * 61000, 400000 - i * 21000, 40 - i * 3, 310 - i * 22, 24 - i * 2, 90 - i * 7, 260 - i * 19, 33 - i * 3, '{}')
    on conflict (account_id, server) do update set level = excluded.level, kills = excluded.kills, xp_total = excluded.xp_total, play_seconds = excluded.play_seconds,
      titan_kills = excluded.titan_kills, soldier_kills = excluded.soldier_kills, base_caps = excluded.base_caps, dog_kills = excluded.dog_kills, crafted = excluded.crafted, pvp_kills = excluded.pvp_kills;
    insert into public.event_scores (event_id, account_id, score) values (1, ids[i], 5200 - i * 430);
  end loop;
  select * into u from t.u where name = 'Karanlık';
  perform public.zx_clan_create(u.id, u.key, 'Gece Nöbeti', 0); select clan_id into c from public.accounts where id = u.id;
  select * into u from t.u where name = 'Demirhan';
  perform public.zx_clan_create(u.id, u.key, 'Kurt Sürüsü', 3); select clan_id into c2 from public.accounts where id = u.id;
  update public.accounts set clan_id = c, clan_rank = case when id = ids[2] then 2 else 0 end, clan_joined_at = now() where id = any (ids[2:5]);
  update public.accounts set clan_id = c2, clan_joined_at = now() where id = any (ids[8:9]);
  insert into public.clan_xp (clan_id, account_id, week, xp, kills) select c, x, w, 21000 - 3000 * o, 420 - 50 * o from unnest(ids[1:5]) with ordinality q(x, o)
    on conflict do nothing;
  update public.clans set level = 6, xp_total = 182000, gold = 48250, boosts = '{"dmg":3,"xp":2,"speed":1}', motto = 'Gün doğana kadar buradayız' where id = c;
  update public.clans set level = 4, xp_total = 74000 where id = c2;
  insert into public.clan_depot (clan_id, item, n) values (c, 'medkit', 12), (c, 'wood', 340), (c, 'potion_heal', 8) on conflict do nothing;
  insert into public.friends (a, b, accepted) values (least(ids[1], ids[2]), greatest(ids[1], ids[2]), true), (least(ids[1], ids[3]), greatest(ids[1], ids[3]), true), (ids[10], ids[1], false);
  insert into public.chat (server, account_id, name, clan, text) values
    ('n1', ids[2], 'Bozkurt', 'Gece Nöbeti', 'Üs Fırtınası başladı, limana gelen var mı?'), ('n1', ids[7], 'Demirhan', 'Kurt Sürüsü', 'Geliyorum, 5 dakika'),
    ('n1', ids[3], 'Gölge', 'Gece Nöbeti', 'Yanık Orman''da Titan çıktı'), ('n1', ids[10], 'Mira', null, 'Katana takas eden var mı?'), ('n1', ids[1], 'Karanlık', 'Gece Nöbeti', 'Klan deposuna iksir bıraktım');
  insert into public.mail (account_id, sender, title, body, gold, gems, items) values
    (ids[1], 'Sistem', 'Hoş Geldin', 'İyi oyunlar!', 500, 10, '[{"id":"medkit","n":3}]'), (ids[1], 'Klan', 'Haftalık klan ödülü', '', 2000, 0, '[]');
  update public.accounts set title_kind = 'level' where id = ids[1];
end $$;
select public.zx_board('level');
\o
with u as (select * from t.u where name = 'Karanlık'), a as (select * from public.accounts where name = 'Karanlık')
select jsonb_build_object('at', (extract(epoch from now()) * 1000)::bigint, 'id', u.id, 'fn', jsonb_build_object(
  'zx_status', public.zx_status(''), 'zx_servers', public.zx_servers(), 'zx_login', public.zx_login(u.id, u.key) - 'photo',
  'zx_pass_state', public.zx_pass_state(u.id, u.key, u.sid), 'zx_store_state', public.zx_store_state(u.id, u.key, 'n1', 25),
  'zx_event_current', public.zx_event_current(), 'zx_event_board', public.zx_event_board(u.id, u.key), 'zx_mail_list', public.zx_mail_list(u.id, u.key),
  'zx_clans', public.zx_clans(), 'zx_clan_info', public.zx_clan_info(a.clan_id), 'zx_clan_invites', '[]'::jsonb, 'zx_clan_members', public.zx_clan_members(a.clan_id),
  'zx_clan_ranking', public.zx_clan_ranking('level'), 'zx_board', public.zx_board('level'), 'zx_board_me', public.zx_board_me(u.id, u.key, 'level'),
  'zx_board_next', to_jsonb(public.zx_board_next('level')), 'zx_top2', public.zx_top2('level'), 'zx_profile_view', public.zx_profile_view('Karanlık'),
  'zx_chat_recent', public.zx_chat_recent('n1'), 'zx_friends', public.zx_friends(u.id, u.key), 'zx_vehicle_orders', '[]'::jsonb,
  'zx_consent_state', public.zx_consent_state(u.id, u.key) || '{"terms":99}', 'zx_photos', '[]'::jsonb, 'zx_actions_pull', '[]'::jsonb)) from u, a;
