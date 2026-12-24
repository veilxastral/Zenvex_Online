//! Oyuncu profili: hesap seviyesi, karakterler, yetenekler, envanter, ekipman, altın, görevler, pass, kozmetik.
use crate::data::{self, ItemKind, ITEMS};
use crate::inventory::{Inventory, BASE_SLOTS};
use serde::{Deserialize, Serialize};

pub const MAX_LEVEL: u32 = 50;
pub const MAX_CHAR_LEVEL: u32 = 10;
pub const CITY_LEVEL: u32 = 10;
/// Oyuncunun bu kadar seviye altındaki yaratıktan XP gelmez; XP_LEVEL_GAP/2'den fazla altındakinden yarım gelir (boss hariç).
pub const XP_LEVEL_GAP: u32 = 10;

/// Yaratık öldürme XP'sinin seviye farkına göre katsayısı.
pub fn xp_level_factor(player: u32, creature: u32, boss: bool) -> f32 {
    let gap = player.saturating_sub(creature);
    if boss || gap <= XP_LEVEL_GAP / 2 {
        1.0
    } else if gap <= XP_LEVEL_GAP {
        0.5
    } else {
        0.0
    }
}

/// Seviye için gereken XP. İlk 8 seviye hızlı (öğretici), sonra dikleşir (V12.2: eskiden 40. seviye ~120 öldürmeydi,
/// şimdi ~1.000): 50·l^1,6 × (1 + ((l − 8) / 7)^1,5). Sv 10 ≈ 2,1 bin, Sv 20 ≈ 19,6 bin, Sv 30 ≈ 76 bin, Sv 49 ≈ 386 bin.
pub fn xp_to_next(level: u32) -> u32 {
    let l = level as f32;
    let late = ((l - 8.0).max(0.0) / 7.0).powf(1.5);
    (50.0 * l.powf(1.6) * (1.0 + late)).round() as u32
}

#[derive(Clone, Copy, Debug, PartialEq, Eq)]
pub enum Branch {
    Power,
    Endurance,
    Agility,
    Survival,
}

pub struct SkillDef {
    pub id: usize,
    pub branch: Branch,
    pub name: &'static str,
    pub desc: &'static str,
    pub max: u8,
    pub req_level: u32,
    pub icon: &'static str,
}

pub const SKILLS: [SkillDef; 12] = [
    SkillDef {
        id: 0,
        branch: Branch::Power,
        name: "Demir Yumruk",
        desc: "Tüm hasar +%5",
        max: 10,
        req_level: 1,
        icon: "fist",
    },
    SkillDef {
        id: 1,
        branch: Branch::Power,
        name: "Keskin Göz",
        desc: "Kritik vuruş şansı +%2",
        max: 5,
        req_level: 5,
        icon: "star",
    },
    SkillDef {
        id: 2,
        branch: Branch::Power,
        name: "Sarsıcı Darbe",
        desc: "Vuruşların %20 şansla 1 sn sersemletir",
        max: 1,
        req_level: 15,
        icon: "skill",
    },
    SkillDef {
        id: 3,
        branch: Branch::Endurance,
        name: "Kalın Deri",
        desc: "Maksimum can +%4",
        max: 10,
        req_level: 1,
        icon: "heart",
    },
    SkillDef {
        id: 4,
        branch: Branch::Endurance,
        name: "Yenilenme",
        desc: "Can yenilenmesi +%20",
        max: 5,
        req_level: 5,
        icon: "plus",
    },
    SkillDef {
        id: 5,
        branch: Branch::Endurance,
        name: "Son Nefes",
        desc: "Ölümcül darbede 1 canla kal (90 sn bekleme)",
        max: 1,
        req_level: 15,
        icon: "shield",
    },
    SkillDef {
        id: 6,
        branch: Branch::Agility,
        name: "Hafif Adım",
        desc: "Hareket hızı +%2",
        max: 10,
        req_level: 1,
        icon: "bolt",
    },
    SkillDef {
        id: 7,
        branch: Branch::Agility,
        name: "Nefes Kontrolü",
        desc: "Dayanıklılık harcaması -%8",
        max: 5,
        req_level: 5,
        icon: "sound",
    },
    SkillDef {
        id: 8,
        branch: Branch::Agility,
        name: "Rüzgâr Gibi",
        desc: "Koşu hızı +%15",
        max: 1,
        req_level: 15,
        icon: "play",
    },
    SkillDef {
        id: 9,
        branch: Branch::Survival,
        name: "Toplayıcı",
        desc: "Ağaç/kaya/sandıktan +%10 fazla malzeme",
        max: 10,
        req_level: 1,
        icon: "wood",
    },
    SkillDef {
        id: 10,
        branch: Branch::Survival,
        name: "Şanslı",
        desc: "Nadir eşya düşme şansı +%6",
        max: 5,
        req_level: 5,
        icon: "gem",
    },
    SkillDef {
        id: 11,
        branch: Branch::Survival,
        name: "Pazarlıkçı",
        desc: "Tüccar fiyatları -%15, satış +%15",
        max: 1,
        req_level: 10,
        icon: "coin",
    },
];

#[derive(Clone, Debug, Default, Serialize, Deserialize)]
#[serde(default)]
pub struct Equipment {
    pub weapon: String,
    pub helmet: String,
    pub jacket: String,
    pub boots: String,
    pub bag: String,
    /// V9'da slotu kaldırıldı; eski kayıtlarda kuşanılı pelerin çantaya döner
    pub cloak: String,
    /// V8
    pub ring: String,
    pub necklace: String,
    /// V9
    pub pants: String,
    /// V17: kuşanılan eşyaların aşınması (binde; 0 = yeni, 1000 = kırık), sıra KEYS ile aynı
    pub wear: [u16; 8],
}

impl Equipment {
    /// Tüm ekipman slotları (arayüz sırası: sol sütun, sağ sütun)
    pub const KEYS: [&'static str; 8] = ["helmet", "jacket", "pants", "boots", "weapon", "bag", "ring", "necklace"];

    pub fn get(&self, key: &str) -> Option<&String> {
        Some(match key {
            "weapon" => &self.weapon,
            "helmet" => &self.helmet,
            "jacket" => &self.jacket,
            "boots" => &self.boots,
            "bag" => &self.bag,
            "cloak" => &self.cloak,
            "pants" => &self.pants,
            "ring" => &self.ring,
            "necklace" => &self.necklace,
            _ => return None,
        })
    }

    pub fn get_mut(&mut self, key: &str) -> Option<&mut String> {
        Some(match key {
            "weapon" => &mut self.weapon,
            "helmet" => &mut self.helmet,
            "jacket" => &mut self.jacket,
            "boots" => &mut self.boots,
            "bag" => &mut self.bag,
            "cloak" => &mut self.cloak,
            "pants" => &mut self.pants,
            "ring" => &mut self.ring,
            "necklace" => &mut self.necklace,
            _ => return None,
        })
    }

    pub fn key_for(kind: ItemKind) -> Option<&'static str> {
        Some(match kind {
            ItemKind::Weapon => "weapon",
            ItemKind::Helmet => "helmet",
            ItemKind::Jacket => "jacket",
            ItemKind::Boots => "boots",
            ItemKind::Bag => "bag",
            ItemKind::Pants => "pants",
            ItemKind::Ring => "ring",
            ItemKind::Necklace => "necklace",
            _ => return None,
        })
    }

    /// Kuşanılan eşyanın tanımı (kırık eşya etkisiz: zırh, yüzük ve kolye kırılınca sayılmaz; çanta bölmeleri kalır)
    pub fn def(&self, key: &str) -> Option<&'static data::ItemDef> {
        if key != "bag" && self.broken(key) {
            return None;
        }
        self.get(key).filter(|s| !s.is_empty()).and_then(|id| data::item_index(id)).map(|i| &ITEMS[i])
    }

    fn wear_idx(key: &str) -> Option<usize> {
        Self::KEYS.iter().position(|k| *k == key)
    }

    /// Kuşanılan eşyanın dayanıklılığı (binde)
    pub fn dur(&self, key: &str) -> u16 {
        Self::wear_idx(key).map_or(crate::inventory::DUR_FULL, |i| crate::inventory::DUR_FULL.saturating_sub(self.wear[i]))
    }

    pub fn set_dur(&mut self, key: &str, dur: u16) {
        if let Some(i) = Self::wear_idx(key) {
            self.wear[i] = crate::inventory::DUR_FULL.saturating_sub(dur.min(crate::inventory::DUR_FULL));
        }
    }

    /// Kuşanılan eşya kırık mı (dayanıklılık 0)
    pub fn broken(&self, key: &str) -> bool {
        self.get(key).is_some_and(|s| !s.is_empty()) && self.dur(key) == 0
    }

    /// Aşındırır; eşya bu vuruşla kırıldıysa true
    pub fn wear(&mut self, key: &str, amount: u16) -> bool {
        let durable = self.get(key).filter(|s| !s.is_empty()).and_then(|id| data::item_index(id)).is_some_and(crate::inventory::durable);
        let Some(i) = Self::wear_idx(key) else { return false };
        if !durable || self.wear[i] >= crate::inventory::DUR_FULL {
            return false;
        }
        self.wear[i] = (self.wear[i] + amount).min(crate::inventory::DUR_FULL);
        self.wear[i] >= crate::inventory::DUR_FULL
    }
}

#[derive(Clone, Debug, Default, Serialize, Deserialize)]
#[serde(default)]
pub struct QuestState {
    pub main: usize,
    pub main_progress: u32,
    pub day: u32,
    pub daily: Vec<(String, u32, bool)>,
    pub week: u32,
    pub weekly: Vec<(String, u32, bool)>,
    /// sezon görevleri (sezon değişince sıfırlanır)
    pub season: Vec<(String, u32, bool)>,
}

#[derive(Clone, Debug, Default, Serialize, Deserialize)]
#[serde(default)]
pub struct PassState {
    pub xp: u32,
    pub normal: bool,
    pub elite: bool,
    pub claimed_free: Vec<u32>,
    pub claimed_premium: Vec<u32>,
    /// sunucudaki sezon kimliği (değişince bilet ve sezon görevleri sıfırlanır)
    pub season: u32,
}

#[derive(Clone, Debug, Serialize, Deserialize)]
#[serde(default)]
pub struct Progress {
    pub name: String,
    pub level: u32,
    pub xp: u32,
    pub points: u32,
    pub skills: [u8; 12],
    pub gold: u32,
    pub gems: u32,
    pub inv: Inventory,
    pub eq: Equipment,
    /// silah kimliği → şarjördeki mermi
    pub mags: Vec<(String, u16)>,
    pub character: usize,
    pub unlocked: [bool; 4],
    pub char_level: [u32; 4],
    pub char_xp: [u32; 4],
    /// V15: karakter kartları (seviye bunlardan hesaplanır)
    #[serde(default)]
    pub char_cards: [u32; 4],
    /// V15: karakter görevleri (gün, karakter başına ilerleme, alındı mı)
    #[serde(default)]
    pub char_daily: CharDaily,
    pub quests: QuestState,
    pub pass: PassState,
    pub cosmetics: Vec<String>,
    pub frame: String,
    pub tag: String,
    /// karakter başına giyili kostüm kimliği (boş = varsayılan)
    pub costume: [String; 4],
    /// silah kimliği → kaplama kimliği
    pub skins: Vec<(String, String)>,
    /// Elmas Sandığı kaplamaları: giyili karakter ve araç kaplaması (sahiplik `cosmetics` içinde, sunucuyla eşitlenir)
    pub skin_char: String,
    pub skin_vehicle: String,
    /// sırttaki kanat (kozmetik kimliği; boş = yok)
    #[serde(default)]
    pub wings: String,
    /// yöneticinin taktığı kanat (V18: oyuncu seçemez; her oyun açılışında `wings` buna eşitlenir)
    #[serde(default)]
    pub wings_grant: String,
    /// V20 araç yuvası: takılan araç eşyası ("veh_moto" / "veh_car"; boş = yok). Çantadaki tuşla binilir.
    #[serde(default)]
    pub veh_eq: String,
    /// Titan'ın öldürüldüğü son zaman dilimi (yeniden girince aynı dilimde yeniden doğmasın)
    #[serde(default = "no_slot")]
    pub titan_killed: i64,
    /// kendi araçlarının canı [motosiklet, araba] (in/bin, oyundan çık/gir canı yenilemez); 0 = patladı
    #[serde(default = "veh_hp_full")]
    pub veh_hp: [f32; 2],
    /// patlayan aracın yeniden çağrılabileceği an (oyun süresi `play_time`, sn): çevrimdışı süre saymaz
    #[serde(default)]
    pub veh_ready: [f64; 2],
    /// sürüş aşınması birikimi (sn): in-bin sayacı sıfırlamaz
    #[serde(default)]
    pub veh_wear: [f32; 2],
    pub drone_targets: [bool; 3],
    // istatistikler
    pub kills: u32,
    pub kills_by: [u32; 8],
    pub trees: u32,
    pub crates: u32,
    pub crafted: u32,
    pub deaths: u32,
    pub boss_kills: u32,
    pub gold_earned: u32,
    pub play_time: f64,
    pub city_entered: bool,
    /// V4 skill ağacı: açılmış düğümler
    pub tree: Vec<u16>,
    pub dog_owned: bool,
    /// köpek gelişimi: hasar, can, can yenilenmesi (0–10)
    pub dog_lv: [u8; 3],
    /// hile/ödül ile verilen ek skill puanı (eski; ağaç artık elmasla açılır)
    pub extra_points: u32,
    /// ağaca harcanan toplam elmas (sıfırlanınca kredi olur)
    pub tree_spent: u32,
    /// sıfırlamadan kalan ağaç kredisi: yeni düğümlerde önce bu harcanır (elmas geri verilmez, kayıt doğrulayıcısı elmas artışını reddeder)
    pub tree_credit: u32,
    /// keşfedilen harita hücreleri (FOG_N satır × FOG_N bit; haritada bulut kalkar)
    pub fog: Vec<u64>,
    /// rehber ve görevci zincirleri
    pub story: crate::story::StoryState,
    /// V8: kişisel üsse kurulan sandıklar
    pub chests: Vec<crate::chests::Chest>,
    /// V8: ölünce kişisel üste doğ (büyücüden seçilir)
    pub home_spawn: bool,
    /// V12.1: kişisel üste kurulan kalıcı tezgâhlar (dünya pikseli)
    #[serde(default)]
    pub benches: Vec<(f32, f32)>,
    /// V12.2: gezgin tüccardan bu gelişte alınanlar (dilim, bölge, havuz sırası, adet)
    #[serde(default)]
    pub caravan_bought: Vec<(i64, u8, u16, u32)>,
    /// V9: etkinlik puanı sayaçları (istemci farkları sunucuya yollar)
    pub ev: EventStats,
    /// V15: son kayıttaki konum (dünya pikseli); oyuna yeniden girince (uygulama kapanıp açılsa da) buradan devam edilir
    #[serde(default)]
    pub last_pos: Option<(f32, f32)>,
}

