//! Suyun fiziği: göl ve nehir yüzeyi, oyuncunun çevresinde duran bir ızgarada dalga denklemiyle hesaplanır. Dalga derinde hızlı,
//! kıyıda yavaş gider; bu yüzden kıyıya yaklaşınca sıklaşır, dikleşir, kırılır ve köpürür. Rüzgâr dalgayı büyütür, fırtına
//! tepeleri devirir; patlama, adım, olta ve yağmur halka açar, halka kıyıdan döner. Ekran yalnız sonucu okur ([`Water::picture`]).

/// Izgaranın eni, boyu ve bir gözünün dünya pikseli
pub const WIDE: usize = 112;
pub const TALL: usize = 72;
pub const CELL: f32 = 18.0;
/// Hesap adımı (sn): en hızlı dalga bir adımda gözün dörtte birinden az yol alır
const TICK: f32 = 1.0 / 32.0;
/// Izgara bu kadar gözde bir kayar
const SHIFT: i32 = 8;
/// Derinliğin karesel hıza katkısı ve hızın üst sınırı (dünya pikseli/sn)
const PULL: f32 = 420.0;
const FAST: f32 = 200.0;

pub struct Water {
    /// ızgaranın sol üst gözü (dünyada göz sırası)
    x0: i32,
    y0: i32,
    placed: bool,
    /// kıyıya uzaklık (artı su, eksi kara), yükseklik, hız, köpük
    depth: Vec<f32>,
    level: Vec<f32>,
    speed: Vec<f32>,
    foam: Vec<f32>,
    /// komşu ortalaması için geçici alan
    next: Vec<f32>,
    wet: usize,
    time: f32,
    left: f32,
    /// rüzgârın yavaş izlediği dalga gücü (0 durgun, 1 fırtına)
    swell: f32,
    seed: u32,
}

impl Default for Water {
    fn default() -> Self {
        let field = || vec![0.0; WIDE * TALL];
        Water {
            x0: 0,
            y0: 0,
            placed: false,
            depth: vec![-1.0e6; WIDE * TALL],
            level: field(),
            speed: field(),
            foam: field(),
            next: field(),
            wet: 0,
            time: 0.0,
            left: 0.0,
            swell: 0.12,
            seed: 0x9E37_79B9,
        }
    }
}

impl Water {
    /// Izgarayı bakılan yere taşır; [depth] dünyadaki noktanın kıyıya uzaklığıdır. Yeni açılan gözler durgun sudur.
    pub fn follow(&mut self, x: f32, y: f32, depth: impl Fn(f32, f32) -> f32) {
        let snap = |v: f32, size: usize| {
            ((v / CELL).floor() as i32 - size as i32 / 2).div_euclid(SHIFT) * SHIFT
        };
        let (nx, ny) = (snap(x, WIDE), snap(y, TALL));
        if self.placed && (nx, ny) == (self.x0, self.y0) {
            return;
        }
        let (dx, dy) = if self.placed {
            (nx - self.x0, ny - self.y0)
        } else {
            (i32::MAX / 2, 0)
        };
        (self.x0, self.y0, self.placed) = (nx, ny, true);
        for (f, new) in [
            (&mut self.level, 0.0),
            (&mut self.speed, 0.0),
            (&mut self.foam, 0.0),
            (&mut self.depth, f32::NAN),
        ] {
            self.next.fill(new);
            for j in 0..TALL as i32 {
                for i in 0..WIDE as i32 {
                    let (a, b) = (i.saturating_add(dx), j.saturating_add(dy));
                    if (0..WIDE as i32).contains(&a) && (0..TALL as i32).contains(&b) {
                        self.next[j as usize * WIDE + i as usize] =
                            f[b as usize * WIDE + a as usize];
                    }
                }
            }
            std::mem::swap(f, &mut self.next);
        }
        self.wet = 0;
        for j in 0..TALL {
            for i in 0..WIDE {
                let d = &mut self.depth[j * WIDE + i];
                if d.is_nan() {
                    *d = depth(
                        (nx + i as i32) as f32 * CELL + CELL * 0.5,
                        (ny + j as i32) as f32 * CELL + CELL * 0.5,
                    );
                }
                self.wet += (*d > 0.0) as usize;
            }
        }
    }

    /// Görünen yerde su var mı
    pub fn near(&self) -> bool {
        self.wet > 0
    }

