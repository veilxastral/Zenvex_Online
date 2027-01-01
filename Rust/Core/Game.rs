//! V2 oyun durumu ve ana döngü.
use crate::data::{self, WeaponClass, ZKind, PX_PER_M, WEAPONS};
use crate::ground::Textures;
use crate::progress::{Progress, CITY_LEVEL};
use crate::rng::Rng;
use crate::world::{self, World};
#[allow(unused_imports)]
use crate::Hyp;
use serde::Serialize;
use std::f32::consts::{FRAC_PI_4, TAU};

// ---- kahraman animasyonları (assetgen/character2.HERO_ANIMS sırası)
pub const A_IDLE: u8 = 0;
pub const A_WALK: u8 = 1;
pub const A_RUN: u8 = 2;
pub const A_PUNCH: u8 = 3;
pub const A_MELEE: u8 = 4;
pub const A_PISTOL_IDLE: u8 = 5;
pub const A_PISTOL_WALK: u8 = 6;
pub const A_RIFLE_IDLE: u8 = 7;
pub const A_RIFLE_WALK: u8 = 8;
pub const A_CAST: u8 = 9;
pub const A_HURT: u8 = 10;
pub const A_DEATH: u8 = 11;
pub const A_RIDE: u8 = 12;
pub const A_ROLL: u8 = 13;
pub const A_KNOCK: u8 = 14;
pub const A_GETUP: u8 = 15;
// V10 elle çizilmiş etkileşim pozları (oyuncu dururken oynar; hareket ya da saldırı keser)
pub const A_PICKUP: u8 = 16;
pub const A_CHOP: u8 = 17;
/// Ağaç kesme ve kaya kırma animasyonunun döngüsü (sn) ve aletin gövdeye indiği an (döngü oranı); zenvex_r3d ile aynı
pub const GATHER_CYCLE: f32 = 0.55;
/// çizici (r3d) kesme/kırma hareketini 0,9 sn'lik döngüyle oynatır; anim_state saati buna ölçekler
const GATHER_ANIM: f32 = 0.9;
pub const GATHER_IMPACT: f32 = 0.40;
pub const A_MINE: u8 = 18;
pub const A_OPEN: u8 = 19;
pub const A_DRINK: u8 = 20;
pub const A_CHEER: u8 = 21;
pub const A_POINT: u8 = 22;
/// yalnız çizim/ağ (3B): ayakta ateş (geri tepme) ve şarjör değiştirme; saat faz (0..1)
pub const A_FIRE: u8 = 40;
pub const A_RELOAD: u8 = 41;
// zombi animasyonları
pub const Z_IDLE: u8 = 0;
pub const Z_WALK: u8 = 1;
pub const Z_ATTACK: u8 = 2;
pub const Z_HURT: u8 = 3;
pub const Z_DEATH: u8 = 4;
/// V13 Magma Titan: iki elle yere vurma ve ateş püskürtme
pub const Z_SLAM: u8 = 5;
pub const Z_BREATH: u8 = 6;

// ---- çizim listesi
pub const STRIDE: usize = 12;
/// takla süresi (sn) ve karanlık aura yarıçapı (px)
pub const ROLL_TIME: f32 = 0.32;
/// Oyuncu hızları (px/sn): yürüme 1.25 m/sn, koşu 3.1 m/sn
pub const WALK_SPEED: f32 = 1.25 * PX_PER_M;
pub const RUN_SPEED: f32 = 3.1 * PX_PER_M;
/// Ağır vuruşun dolma süresi, iki ağır vuruş arası bekleme ve taklada "tam zamanında" sayılan ilk an (sn)
pub const CHARGE: f32 = 0.4;
pub const HEAVY_CD: f32 = 1.6;
const SLIP: f32 = 0.28;
pub const AURA_R: f32 = 190.0;
pub const D_STATIC: f32 = 0.0;
pub const D_HUMAN: f32 = 1.0;
pub const D_ZOMBIE: f32 = 2.0;
pub const D_DROP: f32 = 3.0;
pub const D_PROJ: f32 = 4.0;
pub const D_VEHICLE: f32 = 5.0;
pub const D_DRONE: f32 = 6.0;
pub const D_AREA: f32 = 7.0;

pub fn m(v: f32) -> f32 {
    v * PX_PER_M
}

pub fn dir_from_vec(x: f32, y: f32) -> u8 {
    let mut a = x.atan2(y);
    if a < 0.0 {
        a += TAU;
    }
    ((a / FRAC_PI_4).round() as i32).rem_euclid(8) as u8
}

pub fn dir_vec(d: u8) -> (f32, f32) {
    let a = d as f32 * FRAC_PI_4;
    (a.sin(), a.cos())
}

#[derive(Clone, Copy, Debug, Default)]
pub struct Input {
    pub move_x: f32,
    pub move_y: f32,
    pub atk_x: f32,
    pub atk_y: f32,
    pub attacking: bool,
    /// parmak saldırı çubuğunda bekliyor: ağır vuruş dolar
    pub charging: bool,
}

/// Ağacın nasıl gittiği: 0 dibinden devrildi, 1 ortasından biçildi, 2 parçalandı
#[derive(Serialize, Clone, Copy, Debug, PartialEq)]
#[serde(into = "u8")]
pub enum Fell {
    Axe,
    Cut,
    Shatter,
}
impl From<Fell> for u8 {
    fn from(f: Fell) -> u8 {
        f as u8
    }
}

/// Devrilmekte olan gövde: yere varınca altındakini ezer
#[derive(Clone, Debug)]
pub struct Falling {
    pub x: f32,
    pub y: f32,
    pub d: f32,
    pub t: f32,
    pub dmg: f32,
}

