//! Açılış: otuz yıl önceki yangın gecesi. Oyuncu yürümeyi, vurmayı, yuvarlanmayı ve ağır vuruşu bir çocuğun peşinden giderken öğrenir,
//! sonra Kök'ün içinden geçip adını söyler ve bugüne uyanır. Kendi küçük alanında geçer; eski kayıtlar bu geceyi görmez.

use crate::areas::{self, PAST};
use crate::data::ZKind;
use crate::game::*;
use crate::world::{ground, Kind, Shape, World, TILE};
use crate::{Hyp, Progress};

/// Yolun ortası (karo, alanın köşesine göre) ve oyuncunun yürüyebildiği şerit (sol, üst, alt): yol kıyısındaki evin ve çadırın ardına girilmez
const PATH: f32 = 18.0;
const LANE: (f32, f32, f32) = (5.0, 15.2, 21.4);
const START: (f32, f32) = (7.0, 18.0);
/// Yolu kesen alevli ağaç: yalnız yuvarlanarak geçilir
const FIRE: f32 = 31.0;
const DOOR: (f32, f32) = (50.6, 17.2);
/// Kapıyı kıran ağır vuruş sayısı
const BLOWS: u8 = 3;
/// Kök yolu: Derin Kök'ün ilk mağarası (karo, ortasına göre)
const ROOT_FROM: f32 = -8.0;
const ROOT_GATE: f32 = 8.4;

pub struct Opening {
    /// 0 sahne, 1 peşinden yürü, 2 ilk dövüş, 3 alevin içinden yuvarlan, 4 ikinci dövüş, 5 kapıyı kır, 6 sahne, 7 kök yolu, 8 ad
    act: u8,
    t: f32,
    n: u8,
    said: u8,
    child: Child,
    /// gece bitince geri konacak tertemiz ilerleme
    base: Box<Progress>,
}

#[derive(Default)]
struct Child {
    x: f32,
    y: f32,
    to: (f32, f32),
    dir: u8,
    anim_t: f32,
    walking: bool,
    shown: bool,
}

/// Alanın karosu → dünya pikseli
pub(crate) fn at(tx: f32, ty: f32) -> (f32, f32) {
    let (x, y, _) = areas::SQUARES[PAST];
    ((x + tx) * TILE, (y + ty) * TILE)
}
/// Sahnelerin çıpaları
pub(crate) fn door() -> (f32, f32) {
    at(DOOR.0, DOOR.1 + 1.0)
}
pub(crate) fn start() -> (f32, f32) {
    at(START.0, START.1)
}
pub(crate) fn root(tx: f32) -> (f32, f32) {
    let (x, y) = crate::deep::centre(0);
    (x + tx * TILE, y)
}

/// Zemin: külün ortasından geçen toprak yol
pub(crate) fn ground_at(fx: f32, fy: f32) -> u8 {
    let (x0, y0, _) = areas::SQUARES[PAST];
    let (tx, ty) = (fx - x0, fy - y0);
    let bend = (tx * 0.31).sin() * 0.7 + (tx * 0.13).cos() * 0.6;
    if ty > 40.0 {
        ground::R_VOID
    } else if (ty - PATH - bend).abs() < 1.5 && tx < 53.0 {
        ground::R_PATH
    } else if (tx * 0.43).sin() + (ty * 0.61).cos() > 0.9 {
        ground::R_ALT
    } else {
        ground::R_MAIN
    }
}

