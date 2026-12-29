# Görsel istemleri

**146 istem, 581 çizim.** Hepsi aynı elden çıkmış gibi dursun diye her istem aynı stil satırını taşır.

## Nasıl yapılır

1. [Örnek resmi](Pictures/Style_Reference.png) indir. Oyunun kendi çizimlerinden; piksel boyu, renk ve kenar kalınlığı oradan alınır.
2. Görsel aracında **her istemle birlikte bu resmi de ekle**. Aynı piksel boyunu tutturan şey bu.
3. İstemi kutunun sağındaki düğmeyle kopyala. En büyük boyu seç, kare olsun (yan yana dizilenlerde yatay olabilir).
4. Çıkan resmi sayfanın adıyla (örneğin `Icons_Main`) buraya gönder. Bir sayfada birden çok çizim var; ben ayırırım.

Ben gelen her çizimi keser, zeminini siler, aynı piksel ızgarasına ve aynı kenar çizgisine indirir, oyuna koyarım. Böylece biri iri, biri ince
pikselli kalmaz. Yazı çıkarsa ya da çizim sayısı eksikse o sayfayı yeniden ürettir.

**Sırada ne var:** 1-71 geldi ve oyunda. Şimdi 72 ve sonrası. Acelesi olan 117-121 (açılış gecesi ve Kök Kapısı), sonra 105-108 (kahramanlar) ve 122-128 (karakterler). Kişi ve araç sayfalarının hepsi artık dört görünüş ister: ön, sağ, arka, üst.

**Neden yeniden:** ölçtüm, haritadaki çizimlerde bir pikselin boyu 0,2 ile 4 arasında değişiyor; yani en iri pikselli çizim en incesinden neredeyse 20 kat kaba.

## Sıra

1. **Arayüz simgeleri:** 1-15
2. **Eşyalar:** 16-31
3. **Harita nesneleri:** 32-43
4. **Binalar:** 44-61
5. **Büyük menü parçaları:** 62-71
6. **Ağaçların dört mevsimi:** 72-78
7. **Göl ve balıklar:** 79-89
8. **Kamp binaları:** 90-97
9. **Patronlar:** 98-104
10. **Kahramanlar:** 105-109
11. **Araçlar ve kanatlar:** 110-116
12. **Açılış ve Kök Kapısı:** 117-121
13. **Karakterler, dört görünüş:** 122-128
14. **Yollar ve köprüler:** 129-134
15. **Bölge simgeleri:** 135-146

## Arayüz simgeleri

Şu an 24 piksellik küçük simgeler, kodla çizilen düz çizgiler ve parlak büyük resimler yan yana duruyor. Bunlar gelince hepsi tek elden çıkmış olur.

### 1. Ana menü (`Icons_Main`)

Kahraman, Çanta, Görevler, Yetenekler, Sezon, Kamp, Mağaza, Klan, Harita

```
One picture with exactly 9 separate drawings in 3 rows and 3 columns, equal cells, one drawing centered in each cell, wide empty gaps, nothing touches. In reading order: 1) a hooded survivor head and shoulders; 2) a stuffed brown leather backpack with a bedroll; 3) an unrolled parchment scroll with a red wax seal; 4) a glowing golden tree with three round buds; 5) a golden season ticket with a small crown; 6) a burning campfire in a ring of stones; 7) a wooden market stall with a striped red awning; 8) a steel heater shield with a red banner behind it; 9) a folded paper map with a red pin. View of every drawing: colorful interface icon, single bold object, instantly readable at thumbnail size. Style: match the art style of the attached reference image, same pixel size, same colors, same outline, same light, but do not copy its objects. 32-bit era pixel art, every drawing on one shared pixel grid, hard square pixels, no blur, no smooth gradients, no painterly texture, no 3D render. One-pixel warm near-black outline, 4 to 5 shades per color, cool shadows and warm highlights, muted earthy palette, clear silhouette, light from the top-left, dark post-apocalyptic survival mood. No text, no letters, no numbers, no watermark, no lines between cells, no ground, no cast shadow. Background: flat solid #FF00FF magenta everywhere.
```

### 2. Üst çubuk (`Icons_Top`)

Altın, Elmas, Posta, Bilgi, Ayarlar, Sohbet, Arkadaşlar, Takas, Sıralama

```
One picture with exactly 9 separate drawings in 3 rows and 3 columns, equal cells, one drawing centered in each cell, wide empty gaps, nothing touches. In reading order: 1) a thick gold coin with a star stamped on it; 2) a cut cyan diamond; 3) a closed cream envelope with a red wax seal; 4) an open old book with a bookmark; 5) a heavy steel cogwheel; 6) a cream speech bubble with three dots; 7) two survivors side by side, head and shoulders; 8) two hands exchanging a small sack; 9) a golden trophy cup. View of every drawing: colorful interface icon, single bold object, instantly readable at thumbnail size. Style: match the art style of the attached reference image, same pixel size, same colors, same outline, same light, but do not copy its objects. 32-bit era pixel art, every drawing on one shared pixel grid, hard square pixels, no blur, no smooth gradients, no painterly texture, no 3D render. One-pixel warm near-black outline, 4 to 5 shades per color, cool shadows and warm highlights, muted earthy palette, clear silhouette, light from the top-left, dark post-apocalyptic survival mood. No text, no letters, no numbers, no watermark, no lines between cells, no ground, no cast shadow. Background: flat solid #FF00FF magenta everywhere.
```

### 3. Savaş düğmeleri (`Icons_Fight`)

Kılıç saldırısı, Yumruk, Ateş et, Takla, Silah değiştir, Topla, Balık tut, Araca bin, Araçtan in

```
One picture with exactly 9 separate drawings in 3 rows and 3 columns, equal cells, one drawing centered in each cell, wide empty gaps, nothing touches. In reading order: 1) a steel sword slashing with a white arc; 2) a clenched fist in a wrapped glove; 3) a pistol muzzle with a small flash; 4) a rolling hooded figure curled up with a circular motion arrow; 5) a crossed sword and pistol; 6) an open hand reaching up; 7) a fish on a hook; 8) a black steering wheel; 9) an open car door. View of every drawing: colorful interface icon, single bold object, instantly readable at thumbnail size, bright so it stands out on a dark round button. Style: match the art style of the attached reference image, same pixel size, same colors, same outline, same light, but do not copy its objects. 32-bit era pixel art, every drawing on one shared pixel grid, hard square pixels, no blur, no smooth gradients, no painterly texture, no 3D render. One-pixel warm near-black outline, 4 to 5 shades per color, cool shadows and warm highlights, muted earthy palette, clear silhouette, light from the top-left, dark post-apocalyptic survival mood. No text, no letters, no numbers, no watermark, no lines between cells, no ground, no cast shadow. Background: flat solid #FF00FF magenta everywhere.
```

### 4. İşler (`Icons_Work`)

Üretim, Onarım, Sandık, Hediye, Etkinlik, Süre, Telsiz, Hikâye defteri, Görünüm

```
One picture with exactly 9 separate drawings in 3 rows and 3 columns, equal cells, one drawing centered in each cell, wide empty gaps, nothing touches. In reading order: 1) a hammer crossed with a wrench; 2) an anvil with orange sparks; 3) a closed wooden crate with iron bands; 4) a gift box with a red ribbon; 5) a wall calendar with a red cross mark; 6) a round brass clock; 7) a handheld military radio with an antenna; 8) a worn leather journal with a strap; 9) a dark cloak on a wooden hanger. View of every drawing: colorful interface icon, single bold object, instantly readable at thumbnail size. Style: match the art style of the attached reference image, same pixel size, same colors, same outline, same light, but do not copy its objects. 32-bit era pixel art, every drawing on one shared pixel grid, hard square pixels, no blur, no smooth gradients, no painterly texture, no 3D render. One-pixel warm near-black outline, 4 to 5 shades per color, cool shadows and warm highlights, muted earthy palette, clear silhouette, light from the top-left, dark post-apocalyptic survival mood. No text, no letters, no numbers, no watermark, no lines between cells, no ground, no cast shadow. Background: flat solid #FF00FF magenta everywhere.
```

### 5. Durumlar (`Icons_State`)

Can, Dayanıklılık, Savunma, Hasar, Öldürme, Kor, Zehir, Seviye, Unvan

```
One picture with exactly 9 separate drawings in 3 rows and 3 columns, equal cells, one drawing centered in each cell, wide empty gaps, nothing touches. In reading order: 1) a deep red heart; 2) a yellow lightning bolt; 3) a round steel shield; 4) a red crossed pair of blades; 5) a cracked white skull; 6) an orange flame; 7) a bubbling purple poison drop; 8) a golden five-pointed star; 9) a golden crown with red stones. View of every drawing: colorful interface icon, single bold object, instantly readable at thumbnail size. Style: match the art style of the attached reference image, same pixel size, same colors, same outline, same light, but do not copy its objects. 32-bit era pixel art, every drawing on one shared pixel grid, hard square pixels, no blur, no smooth gradients, no painterly texture, no 3D render. One-pixel warm near-black outline, 4 to 5 shades per color, cool shadows and warm highlights, muted earthy palette, clear silhouette, light from the top-left, dark post-apocalyptic survival mood. No text, no letters, no numbers, no watermark, no lines between cells, no ground, no cast shadow. Background: flat solid #00FF00 green everywhere.
```

### 6. Ayar başlıkları (`Icons_Settings`)

Görüntü, Kontroller, Ses, Bildirimler, Dil, Yasal, Performans, Rahatlık, Kanatlar

```
One picture with exactly 9 separate drawings in 3 rows and 3 columns, equal cells, one drawing centered in each cell, wide empty gaps, nothing touches. In reading order: 1) a small painted landscape in a frame; 2) a game controller; 3) a loudspeaker with two sound waves; 4) a brass bell; 5) a small globe on a stand; 6) a paper with a stamp and a quill; 7) a round speed gauge with a red needle; 8) a steaming tin mug; 9) a pair of spread feathered wings. View of every drawing: colorful interface icon, single bold object, instantly readable at thumbnail size. Style: match the art style of the attached reference image, same pixel size, same colors, same outline, same light, but do not copy its objects. 32-bit era pixel art, every drawing on one shared pixel grid, hard square pixels, no blur, no smooth gradients, no painterly texture, no 3D render. One-pixel warm near-black outline, 4 to 5 shades per color, cool shadows and warm highlights, muted earthy palette, clear silhouette, light from the top-left, dark post-apocalyptic survival mood. No text, no letters, no numbers, no watermark, no lines between cells, no ground, no cast shadow. Background: flat solid #FF00FF magenta everywhere.
```

### 7. Küçük işaretler 1 (`Icons_Sign_1`)

Geri, İleri, Kapat, Tamam, Artı, Eksi, Menü, Yenile, Ara

```
One picture with exactly 9 separate drawings in 3 rows and 3 columns, equal cells, one drawing centered in each cell, wide empty gaps, nothing touches. In reading order: 1) a thick arrow pointing left; 2) a thick arrow pointing right; 3) a thick X cross; 4) a thick check mark; 5) a thick plus; 6) a thick minus bar; 7) three thick horizontal bars; 8) a circular arrow; 9) a magnifying glass. View of every drawing: flat interface sign in ivory color #EFE6CF with one darker shade #B9AB8A, thick simple shape, no other colors. Style: match the art style of the attached reference image, same pixel size, same colors, same outline, same light, but do not copy its objects. 32-bit era pixel art, every drawing on one shared pixel grid, hard square pixels, no blur, no smooth gradients, no painterly texture, no 3D render. One-pixel warm near-black outline, 4 to 5 shades per color, cool shadows and warm highlights, muted earthy palette, clear silhouette, light from the top-left, dark post-apocalyptic survival mood. No text, no letters, no numbers, no watermark, no lines between cells, no ground, no cast shadow. Background: flat solid #FF00FF magenta everywhere.
```

### 8. Küçük işaretler 2 (`Icons_Sign_2`)

Kilit, Uyarı, Göster, Sil, Oyna, Çık, Yer, Düzenle, Yıldız

```
One picture with exactly 9 separate drawings in 3 rows and 3 columns, equal cells, one drawing centered in each cell, wide empty gaps, nothing touches. In reading order: 1) a closed padlock; 2) a triangle with an exclamation mark; 3) an open eye; 4) a trash can with a lid; 5) a triangle pointing right; 6) a door with an arrow going out; 7) a map pin; 8) a pencil; 9) a five-pointed star. View of every drawing: flat interface sign in ivory color #EFE6CF with one darker shade #B9AB8A, thick simple shape, no other colors. Style: match the art style of the attached reference image, same pixel size, same colors, same outline, same light, but do not copy its objects. 32-bit era pixel art, every drawing on one shared pixel grid, hard square pixels, no blur, no smooth gradients, no painterly texture, no 3D render. One-pixel warm near-black outline, 4 to 5 shades per color, cool shadows and warm highlights, muted earthy palette, clear silhouette, light from the top-left, dark post-apocalyptic survival mood. No text, no letters, no numbers, no watermark, no lines between cells, no ground, no cast shadow. Background: flat solid #FF00FF magenta everywhere.
```

### 9. Çanta sekmeleri (`Icons_Bag`)

Silah, Zırh, Takı, İlk yardım, İksir, Malzeme, Araç, Üs, Balık

```
One picture with exactly 9 separate drawings in 3 rows and 3 columns, equal cells, one drawing centered in each cell, wide empty gaps, nothing touches. In reading order: 1) a crossed sword and axe; 2) an olive tactical vest; 3) a golden ring with an amber stone; 4) a white bandage roll with a red cross; 5) a round flask of purple potion; 6) two planks and a cogwheel; 7) a car tire with a wrench; 8) a small stone tower with a flag; 9) a silver fish. View of every drawing: colorful interface icon, single bold object, instantly readable at thumbnail size. Style: match the art style of the attached reference image, same pixel size, same colors, same outline, same light, but do not copy its objects. 32-bit era pixel art, every drawing on one shared pixel grid, hard square pixels, no blur, no smooth gradients, no painterly texture, no 3D render. One-pixel warm near-black outline, 4 to 5 shades per color, cool shadows and warm highlights, muted earthy palette, clear silhouette, light from the top-left, dark post-apocalyptic survival mood. No text, no letters, no numbers, no watermark, no lines between cells, no ground, no cast shadow. Background: flat solid #00FF00 green everywhere.
```

### 10. Boş ekipman yuvaları (`Icons_Slot`)

Kask, Ceket, Pantolon, Bot, Kolye, Yüzük, Çanta, Silah, Araç

```
One picture with exactly 9 separate drawings in 3 rows and 3 columns, equal cells, one drawing centered in each cell, wide empty gaps, nothing touches. In reading order: 1) a helmet; 2) a jacket; 3) cargo pants; 4) a pair of boots; 5) a necklace with a fang; 6) a ring; 7) a backpack; 8) a sword; 9) a motorcycle. View of every drawing: dark flat silhouette in one color #4A473F with one lighter edge #6B675B, no other colors, looks like an empty equipment slot. Style: match the art style of the attached reference image, same pixel size, same colors, same outline, same light, but do not copy its objects. 32-bit era pixel art, every drawing on one shared pixel grid, hard square pixels, no blur, no smooth gradients, no painterly texture, no 3D render. One-pixel warm near-black outline, 4 to 5 shades per color, cool shadows and warm highlights, muted earthy palette, clear silhouette, light from the top-left, dark post-apocalyptic survival mood. No text, no letters, no numbers, no watermark, no lines between cells, no ground, no cast shadow. Background: flat solid #FF00FF magenta everywhere.
```

### 11. Harita işaretleri (`Icons_Map`)

Klan üssü, Devlet üssü, Savaş, Bilinmeyen, Görev, Patron, Tüccar, Balık yeri, Üssün

```
One picture with exactly 9 separate drawings in 3 rows and 3 columns, equal cells, one drawing centered in each cell, wide empty gaps, nothing touches. In reading order: 1) a white shield on a blue badge; 2) a white star on an olive badge; 3) crossed swords on a red badge; 4) a dark cloud on a grey badge; 5) a yellow exclamation mark on a brown badge; 6) a horned skull on a black and red badge; 7) a sack of coins on an amber badge; 8) a fish on a teal badge; 9) a small house on a green badge. View of every drawing: colorful interface icon, single bold object, instantly readable at thumbnail size, round badge with a dark steel rim, picture inside the badge. Style: match the art style of the attached reference image, same pixel size, same colors, same outline, same light, but do not copy its objects. 32-bit era pixel art, every drawing on one shared pixel grid, hard square pixels, no blur, no smooth gradients, no painterly texture, no 3D render. One-pixel warm near-black outline, 4 to 5 shades per color, cool shadows and warm highlights, muted earthy palette, clear silhouette, light from the top-left, dark post-apocalyptic survival mood. No text, no letters, no numbers, no watermark, no lines between cells, no ground, no cast shadow. Background: flat solid #00FF00 green everywhere.
```

### 12. Sıralama dalları (`Icons_Board`)

Öldürme, Fetih, Klan, Üretim, Köpek, Düello, Asker, Süre, Titan

```
One picture with exactly 9 separate drawings in 3 rows and 3 columns, equal cells, one drawing centered in each cell, wide empty gaps, nothing touches. In reading order: 1) a white skull in a red crosshair; 2) a stone castle with a blue flag; 3) a red and gold clan shield; 4) a hammer on a wooden block; 5) a brown paw with a gold star; 6) a red dagger with a drop of blood; 7) an olive steel helmet; 8) a wooden hourglass with blue sand; 9) a horned titan skull. View of every drawing: colorful interface icon, single bold object, instantly readable at thumbnail size. Style: match the art style of the attached reference image, same pixel size, same colors, same outline, same light, but do not copy its objects. 32-bit era pixel art, every drawing on one shared pixel grid, hard square pixels, no blur, no smooth gradients, no painterly texture, no 3D render. One-pixel warm near-black outline, 4 to 5 shades per color, cool shadows and warm highlights, muted earthy palette, clear silhouette, light from the top-left, dark post-apocalyptic survival mood. No text, no letters, no numbers, no watermark, no lines between cells, no ground, no cast shadow. Background: flat solid #FF00FF magenta everywhere.
```

### 13. Görev ve sezon (`Icons_Season`)

Günlük, Haftalık, Sezonluk, Birinci, İkinci, Üçüncü, Kilitli ödül, Alınan ödül, Kademe

```
One picture with exactly 9 separate drawings in 3 rows and 3 columns, equal cells, one drawing centered in each cell, wide empty gaps, nothing touches. In reading order: 1) a small sun over a scroll; 2) a wall calendar with red marks; 3) a crimson banner with a crown; 4) a gold medal with a red ribbon; 5) a silver medal with a blue ribbon; 6) a bronze medal with a brown ribbon; 7) an old iron padlock; 8) a red wax stamp with a check mark; 9) a round gold node with a red gem. View of every drawing: colorful interface icon, single bold object, instantly readable at thumbnail size. Style: match the art style of the attached reference image, same pixel size, same colors, same outline, same light, but do not copy its objects. 32-bit era pixel art, every drawing on one shared pixel grid, hard square pixels, no blur, no smooth gradients, no painterly texture, no 3D render. One-pixel warm near-black outline, 4 to 5 shades per color, cool shadows and warm highlights, muted earthy palette, clear silhouette, light from the top-left, dark post-apocalyptic survival mood. No text, no letters, no numbers, no watermark, no lines between cells, no ground, no cast shadow. Background: flat solid #00FF00 green everywhere.
```

### 14. Yetenek ağacı 1 (`Icons_Skill_1`)

Yakın dövüş gücü, Yumruk hasarı, Hasar, Kritik şansı, Kritik hasarı, Sersemletme, Bıçaklı silah, Menzil, Saldırı hızı, Can, Yenilenme, Can çalma

```
One picture with exactly 12 separate drawings in 3 rows and 4 columns, equal cells, one drawing centered in each cell, wide empty gaps, nothing touches. In reading order: 1) a clenched armored fist; 2) two boxing hands with impact lines; 3) two crossed swords; 4) a jagged yellow lightning strike; 5) an eight-pointed burst star; 6) three small stars circling a head; 7) a curved katana blade; 8) a long spear with a two-headed arrow; 9) a dagger with speed lines; 10) a big red heart; 11) a green leaf with a plus shape; 12) a fang dripping blood. View of every drawing: colorful interface icon, single bold object, instantly readable at thumbnail size, red, orange and yellow colors. Style: match the art style of the attached reference image, same pixel size, same colors, same outline, same light, but do not copy its objects. 32-bit era pixel art, every drawing on one shared pixel grid, hard square pixels, no blur, no smooth gradients, no painterly texture, no 3D render. One-pixel warm near-black outline, 4 to 5 shades per color, cool shadows and warm highlights, muted earthy palette, clear silhouette, light from the top-left, dark post-apocalyptic survival mood. No text, no letters, no numbers, no watermark, no lines between cells, no ground, no cast shadow. Background: flat solid #FF00FF magenta everywhere.
```

### 15. Yetenek ağacı 2 (`Icons_Skill_2`)

Son nefes, Dayanma, Yansıtma, Patlama direnci, Kaçınma, Hız, Takla bekleme, Dayanıklılık, Takla koruması, Merkez, Silah dalı, Kapalı düğüm

```
One picture with exactly 12 separate drawings in 3 rows and 4 columns, equal cells, one drawing centered in each cell, wide empty gaps, nothing touches. In reading order: 1) a heart with a pale halo; 2) a heavy steel shield; 3) a shield with an arrow bouncing off; 4) a round bomb behind a shield; 5) a pale ghostly running figure; 6) a leather boot with a small wing; 7) two circling arrows around a boot; 8) a pair of lungs with wind lines; 9) an hourglass inside a bubble; 10) a glowing round core; 11) a rifle crossed with a sword; 12) a dark stone node with a chain. View of every drawing: colorful interface icon, single bold object, instantly readable at thumbnail size, steel blue, teal and green colors. Style: match the art style of the attached reference image, same pixel size, same colors, same outline, same light, but do not copy its objects. 32-bit era pixel art, every drawing on one shared pixel grid, hard square pixels, no blur, no smooth gradients, no painterly texture, no 3D render. One-pixel warm near-black outline, 4 to 5 shades per color, cool shadows and warm highlights, muted earthy palette, clear silhouette, light from the top-left, dark post-apocalyptic survival mood. No text, no letters, no numbers, no watermark, no lines between cells, no ground, no cast shadow. Background: flat solid #FF00FF magenta everywhere.
```

## Eşyalar

Bugün eşyaların üçte biri iri pikselli, silahlar 3D görünümlü, takılar ise ince çizimli. 113 eşyanın hepsi aynı elden çıksın diye baştan çizilir.

