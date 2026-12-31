//! Hikâye: NPC konuşmaları, rehberin öğretici görev zinciri (Sv 5'e kadar) ve görevcinin ana görev zinciri.
//! Görev bir NPC'den konuşarak alınır, hedef tamamlanınca aynı NPC'ye dönülüp teslim edilir.
use crate::data::{self, ZKind};
use crate::game::{Event, Game, ZState};
use crate::world::{self, Zone};
#[allow(unused_imports)]
use crate::Hyp;
use serde::{Deserialize, Serialize};
use serde_json::{json, Value};

/// NPC türleri (game::Npc.kind)
pub const N_MERCHANT: u8 = 1;
pub const N_QUEST: u8 = 2;
pub const N_DOCTOR: u8 = 3;
pub const N_MECHANIC: u8 = 4;
pub const N_TRAINER: u8 = 5;
pub const N_GUIDE: u8 = 6;
/// V8: büyücü (kampta ve kişisel üste; ışınlanma)
pub const N_WIZARD: u8 = 7;
/// V11: şehir güvenli bölgesindeki komutan (Sv 10 şehir öğreticisi: arena, eğitim üssü)
pub const N_COMMANDER: u8 = 8;
/// Ayna Gölü'ndeki balıkçı Nadya
pub const N_ANGLER: u8 = 9;

/// NPC adı ve unvanı
pub fn npc_name(kind: u8) -> (&'static str, &'static str) {
    match kind {
        N_MERCHANT => ("Tüccar Marco", "Tüccar"),
        N_QUEST => ("Yaşlı Silas", "Görevci"),
        N_DOCTOR => ("Doktor Elena", "Doktor"),
        N_MECHANIC => ("Tamirci Viktor", "Tamirci"),
        N_TRAINER => ("Eğitmen Jack", "Köpek Eğitmeni"),
        N_GUIDE => ("Öğretici", "İlk Adımlar"),
        N_WIZARD => ("Büyücü Aldric", "Büyücü"),
        N_COMMANDER => ("Komutan Diana", "Komutan"),
        N_ANGLER => ("Balıkçı Nadya", "Balıkçı"),
        _ => ("Kule Askeri", "Muhafız"),
    }
}

