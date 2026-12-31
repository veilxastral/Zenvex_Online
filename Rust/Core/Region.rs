//! Elle tasarlanmış bölgeler: yollar, akarsu, köprüler, korular ve küçük hikâye köşeleri buradaki çizelgelerden kurulur.
//! Bölgenin kenarında boşluk ya da bulut yoktur; içinden geçilmeyen sık orman yolu keser. Birim karodur.
use crate::rng::{fbm, value_noise, Rng};
use crate::world::{ground, Kind, Shape, World, Zone, CAMP, TILE};
#[allow(unused_imports)]
use crate::Hyp;
use std::sync::OnceLock;

/// Başlangıç Ormanı'nın karesi (sol üst köşe, kenar)
pub const FOREST: (f32, f32, f32) = (100.0, 178.0, 160.0);
const SIDE: usize = FOREST.2 as usize;
/// Kampın yanındaki Kök Kapısı (piksel)
pub const GATE: (f32, f32) = (168.0 * TILE, 304.0 * TILE);
/// Kenardaki sık ormanın ortalama kalınlığı
const RIM: f32 = 7.0;

/// Akarsuyun geçtiği noktalar ve oradaki yarı eni
type Course = &'static [(f32, f32, f32)];
/// Dağdan gelen dere: şelalenin tepesine dökülür
const BROOK: Course = &[
    (226.0, 176.0, 1.7),
    (222.0, 190.0, 1.7),
    (225.0, 203.0, 1.8),
    (221.0, 215.0, 1.9),
    (219.6, 224.0, 2.1),
    (219.4, 230.6, 2.3),
];
/// Ayna Gölü'nden çıkıp batıya dolanan ve Zehirli Kaynak'ta biten nehir
const RIVER: Course = &[
    (212.0, 250.0, 3.4),
    (206.5, 253.0, 2.8),
    (201.0, 255.6, 2.3),
    (196.0, 258.6, 2.2),
    (189.0, 261.0, 2.7),
    (181.0, 263.5, 2.5),
    (173.0, 264.5, 2.4),
    (164.0, 268.0, 2.6),
    (156.0, 275.0, 2.7),
    (150.0, 283.0, 2.5),
    (148.6, 292.0, 2.4),
    (146.0, 301.0, 2.6),
    (139.0, 308.0, 2.9),
    (131.0, 313.0, 3.6),
    (125.0, 317.5, 5.4),
    (122.0, 319.5, 4.6),
];
const STREAMS: [Course; 2] = [BROOK, RIVER];
/// Suyun çizildiği kutular (birbirinin üstüne binmez; göl kendi kutusundadır)
pub const WATERS: &[(f32, f32, f32, f32)] = &[
    (214.0, 178.0, 232.0, 206.0),
    (214.0, 206.0, 232.0, 232.5),
    (176.0, 252.5, 201.8, 270.5),
    (140.0, 256.5, 176.0, 284.0),
    (140.0, 284.0, 156.0, 304.0),
    (112.0, 304.0, 150.0, 328.0),
];

/// Köprüler: orta, yarı boy; enine olan doğu batı yönünde geçilir
pub const BRIDGES: &[(f32, f32, f32, f32)] = &[
    (149.0, 290.0, 4.4, 1.25),
    (173.6, 264.4, 1.25, 4.4),
    (198.4, 257.2, 1.25, 4.5),
    (221.6, 212.6, 4.0, 1.25),
];

struct Road {
    half: f32,
    at: &'static [(f32, f32)],
}
const fn road(half: f32, at: &'static [(f32, f32)]) -> Road {
    Road { half, at }
}
const ROADS: &[Road] = &[
    // ana yol halkası: kamp, hastane, Suskun Açıklık, benzinlik, şelale, göl iskelesi, kamp
    road(
        1.45,
        &[
            (172.0, 299.0),
            (164.0, 296.5),
            (156.0, 290.6),
            (149.0, 290.0),
            (141.0, 289.6),
            (133.0, 285.5),
            (125.0, 283.0),
        ],
    ),
    road(
        1.45,
        &[
            (124.0, 279.0),
            (117.0, 271.0),
            (113.0, 260.0),
            (115.5, 248.0),
            (112.5, 237.0),
            (116.0, 227.0),
            (123.0, 221.0),
        ],
    ),
    road(
        1.45,
        &[
            (123.0, 219.0),
            (131.0, 209.0),
            (143.0, 205.5),
            (155.0, 200.0),
            (168.0, 202.5),
            (177.0, 207.0),
            (184.0, 206.5),
        ],
    ),
    road(
        1.45,
        &[
            (184.0, 206.5),
            (194.0, 208.0),
            (202.0, 215.0),
            (205.5, 224.0),
            (207.5, 233.0),
            (203.0, 242.0),
            (202.0, 249.0),
        ],
    ),
    road(
        1.45,
        &[
            (202.0, 249.0),
            (198.6, 252.4),
            (198.4, 257.0),
            (198.4, 262.0),
            (196.8, 271.0),
            (191.0, 279.0),
            (188.5, 288.0),
            (184.0, 293.0),
        ],
    ),
    // yan yollar
    road(
        0.9,
        &[
            (180.0, 290.0),
            (176.0, 280.0),
            (173.6, 270.0),
            (173.6, 260.0),
            (168.5, 252.0),
            (161.5, 246.0),
        ],
    ),
    road(
        0.9,
        &[
            (161.5, 246.0),
            (151.0, 236.0),
            (139.0, 230.0),
            (131.0, 223.0),
            (124.0, 220.0),
        ],
    ),
    road(
        0.9,
        &[
            (161.5, 246.0),
            (166.0, 235.0),
            (174.0, 226.0),
            (177.0, 215.0),
            (184.0, 206.5),
        ],
    ),
    road(
        0.9,
        &[
            (205.5, 224.0),
            (213.0, 216.0),
            (221.6, 212.6),
            (231.0, 214.5),
            (239.0, 223.0),
            (244.0, 236.0),
            (245.5, 252.0),
            (242.0, 268.0),
            (238.5, 283.0),
        ],
    ),
    road(
        0.9,
        &[
            (185.0, 301.0),
            (192.0, 303.0),
            (201.0, 306.0),
            (212.0, 301.0),
            (224.0, 299.0),
            (233.0, 294.0),
            (238.5, 288.0),
        ],
    ),
    road(
        0.9,
        &[
            (125.0, 284.0),
            (120.5, 293.0),
            (123.5, 302.0),
            (118.0, 310.0),
            (117.0, 316.0),
        ],
    ),
    road(0.8, &[(212.0, 301.0), (218.0, 309.0), (227.0, 314.0)]),
];

