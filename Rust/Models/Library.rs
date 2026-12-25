//! Zenvex Online 3B çizici.
//!
//! Karakterler, silahlar ve araçlar gerçek 3B model olarak tutulur (Assets/Models); her kare çalışma
//! anında iskelet pozundan (`anim`) hesaplanır ve yazılımsal çiziciyle (`raster`) piksel sanatı görünümünde
//! (cel ışık + kontur) küçük bir resme çizilir. Oyun bu resmi önbellekleyip dünya üzerinde çizer.

#[path = "Animation.rs"]
pub mod anim;
#[path = "Raster.rs"]
pub mod raster;

use math::{V3, Xf};
use model::Model;
use raster::{Camera, Frame, Layer, Light, SVert};

/// Çizilecek bir parça: modelin (bir aralığının) dünya köşeleri
pub struct Item<'a> {
    pub model: &'a Model,
    pub pos: &'a [V3],
    pub nrm: &'a [V3],
    /// üçgen aralığı (başlangıç, adet); None = hepsi
    pub range: Option<(usize, usize)>,
    pub id: u8,
    /// kendinden ışıma (0..1): kor, buz, neon
    pub glow: f32,
}

/// Çizim sonucu: sıkı kırpılmış RGBA + çapa (dünya orijininin resimdeki yeri) + ekran noktaları
pub struct Image {
    pub w: usize,
    pub h: usize,
    pub rgba: Vec<[u8; 4]>,
    /// dünya orijini (ayak tabanı merkezi) resimde
    pub ax: f32,
    pub ay: f32,
}

pub struct Settings {
    pub yaw: f32,
    pub pitch: f32,
    /// metre başına çıktı pikseli
    pub scale: f32,
    /// kenar yumuşatma çarpanı: 1 yok, 2-3 → k× büyük çizip k×k kutu süzgeciyle küçültür (sonra hafif keskinleştirir)
    pub ssaa: u8,
    pub outline_px: usize,
}

/// Parçaları tek z-tamponda çizer.
pub fn render(items: &[Item], s: &Settings, light: &Light) -> Image {
    let ks = s.ssaa.clamp(1, 3) as usize;
    let k = ks as f32;
    let scale = s.scale * k;
    let cam0 = Camera::new(s.yaw, s.pitch, scale, 0.0, 0.0);
    // sınırlar
    let (mut x0, mut y0, mut x1, mut y1) = (f32::MAX, f32::MAX, f32::MIN, f32::MIN);
    for it in items {
        for p in it.pos {
            let q = cam0.project(*p);
            x0 = x0.min(q.x);
            x1 = x1.max(q.x);
            y0 = y0.min(q.y);
            y1 = y1.max(q.y);
        }
    }
    if x0 > x1 {
        return Image { w: 1, h: 1, rgba: vec![[0; 4]], ax: 0.0, ay: 0.0 };
    }
    let pad = (s.outline_px as f32 + 2.0) * k;
    let ox = (-x0 + pad).ceil();
    let oy = (-y0 + pad).ceil();
    let mut w = (x1 - x0 + 2.0 * pad).ceil() as usize + 1;
    let mut h = (y1 - y0 + 2.0 * pad).ceil() as usize + 1;
    w = w.div_ceil(ks) * ks;
    h = h.div_ceil(ks) * ks;
    let cam = Camera { cx: ox, cy: oy, ..cam0 };
    let mut f = Frame::new(w, h);
    let mut svs: Vec<Vec<SVert>> = Vec::with_capacity(items.len());
    for it in items {
        let mut sv = Vec::with_capacity(it.pos.len());
        for (i, p) in it.pos.iter().enumerate() {
            sv.push(SVert { s: cam.project(*p), n: cam.view(it.nrm[i]), uv: it.model.verts[i].uv });
        }
        svs.push(sv);
    }
    let mut layers = Vec::with_capacity(items.len());
    for (li, it) in items.iter().enumerate() {
        let tris = match it.range {
            Some((a, n)) => &it.model.tris[a..a + n],
            None => &it.model.tris[..],
        };
        raster::rasterize(&mut f, li, &svs[li], tris, true);
        layers.push(Layer { verts: &svs[li], tris, tex: it.model.tex.as_ref(), nmap: it.model.nmap.as_ref(), glow: it.glow, id: it.id });
    }
    raster::shade(&mut f, &layers, light, scale, ks);
    raster::outline(&mut f, s.outline_px * ks, [12, 11, 16, 255], 0.10, 0.62);
    if ks > 1 {
        let mut rgba = raster::downsample(&f, ks);
        // kutu süzgeci doku ayrıntısını biraz yumuşatır: iç piksellere hafif keskinleştirme (kenar ve kontur değişmez)
        raster::sharpen(&mut rgba, w / ks, h / ks, 0.45);
        Image { w: w / ks, h: h / ks, rgba, ax: ox / k, ay: oy / k }
    } else {
        Image { w, h, rgba: f.color, ax: ox, ay: oy }
    }
}

/// Bir noktanın çıktı resmindeki yeri (efektler için: silah ucu, namlu, el)
pub fn project_point(s: &Settings, img: &Image, p: V3) -> (f32, f32, f32) {
    let cam = Camera::new(s.yaw, s.pitch, s.scale, img.ax, img.ay);
    let q = cam.project(p);
    (q.x, q.y, q.z)
}

/// Rijit bir modeli (silah, araç parçası) dönüşümle dünya köşelerine taşır
pub fn transform_model(m: &Model, xf: &Xf, out_p: &mut Vec<V3>, out_n: &mut Vec<V3>) {
    out_p.clear();
    out_n.clear();
    for v in &m.verts {
        out_p.push(xf.apply(v.p));
        out_n.push(xf.r.apply(v.n));
    }
}

pub mod math {
    //! Küçük 3B matematik: vektör, 3×3 dönme matrisi, afin dönüşüm.

    use std::ops::{Add, Mul, Neg, Sub};

    #[derive(Clone, Copy, Debug, Default, PartialEq)]
    pub struct V3 {
        pub x: f32,
        pub y: f32,
        pub z: f32,
    }

