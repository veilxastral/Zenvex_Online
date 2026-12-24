//! Araçlar: binme/inme, sürüş, yakıt, çarpışma, zombilere çarpma.
#[allow(unused_imports)]
use crate::Hyp;
use crate::data::{self, VEHICLES, ZOMBIES};
use crate::game::*;
use std::f32::consts::{PI, TAU};

impl Game {
    pub fn nearest_vehicle(&self, max_d: f32) -> Option<usize> {
        let (px, py) = (self.player.x, self.player.y);
        let mut best: Option<(usize, f32)> = None;
        for (i, v) in self.vehicles.iter().enumerate() {
            if v.wrecked || v.driver {
                continue;
            }
            let d = (v.x - px).hyp(v.y - py) - VEHICLES[v.kind].radius;
            if d < max_d && best.is_none_or(|(_, bd)| d < bd) {
                best = Some((i, d));
            }
        }
        best.map(|(i, _)| i)
    }

    pub fn toggle_vehicle(&mut self) -> Result<String, String> {
        if self.player.dead {
            return Err("Ölüyken olmaz".into());
        }
        if let Some(i) = self.player.vehicle {
            let v = &mut self.vehicles[i];
            v.driver = false;
            v.speed = 0.0;
            let side = v.angle + PI / 2.0;
            let r = VEHICLES[v.kind].radius + 30.0;
            let (mut x, mut y) = (v.x + side.sin() * r, v.y + side.cos() * r);
            self.world.resolve(
                &mut x,
                &mut y,
                14.0,
                self.progress.level >= crate::progress::CITY_LEVEL,
                &mut self.scratch,
            );
            self.player.x = x;
            self.player.y = y;
            self.player.vehicle = None;
            self.player.anim = A_IDLE;
            self.events.push(Event::ExitVehicle);
            return Ok("Araçtan indin".into());
        }
        let Some(i) = self.nearest_vehicle(70.0) else {
            return Err("Yakında araç yok".into());
        };
        let v = &mut self.vehicles[i];
        v.driver = true;
        self.player.vehicle = Some(i);
        self.player.atk_active = false;
        let name = VEHICLES[v.kind].name;
        self.events.push(Event::EnterVehicle { v: v.kind as u8 });
        self.story_event(crate::story::Ev::Ping("drive"));
        Ok(format!("{name} sürüyorsun"))
    }

    pub fn update_vehicle_drive(&mut self, dt: f32, input: Input) {
        let Some(vi) = self.player.vehicle else {
            return;
        };
        self.player.anim = A_RIDE;
        self.player.anim_t += dt;
        let gate_open = self.progress.level >= crate::progress::CITY_LEVEL;
        let def = &VEHICLES[self.vehicles[vi].kind];
        // aşınma: sürücü koltuğundayken (dursa da) her 30/60 sn'de azami canın %1'i; birikim kayıtta (in-bin sıfırlamaz)
        let slot = if self.vehicles[vi].owned { data::veh_slot(self.vehicles[vi].kind) } else { None };
        if let Some(s) = slot {
            let w = &mut self.progress.veh_wear[s];
            *w += dt;
            while *w >= data::VEH_WEAR_S[s] {
                *w -= data::VEH_WEAR_S[s];
                self.vehicles[vi].hp -= def.hp * 0.01;
            }
        }
        let mlen = input.move_x.hyp(input.move_y).min(1.0);
        {
            let v = &mut self.vehicles[vi];
            let has_fuel = !def.fuel || v.fuel > 0.0;
            if mlen > 0.1 && has_fuel {
                let target = input.move_x.atan2(input.move_y);
                let mut da = (target - v.angle) % TAU;
                if da > PI {
                    da -= TAU;
                }
                if da < -PI {
                    da += TAU;
                }
                // V20: yumuşak direksiyon: azami dönüş hızı aynı, ama hedefe yaklaştıkça orantılı yavaşlar (sabit hızla
                // dönüp hedefte aniden durmuyor; joystick titremesinde gövde sağa sola sekmiyor)
                let turn = 3.2 * dt * (0.4 + 0.6 * (v.speed / m(def.speed_m)).min(1.0));
                let ease = da * (1.0 - (-9.0 * dt).exp());
                v.angle += if da.abs() < 0.02 { da } else { ease.clamp(-turn, turn) };
                // açı sınırsız büyümesin (çizimde yön basamakları için −π..π)
                v.angle = (v.angle + PI).rem_euclid(TAU) - PI;
                let tgt_speed = m(def.speed_m) * mlen * if da.abs() > 1.6 { 0.3 } else { 1.0 };
                v.speed += (tgt_speed - v.speed) * (1.0 - (-2.2 * dt).exp());
            } else {
                v.speed *= (1.0 - 1.8 * dt).max(0.0);
            }
            if def.fuel && v.speed > 1.0 {
                v.fuel = (v.fuel - v.speed / crate::data::PX_PER_M * dt * 0.06).max(0.0);
            }
        }
        // yakıt bittiyse çantadaki benzini kullan
        if def.fuel && self.vehicles[vi].fuel <= 0.0 && self.progress.inv.remove_id("fuel", 1) {
            self.vehicles[vi].fuel = 50.0;
            self.msg("Benzin dolduruldu (+50)");
        }
        let v = &self.vehicles[vi];
        let (dx, dy) = (v.angle.sin(), v.angle.cos());
        let (mut x, mut y) = (v.x + dx * v.speed * dt, v.y + dy * v.speed * dt);
        let r = def.radius * 0.7;
        let (ox, oy) = (v.x, v.y);
        let hit = self
            .world
            .resolve_move(ox, oy, &mut x, &mut y, r, gate_open, &mut self.scratch);
        let speed = v.speed;
        if hit && speed > m(3.0) {
            let dmg = speed / crate::data::PX_PER_M * 2.0;
            self.vehicles[vi].hp -= dmg;
            self.vehicles[vi].speed *= 0.3;
            self.events.push(Event::CarHit { x, y });
        }
        // zombilere çarp
        let mut hits = Vec::new();
        for (zi, z) in self.zombies.iter().enumerate() {
            if z.state == ZState::Dead {
                continue;
            }
            if (z.x - x).hyp(z.y - y) < r + ZOMBIES[z.kind as usize].radius && speed > m(2.0) {
                hits.push(zi);
            }
        }
        for zi in hits {
            let dmg = speed / crate::data::PX_PER_M * 7.0;
            self.hurt_zombie(zi, dmg, false, dx, dy, true, true);
            self.vehicles[vi].speed *= 0.85;
            self.vehicles[vi].hp -= 3.0;
            self.events.push(Event::CarHit { x, y });
        }
        let v = &mut self.vehicles[vi];
        v.x = x;
        v.y = y;
        self.player.x = x;
        self.player.y = y;
        self.player.dir = dir_from_vec(dx, dy);
        if let Some(s) = slot {
            self.progress.veh_hp[s] = v.hp.max(0.0);
        }
        if v.hp <= 0.0 {
            v.wrecked = true;
            v.driver = false;
            let (vx, vy) = (v.x, v.y);
            self.player.vehicle = None;
            self.explode(vx, vy, m(3.0), 40.0);
            self.damage_player(20.0);
            if let Some(s) = slot {
                // patlayan kendi aracın: yeniden çağırma beklemesi (oyun süresi; çıkıp girmek kısaltmaz)
                self.progress.veh_hp[s] = 0.0;
                self.progress.veh_wear[s] = 0.0;
                self.progress.veh_ready[s] = self.progress.play_time + data::VEH_RECALL_S[s];
                self.msg(format!("Araç patladı! {} sn sonra yeniden çağırabilirsin", data::VEH_RECALL_S[s] as i64));
            } else {
                self.msg("Araç patladı!");
            }
        }
        // yerdeki eşyaları araçla da topla
        let _ = data::ITEMS.len();
    }

