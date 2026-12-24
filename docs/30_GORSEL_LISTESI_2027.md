# Görsel Listesi 2027

24 Aralık 2026'da yeniden yazıldı: sıra **en zayıftan** başlar. Zorunlu eksik yok; aşağıdakilerin hepsinin yerinde şu an oyunun kendi
çizimlerinden büyütülmüş, uyarlanmış ya da kodla çizilen bir görsel duruyor. Görsel gelince kod değişmeden yerine geçer.

**Bu listeden çıkanlar:** taş ve demir balta, taş ve demir kazma, tekerlek, motor, iki gövde, motosiklet ve araba simgesi. Onların asıl
çizimi oyunda var. Helikopter pisti, sokak lambası, varil, tezgâh ve dikey duvar da oyunun kendi çizimlerinden düzeltildi.

**Nasıl gönderilir:** dosya adını tablodaki gibi ver, hepsini tek tek ya da toplu gönder. Yeşil (yeşil eşyada mor) zemini ben temizler, boyutlandırır, yerine
koyarım. En az 1024×1024. Her istem olduğu gibi kopyalanabilir.

## 1. En zayıf: 4 zemin dokusu

Ekranın en büyük parçası zemin; bu dördünde aynı leke ızgara gibi tekrar ediyor. Kodla düzelmez, yeni çizim gerekir.

Aynı adla `assets/v2/ground/<ad>.webp` olur, 512×512, yeşil zemin yok, dört kenarı birbirine uymalı.

### `g_bswamp_alt`
Kara Bataklık suyu: aynı koyu leke ızgara gibi yan yana tekrar ediyor.
```
murky dark teal swamp water with tiny scattered lily pads, thin reeds and faint irregular ripples, seamless tileable top-down ground texture, 512x512, high quality detailed pixel art, crisp pixels, even flat lighting with no strong light or dark spots, no large single feature that would show a repeating grid, edges match on all four sides, dark post-apocalyptic survival game, no objects, no characters, no text, no watermark
```

### `g_city_main`
Banliyö asfaltı: beyaz yol çizgisi her yerde tekrar ediyor, her yer yol gibi duruyor.
```
worn dark blue-gray cracked asphalt without any road markings, fine cracks, small weeds in the cracks, scattered grit, seamless tileable top-down ground texture, 512x512, high quality detailed pixel art, crisp pixels, even flat lighting with no strong light or dark spots, no large single feature that would show a repeating grid, edges match on all four sides, dark post-apocalyptic survival game, no objects, no characters, no text, no watermark
```

### `g_harbor_alt`
Donmuş Liman buzu: yıldız biçimli çatlak ızgara gibi tekrar ediyor.
```
pale blue frozen harbor ice with thin irregular cracks of different lengths, light snow dusting, seamless tileable top-down ground texture, 512x512, high quality detailed pixel art, crisp pixels, even flat lighting with no strong light or dark spots, no large single feature that would show a repeating grid, edges match on all four sides, dark post-apocalyptic survival game, no objects, no characters, no text, no watermark
```

### `g_desert_alt`
Çöl Otoyolu kurumuş toprağı: aynı taş örgüsü fayans gibi görünüyor.
```
dried cracked red desert clay with irregular plates of many sizes, sand in the gaps, seamless tileable top-down ground texture, 512x512, high quality detailed pixel art, crisp pixels, even flat lighting with no strong light or dark spots, no large single feature that would show a repeating grid, edges match on all four sides, dark post-apocalyptic survival game, no objects, no characters, no text, no watermark
```

## 2. Küçük çizilmiş 42 eşya simgesi

Bunların aslı 23-41 piksel. Kodla büyütülüp keskinleştirildi, yine de 128-192 piksellik silah ve zırh simgelerinin yanında ayrıntısız kalıyor.
Sıra, oyuncunun en çok gördüğünden başlar: iksir ve ilaçlar, para, sık toplanan malzemeler.

### 1. Can İksiri (`potion_heal`), aslı 28 piksel
```
a small round glass flask of glowing crimson healing liquid with rising bubbles, cork stopper tied with twine. high quality detailed pixel-art style game icon, crisp edges, bold dark outline, rich hue-shifted shading, light from the top-left, dark post-apocalyptic survival game, premium mobile game art, centered single object, no text, no letters, no numbers, no watermark, no frame, no shadow on the background, flat solid #00FF00 green background
```

### 2. Hız İksiri (`potion_speed`), aslı 28 piksel
```
a slim faceted glass vial of swirling bright cyan liquid, silver cap, a tiny wind swirl inside. high quality detailed pixel-art style game icon, crisp edges, bold dark outline, rich hue-shifted shading, light from the top-left, dark post-apocalyptic survival game, premium mobile game art, centered single object, no text, no letters, no numbers, no watermark, no frame, no shadow on the background, flat solid #00FF00 green background
```

### 3. Güç İksiri (`potion_power`), aslı 28 piksel
```
a squat heavy glass bottle of burning orange liquid with a flame-like core, iron bands around the glass. high quality detailed pixel-art style game icon, crisp edges, bold dark outline, rich hue-shifted shading, light from the top-left, dark post-apocalyptic survival game, premium mobile game art, centered single object, no text, no letters, no numbers, no watermark, no frame, no shadow on the background, flat solid #00FF00 green background
```

### 4. İlk Yardım Kiti (`medkit`), aslı 27 piksel
```
a dented red metal first aid case with a white cross plate, two steel latches and a worn leather handle, three-quarter view. high quality detailed pixel-art style game icon, crisp edges, bold dark outline, rich hue-shifted shading, light from the top-left, dark post-apocalyptic survival game, premium mobile game art, centered single object, no text, no letters, no numbers, no watermark, no frame, no shadow on the background, flat solid #00FF00 green background
```

