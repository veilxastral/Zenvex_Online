//! V2 dünyası: orman + şehir, bölgeler, zemin malzemeleri, statik nesneler, çarpışma, doğuş noktaları.
use crate::bases::{base_defs, BASE_HALF};
use crate::data::ZKind;
use crate::rng::{fbm, value_noise, Rng};
#[allow(unused_imports)]
use crate::Hyp;

pub const TILE: f32 = 64.0;
/// V8: harita iki eksende 2 kat (alan 4 kat): eski harita sol üst çeyrekte aynı koordinatlarda kalır.
/// V11: doğu ve güney kenara 180 karoluk Cephe Hattı şeridi eklendi (üsler orada; yalnız Büyücü Aldric ile girilir)
pub const MAP_TILES: usize = 900;
/// V8-V10 haritası (ana dünya; karantina duvarıyla çevrili)
pub const WORLD_TILES: usize = 720;
pub const WORLD_PX: f32 = TILE * WORLD_TILES as f32;
/// V8 öncesi harita kenarı (eski kayıtlar bu karede geçerli)
pub const OLD_TILES: usize = 360;
pub const MAP_PX: f32 = TILE * MAP_TILES as f32;

// ---- zemin malzemeleri (assetgen/textures.py sırası)
pub mod ground {
    pub const GRASS: u8 = 0;
    pub const DARK_GRASS: u8 = 1;
    pub const DRY_GRASS: u8 = 2;
    pub const DIRT: u8 = 3;
    pub const GRAVEL: u8 = 4;
    pub const ASPHALT: u8 = 5;
    pub const SIDEWALK: u8 = 6;
    pub const CONCRETE: u8 = 7;
    pub const MUD: u8 = 8;
    // V8 bölge dokuları (art/v8u)
    pub const SNOW_DOCK: u8 = 9;
    pub const ASH: u8 = 10;
    pub const DESERT_ROAD: u8 = 11;
    pub const SWAMP: u8 = 12;
    pub const BASE_DIRT: u8 = 13;
    /// V13 bulunulan bölgenin dokuları (ışınlanınca Kotlin yenilerini yükler): ana, ikinci, yol, sınır ötesi boşluk
    pub const R_MAIN: u8 = 14;
    pub const R_ALT: u8 = 15;
    pub const R_PATH: u8 = 16;
    pub const R_VOID: u8 = 17;
    pub const BASE_COUNT: usize = 14;
    pub const COUNT: usize = 18;
    /// kendi rengini taşıyan (bölge tonu uygulanmayan) dokular
    pub fn own_color(m: u8) -> bool {
        m >= SNOW_DOCK
    }
}

/// Kotlin bu isimleri sprite atlasındaki görsellerle eşler. Sıra değişmemeli.
pub const STATIC_NAMES: &[&str] = &[
    "oak0",
    "oak1",
    "oak2",
    "pine0",
    "pine1",
    "pine2",
    "birch0",
    "birch1",
    "dead0",
    "dead1", // 0-10
    "bush0",
    "bush1",
    "bush2",
    "bush3",
    "bush4", // 11-15
    "rock_big0",
    "rock_big1",
    "rock_big2",
    "rock_small1",
    "rock_small2", // 16-21
    "stump",
    "log",
    "grass0",
    "grass1",
    "grass2",
    "grass3", // 22-27
    "flower_daisy",
    "flower_poppy",
    "flower_corn",
    "flower_butter",
    "flower_lavender", // 28-32
    "mushrooms0",
    "mushrooms1",
    // 33-36
    "house0",
    "house1",
    "house2",
    "apartment0",
    "apartment1",
    "shop0",
    "shop1",
    "police",
    "gas", // 37-45
    "wall_x",
    "wall_z",
    "gate",
    "tower",
    "lamp",
    "wreck0",
    "wreck1",
    "chest_wood",
    "chest_mil",
    "barrel",
    "barrel_tox", // 46-56
    "campfire",
    "tent",
    "stall",
    "sandbags",
    "fence",
    "trash",
    // 57-64
    "quest_board",
    "med_station",
    "kennel",
    "fuel_pump",
    "barricade",
    // 65-72 (V6 kamp nesneleri)
    "med_tent",
    "mystery_tree",
    "gas_station", // 73-75 (V7 piksel yer işaretleri)
    "root_gate",   // Kök Kapısı
    // 77+ V8 kullanıcı görselleri (art/v8/props): bölge simge yapıları, üs yapıları, kişisel üs eşyaları
    "burnt_tree",
    "burnt_stump",
    "desert_wreck",
    "swamp_shack",
    "harbor_containers",
    "hangar",
    "bunker",
    "watchtower",
    "helipad",
    "chest_iron",
    "bed",
    "fence_wood",
    "base_gate",
    "rain_barrel",
    // 93+ V10 bölge dekorları (art/v10/props): donmuş liman, yanık orman, çöl, kara bataklık, askerî bölge, eski şehir, kamp çadırları
    "ice_boulder",
    "burnt_pine",
    "moss_tree",
    "reeds",
    "tent_patched",
    "tent_olive",
    "front_trench",
    "front_crater",
    "front_barbed",
    "front_tank_wreck",
    "hq_command_tent",
    "hq_radio_mast",
    "hq_flag",
    "hq_sign",
    "train_dummy",
    // V13 bölge paketi: dekorlar (d), simge yapılar (l); areas::AREAS sırasıyla
    "d_forest_1",
    "d_forest_2",
    "d_forest_3",
    "d_forest_4",
    "d_forest_5",
    "d_forest_6",
    "l_forest_1",
    "l_forest_2",
    "d_city_2",
    "d_city_3",
    "d_city_4",
    "d_city_5",
    "d_city_6",
    "d_city_7",
    "l_city_2",
    "d_burnt_0",
    "d_burnt_1",
    "d_burnt_2",
    "d_burnt_3",
    "d_burnt_4",
    "d_burnt_5",
    "l_burnt_1",
    "l_burnt_2",
    "d_desert_0",
    "d_desert_1",
    "d_desert_2",
    "d_desert_3",
    "d_desert_4",
    "d_desert_6",
    "d_desert_7",
    "l_desert_2",
    "d_bswamp_0",
    "d_bswamp_1",
    "d_bswamp_2",
    "d_bswamp_3",
    "d_bswamp_4",
    "d_bswamp_5",
    "d_bswamp_6",
    "d_bswamp_7",
    "l_bswamp_1",
    "l_bswamp_2",
    "d_harbor_0",
    "d_harbor_1",
    "d_harbor_2",
    "d_harbor_3",
    "d_harbor_4",
    "d_harbor_5",
    "d_harbor_6",
    "d_harbor_7",
    "l_harbor_1",
    "l_harbor_2",
    "d_front_0",
    "d_front_1",
    "d_front_2",
    "d_front_3",
    "d_front_4",
    "d_front_5",
    "d_front_6",
    "d_front_7",
    "d_home_0",
    "d_home_1",
    "d_home_2",
    "d_home_3",
    "d_home_4",
    "d_home_5",
    "d_home_6",
    // V19 bölge kaya varyantları: çölde kumtaşı, limanda karlı kaya
    "rock_sand0",
    "rock_sand1",
    "rock_snow0",
    // Ayna Gölü'ne dökülen büyük şelale (kayalık çizimdir, su gölgelendiriciyle akar)
    "waterfall",
    // yeni çizim takımından gelen nesneler
    "wreck2",
    "radar_dish",
    "frozen_boat",
    "toxic_puddle",
    "reeds0",
    "reeds1",
    "tent_tarp",
    // canlı alev: çizimi yoktur, gölgelendiriciyle yanar (phase = eni)
    "blaze",
    // köprüler (geçişi bölgenin çizelgesindedir)
    "bridge_across",
    "bridge_along",
    // çitin yandan görünen parçası
    "fence_side",
    // söğüt, göl kıyısı, mağara ağzı, yangın kulesi
    "willow",
    "lake_pier",
    "lake_cabin",
    "lake_boat",
    "lake_plants",
    "cave_mouth",
    "fire_tower",
    // yangın gecesinin kilitli kapısı
    "night_door_shut",
    "night_door_cracked",
    "night_door_open",
    // kampın yapıları, üçer aşama (Camp.rs)
    "camp_kitchen_1",
    "camp_kitchen_2",
    "camp_kitchen_3",
    "camp_dock_1",
    "camp_dock_2",
    "camp_dock_3",
    "camp_workshop_1",
    "camp_workshop_2",
    "camp_workshop_3",
    "camp_clinic_1",
    "camp_clinic_2",
    "camp_clinic_3",
    "camp_kennel_1",
    "camp_kennel_2",
    "camp_kennel_3",
    "camp_radio_1",
    "camp_radio_2",
    "camp_radio_3",
    "camp_greenhouse_1",
    "camp_greenhouse_2",
    "camp_greenhouse_3",
    "camp_tree_house_1",
    "camp_tree_house_2",
    "camp_tree_house_3",
    "pine1_winter",
    "pine2_winter",
];
pub fn sprite(name: &str) -> u16 {
    STATIC_NAMES.iter().position(|n| *n == name).unwrap_or(0) as u16
}
pub const STUMP: &str = "stump";
/// ağaç ve kaya canı (yumruk 25, taş alet 50, demir alet 100 vurur)
pub const TREE_HP: f32 = 500.0;

#[derive(Clone, Copy, Debug, PartialEq, Eq)]
pub enum Kind {
    Tree,
    Bush,
    Rock,
    Deco,
    Building,
    Prop,
    Crate,
    Lamp,
    Fire,
    Gate = 10,
    Tower,
    Stall,
}

#[derive(Clone, Copy, Debug)]
pub enum Shape {
    None,
    Circle(f32),
    Rect(f32, f32),
}

#[derive(Clone, Debug)]
pub struct Static {
    pub sprite: u16,
    pub kind: Kind,
    pub x: f32,
    pub y: f32,
    pub shape: Shape,
    pub hp: f32,
    pub max_hp: f32,
    pub broken: bool,
    pub respawn: f32,
    pub shake: f32,
    pub phase: f32,
    /// y-sıralama için taban derinliği (binalarda ön yüz)
    pub sort_off: f32,
}

#[derive(Clone, Copy, Debug, PartialEq, Eq, serde::Serialize)]
pub enum Zone {
    Camp,
    Forest,
    DeepForest,
    Swamp,
    Wall,
    SafeCity,
    Suburb,
    Downtown,
    Industrial,
    BossArena,
    /// kamp dışındaki güvenli karakollar (sahra hastanesi, barınak, benzinlik)
    Outpost,
    // ---- V8 yeni bölgeler (sıra Kotlin "zones" dizisiyle aynı: sona eklenir)
    BurntForest,
    Desert,
    BlackSwamp,
    Military,
    Harbor,
    /// kişisel üs (büyücüyle gelinir, duvarla kapalı, güvenli)
    Home,
    /// V11 Cephe Hattı: tüm üsler burada (doğu ve güney şerit; Büyücü Aldric ile Sv 10'da gelinir)
    Front,
    /// Gizemli Ağacın altındaki kök yolları
    Deep,
}

/// Haritadaki adlı yer: görev hedefi ya da güvenli karakol (kare koordinatı, yarıçap kare cinsinden).
pub struct Landmark {
    pub id: &'static str,
    pub name: &'static str,
    pub tx: f32,
    pub ty: f32,
    pub r: f32,
    pub safe: bool,
}

impl Landmark {
    pub fn pos(&self) -> (f32, f32) {
        (self.tx * TILE, self.ty * TILE)
    }
}

pub const LANDMARKS: &[Landmark] = &[
    // Başlangıç Ormanı: kampın çevresindeki halka yolun üstünde (yerleşimi Region.rs)
    Landmark {
        id: "clinic",
        name: "Sahra Hastanesi",
        tx: 125.0,
        ty: 280.0,
        r: 5.0,
        safe: true,
    },
    Landmark {
        id: "kennel",
        name: "Köpek Barınağı",
        tx: 238.0,
        ty: 286.0,
        r: 5.0,
        safe: true,
    },
    Landmark {
        id: "gas",
        name: "Benzin İstasyonu",
        tx: 184.0,
        ty: 203.0,
        r: 6.0,
        safe: true,
    },
    Landmark {
        id: "falls",
        name: "Büyük Şelale",
        tx: 219.4,
        ty: 236.0,
        r: 3.0,
        safe: false,
    },
    Landmark {
        id: "lake",
        name: "Ayna Gölü",
        tx: 222.3,
        ty: 247.0,
        r: 3.0,
        safe: false,
    },
    Landmark {
        id: "tree",
        name: "Gizemli Ağaç",
        tx: 161.0,
        ty: 243.0,
        r: 3.0,
        safe: false,
    },
    Landmark {
        id: "spring",
        name: "Zehirli Kaynak",
        tx: 119.0,
        ty: 314.0,
        r: 7.0,
        safe: false,
    },
    // V15: şehir görevinin hedefi (eski arenanın girişi; artık karakol değil)
    // 10. seviyenin ilk şehir görevi: banliyödeki kavşak (arena 20-30. seviye merkezde kalıyordu, yeni gelen orada ölüyordu)
    Landmark {
        id: "suburb_post",
        name: "Banliyö Kavşağı",
        tx: 213.5,
        ty: 97.5,
        r: 4.0,
        safe: false,
    },
    Landmark {
        id: "arena_post",
        name: "Eski Arena",
        tx: 238.0,
        ty: 52.0,
        r: 4.0,
        safe: false,
    },
    // hikâyenin yerleri ve patronların uyandığı açıklıklar
    Landmark {
        id: "hollow",
        name: "Suskun Açıklık",
        tx: 123.0,
        ty: 219.0,
        r: 5.0,
        safe: false,
    },
    Landmark {
        id: "archive",
        name: "Devlet Arşivi",
        tx: 229.5,
        ty: 113.5,
        r: 5.0,
        safe: false,
    },
    Landmark {
        id: "square",
        name: "Siren Meydanı",
        tx: 200.0,
        ty: 112.0,
        r: 5.0,
        safe: false,
    },
    Landmark {
        id: "kiln",
        name: "Kor Ocağı",
        tx: 486.0,
        ty: 216.0,
        r: 5.0,
        safe: false,
    },
    Landmark {
        id: "wreck",
        name: "Batık Konvoy",
        tx: 250.0,
        ty: 482.0,
        r: 5.0,
        safe: false,
    },
    Landmark {
        id: "mire",
        name: "Kök Ocağı",
        tx: 128.0,
        ty: 500.0,
        r: 5.0,
        safe: false,
    },
    Landmark {
        id: "sink",
        name: "Çamur Yatağı",
        tx: 106.0,
        ty: 470.0,
        r: 5.0,
        safe: false,
    },
    Landmark {
        id: "hangar",
        name: "Demir Hangar",
        tx: 792.0,
        ty: 268.0,
        r: 5.0,
        safe: false,
    },
    Landmark {
        id: "ship",
        name: "Zenvex Bir",
        tx: 478.0,
        ty: 528.0,
        r: 5.0,
        safe: false,
    },
    // V15: her bölgenin tek girişi (büyücü, doğuş); eski ara karakollar (derin orman, bataklık, merkez, kuzey kül) kalktı
    Landmark {
        id: "burnt_post",
        name: "Kül Karakolu",
        tx: 452.0,
        ty: 258.0,
        r: 6.0,
        safe: true,
    },
    Landmark {
        id: "desert_post",
        name: "Çöl Karakolu",
        tx: 262.0,
        ty: 532.0,
        r: 6.0,
        safe: true,
    },
    Landmark {
        id: "bswamp_post",
        name: "Kara Bataklık Karakolu",
        tx: 92.0,
        ty: 532.0,
        r: 6.0,
        safe: true,
    },
    Landmark {
        id: "harbor_post",
        name: "Liman Karakolu",
        tx: 490.0,
        ty: 582.0,
        r: 6.0,
        safe: true,
    },
    // V11 Cephe Karargâhı (V15: Cephe karesinin güney ortası; Büyücü Aldric buraya ışınlar, geri götürür)
    Landmark {
        id: "front_hq",
        name: "Cephe Karargâhı",
        tx: 746.0,
        ty: 280.0,
        r: 9.0,
        safe: true,
    },
];

/// Bölge girişlerinin karakolları (place_posts bunlara çadır, ateş, kum torbası koyar)
pub const POSTS: &[&str] = &[
    "burnt_post",
    "desert_post",
    "bswamp_post",
    "harbor_post",
    "front_hq",
];

pub fn landmark(id: &str) -> &'static Landmark {
    LANDMARKS
        .iter()
        .find(|l| l.id == id)
        .unwrap_or(&LANDMARKS[0])
}

impl Zone {
    pub fn name(self) -> &'static str {
        match self {
            Zone::Camp => "Kamp (Güvenli)",
            Zone::Forest => "Başlangıç Ormanı",
            Zone::DeepForest => "Derin Orman",
            Zone::Swamp => "Bataklık",
            Zone::Wall => "Şehir Kapısı",
            Zone::SafeCity => "Şehir Güvenli Bölgesi",
            Zone::Suburb => "Banliyö",
            Zone::Downtown => "Şehir Merkezi",
            Zone::Industrial => "Sanayi Bölgesi",
            Zone::BossArena => "Titan Arenası",
            Zone::Outpost => "Karakol (Güvenli)",
            Zone::BurntForest => "Yanık Orman",
            Zone::Desert => "Çöl Otoyolu",
            Zone::BlackSwamp => "Kara Bataklık",
            Zone::Military => "Askeri Bölge",
            Zone::Harbor => "Donmuş Liman",
            Zone::Home => "Kişisel Üs (Güvenli)",
            Zone::Front => "Cephe Hattı",
            Zone::Deep => "Derin Kök",
        }
    }
    pub fn level_range(self) -> (u32, u32) {
        match self {
            Zone::Camp | Zone::SafeCity | Zone::Wall | Zone::Outpost | Zone::Home => (1, 1),
            Zone::BurntForest => (15, 25),
            Zone::Desert => (20, 30),
            Zone::BlackSwamp => (25, 35),
            Zone::Military => (35, 50),
            Zone::Harbor => (40, 50),
            Zone::Front => (30, 50),
            Zone::Deep => (12, 60),
            Zone::Forest => (1, 5),
            Zone::DeepForest => (5, 10),
            Zone::Swamp => (8, 15),
            Zone::Suburb => (10, 20),
            Zone::Downtown => (20, 30),
            Zone::Industrial => (30, 45),
            Zone::BossArena => (45, 50),
        }
    }
    pub fn safe(self) -> bool {
        matches!(
            self,
            Zone::Camp | Zone::SafeCity | Zone::Outpost | Zone::Home
        )
    }
    pub fn loot_mult(self) -> f32 {
        let (a, b) = self.level_range();
        1.0 + ((a + b) as f32 / 2.0) / 25.0
    }
    pub fn city(self) -> bool {
        matches!(
            self,
            Zone::SafeCity | Zone::Suburb | Zone::Downtown | Zone::Industrial | Zone::BossArena
        )
    }
    /// (tür, ağırlık)
    pub fn spawns(self) -> &'static [(ZKind, u32)] {
        match self {
            Zone::Forest => &[(ZKind::Walker, 80), (ZKind::Dog, 20)],
            Zone::DeepForest => &[(ZKind::Walker, 55), (ZKind::Runner, 25), (ZKind::Dog, 20)],
            Zone::Swamp => &[(ZKind::Toxic, 60), (ZKind::Walker, 35), (ZKind::Dog, 5)],
            Zone::Suburb => &[
                (ZKind::Walker, 45),
                (ZKind::Runner, 30),
                (ZKind::Tank, 10),
                (ZKind::Dog, 15),
            ],
            Zone::Downtown => &[
                (ZKind::Dark, 35),
                (ZKind::Runner, 25),
                (ZKind::Tank, 15),
                (ZKind::Walker, 15),
                (ZKind::Dog, 8),
                (ZKind::Mystery, 2),
            ],
            Zone::BurntForest => &[
                (ZKind::Walker, 35),
                (ZKind::Runner, 30),
                (ZKind::Dark, 20),
                (ZKind::Dog, 15),
            ],
            Zone::Desert => &[
                (ZKind::Runner, 35),
                (ZKind::Walker, 25),
                (ZKind::Tank, 20),
                (ZKind::Dog, 20),
            ],
            Zone::BlackSwamp => &[
                (ZKind::Toxic, 50),
                (ZKind::Dark, 25),
                (ZKind::Walker, 20),
                (ZKind::Mystery, 5),
            ],
            Zone::Military => &[
                (ZKind::Tank, 30),
                (ZKind::Dark, 25),
                (ZKind::Runner, 25),
                (ZKind::Toxic, 10),
                (ZKind::Mystery, 5),
                (ZKind::Dog, 5),
            ],
            Zone::Harbor => &[
                (ZKind::Dark, 35),
                (ZKind::Tank, 25),
                (ZKind::Runner, 20),
                (ZKind::Toxic, 10),
                (ZKind::Mystery, 10),
            ],
            // V12: üslerde ve çevresinde zombi yok, yalnız üs askerleri (botlar)
            Zone::Front | Zone::Deep => &[],
            Zone::Industrial | Zone::BossArena => &[
                (ZKind::Dark, 30),
                (ZKind::Toxic, 25),
                (ZKind::Tank, 20),
                (ZKind::Runner, 15),
                (ZKind::Mystery, 4),
                (ZKind::Dog, 6),
            ],
            _ => &[],
        }
    }
}

// ---- yerleşim sabitleri (karo cinsinden)
pub const WALL_Y: usize = 150;
pub const GATE_X0: usize = 176;
pub const GATE_X1: usize = 184;
pub const SAFE_X0: usize = 160;
pub const SAFE_X1: usize = 200;
pub const SAFE_Y0: usize = 118;
pub const SAFE_Y1: usize = 146;
pub const CAMP: (f32, f32) = (180.0 * TILE, 300.0 * TILE);
pub const CAMP_R: f32 = 12.5 * TILE;
/// eski Titan arenası (V15: şehir karesinin kuzeydoğu köşesi)
pub const BOSS: (f32, f32) = (253.0 * TILE, 24.0 * TILE);

pub fn city_spawn() -> (f32, f32) {
    (180.0 * TILE, 138.0 * TILE)
}
/// Cephe Karargâhı ışınlanma noktası (büyücünün önü)
pub fn front_spawn() -> (f32, f32) {
    let l = landmark("front_hq");
    (l.tx * TILE, (l.ty + 3.0) * TILE)
}
pub fn camp_spawn() -> (f32, f32) {
    (CAMP.0, CAMP.1 + 2.0 * TILE)
}

fn road_x(tx: usize) -> bool {
    (8..OLD_TILES).contains(&tx) && (tx - 8) % 34 < 4
}
fn road_y(ty: usize) -> bool {
    (6..WALL_Y).contains(&ty) && (ty - 6) % 30 < 4
}

// ---- V8: kişisel üs (karo, duvar dahil) — haritanın güneydoğu köşesinde, duvarla kapalı; yalnız büyücüyle girilir
pub const HOME_X0: usize = 684;
pub const HOME_X1: usize = 712;
pub const HOME_Y0: usize = 684;
pub const HOME_Y1: usize = 712;
pub fn in_home_tile(tx: usize, ty: usize) -> bool {
    (HOME_X0..=HOME_X1).contains(&tx) && (HOME_Y0..=HOME_Y1).contains(&ty)
}
/// Kişisel üsse ışınlanma / doğma noktası (dünya pikseli)
pub fn home_spawn() -> (f32, f32) {
    (
        ((HOME_X0 + HOME_X1) as f32 / 2.0) * TILE,
        ((HOME_Y0 + HOME_Y1) as f32 / 2.0 + 3.0) * TILE,
    )
}

