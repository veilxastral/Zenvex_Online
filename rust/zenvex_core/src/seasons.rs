//! Sezon takvimi: 2027'de her ay yeni bir sezon (Sezon 2-13). Tek kaynak burasıdır.
//!
//! - Tarihler Türkiye saatiyle ayın ilk günü 00:00'da başlar, bir sonraki ayın ilk günü 00:00'da biter.
//! - Hangi sezonun açık olduğuna sunucu karar verir (supabase `seasons` tablosu); oyun gelen numaraya göre buradaki
//!   temayı, ödülleri ve görevleri kullanır. SQL tarafındaki tablo bununla aynı olmalı (supabase/tests/seasons_test.sql).
//! - Elmaslı kademeler her sezonda aynıdır (supabase `_zx_pass_gems`): eski sürümle oynayan da ödülünü alabilir.
//! - Bilet görünümleri (karakter 25., araç 19. kademe) sunucuda kaydedilir (`skin:` ödülü → skins_owned).

use crate::data::{QuestDef, QuestKind, SkinDef, PASS_REWARDS, PASS_TIERS, SEASON_QUESTS, SKINS};

pub struct SeasonDef {
    pub id: u32,
    pub name: &'static str,
    /// başlangıç günü (Türkiye saati, 00:00)
    pub start: &'static str,
    /// tema renkleri (0xRRGGBB): ana ve vurgu; bilet ekranı, çerçeve ve görünümler bunlarla boyanır
    pub color: u32,
    pub accent: u32,
    /// tema malzemesi, tema sarf eşyası, 28. kademenin ekipmanı
    pub mat: &'static str,
    /// değerli malzemelerde adet böleni
    pub mat_div: u32,
    pub consumable: &'static str,
    pub gear: &'static str,
    pub skin_char: &'static str,
    pub skin_vehicle: &'static str,
    /// sezona özel görev
    pub quest: QuestDef,
}

const fn quest(id: &'static str, title: &'static str, kind: QuestKind, goal: u32) -> QuestDef {
    QuestDef { id, title, kind, goal, gold: 4000, xp: 9000, pass_xp: 5000 }
}

macro_rules! season {
    ($id:expr, $name:expr, $start:expr, $color:expr, $accent:expr, $mat:expr, $div:expr, $use:expr, $gear:expr, $ch:expr, $ve:expr, $q:expr) => {
        SeasonDef { id: $id, name: $name, start: $start, color: $color, accent: $accent, mat: $mat, mat_div: $div, consumable: $use, gear: $gear,
            skin_char: $ch, skin_vehicle: $ve, quest: $q }
    };
}

