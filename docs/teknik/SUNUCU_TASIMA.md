# Sunucu Taşıma

Arka uç adresleri tek yerde durur: depo kökündeki `backend.properties`. Uygulama, oyun sunucusu paketi ve zamanlanmış
işler adresi oradan alır. Kodda başka sabit adres yoktur.

## Bugün ne nerede

| Parça | Bugün | Taşınınca değişen |
|-|-|-|
| Hesap, kayıt, klan, posta, mağaza, sezon | Supabase (`SB_URL`) | `backend.properties` + yeni uygulama sürümü |
| Canlı oyun (konum, zombi, vuruş) | Supabase Realtime | `app_config.game_server.url` (uygulama güncellemesi gerekmez) |
| Hukuk sayfaları | `zx-legal` işlevi | `LEGAL_URL` |
| Google ile giriş | Google Cloud istemcisi | Değişmez; imza anahtarı değişirse yeni SHA-1 eklenir |
| Ödeme doğrulama | `zx-billing` işlevi | Yeni sunucuya `GOOGLE_PLAY_SA` sırrı girilir |

## A. Yalnız oyun sunucusunu VPS'e almak (önerilen ilk adım)

Supabase kalır, canlı oyun VPS'e geçer. Mesaj sınırı kalkar, hile denetimi güçlenir.

1. Kullanılacak alan adı ve portlar seçilir (öneri: `127.0.0.1:7787` ve `127.0.0.1:7788`, dışarıya yalnız 443).
2. `docs/teknik/OYUN_SUNUCUSU.md` adımlarıyla kurulur.
3. `app_config` içindeki `game_server` adresi yazılır. Oyuncular bir sonraki girişte geçer.
4. Geri dönmek için adres boşaltılır; istemciler Realtime'a döner.

## B. Her şeyi VPS'e almak

1. **Kurulum:** VPS'e Supabase'in Docker sürümü ya da PostgreSQL 17 + PostgREST + zx-* işlevleri. 4 GB bellek yeter.
2. **Veri:** bakım kipi açılır (`app_config`), `pg_dump` ile `public` ve `storage` şeması alınır, yeni sunucuya yüklenir.
   `supabase/tests/run.sh` yeni PostgreSQL sürümünde göçlerin çalıştığını önceden gösterir.
3. **Sırlar:** servis anahtarı, `GOOGLE_PLAY_SA` ve işlev sırları elle girilir. Hiçbiri depoda durmaz.
4. **Uygulama:** `backend.properties` yeni adres ve yeni anon anahtarla güncellenir, yeni sürüm yayınlanır.
5. **Geçiş dönemi:** eski sürümler eski adrese bağlanır. Eski sunucuda bakım kipi açık bırakılır, mağaza güncellemesine yönlendirilir.
6. **Yedek:** günlük `pg_dump` başka bir makineye kopyalanır.

Taşımadan önce kontrol: `backend.properties` güncel mi, eski adres kodda geçmiyor mu (`git grep supabase.co`), sertifika geçerli mi.
