//! Kahramanlar: seviyeyle kampa katılırlar, onlarla oynadıkça gelişirler ve her birinin beş bölümlük kendi hikâyesi vardır.

use crate::data::{self, ZKind, CHARACTERS, CHAR_CARDS_PER_LEVEL, CHAR_MAX_CARDS};
use crate::game::*;
use crate::story::{Ev, Goal, N_MECHANIC};
use crate::world::Zone;
use crate::Progress;
use serde::{Deserialize, Serialize};
use serde_json::{json, Value};

/// Kahramanın kampa katıldığı oyuncu seviyesi
pub const JOIN: [u32; 4] = [1, 8, 16, 26];
/// Bölümlerin açıldığı kahraman seviyesi
pub const OPENS: [u32; 5] = [2, 4, 6, 8, 10];
/// Bir gelişim puanı için gereken av ağırlığı (sıradan zombi 1, tank 3, patron 40)
const HUNT: u32 = 10;
/// Günlük avın ve her bölümün verdiği puan
pub const DAILY_POINTS: u32 = 5;
const CHAPTER_POINTS: u32 = 10;
/// En üst seviyeden sonra bir puanın elmas karşılığı
const SPARE_GEMS: u32 = 2;

pub struct Chapter {
    pub title: &'static str,
    pub hint: &'static str,
    pub goal: Goal,
    pub count: u32,
}

const fn ch(title: &'static str, hint: &'static str, goal: Goal, count: u32) -> Chapter {
    Chapter {
        title,
        hint,
        goal,
        count,
    }
}

/// Bölüm bitince oynayan sahnenin adı kahramanın kimliği ve bölüm numarasıdır (Scenes.txt)
pub const TALES: [[Chapter; 5]; 4] = [
    [
        ch(
            "Unutulan Adımlar",
            "Kael ile 15 kez takla at",
            Goal::Roll,
            15,
        ),
        ch(
            "Üç Düğüm",
            "Kael ile 15 Karanlık Zombi öldür",
            Goal::KillKind(ZKind::Dark),
            15,
        ),
        ch(
            "Boş Tapınak",
            "Kael ile Eski Arena'ya git",
            Goal::Reach("arena_post"),
            1,
        ),
        ch(
            "Kiralık Gölgeler",
            "Kael ile 30 üs askerini etkisiz hale getir",
            Goal::Soldier,
            30,
        ),
        ch(
            "Yirmi Dokuz İsim",
            "Kael ile Gizemli Ağaç'a dön",
            Goal::Reach("tree"),
            1,
        ),
    ],
    [
        ch(
            "Islık",
            "Lyra ile 25 Koşucu öldür",
            Goal::KillKind(ZKind::Runner),
            25,
        ),
        ch(
            "Kırmızı Bere",
            "Lyra ile yerden 30 ganimet topla",
            Goal::Loot,
            30,
        ),
        ch(
            "Konvoyun Listesi",
            "Lyra ile Batık Konvoy'a git",
            Goal::Reach("wreck"),
            1,
        ),
        ch(
            "Kumdaki Oklar",
            "Lyra ile Çöl Otoyolu'nda 80 zombi öldür",
            Goal::Kill(Some(Zone::Desert)),
            80,
        ),
        ch(
            "Üç Taş",
            "Lyra ile Liman Karakolu'na git",
            Goal::Reach("harbor_post"),
            1,
        ),
    ],
    [
        ch("Zırhın İçindeki Ses", "Vex ile 25 kaya kır", Goal::Mine, 25),
        ch(
            "Boş Göğüslük",
            "Vex ile Tamirci Viktor'a uğra",
            Goal::Talk(N_MECHANIC),
            1,
        ),
        ch(
            "Bir Önceki Numara",
            "Vex ile 20 Tank öldür",
            Goal::KillKind(ZKind::Tank),
            20,
        ),
        ch(
            "Taşıyan",
            "Vex ile Demir Hangar'a git",
            Goal::Reach("hangar"),
            1,
        ),
        ch(
            "Devir Teslim",
            "Vex ile 60 üs askerini etkisiz hale getir",
            Goal::Soldier,
            60,
        ),
    ],
    [
        ch(
            "Dördüncü Damla",
            "Morvath ile 25 Toksik Zombi öldür",
            Goal::KillKind(ZKind::Toxic),
            25,
        ),
        ch(
            "Islak Mürekkep",
            "Morvath ile Zehirli Kaynak'a git",
            Goal::Reach("spring"),
            1,
        ),
        ch(
            "Yarım Tarif",
            "Morvath ile 5 panzehir üret",
            Goal::Craft("antidote"),
            5,
        ),
        ch(
            "İki Fincan",
            "Morvath ile Kara Bataklık'ta 80 zombi öldür",
            Goal::Kill(Some(Zone::BlackSwamp)),
            80,
        ),
        ch(
            "Soğuk Çay",
            "Morvath ile Kök Ocağı'na git",
            Goal::Reach("mire"),
            1,
        ),
    ],
];