    /// Araç eşyasının türü (1 motosiklet, 2 araba)
    pub fn veh_kind_of(id: &str) -> Option<usize> {
        match id {
            "veh_moto" => Some(1),
            "veh_car" => Some(2),
            _ => None,
        }
    }

    /// V20 araç yuvası: çantadaki araba/motosiklet yuvaya takılır (yuvadaki varsa çantadaki yerine geçer)
    pub fn veh_equip(&mut self, slot: usize) -> Result<String, String> {
        let s = self.progress.inv.slots.get(slot).copied().flatten().ok_or("Boş yuva")?;
        let d = &data::ITEMS[s.item as usize];
        Self::veh_kind_of(d.id).ok_or("Araç yuvasına yalnız araba ya da motosiklet takılır")?;
        let prev = std::mem::replace(&mut self.progress.veh_eq, d.id.to_string());
        self.progress.inv.slots[slot] = data::item_index(&prev).map(|i| crate::inventory::Slot::new(i as u16, 1));
        Ok(format!("{} araç yuvasına takıldı", d.name))
    }

    /// Yuvadaki aracı çantaya geri al
    pub fn veh_unequip(&mut self) -> Result<String, String> {
        let id = self.progress.veh_eq.clone();
        let i = data::item_index(&id).ok_or("Araç yuvası boş")?;
        if !self.progress.inv.can_fit(i, 1) {
            return Err("Çanta dolu".into());
        }
        self.progress.inv.add(i, 1);
        self.progress.veh_eq.clear();
        Ok("Araç çantaya alındı".into())
    }

    /// Çantanın yanındaki araç tuşu: araçtaysan iner; değilse yuvadaki aracı yanına getirip biner (patladıysa bekleme
    /// süresini söyler)
    pub fn veh_ride(&mut self) -> Result<String, String> {
        if self.player.vehicle.is_some() {
            return self.toggle_vehicle();
        }
        let kind = Self::veh_kind_of(&self.progress.veh_eq).ok_or("Önce çantadan bir aracı araç yuvasına sürükle")?;
        let (px, py) = (self.player.x, self.player.y);
        let near = |g: &Game| g.vehicles.iter().position(|v| v.owned && !v.wrecked && !v.driver && v.kind == kind && (v.x - px).hyp(v.y - py) < 260.0);
        if near(self).is_none() {
            self.summon_vehicle(kind)?;
        }
        let i = near(self).ok_or("Araç yanına gelemedi")?;
        // araç oyuncunun yanına yanaşır (en yakın araç seçimi 70 px içinde)
        let (mut x, mut y) = (px, py);
        self.world.resolve(&mut x, &mut y, 40.0, self.progress.level >= crate::progress::CITY_LEVEL, &mut self.scratch);
        self.vehicles[i].x = x;
        self.vehicles[i].y = y;
        self.vehicles[i].speed = 0.0;
        self.toggle_vehicle()
    }

    /// Araç türünün canı (%) ve patladıysa kalan bekleme (sn)
    pub fn veh_status(&self, kind: usize) -> (i32, f64) {
        let Some(s) = data::veh_slot(kind) else { return (0, 0.0) };
        let max = VEHICLES[kind].hp;
        let live = self.vehicles.iter().find(|v| v.owned && v.kind == kind && !v.wrecked).map(|v| v.hp);
        let hp = (live.unwrap_or(self.progress.veh_hp[s]) / max * 100.0).clamp(0.0, 100.0).round() as i32;
        let left = (self.progress.veh_ready[s] - self.progress.play_time).max(0.0);
        (if left > 0.0 { 0 } else { hp.max(if self.progress.veh_hp[s] <= 0.0 { 100 } else { 0 }) }, left)
    }

    /// Araç yuvası ve tuşu için durum: takılı araç, canı (%), patladıysa kalan bekleme, araçta mı
    pub fn veh_json(&self) -> serde_json::Value {
        let id = self.progress.veh_eq.as_str();
        let (hp, cd) = Self::veh_kind_of(id).map_or((0, 0.0), |k| self.veh_status(k));
        serde_json::json!({ "id": id, "hp": hp, "cd": cd.ceil() as i64, "cdmax": data::VEH_RECALL_S[1],
                            "riding": self.player.vehicle.is_some() })
    }

    pub fn vehicle_dir(angle: f32) -> u8 {
        dir_from_vec(angle.sin(), angle.cos())
    }
}