/// V8 bölgeleri: doğu yarısı (kuzey Askeri Bölge, güney Yanık Orman), güney şerit (batı Kara Bataklık, doğu Çöl Otoyolu),
/// güneydoğu çeyrek Donmuş Liman. V12: bölgeler ayrı haritalar (World.rs), sınırlar düz.
fn region_zone(tx: usize, ty: usize) -> Zone {
    let half = OLD_TILES / 2;
    if tx >= OLD_TILES {
        // V12.1: Askeri Bölge kalktı; kuzeydoğu da Yanık Orman
        if ty >= OLD_TILES {
            Zone::Harbor
        } else {
            Zone::BurntForest
        }
    } else if tx < half {
        Zone::BlackSwamp
    } else {
        Zone::Desert
    }
}

const REGION_ROADS: bool = false;

/// Yeni bölgelerin yolları: (yolda mı, dikey orta çizgi, yatay orta çizgi)
pub fn region_road(tx: usize, ty: usize) -> (bool, bool, bool) {
    // V15: bölgeler arası eski otoyollar kalktı (kare bölgelerin kenarından dışarı giden yol kalmasın)
    if !REGION_ROADS || (tx < OLD_TILES && ty < OLD_TILES) {
        return (false, false, false);
    }
    let band = |v: usize, at: &[usize]| {
        at.iter()
            .find(|&&a| v >= a && v < a + 4)
            .map(|&a| v - a == 2)
    };
    let (cols, rows): (&[usize], &[usize]) = if ty >= OLD_TILES && tx < OLD_TILES {
        (&[268], &[538])
    } else if tx >= OLD_TILES && ty < OLD_TILES / 2 {
        (&[420, 540, 660], &[60, 122])
    } else if tx >= OLD_TILES && ty >= OLD_TILES {
        (&[540], &[450, 600])
    } else {
        (&[], &[])
    };
    let v = band(tx, cols);
    let h = band(ty, rows);
    (
        v.is_some() || h.is_some(),
        v == Some(true) && h.is_none(),
        h == Some(true) && v.is_none(),
    )
}

/// V10 bölge dekorları: eski nesnenin yerine bölgesine ve konumuna göre yeni görsel (rastgele sayı dizisi değişmez,
/// böylece ağaç/bina yerleşimi aynı kalır). Büyük yapılara uygun çarpışma alanı verilir.
fn v10_variant(name: &str, x: f32, y: f32, shape: Shape) -> (&str, Shape) {
    let t = TILE;
    let (tx, ty) = ((x / t).max(0.0) as usize, (y / t).max(0.0) as usize);
    let h = ((x as i64).wrapping_mul(73_856_093) ^ (y as i64).wrapping_mul(19_349_663))
        .unsigned_abs()
        >> 3;
    let pick = |opts: &[&'static str]| opts[(h % opts.len() as u64) as usize];
    let z = zone_at_tile(tx.min(MAP_TILES - 1), ty.min(MAP_TILES - 1));
    let city = matches!(
        z,
        Zone::Suburb | Zone::Downtown | Zone::Industrial | Zone::SafeCity
    );
    let out: &str = match (name, z) {
        ("tent", _) => pick(&["tent_olive", "tent_patched", "tent"]),
        // V19: kayalar bölgesinin taşından (çölde gri kaya ve lav kayası göze batıyordu)
        ("rock_big0" | "rock_big1" | "rock_big2", Zone::Desert) => {
            pick(&["rock_sand0", "rock_sand1"])
        }
        ("rock_big0" | "rock_big1" | "rock_big2", Zone::Harbor) => "rock_snow0",
        ("rock_big2", z2) if z2 != Zone::BurntForest => "rock_big0",
        ("pine0" | "pine1" | "pine2", Zone::Harbor) => pick(&["pine1_winter", "pine2_winter"]),
        ("barrel", Zone::Harbor) => "d_harbor_2",
        ("trash", Zone::Harbor) => {
            pick(&["d_harbor_0", "ice_boulder", "d_harbor_5", "frozen_boat"])
        }
        ("burnt_tree", _) => pick(&["burnt_tree", "burnt_pine"]),
        ("log", Zone::BurntForest) => "d_burnt_0",
        ("burnt_stump", _) => pick(&["burnt_stump", "d_burnt_2", "d_burnt_1", "burnt_stump"]),
        ("dead0" | "dead1", Zone::BlackSwamp) => pick(&["moss_tree", "dead0", "moss_tree"]),
        ("barrel_tox", Zone::BlackSwamp) => pick(&[
            "d_bswamp_5",
            "d_bswamp_0",
            "toxic_puddle",
            "d_bswamp_1",
            "barrel_tox",
        ]),
        ("dead1", Zone::Desert) => "d_desert_0",
        ("rock_small1" | "rock_small2" | "grass2", Zone::Desert) => pick(&[
            "d_desert_1",
            "d_desert_2",
            "d_desert_4",
            name_static(name),
            name_static(name),
        ]),
        ("wreck0" | "wreck1", Zone::Military | Zone::Front) => {
            pick(&["front_tank_wreck", "wreck2", "wreck0"])
        }
        ("barricade", Zone::Military | Zone::Front) => "d_front_2",
        ("barrel", Zone::Military | Zone::Front) => pick(&["d_front_3", "d_front_2"]),
        ("trash", _) if city => pick(&["d_city_3", "d_city_4", "trash", "d_city_3"]),
        _ => name_static(name),
    };
    // katı süslerin içinden yürünmez (yere yatık ve ince olanlar serbest)
    let shape = match out {
        "d_harbor_5" | "d_bswamp_1" => Shape::Rect(0.75 * t, 0.3 * t),
        "front_tank_wreck" => Shape::Rect(2.3 * t, 0.9 * t),
        "frozen_boat" => Shape::Rect(1.8 * t, 0.6 * t),
        "radar_dish" => Shape::Circle(0.5 * t),
        "tent_tarp" => Shape::Rect(1.5 * t, 0.7 * t),
        "wreck0" | "wreck1" | "wreck2" if !matches!(shape, Shape::Rect(..)) => {
            Shape::Rect(1.4 * t, 0.7 * t)
        }
        "sandbags" if !matches!(shape, Shape::Rect(..)) => Shape::Rect(1.4 * t, 0.35 * t),
        "d_city_4" => Shape::Rect(0.7 * t, 0.3 * t),
        "d_city_3" | "d_front_1" | "d_front_2" | "d_harbor_6" | "d_harbor_7" | "d_burnt_3" => {
            Shape::Rect(0.6 * t, 0.3 * t)
        }
        "d_front_3" | "d_harbor_2" | "d_harbor_4" | "d_burnt_1" | "d_bswamp_3" | "d_home_1"
        | "d_city_7" => Shape::Circle(0.5 * t),
        "ice_boulder" => Shape::Circle(0.7 * t),
        "d_harbor_0" | "d_city_5" | "d_forest_6" | "d_desert_0" | "d_desert_7" | "d_bswamp_5"
        | "d_home_2" => Shape::Circle(0.35 * t),
        "d_city_2" | "d_desert_4" | "d_forest_3" | "d_home_6" | "d_bswamp_2" => {
            Shape::Circle(0.18 * t)
        }
        "d_burnt_2" | "d_desert_1" | "reeds" | "reeds0" | "reeds1" | "toxic_puddle" => Shape::None,
        // kaya çizimleri 1,6 kat büyük; çarpışma da ona göre
        "rock_big0" | "rock_big1" | "rock_big2" | "rock_sand0" | "rock_sand1" | "rock_snow0" => {
            Shape::Circle(0.8 * t)
        }
        _ => shape,
    };
    (out, shape)
}

/// Katı nesnelerin kaba ızgarası (4 karo): yakınında yer var mı hızlı bakılır
#[derive(Default)]
struct Crowd(std::collections::HashMap<(i32, i32), Vec<(f32, f32, f32)>>);
impl Crowd {
    const CELL: f32 = 4.0 * TILE;
    fn push(&mut self, o: (f32, f32, f32)) {
        let n = |v: f32| (v / Self::CELL).floor() as i32;
        for cy in n(o.1 - o.2)..=n(o.1 + o.2) {
            for cx in n(o.0 - o.2)..=n(o.0 + o.2) {
                self.0.entry((cx, cy)).or_default().push(o);
            }
        }
    }
    fn free(&self, x: f32, y: f32, r: f32) -> bool {
        let n = |v: f32| (v / Self::CELL).floor() as i32;
        (n(y - r)..=n(y + r)).all(|cy| {
            (n(x - r)..=n(x + r)).all(|cx| {
                self.0
                    .get(&(cx, cy))
                    .is_none_or(|v| v.iter().all(|o| (o.0 - x).hyp(o.1 - y) >= r + o.2))
            })
        })
    }
}

/// Eşyanın durabileceği yer (World::settle)
#[derive(Clone, Copy, PartialEq)]
enum Seat {
    Free,
    Road,
    Wall,
    Tree,
    Shore,
}
fn seat(name: &str) -> Seat {
    match name {
        "d_city_2" | "d_city_4" | "d_city_6" | "wreck0" | "wreck1" | "wreck2" | "desert_wreck"
        | "d_desert_4" | "d_burnt_4" | "barricade" => Seat::Road,
        "d_city_3" | "d_city_5" | "d_city_7" | "trash" | "barrel" | "barrel_tox" | "d_desert_3"
        | "d_burnt_3" | "d_front_2" | "d_front_3" | "d_front_5" | "d_harbor_2" | "d_harbor_6"
        | "d_harbor_7" | "d_bswamp_2" | "d_bswamp_3" | "d_bswamp_5" | "sandbags" => Seat::Wall,
        "log" | "d_burnt_0" | "burnt_stump" | "d_bswamp_0" | "d_bswamp_6" => Seat::Tree,
        "d_harbor_0" | "d_harbor_1" | "d_harbor_3" | "d_harbor_4" | "d_harbor_5"
        | "frozen_boat" | "d_bswamp_1" => Seat::Shore,
        _ => Seat::Free,
    }
}

/// Görsel adını 'static ömre çevirir (STATIC_NAMES içindeki eşi; yoksa ilk ad).
fn name_static(name: &str) -> &'static str {
    STATIC_NAMES
        .iter()
        .find(|n| **n == name)
        .copied()
        .unwrap_or(STATIC_NAMES[0])
}

pub fn zone_at_tile(tx: usize, ty: usize) -> Zone {
    let x = tx as f32 * TILE + TILE / 2.0;
    let y = ty as f32 * TILE + TILE / 2.0;
    if in_home_tile(tx, ty) {
        return Zone::Home;
    }
    // V15: kare bölgelerin dışı boşluk (yürünmez, yaratık doğmaz; zemin "boşluk" dokusu)
    let Some(area) = crate::areas::area_exact(x, y) else {
        return Zone::Wall;
    };
    // V19: kişisel üs karesinin tamamı üstür (duvar ile kare kenarı arasındaki şerit buz zemini ve zombi doğuşu almasın)
    if area == crate::areas::HOME {
        return Zone::Home;
    }
    if area == crate::areas::DEEP || area == crate::areas::PAST {
        return Zone::Deep;
    }
    if tx < OLD_TILES && (WALL_Y..=WALL_Y + 1).contains(&ty) {
        return Zone::Wall;
    }
    // güvenli karakollar her bölgede önce gelir (seyahat ve ışınlanma noktaları)
    for l in LANDMARKS.iter().filter(|l| l.safe) {
        let (lx, ly) = l.pos();
        if (x - lx).hyp(y - ly) < l.r * TILE {
            return Zone::Outpost;
        }
    }
    if area == crate::areas::FRONT {
        return Zone::Front;
    }
    if tx >= OLD_TILES || ty >= OLD_TILES {
        return region_zone(tx, ty);
    }
    if ty < WALL_Y {
        if (SAFE_X0..SAFE_X1).contains(&tx) && (SAFE_Y0..SAFE_Y1).contains(&ty) {
            return Zone::SafeCity;
        }
        if (226..280).contains(&tx) && ty < 44 {
            return Zone::BossArena;
        }
        return if ty >= 90 {
            Zone::Suburb
        } else if ty >= 40 {
            Zone::Downtown
        } else {
            Zone::Industrial
        };
    }
    let d = ((x - CAMP.0).powi(2) + (y - CAMP.1).powi(2)).sqrt();
    if d < CAMP_R {
        return Zone::Camp;
    }
    crate::region::zone(x / TILE, y / TILE)
}

pub struct World {
    pub seed: u64,
    pub ground: Vec<u8>,
    pub zones: Vec<u8>,
    pub statics: Vec<Static>,
    /// kampın büyüyen yapılarının listedeki ilk sırası
    pub camp_from: Option<usize>,
    pub grid: Vec<Vec<u32>>,
    /// çarpışma ızgarası (CSR): yalnız katı nesneler, kapladıkları her COL_CELL hücresine yazılı; hücre c'nin öğeleri
    /// citems[cstart[c]..cstart[c + 1]]. Çarpışma sorgusu yalnız yakın 1-4 hücreye bakar (çizim ızgarası 512 + 400 pay)
    pub cstart: Vec<u32>,
    pub citems: Vec<u32>,
    pub vehicle_spawns: Vec<(usize, f32, f32, f32)>,
    pub merchants: Vec<(f32, f32)>,
    pub snipers: Vec<(f32, f32)>,
    /// kışın su donar ve üstünde yürünür
    pub frozen: bool,
    /// zeminin mevsim boyası (Game::set_clock verir)
    pub look: crate::nature::Look,
}

/// Göl: kıyısı gürültüyle dalgalanan elips; ortasında kışın yürünerek varılan bir adacık durur (karo)
pub struct Lake {
    pub name: &'static str,
    pub x: f32,
    pub y: f32,
    pub rx: f32,
    pub ry: f32,
    pub isle: (f32, f32, f32),
}
const fn lake(name: &'static str, x: f32, y: f32, rx: f32, ry: f32) -> Lake {
    // adacık yok: uzaklığı hiçbir yerde kıyıdan küçük olmaz
    Lake {
        name,
        x,
        y,
        rx,
        ry,
        isle: (x, y, -40.0),
    }
}
/// Her bölgenin bir suyu vardır (sıra areas::AREAS ile aynı)
pub const LAKES: &[Lake] = &[
    Lake {
        name: "Ayna Gölü",
        x: 222.3,
        y: 246.0,
        rx: 17.0,
        ry: 10.0,
        isle: (227.5, 243.5, 2.6),
    },
    lake("Park Göleti", 231.0, 137.0, 9.0, 5.0),
    lake("Kül Gölü", 431.0, 230.0, 11.0, 7.0),
    lake("Vaha", 292.0, 523.0, 10.0, 6.5),
    lake("Kara Su", 71.0, 522.0, 12.0, 7.0),
    lake("Buz Koyu", 541.0, 539.0, 13.0, 8.0),
    lake("Krater Gölü", 716.0, 284.0, 10.0, 7.0),
    lake("Kamp Göleti", 705.5, 706.5, 4.2, 2.9),
];
/// Kıyıdan bu kadar içeriye (piksel) yürünür
const WADE: f32 = 20.0;

impl Lake {
    /// Kıyı payıyla birlikte dünya kutusu (piksel)
    pub fn bounds(&self) -> (f32, f32, f32, f32) {
        let (w, h) = ((self.rx + 3.5) * TILE, (self.ry + 3.5) * TILE);
        (
            self.x * TILE - w,
            self.y * TILE - h,
            self.x * TILE + w,
            self.y * TILE + h,
        )
    }
}

pub const GRID_CELL: f32 = 512.0;
pub const COL_CELL: f32 = 128.0;
pub const COL_N: usize = (MAP_PX / COL_CELL) as usize + 1;
pub const GRID_N: usize = (MAP_PX / GRID_CELL) as usize + 1;

impl World {
    /// Suyun derinliği (piksel): artı içeride kıyıya uzaklık, eksi karada suya uzaklık; gölden uzakta büyük eksi
    pub fn water(&self, x: f32, y: f32) -> f32 {
        self.pool(x, y)
            .max(crate::region::stream(self.seed, x, y).0)
    }

    /// Yalnız göllerin derinliği
    fn pool(&self, x: f32, y: f32) -> f32 {
        let mut depth = -1.0e6f32;
        for l in LAKES {
            let (x0, y0, x1, y1) = l.bounds();
            if x < x0 || y < y0 || x > x1 || y > y1 {
                continue;
            }
            let wave = (value_noise(self.seed ^ 0x6A4E, x / 210.0, y / 210.0) - 0.5) * 150.0
                + (value_noise(self.seed ^ 0x6A4F, x / 58.0, y / 58.0) - 0.5) * 26.0;
            // küçük suyun kıyısı az dalgalanır
            let wave = wave * (l.ry / 9.0).min(1.0);
            let (rx, ry) = (l.rx * TILE, l.ry * TILE);
            let k = ((x - l.x * TILE) / rx).hyp((y - l.y * TILE) / ry);
            // elipste merkezden uzaklık oranı kıyıya uzaklığa yaklaşık çevrilir
            let shore = (1.0 - k) * ry + wave;
            let isle =
                (x - l.isle.0 * TILE).hyp(y - l.isle.1 * TILE) - l.isle.2 * TILE + wave * 0.25;
            depth = depth.max(shore.min(isle));
        }
        depth
    }

    pub(crate) fn near_water(x0: f32, y0: f32, x1: f32, y1: f32) -> bool {
        LAKES.iter().any(|l| {
            let b = l.bounds();
            x1 > b.0 && y1 > b.1 && x0 < b.2 && y0 < b.3
        }) || crate::region::WATERS
            .iter()
            .any(|b| x1 > b.0 * TILE && y1 > b.1 * TILE && x0 < b.2 * TILE && y0 < b.3 * TILE)
    }

    /// Suyun çizildiği kutu: önce göller, sonra akarsu parçaları (piksel)
    pub fn water_box(i: usize) -> Option<(f32, f32, f32, f32)> {
        LAKES.get(i).map(|l| l.bounds()).or_else(|| {
            crate::region::WATERS
                .get(i - LAKES.len())
                .map(|b| (b.0 * TILE, b.1 * TILE, b.2 * TILE, b.3 * TILE))
        })
    }

    /// Suyun resmi (w × h): kırmızı kıyıya uzaklık (0-255 = karada 30 pikselden suda 174 piksele), yeşil ile mavi akıntının yönü (128 durgun).
    /// Su gölgelendiricisi kıyı köpüğünü, sığlığı ve nehrin akışını buradan okur
    pub fn depth_map(&self, i: usize, w: usize, h: usize, out: &mut [i32]) {
        let Some((x0, y0, x1, y1)) = Self::water_box(i) else {
            return;
        };
        for (i, o) in out.iter_mut().take(w * h).enumerate() {
            let (u, v) = (
                ((i % w) as f32 + 0.5) / w as f32,
                ((i / w) as f32 + 0.5) / h as f32,
            );
            let (x, y) = (x0 + (x1 - x0) * u, y0 + (y1 - y0) * v);
            let (depth, dx, dy) = crate::region::stream(self.seed, x, y);
            let pool = self.pool(x, y);
            // akıntı gölün içinde yavaş yavaş durulur
            let run =
                (1.0 - pool / 160.0).clamp(0.0, 1.0) * ((depth + 60.0) / 60.0).clamp(0.0, 1.0);
            let part = |d: f32| (128.0 + d * run * 120.0) as u32;
            let deep = ((depth.max(pool) + 30.0) * 1.25).clamp(0.0, 255.0) as u32;
            *o = (0xFF00_0000 | (deep << 16) | (part(dx) << 8) | part(dy)) as i32;
        }
    }

    /// Balıkçı Nadya'nın durduğu yer: Ayna Gölü'nün batı kıyısı
    pub fn angler_camp(&self) -> (f32, f32) {
        let l = &LAKES[0];
        let (mut x, y) = (l.x * TILE, (l.y + 1.0) * TILE);
        // adacığı geçip açık kıyıya varana dek batıya
        while x > (l.x - l.rx * 0.6) * TILE || self.water(x, y) > -90.0 {
            x -= 8.0;
        }
        (x, y)
    }

    /// Büyük şelalenin suya değdiği yer: Ayna Gölü'nün kuzey kıyısı
    pub fn falls(&self) -> (f32, f32) {
        let l = &LAKES[0];
        let (x, mut y) = ((l.x - 3.0) * TILE, l.y * TILE);
        while self.pool(x, y) > 0.0 {
            y -= 8.0;
        }
        (x, y)
    }

    /// Yalnız zemin: karolar, bölgeler ve mevsim boyası (nesnesiz)
    pub fn bare(&self) -> World {
        World {
            seed: self.seed,
            ground: self.ground.clone(),
            zones: self.zones.clone(),
            statics: Vec::new(),
            camp_from: None,
            grid: Vec::new(),
            cstart: Vec::new(),
            citems: Vec::new(),
            vehicle_spawns: Vec::new(),
            merchants: Vec::new(),
            snipers: Vec::new(),
            frozen: self.frozen,
            look: self.look,
        }
    }

    /// Yakında yanan ateş var mı
    pub fn fire_near(&self, x: f32, y: f32, r: f32) -> bool {
        let mut near = Vec::new();
        self.query(x - r, y - r, x + r, y + r, &mut near);
        near.iter().any(|&i| {
            let s = &self.statics[i as usize];
            s.kind == Kind::Fire && (s.x - x).hyp(s.y - y) < r
        })
    }

