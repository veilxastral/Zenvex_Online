//! Zenvex Online oyun çekirdeği. Motordan ve platformdan bağımsızdır;
//! Android tarafı `zenvex_jni` üzerinden kullanır, ileride sunucu da aynı kodu kullanacak.
// Oyun verisi tabloları (tarif, düşme, ödül demetleri) ve çizim yardımcıları bilinçli olarak geniş imzalı.
#![allow(clippy::too_many_arguments, clippy::type_complexity)]
// Testlerde bir alanı değiştirilmiş varsayılan ilerleme kurmak okunaklı kalıyor.
#![cfg_attr(test, allow(clippy::field_reassign_with_default))]
#[path = "Bases.rs"]
pub mod bases;
#[path = "Boss.rs"]
pub mod boss;
#[path = "Camp.rs"]
pub mod camp;
#[path = "Combat.rs"]
pub(crate) mod combat;
#[path = "Data.rs"]
pub mod data;
#[path = "Deep.rs"]
pub mod deep;
#[path = "Fishing.rs"]
pub mod fishing;
#[path = "Game.rs"]
pub mod game;
#[path = "Hero.rs"]
pub mod hero;
#[path = "Nature.rs"]
pub mod nature;
#[path = "Opening.rs"]
pub mod opening;
#[path = "Progress.rs"]
pub mod progress;
#[path = "Region.rs"]
pub mod region;
#[path = "Scene.rs"]
pub mod scene;
#[path = "Story.rs"]
pub mod story;
#[path = "Vehicles.rs"]
mod vehicles;
#[path = "Water.rs"]
pub mod water;
#[path = "World.rs"]
pub mod world;

#[path = "Interface.rs"]
pub mod ui;

pub use combat::pet;
pub use data::rng;
pub use game::net;
pub use progress::inventory;
pub use progress::rpg;
pub use story::seasons;
pub use story::talk;
pub use vehicles::caravan;
pub use vehicles::chests;
pub use world::areas;
pub use world::terrain as ground;

pub use game::{Game, Input};

/// Hızlı mesafe: kütüphane `hypot`u taşmaya karşı korumalı ve yavaş (profilde toplam sürenin ~%10'u); oyundaki değerler
/// için `sqrt(x² + y²)` aynı sonucu verir
pub trait Hyp {
    fn hyp(self, o: f32) -> f32;
}

impl Hyp for f32 {
    #[inline(always)]
    fn hyp(self, o: f32) -> f32 {
        (self * self + o * o).sqrt()
    }
}
pub use progress::Progress;