#[cfg(test)]
mod tests {
    #[allow(unused_imports)]
    use crate::Hyp;
    use crate::data::{VEHICLES, VEH_RECALL_S};
    use crate::game::{Game, Input};
    use crate::Progress;

    fn game() -> Game {
        let mut p = Progress::default();
        p.level = 20;
        let mut g = Game::new(3, p, 0);
        g.player.combat_t = 99.0;
        g
    }

    /// V20 araç yuvası: çantadan takılır, tuşla binilip inilir; patlayınca 60 sn sonra yeniden binilir; geri alınır
    #[test]
    fn vehicle_slot_ride_and_recall() {
        use crate::data::ITEMS;
        let mut g = game();
        g.progress.inv.add_id("veh_moto", 1);
        let s = g.progress.inv.slots.iter().position(|s| s.is_some_and(|s| ITEMS[s.item as usize].id == "veh_moto")).unwrap();
        assert!(g.veh_ride().is_err(), "yuva boşken binilmez");
        g.veh_equip(s).unwrap();
        assert_eq!(g.progress.veh_eq, "veh_moto");
        assert_eq!(g.progress.inv.count_id("veh_moto"), 0);
        g.veh_ride().unwrap();
        assert!(g.player.vehicle.is_some(), "tuşla binilmeli");
        assert_eq!(g.veh_json()["riding"], true);
        g.veh_ride().unwrap();
        assert!(g.player.vehicle.is_none(), "tekrar basınca inilmeli");
        // patlat: 60 sn beklemeden binilmez, sonra binilir
        g.veh_ride().unwrap();
        g.player.god = true;
        g.vehicles[0].hp = -1.0;
        drive(&mut g, 0.05);
        assert!(g.player.vehicle.is_none());
        let e = g.veh_ride().unwrap_err();
        assert!(e.contains("sn sonra"), "{e}");
        assert!(g.veh_json()["cd"].as_i64().unwrap() > 50);
        g.progress.play_time += VEH_RECALL_S[0];
        g.veh_ride().unwrap();
        assert!(g.player.vehicle.is_some());
        g.veh_ride().unwrap();
        g.veh_unequip().unwrap();
        assert_eq!(g.progress.inv.count_id("veh_moto"), 1);
        assert!(g.progress.veh_eq.is_empty());
    }

    fn drive(g: &mut Game, secs: f32) {
        let n = (secs / 0.05) as usize;
        for _ in 0..n {
            g.progress.play_time += 0.05;
            g.update_vehicle_drive(0.05, Input::default());
        }
    }

    /// Araba 500, motor 200 can; sürerken aşınma: araba 60 sn'de %1, motor 30 sn'de %1; in-bin birikimi sıfırlamaz
    #[test]
    fn wear_while_driving_survives_dismount() {
        let mut g = game();
        assert_eq!(VEHICLES[2].hp, 500.0);
        assert_eq!(VEHICLES[1].hp, 200.0);
        g.summon_vehicle(2).unwrap();
        g.player.x = g.vehicles[0].x;
        g.player.y = g.vehicles[0].y;
        g.toggle_vehicle().unwrap();
        drive(&mut g, 45.0);
        g.toggle_vehicle().unwrap(); // in
        g.toggle_vehicle().unwrap(); // bin
        drive(&mut g, 16.0);
        assert!((g.vehicles[0].hp - 495.0).abs() < 0.01, "61 sn sürüşte %1 aşınma: {}", g.vehicles[0].hp);
        assert!((g.progress.veh_hp[1] - 495.0).abs() < 0.01);
        // motor: 30 sn'de %1 (2 can)
        let mut g = game();
        g.summon_vehicle(1).unwrap();
        g.player.x = g.vehicles[0].x;
        g.player.y = g.vehicles[0].y;
        g.toggle_vehicle().unwrap();
        drive(&mut g, 61.0);
        assert!((g.vehicles[0].hp - 196.0).abs() < 0.01, "{}", g.vehicles[0].hp);
    }

    /// Tür değiştirmek ya da oyundan çıkıp girmek (kayıt + yeni oyun) canı yenilemez
    #[test]
    fn hp_is_saved_per_vehicle() {
        let mut g = game();
        g.summon_vehicle(2).unwrap();
        g.player.x = g.vehicles[0].x;
        g.player.y = g.vehicles[0].y;
        g.toggle_vehicle().unwrap();
        g.vehicles[0].hp = 300.0;
        drive(&mut g, 0.1);
        g.toggle_vehicle().unwrap();
        g.summon_vehicle(1).unwrap();
        assert_eq!(g.vehicles[0].hp, 200.0);
        g.summon_vehicle(2).unwrap();
        assert!((g.vehicles[0].hp - 300.0).abs() < 0.01, "tür değiştirince can yenilendi: {}", g.vehicles[0].hp);
        // çık-gir: kayıttan yeni oyun
        let save = serde_json::to_string(&g.progress).unwrap();
        let p: Progress = serde_json::from_str(&save).unwrap();
        let mut g2 = Game::new(3, p, 0);
        g2.player.combat_t = 99.0;
        g2.summon_vehicle(2).unwrap();
        assert!((g2.vehicles[0].hp - 300.0).abs() < 0.01, "{}", g2.vehicles[0].hp);
    }

    /// Patlayınca araba 60, motor 30 sn (oyun süresi) çağrılamaz; sonra tam canla gelir; araçtayken hasarı araç alır
    #[test]
    fn explosion_starts_recall_cooldown() {
        let mut g = game();
        g.summon_vehicle(2).unwrap();
        g.player.x = g.vehicles[0].x;
        g.player.y = g.vehicles[0].y;
        g.toggle_vehicle().unwrap();
        // savaş bölgesinde gelen hasar araca gider
        let (x, y) = (g.player.x, g.player.y);
        if !g.world.zone(x, y).safe() {
            let hp0 = g.player.hp;
            g.damage_player(50.0);
            assert_eq!(g.player.hp, hp0, "araba hasarın hepsini almalı");
        }
        g.vehicles[0].hp = 1.0;
        g.player.god = true;
        drive(&mut g, 0.1);
        g.vehicles[0].hp = -1.0;
        drive(&mut g, 0.05);
        assert!(g.player.vehicle.is_none());
        assert_eq!(g.progress.veh_hp[1], 0.0);
        let e = g.summon_vehicle(2).unwrap_err();
        assert!(e.contains("sn sonra"), "{e}");
        // çıkıp girmek beklemeyi kısaltmaz (oyun süresi kayıtta)
        let p: Progress = serde_json::from_str(&serde_json::to_string(&g.progress).unwrap()).unwrap();
        let mut g = Game::new(3, p, 0);
        g.player.combat_t = 99.0;
        assert!(g.summon_vehicle(2).is_err());
        g.progress.play_time += VEH_RECALL_S[1];
        g.summon_vehicle(2).unwrap();
        assert_eq!(g.vehicles[0].hp, 500.0);
    }
}

