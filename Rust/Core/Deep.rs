//! Derin Kök: Gizemli Ağacın altındaki sonsuz kök yolları. Her kat üç oda ve bir patrondur; odadan sonra üç armağandan biri
//! seçilir. Haftanın iki kuralı herkes için aynıdır. Bir kat 8-12 dakika sürer, güç satılmaz, ölünce yalnız o kat kaybedilir.

use crate::areas::{self, DEEP};
use crate::boss::BOSSES;
use crate::data::{self, ZKind};
use crate::game::*;
use crate::rpg::Bonus;
use crate::world::{ground, Kind, Shape, World, TILE};
use crate::{Hyp, Progress};
use serde::{Deserialize, Serialize};
use serde_json::{json, Value};

pub const LEVEL: u32 = 12;
const ROOMS: u8 = 3;
/// Odanın yarı eni ve boyu (karo)
const HALF: (f32, f32) = (11.5, 8.0);
/// Günün ilk katları tam kazanç verir, sonrakiler yarısını
const FULL_PAY: u32 = 5;
const WEEK: i64 = 604_800;

/// Dört mağara: yaratıklarının geldiği bölge, duvarını ören görseller, içindeki engeller
struct Cave {
    name: &'static str,
    area: &'static str,
    /// düz toprak ve üstüne serpilen desenli doku
    ground: (u8, u8),
    wall: [&'static str; 3],
    block: [&'static str; 3],
}

const CAVES: [Cave; 4] = [
    Cave {
        name: "Islak Damarlar",
        area: "bswamp",
        ground: (ground::MUD, ground::DARK_GRASS),
        wall: ["moss_tree", "dead0", "moss_tree"],
        block: ["d_bswamp_0", "moss_tree", "log"],
    },
    Cave {
        name: "Donmuş Kökler",
        area: "harbor",
        ground: (ground::GRAVEL, ground::SNOW_DOCK),
        wall: ["pine1_winter", "rock_snow0", "ice_boulder"],
        block: ["ice_boulder", "rock_snow0", "d_harbor_0"],
    },
    Cave {
        name: "Kor Boğazı",
        area: "burnt",
        ground: (ground::MUD, ground::ASH),
        wall: ["burnt_tree", "burnt_pine", "burnt_tree"],
        block: ["burnt_stump", "d_burnt_0", "burnt_tree"],
    },
    Cave {
        name: "Kemik Kuyusu",
        area: "desert",
        ground: (ground::DIRT, ground::BASE_DIRT),
        wall: ["rock_sand0", "dead1", "rock_sand1"],
        block: ["rock_sand0", "dead0", "rock_sand1"],
    },
];

/// On engel dizilişi (karo, odanın ortasına göre); dört mağarayla birlikte kırk ayrı oda eder
const LAYOUTS: [&[(f32, f32)]; 10] = [
    &[],
    &[(-4.0, 0.0), (4.0, 0.0)],
    &[(-4.5, -3.0), (4.5, -3.0), (-4.5, 3.0), (4.5, 3.0)],
    &[(0.0, -3.5), (0.0, 3.5), (-6.0, 0.0), (6.0, 0.0)],
    &[(-6.0, -2.0), (-3.0, -2.0), (3.0, 2.0), (6.0, 2.0)],
    &[
        (-2.0, -4.0),
        (2.0, -4.0),
        (-2.0, 4.0),
        (2.0, 4.0),
        (-7.0, 0.0),
        (7.0, 0.0),
    ],
    &[(-6.5, 2.5), (-3.0, -3.0), (3.5, -2.5), (6.0, 3.0)],
    &[(0.0, 0.0), (-5.5, -3.5), (5.5, 3.5)],
    &[
        (-7.0, -2.5),
        (-7.0, 2.5),
        (7.0, -2.5),
        (7.0, 2.5),
        (0.0, 4.5),
    ],
    &[(-3.0, 0.0), (0.0, -3.0), (3.0, 0.0), (0.0, 3.0)],
];

/// Haftanın kuralları
const RULES: [(&str, &str); 8] = [
    ("Kalabalık", "Ölüler %40 daha çok, ama daha güçsüz"),
    ("Öfkeli Sürü", "Ölüler daha hızlı koşar ve sert vurur"),
    (
        "Kabuklu Ölüler",
        "Her üç ölüden birinin ilk vuruşu kesen kabuğu var",
    ),
    ("Zehirli Miras", "Ölen her ölü yerde zehir bırakır"),
    ("Kıt Şifa", "Şifa eşyaları yarı etki eder"),
    ("Uyanık Patron", "Patronun canı %30 daha çok"),
    ("Ağır Ayaklar", "Takla daha uzun bekler"),
    ("İnce Deri", "Aldığın hasar %15 artar"),
];

/// Odadan sonra seçilen armağanlar; kat bitene kadar sürer, üst üste eklenir
const GIFTS: [(&str, &str); 13] = [
    ("Keskin Kök", "Hasar +%15"),
    ("Avcı Gözü", "Kritik şansı +%10"),
    ("Öz Emen", "Vuruşların %3'ü kadar can çalar"),
    ("Kabuk", "Alınan hasar −%8"),
    ("Derin Nefes", "Canının yarısı hemen dolar"),
    ("Rüzgâr Kökü", "Hareket hızı +%8"),
    ("Kıvrak Adım", "Takla %25 daha sık"),
    ("Ağır El", "Kritik hasarı +%40"),
    ("Çevik El", "Saldırı hızı +%12"),
    ("Diken", "Alınan hasarın %15'ini yansıtır"),
    ("Öz Su", "Saniyede 3 can yeniler"),
    ("Hasat", "Her ölü canının %2'sini geri verir"),
    ("Kök Kalbi", "Azami can +%15"),
];
/// Titan Baskını: süre sınırı ve kahramanların yardım aralığı (sn)
const RAID_TIME: f32 = 480.0;
const AID_EVERY: f32 = 13.0;
const BREATH: u8 = 4;
/// "Kıt Şifa" kuralı
pub(crate) const SCARCE: u8 = 4;

#[derive(Clone, Debug, Default, Serialize, Deserialize)]
#[serde(default)]
pub struct Deep {
    /// inilen en derin kat; haftanın en derini
    pub best: u32,
    pub week: i64,
    pub week_best: u32,
    pub day: u32,
    pub day_runs: u32,
    /// Titan Baskını'nın ödülünün alındığı son hafta ve toplam zafer
    pub raid_week: i64,
    pub raids: u32,
    /// süren inişin armağanları ve kuralları: yalnız çalışırken durur
    #[serde(skip)]
    pub gifts: Vec<u8>,
    #[serde(skip)]
    pub rules: Vec<u8>,
}

pub struct Run {
    floor: u32,
    /// 0-2 oda, 3 patron
    room: u8,
    cave: usize,
    layout: usize,
    wave: u32,
    wait: f32,
    offer: Vec<u8>,
    time: f32,
    /// Titan Baskını: tek arena; kamptaki öbür kahramanlar sırayla yardım eder
    raid: bool,
    aid: f32,
    helper: usize,
    /// Kael'in açtığı yara: bu süre boyunca Titan üçte bir fazla hasar alır
    weak: f32,
    back: (f32, f32),
    /// bitti: kazanıldı mı, kazanç satırları
    end: Option<(bool, Vec<String>)>,
}

impl Run {
    pub(crate) fn door(&self) -> (f32, f32) {
        self.back
    }
}

/// Mağaranın ortası (dünya pikseli)
pub(crate) fn centre(cave: usize) -> (f32, f32) {
    let (x0, y0, side) = areas::SQUARES[DEEP];
    let q = side / 4.0;
    (
        (x0 + q + (cave % 2) as f32 * 2.0 * q) * TILE,
        (y0 + q + (cave / 2) as f32 * 2.0 * q) * TILE,
    )
}

/// Karonun zemini: odanın içi mağaranın dokusu, dışı karanlık
pub(crate) fn ground_at(fx: f32, fy: f32) -> u8 {
    for (i, c) in CAVES.iter().enumerate() {
        let (x, y) = centre(i);
        let (dx, dy) = (
            (fx + 0.5 - x / TILE) / (HALF.0 + 1.0),
            (fy + 0.5 - y / TILE) / (HALF.1 + 1.0),
        );
        if dx * dx + dy * dy < 1.0 {
            // desenli doku öbek öbek serpilir: her yere döşenince tekrarı göze batıyordu
            let patch =
                (fx * 0.71).sin() + (fy * 0.93).cos() + ((fx + 1.7 * fy) * 0.37).sin() > 0.95;
            return if patch { c.ground.1 } else { c.ground.0 };
        }
    }
    ground::R_VOID
}

/// Mağara duvarları: iç içe geçen kökler ve kayalar
pub(crate) fn place(w: &mut World) {
    for (i, c) in CAVES.iter().enumerate() {
        let (x, y) = centre(i);
        for ring in 0..2 {
            let n = 44 + ring * 6;
            for k in 0..n {
                let a = (k as f32 + ring as f32 * 0.5) / n as f32 * std::f32::consts::TAU;
                let r = 1.06 + ring as f32 * 0.13;
                w.push(
                    c.wall[(k * 7 + ring) % 3],
                    Kind::Prop,
                    x + a.cos() * HALF.0 * r * TILE,
                    y + a.sin() * HALF.1 * r * TILE,
                    Shape::Circle(0.8 * TILE),
                    0.0,
                    k as f32,
                );
            }
        }
    }
}

pub(crate) fn week_of(utc: f64) -> i64 {
    // hafta pazartesi başlar (1 Ocak 1970 perşembeydi)
    (utc as i64 + 3 * 86_400).div_euclid(WEEK)
}

pub(crate) fn week_rules(week: i64) -> [u8; 2] {
    let n = RULES.len() as i64;
    let a = (week * 3).rem_euclid(n);
    [a as u8, ((a + 1 + (week * 5).rem_euclid(n - 1)) % n) as u8]
}

/// Süren inişin armağanları ve kuralları
pub(crate) fn deep_bonus(p: &Progress, b: &mut Bonus) {
    for &g in &p.deep.gifts {
        match g {
            0 => b.dmg_pct += 0.15,
            1 => b.crit += 0.10,
            2 => b.lifesteal += 0.03,
            3 => b.dmg_taken += 0.08,
            5 => b.speed += 0.08,
            6 => b.roll_cd += 0.25,
            7 => b.crit_dmg += 0.40,
            8 => b.atk_speed += 0.12,
            9 => b.reflect += 0.15,
            10 => b.regen += 3.0,
            11 => b.kill_heal += 0.02,
            12 => b.hp_pct += 0.15,
            _ => {}
        }
    }
    for &r in &p.deep.rules {
        match r {
            6 => b.roll_cd -= 0.4,
            7 => b.dmg_taken -= 0.15,
            _ => {}
        }
    }
}

impl Game {
    pub(crate) fn deep_on(&self) -> bool {
        self.deep.is_some()
    }

    pub(crate) fn deep_rule(&self, r: u8) -> bool {
        self.deep.is_some() && self.progress.deep.rules.contains(&r)
    }

    /// 0 yok, 0.5 kapının önünde, 1 savaş, 2 armağan seçimi, 3 bitti
    pub(crate) fn deep_state(&self) -> f32 {
        match &self.deep {
            None if self.progress.level >= LEVEL
                && !self.player.dead
                && self.player.vehicle.is_none()
                && self.at_landmark("tree") =>
            {
                0.5
            }
            None => 0.0,
            Some(r) if r.end.is_some() => 3.0,
            Some(r) if !r.offer.is_empty() => 2.0,
            _ => 1.0,
        }
    }

    pub(crate) fn deep_command(&mut self, act: &str, n: u32) -> Result<String, String> {
        match act {
            "enter" => self.deep_enter(n),
            "raid" => self.raid_enter(),
            "gift" => self.deep_gift(n as u8),
            "next" => {
                let floor = self
                    .deep
                    .as_ref()
                    .map_or(1, |r| r.floor + u32::from(matches!(r.end, Some((true, _)))));
                self.deep_leave();
                self.deep_enter(floor)
            }
            "leave" => {
                self.deep_leave();
                Ok("Ağacın dibine döndün".into())
            }
            _ => Err("Bilinmeyen komut".into()),
        }
    }

    fn deep_enter(&mut self, floor: u32) -> Result<String, String> {
        if self.deep.is_some() || self.player.dead {
            return Err("Şu an inilemez".into());
        }
        if self.progress.level < LEVEL {
            return Err(format!("Derin Kök {LEVEL}. seviyede açılır"));
        }
        let floor = floor.clamp(1, self.progress.deep.best + 1);
        let week = week_of(self.utc);
        let d = &mut self.progress.deep;
        if d.week != week {
            (d.week, d.week_best) = (week, 0);
        }
        d.gifts.clear();
        d.rules = week_rules(week).to_vec();
        let back = (self.player.x, self.player.y);
        self.deep = Some(Run {
            floor,
            room: 0,
            cave: 0,
            layout: 0,
            wave: 0,
            wait: 0.0,
            offer: Vec::new(),
            time: 0.0,
            raid: false,
            aid: 0.0,
            helper: 0,
            weak: 0.0,
            back,
            end: None,
        });
        self.player.hp = self.progress.max_hp();
        self.deep_room();
        Ok(format!("Derin Kök, {floor}. kat"))
    }

    /// Hikâye bitince açılır; her hafta ilk zafer ödül verir, sonrası yalnız deneme
    fn raid_open(&self) -> bool {
        self.progress.story.main >= crate::story::MAIN.len()
    }

    fn raid_enter(&mut self) -> Result<String, String> {
        if !self.raid_open() {
            return Err("Titan Baskını hikâye bitince açılır".into());
        }
        self.deep_enter(1)?;
        self.progress.deep.rules.clear();
        let me = self.progress.character.min(3);
        if let Some(run) = self.deep.as_mut() {
            (run.raid, run.room, run.layout, run.aid, run.helper) =
                (true, ROOMS - 1, 0, AID_EVERY, me);
        }
        self.zombies.clear();
        self.deep_offer();
        self.raise_camp();
        Ok("Titan Baskını".into())
    }

    /// Kamptaki kahramanlar (sen dışında) sırayla el uzatır; herkesin yardımı kendi huyudur
    fn raid_aid(&mut self, dt: f32) {
        let me = self.progress.character.min(3);
        let max_hp = self.progress.max_hp();
        let Some(run) = self.deep.as_mut().filter(|r| r.raid && r.room == ROOMS) else {
            return;
        };
        run.weak = (run.weak - dt).max(0.0);
        run.aid -= dt;
        if run.aid > 0.0 {
            return;
        }
        run.aid = AID_EVERY;
        let Some(i) = (1..4)
            .map(|k| (run.helper + k) % 4)
            .find(|&i| i != me && self.progress.unlocked[i])
        else {
            return;
        };
        run.helper = i;
        let Some(zi) = self
            .zombies
            .iter()
            .position(|z| z.lord > 0 && z.state != ZState::Dead && z.hidden <= 0.0)
        else {
            return;
        };
        let (zx, zy, full) = (
            self.zombies[zi].x,
            self.zombies[zi].y,
            self.zombies[zi].max_hp,
        );
        let (px, py) = (self.player.x, self.player.y);
        match i {
            0 => {
                run.weak = 6.0;
                self.events.push(Event::Slam {
                    x: zx,
                    y: zy,
                    r: m(2.6),
                });
                self.msg("Kael gölgeden vurdu: Titan'ın zırhı 6 saniye açık!");
            }
            1 => {
                self.events.push(Event::Slam {
                    x: zx,
                    y: zy,
                    r: m(3.4),
                });
                self.msg("Lyra ok yağdırdı!");
                self.hurt_zombie(zi, full * 0.025, true, 0.0, 0.0, false, false);
            }
            2 => {
                (self.player.shield, self.player.shield_t) = (max_hp * 0.35, 8.0);
                self.events.push(Event::Sound {
                    name: "shield",
                    volume: 0.9,
                    pitch: 1.0,
                });
                self.msg("Vex önüne geçti: 8 saniye kalkanın var.");
            }
            _ => {
                self.player.hp = (self.player.hp + max_hp * 0.25).min(max_hp);
                self.player.poison_t = 0.0;
                self.events.push(Event::Slip { x: px, y: py });
                self.msg("Morvath yaralarını kapattı.");
            }
        }
    }

    /// Titan'ın açık yarası: vuruşlar üçte bir artar
    pub(crate) fn raid_weak(&self) -> f32 {
        if self.deep.as_ref().is_some_and(|r| r.weak > 0.0) {
            1.35
        } else {
            1.0
        }
    }

    pub(crate) fn deep_leave(&mut self) {
        let Some(run) = self.deep.take() else { return };
        self.progress.deep.gifts.clear();
        self.progress.deep.rules.clear();
        self.marks.clear();
        self.areas.clear();
        self.zombies.clear();
        self.drops
            .retain(|d| areas::area_exact(d.x, d.y) != Some(DEEP));
        self.player.hp = self.player.hp.min(self.progress.max_hp());
        if !self.player.dead {
            self.teleport(run.back.0, run.back.1);
        }
        self.raise_camp();
    }

    /// Sıradaki odayı kurar ve oyuncuyu batı ucuna koyar
    fn deep_room(&mut self) {
        let old = self.deep.as_ref().map(|r| r.cave);
        let mut cave = self.rng.below(4) as usize;
        if self.deep.as_ref().is_some_and(|r| r.room > 0) && Some(cave) == old {
            cave = (cave + 1) % 4;
        }
        let Some(run) = self.deep.as_mut() else {
            return;
        };
        run.cave = cave;
        // patron odası açıktır
        run.layout = if run.room == ROOMS {
            0
        } else {
            1 + self.rng.below(LAYOUTS.len() as u32 - 1) as usize
        };
        run.wave = 0;
        run.wait = 1.6;
        self.zombies.clear();
        self.marks.clear();
        self.areas.clear();
        self.raise_camp();
        let (x, y) = centre(cave);
        self.teleport(x - (HALF.0 - 4.0) * TILE, y);
        self.player.dir = 2;
        self.events.push(Event::Sound {
            name: "teleport",
            volume: 0.8,
            pitch: 0.8,
        });
        let Some(run) = &self.deep else { return };
        let title = if run.raid {
            "Titan Baskını".to_string()
        } else if run.room == ROOMS {
            format!("{}. Kat · Patron", run.floor)
        } else {
            format!("{}. Kat · Oda {}/{ROOMS}", run.floor, run.room + 1)
        };
        self.events.push(Event::ZoneEnter {
            name: format!("{title} · {}", CAVES[cave].name),
            lo: self.deep_level(),
            hi: self.deep_level(),
            safe: false,
        });
    }

    /// Yerde kalan ganimeti çantaya toplar (sığmayan kökte kalır)
    fn deep_sweep(&mut self) {
        for d in std::mem::take(&mut self.drops) {
            if areas::area_exact(d.x, d.y) == Some(DEEP) {
                self.progress.inv.add(d.item as usize, d.count);
            } else {
                self.drops.push(d);
            }
        }
    }

    /// Odanın engelleri (kampın yapılarıyla aynı yoldan dünyaya girer)
    pub(crate) fn deep_blocks(&self) -> Vec<(&'static str, f32, f32, f32, f32)> {
        let Some(run) = &self.deep else {
            return Vec::new();
        };
        let (x, y) = centre(run.cave);
        LAYOUTS[run.layout]
            .iter()
            .enumerate()
            .map(|(i, &(ox, oy))| {
                (
                    CAVES[run.cave].block[(i + run.layout) % 3],
                    x + ox * TILE,
                    y + oy * TILE,
                    0.7,
                    0.45,
                )
            })
            .collect()
    }

    fn deep_level(&self) -> u32 {
        self.deep.as_ref().map_or(1, |r| {
            if r.raid {
                self.progress.level.clamp(46, 60)
            } else {
                11 + r.floor * 9 / 4
            }
        })
    }

    /// Derin Kök kapalı ve kalabalıktır: ilk katlarda darbeler hafif iner, ellinci kata dek dünyadaki ağırlığına çıkar
    pub(crate) fn deep_mercy(&self) -> f32 {
        self.deep.as_ref().map_or(1.0, |r| {
            if r.raid {
                1.0
            } else {
                (0.36 + r.floor as f32 * 0.012).min(1.0)
            }
        })
    }

    /// Duvarın dışına itilen (ya da itilmek üzere olan) içeride kalır
    fn deep_hold(cave: usize, x: &mut f32, y: &mut f32) {
        let (cx, cy) = centre(cave);
        let k = ((*x - cx) / (HALF.0 * TILE)).hyp((*y - cy) / (HALF.1 * TILE));
        if k > 0.97 {
            *x = cx + (*x - cx) * 0.97 / k;
            *y = cy + (*y - cy) * 0.97 / k;
        }
    }

    fn deep_wave(&mut self) {
        let level = self.deep_level();
        let Some(run) = &self.deep else { return };
        let (floor, room, cave) = (run.floor, run.room, run.cave);
        let (cx, cy) = centre(cave);
        let crowd = self.deep_rule(0);
        let n = ((4 + floor / 6).min(9) + room as u32) as f32 * if crowd { 1.4 } else { 1.0 };
        // 50. seviyeden sonra ölüler katla güçlenir
        let grow = 1.05f32.powi(floor.saturating_sub(20) as i32) * if crowd { 0.75 } else { 1.0 };
        let kin: Vec<(u8, bool)> = data::SPECIES
            .iter()
            .enumerate()
            .filter(|(_, s)| s.area == CAVES[cave].area)
            .map(|(i, s)| (i as u8 + 1, data::aid(s).is_some()))
            .collect();
        let fighters: Vec<u8> = kin.iter().filter(|k| !k.1).map(|k| k.0).collect();
        let helper = kin.iter().find(|k| k.1).map(|k| k.0);
        // iri olanlar katla çoğalır: ilk katlarda dalgada en çok bir tane
        let mut heavy = 1 + floor / 4;
        for i in 0..n as u32 {
            // oyuncunun karşısındaki yayda doğarlar
            let away = (cy - self.player.y).atan2(cx - self.player.x) + self.rng.range(-1.3, 1.3);
            let (mut x, mut y) = (
                cx + away.cos() * HALF.0 * 0.78 * TILE,
                cy + away.sin() * HALF.1 * 0.78 * TILE,
            );
            self.world
                .resolve(&mut x, &mut y, 18.0, true, &mut self.scratch);
            Self::deep_hold(cave, &mut x, &mut y);
            let species = match helper {
                Some(h) if i == 0 && floor >= 3 => h,
                _ if fighters.is_empty() => 0,
                _ => fighters[self.rng.below(fighters.len() as u32) as usize],
            };
            let big = species > 0 && data::species(species).is_some_and(|s| s.base == ZKind::Tank);
            let species = if big && heavy == 0 { 0 } else { species };
            heavy -= u32::from(big && heavy > 0);
            let mut z = if species > 0 && self.rng.chance(0.75) {
                self.make_species(species, level, x, y)
            } else {
                self.make_zombie(ZKind::Walker, level, x, y)
            };
            z.hp *= grow;
            z.max_hp = z.hp;
            (z.home_x, z.home_y) = (cx, cy);
            z.state = ZState::Chase;
            if self.deep_rule(1) {
                z.fury_t = 1e6;
            }
            if self.deep_rule(2) && i % 3 == 0 {
                z.guard_t = 1e6;
            }
            self.zombies.push(z);
        }
        self.events.push(Event::Sound {
            name: "groan0",
            volume: 0.8,
            pitch: 0.8,
        });
    }

    /// Ölen yaratığın ardından
    pub(crate) fn deep_kill(&mut self, x: f32, y: f32) {
        if self.deep_rule(3) {
            self.areas.push(Area {
                kind: AreaKind::ToxicPuddle,
                x,
                y,
                r: m(1.4),
                life: 5.0,
                max_life: 5.0,
                dps: 6.0 + self.deep_level() as f32 * 0.6,
                hit_done: false,
            });
        }
    }

    pub(crate) fn update_deep(&mut self, dt: f32) {
        let Some(run) = self.deep.as_mut() else {
            return;
        };
        if run.end.is_some() {
            return;
        }
        // başka yere ışınlandı: iniş biter
        if areas::area_exact(self.player.x, self.player.y) != Some(DEEP) {
            run.back = (self.player.x, self.player.y);
            self.deep_leave();
            return;
        }
        if self.player.dead {
            self.deep_finish(false);
            return;
        }
        run.time += dt;
        let (cave, late) = (run.cave, run.raid && run.time > RAID_TIME);
        if late {
            self.warn("Kökler kapanıyor, Titan yeniden uykuya daldı.");
            self.deep_finish(false);
            return;
        }
        self.raid_aid(dt);
        Self::deep_hold(cave, &mut self.player.x, &mut self.player.y);
        for z in &mut self.zombies {
            Self::deep_hold(cave, &mut z.x, &mut z.y);
        }
        let Some(run) = self.deep.as_mut() else {
            return;
        };
        if !run.offer.is_empty() || self.zombies.iter().any(|z| z.state != ZState::Dead) {
            return;
        }
        run.wait -= dt;
        if run.wait > 0.0 {
            return;
        }
        run.wait = 1.2;
        let (room, wave, floor, raid) = (run.room, run.wave, run.floor, run.raid);
        run.wave += 1;
        if room == ROOMS {
            if wave > 0 {
                self.deep_finish(true);
                return;
            }
            let (x, y) = centre(cave);
            let level = self.deep_level();
            if raid {
                self.spawn_boss_at(crate::boss::LORDS, x + 4.0 * TILE, y, level);
                return;
            }
            let hard = 1.05f32.powi(floor.saturating_sub(20) as i32)
                * if self.deep_rule(5) { 1.3 } else { 1.0 };
            self.spawn_boss_at(
                (week_of(self.utc) + floor as i64).rem_euclid(crate::boss::LORDS as i64) as usize,
                x + 4.0 * TILE,
                y,
                level,
            );
            if let Some(z) = self.zombies.last_mut() {
                // iniş kısa olsun diye patronun canı dünyadakinin yarısıdır
                z.hp *= 0.5 * hard;
                z.max_hp = z.hp;
            }
        } else if wave < if floor >= 10 { 3 } else { 2 } {
            self.deep_wave();
        } else {
            // oda arasında soluklanır: canın üçte biri geri gelir
            let full = self.progress.max_hp();
            self.player.hp = (self.player.hp + full * 0.35).min(full);
            self.deep_sweep();
            self.deep_offer();
        }
    }

    fn deep_offer(&mut self) {
        let mut offer = Vec::new();
        while offer.len() < 3 {
            let g = self.rng.below(GIFTS.len() as u32) as u8;
            if !offer.contains(&g) {
                offer.push(g);
            }
        }
        if let Some(run) = self.deep.as_mut() {
            run.offer = offer;
        }
        self.events.push(Event::Sound {
            name: "spirit",
            volume: 0.7,
            pitch: 1.0,
        });
    }

    /// Haftanın ilk zaferi kampı doyurur; sonrakiler yalnız altın verir
    fn raid_finish(&mut self, won: bool) {
        let mut lines = Vec::new();
        if won {
            let week = week_of(self.utc);
            let first = self.progress.deep.raid_week != week;
            self.progress.deep.raid_week = week;
            self.progress.deep.raids += 1;
            let gold = if first { 1500 } else { 300 };
            self.earn_gold(gold);
            lines.push(format!("+{gold} altın"));
            if first {
                let (x, y) = (self.player.x, self.player.y);
                let xp = (15 + self.progress.level * 3) * 40;
                self.give_xp(x, y, xp);
                self.progress.gems += 40;
                self.progress.inv.add_id("titan_shard", 6);
                self.progress.pass.xp += 800;
                lines.extend([
                    format!("+{xp} XP"),
                    "+40 elmas".into(),
                    "+6 Titan Parçası".into(),
                ]);
                for i in (0..4)
                    .filter(|&i| self.progress.unlocked[i])
                    .collect::<Vec<_>>()
                {
                    self.hero_gain(i, 2);
                }
                lines.push("Bütün kahramanlar +2 gelişim".into());
            }
            if !self.progress.cosmetics.iter().any(|c| c == "tag_raid") {
                self.progress.cosmetics.push("tag_raid".into());
                lines.push(format!(
                    "Unvan: {}",
                    data::COSMETICS
                        .iter()
                        .find(|c| c.id == "tag_raid")
                        .map_or("", |c| c.name)
                ));
            }
        }
        if let Some(run) = self.deep.as_mut() {
            run.end = Some((won, lines));
        }
    }

    fn deep_gift(&mut self, k: u8) -> Result<String, String> {
        let Some(run) = self.deep.as_mut() else {
            return Err("Derin Kök'te değilsin".into());
        };
        let Some(&g) = run.offer.get(k as usize) else {
            return Err("Seçim yok".into());
        };
        run.offer.clear();
        run.room += 1;
        self.progress.deep.gifts.push(g);
        if g == BREATH {
            let full = self.progress.max_hp();
            self.player.hp = (self.player.hp + full * 0.5).min(full);
        }
        self.deep_room();
        Ok(GIFTS[g as usize].0.into())
    }

    fn deep_finish(&mut self, won: bool) {
        if won {
            self.deep_sweep();
        }
        if self.deep.as_ref().is_some_and(|r| r.raid) {
            self.raid_finish(won);
            return;
        }
        let level = self.deep_level();
        let day = self.day_index;
        let Some(run) = &self.deep else { return };
        let (floor, rooms) = (run.floor, run.room as u32);
        let d = &mut self.progress.deep;
        if d.day != day {
            (d.day, d.day_runs) = (day, 0);
        }
        d.day_runs += 1;
        let pay = if d.day_runs > FULL_PAY { 0.5 } else { 1.0 };
        let first = won && floor > d.best;
        if won {
            d.best = d.best.max(floor);
            d.week_best = d.week_best.max(floor);
        }
        // yarıda kalan iniş, geçilen odalar kadar kazandırır
        let part = if won { 1.0 } else { rooms as f32 * 0.15 };
        let gold = ((120 + 24 * floor) as f32 * pay * part) as u32;
        let xp = ((15 + level * 3) as f32 * 12.0 * pay * part) as u32;
        let mut lines = Vec::new();
        if gold > 0 {
            self.earn_gold(gold);
            lines.push(format!("+{gold} altın"));
        }
        if xp > 0 {
            let (x, y) = (self.player.x, self.player.y);
            self.give_xp(x, y, xp);
            lines.push(format!("+{xp} XP"));
        }
        if won {
            self.progress.pass.xp += 150;
        }
        if first {
            let hero = self.progress.character.min(3);
            self.hero_gain(hero, 2);
            lines.push(format!("{} +2 gelişim", data::CHARACTERS[hero].name));
            if floor.is_multiple_of(5) {
                self.progress.gems += 30;
                lines.push("+30 elmas".into());
                self.progress.inv.add_id("titan_shard", 1);
                lines.push("+1 Titan Parçası".into());
            }
            for (at, tag) in [(10, "tag_root"), (25, "tag_deep")] {
                if floor == at {
                    self.progress.cosmetics.push(tag.into());
                    lines.push(format!(
                        "Unvan: {}",
                        data::COSMETICS
                            .iter()
                            .find(|c| c.id == tag)
                            .map_or("", |c| c.name)
                    ));
                }
            }
        }
        if let Some(run) = self.deep.as_mut() {
            run.end = Some((won, lines));
        }
    }

    pub fn deep_json(&self) -> Value {
        let week = week_of(self.utc);
        let d = &self.progress.deep;
        let name =
            |g: u8| json!({ "name": GIFTS[g as usize].0, "text": GIFTS[g as usize].1, "i": g });
        let mut v = json!({
            "level": LEVEL, "me": self.progress.level, "best": d.best, "week_best": if d.week == week { d.week_best } else { 0 },
            "rules": week_rules(week).iter().map(|&r| json!({ "name": RULES[r as usize].0, "text": RULES[r as usize].1 })).collect::<Vec<_>>(),
            "days": (WEEK - (self.utc as i64 + 3 * 86_400).rem_euclid(WEEK)) / 86_400 + 1,
            "full": FULL_PAY, "runs": if d.day == self.day_index { d.day_runs } else { 0 },
            "boss": (1..=d.best + 1).map(|f| BOSSES[(week + f as i64).rem_euclid(crate::boss::LORDS as i64) as usize].name).collect::<Vec<_>>(),
        });
        v["raid"] =
            json!({ "open": self.raid_open(), "done": d.raid_week == week, "wins": d.raids });
        if let Some(r) = &self.deep {
            v["run"] = json!({ "raid": r.raid, "dead": self.player.dead, "floor": r.floor, "room": r.room, "time": r.time as u32,
                "offer": r.offer.iter().map(|&g| name(g)).collect::<Vec<_>>(), "gifts": d.gifts.iter().map(|&g| name(g)).collect::<Vec<_>>(),
                "won": matches!(r.end, Some((true, _))), "gain": r.end.as_ref().map(|e| e.1.clone()).unwrap_or_default() });
        }
        v
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    /// Mağaranın içinde yalnız o inişin engelleri durur; dışarıdan ağaç, çalı ya da kaya karışmaz
    #[test]
    fn caves_hold_only_their_own_pieces() {
        let w = World::generate(20_261_017);
        for i in 0..CAVES.len() {
            let (x, y) = centre(i);
            let stray: Vec<_> = w
                .statics
                .iter()
                .filter(|s| ((s.x - x) / (HALF.0 * TILE)).hyp((s.y - y) / (HALF.1 * TILE)) < 1.0)
                .map(|s| {
                    (
                        s.sprite,
                        ((s.x - x) / TILE) as i32,
                        ((s.y - y) / TILE) as i32,
                    )
                })
                .collect();
            assert!(
                stray.is_empty(),
                "{}: {} {:?}",
                CAVES[i].name,
                stray.len(),
                &stray[..stray.len().min(30)]
            );
        }
    }

    #[test]
    fn a_floor_runs_from_door_to_boss_and_pays() {
        let mut p = Progress::default();
        p.level = 40;
        p.scenes.push("titan".into());
        let mut g = Game::new(9, p, 1);
        g.utc = 1_800_000_000.0;
        let start = (g.player.x, g.player.y);
        for floor in 1..=5 {
            g.deep_command("enter", floor).unwrap();
            let mut rooms = 0;
            for _ in 0..60 * 400 {
                g.step(1.0 / 30.0, Input::default());
                g.player.hp = g.progress.max_hp();
                assert_eq!(areas::area_exact(g.player.x, g.player.y), Some(DEEP));
                // ölüler sırayla düşer
                if let Some(i) = g.zombies.iter().position(|z| z.state != ZState::Dead) {
                    g.zombies[i].hidden = 0.0;
                    g.zombies[i].guard_t = 0.0;
                    g.hurt_zombie(i, 5000.0, false, 0.0, 0.0, false, true);
                }
                if g.deep_state() == 2.0 {
                    rooms += 1;
                    g.deep_command("gift", rooms % 3).unwrap();
                }
                if g.deep_state() == 3.0 {
                    break;
                }
            }
            assert_eq!((rooms, g.deep_state()), (3, 3.0), "kat {floor}");
            assert_eq!(g.progress.deep.best, floor);
            g.deep_command("leave", 0).unwrap();
            assert!((g.player.x - start.0).hyp(g.player.y - start.1) < 200.0);
        }
        assert!(g.progress.deep.gifts.is_empty());
        // ölünce iniş biter, kat açılmaz
        g.deep_command("enter", 6).unwrap();
        g.player.dead = true;
        g.step(1.0 / 30.0, Input::default());
        assert_eq!((g.deep_state(), g.progress.deep.best), (3.0, 5));
        g.respawn(false);
        assert!(g.deep.is_none());
        assert_ne!(areas::area_exact(g.player.x, g.player.y), Some(DEEP));
    }

    #[test]
    fn the_raid_opens_after_the_story_and_pays_once_a_week() {
        let mut p = Progress::default();
        p.level = 50;
        p.unlocked = [true; 4];
        p.scenes.push("titan".into());
        let mut g = Game::new(9, p, 1);
        g.utc = 1_800_000_000.0;
        assert!(g.deep_command("raid", 0).is_err());
        g.progress.story.main = crate::story::MAIN.len();
        for (round, shards) in [(1, 6), (2, 6)] {
            g.deep_command("raid", 0).unwrap();
            assert_eq!(g.deep_state(), 2.0);
            g.deep_command("gift", 0).unwrap();
            let (mut aided, mut seen) = (false, false);
            for _ in 0..30 * 200 {
                g.step(1.0 / 30.0, Input::default());
                g.player.hp = g.progress.max_hp();
                aided |= g.raid_weak() > 1.0 || g.player.shield > 0.0;
                if let Some(i) = g
                    .zombies
                    .iter()
                    .position(|z| z.lord > 0 && z.state != ZState::Dead)
                {
                    seen = true;
                    if aided {
                        g.zombies[i].hidden = 0.0;
                        g.hurt_zombie(i, 1e6, false, 0.0, 0.0, true, true);
                    }
                }
                if g.deep_state() == 3.0 {
                    break;
                }
            }
            assert!(aided && seen, "{aided} {seen}");
            assert_eq!((g.deep_state(), g.progress.deep.raids), (3.0, round));
            assert_eq!(g.progress.inv.count_id("titan_shard"), shards);
            g.deep_command("leave", 0).unwrap();
        }
    }

    /// En yakına vuran oyuncu; [`moves`] ise vururken geri çekilip çember çizer. Takla, yetenek, ilaç yok: (geçtiği oda, saniye, kalan can)
    fn brawl(
        moves: bool,
        seed: u64,
        week: f64,
        level: u32,
        floor: u32,
        gear: [&str; 5],
        tree: Vec<u16>,
    ) -> (usize, f32, f32) {
        let mut p = Progress {
            level,
            tree,
            ..Default::default()
        };
        p.scenes.push("titan".into());
        [
            p.eq.weapon,
            p.eq.helmet,
            p.eq.jacket,
            p.eq.pants,
            p.eq.boots,
        ] = gear.map(String::from);
        p.deep.best = floor - 1;
        let mut g = Game::new(seed, p, 1);
        g.utc = 1_800_000_000.0 + week * 604_800.0;
        g.player.hp = g.progress.max_hp();
        g.deep_command("enter", floor).unwrap();
        let (mut rooms, mut t) = (0, 0.0);
        while t < 420.0 && g.deep_state() < 3.0 {
            if g.deep_state() == 2.0 {
                rooms += 1;
                g.deep_command("gift", 0).unwrap();
            }
            let (px, py) = (g.player.x, g.player.y);
            let near = g
                .zombies
                .iter()
                .filter(|z| z.state != ZState::Dead && z.hidden <= 0.0)
                .map(|z| (z.x - px, z.y - py))
                .min_by(|a, b| a.0.hyp(a.1).total_cmp(&b.0.hyp(b.1)));
            let i = near.map_or(Input::default(), |(x, y)| {
                let d = x.hyp(y).max(1.0);
                let (cx, cy) = centre(g.deep.as_ref().map_or(0, |r| r.cave));
                let (hx, hy) = ((cx - px) / 400.0, (cy - py) / 400.0);
                let (mx, my) = if d > 120.0 {
                    (x / d, y / d)
                } else if moves {
                    (
                        -x / d * 0.7 - y / d * 0.7 + hx,
                        -y / d * 0.7 + x / d * 0.7 + hy,
                    )
                } else {
                    (0.0, 0.0)
                };
                let l = mx.hyp(my).max(1.0);
                Input {
                    move_x: mx / l,
                    move_y: my / l,
                    atk_x: x / d,
                    atk_y: y / d,
                    attacking: d < 150.0,
                    ..Default::default()
                }
            });
            g.step(1.0 / 30.0, i);
            t += 1.0 / 30.0;
        }
        (rooms, t, g.player.hp / g.progress.max_hp())
    }

    #[test]
    fn the_first_floors_forgive_and_deeper_ones_ask_for_skill() {
        let police = [
            "w_handaxe",
            "helm_police",
            "jacket_police",
            "pants_police",
            "boots_police",
        ];
        let titan = [
            "w_katana",
            "helm_titan",
            "jacket_titan",
            "pants_titan",
            "boots_titan",
        ];
        let tree: Vec<u16> = (28..43).chain(55..70).collect();
        // takla, yetenek ve ilaç kullanmayan oyuncunun sekiz inişte geçtiği oda sayısı ve ayakta kaldığı süre
        let sum = |level: u32, floor: u32, gear: [&str; 5], tree: &[u16]| {
            (0..8)
                .map(|k| brawl(true, k, k as f64, level, floor, gear, tree.to_vec()))
                .fold((0, 0.0), |a, r| (a.0 + r.0, a.1 + r.1))
        };
        let (young, first, tenth) = (
            sum(20, 1, police, &[]),
            sum(40, 1, titan, &tree),
            sum(40, 10, titan, &tree),
        );
        assert!(
            young.1 > 8.0 * 18.0,
            "yeni gelen çok çabuk düşüyor: {young:?}"
        );
        assert!(first.0 >= 16, "ilk kat çok sert: {first:?}");
        assert!(
            tenth.0 < 12 && tenth.1 > 8.0 * 18.0,
            "onuncu kat: {tenth:?}"
        );
    }

    /// Kapıda bekleyen oyuncuya bütün yaratıklar ulaşır: engelin arkasında takılan biri odayı kilitlerdi
    #[test]
    fn every_creature_finds_its_way_to_the_player() {
        let mut stuck = Vec::new();
        for seed in 0..48u64 {
            let mut p = Progress {
                level: 40,
                ..Default::default()
            };
            p.scenes.push("titan".into());
            p.deep.best = 8;
            let mut g = Game::new(seed, p, 1);
            g.utc = 1_800_000_000.0 + seed as f64 * 604_800.0;
            g.deep_command("enter", 1 + seed as u32 % 9).unwrap();
            let mut alone = 0.0;
            for _ in 0..30 * 150 {
                g.step(1.0 / 30.0, Input::default());
                g.player.hp = g.progress.max_hp();
                if g.deep_state() == 2.0 {
                    break;
                }
                let (px, py) = (g.player.x, g.player.y);
                let mut near = false;
                for i in (0..g.zombies.len()).rev() {
                    let z = &g.zombies[i];
                    if z.state != ZState::Dead && (z.x - px).hyp(z.y - py) < 170.0 {
                        near = true;
                        g.zombies[i].guard_t = 0.0;
                        g.hurt_zombie(i, 5000.0, false, 0.0, 0.0, false, true);
                    }
                }
                let alive = g.zombies.iter().any(|z| z.state != ZState::Dead);
                alone = if near || !alive {
                    0.0
                } else {
                    alone + 1.0 / 30.0
                };
                if alone > 30.0 {
                    let run = g.deep.as_ref().unwrap();
                    let (cx, cy) = centre(run.cave);
                    let who: Vec<String> = g
                        .zombies
                        .iter()
                        .filter(|z| z.state != ZState::Dead)
                        .map(|z| {
                            format!(
                                "tür {} {:?} ({:.2}, {:.2})",
                                z.species,
                                z.state,
                                (z.x - cx) / TILE,
                                (z.y - cy) / TILE
                            )
                        })
                        .collect();
                    stuck.push(format!(
                        "tohum {seed} mağara {} düzen {} oyuncu ({:.2}, {:.2}): {who:?}",
                        run.cave,
                        run.layout,
                        (px - cx) / TILE,
                        (py - cy) / TILE
                    ));
                    break;
                }
            }
        }
        assert!(stuck.is_empty(), "{stuck:#?}");
    }

    #[test]
    fn every_week_has_two_rules_and_rooms_are_walkable() {
        for w in 0..200 {
            let [a, b] = week_rules(w);
            assert!(a != b && (a as usize) < RULES.len() && (b as usize) < RULES.len());
        }
        let g = Game::new(3, Progress::default(), 1);
        for c in 0..4 {
            let (x, y) = centre(c);
            assert_eq!(g.world.zone(x, y), crate::world::Zone::Deep);
            for k in 0..64 {
                let a = k as f32 / 64.0 * std::f32::consts::TAU;
                let (mut px, mut py) = (
                    x + a.cos() * HALF.0 * 0.8 * TILE,
                    y + a.sin() * HALF.1 * 0.8 * TILE,
                );
                let (ox, oy) = (px, py);
                g.world
                    .resolve(&mut px, &mut py, 14.0, true, &mut Vec::new());
                assert!((px - ox).hyp(py - oy) < 1.0, "mağara {c} açı {k}");
            }
        }
    }
}
