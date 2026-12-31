//! Savaş: yakın dövüş, ateşli silahlar, mermiler, patlamalar, zombi hasarı, ganimet.
use crate::data::{self, QuestKind, Style, WeaponClass, ZKind, ZOMBIES};
use crate::game::*;
use crate::world::{Kind, Zone};
#[allow(unused_imports)]
use crate::Hyp;

/// Projectile::hit içindeki anahtarlar: zombi sırası olduğu gibi, asker ve oyuncu kendi aralığında
const SOLDIER_KEY: usize = 1 << 20;
const PLAYER_KEY: usize = 1 << 21;

impl Game {
    /// PvP açık mı: devlet üssü çevresi ya da yüksek seviyeli bölge (Donmuş Liman, Cephe Hattı); güvenli bölgede asla.
    pub fn pvp_at(&self, x: f32, y: f32) -> bool {
        let z = self.world.zone(x, y);
        if z.safe() {
            return false;
        }
        if matches!(z, Zone::Military | Zone::Harbor | Zone::Front) {
            return true;
        }
        let r = (crate::bases::BASE_HALF + 6.0) * crate::world::TILE;
        crate::bases::base_defs().iter().any(|b| {
            let (bx, by) = b.pos();
            (bx - x).abs() < r && (by - y).abs() < r
        })
    }

    /// Yakın dövüş vuruşu düşman oyunculara: olay olarak istemciye gider (hasar hedefin cihazında uygulanır).
    fn melee_players(&mut self, base: f32, range: f32, arc: f32) -> bool {
        let (px, py, pdir) = (self.player.x, self.player.y, self.player.dir);
        if !self.pvp_at(px, py) {
            return false;
        }
        let (fx, fy) = dir_vec(pdir);
        let mut hit = false;
        for k in 0..self.remotes.len() {
            if !self.remote_hostile.get(k).copied().unwrap_or(false) {
                continue;
            }
            let r = &self.remotes[k];
            if r.vehicle >= 1.0 {
                continue;
            }
            let (rx, ry) = (r.x, r.y);
            let (dx, dy) = (rx - px, ry - py);
            let d = dx.hyp(dy);
            if d > range + 18.0 || !self.pvp_at(rx, ry) {
                continue;
            }
            let ang = ((dx * fx + dy * fy) / d.max(1e-3)).clamp(-1.0, 1.0).acos();
            if d > 20.0 && ang > arc {
                continue;
            }
            let crit = self.roll_crit();
            let mut v = base * self.rng.range(0.9, 1.1);
            if crit {
                v *= 1.75 + self.progress.bonus().crit_dmg;
            }
            // oyuncular arası hasar zombilere göre düşük (zırhı hedef cihaz uygular)
            v *= 0.6;
            self.events.push(Event::PvpHit {
                k: k as u32,
                v,
                crit,
            });
            self.events.push(Event::Damage {
                x: rx,
                y: ry - 110.0,
                v: v.round() as i32,
                crit,
            });
            hit = true;
        }
        hit
    }

    /// Mermi (x, y) noktasında düşman askere ya da oyuncuya değdi mi: değdiyse hasarı işler ve o hedefin anahtarını verir
    /// (delici mermi aynı hedefe ikinci kez vurmasın). Eskiden mermiler yalnız zombileri vuruyor, asker ve oyuncudan geçiyordu.
    fn bullet_target(
        &mut self,
        x: f32,
        y: f32,
        dmg: f32,
        done: &[usize],
        blast: bool,
    ) -> Option<usize> {
        for si in 0..self.soldiers.len() {
            let s = &self.soldiers[si];
            let key = SOLDIER_KEY + si;
            if s.dead_t > 0.0
                || done.contains(&key)
                || (s.x - x).hyp(s.y - y) >= 32.0
                || !self.base_hostile_to_me(s.base as usize)
            {
                continue;
            }
            if !blast {
                self.hurt_soldier(si, dmg, true);
            }
            return Some(key);
        }
        for k in 0..self.remotes.len() {
            let key = PLAYER_KEY + k;
            if done.contains(&key)
                || (self.remotes[k].x - x).hyp(self.remotes[k].y - y) >= 28.0
                || !self.can_hit_player(k)
            {
                continue;
            }
            if !blast {
                self.shot_player(k, dmg);
            }
            return Some(key);
        }
        None
    }

    /// Uzak oyuncu vurulabilir mi: düşman, araçta değil ve ikimiz de PvP bölgesindeyiz
    fn can_hit_player(&self, k: usize) -> bool {
        let r = &self.remotes[k];
        self.remote_hostile.get(k).copied().unwrap_or(false)
            && r.vehicle < 1.0
            && self.pvp_at(r.x, r.y)
            && self.pvp_at(self.player.x, self.player.y)
    }

    /// Ateşli silahla oyuncu vuruşu: uzaktan vurmak avantajlı olduğu için yakın dövüşten (0.6) düşük oran
    fn shot_player(&mut self, k: usize, dmg: f32) {
        let (x, y) = (self.remotes[k].x, self.remotes[k].y);
        let v = (dmg * 0.4).min(400.0);
        self.events.push(Event::PvpHit {
            k: k as u32,
            v,
            crit: false,
        });
        self.events.push(Event::Damage {
            x,
            y: y - 110.0,
            v: v.round() as i32,
            crit: false,
        });
        self.player.combat_t = 0.0;
    }

    /// Oyuncunun roketi: patlama zombilerin yanında düşman askerleri ve oyuncuları da vurur
    fn rocket_blast(&mut self, x: f32, y: f32, r: f32, dmg: f32) {
        self.explode(x, y, r, dmg);
        for si in 0..self.soldiers.len() {
            let s = &self.soldiers[si];
            let d = (s.x - x).hyp(s.y - y);
            if s.dead_t <= 0.0 && d < r && self.base_hostile_to_me(s.base as usize) {
                self.hurt_soldier(si, dmg * (1.0 - d / r * 0.6), true);
            }
        }
        for k in 0..self.remotes.len() {
            let d = (self.remotes[k].x - x).hyp(self.remotes[k].y - y);
            if d < r && self.can_hit_player(k) {
                self.shot_player(k, dmg * (1.0 - d / r * 0.6));
            }
        }
    }

    /// Uzak oyuncunun vuruşu (ağdan): yalnız ikimiz de PvP bölgesindeysek; bir vuruşta en fazla 400.
    pub fn pvp_damage(&mut self, v: f32) -> bool {
        if self.player.dead || !self.pvp_at(self.player.x, self.player.y) {
            return false;
        }
        self.pvp_hit_t = 6.0;
        self.player.combat_t = 0.0;
        self.damage_player(v.clamp(0.0, 400.0));
        true
    }

    /// Önündeki yayda zombilere, yoksa ağaç/kaya/sandığa vurur.
    pub fn melee_hit(&mut self, base: f32, range: f32, arc: f32, stun: f32) {
        let (px, py, pdir) = (self.player.x, self.player.y, self.player.dir);
        let (fx, fy) = dir_vec(pdir);
        let mult = self.damage_mult();
        let mut hit_any = false;
        let style = data::style(self.weapon());
        let heavy = stun >= 1.0;
        let fighting = self.player.combat_t < 3.0;
        let mut struck = 0u32;
        for i in 0..self.zombies.len() {
            let z = &self.zombies[i];
            if z.state == ZState::Dead {
                continue;
            }
            let (dx, dy) = (z.x - px, z.y - py);
            let d = dx.hyp(dy);
            let zr = body_radius(z);
            if d > range + zr {
                continue;
            }
            let ang = ((dx * fx + dy * fy) / d.max(1e-3)).clamp(-1.0, 1.0).acos();
            if d > 20.0 && ang > arc {
                continue;
            }
            hit_any = true;
            let crit = self.roll_crit();
            let mut dmg = base * mult * self.rng.range(0.9, 1.1);
            if crit {
                dmg *= 1.75 + self.progress.bonus().crit_dmg;
            }
            // silahın kimliği
            struck += 1;
            let back = {
                let (zx, zy) = dir_vec(self.zombies[i].dir);
                zx * fx + zy * fy > 0.5
            };
            match style {
                Style::Blade if back => dmg *= 1.5,
                Style::Axe => {
                    if self.zombies[i].guard_t > 0.0 {
                        self.zombies[i].guard_t = 0.0;
                    }
                    if self.zombies[i].kind == ZKind::Tank {
                        dmg *= 1.25;
                    }
                }
                Style::Blunt => dmg *= 1.0 + 0.15 * (struck - 1).min(4) as f32,
                _ => {}
            }
            if self.player.one_hit {
                dmg = 1e6;
            }
            let st = self.rng.chance(stun.max(self.progress.stun_chance()));
            self.hurt_zombie(i, dmg, crit, fx, fy, st, true);
            if heavy {
                self.slam_into_tree(i, dmg, fx, fy);
            }
            let ls =
                self.progress.bonus().lifesteal + if self.player.oath_t > 0.0 { 0.15 } else { 0.0 };
            if ls > 0.0 && dmg < 1e5 {
                let max_hp = self.progress.max_hp();
                // silah seviyeyle sertleşir, can o kadar büyümez: çalınan can silahın çıplak gücüne göredir
                self.player.hp = (self.player.hp + dmg / self.progress.might() * ls).min(max_hp);
            }
        }
        // devlet üssü askerleri (düşmansa)
        let sdmg =
            base * mult * self.rng.range(0.9, 1.1) * if self.player.one_hit { 1e4 } else { 1.0 };
        hit_any |= self.melee_soldiers(sdmg, range, arc);
        // PvP: üslerde ve yüksek seviyeli bölgelerde düşman oyunculara (klan arkadaşı hariç)
        hit_any |= self.melee_players(base * mult / self.progress.might(), range, arc);
        // savaşın ortasında savuruş ağaçlara da değer: güçlü kahraman onları biçer ya da parçalar
        let felled = (hit_any || fighting || heavy)
            && self.strike_trees(base * mult, range, arc, style, heavy);
        if hit_any {
            // silah her isabetli savuruşta binde 1 aşınır (1000 savuruş)
            self.wear_eq("weapon", 1);
            if matches!(self.player.anim, A_CHOP | A_MINE) {
                self.player.anim = A_MELEE;
            }
            self.player.combat_t = 0.0;
            self.events.push(Event::Hit {
                x: px + fx * 30.0,
                y: py + fy * 30.0 - 60.0,
                kind: 0,
            });
            return;
        }
        if felled {
            return;
        }
        // V21: zombi yakında olsa da (savuruş zombiye değmediyse) ağaç/kaya vuruşu çalışır
        // statik hedef
        self.world.query(
            px - 120.0,
            py - 120.0,
            px + 120.0,
            py + 120.0,
            &mut self.scratch,
        );
        let mut best: Option<(usize, f32)> = None;
        for &i in &self.scratch {
            let s = &self.world.statics[i as usize];
            if s.broken || !matches!(s.kind, Kind::Tree | Kind::Rock | Kind::Crate) {
                continue;
            }
            let (dx, dy) = (s.x - px, s.y - py);
            let d = dx.hyp(dy);
            let sr = match s.shape {
                crate::world::Shape::Circle(r) => r,
                _ => 20.0,
            };
            if d > range + sr {
                continue;
            }
            let ang = ((dx * fx + dy * fy) / d.max(1e-3)).clamp(-1.0, 1.0).acos();
            if d > 24.0 && ang > arc + 0.25 {
                continue;
            }
            if best.is_none_or(|(_, bd)| d < bd) {
                best = Some((i as usize, d));
            }
        }
        if let Some((i, _)) = best {
            // elde tutulan balta ağaca, kazma kayaya kendi pozuyla iner (odun kesme / kaya kırma döngüsü); başka silahla
            // olağan savuruş. Yumrukla vururken tempo düşer: ağaç yirmi yumrukta devrilir, alet her zaman daha hızlıdır.
            let kind = self.world.statics[i].kind;
            if matches!(self.player.anim, A_MELEE | A_CHOP | A_MINE) {
                self.player.anim = match kind {
                    Kind::Tree if self.progress.tool_tier("t_axe_") > 0.0 => A_CHOP,
                    Kind::Rock if self.progress.tool_tier("t_pick_") > 0.0 => A_MINE,
                    _ => A_MELEE,
                };
            } else if self.player.anim == A_PUNCH && matches!(kind, Kind::Tree | Kind::Rock) {
                self.player.punch_wood_t = 0.8;
            }
            let dmg = if self.player.one_hit {
                1e6
            } else {
                base * mult
            };
            self.hit_static(i, dmg);
            // elde alet varsa ağaç/kaya vuruşunda binde 2 aşınır (taş baltayla ~50 ağaç)
            if self.progress.eq.weapon.starts_with("t_") {
                self.wear_eq("weapon", 2);
            }
        } else if matches!(self.player.anim, A_CHOP | A_MINE) {
            // ağaç devrildi / kaya kırıldı: boşa kesme pozunda kalınmaz
            self.player.anim = A_MELEE;
        }
    }

    /// Kuşanılan eşyayı aşındırır; kırıldıysa oyuncuya söyler (kırık eşya onarılana dek etkisiz)
    pub fn wear_eq(&mut self, key: &str, amount: u16) {
        if self.progress.eq.wear(key, amount) {
            let name = self
                .progress
                .eq
                .get(key)
                .and_then(|id| crate::data::item_index(id))
                .map_or("Eşya", |i| crate::data::ITEMS[i].name);
            self.warn(format!(
                "{name} kırıldı! Güvenli bölgede ya da Tamirci Viktor'da onar"
            ));
        }
    }

    pub fn hit_static(&mut self, i: usize, dmg: f32) {
        // V11: ağaç ve kaya 500 can; vuruş gücü silaha değil alete bağlı (yumruk 25, taş alet 50, demir 100)
        let tool = match self.world.statics[i].kind {
            Kind::Tree => Some(self.progress.tool_power("t_axe_")),
            Kind::Rock => Some(self.progress.tool_power("t_pick_")),
            _ => None,
        };
        let s = &mut self.world.statics[i];
        let dmg = if self.player.one_hit {
            dmg
        } else {
            tool.unwrap_or(dmg)
        };
        s.hp -= dmg;
        s.shake = 0.3;
        let (sx, sy, kind) = (s.x, s.y, s.kind);
        self.events.push(Event::Hit {
            x: sx,
            y: sy - 40.0,
            kind: match kind {
                Kind::Tree => 1,
                Kind::Rock => 2,
                _ => 3,
            },
        });
        self.events.push(Event::Damage {
            x: sx,
            y: sy - 120.0,
            v: dmg.min(9999.0) as i32,
            crit: false,
        });
        if s.hp <= 0.0 {
            let d = if self.player.x <= sx { 1.0 } else { -1.0 };
            self.break_static(i, Fell::Axe, d, 40.0 * self.progress.might());
        }
    }

    /// Ağaca savaşta inen gücün payı (500 can üstünden): 10. seviyeye dek ağaç yalnız sarsılır, 36'da tek vuruşta gider
    fn tree_force(&self) -> f32 {
        let k = (self.progress.level as f32 - 10.0) / 26.0;
        crate::world::TREE_HP * k.clamp(0.0, 1.0) * if self.player.rage_t > 0.0 { 1.5 } else { 1.0 }
    }