/// Karakter görevleri: her gün her karakter için "o karakterle N zombi öldür" → o karakterin 1 kartı
#[derive(Clone, Debug, Default, Serialize, Deserialize)]
#[serde(default)]
pub struct CharDaily {
    pub day: u32,
    pub kills: [u32; 4],
    pub claimed: [bool; 4],
}

/// Etkinlik sayaçları: yalnız artar; istemci son gönderilenden farkı sunucuya yazar.
#[derive(Clone, Debug, Default, Serialize, Deserialize)]
#[serde(default)]
pub struct EventStats {
    pub soldier_kills: u32,
    pub base_caps: u32,
    pub dog_kills: u32,
    /// tehlikeli (güvenli olmayan) bölgede yaşayarak geçen saniye
    pub danger_secs: f64,
    /// PvP'de öldürülen oyuncu
    pub pvp_kills: u32,
}

/// Keşif ızgarası: 150×150 hücre (her hücre 6 kare = 384 px); satır başına 3 kelime (FOG_W).
/// Hücre boyu hiç değişmedi: V8 öncesi (60 satır × 1 kelime) ve V8-V10 (120 satır × 2 kelime) kayıtların bitleri
/// aynı hücrelere aynen taşınır (V11'de harita 900 karoya büyüdü).
pub const FOG_N: usize = 150;
pub const FOG_W: usize = 3;
/// V8-V10 düzeni (eski kayıtlar)
const FOG_N_V8: usize = 120;
const FOG_W_V8: usize = 2;

impl Progress {
    pub fn explored(&self, cx: usize, cy: usize) -> bool {
        if cx >= FOG_N || cy >= FOG_N {
            return false;
        }
        if self.fog.len() == 60 {
            return cx < 64 && self.fog.get(cy).is_some_and(|r| r >> cx & 1 == 1);
        }
        if self.fog.len() == FOG_N_V8 * FOG_W_V8 {
            return cx < 128 && cy < FOG_N_V8 && self.fog.get(cy * FOG_W_V8 + cx / 64).is_some_and(|r| r >> (cx % 64) & 1 == 1);
        }
        self.fog.get(cy * FOG_W + cx / 64).is_some_and(|r| r >> (cx % 64) & 1 == 1)
    }

    /// Eski (60×1) keşif kaydını yeni düzene çevirir.
    pub fn migrate_fog(&mut self) {
        if self.fog.len() == FOG_N * FOG_W {
            return;
        }
        let old = std::mem::take(&mut self.fog);
        self.fog = vec![0; FOG_N * FOG_W];
        if old.len() <= 64 {
            for (y, r) in old.iter().enumerate() {
                self.fog[y * FOG_W] = *r;
            }
        } else if old.len() == FOG_N_V8 * FOG_W_V8 {
            for y in 0..FOG_N_V8 {
                for k in 0..FOG_W_V8 {
                    self.fog[y * FOG_W + k] = old[y * FOG_W_V8 + k];
                }
            }
        }
    }

    /// Satır satır onaltılık dizgi (Kotlin: her satır FOG_W kelime, yüksek kelime önce)
    pub fn fog_rows(&self) -> Vec<String> {
        (0..FOG_N)
            .map(|y| {
                let w = |k: usize| {
                    if self.fog.len() == FOG_N * FOG_W {
                        self.fog[y * FOG_W + k]
                    } else if self.fog.len() == FOG_N_V8 * FOG_W_V8 {
                        if y < FOG_N_V8 && k < FOG_W_V8 { self.fog[y * FOG_W_V8 + k] } else { 0 }
                    } else if k == 0 {
                        self.fog.get(y).copied().unwrap_or(0)
                    } else {
                        0
                    }
                };
                (0..FOG_W).rev().map(|k| format!("{:016x}", w(k))).collect::<String>()
            })
            .collect()
    }

    /// (x, y) çevresini keşfedilmiş say; yeni hücre açıldıysa true
    pub fn reveal(&mut self, x: f32, y: f32, r_cells: i32) -> bool {
        self.migrate_fog();
        let cell = crate::world::MAP_PX / FOG_N as f32;
        let (cx, cy) = ((x / cell) as i32, (y / cell) as i32);
        let mut new = false;
        for dy in -r_cells..=r_cells {
            for dx in -r_cells..=r_cells {
                if dx * dx + dy * dy > r_cells * r_cells + 1 {
                    continue;
                }
                let (qx, qy) = (cx + dx, cy + dy);
                if qx < 0 || qy < 0 || qx >= FOG_N as i32 || qy >= FOG_N as i32 {
                    continue;
                }
                let word = &mut self.fog[qy as usize * FOG_W + qx as usize / 64];
                let bit = 1u64 << (qx as usize % 64);
                if *word & bit == 0 {
                    *word |= bit;
                    new = true;
                }
            }
        }
        new
    }
}

impl Default for Progress {
    fn default() -> Self {
        let mut p = Progress {
            name: "Hayatta Kalan".into(),
            level: 1,
            xp: 0,
            points: 0,
            skills: [0; 12],
            gold: 50,
            gems: 0,
            inv: Inventory::new(BASE_SLOTS),
            eq: Equipment::default(),
            mags: Vec::new(),
            character: 0,
            unlocked: [true, false, false, false],
            char_level: [1, 0, 0, 0],
            char_xp: [0; 4],
            char_cards: [1, 0, 0, 0],
            char_daily: CharDaily::default(),
            quests: QuestState::default(),
            pass: PassState::default(),
            cosmetics: Vec::new(),
            frame: String::new(),
            tag: String::new(),
            costume: Default::default(),
            skins: Vec::new(),
            skin_char: String::new(),
            skin_vehicle: String::new(),
            wings: String::new(),
            wings_grant: String::new(),
            veh_eq: String::new(),
            titan_killed: i64::MIN,
            veh_hp: veh_hp_full(),
            veh_ready: [0.0; 2],
            veh_wear: [0.0; 2],
            drone_targets: [true, true, true],
            kills: 0,
            kills_by: [0; 8],
            trees: 0,
            crates: 0,
            crafted: 0,
            deaths: 0,
            boss_kills: 0,
            gold_earned: 0,
            play_time: 0.0,
            city_entered: false,
            tree: Vec::new(),
            dog_owned: false,
            dog_lv: [0; 3],
            extra_points: 0,
            tree_spent: 0,
            tree_credit: 0,
            fog: Vec::new(),
            story: Default::default(),
            chests: Vec::new(),
            home_spawn: false,
            benches: Vec::new(),
            caravan_bought: Vec::new(),
            ev: EventStats::default(),
            last_pos: None,
        };
        p.inv.add_id("bandage", 3);
        p.inv.add_id("food", 2);
        p
    }
}

impl Progress {
    pub fn skill(&self, id: usize) -> f32 {
        self.skills[id] as f32
    }

    /// V15: karakter seviyesi kartlardan (her 25 kart +1); açık olanlar ilk kartla. Savaşçı her zaman açık.
    /// Eski kayıtlar: Savaşçı'nın XP ile kazanılmış seviyesi kart karşılığına çevrilir.
    pub fn sync_chars(&mut self) {
        if self.char_cards == [0; 4] {
            self.char_cards[0] = 1 + self.char_level[0].saturating_sub(1).min(9) * data::CHAR_CARDS_PER_LEVEL;
        }
        self.char_cards[0] = self.char_cards[0].max(1);
        for i in 0..4 {
            self.char_cards[i] = self.char_cards[i].min(data::CHAR_MAX_CARDS);
            self.char_level[i] = data::char_level_of(self.char_cards[i]);
            self.unlocked[i] = self.char_cards[i] > 0;
        }
        if !self.unlocked[self.character.min(3)] {
            self.character = 0;
        }
    }

    pub fn char_daily_kill(&mut self, day: u32) {
        let c = self.character.min(3);
        let d = &mut self.char_daily;
        if d.day != day {
            *d = CharDaily { day, ..Default::default() };
        }
        d.kills[c] = d.kills[c].saturating_add(1);
    }

    /// Karakter kartı ekler; karakter en üst seviyedeyse kartın elmas karşılığını döner
    pub fn add_char_card(&mut self, i: usize) -> u32 {
        if self.char_cards[i] >= data::CHAR_MAX_CARDS {
            return data::CHAR_DUPE_GEMS[data::CHARACTERS[i].rarity as usize];
        }
        self.char_cards[i] += 1;
        self.sync_chars();
        0
    }

    pub fn add_xp(&mut self, amount: u32) -> u32 {
        if self.level >= MAX_LEVEL {
            return 0;
        }
        let mut ups = 0;
        self.xp += amount;
        while self.level < MAX_LEVEL && self.xp >= xp_to_next(self.level) {
            self.xp -= xp_to_next(self.level);
            self.level += 1;
            self.points += 1;
            if self.level.is_multiple_of(5) {
                self.points += 1;
            }
            ups += 1;
        }
        if self.level >= MAX_LEVEL {
            self.xp = 0;
        }
        ups
    }

    pub fn add_gold(&mut self, g: u32) {
        self.gold = self.gold.saturating_add(g);
        self.gold_earned = self.gold_earned.saturating_add(g);
    }

