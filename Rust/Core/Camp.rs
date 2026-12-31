//! Kampın büyümesi: on yapı, her biri üç aşamada görünerek kurulur ve kalıcı bir kolaylık verir.
//! Yapılar lobide de görünür, çünkü lobi kampın kendisidir.

use crate::data;
use crate::game::*;
use crate::world::{Kind, Shape, CAMP, TILE};
use crate::Progress;
use serde::{Deserialize, Serialize};
use serde_json::{json, Value};

pub const STAGES: u8 = 3;

pub struct Build {
    pub name: &'static str,
    /// bitince ne kazandırır
    pub gain: &'static str,
    pub level: u32,
    /// bir aşamanın bedeli
    pub gold: u32,
    pub cost: &'static [(&'static str, u32)],
    /// kampın ateşine göre yeri (karo); rıhtım balıkçı kampına göredir
    at: (f32, f32),
    /// aşama aşama çizilen yapı: üç çizimi, yarı en ve boyu (karo)
    look: Option<([&'static str; 3], f32, f32)>,
    /// parçalardan kurulan yapının bitmiş hâli: çizim, kayma, yarı en ve boy (karo; 0 ise içinden geçilir)
    parts: &'static [(&'static str, f32, f32, f32, f32)],
}

/// Rıhtımın sırası: yeri göl kıyısıdır
const DOCK: usize = 3;

pub const BUILDS: [Build; 10] = [
    Build {
        name: "Büyük Ateş",
        gain: "Yemeklerin gücü 15 yerine 20 dakika sürer",
        level: 2,
        gold: 60,
        cost: &[("wood", 10), ("stone", 6)],
        at: (0.0, 0.0),
        look: None,
        parts: &[
            ("d_home_3", -2.6, 3.9, 0.6, 0.2),
            ("d_home_3", 2.6, 3.9, 0.6, 0.2),
            ("d_home_6", -3.9, 1.2, 0.15, 0.15),
            ("d_home_6", 3.9, 1.2, 0.15, 0.15),
        ],
    },
    Build {
        name: "Çadırlar",
        gain: "Azami canın %5 artar",
        level: 5,
        gold: 150,
        cost: &[("cloth", 12), ("wood", 10), ("rope", 3)],
        at: (-3.0, 6.6),
        look: None,
        parts: &[
            ("tent_patched", 0.0, 0.0, 1.0, 0.8),
            ("tent_olive", 3.0, 0.0, 1.0, 0.8),
        ],
    },
    Build {
        name: "Mutfak",
        gain: "Yemeklerin gücü dörtte bir artar",
        level: 8,
        gold: 300,
        cost: &[("stone", 14), ("scrap", 10), ("wood", 12)],
        at: (3.6, -6.8),
        parts: &[],
        look: Some((
            ["camp_kitchen_1", "camp_kitchen_2", "camp_kitchen_3"],
            1.6,
            0.9,
        )),
    },
    Build {
        name: "Rıhtım",
        gain: "Balıkta şansın artar",
        level: 12,
        gold: 500,
        cost: &[("wood", 24), ("rope", 6), ("resin", 6)],
        at: (3.2, 5.6),
        parts: &[],
        look: Some((["camp_dock_1", "camp_dock_2", "camp_dock_3"], 1.5, 0.8)),
    },
    Build {
        name: "Atölye",
        gain: "Onarım dörtte bir ucuzlar",
        level: 16,
        gold: 900,
        cost: &[("scrap", 24), ("gear", 4), ("stone", 16)],
        at: (8.6, -5.6),
        parts: &[],
        look: Some((
            ["camp_workshop_1", "camp_workshop_2", "camp_workshop_3"],
            1.6,
            0.9,
        )),
    },
    Build {
        name: "Klinik",
        gain: "Doktor ücretsiz tedavi eder",
        level: 20,
        gold: 1400,
        cost: &[("cloth", 24), ("bandage", 8), ("electronics", 3)],
        at: (-8.2, -6.4),
        parts: &[],
        look: Some((
            ["camp_clinic_1", "camp_clinic_2", "camp_clinic_3"],
            1.7,
            0.9,
        )),
    },
    Build {
        name: "Köpek Evi",
        gain: "Köpeğin beşte bir güçlü vurur ve dayanır",
        level: 24,
        gold: 2000,
        cost: &[("wood", 30), ("leather", 12), ("bone", 12)],
        at: (9.6, 7.6),
        parts: &[],
        look: Some((
            ["camp_kennel_1", "camp_kennel_2", "camp_kennel_3"],
            0.9,
            0.55,
        )),
    },
    Build {
        name: "Telsiz Kulesi",
        gain: "Işınlanma yarı fiyatına",
        level: 30,
        gold: 3000,
        cost: &[("scrap", 40), ("electronics", 10), ("battery", 6)],
        at: (3.7, -11.6),
        parts: &[],
        look: Some((["camp_radio_1", "camp_radio_2", "camp_radio_3"], 1.3, 0.7)),
    },
    Build {
        name: "Sera",
        gain: "Her gün 4 bataklık yosunu, 3 reçine ve 2 panzehir verir",
        level: 36,
        gold: 4500,
        cost: &[("resin", 20), ("swamp_moss", 12), ("scrap", 30)],
        at: (12.2, 2.0),
        parts: &[],
        look: Some((
            [
                "camp_greenhouse_1",
                "camp_greenhouse_2",
                "camp_greenhouse_3",
            ],
            1.5,
            0.9,
        )),
    },
    Build {
        name: "Ağaç Ev",
        gain: "Tecrübe %5 artar",
        level: 42,
        gold: 8000,
        cost: &[("wood", 60), ("dark_crystal", 6), ("titan_shard", 2)],
        at: (6.3, 12.8),
        parts: &[],
        look: Some((
            [
                "camp_tree_house_1",
                "camp_tree_house_2",
                "camp_tree_house_3",
            ],
            0.7,
            0.5,
        )),
    },
];

