//! Oyuncu gibi oynayan deneme: hile yok, yalnız joystick girdisi ve ekrandaki düğmelerin gönderdiği komutlar.
//! Rehber zincirini, Silas'ın görevlerini ve seviye ilerlemesini sırayla oynar; takılınca, sınır aşılınca ya da
//! kayıt bozulunca hata verir.
//!
//! İki yerde çalışır: Play_Test.rs (ekransız, hızlı) ve hata ayıklama APK'sı (Test_Player.kt: gerçek uygulamada, gerçek
//! çizimle). Yalnız `oyuncu` özelliğiyle derlenir; yayın sürümüne girmez.
use serde_json::{json, Value};
use std::collections::{BTreeMap, BinaryHeap, HashMap};
use std::ops::{Deref, DerefMut};
use std::sync::{Arc, Condvar, Mutex};
use crate::areas::{self, AREAS};
use crate::bases::{base_defs, TRAIN_BASE};
use crate::data::{self, ItemKind, WeaponClass, ZKind, ITEMS, RECIPES, WEAPONS};
use crate::game::{Game, Input, ZState};
use crate::story::{Goal, Quest, GUIDE, MAIN, N_COMMANDER, N_GUIDE, N_MECHANIC, N_MERCHANT, N_WIZARD};
use crate::world::{self, Kind, Zone, TILE};
use crate::{progress_from_json, progress_to_json, Progress};

const DT: f32 = 1.0 / 30.0;
const M: f32 = data::PX_PER_M;
const SEED: u64 = 20261017;

fn hyp(a: f32, b: f32) -> f32 {
    (a * a + b * b).sqrt()
}
fn tile(v: f32) -> i32 {
    (v / TILE) as i32
}
fn mid(t: i32) -> f32 {
    (t as f32 + 0.5) * TILE
}

struct Rng(u64);
impl Rng {
    fn f(&mut self) -> f32 {
        self.0 ^= self.0 << 13;
        self.0 ^= self.0 >> 7;
        self.0 ^= self.0 << 17;
        (self.0 >> 40) as f32 / (1u64 << 24) as f32
    }
}

/// Botun oynadığı oyun: kendi oyunu (test) ya da uygulamanın oyunu (kare kare ödünç alınır).
pub enum Oyun {
    Kendi(Box<Game>),
    Uygulama(Arc<Kopru>, *mut Game),
}
// SAFETY: uygulamanın oyunu yalnız kare köprüsü botun sırasındayken kullanılır; o sırada uygulama iş parçacığı (kilidi tutarak) bekler.
unsafe impl Send for Oyun {}
impl Deref for Oyun {
    type Target = Game;
    fn deref(&self) -> &Game {
        match self {
            Oyun::Kendi(g) => g,
            // SAFETY: yukarıdaki sıra kuralı
            Oyun::Uygulama(_, p) => unsafe { &**p },
        }
    }
}
impl DerefMut for Oyun {
    fn deref_mut(&mut self) -> &mut Game {
        match self {
            Oyun::Kendi(g) => g,
            // SAFETY: yukarıdaki sıra kuralı
            Oyun::Uygulama(_, p) => unsafe { &mut **p },
        }
    }
}

/// Uygulama ile bot arasında sıra: uygulama her karede oyunu verir, bot bir sonraki `step`e dek çalışıp girdiyi bırakır.
pub struct Kopru {
    m: Mutex<Sira>,
    c: Condvar,
}
struct Sira {
    oyun: usize,
    dt: f32,
    botta: bool,
    girdi: Input,
    ozet: String,
}
impl Kopru {
    /// Uygulama karesi: botun bu kare için girdisi
    pub fn kare(&self, g: &mut Game, dt: f32) -> Input {
        let mut s = self.m.lock().unwrap();
        s.oyun = g as *mut Game as usize;
        s.dt = dt;
        s.botta = true;
        self.c.notify_all();
        while s.botta {
            s = self.c.wait(s).unwrap();
        }
        std::mem::take(&mut s.girdi)
    }
    pub fn ozet(&self) -> String {
        self.m.lock().unwrap().ozet.clone()
    }
    fn birak(&self, girdi: Input) -> (usize, f32) {
        let mut s = self.m.lock().unwrap();
        s.girdi = girdi;
        s.botta = false;
        self.c.notify_all();
        while !s.botta {
            s = self.c.wait(s).unwrap();
        }
        (s.oyun, s.dt)
    }
}

/// Uygulamada botu başlatır; dönen köprü her karede çağrılır.
pub fn uygulamada(tohum: u64, avci: bool) -> Arc<Kopru> {
    let k = Arc::new(Kopru { m: Mutex::new(Sira { oyun: 0, dt: DT, botta: false, girdi: Input::default(), ozet: String::new() }), c: Condvar::new() });
    let k2 = k.clone();
    std::thread::Builder::new().name("zx-oyuncu".into()).stack_size(4 << 20).spawn(move || {
        let ilk = {
            let mut s = k2.m.lock().unwrap();
            while !s.botta {
                s = k2.c.wait(s).unwrap();
            }
            s.oyun
        };
        let mut b = Bot::kur(Oyun::Uygulama(k2.clone(), ilk as *mut Game), 0, tohum);
        loop {
            if avci {
                b.hunt(None, None, 5.0);
            } else {
                b.housekeeping();
                b.story();
            }
            k2.m.lock().unwrap().ozet = b.ozet();
        }
    }).expect("oyuncu iş parçacığı");
    k
}

pub struct Bot {
    pub g: Oyun,
    rng: Rng,
    pub t: f64,
    day: u32,
    walk: HashMap<(i32, i32), bool>,
    path: Vec<(f32, f32)>,
    goal: Option<(f32, f32)>,
    last_xy: (f32, f32),
    still: f32,
    stuck_n: u32,
    unreachable: BTreeMap<String, u32>,
    msgs: BTreeMap<String, u32>,
    errs: BTreeMap<String, u32>,
    /// Altın defteri: hangi iş kaç kez, toplam kaç altın kazandırdı ya da götürdü
    kasa: BTreeMap<String, (u32, i64)>,
    ev: BTreeMap<String, u32>,
    frames: u64,
    worst_us: u128,
    total_us: u128,
    maxes: BTreeMap<&'static str, usize>,
    log: Vec<String>,
    deaths_here: Vec<f64>,
    killers: BTreeMap<String, u32>,
    roam: Option<(f32, f32)>,
    lvl_t: f64,
    lvl_kills: u32,
    lvl_deaths: u32,
    tick: u32,
    no_craft_until: f64,
    sell_until: f64,
    pub ease: u32,
    save_max: usize,
    /// alınamayan yerdeki eşyalar (bir daha gidilmez)
    bad_drop: Vec<(f32, f32, f64)>,
    bad_static: Vec<usize>,
    saat: std::time::Instant,
    is: String,
    son_sorun: String,
    /// vurulamayan zombiler: (kimlik, ne zamana dek)
    bad_z: Vec<(u32, f64)>,
    hedef: (u32, i32, f64),
    alis_t: f64,
    /// parasız kaldı: ne varsa sat
    sat: bool,
    /// son işler (takılınca rapora yazılır)
    iz: std::collections::VecDeque<String>,
}

/// İki nokta arasında duvar, kaya ya da ağaç var mı (mermi geçer mi)
fn gorur(g: &Game, a: (f32, f32), b: (f32, f32)) -> bool {
    let n = (hyp(b.0 - a.0, b.1 - a.1) / 24.0) as i32;
    let mut s = Vec::new();
    (1..n).all(|i| {
        let k = i as f32 / n as f32;
        g.world.solid_at(a.0 + (b.0 - a.0) * k, a.1 + (b.1 - a.1) * k, &mut s).is_none()
    })
}

/// Ondalıkların son basamağı dışında aynı mı?
fn yaklasik(a: &Value, b: &Value) -> bool {
    match (a, b) {
        (Value::Number(x), Value::Number(y)) => {
            let (x, y) = (x.as_f64().unwrap_or(0.0), y.as_f64().unwrap_or(0.0));
            (x - y).abs() <= 1e-9 * x.abs().max(1.0)
        }
        (Value::Array(x), Value::Array(y)) => x.len() == y.len() && x.iter().zip(y).all(|(a, b)| yaklasik(a, b)),
        (Value::Object(x), Value::Object(y)) => x.len() == y.len() && x.iter().all(|(k, v)| y.get(k).is_some_and(|w| yaklasik(v, w))),
        _ => a == b,
    }
}

impl Bot {
    pub fn new(p: Progress, day: u32, seed: u64) -> Bot {
        let mut g = Game::new(SEED, p, day);
        assert!(!g.cheats_ok, "hile kapalı olmalı");
        g.command(&json!({"cmd":"set_name","name":"Deneme"}).to_string());
        Bot::kur(Oyun::Kendi(Box::new(g)), day, seed)
    }