/// Yanan kamp: üst sırada çadırlar ve evler, altta orman; "blaze" alevdir (phase = eni, piksel)
pub(crate) fn place(w: &mut World) {
    let mut put = |name: &'static str, tx: f32, ty: f32, r: f32| {
        let (x, y) = at(tx, ty);
        let s = if r > 0.0 {
            Shape::Circle(r * TILE)
        } else {
            Shape::None
        };
        w.push(name, Kind::Prop, x, y, s, 0.0, tx);
    };
    for (n, x, y, r) in [
        ("tent_patched", 5.6, 14.4, 0.9),
        ("tent_olive", 11.6, 13.2, 1.0),
        ("barrel", 14.4, 14.4, 0.3),
        ("wreck0", 19.6, 13.0, 1.4),
        ("tent_tarp", 25.4, 13.4, 1.0),
        ("log", 28.6, 14.4, 0.5),
        ("med_tent", 36.4, 13.0, 1.1),
        ("watchtower", 41.6, 13.0, 0.8),
        ("quest_board", 16.4, 14.6, 0.3),
        ("tent_patched", 9.0, 23.8, 0.9),
        ("log", 13.0, 22.8, 0.5),
        ("wreck1", 23.4, 24.0, 1.3),
        ("barrel", 27.4, 23.2, 0.3),
        ("barrel", 28.1, 23.7, 0.3),
        ("tent_olive", 35.6, 24.4, 1.0),
        ("stall", 44.4, 24.2, 0.9),
        ("chest_wood", 38.8, 23.0, 0.3),
        ("tower", 57.4, 14.6, 0.8),
        ("log", 47.0, 23.4, 0.5),
        ("fence", 54.6, 15.2, 0.4),
        ("fence", 56.4, 23.4, 0.4),
    ] {
        put(n, x, y, r);
    }
    // ormanın yanan kenarı
    for k in 0..46 {
        let f = k as f32;
        let j = (f * 2.399).sin();
        put(
            ["burnt_pine", "burnt_tree", "burnt_pine", "dead0"][k % 4],
            1.6 + f * 1.36,
            9.9 + j * 1.3,
            0.35,
        );
        put(
            ["burnt_tree", "burnt_pine", "dead1", "burnt_pine"][k % 4],
            0.9 + f * 1.38,
            27.6 + j * 1.5,
            0.35,
        );
        if k % 3 == 0 {
            put("burnt_stump", 3.0 + f * 1.3, 12.0 + j * 0.8, 0.25);
            put(
                ["d_burnt_0", "d_burnt_1", "burnt_stump"][k / 3 % 3],
                2.0 + f * 1.34,
                25.2 + j * 0.9,
                0.25,
            );
        }
    }
    let (x, y) = at(28.4, 12.6);
    w.push(
        "house1",
        Kind::Building,
        x,
        y,
        Shape::Rect(2.2 * TILE, 1.4 * TILE),
        0.0,
        0.0,
    );
    let (x, y) = at(DOOR.0 - 0.6, 14.9);
    w.push(
        "house2",
        Kind::Building,
        x,
        y,
        Shape::Rect(2.7 * TILE, 1.7 * TILE),
        0.0,
        0.0,
    );
    // alevler: (karo x, taban y, en px, yükseklik px: çizimin yerden kalkışı)
    let mut burn = |tx: f32, ty: f32, wide: f32, lift: f32| {
        let (x, y) = at(tx, ty);
        w.push("blaze", Kind::Fire, x, y - lift, Shape::None, 0.0, wide);
        if let Some(s) = w.statics.last_mut() {
            s.sort_off = lift + 6.0;
        }
    };
    for (x, y, wide, lift) in [
        (5.2, 14.6, 120.0, 10.0),
        (19.2, 13.2, 130.0, 40.0),
        (20.6, 13.3, 80.0, 30.0),
        (25.6, 13.6, 110.0, 16.0),
        (27.6, 14.1, 150.0, 170.0),
        (29.4, 14.1, 110.0, 120.0),
        (28.4, 14.4, 60.0, 30.0),
        (41.6, 13.3, 90.0, 190.0),
        (36.0, 13.3, 100.0, 40.0),
        (9.2, 24.1, 130.0, 14.0),
        (23.0, 24.2, 90.0, 36.0),
        (44.0, 24.4, 120.0, 40.0),
        (27.7, 23.9, 60.0, 40.0),
        (48.8, 16.7, 170.0, 200.0),
        (51.4, 16.7, 130.0, 170.0),
        (49.8, 16.8, 80.0, 60.0),
        (53.0, 16.6, 90.0, 120.0),
        (57.4, 14.9, 80.0, 150.0),
    ] {
        burn(x, y, wide, lift);
    }
    for k in 0..15 {
        let f = k as f32;
        burn(
            2.8 + f * 4.3,
            if k % 2 == 0 { 10.4 } else { 28.0 },
            70.0 + (k * 37 % 50) as f32,
            20.0 + (k * 53 % 60) as f32,
        );
    }
    // yolun ortasındaki alevli ağaç
    for k in 0..9 {
        let f = k as f32;
        burn(
            FIRE + (f * 1.9).sin() * 0.16,
            13.6 + f * 1.12,
            92.0 + (k * 31 % 30) as f32,
            2.0,
        );
    }
    for (x, y) in [(FIRE - 0.1, 15.2), (FIRE + 0.1, 18.4), (FIRE, 21.4)] {
        let (x, y) = at(x, y);
        w.push("log", Kind::Prop, x, y, Shape::None, 0.0, 0.0);
    }
}