/// Seranın günlük verdiği
const HARVEST: [(&str, u32); 3] = [("swamp_moss", 4), ("resin", 3), ("antidote", 2)];

#[derive(Clone, Debug, Default, Serialize, Deserialize)]
#[serde(default)]
pub struct Camp {
    /// biten aşama sayısı (10 yapı × 3 aşama)
    pub steps: u8,
    /// seranın son toplandığı gün
    pub harvest: u32,
}

impl Camp {
    pub fn has(&self, build: usize) -> bool {
        self.steps as usize >= (build + 1) * STAGES as usize
    }
    pub fn meal_time(&self) -> f32 {
        if self.has(0) {
            1200.0
        } else {
            crate::fishing::MEAL
        }
    }
    pub fn meal_power(&self) -> f32 {
        if self.has(2) {
            1.25
        } else {
            1.0
        }
    }
    pub fn fish_luck(&self) -> f32 {
        if self.has(DOCK) {
            0.15
        } else {
            0.0
        }
    }
    pub fn repair(&self) -> f32 {
        if self.has(4) {
            0.75
        } else {
            1.0
        }
    }
    pub fn doctor_free(&self) -> bool {
        self.has(5)
    }
    pub fn dog(&self) -> f32 {
        if self.has(6) {
            1.2
        } else {
            1.0
        }
    }
    pub fn travel(&self, gold: u32) -> u32 {
        if self.has(7) {
            gold / 2
        } else {
            gold
        }
    }
    pub fn xp(&self) -> f32 {
        if self.has(9) {
            0.05
        } else {
            0.0
        }
    }
}

pub(crate) fn camp_bonus(p: &Progress, b: &mut crate::rpg::Bonus) {
    if p.camp.has(1) {
        b.hp_pct += 0.05;
    }
}

