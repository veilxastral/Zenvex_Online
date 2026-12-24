# 34 — Çevrimdışı sürüm ve kalite turu (24 Aralık 2026)

İstek (Astral, 24 Aralık): çevrimiçi kısım kapansın, oyun önce tamamen çevrimdışı çalışsın; her şey hazır olunca VPS bağlanır.
Oyundaki her eşyanın kalitesi doğrulansın, animasyon ve efektler iyileştirilsin.

## Nasıl kuruldu

Tek anahtar: `backend.properties` içindeki `ONLINE`. `false` iken uygulama hiçbir ağ isteği göndermez, hesap ve internet istemez.

- **`game/Mode.kt`** — `Mode.online`: her ekran ve sistem yalnız buna bakar.
- **`game/LocalServer.kt`** — oyunun sunucuya sorduğu soruları (`zx_*`) telefonda yanıtlar. `Supa.rpcSync` çevrimdışıyken ağa değil
  buraya gider; bu yüzden posta, sezon bileti, etkinlik, araç siparişi, karakter kartı, devlet üsleri ve seviye ödülleri aynı
  ekranlarla çalışır. Kurallar SQL'deki asıllarıyla aynıdır.
- **`game/OfflineText.kt`** — klan, sohbet, takas gibi başka oyuncu isteyen cümlelerin tek oyunculu karşılıkları.
- **Kayıt** — `save_yerel.json` (yedeği `.bak`) ve `yerel.json`. Çevrimiçi kaydın önbelleği `save_n1.json` olarak ayrı durur,
  çevrimiçi hesap bilgisi (`account`) silinmez. İlk açılışta telefonda eski kayıt varsa çevrimdışı oyun oradan devam eder.

## Tek oyuncuda farklı çalışanlar

| Konu | Çevrimiçi | Çevrimdışı |
|---|---|---|
| Devlet üsleri | klan alır, ödül klan deposuna | sen alırsın; 15 dakikada bir ödül postana gelir, 4 ödülden sonra devlet üssü geri alır |
| Etkinlik ödülleri | sıralamaya göre | puan hedeflerine göre (5 basamak, aynı ödüller) |
| Takvim | 2027 tablosu | aynı takvim telefonun saatinden; 2028 ve sonrası aynı aylarla döner |
| Sohbet görevi (g7b) | var | atlanır |
| Menü açıkken dünya | sürer | durur |
| Arka plana alınca | 30 sn sonra bağlantı kopar | oyun durur, kaldığı yerden sürer |

## Kapalı olanlar (kod duruyor)

Hesap ve Google ile giriş, sohbet, arkadaşlar, klan, takas, sıralama, mağaza (gerçek para), destek kutusu, yönetici paneli, oyuncu kuralları.
Premium bilet ödülleri görünür ama kilitlidir.

## VPS bağlanınca

1. `ONLINE=true` ve yeni adresler `backend.properties`'e yazılır.
2. Oyuncu hesabıyla girer; çevrimiçi kayıt sunucudan gelir. Çevrimdışı kayıt telefonda durur, sunucuya kendiliğinden gitmez
   (cihazdaki kayıt değiştirilebildiği için sunucu kabul etmemeli). Taşınacaksa bunun kuralı o gün belirlenmeli.
3. Google girişi için yeni projenin istemci kimliği gerekir.
4. `tools/deneme` düzeni çevrimiçi denemeleri `ONLINE=true` ile sürdürür.

## Kalite turunda değişenler

- **Eşyalar:** 105 eşya tek tek denetlendi; liste `docs/35_ESYA_DENETIMI.md`. Çizim isteyenler `docs/30_GORSEL_LISTESI_2027.md` içinde, en zayıftan başlar.
- **Vuruş hissi:** vuruşta kısa duraksama, zombide itilme ve ezilme, silah geri tepmesi, kritikte büyüyen sayı. Ekran sarsıntısı kapalıysa çalışmaz.
- **Silah izi:** hızlı savuruşta iki kare arası düz çizgi yerine yay çizer.
- **Eşya kullanma:** on tüketim eşyasının her birinin kendi efekti ve sesi var; eşya bir an oyuncunun üstünde görünür.
- **Yerdeki eşya:** zıplayarak düşer, nadirlik rengiyle parlar; efsanevide ışık sütunu.
- **Menüler:** pencereler yaylanmadan büyüyerek açılır, telefonun "animasyonları kaldır" ayarına uyar.
- **Dünya:** varil, sokak lambası, pazar tezgâhı, dikey duvar, çiçekler, mantarlar ve helikopter pisti oyunun kendi çizimlerinden yenilendi.
- **Zeminler:** 15 zemin dokusu kendi parçalarından yeniden dizildi; leke ve çatlaklar artık ızgara gibi sıralanmıyor.
- **Denge:** onarım bedeli yarıya indi. Aynı oyuncunun aynı oyununda 42. seviyedeki altın 5.016 iken 43.707 oldu.
- **0.5.22:** ad penceresinde Başla düğmesi klavyenin altında kalmıyor; lobi portresi seçili karakterle aynı; patlama, ganimet parıltısı ve portre arada soluk çizilmiyor.

## Denenen ve denenmeyen

- Ekransız beş oyuncu (1, 1, 20, 30 ve 40. seviyeden başlayarak) takılmadan oynadı.
- Android 9 ve Android 15 emülatöründe, uçak kipinde: ilk açılış, ad, oyun, lobiye dönüp girme, öldürüp yeniden açma.
- Yayın sayfasındaki APK'nın kendisi `yayin.yml` ile aynı yoldan oynatılır; her adımda ekranın gerçekten geldiği denetlenir.
- Denenmeyen: gerçek telefon (dokunma hissi, ses, ısınma, akıcılık). Yeni sesler ölçüldü, dinlenmedi.
