//! Balıkçılık: at, bekle, çek, yor, çıkar. Hangi balığın geldiğini ve boyunu ısırık anında bu katman belirler;
//! ekran yalnız mücadeleyi gösterir (oyun sunucuya taşınınca aynı kural orada işler).

use crate::game::{m, Event, Game, Input};
use crate::nature::{Sky, Weather};
use crate::progress::Progress;
use crate::rng::Rng;
use crate::Hyp;
use serde::{Deserialize, Serialize};
use serde_json::{json, Value};

// belirme koşulları: mevsim, saat, hava (0 = her zaman)
const SPRING: u8 = 1;
const SUMMER: u8 = 2;
const AUTUMN: u8 = 4;
const WINTER: u8 = 8;
const DAYTIME: u8 = 1;
const TWILIGHT: u8 = 2;
const NIGHT: u8 = 4;
/// yalnız dolunay gecesi
const FULL_MOON: u8 = 8;
const RAIN: u8 = 1;
const STORM: u8 = 2;
const FOG: u8 = 4;
const SNOW: u8 = 8;

/// Balık türü. [water] bölgenin sırasıdır (areas::AREAS); her suda altı tür yaşar.
pub struct Fish {
    pub name: &'static str,
    pub water: u8,
    /// 0 yaygın … 4 efsane
    pub rarity: u8,
    /// en küçük ve en büyük (gram)
    pub grams: (u32, u32),
    pub season: u8,
    pub hour: u8,
    pub weather: u8,
    /// sevdiği yem
    pub bait: u8,
}

macro_rules! fish {
    ($n:expr, $w:expr, $r:expr, $lo:expr, $hi:expr, $s:expr, $h:expr, $a:expr, $b:expr) => {
        Fish {
            name: $n,
            water: $w,
            rarity: $r,
            grams: ($lo, $hi),
            season: $s,
            hour: $h,
            weather: $a,
            bait: $b,
        }
    };
}

pub const FISH: &[Fish] = &[
    // Ayna Gölü (Başlangıç Ormanı)
    fish!("Gümüş Sazan", 0, 0, 400, 2600, 0, 0, 0, 0),
    fish!(
        "Kızılkanat",
        0,
        0,
        120,
        700,
        SPRING | SUMMER | AUTUMN,
        DAYTIME | TWILIGHT,
        0,
        1
    ),
    fish!("Gece Yayını", 0, 1, 1500, 9000, 0, NIGHT, 0, 4),
    fish!(
        "Altın Alabalık",
        0,
        2,
        500,
        3200,
        SPRING | AUTUMN,
        TWILIGHT,
        0,
        3
    ),
    fish!("Buz Turnası", 0, 3, 2000, 11000, WINTER, 0, 0, 5),
    fish!("Ay Sazanı", 0, 4, 3000, 14000, 0, FULL_MOON, 0, 6),
    // Park Göleti (Yıkık Şehir)
    fish!("Beton Kayası", 1, 0, 90, 480, 0, 0, 0, 0),
    fish!("Süs Koisi", 1, 1, 600, 4200, 0, DAYTIME, 0, 2),
    fish!("Kanal Kefali", 1, 0, 300, 1900, 0, 0, 0, 1),
    fish!("Neon Tetra", 1, 2, 20, 120, 0, NIGHT, 0, 6),
    fish!("Yağmur Zıpkını", 1, 3, 900, 5200, 0, 0, RAIN | STORM, 5),
    fish!(
        "Metro Yılanbalığı",
        1,
        4,
        1800,
        8000,
        0,
        NIGHT,
        FOG | RAIN | SNOW,
        4
    ),
    // Kül Gölü (Yanık Orman)
    fish!("Kül Levreği", 2, 0, 200, 1300, 0, 0, 0, 1),
    fish!("Kömür Balığı", 2, 0, 150, 900, 0, 0, 0, 0),
    fish!("Köz Karnı", 2, 1, 400, 2400, SUMMER | AUTUMN, 0, 0, 3),
    fish!("Duman Vatozu", 2, 2, 1200, 6500, 0, TWILIGHT | NIGHT, 0, 4),
    fish!("Lav Mürenası", 2, 3, 2500, 10000, 0, NIGHT, 0, 4),
    fish!("Anka Alabalığı", 2, 4, 1800, 7200, 0, TWILIGHT, 0, 7),
    // Vaha (Çöl Otoyolu)
    fish!("Kum Dili", 3, 0, 150, 1100, 0, 0, 0, 0),
    fish!("Vaha Çiprası", 3, 0, 200, 1500, 0, DAYTIME, 0, 2),
    fish!("Bakır Pul", 3, 1, 500, 2600, 0, DAYTIME, 0, 5),
    fish!("Akrep Balığı", 3, 2, 300, 1800, 0, NIGHT, 0, 4),
    fish!("Serap Mercanı", 3, 3, 800, 4600, SUMMER, DAYTIME, 0, 5),
    fish!("Güneş Kralı", 3, 4, 2600, 12000, 0, DAYTIME, STORM, 7),
    // Kara Su (Kara Bataklık)
    fish!("Çamur Zıpzıpı", 4, 0, 60, 380, 0, 0, 0, 0),
    fish!("Yosun Sazanı", 4, 0, 500, 3400, 0, 0, 0, 2),
    fish!("Kurbağa Balığı", 4, 1, 700, 3800, SPRING | SUMMER, 0, 0, 3),
    fish!("Sis Kılıcı", 4, 2, 900, 5400, 0, 0, FOG, 5),
    fish!("Zehir Dikeni", 4, 3, 1100, 6200, 0, NIGHT, 0, 4),
    fish!("Batak Ejderi", 4, 4, 5000, 26000, 0, NIGHT, RAIN | FOG, 7),
    // Buz Koyu (Donmuş Liman)
    fish!("Donmuş Hamsi", 5, 0, 30, 160, 0, 0, 0, 0),
    fish!("Kutup Morinası", 5, 0, 900, 6000, 0, 0, 0, 1),
    fish!("Kar Pisisi", 5, 1, 400, 2800, 0, DAYTIME, 0, 4),
    fish!("Fener Balığı", 5, 2, 1400, 7600, 0, NIGHT, 0, 6),
    fish!("Tipi Orkinosu", 5, 3, 8000, 42000, 0, 0, SNOW, 5),
    fish!("Aurora Mersini", 5, 4, 9000, 48000, 0, NIGHT, 0, 7),
    // Krater Gölü (Cephe Hattı)
    fish!("Miğfer Balığı", 6, 0, 250, 1500, 0, 0, 0, 1),
    fish!("Kovan Zarganası", 6, 0, 120, 800, 0, 0, 0, 0),
    fish!("Siper Yayını", 6, 1, 1600, 9600, 0, TWILIGHT | NIGHT, 0, 4),
    fish!("Torpido Levreği", 6, 2, 1500, 8200, 0, DAYTIME, 0, 5),
    fish!(
        "Fırtına Yayını",
        6,
        3,
        4000,
        21000,
        0,
        0,
        STORM | RAIN | SNOW,
        4
    ),
    fish!("Nişancı Turnası", 6, 4, 5000, 24000, 0, TWILIGHT, 0, 7),
    // Kamp Göleti (kişisel üs)
    fish!("Bahçe Sazanı", 7, 0, 300, 1800, 0, 0, 0, 0),
    fish!("Japon Balığı", 7, 0, 40, 300, 0, DAYTIME, 0, 2),
    fish!("Nilüfer Levreği", 7, 1, 250, 1400, SPRING | SUMMER, 0, 0, 3),
    fish!("Fener Ciklet", 7, 2, 200, 1100, 0, NIGHT, 0, 6),
    fish!("Yaprak Alabalığı", 7, 3, 600, 3000, AUTUMN, 0, 0, 3),
    fish!("Köken Balığı", 7, 4, 2200, 9900, 0, NIGHT, 0, 7),
];