    pub const fn v3(x: f32, y: f32, z: f32) -> V3 {
        V3 { x, y, z }
    }

    impl V3 {
        pub const ZERO: V3 = v3(0.0, 0.0, 0.0);
        pub fn dot(self, o: V3) -> f32 {
            self.x * o.x + self.y * o.y + self.z * o.z
        }
        pub fn cross(self, o: V3) -> V3 {
            v3(self.y * o.z - self.z * o.y, self.z * o.x - self.x * o.z, self.x * o.y - self.y * o.x)
        }
        pub fn len(self) -> f32 {
            self.dot(self).sqrt()
        }
        pub fn norm(self) -> V3 {
            let l = self.len();
            if l > 1e-9 {
                self * (1.0 / l)
            } else {
                self
            }
        }
        pub fn lerp(self, o: V3, t: f32) -> V3 {
            self + (o - self) * t
        }
        pub fn from(a: [f32; 3]) -> V3 {
            v3(a[0], a[1], a[2])
        }
    }

    impl Add for V3 {
        type Output = V3;
        fn add(self, o: V3) -> V3 {
            v3(self.x + o.x, self.y + o.y, self.z + o.z)
        }
    }
    impl Sub for V3 {
        type Output = V3;
        fn sub(self, o: V3) -> V3 {
            v3(self.x - o.x, self.y - o.y, self.z - o.z)
        }
    }
    impl Mul<f32> for V3 {
        type Output = V3;
        fn mul(self, s: f32) -> V3 {
            v3(self.x * s, self.y * s, self.z * s)
        }
    }
    impl Neg for V3 {
        type Output = V3;
        fn neg(self) -> V3 {
            v3(-self.x, -self.y, -self.z)
        }
    }

    /// Satır düzenli 3×3 matris (m[r][c]); `apply` sütun vektörüyle çarpar.
    #[derive(Clone, Copy, Debug, PartialEq)]
    pub struct M3 {
        pub m: [[f32; 3]; 3],
    }

    impl Default for M3 {
        fn default() -> Self {
            M3::IDENTITY
        }
    }

    impl M3 {
        pub const IDENTITY: M3 = M3 { m: [[1.0, 0.0, 0.0], [0.0, 1.0, 0.0], [0.0, 0.0, 1.0]] };

        pub fn rx(deg: f32) -> M3 {
            let (s, c) = deg.to_radians().sin_cos();
            M3 { m: [[1.0, 0.0, 0.0], [0.0, c, -s], [0.0, s, c]] }
        }
        pub fn ry(deg: f32) -> M3 {
            let (s, c) = deg.to_radians().sin_cos();
            M3 { m: [[c, 0.0, s], [0.0, 1.0, 0.0], [-s, 0.0, c]] }
        }
        pub fn rz(deg: f32) -> M3 {
            let (s, c) = deg.to_radians().sin_cos();
            M3 { m: [[c, -s, 0.0], [s, c, 0.0], [0.0, 0.0, 1.0]] }
        }
        /// Paketteki motorla aynı sıra: Rz · Ry · Rx (derece)
        pub fn xyz(rx: f32, ry: f32, rz: f32) -> M3 {
            M3::rz(rz) * M3::ry(ry) * M3::rx(rx)
        }
        /// Eksen-açı (radyan, eksen birim)
        pub fn axis_angle(a: V3, rad: f32) -> M3 {
            let (s, c) = rad.sin_cos();
            let t = 1.0 - c;
            M3 {
                m: [
                    [t * a.x * a.x + c, t * a.x * a.y - s * a.z, t * a.x * a.z + s * a.y],
                    [t * a.x * a.y + s * a.z, t * a.y * a.y + c, t * a.y * a.z - s * a.x],
                    [t * a.x * a.z - s * a.y, t * a.y * a.z + s * a.x, t * a.z * a.z + c],
                ],
            }
        }
        /// `from` birim yönünü `to` birim yönüne çeviren en kısa dönme
        pub fn from_to(from: V3, to: V3) -> M3 {
            let a = from.norm();
            let b = to.norm();
            let c = a.dot(b);
            if c > 0.999_999 {
                return M3::IDENTITY;
            }
            if c < -0.999_999 {
                let o = if a.x.abs() < 0.9 { v3(1.0, 0.0, 0.0) } else { v3(0.0, 1.0, 0.0) };
                return M3::axis_angle(a.cross(o).norm(), std::f32::consts::PI);
            }
            let ax = a.cross(b);
            M3::axis_angle(ax.norm(), ax.len().atan2(c))
        }
        /// Sütunları u, v, w olan matris (yerel X→u, Y→v, Z→w)
        pub fn cols(u: V3, v: V3, w: V3) -> M3 {
            M3 { m: [[u.x, v.x, w.x], [u.y, v.y, w.y], [u.z, v.z, w.z]] }
        }
        /// İleri yön `fwd` ve yaklaşık yukarı `up` ile dik taban (X = ileri, Z = yukarı)
        pub fn basis(fwd: V3, up: V3) -> M3 {
            let u = fwd.norm();
            let w = (up - u * up.dot(u)).norm();
            let v = w.cross(u).norm();
            M3::cols(u, v, w)
        }
        pub fn apply(&self, p: V3) -> V3 {
            let m = &self.m;
            v3(
                m[0][0] * p.x + m[0][1] * p.y + m[0][2] * p.z,
                m[1][0] * p.x + m[1][1] * p.y + m[1][2] * p.z,
                m[2][0] * p.x + m[2][1] * p.y + m[2][2] * p.z,
            )
        }
        pub fn transpose(&self) -> M3 {
            let m = &self.m;
            M3 { m: [[m[0][0], m[1][0], m[2][0]], [m[0][1], m[1][1], m[2][1]], [m[0][2], m[1][2], m[2][2]]] }
        }
        pub fn col(&self, c: usize) -> V3 {
            v3(self.m[0][c], self.m[1][c], self.m[2][c])
        }
    }