### 16. İlaç ve yiyecek (`Items_Heal`)

Can İksiri, Hız İksiri, Güç İksiri, İlk Yardım Kiti, Bandaj, Panzehir, Konserve, Enerji İçeceği, Zehirli Tüp

```
One picture with exactly 9 separate drawings in 3 rows and 3 columns, equal cells, one drawing centered in each cell, wide empty gaps, nothing touches. In reading order: 1) a round corked flask of crimson liquid; 2) a slim corked vial of cyan liquid; 3) a squat iron-banded bottle of orange liquid; 4) a red metal case with a white cross; 5) a roll of off-white gauze; 6) a small bottle of golden syrup; 7) an opened tin can of beans; 8) a dented blue drink can with a lightning mark; 9) a glass tube of glowing green liquid. View of every drawing: game inventory icon, single object, slight three-quarter angle. Style: match the art style of the attached reference image, same pixel size, same colors, same outline, same light, but do not copy its objects. 32-bit era pixel art, every drawing on one shared pixel grid, hard square pixels, no blur, no smooth gradients, no painterly texture, no 3D render. One-pixel warm near-black outline, 4 to 5 shades per color, cool shadows and warm highlights, muted earthy palette, clear silhouette, light from the top-left, dark post-apocalyptic survival mood. No text, no letters, no numbers, no watermark, no lines between cells, no ground, no cast shadow. Background: flat solid #FF00FF magenta everywhere.
```

### 17. Malzeme 1 (`Items_Material_1`)

Odun, Taş, Hurda, Kumaş, Deri, Halat, Çivi, Yapıştırıcı, Bant

```
One picture with exactly 9 separate drawings in 3 rows and 3 columns, equal cells, one drawing centered in each cell, wide empty gaps, nothing touches. In reading order: 1) three tied logs; 2) a grey rock; 3) a rusty metal sheet; 4) folded grey cloth; 5) a rolled brown hide; 6) a coil of rope; 7) five iron nails; 8) a yellow glue tube; 9) a roll of silver tape. View of every drawing: game inventory icon, single object, slight three-quarter angle. Style: match the art style of the attached reference image, same pixel size, same colors, same outline, same light, but do not copy its objects. 32-bit era pixel art, every drawing on one shared pixel grid, hard square pixels, no blur, no smooth gradients, no painterly texture, no 3D render. One-pixel warm near-black outline, 4 to 5 shades per color, cool shadows and warm highlights, muted earthy palette, clear silhouette, light from the top-left, dark post-apocalyptic survival mood. No text, no letters, no numbers, no watermark, no lines between cells, no ground, no cast shadow. Background: flat solid #FF00FF magenta everywhere.
```

### 18. Malzeme 2 (`Items_Material_2`)

Plastik, Bakır Tel, Elektronik, Askerî Devre Kartı, Akü, Yay, Dişli, Yakıt, Kömür

```
One picture with exactly 9 separate drawings in 3 rows and 3 columns, equal cells, one drawing centered in each cell, wide empty gaps, nothing touches. In reading order: 1) broken colored plastic pieces; 2) a coil of copper wire; 3) a small green circuit with chips; 4) a large green military circuit board; 5) a car battery; 6) a steel spring; 7) a rusty cogwheel; 8) a red fuel can; 9) a lump of black coal. View of every drawing: game inventory icon, single object, slight three-quarter angle. Style: match the art style of the attached reference image, same pixel size, same colors, same outline, same light, but do not copy its objects. 32-bit era pixel art, every drawing on one shared pixel grid, hard square pixels, no blur, no smooth gradients, no painterly texture, no 3D render. One-pixel warm near-black outline, 4 to 5 shades per color, cool shadows and warm highlights, muted earthy palette, clear silhouette, light from the top-left, dark post-apocalyptic survival mood. No text, no letters, no numbers, no watermark, no lines between cells, no ground, no cast shadow. Background: flat solid #FF00FF magenta everywhere.
```

### 19. Bölge malzemeleri (`Items_Region`)

Reçine, Yanık Reçine, Bataklık Demiri, Bataklık Yosunu, Akrep Zehri, Kurutulmuş Deri, Donmuş Balık, Buz Kristali, Karanlık Kristal

```
One picture with exactly 9 separate drawings in 3 rows and 3 columns, equal cells, one drawing centered in each cell, wide empty gaps, nothing touches. In reading order: 1) a lump of golden resin; 2) dark burnt resin with ember spots; 3) a clump of reddish bog iron ore; 4) a tangle of dark olive moss; 5) a vial of yellow venom with a stinger inside; 6) a stretched dried hide; 7) a fish inside an ice block; 8) a pale blue ice crystal; 9) a dark violet crystal. View of every drawing: game inventory icon, single object, slight three-quarter angle. Style: match the art style of the attached reference image, same pixel size, same colors, same outline, same light, but do not copy its objects. 32-bit era pixel art, every drawing on one shared pixel grid, hard square pixels, no blur, no smooth gradients, no painterly texture, no 3D render. One-pixel warm near-black outline, 4 to 5 shades per color, cool shadows and warm highlights, muted earthy palette, clear silhouette, light from the top-left, dark post-apocalyptic survival mood. No text, no letters, no numbers, no watermark, no lines between cells, no ground, no cast shadow. Background: flat solid #00FF00 green everywhere.
```

### 20. Ganimet (`Items_Loot`)

Kemik, Diş, Titan Parçası, Altın Saat, Paslı Anahtar, Barut Kesesi, Altın, Elmas, Kahraman Kartı

```
One picture with exactly 9 separate drawings in 3 rows and 3 columns, equal cells, one drawing centered in each cell, wide empty gaps, nothing touches. In reading order: 1) a cracked bone; 2) a yellowed zombie tooth; 3) black rock with glowing lava cracks; 4) a gold pocket watch; 5) an old rusty key; 6) a small tied powder sack; 7) a pile of gold coins; 8) a cut cyan diamond; 9) a dark playing card with a hooded figure and a gold rim. View of every drawing: game inventory icon, single object, slight three-quarter angle. Style: match the art style of the attached reference image, same pixel size, same colors, same outline, same light, but do not copy its objects. 32-bit era pixel art, every drawing on one shared pixel grid, hard square pixels, no blur, no smooth gradients, no painterly texture, no 3D render. One-pixel warm near-black outline, 4 to 5 shades per color, cool shadows and warm highlights, muted earthy palette, clear silhouette, light from the top-left, dark post-apocalyptic survival mood. No text, no letters, no numbers, no watermark, no lines between cells, no ground, no cast shadow. Background: flat solid #00FF00 green everywhere.
```

### 21. Yakın dövüş silahları (elde de bu görünür) (`Weapons_Melee`)

Bıçak, Çivili Sopa, Katana, El Baltası, Savaş Baltası, Kadim Balta

```
One picture with exactly 6 separate drawings in 6 rows and 1 column, equal cells, one drawing centered in each cell, wide empty gaps, nothing touches. In reading order: 1) a survival knife; 2) a wooden bat with nails; 3) a katana; 4) a hand axe; 5) a heavy two-handed battle axe; 6) an ancient stone axe with a teal glowing rune. View of every drawing: weapon lying perfectly horizontal, handle on the left, tip or barrel pointing right, pure side view. Style: match the art style of the attached reference image, same pixel size, same colors, same outline, same light, but do not copy its objects. 32-bit era pixel art, every drawing on one shared pixel grid, hard square pixels, no blur, no smooth gradients, no painterly texture, no 3D render. One-pixel warm near-black outline, 4 to 5 shades per color, cool shadows and warm highlights, muted earthy palette, clear silhouette, light from the top-left, dark post-apocalyptic survival mood. No text, no letters, no numbers, no watermark, no lines between cells, no ground, no cast shadow. Background: flat solid #FF00FF magenta everywhere.
```

### 22. Ateşli silahlar (elde de bu görünür) (`Weapons_Guns`)

Tabanca, Hafif Makineli, Piyade Tüfeği, Keskin Nişancı, Roketatar

```
One picture with exactly 5 separate drawings in 5 rows and 1 column, equal cells, one drawing centered in each cell, wide empty gaps, nothing touches. In reading order: 1) a worn pistol; 2) a compact submachine gun; 3) an assault rifle with wooden furniture; 4) a long scoped rifle; 5) a shoulder rocket launcher with an olive rocket. View of every drawing: weapon lying perfectly horizontal, handle on the left, tip or barrel pointing right, pure side view. Style: match the art style of the attached reference image, same pixel size, same colors, same outline, same light, but do not copy its objects. 32-bit era pixel art, every drawing on one shared pixel grid, hard square pixels, no blur, no smooth gradients, no painterly texture, no 3D render. One-pixel warm near-black outline, 4 to 5 shades per color, cool shadows and warm highlights, muted earthy palette, clear silhouette, light from the top-left, dark post-apocalyptic survival mood. No text, no letters, no numbers, no watermark, no lines between cells, no ground, no cast shadow. Background: flat solid #FF00FF magenta everywhere.
```

### 23. Etkinlik silahları (elde de bu görünür) (`Weapons_Event`)

Üs Baltası, Kanlı Orak, Son Nefes Orağı, Sürü Pençesi, Hurda Testere, Titan Çekici

```
One picture with exactly 6 separate drawings in 6 rows and 1 column, equal cells, one drawing centered in each cell, wide empty gaps, nothing touches. In reading order: 1) a steel axe with blue runes; 2) a dark scythe with a blood red blade; 3) a bone scythe with an icy cyan blade; 4) a black armored glove with three long claws; 5) a rusty chainsaw; 6) a war hammer of black rock with lava cracks. View of every drawing: weapon lying perfectly horizontal, handle on the left, tip or barrel pointing right, pure side view. Style: match the art style of the attached reference image, same pixel size, same colors, same outline, same light, but do not copy its objects. 32-bit era pixel art, every drawing on one shared pixel grid, hard square pixels, no blur, no smooth gradients, no painterly texture, no 3D render. One-pixel warm near-black outline, 4 to 5 shades per color, cool shadows and warm highlights, muted earthy palette, clear silhouette, light from the top-left, dark post-apocalyptic survival mood. No text, no letters, no numbers, no watermark, no lines between cells, no ground, no cast shadow. Background: flat solid #00FF00 green everywhere.
```

### 24. Aletler (elde de bu görünür) (`Tools`)

Taş Balta, Demir Balta, Taş Kazma, Demir Kazma

```
One picture with exactly 4 separate drawings in 4 rows and 1 column, equal cells, one drawing centered in each cell, wide empty gaps, nothing touches. In reading order: 1) a stone axe tied with cord; 2) an iron woodcutting axe; 3) a stone pickaxe tied with cord; 4) an iron pickaxe. View of every drawing: tool lying perfectly horizontal, handle on the left, tip or barrel pointing right, pure side view. Style: match the art style of the attached reference image, same pixel size, same colors, same outline, same light, but do not copy its objects. 32-bit era pixel art, every drawing on one shared pixel grid, hard square pixels, no blur, no smooth gradients, no painterly texture, no 3D render. One-pixel warm near-black outline, 4 to 5 shades per color, cool shadows and warm highlights, muted earthy palette, clear silhouette, light from the top-left, dark post-apocalyptic survival mood. No text, no letters, no numbers, no watermark, no lines between cells, no ground, no cast shadow. Background: flat solid #FF00FF magenta everywhere.
```

### 25. Yüzükler (`Items_Rings`)

Bakır Yüzük, Avcı Yüzüğü, Titan Yüzüğü, Üs Yüzüğü, Kanlı Ay Yüzüğü, Son Nefes Yüzüğü, Sürü Yüzüğü, Hurda Yüzüğü, Titan Ateşi Yüzüğü

```
One picture with exactly 9 separate drawings in 3 rows and 3 columns, equal cells, one drawing centered in each cell, wide empty gaps, nothing touches. In reading order: 1) a copper ring with a tiny bone; 2) a bronze ring with a blue carved face; 3) a black spiked ring with a dark red eye; 4) a steel ring with a blue square stone; 5) a dark ring with a red moon stone held by claws; 6) a silver skull ring with cyan glow; 7) a black ring shaped like a wolf head; 8) a ring made of a rusty nut and bolt; 9) a cracked lava ring with an orange stone. View of every drawing: game inventory icon, single object, slight three-quarter angle. Style: match the art style of the attached reference image, same pixel size, same colors, same outline, same light, but do not copy its objects. 32-bit era pixel art, every drawing on one shared pixel grid, hard square pixels, no blur, no smooth gradients, no painterly texture, no 3D render. One-pixel warm near-black outline, 4 to 5 shades per color, cool shadows and warm highlights, muted earthy palette, clear silhouette, light from the top-left, dark post-apocalyptic survival mood. No text, no letters, no numbers, no watermark, no lines between cells, no ground, no cast shadow. Background: flat solid #00FF00 green everywhere.
```

### 26. Kolyeler (`Items_Necklaces`)

Muska, Kemik Kolye, Karanlık Kolye, Üs Kolyesi, Kanlı Ay Kolyesi, Son Nefes Kolyesi, Sürü Kolyesi, Hurda Kolyesi, Titan Ateşi Kolyesi

```
One picture with exactly 9 separate drawings in 3 rows and 3 columns, equal cells, one drawing centered in each cell, wide empty gaps, nothing touches. In reading order: 1) a bronze sun amulet with a blue face; 2) a large fang on a leather cord; 3) a black bat-wing pendant with a violet stone; 4) a steel shield pendant with a blue stone; 5) a red teardrop pendant with claws; 6) a small cyan glowing hourglass pendant; 7) a wolf fang pendant with violet smoke; 8) a saw blade pendant with a yellow light; 9) a lava stone pendant on black chains. View of every drawing: game inventory icon, single object, slight three-quarter angle. Style: match the art style of the attached reference image, same pixel size, same colors, same outline, same light, but do not copy its objects. 32-bit era pixel art, every drawing on one shared pixel grid, hard square pixels, no blur, no smooth gradients, no painterly texture, no 3D render. One-pixel warm near-black outline, 4 to 5 shades per color, cool shadows and warm highlights, muted earthy palette, clear silhouette, light from the top-left, dark post-apocalyptic survival mood. No text, no letters, no numbers, no watermark, no lines between cells, no ground, no cast shadow. Background: flat solid #00FF00 green everywhere.
```

### 27. Basit takım (`Armor_Basic`)

Kask, Ceket, Pantolon, Bot

```
One picture with exactly 4 separate drawings in 2 rows and 2 columns, equal cells, one drawing centered in each cell, wide empty gaps, nothing touches. In reading order: 1) a taped old bicycle helmet; 2) a patched canvas vest; 3) patched brown trousers; 4) worn taped leather boots. View of every drawing: game inventory icon, single object, slight three-quarter angle. Style: match the art style of the attached reference image, same pixel size, same colors, same outline, same light, but do not copy its objects. 32-bit era pixel art, every drawing on one shared pixel grid, hard square pixels, no blur, no smooth gradients, no painterly texture, no 3D render. One-pixel warm near-black outline, 4 to 5 shades per color, cool shadows and warm highlights, muted earthy palette, clear silhouette, light from the top-left, dark post-apocalyptic survival mood. No text, no letters, no numbers, no watermark, no lines between cells, no ground, no cast shadow. Background: flat solid #FF00FF magenta everywhere.
```

### 28. Polis takımı (`Armor_Police`)

Kask, Ceket, Pantolon, Bot

```
One picture with exactly 4 separate drawings in 2 rows and 2 columns, equal cells, one drawing centered in each cell, wide empty gaps, nothing touches. In reading order: 1) a navy riot helmet with a visor; 2) a navy armored police vest; 3) navy pants with knee pads; 4) navy combat boots. View of every drawing: game inventory icon, single object, slight three-quarter angle. Style: match the art style of the attached reference image, same pixel size, same colors, same outline, same light, but do not copy its objects. 32-bit era pixel art, every drawing on one shared pixel grid, hard square pixels, no blur, no smooth gradients, no painterly texture, no 3D render. One-pixel warm near-black outline, 4 to 5 shades per color, cool shadows and warm highlights, muted earthy palette, clear silhouette, light from the top-left, dark post-apocalyptic survival mood. No text, no letters, no numbers, no watermark, no lines between cells, no ground, no cast shadow. Background: flat solid #FF00FF magenta everywhere.
```

### 29. Askerî takım (`Armor_Military`)

Kask, Ceket, Pantolon, Bot

```
One picture with exactly 4 separate drawings in 2 rows and 2 columns, equal cells, one drawing centered in each cell, wide empty gaps, nothing touches. In reading order: 1) a camouflage army helmet; 2) an olive army jacket; 3) olive army trousers; 4) olive army boots. View of every drawing: game inventory icon, single object, slight three-quarter angle. Style: match the art style of the attached reference image, same pixel size, same colors, same outline, same light, but do not copy its objects. 32-bit era pixel art, every drawing on one shared pixel grid, hard square pixels, no blur, no smooth gradients, no painterly texture, no 3D render. One-pixel warm near-black outline, 4 to 5 shades per color, cool shadows and warm highlights, muted earthy palette, clear silhouette, light from the top-left, dark post-apocalyptic survival mood. No text, no letters, no numbers, no watermark, no lines between cells, no ground, no cast shadow. Background: flat solid #FF00FF magenta everywhere.
```

### 30. Titan takımı (`Armor_Titan`)

Kask, Ceket, Pantolon, Bot

```
One picture with exactly 4 separate drawings in 2 rows and 2 columns, equal cells, one drawing centered in each cell, wide empty gaps, nothing touches. In reading order: 1) a horned black helmet with lava cracks; 2) black bone plate armor with lava cracks; 3) black plated trousers with fangs; 4) black horned boots with lava cracks. View of every drawing: game inventory icon, single object, slight three-quarter angle. Style: match the art style of the attached reference image, same pixel size, same colors, same outline, same light, but do not copy its objects. 32-bit era pixel art, every drawing on one shared pixel grid, hard square pixels, no blur, no smooth gradients, no painterly texture, no 3D render. One-pixel warm near-black outline, 4 to 5 shades per color, cool shadows and warm highlights, muted earthy palette, clear silhouette, light from the top-left, dark post-apocalyptic survival mood. No text, no letters, no numbers, no watermark, no lines between cells, no ground, no cast shadow. Background: flat solid #FF00FF magenta everywhere.
```

### 31. Araç parçaları ve sandıklar (`Items_Vehicle`)

Motor, Tekerlek, Motosiklet Gövdesi, Araba Gövdesi, Motosiklet Anahtarı, Araba Anahtarı, Ahşap Sandık, Demir Sandık, Askerî Sandık, Basit Çanta, Polis Çantası, Askerî Çanta

```
One picture with exactly 12 separate drawings in 3 rows and 4 columns, equal cells, one drawing centered in each cell, wide empty gaps, nothing touches. In reading order: 1) a small steel engine; 2) an off-road wheel; 3) a rusty motorcycle frame; 4) a rusty car chassis; 5) a motorcycle key with a leather tag; 6) a black car key with a metal tag; 7) a wooden chest; 8) an iron-banded chest; 9) a grey military crate; 10) a brown backpack; 11) a navy backpack; 12) an olive backpack. View of every drawing: game inventory icon, single object, slight three-quarter angle. Style: match the art style of the attached reference image, same pixel size, same colors, same outline, same light, but do not copy its objects. 32-bit era pixel art, every drawing on one shared pixel grid, hard square pixels, no blur, no smooth gradients, no painterly texture, no 3D render. One-pixel warm near-black outline, 4 to 5 shades per color, cool shadows and warm highlights, muted earthy palette, clear silhouette, light from the top-left, dark post-apocalyptic survival mood. No text, no letters, no numbers, no watermark, no lines between cells, no ground, no cast shadow. Background: flat solid #FF00FF magenta everywhere.
```

## Harita nesneleri

Ölçtüm: haritadaki 219 çizimin 78'i yanındakinden iri piksellerle duruyor, en kötüsü beş kat. Aşağıdakiler onların yerine geçer. Öbürleri kalıyor.

### 32. Büyük şelalenin kayalıkları (akan suyu, sisi ve köpüğü ben canlandırıyorum) (`Waterfall_Rocks`)

```
One picture with one drawing: a tall wide cliff of layered mossy grey rock with a broad dry channel in the middle where a waterfall will run, three rock steps inside the channel, ferns and hanging roots on both sides, a half-circle of wet boulders at the bottom, NO water drawn anywhere, the channel is plain dark wet stone. View: huge map object seen from the front and slightly above, wide picture. Style: match the art style of the attached reference image, same pixel size, same colors, same outline, same light, but do not copy its objects. 32-bit era pixel art, every drawing on one shared pixel grid, hard square pixels, no blur, no smooth gradients, no painterly texture, no 3D render. One-pixel warm near-black outline, 4 to 5 shades per color, cool shadows and warm highlights, muted earthy palette, clear silhouette, light from the top-left, dark post-apocalyptic survival mood. No text, no letters, no numbers, no watermark, no lines between cells, no ground, no cast shadow. Background: flat solid #FF00FF magenta everywhere.
```

### 33. Kamp eşyaları (`Map_Camp`)

Kamp ateşi, Tezgâh, Görev panosu, İlaç masası, Yatak, Soba, Köpek kulübesi, Silah askısı, Su fıçısı

```
One picture with exactly 9 separate drawings in 3 rows and 3 columns, equal cells, one drawing centered in each cell, wide empty gaps, nothing touches. In reading order: 1) a cooking pot on a tripod over a stone fire ring, logs without flames; 2) a wooden workbench with tools; 3) a wooden notice board with papers; 4) a small wooden table with medicine bottles; 5) a camp bed with a striped blanket; 6) a black iron stove with firewood; 7) a wooden dog house with a tin roof; 8) a wooden rack with rifles; 9) a wooden barrel full of water. View of every drawing: map object seen from above at a three-quarter angle, front and top both visible, sits on the ground. Style: match the art style of the attached reference image, same pixel size, same colors, same outline, same light, but do not copy its objects. 32-bit era pixel art, every drawing on one shared pixel grid, hard square pixels, no blur, no smooth gradients, no painterly texture, no 3D render. One-pixel warm near-black outline, 4 to 5 shades per color, cool shadows and warm highlights, muted earthy palette, clear silhouette, light from the top-left, dark post-apocalyptic survival mood. No text, no letters, no numbers, no watermark, no lines between cells, no ground, no cast shadow. Background: flat solid #FF00FF magenta everywhere.
```

### 34. Çadırlar (`Map_Tents`)

Zeytin çadır, Yamalı çadır, Brandalı depo, Asker çadırı