pub mod caravan {
    //! V12.2 Gezgin Tüccar Marco: sabit tezgâh yok; her bölgede kendi kamyonetiyle dolaşır. Her 20 dakikada (sunucu saatiyle,
    //! herkeste aynı) bölgenin karakollarından birine gelir, park eder, satış yapar, süre bitince gider. Her gelişinde
    //! malları baştan seçilir: listedeki her eşyanın bir "gelme olasılığı" vardır (dükkânda yazar); aynı dilimde aynı bölgede
    //! herkes aynı malları görür. Bir oyuncu bir gelişte her maldan stok kadar alabilir.
    #[allow(unused_imports)]
    use crate::Hyp;
    use crate::areas::{self, AREAS};
    use crate::data::{self, ITEMS};
    use crate::game::Game;
    use crate::rng::Rng;
    use crate::world::{self, TILE};
    use serde_json::{json, Value};

    /// Bir geliş süresi (sn)
    pub const SLOT: f64 = 1200.0;
    /// Gelirken ve giderken sürüş süresi (sn)
    pub const DRIVE: f32 = 12.0;
    /// Kamyonetin geldiği yol uzunluğu (dünya pikseli)
    const ROAD: f32 = 22.0 * TILE;
    /// Araç türü (data::VEHICLES: suv)
    pub const TRUCK: usize = 3;

    /// Getirebileceği mallar: (eşya, gelme olasılığı %, fiyat, gereken seviye, en çok stok)
    pub const POOL: &[(&str, u32, u32, u32, u32)] = &[
        ("bandage", 90, 15, 1, 10),
        ("food", 80, 10, 1, 10),
        ("energy", 60, 20, 1, 6),
        ("cloth", 50, 6, 1, 20),
        ("rope", 50, 8, 1, 10),
        ("medkit", 45, 65, 5, 4),
        ("potion_heal", 40, 85, 3, 3),
        ("fuel", 40, 25, 8, 6),
        ("antidote", 35, 40, 6, 3),
        ("workbench", 30, 120, 1, 1),
        ("potion_speed", 25, 130, 6, 2),
        ("w_knife", 20, 130, 1, 1),
        ("chest_wood", 20, 150, 5, 1),
        ("potion_power", 15, 190, 12, 2),
        // başka bölgelerin malzemeleri (bölgeler arası ticaret)
        ("resin", 30, 12, 1, 8),
        ("charcoal", 20, 30, 10, 5),
        ("dried_hide", 20, 35, 10, 5),
        ("swamp_moss", 20, 35, 15, 5),
        ("electronics", 15, 45, 10, 3),
        ("gear", 15, 40, 10, 3),
        ("toxic", 15, 40, 15, 3),
        ("battery", 12, 45, 10, 2),
        ("scorpion_venom", 10, 80, 20, 2),
        ("bog_iron", 10, 80, 20, 2),
        ("ice_shard", 8, 90, 25, 2),
        ("powder_pouch", 8, 95, 20, 2),
        ("dark_crystal", 5, 120, 30, 1),
        ("circuit_board", 4, 160, 30, 1),
        ("w_katana", 4, 1900, 10, 1),
        ("gold_watch", 3, 300, 20, 1),
        ("titan_shard", 1, 600, 40, 1),
    ];

    /// Bir bölgedeki kervan: duraklar (park yeri, geliş yönü)
    pub struct Caravan {
        pub area: usize,
        pub stops: Vec<((f32, f32), (f32, f32))>,
        /// şu anki konum, yön (açı) ve hız
        pub x: f32,
        pub y: f32,
        pub angle: f32,
        pub speed: f32,
        pub parked: bool,
        /// Npc listesindeki tüccarın sırası
        pub npc: usize,
    }

    /// Bölgelerin durakları: kamp ve şehir pazarı, Cephe karargâhı ve bölgelerin güvenli karakolları
    fn stop_points(w: &world::World, area: usize) -> Vec<(f32, f32)> {
        let mut v: Vec<(f32, f32)> = w.merchants.iter().copied().filter(|&(x, y)| areas::area_at(x, y) == area).collect();
        for l in world::LANDMARKS.iter().filter(|l| l.safe) {
            let (x, y) = (l.tx * TILE, (l.ty + 3.0) * TILE);
            if areas::area_at(x, y) == area && !v.iter().any(|&(a, b)| (a - x).hyp(b - y) < 20.0 * TILE) {
                v.push((x, y));
            }
        }
        if v.is_empty() {
            v.push(areas::hub(area));
        }
        v
    }

    impl Caravan {
        /// Bölgenin kervanını kurar: her durakta kamyonet için boş yer ve önü açık bir geliş yönü aranır.
        pub fn build(w: &world::World, area: usize, npc: usize) -> Caravan {
            let mut scratch = Vec::new();
            let stops = stop_points(w, area)
                .into_iter()
                .map(|(sx, sy)| {
                    // park yeri: tüccarın yanında, katı nesnelerin dışında
                    let (mut px, mut py) = (sx + 2.6 * TILE, sy + 0.5 * TILE);
                    w.resolve(&mut px, &mut py, 40.0, true, &mut scratch);
                    // geliş yönü: 8 yönden yolu en açık olan
                    let mut best = (0, (px - ROAD, py));
                    for k in 0..8 {
                        let a = k as f32 * std::f32::consts::TAU / 8.0;
                        let (dx, dy) = (a.cos(), a.sin());
                        let clear = (1..=22).take_while(|s| {
                            let d = *s as f32 * TILE;
                            let (qx, qy) = (px + dx * d, py + dy * d);
                            areas::area_at(qx, qy) == area && !w.blocked(qx, qy, 30.0, &mut scratch)
                        }).count();
                        if clear > best.0 {
                            best = (clear, (px + dx * ROAD, py + dy * ROAD));
                        }
                    }
                    ((px, py), best.1)
                })
                .collect();
            Caravan { area, stops, x: 0.0, y: 0.0, angle: 0.0, speed: 0.0, parked: false, npc }
        }
    }

