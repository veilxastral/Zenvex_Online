# Oyun rehberi

Telefonda iki joystickle oynanan, üstten bakışlı bir zombi hayatta kalma oyunu. Zombi avla, kaynak topla, silah ve araç üret, köpek
sahiplen, göl kıyısında balık tut, kampını büyüt, hikâyeyi sonuna kadar oyna. Oyun şimdilik tamamen internetsizdir; sunucu bağlanınca hesap, klan, takas ve sohbet açılır.

## Dünya

Sekiz bölge vardır: üs, orman, şehir, yanık bölge, çöl, bataklık, liman ve cephe hattı. Bölgeler arasında yalnız Büyücü Aldric'in kapılarıyla
geçilir. Şehrin kapısı 10. seviyede açılır. Kampta görevci Yaşlı Silas, doktor Elena, tamirci Viktor ve köpek eğitmeni Jack bekler;
tüccar Marco kamyonetiyle dolaşır. Her 15 dakikada bir rastgele bir bölgeye Titan gelir.

Doğa gerçek saate bağlıdır: gece, gündüz, ay, yağmur, fırtına, sis, kar ve dört mevsim. Mevsim her pazartesi değişir; ağaçlar,
zemin, göl ve balıklar ona uyar.

## Hikâye, kamp ve sonrası

- **Hikâye:** yedi perde, yedi patron, iki son. Biten sahneler Hikâye Defteri'nden yeniden izlenir. Kael, Lyra, Vex ve Morvath'ın
  kendi beşer bölümü vardır.
- **Kamp:** on kademe; her kademe yeni yapı ve kolaylık açar.
- **Balıkçılık:** 8 su, 48 tür, 5 olta; albüm ve yemekler.
- **Derin Kök:** kat kat inen, her inişte değişen zindan. Hikâye bitince **Titan Baskını** da açılır, ilk zafer ödülü her hafta yenilenir.
- **Kaplamalar:** Kahraman ekranı > Görünüm. Fiyat açıktır, yalnız görünüştür.

## İlerleme

En yüksek seviye 50'dir. Her seviye yetenek puanı verir; yetenek ağacı bütün karakterlerde ortaktır. Karakterlerin ayrıca kendi seviyeleri
(1-10) vardır. Kuşanılan eşya yıpranır, onarımı altınla yapılır.

## Sezonlar ve etkinlikler

Sezon ve etkinlikler kendiliğinden başlar ve biter. Kaynak: `Rust/Core/Story.rs` ve `Database/Schema.sql`. Saatler Türkiye saatidir.
Çevrimdışı sürümde aynı takvim telefonun saatinden işler, 2028 ve sonrasında aynı aylarla döner.

### Sezonlar

Her sezon ayın ilk günü 00:00'da başlar. Sezon 1 (Kan ve Pas) 1 Ocak 2027 00:00'da kapanır.

| Ay | Sezon | Tema malzemesi | 28. kademe ekipmanı | Sezona özel görev |
|---|---|---|---|---|
| Ocak | Sezon 2: Buz Kıran | Buz Kristali | Titan Botu | 40 Tank Zombi Öldür |
| Şubat | Sezon 3: Kurt Kışı | Kurutulmuş Deri | Katana | 250 Zombi Köpek Öldür |
| Mart | Sezon 4: Zehir Baharı | Toksik Öz | Karanlık Kolye | 200 Toksik Zombi Öldür |
| Nisan | Sezon 5: Küllerin Uyanışı | Yanık Reçine | Lanetli Taş Tokmak | 500 Koşucu Zombi Öldür |
| Mayıs | Sezon 6: Demir Yağmuru | Barut Kesesi | Keskin Nişancı Tüfeği | 300 Asker Etkisiz Hale Getir |
| Haziran | Sezon 7: Çöl Fırtınası | Akrep Zehri | Uzi | 30.000 Altın Kazan |
| Temmuz | Sezon 8: Kızgın Asfalt | Elektronik Parça | RPG-7 | 1.000 Aylak Zombi Öldür |
| Ağustos | Sezon 9: Titanların Gazabı | Titan Parçası | Titan Ceketi | 12 Titan Yen |
| Eylül | Sezon 10: Hurda Krallığı | Dişli | AK-47 | 200 Eşya Üret |
| Ekim | Sezon 11: Karanlık Hasat | Karanlık Kristal | Karanlık Yüzük | 200 Karanlık Zombi Öldür |
| Kasım | Sezon 12: Kara Bataklık | Bataklık Demiri | Titan Pantolonu | 25 Gizemli Zombi Öldür |
| Aralık | Sezon 13: Son Gece | Altın Saat | Titan Kaskı | 2.500 Zombi Öldür |