    /// Üst seviyeleri denemek için hazır oyuncu: rehber bitmiş, hikâye o seviyeye gelmiş, o seviyede bulunan silah ve zırhla
    pub fn seviyeden(level: u32, day: u32, seed: u64) -> Bot {
        let mut p = Progress { level, gold: 300 * level, gems: 80 * level, city_entered: level >= 10, ..Default::default() };
        p.story.migrate();
        p.story.guide = GUIDE.len();
        p.story.main = MAIN.iter().position(|q| q.min_level > level.saturating_sub(5)).unwrap_or(0);
        let (w, t) = match level {
            0..=14 => ("w_knife", "basic"),
            15..=29 => ("w_uzi", "police"),
            _ => ("w_ak47", "military"),
        };
        p.eq.weapon = w.into();
        for k in ["helm", "jacket", "pants", "boots", "bag"] {
            if let Some(s) = p.eq.get_mut(if k == "helm" { "helmet" } else { k }) {
                *s = format!("{k}_{t}");
            }
        }
        for (id, n) in [("medkit", 6), ("potion_heal", 6), ("bandage", 10), ("antidote", 4)] {
            p.inv.add(data::item_index(id).unwrap(), n);
        }
        Bot::new(p, day, seed)
    }

    fn kur(g: Oyun, day: u32, seed: u64) -> Bot {
        Bot {
            last_xy: (g.player.x, g.player.y),
            g,
            rng: Rng(seed | 1),
            t: 0.0,
            day,
            walk: HashMap::new(),
            path: vec![],
            goal: None,
            still: 0.0,
            stuck_n: 0,
            unreachable: BTreeMap::new(),
            msgs: BTreeMap::new(),
            errs: BTreeMap::new(),
            kasa: BTreeMap::new(),
            ev: BTreeMap::new(),
            frames: 0,
            worst_us: 0,
            total_us: 0,
            maxes: BTreeMap::new(),
            log: vec![],
            deaths_here: vec![],
            killers: BTreeMap::new(),
            roam: None,
            lvl_t: 0.0,
            lvl_kills: 0,
            lvl_deaths: 0,
            tick: 0,
            no_craft_until: 0.0,
            sell_until: 0.0,
            ease: 0,
            save_max: 0,
            bad_drop: vec![],
            bad_static: vec![],
            saat: std::time::Instant::now(),
            is: String::new(),
            son_sorun: String::new(),
            bad_z: vec![],
            hedef: (0, 0, 0.0),
            alis_t: 0.0,
            sat: false,
            iz: Default::default(),
        }
    }

    fn not(&mut self, s: String) {
        if self.iz.len() >= 14 {
            self.iz.pop_front();
        }
        let p = &self.g.player;
        self.iz.push_back(format!("{:.3} sa {:.0},{:.0} can {:.0} · {s}", self.t / 3600.0, p.x / TILE, p.y / TILE, p.hp));
    }

    fn say(&mut self, s: impl Into<String>) {
        let s = format!("[{:6.2} sa · Sv {:2}] {}", self.t / 3600.0, self.g.progress.level, s.into());
        println!("{s}");
        self.log.push(s);
    }

    /// 20 sn'dir (gerçek zaman) satır yazılmadıysa ne yaptığını yazar: takılma nerede görünsün
    fn nabiz(&mut self, ne: &str) {
        if self.saat.elapsed().as_secs() >= 20 {
            self.saat = std::time::Instant::now();
            let s = format!("… {} · {ne} · yer {:.0},{:.0} · çanta boş {} · yerde {}", self.is, self.g.player.x / TILE, self.g.player.y / TILE,
                self.g.progress.inv.free_slots(), self.g.drops.len());
            self.say(s);
        }
    }

    fn cmd(&mut self, v: Value) -> Result<String, String> {
        self.nabiz("komut");
        let name = v["cmd"].as_str().unwrap_or("").to_string();
        let g0 = self.g.progress.gold as i64;
        let r: Value = serde_json::from_str(&self.g.command(&v.to_string())).expect("komut yanıtı JSON olmalı");
        let m = r["msg"].as_str().unwrap_or("").to_string();
        let ne = if name == "buy" { format!("buy {}", m.split(" (").next().unwrap_or("")) } else { name.clone() };
        self.defter(ne, g0);
        if r["ok"] == true {
            Ok(m)
        } else {
            *self.errs.entry(format!("{name}: {}", m.chars().map(|c| if c.is_ascii_digit() { '#' } else { c }).collect::<String>())).or_default() += 1;
            Err(m)
        }
    }

    /// Altın değiştiyse deftere yazar
    fn defter(&mut self, ne: String, g0: i64) {
        let d = self.g.progress.gold as i64 - g0;
        if d != 0 {
            let e = self.kasa.entry(ne).or_default();
            e.0 += 1;
            e.1 += d;
        }
    }

    // ---------------------------------------------------------------- bir kare
    fn step(&mut self, inp: Input) {
        let (hp0, lvl0) = (self.g.player.hp, self.g.progress.level);
        let g0 = self.g.progress.gold as i64;
        let ekli = matches!(self.g, Oyun::Uygulama(..));
        let mut dt = DT;
        if let Oyun::Uygulama(k, p) = &mut self.g {
            // uygulama bu girdiyle kendi karesini ilerletir; dönüşte bir sonraki karenin başındayız
            let (oyun, d) = k.birak(inp);
            *p = oyun as *mut Game;
            dt = d;
        } else {
            let t0 = std::time::Instant::now();
            self.g.step(DT, inp);
            let us = t0.elapsed().as_micros();
            self.total_us += us;
            self.worst_us = self.worst_us.max(us);
        }
        self.defter("oynarken (ganimet, görev, ölüm)".into(), g0);
        self.frames += 1;
        self.t += dt as f64;
        if self.frames.is_multiple_of(64) {
            self.nabiz("adım");
        }
        // sınırlar
        let p = &self.g.player;
        assert!(p.x.is_finite() && p.y.is_finite() && p.hp.is_finite() && p.stamina.is_finite(), "sayı bozuldu: {p:?}");
        assert!(p.hp <= self.g.progress.max_hp() + 0.5, "can sınırı aştı {} > {}", p.hp, self.g.progress.max_hp());
        assert!(areas::area_exact(p.x, p.y).is_some(), "oyuncu boşlukta: {} {}", p.x / TILE, p.y / TILE);
        assert!(self.g.progress.gold < 50_000_000, "altın taştı: {}", self.g.progress.gold);
        for (k, n) in [("zombi", self.g.zombies.len()), ("yerdeki eşya", self.g.drops.len()), ("mermi", self.g.projectiles.len()),
                       ("alan", self.g.areas.len()), ("asker", self.g.soldiers.len()), ("tezgâh", self.g.temp_benches.len())] {
            let m = self.maxes.entry(k).or_default();
            *m = (*m).max(n);
        }
        if !ekli && (self.frames.is_multiple_of(6) || self.g.player.dead) {
            let ev: Value = serde_json::from_str(&self.g.take_events_json()).expect("olaylar JSON olmalı");
            for e in ev.as_array().cloned().unwrap_or_default() {
                let k = e["t"].as_str().unwrap_or("?").to_string();
                if k == "msg" {
                    let m: String = e["text"].as_str().unwrap_or("").chars().map(|c| if c.is_ascii_digit() { '#' } else { c }).collect();
                    *self.msgs.entry(m).or_default() += 1;
                }
                *self.ev.entry(k).or_default() += 1;
            }
        }
        if self.g.player.dead && hp0 > 0.0 {
            let (x, y) = (self.g.player.x, self.g.player.y);
            let near = self.g.zombies.iter().filter(|z| z.state != ZState::Dead && hyp(z.x - x, z.y - y) < 420.0).count();
            let k = self.g.zombies.iter().filter(|z| z.state != ZState::Dead).min_by(|a, b| hyp(a.x - x, a.y - y).total_cmp(&hyp(b.x - x, b.y - y)))
                .map(|z| format!("{:?} Sv{} (çevrede {near})", z.kind, z.level / 5 * 5)).unwrap_or_else(|| "?".into());
            let zone = self.g.world.zone(x, y);
            *self.killers.entry(format!("{zone:?}: {k}")).or_default() += 1;
            self.deaths_here.push(self.t);
        }
        if self.g.progress.level != lvl0 {
            let (k, d) = (self.g.progress.kills, self.g.progress.deaths);
            let s = format!("SEVİYE {} · bu seviye {:.1} dk, {} öldürme, {} ölüm · altın {} · elmas {} · silah {:?} · can {:.0} zırh {:.0}",
                self.g.progress.level, (self.t - self.lvl_t) / 60.0, k - self.lvl_kills, d - self.lvl_deaths, self.g.progress.gold, self.g.progress.gems,
                self.g.progress.eq.weapon, self.g.progress.max_hp(), self.g.progress.armor());
            self.say(s);
            if !ekli {
                // seviye elması sunucudan gelir (zx_level_gems); ekransız denemede aynı tablo burada verilir
                let g: u32 = (lvl0 + 1..=self.g.progress.level).map(|l| match l { 0..=10 => 25, 11..=20 => 50, 21..=30 => 100, 31..=40 => 150, _ => 250 }).sum();
                let _ = self.cmd(json!({"cmd":"crate_apply","cost":0,"rewards":[format!("gem:{g}")]}));
            }
            self.lvl_t = self.t;
            self.lvl_kills = k;
            self.lvl_deaths = d;
        }
        if self.g.player.dead {
            if ekli {
                // uygulamada "Yeniden Doğ" düğmesine Test_Player.kt dokunur; o âna dek beklenir
                while self.g.player.dead {
                    self.bos_kare();
                }
            } else {
                for _ in 0..60 {
                    self.g.step(DT, Input::default());
                    self.t += DT as f64;
                }
                self.cmd(json!({"cmd":"respawn"})).unwrap();
            }
            self.path.clear();
            self.goal = None;
            self.roam = None;
            assert!(self.g.world.zone(self.g.player.x, self.g.player.y).safe(), "güvensiz yerde doğdu");
            // on dakikada üçten çok ölüm: daha kolay yere çekil
            let t = self.t;
            self.deaths_here.retain(|d| t - d < 600.0);
            if self.deaths_here.len() >= 3 {
                self.ease = (self.ease + 1).min(3);
                self.deaths_here.clear();
            }
        }
    }