pub const RARITY: [&str; 5] = ["Yaygın", "Sıradışı", "Nadir", "Destansı", "Efsane"];
const WEIGHT: [f32; 5] = [100.0, 42.0, 15.0, 5.0, 1.4];
const PRICE: [f32; 5] = [6.0, 14.0, 34.0, 90.0, 260.0];
/// Tehlikeli bölgenin balığı daha değerlidir (LAKES sırası)
const WORTH: [f32; 8] = [1.0, 1.25, 1.6, 1.8, 2.0, 2.1, 2.1, 1.0];
/// Balığın direnci (çekiş ve yorulma)
const FIGHT: [f32; 5] = [0.55, 0.75, 1.0, 1.25, 1.55];

pub struct Rod {
    pub name: &'static str,
    /// misinanın dayanımı, sarma hızı, nadir balık şansı
    pub line: f32,
    pub reel: f32,
    pub luck: f32,
    pub gold: u32,
    pub parts: &'static [(&'static str, u32)],
}

pub const RODS: [Rod; 5] = [
    Rod {
        name: "Dal Olta",
        line: 1.0,
        reel: 1.0,
        luck: 0.0,
        gold: 0,
        parts: &[],
    },
    Rod {
        name: "Kamış Olta",
        line: 1.15,
        reel: 1.12,
        luck: 0.10,
        gold: 250,
        parts: &[("wood", 20), ("resin", 6)],
    },
    Rod {
        name: "Fiber Olta",
        line: 1.35,
        reel: 1.25,
        luck: 0.22,
        gold: 1200,
        parts: &[("cloth", 20), ("resin", 15)],
    },
    Rod {
        name: "Usta Oltası",
        line: 1.6,
        reel: 1.42,
        luck: 0.38,
        gold: 4500,
        parts: &[("scrap", 25), ("gear", 8)],
    },
    Rod {
        name: "Köken Oltası",
        line: 1.9,
        reel: 1.6,
        luck: 0.6,
        gold: 15000,
        parts: &[("dark_crystal", 10), ("titan_shard", 3)],
    },
];

pub struct Bait {
    pub name: &'static str,
    /// on tanesinin fiyatı (0: bedava ve bitmez)
    pub gold: u32,
    /// ısırığın çabukluğu ve nadir balık şansı
    pub speed: f32,
    pub luck: f32,
}

pub const BAITS: [Bait; 8] = [
    Bait {
        name: "Ekmek",
        gold: 0,
        speed: 1.0,
        luck: 0.0,
    },
    Bait {
        name: "Solucan",
        gold: 30,
        speed: 1.35,
        luck: 0.05,
    },
    Bait {
        name: "Mısır",
        gold: 40,
        speed: 1.25,
        luck: 0.10,
    },
    Bait {
        name: "Çekirge",
        gold: 70,
        speed: 1.4,
        luck: 0.15,
    },
    Bait {
        name: "Et Parçası",
        gold: 60,
        speed: 1.3,
        luck: 0.25,
    },
    Bait {
        name: "Parlak Kaşık",
        gold: 80,
        speed: 1.55,
        luck: 0.30,
    },
    Bait {
        name: "Ateşböceği",
        gold: 110,
        speed: 1.4,
        luck: 0.45,
    },
    Bait {
        name: "Köken Tozu",
        gold: 300,
        speed: 1.6,
        luck: 0.9,
    },
];

/// Yemeğin verdiği güç; aynı anda tek yemek etkisi olur
#[derive(Clone, Copy, PartialEq, Eq, Debug)]
#[repr(u8)]
pub enum Boost {
    Damage,
    Guard,
    Health,
    Speed,
    Regen,
    Crit,
    Xp,
    Gold,
    Luck,
}

pub struct Dish {
    pub name: &'static str,
    /// gereken: en az bu nadirlikte (tür belirtilmişse yalnız o tür) kaç balık
    pub rarity: u8,
    pub fish: Option<u8>,
    pub count: u8,
    pub boost: Boost,
    pub amount: f32,
}

const fn dish(
    name: &'static str,
    rarity: u8,
    fish: Option<u8>,
    count: u8,
    boost: Boost,
    amount: f32,
) -> Dish {
    Dish {
        name,
        rarity,
        fish,
        count,
        boost,
        amount,
    }
}

