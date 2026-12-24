//! Baştan sona oynamada (Test_Player.rs) çıkan hataların geri gelmemesi için denemeler
use crate::game::{Event, Game};
use crate::progress::Progress;
use crate::story::{Goal, GUIDE, MAIN};
use crate::world::{self, Zone};
use crate::{areas, data};
use serde_json::json;

fn at_merchant(g: &mut Game) {
    g.base_clock = crate::caravan::SLOT * 1000.0 * 5000.5; // kervan diliminin ortası: park etmiş
    g.update_caravans();
    let n = g.npcs.iter().find(|n| n.kind == crate::story::N_MERCHANT && n.x > 0.0).expect("tüccar parkta olmalı");
    (g.player.x, g.player.y) = (n.x, n.y + 280.0);
}

/// Avlanma görevinin bölgesi haritada olmalı ve görev, bölgeye girilebilecek seviyeden önce verilmemeli
#[test]
fn gorev_bolgesi_haritada_ve_seviyesinde() {
    for q in GUIDE.iter().chain(MAIN) {
        let area = match q.goal {
            Goal::Kill(Some(z)) => {
                assert!(z != Zone::Front, "{}: Cephe Hattı'nda zombi doğmaz", q.id);
                areas::AREAS.iter().position(|a| a.zones.contains(&z)).unwrap_or_else(|| panic!("{}: {z:?} haritada yok", q.id))
            }
            Goal::Reach(id) => {
                let l = world::landmark(id);
                areas::area_at(l.tx * world::TILE, l.ty * world::TILE)
            }
            _ => continue,
        };
        assert!(q.min_level >= areas::AREAS[area].level, "{}: {} için seviye yetmiyor", q.id, areas::AREAS[area].name);
    }
}

/// Şehrin ilk görevi yeni gelenin yaşayabileceği yerde olmalı
#[test]
fn ilk_sehir_gorevi_banliyode() {
    let g = Game::new(5, Progress::default(), 1);
    let l = world::landmark("suburb_post");
    let (x, y) = (l.tx * world::TILE, l.ty * world::TILE);
    assert_eq!(g.world.zone(x, y), Zone::Suburb);
    assert!(!g.world.blocked(x, y, 20.0, &mut Vec::new()), "kavşakta engel var");
}

/// Satış, günlük "altın kazan" görevine sayılır; satış yalnız tüccarın yanında yapılır
#[test]
fn satis_altin_gorevine_sayilir() {
    let mut g = Game::new(5, Progress::default(), 1);
    g.progress.quests.daily = vec![("d_gold".into(), 0, false)];
    g.progress.inv.add_id("w_bat", 1);
    let slot = g.progress.inv.slots.iter().position(|s| s.is_some_and(|s| data::ITEMS[s.item as usize].id == "w_bat")).unwrap();
    let sell = json!({"cmd":"sell","slot":slot,"n":1}).to_string();
    (g.player.x, g.player.y) = world::home_spawn();
    let r = g.command(&sell);
    assert!(r.contains("Marco"), "uzaktan satılmamalı: {r}");
    at_merchant(&mut g);
    let gold = g.progress.gold;
    let r = g.command(&sell);
    assert!(g.progress.gold > gold, "tüccarın yanında satılmalı: {r}");
    assert_eq!(g.progress.quests.daily[0].1, g.progress.gold - gold);
}

/// Görev ödülüyle gelen seviye de kutlanır (bir kez)
#[test]
fn odulle_gelen_seviye_kutlanir() {
    let mut g = Game::new(5, Progress::default(), 1);
    g.step(0.016, Default::default());
    g.events.clear();
    g.progress.add_xp(400);
    assert!(g.progress.level > 1);
    g.step(0.016, Default::default());
    assert_eq!(g.events.iter().filter(|e| matches!(e, Event::LevelUp { .. })).count(), 1);
    g.events.clear();
    g.step(0.016, Default::default());
    assert!(!g.events.iter().any(|e| matches!(e, Event::LevelUp { .. })));
}