    /// Savuruşun yayındaki ağaçlar: ağır vuruş üçüne, sıradan vuruş ikisine değer. En az biri zarar gördüyse doğru
    fn strike_trees(&mut self, dmg: f32, range: f32, arc: f32, style: Style, heavy: bool) -> bool {
        let force = self.tree_force() * if heavy { 2.0 } else { 1.0 };
        let how = if matches!(style, Style::Blade | Style::Axe) {
            Fell::Cut
        } else {
            Fell::Shatter
        };
        let (px, py) = (self.player.x, self.player.y);
        let (fx, fy) = dir_vec(self.player.dir);
        self.world.query(
            px - range - 80.0,
            py - range - 80.0,
            px + range + 80.0,
            py + range + 80.0,
            &mut self.scratch,
        );
        let mut near: Vec<(usize, f32)> = self
            .scratch
            .iter()
            .filter_map(|&i| {
                let s = &self.world.statics[i as usize];
                let (dx, dy) = (s.x - px, s.y - py);
                let d = dx.hyp(dy);
                let ang = ((dx * fx + dy * fy) / d.max(1e-3)).clamp(-1.0, 1.0).acos();
                (s.kind == Kind::Tree && !s.broken && d < range + 26.0 && ang < arc + 0.2)
                    .then_some((i as usize, d))
            })
            .collect();
        near.sort_by(|a, b| a.1.total_cmp(&b.1));
        near.truncate(if heavy { 3 } else { 2 });
        for &(i, _) in &near {
            self.strike_tree(
                i,
                force,
                how,
                if fx.abs() > 0.3 {
                    fx.signum()
                } else if i % 2 == 0 {
                    1.0
                } else {
                    -1.0
                },
                dmg,
            );
        }
        force > 0.0 && !near.is_empty()
    }

    fn strike_tree(&mut self, i: usize, force: f32, how: Fell, d: f32, dmg: f32) {
        let s = &mut self.world.statics[i];
        s.shake = 0.3;
        s.hp -= force;
        let (x, y, gone) = (s.x, s.y, s.hp <= 0.0);
        self.events.push(Event::TreeHit { x, y, d, how });
        if gone {
            self.break_static(i, how, d, dmg * 1.5);
        }
    }

    /// Ağır vuruşla savrulan düşman arkasındaki ağaca çarpar: hem o hem ağaç zarar görür
    fn slam_into_tree(&mut self, i: usize, dmg: f32, fx: f32, fy: f32) {
        let (x, y) = (self.zombies[i].x + fx * 60.0, self.zombies[i].y + fy * 60.0);
        self.world
            .query(x - 70.0, y - 70.0, x + 70.0, y + 70.0, &mut self.scratch);
        let tree = self.scratch.iter().map(|&k| k as usize).find(|&k| {
            let s = &self.world.statics[k];
            s.kind == Kind::Tree && !s.broken && (s.x - x).hyp(s.y - y) < 58.0
        });
        if let Some(k) = tree {
            self.hurt_zombie(i, dmg * 0.4, false, 0.0, 0.0, true, true);
            self.strike_tree(
                k,
                self.tree_force(),
                Fell::Shatter,
                if fx >= 0.0 { 1.0 } else { -1.0 },
                dmg,
            );
        }
    }

    /// Devrilen gövdeler yere varınca altındaki düşmanları ezer
    pub fn update_falling(&mut self, dt: f32) {
        for f in self.falling.iter_mut() {
            f.t -= dt;
        }
        let (down, up): (Vec<Falling>, Vec<Falling>) = std::mem::take(&mut self.falling)
            .into_iter()
            .partition(|f| f.t <= 0.0);
        self.falling = up;
        for f in down {
            self.events.push(Event::TreeLand {
                x: f.x + f.d * 130.0,
                y: f.y,
            });
            for i in 0..self.zombies.len() {
                let z = &self.zombies[i];
                let along = (z.x - f.x) * f.d;
                if z.state != ZState::Dead
                    && (10.0..250.0).contains(&along)
                    && (z.y - f.y).abs() < 58.0
                {
                    self.hurt_zombie(i, f.dmg, false, 0.0, 0.3, true, true);
                }
            }
        }
    }

    /// Ağaç, kaya ya da sandık gider; ganimetini bırakır. `crush`: devrilen gövdenin altında kalana hasar
    fn break_static(&mut self, i: usize, how: Fell, d: f32, crush: f32) {
        let gather = self.progress.gather_mult();
        let s = &mut self.world.statics[i];
        let (sx, sy, kind) = (s.x, s.y, s.kind);
        let name = crate::world::STATIC_NAMES[s.sprite as usize];
        let sprite = s.sprite;
        s.broken = true;
        s.respawn = match kind {
            Kind::Tree => 120.0,
            Kind::Rock => 150.0,
            _ => 180.0,
        };
        let zone = self.world.zone(sx, sy);
        match kind {
            Kind::Tree => {
                self.progress.trees += 1;
                self.events.push(Event::TreeFall {
                    x: sx,
                    y: sy,
                    i: i as u32,
                    s: sprite,
                    d,
                    how,
                });
                if how != Fell::Shatter {
                    self.falling.push(Falling {
                        x: sx,
                        y: sy,
                        d,
                        t: FALL_TIME,
                        dmg: crush,
                    });
                }
                // savaşta giden ağaçtan az odun kalır
                let wood = if how == Fell::Axe {
                    3 + self.rng.below(4)
                } else {
                    1 + self.rng.below(2)
                };
                let wood = (wood as f32 * gather).round() as u32;
                self.spawn_drop_id("wood", wood, sx, sy);
                if name.starts_with("pine") {
                    let rv = self.rng.below(3);
                    self.spawn_drop_id("resin", 1 + rv, sx, sy);
                }
                self.give_xp(sx, sy, 10);
                self.story_event(crate::story::Ev::Chop);
                let done = self.progress.quest_event(QuestKind::Chop, 1);
                self.quests_done(done);
            }
            Kind::Rock => {
                let n = ((3 + self.rng.below(3)) as f32 * gather).round() as u32;
                self.spawn_drop_id("stone", n, sx, sy);
                if self.rng.chance(0.25) {
                    self.spawn_drop_id("scrap", 1, sx, sy);
                }
                self.give_xp(sx, sy, 8);
                self.story_event(crate::story::Ev::Mine);
                let done = self.progress.quest_event(QuestKind::Mine, 1);
                self.quests_done(done);
            }
            Kind::Crate => {
                self.progress.crates += 1;
                self.events.push(Event::Crate { x: sx, y: sy });
                let mil = name == "chest_mil";
                self.crate_loot(sx, sy, zone, mil);
                self.give_xp(sx, sy, 12);
                let done = self.progress.quest_event(QuestKind::Crate, 1);
                self.quests_done(done);
            }
            _ => {}
        }
    }

    /// Sandık: temel malzemeler + bulunduğu bölgenin özel malzemesi + ara sıra şifa/iksir (V12.1).
    fn crate_loot(&mut self, x: f32, y: f32, zone: Zone, mil: bool) {
        let mult = zone.loot_mult() * (1.0 + self.progress.luck()) * if mil { 1.5 } else { 1.0 };
        let gather = self.progress.gather_mult();
        let common: &[(&str, u32)] = &[
            ("cloth", 3),
            ("scrap", 3),
            ("leather", 2),
            ("bone", 2),
            ("bandage", 1),
            ("food", 1),
        ];
        for _ in 0..(2 + self.rng.below(2)) {
            let (id, n) = common[self.rng.below(common.len() as u32) as usize];
            let c = ((1 + self.rng.below(n)) as f32 * gather).round() as u32;
            self.spawn_drop_id(id, c.max(1), x, y);
        }
        // bölge malzemesi: her sandıkta 1, askerî sandıkta 2
        for _ in 0..if mil { 2 } else { 1 } {
            if let Some(id) = self.region_pick(zone) {
                let c = ((1 + self.rng.below(2)) as f32 * gather).round() as u32;
                self.spawn_drop_id(id, c.max(1), x, y);
            }
        }
        let rare: &[(&str, f32)] = &[
            ("energy", 0.2),
            ("medkit", 0.1),
            ("potion_heal", 0.08),
            ("potion_speed", 0.05),
            ("w_knife", 0.03),
            ("w_katana", 0.004),
        ];
        let low = zone.level_range().1 < 15;
        for &(id, p) in rare {
            // başlangıç bölgesinde epik/efsanevi eşya çıkmaz
            if low && data::item(id).rarity >= data::Rarity::Epic {
                continue;
            }
            if self.rng.chance(p * mult) {
                self.spawn_drop_id(id, 1, x, y);
            }
        }
    }