pub const DISHES: [Dish; 20] = [
    dish("Közde Balık", 0, None, 1, Boost::Regen, 0.25),
    dish("Balık Ekmek", 0, None, 2, Boost::Health, 0.06),
    dish("Kamp Çorbası", 0, None, 3, Boost::Regen, 0.5),
    dish("Tuzlu Şiş", 0, None, 3, Boost::Damage, 0.05),
    dish("Limonlu Izgara", 1, None, 1, Boost::Speed, 0.05),
    dish("Otlu Güveç", 1, None, 2, Boost::Guard, 0.06),
    dish("Baharatlı Fileto", 1, None, 2, Boost::Crit, 0.04),
    dish("Avcı Tavası", 1, None, 3, Boost::Xp, 0.10),
    dish("Tüccar Sofrası", 1, None, 3, Boost::Gold, 0.10),
    dish("Balıkçı Kahvaltısı", 1, None, 2, Boost::Luck, 0.20),
    dish("Altın Alabalık Buğulama", 2, Some(3), 1, Boost::Gold, 0.18),
    dish("Neon Suşi", 2, Some(9), 2, Boost::Crit, 0.07),
    dish("Dumanlı Vatoz", 2, None, 1, Boost::Guard, 0.10),
    dish("Akrep Sote", 2, None, 2, Boost::Damage, 0.10),
    dish("Fenerli Buyabes", 2, Some(33), 1, Boost::Luck, 0.40),
    dish("Buz Turnası Carpaccio", 3, Some(4), 1, Boost::Health, 0.15),
    dish("Fırtına Kebabı", 3, None, 1, Boost::Speed, 0.10),
    dish("Lavda Pişmiş Müren", 3, Some(16), 1, Boost::Damage, 0.15),
    dish("Usta Şefin Tabağı", 3, None, 2, Boost::Xp, 0.22),
    dish("Dolunay Ziyafeti", 4, None, 1, Boost::Health, 0.22),
];
/// Yemek etkisi (saniye)
pub const MEAL: f32 = 900.0;
/// Sepet kaç balık alır
pub const CREEL: usize = 24;
/// Sudan çıkan mektuplar (hikâye parçası; sırayla gelir)
pub const LETTERS: [&str; 6] = [
    "“Anneciğim, göl bu yaz da ayna gibi. Babam ağaçların köklerinin geceleri parladığını söylüyor, ben inanmadım. Sonra gördüm.”",
    "“Silas, ağı doğu kıyısına atma. Dipte ışık var. Balıklar o ışıktan kaçmıyor, ona gidiyor.”",
    "“Üçüncü gün. Kıyıya vuran balıklar hâlâ yüzüyor. Doktor Elena'ya bir kavanoz su yolladım.”",
    "“Gölün ortasındaki adacıkta tek bir meşe kaldı. Kökleri suya değmiyor. Belki bu yüzden sağlam.”",
    "“Sesi suyun altında duyuyorum. Bizi çağırmıyor, birbirine bizi anlatıyor.”",
    "“Bu mektubu bulan kişi: kampı ışıkla koruyamazsın. Kökün korktuğu şey soğuktur. Kışı bekle. — N.”",
];

/// Kayıttaki balıkçılık
#[derive(Clone, Debug, Default, Serialize, Deserialize)]
#[serde(default)]
pub struct FishBook {
    pub rod: u8,
    pub bait: u8,
    pub baits: [u16; 8],
    /// sepetteki balıklar (tür, gram)
    pub creel: Vec<(u8, u32)>,
    /// türe göre en iyi (gram) ve sayı
    pub best: Vec<u32>,
    pub caught: Vec<u32>,
    pub meal: u8,
    pub meal_t: f32,
    pub letters: u8,
    pub total_grams: u64,
}

impl FishBook {
    pub fn boost(&self, kind: Boost) -> f32 {
        match DISHES.get(self.meal as usize) {
            Some(d) if self.meal_t > 0.0 && d.boost == kind => d.amount,
            _ => 0.0,
        }
    }

    pub fn species(&self) -> usize {
        self.caught.iter().filter(|n| **n > 0).count()
    }

    /// Albüme yazar; ilk kez tutulduysa ve rekorsa bildirir
    fn record(&mut self, id: usize, grams: u32) -> (bool, bool) {
        self.best.resize(FISH.len(), 0);
        self.caught.resize(FISH.len(), 0);
        let first = self.caught[id] == 0;
        let record = !first && grams > self.best[id];
        self.caught[id] = self.caught[id].saturating_add(1);
        self.best[id] = self.best[id].max(grams);
        self.total_grams += grams as u64;
        (first, record)
    }

    fn bait_left(&self) -> bool {
        self.bait == 0 || self.baits[self.bait as usize % 8] > 0
    }
}

pub fn price(id: usize, grams: u32) -> u32 {
    let f = &FISH[id];
    let size = (grams - f.grams.0.min(grams)) as f32 / (f.grams.1 - f.grams.0).max(1) as f32;
    (PRICE[f.rarity as usize] * WORTH[f.water as usize] * (0.7 + 0.9 * size))
        .round()
        .max(1.0) as u32
}

#[derive(Clone, Copy, PartialEq, Eq, Debug, Default)]
#[repr(u8)]
pub enum Phase {
    #[default]
    Off,
    /// atmaya hazır: sağ çubuk geri çekilir
    Ready,
    Fly,
    Wait,
    /// şamandıra battı: şimdi çek
    Bite,
    Fight,
    /// elde: balık, çizme, mektup ya da sandık
    Show,
}

/// Elde tutulan şey
#[derive(Clone, Copy, PartialEq, Eq, Debug)]
pub enum Haul {
    Fish(u8, u32),
    Boot,
    Letter(u8),
    Chest(u32),
}

#[derive(Default)]
pub struct Fishing {
    pub phase: Phase,
    pub t: f32,
    pub x: f32,
    pub y: f32,
    from: (f32, f32),
    to: (f32, f32),
    pub power: f32,
    /// ısırığa ve sıradaki kandırmacaya kalan süre
    bite_in: f32,
    nibble_in: f32,
    /// şamandıranın titremesi (0-1)
    pub dip: f32,
    pub haul: Option<Haul>,
    pub first: bool,
    pub record: bool,
    pub perfect: bool,
    /// gerilim 0-1 (1'de kopar), balığın yorgunluğu 0-1, kıyıya kalan yol 0-1
    pub tension: f32,
    pub tired: f32,
    pub dist: f32,
    /// balığın kaçtığı yan (-1 sol, 1 sağ)
    pub side: f32,
    side_to: f32,
    side_in: f32,
    slack: f32,
    held: bool,
    hp: f32,
    cry: f32,
}

/// Ekrana giden kayıt uzunluğu
pub const RECORD: usize = 20;
/// Kıyıya bu kadar yakında olta atılır
const REACH: f32 = 170.0;
/// Bir gölde görünen balık gölgesi
pub const SHADOWS: usize = 7;