impl Game {
    /// Yepyeni bir oyuncu mu: hikâye başlamamış ve uyanış görülmemiş
    pub fn opening_due(&self) -> bool {
        let p = &self.progress;
        self.net == 0
            && self.opening.is_none()
            && !p.opened
            && p.level == 1
            && p.story.main == 0
            && p.story.guide == 0
            && !p.scenes.iter().any(|s| s == "uyanış")
    }

    pub(crate) fn opening_on(&self) -> bool {
        self.opening.is_some()
    }

    /// Kayda giden ilerleme: gece yarıda kalırsa hiç başlamamış sayılır
    pub fn saved(&self) -> &Progress {
        self.opening.as_ref().map_or(&self.progress, |o| &o.base)
    }

    /// -1 bekliyor; 0 yok; 1-9 perde + (0-0.9) o perdedeki ilerleme
    pub(crate) fn opening_state(&self) -> f32 {
        if self.opening_due() {
            return -1.0;
        }
        self.opening
            .as_ref()
            .map_or(0.0, |o| 1.0 + o.act as f32 + (o.n as f32 * 0.1).min(0.9))
    }

    /// Oyuncunun gideceği yer (yerdeki oklar orayı gösterir); yoksa sıfır
    pub(crate) fn opening_goal(&self) -> (f32, f32) {
        let Some(o) = self.opening.as_ref().filter(|_| self.scene.is_none()) else {
            return (0.0, 0.0);
        };
        match o.act {
            1 => o.child.to,
            2 | 4 => {
                let far = |z: &Zombie| (z.x - self.player.x).hyp(z.y - self.player.y);
                self.zombies
                    .iter()
                    .filter(|z| z.state != ZState::Dead)
                    .min_by(|a, b| far(a).total_cmp(&far(b)))
                    .map_or((0.0, 0.0), |z| (z.x, z.y))
            }
            3 => at(FIRE, PATH),
            5 => at(DOOR.0, DOOR.1 + 1.0),
            7 => root(ROOT_GATE),
            _ => (0.0, 0.0),
        }
    }

    pub(crate) fn opening_command(&mut self, act: &str) -> Result<String, String> {
        match act {
            "start" if self.opening_due() => self.opening_start(),
            // geceyi geç: yalnız ad sorulur
            "skip" if self.opening.as_ref().is_some_and(|o| o.act < 8) => {
                self.skip_scene();
                self.opening_root(ROOT_GATE - 1.6);
                self.opening_act(8);
            }
            "name" if self.opening.as_ref().is_some_and(|o| o.act == 8) => self.opening_end(),
            _ => {}
        }
        Ok(String::new())
    }

    fn opening_start(&mut self) {
        let base = Box::new(self.progress.clone());
        self.progress.eq.weapon = "w_handaxe".into();
        self.zombies.clear();
        self.drops.clear();
        let (x, y) = start();
        self.teleport(x, y);
        self.player.dir = 2;
        self.player.hp = self.progress.max_hp();
        self.opening = Some(Opening {
            act: 0,
            t: 0.0,
            n: 0,
            said: 0,
            child: Child::default(),
            base,
        });
        self.raise_camp();
        self.play_scene("o_gece", true);
    }

    fn opening_act(&mut self, act: u8) {
        if let Some(o) = self.opening.as_mut() {
            (o.act, o.t, o.n, o.said) = (act, 0.0, 0, 0);
        }
        if act >= 7 {
            // yolun sonundaki kapı ışığı artık yerindedir
            self.raise_camp();
        }
        if act == 8 {
            self.events.push(Event::Name);
        }
    }