    /// Uygulamada bir kareyi girdi vermeden geçirir (ölüm ekranı)
    fn bos_kare(&mut self) {
        if let Oyun::Uygulama(k, p) = &mut self.g {
            let (oyun, d) = k.birak(Input::default());
            *p = oyun as *mut Game;
            self.t += d as f64;
        }
    }

    fn wait(&mut self, secs: f32) {
        let son = self.t + secs as f64;
        while self.t < son {
            self.step(Input::default());
        }
    }

    // ---------------------------------------------------------------- yol bulma (karo ızgarası)
    fn free(&mut self, tx: i32, ty: i32) -> bool {
        if tx < 1 || ty < 1 || tx >= world::MAP_TILES as i32 - 1 || ty >= world::MAP_TILES as i32 - 1 {
            return false;
        }
        if let Some(b) = self.walk.get(&(tx, ty)) {
            return *b;
        }
        let mut s = Vec::new();
        let b = areas::area_exact(mid(tx), mid(ty)).is_some() && !self.g.world.blocked(mid(tx), mid(ty), 15.0, &mut s);
        self.walk.insert((tx, ty), b);
        b
    }

    /// Hedefin `tol` pikseline kadar yol; yoksa None
    fn find_path(&mut self, gx: f32, gy: f32, tol: f32) -> Option<Vec<(f32, f32)>> {
        self.nabiz("yol arama");
        let (px, py) = (self.g.player.x, self.g.player.y);
        let start = (tile(px), tile(py));
        let mut open = BinaryHeap::new();
        let mut best: HashMap<(i32, i32), (i32, (i32, i32))> = HashMap::new();
        let h = |x: i32, y: i32| ((mid(x) - gx).abs().max((mid(y) - gy).abs()) / TILE * 10.0) as i32;
        best.insert(start, (0, start));
        open.push((-h(start.0, start.1), 0i32, start));
        let mut n = 0;
        while let Some((_, c, cur)) = open.pop() {
            n += 1;
            if n > 90_000 {
                return None;
            }
            let c = -c;
            if best[&cur].0 < c {
                continue;
            }
            if hyp(mid(cur.0) - gx, mid(cur.1) - gy) <= tol.max(TILE * 0.8) {
                let mut out = vec![];
                let mut k = cur;
                while k != start {
                    out.push((mid(k.0), mid(k.1)));
                    k = best[&k].1;
                }
                out.reverse();
                return Some(out);
            }
            for (dx, dy) in [(1, 0), (-1, 0), (0, 1), (0, -1), (1, 1), (1, -1), (-1, 1), (-1, -1)] {
                let nx = (cur.0 + dx, cur.1 + dy);
                if !self.free(nx.0, nx.1) || (dx != 0 && dy != 0 && (!self.free(cur.0 + dx, cur.1) || !self.free(cur.0, cur.1 + dy))) {
                    continue;
                }
                let nc = c + if dx != 0 && dy != 0 { 14 } else { 10 };
                if best.get(&nx).is_none_or(|b| nc < b.0) {
                    best.insert(nx, (nc, cur));
                    open.push((-(nc + h(nx.0, nx.1)), -nc, nx));
                }
            }
        }
        None
    }

    fn dist(&self, x: f32, y: f32) -> f32 {
        hyp(self.g.player.x - x, self.g.player.y - y)
    }

    /// Hedefe yürür; yolda saldıran olursa döğüşür. Vardıysa true.
    fn go(&mut self, x: f32, y: f32, tol: f32, what: &str, fight: bool) -> bool {
        let t0 = self.t;
        let area = areas::area_at(self.g.player.x, self.g.player.y);
        let mut fails = 0;
        self.not(format!("git: {what} → {:.0},{:.0}", x / TILE, y / TILE));
        self.path.clear();
        self.goal = None;
        while self.dist(x, y) > tol {
            if self.t - t0 > 900.0 {
                *self.unreachable.entry(format!("{what}: 15 dk'da varılamadı")).or_default() += 1;
                self.son_sorun = format!("{what} ({:.0},{:.0}) 15 dk'da varılamadı, kalan yol {} karo", x / TILE, y / TILE, self.path.len());
                return false;
            }
            if areas::area_at(self.g.player.x, self.g.player.y) != area {
                return false; // öldü, başka bölgede doğdu
            }
            if fight && self.fight(430.0) {
                self.path.clear();
                continue;
            }
            if self.path.is_empty() {
                match self.find_path(x, y, tol * 0.7) {
                    Some(p) if !p.is_empty() => self.path = p,
                    Some(_) => {
                        // aynı karodayız: doğrudan yürü
                        let (dx, dy) = (x - self.g.player.x, y - self.g.player.y);
                        let l = hyp(dx, dy).max(1.0);
                        self.step(Input { move_x: dx / l, move_y: dy / l, ..Default::default() });
                        fails += 1;
                        if fails > 300 {
                            *self.unreachable.entry(format!("{what}: yanına gelinemiyor")).or_default() += 1;
                            return false;
                        }
                        continue;
                    }
                    None => {
                        let (px, py) = (self.g.player.x / TILE, self.g.player.y / TILE);
                        *self.unreachable.entry(format!("{what}: {px:.0},{py:.0} noktasından yol yok")).or_default() += 1;
                        self.sikisma();
                        self.son_sorun = format!("{what} ({:.0},{:.0}) yol yok", x / TILE, y / TILE);
                        return false;
                    }
                }
            }
            self.follow();
            self.upkeep();
        }
        true
    }

    /// Bulunduğu yerden çıkış yoksa çevresini rapora çizer (gerçek bir sıkışma mı?)
    fn sikisma(&mut self) {
        let (px, py) = (self.g.player.x, self.g.player.y);
        if self.g.has_way_out(px, py) || self.unreachable.keys().any(|k| k.starts_with("SIKIŞTI")) {
            // karo ortalarından yol bulunamıyor ama aralıktan geçiliyor: biraz yürüyüp yeniden dener
            self.walk.clear();
            let a = self.rng.f() * std::f32::consts::TAU;
            for _ in 0..150 {
                self.step(Input { move_x: a.cos(), move_y: a.sin(), ..Default::default() });
            }
            return;
        }
        let mut m = String::new();
        let mut s = Vec::new();
        for dy in -8..=8 {
            for dx in -12..=12 {
                let (x, y) = (mid(tile(px) + dx), mid(tile(py) + dy));
                let c = if dx == 0 && dy == 0 { '@' } else if areas::area_exact(x, y).is_none() { ' ' } else if self.g.world.blocked(x, y, 14.0, &mut s) { '#' } else { '.' };
                m.push(c);
            }
            m.push('\n');
        }
        self.g.world.query(px - 160.0, py - 160.0, px + 160.0, py + 160.0, &mut s);
        let yakin: Vec<String> = s.iter().map(|&i| &self.g.world.statics[i as usize]).filter(|s| !s.broken && !matches!(s.shape, world::Shape::None))
            .map(|s| format!("{:?} {:?} ({:.0},{:.0})", s.kind, s.shape, s.x - px, s.y - py)).collect();
        *self.unreachable.entry(format!("SIKIŞTI {:.1},{:.1}: {yakin:?}\n{m}", px / TILE, py / TILE)).or_default() += 1;
    }

    fn follow(&mut self) {
        let (px, py) = (self.g.player.x, self.g.player.y);
        while let Some(&(x, y)) = self.path.first() {
            if hyp(x - px, y - py) < 26.0 {
                self.path.remove(0);
            } else {
                break;
            }
        }
        let Some(&(x, y)) = self.path.first() else { return };
        let l = hyp(x - px, y - py).max(1.0);
        self.step(Input { move_x: (x - px) / l, move_y: (y - py) / l, ..Default::default() });
        // takılma: 2 sn yerinde sayınca yol yeniden aranır, karo kapalı sayılır
        if hyp(self.g.player.x - self.last_xy.0, self.g.player.y - self.last_xy.1) > 12.0 {
            self.last_xy = (self.g.player.x, self.g.player.y);
            self.still = 0.0;
        } else {
            self.still += DT;
            if self.still > 2.0 {
                self.still = 0.0;
                self.stuck_n += 1;
                self.walk.insert((tile(x), tile(y)), false);
                self.path.clear();
                let (a, b) = (self.rng.f() * 2.0 - 1.0, self.rng.f() * 2.0 - 1.0);
                for _ in 0..12 {
                    self.step(Input { move_x: a, move_y: b, ..Default::default() });
                }
            }
        }
    }

