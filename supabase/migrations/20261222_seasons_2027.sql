-- 2027 takvimi: 12 aylık sezon (her ayın 1'i 00:00 İstanbul) ve 3 ayda bir etkinlik (yılda 4).
--  - Sezon kendiliğinden değişir: _zx_season() saati geleni seçer. Kademe eşikleri, ödüller ve kaplamalar istemcide
--    rust/zenvex_core/src/seasons.rs içindedir; oradaki sql_matches testi bu dosyayla aynı olduğunu denetler.
--  - Etkinlikler kendiliğinden başlar ve biter: _zx_calendar_tick() oturum açılınca ve etkinlik ekranında çalışır (cron yok).
--  - 1. sezon 4 Ocak yerine 1 Ocak 00:00'da biter (ayın ilk günüyle hizalanır).
--  - Bilet ödülü yalnız kaydın sezonu sunucudaki sezonsa verilir (eski sezonun XP'siyle yeni sezonun ödülü alınamaz).

alter table public.seasons add column if not exists announced boolean not null default false;
alter table public.seasons add column if not exists warned boolean not null default false;

insert into public.seasons (id, name, starts_at, ends_at) values
  (2, 'Sezon 2: Buz Kıran', '2027-01-01 00:00+03', '2027-02-01 00:00+03'),
  (3, 'Sezon 3: Kurt Kışı', '2027-02-01 00:00+03', '2027-03-01 00:00+03'),
  (4, 'Sezon 4: Zehir Baharı', '2027-03-01 00:00+03', '2027-04-01 00:00+03'),
  (5, 'Sezon 5: Küllerin Uyanışı', '2027-04-01 00:00+03', '2027-05-01 00:00+03'),
  (6, 'Sezon 6: Demir Yağmuru', '2027-05-01 00:00+03', '2027-06-01 00:00+03'),
  (7, 'Sezon 7: Çöl Fırtınası', '2027-06-01 00:00+03', '2027-07-01 00:00+03'),
  (8, 'Sezon 8: Kızgın Asfalt', '2027-07-01 00:00+03', '2027-08-01 00:00+03'),
  (9, 'Sezon 9: Titanların Gazabı', '2027-08-01 00:00+03', '2027-09-01 00:00+03'),
  (10, 'Sezon 10: Hurda Krallığı', '2027-09-01 00:00+03', '2027-10-01 00:00+03'),
  (11, 'Sezon 11: Karanlık Hasat', '2027-10-01 00:00+03', '2027-11-01 00:00+03'),
  (12, 'Sezon 12: Kara Bataklık', '2027-11-01 00:00+03', '2027-12-01 00:00+03'),
  (13, 'Sezon 13: Son Gece', '2027-12-01 00:00+03', '2028-01-01 00:00+03')
on conflict (id) do update set name = excluded.name, starts_at = excluded.starts_at, ends_at = excluded.ends_at;
update public.seasons set ends_at = '2027-01-01 00:00+03', announced = true where id = 1;

create or replace function public._zx_season() returns public.seasons
language sql stable security definer set search_path = public as $$
  select * from public.seasons where starts_at <= now() and ends_at > now() order by starts_at desc limit 1
$$;
revoke all on function public._zx_season() from public, anon, authenticated;

-- ------------------------------------------------------------------ bilet
-- 1. sezon 80.000 XP (iki aydan uzundu), aylık sezonlar 50.000 XP
create or replace function public._zx_pass_xp_for(p_season integer, p_tier integer) returns integer
language sql immutable set search_path = public as $$
  select case when p_season <= 1
    then least(p_tier, 10) * 1000 + greatest(least(p_tier, 20) - 10, 0) * 2000 + greatest(least(p_tier, 30) - 20, 0) * 5000
    else least(p_tier, 10) * 1000 + greatest(least(p_tier, 20) - 10, 0) * 1500 + greatest(least(p_tier, 30) - 20, 0) * 2500 end
$$;

create or replace function public._zx_pass_gems(p_tier integer, p_premium boolean) returns integer
language sql immutable set search_path = public as $$
  select case when p_premium then
    case p_tier when 3 then 40 when 7 then 60 when 11 then 80 when 14 then 90 when 17 then 100
                when 21 then 120 when 24 then 130 when 27 then 140 when 29 then 140 when 30 then 200 else 0 end
  else
    case p_tier when 5 then 15 when 10 then 25 when 15 then 30 when 20 then 35 when 25 then 45 else 0 end
  end
$$;

-- aylık sezonların kendi kaplamaları (premium): 19. kademe araç, 25. kademe karakter
create or replace function public._zx_pass_skin(p_season integer, p_tier integer, p_premium boolean) returns text
language sql immutable set search_path = public as $$
  select case when p_premium and p_season between 2 and 13 then
    case p_tier when 19 then 'vs_s' || lpad(p_season::text, 2, '0') when 25 then 'sk_s' || lpad(p_season::text, 2, '0') end end
$$;

create or replace function public.zx_pass_claim(p_id bigint, p_key text, p_sid uuid, p_tier integer, p_premium boolean)
returns jsonb language plpgsql security definer set search_path = public as $$
declare a public.accounts := public._zx_auth(p_id, p_key); s public.sessions; se public.seasons := public._zx_season();
        d jsonb; g int := public._zx_pass_gems(p_tier, p_premium); sk text; ds int;
begin
  perform public._zx_maint_check(a);
  s := public._zx_session(a, p_sid);
  if se.id is null then raise exception 'Şu an açık bir sezon yok'; end if;
  sk := public._zx_pass_skin(se.id, p_tier, p_premium);
  if g <= 0 and sk is null then raise exception 'Bu kademede elmas yok'; end if;
  select data::jsonb into d from public.characters where account_id = a.id and server = s.server;
  -- kayıt hâlâ önceki sezonda: o XP bu sezonun ödülünü açmaz
  ds := coalesce((d #>> '{pass,season}')::int, 0);
  if ds <> se.id and not (ds = 0 and se.id = 1) then raise exception 'Yeni sezon başladı, oyuna yeniden gir'; end if;
  if coalesce((d #>> '{pass,xp}')::int, 0) < public._zx_pass_xp_for(se.id, p_tier) then raise exception 'Bu kademeye henüz ulaşmadın'; end if;
  if p_premium and not exists (select 1 from public.pass_owned where account_id = a.id and server = s.server and season = se.id) then
    raise exception 'Bu ödül için Sezon Bileti gerekli';
  end if;
  begin
    insert into public.pass_claims (account_id, server, season, tier, premium, gems) values (a.id, s.server, se.id, p_tier, p_premium, g);
  exception when unique_violation then raise exception 'Zaten alındı';
  end;
  if g > 0 then insert into public.grants (account_id, gems, note) values (a.id, g, 'sezon bileti kademe ' || p_tier); end if;
  if sk is not null then insert into public.skins_owned (account_id, skin) values (a.id, sk) on conflict do nothing; end if;
  return jsonb_strip_nulls(jsonb_build_object('ok', true, 'gems', g, 'skin', sk));
end $$;
grant execute on function public.zx_pass_claim(bigint, text, uuid, integer, boolean) to anon, authenticated;

-- profil çerçevesi: alınan her sezon biletinin çerçevesi kalıcıdır
create or replace function public._zx_frames(p bigint) returns jsonb
language sql stable security definer set search_path = public as $$
  select to_jsonb(array_remove(array[
    case when public._zx_level(p) >= 10 then 'lv10' end,
    case when public._zx_level(p) >= 25 then 'lv25' end,
    case when public._zx_level(p) >= 50 then 'lv50' end,
    case when exists (select 1 from public.account_frames f where f.account_id = p and f.frame = 'blood') then 'blood' end
  ], null) || array(select distinct 'season' || o.season from public.pass_owned o where o.account_id = p order by 1))
$$;

create or replace function public.zx_profile_set(p_id bigint, p_key text, p_avatar integer, p_frame text)
returns jsonb language plpgsql security definer set search_path = public as $$
declare a public.accounts := public._zx_auth(p_id, p_key); f text := coalesce(p_frame, '');
begin
  if p_avatar < 0 or p_avatar > 63 then raise exception 'Geçersiz fotoğraf'; end if;
  if f <> '' and not (public._zx_frames(a.id) ? f) then
    if f ~ '^season\d{1,3}$' then raise exception 'Sezon #% bileti alınınca açılır', substr(f, 7); end if;
    raise exception '%', case f when 'lv10' then '10. seviyede açılır' when 'lv25' then '25. seviyede açılır' when 'lv50' then '50. seviyede açılır'
      when 'blood' then 'Kanlı Ay etkinliğinde ilk 10''a girince açılır' else 'Bu çerçeve yok' end;
  end if;
  update public.accounts set avatar = p_avatar, frame = left(f, 24) where id = a.id returning * into a;
  return public._zx_profile(a);
end $$;
grant execute on function public.zx_profile_set(bigint, text, integer, text) to anon, authenticated;

-- ------------------------------------------------------------------ etkinlik takvimi
-- active=false, finalized=false, scheduled=true: sırasını bekliyor
alter table public.events add column if not exists scheduled boolean not null default false;
alter table public.events alter column active set default true;
create unique index if not exists events_scheduled_once on public.events (kind, starts_at) where scheduled;

insert into public.events (kind, title, starts_at, ends_at, active, scheduled) values
  ('base_storm', 'Üs Fırtınası', '2027-01-15 00:00+03', '2027-01-29 00:00+03', false, true),
  ('pack_leader', 'Sürü Lideri', '2027-04-15 00:00+03', '2027-04-29 00:00+03', false, true),
  ('titan_hunt', 'Titan Avı', '2027-07-15 00:00+03', '2027-07-29 00:00+03', false, true),
  ('blood_moon', 'Kan Ayı', '2027-10-15 00:00+03', '2027-10-29 00:00+03', false, true)
on conflict (kind, starts_at) where scheduled do nothing;

-- zamanı gelen sezon duyurusu, sezon bitiş uyarısı ve takvimdeki etkinlik. Aynı anda gelen istekler tek duyuru yapar (satır kilidi).
create or replace function public._zx_calendar_tick() returns void
language plpgsql security definer set search_path = public as $$
declare se public.seasons; e public.events;
begin
  -- çoğu çağrıda yapılacak iş yoktur: kilit almadan çık
  if not exists (select 1 from public.seasons where starts_at <= now() and ends_at > now() and (not announced or (not warned and ends_at < now() + interval '3 days')))
     and not exists (select 1 from public.events where scheduled and not active and not finalized and starts_at <= now()) then return; end if;

  update public.seasons set announced = true where not announced and starts_at <= now() and ends_at > now() returning * into se;
  if se.id is not null then
    insert into public.mail (account_id, sender, title, body, kind)
    select id, 'Zenvex', 'Yeni Sezon Başladı', se.name || ' başladı! Yeni bilet ödülleri, sezon görevleri ve sezona özel kaplamalar seni bekliyor.', 'event'
    from public.accounts where deleted_at is null and id <> 0;
  end if;
  se := null;
  update public.seasons set warned = true where not warned and starts_at <= now() and ends_at > now() and ends_at < now() + interval '3 days' returning * into se;
  if se.id is not null then
    insert into public.mail (account_id, sender, title, body, kind)
    select id, 'Zenvex', 'Sezon Bitiyor', se.name || ' 3 gün içinde bitiyor. Sezon Bileti ödüllerini almayı unutma: alınmayan ödüller sezonla birlikte kapanır.', 'event'
    from public.accounts where deleted_at is null and id <> 0;
  end if;

  for e in select * from public.events where scheduled and not active and not finalized and starts_at <= now() order by starts_at for update skip locked loop
    if e.ends_at <= now() + interval '1 day' then
      update public.events set finalized = true where id = e.id;        -- kaçırılmış: başlatma
    elsif not exists (select 1 from public.events where active) then     -- yöneticinin başlattığı sürüyorsa bitmesini bekler
      update public.events set active = true where id = e.id;
      insert into public.mail (account_id, sender, title, body, kind)
      select id, 'Zenvex', 'Yeni Etkinlik: ' || e.title, e.title || ' etkinliği başladı ve ' || ceil(extract(epoch from e.ends_at - now()) / 86400)::int ||
        ' gün sürecek! Sıralamaya gir: ilk 3 sıra efsanevi ödüller, ilk 10 ve ilk 100 elmas kazanır.', 'event'
      from public.accounts where deleted_at is null and id <> 0;
    end if;
  end loop;
end $$;
revoke all on function public._zx_calendar_tick() from public, anon, authenticated;

create or replace function public.zx_event_current() returns jsonb
language plpgsql security definer set search_path = public as $$
declare e public.events; nx public.events;
begin
  perform public._zx_event_finalize(false);
  perform public._zx_calendar_tick();
  select * into e from public.events where active order by id desc limit 1;
  if e.id is null then
    -- sıradaki etkinlik (geri sayım için; eski istemciler yok sayar)
    select * into nx from public.events where scheduled and not finalized and starts_at > now() order by starts_at limit 1;
    return jsonb_strip_nulls(jsonb_build_object('active', false, 'next_kind', nx.kind, 'next_title', nx.title,
      'next_starts', (extract(epoch from nx.starts_at) * 1000)::bigint));
  end if;
  return jsonb_build_object('active', true, 'id', e.id, 'kind', e.kind, 'title', e.title,
    'starts', (extract(epoch from e.starts_at) * 1000)::bigint, 'ends', (extract(epoch from e.ends_at) * 1000)::bigint,
    'players', (select count(*) from public.event_scores where event_id = e.id and score > 0),
    'top', coalesce((select jsonb_agg(jsonb_build_object('name', a.name, 'id', a.id, 'score', s.score) order by s.score desc)
      from (select * from public.event_scores where event_id = e.id and score > 0 order by score desc limit 10) s
      join public.accounts a on a.id = s.account_id), '[]'::jsonb));
end $$;
grant execute on function public.zx_event_current() to anon, authenticated;

create or replace function public.zx_pass_state(p_id bigint, p_key text, p_sid uuid) returns jsonb
language plpgsql security definer set search_path = public as $$
declare a public.accounts := public._zx_auth(p_id, p_key); s public.sessions; se public.seasons; o public.pass_owned;
begin
  s := public._zx_session(a, p_sid);
  perform public._zx_calendar_tick();
  se := public._zx_season();
  select * into o from public.pass_owned where account_id = a.id and server = s.server and season = se.id;
  return jsonb_build_object('season', coalesce(se.id, 0), 'name', se.name,
    'ends', (extract(epoch from se.ends_at) * 1000)::bigint, 'now', (extract(epoch from now()) * 1000)::bigint,
    'normal', o.account_id is not null, 'elite', coalesce(o.elite, false));
end $$;
grant execute on function public.zx_pass_state(bigint, text, uuid) to anon, authenticated;

-- arka plan bildirimi de takvimi işletir (kimse oyuna girmese bile etkinlik ve sezon duyurusu zamanında gider)
create or replace function public.zx_notify(p_id bigint, p_key text, p_since bigint) returns jsonb
language plpgsql security definer set search_path = public as $$
declare a public.accounts := public._zx_auth(p_id, p_key); since timestamptz := to_timestamp(greatest(p_since, 0) / 1000.0);
begin
  perform public._zx_calendar_tick();
  return jsonb_build_object(
    'now', (extract(epoch from now()) * 1000)::bigint,
    'mails', coalesce((select jsonb_agg(jsonb_build_object('id', m.id, 'title', m.title, 'sender', m.sender, 'kind', m.kind,
                 'gems', m.gems, 'gold', m.gold, 'items', coalesce(jsonb_array_length(m.items), 0)) order by m.id desc)
               from (select * from public.mail where account_id = a.id and not deleted and created_at > since order by id desc limit 5) m), '[]'::jsonb),
    'dms', coalesce((select jsonb_agg(jsonb_build_object('from', x.name, 'text', left(x.text, 80), 'n', x.n)) from (
               select f.name, (array_agg(d.text order by d.id desc))[1] as text, count(*) as n
               from public.dm d join public.accounts f on f.id = d.from_id
               where d.to_id = a.id and not d.read and d.created_at > since group by f.name limit 5) x), '[]'::jsonb),
    'event', (select jsonb_build_object('title', e.title, 'kind', e.kind, 'ends', (extract(epoch from e.ends_at) * 1000)::bigint)
              from public.events e where e.active and e.starts_at > since and e.starts_at <= now() order by e.starts_at desc limit 1),
    'friends', (select count(*) from public.friends f where f.b = a.id and not f.accepted and not f.removed and f.created_at > since),
    'invites', (select count(*) from public.clan_invites i where i.account_id = a.id and i.created_at > since));
end $$;
grant execute on function public.zx_notify(bigint, text, bigint) to anon, authenticated;

-- posta metinleri çeviri kataloğuna bu satırlardan girer (tools/i18n/extract.py)
-- i18n: Yeni Sezon Başladı
-- i18n: {0} başladı! Yeni bilet ödülleri, sezon görevleri ve sezona özel kaplamalar seni bekliyor.
-- i18n: Sezon Bitiyor
-- i18n: {0} 3 gün içinde bitiyor. Sezon Bileti ödüllerini almayı unutma: alınmayan ödüller sezonla birlikte kapanır.
-- i18n: Yeni Etkinlik: {0}
-- i18n: {0} etkinliği başladı ve {1} gün sürecek! Sıralamaya gir: ilk 3 sıra efsanevi ödüller, ilk 10 ve ilk 100 elmas kazanır.
-- i18n: Sezon {0}: {1}