/// Korular: her nokta en yakın korunun ağacını, zeminini ve süsünü taşır
#[derive(Clone, Copy, PartialEq)]
enum Grove {
    Oak,
    Birch,
    Pine,
    Old,
    Meadow,
    Farm,
    Mire,
    High,
}
use self::Grove::*;
const GROVES: &[(f32, f32, Grove)] = &[
    (180.0, 300.0, Oak),
    (164.0, 286.0, Oak),
    (196.0, 322.0, Oak),
    (160.0, 318.0, Oak),
    (186.0, 272.0, Oak),
    (119.0, 276.0, Birch),
    (138.0, 270.0, Birch),
    (111.0, 254.0, Birch),
    (133.0, 298.0, Birch),
    (150.0, 258.0, Birch),
    (120.0, 212.0, Pine),
    (150.0, 196.0, Pine),
    (184.0, 192.0, Pine),
    (205.0, 196.0, Pine),
    (138.0, 222.0, Pine),
    (196.0, 226.0, Pine),
    (161.0, 242.0, Old),
    (176.0, 238.0, Old),
    (208.0, 288.0, Meadow),
    (222.0, 280.0, Meadow),
    (240.0, 268.0, Meadow),
    (190.0, 246.0, Meadow),
    (229.0, 314.0, Farm),
    (214.0, 318.0, Farm),
    (243.0, 300.0, Farm),
    (124.0, 318.0, Mire),
    (140.0, 312.0, Mire),
    (112.0, 308.0, Mire),
    (236.0, 206.0, High),
    (246.0, 226.0, High),
    (228.0, 190.0, High),
    (212.0, 222.0, High),
    (232.0, 232.0, High),
];

impl Grove {
    /// ağaç sıklığı ve ağaçları
    fn trees(self) -> (f32, &'static [&'static str]) {
        match self {
            Oak => (0.62, &["oak0", "oak2", "oak0", "oak2", "oak1", "birch0"]),
            Birch => (
                0.66,
                &["birch0", "birch1", "birch1", "birch0", "birch1", "oak2"],
            ),
            Pine => (0.84, &["pine2", "pine0", "pine1", "pine2", "pine0"]),
            Old => (0.60, &["oak1", "oak0", "oak1", "moss_tree", "dead0"]),
            Meadow => (0.16, &["oak0", "birch1", "oak2"]),
            Farm => (0.20, &["oak2", "oak0", "birch0"]),
            Mire => (
                0.40,
                &["moss_tree", "willow", "dead1", "moss_tree", "willow"],
            ),
            High => (0.46, &["pine1", "pine0", "pine2"]),
        }
    }
    /// ikinci zeminin payı
    fn shade(self) -> f32 {
        match self {
            Oak => 0.20,
            Birch => 0.10,
            Pine => 0.52,
            Old => 0.78,
            Meadow => 0.0,
            Farm => 0.06,
            Mire => 0.74,
            High => 0.30,
        }
    }
    /// yerde büyüyenler: sıklığı ve listesi (sık görülen birden çok kez yazılır)
    fn floor(self) -> (f32, &'static [&'static str]) {
        match self {
            Oak => (
                0.40,
                &[
                    "grass0",
                    "grass1",
                    "grass2",
                    "grass0",
                    "grass1",
                    "bush4",
                    "bush3",
                    "d_forest_4",
                    "rock_small2",
                ],
            ),
            Birch => (
                0.38,
                &[
                    "grass0",
                    "grass1",
                    "grass3",
                    "grass1",
                    "flower_daisy",
                    "bush3",
                    "bush4",
                    "rock_small2",
                ],
            ),
            Pine => (
                0.30,
                &[
                    "grass1",
                    "grass2",
                    "grass2",
                    "mushrooms0",
                    "bush2",
                    "rock_small1",
                ],
            ),
            Old => (
                0.34,
                &[
                    "mushrooms0",
                    "mushrooms1",
                    "grass1",
                    "grass1",
                    "grass2",
                    "bush2",
                    "grass1",
                ],
            ),
            Meadow => (
                0.62,
                &[
                    "grass0",
                    "grass1",
                    "grass3",
                    "grass0",
                    "grass1",
                    "d_forest_5",
                ],
            ),
            Farm => (0.46, &["grass0", "grass3", "grass1", "grass3", "bush4"]),
            Mire => (
                0.42,
                &[
                    "reeds",
                    "reeds0",
                    "grass1",
                    "grass2",
                    "reeds1",
                    "grass2",
                    "mushrooms1",
                ],
            ),
            High => (
                0.34,
                &[
                    "rock_small1",
                    "rock_small2",
                    "grass1",
                    "grass2",
                    "rock_small1",
                ],
            ),
        }
    }
}

/// Çitli avlu: sol üst köşesi, enine ve boyuna parça sayısı, güneyde açık kalan parça (kapı)
struct Pen {
    at: (f32, f32),
    wide: usize,
    deep: usize,
    gate: usize,
}
const PENS: &[Pen] = &[
    // Köpek Barınağı'nın avlusu
    Pen {
        at: (232.6, 282.2),
        wide: 5,
        deep: 4,
        gate: 2,
    },
    // eski çiftliğin bostanı
    Pen {
        at: (227.4, 313.2),
        wide: 4,
        deep: 3,
        gate: 0,
    },
];
/// Çit parçasının eni ve yandan görünen parçanın boyu (karo)
const FENCE: (f32, f32) = (2.14, 1.86);

/// Ezilmiş toprak: çadırların ve işliklerin altı (orta, yarıçaplar)
const YARDS: &[(f32, f32, f32, f32)] = &[
    (172.4, 305.2, 4.6, 4.4),
    (186.6, 306.6, 3.6, 2.6),
    (125.0, 276.6, 6.2, 3.2),
    (231.6, 316.0, 4.4, 2.8),
    (147.2, 240.2, 2.6, 2.6),
];