```
One picture with exactly 4 separate drawings in 2 rows and 2 columns, equal cells, one drawing centered in each cell, wide empty gaps, nothing touches. In reading order: 1) an olive canvas tent with a warm lamp inside; 2) a patched brown canvas tent; 3) crates under a blue tarp shelter; 4) a small military tent. View of every drawing: map object seen from above at a three-quarter angle, front and top both visible, sits on the ground. Style: match the art style of the attached reference image, same pixel size, same colors, same outline, same light, but do not copy its objects. 32-bit era pixel art, every drawing on one shared pixel grid, hard square pixels, no blur, no smooth gradients, no painterly texture, no 3D render. One-pixel warm near-black outline, 4 to 5 shades per color, cool shadows and warm highlights, muted earthy palette, clear silhouette, light from the top-left, dark post-apocalyptic survival mood. No text, no letters, no numbers, no watermark, no lines between cells, no ground, no cast shadow. Background: flat solid #FF00FF magenta everywhere.
```

### 35. Üs çiti (`Map_Fence`)

Üs kapısı, Tahta çit, Barikat, Pazar tezgâhı

```
One picture with exactly 4 separate drawings in 2 rows and 2 columns, equal cells, one drawing centered in each cell, wide empty gaps, nothing touches. In reading order: 1) a closed double gate of planks and steel with a padlock; 2) a straight section of sharpened plank fence; 3) a barricade of planks and tires; 4) a market stall with crates and a blue cloth roof. View of every drawing: map object seen from above at a three-quarter angle, front and top both visible, sits on the ground, facing straight to the viewer. Style: match the art style of the attached reference image, same pixel size, same colors, same outline, same light, but do not copy its objects. 32-bit era pixel art, every drawing on one shared pixel grid, hard square pixels, no blur, no smooth gradients, no painterly texture, no 3D render. One-pixel warm near-black outline, 4 to 5 shades per color, cool shadows and warm highlights, muted earthy palette, clear silhouette, light from the top-left, dark post-apocalyptic survival mood. No text, no letters, no numbers, no watermark, no lines between cells, no ground, no cast shadow. Background: flat solid #FF00FF magenta everywhere.
```

### 36. Şehir sokağı (`Map_City`)

Durak, Çöp konteyneri, Sokak lambası, Benzin pompası

```
One picture with exactly 4 separate drawings in 2 rows and 2 columns, equal cells, one drawing centered in each cell, wide empty gaps, nothing touches. In reading order: 1) a broken glass bus stop with a bench; 2) an overfilled green dumpster; 3) a tall bent street lamp; 4) an old rusty fuel pump. View of every drawing: map object seen from above at a three-quarter angle, front and top both visible, sits on the ground. Style: match the art style of the attached reference image, same pixel size, same colors, same outline, same light, but do not copy its objects. 32-bit era pixel art, every drawing on one shared pixel grid, hard square pixels, no blur, no smooth gradients, no painterly texture, no 3D render. One-pixel warm near-black outline, 4 to 5 shades per color, cool shadows and warm highlights, muted earthy palette, clear silhouette, light from the top-left, dark post-apocalyptic survival mood. No text, no letters, no numbers, no watermark, no lines between cells, no ground, no cast shadow. Background: flat solid #FF00FF magenta everywhere.
```

### 37. Araç hurdaları (`Map_Wrecks`)

Yanmış araba, Kuma gömülü araba, Cip hurdası, Ters dönmüş cip

```
One picture with exactly 4 separate drawings in 2 rows and 2 columns, equal cells, one drawing centered in each cell, wide empty gaps, nothing touches. In reading order: 1) a burnt-out black car wreck; 2) a rusty car half buried in sand; 3) a destroyed military jeep; 4) an overturned burnt jeep. View of every drawing: map object seen from above at a three-quarter angle, front and top both visible, sits on the ground. Style: match the art style of the attached reference image, same pixel size, same colors, same outline, same light, but do not copy its objects. 32-bit era pixel art, every drawing on one shared pixel grid, hard square pixels, no blur, no smooth gradients, no painterly texture, no 3D render. One-pixel warm near-black outline, 4 to 5 shades per color, cool shadows and warm highlights, muted earthy palette, clear silhouette, light from the top-left, dark post-apocalyptic survival mood. No text, no letters, no numbers, no watermark, no lines between cells, no ground, no cast shadow. Background: flat solid #FF00FF magenta everywhere.
```

### 38. Cephe (`Map_War`)

Mühimmat, Kum torbası yuvası, Radar, Geyik iskeleti

```
One picture with exactly 4 separate drawings in 2 rows and 2 columns, equal cells, one drawing centered in each cell, wide empty gaps, nothing touches. In reading order: 1) stacked olive ammunition crates; 2) a round sandbag nest; 3) a small radar dish on a tripod; 4) a deer skeleton on burnt ground. View of every drawing: map object seen from above at a three-quarter angle, front and top both visible, sits on the ground. Style: match the art style of the attached reference image, same pixel size, same colors, same outline, same light, but do not copy its objects. 32-bit era pixel art, every drawing on one shared pixel grid, hard square pixels, no blur, no smooth gradients, no painterly texture, no 3D render. One-pixel warm near-black outline, 4 to 5 shades per color, cool shadows and warm highlights, muted earthy palette, clear silhouette, light from the top-left, dark post-apocalyptic survival mood. No text, no letters, no numbers, no watermark, no lines between cells, no ground, no cast shadow. Background: flat solid #FF00FF magenta everywhere.
```

### 39. Çöl (`Map_Desert`)

Kaktüs, Eğik tabela, Sığır kafatası, Trafik konileri, Küçük taşlar, Bidon

```
One picture with exactly 6 separate drawings in 2 rows and 3 columns, equal cells, one drawing centered in each cell, wide empty gaps, nothing touches. In reading order: 1) a tall cactus with two arms; 2) a bent rusty road sign without letters; 3) a bleached cow skull in sand; 4) three traffic cones half buried in sand; 5) a few flat grey stones; 6) a rusty red jerry can. View of every drawing: map object seen from above at a three-quarter angle, front and top both visible, sits on the ground. Style: match the art style of the attached reference image, same pixel size, same colors, same outline, same light, but do not copy its objects. 32-bit era pixel art, every drawing on one shared pixel grid, hard square pixels, no blur, no smooth gradients, no painterly texture, no 3D render. One-pixel warm near-black outline, 4 to 5 shades per color, cool shadows and warm highlights, muted earthy palette, clear silhouette, light from the top-left, dark post-apocalyptic survival mood. No text, no letters, no numbers, no watermark, no lines between cells, no ground, no cast shadow. Background: flat solid #00FF00 green everywhere.
```

### 40. Donmuş liman (`Map_Harbor`)

Buzdaki tekne, Buz kayası, Çapa, Karlı fıçılar

```
One picture with exactly 4 separate drawings in 2 rows and 2 columns, equal cells, one drawing centered in each cell, wide empty gaps, nothing touches. In reading order: 1) a small fishing boat locked in ice; 2) a big block of blue ice; 3) a rusty anchor covered with snow; 4) three wooden barrels under snow. View of every drawing: map object seen from above at a three-quarter angle, front and top both visible, sits on the ground. Style: match the art style of the attached reference image, same pixel size, same colors, same outline, same light, but do not copy its objects. 32-bit era pixel art, every drawing on one shared pixel grid, hard square pixels, no blur, no smooth gradients, no painterly texture, no 3D render. One-pixel warm near-black outline, 4 to 5 shades per color, cool shadows and warm highlights, muted earthy palette, clear silhouette, light from the top-left, dark post-apocalyptic survival mood. No text, no letters, no numbers, no watermark, no lines between cells, no ground, no cast shadow. Background: flat solid #FF00FF magenta everywhere.
```

### 41. Yanık orman (`Map_Burnt`)

Yanık ağaç, Yanık çam, Yanık kütük, Tüten kütük, Kor taşlar, Lav kayası

```
One picture with exactly 6 separate drawings in 2 rows and 3 columns, equal cells, one drawing centered in each cell, wide empty gaps, nothing touches. In reading order: 1) a tall leafless charred tree; 2) a tall burnt black pine trunk; 3) a charred stump; 4) a smoldering log with ember cracks; 5) black stones with glowing cracks; 6) a big black rock with orange lava veins. View of every drawing: map object seen from above at a three-quarter angle, front and top both visible, sits on the ground. Style: match the art style of the attached reference image, same pixel size, same colors, same outline, same light, but do not copy its objects. 32-bit era pixel art, every drawing on one shared pixel grid, hard square pixels, no blur, no smooth gradients, no painterly texture, no 3D render. One-pixel warm near-black outline, 4 to 5 shades per color, cool shadows and warm highlights, muted earthy palette, clear silhouette, light from the top-left, dark post-apocalyptic survival mood. No text, no letters, no numbers, no watermark, no lines between cells, no ground, no cast shadow. Background: flat solid #00FF00 green everywhere.
```

### 42. Kara bataklık (`Map_Swamp`)

Yosunlu ağaç, Sazlar, Mantarlı kütük, Zehirli su, Batık kayık, Gizem ağacı

```
One picture with exactly 6 separate drawings in 2 rows and 3 columns, equal cells, one drawing centered in each cell, wide empty gaps, nothing touches. In reading order: 1) a dead twisted tree with hanging moss; 2) a thick clump of swamp reeds; 3) a rotten log with red mushrooms; 4) a round puddle of glowing green slime; 5) a half sunken rowboat; 6) a huge ancient tree with hollow trunk and faint teal light inside. View of every drawing: map object seen from above at a three-quarter angle, front and top both visible, sits on the ground. Style: match the art style of the attached reference image, same pixel size, same colors, same outline, same light, but do not copy its objects. 32-bit era pixel art, every drawing on one shared pixel grid, hard square pixels, no blur, no smooth gradients, no painterly texture, no 3D render. One-pixel warm near-black outline, 4 to 5 shades per color, cool shadows and warm highlights, muted earthy palette, clear silhouette, light from the top-left, dark post-apocalyptic survival mood. No text, no letters, no numbers, no watermark, no lines between cells, no ground, no cast shadow. Background: flat solid #FF00FF magenta everywhere.
```

### 43. Ot ve çiçekler (rüzgârda ben sallandırıyorum) (`Map_Plants`)

Ot 1, Ot 2, Ot 3, Ot 4, Saz 1, Saz 2, Gelincik, Papatya, Peygamber çiçeği, Lavanta, Mantar 1, Mantar 2

```
One picture with exactly 12 separate drawings in 3 rows and 4 columns, equal cells, one drawing centered in each cell, wide empty gaps, nothing touches. In reading order: 1) a dense tuft of grass; 2) a wide tuft of grass; 3) a low tuft of grass; 4) a sparse dry tuft of grass; 5) three cattails; 6) two short cattails; 7) red poppies; 8) white daisies; 9) blue cornflowers; 10) lavender; 11) a pair of red mushrooms; 12) a cluster of small red mushrooms. View of every drawing: map object seen from above at a three-quarter angle, front and top both visible, sits on the ground. Style: match the art style of the attached reference image, same pixel size, same colors, same outline, same light, but do not copy its objects. 32-bit era pixel art, every drawing on one shared pixel grid, hard square pixels, no blur, no smooth gradients, no painterly texture, no 3D render. One-pixel warm near-black outline, 4 to 5 shades per color, cool shadows and warm highlights, muted earthy palette, clear silhouette, light from the top-left, dark post-apocalyptic survival mood. No text, no letters, no numbers, no watermark, no lines between cells, no ground, no cast shadow. Background: flat solid #FF00FF magenta everywhere.
```

## Binalar

Her bina tek görsel. En büyükleri şu an 2-3 kat iri pikselli duruyor.

### 44. Tuğla apartman (`Build_Apartment_1`)

```
One picture with one drawing: a ruined four-storey brown brick apartment block with boarded windows. View: building seen from above at a three-quarter isometric angle, left and right walls and the roof visible, whole building inside the picture. Style: match the art style of the attached reference image, same pixel size, same colors, same outline, same light, but do not copy its objects. 32-bit era pixel art, every drawing on one shared pixel grid, hard square pixels, no blur, no smooth gradients, no painterly texture, no 3D render. One-pixel warm near-black outline, 4 to 5 shades per color, cool shadows and warm highlights, muted earthy palette, clear silhouette, light from the top-left, dark post-apocalyptic survival mood. No text, no letters, no numbers, no watermark, no lines between cells, no ground, no cast shadow. Background: flat solid #FF00FF magenta everywhere.
```

### 45. Balkonlu apartman (`Build_Apartment_2`)

```
One picture with one drawing: a ruined three-storey cream apartment block with balconies. View: building seen from above at a three-quarter isometric angle, left and right walls and the roof visible, whole building inside the picture. Style: match the art style of the attached reference image, same pixel size, same colors, same outline, same light, but do not copy its objects. 32-bit era pixel art, every drawing on one shared pixel grid, hard square pixels, no blur, no smooth gradients, no painterly texture, no 3D render. One-pixel warm near-black outline, 4 to 5 shades per color, cool shadows and warm highlights, muted earthy palette, clear silhouette, light from the top-left, dark post-apocalyptic survival mood. No text, no letters, no numbers, no watermark, no lines between cells, no ground, no cast shadow. Background: flat solid #FF00FF magenta everywhere.
```

### 46. İki katlı ev (`Build_House_1`)

```
One picture with one drawing: a ruined two-storey wooden house with broken roof tiles and ivy. View: building seen from above at a three-quarter isometric angle, left and right walls and the roof visible, whole building inside the picture. Style: match the art style of the attached reference image, same pixel size, same colors, same outline, same light, but do not copy its objects. 32-bit era pixel art, every drawing on one shared pixel grid, hard square pixels, no blur, no smooth gradients, no painterly texture, no 3D render. One-pixel warm near-black outline, 4 to 5 shades per color, cool shadows and warm highlights, muted earthy palette, clear silhouette, light from the top-left, dark post-apocalyptic survival mood. No text, no letters, no numbers, no watermark, no lines between cells, no ground, no cast shadow. Background: flat solid #FF00FF magenta everywhere.
```

### 47. Bacalı ev (`Build_House_2`)

```
One picture with one drawing: a ruined one-storey wooden house with a brick chimney and boarded windows. View: building seen from above at a three-quarter isometric angle, left and right walls and the roof visible, whole building inside the picture. Style: match the art style of the attached reference image, same pixel size, same colors, same outline, same light, but do not copy its objects. 32-bit era pixel art, every drawing on one shared pixel grid, hard square pixels, no blur, no smooth gradients, no painterly texture, no 3D render. One-pixel warm near-black outline, 4 to 5 shades per color, cool shadows and warm highlights, muted earthy palette, clear silhouette, light from the top-left, dark post-apocalyptic survival mood. No text, no letters, no numbers, no watermark, no lines between cells, no ground, no cast shadow. Background: flat solid #FF00FF magenta everywhere.
```

### 48. Çiftlik evi (`Build_House_3`)

```
One picture with one drawing: a ruined wide farmhouse with a broken fence. View: building seen from above at a three-quarter isometric angle, left and right walls and the roof visible, whole building inside the picture. Style: match the art style of the attached reference image, same pixel size, same colors, same outline, same light, but do not copy its objects. 32-bit era pixel art, every drawing on one shared pixel grid, hard square pixels, no blur, no smooth gradients, no painterly texture, no 3D render. One-pixel warm near-black outline, 4 to 5 shades per color, cool shadows and warm highlights, muted earthy palette, clear silhouette, light from the top-left, dark post-apocalyptic survival mood. No text, no letters, no numbers, no watermark, no lines between cells, no ground, no cast shadow. Background: flat solid #FF00FF magenta everywhere.
```

### 49. Karakol (`Build_Police`)

```
One picture with one drawing: an abandoned two-storey police station with a blue stripe, no letters. View: building seen from above at a three-quarter isometric angle, left and right walls and the roof visible, whole building inside the picture. Style: match the art style of the attached reference image, same pixel size, same colors, same outline, same light, but do not copy its objects. 32-bit era pixel art, every drawing on one shared pixel grid, hard square pixels, no blur, no smooth gradients, no painterly texture, no 3D render. One-pixel warm near-black outline, 4 to 5 shades per color, cool shadows and warm highlights, muted earthy palette, clear silhouette, light from the top-left, dark post-apocalyptic survival mood. No text, no letters, no numbers, no watermark, no lines between cells, no ground, no cast shadow. Background: flat solid #FF00FF magenta everywhere.
```

### 50. Sarı tenteli dükkân (`Build_Shop_1`)

```
One picture with one drawing: an abandoned corner shop with a torn yellow awning, blank sign. View: building seen from above at a three-quarter isometric angle, left and right walls and the roof visible, whole building inside the picture. Style: match the art style of the attached reference image, same pixel size, same colors, same outline, same light, but do not copy its objects. 32-bit era pixel art, every drawing on one shared pixel grid, hard square pixels, no blur, no smooth gradients, no painterly texture, no 3D render. One-pixel warm near-black outline, 4 to 5 shades per color, cool shadows and warm highlights, muted earthy palette, clear silhouette, light from the top-left, dark post-apocalyptic survival mood. No text, no letters, no numbers, no watermark, no lines between cells, no ground, no cast shadow. Background: flat solid #FF00FF magenta everywhere.
```

### 51. Kırmızı tenteli dükkân (`Build_Shop_2`)

```
One picture with one drawing: an abandoned corner shop with a red and white striped awning, blank sign. View: building seen from above at a three-quarter isometric angle, left and right walls and the roof visible, whole building inside the picture. Style: match the art style of the attached reference image, same pixel size, same colors, same outline, same light, but do not copy its objects. 32-bit era pixel art, every drawing on one shared pixel grid, hard square pixels, no blur, no smooth gradients, no painterly texture, no 3D render. One-pixel warm near-black outline, 4 to 5 shades per color, cool shadows and warm highlights, muted earthy palette, clear silhouette, light from the top-left, dark post-apocalyptic survival mood. No text, no letters, no numbers, no watermark, no lines between cells, no ground, no cast shadow. Background: flat solid #FF00FF magenta everywhere.
```

### 52. Benzin istasyonu (`Build_Gas_Station`)

```
One picture with one drawing: an abandoned gas station with a rusty canopy and two pumps, blank sign. View: building seen from above at a three-quarter isometric angle, left and right walls and the roof visible, whole building inside the picture. Style: match the art style of the attached reference image, same pixel size, same colors, same outline, same light, but do not copy its objects. 32-bit era pixel art, every drawing on one shared pixel grid, hard square pixels, no blur, no smooth gradients, no painterly texture, no 3D render. One-pixel warm near-black outline, 4 to 5 shades per color, cool shadows and warm highlights, muted earthy palette, clear silhouette, light from the top-left, dark post-apocalyptic survival mood. No text, no letters, no numbers, no watermark, no lines between cells, no ground, no cast shadow. Background: flat solid #FF00FF magenta everywhere.
```

### 53. Hastane (`Build_Hospital`)

```
One picture with one drawing: an abandoned hospital entrance with a red cross and a crashed ambulance. View: building seen from above at a three-quarter isometric angle, left and right walls and the roof visible, whole building inside the picture. Style: match the art style of the attached reference image, same pixel size, same colors, same outline, same light, but do not copy its objects. 32-bit era pixel art, every drawing on one shared pixel grid, hard square pixels, no blur, no smooth gradients, no painterly texture, no 3D render. One-pixel warm near-black outline, 4 to 5 shades per color, cool shadows and warm highlights, muted earthy palette, clear silhouette, light from the top-left, dark post-apocalyptic survival mood. No text, no letters, no numbers, no watermark, no lines between cells, no ground, no cast shadow. Background: flat solid #FF00FF magenta everywhere.
```

### 54. Hangar (`Build_Hangar`)

```
One picture with one drawing: a rusty corrugated metal hangar with an open door. View: building seen from above at a three-quarter isometric angle, left and right walls and the roof visible, whole building inside the picture. Style: match the art style of the attached reference image, same pixel size, same colors, same outline, same light, but do not copy its objects. 32-bit era pixel art, every drawing on one shared pixel grid, hard square pixels, no blur, no smooth gradients, no painterly texture, no 3D render. One-pixel warm near-black outline, 4 to 5 shades per color, cool shadows and warm highlights, muted earthy palette, clear silhouette, light from the top-left, dark post-apocalyptic survival mood. No text, no letters, no numbers, no watermark, no lines between cells, no ground, no cast shadow. Background: flat solid #FF00FF magenta everywhere.
```

### 55. Sığınak (`Build_Bunker`)

```
One picture with one drawing: a concrete military bunker with sandbags and a camouflage net. View: building seen from above at a three-quarter isometric angle, left and right walls and the roof visible, whole building inside the picture. Style: match the art style of the attached reference image, same pixel size, same colors, same outline, same light, but do not copy its objects. 32-bit era pixel art, every drawing on one shared pixel grid, hard square pixels, no blur, no smooth gradients, no painterly texture, no 3D render. One-pixel warm near-black outline, 4 to 5 shades per color, cool shadows and warm highlights, muted earthy palette, clear silhouette, light from the top-left, dark post-apocalyptic survival mood. No text, no letters, no numbers, no watermark, no lines between cells, no ground, no cast shadow. Background: flat solid #FF00FF magenta everywhere.
```

### 56. Gözetleme kulesi (`Build_Watchtower`)

```
One picture with one drawing: a wooden military watchtower with a searchlight and a ladder. View: building seen from above at a three-quarter isometric angle, left and right walls and the roof visible, whole building inside the picture. Style: match the art style of the attached reference image, same pixel size, same colors, same outline, same light, but do not copy its objects. 32-bit era pixel art, every drawing on one shared pixel grid, hard square pixels, no blur, no smooth gradients, no painterly texture, no 3D render. One-pixel warm near-black outline, 4 to 5 shades per color, cool shadows and warm highlights, muted earthy palette, clear silhouette, light from the top-left, dark post-apocalyptic survival mood. No text, no letters, no numbers, no watermark, no lines between cells, no ground, no cast shadow. Background: flat solid #FF00FF magenta everywhere.
```

### 57. Köhne kule (`Build_Tower`)

```
One picture with one drawing: a crooked abandoned wooden watchtower with a broken cabin. View: building seen from above at a three-quarter isometric angle, left and right walls and the roof visible, whole building inside the picture. Style: match the art style of the attached reference image, same pixel size, same colors, same outline, same light, but do not copy its objects. 32-bit era pixel art, every drawing on one shared pixel grid, hard square pixels, no blur, no smooth gradients, no painterly texture, no 3D render. One-pixel warm near-black outline, 4 to 5 shades per color, cool shadows and warm highlights, muted earthy palette, clear silhouette, light from the top-left, dark post-apocalyptic survival mood. No text, no letters, no numbers, no watermark, no lines between cells, no ground, no cast shadow. Background: flat solid #FF00FF magenta everywhere.
```

