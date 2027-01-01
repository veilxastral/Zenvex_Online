//! Kotlin `com.zenvex.online.game.Native` nesnesinin JNI uygulaması.
//! Oyun nesnesi `Box<Game>` olarak tutulur, Kotlin'e `Long` tutamaç olarak verilir.
#![allow(non_snake_case)]

use jni::objects::{JByteBuffer, JClass, JFloatArray, JIntArray, JString};
use jni::sys::{jdouble, jfloat, jint, jlong};
use jni::{Env, EnvUnowned};
use std::cell::RefCell;
use zenvex_core::game::{Remote, STRIDE};
use zenvex_core::{Game, Input};
use zenvex_render::{relief, Piece, Renderer};

/// Uzak oyuncu kaydı: x, y, yön, anim, anim_t, karakter, ekipman0..2, araç
pub const REMOTE_STRIDE: usize = 10;
/// Yerel oyuncu kaydı (çevrimiçi yayın): aynı sıra
pub const LOCAL_STRIDE: usize = 10;

thread_local! {
    static DRAW_BUF: RefCell<Vec<f32>> = RefCell::new(vec![0.0; STRIDE * 6000]);
    static PIX_BUF: RefCell<Vec<u32>> = const { RefCell::new(Vec::new()) };
}

fn game<'a>(h: jlong) -> Option<&'a mut Game> {
    if h == 0 {
        None
    } else {
        // SAFETY: tutamaç `create` ile oluşturuldu ve `destroy` çağrılana kadar geçerli;
        // Kotlin tarafı tüm çağrıları tek bir kilit altında yapar.
        Some(unsafe { &mut *(h as *mut Game) })
    }
}

/// Kotlin'den gelen çağrıyı çalıştırır; panik ya da JNI hatası uygulamayı kapatmaz, Kotlin'e istisna olarak döner.
fn call<'l, T: Default>(mut env: EnvUnowned<'l>, f: impl FnOnce(&mut Env<'l>) -> T) -> T {
    env.with_env(|e| -> jni::errors::Result<T> { Ok(f(e)) })
        .resolve::<jni::errors::ThrowRuntimeExAndDefault>()
}

fn jstr<'l>(env: &mut Env<'l>, s: &str) -> JString<'l> {
    JString::from_str(env, s).unwrap_or_default()
}

fn rstr(env: &Env, s: &JString) -> String {
    s.try_to_string(env).unwrap_or_default()
}

#[unsafe(no_mangle)]
pub extern "system" fn Java_com_zenvex_online_game_Native_create<'l>(
    env: EnvUnowned<'l>,
    _c: JClass<'l>,
    seed: jlong,
    save: JString<'l>,
    day: jint,
) -> jlong {
    call(env, |env| {
        let save = rstr(env, &save);
        let progress = if save.is_empty() {
            zenvex_core::Progress::default()
        } else {
            zenvex_core::progress_from_json(&save)
        };
        Box::into_raw(Box::new(Game::new(
            seed as u64,
            progress,
            day.max(0) as u32,
        ))) as jlong
    })
}

#[unsafe(no_mangle)]
pub extern "system" fn Java_com_zenvex_online_game_Native_destroy<'l>(
    _env: EnvUnowned<'l>,
    _c: JClass<'l>,
    h: jlong,
) {
    if h != 0 {
        // SAFETY: `create` tarafından Box::into_raw ile üretildi, yalnızca bir kez serbest bırakılır.
        drop(unsafe { Box::from_raw(h as *mut Game) });
    }
}

#[unsafe(no_mangle)]
pub extern "system" fn Java_com_zenvex_online_game_Native_worldJson<'l>(
    env: EnvUnowned<'l>,
    _c: JClass<'l>,
    h: jlong,
) -> JString<'l> {
    call(env, |env| {
        let s = game(h)
            .map(|g| zenvex_core::world_json(g))
            .unwrap_or_default();
        jstr(env, &s)
    })
}

