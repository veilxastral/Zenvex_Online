//! Oyun içi sahneler: zaman çizelgesi Scenes.txt'dedir. Sahne sürerken dünya durur; kamera, kişiler, ışık, ses ve yazı çizelgeden gelir.
//! Her sahne atlanabilir; görülenler kayda yazılır ve albümden yeniden izlenir.

#[allow(unused_imports)]
use crate::Hyp;
use crate::data::ZKind;
use crate::game::*;
use crate::world::{LAKES, TILE, landmark};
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
    /// açılış çizimlerinden bir çekim: kamera derinlikte gezinir
    Take(Take),
    /// şimşek: gücü
    Flash(f32),
    /// yayın paraziti: süresi
    Static(f32),
    /// arka plandaki sürekli ses: ad, güç, geçiş süresi
    Bed(&'static str, f32, f32),
    /// bir kez çalan müzik: ad, güç
    Score(&'static str, f32),
    /// haber bandı: süre, başlık, altındaki satır; sürerken görüntü televizyondan izlenir
    News(f32, &'static str, &'static str),
    Light([f32; 3], f32),
    Fade(f32, f32),
    Sound(&'static str, f32, f32),
    Effect(&'static str, Spot, f32),
    Shake(f32),
    End,
}

/// Bir çekim. İkili değerler başta ve sondadır; ölçüler resmin enine göredir (Render/Film.rs).
#[derive(Clone, Copy, Debug)]
struct Take {
    picture: usize,
    time: f32,
    /// çerçevenin ortası ve eni
    frame: [[f32; 3]; 2],
    /// derinliğe dalma, yana ve yukarı kayma, odağın yakınlığı, camdaki damla
    dive: [f32; 2],
    slide: [[f32; 2]; 2],
    focus: [f32; 2],
    glass: [f32; 2],
    /// kaymanın durduğu yakınlık, bulanıklık, el titremesi, televizyon, yağmur
    hold: f32,
    blur: f32,
    hand: f32,
    tube: f32,
    rain: f32,
    /// kameranın yatması (derece) ve hızının biçimi: 0 düzgün, 1 çarparak durur, 2 hızlanarak dalar
    lean: [f32; 2],
    tempo: f32,
}

/// Çizimlerin sırası Render/Film.txt ile aynıdır
pub const PICTURES: [&str; 11] = [
    "Road", "Studio", "Miracle", "Hospital", "Change", "General", "Silence", "Camp", "Fire",
    "Gate", "Dawn",
];

/// Açılışta seslendirilen satırlar; ses paketlerindeki sıra da budur
pub fn voiced() -> &'static [&'static str] {
    static ALL: OnceLock<Vec<&'static str>> = OnceLock::new();
    ALL.get_or_init(|| include_str!("Voices.txt").lines().collect())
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
            "çekim" => {
                let name = word()?;
                let picture = PICTURES
                    .iter()
                    .position(|p| *p == name)
                    .ok_or_else(|| bad(&format!("bilinmeyen çizim: {name}")))?;
                let mut pull = || num(word()?);
                let mut take = Take {
                    picture,
                    time: pull()?,
                    frame: [[pull()?, pull()?, pull()?], [pull()?, pull()?, pull()?]],
                    dive: [0.0; 2],
                    slide: [[0.0; 2]; 2],
                    focus: [0.5; 2],
                    glass: [0.0; 2],
                    hold: 0.5,
                    blur: 0.0,
                    hand: 1.0,
                    tube: 0.0,
                    rain: 1.0,
                    lean: [0.0; 2],
                    tempo: 0.0,
                };
                // ardından istenen sırada: ad ve sayıları
                let mut rest = line.split_whitespace().skip(10);
                while let Some(key) = rest.next() {
                    let mut next = || rest.next().ok_or_else(|| bad("eksik sayı")).and_then(num);
                    match key {
                        "dal" => take.dive = [next()?, next()?],
                        "kay" => take.slide = [[next()?, next()?], [next()?, next()?]],
                        "odak" => take.focus = [next()?, next()?],
                        "cam" => take.glass = [next()?, next()?],
                        "dur" => take.hold = next()?,
                        "bulanık" => take.blur = next()?,
                        "el" => take.hand = next()?,
                        "tüp" => take.tube = next()?,
                        "yağmur" => take.rain = next()?,
                        "yat" => take.lean = [next()?, next()?],
                        "tempo" => take.tempo = next()?,
                        _ => return Err(bad(&format!("bilinmeyen çekim ayarı: {key}"))),
                    }
                }
                Cue::Take(take)
            }
            "şimşek" => Cue::Flash(num(word()?)?),
            "parazit" => Cue::Static(num(word()?)?),
            "yatak" => Cue::Bed(word()?, num(word()?)?, num(word()?)?),
            "müzik" => Cue::Score(word()?, num(word()?)?),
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
    /// süren çekim ve başladığı an
    take: Option<(Take, f32)>,
    /// şimşeğin gücü ve yaşı, parazitin kalan süresi
    flash: [f32; 2],
    fuzz: f32,
    /// replik uzun gelirse sahne onu bekler: saatin hızı ve bu hızın bittiği an
    rate: f32,
    until: f32,
}

/// Ekrana giden kayıt: sürüyor mu, kamera x, y, görünen yükseklik (m), karartma, ışık r, g, b, süre
/// Ardından çekim: çizimin sırası + 1 (0: çekim yok) ve Film.rs'nin 1-18. sayıları, en sonda kameranın yatması
pub const RECORD: usize = 29;

/// [voice] saniyelik ses [time] saniyelik yerine sığsın diye sahne saatinin hızı
fn pace(time: f32, voice: f32) -> f32 {
    (time / (voice + 0.25)).clamp(0.35, 1.0)
}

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
            take: None,
            flash: [0.0, 9.0],
            fuzz: 0.0,
            rate: 1.0,
            until: 0.0,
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
        // uzun dilde cümle yarıda kesilmez: kamera ve kesmeler konuşanı bekler
        let slow = if s.t < s.until { s.rate } else { 1.0 };
        s.flash[1] += dt;
        s.fuzz = (s.fuzz - dt).max(0.0);
        let dt = if self.scene_hold { 0.0 } else { dt };
        let whole = dt;
        let dt = dt * slow;
        s.t += dt;
        for g in [&mut s.camera.t, &mut s.light.t, &mut s.fade.t] {
            *g += dt;
        }
        for a in s.actors.iter_mut() {
            a.anim_t += whole;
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
                Cue::Say(who, time, text) => {
                    let long = self.voice_time(text);
                    s.rate = pace(*time, long);
                    s.until = at + time;
                    self.events.push(Event::Say {
                        who,
                        text,
                        time: time.max(long + 0.25),
                    });
                }
                Cue::Take(t) => s.take = Some((*t, *at)),
                Cue::Flash(v) => s.flash = [*v, 0.0],
                Cue::Static(v) => s.fuzz = *v,
                Cue::Bed(name, volume, time) => self.events.push(Event::Bed {
                    name,
                    volume: *volume,
                    time: *time,
                }),
                Cue::Score(name, volume) => self.events.push(Event::Score {
                    name,
                    volume: *volume,
                }),
                Cue::Picture(name, time) => self.events.push(Event::Picture {
                    name,
                    time: self.lasting(cues, *at, *time),
                }),
                Cue::News(time, text, low) => self.events.push(Event::News {
                    text,
                    low,
                    time: self.lasting(cues, *at, *time),
                }),
                Cue::Title(time, text) => self.events.push(Event::Title {
                    text,
                    time: self.lasting(cues, *at, *time),
                }),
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
        let mut out = [0.0; RECORD];
        out[..9].copy_from_slice(&[1.0, x, y, w, f, r, g, b, s.t]);
        if let Some((t, from)) = s.take.filter(|(t, from)| s.t < from + t.time) {
            // yumuşak kalkar, hiç durmaz: kesmeye hareketle girilir
            let k = ((s.t - from) / t.time).clamp(0.0, 1.0);
            let k = match t.tempo as u8 {
                1 => 1.0 - (1.0 - k).powi(4) * (1.0 - 0.06 * k),
                2 => k * k * k,
                _ => k * 0.45 + k * k * (3.0 - 2.0 * k) * 0.55,
            };
            let mix = |a: f32, b: f32| a + (b - a) * k;
            let pair = |v: [f32; 2]| mix(v[0], v[1]);
            let age = s.flash[1];
            let strike = (-age * 7.0).exp() * (1.0 - 0.75 * (-(age - 0.10).powi(2) * 900.0).exp());
            out[9] = t.picture as f32 + 1.0;
            for i in 0..3 {
                out[10 + i] = mix(t.frame[0][i], t.frame[1][i]);
            }
            let rest = [
                mix(t.slide[0][0], t.slide[1][0]),
                mix(t.slide[0][1], t.slide[1][1]),
                pair(t.dive),
                t.hold,
                pair(t.focus),
                t.hand,
                t.blur,
                s.flash[0] * strike,
                pair(t.glass),
                t.tube + (s.fuzz * 5.0).min(1.0),
                t.rain,
                0.0,
                0.0,
                0.0,
                f,
                pair(t.lean),
            ];
            out[13..].copy_from_slice(&rest);
        }
        out
    }

    /// Bu satırın seçili dildeki sesinin uzunluğu; ses yoksa 0
    pub(crate) fn voice_time(&self, text: &str) -> f32 {
        voiced()
            .iter()
            .position(|v| *v == text)
            .and_then(|i| self.voices.get(i))
            .map_or(0.0, |v| v.clamp(0.0, 20.0))
    }

    /// Sahnenin [at, at + time] aralığı gerçekte kaç saniye sürer: uzun söz saati yavaşlatır
    fn lasting(&self, cues: &[(f32, Cue)], at: f32, time: f32) -> f32 {
        let wait = |(from, cue): &(f32, Cue)| match cue {
            Cue::Say(_, long, text) => {
                let shared = (at + time).min(from + long) - at.max(*from);
                shared.max(0.0) * (1.0 / pace(*long, self.voice_time(text)) - 1.0)
            }
            _ => 0.0,
        };
        time + cues.iter().map(wait).sum::<f32>()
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
            for _ in 0..60 * 130 {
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
    fn takes_follow_each_other_and_have_their_drawings() {
        let folder =
            std::path::Path::new(env!("CARGO_MANIFEST_DIR")).join("../../Android/Main/Assets/Film");
        let layout = include_str!("../Render/Film.txt");
        let drawn: Vec<&str> = layout
            .lines()
            .filter_map(|l| l.strip_prefix("picture ")?.split(' ').next())
            .collect();
        assert_eq!(drawn, PICTURES);
        for name in PICTURES {
            for part in ["Back", "Cast", "Depth"] {
                assert!(
                    folder.join(format!("{name}_{part}.webp")).exists(),
                    "{name}"
                );
            }
        }
        for s in scripts() {
            let end = s.cues.last().unwrap().0;
            let mut until = 0.0;
            for (at, cue) in &s.cues {
                let (time, name) = match cue {
                    Cue::Take(t) => (t.time, PICTURES[t.picture]),
                    Cue::Picture(name, time) => (*time, *name),
                    _ => continue,
                };
                assert!(
                    *at >= until - 0.01 && at + time <= end + 0.01,
                    "{}: {name} {at}",
                    s.name
                );
                until = at + time;
            }
        }
    }

    /// Çizimdeki hamleler ve olaylar o çizimin göründüğü süreye denk gelir, adları tanınır
    #[test]
    fn staged_moments_are_seen() {
        let acting = include_str!("../Render/Acting.rs");
        let film = include_str!("../Render/Film.rs");
        let mut seen = std::collections::HashMap::<&str, Vec<(f32, f32)>>::new();
        for (at, cue) in scripts().iter().flat_map(|s| &s.cues) {
            if let Cue::Take(t) = cue {
                let spans = seen.entry(PICTURES[t.picture]).or_default();
                spans.push((*at, at + t.time));
            }
        }
        let mut picture = "";
        for line in include_str!("../Render/Film.txt").lines() {
            let w: Vec<&str> = line.split(' ').collect();
            match w[0] {
                "picture" => picture = w[1],
                "hit" => {
                    let at: f32 = w[1].parse().unwrap();
                    assert!(
                        seen[picture].iter().any(|s| at >= s.0 && at <= s.1),
                        "{picture}: {line}"
                    );
                    assert!(film.contains(&format!("\"{}\" =>", w[2])), "{line}");
                }
                "key" => {
                    let list = if w[1] == "@" { film } else { acting };
                    assert!(list.contains(&format!("\"{}\"", w[2])), "{line}");
                    assert!(
                        w[3..]
                            .iter()
                            .all(|m| m.split([':', '<', '>']).all(|n| n.parse::<f32>().is_ok())),
                        "{line}"
                    );
                }
                _ => {}
            }
        }
    }

    /// Açılışın her sözü seslendirilir; uzun gelen ses sahneyi bekletir ama durdurmaz
    #[test]
    fn opening_lines_have_voices() {
        for s in &scripts()[..3] {
            for (_, cue) in &s.cues {
                if let Cue::Say(_, _, text) = cue {
                    assert!(voiced().contains(text), "{text}");
                }
            }
        }
        let run = |long: f32| {
            let mut g = Game::new(7, Progress::default(), 1);
            g.voices = vec![long; voiced().len()];
            assert!(g.play_scene("o_gece", false));
            let mut n = 0;
            while g.scene_on() && n < 60 * 400 {
                g.step(1.0 / 60.0, Input::default());
                n += 1;
            }
            n
        };
        // haber bandı ve harita, altlarındaki sözler uzayınca onlarla birlikte uzar
        let mut g = Game::new(7, Progress::default(), 1);
        let cues = &scripts()[0].cues;
        let (at, time) = cues
            .iter()
            .find_map(|(at, c)| match c {
                Cue::News(time, ..) => Some((*at, *time)),
                _ => None,
            })
            .unwrap();
        assert!((g.lasting(cues, at, time) - time).abs() < 0.01);
        g.voices = vec![8.0; voiced().len()];
        assert!(g.lasting(cues, at, time) > time + 7.0);
        let (short, long) = (run(1.0), run(6.0));
        assert!(long > short + 60 * 20 && long < 60 * 260, "{short} {long}");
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