### 5. Bandaj (`bandage`), aslı 28 piksel
```
a thick roll of off-white gauze bandage, loose end hanging, a small safety pin. high quality detailed pixel-art style game icon, crisp edges, bold dark outline, rich hue-shifted shading, light from the top-left, dark post-apocalyptic survival game, premium mobile game art, centered single object, no text, no letters, no numbers, no watermark, no frame, no shadow on the background, flat solid #00FF00 green background
```

### 6. Konserve (`food`), aslı 28 piksel
```
an opened tin can of beans with a bent lid, torn paper label without letters, a spoon inside. high quality detailed pixel-art style game icon, crisp edges, bold dark outline, rich hue-shifted shading, light from the top-left, dark post-apocalyptic survival game, premium mobile game art, centered single object, no text, no letters, no numbers, no watermark, no frame, no shadow on the background, flat solid #00FF00 green background
```

### 7. Enerji İçeceği (`energy`), aslı 28 piksel
```
a crushed-edge slim aluminium energy drink can, blue and yellow lightning stripe without letters, condensation drops. high quality detailed pixel-art style game icon, crisp edges, bold dark outline, rich hue-shifted shading, light from the top-left, dark post-apocalyptic survival game, premium mobile game art, centered single object, no text, no letters, no numbers, no watermark, no frame, no shadow on the background, flat solid #00FF00 green background
```

### 8. Panzehir (`antidote`), aslı 28 piksel
```
a glass injection ampoule of bright green serum in a small leather holder with a syringe. high quality detailed pixel-art style game icon, crisp edges, bold dark outline, rich hue-shifted shading, light from the top-left, dark post-apocalyptic survival game, premium mobile game art, centered single object, no text, no letters, no numbers, no watermark, no frame, no shadow on the background, flat solid #FF00FF magenta background
```

### 9. Benzin (`fuel`), aslı 40 piksel
```
a battered red metal jerry can with a black spout and a fuel stain down one side. high quality detailed pixel-art style game icon, crisp edges, bold dark outline, rich hue-shifted shading, light from the top-left, dark post-apocalyptic survival game, premium mobile game art, centered single object, no text, no letters, no numbers, no watermark, no frame, no shadow on the background, flat solid #00FF00 green background
```

### 10. Altın (`coin`), aslı 25 piksel
```
a thick worn gold coin with a skull relief, bright rim highlight. high quality detailed pixel-art style game icon, crisp edges, bold dark outline, rich hue-shifted shading, light from the top-left, dark post-apocalyptic survival game, premium mobile game art, centered single object, no text, no letters, no numbers, no watermark, no frame, no shadow on the background, flat solid #00FF00 green background
```

### 11. Elmas (`gem`), aslı 23 piksel
```
a brilliant cut cyan diamond with sharp facets and a white sparkle. high quality detailed pixel-art style game icon, crisp edges, bold dark outline, rich hue-shifted shading, light from the top-left, dark post-apocalyptic survival game, premium mobile game art, centered single object, no text, no letters, no numbers, no watermark, no frame, no shadow on the background, flat solid #00FF00 green background
```

### 12. Odun (`wood`), aslı 40 piksel
```
three chopped logs tied with rope, pale cut ends showing rings. high quality detailed pixel-art style game icon, crisp edges, bold dark outline, rich hue-shifted shading, light from the top-left, dark post-apocalyptic survival game, premium mobile game art, centered single object, no text, no letters, no numbers, no watermark, no frame, no shadow on the background, flat solid #00FF00 green background
```

### 13. Taş (`stone`), aslı 35 piksel
```
a pile of three rough grey rocks with sharp chipped faces. high quality detailed pixel-art style game icon, crisp edges, bold dark outline, rich hue-shifted shading, light from the top-left, dark post-apocalyptic survival game, premium mobile game art, centered single object, no text, no letters, no numbers, no watermark, no frame, no shadow on the background, flat solid #00FF00 green background
```

### 14. Kumaş (`cloth`), aslı 40 piksel
```
a folded piece of torn beige cloth with loose threads. high quality detailed pixel-art style game icon, crisp edges, bold dark outline, rich hue-shifted shading, light from the top-left, dark post-apocalyptic survival game, premium mobile game art, centered single object, no text, no letters, no numbers, no watermark, no frame, no shadow on the background, flat solid #00FF00 green background
```

### 15. Deri (`leather`), aslı 40 piksel
```
a rolled brown leather hide with rough stitched edge. high quality detailed pixel-art style game icon, crisp edges, bold dark outline, rich hue-shifted shading, light from the top-left, dark post-apocalyptic survival game, premium mobile game art, centered single object, no text, no letters, no numbers, no watermark, no frame, no shadow on the background, flat solid #00FF00 green background
```

### 16. Paslı Metal (`scrap`), aslı 40 piksel
```
a small heap of rusty scrap metal: bent plate, bolt and pipe piece. high quality detailed pixel-art style game icon, crisp edges, bold dark outline, rich hue-shifted shading, light from the top-left, dark post-apocalyptic survival game, premium mobile game art, centered single object, no text, no letters, no numbers, no watermark, no frame, no shadow on the background, flat solid #00FF00 green background
```

### 17. Kemik (`bone`), aslı 29 piksel
```
two crossed old bones, cracked and yellowed. high quality detailed pixel-art style game icon, crisp edges, bold dark outline, rich hue-shifted shading, light from the top-left, dark post-apocalyptic survival game, premium mobile game art, centered single object, no text, no letters, no numbers, no watermark, no frame, no shadow on the background, flat solid #00FF00 green background
```

### 18. İp (`rope`), aslı 29 piksel
```
a coiled hemp rope with a frayed end. high quality detailed pixel-art style game icon, crisp edges, bold dark outline, rich hue-shifted shading, light from the top-left, dark post-apocalyptic survival game, premium mobile game art, centered single object, no text, no letters, no numbers, no watermark, no frame, no shadow on the background, flat solid #00FF00 green background
```

### 19. Dişli (`gear`), aslı 28 piksel
```
a heavy steel gear wheel with oil in its teeth, a smaller brass gear behind it. high quality detailed pixel-art style game icon, crisp edges, bold dark outline, rich hue-shifted shading, light from the top-left, dark post-apocalyptic survival game, premium mobile game art, centered single object, no text, no letters, no numbers, no watermark, no frame, no shadow on the background, flat solid #00FF00 green background
```

