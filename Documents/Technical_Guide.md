# Teknik rehber

## Yapı

| Klasör | İçerik |
|---|---|
| `Android/Main/Kotlin` | uygulama: ekranlar (Compose), oyun görünümü (`Game_View.kt`), telefondaki sunucu (`Session.kt`, LocalServer) |
| `Android/Main/Assets` | görsel, ses, müzik, dil ve yasal metin dosyaları |
| `Rust/Core` | oyun kuralları: dünya, savaş, eşya, görev, araç, üs, sezon |
| `Rust/Bridge` | Kotlin ile Rust arasındaki köprü (`libzenvex.so`) |
| `Rust/Server` | çevrimiçi oyunun canlı sunucusu |
| `Database` | veritabanı şeması ve yasal sayfa |
| `Tools` | dil, çizim, emülatör ve sunucu kurulum araçları |

**Dosya adları:** her kelime büyük harfle başlar, kelimeler `_` ile ayrılır, kısaltma yoktur. Adını aracın belirlediği dosyalar değişmez:
Android kaynakları (küçük harf zorunlu), `AndroidManifest.xml`, Gradle ve Cargo dosyaları, `.github`, `.gitignore`.
Kod bir görseli kısa anahtarıyla ister (`btn_roll`); `Art.kt` içindeki `AssetName` bunu dosya adına çevirir (`Button_Roll`).

**Kayıt:** `save_yerel.json` (yedeği `.bak`) ve `yerel.json`. Çevrimiçi kaydın önbelleği `save_n1.json` olarak ayrı durur. Bu adlar
telefonlardaki kayıtlar silinmesin diye değiştirilmez.

## Desteklenen cihazlar

Android 7.0 (API 24) ile Android 17 (API 37); 64 ve 32 bit telefonlar (`arm64-v8a`, `armeabi-v7a`), 64 ve 32 bit emülatörler (`x86_64`, `x86`).
Yerel kütüphane 16 KB bellek sayfalı cihazlarda da çalışır. Android 7 için `java.time` uygulamayla birlikte gelir.

## Kahraman çizimleri

`Assets/Figures`: her kahramanın gövde kareleri (5 yön, batı aynadır), silahlar, kanatlar ve araçlar; `Figures.bin` kare yerlerini, el noktasını ve silah
açısını tutar. Silah ayrı çizimdir, ele kodla oturur (`Art.kt`, `Figures`).

## Açılış filmi ve sesler

`Assets/Film`: her sahnenin arkası (`_Back`), kişileri (`_Cast`) ve derinlik haritası (`_Depth`), ortam sesleri ve müzik. `Rust/Render/Film.txt` kişilerin yerini, ışıkları
ve havayı; `Rust/Core/Scenes.txt` çekimleri, kesmeleri, sesi ve replikleri yazar. `Assets/Voices/<dil>.pack`: o dilin altyazıları, ses dosyaları ve ağız hareketi.
Replik listesi `Rust/Core/Voices.txt` içindedir; yeni bir replik oraya ve bütün dil paketlerine eklenir.

Sesler yapay zekâyla üretildi, hiçbiri gerçek bir kişinin sesi değildir. Kullanılan açık modeller ve izinleri (hepsi satılan oyunda kullanıma izin verir):