impl Game {
    /// Yapıları dünyaya koyar: aşama değişince yeniden çağrılır
    pub(crate) fn raise_camp(&mut self) {
        let lake = self.world.angler_camp();
        let steps = self.progress.camp.steps as usize;
        let mut list: Vec<(&'static str, f32, f32, f32, f32)> = Vec::new();
        for (i, b) in BUILDS.iter().enumerate() {
            let done = steps
                .saturating_sub(i * STAGES as usize)
                .min(STAGES as usize);
            let (x, y) = if i == DOCK {
                (lake.0 + b.at.0 * TILE, lake.1 + b.at.1 * TILE)
            } else {
                (CAMP.0 + b.at.0 * TILE, CAMP.1 + b.at.1 * TILE)
            };
            match done {
                0 => {}
                k if b.look.is_some() => {
                    list.extend(b.look.iter().map(|l| (l.0[k - 1], x, y, l.1, l.2)))
                }
                // malzeme yığını, sonra iskele
                1 => list.push(("log", x, y, 0.5, 0.2)),
                2 => {
                    list.push(("fence_wood", x, y, 0.7, 0.2));
                    list.push(("barrel", x + 0.9 * TILE, y + 0.4 * TILE, 0.3, 0.3));
                }
                _ => list.extend(
                    b.parts
                        .iter()
                        .map(|p| (p.0, x + p.1 * TILE, y + p.2 * TILE, p.3, p.4)),
                ),
            }
        }
        list.extend(self.deep_blocks());
        list.extend(self.opening_blocks());
        self.world.set_camp(&list);
        // oyuncu yeni yapının içinde kalmasın
        let (mut x, mut y) = (self.player.x, self.player.y);
        self.world.resolve(
            &mut x,
            &mut y,
            14.0,
            self.progress.level >= crate::progress::CITY_LEVEL,
            &mut self.scratch,
        );
        (self.player.x, self.player.y) = (x, y);
    }

    pub fn camp_json(&self) -> Value {
        let c = &self.progress.camp;
        let next = c.steps as usize / STAGES as usize;
        json!({
            "gold": self.progress.gold,
            "level": self.progress.level,
            "harvest": c.has(8) && c.harvest != self.day_index,
            "near": self.world.zone(self.player.x, self.player.y) == crate::world::Zone::Camp,
            "list": BUILDS.iter().enumerate().map(|(i, b)| json!({
                "name": b.name, "gain": b.gain, "level": b.level, "gold": b.gold,
                "stage": (c.steps as usize).saturating_sub(i * STAGES as usize).min(STAGES as usize),
                "next": i == next,
                "look": b.look.map(|l| l.0),
                "cost": b.cost.iter().map(|&(id, n)| json!({ "id": id, "name": data::item_index(id).map_or("", |k| data::ITEMS[k].name), "i": data::item_index(id), "n": n, "have": self.progress.inv.count_id(id) })).collect::<Vec<_>>(),
            })).collect::<Vec<_>>(),
        })
    }

    pub(crate) fn camp_command(&mut self, what: &str) -> Result<String, String> {
        match what {
            "build" => {
                let steps = self.progress.camp.steps as usize;
                let Some(b) = BUILDS.get(steps / STAGES as usize) else {
                    return Err("Kamp tamamlandı".into());
                };
                if self.progress.level < b.level {
                    return Err(format!("Seviye {} gerekli", b.level));
                }
                if self.progress.gold < b.gold {
                    return Err(format!("{} altın gerekli", b.gold));
                }
                if b.cost
                    .iter()
                    .any(|&(id, n)| self.progress.inv.count_id(id) < n)
                {
                    return Err("Malzemen eksik".into());
                }
                for &(id, n) in b.cost {
                    self.progress.inv.remove_id(id, n);
                }
                self.progress.gold -= b.gold;
                self.progress.camp.steps += 1;
                self.raise_camp();
                self.events.push(Event::Sound {
                    name: "craft",
                    volume: 1.0,
                    pitch: 0.9,
                });
                let stage = (steps % STAGES as usize) as u8 + 1;
                Ok(if stage == STAGES {
                    format!("{} bitti! {}", b.name, b.gain)
                } else {
                    format!("{}: {stage} / {STAGES} aşama", b.name)
                })
            }
            "harvest" => {
                if !self.progress.camp.has(8) || self.progress.camp.harvest == self.day_index {
                    return Err("Sera yarın yine verir".into());
                }
                self.progress.camp.harvest = self.day_index;
                for (id, n) in HARVEST {
                    let left = self.progress.inv.add_id(id, n);
                    if left > 0 {
                        let (x, y) = (self.player.x, self.player.y);
                        self.spawn_drop_id(id, left, x, y + 30.0);
                    }
                }
                Ok("Sera toplandı".into())
            }
            _ => Err("Bilinmeyen işlem".into()),
        }
    }
}

/// Yapı parçasının dünyadaki türü ve engeli
pub(crate) fn part(w: f32, h: f32) -> (Kind, Shape) {
    if w <= 0.0 {
        (Kind::Deco, Shape::None)
    } else {
        (Kind::Prop, Shape::Rect(w * TILE, h * TILE))
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn the_whole_camp_can_be_built() {
        let mut g = Game::new(7, Progress::default(), 5);
        let before = g.world.statics.len();
        g.progress.level = 50;
        for step in 0..30 {
            assert_eq!(g.progress.camp.steps, step);
            g.progress.gold = 1_000_000;
            for p in BUILDS[step as usize / 3].parts {
                assert!(
                    crate::world::STATIC_NAMES.contains(&p.0),
                    "{} çizimi yok",
                    p.0
                );
            }
            g.progress.inv = Progress::default().inv;
            for &(id, n) in BUILDS[step as usize / 3].cost {
                assert!(data::item_index(id).is_some(), "{id} yok");
                assert_eq!(g.progress.inv.add_id(id, n), 0);
            }
            g.camp_command("build").unwrap();
        }
        assert!(g.camp_command("build").is_err());
        assert!(g.world.statics.len() > before);
        assert!(g.camp_command("harvest").is_ok());
        assert!(g.camp_command("harvest").is_err());
        // kampın doğuş yerinden hâlâ çıkılabiliyor ve herkes yerinde duruyor
        let (x, y) = crate::world::camp_spawn();
        assert!(!g.world.blocked(x, y, 14.0, &mut Vec::new()));
        assert!(g.has_way_out(x, y));
        for n in g
            .npcs
            .iter()
            .filter(|n| n.x > 0.0 && (n.x - CAMP.0).hypot(n.y - CAMP.1) < 11.0 * TILE)
        {
            assert!(
                !g.world.blocked(n.x, n.y, 10.0, &mut Vec::new()),
                "{} yapının içinde kaldı",
                n.kind
            );
        }
    }
}