fn suits(f: &Fish, sky: &Sky) -> bool {
    let hour = if sky.sun >= 0.95 {
        DAYTIME
    } else if sky.sun > 0.02 {
        TWILIGHT
    } else if sky.moon > 0.93 {
        NIGHT | FULL_MOON
    } else {
        NIGHT
    };
    let air = match sky.weather {
        Weather::Rain => RAIN,
        Weather::Storm | Weather::Sandstorm => STORM,
        Weather::Fog => FOG,
        Weather::Snow | Weather::Blizzard => SNOW,
        _ => 0,
    };
    (f.season == 0 || f.season & (1 << sky.season) != 0)
        && (f.hour == 0 || f.hour & hour != 0)
        && (f.weather == 0 || f.weather & air != 0)
}

/// Bu suda şimdi gezen türler
pub fn swimming(water: usize, sky: &Sky) -> impl Iterator<Item = usize> + '_ {
    FISH.iter()
        .enumerate()
        .filter(move |(_, f)| f.water as usize == water && suits(f, sky))
        .map(|(i, _)| i)
}

fn roll(water: usize, sky: &Sky, luck: f32, bait: u8, rng: &mut Rng) -> Option<Haul> {
    let list: Vec<(usize, f32)> = swimming(water, sky)
        .map(|i| {
            let f = &FISH[i];
            // şans nadirleri çoğaltır, sevdiği yem türü iki buçuk kat çeker
            (
                i,
                WEIGHT[f.rarity as usize]
                    * (1.0 + luck * f.rarity as f32)
                    * if f.bait == bait { 2.5 } else { 1.0 },
            )
        })
        .collect();
    let mut left = rng.f32() * list.iter().map(|l| l.1).sum::<f32>();
    let id = list.iter().find(|l| {
        left -= l.1;
        left <= 0.0
    })?;
    let f = &FISH[id.0];
    // iri balık seyrektir
    let size = rng.f32().powf(1.9 - luck.min(0.8));
    Some(Haul::Fish(
        id.0 as u8,
        f.grams.0 + ((f.grams.1 - f.grams.0) as f32 * size) as u32,
    ))
}

impl Game {
    /// Suyun balık listesi: bölge
    fn water_area(&self) -> usize {
        crate::areas::area_at(self.player.x, self.player.y)
    }

    /// Oltayla ulaşılabilen su var mı (donmuş gölde buz deliği açılır)
    pub fn can_fish(&self) -> bool {
        let p = &self.player;
        if p.dead || p.vehicle.is_some() || self.passenger || p.knocked {
            return false;
        }
        let (x, y) = (p.x, p.y);
        self.world.water(x, y) > -40.0
            || (0..8).any(|i| {
                let a = i as f32 * std::f32::consts::FRAC_PI_4;
                self.world.water(x + a.cos() * REACH, y + a.sin() * REACH) > 12.0
            })
    }

    /// Gölün balık gölgeleri: gerçek saatten hesaplanır, herkes aynı yerde görür (x, y, açı, boy)
    pub fn shadows(&self, lake: usize) -> [(f32, f32, f32, f32); SHADOWS] {
        let l = &crate::world::LAKES[lake.min(crate::world::LAKES.len() - 1)];
        let t = (self.utc % 100_000.0) as f32;
        std::array::from_fn(|i| {
            let k = i as f32;
            let at = |t: f32| {
                let a = t * (0.05 + 0.011 * k) * if i % 2 == 0 { 1.0 } else { -1.0 } + k * 2.4;
                let r = 0.38 + 0.3 * (t * 0.037 + k * 1.7).sin().abs();
                let w = crate::world::TILE;
                (
                    (l.x + a.cos() * r * l.rx) * w + (t * 0.31 + k).sin() * 26.0,
                    (l.y + a.sin() * r * l.ry) * w + (t * 0.43 + k * 2.0).cos() * 18.0,
                )
            };
            let (x, y) = at(t);
            let (nx, ny) = at(t + 0.25);
            (
                x,
                y,
                (ny - y).atan2(nx - x),
                0.7 + 0.13 * (k * 1.9).sin().abs() * k.min(4.0),
            )
        })
    }

    fn fish_event(&mut self, k: &'static str) {
        let (x, y) = (self.fishing.x, self.fishing.y);
        self.events.push(Event::Fish { k, x, y });
        // olta mantarı küçük, kaçan ya da çekilen balık büyük halka açar
        match k {
            "cast" => {}
            "splash" => self.water.hit(x, y, 16.0, 7.0),
            _ => self.water.hit(x, y, 22.0, 5.0),
        }
    }

    fn stop_fishing(&mut self) {
        self.fishing = Fishing::default();
        self.fish_event("stop");
    }

    pub(crate) fn update_meal(&mut self, dt: f32) {
        let b = &mut self.progress.fish;
        b.meal_t = (b.meal_t - dt).max(0.0);
    }