#[derive(Serialize, Clone, Debug)]
#[serde(tag = "t")]
pub enum Event {
    #[serde(rename = "roll")]
    Roll { x: f32, y: f32 },
    #[serde(rename = "dodge")]
    Dodge { x: f32, y: f32 },
    #[serde(rename = "knock")]
    Knockdown,
    /// ağır vuruş doldu, indi; vuruş tam zamanında taklayla boşa çıktı
    /// destekçi (x, y) arkadaşına (tx, ty) yardım etti; k = data::Aid
    #[serde(rename = "aid")]
    Aid {
        x: f32,
        y: f32,
        tx: f32,
        ty: f32,
        k: u8,
    },
    /// sahne: konuşma satırı, ses, efekt, sarsıntı, bitiş
    #[serde(rename = "say")]
    Say {
        who: &'static str,
        text: &'static str,
        time: f32,
    },
    /// perdenin ortasında büyük yazı
    #[serde(rename = "title")]
    Title { text: &'static str, time: f32 },
    /// katmanlı büyük resim: dünyanın önünü kaplar (Assets/Opening)
    #[serde(rename = "picture")]
    Picture { name: &'static str, time: f32 },
    /// açılışın sürekli arka sesi ve bir kez çalan müziği
    #[serde(rename = "bed")]
    Bed {
        name: &'static str,
        volume: f32,
        time: f32,
    },
    #[serde(rename = "score")]
    Score { name: &'static str, volume: f32 },
    /// haber yayınının bandı: başlık ve altındaki satır
    #[serde(rename = "news")]
    News {
        text: &'static str,
        low: &'static str,
        time: f32,
    },
    /// açılışın sonunda ad sorulur
    #[serde(rename = "name")]
    Name,
    #[serde(rename = "sound")]
    Sound {
        name: &'static str,
        volume: f32,
        pitch: f32,
    },
    #[serde(rename = "effect")]
    Effect {
        name: &'static str,
        x: f32,
        y: f32,
        size: f32,
    },
    #[serde(rename = "quake")]
    Quake { v: f32 },
    #[serde(rename = "sceneend")]
    SceneEnd,
    #[serde(rename = "charged")]
    Charged,
    #[serde(rename = "heavy")]
    Heavy { x: f32, y: f32 },
    #[serde(rename = "slip")]
    Slip { x: f32, y: f32 },
    /// balıkçılık: cast, land, splash, nibble, bite, early, back, miss, hook, perfect, strain, snap, lost, fish, boot, letter, chest, stop
    #[serde(rename = "fish")]
    Fish { k: &'static str, x: f32, y: f32 },
    #[serde(rename = "potion")]
    Potion { kind: u8, item: u16 },
    #[serde(rename = "dmg")]
    Damage { x: f32, y: f32, v: i32, crit: bool },
    #[serde(rename = "pdmg")]
    PlayerDamage { x: f32, y: f32, v: i32 },
    #[serde(rename = "xp")]
    Xp { x: f32, y: f32, v: u32 },
    #[serde(rename = "gold")]
    Gold { x: f32, y: f32, v: u32 },
    #[serde(rename = "pickup")]
    Pickup {
        x: f32,
        y: f32,
        name: String,
        count: u32,
        rarity: u8,
    },
    #[serde(rename = "invfull")]
    InvFull,
    #[serde(rename = "lvl")]
    LevelUp { level: u32, points: u32 },
    #[serde(rename = "clvl")]
    CharLevel { level: u32 },
    #[serde(rename = "hit")]
    Hit { x: f32, y: f32, kind: u8 },
    /// PvP: yerel oyuncu uzak oyuncuya (remotes[k]) vurdu; istemci hedefe iletir
    #[serde(rename = "pvp")]
    PvpHit { k: u32, v: f32, crit: bool },
    #[serde(rename = "treefall")]
    /// i = nesne sırası, s = devrilenin çizimi, d = devrildiği yan (-1 sol, 1 sağ), how = Fell
    TreeFall {
        x: f32,
        y: f32,
        i: u32,
        s: u16,
        d: f32,
        how: Fell,
    },
    /// devrilen gövde yere çarptı (y: gövdenin ortası)
    #[serde(rename = "treeland")]
    TreeLand { x: f32, y: f32 },
    /// savaşta ağaca inen vuruş: gövde sarsılır, kıymık ve yaprak saçılır
    #[serde(rename = "treehit")]
    TreeHit { x: f32, y: f32, d: f32, how: Fell },
    #[serde(rename = "kill")]
    Kill { x: f32, y: f32, z: u8 },
    #[serde(rename = "died")]
    Died,
    #[serde(rename = "swing")]
    Swing,
    #[serde(rename = "shoot")]
    Shoot { x: f32, y: f32, a: f32, w: u8 },
    #[serde(rename = "reload")]
    Reload,
    #[serde(rename = "noammo")]
    NoAmmo,
    #[serde(rename = "explode")]
    Explode { x: f32, y: f32, r: f32 },
    #[serde(rename = "groan")]
    Groan { x: f32, y: f32, z: u8 },
    #[serde(rename = "teleport")]
    Teleport { x: f32, y: f32 },
    #[serde(rename = "toxic")]
    ToxicCloud { x: f32, y: f32 },
    #[serde(rename = "slam")]
    Slam { x: f32, y: f32, r: f32 },
    /// V13 Magma Titan saldırı efekti: a = 0 pençe, 1 yere vurma, 2 ateş püskürtme (tx, ty: hedef)
    #[serde(rename = "magma")]
    Magma {
        x: f32,
        y: f32,
        a: u8,
        tx: f32,
        ty: f32,
    },
    #[serde(rename = "boss")]
    Boss { name: String },
    #[serde(rename = "quest")]
    Quest { title: String },
    #[serde(rename = "zone")]
    ZoneEnter {
        name: String,
        lo: u32,
        hi: u32,
        safe: bool,
    },
    #[serde(rename = "locked")]
    CityLocked,
    /// kule askeri mızrak fırlattı (t: uçuş süresi)
    #[serde(rename = "spear")]
    Spear {
        x1: f32,
        y1: f32,
        x2: f32,
        y2: f32,
        dur: f32,
    },
    /// güvenli bölgeye yaklaşan yaratığa tanrıların yıldırımı
    #[serde(rename = "bolt")]
    Lightning { x: f32, y: f32 },
    #[serde(rename = "doghit")]
    DogHit { x: f32, y: f32, v: i32 },
    #[serde(rename = "drone")]
    DroneShot { x: f32, y: f32 },
    #[serde(rename = "shield")]
    Shield { v: i32 },
    #[serde(rename = "heal")]
    Heal { x: f32, y: f32, v: i32 },
    #[serde(rename = "rage")]
    Rage,
    #[serde(rename = "cloak")]
    Cloak,
    #[serde(rename = "crate")]
    Crate { x: f32, y: f32 },
    #[serde(rename = "car_hit")]
    CarHit { x: f32, y: f32 },
    #[serde(rename = "enter")]
    EnterVehicle { v: u8 },
    #[serde(rename = "exit")]
    ExitVehicle,
    #[serde(rename = "msg")]
    Msg {
        text: String,
        /// uyarı görünümü (iyi haber değil)
        #[serde(skip_serializing_if = "std::ops::Not::not")]
        warn: bool,
    },
    #[serde(rename = "lastbreath")]
    LastBreath,
    #[serde(rename = "step")]
    Step,
    /// ev sahibi: uzak oyuncuya zombi hasarı (i = setRemotes sırası)
    #[serde(rename = "rdmg")]
    RemoteDamage { i: usize, v: i32, poison: bool },
    /// istemci: zombiye vuruş → ev sahibine gönderilir
    #[serde(rename = "zhit")]
    ZHit {
        id: u32,
        dmg: f32,
        kx: f32,
        ky: f32,
        stun: bool,
    },
    /// ev sahibi: uzak oyuncunun öldürdüğü zombi → ödül o oyuncuya
    #[serde(rename = "nkill")]
    NetKill {
        k: i32,
        kind: u8,
        level: u32,
        x: f32,
        y: f32,
    },
    /// V8 devlet üssü: asker atışı (k: 0 M4, 1 keskin nişancı)
    #[serde(rename = "botshot")]
    BotShot {
        x1: f32,
        y1: f32,
        x2: f32,
        y2: f32,
        hit: bool,
        k: u8,
    },
    #[serde(rename = "botdown")]
    BotDown { x: f32, y: f32 },
    /// yeni inen asker 5 sn ölümsüz
    #[serde(rename = "immune")]
    Immune { x: f32, y: f32 },
    /// takviye helikopteri yola çıktı (piste iner)
    #[serde(rename = "heli")]
    Heli { x: f32, y: f32 },
    /// V11 eğitim üssüne hava saldırısı: bomba dur sn içinde (x, y)'ye düşer
    #[serde(rename = "bomb")]
    Bomb { x: f32, y: f32, dur: f32 },
    /// ele geçirme süresi doldu: Kotlin sunucuya bildirir
    #[serde(rename = "basecap")]
    BaseCapture { id: u32 },
}

#[derive(Clone, Debug, Default)]
pub struct Player {
    pub x: f32,
    pub y: f32,
    pub dir: u8,
    pub anim: u8,
    pub anim_t: f32,
    pub hp: f32,
    pub shield: f32,
    pub shield_t: f32,
    pub rage_t: f32,
    /// Gölge'nin Kan Yemini: can çalma +%15, saldırı hızı +%30
    pub oath_t: f32,
    pub cloak_t: f32,
    pub cloak_cd: f32,
    pub energy_t: f32,
    pub food_t: f32,
    pub poison_t: f32,
    pub heal_t: f32,
    pub heal_rate: f32,
    pub atk_cd: f32,
    pub atk_active: bool,
    pub hit_done: bool,
    pub reload_t: f32,
    pub ability_cd: f32,
    pub cast_t: f32,
    pub vehicle: Option<usize>,
    pub dead: bool,
    pub combat_t: f32,
    pub last_breath_cd: f32,
    pub hurt_t: f32,
    /// sendeleme bekleme süresi: art arda vuruşlar (kurşun yağmuru) oyuncuyu kilitlemesin
    pub flinch_cd: f32,
    /// sürekli hasar (zehir birikintisi) için biriken hasar yazısı
    pub dot_acc: f32,
    pub dot_t: f32,
    pub flash_t: f32,
    pub moving: bool,
    pub step_t: f32,
    pub noammo_t: f32,
    pub locked_t: f32,
    pub zone: u8,
    pub god: bool,
    pub one_hit: bool,
    pub speed_cheat: f32,
    // V4
    pub roll_t: f32,
    /// ağır vuruşun dolması (sn), hazır savuruş, tam zamanında takladan sonraki kesin kritik (sn), bu taklada kaçınıldı mı
    pub charge_t: f32,
    /// Sonraki ağır vuruşa kalan süre
    pub heavy_cd: f32,
    pub heavy: bool,
    pub counter_t: f32,
    pub slipped: bool,
    /// yakın dövüş döngü süresi (sn); çizim/ağ için animasyon süresi döngü sayısına çevrilir
    pub atk_period: f32,
    /// ağaca/kayaya yumruk sonrası yavaş tempo
    pub punch_wood_t: f32,
    pub roll_dx: f32,
    pub roll_dy: f32,
    /// takladan sonra hasar almama
    pub iframe_t: f32,
    pub speed_t: f32,
    pub power_t: f32,
    /// iksir beklemeleri: can, hız, güç, panzehir
    pub pot_cd: [f32; 4],
    pub aura_t: f32,
    pub inf_ammo: bool,
    pub no_cd: bool,
    pub invis: bool,
    /// Titan dalgasıyla yere düştü (kalkma animasyonu için)
    pub knocked: bool,
    /// etkileşim pozu (toplama, içme, sevinç...) ve kalan süresi
    pub pose: u8,
    pub pose_t: f32,
}

#[derive(Clone, Copy, Debug, PartialEq, Eq)]
pub enum ZState {
    Wander,
    Notice,
    Chase,
    Attack,
    Hurt,
    Flee,
    Dead,
}

#[derive(Clone, Debug)]
pub struct Zombie {
    /// ağ kimliği (ev sahibi atar)
    pub id: u32,
    /// istemcide ara değerleme hedefi: son anlık görüntü, iki görüntü arası hız ve geldiği an (oyun saati)
    pub snap_x: f32,
    pub snap_y: f32,
    pub snap_vx: f32,
    pub snap_vy: f32,
    pub snap_at: f32,
    pub kind: ZKind,
    pub level: u32,
    pub x: f32,
    pub y: f32,
    pub dir: u8,
    pub state: ZState,
    pub anim: u8,
    pub anim_t: f32,
    pub hp: f32,
    pub max_hp: f32,
    pub tx: f32,
    pub ty: f32,
    pub timer: f32,
    pub attack_cd: f32,
    pub hit_done: bool,
    pub flash_t: f32,
    pub bar_t: f32,
    pub kx: f32,
    pub ky: f32,
    pub alpha: f32,
    pub special_cd: f32,
    pub puddle_t: f32,
    pub decoy: bool,
    pub cloned: bool,
    pub summoned: bool,
    pub enraged: bool,
    pub boss: bool,
    /// doğduğu yer: bölgesinden fazla uzaklaşınca buraya döner
    pub home_x: f32,
    pub home_y: f32,
    /// eve dönüyor (bu sırada kimseyi görmez, canı dolar)
    pub ret: bool,
    /// köpek ısırdıysa bir süre köpeğe odaklanır
    pub dog_aggro: f32,
    /// V13 bölge yaratığı (data::SPECIES indeksi + 1; 0 klasik zombi)
    pub species: u8,
    /// engelin çevresinden dolanma: kalan süre (işareti yanı söyler) ve son denemenin uzunluğu
    pub detour: f32,
    pub detour_len: f32,
    /// destekçiden: kalan kalkan ve öfke süresi; destekçinin kendi beklemesi
    pub guard_t: f32,
    pub fury_t: f32,
    pub aid_cd: f32,
    /// bölge patronu (boss::BOSSES indeksi + 1; 0 sıradan yaratık), aşaması, sıradaki hareketi ve gözden kaybolduğu süre
    pub lord: u8,
    pub phase: u8,
    pub step: u8,
    pub hidden: f32,
}

#[derive(Clone, Debug)]
pub struct Drop {
    pub item: u16,
    pub count: u32,
    /// tekil ekipmanın dayanıklılığı (binde; yere bırakıp almak canı yenilemez)
    pub dur: u16,
    pub x: f32,
    pub y: f32,
    pub age: f32,
    pub pop: f32,
}

#[derive(Clone, Copy, Debug, PartialEq, Eq)]
pub enum ProjKind {
    Bullet = 0,
    Rocket = 1,
    DroneBullet = 2,
    Acid = 3,
    DroneRocket = 4,
}

#[derive(Clone, Debug)]
pub struct Projectile {
    pub kind: ProjKind,
    pub x: f32,
    pub y: f32,
    pub vx: f32,
    pub vy: f32,
    pub dmg: f32,
    pub pierce: u8,
    pub life: f32,
    pub splash: f32,
    pub hostile: bool,
    pub hit: Vec<usize>,
}

#[derive(Clone, Copy, Debug, PartialEq, Eq)]
pub enum AreaKind {
    ToxicPuddle = 0,
    PoisonCloud = 1,
    Heal = 2,
    ShieldFx = 3,
    Shockwave = 4,
    Explosion = 5,
    /// patron izleri: yanan ve donmuş yer
    Fire = 6,
    Ice = 7,
}

#[derive(Clone, Debug)]
pub struct Area {
    pub kind: AreaKind,
    pub x: f32,
    pub y: f32,
    pub r: f32,
    pub life: f32,
    pub max_life: f32,
    pub dps: f32,
    pub hit_done: bool,
}

#[derive(Clone, Debug)]
pub struct Vehicle {
    pub kind: usize,
    pub x: f32,
    pub y: f32,
    pub angle: f32,
    pub speed: f32,
    pub hp: f32,
    pub fuel: f32,
    pub driver: bool,
    pub wrecked: bool,
    /// oyuncunun kendi aracı (anahtarla çağrılan; ikinci kez çağrılınca yeni araç doğmaz, bu yanına gelir)
    pub owned: bool,
}

#[derive(Clone, Debug, Default)]
pub struct Npc {
    pub kind: u8, // 0 kule askeri, 1 tüccar, 2 görevci, 3 doktor, 4 tamirci, 5 köpek eğitmeni, 6 rehber
    pub x: f32,
    pub y: f32,
    pub dir: u8,
    pub cd: f32,
    pub anim_t: f32,
    /// kule askeri: havadaki mızrağın çarpmasına kalan süre ve hedef zombi kimliği
    pub hit_t: f32,
    pub hit_id: u32,
    /// kamp halkı: durduğu yer, gideceği yer ve bir sonraki yürüyüşe kalan süre
    pub base: (f32, f32),
    pub goal: Option<(f32, f32)>,
    pub rest: f32,
}

#[derive(Clone, Debug, Default)]
pub struct Drone {
    pub x: f32,
    pub y: f32,
    pub cd: f32,
    pub t: f32,
}

#[derive(Clone, Debug, Default)]
pub struct Remote {
    pub x: f32,
    pub y: f32,
    pub dir: u8,
    pub anim: u8,
    pub anim_t: f32,
    pub character: u8,
    pub equip: [f32; 3],
    pub vehicle: f32,
}

pub struct Game {
    /** köpeğin vuruşu sırasında doğru: öldürme köpek sayacına da yazılır */
    pub dog_hit: bool,
    /** Hile komutları yalnız sunucunun yönetici dediği oturumda açılır (testlerde açık) */
    pub cheats_ok: bool,
    pub world: World,
    pub progress: Progress,
    pub player: Player,
    pub zombies: Vec<Zombie>,
    pub drops: Vec<Drop>,
    pub projectiles: Vec<Projectile>,
    pub areas: Vec<Area>,
    pub falling: Vec<Falling>,
    pub vehicles: Vec<Vehicle>,
    pub npcs: Vec<Npc>,
    pub drone: Drone,
    pub remotes: Vec<Remote>,
    /// PvP: uzak oyuncu düşman mı (başka klan / klansız); istemci her saniye günceller
    pub remote_hostile: Vec<bool>,
    /// PvP: öldürülen oyuncu sayısı bu oturumda istemciye bildirilir (sayaç progress.ev.pvp_kills)
    pub pvp_hit_t: f32,
    /// klan savaşı: üssün sahibi klandan biri ele geçirme halkasındaysa (istemci bildirir)
    pub capture_blocked: bool,
    /// 0 tek oyunculu, 1 ev sahibi (zombileri o çalıştırır), 2 istemci
    pub net: u8,
    pub next_zid: u32,
    /// ev sahibinde uzak oyuncu vuruşunun sahibi (-1 = yerel)
    pub kill_credit: i32,
    /// başka oyuncunun aracında yolcu
    pub passenger: bool,
    /// Hardcore sunucu: daha sert zombiler, daha çok XP, ölünce çanta yere düşer
    pub hardcore: bool,
    pub dog: Option<crate::pet::Dog>,
    /// hile: zaman ölçeği
    pub time_scale: f32,
    /// klan güçlendirmeleri (sunucudan): hasar, tecrübe, hız seviyeleri
    pub clan_boost: [u8; 3],
    pub events: Vec<Event>,
    pub time: f32,
    /// gerçek saat (1970'ten beri saniye) ve oyuncunun bölgesindeki gökyüzü
    pub utc: f64,
    pub sky: crate::nature::Sky,
    /// göl ve nehir yüzeyinin fiziği
    pub water: crate::water::Water,
    /// şelalenin suya düştüğü yer
    falls: Option<(f32, f32)>,
    pub fishing: crate::fishing::Fishing,
    pub scene: Option<crate::scene::Playing>,
    /// seçili dildeki seslerin uzunlukları (`scene::voiced` sırasıyla)
    pub voices: Vec<f32>,
    /// çekimin çizimi açılana kadar sahnenin saati durur
    pub scene_hold: bool,
    /// sırada bekleyen sahne ve kalan süre: pencere açıkken arayüz bekletir
    pub pending_scene: Option<(String, f32)>,
    /// açılış gecesi sürüyor
    pub opening: Option<crate::opening::Opening>,
    pub marks: Vec<crate::boss::Mark>,
    pub deep: Option<crate::deep::Run>,
    /// kalabalıkta sıradaki yaratığın hamlesine kalan süre
    pub(crate) swing_t: f32,
    /// arayüzde pencere açık: sahne bekler
    pub busy: bool,
    pub boss_t: f32,
    /// V12.1 Titan: (dilim, bölge, x, y) ve bu dilimde öldürüldü mü
    pub titan: (i64, usize, f32, f32),
    pub titan_dead: bool,
    /// "seviyene uygun zombi avla" uyarısının son gösterildiği an (dakikada en çok bir kez)
    pub xp_warn_t: f32,
    pub textures: std::sync::Arc<Textures>,
    pub rng: Rng,
    pub scratch: Vec<u32>,
    /// zombi itme ızgarası (her karede yeniden kurulur, bellek yeniden kullanılır): hücre başlangıçları ve sıralı zombi dizinleri
    /** uzak yaratık güncelleme sırası (kalabalıkta ekran dışındakiler 3 karede bir, 3× zamanla) */
    pub zlod_frame: u32,
    pub sep_start: Vec<u32>,
    pub sep_order: Vec<u32>,
    pub sep_cell: Vec<u32>,
    pub spawn_t: f32,
    pub draw_tmp: Vec<(f32, [f32; STRIDE])>,
    /// çizim sırası: (sıralanabilir derinlik anahtarı << 32 | dizin); kayıtların kendisi taşınmaz
    pub draw_idx: Vec<u64>,
    pub day_index: u32,
    /// kutlanan son seviye (check_level_up)
    pub seen_level: u32,
    /// V8 devlet üsleri (sunucu durumu + yerel garnizon)
    pub bases: Vec<crate::bases::BaseState>,
    pub soldiers: Vec<crate::bases::Soldier>,
    pub helis: Vec<crate::bases::Heli>,
    /// oyuncunun klanı (0 = yok); klan üssünün askerleri üyelere dost
    pub my_clan: i64,
    /// tek oyunculu sürüm: sohbet isteyen rehber adımı atlanır
    pub solo: bool,
    /// sunucu saati (ms), üs ödül sürelerini saymak için
    pub base_clock: f64,
    /// sıkışma denetimi: son yer değiştirme noktası ve orada geçen yürüme süresi
    wedge: (f32, f32, f32),
    /// büyücü ışınlanma bekleme süresi
    pub wiz_cd: f32,
    /// V12.2: bölgelerin gezgin tüccar kamyonetleri
    pub caravans: Vec<crate::caravan::Caravan>,
    /// V11 eğitim üssü öğreticisi: 0 kapalı, 1 çatışma, 2 bomba düşüyor, 3 patladı (bkz. training.rs)
    pub train: u8,
    pub train_t: f32,
}

impl Game {
    pub fn new(seed: u64, mut progress: Progress, day_index: u32) -> Game {
        progress.character = 0;
        let world = World::generate(seed);
        progress.inv.migrate();
        progress.story.migrate();
        progress.relayout_inv();
        progress.ensure_dailies(day_index);
        // V12.1: oyundan kalkan ara malzemeler karşılığına dönüşür
        progress.retire_items();
        // V18: VIP kalktı; kanatlar yalnız yöneticinin taktığıdır
        progress.wings = progress.wings_grant.clone();
        let benches = progress.unbench();
        let refund = progress.sell_off_retired();
        let _ = progress.quest_event(data::QuestKind::Level, 0);
        let falls = world
            .statics
            .iter()
            .find(|s| s.sprite == world::sprite("waterfall"))
            .map(|s| (s.x, s.y + 26.0));
        let (x, y) = world::camp_spawn();
        let player = Player {
            x,
            y,
            hp: progress.max_hp(),
            speed_cheat: 1.0,
            ..Default::default()
        };
        // V11: dünyada sahipsiz araç yok; araç Tamirci Viktor'a parçalar verilerek üretilir, anahtarla çağrılır
        let vehicles: Vec<Vehicle> = Vec::new();
        let mut npcs: Vec<Npc> = world
            .snipers
            .iter()
            .map(|&(x, y)| Npc {
                kind: 0,
                x,
                y,
                dir: 0,
                cd: 0.0,
                anim_t: 0.0,
                hit_t: 0.0,
                hit_id: 0,
                ..Default::default()
            })
            .collect();
        // NPC'ler: ormandaki kampta tüccar ve görevci; doktor sahra hastanesinde, tamirci benzinlikte,
        // köpek eğitmeni barınakta. Şehirdeki pazarda hepsi tüccarın çevresinde.
        let mut scratch = Vec::new();
        for &(mx, my) in &world.merchants {
            let forest = world.zone(mx, my) == world::Zone::Camp;
            // tüccar sabit değil: kendi kamyonetiyle dolaşır (Vehicles.rs)
            let mut spots: Vec<(u8, f32, f32)> = vec![(2, mx + m(2.6), my + m(1.2))];
            if forest {
                // büyücü kampta, ateşin doğusunda: kişisel üsse ve keşfedilen karakollara ışınlar
                spots.push((7, mx + m(9.0), my + m(2.4)));
                for (kind, id, ox, oy) in [
                    (3u8, "clinic", 0.0, 0.6),
                    (4, "gas", 4.0, 1.1),
                    (5, "kennel", 0.0, 0.8),
                ] {
                    let (lx, ly) = world::landmark(id).pos();
                    spots.push((kind, lx + m(ox), ly + m(oy)));
                }
            } else {
                // V15 (R10): her NPC güvenli bölgenin kendi köşesinde (doktor batıda, tamirci doğuda, eğitmen kuzeyde);
                // köşe güvenli değilse yakına çekilir
                for (kind, far, near) in [
                    (3u8, (-15.0f32, 1.0f32), (-2.6f32, 1.2f32)),
                    (4, (15.0, 1.0), (4.8, 2.8)),
                    (5, (0.0, -9.0), (-4.8, 2.8)),
                ] {
                    let pick = [
                        far,
                        (far.0 * 0.6, far.1 * 0.6),
                        (far.0 * 0.35, far.1 * 0.35),
                        near,
                    ]
                    .into_iter()
                    .find(|&(ox, oy)| world.zone(mx + m(ox), my + m(oy)).safe())
                    .unwrap_or(near);
                    spots.push((kind, mx + m(pick.0), my + m(pick.1)));
                }
            }
            for (kind, mut x, mut y) in spots {
                if kind != 1 {
                    world.resolve(&mut x, &mut y, m(0.4), true, &mut scratch);
                }
                npcs.push(Npc {
                    kind,
                    x,
                    y,
                    dir: 0,
                    cd: 0.0,
                    anim_t: (kind as f32) * 0.7,
                    hit_t: 0.0,
                    hit_id: 0,
                    ..Default::default()
                });
            }
        }
        // kişisel üsteki Kök Kapısı
        {
            let (hx, hy) = world::home_spawn();
            npcs.push(Npc {
                kind: 7,
                x: hx + m(2.2),
                y: hy - m(9.5),
                dir: 0,
                cd: 0.0,
                anim_t: 1.3,
                hit_t: 0.0,
                hit_id: 0,
                ..Default::default()
            });
        }
        // şehir güvenli bölgesinde Komutan Diana (Sv 10 şehir öğreticisi)
        {
            let (cx, cy) = world::city_spawn();
            let (mut x, mut y) = (cx + m(5.0), cy - m(3.0));
            world.resolve(&mut x, &mut y, m(0.4), true, &mut scratch);
            npcs.push(Npc {
                kind: crate::story::N_COMMANDER,
                x,
                y,
                dir: 0,
                cd: 0.0,
                anim_t: 0.6,
                hit_t: 0.0,
                hit_id: 0,
                ..Default::default()
            });
        }
        {
            // kampın yanındaki Kök Kapısı: Aldric yalnız kamptadır, öbür bölgelerde sesi kapıdan gelir
            npcs.push(Npc {
                kind: crate::story::N_WIZARD,
                x: crate::region::GATE.0,
                y: crate::region::GATE.1,
                dir: 0,
                cd: 0.0,
                anim_t: 0.2,
                hit_t: 0.0,
                hit_id: 0,
                ..Default::default()
            });
            let (x, y) = world.angler_camp();
            npcs.push(Npc {
                kind: crate::story::N_ANGLER,
                x,
                y,
                dir: 2,
                cd: 0.0,
                anim_t: 1.1,
                hit_t: 0.0,
                hit_id: 0,
                ..Default::default()
            });
        }
        // Cephe Karargâhı'ndaki büyücü (geri dönüş); tüccar ve diğerleri world.merchants ile gelir
        {
            let (fx, fy) = world::front_spawn();
            npcs.push(Npc {
                kind: 7,
                x: fx + m(6.0),
                y: fy - m(0.5),
                dir: 0,
                cd: 0.0,
                anim_t: 0.9,
                hit_t: 0.0,
                hit_id: 0,
                ..Default::default()
            });
        }
        // V12.2: gezgin tüccar Marco — kişisel üs dışındaki her bölgede bir kamyonet; tüccar NPC'si park edince görünür
        let mut caravans = Vec::new();
        for i in 0..crate::areas::AREAS.len() {
            if i == crate::areas::HOME || i >= crate::areas::DEEP {
                continue;
            }
            caravans.push(crate::caravan::Caravan::build(&world, i, npcs.len()));
            npcs.push(Npc {
                kind: crate::story::N_MERCHANT,
                x: -10_000.0,
                y: -10_000.0,
                dir: 0,
                cd: 0.0,
                anim_t: 0.2 * i as f32,
                hit_t: 0.0,
                hit_id: 0,
                ..Default::default()
            });
        }
        // her bölgenin giriş karakolunda bir Kök Kapısı (bölgeler arası tek yol)
        for (i, a) in crate::areas::AREAS.iter().enumerate() {
            if matches!(a.id, "forest" | "front" | "home" | "deep" | "past") {
                continue;
            }
            let (hx, hy) = crate::areas::hub(i);
            let (mut x, mut y) = if a.id == "city" {
                (hx - m(5.0), hy - m(3.0))
            } else {
                (hx + m(3.5), hy - m(1.5))
            };
            world.resolve(&mut x, &mut y, m(0.4), true, &mut scratch);
            npcs.push(Npc {
                kind: 7,
                x,
                y,
                dir: 0,
                cd: 0.0,
                anim_t: 0.3 + i as f32 * 0.4,
                hit_t: 0.0,
                hit_id: 0,
                ..Default::default()
            });
            // V12.2: görevci Silas her bölgenin güvenli girişinde (görevler oradan alınır); şehirde pazarda zaten var
            if a.id != "city" {
                let (mut x, mut y) = (hx - m(3.5), hy - m(1.5));
                world.resolve(&mut x, &mut y, m(0.4), true, &mut scratch);
                npcs.push(Npc {
                    kind: crate::story::N_QUEST,
                    x,
                    y,
                    dir: 0,
                    cd: 0.0,
                    anim_t: 0.9 + i as f32 * 0.3,
                    hit_t: 0.0,
                    hit_id: 0,
                    ..Default::default()
                });
            }
        }
        let mut g = Game {
            world,
            seen_level: progress.level,
            progress,
            player,
            zombies: Vec::new(),
            drops: Vec::new(),
            projectiles: Vec::new(),
            areas: Vec::new(),
            falling: Vec::new(),
            vehicles,
            npcs,
            drone: Drone {
                x,
                y,
                ..Default::default()
            },
            remotes: Vec::new(),
            remote_hostile: Vec::new(),
            pvp_hit_t: 0.0,
            capture_blocked: false,
            net: 0,
            next_zid: 1,
            kill_credit: -1,
            passenger: false,
            hardcore: false,
            dog: None,
            time_scale: 1.0,
            cheats_ok: false,
            dog_hit: false,
            clan_boost: [0; 3],
            events: Vec::new(),
            time: 0.0,
            utc: day_index as f64 * 86_400.0,
            fishing: Default::default(),
            scene: None,
            voices: Vec::new(),
            scene_hold: false,
            pending_scene: None,
            opening: None,
            marks: Vec::new(),
            deep: None,
            swing_t: 0.0,
            busy: false,
            sky: crate::nature::sky(day_index as f64 * 86_400.0, crate::areas::FOREST),
            water: Default::default(),
            falls,
            boss_t: 5.0,
            textures: Default::default(),
            rng: Rng::new(seed ^ 0x5EED),
            scratch: Vec::new(),
            zlod_frame: 0,
            sep_start: Vec::new(),
            sep_order: Vec::new(),
            sep_cell: Vec::new(),
            spawn_t: 0.0,
            draw_tmp: Vec::new(),
            draw_idx: Vec::new(),
            day_index,
            bases: Vec::new(),
            soldiers: Vec::new(),
            helis: Vec::new(),
            my_clan: 0,
            solo: false,
            base_clock: 0.0,
            wedge: (0.0, 0.0, 0.0),
            wiz_cd: 0.0,
            caravans,
            titan: (i64::MIN, 0, 0.0, 0.0),
            titan_dead: false,
            xp_warn_t: -999.0,
            train: 0,
            train_t: 0.0,
        };
        // kervanlar ilk karede yerinde olsun (harita ve dükkân hemen doğru konumu görsün)
        g.update_caravans();
        g.raise_camp();
        g.restore_pos();
        if benches > 0 {
            g.msg(
                "Artık her şeyi her yerde üretirsin. Tezgâhların malzemesi sana geri verildi"
                    .to_string(),
            );
        }
        if refund > 0 {
            g.msg(format!("Eski eşyaların altına çevrildi: +{refund} altın"));
        }
        g
    }

    /// Kayda yazılacak konum: ölüyken ya da araçta yolcuyken değil (doğuşa döner)
    pub fn sync_pos(&mut self) {
        self.progress.last_pos = if self.player.dead || self.passenger {
            None
        } else {
            Some((self.player.x, self.player.y))
        };
    }

    /// Kayıttaki konumdan devam: bölgeye girme seviyesi yetiyorsa ve nokta dünyanın içindeyse (engel varsa yanına itilir)
    fn restore_pos(&mut self) {
        let Some((x, y)) = self.progress.last_pos else {
            return;
        };
        if !x.is_finite()
            || !y.is_finite()
            || x < 0.0
            || y < 0.0
            || x >= world::MAP_PX
            || y >= world::MAP_PX
        {
            return;
        }
        // V15: eski kayıttaki konum kare bölgelerin dışında kaldıysa (boşluk) giriş noktasında başlar
        let Some(area) = crate::areas::area_exact(x, y).filter(|&a| a < crate::areas::DEEP) else {
            return;
        };
        if area != crate::areas::HOME && self.progress.level < crate::areas::AREAS[area].level {
            return;
        }
        let (mut px, mut py) = (x, y);
        let city = self.progress.level >= CITY_LEVEL;
        self.world
            .resolve(&mut px, &mut py, 14.0, city, &mut self.scratch);
        if crate::areas::area_exact(px, py) != Some(area) {
            return;
        }
        // ağaçlar ve kapılar yeniden kurulurken oyuncu kapalı bir köşede kalabilir: çıkış yoksa bölgenin girişinden başlar
        if area != crate::areas::HOME && !self.has_way_out(px, py) {
            (px, py) = crate::areas::hub(area);
        }
        self.player.x = px;
        self.player.y = py;
        self.drone.x = px;
        self.drone.y = py;
    }

    /// Bu noktadan yürüyerek en az 400 karoya ulaşılabiliyor mu (duvar ve engellerle çevrili küçük bir cep değil mi)?
    pub(crate) fn has_way_out(&mut self, x: f32, y: f32) -> bool {
        self.reaches(x, y, 3600)
    }

    /// Noktadan yürüyerek `cells` kadar üçte bir karoluk hücreye ulaşılıyor mu
    fn reaches(&mut self, x: f32, y: f32, cells: usize) -> bool {
        // üçte bir karoluk adım: ağaçların arasındaki dar geçitler de yol sayılır
        let t = world::TILE / 3.0;
        let mut seen = std::collections::HashSet::from([(0, 0)]);
        let mut q = vec![(0, 0)];
        while let Some((cx, cy)) = q.pop() {
            if seen.len() >= cells {
                return true;
            }
            for (dx, dy) in [(1, 0), (0, 1), (-1, 0), (0, -1)] {
                let n = (cx + dx, cy + dy);
                let (nx, ny) = (x + n.0 as f32 * t, y + n.1 as f32 * t);
                let (mut ax, mut ay) = (nx, ny);
                if crate::areas::area_exact(nx, ny).is_some()
                    && !seen.contains(&n)
                    && !self
                        .world
                        .resolve(&mut ax, &mut ay, 14.0, true, &mut self.scratch)
                {
                    seen.insert(n);
                    q.push(n);
                }
            }
        }
        false
    }

    /// İki bina ya da ağaç arasına sıkışan oyuncuyu en yakın açık yere alır (2 sn boyunca yürümeye çalışıp yerinde sayınca bakılır)
    fn free_wedged(&mut self, dt: f32) {
        let (x, y) = (self.player.x, self.player.y);
        if (x - self.wedge.0).hyp(y - self.wedge.1) > 24.0 {
            self.wedge = (x, y, 0.0);
            return;
        }
        self.wedge.2 += dt;
        if self.wedge.2 < 2.0 {
            return;
        }
        self.wedge.2 = 0.0;
        if self.reaches(x, y, 500) {
            return;
        }
        let area = crate::areas::area_exact(x, y);
        for ring in 1..=16 {
            for k in 0..16 {
                let a = k as f32 / 16.0 * TAU;
                let r = ring as f32 * world::TILE / 2.0;
                let (nx, ny) = (x + a.cos() * r, y + a.sin() * r);
                if crate::areas::area_exact(nx, ny) == area
                    && !self.world.blocked(nx, ny, 16.0, &mut self.scratch)
                    && self.reaches(nx, ny, 500)
                {
                    self.player.x = nx;
                    self.player.y = ny;
                    return;
                }
            }
        }
    }

    pub fn msg(&mut self, t: impl Into<String>) {
        self.notice(t.into(), false);
    }

    /// Tehlike, kayıp ya da yapılamayan iş: bildirim uyarı renginde çıkar
    pub fn warn(&mut self, t: impl Into<String>) {
        self.notice(t.into(), true);
    }

    /// Yangın gecesinde bugünün haberleri çıkmaz
    fn notice(&mut self, text: String, warn: bool) {
        if !self.opening_on() && !self.opening_due() {
            self.events.push(Event::Msg { text, warn });
        }
    }

    /// Ölünce doğma: kişisel üs seçildiyse orada, yoksa öldüğü bölgenin giriş karakolunda (V12; bölgeler ayrı harita).
    /// `city`: eski kayıtlar için şehirde doğma isteği (şehir bölgesinde zaten öyle).
    pub fn respawn(&mut self, city: bool) {
        if let Some((x, y)) = self.deep.as_ref().map(|r| r.door()) {
            (self.player.x, self.player.y) = (x, y);
            self.deep_leave();
        }
        let area = crate::areas::area_at(self.player.x, self.player.y);
        let (x, y) = if self.progress.home_spawn {
            world::home_spawn()
        } else if area != crate::areas::HOME
            && self.progress.level >= crate::areas::AREAS[area].level
        {
            crate::areas::hub(area)
        } else if city && self.progress.level >= CITY_LEVEL {
            world::city_spawn()
        } else {
            world::camp_spawn()
        };
        let max_hp = self.progress.max_hp();
        let p = &mut self.player;
        p.x = x;
        p.y = y;
        p.dead = false;
        p.hp = max_hp;
        p.anim = A_IDLE;
        p.anim_t = 0.0;
        p.vehicle = None;
        p.poison_t = 0.0;
        for v in self.vehicles.iter_mut() {
            v.driver = false;
        }
        self.zombies.retain(|z| (z.x - x).hyp(z.y - y) > 900.0);
    }

    /// Suyun fiziği: rüzgâr ve fırtına dalgayı büyütür, şelale döküldüğü yeri hep çalkalar
    fn update_water(&mut self, dt: f32) {
        use crate::nature::Weather::{Blizzard, Rain, Storm};
        let at = |on: bool| if on { self.sky.strength } else { 0.0 };
        let (storm, rain) = (
            at(matches!(self.sky.weather, Storm | Blizzard)),
            at(matches!(self.sky.weather, Rain | Storm)),
        );
        if let (Some((x, y)), false) = (self.falls, self.world.frozen) {
            let k = (self.time * 2.7).sin();
            self.water.hit(
                x + k * 46.0,
                y + 18.0 * (self.time * 1.9).cos(),
                26.0,
                55.0 * dt,
            );
        }
        self.water
            .update(dt, self.sky.wind, storm, rain, self.world.frozen);
    }

    /// Bakılan yerin su yüzeyi ([`crate::water::Water::picture`]); görünen yerde su yoksa boş
    pub fn waves(&mut self, x: f32, y: f32, out: &mut [u8]) -> Option<[f32; 4]> {
        if !World::near_water(x - 1000.0, y - 650.0, x + 1000.0, y + 650.0) {
            return None;
        }
        let world = &self.world;
        self.water.follow(x, y, |a, b| world.water(a, b));
        self.water.near().then(|| self.water.picture(out))
    }

    /// Gerçek saati ve bakılan yeri verir; mevsim boyası değiştiyse (zemin yeniden boyanmalı) `true` döner
    pub fn set_clock(&mut self, utc: f64, x: f32, y: f32) -> bool {
        self.utc = utc;
        self.sky = crate::nature::own_sky(utc, crate::areas::area_at(x, y), self.progress.morning);
        let look = crate::nature::Look::of(&self.sky);
        self.world.frozen = look.snow > 0.6;
        let changed = look != self.world.look;
        self.world.look = look;
        changed
    }

    pub fn light(&self) -> f32 {
        self.sky.light
    }

    pub fn is_night(&self) -> bool {
        !(5.8..20.2).contains(&self.sky.hour)
    }

    /// Eldeki silah (kırıksa yumruk: onarana dek iş görmez)
    pub fn weapon(&self) -> &'static data::WeaponDef {
        if self.progress.eq.broken("weapon") {
            return &WEAPONS[0];
        }
        &WEAPONS[data::weapon_for(&self.progress.eq.weapon)]
    }

    pub fn step(&mut self, dt: f32, input: Input) {
        let dt = dt.clamp(0.0, 0.05) * self.time_scale;
        self.update_water(dt);
        if self.update_scene(dt) {
            return;
        }
        self.time += dt;
        self.progress.play_time += dt as f64;
        if !self.player.dead && !crate::world::ZONES_ALL[self.player.zone as usize].safe() {
            self.progress.ev.danger_secs += dt as f64;
        }
        let was = self.player.x;
        self.tick_timers(dt);
        self.update_meal(dt);
        if self.opening.is_none() {
            self.story_tick();
        }
        if self.passenger {
            // yolcu: konumu ağ katmanı verir
            self.player.anim_t += dt;
        } else if self.player.vehicle.is_some() {
            self.update_vehicle_drive(dt, input);
        } else {
            self.update_player(dt, input);
        }
        self.update_opening(dt, was);
        self.update_zone();
        self.update_dog(dt);
        self.update_zombies(dt);
        self.update_bosses(dt);
        self.update_deep(dt);
        self.update_projectiles(dt);
        self.update_areas(dt);
        self.update_npcs(dt);
        self.update_drops(dt);
        self.update_statics(dt);
        self.update_falling(dt);
        self.update_spawning(dt);
        self.update_bases(dt);
        self.update_training(dt);
        self.wiz_cd = (self.wiz_cd - dt).max(0.0);
        self.update_caravans();
        self.check_level_up();
    }

    fn update_zone(&mut self) {
        // keşif: oyuncunun çevresindeki bulutlar kalkar
        if !self.passenger || self.time.fract() < 0.05 {
            let (x, y) = (self.player.x, self.player.y);
            self.progress.reveal(x, y, 2);
        }
        let z = self.world.zone(self.player.x, self.player.y);
        let zi = world::ZONES_ALL.iter().position(|q| *q == z).unwrap_or(0) as u8;
        if zi != self.player.zone {
            self.player.zone = zi;
            if self.opening_on() {
                return;
            }
            let (lo, hi) = z.level_range();
            // karakollarda genel "Karakol" yerine yerin adı (Cephe Karargâhı, Kül Karakolu…)
            let name = if z == world::Zone::Outpost {
                let (px, py) = (self.player.x, self.player.y);
                world::LANDMARKS
                    .iter()
                    .filter(|l| l.safe)
                    .min_by(|a, b| {
                        let (ax, ay) = a.pos();
                        let (bx, by) = b.pos();
                        (ax - px).hyp(ay - py).total_cmp(&(bx - px).hyp(by - py))
                    })
                    .map(|l| format!("{} (Güvenli)", l.name))
                    .unwrap_or_else(|| z.name().into())
            } else {
                z.name().into()
            };
            self.events.push(Event::ZoneEnter {
                name,
                lo,
                hi,
                safe: z.safe(),
            });
            if z.city() && !self.progress.city_entered {
                self.progress.city_entered = true;
                let done = self.progress.quest_event(data::QuestKind::EnterCity, 1);
                self.quests_done(done);
            }
        }
    }

    /// Etkileşim pozu: yalnız yaya, ayakta ve boşta iken (hareket/saldırı/araç pozu keser).
    pub fn play_pose(&mut self, a: u8, dur: f32) {
        let p = &self.player;
        if p.dead
            || p.vehicle.is_some()
            || self.passenger
            || p.knocked
            || p.roll_t > 0.0
            || p.hurt_t > 0.0
            || p.atk_active
            || p.moving
        {
            return;
        }
        self.player.pose = a;
        self.player.pose_t = dur;
    }

    /// Kazanılan altın (satış, görev ödülü): altın kazanma görevlerine de sayılır. Takas ve posta sayılmaz.
    pub fn earn_gold(&mut self, n: u32) {
        let n = n + (n as f32 * self.progress.fish.boost(crate::fishing::Boost::Gold)) as u32;
        self.progress.add_gold(n);
        let done = self.progress.quest_event(data::QuestKind::Gold, n);
        self.quests_done(done);
    }

    pub fn quests_done(&mut self, done: Vec<String>) {
        for t in done {
            self.events.push(Event::Quest { title: t });
        }
    }

    /// Süreli etkiler (iksir, skill, bekleme) her durumda işler: yürürken, araçta ya da yolcuyken.
    fn tick_timers(&mut self, dt: f32) {
        let p = &mut self.player;
        p.flash_t = (p.flash_t - dt).max(0.0);
        p.last_breath_cd = (p.last_breath_cd - dt).max(0.0);
        p.combat_t += dt;
        p.ability_cd = (p.ability_cd - dt).max(0.0);
        p.cloak_cd = (p.cloak_cd - dt).max(0.0);
        p.noammo_t = (p.noammo_t - dt).max(0.0);
        p.locked_t = (p.locked_t - dt).max(0.0);
        for t in [
            &mut p.rage_t,
            &mut p.oath_t,
            &mut p.cloak_t,
            &mut p.energy_t,
            &mut p.shield_t,
            &mut p.cast_t,
            &mut p.iframe_t,
            &mut p.speed_t,
            &mut p.power_t,
            &mut p.counter_t,
        ] {
            *t = (*t - dt).max(0.0);
        }
        for c in p.pot_cd.iter_mut() {
            *c = (*c - dt).max(0.0);
        }
        if p.no_cd {
            p.ability_cd = 0.0;
            p.pot_cd = [0.0; 4];
        }
        if p.heal_t > 0.0 {
            p.heal_t = (p.heal_t - dt).max(0.0);
            if !p.dead {
                p.hp = (p.hp + p.heal_rate * dt).min(self.progress.max_hp());
            }
        }
    }

    // ------------------------------------------------------------------ oyuncu
    fn update_player(&mut self, dt: f32, input: Input) {
        let max_hp = self.progress.max_hp();
        let regen = self.progress.regen_mult();
        {
            let p = &mut self.player;
            p.anim_t += dt;
            if p.shield_t <= 0.0 {
                p.shield = 0.0;
            }
            if p.dead {
                return;
            }
            if p.food_t > 0.0 {
                p.food_t -= dt;
                p.hp = (p.hp + 3.0 * dt).min(max_hp);
            }
            if p.poison_t > 0.0 {
                p.poison_t -= dt;
                if !p.god {
                    p.hp -= 3.0 * dt;
                }
            }
            if p.combat_t > 5.0 && p.hp < max_hp {
                p.hp = (p.hp + 2.0 * regen * dt).min(max_hp);
            }
            p.hp = p.hp.min(max_hp);
            p.heavy_cd = (p.heavy_cd - dt).max(0.0);
        }
        if self.player.hp <= 0.0 && !self.player.dead {
            self.kill_player();
            return;
        }
        self.update_aura(dt);
        if self.player.roll_t > 0.0 {
            self.update_roll(dt);
            self.pickup_drops();
            return;
        }
        if self.player.knocked {
            // yere düşme → kalkma
            self.player.hurt_t -= dt;
            let a = if self.player.hurt_t > 0.5 {
                A_KNOCK
            } else {
                A_GETUP
            };
            if self.player.anim != a {
                self.player.anim = a;
                self.player.anim_t = 0.0;
            }
            if self.player.hurt_t <= 0.0 {
                self.player.knocked = false;
                self.player.hurt_t = 0.0;
            }
            return;
        }
        self.player.flinch_cd -= dt;
        self.player.dot_t -= dt;
        if self.player.hurt_t > 0.0 {
            self.player.hurt_t -= dt;
            if self.player.anim != A_HURT {
                self.player.anim = A_HURT;
                self.player.anim_t = 0.0;
            }
            return;
        }
        if self.player.cast_t > 0.0 {
            return;
        }
        if self.player.pose_t > 0.0 {
            self.player.pose_t -= dt;
            if input.attacking || input.move_x.hyp(input.move_y) > 0.08 {
                self.player.pose_t = 0.0;
            } else {
                if self.player.anim != self.player.pose {
                    self.player.anim = self.player.pose;
                    self.player.anim_t = 0.0;
                }
                self.player.moving = false;
                self.pickup_drops();
                return;
            }
        }
        let w = self.weapon();
        let ranged = matches!(
            w.class,
            WeaponClass::Pistol | WeaponClass::Rifle | WeaponClass::Sniper | WeaponClass::Heavy
        );
        let (aim_idle, aim_walk) = match w.class {
            WeaponClass::Pistol => (A_PISTOL_IDLE, A_PISTOL_WALK),
            WeaponClass::Fist | WeaponClass::Melee => (A_IDLE, A_WALK),
            _ => (A_RIFLE_IDLE, A_RIFLE_WALK),
        };
        if self.update_fishing(dt, input) {
            self.player.atk_active = false;
            if self.player.anim != A_IDLE {
                self.player.anim = A_IDLE;
                self.player.anim_t = 0.0;
            }
            return;
        }
        // ---- saldırı
        let atk_len = input.atk_x.hyp(input.atk_y);
        let wants = input.attacking && atk_len > 0.2;
        if wants {
            if self.player.charge_t >= CHARGE
                && matches!(w.class, WeaponClass::Fist | WeaponClass::Melee)
            {
                self.player.heavy = true;
                self.player.atk_active = false;
            }
            self.player.charge_t = 0.0;
        } else if input.charging && self.player.heavy_cd <= 0.0 {
            let before = self.player.charge_t;
            self.player.charge_t += dt;
            if before < CHARGE
                && self.player.charge_t >= CHARGE
                && matches!(w.class, WeaponClass::Fist | WeaponClass::Melee)
            {
                self.events.push(Event::Charged);
            }
        } else {
            self.player.charge_t = 0.0;
        }
        if wants {
            self.player.dir = dir_from_vec(input.atk_x, input.atk_y);
            self.player.combat_t = self.player.combat_t.min(2.0);
        }
        self.player.atk_cd = (self.player.atk_cd - dt).max(0.0);
        if self.player.reload_t > 0.0 {
            self.player.reload_t -= dt;
            if self.player.reload_t <= 0.0 {
                self.finish_reload();
            }
        }
        let aim = (
            input.atk_x / atk_len.max(1e-3),
            input.atk_y / atk_len.max(1e-3),
        );
        match w.class {
            WeaponClass::Fist => self.update_fist(dt, wants),
            WeaponClass::Melee => self.update_melee(dt, wants, w),
            _ => {
                if wants && self.player.atk_cd <= 0.0 && self.player.reload_t <= 0.0 {
                    self.fire(w, aim);
                }
                self.player.atk_active = wants;
            }
        }
        // ---- hareket
        let mlen = input.move_x.hyp(input.move_y).min(1.0);
        let attacking = self.player.atk_active;
        let mut moving = false;
        if mlen > 0.08 {
            let (nx, ny) = (input.move_x / mlen, input.move_y / mlen);
            let run = mlen > 0.6 && !attacking;
            let mut speed = if run {
                RUN_SPEED * self.progress.run_mult()
            } else {
                WALK_SPEED * (0.45 + 0.55 * (mlen / 0.6).min(1.0))
            };
            speed *= self.progress.move_mult()
                * self.player.speed_cheat
                * (1.0 + 0.02 * self.clan_boost[2] as f32);
            if self.player.speed_t > 0.0 {
                speed *= 1.25;
            }
            if self.player.cloak_t > 0.0 {
                speed *= 1.2;
            }
            if self.player.energy_t > 0.0 {
                speed *= 1.2;
            }
            if attacking {
                speed *= if ranged { 0.65 } else { 0.45 };
            }
            let gate_open = self.progress.level >= CITY_LEVEL;
            let (mut x, mut y) = (
                self.player.x + nx * speed * dt,
                self.player.y + ny * speed * dt,
            );
            let (ox, oy) = (self.player.x, self.player.y);
            // V12: başka bölgeye yürünmez; sınıra dayanınca büyücü hatırlatılır
            let beyond = crate::areas::area_at(x, y);
            let here = crate::areas::area_at(ox, oy);
            self.world
                .resolve_move(ox, oy, &mut x, &mut y, 14.0, gate_open, &mut self.scratch);
            if beyond != here && self.player.locked_t <= 0.0 {
                self.player.locked_t = 4.0;
                let name = crate::areas::AREAS[beyond].name;
                self.warn(format!(
                    "Bölge sınırı: {name} başka bir harita. Bölgeler arası Büyücü Aldric ışınlar."
                ));
            }
            self.player.x = x;
            self.player.y = y;
            self.free_wedged(dt);
            moving = true;
            self.player.step_t -= dt * if run { 1.6 } else { 1.0 };
            if self.player.step_t <= 0.0 {
                self.player.step_t = 0.42;
                self.events.push(Event::Step);
            }
            if !attacking {
                self.player.dir = dir_from_vec(nx, ny);
            }
            let a = if attacking && !ranged {
                self.player.anim
            } else if ranged && (attacking || self.player.combat_t < 1.5) {
                aim_walk
            } else if run {
                A_RUN
            } else {
                A_WALK
            };
            if self.player.anim != a {
                self.player.anim = a;
                self.player.anim_t = 0.0;
            }
        } else if !attacking || ranged {
            let a = if ranged && (attacking || self.player.combat_t < 1.5) {
                aim_idle
            } else if !ranged && attacking {
                self.player.anim
            } else {
                A_IDLE
            };
            if self.player.anim != a {
                self.player.anim = a;
                self.player.anim_t = 0.0;
            }
        }
        self.player.moving = moving;
        self.pickup_drops();
    }

    fn update_fist(&mut self, dt: f32, wants: bool) {
        const FPS: f32 = 14.0;
        const HALF: f32 = 4.0 / FPS;
        let p = &mut self.player;
        if wants && !p.atk_active {
            p.atk_active = true;
            p.hit_done = false;
            if p.anim != A_PUNCH {
                p.anim = A_PUNCH;
                p.anim_t = 0.0;
            }
        }
        if !p.atk_active {
            return;
        }
        // ağaca ve kayaya yumruk saniyede iki kez (alet elde olmanın anlamı olsun; zombiye tempo aynı)
        p.punch_wood_t = (p.punch_wood_t - dt).max(0.0);
        let speed = if p.punch_wood_t > 0.0 { 0.6 } else { 0.86 };
        p.anim_t += dt * (speed - 1.0);
        let half_t = p.anim_t % HALF;
        let mut swing = false;
        if !p.hit_done && half_t >= 1.5 / FPS {
            p.hit_done = true;
            swing = true;
        }
        if half_t + dt * speed >= HALF - 1e-4 {
            p.hit_done = false;
            if !wants {
                p.atk_active = false;
            }
        }
        if swing {
            self.events.push(Event::Swing);
            let dmg = self.progress.fist_damage();
            if !self.heavy_hit(dmg, m(1.4), 0.75) {
                self.melee_hit(dmg, m(1.4), 0.75, 0.0);
            }
        }
    }

    fn update_melee(&mut self, _dt: f32, wants: bool, w: &'static data::WeaponDef) {
        let b = self.progress.bonus();
        let (dmg, reach) = (
            w.damage * self.progress.might() * (1.0 + b.blade_pct),
            m(w.range_m) * (1.0 + b.reach),
        );
        let p = &mut self.player;
        // V19: ağaç kesme / kaya kırma (A_CHOP / A_MINE) animasyonu kendi döngüsüyle oynar (balta gövdeye döngünün
        // 0,40'ında iner); vuruş da o anda iner. Eskiden silahın saldırı hızıyla vuruluyordu: tek savuruşta 2-3 hasar.
        let gathering = matches!(p.anim, A_CHOP | A_MINE);
        let period = if gathering {
            GATHER_CYCLE
        } else {
            1.0 / (w.rate * (1.0 + b.atk_speed + if p.oath_t > 0.0 { 0.3 } else { 0.0 }))
        };
        p.atk_period = period;
        if wants && !p.atk_active {
            p.atk_active = true;
            p.hit_done = false;
            if !gathering {
                p.anim = A_MELEE;
                p.anim_t = 0.0;
            }
        }
        if !p.atk_active {
            return;
        }
        if !gathering && p.anim != A_MELEE {
            p.anim = A_MELEE;
            p.anim_t = 0.0;
        }
        let ct = p.anim_t % period;
        if !p.hit_done && ct >= period * if gathering { GATHER_IMPACT } else { 0.4 } {
            p.hit_done = true;
            self.events.push(Event::Swing);
            let arc = if w.pierce > 0 { 1.2 } else { 0.9 };
            if gathering || !self.heavy_hit(dmg, reach, arc) {
                self.melee_hit(dmg, reach, arc, w.stun);
            }
        }
        let p = &mut self.player;
        if ct + 0.02 >= period * 0.98 {
            p.hit_done = false;
            if !wants {
                p.atk_active = false;
                p.anim = A_IDLE;
            }
        }
    }

    /// Dolmuş ağır vuruş: iki buçuk kat hasar, daha geniş ve uzak; değdiğini sersemletir
    fn heavy_hit(&mut self, dmg: f32, reach: f32, arc: f32) -> bool {
        if !std::mem::take(&mut self.player.heavy) {
            return false;
        }
        self.player.heavy_cd = HEAVY_CD;
        let (fx, fy) = dir_vec(self.player.dir);
        let (x, y) = (
            self.player.x + fx * reach * 0.6,
            self.player.y + fy * reach * 0.6,
        );
        self.events.push(Event::Heavy { x, y });
        self.melee_hit(dmg * 2.5, reach * 1.25, arc + 0.45, 1.0);
        self.opening_heavy();
        true
    }

    /// Kritik mi: şans ya da tam zamanında takladan kalan kesin kritik (bir kez)
    pub(crate) fn roll_crit(&mut self) -> bool {
        if self.player.counter_t > 0.0 {
            self.player.counter_t = 0.0;
            return true;
        }
        let chance = self.progress.crit_chance();
        self.rng.chance(chance)
    }

    /// Çizim ve ağ için animasyon ve saati: yakın dövüşte döngü sayısı (3B saldırı hareketi vuruş anına oturur);
    /// ateşli silahla ayaktayken ateş ve şarjör değiştirme ayrı animasyon, saat faz (0..1)
    pub fn anim_state(&self) -> (u8, f32) {
        let p = &self.player;
        if p.anim == A_MELEE && p.atk_period > 0.01 {
            return (A_MELEE, p.anim_t / p.atk_period);
        }
        if matches!(p.anim, A_CHOP | A_MINE) && p.atk_period > 0.01 {
            return (p.anim, p.anim_t / p.atk_period * GATHER_ANIM);
        }
        let aiming = matches!(
            p.anim,
            A_PISTOL_IDLE | A_RIFLE_IDLE | A_PISTOL_WALK | A_RIFLE_WALK
        );
        if aiming && !p.moving && !p.dead && p.vehicle.is_none() {
            let w = self.weapon();
            if p.reload_t > 0.0 && w.reload > 0.0 {
                return (A_RELOAD, (1.0 - p.reload_t / w.reload).clamp(0.0, 0.999));
            }
            if p.atk_cd > 0.0 && p.atk_period > 0.01 {
                return (A_FIRE, (1.0 - p.atk_cd / p.atk_period).clamp(0.0, 0.999));
            }
        }
        (p.anim, p.anim_t)
    }

    pub fn damage_mult(&self) -> f32 {
        // klan hasar güçlendirmesi: seviye başı %2
        let mut k = self.progress.damage_mult() * (1.0 + 0.02 * self.clan_boost[0] as f32);
        if self.player.power_t > 0.0 {
            k *= 1.2;
        }
        if self.player.rage_t > 0.0 {
            k *= 1.4;
        }
        if self.player.cloak_t > 0.0 {
            k *= 1.25;
        }
        k
    }

    fn kill_player(&mut self) {
        let p = &mut self.player;
        p.hp = 0.0;
        p.dead = true;
        p.anim = A_DEATH;
        p.anim_t = 0.0;
        p.atk_active = false;
        self.progress.deaths += 1;
        self.events.push(Event::Died);
        // ölümde elindeki silah sarsılır (%1); çantalar kırılmaz
        self.wear_eq("weapon", 10);
        if self.hardcore {
            // çantadaki her şey ölüm yerine düşer, altının yarısı gider
            let (x, y) = (self.player.x, self.player.y);
            let slots: Vec<_> = self
                .progress
                .inv
                .slots
                .iter_mut()
                .filter_map(|s| s.take())
                .collect();
            for (i, s) in slots.into_iter().enumerate() {
                let a = i as f32 * 2.4;
                self.spawn_drop(
                    s.item as usize,
                    s.count as u32,
                    x + a.cos() * 40.0,
                    y + a.sin() * 30.0,
                );
                if let Some(d) = self.drops.last_mut() {
                    d.dur = s.dur;
                }
            }
            self.progress.gold /= 2;
            self.warn("Hardcore: çantan ölüm yerine düştü, altının yarısı gitti");
        }
    }

    /// Oyuncuyu (ve sürdüğü aracı bırakarak) verilen noktaya taşır.
    pub fn teleport(&mut self, x: f32, y: f32) -> (f32, f32) {
        let (mut x, mut y) = (
            x.clamp(100.0, world::MAP_PX - 100.0),
            y.clamp(100.0, world::MAP_PX - 100.0),
        );
        self.world
            .resolve(&mut x, &mut y, 14.0, true, &mut self.scratch);
        if let Some(vi) = self.player.vehicle.take() {
            self.vehicles[vi].driver = false;
        }
        self.player.x = x;
        self.player.y = y;
        (x, y)
    }

    /// Patlama hasarı: skill ağacındaki patlama koruması uygulanır.
    pub fn damage_player_blast(&mut self, amount: f32) {
        let k = 1.0 - self.progress.bonus().blast_res;
        self.damage_player(amount * k);
    }

    /// Oyuncu şu an hasar almıyor mu (takla, takla sonrası, ölümsüzlük)
    pub fn player_invulnerable(&self) -> bool {
        self.player.dead
            || self.player.god
            || self.player.cloak_t > 0.0
            || self.player.roll_t > 0.0
            || self.player.iframe_t > 0.0
    }

    pub fn damage_player(&mut self, amount: f32) {
        self.damage_player_ex(amount, false);
    }

    /// Sürekli hasar (zehir birikintisi, bulut): sendeletmez, hasar yazısı yarım saniyede bir toplu çıkar.
    pub fn damage_player_dot(&mut self, amount: f32) {
        self.damage_player_ex(amount, true);
    }

    fn damage_player_ex(&mut self, amount: f32, dot: bool) {
        if self.player_invulnerable() {
            // vuruş taklanın ilk anına denk geldi: sıradaki vuruş kesin kritik
            if !dot && !self.player.slipped && self.player.roll_t > ROLL_TIME - SLIP {
                self.player.slipped = true;
                self.player.counter_t = 2.5;
                let (x, y) = (self.player.x, self.player.y);
                self.events.push(Event::Slip { x, y });
            }
            return;
        }
        let b = self.progress.bonus();
        if b.dodge > 0.0 && self.rng.chance(b.dodge) {
            let (x, y) = (self.player.x, self.player.y);
            self.events.push(Event::Dodge { x, y: y - 110.0 });
            return;
        }
        if b.reflect > 0.0 {
            // en yakın zombiye yansıt
            let (px, py) = (self.player.x, self.player.y);
            let near = self
                .zombies
                .iter()
                .enumerate()
                .filter(|(_, z)| z.state != ZState::Dead && (z.x - px).hyp(z.y - py) < 140.0)
                .min_by(|a, b2| {
                    let da = (a.1.x - px).hyp(a.1.y - py);
                    let db = (b2.1.x - px).hyp(b2.1.y - py);
                    da.partial_cmp(&db).unwrap_or(std::cmp::Ordering::Equal)
                })
                .map(|(i, _)| i);
            if let Some(i) = near {
                self.hurt_zombie(i, amount * b.reflect * 4.0, false, 0.0, 0.0, false, true);
            }
        }
        let z = self.world.zone(self.player.x, self.player.y);
        if z.safe() {
            return;
        }
        // araçtayken hasarın çoğunu araç alır (araba hepsini, motosiklet %70'ini); araç canı 0'da patlar
        let mut amount = amount;
        if let Some(vi) = self.player.vehicle {
            if let Some(v) = self.vehicles.get_mut(vi) {
                let share =
                    crate::data::veh_slot(v.kind).map_or(1.0, |s| crate::data::VEH_ABSORB[s]);
                v.hp -= amount * share;
                amount *= 1.0 - share;
                if amount <= 0.0 {
                    return;
                }
            }
        }
        let armor = self.progress.armor();
        let amount = if self.hardcore { amount * 1.5 } else { amount } * self.deep_mercy();
        let mut dmg = amount * 100.0 / (100.0 + armor) * (1.0 - self.progress.damage_resist());
        let p = &mut self.player;
        p.combat_t = 0.0;
        if p.shield > 0.0 {
            let absorbed = p.shield.min(dmg);
            p.shield -= absorbed;
            dmg -= absorbed;
        }
        if dmg <= 0.0 {
            return;
        }
        p.hp -= dmg;
        let (x, y) = (p.x, p.y);
        if !dot {
            // her darbede zırh, yüzük ve kolye binde 1 aşınır
            for k in ["helmet", "jacket", "pants", "boots", "ring", "necklace"] {
                self.wear_eq(k, 1);
            }
        }
        let p = &mut self.player;
        if dot {
            p.dot_acc += dmg;
            if p.dot_t <= 0.0 {
                p.dot_t = 0.5;
                p.flash_t = 0.12;
                let v = p.dot_acc.round().max(1.0) as i32;
                p.dot_acc = 0.0;
                self.events.push(Event::PlayerDamage { x, y: y - 110.0, v });
            }
        } else {
            p.flash_t = 0.12;
            self.events.push(Event::PlayerDamage {
                x,
                y: y - 110.0,
                v: dmg.round().max(1.0) as i32,
            });
        }
        let max_hp = self.progress.max_hp();
        let has_cloak = self.progress.eq.cloak == "cloak";
        let p = &mut self.player;
        if has_cloak && p.cloak_cd <= 0.0 && p.hp > 0.0 && p.hp < max_hp * 0.2 {
            p.cloak_t = 3.0;
            p.cloak_cd = 60.0;
            self.events.push(Event::Cloak);
        }
        let p = &mut self.player;
        if p.hp <= 0.0 {
            if self.progress.has_last_breath() && p.last_breath_cd <= 0.0 {
                p.hp = 1.0;
                p.last_breath_cd = 90.0;
                self.events.push(Event::LastBreath);
                return;
            }
            self.kill_player();
        } else if !dot && !p.atk_active && p.flinch_cd <= 0.0 && dmg >= max_hp * 0.04 {
            // kısa sendeleme: en fazla 1,2 sn'de bir ve yalnız kayda değer vuruşta
            p.hurt_t = 0.18;
            p.flinch_cd = 1.2;
        }
    }

    // ------------------------------------------------------------------ takla ve aura (V4 Savaşçı)
    pub fn start_roll(&mut self) -> Result<String, String> {
        if self.player.roll_t > 0.0 || self.player.hurt_t > 0.3 {
            return Err(String::new());
        }
        let (dx, dy) = self.opening_leap().unwrap_or(dir_vec(self.player.dir));
        let p = &mut self.player;
        p.roll_t = ROLL_TIME;
        p.slipped = false;
        p.charge_t = 0.0;
        p.roll_dx = dx;
        p.roll_dy = dy;
        p.atk_active = false;
        p.hurt_t = 0.0;
        p.ability_cd = if p.no_cd {
            0.0
        } else {
            self.progress.roll_cd()
        };
        p.anim = A_ROLL;
        p.anim_t = 0.0;
        let (x, y) = (p.x, p.y);
        self.events.push(Event::Roll { x, y });
        self.story_event(crate::story::Ev::Roll);
        Ok(String::new())
    }

    fn update_roll(&mut self, dt: f32) {
        let gate_open = self.progress.level >= CITY_LEVEL;
        let speed = m(3.0) / ROLL_TIME; // 3 metre
        let (mut x, mut y) = (
            self.player.x + self.player.roll_dx * speed * dt,
            self.player.y + self.player.roll_dy * speed * dt,
        );
        self.world
            .resolve(&mut x, &mut y, 14.0, gate_open, &mut self.scratch);
        crate::areas::clamp(self.player.x, self.player.y, &mut x, &mut y);
        let p = &mut self.player;
        p.x = x;
        p.y = y;
        p.anim_t += dt;
        p.roll_t -= dt;
        if p.roll_t <= 0.0 {
            p.roll_t = 0.0;
            p.iframe_t = self.progress.bonus().iframe;
            p.anim = A_IDLE;
            p.anim_t = 0.0;
        }
    }

    /// Savaşçı Sv10: yakındaki düşmanlara saniyede 20 hasar
    fn update_aura(&mut self, dt: f32) {
        if !self.progress.bonus().aura || self.player.dead {
            return;
        }
        self.player.aura_t -= dt;
        if self.player.aura_t > 0.0 {
            return;
        }
        self.player.aura_t = 1.0;
        let (px, py) = (self.player.x, self.player.y);
        let hits: Vec<usize> = self
            .zombies
            .iter()
            .enumerate()
            .filter(|(_, z)| z.state != ZState::Dead && (z.x - px).hyp(z.y - py) < AURA_R)
            .map(|(i, _)| i)
            .collect();
        for i in hits.into_iter().rev() {
            if i < self.zombies.len() {
                self.hurt_zombie(
                    i,
                    20.0 * self.progress.might(),
                    false,
                    0.0,
                    0.0,
                    false,
                    true,
                );
            }
        }
    }

    // ------------------------------------------------------------------ yetenekler
    pub fn use_ability(&mut self) -> Result<String, String> {
        if self.player.dead || self.player.vehicle.is_some() {
            return Err("Şu an kullanılamaz".into());
        }
        if self.player.ability_cd > 0.0 {
            return Err(format!("Bekleme: {:.0} sn", self.player.ability_cd));
        }
        let lvl = self.progress.char_level[self.progress.character.min(3)] as f32;
        match self.progress.character {
            // İz Sürücü: Gölge Atılımı — takla gibi atılır, 3 sn vuruşlar sert
            1 => {
                self.start_roll()?;
                self.player.rage_t = 3.0;
                self.player.ability_cd = if self.player.no_cd {
                    0.0
                } else {
                    7.0 * (1.0 - self.progress.bonus().roll_cd).max(0.3)
                        * self.progress.hero_cooldown()
                };
                self.events.push(Event::Rage);
                Ok("Gölge Atılımı!".into())
            }
            // Muhafız: Kalkan Duvarı — canın %30'u kalkan, çevredekiler geri savrulur
            2 => {
                let v = self.progress.max_hp() * 0.30;
                self.player.shield = v;
                self.player.shield_t = 4.0;
                self.player.ability_cd = if self.player.no_cd {
                    0.0
                } else {
                    20.0 * self.progress.hero_cooldown()
                };
                self.player.cast_t = 0.4;
                self.player.anim = A_CAST;
                self.player.anim_t = 0.0;
                let (x, y) = (self.player.x, self.player.y);
                let near: Vec<usize> = self
                    .zombies
                    .iter()
                    .enumerate()
                    .filter(|(_, z)| z.hp > 0.0 && (z.x - x).hyp(z.y - y) < m(3.5))
                    .map(|(i, _)| i)
                    .collect();
                for i in near.into_iter().rev() {
                    self.hurt_zombie(
                        i,
                        (15.0 + 5.0 * lvl) * self.progress.might(),
                        false,
                        x,
                        y,
                        true,
                        true,
                    );
                }
                self.areas.push(Area {
                    kind: AreaKind::ShieldFx,
                    x,
                    y,
                    r: m(3.5),
                    life: 0.8,
                    max_life: 0.8,
                    dps: 0.0,
                    hit_done: true,
                });
                self.events.push(Event::Shield { v: v as i32 });
                Ok(format!("Kalkan Duvarı: {v:.0}"))
            }
            // Gölge: Kan Yemini — 6 sn can çalma ve saldırı hızı
            3 => {
                self.player.oath_t = 6.0;
                self.player.ability_cd = if self.player.no_cd {
                    0.0
                } else {
                    25.0 * self.progress.hero_cooldown()
                };
                self.events.push(Event::Rage);
                Ok("Kan Yemini!".into())
            }
            _ => self.start_roll(),
        }
    }

    pub fn spawn_drop(&mut self, item: usize, count: u32, x: f32, y: f32) {
        if count == 0 {
            return;
        }
        let a = self.rng.range(0.0, TAU);
        let r = self.rng.range(10.0, 40.0);
        // ağaç gövdesinin ya da duvarın içine düşen eşya alınamıyordu: engelin kenarına itilir
        let (mut x, mut y) = (x + a.cos() * r, y + a.sin() * r * 0.6);
        self.world
            .resolve(&mut x, &mut y, 16.0, true, &mut self.scratch);
        // yanına düşen aynı eşya üst üste yığılmaz, sayısı artar
        if let Some(d) = self.drops.iter_mut().find(|d| {
            d.item as usize == item
                && d.dur == crate::inventory::DUR_FULL
                && (d.x - x).hyp(d.y - y) < 80.0
        }) {
            d.count += count;
            d.pop = d.pop.min(0.5);
            return;
        }
        self.drops.push(Drop {
            item: item as u16,
            count,
            dur: crate::inventory::DUR_FULL,
            x,
            y,
            age: 0.0,
            pop: 0.0,
        });
    }

    pub fn spawn_drop_id(&mut self, id: &str, count: u32, x: f32, y: f32) {
        if let Some(i) = data::item_index(id) {
            self.spawn_drop(i, count, x, y);
        }
    }

    fn pickup_drops(&mut self) {
        let (px, py) = (self.player.x, self.player.y);
        let mut full = false;
        let mut i = 0;
        while i < self.drops.len() {
            let d = &self.drops[i];
            if d.age < 0.35 || (d.x - px).hyp(d.y - py) > 40.0 {
                i += 1;
                continue;
            }
            let item = d.item as usize;
            let def = &data::ITEMS[item];
            let (dx, dy, cnt, dur) = (d.x, d.y, d.count, d.dur);
            if def.id == "coin" {
                self.earn_gold(cnt);
                self.events.push(Event::Gold {
                    x: dx,
                    y: dy - 60.0,
                    v: cnt,
                });
                self.drops.swap_remove(i);
                continue;
            }
            if def.id == "gem" {
                self.progress.gems += cnt;
                self.drops.swap_remove(i);
                continue;
            }
            let left = if crate::inventory::durable(item) {
                self.progress.inv.put(crate::inventory::Slot {
                    item: item as u16,
                    count: cnt.min(u16::MAX as u32) as u16,
                    dur,
                })
            } else {
                self.progress.inv.add(item, cnt)
            };
            if left < cnt {
                self.play_pose(A_PICKUP, 0.3);
                self.story_event(crate::story::Ev::Loot);
                self.events.push(Event::Pickup {
                    x: dx,
                    y: dy - 60.0,
                    name: def.name.into(),
                    count: cnt - left,
                    rarity: def.rarity as u8,
                });
            }
            if left == 0 {
                self.drops.swap_remove(i);
            } else {
                self.drops[i].count = left;
                full = true;
                i += 1;
            }
        }
        if full && self.player.noammo_t <= 0.0 {
            self.player.noammo_t = 3.0;
            self.events.push(Event::InvFull);
        }
    }

    fn update_drops(&mut self, dt: f32) {
        for d in self.drops.iter_mut() {
            d.age += dt;
            d.pop = (d.pop + dt * 3.0).min(1.0);
        }
        self.drops.retain(|d| d.age < 150.0);
    }

    // ------------------------------------------------------------------ statikler
    fn update_statics(&mut self, dt: f32) {
        let (px, py) = (self.player.x, self.player.y);
        for s in self.world.statics.iter_mut() {
            if s.shake > 0.0 {
                s.shake = (s.shake - dt).max(0.0);
            }
            if s.broken {
                s.respawn -= dt;
                if s.respawn <= 0.0 && (s.x - px).hyp(s.y - py) > 700.0 {
                    s.broken = false;
                    s.hp = s.max_hp;
                }
            }
        }
    }

    /// Kamp halkı boş durmaz: arada bir durduğu yerin çevresinde birkaç adım atar, bakınır, geri döner.
    /// Tüccar kamyonetinin, balıkçı oltasının, kapı taşının başından ayrılmaz.
    fn stroll(&mut self, ni: usize, dt: f32) {
        let n = &self.npcs[ni];
        let hearth = crate::world::CAMP;
        let gate = n.kind == crate::story::N_WIZARD && (n.x - hearth.0).hyp(n.y - hearth.1) > 640.0;
        if gate || !matches!(n.kind, 2..=5 | 8) && n.kind != crate::story::N_WIZARD {
            return;
        }
        let base = if n.base == (0.0, 0.0) {
            (n.x, n.y)
        } else {
            n.base
        };
        let Some((gx, gy)) = n.goal else {
            let rest = n.rest - dt;
            let (x, y) = (n.x, n.y);
            let n = &mut self.npcs[ni];
            n.base = base;
            n.rest = rest;
            if rest > 0.0 {
                return;
            }
            let turn = self.rng.range(0.0, TAU);
            let far = if (x - base.0).hyp(y - base.1) > 40.0 {
                0.0
            } else {
                m(1.4) + m(1.2) * (turn * 3.0).sin().abs()
            };
            let goal = (base.0 + turn.cos() * far, base.1 + turn.sin() * far * 0.7);
            // yolu boş mu: üç noktasına bakılır
            let mut scratch = Vec::new();
            let clear = (1..=3).all(|i| {
                let k = i as f32 / 3.0;
                !self.world.blocked(
                    x + (goal.0 - x) * k,
                    y + (goal.1 - y) * k,
                    m(0.35),
                    &mut scratch,
                )
            });
            let n = &mut self.npcs[ni];
            if clear && (goal.0 - hearth.0).hyp(goal.1 - hearth.1) < 640.0
                || clear && n.kind != crate::story::N_WIZARD
            {
                n.goal = Some(goal);
            } else {
                n.dir = dir_from_vec(turn.cos(), turn.sin());
                n.rest = 2.5;
            }
            return;
        };
        let n = &mut self.npcs[ni];
        let (dx, dy) = (gx - n.x, gy - n.y);
        let (left, step) = (dx.hyp(dy), 78.0 * dt);
        if left <= step {
            (n.x, n.y) = (gx, gy);
            n.goal = None;
            n.rest = 4.0 + (gx + gy).rem_euclid(5.0);
        } else {
            n.x += dx / left * step;
            n.y += dy / left * step;
            n.dir = dir_from_vec(dx, dy);
        }
    }

    fn update_npcs(&mut self, dt: f32) {
        for ni in 0..self.npcs.len() {
            let npc = &mut self.npcs[ni];
            npc.anim_t += dt;
            npc.cd -= dt;
            if npc.kind != 0 {
                let (dx, dy) = (self.player.x - npc.x, self.player.y - npc.y);
                let near = dx.hyp(dy);
                if near < crate::ui::TALK_NEAR + 30.0 {
                    npc.dir = dir_from_vec(dx, dy);
                    npc.goal = None;
                    npc.rest = npc.rest.max(2.0);
                } else if near < 2600.0 {
                    self.stroll(ni, dt);
                }
                continue;
            }
            // havadaki mızrak hedefe vardı
            if npc.hit_t > 0.0 {
                npc.hit_t -= dt;
                if npc.hit_t <= 0.0 {
                    let id = npc.hit_id;
                    if let Some(i) = self
                        .zombies
                        .iter()
                        .position(|z| z.id == id && z.state != ZState::Dead)
                    {
                        let dmg = 60.0 + self.zombies[i].max_hp * 0.25;
                        let (kx, ky) = dir_vec(self.npcs[ni].dir);
                        self.hurt_zombie(i, dmg, false, kx, ky, false, false);
                    }
                }
                continue;
            }
            if npc.cd > 0.0 {
                continue;
            }
            let (nx, ny) = (npc.x, npc.y);
            let range = m(14.0);
            let mut best: Option<(usize, f32)> = None;
            for (i, z) in self.zombies.iter().enumerate() {
                if z.state == ZState::Dead || z.boss {
                    continue;
                }
                let d = (z.x - nx).hyp(z.y - ny);
                if d < range && best.is_none_or(|(_, bd)| d < bd) {
                    best = Some((i, d));
                }
            }
            if let Some((i, d)) = best {
                let (zx, zy, id) = (self.zombies[i].x, self.zombies[i].y, self.zombies[i].id);
                let t = (d / m(16.0)).clamp(0.2, 0.75);
                let npc = &mut self.npcs[ni];
                npc.dir = dir_from_vec(zx - nx, zy - ny);
                npc.cd = 1.6;
                npc.hit_t = t;
                npc.hit_id = id;
                self.events.push(Event::Spear {
                    x1: nx,
                    y1: ny - 300.0,
                    x2: zx,
                    y2: zy - 50.0,
                    dur: t,
                });
            }
        }
    }
}

pub(crate) mod draw {
    //! Çizim listesi (y-sıralı), HUD ve radar.
    use crate::data::{self, VEHICLES, ZOMBIES};
    use crate::game::*;
    use crate::world::{Kind, Shape, STATIC_NAMES};
    #[allow(unused_imports)]
    use crate::Hyp;

    /// HUD dizisinin uzunluğu (Kotlin Native.HUD_SIZE)
    pub const HUD_N: usize = 48;

    /// Ekipman kodları (Kotlin ile ortak): 0 yok, 1 basit, 2 polis, 3 askerî, 4 titan
    pub const EQ_CLOAK: f32 = 32.0;

    pub fn tier_code(id: &str) -> f32 {
        if id.is_empty() {
            0.0
        } else if id.ends_with("basic") {
            1.0
        } else if id.ends_with("police") {
            2.0
        } else if id.ends_with("military") {
            3.0
        } else if id.ends_with("titan") {
            4.0
        } else {
            0.0
        }
    }

    impl Game {
        /// Yerel oyuncunun ekipman paketleri [kask*8+ceket, bot*8+çanta, silah+pelerin*16]
        /// Ekipman kodunda pelerin çarpanı: silah dizini bunun altında kalır (V16: 16 → 32, silah sayısı 16'yı geçti)
        pub fn equip_codes(&self) -> [f32; 3] {
            let e = &self.progress.eq;
            let w = data::weapon_for(&e.weapon) as f32;
            let cloak = if e.cloak.is_empty() { 0.0 } else { 1.0 };
            [
                tier_code(&e.helmet) * 8.0 + tier_code(&e.jacket),
                tier_code(&e.boots) * 8.0 + tier_code(&e.bag),
                w + cloak * EQ_CLOAK,
            ]
        }

        pub fn draw_list(
            &mut self,
            vx: f32,
            vy: f32,
            vw: f32,
            vh: f32,
            out: &mut [f32],
            deco_density: f32,
        ) -> usize {
            let margin = 260.0;
            let (x0, y0, x1, y1) = (
                vx - margin,
                vy - margin,
                vx + vw + margin,
                vy + vh + margin * 2.5,
            );
            self.draw_tmp.clear();
            self.world.query(x0, y0, x1, y1, &mut self.scratch);
            // V18: her bölge kendi alanında izole; sınırın ötesinde komşu bölgenin ağaç, bina ve eşyaları görünmez
            let here = crate::areas::area_exact(self.player.x, self.player.y);
            for &i in &self.scratch {
                let s = &self.world.statics[i as usize];
                if s.x < x0 || s.x > x1 || s.y < y0 || s.y > y1 {
                    continue;
                }
                if here.is_some() && crate::areas::area_exact(s.x, s.y) != here {
                    continue;
                }
                if s.kind == Kind::Deco && ((s.phase * 1000.0) % 1.0) > deco_density {
                    continue;
                }
                let mut sprite = s.sprite as f32;
                if s.broken {
                    match s.kind {
                        Kind::Tree if s.sprite == crate::world::sprite("burnt_tree") => {
                            sprite = crate::world::sprite("burnt_stump") as f32
                        }
                        Kind::Tree => sprite = crate::world::sprite("stump") as f32,
                        Kind::Rock | Kind::Crate => continue,
                        _ => {}
                    }
                }
                let shake = if s.shake > 0.0 {
                    (s.shake * 60.0).sin() * 3.0 * (s.shake / 0.3)
                } else {
                    0.0
                };
                let hp = if matches!(s.kind, Kind::Tree | Kind::Rock | Kind::Crate)
                    && s.hp < s.max_hp
                    && !s.broken
                {
                    s.hp / s.max_hp
                } else {
                    -1.0
                };
                let key = s.y + s.sort_off;
                let kind = s.kind as u8 as f32;
                let (hw, hh) = match s.shape {
                    Shape::Rect(a, b) => (a, b),
                    Shape::Circle(r) => (r, r),
                    Shape::None => (0.0, 0.0),
                };
                self.draw_tmp.push((
                    key,
                    [
                        D_STATIC, sprite, s.x, s.y, i as f32, kind, s.phase, shake, hp, hw, hh, 0.0,
                    ],
                ));
            }
            for d in &self.drops {
                if d.x < x0 || d.x > x1 || d.y < y0 || d.y > y1 {
                    continue;
                }
                let def = &data::ITEMS[d.item as usize];
                self.draw_tmp.push((
                    d.y - 1.0,
                    [
                        D_DROP,
                        d.item as f32,
                        d.x,
                        d.y,
                        0.0,
                        0.0,
                        d.age,
                        def.rarity as u8 as f32,
                        d.count as f32,
                        d.pop,
                        0.0,
                        0.0,
                    ],
                ));
            }
            for a in self.marks.iter().filter(|a| a.t > 0.0) {
                self.draw_tmp.push((
                    -1e9 + a.y,
                    [
                        D_AREA,
                        a.shape as u8 as f32,
                        a.x,
                        a.y,
                        a.a,
                        a.len,
                        a.t,
                        a.r,
                        (a.t / a.wait).min(1.0),
                        (a.color & 0xFFFFFF) as f32,
                        0.0,
                        0.0,
                    ],
                ));
            }
            for a in &self.areas {
                if a.x < x0 - a.r || a.x > x1 + a.r || a.y < y0 - a.r || a.y > y1 + a.r {
                    continue;
                }
                // yer efektleri en altta çizilir (anahtar çok küçük)
                let key = if matches!(
                    a.kind,
                    AreaKind::ToxicPuddle
                        | AreaKind::Heal
                        | AreaKind::Shockwave
                        | AreaKind::Fire
                        | AreaKind::Ice
                ) {
                    -1e9 + a.y
                } else {
                    a.y + 1.0
                };
                self.draw_tmp.push((
                    key,
                    [
                        D_AREA,
                        a.kind as u8 as f32,
                        a.x,
                        a.y,
                        0.0,
                        0.0,
                        a.max_life - a.life,
                        a.r,
                        a.life / a.max_life,
                        0.0,
                        0.0,
                        0.0,
                    ],
                ));
            }
            for z in &self.zombies {
                if z.x < x0 || z.x > x1 || z.y < y0 || z.y > y1 {
                    continue;
                }
                // can her zaman gider (Kotlin seviyenin yanında "kalan/azami" yazar); çubuk yalnız yakın zamanda vurulduysa
                let bar = (z.bar_t > 0.0 || z.boss) && z.state != ZState::Dead;
                let hp = if z.state != ZState::Dead {
                    (z.hp / z.max_hp).max(0.0)
                } else {
                    -1.0
                };
                // 1 → 0: vuruş anı parlar, geri sekme bu oranla söner
                let flash = (z.flash_t / 0.1).clamp(0.0, 1.0);
                // bit 0: öfkeli, bit 1: can çubuğu görünsün; üstü: azami can
                let special = if z.enraged || z.fury_t > 0.0 {
                    1.0
                } else {
                    0.0
                } + if bar { 2.0 } else { 0.0 }
                    + if z.guard_t > 0.0 { 4.0 } else { 0.0 }
                    + 8.0 * z.max_hp.round().min(2_000_000.0);
                self.draw_tmp.push((
                    z.y,
                    [
                        D_ZOMBIE,
                        // temel tür + 8 × bölge yaratığı (Kotlin ayırır)
                        (z.kind as u8 + z.species * 8) as f32,
                        z.x,
                        z.y,
                        z.dir as f32,
                        z.anim as f32,
                        // patron saldırırken geçen süre değil vuruşa kalan süre: gövdesi vuruşla aynı anda iner
                        if z.lord > 0
                            && z.lord as usize <= crate::boss::LORDS
                            && z.state == ZState::Attack
                        {
                            z.timer - 0.3
                        } else {
                            z.anim_t
                        },
                        flash,
                        hp,
                        z.level as f32,
                        // saydamlık + 2 × patron (Kotlin ayırır)
                        z.alpha + 2.0 * z.lord as f32,
                        special,
                    ],
                ));
            }
            for p in &self.projectiles {
                if p.x < x0 || p.x > x1 || p.y < y0 || p.y > y1 {
                    continue;
                }
                let ang = p.vx.atan2(p.vy);
                self.draw_tmp.push((
                    p.y + 30.0,
                    [
                        D_PROJ,
                        p.kind as u8 as f32,
                        p.x,
                        p.y,
                        0.0,
                        0.0,
                        p.life,
                        ang,
                        0.0,
                        0.0,
                        0.0,
                        0.0,
                    ],
                ));
            }
            for (i, v) in self.vehicles.iter().enumerate() {
                if v.x < x0 || v.x > x1 || v.y < y0 || v.y > y1 {
                    continue;
                }
                let driver = if v.driver {
                    self.progress.character as f32
                } else {
                    -1.0
                };
                let hp = v.hp / VEHICLES[v.kind].hp;
                let wreck = if v.wrecked { 1.0 } else { 0.0 };
                self.draw_tmp.push((
                    v.y,
                    [
                        D_VEHICLE,
                        v.kind as f32,
                        v.x,
                        v.y,
                        Game::vehicle_dir(v.angle) as f32,
                        // 3B araç: sürekli açı (derece; yön kuralı dir ile aynı)
                        v.angle.to_degrees(),
                        v.speed,
                        driver,
                        hp,
                        wreck,
                        i as f32,
                        0.0,
                    ],
                ));
            }
            // V12.2 gezgin tüccarın kamyoneti (sürücüsüz araç olarak; binilmez)
            for c in &self.caravans {
                if c.x < x0 || c.x > x1 || c.y < y0 || c.y > y1 {
                    continue;
                }
                // yolu bozuk bölgelere (kül, çöl, bataklık) kamyonla değil ciple gelir
                let rough = if (2..=crate::areas::SWAMP).contains(&c.area) {
                    1.0
                } else {
                    0.0
                };
                self.draw_tmp.push((
                    c.y,
                    [
                        D_VEHICLE,
                        crate::caravan::TRUCK as f32,
                        c.x,
                        c.y,
                        Game::vehicle_dir(c.angle) as f32,
                        c.angle.to_degrees(),
                        c.speed,
                        -1.0,
                        1.0,
                        0.0,
                        -1.0,
                        rough,
                    ],
                ));
            }
            for n in &self.npcs {
                if n.x < x0 || n.x > x1 || n.y < y0 || n.y > y1 {
                    continue;
                }
                // keskin nişancı kulede: kule yüksekliği kadar yukarıda çizilir
                // karakter kodu: 4 asker, 5 tüccar, 6 görevci, 7 doktor, 8 tamirci, 9 köpek eğitmeni
                let (ch, anim, lift) = if n.kind == 0 {
                    (4.0, A_RIFLE_IDLE as f32, 1.0)
                } else {
                    (
                        4.0 + n.kind as f32,
                        if n.goal.is_some() {
                            A_WALK as f32
                        } else {
                            A_IDLE as f32
                        },
                        0.0,
                    )
                };
                self.draw_tmp.push((
                    n.y + 2.0,
                    [
                        D_HUMAN,
                        ch,
                        n.x,
                        n.y,
                        n.dir as f32,
                        anim,
                        n.anim_t,
                        0.0,
                        0.0,
                        0.0,
                        0.0,
                        -2.0 - lift,
                    ],
                ));
            }
            for (ri, r) in self.remotes.iter().enumerate() {
                // kişisel üs: herkesin üssü aynı yerde; başka oyuncular orada görünmez
                if r.x < x0 || r.x > x1 || r.y < y0 || r.y > y1 || Game::in_home(r.x, r.y) {
                    continue;
                }
                self.draw_tmp.push((
                    r.y,
                    [
                        D_HUMAN,
                        r.character as f32,
                        r.x,
                        r.y,
                        r.dir as f32,
                        r.anim as f32,
                        r.anim_t,
                        0.0,
                        r.equip[0],
                        r.equip[1],
                        r.equip[2],
                        ri as f32,
                    ],
                ));
            }
            if self.player.vehicle.is_none() && !self.passenger {
                let p = &self.player;
                let flash = if p.flash_t > 0.0 {
                    1.0
                } else if p.cloak_t > 0.0 {
                    2.0
                } else {
                    0.0
                };
                let eq = self.equip_codes();
                let (anim, clock) = self.anim_state();
                self.draw_tmp.push((
                    p.y,
                    [
                        D_HUMAN,
                        self.progress.character as f32,
                        p.x,
                        p.y,
                        p.dir as f32,
                        anim as f32,
                        clock,
                        flash,
                        eq[0],
                        eq[1],
                        eq[2],
                        -1.0,
                    ],
                ));
            }
            if let Some(e) = self.opening_child() {
                self.draw_tmp.push(e);
            }
            if let Some(e) = self.dog_draw() {
                self.draw_tmp.push(e);
            }
            self.draw_bases(x0, y0, x1, y1);
            // derinliğe göre sıra: 52 baytlık kayıtları kararlı sıralamayla taşımak yerine (anahtar, dizin) çiftleri sıralanır
            // (eşit derinlikte ekleme sırası korunur: dizin alt 32 bitte); kayıtlar çıktıya bir kez kopyalanır
            self.draw_idx.clear();
            if self.scene.is_some() {
                // sahnede yalnız dünya ve sahnenin kişileri görünür
                let mut list = std::mem::take(&mut self.draw_tmp);
                list.retain(|(_, r)| {
                    r[0] == D_STATIC
                        || r[0] == D_VEHICLE
                        || r[0] == D_HUMAN && r[1] >= 5.0 && !self.scene_has_npc(r[1] as u8 - 4)
                });
                list.extend(self.scene_actors());
                self.draw_tmp = list;
            }
            for (i, (y, _)) in self.draw_tmp.iter().enumerate() {
                let b = y.to_bits();
                let key = if b & 0x8000_0000 != 0 {
                    !b
                } else {
                    b | 0x8000_0000
                };
                self.draw_idx.push(((key as u64) << 32) | i as u64);
            }
            self.draw_idx.sort_unstable();
            let cap = out.len() / STRIDE;
            let n = self.draw_tmp.len().min(cap);
            for (k, &e) in self.draw_idx.iter().take(n).enumerate() {
                let rec = &self.draw_tmp[(e & 0xFFFF_FFFF) as usize].1;
                out[k * STRIDE..(k + 1) * STRIDE].copy_from_slice(rec);
            }
            n
        }

        /// HUD dizisi (Kotlin Native.HUD_* ile aynı sıra)
        pub fn hud(&self) -> [f32; HUD_N] {
            let p = &self.player;
            let g = &self.progress;
            let w = self.weapon();
            let mag = g.mag(w.item) as f32;
            let ammo = if w.mag == 0 {
                -1.0
            } else if w.ammo.is_empty() {
                // sınırsız yedek (yalnız şarjör)
                999.0
            } else {
                g.inv.count_id(w.ammo) as f32
            };
            let near_v = if p.vehicle.is_none() && self.nearest_vehicle(70.0).is_some() {
                1.0
            } else {
                0.0
            };
            let near_m = self.near_caravan().is_some();
            let boss = self
                .zombies
                .iter()
                .find(|z| z.boss && z.state != ZState::Dead && (z.x - p.x).hyp(z.y - p.y) < 1400.0);
            let (bhp, bmax, lord) = boss.map_or((-1.0, 0.0, 0), |b| (b.hp, b.max_hp, b.lord));
            let veh = p.vehicle.map(|i| &self.vehicles[i]);
            [
                p.hp,
                g.max_hp(),
                g.roll_cd(),
                p.heavy_cd / HEAVY_CD,
                g.xp as f32,
                (if g.level >= crate::progress::MAX_LEVEL {
                    crate::progress::xp_to_master(g.master)
                } else {
                    crate::progress::xp_to_next(g.level)
                }) as f32,
                g.level as f32,
                g.points as f32,
                g.gold as f32,
                g.kills as f32,
                p.x,
                p.y,
                if p.dead { 1.0 } else { 0.0 },
                p.shield,
                self.light(),
                data::weapon_for(&g.eq.weapon) as f32,
                mag,
                ammo,
                if p.reload_t > 0.0 { 1.0 } else { 0.0 },
                p.ability_cd,
                g.character as f32,
                g.char_level[g.character] as f32,
                near_v,
                if near_m { 1.0 } else { 0.0 },
                self.water.swell(),
                if veh.is_some() { 1.0 } else { 0.0 },
                veh.map_or(0.0, |v| v.fuel),
                veh.map_or(0.0, |v| v.hp / VEHICLES[v.kind].hp),
                bhp,
                bmax,
                p.poison_t,
                p.zone as f32,
                p.speed_t,
                p.power_t,
                p.heal_t,
                p.pot_cd[0],
                p.pot_cd[1],
                p.pot_cd[2],
                p.food_t.max(0.0),
                p.energy_t,
                if self.pvp_at(p.x, p.y) { 1.0 } else { 0.0 },
                g.tool_tier("t_axe_"),
                g.tool_tier("t_pick_"),
                lord as f32,
                self.deep_state(),
                self.opening_state(),
                self.opening_goal().0,
                self.opening_goal().1,
            ]
        }

        /// Radar: [x, y, tür, ...] — tür: 0 zombi, 1 boss, 2 araç, 3 tüccar, 4 uzak oyuncu, 5 görev hedefi, 6 devlet üssü, 7 asker
        pub fn radar(&self, out: &mut [f32]) -> usize {
            let mut k = 0;
            let mut push = |x: f32, y: f32, t: f32, out: &mut [f32]| {
                if k + 3 <= out.len() {
                    out[k] = x;
                    out[k + 1] = y;
                    out[k + 2] = t;
                    k += 3;
                }
            };
            let (px, py) = (self.player.x, self.player.y);
            for z in &self.zombies {
                if z.state != ZState::Dead && z.alpha > 0.3 {
                    push(z.x, z.y, if z.boss { 1.0 } else { 0.0 }, out);
                }
            }
            for v in &self.vehicles {
                if !v.wrecked && (v.x - px).hyp(v.y - py) < 3000.0 {
                    push(v.x, v.y, 2.0, out);
                }
            }
            for c in &self.caravans {
                push(c.x, c.y, 3.0, out);
            }
            for r in &self.remotes {
                if !Game::in_home(r.x, r.y) {
                    push(r.x, r.y, 4.0, out);
                }
            }
            // keşfedilen devlet üsleri (6) ve düşman askerler (7)
            let cell = crate::world::MAP_PX / crate::progress::FOG_N as f32;
            for b in crate::bases::base_defs() {
                let (bx, by) = b.pos();
                if (bx - px).hyp(by - py) < 6000.0
                    && self
                        .progress
                        .explored((bx / cell) as usize, (by / cell) as usize)
                {
                    push(bx, by, 6.0, out);
                }
            }
            for s in &self.soldiers {
                if s.dead_t <= 0.0 {
                    push(s.x, s.y, 7.0, out);
                }
            }
            for (x, y) in self.story_targets() {
                push(x, y, 5.0, out);
            }
            // V18: bulunulan bölgedeki kamp karakterleri (8) ve önemli yerler (9): nerede ne olduğu haritada belli olsun
            let here = crate::areas::area_at(px, py);
            for n in &self.npcs {
                if matches!(n.kind, 1..=5 | 7 | 8) && crate::areas::area_at(n.x, n.y) == here {
                    push(n.x, n.y, 8.0, out);
                }
            }
            for l in crate::world::LANDMARKS {
                let (lx, ly) = l.pos();
                if crate::areas::area_at(lx, ly) == here {
                    push(lx, ly, 9.0, out);
                }
            }
            let _ = (STATIC_NAMES.len(), ZOMBIES.len());
            k / 3
        }

        pub fn take_events_json(&mut self) -> String {
            if self.events.is_empty() {
                return "[]".into();
            }
            let s = serde_json::to_string(&self.events).unwrap_or_else(|_| "[]".into());
            self.events.clear();
            s
        }
    }
}

pub mod net {
    //! Çevrimiçi eşitleme: ev sahibi zombi anlık görüntüsü üretir, istemciler uygular.
    //! Kayıt (NET_STRIDE): id, tür, x, y, yön, anim, anim_t, can, maks_can, seviye, alfa, bayrak(1 öfke, 2 boss, 4 ölü)
    use crate::data::ZKind;
    use crate::game::*;
    #[allow(unused_imports)]
    use crate::Hyp;

    pub const NET_STRIDE: usize = 12;

    fn kind_of(k: u8) -> ZKind {
        match k {
            1 => ZKind::Runner,
            2 => ZKind::Dog,
            3 => ZKind::Toxic,
            4 => ZKind::Dark,
            5 => ZKind::Tank,
            6 => ZKind::Mystery,
            7 => ZKind::Titan,
            _ => ZKind::Walker,
        }
    }

    impl Game {
        /// Ev sahibi: yaşayan zombilerin anlık görüntüsü; yazılan kayıt sayısını döndürür.
        pub fn net_snapshot(&self, out: &mut [f32]) -> usize {
            let mut n = 0;
            for z in &self.zombies {
                if (n + 1) * NET_STRIDE > out.len() {
                    break;
                }
                if z.decoy && z.state == ZState::Dead {
                    continue;
                }
                let flags = (z.enraged as u8)
                    | ((z.boss as u8) << 1)
                    | (((z.state == ZState::Dead) as u8) << 2);
                let rec = [
                    z.id as f32,
                    (z.kind as u8 + z.species * 8) as f32,
                    z.x,
                    z.y,
                    z.dir as f32,
                    z.anim as f32,
                    z.anim_t,
                    z.hp,
                    z.max_hp,
                    z.level as f32,
                    z.alpha,
                    flags as f32,
                ];
                out[n * NET_STRIDE..(n + 1) * NET_STRIDE].copy_from_slice(&rec);
                n += 1;
            }
            n
        }

        /// İstemci: ev sahibinin görüntüsünü uygular (eksikleri oluşturur, olmayanları siler).
        pub fn net_apply(&mut self, data: &[f32]) {
            let mut seen = Vec::with_capacity(data.len() / NET_STRIDE);
            for r in data.chunks(NET_STRIDE) {
                if r.len() < NET_STRIDE {
                    break;
                }
                let id = r[0] as u32;
                seen.push(id);
                let idx = self.zombies.iter().position(|z| z.id == id);
                let i = match idx {
                    Some(i) => i,
                    None => {
                        // tür alanı: temel tür + 8 × (bölge yaratığı indeksi + 1)
                        let code = r[1] as u32;
                        let s = (code / 8) as u8;
                        let mut z = if crate::data::species(s).is_some() {
                            self.make_species(s, r[9] as u32, r[2], r[3])
                        } else {
                            self.make_zombie(kind_of((code % 8) as u8), r[9] as u32, r[2], r[3])
                        };
                        z.id = id;
                        self.zombies.push(z);
                        self.zombies.len() - 1
                    }
                };
                let now = self.time;
                let z = &mut self.zombies[i];
                let flags = r[11] as u8;
                // iki görüntü arası hız (sıçrama/ışınlanmada sıfır)
                let gap = now - z.snap_at;
                let (vx, vy) = if idx.is_some() && gap > 0.05 && gap < 1.0 {
                    ((r[2] - z.snap_x) / gap, (r[3] - z.snap_y) / gap)
                } else {
                    (0.0, 0.0)
                };
                let fast = vx.hyp(vy) > 900.0;
                z.snap_vx = if fast { 0.0 } else { vx };
                z.snap_vy = if fast { 0.0 } else { vy };
                z.snap_at = now;
                z.snap_x = r[2];
                z.snap_y = r[3];
                z.dir = r[4] as u8 & 7;
                let anim = r[5] as u8;
                if anim != z.anim {
                    z.anim = anim;
                    z.anim_t = r[6];
                }
                if r[7] < z.hp {
                    z.bar_t = 3.0;
                }
                z.hp = r[7];
                z.max_hp = r[8];
                z.level = r[9] as u32;
                z.alpha = r[10];
                z.enraged = flags & 1 != 0;
                z.boss = flags & 2 != 0;
                if flags & 4 != 0 {
                    z.state = ZState::Dead;
                } else if z.state == ZState::Dead {
                    z.state = ZState::Chase;
                }
            }
            self.zombies.retain(|z| seen.contains(&z.id));
        }

        /// Ev sahibi: istemciden gelen vuruşu uygula (killer: Kotlin'in oyuncu tablosundaki sırası).
        pub fn net_hit(&mut self, id: u32, dmg: f32, kx: f32, ky: f32, stun: bool, killer: i32) {
            if let Some(i) = self.zombies.iter().position(|z| z.id == id) {
                self.kill_credit = killer;
                let mode = self.net;
                self.net = 1;
                self.hurt_zombie(i, dmg, false, kx, ky, stun, false);
                self.net = mode;
                self.kill_credit = -1;
            }
        }

        /// Ağ modu değişimi. İstemciden ev sahibine geçerken zombiler kaldığı yerden çalışmaya devam eder.
        pub fn set_net(&mut self, mode: u8) {
            if self.net == 2 && mode != 2 {
                for z in self.zombies.iter_mut() {
                    z.x = z.snap_x;
                    z.y = z.snap_y;
                    if z.state != ZState::Dead {
                        z.state = ZState::Wander;
                        z.timer = 0.5;
                    }
                }
            }
            if mode == 2 && self.net != 2 {
                self.zombies.clear();
            }
            // kimlik çakışmasını önle
            if mode == 1 {
                let mx = self.zombies.iter().map(|z| z.id).max().unwrap_or(0);
                self.next_zid = self.next_zid.max(mx + 1);
            }
            self.net = mode;
        }

        /// Ağdan gelen öldürme ödülü (bu oyuncu öldürdü, ev sahibi hesapladı).
        pub fn net_kill(&mut self, kind: u8, level: u32, x: f32, y: f32) {
            let z = self.make_zombie(kind_of(kind), level, x, y);
            self.kill_rewards(z);
        }

        /// Ev sahibinden gelen zombi hasarı.
        pub fn net_damage(&mut self, v: f32, poison: bool) {
            if poison {
                self.player.poison_t = self.player.poison_t.max(4.0);
            }
            self.damage_player(v);
        }

        /// Yolcu modu: sürücünün konumunu takip et.
        pub fn ride(&mut self, on: bool, x: f32, y: f32) {
            if on && self.player.vehicle.is_some() {
                return;
            }
            self.passenger = on;
            if on {
                self.player.x = x;
                self.player.y = y;
                self.player.anim = A_RIDE;
            } else {
                let (mut px, mut py) = (x + 60.0, y + 20.0);
                self.world.resolve(
                    &mut px,
                    &mut py,
                    14.0,
                    self.progress.level >= crate::progress::CITY_LEVEL,
                    &mut self.scratch,
                );
                self.player.x = px;
                self.player.y = py;
                self.player.anim = A_IDLE;
            }
        }
    }
}