    /// Bölgenin özel malzemelerinden ağırlıklı biri (bölgede yoksa None)
    pub(crate) fn region_pick(&mut self, zone: Zone) -> Option<&'static str> {
        let table = data::region_items(zone);
        let total: u32 = table.iter().map(|e| e.1).sum();
        if total == 0 {
            return None;
        }
        let mut k = self.rng.below(total);
        for &(id, w) in table {
            if k < w {
                return Some(id);
            }
            k -= w;
        }
        None
    }

    pub fn fire(&mut self, w: &'static data::WeaponDef, aim: (f32, f32)) {
        let mag = self.progress.mag(w.item);
        if mag == 0 {
            if w.ammo.is_empty() || self.progress.inv.count_id(w.ammo) > 0 {
                self.start_reload(w);
            } else if self.player.noammo_t <= 0.0 {
                self.player.noammo_t = 2.0;
                self.events.push(Event::NoAmmo);
            }
            return;
        }
        let b = self.progress.bonus();
        let keep = self.player.inf_ammo;
        let mag = if keep { mag + 1 } else { mag };
        self.progress.set_mag(w.item, mag - 1);
        // ateşli silah saniyede ~2 atışlık aşınır: seri ateşli tüfek ve Uzi her mermide aşınınca 2-3 dakikalık ateşte kırılıyor,
        // onarımı kazandığından pahalıya geliyordu (tabanca ve ağır silahlar eskisine yakın)
        if self.rng.chance(2.0 / w.rate.max(2.0)) {
            self.wear_eq("weapon", 1);
        }
        self.player.atk_cd =
            1.0 / (w.rate * (1.0 + b.atk_speed + if self.player.oath_t > 0.0 { 0.3 } else { 0.0 }));
        self.player.atk_period = self.player.atk_cd;
        self.player.combat_t = 0.0;
        let (px, py) = (self.player.x, self.player.y);
        let style = data::style(w);
        // tüfek: yere basan nişancının mermisi dağılmaz
        let steady = style == Style::Rifle && !self.player.moving;
        let spread = w.spread * self.rng.range(-1.0, 1.0) * if steady { 0.25 } else { 1.0 };
        let base_a = aim.0.atan2(aim.1);
        let a = base_a + spread;
        let (dx, dy) = (a.sin(), a.cos());
        let speed = match w.class {
            WeaponClass::Heavy => m(16.0),
            WeaponClass::Sniper => m(60.0),
            _ => m(38.0),
        };
        let range = m(w.range_m);
        let mult = self.damage_mult();
        let crit = self.roll_crit();
        let dmg = if self.player.one_hit {
            1e6
        } else {
            w.damage
                * self.progress.might()
                * mult
                * if steady {
                    1.15
                } else if style == Style::Light && self.player.moving {
                    1.2
                } else {
                    1.0
                }
                * (1.0 + b.blade_pct)
                * if crit { 1.75 + b.crit_dmg } else { 1.0 }
        };
        // namlu: karakterin önünde, el yüksekliğinde
        let mx = px + dx * 40.0;
        let my = py + dy * 28.0;
        self.projectiles.push(Projectile {
            kind: if w.class == WeaponClass::Heavy {
                ProjKind::Rocket
            } else {
                ProjKind::Bullet
            },
            x: mx,
            y: my,
            vx: dx * speed,
            vy: dy * speed,
            dmg,
            pierce: w.pierce,
            life: range / speed,
            splash: m(w.splash_m),
            hostile: false,
            hit: Vec::new(),
        });
        self.events.push(Event::Shoot {
            x: mx,
            y: my - 70.0,
            a,
            w: data::weapon_for(w.item) as u8,
        });
        if mag - 1 == 0 && (w.ammo.is_empty() || self.progress.inv.count_id(w.ammo) > 0) {
            self.start_reload(w);
        }
    }

    pub fn start_reload(&mut self, w: &'static data::WeaponDef) {
        if self.player.reload_t > 0.0 {
            return;
        }
        self.player.reload_t = w.reload;
        self.events.push(Event::Reload);
    }

    pub fn finish_reload(&mut self) {
        let w = self.weapon();
        if w.mag == 0 {
            return;
        }
        let cur = self.progress.mag(w.item) as u32;
        // V16: mermi eşyası olmayan silahın yedeği sınırsız, yalnız şarjör değişir
        let have = if w.ammo.is_empty() {
            u32::MAX
        } else {
            self.progress.inv.count_id(w.ammo)
        };
        let need = (w.mag as u32).saturating_sub(cur).min(have);
        if need > 0 {
            if !w.ammo.is_empty() {
                self.progress.inv.remove_id(w.ammo, need);
            }
            self.progress.set_mag(w.item, (cur + need) as u16);
        }
    }

    pub fn update_projectiles(&mut self, dt: f32) {
        let mut i = 0;
        while i < self.projectiles.len() {
            let mut remove = false;
            let steps = 3;
            for _ in 0..steps {
                let p = &mut self.projectiles[i];
                p.x += p.vx * dt / steps as f32;
                p.y += p.vy * dt / steps as f32;
                let (x, y) = (p.x, p.y);
                if p.hostile {
                    if (x - self.player.x).hyp(y - self.player.y) < 24.0 && !self.player.dead {
                        let d = p.dmg;
                        self.damage_player(d);
                        self.player.poison_t = self.player.poison_t.max(3.0);
                        remove = true;
                        break;
                    }
                } else {
                    // zombiler
                    let mut hit_z = None;
                    for (zi, z) in self.zombies.iter().enumerate() {
                        if z.state == ZState::Dead || p.hit.contains(&zi) {
                            continue;
                        }
                        let r = body_radius(z) + 8.0;
                        if (z.x - x).hyp(z.y - y) < r {
                            hit_z = Some(zi);
                            break;
                        }
                    }
                    if let Some(zi) = hit_z {
                        let p = &mut self.projectiles[i];
                        if p.splash > 0.0 {
                            let (r, d) = (p.splash, p.dmg);
                            self.rocket_blast(x, y, r, d);
                            remove = true;
                            break;
                        }
                        p.hit.push(zi);
                        let (vx, vy, d) = (p.vx, p.vy, p.dmg);
                        let l = vx.hyp(vy).max(1.0);
                        // keskin nişancı: uzaktaki hedef başından vurulur
                        let far = (x - self.player.x).hyp(y - self.player.y) > m(10.0);
                        let crit = far && data::style(self.weapon()) == Style::Sniper;
                        let d = if crit { d * 1.5 } else { d };
                        self.hurt_zombie(zi, d, crit, vx / l * 0.6, vy / l * 0.6, false, true);
                        let p = &mut self.projectiles[i];
                        if p.pierce == 0 {
                            remove = true;
                            break;
                        }
                        p.pierce -= 1;
                    } else {
                        // askerler ve düşman oyuncular
                        let p = &self.projectiles[i];
                        let (r, d) = (p.splash, p.dmg);
                        let done = p.hit.clone();
                        if let Some(key) = self.bullet_target(x, y, d, &done, r > 0.0) {
                            if r > 0.0 {
                                self.rocket_blast(x, y, r, d);
                                remove = true;
                                break;
                            }
                            let p = &mut self.projectiles[i];
                            p.hit.push(key);
                            if p.pierce == 0 {
                                remove = true;
                                break;
                            }
                            p.pierce -= 1;
                        }
                    }
                }
                // katı nesneler
                if let Some(si) = self.world.solid_at(x, y, &mut self.scratch) {
                    let p = &self.projectiles[i];
                    if p.splash > 0.0 {
                        let (r, d) = (p.splash, p.dmg);
                        self.rocket_blast(x, y, r, d);
                    } else if !p.hostile {
                        let k = self.world.statics[si].kind;
                        if matches!(k, Kind::Crate) {
                            let d = p.dmg;
                            self.hit_static(si, d);
                        } else {
                            self.events.push(Event::Hit {
                                x,
                                y: y - 50.0,
                                kind: 4,
                            });
                        }
                    }
                    remove = true;
                    break;
                }
            }
            if !remove {
                let p = &mut self.projectiles[i];
                p.life -= dt;
                if p.life <= 0.0 {
                    if p.splash > 0.0 && p.kind == ProjKind::Rocket {
                        let (x, y, r, d) = (p.x, p.y, p.splash, p.dmg);
                        self.rocket_blast(x, y, r, d);
                    }
                    remove = true;
                }
            }
            if remove {
                self.projectiles.swap_remove(i);
            } else {
                i += 1;
            }
        }
    }

    pub fn explode(&mut self, x: f32, y: f32, r: f32, dmg: f32) {
        self.events.push(Event::Explode { x, y, r });
        self.water.hit(x, y, r * 0.5, 16.0);
        self.areas.push(Area {
            kind: AreaKind::Explosion,
            x,
            y,
            r,
            life: 0.5,
            max_life: 0.5,
            dps: 0.0,
            hit_done: true,
        });
        for zi in 0..self.zombies.len() {
            let z = &self.zombies[zi];
            if z.state == ZState::Dead {
                continue;
            }
            let d = (z.x - x).hyp(z.y - y);
            if d < r {
                let k = 1.0 - d / r * 0.6;
                let (dx, dy) = ((z.x - x) / d.max(1.0), (z.y - y) / d.max(1.0));
                self.hurt_zombie(zi, dmg * k, false, dx, dy, false, true);
            }
        }
        // patlama yakındaki ağaç ve kayaları parçalar, uzaktakileri sarsar
        self.world
            .query(x - r, y - r, x + r, y + r, &mut self.scratch);
        let hit: Vec<(usize, f32)> = self
            .scratch
            .iter()
            .filter_map(|&i| {
                let s = &self.world.statics[i as usize];
                let d = (s.x - x).hyp(s.y - y);
                (matches!(s.kind, Kind::Tree | Kind::Rock) && !s.broken && d < r)
                    .then_some((i as usize, d / r))
            })
            .collect();
        for (i, k) in hit {
            let side = if self.world.statics[i].x >= x {
                1.0
            } else {
                -1.0
            };
            self.strike_tree(
                i,
                crate::world::TREE_HP * 1.8 * (1.0 - k),
                Fell::Shatter,
                side,
                dmg,
            );
        }
    }

    /// Zombiye hasar; ölürse ganimet ve XP. `by_player`: görev/istatistik sayılır mı.
    pub fn hurt_zombie(
        &mut self,
        i: usize,
        dmg: f32,
        crit: bool,
        kx: f32,
        ky: f32,
        stun: bool,
        by_player: bool,
    ) {
        if self.net == 2 {
            // istemci: hasarı ev sahibi uygular; burada sadece geri bildirim
            let z = &mut self.zombies[i];
            if z.state == ZState::Dead {
                return;
            }
            z.flash_t = 0.1;
            z.bar_t = 3.0;
            let (id, zx, zy) = (z.id, z.x, z.y);
            if by_player {
                self.events.push(Event::ZHit {
                    id,
                    dmg,
                    kx,
                    ky,
                    stun,
                });
                self.events.push(Event::Damage {
                    x: zx,
                    y: zy - 120.0,
                    v: dmg.min(99999.0) as i32,
                    crit,
                });
            }
            return;
        }
        let weak = self.raid_weak();
        let z = &mut self.zombies[i];
        if z.state == ZState::Dead {
            return;
        }
        let weak = if z.lord > 0 { weak } else { 1.0 };
        // yerin altındaki patrona vurulmaz
        if z.hidden > 0.0 {
            return;
        }
        // destekçinin kalkanı hasarın üçte ikisini tutar; ağır vuruş kalkanı kırar
        let dmg = dmg * weak;
        let dmg = if z.guard_t > 0.0 && by_player {
            if stun {
                z.guard_t = 0.0;
                dmg
            } else {
                dmg * 0.34
            }
        } else {
            dmg
        };
        z.hp -= dmg;
        z.flash_t = 0.1;
        z.bar_t = 3.0;
        let heavy = matches!(z.kind, ZKind::Tank | ZKind::Titan);
        // hafif itme: vuruş hissedilir ama zombi saldırısını kesmez (eskiden 140/220 savruluyordu, oyun çok kolaydı)
        let push = if heavy {
            0.0
        } else if stun {
            90.0
        } else if crit {
            55.0
        } else {
            25.0
        };
        z.kx = kx * push;
        z.ky = ky * push;
        let (zx, zy) = (z.x, z.y);
        let head = if z.lord > 0 {
            200.0
        } else if z.kind == ZKind::Titan {
            300.0
        } else if z.kind == ZKind::Tank {
            150.0
        } else {
            120.0
        };
        self.events.push(Event::Damage {
            x: zx,
            y: zy - head,
            v: dmg.min(99999.0).round() as i32,
            crit,
        });
        // Gizemli: ilk vuruşta kopya
        if z.kind == ZKind::Mystery && !z.cloned && !z.decoy {
            z.cloned = true;
            let mut c = z.clone();
            c.decoy = true;
            c.hp = 1.0;
            c.max_hp = 1.0;
            c.x += 60.0;
            self.zombies.push(c);
            let z = &mut self.zombies[i];
            z.x -= 40.0;
            self.events.push(Event::Teleport { x: zx, y: zy });
        }
        let z = &mut self.zombies[i];
        if z.hp <= 0.0 {
            z.state = ZState::Dead;
            z.anim = Z_DEATH;
            z.anim_t = 0.0;
            z.timer = 3.0;
            self.on_zombie_killed(i, by_player);
        } else if stun && !heavy && z.lord == 0 && z.state != ZState::Flee {
            // yalnız sersemletme durdurur; sıradan vuruşta zombi saldırmaya devam eder
            z.state = ZState::Hurt;
            z.anim = Z_HURT;
            z.anim_t = 0.0;
            z.timer = 1.0;
        } else if matches!(z.state, ZState::Wander | ZState::Notice) && !z.ret {
            // vurulan zombi hemen saldırgana döner
            z.state = ZState::Chase;
            z.anim = Z_WALK;
            z.anim_t = 0.0;
        }
    }

    fn on_zombie_killed(&mut self, i: usize, by_player: bool) {
        let z = self.zombies[i].clone();
        if z.decoy {
            return;
        }
        if self.kill_credit >= 0 {
            // uzak oyuncu öldürdü: ödül ona gider
            self.events.push(Event::NetKill {
                k: self.kill_credit,
                kind: z.kind as u8,
                level: z.level,
                x: z.x,
                y: z.y,
            });
            self.events.push(Event::Kill {
                x: z.x,
                y: z.y,
                z: z.kind as u8,
            });
            return;
        }
        if !by_player {
            // kule askeri öldürdü: XP, görev ve ganimet oyuncuya yazılmaz
            self.events.push(Event::Kill {
                x: z.x,
                y: z.y,
                z: z.kind as u8,
            });
            return;
        }
        self.kill_rewards(z);
    }

    /// Bölgeye özel eşya (V12.1): %25 (seçkinlerde %60) şansla zombinin öldüğü bölgenin malzemelerinden biri.
    fn region_drop(&mut self, z: &Zombie) {
        let zone = self.world.zone(z.x, z.y);
        let pc = if matches!(z.kind, ZKind::Tank | ZKind::Mystery | ZKind::Titan) {
            0.6
        } else {
            0.25
        };
        if self.rng.chance(pc) {
            if let Some(id) = self.region_pick(zone) {
                self.spawn_drop_id(id, 1, z.x, z.y);
            }
        }
    }

    /// Öldürme ödülleri (yerel ya da ağdan gelen öldürme için).
    pub fn kill_rewards(&mut self, z: Zombie) {
        if z.lord > 0 {
            self.boss_down(&z);
            return;
        }
        // açılış gecesinde ne ganimet ne tecrübe var
        if self.opening_on() {
            self.events.push(Event::Kill {
                x: z.x,
                y: z.y,
                z: z.kind as u8,
            });
            return;
        }
        let def = &ZOMBIES[z.kind as usize];
        let kh = self.progress.bonus().kill_heal;
        if kh > 0.0 && !self.player.dead {
            let max_hp = self.progress.max_hp();
            self.player.hp = (self.player.hp + max_hp * kh).min(max_hp);
        }
        // iksirler: %4 (seçkinlerde %15)
        let pc = if matches!(z.kind, ZKind::Tank | ZKind::Mystery | ZKind::Titan) {
            0.15
        } else {
            0.04
        };
        if self.rng.chance(pc) {
            let pots = ["potion_heal", "potion_heal", "potion_speed", "potion_power"];
            let id = pots[self.rng.below(pots.len() as u32) as usize];
            self.spawn_drop_id(id, 1, z.x, z.y);
        }
        self.region_drop(&z);
        self.deep_kill(z.x, z.y);
        self.progress.kills += 1;
        self.progress.kills_by[z.kind as usize] += 1;
        if self.dog_hit {
            self.progress.ev.dog_kills += 1;
        }
        self.events.push(Event::Kill {
            x: z.x,
            y: z.y,
            z: z.kind as u8,
        });
        self.story_event(crate::story::Ev::Kill {
            kind: z.kind,
            x: z.x,
            y: z.y,
        });
        let mut done = self.progress.quest_event(QuestKind::Kill, 1);
        done.extend(
            self.progress
                .quest_event(QuestKind::KillType(z.kind as u8), 1),
        );
        if z.kind == ZKind::Toxic {
            self.areas.push(Area {
                kind: AreaKind::PoisonCloud,
                x: z.x,
                y: z.y,
                r: m(2.2),
                life: 5.0,
                max_life: 5.0,
                dps: 6.0,
                hit_done: false,
            });
            self.events.push(Event::ToxicCloud { x: z.x, y: z.y });
        }
        // ganimet
        let zone = self.world.zone(z.x, z.y);
        let mult = zone.loot_mult() * (1.0 + self.progress.luck());
        // para düşmez: altın günlük görev ve etkinliklerden gelir
        if self.rng.chance(0.35 * mult.min(2.0)) {
            self.spawn_drop_id("bone", 1, z.x, z.y);
        }
        if self.rng.chance(0.35) && z.kind != ZKind::Dog {
            let rv = self.rng.below(2);
            self.spawn_drop_id("cloth", 1 + rv, z.x, z.y);
        }
        match z.kind {
            ZKind::Dog => {
                if self.rng.chance(0.5) {
                    self.spawn_drop_id("leather", 1, z.x, z.y);
                }
            }
            // malzemeler bölgeye özel (region_drop); türler yalnız temel malzeme ve nadir hazır eşya verir
            ZKind::Dark => {
                if self.rng.chance(0.008 * mult) {
                    self.spawn_drop_id("neck_dark", 1, z.x, z.y);
                }
            }
            ZKind::Tank => {
                let rv = self.rng.below(3);
                self.spawn_drop_id("scrap", 1 + rv, z.x, z.y);
            }
            ZKind::Mystery => {
                for (id, p) in [
                    ("w_katana", 0.03),
                    ("ring_hunter", 0.05),
                    ("neck_amulet", 0.05),
                ] {
                    if self.rng.chance(p * mult) {
                        self.spawn_drop_id(id, 1, z.x, z.y);
                    }
                }
            }
            ZKind::Titan => {
                self.titan_dead = true;
                self.progress.titan_killed = self.titan.0;
                self.progress.boss_kills += 1;
                done.extend(self.progress.quest_event(QuestKind::Boss, 1));
                let rv = self.rng.below(3);
                self.spawn_drop_id("titan_shard", 3 + rv, z.x, z.y);
                for id in [
                    "w_katana",
                    "potion_power",
                    "potion_speed",
                    "potion_heal",
                    "ring_titan",
                ] {
                    if self.rng.chance(0.25) {
                        self.spawn_drop_id(id, 1, z.x, z.y);
                    }
                }
                self.msg("TİTAN YENİLDİ! Titan Parçaları düştü.");
            }
            _ => {}
        }
        // genel nadir düşüş: şifa
        if self.rng.chance(0.03 * mult) {
            let id = if self.rng.chance(0.5) {
                "medkit"
            } else {
                "energy"
            };
            self.spawn_drop_id(id, 1, z.x, z.y);
        }
        self.hero_kill(z.kind, z.boss);
        let lf = crate::progress::xp_level_factor(self.progress.level, z.level, z.boss);
        let xp = ((def.xp + z.level * 3) as f32
            * crate::data::species(z.species).map_or(1.0, |s| s.xp)
            * lf)
            .round() as u32;
        if xp > 0 {
            self.give_xp(z.x, z.y, xp);
        } else if self.time - self.xp_warn_t > 60.0 {
            self.xp_warn_t = self.time;
            let min = self
                .progress
                .level
                .saturating_sub(crate::progress::XP_LEVEL_GAP)
                .max(1);
            self.warn(format!(
                "XP kazanmak için seviyene uygun zombi avla (Sv {min}+)."
            ));
        }
        self.progress.pass.xp += if z.boss { 500 } else { 5 + z.level / 3 };
        self.quests_done(done);
    }

    pub fn give_xp(&mut self, x: f32, y: f32, xp: u32) {
        let xp = if self.hardcore { xp + xp / 2 } else { xp };
        // gece daha tehlikeli ve daha kazançlıdır
        let xp = if self.is_night() {
            xp + xp * 3 / 10
        } else {
            xp
        };
        // klan tecrübe güçlendirmesi: seviye başı %3
        let xp = (xp as f32
            * (1.0
                + 0.03 * self.clan_boost[1] as f32
                + self.progress.fish.boost(crate::fishing::Boost::Xp)
                + self.progress.camp.xp()))
        .round() as u32;
        self.events.push(Event::Xp {
            x,
            y: y - 140.0,
            v: xp,
        });
        let c = self.progress.character;
        let clvl = self.progress.char_level[c];
        let master = self.progress.master;
        self.progress.add_xp(xp);
        self.master_up(master);
        if self.progress.char_level[c] > clvl {
            self.events.push(Event::CharLevel {
                level: self.progress.char_level[c],
            });
        }
        self.check_level_up();
    }

    /// Seviye arttıysa kutlar: can dolar, olay ve görev işlenir. Tecrübe nereden gelirse gelsin (öldürme,
    /// görev teslimi, günlük görev, posta) aynı yol: eskiden görev ödülüyle gelen seviye sessizce geçiyordu.
    /// Usta seviyesi atladıysa duyurur, sırası gelen unvanı verir
    fn master_up(&mut self, from: u32) {
        let now = self.progress.master;
        if now == from {
            return;
        }
        self.events.push(Event::Quest {
            title: format!("Usta Seviyesi {now}"),
        });
        self.play_pose(A_CHEER, 1.2);
        for (at, tag) in crate::progress::MASTER_TAGS {
            if (from + 1..=now).contains(&at) && !self.progress.cosmetics.iter().any(|c| c == tag) {
                self.progress.cosmetics.push(tag.into());
                self.msg("Yeni unvan kazandın. Profilinden takabilirsin.");
            }
        }
    }

    pub fn check_level_up(&mut self) {
        let (old, now) = (self.seen_level, self.progress.level);
        self.seen_level = now;
        if now <= old {
            return;
        }
        if !self.player.dead {
            self.play_pose(A_CHEER, 1.2);
            self.player.hp = self.progress.max_hp();
        }
        self.events.push(Event::LevelUp {
            level: now,
            points: self.progress.points,
        });
        let done = self.progress.quest_event(QuestKind::Level, 0);
        self.quests_done(done);
        if (old + 1..=now).contains(&crate::progress::CITY_LEVEL) {
            self.msg("Yeni bölgeler açıldı: Büyücü Aldric seni Yıkık Şehir'e ve Cephe Hattı'na ışınlar (kampta).");
        }
    }

    pub fn update_areas(&mut self, dt: f32) {
        let (px, py) = (self.player.x, self.player.y);
        let mut pdmg = 0.0;
        let mut shock: Option<(f32, f32, f32)> = None;
        for a in self.areas.iter_mut() {
            a.life -= dt;
            match a.kind {
                AreaKind::ToxicPuddle | AreaKind::PoisonCloud => {
                    if (px - a.x).hyp(py - a.y) < a.r {
                        pdmg += a.dps * dt;
                        self.player.poison_t = self.player.poison_t.max(1.5);
                    }
                }
                AreaKind::Fire | AreaKind::Ice => {
                    if (px - a.x).hyp(py - a.y) < a.r {
                        pdmg += a.dps * dt;
                    }
                }
                AreaKind::Shockwave => {
                    let k = 1.0 - a.life / a.max_life;
                    let rr = a.r * k;
                    let d = (px - a.x).hyp(py - a.y);
                    if !a.hit_done && (d - rr).abs() < 40.0 {
                        a.hit_done = true;
                        shock = Some((a.x, a.y, a.dps));
                    }
                }
                _ => {}
            }
        }
        self.areas.retain(|a| a.life > 0.0);
        if pdmg > 0.0 {
            self.damage_player_dot(pdmg);
        }
        if let Some((sx, sy, d)) = shock {
            // Titan dalgası: takla atan kaçar; değerse geri savrulur ve yere düşer
            if !self.player_invulnerable() {
                self.damage_player_blast(d);
                let (dx, dy) = (px - sx, py - sy);
                let l = dx.hyp(dy).max(1.0);
                let (mut nx, mut ny) = (px + dx / l * 110.0, py + dy / l * 110.0);
                let gate = self.progress.level >= crate::progress::CITY_LEVEL;
                self.world
                    .resolve(&mut nx, &mut ny, 14.0, gate, &mut self.scratch);
                crate::areas::clamp(px, py, &mut nx, &mut ny);
                self.player.x = nx;
                self.player.y = ny;
                self.player.hurt_t = 1.1;
                self.player.knocked = true;
                self.player.atk_active = false;
                self.events.push(Event::Knockdown);
            }
        }
    }
}