/// Dünya verisi (bir kez): boyutlar, statik nesne ve zemin isimleri, eşya/zombi/araç tabloları.
pub fn world_json(g: &Game) -> String {
    use serde_json::json;
    let w = &g.world;
    let items: Vec<_> = data::ITEMS
        .iter()
        .map(|i| json!([i.id, i.name, i.rarity as u8]))
        .collect();
    let fish: Vec<_> = fishing::FISH
        .iter()
        .map(|f| json!([f.name, f.rarity]))
        .collect();
    let zombies: Vec<_> = data::ZOMBIES
        .iter()
        .map(|z| json!([z.name, z.sprite, z.color]))
        .collect();
    let vehicles: Vec<_> = data::VEHICLES
        .iter()
        .map(|v| json!([v.id, v.name, v.seats]))
        .collect();
    let weapons: Vec<_> = data::WEAPONS
        .iter()
        .map(|v| json!([v.item, v.sprite]))
        .collect();
    let zones: Vec<_> = world::ZONES_ALL
        .iter()
        .map(|z| json!([z.name(), z.level_range().0, z.level_range().1, z.safe()]))
        .collect();
    let chars: Vec<_> = data::CHARACTERS
        .iter()
        .map(|c| json!([c.id, c.name]))
        .collect();
    json!({
        "tile": world::TILE,
        "size": world::MAP_TILES,
        "map_px": world::MAP_PX,
        "names": world::STATIC_NAMES,
        "ground_names": world::World::ground_names(),
        "statics": w.statics.len(),
        "merchants": w.merchants,
        "camp": world::CAMP,
        "npcs": g.npcs.iter().filter(|n| matches!(n.kind, 1..=5 | 7 | 8)).map(|n| { let (name, role) = story::npc_name(n.kind); json!([name, role, n.x, n.y, n.kind]) }).collect::<Vec<_>>(),
        "landmarks": world::LANDMARKS.iter().map(|l| { let (x, y) = l.pos(); json!([l.name, x, y, l.safe]) }).collect::<Vec<_>>(),
        "bases": bases::base_defs().iter().take(bases::BASE_N).map(|b| { let (x, y) = b.pos(); json!([b.id, b.name(), x, y, b.level]) }).collect::<Vec<_>>(),
        "base_half": bases::BASE_HALF * world::TILE,
        "home": [world::HOME_X0 as f32 * world::TILE, world::HOME_Y0 as f32 * world::TILE, (world::HOME_X1 + 1) as f32 * world::TILE, (world::HOME_Y1 + 1) as f32 * world::TILE],
        "boss": world::BOSS,
        "wall_y": world::WALL_Y as f32 * world::TILE,
        "fish": fish, "letters": fishing::LETTERS, "items": items,
        "zombies": zombies,
        "vehicles": vehicles,
        "weapons": weapons,
        "zones": zones,
        "chars": chars,
        // V13 bölge yaratıkları: [kimlik (z/<kimlik> görselleri), ad]
        "bosses": boss::BOSSES.iter().map(|b| json!([b.name, b.scale, b.color & 0xFFFFFF, b.id])).collect::<Vec<_>>(),
        "species": data::SPECIES.iter().map(|s| json!([s.id, s.name])).collect::<Vec<_>>(),
        "city_level": progress::CITY_LEVEL,
        // V12 bölgeler: ad ve dünya pikseli dikdörtgenleri (oyun ekranı bölge dışını karartır, harita bölgeye sınırlanır)
        "areas": areas::AREAS.iter().map(|a| json!({ "id": a.id, "name": a.name,
            "rects": a.rects.iter().map(|&(x0, y0, x1, y1)| json!([x0 * world::TILE, y0 * world::TILE, x1 * world::TILE, y1 * world::TILE])).collect::<Vec<_>>() })).collect::<Vec<_>>(),
    })
    .to_string()
}

