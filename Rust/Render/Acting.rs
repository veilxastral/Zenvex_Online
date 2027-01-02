//! Oyunculuk: çizimdeki kişinin yüzü, saçı, pelerini ve sahnedeki hamleleri.
//! Yüz: dudaklar, çene, kaşlar, göz kapakları ve bakış ayrı ayrı oynar; konuşmanın her sesi kendi ağız biçimini alır.
//! Saç ve kumaş: kökü bedene bağlı yaylı zincirler; baş dönünce geride kalır, rüzgârda ve patlamada savrulur.
//! Ölçü: resmin eni 1; y aşağı doğru artar.

use crate::film::smooth;
use std::f32::consts::{PI, TAU};

/// Yüzü oynatan gölgelendirici parçası: çizimdeki noktadan geriye gider, açılan ağzın içini kendisi boyar
pub const FACE: &str = "\
uniform vec4 face[6]; uniform vec4 pose[3]; uniform vec4 sheet;
vec4 hollow; float dark;
// kaş: kalkar, iner; artı çatma iç uçları indirip yaklaştırır, eksi çatma iç uçları kaldırır
vec2 brow(vec2 p, vec2 at, float side, float lift) {
  float r = face[5].x; vec2 v = (p - at) / vec2(r * 1.35, r * 0.95); float g = exp(-dot(v, v));
  float inner = clamp(v.x * side * 1.3, -1.0, 1.0), knit = pose[1].z;
  p.y += (lift - knit * (0.35 + 0.65 * inner)) * r * 0.42 * g;
  p.x -= side * max(knit, 0.0) * r * 0.24 * g;
  return p;
}
vec2 gaze(vec2 p, vec4 e) {
  if (e.z <= 0.0) return p;
  vec2 l = (p - e.xy) / e.zw; float k = dot(l, l);
  if (k > 5.0) return p;
  l.y /= 1.0 + 0.34 * pose[2].y * smoothstep(4.5, 0.7, k);
  float shut = pose[2].x, arc = sqrt(max(0.0, 1.40 - l.x * l.x)), lid = mix(-1.0, 0.58, shut) * arc;
  // inen kapak yanağın temiz tenini taşır; kirpik ince, ucu yumuşak bir çizgidir
  if (shut > 0.02 && l.y < lid + 0.20 && l.y > -arc) {
    float on = smoothstep(0.02, 0.25, shut), up = l.y - lid;
    dark *= 1.0 - 0.72 * smoothstep(0.30, 0.04, abs(up)) * smoothstep(0.0, 0.45, arc) * on;
    if (up < 0.0) dark *= 1.0 - (0.12 + 0.30 * smoothstep(0.90, 0.10, l.y + arc) * smoothstep(-0.45, 0.20, l.y + arc)) * on;
    if (up < 0.0) l.y = mix(-1.25 + up * 0.40, 1.42 - up * 0.30, smoothstep(0.10, 0.30, shut) * smoothstep(0.0, 0.35, arc));
  } else { float in1 = min(1.0, max(0.0, 1.0 - k) * 1.7); l -= vec2(pose[2].z * 0.40, pose[2].w * 0.30) * in1; }
  return e.xy + l * e.zw;
}
// ağız: üst dudak kalkar, alt dudak çeneyle iner, köşeler açılır ya da büzülür; arada kalan yer ağzın içidir
vec2 lips(vec2 p) {
  float h = face[0].z, side = face[0].w, chin = face[1].z, nose = face[1].w;
  vec2 d = (p - face[0].xy) / h; vec2 l = vec2(d.x * face[1].x + d.y * face[1].y, d.y * face[1].x - d.x * face[1].y);
  if (abs(l.x) > 4.2 || l.y > chin * 2.4 || l.y < -nose * 1.3) return p;
  float open = pose[0].x, wide = pose[0].y, press = pose[0].z, bite = pose[0].w, smile = pose[1].w;
  float away = abs(l.x) - 1.0;
  if (side < 0.5) l.y += smile * 0.26 * exp(-away * away * 2.6 - l.y * l.y * 0.7) * smoothstep(-nose * 1.28, -nose * 0.55, l.y);
  float far = smoothstep(2.15, 0.60, abs(l.x)) * smoothstep(-nose * 1.25, -nose * 0.30, l.y) * smoothstep(chin * 0.95, chin * 0.25, l.y);
  float cry = clamp(-smile, 0.0, 1.6) * (1.0 - side);
  float broad = (wide > 0.0 ? 0.14 : 0.34) * wide - 0.13 * open * (1.0 - max(wide, 0.0));
  float s = l.x / mix(1.0, 1.0 + broad, far * (1.0 - side));
  // yuvarlak ağızda kenar elips, gerili ağızda yay gibidir
  float m = side < 0.5 ? max(0.0, 1.0 - s * s) : clamp((s + 1.0) * 0.5, 0.0, 1.0);
  m = mix(m, sqrt(m), side < 0.5 ? clamp(0.85 - 0.60 * wide, 0.0, 1.0) : 0.35);
  float low = open * face[5].z * (1.0 - 0.25 * max(wide, 0.0) - 0.14 * cry) + bite * 0.13, up = open * (0.36 + 0.34 * cry) * face[5].z + bite * 0.10 + max(wide, 0.0) * open * 0.12;
  float round = max(-wide, 0.0), line = face[5].y * s * s, y = l.y - line, top = -up * m, bottom = low * m;
  float front = side < 0.5 ? 1.0 : 0.62 + 0.25 * y;
  if (y > top && y < bottom && s > -1.0 && s < front) {
    float g = (y - top) / max(bottom - top, 0.001), edge = min(y - top, bottom - y);
    vec3 c = mix(vec3(0.085, 0.030, 0.032), vec3(0.21, 0.070, 0.066), smoothstep(0.15, 1.0, g));
    // dil altta durur, üst dişler kafaya, alt dişler çeneye bağlıdır
    float tongue = smoothstep(0.0, 0.16, y - bottom + (0.42 - 0.20 * s * s) * open * face[5].z);
    c = mix(c, vec3(0.50, 0.20, 0.18) * (0.75 + 0.35 * g), tongue * 0.85);
    float across = smoothstep(0.86, 0.58, abs(s)) * (side < 0.5 ? 1.0 : smoothstep(-0.5, 0.2, s));
    float teeth = smoothstep(0.035, -0.035, y - (0.150 - 0.13 * s * s) * (1.0 - 0.55 * round) - (top * (0.55 * min(cry, 1.0)))) * across;
    float under = smoothstep(0.03, -0.03, bottom - y - 0.16) * smoothstep(0.03, 0.09, bottom - y) * smoothstep(0.70, 0.40, abs(s)) * smoothstep(0.45, 0.75, low) * 0.5;
    vec3 ivory = vec3(0.74, 0.665, 0.575) * (0.62 + 0.38 * smoothstep(0.0, 0.16, y - top)) * (1.0 - 0.34 * s * s);
    ivory *= 1.0 - 0.10 * smoothstep(0.30, 0.50, abs(fract(s * 4.2) - 0.5));
    c = mix(mix(c, ivory * 0.72, under), ivory, teeth);
    c *= 0.58 + 0.42 * smoothstep(0.0, 0.10, edge);
    hollow = vec4(c, smoothstep(0.0, 0.022, edge)); hollow.a *= (side < 0.5 ? 1.0 : smoothstep(front, front - 0.10, s));
    if (side > 0.5) return p;
    // kenar yumuşaması dudağın rengine karışır
    l = vec2(s, line + (edge < y - top ? 0.05 : -0.05));
    return face[0].xy + h * vec2(l.x * face[1].x - l.y * face[1].y, l.x * face[1].y + l.y * face[1].x);
  }
  if (y >= bottom) {
    float jaw = low * 0.64 * (side < 0.5 ? exp(-l.x * l.x * 0.17) : smoothstep(-3.4, 0.0, s));
    y -= mix(low * m, jaw, smoothstep(0.0, chin * 0.70, y - bottom)) * smoothstep(chin * 1.95, chin * 1.02, y);
    y = max(y, 0.0);
    y = y * (1.0 + (0.55 * press - 0.24 * round) * smoothstep(0.95, 0.10, y) * m) + bite * 0.16 * m * smoothstep(0.6, 0.0, y);
  } else {
    y = min(y + up * m * smoothstep(nose * 0.95, 0.0, top - y), 0.0);
    y *= 1.0 + (0.55 * press - 0.22 * round) * smoothstep(-0.8, -0.05, y) * m;
  }
  dark *= 1.0 - 0.30 * press * smoothstep(0.10, 0.0, abs(y)) * m;
  l = vec2(s, y + line);
  return face[0].xy + h * vec2(l.x * face[1].x - l.y * face[1].y, l.x * face[1].y + l.y * face[1].x);
}
vec2 act(vec2 at) {
  vec2 p = at * sheet.xy + sheet.zw; hollow = vec4(0.0); dark = 1.0;
  if (face[5].x > 0.0) { p = brow(p, face[4].xy, 1.0, pose[1].x); p = brow(p, face[4].zw, -1.0, pose[1].y); }
  p = gaze(p, face[2]); p = gaze(p, face[3]); p = lips(p);
  return (p - sheet.zw) / sheet.xy;
}
";