/// Kopan gövdenin yere varması (sn); çizim aynı süreyi kullanır (Effects.kt FALL)
const FALL_TIME: f32 = 0.78;

/// Vuruşun değeceği gövde: patronlar iridir
fn body_radius(z: &Zombie) -> f32 {
    ZOMBIES[z.kind as usize].radius
        * if z.lord > 0 {
            crate::boss::BOSSES[z.lord as usize - 1].scale
        } else {
            1.0
        }
}

pub(crate) mod zombies {
    //! Zombi yapay zekası, türlere özel yetenekler, doğma ve boss.
    use crate::data::{ZKind, ZOMBIES};
    use crate::game::*;
    use crate::world::{self, Zone, TILE};
    #[allow(unused_imports)]
    use crate::Hyp;
    use std::f32::consts::TAU;

    const ACTIVE_R: f32 = 1700.0;
    /// V18: her bölgede aynı anda en çok bu kadar zombi (eskiden 26; çok kalabalıktı)
    const MAX_ACTIVE: usize = 14;

    /// Bölge sınırı: yaratık doğduğu yerden bu kadar uzaklaşınca takibi bırakıp geri döner.
    const LEASH: f32 = 15.0 * crate::data::PX_PER_M;
    /// Denge: yaratıklar oyuncu hızıyla orantılı yavaşladı (%20), canları ve vuruşları güçlendi.
    pub const ZOMBIE_PACE: f32 = 0.8;
    pub const ZOMBIE_HP_MULT: f32 = 1.45;
    pub const ZOMBIE_DMG_MULT: f32 = 1.2;
    /// Oyuncuya art arda başlayan iki hamlenin arası (saniye)
    pub const SWING_GAP: f32 = 0.5;

    /// Uzak yaratık seyreltmesi bu sayının üstünde başlar (olağan oyunda bölge başına ~14 yaratık: davranış birebir aynı)
    const ZLOD_MIN: usize = 300;
    /// En yakın oyuncuya bu uzaklıktan (Chebyshev, dünya pikseli; ekranın yarısından büyük) ötesi "uzak" sayılır
    const ZLOD_DIST: f32 = 1800.0;

    impl Game {
        pub fn make_zombie(&mut self, kind: ZKind, level: u32, x: f32, y: f32) -> Zombie {
            let def = &ZOMBIES[kind as usize];
            let hp = (def.hp + def.hp_lv * level as f32)
                * if kind == ZKind::Titan {
                    1.0
                } else {
                    ZOMBIE_HP_MULT
                };
            let id = self.next_zid;
            self.next_zid = self.next_zid.wrapping_add(1);
            Zombie {
                id,
                snap_x: x,
                snap_y: y,
                snap_vx: 0.0,
                snap_vy: 0.0,
                snap_at: 0.0,
                kind,
                level,
                x,
                y,
                dir: self.rng.below(8) as u8,
                state: ZState::Wander,
                anim: Z_IDLE,
                anim_t: self.rng.range(0.0, 1.0),
                hp,
                max_hp: hp,
                tx: x,
                ty: y,
                timer: self.rng.range(0.5, 3.0),
                attack_cd: 0.0,
                hit_done: false,
                flash_t: 0.0,
                bar_t: 0.0,
                kx: 0.0,
                ky: 0.0,
                alpha: 1.0,
                special_cd: self.rng.range(2.0, 6.0),
                puddle_t: 0.0,
                decoy: false,
                cloned: false,
                summoned: false,
                enraged: false,
                boss: kind == ZKind::Titan,
                home_x: x,
                home_y: y,
                ret: false,
                dog_aggro: 0.0,
                species: 0,
                guard_t: 0.0,
                detour: 0.0,
                detour_len: 0.0,
                fury_t: 0.0,
                aid_cd: 3.0,
                lord: 0,
                phase: 0,
                step: 0,
                hidden: 0.0,
            }
        }

        pub fn spawn_zombie_at(&mut self, kind: ZKind, level: u32, x: f32, y: f32) {
            let z = self.make_zombie(kind, level, x, y);
            self.zombies.push(z);
        }

        /// V13 bölge yaratığı: temel türün zombisi, türün can çarpanı ve görseli
        pub fn make_species(&mut self, s: u8, level: u32, x: f32, y: f32) -> Zombie {
            let sp = crate::data::species(s).expect("tür");
            let mut z = self.make_zombie(sp.base, level, x, y);
            z.species = s;
            z.hp *= sp.hp;
            z.max_hp = z.hp;
            z
        }

        /// bölgenin yaratık türü: zone tablosunun seçtiği davranışa uyan bölge türü her zaman onun yerine geçer (aynı rolde
        /// iki ayrı görünüş olmasın), yoksa yürüyen/koşan zombi %40 bölgenin rastgele bir türü olur
        fn pick_species(&mut self, x: f32, y: f32, kind: ZKind) -> u8 {
            let area = crate::areas::AREAS[crate::areas::area_at(x, y)].id;
            // dokuzda bir destekçi doğar
            let support = matches!(kind, ZKind::Walker | ZKind::Runner) && self.rng.chance(0.11);
            let list: Vec<u8> = crate::data::SPECIES
                .iter()
                .enumerate()
                .filter(|(_, s)| s.area == area && crate::data::aid(s).is_some() == support)
                .map(|(i, _)| i as u8 + 1)
                .collect();
            if list.is_empty() {
                return 0;
            }
            if support {
                return list[0];
            }
            let same: Vec<u8> = list
                .iter()
                .copied()
                .filter(|&s| crate::data::species(s).unwrap().base == kind)
                .collect();
            if !same.is_empty() {
                return same[self.rng.below(same.len() as u32) as usize];
            }
            if matches!(kind, ZKind::Walker | ZKind::Runner) && self.rng.chance(0.4) {
                return list[self.rng.below(list.len() as u32) as usize];
            }
            0
        }

        pub fn update_spawning(&mut self, dt: f32) {
            if self.net == 2 {
                return; // istemci: zombileri ev sahibi doğurur
            }
            // ev sahibi: doğma merkezi rastgele bir oyuncu
            let (px, py) = if self.net == 1 && !self.remotes.is_empty() {
                let k = self.rng.below(self.remotes.len() as u32 + 1) as usize;
                if k == 0 {
                    (self.player.x, self.player.y)
                } else {
                    (self.remotes[k - 1].x, self.remotes[k - 1].y)
                }
            } else {
                (self.player.x, self.player.y)
            };
            // uzaktakileri kaldır
            self.zombies
                .retain(|z| z.boss || (z.x - px).hyp(z.y - py) < ACTIVE_R + 600.0);
            // V12.1 Titan: her 15 dakikada rastgele bir bölgede (World.rs)
            self.boss_t -= dt;
            self.update_titan(px, py);
            self.spawn_t -= dt;
            if self.spawn_t > 0.0 {
                return;
            }
            self.spawn_t = 1.5;
            let alive = self
                .zombies
                .iter()
                .filter(|z| z.state != ZState::Dead && !z.boss)
                .count();
            let night = self.is_night();
            let cap = if night { MAX_ACTIVE + 8 } else { MAX_ACTIVE };
            if alive >= cap {
                return;
            }
            for _ in 0..12 {
                let a = self.rng.range(0.0, TAU);
                let r = self.rng.range(950.0, ACTIVE_R);
                let x = px + a.cos() * r;
                let y = py + a.sin() * r;
                if x < TILE * 3.0
                    || y < TILE * 3.0
                    || x > world::MAP_PX - TILE * 3.0
                    || y > world::MAP_PX - TILE * 3.0
                {
                    continue;
                }
                // V12: yalnız merkezdeki oyuncunun bölgesinde (sınırın ötesi başka harita)
                if crate::areas::area_at(x, y) != crate::areas::area_at(px, py) {
                    continue;
                }
                let zone = self.world.zone(x, y);
                let table = zone.spawns();
                if table.is_empty() || self.world.blocked(x, y, 16.0, &mut self.scratch) {
                    continue;
                }
                let total: u32 = table
                    .iter()
                    .map(|(k, w)| {
                        if night && *k == ZKind::Dark {
                            w * 2
                        } else {
                            *w
                        }
                    })
                    .sum();
                let mut pick = self.rng.below(total.max(1));
                let mut kind = table[0].0;
                for (k, w) in table {
                    let w = if night && *k == ZKind::Dark {
                        w * 2
                    } else {
                        *w
                    };
                    if pick < w {
                        kind = *k;
                        break;
                    }
                    pick -= w;
                }
                let (lo, hi) = zone.level_range();
                let level = lo + self.rng.below(hi - lo + 1);
                let s = self.pick_species(x, y, kind);
                if s > 0 {
                    // sürü hayvanları (kurt, kor tazısı) 2-3'lü gelir
                    let pack = if crate::data::species(s).unwrap().base == ZKind::Dog {
                        2 + self.rng.below(2)
                    } else {
                        1
                    };
                    for k in 0..pack {
                        let oy = self.rng.range(-30.0, 30.0);
                        let z = self.make_species(s, level, x + (k as f32 - 0.5) * 44.0, y + oy);
                        self.zombies.push(z);
                    }
                    return;
                }
                if kind == ZKind::Dog {
                    let n = 2 + self.rng.below(3);
                    for k in 0..n {
                        let ox = (k as f32 - 1.0) * 40.0;
                        let rv = self.rng.range(-30.0, 30.0);
                        self.spawn_zombie_at(ZKind::Dog, level, x + ox, y + rv);
                    }
                } else {
                    self.spawn_zombie_at(kind, level, x, y);
                }
                return;
            }
        }

        fn zombie_blocked_by_safe(&self, x: f32, y: f32) -> bool {
            let z = self.world.zone(x, y);
            z.safe() || z == Zone::Wall
        }