#[unsafe(no_mangle)]
pub extern "system" fn Java_com_zenvex_online_game_Native_uiJson<'l>(
    env: EnvUnowned<'l>,
    _c: JClass<'l>,
    h: jlong,
    kind: JString<'l>,
) -> JString<'l> {
    call(env, |env| {
        let kind = rstr(env, &kind);
        let s = game(h)
            .map(|g| g.ui_json(&kind))
            .unwrap_or_else(|| "{}".into());
        jstr(env, &s)
    })
}

#[unsafe(no_mangle)]
pub extern "system" fn Java_com_zenvex_online_game_Native_command<'l>(
    env: EnvUnowned<'l>,
    _c: JClass<'l>,
    h: jlong,
    cmd: JString<'l>,
) -> JString<'l> {
    call(env, |env| {
        let cmd = rstr(env, &cmd);
        let s = game(h)
            .map(|g| g.command(&cmd))
            .unwrap_or_else(|| "{\"ok\":false,\"msg\":\"oyun yok\"}".into());
        jstr(env, &s)
    })
}

#[unsafe(no_mangle)]
pub extern "system" fn Java_com_zenvex_online_game_Native_step<'l>(
    env: EnvUnowned<'l>,
    _c: JClass<'l>,
    h: jlong,
    dt: jfloat,
    input: JFloatArray<'l>,
) {
    call(env, |env| {
        let mut v = [0.0f32; 6];
        if input.get_region(env, 0, &mut v).is_err() {
            return;
        }
        if let Some(g) = game(h) {
            g.step(
                dt,
                Input {
                    move_x: v[0],
                    move_y: v[1],
                    atk_x: v[2],
                    atk_y: v[3],
                    attacking: v[4] > 0.5,
                    charging: v[5] > 0.5,
                },
            );
        }
    })
}

/// view: [x, y, w, h, bitki_yoğunluğu]
#[unsafe(no_mangle)]
pub extern "system" fn Java_com_zenvex_online_game_Native_drawList<'l>(
    env: EnvUnowned<'l>,
    _c: JClass<'l>,
    h: jlong,
    view: JFloatArray<'l>,
    out: JFloatArray<'l>,
) -> jint {
    call(env, |env| {
        let Some(g) = game(h) else { return 0 };
        let mut v = [0.0f32; 5];
        if view.get_region(env, 0, &mut v).is_err() {
            return 0;
        }
        let cap = out.len(env).unwrap_or(0);
        DRAW_BUF.with(|b| {
            let mut buf = b.borrow_mut();
            let len = (cap.min(buf.len()) / STRIDE) * STRIDE;
            let n = g.draw_list(v[0], v[1], v[2], v[3], &mut buf[..len], v[4]);
            let _ = out.set_region(env, 0, &buf[..n * STRIDE]);
            n as jint
        })
    })
}

#[unsafe(no_mangle)]
pub extern "system" fn Java_com_zenvex_online_game_Native_hud<'l>(
    env: EnvUnowned<'l>,
    _c: JClass<'l>,
    h: jlong,
    out: JFloatArray<'l>,
) {
    call(env, |env| {
        if let Some(g) = game(h) {
            let _ = out.set_region(env, 0, &g.hud());
        }
    })
}

/// Radar kayıtları (x, y, tür) üçlüleri; dönen değer kayıt sayısı.
#[unsafe(no_mangle)]
pub extern "system" fn Java_com_zenvex_online_game_Native_radar<'l>(
    env: EnvUnowned<'l>,
    _c: JClass<'l>,
    h: jlong,
    out: JFloatArray<'l>,
) -> jint {
    call(env, |env| {
        let Some(g) = game(h) else { return 0 };
        let cap = out.len(env).unwrap_or(0);
        let mut buf = vec![0.0f32; cap];
        let n = g.radar(&mut buf);
        let _ = out.set_region(env, 0, &buf[..n * 3]);
        n as jint
    })
}