    /// Gölün içinde kalan nesneler kalkar; kıyıya saz, taş ve sandal gelir
    fn place_lakes(&mut self) {
        let mut statics = std::mem::take(&mut self.statics);
        let (hx, hy) = self.angler_camp();
        // akarsuyun kıyısını Region.rs kendisi dizer (köprüler suyun üstündedir)
        statics.retain(|s| {
            (s.x - hx).hyp(s.y - hy) > 4.2 * TILE
                && self.pool(s.x, s.y)
                    < -if matches!(s.kind, Kind::Deco) {
                        14.0
                    } else {
                        40.0
                    }
        });
        self.statics = statics;
        let mut rng = Rng::new(self.seed ^ 0x6A4E_0001);
        for (area, l) in LAKES.iter().enumerate() {
            let (x0, y0, x1, y1) = l.bounds();
            let mut boats = 0;
            // kıyıda büyüyen ve duran: saz (ya da yerine geçen), taş, tekne
            let (plants, stones, boat): (&[&str], &[&str], &str) = match area {
                crate::areas::DESERT => (
                    &["reeds", "reeds0", "reeds1", "d_desert_0"],
                    &["rock_sand0", "rock_sand1"],
                    "",
                ),
                crate::areas::HARBOR => (&[], &["rock_snow0", "rock_small2"], "d_harbor_5"),
                2 => (&["burnt_stump"], &["d_burnt_1", "rock_small1"], ""),
                crate::areas::FRONT => (&["reeds"], &["rock_small1", "rock_small2"], ""),
                crate::areas::HOME => (
                    &["reeds", "flower_daisy", "flower_lavender"],
                    &["rock_small1", "rock_small2"],
                    "",
                ),
                crate::areas::CITY => (&["reeds"], &["rock_small1", "rock_small2"], ""),
                _ => (
                    &["reeds", "reeds0", "reeds1", "reeds0"],
                    &["rock_small1", "rock_small2"],
                    "d_bswamp_1",
                ),
            };
            for _ in 0..900 {
                let (x, y) = (rng.range(x0, x1), rng.range(y0, y1));
                let (d, k, ph) = (
                    self.water(x, y),
                    rng.f32(),
                    rng.range(0.0, std::f32::consts::TAU),
                );
                if (-16.0..10.0).contains(&d) && k < 0.55 && !plants.is_empty() {
                    self.push(
                        plants[rng.below(plants.len() as u32) as usize],
                        Kind::Deco,
                        x,
                        y,
                        Shape::None,
                        0.0,
                        ph,
                    );
                } else if (-34.0..-8.0).contains(&d) && k < 0.72 {
                    self.push(
                        stones[rng.below(stones.len() as u32) as usize],
                        Kind::Deco,
                        x,
                        y,
                        Shape::None,
                        0.0,
                        ph,
                    );
                } else if (-20.0..0.0).contains(&d)
                    && boats < 2
                    && y > l.y * TILE
                    && !boat.is_empty()
                {
                    boats += 1;
                    self.push(
                        boat,
                        Kind::Prop,
                        x,
                        y,
                        Shape::Rect(0.9 * TILE, 0.35 * TILE),
                        0.0,
                        0.0,
                    );
                }
            }
            if area != crate::areas::FOREST {
                continue;
            }
            // kıyıda dalları suya sarkan söğütler ve nilüferli köşeler (şelalenin, iskelenin ve köprünün uzağında)
            let (fx, fy) = self.falls();
            let (mut willows, mut lilies): (Vec<(f32, f32)>, Vec<(f32, f32)>) = Default::default();
            for _ in 0..1400 {
                let (x, y) = (rng.range(x0, x1), rng.range(y0, y1));
                let d = self.water(x, y);
                let far =
                    |l: &[(f32, f32)], r: f32| l.iter().all(|p| (p.0 - x).hyp(p.1 - y) > r * TILE);
                if !far(&[(hx, hy)], 7.5)
                    || !far(&[(fx, fy)], 9.0)
                    || crate::region::bridge(x, y) < 3.0 * TILE
                    || (x - l.isle.0 * TILE).hyp(y - l.isle.1 * TILE) < 4.5 * TILE
                {
                    continue;
                }
                if (-58.0..-34.0).contains(&d) && willows.len() < 6 && far(&willows, 6.0) {
                    willows.push((x, y));
                } else if (4.0..26.0).contains(&d) && lilies.len() < 5 && far(&lilies, 5.0) {
                    lilies.push((x, y));
                }
            }
            for &(x, y) in &willows {
                self.statics.retain(|s| {
                    (s.x - x).hyp(s.y - y) > if s.kind == Kind::Tree { 3.0 } else { 1.0 } * TILE
                });
                self.push(
                    "willow",
                    Kind::Tree,
                    x,
                    y,
                    Shape::Circle(0.3 * TILE),
                    TREE_HP,
                    x,
                );
            }
            for &(x, y) in &lilies {
                self.push("lake_plants", Kind::Deco, x, y, Shape::None, 0.0, x);
            }
            // batı kıyısında (kampa bakan yan) balıkçının yeri: kulübe, ateş, kütük
            self.push(
                "lake_cabin",
                Kind::Building,
                hx - 3.0 * TILE,
                hy - 1.7 * TILE,
                Shape::Rect(1.7 * TILE, 0.8 * TILE),
                0.0,
                0.0,
            );
            self.push(
                "campfire",
                Kind::Fire,
                hx - 0.6 * TILE,
                hy + 1.7 * TILE,
                Shape::Circle(0.4 * TILE),
                0.0,
                0.0,
            );
            self.push(
                "log",
                Kind::Prop,
                hx - 2.3 * TILE,
                hy + 1.9 * TILE,
                Shape::Rect(0.6 * TILE, 0.2 * TILE),
                0.0,
                0.0,
            );
            // iskelenin ve kayığın yerinde kıyı taşı ile saz kalmaz
            self.statics.retain(|s| {
                let (dx, dy) = ((s.x - hx) / TILE, (s.y - hy) / TILE);
                !(0.6..10.0).contains(&dx) || !(-5.5..1.5).contains(&dy)
            });
            self.push(
                "lake_pier",
                Kind::Deco,
                hx + 3.0 * TILE,
                hy + 0.7 * TILE,
                Shape::None,
                0.0,
                0.0,
            );
            self.push(
                "lake_boat",
                Kind::Prop,
                hx + 7.3 * TILE,
                hy - 2.1 * TILE,
                Shape::None,
                0.0,
                0.0,
            );
            // kuzey kıyısında büyük şelale; arkasında suyun geldiği sırtı örten çamlar
            let (foot, deep) = (fy + 44.0, 3.4 * TILE);
            self.statics.retain(|s| {
                (s.x - fx).abs() > 7.2 * TILE || s.y < foot - 8.4 * TILE || s.y > foot + 1.2 * TILE
            });
            for (k, dx) in [-5.6f32, -4.6, -3.6, 3.4, 4.4, 5.4].iter().enumerate() {
                let y = foot - 2.0 * deep - (0.5 + (k * 5 % 3) as f32 * 0.55) * TILE;
                self.push(
                    ["pine2", "pine0", "pine1"][k % 3],
                    Kind::Tree,
                    fx + dx * TILE,
                    y,
                    Shape::Circle(0.28 * TILE),
                    TREE_HP,
                    k as f32 * 0.7,
                );
            }
            self.push(
                "waterfall",
                Kind::Building,
                fx,
                foot - deep,
                Shape::Rect(4.7 * TILE, deep),
                0.0,
                0.0,
            );
            // adacıkta tek yaşlı ağaç
            self.push(
                "oak2",
                Kind::Tree,
                l.isle.0 * TILE,
                l.isle.1 * TILE,
                Shape::Circle(0.28 * TILE),
                TREE_HP,
                0.4,
            );
        }
    }

    /// Derine giren daireyi kıyıya iter (donmuş gölde serbest)
    fn resolve_water(&self, x: &mut f32, y: &mut f32) -> bool {
        // köprünün üstünde su engel değildir; yanından suya inilmez
        let wet = |x: f32, y: f32| {
            if self.frozen {
                -1.0e6
            } else {
                (self.water(x, y) - WADE).min(crate::region::bridge(x, y) + 12.0)
            }
        };
        // güney kenarının uzun ağaçları yukarı taşar: sınır onların gövdesinden önce gelir, oyuncu yaprakların altında kaybolmaz
        let shut = |x: f32, y: f32| {
            wet(x, y)
                .max(crate::region::rim(self.seed, x, y))
                .max(crate::region::rim(self.seed, x, y + 2.6 * TILE))
        };
        let deep = shut(*x, *y);
        if deep <= 0.0 {
            return false;
        }
        let e = 12.0;
        let gx = shut(*x + e, *y) - shut(*x - e, *y);
        let gy = shut(*x, *y + e) - shut(*x, *y - e);
        let g = gx.hyp(gy).max(0.01);
        *x -= gx / g * deep;
        *y -= gy / g * deep;
        true
    }

    pub fn zone(&self, x: f32, y: f32) -> Zone {
        let tx = ((x / TILE) as usize).min(MAP_TILES - 1);
        let ty = ((y / TILE) as usize).min(MAP_TILES - 1);
        ZONES_ALL[self.zones[ty * MAP_TILES + tx] as usize]
    }

    pub fn ground_at(&self, tx: usize, ty: usize) -> u8 {
        self.ground[ty.min(MAP_TILES - 1) * MAP_TILES + tx.min(MAP_TILES - 1)]
    }

    /// Tüccarın çevresindeki NPC'lerin yanına iş nesneleri: görev panosu, sağlık masası, köpek kulübesi, benzin pompası.
    /// (NPC'ler Game.rs'de tüccara göre metre cinsinden yerleşir: görevci +2.6/+1.2, doktor -2.6/+1.2, tamirci +4.8/+2.8,
    /// eğitmen -4.8/+2.8; nesneler onların arkasında.)
    fn camp_props(&mut self, mx: f32, my: f32) {
        let u = crate::data::PX_PER_M;
        for (name, ox, oy, w, h) in [
            ("quest_board", 2.6, -0.2, 0.6, 0.2),
            ("med_station", -2.6, -0.1, 0.4, 0.25),
            // yakıt ve şarj sağda: ateşin üstüne ve önüne binmez
            ("fuel_pump", 9.8, -0.5, 0.3, 0.3),
        ] {
            self.push(
                name,
                Kind::Prop,
                mx + ox * u,
                my + oy * u,
                Shape::Rect(w * u, h * u),
                0.0,
                0.0,
            );
        }
    }

    pub(crate) fn push(
        &mut self,
        name: &str,
        kind: Kind,
        x: f32,
        y: f32,
        shape: Shape,
        hp: f32,
        phase: f32,
    ) {
        let (name, shape) = v10_variant(name, x, y, shape);
        debug_assert!(STATIC_NAMES.contains(&name), "çizimi olmayan nesne: {name}");
        // V21: yerde kırılan sandık yok (sandıklar yalnız kişisel üstedeki depo sandıkları): eski ganimet sandıkları ve
        // süs sandıkları çimene döner (dizinler değişmesin diye aynı sırada kalır)
        let (name, kind, shape, hp) = if kind == Kind::Crate || name.starts_with("chest_") {
            ("grass2", Kind::Deco, shape, 0.0)
        } else {
            (name, kind, shape, hp)
        };
        // V20: çöldeki kaktüs (kuru ağacın çöl hâli) kesilmez: kırılmaz süs
        let kind = if name == "d_desert_0" {
            Kind::Prop
        } else {
            kind
        };
        // V11: ağaç ve kaya 500 can (vuruş gücü alete bağlı, bkz. Game::hit_static)
        let hp = if matches!(kind, Kind::Tree | Kind::Rock) {
            TREE_HP
        } else {
            hp
        };
        let sort_off = match shape {
            // üstünde yürünenler (pist, köprü, iskele) her şeyin altında çizilir
            _ if name == "helipad" || name == "lake_pier" || name.starts_with("bridge_") => -1.0e7,
            Shape::Rect(_, hh) if kind == Kind::Building => hh,
            _ => 0.0,
        };
        self.statics.push(Static {
            sprite: sprite(name),
            kind,
            x,
            y,
            shape,
            hp,
            max_hp: hp,
            broken: false,
            respawn: 0.0,
            shake: 0.0,
            phase,
            sort_off,
        });
    }

    fn free(&self, x: f32, y: f32, r: f32) -> bool {
        // sadece üretim sırasında: yakın büyük nesne var mı?
        let gx = ((x / GRID_CELL) as usize).min(GRID_N - 1);
        let gy = ((y / GRID_CELL) as usize).min(GRID_N - 1);
        let _ = (gx, gy);
        self.statics.iter().rev().take(400).all(|s| match s.shape {
            Shape::None => true,
            Shape::Circle(sr) => (s.x - x).hyp(s.y - y) > sr + r,
            Shape::Rect(hw, hh) => (x - s.x).abs() > hw + r || (y - s.y).abs() > hh + r,
        })
    }

    pub fn generate(seed: u64) -> World {
        let n = MAP_TILES;
        let mut rng = Rng::new(seed);
        let mut w = World {
            seed,
            ground: vec![0; n * n],
            zones: vec![0; n * n],
            statics: Vec::new(),
            grid: Vec::new(),
            cstart: Vec::new(),
            citems: Vec::new(),
            vehicle_spawns: Vec::new(),
            merchants: Vec::new(),
            snipers: Vec::new(),
            frozen: false,
            camp_from: None,
            look: Default::default(),
        };
        // ---- bölgeler ve zemin
        for ty in 0..n {
            for tx in 0..n {
                let z = zone_at_tile(tx, ty);
                w.zones[ty * n + tx] = ZONES_ALL.iter().position(|q| *q == z).unwrap() as u8;
                let fx = tx as f32;
                let fy = ty as f32;
                let g = match z {
                    Zone::Camp => {
                        let d = ((fx - 180.0).powi(2) + (fy - 300.0).powi(2)).sqrt();
                        if d < 6.0 {
                            ground::GRAVEL
                        } else if d < 9.0 {
                            ground::DIRT
                        } else {
                            ground::GRASS
                        }
                    }
                    // Başlangıç Ormanı'nın zeminini region::place boyar
                    Zone::Swamp | Zone::Forest | Zone::DeepForest => ground::GRASS,
                    Zone::Outpost => {
                        let near = LANDMARKS
                            .iter()
                            .filter(|l| l.safe)
                            .map(|l| (fx - l.tx).hyp(fy - l.ty))
                            .fold(99.0f32, f32::min);
                        if near < 3.0 {
                            ground::GRAVEL
                        } else {
                            ground::DIRT
                        }
                    }
                    Zone::BurntForest => {
                        // kül zemin; aralarda kurumuş çimen ve toprak lekeleri
                        let d = fbm(seed ^ 0xB1, fx / 10.0, fy / 10.0);
                        if d > 0.64 {
                            ground::DIRT
                        } else if d < 0.26 {
                            ground::DRY_GRASS
                        } else {
                            ground::ASH
                        }
                    }
                    Zone::Desert if region_road(tx, ty).0 => ground::DESERT_ROAD,
                    Zone::Military | Zone::Harbor if region_road(tx, ty).0 => ground::ASPHALT,
                    Zone::Desert => {
                        let d = fbm(seed ^ 0xDE5, fx / 12.0, fy / 12.0);
                        if d > 0.62 {
                            ground::DIRT
                        } else if d < 0.3 {
                            ground::GRAVEL
                        } else {
                            ground::DRY_GRASS
                        }
                    }
                    Zone::BlackSwamp => {
                        let m = fbm(seed ^ 0xB5, fx / 8.0, fy / 8.0);
                        if m > 0.4 {
                            ground::SWAMP
                        } else if m > 0.3 {
                            ground::MUD
                        } else {
                            ground::DARK_GRASS
                        }
                    }
                    Zone::Military => {
                        let d = fbm(seed ^ 0x3171, fx / 9.0, fy / 9.0);
                        if d > 0.62 {
                            ground::BASE_DIRT
                        } else if d > 0.42 {
                            ground::GRAVEL
                        } else {
                            ground::DRY_GRASS
                        }
                    }
                    Zone::Front => {
                        // savaş alanı: çamurlu toprak, çakıl, yanık çimen
                        let d = fbm(seed ^ 0xF407, fx / 10.0, fy / 10.0);
                        if d > 0.6 {
                            ground::BASE_DIRT
                        } else if d > 0.45 {
                            ground::MUD
                        } else if d > 0.3 {
                            ground::GRAVEL
                        } else {
                            ground::DRY_GRASS
                        }
                    }
                    Zone::Harbor => {
                        let d = fbm(seed ^ 0x4A2, fx / 9.0, fy / 9.0);
                        if d > 0.3 {
                            ground::SNOW_DOCK
                        } else {
                            ground::GRAVEL
                        }
                    }
                    Zone::Home => {
                        let (cx, cy) = (
                            (HOME_X0 + HOME_X1) as f32 / 2.0,
                            (HOME_Y0 + HOME_Y1) as f32 / 2.0,
                        );
                        // ateşin çevresi taş döşeli; kulübeye, kuyuya ve göle taştan patika gider
                        let wob = fbm(seed ^ 0x40E, fx / 3.0, fy / 3.0) - 0.5;
                        let path = |ax: f32, ay: f32, bx: f32, by: f32| {
                            let (dx, dy) = (bx - ax, by - ay);
                            let k = (((fx - cx - ax) * dx + (fy - cy - ay) * dy)
                                / (dx * dx + dy * dy))
                                .clamp(0.0, 1.0);
                            (fx - cx - ax - dx * k).hyp(fy - cy - ay - dy * k)
                        };
                        let yard = ((fx - cx) / 1.15).hyp(fy - cy - 0.8) - 3.9;
                        let walk = path(-1.0, -1.0, -4.4, -4.2)
                            .min(path(-2.0, 1.4, -8.4, 2.9))
                            .min(path(2.0, 2.0, 5.2, 4.6))
                            - 0.9;
                        if yard.min(walk) + wob * 1.6 < 0.0 {
                            ground::BASE_DIRT
                        } else {
                            ground::GRASS
                        }
                    }
                    Zone::Deep if fx < crate::areas::SQUARES[crate::areas::DEEP].0 => {
                        crate::opening::ground_at(fx, fy)
                    }
                    Zone::Deep => crate::deep::ground_at(fx, fy),
                    Zone::Wall => ground::CONCRETE,
                    Zone::SafeCity => ground::CONCRETE,
                    Zone::BossArena => ground::CONCRETE,
                    Zone::Suburb | Zone::Downtown | Zone::Industrial => {
                        if road_x(tx) || road_y(ty) {
                            ground::ASPHALT
                        } else if (tx >= 6 && road_x(tx - 2))
                            || road_x(tx + 2)
                            || (ty >= 2 && road_y(ty - 2))
                            || road_y(ty + 2)
                            || road_x(tx + 1)
                            || (tx >= 1 && road_x(tx - 1))
                            || road_y(ty + 1)
                            || (ty >= 1 && road_y(ty - 1))
                        {
                            ground::SIDEWALK
                        } else if z == Zone::Industrial {
                            if fbm(seed ^ 0x77, fx / 8.0, fy / 8.0) > 0.6 {
                                ground::DIRT
                            } else {
                                ground::CONCRETE
                            }
                        } else if z == Zone::Downtown {
                            ground::CONCRETE
                        } else if fbm(seed ^ 0x99, fx / 10.0, fy / 10.0) > 0.7 {
                            ground::DRY_GRASS
                        } else {
                            ground::GRASS
                        }
                    }
                };
                w.ground[ty * n + tx] = g;
            }
        }
        let carve = |w: &mut World,
                     x0: f32,
                     y0: f32,
                     x1: f32,
                     y1: f32,
                     wid: i32,
                     mat: u8,
                     rng: &mut Rng| {
            let steps = ((x1 - x0).hyp(y1 - y0) * 1.5) as i32;
            let mut wob = 0.0f32;
            for i in 0..=steps {
                let t = i as f32 / steps.max(1) as f32;
                wob += rng.range(-0.3, 0.3);
                wob *= 0.95;
                let x = x0 + (x1 - x0) * t + wob;
                let y = y0 + (y1 - y0) * t;
                for oy in -wid..=wid {
                    for ox in -wid..=wid {
                        let tx = (x as i32 + ox).clamp(1, n as i32 - 2) as usize;
                        let ty = (y as i32 + oy).clamp(1, n as i32 - 2) as usize;
                        if zone_at_tile(tx, ty) != Zone::Wall {
                            w.ground[ty * n + tx] = mat;
                        }
                    }
                }
            }
        };
        carve(
            &mut w,
            180.0,
            146.0,
            180.0,
            120.0,
            1,
            ground::ASPHALT,
            &mut rng,
        );

        w.place_city(&mut rng);
        w.place_camp();
        w.place_gardens(&mut rng);
        w.place_regions(&mut rng);
        // V15: buradan önceki nesneler eski dünyanın içeriği (Cephe karesine düşenler kırpılır)
        let old_content = w.statics.len();
        w.place_posts();
        w.place_home();
        crate::deep::place(&mut w);
        crate::opening::place(&mut w);
        w.place_bases();
        // V11 (sona eklenir: önceki nesnelerin sıra numaraları değişmez)
        w.place_border();
        w.place_front();
        w.crop_to_squares(old_content);
        w.strip_borders();
        w.regionize_ground();
        w.place_region_art();
        // Siren Meydanı açık bir meydandır
        let (sx, sy) = landmark("square").pos();
        w.statics.retain(|s| (s.x - sx).hyp(s.y - sy) > 8.5 * TILE);
        w.settle();
        crate::region::place(&mut w);
        // SUV oyundan kaldırıldı: doğduğu yerlerde iki kişilik araba durur (indeks 3 yalnız yer tutucu)
        for v in w.vehicle_spawns.iter_mut() {
            if v.0 == 3 {
                v.0 = 2;
            }
        }
        w.place_lakes();
        w.build_grid();
        w
    }

