-- Yalnız deneme veritabanı: oyun sunucusu adresi (emülatörden bilgisayara 10.0.2.2)
update public.app_config set value = '{"url": "ws://10.0.2.2:7790"}'::jsonb where key = 'game_server';
