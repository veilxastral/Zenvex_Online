# 32. Mimari ve ekran denetimi (Aralık 2026)

## Mimari

| Katman | Dil | Yer | Nasıl denendi |
|---|---|---|---|
| Oyun çekirdeği (dünya, dövüş, eşya, sezon) | Rust | `rust/zenvex_core` | Birim testleri, clippy (GitHub: Testler / rust) |
| 3B çizici ve Android köprüsü | Rust | `rust/zenvex_r3d`, `rust/zenvex_jni` | Oyun sahnesi görüntüleri, 25 köprü işlevi karşılıklı |
| Arayüz, ses, ağ | Kotlin (Compose) | `android/app` | Ekran görüntüsü testleri ve emülatör turu |
| Hesap, kayıt, klan, takas, mağaza | SQL (Supabase) | `supabase/migrations` | Boş veritabanında baştan kurulum ve sunucu kuralı denemeleri |
| Kendi oyun sunucusu (hazır, kapalı) | Rust | `rust/zenvex_server`, `deploy/` | Derleme ve testler (x64, arm64) |

Oyundaki 105 sunucu çağrısının hepsinin sunucuda karşılığı ve izni var; 67 çekirdek komutu ve 18 ekran verisi iki tarafta eşleşiyor. Sunucu adresleri tek yerde: `backend.properties`. Taşıma adımları: `docs/teknik/SUNUCU_TASIMA.md`.

## Ekranlar

Her derlemede iki tür görüntü alınır ve ayrı dallara konur; telefondan GitHub'da açılıp bakılabilir:

| Dal | İçerik |
|---|---|
| `ekranlar-arayuz` | Bütün arayüz ekranları, hazır örnek verilerle |
| `ekranlar-sahne` | Kamp, bölgeler, üs, liman, araç, inşa, haritalar |
| `ekranlar-yaratik` | Bölge yaratıkları, Titan, etkinlik silahları |
| `ekranlar-efekt` | Kahramanlar, araçlar ve efektler |
| `ekranlar-dovus` | Silah ve alet animasyonları kare kare |
| `ekranlar-oynanis` | Kısa oynanış dizileri: sürü, roket, kovalamaca, Titan, buz |
| `ekranlar-api28` | Android 9 emülatöründe gerçek oyun turu, Türkçe |
| `ekranlar-api35` | Android 15 emülatöründe gerçek oyun turu, İngilizce |

Emülatör turu canlı sunucuya bağlanmaz; ekranlardaki oyuncular uydurmadır (`tools/demo/canned.sql`).

Kapsam:

- **Giriş:** açılış, yükleme, lobi, hesap açma, bağlantı yok, bakım, yasak, ilk açılış bilgilendirmesi
- **Oyun içi:** oyun ekranı, menü, sohbet (4 sekme), harita, büyücü haritası, çanta, sandık, üretim, yetenek ağacı, görevler, karakterler, köpek, garaj, tüccar, takas (5 durum), ölüm
- **Topluluk:** klan (6 sekme ve klansız), sıralama, profil, arkadaşlar, posta, bildirim izni
- **Sezon ve etkinlik:** 12 sezon bileti, haftalık ve sezonluk görevler, etkinlik ekranı, sıradaki etkinlik sayacı
- **Mağaza ve hukuk:** 5 mağaza sekmesi, satın alma onayı, satın almalarım, verilerim, yasal metinler, ayarların 8 sekmesi
- **Yönetici:** genel bakış, posta, dünya
- **Diller:** Almanca, Rusça ve Arapça örnek ekranlar; 10 dilde eksik metin testi

Elmas Sandığı ekranı kodda durur ama oyunda bilerek kapalıdır ("Çok Yakında").