    impl Game {
        /// Kervan saati (sn): sunucu saati geldiyse o (herkeste aynı), yoksa oyun süresi
        fn caravan_clock(&self) -> f64 {
            if self.base_clock > 0.0 { self.base_clock / 1000.0 } else { self.time as f64 }
        }

        pub fn caravan_slot(&self) -> i64 {
            (self.caravan_clock() / SLOT) as i64
        }

        /// Kervanın bu dilimdeki park yeri
        pub fn caravan_park(&self, c: &Caravan) -> (f32, f32) {
            c.stops[Self::caravan_stop(self.caravan_slot(), c.area, c.stops.len())].0
        }

        /// Bu dilimde kervanın durağı
        fn caravan_stop(slot: i64, area: usize, n: usize) -> usize {
            let mut r = Rng::new((slot as u64).wrapping_mul(0x9E37_79B9) ^ (area as u64 * 7919) ^ 0xCA2A_7A11);
            r.below(n.max(1) as u32) as usize
        }

        /// Kamyoneti ve tüccarı zamana göre yerleştirir (gelir, park eder, gider).
        pub(crate) fn update_caravans(&mut self) {
            let clock = self.caravan_clock();
            let slot = (clock / SLOT) as i64;
            let t = (clock - slot as f64 * SLOT) as f32;
            for c in self.caravans.iter_mut() {
                let (park, from) = c.stops[Self::caravan_stop(slot, c.area, c.stops.len())];
                let (u, coming) = if t < DRIVE {
                    (t / DRIVE, true)
                } else if t > SLOT as f32 - DRIVE {
                    ((SLOT as f32 - t) / DRIVE, false)
                } else {
                    (1.0, true)
                };
                // yumuşak kalkış/duruş
                let e = u * u * (3.0 - 2.0 * u);
                c.x = from.0 + (park.0 - from.0) * e;
                c.y = from.1 + (park.1 - from.1) * e;
                let (dx, dy) = if coming { (park.0 - from.0, park.1 - from.1) } else { (from.0 - park.0, from.1 - park.1) };
                c.angle = dx.atan2(dy);
                c.parked = u >= 1.0;
                c.speed = if c.parked { 0.0 } else { ROAD / DRIVE };
                // tüccar park edince kamyonetin solunda iner; yoldayken görünmez
                if let Some(n) = self.npcs.get_mut(c.npc) {
                    if c.parked {
                        n.x = park.0 - 2.6 * TILE;
                        n.y = park.1 - 0.5 * TILE;
                    } else {
                        n.x = -10_000.0;
                        n.y = -10_000.0;
                    }
                }
            }
        }

        /// Bu dilimde bu bölgenin malları: (havuz sırası, stok)
        pub fn caravan_stock(slot: i64, area: usize) -> Vec<(usize, u32)> {
            let mut r = Rng::new((slot as u64).wrapping_mul(0x2545_F491) ^ (area as u64 * 104_729) ^ 0x5707_C0DE);
            POOL.iter()
                .enumerate()
                .filter_map(|(i, &(_, chance, _, _, max))| {
                    let roll = r.below(100);
                    let n = 1 + r.below(max.max(1));
                    (roll < chance).then_some((i, n))
                })
                .collect()
        }

        /// Oyuncunun yanındaki (park etmiş) kervan
        pub fn near_caravan(&self) -> Option<usize> {
            let (px, py) = (self.player.x, self.player.y);
            self.caravans.iter().position(|c| {
                c.parked && self.npcs.get(c.npc).is_some_and(|n| (n.x - px).hyp(n.y - py) < crate::ui::TALK_NEAR || (c.x - px).hyp(c.y - py) < 180.0)
            })
        }

        fn caravan_bought(&self, slot: i64, area: usize, item: usize) -> u32 {
            self.progress.caravan_bought.iter().filter(|b| b.0 == slot && b.1 as usize == area && b.2 as usize == item).map(|b| b.3).sum()
        }

        /// Dükkân: bu gelişin malları (gelme olasılığı, stok, fiyat), getirmedikleri ve bir sonraki gelişe kalan süre
        pub fn caravan_json(&self) -> Value {
            let slot = self.caravan_slot();
            let area = areas::area_at(self.player.x, self.player.y);
            let stock = Self::caravan_stock(slot, area);
            let left_s = (SLOT - (self.caravan_clock() - slot as f64 * SLOT)) as f32;
            let lv = self.progress.level;
            let mut buy = Vec::new();
            for &(i, n) in &stock {
                let (id, chance, price, req, _) = POOL[i];
                let price = self.buy_price(price);
                let left = n.saturating_sub(self.caravan_bought(slot, area, i));
                buy.push(json!({ "i": i, "item": crate::ui::item_json(id), "price": price, "req": req, "locked": lv < req,
                    "afford": self.progress.gold >= price, "chance": chance, "left": left }));
            }
            let missing: Vec<Value> = POOL
                .iter()
                .enumerate()
                .filter(|(i, _)| !stock.iter().any(|s| s.0 == *i))
                .map(|(_, &(id, chance, _, _, _))| json!({ "item": crate::ui::item_json(id), "chance": chance }))
                .collect();
            let where_: Vec<Value> = self
                .caravans
                .iter()
                .map(|c| json!({ "area": AREAS[c.area].name, "here": c.area == area, "parked": c.parked }))
                .collect();
            json!({ "buy": buy, "missing": missing, "next": left_s, "slot": slot, "area": AREAS.get(area).map(|a| a.name), "caravans": where_ })
        }