/// Küçük köşe: ortası, ağaçsız yarıçapı ve parçaları (çizim, kayma)
struct Corner {
    at: (f32, f32),
    clear: f32,
    parts: &'static [(&'static str, f32, f32)],
}
const fn corner(x: f32, y: f32, clear: f32, parts: &'static [(&'static str, f32, f32)]) -> Corner {
    Corner {
        at: (x, y),
        clear,
        parts,
    }
}
/// Yerler ve yol üstü hikâyeleri
const CORNERS: &[Corner] = &[
    // Kamp: batıda ateşe sırtını dönmeyen iki sıra çadır, ateşin güneyinde oturma yeri, güneydoğuda köpek kulübesi
    corner(
        180.0,
        300.0,
        0.0,
        &[
            ("tent_olive", -9.0, 3.4),
            ("tent_patched", -6.0, 3.4),
            ("tent_patched", -9.0, 6.4),
            ("tent_olive", -6.0, 6.4),
            ("d_home_6", -7.5, 3.7),
            ("log", 0.0, 3.3),
            ("stump", -2.1, 2.2),
            ("stump", 2.1, 2.2),
            ("kennel", 5.4, 6.4),
            ("d_home_6", 3.9, 6.3),
        ],
    ),
    // Sahra Hastanesi: çadırlar ateşin arkasında yarım halka, sedyeler çadırların önünde
    corner(
        125.0,
        280.0,
        7.5,
        &[
            ("med_station", 1.9, -0.9),
            ("med_tent", -3.9, -1.7),
            ("med_tent", 4.3, -1.7),
            ("med_tent", 0.0, -3.5),
            ("campfire", -2.6, 2.4),
            ("log", -2.6, 3.9),
            ("sandbags", -6.0, 3.0),
            ("sandbags", 5.8, 3.0),
            ("bed", -4.6, 0.1),
            ("d_front_5", 4.8, 0.1),
            ("rain_barrel", 2.0, -3.4),
            ("d_home_6", -2.0, -2.0),
            ("d_home_6", 2.3, 2.9),
        ],
    ),
    // Köpek Barınağı: kulübeler çitin dibinde sıralı, eğitim alanı kapının önünde (çit PENS'te)
    corner(
        238.0,
        286.0,
        7.0,
        &[
            ("kennel", -3.9, -2.0),
            ("kennel", -1.3, -2.0),
            ("kennel", 1.3, -2.0),
            ("kennel", 3.9, -2.0),
            ("rain_barrel", 4.5, 1.0),
            ("d_home_3", -3.9, 1.5),
            ("d_home_6", -1.5, 4.6),
            ("d_home_6", 1.6, 4.6),
            ("train_dummy", 5.0, 6.6),
            ("train_dummy", 6.6, 6.0),
        ],
    ),
    // Benzin İstasyonu: pompalar binanın önünde, hurdalar iki yanda, Viktor açık kaputun başında
    corner(
        184.0,
        203.0,
        8.5,
        &[
            ("gas_station", 0.0, -3.0),
            ("fuel_pump", -1.3, 0.0),
            ("fuel_pump", 1.3, 0.0),
            ("wreck0", -6.4, -0.6),
            ("wreck1", 6.4, -1.0),
            ("barricade", -7.2, 5.4),
            ("d_city_7", 8.6, -2.2),
            ("barrel", -3.2, -1.8),
            ("barrel", -3.9, -2.2),
        ],
    ),
    // Gizemli Ağaç: mantar halkası ve parlayan bitkiler
    corner(
        161.0,
        243.0,
        6.5,
        &[
            ("mystery_tree", 0.0, 0.0),
            ("d_bswamp_0", -3.6, 0.6),
            ("d_bswamp_0", 3.4, -0.8),
            ("d_bswamp_0", 1.8, 2.9),
            ("rock_small1", -4.4, -1.4),
            ("rock_small1", 4.8, 0.8),
            ("d_bswamp_7", -1.8, -1.6),
            ("d_bswamp_7", 2.4, -2.0),
            ("hq_sign", 4.6, 4.2),
        ],
    ),
    // Zehirli Kaynak: bataklık kulübesi, sızan variller
    corner(
        117.0,
        312.0,
        6.0,
        &[
            ("swamp_shack", -2.6, -3.6),
            ("barrel_tox", 1.8, -1.6),
            ("d_bswamp_5", 2.8, -0.9),
            ("barrel_tox", 0.8, -2.2),
            ("toxic_puddle", 3.2, 0.9),
            ("d_bswamp_2", -0.8, -0.8),
            ("d_bswamp_4", -3.4, 1.6),
            ("d_bswamp_3", -4.4, -1.6),
            ("d_bswamp_6", 3.6, -3.4),
        ],
    ),
    // Suskun Açıklık: kuru ağaç halkası; patron burada uyanır
    corner(
        123.0,
        218.0,
        9.5,
        &[
            ("dead0", -7.8, -2.4),
            ("dead1", -5.6, -5.6),
            ("cave_mouth", -0.4, -6.2),
            ("dead1", 4.4, -6.8),
            ("dead0", 7.2, -4.0),
            ("dead1", -8.0, 2.2),
            ("d_bswamp_4", -3.4, -2.8),
            ("d_bswamp_4", 4.2, 1.6),
            ("mushrooms0", -2.0, -1.4),
            ("mushrooms1", 2.4, -1.8),
            ("d_burnt_4", 5.0, 5.0),
            ("rock_small1", -5.0, 4.4),
            ("stump", 7.3, -2.1),
            ("d_forest_1", 5.6, -2.0),
        ],
    ),
    // kampın yanındaki Kök Kapısı (kapının kendisi Game.rs'de konur)
    corner(
        168.0,
        304.0,
        4.0,
        &[
            ("rock_big0", -2.6, -1.2),
            ("rock_big1", 2.7, -1.3),
            ("d_bswamp_0", -1.9, 1.3),
            ("d_bswamp_0", 2.0, 1.4),
            ("d_home_6", 3.2, 1.8),
        ],
    ),
    // kayıp kampçı
    corner(
        147.0,
        240.0,
        4.0,
        &[
            ("tent_patched", 0.0, -1.3),
            ("campfire", 0.2, 1.1),
            ("log", 0.2, 2.6),
        ],
    ),
    // yoldan çıkan araba
    corner(
        150.0,
        206.6,
        3.6,
        &[("wreck1", 0.4, 0.4), ("d_city_7", 3.6, 0.8)],
    ),
    // kuzeybatı gözcü kulesi
    corner(
        136.0,
        194.0,
        5.0,
        &[
            ("fire_tower", 0.0, 0.0),
            ("sandbags", -3.0, 1.6),
            ("sandbags", 3.2, 1.4),
            ("d_front_3", 1.8, 2.6),
            ("hq_flag", -2.0, -0.6),
            ("barrel", 2.4, -0.4),
        ],
    ),
    // eski çiftlik: ev, kuyu, odunluk ve çitli bostan (çit PENS'te)
    corner(
        229.0,
        313.0,
        8.5,
        &[
            ("house2", 1.6, -4.4),
            ("d_home_1", -4.2, -0.4),
            ("d_home_0", 0.4, 1.6),
            ("d_home_0", 2.7, 1.6),
            ("d_home_0", 5.0, 1.6),
            ("d_home_0", 5.0, 3.1),
            ("d_home_0", 2.7, 4.3),
            ("train_dummy", 2.7, 3.0),
            ("d_home_5", -5.4, -3.4),
            ("log", -6.8, -2.9),
            ("log", -6.7, -3.3),
            ("d_home_2", -2.6, -2.2),
            ("d_home_4", 7.4, -1.6),
        ],
    ),
    // çayırdaki tek meşe ve altındaki bank
    corner(
        206.0,
        292.0,
        4.5,
        &[
            ("oak0", 0.0, -1.4),
            ("d_home_3", 0.0, 0.2),
            ("d_forest_5", -1.9, 0.3),
            ("d_forest_5", 1.9, 0.4),
        ],
    ),
    // yolcu ateşi: kavşakta dinlenme yeri
    corner(
        172.0,
        228.0,
        5.0,
        &[
            ("l_forest_1", -0.4, -1.4),
            ("hq_sign", 4.2, 0.4),
            ("barrel", -4.0, 0.6),
        ],
    ),
    // adsız askerin mezarı
    corner(
        170.0,
        212.0,
        3.0,
        &[
            ("d_front_7", 0.0, 0.0),
            ("flower_poppy", -0.9, 0.5),
            ("flower_poppy", 0.8, 0.6),
            ("flower_poppy", 0.1, 1.0),
            ("flower_poppy", -0.4, -0.5),
            ("rock_small1", 1.6, -0.3),
        ],
    ),
    // fırtınada devrilen iki ağaç: kütük kendi dibinin yanında yatar
    corner(
        135.0,
        246.0,
        4.0,
        &[
            ("stump", -2.6, -0.5),
            ("d_forest_1", -1.0, -0.6),
            ("stump", 2.8, 1.2),
            ("log", 1.4, 1.1),
            ("mushrooms0", -1.0, 0.3),
            ("mushrooms1", 1.2, 1.7),
        ],
    ),
    // yıkık duvar
    corner(106.8, 264.0, 0.0, &[]),
    corner(
        119.0,
        262.0,
        4.0,
        &[
            ("wall_x", 0.6, -1.6),
            ("rock_small1", -3.2, -0.8),
            ("d_forest_6", 3.8, -0.6),
            ("d_forest_4", 2.2, 0.8),
            ("d_burnt_4", -1.4, 1.2),
        ],
    ),
    // nehir kıyısında çekilmiş sandal
    corner(
        160.0,
        263.0,
        2.6,
        &[
            ("d_bswamp_1", 0.0, 0.8),
            ("d_bswamp_2", -1.8, -0.2),
            ("rain_barrel", 1.8, -0.4),
        ],
    ),
    // yayladaki telsiz direği
    corner(
        243.0,
        210.0,
        5.0,
        &[
            ("hq_radio_mast", 0.0, 0.0),
            ("radar_dish", 3.2, 0.8),
            ("d_front_3", -2.6, 1.0),
            ("sandbags", 0.4, 3.0),
            ("barrel", -3.4, -0.2),
        ],
    ),
    // oduncunun yeri
    corner(
        195.0,
        314.0,
        5.5,
        &[
            ("d_home_5", 0.0, 0.0),
            ("stump", -2.4, -1.6),
            ("campfire", 2.2, -1.4),
            ("stump", 3.4, 0.6),
            ("stump", -3.6, 1.2),
            ("d_forest_2", 0.8, 3.0),
            ("log", -2.0, 1.5),
            ("log", -1.9, 1.9),
            ("log", -2.0, 2.3),
            ("tent_olive", 0.4, -3.4),
        ],
    ),
    // geyik iskeleti
    corner(
        214.0,
        200.0,
        3.0,
        &[
            ("d_burnt_2", 0.0, 0.0),
            ("grass1", 1.8, 0.8),
            ("rock_small2", -1.8, 0.4),
        ],
    ),
    // göl manzarası
    corner(
        238.0,
        247.0,
        3.6,
        &[
            ("d_home_3", -0.6, 0.0),
            ("d_home_6", 1.6, -0.4),
            ("d_forest_5", -2.4, 0.8),
        ],
    ),
    // yol ayrımları
    corner(170.6, 296.0, 0.0, &[("hq_sign", 0.0, 0.0)]),
    corner(186.6, 291.4, 0.0, &[("hq_sign", 0.0, 0.0)]),
    corner(127.6, 224.2, 0.0, &[("hq_sign", 0.0, 0.0)]),
    corner(208.6, 222.4, 0.0, &[("hq_sign", 0.0, 0.0)]),
    corner(214.2, 304.0, 0.0, &[("hq_sign", 0.0, 0.0)]),
    corner(121.6, 286.8, 0.0, &[("hq_sign", 0.0, 0.0)]),
];