#[derive(Clone, Copy, Debug, PartialEq)]
pub enum Goal {
    /// bir NPC ile konuş
    Talk(u8),
    /// zombi öldür (bölge şartı isteğe bağlı)
    Kill(Option<Zone>),
    KillKind(ZKind),
    /// üs askeri etkisiz bırak (Cephe Hattı)
    Soldier,
    Chop,
    Craft(&'static str),
    Use(&'static str),
    /// cebe bir eşya koy
    Pocket,
    Roll,
    /// yerden eşya topla
    Loot,
    /// bir yere git (LANDMARKS kimliği)
    Reach(&'static str),
    /// bir yerin çevresinde zehirli yaratık öldür
    Cleanse(&'static str),
    Level,
    Dog,
    /// V11: eğitim üssünü ele geçir (bombalanıp şehirde uyanınca tamamlanır)
    Train,
    /// V16: kaya kır (kazma ya da yumruk)
    Mine,
    /// V16: elindeki silah/alet bu kimlikle başlıyorsa tamamlanır (canlı okunur: zaten kuşanılıysa hemen biter)
    Equip(&'static str),
    /// V18: üstündeki zırh parçası sayısı (kask, ceket, pantolon, bot; canlı okunur)
    Wear,
    /// bölge patronunu yen (boss::BOSSES kimliği)
    Boss(&'static str),
    /// görevi verenin sorusuna cevap: konu ve iki seçenek
    Choice(&'static str, [&'static str; 2]),
    /// V18: arayüz ve sistem olayı (ışınlanma, harita, yetenek ağacı, sohbet, satış, araç siparişi…)
    Ping(&'static str),
}

pub struct Quest {
    pub id: &'static str,
    pub giver: u8,
    pub title: &'static str,
    /// takipçide görünen kısa yönerge
    pub hint: &'static str,
    /// görev verilirken NPC'nin söyledikleri
    pub talk: &'static [&'static str],
    /// teslimde söyledikleri
    pub done: &'static str,
    pub goal: Goal,
    pub count: u32,
    pub min_level: u32,
    pub gold: u32,
    pub xp: u32,
    pub items: &'static [(&'static str, u32)],
    /// kabulde verilen malzeme (ör. üretim öğretirken)
    pub start_items: &'static [(&'static str, u32)],
}

macro_rules! q {
    ($id:expr, $giver:expr, $title:expr, $hint:expr, [$($t:expr),*], $done:expr, $goal:expr, $count:expr, $lvl:expr, $gold:expr, $xp:expr, $items:expr, $start:expr) => {
        Quest { id: $id, giver: $giver, title: $title, hint: $hint, talk: &[$($t),*], done: $done, goal: $goal, count: $count,
                min_level: $lvl, gold: $gold, xp: $xp, items: $items, start_items: $start }
    };
}

/// Öğretici zinciri (kendi kendine ilerler, NPC'si yok): zombi öldürmekten üretime kadar her şeyi öğretir.
pub const GUIDE: &[Quest] = &[
    q!("g1", N_GUIDE, "İlk Adımlar", "Kamptan Çık, 3 Zombi Öldür",
       ["Uyandın. Dünya çöktü ama bu kamp hâlâ ayakta.",
        "Sol joystick ile yürürsün; sonuna kadar itersen koşarsın. Sağ joystick saldırıdır: çevirdiğin yöne vurursun.",
        "Kampın dışındaki ormanda aylak zombiler dolaşıyor. 3 tanesini indir."],
       "İşte bu! Yumrukların iş görüyor. Ama bir zombi sürüsü seni kolayca köşeye sıkıştırır…",
       Goal::Kill(None), 3, 1, 20, 40, &[("bandage", 2)], &[]),
    q!("g2", N_GUIDE, "Takla At", "Takla Tuşuyla 2 Kez Yuvarlan",
       ["Kuşatıldığında kaçmayı bilmelisin. Sağdaki takla tuşu seni baktığın yöne yuvarlar.",
        "Yuvarlanırken hiçbir saldırı sana işlemez. 2 kez takla at."],
       "Çevik bir hayatta kalan! Takla 5 saniyede bir dolar, iyi zamanla.",
       Goal::Roll, 2, 1, 10, 30, &[], &[]),
    q!("g3", N_GUIDE, "Ganimet", "Yerden 3 Eşya Topla",
       ["Ölen zombilerden malzeme düşer: kumaş, kemik, reçine…",
        "Üstünden geçmen yeter, çantana girer. 3 eşya topla."],
       "Malzeme her şeydir. Ne kadar çok toplarsan o kadar çok üretirsin.",
       Goal::Loot, 3, 1, 15, 40, &[], &[]),
    q!("g4", N_GUIDE, "İlk Üretim", "Çantadan Üret: 1 Bandaj",
       ["Şimdi üretmeyi öğrenelim. Çantana 2 kumaş ve 1 reçine kondu.",
        "Çantadaki Üret tuşundan Bandaj'ı seç ve üret. Her şey her yerde üretilir; yeter ki malzemen olsun."],
       "Harika! Kendi bandajını yapan biri kolay kolay ölmez.",
       Goal::Craft("bandage"), 1, 1, 20, 50, &[], &[("cloth", 2), ("resin", 1)]),
    q!("g4b", N_GUIDE, "Taş Balta", "Üret: 1 Taş Balta (Silah Ve Alet Sekmesi)",
       ["Ağaçlar sağlamdır: her birinin 500 canı var. Yumrukla 20 kez vurman gerekir.",
        "Çantana odun, taş ve ip kondu. Üretimdeki Silah Ve Alet sekmesinden Taş Balta yap.",
        "Baltayı elinde tutunca ağaca her vuruşun 50 can götürür (yumrukla 25). Demir balta 100 götürür, onu da aynı ekranda yaparsın."],
       "İşte gerçek bir hayatta kalan aleti! Kazmayı da aynı yerden yaparsın; kayalara işler.",
       Goal::Craft("t_axe_stone"), 1, 1, 15, 40, &[], &[("wood", 6), ("stone", 4), ("rope", 1)]),
    q!("g4c", N_GUIDE, "Baltayı Kuşan", "Çantadan Taş Baltayı Kuşan",
       ["Çantayı aç, Taş Balta'ya dokun ve Kuşan'ı seç. Balta yalnız elindeyken ağacı hızlı keser; zombiye de vurabilirsin."],
       "Elinde balta olan biri kolay kolay yenilmez. Artık ağaç keselim.",
       Goal::Equip("t_axe_"), 1, 1, 10, 30, &[], &[]),
    q!("g4a", N_GUIDE, "Odun Topla", "1 Ağaç Kes",
       ["Şimdi baltanı dene. Kampın çevresindeki ağaçlardan birine yürü ve vurmaya devam et.",
        "Ağaç devrilince odun düşer; çamlardan reçine de çıkar. Odun üretimin temelidir."],
       "Gördün mü? Balta olunca iş hızlanıyor. Odun ve taş her zaman lazım olacak.",
       Goal::Chop, 1, 1, 15, 40, &[], &[]),
    q!("g4d", N_GUIDE, "Taş Kazma", "Üret: 1 Taş Kazma",
       ["Çantana odun, taş ve ip kondu. Aynı sekmeden Taş Kazma yap."],
       "Kazma kayaya, balta ağaca. Basit ve etkili.",
       Goal::Craft("t_pick_stone"), 1, 1, 15, 40, &[], &[("wood", 6), ("stone", 6), ("rope", 1)]),
    q!("g4e", N_GUIDE, "Kaya Kır", "1 Kaya Kır",
       ["Kayalar da odun kadar önemli: taş, duvar ve alet demek. Hepsinin 500 canı var.",
        "Çantadan Taş Kazma'yı kuşan: alet yalnız elindeyken kayaya güçlü vurur. Sonra bir kayaya yürüyüp vurmaya devam et.",
        "Kaya parçalanınca taş düşer; ara sıra hurda da çıkar. Hurda silah üretiminin temelidir."],
       "Taş ve hurda her şeyin temelidir. Sakın sıkılma, hepsi lazım olacak.",
       Goal::Mine, 1, 1, 15, 40, &[], &[]),
    q!("g4f", N_GUIDE, "İlk Silah", "Üret: 1 Sopa",
       ["Yumruk ilk günler için yeter ama zombiler yenilenir. Gerçek bir silaha ihtiyacın var.",
        "Çantana odun ve hurda kondu. Silah Ve Alet sekmesinden Sopa yap: yavaş ama ağır vurur ve sersemletir."],
       "Güzel iş! Daha iyi silahlar üretimde ve tüccarda: katana, tabanca, tüfek…",
       Goal::Craft("w_bat"), 1, 1, 20, 50, &[], &[("wood", 8), ("scrap", 2)]),
    q!("g4g", N_GUIDE, "Silahını Kuşan", "Çantadan Sopayı Kuşan",
       ["Silahını Çanta'dan Kuşan'la elinde tut. Savaşta sağ joystick silahınla vurur; ateşli silahlarda mermi şarjörden gelir."],
       "Silahın elinde. Artık zombi sürüsü seni o kadar korkutmaz.",
       Goal::Equip("w_bat"), 1, 1, 10, 30, &[], &[]),
    q!("g4h", N_GUIDE, "Zırh Giy", "Çantadan Kaskı Ve Ceketi Kuşan",
       ["Zırh gelen hasarı azaltır. Kask, ceket, pantolon ve bot ayrı yuvalardadır.",
        "Çantana basit bir kask ve ceket kondu. Çantayı aç, eşyaya dokun ve Kuşan'a bas; eşya sol taraftaki ekipman yuvasına oturur."],
       "Zırhın seni korur. Giydiğin eşyalar kullandıkça yıpranır; güvenli bölgede ya da Tamirci Viktor'da onarılır.",
       Goal::Wear, 2, 1, 15, 40, &[], &[("helm_basic", 1), ("jacket_basic", 1)]),
    q!("g5", N_GUIDE, "Cebini Hazırla", "Çantada Bir Eşyayı Cebe Sürükle",
       ["Savaşın ortasında çantayı açmaya vaktin olmaz.",
        "Çantayı aç, bir bandaja ya da iksire basılı tut ve soldaki ceplerden birine sürükle.",
        "Cepteki eşyalar ekranın altında tuş olur: tek dokunuşla kullanırsın."],
       "Artık hazırlıklısın. Ceplerin bekleme süresini de gösterir.",
       Goal::Pocket, 1, 1, 10, 30, &[("potion_heal", 1)], &[]),
    q!("g5b", N_GUIDE, "Cepten Kullan", "Cebindeki Bandajı Kullan",
       ["Cepteki eşyaya dokununca kullanılır: yiyecekler ve iksirler canını yeniler, bandaj yarayı sarar.",
        "Çantana bir bandaj kondu. Cebine koyup ekranın altından dokun."],
       "İşte hızlı müdahale! Kullanım sonrası eşya bekleme süresine girer.",
       Goal::Use("bandage"), 1, 1, 10, 30, &[], &[("bandage", 1)]),
    q!("g6", N_GUIDE, "Tüccarla Tanış", "Tüccar Marco ile Konuş",
       ["Marco gezgin tüccardır: kamyonetiyle bölgenin duraklarını dolaşır, her gelişinde başka mallar getirir.",
        "Haritada altın kese işaretini bul, onunla bir konuş. Fazla malzemeni de ona satarsın."],
       "Marco'yla anlaştın mı? Fiyatlarına dikkat et, kurnaz adamdır.",
       Goal::Talk(N_MERCHANT), 1, 1, 10, 30, &[], &[]),
    q!("g6s", N_GUIDE, "Eşya Sat", "Marco'ya Bir Eşya Sat",
       ["Marco fazla malzemeni satın alır. Onunla konuşurken Satış bölümünü aç, bir eşyaya dokun ve Sat'a bas.",
        "Çantana satacak birkaç kumaş kondu."],
       "Altın kazandın! Silah ve zırhı satmadan önce düşün; onarıp kullanmak çoğu zaman daha kârlıdır.",
       Goal::Ping("sell"), 1, 1, 10, 30, &[], &[("cloth", 3)]),
    q!("g6b", N_GUIDE, "Büyücüyle Tanış", "Büyücü Aldric ile Konuş",
       ["Ateşin doğusunda mor cüppeli biri durur: Büyücü Aldric.",
        "Bölgeler ayrı haritalardır; aralarında yalnız o ışınlar. Kişisel üssüne de o götürür, 10. seviyede şehre ve Cephe Hattı'na da.",
        "Git, kendini tanıt."],
       "Aldric tuhaf adamdır ama sözünü tutar. Bölgeden bölgeye onunla geçersin.",
       Goal::Talk(N_WIZARD), 1, 1, 10, 30, &[], &[]),
    q!("g6c", N_GUIDE, "Işınlan", "Aldric'le Kişisel Üssüne Işınlan Ve Geri Dön",
       ["Aldric'le konuşunca bölge listesi açılır. Kişisel Üssüm'ü seç: orası yalnız senindir, duvarla çevrilidir ve ücretsizdir.",
        "Önce üsse ışınlan, sonra üssündeki Aldric'ten Başlangıç Ormanı'na geri dön. Büyü her kullanımdan sonra kısa süre dinlenir."],
       "Işınlanmayı öğrendin! Üssün güvenli bir depodur: sandıklarını orada kurarsın. Yeni bölgelerde Aldric yine yolun açar.",
       Goal::Ping("tp"), 2, 1, 20, 50, &[], &[]),
    q!("g6d", N_GUIDE, "Haritayı Aç", "Mini Haritaya Dokun",
       ["Sağ üstteki yuvarlak mini harita çevreni gösterir: kırmızı noktalar zombi, turuncu ünlemler görev, mavi elmaslar önemli yerlerdir.",
        "Haritaya dokun: büyük harita açılır, iki parmakla yakınlaştırırsın."],
       "Harita yolunu bulmanın anahtarı. Karakterler ve yerler adlarıyla işaretlidir.",
       Goal::Ping("map"), 1, 1, 10, 30, &[], &[]),
    q!("g6e", N_GUIDE, "Yetenek Ağacı", "Yetenek Ağacını Aç",
       ["Her seviye yeni güç getirir ama asıl gelişim yetenek ağacındadır. Sol üstteki mor ağaç tuşundan aç.",
        "Düğümler elmasla açılır; ortadan başlayıp bağlı olanlara ilerlersin. Dört dal var: hasar, silah, can ve çeviklik."],
       "Ağaçta ilerledikçe oyun tarzın şekillenir. Fikrini değiştirirsen harcadığın elmas kredi olarak geri döner.",
       Goal::Ping("skills"), 1, 1, 10, 30, &[], &[]),
    q!("g6f", N_GUIDE, "Posta Kutusu", "Posta Kutunu Aç",
       ["Ödüller, destek yanıtları ve klan davetleri postana gelir. Sağ üstteki zarf tuşuna dokun.",
        "Üstünde kırmızı nokta varsa okunmamış posta vardır; ödülleri oradan alırsın."],
       "Postanı düzenli kontrol et: etkinlik ödülleri ve araç siparişleri oraya düşer.",
       Goal::Ping("mail"), 1, 1, 10, 30, &[], &[]),
    q!("g7", N_GUIDE, "Ayakta Kal", "Seviye 5'e Ulaş",
       ["Temel bilgiler bu kadar. Gerisi tecrübe.",
        "Yaşlı Silas'ın görevlerini yap, ormanda zombi avla ve 5. seviyeye ulaş.",
        "5. seviyede sohbet açılır; diğer hayatta kalanlarla konuşabilirsin."],
       "Öğretici bitti. Sohbet açıldı; yalnız değilsin. Yolun açık olsun!",
       Goal::Level, 5, 1, 100, 0, &[("potion_power", 1)], &[]),
    q!("g7b", N_GUIDE, "Sohbet", "Genel Sohbete Bir Mesaj Yaz",
       ["5. seviyede sohbet açıldı. Ekranın altındaki Genel Sohbet çubuğuna dokun ve bir selam yaz.",
        "Klan sohbeti ve özel mesajlar da orada. Küfür ve reklam yasak; kurallara uyarsan sohbet seninle kalır."],
       "Artık yalnız değilsin! Klanlar ve takaslar da sohbetten başlar.",
       Goal::Ping("chat"), 1, 5, 30, 80, &[], &[]),
    // V11 şehir öğreticisi (Sv 10): şehrin güvenli bölgesindeki Komutan Diana
    q!("g8", N_COMMANDER, "Şehre Hoş Geldin", "Banliyö Kavşağı'na Git",
       ["Şehre hoş geldin asker. Ben Komutan Diana; bu surların ardında hayatta kalanları ben toplarım.",
        "Şehir üç kuşaktır: banliyö, merkez ve sanayi. Kuzeydoğudaki eski arena artık boş; Titan her çeyrek saatte başka bir bölgede uyanıyor.",
        "Banliyö Kavşağı'na kadar git, şehri tanı; haritanda işaretledim. Merkeze ve sanayiye güçlenmeden girme."],
       "Şehri tanıdın. Titan büyük ganimet bırakır ama klansız gidene mezar olur.",
       Goal::Reach("suburb_post"), 1, 10, 150, 200, &[("medkit", 2)], &[]),
    q!("g9", N_COMMANDER, "Eğitim Üssü", "Eğitim Üssündeki Askerleri Yen Ve Üssü Ele Geçir",
       ["Asıl savaş Cephe Hattı'nda: devlet üsleri ve klanların kapıştığı yer. Oraya Büyücü Aldric götürür.",
        "Ama önce eğitim. Seni Cephe Karargâhı'nın yanındaki eğitim üssüne gönderiyorum; yalnız sen göreceksin.",
        "İçerideki askerleri indir, sonra ortadaki bayrak halkasında 10 saniye dur. Üs senin olacak… bakalım ne kadar."],
       "Hava saldırısını sağ atlattın! Gerçek üslerde de olur: tuttuğun üssü klanınla savunmalısın. Artık hazırsın asker.",
       Goal::Train, 1, 10, 300, 300, &[("medkit", 3), ("potion_power", 1)], &[]),
];

/// V10 kayıtlarındaki rehber sırası (g1..g7, 7 = bitti) → V11 sırası (g4b, g4a, g6b eklendi; şehir adımları sonda)
pub fn migrate_guide_index(old: usize) -> usize {
    match old {
        0..=3 => old,
        4 | 5 => old + 2,
        _ => old + 3,
    }
}

/// V11 sırasındaki kayıtlar (rehber_v 1: g4a 5. sırada, 12 = bitti) → V16 sırası (g4c, g4d, g4e, g4f, g4g eklendi)
pub fn migrate_guide_v2(old: usize) -> usize {
    match old {
        0..=4 => old,
        5 => 6,
        _ => old + 5,
    }
}

/// Ana hikâye: yedi perde. Her görev bir kişiyi ya da gizemi ilerletir; kimlikler kayda yazılır, silinmez.
pub const MAIN: &[Quest] = &[
    // ---- 1. perde: Kök (Başlangıç Ormanı)
    q!("q1", N_QUEST, "Ormanı Temizle", "Başlangıç Ormanında 5 Zombi Öldür",
       ["Uyandığın ağacı ben diktim, evlat. Altından kimsenin sağ çıktığını görmedim. Sen çıktın.",
        "Ateşin çevresi doldu. Başlangıç Ormanında 5 zombi öldür; bu gece çocuklar uyusun."],
       "Onları indirirken yüzlerine baktın mı? Ben artık bakamıyorum. Al, hak ettin.",
       Goal::Kill(Some(Zone::Forest)), 5, 1, 60, 80, &[], &[]),
    q!("q2", N_QUEST, "Sahra Hastanesi", "1 İlk Yardım Kiti Üret",
       ["Kızım Elena batıdaki sahra hastanesinde. Doktordur. Bana küs değil, yalnızca meşgul… öyle söylüyor.",
        "Malzemesi bitmek üzere. Bandaj, bataklık yosunu ve kurutulmuş deri veriyorum; bir İlk Yardım Kiti üret."],
       "Güzel sarmışsın. Bunu ona sen götür; benden geldiğini söylemesen de olur.",
       Goal::Craft("medkit"), 1, 2, 80, 100, &[], &[("bandage", 2), ("swamp_moss", 1), ("dried_hide", 1)]),
    q!("a_doctor", N_QUEST, "Parlayan Yaralar", "Doktor Elena ile Konuş",
       ["Kiti Elena'ya götür. Batı patikasını izle, beyaz çadırları göreceksin.",
        "Sana yaralarını soracak. Doğruyu söyle; o yalanı benden iyi tanır."],
       "Yaralarının içinde ışık mı görmüş? Hım. Boş ver, evlat. Ateş böceğidir.",
       Goal::Talk(N_DOCTOR), 1, 2, 60, 120, &[("bandage", 2)], &[("medkit", 1)]),
    q!("q3", N_QUEST, "Gizemli Ağacı Keşfet", "Haritadaki Gizemli Ağaca Git",
       ["Elena'ya bakma sen, o her şeye bir ad koymak ister. Bazı şeylerin adı olmamalı.",
        "Ama madem merak ettin: nehrin ötesindeki ağaca bir de uyanıkken git. Yaprağını hiç dökmez. Zombiler yaklaşmaz."],
       "Adını mı söyledi? Otuz yıl önce dikerken ben de duymuştum. Bunu kimseye anlatma.",
       Goal::Reach("tree"), 1, 3, 90, 150, &[("potion_speed", 1)], &[]),
    q!("q4", N_QUEST, "Kışa Odun", "8 Ağaç Kes",
       ["Göl donunca kökler uyur, sis çekilir. O güne kadar ateş sönmemeli.",
        "8 ağaç kes. Yalnız nehrin ötesindekine balta vurma."],
       "Bu odun bize bir hafta yeter. Ağaçlar kesilince inlemedi, değil mi? İyi.",
       Goal::Chop, 8, 3, 70, 120, &[("rope", 2)], &[]),
    q!("q5", N_QUEST, "Uluyan Sürü", "5 Zombi Köpek Öldür",
       ["Geceleri uluyan o yaratıklar bir zamanlar birinin köpeğiydi. Çoğunu Jack büyütmüştü.",
        "5 tanesini huzura kavuştur. Jack bunu kendi yapamaz, istemeye de dili varmaz."],
       "Uluma kesildi. Jack'e uğra; sana gösterecek bir şeyi varmış.",
       Goal::KillKind(ZKind::Dog), 5, 4, 100, 160, &[("bone", 3)], &[]),
    q!("a_jack", N_QUEST, "Isırılmayan Köpekler", "Eğitmen Jack ile Konuş",
       ["Jack doğudaki köpek barınağında. Köpekleri üç kez ısırıldı, üçünde de dönüşmediler.",
        "Bunu yalnız bana söyledi. Git, kendi gözünle gör. Ama Elena'ya henüz bir şey deme."],
       "Demek köpekler toprağı kazıp kök çıkarıyor. Kökü bulup yiyorlar ha? Akıllı hayvanlar.",
       Goal::Talk(N_TRAINER), 1, 5, 80, 180, &[("bone", 2)], &[]),
    q!("q6", N_QUEST, "Benzin Kokusu", "Benzin İstasyonundaki Tamirci Viktor'u Bul",
       ["Kuzeydeki benzin istasyonunda Viktor kalır. Eskiden devletin makinelerini yapardı.",
        "Ne yaptığını sorma, gözleri kaçar. Motorlarımızı onarsın yeter. Git, onunla konuş."],
       "Viktor seni sevmiş. Elleri titriyor muydu? Bir şey bekliyor o adam, biliyorum.",
       Goal::Talk(N_MECHANIC), 1, 5, 80, 180, &[("fuel", 2)], &[]),
    q!("q7", N_QUEST, "Derin Ormanın Sessizliği", "Derin Ormanda 15 Zombi Öldür",
       ["Derin ormanda kuş sesi kesildi. Koşucular bir şeyin çevresinde toplanıyor.",
        "15 tanesini temizle. Bir yere mi bakıyorlar, yoksa bir şeyi mi dinliyorlar, onu öğren."],
       "Dinliyorlar dedin… O zaman ağaçların arasındaki fısıltıyı tek ben duymuyorum.",
       Goal::Kill(Some(Zone::DeepForest)), 15, 6, 160, 300, &[("potion_power", 1)], &[]),
    q!("q8", N_QUEST, "Zehirden Arındır", "Zehirli Kaynakta 6 Zehirli Zombi Öldür",
       ["Batıda, kampın suyunu veren kaynak yeşile döndü. Kök suyun altından geçiyor ve hasta.",
        "Çevresinde 6 zehirli zombi yok et. Panzehirsiz gitme.",
        "Bir de… yer sarsılırsa durma, koş. Ona vurmaya kalkma."],
       "Kaynak duruldu, kurbağalar döndü. Bekle. Ayağının altını hissediyor musun?",
       Goal::Cleanse("spring"), 6, 8, 220, 420, &[("antidote", 3), ("potion_heal", 2)], &[]),
    q!("a_whisper", N_QUEST, "Fısıldayan", "Suskun Açıklık'ta Fısıldayan'ı Yen",
       ["Titan seni ezebilirdi, ezmedi. Neden? Cevabı ormandaki o fısıltı biliyor.",
        "Derin ormanda ağaçsız bir yer var: Suskun Açıklık. Kuşlar üstünden uçmaz. Oraya git.",
        "Yere bak, evlat. Vuracağı yer önce parlar."],
       "O şeyin içinden bir projenin künyesi mi çıktı? Üstünde ne yazıyor… Zenvex mi? Ver onu bana.",
       Goal::Boss("whisperer"), 1, 9, 260, 700, &[("potion_power", 1), ("medkit", 1)], &[]),
    q!("q9", N_QUEST, "Şehre Yolculuk", "Seviye 10'a Ulaş",
       ["Künyenin arkasında bir adres var: Devlet Arşivi, Yıkık Şehir. Ben oraya bir daha adım atmam.",
        "10. seviyeye ulaş, o zaman Büyücü Aldric seni götürür. Künyeyi görünce yüzü değişti; dikkat et."],
       "Hazırsın. Şehirde Komutan Diana'yı bul. Beni sorarsa öldüğümü söyle.",
       Goal::Level, 10, 8, 300, 0, &[("medkit", 2)], &[]),
    // ---- 2. perde: Beton (Yıkık Şehir)
    q!("q9a", N_QUEST, "Motosiklet: Gövde", "1 Motosiklet Gövdesi Üret",
       ["Şehre gidecek biri tek ayakla yetmez, evlat. Motosiklet işini görür ama kendin kuracaksın.",
        "Önce gövde. Gereken hurda, dişli ve deriyi verdim; üretimin Araç sekmesinden Motosiklet Gövdesi üret."],
       "Gövde sağlam. Sıra tekerlekte.",
       Goal::Craft("v_frame_moto"), 1, 10, 100, 150, &[], &[("scrap", 12), ("gear", 1), ("leather", 2)]),
    q!("q9b", N_QUEST, "Motosiklet: Tekerlekler", "2 Tekerlek Üret",
       ["Motosiklete iki tekerlek gerekir. Malzemesi bende, üretmek sende."],
       "İki tekerlek de tamam. Geriye motor kaldı.",
       Goal::Craft("v_wheel"), 2, 10, 100, 150, &[], &[("scrap", 8), ("leather", 4), ("rope", 2)]),
    q!("q9c", N_QUEST, "Motosiklet: Motor", "1 Motor Üret",
       ["Motor işin en zor kısmı: elektronik parça ve yakıt ister. Hepsini verdim.",
        "Üretimin Araç sekmesinden Motor üret."],
       "Motoru yaptın! Artık parçaların tamam; Viktor'un işi başlıyor.",
       Goal::Craft("v_engine"), 1, 10, 150, 250, &[], &[("scrap", 10), ("gear", 4), ("electronics", 2), ("fuel", 2)]),
    q!("q9d", N_QUEST, "Motosiklet: Sipariş", "Parçaları Tamirci Viktor'a Teslim Et",
       ["Parçaları kampın tamircisi Viktor'a götür. Konuşurken Araç Üretimi bölümünden Motosiklet'i seç.",
        "Viktor parçaları alır, 10 dakika sonra Motosiklet Anahtarı postana gelir. Anahtarı kullanınca motorun yanına gelir; sür ve zombileri geride bırak."],
       "Sipariş verildi! Postanı kontrol et; anahtar gelince çantandan kullan, motosiklete bin. Sürerken yakıt ve can çubuğuna dikkat.",
       Goal::Ping("order"), 1, 10, 200, 300, &[("fuel", 2)], &[]),
    q!("b_streets", N_COMMANDER, "Sokak Sokak", "Banliyöde 15 Zombi Öldür",
       ["Silas'ın kokusu var üstünde: çam reçinesi ve pişmanlık. Öldüğünü söylemeni mi istedi? Tahmin ettim.",
        "Arşive giden yol kapalı. Banliyöde 15 zombi indir, sonra konuşuruz."],
       "Yol açık. Bu şehirde herkes aynı amblemi arıyor; sen elinde tutuyorsun.",
       Goal::Kill(Some(Zone::Suburb)), 15, 11, 240, 700, &[("potion_heal", 2)], &[]),
    q!("b_archive", N_COMMANDER, "Devlet Arşivi", "Devlet Arşivi'ne Git",
       ["Arşiv banliyönün doğusunda. Ben de bir kez girdim; dosyaların yarısı yakılmıştı.",
        "Zenvex adını ara. O gece bize ormanı yakma emri geldiğinde kâğıtta bu yazıyordu. Ben imzalamadım."],
       "Bu fotoğraf… Soldaki genç adam Silas. Demek bize ölü olduğunu söyletmek istemesi boşuna değilmiş.",
       Goal::Reach("archive"), 1, 13, 300, 900, &[("medkit", 2)], &[]),
    q!("b_siren", N_COMMANDER, "Sirenci", "Siren Meydanı'nda Sirenci'yi Yen",
       ["Fotoğrafı bulduğundan beri şehrin hoparlörleri çalıyor. Biri sürüyü üstümüze çağırıyor.",
        "Siren Meydanı'nda bir kadın vardı: şehrin son anons görevlisi. Hâlâ görevinin başında.",
        "Çığlığının halkası yerde belirir. Ya dibine gir ya dışına çık."],
       "Sustu. Son anonsu neydi biliyor musun? 'General Varga'nın emriyle kapılar kapatılmıştır.'",
       Goal::Boss("siren"), 1, 16, 600, 2200, &[("medkit", 2), ("potion_power", 2)], &[]),
    // ---- 3. perde: Kül (Yanık Orman)
    q!("q10", N_QUEST, "Kül Karakolu", "Kül Karakolu'na Git",
       ["Fotoğrafı gördün. Kızma, anlatacağım. Ama burada değil; o kelimeleri kül olan yerde söylemem gerek.",
        "Aldric seni Yanık Orman'a götürür. Kül Karakolu'nda buluşalım."],
       "Burası bir zamanlar nefes alırdı. Şimdi yalnız çıtırdıyor. Otur, önce çevreyi güvene alalım.",
       Goal::Reach("burnt_post"), 1, 17, 200, 900, &[("medkit", 2)], &[]),
    q!("q11", N_QUEST, "Kor Avı", "Yanık Ormanda 20 Zombi Öldür",
       ["Kömürleşmiş olanlar yangın gecesi buradaydı. Yaklaşınca tutuşurlar.",
        "20 tanesini dindir. Yanıklar için bandaj ve iksir taşı."],
       "Hepsinin sırtı kampa dönüktü, fark ettin mi? Kaçıyorlardı. Kapıları kilitliydi.",
       Goal::Kill(Some(Zone::BurntForest)), 20, 18, 350, 1400, &[("potion_heal", 3), ("bandage", 5)], &[]),
    q!("c_ash", N_QUEST, "Kül Hatırlar", "8 Karanlık Zombi Öldür",
       ["Kül Hayaletleri geceleri bir ad fısıldar. Ben duymazdan geliyorum. Sen gelme.",
        "8 tanesini durdur ve ne söylediklerini bana getir."],
       "'Arınma' mı dediler? O emrin adıydı. Demek kül bile unutmamış.",
       Goal::KillKind(ZKind::Dark), 8, 19, 400, 1700, &[("potion_power", 1)], &[]),
    q!("c_ember", N_QUEST, "Kor Ana", "Kor Ocağı'nda Kor Ana'yı Yen",
       ["O gece kapıyı içeriden açmaya çalışan bir kadın vardı. Hemşireydi. Elena'nın annesi.",
        "Karım hâlâ Kor Ocağı'nda yanıyor. Ben yapamadım. Senden bunu istemeye hakkım yok ama istiyorum.",
        "Yanan yerde durma. Halkaların arası serindir."],
       "Bitti mi? Yüzü… son anda sakin miydi? Teşekkür ederim, evlat. Artık Elena'ya söylemeliyim.",
       Goal::Boss("ember"), 1, 21, 800, 3400, &[("medkit", 3)], &[]),
    q!("c_truth", N_QUEST, "Elena'nın Sorusu", "Doktor Elena ile Konuş",
       ["Ona ben anlatamam; ağzımı açınca otuz yıllık yalan geliyor. Sen git, Elena'ya her şeyi söyle.",
        "Projeyi, yangını, annesini. Sonra bana ne dediğini de söyle. Olduğu gibi."],
       "'Babam o gece öldü' mü dedi? Haklı. Bırak gitsin. Bataklığın yolunu tuttuysa bir bildiği vardır.",
       Goal::Talk(N_DOCTOR), 1, 22, 300, 1600, &[("potion_heal", 2)], &[]),
    // ---- 4. perde: Kum (Çöl Otoyolu)
    q!("q12", N_QUEST, "Çöl Karakolu", "Çöl Karakolu'na Git",
       ["Elena'nın izi güneye iniyor. Tüccar Marco onu konvoyuna almış; ilaç karşılığı bataklığa bırakacakmış.",
        "Aldric'le Çöl Karakolu'na git. Marco'ya yetiş."],
       "Konvoy bir gün önce geçmiş. Kum izleri kapatıyor, acele edelim.",
       Goal::Reach("desert_post"), 1, 23, 300, 1600, &[("potion_speed", 2)], &[]),
    q!("q13", N_QUEST, "Kum Fırtınası", "Çöl Otoyolunda 25 Zombi Öldür",
       ["Otoyolu motorcular tutmuş. Marco'nun kamyoneti geçerken neden hiç saldırmıyorlar, bilmiyorum.",
        "25 zombi öldür, yolu aç. Akrep zehrine karşı panzehir al."],
       "Marco'nun kamyoneti dokunulmadan geçiyor, bizimkiler parçalanıyor. Bu şans değil.",
       Goal::Kill(Some(Zone::Desert)), 25, 24, 600, 2600, &[("potion_power", 2), ("medkit", 2)], &[]),
    q!("d_marco", N_QUEST, "Konvoy", "Tüccar Marco ile Konuş",
       ["Marco'yu bul ve sor: Elena nerede, motorcular ona neden dokunmuyor?",
        "Gülümserse yalan söylüyordur. Marco hep gülümser."],
       "Gözlerini kaçırdı ha? Eyvah. Evlat, arkandaki motor sesleri bizimkiler değil!",
       Goal::Talk(N_MERCHANT), 1, 25, 400, 2000, &[("potion_speed", 2)], &[]),
    q!("d_scorpion", N_QUEST, "Kumun Altındaki", "Batık Konvoy'da Kum Akrebi'ni Yen",
       ["Marco bizi Varga'ya sattı. Kaçarken konvoyu gördün: kuma gömülü kamyonlar, içleri boş.",
        "Onları yutan şey hâlâ orada. İlaç sandığı da. O sandık olmadan Elena bataklıkta bir hafta yaşar.",
        "Kum kabarınca oradan çekil; altından gelecek."],
       "İlaçlar sağlam! Sandığın dibinde bir de not var: 'Baba, gelme.' El yazısı Elena'nın.",
       Goal::Boss("scorpion"), 1, 27, 1100, 4800, &[("medkit", 3), ("antidote", 3)], &[]),
    // ---- 5. perde: Çamur (Kara Bataklık)
    q!("q14", N_QUEST, "Kara Bataklık Karakolu", "Kara Bataklık Karakolu'na Git",
       ["Gelme demiş. Elbette gideceğiz.",
        "Aldric seni Kara Bataklık Karakolu'na bıraksın. Panzehirsiz gitme; sis ciğere işler."],
       "Karakoldakiler bir kadın görmüş: sırtında çanta, yanında bir köpek. Jack'in köpeği. Yaşıyor.",
       Goal::Reach("bswamp_post"), 1, 28, 500, 2400, &[("antidote", 3)], &[]),
    q!("q15", N_QUEST, "Bataklığın Dibi", "Kara Bataklıkta 25 Zombi Öldür",
       ["Cadılar sürüyü iyileştiriyor, sayıları azalmıyor. Önce onları indir.",
        "25 yaratık öldür; Elena'nın geçtiği yolu açalım."],
       "Ağaçlara bez bağlamış, yol göstermiş. Çocukken de böyle yapardı, kaybolmayayım diye.",
       Goal::Kill(Some(Zone::BlackSwamp)), 25, 29, 900, 3600, &[("medkit", 3), ("potion_heal", 3)], &[]),
    q!("e_find", N_QUEST, "Elena'nın İzi", "Kök Ocağı'na Git",
       ["Bezler bataklığın ortasında bitiyor. Eski haritalarda orada bir laboratuvar var: Kök Ocağı.",
        "Ben kapıda beklerim. Beni görmek istemeyebilir."],
       "Aldric'in de orada olduğunu söylüyorsun. Demek o da artık susamadı.",
       Goal::Reach("mire"), 1, 30, 700, 3200, &[("antidote", 2)], &[]),
    q!("e_giant", N_WIZARD, "Bataklık Devi", "Çamur Yatağı'nda Bataklık Devi'ni Yen",
       ["Evet, ben büyücü değilim. Kök'ü ben çizdim, kapıları da onun damarları. Bir gün beni affet diye sormayacağım.",
        "Serum için Kök'ün saf özü gerek. Onu bir dev koruyor: ilk denemem. Adı vardı. Unuttum. Bu daha kötü.",
        "Kollarını kaldırınca yanından geç, arkası açıktır."],
       "Özü getirdin… ve o artık dinleniyor. Adı Tomas'tı. Şimdi hatırladım.",
       Goal::Boss("giant"), 1, 32, 1500, 6500, &[("medkit", 3), ("potion_power", 2)], &[]),
    q!("e_serum", N_WIZARD, "Bir Dakikalık İnsan", "3 Panzehir Üret",
       ["Köpeklerin kanı, Kök'ün özü, Elena'nın elleri. Eksik olan yalnızca taşıyıcı sıvı.",
        "3 panzehir üret. Gerisini biz karıştırırız. Eğer tutarsa… hiçbir şey eskisi gibi olmaz."],
       "Altmış saniye. Altmış saniye boyunca kendi adını söyledi. Bunu gördükten sonra kimse geri dönemez.",
       Goal::Craft("antidote"), 3, 33, 1200, 5000, &[("medkit", 3)], &[]),
    // ---- 6. perde: Demir (Cephe Hattı)
    q!("q16", N_COMMANDER, "Cephe Karargâhı", "Cephe Karargâhı'na Git",
       ["Serum haberi Varga'ya ulaştı. Bütün üsleri uyandırıyor. O şeyi silah sanıyor.",
        "Klanlar ilk kez aynı masada. Aldric'le Cephe Karargâhı'na git, durumu gör."],
       "Otuz bayrak, tek harita. Yirmi yıldır bu günü bekledim.",
       Goal::Reach("front_hq"), 1, 34, 800, 4000, &[("potion_power", 2)], &[]),
    q!("q17", N_COMMANDER, "Cephe Baskını", "Cephe Hattında 10 Asker Etkisiz Bırak",
       ["Askerlerin çoğu savaşın bittiğini bilmiyor; telsizde hâlâ Varga'nın eski kaydı dönüyor.",
        "Teslim olmayanlardan 10 tanesini etkisiz bırak. Ağır zırh giy."],
       "Kaydı susturduk. İki üs kapısını kendiliğinden açtı. Savaş bazen bir düğmedir.",
       Goal::Soldier, 10, 35, 1400, 5500, &[("medkit", 4), ("potion_power", 2)], &[]),
    q!("f_marco", N_COMMANDER, "Marco'nun Hükmü", "Marco'nun Kaderine Karar Ver",
       ["Marco'yu siperde yakaladık. Varga'nın bütün yollarını, depolarını, şifrelerini biliyor. Bizi satan da o.",
        "Kızı üç yıldır Varga'nın elindeymiş. Doğru olabilir. Marco hep gülümser ama bu kez gülümsemedi.",
        "Klanlar senin sözünü dinler. Ne yapalım?"],
       "Söylediğin gibi olacak. Doğru mu, bilmiyorum. Komuta etmek böyle bir şey.",
       Goal::Choice("marco", ["Ona Bir Şans Ver", "Bedelini Ödesin"]), 1, 36, 1000, 3000, &[("potion_heal", 3)], &[]),
    q!("f_iron", N_COMMANDER, "Demir Titan", "Demir Hangar'da Demir Titan'ı Yen",
       ["Viktor sonunda konuştu: beklediği şey buydu. Varga'nın hangarındaki makineyi o yaptı.",
        "Dört reaktörü var. Kabuğu kapanınca ağır vur, namlular parlayınca yana çekil."],
       "Viktor enkazın başında bir saat oturdu. Sonra eldivenini çıkarıp üstüne bıraktı. Varga ise limana kaçtı.",
       Goal::Boss("iron"), 1, 38, 2600, 10000, &[("medkit", 4), ("titan_shard", 1)], &[]),
    // ---- 7. perde: Buz (Donmuş Liman)
    q!("q18", N_QUEST, "Liman Karakolu", "Liman Karakolu'na Git",
       ["Ağın kalbi bir gemide: Zenvex Bir. Kök'ü oraya biz yükledik, donsun ve uyusun diye.",
        "Varga onu uyandırmaya gidiyor. Liman Karakolu'nda toplanıyoruz. Bu kez ben de geliyorum."],
       "Elena da burada. Konuşmadık. Ama atkımı düzeltti.",
       Goal::Reach("harbor_post"), 1, 40, 1100, 5000, &[("potion_heal", 5)], &[]),
    q!("q19", N_QUEST, "Buz Altında", "Donmuş Limanda 30 Zombi Öldür",
       ["Denizciler geminin mürettebatıydı. Kalbi korumaya yemin ettiler; hâlâ tutuyorlar.",
        "30 yaratığı temizle. Gemiye giden buz yolunu açalım."],
       "Yol açık. Buzun altında ışık yürüyor, gördün mü? Kalp atıyor.",
       Goal::Kill(Some(Zone::Harbor)), 30, 42, 2000, 8000, &[("medkit", 5), ("potion_power", 3)], &[]),
    q!("h_ship", N_QUEST, "Zenvex Bir", "Zenvex Bir'e Ulaş",
       ["Gemi buzun ortasında. Varga'nın ayak izleri tek yönlü.",
        "Git. Biz arkandayız. Ağaç sana adınla seslenirse bu kez cevap ver."],
       "Kalple birleşti demek. O artık bir adam değil, bir öfke. Dinlen; sonra bitirelim şunu.",
       Goal::Reach("ship"), 1, 44, 1600, 7000, &[("medkit", 4)], &[]),
    q!("h_varga", N_QUEST, "Kalp", "Zenvex Bir'de General Varga'yı Yen",
       ["Bütün kapılar, bütün bölgeler, bütün o ölüler onun damarlarında artık. Vurduğun her yer bir ormana acı verir.",
        "O yüzden çabuk bitir. Halkaların arasında kal, buzda oyalanma.",
        "Evlat. Seni o ağacın altında bulduğum için hiç pişman olmadım."],
       "Bitti. Kalp hâlâ atıyor ve sana bakıyor. Şimdi kimsenin senin yerine veremeyeceği bir karar var.",
       Goal::Boss("varga"), 1, 46, 5000, 20000, &[("titan_shard", 3), ("medkit", 5)], &[]),
    q!("h_choice", N_QUEST, "Karar", "Kök'ün Kaderine Karar Ver",
       ["Elena serumu kalbe verebilir. Kök iyileşir; dünya onunla birlikte yaşar. Ölüler de uyanabilir, ormanlar da.",
        "Ya da Aldric kapıları sonsuza dek kapatır. Kök uyur. İnsanlar yalnız ama özgür kalır.",
        "İkisi de doğru olabilir. Biz otuz yıl önce kimseye sormadan karar verdik. Bu kez sen ver."],
       "Öyleyse öyle olsun. Gel, ateşin başına dönelim. Hikâyenin gerisini ağaçlar anlatır.",
       Goal::Choice("root", ["Kök'ü İyileştir", "Kök'ü Sustur"]), 1, 46, 6000, 20000, &[("titan_shard", 5)], &[]),
    // ---- final sonrası
    q!("q20", N_QUEST, "Titan'ın Uykusu", "Bir Titan'ı Yen",
       ["Titan hâlâ her çeyrek saatte bir yerde uyanıyor. Eskiden yarayı kapatıyordu; artık kapanacak yara azaldı.",
        "Ona uykusunu ver. Tek başına zordur; ağır silah ve bol iksir al. Yerini haritada Aldric gösterir."],
       "Titan uyudu. Kökün üstünde bir filiz gördüm, evlat. Bu hikâye bitmedi; yalnızca mevsim değişti.",
       Goal::KillKind(ZKind::Titan), 1, 46, 5000, 20000, &[("titan_shard", 3)], &[]),
];

/// Perdeler: adı, geçtiği yer, son görevi
pub const ACTS: &[(&str, &str, &str)] = &[
    ("Kök", "Başlangıç Ormanı", "q9"),
    ("Beton", "Yıkık Şehir", "b_siren"),
    ("Kül", "Yanık Orman", "c_truth"),
    ("Kum", "Çöl Otoyolu", "d_scorpion"),
    ("Çamur", "Kara Bataklık", "e_serum"),
    ("Demir", "Cephe Hattı", "f_iron"),
    ("Buz", "Donmuş Liman", "h_choice"),
];

/// Hikâye defteri: her perdenin adı, yeri, biten ve toplam görevi
pub fn acts_json(main: usize) -> Value {
    let mut from = 0;
    json!(ACTS
        .iter()
        .map(|&(name, place, last)| {
            let to = MAIN.iter().position(|q| q.id == last).map_or(from, |i| i + 1);
            let row = json!({ "name": name, "place": place, "done": main.clamp(from, to) - from, "all": to - from });
            from = to;
            row
        })
        .collect::<Vec<_>>())
}

/// Görev sahneleri: (görev, tesliminde mi yoksa hedefe varınca mı, sahne)
const BEATS: &[(&str, bool, &str)] = &[
    ("q8", true, "titan"),
    ("b_archive", false, "arşiv"),
    ("c_ember", true, "arınma"),
    ("c_truth", true, "veda"),
    ("d_marco", true, "ihanet"),
    ("e_find", false, "itiraf"),
    ("e_serum", true, "serum"),
    ("f_marco", true, "marco"),
    ("h_ship", false, "gemi"),
    ("h_choice", true, "son"),
];

const OLD_GUIDE_V2: [&str; 17] = [
    "g1", "g2", "g3", "g4", "g4b", "g4c", "g4a", "g4d", "g4e", "g4f", "g4g", "g5", "g6", "g6b",
    "g7", "g8", "g9",
];
/// Tezgâh adımı (g4i) kalkmadan önceki rehber
const OLD_GUIDE_V3: [&str; 26] = [
    "g1", "g2", "g3", "g4", "g4b", "g4c", "g4a", "g4d", "g4e", "g4f", "g4g", "g4h", "g4i", "g5",
    "g5b", "g6", "g6s", "g6b", "g6c", "g6d", "g6e", "g6f", "g7", "g7b", "g8", "g9",
];
const OLD_MAIN_V0: [&str; 20] = [
    "q1", "q2", "q3", "q4", "q5", "q6", "q7", "q8", "q9", "q10", "q11", "q12", "q13", "q14", "q15",
    "q16", "q17", "q18", "q19", "q20",
];

const OLD_MAIN_V1: [&str; 24] = [
    "q1", "q2", "q3", "q4", "q5", "q6", "q7", "q8", "q9", "q9a", "q9b", "q9c", "q9d", "q10", "q11",
    "q12", "q13", "q14", "q15", "q16", "q17", "q18", "q19", "q20",
];

/// Eski zincirdeki sıradan (kimlikle) yeni zincirdeki sıraya; bitmiş zincir yeni zincirin sonu olur
fn remap(old: &[&str], new: &[Quest], idx: usize) -> usize {
    match old.get(idx) {
        Some(id) => new.iter().position(|q| q.id == *id).unwrap_or(new.len()),
        None => new.len(),
    }
}

/// Kaydedilen hikâye durumu
#[derive(Clone, Debug, Default, Serialize, Deserialize)]
#[serde(default)]
pub struct StoryState {
    /// sıradaki rehber görevi (GUIDE indeksi)
    pub guide: usize,
    pub guide_on: bool,
    pub guide_n: u32,
    /// sıradaki ana görev (MAIN indeksi)
    pub main: usize,
    pub main_on: bool,
    pub main_n: u32,
    /// rehber zinciri sürümü (V11: 1, V16: 2)
    pub guide_v: u32,
    /// ana zincir sürümü (V18: 1; görev sırası kimliğe göre taşınır)
    pub main_v: u32,
}

impl StoryState {
    /// Eski kayıtların rehber sırasını yeni zincire taşır
    pub fn migrate(&mut self) {
        if self.guide_v < 1 {
            self.guide = migrate_guide_index(self.guide);
            self.guide_v = 1;
        }
        if self.guide_v < 2 {
            self.guide = migrate_guide_v2(self.guide);
            self.guide_v = 2;
        }
        // V18: zincirlere yeni adımlar eklendi; sıra eski sıranın kimliğinden yeni konuma taşınır
        if self.guide_v < 3 {
            self.guide = remap(&OLD_GUIDE_V2, GUIDE, self.guide);
            self.guide_v = 3;
        } else if self.guide_v < 4 {
            // tezgâh adımı kalktı: o adımda duran oyuncu bir sonrakinden sürer
            let at = if OLD_GUIDE_V3.get(self.guide) == Some(&"g4i") {
                self.guide + 1
            } else {
                self.guide
            };
            if at != self.guide {
                (self.guide_on, self.guide_n) = (false, 0);
            }
            self.guide = remap(&OLD_GUIDE_V3, GUIDE, at);
        }
        self.guide_v = 4;
        if self.main_v < 1 {
            self.main = OLD_MAIN_V0.get(self.main).map_or(OLD_MAIN_V1.len(), |id| {
                OLD_MAIN_V1.iter().position(|q| q == id).unwrap_or(0)
            });
            self.main_v = 1;
        }
        // yedi perdeli hikâye: aradaki yeni görevler geçilmiş sayılır
        if self.main_v < 2 {
            self.main = remap(&OLD_MAIN_V1, MAIN, self.main);
            self.main_v = 2;
        }
    }
}

/// Hikâye ilerleme olayı
#[derive(Clone, Copy, Debug)]
pub enum Ev {
    Kill {
        kind: ZKind,
        x: f32,
        y: f32,
    },
    Soldier,
    Chop,
    Craft(&'static str),
    Use(&'static str),
    Pocket,
    Roll,
    Loot,
    Talk(u8),
    Dog,
    Train,
    Mine,
    Boss(&'static str),
    /// V18: arayüz/sistem olayı adı (bkz. [`ping_name`])
    Ping(&'static str),
}

/// İstemcinin bildirebildiği olay adları (hile ve yanlış ad engellenir)
pub fn ping_name(s: &str) -> Option<&'static str> {
    [
        "tp", "map", "skills", "mail", "chat", "sell", "order", "drive", "unlock", "repair",
        "shop", "quests",
    ]
    .iter()
    .find(|n| **n == s)
    .copied()
}

fn chain(which: u8) -> &'static [Quest] {
    if which == 0 {
        GUIDE
    } else {
        MAIN
    }
}

impl Game {
    /// Etkin (kabul edilmiş, tamamlanmamış) rehber ya da ana görevin hedefi bu mu
    pub fn story_goal_active(&self, goal: Goal) -> bool {
        let s = &self.progress.story;
        [
            (0u8, s.guide, s.guide_on, s.guide_n),
            (1, s.main, s.main_on, s.main_n),
        ]
        .iter()
        .any(|&(w, i, on, n)| {
            on && chain(w)
                .get(i)
                .is_some_and(|q| q.goal == goal && self.quest_progress(q, n) < q.count)
        })
    }

    fn story_slot(&mut self, which: u8) -> (usize, bool, u32) {
        let s = &self.progress.story;
        if which == 0 {
            (s.guide, s.guide_on, s.guide_n)
        } else {
            (s.main, s.main_on, s.main_n)
        }
    }

    fn story_set(&mut self, which: u8, idx: usize, on: bool, n: u32) {
        let s = &mut self.progress.story;
        if which == 0 {
            s.guide = idx;
            s.guide_on = on;
            s.guide_n = n;
        } else {
            s.main = idx;
            s.main_on = on;
            s.main_n = n;
        }
    }

    /// Görevin anlık ilerlemesi (seviye görevleri canlı okunur)
    /// Üstündeki zırh parçası sayısı (kask, ceket, pantolon, bot)
    fn armor_worn(&self) -> u32 {
        let e = &self.progress.eq;
        [&e.helmet, &e.jacket, &e.pants, &e.boots]
            .iter()
            .filter(|x| !x.is_empty())
            .count() as u32
    }

    fn quest_progress(&self, q: &Quest, n: u32) -> u32 {
        match q.goal {
            Goal::Level => self.progress.level.min(q.count),
            Goal::Dog => u32::from(self.progress.dog_owned),
            Goal::Wear => self.armor_worn().min(q.count),
            _ => n.min(q.count),
        }
    }

    /// Olay bu hedefi ilerletir mi
    pub(crate) fn goal_hit(&self, goal: Goal, ev: Ev) -> bool {
        match (goal, ev) {
            (Goal::Kill(zone), Ev::Kill { x, y, .. }) => {
                zone.is_none_or(|z| self.world.zone(x, y) == z)
            }
            (Goal::KillKind(k), Ev::Kill { kind, .. }) => k == kind,
            (Goal::Cleanse(id), Ev::Kill { kind, x, y }) => {
                let l = world::landmark(id);
                let (lx, ly) = l.pos();
                kind == ZKind::Toxic && (x - lx).hyp(y - ly) < (l.r + 6.0) * world::TILE
            }
            (Goal::Chop, Ev::Chop)
            | (Goal::Pocket, Ev::Pocket)
            | (Goal::Roll, Ev::Roll)
            | (Goal::Loot, Ev::Loot) => true,
            (Goal::Craft(a), Ev::Craft(b)) | (Goal::Use(a), Ev::Use(b)) => a == b,
            (Goal::Talk(a), Ev::Talk(b)) => a == b,
            (Goal::Soldier, Ev::Soldier)
            | (Goal::Dog, Ev::Dog)
            | (Goal::Train, Ev::Train)
            | (Goal::Mine, Ev::Mine) => true,
            (Goal::Ping(a), Ev::Ping(b)) | (Goal::Boss(a), Ev::Boss(b)) => a == b,
            _ => false,
        }
    }

    pub(crate) fn at_landmark(&self, id: &str) -> bool {
        let l = world::landmark(id);
        let (x, y) = l.pos();
        (self.player.x - x).hyp(self.player.y - y) < (l.r + 1.5) * world::TILE
    }

    /// Olayı etkin görevlere işler; hedef tamamlanınca bir kez haber verir.
    pub fn story_event(&mut self, ev: Ev) {
        self.hero_event(ev);
        for which in 0..2u8 {
            let (idx, on, n) = self.story_slot(which);
            let Some(q) = chain(which).get(idx) else {
                continue;
            };
            if !on || n >= q.count {
                continue;
            }
            let hit = self.goal_hit(q.goal, ev);
            if hit {
                let n = n + 1;
                self.story_set(which, idx, true, n);
                if n >= q.count {
                    self.story_ready(q);
                }
            }
        }
    }

    /// Görevin hedefinde ya da tesliminde oynayan sahne
    fn beat(&mut self, quest: &str, done: bool) {
        let Some(&(_, _, scene)) = BEATS.iter().find(|b| b.0 == quest && b.1 == done) else {
            return;
        };
        // karar sahnesi verilen karara göre değişir
        let pick = |about: &str| {
            self.progress
                .choices
                .iter()
                .find(|c| c.0 == about)
                .map_or(0, |c| c.1)
        };
        let scene = match scene {
            "son" => ["iyileştir", "sustur"][pick("root") as usize],
            "marco" => ["marco_affı", "marco_sonu"][pick("marco") as usize],
            s => s,
        };
        self.queue_scene(scene);
    }

    fn story_ready(&mut self, q: &Quest) {
        // Nova'nın adımları kendiliğinden teslim edilir (auto_guide)
        if q.giver == N_GUIDE {
            return;
        }
        let (who, _) = npc_name(q.giver);
        self.events.push(Event::Quest {
            title: format!("{} · {who} ile konuş", q.title),
        });
    }

    /// Görevi başlatır: başlangıç malzemesi verilir (verilenlerin listesi döner).
    fn quest_accept(&mut self, w: u8, idx: usize) -> Vec<String> {
        let Some(q) = chain(w).get(idx) else {
            return Vec::new();
        };
        self.story_set(w, idx, true, 0);
        let mut given = Vec::new();
        for &(id, c) in q.start_items {
            let left = self.progress.inv.add_id(id, c);
            if left > 0 {
                let (x, y) = (self.player.x, self.player.y);
                self.spawn_drop_id(id, left, x, y + 30.0);
            }
            if let Some(i) = data::item_index(id) {
                given.push(format!("{c}× {}", data::ITEMS[i].name));
            }
        }
        self.events.push(Event::Quest {
            title: format!("Yeni Görev: {}", q.title),
        });
        self.story_goals();
        given
    }

    /// Görevi teslim eder: ödüller verilir (listesi döner), zincir ilerler.
    fn quest_turnin(&mut self, w: u8, idx: usize) -> Vec<String> {
        let Some(q) = chain(w).get(idx) else {
            return Vec::new();
        };
        self.earn_gold(q.gold);
        self.progress.add_xp(q.xp);
        self.check_level_up();
        let mut got = vec![format!("+{} altın", q.gold)];
        if q.xp > 0 {
            got.push(format!("+{} XP", q.xp));
        }
        for &(id, c) in q.items {
            let left = self.progress.inv.add_id(id, c);
            if left > 0 {
                let (x, y) = (self.player.x, self.player.y);
                self.spawn_drop_id(id, left, x, y + 30.0);
            }
            if let Some(i) = data::item_index(id) {
                got.push(format!("{c}× {}", data::ITEMS[i].name));
            }
        }
        self.events.push(Event::Quest {
            title: format!("Görev Teslim Edildi: {}", q.title),
        });
        self.beat(q.id, true);
        self.story_set(w, idx + 1, false, 0);
        self.check_level_quests();
        got
    }

    /// İlk adımlar öğreticisi (dünyada NPC'si yok) otomatik: kabul ve teslim için konuşmak gerekmez. Seviye yetince adım kendiliğinden
    /// başlar, hedef tamamlanınca ödül verilir ve sıradaki adım açılır. (Komutan Diana'nın şehir adımları elle alınır.)
    fn auto_guide(&mut self) {
        let (idx, on, n) = self.story_slot(0);
        let Some(q) = GUIDE.get(idx) else { return };
        if q.giver != N_GUIDE {
            return;
        }
        if self.solo && q.goal == Goal::Ping("chat") {
            self.story_set(0, idx + 1, false, 0);
            return;
        }
        if !on {
            if self.progress.level >= q.min_level {
                self.quest_accept(0, idx);
            }
        } else if self.quest_progress(q, n) >= q.count {
            let got = self.quest_turnin(0, idx);
            self.msg(format!("{} ({})", q.done, got.join(", ")));
        }
    }

    /// Her saniye: yer ve seviye hedefleri, otomatik rehber
    pub fn story_tick(&mut self) {
        self.hero_join();
        self.hero_reach();
        self.story_goals();
        self.auto_guide();
    }

    fn story_goals(&mut self) {
        self.wake_boss();
        // Titan ilk kez görülünce
        let (px, py) = (self.player.x, self.player.y);
        if !self.player.dead
            && self.player.vehicle.is_none()
            && self.zombies.iter().any(|z| {
                z.kind == ZKind::Titan
                    && z.state != ZState::Dead
                    && (z.x - px).hyp(z.y - py) < 760.0
            })
        {
            self.queue_scene("titan");
        }
        for which in 0..2u8 {
            let (idx, on, n) = self.story_slot(which);
            let Some(q) = chain(which).get(idx) else {
                continue;
            };
            if !on || n >= q.count {
                continue;
            }
            match q.goal {
                Goal::Reach(id) => {
                    if self.at_landmark(id) {
                        self.story_set(which, idx, true, q.count);
                        self.story_ready(q);
                        if id == "tree" {
                            self.queue_scene("fısıltı");
                        }
                        self.beat(q.id, false);
                    }
                }
                Goal::Wear if self.armor_worn() >= q.count => {
                    self.story_set(which, idx, true, q.count);
                    self.story_ready(q);
                }
                Goal::Equip(prefix) if self.progress.eq.weapon.starts_with(prefix) => {
                    self.story_set(which, idx, true, q.count);
                    self.story_ready(q);
                }
                Goal::Level | Goal::Dog if self.quest_progress(q, n) >= q.count => {
                    self.story_set(which, idx, true, q.count);
                    self.story_ready(q);
                }
                _ => {}
            }
        }
    }

    /// Görev hedefinin dünyadaki yeri (harita/mini harita işareti): teslimde veren NPC, yer görevinde o yer.
    fn quest_target(&self, goal: Goal, giver: u8, ready: bool) -> Option<(f32, f32)> {
        // aynı bölgedeki NPC öncelikli (bölgeler ayrı harita)
        let npc = |k: u8| {
            let (px, py) = (self.player.x, self.player.y);
            let here = crate::areas::area_at(px, py);
            self.npcs
                .iter()
                // gezgin tüccar başka duraktayken dünya dışında bekler (eksi konum): o kopya gösterilmez
                .filter(|n| n.kind == k && n.x >= 0.0 && n.y >= 0.0)
                .min_by_key(|n| {
                    (
                        crate::areas::area_at(n.x, n.y) != here,
                        (n.x - px).hyp(n.y - py) as u32,
                    )
                })
                .map(|n| (n.x, n.y))
        };
        if ready {
            return npc(giver);
        }
        // V19: her görev bir yere götürür: zombi görevleri en yakın uygun zombiye, ganimet yerdeki eşyaya (yoksa
        // ganimet düşüren zombiye), ağaç/kaya en yakınına, satış/sipariş/ışınlanma NPC'sine
        let (px, py) = (self.player.x, self.player.y);
        let here = crate::areas::area_at(px, py);
        let near = |pts: &mut dyn Iterator<Item = (f32, f32)>| {
            pts.filter(|&(x, y)| {
                crate::areas::area_at(x, y) == here && (x - px).hyp(y - py) < 60.0 * world::TILE
            })
            .min_by(|a, b| {
                (a.0 - px)
                    .hyp(a.1 - py)
                    .total_cmp(&(b.0 - px).hyp(b.1 - py))
            })
        };
        let zombie = |f: &dyn Fn(&crate::game::Zombie) -> bool| {
            near(
                &mut self
                    .zombies
                    .iter()
                    .filter(|z| z.state != crate::game::ZState::Dead && !z.boss && f(z))
                    .map(|z| (z.x, z.y)),
            )
        };
        let statics = |k: world::Kind| {
            near(
                &mut self
                    .world
                    .statics
                    .iter()
                    .filter(|s| s.kind == k && !s.broken)
                    .map(|s| (s.x, s.y)),
            )
        };
        match goal {
            Goal::Reach(id) | Goal::Cleanse(id) => Some(world::landmark(id).pos()),
            Goal::Boss(id) => crate::boss::boss_index(id)
                .map(|i| world::landmark(crate::boss::BOSSES[i].place).pos()),
            Goal::Talk(k) => npc(k),
            Goal::Kill(zone) => zombie(&|z| zone.is_none_or(|zn| self.world.zone(z.x, z.y) == zn)),
            Goal::KillKind(k) => zombie(&|z| z.kind == k),
            Goal::Loot => {
                near(&mut self.drops.iter().map(|d| (d.x, d.y))).or_else(|| zombie(&|_| true))
            }
            Goal::Chop => statics(world::Kind::Tree),
            Goal::Mine => statics(world::Kind::Rock),
            Goal::Ping("sell") => npc(N_MERCHANT),
            Goal::Ping("order") => npc(N_MECHANIC),
            Goal::Ping("tp") => npc(N_WIZARD),
            _ => None,
        }
    }

    /// Mini harita için görev hedefleri (etkin ya da alınabilir görevler)
    pub(crate) fn story_targets(&self) -> Vec<(f32, f32)> {
        let j = self.story_json();
        j.as_array()
            .map(|a| {
                a.iter()
                    .filter_map(|q| Some((q["x"].as_f64()? as f32, q["y"].as_f64()? as f32)))
                    .collect()
            })
            .unwrap_or_default()
    }

    /// Takipçi ve harita için etkin görevler
    pub fn story_json(&self) -> Value {
        let mut list = Vec::new();
        for which in 0..2u8 {
            let s = &self.progress.story;
            let (idx, on, n) = if which == 0 {
                (s.guide, s.guide_on, s.guide_n)
            } else {
                (s.main, s.main_on, s.main_n)
            };
            let Some(q) = chain(which).get(idx) else {
                continue;
            };
            let have = self.quest_progress(q, n);
            let ready = on && have >= q.count;
            let mut v = json!({
                "id": q.id, "title": q.title, "hint": q.hint, "n": have, "goal": q.count, "on": on, "ready": ready,
                "giver": npc_name(q.giver).0, "giver_kind": q.giver, "guide": which == 0, "min_level": q.min_level,
            });
            // V19: üretim görevi: üretim ekranı istenen sekmeyi/tarifi/düğmeyi işaretler
            if let Goal::Craft(id) = q.goal {
                v["craft"] = json!(id);
            }
            // kabul edilmemiş görev: veren NPC işaretlenir (seviye yetiyorsa)
            let target = if on || self.progress.level >= q.min_level {
                self.quest_target(q.goal, q.giver, ready || !on)
            } else {
                None
            };
            self.point_to(&mut v, target);
            list.push(v);
        }
        if let Some((c, n)) = self.hero_quest() {
            let name = data::CHARACTERS[self.progress.character.min(3)].name;
            let mut v = json!({ "id": "hero", "title": c.title, "hint": c.hint, "n": n, "goal": c.count, "on": true, "ready": false,
                                "giver": name, "giver_kind": 0, "guide": false, "hero": true, "min_level": 1 });
            self.point_to(&mut v, self.quest_target(c.goal, 0, false));
            list.push(v);
        }
        json!(list)
    }

    /// Görevin yerini yazar; hedef başka bölgedeyse yolu bu bölgenin büyücüsünden geçer
    fn point_to(&self, v: &mut Value, target: Option<(f32, f32)>) {
        if let Some((mut x, mut y)) = target {
            // hedef başka bölgede: bu bölgedeki en yakın büyücü gösterilir ("via": gidilecek bölge)
            let (px, py) = (self.player.x, self.player.y);
            let (here, there) = (crate::areas::area_at(px, py), crate::areas::area_at(x, y));
            if here != there {
                v["via"] = json!(crate::areas::AREAS[there].name);
                if let Some(w) = self
                    .npcs
                    .iter()
                    .filter(|n| n.kind == N_WIZARD && crate::areas::area_at(n.x, n.y) == here)
                    .min_by_key(|n| (n.x - px).hyp(n.y - py) as u32)
                {
                    (x, y) = (w.x, w.y);
                }
            }
            v["x"] = json!(x);
            v["y"] = json!(y);
        }
    }

    /// Bir NPC ile konuşma: satırlar + seçenekler. `opt`: seçilen seçenek (boşsa açılış).
    ///
    /// Akış: açılış → [görev kabul/teslim, hizmet, Sohbet Et, Hoşça Kal]. Kabulden sonra NPC kısa bir onay söyler ve
    /// yalnız "Yola Çık" (kapatır) kalır; teslimden sonra ödül + "Başka İşin Var Mı?" / "Tamam".
    /// "chat" konu menüsünü açar, "t:<konu>" konuyu anlatır, "back" ana menüye döner. "ok"/"bye" Kotlin'de kapatır.
    pub fn talk(&mut self, kind: u8, opt: &str) -> Value {
        let (name, role) = npc_name(kind);
        let mut lines: Vec<String> = Vec::new();
        let mut opts: Vec<(String, String)> = Vec::new();
        let mut open = "";
        if opt.is_empty() {
            self.story_event(Ev::Talk(kind));
        }
        // bu NPC'nin verdiği görev (rehber: 0, görevci: 1)
        // zincirin sıradaki görevi bu kişinin değilse görev seçeneği yok; iki zincir de ondaysa önce rehber
        let which = (0..2u8).find(|&w| {
            chain(w)
                .get(self.story_slot(w).0)
                .is_some_and(|q| q.giver == kind)
        });
        // menü türü: ana menü, konu menüsü ya da tek çıkış
        enum Menu {
            Main,
            Topics,
            Leave,
            AfterTurnin,
            Teleport,
        }
        let mut menu = Menu::Main;
        match opt {
            "accept" | "turnin" if which.is_some() => {
                let w = which.unwrap();
                let (idx, on, n) = self.story_slot(w);
                if let Some(q) = chain(w).get(idx) {
                    if opt == "accept" && !on && self.progress.level >= q.min_level {
                        let given = self.quest_accept(w, idx);
                        lines.push(format!("Anlaştık! {}.", q.hint));
                        if !given.is_empty() {
                            lines.push(format!("Al bunları, işine yarar: {}.", given.join(", ")));
                        }
                        lines.push("Hedefin haritada işaretli, Görevler tuşunda da yazıyor. İşin bitince bana dön.".into());
                        if q.goal == Goal::Train {
                            self.start_training();
                            lines.push("Kapıyı açıyorum… Bol şans asker!".into());
                        }
                        menu = Menu::Leave;
                    } else if opt == "turnin" && on && self.quest_progress(q, n) >= q.count {
                        lines.push(q.done.to_string());
                        let got = self.quest_turnin(w, idx);
                        lines.push(format!("Ödülün: {}", got.join(", ")));
                        menu = Menu::AfterTurnin;
                    }
                }
            }
            // karar: seçim yazılır, görev o anda teslim edilir
            t if t.starts_with("pick:") && which.is_some() => {
                let w = which.unwrap();
                let (idx, on, _) = self.story_slot(w);
                if let Some(Quest {
                    goal: Goal::Choice(about, _),
                    min_level,
                    done,
                    ..
                }) = chain(w).get(idx)
                {
                    if !on && self.progress.level >= *min_level {
                        let pick = u8::from(t == "pick:1");
                        self.progress.choices.retain(|(a, _)| a != about);
                        self.progress.choices.push((about.to_string(), pick));
                        lines.push(done.to_string());
                        let got = self.quest_turnin(w, idx);
                        lines.push(format!("Ödülün: {}", got.join(", ")));
                        menu = Menu::AfterTurnin;
                    }
                }
            }
            "chat" => {
                lines.push(crate::talk::chat_intro(kind).into());
                menu = Menu::Topics;
            }
            "t:todo" => {
                lines.extend(self.todo_lines(kind));
                menu = Menu::Topics;
            }
            t if t.starts_with("t:") => {
                let seed = (self.time as usize).wrapping_add(self.progress.level as usize);
                let area =
                    crate::areas::AREAS[crate::areas::area_at(self.player.x, self.player.y)].id;
                lines.extend(
                    crate::talk::topic_lines(kind, &t[2..], seed, area)
                        .into_iter()
                        .map(String::from),
                );
                menu = Menu::Topics;
            }
            "back" => lines.push(
                match kind {
                    N_MERCHANT => "Başka? Kamyonet kalkmadan acele et, dostum.",
                    N_QUEST => "Başka bir şey sormak ister misin evlat?",
                    _ => "Başka bir şey var mı?",
                }
                .into(),
            ),
            // V12: bölgeler ayrı harita; büyücünün haritası açılır (bölgeye dokun → bilgi → ışınlan)
            "tp" => open = "wizard_map",
            t if t.starts_with("tp:") => match self.wizard_teleport(&t[3..]) {
                Ok(m) => {
                    lines.push(format!("Gözlerini kapa… {m}."));
                    menu = Menu::Leave;
                }
                Err(e) => {
                    lines.push(e);
                    menu = Menu::Teleport;
                }
            },
            "homespawn" => {
                self.progress.home_spawn = !self.progress.home_spawn;
                lines.push(if self.progress.home_spawn {
                    "Tamam: düşersen ruhunu buraya, üssüne çağırırım.".into()
                } else {
                    "Peki: düşersen yine kampta uyanırsın.".into()
                });
            }
            "shop" => open = "merchant",
            "garage" => open = "garage",
            "tackle" => open = "fishing",
            "camp" => open = "camp",
            "deep" => open = "deep",
            "dailies" => open = "quests",
            "dog" => open = "dog",
            "heal" => match self.npc_doctor() {
                Ok(m) | Err(m) => lines.push(m),
            },
            "repair" => match self.npc_mechanic() {
                Ok(m) | Err(m) => lines.push(m),
            },
            _ => {}
        }
        // açılış (ve "Başka İşin Var Mı?"): görev durumu ya da selam
        if opt.is_empty() || opt == "more" {
            let mut said = false;
            if let Some(w) = which {
                let (idx, on, n) = self.story_slot(w);
                match chain(w).get(idx) {
                    Some(q) if !on && self.progress.level >= q.min_level => {
                        lines.extend(q.talk.iter().map(|s| s.to_string()));
                        said = true;
                    }
                    Some(q) if on && self.quest_progress(q, n) >= q.count => {
                        lines.push("Döndün! Anlat bakalım, işi hallettin mi?".into());
                        said = true;
                    }
                    Some(q) if on => {
                        lines.push(format!(
                            "{} Şu an {} / {}. Acele etme, ama oyalanma da.",
                            q.hint,
                            self.quest_progress(q, n),
                            q.count
                        ));
                        said = true;
                    }
                    Some(q) => {
                        lines.push(format!(
                            "Senin için bir işim var ama önce biraz güçlen. {}. seviyede gel.",
                            q.min_level
                        ));
                        said = true;
                    }
                    None => {}
                }
            }
            if !said {
                lines.push(if opt == "more" {
                    "Şimdilik başka işim yok. Kendine iyi bak.".into()
                } else {
                    greeting(kind).to_string()
                });
            }
        }
        // seçenekler
        match menu {
            Menu::Leave => {
                // kabul: hedef anında tamamlandıysa (ör. seviye görevi) teslim de sunulur
                if let Some(w) = which {
                    let (idx, on, n) = self.story_slot(w);
                    if let Some(q) = chain(w).get(idx) {
                        if on && self.quest_progress(q, n) >= q.count {
                            opts.push(("turnin".into(), "Görevi Teslim Et".into()));
                        }
                    }
                }
                opts.push(("ok".into(), "Yola Çık".into()));
            }
            Menu::AfterTurnin => {
                if let Some(w) = which {
                    let (idx, _, _) = self.story_slot(w);
                    if chain(w)
                        .get(idx)
                        .is_some_and(|q| self.progress.level >= q.min_level)
                    {
                        opts.push(("more".into(), "Başka İşin Var Mı?".into()));
                    }
                }
                opts.push(("ok".into(), "Tamam".into()));
            }
            Menu::Teleport => {
                for d in self.wizard_dests() {
                    let label = if d.cost > 0 {
                        format!("{} ({} Altın)", d.name, d.cost)
                    } else {
                        d.name.to_string()
                    };
                    opts.push((format!("tp:{}", d.id), label));
                }
                opts.push(("back".into(), "Geri".into()));
            }
            Menu::Topics => {
                for (id, label) in crate::talk::topics(kind) {
                    opts.push((format!("t:{id}"), label.to_string()));
                }
                opts.push(("back".into(), "Geri".into()));
            }
            Menu::Main => {
                if let Some(w) = which {
                    let (idx, on, n) = self.story_slot(w);
                    if let Some(q) = chain(w).get(idx) {
                        if let (Goal::Choice(_, picks), false, true) =
                            (q.goal, on, self.progress.level >= q.min_level)
                        {
                            opts.push(("pick:0".into(), picks[0].into()));
                            opts.push(("pick:1".into(), picks[1].into()));
                        } else if !on && self.progress.level >= q.min_level {
                            opts.push(("accept".into(), "Görevi Kabul Et".into()));
                        } else if on && self.quest_progress(q, n) >= q.count {
                            opts.push(("turnin".into(), "Görevi Teslim Et".into()));
                        }
                    }
                }
                match kind {
                    N_MERCHANT => opts.push(("shop".into(), "Alışveriş Yap".into())),
                    N_ANGLER => opts.push(("tackle".into(), "Olta, Yem ve Balık".into())),
                    N_QUEST => {
                        opts.push(("camp".into(), "Kampı Büyüt".into()));
                        opts.push(("dailies".into(), "Günlük Görevler".into()));
                    }
                    N_DOCTOR => opts.push((
                        "heal".into(),
                        if self.progress.camp.doctor_free() {
                            "Tedavi Ol".into()
                        } else {
                            format!(
                                "Tedavi Ol ({} Altın)",
                                crate::ui::doctor_price(self.progress.level)
                            )
                        },
                    )),
                    N_MECHANIC => {
                        opts.push(("garage".into(), "Araç Üret".into()));
                        opts.push((
                            "repair".into(),
                            format!(
                                "Aracımı Onar ({} Altın)",
                                crate::ui::mechanic_price(self.progress.level)
                            ),
                        ));
                    }
                    N_TRAINER => opts.push((
                        "dog".into(),
                        if self.progress.dog_owned {
                            "Köpeğimi Geliştir".into()
                        } else {
                            "Köpek Sahiplen".into()
                        },
                    )),
                    N_WIZARD => {
                        opts.push(("tp".into(), "Işınlan".into()));
                        if self.progress.level >= crate::deep::LEVEL {
                            opts.push(("deep".into(), "Derin Kök'e İn".into()));
                        }
                        if self.at_home() {
                            opts.push((
                                "homespawn".into(),
                                if self.progress.home_spawn {
                                    "Kampta Doğ".into()
                                } else {
                                    "Burada Doğ".into()
                                },
                            ));
                        }
                    }
                    _ => {}
                }
                opts.push(("chat".into(), "Sohbet Et".into()));
                opts.push(("bye".into(), "Hoşça Kal".into()));
            }
        }
        json!({
            "npc": kind, "name": name, "role": role, "lines": lines, "open": open,
            "opts": opts.iter().map(|(id, l)| json!({"id": id, "label": l})).collect::<Vec<_>>(),
        })
    }

    /// "Ne Yapmalıyım?": oyuncunun durumuna göre yol gösterir (etkin görev, seviye, köpek).
    fn todo_lines(&self, kind: u8) -> Vec<String> {
        let mut out = Vec::new();
        let s = &self.progress.story;
        let lv = self.progress.level;
        if let Some(q) = GUIDE.get(s.guide) {
            let (who, _) = npc_name(q.giver);
            if s.guide_on {
                out.push(format!("{who}'nin verdiği işi bitir: {}.", q.hint));
            } else if lv >= q.min_level && q.giver == N_COMMANDER {
                out.push("Komutan Diana seni şehrin güvenli bölgesinde bekliyor: şehri ve üsleri o anlatır.".into());
            }
        }
        if let Some(q) = MAIN.get(s.main) {
            if s.main_on {
                out.push(format!("Yaşlı Silas'ın görevi: {}.", q.hint));
            } else if lv >= q.min_level {
                out.push(format!(
                    "Yaşlı Silas'ın sana yeni bir işi var: \"{}\". Kampta onu bul.",
                    q.title
                ));
            } else {
                out.push(format!("Silas'ın sıradaki işi için {}. seviyeye ulaşmalısın. Ormanda zombi avla, ağaç kes, tecrübe topla.", q.min_level));
            }
        }
        if !self.progress.dog_owned && lv >= 3 {
            out.push(
                "Henüz köpeğin yok. Barınaktaki Eğitmen Jack'ten bir yol arkadaşı alabilirsin."
                    .into(),
            );
        }
        if lv < 10 {
            out.push(format!(
                "Şehrin kapısı 10. seviyede açılır. Sen şu an {lv}. seviyedesin."
            ));
        } else {
            out.push(
                "Şehir sana açık. Banliyö ve şehir merkezi daha tehlikeli ama ganimeti de bol."
                    .into(),
            );
        }
        if kind == N_DOCTOR && self.player.hp < self.progress.max_hp() * 0.6 {
            out.push("Ama önce şu yaralarına bakalım; böyle dolaşamazsın.".into());
        }
        out
    }

    /// Seviye görevleri teslimden hemen sonra da hazır olabilir
    fn check_level_quests(&mut self) {
        self.story_tick();
    }
}

fn greeting(kind: u8) -> &'static str {
    match kind {
        N_MERCHANT => "Hoş geldin yolcu! Kamyonet bu sefer dolu: her gelişimde başka mallar getiririm, fırsatı kaçırma. Ne lazım?",
        N_QUEST => "Otur evlat, otur. Yaşlı Silas'ın dizleri tutmuyor ama aklı hâlâ yerinde.",
        N_DOCTOR => "Yaralı mısın? Otur şuraya, bir bakayım. Zehirlendiysen de temizlerim.",
        N_MECHANIC => "Motor sesi duydum sandım… Aracın mı bozuldu? Viktor'un elinden kurtulan araç yoktur.",
        N_TRAINER => "Köpekler insanı kokusundan tanır. Seninki iyi bir koku, sana güvenirler.",
        N_ANGLER => "Alçak sesle konuş, balık duyar. Elin titremiyorsa sana göl nasıl dinlenir öğretirim.",
        N_GUIDE => "Bir şey sormak istersen buradayım. Kampın etrafında dikkatli ol.",
        N_WIZARD => "Rüzgâr senin geleceğini fısıldadı yolcu. Haritam açık: bölgeden bölgeye yalnız benim kapılarımla geçilir.",
        _ => "Kuleden her şeyi görüyorum. Zombileri mızrağımla indiririm, sen içeride güvendesin.",
    }
}

pub mod talk {
    //! NPC sohbet konuları: her NPC'nin kendi bölgesi, geçmişi, söylentileri ve oyun ipuçları.
    //! Satırlar normal cümledir; seçenek etiketleri Baş Harfi Büyük yazılır.
    use crate::story::{
        N_ANGLER, N_COMMANDER, N_DOCTOR, N_MECHANIC, N_MERCHANT, N_QUEST, N_TRAINER, N_WIZARD,
    };