        /// Kervandan satın alma (havuz sırası `i`, adet `n`)
        pub fn caravan_buy(&mut self, i: usize, n: u32) -> Result<String, String> {
            if self.near_caravan().is_none() {
                return Err("Tüccar Marco'nun kamyonetinin yanına git".into());
            }
            let slot = self.caravan_slot();
            let area = areas::area_at(self.player.x, self.player.y);
            let &(_, n_stock) = Self::caravan_stock(slot, area).iter().find(|s| s.0 == i).ok_or("Tüccar bu sefer bunu getirmedi")?;
            let (id, _, price, req, _) = POOL[i];
            if self.progress.level < req {
                return Err(format!("Seviye {req} gerekli"));
            }
            let item = data::item_index(id).ok_or("Ürün hatalı")?;
            let left = n_stock.saturating_sub(self.caravan_bought(slot, area, i));
            if left == 0 {
                return Err("Bu maldan stok kalmadı; bir sonraki gelişi bekle".into());
            }
            let n = n.clamp(1, left).min(if ITEMS[item].stack == 1 { 1 } else { left });
            let cost = self.buy_price(price) * n;
            if self.progress.gold < cost {
                return Err(format!("{cost} altın gerekli"));
            }
            if !self.progress.inv.can_fit(item, n) {
                return Err("Çantanda yer yok".into());
            }
            self.progress.gold -= cost;
            self.progress.inv.add(item, n);
            self.progress.caravan_bought.retain(|b| b.0 == slot);
            self.progress.caravan_bought.push((slot, area as u8, i as u16, n));
            Ok(format!("{n}× {} alındı (-{cost} altın)", ITEMS[item].name))
        }
    }

    #[cfg(test)]
    mod tests {
        #[allow(unused_imports)]
        use crate::Hyp;
        use super::*;
        use crate::Progress;

        #[test]
        fn caravan_stock_is_deterministic_and_varies() {
            let a = Game::caravan_stock(1000, 0);
            assert_eq!(a, Game::caravan_stock(1000, 0), "aynı dilimde herkes aynı malı görür");
            let differs = (1001..1010).any(|s| Game::caravan_stock(s, 0) != a);
            assert!(differs, "her gelişte mallar değişmeli");
            for (i, _) in &a {
                assert!(data::item_in_game(POOL[*i].0), "{}", POOL[*i].0);
            }
            for p in POOL {
                assert!(data::item_index(p.0).is_some(), "{}", p.0);
            }
        }

        #[test]
        fn caravan_parks_at_a_stop_and_sells() {
            let mut g = Game::new(7, Progress::default(), 0);
            assert!(g.caravans.len() >= 6, "her bölgede kervan");
            // dilimin ortası: park etmiş
            g.base_clock = (SLOT * 5000.0 + SLOT / 2.0) * 1000.0;
            g.update_caravans();
            let c = &g.caravans[0];
            assert!(c.parked);
            let n = &g.npcs[c.npc];
            assert_eq!(n.kind, crate::story::N_MERCHANT);
            assert_eq!(areas::area_at(n.x, n.y), c.area);
            // yanına git ve al
            g.player.x = n.x;
            g.player.y = n.y + 60.0;
            g.progress.gold = 100_000;
            g.progress.relayout_inv();
            let stock = Game::caravan_stock(g.caravan_slot(), areas::area_at(g.player.x, g.player.y));
            let &(i, _) = stock.iter().find(|(i, _)| POOL[*i].3 <= g.progress.level).expect("satılık mal");
            assert!(g.caravan_buy(i, 1).is_ok());
            // dilim başı: yolda, satış yok
            g.base_clock = (SLOT * 5001.0 + 2.0) * 1000.0;
            g.update_caravans();
            assert!(!g.caravans[0].parked);
            assert!(g.caravan_buy(i, 1).is_err());
        }
    }
}

pub mod chests {
    //! Sandıklar: kişisel üsse kurulan kalıcı depolar (kayıtta konum + içerik).
    #[allow(unused_imports)]
    use crate::Hyp;
    use crate::data::{ItemKind, ITEMS};
    use crate::game::Game;
    use crate::inventory::{self, Slot, POCKETS};
    use crate::progress::Progress;
    use serde::{Deserialize, Serialize};
    use serde_json::{json, Value};

    /// Sandığa erişim mesafesi (px)
    pub const CHEST_NEAR: f32 = 130.0;
    /// İki sandık arası en az mesafe (px)
    const CHEST_GAP: f32 = 70.0;
    pub const MAX_CHESTS: usize = 12;

    #[derive(Clone, Debug, Default, Serialize, Deserialize)]
    #[serde(default)]
    pub struct Chest {
        /// sandık eşyasının dizini (chest_wood / chest_iron / chest_military)
        pub item: u16,
        pub x: f32,
        pub y: f32,
        pub slots: Vec<Option<Slot>>,
    }

    impl Chest {
        pub fn cap(&self) -> usize {
            ITEMS.get(self.item as usize).map_or(16, |d| d.armor as usize)
        }
        pub fn used(&self) -> usize {
            self.slots.iter().filter(|s| s.is_some()).count()
        }
    }

    impl Progress {
        /// Envanterdeki sandık eşyasını (x, y) konumuna kurar. (Üs kontrolü Game::place_chest'te.)
        pub fn place_chest(&mut self, slot: usize, x: f32, y: f32) -> Result<usize, &'static str> {
            let s = self.inv.slots.get(slot).copied().flatten().ok_or("Boş slot")?;
            if ITEMS[s.item as usize].kind != ItemKind::Chest {
                return Err("Bu eşya sandık değil");
            }
            if self.chests.len() >= MAX_CHESTS {
                return Err("Üssüne en fazla 12 sandık kurabilirsin");
            }
            if self.chests.iter().any(|c| (c.x - x).hyp(c.y - y) < CHEST_GAP) {
                return Err("Burada başka bir sandık var");
            }
            self.inv.take_n(slot, Some(1));
            let mut c = Chest { item: s.item, x, y, slots: Vec::new() };
            c.slots = vec![None; c.cap()];
            self.chests.push(c);
            Ok(self.chests.len() - 1)
        }