    pub fn can_upgrade(&self, id: usize) -> Result<(), &'static str> {
        let def = SKILLS.get(id).ok_or("Geçersiz yetenek")?;
        if self.skills[id] >= def.max {
            return Err("Maksimum seviyede");
        }
        if self.level < def.req_level {
            return Err("Seviyen yetersiz");
        }
        if !id.is_multiple_of(3) && self.skills[id - 1] == 0 {
            return Err("Önce önceki yeteneği aç");
        }
        if self.points == 0 {
            return Err("Yetenek puanın yok");
        }
        Ok(())
    }

    pub fn upgrade(&mut self, id: usize) -> Result<(), &'static str> {
        self.can_upgrade(id)?;
        self.skills[id] += 1;
        self.points -= 1;
        Ok(())
    }

    pub fn reset_skills(&mut self) -> Result<(), &'static str> {
        let cost = 200 * self.level;
        if self.gold < cost {
            return Err("Yetersiz altın");
        }
        self.gold -= cost;
        let spent: u32 = self.skills.iter().map(|&s| s as u32).sum();
        self.points += spent;
        self.skills = [0; 12];
        Ok(())
    }

    // ---- ekipman
    /// V8: kask + ceket + bot zırhı (hasar × 100 / (100 + zırh)).
    pub fn armor(&self) -> f32 {
        ["helmet", "jacket", "pants", "boots"].iter().filter_map(|k| self.eq.def(k)).map(|d| d.armor).sum()
    }

    /// Ana çanta bölmesi: 20 slot, her 5 seviyede +2.
    pub fn inventory_cap(&self) -> usize {
        BASE_SLOTS + 2 * (self.level / 5) as usize
    }

    /// Bölme boyları: ana çanta + kuşanılan çantanın ek bölmeleri (en fazla 3).
    pub fn inv_pages(&self) -> Vec<usize> {
        Self::pages_for(self.inventory_cap(), self.eq.def("bag"))
    }

    fn pages_for(main: usize, bag: Option<&data::ItemDef>) -> Vec<usize> {
        let mut v = vec![main];
        if let Some(b) = bag {
            for _ in 0..(b.bonus as usize).min(crate::inventory::PAGES - 1) {
                v.push(b.armor as usize);
            }
        }
        v
    }

    /// V12.1 eşya temizliği: oyundan kalkan ara malzemeler (vida, çivi, bant…) çantada ve sandıklarda karşılığına
    /// dönüşür (1'e 1, data::RETIRE_INTO). Dönüşen toplam adet döner.
    pub fn retire_items(&mut self) -> u32 {
        let map: Vec<(u16, usize)> = crate::data::RETIRE_INTO
            .iter()
            .filter_map(|(a, b)| Some((crate::data::item_index(a)? as u16, crate::data::item_index(b)?)))
            .collect();
        let mut n = 0u32;
        // kuşanılmış silah da dönüşür (El Baltası → Bıçak)
        for (a, b) in crate::data::RETIRE_INTO {
            if self.eq.weapon == *a {
                self.eq.weapon = b.to_string();
                n += 1;
            }
        }
        let mut fix = |slots: &mut Vec<Option<crate::inventory::Slot>>| {
            let mut add: Vec<(usize, u32)> = Vec::new();
            for s in slots.iter_mut() {
                if let Some(cur) = *s {
                    if let Some(&(_, to)) = map.iter().find(|(from, _)| *from == cur.item) {
                        add.push((to, cur.count as u32));
                        n += cur.count as u32;
                        *s = None;
                    }
                }
            }
            add
        };
        let mut lost: Vec<(usize, u32)> = Vec::new();
        let back = fix(&mut self.inv.slots);
        for (item, c) in back {
            let from = crate::inventory::POCKETS.min(self.inv.slots.len());
            let left = crate::inventory::stack_into(&mut self.inv.slots[from..], item, c);
            if left > 0 {
                lost.push((item, left));
            }
        }
        for ch in self.chests.iter_mut() {
            for (item, c) in fix(&mut ch.slots) {
                crate::inventory::stack_into(&mut ch.slots, item, c);
            }
        }
        // çantaya sığmayan dönüşüm ilk sandığa (yoksa kaybolmaz: bir sonraki yerde açılan yere eklenir)
        for (item, c) in lost {
            if let Some(ch) = self.chests.first_mut() {
                crate::inventory::stack_into(&mut ch.slots, item, c);
            }
        }
        n
    }

    /// V15: oyundan tamamen kalkan eşyalar (ateşli silahlar, mermiler, pelerin, etkinlik kaskları) çantadan, sandıklardan
    /// ve kuşanılan slottan kaldırılır, karşılığı altın olarak verilir. Dönen değer verilen altındır.
    pub fn sell_off_retired(&mut self) -> u32 {
        let into: Vec<&str> = crate::data::RETIRE_INTO.iter().map(|(a, _)| *a).collect();
        let gone = |id: &str| !crate::data::item_in_game(id) && !into.contains(&id);
        let mut gold = 0u32;
        let mut strip = |slots: &mut Vec<Option<crate::inventory::Slot>>| {
            for s in slots.iter_mut() {
                if let Some(cur) = *s {
                    let it = &crate::data::ITEMS[cur.item as usize];
                    if gone(it.id) {
                        gold = gold.saturating_add(crate::data::retired_refund(it.id).saturating_mul(cur.count as u32));
                        *s = None;
                    }
                }
            }
        };
        strip(&mut self.inv.slots);
        for ch in self.chests.iter_mut() {
            strip(&mut ch.slots);
        }
        for slot in [&mut self.eq.weapon, &mut self.eq.helmet, &mut self.eq.cloak] {
            if !slot.is_empty() && gone(slot) {
                gold = gold.saturating_add(crate::data::retired_refund(slot));
                slot.clear();
            }
        }
        self.gold = self.gold.saturating_add(gold);
        gold
    }

    /// Çanta düzenini seviye ve kuşanılan çantaya göre günceller (eşya kaybolmaz).
    pub fn relayout_inv(&mut self) {
        let caps = self.inv_pages();
        let cur: Vec<usize> = self.inv.pages.iter().map(|&p| p as usize).collect();
        if cur != caps {
            self.inv.layout(&caps);
        }
    }

    pub fn bonus(&self) -> crate::rpg::Bonus {
        crate::rpg::bonus(self)
    }

    pub fn max_hp(&self) -> f32 {
        let b = self.bonus();
        (100.0 + 5.0 * (self.level - 1) as f32 + b.hp_flat) * (1.0 + b.hp_pct).max(0.5)
    }
    pub fn max_stamina(&self) -> f32 {
        100.0 + 2.0 * (self.level - 1) as f32
    }
    pub fn damage_mult(&self) -> f32 {
        1.0 + self.bonus().dmg_pct
    }
    /// Yumruk: temel 15 (+1/seviye), yakın dövüş düz bonusu, yüzde bonusları (Savaşçı Sv2/Sv7 + ağaç)
    pub fn fist_damage(&self) -> f32 {
        let b = self.bonus();
        (15.0 + 1.0 * (self.level - 1) as f32 + b.melee_flat) * (1.0 + b.fist_pct)
    }
    pub fn crit_chance(&self) -> f32 {
        0.05 + self.bonus().crit
    }
    pub fn stun_chance(&self) -> f32 {
        self.bonus().stun
    }
    pub fn regen_mult(&self) -> f32 {
        1.0 + self.bonus().regen
    }
    pub fn has_last_breath(&self) -> bool {
        self.bonus().last_breath
    }
    pub fn move_mult(&self) -> f32 {
        1.0 + self.bonus().speed
    }
    pub fn stamina_cost_mult(&self) -> f32 {
        (1.0 - self.bonus().stamina).max(0.3)
    }
    /// Takla bekleme süresi (sn)
    pub fn roll_cd(&self) -> f32 {
        5.0 * (1.0 - self.bonus().roll_cd)
    }
    pub fn run_mult(&self) -> f32 {
        if self.skills[8] > 0 {
            1.15
        } else {
            1.0
        }
    }
    /// Ağaç (t_axe_) ya da kaya (t_pick_) vuruş gücü: yalnız ELDE tutulan alet sayılır (taş 50, demir 100);
    /// alet çantadayken ya da elde silah varken yumruk gücü (25)
    pub fn tool_power(&self, prefix: &str) -> f32 {
        crate::data::item_index(&self.eq.weapon)
            .filter(|_| self.eq.weapon.starts_with(prefix) && !self.eq.broken("weapon"))
            .map_or(25.0, |i| crate::data::ITEMS[i].armor.max(25.0))
    }

    /// Alet kademesi: 0 yok, 1 taş, 2 demir — yumruk animasyonunda hangi aletin görüneceğini belirler
    pub fn tool_tier(&self, prefix: &str) -> f32 {
        let b = self.tool_power(prefix);
        if b >= 100.0 { 2.0 } else if b >= 50.0 { 1.0 } else { 0.0 }
    }

    pub fn gather_mult(&self) -> f32 {
        1.0 + 0.1 * self.skill(9)
    }
    pub fn luck(&self) -> f32 {
        0.06 * self.skill(10)
    }
    pub fn trade_bonus(&self) -> f32 {
        if self.skills[11] > 0 { 0.15 } else { 0.0 }
    }
    pub fn damage_resist(&self) -> f32 {
        self.bonus().dmg_taken
    }

    /// Çanta değişince kapanacak ek bölmelerde eşya varsa izin verme.
    fn bag_change_ok(&self, new_bag: Option<&data::ItemDef>) -> Result<(), &'static str> {
        let keep = Self::pages_for(self.inventory_cap(), new_bag).len();
        if (keep..self.inv.pages.len()).any(|p| self.inv.page_used(p) > 0) {
            return Err("Önce kapanacak çanta bölmelerini boşalt");
        }
        Ok(())
    }

    /// Envanterdeki slotu giy. Eskisini envantere geri koyar.
    pub fn equip_slot(&mut self, slot: usize) -> Result<&'static str, &'static str> {
        let s = self
            .inv
            .slots
            .get(slot)
            .copied()
            .flatten()
            .ok_or("Boş slot")?;
        let def = &ITEMS[s.item as usize];
        let key = Equipment::key_for(def.kind).ok_or("Bu eşya giyilemez")?;
        if key == "bag" {
            self.bag_change_ok(Some(def))?;
        }
        let old_dur = self.eq.dur(key);
        let target = self.eq.get_mut(key).ok_or("Bu eşya giyilemez")?;
        let old = std::mem::replace(target, def.id.to_string());
        self.eq.set_dur(key, s.dur);
        // yığından bir tane al (çanta/ekipman yığınlanmaz ama güvenli olsun)
        self.inv.take_n(slot, Some(1));
        self.relayout_inv();
        if !old.is_empty() {
            // çıkan eşya canıyla çantaya döner (çıkar-giy canı yenilemez)
            let back = crate::inventory::Slot { item: data::item_index(&old).unwrap_or(0) as u16, count: 1, dur: old_dur };
            if self.inv.put(back) > 0 {
                // yer kalmadıysa eski eşya son bölmeye eklenir (kaybolmaz)
                let caps: Vec<usize> = self.inv.pages.iter().map(|&p| p as usize).collect();
                let mut caps2 = caps.clone();
                *caps2.last_mut().unwrap() += 1;
                self.inv.layout(&caps2);
                self.inv.put(back);
            }
        }
        Ok(def.name)
    }

    /// V20: eldeki silah/alet boş cebe girer (canıyla); cebe dokununca yeniden ele alınır (use → kuşan)
    pub fn stash_weapon(&mut self, pocket: usize) -> Result<&'static str, &'static str> {
        if pocket >= crate::inventory::POCKETS {
            return Err("Geçersiz cep");
        }
        if self.inv.slots.get(pocket).copied().flatten().is_some() {
            return Err("Bu cep dolu");
        }
        let id = self.eq.weapon.clone();
        let i = data::item_index(&id).filter(|_| !id.is_empty()).ok_or("Elin zaten boş")?;
        let dur = self.eq.dur("weapon");
        self.eq.weapon.clear();
        self.eq.set_dur("weapon", crate::inventory::DUR_FULL);
        self.inv.slots[pocket] = Some(crate::inventory::Slot { item: i as u16, count: 1, dur });
        Ok(ITEMS[i].name)
    }

    pub fn unequip(&mut self, which: &str) -> Result<(), &'static str> {
        let id = self.eq.get(which).ok_or("Geçersiz slot")?.clone();
        if id.is_empty() {
            return Err("Zaten boş");
        }
        if which == "bag" {
            self.bag_change_ok(None)?;
        }
        // çıkarınca sığacak mı (çanta çıkarılıyorsa yalnız ana bölme kalır)
        let room = if which == "bag" {
            self.inv.page_range(0).map_or(0, |r| self.inv.slots[r].iter().filter(|s| s.is_none()).count())
        } else {
            self.inv.free_slots()
        };
        if room == 0 {
            return Err("Envanterde yer yok");
        }
        let dur = self.eq.dur(which);
        *self.eq.get_mut(which).unwrap() = String::new();
        self.eq.set_dur(which, crate::inventory::DUR_FULL);
        self.relayout_inv();
        self.inv.put(crate::inventory::Slot { item: data::item_index(&id).unwrap_or(0) as u16, count: 1, dur });
        Ok(())
    }

    pub fn mag(&self, weapon: &str) -> u16 {
        self.mags
            .iter()
            .find(|(w, _)| w == weapon)
            .map_or(0, |(_, m)| *m)
    }

    pub fn set_mag(&mut self, weapon: &str, m: u16) {
        match self.mags.iter_mut().find(|(w, _)| w == weapon) {
            Some(e) => e.1 = m,
            None => self.mags.push((weapon.to_string(), m)),
        }
    }

    // ---- görevler
    /// Günlük (3) ve haftalık (4) görevleri gün numarasına göre yeniler; hafta Pazartesi başlar.
    pub fn ensure_dailies(&mut self, day: u32) {
        if self.quests.day != day || self.quests.daily.is_empty() {
            self.quests.day = day;
            let n = data::DAILY_POOL.len();
            let picks = [(day as usize * 7) % n, (day as usize * 7 + 3) % n, (day as usize * 7 + 5) % n];
            self.quests.daily = picks.iter().map(|&i| (data::DAILY_POOL[i].id.to_string(), 0, false)).collect();
        }
        let week = (day + 3) / 7;
        if self.quests.week != week || self.quests.weekly.is_empty() {
            self.quests.week = week;
            let n = data::WEEKLY_POOL.len();
            self.quests.weekly = (0..4).map(|k| (data::WEEKLY_POOL[(week as usize * 3 + k * 2) % n].id.to_string(), 0, false)).collect();
            self.quests.weekly.dedup_by(|a, b| a.0 == b.0);
        }
        self.fill_season_quests();
    }

    /// Sezonun görev listesi: eksik görev eklenir, kalkan görev silinir, ilerleme korunur.
    fn fill_season_quests(&mut self) {
        let ids = crate::seasons::quest_ids(self.pass.season);
        if self.quests.season.len() == ids.len() && self.quests.season.iter().zip(&ids).all(|(q, id)| q.0 == *id) {
            return;
        }
        let old = std::mem::take(&mut self.quests.season);
        self.quests.season =
            ids.iter().map(|id| old.iter().find(|q| q.0 == *id).cloned().unwrap_or_else(|| (id.to_string(), 0, false))).collect();
    }

    /// Sunucudaki sezon değiştiyse bilet, ödüller ve sezon görevleri sıfırlanır.
    pub fn sync_season(&mut self, season: u32) -> bool {
        if season == 0 || self.pass.season == season {
            return false;
        }
        let first = self.pass.season == 0;
        // ilk eşitlemede (sezon sistemi öncesi kayıt) kademe korunur; ödül tablosu değiştiği için alınanlar sıfırlanır
        let xp = if first { self.pass.xp } else { 0 };
        self.pass = PassState { season, xp, ..Default::default() };
        if !first {
            self.quests.season.clear();
        }
        self.fill_season_quests();
        !first
    }

    /// Görev ilerlemesi (günlük, haftalık, sezon); tamamlanan görevlerin başlıklarını döndürür.
    pub fn quest_event(&mut self, kind: data::QuestKind, amount: u32) -> Vec<String> {
        let mut done = Vec::new();
        let mut bonus_xp = 0;
        let level = self.level;
        let find = |id: &str| -> Option<&'static data::QuestDef> {
            data::DAILY_POOL.iter().chain(data::WEEKLY_POOL).find(|q| q.id == id).or_else(|| crate::seasons::season_quest(id))
        };
        let lists = [&mut self.quests.daily, &mut self.quests.weekly, &mut self.quests.season];
        let mut gold = 0u32;
        let mut pass_xp = 0u32;
        for list in lists {
            for (id, prog, claimed) in list.iter_mut() {
                if *claimed {
                    continue;
                }
                let Some(q) = find(id) else { continue };
                if q.kind == kind {
                    if kind == data::QuestKind::Level {
                        *prog = (*prog).max(level);
                    } else {
                        *prog += amount;
                    }
                }
                if *prog >= q.goal {
                    *claimed = true;
                    gold = gold.saturating_add(q.gold);
                    pass_xp += q.pass_xp;
                    done.push(q.title.to_string());
                    bonus_xp += q.xp;
                }
            }
        }
        self.add_gold(gold);
        self.pass.xp += pass_xp;
        if bonus_xp > 0 {
            self.add_xp(bonus_xp);
        }
        // görev ödülü de kazançtır; biten görev bir daha sayılmadığı için bu zincir en çok görev sayısı kadar sürer
        if gold > 0 {
            done.extend(self.quest_event(data::QuestKind::Gold, gold));
        }
        done
    }

    pub fn pass_tier(&self) -> u32 {
        (1..=data::PASS_TIERS).take_while(|&t| self.pass.xp >= crate::seasons::xp_for(self.pass.season, t)).count() as u32
    }

    pub fn grant(&mut self, reward: &str) -> String {
        let (k, v) = reward.split_once(':').unwrap_or((reward, "1"));
        let n: u32 = v.parse().unwrap_or(1);
        match k {
            "gold" => {
                self.add_gold(n);
                format!("+{n} Altın")
            }
            "gem" => {
                self.gems += n;
                format!("+{n} Elmas")
            }
            // sezon görünümü: sahiplik sunucuda (zx_pass_claim → skins_owned), burada hemen giyilebilsin diye eklenir
            "skin" => {
                if !self.cosmetics.iter().any(|c| c == v) {
                    self.cosmetics.push(v.to_string());
                }
                format!("Yeni Kaplama: {}", data::skin(v).map_or(v, |s| s.name))
            }
            "cos" => {
                if !self.cosmetics.iter().any(|c| c == v) {
                    self.cosmetics.push(v.to_string());
                }
                let name = data::COSMETICS
                    .iter()
                    .find(|c| c.id == v)
                    .map_or(v, |c| c.name);
                format!("Kozmetik: {name}")
            }
            id => {
                let left = self.inv.add_id(id, n);
                let name = data::item(id).name;
                if left > 0 {
                    format!("{name} (çanta dolu, {left} adet kayboldu)")
                } else {
                    format!("+{n} {name}")
                }
            }
        }
    }
}

fn no_slot() -> i64 {
    i64::MIN
}

fn veh_hp_full() -> [f32; 2] {
    [crate::data::VEHICLES[1].hp, crate::data::VEHICLES[2].hp]
}

#[cfg(test)]
mod tests {
    #[allow(unused_imports)]
    use crate::Hyp;
    use super::*;