    // ---------------------------------------------------------------- çanta
    fn slot_of(&self, f: impl Fn(&str) -> bool) -> Option<usize> {
        self.g.progress.inv.slots.iter().position(|s| s.is_some_and(|s| f(ITEMS[s.item as usize].id)))
    }
    fn have(&self, id: &str) -> u32 {
        self.g.progress.inv.count_id(id)
    }
    fn use_id(&mut self, id: &str) -> bool {
        self.slot_of(|i| i == id).is_some_and(|s| self.cmd(json!({"cmd":"use","slot":s})).is_ok())
    }

    fn upkeep(&mut self) {
        self.tick += 1;
        let (hp, max) = (self.g.player.hp, self.g.progress.max_hp());
        if self.tick.is_multiple_of(10) && hp < max * 0.6 {
            let cd = self.g.player.pot_cd;
            if hp < max * 0.5 && cd[3] <= 0.0 && self.have("medkit") > 0 && max - hp > 50.0 {
                self.use_id("medkit");
            } else if cd[3] <= 0.0 && self.have("bandage") > 0 {
                self.use_id("bandage");
            } else if cd[0] <= 0.0 && self.have("potion_heal") > 0 {
                self.use_id("potion_heal");
            } else if self.g.player.food_t <= 0.0 && self.have("food") + self.have("frozen_fish") > 0 && !self.use_id("food") {
                self.use_id("frozen_fish");
            }
            if self.g.player.poison_t > 1.0 && self.have("antidote") > 0 {
                self.use_id("antidote");
            }
        }
    }

    /// Eşyanın puanı (yuvasına göre): kuşanılacak en iyiyi seçmek için
    fn score(id: &str) -> f32 {
        let Some(i) = data::item_index(id) else { return 0.0 };
        let d = &ITEMS[i];
        match d.kind {
            ItemKind::Weapon => {
                let w = &WEAPONS[data::weapon_for(id)];
                if id.starts_with("t_") {
                    return 1.0;
                }
                let mag = if w.mag > 0 { w.mag as f32 / (w.mag as f32 / w.rate + w.reload) } else { w.rate };
                w.damage * mag * if w.range_m > 5.0 { 1.5 } else { 1.0 }
            }
            ItemKind::Ring => d.armor * 100.0 + d.bonus * 60.0,
            ItemKind::Bag => d.armor * d.bonus,
            _ => d.armor + d.bonus * 40.0,
        }
    }

    fn equip_best(&mut self) {
        for key in ["helmet", "jacket", "pants", "boots", "weapon", "bag", "ring", "necklace"] {
            let cur = self.g.progress.eq.get(key).cloned().unwrap_or_default();
            let broken = self.g.progress.eq.broken(key);
            let mut best: Option<(usize, f32)> = None;
            for (i, s) in self.g.progress.inv.slots.iter().enumerate() {
                let Some(s) = s else { continue };
                let d = &ITEMS[s.item as usize];
                if crate::progress::Equipment::key_for(d.kind) != Some(key) || s.dur == 0 {
                    continue;
                }
                let v = Self::score(d.id);
                if best.is_none_or(|b| v > b.1) {
                    best = Some((i, v));
                }
            }
            let now = if cur.is_empty() || broken { 0.0 } else { Self::score(&cur) };
            if let Some((i, v)) = best {
                if v > now + 0.01 {
                    let _ = self.cmd(json!({"cmd":"equip","slot":i}));
                }
            }
        }
    }

    fn equip_id(&mut self, prefix: &str) -> bool {
        if self.g.progress.eq.weapon.starts_with(prefix) && !self.g.progress.eq.broken("weapon") {
            return true;
        }
        self.slot_of(|i| i.starts_with(prefix)).is_some_and(|s| self.cmd(json!({"cmd":"equip","slot":s})).is_ok())
    }

    /// Elmasla yetenek ağacı, bilet ödülleri, kartlar
    fn spend(&mut self) {
        while let Some(n) = crate::rpg::tree().iter().find(|n| self.g.progress.tree_can(n.id).is_ok()).map(|n| n.id) {
            if self.cmd(json!({"cmd":"tree_unlock","id":n})).is_err() {
                break;
            }
        }
        for t in 1..=self.g.progress.pass_tier() {
            if !self.g.progress.pass.claimed_free.contains(&t) && self.g.progress.inv.free_slots() > 3 {
                let _ = self.cmd(json!({"cmd":"claim_pass","tier":t,"premium":false}));
            }
        }
        while self.have("char_card") > 0 && self.use_id("char_card") {}
    }

    fn craft(&mut self, id: &str, n: u32) -> bool {
        let Some(i) = RECIPES.iter().position(|r| r.out == id) else { return false };
        self.cmd(json!({"cmd":"craft","i":i,"n":n})).is_ok()
    }

    fn can_make(&self, id: &str) -> bool {
        RECIPES.iter().any(|r| r.out == id && r.inputs.iter().all(|(m, k)| self.have(m) >= *k as u32))
    }

    /// Şu an malzemesi yeten ve elindekinden iyi olan ekipman (tezgâh gerekiyor mu)
    fn upgrade(&self) -> Option<(&'static str, bool)> {
        RECIPES
            .iter()
            .filter(|r| {
                let Some(i) = data::item_index(r.out) else { return false };
                let Some(key) = crate::progress::Equipment::key_for(ITEMS[i].kind) else { return false };
                let cur = self.g.progress.eq.get(key).cloned().unwrap_or_default();
                let now = if cur.is_empty() || self.g.progress.eq.broken(key) { 0.0 } else { Self::score(&cur) };
                Self::score(r.out) > now + 0.01 && self.have(r.out) == 0 && self.can_make(r.out)
            })
            .max_by(|a, b| Self::score(a.out).total_cmp(&Self::score(b.out)))
            .map(|r| (r.out, r.bench))
    }

    fn supplies(&mut self) {
        // el üretimi: bandaj ve ekipman
        if self.have("bandage") < 8 && self.can_make("bandage") {
            self.craft("bandage", 4);
        }
        for _ in 0..3 {
            match self.upgrade() {
                Some((id, false)) => {
                    if self.craft(id, 1) {
                        self.say(format!("elde üretildi: {}", data::item(id).name));
                        self.equip_best();
                    } else {
                        break;
                    }
                }
                _ => break,
            }
        }
    }

    /// Bu bölgede yakın tezgâh varsa gidip yükseltmeleri yapar, onarır
    fn bench_visit(&mut self) {
        if self.t < self.no_craft_until {
            return;
        }
        let worn = crate::progress::Equipment::KEYS.iter().any(|k| self.g.progress.eq.get(k).is_some_and(|v| !v.is_empty()) && self.g.progress.eq.dur(k) < 250)
            || self.g.progress.inv.slots.iter().flatten().any(|s| s.dur < 100 && ITEMS[s.item as usize].id.starts_with("w_"));
        let up = matches!(self.upgrade(), Some((_, true)));
        if !up && !(worn && self.g.progress.gold > 150) {
            return;
        }
        let here = areas::area_at(self.g.player.x, self.g.player.y);
        let bench = self.g.world.benches.iter().copied().filter(|b| areas::area_at(b.0, b.1) == here)
            .min_by(|a, b| self.dist(a.0, a.1).total_cmp(&self.dist(b.0, b.1)));
        let Some((x, y)) = bench else {
            // bölgede tezgâh yok: çantadaki tezgâhı kur, o da yoksa malzemesi varsa yap; olmazsa kampa dön (dönüş ucuz)
            self.no_craft_until = self.t + 600.0;
            if self.have("workbench") == 0 && self.can_make("workbench") {
                self.craft("workbench", 1);
            }
            if !(self.have("workbench") > 0 && self.use_id("workbench")) && self.travel(areas::FOREST) {
                self.no_craft_until = 0.0;
                self.bench_visit();
            }
            return;
        };
        if !self.go(x, y, 110.0, "tezgâh", true) {
            self.no_craft_until = self.t + 600.0;
            return;
        }
        for _ in 0..6 {
            match self.upgrade() {
                Some((id, _)) if self.craft(id, 1) => {
                    self.say(format!("üretildi: {}", data::item(id).name));
                    self.equip_best();
                }
                _ => break,
            }
        }
        for id in ["medkit", "potion_heal", "potion_speed", "potion_power", "antidote"] {
            if self.have(id) < 6 && self.can_make(id) {
                self.craft(id, 2);
            }
        }
        if worn {
            let _ = self.cmd(json!({"cmd":"repair","all":true}));
        }
        self.no_craft_until = self.t + 120.0;
    }

    fn merchant(&mut self) -> Option<(f32, f32)> {
        let here = areas::area_at(self.g.player.x, self.g.player.y);
        self.g.npcs.iter().filter(|n| n.kind == N_MERCHANT && n.x > 0.0 && areas::area_at(n.x, n.y) == here).map(|n| (n.x, n.y)).next()
    }