### 20. Pil (`battery`), aslı 29 piksel
```
a chunky car battery with corroded copper terminals and a red cable stub. high quality detailed pixel-art style game icon, crisp edges, bold dark outline, rich hue-shifted shading, light from the top-left, dark post-apocalyptic survival game, premium mobile game art, centered single object, no text, no letters, no numbers, no watermark, no frame, no shadow on the background, flat solid #00FF00 green background
```

### 21. Elektronik Parça (`electronics`), aslı 40 piksel
```
a broken green circuit fragment with a small chip, resistors and copper wire. high quality detailed pixel-art style game icon, crisp edges, bold dark outline, rich hue-shifted shading, light from the top-left, dark post-apocalyptic survival game, premium mobile game art, centered single object, no text, no letters, no numbers, no watermark, no frame, no shadow on the background, flat solid #FF00FF magenta background
```

### 22. Reçine (`resin`), aslı 35 piksel
```
a translucent amber lump of tree resin with a tiny trapped insect. high quality detailed pixel-art style game icon, crisp edges, bold dark outline, rich hue-shifted shading, light from the top-left, dark post-apocalyptic survival game, premium mobile game art, centered single object, no text, no letters, no numbers, no watermark, no frame, no shadow on the background, flat solid #00FF00 green background
```

### 23. Toksik Öz (`toxic`), aslı 34 piksel
```
a glass jar of glowing poisonous green slime, bubbles, a wired lid. high quality detailed pixel-art style game icon, crisp edges, bold dark outline, rich hue-shifted shading, light from the top-left, dark post-apocalyptic survival game, premium mobile game art, centered single object, no text, no letters, no numbers, no watermark, no frame, no shadow on the background, flat solid #FF00FF magenta background
```

### 24. Karanlık Kristal (`dark_crystal`), aslı 38 piksel
```
a jagged cluster of dark violet crystal shards with an inner glow. high quality detailed pixel-art style game icon, crisp edges, bold dark outline, rich hue-shifted shading, light from the top-left, dark post-apocalyptic survival game, premium mobile game art, centered single object, no text, no letters, no numbers, no watermark, no frame, no shadow on the background, flat solid #00FF00 green background
```

### 25. Titan Parçası (`titan_shard`), aslı 40 piksel
```
a cracked black volcanic rock shard with molten orange veins. high quality detailed pixel-art style game icon, crisp edges, bold dark outline, rich hue-shifted shading, light from the top-left, dark post-apocalyptic survival game, premium mobile game art, centered single object, no text, no letters, no numbers, no watermark, no frame, no shadow on the background, flat solid #00FF00 green background
```

### 26. Buz Kristali (`ice_shard`), aslı 38 piksel
```
a sharp cluster of pale blue ice crystals with frost. high quality detailed pixel-art style game icon, crisp edges, bold dark outline, rich hue-shifted shading, light from the top-left, dark post-apocalyptic survival game, premium mobile game art, centered single object, no text, no letters, no numbers, no watermark, no frame, no shadow on the background, flat solid #00FF00 green background
```

### 27. Kömür (`charcoal`), aslı 36 piksel
```
three pieces of black charcoal with faint red ember edges. high quality detailed pixel-art style game icon, crisp edges, bold dark outline, rich hue-shifted shading, light from the top-left, dark post-apocalyptic survival game, premium mobile game art, centered single object, no text, no letters, no numbers, no watermark, no frame, no shadow on the background, flat solid #00FF00 green background
```

### 28. Yanık Reçine (`scorched_resin`), aslı 36 piksel
```
a burnt dark amber resin lump with glowing cracks and soot. high quality detailed pixel-art style game icon, crisp edges, bold dark outline, rich hue-shifted shading, light from the top-left, dark post-apocalyptic survival game, premium mobile game art, centered single object, no text, no letters, no numbers, no watermark, no frame, no shadow on the background, flat solid #00FF00 green background
```

### 29. Akrep Zehri (`scorpion_venom`), aslı 35 piksel
```
a small glass vial of yellow-green venom next to a curved scorpion stinger. high quality detailed pixel-art style game icon, crisp edges, bold dark outline, rich hue-shifted shading, light from the top-left, dark post-apocalyptic survival game, premium mobile game art, centered single object, no text, no letters, no numbers, no watermark, no frame, no shadow on the background, flat solid #FF00FF magenta background
```

### 30. Kurutulmuş Deri (`dried_hide`), aslı 38 piksel
```
a stretched sun-dried tan hide with lacing holes on the edge. high quality detailed pixel-art style game icon, crisp edges, bold dark outline, rich hue-shifted shading, light from the top-left, dark post-apocalyptic survival game, premium mobile game art, centered single object, no text, no letters, no numbers, no watermark, no frame, no shadow on the background, flat solid #00FF00 green background
```

### 31. Bataklık Yosunu (`swamp_moss`), aslı 37 piksel
```
a wet clump of dark green swamp moss with hanging strands and a tiny mushroom. high quality detailed pixel-art style game icon, crisp edges, bold dark outline, rich hue-shifted shading, light from the top-left, dark post-apocalyptic survival game, premium mobile game art, centered single object, no text, no letters, no numbers, no watermark, no frame, no shadow on the background, flat solid #FF00FF magenta background
```

### 32. Bataklık Demiri (`bog_iron`), aslı 34 piksel
```
a rough reddish-brown iron ore lump with metallic flecks and mud. high quality detailed pixel-art style game icon, crisp edges, bold dark outline, rich hue-shifted shading, light from the top-left, dark post-apocalyptic survival game, premium mobile game art, centered single object, no text, no letters, no numbers, no watermark, no frame, no shadow on the background, flat solid #00FF00 green background
```