    /// V8-V10 keşif kaydı (120×2) V11 düzenine (150×3) aynı hücrelerle taşınır
    #[test]
    fn retired_items_convert() {
        let mut p = Progress::default();
        p.relayout_inv();
        p.inv.add_id("screw", 5);
        p.inv.add_id("tape", 3);
        p.inv.add_id("scrap", 2);
        assert_eq!(p.retire_items(), 8);
        assert_eq!(p.inv.count_id("screw") + p.inv.count_id("tape"), 0);
        assert_eq!(p.inv.count_id("scrap"), 7);
        assert_eq!(p.inv.count_id("cloth"), 3);
        // V17: El Baltası (çantada ve elde) bıçağa döner
        p.inv.add_id("w_hatchet", 1);
        p.eq.weapon = "w_hatchet".into();
        assert_eq!(p.retire_items(), 2);
        assert_eq!(p.inv.count_id("w_hatchet"), 0);
        assert_eq!(p.inv.count_id("w_knife"), 1);
        assert_eq!(p.eq.weapon, "w_knife");
        // kalan tariflerde ve tüccarda kaldırılan eşya yok
        for r in crate::data::RECIPES {
            assert!(crate::data::item_in_game(r.out), "{}", r.out);
            for (i, _) in r.inputs {
                assert!(crate::data::item_in_game(i) && crate::data::item_index(i).is_some(), "{} tarifinde {i}", r.out);
            }
        }
        for (id, _, _) in crate::data::MERCHANT {
            assert!(crate::data::item_in_game(id), "{id}");
        }
        // her eşyanın tek tarifi var
        let mut outs: Vec<&str> = crate::data::RECIPES.iter().map(|r| r.out).collect();
        outs.sort();
        let n = outs.len();
        outs.dedup();
        assert_eq!(outs.len(), n, "aynı eşyanın iki tarifi var");
    }

    #[test]
    fn retired_gear_becomes_gold() {
        let mut p = Progress::default();
        p.relayout_inv();
        p.inv.add_id("w_m4", 1);
        p.inv.add_id("ammo_9mm", 30);
        p.eq.helmet = "ev_blood_helm".into();
        p.inv.add_id("scrap", 2);
        let g0 = p.gold;
        let paid = p.sell_off_retired();
        assert_eq!(paid, crate::data::retired_refund("w_m4") + 30 * crate::data::retired_refund("ammo_9mm") + crate::data::retired_refund("ev_blood_helm"));
        assert_eq!(p.gold, g0 + paid);
        assert_eq!(p.inv.count_id("w_m4") + p.inv.count_id("ammo_9mm"), 0);
        assert!(p.eq.helmet.is_empty());
        assert_eq!(p.inv.count_id("scrap"), 2);
        assert_eq!(p.sell_off_retired(), 0);
    }

    #[test]
    fn fog_v8_migrates_to_v11() {
        let mut p = Progress::default();
        p.fog = vec![0; 240];
        // hücre (5, 3) ve (100, 119)
        p.fog[3 * 2] |= 1 << 5;
        p.fog[119 * 2 + 1] |= 1 << (100 - 64);
        assert!(p.explored(5, 3) && p.explored(100, 119));
        assert_eq!(p.fog_rows()[3].len(), 48);
        p.migrate_fog();
        assert_eq!(p.fog.len(), FOG_N * FOG_W);
        assert!(p.explored(5, 3) && p.explored(100, 119) && !p.explored(6, 3));
        // yeni şeritte keşif
        let cell = crate::world::MAP_PX / FOG_N as f32;
        p.reveal(145.0 * cell, 140.0 * cell, 0);
        assert!(p.explored(145, 140));
        assert!(p.fog_rows()[140].starts_with("0000"));
    }

    #[test]
    fn xp_curve_matches_design() {
        assert_eq!(xp_to_next(1), 50);
        assert_eq!(xp_to_next(8), 1393);
        // sonraki seviyeler dik: 40. seviye 20. seviyenin 10 katı kadar
        assert!(xp_to_next(20) > 18_000 && xp_to_next(20) < 21_000, "{}", xp_to_next(20));
        assert!(xp_to_next(40) > 10 * xp_to_next(20), "{}", xp_to_next(40));
    }

    #[test]
    fn level_up_gives_points() {
        let mut p = Progress::default();
        assert_eq!(p.add_xp(50), 1);
        assert_eq!(p.level, 2);
        assert_eq!(p.points, 1);
    }

    #[test]
    fn character_cards_level_and_dupes() {
        let mut p = Progress::default();
        p.sync_chars();
        assert!(p.unlocked[0] && !p.unlocked[3]);
        assert_eq!(p.add_char_card(3), 0);
        assert!(p.unlocked[3]);
        assert_eq!(p.char_level[3], 1);
        for _ in 0..25 {
            p.add_char_card(3);
        }
        assert_eq!(p.char_level[3], 2, "26. kartta 2. seviye");
        p.char_cards[1] = data::CHAR_MAX_CARDS;
        p.sync_chars();
        assert_eq!(p.char_level[1], 10);
        assert_eq!(p.add_char_card(1), data::CHAR_DUPE_GEMS[1], "en üst seviyede kart elmasa döner");
        // eski kayıt: Savaşçı XP ile 4. seviyedeydi → 76 kart
        let mut o = Progress::default();
        o.char_cards = [0; 4];
        o.char_level[0] = 4;
        o.sync_chars();
        assert_eq!(o.char_level[0], 4);
    }

    /// Ay değişince bilet ve sezon görevleri sıfırlanır; aynı sezonda ilerleme korunur
    #[test]
    fn season_rolls_over() {
        let mut p = Progress::default();
        assert!(!p.sync_season(1), "ilk eşitleme sıfırlama sayılmaz");
        p.pass.xp = 42_000;
        p.pass.elite = true;
        p.pass.claimed_free = vec![1, 2, 3];
        p.quest_event(data::QuestKind::Kill, 50);
        assert!(p.sync_season(2));
        assert_eq!((p.pass.season, p.pass.xp, p.pass.elite, p.pass.claimed_free.len()), (2, 0, false, 0));
        let ids: Vec<&str> = p.quests.season.iter().map(|q| q.0.as_str()).collect();
        assert_eq!(ids, crate::seasons::quest_ids(2));
        assert!(p.quests.season.iter().all(|q| q.1 == 0 && !q.2));
        p.quest_event(data::QuestKind::Kill, 7);
        assert!(!p.sync_season(2));
        p.fill_season_quests();
        assert_eq!(p.quests.season.iter().find(|q| q.0 == "sm_kill").unwrap().1, 7);
        for s in 3..=13 {
            assert!(p.sync_season(s));
            assert!(p.quests.season.iter().any(|q| q.0 == crate::seasons::season(s).unwrap().quest.id));
        }
    }

    /// Eski kayıttaki sandık görevi kaya görevine döner, diğerlerinin ilerlemesi kalır
    #[test]
    fn old_season_quests_keep_progress() {
        let mut p = Progress::default();
        p.pass.season = 1;
        p.quests.season = vec![("s_kill".into(), 900, false), ("s_crate".into(), 40, false)];
        p.fill_season_quests();
        assert_eq!(p.quests.season.len(), data::SEASON_QUESTS.len());
        assert_eq!(p.quests.season.iter().find(|q| q.0 == "s_kill").unwrap().1, 900);
        assert!(p.quests.season.iter().all(|q| q.0 != "s_crate"));
    }

    #[test]
    fn pass_tiers_get_harder() {
        use crate::seasons::xp_for;
        assert_eq!((xp_for(1, 10), xp_for(1, 20), xp_for(1, 30)), (10_000, 30_000, 80_000));
        assert_eq!((xp_for(2, 10), xp_for(2, 20), xp_for(2, 30)), (10_000, 25_000, 50_000));
        let mut p = Progress::default();
        p.pass.season = 1;
        p.pass.xp = 29_999;
        assert_eq!(p.pass_tier(), 19);
        p.pass.xp = 30_000;
        assert_eq!(p.pass_tier(), 20);
    }

    #[test]
    fn capacity_grows_with_level_and_weapon_equips() {
        let mut p = Progress::default();
        assert_eq!(p.inventory_cap(), BASE_SLOTS);
        p.level = 10;
        assert_eq!(p.inventory_cap(), BASE_SLOTS + 4);
        p.inv.add_id("w_knife", 1);
        let slot = p
            .inv
            .slots
            .iter()
            .position(|s| s.is_some_and(|s| ITEMS[s.item as usize].id == "w_knife"))
            .unwrap();
        p.equip_slot(slot).unwrap();
        assert_eq!(p.eq.weapon, "w_knife");
        assert_eq!(p.armor(), 0.0);
    }

    fn equip_id(p: &mut Progress, id: &str) -> Result<&'static str, &'static str> {
        p.inv.add_id(id, 1);
        let slot = p.inv.slots.iter().position(|s| s.is_some_and(|s| ITEMS[s.item as usize].id == id)).unwrap();
        p.equip_slot(slot)
    }

    #[test]
    fn ring_necklace_armor_bonuses() {
        let mut p = Progress::default();
        let (hp0, dmg0, crit0) = (p.max_hp(), p.damage_mult(), p.crit_chance());
        equip_id(&mut p, "ring_hunter").unwrap();
        equip_id(&mut p, "neck_bone").unwrap();
        equip_id(&mut p, "helm_basic").unwrap();
        equip_id(&mut p, "jacket_basic").unwrap();
        assert_eq!(p.eq.ring, "ring_hunter");
        assert_eq!(p.eq.necklace, "neck_bone");
        assert!((p.max_hp() - hp0 - 15.0).abs() < 0.01);
        assert!(p.damage_mult() > dmg0 && p.crit_chance() > crit0);
        assert!((p.armor() - 9.0).abs() < 0.01);
        // yüzük değişince eskisi çantaya döner
        equip_id(&mut p, "ring_copper").unwrap();
        assert_eq!(p.inv.count_id("ring_hunter"), 1);
        p.unequip("necklace").unwrap();
        assert_eq!(p.inv.count_id("neck_bone"), 1);
        assert!(p.unequip("necklace").is_err());
    }

    #[test]
    fn bag_opens_pages_and_guards_unequip() {
        let mut p = Progress::default();
        assert_eq!(p.inv.pages.len(), 1);
        equip_id(&mut p, "bag_police").unwrap();
        assert_eq!(p.inv.pages, vec![BASE_SLOTS as u16, 12, 12]);
        // ek bölmeye eşya koy: çanta çıkarılamaz, küçük çantayla değiştirilemez
        p.inv.add_id("wood", 1);
        let w = p.inv.slots.iter().position(|s| s.is_some_and(|s| ITEMS[s.item as usize].id == "wood")).unwrap();
        p.inv.move_to_page(w, 2).unwrap();
        assert!(p.unequip("bag").is_err());
        assert!(equip_id(&mut p, "bag_basic").is_err());
        // boşaltınca olur; askerî çanta 3 bölme açar
        let r = p.inv.page_range(2).unwrap();
        for i in r {
            p.inv.slots[i] = None;
        }
        let b = p.inv.slots.iter().position(|s| s.is_some_and(|s| ITEMS[s.item as usize].id == "bag_basic")).unwrap();
        p.inv.slots[b] = None;
        equip_id(&mut p, "bag_military").unwrap();
        assert_eq!(p.inv.pages, vec![BASE_SLOTS as u16, 16, 16, 16]);
        assert_eq!(p.inv.count_id("bag_police"), 1);
        p.unequip("bag").unwrap();
        assert_eq!(p.inv.pages.len(), 1);
        assert_eq!(p.inv.count_id("bag_military"), 1);
    }

    #[test]
    fn old_save_without_v8_fields_loads() {
        let mut p = Progress::default();
        p.inv.add_id("wood", 7);
        let mut v = serde_json::to_value(&p).unwrap();
        // V7 kaydı: bölme, yüzük, kolye ve sandık alanları yok
        v["inv"].as_object_mut().unwrap().remove("pages");
        v["eq"].as_object_mut().unwrap().remove("ring");
        v["eq"].as_object_mut().unwrap().remove("necklace");
        v.as_object_mut().unwrap().remove("chests");
        let mut q: Progress = serde_json::from_value(v).unwrap();
        assert!(q.chests.is_empty() && q.eq.ring.is_empty());
        q.inv.migrate();
        q.relayout_inv();
        assert_eq!(q.inv.pages, vec![BASE_SLOTS as u16]);
        assert_eq!(q.inv.count_id("wood"), 7);
    }

    #[test]
    fn quests_progress() {
        let mut p = Progress::default();
        p.ensure_dailies(3);
        assert_eq!(p.quests.daily.len(), 3);
        let g0 = p.gold;
        for _ in 0..5 {
            p.quest_event(data::QuestKind::Kill, 1);
        }
        let _ = g0;
    }

    #[test]
    fn grant_rewards() {
        let mut p = Progress::default();
        p.grant("gold:100");
        p.grant("cos:frame_gold");
        p.grant("cloak:1");
        assert!(p.cosmetics.contains(&"frame_gold".to_string()));
        assert_eq!(p.inv.count_id("cloak"), 1);
    }
}

#[cfg(test)]
mod xp_gap_tests {
    #[allow(unused_imports)]
    use crate::Hyp;
    use super::*;

    #[test]
    fn low_level_creatures_give_no_xp() {
        assert_eq!(xp_level_factor(20, 5, false), 0.0, "Sv 20, Sv 5 zombiden XP almamalı");
        assert_eq!(xp_level_factor(20, 10, false), 0.5);
        assert_eq!(xp_level_factor(20, 15, false), 1.0);
        assert_eq!(xp_level_factor(20, 25, false), 1.0);
        assert_eq!(xp_level_factor(40, 1, true), 1.0, "boss her zaman XP verir");
    }
}

pub mod inventory {
    //! Envanter: yığınlanabilir slotlar; cepler + en fazla 4 bölme (ana çanta + kuşanılan çantanın açtığı ek bölmeler).
    use crate::data::{self, ItemKind, ITEMS};
    use serde::{Deserialize, Serialize};

    pub const BASE_SLOTS: usize = 20;
    /// Çantanın sol yanındaki cepler: slots[0..POCKETS]. Oyunda hızlı kullanım tuşları olur;
    /// yalnız tüketilebilir eşya alır ve yerden toplanan eşya cebe kendiliğinden girmez (aynı yığına eklenir).
    pub const POCKETS: usize = 4;
    /// Çanta bölmeleri: 0 = ana çanta (seviyeyle büyür), 1-3 = kuşanılan çantanın açtığı ek bölmeler.
    pub const PAGES: usize = 4;

    /// Dayanıklılık birimi: binde (1000 = %100). Tekil ekipmanın (silah, alet, zırh, yüzük, kolye) canı;
    /// yığınlanan eşyada hep 1000.
    pub const DUR_FULL: u16 = 1000;

    fn dur_full() -> u16 {
        DUR_FULL
    }

    fn dur_is_full(d: &u16) -> bool {
        *d == DUR_FULL
    }

    #[derive(Clone, Copy, Debug, Serialize, Deserialize, PartialEq, Eq)]
    pub struct Slot {
        pub item: u16,
        pub count: u16,
        /// dayanıklılık (binde); tam olanlar kayda yazılmaz (eski kayıtlar tam sayılır)
        #[serde(default = "dur_full", skip_serializing_if = "dur_is_full")]
        pub dur: u16,
    }

    impl Slot {
        pub fn new(item: u16, count: u16) -> Slot {
            Slot { item, count, dur: DUR_FULL }
        }
    }