    /// Balık tutarken oyuncu yerinde durur; sağ çubuk atar ve sarar, sol çubuk balığa karşı yönlendirir
    pub(crate) fn update_fishing(&mut self, dt: f32, input: Input) -> bool {
        if self.fishing.phase == Phase::Off {
            return false;
        }
        let steer = input.move_x.hyp(input.move_y);
        let calm = matches!(self.fishing.phase, Phase::Ready | Phase::Wait | Phase::Show);
        if self.player.hp < self.fishing.hp - 0.5
            || self.player.dead
            || self.player.knocked
            || (calm && steer > 0.35 && !input.attacking)
        {
            self.stop_fishing();
            return false;
        }
        self.player.moving = false;
        self.fishing.hp = self.player.hp;
        let touch = input.attacking && !self.fishing.held;
        let release = !input.attacking && self.fishing.held;
        self.fishing.held = input.attacking;
        self.fishing.t += dt;
        let rod = &RODS[self.progress.fish.rod as usize % RODS.len()];
        match self.fishing.phase {
            Phase::Off => {}
            Phase::Ready => {
                let pull = input.atk_x.hyp(input.atk_y).min(1.0);
                if input.attacking && pull > 0.15 {
                    // sapan gibi: geri çekilen yönün tersine atılır
                    self.fishing.power = pull;
                    self.fishing.to = (-input.atk_x / pull, -input.atk_y / pull);
                    self.player.dir = crate::game::dir_from_vec(-input.atk_x, -input.atk_y);
                } else if release && self.fishing.power > 0.25 {
                    let (dx, dy) = self.fishing.to;
                    let d = 90.0 + 380.0 * self.fishing.power;
                    let p = &self.player;
                    self.fishing.from = (p.x + dx * 40.0, p.y + dy * 24.0 - 70.0);
                    self.fishing.to = (p.x + dx * d, p.y + dy * d * 0.85);
                    self.fishing.phase = Phase::Fly;
                    self.fishing.t = 0.0;
                    self.fish_event("cast");
                } else if !input.attacking {
                    self.fishing.power = 0.0;
                }
            }
            Phase::Fly => {
                let k = (self.fishing.t / 0.55).min(1.0);
                let f = &mut self.fishing;
                f.x = f.from.0 + (f.to.0 - f.from.0) * k;
                f.y = f.from.1 + (f.to.1 - f.from.1) * k - (k * std::f32::consts::PI).sin() * 90.0;
                if k >= 1.0 {
                    if self.world.water(f.x, f.y) < 14.0 {
                        f.phase = Phase::Ready;
                        f.power = 0.0;
                        self.fish_event("land");
                    } else {
                        self.wait_for_bite();
                    }
                }
            }
            Phase::Wait => {
                self.fishing.dip = (self.fishing.dip - dt * 3.0).max(0.0);
                self.fishing.bite_in -= dt;
                self.fishing.nibble_in -= dt;
                if touch {
                    if self.fishing.dip > 0.1 {
                        // kandırmacaya çekildi: balık ürker
                        self.fishing.bite_in += 3.5;
                        self.fishing.nibble_in += 2.0;
                        self.fish_event("early");
                    } else {
                        self.fishing.phase = Phase::Ready;
                        self.fishing.power = 0.0;
                        self.fish_event("back");
                    }
                } else if self.fishing.bite_in <= 0.0 {
                    self.fishing.phase = Phase::Bite;
                    self.fishing.t = 0.0;
                    self.fishing.dip = 1.0;
                    self.fish_event("bite");
                } else if self.fishing.nibble_in <= 0.0 && self.fishing.bite_in > 0.8 {
                    self.fishing.dip = 0.45;
                    self.fishing.nibble_in = self.rng.range(1.3, 3.2);
                    self.fish_event("nibble");
                }
            }
            Phase::Bite => {
                if touch {
                    self.hook();
                } else if self.fishing.t > 0.7 {
                    self.fish_event("miss");
                    self.use_bait();
                    self.wait_for_bite();
                }
            }
            Phase::Fight => self.fight(dt, input, rod),
            Phase::Show => {
                if self.fishing.t > 0.8 && touch || self.fishing.t > 4.5 {
                    self.fishing.phase = Phase::Ready;
                    self.fishing.power = 0.0;
                    self.fishing.haul = None;
                }
            }
        }
        true
    }

    fn wait_for_bite(&mut self) {
        let (fx, fy) = (self.fishing.x, self.fishing.y);
        let bait = &BAITS[self.progress.fish.bait as usize % BAITS.len()];
        let near = (0..crate::world::LAKES.len())
            .flat_map(|l| self.shadows(l))
            .any(|s| (s.0 - fx).hyp(s.1 - fy) < 110.0);
        let rain = 1.0 + 0.5 * self.sky.wet;
        let luck = 1.0 + self.progress.fish.boost(Boost::Luck);
        let wait =
            self.rng.range(4.0, 9.0) / (bait.speed * rain * luck) * if near { 0.45 } else { 1.0 };
        let f = &mut self.fishing;
        f.phase = Phase::Wait;
        f.t = 0.0;
        f.dip = 0.0;
        f.bite_in = wait.max(1.2);
        f.nibble_in = wait * 0.4;
        self.fish_event("splash");
    }

    fn use_bait(&mut self) {
        let b = &mut self.progress.fish;
        let i = b.bait as usize % BAITS.len();
        if i > 0 {
            b.baits[i] = b.baits[i].saturating_sub(1);
            if b.baits[i] == 0 {
                b.bait = 0;
            }
        }
    }

    /// Isırık tutuldu: ne geldiği burada belirlenir
    fn hook(&mut self) {
        let area = self.water_area();
        let (rod, bait) = (
            self.progress.fish.rod as usize % RODS.len(),
            self.progress.fish.bait,
        );
        let luck = RODS[rod].luck
            + BAITS[bait as usize % BAITS.len()].luck
            + self.progress.fish.boost(Boost::Luck)
            + self.progress.camp.fish_luck();
        self.use_bait();
        let r = self.rng.f32();
        let letters = self.progress.fish.letters as usize;
        let haul = if r < 0.035 {
            Some(Haul::Boot)
        } else if r < 0.055 && letters < LETTERS.len() {
            Some(Haul::Letter(letters as u8))
        } else if r < 0.075 {
            Some(Haul::Chest(
                40 + self.rng.below(60) + self.progress.level * 6,
            ))
        } else {
            None
        };
        let haul = haul
            .or_else(|| roll(area, &self.sky, luck, bait, &mut self.rng))
            .unwrap_or(Haul::Boot);
        let f = &mut self.fishing;
        f.perfect = f.t < 0.28;
        f.phase = Phase::Fight;
        f.t = 0.0;
        f.haul = Some(haul);
        f.tension = 0.45;
        f.tired = if f.perfect { 0.3 } else { 0.0 };
        f.dist = 1.0;
        f.side = 0.0;
        f.side_to = 0.0;
        f.side_in = 0.6;
        f.slack = 0.0;
        f.cry = 0.0;
        let perfect = f.perfect;
        self.fish_event(if perfect { "perfect" } else { "hook" });
    }