    fn opening_say(&mut self, who: &'static str, text: &'static str, time: f32) {
        let time = time.max(self.voice_time(text) + 0.25);
        self.events.push(Event::Say { who, text, time });
    }

    fn opening_send(&mut self, tx: f32, ty: f32) {
        if let Some(o) = self.opening.as_mut() {
            o.child.to = at(tx, ty);
        }
    }

    /// Kök yoluna geçiş: elindeki balta orada kalmaz
    fn opening_root(&mut self, tx: f32) {
        self.zombies.clear();
        self.drops.clear();
        self.areas.clear();
        self.progress.eq.weapon.clear();
        if let Some(o) = self.opening.as_mut() {
            o.child.shown = false;
        }
        let (x, y) = root(tx);
        self.teleport(x, y);
        self.player.dir = 2;
        self.player.hp = self.progress.max_hp();
        self.raise_camp();
    }

    fn opening_end(&mut self) {
        let Some(o) = self.opening.take() else { return };
        self.progress = *o.base;
        self.progress.morning = self.utc;
        self.progress.opened = true;
        // yürümeyi, vurmayı ve yuvarlanmayı gecede öğrendi: öğretici ganimetten sürer
        self.progress.story.guide = crate::story::GUIDE
            .iter()
            .position(|q| q.id == "g3")
            .unwrap_or(0);
        self.zombies.clear();
        self.drops.clear();
        self.areas.clear();
        let (x, y) = crate::world::camp_spawn();
        self.teleport(x, y);
        self.player.hp = self.progress.max_hp();
        self.player.heavy_cd = 0.0;
        self.raise_camp();
        self.play_scene("uyanış", true);
    }

    /// Gecenin değişken parçaları: kırılana dek kapı, kök yolunda da kapının kendisi
    pub(crate) fn opening_blocks(&self) -> Vec<(&'static str, f32, f32, f32, f32)> {
        let Some(o) = &self.opening else {
            return Vec::new();
        };
        let (x, y) = at(DOOR.0, DOOR.1);
        match o.act {
            // kapı her ağır vuruşta biraz daha dağılır
            0..=4 => vec![("night_door_shut", x, y, 1.4, 0.35)],
            5 => vec![(
                if o.n == 0 {
                    "night_door_shut"
                } else {
                    "night_door_cracked"
                },
                x,
                y,
                1.4,
                0.35,
            )],
            6 => vec![("night_door_open", x, y, 0.0, 0.0)],
            _ => {
                let (x, y) = root(ROOT_GATE + 1.0);
                vec![("root_gate", x, y - 0.4 * TILE, 0.0, 0.0)]
            }
        }
    }

    /// Ağır vuruş kapıya değdi mi
    pub(crate) fn opening_heavy(&mut self) {
        let (px, py) = (self.player.x, self.player.y);
        let (dx, dy) = at(DOOR.0, DOOR.1);
        let near = (px - dx).hyp(py - dy) < 3.6 * TILE;
        let Some(o) = self.opening.as_mut().filter(|o| o.act == 5 && near) else {
            return;
        };
        o.n += 1;
        let n = o.n;
        self.events.push(Event::Sound {
            name: "crate",
            volume: 1.0,
            pitch: 0.7 + 0.1 * n as f32,
        });
        self.events.push(Event::Effect {
            name: "shockwave",
            x: dx,
            y: dy,
            size: 300.0,
        });
        self.events.push(Event::Quake { v: 7.0 });
        if n < BLOWS {
            self.raise_camp();
            self.opening_say(
                "Küçük Kız",
                if n == 1 {
                    "Çatladı! Bir daha!"
                } else {
                    "Açılıyor! Son bir kez!"
                },
                2.0,
            );
            return;
        }
        self.opening_act(6);
        self.raise_camp();
        self.play_scene("kapı", true);
    }

    /// Alevin önünde yuvarlanan, yüzü nereye dönük olursa olsun alevin öbür yanına geçer
    pub(crate) fn opening_leap(&self) -> Option<(f32, f32)> {
        let gap = at(FIRE, 0.0).0 - self.player.x;
        (self.opening.as_ref()?.act == 3 && (0.0..3.2 * TILE).contains(&gap)).then_some((1.0, 0.0))
    }