| Model | İzin | Diller |
|---|---|---|
| [VoxCPM2](https://huggingface.co/openbmb/VoxCPM2) | Apache-2.0 | tr en es pt ru de fr it id ar zh ja ko hi pl vi th nl yue sv da no fi el he ms tl sw my km lo |
| [ZONOS3-Mini](https://huggingface.co/Zyphra/ZONOS3-Mini) | Apache-2.0 | ta te mr gu kn ml pa or ka |
| [Pokka 1.1](https://huggingface.co/bgub/pokka) | Apache-2.0 | fa uk ur bn cs |
| [Supertonic 3](https://huggingface.co/Supertone/supertonic-3) | OpenRAIL | ro hu hr sk bg |

Her kayıt konuşma tanıma modeliyle geri yazdırılıp metniyle karşılaştırıldı; anadili olan bir dinleyici henüz dinlemedi.

Gölgelendiricide dizi yalnız sabit sayıyla okunur (`lamp[2]`): döngü sayacıyla okumak, dalın içindeyken bazı sürücüleri çökertir. Perde simsiyahken dünya çizilmez.

Oyunculuk `Rust/Render/Acting.rs` içindedir. `Film.txt` satırları: `face` ağız, göz ve kaşın çizimdeki yeri; `head` başın dönme kutusu; `hair` saç ya da kumaş şeridi (kök, uç, yarı en, gevşeklik); `mood` sakin yüz; `key` zaman çizelgesi (`an:değer`, `<` hızlanarak, `>` yavaşlayarak; `@` kamera); `shine` parlayan göz; `hit` anlık olay (patlama, kıvılcım, mermi izi, füze, jet, gölge, cam, mercek çatlağı, sarsıntı, esinti); `wind` rüzgâr. `doll` patlamada savrulan beden: 14 eklemin yeri (baş, iki omuz, bel, iki kalça, dirsek ve el, diz ve ayak), patlama ona itiş verir, gerisini yerçekimi ve zemin hesaplar. Sonraki sayılar zeminin çizgisi ve iki kolun omuz, dirsek ve eldeki yarı enidir. Beden beş parçada çizilir (iki bacak, gövde, iki kol); parçalar eklemde üst üste biner, kenarları yumuşaktır. Anlar `Scenes.txt` saatiyledir.

Ağız izi her dilin paketinde durur: saniyede 25 kare, karede 5 rakam (açıklık, gerilme, dudakların kapanması, dişin dudağa değmesi, vurgu). Kayıttaki harflerin anından bir kez hesaplandı.

## Bölgeler

`Rust/Core/Region.rs` elle kurulan bölgenin çizelgeleridir: akarsu, köprü, yol, koru ve köşeler. Bir köşeyi taşımak bir satırı değiştirmektir; kenardaki sık orman, zemin ve
serpiştirme buradan türer. Zemin parçaları oyunun kilidini beklemeden, zeminin kopyasından (`ground::Land`) çizilir.

## Derleme

Her şey GitHub Actions'ta çalışır (`Game.yml`); bilgisayar gerekmez. Yalnız **release** derlemesi vardır; oyunda deneme kipi, bot ya da hata ayıklama kodu yoktur.

1. Rust çekirdeği, köprü ve sunucu sıfır uyarıyla derlenir; `Schema.sql` boş bir PostgreSQL'e kurulur.
2. APK derlenir, `.p12` ile imzalanır; imzanın V2 ve V3 olduğu, içine bulut hizmeti ve 3D dosya girmediği denetlenir.
3. **Aynı APK** Android 7-17 emülatörlerinde uçak kipinde dışarıdan oynanır (`Tools/Emulator.py`): ilk açılış, oyun, arka plan, kapatıp açma, bütün pencereler.
4. `main` dalında hepsi geçerse APK yayın sayfasına konur. Görüntüler `Shots` dalındadır; her klasörde `Report.txt` özettir.

**Dil:** Türkçe metin anahtardır. `python3 Tools/Languages.py` kataloğu yeniler ve dil başına eksikleri yazar.
**Çizim:** `python3 Tools/Art_Import.py` yeni çizimi doğru dosyaya koyar. Liste: `Documents/Art_List.md`.

## Sürüm ve imza

Sürüm adı `0.7.<çalışma no>`, sürüm kodu `2000 + çalışma no`. İmza anahtarı ve şifresi depoda **tutulmaz**; GitHub → Settings → Secrets → Actions altında iki
gizli değerdir:

| Gizli değer | İçeriği |
|---|---|
| `KEYSTORE_BASE64` | `Zenvex_Online.p12` dosyasının Base64 hâli |
| `KEYSTORE_PASSWORD` | dosyanın şifresi (anahtar şifresi de aynıdır) |

Anahtar: PKCS12, takma ad `zenvex`, RSA 4096, 2051'e kadar geçerli, `CN=Eaquel, O=Eaquel_Studios, C=TR`. İmza V2 ve V3'tür. **Dosyanın ve şifrenin yedeğini sakla:**
kaybolursa hiçbir telefon güncelleme alamaz. Uygulama yalnız bu anahtarla imzalandıysa çevrimiçi özellikleri açar.

Mağazadan önce: gizlilik ve şartlar bağlantısı, veri güvenliği formu, içerik derecelendirmesi, elmas ve bilet ürünleri, kapalı test (12 kişi, 14 gün).

## Çevrimiçi kısım

Tek anahtar `Backend.properties` içindeki `ONLINE`. `false` iken uygulama hiçbir ağ isteği göndermez; sunucunun yanıtladığı soruları
telefondaki LocalServer aynı kurallarla yanıtlar. Adresler de yalnız bu dosyadadır.

**Veritabanı.** `Database/Schema.sql` boş bir PostgreSQL'e baştan sona kurulur. Tablolara doğrudan erişim kapalıdır; uygulama yalnız `zx_*`
işlevlerini çağırır. Destek fotoğrafı ve ödeme doğrulaması için sunucuda birer uç gerekir; yasal sayfanın kaynağı `Database/Legal.ts`.

**Oyun sunucusu.** Konum, zombi, vuruş, sohbet ve takas mesajlarını dağıtır. Oda, bölge başınadır; mesajlar yalnız yakındakilere gider.
Kimlik, oturum sırrıyla imzalı zaman damgasıyla doğrulanır. 100 botluk yük testinde ortalama gecikme 7 ms, bellek 21 MB.

**VPS'e geçiş**

1. Alan adı ve portlar seçilir (öneri: `127.0.0.1:7787` ve `127.0.0.1:7788`, dışarıya yalnız 443). Sunucudaki öteki projelerle çakışmamalı.
2. `Rust/Server` sunucunun işlemcisi için derlenir, `Backend.properties` ve `Server_Setup.sh` ile aynı klasöre konur, `sudo ./Server_Setup.sh install` çalıştırılır. Dolu porta kurmaz,
   nginx varsa ona yalnız kendi dosyasını ekler. Güncelleme: `sudo ./Server_Setup.sh update`.
3. Betiğin yazdığı `wss://` adresi `app_config` tablosundaki `game_server` satırına yazılır. Boşaltılırsa oyun eski yola döner.
4. Veritabanı da taşınacaksa: PostgreSQL 18 + PostgREST, `pg_dump` ile veri, sırların elle girilmesi, `Backend.properties` ve yeni sürüm.
5. `ONLINE=true` yapılır.
6. Telefondaki çevrimdışı kayıt sunucuya kendiliğinden gitmez, çünkü telefonda değiştirilebilir. Taşınacaksa kuralı o gün belirlenir.

## Hukuk (Türkiye)

Hukuki görüş değildir; mağazadan önce bir avukat okumalıdır. Metinlerin tek kaynağı `Android/Main/Assets/Legal_Texts.json`; boş künye alanları
sayfalarda gizlenir. Metin değişince `version` artırılır, oyuncular yeniden onaylar.

- Ücretli satıştan önce künye tamamlanır (ad, adres, e-posta, telefon, KEP, MERSİS ya da vergi no, sunucu sağlayıcısı).
- Yurt dışına veri aktarımı için standart sözleşme imzalanır ve 5 iş günü içinde kuruma bildirilir (KVKK m.9).
- VERBİS ve ETBİS kaydı gerekip gerekmediğine bakılır.
- Şikâyetler 24 saat, telif bildirimleri 3 gün, KVKK başvuruları 30 gün içinde yanıtlanır.
- Süresi dolan veriler her gece silinir (`zx_retention_purge`).
