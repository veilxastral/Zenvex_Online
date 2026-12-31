//! Yaşayan doğa: gün ve gece, ay, mevsim ve hava. Hepsi yalnız gerçek saatten hesaplanır; aynı anda oynayan herkes aynı göğü görür,
//! sunucu ile telefon arasında gönderilmesi gerekmez.

/// Bir oyun günü (saniye): şafak, gündüz, akşam, gece
pub const DAY: f64 = 2400.0;
const DAWN: f64 = 120.0;
const DUSK: f64 = 240.0;
/// Mevsime göre gündüzün uzunluğu; günün kalanı gecedir
const BRIGHT: [f64; 4] = [1320.0, 1560.0, 1320.0, 1080.0];
const WEEK: f64 = 604_800.0;
/// İlk mevsim değişimi: 5 Ocak 1970 Pazartesi 05.00 (Türkiye)
const FIRST_MONDAY: f64 = 4.0 * 86_400.0 + 2.0 * 3600.0;
/// Hava parçası (saniye) ve geçişi
const SPELL: f64 = 480.0;
const SPELL_FADE: f64 = 45.0;

pub const SPRING: usize = 0;
pub const SUMMER: usize = 1;
pub const AUTUMN: usize = 2;
pub const WINTER: usize = 3;

#[derive(Clone, Copy, PartialEq, Eq, Debug)]
#[repr(u8)]
pub enum Weather {
    Clear,
    Cloudy,
    Rain,
    Storm,
    Fog,
    Snow,
    Blizzard,
    Sandstorm,
}
use Weather::*;

#[derive(Clone, Copy, Debug)]
pub struct Sky {
    /// oyun saati (0-24)
    pub hour: f32,
    /// aydınlık: 1 gündüz, gece aya göre 0,15-0,32
    pub light: f32,
    /// ayın doluluğu (0 yeni ay, 1 dolunay)
    pub moon: f32,
    pub season: usize,
    /// sonraki mevsime geçiş (son 24 saatte 0 → 1)
    pub turn: f32,
    pub weather: Weather,
    /// havanın gücü (parça başında ve sonunda yumuşak)
    pub strength: f32,
    /// rüzgâr (0-1)
    pub wind: f32,
    /// yerdeki kar örtüsü ve ıslaklık (0-1)
    pub snow: f32,
    pub wet: f32,
    /// dünyanın üstüne çarpılan ışık rengi
    pub tint: [f32; 3],
    /// güneş (1 gündüz, 0 gece) ve ufuk kızıllığı
    pub sun: f32,
    pub glow: f32,
}

fn smooth(t: f64) -> f64 {
    let t = t.clamp(0.0, 1.0);
    t * t * (3.0 - 2.0 * t)
}

fn hash(a: i64, b: i64) -> f32 {
    let mut h = (a as u64).wrapping_mul(0x9E37_79B9_7F4A_7C15)
        ^ (b as u64).wrapping_mul(0xC2B2_AE3D_27D4_EB4F);
    h = (h ^ (h >> 29)).wrapping_mul(0xBF58_476D_1CE4_E5B9);
    ((h ^ (h >> 32)) & 0xFFFF) as f32 / 65_535.0
}

fn mix(a: [f32; 3], b: [f32; 3], t: f32) -> [f32; 3] {
    std::array::from_fn(|i| a[i] + (b[i] - a[i]) * t)
}

/// Haftanın mevsimi ve sıradakine geçiş
fn season(utc: f64) -> (usize, f32) {
    let week = (utc - FIRST_MONDAY) / WEEK;
    // 21 Aralık 2026 haftası kıştır
    let turn = smooth((week.fract() * 7.0 - 6.0).max(0.0)) as f32;
    ((week.floor() as i64 + 3).rem_euclid(4) as usize, turn)
}

/// Bölgenin iklimi: limanda hep kış, çölde kar ve yaprak yok (kışın ayaz)
fn climate(area: usize, season: usize) -> usize {
    match area {
        crate::areas::HARBOR => WINTER,
        crate::areas::DESERT if season == WINTER => AUTUMN,
        _ => season,
    }
}

