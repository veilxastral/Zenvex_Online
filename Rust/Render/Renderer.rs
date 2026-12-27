use crate::graphics::*;
use crate::outline::{self, Point};
use std::collections::HashMap;
use std::ffi::{c_char, c_void};

// Komutlar (Kotlin tarafındaki Painter ile aynı sıra)
const MATRIX: i32 = 1;
const IMAGE: i32 = 2;
const SHAPE: i32 = 3;
const POLYGON: i32 = 4;
const STROKE: i32 = 5;
const CLIP: i32 = 6;
const LIGHT: i32 = 7;
const SCREEN: i32 = 8;
const NATURE: i32 = 9;
const WATER: i32 = 10;
const MIST: i32 = 11;
const FALL: i32 = 12;
/// NATURE komutundaki sayı adedi (Kotlin tarafındaki Painter.nature ile aynı sıra)
const NATURE_SIZE: usize = 41;
const NOISE_SIZE: usize = 64;

/// Tek seferde çizilebilecek köşe sayısı 16 bitle sınırlıdır; dolunca yeni bölüm açılır.
const SECTION: usize = 60_000;
/// Yeni parça, araya giren çizimlerle çakışmıyorsa en çok bu kadar geriye, aynı ayardaki çizime eklenir.
const LOOK_BACK: usize = 24;
const RAMP_WIDTH: usize = 64;
const RAMP_ROWS: usize = 256;
/// Eski ekran kartlarında parça işlemcisi 16 bit sayı kullanır; uzunluklar taşmasın diye küçültülür.
const SHRINK: f32 = 1.0 / 64.0;

const VERTEX: &str = "\
attribute vec2 position; attribute vec2 place; attribute vec2 blend; attribute vec4 color; attribute vec4 tint; attribute vec4 shape;
uniform vec4 screen;
varying vec2 vPlace; varying vec2 vBlend; varying vec4 vColor; varying vec4 vTint; varying vec4 vShape; varying vec4 vLift;
void main() {
  // renk ayarı: mavi kayması ile griye çekme tek sayıda taşınır (tam kısım ve kesir)
  float whole = floor(shape.w);
  vLift = vec4(blend, whole / 255.0 - 0.5, shape.w - whole);
  gl_Position = vec4(position * screen.xy + screen.zw, 0.0, 1.0);
  vPlace = place; vBlend = blend; vColor = color; vTint = tint; vShape = shape;
}";

const SPRITE: &str = "\
precision mediump float;
uniform sampler2D page;
varying vec2 vPlace; varying vec4 vColor; varying vec4 vTint;
void main() {
  vec4 c = texture2D(page, vPlace);
  gl_FragColor = vec4(mix(c.rgb, vTint.rgb * c.a, vTint.a), c.a) * vColor;
}";

/// Kaplamalı görsel: griye çekme, kanal çarpanı ve kayması (seyrek kullanılır, ayrı programdır)
const SKIN: &str = "\
precision mediump float;
uniform sampler2D page;
varying vec2 vPlace; varying vec4 vColor; varying vec4 vTint; varying vec4 vShape; varying vec4 vLift;
void main() {
  vec4 c = texture2D(page, vPlace);
  vec3 g = mix(c.rgb, vec3(dot(c.rgb, vec3(0.299, 0.587, 0.114))), vLift.w) * vShape.xyz + vLift.rgb * c.a;
  gl_FragColor = vec4(clamp(g, 0.0, c.a), c.a) * vColor;
}";

// vShape: yarı en, yarı boy, köşe yarıçapı (eksi: elips), yarı çizgi kalınlığı (0: dolu)
// vTint.x: geçiş şeridinin satırı, vTint.y: 0 düz renk, 1 düz geçiş, 2 yuvarlak geçiş, 3 resim
const FORM: &str = "\
#ifdef GL_FRAGMENT_PRECISION_HIGH
precision highp float;
#else
precision mediump float;
#endif
uniform sampler2D page; uniform sampler2D ramp;
varying vec2 vPlace; varying vec2 vBlend; varying vec4 vColor; varying vec4 vTint; varying vec4 vShape;
void main() {
  float d;
  if (vShape.z < 0.0) {
    vec2 p = vPlace / vShape.xy;
    float k = length(p);
    d = k * (k - 1.0) / max(length(p / vShape.xy), 0.001);
  } else {
    vec2 q = abs(vPlace) - vShape.xy + vShape.z;
    d = length(max(q, 0.0)) + min(max(q.x, q.y), 0.0) - vShape.z;
  }
  if (vShape.w > 0.0) d = abs(d) - vShape.w;
  vec4 c = vColor * clamp(0.5 - d * 64.0, 0.0, 1.0);
  float kind = floor(vTint.y * 255.0 + 0.5);
  if (kind > 2.5) {
    vec2 inside = step(vec2(0.0), vBlend) * step(vBlend, vec2(1.0));
    c *= texture2D(page, vBlend) * inside.x * inside.y;
  }
  else if (kind > 0.5) c *= texture2D(ramp, vec2(kind > 1.5 ? length(vBlend) : vBlend.x, vTint.x * 0.99609375 + 0.001953125));
  gl_FragColor = c;
}";

/// Mevsim boyalı görsel (Core/Nature.rs Look::paint ile aynı hesap)
// vShape: yeşilin ve karın gücü, ağacın kendi tonu, çiçek açma; vBlend: dünyaya bağlı gürültü yeri
const PLANT: &str = "\
precision mediump float;
uniform sampler2D page; uniform sampler2D noise; uniform vec3 leafA; uniform vec3 leafB; uniform vec3 bloom;
varying vec2 vPlace; varying vec2 vBlend; varying vec4 vColor; varying vec4 vShape;
void main() {
  vec4 c = texture2D(page, vPlace);
  float n = mix(texture2D(noise, vBlend).r, vShape.z, 0.6);
  float luma = dot(c.rgb, vec3(0.299, 0.587, 0.114));
  float leaf = clamp((c.g - max(c.r * 0.92, c.b)) * 9.0, 0.0, 1.0) * vShape.x;
  vec3 tone = mix(mix(leafA, leafB, n), bloom, vShape.w * smoothstep(0.35, 0.6, texture2D(noise, vBlend * 3.0).g));
  vec3 g = mix(c.rgb, tone * luma * 2.1, leaf);
  float cover = clamp((luma * 1.5 + n * 0.55 - 0.62 + vShape.y * 0.45) * 4.0, 0.0, 1.0) * vShape.y;
  vec3 snow = (vec3(0.80, 0.86, 0.95) + vec3(0.20, 0.14, 0.05) * luma) * min(0.62 + 0.55 * luma, 1.0);
  gl_FragColor = vec4(min(mix(g, snow * c.a, cover), c.a), c.a) * vColor;
}";