    /// Dalganın gücü (0 durgun, 1 fırtına)
    pub fn swell(&self) -> f32 {
        self.swell
    }

    /// Zamanı ilerletir. [wind] 0-1, [storm] 0-1 fırtınanın gücü, [rain] 0-1; [ice] donmuşsa yüzey durur
    pub fn update(&mut self, dt: f32, wind: f32, storm: f32, rain: f32, ice: bool) {
        let want = if ice {
            0.0
        } else {
            (0.10 + wind * 0.38 + storm * 0.62).min(1.0)
        };
        self.swell += (want - self.swell) * (dt * 0.6).min(1.0);
        if self.wet == 0 {
            return;
        }
        if ice {
            if self.swell > 0.0 {
                self.level.fill(0.0);
                self.speed.fill(0.0);
                self.foam.fill(0.0);
            }
            return;
        }
        self.left = (self.left + dt).min(TICK * 4.0);
        while self.left >= TICK {
            self.left -= TICK;
            self.tick(rain);
        }
    }

    fn tick(&mut self, rain: f32) {
        self.time += TICK;
        let (t, swell) = (self.time, self.swell);
        // yağmur damlaları küçük halkalar açar
        for _ in 0..(rain * 10.0) as usize {
            self.seed = self
                .seed
                .wrapping_mul(1_664_525)
                .wrapping_add(1_013_904_223);
            let i = (self.seed >> 8) as usize % (WIDE * TALL);
            if self.depth[i] > 8.0 {
                self.speed[i] -= 1.6;
            }
        }
        // dalgaların evresi sütun ve satırda ayrı hesaplanır: göz başına sinüs alınmaz
        let turn = |on: &mut [(f32, f32)], from: i32, k: f32, t: f32| {
            for (i, o) in on.iter_mut().enumerate() {
                *o = ((from + i as i32) as f32 * CELL * k + t).sin_cos();
            }
        };
        let (mut across, mut down) = ([[(0.0, 0.0); WIDE]; 3], [[(0.0, 0.0); TALL]; 3]);
        // iki rüzgâr dalgası ve suyun üstünde yürüyen esinti (rüzgâr her yerde aynı esmez)
        for (n, (kx, ky, w)) in [
            (0.0330, 0.0120, -6.6),
            (0.0450, -0.0260, -9.6),
            (0.0031, 0.0049, -0.9),
        ]
        .into_iter()
        .enumerate()
        {
            turn(&mut across[n], self.x0, kx, t * w);
            turn(&mut down[n], self.y0, ky, 0.0);
        }
        let wave = |n: usize, i: usize, j: usize| {
            across[n][i].0 * down[n][j].1 + across[n][i].1 * down[n][j].0
        };
        let k = TICK / (CELL * CELL);
        for j in 0..TALL {
            for i in 0..WIDE {
                let at = j * WIDE + i;
                let d = self.depth[at];
                if d <= 0.0 {
                    continue;
                }
                let h = self.level[at];
                // iki göz arasındaki çekim: sığda yavaş, derinde hızlı; tepe çukurdan hızlı gider, dalga öne devrilir.
                // Kara gözü dalgayı geri çevirir
                let side = |on: bool, o: usize| {
                    if !on || self.depth[o] <= 0.0 {
                        return 0.0;
                    }
                    let n = self.level[o];
                    (PULL * ((d + self.depth[o]) * 0.5 + 5.0 + (h + n) * 6.0).max(4.0))
                        .min(FAST * FAST)
                        * (n - h)
                };
                let pull = side(i > 0, at.wrapping_sub(1))
                    + side(i + 1 < WIDE, at + 1)
                    + side(j > 0, at.wrapping_sub(WIDE))
                    + side(j + 1 < TALL, at + WIDE);
                let gust = 0.65 + 0.35 * wave(2, i, j);
                // kıyıya yürüyen ölü dalga: evresi derinlikle ilerler, her kıyıya kıyının kendi yönünden vurur
                let surge = saw(d * 0.0340 + t * 5.4 + wave(2, i, j) * 1.6);
                let push = (wave(0, i, j) * 1.5 + wave(1, i, j) * 1.2 + surge * 1.3)
                    * swell
                    * gust
                    * (d / 46.0).min(1.0);
                // kıyıda dalga yorulur, ızgaranın kenarında söner (dışarıdan yansıma gelmesin)
                let rim = (i.min(WIDE - 1 - i).min(j).min(TALL - 1 - j)) as f32;
                let drag =
                    0.55 + (1.0 - d / 34.0).max(0.0) * 2.6 + (1.0 - rim / 5.0).max(0.0) * 5.0;
                let v = &mut self.speed[at];
                *v = (*v + pull * k + (push * 5.2 - h * 0.8) * TICK) * (1.0 - drag * TICK);
            }
        }
        for at in 0..WIDE * TALL {
            if self.depth[at] > 0.0 {
                self.level[at] = (self.level[at] + self.speed[at] * TICK).clamp(-1.2, 1.8);
            }
        }
        self.shore_and_foam();
    }