#[unsafe(no_mangle)]
pub extern "system" fn Java_com_zenvex_online_game_Native_events<'l>(
    env: EnvUnowned<'l>,
    _c: JClass<'l>,
    h: jlong,
) -> JString<'l> {
    call(env, |env| {
        let s = game(h)
            .map(|g| g.take_events_json())
            .unwrap_or_else(|| "[]".into());
        jstr(env, &s)
    })
}

#[unsafe(no_mangle)]
pub extern "system" fn Java_com_zenvex_online_game_Native_saveJson<'l>(
    env: EnvUnowned<'l>,
    _c: JClass<'l>,
    h: jlong,
) -> JString<'l> {
    call(env, |env| {
        let s = game(h)
            .map(|g| {
                g.sync_pos();
                zenvex_core::progress_to_json(g.saved())
            })
            .unwrap_or_default();
        jstr(env, &s)
    })
}

/// Zemin dokuları: `size`x`size` ARGB, world::ground sırasıyla art arda.
#[unsafe(no_mangle)]
pub extern "system" fn Java_com_zenvex_online_game_Native_setTextures<'l>(
    env: EnvUnowned<'l>,
    _c: JClass<'l>,
    h: jlong,
    size: jint,
    pixels: JIntArray<'l>,
) {
    call(env, |env| {
        let Some(g) = game(h) else { return };
        let size = size.max(1) as usize;
        let len = pixels.len(env).unwrap_or(0);
        let mut all = vec![0i32; len];
        if pixels.get_region(env, 0, &mut all).is_err() {
            return;
        }
        let per = size * size;
        let tex = std::sync::Arc::make_mut(&mut g.textures);
        tex.size = size;
        tex.tex = all
            .chunks(per)
            .filter(|c| c.len() == per)
            .map(|c| c.iter().map(|&p| p as u32).collect())
            .collect();
    })
}

/// V13 bölge dokuları (ana, ikinci, yol, boşluk; `size`x`size` ARGB art arda) ve ait oldukları bölge.
/// Ortak dokularla aynı boyda olmalı; ışınlanınca yenisi gönderilir.
#[unsafe(no_mangle)]
pub extern "system" fn Java_com_zenvex_online_game_Native_setRegionTextures<'l>(
    env: EnvUnowned<'l>,
    _c: JClass<'l>,
    h: jlong,
    area: jint,
    size: jint,
    pixels: JIntArray<'l>,
) {
    call(env, |env| {
        let Some(g) = game(h) else { return };
        let size = size.max(1) as usize;
        if g.textures.size != size {
            return;
        }
        let len = pixels.len(env).unwrap_or(0);
        let mut all = vec![0i32; len];
        if pixels.get_region(env, 0, &mut all).is_err() {
            return;
        }
        let base = zenvex_core::world::ground::BASE_COUNT;
        let tex = std::sync::Arc::make_mut(&mut g.textures);
        tex.tex.truncate(base);
        let per = size * size;
        for c in all.chunks(per).take(4) {
            tex.tex.push(if c.len() == per {
                c.iter().map(|&p| p as u32).collect()
            } else {
                Vec::new()
            });
        }
        tex.area = if area >= 0 { Some(area as usize) } else { None };
    })
}

/// Gerçek saati verir ve gökyüzünü `out`a yazar (sıra: Sky::record). Zemin yeniden boyanmalıysa 1 döner.
#[unsafe(no_mangle)]
pub extern "system" fn Java_com_zenvex_online_game_Native_setClock<'l>(
    env: EnvUnowned<'l>,
    _c: JClass<'l>,
    h: jlong,
    utc: jdouble,
    x: jfloat,
    y: jfloat,
    out: JFloatArray<'l>,
) -> jint {
    call(env, |env| {
        let Some(g) = game(h) else { return 0 };
        let changed = g.set_clock(utc, x, y);
        let _ = out.set_region(env, 0, &g.sky.record());
        changed as jint
    })
}