    /// Sohbet menüsü konuları (kimlik, etiket). "todo" oyuncunun durumuna göre Story.rs'de üretilir.
    pub fn topics(kind: u8) -> &'static [(&'static str, &'static str)] {
        match kind {
            N_MERCHANT => &[
                ("todo", "Ne Yapmalıyım?"),
                ("area", "Bu Bölge Hakkında"),
                ("self", "Kendinden Bahset"),
                ("tip", "Ticaret Taktikleri"),
                ("rumor", "Söylenti Var Mı?"),
            ],
            N_QUEST => &[
                ("todo", "Ne Yapmalıyım?"),
                ("area", "Bu Bölge Hakkında"),
                ("self", "Kendinden Bahset"),
                ("tip", "Eski Günler"),
                ("rumor", "Söylenti Var Mı?"),
            ],
            N_DOCTOR => &[
                ("todo", "Ne Yapmalıyım?"),
                ("area", "Bu Bölge Hakkında"),
                ("self", "Kendinden Bahset"),
                ("tip", "Sağlık Tavsiyesi"),
                ("rumor", "Söylenti Var Mı?"),
            ],
            N_MECHANIC => &[
                ("todo", "Ne Yapmalıyım?"),
                ("area", "Bu Bölge Hakkında"),
                ("self", "Kendinden Bahset"),
                ("tip", "Araçlar Hakkında"),
                ("rumor", "Söylenti Var Mı?"),
            ],
            N_TRAINER => &[
                ("todo", "Ne Yapmalıyım?"),
                ("area", "Bu Bölge Hakkında"),
                ("self", "Kendinden Bahset"),
                ("tip", "Köpekler Hakkında"),
                ("rumor", "Söylenti Var Mı?"),
            ],
            N_ANGLER => &[
                ("todo", "Ne Yapmalıyım?"),
                ("area", "Bu Bölge Hakkında"),
                ("self", "Kendinden Bahset"),
                ("tip", "Balık Nasıl Tutulur?"),
                ("rumor", "Söylenti Var Mı?"),
            ],
            N_WIZARD => &[
                ("todo", "Ne Yapmalıyım?"),
                ("area", "Kişisel Üs Nedir?"),
                ("self", "Kendinden Bahset"),
                ("tip", "Bölgeler ve Üsler"),
                ("rumor", "Söylenti Var Mı?"),
            ],
            N_COMMANDER => &[
                ("todo", "Ne Yapmalıyım?"),
                ("area", "Bu Bölge Hakkında"),
                ("self", "Kendinden Bahset"),
                ("tip", "Devlet Üsleri"),
                ("rumor", "Söylenti Var Mı?"),
            ],
            _ => &[
                ("todo", "Ne Yapmalıyım?"),
                ("area", "Bu Bölge Hakkında"),
                ("self", "Kendinden Bahset"),
                ("tip", "Kuleler Hakkında"),
                ("rumor", "Söylenti Var Mı?"),
            ],
        }
    }