pub const SEASONS: &[SeasonDef] = &[
    season!(2, "Buz Kıran", "2027-01-01", 0x5FC8FF, 0xE8FAFF, "ice_shard", 1, "frozen_fish", "boots_titan", "sk_s02", "vs_s02",
        quest("sq_s02", "40 Tank Zombi Öldür", QuestKind::KillType(5), 40)),
    season!(3, "Kurt Kışı", "2027-02-01", 0x9AA8C8, 0xF2F6FF, "dried_hide", 1, "food", "w_katana", "sk_s03", "vs_s03",
        quest("sq_s03", "250 Zombi Köpek Öldür", QuestKind::KillType(2), 250)),
    season!(4, "Zehir Baharı", "2027-03-01", 0x7ED83A, 0xE4FF8A, "toxic", 1, "antidote", "neck_dark", "sk_s04", "vs_s04",
        quest("sq_s04", "200 Toksik Zombi Öldür", QuestKind::KillType(3), 200)),
    season!(5, "Küllerin Uyanışı", "2027-04-01", 0xE0622A, 0xFFC27A, "scorched_resin", 1, "potion_heal", "w_effigy", "sk_s05", "vs_s05",
        quest("sq_s05", "500 Koşucu Zombi Öldür", QuestKind::KillType(1), 500)),
    season!(6, "Demir Yağmuru", "2027-05-01", 0x7F93A6, 0xD8E6F2, "powder_pouch", 1, "medkit", "w_sniper", "sk_s06", "vs_s06",
        quest("sq_s06", "300 Asker Etkisiz Hale Getir", QuestKind::Soldier, 300)),
    season!(7, "Çöl Fırtınası", "2027-06-01", 0xE0B050, 0xFFF0B8, "scorpion_venom", 1, "energy", "w_uzi", "sk_s07", "vs_s07",
        quest("sq_s07", "30.000 Altın Kazan", QuestKind::Gold, 30_000)),
    season!(8, "Kızgın Asfalt", "2027-07-01", 0xFF4A3A, 0xFFD23A, "electronics", 1, "potion_speed", "w_rpg", "sk_s08", "vs_s08",
        quest("sq_s08", "1.000 Aylak Zombi Öldür", QuestKind::KillType(0), 1000)),
    season!(9, "Titanların Gazabı", "2027-08-01", 0xC8782A, 0xFFE07A, "titan_shard", 2, "potion_power", "jacket_titan", "sk_s09", "vs_s09",
        quest("sq_s09", "12 Titan Yen", QuestKind::KillType(7), 12)),
    season!(10, "Hurda Krallığı", "2027-09-01", 0xB06A3A, 0x7FE0C8, "gear", 1, "energy", "w_ak47", "sk_s10", "vs_s10",
        quest("sq_s10", "200 Eşya Üret", QuestKind::Craft, 200)),
    season!(11, "Karanlık Hasat", "2027-10-01", 0x9A4AE0, 0xFF9A3A, "dark_crystal", 1, "potion_heal", "ring_titan", "sk_s11", "vs_s11",
        quest("sq_s11", "200 Karanlık Zombi Öldür", QuestKind::KillType(4), 200)),
    season!(12, "Kara Bataklık", "2027-11-01", 0x2F9A78, 0xB8F0A0, "bog_iron", 1, "antidote", "pants_titan", "sk_s12", "vs_s12",
        quest("sq_s12", "25 Gizemli Zombi Öldür", QuestKind::KillType(6), 25)),
    season!(13, "Son Gece", "2027-12-01", 0x3A5AE0, 0xFFD86A, "gold_watch", 2, "potion_power", "helm_titan", "sk_s13", "vs_s13",
        quest("sq_s13", "2.500 Zombi Öldür", QuestKind::Kill, 2500)),
];

/// Her sezonda ortak olan yedi görev: bir aya göre ölçülü (Sezon 1'in hedefleri 11 haftalıktı).
pub const MONTH_QUESTS: &[QuestDef] = &[
    QuestDef { id: "sm_kill", title: "1.200 Zombi Öldür", kind: QuestKind::Kill, goal: 1200, gold: 3000, xp: 6000, pass_xp: 4000 },
    QuestDef { id: "sm_titan", title: "5 Titan Yen", kind: QuestKind::KillType(7), goal: 5, gold: 3000, xp: 8000, pass_xp: 5000 },
    QuestDef { id: "sm_base", title: "8 Devlet Üssü Ele Geçir", kind: QuestKind::BaseCap, goal: 8, gold: 3000, xp: 7000, pass_xp: 5000 },
    QuestDef { id: "sm_soldier", title: "120 Asker Etkisiz Bırak", kind: QuestKind::Soldier, goal: 120, gold: 3000, xp: 7000, pass_xp: 4000 },
    QuestDef { id: "sm_craft", title: "80 Eşya Üret", kind: QuestKind::Craft, goal: 80, gold: 3000, xp: 5000, pass_xp: 3000 },
    QuestDef { id: "sm_chop", title: "400 Ağaç Kes", kind: QuestKind::Chop, goal: 400, gold: 3000, xp: 5000, pass_xp: 3000 },
    QuestDef { id: "sm_mine", title: "150 Kaya Kır", kind: QuestKind::Mine, goal: 150, gold: 3000, xp: 5000, pass_xp: 3000 },
];

