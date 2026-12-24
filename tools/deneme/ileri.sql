-- Yalnız deneme veritabanı: takvimi 23 gün öne alır (2. sezon ve ilk etkinlik şimdi oynanır)
update public.seasons set starts_at = starts_at - interval '23 days', ends_at = ends_at - interval '23 days';
update public.events set starts_at = starts_at - interval '23 days', ends_at = ends_at - interval '23 days';
select public._zx_calendar_tick();
