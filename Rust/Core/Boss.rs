//! Bölge patronları. Her patron veridir: üç aşama, her aşamada sırayla gelen hareketler (oyuncu sırayı öğrenir).
//! Her vuruştan önce yerde işareti görünür; işaret dolunca vurur. İşaretin süresi hiçbir zaman 0,6 saniyenin altına inmez.

use crate::data::{self, ZKind, ZOMBIES};
use crate::game::*;
use crate::story::{Ev, Goal};
use crate::world::{self, Kind};
#[allow(unused_imports)]
use crate::Hyp;

/// İşaret dolunca yerde kalan iz
#[derive(Clone, Copy, PartialEq, Debug)]
pub enum After {
    Nothing,
    Fire,
    Toxic,
    Ice,
}

#[derive(Clone, Copy, Debug)]
pub enum Move {
    /// oyuncunun çevresine art arda düşen daireler: adet, yarıçap (m), saçılma (m), iz
    Rain(u8, f32, f32, After),
    /// patrondan oyuncuya düz şerit: adet, boy, en (m), şeritler arası açı
    Lane(u8, f32, f32, f32),
    /// şerit boyunca kendini fırlatır: boy, en
    Charge(f32, f32),
    /// halka: içi ve dışı güvenli; iç ve dış yarıçap
    Ring(f32, f32),
    /// kendi çevresine
    Burst(f32),
    /// yardımcı çağırır: bölge yaratığı, adet
    Call(&'static str, u8),
    /// gözden kaybolur, oyuncunun altından çıkar: yarıçap
    Hide(f32),
    /// kabuk: ağır vuruş kırana kadar hasarın üçte ikisini tutar
    Shell,
}
use Move::*;

pub struct Boss {
    pub id: &'static str,
    pub name: &'static str,
    /// kendi çizimi gelene kadar gövdesini ödünç aldığı bölge yaratığı
    pub body: &'static str,
    pub level: u32,
    pub hp: f32,
    pub speed: f32,
    /// oyuncuya bundan fazla sokulmaz (m)
    pub keep: f32,
    /// uyandığı yer (LANDMARKS)
    pub place: &'static str,
    /// işaretlerin rengi
    pub color: u32,
    pub scale: f32,
    pub moves: [&'static [Move]; 3],
    /// yenilince düşenler
    pub loot: &'static [(&'static str, u32)],
}