/// (kademe, ücretsiz, premium): `@mat`, `@use`, `@gear`, `@char`, `@veh` sezonun eşyasıyla dolar.
const TRACK: &[(u32, &str, &str)] = &[
    (1, "gold:500", "char_card:4"),
    (2, "@use:5", "char_card:3"),
    (3, "food:5", "gem:40"),
    (4, "char_card:1", "potion_heal:5"),
    (5, "gem:15", "chest_iron:2"),
    (6, "gold:1000", "char_card:3"),
    (7, "medkit:3", "gem:60"),
    (8, "char_card:1", "@mat:6"),
    (9, "gold:1500", "char_card:4"),
    (10, "gem:25", "chest_military:1"),
    (11, "@mat:4", "gem:80"),
    (12, "char_card:1", "potion_power:5"),
    (13, "gold:2000", "char_card:4"),
    (14, "medkit:5", "gem:90"),
    (15, "gem:30", "chest_military:2"),
    (16, "char_card:2", "@mat:10"),
    (17, "gold:2500", "gem:100"),
    (18, "@use:5", "char_card:4"),
    (19, "char_card:2", "@veh"),
    (20, "gem:35", "chest_military:3"),
    (21, "gold:3000", "gem:120"),
    (22, "potion_power:3", "char_card:4"),
    (23, "char_card:2", "titan_shard:3"),
    (24, "gold:3500", "gem:130"),
    (25, "gem:45", "@char"),
    (26, "titan_shard:2", "char_card:4"),
    (27, "gold:4000", "gem:140"),
    (28, "char_card:3", "@gear:1"),
    (29, "medkit:5", "gem:140"),
    (30, "chest_military:3", "gem:200"),
];

pub fn season(id: u32) -> Option<&'static SeasonDef> {
    SEASONS.iter().find(|s| s.id == id)
}

/// Sezonun ödül yolu. Sezon 1 (ve bilinmeyen sezon) eski tabloyu kullanır.
pub fn rewards(id: u32) -> Vec<(u32, String, String)> {
    let Some(s) = season(id) else {
        return PASS_REWARDS.iter().map(|(t, a, b)| (*t, a.to_string(), b.to_string())).collect();
    };
    let fill = |r: &str| -> String {
        let (k, n) = r.split_once(':').unwrap_or((r, "1"));
        match k {
            "@mat" => format!("{}:{}", s.mat, (n.parse::<u32>().unwrap_or(1) / s.mat_div).max(1)),
            "@use" => format!("{}:{n}", s.consumable),
            "@gear" => format!("{}:{n}", s.gear),
            "@char" => format!("skin:{}", s.skin_char),
            "@veh" => format!("skin:{}", s.skin_vehicle),
            _ => r.to_string(),
        }
    };
    TRACK.iter().map(|(t, a, b)| (*t, fill(a), fill(b))).collect()
}

/// Kademe başı XP. Sezon 1: 1.000 / 2.000 / 5.000 (toplam 80.000). Aylık sezonlar: 1.000 / 1.500 / 2.500 (toplam 50.000).
pub fn tier_xp(id: u32, tier: u32) -> u32 {
    let monthly = season(id).is_some();
    match tier {
        0..=10 => 1000,
        11..=20 if monthly => 1500,
        11..=20 => 2000,
        _ if monthly => 2500,
        _ => 5000,
    }
}

/// Bu kademeye ulaşmak için gereken toplam XP (supabase `_zx_pass_xp_for` ile aynı)
pub fn xp_for(id: u32, tier: u32) -> u32 {
    (1..=tier.min(PASS_TIERS)).map(|t| tier_xp(id, t)).sum()
}

/// Sezonun görevleri: yedi ortak görev ve sezona özel görev (Sezon 1: eski liste)
pub fn quest_ids(id: u32) -> Vec<&'static str> {
    match season(id) {
        Some(s) => MONTH_QUESTS.iter().map(|q| q.id).chain([s.quest.id]).collect(),
        None => SEASON_QUESTS.iter().map(|q| q.id).collect(),
    }
}