/// Oyun içi sahnenin kamerası, karartması ve ışığı (`scene::RECORD` sayı)
#[unsafe(no_mangle)]
pub extern "system" fn Java_com_zenvex_online_game_Native_scene<'l>(
    env: EnvUnowned<'l>,
    _c: JClass<'l>,
    h: jlong,
    out: JFloatArray<'l>,
    hold: jint,
) {
    call(env, |env| {
        if let Some(g) = game(h) {
            g.scene_hold = hold != 0;
            let _ = out.set_region(env, 0, &g.scene_record());
        }
    })
}

/// Açılıştaki konuşmaların seçilen dildeki uzunlukları (`scene::voiced` sırasıyla)
#[unsafe(no_mangle)]
pub extern "system" fn Java_com_zenvex_online_game_Native_sceneVoices<'l>(
    env: EnvUnowned<'l>,
    _c: JClass<'l>,
    h: jlong,
    times: JFloatArray<'l>,
) {
    call(env, |env| {
        if let Some(g) = game(h) {
            let mut all = vec![0.0f32; zenvex_core::scene::voiced().len()];
            let count = times.len(env).unwrap_or(0).min(all.len());
            all.truncate(count);
            let _ = times.get_region(env, 0, &mut all);
            g.voices = all;
        }
    })
}

/// Balıkçılık kaydı (`fishing::RECORD` sayı) ve ardından [lake] gölünün balık gölgeleri (gölge başına x, y, açı, boy)
#[unsafe(no_mangle)]
pub extern "system" fn Java_com_zenvex_online_game_Native_fishing<'l>(
    env: EnvUnowned<'l>,
    _c: JClass<'l>,
    h: jlong,
    lake: jint,
    out: JFloatArray<'l>,
) {
    call(env, |env| {
        let Some(g) = game(h) else { return };
        let _ = out.set_region(env, 0, &g.fishing_record());
        if lake >= 0 {
            let mut buf = [0f32; zenvex_core::fishing::SHADOWS * 4];
            for (o, s) in buf
                .as_chunks_mut::<4>()
                .0
                .iter_mut()
                .zip(g.shadows(lake as usize))
            {
                *o = [s.0, s.1, s.2, s.3];
            }
            let _ = out.set_region(env, zenvex_core::fishing::RECORD as i32, &buf);
        }
    })
}

/// Gölün derinlik resmi (`w` x `hh`, saydamlık kanalında) ve dünya kutusu (4 sayı); böyle bir göl yoksa 0 döner.
#[unsafe(no_mangle)]
pub extern "system" fn Java_com_zenvex_online_game_Native_lake<'l>(
    env: EnvUnowned<'l>,
    _c: JClass<'l>,
    h: jlong,
    index: jint,
    w: jint,
    hh: jint,
    depth: JIntArray<'l>,
    bounds: JFloatArray<'l>,
) -> jint {
    call(env, |env| {
        let Some(g) = game(h) else { return 0 };
        let Some(b) = zenvex_core::world::World::water_box(index as usize) else {
            return 0;
        };
        let (w, hh) = (w.max(1) as usize, hh.max(1) as usize);
        let mut map = vec![0i32; w * hh];
        g.world.depth_map(index as usize, w, hh, &mut map);
        let _ = depth.set_region(env, 0, &map);
        let _ = bounds.set_region(env, 0, &[b.0, b.1, b.2, b.3]);
        1
    })
}

