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
