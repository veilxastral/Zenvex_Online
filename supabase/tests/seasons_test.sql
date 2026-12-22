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