    fn place_city(&mut self, rng: &mut Rng) {
        let t = TILE;
        // sur duvarı (kapı boşluklu)
        let mut x = 2.0;
        while x < OLD_TILES as f32 - 2.0 {
            let cx = x + 2.0;
            if !(cx > GATE_X0 as f32 - 1.0 && cx < GATE_X1 as f32 + 1.0) {
                self.push(
                    "wall_x",
                    Kind::Prop,
                    cx * t,
                    (WALL_Y as f32 + 1.0) * t,
                    Shape::Rect(2.0 * t, 0.4 * t),
                    0.0,
                    0.0,
                );
            }
            x += 4.0;
        }
        self.push(
            "gate",
            Kind::Gate,
            180.0 * t,
            (WALL_Y as f32 + 1.0) * t,
            Shape::Rect(4.0 * t, 0.5 * t),
            0.0,
            0.0,
        );
        for gx in [GATE_X0 as f32 - 1.5, GATE_X1 as f32 + 1.5] {
            self.push(
                "tower",
                Kind::Tower,
                gx * t,
                (WALL_Y as f32 + 2.5) * t,
                Shape::Rect(1.2 * t, 1.2 * t),
                0.0,
                0.0,
            );
            self.snipers.push((gx * t, (WALL_Y as f32 + 2.5) * t));
        }
        // güvenli bölge duvarları (orta açıklıklı)
        let (x0, x1, y0, y1) = (
            SAFE_X0 as f32,
            SAFE_X1 as f32,
            SAFE_Y0 as f32,
            SAFE_Y1 as f32,
        );
        let mut x = x0;
        while x < x1 {
            let cx = x + 2.0;
            if (cx - 180.0).abs() > 4.0 {
                self.push(
                    "wall_x",
                    Kind::Prop,
                    cx * t,
                    y0 * t,
                    Shape::Rect(2.0 * t, 0.4 * t),
                    0.0,
                    0.0,
                );
                self.push(
                    "wall_x",
                    Kind::Prop,
                    cx * t,
                    y1 * t,
                    Shape::Rect(2.0 * t, 0.4 * t),
                    0.0,
                    0.0,
                );
            }
            x += 4.0;
        }
        let mut y = y0;
        while y < y1 {
            let cy = y + 2.0;
            if (cy - 132.0).abs() > 4.0 {
                self.push(
                    "wall_z",
                    Kind::Prop,
                    x0 * t,
                    cy * t,
                    Shape::Rect(0.4 * t, 2.0 * t),
                    0.0,
                    0.0,
                );
                self.push(
                    "wall_z",
                    Kind::Prop,
                    x1 * t,
                    cy * t,
                    Shape::Rect(0.4 * t, 2.0 * t),
                    0.0,
                    0.0,
                );
            }
            y += 4.0;
        }
        for (cx, cy) in [
            (x0 + 2.0, y0 + 2.0),
            (x1 - 2.0, y0 + 2.0),
            (x0 + 2.0, y1 - 2.0),
            (x1 - 2.0, y1 - 2.0),
        ] {
            self.push(
                "tower",
                Kind::Tower,
                cx * t,
                cy * t,
                Shape::Rect(1.2 * t, 1.2 * t),
                0.0,
                0.0,
            );
            self.snipers.push((cx * t, cy * t));
        }
        // güvenli bölge içi: tüccar, çadırlar, kum torbaları, lambalar
        self.push(
            "stall",
            Kind::Stall,
            172.0 * t,
            128.0 * t,
            Shape::Rect(1.3 * t, 0.6 * t),
            0.0,
            0.0,
        );
        self.merchants.push((172.0 * t, 129.5 * t));
        self.camp_props(172.0 * t, 129.5 * t);
        // iki konak yeri: ateşin arkasında yan yana iki çadır
        for cx in [166.0, 194.0] {
            self.push(
                "campfire",
                Kind::Fire,
                cx * t,
                138.8 * t,
                Shape::Circle(0.5 * t),
                0.0,
                0.0,
            );
        }
        for (cx, cy) in [
            (163.6, 136.4),
            (168.4, 136.4),
            (191.6, 136.4),
            (196.4, 136.4),
        ] {
            self.push(
                "tent",
                Kind::Prop,
                cx * t,
                cy * t,
                Shape::Rect(1.1 * t, 1.1 * t),
                0.0,
                0.0,
            );
        }
        for (cx, cy) in [
            (176.0, 136.0),
            (184.0, 136.0),
            (176.0, 122.0),
            (184.0, 122.0),
        ] {
            self.push(
                "lamp",
                Kind::Lamp,
                cx * t,
                cy * t,
                Shape::Circle(0.15 * t),
                0.0,
                0.0,
            );
        }
        self.push(
            "sandbags",
            Kind::Prop,
            180.0 * t,
            143.0 * t,
            Shape::Rect(1.4 * t, 0.35 * t),
            0.0,
            0.0,
        );
        self.vehicle_spawns.push((3, 192.0 * t, 141.0 * t, 0.0));

        // şehir blokları
        let mut by = 6usize;
        while by + 30 <= WALL_Y {
            let mut bx = 8usize;
            while bx + 34 <= OLD_TILES {
                let cx0 = (bx + 6) as f32;
                let cy0 = (by + 6) as f32;
                let cx1 = (bx + 32) as f32;
                let cy1 = (by + 28) as f32;
                let mid_x = (cx0 + cx1) / 2.0;
                let mid_y = (cy0 + cy1) / 2.0;
                let zone = zone_at_tile(mid_x as usize, mid_y as usize);
                if zone == Zone::SafeCity
                    || zone == Zone::Wall
                    || (bx as f32 + 17.0 - 180.0).abs() < 22.0
                        && (by as f32 + 15.0 - 132.0).abs() < 18.0
                {
                    bx += 34;
                    continue;
                }
                match zone {
                    Zone::Suburb => {
                        for (hx, hy) in [
                            (cx0 + 5.0, cy0 + 5.0),
                            (cx1 - 5.0, cy0 + 5.0),
                            (cx0 + 5.0, cy1 - 5.0),
                            (cx1 - 5.0, cy1 - 5.0),
                        ] {
                            if rng.chance(0.85) {
                                let k = rng.below(3);
                                self.push(
                                    ["house0", "house1", "house2"][k as usize],
                                    Kind::Building,
                                    hx * t,
                                    hy * t,
                                    Shape::Rect(3.3 * t, 2.7 * t),
                                    0.0,
                                    0.0,
                                );
                                self.push(
                                    "fence",
                                    Kind::Prop,
                                    hx * t,
                                    (hy + 4.2) * t,
                                    Shape::Rect(1.5 * t, 0.1 * t),
                                    0.0,
                                    0.0,
                                );
                            }
                        }
                        self.scatter_city_props(rng, cx0, cy0, cx1, cy1, zone);
                    }
                    Zone::Downtown => {
                        self.push(
                            if rng.chance(0.5) {
                                "apartment0"
                            } else {
                                "apartment1"
                            },
                            Kind::Building,
                            (cx0 + 7.0) * t,
                            (cy0 + 6.0) * t,
                            Shape::Rect(4.9 * t, 3.5 * t),
                            0.0,
                            0.0,
                        );
                        self.push(
                            if rng.chance(0.5) { "shop0" } else { "shop1" },
                            Kind::Building,
                            (cx1 - 6.0) * t,
                            (cy0 + 6.0) * t,
                            Shape::Rect(3.7 * t, 2.9 * t),
                            0.0,
                            0.0,
                        );
                        self.push(
                            if rng.chance(0.5) {
                                "apartment1"
                            } else {
                                "apartment0"
                            },
                            Kind::Building,
                            mid_x * t,
                            (cy1 - 5.0) * t,
                            Shape::Rect(4.9 * t, 3.5 * t),
                            0.0,
                            0.0,
                        );
                        self.scatter_city_props(rng, cx0, cy0, cx1, cy1, zone);
                    }
                    Zone::Industrial | Zone::BossArena => {
                        if zone == Zone::Industrial {
                            let b = if rng.chance(0.5) { "police" } else { "gas" };
                            self.push(
                                b,
                                Kind::Building,
                                (cx0 + 6.0) * t,
                                (cy0 + 6.0) * t,
                                if b == "gas" {
                                    Shape::Rect(1.5 * t, 1.0 * t)
                                } else {
                                    Shape::Rect(3.7 * t, 2.9 * t)
                                },
                                0.0,
                                0.0,
                            );
                        }
                        self.scatter_city_props(rng, cx0, cy0, cx1, cy1, zone);
                    }
                    _ => {}
                }
                bx += 34;
            }
            by += 30;
        }
        // yol kenarı lambalar
        let mut y = 8usize;
        while y < WALL_Y {
            let mut x = 8usize;
            while x < OLD_TILES - 4 {
                if road_y(y) && x.is_multiple_of(24) && zone_at_tile(x, y) != Zone::SafeCity {
                    self.push(
                        "lamp",
                        Kind::Lamp,
                        x as f32 * t,
                        (y as f32 - 2.2) * t,
                        Shape::Circle(0.15 * t),
                        0.0,
                        0.0,
                    );
                }
                x += 1;
            }
            y += 30;
        }
        // araç doğuşları
        for _ in 0..4 {
            self.vehicle_spawns.push((
                1,
                rng.range(20.0, 340.0) * t,
                rng.range(95.0, 145.0) * t,
                rng.range(0.0, std::f32::consts::TAU),
            ));
        }
        for _ in 0..4 {
            self.vehicle_spawns.push((
                2,
                rng.range(20.0, 340.0) * t,
                rng.range(45.0, 88.0) * t,
                rng.range(0.0, std::f32::consts::TAU),
            ));
        }
        for _ in 0..3 {
            self.vehicle_spawns.push((
                3,
                rng.range(20.0, 270.0) * t,
                rng.range(8.0, 38.0) * t,
                rng.range(0.0, std::f32::consts::TAU),
            ));
        }
    }

    fn scatter_city_props(
        &mut self,
        rng: &mut Rng,
        x0: f32,
        y0: f32,
        x1: f32,
        y1: f32,
        zone: Zone,
    ) {
        let t = TILE;
        let count = match zone {
            Zone::Suburb => 6,
            Zone::Downtown => 8,
            _ => 12,
        };
        for _ in 0..count {
            let x = rng.range(x0, x1) * t;
            let y = rng.range(y0, y1) * t;
            if !self.free(x, y, 1.2 * t) {
                continue;
            }
            let r = rng.f32();
            match zone {
                Zone::Suburb => {
                    if r < 0.35 {
                        self.push(
                            ["oak0", "oak1", "birch0"][rng.below(3) as usize],
                            Kind::Tree,
                            x,
                            y,
                            Shape::Circle(0.3 * t),
                            50.0,
                            rng.range(0.0, std::f32::consts::TAU),
                        );
                    } else if r < 0.6 {
                        self.push(
                            ["bush0", "bush1", "bush4"][rng.below(3) as usize],
                            Kind::Bush,
                            x,
                            y,
                            Shape::None,
                            1.0,
                            rng.range(0.0, std::f32::consts::TAU),
                        );
                    } else if r < 0.75 {
                        self.push(
                            "chest_wood",
                            Kind::Crate,
                            x,
                            y,
                            Shape::Circle(0.45 * t),
                            30.0,
                            0.0,
                        );
                    } else if r < 0.88 {
                        self.push("trash", Kind::Prop, x, y, Shape::Circle(0.4 * t), 0.0, 0.0);
                    } else {
                        self.push(
                            if rng.chance(0.5) { "wreck0" } else { "wreck1" },
                            Kind::Prop,
                            x,
                            y,
                            Shape::Rect(0.9 * t, 2.0 * t),
                            0.0,
                            0.0,
                        );
                    }
                }
                Zone::Downtown => {
                    if r < 0.3 {
                        self.push(
                            if rng.chance(0.5) { "wreck0" } else { "wreck1" },
                            Kind::Prop,
                            x,
                            y,
                            Shape::Rect(0.9 * t, 2.0 * t),
                            0.0,
                            0.0,
                        );
                    } else if r < 0.5 {
                        self.push(
                            "chest_wood",
                            Kind::Crate,
                            x,
                            y,
                            Shape::Circle(0.45 * t),
                            30.0,
                            0.0,
                        );
                    } else if r < 0.7 {
                        self.push("trash", Kind::Prop, x, y, Shape::Circle(0.4 * t), 0.0, 0.0);
                    } else if r < 0.85 {
                        self.push("rock_small1", Kind::Deco, x, y, Shape::None, 0.0, 0.0);
                    } else {
                        self.push("barrel", Kind::Prop, x, y, Shape::Circle(0.3 * t), 0.0, 0.0);
                    }
                }
                _ => {
                    if r < 0.3 {
                        self.push(
                            "chest_mil",
                            Kind::Crate,
                            x,
                            y,
                            Shape::Circle(0.45 * t),
                            40.0,
                            0.0,
                        );
                    } else if r < 0.5 {
                        self.push(
                            if rng.chance(0.5) {
                                "barrel_tox"
                            } else {
                                "barrel"
                            },
                            Kind::Prop,
                            x,
                            y,
                            Shape::Circle(0.3 * t),
                            0.0,
                            0.0,
                        );
                    } else if r < 0.7 {
                        self.push(
                            if rng.chance(0.5) { "wreck0" } else { "wreck1" },
                            Kind::Prop,
                            x,
                            y,
                            Shape::Rect(0.9 * t, 2.0 * t),
                            0.0,
                            0.0,
                        );
                    } else if r < 0.85 {
                        self.push(
                            "sandbags",
                            Kind::Prop,
                            x,
                            y,
                            Shape::Rect(1.4 * t, 0.35 * t),
                            0.0,
                            0.0,
                        );
                    } else {
                        self.push(
                            "dead0",
                            Kind::Tree,
                            x,
                            y,
                            Shape::Circle(0.25 * t),
                            25.0,
                            0.0,
                        );
                    }
                }
            }
        }
    }

    /// Kamp: ateş, tüccar yeri, çadırlar
    fn place_camp(&mut self) {
        let t = TILE;
        // kamp
        let (cx, cy) = CAMP;
        self.push(
            "campfire",
            Kind::Fire,
            cx,
            cy,
            Shape::Circle(0.6 * t),
            0.0,
            0.0,
        );
        self.push(
            "stall",
            Kind::Stall,
            cx - 4.0 * t,
            cy - 3.0 * t,
            Shape::Rect(1.3 * t, 0.6 * t),
            0.0,
            0.0,
        );
        self.merchants.push((cx - 4.0 * t, cy - 1.6 * t));
        self.camp_props(cx - 4.0 * t, cy - 1.6 * t);
        // çadırlar, oturma yeri ve kulübe: Region.rs CORNERS
    }

    fn place_gardens(&mut self, rng: &mut Rng) {
        let t = TILE;
        // şehir bahçelerine ot
        for _ in 0..4000 {
            let x = rng.range(4.0, 356.0) * t;
            let y = rng.range(4.0, WALL_Y as f32 - 2.0) * t;
            let g = self.ground_at((x / t) as usize, (y / t) as usize);
            if g == ground::GRASS || g == ground::DRY_GRASS {
                self.push(
                    ["grass0", "grass2", "grass3"][rng.below(3) as usize],
                    Kind::Deco,
                    x,
                    y,
                    Shape::None,
                    0.0,
                    rng.range(0.0, std::f32::consts::TAU),
                );
            }
        }
    }

    /// Statikleri bir dikdörtgenden (karo) temizler (karakol, üs, kişisel üs alanı açmak için).
    fn clear_tiles(&mut self, x0: f32, y0: f32, x1: f32, y1: f32) {
        let t = TILE;
        self.statics
            .retain(|s| !(s.x >= x0 * t && s.x <= x1 * t && s.y >= y0 * t && s.y <= y1 * t));
    }

    /// V8 bölgeleri: yanık orman (kömürleşmiş ağaçlar), kara bataklık, çöl otoyolu (enkazlar), askeri bölge, donmuş liman.
    fn place_regions(&mut self, rng: &mut Rng) {
        let t = TILE;
        let cell = 2.8 * t;
        let n = (WORLD_PX / cell) as i32;
        let tau = std::f32::consts::TAU;
        let avoid = |x: f32, y: f32| -> bool {
            let (tx, ty) = ((x / t) as usize, (y / t) as usize);
            if tx >= WORLD_TILES || ty >= WORLD_TILES || in_home_tile(tx, ty) {
                return true;
            }
            if base_defs().iter().any(|b| {
                (x / t - b.tx).abs() < BASE_HALF + 3.0 && (y / t - b.ty).abs() < BASE_HALF + 3.0
            }) {
                return true;
            }
            LANDMARKS
                .iter()
                .filter(|l| l.safe)
                .any(|l| (x / t - l.tx).hyp(y / t - l.ty) < l.r + 2.0)
        };
        for gy in 0..n {
            for gx in 0..n {
                let x = (gx as f32 + rng.range(0.15, 0.85)) * cell;
                let y = (gy as f32 + rng.range(0.15, 0.85)) * cell;
                let (tx, ty) = ((x / t) as usize, (y / t) as usize);
                if tx >= WORLD_TILES || ty >= WORLD_TILES || (tx < OLD_TILES && ty < OLD_TILES) {
                    continue;
                }
                let border = tx < 3 || ty < 3 || tx > WORLD_TILES - 4 || ty > WORLD_TILES - 4;
                if border || avoid(x, y) || region_road(tx, ty).0 {
                    continue;
                }
                let z = zone_at_tile(tx, ty);
                let r = rng.f32();
                let ph = rng.range(0.0, tau);
                match z {
                    Zone::BurntForest => {
                        let dens = fbm(self.seed ^ 0xB2, x / 800.0, y / 800.0);
                        let p_tree = ((dens - 0.3) * 1.1).clamp(0.08, 0.5);
                        if r < p_tree {
                            self.push(
                                ["burnt_tree", "dead1"][rng.below(2) as usize],
                                Kind::Tree,
                                x,
                                y,
                                Shape::Circle(0.22 * t),
                                25.0,
                                ph,
                            );
                        } else if r < p_tree + 0.05 {
                            self.push(
                                "log",
                                Kind::Prop,
                                x,
                                y,
                                Shape::Rect(1.0 * t, 0.25 * t),
                                0.0,
                                0.0,
                            );
                        } else if r < p_tree + 0.08 {
                            self.push(
                                ["rock_big0", "rock_big1"][rng.below(2) as usize],
                                Kind::Rock,
                                x,
                                y,
                                Shape::Circle(0.55 * t),
                                60.0,
                                0.0,
                            );
                        } else if r < p_tree + 0.14 {
                            self.push("burnt_stump", Kind::Deco, x, y, Shape::None, 0.0, ph);
                        } else if r < p_tree + 0.2 {
                            self.push(
                                ["rock_small1", "rock_small2", "grass2"][rng.below(3) as usize],
                                Kind::Deco,
                                x,
                                y,
                                Shape::None,
                                0.0,
                                ph,
                            );
                        } else if r < p_tree + 0.21 {
                            self.push(
                                "chest_wood",
                                Kind::Crate,
                                x,
                                y,
                                Shape::Circle(0.45 * t),
                                30.0,
                                0.0,
                            );
                        }
                    }
                    Zone::BlackSwamp => {
                        if r < 0.2 {
                            let name = if rng.chance(0.55) {
                                ["dead0", "dead1"][rng.below(2) as usize]
                            } else {
                                ["birch1", "oak2"][rng.below(2) as usize]
                            };
                            let hp = if name.starts_with("dead") { 25.0 } else { 65.0 };
                            self.push(name, Kind::Tree, x, y, Shape::Circle(0.24 * t), hp, ph);
                        } else if r < 0.36 {
                            for _ in 0..rng.below(3) + 1 {
                                let (dx, dy) = (
                                    x + rng.range(-cell * 0.4, cell * 0.4),
                                    y + rng.range(-cell * 0.4, cell * 0.4),
                                );
                                self.push(
                                    ["reeds", "mushrooms0", "mushrooms1"][rng.below(3) as usize],
                                    Kind::Deco,
                                    dx,
                                    dy,
                                    Shape::None,
                                    0.0,
                                    ph,
                                );
                            }
                        } else if r < 0.39 {
                            self.push(
                                ["bush2", "bush3"][rng.below(2) as usize],
                                Kind::Bush,
                                x,
                                y,
                                Shape::None,
                                1.0,
                                ph,
                            );
                        } else if r < 0.4 {
                            if (gx + gy) % 3 == 0 {
                                self.push(
                                    "swamp_shack",
                                    Kind::Building,
                                    x,
                                    y,
                                    Shape::Rect(2.0 * t, 1.5 * t),
                                    0.0,
                                    0.0,
                                );
                            } else {
                                self.push(
                                    "barrel_tox",
                                    Kind::Prop,
                                    x,
                                    y,
                                    Shape::Circle(0.3 * t),
                                    0.0,
                                    0.0,
                                );
                            }
                        } else if r < 0.41 {
                            self.push(
                                "chest_wood",
                                Kind::Crate,
                                x,
                                y,
                                Shape::Circle(0.45 * t),
                                30.0,
                                0.0,
                            );
                        }
                    }
                    Zone::Desert => {
                        if r < 0.03 {
                            let nm =
                                ["desert_wreck", "rock_big1", "rock_big2"][rng.below(3) as usize];
                            if nm == "desert_wreck" {
                                self.push(
                                    nm,
                                    Kind::Prop,
                                    x,
                                    y,
                                    Shape::Rect(2.0 * t, 0.9 * t),
                                    0.0,
                                    0.0,
                                );
                            } else {
                                self.push(nm, Kind::Rock, x, y, Shape::Circle(0.55 * t), 60.0, 0.0);
                            }
                        } else if r < 0.1 {
                            self.push(
                                ["rock_small1", "rock_small2", "grass2"][rng.below(3) as usize],
                                Kind::Deco,
                                x,
                                y,
                                Shape::None,
                                0.0,
                                ph,
                            );
                        } else if r < 0.12 {
                            self.push("dead1", Kind::Tree, x, y, Shape::Circle(0.22 * t), 25.0, ph);
                        } else if r < 0.135 {
                            self.push("bush4", Kind::Bush, x, y, Shape::None, 1.0, ph);
                        } else if r < 0.142 {
                            self.push(
                                "chest_wood",
                                Kind::Crate,
                                x,
                                y,
                                Shape::Circle(0.45 * t),
                                30.0,
                                0.0,
                            );
                        }
                    }
                    Zone::Military => {
                        if r < 0.018 {
                            self.push(
                                "chest_mil",
                                Kind::Crate,
                                x,
                                y,
                                Shape::Circle(0.45 * t),
                                40.0,
                                0.0,
                            );
                        } else if r < 0.04 {
                            self.push(
                                "sandbags",
                                Kind::Prop,
                                x,
                                y,
                                Shape::Rect(1.4 * t, 0.35 * t),
                                0.0,
                                0.0,
                            );
                        } else if r < 0.05 {
                            self.push(
                                "barricade",
                                Kind::Prop,
                                x,
                                y,
                                Shape::Rect(0.8 * t, 0.2 * t),
                                0.0,
                                0.0,
                            );
                        } else if r < 0.06 {
                            self.push(
                                ["wreck0", "wreck1"][rng.below(2) as usize],
                                Kind::Prop,
                                x,
                                y,
                                Shape::Rect(0.9 * t, 2.0 * t),
                                0.0,
                                0.0,
                            );
                        } else if r < 0.075 {
                            self.push(
                                ["rock_small2", "rock_small1", "grass2"][rng.below(3) as usize],
                                Kind::Deco,
                                x,
                                y,
                                Shape::None,
                                0.0,
                                ph,
                            );
                        } else if r < 0.085 {
                            self.push("dead0", Kind::Tree, x, y, Shape::Circle(0.22 * t), 25.0, ph);
                        }
                    }
                    Zone::Harbor => {
                        if r < 0.03 {
                            self.push(
                                ["pine0", "pine1", "dead0"][rng.below(3) as usize],
                                Kind::Tree,
                                x,
                                y,
                                Shape::Circle(0.28 * t),
                                55.0,
                                ph,
                            );
                        } else if r < 0.045 {
                            self.push(
                                "chest_mil",
                                Kind::Crate,
                                x,
                                y,
                                Shape::Circle(0.45 * t),
                                40.0,
                                0.0,
                            );
                        } else if r < 0.065 {
                            self.push("barrel", Kind::Prop, x, y, Shape::Circle(0.3 * t), 0.0, 0.0);
                        } else if r < 0.075 {
                            let _ = rng.below(2);
                            self.push(
                                "harbor_containers",
                                Kind::Building,
                                x,
                                y,
                                Shape::Rect(3.0 * t, 1.4 * t),
                                0.0,
                                0.0,
                            );
                        } else if r < 0.085 {
                            self.push("trash", Kind::Prop, x, y, Shape::Circle(0.4 * t), 0.0, 0.0);
                        } else if r < 0.1 {
                            self.push(
                                ["rock_small1", "rock_small2"][rng.below(2) as usize],
                                Kind::Deco,
                                x,
                                y,
                                Shape::None,
                                0.0,
                                ph,
                            );
                        } else if r < 0.112 {
                            // V19: limanda da kırılabilir (karlı) kaya
                            self.push(
                                "rock_big0",
                                Kind::Rock,
                                x,
                                y,
                                Shape::Circle(0.8 * t),
                                60.0,
                                0.0,
                            );
                        }
                    }
                    _ => {}
                }
            }
        }
        // binalar: askeri bölgede kışla/hangar, limanda depolar (kaba ızgara, yollardan uzak)
        let mut by = 12usize;
        while by < WORLD_TILES - 12 {
            let mut bx = 12usize;
            while bx < WORLD_TILES - 12 {
                let (cx, cy) = (
                    bx as f32 + rng.range(-3.0, 3.0),
                    by as f32 + rng.range(-3.0, 3.0),
                );
                let z = zone_at_tile(cx as usize, cy as usize);
                let near_road = (-6..=6).any(|d: i32| {
                    let (a, b) = (
                        (cx as i32 + d).max(0) as usize,
                        (cy as i32 + d).max(0) as usize,
                    );
                    region_road(a, cy as usize).0 || region_road(cx as usize, b).0
                });
                if matches!(z, Zone::Military | Zone::Harbor)
                    && !near_road
                    && !avoid(cx * t, cy * t)
                    && rng.chance(0.55)
                {
                    let (name, hw, hh) = match (z, rng.below(3)) {
                        (Zone::Military, 0) => ("bunker", 2.6, 2.0),
                        (Zone::Military, 1) => ("watchtower", 1.2, 1.2),
                        (Zone::Military, _) => ("hangar", 4.2, 2.4),
                        (_, 0) => ("shop0", 3.7, 2.9),
                        (_, 1) => ("harbor_containers", 3.0, 1.4),
                        _ => ("apartment1", 4.9, 3.5),
                    };
                    let kind = if name == "watchtower" {
                        Kind::Prop
                    } else {
                        Kind::Building
                    };
                    self.push(
                        name,
                        kind,
                        cx * t,
                        cy * t,
                        Shape::Rect(hw * t, hh * t),
                        0.0,
                        0.0,
                    );
                    for k in 0..3 {
                        let (ox, oy) = (rng.range(-hw - 2.5, hw + 2.5), hh + 1.5 + k as f32 * 0.8);
                        let pr = if z == Zone::Military {
                            ["sandbags", "chest_mil", "barrel"][k]
                        } else {
                            ["barrel", "chest_mil", "trash"][k]
                        };
                        match pr {
                            "sandbags" => self.push(
                                pr,
                                Kind::Prop,
                                (cx + ox) * t,
                                (cy + oy) * t,
                                Shape::Rect(1.4 * t, 0.35 * t),
                                0.0,
                                0.0,
                            ),
                            "chest_mil" => self.push(
                                pr,
                                Kind::Crate,
                                (cx + ox) * t,
                                (cy + oy) * t,
                                Shape::Circle(0.45 * t),
                                40.0,
                                0.0,
                            ),
                            _ => self.push(
                                pr,
                                Kind::Prop,
                                (cx + ox) * t,
                                (cy + oy) * t,
                                Shape::Circle(0.35 * t),
                                0.0,
                                0.0,
                            ),
                        }
                    }
                }
                bx += 30;
            }
            by += 30;
        }
        // otoyol enkazları ve yol lambaları
        for _ in 0..140 {
            let (tx, ty) = (
                rng.range(4.0, WORLD_TILES as f32 - 4.0),
                rng.range(4.0, WORLD_TILES as f32 - 4.0),
            );
            if !region_road(tx as usize, ty as usize).0 || avoid(tx * t, ty * t) {
                continue;
            }
            let a = rng.range(0.0, tau);
            self.push(
                ["wreck0", "wreck1"][rng.below(2) as usize],
                Kind::Prop,
                tx * t,
                ty * t,
                Shape::Rect(0.9 * t, 2.0 * t),
                0.0,
                a,
            );
            if rng.chance(0.5) {
                self.push(
                    ["trash", "barrel"][rng.below(2) as usize],
                    Kind::Deco,
                    (tx + rng.range(-2.0, 2.0)) * t,
                    (ty + 2.5) * t,
                    Shape::None,
                    0.0,
                    0.0,
                );
            }
        }
        // araçlar yeni bölgelerde de
        for (k, n) in [(1usize, 4), (2, 4), (3, 3)] {
            for _ in 0..n {
                let (tx, ty) = (rng.range(380.0, 700.0), rng.range(20.0, 700.0));
                if !avoid(tx * t, ty * t) {
                    self.vehicle_spawns
                        .push((k, tx * t, ty * t, rng.range(0.0, tau)));
                }
            }
        }
    }