/// Çizimin gövdesi: türü ve çarpışması (karo)
fn body(name: &str) -> (Kind, Shape) {
    let rect = |w: f32, h: f32| Shape::Rect(w * TILE, h * TILE);
    let ring = |r: f32| Shape::Circle(r * TILE);
    match name {
        n if n.starts_with("oak") || n.starts_with("pine") || n == "willow" => {
            (Kind::Tree, ring(0.3))
        }
        n if n.starts_with("birch") || n.starts_with("dead") => (Kind::Tree, ring(0.21)),
        "moss_tree" => (Kind::Tree, ring(0.3)),
        "bush0" | "bush1" | "bush2" | "bush3" | "bush4" => (Kind::Bush, Shape::None),
        "rock_big0" | "rock_big1" => (Kind::Rock, ring(0.8)),
        "campfire" => (Kind::Fire, ring(0.4)),
        "l_forest_1" => (Kind::Fire, rect(1.3, 0.8)),
        "med_tent" => (Kind::Prop, rect(1.1, 0.8)),
        "tent_patched" | "tent_olive" => (Kind::Prop, rect(1.1, 0.8)),
        "med_station" => (Kind::Prop, rect(0.4, 0.25)),
        "sandbags" => (Kind::Prop, rect(0.9, 0.3)),
        "bed" | "d_front_5" => (Kind::Prop, rect(0.6, 0.3)),
        "kennel" => (Kind::Prop, rect(0.55, 0.4)),
        "fence_wood" => (Kind::Prop, rect(1.1, 0.15)),
        "fence_side" => (Kind::Prop, rect(0.12, 0.95)),
        "gas_station" => (Kind::Building, rect(1.9, 1.1)),
        "house2" => (Kind::Building, rect(3.6, 1.6)),
        "fuel_pump" => (Kind::Prop, rect(0.3, 0.25)),
        "wreck0" => (Kind::Prop, rect(1.3, 0.6)),
        "wreck1" => (Kind::Prop, rect(2.4, 0.9)),
        "barricade" => (Kind::Prop, rect(0.8, 0.25)),
        "swamp_shack" => (Kind::Building, rect(1.8, 0.9)),
        "mystery_tree" => (Kind::Deco, ring(0.7)),
        "watchtower" => (Kind::Building, rect(1.0, 0.7)),
        "fire_tower" => (Kind::Building, rect(1.4, 0.8)),
        "cave_mouth" => (Kind::Building, rect(2.0, 1.0)),
        "hq_radio_mast" => (Kind::Prop, rect(0.6, 0.4)),
        "wall_x" => (Kind::Prop, rect(2.4, 0.4)),
        "d_home_1" => (Kind::Prop, ring(0.55)),
        "log" | "d_forest_1" => (Kind::Prop, rect(0.7, 0.2)),
        "d_bswamp_1" => (Kind::Prop, rect(0.8, 0.35)),
        "d_home_3" => (Kind::Prop, rect(0.6, 0.2)),
        "barrel" | "barrel_tox" | "d_bswamp_5" | "rain_barrel" | "d_home_2" | "radar_dish"
        | "d_front_3" | "d_city_7" | "d_bswamp_3" => (Kind::Prop, ring(0.32)),
        "hq_sign" | "hq_flag" | "d_home_6" | "d_bswamp_2" | "train_dummy" | "stump"
        | "d_forest_2" | "d_home_5" | "d_forest_6" | "d_burnt_4" | "d_front_7" => {
            (Kind::Prop, ring(0.16))
        }
        _ => (Kind::Deco, Shape::None),
    }
}

