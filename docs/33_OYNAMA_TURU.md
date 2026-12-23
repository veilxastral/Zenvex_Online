# 33. Baştan sona oynama turu (23 Aralık 2026)

Oyun, canlı sunucuya bağlanmadan oynandı: veritabanı, arka uç ve oyun sunucusu çalışma makinesinde kuruldu, oyuncular deneme hesabıydı.

## Nasıl oynandı

| Düzen | Ne yapar | Nerede |
|---|---|---|
| Ekransız oyuncu | Oyun çekirdeğini oyuncu gibi oynar: görev, avlanma, üretim, alışveriş, onarım, asker, Titan | `rust/zenvex_core/src/oyuncu.rs`, iş akışı `oyna_cekirdek.yml` |
| Tek oyuncu, emülatör | Gerçek uygulamada ilk açılış, hesap, bütün pencereler, oynama, çıkıp girme, internet kesilmesi, arka plan, 6 bölge ve araçlar (Türkçe ve İngilizce) | `android/app/src/debug/.../Deneme.kt`, iş akışı `oyna.yml` |
| İki oyuncu, iki emülatör | Birbirini görme, takas, birlikte avlanma, oyuncu savaşı, klan kurma ve davet, sohbet | aynı |

Hızlandırma: 1. seviyeden başlayan ekransız oyunların yanında 20, 30 ve 40. seviyeden başlayanlar da var. Emülatörde üst bölgeler 40, oyuncu savaşı 30. seviyeye hazırlanmış kayıtla oynandı.

## Düzeltilenler

**Dövüş ve ilerleme**
- Tabanca, tüfek ve roket üs askerlerine ve PvP bölgesindeki düşman oyunculara işlemiyordu, mermiler içlerinden geçiyordu.
- Asker görevi bitirilemiyordu; görev bölgeleri ve seviyeleri uyuşmayan dört görev vardı.
- Uzi ve AK-47 birkaç dakikada kırılıyordu; en pahalı iki silah zayıf kalıyordu.
- Satış, altın görevine sayılmıyordu; görev ödülüyle seviye atlayınca kutlama ve can dolumu yoktu.
- Günlük görevler oyun açıkken gece yarısı yenilenmiyordu.
- Oyuncu iki engel arasında ya da kapalı bir köşede sıkışıp kalabiliyordu; düşen eşya engelin içinde kalıp alınamıyordu.
- Konuşma, alışveriş ve tezgâh mesafeleri birbirini tutmuyordu.

**Takas ve çevrimiçi**
- İsteği reddedilen oyuncu sonsuza dek bekliyordu. Bekleme, ret, vazgeçme, meşgul ve açılamama artık iki tarafa da bildiriliyor.
- Arka plandan dönünce internet varken "Bağlantı Yok" ekranı açılabiliyordu.

**Ekran**
- Telefonun durum ve gezinme çubukları, arka plandan dönünce oyunun üstünde kalıyordu.
- Araç canı ve yakıtı sol üstteki tuşların altında kalıyordu; araç tuşu arabada da motosiklet gösteriyordu.
- Klavye, yeni hesabın anahtarını örtüyordu.
- Oyun alanındaki bazı yazılar ve görev ödülü iletileri öteki dillerde Türkçe kalıyordu; yüzde ve binlik ayracı dile göre yazılmıyordu.
- Açılış sahnesinde sokak ilk karelerde düz turuncuydu.

**Bellek**
- Oyundan her çıkışta zemin işçisi ve çizilmiş zemin parçaları bellekte kalıyordu.

Her düzeltmenin denemesi `rust/zenvex_core/src/oyun_testleri.rs`, `I18nTest.kt` ya da oynama düzeninin içindedir.

## Sonuç

Son emülatör turları (Türkçe, İngilizce, iki oyuncu) hatasız bitti. Ekransız beş oyunun hiçbiri takılmadı; hikâyenin 24 görevi Titan dahil tamamlandı.

| Ölçüm (emülatör) | Önce | Sonra |
|---|---|---|
| Oyundan 7-8 kez çıkıp girince iş parçacığı | 36 → 44 | 35 → 35 |
| Altı bölge gezince yerel bellek | 306 → 361 MB | 332 → 341 MB |
| Kare başına işlemci (oyun iş parçacığı) | ölçülmüyordu | ortanca 1,5-2 ms, %99'u 7 ms altında |

Emülatörün ekran kartı yazılımla çalıştığı için saniyedeki kare sayısı (7-8) telefonu göstermez. Gerçek telefonda akıcılık, ısınma, pil ve ses denenmedi.

## Kalanlar

- Gerçek telefonda deneme.
- Google ile giriş ve satın alma: ikisi de mağaza/Google tarafındaki ayarlara bağlı, burada denenmedi.
- Tekrar ettiği belli olan 4 zemin dokusu: istemleri `docs/30_GORSEL_LISTESI_2027.md` bölüm 8'de.
- 30. seviyeden sonra bir seviye saatler sürüyor ve onarım kazancın çoğunu alıyor; tasarım tercihi olduğu için değiştirilmedi.
