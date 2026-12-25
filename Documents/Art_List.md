# Çizim listesi

24 Aralık 2026'da yeniden yazıldı: sıra **en zayıftan** başlar. Zorunlu eksik yok; aşağıdakilerin hepsinin yerinde şu an oyunun kendi
çizimlerinden büyütülmüş, uyarlanmış ya da kodla çizilen bir görsel duruyor. Görsel gelince kod değişmeden yerine geçer.

**Bu listeden çıkanlar:** taş ve demir balta, taş ve demir kazma, tekerlek, motor, iki gövde, motosiklet ve araba simgesi. Onların asıl
çizimi oyunda var. Helikopter pisti, sokak lambası, varil, tezgâh ve dikey duvar da oyunun kendi çizimlerinden düzeltildi.

**Nasıl gönderilir:** dosya adını tablodaki gibi ver, hepsini tek tek ya da toplu gönder. Yeşil (yeşil eşyada mor) zemini ben temizler, boyutlandırır, yerine
koyarım. En az 1024×1024. Her istem olduğu gibi kopyalanabilir.

## Önce bunlar: büyük yenilemenin çizimleri (25 Aralık 2026)

3D modeller oyundan çıktı. Kahramanlar, silahlar, kanatlar ve araçlar şu an onlardan çevrilmiş **geçici** 2D piksel kareler. Aşağıdaki sıra, oyunda en çok
görünenden başlar. Hepsinde ortak kural: **aynı kahramanın bütün kareleri aynı boyda, aynı renklerde, ayakları aynı çizgide.** Boy: 1024 piksellik görselde karakter
yaklaşık 850 piksel; ben oyunun ölçüsüne (yaklaşık 105 piksel) indirir, zemini temizler, yerine koyarım. Batı yönlerini ben aynalarım, çizmen gerekmez.

### A. Kahramanlar (en önemli)

Her kahraman için önce **1 numaralı görseli** yap; o beğenilince öbürlerini "same character as the reference image" diyerek ona bakarak ürettir.

**Kael, Gölge Gezgin**

1. Beş yön (`Figure_Kael_Directions`)
```
character sheet of an agile hooded outcast swordsman, deep black hood hiding the face, dark brown leather vest with studded belts, long torn black cape, grey steel bracers and knee guards, bare muscular upper arms, tall leather boots. The same character standing relaxed with empty hands, five views in one row with equal spacing: front, front three-quarter facing right, right side, back three-quarter facing right, back. Same height, feet on the same line. high quality detailed pixel art game sprite, top-down three-quarter view tilted 22 degrees, crisp hard pixel edges, thin dark outline, rich hue-shifted shading, light from the top-left, dark post-apocalyptic survival mood, no text, no watermark, no shadow on the ground, flat solid #00FF00 green background
```
**Lyra, Engerek Silahşor**

1. Beş yön (`Figure_Lyra_Directions`)
```
character sheet of a slim fast female gunslinger, short messy black hair, glowing cyan respirator mask, olive green tactical jumpsuit, ammo pouches on both thighs, fingerless gloves, light combat boots. The same character standing relaxed with empty hands, five views in one row with equal spacing: front, front three-quarter facing right, right side, back three-quarter facing right, back. Same height, feet on the same line. high quality detailed pixel art game sprite, top-down three-quarter view tilted 22 degrees, crisp hard pixel edges, thin dark outline, rich hue-shifted shading, light from the top-left, dark post-apocalyptic survival mood, no text, no watermark, no shadow on the ground, flat solid #00FF00 green background
```
**Vex, Demir Dev**

1. Beş yön (`Figure_Vex_Directions`)
```
character sheet of a huge armored giant, oversized rusted grey steel plates with round pauldrons, small smooth steel helmet, two short exhaust pipes on the back, burnt orange apron and yellow-black hazard stripes, thick legs. The same character standing relaxed with empty hands, five views in one row with equal spacing: front, front three-quarter facing right, right side, back three-quarter facing right, back. Same height, feet on the same line. high quality detailed pixel art game sprite, top-down three-quarter view tilted 22 degrees, crisp hard pixel edges, thin dark outline, rich hue-shifted shading, light from the top-left, dark post-apocalyptic survival mood, no text, no watermark, no shadow on the ground, flat solid #00FF00 green background
```
**Morvath, Veba Simyacısı**