Her bilet 30 kademedir (toplam 50.000 bilet XP). Ortak yapı: 19. kademede sezona özel araç boyası, 25. kademede sezona özel karakter kaplaması, 30. kademede 200 elmas. Sezon bitmeden 3 gün önce herkese hatırlatma postası gider, alınmayan ödüller sezonla kapanır.

### Etkinlikler

| Tarih | Etkinlik | Süre |
|---|---|---|
| 15-29 Ocak | Üs Fırtınası | 14 gün |
| 15-29 Nisan | Sürü Lideri | 14 gün |
| 15-29 Temmuz | Titan Avı | 14 gün |
| 15-29 Ekim | Kan Ayı | 14 gün |

Etkinlik yokken etkinlik ekranı sıradakini ve kalan süreyi gösterir. Yönetici o sırada elle başka bir etkinlik başlatmışsa takvimdeki, o bitince başlar.

## Çevrimdışı oyunda farklı olanlar

| Konu | Çevrimiçi | Çevrimdışı |
|---|---|---|
| Devlet üsleri | klan alır, ödül klan deposuna gider | sen alırsın; 15 dakikada bir ödül postana gelir, 4 ödülden sonra devlet üssü geri alır |
| Etkinlik ödülleri | sıralamaya göre | puan hedeflerine göre (5 basamak, aynı ödüller) |
| Menü açıkken dünya | sürer | durur |
| Hesap, sohbet, klan, takas, sıralama, mağaza | açık | gösterilmez |

## Eşyalar

Oyundaki 105 eşya. Silah ve zırh tezgâhta üretilir ya da düşer; değer satış fiyatıdır.


### Silah ve aletler

| Eşya | Kalite | Değer | Nereden |
|---|---|---|---|
| Tahta Sopa | Sıradan | 20 | Tezgâh |
| Tabanca | Nadir | 150 | Tezgâh |
| AK-47 | Destansı | 950 | Tezgâh |
| Keskin Nişancı Tüfeği | Efsanevi | 1200 | Tezgâh |
| RPG-7 | Efsanevi | 1800 | Tezgâh |
| Bıçak | Nadir | 60 | Tezgâh |
| Katana | Destansı | 900 | Tezgâh |
| Taş Balta | Sıradan | 30 | Tezgâh |
| Demir Balta | Nadir | 120 | Tezgâh |
| Taş Kazma | Sıradan | 30 | Tezgâh |
| Demir Kazma | Nadir | 120 | Tezgâh |
| Motosiklet | Destansı | 0 | Tamirci Viktor |
| Araba | Efsanevi | 0 | Tamirci Viktor |
| Kan Ayı Orağı | Sezonluk | 0 | Etkinlik ödülü |
| Titan Kırıcı Balyoz | Sezonluk | 0 | Etkinlik ödülü |
| Fırtına Baltası | Sezonluk | 0 | Etkinlik ödülü |
| Hurdacı Testere Kılıcı | Sezonluk | 0 | Etkinlik ödülü |
| Sürü Lideri Pençesi | Sezonluk | 0 | Etkinlik ödülü |
| Son Nefes Tırpanı | Sezonluk | 0 | Etkinlik ödülü |
| Uzi | Destansı | 600 | Tezgâh |
| Savaş Baltası | Nadir | 180 | Tezgâh |
| Lanetli Taş Tokmak | Destansı | 650 | Tezgâh |

