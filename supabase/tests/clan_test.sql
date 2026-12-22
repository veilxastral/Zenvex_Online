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