### 33. Askerî Devre Kartı (`circuit_board`), aslı 34 piksel
```
a rugged military circuit board in an olive metal frame with a gold chip. high quality detailed pixel-art style game icon, crisp edges, bold dark outline, rich hue-shifted shading, light from the top-left, dark post-apocalyptic survival game, premium mobile game art, centered single object, no text, no letters, no numbers, no watermark, no frame, no shadow on the background, flat solid #FF00FF magenta background
```

### 34. Barut Kesesi (`powder_pouch`), aslı 36 piksel
```
a small leather pouch tied with cord, black gunpowder spilling out. high quality detailed pixel-art style game icon, crisp edges, bold dark outline, rich hue-shifted shading, light from the top-left, dark post-apocalyptic survival game, premium mobile game art, centered single object, no text, no letters, no numbers, no watermark, no frame, no shadow on the background, flat solid #00FF00 green background
```

### 35. Altın Saat (`gold_watch`), aslı 40 piksel
```
an ornate gold pocket watch with a cracked glass and a short chain. high quality detailed pixel-art style game icon, crisp edges, bold dark outline, rich hue-shifted shading, light from the top-left, dark post-apocalyptic survival game, premium mobile game art, centered single object, no text, no letters, no numbers, no watermark, no frame, no shadow on the background, flat solid #00FF00 green background
```

### 36. Paslı Anahtar (`rusty_key`), aslı 39 piksel
```
a large rusty old key with an ornate bow. high quality detailed pixel-art style game icon, crisp edges, bold dark outline, rich hue-shifted shading, light from the top-left, dark post-apocalyptic survival game, premium mobile game art, centered single object, no text, no letters, no numbers, no watermark, no frame, no shadow on the background, flat solid #00FF00 green background
```

### 37. Ahşap Sandık (`chest_wood`), aslı 41 piksel
```
a sturdy wooden storage chest with rope handles, closed, three-quarter view. high quality detailed pixel-art style game icon, crisp edges, bold dark outline, rich hue-shifted shading, light from the top-left, dark post-apocalyptic survival game, premium mobile game art, centered single object, no text, no letters, no numbers, no watermark, no frame, no shadow on the background, flat solid #00FF00 green background
```

### 38. Demir Sandık (`chest_iron`), aslı 41 piksel
```
a riveted iron storage chest with a heavy lock, three-quarter view. high quality detailed pixel-art style game icon, crisp edges, bold dark outline, rich hue-shifted shading, light from the top-left, dark post-apocalyptic survival game, premium mobile game art, centered single object, no text, no letters, no numbers, no watermark, no frame, no shadow on the background, flat solid #00FF00 green background
```

### 39. Askerî Sandık (`chest_military`), aslı 41 piksel
```
an olive drab military crate with steel corners and latches, no letters, three-quarter view. high quality detailed pixel-art style game icon, crisp edges, bold dark outline, rich hue-shifted shading, light from the top-left, dark post-apocalyptic survival game, premium mobile game art, centered single object, no text, no letters, no numbers, no watermark, no frame, no shadow on the background, flat solid #00FF00 green background
```

### 40. Basit Çanta (`bag_basic`), aslı 41 piksel
```
a small patched canvas backpack with one leather strap. high quality detailed pixel-art style game icon, crisp edges, bold dark outline, rich hue-shifted shading, light from the top-left, dark post-apocalyptic survival game, premium mobile game art, centered single object, no text, no letters, no numbers, no watermark, no frame, no shadow on the background, flat solid #00FF00 green background
```

### 41. Polis Çantası (`bag_police`), aslı 41 piksel
```
a dark navy tactical backpack with side pouches, no letters. high quality detailed pixel-art style game icon, crisp edges, bold dark outline, rich hue-shifted shading, light from the top-left, dark post-apocalyptic survival game, premium mobile game art, centered single object, no text, no letters, no numbers, no watermark, no frame, no shadow on the background, flat solid #00FF00 green background
```

### 42. Askerî Çanta (`bag_military`), aslı 41 piksel
```
a large olive camouflage rucksack with a rolled mat on top. high quality detailed pixel-art style game icon, crisp edges, bold dark outline, rich hue-shifted shading, light from the top-left, dark post-apocalyptic survival game, premium mobile game art, centered single object, no text, no letters, no numbers, no watermark, no frame, no shadow on the background, flat solid #00FF00 green background
```

## 3. Menü düğmeleri

`btn_skills` ve `btn_chars` çevrimdışı sürümde de görünür. `btn_shop` ve `btn_crate` çevrimiçi sürümle geri gelir, acele değil.

### 1. `btn_skills`
```
A pixel-art skill tree icon: a small glowing golden tree whose branches end in four colored orbs (red, blue, green, yellow), a faint rune circle at its roots. high quality detailed pixel-art style game icon, crisp edges, bold dark outline, rich hue-shifted shading, light from the top-left, dark post-apocalyptic survival game, premium mobile game art, centered single object, no text, no letters, no numbers, no watermark, no frame, no shadow on the background, flat solid #00FF00 green background
```

### 2. `btn_chars`
```
A pixel-art character select icon: three hero silhouettes in a row (the middle one in front, taller), a purple glowing aura behind them, one wearing a hood, one with a bandana. high quality detailed pixel-art style game icon, crisp edges, bold dark outline, rich hue-shifted shading, light from the top-left, dark post-apocalyptic survival game, premium mobile game art, centered single object, no text, no letters, no numbers, no watermark, no frame, no shadow on the background, flat solid #00FF00 green background
```

### 3. `btn_shop`
```
A pixel-art market stall icon: wooden counter with a striped red and cream awning, a small coin pouch and a glowing gem on the counter. high quality detailed pixel-art style game icon, crisp edges, bold dark outline, rich hue-shifted shading, light from the top-left, dark post-apocalyptic survival game, premium mobile game art, centered single object, no text, no letters, no numbers, no watermark, no frame, no shadow on the background, flat solid #00FF00 green background
```