    /// Eşyanın dayanıklılığı var mı: yığınlanmayan ekipman (araç anahtarının canı aracın kendisinde; çantalar kırılmaz)
    pub fn durable(item: usize) -> bool {
        let d = &ITEMS[item];
        d.stack <= 1
            && matches!(
                d.kind,
                ItemKind::Weapon | ItemKind::Helmet | ItemKind::Jacket | ItemKind::Boots | ItemKind::Pants | ItemKind::Ring | ItemKind::Necklace
            )
    }

    /// Slotu dayanıklılığıyla koyar: yığınlanan eşya yığınlara, tekil eşya ilk boş yere (canı korunur). Sığmayan adet döner.
    pub fn put_slot(slots: &mut [Option<Slot>], s: Slot) -> u32 {
        if ITEMS[s.item as usize].stack > 1 {
            return stack_into(slots, s.item as usize, s.count as u32);
        }
        let mut left = s.count as u32;
        for x in slots.iter_mut() {
            if left == 0 {
                break;
            }
            if x.is_none() {
                *x = Some(Slot { count: 1, ..s });
                left -= 1;
            }
        }
        left
    }

    #[derive(Clone, Debug, Default, Serialize, Deserialize)]
    pub struct Inventory {
        pub slots: Vec<Option<Slot>>,
        /// eski kayıtlarda cepler yoktu: false ise başa 4 boş cep eklenir
        #[serde(default)]
        pub pk: bool,
        /// bölme boyları (slots = cepler + bölmeler sırayla); eski kayıtta boş → tek bölme sayılır
        #[serde(default)]
        pub pages: Vec<u16>,
    }

    /// Bir slot dizisine yığınları doldurarak ekler; sığmayan miktarı döndürür (sandıklar da kullanır).
    pub fn stack_into(slots: &mut [Option<Slot>], item: usize, mut count: u32) -> u32 {
        let stack = ITEMS[item].stack.max(1) as u32;
        for s in slots.iter_mut().flatten() {
            if count == 0 {
                break;
            }
            if s.item as usize == item && (s.count as u32) < stack {
                let put = (stack - s.count as u32).min(count);
                s.count += put as u16;
                count -= put;
            }
        }
        for s in slots.iter_mut() {
            if count == 0 {
                break;
            }
            if s.is_none() {
                let put = stack.min(count);
                *s = Some(Slot::new(item as u16, put as u16));
                count -= put;
            }
        }
        count
    }

    /// Slot dizisindeki yığını n kadar azaltır (n = None ise tamamı); alınanı döndürür.
    pub fn take_from(slots: &mut [Option<Slot>], idx: usize, n: Option<u32>) -> Option<Slot> {
        let cur = (*slots.get(idx)?)?;
        let n = n.unwrap_or(cur.count as u32).clamp(1, cur.count as u32) as u16;
        slots[idx] = if n < cur.count { Some(Slot { count: cur.count - n, ..cur }) } else { None };
        Some(Slot { count: n, ..cur })
    }

    /// Aralıktaki eşyaları türe göre sıralar ve yığınları birleştirir.
    pub fn sort_slots(slots: &mut [Option<Slot>]) {
        let mut totals: Vec<(usize, u32)> = Vec::new();
        for s in slots.iter().flatten() {
            match totals.iter_mut().find(|(i, _)| *i == s.item as usize) {
                Some(t) => t.1 += s.count as u32,
                None => totals.push((s.item as usize, s.count as u32)),
            }
        }
        totals.sort_by_key(|(i, _)| (kind_order(ITEMS[*i].kind), std::cmp::Reverse(ITEMS[*i].rarity), *i));
        for s in slots.iter_mut() {
            *s = None;
        }
        for (i, c) in totals {
            let left = stack_into(slots, i, c);
            debug_assert_eq!(left, 0);
        }
    }

    impl Inventory {
        pub fn new(cap: usize) -> Self {
            Inventory {
                slots: vec![None; cap + POCKETS],
                pk: true,
                pages: vec![cap as u16],
            }
        }

        /// Cepsiz eski kaydı yeni düzene çevirir.
        pub fn migrate(&mut self) {
            if !self.pk {
                for _ in 0..POCKETS {
                    self.slots.insert(0, None);
                }
                self.pk = true;
            }
            let total: usize = self.pages.iter().map(|&p| p as usize).sum();
            if self.pages.is_empty() || total + POCKETS != self.slots.len() {
                self.pages = vec![self.slots.len().saturating_sub(POCKETS) as u16];
            }
        }

        /// Bölmenin slot aralığı (cepler hariç).
        pub fn page_range(&self, page: usize) -> Option<std::ops::Range<usize>> {
            let len = *self.pages.get(page)? as usize;
            let start = POCKETS + self.pages[..page].iter().map(|&p| p as usize).sum::<usize>();
            Some(start..start + len)
        }

        /// Slot hangi bölmede (cep ise None)
        pub fn page_of(&self, idx: usize) -> Option<usize> {
            (0..self.pages.len()).find(|&p| self.page_range(p).is_some_and(|r| r.contains(&idx)))
        }

        /// Bölme düzenini değiştirir. Hiçbir eşya kaybolmaz: küçülen/kapanan bölmedeki eşyalar boş yere taşınır,
        /// yer yoksa son bölme geçici olarak büyür (boşaldıkça bir sonraki düzende küçülür).
        pub fn layout(&mut self, caps: &[usize]) {
            self.migrate();
            let caps: Vec<usize> = caps.iter().take(PAGES).copied().collect();
            let mut old: Vec<Vec<Option<Slot>>> = Vec::new();
            for p in 0..self.pages.len() {
                let r = self.page_range(p).unwrap();
                old.push(self.slots[r].to_vec());
            }
            let mut pages: Vec<Vec<Option<Slot>>> = Vec::new();
            let mut spill: Vec<Slot> = Vec::new();
            for (i, &cap) in caps.iter().enumerate() {
                let mut v = old.get(i).cloned().unwrap_or_default();
                if v.len() > cap {
                    spill.extend(v.drain(cap..).flatten());
                }
                v.resize(cap, None);
                pages.push(v);
            }
            for v in old.iter().skip(caps.len()) {
                spill.extend(v.iter().flatten().copied());
            }
            for s in spill {
                let mut left = s.count as u32;
                for v in pages.iter_mut() {
                    left = put_slot(v, Slot { count: left as u16, ..s });
                    if left == 0 {
                        break;
                    }
                }
                if left > 0 {
                    if pages.is_empty() {
                        pages.push(Vec::new());
                    }
                    pages.last_mut().unwrap().push(Some(Slot { count: left as u16, ..s }));
                }
            }
            let pockets: Vec<Option<Slot>> = self.slots[..POCKETS.min(self.slots.len())].to_vec();
            self.slots = pockets;
            self.slots.resize(POCKETS, None);
            self.pages = pages.iter().map(|v| v.len() as u16).collect();
            for v in pages {
                self.slots.extend(v);
            }
        }

        /// Bölmede eşya var mı
        pub fn page_used(&self, page: usize) -> usize {
            self.page_range(page).map_or(0, |r| self.slots[r].iter().filter(|s| s.is_some()).count())
        }

        /// Yığının bir kısmını aynı bölmedeki (yoksa herhangi bir) boş slota ayırır; yeni slotu döndürür.
        pub fn split(&mut self, from: usize, n: u32) -> Result<usize, &'static str> {
            let s = self.slots.get(from).copied().flatten().ok_or("Boş slot")?;
            if n == 0 || n >= s.count as u32 {
                return Err("Bölmek için daha küçük bir miktar seç");
            }
            let page = self.page_of(from).unwrap_or(0);
            let r = self.page_range(page).unwrap_or(POCKETS..self.slots.len());
            let to = r
                .clone()
                .find(|&i| self.slots[i].is_none())
                .or_else(|| (POCKETS..self.slots.len()).find(|&i| self.slots[i].is_none()))
                .ok_or("Çantada boş yer yok")?;
            self.slots[from] = Some(Slot { count: s.count - n as u16, ..s });
            self.slots[to] = Some(Slot { count: n as u16, ..s });
            Ok(to)
        }

