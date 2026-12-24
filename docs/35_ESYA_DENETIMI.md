# 35 — Eşya denetimi

Oyundaki 105 eşyanın hepsi tek tek açıldı: simgesi, eldeki ve yerdeki görünüşü, adı ve açıklaması, gücü, fiyatı, tarifi, sesi ve kullanma efekti.
Önceki sürüm 0.5.20'dir. Liste `tools/item_audit.py` ile koddan çıkar; elle yazılan tek yer kullanma efektlerinin sözleridir.

| Ne | Kaç eşya |
|---|---|
| Simgesi yenilenen | 64 |
| Açıklaması düzeltilen (yanlış düşme yeri, yanlış kullanım) | 45 |
| Değeri dengelenen | 13 |
| Gücü dengelenen silah ve alet | 6 |

Hepsinde geçerli olanlar:

- **Yerdeki görünüş:** eşya zıplayarak düşer, nadirlik rengiyle parlar; efsanevi eşyada ışık sütunu yükselir.
- **Kuşanma:** yuvaya oturunca küçük bir büyüme ve kuşanma sesi.
- **Onarım:** bedeli yarıya indi. 25. seviyeden sonra satıştan kazanılan altının tamamı onarıma gidiyordu
  (94 saatlik denemede satış +47.379, onarım -48.474 altın).
- **Sesler:** 15 yeni ses kodla üretildi, düzeyi ve tınısı ölçüldü; kulakla dinlenmedi.

## Silah ve aletler

| Eşya | Kalite | Simge (piksel) | Değer | Bu turda ne değişti | Nereden |
|---|---|---|---|---|---|
| Tahta Sopa | Sıradan | 192 → **184** | 20 | simge yenilendi; açıklama düzeltildi; güç 16 → 23, hız 2 → 1,4; savurma ve vuruş: ağır darbe sesi, vuruşta duraksama | Tezgâh |
| Tabanca | Nadir | 192 → **182** | 150 | simge yenilendi; atış: tabanca sesi, geri tepme | Tezgâh |
| AK-47 | Destansı | 192 → **182** | 600 → **950** | simge yenilendi; atış: tüfek sesi, geri tepme; fiyat dengelendi | Tezgâh |
| Keskin Nişancı Tüfeği | Efsanevi | 192 → **182** | 1200 | simge yenilendi; güç 85 → 115; atış: ağır tüfek sesi, geri tepme | Tezgâh |
| RPG-7 | Efsanevi | 192 → **182** | 1500 → **1800** | simge yenilendi; güç 150 → 230; atış: roket sesi, geri tepme; fiyat dengelendi | Tezgâh |
| Bıçak | Nadir | 192 → **184** | 60 | simge yenilendi; açıklama düzeltildi; güç 26 → 23,5, hız 1,8 → 2; savurma ve vuruş: kesik sesi, vuruşta duraksama | Tezgâh |
| Katana | Destansı | 192 → **183** | 900 | simge yenilendi; savurma ve vuruş: kesik sesi, vuruşta duraksama | Tezgâh |
| Taş Balta | Sıradan | 72 → **144** | 30 | simge yenilendi | Tezgâh |
| Demir Balta | Nadir | 72 → **144** | 120 | simge yenilendi | Tezgâh |
| Taş Kazma | Sıradan | 72 → **144** | 30 | simge yenilendi; güç 18 → 21 | Tezgâh |
| Demir Kazma | Nadir | 72 → **144** | 120 | simge yenilendi | Tezgâh |
| Motosiklet | Destansı | 72 → **144** | 0 | simge yenilendi | Tamirci Viktor |
| Araba | Efsanevi | 72 → **144** | 0 | simge yenilendi | Tamirci Viktor |
| Kan Ayı Orağı | Sezonluk | 128 | 0 | açıklama düzeltildi | Etkinlik ödülü |
| Titan Kırıcı Balyoz | Sezonluk | 128 | 0 | açıklama düzeltildi | Etkinlik ödülü |
| Fırtına Baltası | Sezonluk | 128 | 0 | açıklama düzeltildi | Etkinlik ödülü |
| Hurdacı Testere Kılıcı | Sezonluk | 128 | 0 | açıklama düzeltildi | Etkinlik ödülü |
| Sürü Lideri Pençesi | Sezonluk | 128 | 0 | açıklama düzeltildi | Etkinlik ödülü |
| Son Nefes Tırpanı | Sezonluk | 128 | 0 | açıklama düzeltildi | Etkinlik ödülü |
| Uzi | Destansı | 192 → **182** | 700 → **600** | simge yenilendi; atış: seri atış sesi, geri tepme; fiyat dengelendi | Tezgâh |
| Savaş Baltası | Nadir | 192 → **183** | 180 | simge yenilendi; açıklama düzeltildi; güç 27 → 33, hız 1,8 → 1,5; savurma ve vuruş: ağır darbe sesi, vuruşta duraksama | Tezgâh |
| Lanetli Taş Tokmak | Destansı | 192 → **199** | 800 → **650** | simge yenilendi; savurma ve vuruş: ağır darbe sesi, vuruşta duraksama; fiyat dengelendi | Tezgâh |