/// Oynayan her şey: sıra, çizgideki adıyla aynıdır
pub const PARTS: [&str; 22] = [
    "x", "y", "s", "r", "z", "pace", "glow", "open", "round", "press", "brow", "askew", "knit",
    "smile", "lid", "stare", "gaze", "down", "yaw", "nod", "tilt", "hide",
];
pub const X: usize = 0;
pub const Y: usize = 1;
pub const S: usize = 2;
pub const R: usize = 3;
pub const Z: usize = 4;
pub const PACE: usize = 5;
pub const GLOW: usize = 6;
pub const OPEN: usize = 7;
pub const ROUND: usize = 8;
pub const PRESS: usize = 9;
pub const BROW: usize = 10;
pub const ASKEW: usize = 11;
pub const KNIT: usize = 12;
pub const SMILE: usize = 13;
pub const LID: usize = 14;
pub const STARE: usize = 15;
pub const GAZE: usize = 16;
pub const DOWN: usize = 17;
pub const YAW: usize = 18;
pub const NOD: usize = 19;
pub const TILT: usize = 20;
pub const HIDE: usize = 21;

/// Yüzün çizimdeki yerleri
#[derive(Clone, Default)]
pub struct Face {
    pub cast: usize,
    /// gölgelendiriciye giden altı dörtlü
    pub set: [[f32; 4]; 6],
}