    fn sell_junk(&mut self, min: usize) -> bool {
        let mut n = 0;
        for i in crate::inventory::POCKETS..self.g.progress.inv.slots.len() {
            let Some(s) = self.g.progress.inv.slots[i] else { continue };
            let d = &ITEMS[s.item as usize];
            let keep = match d.kind {
                ItemKind::Material => 30,
                ItemKind::Weapon => u32::from(d.id.starts_with("t_")),
                ItemKind::Consumable => 99,
                ItemKind::Chest | ItemKind::Bench | ItemKind::Tool => 99,
                _ => 0,
            };
            let extra = self.have(d.id).saturating_sub(keep).min(s.count as u32);
            if extra > 0 && self.cmd(json!({"cmd":"sell","slot":i,"n":extra})).is_ok() {
                n += 1;
            }
        }
        // hâlâ dolu: silah ve zırhta kullanılmayan malzemenin yığınlarını da sat (ucuzdan başla)
        let mut order: Vec<(u32, usize)> = (crate::inventory::POCKETS..self.g.progress.inv.slots.len())
            .filter_map(|i| self.g.progress.inv.slots[i].map(|s| (&ITEMS[s.item as usize], i)))
            .filter(|(d, _)| d.kind == ItemKind::Material && !matches!(d.id, "scrap" | "leather" | "cloth" | "gear" | "bog_iron" | "circuit_board" | "ice_shard" | "titan_shard" | "dark_crystal"))
            .map(|(d, i)| (d.value, i))
            .collect();
        order.sort_unstable();
        for (_, i) in order {
            if self.g.progress.inv.free_slots() >= 8 {
                break;
            }
            let c = self.g.progress.inv.slots[i].map_or(0, |s| s.count);
            if self.cmd(json!({"cmd":"sell","slot":i,"n":c})).is_ok() {
                n += 1;
            }
        }
        n >= min
    }

    fn trade_visit(&mut self) {
        let free = self.g.progress.inv.free_slots();
        // çanta doldu, silah kırıldı ya da daha iyi silaha para yetiyor
        let g = self.g.progress.gold;
        let zengin = self.t > self.alis_t && g > 450 && data::MERCHANT.iter()
            .any(|m| m.0.starts_with("w_") && m.2 <= self.g.progress.level && (m.1 as f32) * 1.3 < g as f32 && Self::score(m.0) > Self::score(&self.g.progress.eq.weapon) + 0.01);
        let sat = std::mem::take(&mut self.sat);
        if (free > 4 && !zengin && !sat) || self.t < self.sell_until {
            return;
        }
        self.alis_t = self.t + 1500.0;
        self.sell_until = self.t + 300.0;
        let Some((x, y)) = self.merchant() else { return };
        if self.go(x, y, 120.0, "tüccar", true) && self.g.near_merchant() {
            let g0 = self.g.progress.gold;
            self.sell_junk(0);
            // sağlık malzemesi al
            let m: Value = serde_json::from_str(&self.g.ui_json("merchant")).unwrap();
            for b in m["buy"].as_array().cloned().unwrap_or_default() {
                let id = b["item"]["id"].as_str().unwrap_or("");
                if id.starts_with("w_") && b["afford"] == true && b["locked"] == false && Self::score(id) > Self::score(&self.g.progress.eq.weapon) + 0.01
                    && self.cmd(json!({"cmd":"buy","i":b["i"],"n":1})).is_ok()
                {
                    self.say(format!("satın alındı: {}", data::item(id).name));
                    self.equip_best();
                }
            }
            for b in m["buy"].as_array().cloned().unwrap_or_default() {
                let id = b["item"]["id"].as_str().unwrap_or("").to_string();
                if matches!(id.as_str(), "medkit" | "potion_heal" | "bandage") && self.have(&id) < 6 && b["afford"] == true && b["locked"] == false {
                    let _ = self.cmd(json!({"cmd":"buy","i":b["i"],"n":3}));
                }
            }
            let g1 = self.g.progress.gold;
            self.say(format!("tüccar: altın {g0} → {g1}, boş göz {}", self.g.progress.inv.free_slots()));
        }
        if self.g.progress.inv.free_slots() < 3 {
            // hâlâ dolu: fazla malzemeyi yere bırak
            for i in crate::inventory::POCKETS..self.g.progress.inv.slots.len() {
                if let Some(s) = self.g.progress.inv.slots[i] {
                    if ITEMS[s.item as usize].kind == ItemKind::Material && ITEMS[s.item as usize].value <= 5 && self.have(ITEMS[s.item as usize].id) > 60 {
                        let _ = self.cmd(json!({"cmd":"drop","slot":i}));
                    }
                }
            }
        }
    }

    // ---------------------------------------------------------------- savaş
    /// Yakında düşman varsa bir süre döğüşür (true: döğüştü)
    fn fight(&mut self, r: f32) -> bool {
        let (px, py) = (self.g.player.x, self.g.player.y);
        let mut tgt: Option<(f32, f32, f32, bool)> = None;
        let mut zid = (0, 0.0);
        let mut asker = false;
        for z in &self.g.zombies {
            if z.state == ZState::Dead || z.ret || (z.boss && self.g.progress.level < 38) || self.bad_z.iter().any(|b| b.0 == z.id && b.1 > self.t) {
                continue;
            }
            let d = hyp(z.x - px, z.y - py);
            let rr = if matches!(z.state, ZState::Chase | ZState::Attack) { r + 160.0 } else { r };
            if d < rr && tgt.is_none_or(|t| d < t.2) {
                tgt = Some((z.x, z.y, d, matches!(z.kind, ZKind::Tank | ZKind::Titan)));
                zid = (z.id, z.hp);
            }
        }
        for s in &self.g.soldiers {
            if s.dead_t > 0.0 || s.inv_t > 0.0 {
                continue;
            }
            let d = hyp(s.x - px, s.y - py);
            if d > 150.0 && !gorur(&self.g, (px, py), (s.x, s.y)) {
                continue; // duvar arkasında: önce üsse girmeli
            }
            if d < r.max(18.0 * M) && tgt.is_none_or(|t| d < t.2) {
                tgt = Some((s.x, s.y, d, false));
                asker = true;
            }
        }
        let Some((x, y, d, heavy)) = tgt else { return false };
        // aynı hedefe 10 sn'dir hasar verilemiyorsa (çit, duvar arkası) yarım dakika görmezden gel
        if zid.0 == 0 || (zid.0, zid.1 as i32) != (self.hedef.0, self.hedef.1) {
            self.hedef = (zid.0, zid.1 as i32, self.t);
        } else if self.t - self.hedef.2 > 10.0 {
            let son = self.t + 30.0;
            self.bad_z.retain(|b| b.1 > self.t);
            self.bad_z.push((zid.0, son));
            return false;
        }
        if self.g.progress.eq.weapon.starts_with("t_") || self.g.progress.eq.weapon.is_empty() || self.g.progress.eq.broken("weapon") {
            self.equip_best();
        }
        let w = self.g.weapon();
        let ranged = !matches!(w.class, WeaponClass::Fist | WeaponClass::Melee);
        let reach = w.range_m * M;
        let (nx, ny) = ((x - px) / d.max(1.0), (y - py) / d.max(1.0));
        let max = self.g.progress.max_hp();
        let hp = self.g.player.hp;
        let low = hp < max * 0.3;
        // tehlikede takla: baktığın yöne yuvarlanır
        if d < 130.0 && (hp < max * 0.55 || heavy) && self.g.player.ability_cd <= 0.0 && self.g.player.stamina > 20.0 {
            self.step(Input { move_x: -nx, move_y: -ny, ..Default::default() });
            let _ = self.cmd(json!({"cmd":"ability"}));
        }
        for _ in 0..6 {
            let inp = if asker && ranged && reach > 11.5 * M {
                // M4'lü asker 10 m'ye yetişir: tüfekle onun menzili dışından vur, can azalınca geri çekil
                let k = if hp < max * 0.5 || d < 11.0 * M { -1.0 } else if d > reach * 0.92 { 1.0 } else { 0.0 };
                Input { move_x: nx * k, move_y: ny * k, atk_x: nx, atk_y: ny, attacking: d < reach }
            } else if low && d < 500.0 {
                Input { move_x: -nx, move_y: -ny, atk_x: nx, atk_y: ny, attacking: ranged }
            } else if ranged {
                // yaratık evinden uzaklaşınca döner ve iyileşir: düz geri çekilmek yerine çevresinde döner
                let yan = if self.t as i64 / 4 % 2 == 0 { 1.0 } else { -1.0 };
                let (k, y) = if d < 230.0 { (-0.55, 0.8 * yan) } else if d > (reach * 0.8).min(560.0) { (1.0, 0.0) } else { (0.0, 0.0) };
                Input { move_x: nx * k - ny * y, move_y: ny * k + nx * y, atk_x: nx, atk_y: ny, attacking: d < reach.min(700.0) }
            } else if d > reach * 0.85 {
                Input { move_x: nx, move_y: ny, ..Default::default() }
            } else {
                Input { atk_x: nx, atk_y: ny, attacking: true, ..Default::default() }
            };
            self.step(inp);
            self.upkeep();
        }
        true
    }