### 58. Bataklık kulübesi (`Build_Swamp_Shack`)

```
One picture with one drawing: a rotten wooden shack on stilts with hanging moss. View: building seen from above at a three-quarter isometric angle, left and right walls and the roof visible, whole building inside the picture. Style: match the art style of the attached reference image, same pixel size, same colors, same outline, same light, but do not copy its objects. 32-bit era pixel art, every drawing on one shared pixel grid, hard square pixels, no blur, no smooth gradients, no painterly texture, no 3D render. One-pixel warm near-black outline, 4 to 5 shades per color, cool shadows and warm highlights, muted earthy palette, clear silhouette, light from the top-left, dark post-apocalyptic survival mood. No text, no letters, no numbers, no watermark, no lines between cells, no ground, no cast shadow. Background: flat solid #FF00FF magenta everywhere.
```

### 59. Fenerli kulübe (`Build_Swamp_House`)

```
One picture with one drawing: a tall leaning swamp house on stilts with one warm window. View: building seen from above at a three-quarter isometric angle, left and right walls and the roof visible, whole building inside the picture. Style: match the art style of the attached reference image, same pixel size, same colors, same outline, same light, but do not copy its objects. 32-bit era pixel art, every drawing on one shared pixel grid, hard square pixels, no blur, no smooth gradients, no painterly texture, no 3D render. One-pixel warm near-black outline, 4 to 5 shades per color, cool shadows and warm highlights, muted earthy palette, clear silhouette, light from the top-left, dark post-apocalyptic survival mood. No text, no letters, no numbers, no watermark, no lines between cells, no ground, no cast shadow. Background: flat solid #FF00FF magenta everywhere.
```

### 60. Liman konteynerleri (`Build_Containers`)

```
One picture with one drawing: stacked shipping containers under snow next to a broken pier. View: building seen from above at a three-quarter isometric angle, left and right walls and the roof visible, whole building inside the picture. Style: match the art style of the attached reference image, same pixel size, same colors, same outline, same light, but do not copy its objects. 32-bit era pixel art, every drawing on one shared pixel grid, hard square pixels, no blur, no smooth gradients, no painterly texture, no 3D render. One-pixel warm near-black outline, 4 to 5 shades per color, cool shadows and warm highlights, muted earthy palette, clear silhouette, light from the top-left, dark post-apocalyptic survival mood. No text, no letters, no numbers, no watermark, no lines between cells, no ground, no cast shadow. Background: flat solid #FF00FF magenta everywhere.
```

### 61. Helikopter pisti (`Build_Helipad`)

```
One picture with one drawing: a round dark helicopter landing pad with an orange ring and small lamps, lying flat on the ground, a plain white cross mark in the middle. View: building seen from above at a three-quarter isometric angle, left and right walls and the roof visible, whole building inside the picture. Style: match the art style of the attached reference image, same pixel size, same colors, same outline, same light, but do not copy its objects. 32-bit era pixel art, every drawing on one shared pixel grid, hard square pixels, no blur, no smooth gradients, no painterly texture, no 3D render. One-pixel warm near-black outline, 4 to 5 shades per color, cool shadows and warm highlights, muted earthy palette, clear silhouette, light from the top-left, dark post-apocalyptic survival mood. No text, no letters, no numbers, no watermark, no lines between cells, no ground, no cast shadow. Background: flat solid #FF00FF magenta everywhere.
```

## Büyük menü parçaları

Pencere, düğme ve yuva çerçeveleri. Hepsi aynı demirden, aynı köşeden.

### 62. Düğmeler (`Panel_Buttons`)

Ana düğme, Sade düğme, Tehlike düğmesi, Kapalı düğme

```
One picture with exactly 4 separate drawings in 4 rows and 1 column, equal cells, one drawing centered in each cell, wide empty gaps, nothing touches. In reading order: 1) olive green painted steel with worn edges; 2) dark grey steel; 3) dark red painted steel; 4) dull faded grey steel. View of every drawing: wide empty game button plate, flat front view, four times wider than tall, identical shape and size, empty center. Style: match the art style of the attached reference image, same pixel size, same colors, same outline, same light, but do not copy its objects. 32-bit era pixel art, every drawing on one shared pixel grid, hard square pixels, no blur, no smooth gradients, no painterly texture, no 3D render. One-pixel warm near-black outline, 4 to 5 shades per color, cool shadows and warm highlights, muted earthy palette, clear silhouette, light from the top-left, dark post-apocalyptic survival mood. No text, no letters, no numbers, no watermark, no lines between cells, no ground, no cast shadow. Background: flat solid #FF00FF magenta everywhere.
```

### 63. Eşya yuvaları (`Panel_Slots`)

Sıradan, İyi, Nadir, Destansı, Efsane, Kilitli

```
One picture with exactly 6 separate drawings in 2 rows and 3 columns, equal cells, one drawing centered in each cell, wide empty gaps, nothing touches. In reading order: 1) grey steel rim; 2) green enamel rim; 3) blue enamel rim; 4) violet enamel rim; 5) golden rim; 6) dark rim with a small chain. View of every drawing: empty square item slot frame, flat front view, dark empty center, identical shape and size, only the rim color changes. Style: match the art style of the attached reference image, same pixel size, same colors, same outline, same light, but do not copy its objects. 32-bit era pixel art, every drawing on one shared pixel grid, hard square pixels, no blur, no smooth gradients, no painterly texture, no 3D render. One-pixel warm near-black outline, 4 to 5 shades per color, cool shadows and warm highlights, muted earthy palette, clear silhouette, light from the top-left, dark post-apocalyptic survival mood. No text, no letters, no numbers, no watermark, no lines between cells, no ground, no cast shadow. Background: flat solid #00FF00 green everywhere.
```

### 64. Pencereler (`Panel_Windows`)

Pencere, Kart

```
One picture with exactly 2 separate drawings in 2 rows and 1 column, equal cells, one drawing centered in each cell, wide empty gaps, nothing touches. In reading order: 1) window frame with a slim title strip on top; 2) simpler thin card frame without a title strip. View of every drawing: wide empty game window panel, flat front view, thin dark steel frame with small rivets in the corners, plain dark empty center. Style: match the art style of the attached reference image, same pixel size, same colors, same outline, same light, but do not copy its objects. 32-bit era pixel art, every drawing on one shared pixel grid, hard square pixels, no blur, no smooth gradients, no painterly texture, no 3D render. One-pixel warm near-black outline, 4 to 5 shades per color, cool shadows and warm highlights, muted earthy palette, clear silhouette, light from the top-left, dark post-apocalyptic survival mood. No text, no letters, no numbers, no watermark, no lines between cells, no ground, no cast shadow. Background: flat solid #FF00FF magenta everywhere.
```

### 65. Yuvarlak düğme tabanları (`Panel_Round`)

Saldırı, Yetenek, Kullan, Beklemede

```
One picture with exactly 4 separate drawings in 2 rows and 2 columns, equal cells, one drawing centered in each cell, wide empty gaps, nothing touches. In reading order: 1) large dark steel ring with a warm orange inner line; 2) dark steel ring with a teal inner line; 3) dark steel ring with a cream inner line; 4) dull grey ring. View of every drawing: empty round game button base, flat front view, identical size, empty dark center. Style: match the art style of the attached reference image, same pixel size, same colors, same outline, same light, but do not copy its objects. 32-bit era pixel art, every drawing on one shared pixel grid, hard square pixels, no blur, no smooth gradients, no painterly texture, no 3D render. One-pixel warm near-black outline, 4 to 5 shades per color, cool shadows and warm highlights, muted earthy palette, clear silhouette, light from the top-left, dark post-apocalyptic survival mood. No text, no letters, no numbers, no watermark, no lines between cells, no ground, no cast shadow. Background: flat solid #FF00FF magenta everywhere.
```

### 66. Mağaza (`Shop_Goods`)

Elmas 1, Elmas 2, Elmas 3, Elmas 4, Elmas 5, Elmas 6, Başlangıç paketi, Gelişim paketi, Savaş paketi

```
One picture with exactly 9 separate drawings in 3 rows and 3 columns, equal cells, one drawing centered in each cell, wide empty gaps, nothing touches. In reading order: 1) three cyan diamonds; 2) a small heap of cyan diamonds; 3) a leather sack full of cyan diamonds; 4) a wooden crate full of cyan diamonds; 5) an open chest full of cyan diamonds; 6) a giant pile of cyan diamonds with a golden chest; 7) an olive backpack with coins and a medkit; 8) an open green military case with coins and diamonds; 9) an open black weapon case with a rifle. View of every drawing: colorful interface icon, single bold object, instantly readable at thumbnail size. Style: match the art style of the attached reference image, same pixel size, same colors, same outline, same light, but do not copy its objects. 32-bit era pixel art, every drawing on one shared pixel grid, hard square pixels, no blur, no smooth gradients, no painterly texture, no 3D render. One-pixel warm near-black outline, 4 to 5 shades per color, cool shadows and warm highlights, muted earthy palette, clear silhouette, light from the top-left, dark post-apocalyptic survival mood. No text, no letters, no numbers, no watermark, no lines between cells, no ground, no cast shadow. Background: flat solid #00FF00 green everywhere.
```

### 67. Kart ve biletler (`Shop_Cards`)

Haftalık kart, Aylık kart, Premium bilet, Vip bilet, Kasa kapalı, Kasa açık, Hediye kapalı, Hediye açık, Yeniden doğuş

```
One picture with exactly 9 separate drawings in 3 rows and 3 columns, equal cells, one drawing centered in each cell, wide empty gaps, nothing touches. In reading order: 1) a silver card with a diamond; 2) a golden card with a diamond; 3) a red ticket with a crown; 4) a violet ticket with a wing; 5) a closed black chest with red glowing seams; 6) the same black chest open with bright light inside; 7) a closed black gift box with a red ribbon; 8) the same gift box open with sparks; 9) a red heart inside a circular green arrow. View of every drawing: colorful interface icon, single bold object, instantly readable at thumbnail size. Style: match the art style of the attached reference image, same pixel size, same colors, same outline, same light, but do not copy its objects. 32-bit era pixel art, every drawing on one shared pixel grid, hard square pixels, no blur, no smooth gradients, no painterly texture, no 3D render. One-pixel warm near-black outline, 4 to 5 shades per color, cool shadows and warm highlights, muted earthy palette, clear silhouette, light from the top-left, dark post-apocalyptic survival mood. No text, no letters, no numbers, no watermark, no lines between cells, no ground, no cast shadow. Background: flat solid #00FF00 green everywhere.
```

### 68. Klan kalkanları (`Clan_Shields`)

Kademe 1, Kademe 2, Kademe 3, Kademe 4, Kademe 5, Kademe 6, Kademe 7, Kademe 8, Kademe 9

```
One picture with exactly 9 separate drawings in 3 rows and 3 columns, equal cells, one drawing centered in each cell, wide empty gaps, nothing touches. In reading order: 1) plain wooden shield; 2) wooden shield with crossed nails; 3) dark iron shield with a small skull; 4) steel shield with two sabers; 5) steel shield with crossed swords and a red ribbon; 6) black shield with bat wings and a red stone; 7) black shield with bat wings, chains and an ember stone; 8) golden rimmed black shield with wings and a crown; 9) golden crowned shield with burning wings. View of every drawing: clan emblem, empty shield center, each one richer than the previous. Style: match the art style of the attached reference image, same pixel size, same colors, same outline, same light, but do not copy its objects. 32-bit era pixel art, every drawing on one shared pixel grid, hard square pixels, no blur, no smooth gradients, no painterly texture, no 3D render. One-pixel warm near-black outline, 4 to 5 shades per color, cool shadows and warm highlights, muted earthy palette, clear silhouette, light from the top-left, dark post-apocalyptic survival mood. No text, no letters, no numbers, no watermark, no lines between cells, no ground, no cast shadow. Background: flat solid #FF00FF magenta everywhere.
```

### 69. Profil çerçeveleri (`Frames_Profile`)

Demir, 10. seviye, 25. seviye, 50. seviye, Kanlı Ay, 1. sezon

```
One picture with exactly 6 separate drawings in 2 rows and 3 columns, equal cells, one drawing centered in each cell, wide empty gaps, nothing touches. In reading order: 1) riveted grey iron; 2) hammered bronze with two small swords on top; 3) silver with blue stones; 4) gold with red stones and small flames; 5) dark red thorns with a red moon on top; 6) black steel with violet and cyan stones. View of every drawing: square avatar frame, border only, border about 12 percent thick, empty center in the background color, identical size. Style: match the art style of the attached reference image, same pixel size, same colors, same outline, same light, but do not copy its objects. 32-bit era pixel art, every drawing on one shared pixel grid, hard square pixels, no blur, no smooth gradients, no painterly texture, no 3D render. One-pixel warm near-black outline, 4 to 5 shades per color, cool shadows and warm highlights, muted earthy palette, clear silhouette, light from the top-left, dark post-apocalyptic survival mood. No text, no letters, no numbers, no watermark, no lines between cells, no ground, no cast shadow. Background: flat solid #00FF00 green everywhere.
```

### 70. Sezon çerçeveleri, Ocak-Haziran (`Frames_Season_1`)

Ocak, Şubat, Mart, Nisan, Mayıs, Haziran

```
One picture with exactly 6 separate drawings in 2 rows and 3 columns, equal cells, one drawing centered in each cell, wide empty gaps, nothing touches. In reading order: 1) cracked blue glacier ice blocks with frozen chains and icicles hanging from the top edge, pale cyan glow; 2) grey wolf fur trim and claw-scratched dark iron, a small wolf skull at the top center, snow on the upper edge; 3) toxic green vines with small thorny flowers wrapped around rusty pipes, dripping acid drops at the bottom; 4) charred black wood with glowing orange ember cracks, a phoenix feather crest at the top center; 5) riveted gunmetal plates with bullet dents and brass cartridges along the sides, a small bomb fin crest at the top; 6) sun-bleached sandstone with golden scarab at the top center and wind-blown sand along the edges. View of every drawing: square avatar frame, border only, border about 12 percent thick, empty center in the background color, identical size. Style: match the art style of the attached reference image, same pixel size, same colors, same outline, same light, but do not copy its objects. 32-bit era pixel art, every drawing on one shared pixel grid, hard square pixels, no blur, no smooth gradients, no painterly texture, no 3D render. One-pixel warm near-black outline, 4 to 5 shades per color, cool shadows and warm highlights, muted earthy palette, clear silhouette, light from the top-left, dark post-apocalyptic survival mood. No text, no letters, no numbers, no watermark, no lines between cells, no ground, no cast shadow. Background: flat solid #FF00FF magenta everywhere.
```

### 71. Sezon çerçeveleri, Temmuz-Aralık (`Frames_Season_2`)

Temmuz, Ağustos, Eylül, Ekim, Kasım, Aralık

```
One picture with exactly 6 separate drawings in 2 rows and 3 columns, equal cells, one drawing centered in each cell, wide empty gaps, nothing touches. In reading order: 1) black asphalt and red hot chrome exhaust pipes, a flaming wheel crest at the top center; 2) massive cracked stone and bronze bands with titan claw marks, a horned titan skull at the top center; 3) welded scrap metal, gears and copper wires, a crown made of rusty nails and bolts at the top center; 4) dark purple wood with orange glowing pumpkins and a crossed scythe crest at the top center; 5) mossy black bog wood with twisted roots, small teal fireflies and hanging swamp grass; 6) midnight blue steel with golden stars, a clock face crest at the top center showing no numbers. View of every drawing: square avatar frame, border only, border about 12 percent thick, empty center in the background color, identical size. Style: match the art style of the attached reference image, same pixel size, same colors, same outline, same light, but do not copy its objects. 32-bit era pixel art, every drawing on one shared pixel grid, hard square pixels, no blur, no smooth gradients, no painterly texture, no 3D render. One-pixel warm near-black outline, 4 to 5 shades per color, cool shadows and warm highlights, muted earthy palette, clear silhouette, light from the top-left, dark post-apocalyptic survival mood. No text, no letters, no numbers, no watermark, no lines between cells, no ground, no cast shadow. Background: flat solid #00FF00 green everywhere.
```

## Ağaçların dört mevsimi

Dört ağaç aynı gövdeyle yan yana çizilmeli, yoksa mevsim geçerken ağaç zıplar.

### 72. Meşe (`Tree_Oak`)

İlkbahar, Yaz, Sonbahar, Kış

```
One picture with exactly 4 separate drawings in 1 row and 4 columns, equal cells, one drawing centered in each cell, wide empty gaps, nothing touches. In reading order: 1) a wide old oak tree with a thick trunk in spring, fresh light green leaves and tiny pale blossoms; 2) a wide old oak tree with a thick trunk in summer, dense deep green leaves; 3) a wide old oak tree with a thick trunk in autumn, thin orange and red leaves; 4) a wide old oak tree with a thick trunk in winter, bare branches with snow. View of every drawing: map object seen from above at a three-quarter angle, front and top both visible, sits on the ground, the same tree four times with exactly the same trunk and branches, only the leaves change. Style: match the art style of the attached reference image, same pixel size, same colors, same outline, same light, but do not copy its objects. 32-bit era pixel art, every drawing on one shared pixel grid, hard square pixels, no blur, no smooth gradients, no painterly texture, no 3D render. One-pixel warm near-black outline, 4 to 5 shades per color, cool shadows and warm highlights, muted earthy palette, clear silhouette, light from the top-left, dark post-apocalyptic survival mood. No text, no letters, no numbers, no watermark, no lines between cells, no ground, no cast shadow. Background: flat solid #FF00FF magenta everywhere.
```

### 73. Eğik meşe (`Tree_Oak_Leaning`)

İlkbahar, Yaz, Sonbahar, Kış

```
One picture with exactly 4 separate drawings in 1 row and 4 columns, equal cells, one drawing centered in each cell, wide empty gaps, nothing touches. In reading order: 1) a leaning gnarled oak tree in spring, fresh light green leaves and tiny pale blossoms; 2) a leaning gnarled oak tree in summer, dense deep green leaves; 3) a leaning gnarled oak tree in autumn, thin orange and red leaves; 4) a leaning gnarled oak tree in winter, bare branches with snow. View of every drawing: map object seen from above at a three-quarter angle, front and top both visible, sits on the ground, the same tree four times with exactly the same trunk and branches, only the leaves change. Style: match the art style of the attached reference image, same pixel size, same colors, same outline, same light, but do not copy its objects. 32-bit era pixel art, every drawing on one shared pixel grid, hard square pixels, no blur, no smooth gradients, no painterly texture, no 3D render. One-pixel warm near-black outline, 4 to 5 shades per color, cool shadows and warm highlights, muted earthy palette, clear silhouette, light from the top-left, dark post-apocalyptic survival mood. No text, no letters, no numbers, no watermark, no lines between cells, no ground, no cast shadow. Background: flat solid #FF00FF magenta everywhere.
```

### 74. Genç meşe (`Tree_Oak_Young`)

İlkbahar, Yaz, Sonbahar, Kış

```
One picture with exactly 4 separate drawings in 1 row and 4 columns, equal cells, one drawing centered in each cell, wide empty gaps, nothing touches. In reading order: 1) a slim young oak tree in spring, fresh light green leaves and tiny pale blossoms; 2) a slim young oak tree in summer, dense deep green leaves; 3) a slim young oak tree in autumn, thin orange and red leaves; 4) a slim young oak tree in winter, bare branches with snow. View of every drawing: map object seen from above at a three-quarter angle, front and top both visible, sits on the ground, the same tree four times with exactly the same trunk and branches, only the leaves change. Style: match the art style of the attached reference image, same pixel size, same colors, same outline, same light, but do not copy its objects. 32-bit era pixel art, every drawing on one shared pixel grid, hard square pixels, no blur, no smooth gradients, no painterly texture, no 3D render. One-pixel warm near-black outline, 4 to 5 shades per color, cool shadows and warm highlights, muted earthy palette, clear silhouette, light from the top-left, dark post-apocalyptic survival mood. No text, no letters, no numbers, no watermark, no lines between cells, no ground, no cast shadow. Background: flat solid #FF00FF magenta everywhere.
```

### 75. Çam (`Tree_Pine`)

İlkbahar, Yaz, Sonbahar, Kış

```
One picture with exactly 4 separate drawings in 1 row and 4 columns, equal cells, one drawing centered in each cell, wide empty gaps, nothing touches. In reading order: 1) a dense pine tree, green in every season with snow only in winter in spring, fresh light green leaves and tiny pale blossoms; 2) a dense pine tree, green in every season with snow only in winter in summer, dense deep green leaves; 3) a dense pine tree, green in every season with snow only in winter in autumn, thin orange and red leaves; 4) a dense pine tree, green in every season with snow only in winter in winter, bare branches with snow. View of every drawing: map object seen from above at a three-quarter angle, front and top both visible, sits on the ground, the same tree four times with exactly the same trunk and branches, only the leaves change. Style: match the art style of the attached reference image, same pixel size, same colors, same outline, same light, but do not copy its objects. 32-bit era pixel art, every drawing on one shared pixel grid, hard square pixels, no blur, no smooth gradients, no painterly texture, no 3D render. One-pixel warm near-black outline, 4 to 5 shades per color, cool shadows and warm highlights, muted earthy palette, clear silhouette, light from the top-left, dark post-apocalyptic survival mood. No text, no letters, no numbers, no watermark, no lines between cells, no ground, no cast shadow. Background: flat solid #FF00FF magenta everywhere.
```

### 76. Yaşlı çam (`Tree_Pine_Old`)

İlkbahar, Yaz, Sonbahar, Kış

```
One picture with exactly 4 separate drawings in 1 row and 4 columns, equal cells, one drawing centered in each cell, wide empty gaps, nothing touches. In reading order: 1) a tall thin half-dead pine tree, green in every season with snow only in winter in spring, fresh light green leaves and tiny pale blossoms; 2) a tall thin half-dead pine tree, green in every season with snow only in winter in summer, dense deep green leaves; 3) a tall thin half-dead pine tree, green in every season with snow only in winter in autumn, thin orange and red leaves; 4) a tall thin half-dead pine tree, green in every season with snow only in winter in winter, bare branches with snow. View of every drawing: map object seen from above at a three-quarter angle, front and top both visible, sits on the ground, the same tree four times with exactly the same trunk and branches, only the leaves change. Style: match the art style of the attached reference image, same pixel size, same colors, same outline, same light, but do not copy its objects. 32-bit era pixel art, every drawing on one shared pixel grid, hard square pixels, no blur, no smooth gradients, no painterly texture, no 3D render. One-pixel warm near-black outline, 4 to 5 shades per color, cool shadows and warm highlights, muted earthy palette, clear silhouette, light from the top-left, dark post-apocalyptic survival mood. No text, no letters, no numbers, no watermark, no lines between cells, no ground, no cast shadow. Background: flat solid #FF00FF magenta everywhere.
```