## Yiyecek, ilaç ve iksir

| Eşya | Kalite | Simge (piksel) | Değer | Bu turda ne değişti | Nereden |
|---|---|---|---|---|---|
| Bandaj | Sıradan | 28 → **112** | 8 → **12** | simge yenilendi; kullanınca: sargı ve yıldız, sarma sesi; fiyat dengelendi | Tüccar |
| İlk Yardım Kiti | Nadir | 27 → **108** | 30 → **45** | simge yenilendi; kullanınca: çift halka, sarma sesi; fiyat dengelendi | Tezgâh, tüccar |
| Konserve | Sıradan | 28 → **112** | 6 | simge yenilendi; açıklama düzeltildi; kullanınca: kırıntı, yeme sesi | Tüccar |
| Enerji İçeceği | Sıradan | 28 → **112** | 10 | simge yenilendi; kullanınca: şimşek, kutu sesi | Tüccar |
| Panzehir | Nadir | 28 → **112** | 16 → **26** | simge yenilendi; kullanınca: yeşil kabarcık, arınma sesi; fiyat dengelendi | Tezgâh |
| Can İksiri | Nadir | 28 → **112** | 40 | simge yenilendi; kullanınca: kızıl halka, yudum sesi | Tezgâh |
| Hız İksiri | Nadir | 28 → **112** | 60 → **75** | simge yenilendi; kullanınca: camgöbeği rüzgâr, yudum sesi; fiyat dengelendi | Tezgâh |
| Güç İksiri | Destansı | 28 → **112** | 90 | simge yenilendi; kullanınca: alev halkası, yudum sesi | Tezgâh |
| Donmuş Balık | Nadir | 39 → **117** | 40 | simge yenilendi; açıklama düzeltildi; kullanınca: buz kırıntısı, yeme sesi | Donmuş Liman (zombiler) |
| Karakter Kartı | Destansı | 192 | 0 | sorun yok, değişmedi | Görev, bilet ya da sandık |

## Kask

| Eşya | Kalite | Simge (piksel) | Değer | Bu turda ne değişti | Nereden |
|---|---|---|---|---|---|
| Basit Kask | Sıradan | 128 | 30 | sorun yok, değişmedi | Tezgâh |
| Polis Kaskı | Nadir | 128 | 120 | sorun yok, değişmedi | Tezgâh |
| Askerî Kask | Destansı | 128 | 300 → **380** | fiyat dengelendi | Tezgâh |
| Titan Kaskı | Efsanevi | 128 | 2000 | sorun yok, değişmedi | Tezgâh |

## Ceket

| Eşya | Kalite | Simge (piksel) | Değer | Bu turda ne değişti | Nereden |
|---|---|---|---|---|---|
| Basit Yelek | Sıradan | 128 | 40 | sorun yok, değişmedi | Tezgâh |
| Polis Yeleği | Nadir | 128 | 150 | sorun yok, değişmedi | Tezgâh |
| Askerî Ceket | Destansı | 128 | 350 | sorun yok, değişmedi | Tezgâh |
| Titan Ceketi | Efsanevi | 128 | 2500 | sorun yok, değişmedi | Tezgâh |

## Pantolon

| Eşya | Kalite | Simge (piksel) | Değer | Bu turda ne değişti | Nereden |
|---|---|---|---|---|---|
| Kargo Pantolon | Sıradan | 128 | 35 | sorun yok, değişmedi | Tezgâh |
| Dizlikli Pantolon | Nadir | 128 | 130 | sorun yok, değişmedi | Tezgâh |
| Askerî Pantolon | Destansı | 128 | 320 | sorun yok, değişmedi | Tezgâh |
| Titan Pantolonu | Efsanevi | 128 | 2100 | sorun yok, değişmedi | Tezgâh |

## Bot