### 4. `btn_crate`
```
A pixel-art diamond chest icon: a dark blue steel chest with silver trim, lid slightly open, brilliant cyan diamonds spilling and glowing from inside. high quality detailed pixel-art style game icon, crisp edges, bold dark outline, rich hue-shifted shading, light from the top-left, dark post-apocalyptic survival game, premium mobile game art, centered single object, no text, no letters, no numbers, no watermark, no frame, no shadow on the background, flat solid #00FF00 green background
```

## 4. Dünya nesneleri

`grass0` ve `reeds0` bulanık kaldı. Öbür dördünün yerinde artık oyunun kendi çiziminden uyarlanmış nesne var; yenisi gelirse daha iyi durur.

### `grass0` (Ot öbeği)
```
a small tuft of wild grass with a few bent dry blades, high quality detailed pixel-art style game sprite, isometric three-quarter view, crisp edges, dark outline, rich hue-shifted shading, light from the top-left, post-apocalyptic survival game, centered single object, no text, no watermark, no shadow on the background, flat solid #FF00FF magenta background
```

### `reeds0` (Saz öbeği)
```
a small cluster of swamp cattail reeds with brown heads and thin leaves, high quality detailed pixel-art style game sprite, isometric three-quarter view, crisp edges, dark outline, rich hue-shifted shading, light from the top-left, post-apocalyptic survival game, centered single object, no text, no watermark, no shadow on the background, flat solid #FF00FF magenta background
```

### `stall` (Pazar tezgâhı): başlangıç kampının tam girişinde, oyuncunun gördüğü ilk nesnelerden
```
a survivor market stall: rough wooden counter with crates of canned food, bottles and vegetables, torn faded blue striped canvas awning on crooked poles, a small lantern hanging from one pole. high quality detailed pixel-art style game sprite, isometric three-quarter view, crisp edges, bold dark outline, rich hue-shifted shading, light from the top-left, worn post-apocalyptic survival game, premium mobile game art, centered single object, no text, no letters, no people, no watermark, no shadow on the background, flat solid #00FF00 green background
```

### `lamp` (Sokak lambası): şehir yolları
```
a tall rusty street lamp post, bent slightly, cracked glass lamp head, peeling grey paint, a little moss at the concrete base. high quality detailed pixel-art style game sprite, isometric three-quarter view, crisp edges, bold dark outline, rich hue-shifted shading, light from the top-left, worn post-apocalyptic survival game, premium mobile game art, centered single object, no text, no letters, no people, no watermark, no shadow on the background, flat solid #00FF00 green background
```

### `barrel` (Trafik varili): şehir yolları
```
a dented orange plastic traffic barrel with two dirty white reflective bands, scratches and mud, a crack on one side. high quality detailed pixel-art style game sprite, isometric three-quarter view, crisp edges, bold dark outline, rich hue-shifted shading, light from the top-left, worn post-apocalyptic survival game, premium mobile game art, centered single object, no text, no letters, no people, no watermark, no shadow on the background, flat solid #00FF00 green background
```

### `wall_z` (Duvarın dikey parçası): `wall_x` ile aynı duvarın yandan görünüşü
```
a ruined brick wall segment seen from its narrow end running away from the viewer, mossy broken bricks and a rusty corrugated metal patch, matching a mossy red brick ruin wall. high quality detailed pixel-art style game sprite, isometric three-quarter view, crisp edges, bold dark outline, rich hue-shifted shading, light from the top-left, worn post-apocalyptic survival game, premium mobile game art, centered single object, no text, no letters, no people, no watermark, no shadow on the background, flat solid #00FF00 green background
```

## 5. İsteğe bağlı: 22 yetenek ağacı simgesi

Şu an kodla çizilen simgeler var.

### `skill_meleeflat`
```
A pixel-art skill icon: a steel sword with a glowing upward arrow above it, blue and steel accents. high quality detailed pixel-art style game icon, crisp edges, bold dark outline, rich hue-shifted shading, light from the top-left, dark post-apocalyptic survival game, premium mobile game art, centered single object, no text, no letters, no numbers, no watermark, no frame, no shadow on the background, flat solid #00FF00 green background
```

### `skill_fistpct`
```
A pixel-art skill icon: a clenched fist with a shock ring around it, red and orange accents. high quality detailed pixel-art style game icon, crisp edges, bold dark outline, rich hue-shifted shading, light from the top-left, dark post-apocalyptic survival game, premium mobile game art, centered single object, no text, no letters, no numbers, no watermark, no frame, no shadow on the background, flat solid #00FF00 green background
```

### `skill_dmgpct`
```
A pixel-art skill icon: a burning red impact star, red and orange accents. high quality detailed pixel-art style game icon, crisp edges, bold dark outline, rich hue-shifted shading, light from the top-left, dark post-apocalyptic survival game, premium mobile game art, centered single object, no text, no letters, no numbers, no watermark, no frame, no shadow on the background, flat solid #00FF00 green background
```

### `skill_crit`
```
A pixel-art skill icon: a skull with a target reticle, glowing center, red and orange accents. high quality detailed pixel-art style game icon, crisp edges, bold dark outline, rich hue-shifted shading, light from the top-left, dark post-apocalyptic survival game, premium mobile game art, centered single object, no text, no letters, no numbers, no watermark, no frame, no shadow on the background, flat solid #00FF00 green background
```

### `skill_stun`
```
A pixel-art skill icon: a dazed head with stars circling above it, red and orange accents. high quality detailed pixel-art style game icon, crisp edges, bold dark outline, rich hue-shifted shading, light from the top-left, dark post-apocalyptic survival game, premium mobile game art, centered single object, no text, no letters, no numbers, no watermark, no frame, no shadow on the background, flat solid #00FF00 green background
```

### `skill_lifesteal`
```
A pixel-art skill icon: a dripping blood drop with red light flowing into it, green and pink accents. high quality detailed pixel-art style game icon, crisp edges, bold dark outline, rich hue-shifted shading, light from the top-left, dark post-apocalyptic survival game, premium mobile game art, centered single object, no text, no letters, no numbers, no watermark, no frame, no shadow on the background, flat solid #00FF00 green background
```