pub const BOSSES: &[Boss] = &[
    Boss {
        id: "whisperer",
        name: "Fısıldayan",
        body: "shroom",
        level: 9,
        hp: 0.65,
        speed: 2.0,
        keep: 1.6,
        place: "hollow",
        color: 0xFF9AE060,
        scale: 1.9,
        moves: [
            &[
                Lane(1, 9.0, 1.3, 0.0),
                Rain(3, 1.4, 2.5, After::Nothing),
                Hide(1.8),
            ],
            &[
                Hide(1.8),
                Lane(3, 9.0, 1.2, 0.45),
                Call("wolf", 2),
                Rain(4, 1.4, 3.0, After::Toxic),
            ],
            &[Hide(2.0), Hide(2.0), Lane(5, 10.0, 1.1, 0.4), Burst(3.2)],
        ],
        loot: &[("swamp_moss", 4), ("resin", 6), ("potion_heal", 2)],
    },
    Boss {
        id: "siren",
        name: "Sirenci",
        body: "crawler",
        level: 16,
        hp: 1.25,
        speed: 2.2,
        keep: 2.0,
        place: "square",
        color: 0xFFFF5A5A,
        scale: 1.8,
        moves: [
            &[Ring(2.4, 6.0), Lane(1, 10.0, 1.6, 0.0), Call("crawler", 2)],
            &[
                Ring(2.2, 7.0),
                Burst(3.0),
                Rain(4, 1.5, 3.0, After::Nothing),
                Call("office", 3),
            ],
            &[
                Burst(3.0),
                Ring(3.2, 8.0),
                Shell,
                Lane(3, 11.0, 1.5, 0.5),
                Call("riot", 1),
            ],
        ],
        loot: &[("electronics", 5), ("battery", 3), ("medkit", 2)],
    },
    Boss {
        id: "ember",
        name: "Kor Ana",
        body: "charred",
        level: 21,
        hp: 1.0,
        speed: 1.9,
        keep: 1.8,
        place: "kiln",
        color: 0xFFFF8A2A,
        scale: 2.0,
        moves: [
            &[
                Rain(4, 1.6, 2.6, After::Fire),
                Lane(1, 9.0, 1.6, 0.0),
                Burst(3.0),
            ],
            &[
                Ring(2.6, 5.5),
                Rain(5, 1.6, 3.2, After::Fire),
                Call("emberhound", 2),
                Charge(8.0, 1.8),
            ],
            &[
                Ring(2.4, 5.0),
                Ring(4.6, 8.0),
                Rain(7, 1.7, 4.0, After::Fire),
                Burst(3.6),
            ],
        ],
        loot: &[("scorched_resin", 5), ("charcoal", 6), ("potion_power", 2)],
    },
    Boss {
        id: "scorpion",
        name: "Kum Akrebi",
        body: "scorpion",
        level: 27,
        hp: 0.7,
        speed: 2.8,
        keep: 1.8,
        place: "wreck",
        color: 0xFFFFC860,
        scale: 2.4,
        moves: [
            &[Charge(9.0, 2.0), Lane(1, 7.0, 1.2, 0.0), Hide(2.2)],
            &[
                Hide(2.2),
                Rain(4, 1.3, 3.0, After::Toxic),
                Charge(10.0, 2.0),
                Lane(3, 8.0, 1.1, 0.5),
            ],
            &[
                Hide(2.4),
                Hide(2.4),
                Charge(11.0, 2.2),
                Charge(11.0, 2.2),
                Burst(3.4),
            ],
        ],
        loot: &[("scorpion_venom", 4), ("gear", 5), ("potion_speed", 2)],
    },
    Boss {
        id: "giant",
        name: "Bataklık Devi",
        body: "boggiant",
        level: 32,
        hp: 0.6,
        speed: 1.6,
        keep: 2.2,
        place: "sink",
        color: 0xFF7AC060,
        scale: 1.7,
        moves: [
            &[
                Burst(3.6),
                Lane(1, 9.0, 2.2, 0.0),
                Rain(3, 1.8, 2.6, After::Toxic),
            ],
            &[
                Lane(2, 10.0, 2.0, 0.7),
                Shell,
                Rain(5, 1.8, 3.4, After::Toxic),
                Call("bloater", 2),
            ],
            &[
                Burst(4.4),
                Ring(4.4, 8.0),
                Lane(3, 10.0, 2.0, 0.6),
                Rain(6, 1.8, 4.0, After::Toxic),
            ],
        ],
        loot: &[("toxic", 5), ("swamp_moss", 8), ("medkit", 3)],
    },
    Boss {
        id: "iron",
        name: "Demir Titan",
        body: "riot",
        level: 38,
        hp: 0.75,
        speed: 1.5,
        keep: 4.0,
        place: "hangar",
        color: 0xFFFF6A3A,
        scale: 2.4,
        moves: [
            &[
                Lane(1, 14.0, 1.4, 0.0),
                Rain(4, 1.6, 3.2, After::Nothing),
                Shell,
                Burst(3.8),
            ],
            &[
                Lane(3, 14.0, 1.3, 0.35),
                Rain(6, 1.6, 4.0, After::Fire),
                Charge(10.0, 2.6),
                Shell,
            ],
            &[
                Lane(5, 14.0, 1.2, 0.35),
                Ring(3.6, 7.0),
                Rain(8, 1.6, 4.6, After::Fire),
                Shell,
                Charge(12.0, 2.6),
            ],
        ],
        loot: &[("electronics", 8), ("scrap", 12), ("titan_shard", 1)],
    },
    Boss {
        id: "varga",
        name: "General Varga",
        body: "dockbrute",
        level: 46,
        hp: 1.0,
        speed: 2.4,
        keep: 2.0,
        place: "ship",
        color: 0xFF7AD0FF,
        scale: 1.9,
        moves: [
            &[
                Lane(1, 12.0, 1.6, 0.0),
                Charge(9.0, 2.0),
                Rain(4, 1.6, 3.0, After::Ice),
                Call("sailor", 2),
            ],
            &[
                Ring(2.8, 6.0),
                Lane(3, 12.0, 1.5, 0.45),
                Shell,
                Hide(2.4),
                Rain(6, 1.7, 3.6, After::Ice),
            ],
            &[
                Hide(2.6),
                Ring(2.6, 5.0),
                Ring(4.6, 8.4),
                Lane(5, 13.0, 1.4, 0.4),
                Rain(8, 1.7, 4.4, After::Ice),
                Burst(4.2),
            ],
        ],
        loot: &[("titan_shard", 4), ("ice_shard", 6), ("medkit", 5)],
    },
    // Titan Baskını'nın patronu: haritada uyanmaz, Derin Kök'ten inilir (gövdesi Titan'ın kendi çizimi)
    Boss {
        id: "elder",
        name: "Kadim Titan",
        body: "",
        level: 50,
        hp: 2.2,
        speed: 1.8,
        keep: 3.0,
        place: "",
        color: 0xFFE0A0FF,
        scale: 1.0,
        moves: [
            &[
                Burst(4.0),
                Lane(3, 13.0, 1.8, 0.5),
                Rain(5, 1.7, 3.6, After::Toxic),
                Call("wolf", 3),
            ],
            &[
                Ring(3.0, 6.6),
                Charge(11.0, 2.6),
                Rain(7, 1.7, 4.2, After::Fire),
                Shell,
                Lane(5, 13.0, 1.6, 0.42),
            ],
            &[
                Ring(2.8, 5.2),
                Ring(4.8, 9.0),
                Hide(2.8),
                Rain(9, 1.7, 4.8, After::Ice),
                Burst(4.6),
                Charge(12.0, 2.8),
            ],
        ],
        loot: &[],
    },
];