| Eşya | Kalite | Simge (piksel) | Değer | Bu turda ne değişti | Nereden |
|---|---|---|---|---|---|
| Basit Bot | Sıradan | 128 | 30 | sorun yok, değişmedi | Tezgâh |
| Polis Botu | Nadir | 128 | 110 → **130** | fiyat dengelendi | Tezgâh |
| Askerî Bot | Destansı | 128 | 280 | sorun yok, değişmedi | Tezgâh |
| Titan Botu | Efsanevi | 128 | 1800 | sorun yok, değişmedi | Tezgâh |

## Çanta

| Eşya | Kalite | Simge (piksel) | Değer | Bu turda ne değişti | Nereden |
|---|---|---|---|---|---|
| Basit Çanta | Sıradan | 41 → **123** | 50 | simge yenilendi | Tezgâh |
| Polis Çantası | Nadir | 41 → **123** | 180 | simge yenilendi | Tezgâh |
| Askerî Çanta | Destansı | 41 → **123** | 400 | simge yenilendi | Tezgâh |

## Yüzük

| Eşya | Kalite | Simge (piksel) | Değer | Bu turda ne değişti | Nereden |
|---|---|---|---|---|---|
| Kemik Yüzük | Sıradan | 128 | 60 | sorun yok, değişmedi | Tezgâh |
| Rün Yüzüğü | Nadir | 128 | 220 → **380** | fiyat dengelendi | Tezgâh |
| Karanlık Yüzük | Efsanevi | 128 | 2200 | sorun yok, değişmedi | Tezgâh |
| Kan Ayı Kralı Yüzüğü | Sezonluk | 128 | 0 | açıklama düzeltildi | Etkinlik ödülü |
| Titan Avı Kralı Yüzüğü | Sezonluk | 128 | 0 | açıklama düzeltildi | Etkinlik ödülü |
| Üs Fırtınası Kralı Yüzüğü | Sezonluk | 128 | 0 | açıklama düzeltildi | Etkinlik ödülü |
| Hurdacılar Kralı Yüzüğü | Sezonluk | 128 | 0 | açıklama düzeltildi | Etkinlik ödülü |
| Sürü Lideri Kralı Yüzüğü | Sezonluk | 128 | 0 | açıklama düzeltildi | Etkinlik ödülü |
| Son Nefes Kralı Yüzüğü | Sezonluk | 128 | 0 | açıklama düzeltildi | Etkinlik ödülü |

## Kolye

| Eşya | Kalite | Simge (piksel) | Değer | Bu turda ne değişti | Nereden |
|---|---|---|---|---|---|
| Kemik Kolye | Sıradan | 128 | 50 | sorun yok, değişmedi | Tezgâh |
| Koruyucu Muska | Nadir | 128 | 240 | sorun yok, değişmedi | Tezgâh |
| Karanlık Kolye | Destansı | 128 | 700 | sorun yok, değişmedi | Tezgâh |
| Kan Ayı Şampiyonu Kolyesi | Sezonluk | 128 | 0 | açıklama düzeltildi | Etkinlik ödülü |
| Titan Avı Şampiyonu Kolyesi | Sezonluk | 128 | 0 | açıklama düzeltildi | Etkinlik ödülü |
| Üs Fırtınası Şampiyonu Kolyesi | Sezonluk | 128 | 0 | açıklama düzeltildi | Etkinlik ödülü |
| Hurdacılar Şampiyonu Kolyesi | Sezonluk | 128 | 0 | açıklama düzeltildi | Etkinlik ödülü |
| Sürü Lideri Şampiyonu Kolyesi | Sezonluk | 128 | 0 | açıklama düzeltildi | Etkinlik ödülü |
| Son Nefes Şampiyonu Kolyesi | Sezonluk | 128 | 0 | açıklama düzeltildi | Etkinlik ödülü |

## Malzemeler

