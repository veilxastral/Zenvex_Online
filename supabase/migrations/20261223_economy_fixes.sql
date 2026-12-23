-- Ekonomi açıkları (22 Aralık incelemesi)
--  1. zx_save / zx_save2 imzasız ve sınırsızdı, herkese açıktı → yalnız sunucu içinden çağrılır.
--  2. zx_save3 payları kayıt başınaydı: art arda kayıtla sınırsız altın/elmas/seviye → zamanla dolan tek pay (save_ledger);
--     ödül satırları (grants) bir kez sayılır; yeni karakterin ilk kaydı da denetlenir.
--  3. Klan deposu yatırılan eşyanın var olduğuna bakmıyordu → zx_clan_deposit2 (imzalı kayıt, takas emanetiyle aynı denetim).
--  4. Takasta aynı eşya iki satırda teklif edilince bir kez sayılıyordu; kayıt reddedilse de teklif kilitleniyordu.
--  5. Elmas Sandığı ve kart açma, son kayıttaki bakiyeye bakıyordu: aynı elmas/altınla art arda açılabiliyordu.
--  6. Yeni hesap açmada hız sınırı yoktu.
--  7. Devlet üssü oyuna girmeden de alınabiliyordu.

-- ------------------------------------------------------------------ eşya tablosu (rust/zenvex_core/src/data.rs ITEMS sırası; sql_items_match testi denetler)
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