    /// Kırılan dalganın köpüğü ve kıyıya tırmanan su
    fn shore_and_foam(&mut self) {
        let fade = 1.0 - TICK * (1.15 - 0.45 * self.swell);
        for j in 0..TALL {
            for i in 0..WIDE {
                let at = j * WIDE + i;
                let d = self.depth[at];
                let depth = &self.depth;
                let around = |f: &[f32], wet: bool| {
                    let (mut sum, mut n) = (0.0f32, 0.0f32);
                    for (on, o) in [
                        (i > 0, at.wrapping_sub(1)),
                        (i + 1 < WIDE, at + 1),
                        (j > 0, at.wrapping_sub(WIDE)),
                        (j + 1 < TALL, at + WIDE),
                    ] {
                        if on && (!wet || depth[o] > d) {
                            (sum, n) = (sum + f[o], n + 1.0);
                        }
                    }
                    if n > 0.0 {
                        sum / n
                    } else {
                        0.0
                    }
                };
                if d <= 0.0 {
                    // karada su, yanındaki daha derin gözün yüksekliğiyle tırmanır ve ağır ağır çekilir
                    if d > -60.0 {
                        let up = around(&self.level, true) * 0.94;
                        self.level[at] +=
                            (up - self.level[at]) * if up > self.level[at] { 0.5 } else { 0.10 };
                        self.next[at] =
                            (self.foam[at].max(around(&self.foam, true) * 0.9)) * (fade - 0.01);
                    } else {
                        self.next[at] = 0.0;
                    }
                    continue;
                }
                let h = self.level[at];
                // sığda dalganın boyu suyun derinliğini aşınca kırılır; fırtınada açıkta da tepeler devrilir
                let room = 0.05 + d / 80.0;
                let surf = ((h - room) * 5.0).clamp(0.0, 1.0) * (1.0 - d / 80.0).max(0.0);
                let cap = ((h - 0.88) * 3.0).clamp(0.0, 1.0)
                    * ((self.swell - 0.55) * 2.2).clamp(0.0, 1.0);
                let old = self.foam[at] + (around(&self.foam, false) - self.foam[at]) * 0.05;
                self.next[at] = (old * fade + (surf * 5.5 + cap * 2.2) * TICK).min(1.0);
            }
        }
        std::mem::swap(&mut self.foam, &mut self.next);
    }

    fn cell(&self, x: f32, y: f32) -> Option<usize> {
        let (i, j) = (
            (x / CELL).floor() as i32 - self.x0,
            (y / CELL).floor() as i32 - self.y0,
        );
        ((0..WIDE as i32).contains(&i) && (0..TALL as i32).contains(&j))
            .then(|| j as usize * WIDE + i as usize)
    }

    /// Suya vuran şey: [r] yarıçapında çukur açar ([force] artı bastırır, eksi kaldırır), köpürtür
    pub fn hit(&mut self, x: f32, y: f32, r: f32, force: f32) {
        let r = r.max(CELL * 0.8);
        let reach = (r * 1.6 / CELL).ceil() as i32;
        for j in -reach..=reach {
            for i in -reach..=reach {
                let (px, py) = (x + i as f32 * CELL, y + j as f32 * CELL);
                let Some(at) = self.cell(px, py) else {
                    continue;
                };
                if self.depth[at] <= 0.0 {
                    continue;
                }
                let k = (i as f32).hypot(j as f32) * CELL / r;
                let k = (-k * k * 1.6).exp();
                self.speed[at] -= force * k;
                self.foam[at] = (self.foam[at] + (force.abs() * 0.10 * k).min(0.8)).min(1.0);
            }
        }
    }

    /// Yüzeyin yüksekliği (yüzen şeyler bununla iner kalkar)
    pub fn height(&self, x: f32, y: f32) -> f32 {
        self.cell(x, y).map_or(0.0, |at| self.level[at])
    }