| Eşya | Kalite | Simge (piksel) | Değer | Bu turda ne değişti | Nereden |
|---|---|---|---|---|---|
| Odun | Sıradan | 40 → **120** | 2 | simge yenilendi; açıklama düzeltildi | Ağaç kes (balta ile hızlı) |
| Taş | Sıradan | 35 → **105** | 2 | simge yenilendi; açıklama düzeltildi | Kaya kır (kazma ile hızlı) |
| Kumaş | Sıradan | 40 → **120** | 4 | simge yenilendi; açıklama düzeltildi | Zombiler, tüccar |
| Reçine | Sıradan | 35 → **105** | 3 | simge yenilendi | Başlangıç Ormanı (zombiler, çamlar) |
| Deri | Sıradan | 40 → **120** | 6 | simge yenilendi; açıklama düzeltildi | Köpek zombiler |
| Paslı Metal | Sıradan | 40 → **120** | 5 | simge yenilendi; açıklama düzeltildi | Tank zombiler, kayalar |
| Elektronik Parça | Nadir | 40 → **120** | 14 | simge yenilendi; açıklama düzeltildi | Yıkık Şehir (zombiler) |
| Toksik Öz | Nadir | 34 → **102** | 12 | simge yenilendi; açıklama düzeltildi | Kara Bataklık (zombiler) |
| Karanlık Kristal | Destansı | 38 → **114** | 40 | simge yenilendi; açıklama düzeltildi | Donmuş Liman (zombiler) |
| Titan Parçası | Efsanevi | 40 → **102** | 120 | simge yenilendi; açıklama düzeltildi | Titan (her 15 dakikada başka bir bölgede uyanır) |
| Benzin | Sıradan | 40 → **120** | 10 | simge yenilendi; açıklama düzeltildi; kullanınca: damla ve buhar, dökülme sesi | Çöl Otoyolu (zombiler) |
| İp | Sıradan | 29 → **116** | 4 | simge yenilendi; açıklama düzeltildi | Başlangıç Ormanı (zombiler, çamlar) |
| Pil | Nadir | 29 → **116** | 12 | simge yenilendi; açıklama düzeltildi | Yıkık Şehir (zombiler) |
| Dişli | Nadir | 28 → **112** | 10 | simge yenilendi; açıklama düzeltildi | Yıkık Şehir (zombiler) |
| Kemik | Sıradan | 29 → **116** | 3 | simge yenilendi; açıklama düzeltildi | Zombiler |
| Buz Kristali | Nadir | 38 → **114** | 60 | simge yenilendi; açıklama düzeltildi | Donmuş Liman (zombiler) |
| Yanık Reçine | Nadir | 36 → **108** | 45 | simge yenilendi; açıklama düzeltildi | Yanık Orman (zombiler) |
| Kömür | Sıradan | 36 → **108** | 30 | simge yenilendi | Yanık Orman (zombiler) |
| Akrep Zehri | Nadir | 35 → **105** | 70 | simge yenilendi | Çöl Otoyolu (zombiler) |
| Kurutulmuş Deri | Sıradan | 38 → **114** | 35 | simge yenilendi; açıklama düzeltildi | Çöl Otoyolu (zombiler) |
| Bataklık Yosunu | Sıradan | 37 → **111** | 30 | simge yenilendi | Kara Bataklık (zombiler) |
| Bataklık Demiri | Nadir | 34 → **102** | 65 | simge yenilendi; açıklama düzeltildi | Kara Bataklık (zombiler) |
| Askerî Devre Kartı | Destansı | 34 → **128** | 120 | simge yenilendi; açıklama düzeltildi | Cephe Hattı (askerler) |
| Barut Kesesi | Nadir | 36 → **108** | 80 | simge yenilendi; açıklama düzeltildi | Cephe Hattı (askerler) |
| Altın Saat | Destansı | 40 → **120** | 250 | simge yenilendi; açıklama düzeltildi | Yıkık Şehir (zombiler) |
| Paslı Anahtar | Nadir | 39 → **117** | 90 | simge yenilendi; açıklama düzeltildi | Yıkık Şehir (zombiler) |
| Tekerlek | Nadir | 72 → **144** | 60 | simge yenilendi | Tezgâh (Araç sekmesi) |
| Motor | Destansı | 72 → **144** | 250 | simge yenilendi | Tezgâh (Araç sekmesi) |
| Motosiklet Gövdesi | Nadir | 72 → **144** | 150 | simge yenilendi | Tezgâh (Araç sekmesi) |
| Araba Gövdesi | Destansı | 72 → **144** | 400 | simge yenilendi | Tezgâh (Araç sekmesi) |

## Üs eşyaları ve para

| Eşya | Kalite | Simge (piksel) | Değer | Bu turda ne değişti | Nereden |
|---|---|---|---|---|---|
| Altın | Sıradan | 25 → **100** | 1 | simge yenilendi | Görev, bilet ya da sandık |
| Elmas | Destansı | 23 → **92** | 0 | simge yenilendi | Görev, bilet ya da sandık |
| Ahşap Sandık | Sıradan | 41 → **124** | 40 → **70** | simge yenilendi; fiyat dengelendi | Tezgâh |
| Demir Sandık | Nadir | 41 → **146** | 160 → **230** | simge yenilendi; fiyat dengelendi | Tezgâh |
| Askerî Sandık | Destansı | 41 → **108** | 450 | simge yenilendi | Tezgâh |
| Tezgâh | Nadir | 72 → **144** | 80 | simge yenilendi | Tezgâh |