    impl Mul for M3 {
        type Output = M3;
        fn mul(self, o: M3) -> M3 {
            let mut r = [[0.0f32; 3]; 3];
            for (i, row) in r.iter_mut().enumerate() {
                for (j, cell) in row.iter_mut().enumerate() {
                    *cell = self.m[i][0] * o.m[0][j] + self.m[i][1] * o.m[1][j] + self.m[i][2] * o.m[2][j];
                }
            }
            M3 { m: r }
        }
    }

    /// Afin dönüşüm: p' = r · p + t
    #[derive(Clone, Copy, Debug, PartialEq)]
    pub struct Xf {
        pub r: M3,
        pub t: V3,
    }

    impl Default for Xf {
        fn default() -> Self {
            Xf::IDENTITY
        }
    }

    impl Xf {
        pub const IDENTITY: Xf = Xf { r: M3::IDENTITY, t: V3::ZERO };
        pub fn new(r: M3, t: V3) -> Xf {
            Xf { r, t }
        }
        pub fn apply(&self, p: V3) -> V3 {
            self.r.apply(p) + self.t
        }
        pub fn then(&self, o: &Xf) -> Xf {
            // önce self, sonra o
            Xf { r: o.r * self.r, t: o.r.apply(self.t) + o.t }
        }
    }

    pub fn smoothstep(e0: f32, e1: f32, x: f32) -> f32 {
        let t = ((x - e0) / (e1 - e0)).clamp(0.0, 1.0);
        t * t * (3.0 - 2.0 * t)
    }

    pub fn lerp(a: f32, b: f32, t: f32) -> f32 {
        a + (b - a) * t
    }

    #[cfg(test)]
    mod tests {
        use super::*;

        #[test]
        fn from_to_rotates() {
            let r = M3::from_to(v3(1.0, 0.0, 0.0), v3(0.0, 0.0, 1.0));
            let p = r.apply(v3(1.0, 0.0, 0.0));
            assert!((p - v3(0.0, 0.0, 1.0)).len() < 1e-5);
        }

        #[test]
        fn basis_is_orthonormal() {
            let b = M3::basis(v3(0.3, -0.9, 0.2), v3(0.0, 0.0, 1.0));
            let (u, v, w) = (b.col(0), b.col(1), b.col(2));
            assert!((u.len() - 1.0).abs() < 1e-5 && u.dot(v).abs() < 1e-5 && u.dot(w).abs() < 1e-5 && v.dot(w).abs() < 1e-5);
            assert!((u.cross(v) - w).len() < 1e-4);
        }
    }
}

pub mod model {
    //! .zxm model biçimi ve doku (mip zinciriyle).
    //!
    //! Düzen: "ZXM1" | u32 json_len | json | köşeler (vstride bayt) | üçgenler (u16 × 3).
    //! Köşe: konum u16×3 (lo..hi aralığına nicemli), normal i8×3 + boşluk, uv u16×2, kemik u8×2, ağırlık u8, boşluk.

    use crate::math::{v3, V3};
    use serde::Deserialize;

    #[derive(Clone, Debug, Deserialize)]
    pub struct BoneDef {
        pub name: String,
        pub parent: i32,
        pub head: [f32; 3],
    }

    #[derive(Clone, Debug, Deserialize)]
    pub struct PartDef {
        pub name: String,
        pub start: u32,
        pub count: u32,
        pub pivot: [f32; 3],
    }

    #[derive(Clone, Debug, Deserialize)]
    pub struct Meta {
        pub name: String,
        pub kind: String,
        pub nverts: usize,
        pub ntris: usize,
        pub lo: [f32; 3],
        pub hi: [f32; 3],
        pub vstride: usize,
        #[serde(default)]
        pub bones: Vec<BoneDef>,
        #[serde(default)]
        pub parts: Vec<PartDef>,
        #[serde(default)]
        pub height: f32,
        #[serde(default)]
        pub tip: f32,
        #[serde(default)]
        pub back: f32,
        #[serde(default)]
        pub muzzle: Option<[f32; 3]>,
        #[serde(default)]
        pub length: f32,
        #[serde(default)]
        pub palm_r: Option<[f32; 3]>,
        #[serde(default)]
        pub palm_l: Option<[f32; 3]>,
    }

    #[derive(Clone, Copy, Debug, Default)]
    pub struct Vertex {
        pub p: V3,
        pub n: V3,
        pub uv: [f32; 2],
        pub b: [u8; 2],
        pub w: f32,
    }

    /// RGB8 doku + 2× küçülen mip seviyeleri (ilk seviye kaynak). Alfa tutulmaz (modeller opak): büyük dokularda bellek ¾.
    pub struct Texture {
        pub levels: Vec<(usize, usize, Vec<[u8; 3]>)>,
    }

    impl Texture {
        pub fn from_rgba(w: usize, h: usize, rgba: &[u8]) -> Texture {
            let base: Vec<[u8; 3]> = rgba.as_chunks::<4>().0.iter().map(|c| [c[0], c[1], c[2]]).collect();
            let mut levels = vec![(w, h, base)];
            loop {
                let (pw, ph, prev) = levels.last().unwrap();
                let (pw, ph) = (*pw, *ph);
                if pw <= 8 || ph <= 8 {
                    break;
                }
                let (nw, nh) = (pw / 2, ph / 2);
                let mut out = vec![[0u8; 3]; nw * nh];
                for y in 0..nh {
                    for x in 0..nw {
                        let mut acc = [0u32; 3];
                        for (dx, dy) in [(0, 0), (1, 0), (0, 1), (1, 1)] {
                            let c = prev[(y * 2 + dy) * pw + x * 2 + dx];
                            for k in 0..3 {
                                acc[k] += c[k] as u32;
                            }
                        }
                        out[y * nw + x] = [(acc[0] / 4) as u8, (acc[1] / 4) as u8, (acc[2] / 4) as u8];
                    }
                }
                levels.push((nw, nh, out));
            }
            Texture { levels }
        }