/// Dünyada bir yeri olan patronlar; sondaki baskın patronu sayılmaz
pub const LORDS: usize = 7;

pub fn boss_index(id: &str) -> Option<usize> {
    BOSSES.iter().position(|b| b.id == id)
}

#[derive(Clone, Copy, PartialEq, Debug)]
#[repr(u8)]
pub enum Shape {
    Circle = 10,
    Lane = 11,
    Ring = 12,
}

/// Yerdeki vuruş işareti: [t] eksiyken henüz görünmez, [wait] dolunca vurur
#[derive(Clone, Debug)]
pub struct Mark {
    pub shape: Shape,
    pub x: f32,
    pub y: f32,
    /// şeridin yönü
    pub a: f32,
    /// daire ve halkanın dış yarıçapı, şeridin yarı eni
    pub r: f32,
    /// şeridin boyu, halkanın iç yarıçapı
    pub len: f32,
    pub t: f32,
    pub wait: f32,
    dmg: f32,
    after: After,
    /// vuruş anında patronun yapacağı: kimliği ve atılma mı, çıkış mı
    act: Option<(u32, bool)>,
    pub color: u32,
}

impl Mark {
    fn covers(&self, x: f32, y: f32) -> bool {
        let (dx, dy) = (x - self.x, y - self.y);
        match self.shape {
            Shape::Circle => dx.hyp(dy) < self.r,
            Shape::Ring => (self.len..self.r).contains(&dx.hyp(dy)),
            Shape::Lane => {
                let (c, s) = (self.a.cos(), self.a.sin());
                let (along, side) = (dx * c + dy * s, dy * c - dx * s);
                (-self.r..self.len).contains(&along) && side.abs() < self.r
            }
        }
    }
}

/// Patron, oyuncu bundan (m) uzaklaşınca yarasını sarıp kaybolur
const LEASH: f32 = 26.0;
const WAKE: f32 = 11.0;

impl Game {
    /// Hikâyenin beklediği ya da bugün yeniden uyanan patron bu yakında mı: saniyede bir bakılır
    pub(crate) fn wake_boss(&mut self) {
        if self.net == 2 || self.player.dead || self.zombies.iter().any(|z| z.lord > 0) {
            return;
        }
        let (px, py) = (self.player.x, self.player.y);
        let Some(i) = BOSSES[..LORDS].iter().position(|b| {
            let (x, y) = world::landmark(b.place).pos();
            (px - x).hyp(py - y) < m(WAKE)
        }) else {
            return;
        };
        let b = &BOSSES[i];
        let asked = self.story_goal_active(Goal::Boss(b.id));
        // yenilmiş patron geceleri, günde bir kez yeniden uyanır
        let again = self
            .progress
            .bosses
            .iter()
            .any(|(id, day)| id == b.id && *day != self.day_index)
            && self.is_night();
        if asked || again {
            self.spawn_boss(i);
        }
    }

    pub(crate) fn spawn_boss(&mut self, i: usize) {
        let b = &BOSSES[i];
        let (x, y) = world::landmark(b.place).pos();
        self.spawn_boss_at(i, x, y, b.level.max(self.progress.level.min(b.level + 6)));
        self.queue_scene(&format!("{}_giriş", b.id));
    }

    pub(crate) fn spawn_boss_at(&mut self, i: usize, x: f32, y: f32, level: u32) {
        let b = &BOSSES[i];
        // gövdesi yazılmayan patron Titan'ın çizimini taşır
        let body = data::SPECIES.iter().position(|s| s.id == b.body);
        // geldiği yeri açar: ağaç ve kayalar devrilir
        for (i, st) in self
            .world
            .statics
            .iter_mut()
            .enumerate()
            .filter(|(_, st)| !st.broken && matches!(st.kind, Kind::Tree | Kind::Rock))
        {
            if (st.x - x).hyp(st.y - y) < m(9.0) {
                st.broken = true;
                st.respawn = 600.0;
                if st.kind == Kind::Tree {
                    let d = if st.x >= x { 1.0 } else { -1.0 };
                    self.events.push(Event::TreeFall {
                        x: st.x,
                        y: st.y,
                        i: i as u32,
                        s: st.sprite,
                        d,
                        how: Fell::Shatter,
                    });
                }
            }
        }
        self.zombies
            .retain(|z| z.boss || (z.x - x).hyp(z.y - y) > m(12.0));
        let mut z = self.make_zombie(
            if body.is_some() {
                ZKind::Tank
            } else {
                ZKind::Titan
            },
            level,
            x,
            y,
        );
        z.species = body.map_or(0, |s| s as u8 + 1);
        z.lord = i as u8 + 1;
        z.boss = true;
        let walker = &ZOMBIES[ZKind::Walker as usize];
        z.hp = (walker.hp + walker.hp_lv * level as f32) * 30.0 * b.hp;
        z.max_hp = z.hp;
        z.state = ZState::Chase;
        z.special_cd = 2.0;
        self.zombies.push(z);
        self.events.push(Event::Boss {
            name: b.name.into(),
        });
    }