    fn fight(&mut self, dt: f32, input: Input, rod: &Rod) {
        let strength = match self.fishing.haul {
            Some(Haul::Fish(id, grams)) => {
                let f = &FISH[id as usize];
                FIGHT[f.rarity as usize]
                    * (0.85
                        + 0.35 * (grams - f.grams.0) as f32 / (f.grams.1 - f.grams.0).max(1) as f32)
            }
            _ => 0.35,
        };
        let turn = self.rng.f32();
        let pause = self.rng.range(0.7, 1.7);
        let f = &mut self.fishing;
        let live = strength * (1.0 - 0.75 * f.tired);
        f.side_in -= dt;
        if f.side_in <= 0.0 {
            f.side_to = if turn < 0.2 {
                0.0
            } else if f.side_to > 0.0 {
                -1.0
            } else {
                1.0
            };
            f.side_in = pause;
        }
        f.side += (f.side_to - f.side) * (dt * 5.0).min(1.0);
        // sol çubuk balığın tersine itilince gerilim azalır, aynı yöne itilince artar
        let help = (-input.move_x * f.side).clamp(-1.0, 1.0);
        let run = live * f.side.abs() * (1.0 - help) * 0.55;
        let pull = if input.attacking {
            0.62 + run
        } else {
            run * 0.45 - 0.62
        };
        f.tension = (f.tension + pull * dt / rod.line).clamp(0.0, 1.05);
        let green = (0.3..=0.8).contains(&f.tension);
        if green {
            f.tired = (f.tired + dt * (0.16 + 0.10 * help.max(0.0)) / strength.max(0.3)).min(1.0);
        }
        let speed = if input.attacking {
            (0.13 + 0.16 * f.tired) * rod.reel / (0.6 + 0.5 * strength)
        } else {
            -0.05 * live
        };
        f.dist = (f.dist - speed * dt).min(1.15);
        f.slack = if f.tension < 0.06 { f.slack + dt } else { 0.0 };
        // şamandıra balıkla kıyıya gelir
        let shore = (self.player.x, self.player.y);
        let k = (f.dist.clamp(0.0, 1.0) * 0.82 + 0.18).min(1.0);
        let (ax, ay) = (f.to.0 - shore.0, f.to.1 - shore.1);
        let len = ax.hyp(ay).max(1.0);
        f.x = shore.0 + ax * k - ay / len * f.side * 46.0 * k;
        f.y = shore.1 + ay * k + ax / len * f.side * 46.0 * k;
        f.cry -= dt;
        let warn = f.tension > 0.84 && f.cry <= 0.0;
        if warn {
            f.cry = 0.35;
        }
        let (snap, lost, landed) = (f.tension >= 1.0, f.slack > 1.6, f.dist <= 0.0);
        if landed {
            self.land();
        } else if snap || lost {
            self.fishing.phase = Phase::Ready;
            self.fishing.power = 0.0;
            self.fishing.haul = None;
            self.fish_event(if snap { "snap" } else { "lost" });
        } else if warn {
            self.fish_event("strain");
        }
    }

    fn land(&mut self) {
        let Some(haul) = self.fishing.haul else {
            return;
        };
        let (mut first, mut record) = (false, false);
        let kind = match haul {
            Haul::Fish(id, grams) => {
                (first, record) = self.progress.fish.record(id as usize, grams);
                let done = self.progress.quest_event(crate::data::QuestKind::Fish, 1);
                self.quests_done(done);
                // sepet doluysa en ucuzu göle geri döner
                let creel = &mut self.progress.fish.creel;
                creel.push((id, grams));
                if creel.len() > CREEL {
                    let low = (0..creel.len())
                        .min_by_key(|&i| price(creel[i].0 as usize, creel[i].1))
                        .unwrap_or(0);
                    creel.remove(low);
                }
                let rarity = FISH[id as usize].rarity as u32;
                let (px, py) = (self.player.x, self.player.y);
                self.give_xp(
                    px,
                    py,
                    (6 + 14 * rarity + if first { 30 * (rarity + 1) } else { 0 })
                        + self.progress.level / 2,
                );
                "fish"
            }
            Haul::Boot => "boot",
            Haul::Letter(_) => {
                self.progress.fish.letters += 1;
                "letter"
            }
            Haul::Chest(gold) => {
                self.earn_gold(gold);
                "chest"
            }
        };
        let f = &mut self.fishing;
        f.phase = Phase::Show;
        f.t = 0.0;
        f.first = first;
        f.record = record;
        f.x = self.player.x;
        f.y = self.player.y;
        self.fish_event(kind);
    }

    /// Ekran kaydı: evre, süre, şamandıra, güç, titreme, gerilim, yorgunluk, yol, yan, tür, gram, ilk, rekor, kusursuz, tür (0 balık 1 çizme 2 mektup 3 sandık), atış yönü
    pub fn fishing_record(&self) -> [f32; RECORD] {
        let f = &self.fishing;
        let (kind, id, value) = match f.haul {
            Some(Haul::Fish(id, g)) => (0.0, id as f32, g as f32),
            Some(Haul::Boot) => (1.0, 0.0, 0.0),
            Some(Haul::Letter(n)) => (2.0, n as f32, 0.0),
            Some(Haul::Chest(g)) => (3.0, 0.0, g as f32),
            None => (-1.0, 0.0, 0.0),
        };
        let flag = |b: bool| if b { 1.0 } else { 0.0 };
        [
            f.phase as u8 as f32,
            f.t,
            f.x,
            f.y,
            f.power,
            f.dip,
            f.tension,
            f.tired,
            f.dist,
            f.side,
            id,
            value,
            flag(f.first),
            flag(f.record),
            flag(f.perfect),
            kind,
            f.to.0,
            f.to.1,
            flag(self.can_fish()),
            self.progress.fish.rod as f32,
        ]
    }

    /// Balık penceresi: sepet, olta ve yem, mutfak, albüm
    pub(crate) fn fishing_json(&self) -> Value {
        let b = &self.progress.fish;
        let area = self.water_area();
        let now: Vec<usize> = swimming(area, &self.sky).collect();
        let part = |id: &str| crate::data::item_index(id).map_or(0, |i| self.progress.inv.count(i));
        json!({
            "nadya": self.near_npc(crate::story::N_ANGLER),
            "fire": self.near_fire(),
            "gold": self.progress.gold,
            "rod": b.rod, "bait": b.bait, "species": b.species(), "total": b.total_grams, "letters": b.letters,
            "meal": if b.meal_t > 0.0 { DISHES[b.meal as usize % DISHES.len()].name } else { "" }, "meal_t": b.meal_t,
            "room": CREEL,
            "creel": b.creel.iter().map(|&(id, g)| json!({ "id": id, "name": FISH[id as usize].name, "rarity": FISH[id as usize].rarity, "g": g, "price": price(id as usize, g) })).collect::<Vec<_>>(),
            "rods": RODS.iter().map(|r| json!({ "name": r.name, "gold": r.gold, "line": r.line, "reel": r.reel, "luck": r.luck,
                "parts": r.parts.iter().map(|(id, n)| json!({ "id": id, "n": n, "have": part(id) })).collect::<Vec<_>>() })).collect::<Vec<_>>(),
            "baits": BAITS.iter().enumerate().map(|(i, x)| json!({ "name": x.name, "gold": x.gold, "speed": x.speed, "luck": x.luck, "n": b.baits[i] })).collect::<Vec<_>>(),
            "dishes": DISHES.iter().map(|d| json!({ "name": d.name, "rarity": d.rarity, "fish": d.fish.map_or("", |f| FISH[f as usize].name), "count": d.count,
                "boost": d.boost as u8, "amount": d.amount, "have": self.dish_fish(d).len() })).collect::<Vec<_>>(),
            "album": FISH.iter().enumerate().map(|(i, f)| json!({ "id": i, "name": f.name, "area": crate::areas::AREAS[f.water as usize].name, "rarity": f.rarity,
                "min": f.grams.0, "max": f.grams.1, "n": b.caught.get(i).copied().unwrap_or(0), "best": b.best.get(i).copied().unwrap_or(0),
                "season": f.season, "hour": f.hour, "weather": f.weather, "bait": BAITS[f.bait as usize].name, "now": now.contains(&i) })).collect::<Vec<_>>(),
        })
    }