### 77. Huş (`Tree_Birch`)

İlkbahar, Yaz, Sonbahar, Kış

```
One picture with exactly 4 separate drawings in 1 row and 4 columns, equal cells, one drawing centered in each cell, wide empty gaps, nothing touches. In reading order: 1) a birch tree with two white trunks in spring, fresh light green leaves and tiny pale blossoms; 2) a birch tree with two white trunks in summer, dense deep green leaves; 3) a birch tree with two white trunks in autumn, thin orange and red leaves; 4) a birch tree with two white trunks in winter, bare branches with snow. View of every drawing: map object seen from above at a three-quarter angle, front and top both visible, sits on the ground, the same tree four times with exactly the same trunk and branches, only the leaves change. Style: match the art style of the attached reference image, same pixel size, same colors, same outline, same light, but do not copy its objects. 32-bit era pixel art, every drawing on one shared pixel grid, hard square pixels, no blur, no smooth gradients, no painterly texture, no 3D render. One-pixel warm near-black outline, 4 to 5 shades per color, cool shadows and warm highlights, muted earthy palette, clear silhouette, light from the top-left, dark post-apocalyptic survival mood. No text, no letters, no numbers, no watermark, no lines between cells, no ground, no cast shadow. Background: flat solid #FF00FF magenta everywhere.
```

### 78. Söğüt (`Tree_Willow`)

İlkbahar, Yaz, Sonbahar, Kış

```
One picture with exactly 4 separate drawings in 1 row and 4 columns, equal cells, one drawing centered in each cell, wide empty gaps, nothing touches. In reading order: 1) a weeping willow with long hanging branches in spring, pale green; 2) a weeping willow with long hanging branches in summer, deep green; 3) a weeping willow with long hanging branches in autumn, yellow; 4) a weeping willow with long hanging branches in winter, bare with snow. View of every drawing: map object seen from above at a three-quarter angle, front and top both visible, sits on the ground, the same tree four times with exactly the same trunk and branches, only the leaves change. Style: match the art style of the attached reference image, same pixel size, same colors, same outline, same light, but do not copy its objects. 32-bit era pixel art, every drawing on one shared pixel grid, hard square pixels, no blur, no smooth gradients, no painterly texture, no 3D render. One-pixel warm near-black outline, 4 to 5 shades per color, cool shadows and warm highlights, muted earthy palette, clear silhouette, light from the top-left, dark post-apocalyptic survival mood. No text, no letters, no numbers, no watermark, no lines between cells, no ground, no cast shadow. Background: flat solid #FF00FF magenta everywhere.
```

## Göl ve balıklar

48 balığın hiçbirinin çizimi yok, şu an kodla çizilen geçici şekiller duruyor.

### 79. Göl kıyısı (`Lake_Things`)

İskele, Balıkçı kulübesi, Kayık, Kıyı bitkileri

```
One picture with exactly 4 separate drawings in 2 rows and 2 columns, equal cells, one drawing centered in each cell, wide empty gaps, nothing touches. In reading order: 1) an old wooden fishing pier with rope-wrapped posts, a hanging lantern and a bucket of fish; 2) a tiny fisherman cabin on stilts with a smoking chimney, nets and dried fish hanging outside, warm light in the window; 3) a small worn wooden rowing boat with two oars; 4) reeds, lily pads with a white flower and wet mossy stones. View of every drawing: map object seen from above at a three-quarter angle, front and top both visible, sits on the ground. Style: match the art style of the attached reference image, same pixel size, same colors, same outline, same light, but do not copy its objects. 32-bit era pixel art, every drawing on one shared pixel grid, hard square pixels, no blur, no smooth gradients, no painterly texture, no 3D render. One-pixel warm near-black outline, 4 to 5 shades per color, cool shadows and warm highlights, muted earthy palette, clear silhouette, light from the top-left, dark post-apocalyptic survival mood. No text, no letters, no numbers, no watermark, no lines between cells, no ground, no cast shadow. Background: flat solid #FF00FF magenta everywhere.
```

### 80. Oltalar (`Rods`)

Dal Olta, Kamış Olta, Fiber Olta, Usta Oltası, Kök Olta

```
One picture with exactly 5 separate drawings in 5 rows and 1 column, equal cells, one drawing centered in each cell, wide empty gaps, nothing touches. In reading order: 1) a simple tree branch with a string; 2) a reed rod with a cloth grip; 3) a black fiber rod with a reel; 4) a polished wooden rod with brass rings; 5) a rod grown from glowing teal roots. View of every drawing: fishing rod lying perfectly horizontal, handle on the left, pure side view. Style: match the art style of the attached reference image, same pixel size, same colors, same outline, same light, but do not copy its objects. 32-bit era pixel art, every drawing on one shared pixel grid, hard square pixels, no blur, no smooth gradients, no painterly texture, no 3D render. One-pixel warm near-black outline, 4 to 5 shades per color, cool shadows and warm highlights, muted earthy palette, clear silhouette, light from the top-left, dark post-apocalyptic survival mood. No text, no letters, no numbers, no watermark, no lines between cells, no ground, no cast shadow. Background: flat solid #FF00FF magenta everywhere.
```

### 81. Yemler (`Baits`)

Ekmek, Solucan, Mısır, Çekirge, Et, Kaşık, Ateşböceği, Kök Tozu

```
One picture with exactly 8 separate drawings in 2 rows and 4 columns, equal cells, one drawing centered in each cell, wide empty gaps, nothing touches. In reading order: 1) a piece of bread; 2) a wriggling earthworm; 3) a yellow corn kernel; 4) a green grasshopper; 5) a chunk of raw meat; 6) a shiny metal spoon lure; 7) a glowing firefly; 8) a pinch of glowing teal dust. View of every drawing: game inventory icon, single object, slight three-quarter angle. Style: match the art style of the attached reference image, same pixel size, same colors, same outline, same light, but do not copy its objects. 32-bit era pixel art, every drawing on one shared pixel grid, hard square pixels, no blur, no smooth gradients, no painterly texture, no 3D render. One-pixel warm near-black outline, 4 to 5 shades per color, cool shadows and warm highlights, muted earthy palette, clear silhouette, light from the top-left, dark post-apocalyptic survival mood. No text, no letters, no numbers, no watermark, no lines between cells, no ground, no cast shadow. Background: flat solid #FF00FF magenta everywhere.
```

### 82. Ayna Gölü balıkları (`Fish_Mirror_Lake`)

Balık 1, Balık 2, Balık 3, Balık 4, Balık 5, Balık 6

```
One picture with exactly 6 separate drawings in 2 rows and 3 columns, equal cells, one drawing centered in each cell, wide empty gaps, nothing touches. In reading order: 1) a common silver carp with grey-blue scales; 2) a slim olive rudd with bright red fins; 3) a dark broad-headed night catfish with long whiskers; 4) a golden trout with brown spots; 5) a long icy pale-blue pike with frost on its back; 6) a glowing pale lavender moon carp with a crescent mark. View of every drawing: fish icon, full side view facing right. Style: match the art style of the attached reference image, same pixel size, same colors, same outline, same light, but do not copy its objects. 32-bit era pixel art, every drawing on one shared pixel grid, hard square pixels, no blur, no smooth gradients, no painterly texture, no 3D render. One-pixel warm near-black outline, 4 to 5 shades per color, cool shadows and warm highlights, muted earthy palette, clear silhouette, light from the top-left, dark post-apocalyptic survival mood. No text, no letters, no numbers, no watermark, no lines between cells, no ground, no cast shadow. Background: flat solid #FF00FF magenta everywhere.
```

### 83. Park Göleti balıkları (`Fish_Park_Pond`)

Balık 1, Balık 2, Balık 3, Balık 4, Balık 5, Balık 6

```
One picture with exactly 6 separate drawings in 2 rows and 3 columns, equal cells, one drawing centered in each cell, wide empty gaps, nothing touches. In reading order: 1) a flat grey concrete-textured goby; 2) a white ornamental koi with orange patches; 3) a grey-blue canal mullet; 4) a tiny neon blue tetra with a hot pink stripe; 5) a sleek dark blue garfish with a harpoon snout; 6) a black subway eel with yellow hazard stripes. View of every drawing: fish icon, full side view facing right. Style: match the art style of the attached reference image, same pixel size, same colors, same outline, same light, but do not copy its objects. 32-bit era pixel art, every drawing on one shared pixel grid, hard square pixels, no blur, no smooth gradients, no painterly texture, no 3D render. One-pixel warm near-black outline, 4 to 5 shades per color, cool shadows and warm highlights, muted earthy palette, clear silhouette, light from the top-left, dark post-apocalyptic survival mood. No text, no letters, no numbers, no watermark, no lines between cells, no ground, no cast shadow. Background: flat solid #FF00FF magenta everywhere.
```

### 84. Kül Gölü balıkları (`Fish_Ash_Lake`)

Balık 1, Balık 2, Balık 3, Balık 4, Balık 5, Balık 6

```
One picture with exactly 6 separate drawings in 2 rows and 3 columns, equal cells, one drawing centered in each cell, wide empty gaps, nothing touches. In reading order: 1) an ash-grey bass; 2) a coal-black stubby fish; 3) a dark fish with a glowing orange ember belly; 4) a smoky grey stingray; 5) a dark red moray eel with glowing lava cracks; 6) a flaming red-orange phoenix trout with feather-like fins. View of every drawing: fish icon, full side view facing right. Style: match the art style of the attached reference image, same pixel size, same colors, same outline, same light, but do not copy its objects. 32-bit era pixel art, every drawing on one shared pixel grid, hard square pixels, no blur, no smooth gradients, no painterly texture, no 3D render. One-pixel warm near-black outline, 4 to 5 shades per color, cool shadows and warm highlights, muted earthy palette, clear silhouette, light from the top-left, dark post-apocalyptic survival mood. No text, no letters, no numbers, no watermark, no lines between cells, no ground, no cast shadow. Background: flat solid #FF00FF magenta everywhere.
```

### 85. Vaha balıkları (`Fish_Oasis`)

Balık 1, Balık 2, Balık 3, Balık 4, Balık 5, Balık 6

```
One picture with exactly 6 separate drawings in 2 rows and 3 columns, equal cells, one drawing centered in each cell, wide empty gaps, nothing touches. In reading order: 1) a flat sandy sole; 2) a pale tilapia with golden fins; 3) a shiny copper-scaled fish; 4) a spiny brown scorpionfish; 5) a pink shimmering sea bream; 6) a large radiant golden sun fish with a crown-like dorsal fin. View of every drawing: fish icon, full side view facing right. Style: match the art style of the attached reference image, same pixel size, same colors, same outline, same light, but do not copy its objects. 32-bit era pixel art, every drawing on one shared pixel grid, hard square pixels, no blur, no smooth gradients, no painterly texture, no 3D render. One-pixel warm near-black outline, 4 to 5 shades per color, cool shadows and warm highlights, muted earthy palette, clear silhouette, light from the top-left, dark post-apocalyptic survival mood. No text, no letters, no numbers, no watermark, no lines between cells, no ground, no cast shadow. Background: flat solid #FF00FF magenta everywhere.
```

### 86. Kara Su balıkları (`Fish_Black_Water`)

Balık 1, Balık 2, Balık 3, Balık 4, Balık 5, Balık 6

```
One picture with exactly 6 separate drawings in 2 rows and 3 columns, equal cells, one drawing centered in each cell, wide empty gaps, nothing touches. In reading order: 1) a small brown mudskipper with big eyes on top; 2) a mossy green carp; 3) a green frog-faced fish; 4) a pale grey blade-shaped ribbon fish; 5) a purple spiny fish with toxic green spikes; 6) a huge dark green swamp dragon fish with red eyes. View of every drawing: fish icon, full side view facing right. Style: match the art style of the attached reference image, same pixel size, same colors, same outline, same light, but do not copy its objects. 32-bit era pixel art, every drawing on one shared pixel grid, hard square pixels, no blur, no smooth gradients, no painterly texture, no 3D render. One-pixel warm near-black outline, 4 to 5 shades per color, cool shadows and warm highlights, muted earthy palette, clear silhouette, light from the top-left, dark post-apocalyptic survival mood. No text, no letters, no numbers, no watermark, no lines between cells, no ground, no cast shadow. Background: flat solid #FF00FF magenta everywhere.
```

### 87. Buz Koyu balıkları (`Fish_Ice_Cove`)

Balık 1, Balık 2, Balık 3, Balık 4, Balık 5, Balık 6

```
One picture with exactly 6 separate drawings in 2 rows and 3 columns, equal cells, one drawing centered in each cell, wide empty gaps, nothing touches. In reading order: 1) a tiny frosted silver anchovy; 2) a grey-green polar cod with a chin barbel; 3) a white snow flounder; 4) a dark violet anglerfish with a glowing yellow lantern; 5) a powerful deep-blue tuna with snow markings; 6) an armored teal sturgeon glowing with violet aurora light. View of every drawing: fish icon, full side view facing right. Style: match the art style of the attached reference image, same pixel size, same colors, same outline, same light, but do not copy its objects. 32-bit era pixel art, every drawing on one shared pixel grid, hard square pixels, no blur, no smooth gradients, no painterly texture, no 3D render. One-pixel warm near-black outline, 4 to 5 shades per color, cool shadows and warm highlights, muted earthy palette, clear silhouette, light from the top-left, dark post-apocalyptic survival mood. No text, no letters, no numbers, no watermark, no lines between cells, no ground, no cast shadow. Background: flat solid #FF00FF magenta everywhere.
```

### 88. Krater Gölü balıkları (`Fish_Crater_Lake`)

Balık 1, Balık 2, Balık 3, Balık 4, Balık 5, Balık 6

```
One picture with exactly 6 separate drawings in 2 rows and 3 columns, equal cells, one drawing centered in each cell, wide empty gaps, nothing touches. In reading order: 1) an army-green fish with a helmet-shaped head; 2) a slim brass-colored garfish like a bullet casing; 3) a muddy brown trench catfish; 4) a steel-grey torpedo-shaped bass with red tail; 5) a dark blue catfish crackling with yellow lightning; 6) a camouflaged green pike with a red eye like a laser sight. View of every drawing: fish icon, full side view facing right. Style: match the art style of the attached reference image, same pixel size, same colors, same outline, same light, but do not copy its objects. 32-bit era pixel art, every drawing on one shared pixel grid, hard square pixels, no blur, no smooth gradients, no painterly texture, no 3D render. One-pixel warm near-black outline, 4 to 5 shades per color, cool shadows and warm highlights, muted earthy palette, clear silhouette, light from the top-left, dark post-apocalyptic survival mood. No text, no letters, no numbers, no watermark, no lines between cells, no ground, no cast shadow. Background: flat solid #FF00FF magenta everywhere.
```

### 89. Kamp Göleti balıkları (`Fish_Camp_Pond`)

Balık 1, Balık 2, Balık 3, Balık 4, Balık 5, Balık 6

```
One picture with exactly 6 separate drawings in 2 rows and 3 columns, equal cells, one drawing centered in each cell, wide empty gaps, nothing touches. In reading order: 1) a tan garden carp; 2) a round orange goldfish; 3) a green perch with pink lily-colored fins; 4) a blue cichlid with a small glowing yellow forehead light; 5) an autumn-leaf orange and green trout; 6) a mysterious teal fish with glowing cyan root patterns and magenta fins. View of every drawing: fish icon, full side view facing right. Style: match the art style of the attached reference image, same pixel size, same colors, same outline, same light, but do not copy its objects. 32-bit era pixel art, every drawing on one shared pixel grid, hard square pixels, no blur, no smooth gradients, no painterly texture, no 3D render. One-pixel warm near-black outline, 4 to 5 shades per color, cool shadows and warm highlights, muted earthy palette, clear silhouette, light from the top-left, dark post-apocalyptic survival mood. No text, no letters, no numbers, no watermark, no lines between cells, no ground, no cast shadow. Background: flat solid #FF00FF magenta everywhere.
```

## Kamp binaları

Her bina üç aşamada büyür. Hurda tahta, branda ve sacdan.

### 90. Mutfak (`Camp_Kitchen`)

1. aşama, 2. aşama, 3. aşama

```
One picture with exactly 3 separate drawings in 1 row and 3 columns, equal cells, one drawing centered in each cell, wide empty gaps, nothing touches. In reading order: 1) a camp kitchen with a big pot, only a wooden scaffold and foundation; 2) a camp kitchen with a big pot, half built; 3) a camp kitchen with a big pot, finished with warm light inside. View of every drawing: building seen from above at a three-quarter isometric angle, left and right walls and the roof visible, the same building three times at the same size. Style: match the art style of the attached reference image, same pixel size, same colors, same outline, same light, but do not copy its objects. 32-bit era pixel art, every drawing on one shared pixel grid, hard square pixels, no blur, no smooth gradients, no painterly texture, no 3D render. One-pixel warm near-black outline, 4 to 5 shades per color, cool shadows and warm highlights, muted earthy palette, clear silhouette, light from the top-left, dark post-apocalyptic survival mood. No text, no letters, no numbers, no watermark, no lines between cells, no ground, no cast shadow. Background: flat solid #FF00FF magenta everywhere.
```

### 91. Rıhtım (`Camp_Dock`)

1. aşama, 2. aşama, 3. aşama

```
One picture with exactly 3 separate drawings in 1 row and 3 columns, equal cells, one drawing centered in each cell, wide empty gaps, nothing touches. In reading order: 1) a small river dock, only a wooden scaffold and foundation; 2) a small river dock, half built; 3) a small river dock, finished with warm light inside. View of every drawing: building seen from above at a three-quarter isometric angle, left and right walls and the roof visible, the same building three times at the same size. Style: match the art style of the attached reference image, same pixel size, same colors, same outline, same light, but do not copy its objects. 32-bit era pixel art, every drawing on one shared pixel grid, hard square pixels, no blur, no smooth gradients, no painterly texture, no 3D render. One-pixel warm near-black outline, 4 to 5 shades per color, cool shadows and warm highlights, muted earthy palette, clear silhouette, light from the top-left, dark post-apocalyptic survival mood. No text, no letters, no numbers, no watermark, no lines between cells, no ground, no cast shadow. Background: flat solid #FF00FF magenta everywhere.
```

### 92. Atölye (`Camp_Workshop`)

1. aşama, 2. aşama, 3. aşama

```
One picture with exactly 3 separate drawings in 1 row and 3 columns, equal cells, one drawing centered in each cell, wide empty gaps, nothing touches. In reading order: 1) a workshop with a forge, only a wooden scaffold and foundation; 2) a workshop with a forge, half built; 3) a workshop with a forge, finished with warm light inside. View of every drawing: building seen from above at a three-quarter isometric angle, left and right walls and the roof visible, the same building three times at the same size. Style: match the art style of the attached reference image, same pixel size, same colors, same outline, same light, but do not copy its objects. 32-bit era pixel art, every drawing on one shared pixel grid, hard square pixels, no blur, no smooth gradients, no painterly texture, no 3D render. One-pixel warm near-black outline, 4 to 5 shades per color, cool shadows and warm highlights, muted earthy palette, clear silhouette, light from the top-left, dark post-apocalyptic survival mood. No text, no letters, no numbers, no watermark, no lines between cells, no ground, no cast shadow. Background: flat solid #FF00FF magenta everywhere.
```

### 93. Klinik (`Camp_Clinic`)

1. aşama, 2. aşama, 3. aşama

```
One picture with exactly 3 separate drawings in 1 row and 3 columns, equal cells, one drawing centered in each cell, wide empty gaps, nothing touches. In reading order: 1) a field clinic tent with a white cross, only a wooden scaffold and foundation; 2) a field clinic tent with a white cross, half built; 3) a field clinic tent with a white cross, finished with warm light inside. View of every drawing: building seen from above at a three-quarter isometric angle, left and right walls and the roof visible, the same building three times at the same size. Style: match the art style of the attached reference image, same pixel size, same colors, same outline, same light, but do not copy its objects. 32-bit era pixel art, every drawing on one shared pixel grid, hard square pixels, no blur, no smooth gradients, no painterly texture, no 3D render. One-pixel warm near-black outline, 4 to 5 shades per color, cool shadows and warm highlights, muted earthy palette, clear silhouette, light from the top-left, dark post-apocalyptic survival mood. No text, no letters, no numbers, no watermark, no lines between cells, no ground, no cast shadow. Background: flat solid #FF00FF magenta everywhere.
```

### 94. Köpek Evi (`Camp_Kennel`)

1. aşama, 2. aşama, 3. aşama

```
One picture with exactly 3 separate drawings in 1 row and 3 columns, equal cells, one drawing centered in each cell, wide empty gaps, nothing touches. In reading order: 1) a large dog kennel, only a wooden scaffold and foundation; 2) a large dog kennel, half built; 3) a large dog kennel, finished with warm light inside. View of every drawing: building seen from above at a three-quarter isometric angle, left and right walls and the roof visible, the same building three times at the same size. Style: match the art style of the attached reference image, same pixel size, same colors, same outline, same light, but do not copy its objects. 32-bit era pixel art, every drawing on one shared pixel grid, hard square pixels, no blur, no smooth gradients, no painterly texture, no 3D render. One-pixel warm near-black outline, 4 to 5 shades per color, cool shadows and warm highlights, muted earthy palette, clear silhouette, light from the top-left, dark post-apocalyptic survival mood. No text, no letters, no numbers, no watermark, no lines between cells, no ground, no cast shadow. Background: flat solid #FF00FF magenta everywhere.
```

### 95. Telsiz Kulesi (`Camp_Radio`)

1. aşama, 2. aşama, 3. aşama

```
One picture with exactly 3 separate drawings in 1 row and 3 columns, equal cells, one drawing centered in each cell, wide empty gaps, nothing touches. In reading order: 1) a radio tower, only a wooden scaffold and foundation; 2) a radio tower, half built; 3) a radio tower, finished with warm light inside. View of every drawing: building seen from above at a three-quarter isometric angle, left and right walls and the roof visible, the same building three times at the same size. Style: match the art style of the attached reference image, same pixel size, same colors, same outline, same light, but do not copy its objects. 32-bit era pixel art, every drawing on one shared pixel grid, hard square pixels, no blur, no smooth gradients, no painterly texture, no 3D render. One-pixel warm near-black outline, 4 to 5 shades per color, cool shadows and warm highlights, muted earthy palette, clear silhouette, light from the top-left, dark post-apocalyptic survival mood. No text, no letters, no numbers, no watermark, no lines between cells, no ground, no cast shadow. Background: flat solid #FF00FF magenta everywhere.
```