impl Face {
    /// Çizgi: ağız x y yarı-en eğim° çene burun büküm açılma yandan | göz x y en boy | göz | kaş x y | kaş x y | kaşın yarı eni
    pub fn new(cast: usize, n: &[f32]) -> Self {
        let g = |i: usize| n.get(i).copied().unwrap_or(0.0);
        let u = |i: usize| g(i) / 2720.0;
        let (half, a) = (g(2).max(1.0), g(3).to_radians());
        Face {
            cast,
            set: [
                [u(0), u(1), u(2), g(8)],
                [a.cos(), a.sin(), g(4) / half, g(5) / half],
                [u(9), u(10), u(11), u(12)],
                [u(13), u(14), u(15), u(16)],
                [u(17), u(18), u(19), u(20)],
                [u(21), g(6) / half, g(7), 0.0],
            ],
        }
    }
}

/// Bir değerin zaman çizelgesi; zaman sahnenin saatidir
pub struct Key {
    pub cast: usize,
    pub part: usize,
    /// an, değer, varış biçimi (0 yumuşak, 1 hızlanarak, 2 yavaşlayarak)
    pub marks: Vec<(f32, f32, u8)>,
}

impl Key {
    pub fn new(cast: usize, part: usize, words: &[&str]) -> Self {
        let marks = words
            .iter()
            .filter_map(|w| {
                let (i, way) = w
                    .find([':', '<', '>'])
                    .map(|i| (i, b":<>".iter().position(|c| *c == w.as_bytes()[i])))?;
                Some((
                    w[..i].parse().ok()?,
                    w[i + 1..].parse().ok()?,
                    way.unwrap_or(0) as u8,
                ))
            })
            .collect();
        Key { cast, part, marks }
    }