/// Hikâyesi biten kahramanın unvanı
pub const TITLES: [&str; 4] = ["tag_kael", "tag_lyra", "tag_vex", "tag_morvath"];

#[derive(Clone, Debug, Default, Serialize, Deserialize)]
#[serde(default)]
pub struct Heroes {
    /// sıradaki gelişim puanına kadar biriken av
    pub hunt: [u32; 4],
    /// biten bölüm sayısı ve sıradaki bölümün ilerlemesi
    pub tale: [u8; 4],
    pub n: [u32; 4],
}

impl Progress {
    /// Kahramana gelişim puanı ekler; en üst seviyedeyse elmas karşılığını döner (cüzdana da ekler)
    pub fn hero_points(&mut self, i: usize, points: u32) -> u32 {
        let room = CHAR_MAX_CARDS.saturating_sub(self.char_cards[i]);
        self.char_cards[i] += points.min(room);
        let gems = points.saturating_sub(room) * SPARE_GEMS;
        self.gems += gems;
        self.sync_chars();
        gems
    }

    /// Hikâyesi biten kahraman yeteneğini beşte bir daha sık kullanır
    pub fn hero_cooldown(&self) -> f32 {
        if self.heroes.tale[self.character.min(3)] >= 5 {
            0.8
        } else {
            1.0
        }
    }

    /// Kahramanın açık bölümü (seviyesi yetmiyorsa ya da hikâye bittiyse yok)
    pub fn chapter(&self, i: usize) -> Option<&'static Chapter> {
        let step = self.heroes.tale[i] as usize;
        (step < 5 && self.unlocked[i] && self.char_level[i] >= OPENS[step]).then(|| &TALES[i][step])
    }

    pub fn heroes_json(&self, day: u32) -> Value {
        let cd = &self.char_daily;
        let list: Vec<Value> = CHARACTERS
            .iter()
            .enumerate()
            .map(|(i, c)| {
                let (level, points) = (self.char_level[i], self.char_cards[i]);
                let kills = if cd.day == day { cd.kills[i] } else { 0 };
                let step = self.heroes.tale[i] as usize;
                let tale: Vec<Value> = TALES[i]
                    .iter()
                    .enumerate()
                    .map(|(k, t)| {
                        json!({ "title": t.title, "hint": t.hint, "goal": t.count, "level": OPENS[k], "done": k < step,
                                "open": k == step && level >= OPENS[k], "n": if k == step { self.heroes.n[i] } else { 0 }, "scene": format!("{}_{}", c.id, k + 1) })
                    })
                    .collect();
                json!({ "i": i, "id": c.id, "name": c.name, "class": c.class, "desc": c.desc, "ability": c.ability, "ability_desc": c.ability_desc,
                        "rarity": c.rarity, "perks": c.perks, "unlocked": self.unlocked[i], "join": JOIN[i], "level": level,
                        "into": if points == 0 { 0 } else { (points - 1) % CHAR_CARDS_PER_LEVEL }, "per_level": CHAR_CARDS_PER_LEVEL,
                        "selected": self.character == i, "tale": tale,
                        "stats": data::char_stats(i, level.max(1)).into_iter().map(|(k, v)| json!([k, v])).collect::<Vec<_>>(),
                        "stats_max": data::char_stats(i, 10).into_iter().map(|(k, v)| json!([k, v])).collect::<Vec<_>>(),
                        "daily": { "kills": kills.min(data::CHAR_DAILY_KILLS), "goal": data::CHAR_DAILY_KILLS, "claimed": cd.day == day && cd.claimed[i], "points": DAILY_POINTS } })
            })
            .collect();
        json!({ "chars": list, "gold": self.gold, "gems": self.gems, "level": self.level })
    }
}