    /// V8 güvenli karakollar: çadırlar, ateş, kum torbaları, lambalar (seyahat noktası güneyde boş kalır).
    fn place_posts(&mut self) {
        let t = TILE;
        for id in POSTS {
            let l = landmark(id);
            let (cx, cy) = (l.tx, l.ty);
            self.clear_tiles(cx - l.r, cy - l.r, cx + l.r, cy + l.r);
            let at = |ox: f32, oy: f32| ((cx + ox) * t, (cy + oy) * t);
            for ox in [-3.5f32, 3.5] {
                let (x, y) = at(ox, -2.0);
                self.push(
                    "tent",
                    Kind::Prop,
                    x,
                    y,
                    Shape::Rect(1.1 * t, 1.1 * t),
                    0.0,
                    0.0,
                );
            }
            let (x, y) = at(0.0, -0.5);
            self.push(
                "campfire",
                Kind::Fire,
                x,
                y,
                Shape::Circle(0.5 * t),
                0.0,
                0.0,
            );
            for ox in [-3.0f32, 3.0] {
                let (x, y) = at(ox, 3.6);
                self.push(
                    "sandbags",
                    Kind::Prop,
                    x,
                    y,
                    Shape::Rect(0.9 * t, 0.3 * t),
                    0.0,
                    0.0,
                );
            }
            for ox in [-1.8f32, 1.8] {
                let (x, y) = at(ox, -4.0);
                self.push(
                    "d_home_6",
                    Kind::Lamp,
                    x,
                    y,
                    Shape::Circle(0.15 * t),
                    0.0,
                    0.0,
                );
            }
            let (x, y) = at(5.0, 0.5);
            self.push("grass2", Kind::Deco, x, y, Shape::None, 0.0, 0.0);
        }
    }

    /// Kişisel üs: ortada ateş ve oturma yeri; Kök Kapısı Game.rs'de konur. V19: çevre duvarı, çit ve köşe
    /// kuleleri kalktı; üssün kenarı da diğer bölgeler gibi yalnız bulut denizidir.
    fn place_home(&mut self) {
        let t = TILE;
        let (x0, x1, y0, y1) = (
            HOME_X0 as f32,
            HOME_X1 as f32 + 1.0,
            HOME_Y0 as f32,
            HOME_Y1 as f32 + 1.0,
        );
        self.clear_tiles(x0 - 3.0, y0 - 3.0, x1 + 3.0, y1 + 3.0);
        let (cx, cy) = ((x0 + x1) / 2.0, (y0 + y1) / 2.0);
        self.push(
            "campfire",
            Kind::Fire,
            cx * t,
            (cy + 0.5) * t,
            Shape::Circle(0.5 * t),
            0.0,
            0.0,
        );
        // yatak, ocak ve silahlar evin içindedir; dışarıda yalnız bir evin çevresinde olan şeyler durur
        self.push(
            "lake_cabin",
            Kind::Building,
            (cx - 4.6) * t,
            (cy - 5.2) * t,
            Shape::Rect(1.7 * t, 0.8 * t),
            0.0,
            0.0,
        );
        self.push(
            "rain_barrel",
            Kind::Prop,
            (cx - 7.1) * t,
            (cy - 4.7) * t,
            Shape::Circle(0.35 * t),
            0.0,
            0.0,
        );
        self.push(
            "d_home_5",
            Kind::Prop,
            (cx - 8.6) * t,
            (cy - 2.6) * t,
            Shape::Circle(0.35 * t),
            0.0,
            0.0,
        );
        self.push(
            "log",
            Kind::Prop,
            (cx - 10.2) * t,
            (cy - 3.2) * t,
            Shape::Rect(0.6 * t, 0.2 * t),
            0.0,
            0.0,
        );
        self.push(
            "d_home_1",
            Kind::Prop,
            (cx - 9.2) * t,
            (cy + 2.4) * t,
            Shape::Circle(0.5 * t),
            0.0,
            0.0,
        );
        self.push(
            "d_home_3",
            Kind::Prop,
            (cx - 0.1) * t,
            (cy + 2.6) * t,
            Shape::Rect(0.6 * t, 0.2 * t),
            0.0,
            0.0,
        );
        // sebze bahçesi yan yana üç yatak, yanında çamaşır ipi
        for (name, ox, oy) in [
            ("d_home_0", -8.6f32, 5.6f32),
            ("d_home_0", -6.3, 5.6),
            ("d_home_0", -7.4, 7.0),
            ("d_home_4", -0.6, -6.6),
        ] {
            self.push(
                name,
                Kind::Deco,
                (cx + ox) * t,
                (cy + oy) * t,
                Shape::None,
                0.0,
                0.0,
            );
        }
        // açıklığın kenarında ağaçlar; aralarında çiçek ve ot
        for (k, (ox, oy)) in [
            (-10.6f32, -9.4f32),
            (-8.2, -10.8),
            (0.6, -10.8),
            (3.4, -10.2),
            (10.4, -9.8),
            (10.8, -5.0),
            (-10.9, -0.6),
            (-10.7, 9.4),
            (-3.4, 10.6),
            (10.9, -1.2),
        ]
        .iter()
        .enumerate()
        {
            self.push(
                ["oak0", "birch1", "oak2", "pine1", "oak1"][k % 5],
                Kind::Tree,
                (cx + ox) * t,
                (cy + oy) * t,
                Shape::Circle(0.3 * t),
                TREE_HP,
                k as f32,
            );
        }
        for k in 0..34 {
            let a = k as f32 * 2.4;
            let d = 7.5 + (k * 5 % 7) as f32 * 0.8;
            let (x, y) = (cx + a.cos() * d, cy + a.sin() * d);
            if self.pool(x * t, y * t) < -1.6 * t
                && ((x - cx + 4.6).abs() > 2.6 || (y - cy + 5.6).abs() > 2.4)
            {
                self.push(
                    [
                        "flower_daisy",
                        "grass1",
                        "flower_poppy",
                        "grass0",
                        "flower_butter",
                        "grass3",
                    ][k % 6],
                    Kind::Deco,
                    x * t,
                    y * t,
                    Shape::None,
                    0.0,
                    a,
                );
            }
        }
    }

    /// Devlet üsleri: duvarlı yerleşke (güney kapısı + kuzey açıklığı), köşelerde kule, içeride kum torbası, çadır,
    /// askerî sandıklar; ortada ele geçirme alanı ve helikopter pisti (zemin beton).
    fn place_bases(&mut self) {
        let t = TILE;
        let h = BASE_HALF;
        for b in base_defs() {
            let (cx, cy) = (b.tx, b.ty);
            self.clear_tiles(cx - h - 2.0, cy - h - 2.0, cx + h + 2.0, cy + h + 3.0);
            for ty in (cy - h) as usize..=(cy + h) as usize {
                for tx in (cx - h) as usize..=(cx + h) as usize {
                    let (dx, dy) = (tx as f32 - cx, ty as f32 - cy);
                    let g = if dx.hyp(dy + 5.0) < 3.2 || dx.hyp(dy) < 2.2 {
                        ground::CONCRETE
                    } else if dx.abs() < h - 1.5 && dy.abs() < h - 1.5 {
                        ground::GRAVEL
                    } else {
                        ground::DIRT
                    };
                    if let Some(c) = self.ground.get_mut(ty * MAP_TILES + tx) {
                        *c = g;
                    }
                }
            }
            let (x0, x1, y0, y1) = (cx - h, cx + h, cy - h, cy + h);
            let mut x = x0;
            while x < x1 {
                let mid = x + 2.0;
                if (mid - cx).abs() > 3.5 {
                    self.push(
                        "wall_x",
                        Kind::Prop,
                        mid * t,
                        y1 * t,
                        Shape::Rect(2.0 * t, 0.4 * t),
                        0.0,
                        0.0,
                    );
                }
                if (mid - cx).abs() > 2.5 {
                    self.push(
                        "wall_x",
                        Kind::Prop,
                        mid * t,
                        y0 * t,
                        Shape::Rect(2.0 * t, 0.4 * t),
                        0.0,
                        0.0,
                    );
                }
                x += 4.0;
            }
            let mut y = y0;
            while y < y1 {
                self.push(
                    "wall_z",
                    Kind::Prop,
                    x0 * t,
                    (y + 2.0) * t,
                    Shape::Rect(0.4 * t, 2.0 * t),
                    0.0,
                    0.0,
                );
                self.push(
                    "wall_z",
                    Kind::Prop,
                    x1 * t,
                    (y + 2.0) * t,
                    Shape::Rect(0.4 * t, 2.0 * t),
                    0.0,
                    0.0,
                );
                y += 4.0;
            }
            for (ox, oy) in [(-1.0, -1.0), (1.0, -1.0), (-1.0, 1.0), (1.0, 1.0)] {
                self.push(
                    "watchtower",
                    Kind::Tower,
                    (cx + ox * (h - 1.6)) * t,
                    (cy + oy * (h - 1.6)) * t,
                    Shape::Rect(1.2 * t, 1.2 * t),
                    0.0,
                    0.0,
                );
            }
            for (ox, oy) in [
                (-4.5, 3.0),
                (4.5, 3.0),
                (0.0, 6.5),
                (-7.0, -1.0),
                (7.0, -1.0),
            ] {
                self.push(
                    "sandbags",
                    Kind::Prop,
                    (cx + ox) * t,
                    (cy + oy) * t,
                    Shape::Rect(1.4 * t, 0.35 * t),
                    0.0,
                    0.0,
                );
            }
            // komuta sığınağı, ödül sandığı ve helikopter pisti (zemin betonunun üstünde)
            self.push(
                "bunker",
                Kind::Building,
                (cx - 6.5) * t,
                (cy - 6.5) * t,
                Shape::Rect(2.6 * t, 1.8 * t),
                0.0,
                0.0,
            );
            self.push(
                "chest_iron",
                Kind::Prop,
                (cx + 6.5) * t,
                (cy - 6.5) * t,
                Shape::Rect(0.8 * t, 0.45 * t),
                0.0,
                0.0,
            );
            self.push(
                "helipad",
                Kind::Deco,
                cx * t,
                (cy - 5.0) * t,
                Shape::None,
                0.0,
                0.0,
            );
            for (ox, oy) in [(-8.0, 5.5), (8.0, 5.5), (-3.0, -8.5)] {
                self.push(
                    "chest_mil",
                    Kind::Crate,
                    (cx + ox) * t,
                    (cy + oy) * t,
                    Shape::Circle(0.45 * t),
                    40.0,
                    0.0,
                );
            }
            for ox in [-4.0f32, 4.0] {
                self.push(
                    "barricade",
                    Kind::Prop,
                    (cx + ox) * t,
                    (y1 + 1.6) * t,
                    Shape::Rect(0.8 * t, 0.2 * t),
                    0.0,
                    0.0,
                );
                self.push(
                    "d_home_6",
                    Kind::Lamp,
                    (cx + ox * 0.75) * t,
                    (y1 - 1.5) * t,
                    Shape::Circle(0.15 * t),
                    0.0,
                    0.0,
                );
            }
            // eğitim üssü: içeride saman mankenler
            if b.id as usize == crate::bases::TRAIN_BASE {
                for (ox, oy) in [(-8.5f32, 1.0f32), (8.5, 1.0), (-2.5, 8.0), (2.5, 8.0)] {
                    self.push(
                        "train_dummy",
                        Kind::Prop,
                        (cx + ox) * t,
                        (cy + oy) * t,
                        Shape::Circle(0.2 * t),
                        0.0,
                        0.0,
                    );
                }
            }
        }
    }