/// Noktaların arasından yumuşak geçen eğri; `W` son sayı yarı endir
fn curve(at: &[(f32, f32, f32)]) -> Vec<(f32, f32, f32)> {
    let mut out = Vec::new();
    let p = |i: isize| at[i.clamp(0, at.len() as isize - 1) as usize];
    for i in 0..at.len() as isize - 1 {
        let (a, b, c, d) = (p(i - 1), p(i), p(i + 1), p(i + 2));
        let n = ((c.0 - b.0).hyp(c.1 - b.1) / 0.8).ceil().max(1.0) as i32;
        for k in 0..n {
            let t = k as f32 / n as f32;
            let f = |a: f32, b: f32, c: f32, d: f32| {
                0.5 * (2.0 * b
                    + (c - a) * t
                    + (2.0 * a - 5.0 * b + 4.0 * c - d) * t * t
                    + (3.0 * b - a - 3.0 * c + d) * t * t * t)
            };
            out.push((
                f(a.0, b.0, c.0, d.0),
                f(a.1, b.1, c.1, d.1),
                b.2 + (c.2 - b.2) * t,
            ));
        }
    }
    out.push(at[at.len() - 1]);
    out
}

/// Akarsu parçaları, 8 karoluk kutulara dağıtılmış: su sorgusu yalnız yakındakilere bakar
struct Beds {
    parts: Vec<[f32; 6]>,
    cells: Vec<Vec<u16>>,
}
const CELL: f32 = 8.0;
const CELLS: usize = SIDE / 8;
fn beds() -> &'static Beds {
    static BEDS: OnceLock<Beds> = OnceLock::new();
    BEDS.get_or_init(|| {
        let mut b = Beds {
            parts: Vec::new(),
            cells: vec![Vec::new(); CELLS * CELLS],
        };
        for s in STREAMS {
            for w in curve(s).windows(2) {
                let (p, q) = (w[0], w[1]);
                let i = b.parts.len() as u16;
                b.parts.push([p.0, p.1, p.2, q.0, q.1, q.2]);
                let pad = 5.0 + p.2.max(q.2);
                let cell =
                    |v: f32, o: f32| (((v - o) / CELL).floor().max(0.0) as usize).min(CELLS - 1);
                for cy in cell(p.1.min(q.1) - pad, FOREST.1)..=cell(p.1.max(q.1) + pad, FOREST.1) {
                    for cx in
                        cell(p.0.min(q.0) - pad, FOREST.0)..=cell(p.0.max(q.0) + pad, FOREST.0)
                    {
                        b.cells[cy * CELLS + cx].push(i);
                    }
                }
            }
        }
        b
    })
}

pub fn inside(x: f32, y: f32) -> bool {
    let (tx, ty) = (x / TILE - FOREST.0, y / TILE - FOREST.1);
    tx >= 0.0 && ty >= 0.0 && tx < FOREST.2 && ty < FOREST.2
}

/// Akarsuyun derinliği (piksel; içeride kıyıya uzaklık, karada eksi, uzakta büyük eksi) ve akıntının yönü
pub fn stream(seed: u64, x: f32, y: f32) -> (f32, f32, f32) {
    if !inside(x, y) {
        return (-1.0e6, 0.0, 0.0);
    }
    let (tx, ty) = (x / TILE, y / TILE);
    let b = beds();
    let near =
        &b.cells[((ty - FOREST.1) / CELL) as usize * CELLS + ((tx - FOREST.0) / CELL) as usize];
    let (mut depth, mut run) = (-1.0e6f32, (0.0, 0.0));
    for &i in near {
        let [ax, ay, aw, bx, by, bw] = b.parts[i as usize];
        let (dx, dy) = (bx - ax, by - ay);
        let t = (((tx - ax) * dx + (ty - ay) * dy) / (dx * dx + dy * dy).max(1e-4)).clamp(0.0, 1.0);
        let d = (aw + (bw - aw) * t - (tx - ax - dx * t).hyp(ty - ay - dy * t)) * TILE;
        if d > depth {
            let l = dx.hyp(dy).max(1e-3);
            (depth, run) = (d, (dx / l, dy / l));
        }
    }
    if depth < -400.0 {
        return (depth, 0.0, 0.0);
    }
    depth += (value_noise(seed ^ 0x6A4E, x / 150.0, y / 150.0) - 0.5) * 64.0
        + (value_noise(seed ^ 0x6A4F, x / 52.0, y / 52.0) - 0.5) * 22.0;
    (depth, run.0, run.1)
}

/// Köprüye uzaklık (piksel): üstünde eksi
pub fn bridge(x: f32, y: f32) -> f32 {
    BRIDGES
        .iter()
        .map(|b| ((x / TILE - b.0).abs() - b.2).max((y / TILE - b.1).abs() - b.3) * TILE)
        .fold(1.0e6, f32::min)
}

/// Kenardaki sık ormanın içi artıdır (piksel): oyuncu ve yaratıklar oradan geri itilir
pub fn rim(seed: u64, x: f32, y: f32) -> f32 {
    if !inside(x, y) {
        return -1.0e6;
    }
    let (tx, ty) = (x / TILE - FOREST.0, y / TILE - FOREST.1);
    let edge = tx.min(ty).min(FOREST.2 - tx).min(FOREST.2 - ty);
    if edge > RIM + 5.0 {
        return (RIM - edge) * TILE;
    }
    let wave = (value_noise(seed ^ 0x51D, x / 620.0, y / 620.0) - 0.5) * 7.0
        + (value_noise(seed ^ 0x51E, x / 210.0, y / 210.0) - 0.5) * 2.4;
    (RIM + wave - edge).max(3.0 - edge) * TILE
}

/// Karonun kuralı: nehrin güneyi sakin, kuzeyi sert; kaynağın çevresi bataklıktır
pub fn zone(tx: f32, ty: f32) -> Zone {
    if ((tx - 126.0) / 22.0).hyp((ty - 316.0) / 15.0) < 1.0 {
        return Zone::Swamp;
    }
    if ty < 259.0 {
        Zone::DeepForest
    } else {
        Zone::Forest
    }
}

fn grove(seed: u64, tx: f32, ty: f32) -> Grove {
    let wx = tx + (value_noise(seed ^ 0x6101, tx / 13.0, ty / 13.0) - 0.5) * 16.0;
    let wy = ty + (value_noise(seed ^ 0x6102, tx / 13.0, ty / 13.0) - 0.5) * 16.0;
    let mut best = (f32::MAX, Oak);
    for &(x, y, g) in GROVES {
        let d = (x - wx).hyp(y - wy);
        if d < best.0 {
            best = (d, g);
        }
    }
    best.1
}