### `skill_bladepct`
```
A pixel-art skill icon: two crossed knives, blue and steel accents. high quality detailed pixel-art style game icon, crisp edges, bold dark outline, rich hue-shifted shading, light from the top-left, dark post-apocalyptic survival game, premium mobile game art, centered single object, no text, no letters, no numbers, no watermark, no frame, no shadow on the background, flat solid #00FF00 green background
```

### `skill_reach`
```
A pixel-art skill icon: a long spear tip with range arrows, blue and steel accents. high quality detailed pixel-art style game icon, crisp edges, bold dark outline, rich hue-shifted shading, light from the top-left, dark post-apocalyptic survival game, premium mobile game art, centered single object, no text, no letters, no numbers, no watermark, no frame, no shadow on the background, flat solid #00FF00 green background
```

### `skill_atkspeed`
```
A pixel-art skill icon: a sword with speed lines behind it, blue and steel accents. high quality detailed pixel-art style game icon, crisp edges, bold dark outline, rich hue-shifted shading, light from the top-left, dark post-apocalyptic survival game, premium mobile game art, centered single object, no text, no letters, no numbers, no watermark, no frame, no shadow on the background, flat solid #00FF00 green background
```

### `skill_critdmg`
```
A pixel-art skill icon: an exploding red star with a crack inside, red and orange accents. high quality detailed pixel-art style game icon, crisp edges, bold dark outline, rich hue-shifted shading, light from the top-left, dark post-apocalyptic survival game, premium mobile game art, centered single object, no text, no letters, no numbers, no watermark, no frame, no shadow on the background, flat solid #00FF00 green background
```

### `skill_hpflat`
```
A pixel-art skill icon: a large heart with a plus sign on it, green and pink accents. high quality detailed pixel-art style game icon, crisp edges, bold dark outline, rich hue-shifted shading, light from the top-left, dark post-apocalyptic survival game, premium mobile game art, centered single object, no text, no letters, no numbers, no watermark, no frame, no shadow on the background, flat solid #00FF00 green background
```

### `skill_dmgtaken`
```
A pixel-art skill icon: a shield with a downward arrow on it, green and pink accents. high quality detailed pixel-art style game icon, crisp edges, bold dark outline, rich hue-shifted shading, light from the top-left, dark post-apocalyptic survival game, premium mobile game art, centered single object, no text, no letters, no numbers, no watermark, no frame, no shadow on the background, flat solid #00FF00 green background
```

### `skill_reflect`
```
A pixel-art skill icon: a mirrored shield bouncing a beam of light back, green and pink accents. high quality detailed pixel-art style game icon, crisp edges, bold dark outline, rich hue-shifted shading, light from the top-left, dark post-apocalyptic survival game, premium mobile game art, centered single object, no text, no letters, no numbers, no watermark, no frame, no shadow on the background, flat solid #00FF00 green background
```

### `skill_blastres`
```
A pixel-art skill icon: a shield standing against an explosion with smoke, green and pink accents. high quality detailed pixel-art style game icon, crisp edges, bold dark outline, rich hue-shifted shading, light from the top-left, dark post-apocalyptic survival game, premium mobile game art, centered single object, no text, no letters, no numbers, no watermark, no frame, no shadow on the background, flat solid #00FF00 green background
```

### `skill_regen`
```
A pixel-art skill icon: a heart with circular arrows turning around it, green and pink accents. high quality detailed pixel-art style game icon, crisp edges, bold dark outline, rich hue-shifted shading, light from the top-left, dark post-apocalyptic survival game, premium mobile game art, centered single object, no text, no letters, no numbers, no watermark, no frame, no shadow on the background, flat solid #00FF00 green background
```

### `skill_lastbreath`
```
A pixel-art skill icon: a cracked heart with golden light coming out of it, green and pink accents. high quality detailed pixel-art style game icon, crisp edges, bold dark outline, rich hue-shifted shading, light from the top-left, dark post-apocalyptic survival game, premium mobile game art, centered single object, no text, no letters, no numbers, no watermark, no frame, no shadow on the background, flat solid #00FF00 green background
```

### `skill_dodge`
```
A pixel-art skill icon: two overlapping half-transparent silhouettes sidestepping, yellow and cyan accents. high quality detailed pixel-art style game icon, crisp edges, bold dark outline, rich hue-shifted shading, light from the top-left, dark post-apocalyptic survival game, premium mobile game art, centered single object, no text, no letters, no numbers, no watermark, no frame, no shadow on the background, flat solid #00FF00 green background
```

### `skill_speed`
```
A pixel-art skill icon: a winged boot, yellow and cyan accents. high quality detailed pixel-art style game icon, crisp edges, bold dark outline, rich hue-shifted shading, light from the top-left, dark post-apocalyptic survival game, premium mobile game art, centered single object, no text, no letters, no numbers, no watermark, no frame, no shadow on the background, flat solid #00FF00 green background
```

### `skill_rollcd`
```
A pixel-art skill icon: a circular arrow with a small clock, yellow and cyan accents. high quality detailed pixel-art style game icon, crisp edges, bold dark outline, rich hue-shifted shading, light from the top-left, dark post-apocalyptic survival game, premium mobile game art, centered single object, no text, no letters, no numbers, no watermark, no frame, no shadow on the background, flat solid #00FF00 green background
```

### `skill_stamina`
```
A pixel-art skill icon: a lightning bolt energy gauge, yellow and cyan accents. high quality detailed pixel-art style game icon, crisp edges, bold dark outline, rich hue-shifted shading, light from the top-left, dark post-apocalyptic survival game, premium mobile game art, centered single object, no text, no letters, no numbers, no watermark, no frame, no shadow on the background, flat solid #00FF00 green background
```