/// Göl yüzeyi: dalga, sığlık, kıyı köpüğü, gökyüzü ışıltısı, ay ve ateşlerin kırık yansıması, kışın buz.
// vPlace: derinlik resmindeki yer; vBlend: dünyaya bağlı yer (1 birim = 512 dünya pikseli)
const LAKE: &str = "\
#ifdef GL_FRAGMENT_PRECISION_HIGH
precision highp float;
#else
precision mediump float;
#endif
uniform sampler2D page; uniform sampler2D noise;
uniform vec4 clock; uniform vec3 shallow; uniform vec3 deep; uniform vec3 sky; uniform vec4 moon; uniform vec3 fire[4];
varying vec2 vPlace; varying vec2 vBlend; varying vec4 vColor;
void main() {
  float depth = texture2D(page, vPlace).a;
  vec2 p = floor(vBlend * 170.0) / 170.0;
  float t = clock.x;
  vec3 a = texture2D(noise, p * vec2(2.3, 5.1) + vec2(t * 0.021, t * 0.013)).rgb;
  vec3 b = texture2D(noise, p * vec2(3.7, 8.3) + vec2(-t * 0.018, t * 0.024)).rgb;
  float wave = a.r + b.g - 1.0;
  vec3 c = mix(shallow, deep, smoothstep(0.0, 0.75, depth + wave * 0.12));
  c += sky * (smoothstep(0.02, 0.40, wave) * 0.20 + step(0.24, wave) * 0.09);
  c += shallow * step(abs(a.r - b.r), 0.035) * (1.0 - depth) * 0.45;
  float lap = 0.07 + 0.035 * sin(t * 0.9 + a.b * 6.0);
  float foam = step(abs(depth + wave * 0.05 - lap), 0.018) + step(abs(depth + wave * 0.08 - lap * 2.6), 0.010) * 0.5;
  c = mix(c, vec3(0.92, 0.97, 1.0), clamp(foam, 0.0, 1.0) * 0.75);
  c += vec3(step(0.66, wave + a.b * 0.3)) * clock.z * smoothstep(0.1, 0.3, depth);
  vec2 m = p - moon.xy;
  // suda titreyen ay: satır satır kayan yuvarlak, üstünde üç sönük leke
  m.x += (texture2D(noise, vec2(0.37 + t * 0.03, p.y * 4.0)).r - 0.5) * 0.045;
  vec2 u1 = m / moon.z - vec2(-0.30, -0.25); vec2 u2 = m / moon.z - vec2(0.35, 0.10); vec2 u3 = m / moon.z - vec2(-0.05, 0.48);
  float face = 0.97 - 0.13 * (3.0 - smoothstep(0.24, 0.32, length(u1)) - smoothstep(0.17, 0.25, length(u2)) - smoothstep(0.13, 0.20, length(u3)));
  float disc = (1.0 - smoothstep(moon.z * 0.96, moon.z * 1.04, length(m * vec2(1.0, 1.12)))) * step(wave, 0.52);
  float path = exp(-m.x * m.x * 420.0) * (1.0 - smoothstep(0.0, 0.75, abs(m.y))) * step(abs(m.y) * 0.34 - 0.02, wave) * (1.0 - disc);
  c = mix(c, vec3(0.0), disc * moon.w) + vec3(0.94, 0.96, 0.92) * (disc * face + path * 0.6) * moon.w;
  for (int i = 0; i < 4; i++) {
    vec2 q = p - fire[i].xy;
    q.x += wave * 0.05;
    c += vec3(1.0, 0.55, 0.20) * fire[i].z * exp(-q.x * q.x * 700.0) * (1.0 - smoothstep(0.0, 0.55, abs(q.y - 0.12))) * step(-0.05, wave) * 0.8;
  }
  if (clock.y > 0.0) {
    vec3 u = texture2D(noise, p * 0.9).rgb;
    vec3 ice = mix(vec3(0.60, 0.76, 0.86), vec3(0.36, 0.56, 0.72), depth * 0.8 + u.b * 0.2);
    ice += step(abs(u.r - 0.5), 0.012) * 0.30 + step(abs(texture2D(noise, p * 2.2).g - 0.5), 0.02) * 0.14;
    ice = mix(ice, vec3(0.90, 0.95, 1.0), smoothstep(0.52, 0.60, u.g * 0.75 + texture2D(noise, p * 3.1).r * 0.25) * 0.9);
    ice += vec3(1.0, 0.97, 0.86) * (1.0 - smoothstep(0.0, moon.z * 2.4, length(p - moon.xy))) * moon.w * 0.35;
    c = mix(c, ice, clock.y);
  }
  gl_FragColor = vec4(min(c, 1.0), 1.0) * vColor;
}";