### 96. Sera (`Camp_Greenhouse`)

1. aşama, 2. aşama, 3. aşama

```
One picture with exactly 3 separate drawings in 1 row and 3 columns, equal cells, one drawing centered in each cell, wide empty gaps, nothing touches. In reading order: 1) a small glass greenhouse, only a wooden scaffold and foundation; 2) a small glass greenhouse, half built; 3) a small glass greenhouse, finished with warm light inside. View of every drawing: building seen from above at a three-quarter isometric angle, left and right walls and the roof visible, the same building three times at the same size. Style: match the art style of the attached reference image, same pixel size, same colors, same outline, same light, but do not copy its objects. 32-bit era pixel art, every drawing on one shared pixel grid, hard square pixels, no blur, no smooth gradients, no painterly texture, no 3D render. One-pixel warm near-black outline, 4 to 5 shades per color, cool shadows and warm highlights, muted earthy palette, clear silhouette, light from the top-left, dark post-apocalyptic survival mood. No text, no letters, no numbers, no watermark, no lines between cells, no ground, no cast shadow. Background: flat solid #FF00FF magenta everywhere.
```

### 97. Ağaç Ev (`Camp_Tree_House`)

1. aşama, 2. aşama, 3. aşama

```
One picture with exactly 3 separate drawings in 1 row and 3 columns, equal cells, one drawing centered in each cell, wide empty gaps, nothing touches. In reading order: 1) a tree house on a thick tree, only a wooden scaffold and foundation; 2) a tree house on a thick tree, half built; 3) a tree house on a thick tree, finished with warm light inside. View of every drawing: building seen from above at a three-quarter isometric angle, left and right walls and the roof visible, the same building three times at the same size. Style: match the art style of the attached reference image, same pixel size, same colors, same outline, same light, but do not copy its objects. 32-bit era pixel art, every drawing on one shared pixel grid, hard square pixels, no blur, no smooth gradients, no painterly texture, no 3D render. One-pixel warm near-black outline, 4 to 5 shades per color, cool shadows and warm highlights, muted earthy palette, clear silhouette, light from the top-left, dark post-apocalyptic survival mood. No text, no letters, no numbers, no watermark, no lines between cells, no ground, no cast shadow. Background: flat solid #FF00FF magenta everywhere.
```

## Patronlar

Önce tek duruş. Beğenince "same character as the reference image" ile yürüme, saldırı ve ölüm karelerini ürettiririz.

### 98. Fısıldayan (`Boss_Whisperer`)

```
One picture with one drawing: a tall thin forest creature made of twisted roots and a deer skull, glowing amber eyes, moss and mushrooms on its shoulders. View: full body, seen from above at a three-quarter angle. Style: match the art style of the attached reference image, same pixel size, same colors, same outline, same light, but do not copy its objects. 32-bit era pixel art, every drawing on one shared pixel grid, hard square pixels, no blur, no smooth gradients, no painterly texture, no 3D render. One-pixel warm near-black outline, 4 to 5 shades per color, cool shadows and warm highlights, muted earthy palette, clear silhouette, light from the top-left, dark post-apocalyptic survival mood. No text, no letters, no numbers, no watermark, no lines between cells, no ground, no cast shadow. Background: flat solid #00FF00 green everywhere.
```

### 99. Sirenci (`Boss_Siren`)

```
One picture with one drawing: a bloated female city zombie fused with broken loudspeakers and cables, screaming, red emergency light on her chest. View: full body, seen from above at a three-quarter angle. Style: match the art style of the attached reference image, same pixel size, same colors, same outline, same light, but do not copy its objects. 32-bit era pixel art, every drawing on one shared pixel grid, hard square pixels, no blur, no smooth gradients, no painterly texture, no 3D render. One-pixel warm near-black outline, 4 to 5 shades per color, cool shadows and warm highlights, muted earthy palette, clear silhouette, light from the top-left, dark post-apocalyptic survival mood. No text, no letters, no numbers, no watermark, no lines between cells, no ground, no cast shadow. Background: flat solid #00FF00 green everywhere.
```

### 100. Kor Ana (`Boss_Ember_Mother`)

```
One picture with one drawing: a burnt giant woman of cracked charcoal skin with glowing lava veins, burning hair, ash falling from her. View: full body, seen from above at a three-quarter angle. Style: match the art style of the attached reference image, same pixel size, same colors, same outline, same light, but do not copy its objects. 32-bit era pixel art, every drawing on one shared pixel grid, hard square pixels, no blur, no smooth gradients, no painterly texture, no 3D render. One-pixel warm near-black outline, 4 to 5 shades per color, cool shadows and warm highlights, muted earthy palette, clear silhouette, light from the top-left, dark post-apocalyptic survival mood. No text, no letters, no numbers, no watermark, no lines between cells, no ground, no cast shadow. Background: flat solid #00FF00 green everywhere.
```

### 101. Kum Akrebi (`Boss_Sand_Scorpion`)

```
One picture with one drawing: a truck-sized armored scorpion with rusted car parts grown into its shell, sand pouring off. View: full body, seen from above at a three-quarter angle. Style: match the art style of the attached reference image, same pixel size, same colors, same outline, same light, but do not copy its objects. 32-bit era pixel art, every drawing on one shared pixel grid, hard square pixels, no blur, no smooth gradients, no painterly texture, no 3D render. One-pixel warm near-black outline, 4 to 5 shades per color, cool shadows and warm highlights, muted earthy palette, clear silhouette, light from the top-left, dark post-apocalyptic survival mood. No text, no letters, no numbers, no watermark, no lines between cells, no ground, no cast shadow. Background: flat solid #00FF00 green everywhere.
```

### 102. Bataklık Devi (`Boss_Bog_Giant`)

```
One picture with one drawing: a hunched mud giant with tree trunks for arms, dripping green toxic water, tiny frogs on its back. View: full body, seen from above at a three-quarter angle. Style: match the art style of the attached reference image, same pixel size, same colors, same outline, same light, but do not copy its objects. 32-bit era pixel art, every drawing on one shared pixel grid, hard square pixels, no blur, no smooth gradients, no painterly texture, no 3D render. One-pixel warm near-black outline, 4 to 5 shades per color, cool shadows and warm highlights, muted earthy palette, clear silhouette, light from the top-left, dark post-apocalyptic survival mood. No text, no letters, no numbers, no watermark, no lines between cells, no ground, no cast shadow. Background: flat solid #00FF00 green everywhere.
```

### 103. Demir Titan (`Boss_Iron_Titan`)

```
One picture with one drawing: a four-legged military walker machine, riveted olive steel, four glowing reactors on its back, twin cannons. View: full body, seen from above at a three-quarter angle. Style: match the art style of the attached reference image, same pixel size, same colors, same outline, same light, but do not copy its objects. 32-bit era pixel art, every drawing on one shared pixel grid, hard square pixels, no blur, no smooth gradients, no painterly texture, no 3D render. One-pixel warm near-black outline, 4 to 5 shades per color, cool shadows and warm highlights, muted earthy palette, clear silhouette, light from the top-left, dark post-apocalyptic survival mood. No text, no letters, no numbers, no watermark, no lines between cells, no ground, no cast shadow. Background: flat solid #00FF00 green everywhere.
```

### 104. General Varga (`Boss_Heart`)

```
One picture with one drawing: a general in a torn uniform fused with a huge pulsing root heart, icy crystals and roots growing from his body. View: full body, seen from above at a three-quarter angle. Style: match the art style of the attached reference image, same pixel size, same colors, same outline, same light, but do not copy its objects. 32-bit era pixel art, every drawing on one shared pixel grid, hard square pixels, no blur, no smooth gradients, no painterly texture, no 3D render. One-pixel warm near-black outline, 4 to 5 shades per color, cool shadows and warm highlights, muted earthy palette, clear silhouette, light from the top-left, dark post-apocalyptic survival mood. No text, no letters, no numbers, no watermark, no lines between cells, no ground, no cast shadow. Background: flat solid #00FF00 green everywhere.
```

## Kahramanlar

Şimdiki kareler 3D modelden çevrilmiş geçici kareler. Önce dört görünüş: ön, sağ, arka ve üst. Beğenince hareketler. İstemlerde gerçek insan ölçüsü, gerçek kumaş ve yüz isteniyor; oyuncak gibi çıkan resmi yeniden ürettir.

### 105. Kael, Gölge Gezgin (`Figure_Kael_Directions`)

```
One square picture, a model turnaround sheet with exactly four views of one and the same subject in 2 rows and 2 columns, equal cells, one view centered in each cell, wide empty gaps, nothing touches, nothing is cut off. The subject: an agile hooded outcast swordsman, deep black hood hiding the face, dark brown leather vest with studded belts, long torn black cape, grey steel bracers and knee guards, bare muscular upper arms, tall leather boots, standing relaxed with empty hands. Body: realistic adult proportions, about seven and a half heads tall, believable anatomy, a readable human face where it is not covered. Materials look real: worn cloth with folds, scratched metal, creased leather, not a toy, not a doll, not chibi. Pose: calm neutral stance, feet a little apart, arms slightly away from the body, exactly the same pose in all four views. Top left cell: front view, facing the viewer. Top right cell: exact right side view, turned 90 degrees, facing the right edge of the picture, the right shoulder toward the viewer. Bottom left cell: exact back view, facing away. Bottom right cell: top view, seen straight down from directly above, its front pointing to the bottom edge of the picture. The first three views share one camera: slightly from above at a three-quarter angle, no perspective, no tilt to the left or right. All four views have the same scale: identical height and feet on the same line in the first three, identical width in the front, back and top views. Every item, strap, color and scar stays on the same side of the body in every view. Style: match the art style of the attached reference image, same pixel size, same colors, same outline, same light, but do not copy its objects. 32-bit era pixel art, every drawing on one shared pixel grid, hard square pixels, no blur, no smooth gradients, no painterly texture, no 3D render. One-pixel warm near-black outline, 4 to 5 shades per color, cool shadows and warm highlights, muted earthy palette, clear silhouette, light from the top-left, dark post-apocalyptic survival mood. No text, no letters, no numbers, no watermark, no lines between cells, no ground, no cast shadow. Background: flat solid #FF00FF magenta everywhere.
```

### 106. Lyra, Engerek Silahşor (`Figure_Lyra_Directions`)

```
One square picture, a model turnaround sheet with exactly four views of one and the same subject in 2 rows and 2 columns, equal cells, one view centered in each cell, wide empty gaps, nothing touches, nothing is cut off. The subject: a slim fast female gunslinger, short messy black hair, glowing cyan respirator mask, olive green tactical jumpsuit, ammo pouches on both thighs, fingerless gloves, light combat boots, standing relaxed with empty hands. Body: realistic adult proportions, about seven and a half heads tall, believable anatomy, a readable human face where it is not covered. Materials look real: worn cloth with folds, scratched metal, creased leather, not a toy, not a doll, not chibi. Pose: calm neutral stance, feet a little apart, arms slightly away from the body, exactly the same pose in all four views. Top left cell: front view, facing the viewer. Top right cell: exact right side view, turned 90 degrees, facing the right edge of the picture, the right shoulder toward the viewer. Bottom left cell: exact back view, facing away. Bottom right cell: top view, seen straight down from directly above, its front pointing to the bottom edge of the picture. The first three views share one camera: slightly from above at a three-quarter angle, no perspective, no tilt to the left or right. All four views have the same scale: identical height and feet on the same line in the first three, identical width in the front, back and top views. Every item, strap, color and scar stays on the same side of the body in every view. Style: match the art style of the attached reference image, same pixel size, same colors, same outline, same light, but do not copy its objects. 32-bit era pixel art, every drawing on one shared pixel grid, hard square pixels, no blur, no smooth gradients, no painterly texture, no 3D render. One-pixel warm near-black outline, 4 to 5 shades per color, cool shadows and warm highlights, muted earthy palette, clear silhouette, light from the top-left, dark post-apocalyptic survival mood. No text, no letters, no numbers, no watermark, no lines between cells, no ground, no cast shadow. Background: flat solid #FF00FF magenta everywhere.
```

### 107. Vex, Demir Dev (`Figure_Vex_Directions`)

```
One square picture, a model turnaround sheet with exactly four views of one and the same subject in 2 rows and 2 columns, equal cells, one view centered in each cell, wide empty gaps, nothing touches, nothing is cut off. The subject: a huge armored giant, oversized rusted grey steel plates with round pauldrons, small smooth steel helmet, two short exhaust pipes on the back, burnt orange apron and yellow-black hazard stripes, thick legs, standing relaxed with empty hands. Body: realistic heavy proportions, about seven heads tall, a real person inside real armor plates. Materials look real: worn cloth with folds, scratched metal, creased leather, not a toy, not a doll, not chibi. Pose: calm neutral stance, feet a little apart, arms slightly away from the body, exactly the same pose in all four views. Top left cell: front view, facing the viewer. Top right cell: exact right side view, turned 90 degrees, facing the right edge of the picture, the right shoulder toward the viewer. Bottom left cell: exact back view, facing away. Bottom right cell: top view, seen straight down from directly above, its front pointing to the bottom edge of the picture. The first three views share one camera: slightly from above at a three-quarter angle, no perspective, no tilt to the left or right. All four views have the same scale: identical height and feet on the same line in the first three, identical width in the front, back and top views. Every item, strap, color and scar stays on the same side of the body in every view. Style: match the art style of the attached reference image, same pixel size, same colors, same outline, same light, but do not copy its objects. 32-bit era pixel art, every drawing on one shared pixel grid, hard square pixels, no blur, no smooth gradients, no painterly texture, no 3D render. One-pixel warm near-black outline, 4 to 5 shades per color, cool shadows and warm highlights, muted earthy palette, clear silhouette, light from the top-left, dark post-apocalyptic survival mood. No text, no letters, no numbers, no watermark, no lines between cells, no ground, no cast shadow. Background: flat solid #FF00FF magenta everywhere.
```

### 108. Morvath, Veba Simyacısı (`Figure_Morvath_Directions`)

```
One square picture, a model turnaround sheet with exactly four views of one and the same subject in 2 rows and 2 columns, equal cells, one view centered in each cell, wide empty gaps, nothing touches, nothing is cut off. The subject: a thin plague alchemist, bird-like brass beak mask with teal glass lenses, dark hood, long tattered coat covered in small glowing vials, two breathing tanks on the back, bone charms on the belt, standing relaxed with empty hands. Body: realistic adult proportions, about seven and a half heads tall, believable anatomy, a readable human face where it is not covered. Materials look real: worn cloth with folds, scratched metal, creased leather, not a toy, not a doll, not chibi. Pose: calm neutral stance, feet a little apart, arms slightly away from the body, exactly the same pose in all four views. Top left cell: front view, facing the viewer. Top right cell: exact right side view, turned 90 degrees, facing the right edge of the picture, the right shoulder toward the viewer. Bottom left cell: exact back view, facing away. Bottom right cell: top view, seen straight down from directly above, its front pointing to the bottom edge of the picture. The first three views share one camera: slightly from above at a three-quarter angle, no perspective, no tilt to the left or right. All four views have the same scale: identical height and feet on the same line in the first three, identical width in the front, back and top views. Every item, strap, color and scar stays on the same side of the body in every view. Style: match the art style of the attached reference image, same pixel size, same colors, same outline, same light, but do not copy its objects. 32-bit era pixel art, every drawing on one shared pixel grid, hard square pixels, no blur, no smooth gradients, no painterly texture, no 3D render. One-pixel warm near-black outline, 4 to 5 shades per color, cool shadows and warm highlights, muted earthy palette, clear silhouette, light from the top-left, dark post-apocalyptic survival mood. No text, no letters, no numbers, no watermark, no lines between cells, no ground, no cast shadow. Background: flat solid #FF00FF magenta everywhere.
```

### 109. Balıkçı Nadya (`Figure_Nadya`)

```
One picture with one drawing: an elderly cheerful fisherwoman with a yellow raincoat, wool hat, grey braid, holding a fishing rod. View: full body, seen from above at a three-quarter angle. Style: match the art style of the attached reference image, same pixel size, same colors, same outline, same light, but do not copy its objects. 32-bit era pixel art, every drawing on one shared pixel grid, hard square pixels, no blur, no smooth gradients, no painterly texture, no 3D render. One-pixel warm near-black outline, 4 to 5 shades per color, cool shadows and warm highlights, muted earthy palette, clear silhouette, light from the top-left, dark post-apocalyptic survival mood. No text, no letters, no numbers, no watermark, no lines between cells, no ground, no cast shadow. Background: flat solid #00FF00 green everywhere.
```

## Araçlar ve kanatlar

Araçlar ve kanatlar da 3D modelden çevrilme. Her araç dört görünüşle gelir: ön, sağ, arka ve üst.

### 110. Bisiklet (`Vehicle_Bike`)

```
One square picture, a model turnaround sheet with exactly four views of one and the same subject in 2 rows and 2 columns, equal cells, one view centered in each cell, wide empty gaps, nothing touches, nothing is cut off. The subject: a rusty bicycle. Body: realistic proportions of a real vehicle, every part has a purpose. Materials look real: scratched painted metal, rubber, dusty glass, rust, not a toy, not a doll, not chibi. Pose: wheels straight. Top left cell: front view, facing the viewer. Top right cell: exact right side view, turned 90 degrees, facing the right edge of the picture, its right side toward the viewer. Bottom left cell: exact back view, facing away. Bottom right cell: top view, seen straight down from directly above, its front pointing to the bottom edge of the picture. The first three views share one camera: slightly from above at a three-quarter angle, no perspective, no tilt to the left or right. All four views have the same scale: identical height and wheels on the same line in the first three, identical width in the front, back and top views. Every item, strap, color and scar stays on the same side of the body in every view. Style: match the art style of the attached reference image, same pixel size, same colors, same outline, same light, but do not copy its objects. 32-bit era pixel art, every drawing on one shared pixel grid, hard square pixels, no blur, no smooth gradients, no painterly texture, no 3D render. One-pixel warm near-black outline, 4 to 5 shades per color, cool shadows and warm highlights, muted earthy palette, clear silhouette, light from the top-left, dark post-apocalyptic survival mood. No text, no letters, no numbers, no watermark, no lines between cells, no ground, no cast shadow. Background: flat solid #FF00FF magenta everywhere.
```

### 111. Motosiklet (`Vehicle_Motorcycle`)

```
One square picture, a model turnaround sheet with exactly four views of one and the same subject in 2 rows and 2 columns, equal cells, one view centered in each cell, wide empty gaps, nothing touches, nothing is cut off. The subject: a scrap-built off-road motorcycle. Body: realistic proportions of a real vehicle, every part has a purpose. Materials look real: scratched painted metal, rubber, dusty glass, rust, not a toy, not a doll, not chibi. Pose: wheels straight. Top left cell: front view, facing the viewer. Top right cell: exact right side view, turned 90 degrees, facing the right edge of the picture, its right side toward the viewer. Bottom left cell: exact back view, facing away. Bottom right cell: top view, seen straight down from directly above, its front pointing to the bottom edge of the picture. The first three views share one camera: slightly from above at a three-quarter angle, no perspective, no tilt to the left or right. All four views have the same scale: identical height and wheels on the same line in the first three, identical width in the front, back and top views. Every item, strap, color and scar stays on the same side of the body in every view. Style: match the art style of the attached reference image, same pixel size, same colors, same outline, same light, but do not copy its objects. 32-bit era pixel art, every drawing on one shared pixel grid, hard square pixels, no blur, no smooth gradients, no painterly texture, no 3D render. One-pixel warm near-black outline, 4 to 5 shades per color, cool shadows and warm highlights, muted earthy palette, clear silhouette, light from the top-left, dark post-apocalyptic survival mood. No text, no letters, no numbers, no watermark, no lines between cells, no ground, no cast shadow. Background: flat solid #FF00FF magenta everywhere.
```

### 112. Araba (`Vehicle_Car`)

```
One square picture, a model turnaround sheet with exactly four views of one and the same subject in 2 rows and 2 columns, equal cells, one view centered in each cell, wide empty gaps, nothing touches, nothing is cut off. The subject: an armored old sedan with welded plates. Body: realistic proportions of a real vehicle, every part has a purpose. Materials look real: scratched painted metal, rubber, dusty glass, rust, not a toy, not a doll, not chibi. Pose: wheels straight. Top left cell: front view, facing the viewer. Top right cell: exact right side view, turned 90 degrees, facing the right edge of the picture, its right side toward the viewer. Bottom left cell: exact back view, facing away. Bottom right cell: top view, seen straight down from directly above, its front pointing to the bottom edge of the picture. The first three views share one camera: slightly from above at a three-quarter angle, no perspective, no tilt to the left or right. All four views have the same scale: identical height and wheels on the same line in the first three, identical width in the front, back and top views. Every item, strap, color and scar stays on the same side of the body in every view. Style: match the art style of the attached reference image, same pixel size, same colors, same outline, same light, but do not copy its objects. 32-bit era pixel art, every drawing on one shared pixel grid, hard square pixels, no blur, no smooth gradients, no painterly texture, no 3D render. One-pixel warm near-black outline, 4 to 5 shades per color, cool shadows and warm highlights, muted earthy palette, clear silhouette, light from the top-left, dark post-apocalyptic survival mood. No text, no letters, no numbers, no watermark, no lines between cells, no ground, no cast shadow. Background: flat solid #FF00FF magenta everywhere.
```

### 113. Arazi aracı (`Vehicle_Jeep`)

```
One square picture, a model turnaround sheet with exactly four views of one and the same subject in 2 rows and 2 columns, equal cells, one view centered in each cell, wide empty gaps, nothing touches, nothing is cut off. The subject: an armored off-road vehicle with a roof rack. Body: realistic proportions of a real vehicle, every part has a purpose. Materials look real: scratched painted metal, rubber, dusty glass, rust, not a toy, not a doll, not chibi. Pose: wheels straight. Top left cell: front view, facing the viewer. Top right cell: exact right side view, turned 90 degrees, facing the right edge of the picture, its right side toward the viewer. Bottom left cell: exact back view, facing away. Bottom right cell: top view, seen straight down from directly above, its front pointing to the bottom edge of the picture. The first three views share one camera: slightly from above at a three-quarter angle, no perspective, no tilt to the left or right. All four views have the same scale: identical height and wheels on the same line in the first three, identical width in the front, back and top views. Every item, strap, color and scar stays on the same side of the body in every view. Style: match the art style of the attached reference image, same pixel size, same colors, same outline, same light, but do not copy its objects. 32-bit era pixel art, every drawing on one shared pixel grid, hard square pixels, no blur, no smooth gradients, no painterly texture, no 3D render. One-pixel warm near-black outline, 4 to 5 shades per color, cool shadows and warm highlights, muted earthy palette, clear silhouette, light from the top-left, dark post-apocalyptic survival mood. No text, no letters, no numbers, no watermark, no lines between cells, no ground, no cast shadow. Background: flat solid #FF00FF magenta everywhere.
```