### `skill_iframe`
```
A pixel-art skill icon: a glowing white ghost-like silhouette, yellow and cyan accents. high quality detailed pixel-art style game icon, crisp edges, bold dark outline, rich hue-shifted shading, light from the top-left, dark post-apocalyptic survival game, premium mobile game art, centered single object, no text, no letters, no numbers, no watermark, no frame, no shadow on the background, flat solid #00FF00 green background
```

### `skill_core`
```
A pixel-art tree root icon: a glowing white-gold crystal core with four colored rays (red, blue, green, yellow) radiating outward. high quality detailed pixel-art style game icon, crisp edges, bold dark outline, rich hue-shifted shading, light from the top-left, dark post-apocalyptic survival game, premium mobile game art, centered single object, no text, no letters, no numbers, no watermark, no frame, no shadow on the background, flat solid #00FF00 green background
```

## 6. İsteğe bağlı: 12 sezon çerçevesi

Çerçeveler şu an sezon renkleriyle kodla çiziliyor. Görsel gelirse o kullanılır, hareketli efekt üstünde kalır.
**Ortası yeşil kalmalı** (oraya oyuncu fotoğrafı gelir). Sıra acele değil: her biri kendi ayından önce yeter.

### Ocak: Buz Kıran (`frame_season2`)
```
cracked blue glacier ice blocks with frozen chains and icicles hanging from the top edge, pale cyan glow. square game avatar frame border, high quality detailed pixel-art style, thick ornate border only, the whole center is empty flat solid #00FF00 green, the outside is flat solid #00FF00 green, symmetrical, border thickness about 12 percent, bold dark outline, light from the top-left, no text, no letters, no numbers, no watermark
```

### Şubat: Kurt Kışı (`frame_season3`)
```
grey wolf fur trim and claw-scratched dark iron, a small wolf skull at the top center, snow on the upper edge. square game avatar frame border, high quality detailed pixel-art style, thick ornate border only, the whole center is empty flat solid #00FF00 green, the outside is flat solid #00FF00 green, symmetrical, border thickness about 12 percent, bold dark outline, light from the top-left, no text, no letters, no numbers, no watermark
```

### Mart: Zehir Baharı (`frame_season4`)
```
toxic green vines with small thorny flowers wrapped around rusty pipes, dripping acid drops at the bottom. square game avatar frame border, high quality detailed pixel-art style, thick ornate border only, the whole center is empty flat solid #00FF00 green, the outside is flat solid #00FF00 green, symmetrical, border thickness about 12 percent, bold dark outline, light from the top-left, no text, no letters, no numbers, no watermark
```

### Nisan: Küllerin Uyanışı (`frame_season5`)
```
charred black wood with glowing orange ember cracks, a phoenix feather crest at the top center. square game avatar frame border, high quality detailed pixel-art style, thick ornate border only, the whole center is empty flat solid #00FF00 green, the outside is flat solid #00FF00 green, symmetrical, border thickness about 12 percent, bold dark outline, light from the top-left, no text, no letters, no numbers, no watermark
```

### Mayıs: Demir Yağmuru (`frame_season6`)
```
riveted gunmetal plates with bullet dents and brass cartridges along the sides, a small bomb fin crest at the top. square game avatar frame border, high quality detailed pixel-art style, thick ornate border only, the whole center is empty flat solid #00FF00 green, the outside is flat solid #00FF00 green, symmetrical, border thickness about 12 percent, bold dark outline, light from the top-left, no text, no letters, no numbers, no watermark
```

### Haziran: Çöl Fırtınası (`frame_season7`)
```
sun-bleached sandstone with golden scarab at the top center and wind-blown sand along the edges. square game avatar frame border, high quality detailed pixel-art style, thick ornate border only, the whole center is empty flat solid #00FF00 green, the outside is flat solid #00FF00 green, symmetrical, border thickness about 12 percent, bold dark outline, light from the top-left, no text, no letters, no numbers, no watermark
```

### Temmuz: Kızgın Asfalt (`frame_season8`)
```
black asphalt and red hot chrome exhaust pipes, a flaming wheel crest at the top center. square game avatar frame border, high quality detailed pixel-art style, thick ornate border only, the whole center is empty flat solid #00FF00 green, the outside is flat solid #00FF00 green, symmetrical, border thickness about 12 percent, bold dark outline, light from the top-left, no text, no letters, no numbers, no watermark
```

### Ağustos: Titanların Gazabı (`frame_season9`)
```
massive cracked stone and bronze bands with titan claw marks, a horned titan skull at the top center. square game avatar frame border, high quality detailed pixel-art style, thick ornate border only, the whole center is empty flat solid #00FF00 green, the outside is flat solid #00FF00 green, symmetrical, border thickness about 12 percent, bold dark outline, light from the top-left, no text, no letters, no numbers, no watermark
```

### Eylül: Hurda Krallığı (`frame_season10`)
```
welded scrap metal, gears and copper wires, a crown made of rusty nails and bolts at the top center. square game avatar frame border, high quality detailed pixel-art style, thick ornate border only, the whole center is empty flat solid #00FF00 green, the outside is flat solid #00FF00 green, symmetrical, border thickness about 12 percent, bold dark outline, light from the top-left, no text, no letters, no numbers, no watermark
```

### Ekim: Karanlık Hasat (`frame_season11`)
```
dark purple wood with orange glowing pumpkins and a crossed scythe crest at the top center. square game avatar frame border, high quality detailed pixel-art style, thick ornate border only, the whole center is empty flat solid #00FF00 green, the outside is flat solid #00FF00 green, symmetrical, border thickness about 12 percent, bold dark outline, light from the top-left, no text, no letters, no numbers, no watermark
```

### Kasım: Kara Bataklık (`frame_season12`)
```
mossy black bog wood with twisted roots, small teal fireflies and hanging swamp grass. square game avatar frame border, high quality detailed pixel-art style, thick ornate border only, the whole center is empty flat solid #00FF00 green, the outside is flat solid #00FF00 green, symmetrical, border thickness about 12 percent, bold dark outline, light from the top-left, no text, no letters, no numbers, no watermark
```