    /// Yemeğe gidecek balıklar: uyanların en ucuzları
    fn dish_fish(&self, d: &Dish) -> Vec<usize> {
        let c = &self.progress.fish.creel;
        let mut fit: Vec<usize> = (0..c.len())
            .filter(|&i| {
                d.fish
                    .map_or(FISH[c[i].0 as usize].rarity >= d.rarity, |f| f == c[i].0)
            })
            .collect();
        fit.sort_by_key(|&i| price(c[i].0 as usize, c[i].1));
        fit.truncate(d.count as usize);
        fit
    }

    fn near_fire(&self) -> bool {
        self.world.fire_near(self.player.x, self.player.y, m(4.0))
    }

    pub(crate) fn fishing_command(&mut self, v: &Value) -> Result<String, String> {
        let n = v["n"].as_u64().unwrap_or(0) as usize;
        match v["do"].as_str().unwrap_or("") {
            "start" => {
                if !self.can_fish() {
                    return Err("Suya Yaklaş".into());
                }
                if !self.progress.fish.bait_left() {
                    self.progress.fish.bait = 0;
                }
                self.fishing = Fishing {
                    phase: Phase::Ready,
                    hp: self.player.hp,
                    x: self.player.x,
                    y: self.player.y,
                    ..Default::default()
                };
                Ok(String::new())
            }
            "stop" => {
                self.stop_fishing();
                Ok(String::new())
            }
            "bait" => {
                let b = &mut self.progress.fish;
                if n >= BAITS.len() || n > 0 && b.baits[n] == 0 {
                    return Err("Bu yemden kalmadı".into());
                }
                b.bait = n as u8;
                Ok(format!("{} takıldı", BAITS[n].name))
            }
            "buy" => {
                let bait = BAITS
                    .get(n)
                    .filter(|b| b.gold > 0)
                    .ok_or("Bu yem satılmıyor")?;
                self.need_nadya()?;
                let cost = self.buy_price(bait.gold);
                self.pay(cost)?;
                let b = &mut self.progress.fish;
                b.baits[n] = b.baits[n].saturating_add(10);
                b.bait = n as u8;
                Ok(format!("10 {} alındı", bait.name))
            }
            "rod" => {
                self.need_nadya()?;
                let next = self.progress.fish.rod as usize + 1;
                let rod = RODS.get(next).ok_or("Oltan zaten en iyisi")?;
                for (id, need) in rod.parts {
                    if crate::data::item_index(id)
                        .is_none_or(|i| self.progress.inv.count(i) < *need)
                    {
                        return Err("Malzemen eksik".into());
                    }
                }
                self.pay(rod.gold)?;
                for (id, need) in rod.parts {
                    if let Some(i) = crate::data::item_index(id) {
                        self.progress.inv.remove(i, *need);
                    }
                }
                self.progress.fish.rod = next as u8;
                Ok(format!("{} senin", rod.name))
            }
            "sell" => {
                self.need_nadya()?;
                // n: sepetteki sıra; yoksa hepsi
                let c = &mut self.progress.fish.creel;
                let sold: Vec<(u8, u32)> = match v["n"].as_u64() {
                    Some(i) if (i as usize) < c.len() => vec![c.remove(i as usize)],
                    Some(_) => Vec::new(),
                    None => std::mem::take(c),
                };
                if sold.is_empty() {
                    return Err("Sepetin boş".into());
                }
                let gold = sold
                    .iter()
                    .map(|&(id, g)| price(id as usize, g))
                    .sum::<u32>();
                self.earn_gold(gold);
                Ok(format!("+{gold} altın"))
            }
            "free" => {
                let c = &mut self.progress.fish.creel;
                if n >= c.len() {
                    return Err("Balık bulunamadı".into());
                }
                let (id, _) = c.remove(n);
                Ok(format!("{} suya döndü", FISH[id as usize].name))
            }
            "cook" => {
                let d = DISHES.get(n).ok_or("Böyle bir yemek yok")?;
                if !self.near_fire() {
                    return Err("Ateşe Yaklaş".into());
                }
                let mut used = self.dish_fish(d);
                if used.len() < d.count as usize {
                    return Err("Balığın yetmiyor".into());
                }
                used.sort_unstable();
                for i in used.into_iter().rev() {
                    self.progress.fish.creel.remove(i);
                }
                self.progress.fish.meal = n as u8;
                self.progress.fish.meal_t = self.progress.camp.meal_time();
                self.player.hp = self.player.hp.min(self.progress.max_hp());
                let done = self.progress.quest_event(crate::data::QuestKind::Cook, 1);
                self.quests_done(done);
                Ok(format!("{} yendi", d.name))
            }
            _ => Err("Bilinmeyen işlem".into()),
        }
    }

    fn need_nadya(&self) -> Result<(), String> {
        if self.near_npc(crate::story::N_ANGLER) {
            Ok(())
        } else {
            Err("Balıkçı Nadya'nın Yanında Olmalısın".into())
        }
    }

    fn pay(&mut self, gold: u32) -> Result<(), String> {
        if self.progress.gold < gold {
            return Err("Yetersiz altın".into());
        }
        self.progress.gold -= gold;
        Ok(())
    }
}