    pub fn at(&self, t: f32) -> f32 {
        let Some(first) = self.marks.first() else {
            return 0.0;
        };
        let mut from = (first.0, first.1);
        for &(at, v, way) in &self.marks {
            if t < at {
                let k = ((t - from.0) / (at - from.0).max(1e-4)).clamp(0.0, 1.0);
                let k = match way {
                    1 => k * k * k,
                    2 => 1.0 - (1.0 - k).powi(3),
                    _ => k * k * (3.0 - 2.0 * k),
                };
                return from.1 + (v - from.1) * k;
            }
            from = (at, v);
        }
        from.1
    }
}

/// Kişinin o andaki duruşu: PARTS sırasıyla
pub type Stance = [f32; 22];

pub const REST: Stance = {
    let mut s = [0.0; 22];
    s[S] = 1.0;
    s[PACE] = 1.0;
    s
};

/// Baş: dönmesi, eğilmesi ve sallanması için ortası ve yarı boyları
#[derive(Clone, Copy)]
pub struct Head {
    pub cast: usize,
    pub at: [f32; 2],
    pub half: [f32; 2],
}

impl Head {
    /// Başın içindeki noktanın kayması: dönüşte yüzün ortası kenarından çok kayar, boyun yerinde kalır
    pub fn bend(&self, p: [f32; 2], s: &Stance) -> [f32; 2] {
        let (yaw, nod, tilt) = (s[YAW], s[NOD], s[TILT]);
        if yaw == 0.0 && nod == 0.0 && tilt == 0.0 {
            return [0.0; 2];
        }
        let v = [
            (p[0] - self.at[0]) / self.half[0],
            (p[1] - self.at[1]) / self.half[1],
        ];
        let d = (v[0] * v[0] + v[1] * v[1]).sqrt();
        let near = 1.0 - ((d - 0.95) / 0.75).clamp(0.0, 1.0);
        let near = near * near * (3.0 - 2.0 * near);
        if near <= 0.0 {
            return [0.0; 2];
        }
        let bulge = (1.0 - (d * 0.95).min(1.0).powi(2)).sqrt();
        let (dx, dy) = (p[0] - self.at[0], p[1] - self.at[1] - self.half[1] * 1.05);
        let (sin, cos) = tilt.sin_cos();
        [
            (yaw * self.half[0] * (0.05 + 0.17 * bulge) + dx * (cos - 1.0) - dy * sin) * near,
            (nod * self.half[1] * (0.05 + 0.11 * bulge) + dx * sin + dy * (cos - 1.0)) * near,
        ]
    }
}

const LINKS: usize = 5;

/// Bir tutam saç ya da kumaş şeridi: kökten uca yaylı zincir
pub struct Strand {
    pub cast: usize,
    root: [f32; 2],
    axis: [f32; 2],
    long: f32,
    wide: f32,
    loose: f32,
    at: [[f32; 2]; LINKS],
    speed: [[f32; 2]; LINKS],
    /// kökün bir önceki kayması ve hızı
    was: [f32; 2],
    pace: [f32; 2],
    seed: f32,
    fresh: bool,
}

impl Strand {
    /// Kök, uç, yarı en, gevşeklik
    pub fn new(cast: usize, n: [f32; 6], seed: f32) -> Self {
        let axis = [n[2] - n[0], n[3] - n[1]];
        Strand {
            cast,
            root: [n[0], n[1]],
            axis,
            long: (axis[0] * axis[0] + axis[1] * axis[1]).sqrt().max(1e-4),
            wide: n[4],
            loose: n[5],
            at: [[0.0; 2]; LINKS],
            speed: [[0.0; 2]; LINKS],
            was: [0.0; 2],
            pace: [0.0; 2],
            seed,
            fresh: true,
        }
    }

    pub fn root(&self) -> [f32; 2] {
        self.root
    }

