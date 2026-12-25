//! 3B modelleri 2B piksel karelere döker (bir kerelik araç, yalnız bu dalda).
use std::io::Write;
use std::path::PathBuf;
use zenvex_r3d::anim::{a, Wk};
use zenvex_r3d::math::{M3, V3, Xf};
use zenvex_r3d::raster::Light;
use zenvex_r3d::service::{ActorReq, Service, VehicleReq};
use zenvex_r3d::{model::Model, render, transform_model, Image, Item, Settings};

const S: f32 = 62.5 / 1.15;
const HEROES: [&str; 4] = ["kael", "lyra", "vex", "morvath"];
const WEAPONS: [&str; 18] = ["knife", "hatchet", "handaxe", "club", "effigy", "katana", "void_claw", "blood_scythe", "ice_scythe", "magma_hammer", "storm_axe", "pickaxe", "chainsaw", "pistol", "uzi", "ak47", "sniper", "rpg"];
const NPCS: [&str; 9] = ["npc_marco", "npc_silas", "npc_elena", "npc_viktor", "npc_jack", "npc_aldric", "npc_diana", "npc_soldier", "npc_sniper"];
const WINGS: [&str; 4] = ["wings_ash", "wings_dragon", "wings_titan", "wings_s1"];

fn file_name(name: &str) -> String {
    let word = |w: &str| match w {
        "npc" => "Character".to_string(), "rpg" => "Rocket_Launcher".to_string(), "handaxe" => "Hand_Axe".to_string(),
        "nightstalker" => "Night_Stalker".to_string(), "s1" => "Season_1".to_string(), w => w[..1].to_uppercase() + &w[1..],
    };
    name.split('_').map(word).collect::<Vec<_>>().join("_") + ".model"
}

struct Out { bin: std::fs::File, idx: std::fs::File, n: usize }
impl Out {
    fn put(&mut self, key: &str, im: &Image, rest: &str) {
        let b: Vec<u8> = im.rgba.iter().flatten().copied().collect();
        self.bin.write_all(&b).unwrap();
        writeln!(self.idx, "{key} {} {} {:.2} {:.2} {rest}", im.w, im.h, im.ax, im.ay).unwrap();
        self.n += 1;
    }
}

fn parts(name: &str) -> (Vec<u8>, usize, usize, Vec<u8>, Option<(usize, usize, Vec<u8>)>) {
    let dir = PathBuf::from(env!("CARGO_MANIFEST_DIR")).join("../../Android/Main/Assets/Models");
    let all = std::fs::read(dir.join(file_name(name))).unwrap();
    let len = |i: usize| u32::from_le_bytes(all[4 + i * 4..8 + i * 4].try_into().unwrap()) as usize;
    let (mesh, rest) = all[16..].split_at(len(0));
    let im = image::load_from_memory_with_format(&rest[..len(1)], image::ImageFormat::WebP).unwrap().to_rgba8();
    let nm = if len(2) > 0 {
        let n = image::load_from_memory_with_format(&rest[len(1)..], image::ImageFormat::WebP).unwrap().to_rgba8();
        Some((n.width() as usize, n.height() as usize, n.into_raw()))
    } else { None };
    (mesh.to_vec(), im.width() as usize, im.height() as usize, im.into_raw(), nm)
}