        /// Destekçiler: savaşta olan arkadaşına yardım eder; her yardım bir çizgiyle görünür
        fn support_zombies(&mut self, dt: f32) {
            use crate::data::{aid, species, Aid};
            const REACH: f32 = 340.0;
            for z in self.zombies.iter_mut() {
                z.guard_t = (z.guard_t - dt).max(0.0);
                z.fury_t = (z.fury_t - dt).max(0.0);
            }
            for i in 0..self.zombies.len() {
                let z = &mut self.zombies[i];
                let Some(kind) = species(z.species).and_then(aid) else {
                    continue;
                };
                if !matches!(z.state, ZState::Chase | ZState::Attack) {
                    continue;
                }
                z.aid_cd -= dt;
                if z.aid_cd > 0.0 {
                    continue;
                }
                z.aid_cd = 1.0; // yardım edecek kimse yoksa birazdan yine bakar
                let (x, y, level) = (z.x, z.y, z.level);
                if kind == Aid::Call {
                    self.zombies[i].aid_cd = 14.0;
                    for side in [-1.0f32, 1.0] {
                        let a = self.rng.range(0.0, TAU);
                        let (nx, ny) = (x + side * 240.0 + a.cos() * 60.0, y + a.sin() * 120.0);
                        let mut c = self.make_zombie(ZKind::Runner, level, nx, ny);
                        c.state = ZState::Chase;
                        c.anim = Z_WALK;
                        self.zombies.push(c);
                        self.events.push(Event::Aid {
                            x,
                            y,
                            tx: nx,
                            ty: ny,
                            k: kind as u8,
                        });
                    }
                    continue;
                }
                let mut left = if kind == Aid::Heal { 1 } else { 3 };
                // en yaralı (iyileştiren) ya da en yakın arkadaşlar
                let mut near: Vec<(usize, f32)> = (0..self.zombies.len())
                    .filter(|&j| j != i)
                    .filter_map(|j| {
                        let o = &self.zombies[j];
                        let d = (o.x - x).hyp(o.y - y);
                        let fit = o.state != ZState::Dead
                            && !o.boss
                            && d < REACH
                            && species(o.species).and_then(aid).is_none();
                        let need = match kind {
                            Aid::Heal => o.hp < o.max_hp * 0.8,
                            Aid::Guard => o.guard_t <= 0.0,
                            _ => o.fury_t <= 0.0,
                        };
                        (fit && need).then_some((
                            j,
                            if kind == Aid::Heal {
                                o.hp / o.max_hp
                            } else {
                                d
                            },
                        ))
                    })
                    .collect();
                near.sort_by(|a, b| a.1.total_cmp(&b.1));
                for (j, _) in near {
                    if left == 0 {
                        break;
                    }
                    left -= 1;
                    let o = &mut self.zombies[j];
                    match kind {
                        Aid::Heal => {
                            o.hp = (o.hp + o.max_hp * 0.3).min(o.max_hp);
                            o.bar_t = 3.0;
                        }
                        Aid::Guard => o.guard_t = 6.0,
                        _ => o.fury_t = 6.0,
                    }
                    let (tx, ty) = (o.x, o.y);
                    self.zombies[i].aid_cd = if kind == Aid::Heal { 5.0 } else { 9.0 };
                    self.events.push(Event::Aid {
                        x,
                        y,
                        tx,
                        ty,
                        k: kind as u8,
                    });
                }
            }
        }

        pub fn update_zombies(&mut self, dt: f32) {
            if self.net == 2 {
                // istemci: son anlık görüntüden hızla ileri tahmin (en çok 0.35 sn), tahmin edilen noktaya yumuşak takip.
                // Görüntüler 5 Hz gelir; yalnız hedefe yaklaşmak zombiyi her görüntüde durdurup sıçratıyordu.
                let k = 1.0 - (-14.0 * dt).exp();
                let now = self.time;
                for z in self.zombies.iter_mut() {
                    let ahead = (now - z.snap_at).clamp(0.0, 0.35);
                    let (tx, ty) = (z.snap_x + z.snap_vx * ahead, z.snap_y + z.snap_vy * ahead);
                    if (tx - z.x).hyp(ty - z.y) > 260.0 {
                        z.x = tx;
                        z.y = ty;
                    }
                    z.x += (tx - z.x) * k;
                    z.y += (ty - z.y) * k;
                    z.anim_t += dt;
                    z.flash_t = (z.flash_t - dt).max(0.0);
                    z.bar_t = (z.bar_t - dt).max(0.0);
                }
                return;
            }
            self.swing_t = (self.swing_t - dt).max(0.0);
            // patron dövüşünde sahne patronundur: yanındakiler daha seyrek vurur
            let gap = if self.zombies.iter().any(|z| z.lord > 0) {
                SWING_GAP * 2.4
            } else {
                SWING_GAP
            };
            let (lpx, lpy, lpdead) = (
                self.player.x,
                self.player.y,
                self.player.dead || self.player.invis,
            );
            let l_in_vehicle = self.player.vehicle.is_some() || self.passenger;
            let lp_safe = self.world.zone(lpx, lpy).safe();
            let targets: Vec<(f32, f32, bool, bool, bool, u8, u8)> = if self.net == 1 {
                self.remotes
                    .iter()
                    .map(|r| {
                        (
                            r.x,
                            r.y,
                            false,
                            self.world.zone(r.x, r.y).safe(),
                            r.vehicle >= 0.0,
                            r.dir,
                            r.anim,
                        )
                    })
                    .collect()
            } else {
                Vec::new()
            };
            // köpek de hedef olabilir (araçtayken içeride)
            let dog_t = self
                .dog
                .as_ref()
                .filter(|d| d.dead_t <= 0.0 && !l_in_vehicle)
                .map(|d| (d.x, d.y, self.world.zone(d.x, d.y).safe()));
            let mut dog_damage = 0.0f32;
            let mut remote_hits: Vec<(usize, f32, bool)> = Vec::new();
            let mut player_damage = 0.0f32;
            let mut blast_damage = 0.0f32;
            let n = self.zombies.len();
            // birbirini itme (ızgarayla: komşu hücreler; eskiden her çift karşılaştırılıyordu, 10 bin yaratıkta kare başına 50 milyon)
            self.separate_zombies();
            self.support_zombies(dt);
            let mut spawn_puddles: Vec<(f32, f32)> = Vec::new();
            let mut summons: Vec<(f32, f32)> = Vec::new();
            let mut shockwaves: Vec<(f32, f32)> = Vec::new();
            let mut slams: Vec<(f32, f32, f32, f32)> = Vec::new();
            self.zlod_frame = self.zlod_frame.wrapping_add(1);
            let lod = n > ZLOD_MIN;
            for zi in 0..n {
                // kalabalıkta (yüzlerce yaratık) tüm oyunculardan ekran dışı uzaklıkta olanların yapay zekâsı 3 karede bir,
                // 3 katı zamanla işler: görünen yaratıklar her karede tam hızla; uzaktakilerin toplam hareketi aynı kalır
                let mut zdt = dt;
                if lod && !self.zombies[zi].boss && self.zombies[zi].state != ZState::Dead {
                    let z0 = &self.zombies[zi];
                    let mut nd = (lpx - z0.x).abs().max((lpy - z0.y).abs());
                    for t in &targets {
                        nd = nd.min((t.0 - z0.x).abs().max((t.1 - z0.y).abs()));
                    }
                    if nd > ZLOD_DIST {
                        if !(self.zlod_frame as usize + zi).is_multiple_of(3) {
                            continue;
                        }
                        zdt = dt * 3.0;
                    }
                }
                let dt = zdt;
                let mut z = self.zombies[zi].clone();
                let def = &ZOMBIES[z.kind as usize];
                let (sp_speed, sp_dmg) =
                    crate::data::species(z.species).map_or((1.0, 1.0), |s| (s.speed, s.dmg));
                z.anim_t += dt;
                z.flash_t = (z.flash_t - dt).max(0.0);
                z.bar_t = (z.bar_t - dt).max(0.0);
                z.attack_cd = (z.attack_cd - dt).max(0.0);
                z.special_cd -= dt;
                z.dog_aggro = (z.dog_aggro - dt).max(0.0);
                // geri itilme
                if z.kx != 0.0 || z.ky != 0.0 {
                    let (mut x, mut y) = (z.x + z.kx * dt, z.y + z.ky * dt);
                    self.world
                        .resolve(&mut x, &mut y, def.radius, false, &mut self.scratch);
                    z.x = x;
                    z.y = y;
                    let k = (1.0 - 8.0 * dt).max(0.0);
                    z.kx *= k;
                    z.ky *= k;
                    if z.kx.abs() + z.ky.abs() < 2.0 {
                        z.kx = 0.0;
                        z.ky = 0.0;
                    }
                }
                // patronun aklı ayrıdır (Boss.rs); ölüsü olağan yoldan kalkar
                if z.lord > 0 && z.state != ZState::Dead {
                    self.zombies[zi] = z;
                    continue;
                }
                // hedef: en yakın oyuncu (ev sahibinde uzak oyuncular dahil)
                let mut ti: i32 = -1;
                let (mut px, mut py, mut pdead, mut p_safe, mut in_vehicle) =
                    (lpx, lpy, lpdead, lp_safe, l_in_vehicle);
                let mut tdir = self.player.dir;
                let mut tanim = self.player.anim;
                let mut best = if lpdead || lp_safe {
                    f32::MAX
                } else {
                    (lpx - z.x).hyp(lpy - z.y)
                };
                for (k, t) in targets.iter().enumerate() {
                    if t.3 {
                        continue;
                    }
                    let d = (t.0 - z.x).hyp(t.1 - z.y);
                    if d < best {
                        best = d;
                        ti = k as i32;
                        px = t.0;
                        py = t.1;
                        pdead = t.2;
                        p_safe = t.3;
                        in_vehicle = t.4;
                        tdir = t.5;
                        tanim = t.6;
                    }
                }
                // köpek: yakınsa ya da zombiyi ısırdıysa önce ona saldırır (ti = -2)
                if let Some((qx, qy, qsafe)) = dog_t {
                    let d = (qx - z.x).hyp(qy - z.y);
                    let w = if z.dog_aggro > 0.0 { d * 0.35 } else { d };
                    if !qsafe && w < best && (d < 300.0 || z.dog_aggro > 0.0) {
                        best = w;
                        ti = -2;
                        px = qx;
                        py = qy;
                        pdead = false;
                        p_safe = false;
                        in_vehicle = false;
                        tdir = 0;
                        tanim = 0;
                    }
                }
                let (dx, dy) = (px - z.x, py - z.y);
                let dist = dx.hyp(dy);
                let from_home = (z.x - z.home_x).hyp(z.y - z.home_y);
                // tür efektleri (sürekli)
                match z.kind {
                    ZKind::Dark => {
                        if z.state != ZState::Dead {
                            let flick =
                                0.55 + 0.35 * ((self.time * 7.0 + zi as f32).sin() * 0.5 + 0.5);
                            z.alpha = if self.is_night() { flick * 0.85 } else { flick };
                        }
                    }
                    ZKind::Mystery => {
                        if z.state != ZState::Dead {
                            let target = if dist < 170.0 || z.state == ZState::Flee || z.bar_t > 0.0
                            {
                                1.0
                            } else {
                                0.12
                            };
                            z.alpha += (target - z.alpha) * (1.0 - (-4.0 * dt).exp());
                        }
                    }
                    ZKind::Toxic if z.state != ZState::Dead && z.anim == Z_WALK => {
                        z.puddle_t -= dt;
                        if z.puddle_t <= 0.0 {
                            z.puddle_t = 2.2;
                            spawn_puddles.push((z.x, z.y));
                        }
                    }
                    _ => {}
                }
                let sees = !pdead
                    && !p_safe
                    && !z.ret
                    && (dist < 300.0
                        || self.deep_on()
                        || (dist < 460.0
                            && (tanim == A_RUN || (ti < 0 && self.player.atk_cd > 0.0)))
                        || z.boss && dist < 900.0);
                match z.state {
                    ZState::Dead => {
                        z.timer -= dt;
                        if z.timer < 1.0 {
                            z.alpha = z.timer.max(0.0);
                        }
                    }
                    ZState::Hurt => {
                        z.timer -= dt;
                        if z.timer <= 0.0 {
                            z.state = ZState::Chase;
                            z.anim = Z_WALK;
                            z.anim_t = 0.0;
                        }
                    }
                    ZState::Flee => {
                        z.timer -= dt;
                        if dist > 1.0 {
                            self.move_zombie(
                                &mut z,
                                -dx / dist,
                                -dy / dist,
                                dt,
                                def.chase * 1.2 * sp_speed,
                            );
                        }
                        if z.timer <= 0.0 || dist > 900.0 {
                            z.state = ZState::Wander;
                        }
                    }
                    ZState::Wander if z.ret => {
                        // bölgesine dönüyor: canı dolar, kimseyi kovalamaz
                        z.hp = (z.hp + z.max_hp * 0.25 * dt).min(z.max_hp);
                        let (mx, my) = (z.home_x - z.x, z.home_y - z.y);
                        let md = mx.hyp(my);
                        if md < 50.0 {
                            z.ret = false;
                            z.anim = Z_IDLE;
                            z.timer = 1.0;
                        } else {
                            self.move_zombie(&mut z, mx / md, my / md, dt, def.chase * sp_speed);
                            if z.anim != Z_WALK {
                                z.anim = Z_WALK;
                                z.anim_t = 0.0;
                            }
                        }
                    }
                    ZState::Wander => {
                        z.timer -= dt;
                        if sees {
                            z.state = ZState::Notice;
                            z.timer = if matches!(z.kind, ZKind::Runner | ZKind::Dog) {
                                0.15
                            } else {
                                0.4
                            };
                            z.anim = Z_IDLE;
                            z.dir = dir_from_vec(dx, dy);
                            self.events.push(Event::Groan {
                                x: z.x,
                                y: z.y,
                                z: z.kind as u8,
                            });
                        } else if z.timer <= 0.0 {
                            if z.anim == Z_WALK {
                                z.anim = Z_IDLE;
                                z.anim_t = 0.0;
                                z.timer = self.rng.range(1.0, 3.0);
                            } else {
                                let a = self.rng.range(0.0, TAU);
                                let r = self.rng.range(60.0, 220.0);
                                // bölgesinin içinde dolaşır
                                let (cx, cy) = if from_home > m(5.0) {
                                    (z.home_x, z.home_y)
                                } else {
                                    (z.x, z.y)
                                };
                                z.tx = cx + a.cos() * r;
                                z.ty = cy + a.sin() * r;
                                if z.boss {
                                    z.tx = world::BOSS.0 + a.cos() * r;
                                    z.ty = world::BOSS.1 + a.sin() * r;
                                }
                                z.anim = Z_WALK;
                                z.anim_t = 0.0;
                                z.timer = self.rng.range(2.0, 5.0);
                            }
                        }
                        if z.anim == Z_WALK {
                            let (mx, my) = (z.tx - z.x, z.ty - z.y);
                            let md = mx.hyp(my);
                            if md < 6.0 {
                                z.timer = 0.0;
                            } else {
                                self.move_zombie(
                                    &mut z,
                                    mx / md,
                                    my / md,
                                    dt,
                                    def.speed * sp_speed * if self.is_night() { 1.25 } else { 1.0 },
                                );
                            }
                        }
                    }
                    ZState::Notice => {
                        z.timer -= dt;
                        z.dir = dir_from_vec(dx, dy);
                        if z.timer <= 0.0 {
                            z.state = ZState::Chase;
                            z.anim = Z_WALK;
                            z.anim_t = 0.0;
                        }
                    }
                    ZState::Chase => {
                        let reach = def.radius + if z.boss { 70.0 } else { 26.0 };
                        if p_safe && ti == -1 && !z.boss && dist < 650.0 && self.rng.chance(0.4) {
                            // oyuncu güvenli bölgeye kaçtı: tanrılar peşindeki yaratığı çarpabilir
                            z.hp = 0.0;
                            z.state = ZState::Dead;
                            z.anim = Z_DEATH;
                            z.anim_t = 0.0;
                            z.timer = 3.0;
                            self.events.push(Event::Lightning { x: z.x, y: z.y });
                        } else if pdead
                            || p_safe
                            || !self.deep_on() && (dist > 1100.0 || (!z.boss && from_home > LEASH))
                        {
                            // takibi bırakır ve bölgesine döner
                            z.state = ZState::Wander;
                            z.ret = !z.boss && from_home > m(4.0);
                            z.anim = Z_IDLE;
                            z.timer = 1.0;
                        } else if z.kind == ZKind::Mystery && z.hp < z.max_hp * 0.4 && !z.decoy {
                            z.state = ZState::Flee;
                            z.timer = 4.0;
                        } else if z.kind == ZKind::Dark
                            && z.special_cd <= 0.0
                            && dist > 180.0
                            && dist < 520.0
                        {
                            // ışınlan: oyuncunun arkasına
                            z.special_cd = self.rng.range(5.0, 8.0);
                            let (bx, by) = dir_vec(tdir);
                            let nx = px - bx * 70.0;
                            let ny = py - by * 70.0;
                            self.events.push(Event::Teleport { x: z.x, y: z.y });
                            if !self.world.blocked(nx, ny, def.radius, &mut self.scratch)
                                && !self.zombie_blocked_by_safe(nx, ny)
                            {
                                z.x = nx;
                                z.y = ny;
                            }
                            self.events.push(Event::Teleport { x: z.x, y: z.y });
                        } else if z.boss && z.special_cd <= 0.0 && dist < 700.0 {
                            // V13: yere vurma (deprem dalgası) ya da yakındaysa ateş püskürtme; sırayla, rastgele
                            z.special_cd = if z.enraged { 4.0 } else { 6.5 };
                            z.state = ZState::Attack;
                            z.anim = if dist < 480.0 && self.rng.chance(0.5) {
                                Z_BREATH
                            } else {
                                Z_SLAM
                            };
                            z.anim_t = 0.0;
                            z.hit_done = false;
                            z.dir = dir_from_vec(dx, dy);
                        } else if dist < reach
                            && z.attack_cd <= 0.0
                            && !in_vehicle
                            && ti == -1
                            && !z.boss
                            && self.swing_t > 0.0
                        {
                            // sırasını bekleyen oyuncunun çevresinde döner: kuşatmada vuruşlar üst üste binmez, kaçacak an kalır
                            let side = if z.id % 2 == 0 { 0.35 } else { -0.35 };
                            self.move_zombie(
                                &mut z,
                                -dy / dist.max(1.0) * side,
                                dx / dist.max(1.0) * side,
                                dt,
                                def.chase * sp_speed,
                            );
                            z.dir = dir_from_vec(dx, dy);
                            if z.anim != Z_WALK {
                                z.anim = Z_WALK;
                                z.anim_t = 0.0;
                            }
                        } else if dist < reach && z.attack_cd <= 0.0 && !in_vehicle {
                            if ti == -1 {
                                self.swing_t = gap;
                            }
                            z.state = ZState::Attack;
                            z.anim = Z_ATTACK;
                            z.anim_t = 0.0;
                            z.hit_done = false;
                            z.dir = dir_from_vec(dx, dy);
                        } else if dist >= reach * 0.8 || z.boss && dx.abs() < dist * 0.7 {
                            let mut sp = def.chase
                                * sp_speed
                                * if z.enraged {
                                    1.4
                                } else if z.fury_t > 0.0 {
                                    1.3
                                } else {
                                    1.0
                                };
                            if z.kind == ZKind::Runner && dist < 260.0 {
                                sp *= 1.35; // atılma
                            }
                            // dev gövde oyuncunun arkasında ya da üstünde değil yanında durur: dövüş yüz yüze görünür
                            let gx = if z.boss {
                                dx - if dx < 0.0 { -1.0 } else { 1.0 } * reach * 0.7
                            } else {
                                dx
                            };
                            let far = gx.hyp(dy).max(1e-3);
                            self.move_zombie(&mut z, gx / far, dy / far, dt, sp);
                            if z.anim != Z_WALK {
                                z.anim = Z_WALK;
                                z.anim_t = 0.0;
                            }
                        } else {
                            z.dir = dir_from_vec(dx, dy);
                            z.anim = Z_IDLE;
                        }
                        // boss evreleri
                        if z.boss {
                            if !z.summoned && z.hp < z.max_hp * 0.5 {
                                z.summoned = true;
                                summons.push((z.x, z.y));
                            }
                            if !z.enraged && z.hp < z.max_hp * 0.3 {
                                z.enraged = true;
                                self.warn("Titan öfkelendi!");
                            }
                        }
                    }
                    ZState::Attack => {
                        let (hit_at, end_at) = match z.anim {
                            Z_SLAM => (0.62, 1.05),
                            Z_BREATH => (0.5, 1.2),
                            _ => (0.3, 0.6),
                        };
                        if !z.hit_done && z.anim_t >= hit_at {
                            z.hit_done = true;
                            let (fx, fy) = dir_vec(z.dir);
                            let facing = (dx * fx + dy * fy) / dist.max(1e-3);
                            let lvl_dmg = (def.dmg + def.dmg_lv * z.level as f32)
                                * ZOMBIE_DMG_MULT
                                * sp_dmg
                                * if z.fury_t > 0.0 { 1.25 } else { 1.0 };
                            match z.kind {
                                ZKind::Tank => {
                                    slams.push((z.x + fx * 40.0, z.y + fy * 40.0, m(2.0), lvl_dmg));
                                }
                                ZKind::Titan if z.anim == Z_SLAM => {
                                    shockwaves.push((z.x, z.y));
                                    self.events.push(Event::Magma {
                                        x: z.x,
                                        y: z.y,
                                        a: 1,
                                        tx: px,
                                        ty: py,
                                    });
                                }
                                ZKind::Titan if z.anim == Z_BREATH => {
                                    // ateş konisi: 460 px, ±26°; bakılan yöne (hedef) doğru
                                    let (cx, cy) = (dx / dist.max(1e-3), dy / dist.max(1e-3));
                                    let cone = |tx: f32, ty: f32| {
                                        let (ex, ey) = (tx - z.x, ty - z.y);
                                        let l = ex.hyp(ey);
                                        l < 460.0 && (ex * cx + ey * cy) / l.max(1e-3) > 0.9
                                    };
                                    let burn = lvl_dmg * 1.5;
                                    if cone(self.player.x, self.player.y) && !in_vehicle {
                                        player_damage += burn;
                                    }
                                    for (k, t) in targets.iter().enumerate() {
                                        if cone(t.0, t.1) {
                                            remote_hits.push((k, burn, false));
                                        }
                                    }
                                    self.events.push(Event::Magma {
                                        x: z.x,
                                        y: z.y,
                                        a: 2,
                                        tx: z.x + cx * 400.0,
                                        ty: z.y + cy * 400.0,
                                    });
                                }
                                ZKind::Titan => {
                                    self.events.push(Event::Magma {
                                        x: z.x,
                                        y: z.y,
                                        a: 0,
                                        tx: z.x + fx * 90.0,
                                        ty: z.y + fy * 90.0,
                                    });
                                    if dist < def.radius + 110.0 {
                                        if ti == -2 {
                                            dog_damage += lvl_dmg;
                                        } else if ti < 0 {
                                            player_damage += lvl_dmg;
                                        } else {
                                            remote_hits.push((ti as usize, lvl_dmg, false));
                                        }
                                    }
                                }
                                _ => {
                                    if dist < def.radius + 40.0 && facing > 0.2 && !in_vehicle {
                                        let poison = z.kind == ZKind::Toxic;
                                        if ti == -2 {
                                            dog_damage += lvl_dmg;
                                        } else if ti < 0 {
                                            player_damage += lvl_dmg;
                                            if poison {
                                                self.player.poison_t =
                                                    self.player.poison_t.max(4.0);
                                            }
                                        } else {
                                            remote_hits.push((ti as usize, lvl_dmg, poison));
                                        }
                                        if z.kind == ZKind::Dark {
                                            z.hp = (z.hp + lvl_dmg * 0.5).min(z.max_hp);
                                        }
                                    }
                                }
                            }
                        }
                        if z.anim_t >= end_at {
                            z.state = ZState::Chase;
                            z.anim = Z_WALK;
                            z.anim_t = 0.0;
                            z.attack_cd = if z.kind == ZKind::Tank { 3.5 } else { 1.0 };
                        }
                    }
                }
                self.zombies[zi] = z;
            }
            self.zombies
                .retain(|z| !(z.state == ZState::Dead && z.timer <= 0.0));
            for (x, y) in spawn_puddles {
                self.areas.push(Area {
                    kind: AreaKind::ToxicPuddle,
                    x,
                    y,
                    r: m(0.9),
                    life: 6.0,
                    max_life: 6.0,
                    dps: 4.0,
                    hit_done: false,
                });
            }
            for (x, y) in shockwaves {
                self.areas.push(Area {
                    kind: AreaKind::Shockwave,
                    x,
                    y,
                    r: m(7.0),
                    life: 1.2,
                    max_life: 1.2,
                    dps: 32.0,
                    hit_done: false,
                });
                self.events.push(Event::Slam { x, y, r: m(7.0) });
            }
            for (x, y, r, d) in slams {
                self.areas.push(Area {
                    kind: AreaKind::Explosion,
                    x,
                    y,
                    r,
                    life: 0.4,
                    max_life: 0.4,
                    dps: 0.0,
                    hit_done: true,
                });
                self.events.push(Event::Slam { x, y, r });
                for (k, t) in targets.iter().enumerate() {
                    if (t.0 - x).hyp(t.1 - y) < r {
                        remote_hits.push((k, d, false));
                    }
                }
                if dog_t.is_some_and(|(qx, qy, _)| (qx - x).hyp(qy - y) < r) {
                    dog_damage += d;
                }
                if (self.player.x - x).hyp(self.player.y - y) < r {
                    blast_damage += d;
                    let (dx, dy) = (self.player.x - x, self.player.y - y);
                    let l = dx.hyp(dy).max(1.0);
                    let (mut nx, mut ny) =
                        (self.player.x + dx / l * 60.0, self.player.y + dy / l * 60.0);
                    self.world.resolve(
                        &mut nx,
                        &mut ny,
                        14.0,
                        self.progress.level >= crate::progress::CITY_LEVEL,
                        &mut self.scratch,
                    );
                    crate::areas::clamp(self.player.x, self.player.y, &mut nx, &mut ny);
                    self.player.x = nx;
                    self.player.y = ny;
                }
            }
            for (x, y) in summons {
                for k in 0..4 {
                    let a = k as f32 * TAU / 4.0;
                    self.spawn_zombie_at(
                        ZKind::Walker,
                        40,
                        x + a.cos() * 160.0,
                        y + a.sin() * 160.0,
                    );
                }
                self.warn("Titan yardım çağırdı!");
            }
            if player_damage > 0.0 {
                self.damage_player(player_damage);
            }
            if dog_damage > 0.0 {
                self.hurt_dog(dog_damage);
            }
            if blast_damage > 0.0 && !self.player_invulnerable() {
                self.damage_player_blast(blast_damage);
            }
            for (i, v, poison) in remote_hits {
                self.events.push(Event::RemoteDamage {
                    i,
                    v: v.round() as i32,
                    poison,
                });
            }
        }