    /// Yürünebilen şerit ve alevli ağaç
    fn opening_hold(&mut self, was: f32) {
        let Some(o) = &self.opening else { return };
        if o.act >= 7 {
            // kök yolu portala doğru daralır: nereden yürürse yürüsün kapının önüne varır
            let (gate, y) = root(ROOT_GATE);
            let left = ((gate - self.player.x) / (gate - root(ROOT_FROM).0)).clamp(0.0, 1.0);
            let half = TILE * (0.3 + 5.0 * left);
            self.player.y = self.player.y.clamp(y - half, y + half);
            return;
        }
        let (x0, y0) = at(LANE.0, LANE.1);
        let (_, y1) = at(0.0, LANE.2);
        let x1 = at(DOOR.0 + 0.8, 0.0).0;
        self.player.x = self.player.x.clamp(x0, x1);
        self.player.y = self.player.y.clamp(y0, y1);
        let line = at(FIRE, 0.0).0;
        let act = o.act;
        if act <= 3 && was < line && self.player.x > line - 0.75 * TILE {
            if act == 3 && self.player.roll_t > 0.0 {
                // takla alevin içinde bitmesin
                if self.player.roll_t < 0.06 && self.player.x < line + 0.8 * TILE {
                    self.player.x = line + 0.8 * TILE;
                }
            } else {
                self.player.x = line - 0.75 * TILE;
                if let Some(o) = self.opening.as_mut() {
                    if act == 3 && o.said < 2 && o.t > 5.0 {
                        o.said = 2;
                        self.opening_say("Küçük Kız", "Alevin içinden yuvarlan! Yakmaz, söz!", 3.0);
                    }
                }
            }
        }
    }

    pub(crate) fn update_opening(&mut self, dt: f32, was: f32) {
        if self.opening.is_none() {
            return;
        }
        self.opening_hold(was);
        // bu gece ölünmez: can dibe vurunca toparlanır
        let max = self.progress.max_hp();
        if self.player.hp < max * 0.25 {
            self.player.hp = max * 0.25;
        }
        let (px, py) = (self.player.x, self.player.y);
        let alive = self
            .zombies
            .iter()
            .filter(|z| z.state != ZState::Dead)
            .count();
        let Some(o) = self.opening.as_mut() else {
            return;
        };
        o.t += dt;
        // çocuk hedefine koşar
        let c = &mut o.child;
        let (dx, dy) = (c.to.0 - c.x, c.to.1 - c.y);
        let d = dx.hyp(dy);
        c.walking = c.shown && d > 6.0;
        c.anim_t += dt;
        if c.walking {
            let step = (RUN_SPEED * 1.12 * dt).min(d);
            c.x += dx / d * step;
            c.y += dy / d * step;
            c.dir = dir_from_vec(dx, dy);
        } else {
            c.dir = dir_from_vec(px - c.x, py - c.y);
        }
        let near = (px - c.to.0).hyp(py - c.to.1) < 2.6 * TILE;
        let (act, t, said) = (o.act, o.t, o.said);
        match act {
            0 => {
                let (x, y) = at(START.0 + 3.0, START.1 + 0.2);
                o.child = Child {
                    x,
                    y,
                    to: at(15.6, 18.4),
                    shown: true,
                    ..Default::default()
                };
                self.opening_act(1);
                self.opening_say("Küçük Kız", "Bu taraftan, abi! Koş!", 2.4);
            }
            // yolun kenarından koşup kızı geçen de aynı yere varmış sayılır
            1 if near || px > c.to.0 => {
                self.opening_act(2);
                self.opening_send(13.4, 20.4);
                for (tx, ty) in [(24.5, 17.0), (26.0, 19.6)] {
                    self.opening_foe(ZKind::Walker, tx, ty);
                }
                self.opening_say("Küçük Kız", "Geliyorlar! Baltan, abi! Baltan!", 2.8);
            }
            2 if alive == 0 && t > 1.0 => {
                self.opening_act(3);
                self.opening_send(34.4, 18.0);
                self.opening_say("Küçük Kız", "Ben altından geçerim. Sen üstünden atla!", 3.0);
            }
            3 if px > at(FIRE, 0.0).0 + 0.7 * TILE => {
                self.opening_act(4);
                self.opening_send(33.8, 20.6);
                for (k, tx, ty) in [
                    (ZKind::Runner, 42.0, 17.4),
                    (ZKind::Walker, 43.5, 19.6),
                    (ZKind::Walker, 45.0, 17.0),
                ] {
                    self.opening_foe(k, tx, ty);
                }
                self.opening_say("Küçük Kız", "Başardın! Dikkat et, önünde!", 2.6);
            }
            4 if alive == 0 && t > 1.0 => {
                self.opening_act(5);
                self.opening_send(DOOR.0 - 2.2, DOOR.1 + 2.0);
                self.opening_say("Bir Kadın", "Kapı kilitli! İçeride çocuklar var!", 3.2);
            }
            5 if said == 0 && t > 7.0 => {
                if let Some(o) = self.opening.as_mut() {
                    o.said = 1;
                }
                self.opening_say("Küçük Kız", "Daha sert, abi! Bütün gücünle!", 2.6);
            }
            6 => {
                self.opening_root(ROOT_FROM);
                self.opening_act(7);
                self.events.push(Event::Sound {
                    name: "spirit",
                    volume: 0.8,
                    pitch: 0.6,
                });
                self.opening_say("?", "Herkes bıraktı. Sen tutundun.", 3.2);
            }
            7 => {
                let k = (px - root(ROOT_FROM).0) / (root(ROOT_GATE).0 - root(ROOT_FROM).0);
                if said == 0 && k > 0.34 && t > 3.4 {
                    if let Some(o) = self.opening.as_mut() {
                        o.said = 1;
                    }
                    self.events.push(Event::Sound {
                        name: "spirit",
                        volume: 0.6,
                        pitch: 0.9,
                    });
                    self.opening_say("?", "On kış geçti üstünden. Yirmi. Otuz.", 3.2);
                } else if k > 0.93 {
                    self.opening_act(8);
                    self.events.push(Event::Sound {
                        name: "teleport",
                        volume: 0.8,
                        pitch: 0.7,
                    });
                }
            }
            _ => {}
        }
    }