        /// Boş sandığı söküp çantaya geri alır.
        pub fn pickup_chest(&mut self, i: usize) -> Result<&'static str, &'static str> {
            let c = self.chests.get(i).ok_or("Sandık yok")?;
            if c.used() > 0 {
                return Err("Önce sandığı boşalt");
            }
            if !self.inv.can_fit(c.item as usize, 1) {
                return Err("Çantada yer yok");
            }
            let c = self.chests.remove(i);
            self.inv.add(c.item as usize, 1);
            Ok(ITEMS[c.item as usize].name)
        }

        /// Çanta slotundan sandığa koyar (n = None → tamamı). Konan miktarı döndürür.
        pub fn chest_put(&mut self, i: usize, slot: usize, n: Option<u32>) -> Result<u32, &'static str> {
            let c = self.chests.get_mut(i).ok_or("Sandık yok")?;
            let s = self.inv.slots.get(slot).copied().flatten().ok_or("Boş slot")?;
            let want = n.unwrap_or(s.count as u32).clamp(1, s.count as u32);
            let left = inventory::put_slot(&mut c.slots, Slot { count: want as u16, ..s });
            let put = want - left;
            if put == 0 {
                return Err("Sandık dolu");
            }
            self.inv.take_n(slot, Some(put));
            Ok(put)
        }

        /// Sandık slotundan çantaya alır (n = None → tamamı). Alınan miktarı döndürür.
        pub fn chest_take(&mut self, i: usize, cslot: usize, n: Option<u32>) -> Result<u32, &'static str> {
            let c = self.chests.get(i).ok_or("Sandık yok")?;
            let s = c.slots.get(cslot).copied().flatten().ok_or("Boş slot")?;
            let want = n.unwrap_or(s.count as u32).clamp(1, s.count as u32);
            let left = self.inv.put(Slot { count: want as u16, ..s });
            let took = want - left;
            if took == 0 {
                return Err("Çantada yer yok");
            }
            inventory::take_from(&mut self.chests[i].slots, cslot, Some(took));
            Ok(took)
        }

        /// Hepsini koy (ceplere dokunmaz) / hepsini al. Taşınan yığın sayısını döndürür.
        pub fn chest_all(&mut self, i: usize, put: bool) -> Result<usize, &'static str> {
            if i >= self.chests.len() {
                return Err("Sandık yok");
            }
            let mut moved = 0;
            if put {
                for slot in POCKETS..self.inv.slots.len() {
                    if self.inv.slots[slot].is_some() && self.chest_put(i, slot, None).is_ok() {
                        moved += 1;
                    }
                }
            } else {
                for cs in 0..self.chests[i].slots.len() {
                    if self.chests[i].slots[cs].is_some() && self.chest_take(i, cs, None).is_ok() {
                        moved += 1;
                    }
                }
            }
            if moved == 0 {
                return Err(if put { "Konacak eşya yok ya da sandık dolu" } else { "Alınacak eşya yok ya da çanta dolu" });
            }
            Ok(moved)
        }

        /// Sandık içinde sürükle-bırak (yer değiştir / birleştir).
        pub fn chest_move(&mut self, i: usize, from: usize, to: usize) -> Result<(), &'static str> {
            let c = self.chests.get_mut(i).ok_or("Sandık yok")?;
            let n = c.slots.len();
            if from >= n || to >= n {
                return Err("Geçersiz slot");
            }
            let a = c.slots[from].ok_or("Boş slot")?;
            match c.slots[to] {
                Some(b) if b.item == a.item => {
                    let stack = ITEMS[a.item as usize].stack.max(1);
                    let put = stack.saturating_sub(b.count).min(a.count);
                    c.slots[to] = Some(Slot { count: b.count + put, ..b });
                    c.slots[from] = if a.count > put { Some(Slot { count: a.count - put, ..a }) } else { None };
                }
                _ => c.slots.swap(from, to),
            }
            Ok(())
        }
    }

    fn slots_json(slots: &[Option<Slot>]) -> Vec<Value> {
        slots
            .iter()
            .map(|s| match s {
                Some(s) => {
                    let d = &ITEMS[s.item as usize];
                    let mut v = json!({ "i": s.item, "id": d.id, "name": d.name, "kind": d.kind, "rarity": d.rarity as u8, "desc": d.desc,
                            "armor": d.armor, "bonus": d.bonus, "value": d.value, "count": s.count });
                    if crate::inventory::durable(s.item as usize) {
                        v["dur"] = json!((s.dur as f32 / 10.0).round() as i32);
                    }
                    v
                }
                None => Value::Null,
            })
            .collect()
    }

    impl Game {
        /// En yakın erişilebilir sandık
        pub fn near_chest(&self) -> Option<usize> {
            let (px, py) = (self.player.x, self.player.y);
            self.progress
                .chests
                .iter()
                .enumerate()
                .map(|(i, c)| (i, (c.x - px).hyp(c.y - py)))
                .filter(|&(_, d)| d < CHEST_NEAR)
                .min_by(|a, b| a.1.total_cmp(&b.1))
                .map(|(i, _)| i)
        }

        /// Sandığı oyuncunun önüne kurar (yalnız kişisel üste).
        pub fn place_chest(&mut self, slot: usize) -> Result<String, String> {
            if !self.at_home() {
                return Err("Sandığı yalnız kişisel üssüne kurabilirsin (Büyücü seni oraya ışınlar)".into());
            }
            let (x, y) = (self.player.x, self.player.y + 40.0);
            let i = self.progress.place_chest(slot, x, y)?;
            Ok(format!("{} kuruldu", ITEMS[self.progress.chests[i].item as usize].name))
        }

        fn chest_reach(&self, i: usize) -> Result<(), String> {
            let c = self.progress.chests.get(i).ok_or("Sandık yok")?;
            if (c.x - self.player.x).hyp(c.y - self.player.y) > CHEST_NEAR * 1.5 {
                return Err("Sandığa çok uzaksın".into());
            }
            Ok(())
        }

        /// Sandık komutları (Interface.rs command() buraya yönlendirir); bilinmeyen komutta None.
        pub fn chest_command(&mut self, cmd: &str, v: &Value) -> Option<Result<String, String>> {
            let int = |k: &str| v[k].as_u64().unwrap_or(0) as usize;
            let n = v["n"].as_u64().map(|n| n as u32);
            let ci = int("chest");
            let r = match cmd {
                "place_chest" => self.place_chest(int("slot")),
                "pickup_chest" => self.chest_reach(ci).and_then(|_| {
                    self.progress.pickup_chest(ci).map(|n| format!("{n} çantaya alındı")).map_err(String::from)
                }),
                "chest_put" => self.chest_reach(ci).and_then(|_| self.progress.chest_put(ci, int("slot"), n).map(|_| String::new()).map_err(String::from)),
                "chest_take" => self.chest_reach(ci).and_then(|_| self.progress.chest_take(ci, int("cslot"), n).map(|_| String::new()).map_err(String::from)),
                "chest_all" => self.chest_reach(ci).and_then(|_| {
                    let put = v["put"].as_bool().unwrap_or(true);
                    self.progress
                        .chest_all(ci, put)
                        .map(|k| format!("{k} yığın {}", if put { "sandığa kondu" } else { "çantaya alındı" }))
                        .map_err(String::from)
                }),
                "chest_move" => self.chest_reach(ci).and_then(|_| self.progress.chest_move(ci, int("from"), int("to")).map(|_| String::new()).map_err(String::from)),
                _ => return None,
            };
            if r.is_ok() && matches!(cmd, "chest_put" | "chest_take" | "chest_all") {
                self.play_pose(crate::game::A_OPEN, 0.7);
            }
            Some(r)
        }

        /// "chests": kurulu sandıklar (çizim) + yakındaki; "chest:i": tek sandığın içeriği
        pub fn chests_json(&self, kind: &str) -> Option<Value> {
            if kind == "chests" {
                let list: Vec<Value> = self
                    .progress
                    .chests
                    .iter()
                    .enumerate()
                    .map(|(i, c)| json!({ "i": i, "id": ITEMS[c.item as usize].id, "x": c.x, "y": c.y, "used": c.used(), "cap": c.cap() }))
                    .collect();
                return Some(json!({ "list": list, "near": self.near_chest().map_or(-1, |i| i as i64), "home": self.at_home() }));
            }
            let i: usize = kind.strip_prefix("chest:")?.parse().ok()?;
            let c = self.progress.chests.get(i)?;
            let d = &ITEMS[c.item as usize];
            Some(json!({ "i": i, "id": d.id, "name": d.name, "cap": c.cap(), "used": c.used(), "slots": slots_json(&c.slots) }))
        }
    }

    #[cfg(test)]
    mod tests {
        #[allow(unused_imports)]
        use crate::Hyp;
        use super::*;
        use crate::data;

        fn with_chest(p: &mut Progress, id: &str) -> usize {
            p.inv.add_id(id, 1);
            let slot = p.inv.slots.iter().position(|s| s.is_some_and(|s| ITEMS[s.item as usize].id == id)).unwrap();
            p.place_chest(slot, 100.0, 100.0).unwrap()
        }

        #[test]
        fn chest_place_transfer_pickup() {
            let mut p = Progress::default();
            let ci = with_chest(&mut p, "chest_wood");
            assert_eq!(p.chests[ci].cap(), 16);
            assert_eq!(p.inv.count_id("chest_wood"), 0);
            // aynı yere ikinci sandık kurulamaz
            p.inv.add_id("chest_iron", 1);
            let s2 = p.inv.slots.iter().position(|s| s.is_some_and(|s| ITEMS[s.item as usize].id == "chest_iron")).unwrap();
            assert!(p.place_chest(s2, 110.0, 100.0).is_err());
            // kısmi koy, tamamını al
            p.inv.add_id("wood", 30);
            let w = p.inv.slots.iter().position(|s| s.is_some_and(|s| ITEMS[s.item as usize].id == "wood")).unwrap();
            assert_eq!(p.chest_put(ci, w, Some(12)).unwrap(), 12);
            assert_eq!(p.inv.count_id("wood"), 18);
            assert!(p.pickup_chest(ci).is_err()); // dolu sandık sökülmez
            let cs = p.chests[ci].slots.iter().position(|s| s.is_some()).unwrap();
            assert_eq!(p.chest_take(ci, cs, None).unwrap(), 12);
            assert_eq!(p.inv.count_id("wood"), 30);
            // hepsini koy: cepler kalır
            p.inv.add_id("potion_heal", 2);
            let pot = p.inv.slots.iter().position(|s| s.is_some_and(|s| ITEMS[s.item as usize].id == "potion_heal")).unwrap();
            p.inv.move_slot(pot, 0).unwrap();
            p.chest_all(ci, true).unwrap();
            assert_eq!(p.inv.count_id("potion_heal"), 2);
            assert_eq!(p.inv.count_id("wood"), 0);
            assert!(p.chests[ci].used() > 0);
            p.chest_all(ci, false).unwrap();
            assert_eq!(p.chests[ci].used(), 0);
            assert_eq!(p.pickup_chest(ci).unwrap(), "Ahşap Sandık");
            assert!(p.chests.is_empty());
            assert_eq!(p.inv.count_id("chest_wood"), 1);
            // kayıttan geri yükleme
            let ci = with_chest(&mut p, "chest_military");
            let s = serde_json::to_string(&p).unwrap();
            let q: Progress = serde_json::from_str(&s).unwrap();
            assert_eq!(q.chests[ci].cap(), 32);
            assert_eq!(q.chests[ci].x, 100.0);
            let _ = data::item_index("wood");
        }

        #[test]
        fn chest_needs_home() {
            let mut g = Game::new(7, Progress::default(), 0);
            g.progress.inv.add_id("chest_wood", 1);
            let slot = g.progress.inv.slots.iter().position(|s| s.is_some_and(|s| ITEMS[s.item as usize].id == "chest_wood")).unwrap();
            // kampta (üs dışında) kurulamaz
            if !g.at_home() {
                assert!(g.place_chest(slot).is_err());
                assert_eq!(g.progress.inv.count_id("chest_wood"), 1);
            }
            assert!(g.chests_json("chests").is_some());
            assert!(g.chests_json("chest:0").is_none());
        }
    }
}
