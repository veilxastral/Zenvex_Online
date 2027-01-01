use crate::film::{self, Film, Shot};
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
const EFFECT: i32 = 15;
const MIRROR: i32 = 13;
const SWARM: i32 = 14;
const BLOCK: i32 = 18;
const FILM: i32 = 19;
const WAVES: i32 = 16;
const SWASH: i32 = 17;
/// NATURE komutundaki sayı adedi (Kotlin tarafındaki Painter.nature ile aynı sıra)
const NATURE_SIZE: usize = 45;
const NOISE_SIZE: usize = 64;
/// SCREEN komutundaki sayı adedi (Kotlin tarafındaki Painter.compose ile aynı sıra)
const LOOK_SIZE: usize = 40;
/// SWARM komutundaki sayı adedi (Painter.swarm)
const SWARM_SIZE: usize = 24;
/// Tek sürüdeki en çok tane
const SWARM_LIMIT: usize = 1024;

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
varying vec2 vPlace; varying vec2 vBlend; varying vec4 vColor; varying vec4 vTint; varying vec4 vShape; varying vec4 vLift; varying vec2 vScreen;
void main() {
  // renk ayarı: mavi kayması ile griye çekme tek sayıda taşınır (tam kısım ve kesir)
  float whole = floor(shape.w);
  vLift = vec4(blend, whole / 255.0 - 0.5, shape.w - whole);
  gl_Position = vec4(position * screen.xy + screen.zw, 0.0, 1.0);
  vScreen = gl_Position.xy * 0.5 + 0.5;
  vPlace = place; vBlend = blend; vColor = color; vTint = tint; vShape = shape;
}";

/// Kabartmalı çizimlerin ortak ışığı. relief dokusu: yüzeyin yönü (kırmızı, yeşil), kendi parlayan yeri ya da metali (mavi), ışığın
/// giremediği kuytu (saydamlık).
/// Güneşin yönü tek sayıdır; ateş ve fenerin yönü ışık katmanının eğiminden bulunur, her ışık için ayrı hesap gerekmez.
const RELIEF: &str = "\
#ifdef RELIEF
uniform sampler2D relief; uniform sampler2D light; uniform vec4 sun; uniform vec4 above; uniform vec4 below;
varying vec2 vScreen;
vec3 lit(vec3 c, float alpha, float flip) {
  vec4 m = texture2D(relief, vPlace);
  vec2 n = m.rg * 2.0 - 1.0;
  float open = m.a + step(m.a, 0.01);
  float steel = max(0.0, 1.0 - 2.0 * m.b) * step(0.01, m.a);
  n.x *= 1.0 - 2.0 * flip;
  const vec3 grey = vec3(0.35, 0.45, 0.2);
  vec3 here = texture2D(light, vScreen).rgb;
  float l = dot(here, grey);
  vec2 lamp = vec2(dot(texture2D(light, vScreen + vec2(0.012, 0.0)).rgb, grey), dot(texture2D(light, vScreen + vec2(0.0, 0.024)).rgb, grey)) - l;
  lamp *= sun.w / (l + 0.08);
  lamp /= max(1.0, length(lamp));
  // n.y yukarı bakan yüzeyde artıdır, ekranın y'si de yukarı artar
  float side = dot(n, sun.xy) * sun.z + dot(n, lamp) * 0.75;
  vec3 room = mix(below.rgb, above.rgb, 0.5 + 0.5 * n.y);
  // kuytuya gökten ışık az girer, tam karşısındaki ateş yine aydınlatır
  c *= room * max(0.35, 1.0 + side) * mix(open, 1.0, 0.35 * clamp(dot(n, lamp), 0.0, 1.0));
  // ıslak ve parlak yüzey: ışığa dönük kenarda ince parıltı
  float shine = max(0.0, dot(n, normalize(sun.xy * sun.z + lamp + vec2(0.001)))) ;
  shine *= shine; shine *= shine;
  return c + above.rgb * here * shine * (above.w * (0.35 + 0.65 * open) + steel * 0.85) * alpha;
}
#endif
";

const SPRITE: &str = "\
precision mediump float;
uniform sampler2D page;
varying vec2 vPlace; varying vec4 vColor; varying vec4 vTint; varying vec4 vShape;
//LIT
void main() {
  vec4 c = texture2D(page, vPlace);
#ifdef RELIEF
  c.rgb = min(lit(c.rgb, c.a, vShape.x), c.a);
#endif
  gl_FragColor = vec4(mix(c.rgb, vTint.rgb * c.a, vTint.a), c.a) * vColor;
}";

/// Kaplamalı görsel: griye çekme, kanal çarpanı ve kayması (seyrek kullanılır, ayrı programdır)
const SKIN: &str = "\
precision mediump float;
uniform sampler2D page;
varying vec2 vPlace; varying vec4 vColor; varying vec4 vTint; varying vec4 vShape; varying vec4 vLift;
//LIT
void main() {
  vec4 c = texture2D(page, vPlace);
  vec3 g = mix(c.rgb, vec3(dot(c.rgb, vec3(0.299, 0.587, 0.114))), vLift.w) * vShape.xyz + vLift.rgb * c.a;
#ifdef RELIEF
  g = lit(g, c.a, vTint.x);
#endif
  gl_FragColor = vec4(clamp(g, 0.0, c.a), c.a) * vColor;
}";

