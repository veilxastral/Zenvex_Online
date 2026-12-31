//! Çizimden yüzey yönü çıkarır: hangi piksel sola, sağa, yukarı bakıyor ve hangisi kendi parlıyor. Sonuç yarı boyda bir resimdir;
//! kırmızı ve yeşil yönü, mavi parlayan yeri (yarısından yukarı) ya da metalin parlaklığını (yarısından aşağı), saydamlık ise ışığın
//! giremediği kuytuyu taşır. Pakette ayrı dosya durmaz, sayfa açılırken bir kez hesaplanır.

/// Bir görselin sayfadaki yeri. `flat`: zemin gibi kenarı olmayan resim; `glow`: kor, lamba, zehir gibi parlayan yeri olan
pub struct Piece {
    pub x: usize,
    pub y: usize,
    pub w: usize,
    pub h: usize,
    pub flat: bool,
    pub glow: bool,
}

/// Kayan ortalama; resmin dışı sıfır sayılır (`rim` ise kenar pikseli sürer)
fn smooth(from: &[f32], to: &mut [f32], w: usize, h: usize, r: usize, rim: bool) {
    let mut line = vec![0.0f32; w.max(h)];
    let k = 1.0 / (2 * r + 1) as f32;
    let mut run = |data: &mut [f32], start: usize, step: usize, n: usize| {
        for (i, v) in line[..n].iter_mut().enumerate() {
            *v = data[start + i * step];
        }
        let at = |i: isize| match usize::try_from(i) {
            Ok(i) if i < n => line[i],
            _ if rim => line[i.clamp(0, n as isize - 1) as usize],
            _ => 0.0,
        };
        let mut sum: f32 = (-(r as isize)..=r as isize).map(at).sum();
        for i in 0..n {
            data[start + i * step] = sum * k;
            sum += at((i + r + 1) as isize) - at(i as isize - r as isize);
        }
    };
    to.copy_from_slice(from);
    for y in 0..h {
        run(to, y * w, 1, w);
    }
    for x in 0..w {
        run(to, x, w, h);
    }
}

/// `page`: saydamlıkla çarpılmış RGBA; `out`: yarı boyda RGBA, `width / 2` genişliğinde
pub fn relief(page: &[u8], width: usize, height: usize, pieces: &[Piece], out: &mut [u8]) {
    let wide = width / 2;
    for p in out.as_chunks_mut::<4>().0 {
        *p = [128, 128, 128, 255];
    }
    for p in pieces {
        let (w, h) = (p.w / 2, p.h / 2);
        if w < 3 || h < 3 || p.x + p.w > width || p.y + p.h > height {
            continue;
        }
        let mut body = vec![0.0f32; w * h];
        let mut tone = vec![0.0f32; w * h];
        let mut heat = vec![0.0f32; w * h];
        let mut steel = vec![0.0f32; w * h];
        for y in 0..h {
            for x in 0..w {
                let mut s = [0.0f32; 4];
                for (dx, dy) in [(0, 0), (1, 0), (0, 1), (1, 1)] {
                    let i = ((p.y + y * 2 + dy) * width + p.x + x * 2 + dx) * 4;
                    for c in 0..4 {
                        s[c] += page[i + c] as f32 / 1020.0;
                    }
                }
                let i = y * w + x;
                body[i] = s[3];
                tone[i] = s[0] * 0.3 + s[1] * 0.55 + s[2] * 0.15;
                let (top, low) = (s[0].max(s[1]).max(s[2]), s[0].min(s[1]).min(s[2]));
                // renksiz ve açık ton metaldir; ne kadar parladığını komşusuyla farkı söyler (aşağıda)
                steel[i] = (1.0 - (top - low) / top.max(0.01) * 4.0).clamp(0.0, 1.0)
                    * ((top - 0.22) * 2.4).clamp(0.0, 1.0);
                if p.glow {
                    heat[i] = ((top - 0.55) * 2.6).clamp(0.0, 1.0)
                        * ((top - low) / top.max(0.01) * 2.2 - 0.7).clamp(0.0, 1.0);
                }
            }
        }
        // iki ölçekte şişen gövde (kenarlar dışa döner) ve çizimin kendi ışığından gelen ince ayrıntı
        let mut wave = vec![0.0f32; w * h];
        let mut form = vec![0.0f32; w * h];
        if !p.flat {
            for (r, k) in [((w.min(h) / 7).clamp(2, 26), 1.5), (2, 0.55)] {
                smooth(&body, &mut wave, w, h, r, false);
                let once = wave.clone();
                smooth(&once, &mut wave, w, h, r, false);
                for (f, v) in form.iter_mut().zip(&wave) {
                    *f += v * r as f32 * k;
                }
            }
        }
        smooth(&tone, &mut wave, w, h, 1, true);
        let detail = if p.flat { 3.4 } else { 3.0 };
        for (f, (v, t)) in form.iter_mut().zip(wave.iter().zip(&tone)) {
            *f += (v * 0.6 + t * 0.4) * detail;
        }
        // kuytu: çevresinden koyu ve alçakta kalan yere ışık az girer (saçak altı, kaya çatlağı, kumaş kıvrımı, taşların arası)
        let mut around = vec![0.0f32; w * h];
        smooth(
            &tone,
            &mut around,
            w,
            h,
            if p.flat {
                3
            } else {
                (w.min(h) / 16).clamp(2, 8)
            },
            true,
        );
        let deep = if p.flat { 1.6 } else { 2.3 };
        for y in 0..h {
            for x in 0..w {
                let i = y * w + x;
                if body[i] < 0.05 {
                    continue;
                }
                let (l, r) = (form[i - x.min(1)], form[i + (w - 1 - x).min(1)]);
                let (u, d) = (form[i - w * y.min(1)], form[i + w * (h - 1 - y).min(1)]);
                let (nx, ny) = ((l - r) * 0.9, (d - u) * 0.9);
                let k = 1.0 / (1.0 + nx * nx + ny * ny).sqrt();
                let at = ((p.y / 2 + y) * wide + p.x / 2 + x) * 4;
                out[at] = (128.0 + nx * k * 127.0) as u8;
                out[at + 1] = (128.0 + ny * k * 127.0) as u8;
                // yere yakın yer gökten daha az ışık alır
                let ground = if p.flat {
                    1.0
                } else {
                    1.0 - 0.24 * (1.0 - (h - y) as f32 / (h as f32 * 0.16)).max(0.0)
                };
                let shine = if p.flat || heat[i] > 0.0 {
                    0.0
                } else {
                    steel[i] * ((tone[i] - wave[i]).abs() * 7.0 + 0.25).min(1.0)
                };
                out[at + 2] = (128.0 + (heat[i] - shine) * 127.0) as u8;
                out[at + 3] = (255.0
                    * (1.0 - ((around[i] - wave[i]) * deep).clamp(0.0, 0.42))
                    * ground) as u8;
            }
        }
    }
}