    /// Yakındaki eşyaları toplar
    fn loot(&mut self) -> bool {
        let (px, py) = (self.g.player.x, self.g.player.y);
        if self.g.progress.inv.free_slots() == 0 {
            return false;
        }
        let d = self.g.drops.iter().filter(|d| d.age >= 0.3 && hyp(d.x - px, d.y - py) < 520.0 && !self.bad_drop.iter().any(|b| hyp(b.0 - d.x, b.1 - d.y) < 4.0))
            .min_by(|a, b| hyp(a.x - px, a.y - py).total_cmp(&hyp(b.x - px, b.y - py))).map(|d| (d.x, d.y));
        let Some((x, y)) = d else { return false };
        let t0 = self.t;
        while self.dist(x, y) > 30.0 && self.t - t0 < 4.0 {
            let l = self.dist(x, y).max(1.0);
            self.step(Input { move_x: (x - self.g.player.x) / l, move_y: (y - self.g.player.y) / l, ..Default::default() });
        }
        for _ in 0..4 {
            self.step(Input::default());
        }
        let kaldi = self.g.drops.iter().find(|d| hyp(d.x - x, d.y - y) < 4.0).map(|d| (d.item, d.count));
        if let Some(k) = kaldi {
            self.bad_drop.push((x, y, self.t));
            let ad = ITEMS.get(k.0 as usize).map_or("altın", |i| i.id);
            *self.unreachable.entry(format!("yerdeki eşya alınamadı: {ad}")).or_default() += 1;
        }
        let t = self.t;
        self.bad_drop.retain(|b| t - b.2 < 300.0);
        self.t - t0 < 4.0
    }

    /// Bir bölgede dolaşarak av (en çok `secs` saniye)
    fn hunt(&mut self, zone: Option<Zone>, near: Option<(f32, f32, f32)>, secs: f64) {
        let t0 = self.t;
        while self.t - t0 < secs {
            self.housekeeping();
            if self.fight(520.0) || self.loot() {
                continue;
            }
            // can azsa dinlen
            if self.g.player.hp < self.g.progress.max_hp() * 0.5 {
                self.wait(0.5);
                self.upkeep();
                continue;
            }
            let done = self.roam.is_none_or(|(x, y)| self.dist(x, y) < 90.0);
            if done || self.path.is_empty() {
                self.roam = self.pick_spot(zone, near);
                self.not(format!("avlan: {zone:?} → {:?}", self.roam.map(|r| (r.0 as i32 / TILE as i32, r.1 as i32 / TILE as i32))));
                let Some((x, y)) = self.roam else {
                    self.wait(1.0);
                    continue;
                };
                self.path = self.find_path(x, y, 80.0).unwrap_or_default();
                if self.path.is_empty() {
                    self.roam = None;
                    self.sikisma();
                    self.wait(0.2);
                    continue;
                }
            }
            self.follow();
            self.upkeep();
        }
    }

    fn pick_spot(&mut self, zone: Option<Zone>, near: Option<(f32, f32, f32)>) -> Option<(f32, f32)> {
        let a = areas::area_at(self.g.player.x, self.g.player.y);
        let r = AREAS[a].rects[0];
        let mut best: Option<(f32, f32, f32)> = None;
        for _ in 0..400 {
            let (tx, ty) = match near {
                Some((x, y, rad)) => (tile(x + (self.rng.f() * 2.0 - 1.0) * rad), tile(y + (self.rng.f() * 2.0 - 1.0) * rad)),
                None => ((r.0 + self.rng.f() * (r.2 - r.0)) as i32, (r.1 + self.rng.f() * (r.3 - r.1)) as i32),
            };
            let (x, y) = (mid(tx), mid(ty));
            if areas::area_exact(x, y) != Some(a) || !self.free(tx, ty) || zone.is_some_and(|z| self.g.world.zone(x, y) != z) || self.g.world.zone(x, y).safe() {
                continue;
            }
            let d = self.dist(x, y);
            if near.is_none() && d < 700.0 {
                continue;
            }
            if best.is_none_or(|b| d < b.2) {
                best = Some((x, y, d));
            }
            if best.is_some() && self.rng.f() < 0.08 {
                break;
            }
        }
        best.map(|b| (b.0, b.1))
    }

    pub fn housekeeping(&mut self) {
        if self.tick.is_multiple_of(150) {
            self.equip_best();
            self.supplies();
            self.spend();
            self.trade_visit();
            self.bench_visit();
            self.tick += 1;
        }
    }

    // ---------------------------------------------------------------- yolculuk
    fn npc(&self, kind: u8) -> Option<(f32, f32)> {
        let (px, py) = (self.g.player.x, self.g.player.y);
        let here = areas::area_at(px, py);
        self.g.npcs.iter().filter(|n| n.kind == kind && n.x > 0.0 && areas::area_at(n.x, n.y) == here)
            .min_by(|a, b| hyp(a.x - px, a.y - py).total_cmp(&hyp(b.x - px, b.y - py))).map(|n| (n.x, n.y))
    }

    fn travel(&mut self, area: usize) -> bool {
        for _ in 0..12 {
            let here = areas::area_at(self.g.player.x, self.g.player.y);
            if here == area {
                return true;
            }
            let Some((x, y)) = self.npc(N_WIZARD) else {
                *self.unreachable.entry(format!("{}: büyücü yok", AREAS[here].name)).or_default() += 1;
                return false;
            };
            if !self.go(x, y, 200.0, "büyücü", true) {
                continue;
            }
            self.wait(5.5);
            match self.cmd(json!({"cmd":"wizard_tp","to":AREAS[area].id})) {
                Ok(_) => {
                    self.path.clear();
                    self.roam = None;
                    return true;
                }
                Err(e) if e.contains("altın") => {
                    // param yok: önce satış, olmazsa avlan
                    if self.g.near_merchant() && self.sell_junk(1) {
                        continue;
                    }
                    if here != areas::FOREST {
                        // ormana dönüş bedava: orada para kazanılır
                        self.travel(areas::FOREST);
                    }
                    self.hunt(None, None, 240.0);
                    self.sell_until = 0.0;
                    self.sat = true;
                    self.trade_visit();
                }
                Err(e) if e.contains("seviye") => return false,
                Err(_) => {
                    self.fight(600.0);
                    self.wait(3.0);
                }
            }
        }
        *self.unreachable.entry(format!("{} bölgesine ışınlanılamadı", AREAS[area].name)).or_default() += 1;
        false
    }

    fn area_of_zone(z: Zone) -> Option<usize> {
        AREAS.iter().position(|a| a.zones.contains(&z))
    }

    fn talk(&mut self, kind: u8, opt: &str) -> Result<Value, String> {
        self.cmd(json!({"cmd":"talk","npc":kind,"opt":opt})).map(|m| serde_json::from_str(&m).expect("konuşma JSON olmalı"))
    }

    fn goto_npc(&mut self, kind: u8) -> bool {
        if self.npc(kind).is_none() {
            // başka bölgede: ormanda hepsi var, komutan şehirde
            let a = if kind == N_COMMANDER { areas::CITY } else { areas::FOREST };
            if !self.travel(a) {
                return false;
            }
        }
        for _ in 0..4 {
            let Some((x, y)) = self.npc(kind) else {
                self.wait(20.0); // gezgin tüccar yolda
                continue;
            };
            if self.go(x, y, 170.0, &format!("NPC {kind}"), true) {
                return true;
            }
        }
        false
    }