/// Kendi parlayan yerler (kor, lamba camı, zehir): ışık katmanına çizilir, karanlıkta sönmez ve çevresine taşar
const GLOW: &str = "\
precision mediump float;
uniform sampler2D page; uniform sampler2D relief;
varying vec2 vPlace; varying vec4 vColor;
void main() {
  gl_FragColor = vec4(texture2D(page, vPlace).rgb * vColor.rgb * max(0.0, texture2D(relief, vPlace).b * 2.0 - 1.0) * vColor.a, 0.0);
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
// vTint.y: katı eşyada karın kalınlığı (sayfada, 32 katı); o zaman vShape.w çizimin üst kenarıdır ve kar yalnız üste yığılır
const PLANT: &str = "\
precision mediump float;
uniform sampler2D page; uniform sampler2D noise; uniform vec3 leafA; uniform vec3 leafB; uniform vec3 bloom;
varying vec2 vPlace; varying vec2 vBlend; varying vec4 vColor; varying vec4 vTint; varying vec4 vShape;
//LIT
void main() {
  vec4 c = texture2D(page, vPlace);
  float n = mix(texture2D(noise, vBlend).r, vShape.z, 0.6);
  float luma = dot(c.rgb, vec3(0.299, 0.587, 0.114));
  float leaf = clamp((c.g - max(c.r * 0.92, c.b)) * 9.0, 0.0, 1.0) * vShape.x;
  float solid = step(0.001, vTint.y);
  vec3 tone = mix(mix(leafA, leafB, n), bloom, vShape.w * (1.0 - solid) * smoothstep(0.35, 0.6, texture2D(noise, vBlend * 3.0).g));
  vec3 g = mix(c.rgb, tone * luma * 2.1, leaf);
  float cover = clamp((luma * 1.5 + n * 0.55 - 0.62 + vShape.y * 0.45) * 4.0, 0.0, 1.0) * vShape.y;
  if (solid > 0.5) {
    float thick = vTint.y / 32.0; vec2 up = vPlace - vec2(0.0, thick); vec2 near = vPlace - vec2(0.0, thick * 0.4);
    float open = 1.0 - 0.5 * (texture2D(page, up).a * step(vShape.w, up.y) + texture2D(page, near).a * step(vShape.w, near.y));
    cover = max(cover * 0.30, smoothstep(0.25, 0.60, open + (n - 0.5) * 0.5) * vShape.y);
  }
  vec3 snow = (vec3(0.80, 0.86, 0.95) + vec3(0.20, 0.14, 0.05) * luma) * min(0.62 + 0.55 * luma, 1.0);
  g = mix(g, snow * c.a, cover);
#ifdef RELIEF
  g = lit(g, c.a, vTint.x);
#endif
  gl_FragColor = vec4(min(g, c.a), c.a) * vColor;
}";

/// Göl yüzeyi: üst üste iki dalga, sığlıkta ışık ağı, kıyı köpüğü, kıyının ve göğün dalgayla kırılan aksi, ay yolu, ateşin
/// yansıması, kışın buz.
// vPlace: derinlik resmindeki yer; vBlend: dünyaya bağlı yer (1 birim = 512 dünya pikseli)
const LAKE: &str = "\
#ifdef GL_FRAGMENT_PRECISION_HIGH
precision highp float;
#else
precision mediump float;
#endif
uniform sampler2D page; uniform sampler2D noise; uniform sampler2D mirror; uniform sampler2D waves;
uniform vec4 clock; uniform vec4 pond; uniform vec3 shallow; uniform vec3 deep; uniform vec3 sky; uniform vec4 moon; uniform vec3 fire[4];
varying vec2 vPlace; varying vec2 vBlend; varying vec4 vColor; varying vec2 vScreen;
// sırtın boyu: arkadan yavaş yükselir, gittiği yana dik iner
float ridge(float f) { f = fract(f * 0.15915 + 0.62); return smoothstep(0.42, 0.93, f) * (1.0 - smoothstep(0.93, 1.0, f)); }
void main() {
  vec3 bed = texture2D(page, vPlace).rgb;
  float depth = max(0.0, bed.r * 1.2 - 0.17647);
  vec2 p = floor(vBlend * 256.0) / 256.0;
  float t = clock.x;
  // akıntı: desen iki evrede sürüklenir, biri yenilenirken öbürü görünür (durgun suda ikisi aynıdır)
  vec2 run = (bed.gb - 0.502) * 2.0 * (1.0 - clock.y);
  float race = min(1.0, length(run));
  float turn = fract(t * 0.42);
  vec2 drift = vec2(t * 0.020, t * 0.012) * (1.0 - race);
  // desen eğik eksende okunur: gürültünün tekrarı göze çarpmaz
  vec2 e = vec2(p.x * 2.1 + p.y * 0.8, p.y * 4.9 - p.x * 0.5);
  vec2 er = vec2(run.x * 2.1 + run.y * 0.8, run.y * 4.9 - run.x * 0.5) * 0.30;
  vec3 a = mix(texture2D(noise, e - er * turn + drift).rgb, texture2D(noise, e - er * fract(turn + 0.5) + drift + race * 0.37).rgb, abs(turn * 2.0 - 1.0));
  vec3 b = texture2D(noise, vec2(p.x * 3.7 - p.y * 1.7 - t * 0.017, p.y * 7.3 + p.x * 1.3 + t * 0.023)).rgb;
  // Rust'ın hesapladığı gerçek dalga (Core/Water.rs): yükseklik, eğim ve köpük; ızgaranın kenarında söner
  float big = 0.0; vec2 slope = vec2(0.0); float froth = 0.0;
  if (pond.z > 0.0) {
    vec2 w = (p - pond.xy) * pond.zw;
    vec2 rim = smoothstep(vec2(0.0), vec2(0.06), w) * smoothstep(vec2(0.0), vec2(0.06), 1.0 - w);
    vec4 s = texture2D(waves, w) * rim.x * rim.y + vec4(0.502, 0.502, 0.502, 0.0) * (1.0 - rim.x * rim.y);
    big = (s.r - 0.502) * 4.0; slope = (s.gb - 0.502) * 2.0; froth = s.a;
  }
  float wave = a.r + b.g - 1.0 + big * 0.22;
  // yürüyen dalga: açıkta rüzgârın önünde uzun, kırık sırtlar; sığlıkta kıyıya paralel döner, dikleşir ve kırılır
  float gale = clock.w; float calm = 1.0 - race; vec3 lay = texture2D(noise, vec2(p.x * 0.62 - t * 0.006, p.y * 1.05 + t * 0.010)).rgb;
  float near = 1.0 - smoothstep(0.20, 0.80, depth);
  float long1 = p.y * 40.0 - p.x * 9.0 - t * (1.05 + gale * 0.9) + (lay.r - 0.5) * 9.0 + a.b * 1.2; float roll1 = sin(long1);
  float long2 = p.y * 67.0 + p.x * 17.0 - t * (1.5 + gale) + (lay.g - 0.5) * 11.0 + b.r * 1.4; float roll2 = sin(long2);
  float group1 = smoothstep(0.18, 0.52, lay.g + a.b * 0.25); float group2 = smoothstep(0.22, 0.56, lay.b + b.r * 0.25);
  float top = max(ridge(long1) * group1, ridge(long2) * 0.62 * group2) * (1.0 - near) * calm;
  float shoalAt = depth * 27.0 + t * (1.25 + gale * 0.5) + (lay.b - 0.5) * 5.0 + a.g * 1.5; float shoal = sin(shoalAt);
  float bed1 = mix(roll1 * group1 + roll2 * 0.55 * group2, shoal * 1.15, near) * calm;
  float swell = max(bed1, 0.0); swell = swell * swell * (0.55 + 0.75 * gale);
  float hollow = max(-bed1, 0.0) * (0.35 + 0.45 * gale);
  wave = mix(wave * 0.55, wave, race) + (swell * 0.42 - hollow * 0.14);
  float far = smoothstep(0.0, 0.70, depth + wave * 0.10 - big * 0.10);
  vec3 c = mix(shallow, deep, far);
  // dalganın ışığa bakan yüzü açık, sırtı koyu
  c *= 0.90 + 0.34 * smoothstep(-0.25, 0.45, wave);
  float face = -(slope.x * 0.55 + slope.y * 0.85);
  c *= 1.0 + clamp(face, -0.6, 0.9) * 0.70;
  c += sky * smoothstep(0.10, 0.60, face + wave * 0.25) * step(0.001, pond.z) * 0.16;
  // sığ dibe vuran ışık ağı
  float net = 1.0 - smoothstep(0.0, 0.055, abs(a.g - b.r));
  c += shallow * net * (1.0 - far) * 0.55;
  // ayna: kıyıdaki her şeyin aksi dalganın eğimiyle kayar; dik bakışta azı, kırışan yerde çoğu görünür
  vec2 slide = vec2(a.g - b.r, (b.g - a.b) * 0.6) * (0.010 + 0.022 * far) + slope * 0.030;
  vec4 m = texture2D(mirror, vScreen + slide);
  float gleam = 0.42 + 0.28 * smoothstep(0.0, 0.3, wave);
  c = mix(c, c * 0.45 + m.rgb * 0.62, m.a * gleam);
  vec3 fine = texture2D(noise, vec2(p.x * 11.7 - p.y * 4.1 - t * 0.02, p.y * 14.3 + p.x * 3.7)).rgb;
  c *= 1.0 - hollow * 0.32;
  c += sky * (smoothstep(0.05, 0.75, swell) * 0.08 + top * top * (0.24 + 0.62 * fine.r * (0.5 + a.g)) + smoothstep(0.10, 0.60, wave) * 0.07) * (1.0 - m.a * 0.7);
  float foam; vec3 lace = texture2D(noise, vec2(p.x * 5.3 + p.y * 2.9 + t * 0.03, p.y * 8.1 - p.x * 2.3 - t * 0.02)).rgb;
  if (pond.z > 0.0) {
    // köpük yoğunken dolu, sönerken dantel gibi delinir; ince çizgi suyun kıyıya değdiği yerdir
    foam = smoothstep(0.0, 0.22, froth * 0.95 - abs(lace.r * 0.6 + fine.g * 0.4 - 0.5) * 1.9 - 0.22 * fine.b - 0.06);
    foam = max(foam, step(abs(depth + wave * 0.04 - 0.05 - 0.045 * big), 0.018) * 0.75 + step(depth, 0.020) * 0.4);
  } else {
    float lap = 0.07 + 0.035 * sin(t * 0.9 + a.b * 6.0);
    foam = step(abs(depth + wave * 0.05 - lap), 0.020) + step(abs(depth + wave * 0.08 - lap * 2.4), 0.010) * 0.45 + step(depth, 0.022) * 0.4;
  }
  // kırılan sırt: ucu kıyıya bakan dolgun köpük, ardında delik delik açılan dantel; fırtınada açıkta da yırtık beyaz başlıklar
  float cell = abs(lace.r * 0.55 + fine.g * 0.45 - 0.5) * 2.0; float hole = 1.0 - smoothstep(0.03, 0.30, cell);
  float surf = smoothstep(0.66, 0.05, depth) * calm;
  float lipped = smoothstep(0.62, 0.98, swell + (fine.b - 0.5) * 0.55) * (0.35 + 0.65 * surf);
  float wake = smoothstep(0.10, 0.95, sin(shoalAt - 1.15)) * hole;
  foam = max(foam, (lipped * (0.50 + 0.50 * hole) + wake * 0.75) * surf * smoothstep(0.30, 0.55, lay.r + 0.18 + gale * 0.35) * near * (0.72 + 0.4 * gale));
  float cap = top * (0.62 + lay.r * 0.75) + (fine.b - 0.5) * 0.55 + (lace.b - 0.5) * 0.30;
  foam = max(foam, max(smoothstep(0.86, 1.06, cap), smoothstep(0.34, 0.90, cap) * hole * 0.75) * smoothstep(0.35, 0.95, gale));
  c = mix(c, vec3(0.90, 0.96, 0.98) * (0.55 + 0.75 * sky.b), clamp(foam, 0.0, 1.0) * 0.80 * (1.0 - clock.y));
  // akıntının taşıdığı köpük: suyun birleştiği yerlerde ince, kopuk iplikler
  float web = (1.0 - smoothstep(0.0, 0.075, abs(a.r - b.g * 0.5 - 0.27))) * smoothstep(0.36, 0.66, lace.r * 0.6 + b.b * 0.4) * 0.60;
  web = max(web, (1.0 - smoothstep(0.0, 0.05, abs(a.g - b.b))) * smoothstep(0.52, 0.74, lace.g) * 0.36);
  c = mix(c, vec3(0.86, 0.94, 0.97) * (0.45 + 0.60 * sky.b), race * web * smoothstep(0.05, 0.22, depth));
  // güneş kıvılcımları
  c += vec3(1.0, 0.96, 0.84) * step(0.91, max(top, race * wave * 1.6) * 0.8 + a.b * 0.34) * step(0.55, fine.r * 0.6 + a.g * 0.4) * clock.z * smoothstep(0.1, 0.3, depth);
  // ay yolu: ayın altında gözlemciye doğru açılan, dalga sırtlarında parçalanan ışık; yuvarlağın kendisi de suda titrer
  vec2 q = p - moon.xy;
  float tail = clamp(q.y / 0.9, 0.0, 1.0);
  float width = moon.z * (0.55 + tail * 1.9);
  float ray = exp(-q.x * q.x / (width * width)) * step(-moon.z, q.y) * (1.0 - tail);
  float crest = smoothstep(0.02, 0.30, wave * 0.7 + top * 0.30 + 0.10 * (1.0 - tail));
  float disc = 1.0 - smoothstep(moon.z * 0.55, moon.z * 0.95, length(vec2(q.x + slide.x * 2.2, q.y * 1.25)));
  c += vec3(0.74, 0.82, 0.96) * moon.w * (ray * crest * 0.85 + ray * 0.10 + disc * (0.55 + 0.45 * crest));
  for (int i = 0; i < 4; i++) {
    vec2 f = p - fire[i].xy;
    f.x += wave * 0.05;
    c += vec3(1.0, 0.52, 0.18) * fire[i].z * exp(-f.x * f.x * 520.0) * (1.0 - smoothstep(0.0, 0.62, abs(f.y - 0.14))) * (0.18 + smoothstep(-0.05, 0.22, wave)) * 0.8;
  }
  if (clock.y > 0.0) {
    vec3 u = texture2D(noise, p * 0.9).rgb;
    vec3 ice = mix(vec3(0.60, 0.74, 0.82), vec3(0.34, 0.50, 0.62), depth * 0.8 + u.b * 0.2);
    ice += step(abs(u.r - 0.5), 0.012) * 0.26 + step(abs(texture2D(noise, p * 2.2).g - 0.5), 0.02) * 0.12;
    ice = mix(ice, m.rgb, m.a * 0.18);
    ice = mix(ice, vec3(0.88, 0.93, 0.98), smoothstep(0.52, 0.60, u.g * 0.75 + texture2D(noise, p * 3.1).r * 0.25) * 0.9);
    ice += vec3(0.80, 0.86, 0.96) * ray * moon.w * 0.07;
    c = mix(c, ice, clock.y);
  }
  gl_FragColor = vec4(min(c, 1.0), 1.0) * vColor;
}";

/// Kıyıya tırmanan su: zeminin üstüne çizilir. Dalga yükselince kumu örter, ucunda köpük taşır, çekilince kum ıslak kalır.
const SWASH_LIGHT: &str = "\
#ifdef GL_FRAGMENT_PRECISION_HIGH
precision highp float;
#else
precision mediump float;
#endif
uniform sampler2D page; uniform sampler2D noise; uniform sampler2D waves;
uniform vec4 clock; uniform vec4 pond; uniform vec3 shallow; uniform vec3 sky;
varying vec2 vPlace; varying vec2 vBlend; varying vec4 vColor;
void main() {
  // kıyıya uzaklık (dünya pikseli; eksi: kara)
  float depth = texture2D(page, vPlace).r * 204.0 - 30.0;
  if (depth > 3.0 || depth < -29.0) discard;
  vec2 p = floor(vBlend * 256.0) / 256.0;
  vec2 w = (p - pond.xy) * pond.zw;
  vec2 rim = step(vec2(0.02), w) * step(w, vec2(0.98));
  vec4 s = texture2D(waves, w);
  float big = max(0.0, (s.r - 0.502) * 4.0) * rim.x * rim.y;
  vec3 lace = texture2D(noise, vec2(p.x * 5.3 + p.y * 2.9, p.y * 8.1 - p.x * 2.3)).rgb;
  float wet = depth + big * 20.0 + (lace.b - 0.5) * 5.0;
  // ıslak kum koyudur; suyun ince tabakası dibi gösterir; ucundaki köpük dalga güçlüyse belirir
  float damp = smoothstep(-28.0, -3.0, depth + lace.r * 4.0) * 0.32;
  float film = smoothstep(0.0, 2.5, wet) * 0.60;
  float lip = smoothstep(5.0, 1.0, abs(wet - 2.0)) * smoothstep(0.02, 0.10, big) * 0.9;
  lip = max(lip, step(0.62, lace.g + s.a * 0.35) * s.a * film);
  vec4 c = vec4(0.0, 0.0, 0.0, damp);
  c = c * (1.0 - film) + vec4(shallow * 1.05, 1.0) * film;
  c = c * (1.0 - lip) + vec4(vec3(0.92, 0.97, 0.98) * (0.55 + 0.75 * sky.b), 1.0) * lip;
  gl_FragColor = min(c, 1.0) * smoothstep(3.0, 1.0, depth) * vColor;
}";

/// Akan su. vShape.y 0: basamaktan dökülen perde, 1: basamağın üstünde ya da havuzda yayılan su.
// vPlace: parçanın içindeki yer (0-1); vBlend: dünya ölçüsünde yer (1 birim = 512 dünya pikseli); vShape.x: kaçıncı parça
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
  vec2 p = floor(vBlend * 440.0) / 440.0;
  float t = clock.x * (1.0 - clock.y);
  vec3 c; float k;
  vec3 white = vec3(0.93, 0.98, 1.0);
  if (vShape.y > 2.5) {
    // alev: yükselen iki gürültü katmanı, tepeye doğru incelip dillere ayrılır; dört renk basamağı
    t = clock.x;
    float up = 1.0 - vPlace.y; float x = vPlace.x * 2.0 - 1.0;
    float a = texture2D(noise, vec2(p.x * 2.6 + vShape.x, p.y * 1.5 + t * 0.42)).r;
    float b = texture2D(noise, vec2(p.x * 6.2 - vShape.x, p.y * 3.4 + t * 0.80)).g;
    float d = texture2D(noise, vec2(p.x * 13.0 + 0.3, p.y * 6.4 + t * 1.30)).b;
    x += (a - 0.5) * 0.9 * up;
    float wide = mix(1.0, 0.34, up);
    // taban yuvarlaktır: kenara doğru yerden kalkar
    float foot = smoothstep(0.0, 0.10, up - 0.16 * x * x - 0.05 * b);
    float heat = (1.0 - abs(x) / wide) * 0.80 + (a * 0.46 + b * 0.34 + d * 0.20 - 0.5) * 2.9 + 0.30 - up * 0.92;
    heat = floor(heat * 7.0) / 7.0;
    c = mix(vec3(0.34, 0.04, 0.02), vec3(0.62, 0.15, 0.03), smoothstep(0.0, 0.26, heat));
    c = mix(c, vec3(0.70, 0.34, 0.06), smoothstep(0.24, 0.56, heat));
    c = mix(c, vec3(0.74, 0.58, 0.26), smoothstep(0.66, 1.00, heat));
    k = smoothstep(-0.02, 0.14, heat) * foot * smoothstep(0.0, 0.05, 1.0 - abs(vPlace.x * 2.0 - 1.0)) * vColor.a;
    gl_FragColor = vec4(c * k, k * mix(0.55, 0.85, smoothstep(0.0, 0.5, heat)));
    return;
  }
  if (vShape.y < 0.5) {
    // perde: üç hızda inen teller; aşağı indikçe hızlanır, ayrışır ve ağarır
    float fall = vPlace.y;
    float side = min(vPlace.x, 1.0 - vPlace.x);
    float ragged = texture2D(noise, vec2(p.y * 2.3 - t * 0.30, vShape.x + step(0.5, vPlace.x) * 0.41)).r;
    float body = smoothstep(0.0, 0.07, side - 0.005 - 0.16 * ragged * (0.35 + fall * 0.8));
    float a = texture2D(noise, vec2(p.x * 6.5 + vShape.x, p.y * 0.55 - t * 0.58)).r;
    float b = texture2D(noise, vec2(p.x * 15.0 + 0.3, p.y * 1.05 - t * 0.86)).g;
    float d = texture2D(noise, vec2(p.x * 34.0 + 0.7, p.y * 1.9 - t * 1.25)).b;
    float s = a * 0.46 + b * 0.34 + d * 0.20;
    float thick = smoothstep(0.30, 0.52, s + 0.07 * (1.0 - fall));
    c = mix(mix(deep, shallow, 0.45), shallow * 1.12, smoothstep(0.34, 0.54, s));
    c = mix(c, white * 0.86 + sky * 0.10, smoothstep(0.50, 0.66, s) * (0.65 + 0.35 * fall));
    c = mix(c, white, step(0.655, s) * 0.85);
    // eğrinin üst dudağı güneşi yakalar, dibi köpürür
    float lip = 1.0 - smoothstep(0.02, 0.11 + 0.04 * b, fall);
    c += (shallow * 0.35 + 0.10) * lip;
    float boil = smoothstep(0.80 - 0.10 * a, 1.0, fall);
    c = mix(c, white, boil * 0.80);
    k = body * max(0.16 + 0.80 * thick, boil);
    // donmuş perde: aşağı inen buz sarkıtları
    float spike = step(fall, 0.70 + 0.42 * texture2D(noise, vec2(p.x * 12.0, vShape.x)).g);
    vec3 ice = mix(vec3(0.42, 0.60, 0.74), vec3(0.88, 0.95, 1.0), step(0.46, s) * 0.55 + step(0.56, s) * 0.45);
    c = mix(c, ice, clock.y);
    k = mix(k, body * spike, clock.y);
  } else {
    // yayılan su: dibi görünür, akış yönünde uzayan köpük; havuzda düşüş yerinden halkalar açılır
    vec2 q = vPlace * 2.0 - 1.0;
    float pool = step(1.5, vShape.y);
    float edge = mix(1.0 - max(abs(q.x), abs(q.y) * 0.92), 1.0 - length(q), pool);
    float a = texture2D(noise, p * vec2(3.0, 4.6) + vec2(0.05, -0.20) * t).r;
    float b = texture2D(noise, p * vec2(6.4, 9.5) + vec2(-0.06, -0.31) * t).g;
    float s = a * 0.55 + b * 0.45;
    float ring = sin((length((vPlace - vec2(0.52, 0.10)) * vec2(1.0, 0.8)) - t * 0.20) * 34.0 + a * 5.0);
    c = mix(shallow * 1.05, deep, smoothstep(0.05, 0.75, edge) * 0.65 * pool);
    c += sky * smoothstep(0.52, 0.66, s) * 0.24;
    c += shallow * (1.0 - smoothstep(0.0, 0.05, abs(a - b))) * 0.40;
    c = mix(c, white, step(0.80, ring * 0.5 + 0.5 - 0.5 * vPlace.y + (s - 0.5)) * pool * 0.55);
    c = mix(c, white, smoothstep(0.62, 0.70, s) * 0.45);
    // döküldüğü yerin köpüğü ve kıyı köpüğü
    c = mix(c, white, (1.0 - smoothstep(0.04, 0.26 + 0.18 * a, vPlace.y)) * pool * 0.88);
    float shore = smoothstep(0.0, 0.10, edge - 0.10 * a);
    c = mix(white, c, clamp(shore * 1.3 - 0.1, 0.0, 1.0) * 0.6 + 0.4);
    k = shore * mix(0.78, 0.90, pool);
    vec3 ice = mix(vec3(0.52, 0.68, 0.79), vec3(0.86, 0.93, 0.98), step(0.5, s) * 0.7);
    c = mix(c, ice, clock.y);
  }
  c += vec3(0.20, 0.23, 0.30) * moon.w * k * 0.5;
  k *= vColor.a;
  gl_FragColor = vec4(min(c, 1.0) * vColor.rgb * k, k);
}";