### Aralık: Son Gece (`frame_season13`)
```
midnight blue steel with golden stars, a clock face crest at the top center showing no numbers. square game avatar frame border, high quality detailed pixel-art style, thick ornate border only, the whole center is empty flat solid #00FF00 green, the outside is flat solid #00FF00 green, symmetrical, border thickness about 12 percent, bold dark outline, light from the top-left, no text, no letters, no numbers, no watermark
```

## 7. İsteğe bağlı: oyun logosu (`logo_wordmark`)

Şu an yazıyla çiziliyor. Görsel üretenler yazıyı bozabildiği için harfleri kontrol et.
```
game title logo, the words "ZENVEX ONLINE" in heavy cracked metal pixel-art letters, orange ember glow from inside the cracks, claw scratch across the letters, wide horizontal composition, bold dark outline, no other text, flat solid #00FF00 green background
```

## 8. En son: yönetici paneli (oyuncular görmez)

### `admin_nav_home`
```
a small radar dashboard with a gauge needle. high quality detailed pixel-art style game icon, crisp edges, bold dark outline, rich hue-shifted shading, light from the top-left, dark post-apocalyptic survival game, premium mobile game art, centered single object, no text, no letters, no numbers, no watermark, no frame, no shadow on the background, flat solid #00FF00 green background, icon readable at 64x64, simple bold shapes
```

### `admin_nav_players`
```
two survivor head-and-shoulder silhouettes with a magnifying glass. high quality detailed pixel-art style game icon, crisp edges, bold dark outline, rich hue-shifted shading, light from the top-left, dark post-apocalyptic survival game, premium mobile game art, centered single object, no text, no letters, no numbers, no watermark, no frame, no shadow on the background, flat solid #00FF00 green background, icon readable at 64x64, simple bold shapes
```

### `admin_nav_reports`
```
a red warning flag on a pole. high quality detailed pixel-art style game icon, crisp edges, bold dark outline, rich hue-shifted shading, light from the top-left, dark post-apocalyptic survival game, premium mobile game art, centered single object, no text, no letters, no numbers, no watermark, no frame, no shadow on the background, flat solid #00FF00 green background, icon readable at 64x64, simple bold shapes
```

### `admin_nav_support`
```
a speech bubble with a small wrench inside. high quality detailed pixel-art style game icon, crisp edges, bold dark outline, rich hue-shifted shading, light from the top-left, dark post-apocalyptic survival game, premium mobile game art, centered single object, no text, no letters, no numbers, no watermark, no frame, no shadow on the background, flat solid #00FF00 green background, icon readable at 64x64, simple bold shapes
```

### `admin_nav_economy`
```
a stack of gold coins next to a cyan diamond. high quality detailed pixel-art style game icon, crisp edges, bold dark outline, rich hue-shifted shading, light from the top-left, dark post-apocalyptic survival game, premium mobile game art, centered single object, no text, no letters, no numbers, no watermark, no frame, no shadow on the background, flat solid #00FF00 green background, icon readable at 64x64, simple bold shapes
```

### `admin_nav_mail`
```
a sealed envelope with a red wax seal. high quality detailed pixel-art style game icon, crisp edges, bold dark outline, rich hue-shifted shading, light from the top-left, dark post-apocalyptic survival game, premium mobile game art, centered single object, no text, no letters, no numbers, no watermark, no frame, no shadow on the background, flat solid #00FF00 green background, icon readable at 64x64, simple bold shapes
```

### `admin_nav_events`
```
a burning torch with a golden trophy behind it. high quality detailed pixel-art style game icon, crisp edges, bold dark outline, rich hue-shifted shading, light from the top-left, dark post-apocalyptic survival game, premium mobile game art, centered single object, no text, no letters, no numbers, no watermark, no frame, no shadow on the background, flat solid #00FF00 green background, icon readable at 64x64, simple bold shapes
```

### `admin_nav_maint`
```
a crossed wrench and screwdriver over a gear. high quality detailed pixel-art style game icon, crisp edges, bold dark outline, rich hue-shifted shading, light from the top-left, dark post-apocalyptic survival game, premium mobile game art, centered single object, no text, no letters, no numbers, no watermark, no frame, no shadow on the background, flat solid #00FF00 green background, icon readable at 64x64, simple bold shapes
```

### `admin_nav_hero`
```
a survivor helmet with a small star badge. high quality detailed pixel-art style game icon, crisp edges, bold dark outline, rich hue-shifted shading, light from the top-left, dark post-apocalyptic survival game, premium mobile game art, centered single object, no text, no letters, no numbers, no watermark, no frame, no shadow on the background, flat solid #00FF00 green background, icon readable at 64x64, simple bold shapes
```

### `admin_nav_world`
```
a small globe with a skull marker pin. high quality detailed pixel-art style game icon, crisp edges, bold dark outline, rich hue-shifted shading, light from the top-left, dark post-apocalyptic survival game, premium mobile game art, centered single object, no text, no letters, no numbers, no watermark, no frame, no shadow on the background, flat solid #00FF00 green background, icon readable at 64x64, simple bold shapes
```

### `admin_emblem`
```
an administrator emblem badge: a golden heater shield with a stylized crowned eagle head, small gemstone at the top, engraved steel rim, faint gold aura. high quality detailed pixel-art style game icon, crisp edges, bold dark outline, rich hue-shifted shading, light from the top-left, dark post-apocalyptic survival game, premium mobile game art, centered single object, no text, no letters, no numbers, no watermark, no frame, no shadow on the background, flat solid #00FF00 green background, icon readable at 64x64, simple bold shapes
```

### `admin_bg` (2400×1080, yeşil zemin yok)
```
dark moody command center interior of a post-apocalyptic survivor outpost at night, wall of old CRT monitors showing green radar maps, cables and sandbags, a large wall map with pins, warm amber desk lamp light on the right, cold blue monitor glow on the left, lots of empty dark space in the center for interface panels, painterly pixel-art style, no text, no letters, no people, 2400x1080
```