/// Gece yarısı oyun açıkken günlük görevler yenilenir; gün geri gitmez
#[test]
fn gece_yarisi_gunluk_gorevler() {
    let mut g = Game::new(5, Progress::default(), 100);
    g.progress.ensure_dailies(100);
    for q in &mut g.progress.quests.daily {
        q.1 = 1;
        q.2 = true;
    }
    g.command(r#"{"cmd":"set_day","day":100}"#);
    assert!(g.progress.quests.daily.iter().all(|q| q.2));
    g.command(r#"{"cmd":"set_day","day":101}"#);
    assert!(g.progress.quests.daily.iter().all(|q| q.1 == 0 && !q.2), "yeni günde görevler sıfırlanmalı");
}

/// Duvarla çevrili cepte açılan kayıt bölgenin girişinden başlar; açık alandaki kayıt yerinde kalır
#[test]
fn kapali_kosede_acilan_kayit() {
    let mut g = Game::new(5, Progress::default(), 1);
    let (x, y) = world::camp_spawn();
    assert!(g.has_way_out(x, y), "kamp açık alan");
    for a in 0..areas::AREAS.len() {
        let (x, y) = areas::hub(a);
        assert!(a == areas::HOME || g.has_way_out(x, y), "{} girişi kapalı", areas::AREAS[a].name);
    }
}

/// Yere düşen eşya engelin içinde kalmaz (alınabilir)
#[test]
fn dusen_esya_engelin_disinda() {
    let mut g = Game::new(5, Progress::default(), 1);
    let trees: Vec<(f32, f32)> = g.world.statics.iter().filter(|s| s.kind == world::Kind::Tree && !s.broken).take(60).map(|s| (s.x, s.y)).collect();
    assert!(!trees.is_empty());
    g.drops.clear();
    for (x, y) in &trees {
        g.spawn_drop_id("wood", 1, *x, *y);
    }
    let n = g.drops.iter().filter(|d| g.world.solid_at(d.x, d.y, &mut Vec::new()).is_some()).count();
    assert!(n * 10 <= trees.len(), "{n} eşya engelin içinde kaldı");
}

/// İki engelin arasına sıkışan oyuncu yürümeye çalışınca kurtulur; duvara dayanan oyuncu ise yerinden oynatılmaz
#[test]
fn sikisan_oyuncu_kurtulur() {
    let mut g = Game::new(5, Progress::default(), 1);
    let (x, y) = areas::hub(areas::FOREST);
    let wall = |dx: f32, dy: f32, hw: f32, hh: f32| {
        let mut s = g.world.statics.iter().find(|s| s.kind == world::Kind::Building).expect("bina").clone();
        (s.x, s.y, s.shape) = (x + dx, y + dy, world::Shape::Rect(hw, hh));
        s
    };
    // dört yanı kapalı 60 px'lik kutu
    let w = [wall(0.0, -40.0, 60.0, 10.0), wall(0.0, 40.0, 60.0, 10.0), wall(-40.0, 0.0, 10.0, 60.0), wall(40.0, 0.0, 10.0, 60.0)];
    g.world.statics.extend(w);
    g.world.build_grid();
    (g.player.x, g.player.y) = (x, y);
    let inp = crate::game::Input { move_x: 1.0, ..Default::default() };
    for _ in 0..240 {
        g.step(0.016, inp);
    }
    assert!((g.player.x - x).hypot(g.player.y - y) > 45.0, "kutuda kaldı");
}

fn ates(g: &mut Game, silah: &str, sn: f32) {
    let w = &data::WEAPONS[data::weapon_for(silah)];
    g.progress.set_mag(silah, 5);
    g.fire(w, (1.0, 0.0));
    for _ in 0..(sn / 0.016) as usize {
        g.update_projectiles(0.016);
    }
}

/// Mermi ve roket PvP bölgesindeki düşman oyuncuya hasar yollar; klan arkadaşına, araçtakine ve güvenli bölgedekine yollamaz
#[test]
fn ates_oyuncuya_isabet_eder() {
    let mut g = Game::new(5, Progress::default(), 1);
    g.world.statics.clear();
    g.world.build_grid();
    g.zombies.clear();
    (g.player.x, g.player.y) = (750.0 * world::TILE, 250.0 * world::TILE);
    assert!(g.pvp_at(g.player.x, g.player.y));
    let r = crate::game::Remote { x: g.player.x + 160.0, y: g.player.y, ..Default::default() };
    let say = |g: &mut Game| std::mem::take(&mut g.events).iter().filter(|e| matches!(e, Event::PvpHit { v, .. } if *v > 0.0)).count();
    g.remotes = vec![r.clone()];
    g.remote_hostile = vec![true];
    g.events.clear();
    ates(&mut g, "w_m4", 0.6);
    assert_eq!(say(&mut g), 1, "bir mermi bir vuruş");
    ates(&mut g, "w_rpg", 1.0);
    assert_eq!(say(&mut g), 1, "roket bir kez vurur");
    g.remote_hostile = vec![false];
    ates(&mut g, "w_m4", 0.6);
    assert_eq!(say(&mut g), 0, "klan arkadaşı vurulmaz");
    g.remote_hostile = vec![true];
    g.remotes[0].vehicle = 1.0;
    ates(&mut g, "w_m4", 0.6);
    assert_eq!(say(&mut g), 0, "araçtaki vurulmaz");
    g.remotes[0].vehicle = 0.0;
    let (sx, sy) = world::camp_spawn();
    (g.player.x, g.player.y) = (sx, sy);
    (g.remotes[0].x, g.remotes[0].y) = (sx + 160.0, sy);
    ates(&mut g, "w_m4", 0.6);
    assert_eq!(say(&mut g), 0, "güvenli bölgede vurulmaz");
}

/// Ateşli silahlar devlet üssü askerlerine de işler (eskiden mermi içlerinden geçiyordu)
#[test]
fn ates_askere_isabet_eder() {
    let mut g = Game::new(5, Progress::default(), 1);
    let (bx, by) = crate::bases::base_defs()[0].pos();
    (g.player.x, g.player.y) = (bx, by + (crate::bases::BASE_HALF + 4.0) * world::TILE);
    g.update_bases(0.016);
    g.world.statics.clear();
    g.world.build_grid();
    g.zombies.clear();
    let s = g.soldiers.iter().find(|s| s.base == 0).expect("üste asker olmalı").clone();
    g.soldiers = vec![s];
    let si = 0;
    g.soldiers[si].hp = 5000.0;
    let can = |g: &Game| g.soldiers[si].hp;
    for silah in ["w_glock", "w_sniper", "w_rpg"] {
        g.soldiers[si].inv_t = 0.0;
        (g.player.x, g.player.y) = (g.soldiers[si].x - 200.0, g.soldiers[si].y);
        let once = can(&g);
        ates(&mut g, silah, 1.0);
        assert!(can(&g) < once, "{silah} askere işlemedi");
        g.soldiers[si].hp = 5000.0;
    }
    g.my_clan = 7;
    g.bases[0].owner = 7;
    let once = can(&g);
    ates(&mut g, "w_glock", 1.0);
    assert_eq!(can(&g), once, "kendi klanının askeri vurulmaz");
}
