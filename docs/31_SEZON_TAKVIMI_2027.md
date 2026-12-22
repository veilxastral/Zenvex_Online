# 31. 2027 sezon ve etkinlik takvimi

On iki aylık sezon ve dört etkinlik sunucuda kendiliğinden başlar ve biter; o gün kimsenin bir şey yapması gerekmez.
Kaynak: `rust/zenvex_core/src/seasons.rs` ve `supabase/migrations/20261222_seasons_2027.sql`. Saatler Türkiye saatidir.

## Sezonlar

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

## Etkinlikler

| Tarih | Etkinlik | Süre |
|---|---|---|
| 15-29 Ocak | Üs Fırtınası | 14 gün |
| 15-29 Nisan | Sürü Lideri | 14 gün |
| 15-29 Temmuz | Titan Avı | 14 gün |
| 15-29 Ekim | Kan Ayı | 14 gün |

Etkinlik yokken etkinlik ekranı sıradakini ve kalan süreyi gösterir. Yönetici o sırada elle başka bir etkinlik başlatmışsa takvimdeki, o bitince başlar.

## 2028 için

Yeni yıl gelmeden `SEASONS` listesine ve bir göç dosyasına yeni aylar eklenir; eklenmezse Sezon 13 bitince sezonluk bilet satışı kapanır, oyun çalışmaya devam eder.