/// Dökülen su: iki hızda akan tel tel su, basamak köpüğü, düzensiz kenar; kışın donmuş perde.
// vPlace: parçanın içindeki yer (0-1); vBlend: dünya ölçüsünde yer (1 birim = 512 dünya pikseli); vShape.x: bütün düşüşteki derinlik
const CASCADE: &str = "\
#ifdef GL_FRAGMENT_PRECISION_HIGH
precision highp float;
#else
precision mediump float;
#endif
uniform sampler2D noise;
uniform vec4 clock; uniform vec3 shallow; uniform vec3 deep; uniform vec3 sky; uniform vec4 moon;
varying vec2 vPlace; varying vec2 vBlend; varying vec4 vColor; varying vec4 vShape;
void main() {
  vec2 p = floor(vBlend * 512.0) / 512.0;
  float t = clock.x * (1.0 - clock.y);
  float side = min(vPlace.x, 1.0 - vPlace.x);
  float edge = 0.02 + 0.07 * texture2D(noise, vec2(p.y * 2.7 - t * 0.35, vShape.x + step(0.5, vPlace.x) * 0.37)).r;
  float a = texture2D(noise, vec2(p.x * 9.0, p.y * 0.8 - t * 0.62)).r;
  float b = texture2D(noise, vec2(p.x * 21.0 + 0.3, p.y * 1.5 - t * 0.95)).g;
  float s = a * 0.62 + b * 0.38;
  float body = step(edge, side) * step(0.30 + 0.16 * smoothstep(0.14, 0.0, side), s);
  vec3 c = mix(deep * 1.15, shallow * 1.2, smoothstep(0.30, 0.56, s));
  c += sky * step(0.53, s) * 0.22;
  c = mix(c, vec3(0.90, 0.96, 1.0), step(0.60, s) * 0.8);
  float lip = texture2D(noise, vec2(p.x * 14.0 + t * 0.2, t * 0.5 + vShape.x)).b;
  float foam = step(vPlace.y, 0.05 + 0.05 * lip) + step(0.90 - 0.13 * lip, vPlace.y);
  c = mix(c, vec3(0.94, 0.98, 1.0), clamp(foam, 0.0, 1.0) * 0.85);
  body = max(body, step(edge, side) * clamp(foam, 0.0, 1.0));
  vec3 ice = mix(vec3(0.46, 0.66, 0.80), vec3(0.88, 0.95, 1.0), step(0.47, s) * 0.6 + step(0.56, s) * 0.4);
  c = mix(c, ice, clock.y);
  body = mix(body, step(edge, side) * step(vPlace.y, 0.80 + 0.35 * a), clock.y);
  c += vec3(0.30, 0.33, 0.40) * moon.w * step(0.56, s);
  float k = body * vColor.a;
  gl_FragColor = vec4(min(c, 1.0) * vColor.rgb * k, k);
}";

/// Bütün ekranı kaplayan ince örtü: sis, tipi, kum fırtınası
const VEIL: &str = "\
precision mediump float;
uniform sampler2D noise; uniform vec4 clock;
varying vec2 vPlace; varying vec2 vBlend; varying vec4 vColor;
void main() {
  float a = texture2D(noise, vPlace).r * 0.6 + texture2D(noise, vBlend).g * 0.4;
  gl_FragColor = vColor * smoothstep(0.30, 0.78, a);
}";

#[repr(C)]
#[derive(Clone, Copy)]
struct Vertex {
    position: [f32; 2],
    place: [f32; 2],
    blend: [f32; 2],
    color: [u8; 4],
    tint: [u8; 4],
    shape: [f32; 4],
}

#[derive(Clone, Copy, PartialEq)]
enum Kind {
    Sprite,
    Form,
    Skin,
    Plant,
    Lake,
    Veil,
    Cascade,
}
const KINDS: usize = 7;

#[derive(Clone, Copy, PartialEq)]
struct State {
    kind: Kind,
    texture: u32,
    smooth: bool,
    clip: Option<[i32; 4]>,
    light: bool,
    multiply: bool,
}

struct Batch {
    state: State,
    section: usize,
    bounds: [f32; 4],
    indices: Vec<u16>,
}

struct Program {
    id: u32,
    screen: i32,
    /// doğa sayılarının yerleri ([`NATURE_FIELDS`] sırasıyla; programda yoksa -1)
    nature: [i32; NATURE_FIELDS.len()],
}

/// Doğa sayıları: gölgelendiricideki ad, dizideki başlangıç, kaçlık ve kaç tane
const NATURE_FIELDS: [(&std::ffi::CStr, usize, usize, i32); 9] = [
    (c"clock", 3, 4, 1),
    (c"leafA", 7, 3, 1),
    (c"leafB", 10, 3, 1),
    (c"bloom", 13, 3, 1),
    (c"shallow", 16, 3, 1),
    (c"deep", 19, 3, 1),
    (c"sky", 22, 3, 1),
    (c"moon", 25, 4, 1),
    (c"fire", 29, 3, 4),
];

/// Bir karenin ölçüsü: çizim çağrısı, köşe ve boyanan alanın ekrana oranı (yüzde).
#[derive(Clone, Copy, Default)]
pub struct Counters {
    pub draws: u32,
    pub vertices: u32,
    pub cover: u32,
}

struct Ink {
    color: [u8; 4],
    kind: u8,
    row: u8,
    place: [f32; 4],
}

pub struct Renderer {
    /// [`Kind`] sırasıyla
    programs: [Program; KINDS],
    /// ekran → gürültü ölçeği ve kayması (3), sonra [`NATURE_FIELDS`]
    nature: [f32; NATURE_SIZE],
    noise: u32,
    vertex_buffer: u32,
    index_buffer: u32,
    ramp: u32,
    rows: HashMap<u64, (u8, u32)>,
    row_owner: Vec<u64>,
    next_row: usize,
    frame: u32,
    light: u32,
    light_frame: u32,
    light_size: [i32; 2],
    width: i32,
    height: i32,
    vertices: Vec<Vertex>,
    batches: Vec<Batch>,
    spare: Vec<Vec<u16>>,
    joined: Vec<u16>,
    matrix: [f32; 6],
    clip: Option<[i32; 4]>,
    to_light: bool,
    points: Vec<Point>,
    left: Vec<u16>,
    triangles: Vec<u16>,
    sides: Vec<[Point; 2]>,
    area: f32,
    pub counters: Counters,
}

/// Komut dizisini sırayla okur; dizi kısa kalırsa sıfır döner (bozuk komut uygulamayı kapatmaz).
struct Reader<'a> {
    data: &'a [i32],
    at: usize,
}

impl Reader<'_> {
    fn whole(&mut self) -> i32 {
        let v = self.data.get(self.at).copied().unwrap_or(0);
        self.at += 1;
        v
    }
    fn real(&mut self) -> f32 {
        f32::from_bits(self.whole() as u32)
    }
    fn four(&mut self) -> [f32; 4] {
        [self.real(), self.real(), self.real(), self.real()]
    }
}

/// ARGB rengi, saydamlıkla çarpılmış RGBA olur; toplamalı çizimde saydamlık sıfırlanır (aynı karışım ayarıyla ışık ekler).
fn color(argb: i32, add: bool) -> [u8; 4] {
    let [a, r, g, b] = (argb as u32).to_be_bytes();
    let k = |v: u8| ((v as u32 * a as u32 + 127) / 255) as u8;
    [k(r), k(g), k(b), if add { 0 } else { a }]
}

