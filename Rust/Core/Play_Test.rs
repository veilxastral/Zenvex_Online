//! Oyuncu gibi baştan sona oynayan deneme (Test_Player.rs). Hile yok; takılınca, sınır aşılınca ya da kayıt bozulunca kalır.
//!
//! ZX_OYNA_SAAT: en çok kaç saatlik oyun (varsayılan 5), ZX_OYNA_SEVIYE: hedef seviye (varsayılan 10),
//! ZX_OYNA_TOHUM: rastgelelik tohumu, ZX_OYNA_DAKIKA: gerçek zaman sınırı (varsayılan 40),
//! ZX_OYNA_BASLA: bu seviyeden, o seviyenin silah ve zırhıyla başla (varsayılan 1: sıfırdan).
use zenvex_core::oyuncu::Bot;
use zenvex_core::Progress;

#[test]
fn bastan_sona_oyna() {
    let env = |k: &str, d: f64| std::env::var(k).ok().and_then(|v| v.parse().ok()).unwrap_or(d);
    let (hours, target, seed) = (env("ZX_OYNA_SAAT", 5.0), env("ZX_OYNA_SEVIYE", 10.0) as u32, env("ZX_OYNA_TOHUM", 7.0) as u64);
    let (tohum, basla) = (seed.wrapping_mul(0x9E37_79B9_7F4A_7C15), env("ZX_OYNA_BASLA", 1.0) as u32);
    let mut b = if basla > 1 { Bot::seviyeden(basla, 20_800, tohum) } else { Bot::new(Progress::default(), 20_800, tohum) };
    let wall = std::time::Instant::now();
    let (mut last, mut since) = ((0, 0, 0, 0, 0), 0.0);
    let mut next_day = 2.0 * 3600.0;
    while b.t < hours * 3600.0 && b.g.progress.level < target && wall.elapsed().as_secs_f64() < env("ZX_OYNA_DAKIKA", 40.0) * 60.0 {
        b.housekeeping();
        b.story();
        let s = &b.g.progress.story;
        let now = (s.guide, s.main, s.guide_n + s.main_n, b.g.progress.level, b.g.progress.xp / 50);
        if now != last {
            last = now;
            since = b.t;
        } else if b.t - since > 3600.0 * (b.g.progress.level as f64 / 10.0).max(1.0) {
            b.report();
            panic!("Uzun süredir ilerleme yok: rehber {} hikâye {}", b.g.progress.story.guide, b.g.progress.story.main);
        }
        if b.t > next_day {
            next_day += 2.0 * 3600.0;
            b.relog();
            // zamanla zorluk indirimi geri alınır
            b.ease = b.ease.saturating_sub(1);
        }
    }
    b.report();
    assert!(b.g.progress.level >= target.min(10), "{hours} saatte 10. seviyeye bile gelinemedi");
}