/// Mevsime göre hava olasılıkları (toplam 100)
fn chances(area: usize, season: usize) -> &'static [(Weather, u32)] {
    match (area, season) {
        (crate::areas::DESERT, SUMMER) => &[(Clear, 60), (Cloudy, 5), (Sandstorm, 35)],
        (crate::areas::DESERT, _) => &[(Clear, 65), (Cloudy, 15), (Sandstorm, 15), (Rain, 5)],
        (crate::areas::HARBOR, SUMMER) => &[(Clear, 45), (Cloudy, 25), (Snow, 20), (Fog, 10)],
        (crate::areas::HARBOR, _) => &[
            (Clear, 20),
            (Cloudy, 15),
            (Snow, 35),
            (Blizzard, 20),
            (Fog, 10),
        ],
        (crate::areas::SWAMP, WINTER) => &[(Cloudy, 25), (Fog, 45), (Snow, 30)],
        (crate::areas::SWAMP, _) => &[(Clear, 20), (Cloudy, 15), (Rain, 25), (Fog, 40)],
        (_, SPRING) => &[(Clear, 45), (Cloudy, 15), (Rain, 30), (Fog, 10)],
        (_, SUMMER) => &[(Clear, 75), (Cloudy, 13), (Storm, 12)],
        (_, AUTUMN) => &[(Clear, 35), (Cloudy, 25), (Rain, 18), (Fog, 22)],
        _ => &[(Clear, 35), (Cloudy, 20), (Snow, 35), (Blizzard, 10)],
    }
}

/// Yeni oyuncunun saati: açılış gecesinden şafakta, açık havada uyanır; bir oyun günü içinde herkesin saatine yavaşça yetişir
pub fn own_sky(utc: f64, area: usize, morning: f64) -> Sky {
    let since = utc - morning;
    if morning <= 0.0 || !(0.0..DAY).contains(&since) {
        return sky(utc, area);
    }
    let shift = (DAWN * 0.7 - morning.rem_euclid(DAY) + DAY * 0.5).rem_euclid(DAY) - DAY * 0.5;
    weathered(
        utc + shift * (1.0 - smooth(since / DAY)),
        area,
        smooth((since - 420.0) / 60.0) as f32,
    )
}

/// Bölgenin gökyüzü; [utc] 1970'ten beri saniye
pub fn sky(utc: f64, area: usize) -> Sky {
    weathered(utc, area, 1.0)
}