    fn opening_foe(&mut self, kind: ZKind, tx: f32, ty: f32) {
        let (x, y) = at(tx, ty);
        self.spawn_zombie_at(kind, 1, x, y);
        if let Some(z) = self.zombies.last_mut() {
            z.state = ZState::Chase;
        }
    }

    /// Çocuğun çizim kaydı (Doktor Elena'nın çizimi, küçük boy)
    pub(crate) fn opening_child(&self) -> Option<(f32, [f32; STRIDE])> {
        let c = &self
            .opening
            .as_ref()
            .filter(|o| o.child.shown && self.scene.is_none())?
            .child;
        Some((c.y, child_record(c.x, c.y, c.dir, c.walking, c.anim_t)))
    }
}

pub(crate) fn child_record(x: f32, y: f32, dir: u8, walking: bool, t: f32) -> [f32; STRIDE] {
    [
        D_HUMAN,
        7.0,
        x,
        y,
        dir as f32,
        if walking { A_WALK } else { A_IDLE } as f32,
        t,
        0.0,
        -1.0,
        0.62,
        if walking { 1.0 } else { 0.0 },
        -2.0,
    ]
}

#[cfg(test)]
mod tests {
    use super::*;

    fn walk(g: &mut Game, x: f32, y: f32, attack: bool) {
        let (dx, dy) = (x - g.player.x, y - g.player.y);
        let d = dx.hyp(dy).max(1.0);
        let go = if d > 20.0 { 1.0 } else { 0.0 };
        g.step(
            1.0 / 30.0,
            Input {
                move_x: dx / d * go,
                move_y: dy / d * go,
                atk_x: dx / d,
                atk_y: dy / d,
                attacking: attack,
                ..Default::default()
            },
        );
    }