/// Kimliğiyle sezon görevi (bütün sezonlar)
pub fn season_quest(id: &str) -> Option<&'static QuestDef> {
    SEASON_QUESTS.iter().chain(MONTH_QUESTS).chain(SEASONS.iter().map(|s| &s.quest)).find(|q| q.id == id)
}

macro_rules! season_skins {
    ($(($n:expr, $ch:expr, $ve:expr, $name:expr)),* $(,)?) => {
        &[$(
            SkinDef { id: $ch, name: $name, kind: "char", rarity: 3, desc: "Sezon biletine özel karakter kaplaması.", season: $n },
            SkinDef { id: $ve, name: $name, kind: "vehicle", rarity: 3, desc: "Sezon biletine özel araç boyası.", season: $n },
        )*]
    };
}

/// Sezon bileti görünümleri; sandıktan çıkmaz
pub const SEASON_SKINS: &[SkinDef] = season_skins![
    (2, "sk_s02", "vs_s02", "Buz Kıran"),
    (3, "sk_s03", "vs_s03", "Kurt Kışı"),
    (4, "sk_s04", "vs_s04", "Zehir Baharı"),
    (5, "sk_s05", "vs_s05", "Küllerin Uyanışı"),
    (6, "sk_s06", "vs_s06", "Demir Yağmuru"),
    (7, "sk_s07", "vs_s07", "Çöl Fırtınası"),
    (8, "sk_s08", "vs_s08", "Kızgın Asfalt"),
    (9, "sk_s09", "vs_s09", "Titanların Gazabı"),
    (10, "sk_s10", "vs_s10", "Hurda Krallığı"),
    (11, "sk_s11", "vs_s11", "Karanlık Hasat"),
    (12, "sk_s12", "vs_s12", "Kara Bataklık"),
    (13, "sk_s13", "vs_s13", "Son Gece"),
];

pub fn all_skins() -> impl Iterator<Item = &'static SkinDef> {
    SKINS.iter().chain(SEASON_SKINS)
}

#[cfg(test)]
mod tests {
    use super::*;
    use crate::data::{item_in_game, item_index, ItemKind, ITEMS};

    #[test]
    fn twelve_monthly_seasons() {
        assert_eq!(SEASONS.len(), 12);
        for (i, s) in SEASONS.iter().enumerate() {
            assert_eq!(s.id, i as u32 + 2);
            assert_eq!(s.start, format!("2027-{:02}-01", i + 1));
            assert!(SEASONS[..i].iter().all(|o| o.name != s.name && o.quest.id != s.quest.id && o.gear != s.gear && o.color != s.color));
            for (id, kind) in [(s.skin_char, "char"), (s.skin_vehicle, "vehicle")] {
                let k = SEASON_SKINS.iter().find(|k| k.id == id).unwrap();
                assert_eq!((k.kind, k.season, k.name), (kind, s.id, s.name));
            }
        }
    }

    #[test]
    fn every_reward_exists() {
        for s in SEASONS {
            let r = rewards(s.id);
            assert_eq!(r.len() as u32, PASS_TIERS);
            for (i, (t, a, b)) in r.iter().enumerate() {
                assert_eq!(*t, i as u32 + 1);
                for x in [a, b] {
                    let (k, n) = x.split_once(':').unwrap();
                    match k {
                        "gold" | "gem" => assert!(n.parse::<u32>().unwrap() > 0),
                        "skin" => assert!(all_skins().any(|k| k.id == n), "{x}"),
                        _ => {
                            assert!(item_index(k).is_some() && item_in_game(k), "{x}");
                            assert!(!matches!(ITEMS[item_index(k).unwrap()].kind, ItemKind::Ammo | ItemKind::Cloak), "{x}");
                            assert!(n.parse::<u32>().unwrap() > 0);
                        }
                    }
                }
            }
        }
    }

