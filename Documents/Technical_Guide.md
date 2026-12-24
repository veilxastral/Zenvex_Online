# Teknik rehber

## Yapı

| Klasör | İçerik |
|---|---|
| `Android/Main/Kotlin` | uygulama: ekranlar (Compose), oyun görünümü (`Game_View.kt`), telefondaki sunucu (`Session.kt`, LocalServer) |
| `Android/Main/Assets` | görsel, ses, müzik, 3B model, dil ve yasal metin dosyaları |
| `Android/Debug`, `Android/Release` | deneme oyuncusu yalnız hata ayıklama sürümünde bulunur |
| `Android/Test` | kural ve ekran görüntüsü testleri (emülatörsüz) |
| `Rust/Core` | oyun kuralları: dünya, savaş, eşya, görev, araç, üs, sezon |
| `Rust/Models` | 3B karakter, silah ve araç çizicisi |
| `Rust/Bridge` | Kotlin ile Rust arasındaki köprü (`libzenvex.so`) |
| `Rust/Server` | çevrimiçi oyunun canlı sunucusu |
| `Database` | veritabanı şeması, testleri ve sunucu işlevleri |
| `Tools` | dil, çizim, emülatör, yerel arka uç ve sunucu kurulum araçları |

**Dosya adları:** her kelime büyük harfle başlar, kelimeler `_` ile ayrılır, kısaltma yoktur. Adını aracın belirlediği dosyalar değişmez:
Android kaynakları (küçük harf zorunlu), `AndroidManifest.xml`, Gradle ve Cargo dosyaları, `.github`, `.gitignore`.
Kod bir görseli kısa anahtarıyla ister (`btn_roll`); `Models.kt` içindeki `AssetName` bunu dosya adına çevirir (`Button_Roll`).

**Kayıt:** `save_yerel.json` (yedeği `.bak`) ve `yerel.json`. Çevrimiçi kaydın önbelleği `save_n1.json` olarak ayrı durur. Bu adlar
telefonlardaki kayıtlar silinmesin diye değiştirilmez.

## Desteklenen cihazlar

Android 7.0 (API 24) ile Android 17 (API 37); 64 ve 32 bit telefonlar (`arm64-v8a`, `armeabi-v7a`), 64 ve 32 bit emülatörler (`x86_64`, `x86`).
Yerel kütüphane 16 KB bellek sayfalı cihazlarda da çalışır. Android 7 için `java.time` uygulamayla birlikte gelir.

## Derleme ve testler

Her şey GitHub Actions'ta çalışır; bilgisayar gerekmez.

| İş akışı | Ne yapar |
|---|---|
| `Game.yml` | Rust testleri ve clippy, veritabanı testleri, ekran görüntüsü testleri, APK derlemesi, Android 7-17 emülatörlerinde oynama. `main` dalında hepsi geçerse APK yayın sayfasına konur |
| `Server.yml` | oyun sunucusunu derler ve paketler; her gece süresi dolan verileri siler |

Emülatör görüntüleri `Shots_...` dallarına konur; her dalda `Report.txt` turun özetidir.

Elle:

```bash
cd Rust && cargo test --workspace --features zenvex_core/oyuncu
cd Rust && cargo build -p zenvex_jni --release && ZX_DUMP_UI=../Android/build/Samples cargo test -p zenvex_core dump_ui_samples
cd Android && gradle recordPaparazziDebug -x cargoBuild
cd Android && gradle assembleRelease
python3 Tools/Local_Backend.py test
```

**Dil:** Türkçe metin anahtardır. `python3 Tools/Languages.py` kataloğu yeniler ve dil başına eksikleri yazar; eksik çeviri testi düşürür.
**Çizim:** `python3 Tools/Art_Import.py` yeni çizimi doğru dosyaya koyar. Liste: `Documents/Art_List.md`.

## Sürüm ve imza