    /// Kökün kayması [`base`], rüzgâr [`wind`] (x, y, çalkantı), esinti [`gust`]
    pub fn step(&mut self, dt: f32, t: f32, base: [f32; 2], wind: [f32; 3], gust: [f32; 2]) {
        if self.fresh {
            (self.was, self.pace, self.fresh) = (base, [0.0; 2], false);
        }
        let pace = [(base[0] - self.was[0]) / dt, (base[1] - self.was[1]) / dt];
        let pull = [0, 1].map(|k| ((pace[k] - self.pace[k]) / dt).clamp(-3.0, 3.0));
        (self.was, self.pace) = (base, pace);
        let side = [-self.axis[1] / self.long, self.axis[0] / self.long];
        for i in 0..LINKS {
            let u = (i + 1) as f32 / LINKS as f32;
            // kökte diri, uçta gevşek; dalga kökten uca yürür
            let firm = 190.0 / (0.35 + self.loose * (0.4 + 1.9 * u));
            let phase = t * 4.3 - u * 2.6 + self.seed * 2.2;
            let swirl = phase.sin() * 0.6 + (phase * 1.83 + 1.0).sin() * 0.4;
            let push = self.long * firm * u;
            for k in 0..2 {
                let blow = wind[k] + gust[k] + side[k] * swirl * (wind[2] + gust[0].abs() * 0.35);
                let prev = if i == 0 {
                    0.0
                } else {
                    self.at[i - 1][k] * (1.0 + 0.8 / i as f32)
                };
                let a = push * blow * self.loose * 0.5
                    - firm * self.at[i][k]
                    - 2.0 * 0.22 * firm.sqrt() * self.speed[i][k]
                    + (prev - self.at[i][k]) * firm * 0.5
                    - pull[k] * u * self.loose * 1.4;
                self.speed[i][k] += a * dt;
            }
            // kumaş boyuna uzayıp kısalmaz, yana savrulur
            let dir = [self.axis[0] / self.long, self.axis[1] / self.long];
            let along = (self.at[i][0] * dir[0] + self.at[i][1] * dir[1]) * 0.55;
            self.at[i] = [
                self.at[i][0] - dir[0] * along,
                self.at[i][1] - dir[1] * along,
            ];
            let most = self.long * (0.10 + 0.75 * u) * self.loose.min(1.0);
            for k in 0..2 {
                self.at[i][k] = (self.at[i][k] + self.speed[i][k] * dt).clamp(-most, most);
            }
        }
    }

    /// Noktaya düşen pay: kayma ve ağırlık
    pub fn pull(&self, p: [f32; 2]) -> ([f32; 2], f32) {
        let d = [p[0] - self.root[0], p[1] - self.root[1]];
        let u = (d[0] * self.axis[0] + d[1] * self.axis[1]) / (self.long * self.long);
        if u <= 0.0 || u > 1.5 {
            return ([0.0; 2], 0.0);
        }
        let off = (d[0] * self.axis[1] - d[1] * self.axis[0]).abs() / self.long / self.wide;
        let near = 1.0 - ((off - 0.45) / 0.65).clamp(0.0, 1.0);
        if near <= 0.0 {
            return ([0.0; 2], 0.0);
        }
        let w = near * near * (3.0 - 2.0 * near);
        let x = (u.min(1.0) * LINKS as f32).min(LINKS as f32 - 1e-3);
        let (i, f) = (x as usize, x.fract());
        let a = if i == 0 { [0.0; 2] } else { self.at[i - 1] };
        let b = self.at[i.min(LINKS - 1)];
        ([0, 1].map(|k| a[k] + (b[k] - a[k]) * f), w)
    }
}

const JOINTS: usize = 14;

/// Eklemleri birbirine bağlayan çubuklar: baş, omuzlar, bel, kalçalar, dirsek ve eller, diz ve ayaklar
const BARS: [(usize, usize); 17] = [
    (1, 2),
    (1, 3),
    (2, 3),
    (4, 5),
    (3, 4),
    (3, 5),
    (0, 1),
    (0, 2),
    (1, 6),
    (6, 7),
    (2, 8),
    (8, 9),
    (4, 10),
    (10, 11),
    (5, 12),
    (12, 13),
    (4, 12),
];

/// Bükülmenin sınırı: iki eklem bu orandan çok yaklaşamaz ya da uzaklaşamaz
const LIMITS: [(usize, usize, f32, f32); 14] = [
    (1, 8, 0.90, 1.25),
    (2, 6, 0.90, 1.25),
    (1, 4, 0.72, 1.14),
    (2, 5, 0.72, 1.14),
    (0, 3, 0.86, 1.06),
    (1, 7, 0.52, 1.01),
    (2, 9, 0.52, 1.01),
    (4, 11, 0.55, 1.01),
    (5, 13, 0.55, 1.01),
    (1, 10, 0.62, 1.10),
    (2, 12, 0.62, 1.10),
    (10, 12, 0.60, 2.20),
    (11, 13, 0.40, 2.60),
    (7, 9, 0.50, 2.60),
];