/// Enerji ve vuruş: hepsi ışık ekler, dünyanın piksel boyuna oturur. vShape: tohum, tür, an ya da güç (0-1), yön; vBlend: dünya boyu
/// tür 0 gövdeyi saran aura, 1 savuruş hilali, 2 temas patlaması, 3 yere yayılan halka
const EFFECT_LIGHT: &str = "\
#ifdef GL_FRAGMENT_PRECISION_HIGH
precision highp float;
#else
precision mediump float;
#endif
uniform sampler2D noise; uniform vec4 clock;
varying vec2 vPlace; varying vec2 vBlend; varying vec4 vColor; varying vec4 vTint; varying vec4 vShape;
// dumanın kabarıklığı: üst üste binen yedi top; xy yüzün bakışı, z dolgunluk
vec3 puff(vec2 p, float seed, float age) {
  float n = texture2D(noise, p * 0.24 + seed).r - 0.5; float m = texture2D(noise, p * 0.62 - seed).g - 0.5;
  p = p * 1.16 + vec2(n, m) * 0.11;   // en dıştaki top bile çizim karesinin içinde kalır, kenarı düz kesilmez
  vec3 best = vec3(0.0, 0.0, -1.0); float top = -1.0;
  for (int i = 0; i < 7; i++) {
    float f = float(i); float turn = f * 2.399 + seed * 9.0 + age * 0.7;
    float far = (i == 0 ? 0.0 : 0.30 + 0.13 * sin(f * 5.1 + seed * 17.0)) * (0.80 + 0.35 * age);
    float size = 0.36 + 0.09 * sin(f * 3.7 + seed * 23.0);
    vec2 d = (p - vec2(cos(turn), sin(turn) * 0.86) * far) / size;
    float h = 1.0 - dot(d, d);
    float rise = sqrt(max(h, 0.0)) * size - far * 0.16;
    if (h > 0.0 && rise > top) { top = rise; best = vec3(d, h); }
  }
  best.z += (n + m) * 0.55;
  return best;
}
// tozun yoğunluğu: toplar birbirine karışır, kenarı tel tel dağılır; xy ışığa dönüklük, z yoğunluk
vec3 haze(vec2 p, float seed, float age) {
  vec2 warp = texture2D(noise, p * 0.30 + seed - vec2(0.0, age * 0.10)).rg - 0.5; vec2 fine = texture2D(noise, p * 0.85 - seed + vec2(age * 0.12, 0.0)).gb - 0.5;
  p = p * 1.18 + warp * 0.34 + fine * 0.16;
  vec3 all = vec3(0.0);
  for (int i = 0; i < 6; i++) {
    float f = float(i); float turn = f * 2.399 + seed * 9.0 + age * 0.7;
    float far = (i == 0 ? 0.0 : 0.30 + 0.13 * sin(f * 5.1 + seed * 17.0)) * (0.70 + 0.45 * age);
    vec2 d = (p - vec2(cos(turn), sin(turn) * 0.80) * far) / (0.34 + 0.08 * sin(f * 3.7 + seed * 23.0));
    float h = max(1.0 - dot(d, d), 0.0); all += vec3(d * h, h);
  }
  return vec3(all.xy / max(all.z, 0.05), all.z + (fine.x + warp.y) * 0.7);
}
void main() {
  vec2 grid = vBlend / 1.7;
  vec2 p = (floor(vPlace * grid) + 0.5) / grid * 2.0 - 1.0;
  float seed = vShape.x; float age = vShape.z; float t = clock.x;
  float k = 0.0; float hot = 0.0;
  if (KIND < 0.5) {
    // aura: gövdenin çevresinde boş, kenarda parlak bir kabuk; dilleri yukarı akar
    float up = (1.0 - p.y) * 0.5; float x = p.x;
    float a = texture2D(noise, vec2(x * 0.42 + seed, up * 0.55 - t * 0.55)).r;
    float b = texture2D(noise, vec2(x * 1.10 - seed, up * 1.15 - t * 0.95)).g;
    x += (a - 0.5) * 0.75 * up;
    float wide = mix(0.74, 0.18, smoothstep(0.34, 1.0, up)) * smoothstep(-0.02, 0.16, up);
    float r = abs(x) / max(wide, 0.02) + (b - 0.5) * 1.5;
    float shell = smoothstep(1.30, 0.92, r) * mix(0.03, 1.0, smoothstep(0.42, 0.95, r));
    float tall = 0.46 + 0.50 * age;
    float lick = smoothstep(tall, tall * 0.45, up + (a - 0.5) * 0.55);
    float strand = smoothstep(0.62, 0.74, texture2D(noise, vec2(p.x * 2.3 + seed, up * 0.32 - t * 0.85)).b) * smoothstep(1.2, 0.3, abs(p.x) / 0.62);
    k = (shell + strand * 0.55) * lick * smoothstep(0.0, 0.06, up) * (0.50 + 0.50 * age);
    // ayak dibinde toplanan ışık
    k += (1.0 - smoothstep(0.0, 1.0, length(vec2(p.x / 0.62, (up - 0.07) / 0.07)))) * 0.30;
    hot = smoothstep(0.62, 1.0, k);
    k = floor(k * 6.0 + 0.5) / 6.0;
  } else if (KIND < 1.5) {
    // hilal: bıçağın ucu önden gider, izi arkasında incelerek söner
    float turn = seed < 0.0 ? -1.0 : 1.0;
    float c = cos(vShape.w); float s = sin(vShape.w);
    vec2 q = vec2(c * p.x + s * p.y, c * p.y - s * p.x);
    float r = length(q); float th = atan(q.y, q.x) * turn;
    float span = fract(abs(seed)) * 3.2;
    float head = mix(-span, span, 1.0 - pow(1.0 - clamp(age / 0.42, 0.0, 1.0), 2.0));
    float back = (head - th) / (span * 1.75);
    float tail = step(0.0, back) * clamp(1.0 - back, 0.0, 1.0) * step(-span - 0.05, th);
    float fade = 1.0 - smoothstep(0.38, 1.0, age);
    float thick = 0.44 * pow(tail, 0.75) * (0.35 + 0.65 * fade);
    float edge = 0.95 - 0.05 * texture2D(noise, vec2(th * 0.7, seed)).r;
    float body = smoothstep(edge, edge - 0.035, r) * smoothstep(edge - thick, edge - thick * 0.10, r);
    float wind = texture2D(noise, vec2(r * 2.6 + seed, th * 0.16 - age * 0.35)).g;
    k = body * (0.35 + 0.65 * tail) * (0.62 + 0.76 * smoothstep(0.38, 0.62, wind)) * fade;
    float rim = smoothstep(edge - 0.075, edge - 0.035, r) * step(r, edge) * tail * fade;
    hot = clamp(rim * 1.25 + smoothstep(0.90, 1.0, 1.0 - back) * body * step(0.0, back), 0.0, 1.0);
    k = max(k, rim);
  } else if (KIND < 2.5) {
    // temas: beyaz çekirdek, vuruş yönüne uzayan ışınlar, dışa kaçan ince halka
    float r = length(p); float th = atan(p.y, p.x);
    float turn = th / 6.2832 * 11.0 + seed * 7.0;
    float ray = texture2D(noise, vec2(floor(turn) * 0.137 + seed, 0.37)).r;
    float along = 0.55 + 0.45 * cos(th - vShape.w);
    float reach = (0.30 + 1.10 * smoothstep(0.30, 0.70, ray)) * (0.45 + 0.75 * along);
    float open = 1.0 - pow(1.0 - age, 3.0);
    float line = 1.0 - abs(fract(turn) * 2.0 - 1.0);
    float near = open * reach * 0.55; float far = min(open * reach * 1.25 + 0.10, 1.0);
    float beam = smoothstep(0.35 + 0.5 * age, 1.0, line * (1.15 - r / max(far, 0.05) * 0.55)) * smoothstep(far, far * 0.75, r) * smoothstep(near * 0.5, near, r);
    float core = 1.0 - smoothstep(0.0, 0.34 * (1.0 - age) + 0.02, r);
    float ring = (1.0 - smoothstep(0.0, 0.07, abs(r - open * 0.80))) * (1.0 - age) * 0.55;
    k = max(max(beam, core), ring) * (1.0 - smoothstep(0.55, 1.0, age));
    hot = clamp(core * 1.4 + beam * (1.0 - age), 0.0, 1.0);
  } else if (KIND > 6.5) {
    // kesik: bir anda açılıp ucundan incelen keskin ışık çizgisi
    float c = cos(vShape.w); float s = sin(vShape.w);
    vec2 q = vec2(c * p.x + s * p.y, c * p.y - s * p.x);
    float open = 1.0 - pow(1.0 - clamp(age / 0.22, 0.0, 1.0), 3.0);
    float lens = clamp(1.0 - abs(q.x) / max(open, 0.05), 0.0, 1.0);
    float thick = 0.105 * pow(lens, 0.8) * (1.0 - smoothstep(0.18, 1.0, age));
    float line = 1.0 - smoothstep(thick * 0.35, thick + 0.008, abs(q.y));
    float halo = (1.0 - smoothstep(0.0, thick * 3.2 + 0.02, abs(q.y))) * lens * 0.42 * (1.0 - age);
    k = max(line * step(0.004, thick), halo);
    hot = line;
  } else if (KIND > 5.5) {
    // yarık: çarpmanın yerde açtığı kırıklar; önce kızgın, sonra karanlık kalıp silinir
    float r = length(p); float th = atan(p.y, p.x) / 6.2832;
    float turn = th * 8.0 + seed * 5.0;
    float id = floor(turn);
    float a = texture2D(noise, vec2(id * 0.173 + seed, 0.61)).g; float b = texture2D(noise, vec2(id * 0.311 - seed, 0.23)).r;
    float reach = (0.34 + 0.62 * a) * (1.0 - pow(1.0 - clamp(age / 0.10, 0.0, 1.0), 2.0));
    // dal düz gider, iki yerde kırılır
    float jag = (abs(fract(r * 2.3 + a) - 0.5) - 0.25) * 0.26 * (b - 0.5) + (abs(fract(r * 5.7 + b) - 0.5) - 0.25) * 0.09;
    float off = abs((fract(turn) - 0.5 + (b - 0.5) * 0.5) * r * 0.785 + jag);
    float wide = 0.050 * clamp(1.0 - r / max(reach, 0.05), 0.0, 1.0);
    float crack = (1.0 - smoothstep(wide * 0.7, wide + 0.010, off)) * step(r, reach);
    float bowl = smoothstep(0.34, 0.06, r + (texture2D(noise, p * 0.5 + seed).r - 0.5) * 0.3) * 0.50;
    float fade = 1.0 - smoothstep(0.60, 1.0, age);
    float ember = crack * (1.0 - smoothstep(0.05, 0.42, age));
    float dark = max(crack * 0.86, bowl) * fade;
    gl_FragColor = vec4(vColor.rgb * dark * 0.25 + vTint.rgb * ember * vTint.a, dark * vColor.a);
    return;
  } else if (KIND > 3.5) {
    // toz ve ateş topu: üstten aydınlanan, içi oyuk oyuk, erirken delinerek dağılan gövde
    vec3 body = KIND < 4.5 ? haze(p, seed, age) : puff(p, seed, age);
    float grain = texture2D(noise, p * 0.40 + seed * 2.0).b - 0.5;
    float lit = clamp(0.50 - body.x * 0.26 - body.y * 0.52 + grain * 0.35, 0.0, 1.0);
    lit = floor(lit * 4.0 + 0.5) / 4.0;
    float melt = mix(0.0, 1.15, pow(age, 1.7)) + grain * smoothstep(0.1, 0.6, age) * 0.9;
    float solid = smoothstep(melt, melt + 0.05, body.z);
    if (KIND < 4.5) {
      // toz yumuşaktır: kenarı incelir, altı koyulaşır, eridikçe seyrelir
      float even = (mod(floor(vPlace.x * grid.x) + floor(vPlace.y * grid.y), 2.0) - 0.5) * 0.5;
      float soft = smoothstep(melt * 0.8 - 0.05, melt * 0.8 + 1.45, body.z);
      soft = floor(soft * 8.0 + 0.5 + even) / 8.0;
      float day = clamp(0.60 - body.y * 0.85 - body.x * 0.35 - p.y * 0.25 + grain * 1.10, 0.0, 1.0); day = floor(day * 7.0 + 0.5 + even) / 7.0;
      vec3 tone = mix(vTint.rgb, vColor.rgb, day);
      float a = soft * vColor.a * (0.92 - 0.50 * age);
      gl_FragColor = vec4(tone * a, a);
      return;
    }
    // karnabahar gibi kaynar: her topun üstünde küçük topaklar kabarır, ateş aralarındaki yarıklardan bakar
    float boil = 0.0; float turnUp = 0.0; vec2 flow = body.xy * 0.34 + vec2(seed * 5.0, seed * 3.0 + age * 0.25);
    for (int i = 0; i < 2; i++) {
      float big = i == 0 ? 1.0 : 2.4; float here = abs(texture2D(noise, flow * big).g * 2.0 - 1.0); float there = abs(texture2D(noise, flow * big + vec2(-0.03, -0.05)).g * 2.0 - 1.0);
      boil += here * (i == 0 ? 0.6 : 0.4); turnUp += (here - there) * (i == 0 ? 1.5 : 0.9);
    }
    float gap = 1.0 - smoothstep(0.05, 0.42, boil);
    float step4 = (mod(floor(vPlace.x * grid.x), 2.0) * 0.5 + mod(floor(vPlace.y * grid.y) + floor(vPlace.x * grid.x), 2.0) * 0.25) - 0.375;
    // sıcaklık: içi beyaza yakın, kenarı ve zamanı ilerledikçe kızıl, sonunda is
    float heat = clamp(0.86 - age * 1.70 + (body.z - 0.55) * 0.34 + gap * (0.50 - 0.25 * age) - boil * 0.42 + turnUp * 0.35 - body.y * 0.10 + grain * 0.3, 0.0, 1.0);
    heat = floor(heat * 9.0 + 0.5 + step4) / 9.0;
    float day = clamp(lit + turnUp * 0.9, 0.0, 1.0); day = floor(day * 6.0 + 0.5 + step4) / 6.0;
    vec3 soot = mix(vec3(0.07, 0.06, 0.07), vec3(0.42, 0.36, 0.33), day);
    vec3 fire = mix(vec3(0.42, 0.05, 0.02), vec3(0.90, 0.26, 0.05), smoothstep(0.10, 0.36, heat));
    fire = mix(fire, vColor.rgb, smoothstep(0.34, 0.62, heat));
    fire = mix(fire, vTint.rgb, smoothstep(0.66, 0.98, heat));
    float burn = smoothstep(0.04, 0.22, heat);
    // is havada seyrelir: son parçalar kara taş gibi durmaz
    float a = solid * vColor.a * (1.0 - 0.75 * smoothstep(0.50, 0.95, age) * (1.0 - burn));
    gl_FragColor = vec4(mix(soot, fire, burn) * a, a * (1.0 - 0.35 * burn));
    return;
  } else {
    // yer halkası: kırık kenarlı, içi hızla boşalır
    float r = length(p); float th = atan(p.y, p.x);
    float open = 1.0 - pow(1.0 - age, 2.6);
    vec2 way = vec2(cos(th), sin(th));
    float torn = texture2D(noise, way * 0.21 + seed).r * 0.4 + texture2D(noise, way * 0.62 - seed + open * 0.2).g * 0.6 - 0.5;
    float front = open * 0.92 + torn * 0.10;
    float wide = 0.05 + 0.24 * (1.0 - age);
    k = smoothstep(front + 0.03, front, r) * smoothstep(front - wide, front - 0.01, r) * (1.0 - smoothstep(0.45, 1.0, age));
    float dust = texture2D(noise, p * 0.55 + seed).g;
    k *= 0.55 + 0.75 * smoothstep(0.40, 0.62, dust);
    hot = smoothstep(front - 0.05, front, r) * step(r, front) * (1.0 - age);
    // kenar parlar, içi ince bir toz perdesi kalır: büyük halka ekranı beyaza boğmaz
    k *= 0.26 + 0.56 * hot;
  }
  gl_FragColor = vec4(mix(vColor.rgb, vTint.rgb, hot) * clamp(k, 0.0, 1.0), 0.0);
}";