    /// Gece baştan sona oynanır: yürü, döv, yuvarlan, kapıyı kır, kök yolunu geç, adını söyle, bugüne uyan
    #[test]
    fn the_night_can_be_played_through() {
        let mut g = Game::new(5, Progress::default(), 1);
        assert!(g.opening_due());
        g.command("{\"cmd\":\"scene\",\"do\":\"enter\"}");
        let mut t = 0.0;
        while t < 400.0 && g.opening_state() > 0.0 {
            t += 1.0 / 30.0;
            if g.scene_on() {
                g.step(1.0 / 30.0, Input::default());
                continue;
            }
            let act = g.opening.as_ref().map_or(0, |o| o.act);
            match act {
                2 | 4 => {
                    let near = g
                        .zombies
                        .iter()
                        .filter(|z| z.state != ZState::Dead)
                        .map(|z| (z.x, z.y))
                        .min_by(|a, b| {
                            (a.0 - g.player.x)
                                .hyp(a.1 - g.player.y)
                                .total_cmp(&(b.0 - g.player.x).hyp(b.1 - g.player.y))
                        });
                    let (x, y) = near.unwrap_or((g.player.x, g.player.y));
                    let close = (x - g.player.x).hyp(y - g.player.y) < 100.0;
                    walk(&mut g, x, y, close);
                }
                3 => {
                    let (x, y) = at(FIRE + 4.0, 18.0);
                    walk(&mut g, x, y, false);
                    if g.player.x > at(FIRE - 1.0, 0.0).0 && g.player.ability_cd <= 0.0 {
                        g.player.dir = 0; // yüzü aşağı dönük basan da alevin öbür yanına geçer
                        let _ = g.start_roll();
                    }
                }
                5 => {
                    let (x, y) = at(DOOR.0, DOOR.1 + 1.2);
                    if (x - g.player.x).hyp(y - g.player.y) > 24.0 {
                        walk(&mut g, x, y, false);
                    } else {
                        for _ in 0..16 {
                            g.step(
                                1.0 / 30.0,
                                Input {
                                    charging: true,
                                    ..Default::default()
                                },
                            );
                        }
                        for _ in 0..40 {
                            g.step(
                                1.0 / 30.0,
                                Input {
                                    atk_y: -1.0,
                                    attacking: true,
                                    ..Default::default()
                                },
                            );
                        }
                    }
                }
                7 => {
                    let (x, y) = root(ROOT_GATE);
                    walk(&mut g, x, y, false);
                }
                8 => {
                    // yarıda kalan gece kayda geçmez
                    assert!(!g.saved().opened && g.saved().kills == 0);
                    g.command("{\"cmd\":\"opening\",\"do\":\"name\"}");
                }
                _ => {
                    let to = g.opening.as_ref().map_or((0.0, 0.0), |o| o.child.to);
                    walk(&mut g, to.0, to.1, false);
                }
            }
        }
        println!("SV açılış {t:.0} sn");
        assert!(
            g.progress.opened && !g.opening_due() && g.progress.kills == 0,
            "{t}"
        );
        assert!(g.scene_on());
        assert_eq!(crate::story::GUIDE[g.progress.story.guide].id, "g3");
        assert!(g.progress.eq.weapon.is_empty());
    }

    /// Eski kayıt geceye geri atılmaz
    #[test]
    fn running_past_the_child_still_wakes_the_dead() {
        let mut g = Game::new(5, Progress::default(), 1);
        g.command("{\"cmd\":\"scene\",\"do\":\"enter\"}");
        while g.scene_on() {
            g.step(1.0 / 30.0, Input::default());
        }
        let (x, y) = at(LANE.0, LANE.1); // yolun üst kenarı: kız uzakta kalır
        (g.player.x, g.player.y) = (x, y);
        for _ in 0..240 {
            walk(&mut g, x + 40.0 * TILE, y, false);
        }
        assert!(g.opening.as_ref().is_some_and(|o| o.act == 2) && !g.zombies.is_empty());
    }

    #[test]
    fn an_old_save_never_sees_the_night() {
        let mut p = Progress::default();
        p.scenes.push("uyanış".into());
        assert!(!Game::new(1, p, 1).opening_due());
        assert!(!Game::new(
            1,
            Progress {
                level: 4,
                ..Default::default()
            },
            1
        )
        .opening_due());
    }
}