/// [force]: havanın gücü (0 açık gök)
fn weathered(utc: f64, area: usize, force: f32) -> Sky {
    if area == crate::areas::PAST {
        // yangın gecesi: gök kızıl, rüzgâr sert
        return Sky {
            light: 0.42,
            moon: 0.0,
            season: AUTUMN,
            turn: 0.0,
            weather: Clear,
            strength: 0.0,
            wind: 0.8,
            snow: 0.0,
            wet: 0.0,
            tint: [0.46, 0.37, 0.44],
            sun: 0.0,
            glow: 0.0,
            ..sky(utc, crate::areas::FOREST)
        };
    }
    if area == crate::areas::DEEP {
        // yerin altı: hava ve mevsim yok, köklerin kendi soluk ışığı var
        return Sky {
            light: 0.32,
            moon: 0.0,
            season: SUMMER,
            turn: 0.0,
            weather: Clear,
            strength: 0.0,
            wind: 0.1,
            snow: 0.0,
            wet: 0.0,
            tint: [0.54, 0.62, 0.82],
            sun: 0.0,
            glow: 0.0,
            ..sky(utc, crate::areas::FOREST)
        };
    }
    let day = (utc / DAY).floor();
    let t = utc - day * DAY;
    let (year_season, turn) = season(utc);
    let bright = BRIGHT[year_season];
    let night = DAY - DAWN - DUSK - bright;
    // şafak 05-07, gündüz 07-19, akşam 19-21, gece 21-05
    let (hour, sun) = if t < DAWN {
        (5.0 + 2.0 * t / DAWN, smooth(t / DAWN))
    } else if t < DAWN + bright {
        (7.0 + 12.0 * (t - DAWN) / bright, 1.0)
    } else if t < DAWN + bright + DUSK {
        let k = (t - DAWN - bright) / DUSK;
        (19.0 + 2.0 * k, 1.0 - smooth(k))
    } else {
        (
            (21.0 + 8.0 * (t - DAWN - bright - DUSK) / night) % 24.0,
            0.0,
        )
    };
    let (sun, hour) = (sun as f32, hour as f32);
    let moon = 0.5 - 0.5 * ((day.rem_euclid(8.0) / 8.0 * std::f64::consts::TAU).cos() as f32);
    let season = climate(area, year_season);
    let turn = if climate(area, (year_season + 1) % 4) == season {
        0.0
    } else {
        turn
    };

    let spell = (utc / SPELL).floor();
    let into = utc - spell * SPELL;
    // haftanın son günü mevsim döner: karlar eriyince hava da yeni mevsimindir
    let ahead = if turn > 0.5 {
        climate(area, (year_season + 1) % 4)
    } else {
        season
    };
    let list = chances(area, ahead);
    let mut roll = (hash(spell as i64, area as i64) * 100.0) as u32;
    let mut weather = Clear;
    for &(w, n) in list {
        weather = w;
        if roll < n {
            break;
        }
        roll -= n;
    }
    if force <= 0.0 {
        weather = Clear;
    }
    let strength = (smooth(into / SPELL_FADE) * smooth((SPELL - into) / SPELL_FADE)) as f32
        * (0.7 + 0.3 * hash(spell as i64, 77 + area as i64))
        * force;
    let calm = 0.18 + 0.14 * hash(spell as i64, 31);
    let wind = calm
        + strength
            * match weather {
                Storm | Blizzard | Sandstorm => 0.75,
                Rain | Snow | Cloudy => 0.25,
                _ => 0.0,
            };

    let near = |s: usize| {
        if season == s {
            1.0 - turn
        } else if (season + 1) % 4 == s {
            turn
        } else {
            0.0
        }
    };
    let falling = if matches!(weather, Snow | Blizzard) {
        0.25 * strength
    } else {
        0.0
    };
    let snow = (near(WINTER) * 0.75 + falling).min(1.0);
    let wet = if matches!(weather, Rain | Storm) {
        strength
    } else {
        0.0
    };

    // gece: ay ışığı mavi, yeni ayda koyu; akşam ve şafak turuncu
    let moonlight = 0.38 + 0.14 * moon + 0.10 * snow;
    // kar ışığı dağıtır: kış gecesi masmavi değil, gümüş rengidir
    let dark = [
        moonlight * (0.74 + 0.16 * snow),
        moonlight * (0.88 + 0.08 * snow),
        moonlight * (1.32 - 0.24 * snow),
    ];
    let glow = 1.0 - (sun * 2.0 - 1.0).abs();
    let mut tint = mix(dark, [1.0; 3], sun);
    tint = mix(tint, [1.02, 0.70, 0.52], glow * 0.55);
    let dim = strength
        * match weather {
            Cloudy => 0.12,
            Rain => 0.24,
            Storm => 0.27,
            Fog => 0.10,
            Snow => 0.08,
            Blizzard => 0.18,
            Sandstorm => 0.16,
            Clear => 0.0,
        };
    let veil = if weather == Sandstorm {
        [1.0, 0.82, 0.58]
    } else {
        [0.80, 0.88, 1.0]
    };
    tint = std::array::from_fn(|i| {
        (tint[i] * (1.0 - dim) * (1.0 + (veil[i] - 1.0) * dim * 2.0)).min(1.0)
    });
    let light = (sun + (1.0 - sun) * (0.15 + 0.17 * moon)) * (1.0 - dim * 0.6);
    Sky {
        hour,
        light,
        moon,
        season,
        turn,
        weather,
        strength,
        wind,
        snow,
        wet,
        tint,
        sun,
        glow,
    }
}

impl Sky {
    /// Kotlin'e giden sıra (Nature.kt)
    pub fn record(&self) -> [f32; 23] {
        let look = Look::of(self);
        let mut out = [0.0; 23];
        out[..10].copy_from_slice(&[
            self.hour,
            self.light,
            self.moon,
            self.season as f32,
            self.sun,
            self.weather as u8 as f32,
            self.strength,
            self.wind,
            self.glow,
            self.wet,
        ]);
        out[10..13].copy_from_slice(&self.tint);
        out[13..16].copy_from_slice(&look.a);
        out[16..19].copy_from_slice(&look.b);
        out[19..23].copy_from_slice(&[look.leaf, look.snow, self.snow, self.turn]);
        out
    }
}