unsafe fn shader(kind: u32, text: &str) -> Result<u32, String> {
    let id = glCreateShader(kind);
    let (place, size) = (text.as_ptr() as *const c_char, text.len() as i32);
    glShaderSource(id, 1, &place, &size);
    glCompileShader(id);
    let mut done = 0;
    glGetShaderiv(id, COMPILE_STATUS, &mut done);
    if done != 0 {
        return Ok(id);
    }
    let mut note = [0u8; 512];
    let mut size = 0;
    glGetShaderInfoLog(id, 512, &mut size, note.as_mut_ptr() as *mut c_char);
    Err(String::from_utf8_lossy(&note[..size.clamp(0, 512) as usize]).into_owned())
}

unsafe fn program(fragment: &str) -> Result<Program, String> {
    let id = glCreateProgram();
    let (v, f) = (
        shader(VERTEX_SHADER, VERTEX)?,
        shader(FRAGMENT_SHADER, fragment)?,
    );
    glAttachShader(id, v);
    glAttachShader(id, f);
    let names = [c"position", c"place", c"blend", c"color", c"tint", c"shape"];
    for (i, name) in names.iter().enumerate() {
        glBindAttribLocation(id, i as u32, name.as_ptr());
    }
    glLinkProgram(id);
    glDeleteShader(v);
    glDeleteShader(f);
    let mut done = 0;
    glGetProgramiv(id, LINK_STATUS, &mut done);
    if done == 0 {
        return Err("gölgelendirici bağlanamadı".into());
    }
    glUseProgram(id);
    glUniform1i(glGetUniformLocation(id, c"page".as_ptr()), 0);
    glUniform1i(glGetUniformLocation(id, c"ramp".as_ptr()), 1);
    glUniform1i(glGetUniformLocation(id, c"noise".as_ptr()), 2);
    Ok(Program {
        id,
        screen: glGetUniformLocation(id, c"screen".as_ptr()),
        nature: NATURE_FIELDS.map(|(name, ..)| glGetUniformLocation(id, name.as_ptr())),
    })
}

/// Kenarları birleşen gürültü: her kanal ayrı desendir, değerler 0-255 arasına yayılır.
fn noise_picture() -> Vec<u8> {
    let n = NOISE_SIZE;
    let value = |x: usize, y: usize, step: usize, seed: u32| {
        let cells = n / step;
        let corner = |cx: usize, cy: usize| {
            let mut h = ((cx % cells) as u32).wrapping_mul(0x9E37_79B1)
                ^ ((cy % cells) as u32).wrapping_mul(0x85EB_CA77)
                ^ seed.wrapping_mul(0xC2B2_AE3D);
            h = (h ^ (h >> 15)).wrapping_mul(0x2C1B_3C6D);
            h = (h ^ (h >> 12)).wrapping_mul(0x297A_2D39);
            ((h ^ (h >> 15)) & 0xFFFF) as f32 / 65_535.0
        };
        let (cx, cy) = (x / step, y / step);
        let ease = |v: usize| {
            let t = (v % step) as f32 / step as f32;
            t * t * (3.0 - 2.0 * t)
        };
        let (u, v) = (ease(x), ease(y));
        let top = corner(cx, cy) * (1.0 - u) + corner(cx + 1, cy) * u;
        let low = corner(cx, cy + 1) * (1.0 - u) + corner(cx + 1, cy + 1) * u;
        top * (1.0 - v) + low * v
    };
    let mut out = vec![255u8; n * n * 4];
    for channel in 0..3 {
        let field: Vec<f32> = (0..n * n)
            .map(|i| {
                let (x, y, s) = (i % n, i / n, channel as u32 * 7);
                value(x, y, 16, s + 1) * 0.5
                    + value(x, y, 8, s + 2) * 0.3
                    + value(x, y, 4, s + 3) * 0.2
            })
            .collect();
        let (low, high) = field
            .iter()
            .fold((f32::MAX, f32::MIN), |(l, h), &v| (l.min(v), h.max(v)));
        for (i, v) in field.iter().enumerate() {
            out[i * 4 + channel] = ((v - low) / (high - low).max(1e-4) * 255.0) as u8;
        }
    }
    out
}

unsafe fn texture(width: i32, height: i32, filter: i32) -> u32 {
    let mut id = 0;
    glGenTextures(1, &mut id);
    glBindTexture(TEXTURE_2D, id);
    glTexImage2D(
        TEXTURE_2D,
        0,
        RGBA as i32,
        width,
        height,
        0,
        RGBA,
        UNSIGNED_BYTE,
        std::ptr::null(),
    );
    for (name, value) in [
        (MIN_FILTER, filter),
        (MAG_FILTER, filter),
        (WRAP_S, CLAMP),
        (WRAP_T, CLAMP),
    ] {
        glTexParameteri(TEXTURE_2D, name, value);
    }
    id
}

impl Renderer {
    /// # Safety
    /// Çizim bağlamı bu iş parçacığında etkin olmalıdır; bütün öteki çağrılar da aynı iş parçacığından yapılır.
    pub unsafe fn new() -> Result<Self, String> {
        let programs = [
            program(SPRITE)?,
            program(FORM)?,
            program(SKIN)?,
            program(PLANT)?,
            program(LAKE)?,
            program(VEIL)?,
            program(CASCADE)?,
        ];
        let mut buffers = [0u32; 2];
        glGenBuffers(2, buffers.as_mut_ptr());
        glActiveTexture(TEXTURE_0 + 1);
        let ramp = texture(RAMP_WIDTH as i32, RAMP_ROWS as i32, LINEAR);
        glActiveTexture(TEXTURE_0 + 2);
        let size = NOISE_SIZE as i32;
        let noise = texture(size, size, LINEAR);
        glTexSubImage2D(
            TEXTURE_2D,
            0,
            0,
            0,
            size,
            size,
            RGBA,
            UNSIGNED_BYTE,
            noise_picture().as_ptr() as *const c_void,
        );
        glTexParameteri(TEXTURE_2D, WRAP_S, REPEAT);
        glTexParameteri(TEXTURE_2D, WRAP_T, REPEAT);
        glActiveTexture(TEXTURE_0);
        let mut light_frame = 0;
        glGenFramebuffers(1, &mut light_frame);
        Ok(Self {
            programs,
            nature: [0.0; NATURE_SIZE],
            noise,
            vertex_buffer: buffers[0],
            index_buffer: buffers[1],
            ramp,
            rows: HashMap::new(),
            row_owner: vec![0; RAMP_ROWS],
            next_row: 0,
            frame: 0,
            light: 0,
            light_frame,
            light_size: [0; 2],
            width: 1,
            height: 1,
            vertices: Vec::with_capacity(16_384),
            batches: Vec::with_capacity(128),
            spare: Vec::new(),
            joined: Vec::with_capacity(32_768),
            matrix: [1.0, 0.0, 0.0, 1.0, 0.0, 0.0],
            clip: None,
            to_light: false,
            points: Vec::new(),
            left: Vec::new(),
            triangles: Vec::new(),
            sides: Vec::new(),
            area: 0.0,
            counters: Counters::default(),
        })
    }