/// Verilen yere en yakın yolun, oraya varan son parçası (piksel; ilk nokta uzak uç): kervan oradan gelir
pub fn lane(x: f32, y: f32, length: f32) -> Vec<(f32, f32)> {
    let mut best: (f32, Vec<(f32, f32)>) = (f32::MAX, Vec::new());
    for r in ROADS.iter().filter(|r| r.half > 1.0) {
        let at: Vec<(f32, f32, f32)> = r.at.iter().map(|p| (p.0, p.1, 0.0)).collect();
        let line: Vec<(f32, f32)> = curve(&at)
            .iter()
            .map(|p| (p.0 * TILE, p.1 * TILE))
            .collect();
        let far = |p: &(f32, f32)| (p.0 - x).hyp(p.1 - y);
        let Some(i) = (0..line.len()).min_by(|&a, &b| far(&line[a]).total_cmp(&far(&line[b])))
        else {
            continue;
        };
        if far(&line[i]) < best.0 {
            // yolun uzun kalan yanından gelinir
            let mut way: Vec<(f32, f32)> = if i * 2 > line.len() {
                line[..=i].iter().rev().copied().collect()
            } else {
                line[i..].to_vec()
            };
            let mut left = length;
            let n = way
                .windows(2)
                .take_while(|w| {
                    left -= (w[1].0 - w[0].0).hyp(w[1].1 - w[0].1);
                    left > 0.0
                })
                .count();
            way.truncate(n + 1);
            way.reverse();
            best = (far(&line[i]), way);
        }
    }
    best.1
}