        /// İki yaratığın üst üste binmesini çözer (yarı yarıya iter)
        #[inline]
        fn push_pair(zs: &mut [Zombie], i: usize, j: usize) {
            let ri = ZOMBIES[zs[i].kind as usize].radius;
            let rj = ZOMBIES[zs[j].kind as usize].radius;
            let (dx, dy) = (zs[j].x - zs[i].x, zs[j].y - zs[i].y);
            let min = ri + rj;
            let d2 = dx * dx + dy * dy;
            if d2 < min * min && d2 > 1e-4 {
                let d = d2.sqrt();
                let push = (min - d) * 0.5;
                let (ux, uy) = (dx / d * push, dy / d * push);
                zs[i].x -= ux;
                zs[i].y -= uy;
                zs[j].x += ux;
                zs[j].y += uy;
            }
        }

        /// Yaratıkların birbirini itmesi, O(n): 64 piksellik hücre ızgarası (sayma sıralaması), her yaratık yalnız kendi ve
        /// komşu 8 hücredekilerle karşılaştırılır. İri yaratıklar (yarıçap > 32, boss'lar; birkaç tane) hepsiyle doğrudan.
        fn separate_zombies(&mut self) {
            const C: f32 = 64.0;
            let n = self.zombies.len();
            if n < 2 {
                return;
            }
            let live = |z: &Zombie| z.state != ZState::Dead;
            let big = |z: &Zombie| ZOMBIES[z.kind as usize].radius > C * 0.5;
            let (mut x0, mut y0, mut x1, mut y1) = (f32::MAX, f32::MAX, f32::MIN, f32::MIN);
            for z in self.zombies.iter().filter(|z| live(z) && !big(z)) {
                x0 = x0.min(z.x);
                y0 = y0.min(z.y);
                x1 = x1.max(z.x);
                y1 = y1.max(z.y);
            }
            if x0 <= x1 {
                let gw = (((x1 - x0) / C) as usize + 1).min(2048);
                let gh = (((y1 - y0) / C) as usize + 1).min(2048);
                let cells = gw * gh;
                let cell_of = |x: f32, y: f32| -> usize {
                    let cx = (((x - x0) / C) as usize).min(gw - 1);
                    let cy = (((y - y0) / C) as usize).min(gh - 1);
                    cy * gw + cx
                };
                self.sep_start.clear();
                self.sep_start.resize(cells + 1, 0);
                self.sep_cell.clear();
                self.sep_cell.resize(n, u32::MAX);
                for (i, z) in self.zombies.iter().enumerate() {
                    if live(z) && !big(z) {
                        let c = cell_of(z.x, z.y);
                        self.sep_cell[i] = c as u32;
                        self.sep_start[c + 1] += 1;
                    }
                }
                for c in 0..cells {
                    self.sep_start[c + 1] += self.sep_start[c];
                }
                let m = self.sep_start[cells] as usize;
                self.sep_order.clear();
                self.sep_order.resize(m, 0);
                let mut fill = self.sep_start.clone();
                for (i, &c) in self.sep_cell.iter().enumerate() {
                    if c != u32::MAX {
                        let k = &mut fill[c as usize];
                        self.sep_order[*k as usize] = i as u32;
                        *k += 1;
                    }
                }
                for i in 0..n {
                    let c = self.sep_cell[i];
                    if c == u32::MAX {
                        continue;
                    }
                    let (cx, cy) = ((c as usize % gw) as isize, (c as usize / gw) as isize);
                    for oy in -1..=1isize {
                        for ox in -1..=1isize {
                            let (nx, ny) = (cx + ox, cy + oy);
                            if nx < 0 || ny < 0 || nx >= gw as isize || ny >= gh as isize {
                                continue;
                            }
                            let nc = ny as usize * gw + nx as usize;
                            for k in self.sep_start[nc]..self.sep_start[nc + 1] {
                                let j = self.sep_order[k as usize] as usize;
                                if j > i {
                                    Self::push_pair(&mut self.zombies, i, j);
                                }
                            }
                        }
                    }
                }
            }
            // iri yaratıklar: hepsiyle
            for i in 0..n {
                if !live(&self.zombies[i]) || !big(&self.zombies[i]) {
                    continue;
                }
                for j in 0..n {
                    if j != i && live(&self.zombies[j]) && (j > i || !big(&self.zombies[j])) {
                        Self::push_pair(&mut self.zombies, i, j);
                    }
                }
            }
        }