    /// V11 dünya sınırı ve şehir surunun açıkları:
    ///  - şehir suru harita kenarından 2 karo içeride başlıyordu (kenardan sıyrılıp şehre girilebiliyordu) → batı ucu kapatılır
    ///  - şehrin doğusu (Askerî Bölge tarafı) açıktı → doğu suru (x = OLD_TILES), kuzey kenardan sura kadar
    ///  - harita kenarı boştu → çepeçevre karantina duvarı, aralıklı gözetleme kuleleri, lambalar ve uyarı tabelaları
    ///
    /// V13: her bölgenin kendi sınır parçaları kenar boyunca dizilir (öteki bölge görünmesin), dekorlar serpilir,
    /// iki simge yapı (biri giriş karakolunun yanında, biri bölgenin içinde) kurulur.
    fn place_region_art(&mut self) {
        use crate::areas::{self, AREAS};
        let t = TILE;
        let mut rng = Rng::new(self.seed ^ 0x13_A2EA);
        // büyük nesneler için kaba ızgara (4 karo)
        let cell = |x: f32, y: f32| ((x / (4.0 * t)) as i32, (y / (4.0 * t)) as i32);
        let mut grid: std::collections::HashMap<(i32, i32), Vec<(f32, f32, f32)>> =
            std::collections::HashMap::new();
        for st in &self.statics {
            let r = match st.shape {
                Shape::None => continue,
                Shape::Circle(r) => r,
                Shape::Rect(hw, hh) => hw.max(hh),
            };
            grid.entry(cell(st.x, st.y))
                .or_default()
                .push((st.x, st.y, r));
        }
        let free = |grid: &std::collections::HashMap<(i32, i32), Vec<(f32, f32, f32)>>,
                    x: f32,
                    y: f32,
                    r: f32|
         -> bool {
            let (cx, cy) = cell(x, y);
            for dy in -1..=1 {
                for dx in -1..=1 {
                    if let Some(v) = grid.get(&(cx + dx, cy + dy)) {
                        if v.iter().any(|&(sx, sy, sr)| (sx - x).hyp(sy - y) < sr + r) {
                            return false;
                        }
                    }
                }
            }
            true
        };
        let busy_base = |x: f32, y: f32| {
            base_defs().iter().any(|b| {
                (x / t - b.tx).abs() < BASE_HALF + 4.0 && (y / t - b.ty).abs() < BASE_HALF + 4.5
            })
        };
        for (ai, a) in AREAS.iter().enumerate() {
            let id = a.id;
            if matches!(ai, areas::PAST | areas::DEEP | areas::FOREST) {
                continue;
            }
            let (hx, hy) = areas::hub(ai);
            let near_hub = |x: f32, y: f32| (x - hx).hyp(y - hy) < 14.0 * t;
            // V19: sınır parçaları (b_<bölge>_*) kalktı; bölgenin kenarı yalnız bulut denizidir (istemci çizer)
            // ---- simge yapılar
            if id != "home" {
                let spots = [(hx + 13.0 * t, hy - 5.0 * t), {
                    let r = a.rects[0];
                    (
                        ((r.0 + r.2) / 2.0 + 18.0) * t,
                        ((r.1 + r.3) / 2.0 - 10.0) * t,
                    )
                }];
                for (li, &(sx, sy)) in spots.iter().enumerate() {
                    // en yakın boş yer (sarmal arama)
                    let mut at = None;
                    'search: for ring in 0..24 {
                        let rr = ring as f32 * 2.0 * t;
                        let steps = (ring * 6).max(1);
                        for s in 0..steps {
                            let ang = s as f32 / steps as f32 * std::f32::consts::TAU;
                            let (x, y) = (sx + ang.cos() * rr, sy + ang.sin() * rr);
                            if areas::area_at(x, y) == ai
                                && free(&grid, x, y, 3.2 * t)
                                && !busy_base(x, y)
                                && (li == 0 || !near_hub(x, y))
                            {
                                at = Some((x, y));
                                break 'search;
                            }
                        }
                    }
                    if let Some((x, y)) = at {
                        let name = format!("l_{id}_{}", li + 1);
                        if !STATIC_NAMES.contains(&name.as_str()) {
                            continue;
                        }
                        self.push(
                            &name,
                            Kind::Building,
                            x,
                            y,
                            Shape::Rect(2.0 * t, 0.9 * t),
                            0.0,
                            0.0,
                        );
                        grid.entry(cell(x, y)).or_default().push((x, y, 3.0 * t));
                    }
                }
            }
            // ---- dekor: bölgeye serpilir (kişisel üste sabit birkaç tane)
            let (mut area_t, mut tries) = (0.0f32, 0usize);
            for r in a.rects {
                area_t += (r.2 - r.0) * (r.3 - r.1);
            }
            // kişisel üssün süsleri elle dizilidir (place_home)
            let want = if id == "home" {
                0
            } else {
                ((area_t / 400.0) as usize).clamp(60, 240)
            };
            let mut placed = 0;
            while placed < want && tries < want * 12 {
                tries += 1;
                let r = a.rects[rng.below(a.rects.len() as u32) as usize];
                let (x, y) = (
                    rng.range(r.0 + 2.0, r.2 - 2.0) * t,
                    rng.range(r.1 + 2.0, r.3 - 2.0) * t,
                );
                if areas::area_at(x, y) != ai
                    || near_hub(x, y)
                    || busy_base(x, y)
                    || !free(&grid, x, y, 0.6 * t)
                {
                    continue;
                }
                let name = format!("d_{id}_{}", rng.below(8));
                if !STATIC_NAMES.contains(&name.as_str()) {
                    continue;
                }
                self.push(
                    &name,
                    Kind::Deco,
                    x,
                    y,
                    Shape::None,
                    0.0,
                    rng.range(0.0, std::f32::consts::TAU),
                );
                grid.entry(cell(x, y)).or_default().push((x, y, 0.5 * t));
                placed += 1;
            }
        }
    }

    /// Eşyanın yeri: yol eşyası yol kenarında, yığınlar bina önünde, odun ağaç dibinde, tekne kıyıda durur. Yeri uymayan
    /// eşya en yakın uygun yere taşınır, uygun yer yoksa kalkar. Elle dizilen yerlere (orman, üs, karakol) dokunmaz.
    fn settle(&mut self) {
        use crate::areas::{self, AREAS};
        let t = TILE;
        let near = |list: &[(f32, f32, f32)], x: f32, y: f32, r: f32| {
            list.iter().any(|p| (p.0 - x).hyp(p.1 - y) < r + p.2)
        };
        let ground = &self.ground;
        let road = |a: usize, x: f32, y: f32| {
            let g = if x < 0.0 || y < 0.0 {
                ground::R_VOID
            } else {
                ground
                    .get((y / t) as usize * MAP_TILES + (x / t) as usize)
                    .copied()
                    .unwrap_or(ground::R_VOID)
            };
            g == if a == areas::CITY {
                ground::R_MAIN
            } else {
                ground::R_PATH
            }
        };
        let mut gone = vec![false; self.statics.len()];
        let mut moved: Vec<(usize, f32, f32)> = Vec::new();
        for ai in 0..AREAS.len() {
            if matches!(ai, areas::PAST | areas::DEEP | areas::FOREST | areas::HOME) {
                continue;
            }
            let keep: Vec<(f32, f32, f32)> = LANDMARKS
                .iter()
                .filter(|l| l.safe)
                .map(|l| (l.tx * t, l.ty * t, (l.r + 1.0) * t))
                .chain(
                    base_defs()
                        .iter()
                        .map(|b| (b.tx * t, b.ty * t, (BASE_HALF + 5.0) * t)),
                )
                .chain([{
                    let h = areas::hub(ai);
                    (h.0, h.1, 12.0 * t)
                }])
                .collect();
            // dayanaklar: (x, ön yüzün y'si, yarı en, önünde duran eşya)
            let mut walls: Vec<(f32, f32, f32, u8)> = Vec::new();
            let mut trees: Vec<(f32, f32, bool)> = Vec::new();
            let mut solid = Crowd::default();
            let mut timber: Vec<(f32, f32, f32)> = Vec::new();
            let mut loose: Vec<(usize, Seat)> = Vec::new();
            for (i, s) in self.statics.iter().enumerate() {
                if areas::area_exact(s.x, s.y) != Some(ai) {
                    continue;
                }
                let name = STATIC_NAMES[s.sprite as usize];
                let class = seat(name);
                if class != Seat::Free && !near(&keep, s.x, s.y, 0.0) {
                    loose.push((i, class));
                    continue;
                }
                match (s.kind, s.shape) {
                    (Kind::Building, Shape::Rect(hw, hh)) => walls.push((s.x, s.y + hh, hw, 0)),
                    (Kind::Tree, _) => trees.push((s.x, s.y, false)),
                    (_, Shape::Rect(hw, hh))
                        if matches!(
                            name,
                            "front_trench" | "hq_command_tent" | "desert_wreck" | "bunker"
                        ) =>
                    {
                        walls.push((s.x, s.y + hh, hw, 0))
                    }
                    _ => {}
                }
                match s.shape {
                    Shape::Circle(r) => solid.push((s.x, s.y, r)),
                    Shape::Rect(hw, hh) => {
                        let n = (hw / hh.max(0.3 * t)).ceil().max(1.0) as i32;
                        for k in 0..n {
                            solid.push((
                                s.x + ((k as f32 + 0.5) / n as f32 * 2.0 - 1.0) * hw,
                                s.y,
                                hh.max(hw / n as f32),
                            ));
                        }
                    }
                    Shape::None => {}
                }
            }
            for (i, class) in loose {
                let (x, y, phase) = (self.statics[i].x, self.statics[i].y, self.statics[i].phase);
                let half = match self.statics[i].shape {
                    Shape::Circle(r) => r,
                    Shape::Rect(hw, _) => hw,
                    Shape::None => 0.5 * t,
                };
                let ok = |x: f32, y: f32, solid: &Crowd| {
                    areas::area_exact(x, y) == Some(ai)
                        && solid.free(x, y, half)
                        && !near(&keep, x, y, 0.0)
                        && self.pool(x, y) < -1.5 * t
                };
                let spot = match class {
                    Seat::Free => None,
                    Seat::Road => {
                        // yolun kenarı: kendisi yolda değil, bir adım ötesi yol
                        let edge = |x: f32, y: f32| {
                            !road(ai, x, y)
                                && [(1.5, 0.0), (-1.5, 0.0), (0.0, 1.5), (0.0, -1.5)]
                                    .iter()
                                    .any(|d| road(ai, x + d.0 * t, y + d.1 * t))
                        };
                        (0..90)
                            .map(|k| (k as f32 * 2.4 + phase, (k as f32).sqrt() * 1.3 * t))
                            .map(|(a, d)| (x + a.cos() * d, y + a.sin() * d))
                            .find(|p| edge(p.0, p.1) && ok(p.0, p.1, &solid))
                    }
                    Seat::Wall => {
                        let mut order: Vec<usize> = (0..walls.len())
                            .filter(|&k| {
                                walls[k].3 < 3 && (walls[k].0 - x).hyp(walls[k].1 - y) < 45.0 * t
                            })
                            .collect();
                        order.sort_by(|&a, &b| {
                            (walls[a].0 - x)
                                .hyp(walls[a].1 - y)
                                .total_cmp(&(walls[b].0 - x).hyp(walls[b].1 - y))
                        });
                        order.iter().take(8).find_map(|&k| {
                            let w = walls[k];
                            // kapının önü (orta) boş kalır
                            let p = [-0.85f32, 0.85, -0.5]
                                .map(|o| (w.0 + o * w.2, w.1 + 0.45 * t + half * 0.5))
                                .into_iter()
                                .find(|p| ok(p.0, p.1, &solid) && !road(ai, p.0, p.1));
                            if p.is_some() {
                                walls[k].3 += 1;
                            }
                            p
                        })
                    }
                    Seat::Tree => {
                        let mut best: Option<(f32, usize)> = None;
                        for (k, tr) in trees.iter().enumerate() {
                            let d = (tr.0 - x).hyp(tr.1 - y);
                            if !tr.2
                                && d < 9.0 * t
                                && best.is_none_or(|b| d < b.0)
                                && !near(&timber, tr.0, tr.1, 7.0 * t)
                            {
                                best = Some((d, k));
                            }
                        }
                        best.and_then(|(_, k)| {
                            let tr = trees[k];
                            let side = if x < tr.0 { -1.0 } else { 1.0 };
                            [side, -side]
                                .map(|s| (tr.0 + s * (0.7 * t + half), tr.1 + 0.45 * t))
                                .into_iter()
                                .find(|p| ok(p.0, p.1, &solid) && !road(ai, p.0, p.1))
                                .inspect(|p| {
                                    trees[k].2 = true;
                                    timber.push((p.0, p.1, 0.0));
                                })
                        })
                    }
                    Seat::Shore => LAKES.get(ai).and_then(|l| {
                        (0..12).map(|k| phase + k as f32 * 0.52).find_map(|a| {
                            let far = |d: f32| {
                                (
                                    l.x * t + a.cos() * (l.rx * t + d),
                                    l.y * t + a.sin() * (l.ry * t + d),
                                )
                            };
                            let p = (0..14)
                                .map(|d| far((d as f32 - 4.0) * 0.5 * t))
                                .find(|p| (-1.4 * t..-0.5 * t).contains(&self.pool(p.0, p.1)))?;
                            solid.free(p.0, p.1, half + 2.0 * t).then_some(p)
                        })
                    }),
                };
                match spot {
                    Some((x, y)) => {
                        solid.push((x, y, half));
                        moved.push((i, x, y));
                    }
                    None => gone[i] = true,
                }
            }
        }
        for (i, x, y) in moved {
            (self.statics[i].x, self.statics[i].y) = (x, y);
        }
        let mut i = 0;
        self.statics.retain(|_| {
            i += 1;
            !gone[i - 1]
        });
    }

    /// V15: kare bölgelerin dışındaki her şey silinir (boşluk); kenarı aşan nesneler (yarım bina olmasın) ve Cephe
    /// karesine düşen eski dünya içeriği de. Tüccar, nişancı ve araç yerleri de karelerin içinde kalır.
    fn crop_to_squares(&mut self, old_content: usize) {
        use crate::areas::{area_exact, FRONT};
        let t = TILE;
        let inside = |x: f32, y: f32| area_exact(x, y).is_some();
        let mut i = 0usize;
        self.statics.retain(|s| {
            let k = i;
            i += 1;
            let (hw, hh) = match s.shape {
                Shape::Rect(hw, hh) => (hw, hh),
                Shape::Circle(r) => (r, r),
                Shape::None => (0.0, 0.0),
            };
            let a = area_exact(s.x, s.y);
            // binalar kenarı aşmasın (yarım bina kalmasın); sur, çit gibi ince nesneler kenarda kalabilir
            let whole = !matches!(s.kind, Kind::Building | Kind::Tower)
                || [(-hw, -hh), (hw, -hh), (-hw, hh), (hw, hh)]
                    .iter()
                    .all(|&(ox, oy)| area_exact(s.x + ox, s.y + oy) == a);
            a.is_some() && whole && !(k < old_content && a == Some(FRONT))
        });
        self.merchants.retain(|&(x, y)| inside(x, y));
        self.snipers.retain(|&(x, y)| inside(x, y));
        self.vehicle_spawns.retain(|&(_, x, y, _)| inside(x, y));
        // boşluğun zemini
        for ty in 0..MAP_TILES {
            for tx in 0..MAP_TILES {
                if !inside((tx as f32 + 0.5) * t, (ty as f32 + 0.5) * t) {
                    self.ground[ty * MAP_TILES + tx] = ground::R_VOID;
                }
            }
        }
    }

    /// V19: bölge kenarındaki sur, kule ve kapılar kalkar (şehrin güney suru, doğu suru…): sınırda yalnız bulut kalır.
    /// Kenara 4 karodan yakın duvar/kule/kapı silinir; bölgenin içindeki yapılar (kamp, karakol, üs) yerinde kalır.
    fn strip_borders(&mut self) {
        let t = TILE;
        let near_edge = |x: f32, y: f32| {
            let Some(a) = crate::areas::area_exact(x, y) else {
                return true;
            };
            a != crate::areas::FOREST
                && crate::areas::AREAS[a]
                    .rects
                    .iter()
                    .any(|&(x0, y0, x1, y1)| {
                        let (tx, ty) = (x / t, y / t);
                        tx >= x0
                            && tx < x1
                            && ty >= y0
                            && ty < y1
                            && (tx - x0).min(x1 - tx).min(ty - y0).min(y1 - ty) < 4.0
                    })
        };
        // kenara 6 karodan yakın ağaç, çalı, kaya ve yapı da kalkar: sınır bulutunun içine taşıyorlardı
        let near_edge6 = |x: f32, y: f32| {
            let Some(a) = crate::areas::area_exact(x, y) else {
                return true;
            };
            a != crate::areas::FOREST
                && crate::areas::AREAS[a]
                    .rects
                    .iter()
                    .any(|&(x0, y0, x1, y1)| {
                        let (tx, ty) = (x / t, y / t);
                        tx >= x0
                            && tx < x1
                            && ty >= y0
                            && ty < y1
                            && (tx - x0).min(x1 - tx).min(ty - y0).min(y1 - ty)
                                < if a == crate::areas::HOME { 3.6 } else { 6.0 }
                    })
        };
        self.statics.retain(|s| {
            let name = STATIC_NAMES[s.sprite as usize];
            let wall = matches!(name, "wall_x" | "wall_z" | "tower" | "gate");
            let big = matches!(
                s.kind,
                Kind::Tree | Kind::Bush | Kind::Rock | Kind::Building | Kind::Tower
            );
            // ot, çiçek, taş gibi küçük süsler de kenar bandında bulutun üstünde benek gibi kalıyordu
            let small = matches!(s.kind, Kind::Deco);
            !((wall || small) && near_edge(s.x, s.y)) && !(big && near_edge6(s.x, s.y))
        });
    }

    /// V13: her karonun malzemesi bulunduğu bölgenin kendi dokusuna çevrilir (crate::areas::region_ground)
    fn regionize_ground(&mut self) {
        for ty in 0..MAP_TILES {
            for tx in 0..MAP_TILES {
                let (x, y) = ((tx as f32 + 0.5) * TILE, (ty as f32 + 0.5) * TILE);
                let Some(a) = crate::areas::area_exact(x, y).filter(|&a| a != crate::areas::FOREST)
                else {
                    continue;
                };
                let n =
                    crate::rng::value_noise(self.seed ^ 0xA17, tx as f32 / 7.0, ty as f32 / 7.0);
                let i = ty * MAP_TILES + tx;
                if let Some(c) = self.ground.get_mut(i) {
                    *c = crate::areas::region_ground(a, *c, n);
                }
            }
        }
    }

    fn place_border(&mut self) {
        let t = TILE;
        // şehir surunun batı ucu (kenardan ilk sur parçasına kadar)
        self.push(
            "wall_x",
            Kind::Prop,
            1.0 * t,
            (WALL_Y as f32 + 1.0) * t,
            Shape::Rect(1.2 * t, 0.4 * t),
            0.0,
            0.0,
        );
        // şehrin doğu suru: kuzey kenardan güney sura kadar kesintisiz
        let ex = OLD_TILES as f32;
        let mut y = 0.0;
        while y < WALL_Y as f32 + 1.0 {
            self.push(
                "wall_z",
                Kind::Prop,
                ex * t,
                (y + 2.0) * t,
                Shape::Rect(0.4 * t, 2.0 * t),
                0.0,
                0.0,
            );
            y += 4.0;
        }
        self.push(
            "tower",
            Kind::Tower,
            (ex - 1.5) * t,
            (WALL_Y as f32 - 1.0) * t,
            Shape::Rect(1.2 * t, 1.2 * t),
            0.0,
            0.0,
        );
        // kapı ile yan kuleler arasındaki dar aralık (iki taraftan itilen oyuncu sıyrılabiliyordu): görünmez dolgu
        for gx in [GATE_X0 as f32 - 1.0, GATE_X1 as f32 + 1.0] {
            self.push(
                "grass0",
                Kind::Deco,
                gx * t,
                (WALL_Y as f32 + 1.0) * t,
                Shape::Rect(1.0 * t, 0.5 * t),
                0.0,
                0.0,
            );
        }
        // V15: eski dünyanın çevresindeki karantina duvarı ve kuleleri kalktı (Cephe karesini ortadan bölüyordu);
        // her kare bölgenin kenarını kendi sınır parçaları kapatır (place_region_art).
    }

    /// V11 Cephe Hattı: savaş alanı dekoru (siper, kum torbası, enkaz, kurumuş ağaç, askerî sandık) ve güneydoğudaki
    /// Cephe Karargâhı (place_posts çadır/ateş koyar; burada çevresine sur ve kule). Üsler place_bases ile gelir.
    fn place_front(&mut self) {
        let t = TILE;
        let mut rng = Rng::new(self.seed ^ 0xF20_7000);
        // V15: Cephe Hattı tek kare
        let (fx0, fy0, fs) = crate::areas::SQUARES[crate::areas::FRONT];
        let hq = landmark("front_hq");
        let busy = |tx: f32, ty: f32| -> bool {
            base_defs()
                .iter()
                .any(|b| (tx - b.tx).abs() < BASE_HALF + 3.0 && (ty - b.ty).abs() < BASE_HALF + 3.5)
                || (tx - hq.tx).hyp(ty - hq.ty) < hq.r + 6.0
        };
        let tau = std::f32::consts::TAU;
        let mut y = fy0 + 4.0;
        while y < fy0 + fs - 4.0 {
            let mut x = fx0 + 4.0;
            while x < fx0 + fs - 4.0 {
                let (px, py) = (x + rng.range(-1.2, 1.2), y + rng.range(-1.2, 1.2));
                let r = rng.f32();
                let ph = rng.range(0.0, tau);
                if busy(px, py) {
                    x += 3.2;
                    continue;
                }
                let (wx, wy) = (px * t, py * t);
                if r < 0.008 {
                    self.push(
                        "front_trench",
                        Kind::Prop,
                        wx,
                        wy,
                        Shape::Rect(2.2 * t, 0.6 * t),
                        0.0,
                        0.0,
                    );
                } else if r < 0.016 {
                    self.push("front_crater", Kind::Deco, wx, wy, Shape::None, 0.0, ph);
                } else if r < 0.022 {
                    self.push(
                        "front_barbed",
                        Kind::Prop,
                        wx,
                        wy,
                        Shape::Rect(1.6 * t, 0.25 * t),
                        0.0,
                        0.0,
                    );
                } else if r < 0.0245 {
                    self.push(
                        "front_tank_wreck",
                        Kind::Prop,
                        wx,
                        wy,
                        Shape::Rect(2.3 * t, 0.9 * t),
                        0.0,
                        0.0,
                    );
                } else if r < 0.03 {
                    self.push(
                        "sandbags",
                        Kind::Prop,
                        wx,
                        wy,
                        Shape::Rect(1.4 * t, 0.35 * t),
                        0.0,
                        0.0,
                    );
                } else if r < 0.04 {
                    self.push(
                        "barricade",
                        Kind::Prop,
                        wx,
                        wy,
                        Shape::Rect(0.8 * t, 0.2 * t),
                        0.0,
                        0.0,
                    );
                } else if r < 0.05 {
                    self.push(
                        ["front_tank_wreck", "wreck1", "wreck0"][rng.below(3) as usize],
                        Kind::Prop,
                        wx,
                        wy,
                        Shape::Rect(1.4 * t, 0.7 * t),
                        0.0,
                        ph,
                    );
                } else if r < 0.07 {
                    self.push(
                        ["burnt_tree", "dead0", "dead1"][rng.below(3) as usize],
                        Kind::Tree,
                        wx,
                        wy,
                        Shape::Circle(0.22 * t),
                        25.0,
                        ph,
                    );
                } else if r < 0.078 {
                    self.push(
                        "chest_mil",
                        Kind::Crate,
                        wx,
                        wy,
                        Shape::Circle(0.45 * t),
                        40.0,
                        0.0,
                    );
                } else if r < 0.1 {
                    self.push(
                        ["rock_small2", "rock_small1", "grass2", "rock_small1"]
                            [rng.below(4) as usize],
                        Kind::Deco,
                        wx,
                        wy,
                        Shape::None,
                        0.0,
                        ph,
                    );
                } else if r < 0.105 {
                    self.push(
                        ["rock_big0", "rock_big1"][rng.below(2) as usize],
                        Kind::Rock,
                        wx,
                        wy,
                        Shape::Circle(0.55 * t),
                        60.0,
                        0.0,
                    );
                }
                x += 3.2;
            }
            y += 3.2;
        }
        // karargâh pazarı: tüccar, görevci, doktor, tamirci, eğitmen (Game::new tüccarın çevresine dizer)
        self.merchants.push((hq.tx * t, (hq.ty - 2.0) * t));
        // karargâh çevresi: dört köşede kule, lambalar
        for (ox, oy) in [(-1.0f32, -1.0f32), (1.0, -1.0), (-1.0, 1.0), (1.0, 1.0)] {
            self.push(
                "watchtower",
                Kind::Tower,
                (hq.tx + ox * (hq.r + 2.5)) * t,
                (hq.ty + oy * (hq.r + 2.5)) * t,
                Shape::Rect(1.2 * t, 1.2 * t),
                0.0,
                0.0,
            );
            self.push(
                "d_home_6",
                Kind::Lamp,
                (hq.tx + ox * (hq.r - 1.0)) * t,
                (hq.ty + oy * (hq.r - 1.0)) * t,
                Shape::Circle(0.15 * t),
                0.0,
                0.0,
            );
        }
        // V12.1 (Askeri Bölge kalktı): karargâhın dışında komuta çadırı, telsiz direği, radar ve askerî çadırlar
        let (rx, ry) = (hq.tx - hq.r - 7.0, hq.ty - 3.0);
        self.push(
            "hq_radio_mast",
            Kind::Prop,
            rx * t,
            (ry - 4.0) * t,
            Shape::Circle(0.4 * t),
            0.0,
            0.0,
        );
        self.push(
            "d_front_3",
            Kind::Prop,
            (rx + 4.5) * t,
            (ry - 3.0) * t,
            Shape::Circle(0.6 * t),
            0.0,
            0.0,
        );
        self.push(
            "hq_command_tent",
            Kind::Prop,
            (rx + 1.5) * t,
            (ry + 5.0) * t,
            Shape::Rect(2.2 * t, 1.1 * t),
            0.0,
            0.0,
        );
        for k in 0..2 {
            self.push(
                "tent",
                Kind::Prop,
                (rx + 5.5 + k as f32 * 3.2) * t,
                (ry + 5.0) * t,
                Shape::Rect(1.4 * t, 0.9 * t),
                0.0,
                0.0,
            );
        }
        // karargâh bayrağı ve giriş tabelası
        self.push(
            "hq_flag",
            Kind::Prop,
            (hq.tx + hq.r - 1.5) * t,
            (hq.ty - hq.r + 1.5) * t,
            Shape::Circle(0.3 * t),
            0.0,
            0.0,
        );
        self.push(
            "hq_flag",
            Kind::Prop,
            (hq.tx - hq.r + 1.5) * t,
            (hq.ty - hq.r + 1.5) * t,
            Shape::Circle(0.3 * t),
            0.0,
            0.0,
        );
        self.push(
            "hq_sign",
            Kind::Prop,
            (hq.tx + 3.0) * t,
            (hq.ty + hq.r + 1.2) * t,
            Shape::Circle(0.15 * t),
            0.0,
            0.0,
        );
    }

    /// Kampın büyüyen yapıları: her zaman nesne listesinin sonundadır, değişince yeniden dizilir
    pub fn set_camp(&mut self, list: &[(&'static str, f32, f32, f32, f32)]) {
        let from = *self.camp_from.get_or_insert(self.statics.len());
        self.statics.truncate(from);
        for &(name, x, y, w, h) in list {
            let (kind, shape) = crate::camp::part(w, h);
            self.push(name, kind, x, y, shape, 0.0, 0.0);
        }
        self.build_grid();
    }

    pub fn build_grid(&mut self) {
        self.grid = vec![Vec::new(); GRID_N * GRID_N];
        for (i, s) in self.statics.iter().enumerate() {
            let gx = ((s.x / GRID_CELL) as usize).min(GRID_N - 1);
            let gy = ((s.y / GRID_CELL) as usize).min(GRID_N - 1);
            self.grid[gy * GRID_N + gx].push(i as u32);
        }
        // çarpışma ızgarası: katı nesnenin kutusunun kapladığı hücreler (iki geçiş: say, yerleştir)
        let cells = |s: &Static| -> Option<(usize, usize, usize, usize)> {
            let (hw, hh) = match s.shape {
                Shape::None => return None,
                Shape::Circle(r) => (r, r),
                Shape::Rect(w, h) => (w, h),
            };
            let c = |v: f32| ((v / COL_CELL).floor().max(0.0) as usize).min(COL_N - 1);
            Some((c(s.x - hw), c(s.y - hh), c(s.x + hw), c(s.y + hh)))
        };
        let mut start = vec![0u32; COL_N * COL_N + 1];
        for s in &self.statics {
            if let Some((x0, y0, x1, y1)) = cells(s) {
                for gy in y0..=y1 {
                    for gx in x0..=x1 {
                        start[gy * COL_N + gx + 1] += 1;
                    }
                }
            }
        }
        for c in 0..COL_N * COL_N {
            start[c + 1] += start[c];
        }
        let mut items = vec![0u32; start[COL_N * COL_N] as usize];
        let mut fill = start.clone();
        for (i, s) in self.statics.iter().enumerate() {
            if let Some((x0, y0, x1, y1)) = cells(s) {
                for gy in y0..=y1 {
                    for gx in x0..=x1 {
                        let k = &mut fill[gy * COL_N + gx];
                        items[*k as usize] = i as u32;
                        *k += 1;
                    }
                }
            }
        }
        self.cstart = start;
        self.citems = items;
    }

    /// Kutuyla kesişen katı nesneler (çarpışma ızgarasından; bir nesne birden çok hücrede olabilir, tekrar zararsız)
    pub fn query_solid(&self, x0: f32, y0: f32, x1: f32, y1: f32, out: &mut Vec<u32>) {
        out.clear();
        if self.cstart.is_empty() {
            return self.query(x0, y0, x1, y1, out);
        }
        let c = |v: f32| ((v / COL_CELL).floor().max(0.0) as usize).min(COL_N - 1);
        for gy in c(y0)..=c(y1) {
            for gx in c(x0)..=c(x1) {
                let k = gy * COL_N + gx;
                out.extend_from_slice(
                    &self.citems[self.cstart[k] as usize..self.cstart[k + 1] as usize],
                );
            }
        }
    }

    pub fn query(&self, x0: f32, y0: f32, x1: f32, y1: f32, out: &mut Vec<u32>) {
        out.clear();
        // binalar büyük: komşu hücreleri de tara
        let gx0 = (((x0 - 400.0) / GRID_CELL).floor().max(0.0) as usize).min(GRID_N - 1);
        let gy0 = (((y0 - 400.0) / GRID_CELL).floor().max(0.0) as usize).min(GRID_N - 1);
        let gx1 = (((x1 + 400.0) / GRID_CELL).floor().max(0.0) as usize).min(GRID_N - 1);
        let gy1 = (((y1 + 400.0) / GRID_CELL).floor().max(0.0) as usize).min(GRID_N - 1);
        for gy in gy0..=gy1 {
            for gx in gx0..=gx1 {
                out.extend_from_slice(&self.grid[gy * GRID_N + gx]);
            }
        }
    }

    /// Daireyi katı nesnelerden dışarı iter. `gate_open`: kapıdan geçebilir mi.
    pub fn resolve(
        &self,
        x: &mut f32,
        y: &mut f32,
        r: f32,
        gate_open: bool,
        scratch: &mut Vec<u32>,
    ) -> bool {
        self.query_solid(
            *x - r - 8.0,
            *y - r - 8.0,
            *x + r + 8.0,
            *y + r + 8.0,
            scratch,
        );
        let mut hit = false;
        for &i in scratch.iter() {
            let s = &self.statics[i as usize];
            if s.broken || (s.kind == Kind::Gate && gate_open) {
                continue;
            }
            match s.shape {
                Shape::None => {}
                Shape::Circle(sr) => {
                    let dx = *x - s.x;
                    let dy = *y - s.y;
                    let d = dx.hyp(dy);
                    let min = sr + r;
                    if d < min {
                        let d = d.max(0.01);
                        *x += dx / d * (min - d);
                        *y += dy / d * (min - d);
                        hit = true;
                    }
                }
                Shape::Rect(hw, hh) => {
                    let cx = (*x).clamp(s.x - hw, s.x + hw);
                    let cy = (*y).clamp(s.y - hh, s.y + hh);
                    let dx = *x - cx;
                    let dy = *y - cy;
                    let d2 = dx * dx + dy * dy;
                    if d2 < r * r {
                        if d2 > 1e-4 {
                            let d = d2.sqrt();
                            *x += dx / d * (r - d);
                            *y += dy / d * (r - d);
                        } else {
                            // içinde: en yakın kenara it
                            let pushes = [
                                (s.x - hw - r) - *x,
                                (s.x + hw + r) - *x,
                                (s.y - hh - r) - *y,
                                (s.y + hh + r) - *y,
                            ];
                            let (mut bi, mut bv) = (0, f32::MAX);
                            for (k, p) in pushes.iter().enumerate() {
                                if p.abs() < bv {
                                    bv = p.abs();
                                    bi = k;
                                }
                            }
                            if bi < 2 {
                                *x += pushes[bi]
                            } else {
                                *y += pushes[bi]
                            }
                        }
                        hit = true;
                    }
                }
            }
        }
        hit |= self.resolve_water(x, y);
        *x = x.clamp(TILE, MAP_PX - TILE);
        *y = y.clamp(TILE, MAP_PX - TILE);
        hit
    }

    /// Hareketi küçük adımlara bölerek çözer: hızlı araç ya da takılan kare (büyük dt) ince duvarın içinden geçemez.
    #[allow(clippy::too_many_arguments)]
    pub fn resolve_move(
        &self,
        ox: f32,
        oy: f32,
        x: &mut f32,
        y: &mut f32,
        r: f32,
        gate_open: bool,
        scratch: &mut Vec<u32>,
    ) -> bool {
        let (dx, dy) = (*x - ox, *y - oy);
        let step = (r * 0.6).max(6.0);
        let n = ((dx.hyp(dy) / step).ceil() as usize).clamp(1, 48);
        let (sx, sy) = (dx / n as f32, dy / n as f32);
        let (mut cx, mut cy) = (ox, oy);
        let mut hit = false;
        for _ in 0..n {
            let (px, py) = (cx, cy);
            cx += sx;
            cy += sy;
            hit |= self.resolve(&mut cx, &mut cy, r, gate_open, scratch);
            // V12: bölge sınırı görünmez duvar
            hit |= crate::areas::clamp(px, py, &mut cx, &mut cy);
        }
        *x = cx;
        *y = cy;
        hit
    }

    pub fn blocked(&self, x: f32, y: f32, r: f32, scratch: &mut Vec<u32>) -> bool {
        let (mut ax, mut ay) = (x, y);
        self.resolve(&mut ax, &mut ay, r, false, scratch)
    }

    /// Mermi için: nokta katı bir nesnenin içinde mi (ağaç gövdesi, bina, kaya)?
    pub fn solid_at(&self, x: f32, y: f32, scratch: &mut Vec<u32>) -> Option<usize> {
        self.query(x - 8.0, y - 8.0, x + 8.0, y + 8.0, scratch);
        for &i in scratch.iter() {
            let s = &self.statics[i as usize];
            if s.broken || matches!(s.kind, Kind::Deco | Kind::Bush | Kind::Gate | Kind::Lamp) {
                continue;
            }
            let inside = match s.shape {
                Shape::None => false,
                Shape::Circle(r) => (x - s.x).hyp(y - s.y) < r,
                Shape::Rect(hw, hh) => (x - s.x).abs() < hw && (y - s.y).abs() < hh,
            };
            if inside {
                return Some(i as usize);
            }
        }
        None
    }

    pub fn ground_names() -> [&'static str; ground::COUNT] {
        [
            "grass",
            "dark_grass",
            "dry_grass",
            "dirt",
            "gravel",
            "asphalt",
            "sidewalk",
            "concrete",
            "mud",
            "snow_dock",
            "ash",
            "desert_road",
            "swamp",
            "base_dirt",
            "r_main",
            "r_alt",
            "r_path",
            "r_void",
        ]
    }

    pub fn is_road_center(tx: usize, ty: usize) -> (bool, bool) {
        if tx >= OLD_TILES || ty >= OLD_TILES {
            let (_, v, h) = region_road(tx, ty);
            return (v, h);
        }
        let cx = tx >= 8 && (tx - 8) % 34 == 2;
        let cy = (6..WALL_Y).contains(&ty) && (ty - 6) % 30 == 2;
        (cx, cy)
    }
}

pub const ZONES_ALL: [Zone; 19] = [
    Zone::Camp,
    Zone::Forest,
    Zone::DeepForest,
    Zone::Swamp,
    Zone::Wall,
    Zone::SafeCity,
    Zone::Suburb,
    Zone::Downtown,
    Zone::Industrial,
    Zone::BossArena,
    Zone::Outpost,
    Zone::BurntForest,
    Zone::Desert,
    Zone::BlackSwamp,
    Zone::Military,
    Zone::Harbor,
    Zone::Home,
    Zone::Front,
    Zone::Deep,
];

pub mod terrain {
    //! Zemin parçası çizimi: karo malzeme haritasını dokularla piksel piksel harmanlar.
    //! Kenarlar alan bükme (domain warp) ile organik, büyük ölçekli ton dalgası tekrar hissini kırar.
    use crate::rng::value_noise;
    use crate::world::{ground, World, Zone, MAP_PX, MAP_TILES, TILE};

    #[derive(Default, Clone)]
    pub struct Textures {
        pub size: usize,
        /// her malzeme için ARGB pikseller (size*size); 14-17 bulunulan bölgenin dokuları (yoksa ortak dokuya düşer)
        pub tex: Vec<Vec<u32>>,
        /// bölge dokularının ait olduğu bölge (areas::AREAS indeksi); dışında kalan yer "boşluk" dokusuyla çizilir
        pub area: Option<usize>,
    }

    /// Zeminin çizimine yeten kopya: işçi iş parçacığı oyunun kilidini beklemeden çizer
    pub struct Land {
        world: World,
        tex: std::sync::Arc<Textures>,
    }

    impl Land {
        /// Dokular hazır değilse boş döner
        pub fn of(world: &World, tex: &std::sync::Arc<Textures>) -> Option<Land> {
            tex.ready().then(|| Land {
                world: world.bare(),
                tex: tex.clone(),
            })
        }
        pub fn render(&self, x0: f32, y0: f32, step: f32, w: usize, h: usize, out: &mut [u32]) {
            render_scaled(&self.world, &self.tex, x0, y0, step, w, h, out);
        }
    }

    impl Textures {
        pub fn ready(&self) -> bool {
            self.size > 0 && self.tex.len() >= ground::BASE_COUNT
        }
    }

    /// dokunun ortalama rengi (küçük ölçekli harita için)
    fn mean_color(t: &[u32]) -> u32 {
        if t.is_empty() {
            return 0xFF4F8A3A;
        }
        let (mut r, mut g, mut b) = (0u64, 0u64, 0u64);
        for &c in t {
            r += ((c >> 16) & 255) as u64;
            g += ((c >> 8) & 255) as u64;
            b += (c & 255) as u64;
        }
        let n = t.len() as u64;
        0xFF00_0000 | (((r / n) as u32) << 16) | (((g / n) as u32) << 8) | (b / n) as u32
    }

    /// bölge dokusu yüklenmemişse yerine geçen ortak doku
    fn fallback(m: u8) -> u8 {
        match m {
            ground::R_MAIN => ground::GRASS,
            ground::R_ALT => ground::DARK_GRASS,
            ground::R_PATH => ground::DIRT,
            ground::R_VOID => ground::DARK_GRASS,
            _ => m,
        }
    }

    /// V13 bölge küçük harita renkleri (dokuların ortalaması): [ana, ikinci, yol, boşluk]
    pub const AREA_COL: [[u32; 4]; 10] = [
        [0xFF587441, 0xFF3A3A1C, 0xFF6B4E35, 0xFF0A1A12],
        [0xFF3D4344, 0xFF808177, 0xFF555758, 0xFF151719],
        [0xFF2E2E30, 0xFF3B372F, 0xFF6D6A62, 0xFF131211],
        [0xFFEA974A, 0xFF813123, 0xFF927A5C, 0xFF0A0202],
        [0xFF373822, 0xFF0E3232, 0xFF4A4330, 0xFF0B0C0E],
        [0xFFBBCED6, 0xFFA0BED0, 0xFF8EA5B2, 0xFF16263C],
        [0xFF3E3424, 0xFF5B4E2B, 0xFF5A4A39, 0xFF212323],
        [0xFF417339, 0xFF417339, 0xFF7B7E53, 0xFF0A1A12],
        [0xFF373822, 0xFF0E3232, 0xFF4A4330, 0xFF0B0C0E],
        [0xFF2E2E30, 0xFF3B372F, 0xFF6D6A62, 0xFF131211],
    ];

    #[inline]
    fn warp_noise(seed: u64, x: f32, y: f32) -> f32 {
        value_noise(seed, x, y) * 0.65 + value_noise(seed ^ 0x55, x * 2.3, y * 2.3) * 0.35
    }

    #[inline]
    fn shade(c: u32, k: f32) -> u32 {
        let r = (((c >> 16) & 255) as f32 * k).min(255.0) as u32;
        let g = (((c >> 8) & 255) as f32 * k).min(255.0) as u32;
        let b = ((c & 255) as f32 * k).min(255.0) as u32;
        0xFF00_0000 | (r << 16) | (g << 8) | b
    }

    #[inline]
    fn mix(a: u32, b: u32, t: f32) -> u32 {
        let f = |s: u32| (s & 255) as f32;
        let ch = |sh: u32| {
            let va = f(a >> sh);
            let vb = f(b >> sh);
            ((va + (vb - va) * t) as u32 & 255) << sh
        };
        0xFF00_0000 | ch(16) | ch(8) | ch(0)
    }

    /// V8 bölge renk tonu: yanık orman kül grisi, çöl kum, kara bataklık koyu yosun, liman kar, askeri bölge haki.
    pub fn zone_tint(z: Zone, c: u32) -> u32 {
        let gray = |c: u32| {
            let l = (((c >> 16) & 255) * 30 + ((c >> 8) & 255) * 59 + (c & 255) * 11) / 100;
            0xFF00_0000 | (l << 16) | (l << 8) | l
        };
        match z {
            Zone::BurntForest => shade(mix(c, gray(c), 0.7), 0.62),
            Zone::Desert => mix(c, 0xFFD2B67E, 0.42),
            Zone::BlackSwamp => shade(mix(c, 0xFF24331E, 0.3), 0.8),
            Zone::Harbor => mix(shade(gray(c), 1.25), 0xFFE4ECF2, 0.5),
            Zone::Military => mix(c, 0xFF6E6A48, 0.22),
            // Cephe Hattı: is ve barut lekeli, soluk kahverengi
            Zone::Front => shade(mix(c, 0xFF5A4A36, 0.3), 0.85),
            Zone::Deep => shade(c, 0.8),
            _ => c,
        }
    }

    /// (x0, y0) dünya pikselinden başlayan `size`x`size` parçayı `out` içine yazar (ARGB).
    pub fn render_chunk(
        world: &World,
        tex: &Textures,
        x0: f32,
        y0: f32,
        size: usize,
        out: &mut [u32],
    ) {
        render_scaled(world, tex, x0, y0, 1.0, size, size, out);
    }

    /// V15 gerçek harita: aynı zemin çizimi küçük ölçekte (bir çıktı pikseli `step` dünya pikseli, `w`x`h`).
    /// Büyük adımda doku pikseli yerine dokunun ortalama rengi alınır (titreşimsiz, karonun gerçek tonu).
    pub fn render_scaled(
        world: &World,
        tex: &Textures,
        x0: f32,
        y0: f32,
        step: f32,
        w: usize,
        h: usize,
        out: &mut [u32],
    ) {
        let ts = tex.size.max(1);
        let coarse = step > 2.0;
        let means: Vec<u32> = if coarse {
            tex.tex.iter().map(|t| mean_color(t)).collect()
        } else {
            Vec::new()
        };
        // V19: harita ölçeğinde zemin düz renk değil, dokunun küçültülmüş hâli (kum dalgası, çatlak, çim, kar dokusu görünür):
        // her doku `f` katı kutu ortalamasıyla küçültülür, çıktı pikseli küçük dokudan okunur
        let f = (step.round() as usize).clamp(1, (ts / 8).max(1));
        let ms = (ts / f).max(1);
        let mips: Vec<Vec<u32>> = if coarse {
            tex.tex
                .iter()
                .map(|t| {
                    if t.len() < ts * ts {
                        return Vec::new();
                    }
                    let mut m = vec![0u32; ms * ms];
                    for my in 0..ms {
                        for mx in 0..ms {
                            let (mut r, mut g, mut b) = (0u32, 0u32, 0u32);
                            for dy in 0..f {
                                for dx in 0..f {
                                    let c = t[(my * f + dy) * ts + mx * f + dx];
                                    r += (c >> 16) & 255;
                                    g += (c >> 8) & 255;
                                    b += c & 255;
                                }
                            }
                            let n = (f * f) as u32;
                            m[my * ms + mx] =
                                0xFF00_0000 | ((r / n) << 16) | ((g / n) << 8) | (b / n);
                        }
                    }
                    m
                })
                .collect()
        } else {
            Vec::new()
        };
        let seed = world.seed;
        let warp = 26.0;
        let mat_at = |wx: f32, wy: f32| -> u8 {
            let tx = (wx / TILE).floor();
            let ty = (wy / TILE).floor();
            if tx < 0.0 || ty < 0.0 || tx >= MAP_TILES as f32 || ty >= MAP_TILES as f32 {
                return ground::DARK_GRASS;
            }
            world.ground_at(tx as usize, ty as usize)
        };
        let wet = World::near_water(x0, y0, x0 + w as f32 * step, y0 + h as f32 * step);
        // liman ve çölün kendi zemini mevsime boyanmaz
        let plain = !world.look.any()
            || matches!(tex.area, Some(crate::areas::HARBOR | crate::areas::DESERT));
        // yavaş değişen gürültüler (bükülme ve ton dalgası) sekiz pikselde bir hesaplanır, arası doğrusal doldurulur:
        // zemin daha az işle, daha çabuk çizilir
        let l = ((8.0 / step) as usize).max(1);
        let gw = w / l + 2;
        let slow: Vec<[f32; 5]> = (0..(h / l + 2) * gw)
            .map(|i| {
                let (wx, wy) = (
                    x0 + ((i % gw) * l) as f32 * step,
                    y0 + ((i / gw) * l) as f32 * step,
                );
                [
                    warp_noise(seed, wx / 90.0, wy / 90.0) * 2.0 - 1.0,
                    warp_noise(seed ^ 0x99, wx / 90.0, wy / 90.0) * 2.0 - 1.0,
                    warp_noise(seed ^ 0x3C1, wx / 230.0, wy / 230.0) * 2.0 - 1.0,
                    warp_noise(seed ^ 0x7E2, wx / 230.0, wy / 230.0) * 2.0 - 1.0,
                    value_noise(seed ^ 0x123, wx / 700.0, wy / 700.0) * 0.6
                        + value_noise(seed ^ 0x321, wx / 260.0, wy / 260.0) * 0.4,
                ]
            })
            .collect();
        let band = |top: usize, out: &mut [u32]| {
            for row in 0..out.len() / w {
                let py = top + row;
                let wy = y0 + py as f32 * step;
                let (gy, ky) = (py / l * gw, (py % l) as f32 / l as f32);
                for px in 0..w {
                    let wx = x0 + px as f32 * step;
                    let idx = row * w + px;
                    if wx < 0.0 || wy < 0.0 || wx >= MAP_PX || wy >= MAP_PX {
                        out[idx] = 0xFF1E3A22;
                        continue;
                    }
                    let (g, kx) = (gy + px / l, (px % l) as f32 / l as f32);
                    let [nx, ny, bx, by, big]: [f32; 5] = std::array::from_fn(|i| {
                        let (a, b) = (
                            slow[g][i] + (slow[g + 1][i] - slow[g][i]) * kx,
                            slow[g + gw][i] + (slow[g + gw + 1][i] - slow[g + gw][i]) * kx,
                        );
                        a + (b - a) * ky
                    });
                    // V19: karo malzemeleri karo merkezlerinden yumuşak (smoothstep) ağırlıkla karışır: kare basamaklar yerine
                    // yuvarlak, organik lekeler; iki büyük ölçekli bükme (90 ve 230 px) kenarı dalgalandırır, ince bükme kırar
                    let (sx, sy) = (wx + nx * warp + bx * 38.0, wy + ny * warp + by * 38.0);
                    let (fx, fy) = (sx / TILE - 0.5, sy / TILE - 0.5);
                    let (ix, iy) = (fx.floor(), fy.floor());
                    let sm = |t: f32| t * t * (3.0 - 2.0 * t);
                    let (ux, uy) = (sm(fx - ix), sm(fy - iy));
                    let corners = [
                        (
                            mat_at((ix + 0.5) * TILE, (iy + 0.5) * TILE),
                            (1.0 - ux) * (1.0 - uy),
                        ),
                        (
                            mat_at((ix + 1.5) * TILE, (iy + 0.5) * TILE),
                            ux * (1.0 - uy),
                        ),
                        (
                            mat_at((ix + 0.5) * TILE, (iy + 1.5) * TILE),
                            (1.0 - ux) * uy,
                        ),
                        (mat_at((ix + 1.5) * TILE, (iy + 1.5) * TILE), ux * uy),
                    ];
                    let mut acc: [(u8, f32); 4] = [(255, 0.0); 4];
                    for (mm, w) in corners {
                        if let Some(e) = acc.iter_mut().find(|e| e.0 == mm || e.0 == 255) {
                            e.0 = mm;
                            e.1 += w;
                        }
                    }
                    acc.sort_by(|a, b| b.1.total_cmp(&a.1));
                    let (mut m, mut m2) =
                        (acc[0].0, if acc[1].0 == 255 { acc[0].0 } else { acc[1].0 });
                    // kenar bandı: en güçlü iki malzemenin farkı küçükse ikisi harmanlanır (genişlik ~ 10 px)
                    let edge = acc[0].1 - acc[1].1;
                    // V13: bulunulan bölgenin dışı (sınırın ötesi) bölgenin boşluk dokusu
                    if let Some(a) = tex.area {
                        if crate::areas::area_exact(wx + nx * warp * 1.4, wy + ny * warp * 1.4)
                            != Some(a)
                        {
                            m = ground::R_VOID;
                            m2 = ground::R_VOID;
                        }
                    }
                    let sample = |mm: u8| -> u32 {
                        if !tex.ready() {
                            return 0xFF4F8A3A;
                        }
                        let mm =
                            if (mm as usize) < tex.tex.len() && !tex.tex[mm as usize].is_empty() {
                                mm
                            } else {
                                fallback(mm)
                            };
                        if coarse {
                            return match mips.get(mm as usize) {
                                Some(m) if !m.is_empty() => {
                                    let u = ((wx / f as f32) as usize) % ms;
                                    let v = ((wy / f as f32) as usize) % ms;
                                    m[v * ms + u]
                                }
                                _ => means.get(mm as usize).copied().unwrap_or(0xFF4F8A3A),
                            };
                        }
                        let t = &tex.tex[mm as usize];
                        let u = (wx as usize) % ts;
                        let v = (wy as usize) % ts;
                        t[v * ts + u]
                    };
                    let mut c = sample(m);
                    if m2 != m && !coarse {
                        // tam ölçekte kenar çizgi gibi durmaz: 3 piksellik tutamlar iki yana dağılarak seyrelir
                        let (a, b, wa) = if m < m2 {
                            (m, m2, acc[0].1)
                        } else {
                            (m2, m, acc[1].1)
                        };
                        let r = 2.0 * wa / (acc[0].1 + acc[1].1).max(1e-3) - 1.0;
                        let fade = ((1.0 - r.abs()) / 0.35).min(1.0);
                        let built = |v: u8| {
                            matches!(v, ground::ASPHALT | ground::SIDEWALK | ground::CONCRETE)
                        };
                        let reach = if built(a) || built(b) { 1.1 } else { 2.6 };
                        let (qx, qy) = ((wx / 3.0).floor() * 3.0, (wy / 3.0).floor() * 3.0);
                        let n = value_noise(seed ^ 0x7A1, qx / 34.0, qy / 34.0) * 0.38
                            + value_noise(seed ^ 0x7A2, qx / 13.0, qy / 13.0) * 0.34
                            + value_noise(seed ^ 0x7A3, qx / 5.0, qy / 5.0) * 0.28
                            - 0.5;
                        let s = r + fade * reach * n;
                        let k = (0.5 + s / 0.12).clamp(0.0, 1.0);
                        let (over, under) = (sample(a), sample(b));
                        let dark = (1.0 - (s + 0.14).abs() / 0.14).max(0.0) * (1.0 - k);
                        c = shade(mix(under, over, k), 1.0 - 0.2 * dark);
                        m = if k > 0.5 { a } else { b };
                    } else if m2 != m && edge < 0.16 {
                        // yumuşak geçiş + kenarda hafif gölge (çim üstte, toprak altta hissi)
                        let k = 1.0 - edge / 0.16;
                        c = mix(c, sample(m2), 0.5 * k);
                        c = shade(c, 1.0 - 0.1 * k);
                    }
                    // büyük ölçekli ton dalgası
                    let k = 0.9 + big * 0.18;
                    c = shade(c, k);
                    // bölge tonu (kenarları zeminle aynı bükülmeyle organik)
                    if !ground::own_color(m) {
                        let z = world.zone(wx + nx * warp * 1.6, wy + ny * warp * 1.6);
                        if !matches!(
                            z,
                            Zone::Camp
                                | Zone::Forest
                                | Zone::DeepForest
                                | Zone::Swamp
                                | Zone::Wall
                                | Zone::SafeCity
                                | Zone::Suburb
                                | Zone::Downtown
                                | Zone::Industrial
                                | Zone::BossArena
                                | Zone::Home
                        ) {
                            c = zone_tint(z, c);
                        }
                    }
                    // yol şeritleri (yalnız tam ölçekte)
                    if m == ground::ASPHALT && !coarse {
                        let tx = (wx / TILE) as usize;
                        let ty = (wy / TILE) as usize;
                        let (cx, cy) = World::is_road_center(tx, ty);
                        let lx = wx - (tx as f32 * TILE);
                        let ly = wy - (ty as f32 * TILE);
                        let dash_y = ((wy / 48.0) as i32) % 2 == 0;
                        let dash_x = ((wx / 48.0) as i32) % 2 == 0;
                        let vert = cx && !cy && (lx - TILE).abs() < 2.5 && dash_y;
                        let horiz = cy && !cx && (ly - TILE).abs() < 2.5 && dash_x;
                        if vert || horiz {
                            c = 0xFFE8E2C8;
                        }
                    }
                    if !plain && m != ground::R_VOID {
                        let n = value_noise(seed ^ 0x5EA5, wx / 46.0, wy / 46.0) * 0.6
                            + value_noise(seed ^ 0x5EA6, wx / 17.0, wy / 17.0) * 0.4;
                        // patikada kar ezilmiştir
                        let trodden = if m == ground::R_PATH { 0.55 } else { 1.0 };
                        c = world.look.paint(c, n, trodden);
                    }
                    if wet {
                        c = shore(world, c, wx, wy, coarse, &sample);
                    }
                    out[idx] = c;
                }
            }
        };
        // bölge haritası büyüktür: birkaç çekirdek bölüşür
        let hands = if coarse && h >= 200 {
            std::thread::available_parallelism()
                .map_or(1, |n| n.get())
                .clamp(2, 4)
        } else {
            1
        };
        if hands == 1 {
            band(0, out);
        } else {
            let rows = h.div_ceil(hands);
            std::thread::scope(|s| {
                for (i, part) in out.chunks_mut(rows * w).enumerate() {
                    let band = &band;
                    s.spawn(move || band(i * rows, part));
                }
            });
        }
    }

    /// Göl kıyısı: ıslak kum şeridi, sığda görünen dip; derinde saydamdır, altından su yüzeyi görünür
    fn shore(world: &World, c: u32, x: f32, y: f32, map: bool, sample: &dyn Fn(u8) -> u32) -> u32 {
        let d = world.water(x, y);
        if d < -44.0 {
            return c;
        }
        let snow = world.look.snow;
        let sand = shade(mix(sample(ground::R_PATH), 0xFFC9AE7C, 0.45), 0.96);
        let sand = mix(sand, 0xFFDCE6F0, snow * 0.7);
        if d < 0.0 {
            // çimenden kuma, sonra suyun ıslattığı koyu şerit
            let t = ((d + 44.0) / 24.0).clamp(0.0, 1.0);
            let damp = ((d + 13.0) / 9.0).clamp(0.0, 1.0);
            return shade(mix(c, sand, t * 0.92), 1.0 - 0.28 * damp);
        }
        if map {
            return mix(
                mix(0xFF4F8E9C, 0xFF1E4C66, (d / 120.0).min(1.0)),
                0xFFC4DCEB,
                snow,
            );
        }
        let clear = (1.0 - d / 74.0).clamp(0.0, 1.0);
        let a = (clear * clear * 0.72 * 255.0) as u32;
        (a << 24) | (shade(sand, 0.66) & 0x00FF_FFFF)
    }
}

pub mod areas {
    //! V15: her bölge kare, kendi başına bir harita; aralarındaki boşluk karanlıktır (yürünmez, hiçbir şey yoktur).
    //! Eski yollar, bölgeler arası geçitler ve fazla karakollar kalktı; her bölgenin tek girişi (büyücü + doğuş) var.
    //! V12 bölgeler: dünya ayrı haritalara bölündü. Bölgeler arasında yürünmez (görünmez sınır, ötesi karanlık);
    //! bölgeden bölgeye yalnız Büyücü Aldric ışınlar (her bölgenin giriş karakolunda bir büyücü durur).
    //! Harita ekranı yalnız bulunulan bölgeyi gösterir; büyücünün haritasında bölgeye dokununca yaratıklar, ganimet,
    //! önerilen seviye ve ücret yazar.
    use crate::data::{ZKind, ZOMBIES};
    use crate::world::{self, Zone, TILE};
    #[allow(unused_imports)]
    use crate::Hyp;
    use serde_json::{json, Value};

    pub struct Area {
        pub id: &'static str,
        pub name: &'static str,
        /// karo cinsinden dikdörtgenler (x0, y0, x1, y1); birleşimi bölgedir
        pub rects: &'static [(f32, f32, f32, f32)],
        /// büyücünün ışınlaması için gereken seviye
        pub level: u32,
        /// önerilen seviye aralığı
        pub rec: (u32, u32),
        pub cost: u32,
        pub zones: &'static [Zone],
        pub desc: &'static str,
    }

    pub const FOREST: usize = 0;
    pub const CITY: usize = 1;
    pub const DESERT: usize = 3;
    pub const SWAMP: usize = 4;
    pub const HARBOR: usize = 5;
    pub const FRONT: usize = 6;
    pub const HOME: usize = 7;
    /// Gizemli Ağacın altı: haritada yoktur, yalnız Derin Kök inişiyle girilir
    pub const DEEP: usize = 8;
    /// Açılışın gecesi (opening.rs): haritada yoktur
    pub const PAST: usize = 9;
    /// Titan'ın uyanabildiği bölgeler (başlangıç ormanı, cephe ve kişisel üs hariç)
    pub const TITAN_AREAS: &[usize] = &[1, 2, 3, 4, 5];
    /// Titan dilimi (sn)
    pub const TITAN_SLOT: f64 = 900.0;

    /// V15 kare bölgeler (karo): (x0, y0, kenar). Eski dünyanın içeriği bu karelerin içinde kalır; dışı boşluktur.
    /// Cephe Hattı eski doğu/güney şeridin yerine kuzeydoğuda tek bir karedir (üsler ızgarada, bkz. Bases.rs).
    pub const SQUARES: [(f32, f32, f32); 10] = [
        crate::region::FOREST, // Başlangıç Ormanı (kamp güneyde)
        (130.0, 0.0, 152.0),   // Yıkık Şehir (güney kenarı şehir suru)
        (370.0, 60.0, 210.0),  // Yanık Orman
        (190.0, 380.0, 170.0), // Çöl Otoyolu
        (8.0, 380.0, 170.0),   // Kara Bataklık
        (380.0, 380.0, 220.0), // Donmuş Liman
        (596.0, 0.0, 300.0),   // Cephe Hattı
        // Kişisel Üs (çevre duvarı kenarın bir karo içinde kalsın)
        (
            world::HOME_X0 as f32 - 2.0,
            world::HOME_Y0 as f32 - 2.0,
            (world::HOME_X1 - world::HOME_X0) as f32 + 5.0,
        ),
        (780.0, 400.0, 96.0), // Derin Kök: mağaralar birbirinin görüşüne girmez
        (660.0, 400.0, 72.0),
    ];

    const fn sq(i: usize) -> (f32, f32, f32, f32) {
        let (x, y, s) = SQUARES[i];
        (x, y, x + s, y + s)
    }

    pub const AREAS: &[Area] = &[
        Area { id: "forest", name: "Başlangıç Ormanı", rects: &[sq(0)], level: 1, rec: (1, 15), cost: 0,
            zones: &[Zone::Camp, Zone::Forest, Zone::DeepForest, Zone::Swamp],
            desc: "Kamp, sahra hastanesi ve köpek barınağı burada. Kampın çevresi sakin; nehrin ötesinde ve bataklıkta zombiler sertleşir." },
        Area { id: "city", name: "Yıkık Şehir", rects: &[sq(1)], level: 10, rec: (10, 50), cost: 30,
            zones: &[Zone::SafeCity, Zone::Suburb, Zone::Downtown, Zone::Industrial, Zone::BossArena],
            desc: "Güvenli bölgeden banliyöye, merkeze ve sanayiye. Elektronik, dişli, pil ve paslı anahtar burada." },
        Area { id: "burnt", name: "Yanık Orman", rects: &[sq(2)], level: 15, rec: (15, 25), cost: 45,
            zones: &[Zone::BurntForest],
            desc: "Yangından geriye kül ve kömürleşmiş ağaçlar kaldı. Koşucular ve karanlık zombiler dumanın içinde avlanır." },
        Area { id: "desert", name: "Çöl Otoyolu", rects: &[sq(3)], level: 20, rec: (20, 30), cost: 60,
            zones: &[Zone::Desert],
            desc: "Kumla örtülmüş otoyol ve terk edilmiş araçlar. Tank zombiler ve kuduz köpek sürüleri dolaşır." },
        Area { id: "bswamp", name: "Kara Bataklık", rects: &[sq(4)], level: 25, rec: (25, 35), cost: 75,
            zones: &[Zone::BlackSwamp],
            desc: "Zehirli sis ve kara su. Toksik zombilerin yuvası; gizemli maskeliler de görülmüş." },
        Area { id: "harbor", name: "Donmuş Liman", rects: &[sq(5)], level: 40, rec: (40, 50), cost: 100,
            zones: &[Zone::Harbor],
            desc: "Buzla kaplı rıhtım ve konteynerler. Dünyanın en tehlikeli zombileri burada." },
        Area { id: "front", name: "Cephe Hattı", rects: &[sq(6)], level: 10, rec: (28, 50), cost: 40,
            zones: &[Zone::Front],
            desc: "Devlet ve klan üslerinin kapıştığı savaş alanı. Zombi yok: üsleri askerler (botlar) korur. Klanınla üs ele geçir." },
        Area { id: "home", name: "Kişisel Üssüm", rects: &[sq(7)],
            level: 1, rec: (1, 50), cost: 0, zones: &[Zone::Home],
            desc: "Yalnız senin görebildiğin, duvarla çevrili güvenli üs. Sandıklarını burada kurarsın." },
        Area { id: "deep", name: "Derin Kök", rects: &[sq(8)], level: 12, rec: (12, 60), cost: 0, zones: &[Zone::Deep],
            desc: "Gizemli Ağacın altındaki kök yolları." },
        Area { id: "past", name: "O Gece", rects: &[sq(9)], level: 1, rec: (1, 1), cost: 0, zones: &[Zone::Deep], desc: "" },
    ];

    /// Nokta tam olarak hangi bölgenin karesinde (boşluktaysa None)
    pub fn area_exact(x: f32, y: f32) -> Option<usize> {
        let (tx, ty) = (x / TILE, y / TILE);
        AREAS.iter().position(|a| {
            a.rects
                .iter()
                .any(|&(x0, y0, x1, y1)| tx >= x0 && tx < x1 && ty >= y0 && ty < y1)
        })
    }

    /// Dünya pikselinin bölgesi (AREAS sırası); boşluktaki nokta için en yakın bölge
    pub fn area_at(x: f32, y: f32) -> usize {
        area_exact(x, y).unwrap_or_else(|| {
            let (tx, ty) = (x / TILE, y / TILE);
            let dist = |a: &Area| {
                a.rects
                    .iter()
                    .map(|&(x0, y0, x1, y1)| (tx.clamp(x0, x1) - tx).hyp(ty.clamp(y0, y1) - ty))
                    .fold(f32::MAX, f32::min)
            };
            (0..AREAS.len())
                .min_by(|&a, &b| dist(&AREAS[a]).total_cmp(&dist(&AREAS[b])))
                .unwrap_or(FOREST)
        })
    }

    /// Bölge sınırı görünmez duvardır: (ox, oy) bölgesinden çıkan hareket (boşluğa ya da başka bölgeye) eksen eksen geri
    /// alınır (sınır boyunca kayılır). Sınıra takıldıysa true.
    pub fn clamp(ox: f32, oy: f32, x: &mut f32, y: &mut f32) -> bool {
        let a = area_exact(ox, oy);
        if area_exact(*x, *y) == a {
            return false;
        }
        if area_exact(*x, oy) == a {
            *y = oy;
        } else if area_exact(ox, *y) == a {
            *x = ox;
        } else {
            *x = ox;
            *y = oy;
        }
        true
    }

    /// Bölgenin giriş noktası (büyücü ışınlaması ve ölünce doğma): bölgenin güvenli karakolu
    pub fn hub(i: usize) -> (f32, f32) {
        let post = |id: &str| {
            let l = world::landmark(id);
            (l.tx * TILE, (l.ty + 2.5) * TILE)
        };
        match AREAS.get(i).map(|a| a.id).unwrap_or("forest") {
            "city" => world::city_spawn(),
            "burnt" => post("burnt_post"),
            "desert" => post("desert_post"),
            "bswamp" => post("bswamp_post"),
            "harbor" => post("harbor_post"),
            "front" => world::front_spawn(),
            "home" => world::home_spawn(),
            _ => world::camp_spawn(),
        }
    }

    /// Bölgedeki yaratıklar: (tür, en düşük seviye, en yüksek seviye), ağırlığa göre sıralı (Titan ayrıca: titan_area)
    pub fn creatures(i: usize) -> Vec<(ZKind, u32, u32)> {
        let mut out: Vec<(ZKind, u32, u32, u32)> = Vec::new();
        for z in AREAS[i].zones {
            let (lo, hi) = z.level_range();
            for &(k, w) in z.spawns() {
                match out.iter_mut().find(|e| e.0 == k) {
                    Some(e) => {
                        e.1 = e.1.min(lo);
                        e.2 = e.2.max(hi);
                        e.3 += w;
                    }
                    None => out.push((k, lo, hi, w)),
                }
            }
        }
        out.sort_by_key(|o| std::cmp::Reverse(o.3));
        out.into_iter().map(|(k, lo, hi, _)| (k, lo, hi)).collect()
    }

    /// Bölgede çıkan eşyalar: önce bölgeye özel malzemeler (data::region_items), sonra temel malzemeler ve nadir hazır eşyalar
    pub fn drops(i: usize) -> Vec<&'static str> {
        let mut out: Vec<&'static str> = Vec::new();
        let mut add = |v: &[&'static str]| {
            for id in v {
                if !out.contains(id) {
                    out.push(id);
                }
            }
        };
        for z in AREAS[i].zones {
            let ids: Vec<&'static str> =
                crate::data::region_items(*z).iter().map(|e| e.0).collect();
            add(&ids);
        }
        let kinds = creatures(i);
        if !kinds.is_empty() {
            add(&["bone", "cloth"]);
        }
        for (k, _, _) in kinds {
            add(match k {
                ZKind::Dog => &["leather"],
                ZKind::Tank => &["scrap"],
                ZKind::Dark => &["neck_dark"],
                ZKind::Mystery => &["ring_hunter", "neck_amulet"],
                _ => &[],
            });
        }
        out
    }

    impl crate::game::Game {
        /// Büyücü haritası: tüm bölgeler (sınırlar, giriş noktası, kilit, yaratıklar, ganimet)
        pub fn areas_json(&self) -> Value {
            let here = area_at(self.player.x, self.player.y);
            let lv = self.progress.level;
            let list: Vec<Value> = AREAS
                .iter()
                .enumerate()
                .filter(|(i, _)| *i < DEEP)
                .map(|(i, a)| {
                    let (hx, hy) = hub(i);
                    // V13: önce bölgenin kendi yaratıkları (temel türün seviye aralığıyla)
                    let ranges = creatures(i);
                    let active: Vec<&crate::data::Species> =
                        crate::data::SPECIES.iter().filter(|s| s.area == a.id).collect();
                    let mut mobs: Vec<Value> = active
                        .iter()
                        .map(|s| {
                            let (lo, hi) = ranges.iter().find(|r| r.0 == s.base).map(|r| (r.1, r.2)).unwrap_or(a.rec);
                            json!({ "name": s.name, "sprite": format!("z/{}/idle_0_0", s.id), "lo": lo, "hi": hi, "color": ZOMBIES[s.base as usize].color })
                        })
                        .collect();
                    // bölge türü aynı rolü üstlendiyse klasik görünüş o bölgede çıkmaz: listede de yok
                    mobs.extend(creatures(i)
                        .iter()
                        .filter(|&&(k, _, _)| !active.iter().any(|s| s.base == k))
                        .map(|&(k, lo, hi)| {
                            let d = &ZOMBIES[k as usize];
                            json!({ "name": d.name, "sprite": format!("z/{}/idle_0_0", d.sprite), "lo": lo, "hi": hi, "color": d.color })
                        }));
                    if i == self.titan.1 && !self.titan_dead {
                        let d = &ZOMBIES[ZKind::Titan as usize];
                        mobs.insert(0, json!({ "name": format!("{} (Şimdi Burada!)", d.name), "sprite": "z/magma/idle_0_0", "lo": 50, "hi": 50, "color": d.color }));
                    }
                    if i == FRONT {
                        mobs.push(json!({ "name": "Üs Askeri (Bot)", "sprite": "npc/soldier", "lo": 28, "hi": 50, "color": 0xFFC8D0A0u32 }));
                        mobs.push(json!({ "name": "Keskin Nişancı (Bot)", "sprite": "npc/soldier", "lo": 28, "hi": 50, "color": 0xFFE0C080u32 }));
                        mobs.push(json!({ "name": "Kalkanlı Asker (Bot)", "sprite": "z/shieldbot/idle_0_0", "lo": 28, "hi": 50, "color": 0xFF9AC0E0u32 }));
                        mobs.push(json!({ "name": "Alev Makineli Asker (Bot)", "sprite": "z/flamebot/idle_0_0", "lo": 28, "hi": 50, "color": 0xFFFF9A4Au32 }));
                    }
                    json!({
                        "id": a.id, "name": a.name, "desc": a.desc, "i": i,
                        "rects": a.rects.iter().map(|&(x0, y0, x1, y1)| json!([x0 * TILE, y0 * TILE, x1 * TILE, y1 * TILE])).collect::<Vec<_>>(),
                        "hub": [hx, hy], "level": a.level, "rec": [a.rec.0, a.rec.1], "cost": a.cost,
                        "here": i == here, "open": lv >= a.level, "safe": a.zones.iter().all(|z| z.safe()),
                        "mobs": mobs, "drops": drops(i), "titan": i == self.titan.1 && !self.titan_dead,
                    })
                })
                .collect();
            let (_, ta, tx, ty) = self.titan;
            json!({ "areas": list, "here": here, "gold": self.progress.gold, "cd": self.wiz_cd.max(0.0), "near": self.near_wizard(),
                "titan": { "area": ta, "name": AREAS.get(ta).map(|a| a.name), "x": tx, "y": ty, "left": self.titan_left(), "dead": self.titan_dead },
                // gezgin tüccar kamyonetleri (haritada işaret)
                "merchant": self.caravans.iter().map(|c| { let p = self.caravan_park(c);
                    json!({ "x": c.x, "y": c.y, "parked": c.parked, "area": c.area, "park": [p.0, p.1] }) }).collect::<Vec<_>>() })
        }

        /// Titan zaman dilimi (15 dk): sunucu saati (üs saati) geldiyse onunla (her oyuncuda aynı), yoksa oyun süresiyle
        pub fn titan_slot(&self) -> i64 {
            if self.base_clock > 0.0 {
                (self.base_clock / (TITAN_SLOT * 1000.0)) as i64
            } else {
                // çevrimdışı: oyun süresiyle (oturumlar arası artar; her girişte 0. dilime dönüp Titan'ı yeniden doğurmaz)
                (self.progress.play_time / TITAN_SLOT) as i64
            }
        }

        /// Dilimin Titan'ı: bölge ve yer (tohum + dilimden; her istemcide aynı). Güvenli olmayan, boş bir yer seçilir.
        pub fn titan_spot(&self, slot: i64) -> (usize, f32, f32) {
            let mut rng = crate::rng::Rng::new(
                self.world.seed ^ 0x7174_A400 ^ (slot as u64).wrapping_mul(0x9E37_79B9_7F4A_7C15),
            );
            let a = TITAN_AREAS[rng.below(TITAN_AREAS.len() as u32) as usize];
            let mut scratch = Vec::new();
            for _ in 0..60 {
                let r = AREAS[a].rects[0];
                let tx = rng.range(r.0 + 20.0, r.2 - 20.0);
                let ty = rng.range(r.1 + 20.0, r.3 - 20.0);
                let (x, y) = (tx * TILE, ty * TILE);
                let z = self.world.zone(x, y);
                if !z.safe()
                    && z != Zone::Wall
                    && area_at(x, y) == a
                    && !self.world.blocked(x, y, 40.0, &mut scratch)
                {
                    return (a, x, y);
                }
            }
            let (hx, hy) = hub(a);
            (a, hx + 30.0 * TILE, hy)
        }

        /// V12.1: Titan her 15 dakikada başka bir bölgede uyanır (sabit arena yok). Dilim değişince eskisi kaybolur ve
        /// herkese duyurulur; oyuncu yaklaşınca doğar; o dilimde öldürülürse bir sonrakine kadar gelmez.
        pub(crate) fn update_titan(&mut self, px: f32, py: f32) {
            let slot = self.titan_slot();
            if slot != self.titan.0 {
                let (a, x, y) = self.titan_spot(slot);
                let first = self.titan.0 == i64::MIN;
                self.titan = (slot, a, x, y);
                // bu dilimde zaten öldürüldüyse (çıkıp yeniden girdiysek) yeniden doğmaz
                self.titan_dead = self.progress.titan_killed == slot;
                self.zombies.retain(|z| !z.boss || z.lord > 0);
                if !first {
                    self.warn(format!(
                        "TİTAN {} bölgesinde uyandı! 15 dakika orada kalacak.",
                        AREAS[a].name
                    ));
                }
            }
            let (_, _, bx, by) = self.titan;
            let alive = self
                .zombies
                .iter()
                .any(|z| z.boss && z.lord == 0 && z.state != crate::game::ZState::Dead);
            if !alive && !self.titan_dead && (bx - px).hyp(by - py) < 1600.0 {
                self.spawn_zombie_at(ZKind::Titan, 50, bx, by);
                self.events.push(crate::game::Event::Boss {
                    name: "TİTAN".into(),
                });
            }
        }

        /// Titan'ın kalan süresi (sn, dilim sonuna kadar)
        pub fn titan_left(&self) -> f32 {
            if self.base_clock > 0.0 {
                (TITAN_SLOT - (self.base_clock / 1000.0) % TITAN_SLOT) as f32
            } else {
                (TITAN_SLOT - self.progress.play_time % TITAN_SLOT) as f32
            }
        }

        /// Oyuncu bir büyücünün yanında mı (büyücü haritası yalnız onunla konuşurken açılır)
        pub fn near_wizard(&self) -> bool {
            let (px, py) = (self.player.x, self.player.y);
            self.npcs.iter().any(|n| {
                n.kind == crate::story::N_WIZARD
                    && (n.x - px).hyp(n.y - py) < 6.0 * crate::data::PX_PER_M
            })
        }
    }

    /// V13 bölge zemini: ortak malzemeyi bölgenin kendi dokusuna çevirir (ana, ikinci, yol). Beton (güvenli bölge, karargâh)
    /// ve üs içi çakıl olduğu gibi kalır. Bölge dokuları yalnız o bölgedeyken yüklenir (ground::R_*).
    pub fn region_ground(area: usize, m: u8, alt_noise: f32) -> u8 {
        use crate::world::ground::*;
        let (main, alt, path) = (R_MAIN, R_ALT, R_PATH);
        match (AREAS[area].id, m) {
            (_, CONCRETE) => m,
            ("forest", GRASS | DRY_GRASS) => {
                if alt_noise > 0.72 {
                    alt
                } else {
                    main
                }
            }
            ("forest", DARK_GRASS | MUD) => alt,
            ("forest", DIRT | GRAVEL) => path,
            ("city", ASPHALT) => main,
            ("city", SIDEWALK | GRASS | DRY_GRASS | DARK_GRASS) => alt,
            ("city", DIRT | GRAVEL) => path,
            ("burnt", ASH | GRASS | DARK_GRASS) => {
                if alt_noise > 0.74 {
                    alt
                } else {
                    main
                }
            }
            ("burnt", DRY_GRASS) => alt,
            ("burnt", DIRT | GRAVEL) => path,
            ("desert", DRY_GRASS | GRASS | DIRT | GRAVEL) => {
                if alt_noise > 0.8 {
                    alt
                } else {
                    main
                }
            }
            ("desert", DESERT_ROAD | ASPHALT) => path,
            ("bswamp", MUD | DARK_GRASS | GRASS) => main,
            ("bswamp", SWAMP) => alt,
            ("bswamp", DIRT | GRAVEL) => path,
            ("harbor", SNOW_DOCK) => {
                if alt_noise > 0.7 {
                    alt
                } else {
                    main
                }
            }
            ("harbor", ASPHALT | GRAVEL | DIRT) => path,
            ("front", MUD | BASE_DIRT) => main,
            ("front", DRY_GRASS | GRASS) => alt,
            ("front", DIRT) => path,
            ("home", GRASS | DRY_GRASS | DARK_GRASS) => main,
            ("home", BASE_DIRT | DIRT | GRAVEL) => path,
            _ => m,
        }
    }
}