        /// Çift doğrusal örnek (sarmalı), seviye `lod` (0 = en ayrıntılı)
        #[inline]
        pub fn sample(&self, lod: usize, u: f32, v: f32) -> [f32; 3] {
            let (w, h, px) = &self.levels[lod.min(self.levels.len() - 1)];
            let (w, h) = (*w, *h);
            let x = u.rem_euclid(1.0) * w as f32 - 0.5;
            let y = v.rem_euclid(1.0) * h as f32 - 0.5;
            let x0 = x.floor();
            let y0 = y.floor();
            let fx = x - x0;
            let fy = y - y0;
            let xi = (x0 as i32).rem_euclid(w as i32) as usize;
            let yi = (y0 as i32).rem_euclid(h as i32) as usize;
            let xj = (xi + 1) % w;
            let yj = (yi + 1) % h;
            let a = px[yi * w + xi];
            let b = px[yi * w + xj];
            let c = px[yj * w + xi];
            let d = px[yj * w + xj];
            let mut o = [0.0f32; 3];
            for k in 0..3 {
                let top = a[k] as f32 + (b[k] as f32 - a[k] as f32) * fx;
                let bot = c[k] as f32 + (d[k] as f32 - c[k] as f32) * fx;
                o[k] = top + (bot - top) * fy;
            }
            o
        }

        pub fn size(&self) -> f32 {
            self.levels[0].0 as f32
        }
    }

    pub struct Model {
        pub meta: Meta,
        pub verts: Vec<Vertex>,
        pub tris: Vec<[u16; 3]>,
        pub tex: Option<Texture>,
        /// normal haritası (teğet uzayı, RGB = (x, y, z)·0,5 + 0,5): orijinal yüksek ayrıntılı yüzeyin kıvrımları
        pub nmap: Option<Texture>,
    }

    impl Model {
        pub fn parse(bytes: &[u8]) -> Result<Model, String> {
            if bytes.len() < 8 || &bytes[0..4] != b"ZXM1" {
                return Err("ZXM1 değil".into());
            }
            let jl = u32::from_le_bytes(bytes[4..8].try_into().unwrap()) as usize;
            let meta: Meta = serde_json::from_slice(&bytes[8..8 + jl]).map_err(|e| e.to_string())?;
            let mut off = 8 + jl;
            let need = off + meta.nverts * meta.vstride + meta.ntris * 6;
            if bytes.len() < need {
                return Err(format!("kısa dosya: {} < {}", bytes.len(), need));
            }
            let lo = V3::from(meta.lo);
            let span = V3::from(meta.hi) - lo;
            let u16a = |b: &[u8], o: usize| u16::from_le_bytes([b[o], b[o + 1]]) as f32;
            let mut verts = Vec::with_capacity(meta.nverts);
            for _ in 0..meta.nverts {
                let r = &bytes[off..off + meta.vstride];
                let p = v3(
                    lo.x + u16a(r, 0) / 65535.0 * span.x,
                    lo.y + u16a(r, 2) / 65535.0 * span.y,
                    lo.z + u16a(r, 4) / 65535.0 * span.z,
                );
                let n = v3(r[6] as i8 as f32, r[7] as i8 as f32, r[8] as i8 as f32).norm();
                let uv = [u16a(r, 10) / 65535.0, u16a(r, 12) / 65535.0];
                verts.push(Vertex { p, n, uv, b: [r[14], r[15]], w: r[16] as f32 / 255.0 });
                off += meta.vstride;
            }
            let mut tris = Vec::with_capacity(meta.ntris);
            for _ in 0..meta.ntris {
                let r = &bytes[off..off + 6];
                tris.push([u16a(r, 0) as u16, u16a(r, 2) as u16, u16a(r, 4) as u16]);
                off += 6;
            }
            Ok(Model { meta, verts, tris, tex: None, nmap: None })
        }

        pub fn part(&self, name: &str) -> Option<&PartDef> {
            self.meta.parts.iter().find(|p| p.name == name)
        }

        pub fn bone(&self, name: &str) -> Option<usize> {
            self.meta.bones.iter().position(|b| b.name == name)
        }
    }
}

pub mod rig {
    //! İskelet: kemik dünya dönüşümleri, doğrusal deri bağlama, iki kemikli IK.

    use crate::math::{v3, Xf, M3, V3};
    use crate::model::Model;

    pub const PELVIS: usize = 0;
    pub const SPINE: usize = 1;
    pub const HEAD: usize = 2;
    pub const UPPER_R: usize = 3;
    pub const FORE_R: usize = 4;
    pub const HAND_R: usize = 5;
    pub const UPPER_L: usize = 6;
    pub const FORE_L: usize = 7;
    pub const HAND_L: usize = 8;
    pub const THIGH_R: usize = 9;
    pub const SHIN_R: usize = 10;
    pub const THIGH_L: usize = 11;
    pub const SHIN_L: usize = 12;
    pub const NBONES: usize = 13;

    /// Kemiklerin yerel dönmeleri (ebeveyne göre, dinlenme pozundan) + kök kayması.
    #[derive(Clone, Debug)]
    pub struct Pose {
        pub local: [M3; NBONES],
        /// pelvis dünya kayması (metre)
        pub root_t: V3,
        /// tüm gövdenin dönmesi (ayak tabanı etrafında; takla, düşme)
        pub body: M3,
        pub body_pivot: V3,
    }

    impl Default for Pose {
        fn default() -> Self {
            Pose { local: [M3::IDENTITY; NBONES], root_t: V3::ZERO, body: M3::IDENTITY, body_pivot: V3::ZERO }
        }
    }

    pub struct Skeleton {
        pub head: Vec<V3>,
        pub parent: Vec<i32>,
        pub height: f32,
        /// avuç (tutma) noktaları, dinlenme pozu
        pub palm_r: V3,
        pub palm_l: V3,
    }