impl Game {
    /// Seçili kahramanla yapılan av: günlük hedef ve gelişim
    pub(crate) fn hero_kill(&mut self, kind: ZKind, boss: bool) {
        self.progress.char_daily_kill(self.day_index);
        let i = self.progress.character.min(3);
        let hunt = &mut self.progress.heroes.hunt[i];
        *hunt += if boss {
            40
        } else if kind == ZKind::Tank {
            3
        } else {
            1
        };
        let points = *hunt / HUNT;
        *hunt %= HUNT;
        if points > 0 && self.progress.char_cards[i] < CHAR_MAX_CARDS {
            self.hero_gain(i, points);
        }
    }

    pub(crate) fn hero_gain(&mut self, i: usize, points: u32) -> u32 {
        let level = self.progress.char_level[i];
        let gems = self.progress.hero_points(i, points);
        let now = self.progress.char_level[i];
        if now > level {
            self.events.push(Event::CharLevel { level: now });
            if OPENS.contains(&now) && i == self.progress.character {
                let title = self.progress.chapter(i).map_or("", |c| c.title);
                if !title.is_empty() {
                    self.msg(format!(
                        "{} yeni bir şey hatırladı: {title}",
                        CHARACTERS[i].name
                    ));
                }
            }
        }
        gems
    }

    /// Oyuncu seviyesi yeten kahramanlar kampa katılır
    pub(crate) fn hero_join(&mut self) {
        for i in 1..4 {
            if self.progress.char_cards[i] == 0 && self.progress.level >= JOIN[i] {
                self.progress.char_cards[i] = 1;
                self.progress.sync_chars();
                self.msg(format!(
                    "{} kampa katıldı! Lobide Kahraman ekranından seçebilirsin.",
                    CHARACTERS[i].name
                ));
            }
        }
    }

    pub(crate) fn hero_event(&mut self, ev: Ev) {
        let i = self.progress.character.min(3);
        if self
            .progress
            .chapter(i)
            .is_some_and(|c| self.goal_hit(c.goal, ev))
        {
            self.hero_step(i);
        }
    }

    pub(crate) fn hero_reach(&mut self) {
        let i = self.progress.character.min(3);
        if let Some(Goal::Reach(id)) = self.progress.chapter(i).map(|c| c.goal) {
            if self.at_landmark(id) {
                self.hero_step(i);
            }
        }
    }

    fn hero_step(&mut self, i: usize) {
        let Some(chapter) = self.progress.chapter(i) else {
            return;
        };
        let h = &mut self.progress.heroes;
        h.n[i] += 1;
        if h.n[i] < chapter.count {
            return;
        }
        h.n[i] = 0;
        h.tale[i] += 1;
        let step = h.tale[i];
        self.events.push(Event::Quest {
            title: format!("{}: {}", CHARACTERS[i].name, chapter.title),
        });
        self.queue_scene(TALE_SCENES[i][step as usize - 1]);
        self.hero_gain(i, CHAPTER_POINTS);
        self.earn_gold(200 * step as u32);
        if step == 5 {
            if !self.progress.cosmetics.iter().any(|c| c == TITLES[i]) {
                self.progress.cosmetics.push(TITLES[i].into());
            }
            self.msg(format!(
                "{} hikâyesini tamamladı: yeteneği %20 daha sık ve yeni unvanı hazır.",
                CHARACTERS[i].name
            ));
        }
    }