    /// Elmaslı kademeler her sezonda Sezon 1 ile aynı olmalı (sunucu tek tabloyla onaylar)
    #[test]
    fn gem_tiers_match_every_season() {
        let gems = |id: u32| rewards(id).into_iter().map(|(t, a, b)| (t, a.starts_with("gem:").then_some(a), b.starts_with("gem:").then_some(b))).collect::<Vec<_>>();
        for s in SEASONS {
            assert_eq!(gems(s.id), gems(1), "sezon {}", s.id);
        }
    }

    #[test]
    fn quests_are_unique_and_possible() {
        for s in SEASONS {
            let ids = quest_ids(s.id);
            assert_eq!(ids.len(), 8);
            for id in ids {
                let q = season_quest(id).unwrap();
                // V21: haritada sandık kalmadı, sandık açma görevi bitirilemez
                assert!(q.kind != QuestKind::Crate, "{id}");
            }
        }
        assert_eq!(xp_for(1, 30), 80_000);
        assert_eq!(xp_for(2, 30), 50_000);
        // görevlerin tamamı bileti tek başına bitirmez, ama yarısından fazlasını verir
        let total: u32 = quest_ids(2).iter().map(|i| season_quest(i).unwrap().pass_xp).sum();
        assert!((25_000..50_000).contains(&total), "{total}");
    }

    fn sql(name: &str) -> String {
        std::fs::read_to_string(format!("{}/../../supabase/migrations/{name}", env!("CARGO_MANIFEST_DIR"))).unwrap()
    }

    /// Sunucudaki sezon tablosu ve bilet eşikleri buradakiyle aynı (ad, başlangıç, elmaslı kademeler, kaplamalar)
    #[test]
    fn sql_matches() {
        let q = sql("20261222_seasons_2027.sql");
        for s in SEASONS {
            let row = format!("({}, 'Sezon {}: {}', '{} 00:00+03'", s.id, s.id, s.name, s.start);
            assert!(q.contains(&row), "{row}");
        }
        assert!(q.contains("* 1000 + greatest(least(p_tier, 20) - 10, 0) * 1500 + greatest(least(p_tier, 30) - 20, 0) * 2500"));
        assert_eq!((tier_xp(2, 10), tier_xp(2, 20), tier_xp(2, 30)), (1000, 1500, 2500));
        let gems = &q[q.find("function public._zx_pass_gems").unwrap()..];
        let gems = &gems[..gems.find("$$;").unwrap()];
        let (premium, free) = gems.split_once("\n  else").unwrap();
        for (t, a, b) in rewards(2) {
            for (r, part) in [(a, free), (b, premium)] {
                if let Some(n) = r.strip_prefix("gem:") {
                    assert!(part.contains(&format!("when {t} then {n}")), "kademe {t}: {n} elmas");
                }
                match r.strip_prefix("skin:") {
                    Some(k) if k.starts_with("vs_") => assert!(part == premium && q.contains(&format!("when {t} then 'vs_s'"))),
                    Some(_) => assert!(part == premium && q.contains(&format!("when {t} then 'sk_s'"))),
                    None => {}
                }
            }
        }
    }

    /// Sunucunun eşya tablosu (takas, klan deposu) kayıttaki sıra numaralarıyla aynı. Yeni eşya listenin SONUNA eklenir
    /// ve yeni bir göçle game_items'a yazılır.
    #[test]
    fn sql_items_match() {
        let Some(q) = std::fs::read_dir(concat!(env!("CARGO_MANIFEST_DIR"), "/../../supabase/migrations")).unwrap()
            .filter_map(|f| std::fs::read_to_string(f.unwrap().path()).ok()).find(|q| q.contains("insert into public.game_items")) else { return };
        for (i, d) in ITEMS.iter().enumerate() {
            assert!(q.contains(&format!("({i}, '{}')", d.id)), "{i} {}", d.id);
        }
    }
}