    // ---------------------------------------------------------------- görevler
    /// Görevin hedefi için bir adım at
    fn work(&mut self, q: &'static Quest) {
        self.is = format!("{} {:?}", q.id, q.goal);
        match q.goal {
            Goal::Talk(k) => {
                if self.goto_npc(k) {
                    let _ = self.talk(k, "");
                }
            }
            Goal::Kill(None) | Goal::Loot => {
                if self.travel(areas::FOREST) {
                    self.hunt(Some(Zone::Forest), None, 60.0);
                }
            }
            Goal::Kill(Some(z)) => {
                if let Some(a) = Self::area_of_zone(z) {
                    if self.travel(a) {
                        self.hunt(Some(z), None, 120.0);
                    }
                } else {
                    // haritada böyle bir yer yok
                    *self.unreachable.entry(format!("{}: {:?} hiçbir bölgede yok", q.id, z)).or_default() += 1;
                    self.grind(300.0);
                }
            }
            Goal::Soldier => self.soldiers(),
            Goal::KillKind(ZKind::Titan) => self.titan(),
            Goal::KillKind(_) => {
                if self.travel(areas::FOREST) {
                    self.hunt(None, None, 90.0);
                }
            }
            Goal::Chop => self.gather(Kind::Tree, "t_axe_"),
            Goal::Mine => self.gather(Kind::Rock, "t_pick_"),
            Goal::Craft(id) => {
                let bench = RECIPES.iter().any(|r| r.out == id && r.bench);
                if !self.can_make(id) {
                    self.collect_for(id);
                    return;
                }
                if bench && !self.g.near_bench() {
                    if areas::area_at(self.g.player.x, self.g.player.y) != areas::FOREST && !self.travel(areas::FOREST) {
                        return;
                    }
                    let here = areas::FOREST;
                    let b = self.g.world.benches.iter().copied().find(|b| areas::area_at(b.0, b.1) == here).expect("kampta tezgâh");
                    self.go(b.0, b.1, 110.0, "kamp tezgâhı", true);
                }
                self.make_room();
                self.craft(id, 1);
            }
            Goal::Use(id) => {
                if self.have(id) == 0 {
                    self.collect_for(id);
                } else {
                    self.use_id(id);
                    self.wait(2.0);
                }
            }
            Goal::Pocket => {
                let from = (crate::inventory::POCKETS..self.g.progress.inv.slots.len())
                    .find(|&i| self.g.progress.inv.slots[i].is_some_and(|s| crate::inventory::Inventory::pocket_ok(s.item as usize)));
                if let Some(f) = from {
                    let to = (0..crate::inventory::POCKETS).find(|&i| self.g.progress.inv.slots[i].is_none()).unwrap_or(0);
                    let _ = self.cmd(json!({"cmd":"move","from":f,"to":to}));
                } else {
                    self.hunt(Some(Zone::Forest), None, 30.0);
                }
            }
            Goal::Roll => {
                let _ = self.cmd(json!({"cmd":"ability"}));
                self.wait(1.0);
            }
            Goal::Reach(id) => {
                let (x, y) = world::landmark(id).pos();
                if self.travel(areas::area_at(x, y)) {
                    self.go(x, y, (world::landmark(id).r + 1.0) * TILE, id, true);
                    self.wait(0.5);
                }
            }
            Goal::Cleanse(id) => {
                let l = world::landmark(id);
                let (x, y) = l.pos();
                if self.travel(areas::area_at(x, y)) && self.go(x, y, 600.0, id, true) {
                    self.hunt(None, Some((x, y, (l.r + 5.0) * TILE)), 90.0);
                }
            }
            Goal::Level => self.grind(120.0),
            Goal::Dog => self.grind(60.0),
            Goal::Train => self.training(),
            Goal::Equip(p) => {
                if !self.equip_id(p) {
                    self.collect_for(if p == "w_bat" { "w_bat" } else { "t_axe_stone" });
                }
            }
            Goal::Wear => {
                self.equip_best();
                self.wait(0.2);
            }
            Goal::Ping("bench") => {
                self.leave_npcs();
                if let Some(s) = self.slot_of(|i| i == "workbench") {
                    let _ = self.cmd(json!({"cmd":"use","slot":s}));
                } else {
                    self.collect_for("workbench");
                }
                self.wait(1.0);
            }
            Goal::Ping("sell") => {
                if self.goto_npc(N_MERCHANT) {
                    self.make_room();
                    let s = (0..self.g.progress.inv.slots.len()).find(|&i| self.g.progress.inv.slots[i].is_some_and(|s| ITEMS[s.item as usize].id == "cloth"))
                        .or_else(|| self.slot_of(|_| true));
                    if let Some(s) = s {
                        let _ = self.cmd(json!({"cmd":"sell","slot":s,"n":1}));
                    }
                }
            }
            Goal::Ping("tp") => {
                let here = areas::area_at(self.g.player.x, self.g.player.y);
                self.travel(if here == areas::HOME { areas::FOREST } else { areas::HOME });
            }
            Goal::Ping("order") => {
                if self.goto_npc(N_MECHANIC) {
                    let _ = self.cmd(json!({"cmd":"vehicle_order","kind":0}));
                    // sunucunun postası: anahtar gelir
                    let _ = self.cmd(json!({"cmd":"mail_claim","items":[{"id":"veh_moto","n":1}]}));
                }
            }
            Goal::Ping(n) => {
                let _ = self.cmd(json!({"cmd":"story_ping","name":n}));
            }
        }
    }

    fn leave_npcs(&mut self) {
        let (x, y) = (self.g.player.x, self.g.player.y);
        if self.g.world.zone(x, y).safe() {
            if let Some((sx, sy)) = self.pick_spot(None, Some((x, y, 1600.0))) {
                self.go(sx, sy, 60.0, "boş yer", true);
            }
        }
    }

    fn make_room(&mut self) {
        if self.g.progress.inv.free_slots() == 0 {
            if let Some(i) = (crate::inventory::POCKETS..self.g.progress.inv.slots.len())
                .filter(|&i| self.g.progress.inv.slots[i].is_some_and(|s| ITEMS[s.item as usize].kind == ItemKind::Material))
                .min_by_key(|&i| self.g.progress.inv.slots[i].map(|s| ITEMS[s.item as usize].value * s.count as u32))
            {
                let _ = self.cmd(json!({"cmd":"drop","slot":i}));
            }
        }
    }

    /// Tarifin eksik malzemesini toplar (bir tur)
    fn collect_for(&mut self, id: &str) {
        let need: Vec<&str> = RECIPES.iter().find(|r| r.out == id).map(|r| r.inputs.iter().filter(|(m, k)| self.have(m) < *k as u32).map(|x| x.0).collect()).unwrap_or_default();
        let m = need.first().copied().unwrap_or("cloth");
        *self.unreachable.entry(format!("görev malzemesi eksik kaldı: {id} için {m}")).or_default() += 1;
        match m {
            "wood" | "resin" => self.gather(Kind::Tree, "t_axe_"),
            "stone" | "scrap" => self.gather(Kind::Rock, "t_pick_"),
            _ => self.grind(120.0),
        }
    }

    fn gather(&mut self, kind: Kind, tool: &str) {
        self.equip_id(tool);
        let (px, py) = (self.g.player.x, self.g.player.y);
        let here = areas::area_at(px, py);
        let s = self.g.world.statics.iter().enumerate()
            .filter(|(i, s)| s.kind == kind && !s.broken && areas::area_at(s.x, s.y) == here && !self.bad_static.contains(i))
            .min_by(|a, b| hyp(a.1.x - px, a.1.y - py).total_cmp(&hyp(b.1.x - px, b.1.y - py)))
            .map(|(i, s)| (i, s.x, s.y, if let world::Shape::Circle(r) = s.shape { r } else { 20.0 }));
        let Some((i, x, y, r)) = s else {
            self.bad_static.clear();
            *self.unreachable.entry(format!("{}: {kind:?} yok", AREAS[here].name)).or_default() += 1;
            self.travel(areas::FOREST);
            return;
        };
        if !self.go(x, y, r + 75.0, &format!("{kind:?}"), true) {
            self.bad_static.push(i);
            return;
        }
        self.equip_id(tool);
        let t0 = self.t;
        let mut chop_anim = false;
        while !self.g.world.statics[i].broken && self.t - t0 < 60.0 {
            if self.fight(260.0) {
                self.equip_id(tool);
                if self.dist(x, y) > r + 90.0 {
                    return;
                }
                continue;
            }
            let l = self.dist(x, y).max(1.0);
            let (nx, ny) = ((x - self.g.player.x) / l, (y - self.g.player.y) / l);
            let close = l < r + 60.0;
            self.step(Input { move_x: if close { 0.0 } else { nx }, move_y: if close { 0.0 } else { ny }, atk_x: nx, atk_y: ny, attacking: true });
            chop_anim |= matches!(self.g.player.anim, crate::game::A_CHOP | crate::game::A_MINE);
        }
        let k = format!("{kind:?} {} ile {}", if self.g.progress.eq.weapon.is_empty() { "yumruk" } else { self.g.progress.eq.weapon.as_str() }, if chop_anim { "alet pozu var" } else { "alet pozu YOK" });
        *self.ev.entry(k).or_default() += 1;
        if self.t - t0 > 59.0 {
            *self.unreachable.entry(format!("{kind:?}: 60 sn'de kırılmadı")).or_default() += 1;
        }
        self.wait(0.5);
        while self.loot() {}
    }

    fn training(&mut self) {
        let (bx, by) = base_defs()[TRAIN_BASE].pos();
        let t0 = self.t;
        while self.g.train > 0 && self.t - t0 < 1500.0 {
            if self.fight(1200.0) {
                continue;
            }
            if self.dist(bx, by) > 100.0 {
                if !self.go(bx, by, 90.0, "bayrak halkası", true) {
                    return;
                }
            } else {
                self.step(Input::default());
                self.upkeep();
            }
        }
        self.wait(1.0);
    }

    /// Cephe Hattı'nda en yakın üsse gidip askerlerle dövüşür
    fn soldiers(&mut self) {
        if !self.travel(areas::FRONT) {
            return;
        }
        let b = base_defs().iter().filter(|b| b.id as usize != TRAIN_BASE)
            .map(|b| (mid(b.tx as i32), mid(b.ty as i32)))
            .min_by(|a, b| self.dist(a.0, a.1).total_cmp(&self.dist(b.0, b.1)));
        let Some((x, y)) = b else { return };
        let k0 = self.g.progress.story.main_n;
        if self.go(x, y, 700.0, "devlet üssü", true) {
            self.hunt(None, Some((x, y, 9.0 * TILE)), 120.0);
        }
        if self.g.progress.story.main_n == k0 {
            *self.unreachable.entry("üste hiç asker indirilemedi".into()).or_default() += 1;
        }
    }