1. Beş yön (`Figure_Morvath_Directions`)
```
character sheet of a thin plague alchemist, bird-like brass beak mask with teal glass lenses, dark hood, long tattered coat covered in small glowing vials, two breathing tanks on the back, bone charms on the belt. The same character standing relaxed with empty hands, five views in one row with equal spacing: front, front three-quarter facing right, right side, back three-quarter facing right, back. Same height, feet on the same line. high quality detailed pixel art game sprite, top-down three-quarter view tilted 22 degrees, crisp hard pixel edges, thin dark outline, rich hue-shifted shading, light from the top-left, dark post-apocalyptic survival mood, no text, no watermark, no shadow on the ground, flat solid #00FF00 green background
```
2. Hareketler: her biri ayrı görsel, 1 numaralı görsel referans verilerek. Her satır için istemdeki `POSE` yerine tablodakini yaz; önce sağ yan yön, sonra ön ve arka.
```
same character as the reference image, identical outfit, colors and proportions. POSE. Frames in one row with equal spacing, right side view, feet on the same line. high quality detailed pixel art game sprite, top-down three-quarter view tilted 22 degrees, crisp hard pixel edges, thin dark outline, rich hue-shifted shading, light from the top-left, dark post-apocalyptic survival mood, no text, no watermark, no shadow on the ground, flat solid #00FF00 green background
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

Silahlar ele kodla oturtulduğu için karelerde **silah çizilmez**; tek bir silah çizimi dört kahramanın da eline gelir.

### B. Ağaçların dört mevsimi

Her ağaç için dört görsel, gövde ve dallar **birebir aynı** kalmalı, yalnız yaprak değişmeli (yoksa mevsim geçerken ağaç zıplar).

`Tree_Oak`
```
a wide old oak tree with a thick gnarled trunk, four versions side by side with exactly the same trunk and branches: 1 spring with small pink-white blossoms and fresh light green leaves, 2 summer with dense deep green leaves, 3 autumn with thin orange, red and yellow leaves, 4 winter bare with snow on the branches. high quality detailed pixel art game sprite, top-down three-quarter view tilted 22 degrees, crisp hard pixel edges, thin dark outline, rich hue-shifted shading, light from the top-left, dark post-apocalyptic survival mood, no text, no watermark, no shadow on the ground, flat solid #00FF00 green background
```
`Tree_Pine`
```
a tall dark pine tree, four versions side by side with exactly the same trunk and branches: 1 spring with small pink-white blossoms and fresh light green leaves, 2 summer with dense deep green leaves, 3 autumn with thin orange, red and yellow leaves, 4 winter bare with snow on the branches. high quality detailed pixel art game sprite, top-down three-quarter view tilted 22 degrees, crisp hard pixel edges, thin dark outline, rich hue-shifted shading, light from the top-left, dark post-apocalyptic survival mood, no text, no watermark, no shadow on the ground, flat solid #00FF00 green background
```
`Tree_Birch`
```
a slender birch tree with a white peeling trunk, four versions side by side with exactly the same trunk and branches: 1 spring with small pink-white blossoms and fresh light green leaves, 2 summer with dense deep green leaves, 3 autumn with thin orange, red and yellow leaves, 4 winter bare with snow on the branches. high quality detailed pixel art game sprite, top-down three-quarter view tilted 22 degrees, crisp hard pixel edges, thin dark outline, rich hue-shifted shading, light from the top-left, dark post-apocalyptic survival mood, no text, no watermark, no shadow on the ground, flat solid #00FF00 green background
```
`Tree_Willow`
```
a weeping willow leaning over water with long hanging branches, four versions side by side with exactly the same trunk and branches: 1 spring with small pink-white blossoms and fresh light green leaves, 2 summer with dense deep green leaves, 3 autumn with thin orange, red and yellow leaves, 4 winter bare with snow on the branches. high quality detailed pixel art game sprite, top-down three-quarter view tilted 22 degrees, crisp hard pixel edges, thin dark outline, rich hue-shifted shading, light from the top-left, dark post-apocalyptic survival mood, no text, no watermark, no shadow on the ground, flat solid #00FF00 green background
```

### C. Ayna Gölü

`Lake_Pier`
```
an old wooden fishing pier with rope-wrapped posts, a hanging lantern and a bucket of fish. high quality detailed pixel art game sprite, top-down three-quarter view tilted 22 degrees, crisp hard pixel edges, thin dark outline, rich hue-shifted shading, light from the top-left, dark post-apocalyptic survival mood, no text, no watermark, no shadow on the ground, flat solid #00FF00 green background
```
`Lake_Boat`
```
a small worn wooden rowing boat with two oars, seen from five directions in one row. high quality detailed pixel art game sprite, top-down three-quarter view tilted 22 degrees, crisp hard pixel edges, thin dark outline, rich hue-shifted shading, light from the top-left, dark post-apocalyptic survival mood, no text, no watermark, no shadow on the ground, flat solid #00FF00 green background
```
`Lake_Cabin`
```
a tiny fisherman cabin on stilts with a smoking chimney, nets and dried fish hanging outside, warm light in the window. high quality detailed pixel art game sprite, top-down three-quarter view tilted 22 degrees, crisp hard pixel edges, thin dark outline, rich hue-shifted shading, light from the top-left, dark post-apocalyptic survival mood, no text, no watermark, no shadow on the ground, flat solid #00FF00 green background
```
`Lake_Plants`
```
a set of eight separate shore plants: reeds, cattails, lily pads with a white flower, wet mossy stones, driftwood. high quality detailed pixel art game sprite, top-down three-quarter view tilted 22 degrees, crisp hard pixel edges, thin dark outline, rich hue-shifted shading, light from the top-left, dark post-apocalyptic survival mood, no text, no watermark, no shadow on the ground, flat solid #00FF00 green background
```
`Figure_Nadya`
```
an elderly cheerful fisherwoman with a yellow raincoat, wool hat, grey braid, holding a fishing rod, standing, front three-quarter view. high quality detailed pixel art game sprite, top-down three-quarter view tilted 22 degrees, crisp hard pixel edges, thin dark outline, rich hue-shifted shading, light from the top-left, dark post-apocalyptic survival mood, no text, no watermark, no shadow on the ground, flat solid #00FF00 green background
```
**Balıklar (48 tür, sekiz görsel):** her görselde altı balık, 2 satır × 3 sütun, sırası istemdeki gibi. Şu an oyunda kodla çizilen geçici balıklar duruyor.

`Fish_Mirror_Lake` (Ayna Gölü)
```
six different fish icons in a 3 by 2 grid, each a separate full side view facing right, in this order: a common silver carp with grey-blue scales; a slim olive rudd with bright red fins; a dark broad-headed night catfish with long whiskers; a golden trout with brown spots; a long icy pale-blue pike with frost on its back; a glowing pale lavender moon carp with a crescent mark. high quality detailed pixel art game icons, crisp edges, dark outline, light from the top-left, no text, flat solid #FF00FF magenta background
```
`Fish_Park_Pond` (Park Göleti)
```
six different fish icons in a 3 by 2 grid, each a separate full side view facing right, in this order: a flat grey concrete-textured goby; a white ornamental koi with orange patches; a grey-blue canal mullet; a tiny neon blue tetra with a hot pink stripe; a sleek dark blue garfish with a harpoon snout; a black subway eel with yellow hazard stripes. high quality detailed pixel art game icons, crisp edges, dark outline, light from the top-left, no text, flat solid #FF00FF magenta background
```
`Fish_Ash_Lake` (Kül Gölü)
```
six different fish icons in a 3 by 2 grid, each a separate full side view facing right, in this order: an ash-grey bass; a coal-black stubby fish; a dark fish with a glowing orange ember belly; a smoky grey stingray; a dark red moray eel with glowing lava cracks; a flaming red-orange phoenix trout with feather-like fins. high quality detailed pixel art game icons, crisp edges, dark outline, light from the top-left, no text, flat solid #FF00FF magenta background
```
`Fish_Oasis` (Vaha)
```
six different fish icons in a 3 by 2 grid, each a separate full side view facing right, in this order: a flat sandy sole; a pale tilapia with golden fins; a shiny copper-scaled fish; a spiny brown scorpionfish; a pink shimmering sea bream; a large radiant golden sun fish with a crown-like dorsal fin. high quality detailed pixel art game icons, crisp edges, dark outline, light from the top-left, no text, flat solid #FF00FF magenta background
```
`Fish_Black_Water` (Kara Su)
```
six different fish icons in a 3 by 2 grid, each a separate full side view facing right, in this order: a small brown mudskipper with big eyes on top; a mossy green carp; a green frog-faced fish; a pale grey blade-shaped ribbon fish; a purple spiny fish with toxic green spikes; a huge dark green swamp dragon fish with red eyes. high quality detailed pixel art game icons, crisp edges, dark outline, light from the top-left, no text, flat solid #FF00FF magenta background
```
`Fish_Ice_Cove` (Buz Koyu)
```
six different fish icons in a 3 by 2 grid, each a separate full side view facing right, in this order: a tiny frosted silver anchovy; a grey-green polar cod with a chin barbel; a white snow flounder; a dark violet anglerfish with a glowing yellow lantern; a powerful deep-blue tuna with snow markings; an armored teal sturgeon glowing with violet aurora light. high quality detailed pixel art game icons, crisp edges, dark outline, light from the top-left, no text, flat solid #FF00FF magenta background
```
`Fish_Crater_Lake` (Krater Gölü)
```
six different fish icons in a 3 by 2 grid, each a separate full side view facing right, in this order: an army-green fish with a helmet-shaped head; a slim brass-colored garfish like a bullet casing; a muddy brown trench catfish; a steel-grey torpedo-shaped bass with red tail; a dark blue catfish crackling with yellow lightning; a camouflaged green pike with a red eye like a laser sight. high quality detailed pixel art game icons, crisp edges, dark outline, light from the top-left, no text, flat solid #FF00FF magenta background
```
`Fish_Camp_Pond` (Kamp Göleti)
```
six different fish icons in a 3 by 2 grid, each a separate full side view facing right, in this order: a tan garden carp; a round orange goldfish; a green perch with pink lily-colored fins; a blue cichlid with a small glowing yellow forehead light; an autumn-leaf orange and green trout; a mysterious teal fish with glowing cyan root patterns and magenta fins. high quality detailed pixel art game icons, crisp edges, dark outline, light from the top-left, no text, flat solid #FF00FF magenta background
```
`Rods` (beş olta)
```
five separate fishing rods in a row, each lying diagonally: a simple tree branch with a string, a reed rod with cloth grip, a modern black fiber rod with a reel, a polished master rod with brass rings, a mystical rod made of glowing teal roots. high quality detailed pixel art game icons, crisp edges, dark outline, light from the top-left, no text, flat solid #FF00FF magenta background
```
`Baits` (sekiz yem)
```
eight separate fishing bait icons in a 4 by 2 grid, in this order: a piece of bread, a yellow corn kernel, a wriggling earthworm, a green grasshopper, a shiny metal spoon lure, a chunk of raw meat, a glowing firefly, a pinch of glowing teal dust. high quality detailed pixel art game icons, crisp edges, dark outline, light from the top-left, no text, flat solid #FF00FF magenta background
```

### D. Patronlar

Yedi patronun da dövüşü oyunda hazır; şimdilik bölgelerinin büyütülmüş yaratıklarının gövdesini kullanıyorlar. Her biri için önce tek duruş; beğenilince yürüme, saldırı ve ölüm kareleri.

`Boss_Whisperer`
```
a tall thin forest creature made of twisted roots and a deer skull, glowing amber eyes, moss and mushrooms on its shoulders, full body, menacing idle pose, front three-quarter view, twice the size of a human. high quality detailed pixel art game sprite, top-down three-quarter view tilted 22 degrees, crisp hard pixel edges, thin dark outline, rich hue-shifted shading, light from the top-left, dark post-apocalyptic survival mood, no text, no watermark, no shadow on the ground, flat solid #00FF00 green background
```
`Boss_Siren`
```
a bloated female city zombie fused with broken loudspeakers and cables, screaming, red emergency light on her chest, full body, menacing idle pose, front three-quarter view, twice the size of a human. high quality detailed pixel art game sprite, top-down three-quarter view tilted 22 degrees, crisp hard pixel edges, thin dark outline, rich hue-shifted shading, light from the top-left, dark post-apocalyptic survival mood, no text, no watermark, no shadow on the ground, flat solid #00FF00 green background
```
`Boss_Ember_Mother`
```
a burnt giant woman of cracked charcoal skin with glowing lava veins, burning hair, ash falling from her, full body, menacing idle pose, front three-quarter view, twice the size of a human. high quality detailed pixel art game sprite, top-down three-quarter view tilted 22 degrees, crisp hard pixel edges, thin dark outline, rich hue-shifted shading, light from the top-left, dark post-apocalyptic survival mood, no text, no watermark, no shadow on the ground, flat solid #00FF00 green background
```
`Boss_Sand_Scorpion`
```
a truck-sized armored scorpion with rusted car parts grown into its shell, sand pouring off, full body, menacing idle pose, front three-quarter view, twice the size of a human. high quality detailed pixel art game sprite, top-down three-quarter view tilted 22 degrees, crisp hard pixel edges, thin dark outline, rich hue-shifted shading, light from the top-left, dark post-apocalyptic survival mood, no text, no watermark, no shadow on the ground, flat solid #00FF00 green background
```
`Boss_Bog_Giant`
```
a hunched mud giant with tree trunks for arms, dripping green toxic water, tiny frogs on its back, full body, menacing idle pose, front three-quarter view, twice the size of a human. high quality detailed pixel art game sprite, top-down three-quarter view tilted 22 degrees, crisp hard pixel edges, thin dark outline, rich hue-shifted shading, light from the top-left, dark post-apocalyptic survival mood, no text, no watermark, no shadow on the ground, flat solid #00FF00 green background
```
`Boss_Iron_Titan`
```
a four-legged military walker machine, riveted olive steel, four glowing reactors on its back, twin cannons, full body, menacing idle pose, front three-quarter view, twice the size of a human. high quality detailed pixel art game sprite, top-down three-quarter view tilted 22 degrees, crisp hard pixel edges, thin dark outline, rich hue-shifted shading, light from the top-left, dark post-apocalyptic survival mood, no text, no watermark, no shadow on the ground, flat solid #00FF00 green background
```
`Boss_Heart`
```
a general in a torn uniform fused with a huge pulsing root heart, icy crystals and roots growing from his body, full body, menacing idle pose, front three-quarter view, twice the size of a human. high quality detailed pixel art game sprite, top-down three-quarter view tilted 22 degrees, crisp hard pixel edges, thin dark outline, rich hue-shifted shading, light from the top-left, dark post-apocalyptic survival mood, no text, no watermark, no shadow on the ground, flat solid #00FF00 green background
```

### E. Kamp binaları

Her bina üç aşamada büyür: iskele, yarım, bitmiş.

```
BUILDING, three construction stages side by side at the same size: wooden scaffold, half built, finished with warm light inside, built from scrap wood, tarps and metal sheets. high quality detailed pixel art game sprite, top-down three-quarter view tilted 22 degrees, crisp hard pixel edges, thin dark outline, rich hue-shifted shading, light from the top-left, dark post-apocalyptic survival mood, no text, no watermark, no shadow on the ground, flat solid #00FF00 green background
```
`BUILDING` yerine sırayla: a camp kitchen with a big pot, a river dock, a workshop with a forge, a field clinic tent with a white cross, a dog kennel, a radio tower, a small glass greenhouse, a tree house.

### F. Videolar

Beşi de 16:9, 1920×1080, 24 ya da 30 kare. İçinde yazı ve konuşma olmasın. Araç tek seferde 5-10 saniye üretiyorsa sahneleri ayrı ayrı üret; birleştirmeyi, küçültmeyi ve
altyazıyı ben yaparım. Her istemin sonuna bunu ekle:

```
cinematic painted animation in the style of premium dark survival game trailers, consistent characters, volumetric light, film grain, slow deliberate camera, no text, no subtitles, no logos, no watermark
```
**Video 1: Açılış (45 sn)**

1. sahne
```
Aerial shot over a dying grey forest at dusk, thin glowing amber roots spread under the soil like veins and the trees turn green one by one.
```
2. sahne
```
Inside a clean underground laboratory, a grey-bearded scientist in a white coat watches a glowing root heart beating inside a glass tank, hopeful smile.
```
3. sahne
```
A general in a dark uniform steps into the lab, red alarm lights turn on, the root heart turns from amber to blood red, the glass cracks.
```
4. sahne
```
A city street at night, people look up, glowing red roots break through the asphalt, power goes out block by block.
```
5. sahne
```
Morning mist in a quiet ruined forest, an old man with a lantern stops in front of a huge untouched tree, a human hand moves between its roots.
```
**Video 2: Yangının gerçeği (30 sn)**

1. sahne
```
Flashback, desaturated colors: military trucks line up at the edge of a green forest at night, soldiers with flamethrowers wait in silence.
```
2. sahne
```
A female officer with short dark hair and a red armband lowers her weapon and shakes her head, her commander turns away from her.
```
3. sahne
```
The forest burns, birds fly out of the smoke, the old man with the lantern runs carrying a small girl.
```
4. sahne
```
The girl, now a grown doctor, looks at a burnt toy in her hand, ash falls like snow.
```
**Video 3: Son, İyileştir (40 sn)**

1. sahne
```
Inside a frozen icebreaker ship, a hand touches the red root heart, amber light spreads from the fingers.
```
2. sahne
```
The ice on the harbor melts, roots grow over rusted cranes and bloom with white flowers.
```
3. sahne
```
Zombies in the ruined city stop walking, close their eyes and slowly turn into small trees.
```
4. sahne
```
The survivors' camp at sunrise in spring, children and dogs run between tents and glowing trees.
```
**Video 4: Son, Sustur (40 sn)**

1. sahne
```
Inside a frozen icebreaker ship, the red root heart slows down, turns grey and stops.
```
2. sahne
```
Across the world glowing roots go dark one after another, zombies fall like puppets with cut strings, silence.
```
3. sahne
```
Snow falls on the quiet city, people open doors and step out for the first time.
```
4. sahne
```
The survivors' camp in winter night, one campfire, the old man looks at the huge tree, its first leaf falls.
```
**Video 5: Tanıtım (30 sn)**

1. sahne
```
Four heroes stand back to back in a ruined street at night: a hooded swordsman, a masked gunslinger woman, an armored giant, a plague doctor, a horde surrounds them.
```
2. sahne
```
A calm moonlit lake, a man pulls a glowing fish out of the water, leaves fall around him.
```
3. sahne
```
A giant titan rises behind a burning city, the four heroes run towards it.
```
4. sahne
```
The camp grows through four seasons in one continuous time-lapse shot.
```

---

## 1. En zayıf: küçük çizilmiş 42 eşya simgesi

Bunların aslı 23-41 piksel. Kodla büyütülüp keskinleştirildi, yine de 128-192 piksellik silah ve zırh simgelerinin yanında ayrıntısız kalıyor.
Sıra, oyuncunun en çok gördüğünden başlar: iksir ve ilaçlar, para, sık toplanan malzemeler.

### 1. Can İksiri (`Potion_Heal`), aslı 28 piksel
```
a small round glass flask of glowing crimson healing liquid with rising bubbles, cork stopper tied with twine. high quality detailed pixel-art style game icon, crisp edges, bold dark outline, rich hue-shifted shading, light from the top-left, dark post-apocalyptic survival game, premium mobile game art, centered single object, no text, no letters, no numbers, no watermark, no frame, no shadow on the background, flat solid #00FF00 green background
```

### 2. Hız İksiri (`Potion_Speed`), aslı 28 piksel
```
a slim faceted glass vial of swirling bright cyan liquid, silver cap, a tiny wind swirl inside. high quality detailed pixel-art style game icon, crisp edges, bold dark outline, rich hue-shifted shading, light from the top-left, dark post-apocalyptic survival game, premium mobile game art, centered single object, no text, no letters, no numbers, no watermark, no frame, no shadow on the background, flat solid #00FF00 green background
```

### 3. Güç İksiri (`Potion_Power`), aslı 28 piksel
```
a squat heavy glass bottle of burning orange liquid with a flame-like core, iron bands around the glass. high quality detailed pixel-art style game icon, crisp edges, bold dark outline, rich hue-shifted shading, light from the top-left, dark post-apocalyptic survival game, premium mobile game art, centered single object, no text, no letters, no numbers, no watermark, no frame, no shadow on the background, flat solid #00FF00 green background
```

### 4. İlk Yardım Kiti (`Medkit`), aslı 27 piksel
```
a dented red metal first aid case with a white cross plate, two steel latches and a worn leather handle, three-quarter view. high quality detailed pixel-art style game icon, crisp edges, bold dark outline, rich hue-shifted shading, light from the top-left, dark post-apocalyptic survival game, premium mobile game art, centered single object, no text, no letters, no numbers, no watermark, no frame, no shadow on the background, flat solid #00FF00 green background
```

### 5. Bandaj (`Bandage`), aslı 28 piksel
```
a thick roll of off-white gauze bandage, loose end hanging, a small safety pin. high quality detailed pixel-art style game icon, crisp edges, bold dark outline, rich hue-shifted shading, light from the top-left, dark post-apocalyptic survival game, premium mobile game art, centered single object, no text, no letters, no numbers, no watermark, no frame, no shadow on the background, flat solid #00FF00 green background
```

### 6. Konserve (`Food`), aslı 28 piksel
```
an opened tin can of beans with a bent lid, torn paper label without letters, a spoon inside. high quality detailed pixel-art style game icon, crisp edges, bold dark outline, rich hue-shifted shading, light from the top-left, dark post-apocalyptic survival game, premium mobile game art, centered single object, no text, no letters, no numbers, no watermark, no frame, no shadow on the background, flat solid #00FF00 green background
```

### 7. Enerji İçeceği (`Energy`), aslı 28 piksel
```
a crushed-edge slim aluminium energy drink can, blue and yellow lightning stripe without letters, condensation drops. high quality detailed pixel-art style game icon, crisp edges, bold dark outline, rich hue-shifted shading, light from the top-left, dark post-apocalyptic survival game, premium mobile game art, centered single object, no text, no letters, no numbers, no watermark, no frame, no shadow on the background, flat solid #00FF00 green background
```

### 8. Panzehir (`Antidote`), aslı 28 piksel
```
a glass injection ampoule of bright green serum in a small leather holder with a syringe. high quality detailed pixel-art style game icon, crisp edges, bold dark outline, rich hue-shifted shading, light from the top-left, dark post-apocalyptic survival game, premium mobile game art, centered single object, no text, no letters, no numbers, no watermark, no frame, no shadow on the background, flat solid #FF00FF magenta background
```

### 9. Benzin (`Fuel`), aslı 40 piksel
```
a battered red metal jerry can with a black spout and a fuel stain down one side. high quality detailed pixel-art style game icon, crisp edges, bold dark outline, rich hue-shifted shading, light from the top-left, dark post-apocalyptic survival game, premium mobile game art, centered single object, no text, no letters, no numbers, no watermark, no frame, no shadow on the background, flat solid #00FF00 green background
```

### 10. Altın (`Coin`), aslı 25 piksel
```
a thick worn gold coin with a skull relief, bright rim highlight. high quality detailed pixel-art style game icon, crisp edges, bold dark outline, rich hue-shifted shading, light from the top-left, dark post-apocalyptic survival game, premium mobile game art, centered single object, no text, no letters, no numbers, no watermark, no frame, no shadow on the background, flat solid #00FF00 green background
```

### 11. Elmas (`Gem`), aslı 23 piksel
```
a brilliant cut cyan diamond with sharp facets and a white sparkle. high quality detailed pixel-art style game icon, crisp edges, bold dark outline, rich hue-shifted shading, light from the top-left, dark post-apocalyptic survival game, premium mobile game art, centered single object, no text, no letters, no numbers, no watermark, no frame, no shadow on the background, flat solid #00FF00 green background
```

### 12. Odun (`Wood`), aslı 40 piksel
```
three chopped logs tied with rope, pale cut ends showing rings. high quality detailed pixel-art style game icon, crisp edges, bold dark outline, rich hue-shifted shading, light from the top-left, dark post-apocalyptic survival game, premium mobile game art, centered single object, no text, no letters, no numbers, no watermark, no frame, no shadow on the background, flat solid #00FF00 green background
```

### 13. Taş (`Stone`), aslı 35 piksel
```
a pile of three rough grey rocks with sharp chipped faces. high quality detailed pixel-art style game icon, crisp edges, bold dark outline, rich hue-shifted shading, light from the top-left, dark post-apocalyptic survival game, premium mobile game art, centered single object, no text, no letters, no numbers, no watermark, no frame, no shadow on the background, flat solid #00FF00 green background
```

### 14. Kumaş (`Cloth`), aslı 40 piksel
```
a folded piece of torn beige cloth with loose threads. high quality detailed pixel-art style game icon, crisp edges, bold dark outline, rich hue-shifted shading, light from the top-left, dark post-apocalyptic survival game, premium mobile game art, centered single object, no text, no letters, no numbers, no watermark, no frame, no shadow on the background, flat solid #00FF00 green background
```

### 15. Deri (`Leather`), aslı 40 piksel
```
a rolled brown leather hide with rough stitched edge. high quality detailed pixel-art style game icon, crisp edges, bold dark outline, rich hue-shifted shading, light from the top-left, dark post-apocalyptic survival game, premium mobile game art, centered single object, no text, no letters, no numbers, no watermark, no frame, no shadow on the background, flat solid #00FF00 green background
```

### 16. Paslı Metal (`Scrap`), aslı 40 piksel
```
a small heap of rusty scrap metal: bent plate, bolt and pipe piece. high quality detailed pixel-art style game icon, crisp edges, bold dark outline, rich hue-shifted shading, light from the top-left, dark post-apocalyptic survival game, premium mobile game art, centered single object, no text, no letters, no numbers, no watermark, no frame, no shadow on the background, flat solid #00FF00 green background
```

### 17. Kemik (`Bone`), aslı 29 piksel
```
two crossed old bones, cracked and yellowed. high quality detailed pixel-art style game icon, crisp edges, bold dark outline, rich hue-shifted shading, light from the top-left, dark post-apocalyptic survival game, premium mobile game art, centered single object, no text, no letters, no numbers, no watermark, no frame, no shadow on the background, flat solid #00FF00 green background
```

### 18. İp (`Rope`), aslı 29 piksel
```
a coiled hemp rope with a frayed end. high quality detailed pixel-art style game icon, crisp edges, bold dark outline, rich hue-shifted shading, light from the top-left, dark post-apocalyptic survival game, premium mobile game art, centered single object, no text, no letters, no numbers, no watermark, no frame, no shadow on the background, flat solid #00FF00 green background
```

### 19. Dişli (`Gear`), aslı 28 piksel
```
a heavy steel gear wheel with oil in its teeth, a smaller brass gear behind it. high quality detailed pixel-art style game icon, crisp edges, bold dark outline, rich hue-shifted shading, light from the top-left, dark post-apocalyptic survival game, premium mobile game art, centered single object, no text, no letters, no numbers, no watermark, no frame, no shadow on the background, flat solid #00FF00 green background
```

### 20. Pil (`Battery`), aslı 29 piksel
```
a chunky car battery with corroded copper terminals and a red cable stub. high quality detailed pixel-art style game icon, crisp edges, bold dark outline, rich hue-shifted shading, light from the top-left, dark post-apocalyptic survival game, premium mobile game art, centered single object, no text, no letters, no numbers, no watermark, no frame, no shadow on the background, flat solid #00FF00 green background
```

### 21. Elektronik Parça (`Electronics`), aslı 40 piksel
```
a broken green circuit fragment with a small chip, resistors and copper wire. high quality detailed pixel-art style game icon, crisp edges, bold dark outline, rich hue-shifted shading, light from the top-left, dark post-apocalyptic survival game, premium mobile game art, centered single object, no text, no letters, no numbers, no watermark, no frame, no shadow on the background, flat solid #FF00FF magenta background
```

### 22. Reçine (`Resin`), aslı 35 piksel
```
a translucent amber lump of tree resin with a tiny trapped insect. high quality detailed pixel-art style game icon, crisp edges, bold dark outline, rich hue-shifted shading, light from the top-left, dark post-apocalyptic survival game, premium mobile game art, centered single object, no text, no letters, no numbers, no watermark, no frame, no shadow on the background, flat solid #00FF00 green background
```

### 23. Toksik Öz (`Toxic`), aslı 34 piksel
```
a glass jar of glowing poisonous green slime, bubbles, a wired lid. high quality detailed pixel-art style game icon, crisp edges, bold dark outline, rich hue-shifted shading, light from the top-left, dark post-apocalyptic survival game, premium mobile game art, centered single object, no text, no letters, no numbers, no watermark, no frame, no shadow on the background, flat solid #FF00FF magenta background
```

### 24. Karanlık Kristal (`Dark_Crystal`), aslı 38 piksel
```
a jagged cluster of dark violet crystal shards with an inner glow. high quality detailed pixel-art style game icon, crisp edges, bold dark outline, rich hue-shifted shading, light from the top-left, dark post-apocalyptic survival game, premium mobile game art, centered single object, no text, no letters, no numbers, no watermark, no frame, no shadow on the background, flat solid #00FF00 green background
```

### 25. Titan Parçası (`Titan_Shard`), aslı 40 piksel
```
a cracked black volcanic rock shard with molten orange veins. high quality detailed pixel-art style game icon, crisp edges, bold dark outline, rich hue-shifted shading, light from the top-left, dark post-apocalyptic survival game, premium mobile game art, centered single object, no text, no letters, no numbers, no watermark, no frame, no shadow on the background, flat solid #00FF00 green background
```

### 26. Buz Kristali (`Ice_Shard`), aslı 38 piksel
```
a sharp cluster of pale blue ice crystals with frost. high quality detailed pixel-art style game icon, crisp edges, bold dark outline, rich hue-shifted shading, light from the top-left, dark post-apocalyptic survival game, premium mobile game art, centered single object, no text, no letters, no numbers, no watermark, no frame, no shadow on the background, flat solid #00FF00 green background
```

### 27. Kömür (`Charcoal`), aslı 36 piksel
```
three pieces of black charcoal with faint red ember edges. high quality detailed pixel-art style game icon, crisp edges, bold dark outline, rich hue-shifted shading, light from the top-left, dark post-apocalyptic survival game, premium mobile game art, centered single object, no text, no letters, no numbers, no watermark, no frame, no shadow on the background, flat solid #00FF00 green background
```

### 28. Yanık Reçine (`Scorched_Resin`), aslı 36 piksel
```
a burnt dark amber resin lump with glowing cracks and soot. high quality detailed pixel-art style game icon, crisp edges, bold dark outline, rich hue-shifted shading, light from the top-left, dark post-apocalyptic survival game, premium mobile game art, centered single object, no text, no letters, no numbers, no watermark, no frame, no shadow on the background, flat solid #00FF00 green background
```

### 29. Akrep Zehri (`Scorpion_Venom`), aslı 35 piksel
```
a small glass vial of yellow-green venom next to a curved scorpion stinger. high quality detailed pixel-art style game icon, crisp edges, bold dark outline, rich hue-shifted shading, light from the top-left, dark post-apocalyptic survival game, premium mobile game art, centered single object, no text, no letters, no numbers, no watermark, no frame, no shadow on the background, flat solid #FF00FF magenta background
```

### 30. Kurutulmuş Deri (`Dried_Hide`), aslı 38 piksel
```
a stretched sun-dried tan hide with lacing holes on the edge. high quality detailed pixel-art style game icon, crisp edges, bold dark outline, rich hue-shifted shading, light from the top-left, dark post-apocalyptic survival game, premium mobile game art, centered single object, no text, no letters, no numbers, no watermark, no frame, no shadow on the background, flat solid #00FF00 green background
```

### 31. Bataklık Yosunu (`Swamp_Moss`), aslı 37 piksel
```
a wet clump of dark green swamp moss with hanging strands and a tiny mushroom. high quality detailed pixel-art style game icon, crisp edges, bold dark outline, rich hue-shifted shading, light from the top-left, dark post-apocalyptic survival game, premium mobile game art, centered single object, no text, no letters, no numbers, no watermark, no frame, no shadow on the background, flat solid #FF00FF magenta background
```

### 32. Bataklık Demiri (`Bog_Iron`), aslı 34 piksel
```
a rough reddish-brown iron ore lump with metallic flecks and mud. high quality detailed pixel-art style game icon, crisp edges, bold dark outline, rich hue-shifted shading, light from the top-left, dark post-apocalyptic survival game, premium mobile game art, centered single object, no text, no letters, no numbers, no watermark, no frame, no shadow on the background, flat solid #00FF00 green background
```

### 33. Askerî Devre Kartı (`Circuit_Board`), aslı 34 piksel
```
a rugged military circuit board in an olive metal frame with a gold chip. high quality detailed pixel-art style game icon, crisp edges, bold dark outline, rich hue-shifted shading, light from the top-left, dark post-apocalyptic survival game, premium mobile game art, centered single object, no text, no letters, no numbers, no watermark, no frame, no shadow on the background, flat solid #FF00FF magenta background
```

### 34. Barut Kesesi (`Powder_Pouch`), aslı 36 piksel
```
a small leather pouch tied with cord, black gunpowder spilling out. high quality detailed pixel-art style game icon, crisp edges, bold dark outline, rich hue-shifted shading, light from the top-left, dark post-apocalyptic survival game, premium mobile game art, centered single object, no text, no letters, no numbers, no watermark, no frame, no shadow on the background, flat solid #00FF00 green background
```

### 35. Altın Saat (`Gold_Watch`), aslı 40 piksel
```
an ornate gold pocket watch with a cracked glass and a short chain. high quality detailed pixel-art style game icon, crisp edges, bold dark outline, rich hue-shifted shading, light from the top-left, dark post-apocalyptic survival game, premium mobile game art, centered single object, no text, no letters, no numbers, no watermark, no frame, no shadow on the background, flat solid #00FF00 green background
```

### 36. Paslı Anahtar (`Rusty_Key`), aslı 39 piksel
```
a large rusty old key with an ornate bow. high quality detailed pixel-art style game icon, crisp edges, bold dark outline, rich hue-shifted shading, light from the top-left, dark post-apocalyptic survival game, premium mobile game art, centered single object, no text, no letters, no numbers, no watermark, no frame, no shadow on the background, flat solid #00FF00 green background
```

### 37. Ahşap Sandık (`Chest_Wood`), aslı 41 piksel
```
a sturdy wooden storage chest with rope handles, closed, three-quarter view. high quality detailed pixel-art style game icon, crisp edges, bold dark outline, rich hue-shifted shading, light from the top-left, dark post-apocalyptic survival game, premium mobile game art, centered single object, no text, no letters, no numbers, no watermark, no frame, no shadow on the background, flat solid #00FF00 green background
```

### 38. Demir Sandık (`Chest_Iron`), aslı 41 piksel
```
a riveted iron storage chest with a heavy lock, three-quarter view. high quality detailed pixel-art style game icon, crisp edges, bold dark outline, rich hue-shifted shading, light from the top-left, dark post-apocalyptic survival game, premium mobile game art, centered single object, no text, no letters, no numbers, no watermark, no frame, no shadow on the background, flat solid #00FF00 green background
```

### 39. Askerî Sandık (`Chest_Military`), aslı 41 piksel
```
an olive drab military crate with steel corners and latches, no letters, three-quarter view. high quality detailed pixel-art style game icon, crisp edges, bold dark outline, rich hue-shifted shading, light from the top-left, dark post-apocalyptic survival game, premium mobile game art, centered single object, no text, no letters, no numbers, no watermark, no frame, no shadow on the background, flat solid #00FF00 green background
```

### 40. Basit Çanta (`Bag_Basic`), aslı 41 piksel
```
a small patched canvas backpack with one leather strap. high quality detailed pixel-art style game icon, crisp edges, bold dark outline, rich hue-shifted shading, light from the top-left, dark post-apocalyptic survival game, premium mobile game art, centered single object, no text, no letters, no numbers, no watermark, no frame, no shadow on the background, flat solid #00FF00 green background
```

### 41. Polis Çantası (`Bag_Police`), aslı 41 piksel
```
a dark navy tactical backpack with side pouches, no letters. high quality detailed pixel-art style game icon, crisp edges, bold dark outline, rich hue-shifted shading, light from the top-left, dark post-apocalyptic survival game, premium mobile game art, centered single object, no text, no letters, no numbers, no watermark, no frame, no shadow on the background, flat solid #00FF00 green background
```

### 42. Askerî Çanta (`Bag_Military`), aslı 41 piksel
```
a large olive camouflage rucksack with a rolled mat on top. high quality detailed pixel-art style game icon, crisp edges, bold dark outline, rich hue-shifted shading, light from the top-left, dark post-apocalyptic survival game, premium mobile game art, centered single object, no text, no letters, no numbers, no watermark, no frame, no shadow on the background, flat solid #00FF00 green background
```

## 2. Menü düğmeleri

`Button_Skills` ve `Button_Characters` çevrimdışı sürümde de görünür. `Button_Shop` ve `Button_Crate` çevrimiçi sürümle geri gelir, acele değil.

### 1. `Button_Skills`
```
A pixel-art skill tree icon: a small glowing golden tree whose branches end in four colored orbs (red, blue, green, yellow), a faint rune circle at its roots. high quality detailed pixel-art style game icon, crisp edges, bold dark outline, rich hue-shifted shading, light from the top-left, dark post-apocalyptic survival game, premium mobile game art, centered single object, no text, no letters, no numbers, no watermark, no frame, no shadow on the background, flat solid #00FF00 green background
```

### 2. `Button_Characters`
```
A pixel-art character select icon: three hero silhouettes in a row (the middle one in front, taller), a purple glowing aura behind them, one wearing a hood, one with a bandana. high quality detailed pixel-art style game icon, crisp edges, bold dark outline, rich hue-shifted shading, light from the top-left, dark post-apocalyptic survival game, premium mobile game art, centered single object, no text, no letters, no numbers, no watermark, no frame, no shadow on the background, flat solid #00FF00 green background
```

### 3. `Button_Shop`
```
A pixel-art market stall icon: wooden counter with a striped red and cream awning, a small coin pouch and a glowing gem on the counter. high quality detailed pixel-art style game icon, crisp edges, bold dark outline, rich hue-shifted shading, light from the top-left, dark post-apocalyptic survival game, premium mobile game art, centered single object, no text, no letters, no numbers, no watermark, no frame, no shadow on the background, flat solid #00FF00 green background
```

### 4. `Button_Crate`
```
A pixel-art diamond chest icon: a dark blue steel chest with silver trim, lid slightly open, brilliant cyan diamonds spilling and glowing from inside. high quality detailed pixel-art style game icon, crisp edges, bold dark outline, rich hue-shifted shading, light from the top-left, dark post-apocalyptic survival game, premium mobile game art, centered single object, no text, no letters, no numbers, no watermark, no frame, no shadow on the background, flat solid #00FF00 green background
```

## 3. Dünya nesneleri

`Grass` ve `Reeds` bulanık kaldı. Öbür dördünün yerinde artık oyunun kendi çiziminden uyarlanmış nesne var; yenisi gelirse daha iyi durur.

### `Grass` (Ot öbeği)
```
a small tuft of wild grass with a few bent dry blades, high quality detailed pixel-art style game sprite, isometric three-quarter view, crisp edges, dark outline, rich hue-shifted shading, light from the top-left, post-apocalyptic survival game, centered single object, no text, no watermark, no shadow on the background, flat solid #FF00FF magenta background
```

### `Reeds` (Saz öbeği)
```
a small cluster of swamp cattail reeds with brown heads and thin leaves, high quality detailed pixel-art style game sprite, isometric three-quarter view, crisp edges, dark outline, rich hue-shifted shading, light from the top-left, post-apocalyptic survival game, centered single object, no text, no watermark, no shadow on the background, flat solid #FF00FF magenta background
```

### `Stall` (Pazar tezgâhı): başlangıç kampının tam girişinde, oyuncunun gördüğü ilk nesnelerden
```
a survivor market stall: rough wooden counter with crates of canned food, bottles and vegetables, torn faded blue striped canvas awning on crooked poles, a small lantern hanging from one pole. high quality detailed pixel-art style game sprite, isometric three-quarter view, crisp edges, bold dark outline, rich hue-shifted shading, light from the top-left, worn post-apocalyptic survival game, premium mobile game art, centered single object, no text, no letters, no people, no watermark, no shadow on the background, flat solid #00FF00 green background
```

### `Lamp` (Sokak lambası): şehir yolları
```
a tall rusty street lamp post, bent slightly, cracked glass lamp head, peeling grey paint, a little moss at the concrete base. high quality detailed pixel-art style game sprite, isometric three-quarter view, crisp edges, bold dark outline, rich hue-shifted shading, light from the top-left, worn post-apocalyptic survival game, premium mobile game art, centered single object, no text, no letters, no people, no watermark, no shadow on the background, flat solid #00FF00 green background
```

### `Barrel` (Trafik varili): şehir yolları
```
a dented orange plastic traffic barrel with two dirty white reflective bands, scratches and mud, a crack on one side. high quality detailed pixel-art style game sprite, isometric three-quarter view, crisp edges, bold dark outline, rich hue-shifted shading, light from the top-left, worn post-apocalyptic survival game, premium mobile game art, centered single object, no text, no letters, no people, no watermark, no shadow on the background, flat solid #00FF00 green background
```

### `Wall_Vertical` (Duvarın dikey parçası): `Wall_X` ile aynı duvarın yandan görünüşü
```
a ruined brick wall segment seen from its narrow end running away from the viewer, mossy broken bricks and a rusty corrugated metal patch, matching a mossy red brick ruin wall. high quality detailed pixel-art style game sprite, isometric three-quarter view, crisp edges, bold dark outline, rich hue-shifted shading, light from the top-left, worn post-apocalyptic survival game, premium mobile game art, centered single object, no text, no letters, no people, no watermark, no shadow on the background, flat solid #00FF00 green background
```

## 4. İsteğe bağlı: 22 yetenek ağacı simgesi

Şu an kodla çizilen simgeler var.

### `Skill_Melee_Power`
```
A pixel-art skill icon: a steel sword with a glowing upward arrow above it, blue and steel accents. high quality detailed pixel-art style game icon, crisp edges, bold dark outline, rich hue-shifted shading, light from the top-left, dark post-apocalyptic survival game, premium mobile game art, centered single object, no text, no letters, no numbers, no watermark, no frame, no shadow on the background, flat solid #00FF00 green background
```

### `Skill_Fist_Power`
```
A pixel-art skill icon: a clenched fist with a shock ring around it, red and orange accents. high quality detailed pixel-art style game icon, crisp edges, bold dark outline, rich hue-shifted shading, light from the top-left, dark post-apocalyptic survival game, premium mobile game art, centered single object, no text, no letters, no numbers, no watermark, no frame, no shadow on the background, flat solid #00FF00 green background
```

### `Skill_Damage`
```
A pixel-art skill icon: a burning red impact star, red and orange accents. high quality detailed pixel-art style game icon, crisp edges, bold dark outline, rich hue-shifted shading, light from the top-left, dark post-apocalyptic survival game, premium mobile game art, centered single object, no text, no letters, no numbers, no watermark, no frame, no shadow on the background, flat solid #00FF00 green background
```

### `Skill_Critical`
```
A pixel-art skill icon: a skull with a target reticle, glowing center, red and orange accents. high quality detailed pixel-art style game icon, crisp edges, bold dark outline, rich hue-shifted shading, light from the top-left, dark post-apocalyptic survival game, premium mobile game art, centered single object, no text, no letters, no numbers, no watermark, no frame, no shadow on the background, flat solid #00FF00 green background
```

### `Skill_Stun`
```
A pixel-art skill icon: a dazed head with stars circling above it, red and orange accents. high quality detailed pixel-art style game icon, crisp edges, bold dark outline, rich hue-shifted shading, light from the top-left, dark post-apocalyptic survival game, premium mobile game art, centered single object, no text, no letters, no numbers, no watermark, no frame, no shadow on the background, flat solid #00FF00 green background
```

### `Skill_Lifesteal`
```
A pixel-art skill icon: a dripping blood drop with red light flowing into it, green and pink accents. high quality detailed pixel-art style game icon, crisp edges, bold dark outline, rich hue-shifted shading, light from the top-left, dark post-apocalyptic survival game, premium mobile game art, centered single object, no text, no letters, no numbers, no watermark, no frame, no shadow on the background, flat solid #00FF00 green background
```

### `Skill_Blade_Power`
```
A pixel-art skill icon: two crossed knives, blue and steel accents. high quality detailed pixel-art style game icon, crisp edges, bold dark outline, rich hue-shifted shading, light from the top-left, dark post-apocalyptic survival game, premium mobile game art, centered single object, no text, no letters, no numbers, no watermark, no frame, no shadow on the background, flat solid #00FF00 green background
```

### `Skill_Reach`
```
A pixel-art skill icon: a long spear tip with range arrows, blue and steel accents. high quality detailed pixel-art style game icon, crisp edges, bold dark outline, rich hue-shifted shading, light from the top-left, dark post-apocalyptic survival game, premium mobile game art, centered single object, no text, no letters, no numbers, no watermark, no frame, no shadow on the background, flat solid #00FF00 green background
```

### `Skill_Attack_Speed`
```
A pixel-art skill icon: a sword with speed lines behind it, blue and steel accents. high quality detailed pixel-art style game icon, crisp edges, bold dark outline, rich hue-shifted shading, light from the top-left, dark post-apocalyptic survival game, premium mobile game art, centered single object, no text, no letters, no numbers, no watermark, no frame, no shadow on the background, flat solid #00FF00 green background
```

### `Skill_Critical_Damage`
```
A pixel-art skill icon: an exploding red star with a crack inside, red and orange accents. high quality detailed pixel-art style game icon, crisp edges, bold dark outline, rich hue-shifted shading, light from the top-left, dark post-apocalyptic survival game, premium mobile game art, centered single object, no text, no letters, no numbers, no watermark, no frame, no shadow on the background, flat solid #00FF00 green background
```

### `Skill_Health`
```
A pixel-art skill icon: a large heart with a plus sign on it, green and pink accents. high quality detailed pixel-art style game icon, crisp edges, bold dark outline, rich hue-shifted shading, light from the top-left, dark post-apocalyptic survival game, premium mobile game art, centered single object, no text, no letters, no numbers, no watermark, no frame, no shadow on the background, flat solid #00FF00 green background
```

### `Skill_Damage_Taken`
```
A pixel-art skill icon: a shield with a downward arrow on it, green and pink accents. high quality detailed pixel-art style game icon, crisp edges, bold dark outline, rich hue-shifted shading, light from the top-left, dark post-apocalyptic survival game, premium mobile game art, centered single object, no text, no letters, no numbers, no watermark, no frame, no shadow on the background, flat solid #00FF00 green background
```

### `Skill_Reflect`
```
A pixel-art skill icon: a mirrored shield bouncing a beam of light back, green and pink accents. high quality detailed pixel-art style game icon, crisp edges, bold dark outline, rich hue-shifted shading, light from the top-left, dark post-apocalyptic survival game, premium mobile game art, centered single object, no text, no letters, no numbers, no watermark, no frame, no shadow on the background, flat solid #00FF00 green background
```

### `Skill_Blast_Resistance`
```
A pixel-art skill icon: a shield standing against an explosion with smoke, green and pink accents. high quality detailed pixel-art style game icon, crisp edges, bold dark outline, rich hue-shifted shading, light from the top-left, dark post-apocalyptic survival game, premium mobile game art, centered single object, no text, no letters, no numbers, no watermark, no frame, no shadow on the background, flat solid #00FF00 green background
```

### `Skill_Regeneration`
```
A pixel-art skill icon: a heart with circular arrows turning around it, green and pink accents. high quality detailed pixel-art style game icon, crisp edges, bold dark outline, rich hue-shifted shading, light from the top-left, dark post-apocalyptic survival game, premium mobile game art, centered single object, no text, no letters, no numbers, no watermark, no frame, no shadow on the background, flat solid #00FF00 green background
```

### `Skill_Last_Breath`
```
A pixel-art skill icon: a cracked heart with golden light coming out of it, green and pink accents. high quality detailed pixel-art style game icon, crisp edges, bold dark outline, rich hue-shifted shading, light from the top-left, dark post-apocalyptic survival game, premium mobile game art, centered single object, no text, no letters, no numbers, no watermark, no frame, no shadow on the background, flat solid #00FF00 green background
```

### `Skill_Dodge`
```
A pixel-art skill icon: two overlapping half-transparent silhouettes sidestepping, yellow and cyan accents. high quality detailed pixel-art style game icon, crisp edges, bold dark outline, rich hue-shifted shading, light from the top-left, dark post-apocalyptic survival game, premium mobile game art, centered single object, no text, no letters, no numbers, no watermark, no frame, no shadow on the background, flat solid #00FF00 green background
```

### `Skill_Speed`
```
A pixel-art skill icon: a winged boot, yellow and cyan accents. high quality detailed pixel-art style game icon, crisp edges, bold dark outline, rich hue-shifted shading, light from the top-left, dark post-apocalyptic survival game, premium mobile game art, centered single object, no text, no letters, no numbers, no watermark, no frame, no shadow on the background, flat solid #00FF00 green background
```

### `Skill_Roll_Wait`
```
A pixel-art skill icon: a circular arrow with a small clock, yellow and cyan accents. high quality detailed pixel-art style game icon, crisp edges, bold dark outline, rich hue-shifted shading, light from the top-left, dark post-apocalyptic survival game, premium mobile game art, centered single object, no text, no letters, no numbers, no watermark, no frame, no shadow on the background, flat solid #00FF00 green background
```

### `Skill_Stamina`
```
A pixel-art skill icon: a lightning bolt energy gauge, yellow and cyan accents. high quality detailed pixel-art style game icon, crisp edges, bold dark outline, rich hue-shifted shading, light from the top-left, dark post-apocalyptic survival game, premium mobile game art, centered single object, no text, no letters, no numbers, no watermark, no frame, no shadow on the background, flat solid #00FF00 green background
```

### `Skill_Roll_Shield`
```
A pixel-art skill icon: a glowing white ghost-like silhouette, yellow and cyan accents. high quality detailed pixel-art style game icon, crisp edges, bold dark outline, rich hue-shifted shading, light from the top-left, dark post-apocalyptic survival game, premium mobile game art, centered single object, no text, no letters, no numbers, no watermark, no frame, no shadow on the background, flat solid #00FF00 green background
```

### `Skill_Core`
```
A pixel-art tree root icon: a glowing white-gold crystal core with four colored rays (red, blue, green, yellow) radiating outward. high quality detailed pixel-art style game icon, crisp edges, bold dark outline, rich hue-shifted shading, light from the top-left, dark post-apocalyptic survival game, premium mobile game art, centered single object, no text, no letters, no numbers, no watermark, no frame, no shadow on the background, flat solid #00FF00 green background
```

## 5. İsteğe bağlı: 12 sezon çerçevesi

Çerçeveler şu an sezon renkleriyle kodla çiziliyor. Görsel gelirse o kullanılır, hareketli efekt üstünde kalır.
**Ortası yeşil kalmalı** (oraya oyuncu fotoğrafı gelir). Sıra acele değil: her biri kendi ayından önce yeter.

### Ocak: Buz Kıran (`Frame_Season_2`)
```
cracked blue glacier ice blocks with frozen chains and icicles hanging from the top edge, pale cyan glow. square game avatar frame border, high quality detailed pixel-art style, thick ornate border only, the whole center is empty flat solid #00FF00 green, the outside is flat solid #00FF00 green, symmetrical, border thickness about 12 percent, bold dark outline, light from the top-left, no text, no letters, no numbers, no watermark
```

### Şubat: Kurt Kışı (`Frame_Season_3`)
```
grey wolf fur trim and claw-scratched dark iron, a small wolf skull at the top center, snow on the upper edge. square game avatar frame border, high quality detailed pixel-art style, thick ornate border only, the whole center is empty flat solid #00FF00 green, the outside is flat solid #00FF00 green, symmetrical, border thickness about 12 percent, bold dark outline, light from the top-left, no text, no letters, no numbers, no watermark
```

### Mart: Zehir Baharı (`Frame_Season_4`)
```
toxic green vines with small thorny flowers wrapped around rusty pipes, dripping acid drops at the bottom. square game avatar frame border, high quality detailed pixel-art style, thick ornate border only, the whole center is empty flat solid #00FF00 green, the outside is flat solid #00FF00 green, symmetrical, border thickness about 12 percent, bold dark outline, light from the top-left, no text, no letters, no numbers, no watermark
```

### Nisan: Küllerin Uyanışı (`Frame_Season_5`)
```
charred black wood with glowing orange ember cracks, a phoenix feather crest at the top center. square game avatar frame border, high quality detailed pixel-art style, thick ornate border only, the whole center is empty flat solid #00FF00 green, the outside is flat solid #00FF00 green, symmetrical, border thickness about 12 percent, bold dark outline, light from the top-left, no text, no letters, no numbers, no watermark
```

### Mayıs: Demir Yağmuru (`Frame_Season_6`)
```
riveted gunmetal plates with bullet dents and brass cartridges along the sides, a small bomb fin crest at the top. square game avatar frame border, high quality detailed pixel-art style, thick ornate border only, the whole center is empty flat solid #00FF00 green, the outside is flat solid #00FF00 green, symmetrical, border thickness about 12 percent, bold dark outline, light from the top-left, no text, no letters, no numbers, no watermark
```

### Haziran: Çöl Fırtınası (`Frame_Season_7`)
```
sun-bleached sandstone with golden scarab at the top center and wind-blown sand along the edges. square game avatar frame border, high quality detailed pixel-art style, thick ornate border only, the whole center is empty flat solid #00FF00 green, the outside is flat solid #00FF00 green, symmetrical, border thickness about 12 percent, bold dark outline, light from the top-left, no text, no letters, no numbers, no watermark
```

### Temmuz: Kızgın Asfalt (`Frame_Season_8`)
```
black asphalt and red hot chrome exhaust pipes, a flaming wheel crest at the top center. square game avatar frame border, high quality detailed pixel-art style, thick ornate border only, the whole center is empty flat solid #00FF00 green, the outside is flat solid #00FF00 green, symmetrical, border thickness about 12 percent, bold dark outline, light from the top-left, no text, no letters, no numbers, no watermark
```

### Ağustos: Titanların Gazabı (`Frame_Season_9`)
```
massive cracked stone and bronze bands with titan claw marks, a horned titan skull at the top center. square game avatar frame border, high quality detailed pixel-art style, thick ornate border only, the whole center is empty flat solid #00FF00 green, the outside is flat solid #00FF00 green, symmetrical, border thickness about 12 percent, bold dark outline, light from the top-left, no text, no letters, no numbers, no watermark
```

### Eylül: Hurda Krallığı (`Frame_Season_10`)
```
welded scrap metal, gears and copper wires, a crown made of rusty nails and bolts at the top center. square game avatar frame border, high quality detailed pixel-art style, thick ornate border only, the whole center is empty flat solid #00FF00 green, the outside is flat solid #00FF00 green, symmetrical, border thickness about 12 percent, bold dark outline, light from the top-left, no text, no letters, no numbers, no watermark
```

### Ekim: Karanlık Hasat (`Frame_Season_11`)
```
dark purple wood with orange glowing pumpkins and a crossed scythe crest at the top center. square game avatar frame border, high quality detailed pixel-art style, thick ornate border only, the whole center is empty flat solid #00FF00 green, the outside is flat solid #00FF00 green, symmetrical, border thickness about 12 percent, bold dark outline, light from the top-left, no text, no letters, no numbers, no watermark
```

### Kasım: Kara Bataklık (`Frame_Season_12`)
```
mossy black bog wood with twisted roots, small teal fireflies and hanging swamp grass. square game avatar frame border, high quality detailed pixel-art style, thick ornate border only, the whole center is empty flat solid #00FF00 green, the outside is flat solid #00FF00 green, symmetrical, border thickness about 12 percent, bold dark outline, light from the top-left, no text, no letters, no numbers, no watermark
```

### Aralık: Son Gece (`Frame_Season_13`)
```
midnight blue steel with golden stars, a clock face crest at the top center showing no numbers. square game avatar frame border, high quality detailed pixel-art style, thick ornate border only, the whole center is empty flat solid #00FF00 green, the outside is flat solid #00FF00 green, symmetrical, border thickness about 12 percent, bold dark outline, light from the top-left, no text, no letters, no numbers, no watermark
```

## 6. İsteğe bağlı: oyun logosu (`Logo_Wordmark`)

Şu an yazıyla çiziliyor. Görsel üretenler yazıyı bozabildiği için harfleri kontrol et.
```
game title logo, the words "ZENVEX ONLINE" in heavy cracked metal pixel-art letters, orange ember glow from inside the cracks, claw scratch across the letters, wide horizontal composition, bold dark outline, no other text, flat solid #00FF00 green background
```

## 7. İsteğe bağlı: 4 zemin dokusu

Izgara gibi tekrar eden 15 zemin, 24 Aralık turunda kendi parçalarından yeniden dizildi; tekrar kalmadı sayılır. Yeni çizim gelirse çeşit artar.

Aynı adla `assets/v2/ground/<ad>.webp` olur, 512×512, yeşil zemin yok, dört kenarı birbirine uymalı.

### `Ground_Swamp_Second`
Kara Bataklık suyu.
```
murky dark teal swamp water with tiny scattered lily pads, thin reeds and faint irregular ripples, seamless tileable top-down ground texture, 512x512, high quality detailed pixel art, crisp pixels, even flat lighting with no strong light or dark spots, no large single feature that would show a repeating grid, edges match on all four sides, dark post-apocalyptic survival game, no objects, no characters, no text, no watermark
```

### `Ground_City_Main`
Banliyö asfaltı.
```
worn dark blue-gray cracked asphalt without any road markings, fine cracks, small weeds in the cracks, scattered grit, seamless tileable top-down ground texture, 512x512, high quality detailed pixel art, crisp pixels, even flat lighting with no strong light or dark spots, no large single feature that would show a repeating grid, edges match on all four sides, dark post-apocalyptic survival game, no objects, no characters, no text, no watermark
```

### `Ground_Harbor_Second`
Donmuş Liman buzu.
```
pale blue frozen harbor ice with thin irregular cracks of different lengths, light snow dusting, seamless tileable top-down ground texture, 512x512, high quality detailed pixel art, crisp pixels, even flat lighting with no strong light or dark spots, no large single feature that would show a repeating grid, edges match on all four sides, dark post-apocalyptic survival game, no objects, no characters, no text, no watermark
```

### `Ground_Desert_Second`
Çöl Otoyolu kurumuş toprağı.
```
dried cracked red desert clay with irregular plates of many sizes, sand in the gaps, seamless tileable top-down ground texture, 512x512, high quality detailed pixel art, crisp pixels, even flat lighting with no strong light or dark spots, no large single feature that would show a repeating grid, edges match on all four sides, dark post-apocalyptic survival game, no objects, no characters, no text, no watermark
```

## 8. En son: yönetici paneli (oyuncular görmez)

### `Admin_Menu_Home`
```
a small radar dashboard with a gauge needle. high quality detailed pixel-art style game icon, crisp edges, bold dark outline, rich hue-shifted shading, light from the top-left, dark post-apocalyptic survival game, premium mobile game art, centered single object, no text, no letters, no numbers, no watermark, no frame, no shadow on the background, flat solid #00FF00 green background, icon readable at 64x64, simple bold shapes
```

### `Admin_Menu_Players`
```
two survivor head-and-shoulder silhouettes with a magnifying glass. high quality detailed pixel-art style game icon, crisp edges, bold dark outline, rich hue-shifted shading, light from the top-left, dark post-apocalyptic survival game, premium mobile game art, centered single object, no text, no letters, no numbers, no watermark, no frame, no shadow on the background, flat solid #00FF00 green background, icon readable at 64x64, simple bold shapes
```

### `Admin_Menu_Reports`
```
a red warning flag on a pole. high quality detailed pixel-art style game icon, crisp edges, bold dark outline, rich hue-shifted shading, light from the top-left, dark post-apocalyptic survival game, premium mobile game art, centered single object, no text, no letters, no numbers, no watermark, no frame, no shadow on the background, flat solid #00FF00 green background, icon readable at 64x64, simple bold shapes
```

### `Admin_Menu_Support`
```
a speech bubble with a small wrench inside. high quality detailed pixel-art style game icon, crisp edges, bold dark outline, rich hue-shifted shading, light from the top-left, dark post-apocalyptic survival game, premium mobile game art, centered single object, no text, no letters, no numbers, no watermark, no frame, no shadow on the background, flat solid #00FF00 green background, icon readable at 64x64, simple bold shapes
```

### `Admin_Menu_Economy`
```
a stack of gold coins next to a cyan diamond. high quality detailed pixel-art style game icon, crisp edges, bold dark outline, rich hue-shifted shading, light from the top-left, dark post-apocalyptic survival game, premium mobile game art, centered single object, no text, no letters, no numbers, no watermark, no frame, no shadow on the background, flat solid #00FF00 green background, icon readable at 64x64, simple bold shapes
```

### `Admin_Menu_Mail`
```
a sealed envelope with a red wax seal. high quality detailed pixel-art style game icon, crisp edges, bold dark outline, rich hue-shifted shading, light from the top-left, dark post-apocalyptic survival game, premium mobile game art, centered single object, no text, no letters, no numbers, no watermark, no frame, no shadow on the background, flat solid #00FF00 green background, icon readable at 64x64, simple bold shapes
```

### `Admin_Menu_Events`
```
a burning torch with a golden trophy behind it. high quality detailed pixel-art style game icon, crisp edges, bold dark outline, rich hue-shifted shading, light from the top-left, dark post-apocalyptic survival game, premium mobile game art, centered single object, no text, no letters, no numbers, no watermark, no frame, no shadow on the background, flat solid #00FF00 green background, icon readable at 64x64, simple bold shapes
```

### `Admin_Menu_Maintenance`
```
a crossed wrench and screwdriver over a gear. high quality detailed pixel-art style game icon, crisp edges, bold dark outline, rich hue-shifted shading, light from the top-left, dark post-apocalyptic survival game, premium mobile game art, centered single object, no text, no letters, no numbers, no watermark, no frame, no shadow on the background, flat solid #00FF00 green background, icon readable at 64x64, simple bold shapes
```

### `Admin_Menu_Hero`
```
a survivor helmet with a small star badge. high quality detailed pixel-art style game icon, crisp edges, bold dark outline, rich hue-shifted shading, light from the top-left, dark post-apocalyptic survival game, premium mobile game art, centered single object, no text, no letters, no numbers, no watermark, no frame, no shadow on the background, flat solid #00FF00 green background, icon readable at 64x64, simple bold shapes
```

### `Admin_Menu_World`
```
a small globe with a skull marker pin. high quality detailed pixel-art style game icon, crisp edges, bold dark outline, rich hue-shifted shading, light from the top-left, dark post-apocalyptic survival game, premium mobile game art, centered single object, no text, no letters, no numbers, no watermark, no frame, no shadow on the background, flat solid #00FF00 green background, icon readable at 64x64, simple bold shapes
```

### `Admin_Emblem`
```
an administrator emblem badge: a golden heater shield with a stylized crowned eagle head, small gemstone at the top, engraved steel rim, faint gold aura. high quality detailed pixel-art style game icon, crisp edges, bold dark outline, rich hue-shifted shading, light from the top-left, dark post-apocalyptic survival game, premium mobile game art, centered single object, no text, no letters, no numbers, no watermark, no frame, no shadow on the background, flat solid #00FF00 green background, icon readable at 64x64, simple bold shapes
```

### `Admin_Background` (2400×1080, yeşil zemin yok)
```
dark moody command center interior of a post-apocalyptic survivor outpost at night, wall of old CRT monitors showing green radar maps, cables and sandbags, a large wall map with pins, warm amber desk lamp light on the right, cold blue monitor glow on the left, lots of empty dark space in the center for interface panels, painterly pixel-art style, no text, no letters, no people, 2400x1080
```