#[cfg(test)]
mod place_tests {
    use super::*;

    /// Eşya yerine yakışır: yol eşyası yolun yanında, yığınlar bina önünde; çadırın yakınında ateş ya da çadır vardır
    #[test]
    fn everything_sits_where_it_belongs() {
        let w = World::generate(7);
        let name = |s: &Static| STATIC_NAMES[s.sprite as usize];
        let keep = |s: &Static| {
            LANDMARKS
                .iter()
                .any(|l| l.safe && (s.x / TILE - l.tx).hyp(s.y / TILE - l.ty) < l.r + 14.0)
                || base_defs()
                    .iter()
                    .any(|b| (s.x / TILE - b.tx).hyp(s.y / TILE - b.ty) < BASE_HALF * 1.5 + 8.0)
        };
        let (mut pile, mut bad) = (0, Vec::new());
        for s in &w.statics {
            let area = crate::areas::area_exact(s.x, s.y);
            if matches!(
                area,
                None | Some(
                    crate::areas::FOREST
                        | crate::areas::HOME
                        | crate::areas::DEEP
                        | crate::areas::PAST
                )
            ) || keep(s)
                || seat(name(s)) != Seat::Wall
            {
                continue;
            }
            pile += 1;
            let hub = crate::areas::hub(area.unwrap());
            let front = w.statics.iter().any(|b| matches!(b.shape, Shape::Rect(hw, hh) if (b.kind == Kind::Building || name(b) == "front_trench" || name(b) == "hq_command_tent" || name(b) == "desert_wreck") && (s.x - b.x).abs() < hw + TILE && (s.y - b.y - hh).abs() < 2.0 * TILE));
            if !front && (s.x - hub.0).hyp(s.y - hub.1) > 14.0 * TILE {
                bad.push(format!("{} {:.1},{:.1}", name(s), s.x / TILE, s.y / TILE));
            }
        }
        assert!(pile > 40, "yığın kalmadı: {pile}");
        assert!(bad.is_empty(), "{pile} yığından açıkta kalan: {bad:?}");
        let near = |s: &Static, names: &[&str], r: f32| {
            w.statics.iter().any(|o| {
                !std::ptr::eq(o, s)
                    && names.contains(&name(o))
                    && (o.x - s.x).hyp(o.y - s.y) < r * TILE
            })
        };
        let mut lone = Vec::new();
        for s in &w.statics {
            let area = crate::areas::area_exact(s.x, s.y);
            // yangın gecesi baştan sona elle dizilmiş bir sahnedir
            if area == Some(crate::areas::PAST) {
                continue;
            }
            let forest = area == Some(crate::areas::FOREST);
            // çadır ateşsiz ve yalnız durmaz; ormanda kütük ateşin, dibin ya da başka bir kütüğün yanındadır
            let fits = match name(s) {
                n if n.starts_with("tent") => near(
                    s,
                    &[
                        "campfire",
                        "hq_command_tent",
                        "watchtower",
                        "tent_olive",
                        "tent_patched",
                        "tent",
                    ],
                    9.0,
                ),
                "log" | "d_forest_1" if forest => near(
                    s,
                    &[
                        "campfire",
                        "stump",
                        "log",
                        "d_home_5",
                        "swamp_shack",
                        "d_forest_2",
                    ],
                    4.5,
                ),
                _ => true,
            };
            if !fits {
                lone.push(format!("{} {:.1},{:.1}", name(s), s.x / TILE, s.y / TILE));
            }
        }
        assert!(lone.is_empty(), "tek başına duran: {lone:?}");
    }
}