### Yiyecek, ilaç ve iksir

| Eşya | Kalite | Değer | Nereden |
|---|---|---|---|
| Bandaj | Sıradan | 12 | Tüccar |
| İlk Yardım Kiti | Nadir | 45 | Tezgâh, tüccar |
| Konserve | Sıradan | 6 | Tüccar |
| Enerji İçeceği | Sıradan | 10 | Tüccar |
| Panzehir | Nadir | 26 | Tezgâh |
| Can İksiri | Nadir | 40 | Tezgâh |
| Hız İksiri | Nadir | 75 | Tezgâh |
| Güç İksiri | Destansı | 90 | Tezgâh |
| Donmuş Balık | Nadir | 40 | Donmuş Liman (zombiler) |
| Karakter Kartı | Destansı | 0 | Görev, bilet ya da sandık |

### Kask

| Eşya | Kalite | Değer | Nereden |
|---|---|---|---|
| Basit Kask | Sıradan | 30 | Tezgâh |
| Polis Kaskı | Nadir | 120 | Tezgâh |
| Askerî Kask | Destansı | 380 | Tezgâh |
| Titan Kaskı | Efsanevi | 2000 | Tezgâh |

### Ceket

| Eşya | Kalite | Değer | Nereden |
|---|---|---|---|
| Basit Yelek | Sıradan | 40 | Tezgâh |
| Polis Yeleği | Nadir | 150 | Tezgâh |
| Askerî Ceket | Destansı | 350 | Tezgâh |
| Titan Ceketi | Efsanevi | 2500 | Tezgâh |

### Pantolon

| Eşya | Kalite | Değer | Nereden |
|---|---|---|---|
| Kargo Pantolon | Sıradan | 35 | Tezgâh |
| Dizlikli Pantolon | Nadir | 130 | Tezgâh |
| Askerî Pantolon | Destansı | 320 | Tezgâh |
| Titan Pantolonu | Efsanevi | 2100 | Tezgâh |

### Bot

| Eşya | Kalite | Değer | Nereden |
|---|---|---|---|
| Basit Bot | Sıradan | 30 | Tezgâh |
| Polis Botu | Nadir | 130 | Tezgâh |
| Askerî Bot | Destansı | 280 | Tezgâh |
| Titan Botu | Efsanevi | 1800 | Tezgâh |

### Çanta

| Eşya | Kalite | Değer | Nereden |
|---|---|---|---|
| Basit Çanta | Sıradan | 50 | Tezgâh |
| Polis Çantası | Nadir | 180 | Tezgâh |
| Askerî Çanta | Destansı | 400 | Tezgâh |

### Yüzük

| Eşya | Kalite | Değer | Nereden |
|---|---|---|---|
| Kemik Yüzük | Sıradan | 60 | Tezgâh |
| Rün Yüzüğü | Nadir | 380 | Tezgâh |
| Karanlık Yüzük | Efsanevi | 2200 | Tezgâh |
| Kan Ayı Kralı Yüzüğü | Sezonluk | 0 | Etkinlik ödülü |
| Titan Avı Kralı Yüzüğü | Sezonluk | 0 | Etkinlik ödülü |
| Üs Fırtınası Kralı Yüzüğü | Sezonluk | 0 | Etkinlik ödülü |
| Hurdacılar Kralı Yüzüğü | Sezonluk | 0 | Etkinlik ödülü |
| Sürü Lideri Kralı Yüzüğü | Sezonluk | 0 | Etkinlik ödülü |
| Son Nefes Kralı Yüzüğü | Sezonluk | 0 | Etkinlik ödülü |

### Kolye