    /// Bir kareyi çizer.
    ///
    /// # Safety
    /// [`Renderer::new`] ile aynı koşul.
    pub unsafe fn draw(
        &mut self,
        commands: &[i32],
        width: i32,
        height: i32,
        light_divide: i32,
        background: i32,
    ) {
        (self.width, self.height) = (width.max(1), height.max(1));
        self.frame += 1;
        self.vertices.clear();
        for b in self.batches.drain(..) {
            self.spare.push(b.indices);
        }
        self.matrix = [1.0, 0.0, 0.0, 1.0, 0.0, 0.0];
        self.clip = None;
        self.to_light = false;
        self.area = 0.0;
        self.prepare_light(light_divide.max(1));
        let light = self.read(commands);
        self.send(background, light);
    }

    unsafe fn prepare_light(&mut self, divide: i32) {
        let size = [(self.width / divide).max(1), (self.height / divide).max(1)];
        if self.light != 0 && size == self.light_size {
            return;
        }
        if self.light != 0 {
            glDeleteTextures(1, &self.light);
        }
        glActiveTexture(TEXTURE_0);
        self.light = texture(size[0], size[1], LINEAR);
        self.light_size = size;
        glBindFramebuffer(FRAMEBUFFER, self.light_frame);
        glFramebufferTexture2D(FRAMEBUFFER, COLOR_ATTACHMENT, TEXTURE_2D, self.light, 0);
        glBindFramebuffer(FRAMEBUFFER, 0);
    }

    /// Komutları köşelere çevirir; ışık katmanı kullanıldıysa taban rengini döndürür.
    unsafe fn read(&mut self, commands: &[i32]) -> Option<i32> {
        let mut r = Reader {
            data: commands,
            at: 0,
        };
        let mut light = None;
        while r.at < commands.len() {
            match r.whole() {
                MATRIX => {
                    for v in &mut self.matrix {
                        *v = r.real();
                    }
                }
                IMAGE => self.image(&mut r),
                SHAPE => self.shape(&mut r),
                POLYGON => self.polygon(&mut r),
                STROKE => self.stroke(&mut r),
                CLIP => {
                    let [a, b, c, d] = r.four();
                    self.clip = (c > a && d > b).then(|| {
                        let (x, y) = (a.max(0.0) as i32, (self.height as f32 - d).max(0.0) as i32);
                        [
                            x,
                            y,
                            (c - a.max(0.0)).ceil() as i32,
                            (d - b.max(0.0)).ceil() as i32,
                        ]
                    });
                }
                LIGHT => {
                    light = Some(r.whole());
                    self.to_light = true;
                }
                SCREEN => {
                    self.to_light = false;
                    self.multiply_light();
                }
                NATURE => {
                    for v in &mut self.nature {
                        *v = r.real();
                    }
                }
                WATER => self.water(&mut r),
                MIST => self.mist(&mut r),
                FALL => self.fall(&mut r),
                _ => break, // tanınmayan komut: kalan okunmaz
            }
        }
        light
    }

    fn at(&self, x: f32, y: f32) -> Point {
        let m = &self.matrix;
        [m[0] * x + m[2] * y + m[4], m[1] * x + m[3] * y + m[5]]
    }

    fn scale(&self) -> f32 {
        let m = &self.matrix;
        (m[0] * m[3] - m[1] * m[2]).abs().sqrt().max(1e-4)
    }

    /// Köşeleri ekler. Aynı ayardaki önceki çizimle arasında bu alana değen başka çizim yoksa ona katılır.
    fn add(&mut self, state: State, corners: &[Vertex], triangles: &[u16]) {
        let mut bounds = [f32::MAX, f32::MAX, f32::MIN, f32::MIN];
        for v in corners {
            bounds[0] = bounds[0].min(v.position[0]);
            bounds[1] = bounds[1].min(v.position[1]);
            bounds[2] = bounds[2].max(v.position[0]);
            bounds[3] = bounds[3].max(v.position[1]);
        }
        let (w, h) = (self.width as f32, self.height as f32);
        if bounds[2] < 0.0 || bounds[3] < 0.0 || bounds[0] > w || bounds[1] > h {
            return;
        }
        if !state.light {
            self.area +=
                (bounds[2].min(w) - bounds[0].max(0.0)) * (bounds[3].min(h) - bounds[1].max(0.0));
        }
        let mut section = self.batches.last().map_or(0, |b| b.section);
        if self.vertices.len() + corners.len() > section + SECTION {
            section = self.vertices.len();
        }
        let base = (self.vertices.len() - section) as u16;
        self.vertices.extend_from_slice(corners);
        let mut target = None;
        for (i, b) in self.batches.iter().enumerate().rev().take(LOOK_BACK) {
            if b.state == state && b.section == section {
                target = Some(i);
                break;
            }
            let apart = b.bounds[2] <= bounds[0]
                || b.bounds[0] >= bounds[2]
                || b.bounds[3] <= bounds[1]
                || b.bounds[1] >= bounds[3];
            if !apart || b.state.multiply || b.state.light != state.light {
                break;
            }
        }
        let i = target.unwrap_or_else(|| {
            let mut indices = self.spare.pop().unwrap_or_default();
            indices.clear();
            self.batches.push(Batch {
                state,
                section,
                bounds,
                indices,
            });
            self.batches.len() - 1
        });
        let b = &mut self.batches[i];
        b.bounds = [
            b.bounds[0].min(bounds[0]),
            b.bounds[1].min(bounds[1]),
            b.bounds[2].max(bounds[2]),
            b.bounds[3].max(bounds[3]),
        ];
        b.indices.extend(triangles.iter().map(|t| base + t));
    }

    fn state(&self, kind: Kind, texture: u32, smooth: bool) -> State {
        State {
            kind,
            texture,
            smooth,
            clip: self.clip,
            light: self.to_light,
            multiply: false,
        }
    }