/// Akan ateş ve su: 16 yaşayan alev, 17 namlu ateşi, 18 suya düşenin kaldırdığı taç, 19 element patlaması (magma, buz, şimşek, zehir).
/// vShape: tohum, tür (kesri varsa ışık katmanı), an (0-1), yön; vBlend: ekrandaki en ve boy
const FLOW_LIGHT: &str = "\
#ifdef GL_FRAGMENT_PRECISION_HIGH
precision highp float;
#else
precision mediump float;
#endif
uniform sampler2D noise; uniform vec4 clock;
varying vec2 vPlace; varying vec2 vBlend; varying vec4 vColor; varying vec4 vTint; varying vec4 vShape;
float tone(float v, float n, float d) { return floor(clamp(v, 0.0, 1.0) * n + d) / n; }
void main() {
  vec2 grid = vBlend / 1.7; vec2 cell = floor(vPlace * grid);
  vec2 p = (cell + 0.5) / grid * 2.0 - 1.0; vec2 size = vBlend * 0.5;
  float seed = vShape.x; float age = vShape.z; float t = clock.x;
  float d = (mod(cell.x + cell.y, 2.0) * 2.0 + mod(cell.y, 2.0)) * 0.25 + 0.125;
  vec3 e = vec3(0.0); float a = 0.0;
  if (KIND < 16.5) {
    // alev: yakıt dipten kopar, iki katman gürültü dilleri büker; ucu kopup yükselir, dibi mavidir
    // dibi düz değil yuvarlaktır: yanlar daha yüksekten başlar, taban lime lime ve yarı saydamdır, her an kıpırdar
    float hem = texture2D(noise, vec2(p.x * 0.55 + seed, t * 0.40)).b * 0.6 + texture2D(noise, vec2(p.x * 1.60 - seed, t * 0.75)).r * 0.4;
    float up = (1.0 - p.y) * 0.5 - 0.40 * p.x * p.x - 0.07 * smoothstep(0.30, 0.72, hem); float root = up; up = up < 0.0 ? up * 3.0 : up; float beat = 0.93 + 0.07 * sin(t * 9.0 + seed * 40.0) * sin(t * 5.3 + seed * 17.0);
    float slow = texture2D(noise, vec2(p.x * 0.20 + seed, up * 0.26 - t * 0.42)).r - 0.5;
    float quick = texture2D(noise, vec2(p.x * 0.52 - seed, up * 0.50 - t * 0.95)).g - 0.5;
    float x = p.x + (slow * 1.30 + quick * 0.45) * up * (0.5 + up) - vShape.w * up * up;
    float fuel = -0.45; float mass = 0.0;
    // beş dil: ortadaki uzun, yandakiler kısa ve kendi vaktinde uzar
    for (int i = 0; i < 5; i++) {
      float f = float(i) - 2.0; float live = 0.5 + 0.5 * sin(t * (3.1 + abs(f)) + f * 2.4 + seed * 30.0);
      float tall = (0.95 - abs(f) * 0.23) * (0.72 + 0.28 * live) * beat * age;
      float k = up / max(tall, 0.05);
      float wide = (0.36 - abs(f) * 0.05) * sqrt(max(1.0 - k, 0.0)) * (0.62 + 0.9 * min(k * 2.2, 1.0) * (1.0 - k * 0.55));
      float body = 1.0 - abs(x - f * 0.19 * (1.0 - 0.55 * k)) / max(wide, 0.001);
      if (k < 1.0) { float b = max(body, -0.45) * (1.12 - k * 0.72); fuel = max(fuel, b); b = max(b, 0.0); mass += b * b; }
    }
    // diller birbirine kaynar: kızgın yer tek gövdedir, tarak gibi ayrılmaz
    fuel = mix(fuel, 0.80 * sqrt(mass) / (0.40 + 0.66 * sqrt(mass)), step(0.0, fuel) * 0.58);
    // kopan alev dilleri
    float torn = texture2D(noise, vec2(p.x * 0.75 + seed, up * 0.62 - t * 0.80)).b;
    fuel -= smoothstep(0.30, 1.0, up) * (0.95 - torn * 1.35);
    fuel += (quick + slow) * 0.55 * smoothstep(0.02, 0.25, up);
    // büyük alevin içi de dillenir: yükselen koyu lifler ve aralıklar, boyu büyüdükçe belirginleşir
    float large = smoothstep(24.0, 120.0, size.y); vec2 inner = vec2(x * size.x / 105.0 + seed * 3.0, up * size.y / 190.0 - t * 0.85);
    float strand = texture2D(noise, inner * vec2(0.9, 0.5)).g * 0.6 + texture2D(noise, inner * vec2(2.1, 0.9) + 0.4).r * 0.4 - 0.5;
    fuel += strand * large * (0.75 + 0.55 * up);
    fuel *= smoothstep(-0.02, 0.10, up) * smoothstep(-1.0, -0.62, p.y);
    // en kızgın yer dibin biraz üstüdür, dipte alev incelip yakıta karışır
    fuel *= 0.62 + 0.38 * smoothstep(0.02, 0.24, up);
    float h = tone(fuel * 1.02, 7.0, d * 0.8);
    vec3 red = vec3(0.66, 0.13, 0.04); vec3 orange = vColor.rgb; vec3 pale = vTint.rgb;
    e = mix(red, orange, smoothstep(0.10, 0.42, h)); e = mix(e, vec3(1.0, 0.78, 0.26), smoothstep(0.42, 0.68, h)); e = mix(e, pale, smoothstep(0.84, 1.0, h) * (1.0 - up * 0.6));
    e = mix(e, vec3(0.22, 0.38, 0.95), (1.0 - smoothstep(0.02, 0.10, up)) * (1.0 - smoothstep(0.30, 0.7, h)) * 0.22);
    float on = step(0.12, h); float thin = 0.35 + 0.65 * smoothstep(0.0, 0.13, root); e *= on * thin; a = on * thin * mix(0.42, 0.92, smoothstep(0.12, 0.6, h));
    // çevresine taşan sıcaklık
    float halo = max(0.0, 1.0 - length(vec2(p.x * 1.05, (up - 0.34) * 1.75))); e += orange * halo * halo * 0.16 * (1.0 - on);
  } else if (KIND < 17.5) {
    // namlu ateşi: öne fışkıran koni, iki yana ince diller, beyaz çekirdek, arkasında açılan gaz halkası
    float c = cos(vShape.w); float s = sin(vShape.w); vec2 q = vec2(c * p.x + s * p.y, c * p.y - s * p.x);
    float open = 1.0 - pow(1.0 - age, 3.0); float fade = 1.0 - smoothstep(0.25, 1.0, age);
    float n = texture2D(noise, vec2(q.x * 0.55 + seed - age * 0.6, q.y * 0.9 + seed)).r; float m = texture2D(noise, q * 1.5 + seed).g;
    float along = (q.x + 0.12) / (0.35 + 0.72 * open);
    float cone = step(0.0, along) * (1.0 - smoothstep(0.55, 1.0, along + (n - 0.5) * 0.7));
    float wide = (0.07 + 0.62 * along * (1.12 - along)) * (0.55 + 0.9 * m) * (0.35 + 0.65 * fade);
    // gazın içi tel tel akar: beyaz yalnız eksende, kenara doğru turuncuya ve kızıla soğur
    float wire = texture2D(noise, vec2(q.x * 0.35 - age * 0.9 + seed, q.y * 3.2 / (0.5 + along) + seed)).b; float edge = abs(q.y) / max(wide * (0.75 + 0.6 * wire), 0.01);
    float jet = cone * (1.0 - smoothstep(0.0, 1.0, edge)) * (0.62 + 0.75 * smoothstep(0.30, 0.70, wire)) * (1.15 - 0.35 * along); jet = max(jet, cone * max(1.0 - edge * edge, 0.0) * 0.36);
    float side = 0.0;
    for (int i = 0; i < 4; i++) {
      float f = float(i); float turn = (f < 2.0 ? 1.0 : -1.0) * (1.05 + mod(f, 2.0) * 0.55 + (fract(seed * (7.3 + f)) - 0.5) * 0.5);
      vec2 w = vec2(cos(turn), sin(turn)); float far = dot(q, w); float off = abs(q.x * w.y - q.y * w.x);
      float reach = (0.30 + 0.34 * fract(seed * (13.7 + f * 3.1))) * open;
      side = max(side, step(0.0, far) * (1.0 - far / max(reach, 0.01)) * (1.0 - smoothstep(0.0, 0.10 * (1.0 - far / max(reach, 0.01)) + 0.01, off)));
    }
    float r = length(q); float core = 1.0 - smoothstep(0.0, 0.20 * (1.1 - age), r);
    float h = tone(clamp(max(max(jet, side * 0.9), core) * fade * 1.15, 0.0, 1.0), 7.0, d);
    float hot = smoothstep(0.62, 1.0, h); e = mix(mix(vColor.rgb * vec3(0.95, 0.42, 0.22), vColor.rgb, smoothstep(0.15, 0.55, h)), vTint.rgb, hot) * min(h * 1.35, 1.0); a = 0.55 * h;
  } else if (KIND < 18.5) {
    // su tacı: kenardan yükselip geri düşen sıçramalar, ortasında geri tepen sütun, dağılan damlalar
    float foot = 0.62; float rise = age * (1.0 - age) * 4.0; float open = 1.0 - pow(1.0 - age, 2.0);
    float rad = 0.16 + 0.46 * open; float g = 0.0; float white = 0.0;
    // tacın ön ve arka duvarı: elips halka boyunca yükseklik
    for (int i = 0; i < 2; i++) {
      float sg = i == 0 ? -1.0 : 1.0; float u = p.x / rad; float inside = step(abs(u), 1.0);
      float base = foot + sg * sqrt(max(1.0 - u * u, 0.0)) * rad * 0.40;
      float spike = texture2D(noise, vec2(u * 0.23 + seed + sg * 0.3, 0.3 + age * 0.05)).r; float thorn = texture2D(noise, vec2(u * 0.55 - seed, sg * 0.4)).g;
      // on bir ince diken: her biri kendi boyunda, dibi geniş, ucu sivri; aralarında su perdesi alçalır
      float at = asin(clamp(u, -1.0, 1.0)) * 1.75 + seed * 7.0 + sg * 0.4; float tooth = abs(fract(at) - 0.5) * 2.0; float own = fract(sin(floor(at) * 12.99 + sg * 3.1) * 43.7);
      float tall = rise * (0.14 + 0.20 * smoothstep(0.34, 0.70, spike) + (0.30 + 0.55 * own) * pow(1.0 - tooth, 1.7) + 0.10 * thorn) * 0.80 * (1.0 - 0.50 * u * u);
      float lean = p.x - u * 0.10 * (base - p.y); float h = (base - p.y) / max(tall, 0.01);
      float wall = inside * step(0.0, h) * step(h, 1.0); float sheet = texture2D(noise, vec2(lean * 1.9 + seed, (base - p.y) * 0.9 - age * 0.8)).b;
      // perde saydamdır: ucuna ve dibine doğru köpürür, içinden su çizgi çizgi yükselir
      g = max(g, wall * (0.10 + 0.30 * h + 0.34 * smoothstep(0.45, 0.70, sheet) + (sg > 0.0 ? 0.06 : 0.0)));
      white = max(white, wall * (smoothstep(0.55, 1.0, h) + (1.0 - smoothstep(0.0, 0.16, h)) * smoothstep(0.35, 0.6, thorn) + 0.35 * smoothstep(0.60, 0.72, sheet)));
    }
    // dibinde açılan köpük halkası
    float ringR = length(vec2(p.x, (p.y - foot) / 0.40)); float ringN = texture2D(noise, vec2(p.x * 1.7 + seed, p.y * 3.1)).g;
    float hoop = smoothstep(0.10, 0.0, abs(ringR - rad * 1.12 - 0.05 * ringN)) * smoothstep(0.38, 0.60, ringN + 0.12); g = max(g, hoop * 0.5); white = max(white, hoop * 0.7);
    float jump = clamp((age - 0.28) / 0.62, 0.0, 1.0); float top = foot - jump * (1.0 - jump) * 4.0 * 0.62;
    float stem = step(top, p.y) * step(p.y, foot) * (1.0 - smoothstep(0.05, 0.075, abs(p.x) * (1.6 - 0.9 * (foot - p.y)))) ;
    float ball = 1.0 - smoothstep(0.055, 0.075, length(vec2(p.x, (p.y - top) * size.y / size.x)));
    g = max(g, max(stem * 0.6, ball * 0.8) * step(0.02, jump)); white = max(white, ball * step(0.02, jump) * 0.7);
    for (int i = 0; i < 9; i++) {
      float f = float(i); float way = (fract(sin(f * 12.9 + seed * 78.0) * 43.7) - 0.5) * 2.0; float push = 0.55 + 0.75 * fract(sin(f * 39.3 + seed * 11.0) * 57.3);
      vec2 at = vec2(way * (0.18 + 0.80 * age), foot - push * 1.55 * age + 1.75 * age * age + 0.10 * abs(way));
      float drop = 1.0 - step(0.020 + 0.024 * push * (1.0 - age), length((p - at) * vec2(1.0, size.y / size.x))); drop *= step(at.y, foot + 0.24);
      g = max(g, drop * 0.75); white = max(white, drop * 0.55);
    }
    float fade = 1.0 - smoothstep(0.72, 1.0, age); float lum = tone(g, 6.0, d);
    e = mix(vColor.rgb * (0.65 + 0.7 * lum), vTint.rgb, tone(white, 5.0, d)); a = step(0.05, g) * clamp(0.16 + lum * 0.75 + white * 0.70, 0.0, 0.95) * fade; e *= a;
  } else {
    // element patlaması: yırtık, içi boşalan enerji kabuğu; önünden giden sivri parçalar; ortada bir an parlayan çekirdek
    float r = length(p); float th = atan(p.y, p.x); vec2 way = p / max(r, 0.01); float open = 1.0 - pow(1.0 - age, 3.0); float fade = 1.0 - smoothstep(0.30, 1.0, age);
    float n = texture2D(noise, way * 0.45 + seed).r - 0.5; vec2 grown = p / (0.40 + 0.75 * open); float m = texture2D(noise, grown * 0.62 + seed).g; float w = texture2D(noise, grown * 1.5 - seed).b;
    float front = open * (0.60 + 0.55 * n) + 0.02; float hollow = front * smoothstep(0.05, 0.9, age);
    float inside = smoothstep(front + 0.02, front - 0.05, r); float body = inside * smoothstep(hollow - 0.22, hollow + 0.10, r);
    float vein = 1.0 - abs(m * 2.0 - 1.0) * 2.6; float torn = smoothstep(0.10 + 0.55 * age, 0.45 + 0.55 * age, m * 0.6 + w * 0.6);
    float rim = smoothstep(front - 0.12, front - 0.03, r) * inside;
    // kabuk kabaran kümelerden örülür: ışık üst soldan vurur, aralarında karanlık yarıklar kalır, damarları akkordur
    vec2 roll = grown * 0.62 + seed * 3.0; float lift = 0.0; float shade = 0.0;
    for (int i = 0; i < 2; i++) {
      float big = i == 0 ? 1.0 : 2.1; float here = 1.0 - abs(texture2D(noise, roll * big).r * 2.0 - 1.0); float there = 1.0 - abs(texture2D(noise, roll * big + vec2(-0.035, -0.045)).r * 2.0 - 1.0);
      lift += here * (i == 0 ? 0.62 : 0.38); shade += (here - there) * (i == 0 ? 2.6 : 1.6);
    }
    lift = smoothstep(0.35, 0.95, lift);
    float h = body * mix(torn, 1.0, 0.35 * fade) * clamp(0.16 + 0.42 * lift + 0.55 * shade + 0.40 * max(vein, 0.0) * w + 0.22 * rim, 0.05, 1.0) * (0.55 + 0.65 * fade);
    // sivri parçalar: arkası incelen ışın, ucu parlak
    for (int i = 0; i < 2; i++) {
      float many = i == 0 ? 11.0 : 17.0; float turn = th / 6.2832 * many + seed * (9.0 + many); float f = floor(turn);
      float some = fract(sin(f * 12.99 + seed * 40.0 + many) * 43.7); float more = fract(sin(f * 39.35 + seed * 23.0) * 57.3);
      float off = abs(fract(turn) - 0.5) / many * 6.2832 * r; float tip = open * (0.55 + 0.45 * some); float tail = (0.10 + 0.24 * more) * (1.0 - 0.6 * age);
      float k = (r - (tip - tail)) / tail;
      float ray = step(0.35, more) * step(0.0, k) * step(k, 1.0) * (1.0 - smoothstep(0.35, 1.0, off / (0.036 * k * (1.0 - age * 0.7) + 0.004)));
      h = max(h, ray * (0.45 + 0.6 * k) * (0.3 + 0.8 * fade));
    }
    float core = 1.0 - smoothstep(0.0, 0.38 * (1.0 - smoothstep(0.0, 0.45, age)) + 0.005, r); h = max(h, core * 1.1);
    h = tone(h * fade, 8.0, d);
    e = mix(mix(vColor.rgb * vec3(0.40, 0.36, 0.44), vColor.rgb, smoothstep(0.08, 0.42, h)), vTint.rgb, smoothstep(0.62, 1.0, h)) * min(h * 1.6, 1.0); a = min(h * 1.6, 0.85);
  }
  if (fract(vShape.y) > 0.1) { a = 0.0; e *= 0.9; }
  gl_FragColor = vec4(e * vColor.a, a * vColor.a);
}";

/// Haber yayınının çizimleri: 24 yayılma haritası, 25 mikroskopta Kök'ün onardığı doku, 26 televizyon camı (tarama çizgisi, karıncalanma).
/// vShape: tohum, tür, an (0-1), güç; vBlend: ekrandaki en ve boy
const NEWS_LIGHT: &str = "\
#ifdef GL_FRAGMENT_PRECISION_HIGH
precision highp float;
#else
precision mediump float;
#endif
uniform sampler2D noise; uniform vec4 clock;
varying vec2 vPlace; varying vec2 vBlend; varying vec4 vColor; varying vec4 vTint; varying vec4 vShape;
float grain(vec2 c) { return fract(sin(dot(fract(c * 0.0137) * 91.7, vec2(12.99, 78.23))) * 437.5); }
float tone(float v, float n, float d) { return floor(clamp(v, 0.0, 1.0) * n + d) / n; }
float line(float v, float w) { return 1.0 - smoothstep(0.0, w, abs(v)); }
void main() {
  float fine = max(2.0, vBlend.y / 300.0); vec2 grid = vBlend / fine; vec2 cell = floor(vPlace * grid);
  vec2 u = (cell + 0.5) / grid; vec2 p = (u * 2.0 - 1.0) * vec2(vBlend.x / vBlend.y, 1.0);
  float seed = vShape.x; float age = vShape.z; float t = clock.x;
  float d = (mod(cell.x + cell.y, 2.0) * 2.0 + mod(cell.y, 2.0)) * 0.25 + 0.125;
  vec3 e; float a = 1.0;
  if (KIND < 24.5) {
    // kara, kıyı, dağların gölgesi, nehirler; ortadan yayılan kök damarları ve tutulan kentler
    float land = texture2D(noise, p * 0.17 + 0.21).r * 0.62 + texture2D(noise, p * 0.46 + 0.6).g * 0.28 + texture2D(noise, p * 1.3).b * 0.10;
    land += 0.17 - 0.12 * dot(p * vec2(0.55, 0.8), p * vec2(0.55, 0.8));
    float high = texture2D(noise, p * 0.46 + 0.6 + vec2(0.012, 0.012)).g - texture2D(noise, p * 0.46 + 0.6).g;
    float ground = step(0.5, land); float shore = line(land - 0.5, 0.012);
    vec3 sea = vec3(0.035, 0.065, 0.10) * (1.0 + 0.5 * step(0.94, fract(land * 34.0)) * (1.0 - ground));
    vec3 soil = mix(vec3(0.13, 0.17, 0.17), vec3(0.24, 0.29, 0.26), tone((land - 0.5) * 2.6 + high * 5.0 + 0.25, 6.0, d));
    e = mix(sea, soil, ground); e = mix(e, vec3(0.45, 0.56, 0.54), shore * 0.55);
    e += vec3(0.05, 0.08, 0.09) * max(step(0.985, fract(p.x * 2.5)), step(0.98, fract(p.y * 2.5)));
    vec2 core = vec2(-0.16, 0.10); vec2 q = p - core; float r = length(q);
    vec2 to = q / max(r, 0.001); float wob = texture2D(noise, to * 0.16 + 0.33).r * 0.62 + texture2D(noise, to * 0.55 + r * 0.10).g * 0.36 - 0.06;
    float reach = (0.05 + 1.35 * age) * (0.35 + wob); float inside = step(r, reach) * ground;
    // damar: gürültünün sıfır çizgisi boyunca dallanır
    float bend = texture2D(noise, q * 0.80 + 0.13).r - texture2D(noise, q * 0.80 + 0.57).g; float bent = texture2D(noise, q * 1.9 + 0.31).b - texture2D(noise, q * 1.9 + 0.83).r;
    float vein = max(line(bend, 0.05), line(bent, 0.045) * 0.6); float edge = exp(-abs(reach - r) * 20.0) * ground;
    vec3 rot = vColor.rgb; float beat = 0.75 + 0.25 * sin(t * 3.0 - r * 9.0);
    e = mix(e, rot * vec3(0.30, 0.26, 0.26), inside * 0.72); e += rot * inside * (tone(vein, 5.0, d) * beat * 0.75 + 0.05) + rot * tone(edge, 5.0, d) * 0.55;
    e += vTint.rgb * (line(r - 0.030 - 0.10 * fract(t * 0.7), 0.012) * (1.0 - fract(t * 0.7)) + step(r, 0.022));
    for (int i = 0; i < 7; i++) {
      float f = float(i); vec2 c = core + vec2(cos(f * 2.4 + 0.5), sin(f * 2.4 + 0.5) * 0.72) * (0.24 + 0.115 * f); vec2 o = abs(p - c); float far = max(o.x, o.y);
      float lost = step(length(c - core), (0.05 + 1.35 * age) * 0.62); vec3 mark = mix(vec3(0.80, 0.88, 0.86), vec3(1.0, 0.30, 0.18), lost);
      e = mix(e, mark, step(far, 0.012) + step(abs(far - 0.026), 0.004) * (0.4 + 0.6 * lost * step(0.5, fract(t * 1.6 + f * 0.3))));
    }
  } else if (KIND < 25.5) {
    // mikroskop: önce soluk ve kırık hücreler; Kök lifleri aralarına girer, hücreyi onarır, içine bulduğu madeni ve kömürü örer
    float r = length(p); vec2 q = p * 2.9 + vec2(t * 0.05, seed * 9.0); q += (vec2(texture2D(noise, q * 0.10).r, texture2D(noise, q * 0.10 + 0.4).g) - 0.5) * 0.9;
    vec2 base = floor(q); float one = 9.0; float two = 9.0; vec2 id = vec2(0.0); vec2 heart = vec2(0.0);
    for (int j = -1; j < 2; j++) for (int i = -1; i < 2; i++) {
      vec2 c = base + vec2(float(i), float(j)); vec2 h = fract(sin(vec2(dot(c, vec2(12.99, 78.23)), dot(c, vec2(39.35, 11.14)))) * vec2(43.7, 57.3));
      vec2 o = c + 0.5 + 0.36 * sin(t * 0.5 + h * 6.28) ; float l = length(o - q); if (l < one) { two = one; one = l; id = h; heart = o; } else two = min(two, l);
    }
    float wall = two - one; float front = age * 2.5 - length(p - vec2(-0.9, 0.7)); float cured = smoothstep(-0.10, 0.16, front + (id.x - 0.5) * 0.35);
    float skin = 1.0 - smoothstep(0.03, 0.11, wall); float core = 1.0 - smoothstep(0.10, 0.15, length(q - heart - (id - 0.5) * 0.16));
    float dots = step(0.70, texture2D(noise, q * 0.75).b); float depth = tone(0.35 + wall * 0.75 + 0.35 * (texture2D(noise, q * 0.3).r - 0.5), 6.0, d);
    vec3 ill = mix(vec3(0.34, 0.20, 0.24), vec3(0.74, 0.52, 0.50), depth); ill = mix(ill, vec3(0.30, 0.12, 0.18), max(core * 0.8, skin * 0.7)); ill = mix(ill, vec3(0.22, 0.10, 0.14), step(0.62, id.y) * step(0.55, texture2D(noise, q * 0.5 + 0.3).g) * 0.8);
    vec3 fit = mix(vec3(0.03, 0.12, 0.10), vColor.rgb * 0.62, depth); fit = mix(fit, vTint.rgb, core * 0.85); fit += vColor.rgb * dots * 0.20;
    // hücrenin içine örülen maden: yontulmuş bir kömür kristali, kenarı parlak
    float turn = id.x * 6.3; vec2 k = q - heart + vec2(0.13, -0.10); k = vec2(k.x * cos(turn) - k.y * sin(turn), k.x * sin(turn) + k.y * cos(turn)) * vec2(1.0, 1.7);
    float shard = 0.30 - abs(k.x) - abs(k.y) - 0.10 * abs(texture2D(noise, k * 0.9 + id).r - 0.5);
    // üç yüzü ayrı ışık alır; dışına koyu gölge, üst kenarına ince parıltı düşer
    float facet = k.y > 0.055 ? 0.18 : (k.x + k.y * 0.8 > 0.0 ? 0.46 : 0.82); facet += (texture2D(noise, k * 2.2 + id).g - 0.5) * 0.35;
    vec3 face = mix(vec3(0.03, 0.04, 0.05), vec3(0.34, 0.40, 0.42), tone(facet, 5.0, 0.5)); face += vec3(0.40, 0.50, 0.48) * step(shard, 0.030) * step(k.y, -0.01);
    float ore = step(0.62, id.x); fit *= 1.0 - 0.55 * ore * smoothstep(-0.10, 0.0, shard); fit = mix(fit, face, step(0.0, shard) * ore);
    e = mix(ill, fit, cured);
    float thread = max(line(texture2D(noise, p * 0.62 + 0.1).r - texture2D(noise, p * 0.62 + 0.5).g, 0.030), skin * 0.8) * smoothstep(-0.02, 0.10, front);
    e = mix(e, mix(vec3(0.02, 0.07, 0.05), vTint.rgb, tone(exp(-abs(front - 0.06) * 6.0) + 0.25 + 0.2 * sin(t * 2.0 + p.x * 9.0), 5.0, d)), thread);
    // mercek: yuvarlak görüş, çapraz çizgi, ölçek
    e *= 1.0 - 0.55 * smoothstep(0.55, 0.93, r); e = mix(e, vec3(0.012, 0.016, 0.02), step(0.93, r)); e += vec3(0.35, 0.42, 0.40) * line(r - 0.93, 0.008);
    e += vec3(0.30) * (step(abs(p.x), 0.0035) * step(abs(abs(p.y) - 0.82), 0.08) + step(abs(p.y), 0.0035) * step(abs(abs(p.x) - 0.82), 0.08));
  } else {
    // cam: tarama çizgileri, köşe karartması, kayan parlak kuşak; güç arttıkça bütün görüntüyü karınca kaplar
    vec2 px = floor(vPlace * vBlend / max(1.0, fine * 0.75)); float beat = floor(t * 24.0);
    float snow = grain(px + vec2(beat * 7.0, beat * 13.0)); float burst = vShape.w; vec2 c = vPlace * 2.0 - 1.0;
    float rows = step(0.5, fract(vPlace.y * vBlend.y / (fine * 1.6))); float roll = exp(-abs(fract(vPlace.y - t * 0.11) - 0.5) * 16.0);
    float dark = rows * 0.13 + smoothstep(0.55, 1.35, length(c * vec2(0.86, 0.92))) * 0.62;
    float tear = burst * step(0.72, texture2D(noise, vec2(vPlace.y * 0.9 + beat * 0.37, beat * 0.11)).r);
    float k = clamp(burst * 1.25 + tear * 0.5, 0.0, 1.0);
    e = vec3(snow * 0.85 + 0.05) * vec3(0.92, 1.0, 1.02) * k + vec3(0.7, 0.9, 1.0) * (snow * 0.030 + roll * 0.030) * (1.0 - k);
    a = max(dark, k); e *= vec3(1.0 - dark * 0.8);
  }
  gl_FragColor = vec4(e, a) * vColor.a;
}";