    impl Skeleton {
        pub fn of(m: &Model) -> Skeleton {
            let head: Vec<V3> = m.meta.bones.iter().map(|b| V3::from(b.head)).collect();
            let parent = m.meta.bones.iter().map(|b| b.parent).collect();
            let h = if m.meta.height > 0.0 { m.meta.height } else { 1.8 };
            let palm = |hand: usize, fore: usize| head[hand] + (head[hand] - head[fore]).norm() * (0.06 * h / 1.86);
            let palm_r = m.meta.palm_r.map(V3::from).unwrap_or_else(|| palm(HAND_R, FORE_R));
            let palm_l = m.meta.palm_l.map(V3::from).unwrap_or_else(|| palm(HAND_L, FORE_L));
            Skeleton { head, parent, height: h, palm_r, palm_l }
        }

        /// Kemik dünya dönüşümleri (dinlenme konumundaki noktayı pozdaki yerine taşır)
        pub fn world(&self, pose: &Pose) -> [Xf; NBONES] {
            let mut g = [M3::IDENTITY; NBONES];
            let mut xf = [Xf::IDENTITY; NBONES];
            for b in 0..NBONES {
                let p = self.parent[b];
                let (rot, pos) = if p < 0 {
                    (pose.local[b], self.head[b] + pose.root_t)
                } else {
                    let pi = p as usize;
                    (g[pi] * pose.local[b], xf[pi].apply(self.head[b]))
                };
                g[b] = rot;
                xf[b] = Xf::new(rot, pos - rot.apply(self.head[b]));
            }
            // tüm gövde dönmesi (ayak tabanı merkezli)
            let body = Xf::new(pose.body, pose.body_pivot - pose.body.apply(pose.body_pivot));
            for x in xf.iter_mut() {
                *x = x.then(&body);
            }
            xf
        }

        /// İki kemikli IK: `upper` kemiğinin yerel dönmesini ve `fore` kemiğininkini, `palm` noktası `target`a
        /// (dünya) ulaşacak şekilde ayarlar; dirsek `pole` yönüne kıvrılır. Ebeveyn dönüşümleri `pose`tan hesaplanır.
        pub fn solve_arm(&self, pose: &mut Pose, upper: usize, fore: usize, palm_rest: V3, target: V3, pole: V3) {
            // önce kol kemikleri dinlenmede: ebeveyn (spine) dünya dönüşümü
            pose.local[upper] = M3::IDENTITY;
            pose.local[fore] = M3::IDENTITY;
            let xf = self.world(pose);
            let par = self.parent[upper] as usize;
            let sh = xf[upper].apply(self.head[upper]);
            let el = xf[upper].apply(self.head[fore]);
            let pa = xf[upper].apply(palm_rest);
            let l1 = (el - sh).len();
            let l2 = (pa - el).len();
            let mut d = target - sh;
            let mut dist = d.len().max(1e-5);
            let maxr = (l1 + l2) * 0.985;
            let minr = (l1 - l2).abs() + 0.02;
            if dist > maxr {
                d = d * (maxr / dist);
                dist = maxr;
            } else if dist < minr {
                d = d * (minr / dist);
                dist = minr;
            }
            let dir = d * (1.0 / dist);
            let ca = ((l1 * l1 + dist * dist - l2 * l2) / (2.0 * l1 * dist)).clamp(-1.0, 1.0);
            let sa = (1.0 - ca * ca).max(0.0).sqrt();
            let mut pl = pole - dir * pole.dot(dir);
            if pl.len() < 1e-4 {
                pl = v3(0.0, -1.0, 0.0);
            }
            let pl = pl.norm();
            let el_new = sh + (dir * ca + pl * sa) * l1;
            let r_up = M3::from_to(el - sh, el_new - sh);
            let fa = r_up.apply(pa - el);
            let r_fo = M3::from_to(fa, sh + d - el_new);
            // dünya dönmelerini yerel dönmelere çevir
            let gp = xf[par].r;
            let g_up = r_up * gp;
            let g_fo = r_fo * g_up;
            pose.local[upper] = gp.transpose() * g_up;
            pose.local[fore] = g_up.transpose() * g_fo;
        }
    }

    /// Deri bağlanmış köşe konum + normali (dünya)
    pub fn skin(m: &Model, xf: &[Xf; NBONES], out_p: &mut Vec<V3>, out_n: &mut Vec<V3>) {
        out_p.clear();
        out_n.clear();
        for v in &m.verts {
            let a = &xf[v.b[0] as usize];
            let b = &xf[v.b[1] as usize];
            let w = v.w;
            let p = a.apply(v.p) * w + b.apply(v.p) * (1.0 - w);
            let n = a.r.apply(v.n) * w + b.r.apply(v.n) * (1.0 - w);
            out_p.push(p);
            out_n.push(n);
        }
    }
}

pub mod service {
    //! Oyunun kullandığı üst katman: modelleri tutar, karakter (+ silah) ve araç (+ sürücü) karelerini çizer,
    //! efektler için ekran noktalarını (silah ucu, namlu, avuç, baş) döndürür.

    use crate::anim::{self, In, Style, Wk};
    use crate::math::{v3, Xf, M3, V3};
    use crate::model::{Model, Texture};
    use crate::raster::Light;
    use crate::rig::{self, Skeleton, HAND_R, HEAD, SPINE};
    use crate::{render, transform_model, Image, Item, Settings};
    use std::collections::HashMap;

    /// Motosiklet eyeri: gövdenin orta şeridinde, gidonun arkasındaki en alçak üst nokta (sele çukuru)
    fn seat_of(m: &Model) -> V3 {
        let l = m.meta.length.max(0.5);
        let n = 16usize;
        let (y0, y1) = (-0.05 * l, 0.32 * l);
        let mut top = vec![f32::MIN; n];
        for v in &m.verts {
            if v.p.x.abs() < 0.12 * l / 2.3 && v.p.y >= y0 && v.p.y < y1 {
                let b = (((v.p.y - y0) / (y1 - y0)) * n as f32) as usize;
                let b = b.min(n - 1);
                top[b] = top[b].max(v.p.z);
            }
        }
        let (mut bi, mut bz) = (n / 2, f32::MAX);
        for (i, &z) in top.iter().enumerate() {
            if z > 0.2 * l / 2.3 && z < bz {
                bz = z;
                bi = i;
            }
        }
        if bz == f32::MAX {
            return v3(0.0, 0.10 * l, 0.36 * l);
        }
        v3(0.0, y0 + (bi as f32 + 0.5) / n as f32 * (y1 - y0), bz)
    }