/// Harita görüntüsü (ARGB, `n`x`n`): zemin + binalar (çatı), ağaçlar, kayalar, çalılar.
/// Mini harita ve tam harita bunu kullanır; 1024 px'te bir piksel ≈ 22 dünya pikseli.
pub fn minimap(g: &Game, n: usize, out: &mut [u32]) {
    const COL: [u32; world::ground::COUNT] = [
        0xFF4E7A34, 0xFF365A26, 0xFF8A8A4A, 0xFF7A5E3E, 0xFF8C8478, 0xFF3A3C40, 0xFF9C9890,
        0xFF7E7C78, 0xFF4A4630, 0xFF8A9AAA, 0xFF2A2624, 0xFF6A6A66, 0xFF2E3A22, 0xFF5E4630, 0, 0,
        0, 0,
    ];
    for py in 0..n {
        for px in 0..n {
            let tx = px * world::MAP_TILES / n;
            let ty = py * world::MAP_TILES / n;
            if let Some(o) = out.get_mut(py * n + px) {
                // V15: kareler arası boşluk karanlık
                if areas::area_exact(
                    (tx as f32 + 0.5) * world::TILE,
                    (ty as f32 + 0.5) * world::TILE,
                )
                .is_none()
                {
                    *o = 0xFF0C0A12;
                    continue;
                }
                let (x, y) = (
                    (tx as f32 + 0.5) * world::TILE,
                    (ty as f32 + 0.5) * world::TILE,
                );
                if world::World::near_water(x, y, x, y) && g.world.water(x, y) > -10.0 {
                    *o = 0xFF2C6478;
                    continue;
                }
                let m = g.world.ground_at(tx, ty);
                let c = if m >= world::ground::R_MAIN {
                    let a = areas::area_at(
                        (tx as f32 + 0.5) * world::TILE,
                        (ty as f32 + 0.5) * world::TILE,
                    );
                    ground::AREA_COL[a.min(8)][(m - world::ground::R_MAIN) as usize]
                } else {
                    COL[(m as usize).min(world::ground::COUNT - 1)]
                };
                let z = g
                    .world
                    .zone(tx as f32 * world::TILE, ty as f32 * world::TILE);
                *o = if world::ground::own_color(m) {
                    c
                } else {
                    ground::zone_tint(z, c)
                };
            }
        }
    }
    let k = n as f32 / world::MAP_PX;
    let put = |x: i32, y: i32, c: u32, out: &mut [u32]| {
        if x >= 0 && y >= 0 && (x as usize) < n && (y as usize) < n {
            out[y as usize * n + x as usize] = c;
        }
    };
    let disc = |cx: f32, cy: f32, r: f32, c: u32, out: &mut [u32]| {
        let ri = r.ceil() as i32;
        for dy in -ri..=ri {
            for dx in -ri..=ri {
                if (dx * dx + dy * dy) as f32 <= r * r + 0.3 {
                    put(cx as i32 + dx, cy as i32 + dy, c, out);
                }
            }
        }
    };
    use world::{Kind, Shape};
    // önce zemin nesneleri, sonra binalar (üstte)
    for pass in 0..2 {
        for s in &g.world.statics {
            if s.broken {
                continue;
            }
            let (cx, cy) = (s.x * k, s.y * k);
            match (pass, s.kind, s.shape) {
                (0, Kind::Tree, _) => {
                    disc(cx + 0.6, cy + 0.6, 2.2, 0xFF1E3416, out);
                    disc(cx, cy, 1.8, 0xFF2E5A22, out);
                    put(cx as i32 - 1, cy as i32 - 1, 0xFF4A7A34, out);
                }
                (0, Kind::Bush, _) => disc(cx, cy, 0.9, 0xFF3A6A2A, out),
                (0, Kind::Rock, _) => disc(cx, cy, 1.1, 0xFF8A8A88, out),
                (1, Kind::Building, _) if s.sprite == world::sprite("waterfall") => {
                    disc(cx, cy - 5.0, 4.0, 0xFF77736C, out)
                }
                (1, Kind::Building | Kind::Tower | Kind::Stall, Shape::Rect(hw, hh)) => {
                    let (x0, x1) = ((cx - hw * k) as i32, (cx + hw * k) as i32);
                    // çatı ön yüzün üstünde: binanın derinliği kadar yukarı uzat
                    let (y0, y1) = ((cy - hh * k * 3.0) as i32, (cy + hh * k) as i32);
                    for y in y0..=y1 {
                        for x in x0..=x1 {
                            let edge = x == x0 || x == x1 || y == y0 || y == y1;
                            let c = if edge {
                                0xFF1E1A16
                            } else if (y - y0) % 3 == 0 {
                                0xFF6A4A3A
                            } else {
                                0xFF7E5A44
                            };
                            put(x, y, c, out);
                        }
                    }
                }
                (1, Kind::Fire, _) => disc(cx, cy, 1.4, 0xFFFFA040, out),
                // duvarlar (devlet üsleri, kişisel üs, şehir suru)
                (1, Kind::Prop, Shape::Rect(hw, hh))
                    if s.sprite == world::sprite("wall_x")
                        || s.sprite == world::sprite("wall_z") =>
                {
                    for y in (cy - hh * k) as i32..=(cy + hh * k) as i32 {
                        for x in (cx - hw * k) as i32..=(cx + hw * k) as i32 {
                            put(x, y, 0xFF2A2622, out);
                        }
                    }
                }
                _ => {}
            }
        }
    }
}

pub fn progress_from_json(s: &str) -> Progress {
    let mut p: Progress = serde_json::from_str(s).unwrap_or_default();
    if p.level == 0 {
        p.level = 1;
    }
    p.unlocked[0] = true;
    // V9: pelerin slotu kalktı → kuşanılı pelerin çantaya döner
    if !p.eq.cloak.is_empty() {
        let c = std::mem::take(&mut p.eq.cloak);
        p.inv.add_id(&c, 1);
    }
    p.sync_chars();
    p
}

pub fn progress_to_json(p: &Progress) -> String {
    serde_json::to_string(p).unwrap_or_else(|_| "{}".into())
}