/// Yerdeki alanlar: patronun vuracağı yer (8 daire, 9 şerit, 10 halka) ve yerde kalan izler (11 zehir gölü, 12 kor, 13 buz, 14 şifa); 15 gövdeyi saran kalkan.
/// vShape: tohum, tür (kesri varsa ışık katmanı: yalnız parlayan yanı), an (0-1), halkanın iç oranı; vBlend: ekrandaki en ve boy
const GROUND_LIGHT: &str = "\
#ifdef GL_FRAGMENT_PRECISION_HIGH
precision highp float;
#else
precision mediump float;
#endif
uniform sampler2D noise; uniform vec4 clock;
varying vec2 vPlace; varying vec2 vBlend; varying vec4 vColor; varying vec4 vTint; varying vec4 vShape;
float tone(float v, float n, float d) { return floor(clamp(v, 0.0, 1.0) * n + d) / n; }
// parça parça yüzey: en yakın parçaya ve kenarına uzaklık, parçanın iki rastgele sayısı ve ortası
vec4 near; vec2 heart;
void cells(vec2 p) {
  vec2 base = floor(p); near = vec4(9.0, 9.0, 0.0, 0.0);
  for (int j = -1; j < 2; j++) for (int i = -1; i < 2; i++) {
    vec2 c = base + vec2(float(i), float(j));
    vec2 h = fract(sin(vec2(dot(c, vec2(12.99, 78.23)), dot(c, vec2(39.35, 11.14)))) * vec2(43.7, 57.3));
    vec2 o = c + 0.5 + 0.8 * (h - 0.5); float d = length(o - p);
    if (d < near.x) { near = vec4(d, near.x, h); heart = o; } else near.y = min(near.y, d);
  }
}
void main() {
  vec2 grid = vBlend / 1.7; vec2 cell = floor(vPlace * grid);
  vec2 p = (cell + 0.5) / grid * 2.0 - 1.0; vec2 size = vBlend * 0.5; vec2 q = p * size;
  float seed = vShape.x; float age = vShape.z; float t = clock.x;
  float d = (mod(cell.x + cell.y, 2.0) * 2.0 + mod(cell.y, 2.0)) * 0.25 + 0.125;
  float flow = texture2D(noise, q / 267.0 + vec2(seed + t * 0.02, -t * 0.03)).r * 0.55 + texture2D(noise, q / 104.0 + vec2(-seed - t * 0.05, t * 0.02)).g * 0.45;
  vec3 low = vColor.rgb; vec3 hot = vTint.rgb; vec3 e = vec3(0.0); float a = 0.0;
  if (KIND < 10.5) {
    // işaret: sınırı keskin bir çift çizgi, içi dolan enerji; dolan yüz parlar, son anda bütünü çakar
    float edge; float ahead; float along; float arrow = 0.0; float extra = 0.0;
    if (KIND < 8.5) {
      // yatık basılınca çizgiler de yere yatar
      float far = size.x; float r = length(p) * far; float th = atan(p.y, p.x);
      edge = far - r; ahead = far * age - r; along = th * far;
      // dört ok kenardan içeriyi gösterir
      float turn = mod(th + t * 0.35, 1.5708) - 0.7854; float deep = far - r - 20.0;
      extra = step(0.0, deep) * step(deep, min(16.0, far * 0.2)) * step(abs(r * sin(turn)), (16.0 - deep) * 0.62) * 1.6;
    } else if (KIND < 9.5) {
      edge = min(size.y - abs(q.y), size.x - abs(q.x)); ahead = size.x * (2.0 * age - 1.0) - q.x; along = q.x;
      arrow = step(0.74, fract((q.x + abs(q.y) * 0.75) / 54.0 - t * 1.4));
    } else {
      float r = length(q); float inner = size.y * vShape.w;
      edge = min(size.y - r, r - inner); ahead = inner + (size.y - inner) * age - r; along = atan(q.y, q.x) * size.y;
      arrow = step(0.80, fract((r - inner) / 46.0 - t * 1.1)) * 0.8;
    }
    float inside = step(0.0, edge); float last = smoothstep(0.80, 0.92, age); float beat = 0.5 + 0.5 * sin(t * 26.0);
    float rim = inside * (1.0 - step(4.2, edge));
    float dash = inside * step(9.0, edge) * (1.0 - step(12.6, edge)) * step(0.42, fract(along / 30.0 - t * 0.5));
    float full = inside * step(0.0, ahead); float front = full * exp(-max(ahead, 0.0) / 12.0);
    // içi boyanmaz: altındaki yer görünür kalır. Dolan yüzün ardında yer ağ gibi çatlar, vuruşa yakın çatlaklar akkor olur
    float lane = KIND > 8.5 && KIND < 9.5 ? 1.0 : 0.0;
    cells(q / 34.0 + (vec2(texture2D(noise, q / 120.0 + seed).r, texture2D(noise, q / 120.0 - seed).g) - 0.5) * 1.5);
    float gap = near.y - near.x; float live = 0.45 + 0.55 * smoothstep(0.38, 0.62, flow);
    float line = full * (1.0 - smoothstep(0.03, 0.07 + 0.08 * live, gap)) * mix(0.35 + 0.65 * live, 1.0, last);
    float bleed = full * exp(-gap * 9.0) * live;
    float level = inside * (0.03 + 0.05 * flow) + bleed * (0.10 + 0.16 * age) + inside * 0.34 * exp(-max(edge, 0.0) / 11.0)
      + front * 0.50 + arrow * inside * (0.08 + 0.10 * full) + extra * inside * 0.34;
    level = tone(level, 8.0, d);
    float white = clamp(rim * (0.35 + 0.65 * last * beat) + line * (0.10 + 0.75 * age * age) + front * step(0.45, front) * 0.40 + dash * 0.25, 0.0, 1.0);
    float k = clamp(max(max(level, rim * 0.95), max(dash * 0.75, line * (0.40 + 0.50 * age))) + inside * last * beat * 0.10, 0.0, 1.0);
    e = mix(low, hot, white) * k;
    a = clamp(inside * (0.14 + 0.08 * full) * (1.0 - 0.40 * lane) + rim * 0.7 + dash * 0.4 + line * 0.5, 0.0, 1.0);
    // yelpaze gibi açılan şeritler başladıkları yerde üst üste binip parlamaz
    float start = mix(1.0, smoothstep(20.0, 150.0, q.x + size.x), lane); e *= start; a *= start;
  } else if (KIND < 11.5) {
    // zehir gölü: koyu kıyı, köpüklü kenar, dipte dolaşan ışık, kabarıp patlayan baloncuklar
    float r = length(p); vec2 way = p / max(r, 0.01);
    r += (texture2D(noise, way * 0.17 + seed).r - 0.5) * 0.30 + (texture2D(noise, way * 0.42 - seed).g - 0.5) * 0.18;
    float edge = (0.86 * smoothstep(0.0, 0.10, 1.0 - age) - r) * size.x;
    float inside = step(0.0, edge); float rim = inside * (1.0 - step(3.4, edge)); float shore = inside * step(3.4, edge) * (1.0 - step(9.0, edge + flow * 6.0));
    float lum = tone(0.34 + 0.75 * (flow - 0.5) + 0.22 * smoothstep(30.0, 0.0, edge) - 0.10 * p.y, 5.0, d);
    vec3 c = mix(low * 0.30, low, lum); c = mix(c, hot, clamp(shore * 0.55 + smoothstep(0.66, 0.74, flow) * 0.5, 0.0, 1.0));
    cells(q / vec2(40.0, 26.0));
    float life = fract(t * (0.35 + 0.4 * near.z) + near.w); float some = step(0.35, near.z);
    float wide = 0.30 * smoothstep(0.0, 0.7, life) * some; float pop = step(0.93, life);
    float ball = step(near.x, wide) * (1.0 - pop);
    c = c * (1.0 - 0.25 * ball) + hot * (ball * step(wide - 0.10, near.x) * 0.55 + pop * some * (1.0 - step(0.05, abs(near.x - 0.36))) * 0.7);
    c = mix(c, low * 0.12, rim);
    a = inside * 0.92; e = c * a;
    if (fract(vShape.y) > 0.1) e *= 0.35;
  } else if (KIND < 12.5) {
    // kor: çatlayan kömür kabuğu, aralarından taşan ateş, üstünde dolaşan alev; süresi doldukça soğur
    float r = length(p); vec2 way = p / max(r, 0.01);
    r += (texture2D(noise, way * 0.17 + seed).r - 0.5) * 0.40 + (texture2D(noise, way * 0.42 - seed).g - 0.5) * 0.24;
    float edge = (0.90 - r) * size.x; float inside = step(0.0, edge); float heat = smoothstep(1.0, 0.65, age);
    // çatlaklar eğri büğrüdür ve her yeri aynı yanmaz
    cells(q / vec2(52.0, 40.0) + (vec2(texture2D(noise, q / 90.0 + vec2(0.3, 0.0)).r, texture2D(noise, q / 90.0 + vec2(0.0, 0.6)).g) - 0.5) * 0.9);
    float gap = near.y - near.x; float beat = 0.62 + 0.38 * sin(t * 2.2 + near.z * 6.28); float vein = smoothstep(0.30, 0.62, flow);
    float crack = 1.0 - smoothstep(0.015, 0.05 + 0.10 * vein, gap); float middle = smoothstep(1.0, 0.25, r);
    float lick = smoothstep(0.62, 0.90, texture2D(noise, q / vec2(110.0, 70.0) + vec2(seed, t * 0.55)).b) * smoothstep(6.0, 34.0, edge);
    float h = tone((crack * (0.40 + 0.45 * vein + 0.15 * middle) + (1.0 - smoothstep(0.0, 0.34, gap)) * beat * (0.25 + 0.75 * vein) * (0.30 + 0.25 * middle) + lick * 0.45) * heat, 7.0, d);
    vec3 coal = vec3(0.075, 0.055, 0.05) * (1.0 + near.w); float warm = smoothstep(0.05, 0.38, h);
    vec3 glow = mix(mix(low * vec3(0.62, 0.26, 0.14), low, smoothstep(0.34, 0.68, h)), hot, smoothstep(0.78, 1.0, h)) * warm;
    float burn = inside * (1.0 - step(4.0, edge)) * heat * step(0.52, flow);
    glow = mix(glow, low, burn * 0.8);
    float solid = inside * (0.50 + 0.38 * smoothstep(0.0, 24.0, edge)) * smoothstep(1.0, 0.85, age);
    a = solid; e = (fract(vShape.y) > 0.1 ? glow * 0.8 : coal * (1.0 - warm) + glow) * solid;
  } else if (KIND < 13.5) {
    // buz: her biri başka eğimli kristal levhalar, aralarında parlak dikişler, gezinen pırıltı
    vec2 cut = vec2(1.0, 1.25) / 38.0; cells(q * cut);
    float r = length(heart / cut / size); float inside = step(r, 0.80 * smoothstep(1.0, 0.88, age) + (near.z - 0.5) * 0.12);
    float slope = dot(vec2(cos(near.z * 6.28), sin(near.z * 6.28)), q * cut - heart);
    float lum = tone(0.42 + 0.5 * (near.w - 0.5) + slope * 0.9 - 0.12 * r, 5.0, d);
    vec3 c = mix(low * vec3(0.28, 0.42, 0.60), low, lum); c = mix(c, hot, smoothstep(0.62, 0.95, lum) * 0.8);
    float glint = smoothstep(0.92, 1.0, sin(t * 1.7 + near.z * 40.0)) * step(near.x, 0.16);
    c = mix(c, hot, clamp((1.0 - step(0.07, near.y - near.x)) * 0.75 + glint, 0.0, 1.0));
    a = inside * 0.84 * smoothstep(1.0, 0.88, age); e = c * a;
    if (fract(vShape.y) > 0.1) e *= 0.35;
  } else if (KIND > 14.5) {
    // kalkan: kenarı parlayan cam küre, altıgen örgü, üstünden geçen ışık; an: vuruşun parlaması
    float r = length(p); vec2 h = p * (1.0 + 0.45 * r * r) * size / 15.0; h.y += t * 0.35;
    vec2 cut = vec2(1.0, 1.732); vec2 one = mod(h, cut) - cut * 0.5; vec2 two = mod(h - cut * 0.5, cut) - cut * 0.5;
    vec2 at = abs(dot(one, one) < dot(two, two) ? one : two);
    float web = smoothstep(0.40, 0.48, max(at.x, dot(at, vec2(0.5, 0.866))));
    float inside = step(r, 1.0); float rim = smoothstep(0.58, 0.98, r); float sweep = exp(-abs(fract(p.y * 0.35 + p.x * 0.18 - t * 0.33) - 0.5) * 11.0);
    float gleam = smoothstep(0.24, 0.0, length((p - vec2(-0.42, -0.56)) * vec2(1.0, 1.7)));
    float k = inside * (tone(0.07 + 0.50 * rim * rim + 0.30 * sweep * (0.4 + rim) + 0.5 * age, 8.0, d) + web * (0.10 + 0.32 * rim + 0.38 * sweep) + step(0.955, r) * 0.55 + gleam * 0.5);
    e = mix(low, hot, clamp(gleam + step(0.955, r) * 0.45 + web * sweep * 0.6 + age * 0.5, 0.0, 1.0)) * clamp(k, 0.0, 1.0);
    a = inside * (0.10 + 0.22 * rim);
  } else {
    // şifa: ortadan açılan dalgalar, dönen yaprak halkası, yumuşak yeşil ışık
    float r = length(p); float edge = (1.0 - r) * size.x; float th = atan(p.y, p.x) / 6.2832; float inside = step(0.0, edge);
    float rim = inside * (1.0 - step(3.4, edge)); float dash = inside * step(9.0, edge) * (1.0 - step(13.0, edge)) * step(0.4, fract(th * 16.0 + t * 0.12));
    float side = abs(fract(th * 10.0 - t * 0.05) - 0.5); float off = (r - 0.70) / 0.11;
    float leaf = step(side * 2.6 + off * off, 0.8); float open = fract(t * 0.45);
    float wave = exp(-abs(r - open) * 14.0) * (1.0 - open); float live = smoothstep(1.0, 0.85, age);
    float level = tone(inside * (0.12 + 0.24 * smoothstep(0.45, 0.70, flow) + 0.25 * exp(-max(edge, 0.0) / 22.0) + 0.45 * wave + 0.18 * smoothstep(0.45, 0.0, r)), 8.0, d);
    float k = max(max(level, rim * 0.95), max(dash * 0.6, leaf * 0.6)) * live;
    e = mix(low, hot, clamp(rim * 0.4 + leaf * step(side, 0.03) * 0.6 + wave * step(0.5, wave) * 0.5, 0.0, 1.0)) * k;
    a = clamp(inside * 0.16 + rim * 0.5 + leaf * 0.3, 0.0, 1.0) * live;
  }
  if (fract(vShape.y) > 0.1) a = 0.0;
  gl_FragColor = vec4(e * vColor.a, a * vColor.a);
}";