    /// Efekt noktaları (çıktı resmi koordinatında) ve güçler
    #[derive(Clone, Copy, Debug, Default)]
    pub struct Points {
        pub tip: [f32; 2],
        pub base: [f32; 2],
        pub muzzle: [f32; 2],
        pub palm: [f32; 2],
        pub head: [f32; 2],
        pub trail: f32,
        pub flash: f32,
        /// silahın türü (Wk sırası) — efekt rengi
        pub weapon: u8,
        /// silahın arka ucu (roketatarın arka alevi, testere sapı)
        pub rear: [f32; 2],
        /// yakın dövüş kombosunun vuruş sırası (0, 1, 2)
        pub stage: u8,
    }

    impl Points {
        pub const LEN: usize = 16;
        pub fn write(&self, o: &mut [f32]) {
            let v = [
                self.tip[0], self.tip[1], self.base[0], self.base[1], self.muzzle[0], self.muzzle[1], self.palm[0], self.palm[1], self.head[0],
                self.head[1], self.trail, self.flash, self.weapon as f32, self.rear[0], self.rear[1], self.stage as f32,
            ];
            o[..Self::LEN].copy_from_slice(&v);
        }
    }

    pub struct ActorReq<'a> {
        /// karakter modeli; "+kanat" eki sırta kanat takar (ör. "kael+wings_s1")
        pub ch: &'a str,
        pub weapon: &'a str,
        pub anim: u8,
        pub t: f32,
        pub period: f32,
        pub yaw: f32,
        pub pitch: f32,
        pub scale: f32,
        /// kenar yumuşatma çarpanı (1-3)
        pub ssaa: u8,
        /// durum bayrakları: anim::F_EMPTY (roketatar boş), anim::F_IRON (demir alet)
        pub flags: u32,
    }

    pub struct VehicleReq<'a> {
        pub name: &'a str,
        pub yaw: f32,
        pub pitch: f32,
        pub scale: f32,
        /// tekerlek dönüş açısı (derece)
        pub wheel: f32,
        /// gövde sarsıntısı (m)
        pub bounce: f32,
        /// öne/arkaya eğim (derece; hızlanma/fren)
        pub tilt: f32,
        /// sürücü (motosiklette görünür) — boş ise yok
        pub rider: &'a str,
        pub rider_t: f32,
        /// kenar yumuşatma çarpanı (1-3)
        pub ssaa: u8,
    }

    #[derive(Default)]
    pub struct Service {
        models: HashMap<String, Model>,
        skels: HashMap<String, Skeleton>,
        bp: Vec<V3>,
        bn: Vec<V3>,
        wp: Vec<V3>,
        wn: Vec<V3>,
        mp: Vec<V3>,
        mn: Vec<V3>,
        gp: Vec<V3>,
        gn: Vec<V3>,
        /// karakter başına sırt noktası (dinlenme pozu): kanatların takıldığı yer
        backs: HashMap<String, V3>,
        light: Option<Light>,
        /// yalnız dökme aracı: çizilecek parçalar (1 gövde, 2 silah, 4 kanat; 0 hepsi)
        pub parts: u8,
        /// silah yön ve yukarı vektörleri (px/m), sırt noktası, önde mi
        pub extra: [f32; 8],
    }

    /// Kanat çırpma frekansı (Hz): animasyon döngüsüyle aynı turda kapanır (önbellekteki kare döngüsü dikişsiz)
    fn flap_hz(anim: u8, heavy: f32) -> f32 {
        match anim {
            anim::a::WALK | anim::a::PISTOL_WALK | anim::a::RIFLE_WALK => 1.12 * (1.0 - 0.15 * heavy),
            anim::a::RUN => 1.45 * (1.0 - 0.15 * heavy),
            anim::a::ROLL => 0.0,
            _ => 0.32,
        }
    }

    /// Sırt noktası: omuz küreği yüksekliğinde gövde ortasının arka yüzeyi
    fn back_of(m: &Model) -> V3 {
        let h = if m.meta.height > 0.0 { m.meta.height } else { 1.8 };
        let s = h / 1.86;
        let mut y = f32::MIN;
        for v in &m.verts {
            if v.p.x.abs() < 0.10 * s && v.p.z > 0.66 * h && v.p.z < 0.76 * h {
                y = y.max(v.p.y);
            }
        }
        if y == f32::MIN {
            y = 0.12 * s;
        }
        v3(0.0, y - 0.02 * s, 0.71 * h)
    }

    impl Service {
        pub fn new() -> Service {
            Service { light: Some(Light::default()), ..Default::default() }
        }

        pub fn load(&mut self, name: &str, zxm: &[u8], tw: usize, th: usize, rgba: &[u8]) -> Result<(), String> {
            let mut m = Model::parse(zxm)?;
            if tw > 0 && th > 0 && rgba.len() >= tw * th * 4 {
                m.tex = Some(Texture::from_rgba(tw, th, rgba));
            }
            if !m.meta.bones.is_empty() {
                self.skels.insert(name.to_string(), Skeleton::of(&m));
            }
            self.models.insert(name.to_string(), m);
            Ok(())
        }

        /// Modelin normal haritası (isteğe bağlı; model önce yüklenmiş olmalı)
        pub fn load_normal(&mut self, name: &str, tw: usize, th: usize, rgba: &[u8]) -> bool {
            match self.models.get_mut(name) {
                Some(m) if tw > 0 && th > 0 && rgba.len() >= tw * th * 4 => {
                    m.nmap = Some(Texture::from_rgba(tw, th, rgba));
                    true
                }
                _ => false,
            }
        }

        pub fn has(&self, name: &str) -> bool {
            self.models.contains_key(name)
        }

        /// Karakter karesi
        pub fn actor(&mut self, r: &ActorReq) -> Option<(Image, Points)> {
            let (ch, wings) = r.ch.split_once('+').unwrap_or((r.ch, ""));
            let m = self.models.get(ch)?;
            let sk = self.skels.get(ch)?;
            let mut wk = Wk::from_model(r.weapon);
            if wk != Wk::None && !self.models.contains_key(wk.model()) {
                wk = Wk::None;
            }
            let style = Style::of(ch);
            let mut inp = In::new(r.anim, r.t, r.period, wk, style);
            inp.flags = r.flags;
            let shown = anim::key_of(&inp, sk.height / 1.86).shown;
            let wm = if shown != Wk::None { self.models.get(shown.model()) } else { None };
            if let Some(w) = wm {
                inp.wback = -w.meta.back;
                if let Some(pd) = w.part("mag") {
                    inp.pivot = V3::from(pd.pivot);
                }
            }
            let out = anim::evaluate(sk, &inp);
            rig::skin(m, &out.world, &mut self.bp, &mut self.bn);
            // kanatlar: sırta (göğüs kemiğiyle), iki kanat kökünden çırpılır
            let gm = if wings.is_empty() { None } else { self.models.get(wings) };
            if let Some(g) = gm {
                if !self.backs.contains_key(ch) {
                    self.backs.insert(ch.to_string(), back_of(m));
                }
                let back = self.backs[ch];
                let s = sk.height / 1.86;
                let hz = flap_hz(r.anim, style.heavy);
                let ph = r.t * std::f32::consts::TAU * hz;
                // V18: ikinci harmonik çırpışa hız farkı verir (aşağı vuruş hızlı, yukarı kalkış yavaş); döngü dikişsiz kalır
                let w = ph.sin() + 0.24 * (2.0 * ph + 0.9).sin();
                // belirgin çırpar: boşta geniş ve yavaş, koşarken çok geniş; arkaya 12° yatık
                let amp = if hz > 1.0 { 32.0 } else { 17.0 };
                let open = -6.0 + amp * w;
                let place = Xf::new(M3::rx(-12.0), back).then(&out.world[SPINE]);
                let scale = s;
                self.gp.clear();
                self.gn.clear();
                let mut owner = vec![0u8; g.verts.len()];
                if let Some(pl) = g.part("wing_l") {
                    for t in &g.tris[pl.start as usize..(pl.start + pl.count) as usize] {
                        for &i in t {
                            owner[i as usize] = 1;
                        }
                    }
                }
                let pr = g.part("wing_r").map(|p| V3::from(p.pivot)).unwrap_or(V3::ZERO);
                let pl = g.part("wing_l").map(|p| V3::from(p.pivot)).unwrap_or(V3::ZERO);
                // sağ kanat (−X) Y ekseni etrafında: + açı ucu yukarı; sol kanat ters
                // kanat boyu: kökten en uzak köşe (uç, kökten daha çok ve gecikmeli döner: kanat esner)
                let span = |piv: V3, mine: u8| {
                    g.verts.iter().enumerate().filter(|(i, _)| owner[*i] == mine).map(|(_, v)| (v.p.x - piv.x).abs()).fold(0.05_f32, f32::max)
                };
                let (span_r, span_l) = (span(pr, 0), span(pl, 1));
                let lag = ((ph - 0.7).sin() + 0.24 * (2.0 * (ph - 0.7) + 0.9).sin()) * amp - amp * w;
                for (i, v) in g.verts.iter().enumerate() {
                    let (sgn, piv, sp) = if owner[i] == 1 { (1.0, pl, span_l) } else { (-1.0, pr, span_r) };
                    let tip = ((v.p.x - piv.x).abs() / sp).clamp(0.0, 1.0);
                    let ang = open * (0.55 + 0.45 * tip) + lag * tip * tip;
                    let rot = M3::ry(-sgn * ang) * M3::rz(-sgn * 6.0);
                    let p = piv + rot.apply(v.p - piv);
                    self.gp.push(place.apply(p * scale));
                    self.gn.push(place.r.apply(rot.apply(v.n)));
                }
            }
            let mut items = vec![Item { model: m, pos: &self.bp, nrm: &self.bn, range: None, id: 1, glow: 0.0 }];
            if let Some(g) = gm {
                items.push(Item { model: g, pos: &self.gp, nrm: &self.gn, range: None, id: 4, glow: 0.0 });
            }
            let mut pts = Points { weapon: Wk::ALL.iter().position(|w| *w == shown).unwrap_or(0) as u8, ..Default::default() };
            let mut wxf = None;
            if let (Some(xf), Some(w)) = (out.weapon, wm) {
                transform_model(w, &xf, &mut self.wp, &mut self.wn);
                let rng = match (out.mag_hidden, w.part("mag")) {
                    (true, Some(pd)) => Some((0usize, pd.start as usize)),
                    _ => None,
                };
                items.push(Item { model: w, pos: &self.wp, nrm: &self.wn, range: rng, id: 2, glow: shown.glow() });
                wxf = Some((xf, w));
                if let (Some(mx), Some(pd)) = (out.mag, w.part("mag")) {
                    let piv = V3::from(pd.pivot);
                    let xf2 = Xf::new(mx.r, mx.t - mx.r.apply(piv));
                    transform_model(w, &xf2, &mut self.mp, &mut self.mn);
                    items.push(Item { model: w, pos: &self.mp, nrm: &self.mn, range: Some((pd.start as usize, pd.count as usize)), id: 3, glow: 0.0 });
                }
            }
            let s = Settings { yaw: r.yaw, pitch: r.pitch, scale: r.scale, ssaa: r.ssaa, outline_px: 1 };
            if self.parts != 0 {
                let p = self.parts;
                items.retain(|i| (i.id == 1 && p & 1 != 0) || ((i.id == 2 || i.id == 3) && p & 2 != 0) || (i.id == 4 && p & 4 != 0));
            }
            let img = render(&items, &s, self.light.as_ref().unwrap());
            {
                let q = |p: V3| crate::project_point(&s, &img, p);
                if let Some(xf) = out.weapon {
                    let o = q(xf.apply(V3::ZERO));
                    let d = q(xf.apply(v3(1.0, 0.0, 0.0)));
                    let u = q(xf.apply(v3(0.0, 0.0, 1.0)));
                    let m = q(xf.apply(v3(0.3, 0.0, 0.0)));
                    let c = q(out.world[SPINE].apply(sk.head[SPINE] + v3(0.0, 0.0, 0.15)));
                    self.extra[0] = d.0 - o.0; self.extra[1] = d.1 - o.1; self.extra[2] = u.0 - o.0; self.extra[3] = u.1 - o.1;
                    self.extra[6] = m.2 - c.2; self.extra[7] = 1.0;
                } else { self.extra = [0.0; 8]; }
                let bk = back_of(m);
                let b = q(out.world[SPINE].apply(bk));
                self.extra[4] = b.0; self.extra[5] = b.1;
            }
            let pp = |p: V3| {
                let q = crate::project_point(&s, &img, p);
                [q.0, q.1]
            };
            if let Some((xf, w)) = wxf {
                pts.tip = pp(xf.apply(v3(w.meta.tip, 0.0, 0.0)));
                pts.base = pp(xf.apply(v3(w.meta.tip * 0.35, 0.0, 0.0)));
                let mz = w.meta.muzzle.map(V3::from).unwrap_or(v3(w.meta.tip, 0.0, 0.0));
                pts.muzzle = pp(xf.apply(mz));
                pts.rear = pp(xf.apply(v3(w.meta.back, 0.0, 0.0)));
            }
            pts.palm = pp(out.world[HAND_R].apply(sk.palm_r));
            pts.head = pp(out.world[HEAD].apply(sk.head[HEAD] + v3(0.0, 0.0, 0.18 * sk.height / 1.86)));
            pts.trail = out.trail;
            pts.flash = out.muzzle;
            pts.stage = out.stage;
            Some((img, pts))
        }

        /// Araç karesi (tekerlek dönüşü, sarsıntı, eğim; motosiklette sürücü)
        pub fn vehicle(&mut self, r: &VehicleReq) -> Option<(Image, Points)> {
            let m = self.models.get(r.name)?;
            let parts: Vec<_> = m.meta.parts.iter().map(|p| (p.name.clone(), p.start as usize, p.count as usize, V3::from(p.pivot))).collect();
            // gövde: arka tekerlek etrafında eğim + sarsıntı; tekerlekler kendi eksenlerinde döner
            let rear = parts.iter().find(|p| p.0 == "wheel_r").map(|p| p.3).unwrap_or(V3::ZERO);
            let body = Xf::new(M3::rx(r.tilt), rear - M3::rx(r.tilt).apply(rear) + v3(0.0, 0.0, r.bounce));
            let mut pos = vec![V3::ZERO; m.verts.len()];
            let mut nrm = vec![V3::ZERO; m.verts.len()];
            let mut owner = vec![0u8; m.verts.len()];
            for (pi, p) in parts.iter().enumerate() {
                for t in &m.tris[p.1..p.1 + p.2] {
                    for &i in t {
                        owner[i as usize] = pi as u8;
                    }
                }
            }
            for (i, v) in m.verts.iter().enumerate() {
                let p = parts.get(owner[i] as usize);
                let xf = match p {
                    Some(p) if p.0.starts_with("wheel") => {
                        let rw = M3::rx(-r.wheel);
                        Xf::new(rw, p.3 - rw.apply(p.3)).then(&Xf::new(M3::rx(r.tilt), rear - M3::rx(r.tilt).apply(rear)))
                    }
                    _ => body,
                };
                pos[i] = xf.apply(v.p);
                nrm[i] = xf.r.apply(v.n);
            }
            let mut items = vec![Item { model: m, pos: &pos, nrm: &nrm, range: None, id: 1, glow: 0.0 }];
            // motosiklet sürücüsü: oturma pozunda, eyerin üstünde
            let mut rider_ok = false;
            if !r.rider.is_empty() {
                if let (Some(cm), Some(sk)) = (self.models.get(r.rider), self.skels.get(r.rider)) {
                    let inp = In::new(anim::a::RIDE, r.rider_t, 1.0, Wk::None, Style::of(r.rider));
                    let mut out = anim::evaluate(sk, &inp);
                    // oturma pozundaki kalça eklemi eyerin üstüne (kalça kemiği eyer yüzeyinden ~10 cm yukarıda)
                    let seat = seat_of(m);
                    let hip = out.world[rig::PELVIS].apply(sk.head[rig::PELVIS]);
                    let place = Xf::new(M3::IDENTITY, seat + v3(0.0, 0.0, 0.10 * sk.height / 1.86) - hip).then(&body);
                    for x in out.world.iter_mut() {
                        *x = x.then(&place);
                    }
                    rig::skin(cm, &out.world, &mut self.bp, &mut self.bn);
                    rider_ok = true;
                    let _ = cm;
                }
            }
            if rider_ok {
                let cm = self.models.get(r.rider).unwrap();
                items.push(Item { model: cm, pos: &self.bp, nrm: &self.bn, range: None, id: 2, glow: 0.0 });
            }
            let s = Settings { yaw: r.yaw, pitch: r.pitch, scale: r.scale, ssaa: r.ssaa, outline_px: 1 };
            let img = render(&items, &s, self.light.as_ref().unwrap());
            let mut pts = Points::default();
            let rw = parts.iter().find(|p| p.0 == "wheel_r").map(|p| p.3).unwrap_or(V3::ZERO);
            let q = crate::project_point(&s, &img, body.apply(v3(rw.x, rw.y, 0.0)));
            pts.base = [q.0, q.1];
            let fw = parts.iter().find(|p| p.0 == "wheel_f").map(|p| p.3).unwrap_or(V3::ZERO);
            let q = crate::project_point(&s, &img, body.apply(v3(fw.x, fw.y, 0.0)));
            pts.tip = [q.0, q.1];
            let q = crate::project_point(&s, &img, body.apply(v3(0.0, rw.y + 0.15 * m.meta.length, 0.45)));
            pts.muzzle = [q.0, q.1];
            Some((img, pts))
        }
    }
}