/// Su yüzeyi: RGBA resmi (yükseklik, iki eğim, köpük) ve dünyadaki kutusu (sol, üst, en, boy). Görünen su yoksa 0
#[unsafe(no_mangle)]
pub extern "system" fn Java_com_zenvex_online_game_Native_waves<'l>(
    env: EnvUnowned<'l>,
    _c: JClass<'l>,
    h: jlong,
    x: jfloat,
    y: jfloat,
    out: JByteBuffer<'l>,
    bounds: JFloatArray<'l>,
) -> jint {
    call(env, |env| {
        let size = zenvex_core::water::WIDE * zenvex_core::water::TALL * 4;
        let (Some(g), Ok(to), Ok(room)) = (
            game(h),
            env.get_direct_buffer_address(&out),
            env.get_direct_buffer_capacity(&out),
        ) else {
            return 0;
        };
        if to.is_null() || room < size {
            return 0;
        }
        // SAFETY: arabellek doğrudan bellektir, boyu yukarıda denetlendi ve çağrı süresince yaşar.
        let to = unsafe { std::slice::from_raw_parts_mut(to, size) };
        let Some(b) = g.waves(x, y, to) else { return 0 };
        let _ = bounds.set_region(env, 0, &b);
        1
    })
}

/// Suya vuran şey ([`zenvex_core::water::Water::hit`])
#[unsafe(no_mangle)]
pub extern "system" fn Java_com_zenvex_online_game_Native_splash<'l>(
    env: EnvUnowned<'l>,
    _c: JClass<'l>,
    h: jlong,
    x: jfloat,
    y: jfloat,
    r: jfloat,
    force: jfloat,
) {
    call(env, |_| {
        if let Some(g) = game(h) {
            g.water.hit(x, y, r, force);
        }
    })
}

#[unsafe(no_mangle)]
pub extern "system" fn Java_com_zenvex_online_game_Native_renderChunk<'l>(
    env: EnvUnowned<'l>,
    _c: JClass<'l>,
    h: jlong,
    x0: jfloat,
    y0: jfloat,
    size: jint,
    out: JIntArray<'l>,
) -> jint {
    call(env, |env| {
        let Some(g) = game(h) else { return 0 };
        if !g.textures.ready() {
            return 0;
        }
        let size = size.max(1) as usize;
        PIX_BUF.with(|b| {
            let mut buf = b.borrow_mut();
            buf.resize(size * size, 0);
            zenvex_core::ground::render_chunk(&g.world, &g.textures, x0, y0, size, &mut buf);
            // SAFETY: u32 ve i32 aynı boyut ve hizalamaya sahip.
            let ints: &[i32] =
                unsafe { std::slice::from_raw_parts(buf.as_ptr() as *const i32, buf.len()) };
            let _ = out.set_region(env, 0, ints);
            1
        })
    })
}

#[unsafe(no_mangle)]
pub extern "system" fn Java_com_zenvex_online_game_Native_minimap<'l>(
    env: EnvUnowned<'l>,
    _c: JClass<'l>,
    h: jlong,
    n: jint,
    out: JIntArray<'l>,
) {
    call(env, |env| {
        let Some(g) = game(h) else { return };
        let n = n.max(1) as usize;
        let mut buf = vec![0u32; n * n];
        zenvex_core::minimap(g, n, &mut buf);
        let ints: Vec<i32> = buf.iter().map(|&p| p as i32).collect();
        let _ = out.set_region(env, 0, &ints);
    })
}

/// Uzak oyuncular: REMOTE_STRIDE'lık kayıtlar.
#[unsafe(no_mangle)]
pub extern "system" fn Java_com_zenvex_online_game_Native_setRemotes<'l>(
    env: EnvUnowned<'l>,
    _c: JClass<'l>,
    h: jlong,
    data: JFloatArray<'l>,
    count: jint,
) {
    call(env, |env| {
        let Some(g) = game(h) else { return };
        let n = count.max(0) as usize;
        let mut v = vec![0.0f32; n * REMOTE_STRIDE];
        if n > 0 && data.get_region(env, 0, &mut v).is_err() {
            return;
        }
        g.remotes = v
            .chunks(REMOTE_STRIDE)
            .map(|r| Remote {
                x: r[0],
                y: r[1],
                dir: r[2] as u8 & 7,
                anim: r[3] as u8,
                anim_t: r[4],
                character: r[5] as u8,
                equip: [r[6], r[7], r[8]],
                vehicle: r[9],
            })
            .collect();
    })
}