/// Baş, göğüs ve kalça üçgenleri: gövde dönebilir ama tersine katlanamaz
const PLATES: [[usize; 3]; 3] = [[0, 1, 2], [1, 2, 3], [3, 4, 5]];

/// Uzuvlar arkadan öne çizilir: iki bacak, gövde, iki kol. Sayılar kök, orta ve uç eklemdir
const LIMBS: [[usize; 3]; 5] = [[4, 10, 11], [5, 12, 13], [1, 3, 4], [1, 6, 7], [2, 8, 9]];

/// Savrulan bedenin parça sayısı
pub const PIECES: usize = LIMBS.len();

const TRUNK: usize = 2;

/// Patlamanın savurduğu beden: eklemleri gevşer, yer çekimiyle düşer, yere çarpınca yığılır
pub struct Doll {
    pub cast: usize,
    /// yıkıldı mı
    pub loose: bool,
    rest: [[f32; 2]; JOINTS],
    at: [[f32; 2]; JOINTS],
    was: [[f32; 2]; JOINTS],
    floor: f32,
    tall: f32,
    owed: f32,
    /// kolların gövdeye bakan yarı eni: omuz, dirsek, el
    wide: [[f32; 3]; 2],
}

impl Doll {
    /// Çizgi: 14 eklemin x y yerleri, yerin çizgisi, sonra iki kolun omuz, dirsek ve el yarı eni
    pub fn new(cast: usize, n: &[f32]) -> Self {
        let g = |i: usize| n.get(i).copied().unwrap_or(0.0) / 2720.0;
        let rest = std::array::from_fn(|i| [g(i * 2), g(i * 2 + 1)]);
        Doll {
            cast,
            loose: false,
            rest,
            at: rest,
            was: rest,
            floor: g(JOINTS * 2),
            tall: (rest[13][1] - rest[0][1]).abs().max(1e-3),
            owed: 0.0,
            wide: [0, 3].map(|a| [1, 2, 3].map(|i| g(JOINTS * 2 + a + i).max(1e-4))),
        }
    }

    pub fn stand(&mut self) {
        (self.loose, self.at, self.was, self.owed) = (false, self.rest, self.rest, 0.0);
    }

    const TICK: f32 = 1.0 / 240.0;

    /// Patlama gövdeyi iter; baş, eller ve ayaklar geride kalır, beden kendiliğinden kıvrılır
    pub fn kick(&mut self, from: [f32; 2], power: f32) {
        if self.loose {
            return;
        }
        self.loose = true;
        const SHARE: [f32; JOINTS] = [
            0.62, 1.10, 0.95, 1.12, 1.05, 0.95, 0.80, 0.30, 0.95, 0.70, 0.70, 0.20, 0.80, 0.42,
        ];
        for (i, share) in SHARE.iter().enumerate() {
            let side = if self.at[i][0] < from[0] { -1.0 } else { 1.0 };
            let v = [side * 0.235 * power * share, -0.30 * power * share];
            self.was[i] = [0, 1].map(|k| self.at[i][k] - v[k] * Self::TICK);
        }
    }

    fn hold(&mut self, a: usize, b: usize, near: f32, far: f32) {
        let gap = |p: &[[f32; 2]; JOINTS]| (p[b][0] - p[a][0]).hypot(p[b][1] - p[a][1]);
        let (now, rest) = (gap(&self.at).max(1e-5), gap(&self.rest));
        let want = now.clamp(rest * near, rest * far);
        let k = (now - want) / now * 0.5;
        for c in 0..2 {
            let d = (self.at[b][c] - self.at[a][c]) * k;
            self.at[a][c] += d;
            self.at[b][c] -= d;
        }
    }