### 114. Askerî kamyon (`Vehicle_Truck`)

```
One square picture, a model turnaround sheet with exactly four views of one and the same subject in 2 rows and 2 columns, equal cells, one view centered in each cell, wide empty gaps, nothing touches, nothing is cut off. The subject: an olive military cargo truck. Body: realistic proportions of a real vehicle, every part has a purpose. Materials look real: scratched painted metal, rubber, dusty glass, rust, not a toy, not a doll, not chibi. Pose: wheels straight. Top left cell: front view, facing the viewer. Top right cell: exact right side view, turned 90 degrees, facing the right edge of the picture, its right side toward the viewer. Bottom left cell: exact back view, facing away. Bottom right cell: top view, seen straight down from directly above, its front pointing to the bottom edge of the picture. The first three views share one camera: slightly from above at a three-quarter angle, no perspective, no tilt to the left or right. All four views have the same scale: identical height and wheels on the same line in the first three, identical width in the front, back and top views. Every item, strap, color and scar stays on the same side of the body in every view. Style: match the art style of the attached reference image, same pixel size, same colors, same outline, same light, but do not copy its objects. 32-bit era pixel art, every drawing on one shared pixel grid, hard square pixels, no blur, no smooth gradients, no painterly texture, no 3D render. One-pixel warm near-black outline, 4 to 5 shades per color, cool shadows and warm highlights, muted earthy palette, clear silhouette, light from the top-left, dark post-apocalyptic survival mood. No text, no letters, no numbers, no watermark, no lines between cells, no ground, no cast shadow. Background: flat solid #FF00FF magenta everywhere.
```

### 115. Helikopter (`Vehicle_Helicopter`)

```
One square picture, a model turnaround sheet with exactly four views of one and the same subject in 2 rows and 2 columns, equal cells, one view centered in each cell, wide empty gaps, nothing touches, nothing is cut off. The subject: an olive military transport helicopter without rotor blades. Body: realistic proportions of a real vehicle, every part has a purpose. Materials look real: scratched painted metal, rubber, dusty glass, rust, not a toy, not a doll, not chibi. Pose: wheels straight. Top left cell: front view, facing the viewer. Top right cell: exact right side view, turned 90 degrees, facing the right edge of the picture, its right side toward the viewer. Bottom left cell: exact back view, facing away. Bottom right cell: top view, seen straight down from directly above, its front pointing to the bottom edge of the picture. The first three views share one camera: slightly from above at a three-quarter angle, no perspective, no tilt to the left or right. All four views have the same scale: identical height and wheels on the same line in the first three, identical width in the front, back and top views. Every item, strap, color and scar stays on the same side of the body in every view. Style: match the art style of the attached reference image, same pixel size, same colors, same outline, same light, but do not copy its objects. 32-bit era pixel art, every drawing on one shared pixel grid, hard square pixels, no blur, no smooth gradients, no painterly texture, no 3D render. One-pixel warm near-black outline, 4 to 5 shades per color, cool shadows and warm highlights, muted earthy palette, clear silhouette, light from the top-left, dark post-apocalyptic survival mood. No text, no letters, no numbers, no watermark, no lines between cells, no ground, no cast shadow. Background: flat solid #FF00FF magenta everywhere.
```

### 116. Kanatlar (`Wings`)

1. Sezon, Kor, Ejder, Titan

```
One picture with exactly 4 separate drawings in 2 rows and 2 columns, equal cells, one drawing centered in each cell, wide empty gaps, nothing touches. In reading order: 1) violet energy wings with steel edges; 2) burnt black feathers with ember tips; 3) dark red dragon wings; 4) broken stone wings with lava cracks. View of every drawing: pair of wings spread open seen from behind, no body. Style: match the art style of the attached reference image, same pixel size, same colors, same outline, same light, but do not copy its objects. 32-bit era pixel art, every drawing on one shared pixel grid, hard square pixels, no blur, no smooth gradients, no painterly texture, no 3D render. One-pixel warm near-black outline, 4 to 5 shades per color, cool shadows and warm highlights, muted earthy palette, clear silhouette, light from the top-left, dark post-apocalyptic survival mood. No text, no letters, no numbers, no watermark, no lines between cells, no ground, no cast shadow. Background: flat solid #00FF00 green everywhere.
```

## Açılış ve Kök Kapısı

Oyunun ilk beş dakikasında görünenler. Önce bunlar gelirse açılış senin çizimlerinle yayınlanır.

### 117. Kök Kapısı (`Root_Gate`)

Uyuyan kapı, Açık kapı

```
One picture with exactly 2 separate drawings in 1 row and 2 columns, equal cells, one drawing centered in each cell, wide empty gaps, nothing touches. In reading order: 1) a huge natural arch grown from thick twisted tree roots, moss and small mushrooms on it, the inside of the arch is empty and dark, a few dim jade-green runes carved in the bark; 2) exactly the same root arch, now awake: the runes and the cracks between the roots glow bright jade green, tiny glowing seeds float around the edge, the inside of the arch is empty and dark. View of every drawing: map object seen from above at a three-quarter angle, front and top both visible, sits on the ground. Style: match the art style of the attached reference image, same pixel size, same colors, same outline, same light, but do not copy its objects. 32-bit era pixel art, every drawing on one shared pixel grid, hard square pixels, no blur, no smooth gradients, no painterly texture, no 3D render. One-pixel warm near-black outline, 4 to 5 shades per color, cool shadows and warm highlights, muted earthy palette, clear silhouette, light from the top-left, dark post-apocalyptic survival mood. No text, no letters, no numbers, no watermark, no lines between cells, no ground, no cast shadow. Background: flat solid #FF00FF magenta everywhere.
```

### 118. Kilitli kamp kapısı (`Night_Door`)

Kilitli, Çatlak, Kırık

```
One picture with exactly 3 separate drawings in 1 row and 3 columns, equal cells, one drawing centered in each cell, wide empty gaps, nothing touches. In reading order: 1) a heavy wooden double gate of a refugee camp, barred from outside with nailed planks and an iron chain; 2) exactly the same gate, two planks broken, long cracks, chain bent; 3) exactly the same gate smashed open, one wing hanging from its hinge, broken planks on the ground. View of every drawing: map object seen from above at a three-quarter angle, front and top both visible, sits on the ground. Style: match the art style of the attached reference image, same pixel size, same colors, same outline, same light, but do not copy its objects. 32-bit era pixel art, every drawing on one shared pixel grid, hard square pixels, no blur, no smooth gradients, no painterly texture, no 3D render. One-pixel warm near-black outline, 4 to 5 shades per color, cool shadows and warm highlights, muted earthy palette, clear silhouette, light from the top-left, dark post-apocalyptic survival mood. No text, no letters, no numbers, no watermark, no lines between cells, no ground, no cast shadow. Background: flat solid #FF00FF magenta everywhere.
```

### 119. Nöbetçi (açılıştaki sen) (`Figure_Guard`)

```
One square picture, a model turnaround sheet with exactly four views of one and the same subject in 2 rows and 2 columns, equal cells, one view centered in each cell, wide empty gaps, nothing touches, nothing is cut off. The subject: a young camp guard of the old days, dark green uniform coat with soot stains, rolled sleeves, short messy hair, leather gloves, empty hands, brave tired face. Body: realistic adult proportions, about seven and a half heads tall, believable anatomy, a readable human face where it is not covered. Materials look real: worn cloth with folds, scratched metal, creased leather, not a toy, not a doll, not chibi. Pose: calm neutral stance, feet a little apart, arms slightly away from the body, exactly the same pose in all four views. Top left cell: front view, facing the viewer. Top right cell: exact right side view, turned 90 degrees, facing the right edge of the picture, the right shoulder toward the viewer. Bottom left cell: exact back view, facing away. Bottom right cell: top view, seen straight down from directly above, its front pointing to the bottom edge of the picture. The first three views share one camera: slightly from above at a three-quarter angle, no perspective, no tilt to the left or right. All four views have the same scale: identical height and feet on the same line in the first three, identical width in the front, back and top views. Every item, strap, color and scar stays on the same side of the body in every view. Style: match the art style of the attached reference image, same pixel size, same colors, same outline, same light, but do not copy its objects. 32-bit era pixel art, every drawing on one shared pixel grid, hard square pixels, no blur, no smooth gradients, no painterly texture, no 3D render. One-pixel warm near-black outline, 4 to 5 shades per color, cool shadows and warm highlights, muted earthy palette, clear silhouette, light from the top-left, dark post-apocalyptic survival mood. No text, no letters, no numbers, no watermark, no lines between cells, no ground, no cast shadow. Background: flat solid #FF00FF magenta everywhere.
```

### 120. Elena, yedi yaşında (`Figure_Elena_Child`)

```
One square picture, a model turnaround sheet with exactly four views of one and the same subject in 2 rows and 2 columns, equal cells, one view centered in each cell, wide empty gaps, nothing touches, nothing is cut off. The subject: a seven year old girl, red-brown hair in two braids, a white nightgown under an oversized khaki coat, muddy boots, holding a small cloth rabbit, child proportions. Body: realistic proportions of a real child of that age. Materials look real: worn cloth with folds, scratched metal, creased leather, not a toy, not a doll, not chibi. Pose: calm neutral stance, feet a little apart, arms slightly away from the body, exactly the same pose in all four views. Top left cell: front view, facing the viewer. Top right cell: exact right side view, turned 90 degrees, facing the right edge of the picture, the right shoulder toward the viewer. Bottom left cell: exact back view, facing away. Bottom right cell: top view, seen straight down from directly above, its front pointing to the bottom edge of the picture. The first three views share one camera: slightly from above at a three-quarter angle, no perspective, no tilt to the left or right. All four views have the same scale: identical height and feet on the same line in the first three, identical width in the front, back and top views. Every item, strap, color and scar stays on the same side of the body in every view. Style: match the art style of the attached reference image, same pixel size, same colors, same outline, same light, but do not copy its objects. 32-bit era pixel art, every drawing on one shared pixel grid, hard square pixels, no blur, no smooth gradients, no painterly texture, no 3D render. One-pixel warm near-black outline, 4 to 5 shades per color, cool shadows and warm highlights, muted earthy palette, clear silhouette, light from the top-left, dark post-apocalyptic survival mood. No text, no letters, no numbers, no watermark, no lines between cells, no ground, no cast shadow. Background: flat solid #FF00FF magenta everywhere.
```

### 121. Mira, Elena'nın annesi (`Figure_Mira`)

```
One square picture, a model turnaround sheet with exactly four views of one and the same subject in 2 rows and 2 columns, equal cells, one view centered in each cell, wide empty gaps, nothing touches, nothing is cut off. The subject: a woman in her thirties with the same red-brown hair tied back, a nurse apron over a dark dress, a red cross armband, soot on her face, determined. Body: realistic adult proportions, about seven and a half heads tall, believable anatomy, a readable human face where it is not covered. Materials look real: worn cloth with folds, scratched metal, creased leather, not a toy, not a doll, not chibi. Pose: calm neutral stance, feet a little apart, arms slightly away from the body, exactly the same pose in all four views. Top left cell: front view, facing the viewer. Top right cell: exact right side view, turned 90 degrees, facing the right edge of the picture, the right shoulder toward the viewer. Bottom left cell: exact back view, facing away. Bottom right cell: top view, seen straight down from directly above, its front pointing to the bottom edge of the picture. The first three views share one camera: slightly from above at a three-quarter angle, no perspective, no tilt to the left or right. All four views have the same scale: identical height and feet on the same line in the first three, identical width in the front, back and top views. Every item, strap, color and scar stays on the same side of the body in every view. Style: match the art style of the attached reference image, same pixel size, same colors, same outline, same light, but do not copy its objects. 32-bit era pixel art, every drawing on one shared pixel grid, hard square pixels, no blur, no smooth gradients, no painterly texture, no 3D render. One-pixel warm near-black outline, 4 to 5 shades per color, cool shadows and warm highlights, muted earthy palette, clear silhouette, light from the top-left, dark post-apocalyptic survival mood. No text, no letters, no numbers, no watermark, no lines between cells, no ground, no cast shadow. Background: flat solid #FF00FF magenta everywhere.
```

## Karakterler, dört görünüş

Sen ön, sağ, arka ve üstü çizdirirsin; sol yanı ve dört çaprazı ben bu dördünden kodla çıkarırım. Dört görünüş tek kare resimde, 2 satır 2 sütun.
Bir görünüş öbürlerine uymuyorsa (başka kıyafet, başka boy, eksik eşya) o resmi yeniden ürettir: çaprazlar ancak dördü tutarsa temiz çıkar.

### 122. Doktor Elena, dört görünüş (`Figure_Elena_Directions`)

```
One square picture, a model turnaround sheet with exactly four views of one and the same subject in 2 rows and 2 columns, equal cells, one view centered in each cell, wide empty gaps, nothing touches, nothing is cut off. The subject: a calm woman doctor in her late thirties, red-brown hair in a bun, long white coat over a green field shirt, stethoscope, medical bag. Body: realistic adult proportions, about seven and a half heads tall, believable anatomy, a readable human face where it is not covered. Materials look real: worn cloth with folds, scratched metal, creased leather, not a toy, not a doll, not chibi. Pose: calm neutral stance, feet a little apart, arms slightly away from the body, exactly the same pose in all four views. Top left cell: front view, facing the viewer. Top right cell: exact right side view, turned 90 degrees, facing the right edge of the picture, the right shoulder toward the viewer. Bottom left cell: exact back view, facing away. Bottom right cell: top view, seen straight down from directly above, its front pointing to the bottom edge of the picture. The first three views share one camera: slightly from above at a three-quarter angle, no perspective, no tilt to the left or right. All four views have the same scale: identical height and feet on the same line in the first three, identical width in the front, back and top views. Every item, strap, color and scar stays on the same side of the body in every view. Style: match the art style of the attached reference image, same pixel size, same colors, same outline, same light, but do not copy its objects. 32-bit era pixel art, every drawing on one shared pixel grid, hard square pixels, no blur, no smooth gradients, no painterly texture, no 3D render. One-pixel warm near-black outline, 4 to 5 shades per color, cool shadows and warm highlights, muted earthy palette, clear silhouette, light from the top-left, dark post-apocalyptic survival mood. No text, no letters, no numbers, no watermark, no lines between cells, no ground, no cast shadow. Background: flat solid #FF00FF magenta everywhere.
```

### 123. Yaşlı Silas, dört görünüş (`Figure_Silas_Directions`)

```
One square picture, a model turnaround sheet with exactly four views of one and the same subject in 2 rows and 2 columns, equal cells, one view centered in each cell, wide empty gaps, nothing touches, nothing is cut off. The subject: an old bearded man with a wooden walking stick, grey hooded cloak, lantern on the belt. Body: realistic adult proportions, about seven and a half heads tall, believable anatomy, a readable human face where it is not covered. Materials look real: worn cloth with folds, scratched metal, creased leather, not a toy, not a doll, not chibi. Pose: calm neutral stance, feet a little apart, arms slightly away from the body, exactly the same pose in all four views. Top left cell: front view, facing the viewer. Top right cell: exact right side view, turned 90 degrees, facing the right edge of the picture, the right shoulder toward the viewer. Bottom left cell: exact back view, facing away. Bottom right cell: top view, seen straight down from directly above, its front pointing to the bottom edge of the picture. The first three views share one camera: slightly from above at a three-quarter angle, no perspective, no tilt to the left or right. All four views have the same scale: identical height and feet on the same line in the first three, identical width in the front, back and top views. Every item, strap, color and scar stays on the same side of the body in every view. Style: match the art style of the attached reference image, same pixel size, same colors, same outline, same light, but do not copy its objects. 32-bit era pixel art, every drawing on one shared pixel grid, hard square pixels, no blur, no smooth gradients, no painterly texture, no 3D render. One-pixel warm near-black outline, 4 to 5 shades per color, cool shadows and warm highlights, muted earthy palette, clear silhouette, light from the top-left, dark post-apocalyptic survival mood. No text, no letters, no numbers, no watermark, no lines between cells, no ground, no cast shadow. Background: flat solid #FF00FF magenta everywhere.
```

### 124. Büyücü Aldric, dört görünüş (`Figure_Aldric_Directions`)

```
One square picture, a model turnaround sheet with exactly four views of one and the same subject in 2 rows and 2 columns, equal cells, one view centered in each cell, wide empty gaps, nothing touches, nothing is cut off. The subject: an old wizard with a long white beard, deep purple hooded robe with small gold root patterns, a gnarled staff with a jade seed. Body: realistic adult proportions, about seven and a half heads tall, believable anatomy, a readable human face where it is not covered. Materials look real: worn cloth with folds, scratched metal, creased leather, not a toy, not a doll, not chibi. Pose: calm neutral stance, feet a little apart, arms slightly away from the body, exactly the same pose in all four views. Top left cell: front view, facing the viewer. Top right cell: exact right side view, turned 90 degrees, facing the right edge of the picture, the right shoulder toward the viewer. Bottom left cell: exact back view, facing away. Bottom right cell: top view, seen straight down from directly above, its front pointing to the bottom edge of the picture. The first three views share one camera: slightly from above at a three-quarter angle, no perspective, no tilt to the left or right. All four views have the same scale: identical height and feet on the same line in the first three, identical width in the front, back and top views. Every item, strap, color and scar stays on the same side of the body in every view. Style: match the art style of the attached reference image, same pixel size, same colors, same outline, same light, but do not copy its objects. 32-bit era pixel art, every drawing on one shared pixel grid, hard square pixels, no blur, no smooth gradients, no painterly texture, no 3D render. One-pixel warm near-black outline, 4 to 5 shades per color, cool shadows and warm highlights, muted earthy palette, clear silhouette, light from the top-left, dark post-apocalyptic survival mood. No text, no letters, no numbers, no watermark, no lines between cells, no ground, no cast shadow. Background: flat solid #FF00FF magenta everywhere.
```

### 125. Komutan Diana, dört görünüş (`Figure_Diana_Directions`)

```
One square picture, a model turnaround sheet with exactly four views of one and the same subject in 2 rows and 2 columns, equal cells, one view centered in each cell, wide empty gaps, nothing touches, nothing is cut off. The subject: a strong woman commander, dark blue armored vest, short black hair, scar on the cheek, rifle on the back. Body: realistic adult proportions, about seven and a half heads tall, believable anatomy, a readable human face where it is not covered. Materials look real: worn cloth with folds, scratched metal, creased leather, not a toy, not a doll, not chibi. Pose: calm neutral stance, feet a little apart, arms slightly away from the body, exactly the same pose in all four views. Top left cell: front view, facing the viewer. Top right cell: exact right side view, turned 90 degrees, facing the right edge of the picture, the right shoulder toward the viewer. Bottom left cell: exact back view, facing away. Bottom right cell: top view, seen straight down from directly above, its front pointing to the bottom edge of the picture. The first three views share one camera: slightly from above at a three-quarter angle, no perspective, no tilt to the left or right. All four views have the same scale: identical height and feet on the same line in the first three, identical width in the front, back and top views. Every item, strap, color and scar stays on the same side of the body in every view. Style: match the art style of the attached reference image, same pixel size, same colors, same outline, same light, but do not copy its objects. 32-bit era pixel art, every drawing on one shared pixel grid, hard square pixels, no blur, no smooth gradients, no painterly texture, no 3D render. One-pixel warm near-black outline, 4 to 5 shades per color, cool shadows and warm highlights, muted earthy palette, clear silhouette, light from the top-left, dark post-apocalyptic survival mood. No text, no letters, no numbers, no watermark, no lines between cells, no ground, no cast shadow. Background: flat solid #FF00FF magenta everywhere.
```

### 126. Tamirci Viktor, dört görünüş (`Figure_Viktor_Directions`)

```
One square picture, a model turnaround sheet with exactly four views of one and the same subject in 2 rows and 2 columns, equal cells, one view centered in each cell, wide empty gaps, nothing touches, nothing is cut off. The subject: a big mechanic with a brown beard, orange work overalls stained with oil, tool belt, a wrench in one hand. Body: realistic adult proportions, about seven and a half heads tall, believable anatomy, a readable human face where it is not covered. Materials look real: worn cloth with folds, scratched metal, creased leather, not a toy, not a doll, not chibi. Pose: calm neutral stance, feet a little apart, arms slightly away from the body, exactly the same pose in all four views. Top left cell: front view, facing the viewer. Top right cell: exact right side view, turned 90 degrees, facing the right edge of the picture, the right shoulder toward the viewer. Bottom left cell: exact back view, facing away. Bottom right cell: top view, seen straight down from directly above, its front pointing to the bottom edge of the picture. The first three views share one camera: slightly from above at a three-quarter angle, no perspective, no tilt to the left or right. All four views have the same scale: identical height and feet on the same line in the first three, identical width in the front, back and top views. Every item, strap, color and scar stays on the same side of the body in every view. Style: match the art style of the attached reference image, same pixel size, same colors, same outline, same light, but do not copy its objects. 32-bit era pixel art, every drawing on one shared pixel grid, hard square pixels, no blur, no smooth gradients, no painterly texture, no 3D render. One-pixel warm near-black outline, 4 to 5 shades per color, cool shadows and warm highlights, muted earthy palette, clear silhouette, light from the top-left, dark post-apocalyptic survival mood. No text, no letters, no numbers, no watermark, no lines between cells, no ground, no cast shadow. Background: flat solid #FF00FF magenta everywhere.
```

### 127. Köpekçi Jack, dört görünüş (`Figure_Jack_Directions`)