    /// Patronların aklı: yürür, sırası gelen hareketi işaretler, canı azaldıkça aşama değiştirir
    pub(crate) fn update_bosses(&mut self, dt: f32) {
        self.update_marks(dt);
        for zi in 0..self.zombies.len() {
            if self.zombies[zi].lord == 0 || self.zombies[zi].state == ZState::Dead {
                continue;
            }
            let mut z = self.zombies[zi].clone();
            let b = &BOSSES[z.lord as usize - 1];
            let (dx, dy) = (self.player.x - z.x, self.player.y - z.y);
            let d = dx.hyp(dy).max(1e-3);
            let (hx, hy) = (z.home_x, z.home_y);
            if !self.deep_on()
                && (self.player.dead || (self.player.x - hx).hyp(self.player.y - hy) > m(LEASH))
            {
                self.marks.clear();
                self.zombies.remove(zi);
                self.warn(format!("{} geri çekildi. Dönersen baştan başlar.", b.name));
                return;
            }
            let phase = if z.hp > z.max_hp * 0.66 {
                0
            } else if z.hp > z.max_hp * 0.33 {
                1
            } else {
                2
            };
            if phase != z.phase {
                z.phase = phase;
                z.step = 0;
                z.special_cd = 1.8;
                z.enraged = phase == 2;
                self.events.push(Event::Quake { v: 10.0 });
                self.events.push(Event::Sound {
                    name: "boss",
                    volume: 0.8,
                    pitch: 1.0 + 0.1 * phase as f32,
                });
                self.warn(if phase == 2 {
                    format!("{} öfkelendi!", b.name)
                } else {
                    format!("{} yöntemini değiştirdi!", b.name)
                });
            }
            z.hidden = (z.hidden - dt).max(0.0);
            z.alpha = if z.hidden > 0.0 {
                0.0
            } else {
                (z.alpha + dt * 5.0).min(1.0)
            };
            z.special_cd -= dt;
            // atılıştan sonra oyuncunun içinde kalmaz, yana açılır
            if z.hidden <= 0.0 && d < m(b.keep) * 0.7 && z.kx.hyp(z.ky) < 60.0 {
                self.move_zombie(&mut z, if dx > 0.0 { -1.0 } else { 1.0 }, 0.0, dt, 3.0);
            }
            if z.state == ZState::Attack {
                z.timer -= dt;
                if z.timer <= 0.0 {
                    z.state = ZState::Chase;
                    z.anim = Z_WALK;
                    z.anim_t = 0.0;
                }
            } else {
                z.state = ZState::Chase;
                z.dir = dir_from_vec(dx, dy);
                if z.special_cd <= 0.0 {
                    let list = b.moves[phase as usize];
                    let mv = list[z.step as usize % list.len()];
                    z.step = z.step.wrapping_add(1);
                    let busy = self.cast(&mut z, b, mv);
                    z.state = ZState::Attack;
                    z.anim = Z_ATTACK;
                    z.anim_t = 0.0;
                    z.timer = busy;
                    z.special_cd = busy + [2.0, 1.6, 1.2][phase as usize];
                } else if d > m(b.keep) * 1.15 || dx.abs() < d * 0.75 {
                    // oyuncunun üstüne ya da tam arkasına değil yanına gelir: ikisi de görünür, dövüş yüz yüze olur
                    let side = if dx.abs() > 8.0 {
                        dx.signum()
                    } else if z.step % 2 == 0 {
                        1.0
                    } else {
                        -1.0
                    };
                    let (gx, gy) = (dx - side * m(b.keep), dy);
                    let g = gx.hyp(gy).max(1e-3);
                    self.move_zombie(&mut z, gx / g, gy / g, dt, b.speed);
                    if z.anim != Z_WALK {
                        z.anim = Z_WALK;
                        z.anim_t = 0.0;
                    }
                } else if z.anim != Z_IDLE {
                    z.anim = Z_IDLE;
                    z.anim_t = 0.0;
                }
            }
            self.zombies[zi] = z;
        }
    }