    /// doku, ayar (1 yumuşak, 2 toplamalı), kaynak (0-1 arası), hedef, renk çarpanı, boya (saydamlığı: gücü), eğim
    fn image(&mut self, r: &mut Reader) {
        let (texture, flags) = (r.whole() as u32, r.whole());
        let (s, d) = (r.four(), r.four());
        let c = color(r.whole(), flags & 2 != 0);
        let [ta, tr, tg, tb] = (r.whole() as u32).to_be_bytes();
        let lean = r.real(); // üst kenarın yana kayması (rüzgâr, yatan gölge)
                             // renk ayarı: kırmızı, yeşil, mavi çarpanı; griye çekme; kırmızı, yeşil, mavi kayması
        let (mut kind, mut shift, mut form) = (Kind::Sprite, [0.0; 2], [0.0; 4]);
        if flags & 4 != 0 {
            let (gain, gray, lift) = (
                [r.real(), r.real(), r.real()],
                r.real(),
                [r.real(), r.real(), r.real()],
            );
            kind = Kind::Skin;
            shift = [lift[0], lift[1]];
            form = [
                gain[0],
                gain[1],
                gain[2],
                ((lift[2] + 0.5) * 255.0).round() + gray.clamp(0.0, 0.99),
            ];
        }
        let plant = flags & 8 != 0;
        if plant {
            kind = Kind::Plant;
            form = r.four();
        }
        let v = |p: Point, u: f32, w: f32| Vertex {
            position: p,
            place: [u, w],
            blend: if plant { self.noise_at(p) } else { shift },
            color: c,
            tint: [tr, tg, tb, ta],
            shape: form,
        };
        let corners = [
            v(self.at(d[0] + lean, d[1]), s[0], s[1]),
            v(self.at(d[2] + lean, d[1]), s[2], s[1]),
            v(self.at(d[2], d[3]), s[2], s[3]),
            v(self.at(d[0], d[3]), s[0], s[3]),
        ];
        self.add(
            self.state(kind, texture, flags & 1 != 0),
            &corners,
            &[0, 1, 2, 0, 2, 3],
        );
    }

    /// derinlik resmi, ekrandaki kutu, resimdeki kutu
    fn water(&mut self, r: &mut Reader) {
        let (texture, d, s) = (r.whole() as u32, r.four(), r.four());
        let v = |x: usize, y: usize| {
            let position = self.at(d[x], d[y]);
            Vertex {
                position,
                place: [s[x], s[y]],
                blend: self.noise_at(position),
                color: [255; 4],
                tint: [0; 4],
                shape: [0.0; 4],
            }
        };
        let corners = [v(0, 1), v(2, 1), v(2, 3), v(0, 3)];
        self.add(
            self.state(Kind::Lake, texture, true),
            &corners,
            &[0, 1, 2, 0, 2, 3],
        );
    }

    /// ekran kutusu, dünya ölçüsünde boyu (en, boy), bütün düşüşteki sırası
    fn fall(&mut self, r: &mut Reader) {
        let (d, w, h, order) = (r.four(), r.real(), r.real(), r.real());
        let v = |x: usize, y: usize| Vertex {
            position: self.at(d[x], d[y]),
            place: [(x / 2) as f32, (y / 2) as f32],
            blend: [
                (x / 2) as f32 * w / 512.0,
                ((y / 2) as f32 + order) * h / 512.0,
            ],
            color: [255; 4],
            tint: [0; 4],
            shape: [order, 0.0, 0.0, 0.0],
        };
        let corners = [v(0, 1), v(2, 1), v(2, 3), v(0, 3)];
        self.add(
            self.state(Kind::Cascade, 0, true),
            &corners,
            &[0, 1, 2, 0, 2, 3],
        );
    }

    /// renk, iki katmanın ölçeği ve kayması (x, y)
    fn mist(&mut self, r: &mut Reader) {
        let c = color(r.whole(), false);
        let (k, first, second) = (r.real(), [r.real(), r.real()], [r.real(), r.real()]);
        let (w, h) = (self.width as f32, self.height as f32);
        let v = |x: f32, y: f32| {
            let u = [x * w / h * k, y * k];
            Vertex {
                position: [x * w, y * h],
                place: [u[0] + first[0], u[1] + first[1]],
                blend: [u[0] * 2.1 + second[0], u[1] * 2.1 + second[1]],
                color: c,
                tint: [0; 4],
                shape: [0.0; 4],
            }
        };
        let corners = [v(0.0, 0.0), v(1.0, 0.0), v(1.0, 1.0), v(0.0, 1.0)];
        self.add(
            self.state(Kind::Veil, 0, true),
            &corners,
            &[0, 1, 2, 0, 2, 3],
        );
    }

    /// Ekrandaki noktanın dünyaya bağlı gürültüdeki yeri
    fn noise_at(&self, p: Point) -> [f32; 2] {
        let n = &self.nature;
        [p[0] * n[0] + n[1], p[1] * n[0] + n[2]]
    }

    /// renk, ayar (1 toplamalı), geçiş türü; geçiş varsa yeri ve renkleri. Resim geçişinde doku numarası gelir.
    unsafe fn ink(&mut self, r: &mut Reader) -> (Ink, u32) {
        let (argb, flags, kind) = (r.whole(), r.whole(), r.whole());
        let mut ink = Ink {
            color: color(argb, flags & 1 != 0),
            kind: kind as u8,
            row: 0,
            place: [0.0; 4],
        };
        let mut texture = 0;
        if kind > 0 {
            ink.place = r.four();
        }
        if kind == 3 {
            texture = r.whole() as u32;
        } else if kind > 0 {
            let count = r.whole().clamp(0, 8) as usize;
            let mut stops = [(0.0f32, 0i32); 8];
            let mut key = 0xcbf2_9ce4_8422_2325u64;
            for s in stops.iter_mut().take(count) {
                *s = (r.real(), r.whole());
                for v in [s.0.to_bits(), s.1 as u32] {
                    key = (key ^ v as u64).wrapping_mul(0x0100_0000_01b3);
                }
            }
            ink.row = self.ramp_row(key, &stops[..count]);
        }
        (ink, texture)
    }