```
One square picture, a model turnaround sheet with exactly four views of one and the same subject in 2 rows and 2 columns, equal cells, one view centered in each cell, wide empty gaps, nothing touches, nothing is cut off. The subject: a thin smiling man with a wide hat, brown vest, dog leashes and a whistle around his neck. Body: realistic adult proportions, about seven and a half heads tall, believable anatomy, a readable human face where it is not covered. Materials look real: worn cloth with folds, scratched metal, creased leather, not a toy, not a doll, not chibi. Pose: calm neutral stance, feet a little apart, arms slightly away from the body, exactly the same pose in all four views. Top left cell: front view, facing the viewer. Top right cell: exact right side view, turned 90 degrees, facing the right edge of the picture, the right shoulder toward the viewer. Bottom left cell: exact back view, facing away. Bottom right cell: top view, seen straight down from directly above, its front pointing to the bottom edge of the picture. The first three views share one camera: slightly from above at a three-quarter angle, no perspective, no tilt to the left or right. All four views have the same scale: identical height and feet on the same line in the first three, identical width in the front, back and top views. Every item, strap, color and scar stays on the same side of the body in every view. Style: match the art style of the attached reference image, same pixel size, same colors, same outline, same light, but do not copy its objects. 32-bit era pixel art, every drawing on one shared pixel grid, hard square pixels, no blur, no smooth gradients, no painterly texture, no 3D render. One-pixel warm near-black outline, 4 to 5 shades per color, cool shadows and warm highlights, muted earthy palette, clear silhouette, light from the top-left, dark post-apocalyptic survival mood. No text, no letters, no numbers, no watermark, no lines between cells, no ground, no cast shadow. Background: flat solid #FF00FF magenta everywhere.
```

### 128. Gezgin Tüccar Marco, dört görünüş (`Figure_Marco_Directions`)

```
One square picture, a model turnaround sheet with exactly four views of one and the same subject in 2 rows and 2 columns, equal cells, one view centered in each cell, wide empty gaps, nothing touches, nothing is cut off. The subject: a round cheerful merchant with a curled moustache, a green travel coat, a huge backpack full of goods. Body: realistic adult proportions, about seven and a half heads tall, believable anatomy, a readable human face where it is not covered. Materials look real: worn cloth with folds, scratched metal, creased leather, not a toy, not a doll, not chibi. Pose: calm neutral stance, feet a little apart, arms slightly away from the body, exactly the same pose in all four views. Top left cell: front view, facing the viewer. Top right cell: exact right side view, turned 90 degrees, facing the right edge of the picture, the right shoulder toward the viewer. Bottom left cell: exact back view, facing away. Bottom right cell: top view, seen straight down from directly above, its front pointing to the bottom edge of the picture. The first three views share one camera: slightly from above at a three-quarter angle, no perspective, no tilt to the left or right. All four views have the same scale: identical height and feet on the same line in the first three, identical width in the front, back and top views. Every item, strap, color and scar stays on the same side of the body in every view. Style: match the art style of the attached reference image, same pixel size, same colors, same outline, same light, but do not copy its objects. 32-bit era pixel art, every drawing on one shared pixel grid, hard square pixels, no blur, no smooth gradients, no painterly texture, no 3D render. One-pixel warm near-black outline, 4 to 5 shades per color, cool shadows and warm highlights, muted earthy palette, clear silhouette, light from the top-left, dark post-apocalyptic survival mood. No text, no letters, no numbers, no watermark, no lines between cells, no ground, no cast shadow. Background: flat solid #FF00FF magenta everywhere.
```

## Yollar ve köprüler

Parçalar uç uca eklenir: iki ucun da düz kesilmiş olması önemli.

### 129. Taş köprü (`Bridge_Stone`)

Yatay, Dikey

```
One picture with exactly 2 separate drawings in 1 row and 2 columns, equal cells, one drawing centered in each cell, wide empty gaps, nothing touches. In reading order: 1) an old mossy stone bridge deck with low stone railings on both long sides, running from left to right; 2) the same old mossy stone bridge deck with low stone railings on both long sides, running from top to bottom. View of every drawing: seen from above at a three-quarter angle, a straight piece whose two cut ends are perfectly flat so copies can be placed end to end without a visible seam, same thickness at both ends. Style: match the art style of the attached reference image, same pixel size, same colors, same outline, same light, but do not copy its objects. 32-bit era pixel art, every drawing on one shared pixel grid, hard square pixels, no blur, no smooth gradients, no painterly texture, no 3D render. One-pixel warm near-black outline, 4 to 5 shades per color, cool shadows and warm highlights, muted earthy palette, clear silhouette, light from the top-left, dark post-apocalyptic survival mood. No text, no letters, no numbers, no watermark, no lines between cells, no ground, no cast shadow. Background: flat solid #FF00FF magenta everywhere.
```

### 130. Tahta köprü (`Bridge_Wood`)

Yatay, Dikey

```
One picture with exactly 2 separate drawings in 1 row and 2 columns, equal cells, one drawing centered in each cell, wide empty gaps, nothing touches. In reading order: 1) a wooden plank bridge with rope railings and round posts, running from left to right; 2) the same wooden plank bridge with rope railings and round posts, running from top to bottom. View of every drawing: seen from above at a three-quarter angle, a straight piece whose two cut ends are perfectly flat so copies can be placed end to end without a visible seam, same thickness at both ends. Style: match the art style of the attached reference image, same pixel size, same colors, same outline, same light, but do not copy its objects. 32-bit era pixel art, every drawing on one shared pixel grid, hard square pixels, no blur, no smooth gradients, no painterly texture, no 3D render. One-pixel warm near-black outline, 4 to 5 shades per color, cool shadows and warm highlights, muted earthy palette, clear silhouette, light from the top-left, dark post-apocalyptic survival mood. No text, no letters, no numbers, no watermark, no lines between cells, no ground, no cast shadow. Background: flat solid #FF00FF magenta everywhere.
```

### 131. Bataklık yolu (`Boardwalk`)

Yatay, Dikey, Köşe, Kırık

```
One picture with exactly 4 separate drawings in 2 rows and 2 columns, equal cells, one drawing centered in each cell, wide empty gaps, nothing touches. In reading order: 1) a narrow swamp boardwalk of wet planks on short stakes, running from left to right; 2) the same swamp boardwalk, running from top to bottom; 3) the same swamp boardwalk turning a right angle, one flat end at the left and one flat end at the bottom; 4) the same swamp boardwalk running from left to right with missing and broken planks in the middle. View of every drawing: seen from above at a three-quarter angle, a straight piece whose two cut ends are perfectly flat so copies can be placed end to end without a visible seam, same thickness at both ends. Style: match the art style of the attached reference image, same pixel size, same colors, same outline, same light, but do not copy its objects. 32-bit era pixel art, every drawing on one shared pixel grid, hard square pixels, no blur, no smooth gradients, no painterly texture, no 3D render. One-pixel warm near-black outline, 4 to 5 shades per color, cool shadows and warm highlights, muted earthy palette, clear silhouette, light from the top-left, dark post-apocalyptic survival mood. No text, no letters, no numbers, no watermark, no lines between cells, no ground, no cast shadow. Background: flat solid #FF00FF magenta everywhere.
```

### 132. Siper (`Trench`)

Yatay, Dikey, Köşe, Uç

```
One picture with exactly 4 separate drawings in 2 rows and 2 columns, equal cells, one drawing centered in each cell, wide empty gaps, nothing touches. In reading order: 1) a military trench with sandbag edges and wooden wall boards, dark muddy floor, running from left to right; 2) the same trench running from top to bottom; 3) the same trench turning a right angle, one flat end at the left and one flat end at the bottom; 4) the same trench ending on the right with a small wooden ladder and sandbags, flat end at the left. View of every drawing: seen from above at a three-quarter angle, a straight piece whose two cut ends are perfectly flat so copies can be placed end to end without a visible seam, same thickness at both ends. Style: match the art style of the attached reference image, same pixel size, same colors, same outline, same light, but do not copy its objects. 32-bit era pixel art, every drawing on one shared pixel grid, hard square pixels, no blur, no smooth gradients, no painterly texture, no 3D render. One-pixel warm near-black outline, 4 to 5 shades per color, cool shadows and warm highlights, muted earthy palette, clear silhouette, light from the top-left, dark post-apocalyptic survival mood. No text, no letters, no numbers, no watermark, no lines between cells, no ground, no cast shadow. Background: flat solid #FF00FF magenta everywhere.
```

### 133. Kaldırım kenarı (`Curb`)

Yatay, Dikey, Köşe, Kırık

```
One picture with exactly 4 separate drawings in 2 rows and 2 columns, equal cells, one drawing centered in each cell, wide empty gaps, nothing touches. In reading order: 1) a grey concrete sidewalk curb with cracks and small weeds, running from left to right; 2) the same curb running from top to bottom; 3) the same curb turning a rounded right angle; 4) the same curb running from left to right, broken in the middle with rubble. View of every drawing: seen from above at a three-quarter angle, a straight piece whose two cut ends are perfectly flat so copies can be placed end to end without a visible seam, same thickness at both ends. Style: match the art style of the attached reference image, same pixel size, same colors, same outline, same light, but do not copy its objects. 32-bit era pixel art, every drawing on one shared pixel grid, hard square pixels, no blur, no smooth gradients, no painterly texture, no 3D render. One-pixel warm near-black outline, 4 to 5 shades per color, cool shadows and warm highlights, muted earthy palette, clear silhouette, light from the top-left, dark post-apocalyptic survival mood. No text, no letters, no numbers, no watermark, no lines between cells, no ground, no cast shadow. Background: flat solid #FF00FF magenta everywhere.
```

### 134. Yıkık demiryolu köprüsü (`Bridge_Rail`)

```
One picture with one drawing: a long rusty steel railway bridge running from left to right, the rails bent, the middle section partly collapsed, a freight wagon hanging at the broken edge. View: map object seen from above at a three-quarter angle, front and top both visible, sits on the ground. Style: match the art style of the attached reference image, same pixel size, same colors, same outline, same light, but do not copy its objects. 32-bit era pixel art, every drawing on one shared pixel grid, hard square pixels, no blur, no smooth gradients, no painterly texture, no 3D render. One-pixel warm near-black outline, 4 to 5 shades per color, cool shadows and warm highlights, muted earthy palette, clear silhouette, light from the top-left, dark post-apocalyptic survival mood. No text, no letters, no numbers, no watermark, no lines between cells, no ground, no cast shadow. Background: flat solid #FF00FF magenta everywhere.
```

## Bölge simgeleri

Her bölgede uzaktan görünen, yolu bulduran büyük yapılar.

### 135. Mağara ağzı (`Cave_Mouth`)

```
One picture with one drawing: the entrance of a dark cave in a mossy grey rock face, wooden mine beams around the opening, an old lantern, the inside is black. View: map object seen from above at a three-quarter angle, front and top both visible, sits on the ground. Style: match the art style of the attached reference image, same pixel size, same colors, same outline, same light, but do not copy its objects. 32-bit era pixel art, every drawing on one shared pixel grid, hard square pixels, no blur, no smooth gradients, no painterly texture, no 3D render. One-pixel warm near-black outline, 4 to 5 shades per color, cool shadows and warm highlights, muted earthy palette, clear silhouette, light from the top-left, dark post-apocalyptic survival mood. No text, no letters, no numbers, no watermark, no lines between cells, no ground, no cast shadow. Background: flat solid #FF00FF magenta everywhere.
```

### 136. Yangın gözetleme kulesi (`Fire_Tower`)

```
One picture with one drawing: a very tall wooden fire lookout tower with crossed legs, a stair, a small cabin with glass windows and a red signal lamp on top. View: building seen from above at a three-quarter isometric angle, left and right walls and the roof visible, sits on the ground. Style: match the art style of the attached reference image, same pixel size, same colors, same outline, same light, but do not copy its objects. 32-bit era pixel art, every drawing on one shared pixel grid, hard square pixels, no blur, no smooth gradients, no painterly texture, no 3D render. One-pixel warm near-black outline, 4 to 5 shades per color, cool shadows and warm highlights, muted earthy palette, clear silhouette, light from the top-left, dark post-apocalyptic survival mood. No text, no letters, no numbers, no watermark, no lines between cells, no ground, no cast shadow. Background: flat solid #FF00FF magenta everywhere.
```

### 137. Dev söğüt (`Willow_Giant`)

```
One picture with one drawing: an enormous ancient weeping willow, trunk as wide as a house with a small dark hollow, long hanging branches, jade glow deep inside the hollow. View: map object seen from above at a three-quarter angle, front and top both visible, sits on the ground. Style: match the art style of the attached reference image, same pixel size, same colors, same outline, same light, but do not copy its objects. 32-bit era pixel art, every drawing on one shared pixel grid, hard square pixels, no blur, no smooth gradients, no painterly texture, no 3D render. One-pixel warm near-black outline, 4 to 5 shades per color, cool shadows and warm highlights, muted earthy palette, clear silhouette, light from the top-left, dark post-apocalyptic survival mood. No text, no letters, no numbers, no watermark, no lines between cells, no ground, no cast shadow. Background: flat solid #FF00FF magenta everywhere.
```

### 138. Metro girişi (`Metro_Entrance`)

```
One picture with one drawing: a ruined city metro entrance with a wide stair going down into darkness, cracked tiles, a broken sign with a plain round symbol and no letters, one flickering lamp. View: map object seen from above at a three-quarter angle, front and top both visible, sits on the ground. Style: match the art style of the attached reference image, same pixel size, same colors, same outline, same light, but do not copy its objects. 32-bit era pixel art, every drawing on one shared pixel grid, hard square pixels, no blur, no smooth gradients, no painterly texture, no 3D render. One-pixel warm near-black outline, 4 to 5 shades per color, cool shadows and warm highlights, muted earthy palette, clear silhouette, light from the top-left, dark post-apocalyptic survival mood. No text, no letters, no numbers, no watermark, no lines between cells, no ground, no cast shadow. Background: flat solid #FF00FF magenta everywhere.
```

### 139. Radyo kulesi (`Radio_Tower`)

```
One picture with one drawing: a tall red and white steel radio tower with guy cables, dishes, a small concrete hut at its foot and a warning light on top. View: building seen from above at a three-quarter isometric angle, left and right walls and the roof visible, sits on the ground. Style: match the art style of the attached reference image, same pixel size, same colors, same outline, same light, but do not copy its objects. 32-bit era pixel art, every drawing on one shared pixel grid, hard square pixels, no blur, no smooth gradients, no painterly texture, no 3D render. One-pixel warm near-black outline, 4 to 5 shades per color, cool shadows and warm highlights, muted earthy palette, clear silhouette, light from the top-left, dark post-apocalyptic survival mood. No text, no letters, no numbers, no watermark, no lines between cells, no ground, no cast shadow. Background: flat solid #FF00FF magenta everywhere.
```

### 140. Tünel ağzı (`Tunnel_Mouth`)

```
One picture with one drawing: the concrete mouth of a road tunnel in a hillside, two lanes, half blocked by wrecked cars and warning barriers, the inside is black. View: map object seen from above at a three-quarter angle, front and top both visible, sits on the ground. Style: match the art style of the attached reference image, same pixel size, same colors, same outline, same light, but do not copy its objects. 32-bit era pixel art, every drawing on one shared pixel grid, hard square pixels, no blur, no smooth gradients, no painterly texture, no 3D render. One-pixel warm near-black outline, 4 to 5 shades per color, cool shadows and warm highlights, muted earthy palette, clear silhouette, light from the top-left, dark post-apocalyptic survival mood. No text, no letters, no numbers, no watermark, no lines between cells, no ground, no cast shadow. Background: flat solid #FF00FF magenta everywhere.
```

### 141. Motel (`Motel`)

```
One picture with one drawing: an abandoned roadside desert motel, one floor, a row of doors, a faded turquoise wall, a tall broken neon sign with no letters, sand piled against the walls. View: building seen from above at a three-quarter isometric angle, left and right walls and the roof visible, sits on the ground. Style: match the art style of the attached reference image, same pixel size, same colors, same outline, same light, but do not copy its objects. 32-bit era pixel art, every drawing on one shared pixel grid, hard square pixels, no blur, no smooth gradients, no painterly texture, no 3D render. One-pixel warm near-black outline, 4 to 5 shades per color, cool shadows and warm highlights, muted earthy palette, clear silhouette, light from the top-left, dark post-apocalyptic survival mood. No text, no letters, no numbers, no watermark, no lines between cells, no ground, no cast shadow. Background: flat solid #FF00FF magenta everywhere.
```

### 142. Yanmış ev (`House_Burnt`)

1, 2

```
One picture with exactly 2 separate drawings in 1 row and 2 columns, equal cells, one drawing centered in each cell, wide empty gaps, nothing touches. In reading order: 1) a burnt down wooden family house, half of the roof collapsed, black beams, orange embers between the planks; 2) a burnt out stone village house without a roof, black window holes, ash heaps, one wall fallen. View of every drawing: building seen from above at a three-quarter isometric angle, left and right walls and the roof visible, sits on the ground. Style: match the art style of the attached reference image, same pixel size, same colors, same outline, same light, but do not copy its objects. 32-bit era pixel art, every drawing on one shared pixel grid, hard square pixels, no blur, no smooth gradients, no painterly texture, no 3D render. One-pixel warm near-black outline, 4 to 5 shades per color, cool shadows and warm highlights, muted earthy palette, clear silhouette, light from the top-left, dark post-apocalyptic survival mood. No text, no letters, no numbers, no watermark, no lines between cells, no ground, no cast shadow. Background: flat solid #FF00FF magenta everywhere.
```

### 143. Rüzgâr türbini (`Wind_Turbine`)

Gövde, Kanatlar

```
One picture with exactly 2 separate drawings in 1 row and 2 columns, equal cells, one drawing centered in each cell, wide empty gaps, nothing touches. In reading order: 1) a tall old white wind turbine tower with rust stains and a small door, WITHOUT any blades, only the round hub on top; 2) only the three long white rusty blades of a wind turbine joined at a round hub, front view, perfectly symmetric, nothing else. View of every drawing: map object seen from above at a three-quarter angle, front and top both visible, sits on the ground. Style: match the art style of the attached reference image, same pixel size, same colors, same outline, same light, but do not copy its objects. 32-bit era pixel art, every drawing on one shared pixel grid, hard square pixels, no blur, no smooth gradients, no painterly texture, no 3D render. One-pixel warm near-black outline, 4 to 5 shades per color, cool shadows and warm highlights, muted earthy palette, clear silhouette, light from the top-left, dark post-apocalyptic survival mood. No text, no letters, no numbers, no watermark, no lines between cells, no ground, no cast shadow. Background: flat solid #FF00FF magenta everywhere.
```

### 144. Cadının kazanı (`Witch_Cauldron`)

```
One picture with one drawing: a huge black iron cauldron over a fire of roots, thick glowing green brew bubbling, bones, herbs and candles around it. View: map object seen from above at a three-quarter angle, front and top both visible, sits on the ground. Style: match the art style of the attached reference image, same pixel size, same colors, same outline, same light, but do not copy its objects. 32-bit era pixel art, every drawing on one shared pixel grid, hard square pixels, no blur, no smooth gradients, no painterly texture, no 3D render. One-pixel warm near-black outline, 4 to 5 shades per color, cool shadows and warm highlights, muted earthy palette, clear silhouette, light from the top-left, dark post-apocalyptic survival mood. No text, no letters, no numbers, no watermark, no lines between cells, no ground, no cast shadow. Background: flat solid #FF00FF magenta everywhere.
```

### 145. Deniz feneri (`Lighthouse`)

```
One picture with one drawing: a tall stone lighthouse covered with ice and icicles, faded red stripes, a glass lamp room on top, a small keeper hut at its foot. View: building seen from above at a three-quarter isometric angle, left and right walls and the roof visible, sits on the ground. Style: match the art style of the attached reference image, same pixel size, same colors, same outline, same light, but do not copy its objects. 32-bit era pixel art, every drawing on one shared pixel grid, hard square pixels, no blur, no smooth gradients, no painterly texture, no 3D render. One-pixel warm near-black outline, 4 to 5 shades per color, cool shadows and warm highlights, muted earthy palette, clear silhouette, light from the top-left, dark post-apocalyptic survival mood. No text, no letters, no numbers, no watermark, no lines between cells, no ground, no cast shadow. Background: flat solid #FF00FF magenta everywhere.
```

### 146. Liman vinci (`Harbor_Crane`)

```
One picture with one drawing: a giant rusty yellow harbor gantry crane with a hanging container, snow on its beams. View: building seen from above at a three-quarter isometric angle, left and right walls and the roof visible, sits on the ground. Style: match the art style of the attached reference image, same pixel size, same colors, same outline, same light, but do not copy its objects. 32-bit era pixel art, every drawing on one shared pixel grid, hard square pixels, no blur, no smooth gradients, no painterly texture, no 3D render. One-pixel warm near-black outline, 4 to 5 shades per color, cool shadows and warm highlights, muted earthy palette, clear silhouette, light from the top-left, dark post-apocalyptic survival mood. No text, no letters, no numbers, no watermark, no lines between cells, no ground, no cast shadow. Background: flat solid #FF00FF magenta everywhere.
```

## Kahraman hareketleri

Dört görünüşü (105-108) beğenince yap. Her satır ayrı görsel: örnek resmin yanına kahramanın dört görünüşlü görselini de ekle, `POSE` yerine tablodakini yaz.
Önce sağ yan, sonra ön ve arka. Öbür kahramanlarda dosya adındaki `Kael` değişir.

```
The same character as in the attached character image, identical outfit, colors and proportions. POSE. Frames in one row with equal spacing, right side view, feet on the same line. Style: match the art style of the attached reference image, same pixel size, same colors, same outline, same light, but do not copy its objects. 32-bit era pixel art, every drawing on one shared pixel grid, hard square pixels, no blur, no smooth gradients, no painterly texture, no 3D render. One-pixel warm near-black outline, 4 to 5 shades per color, cool shadows and warm highlights, muted earthy palette, clear silhouette, light from the top-left, dark post-apocalyptic survival mood. No text, no watermark, no ground, no cast shadow. Background: flat solid #FF00FF magenta everywhere.
```

| Dosya adı | `POSE` | Kare |
|---|---|---|
| `Figure_Kael_Walk` | walk cycle, empty hands | 8 |
| `Figure_Kael_Run` | fast run cycle, leaning forward | 8 |
| `Figure_Kael_Slash` | one-handed sword slash: wind-up, strike, follow-through, the sword itself is NOT drawn, hand closed around an invisible handle | 6 |
| `Figure_Kael_Heavy` | two-handed overhead hammer smash: lift, swing, impact, the hammer is NOT drawn | 6 |
| `Figure_Kael_Aim` | aiming a rifle forward with both hands, the rifle is NOT drawn: aim, recoil, reload | 3 |
| `Figure_Kael_Roll` | dodge roll: dive, tuck, roll, stand up | 6 |
| `Figure_Kael_Hurt` | hit reaction and falling dead on the back | 6 |
| `Figure_Kael_Fish` | casting a fishing rod, waiting, pulling hard, holding up a fish, the rod is NOT drawn | 6 |