/// Sürü: taneler ekran kartında hesaplanır, işlemci yalnız ayarları verir (yağmur, kar, kıvılcım, serpinti, buhar, polen).
// köşe: position = köşe (-1..1), place + blend = dört rastgele sayı, color = tanenin sırası (0-1)
const SWARM_VERTEX: &str = "\
attribute vec2 position; attribute vec2 place; attribute vec2 blend; attribute vec4 color;
uniform vec4 screen; uniform vec4 swarm[6];
varying vec2 vPlace; varying vec4 vColor; varying vec2 vBlend;
void main() {
  // [0] orta ve kutu, [1] hız ve ivme (y aşağı), [2] süre, salınım, boy, son boy, [3] renk, [4] son renk, [5] an, sarma, uzama, bulut
  float life = fract(swarm[5].x / swarm[2].x * (0.75 + 0.5 * blend.x) + blend.y);
  float age = life * swarm[2].x;
  vec2 seed = place - 0.5;
  vec2 speed = swarm[1].xy * (0.65 + 0.7 * blend.x);
  vec2 wrapped = fract(place + speed * swarm[5].x / swarm[0].zw + swarm[1].zw) - 0.5;
  // patlayan tane: yana saçılması rastgele yönlüdür
  vec2 burst = vec2(seed.x * 2.0 * swarm[1].x, swarm[1].y * (0.55 + 0.75 * place.y)) * age + vec2(0.0, 0.5 * swarm[1].z * age * age) + vec2(swarm[1].w * age, 0.0);
  vec2 p = mix(seed * swarm[0].zw + burst, wrapped * swarm[0].zw, swarm[5].y);
  p.x += sin(swarm[5].x * (1.1 + blend.x) + blend.y * 40.0) * swarm[2].y;
  float show = mix(sin(life * 3.14159), 1.0, swarm[5].y);
  float size = mix(swarm[2].z, swarm[2].w, mix(life, blend.x, swarm[5].y)) * (0.7 + 0.6 * place.x);
  vec2 way = mix(vec2(burst.x, swarm[1].y + swarm[1].z * age), speed, swarm[5].y);
  way = normalize(way + vec2(0.0001));
  vec2 corner = position * size;
  corner = mix(corner, way * position.y * size * swarm[5].z + vec2(-way.y, way.x) * position.x * size, step(0.01, swarm[5].z));
  gl_Position = vec4((swarm[0].xy + p + corner) * screen.xy + screen.zw, 0.0, 1.0);
  // sıradaki yeri isteğin dışında kalan tane görünmez
  if (color.r * 0.997 >= swarm[4].a) gl_Position = vec4(2.0, 2.0, 0.0, 1.0);
  vPlace = position; vBlend = blend;
  vColor = vec4(mix(swarm[3].rgb, swarm[4].rgb, life), swarm[3].a * show);
}";

const SWARM_FRAGMENT: &str = "\
precision mediump float;
uniform sampler2D noise; uniform vec4 form;
varying vec2 vPlace; varying vec4 vColor; varying vec2 vBlend;
void main() {
  // form.x: 0 kare tane, 1 yumuşak bulut; form.y: 1 ışık ekler
  float k = 1.0;
  if (form.x > 0.5) {
    float n = texture2D(noise, vPlace * 0.22 + vBlend).r;
    k = smoothstep(1.0, 0.1, length(vPlace) + (n - 0.5) * 0.9);
  }
  k *= vColor.a;
  gl_FragColor = vec4(vColor.rgb * k, k * (1.0 - form.y));
}";

/// Ekranı kaplayan geçişler
pub(crate) const COVER: &str = "\
attribute vec2 position; varying vec2 vPlace;
void main() { vPlace = position * 0.5 + 0.5; gl_Position = vec4(position, 0.0, 1.0); }";

/// Parıltının kaynağı: ışıkla çarpılınca beyaza yaklaşan yerler
/// Işık sahneye böyle biner: karanlık yer tam ışığını alır, kar ve ak bez gibi zaten parlak yüzey ışık altında dokusunu korur
const TAME: &str = "\
vec3 tame(vec3 c, vec3 l) {
  float grey = dot(c, vec3(0.299, 0.587, 0.114));
  float over = max(max(l.r, max(l.g, l.b)) - 1.0, 0.0);
  return c * l / (1.0 + over * grey * smoothstep(0.25, 0.70, grey) * 0.8);
}";

const BRIGHT: &str = "\
precision mediump float;
uniform sampler2D page; uniform sampler2D light; uniform vec4 step;
varying vec2 vPlace;
//TAME
vec3 take(vec2 at) {
  vec3 c = tame(texture2D(page, at).rgb, texture2D(light, at).rgb * 2.0);
  float top = max(c.r, max(c.g, c.b));
  return c * smoothstep(step.z, step.z + 0.45, top);
}
void main() {
  gl_FragColor = vec4((take(vPlace + step.xy) + take(vPlace - step.xy) + take(vPlace + vec2(step.x, -step.y)) + take(vPlace + vec2(-step.x, step.y))) * 0.125, 1.0);
}";

pub(crate) const BLUR: &str = "\
precision mediump float;
uniform sampler2D page; uniform vec4 step;
varying vec2 vPlace;
void main() {
  vec3 c = texture2D(page, vPlace).rgb * 0.227;
  c += (texture2D(page, vPlace + step.xy * 1.385).rgb + texture2D(page, vPlace - step.xy * 1.385).rgb) * 0.316;
  c += (texture2D(page, vPlace + step.xy * 3.231).rgb + texture2D(page, vPlace - step.xy * 3.231).rgb) * 0.0705;
  gl_FragColor = vec4(c, 1.0);
}";

/// Son geçiş: sahne ışıkla çarpılır, taşan ışık parıltı olur, sis ışığı yakalar, renkler yerine oturur.
const COMPOSE: &str = "\
#ifdef GL_FRAGMENT_PRECISION_HIGH
precision highp float;
#else
precision mediump float;
#endif
uniform sampler2D page; uniform sampler2D light; uniform sampler2D spill; uniform sampler2D noise;
uniform vec4 look[7];
varying vec2 vPlace;
//TAME
void main() {
  // look[0]: parıltı, ışık huzmesi, sisin ışığı, kenar karartma; [1]: hız izi (x, y), doygunluk, en boy oranı
  // [2]: gölgelerin rengi, an; [3]: parlak yerlerin rengi, gürültünün kayması
  // [4].zw, [5].x: sıcak havanın titreşimi, başladığı yükseklik, söndüğü aralık; [5].y: bulut gölgesi; [6]: ekranın bulutlardaki yeri ve boyu
  vec2 at = vPlace;
#ifdef HEAT
  vec2 air = texture2D(noise, vec2(vPlace.x * 2.2, vPlace.y * 1.3 - look[2].w * 0.10)).rg - 0.5;
  at += air * look[4].z * (1.0 - smoothstep(look[4].w, look[4].w + look[5].x, vPlace.y));
#endif
#ifdef STREAK
  vec3 c = vec3(0.0);
  for (int i = 0; i < 5; i++) c += texture2D(page, at + look[1].xy * (float(i) * 0.25 - 0.5)).rgb;
  c *= 0.2;
#else
  vec3 c = texture2D(page, at).rgb;
#endif
  vec3 l = texture2D(light, at).rgb * 2.0;
#ifdef BLOOM
  // geçen bulutların gölgesi: dünyaya bağlıdır, rüzgârla yürür
  vec2 up = look[6].xy + vec2(vPlace.x, 1.0 - vPlace.y) * look[6].zw;
  float cloud = texture2D(noise, up).r * 0.65 + texture2D(noise, up * 2.0 + 0.37).g * 0.35;
  l *= 1.0 - look[5].y * smoothstep(0.50, 0.68, cloud);
#endif
  c = tame(c, l);
#ifdef BLOOM
  vec3 halo = texture2D(spill, vPlace).rgb * 2.0;
  c += halo * look[0].x * (1.0 - c * 0.5);
  vec2 drift = vPlace * vec2(look[1].w, 1.0);
  float haze = texture2D(noise, drift * 0.9 + vec2(look[2].w * 0.012 + look[3].w, look[2].w * 0.004)).r;
  c += l * halo * haze * look[0].z;
#endif
#ifdef SHAFTS
  // yaprakların arasından eğik inen huzmeler: ince bantlar yavaşça kayar, aşağıda dağılır
  float lane = drift.x * 1.15 + drift.y * 0.55 + look[3].w;
  float band = texture2D(noise, vec2(lane * 0.62, look[2].w * 0.008)).r * 0.62 + texture2D(noise, vec2(lane * 1.7 + 0.4, look[2].w * 0.013)).g * 0.38;
  band = smoothstep(0.54, 0.80, band) * smoothstep(-0.10, 0.85, vPlace.y) * (0.65 + 0.35 * haze);
  c += vec3(1.0, 0.90, 0.66) * band * look[0].y;
#endif
  // renk: gölgeler serin, parlak yerler sıcak; tepeler kırpılmadan yumuşakça beyaza yaklaşır
  float grey = dot(c, vec3(0.299, 0.587, 0.114));
  c = mix(vec3(grey), c, look[1].z) * mix(look[2].rgb, look[3].rgb, smoothstep(0.0, 0.75, grey));
  vec3 over = max(c - 0.72, 0.0);
  c = min(c, 0.72) + 0.28 * (1.0 - exp(-over / 0.28));
  vec2 r = vPlace - 0.5;
  c *= 1.0 - look[0].w * smoothstep(0.16, 0.62, dot(r, r) * 1.6);
  gl_FragColor = vec4(c, 1.0);
}";

/// Bütün ekranı kaplayan ince örtü: sis, tipi, kum fırtınası
const VEIL: &str = "\
precision mediump float;
uniform sampler2D noise; uniform vec4 clock;
varying vec2 vPlace; varying vec2 vBlend; varying vec4 vColor;
void main() {
  float a = texture2D(noise, vPlace).r * 0.6 + texture2D(noise, vBlend).g * 0.4;
  gl_FragColor = vColor * smoothstep(0.16, 0.92, a);
}";

#[repr(C)]
#[derive(Clone, Copy)]
pub(crate) struct Vertex {
    pub position: [f32; 2],
    pub place: [f32; 2],
    pub blend: [f32; 2],
    pub color: [u8; 4],
    pub tint: [u8; 4],
    pub shape: [f32; 4],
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
    Glow,
    Swarm,
    Swash,
    /// [`State::form`] numaralı efekt
    Effect,
}

/// Efekt sayısı: 0-7 vuruş ve enerji, 8-15 yerdeki alanlar, 16-19 akan ateş ve su, 24-26 haber yayını
const EFFECTS: usize = 27;
/// Gölgelendirici yuvaları: efektin her türü ayrı ve küçük bir gölgelendiricidir
const SLOTS: usize = Kind::Effect as usize + EFFECTS;
/// Dünyanın ilk karesinden önce hazır olanlar
const FIRST: [Kind; 7] = [
    Kind::Sprite,
    Kind::Form,
    Kind::Skin,
    Kind::Plant,
    Kind::Veil,
    Kind::Glow,
    Kind::Swarm,
];

/// Oyun sürerken kurulma sırası, sondan başa: önce alev, göl ve kıyı, sonra toz, vuruş ve yerdeki alanlar.
/// Haber yayınınınkiler yalnız istenince kurulur.
const LATER: [usize; 23] = [
    25, 24, 23, 22, 21, 19, 18, 29, 20, 15, 10, 16, 17, 13, 27, 28, 11, 12, 6, 14, 9, 4, 26,
];

/// Yuvanın parça gölgelendiricisi
fn fragment(slot: usize) -> String {
    let form = slot.wrapping_sub(Kind::Effect as usize);
    let text = match slot {
        0 => SPRITE,
        1 => FORM,
        2 => SKIN,
        3 => PLANT,
        4 => LAKE,
        5 => VEIL,
        6 => CASCADE,
        7 => GLOW,
        8 => SWARM_FRAGMENT,
        9 => SWASH_LIGHT,
        _ => match form {
            0..=7 => EFFECT_LIGHT,
            8..=15 => GROUND_LIGHT,
            16..=23 => FLOW_LIGHT,
            _ => NEWS_LIGHT,
        },
    };
    let text = raised(text, false);
    if form < EFFECTS {
        // koşullar derlenirken çözülür: ekran kartına yalnız bu türün satırları gider
        format!("#define KIND {form}.0\n{text}")
    } else {
        text
    }
}

/// Çizimin gittiği yüzey
#[derive(Clone, Copy, PartialEq)]
enum Target {
    Scene,
    Light,
    Mirror,
    Screen,
}

#[derive(Clone, Copy, PartialEq)]
struct State {
    kind: Kind,
    /// efektin numarası (öteki türlerde sıfır)
    form: u8,
    texture: u32,
    /// yüzey yönü dokusu; sıfırsa düz çizilir
    relief: u32,
    smooth: bool,
    clip: Option<[i32; 4]>,
    target: Target,
    /// sürünün sırası (öteki çizimlerde sıfır); sürüler birleşmez
    swarm: usize,
    /// ışık katmanındaki karışım (BLOCK): 0 olduğu gibi; ışığın önü saydamlık kanalında tutulur, 1 açar, 2 kapatır; 3 ışığı yalnız açık yere düşürür
    mix: u8,
}

impl State {
    fn slot(&self) -> usize {
        self.kind as usize + self.form as usize
    }
}

struct Batch {
    state: State,
    section: usize,
    bounds: [f32; 4],
    indices: Vec<u16>,
}

pub(crate) struct Program {
    pub id: u32,
    screen: i32,
    /// doğa sayılarının yerleri ([`NATURE_FIELDS`] sırasıyla; programda yoksa -1)
    nature: [i32; NATURE_FIELDS.len()],
}