    /// Renk geçişinin şeritteki satırı; yeni geçiş en eski satırın yerine yazılır.
    unsafe fn ramp_row(&mut self, key: u64, stops: &[(f32, i32)]) -> u8 {
        if let Some((row, used)) = self.rows.get_mut(&key) {
            *used = self.frame;
            return *row;
        }
        let mut row = self.next_row;
        for _ in 0..RAMP_ROWS {
            let owner = self.row_owner[row];
            if self
                .rows
                .get(&owner)
                .is_none_or(|(_, used)| *used != self.frame)
            {
                break;
            }
            row = (row + 1) % RAMP_ROWS;
        }
        self.next_row = (row + 1) % RAMP_ROWS;
        self.rows.remove(&self.row_owner[row]);
        self.row_owner[row] = key;
        self.rows.insert(key, (row as u8, self.frame));
        let mut line = [0u8; RAMP_WIDTH * 4];
        for (i, out) in line.as_chunks_mut::<4>().0.iter_mut().enumerate() {
            let t = i as f32 / (RAMP_WIDTH - 1) as f32;
            let next = stops
                .iter()
                .position(|s| s.0 >= t)
                .unwrap_or(stops.len().saturating_sub(1));
            let (a, b) = (stops[next.saturating_sub(1)], stops[next]);
            let k = if b.0 > a.0 {
                ((t - a.0) / (b.0 - a.0)).clamp(0.0, 1.0)
            } else {
                1.0
            };
            let (x, y) = (color(a.1, false), color(b.1, false));
            for c in 0..4 {
                out[c] = (x[c] as f32 + (y[c] as f32 - x[c] as f32) * k + 0.5) as u8;
            }
        }
        glActiveTexture(TEXTURE_0 + 1);
        glBindTexture(TEXTURE_2D, self.ramp);
        glTexSubImage2D(
            TEXTURE_2D,
            0,
            0,
            row as i32,
            RAMP_WIDTH as i32,
            1,
            RGBA,
            UNSIGNED_BYTE,
            line.as_ptr() as *const c_void,
        );
        glActiveTexture(TEXTURE_0);
        row as u8
    }

    fn blend_at(ink: &Ink, x: f32, y: f32) -> [f32; 2] {
        let p = &ink.place;
        match ink.kind {
            1 => {
                let (dx, dy) = (p[2] - p[0], p[3] - p[1]);
                [
                    ((x - p[0]) * dx + (y - p[1]) * dy) / (dx * dx + dy * dy).max(1e-6),
                    0.0,
                ]
            }
            2 => [(x - p[0]) / p[2].max(1e-4), (y - p[1]) / p[2].max(1e-4)],
            3 => [
                (x - p[0]) / (p[2] - p[0]).max(1e-4),
                (y - p[1]) / (p[3] - p[1]).max(1e-4),
            ],
            _ => [0.0; 2],
        }
    }

    /// köşe yarıçapı (eksi: elips), çizgi kalınlığı (0: dolu), kutu, boya
    unsafe fn shape(&mut self, r: &mut Reader) {
        let (radius, stroke, b) = (r.real(), r.real(), r.four());
        let (ink, texture) = self.ink(r);
        let k = self.scale();
        let (hw, hh) = ((b[2] - b[0]) * 0.5, (b[3] - b[1]) * 0.5);
        let (cx, cy) = (b[0] + hw, b[1] + hh);
        let pad = stroke * 0.5 + 1.0 / k;
        let u = k * SHRINK;
        let form = [
            (hw * u).max(1e-3),
            (hh * u).max(1e-3),
            if radius < 0.0 {
                -1.0
            } else {
                radius.min(hw).min(hh) * u
            },
            stroke * 0.5 * u,
        ];
        let corner = |sx: f32, sy: f32| {
            let (dx, dy) = ((hw + pad) * sx, (hh + pad) * sy);
            Vertex {
                position: self.at(cx + dx, cy + dy),
                place: [dx * u, dy * u],
                blend: Self::blend_at(&ink, cx + dx, cy + dy),
                color: ink.color,
                tint: [ink.row, ink.kind, 0, 0],
                shape: form,
            }
        };
        let corners = [
            corner(-1.0, -1.0),
            corner(1.0, -1.0),
            corner(1.0, 1.0),
            corner(-1.0, 1.0),
        ];
        self.add(
            self.state(Kind::Form, texture, true),
            &corners,
            &[0, 1, 2, 0, 2, 3],
        );
    }

    fn read_points(&mut self, r: &mut Reader) {
        let count = r.whole().clamp(0, 4096);
        self.points.clear();
        for _ in 0..count {
            let p = [r.real(), r.real()];
            self.points.push(p);
        }
    }

    /// Dolu köşe: biçim hesabı her yerde içeride kalır.
    fn solid(&self, ink: &Ink, p: Point) -> Vertex {
        Vertex {
            position: self.at(p[0], p[1]),
            place: [0.0; 2],
            blend: Self::blend_at(ink, p[0], p[1]),
            color: ink.color,
            tint: [ink.row, ink.kind, 0, 0],
            shape: [1.0, 1.0, 0.0, 0.0],
        }
    }

    unsafe fn polygon(&mut self, r: &mut Reader) {
        let (ink, texture) = self.ink(r);
        self.read_points(r);
        let mut triangles = std::mem::take(&mut self.triangles);
        outline::fill(&self.points, &mut self.left, &mut triangles);
        let corners: Vec<Vertex> = self.points.iter().map(|&p| self.solid(&ink, p)).collect();
        if !triangles.is_empty() {
            self.add(self.state(Kind::Form, texture, true), &corners, &triangles);
        }
        self.triangles = triangles;
    }

    /// kalınlık, kapalı mı, boya, noktalar. Kenar yumuşatması çizginin enine biçim hesabıyla yapılır.
    unsafe fn stroke(&mut self, r: &mut Reader) {
        let (width, closed) = (r.real(), r.whole() != 0);
        let (ink, texture) = self.ink(r);
        self.read_points(r);
        if self.points.len() < 2 {
            return;
        }
        let k = self.scale();
        let half = width * 0.5 + 1.0 / k;
        outline::strip(&self.points, half, closed, &mut self.sides);
        let u = k * SHRINK;
        let form = [1.0, width * 0.5 * u, 0.0, 0.0];
        let mut corners = Vec::with_capacity(self.sides.len() * 2);
        for side in &self.sides {
            for (p, y) in side.iter().zip([-half * u, half * u]) {
                corners.push(Vertex {
                    place: [0.0, y],
                    shape: form,
                    ..self.solid(&ink, *p)
                });
            }
        }
        let count = self.sides.len() as u16;
        let mut triangles = std::mem::take(&mut self.triangles);
        triangles.clear();
        for i in 0..(if closed { count } else { count - 1 }) {
            let (a, b) = (i * 2, (i + 1) % count * 2);
            triangles.extend([a, a + 1, b + 1, a, b + 1, b]);
        }
        self.add(self.state(Kind::Form, texture, true), &corners, &triangles);
        self.triangles = triangles;
    }