| Eşya | Kalite | Değer | Nereden |
|---|---|---|---|
| Kemik Kolye | Sıradan | 50 | Tezgâh |
| Koruyucu Muska | Nadir | 240 | Tezgâh |
| Karanlık Kolye | Destansı | 700 | Tezgâh |
| Kan Ayı Şampiyonu Kolyesi | Sezonluk | 0 | Etkinlik ödülü |
| Titan Avı Şampiyonu Kolyesi | Sezonluk | 0 | Etkinlik ödülü |
| Üs Fırtınası Şampiyonu Kolyesi | Sezonluk | 0 | Etkinlik ödülü |
| Hurdacılar Şampiyonu Kolyesi | Sezonluk | 0 | Etkinlik ödülü |
| Sürü Lideri Şampiyonu Kolyesi | Sezonluk | 0 | Etkinlik ödülü |
| Son Nefes Şampiyonu Kolyesi | Sezonluk | 0 | Etkinlik ödülü |

### Malzemeler

| Eşya | Kalite | Değer | Nereden |
|---|---|---|---|
| Odun | Sıradan | 2 | Ağaç kes (balta ile hızlı) |
| Taş | Sıradan | 2 | Kaya kır (kazma ile hızlı) |
| Kumaş | Sıradan | 4 | Zombiler, tüccar |
| Reçine | Sıradan | 3 | Başlangıç Ormanı (zombiler, çamlar) |
| Deri | Sıradan | 6 | Köpek zombiler |
| Paslı Metal | Sıradan | 5 | Tank zombiler, kayalar |
| Elektronik Parça | Nadir | 14 | Yıkık Şehir (zombiler) |
| Toksik Öz | Nadir | 12 | Kara Bataklık (zombiler) |
| Karanlık Kristal | Destansı | 40 | Donmuş Liman (zombiler) |
| Titan Parçası | Efsanevi | 120 | Titan (her 15 dakikada başka bir bölgede uyanır) |
| Benzin | Sıradan | 10 | Çöl Otoyolu (zombiler) |
| İp | Sıradan | 4 | Başlangıç Ormanı (zombiler, çamlar) |
| Pil | Nadir | 12 | Yıkık Şehir (zombiler) |
| Dişli | Nadir | 10 | Yıkık Şehir (zombiler) |
| Kemik | Sıradan | 3 | Zombiler |
| Buz Kristali | Nadir | 60 | Donmuş Liman (zombiler) |
| Yanık Reçine | Nadir | 45 | Yanık Orman (zombiler) |
| Kömür | Sıradan | 30 | Yanık Orman (zombiler) |
| Akrep Zehri | Nadir | 70 | Çöl Otoyolu (zombiler) |
| Kurutulmuş Deri | Sıradan | 35 | Çöl Otoyolu (zombiler) |
| Bataklık Yosunu | Sıradan | 30 | Kara Bataklık (zombiler) |
| Bataklık Demiri | Nadir | 65 | Kara Bataklık (zombiler) |
| Askerî Devre Kartı | Destansı | 120 | Cephe Hattı (askerler) |
| Barut Kesesi | Nadir | 80 | Cephe Hattı (askerler) |
| Altın Saat | Destansı | 250 | Yıkık Şehir (zombiler) |
| Paslı Anahtar | Nadir | 90 | Yıkık Şehir (zombiler) |
| Tekerlek | Nadir | 60 | Tezgâh (Araç sekmesi) |
| Motor | Destansı | 250 | Tezgâh (Araç sekmesi) |
| Motosiklet Gövdesi | Nadir | 150 | Tezgâh (Araç sekmesi) |
| Araba Gövdesi | Destansı | 400 | Tezgâh (Araç sekmesi) |

### Üs eşyaları ve para

| Eşya | Kalite | Değer | Nereden |
|---|---|---|---|
| Altın | Sıradan | 1 | Görev, bilet ya da sandık |
| Elmas | Destansı | 0 | Görev, bilet ya da sandık |
| Ahşap Sandık | Sıradan | 70 | Tezgâh |
| Demir Sandık | Nadir | 230 | Tezgâh |
| Askerî Sandık | Destansı | 450 | Tezgâh |
| Tezgâh | Nadir | 80 | Tezgâh |