Sürüm adı `0.6.<çalışma no>`, sürüm kodu `2000 + çalışma no`. İmza anahtarı ve şifresi depoda **tutulmaz**. Test sürümleri derleme sırasında
üretilip önbellekte saklanan bir anahtarla imzalanır. Mağaza sürümü için GitHub → Settings → Secrets → Actions altına `STORE_KEYSTORE_B64`,
`STORE_PASSWORD`, `STORE_KEY_ALIAS`, `STORE_KEY_PASSWORD` girilir. Uygulama yalnız kendi derlemesinin imzasını kabul eder; Play Uygulama
İmzalama açılınca Google'ın parmak izi `PLAY_CERT_SHA256` değişkenine yazılır.

Mağazadan önce: gizlilik ve şartlar bağlantısı, veri güvenliği formu, içerik derecelendirmesi, elmas ve bilet ürünleri, kapalı test (12 kişi, 14 gün).

## Çevrimiçi kısım

Tek anahtar `Backend.properties` içindeki `ONLINE`. `false` iken uygulama hiçbir ağ isteği göndermez; sunucunun yanıtladığı soruları
telefondaki LocalServer aynı kurallarla yanıtlar. Adresler de yalnız bu dosyadadır.

**Veritabanı.** `Database/Schema.sql` boş bir PostgreSQL'e baştan sona kurulur. Tablolara doğrudan erişim kapalıdır; uygulama yalnız `zx_*`
işlevlerini çağırır. Sunucu işlevleri `Database/Functions` içindedir: ödeme doğrulama, Google ile giriş, yasal sayfalar, destek.
Supabase'e yüklerken adları `zx-billing`, `zx-google`, `zx-legal`, `zx-support` olmalıdır.

**Oyun sunucusu.** Konum, zombi, vuruş, sohbet ve takas mesajlarını dağıtır. Oda, bölge başınadır; mesajlar yalnız yakındakilere gider.
Kimlik, oturum sırrıyla imzalı zaman damgasıyla doğrulanır. 100 botluk yük testinde ortalama gecikme 7 ms, bellek 21 MB.

**VPS'e geçiş**

1. Alan adı ve portlar seçilir (öneri: `127.0.0.1:7787` ve `127.0.0.1:7788`, dışarıya yalnız 443). Sunucudaki öteki projelerle çakışmamalı.
2. Actions → Server → Artifacts içinden paket indirilir, sunucuda açılır, `sudo ./Server_Setup.sh install` çalıştırılır. Dolu porta kurmaz,
   nginx varsa ona yalnız kendi dosyasını ekler. Güncelleme: `sudo ./Server_Setup.sh update`.
3. Betiğin yazdığı `wss://` adresi `app_config` tablosundaki `game_server` satırına yazılır. Boşaltılırsa oyun eski yola döner.
4. Veritabanı da taşınacaksa: PostgreSQL 17 + PostgREST, `pg_dump` ile veri, sırların elle girilmesi, `Backend.properties` ve yeni sürüm.
5. `ONLINE=true` yapılır. Google ile giriş için yeni Google projesinin istemci kimliği ve imzaların SHA-1 değerleri gerekir.
6. Telefondaki çevrimdışı kayıt sunucuya kendiliğinden gitmez, çünkü telefonda değiştirilebilir. Taşınacaksa kuralı o gün belirlenir.

## Hukuk (Türkiye)

Hukuki görüş değildir; mağazadan önce bir avukat okumalıdır. Metinlerin tek kaynağı `Android/Main/Assets/Legal_Texts.json`; boş künye alanları
sayfalarda gizlenir. Metin değişince `version` artırılır, oyuncular yeniden onaylar.

- Ücretli satıştan önce künye tamamlanır (ad, adres, e-posta, telefon, KEP, MERSİS ya da vergi no, sunucu sağlayıcısı).
- Yurt dışına veri aktarımı için standart sözleşme imzalanır ve 5 iş günü içinde kuruma bildirilir (KVKK m.9).
- VERBİS ve ETBİS kaydı gerekip gerekmediğine bakılır.
- Şikâyetler 24 saat, telif bildirimleri 3 gün, KVKK başvuruları 30 gün içinde yanıtlanır.
- Süresi dolan veriler her gece silinir (`zx_retention_purge`).