    /// Yüzeyin resmi (RGBA): yükseklik, sağa ve aşağı eğim (128 düz), köpük. Döner: ızgaranın dünyadaki sol üstü ve ölçüsü
    pub fn picture(&self, out: &mut [u8]) -> [f32; 4] {
        let byte = |v: f32| (128.0 + v * 127.0).clamp(0.0, 255.0) as u8;
        for (at, p) in out
            .as_chunks_mut::<4>()
            .0
            .iter_mut()
            .take(WIDE * TALL)
            .enumerate()
        {
            let (i, j) = (at % WIDE, at / WIDE);
            let l = |i: usize, j: usize| self.level[j * WIDE + i];
            p[0] = byte(self.level[at] * 0.5);
            p[1] = byte((l((i + 1).min(WIDE - 1), j) - l(i.saturating_sub(1), j)) * 0.9);
            p[2] = byte((l(i, (j + 1).min(TALL - 1)) - l(i, j.saturating_sub(1))) * 0.9);
            p[3] = (self.foam[at] * 255.0) as u8;
        }
        [
            self.x0 as f32 * CELL,
            self.y0 as f32 * CELL,
            WIDE as f32 * CELL,
            TALL as f32 * CELL,
        ]
    }
}

/// Sinüse yakın, ucuz dalga (iki parabol)
fn saw(phase: f32) -> f32 {
    let p = phase / std::f32::consts::TAU;
    let x = (p - p.floor()) * 2.0 - 1.0;
    4.0 * x * (x.abs() - 1.0)
}

#[cfg(test)]
mod tests {
    use super::*;

    /// Yuvarlak göl: ortası (0, 0), yarıçapı 500
    fn lake(x: f32, y: f32) -> f32 {
        500.0 - x.hypot(y)
    }

    fn run(wind: f32, storm: f32, secs: f32) -> Water {
        let mut w = Water::default();
        w.follow(0.0, 0.0, lake);
        for _ in 0..(secs * 32.0) as usize {
            w.update(TICK, wind, storm, storm, false);
        }
        w
    }

    fn mean(w: &Water, from: f32, to: f32, f: impl Fn(usize) -> f32) -> f32 {
        let at: Vec<usize> = (0..WIDE * TALL)
            .filter(|&i| (from..to).contains(&w.depth[i]))
            .collect();
        at.iter().map(|&i| f(i)).sum::<f32>() / at.len() as f32
    }

    #[test]
    fn storm_raises_waves_and_foam_gathers_at_the_shore() {
        let (calm, storm) = (run(0.1, 0.0, 40.0), run(0.9, 1.0, 40.0));
        let size = |w: &Water| mean(w, 60.0, 600.0, |i| w.level[i].abs());
        assert!(
            size(&storm) > size(&calm) * 2.5,
            "{} {}",
            size(&calm),
            size(&storm)
        );
        assert!(storm.level.iter().all(|h| h.is_finite() && h.abs() <= 1.8));
        let foam = |w: &Water, a, b| mean(w, a, b, |i| w.foam[i]);
        assert!(foam(&calm, 1.0, 30.0) > foam(&calm, 100.0, 600.0) * 3.0);
        assert!(foam(&storm, 1.0, 30.0) > foam(&calm, 1.0, 30.0) * 1.5);
    }

    #[test]
    fn a_hit_travels_as_a_ring_and_dies() {
        let mut w = Water::default();
        w.follow(0.0, 0.0, lake);
        w.swell = 0.0;
        w.hit(0.0, 0.0, 40.0, 12.0);
        let far = w.cell(260.0, 0.0).unwrap();
        let mut top = 0.0f32;
        for _ in 0..120 {
            w.tick(0.0);
            top = top.max(w.level[far].abs());
        }
        assert!(top > 0.01, "halka ulaşmadı: {top}");
    }

    #[test]
    fn following_keeps_the_waves_in_place() {
        let mut w = run(0.6, 0.3, 10.0);
        let (x, y) = (90.0, 45.0);
        let was = w.height(x, y);
        w.follow(400.0, 100.0, lake);
        assert_eq!(w.height(x, y), was);
    }

    #[test]
    fn ice_stops_the_water() {
        let mut w = run(0.6, 0.3, 5.0);
        w.update(TICK, 0.6, 0.0, 0.0, true);
        assert!(w.level.iter().all(|h| *h == 0.0));
    }
}