/// Doğa sayıları: gölgelendiricideki ad, dizideki başlangıç, kaçlık ve kaç tane
const NATURE_FIELDS: [(&std::ffi::CStr, usize, usize, i32); 13] = [
    (c"clock", 3, 4, 1),
    (c"leafA", 7, 3, 1),
    (c"leafB", 10, 3, 1),
    (c"bloom", 13, 3, 1),
    (c"shallow", 16, 3, 1),
    (c"deep", 19, 3, 1),
    (c"sky", 22, 3, 1),
    (c"moon", 25, 4, 1),
    (c"fire", 29, 3, 4),
    (c"pond", 41, 4, 1),
    // SCREEN komutunun ilk sayıları: güneş (yön, güç, lamba gücü), gökten ve yerden gelen ışığın rengi
    (c"sun", NATURE_SIZE, 4, 1),
    (c"above", NATURE_SIZE + 4, 4, 1),
    (c"below", NATURE_SIZE + 8, 4, 1),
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

/// Çizilip sonra doku olarak okunan yüzey
#[derive(Default)]
pub(crate) struct Surface {
    pub frame: u32,
    pub texture: u32,
    pub size: [i32; 2],
}

pub struct Renderer {
    /// yuva sırasıyla ([`State::slot`]); boş olan ilk gerektiğinde ya da sırası gelince kurulur
    programs: Vec<Option<Program>>,
    /// hazırlığın kaçıncı adımında ([`Renderer::prepare`])
    step: usize,
    /// oyun sürerken aralıklarla kurulacak yuvalar, sondan başa
    later: Vec<usize>,
    /// görselin, kaplamanın ve bitkinin kabartmalı eşleri
    relief: Vec<Option<Program>>,
    /// son geçişin türleri, ilk gerektiğinde kurulur: parıltı 1, huzme 2, hız izi 4
    compose: [Option<Pass>; 16],
    bright: Pass,
    blur: Pass,
    cover: u32,
    /// tanelerin köşeleri ve sıraları; ayarların gölgelendiricideki yerleri
    swarm_grains: [u32; 2],
    swarm_places: [i32; 2],
    swarms: Vec<[f32; SWARM_SIZE]>,
    /// SCREEN komutunun sayıları
    look: [f32; LOOK_SIZE],
    composed: bool,
    mirrored: bool,
    mix: u8,
    waves: u32,
    scene: Surface,
    mirror: Surface,
    glow: [Surface; 2],
    /// ekran → gürültü ölçeği ve kayması (3), sonra [`NATURE_FIELDS`]
    nature: [f32; NATURE_SIZE + 12],
    noise: u32,
    vertex_buffer: u32,
    index_buffer: u32,
    ramp: u32,
    rows: HashMap<u64, (u8, u32)>,
    row_owner: Vec<u64>,
    next_row: usize,
    frame: u32,
    light: Surface,
    width: i32,
    height: i32,
    vertices: Vec<Vertex>,
    batches: Vec<Batch>,
    spare: Vec<Vec<u16>>,
    joined: Vec<u16>,
    matrix: [f32; 6],
    clip: Option<[i32; 4]>,
    target: Target,
    points: Vec<Point>,
    left: Vec<u16>,
    triangles: Vec<u16>,
    sides: Vec<[Point; 2]>,
    area: f32,
    /// açılış sineması: ilk çekimde kurulur
    film: Option<Film>,
    shot: Option<Shot>,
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

/// Ekranı kaplayan geçişin programı ve sayılarının yerleri
#[derive(Default)]
pub(crate) struct Pass {
    pub id: u32,
    pub step: i32,
    pub look: i32,
}

/// Çizimin yüzeye nasıl karıştığı ([`State::mix`])
unsafe fn blend(mix: u8) {
    let (color, alpha) = [(1, 1), (0, 1), (0, 1), (1, 0)][mix as usize];
    glColorMask(color, color, color, alpha);
    match mix {
        1 => glBlendFunc(ONE, ONE),
        2 => glBlendFunc(ZERO, ONE_MINUS_SRC_ALPHA),
        3 => glBlendFunc(DST_ALPHA, ONE),
        _ => glBlendFunc(ONE, ONE_MINUS_SRC_ALPHA),
    }
}

/// Parça gölgelendiricisinin kabartmalı eşi: ortak ışık hesabı içine konur
fn raised(fragment: &str, on: bool) -> String {
    let body = fragment.replace("//LIT", if on { RELIEF } else { "" });
    if on {
        format!("#define RELIEF\n{body}")
    } else {
        body
    }
}

pub(crate) unsafe fn program(vertex: &str, fragment: &str) -> Result<Program, String> {
    let id = glCreateProgram();
    let (v, f) = (
        shader(VERTEX_SHADER, vertex)?,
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
    for (unit, name) in [
        c"page", c"ramp", c"noise", c"relief", c"light", c"mirror", c"spill", c"waves",
    ]
    .iter()
    .enumerate()
    {
        glUniform1i(glGetUniformLocation(id, name.as_ptr()), unit as i32);
    }
    Ok(Program {
        id,
        screen: glGetUniformLocation(id, c"screen".as_ptr()),
        nature: NATURE_FIELDS.map(|(name, ..)| glGetUniformLocation(id, name.as_ptr())),
    })
}

pub(crate) unsafe fn cover_pass(fragment: &str) -> Result<Pass, String> {
    let id = program(COVER, &fragment.replace("//TAME", TAME))?.id;
    Ok(Pass {
        id,
        step: glGetUniformLocation(id, c"step".as_ptr()),
        look: glGetUniformLocation(id, c"look".as_ptr()),
    })
}

/// Sürünün değişmeyen köşeleri: her tane dört köşe, dört rastgele sayı ve sıra
fn grains() -> Vec<Vertex> {
    let mut seed = 0x2545_F491u32;
    let mut next = || {
        seed ^= seed << 13;
        seed ^= seed >> 17;
        seed ^= seed << 5;
        (seed & 0xFFFF) as f32 / 65_536.0
    };
    let mut out = Vec::with_capacity(SWARM_LIMIT * 4);
    for i in 0..SWARM_LIMIT {
        let (place, blend) = ([next(), next()], [next(), next()]);
        for position in [[-1.0, -1.0], [1.0, -1.0], [1.0, 1.0], [-1.0, 1.0]] {
            out.push(Vertex {
                position,
                place,
                blend,
                color: [(i * 256 / SWARM_LIMIT) as u8, 0, 0, 0],
                tint: [0; 4],
                shape: [0.0; 4],
            });
        }
    }
    out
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

impl Surface {
    /// Boyu değiştiyse yeniden kurar
    pub unsafe fn fit(&mut self, width: i32, height: i32) {
        let size = [width.max(1), height.max(1)];
        if self.texture != 0 && size == self.size {
            return;
        }
        if self.frame == 0 {
            glGenFramebuffers(1, &mut self.frame);
        }
        if self.texture != 0 {
            glDeleteTextures(1, &self.texture);
        }
        glActiveTexture(TEXTURE_0);
        self.texture = texture(size[0], size[1], LINEAR);
        self.size = size;
        glBindFramebuffer(FRAMEBUFFER, self.frame);
        glFramebufferTexture2D(FRAMEBUFFER, COLOR_ATTACHMENT, TEXTURE_2D, self.texture, 0);
        glBindFramebuffer(FRAMEBUFFER, 0);
    }
}

impl Renderer {
    /// # Safety
    /// Çizim bağlamı bu iş parçacığında etkin olmalıdır; bütün öteki çağrılar da aynı iş parçacığından yapılır.
    pub unsafe fn new() -> Result<Self, String> {
        let mut buffers = [0u32; 5];
        glGenBuffers(5, buffers.as_mut_ptr());
        let send = |kind: u32, buffer: u32, size: usize, data: *const c_void| {
            glBindBuffer(kind, buffer);
            glBufferData(kind, size as isize, data, STATIC_DRAW);
        };
        let corners = grains();
        send(
            ARRAY_BUFFER,
            buffers[2],
            std::mem::size_of_val(&corners[..]),
            corners.as_ptr() as *const c_void,
        );
        let order: Vec<u16> = (0..SWARM_LIMIT as u16)
            .flat_map(|i| [0, 1, 2, 0, 2, 3].map(|c| i * 4 + c))
            .collect();
        send(
            INDEX_BUFFER,
            buffers[4],
            order.len() * 2,
            order.as_ptr() as *const c_void,
        );
        let screen: [f32; 8] = [-1.0, -1.0, 1.0, -1.0, -1.0, 1.0, 1.0, 1.0];
        send(
            ARRAY_BUFFER,
            buffers[3],
            32,
            screen.as_ptr() as *const c_void,
        );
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
        Ok(Self {
            programs: (0..SLOTS).map(|_| None).collect(),
            step: 0,
            later: LATER.to_vec(),
            relief: vec![None, None, None, None],
            compose: Default::default(),
            bright: Pass::default(),
            blur: Pass::default(),
            cover: buffers[3],
            swarm_grains: [buffers[2], buffers[4]],
            swarm_places: [-1; 2],
            swarms: Vec::new(),
            look: [0.0; LOOK_SIZE],
            composed: false,
            mirrored: false,
            mix: 0,
            waves: 0,
            scene: Surface::default(),
            mirror: Surface::default(),
            glow: Default::default(),
            nature: [0.0; NATURE_SIZE + 12],
            noise,
            vertex_buffer: buffers[0],
            index_buffer: buffers[1],
            ramp,
            rows: HashMap::new(),
            row_owner: vec![0; RAMP_ROWS],
            next_row: 0,
            frame: 0,
            light: Surface::default(),
            width: 1,
            height: 1,
            vertices: Vec::with_capacity(16_384),
            batches: Vec::with_capacity(128),
            spare: Vec::new(),
            joined: Vec::with_capacity(32_768),
            matrix: [1.0, 0.0, 0.0, 1.0, 0.0, 0.0],
            clip: None,
            target: Target::Scene,
            points: Vec::new(),
            left: Vec::new(),
            triangles: Vec::new(),
            sides: Vec::new(),
            area: 0.0,
            film: None,
            shot: None,
            counters: Counters::default(),
        })
    }

    /// Hazırlığın bir adımı: bir gölgelendiriciyi kurar ve küçük bir yüzeye bir kez çizdirir; hepsi bitince doğru döner.
    /// Ekran kartı bir gölgelendiriciyi ilk çizimde derler ve o sürede arayüz de bekler: hepsi ilk kareye yığılınca
    /// yavaş telefonda ekran saniyelerce donuyordu. Adımların arasında arayüz kendi karesini çizer.
    /// [raise]: kabartma açık, [glow]: parıltı açık (son geçişin hangi türleri hazırlanacak)
    ///
    /// # Safety
    /// [`Renderer::new`] ile aynı koşul.
    pub unsafe fn prepare(&mut self, raise: bool, glow: bool) -> Result<bool, String> {
        const N: usize = FIRST.len();
        const RAISED: [(usize, &str); 3] = [(0, SPRITE), (2, SKIN), (3, PLANT)];
        // son geçişin düz ve huzmeli türü; hız izi ve sıcak hava ilk gerektiğinde kurulur
        let finals: &[usize] = if glow { &[1, 3] } else { &[0] };
        let step = self.step;
        self.step += 1;
        match step {
            _ if step < FIRST.len() => self.build(FIRST[step] as usize)?,
            _ if step < N + 3 => {
                let (i, text) = RAISED[step - N];
                if raise {
                    let p = program(VERTEX, &raised(text, true))?;
                    let id = p.id;
                    self.relief[i] = Some(p);
                    self.taste(id, false);
                }
            }
            _ if step < N + 5 => {
                let first = step == N + 3;
                let p = cover_pass(if first { BRIGHT } else { BLUR })?;
                self.taste_cover(&p);
                if first {
                    self.bright = p;
                } else {
                    self.blur = p;
                }
            }
            _ if step < N + 5 + finals.len() => {
                let kind = finals[step - N - 5];
                self.build_final(kind);
                if let Some(p) = &self.compose[kind] {
                    self.taste_cover(p);
                }
            }
            _ => return Ok(true),
        }
        Ok(false)
    }

    /// Yuvanın gölgelendiricisini kurar ve ekran kartına derletir
    unsafe fn build(&mut self, slot: usize) -> Result<(), String> {
        let swarm = slot == Kind::Swarm as usize;
        let vertex = if swarm { SWARM_VERTEX } else { VERTEX };
        let p = program(vertex, &fragment(slot))?;
        if swarm {
            self.swarm_places = [c"swarm", c"form"].map(|n| glGetUniformLocation(p.id, n.as_ptr()));
        }
        let id = p.id;
        self.programs[slot] = Some(p);
        self.taste(id, swarm);
        Ok(())
    }

    /// Eksik gölgelendiricileri kare başına en çok bir tane kurar: önce bu karenin istediğini, yoksa arada bir sıradakini.
    /// Gölgelendiricisi henüz hazır olmayan çizim o karede atlanır.
    unsafe fn catch_up(&mut self) {
        let wanted = self
            .batches
            .iter()
            .map(|b| b.state.slot())
            .find(|&i| self.programs[i].is_none());
        let next = wanted.or_else(|| {
            if self.frame % 12 != 0 {
                return None;
            }
            while let Some(i) = self.later.pop() {
                if self.programs[i].is_none() {
                    return Some(i);
                }
            }
            None
        });
        if let Some(i) = next {
            if let Err(e) = self.build(i) {
                eprintln!("gölgelendirici {i} kurulamadı: {e}");
            }
        }
    }

    /// Yeni gölgelendiriciyi küçük bir yüzeye bir kez çizdirir
    unsafe fn taste(&mut self, id: u32, swarm: bool) {
        self.glow[0].fit(8, 8);
        glBindFramebuffer(FRAMEBUFFER, self.glow[0].frame);
        glViewport(0, 0, 8, 8);
        glEnable(BLEND);
        glBlendFunc(ONE, ONE_MINUS_SRC_ALPHA);
        for unit in [4, 5, 3, 0] {
            glActiveTexture(TEXTURE_0 + unit);
            glBindTexture(TEXTURE_2D, self.noise);
        }
        for i in 0..6 {
            glEnableVertexAttribArray(i);
        }
        if swarm {
            let mut v = [0.0; SWARM_SIZE];
            v[19] = 1.0 / SWARM_LIMIT as f32;
            self.fly(&v);
        } else {
            glUseProgram(id);
            // tanelerin köşeleri -1 ile 1 arasındadır: ilk ikisi yüzeyi kaplayan iki üçgen verir
            glBindBuffer(ARRAY_BUFFER, self.swarm_grains[0]);
            glBindBuffer(INDEX_BUFFER, self.swarm_grains[1]);
            glUniform4f(
                glGetUniformLocation(id, c"screen".as_ptr()),
                1.0,
                1.0,
                0.0,
                0.0,
            );
            layout(0);
            glDrawElements(TRIANGLES, 6, UNSIGNED_SHORT, std::ptr::null());
        }
        glFinish();
    }

    unsafe fn taste_cover(&self, pass: &Pass) {
        self.cover_shape();
        glActiveTexture(TEXTURE_0 + 6);
        glBindTexture(TEXTURE_2D, self.noise);
        glActiveTexture(TEXTURE_0);
        self.sweep(pass, self.noise, &self.glow[0], [0.0; 4]);
        glFinish();
    }

    /// Ekranı kaplayan geçişlerin köşe düzeni: karışım kapalı, tek köşe dizisi
    unsafe fn cover_shape(&self) {
        glDisable(SCISSOR_TEST);
        glDisable(BLEND);
        glBindBuffer(ARRAY_BUFFER, self.cover);
        glEnableVertexAttribArray(0);
        for i in 1..6 {
            glDisableVertexAttribArray(i);
        }
        glVertexAttribPointer(0, 2, FLOAT, 0, 8, std::ptr::null());
    }

    /// Son geçişin istenen türü yoksa kurar
    unsafe fn build_final(&mut self, kind: usize) {
        if self.compose[kind].is_some() {
            return;
        }
        let mut text = String::new();
        for (bit, name) in ["BLOOM", "SHAFTS", "STREAK", "HEAT"].iter().enumerate() {
            if kind >> bit & 1 != 0 {
                text += &format!("#define {name}\n");
            }
        }
        match cover_pass(&(text + COMPOSE)) {
            Ok(p) => self.compose[kind] = Some(p),
            Err(e) => eprintln!("son geçiş kurulamadı: {e}"),
        }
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
        self.target = Target::Scene;
        self.composed = false;
        self.mirrored = false;
        (self.mix, self.waves) = (0, 0);
        self.swarms.clear();
        self.shot = None;
        self.area = 0.0;
        self.light.fit(
            self.width / light_divide.max(1),
            self.height / light_divide.max(1),
        );
        let light = self.read(commands);
        self.send(background, light);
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
                    self.target = Target::Light;
                }
                SCREEN => {
                    for v in &mut self.look {
                        *v = r.real();
                    }
                    self.nature[NATURE_SIZE..].copy_from_slice(&self.look[..12]);
                    self.composed = true;
                    self.target = Target::Screen;
                }
                MIRROR => {
                    self.mirrored = true;
                    self.target = if r.whole() != 0 {
                        Target::Mirror
                    } else {
                        Target::Scene
                    };
                }
                SWARM => self.swarm(&mut r),
                NATURE => {
                    for v in &mut self.nature[..NATURE_SIZE] {
                        *v = r.real();
                    }
                }
                WATER => self.water(&mut r, Kind::Lake),
                SWASH => self.water(&mut r, Kind::Swash),
                WAVES => self.waves = r.whole() as u32,
                BLOCK => self.mix = r.whole().clamp(0, 3) as u8,
                MIST => self.mist(&mut r),
                FALL => self.fall(&mut r),
                EFFECT => self.effect(&mut r),
                FILM => {
                    let textures = [r.whole() as u32, r.whole() as u32, r.whole() as u32];
                    let picture = r.whole().max(0) as usize;
                    let mut value = [0.0; film::SIZE];
                    for v in &mut value {
                        *v = r.real();
                    }
                    self.shot = Some(Shot {
                        textures,
                        picture,
                        value,
                    });
                }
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
        if state.target != Target::Light {
            self.area +=
                (bounds[2].min(w) - bounds[0].max(0.0)) * (bounds[3].min(h) - bounds[1].max(0.0));
        }
        let mut section = self.batches.last().map_or(0, |b| b.section);
        if self.vertices.len() + corners.len() > section + SECTION {
            section = self.vertices.len();
        }
        let base = (self.vertices.len() - section) as u16;
        self.vertices.extend_from_slice(corners);
        if state.target == Target::Light {
            // ışık katmanı iki kata kadar parlaklık taşır: yarısı yazılır, son geçişte iki katı okunur
            let from = self.vertices.len() - corners.len();
            for v in &mut self.vertices[from..] {
                for c in &mut v.color[..3] {
                    *c /= 2;
                }
            }
        }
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
            if !apart || b.state.target != state.target {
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
            form: 0,
            texture,
            relief: 0,
            smooth,
            clip: self.clip,
            target: self.target,
            swarm: 0,
            mix: self.mix,
        }
    }

    /// doku, ayar (1 yumuşak, 2 toplamalı, 4 renk ayarı, 8 mevsim boyası, 16 yüzey dokusu, 32 yalnız parlayan yerleri), kaynak (0-1 arası), hedef, renk çarpanı, boya (saydamlığı: gücü), eğim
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
        let relief = if flags & 48 != 0 { r.whole() as u32 } else { 0 };
        // aynalı çizimde yüzeyin yönü de döner
        let mut paint = [tr, tg, tb, ta];
        if relief != 0 && ((s[0] > s[2]) != (self.matrix[0] < 0.0)) {
            if kind == Kind::Sprite {
                form[0] = 1.0;
            } else {
                paint[0] = 255;
            }
        }
        // katı eşya: 2 eklenmiş kar gücü; kar 22 dünya pikseli kalınlığında üst kenara yığılır
        if plant && form[1] >= 2.0 {
            form[1] -= 2.0;
            form[3] = s[1].min(s[3]);
            let tall = (d[3] - d[1]).abs().max(1.0);
            let thick = (tall * 0.28).min(22.0) * (s[3] - s[1]).abs() / tall;
            paint[1] = (thick * 32.0 * 255.0).clamp(1.0, 255.0) as u8;
        }
        if flags & 32 != 0 {
            kind = Kind::Glow;
        }
        let v = |p: Point, u: f32, w: f32| Vertex {
            position: p,
            place: [u, w],
            blend: if plant { self.noise_at(p) } else { shift },
            color: c,
            tint: paint,
            shape: form,
        };
        let corners = [
            v(self.at(d[0] + lean, d[1]), s[0], s[1]),
            v(self.at(d[2] + lean, d[1]), s[2], s[1]),
            v(self.at(d[2], d[3]), s[2], s[3]),
            v(self.at(d[0], d[3]), s[0], s[3]),
        ];
        self.add(
            State {
                relief,
                ..self.state(kind, texture, flags & 1 != 0)
            },
            &corners,
            &[0, 1, 2, 0, 2, 3],
        );
    }

    /// derinlik resmi, ekrandaki kutu, resimdeki kutu
    fn water(&mut self, r: &mut Reader, kind: Kind) {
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
            self.state(kind, texture, true),
            &corners,
            &[0, 1, 2, 0, 2, 3],
        );
    }

    /// dört köşe (sol üst, sağ üst, sağ alt, sol alt), dünya ölçüsünde boyu (en, boy), sırası, türü (0 perde, 1 akan, 2 havuz, 3 alev), saydamlık
    fn fall(&mut self, r: &mut Reader) {
        let (top, low) = (r.four(), r.four());
        let (w, h, order, kind, alpha) = (r.real(), r.real(), r.real(), r.real(), r.real());
        const ROWS: usize = 6;
        let mut corners = Vec::with_capacity((ROWS + 1) * 2);
        let mut triangles = Vec::with_capacity(ROWS * 6);
        for i in 0..=ROWS {
            let k = i as f32 / ROWS as f32;
            for (x, a, b) in [(0.0, 0, 2), (1.0, 2, 0)] {
                let at = |o: usize| top[a + o] + (low[b + o] - top[a + o]) * k;
                corners.push(Vertex {
                    position: self.at(at(0), at(1)),
                    place: [x, k],
                    blend: [x * w / 512.0, (k * h + order * 190.0) / 512.0],
                    color: [255, 255, 255, (alpha.clamp(0.0, 1.0) * 255.0) as u8],
                    tint: [0; 4],
                    shape: [order, kind, 0.0, 0.0],
                });
            }
            if i > 0 {
                let c = (i * 2) as u16;
                triangles.extend([c - 2, c - 1, c + 1, c - 2, c + 1, c]);
            }
        }
        self.add(self.state(Kind::Cascade, 0, true), &corners, &triangles);
    }

    /// orta, yarı en, yarı boy, tohum, tür, an, yön, renk, sıcak renk
    fn effect(&mut self, r: &mut Reader) {
        let ([x, y, w, h], [seed, kind, age, turn]) = (r.four(), r.four());
        let (tone, hot) = (color(r.whole(), false), color(r.whole(), false));
        let corners =
            [(-1.0, -1.0), (1.0, -1.0), (1.0, 1.0), (-1.0, 1.0)].map(|(a, b): (f32, f32)| Vertex {
                position: self.at(x + w * a, y + h * b),
                place: [a * 0.5 + 0.5, b * 0.5 + 0.5],
                blend: [w * 2.0, h * 2.0],
                color: tone,
                tint: hot,
                shape: [seed, kind, age, turn],
            });
        self.add(
            State {
                form: (kind + 0.01).clamp(0.0, EFFECTS as f32 - 1.0) as u8,
                ..self.state(Kind::Effect, 0, true)
            },
            &corners,
            &[0, 1, 2, 0, 2, 3],
        );
    }

    /// Sürü ayarları gölgelendiricideki sırayla gelir; yer ve boylar o anki dönüşümle ekrana çevrilir
    fn swarm(&mut self, r: &mut Reader) {
        let mut v = [0.0f32; SWARM_SIZE];
        for x in &mut v {
            *x = r.real();
        }
        let ([x, y], k) = (self.at(v[0], v[1]), self.scale());
        (v[0], v[1]) = (x, y);
        for i in [2, 3, 4, 5, 9, 10, 11] {
            v[i] *= k;
        }
        if v[21] < 0.5 {
            v[6] *= k;
            v[7] *= k;
        }
        if self.target == Target::Light {
            for i in [12, 13, 14, 16, 17, 18] {
                v[i] *= 0.5;
            }
        }
        self.swarms.push(v);
        // sürü birleşmez; sınırı bütün ekran sayılır ki sonraki çizimler önüne geçmesin
        let state = State {
            swarm: self.swarms.len(),
            ..self.state(Kind::Swarm, 0, true)
        };
        let mut indices = self.spare.pop().unwrap_or_default();
        indices.clear();
        self.batches.push(Batch {
            state,
            section: self.batches.last().map_or(0, |b| b.section),
            bounds: [0.0, 0.0, self.width as f32, self.height as f32],
            indices,
        });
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

    /// Bütün köşeleri tek seferde gönderir ve yüzeyleri sırayla çizer: ışık, suyun aynası, sahne, parıltı, son geçiş, göstergeler.
    unsafe fn send(&mut self, background: i32, light: Option<i32>) {
        self.catch_up();
        let filmed = self.shot.is_some();
        if let Some(shot) = self.shot {
            if self.film.is_none() {
                self.film = Film::new().ok();
            }
            if let Some(film) = &mut self.film {
                film.draw(&shot, [self.width, self.height], self.noise, self.cover);
            }
        }
        self.joined.clear();
        for b in &self.batches {
            self.joined.extend_from_slice(&b.indices);
        }
        let used = |on: &dyn Fn(&State) -> bool| self.batches.iter().any(|b| on(&b.state));
        for (i, text) in [(0, SPRITE), (2, SKIN), (3, PLANT)] {
            if self.relief[i].is_none() && used(&|s| s.relief != 0 && s.kind as usize == i) {
                self.relief[i] = program(VERTEX, &raised(text, true)).ok();
            }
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
        let bind = |unit: u32, id: u32| {
            glActiveTexture(TEXTURE_0 + unit);
            glBindTexture(TEXTURE_2D, id);
        };
        bind(1, self.ramp);
        bind(2, self.noise);
        bind(4, 0);
        bind(5, 0);
        bind(7, self.waves);
        glActiveTexture(TEXTURE_0);
        glDisable(SCISSOR_TEST);
        glEnable(BLEND);
        glBlendFunc(ONE, ONE_MINUS_SRC_ALPHA);
        let whole = [self.width, self.height];
        if filmed {
            // çekimin üstüne yalnız yazılar ve bantlar gelir
            self.composed = false;
            self.pass(Target::Screen, 0, whole, 0);
        } else if !self.composed {
            self.pass(Target::Scene, background, whole, 0);
        } else {
            let scale = self.look[28].clamp(0.4, 1.0);
            let size = whole.map(|v| (v as f32 * scale).round() as i32);
            self.scene.fit(size[0], size[1]);
            self.mirror.fit(whole[0] / 3, whole[1] / 3);
            let half = |argb: i32| (argb >> 1) & 0x7F7F_7F7F;
            self.pass(
                Target::Light,
                half(light.unwrap_or(-1)),
                self.light.size,
                self.light.frame,
            );
            // göl yoksa ayna bir kez boşaltılmış olarak kalır
            if self.mirrored || self.frame < 3 {
                self.pass(Target::Mirror, 0, self.mirror.size, self.mirror.frame);
            }
            bind(4, self.light.texture);
            bind(5, self.mirror.texture);
            glActiveTexture(TEXTURE_0);
            self.pass(Target::Scene, background, self.scene.size, self.scene.frame);
            self.finish();
            self.pass(Target::Screen, 0, whole, 0);
        }
        self.counters = Counters {
            draws: self.batches.len() as u32,
            vertices: self.vertices.len() as u32,
            cover: (self.area * 100.0 / (self.width as f32 * self.height as f32)) as u32,
        };
    }

    /// Ekranı kaplayan bir geçiş
    unsafe fn sweep(&self, pass: &Pass, from: u32, to: &Surface, step: [f32; 4]) {
        glBindFramebuffer(FRAMEBUFFER, to.frame);
        glViewport(0, 0, to.size[0], to.size[1]);
        glUseProgram(pass.id);
        glBindTexture(TEXTURE_2D, from);
        if pass.step >= 0 {
            glUniform4f(pass.step, step[0], step[1], step[2], step[3]);
        }
        glDrawArrays(TRIANGLE_STRIP, 0, 4);
    }

    /// Sahneyi ışıkla birleştirip ekrana yazar
    unsafe fn finish(&mut self) {
        let look = &self.look;
        let bloom = look[12] > 0.01;
        let kind = usize::from(bloom)
            | usize::from(bloom && look[13] > 0.01) << 1
            | usize::from(look[16].abs() + look[17].abs() > 1e-4) << 2
            | usize::from(look[30] > 1e-5) << 3;
        self.build_final(kind);
        self.cover_shape();
        if bloom {
            for g in &mut self.glow {
                g.fit(self.width / 6, self.height / 6);
            }
            let [w, h] = self.glow[0].size.map(|v| v as f32);
            self.sweep(
                &self.bright,
                self.scene.texture,
                &self.glow[0],
                [0.25 / w, 0.25 / h, self.look[29], 0.0],
            );
            for spread in [1.0, 2.2] {
                self.sweep(
                    &self.blur,
                    self.glow[0].texture,
                    &self.glow[1],
                    [spread / w, 0.0, 0.0, 0.0],
                );
                self.sweep(
                    &self.blur,
                    self.glow[1].texture,
                    &self.glow[0],
                    [0.0, spread / h, 0.0, 0.0],
                );
            }
            glActiveTexture(TEXTURE_0 + 6);
            glBindTexture(TEXTURE_2D, self.glow[0].texture);
            glActiveTexture(TEXTURE_0);
        }
        let screen = Surface {
            frame: 0,
            texture: 0,
            size: [self.width, self.height],
        };
        if let Some(p) = &self.compose[kind] {
            glUseProgram(p.id);
            glUniform4fv(p.look, 7, self.look[12..].as_ptr());
            self.sweep(p, self.scene.texture, &screen, [0.0; 4]);
        }
        glEnable(BLEND);
        glBindBuffer(ARRAY_BUFFER, self.vertex_buffer);
        for i in 1..6 {
            glEnableVertexAttribArray(i);
        }
    }

    unsafe fn pass(&self, target: Target, base: i32, size: [i32; 2], surface: u32) {
        glBindFramebuffer(FRAMEBUFFER, surface);
        glViewport(0, 0, size[0], size[1]);
        // birleştirme yapılmayan karede her şey doğrudan ekrana gider
        let mine = |s: &State| s.target == target || !self.composed && s.target != Target::Light;
        if target != Target::Screen {
            let [_, r, g, b] = (base as u32).to_be_bytes().map(|v| v as f32 / 255.0);
            glClearColor(r, g, b, if target == Target::Mirror { 0.0 } else { 1.0 });
            glClear(COLOR_BIT);
        }
        // ekranda y aşağı doğru artar
        let (sx, sy) = (2.0 / self.width as f32, -2.0 / self.height as f32);
        for p in self.programs.iter().chain(&self.relief).flatten() {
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
            if !mine(&b.state) {
                continue;
            }
            let s = b.state;
            let Some(plain) = &self.programs[s.slot()] else {
                continue;
            };
            if last.is_none_or(|l| l.clip != s.clip) {
                match s.clip {
                    Some(c) if target != Target::Light => {
                        let k = size[0] as f32 / self.width as f32;
                        let [x, y, w, h] = c.map(|v| (v as f32 * k) as i32);
                        glEnable(SCISSOR_TEST);
                        glScissor(x, y, w.max(0), h.max(0));
                    }
                    _ => glDisable(SCISSOR_TEST),
                }
            }
            if last.map_or(0, |l| l.mix) != s.mix {
                blend(s.mix);
            }
            if s.kind == Kind::Swarm {
                self.fly(&self.swarms[s.swarm - 1]);
                (last, section) = (
                    Some(State {
                        texture: 0,
                        relief: 0,
                        ..s
                    }),
                    usize::MAX,
                );
                continue;
            }
            if b.section != section {
                section = b.section;
                layout(section);
            }
            let raised = |s: State| {
                s.relief != 0
                    && s.kind != Kind::Glow
                    && self
                        .relief
                        .get(s.kind as usize)
                        .is_some_and(|p| p.is_some())
            };
            if last.is_none_or(|l| l.slot() != s.slot() || raised(l) != raised(s)) {
                let p = match self.relief.get(s.kind as usize) {
                    Some(Some(p)) if raised(s) => p,
                    _ => plain,
                };
                glUseProgram(p.id);
            }
            if s.texture != 0 && last.is_none_or(|l| l.texture != s.texture || l.smooth != s.smooth)
            {
                glBindTexture(TEXTURE_2D, s.texture);
                let filter = if s.smooth { LINEAR } else { NEAREST };
                glTexParameteri(TEXTURE_2D, MIN_FILTER, filter);
                glTexParameteri(TEXTURE_2D, MAG_FILTER, filter);
            }
            if s.relief != 0 && last.is_none_or(|l| l.relief != s.relief) {
                glActiveTexture(TEXTURE_0 + 3);
                glBindTexture(TEXTURE_2D, s.relief);
                glActiveTexture(TEXTURE_0);
            }
            last = Some(s);
            glDrawElements(
                TRIANGLES,
                b.indices.len() as i32,
                UNSIGNED_SHORT,
                (start * 2) as *const c_void,
            );
        }
        blend(0);
        glDisable(SCISSOR_TEST);
    }

    /// Sürüyü çizer: köşeler ekran kartında durur, her karede yalnız 24 sayı gider
    unsafe fn fly(&self, v: &[f32; SWARM_SIZE]) {
        let Some(p) = &self.programs[Kind::Swarm as usize] else {
            return;
        };
        glUseProgram(p.id);
        glUniform4fv(self.swarm_places[0], 6, v.as_ptr());
        let mode = v[23] as i32;
        glUniform4f(
            self.swarm_places[1],
            (mode & 1) as f32,
            (mode >> 1 & 1) as f32,
            0.0,
            0.0,
        );
        glBindBuffer(ARRAY_BUFFER, self.swarm_grains[0]);
        glBindBuffer(INDEX_BUFFER, self.swarm_grains[1]);
        layout(0);
        let count = (v[19].clamp(0.0, 1.0) * SWARM_LIMIT as f32).ceil() as i32;
        glDrawElements(TRIANGLES, count * 6, UNSIGNED_SHORT, std::ptr::null());
        glBindBuffer(ARRAY_BUFFER, self.vertex_buffer);
        glBindBuffer(INDEX_BUFFER, self.index_buffer);
    }
}

/// Köşelerin dizilişi: [`section`]. köşeden başlar
pub(crate) unsafe fn layout(section: usize) {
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

pub(crate) unsafe fn uniform(id: u32, name: &std::ffi::CStr) -> i32 {
    glGetUniformLocation(id, name.as_ptr())
}