    /// Üçgen daralıp öbür yüzüne geçecekse köşeleri geri iter
    fn open(&mut self, [a, b, c]: [usize; 3]) {
        let area = |p: &[[f32; 2]; JOINTS]| {
            (p[b][0] - p[a][0]) * (p[c][1] - p[a][1]) - (p[b][1] - p[a][1]) * (p[c][0] - p[a][0])
        };
        let (now, rest) = (area(&self.at), area(&self.rest) * 0.85);
        if now * rest.signum() >= rest.abs() {
            return;
        }
        let p = &self.at;
        let gb = [p[c][1] - p[a][1], p[a][0] - p[c][0]];
        let gc = [p[a][1] - p[b][1], p[b][0] - p[a][0]];
        let ga = [-gb[0] - gc[0], -gb[1] - gc[1]];
        let all: f32 = [ga, gb, gc].iter().flatten().map(|g| g * g).sum();
        let k = (now - rest) / all.max(1e-9);
        for (j, g) in [(a, ga), (b, gb), (c, gc)] {
            self.at[j][0] -= g[0] * k;
            self.at[j][1] -= g[1] * k;
        }
    }

    pub fn step(&mut self, dt: f32) {
        if !self.loose {
            return;
        }
        self.owed = (self.owed + dt).min(0.25);
        while self.owed >= Self::TICK {
            self.owed -= Self::TICK;
            for i in 0..JOINTS {
                let p = self.at[i];
                let v = [0, 1].map(|c| (p[c] - self.was[i][c]) * 0.9985);
                self.was[i] = p;
                self.at[i] = [p[0] + v[0], p[1] + v[1] + 1.15 * Self::TICK * Self::TICK];
            }
            for _ in 0..6 {
                for (a, b) in BARS {
                    self.hold(a, b, 1.0, 1.0);
                }
                for (a, b, near, far) in LIMITS {
                    self.hold(a, b, near, far);
                }
                for plate in PLATES {
                    self.open(plate);
                }
                for i in 0..JOINTS {
                    // gövde yerde biraz yukarıda durur: kalınlığı vardır
                    let thick = if i < 6 { 0.055 } else { 0.022 } * self.tall;
                    let low = self.floor - thick;
                    if self.at[i][1] > low {
                        self.at[i][1] = low;
                        self.was[i][0] += (self.at[i][0] - self.was[i][0]) * 0.10;
                        self.was[i][1] = low + (low - self.was[i][1]).min(0.0) * 0.1;
                    }
                }
            }
        }
    }

    /// Uzvun üç eklemi; gövdede omuzların ve kalçaların ortası
    fn chain(q: &[[f32; 2]; JOINTS], limb: usize) -> [[f32; 2]; 3] {
        if limb == TRUNK {
            let mid = |a: usize, b: usize| [0, 1].map(|c| (q[a][c] + q[b][c]) * 0.5);
            [mid(1, 2), q[3], mid(4, 5)]
        } else {
            LIMBS[limb].map(|j| q[j])
        }
    }

    /// Noktanın bir kola uzaklığı (1 kolun kenarı), koldaki yeri (0 omuz, 1 dirsek, 2 el) ve dış yanda mı
    fn near(&self, arm: usize, p: [f32; 2]) -> (f32, f32, bool) {
        let c = Self::chain(&self.rest, TRUNK + 1 + arm);
        let side = (c[0][0] - self.rest[3][0]).signum();
        let mut best = (f32::MAX, 0.0, false);
        for i in 0..2 {
            let (a, b) = (c[i], c[i + 1]);
            let (u, q) = ([b[0] - a[0], b[1] - a[1]], [p[0] - a[0], p[1] - a[1]]);
            let long = (u[0] * u[0] + u[1] * u[1]).max(1e-9);
            let k = ((q[0] * u[0] + q[1] * u[1]) / long).clamp(0.0, 1.0);
            let r = self.wide[arm][i] + (self.wide[arm][i + 1] - self.wide[arm][i]) * k;
            let d = [q[0] - u[0] * k, q[1] - u[1] * k];
            let out = d[0] * side > 0.0;
            let off = d[0].hypot(d[1]) / r * if out { 0.7 } else { 1.0 };
            if off < best.0 {
                best = (off, i as f32 + k, out);
            }
        }
        best
    }