/// Doğanın mevsim boyası: yeşiller iki rengin arasında bir tona döner, üstüne kar serilir
#[derive(Clone, Copy, Debug, Default, PartialEq)]
pub struct Look {
    pub a: [f32; 3],
    pub b: [f32; 3],
    /// yeşilin ne kadarı boyanır (0-1)
    pub leaf: f32,
    pub snow: f32,
}

const LOOKS: [Look; 4] = [
    Look {
        a: [0.54, 0.88, 0.32],
        b: [0.76, 0.91, 0.40],
        leaf: 0.5,
        snow: 0.0,
    },
    Look {
        a: [0.70, 1.10, 0.40],
        b: [0.80, 1.10, 0.45],
        leaf: 0.0,
        snow: 0.0,
    },
    Look {
        a: [1.02, 0.50, 0.20],
        b: [1.14, 0.82, 0.30],
        leaf: 0.84,
        snow: 0.0,
    },
    Look {
        a: [0.75, 0.72, 0.62],
        b: [0.62, 0.66, 0.62],
        leaf: 0.8,
        snow: 0.85,
    },
];

impl Look {
    /// Geçiş sekiz basamaktır: zemin her basamakta bir kez yeniden boyanır
    pub fn of(sky: &Sky) -> Look {
        let t = (sky.turn * 8.0).round() / 8.0;
        let (p, q) = (LOOKS[sky.season], LOOKS[(sky.season + 1) % 4]);
        let one = |a: f32, b: f32| a + (b - a) * t;
        Look {
            a: mix(p.a, q.a, t),
            b: mix(p.b, q.b, t),
            leaf: one(p.leaf, q.leaf),
            snow: one(p.snow, q.snow),
        }
    }

    pub fn any(&self) -> bool {
        self.leaf > 0.0 || self.snow > 0.0
    }

    /// Zemin pikselini boyar. Aynı hesap ağaçlar için gölgelendiricide yapılır (Render/Renderer.rs, NATURE).
    pub fn paint(&self, c: u32, noise: f32, trodden: f32) -> u32 {
        let p = [(c >> 16) & 255, (c >> 8) & 255, c & 255].map(|v| v as f32 / 255.0);
        let luma = p[0] * 0.299 + p[1] * 0.587 + p[2] * 0.114;
        let leaf = ((p[1] - (p[0] * 0.92).max(p[2])) * 9.0).clamp(0.0, 1.0) * self.leaf;
        let tone = mix(self.a, self.b, noise);
        let snow = self.snow * trodden;
        let cover = ((luma * 1.5 + noise * 0.55 - 0.62 + snow * 0.45) * 4.0).clamp(0.0, 1.0) * snow;
        let glow = (0.62 + 0.55 * luma).min(1.0);
        let white = [
            (0.80 + 0.20 * luma) * glow,
            (0.86 + 0.14 * luma) * glow,
            (0.95 + 0.05 * luma) * glow,
        ];
        let mut out = c & 0xFF00_0000;
        for i in 0..3 {
            let v = p[i] + (tone[i] * luma * 2.1 - p[i]) * leaf;
            let v = v + (white[i] - v) * cover;
            out |= ((v.clamp(0.0, 1.0) * 255.0) as u32) << (16 - 8 * i);
        }
        out
    }
}

#[cfg(test)]
mod tests {
    use super::*;
    use crate::areas::FOREST;

    /// İlk uyanış hangi saate denk gelirse gelsin şafaktır; saat hiç geri gitmez, bir gün sonra herkesinkiyle aynıdır
    #[test]
    fn the_first_morning_is_a_morning() {
        for i in 0..24 {
            let woke = 1.8e9 + i as f64 * 100.0;
            let first = own_sky(woke, FOREST, woke);
            assert!(
                (5.5..6.5).contains(&first.hour) && first.weather == Clear,
                "{i}: {}",
                first.hour
            );
            assert!(
                own_sky(woke + 330.0, FOREST, woke).sun > 0.99,
                "{i}: beş dakika sonra hâlâ karanlık"
            );
            let mut last = first.hour;
            for s in 0..240 {
                let now = own_sky(woke + s as f64 * 10.0, FOREST, woke).hour;
                assert!(
                    (now - last).rem_euclid(24.0) < 1.0,
                    "{i}/{s}: {last} -> {now}"
                );
                last = now;
            }
            let later = woke + DAY + 5.0;
            assert_eq!(own_sky(later, FOREST, woke).hour, sky(later, FOREST).hour);
        }
    }
}