    /// Takipçi satırı: seçili kahramanın açık bölümü
    pub(crate) fn hero_quest(&self) -> Option<(&'static Chapter, u32)> {
        let i = self.progress.character.min(3);
        self.progress
            .chapter(i)
            .map(|c| (c, self.progress.heroes.n[i]))
    }
}

const TALE_SCENES: [[&str; 5]; 4] = [
    ["kaan_1", "kaan_2", "kaan_3", "kaan_4", "kaan_5"],
    [
        "tracker_1",
        "tracker_2",
        "tracker_3",
        "tracker_4",
        "tracker_5",
    ],
    [
        "guardian_1",
        "guardian_2",
        "guardian_3",
        "guardian_4",
        "guardian_5",
    ],
    ["shadow_1", "shadow_2", "shadow_3", "shadow_4", "shadow_5"],
];

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn looks_have_one_open_price() {
        let mut g = Game::new(5, Progress::default(), 1);
        g.progress.gems = 700;
        let buy =
            |g: &mut Game, id: &str| g.command(&format!(r#"{{"cmd":"skin_buy","id":"{id}"}}"#));
        assert!(
            !buy(&mut g, "sk_s02").contains("\"ok\":true"),
            "sezon kaplaması satılmaz"
        );
        assert!(buy(&mut g, "sk_gold").contains("\"ok\":true"));
        assert_eq!(
            (g.progress.gems, g.progress.skin_char.as_str()),
            (100, "sk_gold")
        );
        assert!(
            !buy(&mut g, "sk_gold").contains("\"ok\":true"),
            "aynısı iki kez alınmaz"
        );
        assert!(
            !buy(&mut g, "vs_neon").contains("\"ok\":true"),
            "elmas yetmez"
        );
        assert_eq!(g.progress.gems, 100);
    }

    #[test]
    fn heroes_join_grow_and_finish_their_tales() {
        let mut g = Game::new(5, Progress::default(), 1);
        g.progress.level = 26;
        g.hero_join();
        assert_eq!(g.progress.unlocked, [true; 4]);
        for i in 0..4 {
            g.progress.character = i;
            assert!(g.progress.chapter(i).is_none());
            // 10 av 1 puandır; 225 puan en üst seviyedir
            for _ in 0..2250 {
                g.hero_kill(ZKind::Walker, false);
            }
            assert_eq!(g.progress.char_level[i], 10);
            for step in 0..5 {
                let c = g.progress.chapter(i).unwrap();
                for _ in 0..c.count {
                    match c.goal {
                        Goal::Reach(id) => {
                            (g.player.x, g.player.y) = crate::world::landmark(id).pos();
                            g.hero_reach();
                        }
                        Goal::Roll => g.hero_event(Ev::Roll),
                        Goal::Mine => g.hero_event(Ev::Mine),
                        Goal::Loot => g.hero_event(Ev::Loot),
                        Goal::Soldier => g.hero_event(Ev::Soldier),
                        Goal::Talk(k) => g.hero_event(Ev::Talk(k)),
                        Goal::Craft(id) => g.hero_event(Ev::Craft(id)),
                        Goal::KillKind(kind) => g.hero_event(Ev::Kill {
                            kind,
                            x: 0.0,
                            y: 0.0,
                        }),
                        Goal::Kill(_) => {
                            let place = if i == 1 { "wreck" } else { "mire" };
                            let (x, y) = crate::world::landmark(place).pos();
                            g.hero_event(Ev::Kill {
                                kind: ZKind::Walker,
                                x,
                                y,
                            });
                        }
                        _ => unreachable!(),
                    }
                }
                assert_eq!(g.progress.heroes.tale[i], step + 1, "{}", c.title);
            }
            assert_eq!(g.progress.hero_cooldown(), 0.8);
        }
        assert!(TITLES
            .iter()
            .all(|t| data::COSMETICS.iter().any(|c| c.id == *t)
                && g.progress.cosmetics.iter().any(|c| c == t)));
    }
}