    fn titan(&mut self) {
        let (_, a, x, y) = self.g.titan;
        if self.g.titan_dead || self.g.titan_left() < 420.0 || self.g.progress.level < AREAS[a].level {
            self.grind(120.0);
            return;
        }
        if self.have("potion_heal") < 4 || self.have("medkit") < 4 {
            self.grind(60.0);
        }
        if !self.travel(a) || !self.go(x, y, 700.0, "Titan", true) {
            return;
        }
        let (t0, d0) = (self.t, self.g.progress.deaths);
        self.use_id("potion_power");
        while !self.g.titan_dead && self.t - t0 < 420.0 && self.g.progress.deaths == d0 {
            if !self.fight(1600.0) {
                self.wait(0.3);
            }
        }
        let s = format!("Titan denemesi: {:.0} sn, {}", self.t - t0, if self.g.titan_dead { "yenildi" } else if self.g.progress.deaths > d0 { "oyuncu öldü" } else { "süre yetmedi" });
        self.say(s);
        while self.loot() {}
    }

    /// Seviyeye uygun yerde av
    fn grind(&mut self, secs: f64) {
        let lv = self.g.progress.level.saturating_sub(self.ease * 3).max(1);
        let z = match lv {
            0..=4 => Zone::Forest,
            5..=9 => Zone::DeepForest,
            10..=14 => Zone::Suburb,
            15..=19 => Zone::BurntForest,
            20..=25 => Zone::Desert,
            26..=39 => Zone::BlackSwamp,
            _ => Zone::Harbor,
        };
        let a = Self::area_of_zone(z).unwrap();
        if self.travel(a) {
            self.hunt(Some(z), None, secs);
        }
    }

    /// Hikâye ve rehber: sıradaki işi yapar
    pub fn story(&mut self) {
        let t0 = self.t;
        self.story_step();
        if self.t - t0 > 240.0 {
            let s = format!("{:.0} dk sürdü: {} · yer {:.0},{:.0} · {}", (self.t - t0) / 60.0, self.is, self.g.player.x / TILE, self.g.player.y / TILE, self.son_sorun);
            self.say(s);
        }
    }

    fn story_step(&mut self) {
        self.wait(0.05); // zaman her turda ilerlesin
        let s = self.g.progress.story.clone();
        // rehber önce
        if let Some(q) = GUIDE.get(s.guide) {
            if q.giver == N_GUIDE {
                if s.guide_on && self.g.progress.level >= q.min_level && !matches!(q.goal, Goal::Level) {
                    self.work(q);
                    self.wait(0.1);
                    return;
                }
            } else if self.g.progress.level >= q.min_level {
                self.giver(0, q, s.guide_on, s.guide_n);
                return;
            }
        }
        if let Some(q) = MAIN.get(s.main) {
            if self.g.progress.level >= q.min_level {
                self.giver(1, q, s.main_on, s.main_n);
                return;
            }
        }
        self.is = "serbest avlanma".into();
        self.grind(120.0);
    }

    fn giver(&mut self, which: u8, q: &'static Quest, on: bool, n: u32) {
        let ready = {
            let j = self.g.story_json();
            j.as_array().unwrap().iter().find(|x| x["id"] == q.id).is_some_and(|x| x["ready"] == true)
        };
        if on && !ready {
            self.work(q);
            return;
        }
        if !self.goto_npc(q.giver) {
            return;
        }
        let _ = self.talk(q.giver, "");
        let opt = if on { "turnin" } else { "accept" };
        match self.talk(q.giver, opt) {
            Ok(_) => {
                let idx = if which == 0 { self.g.progress.story.guide } else { self.g.progress.story.main };
                let s = format!("{} {} · {} ({n}/{})", if on { "TESLİM" } else { "KABUL" }, q.id, q.title, q.count);
                let _ = idx;
                self.say(s);
            }
            Err(e) => {
                *self.unreachable.entry(format!("{} {opt}: {e}", q.id)).or_default() += 1;
            }
        }
    }

    /// Çıkıp girme: kayıt JSON'dan geri açılır, gün ilerler
    pub fn relog(&mut self) {
        self.g.sync_pos();
        let j = progress_to_json(&self.g.progress);
        self.save_max = self.save_max.max(j.len());
        let p = progress_from_json(&j);
        let j2 = progress_to_json(&p);
        let ayni = |a: &str, b: &str| yaklasik(&serde_json::from_str(a).unwrap(), &serde_json::from_str(b).unwrap());
        if !ayni(&j2, &j) {
            let i = j.bytes().zip(j2.bytes()).position(|(a, b)| a != b).unwrap_or(j.len().min(j2.len()));
            let kes = |s: &str| String::from_utf8_lossy(&s.as_bytes()[i.saturating_sub(70)..(i + 50).min(s.len())]).into_owned();
            let s = format!("kayıt açılınca değişti: {} → {}", kes(&j), kes(&j2));
            self.say(s);
            *self.unreachable.entry("kayıt açılınca değişti".into()).or_default() += 1;
        }
        let before = (p.level, p.xp, p.gold, p.gems, p.kills, p.story.guide, p.story.main, p.eq.weapon.clone());
        let inv = |p: &Progress| {
            let mut m: BTreeMap<u16, u32> = BTreeMap::new();
            for s in p.inv.slots.iter().flatten() {
                *m.entry(s.item).or_default() += s.count as u32;
            }
            m
        };
        let i0 = inv(&p);
        self.day += 1;
        let pos = (self.g.player.x, self.g.player.y, self.g.player.dead);
        self.g = Oyun::Kendi(Box::new(Game::new(SEED, p, self.day)));
        self.walk.clear();
        self.path.clear();
        self.roam = None;
        let p = &self.g.progress;
        assert_eq!(before, (p.level, p.xp, p.gold, p.gems, p.kills, p.story.guide, p.story.main, p.eq.weapon.clone()), "çıkıp girince ilerleme değişti");
        assert_eq!(i0, inv(p), "çıkıp girince çanta değişti");
        if !pos.2 && hyp(self.g.player.x - pos.0, self.g.player.y - pos.1) > 200.0 {
            *self.unreachable.entry("çıkıp girince başka yerde açıldı".into()).or_default() += 1;
        }
    }

    pub fn report(&self) {
        println!("{}", self.ozet());
    }

    pub fn ozet(&self) -> String {
        use std::fmt::Write;
        let mut o = String::new();
        let p = &self.g.progress;
        let _ = writeln!(o, "\n==== ÖZET");
        let _ = writeln!(o, "oyun süresi {:.1} saat · seviye {} · öldürme {} · ölüm {} · üretim {} · ağaç {} · altın {} · elmas {} · Titan {}",
            self.t / 3600.0, p.level, p.kills, p.deaths, p.crafted, p.trees, p.gold, p.gems, p.boss_kills);
        let _ = writeln!(o, "rehber {}/{} ({}) · hikâye {}/{} ({})", p.story.guide, GUIDE.len(), GUIDE.get(p.story.guide).map_or("bitti", |q| q.id),
            p.story.main, MAIN.len(), MAIN.get(p.story.main).map_or("bitti", |q| q.id));
        let _ = writeln!(o, "bilet kademesi {} · günlük {:?} · haftalık {:?}", p.pass_tier(), p.quests.daily, p.quests.weekly);
        let _ = writeln!(o, "karakterler {:?} · ağaç {} düğüm", p.char_level, p.tree.len());
        let _ = writeln!(o, "ekipman {:?}", p.eq);
        let _ = writeln!(o, "kare {} · ortalama {:.1} µs · en kötü {} µs · takılma {} · kayıt en çok {} bayt", self.frames, self.total_us as f64 / self.frames as f64, self.worst_us, self.stuck_n, self.save_max);
        let _ = writeln!(o, "en çok: {:?}", self.maxes);
        let _ = writeln!(o, "-- son işler ({})", self.is);
        for k in &self.iz {
            let _ = writeln!(o, "      {k}");
        }
        let _ = writeln!(o, "-- sorunlar");
        for (k, n) in &self.unreachable {
            let _ = writeln!(o, "  {n:5} × {k}");
        }
        let _ = writeln!(o, "-- altın defteri");
        for (k, (n, d)) in &self.kasa {
            let _ = writeln!(o, "  {n:5} × {k}: {d:+} altın (ortalama {:+.1})", *d as f64 / *n as f64);
        }
        let _ = writeln!(o, "-- reddedilen komutlar");
        for (k, n) in &self.errs {
            let _ = writeln!(o, "  {n:5} × {k}");
        }
        let _ = writeln!(o, "-- ölüm yerleri");
        for (k, n) in &self.killers {
            let _ = writeln!(o, "  {n:5} × {k}");
        }
        let _ = writeln!(o, "-- oyuncuya gösterilen yazılar");
        for (k, n) in &self.msgs {
            let _ = writeln!(o, "  {n:5} × {k}");
        }
        let _ = writeln!(o, "-- olaylar {:?}", self.ev);
        let _ = writeln!(o, "-- öldürülen türler {:?}", p.kills_by);
        o
    }
}
