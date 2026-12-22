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