        pub(crate) fn move_zombie(
            &mut self,
            z: &mut Zombie,
            nx: f32,
            ny: f32,
            dt: f32,
            speed_m: f32,
        ) {
            let sp = m(speed_m) * ZOMBIE_PACE;
            let r = ZOMBIES[z.kind as usize].radius;
            let step = sp * dt;
            // engele takılan bir yanından dolanır; orası da kapalıysa öbür yanı daha uzun süre dener
            let (fx, fy) = if z.detour == 0.0 {
                (nx, ny)
            } else {
                let side = z.detour.signum();
                z.detour -= side * dt;
                if z.detour * side <= 0.0 {
                    z.detour = 0.0;
                }
                (-ny * side * 0.94 + nx * 0.34, nx * side * 0.94 + ny * 0.34)
            };
            let (mut x, mut y) = (z.x + fx * step, z.y + fy * step);
            self.world
                .resolve(&mut x, &mut y, r, false, &mut self.scratch);
            if (x - z.x).hyp(y - z.y) < step * 0.3 {
                z.detour_len = (z.detour_len * 1.8).clamp(0.5, 4.0);
                // duvar boyunca hedefe doğru kaydığı yan; tam karşısındaysa yan fark etmez
                let slide = (y - z.y) * nx - (x - z.x) * ny;
                let side = if z.detour != 0.0 {
                    -z.detour.signum()
                } else if slide.abs() > step * 0.02 {
                    slide.signum()
                } else if z.id % 2 == 0 {
                    1.0
                } else {
                    -1.0
                };
                z.detour = side * z.detour_len;
                x = z.x - ny * side * step;
                y = z.y + nx * side * step;
                self.world
                    .resolve(&mut x, &mut y, r, false, &mut self.scratch);
            } else if z.detour == 0.0 {
                z.detour_len = (z.detour_len - dt * 0.15).max(0.0);
            }
            crate::areas::clamp(z.x, z.y, &mut x, &mut y);
            // güvenli bölgeye giremez
            if self.zombie_blocked_by_safe(x, y) && !z.boss {
                return;
            }
            z.x = x;
            z.y = y;
            z.dir = dir_from_vec(nx, ny);
        }
    }
}

pub mod pet {
    //! Köpek yardımcı: oyuncuyu takip eder, yakındaki zombiye saldırır, bayılırsa 30 sn sonra döner.
    use crate::data::ZOMBIES;
    use crate::game::*;
    use crate::rpg;
    #[allow(unused_imports)]
    use crate::Hyp;

    pub const D_PET: f32 = 8.0;

    #[derive(Clone, Debug, Default)]
    pub struct Dog {
        pub x: f32,
        pub y: f32,
        pub hp: f32,
        pub dir: u8,
        pub anim: u8,
        pub anim_t: f32,
        pub atk_t: f32,
        pub dead_t: f32,
        pub flash_t: f32,
    }

    impl Game {
        pub fn update_dog(&mut self, dt: f32) {
            if !self.progress.dog_owned {
                self.dog = None;
                return;
            }
            let lv = self.progress.dog_lv;
            let max_hp = rpg::dog_hp(lv[1]) * self.progress.camp.dog();
            let (px, py) = (self.player.x, self.player.y);
            let mut d = self.dog.take().unwrap_or_else(|| Dog {
                x: px + 50.0,
                y: py + 30.0,
                hp: max_hp,
                ..Default::default()
            });
            d.anim_t += dt;
            d.flash_t = (d.flash_t - dt).max(0.0);
            d.atk_t = (d.atk_t - dt).max(0.0);
            if d.dead_t > 0.0 {
                d.dead_t -= dt;
                if d.dead_t <= 0.0 {
                    d = Dog {
                        x: px + 50.0,
                        y: py + 30.0,
                        hp: max_hp,
                        ..Default::default()
                    };
                    self.msg("Köpeğin kendine geldi");
                }
                self.dog = Some(d);
                return;
            }
            d.hp = (d.hp + rpg::dog_regen(lv[2]) * dt).min(max_hp);
            if self.player.vehicle.is_some() || self.passenger {
                // araçta oyuncuyla birlikte oturur; inince yanında belirir
                d.x = px + 50.0;
                d.y = py + 30.0;
                d.anim = Z_IDLE;
                self.dog = Some(d);
                return;
            }
            if (d.x - px).hyp(d.y - py) > 900.0 {
                d.x = px + 50.0;
                d.y = py + 30.0;
            }
            // hedef: oyuncunun yakınındaki en yakın zombi
            let mut target: Option<(usize, f32)> = None;
            for (i, z) in self.zombies.iter().enumerate() {
                if z.state == ZState::Dead || z.alpha < 0.3 {
                    continue;
                }
                if (z.x - px).hyp(z.y - py) > m(6.0) {
                    continue;
                }
                let dd = (z.x - d.x).hyp(z.y - d.y);
                if target.is_none_or(|(_, b)| dd < b) {
                    target = Some((i, dd));
                }
            }
            let (mut mx, mut my, mut speed) = (0.0f32, 0.0f32, 0.0f32);
            // zombi yoksa devlet üssünün düşman askerlerine saldırır
            let soldier = if target.is_none() {
                self.dog_soldier_target(d.x, d.y)
            } else {
                None
            };
            if let Some((si, dist)) = soldier {
                let (sx, sy) = (self.soldiers[si].x, self.soldiers[si].y);
                if dist > 46.0 {
                    mx = sx - d.x;
                    my = sy - d.y;
                    speed = m(5.2);
                    d.anim = Z_WALK;
                } else {
                    d.dir = dir_from_vec(sx - d.x, sy - d.y);
                    if d.atk_t <= 0.0 {
                        d.atk_t = 0.8;
                        d.anim = Z_ATTACK;
                        d.anim_t = 0.0;
                        let dmg = rpg::dog_damage(lv[0])
                            * self.progress.might()
                            * self.progress.camp.dog()
                            * self.rng.range(0.9, 1.1);
                        self.hurt_soldier(si, dmg, false);
                    } else if d.anim == Z_ATTACK && d.anim_t > 0.45 {
                        d.anim = Z_IDLE;
                    }
                }
            } else if let Some((i, dist)) = target {
                let (zx, zy) = (self.zombies[i].x, self.zombies[i].y);
                let reach = ZOMBIES[self.zombies[i].kind as usize].radius + 34.0;
                if dist > reach {
                    mx = zx - d.x;
                    my = zy - d.y;
                    speed = m(5.2);
                    d.anim = Z_WALK;
                } else {
                    d.dir = dir_from_vec(zx - d.x, zy - d.y);
                    if d.atk_t <= 0.0 {
                        d.atk_t = 0.8;
                        d.anim = Z_ATTACK;
                        d.anim_t = 0.0;
                        let (kx, ky) = ((zx - d.x) / dist.max(1.0), (zy - d.y) / dist.max(1.0));
                        let dmg = rpg::dog_damage(lv[0])
                            * self.progress.might()
                            * self.progress.camp.dog()
                            * self.rng.range(0.9, 1.1);
                        self.dog_hit = true;
                        self.hurt_zombie(i, dmg, false, kx, ky, false, true);
                        self.dog_hit = false;
                        // ısırılan zombi köpeğe döner
                        if let Some(z) = self.zombies.get_mut(i) {
                            z.dog_aggro = 4.0;
                        }
                    } else if d.anim == Z_ATTACK && d.anim_t > 0.45 {
                        d.anim = Z_IDLE;
                    }
                }
            } else {
                // takip: oyuncunun biraz arkasında
                let (fx, fy) = dir_vec(self.player.dir);
                let (tx, ty) = (px - fx * 60.0 + fy * 30.0, py - fy * 50.0 - fx * 30.0);
                let dist = (tx - d.x).hyp(ty - d.y);
                if dist > 40.0 {
                    mx = tx - d.x;
                    my = ty - d.y;
                    speed = if dist > 220.0 { m(6.0) } else { m(3.2) };
                    d.anim = Z_WALK;
                } else if d.anim != Z_IDLE {
                    d.anim = Z_IDLE;
                    d.anim_t = 0.0;
                }
            }
            if speed > 0.0 {
                let l = mx.hyp(my).max(1e-3);
                let (mut nx, mut ny) = (d.x + mx / l * speed * dt, d.y + my / l * speed * dt);
                self.world
                    .resolve(&mut nx, &mut ny, 12.0, true, &mut self.scratch);
                crate::areas::clamp(d.x, d.y, &mut nx, &mut ny);
                d.x = nx;
                d.y = ny;
                d.dir = dir_from_vec(mx, my);
            }
            self.dog = Some(d);
        }

        /// Zombilerin köpeğe vurduğu hasar (update_zombies toplar).
        pub fn hurt_dog(&mut self, dmg: f32) {
            if self.player.god {
                return;
            }
            let Some(d) = self.dog.as_mut() else { return };
            if d.dead_t > 0.0 {
                return;
            }
            d.hp -= dmg;
            d.flash_t = 0.12;
            let (x, y) = (d.x, d.y);
            self.events.push(Event::DogHit {
                x,
                y,
                v: dmg.round() as i32,
            });
            if d.hp <= 0.0 {
                d.dead_t = 30.0;
                d.hp = 0.0;
                self.warn("Köpeğin bayıldı, 30 sn sonra döner");
            }
        }

        /// Çizim listesi kaydı (zombi düzeniyle aynı; tür alanı köpek)
        pub fn dog_draw(&self) -> Option<(f32, [f32; STRIDE])> {
            let d = self.dog.as_ref()?;
            if d.dead_t > 0.0 || self.player.vehicle.is_some() || self.passenger {
                return None;
            }
            let lv = self.progress.dog_lv;
            let hp = d.hp / (rpg::dog_hp(lv[1]) * self.progress.camp.dog());
            let avg = (lv[0] as f32 + lv[1] as f32 + lv[2] as f32) / 3.0;
            Some((
                d.y,
                [
                    D_PET,
                    0.0,
                    d.x,
                    d.y,
                    d.dir as f32,
                    d.anim as f32,
                    d.anim_t,
                    if d.flash_t > 0.0 { 1.0 } else { 0.0 },
                    hp,
                    avg.round().max(1.0),
                    1.0,
                    0.0,
                ],
            ))
        }

        pub fn dog_buy(&mut self) -> Result<String, String> {
            if self.progress.dog_owned {
                return Err("Zaten bir köpeğin var".into());
            }
            if !self.near_npc(5) {
                return Err("Köpek yalnızca barınaktaki Eğitmen Jack'ten alınır".into());
            }
            if self.progress.gold < rpg::DOG_PRICE {
                return Err(format!("{} altın gerekli", rpg::DOG_PRICE));
            }
            self.progress.gold -= rpg::DOG_PRICE;
            self.progress.dog_owned = true;
            self.story_event(crate::story::Ev::Dog);
            Ok("Yeni dostun seninle! Köpek seni takip edecek.".into())
        }

        pub fn dog_upgrade(&mut self, stat: usize) -> Result<String, String> {
            if !self.progress.dog_owned {
                return Err("Önce barınaktaki Eğitmen Jack'ten bir köpek al".into());
            }
            if !self.near_npc(5) {
                return Err("Köpek geliştirme barınaktaki Eğitmen Jack'te yapılır".into());
            }
            let lv = *self.progress.dog_lv.get(stat).ok_or("Geçersiz")?;
            if lv >= rpg::DOG_MAX {
                return Err("En yüksek seviyede".into());
            }
            let cost = rpg::dog_upgrade_cost(lv);
            if self.progress.gold < cost {
                return Err(format!("{cost} altın gerekli"));
            }
            self.progress.gold -= cost;
            self.progress.dog_lv[stat] += 1;
            if stat == 1 {
                if let Some(d) = self.dog.as_mut() {
                    d.hp = rpg::dog_hp(self.progress.dog_lv[1]) * self.progress.camp.dog();
                }
            }
            Ok(format!("Köpek {} seviye {}", rpg::DOG_STATS[stat], lv + 1))
        }
    }
}

#[cfg(test)]
mod tests {
    use crate::data::ZKind;
    use crate::game::*;
    use crate::Hyp;
    use crate::Progress;

    fn arena() -> Game {
        let mut g = Game::new(7, Progress::default(), 1);
        g.zombies.clear();
        // kamptan uzak, açık yer
        (g.player.x, g.player.y) = (g.player.x + 1500.0, g.player.y - 600.0);
        g
    }

    fn strike(charge: bool) -> f32 {
        let mut g = arena();
        let (x, y) = (g.player.x, g.player.y);
        g.spawn_zombie_at(ZKind::Tank, 5, x + 70.0, y);
        let hp = g.zombies[0].hp;
        for _ in 0..30 {
            g.step(
                1.0 / 60.0,
                Input {
                    charging: charge,
                    ..Default::default()
                },
            );
            (g.zombies[0].x, g.zombies[0].y) = (x + 70.0, y);
        }
        for _ in 0..14 {
            g.step(
                1.0 / 60.0,
                Input {
                    atk_x: 1.0,
                    attacking: true,
                    ..Default::default()
                },
            );
            (g.zombies[0].x, g.zombies[0].y) = (x + 70.0, y);
        }
        hp - g.zombies[0].hp
    }

    /// Yumruğuyla yeni gelen oyuncu, kampın hemen dışında ilk görevini (3 zombi) ölmeden bitirebilir
    #[test]
    fn a_newcomer_survives_the_first_hunt() {
        let (mut out, mut died) = (Vec::new(), 0);
        for seed in 0..16u64 {
            let mut g = Game::new(seed, crate::Progress::default(), 1);
            let a = seed as f32 * std::f32::consts::TAU / 16.0;
            let (cx, cy) = crate::world::CAMP;
            let far = crate::world::CAMP_R + 5.0 * crate::world::TILE;
            (g.player.x, g.player.y) = (cx + a.cos() * far, cy + a.sin() * far);
            let (mut t, start) = (0.0, g.progress.kills);
            while t < 240.0 && !g.player.dead && g.progress.kills - start < 3 {
                let (px, py) = (g.player.x, g.player.y);
                let near = g
                    .zombies
                    .iter()
                    .filter(|z| z.state != ZState::Dead)
                    .map(|z| (z.x - px, z.y - py))
                    .min_by(|a, b| a.0.hyp(a.1).total_cmp(&b.0.hyp(b.1)));
                let (dx, dy) = near.unwrap_or((a.cos(), a.sin()));
                let d = dx.hyp(dy).max(1.0);
                let go = if d > 70.0 {
                    (dx / d, dy / d)
                } else {
                    (0.0, 0.0)
                };
                let ready = d < 110.0;
                g.step(
                    1.0 / 30.0,
                    crate::game::Input {
                        move_x: go.0,
                        move_y: go.1,
                        atk_x: dx / d,
                        atk_y: dy / d,
                        attacking: ready,
                        ..Default::default()
                    },
                );
                t += 1.0 / 30.0;
            }
            died += g.player.dead as u32;
            out.push((t as i32, g.progress.kills - start, g.player.hp as i32));
        }
        println!("SV yeni oyuncu: {died}/16 öldü {out:?}");
        assert!(
            died <= 2,
            "yeni oyuncu ilk görevde ölüyor: {died}/16 {out:?}"
        );
    }