/// Bölgeyi kurar: zemin, köprüler, köşeler, kenar ormanı, korular ve yer bitkileri
pub fn place(w: &mut World) {
    let seed = w.seed;
    let mut rng = Rng::new(seed ^ 0xF0_4E57);
    let far = 9.0f32;
    // yola uzaklık (karo): yolun kenarı 0, üstü eksi
    let mut trail = vec![far; SIDE * SIDE];
    for r in ROADS {
        let at: Vec<(f32, f32, f32)> = r.at.iter().map(|p| (p.0, p.1, r.half)).collect();
        for (x, y, half) in curve(&at) {
            let (cx, cy) = (x - FOREST.0, y - FOREST.1);
            for j in (cy - 7.0).max(0.0) as usize..=((cy + 7.0) as usize).min(SIDE - 1) {
                for i in (cx - 7.0).max(0.0) as usize..=((cx + 7.0) as usize).min(SIDE - 1) {
                    let d = (i as f32 + 0.5 - cx).hyp(j as f32 + 0.5 - cy) - half;
                    trail[j * SIDE + i] = trail[j * SIDE + i].min(d);
                }
            }
        }
    }
    let trail_at = |x: f32, y: f32| {
        let (i, j) = ((x - FOREST.0) as usize, (y - FOREST.1) as usize);
        if i < SIDE && j < SIDE {
            trail[j * SIDE + i]
        } else {
            far
        }
    };
    // ---- zemin
    for j in 0..SIDE {
        for i in 0..SIDE {
            let (tx, ty) = (FOREST.0 + i as f32, FOREST.1 + j as f32);
            let (x, y) = ((tx + 0.5) * TILE, (ty + 0.5) * TILE);
            let camp = (x - CAMP.0).hyp(y - CAMP.1) / TILE;
            let g = grove(seed, tx, ty);
            let n = fbm(seed ^ 0x9A0D, tx / 7.0, ty / 7.0);
            let worn = (value_noise(seed ^ 0x77A, tx / 4.0, ty / 4.0) - 0.5) * 1.1;
            let bare = CORNERS.iter().any(|c| {
                c.clear > 5.9
                    && (tx + 0.5 - c.at.0).hyp((ty + 0.5 - c.at.1) * 1.25) < c.clear * 0.52 + worn
            });
            let bare = bare
                || YARDS.iter().any(|y| {
                    ((tx + 0.5 - y.0) / (y.2 + worn)).hyp((ty + 0.5 - y.1) / (y.3 + worn)) < 1.0
                });
            let m = if camp < 6.4 + worn || bare || trail[j * SIDE + i] < worn * 0.55 {
                ground::R_PATH
            } else if rim(seed, x, y) > -0.6 * TILE || n > 1.0 - g.shade() * 0.86 {
                ground::R_ALT
            } else {
                ground::R_MAIN
            };
            w.ground[ty as usize * crate::world::MAP_TILES + tx as usize] = m;
        }
    }
    // ---- köprüler ve köşeler
    for &(x, y, hw, hh) in BRIDGES {
        w.push(
            if hw > hh {
                "bridge_across"
            } else {
                "bridge_along"
            },
            Kind::Prop,
            x * TILE,
            y * TILE,
            Shape::None,
            0.0,
            0.0,
        );
    }
    for c in CORNERS {
        for &(name, dx, dy) in c.parts {
            let (kind, shape) = body(name);
            w.push(
                name,
                kind,
                (c.at.0 + dx) * TILE,
                (c.at.1 + dy) * TILE,
                shape,
                0.0,
                dx + dy,
            );
        }
    }
    for p in PENS {
        let (fence, side) = (body("fence_wood"), body("fence_side"));
        for k in 0..p.wide {
            let x = p.at.0 + (k as f32 + 0.5) * FENCE.0;
            w.push(
                "fence_wood",
                fence.0,
                x * TILE,
                p.at.1 * TILE,
                fence.1,
                0.0,
                0.0,
            );
            if k != p.gate {
                w.push(
                    "fence_wood",
                    fence.0,
                    x * TILE,
                    (p.at.1 + p.deep as f32 * FENCE.1) * TILE,
                    fence.1,
                    0.0,
                    0.0,
                );
            }
        }
        for k in 0..p.deep {
            for x in [p.at.0 - 0.03, p.at.0 + p.wide as f32 * FENCE.0 + 0.03] {
                w.push(
                    "fence_side",
                    side.0,
                    x * TILE,
                    (p.at.1 + (k as f32 + 0.5) * FENCE.1 - 0.06) * TILE,
                    side.1,
                    0.0,
                    0.0,
                );
            }
        }
    }
    // çağrılan aracın durağı benzinliğin önü
    let gas = crate::world::landmark("gas").pos();
    w.vehicle_spawns
        .push((1, gas.0 + 1.5 * TILE, gas.1 + 5.4 * TILE, 0.0));
    // boş mu: su, köprü başı, köşe, kamp ve göl kıyısı
    let open = |w: &World, tx: f32, ty: f32, shore: f32, corner: f32| {
        let (x, y) = (tx * TILE, ty * TILE);
        w.water(x, y) < -shore * TILE
            && bridge(x, y) > shore * TILE
            && (x - CAMP.0).hyp(y - CAMP.1) > (13.6 + corner) * TILE
            // güneydeki ağacın tepesi avluyu örtmesin
            && PENS.iter().all(|p| !((-1.4 - corner..p.wide as f32 * FENCE.0 + 1.4 + corner).contains(&(tx - p.at.0)) && (-0.6..p.deep as f32 * FENCE.1 + 3.4 + corner).contains(&(ty - p.at.1))))
            && YARDS.iter().all(|r| ((tx - r.0) / (r.2 + 1.0)).hyp((ty - r.1 - 1.8) / (r.3 + 2.4)) > corner)
            && CORNERS.iter().all(|c| (tx - c.at.0).hyp((ty - c.at.1 - 0.9) * 1.05) > c.clear * corner)
    };
    // ana yolların kenarında fenerler
    for (k, r) in ROADS.iter().enumerate().take(5) {
        let at: Vec<(f32, f32, f32)> = r.at.iter().map(|p| (p.0, p.1, 0.0)).collect();
        let line = curve(&at);
        let mut left = 6.0;
        for q in line.windows(2) {
            let (dx, dy) = (q[1].0 - q[0].0, q[1].1 - q[0].1);
            let d = dx.hyp(dy).max(0.01);
            left -= d;
            if left > 0.0 {
                continue;
            }
            left = 12.0;
            let side = if rng.chance(0.5) { 1.0 } else { -1.0 };
            let (x, y) = (
                q[0].0 - dy / d * side * (r.half + 0.9),
                q[0].1 + dx / d * side * (r.half + 0.9),
            );
            if open(w, x, y, 1.0, 0.8) && (k != 1 && k != 2 || rng.chance(0.35)) {
                w.push(
                    "d_home_6",
                    Kind::Prop,
                    x * TILE,
                    y * TILE,
                    Shape::Circle(0.16 * TILE),
                    0.0,
                    x,
                );
            }
        }
    }
    // ---- ağaçlar, çalılar, kayalar
    let mut trunks: Vec<(f32, f32, Grove)> = Vec::new();
    let step = 1.75;
    let n = (FOREST.2 / step) as i32;
    for gy in 0..n {
        for gx in 0..n {
            let (tx, ty) = (
                FOREST.0 + (gx as f32 + rng.range(0.12, 0.88)) * step,
                FOREST.1 + (gy as f32 + rng.range(0.12, 0.88)) * step,
            );
            let (x, y) = (tx * TILE, ty * TILE);
            let (roll, pick, phase) = (
                rng.f32(),
                rng.next_u32(),
                rng.range(0.0, std::f32::consts::TAU),
            );
            let deep = rim(seed, x, y) / TILE;
            let g = grove(seed, tx, ty);
            let (thick, list) = g.trees();
            let one = |l: &[&'static str]| l[pick as usize % l.len()];
            if deep > -0.4 {
                if w.water(x, y) > -1.2 * TILE {
                    continue;
                }
                // kenar ormanı: dışarısı görünmez; önde çalı ve kaya vardır
                if deep < 0.5 && roll < 0.3 {
                    w.push(
                        one(&[
                            "bush2",
                            "bush3",
                            "d_forest_4",
                            "rock_big0",
                            "rock_big1",
                            "bush4",
                        ]),
                        Kind::Prop,
                        x,
                        y,
                        Shape::None,
                        0.0,
                        phase,
                    );
                } else {
                    let wall: &[&str] = if matches!(g, Pine | High) || ty < 262.0 {
                        &["pine2", "pine0", "pine2", "pine1"]
                    } else {
                        &["oak0", "pine2", "oak1", "oak0", "pine0"]
                    };
                    // arkada kalan ağaca ulaşılmaz: gövdesi çarpışmaz
                    w.push(
                        one(wall),
                        if deep < 1.0 { Kind::Tree } else { Kind::Prop },
                        x,
                        y,
                        if deep < 1.0 {
                            Shape::Circle(0.3 * TILE)
                        } else {
                            Shape::None
                        },
                        0.0,
                        phase,
                    );
                }
                continue;
            }
            // tepesi yolun üstüne binen ağaç yolu saklar
            if trail_at(tx, ty) < 1.1 || trail_at(tx, ty - 2.4) < 0.1 || !open(w, tx, ty, 1.3, 1.0)
            {
                continue;
            }
            // ağaçlar öbek öbek durur; aralarında açıklıklar kalır
            let clump = fbm(seed ^ 0xC1, tx / 9.0, ty / 9.0);
            // geniş tepeli ağaçların arası en az üç, dar çamların iki buçuk karo: koruda da zemin, zombi ve oyuncu görünür
            let spot = if matches!(g, Pine | High) {
                (gx + gy) % 2 == 0
            } else {
                gx % 2 == 0 && (gy + gx / 2) % 2 == 0
            };
            let dense = if spot {
                thick * 1.2 * ((clump - 0.33) / 0.24).clamp(0.05, 1.0)
            } else {
                0.0
            };
            let (name, kind) = if roll < dense {
                (one(list), Kind::Tree)
            } else if roll < dense + 0.05 {
                (
                    one(if matches!(g, Pine | Old | Mire) {
                        &["bush2", "bush2", "d_forest_4"]
                    } else {
                        &["bush3", "bush4", "d_forest_4"]
                    }),
                    Kind::Bush,
                )
            } else if roll < dense + if g == High { 0.17 } else { 0.072 } {
                (one(&["rock_big0", "rock_big1"]), Kind::Rock)
            } else {
                continue;
            };
            if kind == Kind::Tree {
                trunks.push((tx, ty, g));
            }
            w.push(name, kind, x, y, body(name).1, 0.0, phase);
        }
    }
    // ---- devrilen ağaçlar: kütük yalnız sık koruda, dibinin yanında yatar; iki devrik ağacın arası en az on bir karodur
    let mut fallen: Vec<(f32, f32)> = Vec::new();
    for &(bx, by, g) in &trunks {
        let (roll, side, phase) = (
            rng.f32(),
            if rng.chance(0.5) { 1.0 } else { -1.0 },
            rng.range(0.0, std::f32::consts::TAU),
        );
        let wet = matches!(g, Old | Mire);
        // parlayan mantar ağacın dibinde biter
        if wet && roll < 0.2 {
            w.push(
                "d_bswamp_0",
                Kind::Deco,
                (bx + side * 0.9) * TILE,
                (by + 0.35) * TILE,
                Shape::None,
                0.0,
                phase,
            );
        }
        if matches!(g, Meadow | Farm | High)
            || roll < 0.4
            || fallen.iter().any(|f| (f.0 - bx).hyp(f.1 - by) < 11.0)
        {
            continue;
        }
        let (sx, sy) = (bx + side * 1.9, by + 1.5);
        let (lx, ly) = (sx + side * 1.45, sy + 0.1);
        let near = |x: f32, y: f32| {
            trunks
                .iter()
                .map(|t| (t.0 - x).hyp(t.1 - y))
                .fold(f32::MAX, f32::min)
        };
        let crowd = trunks
            .iter()
            .filter(|t| (t.0 - sx).hyp(t.1 - sy) < 6.0)
            .count();
        if crowd < 3
            || near(sx, sy) < 1.3
            || near(lx, ly) < 1.3
            || trail_at(sx, sy) < 1.4
            || trail_at(lx, ly) < 1.8
            || !open(w, lx, ly, 1.6, 1.05)
            || !open(w, sx, sy, 1.6, 1.05)
        {
            continue;
        }
        fallen.push((lx, ly));
        let trunk = if wet { "d_forest_1" } else { "log" };
        for (name, x, y) in [
            ("stump", sx, sy),
            (trunk, lx, ly),
            (
                if wet { "mushrooms0" } else { "grass1" },
                lx + side * 0.3,
                ly + 0.6,
            ),
        ] {
            let (kind, shape) = body(name);
            w.push(name, kind, x * TILE, y * TILE, shape, 0.0, phase);
        }
    }
    // şelalenin iki yanındaki kayalık sırt
    for &(ax, ay, bx, by) in &[
        (225.6f32, 233.0f32, 235.0f32, 230.0f32),
        (235.0, 230.0, 243.0, 225.0),
        (213.2, 233.4, 210.4, 229.4),
    ] {
        let n = ((bx - ax).hyp(by - ay) / 1.5) as i32 + 1;
        for k in 0..n {
            let t = k as f32 / n as f32;
            let (x, y) = (
                (ax + (bx - ax) * t) * TILE,
                (ay + (by - ay) * t + rng.range(-0.3, 0.3)) * TILE,
            );
            if trail_at(x / TILE, y / TILE) > 0.6 {
                w.push(
                    ["rock_big0", "rock_big1"][k as usize % 2],
                    Kind::Rock,
                    x,
                    y,
                    Shape::Circle(0.8 * TILE),
                    0.0,
                    0.0,
                );
            }
        }
    }
    // ---- yer bitkileri
    let step = 0.92;
    let n = (FOREST.2 / step) as i32;
    for gy in 0..n {
        for gx in 0..n {
            let (tx, ty) = (
                FOREST.0 + (gx as f32 + rng.f32()) * step,
                FOREST.1 + (gy as f32 + rng.f32()) * step,
            );
            let (x, y) = (tx * TILE, ty * TILE);
            let (roll, pick, phase) = (
                rng.f32(),
                rng.next_u32(),
                rng.range(0.0, std::f32::consts::TAU),
            );
            let t = trail_at(tx, ty);
            if rim(seed, x, y) > 0.3 * TILE || t < 0.25 || (x - CAMP.0).hyp(y - CAMP.1) < 7.6 * TILE
            {
                continue;
            }
            let depth = w.water(x, y) / TILE;
            if depth > -0.5
                || bridge(x, y) < 0.8 * TILE
                || CORNERS
                    .iter()
                    .any(|c| (tx - c.at.0).hyp(ty - c.at.1) < c.clear * 0.55)
            {
                continue;
            }
            // bitki eşyanın üstünde, çadırın altında ve çitin içinde bitmez
            if YARDS
                .iter()
                .any(|r| ((tx - r.0) / (r.2 + 0.3)).hyp((ty - r.1) / (r.3 + 0.3)) < 1.0)
                || PENS.iter().any(|p| {
                    (-0.4..p.wide as f32 * FENCE.0 + 0.4).contains(&(tx - p.at.0))
                        && (-0.3..p.deep as f32 * FENCE.1 + 0.6).contains(&(ty - p.at.1))
                })
                || CORNERS
                    .iter()
                    .filter(|c| (tx - c.at.0).abs() < 13.0 && (ty - c.at.1).abs() < 11.0)
                    .any(|c| {
                        c.parts
                            .iter()
                            .any(|q| (tx - c.at.0 - q.1).hyp((ty - c.at.1 - q.2) * 1.3) < 1.1)
                    })
            {
                continue;
            }
            let g = grove(seed, tx, ty);
            // çiçekler türüne göre kendi tarlasında açar
            let field = fbm(seed ^ 0xF10, tx / 6.5, ty / 6.5);
            let kind = (value_noise(seed ^ 0xF11, tx / 17.0, ty / 17.0) * 4.99) as usize;
            let rich = match g {
                Meadow => 0.44,
                Farm => 0.54,
                Birch => 0.58,
                Oak => 0.64,
                _ => 9.0,
            };
            if field > rich && roll < 0.62 {
                w.push(
                    [
                        "flower_daisy",
                        "flower_poppy",
                        "flower_corn",
                        "flower_butter",
                        "flower_lavender",
                    ][kind],
                    Kind::Deco,
                    x,
                    y,
                    Shape::None,
                    0.0,
                    phase,
                );
                continue;
            }
            let (much, list) = g.floor();
            let tuft = value_noise(seed ^ 0xF12, tx / 3.2, ty / 3.2);
            if roll < much * (0.25 + tuft * 1.1) * if t < 0.9 { 0.6 } else { 1.0 } {
                let name = list[pick as usize % list.len()];
                w.push(name, body(name).0, x, y, body(name).1, 0.0, phase);
            }
        }
    }
    // akarsu kıyısı: saz öbekleri ve taşlar
    for s in STREAMS {
        for (cx, cy, half) in curve(s) {
            for _ in 0..3 {
                let (x, y) = (
                    (cx + rng.range(-1.0, 1.0) * (half + 1.4)) * TILE,
                    (cy + rng.range(-1.0, 1.0) * (half + 1.4)) * TILE,
                );
                let (d, k, phase) = (
                    w.water(x, y),
                    rng.f32(),
                    rng.range(0.0, std::f32::consts::TAU),
                );
                if bridge(x, y) < 0.7 * TILE {
                    continue;
                }
                let clump = value_noise(seed ^ 0xF13, x / 190.0, y / 190.0);
                if (-16.0..14.0).contains(&d) && clump > 0.52 {
                    w.push(
                        ["reeds", "reeds0", "reeds1"][(k * 2.99) as usize],
                        Kind::Deco,
                        x,
                        y,
                        Shape::None,
                        0.0,
                        phase,
                    );
                } else if (-34.0..6.0).contains(&d) && k < 0.45 {
                    w.push(
                        ["rock_small1", "rock_small2", "rock_small2"][(k * 6.6) as usize],
                        Kind::Deco,
                        x,
                        y,
                        Shape::None,
                        0.0,
                        phase,
                    );
                }
            }
        }
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    /// Dört köprü de dünyanın son hâlinde yerinde durur ve üstünden yürünür
    #[test]
    fn bridges_stand_over_the_water() {
        let w = World::generate(20_261_017);
        for &(x, y, hw, hh) in BRIDGES {
            let name = if hw > hh {
                "bridge_across"
            } else {
                "bridge_along"
            };
            assert!(
                w.statics
                    .iter()
                    .any(|s| s.sprite == crate::world::sprite(name)
                        && (s.x - x * TILE).hyp(s.y - y * TILE) < 1.0),
                "{x} {y}"
            );
            assert!(
                w.water(x * TILE, y * TILE) > 0.0,
                "köprünün altı kuru: {x} {y}"
            );
        }
    }
}