    fn multiply_light(&mut self) {
        let (w, h) = (self.width as f32, self.height as f32);
        let v = |x: f32, y: f32| Vertex {
            position: [x * w, y * h],
            place: [x, 1.0 - y],
            blend: [0.0; 2],
            color: [255; 4],
            tint: [0; 4],
            shape: [0.0; 4],
        };
        let corners = [v(0.0, 0.0), v(1.0, 0.0), v(1.0, 1.0), v(0.0, 1.0)];
        let state = State {
            multiply: true,
            ..self.state(Kind::Sprite, self.light, true)
        };
        self.add(state, &corners, &[0, 1, 2, 0, 2, 3]);
    }

    /// Bütün köşeleri tek seferde gönderir ve çizimleri sırayla yapar. Işık katmanı önce, kendi yüzeyine çizilir.
    unsafe fn send(&mut self, background: i32, light: Option<i32>) {
        self.joined.clear();
        for b in &self.batches {
            self.joined.extend_from_slice(&b.indices);
        }
        glBindBuffer(ARRAY_BUFFER, self.vertex_buffer);
        let stride = std::mem::size_of::<Vertex>();
        glBufferData(
            ARRAY_BUFFER,
            (self.vertices.len() * stride) as isize,
            self.vertices.as_ptr() as *const c_void,
            STREAM_DRAW,
        );
        glBindBuffer(INDEX_BUFFER, self.index_buffer);
        glBufferData(
            INDEX_BUFFER,
            (self.joined.len() * 2) as isize,
            self.joined.as_ptr() as *const c_void,
            STREAM_DRAW,
        );
        for i in 0..6 {
            glEnableVertexAttribArray(i);
        }
        glActiveTexture(TEXTURE_0 + 2);
        glBindTexture(TEXTURE_2D, self.noise);
        glActiveTexture(TEXTURE_0 + 1);
        glBindTexture(TEXTURE_2D, self.ramp);
        glActiveTexture(TEXTURE_0);
        glDisable(SCISSOR_TEST);
        glEnable(BLEND);
        if let Some(base) = light {
            self.pass(
                true,
                base,
                [self.light_size[0], self.light_size[1]],
                self.light_frame,
            );
        }
        self.pass(false, background, [self.width, self.height], 0);
        self.counters = Counters {
            draws: self.batches.len() as u32,
            vertices: self.vertices.len() as u32,
            cover: (self.area * 100.0 / (self.width as f32 * self.height as f32)) as u32,
        };
    }

    unsafe fn pass(&self, light: bool, base: i32, size: [i32; 2], surface: u32) {
        glBindFramebuffer(FRAMEBUFFER, surface);
        glViewport(0, 0, size[0], size[1]);
        let [_, r, g, b] = (base as u32).to_be_bytes().map(|v| v as f32 / 255.0);
        glClearColor(r, g, b, 1.0);
        glClear(COLOR_BIT);
        // ışık yüzeyi ters durur (çarpılırken düzelir); ekranda y aşağı doğru artar
        let (sx, sy) = (2.0 / self.width as f32, -2.0 / self.height as f32);
        for p in &self.programs {
            glUseProgram(p.id);
            glUniform4f(p.screen, sx, sy, -1.0, 1.0);
            for (&place, (_, start, size, count)) in p.nature.iter().zip(NATURE_FIELDS) {
                let data = self.nature[start..].as_ptr();
                match (place, size) {
                    (-1, _) => {}
                    (_, 3) => glUniform3fv(place, count, data),
                    _ => glUniform4fv(place, count, data),
                }
            }
        }
        let mut last: Option<State> = None;
        let mut section = usize::MAX;
        let mut first = 0usize;
        for b in &self.batches {
            let start = first;
            first += b.indices.len();
            if b.state.light != light {
                continue;
            }
            if b.section != section {
                section = b.section;
                self.layout(section);
            }
            let s = b.state;
            if last.is_none_or(|l| l.kind != s.kind) {
                glUseProgram(self.programs[s.kind as usize].id);
            }
            if s.texture != 0 && last.is_none_or(|l| l.texture != s.texture || l.smooth != s.smooth)
            {
                glBindTexture(TEXTURE_2D, s.texture);
                let filter = if s.smooth { LINEAR } else { NEAREST };
                glTexParameteri(TEXTURE_2D, MIN_FILTER, filter);
                glTexParameteri(TEXTURE_2D, MAG_FILTER, filter);
            }
            if last.is_none_or(|l| l.multiply != s.multiply) {
                if s.multiply {
                    glBlendFunc(ZERO, SRC_COLOR);
                } else {
                    glBlendFunc(ONE, ONE_MINUS_SRC_ALPHA);
                }
            }
            if last.is_none_or(|l| l.clip != s.clip) {
                match s.clip {
                    Some([x, y, w, h]) if !light => {
                        glEnable(SCISSOR_TEST);
                        glScissor(x, y, w.max(0), h.max(0));
                    }
                    _ => glDisable(SCISSOR_TEST),
                }
            }
            last = Some(s);
            glDrawElements(
                TRIANGLES,
                b.indices.len() as i32,
                UNSIGNED_SHORT,
                (start * 2) as *const c_void,
            );
        }
        glDisable(SCISSOR_TEST);
    }

    unsafe fn layout(&self, section: usize) {
        let stride = std::mem::size_of::<Vertex>();
        let base = section * stride;
        for (i, (size, kind, normal, offset)) in [
            (2, FLOAT, 0, 0),
            (2, FLOAT, 0, 8),
            (2, FLOAT, 0, 16),
            (4, UNSIGNED_BYTE, 1, 24),
            (4, UNSIGNED_BYTE, 1, 28),
            (4, FLOAT, 0, 32),
        ]
        .into_iter()
        .enumerate()
        {
            glVertexAttribPointer(
                i as u32,
                size,
                kind,
                normal,
                stride as i32,
                (base + offset) as *const c_void,
            );
        }
    }
}
