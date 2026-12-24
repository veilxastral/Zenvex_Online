-- Zenvex Online veritabanı: boş bir PostgreSQL / Supabase veritabanına baştan sona bir kez uygulanır.
-- Bölümler yazıldıkları sırayla durur; sonraki bölüm öncekinin işlevlerini yenileyebilir (geçerli olan en sondakidir).

-- ====================================================================================================
-- 2026-10-18 · Zenvex Core
-- ====================================================================================================
-- Zenvex Online — Supabase şeması.
-- Hesap = Zenvex ID + hesap anahtarı (Supabase Auth kullanılmaz; panelde ayar gerekmez).
-- Tablolara doğrudan erişim kapalıdır (RLS açık, politika yok); istemci yalnızca zx_* RPC'lerini çağırır.
-- zenvex-online projesine kuruldu (18.10.2026). Yeni projeye: SQL Editor → bu dosyanın tamamı → Run.

create extension if not exists pgcrypto with schema extensions;

create table public.clans (
  id bigint generated always as identity primary key,
  name text not null unique check (char_length(name) between 3 and 20),
  color int not null default 0,
  owner bigint not null,
  created_at timestamptz not null default now()
);

create table public.accounts (
  id bigint generated always as identity (start with 1000001) primary key,
  key_hash text not null,
  name text not null unique check (char_length(name) between 3 and 16),
  clan_id bigint references public.clans(id) on delete set null,
  created_at timestamptz not null default now(),
  last_seen timestamptz not null default now(),
  key_changed_at timestamptz not null default now(),
  last_chat timestamptz not null default 'epoch'
);

create table public.characters (
  account_id bigint not null references public.accounts(id) on delete cascade,
  server text not null check (server in ('n1','n2','n3','hc')),
  level int not null default 1,
  data text not null default '',
  updated_at timestamptz not null default now(),
  primary key (account_id, server)
);
create index on public.characters (server, updated_at desc);
create index on public.characters (server, level desc);

create table public.chat (
  id bigint generated always as identity primary key,
  server text not null,
  account_id bigint not null references public.accounts(id) on delete cascade,
  name text not null,
  clan text,
  text text not null check (char_length(text) between 1 and 140),
  created_at timestamptz not null default now()
);
create index on public.chat (server, id desc);

create table public.mail (
  id bigint generated always as identity primary key,
  account_id bigint not null references public.accounts(id) on delete cascade,
  sender text not null default 'Sistem',
  title text not null,
  body text not null default '',
  gold int not null default 0,
  items jsonb not null default '[]',
  read boolean not null default false,
  claimed boolean not null default false,
  created_at timestamptz not null default now()
);
create index on public.mail (account_id, id desc);

alter table public.clans enable row level security;
alter table public.accounts enable row level security;
alter table public.characters enable row level security;
alter table public.chat enable row level security;
alter table public.mail enable row level security;

-- ---------------------------------------------------------------- yardımcılar (istemciye kapalı)
create or replace function public._zx_auth(p_id bigint, p_key text) returns public.accounts
language plpgsql security definer set search_path = public, extensions as $$
declare a public.accounts;
begin
  select * into a from public.accounts where id = p_id;
  if a.id is null or a.key_hash <> crypt(p_key, a.key_hash) then
    raise exception 'Hesap kimliği veya anahtar hatalı' using errcode = '28000';
  end if;
  update public.accounts set last_seen = now() where id = p_id;
  return a;
end $$;

create or replace function public._zx_key() returns text
language sql volatile set search_path = public, extensions as $$
  select string_agg(substr('ABCDEFGHJKLMNPQRSTUVWXYZ23456789', (get_byte(b, i) % 32) + 1, 1), '')
  from (select gen_random_bytes(12) b) s, generate_series(0, 11) i
$$;

create or replace function public._zx_profile(a public.accounts) returns jsonb
language sql stable security definer set search_path = public as $$
  select jsonb_build_object(
    'id', a.id, 'name', a.name,
    'clan', (select jsonb_build_object('id', c.id, 'name', c.name, 'color', c.color, 'owner', c.owner = a.id)
             from public.clans c where c.id = a.clan_id),
    'chars', coalesce((select jsonb_object_agg(server, level) from public.characters where account_id = a.id), '{}'::jsonb),
    'unread', (select count(*) from public.mail where account_id = a.id and not read),
    'key_changed_at', a.key_changed_at)
$$;

create or replace function public._zx_name_ok(n text) returns boolean
language sql immutable set search_path = public as $$ select n ~ '^[A-Za-z0-9_ÇçĞğİıÖöŞşÜü.\-]{3,16}$' $$;

revoke all on function public._zx_auth(bigint, text) from public, anon, authenticated;
revoke all on function public._zx_key() from public, anon, authenticated;
revoke all on function public._zx_profile(public.accounts) from public, anon, authenticated;
revoke all on function public._zx_name_ok(text) from public, anon, authenticated;

-- ---------------------------------------------------------------- hesap
create or replace function public.zx_register(p_name text) returns jsonb
language plpgsql security definer set search_path = public, extensions as $$
declare k text := public._zx_key(); a public.accounts; n text := trim(p_name);
begin
  if not public._zx_name_ok(n) then raise exception 'İsim 3-16 harf/rakam olmalı'; end if;
  if exists (select 1 from public.accounts where lower(name) = lower(n)) then raise exception 'Bu isim alınmış'; end if;
  insert into public.accounts (key_hash, name) values (crypt(k, gen_salt('bf', 8)), n) returning * into a;
  insert into public.mail (account_id, title, body, gold, items)
  values (a.id, 'Hoş geldin!', 'Zenvex Online''a hoş geldin. Başlangıç hediyen ekte.', 250,
          '[{"id":"bandage","n":5},{"id":"food","n":3}]');
  return jsonb_build_object('key', k) || public._zx_profile(a);
end $$;

create or replace function public.zx_login(p_id bigint, p_key text) returns jsonb
language plpgsql security definer set search_path = public as $$
declare a public.accounts := public._zx_auth(p_id, p_key);
begin
  return public._zx_profile(a);
end $$;

create or replace function public.zx_change_key(p_id bigint, p_key text) returns jsonb
language plpgsql security definer set search_path = public, extensions as $$
declare a public.accounts := public._zx_auth(p_id, p_key); k text := public._zx_key();
begin
  update public.accounts set key_hash = crypt(k, gen_salt('bf', 8)), key_changed_at = now() where id = a.id;
  return jsonb_build_object('key', k);
end $$;

create or replace function public.zx_rename(p_id bigint, p_key text, p_name text) returns jsonb
language plpgsql security definer set search_path = public as $$
declare a public.accounts := public._zx_auth(p_id, p_key); n text := trim(p_name);
begin
  if not public._zx_name_ok(n) then raise exception 'İsim 3-16 harf/rakam olmalı'; end if;
  if exists (select 1 from public.accounts where lower(name) = lower(n) and id <> a.id) then raise exception 'Bu isim alınmış'; end if;
  update public.accounts set name = n where id = a.id returning * into a;
  return public._zx_profile(a);
end $$;

-- ---------------------------------------------------------------- karakter kaydı (sunucu başına)
create or replace function public.zx_save(p_id bigint, p_key text, p_server text, p_level int, p_data text) returns boolean
language plpgsql security definer set search_path = public as $$
declare a public.accounts := public._zx_auth(p_id, p_key);
begin
  if char_length(p_data) > 400000 then raise exception 'Kayıt çok büyük'; end if;
  insert into public.characters (account_id, server, level, data, updated_at)
  values (a.id, p_server, greatest(1, least(p_level, 999)), p_data, now())
  on conflict (account_id, server) do update set level = excluded.level, data = excluded.data, updated_at = now();
  return true;
end $$;

create or replace function public.zx_load(p_id bigint, p_key text, p_server text) returns text
language plpgsql security definer set search_path = public as $$
declare a public.accounts := public._zx_auth(p_id, p_key);
begin
  return (select data from public.characters where account_id = a.id and server = p_server);
end $$;

create or replace function public.zx_servers() returns jsonb
language sql stable security definer set search_path = public as $$
  select coalesce(jsonb_object_agg(server, n), '{}'::jsonb) from (
    select server, count(*) n from public.characters where updated_at > now() - interval '3 minutes' group by server) s
$$;

create or replace function public.zx_top(p_server text) returns jsonb
language sql stable security definer set search_path = public as $$
  select coalesce(jsonb_agg(jsonb_build_object('name', a.name, 'level', c.level, 'clan', cl.name)
         order by c.level desc, c.updated_at), '[]'::jsonb)
  from (select * from public.characters where server = p_server order by level desc, updated_at limit 30) c
  join public.accounts a on a.id = c.account_id left join public.clans cl on cl.id = a.clan_id
$$;

-- ---------------------------------------------------------------- sohbet (geçmiş; canlı akış Realtime yayınıyla)
create or replace function public.zx_chat_post(p_id bigint, p_key text, p_server text, p_text text) returns jsonb
language plpgsql security definer set search_path = public as $$
declare a public.accounts := public._zx_auth(p_id, p_key); t text := left(trim(p_text), 140); r public.chat;
begin
  if t = '' then raise exception 'Boş mesaj'; end if;
  if a.last_chat > now() - interval '1500 milliseconds' then raise exception 'Çok hızlı yazıyorsun'; end if;
  update public.accounts set last_chat = now() where id = a.id;
  insert into public.chat (server, account_id, name, clan, text)
  values (p_server, a.id, a.name, (select name from public.clans where id = a.clan_id), t) returning * into r;
  return jsonb_build_object('id', r.id, 'ts', (extract(epoch from r.created_at) * 1000)::bigint);
end $$;

create or replace function public.zx_chat_recent(p_server text) returns jsonb
language sql stable security definer set search_path = public as $$
  select coalesce(jsonb_agg(jsonb_build_object('id', id, 'u', account_id, 'n', name, 'g', clan, 'm', text,
    'ts', (extract(epoch from created_at) * 1000)::bigint) order by id), '[]'::jsonb)
  from (select * from public.chat where server = p_server order by id desc limit 30) s
$$;

-- ---------------------------------------------------------------- posta
create or replace function public.zx_mail_list(p_id bigint, p_key text) returns jsonb
language plpgsql security definer set search_path = public as $$
declare a public.accounts := public._zx_auth(p_id, p_key); r jsonb;
begin
  select coalesce(jsonb_agg(jsonb_build_object('id', id, 'from', sender, 'title', title, 'body', body, 'gold', gold,
    'items', items, 'read', read, 'claimed', claimed, 'ts', (extract(epoch from created_at) * 1000)::bigint) order by id desc), '[]'::jsonb)
  into r from (select * from public.mail where account_id = a.id order by id desc limit 50) m;
  update public.mail set read = true where account_id = a.id and not read;
  return r;
end $$;

create or replace function public.zx_mail_claim(p_id bigint, p_key text, p_mail bigint) returns jsonb
language plpgsql security definer set search_path = public as $$
declare a public.accounts := public._zx_auth(p_id, p_key); m public.mail;
begin
  update public.mail set claimed = true, read = true
  where id = p_mail and account_id = a.id and not claimed returning * into m;
  if m.id is null then raise exception 'Bu posta zaten alınmış'; end if;
  return jsonb_build_object('gold', m.gold, 'items', m.items);
end $$;

create or replace function public.zx_mail_send(p_id bigint, p_key text, p_to text, p_title text, p_body text) returns boolean
language plpgsql security definer set search_path = public as $$
declare a public.accounts := public._zx_auth(p_id, p_key); t bigint;
begin
  select id into t from public.accounts where lower(name) = lower(trim(p_to));
  if t is null then raise exception 'Oyuncu bulunamadı'; end if;
  if (select count(*) from public.mail where sender = a.name and created_at > now() - interval '1 hour') >= 20 then
    raise exception 'Saatlik posta sınırı doldu'; end if;
  insert into public.mail (account_id, sender, title, body) values (t, a.name, left(p_title, 40), left(p_body, 500));
  return true;
end $$;

-- ---------------------------------------------------------------- klan
create or replace function public.zx_clan_create(p_id bigint, p_key text, p_name text, p_color int) returns jsonb
language plpgsql security definer set search_path = public as $$
declare a public.accounts := public._zx_auth(p_id, p_key); c public.clans;
begin
  if a.clan_id is not null then raise exception 'Önce klanından ayrıl'; end if;
  select * into c from public.clans where lower(name) = lower(trim(p_name));
  if c.id is not null then
    if exists (select 1 from public.accounts where clan_id = c.id) then raise exception 'Bu klan adı alınmış'; end if;
    update public.clans set owner = a.id, color = p_color where id = c.id returning * into c;
  else
    insert into public.clans (name, color, owner) values (trim(p_name), p_color, a.id) returning * into c;
  end if;
  update public.accounts set clan_id = c.id where id = a.id returning * into a;
  return public._zx_profile(a);
end $$;

create or replace function public.zx_clan_join(p_id bigint, p_key text, p_clan bigint) returns jsonb
language plpgsql security definer set search_path = public as $$
declare a public.accounts := public._zx_auth(p_id, p_key);
begin
  if a.clan_id is not null then raise exception 'Önce klanından ayrıl'; end if;
  if not exists (select 1 from public.clans where id = p_clan) then raise exception 'Klan bulunamadı'; end if;
  if (select count(*) from public.accounts where clan_id = p_clan) >= 30 then raise exception 'Klan dolu (30)'; end if;
  update public.accounts set clan_id = p_clan where id = a.id returning * into a;
  return public._zx_profile(a);
end $$;

create or replace function public.zx_clan_leave(p_id bigint, p_key text) returns jsonb
language plpgsql security definer set search_path = public as $$
declare a public.accounts := public._zx_auth(p_id, p_key); c bigint := a.clan_id;
begin
  update public.accounts set clan_id = null where id = a.id returning * into a;
  -- lider ayrılırsa en eski üye lider olur; boş kalan klan listede görünmez, adı yeniden kurulabilir
  if c is not null and (select owner from public.clans where id = c) = a.id then
    update public.clans set owner = coalesce((select id from public.accounts where clan_id = c order by created_at limit 1), 0) where id = c;
  end if;
  return public._zx_profile(a);
end $$;

create or replace function public.zx_clans() returns jsonb
language sql stable security definer set search_path = public as $$
  select coalesce(jsonb_agg(jsonb_build_object('id', c.id, 'name', c.name, 'color', c.color, 'members', c.n) order by c.n desc), '[]'::jsonb)
  from (select c.*, (select count(*) from public.accounts a where a.clan_id = c.id) n from public.clans c) c where c.n > 0
$$;

create or replace function public.zx_clan_members(p_clan bigint) returns jsonb
language sql stable security definer set search_path = public as $$
  select coalesce(jsonb_agg(jsonb_build_object('name', a.name, 'owner', c.owner = a.id,
    'level', (select max(level) from public.characters where account_id = a.id),
    'online', a.last_seen > now() - interval '3 minutes') order by a.last_seen desc), '[]'::jsonb)
  from public.accounts a join public.clans c on c.id = a.clan_id where a.clan_id = p_clan
$$;

-- ====================================================================================================
-- 2026-10-19 · Admin Mail
-- ====================================================================================================
-- Yönetici postası: is_admin bayrağı olan hesap, hile panelinden oyunculara (ya da '*' ile herkese) altın / XP / eşya gönderir.
-- (Uygulandı: zenvex-online, 19.10.2026; yönetici hesabı 1000001)
alter table public.accounts add column if not exists is_admin boolean not null default false;
alter table public.mail add column if not exists xp int not null default 0;

create or replace function public._zx_profile(a public.accounts) returns jsonb
language sql stable security definer set search_path = public as $$
  select jsonb_build_object(
    'id', a.id, 'name', a.name, 'admin', a.is_admin,
    'clan', (select jsonb_build_object('id', c.id, 'name', c.name, 'color', c.color, 'owner', c.owner = a.id)
             from public.clans c where c.id = a.clan_id),
    'chars', coalesce((select jsonb_object_agg(server, level) from public.characters where account_id = a.id), '{}'::jsonb),
    'unread', (select count(*) from public.mail where account_id = a.id and not read),
    'key_changed_at', a.key_changed_at)
$$;
revoke all on function public._zx_profile(public.accounts) from public, anon, authenticated;

create or replace function public.zx_admin_mail(p_id bigint, p_key text, p_to text, p_title text, p_body text,
  p_gold int, p_xp int, p_items jsonb) returns jsonb
language plpgsql security definer set search_path = public as $$
declare a public.accounts := public._zx_auth(p_id, p_key); n int := 0;
begin
  if not a.is_admin then raise exception 'Bu işlem için yönetici yetkisi gerekli'; end if;
  if trim(coalesce(p_to, '')) = '*' then
    insert into public.mail (account_id, sender, title, body, gold, xp, items)
    select id, 'Yönetici', left(p_title, 40), left(p_body, 500), greatest(p_gold, 0), greatest(p_xp, 0), coalesce(p_items, '[]') from public.accounts;
    get diagnostics n = row_count;
  else
    insert into public.mail (account_id, sender, title, body, gold, xp, items)
    select id, 'Yönetici', left(p_title, 40), left(p_body, 500), greatest(p_gold, 0), greatest(p_xp, 0), coalesce(p_items, '[]')
    from public.accounts where lower(name) = lower(trim(p_to));
    get diagnostics n = row_count;
    if n = 0 then raise exception 'Oyuncu bulunamadı'; end if;
  end if;
  return jsonb_build_object('sent', n);
end $$;

create or replace function public.zx_mail_claim(p_id bigint, p_key text, p_mail bigint) returns jsonb
language plpgsql security definer set search_path = public as $$
declare a public.accounts := public._zx_auth(p_id, p_key); m public.mail;
begin
  update public.mail set claimed = true, read = true
  where id = p_mail and account_id = a.id and not claimed returning * into m;
  if m.id is null then raise exception 'Bu posta zaten alınmış'; end if;
  return jsonb_build_object('gold', m.gold, 'xp', m.xp, 'items', m.items);
end $$;

create or replace function public.zx_mail_list(p_id bigint, p_key text) returns jsonb
language plpgsql security definer set search_path = public as $$
declare a public.accounts := public._zx_auth(p_id, p_key); r jsonb;
begin
  select coalesce(jsonb_agg(jsonb_build_object('id', id, 'from', sender, 'title', title, 'body', body, 'gold', gold, 'xp', xp,
    'items', items, 'read', read, 'claimed', claimed, 'ts', (extract(epoch from created_at) * 1000)::bigint) order by id desc), '[]'::jsonb)
  into r from (select * from public.mail where account_id = a.id order by id desc limit 50) m;
  update public.mail set read = true where account_id = a.id and not read;
  return r;
end $$;

-- ====================================================================================================
-- 2026-10-20 · Google Login
-- ====================================================================================================
-- Google ile giriş: hesap Google kimliğine (sub) bağlanır.
-- Bu fonksiyonları yalnızca zx-google edge function'ı (service_role) çağırır; Google ID jetonu orada doğrulanır.
alter table public.accounts add column if not exists google_sub text unique;
alter table public.accounts add column if not exists email text;

-- Google hesabıyla giriş: yoksa yeni Zenvex hesabı açılır (isim Google adından türetilir).
-- Her girişte yeni anahtar üretilir ve istemciye döner (cihaz kimlik + anahtarı saklar).
create or replace function public.zx_google_login(p_sub text, p_email text, p_name text) returns jsonb
language plpgsql security definer set search_path = public, extensions as $$
declare a public.accounts; k text := public._zx_key(); base text; n text; tries int := 0; fresh boolean := false;
begin
  if p_sub is null or char_length(p_sub) < 5 then raise exception 'Geçersiz Google hesabı'; end if;
  select * into a from public.accounts where google_sub = p_sub;
  if a.id is null then
    base := regexp_replace(coalesce(nullif(split_part(coalesce(p_name, ''), ' ', 1), ''), split_part(coalesce(p_email, ''), '@', 1), ''),
                           '[^A-Za-z0-9_ÇçĞğİıÖöŞşÜü]', '', 'g');
    base := left(base, 11);
    if char_length(base) < 3 then base := 'Oyuncu'; end if;
    n := base;
    while exists (select 1 from public.accounts where lower(name) = lower(n)) loop
      tries := tries + 1;
      n := base || (1000 + floor(random() * 9000))::int::text;
      if tries > 30 then raise exception 'İsim üretilemedi'; end if;
    end loop;
    insert into public.accounts (key_hash, name, google_sub, email)
    values (crypt(k, gen_salt('bf', 8)), n, p_sub, p_email) returning * into a;
    insert into public.mail (account_id, title, body, gold, items)
    values (a.id, 'Hoş geldin!', 'Zenvex Online''a hoş geldin. Başlangıç hediyen ekte.', 250,
            '[{"id":"bandage","n":5},{"id":"food","n":3}]');
    fresh := true;
  else
    update public.accounts set key_hash = crypt(k, gen_salt('bf', 8)), key_changed_at = now(), last_seen = now(),
           email = coalesce(p_email, email)
    where id = a.id returning * into a;
  end if;
  return jsonb_build_object('key', k, 'new', fresh) || public._zx_profile(a);
end $$;

-- Var olan (misafir) Zenvex hesabını Google'a bağlar.
create or replace function public.zx_google_link(p_id bigint, p_key text, p_sub text, p_email text) returns jsonb
language plpgsql security definer set search_path = public, extensions as $$
declare a public.accounts := public._zx_auth(p_id, p_key);
begin
  if exists (select 1 from public.accounts where google_sub = p_sub and id <> a.id) then
    raise exception 'Bu Google hesabı başka bir oyuncuya bağlı';
  end if;
  update public.accounts set google_sub = p_sub, email = p_email where id = a.id returning * into a;
  return jsonb_build_object('linked', true) || public._zx_profile(a);
end $$;

revoke all on function public.zx_google_login(text, text, text) from public, anon, authenticated;
revoke all on function public.zx_google_link(bigint, text, text, text) from public, anon, authenticated;
grant execute on function public.zx_google_login(text, text, text) to service_role;
grant execute on function public.zx_google_link(bigint, text, text, text) to service_role;

-- ====================================================================================================
-- 2026-10-21 · Social Clan Admin
-- ====================================================================================================
-- Zenvex Online — profil, klan v2, arkadaşlık + özel mesaj, posta düzeni, yönetici (bakım/ban/VIP), sohbet kuralları.
-- (Uygulandı: zenvex-online, 20.10.2026)
-- Silme yerine "deleted" bayrağı kullanılır (kayıtlar geri alınabilir, posta 30 günde gizlenir).

-- ================================================================ şema
alter table public.accounts add column if not exists avatar int not null default 0;
alter table public.accounts add column if not exists frame text not null default '';
alter table public.accounts add column if not exists vip_until timestamptz;
alter table public.accounts add column if not exists banned_until timestamptz;
alter table public.accounts add column if not exists ban_reason text not null default '';
alter table public.accounts add column if not exists clan_rank smallint not null default 0;      -- 0 Üye, 1 Kıdemli Üye, 2 Yardımcı Lider, 3 Lider
alter table public.accounts add column if not exists clan_muted_until timestamptz;
alter table public.accounts add column if not exists clan_joined_at timestamptz;

alter table public.characters add column if not exists kills int not null default 0;
alter table public.characters add column if not exists xp_total bigint not null default 0;

alter table public.clans add column if not exists level int not null default 1;
alter table public.clans add column if not exists xp_total bigint not null default 0;
alter table public.clans add column if not exists gold bigint not null default 0;
alter table public.clans add column if not exists boosts jsonb not null default '{"dmg":0,"xp":0,"speed":0}';
alter table public.clans add column if not exists officer_send boolean not null default false;
alter table public.clans add column if not exists motto text not null default '';

alter table public.mail add column if not exists gems int not null default 0;
alter table public.mail add column if not exists favorite boolean not null default false;
alter table public.mail add column if not exists deleted boolean not null default false;
alter table public.mail add column if not exists kind text not null default 'reward';             -- reward | event | clan | system

create table if not exists public.clan_xp (
  clan_id bigint not null references public.clans(id) on delete cascade,
  account_id bigint not null references public.accounts(id) on delete cascade,
  week date not null,
  xp bigint not null default 0,
  kills int not null default 0,
  primary key (clan_id, account_id, week)
);
create index if not exists clan_xp_week on public.clan_xp (week, clan_id);

create table if not exists public.clan_depot (
  clan_id bigint not null references public.clans(id) on delete cascade,
  item text not null,
  n int not null default 0 check (n >= 0),
  primary key (clan_id, item)
);

create table if not exists public.clan_invites (
  clan_id bigint not null references public.clans(id) on delete cascade,
  account_id bigint not null references public.accounts(id) on delete cascade,
  by_name text not null,
  created_at timestamptz not null default now(),
  primary key (clan_id, account_id)
);

create table if not exists public.clan_log (
  id bigint generated always as identity primary key,
  clan_id bigint not null references public.clans(id) on delete cascade,
  text text not null,
  created_at timestamptz not null default now()
);
create index if not exists clan_log_clan on public.clan_log (clan_id, id desc);

create table if not exists public.friends (
  a bigint not null references public.accounts(id) on delete cascade,   -- isteği gönderen
  b bigint not null references public.accounts(id) on delete cascade,
  accepted boolean not null default false,
  removed boolean not null default false,
  created_at timestamptz not null default now(),
  primary key (a, b)
);
create index if not exists friends_b on public.friends (b);

create table if not exists public.dm (
  id bigint generated always as identity primary key,
  from_id bigint not null references public.accounts(id) on delete cascade,
  to_id bigint not null references public.accounts(id) on delete cascade,
  text text not null check (char_length(text) between 1 and 200),
  read boolean not null default false,
  created_at timestamptz not null default now()
);
create index if not exists dm_pair on public.dm (least(from_id, to_id), greatest(from_id, to_id), id desc);
create index if not exists dm_to on public.dm (to_id, read);

create table if not exists public.app_config (
  key text primary key,
  value jsonb not null,
  updated_at timestamptz not null default now()
);
insert into public.app_config (key, value) values ('maintenance', '{"on": false, "msg": ""}') on conflict do nothing;
insert into public.app_config (key, value) values ('clan_payout_week', '"2026-10-19"') on conflict do nothing;

alter table public.clan_xp enable row level security;
alter table public.clan_depot enable row level security;
alter table public.clan_invites enable row level security;
alter table public.clan_log enable row level security;
alter table public.friends enable row level security;
alter table public.dm enable row level security;
alter table public.app_config enable row level security;

-- ================================================================ yardımcılar
-- Giriş: askıya alınmış hesap giremez
create or replace function public._zx_auth(p_id bigint, p_key text) returns public.accounts
language plpgsql security definer set search_path = public, extensions as $$
declare a public.accounts;
begin
  select * into a from public.accounts where id = p_id;
  if a.id is null or a.key_hash <> crypt(p_key, a.key_hash) then
    raise exception 'Hesap kimliği veya anahtar hatalı' using errcode = '28000';
  end if;
  if a.banned_until is not null and a.banned_until > now() then
    raise exception 'BAN|%|%', to_char(a.banned_until at time zone 'Europe/Istanbul', 'DD.MM.YYYY HH24:MI'), a.ban_reason using errcode = '28000';
  end if;
  update public.accounts set last_seen = now() where id = p_id;
  return a;
end $$;

create or replace function public._zx_week() returns date
language sql stable as $$ select (date_trunc('week', now() at time zone 'Europe/Istanbul'))::date $$;

-- Klan seviyesi için gereken toplam XP (1..9)
create or replace function public._zx_clan_need(l int) returns bigint
language sql immutable as $$
  select (array[0, 5000, 15000, 35000, 70000, 120000, 200000, 320000, 500000])[greatest(1, least(l, 9))]::bigint
$$;

create or replace function public._zx_clan_title(l int) returns text
language sql immutable as $$
  select (array['Kamp Ateşi','Barınak','Karakol','Sığınak','Kale','Hisar','Lejyon','Hanedan','Efsane'])[greatest(1, least(l, 9))]
$$;

-- Üye sınırı: 30'dan başlar, 9. seviyede 50
create or replace function public._zx_clan_cap(l int) returns int
language sql immutable as $$ select 30 + ((greatest(1, least(l, 9)) - 1) * 20) / 8 $$;

create or replace function public._zx_rank_name(r int) returns text
language sql immutable as $$ select (array['Üye','Kıdemli Üye','Yardımcı Lider','Lider'])[greatest(0, least(r, 3)) + 1] $$;

-- Hesabın en yüksek karakter seviyesi ve toplam öldürmesi
create or replace function public._zx_level(p bigint) returns int
language sql stable as $$ select coalesce(max(level), 1) from public.characters where account_id = p $$;

create or replace function public._zx_kills(p bigint) returns int
language sql stable as $$ select coalesce(sum(kills), 0)::int from public.characters where account_id = p $$;

-- Etiketler: VIP, seviye sıralaması (1-3 özel, ilk 10), canavar öldürme sıralaması (1-3)
create or replace function public._zx_tags(p bigint) returns jsonb
language plpgsql stable security definer set search_path = public as $$
declare t jsonb := '[]'::jsonb; lr int; kr int; a public.accounts;
begin
  select * into a from public.accounts where id = p;
  if a.vip_until is not null and a.vip_until > now() then t := t || '[{"id":"vip","name":"VIP"}]'::jsonb; end if;
  select r into lr from (
    select account_id, rank() over (order by max(level) desc, min(updated_at)) r from public.characters group by account_id
  ) s where account_id = p;
  if lr is not null and lr <= 10 then
    t := t || jsonb_build_array(jsonb_build_object('id', case when lr <= 3 then 'lvl' || lr else 'lvl10' end,
      'name', case lr when 1 then 'Seviye Şampiyonu #1' when 2 then 'Seviye Ustası #2' when 3 then 'Seviye Ustası #3' else 'İlk 10 · #' || lr end, 'rank', lr));
  end if;
  select r into kr from (
    select account_id, rank() over (order by sum(kills) desc) r from public.characters group by account_id having sum(kills) > 0
  ) s where account_id = p;
  if kr is not null and kr <= 3 then
    t := t || jsonb_build_array(jsonb_build_object('id', 'kill' || kr, 'name', 'Canavar Avcısı #' || kr, 'rank', kr));
  end if;
  return t;
end $$;

-- Genel klan sıralaması (toplam XP) ilk 3 → çerçeve efekti
create or replace function public._zx_clan_top(c bigint) returns int
language sql stable security definer set search_path = public as $$
  select r::int from (select id, rank() over (order by xp_total desc, id) r from public.clans where xp_total > 0) s where id = c and r <= 3
$$;

create or replace function public._zx_clan_json(c public.clans) returns jsonb
language sql stable security definer set search_path = public as $$
  select jsonb_build_object('id', c.id, 'name', c.name, 'color', c.color, 'level', c.level, 'title', public._zx_clan_title(c.level),
    'xp', c.xp_total, 'need', public._zx_clan_need(c.level + 1), 'prev', public._zx_clan_need(c.level), 'gold', c.gold,
    'boosts', c.boosts, 'officer_send', c.officer_send, 'motto', c.motto, 'top', public._zx_clan_top(c.id),
    'members', (select count(*) from public.accounts where clan_id = c.id), 'cap', public._zx_clan_cap(c.level),
    'week_xp', (select coalesce(sum(xp), 0) from public.clan_xp where clan_id = c.id and week = public._zx_week()))
$$;

create or replace function public._zx_profile(a public.accounts) returns jsonb
language sql stable security definer set search_path = public as $$
  select jsonb_build_object(
    'id', a.id, 'name', a.name, 'admin', a.is_admin, 'avatar', a.avatar, 'frame', a.frame,
    'vip', a.vip_until is not null and a.vip_until > now(), 'vip_until', a.vip_until,
    'clan', (select public._zx_clan_json(c) || jsonb_build_object('owner', c.owner = a.id, 'rank', a.clan_rank,
               'rank_name', public._zx_rank_name(a.clan_rank), 'muted_until', a.clan_muted_until)
             from public.clans c where c.id = a.clan_id),
    'chars', coalesce((select jsonb_object_agg(server, level) from public.characters where account_id = a.id), '{}'::jsonb),
    'level', public._zx_level(a.id), 'kills', public._zx_kills(a.id), 'tags', public._zx_tags(a.id),
    'unread', (select count(*) from public.mail m where m.account_id = a.id and not m.read and not m.deleted and (m.favorite or m.created_at > now() - interval '30 days')),
    'friend_req', (select count(*) from public.friends f where f.b = a.id and not f.accepted and not f.removed),
    'dm_unread', (select count(*) from public.dm d where d.to_id = a.id and not d.read),
    'invites', (select count(*) from public.clan_invites i where i.account_id = a.id),
    'key_changed_at', a.key_changed_at)
$$;

revoke all on function public._zx_week() from public, anon, authenticated;
revoke all on function public._zx_tags(bigint) from public, anon, authenticated;
revoke all on function public._zx_clan_top(bigint) from public, anon, authenticated;
revoke all on function public._zx_clan_json(public.clans) from public, anon, authenticated;
revoke all on function public._zx_profile(public.accounts) from public, anon, authenticated;
revoke all on function public._zx_level(bigint) from public, anon, authenticated;
revoke all on function public._zx_kills(bigint) from public, anon, authenticated;

-- ================================================================ durum (bakım) — herkese açık
create or replace function public.zx_status() returns jsonb
language sql stable security definer set search_path = public as $$
  select jsonb_build_object('maintenance', (select value from public.app_config where key = 'maintenance'), 'now', now())
$$;

-- ================================================================ profil
create or replace function public.zx_profile_set(p_id bigint, p_key text, p_avatar int, p_frame text) returns jsonb
language plpgsql security definer set search_path = public as $$
declare a public.accounts := public._zx_auth(p_id, p_key); top int;
begin
  if p_avatar < 0 or p_avatar > 63 then raise exception 'Geçersiz fotoğraf'; end if;
  -- klan çerçeveleri yalnız ilk 3 klanın üyelerine
  if p_frame like 'clan%' then
    top := public._zx_clan_top(a.clan_id);
    if top is null or p_frame <> 'clan' || top then raise exception 'Bu çerçeve klanının sıralamasıyla açılır'; end if;
  end if;
  if p_frame = 'vip' and (a.vip_until is null or a.vip_until < now()) then raise exception 'VIP çerçevesi VIP üyelere özel'; end if;
  update public.accounts set avatar = p_avatar, frame = left(coalesce(p_frame, ''), 24) where id = a.id returning * into a;
  return public._zx_profile(a);
end $$;

-- Başka bir oyuncunun herkese açık profili
create or replace function public.zx_profile_view(p_name text) returns jsonb
language sql stable security definer set search_path = public as $$
  select jsonb_build_object('id', a.id, 'name', a.name, 'avatar', a.avatar, 'frame', a.frame,
    'vip', a.vip_until is not null and a.vip_until > now(), 'level', public._zx_level(a.id), 'kills', public._zx_kills(a.id),
    'tags', public._zx_tags(a.id), 'online', a.last_seen > now() - interval '3 minutes',
    'clan', (select jsonb_build_object('name', c.name, 'title', public._zx_clan_title(c.level), 'level', c.level,
             'rank_name', public._zx_rank_name(a.clan_rank), 'top', public._zx_clan_top(c.id)) from public.clans c where c.id = a.clan_id))
  from public.accounts a where lower(a.name) = lower(trim(p_name))
$$;

-- ================================================================ kayıt (seviye, öldürme, toplam XP → klan katkısı)
create or replace function public.zx_save2(p_id bigint, p_key text, p_server text, p_level int, p_data text, p_kills int, p_xp bigint)
returns jsonb
language plpgsql security definer set search_path = public as $$
declare a public.accounts := public._zx_auth(p_id, p_key); old public.characters; dxp bigint := 0; dk int := 0;
        c public.clans; lvl int; n int;
begin
  if char_length(p_data) > 400000 then raise exception 'Kayıt çok büyük'; end if;
  select * into old from public.characters where account_id = a.id and server = p_server;
  if old.account_id is not null then
    -- bir kayıtta en çok 20.000 XP / 300 öldürme sayılır (hileli sıçramalar klana yazılmaz)
    dxp := least(greatest(p_xp - old.xp_total, 0), 20000);
    dk := least(greatest(p_kills - old.kills, 0), 300);
  end if;
  insert into public.characters (account_id, server, level, data, updated_at, kills, xp_total)
  values (a.id, p_server, greatest(1, least(p_level, 999)), p_data, now(), greatest(p_kills, 0), greatest(p_xp, 0))
  on conflict (account_id, server) do update set level = excluded.level, data = excluded.data, updated_at = now(),
    kills = greatest(public.characters.kills, excluded.kills), xp_total = greatest(public.characters.xp_total, excluded.xp_total);
  if a.clan_id is not null and (dxp > 0 or dk > 0) then
    insert into public.clan_xp (clan_id, account_id, week, xp, kills) values (a.clan_id, a.id, public._zx_week(), dxp, dk)
    on conflict (clan_id, account_id, week) do update set xp = public.clan_xp.xp + excluded.xp, kills = public.clan_xp.kills + excluded.kills;
    update public.clans set xp_total = xp_total + dxp where id = a.clan_id returning * into c;
    -- seviye atlama: tüm üyelere hesaba bağlı elmas ödülü
    lvl := c.level;
    while lvl < 9 and c.xp_total >= public._zx_clan_need(lvl + 1) loop lvl := lvl + 1; end loop;
    if lvl > c.level then
      update public.clans set level = lvl where id = c.id;
      insert into public.mail (account_id, sender, title, body, gems, kind)
      select id, c.name, 'Klan Seviye ' || lvl || ': ' || public._zx_clan_title(lvl),
        'Klanın ' || lvl || '. seviyeye ulaştı! Ödülün hesabına bağlıdır, takas edilemez. Üye sınırı: ' || public._zx_clan_cap(lvl) || '.',
        25 * lvl, 'clan'
      from public.accounts where clan_id = c.id;
      get diagnostics n = row_count;
      insert into public.clan_log (clan_id, text) values (c.id, 'Klan ' || lvl || '. seviyeye ulaştı (' || public._zx_clan_title(lvl) || ')');
    end if;
  end if;
  return jsonb_build_object('ok', true, 'clan_xp', dxp);
end $$;

-- ================================================================ sohbet: 5. seviye + 3 sn kuralı
create or replace function public.zx_chat_post(p_id bigint, p_key text, p_server text, p_text text) returns jsonb
language plpgsql security definer set search_path = public as $$
declare a public.accounts := public._zx_auth(p_id, p_key); t text := left(trim(p_text), 140); r public.chat;
begin
  if t = '' then raise exception 'Boş mesaj'; end if;
  if public._zx_level(a.id) < 5 then raise exception 'Sohbet 5. seviyede açılır'; end if;
  if a.last_chat > now() - interval '3 seconds' then raise exception '3 saniye bekle'; end if;
  update public.accounts set last_chat = now() where id = a.id;
  insert into public.chat (server, account_id, name, clan, text)
  values (p_server, a.id, a.name, (select name from public.clans where id = a.clan_id), t) returning * into r;
  return jsonb_build_object('id', r.id, 'ts', (extract(epoch from r.created_at) * 1000)::bigint);
end $$;

-- ================================================================ posta: yalnız ödül/duyuru; 30 günde gizlenir (favori hariç)
revoke execute on function public.zx_mail_send(bigint, text, text, text, text) from anon, authenticated, public;

create or replace function public.zx_mail_list(p_id bigint, p_key text) returns jsonb
language plpgsql security definer set search_path = public as $$
declare a public.accounts := public._zx_auth(p_id, p_key); r jsonb;
begin
  select coalesce(jsonb_agg(jsonb_build_object('id', id, 'from', sender, 'title', title, 'body', body, 'gold', gold, 'xp', xp,
    'gems', gems, 'items', items, 'read', read, 'claimed', claimed, 'favorite', favorite, 'kind', kind,
    'ts', (extract(epoch from created_at) * 1000)::bigint,
    'expires', case when favorite then null else (extract(epoch from created_at + interval '30 days') * 1000)::bigint end) order by id desc), '[]'::jsonb)
  into r from (select * from public.mail where account_id = a.id and not deleted
               and (favorite or created_at > now() - interval '30 days') order by id desc limit 60) m;
  update public.mail set read = true where account_id = a.id and not read and not deleted;
  return r;
end $$;

create or replace function public.zx_mail_claim(p_id bigint, p_key text, p_mail bigint) returns jsonb
language plpgsql security definer set search_path = public as $$
declare a public.accounts := public._zx_auth(p_id, p_key); m public.mail;
begin
  update public.mail set claimed = true, read = true
  where id = p_mail and account_id = a.id and not claimed and not deleted
    and (favorite or created_at > now() - interval '30 days') returning * into m;
  if m.id is null then raise exception 'Bu posta zaten alınmış'; end if;
  return jsonb_build_object('gold', m.gold, 'xp', m.xp, 'gems', m.gems, 'items', m.items);
end $$;

create or replace function public.zx_mail_favorite(p_id bigint, p_key text, p_mail bigint, p_on boolean) returns boolean
language plpgsql security definer set search_path = public as $$
declare a public.accounts := public._zx_auth(p_id, p_key);
begin
  update public.mail set favorite = p_on where id = p_mail and account_id = a.id and not deleted;
  return p_on;
end $$;

create or replace function public.zx_mail_remove(p_id bigint, p_key text, p_mail bigint) returns boolean
language plpgsql security definer set search_path = public as $$
declare a public.accounts := public._zx_auth(p_id, p_key);
begin
  update public.mail set deleted = true where id = p_mail and account_id = a.id;
  return true;
end $$;

-- ================================================================ arkadaşlık + özel mesaj
create or replace function public.zx_friend_request(p_id bigint, p_key text, p_name text) returns text
language plpgsql security definer set search_path = public as $$
declare me public.accounts := public._zx_auth(p_id, p_key); t bigint;
begin
  select id into t from public.accounts where lower(name) = lower(trim(p_name));
  if t is null then raise exception 'Oyuncu bulunamadı'; end if;
  if t = me.id then raise exception 'Kendine istek gönderemezsin'; end if;
  if (select count(*) from public.friends where (a = me.id or b = me.id) and accepted and not removed) >= 100 then raise exception 'Arkadaş listen dolu (100)'; end if;
  -- karşı taraf zaten istek göndermişse kabul edilmiş say
  if exists (select 1 from public.friends where a = t and b = me.id and not removed) then
    update public.friends set accepted = true where a = t and b = me.id;
    return 'Artık arkadaşsınız';
  end if;
  insert into public.friends (a, b) values (me.id, t)
  on conflict (a, b) do update set removed = false, accepted = public.friends.accepted, created_at = now();
  return 'Arkadaşlık isteği gönderildi';
end $$;

create or replace function public.zx_friend_respond(p_id bigint, p_key text, p_from bigint, p_accept boolean) returns text
language plpgsql security definer set search_path = public as $$
declare me public.accounts := public._zx_auth(p_id, p_key);
begin
  update public.friends set accepted = p_accept, removed = not p_accept where a = p_from and b = me.id and not removed;
  return case when p_accept then 'Artık arkadaşsınız' else 'İstek reddedildi' end;
end $$;

create or replace function public.zx_friend_remove(p_id bigint, p_key text, p_other bigint) returns boolean
language plpgsql security definer set search_path = public as $$
declare me public.accounts := public._zx_auth(p_id, p_key);
begin
  update public.friends set removed = true, accepted = false where (a = me.id and b = p_other) or (a = p_other and b = me.id);
  return true;
end $$;

create or replace function public.zx_friends(p_id bigint, p_key text) returns jsonb
language plpgsql security definer set search_path = public as $$
declare me public.accounts := public._zx_auth(p_id, p_key);
begin
  return jsonb_build_object(
    'friends', coalesce((select jsonb_agg(jsonb_build_object('id', o.id, 'name', o.name, 'avatar', o.avatar, 'frame', o.frame,
        'level', public._zx_level(o.id), 'online', o.last_seen > now() - interval '3 minutes',
        'unread', (select count(*) from public.dm where from_id = o.id and to_id = me.id and not read)) order by o.last_seen desc)
      from public.friends f join public.accounts o on o.id = case when f.a = me.id then f.b else f.a end
      where (f.a = me.id or f.b = me.id) and f.accepted and not f.removed), '[]'::jsonb),
    'incoming', coalesce((select jsonb_agg(jsonb_build_object('id', o.id, 'name', o.name, 'avatar', o.avatar, 'level', public._zx_level(o.id)))
      from public.friends f join public.accounts o on o.id = f.a where f.b = me.id and not f.accepted and not f.removed), '[]'::jsonb),
    'outgoing', coalesce((select jsonb_agg(jsonb_build_object('id', o.id, 'name', o.name))
      from public.friends f join public.accounts o on o.id = f.b where f.a = me.id and not f.accepted and not f.removed), '[]'::jsonb));
end $$;

create or replace function public.zx_dm_send(p_id bigint, p_key text, p_to bigint, p_text text) returns jsonb
language plpgsql security definer set search_path = public as $$
declare me public.accounts := public._zx_auth(p_id, p_key); t text := left(trim(p_text), 200); r public.dm;
begin
  if t = '' then raise exception 'Boş mesaj'; end if;
  if public._zx_level(me.id) < 5 then raise exception 'Sohbet 5. seviyede açılır'; end if;
  if not exists (select 1 from public.friends where ((a = me.id and b = p_to) or (a = p_to and b = me.id)) and accepted and not removed) then
    raise exception 'Yalnız arkadaşlarına özel mesaj gönderebilirsin'; end if;
  if exists (select 1 from public.dm where from_id = me.id and created_at > now() - interval '3 seconds') then raise exception '3 saniye bekle'; end if;
  insert into public.dm (from_id, to_id, text) values (me.id, p_to, t) returning * into r;
  return jsonb_build_object('id', r.id, 'ts', (extract(epoch from r.created_at) * 1000)::bigint);
end $$;

create or replace function public.zx_dm_list(p_id bigint, p_key text, p_with bigint, p_after bigint) returns jsonb
language plpgsql security definer set search_path = public as $$
declare me public.accounts := public._zx_auth(p_id, p_key); r jsonb;
begin
  select coalesce(jsonb_agg(jsonb_build_object('id', id, 'mine', from_id = me.id, 'text', text,
      'ts', (extract(epoch from created_at) * 1000)::bigint) order by id), '[]'::jsonb) into r
  from (select * from public.dm where least(from_id, to_id) = least(me.id, p_with) and greatest(from_id, to_id) = greatest(me.id, p_with)
        and id > coalesce(p_after, 0) order by id desc limit 60) d;
  update public.dm set read = true where from_id = p_with and to_id = me.id and not read;
  return r;
end $$;

-- ================================================================ klan v2
-- Yetki: 0 Üye, 1 Kıdemli Üye (davet, üye susturma), 2 Yardımcı Lider (+kıdemli atama, atma, izinle depodan gönderme), 3 Lider (her şey)
create or replace function public._zx_clan_me(p_id bigint, p_key text, need int) returns public.accounts
language plpgsql security definer set search_path = public as $$
declare a public.accounts := public._zx_auth(p_id, p_key);
begin
  if a.clan_id is null then raise exception 'Bir klanda değilsin'; end if;
  if (select owner from public.clans where id = a.clan_id) = a.id and a.clan_rank < 3 then
    update public.accounts set clan_rank = 3 where id = a.id returning * into a;
  end if;
  if a.clan_rank < need then raise exception 'Bunun için % gerekli', public._zx_rank_name(need); end if;
  return a;
end $$;
revoke all on function public._zx_clan_me(bigint, text, int) from public, anon, authenticated;

create or replace function public.zx_clan_create(p_id bigint, p_key text, p_name text, p_color int) returns jsonb
language plpgsql security definer set search_path = public as $$
declare a public.accounts := public._zx_auth(p_id, p_key); c public.clans; n text := trim(p_name);
begin
  if a.clan_id is not null then raise exception 'Önce klanından ayrıl'; end if;
  if char_length(n) < 3 or char_length(n) > 20 then raise exception 'Klan adı 3-20 harf olmalı'; end if;
  select * into c from public.clans where lower(name) = lower(n);
  if c.id is not null then
    if exists (select 1 from public.accounts where clan_id = c.id) then raise exception 'Bu klan adı alınmış'; end if;
    update public.clans set owner = a.id, color = p_color, level = 1, xp_total = 0, gold = 0,
      boosts = '{"dmg":0,"xp":0,"speed":0}', officer_send = false where id = c.id returning * into c;
  else
    insert into public.clans (name, color, owner) values (n, p_color, a.id) returning * into c;
  end if;
  update public.accounts set clan_id = c.id, clan_rank = 3, clan_joined_at = now() where id = a.id returning * into a;
  insert into public.clan_log (clan_id, text) values (c.id, a.name || ' klanı kurdu');
  return public._zx_profile(a);
end $$;

-- Katılma: davet varsa ya da klan açıksa (davetsiz katılım da serbest; sınır seviyeye göre)
create or replace function public.zx_clan_join(p_id bigint, p_key text, p_clan bigint) returns jsonb
language plpgsql security definer set search_path = public as $$
declare a public.accounts := public._zx_auth(p_id, p_key); c public.clans;
begin
  if a.clan_id is not null then raise exception 'Önce klanından ayrıl'; end if;
  select * into c from public.clans where id = p_clan;
  if c.id is null then raise exception 'Klan bulunamadı'; end if;
  if (select count(*) from public.accounts where clan_id = p_clan) >= public._zx_clan_cap(c.level) then
    raise exception 'Klan dolu (%)', public._zx_clan_cap(c.level); end if;
  update public.accounts set clan_id = p_clan, clan_rank = 0, clan_joined_at = now(), clan_muted_until = null where id = a.id returning * into a;
  insert into public.clan_log (clan_id, text) values (c.id, a.name || ' klana katıldı');
  return public._zx_profile(a);
end $$;

create or replace function public.zx_clan_leave(p_id bigint, p_key text) returns jsonb
language plpgsql security definer set search_path = public as $$
declare a public.accounts := public._zx_auth(p_id, p_key); c bigint := a.clan_id; heir bigint;
begin
  update public.accounts set clan_id = null, clan_rank = 0, clan_muted_until = null where id = a.id returning * into a;
  if c is not null then
    insert into public.clan_log (clan_id, text) values (c, a.name || ' klandan ayrıldı');
    -- lider ayrılırsa en yüksek rütbeli, sonra en eski üye lider olur
    if (select owner from public.clans where id = c) = a.id then
      select id into heir from public.accounts where clan_id = c order by clan_rank desc, clan_joined_at nulls last, created_at limit 1;
      update public.clans set owner = coalesce(heir, 0) where id = c;
      if heir is not null then update public.accounts set clan_rank = 3 where id = heir; end if;
    end if;
  end if;
  return public._zx_profile(a);
end $$;

create or replace function public.zx_clans() returns jsonb
language sql stable security definer set search_path = public as $$
  select coalesce(jsonb_agg(public._zx_clan_json(c) order by c.xp_total desc), '[]'::jsonb)
  from public.clans c where exists (select 1 from public.accounts a where a.clan_id = c.id)
$$;

create or replace function public.zx_clan_info(p_clan bigint) returns jsonb
language sql stable security definer set search_path = public as $$
  select public._zx_clan_json(c) || jsonb_build_object(
    'members', coalesce((select jsonb_agg(jsonb_build_object('id', a.id, 'name', a.name, 'avatar', a.avatar, 'rank', a.clan_rank,
        'rank_name', public._zx_rank_name(a.clan_rank), 'level', public._zx_level(a.id),
        'online', a.last_seen > now() - interval '3 minutes', 'muted_until', a.clan_muted_until,
        'week_xp', (select coalesce(sum(x.xp), 0) from public.clan_xp x where x.account_id = a.id and x.clan_id = c.id and x.week = public._zx_week()))
        order by a.clan_rank desc, a.last_seen desc) from public.accounts a where a.clan_id = c.id), '[]'::jsonb),
    'member_count', (select count(*) from public.accounts where clan_id = c.id),
    'depot', coalesce((select jsonb_agg(jsonb_build_object('id', item, 'n', n) order by item) from public.clan_depot where clan_id = c.id and n > 0), '[]'::jsonb),
    'log', coalesce((select jsonb_agg(jsonb_build_object('text', text, 'ts', (extract(epoch from created_at) * 1000)::bigint) order by id desc)
        from (select * from public.clan_log where clan_id = c.id order by id desc limit 30) l), '[]'::jsonb),
    'quests', (select jsonb_build_array(
        jsonb_build_object('title', 'Haftalık Av: 1000 Zombi', 'n', coalesce(sum(kills), 0), 'goal', 1000, 'reward', '5.000 Klan XP'),
        jsonb_build_object('title', 'Tecrübe Yağmuru: 50.000 XP', 'n', coalesce(sum(xp), 0), 'goal', 50000, 'reward', 'Depoya 2.000 Altın'),
        jsonb_build_object('title', 'Birlik: 10 Aktif Üye', 'n', count(distinct account_id), 'goal', 10, 'reward', 'Depoya 5 Can İksiri'))
      from public.clan_xp where clan_id = c.id and week = public._zx_week()))
  from public.clans c where c.id = p_clan
$$;

-- eski üye listesi (geriye uyum)
create or replace function public.zx_clan_members(p_clan bigint) returns jsonb
language sql stable security definer set search_path = public as $$
  select coalesce(jsonb_agg(jsonb_build_object('name', a.name, 'owner', c.owner = a.id, 'rank', a.clan_rank,
    'level', public._zx_level(a.id), 'online', a.last_seen > now() - interval '3 minutes') order by a.clan_rank desc, a.last_seen desc), '[]'::jsonb)
  from public.accounts a join public.clans c on c.id = a.clan_id where a.clan_id = p_clan
$$;

create or replace function public.zx_clan_invite(p_id bigint, p_key text, p_name text) returns text
language plpgsql security definer set search_path = public as $$
declare a public.accounts := public._zx_clan_me(p_id, p_key, 1); t public.accounts;
begin
  select * into t from public.accounts where lower(name) = lower(trim(p_name));
  if t.id is null then raise exception 'Oyuncu bulunamadı'; end if;
  if t.clan_id is not null then raise exception 'Oyuncu zaten bir klanda'; end if;
  insert into public.clan_invites (clan_id, account_id, by_name) values (a.clan_id, t.id, a.name)
  on conflict (clan_id, account_id) do update set by_name = excluded.by_name, created_at = now();
  insert into public.mail (account_id, sender, title, body, kind)
  values (t.id, (select name from public.clans where id = a.clan_id), 'Klan Daveti',
          a.name || ' seni klanına davet etti. Klan ekranındaki Davetler bölümünden katılabilirsin.', 'clan');
  return 'Davet gönderildi';
end $$;

create or replace function public.zx_clan_invites(p_id bigint, p_key text) returns jsonb
language plpgsql security definer set search_path = public as $$
declare a public.accounts := public._zx_auth(p_id, p_key);
begin
  return coalesce((select jsonb_agg(public._zx_clan_json(c) || jsonb_build_object('by', i.by_name))
    from public.clan_invites i join public.clans c on c.id = i.clan_id
    where i.account_id = a.id and i.created_at > now() - interval '7 days'), '[]'::jsonb);
end $$;

-- Rütbe: Yardımcı Lider 0-1 arası atar; Lider 0-2 arası (3 = liderliği devret)
create or replace function public.zx_clan_set_rank(p_id bigint, p_key text, p_member bigint, p_rank int) returns text
language plpgsql security definer set search_path = public as $$
declare a public.accounts := public._zx_clan_me(p_id, p_key, 2); m public.accounts;
begin
  select * into m from public.accounts where id = p_member and clan_id = a.clan_id;
  if m.id is null then raise exception 'Üye bulunamadı'; end if;
  if m.id = a.id then raise exception 'Kendi rütbeni değiştiremezsin'; end if;
  if m.clan_rank >= a.clan_rank then raise exception 'Bu üyenin rütbesini değiştiremezsin'; end if;
  if p_rank < 0 or p_rank > 3 then raise exception 'Geçersiz rütbe'; end if;
  if a.clan_rank < 3 and p_rank > 1 then raise exception 'Yardımcı Lider yalnız Üye ve Kıdemli Üye atayabilir'; end if;
  if p_rank = 3 then
    update public.clans set owner = m.id where id = a.clan_id;
    update public.accounts set clan_rank = 2 where id = a.id;
  end if;
  update public.accounts set clan_rank = p_rank where id = m.id;
  insert into public.clan_log (clan_id, text) values (a.clan_id, a.name || ', ' || m.name || ' adlı üyeyi ' || public._zx_rank_name(p_rank) || ' yaptı');
  return m.name || ': ' || public._zx_rank_name(p_rank);
end $$;

create or replace function public.zx_clan_kick(p_id bigint, p_key text, p_member bigint) returns text
language plpgsql security definer set search_path = public as $$
declare a public.accounts := public._zx_clan_me(p_id, p_key, 2); m public.accounts;
begin
  select * into m from public.accounts where id = p_member and clan_id = a.clan_id;
  if m.id is null then raise exception 'Üye bulunamadı'; end if;
  if m.clan_rank >= a.clan_rank then raise exception 'Bu üyeyi atamazsın'; end if;
  update public.accounts set clan_id = null, clan_rank = 0, clan_muted_until = null where id = m.id;
  insert into public.clan_log (clan_id, text) values (a.clan_id, a.name || ', ' || m.name || ' adlı üyeyi klandan attı');
  return m.name || ' klandan atıldı';
end $$;

-- Susturma: Kıdemli Üye yalnız Üyeleri susturabilir; süre 5 dk / 1 sa / 6 sa / 24 sa (0 = kaldır)
create or replace function public.zx_clan_mute(p_id bigint, p_key text, p_member bigint, p_minutes int) returns text
language plpgsql security definer set search_path = public as $$
declare a public.accounts := public._zx_clan_me(p_id, p_key, 1); m public.accounts;
begin
  if p_minutes not in (0, 5, 60, 360, 1440) then raise exception 'Geçersiz süre'; end if;
  select * into m from public.accounts where id = p_member and clan_id = a.clan_id;
  if m.id is null then raise exception 'Üye bulunamadı'; end if;
  if m.clan_rank >= a.clan_rank or (a.clan_rank = 1 and m.clan_rank > 0) then raise exception 'Bu üyeyi susturamazsın'; end if;
  update public.accounts set clan_muted_until = case when p_minutes = 0 then null else now() + make_interval(mins => p_minutes) end where id = m.id;
  insert into public.clan_log (clan_id, text) values (a.clan_id,
    case when p_minutes = 0 then a.name || ', ' || m.name || ' adlı üyenin susturmasını kaldırdı'
         else a.name || ', ' || m.name || ' adlı üyeyi ' || case p_minutes when 5 then '5 dakika' when 60 then '1 saat' when 360 then '6 saat' else '24 saat' end || ' susturdu' end);
  return case when p_minutes = 0 then 'Susturma kaldırıldı' else m.name || ' susturuldu' end;
end $$;

-- Depo: her üye eşya bırakabilir; altını yalnız lider yatırır
create or replace function public.zx_clan_deposit(p_id bigint, p_key text, p_item text, p_n int) returns text
language plpgsql security definer set search_path = public as $$
declare a public.accounts := public._zx_clan_me(p_id, p_key, case when p_item = 'coin' then 3 else 0 end);
begin
  if p_n <= 0 or p_n > 100000 then raise exception 'Geçersiz miktar'; end if;
  if p_item = 'coin' then
    update public.clans set gold = gold + p_n where id = a.clan_id;
    insert into public.clan_log (clan_id, text) values (a.clan_id, a.name || ' depoya ' || p_n || ' altın yatırdı');
  else
    if p_item !~ '^[a-z0-9_]{2,24}$' then raise exception 'Geçersiz eşya'; end if;
    insert into public.clan_depot (clan_id, item, n) values (a.clan_id, p_item, p_n)
    on conflict (clan_id, item) do update set n = public.clan_depot.n + excluded.n;
    insert into public.clan_log (clan_id, text) values (a.clan_id, a.name || ' depoya ' || p_n || '× ' || p_item || ' bıraktı');
  end if;
  return 'Depoya eklendi';
end $$;

-- Depodan üyeye gönderim (açıklamalı posta): lider; izin verildiyse yardımcı lider
create or replace function public.zx_clan_send(p_id bigint, p_key text, p_member bigint, p_item text, p_n int, p_note text) returns text
language plpgsql security definer set search_path = public as $$
declare a public.accounts := public._zx_clan_me(p_id, p_key, 2); m public.accounts; c public.clans;
begin
  select * into c from public.clans where id = a.clan_id;
  if a.clan_rank < 3 and not c.officer_send then raise exception 'Lider depodan gönderme izni vermedi'; end if;
  select * into m from public.accounts where id = p_member and clan_id = a.clan_id;
  if m.id is null then raise exception 'Üye bulunamadı'; end if;
  if p_n <= 0 then raise exception 'Geçersiz miktar'; end if;
  if p_item = 'coin' then
    update public.clans set gold = gold - p_n where id = c.id and gold >= p_n;
    if not found then raise exception 'Depoda yeterli altın yok'; end if;
    insert into public.mail (account_id, sender, title, body, gold, kind)
    values (m.id, c.name, 'Klan Deposundan', left(coalesce(nullif(trim(p_note), ''), a.name || ' gönderdi'), 200), p_n, 'clan');
  else
    update public.clan_depot set n = n - p_n where clan_id = c.id and item = p_item and n >= p_n;
    if not found then raise exception 'Depoda yeterli eşya yok'; end if;
    insert into public.mail (account_id, sender, title, body, items, kind)
    values (m.id, c.name, 'Klan Deposundan', left(coalesce(nullif(trim(p_note), ''), a.name || ' gönderdi'), 200),
            jsonb_build_array(jsonb_build_object('id', p_item, 'n', p_n)), 'clan');
  end if;
  insert into public.clan_log (clan_id, text) values (c.id, a.name || ', ' || m.name || ' adlı üyeye depodan ' || p_n || '× ' || p_item || ' gönderdi');
  return 'Gönderildi';
end $$;

create or replace function public.zx_clan_settings(p_id bigint, p_key text, p_officer_send boolean, p_motto text) returns text
language plpgsql security definer set search_path = public as $$
declare a public.accounts := public._zx_clan_me(p_id, p_key, 3);
begin
  update public.clans set officer_send = p_officer_send, motto = left(coalesce(p_motto, ''), 80) where id = a.clan_id;
  return 'Kaydedildi';
end $$;

-- Güçlendirme: yalnız lider, depodaki altınla. Hasar %2→%4 (seviye başı +%2 ... ), XP, hız. En çok klan seviyesi kadar.
create or replace function public.zx_clan_boost(p_id bigint, p_key text, p_kind text) returns jsonb
language plpgsql security definer set search_path = public as $$
declare a public.accounts := public._zx_clan_me(p_id, p_key, 3); c public.clans; lv int; cost int;
begin
  if p_kind not in ('dmg', 'xp', 'speed') then raise exception 'Geçersiz güçlendirme'; end if;
  select * into c from public.clans where id = a.clan_id;
  lv := coalesce((c.boosts ->> p_kind)::int, 0);
  if lv >= least(c.level, 5) then raise exception 'Klan seviyesi yükseldikçe açılır (en çok 5)'; end if;
  cost := 3000 * (lv + 1);
  if c.gold < cost then raise exception 'Depoda % altın gerekli', cost; end if;
  update public.clans set gold = gold - cost, boosts = jsonb_set(boosts, array[p_kind], to_jsonb(lv + 1)) where id = c.id returning * into c;
  insert into public.clan_log (clan_id, text) values (c.id, a.name || ' ' ||
    case p_kind when 'dmg' then 'Hasar' when 'xp' then 'Tecrübe' else 'Hız' end || ' güçlendirmesini ' || (lv + 1) || '. seviyeye çıkardı');
  return public._zx_clan_json(c);
end $$;

-- Haftalık ödül: geçen haftanın ilk 10 klanı; klanın o hafta en çok XP kazandıran 10 üyesine posta.
-- 1. klan 10.000 altın + 100 elmas, 10. klan 1.000 altın + 10 elmas. İlk sıralama çağrısında bir kez dağıtılır.
create or replace function public._zx_clan_payout() returns void
language plpgsql security definer set search_path = public as $$
declare last date := (select (value #>> '{}')::date from public.app_config where key = 'clan_payout_week'); cur date := public._zx_week();
        r record; k int := 0;
begin
  if last is null or last >= cur then return; end if;
  update public.app_config set value = to_jsonb(cur::text), updated_at = now() where key = 'clan_payout_week'
    and (value #>> '{}')::date < cur;
  if not found then return; end if;  -- başka bir çağrı dağıtıyor
  for r in select clan_id, sum(xp) s from public.clan_xp where week = last group by clan_id having sum(xp) > 0 order by s desc limit 10 loop
    k := k + 1;
    insert into public.mail (account_id, sender, title, body, gold, gems, kind)
    select x.account_id, 'Klan Ligi', 'Haftalık Klan Ödülü · #' || k,
      'Klanın geçen hafta ' || k || '. oldu! En çok katkı verenlerden birisin. Elmaslar hesabına bağlıdır.',
      (11 - k) * 1000, (11 - k) * 10, 'event'
    from (select account_id from public.clan_xp where week = last and clan_id = r.clan_id and xp > 0
          and account_id in (select id from public.accounts where clan_id = r.clan_id) order by xp desc limit 10) x;
    insert into public.clan_log (clan_id, text) values (r.clan_id, 'Haftalık klan ligi: ' || k || '. sıra! Ödüller en aktif 10 üyeye gönderildi');
  end loop;
end $$;
revoke all on function public._zx_clan_payout() from public, anon, authenticated;

create or replace function public.zx_clan_ranking(p_kind text) returns jsonb
language plpgsql security definer set search_path = public as $$
begin
  perform public._zx_clan_payout();
  if p_kind = 'week' then
    return coalesce((select jsonb_agg(jsonb_build_object('id', c.id, 'name', c.name, 'level', c.level, 'title', public._zx_clan_title(c.level),
        'xp', s.xp, 'top', public._zx_clan_top(c.id)) order by s.xp desc)
      from (select clan_id, sum(xp) xp from public.clan_xp where week = public._zx_week() group by clan_id order by 2 desc limit 30) s
      join public.clans c on c.id = s.clan_id), '[]'::jsonb);
  end if;
  return coalesce((select jsonb_agg(jsonb_build_object('id', c.id, 'name', c.name, 'level', c.level, 'title', public._zx_clan_title(c.level),
      'xp', c.xp_total, 'top', public._zx_clan_top(c.id)) order by c.xp_total desc)
    from (select * from public.clans where xp_total > 0 order by xp_total desc limit 30) c), '[]'::jsonb);
end $$;

-- Oyuncu sıralaması: seviye ya da öldürme
create or replace function public.zx_top2(p_kind text) returns jsonb
language sql stable security definer set search_path = public as $$
  select coalesce(jsonb_agg(jsonb_build_object('id', a.id, 'name', a.name, 'avatar', a.avatar, 'frame', a.frame, 'v', s.v,
      'vip', a.vip_until is not null and a.vip_until > now(), 'clan', (select name from public.clans where id = a.clan_id)) order by s.v desc, s.t), '[]'::jsonb)
  from (select account_id, case when p_kind = 'kills' then sum(kills) else max(level) end v, min(updated_at) t
        from public.characters group by account_id order by 2 desc, 3 limit 50) s
  join public.accounts a on a.id = s.account_id
$$;

-- ================================================================ yönetici
create or replace function public._zx_admin(p_id bigint, p_key text) returns public.accounts
language plpgsql security definer set search_path = public as $$
declare a public.accounts := public._zx_auth(p_id, p_key);
begin
  if not a.is_admin then raise exception 'Bu işlem için yönetici yetkisi gerekli'; end if;
  return a;
end $$;
revoke all on function public._zx_admin(bigint, text) from public, anon, authenticated;

create or replace function public.zx_admin_maintenance(p_id bigint, p_key text, p_on boolean, p_msg text) returns jsonb
language plpgsql security definer set search_path = public as $$
declare a public.accounts := public._zx_admin(p_id, p_key); v jsonb;
begin
  v := jsonb_build_object('on', p_on, 'msg', left(coalesce(p_msg, ''), 200), 'by', a.name, 'at', now());
  update public.app_config set value = v, updated_at = now() where key = 'maintenance';
  return v;
end $$;

create or replace function public.zx_admin_find(p_id bigint, p_key text, p_name text) returns jsonb
language plpgsql security definer set search_path = public as $$
declare a public.accounts := public._zx_admin(p_id, p_key);
begin
  return coalesce((select jsonb_agg(jsonb_build_object('id', t.id, 'name', t.name, 'level', public._zx_level(t.id), 'kills', public._zx_kills(t.id),
      'last_seen', t.last_seen, 'banned_until', t.banned_until, 'ban_reason', t.ban_reason, 'vip_until', t.vip_until,
      'admin', t.is_admin, 'clan', (select name from public.clans where id = t.clan_id)))
    from (select * from public.accounts where name ilike '%' || trim(p_name) || '%' or id::text = trim(p_name) order by last_seen desc limit 20) t), '[]'::jsonb);
end $$;

-- Ban: saat (0 = kaldır, 87600 = kalıcı sayılır)
create or replace function public.zx_admin_ban(p_id bigint, p_key text, p_target bigint, p_hours int, p_reason text) returns text
language plpgsql security definer set search_path = public as $$
declare a public.accounts := public._zx_admin(p_id, p_key); t public.accounts;
begin
  select * into t from public.accounts where id = p_target;
  if t.id is null then raise exception 'Oyuncu bulunamadı'; end if;
  if t.is_admin then raise exception 'Yönetici yasaklanamaz'; end if;
  update public.accounts set banned_until = case when p_hours <= 0 then null else now() + make_interval(hours => p_hours) end,
    ban_reason = left(coalesce(p_reason, ''), 120) where id = t.id;
  return case when p_hours <= 0 then t.name || ' yasağı kaldırıldı' else t.name || ' ' || p_hours || ' saat yasaklandı' end;
end $$;

create or replace function public.zx_admin_vip(p_id bigint, p_key text, p_target bigint, p_days int) returns text
language plpgsql security definer set search_path = public as $$
declare a public.accounts := public._zx_admin(p_id, p_key); t public.accounts;
begin
  update public.accounts set vip_until = case when p_days <= 0 then null else greatest(coalesce(vip_until, now()), now()) + make_interval(days => p_days) end
  where id = p_target returning * into t;
  if t.id is null then raise exception 'Oyuncu bulunamadı'; end if;
  return t.name || case when p_days <= 0 then ' VIP kaldırıldı' else ' VIP +' || p_days || ' gün' end;
end $$;

-- Yönetici postası: altın, elmas, XP, eşya; alıcı ad ya da '*' (herkes)
create or replace function public.zx_admin_mail2(p_id bigint, p_key text, p_to text, p_title text, p_body text,
  p_gold int, p_gems int, p_xp int, p_items jsonb, p_kind text) returns jsonb
language plpgsql security definer set search_path = public as $$
declare a public.accounts := public._zx_admin(p_id, p_key); n int := 0; k text := case when p_kind in ('reward','event','system') then p_kind else 'reward' end;
begin
  if trim(coalesce(p_to, '')) = '*' then
    insert into public.mail (account_id, sender, title, body, gold, gems, xp, items, kind)
    select id, 'Zenvex', left(p_title, 40), left(p_body, 500), greatest(p_gold, 0), greatest(p_gems, 0), greatest(p_xp, 0), coalesce(p_items, '[]'), k
    from public.accounts;
  else
    insert into public.mail (account_id, sender, title, body, gold, gems, xp, items, kind)
    select id, 'Zenvex', left(p_title, 40), left(p_body, 500), greatest(p_gold, 0), greatest(p_gems, 0), greatest(p_xp, 0), coalesce(p_items, '[]'), k
    from public.accounts where lower(name) = lower(trim(p_to)) or id::text = trim(p_to);
  end if;
  get diagnostics n = row_count;
  if n = 0 then raise exception 'Oyuncu bulunamadı'; end if;
  return jsonb_build_object('sent', n);
end $$;

-- ================================================================ yetkiler: yeni RPC'ler anon ile çağrılır (kimlik + anahtar içeride doğrulanır)
grant execute on function public.zx_status() to anon, authenticated;
grant execute on function public.zx_profile_set(bigint, text, int, text) to anon, authenticated;
grant execute on function public.zx_profile_view(text) to anon, authenticated;
grant execute on function public.zx_save2(bigint, text, text, int, text, int, bigint) to anon, authenticated;
grant execute on function public.zx_mail_favorite(bigint, text, bigint, boolean) to anon, authenticated;
grant execute on function public.zx_mail_remove(bigint, text, bigint) to anon, authenticated;
grant execute on function public.zx_friend_request(bigint, text, text) to anon, authenticated;
grant execute on function public.zx_friend_respond(bigint, text, bigint, boolean) to anon, authenticated;
grant execute on function public.zx_friend_remove(bigint, text, bigint) to anon, authenticated;
grant execute on function public.zx_friends(bigint, text) to anon, authenticated;
grant execute on function public.zx_dm_send(bigint, text, bigint, text) to anon, authenticated;
grant execute on function public.zx_dm_list(bigint, text, bigint, bigint) to anon, authenticated;
grant execute on function public.zx_clan_info(bigint) to anon, authenticated;
grant execute on function public.zx_clan_invite(bigint, text, text) to anon, authenticated;
grant execute on function public.zx_clan_invites(bigint, text) to anon, authenticated;
grant execute on function public.zx_clan_set_rank(bigint, text, bigint, int) to anon, authenticated;
grant execute on function public.zx_clan_kick(bigint, text, bigint) to anon, authenticated;
grant execute on function public.zx_clan_mute(bigint, text, bigint, int) to anon, authenticated;
grant execute on function public.zx_clan_deposit(bigint, text, text, int) to anon, authenticated;
grant execute on function public.zx_clan_send(bigint, text, bigint, text, int, text) to anon, authenticated;
grant execute on function public.zx_clan_settings(bigint, text, boolean, text) to anon, authenticated;
grant execute on function public.zx_clan_boost(bigint, text, text) to anon, authenticated;
grant execute on function public.zx_clan_ranking(text) to anon, authenticated;
grant execute on function public.zx_top2(text) to anon, authenticated;
grant execute on function public.zx_admin_maintenance(bigint, text, boolean, text) to anon, authenticated;
grant execute on function public.zx_admin_find(bigint, text, text) to anon, authenticated;
grant execute on function public.zx_admin_ban(bigint, text, bigint, int, text) to anon, authenticated;
grant execute on function public.zx_admin_vip(bigint, text, bigint, int) to anon, authenticated;
grant execute on function public.zx_admin_mail2(bigint, text, text, text, text, int, int, int, jsonb, text) to anon, authenticated;

-- veri: mevcut klan sahipleri lider rütbesine
update public.accounts a set clan_rank = 3, clan_joined_at = coalesce(clan_joined_at, now()) from public.clans c where c.owner = a.id and a.clan_id = c.id;
update public.accounts set clan_joined_at = coalesce(clan_joined_at, created_at) where clan_id is not null;

-- ====================================================================================================
-- 2026-10-22 · Admin V2
-- ====================================================================================================
-- Yönetici v2: oyuncu dosyası (son işlemler, sohbetler, özel mesajlar, envanter), uzaktan işlem kuyruğu (eşya silme vb.),
-- tüm sohbet kanallarının kaydı. (Uygulandı: zenvex-online, 20.10.2026)

create table if not exists public.activity (
  id bigint generated always as identity primary key,
  account_id bigint not null references public.accounts(id) on delete cascade,
  kind text not null,
  text text not null,
  created_at timestamptz not null default now()
);
create index if not exists activity_acc on public.activity (account_id, id desc);
alter table public.activity enable row level security;

create table if not exists public.admin_actions (
  id bigint generated always as identity primary key,
  account_id bigint not null references public.accounts(id) on delete cascade,
  action jsonb not null,
  by_name text not null,
  created_at timestamptz not null default now(),
  done_at timestamptz
);
create index if not exists admin_actions_acc on public.admin_actions (account_id) where done_at is null;
alter table public.admin_actions enable row level security;

create or replace function public._zx_log(p bigint, k text, t text) returns void
language sql security definer set search_path = public as $$
  insert into public.activity (account_id, kind, text) values (p, k, left(t, 300))
$$;
revoke all on function public._zx_log(bigint, text, text) from public, anon, authenticated;

-- giriş kaydı
create or replace function public.zx_login(p_id bigint, p_key text) returns jsonb
language plpgsql security definer set search_path = public as $$
declare a public.accounts := public._zx_auth(p_id, p_key);
begin
  if not exists (select 1 from public.activity where account_id = a.id and kind = 'login' and created_at > now() - interval '10 minutes') then
    perform public._zx_log(a.id, 'login', 'Giriş yaptı');
  end if;
  return public._zx_profile(a);
end $$;

-- kayıt: seviye atlama ve 15 dakikada bir özet işlem kaydı
create or replace function public.zx_save2(p_id bigint, p_key text, p_server text, p_level int, p_data text, p_kills int, p_xp bigint)
returns jsonb
language plpgsql security definer set search_path = public as $$
declare a public.accounts := public._zx_auth(p_id, p_key); old public.characters; dxp bigint := 0; dk int := 0;
        c public.clans; lvl int; n int; gold bigint;
begin
  if char_length(p_data) > 400000 then raise exception 'Kayıt çok büyük'; end if;
  select * into old from public.characters where account_id = a.id and server = p_server;
  if old.account_id is not null then
    dxp := least(greatest(p_xp - old.xp_total, 0), 20000);
    dk := least(greatest(p_kills - old.kills, 0), 300);
  end if;
  begin gold := coalesce((p_data::jsonb ->> 'gold')::bigint, 0); exception when others then gold := 0; end;
  if old.account_id is not null and p_level > old.level then
    perform public._zx_log(a.id, 'level', 'Seviye ' || old.level || ' → ' || p_level);
  end if;
  if not exists (select 1 from public.activity where account_id = a.id and kind = 'save' and created_at > now() - interval '15 minutes') then
    perform public._zx_log(a.id, 'save', 'Sv ' || p_level || ' · ' || gold || ' altın · ' || p_kills || ' öldürme · +' || dk || ' öldürme, +' || dxp || ' XP');
  end if;
  insert into public.characters (account_id, server, level, data, updated_at, kills, xp_total)
  values (a.id, p_server, greatest(1, least(p_level, 999)), p_data, now(), greatest(p_kills, 0), greatest(p_xp, 0))
  on conflict (account_id, server) do update set level = excluded.level, data = excluded.data, updated_at = now(),
    kills = greatest(public.characters.kills, excluded.kills), xp_total = greatest(public.characters.xp_total, excluded.xp_total);
  if a.clan_id is not null and (dxp > 0 or dk > 0) then
    insert into public.clan_xp (clan_id, account_id, week, xp, kills) values (a.clan_id, a.id, public._zx_week(), dxp, dk)
    on conflict (clan_id, account_id, week) do update set xp = public.clan_xp.xp + excluded.xp, kills = public.clan_xp.kills + excluded.kills;
    update public.clans set xp_total = xp_total + dxp where id = a.clan_id returning * into c;
    lvl := c.level;
    while lvl < 9 and c.xp_total >= public._zx_clan_need(lvl + 1) loop lvl := lvl + 1; end loop;
    if lvl > c.level then
      update public.clans set level = lvl where id = c.id;
      insert into public.mail (account_id, sender, title, body, gems, kind)
      select id, c.name, 'Klan Seviye ' || lvl || ': ' || public._zx_clan_title(lvl),
        'Klanın ' || lvl || '. seviyeye ulaştı! Ödülün hesabına bağlıdır, takas edilemez. Üye sınırı: ' || public._zx_clan_cap(lvl) || '.',
        25 * lvl, 'clan'
      from public.accounts where clan_id = c.id;
      get diagnostics n = row_count;
      insert into public.clan_log (clan_id, text) values (c.id, 'Klan ' || lvl || '. seviyeye ulaştı (' || public._zx_clan_title(lvl) || ')');
    end if;
  end if;
  return jsonb_build_object('ok', true, 'clan_xp', dxp,
    'actions', (select count(*) from public.admin_actions where account_id = a.id and done_at is null));
end $$;

-- posta alma kaydı
create or replace function public.zx_mail_claim(p_id bigint, p_key text, p_mail bigint) returns jsonb
language plpgsql security definer set search_path = public as $$
declare a public.accounts := public._zx_auth(p_id, p_key); m public.mail;
begin
  update public.mail set claimed = true, read = true
  where id = p_mail and account_id = a.id and not claimed and not deleted
    and (favorite or created_at > now() - interval '30 days') returning * into m;
  if m.id is null then raise exception 'Bu posta zaten alınmış'; end if;
  perform public._zx_log(a.id, 'mail', 'Posta aldı: ' || m.title || ' (' || m.gold || ' altın, ' || m.gems || ' elmas, ' || m.items::text || ')');
  return jsonb_build_object('gold', m.gold, 'xp', m.xp, 'gems', m.gems, 'items', m.items);
end $$;

-- yakın / klan sohbetinin kaydı (genel sohbet zx_chat_post ile kaydedilir); kanal: "<sunucu>:local" ya da "clan:<id>"
create or replace function public.zx_chat_log(p_id bigint, p_key text, p_channel text, p_text text) returns boolean
language plpgsql security definer set search_path = public as $$
declare a public.accounts := public._zx_auth(p_id, p_key); t text := left(trim(p_text), 140);
begin
  if t = '' or p_channel !~ '^[a-z0-9:]{2,24}$' then return false; end if;
  if exists (select 1 from public.chat where account_id = a.id and created_at > now() - interval '1 second') then return false; end if;
  insert into public.chat (server, account_id, name, clan, text)
  values (p_channel, a.id, a.name, (select name from public.clans where id = a.clan_id), t);
  return true;
end $$;

-- ---------------------------------------------------------------- uzaktan işlemler
-- işlem: {"t":"remove_item","item":<index>,"n":N} | {"t":"clear_bag"} | {"t":"set_gold","v":N} | {"t":"kick","msg":".."} | {"t":"msg","msg":".."}
create or replace function public.zx_actions_pull(p_id bigint, p_key text) returns jsonb
language plpgsql security definer set search_path = public as $$
declare a public.accounts := public._zx_auth(p_id, p_key);
begin
  return coalesce((select jsonb_agg(jsonb_build_object('id', id, 'a', action) order by id)
    from public.admin_actions where account_id = a.id and done_at is null), '[]'::jsonb);
end $$;

create or replace function public.zx_actions_done(p_id bigint, p_key text, p_ids bigint[]) returns boolean
language plpgsql security definer set search_path = public as $$
declare a public.accounts := public._zx_auth(p_id, p_key);
begin
  update public.admin_actions set done_at = now() where account_id = a.id and id = any(p_ids) and done_at is null;
  return true;
end $$;

-- Yönetici: işlemi kuyruğa ekler; eşya silme ve altın ayarı bulut kaydına da hemen uygulanır (oyuncu çevrimdışıysa)
create or replace function public.zx_admin_action(p_id bigint, p_key text, p_target bigint, p_action jsonb) returns text
language plpgsql security definer set search_path = public as $$
declare a public.accounts := public._zx_admin(p_id, p_key); t public.accounts; k text := p_action ->> 't'; ch record; d jsonb; slots jsonb;
begin
  select * into t from public.accounts where id = p_target;
  if t.id is null then raise exception 'Oyuncu bulunamadı'; end if;
  if k not in ('remove_item', 'clear_bag', 'set_gold', 'kick', 'msg') then raise exception 'Geçersiz işlem'; end if;
  insert into public.admin_actions (account_id, action, by_name) values (t.id, p_action, a.name);
  for ch in select * from public.characters where account_id = t.id loop
    begin
      d := ch.data::jsonb;
      if k = 'set_gold' then
        d := jsonb_set(d, '{gold}', to_jsonb(greatest((p_action ->> 'v')::bigint, 0)));
      elsif k = 'clear_bag' then
        slots := (select jsonb_agg('null'::jsonb) from jsonb_array_elements(d #> '{inv,slots}'));
        d := jsonb_set(d, '{inv,slots}', coalesce(slots, '[]'::jsonb));
      elsif k = 'remove_item' then
        slots := (select jsonb_agg(case when e -> 'item' is not null and (e ->> 'item')::int = (p_action ->> 'item')::int then 'null'::jsonb else e end order by i)
                  from jsonb_array_elements(d #> '{inv,slots}') with ordinality as x(e, i));
        d := jsonb_set(d, '{inv,slots}', coalesce(slots, '[]'::jsonb));
      end if;
      if k in ('set_gold', 'clear_bag', 'remove_item') then
        update public.characters set data = d::text where account_id = ch.account_id and server = ch.server;
      end if;
    exception when others then null;  -- bozuk kayıt: yalnız kuyruk uygulanır
    end;
  end loop;
  perform public._zx_log(t.id, 'admin', a.name || ' yönetici işlemi: ' || p_action::text);
  return case k when 'remove_item' then 'Eşya silindi' when 'clear_bag' then 'Çanta boşaltıldı' when 'set_gold' then 'Altın ayarlandı'
                when 'kick' then 'Oyuncu oyundan atılacak' else 'Mesaj gönderildi' end;
end $$;

-- Yönetici: oyuncu dosyası
create or replace function public.zx_admin_player(p_id bigint, p_key text, p_target bigint) returns jsonb
language plpgsql security definer set search_path = public as $$
declare a public.accounts := public._zx_admin(p_id, p_key); t public.accounts;
begin
  select * into t from public.accounts where id = p_target;
  if t.id is null then raise exception 'Oyuncu bulunamadı'; end if;
  return public._zx_profile(t) || jsonb_build_object(
    'created_at', t.created_at, 'last_seen', t.last_seen, 'banned_until', t.banned_until, 'ban_reason', t.ban_reason,
    'email', t.email, 'google', t.google_sub is not null,
    'activity', coalesce((select jsonb_agg(jsonb_build_object('k', kind, 't', text, 'ts', (extract(epoch from created_at) * 1000)::bigint) order by id desc)
        from (select * from public.activity where account_id = t.id order by id desc limit 120) x), '[]'::jsonb),
    'chat', coalesce((select jsonb_agg(jsonb_build_object('ch', server, 't', text, 'ts', (extract(epoch from created_at) * 1000)::bigint) order by id desc)
        from (select * from public.chat where account_id = t.id order by id desc limit 120) x), '[]'::jsonb),
    'dm', coalesce((select jsonb_agg(jsonb_build_object('to', (select name from public.accounts where id = case when from_id = t.id then to_id else from_id end),
          'out', from_id = t.id, 't', text, 'ts', (extract(epoch from created_at) * 1000)::bigint) order by id desc)
        from (select * from public.dm where from_id = t.id or to_id = t.id order by id desc limit 80) x), '[]'::jsonb),
    'saves', coalesce((select jsonb_agg(jsonb_build_object('server', server, 'level', level, 'kills', kills, 'updated', updated_at,
          'gold', (case when data ~ '^\s*\{' then (data::jsonb ->> 'gold') end),
          'gems', (case when data ~ '^\s*\{' then (data::jsonb ->> 'gems') end),
          'slots', (case when data ~ '^\s*\{' then (data::jsonb #> '{inv,slots}') end)))
        from public.characters where account_id = t.id), '[]'::jsonb),
    'pending', (select count(*) from public.admin_actions where account_id = t.id and done_at is null));
end $$;

grant execute on function public.zx_chat_log(bigint, text, text, text) to anon, authenticated;
grant execute on function public.zx_actions_pull(bigint, text) to anon, authenticated;
grant execute on function public.zx_actions_done(bigint, text, bigint[]) to anon, authenticated;
grant execute on function public.zx_admin_action(bigint, text, bigint, jsonb) to anon, authenticated;
grant execute on function public.zx_admin_player(bigint, text, bigint) to anon, authenticated;

-- hesap silme talebi (Ayarlar → Yasal); yönetici 30 gün içinde siler
alter table public.accounts add column if not exists delete_requested_at timestamptz;
create or replace function public.zx_request_delete(p_id bigint, p_key text) returns boolean
language plpgsql security definer set search_path = public as $$
declare a public.accounts := public._zx_auth(p_id, p_key);
begin
  update public.accounts set delete_requested_at = now() where id = a.id;
  perform public._zx_log(a.id, 'delete', 'Hesap silme talebi');
  return true;
end $$;
grant execute on function public.zx_request_delete(bigint, text) to anon, authenticated;

-- ====================================================================================================
-- 2026-10-23 · Admin V3
-- ====================================================================================================
-- Yönetici v3: tek yönetici hesabı (ID 0), hesap silme / geri alma, anahtar sıfırlama, silme talepleri listesi.
-- ID 0 hesabının anahtarı bu dosyada YOK: anahtar yalnız bcrypt özeti olarak veritabanına yazıldı (uygulama: 20.10.2026).

alter table public.accounts add column if not exists deleted_at timestamptz;
alter table public.accounts add column if not exists deleted_reason text not null default '';

-- tek yönetici: ID 0 dışındaki herkesin yetkisi kalkar
update public.accounts set is_admin = false where id <> 0 and is_admin;

-- sahipsiz klan işareti 0 yerine -1 (0 artık yönetici hesabı)
update public.clans set owner = -1 where owner = 0;
create or replace function public.zx_clan_leave(p_id bigint, p_key text) returns jsonb
language plpgsql security definer set search_path = public as $$
declare a public.accounts := public._zx_auth(p_id, p_key); c bigint := a.clan_id; heir bigint;
begin
  update public.accounts set clan_id = null, clan_rank = 0, clan_muted_until = null where id = a.id returning * into a;
  if c is not null then
    insert into public.clan_log (clan_id, text) values (c, a.name || ' klandan ayrıldı');
    if (select owner from public.clans where id = c) = a.id then
      select id into heir from public.accounts where clan_id = c order by clan_rank desc, clan_joined_at nulls last, created_at limit 1;
      update public.clans set owner = coalesce(heir, -1) where id = c;
      if heir is not null then update public.accounts set clan_rank = 3 where id = heir; end if;
    end if;
  end if;
  return public._zx_profile(a);
end $$;

-- giriş: silinmiş hesaplar giremez
create or replace function public._zx_auth(p_id bigint, p_key text) returns public.accounts
language plpgsql security definer set search_path = public, extensions as $$
declare a public.accounts;
begin
  select * into a from public.accounts where id = p_id;
  if a.id is null or a.key_hash <> crypt(p_key, a.key_hash) then
    raise exception 'Hesap kimliği veya anahtar hatalı' using errcode = '28000';
  end if;
  if a.deleted_at is not null then
    raise exception 'Bu hesap silindi' using errcode = '28000';
  end if;
  update public.accounts set last_seen = now() where id = p_id;
  return a;
end $$;

-- yönetici yetkisi yalnız ID 0
create or replace function public._zx_admin(p_id bigint, p_key text) returns public.accounts
language plpgsql security definer set search_path = public as $$
declare a public.accounts := public._zx_auth(p_id, p_key);
begin
  if a.id <> 0 or not a.is_admin then raise exception 'Bu işlem için yönetici yetkisi gerekli'; end if;
  return a;
end $$;
revoke all on function public._zx_admin(bigint, text) from public, anon, authenticated;

-- arama: silinmiş / silme talebi bilgisi de gelir
create or replace function public.zx_admin_find(p_id bigint, p_key text, p_name text) returns jsonb
language plpgsql security definer set search_path = public as $$
declare a public.accounts := public._zx_admin(p_id, p_key);
begin
  return coalesce((select jsonb_agg(jsonb_build_object('id', t.id, 'name', t.name, 'level', public._zx_level(t.id), 'kills', public._zx_kills(t.id),
      'last_seen', t.last_seen, 'banned_until', t.banned_until, 'ban_reason', t.ban_reason, 'vip_until', t.vip_until,
      'admin', t.is_admin, 'clan', (select name from public.clans where id = t.clan_id),
      'deleted', t.deleted_at is not null, 'delete_req', t.delete_requested_at is not null))
    from (select * from public.accounts where name ilike '%' || trim(p_name) || '%' or id::text = trim(p_name) order by last_seen desc limit 20) t), '[]'::jsonb);
end $$;

-- hesap silme (geri alınabilir): giriş kapanır, klandan çıkar, Google bağı kalkar
create or replace function public.zx_admin_delete(p_id bigint, p_key text, p_target bigint, p_reason text) returns text
language plpgsql security definer set search_path = public as $$
declare a public.accounts := public._zx_admin(p_id, p_key); t public.accounts; c bigint;
begin
  select * into t from public.accounts where id = p_target;
  if t.id is null then raise exception 'Oyuncu bulunamadı'; end if;
  if t.id = 0 or t.is_admin then raise exception 'Yönetici hesabı silinemez'; end if;
  if t.deleted_at is not null then raise exception 'Hesap zaten silinmiş'; end if;
  c := t.clan_id;
  update public.accounts set deleted_at = now(), deleted_reason = left(coalesce(p_reason, ''), 120),
    clan_id = null, clan_rank = 0, google_sub = null where id = t.id;
  if c is not null and (select owner from public.clans where id = c) = t.id then
    update public.clans set owner = coalesce((select id from public.accounts where clan_id = c
      order by clan_rank desc, clan_joined_at nulls last, created_at limit 1), -1) where id = c;
  end if;
  perform public._zx_log(t.id, 'admin', a.name || ' hesabı sildi: ' || coalesce(p_reason, ''));
  return t.name || ' hesabı silindi';
end $$;

create or replace function public.zx_admin_restore(p_id bigint, p_key text, p_target bigint) returns text
language plpgsql security definer set search_path = public as $$
declare a public.accounts := public._zx_admin(p_id, p_key); t public.accounts;
begin
  update public.accounts set deleted_at = null, deleted_reason = '', delete_requested_at = null
  where id = p_target and deleted_at is not null returning * into t;
  if t.id is null then raise exception 'Silinmiş hesap bulunamadı'; end if;
  perform public._zx_log(t.id, 'admin', a.name || ' hesabı geri getirdi');
  return t.name || ' hesabı geri getirildi';
end $$;

-- anahtar sıfırlama: yeni anahtar yöneticiye döner (oyuncuya iletilir)
create or replace function public.zx_admin_reset_key(p_id bigint, p_key text, p_target bigint) returns text
language plpgsql security definer set search_path = public, extensions as $$
declare a public.accounts := public._zx_admin(p_id, p_key); t public.accounts; k text := public._zx_key();
begin
  if p_target = 0 then raise exception 'Yönetici anahtarı buradan değişmez'; end if;
  update public.accounts set key_hash = crypt(k, gen_salt('bf', 8)), key_changed_at = now() where id = p_target returning * into t;
  if t.id is null then raise exception 'Oyuncu bulunamadı'; end if;
  perform public._zx_log(t.id, 'admin', a.name || ' anahtarı sıfırladı');
  return k;
end $$;

-- silme talepleri
create or replace function public.zx_admin_delete_requests(p_id bigint, p_key text) returns jsonb
language plpgsql security definer set search_path = public as $$
declare a public.accounts := public._zx_admin(p_id, p_key);
begin
  return coalesce((select jsonb_agg(jsonb_build_object('id', t.id, 'name', t.name, 'level', public._zx_level(t.id),
      'at', (extract(epoch from t.delete_requested_at) * 1000)::bigint) order by t.delete_requested_at)
    from public.accounts t where t.delete_requested_at is not null and t.deleted_at is null), '[]'::jsonb);
end $$;

grant execute on function public.zx_admin_find(bigint, text, text) to anon, authenticated;
grant execute on function public.zx_admin_delete(bigint, text, bigint, text) to anon, authenticated;
grant execute on function public.zx_admin_restore(bigint, text, bigint) to anon, authenticated;
grant execute on function public.zx_admin_reset_key(bigint, text, bigint) to anon, authenticated;
grant execute on function public.zx_admin_delete_requests(bigint, text) to anon, authenticated;

-- oyuncu dosyası: silinme durumu da gelir
create or replace function public.zx_admin_player(p_id bigint, p_key text, p_target bigint) returns jsonb
language plpgsql security definer set search_path = public as $$
declare a public.accounts := public._zx_admin(p_id, p_key); t public.accounts;
begin
  select * into t from public.accounts where id = p_target;
  if t.id is null then raise exception 'Oyuncu bulunamadı'; end if;
  return public._zx_profile(t) || jsonb_build_object(
    'created_at', t.created_at, 'last_seen', t.last_seen, 'banned_until', t.banned_until, 'ban_reason', t.ban_reason,
    'email', t.email, 'google', t.google_sub is not null,
    'activity', coalesce((select jsonb_agg(jsonb_build_object('k', kind, 't', text, 'ts', (extract(epoch from created_at) * 1000)::bigint) order by id desc)
        from (select * from public.activity where account_id = t.id order by id desc limit 120) x), '[]'::jsonb),
    'chat', coalesce((select jsonb_agg(jsonb_build_object('ch', server, 't', text, 'ts', (extract(epoch from created_at) * 1000)::bigint) order by id desc)
        from (select * from public.chat where account_id = t.id order by id desc limit 120) x), '[]'::jsonb),
    'dm', coalesce((select jsonb_agg(jsonb_build_object('to', (select name from public.accounts where id = case when from_id = t.id then to_id else from_id end),
          'out', from_id = t.id, 't', text, 'ts', (extract(epoch from created_at) * 1000)::bigint) order by id desc)
        from (select * from public.dm where from_id = t.id or to_id = t.id order by id desc limit 80) x), '[]'::jsonb),
    'saves', coalesce((select jsonb_agg(jsonb_build_object('server', server, 'level', level, 'kills', kills, 'updated', updated_at,
          'gold', (case when data ~ '^\s*\{' then (data::jsonb ->> 'gold') end),
          'gems', (case when data ~ '^\s*\{' then (data::jsonb ->> 'gems') end),
          'slots', (case when data ~ '^\s*\{' then (data::jsonb #> '{inv,slots}') end)))
        from public.characters where account_id = t.id), '[]'::jsonb),
    'deleted', t.deleted_at is not null, 'deleted_reason', t.deleted_reason, 'delete_req', t.delete_requested_at is not null,
    'pending', (select count(*) from public.admin_actions where account_id = t.id and done_at is null));
end $$;

-- profil: Google bağlı mı (Ayarlar → Hesap doğru durumu gösterir)
CREATE OR REPLACE FUNCTION public._zx_profile(a accounts)
 RETURNS jsonb
 LANGUAGE sql
 STABLE SECURITY DEFINER
 SET search_path TO 'public'
AS $function$
  select jsonb_build_object(
    'id', a.id, 'name', a.name, 'admin', a.is_admin, 'avatar', a.avatar, 'frame', a.frame,
    'vip', a.vip_until is not null and a.vip_until > now(), 'vip_until', a.vip_until,
    'clan', (select public._zx_clan_json(c) || jsonb_build_object('owner', c.owner = a.id, 'rank', a.clan_rank,
               'rank_name', public._zx_rank_name(a.clan_rank), 'muted_until', a.clan_muted_until)
             from public.clans c where c.id = a.clan_id),
    'chars', coalesce((select jsonb_object_agg(server, level) from public.characters where account_id = a.id), '{}'::jsonb),
    'level', public._zx_level(a.id), 'kills', public._zx_kills(a.id), 'tags', public._zx_tags(a.id),
    'unread', (select count(*) from public.mail m where m.account_id = a.id and not m.read and not m.deleted and (m.favorite or m.created_at > now() - interval '30 days')),
    'friend_req', (select count(*) from public.friends f where f.b = a.id and not f.accepted and not f.removed),
    'dm_unread', (select count(*) from public.dm d where d.to_id = a.id and not d.read),
    'invites', (select count(*) from public.clan_invites i where i.account_id = a.id),
    'key_changed_at', a.key_changed_at,
    'google', a.google_sub is not null)
$function$;

-- ====================================================================================================
-- 2026-10-24 · State Bases
-- ====================================================================================================
-- V8 devlet üsleri: sunucu başına 50 üs. Sahiplik, ödül ve süreler burada; zaman okuma anında işlenir (cron yok).
-- Kurallar: devlet üssü hiçbir şey vermez. Klan üssü dakikada 60 klan tecrübesi verir; ödül süresi dolduğunda üs hâlâ
-- klandaysa eşya klan deposuna düşer ve yeni ödül/süre başlar; sahiplik başka klan alana kadar sürer.

create table if not exists public.state_bases (
  server text not null,
  id int not null check (id between 0 and 49),
  owner_clan bigint references public.clans(id) on delete set null,
  captured_at timestamptz,
  captured_by bigint references public.accounts(id) on delete set null,
  reward text not null,
  reward_n int not null default 1,
  reward_until timestamptz not null,
  xp_paid_until timestamptz,
  primary key (server, id)
);
alter table public.state_bases enable row level security;

create table if not exists public.base_captures (
  id bigint generated always as identity primary key,
  server text not null,
  base int not null,
  account_id bigint not null references public.accounts(id) on delete cascade,
  clan_id bigint,
  created_at timestamptz not null default now()
);
create index if not exists base_captures_acc on public.base_captures (account_id, created_at desc);
alter table public.base_captures enable row level security;

-- ödül havuzu (tekrar = ağırlık): eşya, adet, süre (dk)
create or replace function public._zx_base_reward(out item text, out n int, out mins int)
language sql volatile set search_path = public as $$
  select r.item, r.n, r.mins from (values
    ('titan_shard', 1, 20),
    ('potion_heal', 2, 10), ('potion_heal', 2, 10),
    ('potion_speed', 2, 10), ('potion_power', 2, 10),
    ('medkit', 3, 15), ('medkit', 3, 15),
    ('dark_crystal', 1, 25),
    ('electronics', 5, 12),
    ('battery', 4, 12)
  ) as r(item, n, mins) order by random() limit 1
$$;

create or replace function public._zx_item_tr(i text) returns text
language sql immutable as $$
  select case i when 'titan_shard' then 'Titan Parçası' when 'potion_heal' then 'Can İksiri' when 'potion_speed' then 'Hız İksiri'
    when 'potion_power' then 'Güç İksiri' when 'medkit' then 'İlk Yardım Kiti' when 'dark_crystal' then 'Kara Kristal'
    when 'electronics' then 'Elektronik Parça' when 'battery' then 'Pil' else i end
$$;

-- klan tecrübesi ekle (haftalık sıralamaya ele geçiren üyenin adına) + seviye atlama ödülü
create or replace function public._zx_clan_add_xp(p_clan bigint, p_acc bigint, p_xp bigint) returns void
language plpgsql security definer set search_path = public as $$
declare c public.clans; lvl int;
begin
  if p_xp <= 0 then return; end if;
  if p_acc is not null and exists (select 1 from public.accounts where id = p_acc) then
    insert into public.clan_xp (clan_id, account_id, week, xp, kills) values (p_clan, p_acc, public._zx_week(), p_xp, 0)
    on conflict (clan_id, account_id, week) do update set xp = public.clan_xp.xp + excluded.xp;
  end if;
  update public.clans set xp_total = xp_total + p_xp where id = p_clan returning * into c;
  if c.id is null then return; end if;
  lvl := c.level;
  while lvl < 9 and c.xp_total >= public._zx_clan_need(lvl + 1) loop lvl := lvl + 1; end loop;
  if lvl > c.level then
    update public.clans set level = lvl where id = c.id;
    insert into public.mail (account_id, sender, title, body, gems, kind)
    select id, c.name, 'Klan Seviye ' || lvl || ': ' || public._zx_clan_title(lvl),
      'Klanın ' || lvl || '. seviyeye ulaştı! Ödülün hesabına bağlıdır, takas edilemez. Üye sınırı: ' || public._zx_clan_cap(lvl) || '.',
      25 * lvl, 'clan'
    from public.accounts where clan_id = c.id;
    insert into public.clan_log (clan_id, text) values (c.id, 'Klan ' || lvl || '. seviyeye ulaştı (' || public._zx_clan_title(lvl) || ')');
  end if;
end $$;

-- geçen zamanı işle: üsleri oluştur, klan tecrübesini öde, süresi dolan ödülleri depoya koy ve yenisini başlat
create or replace function public._zx_bases_tick(p_server text) returns void
language plpgsql security definer set search_path = public as $$
declare b public.state_bases; r record; mins bigint; k int; paid timestamptz;
begin
  if p_server is null or p_server not in ('n1', 'n2', 'n3', 'hc') then raise exception 'Geçersiz sunucu'; end if;
  insert into public.state_bases (server, id, reward, reward_n, reward_until)
  select p_server, g, x.item, x.n, now() + make_interval(mins => x.mins + (g % 7))
  from generate_series(0, 49) g, lateral public._zx_base_reward() x
  on conflict do nothing;
  for b in select * from public.state_bases where server = p_server order by id for update loop
    -- klan tecrübesi: dakikada 60
    if b.owner_clan is not null then
      paid := coalesce(b.xp_paid_until, b.captured_at, now());
      mins := floor(extract(epoch from (now() - paid)) / 60);
      if mins > 0 then
        perform public._zx_clan_add_xp(b.owner_clan, b.captured_by, least(mins, 10080) * 60);
        b.xp_paid_until := paid + make_interval(mins => mins::int);
      end if;
    end if;
    -- ödüller: süre dolduğunda sahibi olan klan alır (devlet üssü vermez)
    k := 0;
    while b.reward_until <= now() and k < 30 loop
      if b.owner_clan is not null and b.captured_at <= b.reward_until then
        insert into public.clan_depot (clan_id, item, n) values (b.owner_clan, b.reward, b.reward_n)
        on conflict (clan_id, item) do update set n = public.clan_depot.n + excluded.n;
        insert into public.clan_log (clan_id, text)
        values (b.owner_clan, 'Devlet Üssü ' || (b.id + 1) || ': ' || b.reward_n || '× ' || public._zx_item_tr(b.reward) || ' klan deposuna geldi');
      end if;
      select * into r from public._zx_base_reward();
      b.reward := r.item; b.reward_n := r.n;
      b.reward_until := b.reward_until + make_interval(mins => r.mins);
      k := k + 1;
    end loop;
    if b.reward_until <= now() then
      -- çok uzun süre kimse bakmadıysa yakala (birikmiş ödül verilmez)
      select * into r from public._zx_base_reward();
      b.reward := r.item; b.reward_n := r.n; b.reward_until := now() + make_interval(mins => r.mins);
    end if;
    update public.state_bases set reward = b.reward, reward_n = b.reward_n, reward_until = b.reward_until, xp_paid_until = b.xp_paid_until
    where server = b.server and id = b.id;
  end loop;
end $$;
revoke all on function public._zx_bases_tick(text) from public, anon, authenticated;
revoke all on function public._zx_clan_add_xp(bigint, bigint, bigint) from public, anon, authenticated;

create or replace function public._zx_bases_json(p_server text) returns jsonb
language sql stable security definer set search_path = public as $$
  select jsonb_build_object(
    'now', (extract(epoch from now()) * 1000)::bigint,
    'bases', coalesce((select jsonb_agg(jsonb_build_object(
        'id', b.id, 'owner', coalesce(b.owner_clan, 0), 'name', coalesce(c.name, ''), 'color', coalesce(c.color, 0),
        'reward', b.reward, 'n', b.reward_n, 'end', (extract(epoch from b.reward_until) * 1000)::bigint,
        'cap', coalesce((extract(epoch from b.captured_at) * 1000)::bigint, 0)) order by b.id)
      from public.state_bases b left join public.clans c on c.id = b.owner_clan where b.server = p_server), '[]'::jsonb))
$$;

-- herkes okuyabilir (misafir de haritada görür); okuma geçen zamanı işler
create or replace function public.zx_bases(p_server text) returns jsonb
language plpgsql security definer set search_path = public as $$
begin
  perform public._zx_bases_tick(p_server);
  return public._zx_bases_json(p_server);
end $$;

-- ele geçirme: klan üyesi, Sv10+, üs başka klanda/devlette, son 90 sn'de el değiştirmemiş, oyuncu başına dakikada 1
create or replace function public.zx_base_capture(p_id bigint, p_key text, p_server text, p_base int) returns jsonb
language plpgsql security definer set search_path = public as $$
declare a public.accounts := public._zx_auth(p_id, p_key); b public.state_bases; lv int; old_name text; cname text;
begin
  if a.clan_id is null then raise exception 'Üs ele geçirmek için bir klanda olmalısın'; end if;
  if p_base is null or p_base < 0 or p_base > 49 then raise exception 'Geçersiz üs'; end if;
  select level into lv from public.characters where account_id = a.id and server = p_server;
  if coalesce(lv, 0) < 10 then raise exception 'Üs baskını için en az 10. seviye olmalısın'; end if;
  if exists (select 1 from public.base_captures where account_id = a.id and created_at > now() - interval '60 seconds') then
    raise exception 'Çok sık deniyorsun, biraz bekle';
  end if;
  perform public._zx_bases_tick(p_server);  -- eski sahibin tecrübesi/ödülü şimdiye kadar ödenir
  select * into b from public.state_bases where server = p_server and id = p_base for update;
  if b.owner_clan = a.clan_id then raise exception 'Bu üs zaten klanının'; end if;
  if b.captured_at is not null and b.captured_at > now() - interval '90 seconds' then
    raise exception 'Üs az önce el değiştirdi, biraz bekle';
  end if;
  select name into old_name from public.clans where id = b.owner_clan;
  select name into cname from public.clans where id = a.clan_id;
  update public.state_bases set owner_clan = a.clan_id, captured_at = now(), captured_by = a.id, xp_paid_until = now()
  where server = p_server and id = p_base;
  insert into public.base_captures (server, base, account_id, clan_id) values (p_server, p_base, a.id, a.clan_id);
  insert into public.clan_log (clan_id, text) values (a.clan_id, a.name || ' Devlet Üssü ' || (p_base + 1) || '''ü ele geçirdi');
  if b.owner_clan is not null then
    insert into public.clan_log (clan_id, text) values (b.owner_clan, 'Devlet Üssü ' || (p_base + 1) || ' kaybedildi: ' || coalesce(cname, '?') || ' aldı');
  end if;
  perform public._zx_log(a.id, 'base', 'Devlet Üssü ' || (p_base + 1) || ' ele geçirildi (' || coalesce(old_name, 'Devlet') || ' → ' || coalesce(cname, '?') || ')');
  return public._zx_bases_json(p_server);
end $$;

grant execute on function public.zx_bases(text) to anon, authenticated;
grant execute on function public.zx_base_capture(bigint, text, text, int) to anon, authenticated;

-- ====================================================================================================
-- 2026-10-25 · Online Session
-- ====================================================================================================
-- V9: tamamen çevrimiçi oyun. Oturum (tek cihaz), nabız, imzalı ve doğrulanan kayıt, cihaz izi, hile kayıtları,
-- sunucu kayıtlı elmas defteri ve emanetli (escrow) takas.

-- ================================================================ tablolar
create table if not exists public.sessions (
  account_id bigint primary key references public.accounts(id) on delete cascade,
  sid uuid not null,
  secret text not null,
  server text not null,
  device text not null default '',
  started_at timestamptz not null default now(),
  last_beat timestamptz not null default now(),
  seq bigint not null default 0,
  last_save timestamptz,
  game_time double precision not null default 0
);
alter table public.sessions enable row level security;

create table if not exists public.devices (
  account_id bigint not null references public.accounts(id) on delete cascade,
  device text not null,
  model text not null default '',
  info jsonb not null default '{}',
  first_seen timestamptz not null default now(),
  last_seen timestamptz not null default now(),
  primary key (account_id, device)
);
create index if not exists devices_dev on public.devices (device);
alter table public.devices enable row level security;

create table if not exists public.banned_devices (
  device text primary key,
  reason text not null default '',
  active boolean not null default true,
  created_at timestamptz not null default now()
);
alter table public.banned_devices enable row level security;

create table if not exists public.cheat_flags (
  id bigint generated always as identity primary key,
  account_id bigint not null references public.accounts(id) on delete cascade,
  kind text not null,
  detail text not null default '',
  created_at timestamptz not null default now()
);
create index if not exists cheat_flags_acc on public.cheat_flags (account_id, id desc);
alter table public.cheat_flags enable row level security;

-- sunucunun verdiği elmas / altın / eşya (posta, etkinlik, klan, takas): kayıt doğrulamasında "meşru kazanç" sayılır
create table if not exists public.grants (
  id bigint generated always as identity primary key,
  account_id bigint not null references public.accounts(id) on delete cascade,
  gems int not null default 0,
  gold bigint not null default 0,
  levels int not null default 0,
  note text not null default '',
  created_at timestamptz not null default now()
);
create index if not exists grants_acc on public.grants (account_id, created_at desc);
alter table public.grants enable row level security;

-- emanetli takas
create table if not exists public.trades (
  id bigint generated always as identity primary key,
  a bigint not null references public.accounts(id) on delete cascade,
  b bigint not null references public.accounts(id) on delete cascade,
  server text not null,
  a_items jsonb not null default '[]',
  b_items jsonb not null default '[]',
  a_ready boolean not null default false,
  b_ready boolean not null default false,
  a_claimed boolean not null default false,
  b_claimed boolean not null default false,
  state text not null default 'open' check (state in ('open', 'done', 'cancel')),
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now()
);
create index if not exists trades_a on public.trades (a, id desc);
create index if not exists trades_b on public.trades (b, id desc);
alter table public.trades enable row level security;

alter table public.characters add column if not exists play_seconds bigint not null default 0;

-- ================================================================ yardımcılar
create or replace function public._zx_flag(p bigint, k text, d text) returns void
language sql security definer set search_path = public as $$
  insert into public.cheat_flags (account_id, kind, detail) values (p, k, left(d, 400))
$$;
revoke all on function public._zx_flag(bigint, text, text) from public, anon, authenticated;

create or replace function public._zx_maint_check(a public.accounts) returns void
language plpgsql security definer set search_path = public as $$
declare v jsonb;
begin
  select value into v from public.app_config where key = 'maintenance';
  if coalesce((v ->> 'on')::boolean, false) and not (a.id = 0 and a.is_admin) then
    raise exception 'BAKIM|%', coalesce(v ->> 'msg', '') using errcode = '28000';
  end if;
end $$;
revoke all on function public._zx_maint_check(public.accounts) from public, anon, authenticated;

-- kayıttaki bir eşyanın toplamı (çanta + sandıklar)
create or replace function public._zx_item_total(d jsonb, item int) returns bigint
language sql immutable as $$
  select coalesce((select sum((e ->> 'count')::bigint) from jsonb_array_elements(coalesce(d #> '{inv,slots}', '[]')) e
                   where jsonb_typeof(e) = 'object' and (e ->> 'item')::int = item), 0)
       + coalesce((select sum((e ->> 'count')::bigint)
                   from jsonb_array_elements(coalesce(d -> 'chests', '[]')) c,
                        jsonb_array_elements(coalesce(c -> 'slots', '[]')) e
                   where jsonb_typeof(e) = 'object' and (e ->> 'item')::int = item), 0)
$$;

-- oturum doğrulama: geçerli oturum + nabız 90 sn içinde
create or replace function public._zx_session(a public.accounts, p_sid uuid) returns public.sessions
language plpgsql security definer set search_path = public as $$
declare s public.sessions;
begin
  select * into s from public.sessions where account_id = a.id;
  if s.account_id is null or s.sid <> p_sid then
    raise exception 'OTURUM|Hesabına başka bir cihazdan girildi' using errcode = '28000';
  end if;
  if s.last_beat < now() - interval '90 seconds' then
    raise exception 'OTURUM|Bağlantı koptu, yeniden gir' using errcode = '28000';
  end if;
  return s;
end $$;
revoke all on function public._zx_session(public.accounts, uuid) from public, anon, authenticated;

-- ================================================================ oturum
-- Oyuna giriş: bakım/yasak/cihaz yasağı kontrolü, cihaz kaydı, tek cihaz (eski oturum düşer), sunucudaki kayıt döner.
create or replace function public.zx_session_start(p_id bigint, p_key text, p_server text, p_device jsonb) returns jsonb
language plpgsql security definer set search_path = public, extensions as $$
declare a public.accounts := public._zx_auth(p_id, p_key); dev text := left(coalesce(p_device ->> 'id', ''), 80);
        s public.sessions; ch public.characters; br public.banned_devices;
begin
  perform public._zx_maint_check(a);
  if p_server not in ('n1', 'n2', 'n3', 'hc') then raise exception 'Geçersiz sunucu'; end if;
  if dev = '' then raise exception 'Cihaz doğrulanamadı'; end if;
  select * into br from public.banned_devices where device = dev and active;
  if br.device is not null and a.id <> 0 then
    raise exception 'BAN|Kalıcı|Bu cihaz yasaklı: %', br.reason using errcode = '28000';
  end if;
  -- istemci katmanları: imza, hata ayıklayıcı, kanca (Frida/Xposed) → giriş yok; root/emülatör → yalnız kayıt
  if coalesce((p_device ->> 'sig')::boolean, true) = false or coalesce((p_device ->> 'hook')::boolean, false)
     or coalesce((p_device ->> 'dbg')::boolean, false) then
    perform public._zx_flag(a.id, 'client', 'Giriş reddedildi: ' || p_device::text);
    if a.id <> 0 then raise exception 'Güvenlik kontrolü başarısız: uygulama değiştirilmiş ya da izleniyor'; end if;
  end if;
  if coalesce((p_device ->> 'root')::boolean, false) or coalesce((p_device ->> 'emu')::boolean, false) then
    if not exists (select 1 from public.cheat_flags where account_id = a.id and kind = 'device' and created_at > now() - interval '1 day') then
      perform public._zx_flag(a.id, 'device', 'Root/Emülatör: ' || p_device::text);
    end if;
  end if;
  insert into public.devices (account_id, device, model, info) values (a.id, dev, left(coalesce(p_device ->> 'model', ''), 80), p_device)
  on conflict (account_id, device) do update set last_seen = now(), info = excluded.info, model = excluded.model;
  insert into public.sessions (account_id, sid, secret, server, device, started_at, last_beat, seq, last_save, game_time)
  values (a.id, gen_random_uuid(), encode(gen_random_bytes(24), 'hex'), p_server, dev, now(), now(), 0, null, 0)
  on conflict (account_id) do update set sid = excluded.sid, secret = excluded.secret, server = excluded.server, device = excluded.device,
    started_at = now(), last_beat = now(), seq = 0, last_save = null, game_time = 0
  returning * into s;
  select * into ch from public.characters where account_id = a.id and server = p_server;
  perform public._zx_log(a.id, 'session', 'Oyuna girdi (' || p_server || ', ' || coalesce(p_device ->> 'model', '?') || ')');
  return jsonb_build_object('sid', s.sid, 'secret', s.secret, 'data', coalesce(ch.data, ''), 'time', (extract(epoch from now()) * 1000)::bigint,
    'admin', a.id = 0 and a.is_admin);
end $$;

-- Nabız (15 sn'de bir): oturum, bakım, yasak; hız hilesi kontrolü (oyun saati gerçek saatten hızlı akamaz)
create or replace function public.zx_heartbeat(p_id bigint, p_key text, p_sid uuid, p_game_time double precision) returns jsonb
language plpgsql security definer set search_path = public as $$
declare a public.accounts := public._zx_auth(p_id, p_key); s public.sessions; wall double precision; dg double precision;
begin
  perform public._zx_maint_check(a);
  select * into s from public.sessions where account_id = a.id;
  if s.account_id is null or s.sid <> p_sid then
    raise exception 'OTURUM|Hesabına başka bir cihazdan girildi' using errcode = '28000';
  end if;
  wall := extract(epoch from now() - s.last_beat);
  dg := p_game_time - s.game_time;
  if s.game_time > 0 and dg > wall * 1.25 + 8 and a.id <> 0 then
    perform public._zx_flag(a.id, 'speed', 'Oyun saati ' || round(dg::numeric, 1) || ' sn, gerçek ' || round(wall::numeric, 1) || ' sn');
  end if;
  update public.sessions set last_beat = now(), game_time = greatest(p_game_time, 0) where account_id = a.id;
  return jsonb_build_object('ok', true, 'time', (extract(epoch from now()) * 1000)::bigint,
    'actions', (select count(*) from public.admin_actions where account_id = a.id and done_at is null),
    'trade', (select t.id from public.trades t where ((t.a = a.id and not t.a_claimed) or (t.b = a.id and not t.b_claimed))
               and t.state in ('done', 'cancel') order by t.id desc limit 1));
end $$;

create or replace function public.zx_session_end(p_id bigint, p_key text, p_sid uuid) returns boolean
language plpgsql security definer set search_path = public as $$
declare a public.accounts := public._zx_auth(p_id, p_key);
begin
  update public.sessions set last_beat = now() - interval '1 hour' where account_id = a.id and sid = p_sid;
  return true;
end $$;

-- ================================================================ doğrulanan kayıt
-- İmza: hmac_sha256(secret, seq || ':' || data). Kurallar (yönetici hariç):
--  - oturum geçerli, seq artıyor, imza doğru
--  - elmas artışı ≤ sunucunun verdiği elmas + 3 + dakika başı 2
--  - altın artışı ≤ sunucunun verdiği altın + 3000 + dakika başı 4000
--  - seviye artışı ≤ 2 + dakika başı 1
-- İhlalde kayıt reddedilir, hile kaydı düşer, istemci sunucudaki son kayda geri döner.
create or replace function public.zx_save3(p_id bigint, p_key text, p_sid uuid, p_seq bigint, p_sig text,
  p_level int, p_data text, p_kills int, p_xp bigint) returns jsonb
language plpgsql security definer set search_path = public, extensions as $$
declare a public.accounts := public._zx_auth(p_id, p_key); s public.sessions; old public.characters; d jsonb; od jsonb;
        mins double precision; g_gems bigint; g_gold bigint; g_lv bigint; bad text := ''; r jsonb; pt bigint;
begin
  perform public._zx_maint_check(a);
  s := public._zx_session(a, p_sid);
  if p_seq <= s.seq then raise exception 'Eski kayıt'; end if;
  if encode(hmac(p_seq::text || ':' || p_data, s.secret, 'sha256'), 'hex') <> lower(coalesce(p_sig, '')) then
    perform public._zx_flag(a.id, 'sig', 'Kayıt imzası tutmadı');
    raise exception 'HILE|Kayıt imzası geçersiz';
  end if;
  begin d := p_data::jsonb; exception when others then raise exception 'Bozuk kayıt'; end;
  select * into old from public.characters where account_id = a.id and server = s.server;
  if old.account_id is not null and old.data ~ '^\s*\{' and a.id <> 0 then
    od := old.data::jsonb;
    mins := greatest(extract(epoch from now() - greatest(old.updated_at, s.started_at - interval '10 minutes')) / 60.0, 0.25);
    select coalesce(sum(gems), 0), coalesce(sum(gold), 0), coalesce(sum(levels), 0) into g_gems, g_gold, g_lv
      from public.grants where account_id = a.id and created_at > old.updated_at - interval '5 seconds';
    if coalesce((d ->> 'gems')::bigint, 0) - coalesce((od ->> 'gems')::bigint, 0) > g_gems + 3 + mins * 2 then
      bad := bad || 'elmas +' || (coalesce((d ->> 'gems')::bigint, 0) - coalesce((od ->> 'gems')::bigint, 0)) || '; ';
    end if;
    if coalesce((d ->> 'gold')::bigint, 0) - coalesce((od ->> 'gold')::bigint, 0) > g_gold + 3000 + mins * 4000 then
      bad := bad || 'altın +' || (coalesce((d ->> 'gold')::bigint, 0) - coalesce((od ->> 'gold')::bigint, 0)) || '; ';
    end if;
    if p_level - old.level > g_lv + 2 + floor(mins) then
      bad := bad || 'seviye ' || old.level || '→' || p_level || '; ';
    end if;
    if bad <> '' then
      perform public._zx_flag(a.id, 'save', bad || round(mins::numeric, 1) || ' dk');
      update public.sessions set seq = p_seq where account_id = a.id;
      return jsonb_build_object('ok', false, 'rollback', old.data, 'msg', 'Kayıt sunucuda doğrulanamadı, son geçerli kayda dönüldü');
    end if;
  end if;
  pt := greatest(coalesce((d ->> 'play_time')::double precision, 0)::bigint, 0);
  update public.sessions set seq = p_seq, last_save = now(), last_beat = now() where account_id = a.id;
  r := public.zx_save2(p_id, p_key, s.server, p_level, p_data, p_kills, p_xp);
  update public.characters set play_seconds = greatest(play_seconds, pt) where account_id = a.id and server = s.server;
  perform public._zx_char_counters(a.id, s.server, d);
  return r;
end $$;

-- posta alındığında meşru kazanç defterine yazılır (elmas/altın/XP seviyesi)
create or replace function public.zx_mail_claim(p_id bigint, p_key text, p_mail bigint) returns jsonb
language plpgsql security definer set search_path = public as $$
declare a public.accounts := public._zx_auth(p_id, p_key); m public.mail;
begin
  update public.mail set claimed = true, read = true
  where id = p_mail and account_id = a.id and not claimed and not deleted
    and (favorite or created_at > now() - interval '30 days') returning * into m;
  if m.id is null then raise exception 'Bu posta zaten alınmış'; end if;
  insert into public.grants (account_id, gems, gold, levels, note)
  values (a.id, m.gems, m.gold, case when m.xp > 0 then 3 + m.xp / 5000 else 0 end, 'posta ' || m.id);
  perform public._zx_log(a.id, 'mail', 'Posta aldı: ' || m.title || ' (' || m.gold || ' altın, ' || m.gems || ' elmas, ' || m.items::text || ')');
  return jsonb_build_object('gold', m.gold, 'xp', m.xp, 'gems', m.gems, 'items', m.items);
end $$;

-- ================================================================ emanetli takas
-- 1) A, B'ye takas açar (ikisi de aynı sunucuda oturumda). 2) Her biri teklifini "hazır"la gönderir: teklif edilen eşyalar
-- istemcide çantadan düşülmüş kayıtla birlikte gelir; sunucu eski kayıtta o eşyaların gerçekten olduğunu ve yeni kayıtta
-- tam o kadar azaldığını doğrular (eşya sunucuda emanette). 3) İki taraf da hazırsa takas biter; her taraf karşı tarafın
-- eşyasını bir kez alır (zx_trade_claim). İptalde herkes kendi emanetini geri alır.
create or replace function public.zx_trade_open(p_id bigint, p_key text, p_sid uuid, p_other bigint) returns bigint
language plpgsql security definer set search_path = public as $$
declare a public.accounts := public._zx_auth(p_id, p_key); s public.sessions; o public.sessions; tid bigint;
begin
  s := public._zx_session(a, p_sid);
  select * into o from public.sessions where account_id = p_other and last_beat > now() - interval '90 seconds';
  if o.account_id is null or o.server <> s.server then raise exception 'Oyuncu çevrimiçi değil'; end if;
  if p_other = a.id then raise exception 'Kendinle takas yapamazsın'; end if;
  update public.trades t set state = 'cancel', updated_at = now()
  where t.state = 'open' and (t.a = a.id or t.b = a.id) and not t.a_ready and not t.b_ready;
  insert into public.trades (a, b, server) values (a.id, p_other, s.server) returning id into tid;
  return tid;
end $$;

create or replace function public.zx_trade_ready(p_id bigint, p_key text, p_sid uuid, p_trade bigint, p_items jsonb,
  p_seq bigint, p_sig text, p_level int, p_data text, p_kills int, p_xp bigint) returns jsonb
language plpgsql security definer set search_path = public, extensions as $$
declare a public.accounts := public._zx_auth(p_id, p_key); s public.sessions; t public.trades; old public.characters;
        od jsonb; nd jsonb; it jsonb; idx int; n bigint; side text; have bigint; now_have bigint;
begin
  s := public._zx_session(a, p_sid);
  select * into t from public.trades where id = p_trade for update;
  if t.id is null or t.state <> 'open' then raise exception 'Takas kapandı'; end if;
  if t.a = a.id then side := 'a'; elsif t.b = a.id then side := 'b'; else raise exception 'Bu takas senin değil'; end if;
  if (side = 'a' and t.a_ready) or (side = 'b' and t.b_ready) then raise exception 'Teklifin zaten kilitli'; end if;
  if jsonb_typeof(coalesce(p_items, '[]')) <> 'array' or jsonb_array_length(coalesce(p_items, '[]')) > 12 then raise exception 'Geçersiz teklif'; end if;
  select * into old from public.characters where account_id = a.id and server = s.server;
  if old.account_id is null then raise exception 'Önce oyunu kaydet'; end if;
  od := old.data::jsonb;
  begin nd := p_data::jsonb; exception when others then raise exception 'Bozuk kayıt'; end;
  for it in select * from jsonb_array_elements(coalesce(p_items, '[]')) loop
    idx := (it ->> 'item')::int; n := (it ->> 'n')::bigint;
    if idx is null or n is null or n <= 0 or n > 9999999 then raise exception 'Geçersiz eşya'; end if;
    -- -1 = altın
    if idx = -1 then
      have := coalesce((od ->> 'gold')::bigint, 0); now_have := coalesce((nd ->> 'gold')::bigint, 0);
    else
      have := public._zx_item_total(od, idx); now_have := public._zx_item_total(nd, idx);
    end if;
    if have < n then
      perform public._zx_flag(a.id, 'trade', 'Olmayan eşya teklif edildi: #' || idx || ' x' || n);
      raise exception 'Teklif ettiğin eşya çantanda yok';
    end if;
    if now_have <> have - n then raise exception 'Eşya emanete alınamadı, tekrar dene'; end if;
  end loop;
  perform public.zx_save3(p_id, p_key, p_sid, p_seq, p_sig, p_level, p_data, p_kills, p_xp);
  if side = 'a' then update public.trades set a_items = p_items, a_ready = true, updated_at = now() where id = t.id returning * into t;
  else update public.trades set b_items = p_items, b_ready = true, updated_at = now() where id = t.id returning * into t; end if;
  if t.a_ready and t.b_ready then
    update public.trades set state = 'done', updated_at = now() where id = t.id returning * into t;
    perform public._zx_log(t.a, 'trade', 'Takas #' || t.id || ' tamamlandı: verdi ' || t.a_items::text || ', aldı ' || t.b_items::text);
    perform public._zx_log(t.b, 'trade', 'Takas #' || t.id || ' tamamlandı: verdi ' || t.b_items::text || ', aldı ' || t.a_items::text);
  end if;
  return jsonb_build_object('state', t.state, 'a_ready', t.a_ready, 'b_ready', t.b_ready);
end $$;

create or replace function public.zx_trade_cancel(p_id bigint, p_key text, p_trade bigint) returns boolean
language plpgsql security definer set search_path = public as $$
declare a public.accounts := public._zx_auth(p_id, p_key);
begin
  update public.trades t set state = 'cancel', updated_at = now() where t.id = p_trade and t.state = 'open' and (t.a = a.id or t.b = a.id);
  return true;
end $$;

-- Takas sonucu: bitti → karşı tarafın eşyası; iptal → kendi emanetin. Bir kez verilir.
create or replace function public.zx_trade_claim(p_id bigint, p_key text, p_trade bigint) returns jsonb
language plpgsql security definer set search_path = public as $$
declare a public.accounts := public._zx_auth(p_id, p_key); t public.trades; res jsonb := '[]'; g bigint;
begin
  select * into t from public.trades where id = p_trade for update;
  if t.id is null or (t.a <> a.id and t.b <> a.id) then raise exception 'Takas bulunamadı'; end if;
  if t.state = 'open' then return jsonb_build_object('state', 'open', 'a_ready', t.a_ready, 'b_ready', t.b_ready, 'items', '[]'::jsonb); end if;
  if t.a = a.id and not t.a_claimed then
    res := case when t.state = 'done' then t.b_items when t.a_ready then t.a_items else '[]' end;
    update public.trades set a_claimed = true where id = t.id;
  elsif t.b = a.id and not t.b_claimed then
    res := case when t.state = 'done' then t.a_items when t.b_ready then t.b_items else '[]' end;
    update public.trades set b_claimed = true where id = t.id;
  end if;
  select coalesce(sum((e ->> 'n')::bigint), 0) into g from jsonb_array_elements(res) e where (e ->> 'item')::int = -1;
  if g > 0 then insert into public.grants (account_id, gold, note) values (a.id, g, 'takas ' || t.id); end if;
  return jsonb_build_object('state', t.state, 'items', res);
end $$;

-- ================================================================ yönetici: cihaz yasağı, hile kayıtları
create or replace function public.zx_admin_flags(p_id bigint, p_key text, p_target bigint) returns jsonb
language plpgsql security definer set search_path = public as $$
declare a public.accounts := public._zx_admin(p_id, p_key);
begin
  return jsonb_build_object(
    'flags', coalesce((select jsonb_agg(jsonb_build_object('k', kind, 't', detail, 'ts', (extract(epoch from created_at) * 1000)::bigint) order by id desc)
                       from (select * from public.cheat_flags where account_id = p_target order by id desc limit 100) x), '[]'::jsonb),
    'devices', coalesce((select jsonb_agg(jsonb_build_object('id', device, 'model', model, 'info', info,
                          'banned', exists (select 1 from public.banned_devices b where b.device = d.device and b.active),
                          'others', (select count(distinct account_id) - 1 from public.devices e where e.device = d.device),
                          'last', (extract(epoch from last_seen) * 1000)::bigint) order by last_seen desc)
                         from public.devices d where account_id = p_target), '[]'::jsonb),
    'online', exists (select 1 from public.sessions where account_id = p_target and last_beat > now() - interval '90 seconds'));
end $$;

create or replace function public.zx_admin_ban_device(p_id bigint, p_key text, p_device text, p_on boolean, p_reason text) returns text
language plpgsql security definer set search_path = public, extensions as $$
declare a public.accounts := public._zx_admin(p_id, p_key);
begin
  insert into public.banned_devices (device, reason, active) values (p_device, left(coalesce(p_reason, ''), 120), p_on)
  on conflict (device) do update set reason = excluded.reason, active = excluded.active;
  if p_on then
    update public.sessions set sid = gen_random_uuid(), last_beat = now() - interval '1 hour' where device = p_device and account_id <> 0;
    return 'Cihaz yasaklandı';
  end if;
  return 'Cihaz yasağı kaldırıldı';
end $$;

-- yasaklanan oyuncunun oturumu hemen düşer (nabız BAN alır)
create or replace function public.zx_admin_ban(p_id bigint, p_key text, p_target bigint, p_hours int, p_reason text) returns text
language plpgsql security definer set search_path = public, extensions as $$
declare a public.accounts := public._zx_admin(p_id, p_key); t public.accounts;
begin
  select * into t from public.accounts where id = p_target;
  if t.id is null then raise exception 'Oyuncu bulunamadı'; end if;
  if t.is_admin then raise exception 'Yönetici yasaklanamaz'; end if;
  update public.accounts set banned_until = case when p_hours <= 0 then null else now() + make_interval(hours => p_hours) end,
    ban_reason = left(coalesce(p_reason, ''), 120) where id = t.id;
  if p_hours > 0 then
    update public.sessions set sid = gen_random_uuid(), last_beat = now() - interval '1 hour' where account_id = t.id;
  end if;
  perform public._zx_log(t.id, 'admin', case when p_hours <= 0 then 'Yasak kaldırıldı' else 'Yasaklandı: ' || coalesce(p_reason, '') end);
  return case when p_hours <= 0 then t.name || ' yasağı kaldırıldı' else t.name || ' yasaklandı' end;
end $$;

-- ================================================================ yetkiler
grant execute on function public.zx_session_start(bigint, text, text, jsonb) to anon, authenticated;
grant execute on function public.zx_heartbeat(bigint, text, uuid, double precision) to anon, authenticated;
grant execute on function public.zx_session_end(bigint, text, uuid) to anon, authenticated;
grant execute on function public.zx_save3(bigint, text, uuid, bigint, text, int, text, int, bigint) to anon, authenticated;
grant execute on function public.zx_trade_open(bigint, text, uuid, bigint) to anon, authenticated;
grant execute on function public.zx_trade_ready(bigint, text, uuid, bigint, jsonb, bigint, text, int, text, int, bigint) to anon, authenticated;
grant execute on function public.zx_trade_cancel(bigint, text, bigint) to anon, authenticated;
grant execute on function public.zx_trade_claim(bigint, text, bigint) to anon, authenticated;
grant execute on function public.zx_admin_flags(bigint, text, bigint) to anon, authenticated;
grant execute on function public.zx_admin_ban_device(bigint, text, text, boolean, text) to anon, authenticated;
-- eski doğrulamasız kayıt yolu (zx_save2) yeni sürüm yayılınca kapatılacak (20261026)

-- oyuncunun kendi isteğiyle sunucudaki ilerlemeyi sıfırlaması (Ayarlar → Hesap)
create or replace function public.zx_char_reset(p_id bigint, p_key text, p_server text) returns boolean
language plpgsql security definer set search_path = public as $$
declare a public.accounts := public._zx_auth(p_id, p_key);
begin
  update public.characters set data = '', level = 1, updated_at = now() where account_id = a.id and server = p_server;
  perform public._zx_log(a.id, 'reset', 'İlerlemesini sıfırladı (' || p_server || ')');
  return true;
end $$;
grant execute on function public.zx_char_reset(bigint, text, text) to anon, authenticated;

-- ====================================================================================================
-- 2026-10-26 · Admin V4
-- ====================================================================================================
-- Yönetici v4: kısmi eşya silme (adet), elmas ayarı, oyuncunun bağlı olduğu sunucu (yanına ışınlanma için).

create or replace function public.zx_admin_action(p_id bigint, p_key text, p_target bigint, p_action jsonb) returns text
language plpgsql security definer set search_path = public as $$
declare a public.accounts := public._zx_admin(p_id, p_key); t public.accounts; k text := p_action ->> 't'; ch record; d jsonb;
        slots jsonb; e jsonb; item int := (p_action ->> 'item')::int; lft int; c int;
begin
  select * into t from public.accounts where id = p_target;
  if t.id is null then raise exception 'Oyuncu bulunamadı'; end if;
  if k not in ('remove_item', 'clear_bag', 'set_gold', 'set_gems', 'kick', 'msg') then raise exception 'Geçersiz işlem'; end if;
  insert into public.admin_actions (account_id, action, by_name) values (t.id, p_action, a.name);
  for ch in select * from public.characters where account_id = t.id loop
    begin
      d := ch.data::jsonb;
      if k = 'set_gold' then
        d := jsonb_set(d, '{gold}', to_jsonb(greatest((p_action ->> 'v')::bigint, 0)));
      elsif k = 'set_gems' then
        d := jsonb_set(d, '{gems}', to_jsonb(greatest((p_action ->> 'v')::bigint, 0)));
      elsif k = 'clear_bag' then
        slots := (select jsonb_agg('null'::jsonb) from jsonb_array_elements(d #> '{inv,slots}'));
        d := jsonb_set(d, '{inv,slots}', coalesce(slots, '[]'::jsonb));
      elsif k = 'remove_item' then
        -- adet verilmezse o eşyanın tamamı; verilirse yığınlardan o kadar düşülür
        lft := coalesce((p_action ->> 'n')::int, 2147483647);
        slots := '[]'::jsonb;
        for e in select x from jsonb_array_elements(d #> '{inv,slots}') x loop
          if lft > 0 and jsonb_typeof(e) = 'object' and (e ->> 'item')::int = item then
            c := (e ->> 'count')::int;
            if c <= lft then lft := lft - c; slots := slots || jsonb_build_array(null::jsonb);
            else slots := slots || jsonb_build_array(jsonb_set(e, '{count}', to_jsonb(c - lft))); lft := 0; end if;
          else
            slots := slots || jsonb_build_array(e);
          end if;
        end loop;
        d := jsonb_set(d, '{inv,slots}', slots);
      end if;
      if k in ('set_gold', 'set_gems', 'clear_bag', 'remove_item') then
        update public.characters set data = d::text where account_id = ch.account_id and server = ch.server;
      end if;
    exception when others then null;  -- bozuk kayıt: yalnız kuyruk uygulanır
    end;
  end loop;
  perform public._zx_log(t.id, 'admin', a.name || ' yönetici işlemi: ' || p_action::text);
  return case k when 'remove_item' then 'Eşya silindi' when 'clear_bag' then 'Çanta boşaltıldı' when 'set_gold' then 'Altın ayarlandı'
                when 'set_gems' then 'Elmas ayarlandı' when 'kick' then 'Oyuncu oyundan atılacak' else 'Mesaj gönderildi' end;
end $$;

create or replace function public.zx_admin_flags(p_id bigint, p_key text, p_target bigint) returns jsonb
language plpgsql security definer set search_path = public as $$
declare a public.accounts := public._zx_admin(p_id, p_key);
begin
  return jsonb_build_object(
    'flags', coalesce((select jsonb_agg(jsonb_build_object('k', kind, 't', detail, 'ts', (extract(epoch from created_at) * 1000)::bigint) order by id desc)
                       from (select * from public.cheat_flags where account_id = p_target order by id desc limit 100) x), '[]'::jsonb),
    'devices', coalesce((select jsonb_agg(jsonb_build_object('id', device, 'model', model, 'info', info,
                          'banned', exists (select 1 from public.banned_devices b where b.device = d.device and b.active),
                          'others', (select count(distinct account_id) - 1 from public.devices e where e.device = d.device),
                          'last', (extract(epoch from last_seen) * 1000)::bigint) order by last_seen desc)
                         from public.devices d where account_id = p_target), '[]'::jsonb),
    'online', exists (select 1 from public.sessions where account_id = p_target and last_beat > now() - interval '90 seconds'),
    'server', (select server from public.sessions where account_id = p_target and last_beat > now() - interval '90 seconds'));
end $$;

-- ====================================================================================================
-- 2026-10-27 · Events
-- ====================================================================================================
-- V9 etkinlikleri: yönetici başlatır (2 hafta), oyuncular oturumda puan yollar (dakika başı tavanlı),
-- bitince ilk 100 / ilk 10 / 1-2-3'e posta ile ödül; 1-3 ödülleri 30 gün sonra kaybolur (süreli eşya).

create table if not exists public.events (
  id bigint generated always as identity primary key,
  kind text not null,
  title text not null,
  starts_at timestamptz not null default now(),
  ends_at timestamptz not null,
  active boolean not null default true,
  finalized boolean not null default false
);
alter table public.events enable row level security;

create table if not exists public.event_scores (
  event_id bigint not null references public.events(id) on delete cascade,
  account_id bigint not null references public.accounts(id) on delete cascade,
  score bigint not null default 0,
  updated_at timestamptz not null default now(),
  primary key (event_id, account_id)
);
create index if not exists event_scores_rank on public.event_scores (event_id, score desc);
alter table public.event_scores enable row level security;

-- süreli eşyalar (etkinlik ödülleri): süre dolunca oturum açılışında istemci çantadan siler
create table if not exists public.timed_items (
  account_id bigint not null references public.accounts(id) on delete cascade,
  item text not null,
  expires_at timestamptz not null,
  removed boolean not null default false,
  primary key (account_id, item)
);
alter table public.timed_items enable row level security;

create or replace function public._zx_event_title(k text) returns text
language sql immutable as $$
  select case k when 'blood_moon' then 'Kan Ayı' when 'titan_hunt' then 'Titan Avı' when 'base_storm' then 'Üs Fırtınası'
    when 'scavengers' then 'Hurdacılar' when 'pack_leader' then 'Sürü Lideri' when 'last_breath' then 'Son Nefes' else k end
$$;

-- etkinlik eşya ön eki (ev_<x>_ring / _neck / _helm)
create or replace function public._zx_event_item(k text) returns text
language sql immutable as $$
  select case k when 'blood_moon' then 'blood' when 'titan_hunt' then 'titan' when 'base_storm' then 'base'
    when 'scavengers' then 'scrap' when 'pack_leader' then 'pack' when 'last_breath' then 'breath' else 'blood' end
$$;

-- dakika başı puan tavanı (hileye karşı)
create or replace function public._zx_event_cap(k text) returns int
language sql immutable as $$
  select case k when 'blood_moon' then 800 when 'titan_hunt' then 4000 when 'base_storm' then 2500
    when 'scavengers' then 400 when 'pack_leader' then 400 when 'last_breath' then 60 else 300 end
$$;

-- süresi dolan / bitirilen etkinliği kapatır ve ödülleri yollar
create or replace function public._zx_event_finalize(force boolean default false) returns void
language plpgsql security definer set search_path = public as $$
declare e public.events; r record; t text; pre text;
begin
  for e in select * from public.events where active and not finalized and (force or ends_at <= now()) for update loop
    t := e.title; pre := public._zx_event_item(e.kind);
    for r in select s.account_id, s.score, row_number() over (order by s.score desc, s.updated_at) as rk
             from public.event_scores s where s.event_id = e.id and s.score > 0 order by s.score desc limit 100 loop
      if r.rk = 1 then
        insert into public.mail (account_id, sender, title, body, gems, items, kind)
        values (r.account_id, 'Zenvex', t || ' Şampiyonu!', t || ' etkinliğini 1. sırada bitirdin (' || r.score || ' puan). Ödülün: ' || t ||
          ' Kralı Yüzüğü (30 gün) ve 1000 elmas. Tebrikler!', 1000, jsonb_build_array(jsonb_build_object('id', 'ev_' || pre || '_ring', 'n', 1)), 'event');
        insert into public.timed_items (account_id, item, expires_at) values (r.account_id, 'ev_' || pre || '_ring', now() + interval '30 days')
        on conflict (account_id, item) do update set expires_at = excluded.expires_at, removed = false;
      elsif r.rk = 2 then
        insert into public.mail (account_id, sender, title, body, gems, items, kind)
        values (r.account_id, 'Zenvex', t || ': 2. Sıra', t || ' etkinliğini 2. sırada bitirdin (' || r.score || ' puan). Ödülün: ' || t ||
          ' Şampiyonu Kolyesi (30 gün) ve 700 elmas.', 700, jsonb_build_array(jsonb_build_object('id', 'ev_' || pre || '_neck', 'n', 1)), 'event');
        insert into public.timed_items (account_id, item, expires_at) values (r.account_id, 'ev_' || pre || '_neck', now() + interval '30 days')
        on conflict (account_id, item) do update set expires_at = excluded.expires_at, removed = false;
      elsif r.rk = 3 then
        insert into public.mail (account_id, sender, title, body, gems, items, kind)
        values (r.account_id, 'Zenvex', t || ': 3. Sıra', t || ' etkinliğini 3. sırada bitirdin (' || r.score || ' puan). Ödülün: ' || t ||
          ' Muhafız Kaskı (30 gün) ve 500 elmas.', 500, jsonb_build_array(jsonb_build_object('id', 'ev_' || pre || '_helm', 'n', 1)), 'event');
        insert into public.timed_items (account_id, item, expires_at) values (r.account_id, 'ev_' || pre || '_helm', now() + interval '30 days')
        on conflict (account_id, item) do update set expires_at = excluded.expires_at, removed = false;
      elsif r.rk <= 10 then
        insert into public.mail (account_id, sender, title, body, gems, items, kind)
        values (r.account_id, 'Zenvex', t || ': İlk 10', t || ' etkinliğini ' || r.rk || '. sırada bitirdin. Ödülün: 300 elmas, 5 titan parçası, 5 güç iksiri, 10 ilk yardım.',
          300, '[{"id":"titan_shard","n":5},{"id":"potion_power","n":5},{"id":"medkit","n":10}]'::jsonb, 'event');
      else
        insert into public.mail (account_id, sender, title, body, gems, items, kind)
        values (r.account_id, 'Zenvex', t || ': İlk 100', t || ' etkinliğini ' || r.rk || '. sırada bitirdin. Ödülün: 100 elmas ve 5 ilk yardım.',
          100, '[{"id":"medkit","n":5}]'::jsonb, 'event');
      end if;
    end loop;
    update public.events set active = false, finalized = true, ends_at = least(ends_at, now()) where id = e.id;
  end loop;
end $$;
revoke all on function public._zx_event_finalize(boolean) from public, anon, authenticated;

-- şu anki etkinlik (herkes): tür, başlık, bitiş, katılımcı, ilk 10
create or replace function public.zx_event_current() returns jsonb
language plpgsql security definer set search_path = public as $$
declare e public.events;
begin
  perform public._zx_event_finalize(false);
  select * into e from public.events where active order by id desc limit 1;
  if e.id is null then return jsonb_build_object('active', false); end if;
  return jsonb_build_object('active', true, 'id', e.id, 'kind', e.kind, 'title', e.title,
    'starts', (extract(epoch from e.starts_at) * 1000)::bigint, 'ends', (extract(epoch from e.ends_at) * 1000)::bigint,
    'players', (select count(*) from public.event_scores where event_id = e.id and score > 0),
    'top', coalesce((select jsonb_agg(jsonb_build_object('name', a.name, 'id', a.id, 'score', s.score) order by s.score desc)
      from (select * from public.event_scores where event_id = e.id and score > 0 order by score desc limit 10) s
      join public.accounts a on a.id = s.account_id), '[]'::jsonb));
end $$;

-- ilk 100 + benim sıram
create or replace function public.zx_event_board(p_id bigint, p_key text) returns jsonb
language plpgsql security definer set search_path = public as $$
declare a public.accounts := public._zx_auth(p_id, p_key); e public.events; mine bigint; rk bigint;
begin
  perform public._zx_event_finalize(false);
  select * into e from public.events where active order by id desc limit 1;
  if e.id is null then return jsonb_build_object('active', false); end if;
  select score into mine from public.event_scores where event_id = e.id and account_id = a.id;
  select count(*) + 1 into rk from public.event_scores where event_id = e.id and score > coalesce(mine, 0);
  return jsonb_build_object('active', true, 'kind', e.kind, 'title', e.title, 'ends', (extract(epoch from e.ends_at) * 1000)::bigint,
    'my_score', coalesce(mine, 0), 'my_rank', case when coalesce(mine, 0) > 0 then rk else null end,
    'top', coalesce((select jsonb_agg(jsonb_build_object('name', ac.name, 'id', ac.id, 'score', s.score) order by s.score desc)
      from (select * from public.event_scores where event_id = e.id and score > 0 order by score desc limit 100) s
      join public.accounts ac on ac.id = s.account_id), '[]'::jsonb));
end $$;

-- puan yolla (oturumda): dakika başı tavanlı
create or replace function public.zx_event_score(p_id bigint, p_key text, p_sid uuid, p_points int) returns jsonb
language plpgsql security definer set search_path = public as $$
declare a public.accounts := public._zx_auth(p_id, p_key); s public.sessions; e public.events; last timestamptz; allow int; got int;
begin
  s := public._zx_session(a, p_sid);
  select * into e from public.events where active and ends_at > now() order by id desc limit 1;
  if e.id is null or p_points <= 0 then return jsonb_build_object('ok', false); end if;
  select updated_at into last from public.event_scores where event_id = e.id and account_id = a.id;
  allow := (public._zx_event_cap(e.kind) * least(greatest(extract(epoch from now() - coalesce(last, now() - interval '1 minute')) / 60.0, 0.1), 10))::int;
  got := least(p_points, allow);
  if p_points > allow * 2 and a.id <> 0 then
    perform public._zx_flag(a.id, 'event', e.kind || ': ' || p_points || ' puan istendi, sınır ' || allow);
  end if;
  insert into public.event_scores (event_id, account_id, score, updated_at) values (e.id, a.id, got, now())
  on conflict (event_id, account_id) do update set score = public.event_scores.score + excluded.score, updated_at = now();
  return jsonb_build_object('ok', true, 'added', got);
end $$;

create or replace function public.zx_admin_event_start(p_id bigint, p_key text, p_kind text) returns text
language plpgsql security definer set search_path = public as $$
declare a public.accounts := public._zx_admin(p_id, p_key); t text := public._zx_event_title(p_kind);
begin
  if p_kind not in ('blood_moon', 'titan_hunt', 'base_storm', 'scavengers', 'pack_leader', 'last_breath') then raise exception 'Geçersiz etkinlik'; end if;
  perform public._zx_event_finalize(false);
  if exists (select 1 from public.events where active) then raise exception 'Zaten süren bir etkinlik var'; end if;
  insert into public.events (kind, title, ends_at) values (p_kind, t, now() + interval '14 days');
  -- herkese duyuru postası (cihaz bildirimi de gider)
  insert into public.mail (account_id, sender, title, body, kind)
  select id, 'Zenvex', 'Yeni Etkinlik: ' || t, t || ' etkinliği başladı ve 14 gün sürecek! Sıralamaya gir: ilk 3 sıra efsanevi ödüller, ilk 10 ve ilk 100 elmas kazanır.', 'event'
  from public.accounts where deleted_at is null;
  return t || ' başladı (14 gün)';
end $$;

create or replace function public.zx_admin_event_stop(p_id bigint, p_key text) returns text
language plpgsql security definer set search_path = public as $$
declare a public.accounts := public._zx_admin(p_id, p_key);
begin
  if not exists (select 1 from public.events where active) then raise exception 'Süren etkinlik yok'; end if;
  perform public._zx_event_finalize(true);
  return 'Etkinlik bitti, ödüller postayla gönderildi';
end $$;

-- süresi dolan eşyalar (oturum açılışında istemci siler)
create or replace function public.zx_expired_items(p_id bigint, p_key text) returns jsonb
language plpgsql security definer set search_path = public as $$
declare a public.accounts := public._zx_auth(p_id, p_key); r jsonb;
begin
  select coalesce(jsonb_agg(item), '[]'::jsonb) into r from public.timed_items where account_id = a.id and not removed and expires_at <= now();
  update public.timed_items set removed = true where account_id = a.id and not removed and expires_at <= now();
  return r;
end $$;

grant execute on function public.zx_event_current() to anon, authenticated;
grant execute on function public.zx_event_board(bigint, text) to anon, authenticated;
grant execute on function public.zx_event_score(bigint, text, uuid, int) to anon, authenticated;
grant execute on function public.zx_admin_event_start(bigint, text, text) to anon, authenticated;
grant execute on function public.zx_admin_event_stop(bigint, text) to anon, authenticated;
grant execute on function public.zx_expired_items(bigint, text) to anon, authenticated;

-- ====================================================================================================
-- 2026-10-28 · Boards
-- ====================================================================================================
-- V9 sıralamalar: 8 kategori (ilk 10 oyuncu), klanlar (ilk 10), unvanlar ("Canavar Avcısı #1"; yalnız ilk 10'a),
-- profil fotoğrafı, yasaklı profil, oynama süresi.

alter table public.characters add column if not exists titan_kills int not null default 0;
alter table public.characters add column if not exists soldier_kills int not null default 0;
alter table public.characters add column if not exists base_caps int not null default 0;
alter table public.characters add column if not exists dog_kills int not null default 0;
alter table public.characters add column if not exists crafted int not null default 0;
alter table public.accounts add column if not exists photo text not null default '';
alter table public.accounts add column if not exists title_kind text not null default '';

-- eski kayıtlardan sayaçları doldur
update public.characters set
  titan_kills = coalesce((data::jsonb -> 'kills_by' ->> 7)::int, 0),
  soldier_kills = coalesce((data::jsonb -> 'ev' ->> 'soldier_kills')::int, 0),
  base_caps = coalesce((data::jsonb -> 'ev' ->> 'base_caps')::int, 0),
  dog_kills = coalesce((data::jsonb -> 'ev' ->> 'dog_kills')::int, 0),
  crafted = coalesce((data::jsonb ->> 'crafted')::int, 0),
  play_seconds = greatest(play_seconds, coalesce((data::jsonb ->> 'play_time')::double precision, 0)::bigint)
where data ~ '^\s*\{';

create or replace function public._zx_cat_title(k text) returns text
language sql immutable as $$
  select case k when 'level' then 'Efsane' when 'kills' then 'Canavar Avcısı' when 'titan' then 'Titan Avcısı'
    when 'soldiers' then 'Savaş Lordu' when 'bases' then 'Fatih' when 'dog' then 'Sürü Lideri'
    when 'crafted' then 'Usta Zanaatkâr' when 'time' then 'Emektar' else k end
$$;

-- kategori değerleri (hesap başına, tüm sunucular); silinmiş hesaplar ve yönetici hariç
create or replace function public._zx_cat(k text) returns table(account_id bigint, v bigint, t timestamptz)
language sql stable security definer set search_path = public as $$
  select c.account_id,
    case k when 'level' then max(c.level)::bigint when 'kills' then sum(c.kills)::bigint when 'titan' then sum(c.titan_kills)::bigint
      when 'soldiers' then sum(c.soldier_kills)::bigint when 'bases' then sum(c.base_caps)::bigint when 'dog' then sum(c.dog_kills)::bigint
      when 'crafted' then sum(c.crafted)::bigint when 'time' then sum(c.play_seconds)::bigint else 0 end as v,
    min(c.updated_at) as t
  from public.characters c join public.accounts a on a.id = c.account_id
  where a.deleted_at is null and a.id <> 0
  group by c.account_id
$$;

-- oyuncunun şu an hak ettiği unvanlar (her kategoride ilk 10)
create or replace function public._zx_titles(p bigint) returns jsonb
language plpgsql stable security definer set search_path = public as $$
declare k text; r bigint; res jsonb := '[]'::jsonb;
begin
  foreach k in array array['level', 'kills', 'titan', 'soldiers', 'bases', 'dog', 'crafted', 'time'] loop
    select rk into r from (select s.account_id, rank() over (order by s.v desc, s.t) rk from public._zx_cat(k) s where s.v > 0) x where x.account_id = p;
    if r is not null and r <= 10 then
      res := res || jsonb_build_array(jsonb_build_object('kind', k, 'rank', r, 'name', public._zx_cat_title(k) || ' #' || r));
    end if;
  end loop;
  return res;
end $$;

-- seçili unvan (hâlâ ilk 10'daysa), yoksa null
create or replace function public._zx_title(a public.accounts) returns jsonb
language plpgsql stable security definer set search_path = public as $$
declare r bigint;
begin
  if a.title_kind = '' then return null; end if;
  select rk into r from (select s.account_id, rank() over (order by s.v desc, s.t) rk from public._zx_cat(a.title_kind) s where s.v > 0) x where x.account_id = a.id;
  if r is null or r > 10 then return null; end if;
  return jsonb_build_object('kind', a.title_kind, 'rank', r, 'name', public._zx_cat_title(a.title_kind) || ' #' || r);
end $$;

-- sıralama: ilk 10 (yasaklılar görünür ama işaretli)
create or replace function public.zx_board(p_kind text) returns jsonb
language sql stable security definer set search_path = public as $$
  select coalesce(jsonb_agg(jsonb_build_object('rank', x.rk, 'id', a.id, 'name', a.name, 'avatar', a.avatar, 'frame', a.frame, 'photo', a.photo,
      'v', x.v, 'clan', (select name from public.clans where id = a.clan_id), 'title', public._zx_title(a),
      'banned', a.banned_until is not null and a.banned_until > now(), 'vip', a.vip_until is not null and a.vip_until > now()) order by x.rk), '[]'::jsonb)
  from (select s.account_id, s.v, rank() over (order by s.v desc, s.t) rk from public._zx_cat(p_kind) s where s.v > 0 order by s.v desc, s.t limit 10) x
  join public.accounts a on a.id = x.account_id
$$;

create or replace function public.zx_board_clans() returns jsonb
language sql stable security definer set search_path = public as $$
  select coalesce(jsonb_agg(jsonb_build_object('rank', x.rk, 'id', x.id, 'name', x.name, 'color', x.color, 'level', x.level, 'xp', x.xp_total,
      'title', public._zx_clan_title(x.level), 'members', (select count(*) from public.accounts where clan_id = x.id)) order by x.rk), '[]'::jsonb)
  from (select c.*, rank() over (order by c.xp_total desc, c.id) rk from public.clans c order by c.xp_total desc, c.id limit 10) x
$$;

create or replace function public.zx_title_set(p_id bigint, p_key text, p_kind text) returns jsonb
language plpgsql security definer set search_path = public as $$
declare a public.accounts := public._zx_auth(p_id, p_key);
begin
  if coalesce(p_kind, '') <> '' and not exists (select 1 from jsonb_array_elements(public._zx_titles(a.id)) e where e ->> 'kind' = p_kind) then
    raise exception 'Bu unvan için o kategoride ilk 10''da olmalısın';
  end if;
  update public.accounts set title_kind = coalesce(p_kind, '') where id = a.id returning * into a;
  return public._zx_profile(a);
end $$;

-- profil fotoğrafı (cihazdan; istemci 96×96 WebP'ye küçültür, base64)
create or replace function public.zx_photo_set(p_id bigint, p_key text, p_photo text) returns jsonb
language plpgsql security definer set search_path = public as $$
declare a public.accounts := public._zx_auth(p_id, p_key);
begin
  if char_length(coalesce(p_photo, '')) > 20000 then raise exception 'Fotoğraf çok büyük'; end if;
  update public.accounts set photo = coalesce(p_photo, '') where id = a.id returning * into a;
  perform public._zx_log(a.id, 'profile', case when coalesce(p_photo, '') = '' then 'Profil fotoğrafını kaldırdı' else 'Profil fotoğrafı yükledi' end);
  return public._zx_profile(a);
end $$;

-- başkasının profili (sıralamadan): yasaklıysa işaretli, unvan, fotoğraf, oynama süresi
create or replace function public.zx_profile_view(p_name text) returns jsonb
language sql stable security definer set search_path = public as $$
  select jsonb_build_object('id', a.id, 'name', a.name, 'avatar', a.avatar, 'frame', a.frame, 'photo', a.photo,
    'vip', a.vip_until is not null and a.vip_until > now(), 'level', public._zx_level(a.id), 'kills', public._zx_kills(a.id),
    'tags', public._zx_tags(a.id), 'online', a.last_seen > now() - interval '3 minutes',
    'title', public._zx_title(a), 'titles', public._zx_titles(a.id),
    'banned', a.banned_until is not null and a.banned_until > now(),
    'hours', (select coalesce(sum(play_seconds), 0) / 3600 from public.characters where account_id = a.id),
    'stats', (select jsonb_build_object('titan', sum(titan_kills), 'soldiers', sum(soldier_kills), 'bases', sum(base_caps),
                'dog', sum(dog_kills), 'crafted', sum(crafted)) from public.characters where account_id = a.id),
    'clan', (select jsonb_build_object('name', c.name, 'title', public._zx_clan_title(c.level), 'level', c.level,
             'rank_name', public._zx_rank_name(a.clan_rank), 'top', public._zx_clan_top(c.id)) from public.clans c where c.id = a.clan_id))
  from public.accounts a where lower(a.name) = lower(trim(p_name)) or a.id::text = trim(p_name)
  limit 1
$$;

grant execute on function public.zx_board(text) to anon, authenticated;
grant execute on function public.zx_board_clans() to anon, authenticated;
grant execute on function public.zx_title_set(bigint, text, text) to anon, authenticated;
grant execute on function public.zx_photo_set(bigint, text, text) to anon, authenticated;
grant execute on function public.zx_profile_view(text) to anon, authenticated;

-- kendi profilim: fotoğraf, unvan, hak ettiğim unvanlar, oynama süresi
CREATE OR REPLACE FUNCTION public._zx_profile(a accounts)
 RETURNS jsonb
 LANGUAGE sql
 STABLE SECURITY DEFINER
 SET search_path TO 'public'
AS $function$
  select jsonb_build_object(
    'id', a.id, 'name', a.name, 'admin', a.is_admin, 'avatar', a.avatar, 'frame', a.frame, 'photo', a.photo,
    'vip', a.vip_until is not null and a.vip_until > now(), 'vip_until', a.vip_until,
    'clan', (select public._zx_clan_json(c) || jsonb_build_object('owner', c.owner = a.id, 'rank', a.clan_rank,
               'rank_name', public._zx_rank_name(a.clan_rank), 'muted_until', a.clan_muted_until)
             from public.clans c where c.id = a.clan_id),
    'chars', coalesce((select jsonb_object_agg(server, level) from public.characters where account_id = a.id), '{}'::jsonb),
    'level', public._zx_level(a.id), 'kills', public._zx_kills(a.id), 'tags', public._zx_tags(a.id),
    'title', public._zx_title(a), 'titles', public._zx_titles(a.id),
    'hours', (select coalesce(sum(play_seconds), 0) / 3600 from public.characters where account_id = a.id),
    'unread', (select count(*) from public.mail m where m.account_id = a.id and not m.read and not m.deleted and (m.favorite or m.created_at > now() - interval '30 days')),
    'friend_req', (select count(*) from public.friends f where f.b = a.id and not f.accepted and not f.removed),
    'dm_unread', (select count(*) from public.dm d where d.to_id = a.id and not d.read),
    'invites', (select count(*) from public.clan_invites i where i.account_id = a.id),
    'key_changed_at', a.key_changed_at,
    'google', a.google_sub is not null)
$function$;

-- kayıtta sıralama sayaçları da güncellenir
create or replace function public._zx_char_counters(p bigint, srv text, d jsonb) returns void
language sql security definer set search_path = public as $$
  update public.characters set
    titan_kills = greatest(titan_kills, coalesce((d -> 'kills_by' ->> 7)::int, 0)),
    soldier_kills = greatest(soldier_kills, coalesce((d -> 'ev' ->> 'soldier_kills')::int, 0)),
    base_caps = greatest(base_caps, coalesce((d -> 'ev' ->> 'base_caps')::int, 0)),
    dog_kills = greatest(dog_kills, coalesce((d -> 'ev' ->> 'dog_kills')::int, 0)),
    crafted = greatest(crafted, coalesce((d ->> 'crafted')::int, 0))
  where account_id = p and server = srv
$$;
revoke all on function public._zx_char_counters(bigint, text, jsonb) from public, anon, authenticated;

create or replace function public.zx_save3(p_id bigint, p_key text, p_sid uuid, p_seq bigint, p_sig text,
  p_level int, p_data text, p_kills int, p_xp bigint) returns jsonb
language plpgsql security definer set search_path = public, extensions as $$
declare a public.accounts := public._zx_auth(p_id, p_key); s public.sessions; old public.characters; d jsonb; od jsonb;
        mins double precision; g_gems bigint; g_gold bigint; g_lv bigint; bad text := ''; r jsonb; pt bigint;
begin
  perform public._zx_maint_check(a);
  s := public._zx_session(a, p_sid);
  if p_seq <= s.seq then raise exception 'Eski kayıt'; end if;
  if encode(hmac(p_seq::text || ':' || p_data, s.secret, 'sha256'), 'hex') <> lower(coalesce(p_sig, '')) then
    perform public._zx_flag(a.id, 'sig', 'Kayıt imzası tutmadı');
    raise exception 'HILE|Kayıt imzası geçersiz';
  end if;
  begin d := p_data::jsonb; exception when others then raise exception 'Bozuk kayıt'; end;
  select * into old from public.characters where account_id = a.id and server = s.server;
  if old.account_id is not null and old.data ~ '^\s*\{' and a.id <> 0 then
    od := old.data::jsonb;
    mins := greatest(extract(epoch from now() - greatest(old.updated_at, s.started_at - interval '10 minutes')) / 60.0, 0.25);
    select coalesce(sum(gems), 0), coalesce(sum(gold), 0), coalesce(sum(levels), 0) into g_gems, g_gold, g_lv
      from public.grants where account_id = a.id and created_at > old.updated_at - interval '5 seconds';
    if coalesce((d ->> 'gems')::bigint, 0) - coalesce((od ->> 'gems')::bigint, 0) > g_gems + 3 + mins * 2 then
      bad := bad || 'elmas +' || (coalesce((d ->> 'gems')::bigint, 0) - coalesce((od ->> 'gems')::bigint, 0)) || '; ';
    end if;
    if coalesce((d ->> 'gold')::bigint, 0) - coalesce((od ->> 'gold')::bigint, 0) > g_gold + 3000 + mins * 4000 then
      bad := bad || 'altın +' || (coalesce((d ->> 'gold')::bigint, 0) - coalesce((od ->> 'gold')::bigint, 0)) || '; ';
    end if;
    if p_level - old.level > g_lv + 2 + floor(mins) then
      bad := bad || 'seviye ' || old.level || '→' || p_level || '; ';
    end if;
    if bad <> '' then
      perform public._zx_flag(a.id, 'save', bad || round(mins::numeric, 1) || ' dk');
      update public.sessions set seq = p_seq where account_id = a.id;
      return jsonb_build_object('ok', false, 'rollback', old.data, 'msg', 'Kayıt sunucuda doğrulanamadı, son geçerli kayda dönüldü');
    end if;
  end if;
  pt := greatest(coalesce((d ->> 'play_time')::double precision, 0)::bigint, 0);
  update public.sessions set seq = p_seq, last_save = now(), last_beat = now() where account_id = a.id;
  r := public.zx_save2(p_id, p_key, s.server, p_level, p_data, p_kills, p_xp);
  update public.characters set play_seconds = greatest(play_seconds, pt) where account_id = a.id and server = s.server;
  perform public._zx_char_counters(a.id, s.server, d);
  return r;
end $$;

-- PvP: Oyuncu Katili kategorisi
alter table public.characters add column if not exists pvp_kills int not null default 0;

create or replace function public._zx_cat_title(k text) returns text
language sql immutable as $$
  select case k when 'level' then 'Efsane' when 'kills' then 'Canavar Avcısı' when 'titan' then 'Titan Avcısı'
    when 'soldiers' then 'Savaş Lordu' when 'bases' then 'Fatih' when 'dog' then 'Sürü Lideri'
    when 'crafted' then 'Usta Zanaatkâr' when 'time' then 'Emektar' when 'pvp' then 'Oyuncu Katili' else k end
$$;

create or replace function public._zx_cat(k text) returns table(account_id bigint, v bigint, t timestamptz)
language sql stable security definer set search_path = public as $$
  select c.account_id,
    case k when 'level' then max(c.level)::bigint when 'kills' then sum(c.kills)::bigint when 'titan' then sum(c.titan_kills)::bigint
      when 'soldiers' then sum(c.soldier_kills)::bigint when 'bases' then sum(c.base_caps)::bigint when 'dog' then sum(c.dog_kills)::bigint
      when 'crafted' then sum(c.crafted)::bigint when 'time' then sum(c.play_seconds)::bigint when 'pvp' then sum(c.pvp_kills)::bigint else 0 end as v,
    min(c.updated_at) as t
  from public.characters c join public.accounts a on a.id = c.account_id
  where a.deleted_at is null and a.id <> 0
  group by c.account_id
$$;

create or replace function public._zx_titles(p bigint) returns jsonb
language plpgsql stable security definer set search_path = public as $$
declare k text; r bigint; res jsonb := '[]'::jsonb;
begin
  foreach k in array array['level', 'kills', 'pvp', 'titan', 'soldiers', 'bases', 'dog', 'crafted', 'time'] loop
    select rk into r from (select s.account_id, rank() over (order by s.v desc, s.t) rk from public._zx_cat(k) s where s.v > 0) x where x.account_id = p;
    if r is not null and r <= 10 then
      res := res || jsonb_build_array(jsonb_build_object('kind', k, 'rank', r, 'name', public._zx_cat_title(k) || ' #' || r));
    end if;
  end loop;
  return res;
end $$;

create or replace function public._zx_char_counters(p bigint, srv text, d jsonb) returns void
language sql security definer set search_path = public as $$
  update public.characters set
    titan_kills = greatest(titan_kills, coalesce((d -> 'kills_by' ->> 7)::int, 0)),
    soldier_kills = greatest(soldier_kills, coalesce((d -> 'ev' ->> 'soldier_kills')::int, 0)),
    base_caps = greatest(base_caps, coalesce((d -> 'ev' ->> 'base_caps')::int, 0)),
    dog_kills = greatest(dog_kills, coalesce((d -> 'ev' ->> 'dog_kills')::int, 0)),
    pvp_kills = greatest(pvp_kills, coalesce((d -> 'ev' ->> 'pvp_kills')::int, 0)),
    crafted = greatest(crafted, coalesce((d ->> 'crafted')::int, 0))
  where account_id = p and server = srv
$$;
revoke all on function public._zx_char_counters(bigint, text, jsonb) from public, anon, authenticated;

-- ====================================================================================================
-- 2026-10-29 · Admin Photo
-- ====================================================================================================
-- Yönetici: uygunsuz profil fotoğrafını kaldırma

create or replace function public.zx_admin_action(p_id bigint, p_key text, p_target bigint, p_action jsonb) returns text
language plpgsql security definer set search_path = public as $$
declare a public.accounts := public._zx_admin(p_id, p_key); t public.accounts; k text := p_action ->> 't'; ch record; d jsonb;
        slots jsonb; e jsonb; item int := (p_action ->> 'item')::int; lft int; c int;
begin
  select * into t from public.accounts where id = p_target;
  if t.id is null then raise exception 'Oyuncu bulunamadı'; end if;
  if k not in ('remove_item', 'clear_bag', 'set_gold', 'set_gems', 'kick', 'msg', 'clear_photo') then raise exception 'Geçersiz işlem'; end if;
  insert into public.admin_actions (account_id, action, by_name) values (t.id, p_action, a.name);
  if k = 'clear_photo' then
    update public.accounts set photo = '' where id = t.id;
    perform public._zx_log(t.id, 'admin', a.name || ' profil fotoğrafını kaldırdı');
    return 'Profil fotoğrafı kaldırıldı';
  end if;
  for ch in select * from public.characters where account_id = t.id loop
    begin
      d := ch.data::jsonb;
      if k = 'set_gold' then
        d := jsonb_set(d, '{gold}', to_jsonb(greatest((p_action ->> 'v')::bigint, 0)));
      elsif k = 'set_gems' then
        d := jsonb_set(d, '{gems}', to_jsonb(greatest((p_action ->> 'v')::bigint, 0)));
      elsif k = 'clear_bag' then
        slots := (select jsonb_agg('null'::jsonb) from jsonb_array_elements(d #> '{inv,slots}'));
        d := jsonb_set(d, '{inv,slots}', coalesce(slots, '[]'::jsonb));
      elsif k = 'remove_item' then
        -- adet verilmezse o eşyanın tamamı; verilirse yığınlardan o kadar düşülür
        lft := coalesce((p_action ->> 'n')::int, 2147483647);
        slots := '[]'::jsonb;
        for e in select x from jsonb_array_elements(d #> '{inv,slots}') x loop
          if lft > 0 and jsonb_typeof(e) = 'object' and (e ->> 'item')::int = item then
            c := (e ->> 'count')::int;
            if c <= lft then lft := lft - c; slots := slots || jsonb_build_array(null::jsonb);
            else slots := slots || jsonb_build_array(jsonb_set(e, '{count}', to_jsonb(c - lft))); lft := 0; end if;
          else
            slots := slots || jsonb_build_array(e);
          end if;
        end loop;
        d := jsonb_set(d, '{inv,slots}', slots);
      end if;
      if k in ('set_gold', 'set_gems', 'clear_bag', 'remove_item') then
        update public.characters set data = d::text where account_id = ch.account_id and server = ch.server;
      end if;
    exception when others then null;  -- bozuk kayıt: yalnız kuyruk uygulanır
    end;
  end loop;
  perform public._zx_log(t.id, 'admin', a.name || ' yönetici işlemi: ' || p_action::text);
  return case k when 'remove_item' then 'Eşya silindi' when 'clear_bag' then 'Çanta boşaltıldı' when 'set_gold' then 'Altın ayarlandı'
                when 'set_gems' then 'Elmas ayarlandı' when 'kick' then 'Oyuncu oyundan atılacak' else 'Mesaj gönderildi' end;
end $$;

-- ====================================================================================================
-- 2026-10-30 · Pass
-- ====================================================================================================
-- Sezon Bileti: sezonlar, elmasla bilet kaydı, elmas ödüllerinin sunucu onayı.
-- Elmas istemci kaydında tutulur; kayıt doğrulayıcısı (zx_save3) elmas artışını grants defteriyle karşılaştırır.
-- Bilet alımı grants'a eksi elmas yazar (sonraki kayıt elmasın düştüğünü göstermek zorunda),
-- bilet ödülündeki elmas ise artı yazılır.

create table if not exists public.seasons (
  id int primary key,
  name text not null,
  starts_at timestamptz not null,
  ends_at timestamptz not null
);
alter table public.seasons enable row level security;

insert into public.seasons (id, name, starts_at, ends_at)
values (1, 'Sezon 1: Kan Ve Pas', '2026-10-20 00:00:00+03', '2027-01-04 00:00:00+03')
on conflict (id) do nothing;

create table if not exists public.pass_owned (
  account_id bigint not null,
  server text not null,
  season int not null,
  elite boolean not null default false,
  created_at timestamptz not null default now(),
  primary key (account_id, server, season)
);
alter table public.pass_owned enable row level security;

create table if not exists public.pass_claims (
  account_id bigint not null,
  server text not null,
  season int not null,
  tier int not null,
  premium boolean not null,
  gems int not null,
  created_at timestamptz not null default now(),
  primary key (account_id, server, season, tier, premium)
);
alter table public.pass_claims enable row level security;

-- Data.rs PASS_REWARDS ile aynı: hangi kademede kaç elmas
create or replace function public._zx_pass_gems(p_tier int, p_premium boolean) returns int
language sql immutable as $$
  select case when p_premium then
    case p_tier when 2 then 20 when 7 then 30 when 11 then 40 when 16 then 50 when 19 then 60
                when 22 then 70 when 26 then 100 when 29 then 150 else 0 end
  else
    case p_tier when 5 then 10 when 15 then 15 when 25 then 25 else 0 end
  end
$$;

create or replace function public._zx_season() returns public.seasons
language sql stable security definer set search_path = public as $$
  select * from public.seasons where starts_at <= now() order by starts_at desc limit 1
$$;

-- oturum başında: sezon, bitiş, sunucuda kayıtlı bilet
create or replace function public.zx_pass_state(p_id bigint, p_key text, p_sid uuid) returns jsonb
language plpgsql security definer set search_path = public as $$
declare a public.accounts := public._zx_auth(p_id, p_key); s public.sessions; se public.seasons := public._zx_season(); o public.pass_owned;
begin
  s := public._zx_session(a, p_sid);
  select * into o from public.pass_owned where account_id = a.id and server = s.server and season = se.id;
  return jsonb_build_object('season', coalesce(se.id, 0), 'name', se.name,
    'ends', (extract(epoch from se.ends_at) * 1000)::bigint, 'now', (extract(epoch from now()) * 1000)::bigint,
    'normal', o.account_id is not null, 'elite', coalesce(o.elite, false));
end $$;

-- bilet al: son geçerli kayıttaki elmas yetmeli; eksi elmas defteri sonraki kaydın elması düşürmesini şart koşar
create or replace function public.zx_pass_buy(p_id bigint, p_key text, p_sid uuid, p_elite boolean) returns jsonb
language plpgsql security definer set search_path = public as $$
declare a public.accounts := public._zx_auth(p_id, p_key); s public.sessions; se public.seasons := public._zx_season();
        o public.pass_owned; d jsonb; price int;
begin
  perform public._zx_maint_check(a);
  s := public._zx_session(a, p_sid);
  if se.id is null or se.ends_at < now() then raise exception 'Şu an açık bir sezon yok'; end if;
  select * into o from public.pass_owned where account_id = a.id and server = s.server and season = se.id;
  if o.account_id is not null and (o.elite or not p_elite) then raise exception 'Bu bilet zaten sende'; end if;
  price := case when p_elite and o.account_id is not null then 900 when p_elite then 1500 else 600 end;
  select data::jsonb into d from public.characters where account_id = a.id and server = s.server;
  if coalesce((d ->> 'gems')::int, 0) < price then raise exception 'Yetersiz elmas (% gerekli)', price; end if;
  insert into public.pass_owned (account_id, server, season, elite) values (a.id, s.server, se.id, p_elite)
    on conflict (account_id, server, season) do update set elite = public.pass_owned.elite or excluded.elite;
  insert into public.grants (account_id, gems, note) values (a.id, -price, 'sezon bileti ' || se.id || case when p_elite then ' elit' else '' end);
  perform public._zx_log(a.id, 'shop', 'Sezon Bileti aldı (' || price || ' elmas)');
  return jsonb_build_object('ok', true, 'price', price, 'season', se.id);
end $$;

-- elmaslı kademe ödülü: kademeye ulaşılmış (son kayıttaki bilet XP'si), premiumsa bilet kayıtlı, bir kez
create or replace function public.zx_pass_claim(p_id bigint, p_key text, p_sid uuid, p_tier int, p_premium boolean) returns jsonb
language plpgsql security definer set search_path = public as $$
declare a public.accounts := public._zx_auth(p_id, p_key); s public.sessions; se public.seasons := public._zx_season();
        d jsonb; g int := public._zx_pass_gems(p_tier, p_premium);
begin
  perform public._zx_maint_check(a);
  s := public._zx_session(a, p_sid);
  if se.id is null then raise exception 'Şu an açık bir sezon yok'; end if;
  if g <= 0 then raise exception 'Bu kademede elmas yok'; end if;
  select data::jsonb into d from public.characters where account_id = a.id and server = s.server;
  if coalesce((d #>> '{pass,xp}')::int, 0) < p_tier * 1000 then raise exception 'Bu kademeye henüz ulaşmadın'; end if;
  if p_premium and not exists (select 1 from public.pass_owned where account_id = a.id and server = s.server and season = se.id) then
    raise exception 'Bu ödül için Sezon Bileti gerekli';
  end if;
  begin
    insert into public.pass_claims (account_id, server, season, tier, premium, gems) values (a.id, s.server, se.id, p_tier, p_premium, g);
  exception when unique_violation then raise exception 'Zaten alındı';
  end;
  insert into public.grants (account_id, gems, note) values (a.id, g, 'sezon bileti kademe ' || p_tier);
  return jsonb_build_object('ok', true, 'gems', g);
end $$;

grant execute on function public.zx_pass_state(bigint, text, uuid) to anon, authenticated;
grant execute on function public.zx_pass_buy(bigint, text, uuid, boolean) to anon, authenticated;
grant execute on function public.zx_pass_claim(bigint, text, uuid, int, boolean) to anon, authenticated;
revoke all on function public._zx_season() from public, anon, authenticated;

-- ====================================================================================================
-- 2026-10-31 · Notify
-- ====================================================================================================
-- cihaz bildirimleri: arka plandaki işçi 15 dakikada bir sorar (oturum gerekmez)
create or replace function public.zx_notify(p_id bigint, p_key text, p_since bigint) returns jsonb
language plpgsql security definer set search_path = public as $$
declare a public.accounts := public._zx_auth(p_id, p_key); since timestamptz := to_timestamp(greatest(p_since, 0) / 1000.0);
begin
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

-- ====================================================================================================
-- 2026-11-01 · Crate
-- ====================================================================================================
-- Elmas Sandığı: zar sunucuda atılır; kaplama sahipliği sunucuda tutulur; 50 açılışta efsanevi garanti.
-- Ödül kodları Data.rs SKINS / eşya kimlikleriyle aynı.

create table if not exists public.skins_owned (
  account_id bigint not null references public.accounts(id) on delete cascade,
  skin text not null,
  created_at timestamptz not null default now(),
  primary key (account_id, skin)
);
alter table public.skins_owned enable row level security;

create table if not exists public.crate_pity (
  account_id bigint primary key references public.accounts(id) on delete cascade,
  opens int not null default 0,
  since_legend int not null default 0
);
alter table public.crate_pity enable row level security;

create or replace function public.zx_crate_open(p_id bigint, p_key text, p_sid uuid, p_n int) returns jsonb
language plpgsql security definer set search_path = public as $$
declare a public.accounts := public._zx_auth(p_id, p_key); s public.sessions; d jsonb;
        cost int := case when p_n = 10 then 1080 else 120 end; n int := case when p_n = 10 then 10 else 1 end;
        legend text[] := array['sk_night', 'sk_blood', 'sk_frost', 'sk_gold', 'vs_gold', 'vs_flame'];
        epic text[] := array['sk_toxic', 'sk_shadow', 'vs_camo', 'vs_neon'];
        pity int; r int; got text; out text[] := '{}'; gold bigint := 0; i int; pick text[]; legend_hit boolean;
begin
  perform public._zx_maint_check(a);
  s := public._zx_session(a, p_sid);
  select data::jsonb into d from public.characters where account_id = a.id and server = s.server;
  if coalesce((d ->> 'gems')::int, 0) < cost then raise exception 'Yetersiz elmas (% gerekli)', cost; end if;
  insert into public.crate_pity (account_id) values (a.id) on conflict do nothing;
  select since_legend into pity from public.crate_pity where account_id = a.id for update;
  for i in 1..n loop
    pity := pity + 1;
    r := floor(random() * 10000)::int;
    legend_hit := r < 150 or pity >= 50;
    if legend_hit then
      -- garanti/şans: önce sahip olunmayan efsanevi
      select array_agg(x) into pick from unnest(legend) x where not exists (select 1 from public.skins_owned o where o.account_id = a.id and o.skin = x);
      if pick is null then pick := legend; end if;
      got := pick[1 + floor(random() * array_length(pick, 1))::int];
      pity := 0;
    elsif r < 550 then got := epic[1 + floor(random() * 4)::int];
    elsif r < 650 then got := 'ring_titan:1';
    elsif r < 1150 then got := 'titan_shard:2';
    elsif r < 1500 then got := 'neck_dark:1';
    elsif r < 2400 then got := 'dark_crystal:2';
    elsif r < 3500 then got := 'potion_power:3';
    elsif r < 4600 then got := 'chest_military:1';
    elsif r < 6100 then got := 'medkit:5';
    elsif r < 7800 then got := 'potion_heal:3';
    else got := 'gold:1000';
    end if;
    if got not like '%:%' then
      -- kaplama: zaten varsa altına döner
      if exists (select 1 from public.skins_owned o where o.account_id = a.id and o.skin = got) then
        got := case when got = any(legend) then 'gold:2000' else 'gold:800' end;
      else
        insert into public.skins_owned (account_id, skin) values (a.id, got);
      end if;
    end if;
    if got like 'gold:%' then gold := gold + split_part(got, ':', 2)::int; end if;
    out := out || got;
  end loop;
  update public.crate_pity set opens = opens + n, since_legend = pity where account_id = a.id;
  insert into public.grants (account_id, gems, gold, note) values (a.id, -cost, gold, 'elmas sandığı ×' || n);
  perform public._zx_log(a.id, 'shop', 'Elmas Sandığı açtı ×' || n || ': ' || array_to_string(out, ', '));
  return jsonb_build_object('cost', cost, 'rewards', to_jsonb(out), 'pity', 50 - pity);
end $$;

create or replace function public.zx_skins(p_id bigint, p_key text) returns jsonb
language plpgsql security definer set search_path = public as $$
declare a public.accounts := public._zx_auth(p_id, p_key);
begin
  return jsonb_build_object('owned', coalesce((select jsonb_agg(skin) from public.skins_owned where account_id = a.id), '[]'::jsonb),
    'pity', 50 - coalesce((select since_legend from public.crate_pity where account_id = a.id), 0));
end $$;

grant execute on function public.zx_crate_open(bigint, text, uuid, int) to anon, authenticated;
grant execute on function public.zx_skins(bigint, text) to anon, authenticated;

-- ====================================================================================================
-- 2026-11-02 · Renumber Accounts
-- ====================================================================================================
-- (Uygulandı: zenvex-online, 22.10.2026) Hesap ID'leri 1'den yeniden numaralandı (kayıt sırasıyla, boşluksuz);
-- 0 yönetici aynı kaldı. Hesaba bağlı tüm yabancı anahtarlar ON UPDATE CASCADE yapıldı ki ID değişince izlesinler;
-- FK'sız Sezon Bileti tabloları elle güncellenir. Sonraki yeni hesap en büyük ID + 1'den başlar.
do $$
declare r record;
begin
  for r in select conname, conrelid::regclass as tbl, pg_get_constraintdef(oid) as def
           from pg_constraint where contype = 'f' and confrelid = 'public.accounts'::regclass and confupdtype <> 'c' loop
    execute format('alter table %s drop constraint %I', r.tbl, r.conname);
    execute format('alter table %s add constraint %I %s on update cascade', r.tbl, r.conname, r.def);
  end loop;
end $$;

alter table public.accounts alter column id set generated by default;
do $$
declare r record; n bigint := 0;
begin
  for r in select id from public.accounts where id <> 0 order by created_at, id loop
    n := n + 1;
    if r.id <> n then
      update public.accounts set id = n where id = r.id;
      update public.pass_owned set account_id = n where account_id = r.id;
      update public.pass_claims set account_id = n where account_id = r.id;
    end if;
  end loop;
  execute format('alter table public.accounts alter column id restart with %s', n + 1);
end $$;
alter table public.accounts alter column id set generated always;

-- ====================================================================================================
-- 2026-11-02 · Save Fix
-- ====================================================================================================
-- Kayıt doğrulama düzeltmesi: elmas/altın harcamaları (sandık, bilet) grants'a eksi yazılır. Bir kayıt geri
-- alındığında istemci harcamayı kaybedip eski miktarı gönderiyordu; eksi kayıt doğrulama penceresinde kaldığı için
-- her kayıt ("elmas +0") hile sayılıp sonsuza dek reddediliyordu. Artık yalnız gerçek artış (pozitif ödüllerin
-- üstü) reddedilir; uygulanmamış harcama sunucuda düşülür ve düzeltilmiş kayıt istemciye geri gönderilir.
create or replace function public.zx_save3(p_id bigint, p_key text, p_sid uuid, p_seq bigint, p_sig text,
  p_level int, p_data text, p_kills int, p_xp bigint) returns jsonb
language plpgsql security definer set search_path = public, extensions as $$
declare a public.accounts := public._zx_auth(p_id, p_key); s public.sessions; old public.characters; d jsonb; od jsonb;
        mins double precision; g_gems bigint; g_gold bigint; g_lv bigint; bad text := ''; r jsonb; pt bigint;
        dg bigint; dgo bigint; og bigint; ogo bigint; fixed boolean := false;
begin
  perform public._zx_maint_check(a);
  s := public._zx_session(a, p_sid);
  if p_seq <= s.seq then raise exception 'Eski kayıt'; end if;
  if encode(hmac(p_seq::text || ':' || p_data, s.secret, 'sha256'), 'hex') <> lower(coalesce(p_sig, '')) then
    perform public._zx_flag(a.id, 'sig', 'Kayıt imzası tutmadı');
    raise exception 'HILE|Kayıt imzası geçersiz';
  end if;
  begin d := p_data::jsonb; exception when others then raise exception 'Bozuk kayıt'; end;
  select * into old from public.characters where account_id = a.id and server = s.server;
  if old.account_id is not null and old.data ~ '^\s*\{' and a.id <> 0 then
    od := old.data::jsonb;
    mins := greatest(extract(epoch from now() - greatest(old.updated_at, s.started_at - interval '10 minutes')) / 60.0, 0.25);
    select coalesce(sum(gems), 0), coalesce(sum(gold), 0), coalesce(sum(levels), 0) into g_gems, g_gold, g_lv
      from public.grants where account_id = a.id and created_at > old.updated_at - interval '5 seconds';
    og := coalesce((od ->> 'gems')::bigint, 0); ogo := coalesce((od ->> 'gold')::bigint, 0);
    dg := coalesce((d ->> 'gems')::bigint, 0) - og;
    dgo := coalesce((d ->> 'gold')::bigint, 0) - ogo;
    if dg > greatest(g_gems, 0) + 3 + mins * 2 then
      bad := bad || 'elmas +' || dg || '; ';
    elsif dg > g_gems + 3 + mins * 2 then
      d := jsonb_set(d, '{gems}', to_jsonb(greatest(og + g_gems, 0))); fixed := true;
    end if;
    if dgo > greatest(g_gold, 0) + 3000 + mins * 4000 then
      bad := bad || 'altın +' || dgo || '; ';
    elsif dgo > g_gold + 3000 + mins * 4000 then
      d := jsonb_set(d, '{gold}', to_jsonb(greatest(ogo + g_gold, 0))); fixed := true;
    end if;
    if p_level - old.level > g_lv + 2 + floor(mins) then
      bad := bad || 'seviye ' || old.level || '→' || p_level || '; ';
    end if;
    if bad <> '' then
      perform public._zx_flag(a.id, 'save', bad || round(mins::numeric, 1) || ' dk');
      update public.sessions set seq = p_seq where account_id = a.id;
      return jsonb_build_object('ok', false, 'rollback', old.data, 'msg', 'Kayıt sunucuda doğrulanamadı, son geçerli kayda dönüldü');
    end if;
  end if;
  pt := greatest(coalesce((d ->> 'play_time')::double precision, 0)::bigint, 0);
  update public.sessions set seq = p_seq, last_save = now(), last_beat = now() where account_id = a.id;
  r := public.zx_save2(p_id, p_key, s.server, p_level, case when fixed then d::text else p_data end, p_kills, p_xp);
  update public.characters set play_seconds = greatest(play_seconds, pt) where account_id = a.id and server = s.server;
  perform public._zx_char_counters(a.id, s.server, d);
  if fixed then
    return jsonb_build_object('ok', false, 'rollback', d::text, 'msg', 'Harcaman Sunucuyla Eşitlendi');
  end if;
  return r;
end $$;

-- ====================================================================================================
-- 2026-11-03 · Heartbeat
-- ====================================================================================================
-- Nabız: okunmamış posta sayısı (oyundayken posta rozeti güncellenir) ve sahte hız hilesi işaretinin düzeltmesi.
-- Hız kontrolü artık yalnız nabzın kendi zamanına (speed_at) bakar: zx_save3 kayıtta last_beat'i şimdiye çektiği için
-- kayıttan hemen sonraki nabızda gerçek süre ~0 görünüyor, oyun saati 15 sn ilerlemiş oluyordu (herkes "hız" işareti alıyordu).
alter table public.sessions add column if not exists speed_at timestamptz;

create or replace function public.zx_heartbeat(p_id bigint, p_key text, p_sid uuid, p_game_time double precision)
returns jsonb language plpgsql security definer set search_path = public as $$
declare a public.accounts := public._zx_auth(p_id, p_key); s public.sessions; wall double precision; dg double precision;
begin
  perform public._zx_maint_check(a);
  select * into s from public.sessions where account_id = a.id;
  if s.account_id is null or s.sid <> p_sid then
    raise exception 'OTURUM|Hesabına başka bir cihazdan girildi' using errcode = '28000';
  end if;
  wall := extract(epoch from now() - coalesce(s.speed_at, s.started_at));
  dg := p_game_time - s.game_time;
  if s.speed_at is not null and s.game_time > 0 and dg > wall * 1.25 + 8 and a.id <> 0 then
    perform public._zx_flag(a.id, 'speed', 'Oyun saati ' || round(dg::numeric, 1) || ' sn, gerçek ' || round(wall::numeric, 1) || ' sn');
  end if;
  update public.sessions set last_beat = now(), speed_at = now(), game_time = greatest(p_game_time, 0) where account_id = a.id;
  return jsonb_build_object('ok', true, 'time', (extract(epoch from now()) * 1000)::bigint,
    'actions', (select count(*) from public.admin_actions where account_id = a.id and done_at is null),
    'unread', (select count(*) from public.mail m where m.account_id = a.id and not m.read and not m.deleted
               and (m.favorite or m.created_at > now() - interval '30 days')),
    'trade', (select t.id from public.trades t where ((t.a = a.id and not t.a_claimed) or (t.b = a.id and not t.b_claimed))
               and t.state in ('done', 'cancel') order by t.id desc limit 1));
end $$;

-- ====================================================================================================
-- 2026-11-04 · Vehicle Orders
-- ====================================================================================================
-- Araç üretimi (Tamirci Viktor): oyuncu parçaları verir, araç belirli sürede hazırlanır ve postayla anahtar gelir.
-- Zamanlayıcı yok: hazır olan siparişler oyuncunun nabzında (15 sn) ve posta listesinde teslim edilir (_zx_deliver).
create table if not exists public.vehicle_orders (
  id bigserial primary key,
  account_id bigint not null references public.accounts(id) on update cascade on delete cascade,
  item text not null,
  name text not null,
  ready_at timestamptz not null,
  delivered boolean not null default false,
  created_at timestamptz not null default now()
);
create index if not exists vehicle_orders_pending on public.vehicle_orders (account_id) where not delivered;
alter table public.vehicle_orders enable row level security;

-- Hazır siparişleri postaya bırakır (anahtar eşyası ekli)
create or replace function public._zx_deliver(p bigint) returns void
language plpgsql security definer set search_path = public as $$
declare o record;
begin
  for o in update public.vehicle_orders set delivered = true
           where account_id = p and not delivered and ready_at <= now() returning * loop
    insert into public.mail (account_id, sender, title, body, items, kind)
    values (p, 'Tamirci Viktor', o.name || ' Hazır!',
            'Aracın hazır. Anahtarı çantana al, kullanınca aracın yanına gelir. Bozulursa bana getir, onarırım.',
            jsonb_build_array(jsonb_build_object('id', o.item, 'n', 1)), 'reward');
  end loop;
end $$;
revoke all on function public._zx_deliver(bigint) from public, anon, authenticated;

-- Sipariş: araç türü (0 motosiklet 10 dk, 1 araba 30 dk). Parçalar istemcide düşülür; aynı anda en çok 2 bekleyen sipariş.
create or replace function public.zx_vehicle_order(p_id bigint, p_key text, p_sid uuid, p_kind int)
returns jsonb language plpgsql security definer set search_path = public as $$
declare a public.accounts := public._zx_auth(p_id, p_key); it text; nm text; mins int; at timestamptz;
begin
  perform public._zx_maint_check(a);
  perform public._zx_session(a, p_sid);
  if p_kind = 0 then it := 'veh_moto'; nm := 'Motosiklet'; mins := 10;
  elsif p_kind = 1 then it := 'veh_car'; nm := 'Araba'; mins := 30;
  else raise exception 'Araç yok'; end if;
  if (select count(*) from public.vehicle_orders where account_id = a.id and not delivered) >= 2 then
    raise exception 'Viktor şu an 2 araç üretiyor, biri bitince gel';
  end if;
  at := now() + make_interval(mins => mins);
  insert into public.vehicle_orders (account_id, item, name, ready_at) values (a.id, it, nm, at);
  return jsonb_build_object('ok', true, 'ready', (extract(epoch from at) * 1000)::bigint);
end $$;

-- Bekleyen siparişler (Viktor ekranı)
create or replace function public.zx_vehicle_orders(p_id bigint, p_key text)
returns jsonb language plpgsql security definer set search_path = public as $$
declare a public.accounts := public._zx_auth(p_id, p_key);
begin
  perform public._zx_deliver(a.id);
  return coalesce((select jsonb_agg(jsonb_build_object('name', name, 'item', item, 'ready', (extract(epoch from ready_at) * 1000)::bigint) order by ready_at)
                   from public.vehicle_orders where account_id = a.id and not delivered), '[]'::jsonb);
end $$;

-- Posta listesi ve nabız: önce hazır siparişleri teslim et
create or replace function public.zx_mail_list(p_id bigint, p_key text)
returns jsonb language plpgsql security definer set search_path = public as $$
declare a public.accounts := public._zx_auth(p_id, p_key); r jsonb;
begin
  perform public._zx_deliver(a.id);
  select coalesce(jsonb_agg(jsonb_build_object('id', id, 'from', sender, 'title', title, 'body', body, 'gold', gold, 'xp', xp,
    'gems', gems, 'items', items, 'read', read, 'claimed', claimed, 'favorite', favorite, 'kind', kind,
    'ts', (extract(epoch from created_at) * 1000)::bigint,
    'expires', case when favorite then null else (extract(epoch from created_at + interval '30 days') * 1000)::bigint end) order by id desc), '[]'::jsonb)
  into r from (select * from public.mail where account_id = a.id and not deleted
               and (favorite or created_at > now() - interval '30 days') order by id desc limit 60) m;
  update public.mail set read = true where account_id = a.id and not read and not deleted;
  return r;
end $$;

create or replace function public.zx_heartbeat(p_id bigint, p_key text, p_sid uuid, p_game_time double precision)
returns jsonb language plpgsql security definer set search_path = public as $$
declare a public.accounts := public._zx_auth(p_id, p_key); s public.sessions; wall double precision; dg double precision;
begin
  perform public._zx_maint_check(a);
  select * into s from public.sessions where account_id = a.id;
  if s.account_id is null or s.sid <> p_sid then
    raise exception 'OTURUM|Hesabına başka bir cihazdan girildi' using errcode = '28000';
  end if;
  wall := extract(epoch from now() - coalesce(s.speed_at, s.started_at));
  dg := p_game_time - s.game_time;
  if s.speed_at is not null and s.game_time > 0 and dg > wall * 1.25 + 8 and a.id <> 0 then
    perform public._zx_flag(a.id, 'speed', 'Oyun saati ' || round(dg::numeric, 1) || ' sn, gerçek ' || round(wall::numeric, 1) || ' sn');
  end if;
  update public.sessions set last_beat = now(), speed_at = now(), game_time = greatest(p_game_time, 0) where account_id = a.id;
  perform public._zx_deliver(a.id);
  return jsonb_build_object('ok', true, 'time', (extract(epoch from now()) * 1000)::bigint,
    'actions', (select count(*) from public.admin_actions where account_id = a.id and done_at is null),
    'unread', (select count(*) from public.mail m where m.account_id = a.id and not m.read and not m.deleted
               and (m.favorite or m.created_at > now() - interval '30 days')),
    'trade', (select t.id from public.trades t where ((t.a = a.id and not t.a_claimed) or (t.b = a.id and not t.b_claimed))
               and t.state in ('done', 'cancel') order by t.id desc limit 1));
end $$;

-- ====================================================================================================
-- 2026-11-05 · Event Titles Board Cache
-- ====================================================================================================
-- Etkinlik ödülleri v2 ve sıralama önbelleği.
-- 1) İlk 3 ödülü: 1. yüzük, 2. kolye, 3. etkinlik silahı (kask kalktı). İlk 3 ayrıca 30 gün takılabilen etkinlik unvanı alır
--    (ör. "Kan Ayı Kralı"), etkinlik bittikten sonra da 30 gün geçerli.
-- 2) Sıralama tabloları her 15 dakikada bir hesaplanır (board_cache); unvanlar da bu önbellekten okunur. Ad ve fotoğraf
--    önbellekte tutulmaz, hesap satırından canlı gelir (değişiklik anında görünür; istemci fotoğrafı 5 dk önbellekte tutar).

-- ---------------------------------------------------------------- etkinlik unvanları
create table if not exists public.event_titles (
  account_id bigint not null references public.accounts(id) on update cascade on delete cascade,
  kind text not null,                -- etkinlik türü (blood_moon ...)
  rank int not null,                 -- 1, 2, 3
  name text not null,
  expires_at timestamptz not null,
  primary key (account_id, kind)
);
alter table public.event_titles enable row level security;

create or replace function public._zx_event_rank_name(t text, r int) returns text
language sql immutable as $$
  select t || case r when 1 then ' Kralı' when 2 then ' Şampiyonu' else ' Savaşçısı' end
$$;

create or replace function public._zx_event_finalize(force boolean default false) returns void
language plpgsql security definer set search_path = public as $$
declare e public.events; r record; t text; pre text; it text; nm text; gems int;
begin
  for e in select * from public.events where active and not finalized and (force or ends_at <= now()) for update loop
    t := e.title; pre := public._zx_event_item(e.kind);
    for r in select s.account_id, s.score, row_number() over (order by s.score desc, s.updated_at) as rk
             from public.event_scores s where s.event_id = e.id and s.score > 0 order by s.score desc limit 100 loop
      if r.rk <= 3 then
        if r.rk = 1 then it := 'ev_' || pre || '_ring'; nm := t || ' Kralı Yüzüğü'; gems := 1000;
        elsif r.rk = 2 then it := 'ev_' || pre || '_neck'; nm := t || ' Şampiyonu Kolyesi'; gems := 700;
        else it := 'ev_' || pre || '_weapon'; nm := public._zx_event_weapon_name(pre); gems := 500; end if;
        insert into public.mail (account_id, sender, title, body, gems, items, kind)
        values (r.account_id, 'Zenvex', t || ': ' || r.rk || '. Sıra!', t || ' etkinliğini ' || r.rk || '. sırada bitirdin (' || r.score ||
          ' puan). Ödülün: ' || nm || ' (30 gün), ' || gems || ' elmas ve 30 gün takabileceğin "' || public._zx_event_rank_name(t, r.rk::int) ||
          '" unvanı. Tebrikler!', gems, jsonb_build_array(jsonb_build_object('id', it, 'n', 1)), 'event');
        insert into public.timed_items (account_id, item, expires_at) values (r.account_id, it, now() + interval '30 days')
        on conflict (account_id, item) do update set expires_at = excluded.expires_at, removed = false;
        insert into public.event_titles (account_id, kind, rank, name, expires_at)
        values (r.account_id, e.kind, r.rk, public._zx_event_rank_name(t, r.rk::int), now() + interval '30 days')
        on conflict (account_id, kind) do update set rank = excluded.rank, name = excluded.name, expires_at = excluded.expires_at;
      elsif r.rk <= 10 then
        insert into public.mail (account_id, sender, title, body, gems, items, kind)
        values (r.account_id, 'Zenvex', t || ': İlk 10', t || ' etkinliğini ' || r.rk || '. sırada bitirdin. Ödülün: 300 elmas, 5 titan parçası, 5 güç iksiri, 10 ilk yardım.',
          300, '[{"id":"titan_shard","n":5},{"id":"potion_power","n":5},{"id":"medkit","n":10}]'::jsonb, 'event');
      else
        insert into public.mail (account_id, sender, title, body, gems, items, kind)
        values (r.account_id, 'Zenvex', t || ': İlk 100', t || ' etkinliğini ' || r.rk || '. sırada bitirdin. Ödülün: 100 elmas ve 5 ilk yardım.',
          100, '[{"id":"medkit","n":5}]'::jsonb, 'event');
      end if;
    end loop;
    update public.events set active = false, finalized = true, ends_at = least(ends_at, now()) where id = e.id;
  end loop;
end $$;
revoke all on function public._zx_event_finalize(boolean) from public, anon, authenticated;

create or replace function public._zx_event_weapon_name(pre text) returns text
language sql immutable as $$
  select case pre when 'blood' then 'Kan Ayı Orağı' when 'titan' then 'Titan Kırıcı Balyoz' when 'base' then 'Fırtına Baltası'
    when 'scrap' then 'Hurdacı Testere Kılıcı' when 'pack' then 'Sürü Lideri Pençesi' when 'breath' then 'Son Nefes Tırpanı' else 'Etkinlik Silahı' end
$$;

-- ---------------------------------------------------------------- sıralama önbelleği (15 dk)
create table if not exists public.board_cache (
  kind text not null,
  account_id bigint not null,
  v bigint not null,
  rk bigint not null,
  at timestamptz not null default now(),   -- hesaplama kuşağı: geçerli satırlar board_meta.at ile eşleşenler
  primary key (kind, account_id)
);
create index if not exists board_cache_rank on public.board_cache (kind, rk);
create table if not exists public.board_meta (kind text primary key, at timestamptz not null);
alter table public.board_cache enable row level security;
alter table public.board_meta enable row level security;

-- kategoriyi gerekiyorsa yeniden hesaplar (ilk 10 tutulur; aynı anda tek hesaplama)
create or replace function public._zx_board_refresh(k text) returns timestamptz
language plpgsql security definer set search_path = public as $$
declare at0 timestamptz; t timestamptz := clock_timestamp();
begin
  select m.at into at0 from public.board_meta m where m.kind = k;
  if at0 is not null and at0 > now() - interval '15 minutes' then return at0; end if;
  if not pg_try_advisory_xact_lock(hashtext('zx_board:' || k)) then return coalesce(at0, now()); end if;
  insert into public.board_cache (kind, account_id, v, rk, at)
  select k, x.account_id, x.v, x.rk, t from (
    select s.account_id, s.v, rank() over (order by s.v desc, s.t) rk from public._zx_cat(k) s where s.v > 0) x
  where x.rk <= 10
  on conflict (kind, account_id) do update set v = excluded.v, rk = excluded.rk, at = excluded.at;
  insert into public.board_meta (kind, at) values (k, t) on conflict (kind) do update set at = excluded.at;
  return t;
end $$;
revoke all on function public._zx_board_refresh(text) from public, anon, authenticated;

create or replace function public._zx_board_kinds() returns text[]
language sql immutable as $$ select array['level', 'kills', 'pvp', 'titan', 'soldiers', 'bases', 'dog', 'crafted', 'time'] $$;

-- zx_board artık önbellekten (volatile: gerekiyorsa yeniler)
create or replace function public.zx_board(p_kind text) returns jsonb
language plpgsql security definer set search_path = public as $$
begin
  if not (p_kind = any(public._zx_board_kinds())) then return '[]'::jsonb; end if;
  perform public._zx_board_refresh(p_kind);
  return coalesce((select jsonb_agg(jsonb_build_object('rank', x.rk, 'id', a.id, 'name', a.name, 'avatar', a.avatar, 'frame', a.frame, 'photo', a.photo,
      'v', x.v, 'clan', (select name from public.clans where id = a.clan_id), 'title', public._zx_title(a),
      'banned', a.banned_until is not null and a.banned_until > now(), 'vip', a.vip_until is not null and a.vip_until > now()) order by x.rk, x.v desc)
    from public.board_cache x join public.board_meta m on m.kind = x.kind and m.at = x.at
    join public.accounts a on a.id = x.account_id where x.kind = p_kind), '[]'::jsonb);
end $$;

-- sıradaki yenileme zamanı (istemci geri sayım gösterir)
create or replace function public.zx_board_next(p_kind text) returns bigint
language sql stable security definer set search_path = public as $$
  select (extract(epoch from coalesce((select at from public.board_meta where kind = p_kind), now()) + interval '15 minutes') * 1000)::bigint
$$;

-- unvanlar: önbellekteki ilk 10 sıraları + süresi dolmamış etkinlik unvanları (tür "ev:<etkinlik>")
create or replace function public._zx_titles(p bigint) returns jsonb
language sql stable security definer set search_path = public as $$
  select coalesce((select jsonb_agg(j) from (
    select jsonb_build_object('kind', b.kind, 'rank', b.rk, 'name', public._zx_cat_title(b.kind) || ' #' || b.rk) j
      from public.board_cache b join public.board_meta m on m.kind = b.kind and m.at = b.at where b.account_id = p
    union all
    select jsonb_build_object('kind', 'ev:' || e.kind, 'rank', e.rank, 'name', e.name,
                              'until', (extract(epoch from e.expires_at) * 1000)::bigint)
      from public.event_titles e where e.account_id = p and e.expires_at > now()) q), '[]'::jsonb)
$$;

create or replace function public._zx_title(a public.accounts) returns jsonb
language plpgsql stable security definer set search_path = public as $$
declare r bigint; e public.event_titles;
begin
  if a.title_kind = '' then return null; end if;
  if a.title_kind like 'ev:%' then
    select * into e from public.event_titles where account_id = a.id and kind = substr(a.title_kind, 4) and expires_at > now();
    if e.account_id is null then return null; end if;
    return jsonb_build_object('kind', a.title_kind, 'rank', e.rank, 'name', e.name);
  end if;
  select b.rk into r from public.board_cache b join public.board_meta m on m.kind = b.kind and m.at = b.at
   where b.kind = a.title_kind and b.account_id = a.id;
  if r is null then return null; end if;
  return jsonb_build_object('kind', a.title_kind, 'rank', r, 'name', public._zx_cat_title(a.title_kind) || ' #' || r);
end $$;

create or replace function public.zx_title_set(p_id bigint, p_key text, p_kind text) returns jsonb
language plpgsql security definer set search_path = public as $$
declare a public.accounts := public._zx_auth(p_id, p_key);
begin
  if coalesce(p_kind, '') <> '' and not exists (select 1 from jsonb_array_elements(public._zx_titles(a.id)) e where e ->> 'kind' = p_kind) then
    raise exception 'Bu unvan için o sıralamada ilk 10''da ya da etkinlikte ilk 3''te olmalısın';
  end if;
  update public.accounts set title_kind = coalesce(p_kind, '') where id = a.id returning * into a;
  return public._zx_profile(a);
end $$;

grant execute on function public.zx_board(text) to anon, authenticated;
grant execute on function public.zx_board_next(text) to anon, authenticated;

-- tüm sıralamaları gerekiyorsa yeniler (oyunda biri olduğu sürece en geç 15 dakikada bir; nabızdan çağrılır)
create or replace function public._zx_boards_refresh() returns void
language plpgsql security definer set search_path = public as $$
declare k text;
begin
  foreach k in array public._zx_board_kinds() loop perform public._zx_board_refresh(k); end loop;
end $$;
revoke all on function public._zx_boards_refresh() from public, anon, authenticated;

create or replace function public.zx_heartbeat(p_id bigint, p_key text, p_sid uuid, p_game_time double precision)
returns jsonb language plpgsql security definer set search_path = public as $$
declare a public.accounts := public._zx_auth(p_id, p_key); s public.sessions; wall double precision; dg double precision;
begin
  perform public._zx_maint_check(a);
  select * into s from public.sessions where account_id = a.id;
  if s.account_id is null or s.sid <> p_sid then
    raise exception 'OTURUM|Hesabına başka bir cihazdan girildi' using errcode = '28000';
  end if;
  wall := extract(epoch from now() - coalesce(s.speed_at, s.started_at));
  dg := p_game_time - s.game_time;
  if s.speed_at is not null and s.game_time > 0 and dg > wall * 1.25 + 8 and a.id <> 0 then
    perform public._zx_flag(a.id, 'speed', 'Oyun saati ' || round(dg::numeric, 1) || ' sn, gerçek ' || round(wall::numeric, 1) || ' sn');
  end if;
  update public.sessions set last_beat = now(), speed_at = now(), game_time = greatest(p_game_time, 0) where account_id = a.id;
  perform public._zx_deliver(a.id);
  perform public._zx_boards_refresh();
  return jsonb_build_object('ok', true, 'time', (extract(epoch from now()) * 1000)::bigint,
    'actions', (select count(*) from public.admin_actions where account_id = a.id and done_at is null),
    'unread', (select count(*) from public.mail m where m.account_id = a.id and not m.read and not m.deleted
               and (m.favorite or m.created_at > now() - interval '30 days')),
    'trade', (select t.id from public.trades t where ((t.a = a.id and not t.a_claimed) or (t.b = a.id and not t.b_claimed))
               and t.state in ('done', 'cancel') order by t.id desc limit 1));
end $$;

-- ====================================================================================================
-- 2026-11-06 · Avatar Default
-- ====================================================================================================
-- Varsayılan profil resmi artık NPC (Tüccar); kahraman/asker/köpek/zombi resimleri seçilemez.
alter table public.accounts alter column avatar set default 1;

-- ====================================================================================================
-- 2026-11-07 · Search Path
-- ====================================================================================================
-- Güvenlik denetçisi (function_search_path_mutable): search_path'i sabitlenmemiş zx fonksiyonlarına public verilir.
do $$
declare f record;
begin
  for f in select p.oid::regprocedure as sig from pg_proc p join pg_namespace n on n.oid = p.pronamespace
           where n.nspname = 'public' and p.proname like '%zx%' and p.prokind = 'f'
             and not exists (select 1 from unnest(coalesce(p.proconfig, '{}'::text[])) c where c like 'search_path=%') loop
    execute format('alter function %s set search_path = public', f.sig);
  end loop;
end $$;

-- ====================================================================================================
-- 2026-11-08 · Reports
-- ====================================================================================================
-- Oyuncu şikâyeti (oyun içinde oyuncuya dokununca açılan menüden): yöneticinin işaret listesine düşer (_zx_flag 'report').
-- Günde en çok 10 şikâyet, aynı oyuncuya saatte bir.
create table if not exists public.reports (
  id bigserial primary key,
  reporter bigint not null references public.accounts(id) on update cascade on delete cascade,
  target bigint not null references public.accounts(id) on update cascade on delete cascade,
  reason text not null,
  created_at timestamptz not null default now()
);
create index if not exists reports_reporter_day on public.reports (reporter, created_at);
alter table public.reports enable row level security;

create or replace function public.zx_report(p_id bigint, p_key text, p_target bigint, p_reason text) returns jsonb
language plpgsql security definer set search_path = public as $$
declare a public.accounts := public._zx_auth(p_id, p_key); t public.accounts; r text := left(coalesce(trim(p_reason), ''), 120);
begin
  if r = '' then raise exception 'Bir neden seç'; end if;
  select * into t from public.accounts where id = p_target and deleted_at is null;
  if t.id is null then raise exception 'Oyuncu bulunamadı'; end if;
  if t.id = a.id then raise exception 'Kendini şikâyet edemezsin'; end if;
  if (select count(*) from public.reports where reporter = a.id and created_at > now() - interval '1 day') >= 10 then
    raise exception 'Bugün çok fazla şikâyet gönderdin';
  end if;
  if exists (select 1 from public.reports where reporter = a.id and target = t.id and created_at > now() - interval '1 hour') then
    raise exception 'Bu oyuncuyu az önce şikâyet ettin';
  end if;
  insert into public.reports (reporter, target, reason) values (a.id, t.id, r);
  perform public._zx_flag(t.id, 'report', a.name || ' şikâyet etti: ' || r);
  return jsonb_build_object('ok', true);
end $$;
grant execute on function public.zx_report(bigint, text, bigint, text) to anon, authenticated;

-- ====================================================================================================
-- 2026-11-09 · Frames Level Gems
-- ====================================================================================================
-- V11 çerçeveler ve seviye elması.
-- Çerçeveler (şimdilik yalnız bunlar): lv10, lv25, lv50 (seviye), season1 (Sezon #1 bileti), blood (Kanlı Ay etkinliğinde ilk 10).
-- Seviye atlayınca elmas: 2-10 → 25, 11-20 → 50, 21-30 → 100, 31-40 → 150, 41-50 → 250 (her seviye için).
-- Elmas "grants" ile verilir (zx_save3 kayıt doğrulayıcısı artışı bununla eşler); karakter başına son ödüllendirilen seviye tutulur.

alter table public.characters add column if not exists level_gems int not null default 1;
-- mevcut karakterler geriye dönük ödül almaz (yalnız bundan sonraki seviyeler)
update public.characters set level_gems = greatest(level, 1) where level_gems < level;

create table if not exists public.account_frames (
  account_id bigint not null references public.accounts(id) on update cascade on delete cascade,
  frame text not null,
  created_at timestamptz not null default now(),
  primary key (account_id, frame)
);
alter table public.account_frames enable row level security;

create or replace function public._zx_level_gem(l int) returns int
language sql immutable set search_path = public as $$
  select case when l <= 1 then 0 when l <= 10 then 25 when l <= 20 then 50 when l <= 30 then 100 when l <= 40 then 150 else 250 end
$$;

-- açılmış çerçeveler
create or replace function public._zx_frames(p bigint) returns jsonb
language sql stable security definer set search_path = public as $$
  select to_jsonb(array_remove(array[
    case when public._zx_level(p) >= 10 then 'lv10' end,
    case when public._zx_level(p) >= 25 then 'lv25' end,
    case when public._zx_level(p) >= 50 then 'lv50' end,
    case when exists (select 1 from public.pass_owned o where o.account_id = p and o.season = 1) then 'season1' end,
    case when exists (select 1 from public.account_frames f where f.account_id = p and f.frame = 'blood') then 'blood' end
  ], null))
$$;

-- seviye ödülü: son kayıttaki seviyeye kadar ödüllendirilmemiş her seviye için elmas (oturumun sunucusundaki karakter)
create or replace function public.zx_level_gems(p_id bigint, p_key text, p_sid uuid) returns jsonb
language plpgsql security definer set search_path = public as $$
declare a public.accounts := public._zx_auth(p_id, p_key); s public.sessions; c public.characters; total int := 0; l int;
begin
  s := public._zx_session(a, p_sid);
  select * into c from public.characters where account_id = a.id and server = s.server for update;
  if c.account_id is null or c.level <= c.level_gems then
    return jsonb_build_object('gems', 0);
  end if;
  for l in (c.level_gems + 1)..least(c.level, 60) loop total := total + public._zx_level_gem(l); end loop;
  update public.characters set level_gems = c.level where account_id = a.id and server = s.server;
  if total > 0 then
    insert into public.grants (account_id, gems, gold, note) values (a.id, total, 0, 'seviye ödülü ' || c.level_gems || '→' || c.level);
  end if;
  return jsonb_build_object('gems', total, 'from', c.level_gems, 'to', c.level);
end $$;
grant execute on function public.zx_level_gems(bigint, text, uuid) to anon, authenticated;

-- eski çerçeveler yenilerine taşınır (bronz → Sv 10, gümüş/altın → Sv 25, diğerleri kaldırılır)
update public.accounts set frame = case frame when 'bronze' then 'lv10' when 'silver' then 'lv25' when 'gold' then 'lv25' else '' end
 where frame not in ('', 'lv10', 'lv25', 'lv50', 'season1', 'blood');

create or replace function public.zx_profile_set(p_id bigint, p_key text, p_avatar integer, p_frame text)
returns jsonb language plpgsql security definer set search_path = public as $$
declare a public.accounts := public._zx_auth(p_id, p_key); f text := coalesce(p_frame, '');
begin
  if p_avatar < 0 or p_avatar > 63 then raise exception 'Geçersiz fotoğraf'; end if;
  if f <> '' and not (public._zx_frames(a.id) ? f) then
    raise exception '%', case f when 'lv10' then '10. seviyede açılır' when 'lv25' then '25. seviyede açılır' when 'lv50' then '50. seviyede açılır'
      when 'season1' then 'Sezon #1 bileti alınınca açılır' when 'blood' then 'Kanlı Ay etkinliğinde ilk 10''a girince açılır' else 'Bu çerçeve yok' end;
  end if;
  update public.accounts set avatar = p_avatar, frame = left(f, 24) where id = a.id returning * into a;
  return public._zx_profile(a);
end $$;

-- Kanlı Ay: geçmiş etkinliklerin ilk 10'una çerçeve
insert into public.account_frames (account_id, frame)
select x.account_id, 'blood' from (
  select s.account_id, row_number() over (partition by s.event_id order by s.score desc, s.updated_at) rk
  from public.event_scores s join public.events e on e.id = s.event_id
  where e.kind = 'blood_moon' and e.finalized and s.score > 0) x
where x.rk <= 10
on conflict do nothing;

-- etkinlik kapanışı: Kanlı Ay ilk 10 çerçevesi
create or replace function public._zx_event_finalize(force boolean default false) returns void
language plpgsql security definer set search_path = public as $$
declare e public.events; r record; t text; pre text; it text; nm text; gems int;
begin
  for e in select * from public.events where active and not finalized and (force or ends_at <= now()) for update loop
    t := e.title; pre := public._zx_event_item(e.kind);
    for r in select s.account_id, s.score, row_number() over (order by s.score desc, s.updated_at) as rk
             from public.event_scores s where s.event_id = e.id and s.score > 0 order by s.score desc limit 100 loop
      -- Kanlı Ay: ilk 10'a kalıcı çerçeve
      if e.kind = 'blood_moon' and r.rk <= 10 then
        insert into public.account_frames (account_id, frame) values (r.account_id, 'blood') on conflict do nothing;
      end if;
      if r.rk <= 3 then
        if r.rk = 1 then it := 'ev_' || pre || '_ring'; nm := t || ' Kralı Yüzüğü'; gems := 1000;
        elsif r.rk = 2 then it := 'ev_' || pre || '_neck'; nm := t || ' Şampiyonu Kolyesi'; gems := 700;
        else it := 'ev_' || pre || '_weapon'; nm := public._zx_event_weapon_name(pre); gems := 500; end if;
        insert into public.mail (account_id, sender, title, body, gems, items, kind)
        values (r.account_id, 'Zenvex', t || ': ' || r.rk || '. Sıra!', t || ' etkinliğini ' || r.rk || '. sırada bitirdin (' || r.score ||
          ' puan). Ödülün: ' || nm || ' (30 gün), ' || gems || ' elmas ve 30 gün takabileceğin "' || public._zx_event_rank_name(t, r.rk::int) ||
          '" unvanı. Tebrikler!', gems, jsonb_build_array(jsonb_build_object('id', it, 'n', 1)), 'event');
        insert into public.timed_items (account_id, item, expires_at) values (r.account_id, it, now() + interval '30 days')
        on conflict (account_id, item) do update set expires_at = excluded.expires_at, removed = false;
        insert into public.event_titles (account_id, kind, rank, name, expires_at)
        values (r.account_id, e.kind, r.rk, public._zx_event_rank_name(t, r.rk::int), now() + interval '30 days')
        on conflict (account_id, kind) do update set rank = excluded.rank, name = excluded.name, expires_at = excluded.expires_at;
      elsif r.rk <= 10 then
        insert into public.mail (account_id, sender, title, body, gems, items, kind)
        values (r.account_id, 'Zenvex', t || ': İlk 10', t || ' etkinliğini ' || r.rk || '. sırada bitirdin. Ödülün: 300 elmas, 5 titan parçası, 5 güç iksiri, 10 ilk yardım.',
          300, '[{"id":"titan_shard","n":5},{"id":"potion_power","n":5},{"id":"medkit","n":10}]'::jsonb, 'event');
      else
        insert into public.mail (account_id, sender, title, body, gems, items, kind)
        values (r.account_id, 'Zenvex', t || ': İlk 100', t || ' etkinliğini ' || r.rk || '. sırada bitirdin. Ödülün: 100 elmas ve 5 ilk yardım.',
          100, '[{"id":"medkit","n":5}]'::jsonb, 'event');
      end if;
    end loop;
    update public.events set active = false, finalized = true, ends_at = least(ends_at, now()) where id = e.id;
  end loop;
end $$;
revoke all on function public._zx_event_finalize(boolean) from public, anon, authenticated;

-- profil: açılmış çerçeveler listesi eklendi
create or replace function public._zx_profile(a public.accounts) returns jsonb
language sql stable security definer set search_path = public as $$
  select jsonb_build_object(
    'id', a.id, 'name', a.name, 'admin', a.is_admin, 'avatar', a.avatar, 'frame', a.frame, 'photo', a.photo,
    'vip', a.vip_until is not null and a.vip_until > now(), 'vip_until', a.vip_until,
    'clan', (select public._zx_clan_json(c) || jsonb_build_object('owner', c.owner = a.id, 'rank', a.clan_rank,
               'rank_name', public._zx_rank_name(a.clan_rank), 'muted_until', a.clan_muted_until)
             from public.clans c where c.id = a.clan_id),
    'chars', coalesce((select jsonb_object_agg(server, level) from public.characters where account_id = a.id), '{}'::jsonb),
    'level', public._zx_level(a.id), 'kills', public._zx_kills(a.id), 'tags', public._zx_tags(a.id),
    'title', public._zx_title(a), 'titles', public._zx_titles(a.id), 'frames', public._zx_frames(a.id),
    'hours', (select coalesce(sum(play_seconds), 0) / 3600 from public.characters where account_id = a.id),
    'unread', (select count(*) from public.mail m where m.account_id = a.id and not m.read and not m.deleted and (m.favorite or m.created_at > now() - interval '30 days')),
    'friend_req', (select count(*) from public.friends f where f.b = a.id and not f.accepted and not f.removed),
    'dm_unread', (select count(*) from public.dm d where d.to_id = a.id and not d.read),
    'invites', (select count(*) from public.clan_invites i where i.account_id = a.id),
    'key_changed_at', a.key_changed_at,
    'google', a.google_sub is not null)
$$;

-- ====================================================================================================
-- 2026-11-10 · Chat Recent Avatar
-- ====================================================================================================
-- Sohbet geçmişi: gönderenin profil resmi ve çerçevesi (sohbette çerçeveler animasyonlu görünür)
create or replace function public.zx_chat_recent(p_server text) returns jsonb
language sql stable security definer set search_path = public as $$
  select coalesce(jsonb_agg(jsonb_build_object('id', s.id, 'u', s.account_id, 'n', s.name, 'g', s.clan, 'm', s.text,
    'av', a.avatar, 'fr', a.frame,
    'ts', (extract(epoch from s.created_at) * 1000)::bigint) order by s.id), '[]'::jsonb)
  from (select * from public.chat where server = p_server order by id desc limit 30) s
  left join public.accounts a on a.id = s.account_id
$$;

-- ====================================================================================================
-- 2026-11-11 · Clan Xp Fix
-- ====================================================================================================
-- V12.2 klan tecrübesi düzeltmesi.
-- Hata: zx_save2 oyuncunun kazandığı XP'nin tamamını (kayıt başına 20.000'e kadar) klana da yazıyordu; tek kişilik bir klan
-- birkaç günde 9. seviyeye çıkıyordu. Artık:
--  - oyuncu XP'sinin yalnız %5'i klana gider (kayıt başına en çok 1.000),
--  - tutulan üs dakikada 15 klan tecrübesi verir (60 idi),
--  - seviye eşikleri çok daha dik: 3 bin → 1,4 milyon.
-- Mevcut klanlar: eski değerler xp_total_v1 / level_v1 sütunlarında saklanır, toplam tecrübe 20'ye bölünür ve seviye yeni
-- eşiklere göre yeniden hesaplanır (yalnız bir kez).

alter table public.clans add column if not exists xp_total_v1 bigint;
alter table public.clans add column if not exists level_v1 int;

create or replace function public._zx_clan_need(l integer) returns bigint
language sql immutable set search_path = public as $$
  select (array[0, 3000, 10000, 25000, 60000, 140000, 300000, 650000, 1400000])[greatest(1, least(l, 9))]::bigint
$$;

-- tek seferlik: yedekle, ölçekle, seviyeyi yeniden hesapla
update public.clans set xp_total_v1 = xp_total, level_v1 = level, xp_total = xp_total / 20 where xp_total_v1 is null;
update public.clans c set level = coalesce((select max(l) from generate_series(1, 9) l where c.xp_total >= public._zx_clan_need(l)), 1)
 where c.level_v1 is not null;

create or replace function public.zx_save2(p_id bigint, p_key text, p_server text, p_level integer, p_data text, p_kills integer, p_xp bigint)
returns jsonb language plpgsql security definer set search_path = public as $$
declare a public.accounts := public._zx_auth(p_id, p_key); old public.characters; dxp bigint := 0; dk int := 0; cxp bigint := 0;
        c public.clans; lvl int; n int; gold bigint;
begin
  if char_length(p_data) > 400000 then raise exception 'Kayıt çok büyük'; end if;
  select * into old from public.characters where account_id = a.id and server = p_server;
  if old.account_id is not null then
    dxp := least(greatest(p_xp - old.xp_total, 0), 20000);
    dk := least(greatest(p_kills - old.kills, 0), 300);
  end if;
  -- klana oyuncu XP'sinin %5'i
  cxp := dxp / 20;
  begin gold := coalesce((p_data::jsonb ->> 'gold')::bigint, 0); exception when others then gold := 0; end;
  if old.account_id is not null and p_level > old.level then
    perform public._zx_log(a.id, 'level', 'Seviye ' || old.level || ' → ' || p_level);
  end if;
  if not exists (select 1 from public.activity where account_id = a.id and kind = 'save' and created_at > now() - interval '15 minutes') then
    perform public._zx_log(a.id, 'save', 'Sv ' || p_level || ' · ' || gold || ' altın · ' || p_kills || ' öldürme · +' || dk || ' öldürme, +' || dxp || ' XP');
  end if;
  insert into public.characters (account_id, server, level, data, updated_at, kills, xp_total)
  values (a.id, p_server, greatest(1, least(p_level, 999)), p_data, now(), greatest(p_kills, 0), greatest(p_xp, 0))
  on conflict (account_id, server) do update set level = excluded.level, data = excluded.data, updated_at = now(),
    kills = greatest(public.characters.kills, excluded.kills), xp_total = greatest(public.characters.xp_total, excluded.xp_total);
  if a.clan_id is not null and (cxp > 0 or dk > 0) then
    insert into public.clan_xp (clan_id, account_id, week, xp, kills) values (a.clan_id, a.id, public._zx_week(), cxp, dk)
    on conflict (clan_id, account_id, week) do update set xp = public.clan_xp.xp + excluded.xp, kills = public.clan_xp.kills + excluded.kills;
    update public.clans set xp_total = xp_total + cxp where id = a.clan_id returning * into c;
    lvl := c.level;
    while lvl < 9 and c.xp_total >= public._zx_clan_need(lvl + 1) loop lvl := lvl + 1; end loop;
    if lvl > c.level then
      update public.clans set level = lvl where id = c.id;
      insert into public.mail (account_id, sender, title, body, gems, kind)
      select id, c.name, 'Klan Seviye ' || lvl || ': ' || public._zx_clan_title(lvl),
        'Klanın ' || lvl || '. seviyeye ulaştı! Ödülün hesabına bağlıdır, takas edilemez. Üye sınırı: ' || public._zx_clan_cap(lvl) || '.',
        25 * lvl, 'clan'
      from public.accounts where clan_id = c.id;
      get diagnostics n = row_count;
      insert into public.clan_log (clan_id, text) values (c.id, 'Klan ' || lvl || '. seviyeye ulaştı (' || public._zx_clan_title(lvl) || ')');
    end if;
  end if;
  return jsonb_build_object('ok', true, 'clan_xp', cxp,
    'actions', (select count(*) from public.admin_actions where account_id = a.id and done_at is null));
end $$;

-- üs: dakikada 15 klan tecrübesi (60 idi)
do $$
declare d text;
begin
  select pg_get_functiondef('public._zx_bases_tick(text)'::regprocedure) into d;
  if position('least(mins, 10080) * 60)' in d) > 0 then
    execute replace(d, 'least(mins, 10080) * 60)', 'least(mins, 10080) * 15)');
  end if;
end $$;

-- (uygulandı, bir kez) bu haftanın klan sıralaması da aynı ölçeğe çekildi:
-- update public.clan_xp set xp = xp / 20 where week = public._zx_week();

-- ====================================================================================================
-- 2026-11-12 · Admin Devices
-- ====================================================================================================
-- V13 yönetici cihazları: yönetici hesabının (id 0) oturum açtığı her cihaz kalıcı olarak "yönetici cihazı" olur.
--  - Bakım açıkken yönetici cihazından herhangi bir hesapla girilebilir (test hesapları dahil).
--  - Yönetici yetkileri (panel, hileler) yine yalnız yönetici hesabındadır; cihaz yalnız bakım kapısını açar.
-- zx_status(p_device) bakım ekranını göstermeden önce cihazın yönetici cihazı olup olmadığını da söyler.

create table if not exists public.admin_devices (
  device text primary key,
  model text,
  added_at timestamptz not null default now()
);
alter table public.admin_devices enable row level security;

-- şimdiye kadar yönetici hesabının girdiği cihazlar
insert into public.admin_devices (device, model)
select device, max(model) from public.devices where account_id = 0 group by device
on conflict (device) do nothing;

create or replace function public._zx_admin_device(p_device text) returns boolean
language sql stable security definer set search_path = public as $$
  select coalesce(p_device, '') <> '' and exists (select 1 from public.admin_devices where device = p_device)
$$;

-- bakım kontrolü: yönetici hesabı ya da oturumu yönetici cihazında açılmış hesap geçer
create or replace function public._zx_maint_check(a public.accounts) returns void
language plpgsql security definer set search_path = public as $$
declare v jsonb;
begin
  select value into v from public.app_config where key = 'maintenance';
  if coalesce((v ->> 'on')::boolean, false) and not (a.id = 0 and a.is_admin)
     and not exists (select 1 from public.sessions s join public.admin_devices d on d.device = s.device where s.account_id = a.id) then
    raise exception 'BAKIM|%', coalesce(v ->> 'msg', '') using errcode = '28000';
  end if;
end $$;

-- eski istemciler için parametresiz zx_status() yerinde kalır
create or replace function public.zx_status(p_device text) returns jsonb
language sql stable security definer set search_path = public as $$
  select jsonb_build_object('maintenance', (select value from public.app_config where key = 'maintenance'), 'now', now(),
    'admin_device', public._zx_admin_device(p_device))
$$;
grant execute on function public.zx_status(text) to anon, authenticated;

create or replace function public.zx_session_start(p_id bigint, p_key text, p_server text, p_device jsonb)
returns jsonb language plpgsql security definer set search_path = public, extensions as $$
declare a public.accounts := public._zx_auth(p_id, p_key); dev text := left(coalesce(p_device ->> 'id', ''), 80);
        s public.sessions; ch public.characters; br public.banned_devices; adev boolean;
begin
  -- yönetici hesabı girdiği cihazı yönetici cihazı yapar
  if a.id = 0 and a.is_admin and dev <> '' then
    insert into public.admin_devices (device, model) values (dev, left(coalesce(p_device ->> 'model', ''), 80))
    on conflict (device) do update set model = excluded.model;
  end if;
  adev := public._zx_admin_device(dev);
  if not adev then perform public._zx_maint_check(a); end if;
  if p_server not in ('n1', 'n2', 'n3', 'hc') then raise exception 'Geçersiz sunucu'; end if;
  if dev = '' then raise exception 'Cihaz doğrulanamadı'; end if;
  select * into br from public.banned_devices where device = dev and active;
  if br.device is not null and a.id <> 0 then
    raise exception 'BAN|Kalıcı|Bu cihaz yasaklı: %', br.reason using errcode = '28000';
  end if;
  if coalesce((p_device ->> 'sig')::boolean, true) = false or coalesce((p_device ->> 'hook')::boolean, false)
     or coalesce((p_device ->> 'dbg')::boolean, false) then
    perform public._zx_flag(a.id, 'client', 'Giriş reddedildi: ' || p_device::text);
    if a.id <> 0 then raise exception 'Güvenlik kontrolü başarısız: uygulama değiştirilmiş ya da izleniyor'; end if;
  end if;
  if coalesce((p_device ->> 'root')::boolean, false) or coalesce((p_device ->> 'emu')::boolean, false) then
    if not exists (select 1 from public.cheat_flags where account_id = a.id and kind = 'device' and created_at > now() - interval '1 day') then
      perform public._zx_flag(a.id, 'device', 'Root/Emülatör: ' || p_device::text);
    end if;
  end if;
  insert into public.devices (account_id, device, model, info) values (a.id, dev, left(coalesce(p_device ->> 'model', ''), 80), p_device)
  on conflict (account_id, device) do update set last_seen = now(), info = excluded.info, model = excluded.model;
  insert into public.sessions (account_id, sid, secret, server, device, started_at, last_beat, seq, last_save, game_time)
  values (a.id, gen_random_uuid(), encode(gen_random_bytes(24), 'hex'), p_server, dev, now(), now(), 0, null, 0)
  on conflict (account_id) do update set sid = excluded.sid, secret = excluded.secret, server = excluded.server, device = excluded.device,
    started_at = now(), last_beat = now(), seq = 0, last_save = null, game_time = 0
  returning * into s;
  select * into ch from public.characters where account_id = a.id and server = p_server;
  perform public._zx_log(a.id, 'session', 'Oyuna girdi (' || p_server || ', ' || coalesce(p_device ->> 'model', '?') || ')');
  return jsonb_build_object('sid', s.sid, 'secret', s.secret, 'data', coalesce(ch.data, ''), 'time', (extract(epoch from now()) * 1000)::bigint,
    'admin', a.id = 0 and a.is_admin, 'admin_device', adev);
end $$;

-- ====================================================================================================
-- 2026-11-13 · Game Server
-- ====================================================================================================
-- V15 oyun sunucusu (Rust/Server): canlı oyun Supabase Realtime yerine kendi WebSocket sunucumuzda.
--  - zx_net_auth: oyun sunucusu, bağlanan oyuncunun oturumunu doğrular ve imzayı kontrol etmek için oturum sırrını
--    alır. Yalnız servis anahtarı (service_role) çağırabilir; oyuncular çağıramaz.
--  - zx_status: app_config 'game_server' ({"url": "wss://..."}) dolu ise istemciler oyun sunucusuna bağlanır,
--    boşsa eskisi gibi Supabase Realtime kullanılır (sunucu kurulana kadar).

create or replace function public.zx_net_auth(p_id bigint, p_sid uuid) returns jsonb
language plpgsql stable security definer set search_path = public as $$
declare a public.accounts; s public.sessions;
begin
  select * into a from public.accounts where id = p_id;
  if a.id is null or a.deleted_at is not null or (a.banned_until is not null and a.banned_until > now()) then
    raise exception 'OTURUM|Hesap kullanılamıyor' using errcode = '28000';
  end if;
  select * into s from public.sessions where account_id = p_id;
  if s.account_id is null or s.sid <> p_sid or s.last_beat < now() - interval '10 minutes' then
    raise exception 'OTURUM|Oturum geçersiz' using errcode = '28000';
  end if;
  return jsonb_build_object('secret', s.secret, 'name', a.name, 'clan', coalesce(a.clan_id, 0), 'server', s.server,
    'admin', a.id = 0 and a.is_admin);
end $$;
revoke all on function public.zx_net_auth(bigint, uuid) from public, anon, authenticated;
grant execute on function public.zx_net_auth(bigint, uuid) to service_role;

insert into public.app_config (key, value) values ('game_server', '{"url": ""}'::jsonb) on conflict (key) do nothing;

create or replace function public.zx_status(p_device text) returns jsonb
language sql stable security definer set search_path = public as $$
  select jsonb_build_object('maintenance', (select value from public.app_config where key = 'maintenance'), 'now', now(),
    'admin_device', public._zx_admin_device(p_device),
    'net', coalesce((select value from public.app_config where key = 'game_server'), '{}'::jsonb))
$$;
grant execute on function public.zx_status(text) to anon, authenticated;

-- ====================================================================================================
-- 2026-11-14 · Store Vip
-- ====================================================================================================
-- V15 mağaza: gerçek parayla elmas, seviye paketleri, haftalık / aylık kart, sezon bileti; VIP puanı ve seviyeleri.
-- Ödeme Google Play ile yapılır; zx-billing edge function'ı satın almayı Google'dan doğrular ve zx_store_verified'ı
-- (yalnız servis anahtarı) çağırır. İçerik posta olarak gelir (posta alınınca grants kaydı düşer, kayıt doğrulayıcısı
-- elmas artışını kabul eder). Aynı sipariş iki kez işlenmez (order_id tekil).

alter table public.accounts add column if not exists vip_points integer not null default 0;

create table if not exists public.store_products (
  id text primary key,
  kind text not null check (kind in ('gems', 'pack', 'card', 'pass')),
  title text not null,
  price_try numeric(10, 2) not null,
  gems integer not null default 0,
  gold bigint not null default 0,
  items jsonb not null default '[]',
  vip_points integer not null default 0,
  sort integer not null default 0,
  active boolean not null default true,
  meta jsonb not null default '{}'
);
alter table public.store_products enable row level security;

create table if not exists public.purchases (
  id bigserial primary key,
  account_id bigint not null references public.accounts(id),
  server text,
  product text not null references public.store_products(id),
  order_id text not null unique,
  token text,
  price_try numeric(10, 2) not null default 0,
  test boolean not null default false,
  state text not null default 'granted',
  created_at timestamptz not null default now()
);
create index if not exists purchases_account on public.purchases (account_id, created_at desc);
alter table public.purchases enable row level security;

-- seviye paketleri: seviyeye ulaşınca bir kez, süreli teklif
create table if not exists public.store_offers (
  account_id bigint not null references public.accounts(id),
  product text not null references public.store_products(id),
  starts_at timestamptz not null default now(),
  ends_at timestamptz not null,
  bought boolean not null default false,
  primary key (account_id, product)
);
alter table public.store_offers enable row level security;

-- haftalık / aylık kart
create table if not exists public.store_cards (
  account_id bigint not null references public.accounts(id),
  product text not null references public.store_products(id),
  ends_at timestamptz not null,
  last_claim date,
  primary key (account_id, product)
);
alter table public.store_cards enable row level security;

-- VIP günlük ödülü
create table if not exists public.vip_daily (
  account_id bigint primary key references public.accounts(id),
  last_claim date not null
);
alter table public.vip_daily enable row level security;

insert into public.store_products (id, kind, title, price_try, gems, gold, items, vip_points, sort, meta) values
  ('gems_60',   'gems', 'Avuç Dolusu Elmas', 29.99,   60, 0, '[]', 30, 10, '{}'),
  ('gems_220',  'gems', 'Elmas Kesesi',      99.99,  220, 0, '[]', 100, 11, '{"bonus": 10}'),
  ('gems_600',  'gems', 'Elmas Sandığı',    249.99,  600, 0, '[]', 250, 12, '{"bonus": 20}'),
  ('gems_1300', 'gems', 'Elmas Kasası',     499.99, 1300, 0, '[]', 500, 13, '{"bonus": 30}'),
  ('gems_2800', 'gems', 'Elmas Hazinesi',   999.99, 2800, 0, '[]', 1000, 14, '{"bonus": 40}'),
  ('gems_6000', 'gems', 'Ejder Hazinesi',  1999.99, 6000, 0, '[]', 2000, 15, '{"bonus": 50}'),
  ('pack_start',  'pack', 'Başlangıç Paketi', 39.99, 300, 20000,
    '[{"id": "potion_heal", "n": 3}, {"id": "potion_speed", "n": 3}, {"id": "medkit", "n": 5}, {"id": "char_card", "n": 3}]', 40, 20, '{"level": 5, "max_level": 10, "hours": 24}'),
  ('pack_growth', 'pack', 'Gelişim Paketi',   99.99, 800, 60000,
    '[{"id": "char_card", "n": 10}, {"id": "v_wheel", "n": 2}, {"id": "v_engine", "n": 1}, {"id": "v_frame_moto", "n": 1}, {"id": "potion_power", "n": 3}]', 100, 21, '{"level": 10, "max_level": 25, "hours": 72}'),
  ('pack_war',    'pack', 'Savaş Paketi',    199.99, 1800, 150000,
    '[{"id": "char_card", "n": 25}, {"id": "v_wheel", "n": 4}, {"id": "v_engine", "n": 1}, {"id": "v_frame_car", "n": 1}, {"id": "potion_power", "n": 5}]', 200, 22, '{"level": 25, "max_level": 51, "hours": 168}'),
  ('card_week',  'card', 'Haftalık Kart',  49.99, 150, 0, '[]', 50, 30, '{"days": 7, "daily_gems": 60, "daily_gold": 2000}'),
  ('card_month', 'card', 'Aylık Kart',    149.99, 450, 0, '[]', 150, 31, '{"days": 30, "daily_gems": 90, "daily_gold": 3000, "daily_items": [{"id": "char_card", "n": 1}]}'),
  ('pass_vip',     'pass', 'VIP Bilet',              99.99, 0, 0, '[]', 100, 40, '{"pass": "normal"}'),
  ('pass_premium', 'pass', 'Premium Bilet',         199.99, 0, 0, '[{"id": "pass_xp", "n": 10000}, {"id": "cos_frame_s1", "n": 1}]', 200, 41, '{"pass": "elite"}'),
  ('pass_upgrade', 'pass', 'Premium Bilete Yükselt', 99.99, 0, 0, '[{"id": "pass_xp", "n": 10000}, {"id": "cos_frame_s1", "n": 1}]', 100, 42, '{"pass": "elite", "needs": "normal"}')
on conflict (id) do update set kind = excluded.kind, title = excluded.title, price_try = excluded.price_try, gems = excluded.gems,
  gold = excluded.gold, items = excluded.items, vip_points = excluded.vip_points, sort = excluded.sort, meta = excluded.meta;

-- VIP seviyesi (0-11; 11 = V10+), eşikler TL ≈ puan
create or replace function public._zx_vip_level(p integer) returns integer language sql immutable as $$
  select (count(*) - 1)::int from unnest(array[0, 50, 150, 350, 700, 1250, 2250, 3750, 6000, 10000, 20000, 50000]) v where p >= v
$$;

create or replace function public._zx_vip_next(p integer) returns integer language sql immutable as $$
  select coalesce(min(v), 0) from unnest(array[50, 150, 350, 700, 1250, 2250, 3750, 6000, 10000, 20000, 50000]) v where v > p
$$;

-- satın alma içeriğini verir (doğrulanmış ya da yönetici testi); aynı sipariş ikinci kez işlenmez
create or replace function public._zx_store_grant(p_account bigint, p_server text, p_product text, p_order text, p_token text, p_test boolean)
returns jsonb language plpgsql security definer set search_path = public as $$
declare pr public.store_products; first boolean; g int; se public.seasons := public._zx_season(); days int; body text;
begin
  select * into pr from public.store_products where id = p_product;
  if pr.id is null then raise exception 'Ürün bulunamadı'; end if;
  if exists (select 1 from public.purchases where order_id = p_order) then
    return jsonb_build_object('ok', true, 'dup', true);
  end if;
  first := not exists (select 1 from public.purchases where account_id = p_account and product = p_product and not test);
  insert into public.purchases (account_id, server, product, order_id, token, price_try, test)
  values (p_account, p_server, p_product, p_order, p_token, case when p_test then 0 else pr.price_try end, p_test);
  if not p_test then
    update public.accounts set vip_points = vip_points + pr.vip_points where id = p_account;
  end if;
  g := pr.gems;
  if pr.kind = 'gems' and first then g := g * 2; end if;
  body := 'Satın aldığın için teşekkürler! ' || case when pr.kind = 'gems' and first then 'İlk alım: elmaslar 2 katı. ' else '' end;
  if pr.kind = 'pack' then
    update public.store_offers set bought = true where account_id = p_account and product = p_product;
  elsif pr.kind = 'card' then
    days := coalesce((pr.meta ->> 'days')::int, 7);
    insert into public.store_cards (account_id, product, ends_at, last_claim) values (p_account, p_product, now() + make_interval(days => days), null)
    on conflict (account_id, product) do update set ends_at = greatest(public.store_cards.ends_at, now()) + make_interval(days => days);
    body := body || 'Günlük ödülün her gün postana gelir (Mağaza → Kartlar → Al).';
  elsif pr.kind = 'pass' then
    if se.id is null then raise exception 'Şu an açık bir sezon yok'; end if;
    insert into public.pass_owned (account_id, server, season, elite) values (p_account, coalesce(p_server, 'n1'), se.id, (pr.meta ->> 'pass') = 'elite')
      on conflict (account_id, server, season) do update set elite = public.pass_owned.elite or excluded.elite;
    body := body || 'Bilet ' || coalesce(p_server, 'n1') || ' sunucusundaki karakterinde açıldı.';
  end if;
  if g > 0 or pr.gold > 0 or jsonb_array_length(pr.items) > 0 then
    insert into public.mail (account_id, sender, title, body, gold, gems, items, kind)
    values (p_account, 'Mağaza', pr.title, body, pr.gold, g, pr.items, 'shop');
  end if;
  perform public._zx_log(p_account, 'shop', 'Satın aldı: ' || pr.title || case when p_test then ' (test)' else ' (' || pr.price_try || ' TL)' end);
  return jsonb_build_object('ok', true, 'product', p_product, 'gems', g, 'first', first);
end $$;
revoke all on function public._zx_store_grant(bigint, text, text, text, text, boolean) from public, anon, authenticated;

-- zx-billing edge function'ı (servis anahtarı) Google doğrulamasından sonra çağırır
create or replace function public.zx_store_verified(p_id bigint, p_key text, p_server text, p_product text, p_order text, p_token text)
returns jsonb language plpgsql security definer set search_path = public as $$
declare a public.accounts := public._zx_auth(p_id, p_key);
begin
  return public._zx_store_grant(a.id, p_server, p_product, p_order, p_token, false);
end $$;
revoke all on function public.zx_store_verified(bigint, text, text, text, text, text) from public, anon, authenticated;
grant execute on function public.zx_store_verified(bigint, text, text, text, text, text) to service_role;

-- yönetici: ödeme olmadan test satın alması (VIP puanı vermez)
create or replace function public.zx_admin_test_purchase(p_id bigint, p_key text, p_target bigint, p_product text, p_server text)
returns jsonb language plpgsql security definer set search_path = public as $$
declare a public.accounts := public._zx_admin(p_id, p_key);
begin
  return public._zx_store_grant(p_target, p_server, p_product, 'test-' || gen_random_uuid(), null, true);
end $$;
grant execute on function public.zx_admin_test_purchase(bigint, text, bigint, text, text) to anon, authenticated;

-- mağaza durumu: ürünler, VIP, seviye paketi teklifi (seviyeye ulaşınca açılır), kartlar, ilk alımlar
create or replace function public.zx_store_state(p_id bigint, p_key text, p_server text, p_level integer)
returns jsonb language plpgsql security definer set search_path = public as $$
declare a public.accounts := public._zx_auth(p_id, p_key); pr record; ch public.characters; lv int;
begin
  select * into ch from public.characters where account_id = a.id and server = p_server;
  -- seviye sunucudaki kayıttan (istemcinin söylediğinden büyük olamaz)
  lv := least(greatest(coalesce(ch.level, 1), 1), greatest(p_level, 1));
  for pr in select * from public.store_products where kind = 'pack' and active loop
    if lv >= (pr.meta ->> 'level')::int and lv < (pr.meta ->> 'max_level')::int then
      insert into public.store_offers (account_id, product, ends_at)
      values (a.id, pr.id, now() + make_interval(hours => (pr.meta ->> 'hours')::int)) on conflict do nothing;
    end if;
  end loop;
  return jsonb_build_object(
    'now', (extract(epoch from now()) * 1000)::bigint,
    'vip', jsonb_build_object('points', a.vip_points, 'level', public._zx_vip_level(a.vip_points), 'next', public._zx_vip_next(a.vip_points),
      'daily', not exists (select 1 from public.vip_daily v where v.account_id = a.id and v.last_claim >= (now() at time zone 'Europe/Istanbul')::date)),
    'products', (select coalesce(jsonb_agg(jsonb_build_object('id', p.id, 'kind', p.kind, 'title', p.title, 'price', p.price_try, 'gems', p.gems,
        'gold', p.gold, 'items', p.items, 'vip', p.vip_points, 'meta', p.meta,
        'first', not exists (select 1 from public.purchases u where u.account_id = a.id and u.product = p.id and not u.test)) order by p.sort), '[]')
      from public.store_products p where p.active),
    'offers', (select coalesce(jsonb_agg(jsonb_build_object('id', o.product, 'ends', (extract(epoch from o.ends_at) * 1000)::bigint)), '[]')
      from public.store_offers o where o.account_id = a.id and not o.bought and o.ends_at > now()),
    'cards', (select coalesce(jsonb_agg(jsonb_build_object('id', c.product, 'ends', (extract(epoch from c.ends_at) * 1000)::bigint,
        'claimable', c.ends_at > now() and (c.last_claim is null or c.last_claim < (now() at time zone 'Europe/Istanbul')::date))), '[]')
      from public.store_cards c where c.account_id = a.id and c.ends_at > now() - interval '1 day'),
    'pass', (select jsonb_build_object('normal', o.account_id is not null, 'elite', coalesce(o.elite, false))
      from (select 1) x left join public.pass_owned o on o.account_id = a.id and o.server = p_server and o.season = (public._zx_season()).id));
end $$;
grant execute on function public.zx_store_state(bigint, text, text, integer) to anon, authenticated;

-- kart günlük ödülü: alınmayan günler en çok 3 gün birikir; posta olarak gelir
create or replace function public.zx_card_claim(p_id bigint, p_key text)
returns jsonb language plpgsql security definer set search_path = public as $$
declare a public.accounts := public._zx_auth(p_id, p_key); c record; today date := (now() at time zone 'Europe/Istanbul')::date; n int; total int := 0;
        items jsonb;
begin
  for c in select s.*, p.meta, p.title from public.store_cards s join public.store_products p on p.id = s.product
           where s.account_id = a.id and s.ends_at > now() and (s.last_claim is null or s.last_claim < today) loop
    n := least(3, case when c.last_claim is null then 1 else today - c.last_claim end);
    select coalesce(jsonb_agg(jsonb_build_object('id', e ->> 'id', 'n', (e ->> 'n')::int * n)), '[]') into items
      from jsonb_array_elements(coalesce(c.meta -> 'daily_items', '[]')) e;
    insert into public.mail (account_id, sender, title, body, gold, gems, items, kind)
    values (a.id, 'Mağaza', c.title || ' — Günlük Ödül', n || ' günlük ödül', (c.meta ->> 'daily_gold')::int * n,
      (c.meta ->> 'daily_gems')::int * n, items, 'shop');
    update public.store_cards set last_claim = today where account_id = a.id and product = c.product;
    total := total + n;
  end loop;
  if total = 0 then raise exception 'Bugünkü kart ödülün alındı'; end if;
  return jsonb_build_object('ok', true, 'days', total);
end $$;
grant execute on function public.zx_card_claim(bigint, text) to anon, authenticated;

-- VIP günlük elması: V4 20, V8 40, V10 80, V10+ 150
create or replace function public.zx_vip_daily(p_id bigint, p_key text)
returns jsonb language plpgsql security definer set search_path = public as $$
declare a public.accounts := public._zx_auth(p_id, p_key); lv int := public._zx_vip_level(a.vip_points); g int;
        today date := (now() at time zone 'Europe/Istanbul')::date;
begin
  g := case when lv >= 11 then 150 when lv >= 10 then 80 when lv >= 8 then 40 when lv >= 4 then 20 else 0 end;
  if g = 0 then raise exception 'VIP günlük ödülü V4''te açılır'; end if;
  if exists (select 1 from public.vip_daily where account_id = a.id and last_claim >= today) then raise exception 'Bugünkü VIP ödülün alındı'; end if;
  insert into public.vip_daily (account_id, last_claim) values (a.id, today) on conflict (account_id) do update set last_claim = today;
  insert into public.mail (account_id, sender, title, body, gems, kind) values (a.id, 'VIP', 'VIP Günlük Ödül', 'V' || least(lv, 10) || case when lv >= 11 then '+' else '' end || ' günlük elmasın', g, 'shop');
  return jsonb_build_object('ok', true, 'gems', g);
end $$;
grant execute on function public.zx_vip_daily(bigint, text) to anon, authenticated;

-- ====================================================================================================
-- 2026-11-15 · Characters Pass
-- ====================================================================================================
-- V15 karakter kartları ve yeni sezon bileti.
--  - zx_char_pull: kart açma zarını sunucu atar (hile yapılamaz). Altın son kayıttan kontrol edilir, düşüşü ve en üst
--    seviyedeki karakterin kartlarının elmas karşılığı grants'a yazılır (kayıt doğrulayıcısı bunları bilir).
--  - Sezon bileti kademeleri zorlaşır: 1-10 → 1.000, 11-20 → 2.000, 21-30 → 5.000 XP (Rust data::pass_xp_for ile aynı).
--  - Bilet içerikleri bilet açılınca oyunda verilir (Premium: +10.000 kademe XP'si, S1 çerçevesi); postayla değil.

create table if not exists public.char_pulls (
  id bigserial primary key,
  account_id bigint not null references public.accounts(id),
  server text not null,
  count integer not null,
  cost integer not null,
  results jsonb not null,
  gems integer not null default 0,
  created_at timestamptz not null default now()
);
create index if not exists char_pulls_account on public.char_pulls (account_id, created_at desc);
alter table public.char_pulls enable row level security;

create or replace function public.zx_char_pull(p_id bigint, p_key text, p_sid uuid, p_count integer)
returns jsonb language plpgsql security definer set search_path = public as $$
declare a public.accounts := public._zx_auth(p_id, p_key); s public.sessions; d jsonb; cost int; cards int[]; r int; i int; k int;
        res int[] := '{}'; gems int := 0; rare boolean := false;
        max_cards constant int := 226; dupe constant int[] := array[1, 3, 8, 20];
begin
  perform public._zx_maint_check(a);
  s := public._zx_session(a, p_sid);
  if p_count not in (1, 10) then raise exception 'Geçersiz adet'; end if;
  cost := case when p_count = 10 then 20000 else 2500 end;
  select data::jsonb into d from public.characters where account_id = a.id and server = s.server;
  if coalesce((d ->> 'gold')::bigint, 0) < cost then raise exception 'Yetersiz altın (% gerekli)', cost; end if;
  cards := array[coalesce((d #>> '{char_cards,0}')::int, 1), coalesce((d #>> '{char_cards,1}')::int, 0),
                 coalesce((d #>> '{char_cards,2}')::int, 0), coalesce((d #>> '{char_cards,3}')::int, 0)];
  for k in 1..p_count loop
    r := floor(random() * 100)::int;
    i := case when r < 55 then 0 when r < 83 then 1 when r < 96 then 2 else 3 end;
    -- 10'luda en az bir Nadir ya da üstü
    if p_count = 10 and k = 10 and not rare and i = 0 then i := 1; end if;
    if i > 0 then rare := true; end if;
    if cards[i + 1] >= max_cards then gems := gems + dupe[i + 1]; else cards[i + 1] := cards[i + 1] + 1; end if;
    res := res || i;
  end loop;
  insert into public.char_pulls (account_id, server, count, cost, results, gems) values (a.id, s.server, p_count, cost, to_jsonb(res), gems);
  insert into public.grants (account_id, gems, gold, note) values (a.id, gems, -cost, 'karakter kartı ×' || p_count);
  return jsonb_build_object('results', to_jsonb(res), 'gems', gems, 'cost', cost);
end $$;
grant execute on function public.zx_char_pull(bigint, text, uuid, integer) to anon, authenticated;

-- yeni bilet ödülleri (Rust data::PASS_REWARDS ile aynı): ücretsiz 150, premium 900 elmas
create or replace function public._zx_pass_gems(p_tier integer, p_premium boolean)
returns integer language sql immutable set search_path = public as $$
  select case when p_premium then
    case p_tier when 3 then 40 when 7 then 60 when 11 then 80 when 14 then 90 when 17 then 100
                when 21 then 120 when 24 then 130 when 27 then 140 when 29 then 140 else 0 end
  else
    case p_tier when 5 then 15 when 10 then 25 when 15 then 30 when 20 then 35 when 25 then 45 else 0 end
  end
$$;

create or replace function public._zx_pass_xp_for(p_tier integer)
returns integer language sql immutable as $$
  select least(p_tier, 10) * 1000 + greatest(least(p_tier, 20) - 10, 0) * 2000 + greatest(least(p_tier, 30) - 20, 0) * 5000
$$;

create or replace function public.zx_pass_claim(p_id bigint, p_key text, p_sid uuid, p_tier integer, p_premium boolean)
returns jsonb language plpgsql security definer set search_path = public as $$
declare a public.accounts := public._zx_auth(p_id, p_key); s public.sessions; se public.seasons := public._zx_season();
        d jsonb; g int := public._zx_pass_gems(p_tier, p_premium);
begin
  perform public._zx_maint_check(a);
  s := public._zx_session(a, p_sid);
  if se.id is null then raise exception 'Şu an açık bir sezon yok'; end if;
  if g <= 0 then raise exception 'Bu kademede elmas yok'; end if;
  select data::jsonb into d from public.characters where account_id = a.id and server = s.server;
  if coalesce((d #>> '{pass,xp}')::int, 0) < public._zx_pass_xp_for(p_tier) then raise exception 'Bu kademeye henüz ulaşmadın'; end if;
  if p_premium and not exists (select 1 from public.pass_owned where account_id = a.id and server = s.server and season = se.id) then
    raise exception 'Bu ödül için Sezon Bileti gerekli';
  end if;
  begin
    insert into public.pass_claims (account_id, server, season, tier, premium, gems) values (a.id, s.server, se.id, p_tier, p_premium, g);
  exception when unique_violation then raise exception 'Zaten alındı';
  end;
  insert into public.grants (account_id, gems, note) values (a.id, g, 'sezon bileti kademe ' || p_tier);
  return jsonb_build_object('ok', true, 'gems', g);
end $$;

-- elmasla bilet artık yok (Google Play ile alınır)
create or replace function public.zx_pass_buy(p_id bigint, p_key text, p_sid uuid, p_elite boolean)
returns jsonb language plpgsql security definer set search_path = public as $$
begin
  raise exception 'Sezon Bileti artık Mağaza''dan alınır';
end $$;

update public.store_products set items = '[]' where id in ('pass_premium', 'pass_upgrade');

-- ====================================================================================================
-- 2026-11-16 · Board Me
-- ====================================================================================================
-- V15: sıralamada oyuncunun kendi yeri (ilk 10'da olmasa da "Mevcut Sıralaman #x")
create or replace function public.zx_board_me(p_id bigint, p_key text, p_kind text)
returns jsonb language plpgsql security definer set search_path = public as $$
declare a public.accounts := public._zx_auth(p_id, p_key); mv bigint; mt timestamptz; rk bigint;
begin
  if not (p_kind = any(public._zx_board_kinds())) then return jsonb_build_object('rank', 0, 'v', 0); end if;
  select s.v, s.t into mv, mt from public._zx_cat(p_kind) s where s.account_id = a.id;
  if mv is null or mv <= 0 then return jsonb_build_object('rank', 0, 'v', 0); end if;
  select count(*) + 1 into rk from public._zx_cat(p_kind) s where s.v > mv or (s.v = mv and s.t < mt);
  return jsonb_build_object('rank', rk, 'v', mv);
end $$;
grant execute on function public.zx_board_me(bigint, text, text) to anon, authenticated;

-- ====================================================================================================
-- 2026-11-17 · Clan Send Limit
-- ====================================================================================================
-- V15 (R3): klan deposundan tek gönderimde bir eşyadan en çok 50 adet (altın sınırsız; depodaki kadar)
create or replace function public.zx_clan_send(p_id bigint, p_key text, p_member bigint, p_item text, p_n integer, p_note text)
returns text language plpgsql security definer set search_path to 'public' as $function$
declare a public.accounts := public._zx_clan_me(p_id, p_key, 2); m public.accounts; c public.clans;
begin
  select * into c from public.clans where id = a.clan_id;
  if a.clan_rank < 3 and not c.officer_send then raise exception 'Lider depodan gönderme izni vermedi'; end if;
  select * into m from public.accounts where id = p_member and clan_id = a.clan_id;
  if m.id is null then raise exception 'Üye bulunamadı'; end if;
  if p_n <= 0 then raise exception 'Geçersiz miktar'; end if;
  if p_item <> 'coin' and p_n > 50 then raise exception 'Bir eşyadan tek seferde en çok 50 adet gönderilir'; end if;
  if p_item = 'coin' then
    update public.clans set gold = gold - p_n where id = c.id and gold >= p_n;
    if not found then raise exception 'Depoda yeterli altın yok'; end if;
    insert into public.mail (account_id, sender, title, body, gold, kind)
    values (m.id, c.name, 'Klan Deposundan', left(coalesce(nullif(trim(p_note), ''), a.name || ' gönderdi'), 200), p_n, 'clan');
  else
    update public.clan_depot set n = n - p_n where clan_id = c.id and item = p_item and n >= p_n;
    if not found then raise exception 'Depoda yeterli eşya yok'; end if;
    insert into public.mail (account_id, sender, title, body, items, kind)
    values (m.id, c.name, 'Klan Deposundan', left(coalesce(nullif(trim(p_note), ''), a.name || ' gönderdi'), 200),
            jsonb_build_array(jsonb_build_object('id', p_item, 'n', p_n)), 'clan');
  end if;
  insert into public.clan_log (clan_id, text) values (c.id, a.name || ', ' || m.name || ' adlı üyeye depodan ' || p_n || '× ' || p_item || ' gönderdi');
  return 'Gönderildi';
end $function$;

-- ====================================================================================================
-- 2026-11-18 · Support Reports
-- ====================================================================================================
-- V15 destek ve bildirim (R41b, R41c).
--  - Bildirim: neden + 200 karakterlik açıklama. Yönetici her bildirimde iki profil kartını (seviye, klan, cihaz, geçmiş
--    bildirimler, son sohbet satırları) yan yana görür; ele alınan bildirim kapanır.
--  - Destek: konu + açıklama + en çok 10 fotoğraf (her biri en çok 10 MB). Aynı cihazdan ve aynı hesaptan 15 dakikada
--    bir talep. Fotoğraflar gizli "support" kovasında; yüklemeyi ve imzalı bağlantıyı zx-support edge function'ı yapar
--    (servis anahtarıyla, yalnız bu fonksiyonların onayladığı yollar için). Yanıt oyuncuya posta olarak gider.

alter table public.reports add column if not exists note text not null default '';
alter table public.reports add column if not exists handled boolean not null default false;
alter table public.reports add column if not exists handled_at timestamptz;
alter table public.reports add column if not exists action text;

create or replace function public.zx_report(p_id bigint, p_key text, p_target bigint, p_reason text, p_note text)
returns jsonb language plpgsql security definer set search_path = public as $$
declare a public.accounts := public._zx_auth(p_id, p_key); t public.accounts; r text := left(coalesce(trim(p_reason), ''), 120);
        n text := left(coalesce(trim(p_note), ''), 200);
begin
  if r = '' then raise exception 'Bir neden seç'; end if;
  select * into t from public.accounts where id = p_target and deleted_at is null;
  if t.id is null then raise exception 'Oyuncu bulunamadı'; end if;
  if t.id = a.id then raise exception 'Kendini şikâyet edemezsin'; end if;
  if (select count(*) from public.reports where reporter = a.id and created_at > now() - interval '1 day') >= 10 then
    raise exception 'Bugün çok fazla şikâyet gönderdin';
  end if;
  if exists (select 1 from public.reports where reporter = a.id and target = t.id and created_at > now() - interval '1 hour') then
    raise exception 'Bu oyuncuyu az önce şikâyet ettin';
  end if;
  insert into public.reports (reporter, target, reason, note) values (a.id, t.id, r, n);
  perform public._zx_flag(t.id, 'report', a.name || ' şikâyet etti: ' || r || case when n <> '' then ' — ' || n else '' end);
  return jsonb_build_object('ok', true);
end $$;
grant execute on function public.zx_report(bigint, text, bigint, text, text) to anon, authenticated;

-- yönetici: bir hesabın kısa kartı (bildirim ekranında iki profil yan yana)
create or replace function public._zx_card(p_acc bigint)
returns jsonb language sql stable security definer set search_path = public as $$
  select jsonb_build_object('id', a.id, 'name', a.name, 'avatar', a.avatar, 'frame', a.frame, 'photo', a.photo,
    'level', (select coalesce(max(c.level), 1) from public.characters c where c.account_id = a.id),
    'clan', (select name from public.clans where id = a.clan_id),
    'banned', a.banned_until is not null and a.banned_until > now(), 'created', (extract(epoch from a.created_at) * 1000)::bigint,
    'last_seen', (extract(epoch from a.last_seen) * 1000)::bigint,
    'device', (select s.device from public.sessions s where s.account_id = a.id order by s.started_at desc limit 1),
    'reported', (select count(*) from public.reports r where r.target = a.id),
    'reports_made', (select count(*) from public.reports r where r.reporter = a.id),
    'chat', (select coalesce(jsonb_agg(x.text order by x.created_at desc), '[]') from
              (select text, created_at from public.chat where account_id = a.id order by created_at desc limit 5) x))
  from public.accounts a where a.id = p_acc
$$;
revoke all on function public._zx_card(bigint) from public, anon, authenticated;

create or replace function public.zx_admin_reports(p_id bigint, p_key text, p_open boolean)
returns jsonb language plpgsql security definer set search_path = public as $$
declare a public.accounts := public._zx_admin(p_id, p_key);
begin
  return coalesce((select jsonb_agg(jsonb_build_object('id', r.id, 'reason', r.reason, 'note', r.note, 'handled', r.handled, 'action', r.action,
      'at', (extract(epoch from r.created_at) * 1000)::bigint, 'reporter', public._zx_card(r.reporter), 'target', public._zx_card(r.target))
      order by r.created_at desc)
    from (select * from public.reports where handled = not p_open order by created_at desc limit 60) r), '[]');
end $$;
grant execute on function public.zx_admin_reports(bigint, text, boolean) to anon, authenticated;

create or replace function public.zx_admin_report_done(p_id bigint, p_key text, p_report bigint, p_action text)
returns text language plpgsql security definer set search_path = public as $$
declare a public.accounts := public._zx_admin(p_id, p_key);
begin
  update public.reports set handled = true, handled_at = now(), action = left(coalesce(p_action, ''), 40) where id = p_report;
  if not found then raise exception 'Bildirim bulunamadı'; end if;
  return 'Bildirim kapatıldı';
end $$;
grant execute on function public.zx_admin_report_done(bigint, text, bigint, text) to anon, authenticated;

-- ------------------------------------------------------------------ destek
create table if not exists public.support_tickets (
  id bigserial primary key,
  account_id bigint not null references public.accounts(id),
  device text not null,
  topic text not null,
  body text not null,
  photos integer not null default 0,
  paths text[] not null default '{}',
  status text not null default 'open',
  reply text,
  created_at timestamptz not null default now(),
  replied_at timestamptz
);
create index if not exists support_tickets_device on public.support_tickets (device, created_at desc);
create index if not exists support_tickets_status on public.support_tickets (status, created_at desc);
alter table public.support_tickets enable row level security;

insert into storage.buckets (id, name, public, file_size_limit, allowed_mime_types)
values ('support', 'support', false, 10485760, array['image/jpeg', 'image/png', 'image/webp'])
on conflict (id) do update set public = false, file_size_limit = 10485760, allowed_mime_types = excluded.allowed_mime_types;

create or replace function public.zx_support_open(p_id bigint, p_key text, p_device text, p_topic text, p_body text, p_photos integer)
returns jsonb language plpgsql security definer set search_path = public as $$
declare a public.accounts := public._zx_auth(p_id, p_key); d text := left(coalesce(trim(p_device), ''), 80);
        b text := left(coalesce(trim(p_body), ''), 2000); t bigint;
begin
  if d = '' then raise exception 'Cihaz bilgisi yok'; end if;
  if length(b) < 10 then raise exception 'Sorunu biraz daha ayrıntılı yaz (en az 10 harf)'; end if;
  if p_topic not in ('Hata', 'Ödeme', 'Hesap', 'Öneri', 'Diğer') then raise exception 'Bir konu seç'; end if;
  if p_photos < 0 or p_photos > 10 then raise exception 'En çok 10 fotoğraf eklenebilir'; end if;
  if exists (select 1 from public.support_tickets where (device = d or account_id = a.id) and created_at > now() - interval '15 minutes') then
    raise exception 'Yeni bir destek talebi için 15 dakika bekle';
  end if;
  insert into public.support_tickets (account_id, device, topic, body, photos) values (a.id, d, p_topic, b, p_photos) returning id into t;
  return jsonb_build_object('ticket', t);
end $$;
grant execute on function public.zx_support_open(bigint, text, text, text, text, integer) to anon, authenticated;

-- edge function: fotoğraf yüklemeden önce yolu onaylar (talep sahibi, sıra numarası talepteki sayının altında, yeni)
create or replace function public.zx_support_photo_path(p_id bigint, p_key text, p_ticket bigint, p_idx integer, p_ext text)
returns text language plpgsql security definer set search_path = public as $$
declare a public.accounts := public._zx_auth(p_id, p_key); t public.support_tickets; path text;
begin
  select * into t from public.support_tickets where id = p_ticket and account_id = a.id;
  if t.id is null then raise exception 'Talep bulunamadı'; end if;
  if t.created_at < now() - interval '30 minutes' then raise exception 'Talebin fotoğraf süresi doldu'; end if;
  if p_idx < 0 or p_idx >= t.photos then raise exception 'Fotoğraf sırası geçersiz'; end if;
  if p_ext not in ('jpg', 'png', 'webp') then raise exception 'Desteklenmeyen biçim'; end if;
  path := t.id || '/' || p_idx || '.' || p_ext;
  if path = any(t.paths) then raise exception 'Bu fotoğraf zaten yüklendi'; end if;
  update public.support_tickets set paths = array_append(paths, path) where id = t.id;
  return path;
end $$;
revoke all on function public.zx_support_photo_path(bigint, text, bigint, integer, text) from public, anon, authenticated;
grant execute on function public.zx_support_photo_path(bigint, text, bigint, integer, text) to service_role;

create or replace function public.zx_admin_support(p_id bigint, p_key text, p_open boolean)
returns jsonb language plpgsql security definer set search_path = public as $$
declare a public.accounts := public._zx_admin(p_id, p_key);
begin
  return coalesce((select jsonb_agg(jsonb_build_object('id', t.id, 'topic', t.topic, 'body', t.body, 'paths', to_jsonb(t.paths), 'status', t.status,
      'reply', t.reply, 'device', t.device, 'at', (extract(epoch from t.created_at) * 1000)::bigint, 'from', public._zx_card(t.account_id))
      order by t.created_at desc)
    from (select * from public.support_tickets where (status = 'open') = p_open order by created_at desc limit 60) t), '[]');
end $$;
grant execute on function public.zx_admin_support(bigint, text, boolean) to anon, authenticated;

-- edge function: yönetici imzalı bağlantı istemeden önce (yönetici mi, yollar bu talebin mi)
create or replace function public.zx_admin_support_paths(p_id bigint, p_key text, p_ticket bigint)
returns text[] language plpgsql security definer set search_path = public as $$
declare a public.accounts := public._zx_admin(p_id, p_key);
begin
  return coalesce((select paths from public.support_tickets where id = p_ticket), '{}');
end $$;
revoke all on function public.zx_admin_support_paths(bigint, text, bigint) from public, anon, authenticated;
grant execute on function public.zx_admin_support_paths(bigint, text, bigint) to service_role;

create or replace function public.zx_admin_support_reply(p_id bigint, p_key text, p_ticket bigint, p_reply text)
returns text language plpgsql security definer set search_path = public as $$
declare a public.accounts := public._zx_admin(p_id, p_key); t public.support_tickets; r text := left(coalesce(trim(p_reply), ''), 2000);
begin
  if r = '' then raise exception 'Yanıt boş'; end if;
  update public.support_tickets set status = 'closed', reply = r, replied_at = now() where id = p_ticket returning * into t;
  if t.id is null then raise exception 'Talep bulunamadı'; end if;
  insert into public.mail (account_id, sender, title, body, kind) values (t.account_id, 'Destek', 'Destek Talebin #' || t.id || ' (' || t.topic || ')', r, 'system');
  return 'Yanıt postayla gönderildi';
end $$;
grant execute on function public.zx_admin_support_reply(bigint, text, bigint, text) to anon, authenticated;

-- ====================================================================================================
-- 2026-11-19 · Admin Economy
-- ====================================================================================================
-- V15 (R45) yönetici paneli Ekonomi sekmesi: mağaza satışları, sunucunun verdiği altın/elmas, en zengin 20 karakter,
-- son satın almalar. Yalnız okuma.
create or replace function public.zx_admin_economy(p_id bigint, p_key text)
returns jsonb language plpgsql security definer set search_path = public as $$
declare a public.accounts := public._zx_admin(p_id, p_key);
begin
  return jsonb_build_object(
    'sales_24h', (select jsonb_build_object('n', count(*), 'try', coalesce(sum(price_try), 0)) from public.purchases where not test and created_at > now() - interval '1 day'),
    'sales_7d', (select jsonb_build_object('n', count(*), 'try', coalesce(sum(price_try), 0)) from public.purchases where not test and created_at > now() - interval '7 days'),
    'sales_all', (select jsonb_build_object('n', count(*), 'try', coalesce(sum(price_try), 0)) from public.purchases where not test),
    'grants_24h', (select jsonb_build_object('gems', coalesce(sum(gems), 0), 'gold', coalesce(sum(gold), 0)) from public.grants where created_at > now() - interval '1 day'),
    'products', (select coalesce(jsonb_agg(x order by x.n desc), '[]') from
      (select product as id, count(*) as n, sum(price_try) as try from public.purchases where not test group by product) x),
    'recent', (select coalesce(jsonb_agg(jsonb_build_object('name', ac.name, 'id', ac.id, 'product', p.product, 'try', p.price_try, 'test', p.test,
        'at', (extract(epoch from p.created_at) * 1000)::bigint) order by p.created_at desc), '[]')
      from (select * from public.purchases order by created_at desc limit 20) p join public.accounts ac on ac.id = p.account_id),
    'richest', (select coalesce(jsonb_agg(jsonb_build_object('name', ac.name, 'id', ac.id, 'server', c.server, 'level', c.level,
        'gold', c.g, 'gems', c.e) order by c.g desc), '[]')
      from (select account_id, server, level, coalesce((data::jsonb ->> 'gold')::bigint, 0) g, coalesce((data::jsonb ->> 'gems')::bigint, 0) e
            from public.characters where data ~ '^\s*\{' order by 4 desc limit 20) c join public.accounts ac on ac.id = c.account_id)
  );
end $$;
grant execute on function public.zx_admin_economy(bigint, text) to anon, authenticated;

-- ====================================================================================================
-- 2026-11-20 · Trade Expect
-- ====================================================================================================
-- V17 takas güvenliği: "Hazırım" diyen taraf, o an gördüğü karşı teklifi (p_expect) bildirir. İkinci taraf hazır olurken
-- kendi teklifi birincinin gördüğünden farklıysa takas bitmez (son anda teklifi değiştirme dolandırıcılığı engellenir);
-- ilk taraf iptal edip emanetini geri alır. Eşya kayıtlarındaki "dur" (dayanıklılık) olduğu gibi taşınır.
alter table public.trades add column if not exists a_expect jsonb;
alter table public.trades add column if not exists b_expect jsonb;

drop function if exists public.zx_trade_ready(bigint, text, uuid, bigint, jsonb, bigint, text, int, text, int, bigint);
create or replace function public.zx_trade_ready(p_id bigint, p_key text, p_sid uuid, p_trade bigint, p_items jsonb,
  p_seq bigint, p_sig text, p_level int, p_data text, p_kills int, p_xp bigint, p_expect jsonb default null) returns jsonb
language plpgsql security definer set search_path = public, extensions as $$
declare a public.accounts := public._zx_auth(p_id, p_key); s public.sessions; t public.trades; old public.characters;
        od jsonb; nd jsonb; it jsonb; idx int; n bigint; side text; have bigint; now_have bigint; seen jsonb;
begin
  s := public._zx_session(a, p_sid);
  select * into t from public.trades where id = p_trade for update;
  if t.id is null or t.state <> 'open' then raise exception 'Takas kapandı'; end if;
  if t.a = a.id then side := 'a'; elsif t.b = a.id then side := 'b'; else raise exception 'Bu takas senin değil'; end if;
  if (side = 'a' and t.a_ready) or (side = 'b' and t.b_ready) then raise exception 'Teklifin zaten kilitli'; end if;
  if jsonb_typeof(coalesce(p_items, '[]')) <> 'array' or jsonb_array_length(coalesce(p_items, '[]')) > 12 then raise exception 'Geçersiz teklif'; end if;
  -- karşı taraf önce hazır olduysa: onun gördüğü teklif benim teklifim olmalı; ben de onun kilitli teklifini görmüş olmalıyım
  seen := case when side = 'a' then t.b_expect else t.a_expect end;
  if (side = 'a' and t.b_ready) or (side = 'b' and t.a_ready) then
    if seen is not null and seen <> coalesce(p_items, '[]') then
      raise exception 'Teklifin karşı tarafın onayladığından farklı: takası iptal edip yeniden başlatın';
    end if;
    if p_expect is not null and p_expect <> (case when side = 'a' then t.b_items else t.a_items end) then
      raise exception 'Karşı tarafın teklifi değişti: takası iptal edip yeniden başlatın';
    end if;
  end if;
  select * into old from public.characters where account_id = a.id and server = s.server;
  if old.account_id is null then raise exception 'Önce oyunu kaydet'; end if;
  od := old.data::jsonb;
  begin nd := p_data::jsonb; exception when others then raise exception 'Bozuk kayıt'; end;
  for it in select * from jsonb_array_elements(coalesce(p_items, '[]')) loop
    idx := (it ->> 'item')::int; n := (it ->> 'n')::bigint;
    if idx is null or n is null or n <= 0 or n > 9999999 then raise exception 'Geçersiz eşya'; end if;
    -- -1 = altın
    if idx = -1 then
      have := coalesce((od ->> 'gold')::bigint, 0); now_have := coalesce((nd ->> 'gold')::bigint, 0);
    else
      have := public._zx_item_total(od, idx); now_have := public._zx_item_total(nd, idx);
    end if;
    if have < n then
      perform public._zx_flag(a.id, 'trade', 'Olmayan eşya teklif edildi: #' || idx || ' x' || n);
      raise exception 'Teklif ettiğin eşya çantanda yok';
    end if;
    if now_have <> have - n then raise exception 'Eşya emanete alınamadı, tekrar dene'; end if;
  end loop;
  perform public.zx_save3(p_id, p_key, p_sid, p_seq, p_sig, p_level, p_data, p_kills, p_xp);
  if side = 'a' then update public.trades set a_items = coalesce(p_items, '[]'), a_ready = true, a_expect = p_expect, updated_at = now() where id = t.id returning * into t;
  else update public.trades set b_items = coalesce(p_items, '[]'), b_ready = true, b_expect = p_expect, updated_at = now() where id = t.id returning * into t; end if;
  if t.a_ready and t.b_ready then
    update public.trades set state = 'done', updated_at = now() where id = t.id returning * into t;
    perform public._zx_log(t.a, 'trade', 'Takas #' || t.id || ' tamamlandı: verdi ' || t.a_items::text || ', aldı ' || t.b_items::text);
    perform public._zx_log(t.b, 'trade', 'Takas #' || t.id || ' tamamlandı: verdi ' || t.b_items::text || ', aldı ' || t.a_items::text);
  end if;
  return jsonb_build_object('state', t.state, 'a_ready', t.a_ready, 'b_ready', t.b_ready);
end $$;
grant execute on function public.zx_trade_ready(bigint, text, uuid, bigint, jsonb, bigint, text, int, text, int, bigint, jsonb) to anon, authenticated;

-- ====================================================================================================
-- 2026-11-21 · V18 Admin
-- ====================================================================================================
-- V18: (1) yönetici kanat takma eylemi (VIP kalktı; kanatları yalnız yönetici takar), (2) çok dilli bakım mesajı (200 → 2000 karakter)

create or replace function public.zx_admin_action(p_id bigint, p_key text, p_target bigint, p_action jsonb) returns text
language plpgsql security definer set search_path = public as $$
declare a public.accounts := public._zx_admin(p_id, p_key); t public.accounts; k text := p_action ->> 't'; ch record; d jsonb;
        slots jsonb; e jsonb; item int := (p_action ->> 'item')::int; lft int; c int;
begin
  select * into t from public.accounts where id = p_target;
  if t.id is null then raise exception 'Oyuncu bulunamadı'; end if;
  if k not in ('remove_item', 'clear_bag', 'set_gold', 'set_gems', 'kick', 'msg', 'clear_photo', 'set_wings') then raise exception 'Geçersiz işlem'; end if;
  insert into public.admin_actions (account_id, action, by_name) values (t.id, p_action, a.name);
  if k = 'clear_photo' then
    update public.accounts set photo = '' where id = t.id;
    perform public._zx_log(t.id, 'admin', a.name || ' profil fotoğrafını kaldırdı');
    return 'Profil fotoğrafı kaldırıldı';
  end if;
  -- kanat: oyuncunun istemcisi kuyruktan uygular (set_wings); kayıt dosyasına dokunulmaz
  if k = 'set_wings' then
    perform public._zx_log(t.id, 'admin', a.name || ' kanat işlemi: ' || p_action::text);
    return 'Kanat işlemi oyuncuya iletildi';
  end if;
  for ch in select * from public.characters where account_id = t.id loop
    begin
      d := ch.data::jsonb;
      if k = 'set_gold' then
        d := jsonb_set(d, '{gold}', to_jsonb(greatest((p_action ->> 'v')::bigint, 0)));
      elsif k = 'set_gems' then
        d := jsonb_set(d, '{gems}', to_jsonb(greatest((p_action ->> 'v')::bigint, 0)));
      elsif k = 'clear_bag' then
        slots := (select jsonb_agg('null'::jsonb) from jsonb_array_elements(d #> '{inv,slots}'));
        d := jsonb_set(d, '{inv,slots}', coalesce(slots, '[]'::jsonb));
      elsif k = 'remove_item' then
        lft := coalesce((p_action ->> 'n')::int, 2147483647);
        slots := '[]'::jsonb;
        for e in select x from jsonb_array_elements(d #> '{inv,slots}') x loop
          if lft > 0 and jsonb_typeof(e) = 'object' and (e ->> 'item')::int = item then
            c := (e ->> 'count')::int;
            if c <= lft then lft := lft - c; slots := slots || jsonb_build_array(null::jsonb);
            else slots := slots || jsonb_build_array(jsonb_set(e, '{count}', to_jsonb(c - lft))); lft := 0; end if;
          else
            slots := slots || jsonb_build_array(e);
          end if;
        end loop;
        d := jsonb_set(d, '{inv,slots}', slots);
      end if;
      if k in ('set_gold', 'set_gems', 'clear_bag', 'remove_item') then
        update public.characters set data = d::text where account_id = ch.account_id and server = ch.server;
      end if;
    exception when others then null;
    end;
  end loop;
  perform public._zx_log(t.id, 'admin', a.name || ' yönetici işlemi: ' || p_action::text);
  return case k when 'remove_item' then 'Eşya silindi' when 'clear_bag' then 'Çanta boşaltıldı' when 'set_gold' then 'Altın ayarlandı'
                when 'set_gems' then 'Elmas ayarlandı' when 'kick' then 'Oyuncu oyundan atılacak' else 'Mesaj gönderildi' end;
end $$;

create or replace function public.zx_admin_maintenance(p_id bigint, p_key text, p_on boolean, p_msg text) returns jsonb
language plpgsql security definer set search_path = public as $$
declare a public.accounts := public._zx_admin(p_id, p_key); v jsonb;
begin
  -- mesaj çok dilli JSON olabilir ({"tr": "...", "en": "..."}); uzun sınır
  v := jsonb_build_object('on', p_on, 'msg', left(coalesce(p_msg, ''), 2000), 'by', a.name, 'at', now());
  update public.app_config set value = v, updated_at = now() where key = 'maintenance';
  return v;
end $$;

-- ====================================================================================================
-- 2026-11-22 · Legal Compliance
-- ====================================================================================================
-- Hukuki uyum (KVKK, 5651, 6502/Mesafeli Sözleşmeler Yönetmeliği, 6563):
--  1. Onay kayıtları (Kullanım Şartları kabulü, ticari elektronik ileti onayı) tarih, sürüm ve IP ile; ispat yükü bizde.
--  2. Trafik bilgisi (5651 / Yer Sağlayıcılar Yönetmeliği): oturum açma, sohbet, özel mesaj, profil fotoğrafı ve kayıt
--     anında IP + zaman. 1 yıl saklanır, sonra silinir. Hesap anonimleşse de süre dolana dek kalır (hukuki yükümlülük).
--  3. Satın alma sonrası kalıcı bilgilendirme postası (sipariş no, ürün, tutar, tarih, cayma hakkı istisnası) ve
--     oyuncunun satın alma geçmişi (zx_my_purchases).
--  4. KVKK m.11: oyuncu sunucudaki verilerinin özetini görür (zx_my_data); silme talebini iptal edebilir.
--  5. Saklama süreleri (zx_retention_purge, günlük): sohbet/DM 180 gün, posta 1 yıl, trafik 1 yıl, kayıtlar 2 yıl;
--     silme talebinden 30 gün sonra hesap anonimleştirilir (satın alma kayıtları vergi/ticaret mevzuatı için anonim kalır).
--  6. Destek konularına "KVKK" (veri sahibi başvurusu) ve "İtiraz" (yaptırım itirazı) eklenir.

alter table public.accounts add column if not exists terms_version integer not null default 0;
alter table public.accounts add column if not exists terms_at timestamptz;
alter table public.accounts add column if not exists anonymized_at timestamptz;

-- ------------------------------------------------------------------ istemci IP'si (PostgREST istek başlıkları)
create or replace function public._zx_client_ip() returns text language plpgsql stable set search_path = public as $$
declare h json;
begin
  h := nullif(current_setting('request.headers', true), '')::json;
  if h is null then return null; end if;
  return left(nullif(trim(coalesce(nullif(h ->> 'cf-connecting-ip', ''), nullif(split_part(coalesce(h ->> 'x-forwarded-for', ''), ',', 1), ''),
    h ->> 'x-real-ip')), ''), 64);
exception when others then return null;
end $$;

create or replace function public._zx_client_ua() returns text language plpgsql stable set search_path = public as $$
begin
  return left(nullif(current_setting('request.headers', true), '')::json ->> 'user-agent', 120);
exception when others then return null;
end $$;

-- ------------------------------------------------------------------ onay kayıtları
create table if not exists public.consents (
  id bigserial primary key,
  account_id bigint not null,           -- yabancı anahtar yok: hesap anonimleşse de kayıt 3 yıl kalır
  kind text not null check (kind in ('terms', 'notice', 'promo')),
  version integer not null default 0,
  granted boolean not null,
  ip text,
  at timestamptz not null default now()
);
create index if not exists consents_account on public.consents (account_id, kind, at desc);
alter table public.consents enable row level security;

create or replace function public.zx_consent(p_id bigint, p_key text, p_kind text, p_version integer, p_granted boolean)
returns jsonb language plpgsql security definer set search_path = public as $$
declare a public.accounts := public._zx_auth(p_id, p_key);
begin
  if p_kind not in ('terms', 'notice', 'promo') then raise exception 'Geçersiz onay türü'; end if;
  insert into public.consents (account_id, kind, version, granted, ip) values (a.id, p_kind, coalesce(p_version, 0), p_granted, public._zx_client_ip());
  if p_kind = 'terms' and p_granted then
    update public.accounts set terms_version = greatest(terms_version, coalesce(p_version, 0)), terms_at = now() where id = a.id;
  end if;
  return jsonb_build_object('ok', true);
end $$;
grant execute on function public.zx_consent(bigint, text, text, integer, boolean) to anon, authenticated;

-- açılışta: kabul edilen şartlar sürümü ve son ticari ileti tercihi (yeni cihazda tercih korunur)
create or replace function public.zx_consent_state(p_id bigint, p_key text)
returns jsonb language plpgsql security definer set search_path = public as $$
declare a public.accounts := public._zx_auth(p_id, p_key);
begin
  return jsonb_build_object('terms', a.terms_version,
    'promo', (select c.granted from public.consents c where c.account_id = a.id and c.kind = 'promo' order by c.at desc limit 1),
    'delete_requested_at', case when a.delete_requested_at is null then null else (extract(epoch from a.delete_requested_at) * 1000)::bigint end);
end $$;
grant execute on function public.zx_consent_state(bigint, text) to anon, authenticated;

-- ------------------------------------------------------------------ trafik bilgisi (5651)
create table if not exists public.traffic_log (
  id bigserial primary key,
  account_id bigint,                    -- yabancı anahtar yok: hesap anonimleşse de süre dolana dek saklanır
  kind text not null,                   -- register | session | chat | dm | photo
  ip text not null,
  ua text,
  ref text,
  at timestamptz not null default now()
);
create index if not exists traffic_log_account on public.traffic_log (account_id, at desc);
create index if not exists traffic_log_at on public.traffic_log (at);
alter table public.traffic_log enable row level security;

create or replace function public._zx_traffic(p_account bigint, p_kind text, p_ref text) returns void
language plpgsql security definer set search_path = public as $$
declare ip text := public._zx_client_ip();
begin
  -- yalnız istemciden gelen isteklerde (zamanlanmış iş ve yönetici işlemlerinde IP yok)
  if ip is not null then
    insert into public.traffic_log (account_id, kind, ip, ua, ref) values (p_account, p_kind, ip, public._zx_client_ua(), left(p_ref, 60));
  end if;
exception when others then null;     -- günlük yazılamasa da asıl işlem sürsün
end $$;
revoke all on function public._zx_traffic(bigint, text, text) from public, anon, authenticated;

create or replace function public._zx_traffic_trg() returns trigger language plpgsql security definer set search_path = public as $$
begin
  if tg_table_name = 'sessions' then
    if tg_op = 'INSERT' or new.sid is distinct from old.sid then perform public._zx_traffic(new.account_id, 'session', new.server); end if;
  elsif tg_table_name = 'chat' then
    perform public._zx_traffic(new.account_id, 'chat', new.id::text);
  elsif tg_table_name = 'dm' then
    perform public._zx_traffic(new.from_id, 'dm', new.id::text);
  elsif tg_table_name = 'accounts' then
    if tg_op = 'INSERT' then perform public._zx_traffic(new.id, 'register', null);
    elsif new.photo is distinct from old.photo and coalesce(new.photo, '') <> '' then perform public._zx_traffic(new.id, 'photo', null);
    end if;
  end if;
  return null;
end $$;

drop trigger if exists zx_traffic on public.sessions;
create trigger zx_traffic after insert or update of sid on public.sessions for each row execute function public._zx_traffic_trg();
drop trigger if exists zx_traffic on public.chat;
create trigger zx_traffic after insert on public.chat for each row execute function public._zx_traffic_trg();
drop trigger if exists zx_traffic on public.dm;
create trigger zx_traffic after insert on public.dm for each row execute function public._zx_traffic_trg();
drop trigger if exists zx_traffic_ins on public.accounts;
create trigger zx_traffic_ins after insert on public.accounts for each row execute function public._zx_traffic_trg();
drop trigger if exists zx_traffic_photo on public.accounts;
create trigger zx_traffic_photo after update of photo on public.accounts for each row execute function public._zx_traffic_trg();

-- ------------------------------------------------------------------ satın alma bilgilendirmesi (MSY m.18: kalıcı veri saklayıcısı)
create or replace function public._zx_purchase_receipt() returns trigger language plpgsql security definer set search_path = public as $$
declare pr public.store_products;
begin
  if new.test then return null; end if;
  select * into pr from public.store_products where id = new.product;
  insert into public.mail (account_id, sender, title, body, kind, favorite)
  values (new.account_id, 'Mağaza', 'Satın Alma Bilgilendirmesi',
    'Sipariş no: ' || new.order_id || E'\n' ||
    'Ürün: ' || coalesce(pr.title, new.product) || E'\n' ||
    'Tutar: ' || replace(to_char(new.price_try, 'FM9999990.00'), '.', ',') || ' TL (vergiler dahil; Google Play makbuzundaki tutar esastır)' || E'\n' ||
    'Tarih: ' || to_char(new.created_at at time zone 'Europe/Istanbul', 'DD.MM.YYYY HH24:MI') || E'\n' ||
    'Satıcı ve sözleşme: Ayarlar > Yasal > Ön Bilgilendirme Formu ve Mesafeli Satış Sözleşmesi.' || E'\n' ||
    'Dijital içerik anında teslim edildiğinden cayma hakkı yoktur (Mesafeli Sözleşmeler Yönetmeliği m.15/1-ğ). ' ||
    'Teslimle ilgili bir sorun olursa Ayarlar > Destek > Ödeme ile bize yaz.',
    'system', true);
  return null;
exception when others then return null;  -- bilgilendirme yazılamasa da satın alma geri alınmasın
end $$;
drop trigger if exists zx_receipt on public.purchases;
create trigger zx_receipt after insert on public.purchases for each row execute function public._zx_purchase_receipt();

create or replace function public.zx_my_purchases(p_id bigint, p_key text)
returns jsonb language plpgsql security definer set search_path = public as $$
declare a public.accounts := public._zx_auth(p_id, p_key);
begin
  return coalesce((select jsonb_agg(jsonb_build_object('order', p.order_id, 'product', p.product, 'title', coalesce(s.title, p.product),
      'price', p.price_try, 'state', p.state, 'test', p.test, 'at', (extract(epoch from p.created_at) * 1000)::bigint) order by p.created_at desc)
    from public.purchases p left join public.store_products s on s.id = p.product where p.account_id = a.id), '[]'::jsonb);
end $$;
grant execute on function public.zx_my_purchases(bigint, text) to anon, authenticated;

-- ------------------------------------------------------------------ KVKK m.11: verilerimin özeti
create or replace function public.zx_my_data(p_id bigint, p_key text)
returns jsonb language plpgsql security definer set search_path = public as $$
declare a public.accounts := public._zx_auth(p_id, p_key);
begin
  return jsonb_build_object(
    'generated_at', now(),
    'controller', 'Zenvex Online veri sorumlusu (Ayarlar > Yasal > Künye)',
    'account', jsonb_build_object('id', a.id, 'name', a.name, 'created_at', a.created_at, 'last_seen', a.last_seen,
      'google_linked', a.google_sub is not null, 'email', a.email, 'profile_photo', coalesce(a.photo, '') <> '',
      'clan_id', a.clan_id, 'vip_points', a.vip_points, 'terms_version', a.terms_version, 'terms_accepted_at', a.terms_at,
      'delete_requested_at', a.delete_requested_at, 'banned_until', a.banned_until, 'ban_reason', a.ban_reason),
    'characters', (select coalesce(jsonb_agg(to_jsonb(c) - 'data'), '[]'::jsonb) from public.characters c where c.account_id = a.id),
    'devices', (select coalesce(jsonb_agg(jsonb_build_object('device_hash', d.device, 'model', d.model, 'info', d.info,
      'first_seen', d.first_seen, 'last_seen', d.last_seen)), '[]'::jsonb) from public.devices d where d.account_id = a.id),
    'purchases', public.zx_my_purchases(p_id, p_key),
    'consents', (select coalesce(jsonb_agg(jsonb_build_object('kind', c.kind, 'version', c.version, 'granted', c.granted, 'at', c.at) order by c.at desc), '[]'::jsonb)
      from public.consents c where c.account_id = a.id),
    'traffic_last_50', (select coalesce(jsonb_agg(jsonb_build_object('kind', t.kind, 'ip', t.ip, 'at', t.at) order by t.at desc), '[]'::jsonb)
      from (select * from public.traffic_log t where t.account_id = a.id order by t.at desc limit 50) t),
    'counts', jsonb_build_object(
      'chat_messages', (select count(*) from public.chat where account_id = a.id),
      'direct_messages_sent', (select count(*) from public.dm where from_id = a.id),
      'direct_messages_received', (select count(*) from public.dm where to_id = a.id),
      'mail', (select count(*) from public.mail where account_id = a.id),
      'activity_log', (select count(*) from public.activity where account_id = a.id),
      'reports_sent', (select count(*) from public.reports where reporter = a.id),
      'support_tickets', (select count(*) from public.support_tickets where account_id = a.id),
      'traffic_log', (select count(*) from public.traffic_log where account_id = a.id)),
    'recipients', jsonb_build_array('Supabase Inc. (AB Frankfurt bölgesinde barındırma)', 'Google LLC / Google Ireland (Google ile giriş, Google Play ödeme)',
      'Gerçek zamanlı oyun sunucusu sağlayıcısı', 'Kanunen yetkili kamu kurumları'),
    'retention', 'Ayarlar > Yasal > KVKK Aydınlatma Metni, 7. bölüm');
end $$;
grant execute on function public.zx_my_data(bigint, text) to anon, authenticated;

-- silme talebinden vazgeçme (30 gün dolmadan)
create or replace function public.zx_delete_cancel(p_id bigint, p_key text)
returns boolean language plpgsql security definer set search_path = public as $$
declare a public.accounts := public._zx_auth(p_id, p_key);
begin
  if a.delete_requested_at is null then return false; end if;
  update public.accounts set delete_requested_at = null where id = a.id;
  perform public._zx_log(a.id, 'delete', 'Hesap silme talebi iptal edildi');
  return true;
end $$;
grant execute on function public.zx_delete_cancel(bigint, text) to anon, authenticated;

-- ------------------------------------------------------------------ destek: KVKK başvurusu ve itiraz konuları
create or replace function public.zx_support_open(p_id bigint, p_key text, p_device text, p_topic text, p_body text, p_photos integer)
returns jsonb language plpgsql security definer set search_path = public as $$
declare a public.accounts := public._zx_auth(p_id, p_key); d text := left(coalesce(trim(p_device), ''), 80);
        b text := left(coalesce(trim(p_body), ''), 2000); t bigint;
begin
  if d = '' then raise exception 'Cihaz bilgisi yok'; end if;
  if length(b) < 10 then raise exception 'Sorunu biraz daha ayrıntılı yaz (en az 10 harf)'; end if;
  if p_topic not in ('Hata', 'Ödeme', 'Hesap', 'KVKK', 'İtiraz', 'Öneri', 'Diğer') then raise exception 'Bir konu seç'; end if;
  if p_photos < 0 or p_photos > 10 then raise exception 'En çok 10 fotoğraf eklenebilir'; end if;
  if exists (select 1 from public.support_tickets where (device = d or account_id = a.id) and created_at > now() - interval '15 minutes') then
    raise exception 'Yeni bir destek talebi için 15 dakika bekle';
  end if;
  insert into public.support_tickets (account_id, device, topic, body, photos) values (a.id, d, p_topic, b, p_photos) returning id into t;
  if p_topic = 'KVKK' then
    insert into public.mail (account_id, sender, title, body, kind, favorite) values (a.id, 'Destek', 'KVKK Başvurun Alındı (#' || t || ')',
      'Kişisel verilerinle ilgili başvurun ' || to_char(now() at time zone 'Europe/Istanbul', 'DD.MM.YYYY HH24:MI') ||
      ' tarihinde alındı. KVKK m.13 uyarınca en geç 30 gün içinde ücretsiz yanıtlanacak.', 'system', true);
  end if;
  return jsonb_build_object('ticket', t);
end $$;
grant execute on function public.zx_support_open(bigint, text, text, text, text, integer) to anon, authenticated;

-- ------------------------------------------------------------------ hesap anonimleştirme
create or replace function public._zx_anonymize(p bigint) returns void
language plpgsql security definer set search_path = public, extensions as $$
declare t text;
begin
  -- klan sahibiyse klan en kıdemli üyeye geçer
  update public.clans c set owner = coalesce((select a2.id from public.accounts a2 where a2.clan_id = c.id and a2.id <> p
      and a2.deleted_at is null order by a2.clan_rank desc, a2.clan_joined_at nulls last limit 1), c.owner)
    where c.owner = p;
  -- hesaba bağlı tüm kişisel kayıtlar (satın alma ve destek kayıtları hariç: onlar anonim kalır)
  for t in select c.table_name from information_schema.columns c
           join information_schema.tables tb on tb.table_schema = c.table_schema and tb.table_name = c.table_name and tb.table_type = 'BASE TABLE'
           where c.table_schema = 'public' and c.column_name = 'account_id'
             and c.table_name not in ('purchases', 'support_tickets', 'traffic_log', 'consents') loop
    execute format('delete from public.%I where account_id = $1', t) using p;
  end loop;
  delete from public.dm where from_id = p or to_id = p;
  delete from public.friends where a = p or b = p;
  delete from public.trades where a = p or b = p;
  delete from public.reports where reporter = p or target = p;
  update public.state_bases set captured_by = null where captured_by = p;
  update public.support_tickets set body = '[anonimleştirildi]', reply = null, device = '' where account_id = p;
  update public.accounts set
    name = 'Silinen~' || id, key_hash = crypt(gen_random_uuid()::text, gen_salt('bf', 8)), google_sub = null, email = null,
    photo = '', avatar = 0, frame = '', title_kind = '', clan_id = null, clan_rank = 0, clan_muted_until = null, clan_joined_at = null,
    vip_until = null, ban_reason = '', deleted_at = coalesce(deleted_at, now()), deleted_reason = 'Anonimleştirildi (KVKK)',
    anonymized_at = now()
  where id = p;
end $$;
revoke all on function public._zx_anonymize(bigint) from public, anon, authenticated;

-- ------------------------------------------------------------------ saklama süreleri (günlük)
create or replace function public.zx_retention_purge() returns jsonb
language plpgsql security definer set search_path = public as $$
declare r jsonb := '{}'; n int := 0; acc bigint;
begin
  for acc in select id from public.accounts where anonymized_at is null and not is_admin
             and ((delete_requested_at is not null and delete_requested_at < now() - interval '30 days')
               or (deleted_at is not null and deleted_at < now() - interval '30 days')) loop
    perform public._zx_anonymize(acc);
    n := n + 1;
  end loop;
  r := r || jsonb_build_object('anonymized', n);
  delete from public.chat where created_at < now() - interval '180 days'; get diagnostics n = row_count; r := r || jsonb_build_object('chat', n);
  delete from public.dm where created_at < now() - interval '180 days'; get diagnostics n = row_count; r := r || jsonb_build_object('dm', n);
  delete from public.mail where not favorite and created_at < now() - interval '1 year'; get diagnostics n = row_count; r := r || jsonb_build_object('mail', n);
  delete from public.traffic_log where at < now() - interval '1 year 30 days'; get diagnostics n = row_count; r := r || jsonb_build_object('traffic', n);
  delete from public.activity where created_at < now() - interval '2 years'; get diagnostics n = row_count; r := r || jsonb_build_object('activity', n);
  delete from public.cheat_flags where created_at < now() - interval '2 years';
  delete from public.admin_actions where created_at < now() - interval '2 years' and done_at is not null;
  delete from public.reports where created_at < now() - interval '2 years';
  delete from public.clan_log where created_at < now() - interval '2 years';
  delete from public.devices where last_seen < now() - interval '2 years'; get diagnostics n = row_count; r := r || jsonb_build_object('devices', n);
  -- fotoğrafı kalmamış eski destek talepleri (fotoğraflar zx-support "purge" ile depodan silinir)
  delete from public.support_tickets where created_at < now() - interval '2 years' and coalesce(array_length(paths, 1), 0) = 0;
  -- onay kayıtları: yerine yenisi gelmiş ya da hesabı anonimleşmiş kayıtlar 3 yıl sonra
  delete from public.consents c where c.at < now() - interval '3 years' and (
    exists (select 1 from public.consents c2 where c2.account_id = c.account_id and c2.kind = c.kind and c2.at > c.at and c2.at < now() - interval '3 years')
    or exists (select 1 from public.accounts a where a.id = c.account_id and a.anonymized_at < now() - interval '3 years'));
  return r;
end $$;
revoke all on function public.zx_retention_purge() from public, anon, authenticated;

-- destek fotoğrafı silinecek talepler (zx-support "purge", servis anahtarıyla)
create or replace function public.zx_support_purge_list() returns jsonb
language sql security definer set search_path = public as $$
  select coalesce(jsonb_agg(jsonb_build_object('ticket', t.id, 'paths', to_jsonb(t.paths))), '[]'::jsonb)
  from (select s.id, s.paths from public.support_tickets s left join public.accounts a on a.id = s.account_id
        where coalesce(array_length(s.paths, 1), 0) > 0 and (s.created_at < now() - interval '2 years' or a.anonymized_at is not null)
        limit 200) t
$$;
revoke all on function public.zx_support_purge_list() from public, anon, authenticated;

create or replace function public.zx_support_purge_done(p_ticket bigint) returns void
language sql security definer set search_path = public as $$
  update public.support_tickets set paths = '{}' where id = p_ticket
$$;
revoke all on function public.zx_support_purge_done(bigint) from public, anon, authenticated;

-- günlük çalıştırma: pg_cron varsa veritabanında, yoksa .github/workflows/retention.yml
do $$
begin
  begin
    create extension if not exists pg_cron with schema pg_catalog;
    perform cron.unschedule(jobid) from cron.job where jobname = 'zx_retention';
    perform cron.schedule('zx_retention', '17 0 * * *', 'select public.zx_retention_purge()');
  exception when others then
    raise notice 'pg_cron kurulamadı (%); saklama temizliği GitHub Actions ile çalışır', sqlerrm;
  end;
end $$;

-- ====================================================================================================
-- 2026-11-23 · V20 Fixes
-- ====================================================================================================
-- V20 düzeltmeleri.
--  1. zx_photos: hesap kimlikleriyle profil fotoğrafları (sohbet, arkadaş, klan ve sıralama listeleri yalnız resim
--     numarası taşıdığı için fotoğraf değişince görünmüyordu). Fotoğraflar zaten herkese açık profilde görünür.

create or replace function public.zx_photos(p_ids bigint[]) returns jsonb
language sql stable security definer set search_path = public as $$
  select coalesce(jsonb_object_agg(a.id::text, a.photo), '{}'::jsonb)
  from public.accounts a
  where a.id = any (p_ids[1:50]) and a.deleted_at is null and coalesce(a.photo, '') <> ''
$$;
grant execute on function public.zx_photos(bigint[]) to anon, authenticated;

--  2. Yönetici panelinden oyuncu seviyesi (set_level) ve seçili karakterin seviyesi (set_char_level). Oyuncunun istemcisi
--     kuyruktan uygular; seviye artışı kayıt doğrulamasına (zx_save3) yönetici izni olarak yazılır (grants.levels).
create or replace function public.zx_admin_action(p_id bigint, p_key text, p_target bigint, p_action jsonb) returns text
language plpgsql security definer set search_path = public as $$
declare a public.accounts := public._zx_admin(p_id, p_key); t public.accounts; k text := p_action ->> 't'; ch record; d jsonb;
        slots jsonb; e jsonb; item int := (p_action ->> 'item')::int; lft int; c int; lv int;
begin
  select * into t from public.accounts where id = p_target;
  if t.id is null then raise exception 'Oyuncu bulunamadı'; end if;
  if k not in ('remove_item', 'clear_bag', 'set_gold', 'set_gems', 'kick', 'msg', 'clear_photo', 'set_wings', 'set_level', 'set_char_level') then
    raise exception 'Geçersiz işlem';
  end if;
  insert into public.admin_actions (account_id, action, by_name) values (t.id, p_action, a.name);
  if k = 'clear_photo' then
    update public.accounts set photo = '' where id = t.id;
    perform public._zx_log(t.id, 'admin', a.name || ' profil fotoğrafını kaldırdı');
    return 'Profil fotoğrafı kaldırıldı';
  end if;
  if k = 'set_wings' then
    perform public._zx_log(t.id, 'admin', a.name || ' kanat işlemi: ' || p_action::text);
    return 'Kanat işlemi oyuncuya iletildi';
  end if;
  if k = 'set_level' then
    lv := least(greatest(coalesce((p_action ->> 'v')::int, 1), 1), 50);
    -- kayıt doğrulaması bu artışı hile saymasın
    insert into public.grants (account_id, levels, note)
    select t.id, greatest(lv - coalesce(max(level), 1), 0), 'admin_level' from public.characters where account_id = t.id;
    perform public._zx_log(t.id, 'admin', a.name || ' seviyeyi ' || lv || ' yaptı');
    return 'Seviye ' || lv || ' oyuncuya iletildi (girişte uygulanır)';
  end if;
  if k = 'set_char_level' then
    perform public._zx_log(t.id, 'admin', a.name || ' karakter seviyesini ' || coalesce(p_action ->> 'v', '?') || ' yaptı');
    return 'Karakter seviyesi oyuncuya iletildi (girişte uygulanır)';
  end if;
  for ch in select * from public.characters where account_id = t.id loop
    begin
      d := ch.data::jsonb;
      if k = 'set_gold' then
        d := jsonb_set(d, '{gold}', to_jsonb(greatest((p_action ->> 'v')::bigint, 0)));
      elsif k = 'set_gems' then
        d := jsonb_set(d, '{gems}', to_jsonb(greatest((p_action ->> 'v')::bigint, 0)));
      elsif k = 'clear_bag' then
        slots := (select jsonb_agg('null'::jsonb) from jsonb_array_elements(d #> '{inv,slots}'));
        d := jsonb_set(d, '{inv,slots}', coalesce(slots, '[]'::jsonb));
      elsif k = 'remove_item' then
        lft := coalesce((p_action ->> 'n')::int, 2147483647);
        slots := '[]'::jsonb;
        for e in select x from jsonb_array_elements(d #> '{inv,slots}') x loop
          if lft > 0 and jsonb_typeof(e) = 'object' and (e ->> 'item')::int = item then
            c := (e ->> 'count')::int;
            if c <= lft then lft := lft - c; slots := slots || jsonb_build_array(null::jsonb);
            else slots := slots || jsonb_build_array(jsonb_set(e, '{count}', to_jsonb(c - lft))); lft := 0; end if;
          else
            slots := slots || jsonb_build_array(e);
          end if;
        end loop;
        d := jsonb_set(d, '{inv,slots}', slots);
      end if;
      if k in ('set_gold', 'set_gems', 'clear_bag', 'remove_item') then
        update public.characters set data = d::text where account_id = ch.account_id and server = ch.server;
      end if;
    exception when others then null;
    end;
  end loop;
  perform public._zx_log(t.id, 'admin', a.name || ' yönetici işlemi: ' || p_action::text);
  return case k when 'remove_item' then 'Eşya silindi' when 'clear_bag' then 'Çanta boşaltıldı' when 'set_gold' then 'Altın ayarlandı'
                when 'set_gems' then 'Elmas ayarlandı' when 'kick' then 'Oyuncu oyundan atılacak' else 'Mesaj gönderildi' end;
end $$;

--  3. Kayıt doğrulaması: yönetici seviye izni oyuncu o arada başka kayıt yapmış olsa da 7 gün geçerli (oyuncu çevrimdışıyken
--     verilen seviye ilk girişte uygulanır; eskiden yalnız son kayıttan sonraki izinler sayılıyordu)
create or replace function public.zx_save3(p_id bigint, p_key text, p_sid uuid, p_seq bigint, p_sig text, p_level integer, p_data text, p_kills integer, p_xp bigint)
returns jsonb language plpgsql security definer set search_path = public, extensions as $$
declare a public.accounts := public._zx_auth(p_id, p_key); s public.sessions; old public.characters; d jsonb; od jsonb;
        mins double precision; g_gems bigint; g_gold bigint; g_lv bigint; bad text := ''; r jsonb; pt bigint;
        dg bigint; dgo bigint; og bigint; ogo bigint; fixed boolean := false;
begin
  perform public._zx_maint_check(a);
  s := public._zx_session(a, p_sid);
  if p_seq <= s.seq then raise exception 'Eski kayıt'; end if;
  if encode(hmac(p_seq::text || ':' || p_data, s.secret, 'sha256'), 'hex') <> lower(coalesce(p_sig, '')) then
    perform public._zx_flag(a.id, 'sig', 'Kayıt imzası tutmadı');
    raise exception 'HILE|Kayıt imzası geçersiz';
  end if;
  begin d := p_data::jsonb; exception when others then raise exception 'Bozuk kayıt'; end;
  select * into old from public.characters where account_id = a.id and server = s.server;
  if old.account_id is not null and old.data ~ '^\s*\{' and a.id <> 0 then
    od := old.data::jsonb;
    mins := greatest(extract(epoch from now() - greatest(old.updated_at, s.started_at - interval '10 minutes')) / 60.0, 0.25);
    select coalesce(sum(gems), 0), coalesce(sum(gold), 0) into g_gems, g_gold
      from public.grants where account_id = a.id and created_at > old.updated_at - interval '5 seconds';
    select coalesce(sum(levels), 0) into g_lv from public.grants where account_id = a.id and (created_at > old.updated_at - interval '5 seconds'
      or (note = 'admin_level' and created_at > now() - interval '7 days'));
    og := coalesce((od ->> 'gems')::bigint, 0); ogo := coalesce((od ->> 'gold')::bigint, 0);
    dg := coalesce((d ->> 'gems')::bigint, 0) - og;
    dgo := coalesce((d ->> 'gold')::bigint, 0) - ogo;
    if dg > greatest(g_gems, 0) + 3 + mins * 2 then
      bad := bad || 'elmas +' || dg || '; ';
    elsif dg > g_gems + 3 + mins * 2 then
      d := jsonb_set(d, '{gems}', to_jsonb(greatest(og + g_gems, 0))); fixed := true;
    end if;
    if dgo > greatest(g_gold, 0) + 3000 + mins * 4000 then
      bad := bad || 'altın +' || dgo || '; ';
    elsif dgo > g_gold + 3000 + mins * 4000 then
      d := jsonb_set(d, '{gold}', to_jsonb(greatest(ogo + g_gold, 0))); fixed := true;
    end if;
    if p_level - old.level > g_lv + 2 + floor(mins) then
      bad := bad || 'seviye ' || old.level || '→' || p_level || '; ';
    end if;
    if bad <> '' then
      perform public._zx_flag(a.id, 'save', bad || round(mins::numeric, 1) || ' dk');
      update public.sessions set seq = p_seq where account_id = a.id;
      return jsonb_build_object('ok', false, 'rollback', old.data, 'msg', 'Kayıt sunucuda doğrulanamadı, son geçerli kayda dönüldü');
    end if;
  end if;
  pt := greatest(coalesce((d ->> 'play_time')::double precision, 0)::bigint, 0);
  update public.sessions set seq = p_seq, last_save = now(), last_beat = now() where account_id = a.id;
  r := public.zx_save2(p_id, p_key, s.server, p_level, case when fixed then d::text else p_data end, p_kills, p_xp);
  update public.characters set play_seconds = greatest(play_seconds, pt) where account_id = a.id and server = s.server;
  perform public._zx_char_counters(a.id, s.server, d);
  if fixed then
    return jsonb_build_object('ok', false, 'rollback', d::text, 'msg', 'Harcaman Sunucuyla Eşitlendi');
  end if;
  return r;
end $$;

--  4. Yönetici destek listesi: bildirilen fotoğraf sayısı da (yüklenemeyenler görünsün)
create or replace function public.zx_admin_support(p_id bigint, p_key text, p_open boolean)
returns jsonb language plpgsql security definer set search_path = public as $$
declare a public.accounts := public._zx_admin(p_id, p_key);
begin
  return coalesce((select jsonb_agg(jsonb_build_object('id', t.id, 'topic', t.topic, 'body', t.body, 'paths', to_jsonb(t.paths), 'status', t.status,
      'photos', t.photos, 'reply', t.reply, 'device', t.device, 'at', (extract(epoch from t.created_at) * 1000)::bigint, 'from', public._zx_card(t.account_id))
      order by t.created_at desc)
    from (select * from public.support_tickets where (status = 'open') = p_open order by created_at desc limit 60) t), '[]');
end $$;
grant execute on function public.zx_admin_support(bigint, text, boolean) to anon, authenticated;

-- ====================================================================================================
-- 2026-11-24 · V21 Fixes
-- ====================================================================================================
-- V21 düzeltmeleri.
--  1. Yönetici etkinlik sıralamasına giremez: puanı yazılmaz, mevcut puanı silinir, listede ve sıra hesabında yer almaz.

delete from public.event_scores where account_id = 0 or account_id in (select id from public.accounts where is_admin);

create or replace function public.zx_event_score(p_id bigint, p_key text, p_sid uuid, p_points int) returns jsonb
language plpgsql security definer set search_path = public as $$
declare a public.accounts := public._zx_auth(p_id, p_key); s public.sessions; e public.events; last timestamptz; allow int; got int;
begin
  s := public._zx_session(a, p_sid);
  if a.id = 0 or a.is_admin then return jsonb_build_object('ok', false, 'admin', true); end if;
  select * into e from public.events where active and ends_at > now() order by id desc limit 1;
  if e.id is null or p_points <= 0 then return jsonb_build_object('ok', false); end if;
  select updated_at into last from public.event_scores where event_id = e.id and account_id = a.id;
  allow := (public._zx_event_cap(e.kind) * least(greatest(extract(epoch from now() - coalesce(last, now() - interval '1 minute')) / 60.0, 0.1), 10))::int;
  got := least(p_points, allow);
  if p_points > allow * 2 then
    perform public._zx_flag(a.id, 'event', e.kind || ': ' || p_points || ' puan istendi, sınır ' || allow);
  end if;
  insert into public.event_scores (event_id, account_id, score, updated_at) values (e.id, a.id, got, now())
  on conflict (event_id, account_id) do update set score = public.event_scores.score + excluded.score, updated_at = now();
  return jsonb_build_object('ok', true, 'added', got);
end $$;

create or replace function public.zx_event_board(p_id bigint, p_key text) returns jsonb
language plpgsql security definer set search_path = public as $$
declare a public.accounts := public._zx_auth(p_id, p_key); e public.events; mine bigint; rk bigint;
begin
  perform public._zx_event_finalize(false);
  select * into e from public.events where active order by id desc limit 1;
  if e.id is null then return jsonb_build_object('active', false); end if;
  select score into mine from public.event_scores where event_id = e.id and account_id = a.id and a.id <> 0 and not a.is_admin;
  select count(*) + 1 into rk from public.event_scores s where s.event_id = e.id and s.score > coalesce(mine, 0)
    and s.account_id <> 0 and not exists (select 1 from public.accounts x where x.id = s.account_id and x.is_admin);
  return jsonb_build_object('active', true, 'kind', e.kind, 'title', e.title, 'ends', (extract(epoch from e.ends_at) * 1000)::bigint,
    'my_score', coalesce(mine, 0), 'my_rank', case when coalesce(mine, 0) > 0 then rk else null end,
    'top', coalesce((select jsonb_agg(jsonb_build_object('name', ac.name, 'id', ac.id, 'score', s.score) order by s.score desc)
      from (select * from public.event_scores where event_id = e.id and score > 0 and account_id <> 0 order by score desc limit 100) s
      join public.accounts ac on ac.id = s.account_id and not ac.is_admin), '[]'::jsonb));
end $$;
grant execute on function public.zx_event_score(bigint, text, uuid, int) to anon, authenticated;
grant execute on function public.zx_event_board(bigint, text) to anon, authenticated;

-- ====================================================================================================
-- 2026-12-22 · Seasons 2027
-- ====================================================================================================
-- 2027 takvimi: 12 aylık sezon (her ayın 1'i 00:00 İstanbul) ve 3 ayda bir etkinlik (yılda 4).
--  - Sezon kendiliğinden değişir: _zx_season() saati geleni seçer. Kademe eşikleri, ödüller ve kaplamalar istemcide
--    Rust/Core/Story.rs içindedir; oradaki sql_matches testi bu dosyayla aynı olduğunu denetler.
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

-- posta metinleri çeviri kataloğuna bu satırlardan girer (Tools/Languages.py)
-- i18n: Yeni Sezon Başladı
-- i18n: {0} başladı! Yeni bilet ödülleri, sezon görevleri ve sezona özel kaplamalar seni bekliyor.
-- i18n: Sezon Bitiyor
-- i18n: {0} 3 gün içinde bitiyor. Sezon Bileti ödüllerini almayı unutma: alınmayan ödüller sezonla birlikte kapanır.
-- i18n: Yeni Etkinlik: {0}
-- i18n: {0} etkinliği başladı ve {1} gün sürecek! Sıralamaya gir: ilk 3 sıra efsanevi ödüller, ilk 10 ve ilk 100 elmas kazanır.
-- i18n: Sezon {0}: {1}

-- ====================================================================================================
-- 2026-12-23 · Economy Fixes
-- ====================================================================================================
-- Ekonomi açıkları (22 Aralık incelemesi)
--  1. zx_save / zx_save2 imzasız ve sınırsızdı, herkese açıktı → yalnız sunucu içinden çağrılır.
--  2. zx_save3 payları kayıt başınaydı: art arda kayıtla sınırsız altın/elmas/seviye → zamanla dolan tek pay (save_ledger);
--     ödül satırları (grants) bir kez sayılır; yeni karakterin ilk kaydı da denetlenir.
--  3. Klan deposu yatırılan eşyanın var olduğuna bakmıyordu → zx_clan_deposit2 (imzalı kayıt, takas emanetiyle aynı denetim).
--  4. Takasta aynı eşya iki satırda teklif edilince bir kez sayılıyordu; kayıt reddedilse de teklif kilitleniyordu.
--  5. Elmas Sandığı ve kart açma, son kayıttaki bakiyeye bakıyordu: aynı elmas/altınla art arda açılabiliyordu.
--  6. Yeni hesap açmada hız sınırı yoktu.
--  7. Devlet üssü oyuna girmeden de alınabiliyordu.

-- ------------------------------------------------------------------ eşya tablosu (Rust/Core/Data.rs ITEMS sırası; sql_items_match testi denetler)
create table if not exists public.game_items (idx integer primary key, id text not null unique, bound boolean not null default false);
alter table public.game_items enable row level security;
insert into public.game_items (idx, id) values
  (0, 'wood'), (1, 'stone'), (2, 'cloth'), (3, 'glue'), (4, 'resin'), (5, 'leather'), (6, 'scrap'), (7, 'screw'),
  (8, 'powder'), (9, 'electronics'), (10, 'tooth'), (11, 'toxic'), (12, 'dark_crystal'), (13, 'titan_shard'), (14, 'fuel'), (15, 'bandage'),
  (16, 'medkit'), (17, 'food'), (18, 'energy'), (19, 'antidote'), (20, 'ammo_9mm'), (21, 'ammo_762'), (22, 'ammo_556'), (23, 'ammo_308'),
  (24, 'ammo_rocket'), (25, 'w_bat'), (26, 'w_baton'), (27, 'w_glock'), (28, 'w_ak47'), (29, 'w_m4'), (30, 'w_sniper'), (31, 'w_rpg'),
  (32, 'helm_basic'), (33, 'helm_police'), (34, 'helm_military'), (35, 'helm_titan'), (36, 'jacket_basic'), (37, 'jacket_police'), (38, 'jacket_military'), (39, 'jacket_titan'),
  (40, 'boots_basic'), (41, 'boots_police'), (42, 'boots_military'), (43, 'boots_titan'), (44, 'bag_basic'), (45, 'bag_police'), (46, 'bag_military'), (47, 'cloak'),
  (48, 'coin'), (49, 'gem'), (50, 'potion_heal'), (51, 'potion_speed'), (52, 'potion_power'), (53, 'tape'), (54, 'copper'), (55, 'nails'),
  (56, 'rope'), (57, 'battery'), (58, 'plastic'), (59, 'gear'), (60, 'spring'), (61, 'bone'), (62, 'w_knife'), (63, 'w_katana'),
  (64, 'ring_copper'), (65, 'ring_hunter'), (66, 'ring_titan'), (67, 'neck_bone'), (68, 'neck_amulet'), (69, 'neck_dark'), (70, 'chest_wood'), (71, 'chest_iron'),
  (72, 'chest_military'), (73, 'pants_basic'), (74, 'pants_police'), (75, 'pants_military'), (76, 'pants_titan'), (77, 'ev_blood_ring'), (78, 'ev_blood_neck'), (79, 'ev_blood_helm'),
  (80, 'ev_titan_ring'), (81, 'ev_titan_neck'), (82, 'ev_titan_helm'), (83, 'ev_base_ring'), (84, 'ev_base_neck'), (85, 'ev_base_helm'), (86, 'ev_scrap_ring'), (87, 'ev_scrap_neck'),
  (88, 'ev_scrap_helm'), (89, 'ev_pack_ring'), (90, 'ev_pack_neck'), (91, 'ev_pack_helm'), (92, 'ev_breath_ring'), (93, 'ev_breath_neck'), (94, 'ev_breath_helm'), (95, 'frozen_fish'),
  (96, 'ice_shard'), (97, 'scorched_resin'), (98, 'charcoal'), (99, 'scorpion_venom'), (100, 'dried_hide'), (101, 'swamp_moss'), (102, 'bog_iron'), (103, 'circuit_board'),
  (104, 'powder_pouch'), (105, 'gold_watch'), (106, 'rusty_key'), (107, 't_axe_stone'), (108, 't_axe_iron'), (109, 't_pick_stone'), (110, 't_pick_iron'), (111, 'v_wheel'),
  (112, 'v_engine'), (113, 'v_frame_moto'), (114, 'v_frame_car'), (115, 'veh_moto'), (116, 'veh_car'), (117, 'ev_blood_weapon'), (118, 'ev_titan_weapon'), (119, 'ev_base_weapon'),
  (120, 'ev_scrap_weapon'), (121, 'ev_pack_weapon'), (122, 'ev_breath_weapon'), (123, 'workbench'), (124, 'char_card'), (125, 'w_uzi'), (126, 'w_hatchet'), (127, 'w_handaxe'),
  (128, 'w_effigy')
on conflict (idx) do update set id = excluded.id;
update public.game_items set bound = (id like 'ev\_%' or id = 'gem');

-- ------------------------------------------------------------------ hesap başına kazanç defteri
-- n_*: doğal kazanç payı (zamanla dolar) · seen: sayılan son grants satırı · c_*: kayda henüz yansımamış ödül/harcama
create table if not exists public.save_ledger (
  account_id bigint primary key references public.accounts(id) on update cascade on delete cascade,
  at timestamptz not null default now(),
  seen bigint not null default 0,
  c_gems bigint not null default 0, c_gold bigint not null default 0, c_levels bigint not null default 0,
  c_at timestamptz not null default now(),
  n_gems double precision not null default 50, n_gold double precision not null default 15000, n_level double precision not null default 8,
  n_xp double precision not null default 60000, n_kills double precision not null default 300);
alter table public.save_ledger enable row level security;

create or replace function public._zx_ledger(p bigint, p_server text) returns public.save_ledger
language plpgsql security definer set search_path = public as $$
declare l public.save_ledger; since timestamptz;
begin
  select * into l from public.save_ledger where account_id = p;
  if l.account_id is null then
    select updated_at into since from public.characters where account_id = p and server = p_server;
    insert into public.save_ledger (account_id, seen) values (p,
      case when since is null then 0 else coalesce((select max(id) from public.grants where account_id = p and created_at <= since), 0) end)
    on conflict (account_id) do nothing;
    select * into l from public.save_ledger where account_id = p;
  end if;
  return l;
end $$;

-- son kayda yansımamış sunucu onaylı değişimler (ödül +, harcama −)
create or replace function public._zx_pending(p bigint, p_server text, out gems bigint, out gold bigint, out levels bigint, out last_id bigint, out fresh boolean)
language plpgsql security definer set search_path = public as $$
declare l public.save_ledger := public._zx_ledger(p, p_server); newest timestamptz; carry boolean;
begin
  select coalesce(sum(g.gems), 0), coalesce(sum(g.gold), 0), coalesce(sum(g.levels), 0), coalesce(max(g.id), l.seen), max(g.created_at)
    into gems, gold, levels, last_id, newest from public.grants g where g.account_id = p and g.id > l.seen;
  -- borç silinmez; kullanılmamış ödül payı bir dakika sonra düşer
  carry := l.c_at > now() - interval '60 seconds';
  gems := gems + case when carry or l.c_gems < 0 then l.c_gems else 0 end;
  gold := gold + case when carry or l.c_gold < 0 then l.c_gold else 0 end;
  levels := levels + case when carry then l.c_levels else 0 end;
  -- harcama az önce yapıldı: istemcinin yoldaki eski kaydı reddedilmez
  fresh := coalesce(newest, l.c_at) > now() - interval '15 seconds';
end $$;

-- verilen eşyalar eski kayıtta var mı, yeni kayıttan tam o kadar çıkmış mı (takas ve klan deposu). Aynı eşyanın satırları toplanır.
create or replace function public._zx_take_check(p bigint, p_kind text, od jsonb, nd jsonb, p_items jsonb) returns void
language plpgsql security definer set search_path = public as $$
declare it record; have bigint; now_have bigint;
begin
  if exists (select 1 from jsonb_array_elements(p_items) e where (e ->> 'item') is null or (e ->> 'n') is null
             or (e ->> 'n')::bigint <= 0 or (e ->> 'n')::bigint > 9999999
             or ((e ->> 'item')::int <> -1 and not exists (select 1 from public.game_items g where g.idx = (e ->> 'item')::int))) then
    raise exception 'Geçersiz eşya';
  end if;
  if exists (select 1 from jsonb_array_elements(p_items) e join public.game_items g on g.idx = (e ->> 'item')::int where g.bound) then
    raise exception 'Etkinlik ödülleri takas edilemez';
  end if;
  for it in select (e ->> 'item')::int as idx, sum((e ->> 'n')::bigint)::bigint as n from jsonb_array_elements(p_items) e group by 1 loop
    if it.idx = -1 then
      have := coalesce((od ->> 'gold')::bigint, 0); now_have := coalesce((nd ->> 'gold')::bigint, 0);
    else
      have := public._zx_item_total(od, it.idx); now_have := public._zx_item_total(nd, it.idx);
    end if;
    if have < it.n then
      perform public._zx_flag(p, p_kind, 'Olmayan eşya verilmek istendi: #' || it.idx || ' x' || it.n);
      raise exception 'Teklif ettiğin eşya çantanda yok';
    end if;
    if now_have <> have - it.n then raise exception 'Eşya emanete alınamadı, tekrar dene'; end if;
  end loop;
end $$;

-- ------------------------------------------------------------------ kayıt, takas, sandık, kart
CREATE OR REPLACE FUNCTION public.zx_save3(p_id bigint, p_key text, p_sid uuid, p_seq bigint, p_sig text, p_level integer, p_data text, p_kills integer, p_xp bigint)
 RETURNS jsonb
 LANGUAGE plpgsql
 SECURITY DEFINER
 SET search_path TO 'public', 'extensions'
AS $$
declare a public.accounts := public._zx_auth(p_id, p_key); s public.sessions; old public.characters; d jsonb; od jsonb;
        l public.save_ledger; pend record; mins double precision; lv int; admin_lv bigint; bad text := ''; r jsonb; pt bigint;
        v_gems double precision; v_gold double precision; v_level double precision; v_xp double precision; v_kills double precision;
        dg bigint := 0; dgo bigint := 0; og bigint := 0; ogo bigint := 0; olv int := 1; oxp bigint := 0; okills int := 0; k_gems bigint := 0; k_gold bigint := 0; fixed boolean := false;
begin
  perform public._zx_maint_check(a);
  s := public._zx_session(a, p_sid);
  -- aynı hesabın kayıtları sırayla işlenir
  select * into s from public.sessions where account_id = a.id for update;
  if p_seq <= s.seq then raise exception 'Eski kayıt'; end if;
  if encode(hmac(p_seq::text || ':' || p_data, s.secret, 'sha256'), 'hex') <> lower(coalesce(p_sig, '')) then
    perform public._zx_flag(a.id, 'sig', 'Kayıt imzası tutmadı');
    raise exception 'HILE|Kayıt imzası geçersiz';
  end if;
  begin d := p_data::jsonb; exception when others then raise exception 'Bozuk kayıt'; end;
  select * into old from public.characters where account_id = a.id and server = s.server;
  -- yazılan seviye ile kaydın içindeki seviyenin büyüğü denetlenir
  lv := greatest(p_level, coalesce((d ->> 'level')::int, 1));
  if a.id <> 0 then
    if old.account_id is not null then olv := old.level; oxp := old.xp_total; okills := old.kills; end if;
    if old.account_id is not null and old.data ~ '^\s*\{' then
      od := old.data::jsonb;
      og := coalesce((od ->> 'gems')::bigint, 0); ogo := coalesce((od ->> 'gold')::bigint, 0);
    else
      ogo := 50;                                   -- yeni karakter 1. seviye ve 50 altınla başlar
    end if;
    l := public._zx_ledger(a.id, s.server);
    pend := public._zx_pending(a.id, s.server);
    -- doğal kazanç payı zamanla dolar, harcandıkça azalır; art arda kayıt atmak payı büyütmez
    mins := greatest(extract(epoch from now() - l.at) / 60.0, 0);
    v_gems := least(200, l.n_gems + mins * 0.15);
    v_gold := least(40000, l.n_gold + mins * 2000);
    v_level := least(8, l.n_level + mins * case when olv < 20 then 1.5 else 0.3 end);
    v_xp := least(60000, l.n_xp + mins * 10000);
    v_kills := least(300, l.n_kills + mins * 90);
    select coalesce(sum(levels), 0) into admin_lv from public.grants
      where account_id = a.id and note = 'admin_level' and created_at > now() - interval '7 days' and id <= l.seen;

    dg := coalesce((d ->> 'gems')::bigint, 0) - og;
    dgo := coalesce((d ->> 'gold')::bigint, 0) - ogo;
    if dg > greatest(pend.gems, 0) + v_gems then
      bad := bad || 'elmas +' || dg || '; ';
    elsif dg > pend.gems + v_gems and not pend.fresh then
      d := jsonb_set(d, '{gems}', to_jsonb(greatest(og + pend.gems, 0))); fixed := true; dg := pend.gems;
    end if;
    if dgo > greatest(pend.gold, 0) + v_gold then
      bad := bad || 'altın +' || dgo || '; ';
    elsif dgo > pend.gold + v_gold and not pend.fresh then
      d := jsonb_set(d, '{gold}', to_jsonb(greatest(ogo + pend.gold, 0))); fixed := true; dgo := pend.gold;
    end if;
    if lv - olv > pend.levels + admin_lv + floor(v_level) then
      bad := bad || 'seviye ' || olv || '→' || lv || '; ';
    end if;
    if bad <> '' then
      perform public._zx_flag(a.id, 'save', bad || round(mins::numeric, 1) || ' dk');
      update public.sessions set seq = p_seq where account_id = a.id;
      return jsonb_build_object('ok', false, 'rollback', coalesce(old.data, ''), 'msg', 'Kayıt sunucuda doğrulanamadı, son geçerli kayda dönüldü');
    end if;
    -- sunucu onaylı pay (pend) ile doğal payın yeni değerleri
    if dg > pend.gems + v_gems then k_gems := pend.gems - dg;            -- harcama henüz kayda yansımadı: borç taşınır
    else k_gems := case when pend.gems > 0 then greatest(pend.gems - greatest(dg, 0), 0) else 0 end; v_gems := v_gems - greatest(dg - pend.gems, 0); end if;
    if dgo > pend.gold + v_gold then k_gold := pend.gold - dgo;
    else k_gold := case when pend.gold > 0 then greatest(pend.gold - greatest(dgo, 0), 0) else 0 end; v_gold := v_gold - greatest(dgo - pend.gold, 0); end if;
    -- klan XP'si ve sıralamalar da aynı paydan sayılır (fazlası sonraki kayıtlara kalır)
    p_xp := least(p_xp, oxp + v_xp::bigint);
    p_kills := least(p_kills, okills + v_kills::int);
    update public.save_ledger set at = now(), seen = pend.last_id,
      -- henüz kayda yansımamış ödül ya da harcama kısa süre taşınır (yoldaki eski kayıt için)
      c_gems = k_gems, c_gold = k_gold, c_levels = greatest(pend.levels - greatest(lv - olv, 0), 0),
      c_at = case when pend.last_id > seen then now() else c_at end,
      n_gems = greatest(v_gems, 0), n_gold = greatest(v_gold, 0),
      n_level = greatest(v_level - greatest(lv - olv - pend.levels - admin_lv, 0), 0),
      n_xp = v_xp - greatest(p_xp - oxp, 0), n_kills = v_kills - greatest(p_kills - okills, 0)
      where account_id = a.id;
  end if;
  pt := greatest(coalesce((d ->> 'play_time')::double precision, 0)::bigint, 0);
  update public.sessions set seq = p_seq, last_save = now(), last_beat = now() where account_id = a.id;
  r := public.zx_save2(p_id, p_key, s.server, lv, case when fixed then d::text else p_data end, p_kills, p_xp);
  update public.characters set play_seconds = greatest(play_seconds, pt) where account_id = a.id and server = s.server;
  perform public._zx_char_counters(a.id, s.server, d);
  if fixed then
    return jsonb_build_object('ok', false, 'rollback', d::text, 'msg', 'Harcaman Sunucuyla Eşitlendi');
  end if;
  return r;
end $$;

CREATE OR REPLACE FUNCTION public.zx_trade_ready(p_id bigint, p_key text, p_sid uuid, p_trade bigint, p_items jsonb, p_seq bigint, p_sig text, p_level integer, p_data text, p_kills integer, p_xp bigint, p_expect jsonb DEFAULT NULL::jsonb)
 RETURNS jsonb
 LANGUAGE plpgsql
 SECURITY DEFINER
 SET search_path TO 'public', 'extensions'
AS $$
declare a public.accounts := public._zx_auth(p_id, p_key); s public.sessions; t public.trades; old public.characters;
        nd jsonb; r jsonb; side text; seen jsonb;
begin
  s := public._zx_session(a, p_sid);
  perform 1 from public.sessions where account_id = a.id for update;
  select * into t from public.trades where id = p_trade for update;
  if t.id is null or t.state <> 'open' then raise exception 'Takas kapandı'; end if;
  if t.a = a.id then side := 'a'; elsif t.b = a.id then side := 'b'; else raise exception 'Bu takas senin değil'; end if;
  if (side = 'a' and t.a_ready) or (side = 'b' and t.b_ready) then raise exception 'Teklifin zaten kilitli'; end if;
  if jsonb_typeof(coalesce(p_items, '[]')) <> 'array' or jsonb_array_length(coalesce(p_items, '[]')) > 12 then raise exception 'Geçersiz teklif'; end if;
  -- karşı taraf önce hazır olduysa: onun gördüğü teklif benim teklifim olmalı; ben de onun kilitli teklifini görmüş olmalıyım
  seen := case when side = 'a' then t.b_expect else t.a_expect end;
  if (side = 'a' and t.b_ready) or (side = 'b' and t.a_ready) then
    if seen is not null and seen <> coalesce(p_items, '[]') then
      raise exception 'Teklifin karşı tarafın onayladığından farklı: takası iptal edip yeniden başlatın';
    end if;
    if p_expect is not null and p_expect <> (case when side = 'a' then t.b_items else t.a_items end) then
      raise exception 'Karşı tarafın teklifi değişti: takası iptal edip yeniden başlatın';
    end if;
  end if;
  select * into old from public.characters where account_id = a.id and server = s.server;
  if old.account_id is null then raise exception 'Önce oyunu kaydet'; end if;
  begin nd := p_data::jsonb; exception when others then raise exception 'Bozuk kayıt'; end;
  perform public._zx_take_check(a.id, 'trade', old.data::jsonb, nd, coalesce(p_items, '[]'));
  r := public.zx_save3(p_id, p_key, p_sid, p_seq, p_sig, p_level, p_data, p_kills, p_xp);
  -- kayıt reddedildiyse eşya çantadan çıkmamıştır: teklif kilitlenmez
  if not coalesce((r ->> 'ok')::boolean, true) then raise exception 'Kayıt doğrulanamadı, tekrar dene'; end if;
  if side = 'a' then update public.trades set a_items = coalesce(p_items, '[]'), a_ready = true, a_expect = p_expect, updated_at = now() where id = t.id returning * into t;
  else update public.trades set b_items = coalesce(p_items, '[]'), b_ready = true, b_expect = p_expect, updated_at = now() where id = t.id returning * into t; end if;
  if t.a_ready and t.b_ready then
    update public.trades set state = 'done', updated_at = now() where id = t.id returning * into t;
    perform public._zx_log(t.a, 'trade', 'Takas #' || t.id || ' tamamlandı: verdi ' || t.a_items::text || ', aldı ' || t.b_items::text);
    perform public._zx_log(t.b, 'trade', 'Takas #' || t.id || ' tamamlandı: verdi ' || t.b_items::text || ', aldı ' || t.a_items::text);
  end if;
  return jsonb_build_object('state', t.state, 'a_ready', t.a_ready, 'b_ready', t.b_ready);
end $$;

CREATE OR REPLACE FUNCTION public.zx_crate_open(p_id bigint, p_key text, p_sid uuid, p_n integer)
 RETURNS jsonb
 LANGUAGE plpgsql
 SECURITY DEFINER
 SET search_path TO 'public'
AS $$
declare a public.accounts := public._zx_auth(p_id, p_key); s public.sessions; d jsonb;
        cost int := case when p_n = 10 then 1080 else 120 end; n int := case when p_n = 10 then 10 else 1 end;
        legend text[] := array['sk_night', 'sk_blood', 'sk_frost', 'sk_gold', 'vs_gold', 'vs_flame'];
        epic text[] := array['sk_toxic', 'sk_shadow', 'vs_camo', 'vs_neon'];
        pity int; r int; got text; out text[] := '{}'; gold bigint := 0; i int; pick text[]; legend_hit boolean;
begin
  perform public._zx_maint_check(a);
  s := public._zx_session(a, p_sid);
  perform 1 from public.sessions where account_id = a.id for update;
  select data::jsonb into d from public.characters where account_id = a.id and server = s.server;
  -- son kayıttan sonra yapılan harcamalar da düşülür (aynı elmasla art arda sandık açılamaz)
  if coalesce((d ->> 'gems')::bigint, 0) + (public._zx_pending(a.id, s.server)).gems < cost then raise exception 'Yetersiz elmas (% gerekli)', cost; end if;
  insert into public.crate_pity (account_id) values (a.id) on conflict do nothing;
  select since_legend into pity from public.crate_pity where account_id = a.id for update;
  for i in 1..n loop
    pity := pity + 1;
    r := floor(random() * 10000)::int;
    legend_hit := r < 150 or pity >= 50;
    if legend_hit then
      -- garanti/şans: önce sahip olunmayan efsanevi
      select array_agg(x) into pick from unnest(legend) x where not exists (select 1 from public.skins_owned o where o.account_id = a.id and o.skin = x);
      if pick is null then pick := legend; end if;
      got := pick[1 + floor(random() * array_length(pick, 1))::int];
      pity := 0;
    elsif r < 550 then got := epic[1 + floor(random() * 4)::int];
    elsif r < 650 then got := 'ring_titan:1';
    elsif r < 1150 then got := 'titan_shard:2';
    elsif r < 1500 then got := 'neck_dark:1';
    elsif r < 2400 then got := 'dark_crystal:2';
    elsif r < 3500 then got := 'potion_power:3';
    elsif r < 4600 then got := 'chest_military:1';
    elsif r < 6100 then got := 'medkit:5';
    elsif r < 7800 then got := 'potion_heal:3';
    else got := 'gold:1000';
    end if;
    if got not like '%:%' then
      -- kaplama: zaten varsa altına döner
      if exists (select 1 from public.skins_owned o where o.account_id = a.id and o.skin = got) then
        got := case when got = any(legend) then 'gold:2000' else 'gold:800' end;
      else
        insert into public.skins_owned (account_id, skin) values (a.id, got);
      end if;
    end if;
    if got like 'gold:%' then gold := gold + split_part(got, ':', 2)::int; end if;
    out := out || got;
  end loop;
  update public.crate_pity set opens = opens + n, since_legend = pity where account_id = a.id;
  insert into public.grants (account_id, gems, gold, note) values (a.id, -cost, gold, 'elmas sandığı ×' || n);
  perform public._zx_log(a.id, 'shop', 'Elmas Sandığı açtı ×' || n || ': ' || array_to_string(out, ', '));
  return jsonb_build_object('cost', cost, 'rewards', to_jsonb(out), 'pity', 50 - pity);
end $$;

CREATE OR REPLACE FUNCTION public.zx_char_pull(p_id bigint, p_key text, p_sid uuid, p_count integer)
 RETURNS jsonb
 LANGUAGE plpgsql
 SECURITY DEFINER
 SET search_path TO 'public'
AS $$
declare a public.accounts := public._zx_auth(p_id, p_key); s public.sessions; d jsonb; cost int; cards int[]; r int; i int; k int;
        res int[] := '{}'; gems int := 0; rare boolean := false;
        max_cards constant int := 226; dupe constant int[] := array[1, 3, 8, 20];
begin
  perform public._zx_maint_check(a);
  s := public._zx_session(a, p_sid);
  perform 1 from public.sessions where account_id = a.id for update;
  if p_count not in (1, 10) then raise exception 'Geçersiz adet'; end if;
  cost := case when p_count = 10 then 20000 else 2500 end;
  select data::jsonb into d from public.characters where account_id = a.id and server = s.server;
  if coalesce((d ->> 'gold')::bigint, 0) + (public._zx_pending(a.id, s.server)).gold < cost then raise exception 'Yetersiz altın (% gerekli)', cost; end if;
  cards := array[coalesce((d #>> '{char_cards,0}')::int, 1), coalesce((d #>> '{char_cards,1}')::int, 0),
                 coalesce((d #>> '{char_cards,2}')::int, 0), coalesce((d #>> '{char_cards,3}')::int, 0)];
  for k in 1..p_count loop
    r := floor(random() * 100)::int;
    i := case when r < 55 then 0 when r < 83 then 1 when r < 96 then 2 else 3 end;
    -- 10'luda en az bir Nadir ya da üstü
    if p_count = 10 and k = 10 and not rare and i = 0 then i := 1; end if;
    if i > 0 then rare := true; end if;
    if cards[i + 1] >= max_cards then gems := gems + dupe[i + 1]; else cards[i + 1] := cards[i + 1] + 1; end if;
    res := res || i;
  end loop;
  insert into public.char_pulls (account_id, server, count, cost, results, gems) values (a.id, s.server, p_count, cost, to_jsonb(res), gems);
  insert into public.grants (account_id, gems, gold, note) values (a.id, gems, -cost, 'karakter kartı ×' || p_count);
  return jsonb_build_object('results', to_jsonb(res), 'gems', gems, 'cost', cost);
end $$;

-- ------------------------------------------------------------------ klan deposu: eşya önce oyuncunun kaydından çıkar
create or replace function public.zx_clan_deposit2(p_id bigint, p_key text, p_sid uuid, p_item text, p_n integer, p_seq bigint, p_sig text,
  p_level integer, p_data text, p_kills integer, p_xp bigint) returns jsonb
language plpgsql security definer set search_path = public as $$
declare a public.accounts := public._zx_clan_me(p_id, p_key, case when p_item = 'coin' then 3 else 0 end);
        s public.sessions; old public.characters; nd jsonb; r jsonb; idx int;
begin
  s := public._zx_session(a, p_sid);
  perform 1 from public.sessions where account_id = a.id for update;
  if p_n <= 0 or p_n > 1000000 then raise exception 'Geçersiz miktar'; end if;
  if p_item = 'coin' then idx := -1; else select g.idx into idx from public.game_items g where g.id = p_item; end if;
  if idx is null then raise exception 'Geçersiz eşya'; end if;
  select * into old from public.characters where account_id = a.id and server = s.server;
  if old.account_id is null then raise exception 'Önce oyunu kaydet'; end if;
  begin nd := p_data::jsonb; exception when others then raise exception 'Bozuk kayıt'; end;
  perform public._zx_take_check(a.id, 'depo', old.data::jsonb, nd, jsonb_build_array(jsonb_build_object('item', idx, 'n', p_n)));
  r := public.zx_save3(p_id, p_key, p_sid, p_seq, p_sig, p_level, p_data, p_kills, p_xp);
  if not coalesce((r ->> 'ok')::boolean, true) then raise exception 'Kayıt doğrulanamadı, tekrar dene'; end if;
  if p_item = 'coin' then
    update public.clans set gold = gold + p_n where id = a.clan_id;
    insert into public.clan_log (clan_id, text) values (a.clan_id, a.name || ' depoya ' || p_n || ' altın yatırdı');
  else
    insert into public.clan_depot (clan_id, item, n) values (a.clan_id, p_item, p_n)
    on conflict (clan_id, item) do update set n = public.clan_depot.n + excluded.n;
    insert into public.clan_log (clan_id, text) values (a.clan_id, a.name || ' depoya ' || p_n || '× ' || p_item || ' bıraktı');
  end if;
  return jsonb_build_object('ok', true);
end $$;
grant execute on function public.zx_clan_deposit2(bigint, text, uuid, text, integer, bigint, text, integer, text, integer, bigint) to anon, authenticated;

create or replace function public.zx_clan_deposit(p_id bigint, p_key text, p_item text, p_n integer) returns text
language plpgsql security definer set search_path = public as $$
begin
  raise exception 'Bu özellik için oyunu güncelle';
end $$;

-- ------------------------------------------------------------------ yeni hesap hız sınırı (IP özeti bir gün tutulur)
create table if not exists public.register_log (ip_hash text not null, at timestamptz not null default now());
alter table public.register_log enable row level security;
create index if not exists register_log_ip on public.register_log (ip_hash, at desc);

create or replace function public.zx_register(p_name text) returns jsonb
language plpgsql security definer set search_path = public, extensions as $$
declare k text := public._zx_key(); a public.accounts; n text := trim(p_name); ip text := public._zx_client_ip(); h text;
begin
  if not public._zx_name_ok(n) then raise exception 'İsim 3-16 harf/rakam olmalı'; end if;
  if exists (select 1 from public.accounts where lower(name) = lower(n)) then raise exception 'Bu isim alınmış'; end if;
  if ip is not null then
    h := encode(digest('zx-reg:' || ip, 'sha256'), 'hex');
    delete from public.register_log where at < now() - interval '1 day';
    -- mobil şebekede çok kişi aynı IP'yi paylaşır: sınır bilerek yüksek
    if (select count(*) from public.register_log where ip_hash = h and at > now() - interval '1 hour') >= 15 then
      raise exception 'Çok fazla yeni hesap açıldı, bir saat sonra tekrar dene';
    end if;
    insert into public.register_log (ip_hash) values (h);
  end if;
  insert into public.accounts (key_hash, name) values (crypt(k, gen_salt('bf', 8)), n) returning * into a;
  insert into public.mail (account_id, title, body, gold, items)
  values (a.id, 'Hoş geldin!', 'Zenvex Online''a hoş geldin. Başlangıç hediyen ekte.', 250,
          '[{"id":"bandage","n":5},{"id":"food","n":3}]');
  return jsonb_build_object('key', k) || public._zx_profile(a);
end $$;
grant execute on function public.zx_register(text) to anon, authenticated;

-- ------------------------------------------------------------------ devlet üssü: oyunda olmayan hesapla uzaktan alınamaz
CREATE OR REPLACE FUNCTION public.zx_base_capture(p_id bigint, p_key text, p_server text, p_base integer)
 RETURNS jsonb
 LANGUAGE plpgsql
 SECURITY DEFINER
 SET search_path TO 'public'
AS $$
declare a public.accounts := public._zx_auth(p_id, p_key); b public.state_bases; lv int; old_name text; cname text;
begin
  -- yalnız o sunucuda gerçekten oyunda olan oyuncu üs alır
  if not exists (select 1 from public.sessions s where s.account_id = a.id and s.server = p_server and s.last_beat > now() - interval '90 seconds') then
    raise exception 'OTURUM|Bağlantı koptu, yeniden gir' using errcode = '28000';
  end if;
  if a.clan_id is null then raise exception 'Üs ele geçirmek için bir klanda olmalısın'; end if;
  if p_base is null or p_base < 0 or p_base > 49 then raise exception 'Geçersiz üs'; end if;
  select level into lv from public.characters where account_id = a.id and server = p_server;
  if coalesce(lv, 0) < 10 then raise exception 'Üs baskını için en az 10. seviye olmalısın'; end if;
  if exists (select 1 from public.base_captures where account_id = a.id and created_at > now() - interval '60 seconds') then
    raise exception 'Çok sık deniyorsun, biraz bekle';
  end if;
  perform public._zx_bases_tick(p_server);  -- eski sahibin tecrübesi/ödülü şimdiye kadar ödenir
  select * into b from public.state_bases where server = p_server and id = p_base for update;
  if b.owner_clan = a.clan_id then raise exception 'Bu üs zaten klanının'; end if;
  if b.captured_at is not null and b.captured_at > now() - interval '90 seconds' then
    raise exception 'Üs az önce el değiştirdi, biraz bekle';
  end if;
  select name into old_name from public.clans where id = b.owner_clan;
  select name into cname from public.clans where id = a.clan_id;
  update public.state_bases set owner_clan = a.clan_id, captured_at = now(), captured_by = a.id, xp_paid_until = now()
  where server = p_server and id = p_base;
  insert into public.base_captures (server, base, account_id, clan_id) values (p_server, p_base, a.id, a.clan_id);
  insert into public.clan_log (clan_id, text) values (a.clan_id, a.name || ' Devlet Üssü ' || (p_base + 1) || '''ü ele geçirdi');
  if b.owner_clan is not null then
    insert into public.clan_log (clan_id, text) values (b.owner_clan, 'Devlet Üssü ' || (p_base + 1) || ' kaybedildi: ' || coalesce(cname, '?') || ' aldı');
  end if;
  perform public._zx_log(a.id, 'base', 'Devlet Üssü ' || (p_base + 1) || ' ele geçirildi (' || coalesce(old_name, 'Devlet') || ' → ' || coalesce(cname, '?') || ')');
  return public._zx_bases_json(p_server);
end $$;

-- ------------------------------------------------------------------ yetkiler
revoke all on function public.zx_save(bigint, text, text, integer, text) from public, anon, authenticated;
revoke all on function public.zx_save2(bigint, text, text, integer, text, integer, bigint) from public, anon, authenticated;
-- iç işlevler (_zx_*) dışarıdan çağrılamaz
do $$ declare f record; begin
  for f in select p.oid::regprocedure as sig from pg_proc p join pg_namespace n on n.oid = p.pronamespace
           where n.nspname = 'public' and p.proname like '\_zx\_%' loop
    execute 'revoke all on function ' || f.sig || ' from public, anon, authenticated';
    if exists (select 1 from pg_roles where rolname = 'service_role') then execute 'grant execute on function ' || f.sig || ' to service_role'; end if;
  end loop;
end $$;

-- ====================================================================================================
-- 2026-12-24 · Clan Quests
-- ====================================================================================================
-- Haftalık klan görevleri ödül veriyor: ekranda yazan ödüller bugüne kadar dağıtılmıyordu.
-- Hedefe ulaşan klan o hafta her ödülü bir kez alır (clan_xp her değiştiğinde denetlenir).
create table if not exists public.clan_quest_paid (
  clan_id bigint not null references public.clans(id) on delete cascade,
  week date not null, quest smallint not null, at timestamptz not null default now(),
  primary key (clan_id, week, quest));
alter table public.clan_quest_paid enable row level security;

create or replace function public._zx_clan_quests_trg() returns trigger
language plpgsql security definer set search_path = public as $$
declare k bigint; x bigint; n bigint;
begin
  -- yalnız klan sürüyorsa (dağılan klanın eski satırları sayılmaz)
  if not exists (select 1 from public.clans where id = new.clan_id) then return null; end if;
  if (select count(*) from public.clan_quest_paid where clan_id = new.clan_id and week = new.week) >= 3 then return null; end if;
  select coalesce(sum(kills), 0), coalesce(sum(xp), 0), count(distinct account_id) into k, x, n
    from public.clan_xp where clan_id = new.clan_id and week = new.week;
  if k >= 1000 then
    insert into public.clan_quest_paid (clan_id, week, quest) values (new.clan_id, new.week, 1) on conflict do nothing;
    if found then
      insert into public.clan_log (clan_id, text) values (new.clan_id, 'Klan görevi bitti: 1000 zombi. Ödül: 5.000 Klan XP');
      perform public._zx_clan_add_xp(new.clan_id, null, 5000);
    end if;
  end if;
  if x >= 50000 then
    insert into public.clan_quest_paid (clan_id, week, quest) values (new.clan_id, new.week, 2) on conflict do nothing;
    if found then
      update public.clans set gold = gold + 2000 where id = new.clan_id;
      insert into public.clan_log (clan_id, text) values (new.clan_id, 'Klan görevi bitti: 50.000 XP. Depoya 2.000 altın geldi');
    end if;
  end if;
  if n >= 10 then
    insert into public.clan_quest_paid (clan_id, week, quest) values (new.clan_id, new.week, 3) on conflict do nothing;
    if found then
      insert into public.clan_depot (clan_id, item, n) values (new.clan_id, 'potion_heal', 5)
        on conflict (clan_id, item) do update set n = public.clan_depot.n + excluded.n;
      insert into public.clan_log (clan_id, text) values (new.clan_id, 'Klan görevi bitti: 10 aktif üye. Depoya 5 Can İksiri geldi');
    end if;
  end if;
  return null;
end $$;
revoke all on function public._zx_clan_quests_trg() from public, anon, authenticated;

drop trigger if exists zx_clan_quests on public.clan_xp;
create trigger zx_clan_quests after insert or update of xp, kills on public.clan_xp
  for each row execute function public._zx_clan_quests_trg();

-- ====================================================================================================
-- 2026-12-25 · Auth Ban
-- ====================================================================================================
-- Oturum denetimi yasaklı hesabı da reddeder. Canlı sunucuda hep böyleydi; depodaki sonraki bir göç bu satırları düşürmüştü.
-- Sunucu sıfırdan kurulursa (VPS'e taşınma) yasaklar çalışmaya devam etsin.
CREATE OR REPLACE FUNCTION public._zx_auth(p_id bigint, p_key text)
 RETURNS accounts
 LANGUAGE plpgsql
 SECURITY DEFINER
 SET search_path TO 'public', 'extensions'
AS $function$
declare a public.accounts;
begin
  select * into a from public.accounts where id = p_id;
  if a.id is null or a.key_hash <> crypt(p_key, a.key_hash) then
    raise exception 'Hesap kimliği veya anahtar hatalı' using errcode = '28000';
  end if;
  if a.deleted_at is not null then
    raise exception 'Bu hesap silindi' using errcode = '28000';
  end if;
  if a.banned_until is not null and a.banned_until > now() then
    raise exception 'BAN|%|%', to_char(a.banned_until at time zone 'Europe/Istanbul', 'DD.MM.YYYY HH24:MI'), a.ban_reason using errcode = '28000';
  end if;
  update public.accounts set last_seen = now() where id = p_id;
  return a;
end $function$
;
revoke all on function public._zx_auth(bigint, text) from public, anon, authenticated;