/// Yemeğin savaş güçleri (progress::rpg::bonus çağırır)
pub(crate) fn meal_bonus(p: &Progress, b: &mut crate::rpg::Bonus) {
    let f = &p.fish;
    if f.meal_t <= 0.0 {
        return;
    }
    let k = p.camp.meal_power();
    b.dmg_pct += f.boost(Boost::Damage) * k;
    b.dmg_taken += f.boost(Boost::Guard) * k;
    b.hp_pct += f.boost(Boost::Health) * k;
    b.speed += f.boost(Boost::Speed) * k;
    b.regen += f.boost(Boost::Regen) * k;
    b.crit += f.boost(Boost::Crit) * k;
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn every_water_always_has_a_fish() {
        for water in 0..8 {
            assert_eq!(FISH.iter().filter(|f| f.water as usize == water).count(), 6);
            for hour in 0..4000 {
                let sky = crate::nature::sky(1.8e9 + hour as f64 * 1711.0, water);
                assert!(swimming(water, &sky).next().is_some());
            }
        }
    }

    #[test]
    fn every_area_has_its_water() {
        let g = Game::new(7, Progress::default(), 1);
        for (area, l) in crate::world::LAKES.iter().enumerate() {
            let (x, y) = (l.x * crate::world::TILE, l.y * crate::world::TILE);
            assert_eq!(crate::areas::area_at(x, y), area, "{}", l.name);
            assert!(
                g.world.water(x, y + 0.45 * l.ry * crate::world::TILE) > 20.0,
                "{}",
                l.name
            );
        }
    }

    #[test]
    fn every_fish_can_appear() {
        let mut seen = vec![false; FISH.len()];
        for step in 0..60_000 {
            let utc = 1.8e9 + step as f64 * 431.0;
            for water in 0..8 {
                for i in swimming(water, &crate::nature::sky(utc, water)) {
                    seen[i] = true;
                }
            }
        }
        let missing: Vec<&str> = FISH
            .iter()
            .zip(&seen)
            .filter(|(_, s)| !**s)
            .map(|(f, _)| f.name)
            .collect();
        assert!(missing.is_empty(), "{missing:?}");
    }

    /// Kıyıdaki oyuncu at, bekle, çek, yor, çıkar: gerilimi yeşilde tutan herkes balığı çıkarır
    #[test]
    fn a_steady_hand_lands_the_fish() {
        let mut g = Game::new(7, Progress::default(), 1);
        g.set_clock(1.8e9, 0.0, 0.0);
        let l = &crate::world::LAKES[0];
        let (cx, cy) = (l.x * crate::world::TILE, l.y * crate::world::TILE);
        // güney kıyısı
        let mut y = cy;
        while g.world.water(cx, y) > 0.0 {
            y += 8.0;
        }
        (g.player.x, g.player.y) = (cx, y + 20.0);
        g.player.god = true;
        g.zombies.clear();
        assert!(g.can_fish());
        assert!(g.fishing_command(&json!({ "do": "start" })).is_ok());
        let mut landed = 0;
        for _ in 0..60 * 400 {
            let f = &g.fishing;
            let mut i = Input::default();
            match f.phase {
                Phase::Off => {
                    let _ = g.fishing_command(&json!({ "do": "start" }));
                }
                Phase::Ready if f.power < 0.5 => (i.atk_y, i.attacking) = (0.7, true),
                Phase::Bite => i.attacking = f.t > 0.15,
                Phase::Fight => {
                    i.attacking = f.tension < 0.6;
                    i.move_x = -f.side;
                }
                _ => {}
            }
            let before = g.fishing.phase;
            g.zombies.clear();
            g.step(1.0 / 60.0, i);
            if before == Phase::Fight && g.fishing.phase == Phase::Show {
                landed += 1;
            }
        }
        assert!(landed >= 8, "tutulan: {landed}");
        assert!(!g.progress.fish.creel.is_empty());
    }

    /// Bedellerin hepsi bugün oyunda bulunan eşyadan oluşur: kalkan malzeme isteyen hiçbir şey yapılamaz
    #[test]
    fn every_price_can_be_paid() {
        let mut bad = Vec::new();
        let mut check = |name: &str, id: &str| {
            if crate::data::item_index(id).is_none() || !crate::data::item_in_game(id) {
                bad.push(format!("{name}: {id}"));
            }
        };
        RODS.iter()
            .for_each(|r| r.parts.iter().for_each(|p| check(r.name, p.0)));
        crate::camp::BUILDS
            .iter()
            .for_each(|b| b.cost.iter().for_each(|p| check(b.name, p.0)));
        crate::data::RECIPES
            .iter()
            .for_each(|r| r.inputs.iter().for_each(|p| check(r.out, p.0)));
        crate::data::VEHICLE_BUILDS
            .iter()
            .for_each(|v| v.2.iter().for_each(|p| check(v.1, p.0)));
        assert!(bad.is_empty(), "{bad:?}");
    }

    /// Bir saatlik balık, aynı seviyede bir saatlik avın yarısı ile bir buçuk katı arasında kazandırır
    #[test]
    fn an_hour_at_the_lake_pays_like_an_hour_of_hunting() {
        for (water, rod, hunt) in [
            (0usize, 0u8, 1300.0),
            (2, 1, 2500.0),
            (4, 3, 3500.0),
            (5, 4, 5500.0),
        ] {
            let (mut gold, mut landed) = (0, 0);
            for seed in 0..6u64 {
                let mut g = Game::new(
                    seed,
                    Progress {
                        level: 50,
                        ..Default::default()
                    },
                    1,
                );
                g.progress.fish.rod = rod;
                g.progress.fish.baits = [500; 8];
                g.progress.fish.bait = rod;
                g.set_clock(1.8e9 + seed as f64 * 5000.0, 0.0, 0.0);
                let l = &crate::world::LAKES[water];
                let (cx, mut y) = (l.x * crate::world::TILE, l.y * crate::world::TILE);
                while g.world.water(cx, y) > 0.0 {
                    y += 8.0;
                }
                (g.player.x, g.player.y) = (cx, y + 20.0);
                g.player.god = true;
                for _ in 0..30 * 600 {
                    let f = &g.fishing;
                    let mut i = Input::default();
                    match f.phase {
                        Phase::Off => {
                            let _ = g.fishing_command(&json!({ "do": "start" }));
                        }
                        Phase::Ready if f.power < 0.5 => (i.atk_y, i.attacking) = (0.7, true),
                        Phase::Bite => i.attacking = f.t > 0.15,
                        Phase::Fight => {
                            i.attacking = f.tension < 0.6;
                            i.move_x = -f.side;
                        }
                        _ => {}
                    }
                    g.zombies.clear();
                    g.step(1.0 / 30.0, i);
                    let c = std::mem::take(&mut g.progress.fish.creel);
                    landed += c.len();
                    gold += c.iter().map(|&(id, w)| price(id as usize, w)).sum::<u32>();
                }
            }
            let net = gold as f32 - landed as f32 * BAITS[rod as usize].gold as f32 / 10.0;
            println!("SV göl {water} olta {rod}: saatte {net} altın, {landed} balık (av {hunt})");
            assert!(
                (0.5..1.5).contains(&(net / hunt)),
                "göl {water}, olta {rod}: saatte {net} altın, av {hunt}"
            );
        }
    }
}
