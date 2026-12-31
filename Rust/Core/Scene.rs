//! Oyun içi sahneler: zaman çizelgesi Scenes.txt'dedir. Sahne sürerken dünya durur; kamera, kişiler, ışık, ses ve yazı çizelgeden gelir.
//! Her sahne atlanabilir; görülenler kayda yazılır ve albümden yeniden izlenir.

use crate::data::ZKind;
use crate::game::*;
use crate::world::{landmark, LAKES, TILE};
#[allow(unused_imports)]
use crate::Hyp;
use std::sync::OnceLock;

/// Bir yer: dünyadaki nokta ve metre kayması
#[derive(Clone, Copy, Debug)]
struct Spot {
    at: Anchor,
    dx: f32,
    dy: f32,
}

#[derive(Clone, Copy, Debug)]
enum Anchor {
    Camp,
    Fire,
    Lake,
    Player,
    Landmark(&'static str),
    /// açılış gecesi: kapının önü, uyanılan yer
    Door,
    Start,
}

#[derive(Clone, Copy, PartialEq, Debug)]
enum Body {
    Hero,
    Npc(u8),
    Child,
    Zombie(ZKind),
    /// bölge patronu (boss::BOSSES sırası)
    Boss(u8),
}

#[derive(Debug)]
enum Cue {
    Camera(Spot, f32, f32),
    Enter(&'static str, Body, Spot, u8),
    Walk(&'static str, Spot, f32),
    Pose(&'static str, u8),
    Leave(&'static str),
    Say(&'static str, f32, &'static str),
    Title(f32, &'static str),
    Picture(&'static str, f32),
    /// haber bandı: süre, başlık, altındaki satır; sürerken görüntü televizyondan izlenir
    News(f32, &'static str, &'static str),
    Light([f32; 3], f32),
    Fade(f32, f32),
    Sound(&'static str, f32, f32),
    Effect(&'static str, Spot, f32),
    Shake(f32),
    End,
}

struct Script {
    name: &'static str,
    cues: Vec<(f32, Cue)>,
}

fn parse(text: &'static str) -> Result<Vec<Script>, String> {
    let mut all: Vec<Script> = Vec::new();
    for (n, line) in text.lines().enumerate() {
        let line = line.trim();
        if line.is_empty() || line.starts_with('#') {
            continue;
        }
        if let Some(name) = line.strip_prefix("sahne ") {
            all.push(Script {
                name: name.trim(),
                cues: Vec::new(),
            });
            continue;
        }
        let bad = |what: &str| format!("Scenes.txt {}. satır: {what}", n + 1);
        let mut w = line.split_whitespace();
        let mut word = || w.next().ok_or_else(|| bad("eksik sözcük"));
        let num = |s: &str| {
            s.parse::<f32>()
                .map_err(|_| bad(&format!("sayı değil: {s}")))
        };
        let at = num(word()?)?;
        let what = word()?;
        let anchor = |s: &'static str| -> Result<Anchor, String> {
            Ok(match s {
                "kamp" => Anchor::Camp,
                "ateş" => Anchor::Fire,
                "göl" => Anchor::Lake,
                "oyuncu" => Anchor::Player,
                "kapı" => Anchor::Door,
                "gece" => Anchor::Start,
                "ağaç" => Anchor::Landmark("tree"),
                _ if crate::world::LANDMARKS.iter().any(|l| l.id == s) => Anchor::Landmark(s),
                _ => return Err(bad(&format!("bilinmeyen yer: {s}"))),
            })
        };
        let cue = match what {
            "kamera" => Cue::Camera(
                Spot {
                    at: anchor(word()?)?,
                    dx: num(word()?)?,
                    dy: num(word()?)?,
                },
                num(word()?)?,
                num(word()?)?,
            ),
            "kişi" => {
                let name = word()?;
                let body = match word()? {
                    "hero" => Body::Hero,
                    "çocuk" => Body::Child,
                    "titan" => Body::Zombie(ZKind::Titan),
                    "zombi" => Body::Zombie(ZKind::Walker),
                    k if k.starts_with("patron:") => Body::Boss(
                        crate::boss::boss_index(&k[7..])
                            .ok_or_else(|| bad(&format!("bilinmeyen patron: {k}")))?
                            as u8,
                    ),
                    k => Body::Npc(
                        k.strip_prefix("npc")
                            .and_then(|k| k.parse().ok())
                            .ok_or_else(|| bad(&format!("bilinmeyen kişi türü: {k}")))?,
                    ),
                };
                Cue::Enter(
                    name,
                    body,
                    Spot {
                        at: anchor(word()?)?,
                        dx: num(word()?)?,
                        dy: num(word()?)?,
                    },
                    num(word()?)? as u8,
                )
            }
            "yürü" => Cue::Walk(
                word()?,
                Spot {
                    at: anchor(word()?)?,
                    dx: num(word()?)?,
                    dy: num(word()?)?,
                },
                num(word()?)?,
            ),
            "poz" => Cue::Pose(
                word()?,
                match word()? {
                    "yat" => A_DEATH,
                    "kalk" => A_GETUP,
                    "dur" => A_IDLE,
                    p => return Err(bad(&format!("bilinmeyen poz: {p}"))),
                },
            ),
            "git" => Cue::Leave(word()?),
            "başlık" => Cue::Title(
                num(word()?)?,
                line.split_once("başlık ")
                    .and_then(|r| r.1.trim_start().split_once(' '))
                    .map(|r| r.1.trim())
                    .ok_or_else(|| bad("başlık boş"))?,
            ),
            "resim" => Cue::Picture(word()?, num(word()?)?),
            "haber" => {
                let rest = line
                    .split_once("haber ")
                    .and_then(|r| r.1.trim_start().split_once(' '))
                    .map_or("", |r| r.1);
                let (head, low) = rest
                    .split_once('|')
                    .ok_or_else(|| bad("haberin iki satırı olmalı"))?;
                Cue::News(num(word()?)?, head.trim(), low.trim())
            }
            "söz" => {
                // ad birden çok sözcük olabilir: süreye kadar olan her şey addır
                let rest = line
                    .split_once("söz ")
                    .map(|r| r.1.trim_start())
                    .unwrap_or("");
                let (i, len) = rest
                    .split_whitespace()
                    .scan(0usize, |p, w| {
                        let s = rest[*p..].find(w).map(|o| *p + o).unwrap_or(*p);
                        *p = s + w.len();
                        Some((s, w))
                    })
                    .find(|(s, w)| *s > 0 && w.parse::<f32>().is_ok())
                    .map(|(s, w)| (s, w.len()))
                    .ok_or_else(|| bad("sözün süresi yok"))?;
                let who = rest[..i].trim();
                Cue::Say(
                    if who == "-" { "" } else { who },
                    num(&rest[i..i + len])?,
                    rest[i + len..].trim(),
                )
            }
            "ışık" => Cue::Light([num(word()?)?, num(word()?)?, num(word()?)?], num(word()?)?),
            "karart" => Cue::Fade(num(word()?)?, num(word()?)?),
            "ses" => Cue::Sound(word()?, num(word()?)?, num(word()?)?),
            "efekt" => Cue::Effect(
                word()?,
                Spot {
                    at: anchor(word()?)?,
                    dx: num(word()?)?,
                    dy: num(word()?)?,
                },
                num(word()?)?,
            ),
            "sars" => Cue::Shake(num(word()?)?),
            "bitir" => Cue::End,
            _ => return Err(bad(&format!("bilinmeyen komut: {what}"))),
        };
        let s = all.last_mut().ok_or_else(|| bad("sahne adı yok"))?;
        if s.cues.last().is_some_and(|c| c.0 > at) {
            return Err(bad("zaman geri gidiyor"));
        }
        s.cues.push((at, cue));
    }
    Ok(all)
}

fn scripts() -> &'static [Script] {
    static ALL: OnceLock<Vec<Script>> = OnceLock::new();
    ALL.get_or_init(|| parse(include_str!("Scenes.txt")).unwrap_or_default())
}

/// Bir değerden ötekine yumuşak geçiş
#[derive(Clone, Copy)]
struct Glide<const N: usize> {
    from: [f32; N],
    to: [f32; N],
    t: f32,
    time: f32,
}

impl<const N: usize> Glide<N> {
    fn new(v: [f32; N]) -> Self {
        Glide {
            from: v,
            to: v,
            t: 0.0,
            time: 0.0,
        }
    }
    fn now(&self) -> [f32; N] {
        let k = if self.time <= 0.0 {
            1.0
        } else {
            (self.t / self.time).min(1.0)
        };
        let k = k * k * (3.0 - 2.0 * k);
        std::array::from_fn(|i| self.from[i] + (self.to[i] - self.from[i]) * k)
    }
    fn go(&mut self, to: [f32; N], time: f32) {
        *self = Glide {
            from: self.now(),
            to,
            t: 0.0,
            time,
        };
    }
}

struct Actor {
    name: &'static str,
    body: Body,
    at: Glide<2>,
    dir: u8,
    anim: u8,
    anim_t: f32,
}

/// Oynayan sahne
pub struct Playing {
    script: usize,
    t: f32,
    next: usize,
    actors: Vec<Actor>,
    camera: Glide<3>,
    light: Glide<3>,
    fade: Glide<1>,
}

/// Ekrana giden kayıt: sürüyor mu, kamera x, y, görünen yükseklik (m), karartma, ışık r, g, b, süre
pub const RECORD: usize = 9;

impl Game {
    fn spot(&self, s: &Spot) -> (f32, f32) {
        let (x, y) = match s.at {
            Anchor::Camp => crate::world::camp_spawn(),
            Anchor::Fire => crate::world::CAMP,
            Anchor::Lake => (LAKES[0].x * TILE, LAKES[0].y * TILE),
            Anchor::Player => (self.player.x, self.player.y),
            Anchor::Landmark(id) => landmark(id).pos(),
            Anchor::Door => crate::opening::door(),
            Anchor::Start => crate::opening::start(),
        };
        (x + m(s.dx), y + m(s.dy))
    }

    pub fn scene_on(&self) -> bool {
        self.scene.is_some()
    }

    /// Sahneyi başlatır; [again] değilse daha önce görülen sahne yeniden oynamaz
    pub fn play_scene(&mut self, name: &str, again: bool) -> bool {
        let Some(i) = scripts().iter().position(|s| s.name == name) else {
            return false;
        };
        if self.net != 0
            || self.scene.is_some()
            || !again && self.progress.scenes.iter().any(|s| s == name)
        {
            return false;
        }
        if !self.progress.scenes.iter().any(|s| s == name) {
            self.progress.scenes.push(name.into());
        }
        let (x, y) = (self.player.x, self.player.y);
        self.scene = Some(Playing {
            script: i,
            t: 0.0,
            next: 0,
            actors: Vec::new(),
            camera: Glide::new([x, y, 13.0]),
            light: Glide::new([1.0; 3]),
            fade: Glide::new([0.0]),
        });
        self.update_scene(0.0);
        true
    }

    /// Sahneyi sıraya koyar: kısa bir soluktan sonra ve hiçbir pencere açık değilken başlar
    pub(crate) fn queue_scene(&mut self, name: &str) {
        if self.net == 0
            && scripts().iter().any(|s| s.name == name)
            && !self.progress.scenes.iter().any(|s| s == name)
        {
            self.pending_scene = Some((name.into(), 0.7));
        }
    }

    pub fn skip_scene(&mut self) {
        if self.scene.take().is_some() {
            self.events.push(Event::SceneEnd);
        }
    }

    /// Sahneyi ilerletir; sahne varsa dünya bu karede durur
    pub(crate) fn update_scene(&mut self, dt: f32) -> bool {
        let Some(mut s) = self.scene.take() else {
            if !self.busy {
                if let Some((name, left)) = self.pending_scene.take() {
                    if left <= 0.0 {
                        return self.play_scene(&name, false);
                    }
                    self.pending_scene = Some((name, left - dt));
                }
            }
            return false;
        };
        s.t += dt;
        for g in [&mut s.camera.t, &mut s.light.t, &mut s.fade.t] {
            *g += dt;
        }
        for a in s.actors.iter_mut() {
            a.anim_t += dt;
            a.at.t += dt;
            if a.anim == A_WALK && a.at.t >= a.at.time {
                a.anim = A_IDLE;
                a.anim_t = 0.0;
            }
        }
        let cues = &scripts()[s.script].cues;
        while let Some((at, cue)) = cues.get(s.next) {
            if *at > s.t {
                break;
            }
            s.next += 1;
            match cue {
                Cue::Camera(p, width, time) => {
                    let (x, y) = self.spot(p);
                    s.camera.go([x, y, *width], *time);
                }
                Cue::Enter(name, body, p, dir) => {
                    let (x, y) = self.spot(p);
                    s.actors.push(Actor {
                        name,
                        body: *body,
                        at: Glide::new([x, y]),
                        dir: *dir,
                        anim: A_IDLE,
                        anim_t: 0.0,
                    });
                }
                Cue::Walk(name, p, time) => {
                    let to = self.spot(p);
                    if let Some(a) = s.actors.iter_mut().find(|a| a.name == *name) {
                        let from = a.at.now();
                        a.dir = dir_from_vec(to.0 - from[0], to.1 - from[1]);
                        a.at.go([to.0, to.1], *time);
                        a.anim = A_WALK;
                        a.anim_t = 0.0;
                    }
                }
                Cue::Pose(name, anim) => {
                    if let Some(a) = s.actors.iter_mut().find(|a| a.name == *name) {
                        a.anim = *anim;
                        // yatış pozu ölüm hareketinin son karesidir
                        a.anim_t = if *anim == A_DEATH { 30.0 } else { 0.0 };
                    }
                }
                Cue::Leave(name) => s.actors.retain(|a| a.name != *name),
                Cue::Say(who, time, text) => self.events.push(Event::Say {
                    who,
                    text,
                    time: *time,
                }),
                Cue::Picture(name, time) => self.events.push(Event::Picture { name, time: *time }),
                Cue::News(time, text, low) => self.events.push(Event::News {
                    text,
                    low,
                    time: *time,
                }),
                Cue::Title(time, text) => self.events.push(Event::Title { text, time: *time }),
                Cue::Light(c, time) => s.light.go(*c, *time),
                Cue::Fade(v, time) => s.fade.go([*v], *time),
                Cue::Sound(name, volume, pitch) => self.events.push(Event::Sound {
                    name,
                    volume: *volume,
                    pitch: *pitch,
                }),
                Cue::Effect(name, p, size) => {
                    let (x, y) = self.spot(p);
                    self.events.push(Event::Effect {
                        name,
                        x,
                        y,
                        size: *size,
                    });
                }
                Cue::Shake(v) => self.events.push(Event::Quake { v: *v }),
                Cue::End => {
                    self.events.push(Event::SceneEnd);
                    return true;
                }
            }
        }
        self.scene = Some(s);
        true
    }

    pub fn scene_record(&self) -> [f32; RECORD] {
        let Some(s) = &self.scene else {
            return [0.0; RECORD];
        };
        let ([x, y, w], [r, g, b], [f]) = (s.camera.now(), s.light.now(), s.fade.now());
        [1.0, x, y, w, f, r, g, b, s.t]
    }

    /// Sahnedeki kişilerin çizim kayıtları
    pub(crate) fn scene_actors(&self) -> Vec<(f32, [f32; STRIDE])> {
        let Some(s) = &self.scene else {
            return Vec::new();
        };
        s.actors
            .iter()
            .map(|a| {
                let [x, y] = a.at.now();
                let rec = match a.body {
                    Body::Hero => [
                        D_HUMAN,
                        self.progress.character as f32,
                        x,
                        y,
                        a.dir as f32,
                        a.anim as f32,
                        a.anim_t,
                        0.0,
                        -1.0,
                        0.0,
                        0.0,
                        -1.0,
                    ],
                    Body::Child => {
                        crate::opening::child_record(x, y, a.dir, a.anim == A_WALK, a.anim_t)
                    }
                    Body::Npc(k) => [
                        D_HUMAN,
                        4.0 + k as f32,
                        x,
                        y,
                        a.dir as f32,
                        a.anim as f32,
                        a.anim_t,
                        0.0,
                        -1.0,
                        0.0,
                        0.0,
                        -2.0,
                    ],
                    Body::Boss(i) => {
                        let body = crate::boss::BOSSES[i as usize].body;
                        let species = crate::data::SPECIES
                            .iter()
                            .position(|s| s.id == body)
                            .map_or(0, |s| s + 1);
                        let anim = if a.anim == A_WALK { Z_WALK } else { Z_IDLE };
                        [
                            D_ZOMBIE,
                            (ZKind::Tank as usize + species * 8) as f32,
                            x,
                            y,
                            a.dir as f32,
                            anim as f32,
                            a.anim_t,
                            0.0,
                            -1.0,
                            1.0,
                            1.0 + 2.0 * (i as f32 + 1.0),
                            0.0,
                        ]
                    }
                    Body::Zombie(k) => {
                        let anim = if a.anim == A_WALK { Z_WALK } else { Z_IDLE };
                        [
                            D_ZOMBIE,
                            k as u8 as f32,
                            x,
                            y,
                            a.dir as f32,
                            anim as f32,
                            a.anim_t,
                            0.0,
                            -1.0,
                            1.0,
                            1.0,
                            0.0,
                        ]
                    }
                };
                (y, rec)
            })
            .collect()
    }

    /// Bu kişi sahnede oynuyor mu (dünyadaki aynısı çizilmez)
    pub(crate) fn scene_has_npc(&self, kind: u8) -> bool {
        self.scene
            .as_ref()
            .is_some_and(|s| s.actors.iter().any(|a| a.body == Body::Npc(kind)))
    }
}

/// Albümdeki sahneler (ad, başlık)
pub const ALBUM: &[(&str, &str)] = &[
    ("o_gece", "O Gece"),
    ("kapı", "Kapı"),
    ("uyanış", "Uyanış"),
    ("fısıltı", "Ağacın Sesi"),
    ("titan", "İlk Titan"),
    ("whisperer_giriş", "Fısıldayan"),
    ("whisperer_bitiş", "Paslı Künye"),
    ("bomba", "Sahipsiz Üs"),
    ("arşiv", "Yanmış Raflar"),
    ("siren_giriş", "Sirenci"),
    ("siren_bitiş", "Son Anons"),
    ("ember_giriş", "Kor Ana"),
    ("ember_bitiş", "Kapı Açık"),
    ("arınma", "Arınma"),
    ("veda", "Elena Gidiyor"),
    ("ihanet", "Hesap Basit"),
    ("scorpion_giriş", "Kum Akrebi"),
    ("scorpion_bitiş", "Baba, Gelme"),
    ("itiraf", "Büyü Yok"),
    ("giant_giriş", "Bataklık Devi"),
    ("giant_bitiş", "Tomas"),
    ("serum", "Altmış Saniye"),
    ("marco_affı", "Bir Şans"),
    ("marco_sonu", "Bedel"),
    ("iron_giriş", "Demir Titan"),
    ("iron_bitiş", "Eksik Cıvata"),
    ("gemi", "Zenvex Bir"),
    ("varga_giriş", "General Varga"),
    ("varga_bitiş", "Sessizlik"),
    ("iyileştir", "İlk Sonbahar"),
    ("sustur", "Uzun Gece"),
];

#[cfg(test)]
mod tests {
    use super::*;

    /// Her patronun girişi ve bitişi, her görev sahnesi ve albümdeki her satır gerçekten yazılmış olmalı
    #[test]
    fn every_named_scene_exists() {
        let has = |n: &str| scripts().iter().any(|s| s.name == n);
        for b in &crate::boss::BOSSES[..crate::boss::LORDS] {
            assert!(
                has(&format!("{}_giriş", b.id)) && has(&format!("{}_bitiş", b.id)),
                "{}",
                b.id
            );
        }
        for (name, _) in ALBUM {
            assert!(has(name), "{name}");
        }
        for (i, c) in crate::data::CHARACTERS.iter().enumerate() {
            for k in 1..=crate::hero::TALES[i].len() {
                assert!(has(&format!("{}_{k}", c.id)), "{} {k}", c.id);
            }
        }
        // kahraman bölümleri kahraman ekranından izlenir
        assert_eq!(ALBUM.len() + 20, scripts().len());
    }
    use crate::Progress;

    #[test]
    fn every_scene_reads_and_ends() {
        let all = parse(include_str!("Scenes.txt")).unwrap();
        for s in &all {
            assert!(matches!(s.cues.last(), Some((_, Cue::End))));
            let mut g = Game::new(7, Progress::default(), 1);
            assert!(g.play_scene(s.name, false));
            let mut ended = false;
            for _ in 0..60 * 90 {
                g.step(1.0 / 60.0, Input::default());
                if !g.scene_on() {
                    ended = true;
                    break;
                }
            }
            assert!(ended, "{}", s.name);
            // ikinci kez kendiliğinden oynamaz, albümden oynar
            assert!(!g.play_scene(s.name, false));
            assert!(g.play_scene(s.name, true));
        }
    }

    #[test]
    fn pictures_have_their_layers_and_do_not_overlap() {
        let folder = std::path::Path::new(env!("CARGO_MANIFEST_DIR"))
            .join("../../Android/Main/Assets/Opening");
        for s in scripts() {
            let end = s.cues.last().unwrap().0;
            let mut until = 0.0;
            for (at, cue) in &s.cues {
                if let Cue::Picture(name, time) = cue {
                    // yayılma haritası ile mikroskop görüntüsü ekran kartında çizilir, dosyası yoktur
                    assert!(
                        matches!(*name, "Map" | "Cells")
                            || folder.join(format!("{name}_Sky.webp")).exists(),
                        "{name}"
                    );
                    assert!(
                        *at >= until - 0.31 && at + time <= end + 0.01,
                        "{}: {name}",
                        s.name
                    );
                    until = at + time;
                }
            }
        }
    }
    #[test]
    fn lines_are_short_and_do_not_overlap() {
        for s in scripts() {
            let mut until = 0.0;
            for (at, cue) in &s.cues {
                if let Cue::Say(_, time, text) = cue {
                    assert!(*at >= until - 0.01, "{}: {text}", s.name);
                    assert!(text.chars().count() <= 90, "{text}");
                    until = at + time;
                }
            }
        }
    }
}