    /// Hareketi başlatır; patronun meşgul kalacağı süre döner
    fn cast(&mut self, z: &mut Zombie, b: &Boss, mv: Move) -> f32 {
        let walker = &ZOMBIES[ZKind::Walker as usize];
        let hit = (walker.dmg + walker.dmg_lv * z.level as f32)
            * crate::combat::zombies::ZOMBIE_DMG_MULT
            * 0.8;
        let (px, py) = (self.player.x, self.player.y);
        let to = (py - z.y).atan2(px - z.x);
        // işaretin süresi büyüklüğünden çıkar: gören oyuncu koşarak (saniyede 3 m) çıkabilir, geç kalan takla atar.
        // [out] ortasından dışına kaç metre; aşama ilerledikçe kısalır ama okunur kalır
        let wait = |out: f32| ((0.45 + out * 0.3) * [1.15, 1.05, 0.95][z.phase as usize]).max(0.75);
        let mark = |shape: Shape, x: f32, y: f32| Mark {
            shape,
            x,
            y,
            a: to,
            r: 0.0,
            len: 0.0,
            t: 0.0,
            wait: 1.0,
            dmg: hit * 1.5,
            after: After::Nothing,
            act: None,
            color: b.color,
        };
        match mv {
            Rain(n, r, spread, after) => {
                for k in 0..n {
                    // ilki oyuncunun üstüne, ötekiler çevresine
                    let (a, q) = (
                        self.rng.range(0.0, std::f32::consts::TAU),
                        if k == 0 {
                            0.0
                        } else {
                            self.rng.range(0.4, 1.0) * spread
                        },
                    );
                    self.marks.push(Mark {
                        r: m(r),
                        t: -(k as f32) * 0.22,
                        wait: wait(r),
                        after,
                        ..mark(Shape::Circle, px + a.cos() * m(q), py + a.sin() * m(q))
                    });
                }
                0.7 + n as f32 * 0.22
            }
            Lane(n, len, w, fan) => {
                for k in 0..n {
                    let a = to + (k as f32 - (n - 1) as f32 / 2.0) * fan;
                    self.marks.push(Mark {
                        a,
                        r: m(w) / 2.0,
                        len: m(len),
                        wait: wait(w * 0.5 + 0.3),
                        dmg: hit * 1.8,
                        ..mark(Shape::Lane, z.x, z.y)
                    });
                }
                wait(w * 0.5 + 0.3) + 0.3
            }
            Charge(len, w) => {
                self.marks.push(Mark {
                    r: m(w) / 2.0,
                    len: m(len),
                    wait: wait(w * 0.5 + 0.4),
                    dmg: hit * 2.0,
                    act: Some((z.id, true)),
                    ..mark(Shape::Lane, z.x, z.y)
                });
                wait(w * 0.5 + 0.4) + 0.6
            }
            Ring(inner, outer) => {
                self.marks.push(Mark {
                    r: m(outer),
                    len: m(inner),
                    wait: wait((outer - inner) * 0.6),
                    dmg: hit * 1.7,
                    ..mark(Shape::Ring, z.x, z.y)
                });
                wait((outer - inner) * 0.6) + 0.3
            }
            Burst(r) => {
                self.marks.push(Mark {
                    r: m(r),
                    wait: wait(r),
                    dmg: hit * 2.0,
                    ..mark(Shape::Circle, z.x, z.y)
                });
                wait(r) + 0.3
            }
            Call(id, n) => {
                let here = self
                    .zombies
                    .iter()
                    .filter(|o| {
                        o.lord == 0
                            && o.state != ZState::Dead
                            && (o.x - z.x).hyp(o.y - z.y) < m(14.0)
                    })
                    .count();
                if let Some(s) = data::SPECIES
                    .iter()
                    .position(|s| s.id == id)
                    .filter(|_| here < 5)
                {
                    for k in 0..n {
                        let a = to + 1.6 + k as f32 * 2.1;
                        let (x, y) = (z.x + a.cos() * m(3.0), z.y + a.sin() * m(3.0));
                        let mut c = self.make_species(s as u8 + 1, (z.level / 2).max(1), x, y);
                        // çağrılanlar kalabalık yapar, asıl tehlike patrondur
                        c.hp *= 0.5;
                        c.max_hp = c.hp;
                        c.state = ZState::Chase;
                        self.zombies.push(c);
                    }
                    self.events.push(Event::Sound {
                        name: "groan1",
                        volume: 0.9,
                        pitch: 0.7,
                    });
                }
                0.9
            }
            Hide(r) => {
                let w = wait(r + 0.6);
                z.hidden = w;
                self.events.push(Event::Teleport { x: z.x, y: z.y });
                self.marks.push(Mark {
                    r: m(r),
                    wait: w,
                    dmg: hit * 2.0,
                    act: Some((z.id, false)),
                    ..mark(Shape::Circle, px, py)
                });
                w + 0.5
            }
            Shell => {
                z.guard_t = 9.0;
                self.events.push(Event::Sound {
                    name: "shield",
                    volume: 0.9,
                    pitch: 0.8,
                });
                0.6
            }
        }
    }