    /// Noktanın o uzuvdaki payı: uzuvlar eklemde üst üste biner, kenarları yumuşar
    pub fn share(&self, limb: usize, p: [f32; 2]) -> f32 {
        if limb > TRUNK {
            return smooth(1.20, 0.75, self.near(limb - TRUNK - 1, p).0);
        }
        // kolun altında kalan yer gövdeden ve bacaktan çıkar, omuz başı gövdede kalır
        let taken = [0, 1].map(|arm| {
            let (off, along, out) = self.near(arm, p);
            // elin rengi kumaşta iz bırakmasın: orada pay yoktur
            let hand = smooth(1.45, 1.70, along);
            let under = if out && off < 2.5 {
                1.0
            } else {
                smooth(0.95 + 0.50 * hand, 0.45 + 0.65 * hand, off)
            };
            under * smooth(0.10, 0.45, along)
        });
        let free = 1.0 - taken[0].max(taken[1]);
        let c = Self::chain(&self.rest, TRUNK);
        let u = [c[2][0] - c[1][0], c[2][1] - c[1][1]];
        let low = ((p[0] - c[1][0]) * u[0] + (p[1] - c[1][1]) * u[1])
            / (u[0] * u[0] + u[1] * u[1]).max(1e-9);
        if limb == TRUNK {
            return free * smooth(1.9, 1.2, low);
        }
        let far = |limb: usize| {
            let c = Self::chain(&self.rest, limb);
            let at = |a: [f32; 2], b: [f32; 2]| {
                let (u, q) = ([b[0] - a[0], b[1] - a[1]], [p[0] - a[0], p[1] - a[1]]);
                let k = ((q[0] * u[0] + q[1] * u[1]) / (u[0] * u[0] + u[1] * u[1]).max(1e-9))
                    .clamp(0.0, 1.0);
                (q[0] - u[0] * k).hypot(q[1] - u[1] * k)
            };
            at(c[0], c[1]).min(at(c[1], c[2])) / (0.05 * self.tall)
        };
        let over = 0.15 + 0.65 * smooth(2.9, 2.1, low);
        free * smooth(0.3, 0.8, low) * smooth(-0.35, 0.05, far(1 - limb) - far(limb) + over)
    }

    /// Noktanın o uzuvla birlikte kayması: diz ve dirsek kırılmadan, yay çizerek bükülür
    pub fn carry(&self, limb: usize, p: [f32; 2]) -> [f32; 2] {
        let (a, b) = (Self::chain(&self.rest, limb), Self::chain(&self.at, limb));
        let way =
            |q: &[[f32; 2]; 3], i: usize| (q[i + 1][1] - q[i][1]).atan2(q[i + 1][0] - q[i][0]);
        let wrap = |x: f32| (x + PI).rem_euclid(TAU) - PI;
        let first = wrap(way(&b, 0) - way(&a, 0));
        let bend = wrap(way(&b, 1) - way(&a, 1) - first);
        let u = [a[2][0] - a[0][0], a[2][1] - a[0][1]];
        let long = u[0].hypot(u[1]).max(1e-5);
        let past = ((p[0] - a[1][0]) * u[0] + (p[1] - a[1][1]) * u[1]) / long;
        let soft = if limb > TRUNK { 0.035 } else { 0.060 } * self.tall;
        let turn = |i: usize, angle: f32| {
            let (s, c) = angle.sin_cos();
            let q = [p[0] - a[i][0], p[1] - a[i][1]];
            [b[i][0] + q[0] * c - q[1] * s, b[i][1] + q[0] * s + q[1] * c]
        };
        let knee = turn(1, first + bend * smooth(-soft, soft, past));
        let root = turn(0, first);
        let up = smooth(-0.9, -0.5, past / (long * 0.5));
        [0, 1].map(|c| knee[c] + (root[c] - knee[c]) * (1.0 - up) - p[c])
    }

    /// Bedenin o noktasının kayması: noktayı taşıyan en öndeki uzuv
    pub fn skin(&self, p: [f32; 2]) -> [f32; 2] {
        let limb = (0..PIECES).rev().find(|i| self.share(*i, p) > 0.5);
        self.carry(limb.unwrap_or(TRUNK), p)
    }
}

/// Sahnenin anlık olayı: patlama, kıvılcım, mermi izi, füze, jet, cam çatlağı
#[derive(Clone)]
pub struct Hit {
    pub at: f32,
    pub kind: &'static str,
    /// yer x y, yakınlık, boy ve türe göre iki sayı daha
    pub n: [f32; 6],
}