    /// Sohbet menüsü açılınca NPC'nin söylediği giriş satırı
    pub fn chat_intro(kind: u8) -> &'static str {
        match kind {
            N_MERCHANT => "Konuşmak bedava, dostum. Ama lafı uzatırsan bir şey almak zorunda kalırsın, haha!",
            N_QUEST => "Otur şu kütüğe evlat. Yaşlı bir adamın anlatacak çok şeyi vardır.",
            N_DOCTOR => "Hastalarım şimdilik uyuyor, birkaç dakikam var. Ne merak ediyorsun?",
            N_MECHANIC => "Elim yağlı ama kulağım sende. Sor bakalım.",
            N_TRAINER => "Köpekler dinlenirken ben de biraz soluklanayım. Ne konuşalım?",
            N_ANGLER => "Şamandıra kıpırdamıyor nasılsa. Otur yanıma, konuşalım.",
            N_WIZARD => "Otur, ateş sıcak. Sorularının cevabı bende; ama bazı cevaplar soru sormaktan daha ağırdır.",
            N_COMMANDER => "Nöbet değişimine kadar vaktim var. Sor asker, ama kısa kes.",
            _ => "Nöbetteyim ama gözüm ufukta, kulağım sende. Çabuk sor.",
        }
    }

    /// Bulunulan bölgenin tanıtımı (her NPC "Bu Bölge Hakkında" sorulunca bunu anlatır; V15 kare bölgeler)
    fn area_lines(area: &str) -> Vec<&'static str> {
        match area {
            "city" => vec![
                "Yıkık Şehir'desin. Güneydeki surun dibinde güvenli meydan var: pazar, doktor, tamirci, eğitmen ve Kök Kapısı orada.",
                "Kuzeye çıktıkça önce banliyö, sonra merkez, en tepede sanayi gelir. Her adımda zombiler biraz daha sertleşir.",
                "Kuzeydoğu köşedeki eski arena boş. Titan artık her çeyrek saatte başka bir bölgede uyanıyor.",
                "Elektronik parça, dişli, pil, paslı anahtar ve altın saat en çok bu şehirden çıkar.",
            ],
            "burnt" => vec![
                "Yanık Orman'dasın: kül, duman ve kömürleşmiş ağaçlar. Kül Karakolu güneyde, Kök Kapısı da orada.",
                "Koşucular ve karanlık zombiler dumanın içinde avlanır. Uzun süre aynı yerde durma.",
                "Kömür ve yanık reçine bu küllerin arasından çıkar; güç ve hız iksirleri için lazım.",
            ],
            "desert" => vec![
                "Çöl Otoyolu'ndasın. Çöl Karakolu güneyde, Kök Kapısı onun yanında.",
                "Tank zombiler yavaştır ama vurdukları yer çöker. Kuduz köpekler sürüyle gelir, kenarda kalma.",
                "Kurutulmuş deri, benzin ve akrep zehri bu kumların malıdır.",
            ],
            "bswamp" => vec![
                "Kara Bataklık: zehirli sis ve kara su. Karakol güneyde, Kök Kapısı yanında.",
                "Toksik zombilerin vuruşu zehirler. Yanına panzehir almadan buraya gelme.",
                "Bataklık yosunu, toksik öz ve bataklık demiri burada çıkar.",
            ],
            "harbor" => vec![
                "Donmuş Liman'dasın: buz tutmuş rıhtım, konteynerler ve donmuş gemiler. Liman Karakolu güneyde.",
                "Dünyanın en tehlikeli zombileri burada. Can iksirlerin cebinde olsun.",
                "Donmuş balık, buz kristali ve karanlık kristal yalnız bu limandan çıkar.",
            ],
            "front" => vec![
                "Cephe Hattı'ndasın. Burada zombi yok, askerler var. Karargâh güneyin ortasında.",
                "Kuzeye doğru elli üs ızgara gibi dizili. Her üsün duvarları, kuleleri ve askerleri var.",
                "Üsleri klanınla ele geçirirsin; tuttuğun üs klanına tecrübe ve ödül kazandırır.",
                "Barut kesesi ve askerî devre kartı üs askerlerinden düşer.",
            ],
            "home" => vec![
                "Burası senin üssün. Kimse göremez, kimse giremez; yalnız büyücü kapı açar.",
                "Sandıklarını buraya kur: içindekiler ne sen ölünce kaybolur ne de başkası alır.",
            ],
            _ => vec![
                "Başlangıç Ormanı'ndasın. Kamp güneyde: ateş, tüccarın durağı ve Büyücü Aldric orada.",
                "Batıda Doktor Elena'nın sahra hastanesi, doğuda Jack'in köpek barınağı, kuzeyde Viktor'un benzinliği var. Üçü de güvenli.",
                "Nehrin güneyi sakindir. Köprüleri geçince Derin Orman başlar; nehrin bittiği bataklıkta zehirli bir kaynak var.",
                "Ormanın kenarını sık ağaçlar keser. Başka bölgelere yürüyerek gidilmez, Kök Kapısı götürür.",
            ],
        }
    }

    /// Sabit konuların satırları; `seed` söylentileri ve kişisel hikâyeleri değiştirir, `area` bulunulan bölge.
    pub fn topic_lines(kind: u8, topic: &str, seed: usize, area: &str) -> Vec<&'static str> {
        let pick = |all: &[&'static [&'static str]]| all[seed % all.len()].to_vec();
        match (kind, topic) {
            (N_WIZARD, "area") => vec![
                "Kişisel üssün, dünyanın kıyısında duvarlarla çevrili küçük bir bahçe. Oraya yalnız ben kapı açabilirim.",
                "Kimse göremez, kimse giremez. Sandıklarını orada kur, eşyalarını sakla; çantan hafiflesin.",
                "İstersen öldüğünde orada uyanırsın. Bunu bana üssünde söyle, ayarlarım.",
            ],
            (_, "area") => area_lines(area),
            // ------------------------------------------------------------------ tüccar
            (N_MERCHANT, "self") => pick(&[
                &["Ben Marco. Salgından önce kasabanın en büyük nalbur dükkânı benimdi.",
                  "Şimdi dükkânım bu kamyonet. Karakoldan karakola gider, her durakta birkaç dakika beklerim.",
                  "Kimse beni kahraman sanmasın; ben sadece insanlara ihtiyaçlarını getiriyorum."],
                &["Karım ve kızım güneydeki kampa kaçtı. Bir gün yollar açılırsa onları bulacağım.",
                  "O güne kadar direksiyonu bırakmam. Her durakta birilerine onları sorarım."],
            ]),
            (N_MERCHANT, "tip") => vec![
                "Her gelişimde başka mallar getiririm ve herkes aynı malları görür. Neyi ne sıklıkla getirdiğimi Olasılıklar sekmesinde gösteririm.",
                "Malzemeyi çöpe atma: kumaş, ip ve paslı metal neredeyse her tarifte lazım.",
                "Fazla kemiğin ya da derin varsa bana sat; kaç tane satacağını sen seçersin.",
                "Ticaret yeteneğini geliştirirsen eşyalarını daha iyi fiyata alırım. Söz.",
            ],
            (N_MERCHANT, "rumor") => pick(&[
                &["Bir müşterim şehirde, eski bankanın kasasında asker sandıkları gördüğünü söyledi.", "Doğru mu bilmem; o adam bir kere de beni kandırmıştı."],
                &["Bir yolcu, Titan'ın göğsünde ateş yandığını anlattı.", "Kalbi bir fırın gibiymiş. Ben görmek istemem."],
                &["Gizemli ağacın altında mantar toplayan bir kadın varmış.", "Kimse yüzünü görmemiş. Selamını alanlar zombi görmeden eve dönmüş."],
            ]),
            // ------------------------------------------------------------------ görevci
            (N_QUEST, "self") => pick(&[
                &["Kırk yıl köy öğretmenliği yaptım evlat. Çocuklara harita okumayı öğretirdim.",
                  "Şimdi haritaları kendim çiziyorum; her kâğıt bir hayat kurtarır.",
                  "Bacaklarım artık yürümüyor ama aklım hâlâ yolları hatırlıyor."],
                &["Bu kampı üç kişi kurduk: ben, Marco ve bir asker. Adını söylemem; o kuledeki nöbetinden hiç dönmedi.",
                  "Onun mızrağı hâlâ kulede asılı. Askerler onu uğur sayar."],
            ]),
            (N_QUEST, "tip") => vec![
                "Eskiden bu ormanda av vardı. Şimdi avcı biziz, av da onlar.",
                "Görevlerimi bitirdikçe sana daha zor işler veririm. Hedef haritanda işaretlidir; Görevler tuşunda da yazar.",
                "Günlük ve haftalık görevleri unutma. Küçük işlerdir ama altın, tecrübe ve bilet puanı verir.",
            ],
            (N_QUEST, "rumor") => pick(&[
                &["Bataklıkta bir kurbağanın konuştuğunu duydum. Herhalde zehirli suyu içen biri uydurmuştur.", "Ama yine de… Kaynağı temizlersen öğreniriz."],
                &["Şehrin kapısını kimin yıktığını herkes merak ediyor.", "Bence Titan değil; kapı içeriden açıldı. Biri bir şey saklıyor."],
                &["Geceleri ormanda bir ışık dolaşıyormuş.", "Fener mi, ruh mu, bilmiyorum. Bir gece sen de bak."],
            ]),
            // ------------------------------------------------------------------ doktor
            (N_DOCTOR, "self") => pick(&[
                &["Şehir hastanesinde acil serviste çalışıyordum. İlk ısırık vakası bana geldi.",
                  "Ne olduğunu anlamamız iki gün sürdü. O iki gün her şeyi değiştirdi.",
                  "Şimdi tek yapabildiğim, buraya ulaşanları hayatta tutmak."],
                &["Uyumuyorum desem yalan olur, ama az uyuyorum.", "Her gece birileri kapıya gelir. Ben de kapıyı her gece açarım."],
            ]),
            (N_DOCTOR, "tip") => vec![
                "Bandaj küçük yaralar içindir: iki kumaş ve bir reçineyle elde yapılır, hemen etki eder.",
                "İlk yardım kiti ağır yaralarda hayat kurtarır. İki bandaj, bataklık yosunu ve kurutulmuş deriyle yapılır.",
                "Zehirlendiysen canın yavaş yavaş akar. Panzehir iç ya da bana gel; yirmi altına seni temizlerim.",
                "Sağlık eşyalarını ceplerine koy; çantayı karıştırırken zombi beklemez.",
            ],
            (N_DOCTOR, "rumor") => pick(&[
                &["Kara Bataklık'tan gelen yaralıların kanı yeşile çalıyor.", "Zehir orada bir yerden kaynıyor."],
                &["Karanlık zombilerin gözleri mor parlıyor. Işıktan kaçmıyorlar, ışığa koşuyorlar.", "Fenerini gece dikkatli kullan."],
            ]),
            // ------------------------------------------------------------------ tamirci
            (N_MECHANIC, "self") => pick(&[
                &["Otuz yıl kamyon tamir ettim. Motorun sesinden derdini anlarım.",
                  "Salgın başladığında herkes kaçıyordu; ben kaçanların arabalarını tamir ediyordum.",
                  "Sonunda kaçacak kimse kalmadı, ben de buraya yerleştim."],
                &["Bir arabayı tamir etmek için üç gün uğraştım.", "Sonra bir tank zombi devirdi. Hayat işte."],
            ]),
            (N_MECHANIC, "tip") => vec![
                "Bana parçaları getir, aracını ben yaparım: tekerlek, motor ve gövde. Hazır olunca anahtarı postayla yollarım.",
                "Motosiklet tek kişilik ama çeviktir. Araba iki kişiliktir; yanına bir arkadaşını al.",
                "Yakıt biterse araç durur. Benzin çölde bulunur; bidonu çantanda taşı.",
                "Zombilere çarpmak onları ezer ama aracın da hasar alır. Duman çıkıyorsa yanıma getir.",
            ],
            (N_MECHANIC, "rumor") => pick(&[
                &["Şehirdeki sanayi bölgesinde çalışan bir jeneratör sesi duyuluyormuş.", "Biri orada yaşıyor olmalı. Ya da bir şey."],
                &["Askerî kamyonların konvoyu son kez cepheye giderken görülmüş.", "İçlerinde ne vardı, kimse bilmiyor."],
            ]),
            // ------------------------------------------------------------------ köpek eğitmeni
            (N_TRAINER, "self") => pick(&[
                &["Ben Jack. Eskiden polis köpeklerini eğitirdim.",
                  "Salgın gecesi köpeklerim beni uyandırdı; havlamasalar şimdi burada olmazdım.",
                  "O yüzden onlara borçluyum. Her sahipsiz köpeğe bir yuva bulacağım."],
                &["İlk köpeğimin adı Karabaş'tı.", "Şimdi barınaktaki her yavru onun torunu sayılır."],
            ]),
            (N_TRAINER, "tip") => vec![
                "Köpek yalnızca benden alınır. Başka kimseye güvenme.",
                "Köpeğin seni takip eder, yakındaki düşmana saldırır. Zombiler de ona saldırır; onu korumayı unutma.",
                "Canı biterse bayılır ve otuz saniye sonra kendine gelir.",
                "Isırık, can ve iyileşme olmak üzere üç yönü var; altınla ben geliştiririm.",
            ],
            (N_TRAINER, "rumor") => pick(&[
                &["Ormanda beyaz bir kurt görülmüş. Zombi değilmiş.", "Gözleri insan gibi bakıyormuş. Bulursan bana söyle."],
                &["Zombi köpekler geceleri uluyunca barınaktakiler susuyor.", "Korkudan değil; dinliyorlar sanki."],
            ]),
            // ------------------------------------------------------------------ balıkçı
            (N_ANGLER, "self") => pick(&[
                &["Adım Nadya. Silas'la yirmi yıl aynı teknede ağ çektik.",
                  "Işıklar gelince herkes kampa koştu. Ben gölde kaldım; su yalan söylemez.",
                  "Silas geceleri hâlâ kıyıya bakar. Neye baktığını sorma, o anlatmaz."],
                &["Annemden bir olta, babamdan bir sandal kaldı.", "İkisi de hâlâ su üstünde. Ben de öyle."],
            ]),
            (N_ANGLER, "tip") => vec![
                "Kıyıya gel, Balık Tut tuşuna bas. Sağ çubuğu geri çek ve bırak; ne kadar çekersen o kadar uzağa gider.",
                "Suda gölge görürsen oraya at, ısırık çabuk gelir. Küçük titremeye aldanma; şamandıra batınca dokun.",
                "Basılı tutunca sararsın ama misina gerilir. Balık sağa kaçarsa sol çubuğu sola it.",
                "Gerilimi yeşilde tut: balık yorulur. Kırmızıda misina kopar, boşta kalırsa balık kaçar.",
                "Tuttuğunu bana satabilir ya da ateş başında pişirebilirsin. Her yemek on beş dakika güç verir.",
            ],
            (N_ANGLER, "rumor") => pick(&[
                &["Dolunayda göle ay düşer derler. Yarısı doğru.", "Ay Sazanı yalnız o gece çıkar, pulları kendi ışığıyla parlar."],
                &["Kışın göl donunca adacığa yürünür.", "Oradaki meşenin altında birinin eşyaları kalmış. Ben gitmedim, sen git."],
                &["Şişede mektup çıkarsa okumadan atma.", "Birini yirmi yıldır bekliyorum."],
            ]),
            // ------------------------------------------------------------------ büyücü
            (N_WIZARD, "self") => pick(&[
                &["Adım Aldric. Salgından önce şehrin rasathanesinde yıldızları sayardım.",
                  "Gökyüzü değişince ben de değiştim. Artık yıldızlar değil, kapılar sayıyorum.",
                  "Dünya artık parça parça; her bölge ayrı bir kare. Bölgeden bölgeye yürünmez, kapımdan geçilir."],
                &["Bu kapıları bana kim öğretti diye sorma. Rüyamda yaşlı bir kadın vardı; gizemli ağacın altında oturuyordu.",
                  "Uyandığımda ellerimde mavi bir ışık vardı. O günden beri yolcuları taşırım."],
            ]),
            (N_WIZARD, "tip") => vec![
                "Dünya yedi bölgeye ayrıldı: orman, şehir, yanık orman, çöl, kara bataklık, liman ve cephe. Her birinden kendi malzemesi çıkar.",
                "Haritama bak: bir bölgeye dokunursan orada ne yaşadığını, ne düştüğünü ve kaçıncı seviyede gitmen gerektiğini söylerim.",
                "Kilitli adalar karanlık ve kilitlidir; seviyen yetince kilit açılır.",
                "Elli devlet üssünün hepsi Cephe Hattı'nda; 10. seviyeden sonra seni oraya ben götürürüm.",
                "Askerleri temizleyip klanınla bayrağın dibinde on saniye durursan üs klanının olur.",
                "Keskin nişancının kırmızı lazerini görürsen yerinden kıpırda ya da takla at; mermi lazerin olduğu yere gider.",
            ],
            (N_WIZARD, "rumor") => pick(&[
                &["Donmuş Liman'dan gelen bir tüccar, buz tutmuş konteynerlerin içinde ışık gördüğünü anlattı.", "Kim bilir, belki asker sandıklarıdır, belki de daha kötüsü."],
                &["Yanık Orman hâlâ tütüyor. Ateşi kimin yaktığını bilen yok.", "Ama küllerin arasında koşan şeyler var; yalnız gitme."],
                &["Titan tek yerde durmuyor. Her çeyrek saatte başka bir bölgede uyanıyor.", "Haritama bakarsan nerede olduğunu görürsün; kırmızı işaret onun."],
            ]),
            // ------------------------------------------------------------------ komutan
            (N_COMMANDER, "self") => vec![
                "Salgından önce sınır karakolundaydım. Emir gelmedi, ben de emir vermeye başladım.",
                "Şehre ve cepheye gelen her hayatta kalanı kayda geçiririm. Sen de artık kayıtlısın asker.",
            ],
            (N_COMMANDER, "tip") => vec![
                "Üs almak için önce askerleri temizle, sonra bayrak halkasında on saniye dur. Klanın yoksa üs tutamazsın.",
                "Keskin nişancının lazeri üstündeyse yer değiştir ya da takla at.",
                "Yeni askerler helikopterle iner ve ilk beş saniye hiçbir şey onlara işlemez. Boşuna vurma, siper al.",
                "Tuttuğun üssü boş bırakma: devlet geri almak için asker indirir, bazen de bombalar.",
            ],
            (N_COMMANDER, "rumor") => pick(&[
                &["Cephe Hattı'nda klanların gece boyu çatıştığı söyleniyor.", "Sabah olunca bayrakların yarısı el değiştirmiş oluyor."],
                &["Karargâhtaki telsizci, kimsenin uzun süre tutamadığı bir üs olduğunu söyledi.", "Her alan bir hafta içinde kaybediyormuş."],
            ]),
            // ------------------------------------------------------------------ kule askeri
            (_, "self") => vec![
                "Bölüğümden geriye ben kaldım. Mızrak kullanmayı burada öğrendim; mermi çoktan bitti.",
                "Nöbet bana iyi geliyor. Düşünecek vakit bırakmıyor.",
            ],
            (_, "tip") => vec![
                "Kuleler güvenli bölgenin sınırını korur. Peşinde zombi varsa kuleye doğru koş.",
                "Zombiler güvenli bölgeye giremez; girmeye kalkanı gökten bir yıldırım çarpar.",
            ],
            (_, "rumor") => pick(&[
                &["Dün gece cephe tarafından bir helikopter sesi duydum.", "Kim uçurur bu zamanda? Bir bilen varsa söylesin."],
                &["Titan'ın kükremesini kulede bile hissettim.", "Hazır olmadan peşine düşme."],
            ]),
            _ => vec!["Bunu bilmiyorum, kusura bakma."],
        }
    }
}