    fn update_marks(&mut self, dt: f32) {
        let mut hit = 0.0f32;
        let mut k = 0;
        while k < self.marks.len() {
            self.marks[k].t += dt;
            if self.marks[k].t < self.marks[k].wait {
                k += 1;
                continue;
            }
            let a = self.marks.remove(k);
            if a.covers(self.player.x, self.player.y) {
                hit = hit.max(a.dmg);
            }
            let (cx, cy) = match a.shape {
                Shape::Lane => (a.x + a.a.cos() * a.len * 0.5, a.y + a.a.sin() * a.len * 0.5),
                _ => (a.x, a.y),
            };
            self.events.push(Event::Slam {
                x: cx,
                y: cy,
                r: a.r.max(a.len * 0.5),
            });
            let kind = match a.after {
                After::Nothing => None,
                After::Fire => Some((AreaKind::Fire, 5.0)),
                After::Toxic => Some((AreaKind::ToxicPuddle, 5.0)),
                After::Ice => Some((AreaKind::Ice, 5.0)),
            };
            if let Some((kind, life)) = kind {
                self.areas.push(Area {
                    kind,
                    x: a.x,
                    y: a.y,
                    r: a.r,
                    life,
                    max_life: life,
                    dps: a.dmg * 0.12,
                    hit_done: false,
                });
            }
            if let Some((id, charge)) = a.act {
                if let Some(z) = self.zombies.iter_mut().find(|z| z.id == id) {
                    if charge {
                        // geri itilme gibi sönen hız: toplam yol, hızın sekizde biridir
                        z.kx = a.a.cos() * a.len * 7.0;
                        z.ky = a.a.sin() * a.len * 7.0;
                    } else {
                        // oyuncunun üstünde değil, işaretin içinde yanı başında belirir
                        let near = m(BOSSES[z.lord.max(1) as usize - 1].keep);
                        let (px, py) = (self.player.x, self.player.y);
                        (z.x, z.y) = (a.x, a.y);
                        if (px - a.x).hyp(py - a.y) < near * 0.8 {
                            let side = if z.home_x < px { -1.0 } else { 1.0 };
                            let open = [side, -side].into_iter().find(|s| {
                                !self
                                    .world
                                    .blocked(px + s * near, py, 18.0, &mut self.scratch)
                            });
                            z.x = px + open.unwrap_or(side) * near;
                            z.y = py;
                        }
                        z.hidden = 0.0;
                    }
                }
            }
        }
        if hit > 0.0 {
            self.damage_player(hit);
        }
    }