fn main() {
    let mut s = Service::new();
    for n in HEROES.iter().chain(WEAPONS.iter()).chain(["hellhound", "nightstalker"].iter()).chain(NPCS.iter()).chain(WINGS.iter()) {
        let (m, w, h, px, nm) = parts(n);
        s.load(n, &m, w, h, &px).unwrap();
        if let Some((nw, nh, np)) = nm { s.load_normal(n, nw, nh, &np); }
    }
    let mut o = Out { bin: std::fs::File::create("frames.bin").unwrap(), idx: std::fs::File::create("frames.txt").unwrap(), n: 0 };
    // (küme, örnek silah)
    let sets = [("fist", ""), ("blade", "katana"), ("scythe", "blood_scythe"), ("heavy", "magma_hammer"), ("pistol", "pistol"), ("rifle", "ak47"), ("rocket", "rpg")];
    let lin = |n: usize, d: f32| (0..n).map(|i| i as f32 * d / n as f32).collect::<Vec<_>>();
    let once = |n: usize, d: f32| (0..n).map(|i| (i as f32 + 0.5) * d / n as f32).collect::<Vec<_>>();
    let blow = |st: usize| (0..st).flat_map(|k| [0.03, 0.18, 0.31, 0.42, 0.57, 0.80].map(|p| k as f32 + p)).collect::<Vec<f32>>();
    for ch in HEROES {
        let hv = if ch == "vex" { 0.15 } else { 0.0 };
        let (walk, run) = (1.0 / (1.12 * (1.0 - hv)), 1.0 / (1.45 * (1.0 - hv)));
        let mut jobs: Vec<(String, &str, u8, Vec<f32>)> = vec![];
        for (set, w) in sets {
            jobs.push((format!("{set}/idle"), w, a::IDLE, lin(6, 6.25)));
            jobs.push((format!("{set}/walk"), w, a::WALK, lin(8, walk)));
            jobs.push((format!("{set}/run"), w, a::RUN, lin(8, run)));
        }
        for (set, w, n) in [("blade", "katana", 3), ("chop", "club", 3), ("scythe", "blood_scythe", 3), ("heavy", "magma_hammer", 2)] {
            jobs.push((format!("{set}/melee"), w, a::MELEE, blow(n)));
        }
        for (set, w) in [("pistol", "pistol"), ("rifle", "ak47"), ("rocket", "rpg")] {
            jobs.push((format!("{set}/fire"), w, a::FIRE, vec![0.02, 0.2, 0.6]));
            jobs.push((format!("{set}/reload"), w, a::RELOAD, once(6, 1.0)));
        }
        let h = 4.0 / 14.0;
        jobs.push(("fist/punch".into(), "", a::PUNCH, (0..3).flat_map(|k| [0.05f32, 0.3, 0.5, 0.8].map(|p| (k as f32 + p) * h)).collect()));
        for (n, an, t) in [("hurt", a::HURT, once(2, 0.18)), ("death", a::DEATH, once(6, 0.9)), ("roll", a::ROLL, once(8, 0.32)), ("knock", a::KNOCK, once(4, 0.6)),
            ("getup", a::GETUP, once(4, 0.5)), ("pickup", a::PICKUP, once(3, 1.0)), ("open", a::OPEN, once(3, 1.0)), ("drink", a::DRINK, once(3, 1.0)),
            ("cheer", a::CHEER, once(3, 1.0)), ("point", a::POINT, once(2, 1.0)), ("cast", a::CAST, once(4, 1.0)), ("chop", a::CHOP, lin(6, 0.9)), ("mine", a::MINE, lin(6, 0.9)),
            ("ride", a::RIDE, vec![0.0]), ("talk", a::TALK, lin(6, 3.125))] {
            jobs.push((format!("all/{n}"), "", an, t));
        }
        s.parts = 1;
        for (name, w, an, ts) in &jobs {
            for d in 0..5 {
                for (i, t) in ts.iter().enumerate() {
                    let r = ActorReq { ch, weapon: w, anim: *an, t: *t, period: 1.0, yaw: d as f32 * 45.0, pitch: 22.0, scale: S, ssaa: 3, flags: 0 };
                    let (im, p) = s.actor(&r).unwrap();
                    let e = s.extra;
                    let rest = [p.palm[0], p.palm[1], e[0], e[1], e[2], e[3], e[6], e[7], p.head[0], p.head[1], e[4], e[5], p.trail, p.flash, p.stage as f32, p.weapon as f32]
                        .map(|v| format!("{v:.3}")).join(" ");
                    o.put(&format!("{ch}/{name}/{d}/{i}"), &im, &rest);
                }
            }
        }
        // vitrin: iki kat yoğun, hafif yarı profil
        for (set, w) in sets {
            for (i, t) in lin(6, 6.25).iter().enumerate() {
                let r = ActorReq { ch, weapon: w, anim: a::IDLE, t: *t, period: 1.0, yaw: 22.0, pitch: 22.0, scale: S * 2.0, ssaa: 3, flags: 0 };
                let (im, p) = s.actor(&r).unwrap();
                let e = s.extra;
                let rest = [p.palm[0], p.palm[1], e[0], e[1], e[2], e[3], e[6], e[7], p.head[0], p.head[1], e[4], e[5], 0.0, 0.0, 0.0, 0.0].map(|v| format!("{v:.3}")).join(" ");
                o.put(&format!("{ch}/show_{set}/idle/0/{i}"), &im, &rest);
            }
        }
        println!("{ch} {}", o.n);
    }
    // NPC'ler: beklerken ve konuşurken
    for ch in NPCS {
        s.parts = 1;
        for (n, an, ts) in [("idle", a::IDLE, lin(4, 6.25)), ("talk", a::TALK, lin(6, 3.125)), ("walk", a::WALK, lin(8, 1.0 / 1.12)), ("aim", a::AIM, vec![0.0]), ("shoot", a::SHOOT, vec![0.02, 0.2]), ("hurt", a::HURT, vec![0.08]), ("death", a::DEATH, once(5, 0.9))] {
            for d in 0..5 { for (i, t) in ts.iter().enumerate() {
                let r = ActorReq { ch, weapon: "", anim: an, t: *t, period: 1.0, yaw: d as f32 * 45.0, pitch: 22.0, scale: S, ssaa: 3, flags: 0 };
                let (im, p) = s.actor(&r).unwrap();
                o.put(&format!("{ch}/all/{n}/{d}/{i}"), &im, &format!("{:.2} {:.2}", p.head[0], p.head[1]));
            } }
        }
    }
    // kanatlar
    for w in WINGS {
        s.parts = 4;
        let ch = format!("kael+{w}");
        for d in 0..5 { for i in 0..8 {
            let r = ActorReq { ch: &ch, weapon: "", anim: a::IDLE, t: i as f32 / 8.0 / 0.32, period: 1.0, yaw: d as f32 * 45.0, pitch: 22.0, scale: S, ssaa: 3, flags: 0 };
            let (im, _) = s.actor(&r).unwrap();
            let e = s.extra;
            o.put(&format!("{w}/all/flap/{d}/{i}"), &im, &format!("{:.2} {:.2}", e[4], e[5]));
        } }
    }
    // araçlar: 16 yönün yarısı (öbür yarısı ayna), iki tekerlek evresi
    s.parts = 0;
    for (name, riders) in [("hellhound", vec![""]), ("nightstalker", vec!["", "kael", "lyra", "vex", "morvath"])] {
        for rider in riders { for d in 0..9 { for i in 0..2 {
            let r = VehicleReq { name, yaw: d as f32 * 22.5, pitch: 22.0, scale: S, wheel: i as f32 * 36.0, bounce: 0.0, tilt: 0.0, rider, rider_t: 0.0, ssaa: 3 };
            let (im, p) = s.vehicle(&r).unwrap();
            o.put(&format!("{name}/{}/drive/{d}/{i}", if rider.is_empty() { "empty" } else { rider }), &im, &format!("{:.2} {:.2}", p.muzzle[0], p.muzzle[1]));
        } } }
    }
    // silahlar: yandan, tutma noktası çapa; uç +x
    let light = Light::default();
    for w in WEAPONS {
        let (m, tw, th, px, nm) = parts(w);
        let mut md = Model::parse(&m).unwrap();
        md.tex = Some(zenvex_r3d::model::Texture::from_rgba(tw, th, &px));
        if let Some((nw, nh, np)) = nm { md.nmap = Some(zenvex_r3d::model::Texture::from_rgba(nw, nh, &np)); }
        let (mut p, mut n) = (vec![], vec![]);
        transform_model(&md, &Xf::new(M3::IDENTITY, V3::ZERO), &mut p, &mut n);
        let wk = Wk::from_model(w);
        for (tag, sc) in [("one", S), ("two", S * 2.0)] {
            for (part, range) in [("full", None), ("open", md.part("mag").map(|x| (0usize, x.start as usize)))] {
                if part == "open" && range.is_none() { continue; }
                let it = [Item { model: &md, pos: &p, nrm: &n, range, id: 2, glow: wk.glow() }];
                let im = render(&it, &Settings { yaw: 0.0, pitch: 0.0, scale: sc, ssaa: 3, outline_px: 1 }, &light);
                let mz = md.meta.muzzle.unwrap_or([md.meta.tip, 0.0, 0.0]);
                o.put(&format!("{w}/{tag}/{part}/0/0"), &im, &format!("{:.3} {:.3} {:.3} {:.3} {}", md.meta.tip, md.meta.back, mz[0], mz[2], Wk::ALL.iter().position(|x| *x == wk).unwrap()));
            }
        }
    }
    println!("toplam {}", o.n);
}