/// Yerel oyuncu durumu (çevrimiçi yayın için), LOCAL_STRIDE uzunluğunda.
#[unsafe(no_mangle)]
pub extern "system" fn Java_com_zenvex_online_game_Native_localState<'l>(
    env: EnvUnowned<'l>,
    _c: JClass<'l>,
    h: jlong,
    out: JFloatArray<'l>,
) {
    call(env, |env| {
        let Some(g) = game(h) else { return };
        let p = &g.player;
        let eq = g.equip_codes();
        let veh = p.vehicle.map_or(-1.0, |i| g.vehicles[i].kind as f32);
        let (anim, clock) = g.anim_state();
        let rec: [f32; LOCAL_STRIDE] = [
            p.x,
            p.y,
            p.dir as f32,
            anim as f32,
            clock,
            g.progress.character as f32,
            eq[0],
            eq[1],
            eq[2],
            veh,
        ];
        let _ = out.set_region(env, 0, &rec);
    })
}

/// Ev sahibi: zombi anlık görüntüsü (net::NET_STRIDE kayıtlar); kayıt sayısı döner.
#[unsafe(no_mangle)]
pub extern "system" fn Java_com_zenvex_online_game_Native_netSnapshot<'l>(
    env: EnvUnowned<'l>,
    _c: JClass<'l>,
    h: jlong,
    out: JFloatArray<'l>,
) -> jint {
    call(env, |env| {
        let Some(g) = game(h) else { return 0 };
        let cap = out.len(env).unwrap_or(0);
        let mut buf = vec![0.0f32; cap];
        let n = g.net_snapshot(&mut buf);
        let _ = out.set_region(env, 0, &buf[..n * zenvex_core::net::NET_STRIDE]);
        n as jint
    })
}

/// İstemci: ev sahibinin görüntüsünü uygula.
#[unsafe(no_mangle)]
pub extern "system" fn Java_com_zenvex_online_game_Native_netApply<'l>(
    env: EnvUnowned<'l>,
    _c: JClass<'l>,
    h: jlong,
    data: JFloatArray<'l>,
    count: jint,
) {
    call(env, |env| {
        let Some(g) = game(h) else { return };
        let n = count.max(0) as usize * zenvex_core::net::NET_STRIDE;
        let mut v = vec![0.0f32; n];
        if n > 0 && data.get_region(env, 0, &mut v).is_err() {
            return;
        }
        g.net_apply(&v);
    })
}

/// Zeminin kopyası ([zenvex_core::ground::Land]): oyun kilidiyle alınır, sonra kilitsiz çizilir. Dokular hazır değilse 0.
#[unsafe(no_mangle)]
pub extern "system" fn Java_com_zenvex_online_game_Native_land<'l>(
    env: EnvUnowned<'l>,
    _c: JClass<'l>,
    h: jlong,
) -> jlong {
    call(env, |_| {
        game(h)
            .and_then(|g| zenvex_core::ground::Land::of(&g.world, &g.textures))
            .map_or(0, |l| Box::into_raw(Box::new(l)) as jlong)
    })
}

#[unsafe(no_mangle)]
pub extern "system" fn Java_com_zenvex_online_game_Native_landFree<'l>(
    env: EnvUnowned<'l>,
    _c: JClass<'l>,
    land: jlong,
) {
    call(env, |_| {
        if land != 0 {
            // SAFETY: tutamaç `land` ile oluşturuldu; onu alan iş parçacığı bir kez bırakır.
            drop(unsafe { Box::from_raw(land as *mut zenvex_core::ground::Land) });
        }
    })
}