    /// Patron yenildi: ganimet, tecrübe, görev ve bitiş sahnesi
    pub(crate) fn boss_down(&mut self, z: &Zombie) {
        let b = &BOSSES[z.lord as usize - 1];
        self.marks.clear();
        // çağırdıkları da düşer
        for o in self.zombies.iter_mut().filter(|o| {
            o.lord == 0
                && !o.boss
                && o.state != ZState::Dead
                && (o.x - z.x).hyp(o.y - z.y) < m(16.0)
        }) {
            o.state = ZState::Dead;
            o.anim = Z_DEATH;
            o.anim_t = 0.0;
            o.timer = 3.0;
        }
        if self.deep_on() {
            self.progress.kills += 1;
            self.events.push(Event::Kill {
                x: z.x,
                y: z.y,
                z: ZKind::Titan as u8,
            });
            return;
        }
        let first = !self.progress.bosses.iter().any(|(id, _)| id == b.id);
        for &(id, n) in b.loot {
            self.spawn_drop_id(id, if first { n } else { n.div_ceil(2) }, z.x, z.y);
        }
        self.progress.bosses.retain(|(id, _)| id != b.id);
        self.progress.bosses.push((b.id.into(), self.day_index));
        self.progress.boss_kills += 1;
        self.progress.kills += 1;
        self.events.push(Event::Kill {
            x: z.x,
            y: z.y,
            z: ZKind::Titan as u8,
        });
        self.give_xp(z.x, z.y, (15 + z.level * 3) * if first { 30 } else { 10 });
        self.progress.pass.xp += 200;
        let done = self.progress.quest_event(data::QuestKind::Boss, 1);
        self.quests_done(done);
        self.story_event(Ev::Boss(b.id));
        self.msg(format!("{} yenildi!", b.name));
        self.queue_scene(&format!("{}_bitiş", b.id));
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn every_boss_is_complete() {
        for b in &BOSSES[..LORDS] {
            assert!(
                data::SPECIES.iter().any(|s| s.id == b.body),
                "{}: gövde yok",
                b.id
            );
            assert!(
                world::LANDMARKS.iter().any(|l| l.id == b.place),
                "{}: yer yok",
                b.id
            );
            for &(id, _) in b.loot {
                assert!(data::item_index(id).is_some(), "{}: {id} yok", b.id);
            }
            for mv in b.moves.iter().flat_map(|l| l.iter()) {
                if let Call(id, _) = mv {
                    assert!(
                        data::SPECIES.iter().any(|s| s.id == *id),
                        "{}: {id} yok",
                        b.id
                    );
                }
            }
        }
    }

    /// Patronun yeri açık olmalı: devrilen ağaçlardan sonra çevresinde yürünebilmeli
    #[test]
    fn boss_places_are_open() {
        let shut = |g: &Game, x: f32, y: f32| {
            (0..160)
                .filter(|&k| {
                    let (a, r) = (k as f32 * 2.4, m(7.0) * (k as f32 / 160.0).sqrt());
                    g.world
                        .blocked(x + a.cos() * r, y + a.sin() * r, 14.0, &mut Vec::new())
                })
                .count()
        };
        let mut bad = Vec::new();
        for (i, b) in BOSSES[..LORDS].iter().enumerate() {
            let mut g = Game::new(7, crate::Progress::default(), 1);
            g.spawn_boss(i);
            let l = world::landmark(b.place);
            let n = shut(&g, l.pos().0, l.pos().1);
            if n > 32 {
                // yakındaki açık yerler (aynı bölgede)
                let zone = g.world.zone(l.pos().0, l.pos().1);
                let mut near: Vec<(usize, i32, i32)> = (-14..=14)
                    .flat_map(|x| (-14..=14).map(move |y| (x * 3, y * 3)))
                    .filter_map(|(x, y)| {
                        let (px, py) = (
                            (l.tx + x as f32) * world::TILE,
                            (l.ty + y as f32) * world::TILE,
                        );
                        (g.world.zone(px, py) == zone)
                            .then(|| (shut(&g, px, py), l.tx as i32 + x, l.ty as i32 + y))
                    })
                    .collect();
                near.sort();
                bad.push(format!(
                    "{} {}: {n}/160 kapalı, {zone:?}; açık yerler {:?}",
                    b.id,
                    b.place,
                    &near[..near.len().min(6)]
                ));
            }
        }
        assert!(bad.is_empty(), "{bad:#?}");
    }

    /// Oyuncunun ustalığı: yere hiç bakmaz · işaretlerden çıkar · üstelik yanan yerde durmaz ve çantasındaki ilacı kullanır
    #[derive(Clone, Copy, PartialEq)]
    enum Skill {
        Blind,
        Reads,
        Ready,
    }

    /// Seviyesine uygun donanımla dövüş: (saniye, patronun kalan canı; yenildiyse 0)
    fn duel(i: usize, seed: u64, skill: Skill) -> (f32, f32) {
        let reads = skill != Skill::Blind;
        let b = &BOSSES[i];
        let level = b.level + 3;
        let gear = match level {
            0..=14 => [
                "w_bat",
                "helm_basic",
                "jacket_basic",
                "pants_basic",
                "boots_basic",
            ],
            15..=26 => [
                "w_handaxe",
                "helm_police",
                "jacket_police",
                "pants_police",
                "boots_police",
            ],
            27..=39 => [
                "w_katana",
                "helm_military",
                "jacket_military",
                "pants_military",
                "boots_military",
            ],
            _ => [
                "w_katana",
                "helm_titan",
                "jacket_titan",
                "pants_titan",
                "boots_titan",
            ],
        };
        let own = (level as usize / 2).min(15) as u16;
        let mut p = crate::Progress {
            level,
            tree: (28..28 + own).chain(55..55 + own).collect(),
            ..Default::default()
        };
        [
            p.eq.weapon,
            p.eq.helmet,
            p.eq.jacket,
            p.eq.pants,
            p.eq.boots,
        ] = gear.map(String::from);
        let mut g = Game::new(seed, p, 1);
        let (x, y) = world::landmark(b.place).pos();
        (g.player.x, g.player.y) = (x + m(4.0), y);
        g.player.hp = g.progress.max_hp();
        g.spawn_boss_at(i, x, y, b.level);
        if skill == Skill::Ready {
            for (id, n) in [("medkit", 8), ("potion_heal", 2)] {
                g.progress.inv.add(data::item_index(id).unwrap(), n);
            }
        }
        let (mut t, mut left) = (0.0, 1.0);
        while t < 400.0 {
            // önce oyuncu: ölünce patron da çekilir, yenilmiş sayılmasın
            if g.player.dead {
                return (t, left);
            }
            let Some(z) = g
                .zombies
                .iter()
                .find(|z| z.lord > 0 && z.state != ZState::Dead)
            else {
                return (t, 0.0);
            };
            left = z.hp / z.max_hp;
            let (px, py) = (g.player.x, g.player.y);
            let (dx, dy) = (z.x - px, z.y - py);
            let d = dx.hyp(dy).max(1.0);
            let (mut flee, mut late) = (false, false);
            let mut go = if d > 100.0 {
                (dx / d, dy / d)
            } else {
                (0.0, 0.0)
            };
            if skill == Skill::Ready {
                if let Some(a) = g.areas.iter().find(|a| {
                    matches!(
                        a.kind,
                        AreaKind::Fire | AreaKind::ToxicPuddle | AreaKind::Ice
                    ) && (px - a.x).hyp(py - a.y) < a.r + 10.0
                }) {
                    let (ox, oy) = (px - a.x, py - a.y);
                    let l = ox.hyp(oy).max(1.0);
                    go = (ox / l, oy / l);
                }
                for (id, below) in [("potion_heal", 0.8), ("medkit", 0.6)] {
                    if g.player.hp < g.progress.max_hp() * below
                        && g.item_cd(id).is_some_and(|c| c.0 <= 0.0)
                    {
                        let item = data::item_index(id).unwrap() as u16;
                        if let Some(s) = g
                            .progress
                            .inv
                            .slots
                            .iter()
                            .position(|s| s.is_some_and(|s| s.item as usize == item as usize))
                        {
                            let _ = g.use_slot(s);
                        }
                    }
                }
            }
            // oyuncu işareti çeyrek saniye sonra fark eder
            if let Some(k) = g
                .marks
                .iter()
                .filter(|k| reads && k.t > 0.25 && k.covers(px, py))
                .min_by(|a, b| (a.wait - a.t).total_cmp(&(b.wait - b.t)))
            {
                (flee, late) = (true, k.wait - k.t < 0.3);
                go = match k.shape {
                    Shape::Lane => {
                        let side = ((py - k.y) * k.a.cos() - (px - k.x) * k.a.sin()).signum();
                        (-k.a.sin() * side, k.a.cos() * side)
                    }
                    Shape::Ring => (-dx / d, -dy / d),
                    Shape::Circle => {
                        let (ox, oy) = (px - k.x, py - k.y);
                        let l = ox.hyp(oy);
                        if l > 1.0 {
                            (ox / l, oy / l)
                        } else {
                            (-dx / d, -dy / d)
                        }
                    }
                };
            }
            g.step(
                1.0 / 30.0,
                crate::game::Input {
                    move_x: go.0,
                    move_y: go.1,
                    atk_x: dx / d,
                    atk_y: dy / d,
                    attacking: d < 160.0 && !flee,
                    ..Default::default()
                },
            );
            g.pending_scene = None;
            // koşarak yetişemezse takla atar
            if late {
                let _ = g.start_roll();
            }
            t += 1.0 / 30.0;
        }
        (t, left)
    }

    #[test]
    fn bosses_reward_reading_the_ground() {
        for (i, b) in BOSSES[..LORDS].iter().enumerate() {
            // altı dövüşün ortalaması: kaç saniye ayakta, patrona ne kaldı
            let mean = |skill| {
                (0..6)
                    .map(|k| duel(i, k, skill))
                    .fold((0.0, 0.0), |a, r| (a.0 + r.0 / 6.0, a.1 + r.1 / 6.0))
            };
            let (blind, sharp) = (mean(Skill::Blind), mean(Skill::Reads));
            assert!(
                blind.1 > 0.1,
                "{}: işaretlere hiç bakmayan da yeniyor {blind:?}",
                b.id
            );
            assert!(
                sharp.0 > blind.0 * 1.15,
                "{}: yeri okumak işe yaramıyor {blind:?} {sharp:?}",
                b.id
            );
            assert!(
                sharp.0 > 24.0 && sharp.1 < 0.7,
                "{}: ilaçsız, yeteneksiz bile bu kadar çabuk bitmemeli {sharp:?}",
                b.id
            );
        }
    }

    /// Seviyesine uygun donanımlı, çantasında ilacı olan ve yere bakan oyuncu her patronu yenebilir
    #[test]
    fn a_prepared_player_beats_every_boss() {
        let mut weak = Vec::new();
        for (i, b) in BOSSES[..LORDS].iter().enumerate() {
            let runs: Vec<(f32, f32)> = (0..12).map(|k| duel(i, k, Skill::Ready)).collect();
            let won = runs.iter().filter(|r| r.1 <= 0.0).count();
            let line = format!(
                "SV {} {won}/12 {:?}",
                b.id,
                runs.iter()
                    .map(|r| (r.0 as i32, (r.1 * 100.0) as i32))
                    .collect::<Vec<_>>()
            );
            println!("{line}");
            if won < 9 {
                weak.push(line);
            }
        }
        assert!(weak.is_empty(), "{weak:#?}");
    }

    /// Patron her aşamada bütün hareketlerini oynar; ölünce görev olayı ve ganimet gelir
    #[test]
    fn every_boss_can_be_fought_to_the_end() {
        for i in 0..LORDS {
            let mut g = Game::new(11, crate::Progress::default(), 1);
            let (x, y) = world::landmark(BOSSES[i].place).pos();
            (g.player.x, g.player.y) = (x + m(3.0), y);
            g.spawn_boss(i);
            g.pending_scene = None;
            let mut seen = 0;
            for phase in 0..3 {
                for _ in 0..(20 * 14) {
                    g.player.hp = 1e6;
                    g.update_bosses(0.05);
                    seen = seen.max(g.marks.len());
                    for k in &g.marks {
                        assert!(k.wait >= 0.6, "{}: işaret çok kısa", BOSSES[i].id);
                    }
                }
                let zi = g
                    .zombies
                    .iter()
                    .position(|z| z.lord > 0)
                    .expect("patron kayboldu");
                let cut = g.zombies[zi].max_hp * 0.35;
                g.zombies[zi].hidden = 0.0;
                g.zombies[zi].guard_t = 0.0;
                g.hurt_zombie(zi, cut, false, 0.0, 0.0, false, true);
                let _ = phase;
            }
            assert!(seen > 0);
            assert!(
                g.progress.bosses.iter().any(|(id, _)| id == BOSSES[i].id),
                "{} ölmedi",
                BOSSES[i].id
            );
            assert!(g.marks.is_empty());
        }
    }
}