    #[test]
    fn a_charged_blow_hits_harder() {
        let (light, heavy) = (strike(false), strike(true));
        assert!(light > 0.0, "{light}");
        assert!(heavy > light * 1.6, "{light} {heavy}");
    }

    /// Bir saatlik av (220 ölü, 10 sandık): çantaya giren her şey tüccara satılırsa kazanılan altın ve aynı saatin onarım bedeli
    fn hour(level: u32, at: (f32, f32), gear: [&str; 5]) -> (u32, u32) {
        let mut p = Progress {
            level,
            ..Default::default()
        };
        [
            p.eq.weapon,
            p.eq.helmet,
            p.eq.jacket,
            p.eq.pants,
            p.eq.boots,
        ] = gear.map(String::from);
        let mut g = Game::new(11, p, 1);
        let (x, y) = (at.0 * crate::world::TILE, at.1 * crate::world::TILE);
        let zone = g.world.zone(x, y);
        g.drops.clear();
        let (power, rate) = (
            g.weapon().damage * g.progress.might() * 1.6,
            g.weapon().pierce.max(1) as f32,
        );
        let mut swings = 0.0;
        for k in 0..220u32 {
            let spawns = zone.spawns();
            let total: u32 = spawns.iter().map(|s| s.1).sum();
            let mut r = k * 7919 % total;
            let kind = spawns
                .iter()
                .find(|s| {
                    if r < s.1 {
                        true
                    } else {
                        r -= s.1;
                        false
                    }
                })
                .unwrap()
                .0;
            let z = g.make_zombie(kind, level, x, y);
            swings += (z.hp / power).ceil() / rate.min(1.5);
            g.kill_rewards(z);
        }
        for _ in 0..10 {
            g.crate_loot(x, y, zone, false);
        }
        let sale: u32 = g
            .drops
            .iter()
            .map(|d| g.sell_price(d.item as usize) * d.count)
            .sum();
        let worn = |hits: f32, id: &str| {
            Game::repair_cost(
                crate::data::item_index(id).unwrap(),
                1000u16.saturating_sub(hits as u16),
            )
        };
        // zırha bu saatte ortalama 180 darbe gelir
        let repair =
            worn(swings, gear[0]) + gear[1..].iter().map(|id| worn(180.0, id)).sum::<u32>();
        (sale, repair)
    }

    #[test]
    fn an_hour_of_play_pays_its_way() {
        let rows = [
            (
                6,
                (170.0, 250.0),
                [
                    "w_bat",
                    "helm_basic",
                    "jacket_basic",
                    "pants_basic",
                    "boots_basic",
                ],
            ),
            (
                18,
                (200.0, 70.0),
                [
                    "w_handaxe",
                    "helm_police",
                    "jacket_police",
                    "pants_police",
                    "boots_police",
                ],
            ),
            (
                32,
                (280.0, 460.0),
                [
                    "w_katana",
                    "helm_military",
                    "jacket_military",
                    "pants_military",
                    "boots_military",
                ],
            ),
            (
                47,
                (490.0, 490.0),
                [
                    "w_katana",
                    "helm_titan",
                    "jacket_titan",
                    "pants_titan",
                    "boots_titan",
                ],
            ),
        ];
        // plandaki saatlik kazanç; günde bir buçuk saat oynayanın günlük, haftalık ve sezon görevleri de içinde
        let aim = [1900.0, 4000.0, 5300.0, 8000.0];
        let quests = |level: u32| {
            (3 * crate::progress::quest_gold(level, 140)) as f32 / 1.5
                + crate::data::WEEKLY_POOL
                    .iter()
                    .map(|q| crate::progress::quest_gold(level, q.gold))
                    .sum::<u32>() as f32
                    / 10.5
                + (7 * crate::progress::quest_gold(level, 3000)) as f32 / 45.0
        };
        let out: Vec<_> = rows
            .iter()
            .zip(aim)
            .map(|((level, at, gear), aim)| {
                let (sale, repair) = hour(*level, *at, *gear);
                (
                    *level,
                    sale,
                    repair,
                    quests(*level) as u32,
                    (sale as f32 + quests(*level)) / aim,
                    repair as f32 / sale as f32,
                )
            })
            .collect();
        for r in &out {
            assert!((0.75..1.25).contains(&r.4), "kazanç hedeften uzak: {out:?}");
            assert!(r.5 < 0.25, "onarım satışı yutuyor: {out:?}");
        }
    }

    /// Seviyesine uygun donanım: (silah, kask, ceket, pantolon, bot), ağaç düğümleri
    fn kit(level: u32, weapon: &str) -> Progress {
        let set = match level {
            0..=11 => "basic",
            12..=26 => "police",
            27..=39 => "military",
            _ => "titan",
        };
        let own = (level as usize / 2).min(15) as u16;
        let mut p = Progress {
            level,
            tree: (28..28 + own).chain(55..55 + own).collect(),
            ..Default::default()
        };
        [p.eq.helmet, p.eq.jacket, p.eq.pants, p.eq.boots] =
            ["helm", "jacket", "pants", "boots"].map(|k| format!("{k}_{set}"));
        p.eq.weapon = weapon.into();
        p
    }

    /// İki dakikalık gerçek av: en yakına gider, silahının menzilinden vurur. (dakikada ölü, dakikada yitirilen canın yüzdesi)
    fn hunt(seed: u64, level: u32, weapon: &str, at: (f32, f32)) -> (f32, f32) {
        let mut g = Game::new(seed, kit(level, weapon), 1);
        (g.player.x, g.player.y) = (at.0 * crate::world::TILE, at.1 * crate::world::TILE);
        let full = g.progress.max_hp();
        let w = g.weapon();
        let (gun, reach) = (w.mag > 0, m(w.range_m));
        let (start, mut lost, mut t) = (g.progress.kills, 0.0f32, 0.0f32);
        // önüne ağaç ya da duvar çıkınca yanından dolanır
        let (mut last, mut around, mut scratch) = ((0.0f32, 0.0f32), 0.0f32, Vec::new());
        while t < 120.0 {
            g.player.hp = full;
            let (px, py) = (g.player.x, g.player.y);
            let near = g
                .zombies
                .iter()
                .filter(|z| z.state != ZState::Dead)
                .map(|z| (z.x - px, z.y - py))
                .min_by(|a, b| a.0.hyp(a.1).total_cmp(&b.0.hyp(b.1)));
            let (dx, dy) = near.unwrap_or(((t * 0.2).cos() * 900.0, (t * 0.2).sin() * 900.0));
            let d = dx.hyp(dy).max(1.0);
            // duvarın arkasındakine ateş edilmez, yanına gidilir
            let clear = !gun
                || (1..(d / 24.0) as i32).all(|k| {
                    g.world
                        .solid_at(
                            px + dx / d * k as f32 * 24.0,
                            py - 20.0 + dy / d * k as f32 * 24.0,
                            &mut scratch,
                        )
                        .is_none()
                });
            let go = if !clear {
                1.0
            } else if gun && d < m(3.0) {
                -1.0
            } else if d > if gun { reach * 0.7 } else { reach * 0.8 } {
                1.0
            } else {
                0.0
            };
            let hit = clear && near.is_some() && d < if gun { reach * 0.95 } else { reach + 40.0 };
            if go != 0.0 && around <= 0.0 && (px - last.0).hyp(py - last.1) < 1.5 {
                around = 0.9;
            }
            (last, around) = ((px, py), around - 1.0 / 30.0);
            let (gx, gy) = if around > 0.0 {
                (dx * 0.25 - dy, dy * 0.25 + dx)
            } else {
                (dx, dy)
            };
            g.step(
                1.0 / 30.0,
                Input {
                    move_x: gx / d * go,
                    move_y: gy / d * go,
                    atk_x: dx / d,
                    atk_y: dy / d,
                    attacking: hit,
                    ..Default::default()
                },
            );
            g.pending_scene = None;
            lost += (full - g.player.hp).max(0.0);
            if g.player.dead {
                g.respawn(false);
                (g.player.x, g.player.y) = (px, py);
            }
            t += 1.0 / 30.0;
        }
        ((g.progress.kills - start) as f32 / 2.0, lost / full * 50.0)
    }

    #[test]
    fn every_weapon_earns_its_place() {
        let grounds: [(u32, (f32, f32), &[&str]); 4] = [
            (6, (206.0, 284.0), &["", "w_bat", "w_knife", "w_glock"]),
            (
                18,
                (200.0, 70.0),
                &[
                    "",
                    "w_bat",
                    "w_knife",
                    "w_handaxe",
                    "w_uzi",
                    "w_effigy",
                    "w_ak47",
                ],
            ),
            (
                32,
                (280.0, 460.0),
                &[
                    "",
                    "w_handaxe",
                    "w_katana",
                    "w_effigy",
                    "w_uzi",
                    "w_ak47",
                    "w_sniper",
                    "w_rpg",
                    "ev_pack_weapon",
                    "ev_titan_weapon",
                ],
            ),
            (
                47,
                (490.0, 490.0),
                &[
                    "",
                    "w_katana",
                    "w_effigy",
                    "w_ak47",
                    "w_sniper",
                    "w_rpg",
                    "ev_blood_weapon",
                    "ev_base_weapon",
                    "ev_scrap_weapon",
                    "ev_breath_weapon",
                ],
            ),
        ];
        let mut weak = Vec::new();
        for (level, at, list) in grounds {
            let mut bare = 0.0;
            for w in list {
                // ilk seviyelerde av çabuk ölür, farkı yol belirler: ortalama çok koşudan alınır
                let tries = if level < 10 { 30 } else { 4 };
                let (k, h) = (0..tries)
                    .map(|s| hunt(s, level, w, at))
                    .fold((0.0, 0.0), |a, r| {
                        (a.0 + r.0 / tries as f32, a.1 + r.1 / tries as f32)
                    });
                if w.is_empty() {
                    bare = k;
                    continue;
                }
                let gun = crate::data::WEAPONS
                    .iter()
                    .any(|d| d.item == *w && d.mag > 0);
                // yakın dövüş hızlı ama can yakar; ateşli silah yavaş ama güvenlidir. Hiçbiri yumruğun gerisinde kalmaz
                // ve plandaki saatte 220 ölüye yeter
                if k < bare * if gun { 0.95 } else { 1.15 }
                    || k < 3.7
                    || gun && h > 260.0 && h > k * 62.0
                {
                    weak.push(format!(
                        "Sv {level} {w}: dakikada {k} ölü (yumruk {bare}), canın %{h:.0}'i"
                    ));
                }
            }
        }
        assert!(weak.is_empty(), "{weak:#?}");
    }

    #[test]
    fn supporters_help_and_a_heavy_blow_breaks_the_shield() {
        let mut g = arena();
        let (x, y) = (g.player.x, g.player.y);
        g.player.god = true;
        let guard = crate::data::SPECIES
            .iter()
            .position(|s| s.id == "ashwraith")
            .unwrap() as u8
            + 1;
        g.spawn_zombie_at(ZKind::Walker, 5, x + 200.0, y);
        let z = g.make_species(guard, 5, x + 260.0, y);
        g.zombies.push(z);
        for z in g.zombies.iter_mut() {
            z.state = ZState::Chase;
        }
        for _ in 0..60 * 4 {
            g.step(1.0 / 60.0, Input::default());
        }
        assert!(g.zombies[0].guard_t > 0.0);
        let hp = g.zombies[0].hp;
        g.hurt_zombie(0, 10.0, false, 1.0, 0.0, false, true);
        assert!((hp - g.zombies[0].hp - 3.4).abs() < 0.01);
        g.hurt_zombie(0, 10.0, false, 1.0, 0.0, true, true);
        assert!(g.zombies[0].guard_t == 0.0);
    }

    /// Balta kalkanı sıradan vuruşta kırar; sopa kalabalıkta sertleşir
    #[test]
    fn weapon_families_differ() {
        let mut g = arena();
        g.progress.eq.weapon = "w_hatchet".into();
        g.player.dir = 2;
        let (fx, fy) = dir_vec(2);
        let (x, y) = (g.player.x, g.player.y);
        g.spawn_zombie_at(ZKind::Walker, 40, x + fx * 40.0, y + fy * 40.0);
        g.zombies[0].guard_t = 5.0;
        g.melee_hit(20.0, m(2.0), 0.9, 0.0);
        assert_eq!(g.zombies[0].guard_t, 0.0);
        assert_eq!(
            crate::data::style(
                crate::data::WEAPONS
                    .iter()
                    .find(|w| w.item == "w_katana")
                    .unwrap()
            ),
            crate::data::Style::Blade
        );
        assert_eq!(
            crate::data::style(
                crate::data::WEAPONS
                    .iter()
                    .find(|w| w.item == "w_bat")
                    .unwrap()
            ),
            crate::data::Style::Blunt
        );
    }

    #[test]
    fn a_timed_roll_guarantees_a_critical() {
        let mut g = arena();
        assert!(g.start_roll().is_ok());
        g.damage_player(10.0);
        assert!(g.player.counter_t > 0.0);
        assert!(g.roll_crit());
        assert!(g.player.counter_t == 0.0);
    }

    /// Önünde zombi, arkasında ağaç: verilen seviyede bir savuruş
    fn fell(level: u32, weapon: &str) -> (bool, usize) {
        let mut g = arena();
        g.progress.level = level;
        g.progress.eq.weapon = weapon.into();
        let (px, py) = (g.player.x, g.player.y);
        g.player.dir = 2;
        let (fx, fy) = dir_vec(2);
        let z = g.make_zombie(ZKind::Walker, level, px + fx * 60.0, py + fy * 60.0);
        g.zombies.push(z);
        g.world.push(
            "oak0",
            crate::world::Kind::Tree,
            px + fx * 110.0,
            py + fy * 110.0,
            crate::world::Shape::Circle(18.0),
            500.0,
            0.0,
        );
        g.world.build_grid();
        let tree = g.world.statics.len() - 1;
        g.melee_hit(20.0, m(2.0), 0.9, 0.0);
        (g.world.statics[tree].broken, g.falling.len())
    }

    /// Güçlü kahraman dövüşürken ağaçları biçer, yeni başlayan yalnız sarsar; devrilen gövde altındakini ezer
    #[test]
    fn a_strong_hero_fells_trees_in_a_fight() {
        assert_eq!(
            fell(3, "w_katana"),
            (false, 0),
            "yeni başlayan ağaç devirdi"
        );
        assert_eq!(fell(40, "w_katana"), (true, 1), "kılıç ağacı biçmedi");
        let mut g = arena();
        let (x, y) = (g.player.x, g.player.y);
        for dx in [150.0, -150.0] {
            let z = g.make_zombie(ZKind::Walker, 1, x + dx, y);
            g.zombies.push(z);
        }
        let hp = g.zombies[1].hp;
        g.falling.push(crate::game::Falling {
            x,
            y,
            d: 1.0,
            t: 0.1,
            dmg: 500.0,
        });
        g.update_falling(0.2);
        assert!(
            g.zombies[0].state == ZState::Dead && g.zombies[1].hp == hp,
            "gövde yanlış yere düştü"
        );
    }
}