/// Kopyadan zemin çizer: `w`x`hh`, piksel başına `step` dünya pikseli (1: oyun, büyüğü: harita)
#[unsafe(no_mangle)]
pub extern "system" fn Java_com_zenvex_online_game_Native_renderLand<'l>(
    env: EnvUnowned<'l>,
    _c: JClass<'l>,
    land: jlong,
    x0: jfloat,
    y0: jfloat,
    step: jfloat,
    w: jint,
    hh: jint,
    out: JIntArray<'l>,
) {
    call(env, |env| {
        // SAFETY: tutamaç `land` ile oluşturuldu ve yalnız onu alan iş parçacığı kullanır.
        let Some(land) = (unsafe { (land as *const zenvex_core::ground::Land).as_ref() }) else {
            return;
        };
        let (w, hh) = (w.max(1) as usize, hh.max(1) as usize);
        let mut buf = vec![0u32; w * hh];
        land.render(x0, y0, step.max(0.1), w, hh, &mut buf);
        // SAFETY: u32 ve i32 aynı boyut ve hizalamaya sahip.
        let ints: &[i32] =
            unsafe { std::slice::from_raw_parts(buf.as_ptr() as *const i32, buf.len()) };
        let _ = out.set_region(env, 0, ints);
    })
}

/// V15 gerçek harita: dikdörtgendeki sabit nesneler (kırılmamış) — kayıt başına [sprite, x, y, tür]; yazılan kayıt sayısı döner.
#[unsafe(no_mangle)]
pub extern "system" fn Java_com_zenvex_online_game_Native_regionStatics<'l>(
    env: EnvUnowned<'l>,
    _c: JClass<'l>,
    h: jlong,
    x0: jfloat,
    y0: jfloat,
    x1: jfloat,
    y1: jfloat,
    out: JFloatArray<'l>,
) -> jint {
    call(env, |env| {
        let Some(g) = game(h) else { return 0 };
        let cap = out.len(env).unwrap_or(0) / 4;
        let mut v: Vec<f32> = Vec::with_capacity(cap.min(g.world.statics.len()) * 4);
        for s in &g.world.statics {
            if v.len() / 4 >= cap {
                break;
            }
            if s.broken || s.x < x0 || s.x >= x1 || s.y < y0 || s.y >= y1 {
                continue;
            }
            v.extend_from_slice(&[s.sprite as f32, s.x, s.y, s.kind as u8 as f32]);
        }
        let _ = out.set_region(env, 0, &v);
        (v.len() / 4) as jint
    })
}

/// Ekran kartı çizicisini kurar; olmazsa 0 döner (nedeni Kotlin'e istisna olarak iletilir).
#[unsafe(no_mangle)]
pub extern "system" fn Java_com_zenvex_online_game_Native_painterCreate<'l>(
    env: EnvUnowned<'l>,
    _c: JClass<'l>,
) -> jlong {
    // SAFETY: Kotlin bu işlevi çizim bağlamının etkin olduğu iş parçacığından çağırır.
    call(env, |_| match unsafe { Renderer::new() } {
        Ok(r) => Box::into_raw(Box::new(r)) as jlong,
        Err(note) => panic!("çizici kurulamadı: {note}"),
    })
}

/// Çizicinin hazırlığından bir adım atar; hepsi bitince doğru döner (bitmeden kare çizilmez).
#[unsafe(no_mangle)]
pub extern "system" fn Java_com_zenvex_online_game_Native_painterPrepare<'l>(
    env: EnvUnowned<'l>,
    _c: JClass<'l>,
    h: jlong,
    raise: jint,
    glow: jint,
) -> jint {
    call(env, |_| {
        if h == 0 {
            return 0;
        }
        // SAFETY: tutamaç `painterCreate` ile oluşturuldu; yalnız çizim iş parçacığı kullanır ve bağlam etkindir.
        match unsafe { (*(h as *mut Renderer)).prepare(raise != 0, glow != 0) } {
            Ok(done) => done as jint,
            Err(note) => panic!("çizici hazırlanamadı: {note}"),
        }
    })
}