        /// Yığının tamamını başka bölmeye taşır (önce aynı eşyanın yığınlarına).
        pub fn move_to_page(&mut self, from: usize, page: usize) -> Result<(), &'static str> {
            let r = self.page_range(page).ok_or("Bu bölme kapalı")?;
            if r.contains(&from) {
                return Ok(());
            }
            let s = self.slots.get(from).copied().flatten().ok_or("Boş slot")?;
            let left = put_slot(&mut self.slots[r], s);
            if left == s.count as u32 {
                return Err("Bölme dolu");
            }
            self.slots[from] = if left > 0 { Some(Slot { count: left as u16, ..s }) } else { None };
            Ok(())
        }

        /// Slottan n tane alır (None = tamamı).
        pub fn take_n(&mut self, idx: usize, n: Option<u32>) -> Option<Slot> {
            take_from(&mut self.slots, idx, n)
        }

        /// Tek bölmeyi sıralar.
        pub fn sort_page(&mut self, page: usize) {
            if let Some(r) = self.page_range(page) {
                sort_slots(&mut self.slots[r]);
            }
        }

        pub fn is_pocket(idx: usize) -> bool {
            idx < POCKETS
        }

        /// Cebe konabilir mi: tüketilebilir, benzin; V20: silah ve alet de (boş cebe dokununca eldeki cebe girer, cebe
        /// dokununca yeniden ele alınır)
        pub fn pocket_ok(item: usize) -> bool {
            matches!(ITEMS[item].kind, ItemKind::Consumable | ItemKind::Weapon) || ITEMS[item].id == "fuel"
        }

        /// Sürükle-bırak: aynı eşyaysa yığını birleştirir, değilse yer değiştirir.
        pub fn move_slot(&mut self, from: usize, to: usize) -> Result<(), &'static str> {
            let n = self.slots.len();
            if from >= n || to >= n {
                return Err("Geçersiz slot");
            }
            if from == to {
                return Ok(());
            }
            let a = self.slots[from].ok_or("Boş slot")?;
            let b = self.slots[to];
            if Self::is_pocket(to) && !Self::pocket_ok(a.item as usize) {
                return Err("Cebe yalnız iksir, yiyecek, ilk yardım, silah ve alet konur");
            }
            if let Some(b) = b {
                if b.item == a.item {
                    let stack = ITEMS[a.item as usize].stack.max(1);
                    let put = (stack.saturating_sub(b.count)).min(a.count);
                    self.slots[to] = Some(Slot { count: b.count + put, ..b });
                    self.slots[from] = if a.count > put { Some(Slot { count: a.count - put, ..a }) } else { None };
                    return Ok(());
                }
                if Self::is_pocket(from) && !Self::pocket_ok(b.item as usize) {
                    return Err("Cebe yalnız iksir, yiyecek, ilk yardım, silah ve alet konur");
                }
            }
            self.slots.swap(from, to);
            Ok(())
        }

        /// Eski API: ana bölmeyi büyütür, ek bölmeleri korur.
        pub fn resize(&mut self, cap: usize) {
            self.migrate();
            let mut caps: Vec<usize> = self.pages.iter().map(|&p| p as usize).collect();
            caps[0] = cap;
            self.layout(&caps);
        }

        pub fn count(&self, item: usize) -> u32 {
            self.slots
                .iter()
                .flatten()
                .filter(|s| s.item as usize == item)
                .map(|s| s.count as u32)
                .sum()
        }

        pub fn count_id(&self, id: &str) -> u32 {
            data::item_index(id).map_or(0, |i| self.count(i))
        }

        pub fn free_slots(&self) -> usize {
            self.slots.iter().skip(POCKETS).filter(|s| s.is_none()).count()
        }

        /// Ekler, sığmayan miktarı döndürür.
        /// Var olan slotu (dayanıklılığıyla) çantaya koyar: tekil ekipman canını korur. Sığmayan adet döner.
        pub fn put(&mut self, s: Slot) -> u32 {
            if ITEMS[s.item as usize].stack > 1 {
                return self.add(s.item as usize, s.count as u32);
            }
            let from = POCKETS.min(self.slots.len());
            put_slot(&mut self.slots[from..], s)
        }

        pub fn add(&mut self, item: usize, mut count: u32) -> u32 {
            let stack = ITEMS[item].stack.max(1) as u32;
            // önce ceplerdeki yığınlar (yerden alınan iksir cepteki yığına eklenir), sonra çanta
            for s in self.slots.iter_mut().flatten() {
                if count == 0 {
                    break;
                }
                if s.item as usize == item && (s.count as u32) < stack {
                    let put = (stack - s.count as u32).min(count);
                    s.count += put as u16;
                    count -= put;
                }
            }
            for s in self.slots.iter_mut().skip(POCKETS) {
                if count == 0 {
                    break;
                }
                if s.is_none() {
                    let put = stack.min(count);
                    *s = Some(Slot::new(item as u16, put as u16));
                    count -= put;
                }
            }
            count
        }

        pub fn add_id(&mut self, id: &str, count: u32) -> u32 {
            match data::item_index(id) {
                Some(i) => self.add(i, count),
                None => count,
            }
        }

        pub fn can_fit(&self, item: usize, count: u32) -> bool {
            let stack = ITEMS[item].stack.max(1) as u32;
            let mut room = 0u32;
            for (k, s) in self.slots.iter().enumerate() {
                match s {
                    None if k >= POCKETS => room += stack,
                    None => {}
                    Some(s) if s.item as usize == item => room += stack.saturating_sub(s.count as u32),
                    _ => {}
                }
            }
            room >= count
        }

        pub fn remove(&mut self, item: usize, count: u32) -> bool {
            if self.count(item) < count {
                return false;
            }
            let mut left = count;
            for s in self.slots.iter_mut().rev() {
                if left == 0 {
                    break;
                }
                if let Some(sl) = s {
                    if sl.item as usize == item {
                        let take = (sl.count as u32).min(left);
                        sl.count -= take as u16;
                        left -= take;
                        if sl.count == 0 {
                            *s = None;
                        }
                    }
                }
            }
            true
        }

        pub fn remove_id(&mut self, id: &str, count: u32) -> bool {
            data::item_index(id).is_some_and(|i| self.remove(i, count))
        }

        pub fn take_slot(&mut self, idx: usize) -> Option<Slot> {
            self.slots.get_mut(idx).and_then(|s| s.take())
        }

        /// Türe göre sırala ve yığınları birleştir (tüm bölmeler, cepler hariç).
        pub fn sort(&mut self) {
            let n = self.slots.len();
            sort_slots(&mut self.slots[POCKETS.min(n)..]);
        }
    }

    fn kind_order(k: ItemKind) -> u8 {
        match k {
            ItemKind::Weapon => 0,
            ItemKind::Ammo | ItemKind::Tool => 1,
            ItemKind::Helmet | ItemKind::Jacket | ItemKind::Pants | ItemKind::Boots | ItemKind::Bag | ItemKind::Cloak | ItemKind::Ring | ItemKind::Necklace => 2,
            ItemKind::Consumable => 3,
            ItemKind::Chest | ItemKind::Bench => 4,
            ItemKind::Material => 5,
            ItemKind::Currency => 6,
        }
    }

    #[cfg(test)]
    mod tests {
        #[allow(unused_imports)]
        use crate::Hyp;
        use super::*;

        #[test]
        fn stacking_and_removal() {
            let mut inv = Inventory::new(3);
            let wood = data::item_index("wood").unwrap();
            assert_eq!(inv.add(wood, 120), 0); // 50+50+20
            assert_eq!(inv.free_slots(), 0);
            assert_eq!(inv.add(wood, 40), 10);
            assert_eq!(inv.count(wood), 150);
            assert!(inv.remove(wood, 70));
            assert_eq!(inv.count(wood), 80);
            assert!(!inv.remove(wood, 500));
        }

        #[test]
        fn sort_merges() {
            let mut inv = Inventory::new(6);
            let wood = data::item_index("wood").unwrap();
            let glock = data::item_index("w_knife").unwrap();
            let p = POCKETS;
            inv.slots[p + 3] = Some(Slot::new(wood as u16, 10));
            inv.slots[p + 5] = Some(Slot::new(wood as u16, 15));
            inv.slots[p + 1] = Some(Slot::new(glock as u16, 1));
            inv.sort();
            assert_eq!(inv.slots[p].unwrap().item as usize, glock);
            assert_eq!(inv.slots[p + 1].unwrap().count, 25);
            assert!(inv.slots[p + 2].is_none());
        }

        #[test]
        fn pockets_move_and_stay() {
            let mut inv = Inventory::new(4);
            let pot = data::item_index("potion_heal").unwrap();
            let wood = data::item_index("wood").unwrap();
            inv.add(pot, 3);
            inv.add(wood, 5);
            // toplanan eşya cebe girmez
            assert!(inv.slots[..POCKETS].iter().all(|s| s.is_none()));
            let from = inv.slots.iter().position(|s| s.is_some_and(|s| s.item as usize == pot)).unwrap();
            inv.move_slot(from, 0).unwrap();
            assert_eq!(inv.slots[0].unwrap().count, 3);
            // odun cebe konamaz
            let w = inv.slots.iter().position(|s| s.is_some_and(|s| s.item as usize == wood)).unwrap();
            assert!(inv.move_slot(w, 1).is_err());
            // aynı iksir yerden alınınca cepteki yığına eklenir; sıralama cebe dokunmaz
            inv.add(pot, 2);
            assert_eq!(inv.slots[0].unwrap().count, 5);
            inv.sort();
            assert_eq!(inv.slots[0].unwrap().count, 5);
            // eski kayıt göçü
            let mut old = Inventory { slots: vec![Some(Slot::new(wood as u16, 1))], pk: false, pages: Vec::new() };
            old.migrate();
            assert_eq!(old.slots.len(), 1 + POCKETS);
            assert!(old.slots[POCKETS].is_some());
            assert_eq!(old.pages, vec![1]);
        }

        #[test]
        fn split_and_partial_take() {
            let mut inv = Inventory::new(4);
            let wood = data::item_index("wood").unwrap();
            inv.add(wood, 30);
            let from = POCKETS;
            let to = inv.split(from, 12).unwrap();
            assert_eq!(inv.slots[from].unwrap().count, 18);
            assert_eq!(inv.slots[to].unwrap().count, 12);
            assert!(inv.split(from, 18).is_err()); // tamamı bölünmez
            assert!(inv.split(from, 0).is_err());
            let got = inv.take_n(to, Some(5)).unwrap();
            assert_eq!(got.count, 5);
            assert_eq!(inv.slots[to].unwrap().count, 7);
            assert_eq!(inv.take_n(to, None).unwrap().count, 7);
            assert!(inv.slots[to].is_none());
            assert_eq!(inv.count(wood), 18);
        }

        #[test]
        fn pages_layout_keeps_items() {
            let mut inv = Inventory::new(4);
            let wood = data::item_index("wood").unwrap();
            let stone = data::item_index("stone").unwrap();
            inv.layout(&[4, 6, 6]);
            assert_eq!(inv.slots.len(), POCKETS + 16);
            assert_eq!(inv.page_range(1), Some(POCKETS + 4..POCKETS + 10));
            // ek bölmeye taşı
            inv.add(wood, 10);
            inv.move_to_page(POCKETS, 2).unwrap();
            assert_eq!(inv.page_used(2), 1);
            assert_eq!(inv.page_used(0), 0);
            inv.add(stone, 5);
            // bölmeler kapanınca eşyalar ana çantaya döner, kaybolmaz
            inv.layout(&[4]);
            assert_eq!(inv.pages, vec![4]);
            assert_eq!(inv.count(wood), 10);
            assert_eq!(inv.count(stone), 5);
            // ana çanta dolu iken kapanan bölmenin eşyası son bölmeyi geçici büyütür
            let mut full = Inventory::new(1);
            full.layout(&[1, 2]);
            full.add(wood, 50);
            full.add(stone, 50);
            full.add(data::item_index("cloth").unwrap(), 50);
            full.layout(&[1]);
            assert_eq!(full.count(wood) + full.count(stone), 100);
            assert_eq!(full.pages[0], 3);
            full.slots[POCKETS + 2] = None;
            full.slots[POCKETS + 1] = None;
            full.layout(&[1]);
            assert_eq!(full.pages, vec![1]);
        }

        #[test]
        fn sort_page_only_touches_that_page() {
            let mut inv = Inventory::new(3);
            inv.layout(&[3, 3]);
            let wood = data::item_index("wood").unwrap();
            let r1 = inv.page_range(1).unwrap();
            inv.slots[r1.start + 2] = Some(Slot::new(wood as u16, 4));
            inv.slots[r1.start] = Some(Slot::new(wood as u16, 3));
            inv.slots[POCKETS + 1] = Some(Slot::new(wood as u16, 1));
            inv.sort_page(1);
            assert_eq!(inv.slots[r1.start].unwrap().count, 7);
            assert!(inv.slots[r1.start + 1].is_none());
            assert_eq!(inv.slots[POCKETS + 1].unwrap().count, 1);
        }
    }

    #[cfg(test)]
    mod dur_tests {
        #[allow(unused_imports)]
        use crate::Hyp;
        use super::*;
        use crate::Progress;

        /// V17 dayanıklılık: çıkar-giy, bölme taşıma, sandık ve kayıt canı yenilemez; kırık silah yumruk olur; onarım bedelli
        #[test]
        fn durability_survives_moves_and_save() {
            let mut p = Progress::default();
            p.relayout_inv();
            p.inv.add_id("w_katana", 1);
            let slot = (0..p.inv.slots.len()).find(|&i| p.inv.slots[i].is_some_and(|s| ITEMS[s.item as usize].id == "w_katana")).unwrap();
            p.inv.slots[slot].as_mut().unwrap().dur = 400;
            p.equip_slot(slot).unwrap();
            assert_eq!(p.eq.dur("weapon"), 400);
            p.eq.wear("weapon", 100);
            p.unequip("weapon").unwrap();
            let s = p.inv.slots.iter().flatten().find(|s| ITEMS[s.item as usize].id == "w_katana").copied().unwrap();
            assert_eq!(s.dur, 300, "çıkarınca can korunmalı");
            // kayıt: tam olmayan can yazılır, okununca aynı
            let q: Progress = serde_json::from_str(&serde_json::to_string(&p).unwrap()).unwrap();
            let s2 = q.inv.slots.iter().flatten().find(|s| ITEMS[s.item as usize].id == "w_katana").copied().unwrap();
            assert_eq!(s2.dur, 300);
            // eski kayıt (dur alanı yok) tam sayılır
            let old: Slot = serde_json::from_str(r#"{"item":3,"count":1}"#).unwrap();
            assert_eq!(old.dur, DUR_FULL);
            assert!(!serde_json::to_string(&Slot::new(3, 1)).unwrap().contains("dur"));
        }

        #[test]
        fn broken_weapon_is_fist_until_repaired() {
            let mut g = crate::game::Game::new(4, Progress::default(), 0);
            g.progress.eq.weapon = "w_katana".into();
            assert_ne!(g.weapon().item, "");
            g.progress.eq.wear("weapon", DUR_FULL);
            assert!(g.progress.eq.broken("weapon"));
            assert_eq!(g.weapon().item, crate::data::WEAPONS[0].item, "kırık silah yumruk olmalı");
            // onarım yalnız tezgâh/Viktor yanında
            g.progress.gold = 100_000;
            let r = g.command(r#"{"cmd":"repair","eq":"weapon"}"#);
            assert!(r.contains("tezgâh") || r.contains("Viktor"), "{r}");
        }
    }
}

pub mod rpg {
    //! V4 gelişim sistemi: Savaşçı karakter seviyeleri (1–10), herkes için aynı skill ağacı, köpek yardımcı.
    //! Tüm sayısal etkiler `Bonus` içinde toplanır; Progress ve Game buradan okur.
    use crate::progress::Progress;
    use serde::Serialize;
    use std::sync::OnceLock;

    #[derive(Clone, Copy, Debug, PartialEq, Eq, Serialize)]
    pub enum Stat {
        MeleeFlat,
        FistPct,
        DmgPct,
        Crit,
        Stun,
        Lifesteal,
        BladePct,
        Reach,
        AtkSpeed,
        CritDmg,
        HpFlat,
        DmgTaken,
        Reflect,
        BlastRes,
        Regen,
        LastBreath,
        Dodge,
        Speed,
        RollCd,
        Stamina,
        IFrame,
    }

    /// Bir istatistiğin oyuncuya gösterilen açıklaması.
    pub fn stat_text(s: Stat, v: f32) -> String {
        let p = (v * 100.0).round() as i32;
        match s {
            Stat::MeleeFlat => format!("Yakın dövüş hasarı +{v:.0}"),
            Stat::FistPct => format!("Yumruk hasarı +%{p}"),
            Stat::DmgPct => format!("Tüm hasar +%{p}"),
            Stat::Crit => format!("Kritik vuruş şansı +%{p}"),
            Stat::Stun => format!("Sersemletme şansı +%{p}"),
            Stat::Lifesteal => format!("Yakın dövüş hasarının %{p}'i kadar can çalar"),
            Stat::BladePct => format!("Bıçak ve katana hasarı +%{p}"),
            Stat::Reach => format!("Silah menzili +%{p}"),
            Stat::AtkSpeed => format!("Silah saldırı hızı +%{p}"),
            Stat::CritDmg => format!("Kritik vuruş hasarı +%{p}"),
            Stat::HpFlat => format!("Can +{v:.0}"),
            Stat::DmgTaken => format!("Alınan hasar −%{p}"),
            Stat::Reflect => format!("Alınan hasarın %{p}'ini saldırana yansıtır"),
            Stat::BlastRes => format!("Patlama koruması +%{p}"),
            Stat::Regen => format!("Can yenilenmesi +%{p}"),
            Stat::LastBreath => "Ölümcül darbede 1 canla kalırsın (120 sn'de bir)".into(),
            Stat::Dodge => format!("Hasardan kaçınma şansı +%{p}"),
            Stat::Speed => format!("Hareket hızı +%{p}"),
            Stat::RollCd => format!("Takla bekleme süresi −%{p}"),
            Stat::Stamina => format!("Dayanıklılık tüketimi −%{p}"),
            Stat::IFrame => format!("Takladan sonra +{v:.1} sn hasar almama"),
        }
    }

    #[derive(Clone, Debug, Serialize)]
    pub struct Node {
        pub id: u16,
        /// 0 yakın dövüş, 1 silah ustalığı (bıçak/katana), 2 dayanıklılık, 3 çeviklik, 255 merkez
        pub branch: u8,
        pub x: f32,
        pub y: f32,
        pub stat: Stat,
        pub val: f32,
        /// 0 küçük, 1 belirgin, 2 anahtar
        pub kind: u8,
        pub name: String,
        pub desc: String,
        pub links: Vec<u16>,
    }

    pub const BRANCHES: [&str; 4] = ["Yakın Dövüş", "Silah Ustalığı", "Dayanıklılık", "Çeviklik"];

    struct BranchDef {
        dir: (f32, f32),
        small: &'static [(Stat, f32)],
        notable: (&'static str, Stat, f32),
        keys: [(&'static str, Stat, f32); 3],
    }

    const DEFS: [BranchDef; 4] = [
        BranchDef {
            dir: (0.0, -1.0),
            small: &[(Stat::MeleeFlat, 5.0), (Stat::FistPct, 0.03), (Stat::Crit, 0.01), (Stat::MeleeFlat, 5.0), (Stat::DmgPct, 0.02)],
            notable: ("Ağır El", Stat::FistPct, 0.08),
            keys: [("Kan Emici", Stat::Lifesteal, 0.03), ("Sarsıcı Darbe", Stat::Stun, 0.15), ("Yıkım", Stat::DmgPct, 0.15)],
        },
        BranchDef {
            dir: (1.0, 0.0),
            small: &[(Stat::BladePct, 0.05), (Stat::Reach, 0.04), (Stat::Crit, 0.01), (Stat::BladePct, 0.05), (Stat::AtkSpeed, 0.03)],
            notable: ("Usta Kılıç", Stat::BladePct, 0.10),
            keys: [("Kanlı Kenar", Stat::CritDmg, 0.30), ("Rüzgâr Kesik", Stat::AtkSpeed, 0.15), ("Ölüm Ustası", Stat::BladePct, 0.20)],
        },
        BranchDef {
            dir: (0.0, 1.0),
            small: &[(Stat::HpFlat, 10.0), (Stat::DmgTaken, 0.01), (Stat::Reflect, 0.01), (Stat::BlastRes, 0.10), (Stat::Regen, 0.10)],
            notable: ("Kalın Deri", Stat::HpFlat, 30.0),
            keys: [("Kaya", Stat::DmgTaken, 0.08), ("Son Nefes", Stat::LastBreath, 1.0), ("Titan Derisi", Stat::HpFlat, 150.0)],
        },
        BranchDef {
            dir: (-1.0, 0.0),
            small: &[(Stat::Dodge, 0.01), (Stat::Speed, 0.02), (Stat::RollCd, 0.05), (Stat::Stamina, 0.05), (Stat::Dodge, 0.01)],
            notable: ("Rüzgâr", Stat::Speed, 0.06),
            keys: [("Gölge Adım", Stat::IFrame, 0.5), ("Fırtına", Stat::Speed, 0.10), ("Hayalet", Stat::Dodge, 0.08)],
        },
    ];

    /// Ağaç: merkez + 4 dal; her dalda 15 düğümlük ana yol (5/10/15'te anahtar) ve 3 yan kol (4 düğüm, sonda belirgin).
    pub fn tree() -> &'static [Node] {
        static T: OnceLock<Vec<Node>> = OnceLock::new();
        T.get_or_init(|| {
            let mut v: Vec<Node> = Vec::new();
            v.push(Node {
                id: 0, branch: 255, x: 0.0, y: 0.0, stat: Stat::HpFlat, val: 0.0, kind: 1,
                name: "Hayatta Kalan".into(), desc: "Başlangıç noktası. Buraya komşu düğümlerden başla.".into(), links: vec![],
            });
            fn link(v: &mut [Node], a: u16, b: u16) {
                v[a as usize].links.push(b);
                v[b as usize].links.push(a);
            }
            for (bi, d) in DEFS.iter().enumerate() {
                let (dx, dy) = d.dir;
                let (px, py) = (-dy, dx); // dala dik yön
                let mut prev = 0u16;
                let mut si = 0usize;
                for depth in 1..=15u32 {
                    let id = v.len() as u16;
                    let key = depth % 5 == 0;
                    let (stat, val, kind, name) = if key {
                        let k = d.keys[(depth / 5 - 1) as usize];
                        (k.1, k.2, 2u8, k.0.to_string())
                    } else {
                        let s = d.small[si % d.small.len()];
                        si += 1;
                        (s.0, s.1, 0u8, String::new())
                    };
                    let desc = stat_text(stat, val);
                    let name = if name.is_empty() { desc.clone() } else { name };
                    v.push(Node {
                        id, branch: bi as u8, x: dx * depth as f32, y: dy * depth as f32, stat, val, kind, name, desc, links: vec![],
                    });
                    link(&mut v, prev, id);
                    prev = id;
                    // yan kollar 3., 8. ve 13. derinlikte, sırayla iki yana
                    if depth == 3 || depth == 8 || depth == 13 {
                        let side = if depth == 8 { -1.0 } else { 1.0 };
                        let mut sp = id;
                        for k in 1..=4u32 {
                            let sid = v.len() as u16;
                            let last = k == 4;
                            let (stat, val, kind, name) = if last {
                                (d.notable.1, d.notable.2, 1u8, d.notable.0.to_string())
                            } else {
                                let s = d.small[(si + k as usize) % d.small.len()];
                                (s.0, s.1, 0u8, String::new())
                            };
                            let desc = stat_text(stat, val);
                            let name = if name.is_empty() { desc.clone() } else { name };
                            v.push(Node {
                                id: sid, branch: bi as u8,
                                x: dx * depth as f32 + px * side * k as f32 * 0.9 + dx * k as f32 * 0.35,
                                y: dy * depth as f32 + py * side * k as f32 * 0.9 + dy * k as f32 * 0.35,
                                stat, val, kind, name, desc, links: vec![],
                            });
                            link(&mut v, sp, sid);
                            sp = sid;
                        }
                    }
                }
            }
            v
        })
    }

    /// Toplanmış tüm bonuslar (karakter seviyesi + skill ağacı).
    #[derive(Clone, Debug, Default)]
    pub struct Bonus {
        pub melee_flat: f32,
        pub fist_pct: f32,
        pub dmg_pct: f32,
        pub crit: f32,
        pub stun: f32,
        pub lifesteal: f32,
        pub blade_pct: f32,
        pub reach: f32,
        pub atk_speed: f32,
        pub crit_dmg: f32,
        pub hp_flat: f32,
        /// V20: canın yüzde artışı (karakter kimliği ve seviyesi)
        pub hp_pct: f32,
        pub dmg_taken: f32,
        pub reflect: f32,
        pub blast_res: f32,
        pub regen: f32,
        pub last_breath: bool,
        pub dodge: f32,
        pub speed: f32,
        pub roll_cd: f32,
        pub stamina: f32,
        pub iframe: f32,
        pub kill_heal: f32,
        pub aura: bool,
    }


    pub fn bonus(p: &Progress) -> Bonus {
        let mut b = Bonus::default();
        // seçili karakterin seviye özellikleri (data::CHARACTERS[..].perks ile aynı sıra)
        let lv = p.char_level[p.character.min(3)];
        let at = |n: u32| lv >= n;
        // V20 karakter kimliği: temel profil + seviye başına can ve hasar (nadirlik büyüdükçe daha güçlü)
        {
            let c = &crate::data::CHAR_BASE[p.character.min(3)];
            let steps = lv.saturating_sub(1) as f32;
            b.hp_pct += c.hp + c.hp_lv * steps;
            b.dmg_pct += c.dmg + c.dmg_lv * steps;
            b.speed += c.speed;
            b.crit += c.crit;
            b.crit_dmg += c.crit_dmg;
            b.atk_speed += c.atk_speed;
            b.dmg_taken += c.armor;
            b.dodge += c.dodge;
            b.lifesteal += c.lifesteal;
            b.regen += c.regen;
        }
        match p.character {
            1 => {
                if at(2) { b.blade_pct += 0.10; }
                if at(3) { b.crit += 0.03; }
                if at(4) { b.speed += 0.08; }
                if at(5) { b.roll_cd += 0.20; }
                if at(6) { b.hp_flat += 40.0; }
                if at(7) { b.crit_dmg += 0.25; }
                if at(8) { b.atk_speed += 0.10; }
                if at(9) { b.dodge += 0.05; }
                if at(10) { b.crit_dmg += 0.50; }
            }
            2 => {
                if at(2) { b.hp_flat += 60.0; }
                if at(3) { b.dmg_taken += 0.05; }
                if at(4) { b.reflect += 0.05; }
                if at(5) { b.blast_res += 0.20; }
                if at(6) { b.hp_flat += 100.0; }
                if at(7) { b.regen += 1.0; }
                if at(8) { b.dmg_taken += 0.05; }
                if at(9) { b.stun += 0.10; }
                if at(10) { b.hp_flat += 250.0; }
            }
            3 => {
                if at(2) { b.blade_pct += 0.12; }
                if at(3) { b.lifesteal += 0.02; }
                if at(4) { b.atk_speed += 0.08; }
                if at(5) { b.crit += 0.04; }
                if at(6) { b.hp_flat += 50.0; }
                if at(7) { b.blade_pct += 0.15; }
                if at(8) { b.lifesteal += 0.03; }
                if at(9) { b.speed += 0.08; }
                if at(10) { b.crit_dmg += 0.40; b.lifesteal += 0.03; }
            }
            _ => {
                if at(2) { b.fist_pct += 0.10; }
                if at(3) { b.dodge += 0.05; }
                if at(4) { b.speed += 0.10; }
                if at(5) { b.iframe += 1.0; }
                if at(6) { b.hp_flat += 50.0; }
                if at(7) { b.fist_pct += 0.15; }
                if at(8) { b.roll_cd += 0.25; }
                if at(9) { b.kill_heal = 0.05; }
                b.aura = at(10);
            }
        }
        let t = tree();
        for &id in &p.tree {
            let Some(n) = t.get(id as usize) else { continue };
            let v = n.val;
            match n.stat {
                Stat::MeleeFlat => b.melee_flat += v,
                Stat::FistPct => b.fist_pct += v,
                Stat::DmgPct => b.dmg_pct += v,
                Stat::Crit => b.crit += v,
                Stat::Stun => b.stun += v,
                Stat::Lifesteal => b.lifesteal += v,
                Stat::BladePct => b.blade_pct += v,
                Stat::Reach => b.reach += v,
                Stat::AtkSpeed => b.atk_speed += v,
                Stat::CritDmg => b.crit_dmg += v,
                Stat::HpFlat => b.hp_flat += v,
                Stat::DmgTaken => b.dmg_taken += v,
                Stat::Reflect => b.reflect += v,
                Stat::BlastRes => b.blast_res += v,
                Stat::Regen => b.regen += v,
                Stat::LastBreath => b.last_breath = true,
                Stat::Dodge => b.dodge += v,
                Stat::Speed => b.speed += v,
                Stat::RollCd => b.roll_cd += v,
                Stat::Stamina => b.stamina += v,
                Stat::IFrame => b.iframe += v,
            }
        }
        // V8 ekipman: yüzük (hasar %, kritik), kolye (düz can, can yenilenmesi), titan kaskı (+can %),
        // ceket (hasar direnci), bot (hız)
        let eq = &p.eq;
        if let Some(d) = eq.def("ring") {
            b.dmg_pct += d.armor;
            b.crit += d.bonus;
        }
        if let Some(d) = eq.def("necklace") {
            b.hp_flat += d.armor;
            b.regen += d.bonus;
        }
        if let Some(d) = eq.def("helmet") {
            b.hp_flat += (100.0 + 5.0 * p.level.saturating_sub(1) as f32) * d.bonus;
        }
        if let Some(d) = eq.def("jacket") {
            b.dmg_taken += d.bonus;
        }
        if let Some(d) = eq.def("boots") {
            b.speed += d.bonus;
        }
        if let Some(d) = eq.def("pants") {
            b.speed += d.bonus;
        }
        b.dmg_taken = b.dmg_taken.min(0.6);
        b.dodge = b.dodge.min(0.5);
        b.roll_cd = b.roll_cd.min(0.6);
        b.blast_res = b.blast_res.min(0.8);
        b.crit_dmg = b.crit_dmg.min(1.5);
        b.reach = b.reach.min(0.6);
        b
    }

    impl Progress {
        /// Düğüm bedeli (elmas): türe göre taban (küçük 10, belirgin 25, anahtar 100), her açık düğümle %8 artar; 5'e yuvarlı.
        pub fn tree_cost(&self, id: u16) -> u32 {
            let base = match tree().get(id as usize).map(|n| n.kind).unwrap_or(0) { 0 => 10.0, 1 => 25.0, _ => 100.0 };
            let k = 1.0 + 0.08 * self.tree.len() as f32;
            (((base * k) / 5.0).round() as u32 * 5).max(5)
        }

        /// Anahtar düğümler seviye 10'dan önce açılmaz.
        pub fn tree_req_level(&self, id: u16) -> u32 {
            if tree().get(id as usize).map(|n| n.kind).unwrap_or(0) == 2 { 10 } else { 1 }
        }

        /// HUD rozeti: şu an parası yetip açılabilecek düğüm sayısı.
        pub fn tree_points(&self) -> u32 {
            tree().iter().filter(|n| self.tree_can(n.id).is_ok()).count() as u32
        }

        pub fn tree_can(&self, id: u16) -> Result<(), String> {
            let t = tree();
            let n = t.get(id as usize).ok_or("Geçersiz düğüm")?;
            if id == 0 {
                return Err("Merkez zaten açık".into());
            }
            if self.tree.contains(&id) {
                return Err("Zaten açık".into());
            }
            if !n.links.iter().any(|&l| l == 0 || self.tree.contains(&l)) {
                return Err("Önce bağlı bir düğümü aç".into());
            }
            let lv = self.tree_req_level(id);
            if self.level < lv {
                return Err(format!("Seviye {lv} gerekli"));
            }
            let c = self.tree_cost(id);
            if self.gems + self.tree_credit < c {
                return Err(format!("{c} elmas gerekli"));
            }
            Ok(())
        }

        pub fn tree_unlock(&mut self, id: u16) -> Result<String, String> {
            self.tree_can(id)?;
            let c = self.tree_cost(id);
            let from_credit = c.min(self.tree_credit);
            self.tree_credit -= from_credit;
            self.gems -= c - from_credit;
            self.tree_spent += c;
            self.tree.push(id);
            Ok(format!("{} açıldı (-{c} elmas)", tree()[id as usize].name))
        }

        pub fn tree_reset_cost(&self) -> u32 {
            100 * self.level
        }

        /// Sıfırlama: altın karşılığı; harcanan elmaslar ağaç kredisi olarak kalır.
        pub fn tree_reset(&mut self) -> Result<String, String> {
            let c = self.tree_reset_cost();
            if self.gold < c {
                return Err(format!("{c} altın gerekli"));
            }
            self.gold -= c;
            self.tree.clear();
            self.tree_credit += self.tree_spent;
            self.tree_spent = 0;
            Ok(format!("Skill ağacı sıfırlandı · {} elmas kredi olarak kaldı", self.tree_credit))
        }
    }

    // =========================================================================== köpek
    pub const DOG_PRICE: u32 = 500;
    pub const DOG_MAX: u8 = 10;
    pub const DOG_STATS: [&str; 3] = ["Hasar", "Can", "Can Yenilenmesi"];

    pub fn dog_damage(lv: u8) -> f32 {
        10.0 + 5.0 * lv as f32
    }
    pub fn dog_hp(lv: u8) -> f32 {
        90.0 + 35.0 * lv as f32
    }
    pub fn dog_regen(lv: u8) -> f32 {
        1.0 + 0.8 * lv as f32
    }
    /// Köpek geliştirme bedeli: yuvarlak tutarlar (250, 500, 1.000 …).
    pub fn dog_upgrade_cost(lv: u8) -> u32 {
        const COST: [u32; 10] = [250, 500, 1_000, 1_500, 2_500, 4_000, 6_000, 8_000, 12_000, 15_000];
        COST[(lv as usize).min(COST.len() - 1)]
    }

    #[cfg(test)]
    mod tests {
        #[allow(unused_imports)]
        use crate::Hyp;
        use super::*;

        #[test]
        fn tree_shape() {
            let t = tree();
            assert_eq!(t.len(), 1 + 4 * (15 + 12));
            // her düğüm merkeze bağlı (BFS)
            let mut seen = vec![false; t.len()];
            let mut q = vec![0u16];
            seen[0] = true;
            while let Some(i) = q.pop() {
                for &l in &t[i as usize].links {
                    if !seen[l as usize] {
                        seen[l as usize] = true;
                        q.push(l);
                    }
                }
            }
            assert!(seen.iter().all(|&s| s));
            assert_eq!(t.iter().filter(|n| n.kind == 2).count(), 12);
        }

        #[test]
        fn tree_unlock_rules() {
            let mut p = Progress { level: 3, gems: 25, ..Default::default() };
            assert_eq!(p.tree_cost(tree()[0].links[0]), 10);
            let first = tree()[0].links[0];
            assert!(p.tree_unlock(first).is_ok());
            // komşusu açık olmayan uzak düğüm alınamaz
            let far = tree().iter().find(|n| n.kind == 2).unwrap().id;
            assert!(p.tree_unlock(far).is_err());
            let next = tree()[first as usize].links.iter().copied().find(|&l| l != 0).unwrap();
            assert!(p.tree_unlock(next).is_ok());
            assert!(p.gems < 10);
            assert!(p.tree_unlock(tree()[0].links[1]).is_err());
            // sıfırlama: elmas geri gelmez, kredi olur
            p.gold = 1000;
            let spent = p.tree_spent;
            assert!(p.tree_reset().is_ok());
            assert_eq!(p.tree_credit, spent);
            assert!(p.tree_unlock(first).is_ok());
        }

        #[test]
        fn warrior_perks() {
            let mut p = Progress::default();
            let b1 = bonus(&p);
            assert_eq!(b1.fist_pct, 0.0);
            p.char_level[0] = 10;
            p.char_cards[0] = crate::data::CHAR_MAX_CARDS;
            let b = bonus(&p);
            assert!((b.fist_pct - 0.25).abs() < 1e-5);
            assert!(b.aura && b.kill_heal > 0.0 && b.hp_flat >= 50.0 && b.iframe >= 1.0);
        }
    }
}

pub(crate) mod training {
    //! V11 şehir öğreticisinin eğitim üssü (yalnız yerel; sunucuya gitmez).
    //! Komutan Diana görevi verince oyuncu Cephe Karargâhı'nın yanındaki eğitim üssüne ışınlanır; içerideki 6 zayıf asker
    //! indirilir, bayrak halkasında 10 sn durulunca üs alınır. Ardından hava saldırısı: bomba düşer, üs yerle bir olur,
    //! oyuncu şehirde uyanır ve görev tamamlanır.
    #[allow(unused_imports)]
    use crate::Hyp;
    use crate::bases::{base_defs, BASE_HALF, TRAIN_BASE};
    use crate::game::{Event, Game};
    use crate::world::{self, TILE};

    /// bomba düşüş süresi (sn; Kotlin düşen bombayı bu süre boyunca çizer) ve patlamadan sonra şehre dönüş
    pub const BOMB_FALL: f32 = 2.4;
    const WAKE_AFTER: f32 = 1.2;

    impl Game {
        pub fn train_on(&self) -> bool {
            self.train > 0
        }

        /// Eğitim üssüne gönder (Komutan görevi kabul edilince)
        pub fn start_training(&mut self) {
            let b = &base_defs()[TRAIN_BASE];
            let (x, y) = (b.tx * TILE, (b.ty + BASE_HALF + 3.0) * TILE);
            if let Some(st) = self.bases.get_mut(TRAIN_BASE) {
                *st = Default::default();
                st.left_at = -1.0;
            }
            self.soldiers.retain(|s| s.base as usize != TRAIN_BASE);
            self.train = 1;
            self.train_t = 0.0;
            let (ox, oy) = (self.player.x, self.player.y);
            self.events.push(Event::Teleport { x: ox, y: oy });
            let (x, y) = self.teleport(x, y);
            self.events.push(Event::Teleport { x, y });
            self.msg("Eğitim üssü: askerleri indir, sonra bayrak halkasında 10 sn dur.");
        }

        /// Eğitim üssü ele geçirildi: hava saldırısı başlar
        pub fn train_captured(&mut self) {
            let (bx, by) = base_defs()[TRAIN_BASE].pos();
            self.train = 2;
            self.train_t = 0.0;
            self.events.push(Event::Bomb { x: bx, y: by, dur: BOMB_FALL });
            self.msg("Üs senin! Dikkat… Hava saldırısı!");
        }

        fn end_training(&mut self) {
            self.train = 0;
            self.train_t = 0.0;
            self.soldiers.retain(|s| s.base as usize != TRAIN_BASE);
            if let Some(st) = self.bases.get_mut(TRAIN_BASE) {
                *st = Default::default();
                st.left_at = -1.0;
            }
        }

        pub fn update_training(&mut self, dt: f32) {
            if self.train == 0 {
                return;
            }
            self.train_t += dt;
            let (bx, by) = base_defs()[TRAIN_BASE].pos();
            if self.train == 1 {
                // öldü ya da üssten uzaklaştı: eğitim yarıda kalır (Komutan'dan yeniden alınır)
                let far = (self.player.x - bx).hyp(self.player.y - by) > (BASE_HALF + 30.0) * TILE;
                if self.player.dead || far {
                    self.end_training();
                    let s = &mut self.progress.story;
                    s.guide_on = false;
                    s.guide_n = 0;
                    self.msg("Eğitim yarıda kaldı. Komutan Diana'dan yeniden alabilirsin.");
                }
                return;
            }
            // hava saldırısı: bomba düşer, patlar, oyuncu bayılır ve şehirde uyanır
            if self.train == 2 && self.train_t >= BOMB_FALL {
                self.train = 3;
                self.events.push(Event::Explode { x: bx, y: by, r: 9.0 * TILE });
                self.player.hp = (self.player.hp * 0.25).max(1.0);
            }
            if self.train == 3 && self.train_t >= BOMB_FALL + WAKE_AFTER {
                self.end_training();
                let (cx, cy) = world::city_spawn();
                let (x, y) = self.teleport(cx, cy);
                self.events.push(Event::Teleport { x, y });
                self.player.hp = self.progress.max_hp();
                self.msg("Bomba üssü yerle bir etti. Şehirde uyandın; Komutan Diana'ya rapor ver.");
                self.story_event(crate::story::Ev::Train);
            }
        }
    }

    #[cfg(test)]
    mod tests {
        #[allow(unused_imports)]
        use crate::Hyp;
        use crate::bases::{base_defs, TRAIN_BASE};
        use crate::game::Game;
        use crate::story::{N_COMMANDER, GUIDE};
        use crate::world::{self, TILE};
        use crate::Progress;

        #[test]
        fn city_tutorial_training_base_flow() {
            let mut p = Progress::default();
            p.level = 10;
            p.story.guide_v = 3;
            p.story.guide = GUIDE.iter().position(|q| q.id == "g9").unwrap();
            let mut g = Game::new(7, p, 0);
            g.player.combat_t = 99.0;
            // komutanla konuş, görevi kabul et → eğitim üssüne ışınlanır
            let v = g.talk(N_COMMANDER, "");
            assert!(v["opts"].as_array().unwrap().iter().any(|o| o["id"] == "accept"), "{v}");
            g.talk(N_COMMANDER, "accept");
            assert_eq!(g.train, 1);
            let (bx, by) = base_defs()[TRAIN_BASE].pos();
            assert!((g.player.x - bx).hyp(g.player.y - by) < 20.0 * TILE);
            g.update_bases(0.016);
            let n = g.soldiers.iter().filter(|s| s.base as usize == TRAIN_BASE).count();
            assert_eq!(n, 6);
            // askerler düşer, oyuncu halkada durur
            for s in g.soldiers.iter_mut() {
                s.hp = 0.0;
                s.dead_t = 1.0;
            }
            g.player.x = bx;
            g.player.y = by;
            for _ in 0..(11.0 / 0.05) as usize {
                g.player.x = bx;
                g.player.y = by;
                g.update_bases(0.05);
            }
            assert_eq!(g.train, 2, "üs alınmadı");
            for _ in 0..80 {
                g.update_training(0.05);
            }
            assert_eq!(g.train, 0);
            let (cx, cy) = world::city_spawn();
            assert!((g.player.x - cx).hyp(g.player.y - cy) < 6.0 * TILE, "şehirde uyanmadı");
            let j = g.story_json();
            assert!(j.as_array().unwrap().iter().any(|q| q["id"] == "g9" && q["ready"] == true), "{j}");
            let v = g.talk(N_COMMANDER, "turnin");
            assert!(v["lines"].to_string().contains("Ödülün"), "{v}");
        }

        /// V10 → V11 → V16: eski kayıttaki rehber sırası aynı adıma gider
        #[test]
        fn old_guide_saves_shift_to_new_chain() {
            use crate::story::{migrate_guide_index as m1, migrate_guide_v2 as m2};
            let m = |old: usize| crate::story::remap_v2_guide(m2(m1(old)));
            assert_eq!(GUIDE[m(3)].id, "g4");
            assert_eq!(GUIDE[m(4)].id, "g5");
            assert_eq!(GUIDE[m(5)].id, "g6");
            assert_eq!(GUIDE[m(6)].id, "g7");
            assert_eq!(GUIDE[m(7)].id, "g8");
            // V11 kaydı: ağaç kesme (g4a) adımındaki oyuncu aynı adımda kalır; bitirmiş oyuncu bitmiş kalır
            let v1_chop = 5;
            assert_eq!(GUIDE[crate::story::remap_v2_guide(m2(v1_chop))].id, "g4a");
            assert_eq!(crate::story::remap_v2_guide(m2(12)), GUIDE.len());
        }

        /// V16 öğreticisi: balta üret → kuşan → ağaç kes → kazma üret → kaya kır → bıçak üret → kuşan
        #[test]
        fn tool_tutorial_steps_in_order() {
            use crate::story::Ev;
            let ids: Vec<&str> = GUIDE.iter().map(|q| q.id).collect();
            let at = |id: &str| ids.iter().position(|x| *x == id).unwrap();
            assert!(at("g4b") < at("g4c") && at("g4c") < at("g4a") && at("g4a") < at("g4d"));
            assert!(at("g4d") < at("g4e") && at("g4e") < at("g4f") && at("g4f") < at("g4g") && at("g4g") < at("g5"));
            let mut p = Progress::default();
            p.story.guide_v = 3;
            p.story.guide = at("g4c");
            let mut g = Game::new(5, p, 1);
            g.story_tick();
            assert!(g.progress.story.guide_on, "kuşan adımı başlamalı");
            // balta çantadayken tamamlanmaz; kuşanınca (canlı okunur) tamamlanır
            g.story_tick();
            assert_eq!(GUIDE[g.progress.story.guide].id, "g4c");
            g.progress.inv.add_id("t_axe_stone", 1);
            g.progress.eq.weapon = "t_axe_stone".to_string();
            g.story_tick();
            g.story_tick();
            assert_eq!(GUIDE[g.progress.story.guide].id, "g4a", "balta kuşanınca teslim edilmeli");
            // kaya kırma adımı kaya olayıyla ilerler
            g.progress.story.guide = at("g4e");
            g.progress.story.guide_on = false;
            g.story_tick();
            assert!(g.progress.story.guide_on);
            g.story_event(Ev::Mine);
            g.story_tick();
            assert_eq!(GUIDE[g.progress.story.guide].id, "g4f");
            // son adım: sopayı kuşan
            g.progress.story.guide = at("g4g");
            g.progress.story.guide_on = false;
            g.progress.eq.weapon = "w_bat".to_string();
            g.story_tick();
            g.story_tick();
            assert_eq!(GUIDE[g.progress.story.guide].id, "g4h");
        }

        /// Ana görev zinciri Sv 40'a kadar uzanır: seviyeler artar, her bölge bir karakol + bir av, sonda Titan
        #[test]
        fn main_chain_reaches_level_40_and_ends_with_titan() {
            use crate::story::{Goal, MAIN};
            let mut last = 0;
            for q in MAIN {
                assert!(q.min_level >= last, "{} sırası bozuk", q.id);
                last = q.min_level;
                assert!(!q.talk.is_empty() && !q.done.is_empty() && q.gold > 0, "{} eksik", q.id);
            }
            let q = MAIN.last().unwrap();
            assert_eq!(q.id, "q20");
            assert_eq!(q.min_level, 40);
            assert_eq!(q.goal, Goal::KillKind(crate::data::ZKind::Titan));
            // her bölge karakolu zincirde var
            for post in ["burnt_post", "desert_post", "bswamp_post", "front_hq", "harbor_post"] {
                assert!(MAIN.iter().any(|q| q.goal == Goal::Reach(post)), "{post} görevi yok");
            }
        }

        /// V18: her Ping hedefinin adı istemcinin gönderebildiği adlar arasında; sıra ve geçiş zinciri bütün
        #[test]
        fn ping_goals_are_reachable_and_chain_is_ordered() {
            use crate::story::{ping_name, Ev, Goal, MAIN};
            for q in GUIDE.iter().chain(MAIN.iter()) {
                if let Goal::Ping(n) = q.goal {
                    assert_eq!(ping_name(n), Some(n), "{} adı istemciden gönderilemiyor", q.id);
                }
            }
            assert_eq!(ping_name("yok"), None);
            let ids: Vec<&str> = GUIDE.iter().map(|q| q.id).collect();
            let at = |id: &str| ids.iter().position(|x| *x == id).unwrap();
            assert!(at("g4g") < at("g4h") && at("g4h") < at("g4i") && at("g4i") < at("g5") && at("g5") < at("g5b") && at("g5b") < at("g6"));
            assert!(at("g6") < at("g6s") && at("g6s") < at("g6b") && at("g6b") < at("g6c") && at("g6c") < at("g6d"));
            assert!(at("g6f") < at("g7") && at("g7") < at("g7b") && at("g7b") < at("g8"));
            // Ping adımı: olay gelince ilerler
            let mut p = Progress::default();
            p.story.guide_v = 3;
            p.story.guide = at("g6d");
            let mut g = Game::new(5, p, 1);
            g.story_tick();
            assert!(g.progress.story.guide_on);
            g.story_event(Ev::Ping("map"));
            g.story_tick();
            g.story_tick();
            assert_eq!(GUIDE[g.progress.story.guide].id, "g6e");
        }

        /// V19: zombi görevi en yakın zombiyi gösterir; "Cepten Kullan" adımında canı dolu oyuncu da bandajı kullanabilir
        #[test]
        fn quests_point_to_targets_and_tutorial_bandage_works_at_full_hp() {
            let at = |id: &str| GUIDE.iter().position(|q| q.id == id).unwrap();
            let mut p = Progress::default();
            p.story.guide_v = 3;
            p.story.guide = at("g1");
            let mut g = Game::new(5, p, 1);
            g.story_tick();
            g.zombies.clear();
            let (zx, zy) = (g.player.x + 600.0, g.player.y + 200.0);
            g.spawn_zombie_at(crate::data::ZKind::Walker, 1, zx, zy);
            let j = g.story_json();
            let q = j.as_array().unwrap().iter().find(|q| q["id"] == "g1").unwrap().clone();
            let (tx, ty) = (q["x"].as_f64().unwrap() as f32, q["y"].as_f64().unwrap() as f32);
            assert!((tx - g.zombies[0].x).abs() < 1.0 && (ty - g.zombies[0].y).abs() < 1.0, "{q}");
            // g5b: can dolu, bandaj cepte → kullanılır ve adım ilerler
            g.progress.story.guide = at("g5b");
            g.progress.story.guide_on = false;
            g.story_tick();
            assert!(g.progress.story.guide_on);
            g.player.hp = g.progress.max_hp();
            g.progress.inv.add_id("bandage", 1);
            let slot = g.progress.inv.slots.iter().position(|s| s.is_some_and(|s| crate::data::ITEMS[s.item as usize].id == "bandage")).unwrap();
            assert!(g.use_slot(slot).is_ok(), "öğretici bandajı canı dolu da olsa kullanılmalı");
            g.story_tick();
            g.story_tick();
            assert_ne!(GUIDE[g.progress.story.guide].id, "g5b");
        }

        /// Kaya kırınca günlük "12 kaya kır" ve rehber adımı ilerler
        #[test]
        fn mining_counts_for_daily_quest() {
            assert!(crate::data::DAILY_POOL.iter().any(|d| d.id == "d_mine" && d.kind == crate::data::QuestKind::Mine && d.goal == 12));
        }
    }
}