pub mod seasons {
    //! Sezon takvimi: 2027'de her ay yeni bir sezon (Sezon 2-13). Tek kaynak burasıdır.
    //!
    //! - Tarihler Türkiye saatiyle ayın ilk günü 00:00'da başlar, bir sonraki ayın ilk günü 00:00'da biter.
    //! - Hangi sezonun açık olduğuna sunucu karar verir (Schema.sql `seasons` tablosu); oyun gelen numaraya göre buradaki
    //!   temayı, ödülleri ve görevleri kullanır. SQL tarafındaki tablo bununla aynı olmalı (Database/Tests.sql).
    //! - Elmaslı kademeler her sezonda aynıdır (Schema.sql `_zx_pass_gems`): eski sürümle oynayan da ödülünü alabilir.
    //! - Bilet görünümleri (karakter 25., araç 19. kademe) sunucuda kaydedilir (`skin:` ödülü → skins_owned).

    use crate::data::{
        QuestDef, QuestKind, SkinDef, PASS_REWARDS, PASS_TIERS, SEASON_QUESTS, SKINS,
    };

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
        QuestDef {
            id,
            title,
            kind,
            goal,
            gold: 4000,
            xp: 9000,
            pass_xp: 5000,
        }
    }

    macro_rules! season {
        ($id:expr, $name:expr, $start:expr, $color:expr, $accent:expr, $mat:expr, $div:expr, $use:expr, $gear:expr, $ch:expr, $ve:expr, $q:expr) => {
            SeasonDef {
                id: $id,
                name: $name,
                start: $start,
                color: $color,
                accent: $accent,
                mat: $mat,
                mat_div: $div,
                consumable: $use,
                gear: $gear,
                skin_char: $ch,
                skin_vehicle: $ve,
                quest: $q,
            }
        };
    }

    pub const SEASONS: &[SeasonDef] = &[
        season!(
            2,
            "Buz Kıran",
            "2027-01-01",
            0x5FC8FF,
            0xE8FAFF,
            "ice_shard",
            1,
            "frozen_fish",
            "boots_titan",
            "sk_s02",
            "vs_s02",
            quest("sq_s02", "40 Tank Zombi Öldür", QuestKind::KillType(5), 40)
        ),
        season!(
            3,
            "Kurt Kışı",
            "2027-02-01",
            0x9AA8C8,
            0xF2F6FF,
            "dried_hide",
            1,
            "food",
            "w_katana",
            "sk_s03",
            "vs_s03",
            quest(
                "sq_s03",
                "250 Zombi Köpek Öldür",
                QuestKind::KillType(2),
                250
            )
        ),
        season!(
            4,
            "Zehir Baharı",
            "2027-03-01",
            0x7ED83A,
            0xE4FF8A,
            "toxic",
            1,
            "antidote",
            "neck_dark",
            "sk_s04",
            "vs_s04",
            quest(
                "sq_s04",
                "200 Toksik Zombi Öldür",
                QuestKind::KillType(3),
                200
            )
        ),
        season!(
            5,
            "Küllerin Uyanışı",
            "2027-04-01",
            0xE0622A,
            0xFFC27A,
            "scorched_resin",
            1,
            "potion_heal",
            "w_effigy",
            "sk_s05",
            "vs_s05",
            quest(
                "sq_s05",
                "500 Koşucu Zombi Öldür",
                QuestKind::KillType(1),
                500
            )
        ),
        season!(
            6,
            "Demir Yağmuru",
            "2027-05-01",
            0x7F93A6,
            0xD8E6F2,
            "powder_pouch",
            1,
            "medkit",
            "w_sniper",
            "sk_s06",
            "vs_s06",
            quest(
                "sq_s06",
                "300 Asker Etkisiz Hale Getir",
                QuestKind::Soldier,
                300
            )
        ),
        season!(
            7,
            "Çöl Fırtınası",
            "2027-06-01",
            0xE0B050,
            0xFFF0B8,
            "scorpion_venom",
            1,
            "energy",
            "w_uzi",
            "sk_s07",
            "vs_s07",
            quest("sq_s07", "30.000 Altın Kazan", QuestKind::Gold, 30_000)
        ),
        season!(
            8,
            "Kızgın Asfalt",
            "2027-07-01",
            0xFF4A3A,
            0xFFD23A,
            "electronics",
            1,
            "potion_speed",
            "w_rpg",
            "sk_s08",
            "vs_s08",
            quest(
                "sq_s08",
                "1.000 Aylak Zombi Öldür",
                QuestKind::KillType(0),
                1000
            )
        ),
        season!(
            9,
            "Titanların Gazabı",
            "2027-08-01",
            0xC8782A,
            0xFFE07A,
            "titan_shard",
            2,
            "potion_power",
            "jacket_titan",
            "sk_s09",
            "vs_s09",
            quest("sq_s09", "12 Titan Yen", QuestKind::KillType(7), 12)
        ),
        season!(
            10,
            "Hurda Krallığı",
            "2027-09-01",
            0xB06A3A,
            0x7FE0C8,
            "gear",
            1,
            "energy",
            "w_ak47",
            "sk_s10",
            "vs_s10",
            quest("sq_s10", "200 Eşya Üret", QuestKind::Craft, 200)
        ),
        season!(
            11,
            "Karanlık Hasat",
            "2027-10-01",
            0x9A4AE0,
            0xFF9A3A,
            "dark_crystal",
            1,
            "potion_heal",
            "ring_titan",
            "sk_s11",
            "vs_s11",
            quest(
                "sq_s11",
                "200 Karanlık Zombi Öldür",
                QuestKind::KillType(4),
                200
            )
        ),
        season!(
            12,
            "Kara Bataklık",
            "2027-11-01",
            0x2F9A78,
            0xB8F0A0,
            "bog_iron",
            1,
            "antidote",
            "pants_titan",
            "sk_s12",
            "vs_s12",
            quest(
                "sq_s12",
                "25 Gizemli Zombi Öldür",
                QuestKind::KillType(6),
                25
            )
        ),
        season!(
            13,
            "Son Gece",
            "2027-12-01",
            0x3A5AE0,
            0xFFD86A,
            "gold_watch",
            2,
            "potion_power",
            "helm_titan",
            "sk_s13",
            "vs_s13",
            quest("sq_s13", "2.500 Zombi Öldür", QuestKind::Kill, 2500)
        ),
    ];

    /// Her sezonda ortak olan yedi görev: bir aya göre ölçülü (Sezon 1'in hedefleri 11 haftalıktı).
    pub const MONTH_QUESTS: &[QuestDef] = &[
        QuestDef {
            id: "sm_kill",
            title: "1.200 Zombi Öldür",
            kind: QuestKind::Kill,
            goal: 1200,
            gold: 3000,
            xp: 6000,
            pass_xp: 4000,
        },
        QuestDef {
            id: "sm_titan",
            title: "5 Titan Yen",
            kind: QuestKind::KillType(7),
            goal: 5,
            gold: 3000,
            xp: 8000,
            pass_xp: 5000,
        },
        QuestDef {
            id: "sm_base",
            title: "8 Devlet Üssü Ele Geçir",
            kind: QuestKind::BaseCap,
            goal: 8,
            gold: 3000,
            xp: 7000,
            pass_xp: 5000,
        },
        QuestDef {
            id: "sm_soldier",
            title: "120 Asker Etkisiz Bırak",
            kind: QuestKind::Soldier,
            goal: 120,
            gold: 3000,
            xp: 7000,
            pass_xp: 4000,
        },
        QuestDef {
            id: "sm_craft",
            title: "80 Eşya Üret",
            kind: QuestKind::Craft,
            goal: 80,
            gold: 3000,
            xp: 5000,
            pass_xp: 3000,
        },
        QuestDef {
            id: "sm_chop",
            title: "400 Ağaç Kes",
            kind: QuestKind::Chop,
            goal: 400,
            gold: 3000,
            xp: 5000,
            pass_xp: 3000,
        },
        QuestDef {
            id: "sm_mine",
            title: "150 Kaya Kır",
            kind: QuestKind::Mine,
            goal: 150,
            gold: 3000,
            xp: 5000,
            pass_xp: 3000,
        },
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
            return PASS_REWARDS
                .iter()
                .map(|(t, a, b)| (*t, a.to_string(), b.to_string()))
                .collect();
        };
        let fill = |r: &str| -> String {
            let (k, n) = r.split_once(':').unwrap_or((r, "1"));
            match k {
                "@mat" => format!(
                    "{}:{}",
                    s.mat,
                    (n.parse::<u32>().unwrap_or(1) / s.mat_div).max(1)
                ),
                "@use" => format!("{}:{n}", s.consumable),
                "@gear" => format!("{}:{n}", s.gear),
                "@char" => format!("skin:{}", s.skin_char),
                "@veh" => format!("skin:{}", s.skin_vehicle),
                _ => r.to_string(),
            }
        };
        TRACK
            .iter()
            .map(|(t, a, b)| (*t, fill(a), fill(b)))
            .collect()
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

    /// Bu kademeye ulaşmak için gereken toplam XP (Schema.sql `_zx_pass_xp_for` ile aynı)
    pub fn xp_for(id: u32, tier: u32) -> u32 {
        (1..=tier.min(PASS_TIERS)).map(|t| tier_xp(id, t)).sum()
    }

    /// Sezonun görevleri: yedi ortak görev ve sezona özel görev (Sezon 1: eski liste)
    pub fn quest_ids(id: u32) -> Vec<&'static str> {
        match season(id) {
            Some(s) => MONTH_QUESTS
                .iter()
                .map(|q| q.id)
                .chain([s.quest.id])
                .collect(),
            None => SEASON_QUESTS.iter().map(|q| q.id).collect(),
        }
    }

    /// Kimliğiyle sezon görevi (bütün sezonlar)
    pub fn season_quest(id: &str) -> Option<&'static QuestDef> {
        SEASON_QUESTS
            .iter()
            .chain(MONTH_QUESTS)
            .chain(SEASONS.iter().map(|s| &s.quest))
            .find(|q| q.id == id)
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
}