/// Bir kareyi çizer; üst 32 bit çizim çağrısı, alt 32 bit köşe sayısıdır.
#[unsafe(no_mangle)]
pub extern "system" fn Java_com_zenvex_online_game_Native_painterDraw<'l>(
    env: EnvUnowned<'l>,
    _c: JClass<'l>,
    h: jlong,
    data: JIntArray<'l>,
    count: jint,
    width: jint,
    height: jint,
    light_divide: jint,
    background: jint,
) -> jlong {
    thread_local! {
        static COMMANDS: RefCell<Vec<i32>> = const { RefCell::new(Vec::new()) };
    }
    call(env, |env| {
        if h == 0 {
            return 0;
        }
        // SAFETY: tutamaç `painterCreate` ile oluşturuldu; yalnız çizim iş parçacığı kullanır.
        let renderer = unsafe { &mut *(h as *mut Renderer) };
        COMMANDS.with_borrow_mut(|commands| {
            commands.resize(count.max(0) as usize, 0);
            if data.get_region(env, 0, commands).is_err() {
                return 0;
            }
            // SAFETY: çizim bağlamı bu iş parçacığında etkindir.
            unsafe { renderer.draw(commands, width, height, light_divide, background) };
            let c = renderer.counters;
            ((c.draws as jlong) << 32) | c.vertices as jlong
        })
    })
}

/// Çizim sayfasından yüzey yönü çıkarır; iki bellek de doğrudan (ByteBuffer.allocateDirect) olmalıdır.
#[unsafe(no_mangle)]
pub extern "system" fn Java_com_zenvex_online_game_Native_relief<'l>(
    env: EnvUnowned<'l>,
    _c: JClass<'l>,
    page: JByteBuffer<'l>,
    width: jint,
    height: jint,
    pieces: JIntArray<'l>,
    out: JByteBuffer<'l>,
) {
    call(env, |env| {
        let (w, h) = (width.max(0) as usize, height.max(0) as usize);
        let (Ok(from), Ok(to), Ok(count)) = (
            env.get_direct_buffer_address(&page),
            env.get_direct_buffer_address(&out),
            pieces.len(env),
        ) else {
            return;
        };
        let mut list = vec![0; count];
        if from.is_null() || to.is_null() || pieces.get_region(env, 0, &mut list).is_err() {
            return;
        }
        let pieces: Vec<Piece> = list
            .as_chunks::<5>()
            .0
            .iter()
            .map(|&[x, y, w, h, kind]| Piece {
                x: x.max(0) as usize,
                y: y.max(0) as usize,
                w: w.max(0) as usize,
                h: h.max(0) as usize,
                flat: kind & 1 != 0,
                glow: kind & 2 != 0,
            })
            .collect();
        // SAFETY: Kotlin iki belleği de bu ölçülerle ayırır (Painter.kt, Relief) ve çağrı bitene kadar bırakmaz.
        let (from, to) = unsafe {
            (
                std::slice::from_raw_parts(from, w * h * 4),
                std::slice::from_raw_parts_mut(to, (w / 2) * (h / 2) * 4),
            )
        };
        relief(from, w, h, &pieces, to);
    })
}

#[unsafe(no_mangle)]
pub extern "system" fn Java_com_zenvex_online_game_Native_painterDestroy<'l>(
    env: EnvUnowned<'l>,
    _c: JClass<'l>,
    h: jlong,
) {
    call(env, |_| {
        if h != 0 {
            // SAFETY: tutamaç bir kez bırakılır; ekran kartındaki kaynaklar bağlamla birlikte silinir.
            drop(unsafe { Box::from_raw(h as *mut Renderer) });
        }
    })
}
