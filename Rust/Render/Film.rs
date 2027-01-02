//! Sinema ressamı: açılışın çizimlerini canlı sahneye çevirir. Her resmin kişisiz arkası, kişileri ve derinlik haritası vardır.
//! Kamera derinlikte gezinir, ışıklar yüzeyi yeniden aydınlatır, yağmur damlası düştüğü yere çarpar, halka halka yayılır, ıslak yol
//! gördüğünü yansıtır, kameranın camına vuran damla yavaşça süzülüp iz bırakır.
//! Ölçü: resmin eni 1, yüksekliği 0,5625; y aşağı doğru artar. Yakınlık 0 (ufuk) ile 1 (kameranın dibi) arasındadır.
use crate::acting::{self, Doll, Face, Head, Hit, Key, Stance, Strand, FACE, REST};
use crate::graphics::*;
use crate::renderer::{cover_pass, layout, program, uniform, Pass, Surface, Vertex, BLUR};
use std::f32::consts::{PI, TAU};
use std::ffi::c_void;

const LAYOUT: &str = include_str!("Film.txt");
const TALL: f32 = 0.5625;
/// Çekimin sayıları: 0 saat, 1-2 çerçevenin ortası, 3 eni, 4-5 kayma, 6 derinliğe dalma, 7 kaymanın durduğu yakınlık, 8 odağın yakınlığı,
/// 9 elde tutma, 10 odak dışı bulanıklık, 11 şimşek, 12 camdaki damla, 13 televizyon, 14 yağmur, 15-18 perde rengi ve örtüsü, 19 ayar,
/// 20 ağzın açıklığı, 21 dudağın gerilmesi (eksi: büzülmesi), 22 dudakların birleşmesi, 23 dişin dudağa değmesi, 24 vurgu, 25 sahnenin saati, 26 yatma (derece), 27 parlama kısık
pub const SIZE: usize = 28;
const LAMPS: usize = 6;
const FALLING: usize = 420;
const RINGS: usize = 260;
const GRAINS: usize = 760;

const HEAD: &str = "\
#ifdef GL_FRAGMENT_PRECISION_HIGH
precision highp float;
#else
precision mediump float;
#endif
uniform sampler2D page; uniform sampler2D noise; uniform sampler2D relief; uniform sampler2D light; uniform sampler2D mirror;
uniform vec4 frame; uniform vec4 view; uniform vec4 eye; uniform vec4 haze; uniform vec4 base; uniform vec4 rain;
uniform vec4 lamp[6]; uniform vec4 tone[6]; uniform vec4 turn;
vec4 map(vec2 s) { return texture2D(relief, vec2(s.x, s.y * 1.7777778)); }
// lambalar döngüsüz yazılır: dalın içindeki sayaçla dizi okumak bazı sürücüleri çökertir
vec3 lit1(vec4 l, vec4 c, vec2 s, float d, vec3 n) {
  vec3 v = vec3(l.xy - s, (l.z - d) * 0.35);
  float a = max(0.0, 1.0 - dot(v, v) * l.w);
  return c.rgb * a * a * (0.40 + 0.60 * max(0.0, dot(n, normalize(v + vec3(0.0, 0.0, 0.02)))));
}
vec3 lit(vec2 s, float d, vec3 n) {
  vec3 sum = lit1(lamp[0], tone[0], s, d, n) + lit1(lamp[1], tone[1], s, d, n) + lit1(lamp[2], tone[2], s, d, n) + lit1(lamp[3], tone[3], s, d, n);
#ifndef WEAK
  sum += lit1(lamp[4], tone[4], s, d, n) + lit1(lamp[5], tone[5], s, d, n);
#endif
  return sum;
}
vec3 scatter1(vec4 l, vec4 c, vec2 s) { vec2 v = l.xy - s; return max(c.rgb, 0.0) * c.w * exp(-dot(v, v) * l.w * 5.0); }
vec3 scatter(vec2 s) {
  vec3 sum = scatter1(lamp[0], tone[0], s) + scatter1(lamp[1], tone[1], s) + scatter1(lamp[2], tone[2], s) + scatter1(lamp[3], tone[3], s);
#ifndef WEAK
  sum += scatter1(lamp[4], tone[4], s) + scatter1(lamp[5], tone[5], s);
#endif
  return sum;
}
float mist(vec2 p, float d) {
  float t = eye.z;
  float a = texture2D(noise, p * vec2(1.1, 2.3) + vec2(t * 0.011, t * 0.002)).r;
  float b = texture2D(noise, p * vec2(2.7, 4.9) - vec2(t * 0.017, 0.0)).g;
  return haze.a * pow(1.0 - d, 1.4) * (0.35 + 1.1 * a * b + 0.25 * a);
}
";

/// Sahnenin arkası: derinlikte gezinme, ışık, alev, ıslak zemin, yansıma, sis ve uzaktaki yağmur
const STAGE: &str = "\
varying vec2 vPlace;
vec3 take(vec2 s) { return texture2D(page, vec2(s.x, s.y * 1.7777778)).rgb; }
// lambanın ıslak yerdeki uzun parıltısı
vec3 glint1(vec4 l, vec4 c, vec2 s, float shift, float shake) {
  float x = s.x + shift - l.x, y = max(s.y - l.y, 0.0);
  return max(c.rgb, 0.0) * step(0.00001, y) * exp(-x * x * 2600.0 / (1.0 + y * 9.0)) * exp(-y * 5.5) * shake;
}
void main() {
  float t = eye.z;
  vec2 o = vec2(vPlace.x - 0.5, 0.5 - vPlace.y) * frame.zw; vec2 p = frame.xy + vec2(o.x * turn.x - o.y * turn.y, o.x * turn.y + o.y * turn.x);
  vec2 lean = view.xy - view.z * (p - eye.xy);
  vec2 s = p; vec4 m = vec4(0.0);
  for (int i = 0; i < STEPS; i++) { m = map(s); s = p + (m.r - view.w) * lean; }
  float d = m.r;
  // rüzgâr: ağaç tepeleri ağır ağır salınır
  float high = smoothstep(0.42, 0.06, s.y) * (1.0 - m.g);
  s.x += base.a * high * (sin(t * 0.9 + s.x * 11.0) + 0.5 * sin(t * 1.7 + s.y * 23.0)) * (0.3 + d);
  vec3 c = take(s);
  // alev: sıcak renkli yer yukarı doğru akar ve titrer
  float hot = 0.0;
  if (rain.w > 0.0) {
    vec3 below = take(s + vec2(0.0, 0.010));
    hot = smoothstep(0.30, 0.75, max(c.r - c.b, below.r - below.b) * max(c.r, below.r) + 0.25 * below.g) * rain.w;
    vec2 flow = vec2(texture2D(noise, s * vec2(5.0, 3.6) + vec2(0.0, t * 0.55)).r, texture2D(noise, s * vec2(9.0, 6.0) + vec2(0.3, t * 0.95)).g) - 0.5;
    vec2 to = s + vec2(flow.x * 0.016 + flow.y * 0.010, abs(flow.y) * 0.030 + flow.x * 0.012) * hot;
    c = take(to) * (1.0 + hot * (0.55 * flow.x + 0.45 * flow.y + 0.10));
  }
  vec2 e = vec2(0.0016, 0.0);
  float dx = map(s + e.xy).r - map(s - e.xy).r, dy = map(s + e.yx).r - map(s - e.yx).r;
#ifdef WEAK
  float gx = 0.0, gy = 0.0;
#else
  float gx = dot(take(s + e.xy * 0.7) - take(s - e.xy * 0.7), vec3(0.333)), gy = dot(take(s + e.yx * 0.7) - take(s - e.yx * 0.7), vec3(0.333));
#endif
  vec3 n = normalize(vec3(-dx * 9.0 - gx * 1.3, -dy * 9.0 - gy * 1.3, 1.0));
  vec3 sum = lit(s, d, n);
  c *= base.rgb + sum * (1.0 - 0.7 * hot);
  // ıslak zemin
  float wet = m.g * eye.w;
  if (wet > 0.01) {
    vec4 r = texture2D(light, vPlace);
    vec2 wave = r.rg - r.ba;
    vec2 calm = vec2(texture2D(noise, s * vec2(4.0, 15.0) + vec2(t * 0.03, t * 0.02)).r, texture2D(noise, s * vec2(6.0, 21.0) - vec2(t * 0.025, 0.0)).g) - 0.5;
    float pool = smoothstep(0.34, 0.62, texture2D(noise, s * vec2(3.1, 9.0) + 0.37).b);
    vec2 bend = wave * vec2(0.030, 0.050) + calm * vec2(0.0028, 0.0060) * (1.3 - pool);
    vec2 up = vec2(s.x, s.y - m.b) + bend;
    vec3 back = (take(up) * 0.4 + take(up + vec2(0.0, 0.006 + 0.010 * (1.0 - pool))) * 0.3 + take(up - vec2(0.0, 0.006 + 0.010 * (1.0 - pool))) * 0.3) * base.rgb;
    float far = smoothstep(0.95, 0.35, d);
    float shift = bend.x * 1.6, shake = 0.55 + 0.9 * abs(calm.x + wave.y * 1.5);
    vec3 glint = glint1(lamp[0], tone[0], s, shift, shake) + glint1(lamp[1], tone[1], s, shift, shake) + glint1(lamp[2], tone[2], s, shift, shake) + glint1(lamp[3], tone[3], s, shift, shake);
#ifndef WEAK
    glint += glint1(lamp[4], tone[4], s, shift, shake) + glint1(lamp[5], tone[5], s, shift, shake);
#endif
    c = mix(c, c * 0.55 + back * 0.95, wet * (0.38 + 0.34 * pool + 0.20 * far)) + glint * wet * 0.42;
    c += (base.rgb * 0.10 + sum * 0.06) * wet * clamp(-wave.y * 2.2, -0.4, 1.0);
  }
  vec3 air = haze.rgb * (1.0 + rain.z * 1.6) + scatter(s);
  c = mix(c, air, clamp(mist(p, d), 0.0, 0.92));
  if (rain.x > 0.0) {
    // uzaktaki yağmur: iki perde, yakın eşyanın arkasında kalır
    vec2 q = vec2(p.x + p.y * rain.y, p.y);
    float one = texture2D(noise, vec2(q.x * 9.0, q.y * 0.55 - t * 1.30)).r, two = texture2D(noise, vec2(q.x * 15.0 + 0.4, q.y * 0.8 - t * 1.75)).g;
    float fall = smoothstep(0.70, 0.98, one) * smoothstep(0.55, 0.20, d) + 0.7 * smoothstep(0.74, 0.98, two) * smoothstep(0.35, 0.08, d);
    c += (haze.rgb * 0.55 + scatter(s) * 1.2 + rain.z * 0.3) * fall * rain.x * 0.34;
  }
  c += c * rain.z * vec3(1.5, 1.7, 2.1) * (0.35 + 0.65 * smoothstep(-0.25, 0.35, -n.y));
  gl_FragColor = vec4(c, abs(d - haze_focus()) );
}";

/// Kişiler: kendi ışığı ve kenar ışığı; ıslak zemindeki yansıması; ağız ve göz kapağı
const ACTOR_VERTEX: &str = "\
attribute vec2 position; attribute vec2 place; attribute vec2 blend; attribute vec4 color; attribute vec4 tint; attribute vec4 shape;
varying vec2 vPlace; varying vec2 vBlend; varying vec4 vColor; varying vec4 vShape; varying vec2 vView; varying vec2 vPage;
uniform vec4 frame; uniform vec4 turn;
void main() {
  vPlace = place; vBlend = blend; vColor = color; vShape = shape; vView = position;
  vec2 o = position - frame.xy; vec2 q = vec2(o.x * turn.x + o.y * turn.y, o.y * turn.x - o.x * turn.y) / frame.zw; vPage = vec2(q.x + 0.5, 0.5 - q.y);
  gl_Position = vec4(q.x * 2.0, -q.y * 2.0, 0.0, 1.0);
}";

const ACTOR: &str = "\
varying vec2 vPlace; varying vec2 vBlend; varying vec4 vColor; varying vec4 vShape; varying vec2 vView; varying vec2 vPage;
uniform vec4 only;
// kişinin lambaya bakan kenarı parlar
vec3 rim1(vec4 l, vec4 c, vec2 at, vec2 e, float solid) {
  vec2 v = l.xy - vBlend; float a = max(0.0, 1.0 - dot(v, v) * l.w * 0.8);
  return max(c.rgb, 0.0) * a * max(0.0, solid - texture2D(mirror, at + normalize(v + 0.0001) * e * 2.6).a);
}
void main() {
  float d = vShape.x;
  vec2 at = vPlace; float show = vShape.z;
  if (vShape.y > 0.5) {
    vec4 m = map(vView + (d - view.w) * (view.xy - view.z * (vView - eye.xy)));
    vec4 r = texture2D(light, vPage);
    vec2 calm = vec2(texture2D(noise, vView * vec2(4.0, 15.0) + eye.z * 0.03).r, 0.5) - 0.5;
    at += (r.rg - r.ba) * vec2(0.055, 0.05) + calm * vec2(0.010, 0.0);
    show *= m.g * eye.w * (0.62 - 0.45 * vShape.w);
  }
#ifdef FACE
  at = act(at);
  vec4 c = texture2D(mirror, at);
  c.rgb = mix(c.rgb * dark, hollow.rgb * c.a, hollow.a);
#else
  vec4 c = texture2D(mirror, at);
#endif
  if (only.x > 0.5) { if (c.a * show < 0.5) discard; gl_FragColor = vec4(abs(d - haze_focus())); return; }
  if (c.a * show < 0.004) discard;
  vec3 col = c.rgb / max(c.a, 0.02);
  vec2 e = only.zw;
  vec3 left = texture2D(mirror, at - vec2(e.x, 0.0)).rgb, top = texture2D(mirror, at - vec2(0.0, e.y)).rgb;
  vec3 n = normalize(vec3(dot(left - c.rgb, vec3(0.5)), dot(top - c.rgb, vec3(0.5)), 1.0));
  vec3 sum = lit(vBlend, d, n);
  vec3 rim = rim1(lamp[0], tone[0], at, e, c.a) + rim1(lamp[1], tone[1], at, e, c.a) + rim1(lamp[2], tone[2], at, e, c.a);
  // kumaşın kıvrımı: dalganın ışığa dönen yüzü açılır
  col *= 0.40 + 1.20 * vColor.r;
  col = col * (base.rgb + sum) + rim * (0.35 + 0.65 * col) * 0.9;
  col += col * rain.z * vec3(1.5, 1.7, 2.1) * (0.4 + 0.6 * max(0.0, c.a - texture2D(mirror, at - vec2(0.0, e.y * 3.0)).a));
  vec3 air = haze.rgb * (1.0 + rain.z * 1.6) + scatter(vBlend);
  col = mix(col, air, clamp(mist(vView, d), 0.0, 0.92));
  float a = c.a * show;
  gl_FragColor = vec4(col * a, a);
}";

/// Çizimdeki televizyonun sağa doğru alçalması
const SLANT: f32 = 0.085;

/// Küçük şeyler: yağmur çizgisi, sıçrama tacı, kıvılcım, kül, toz, duman, gölge, televizyon karıncası, ışık huzmesi
const BIT: &str = "\
varying vec2 vPlace; varying vec2 vBlend; varying vec4 vColor; varying vec4 vShape; varying vec2 vView; varying vec2 vPage;
float hash(vec2 p) { return fract(sin(dot(p, vec2(12.9898, 78.233))) * 43758.5453); }
void main() {
  float kind = vShape.x, seed = vShape.y, age = vShape.z;
  vec2 p = vPlace; float a = 0.0; vec3 c = vColor.rgb;
  if (kind < 0.5) { a = (1.0 - p.x * p.x) * smoothstep(-1.0, 0.6, p.y) * smoothstep(1.0, 0.85, p.y); }
  else if (kind < 1.5) {
    float h = 1.0 - (age * 2.0 - 1.0) * (age * 2.0 - 1.0), y = 1.0 - p.y;
    float jet = pow(abs(cos(p.x * 6.3 + seed * 9.0)), 5.0) * (0.55 + 0.45 * hash(vec2(floor(p.x * 2.0 + seed * 9.0), seed)));
    float top = 2.0 * h * (0.22 + 0.78 * jet) * (1.0 - 0.55 * p.x * p.x);
    float wall = smoothstep(top, top - 0.35, y) * smoothstep(1.0, 0.86, abs(p.x));
    a = wall * (0.30 + 0.70 * smoothstep(top - 0.55, top - 0.10, y)) * (1.0 - age);
  }
  else if (kind < 2.5) { float r = dot(p, p); a = max(0.0, 1.0 - r); a = a * a; c += smoothstep(0.35, 0.0, r) * 0.6 * vColor.rgb; }
  else if (kind < 3.5) { a = smoothstep(1.0, 0.55, max(abs(p.x + p.y * 0.3), abs(p.y))); }
  else if (kind < 4.5) {
    float r = length(p); float w = texture2D(noise, p * 0.16 + vec2(seed, seed * 1.7 - age * 0.10)).r * 0.65 + texture2D(noise, p * 0.37 - vec2(seed, age * 0.16)).g * 0.35;
    a = smoothstep(0.24, 0.80, w * 1.15 + 0.45 - r * 0.62) * smoothstep(1.0, 0.35, r); c += scatter(vBlend) * 0.5;
  }
  else if (kind < 5.5) { float r = length(p); a = smoothstep(1.0, 0.0, r); a *= a; }
  else if (kind < 6.5) {
    vec2 g = floor(vPlace * vec2(74.0, 58.0)); float h = hash(g + floor(eye.z * 24.0) * 7.0);
    float roll = smoothstep(0.25, 0.0, abs(fract(vPlace.y * 0.5 + eye.z * 0.31) - 0.5)) * 0.5;
    c *= 0.30 + 0.85 * h + roll; vec2 q = p * p; q *= q; a = smoothstep(1.0, 0.72, dot(q, vec2(1.0)));
  }
  else if (kind < 7.5) { float far = p.y * 0.5 + 0.5; float w = 0.16 + 0.84 * far; a = smoothstep(w, w * 0.15, abs(p.x)) * (1.0 - far) * (1.0 - far); a *= 0.65 + 0.7 * texture2D(noise, vView * vec2(3.0, 5.0) + vec2(eye.z * 0.03, 0.0)).r; }
  else if (kind < 8.5) {
    // alev topu: içi ak sarı, dışı kızıl; soğudukça karnabahar gibi kabaran, ışık alan dumana döner
    float lobe = texture2D(noise, normalize(p + 0.001) * 0.11 + vec2(seed * 7.3, seed * 2.9 + age * 0.05)).g;
    float r = length(p) * (1.0 + 1.5 * clamp(lobe - 0.32, 0.0, 0.5)); vec2 q = p * 0.34 + vec2(seed * 3.1, seed * 5.7 - age * 0.26);
    q += (texture2D(noise, q * 1.3 + 0.21).rg - 0.5) * 0.17;
    float big = 1.0 - abs(texture2D(noise, q).r * 2.0 - 1.0), mid = 1.0 - abs(texture2D(noise, q * 2.7 + 0.4).g * 2.0 - 1.0);
    float small = 1.0 - abs(texture2D(noise, q * 6.3 - 0.2).r * 2.0 - 1.0), dust = texture2D(noise, q * 14.0 + 0.1).g;
    float old = smoothstep(0.35, 0.80, age), w = big * (0.44 + 0.12 * old) + mid * (0.29 + 0.03 * old) + (small * 0.18 + dust * 0.09) * (1.0 - 0.8 * old);
    float body = 1.00 - r * (1.02 + 0.13 * age) + (w - 0.60) * 1.7 - age * age * 0.75;
    a = smoothstep(0.05, 0.34, body) * smoothstep(1.0, 0.88, r);
    float heat = clamp(body * 0.95 + (w - 0.60) * 1.5 + 0.62 - age * 2.3, 0.0, 1.6);
    float swell = clamp((mid - 0.5) * 0.8 + (small - 0.5) * 0.7 * (1.0 - 0.7 * old) + (big - 0.5) * 0.5 + 0.55, 0.0, 1.3);
    c = mix(vec3(0.055, 0.046, 0.046), haze.rgb * 0.30 + vec3(0.175, 0.150, 0.145), 0.25 + 0.55 * age) * (0.30 + 1.05 * swell) + scatter(vBlend) * (0.10 + 0.22 * swell);
    c = mix(c, vec3(0.55, 0.10, 0.025), smoothstep(0.05, 0.40, heat));
    c = mix(c, vec3(1.15, 0.42, 0.09), smoothstep(0.35, 0.80, heat)); c = mix(c, vec3(1.9, 1.45, 0.75), smoothstep(0.80, 1.45, heat));
    a *= 1.0 - smoothstep(0.72, 1.0, age);
  }
  else if (kind < 9.5) {
    // camın ardındaki gölge: yürüyen biri
    float walk = sin(age * 5.2 + seed * 9.0); vec2 q = vec2(p.x * 0.62 + 0.03 * walk * (1.0 - p.y), p.y);
    float hd = length((q - vec2(0.03 * walk, -0.72)) * vec2(1.25, 1.0)) - 0.135;
    float bd = length(vec2(max(abs(q.x) - 0.07, 0.0), max(abs(q.y + 0.18) - 0.26, 0.0))) - 0.15;
    float l1 = length(vec2(q.x - 0.09 - 0.09 * walk * (q.y - 0.1), max(abs(q.y - 0.55) - 0.42, 0.0))) - 0.065;
    float l2 = length(vec2(q.x + 0.09 + 0.09 * walk * (q.y - 0.1), max(abs(q.y - 0.55) - 0.42, 0.0))) - 0.065;
    float arm = length(vec2(abs(q.x) - 0.25 - 0.05 * walk * sign(q.x), max(abs(q.y + 0.10) - 0.30, 0.0))) - 0.045;
    a = smoothstep(0.10, -0.05, min(min(min(hd, bd), min(l1, l2)), arm));
  }
  else if (kind < 10.5) { a = pow(max(0.0, 1.0 - p.x * p.x), 2.0) * smoothstep(-1.0, 0.7, p.y) * smoothstep(1.0, 0.92, p.y); c = mix(c, vec3(1.5), a * a * 0.8); }
  else if (kind < 11.5) {
    // jet: burnu aşağıda (p.y = 1) ok biçimi
    float y = p.y * 0.5 + 0.5, x = abs(p.x), h = 0.0;
    h = max(h, step(x, 0.10 * smoothstep(1.0, 0.72, y)) * step(0.02, y));
    h = max(h, step(x, 0.92 * smoothstep(0.66, 0.24, y)) * step(0.20, y) * step(y, 0.66));
    h = max(h, step(x, 0.36 * smoothstep(0.20, 0.03, y)) * step(0.0, y) * step(y, 0.18));
    a = h;
  }
  else if (kind < 12.5) { float r = length(p); a = exp(-r * r * 9.0) + 0.55 * exp(-abs(p.y) * 34.0) * exp(-abs(p.x) * 2.6) + 0.20 * exp(-abs(p.x) * 40.0) * exp(-abs(p.y) * 5.0); a *= smoothstep(1.0, 0.6, r); c += exp(-r * r * 40.0) * 1.2; }
  else {
    float h = min(p.y + 0.9, 0.95 - p.y - abs(p.x) * 1.9); a = smoothstep(0.0, 0.08, h); c = c * (0.35 + 0.9 * smoothstep(0.16, 0.0, h) + 0.5 * smoothstep(0.1, 0.0, abs(p.x - p.y * 0.4)));
  }
  a *= vColor.a;
  gl_FragColor = vec4(c * a, a * vShape.w);
}";

/// Su halkası: sönen dalga demeti; eğim artı ve eksi olarak ayrı kanallara toplanır, halkalar gerçekten üst üste biner
const RING: &str = "\
precision mediump float;
varying vec2 vPlace; varying vec2 vBlend; varying vec4 vColor; varying vec4 vShape; varying vec2 vView; varying vec2 vPage;
void main() {
  float r = length(vPlace), age = vShape.x, x = (r - age * 0.92) * vShape.y;
  float w = sin(x * 3.1) * exp(-x * x * 0.55) * vColor.a * smoothstep(1.0, 0.8, r);
  vec2 n = vPlace / max(r, 0.03) * w;
  gl_FragColor = vec4(max(n, 0.0), max(-n, 0.0));
}";

/// Kameranın camındaki damla: eğim (rg), kalınlık (b), örtü (a)
const DROP: &str = "\
precision mediump float;
varying vec2 vPlace; varying vec2 vBlend; varying vec4 vColor; varying vec4 vShape; varying vec2 vView; varying vec2 vPage;
void main() {
  vec2 p = vPlace; float a; vec2 n;
  if (vShape.x < 0.5) {
    p.x *= 1.0 + 0.22 * max(0.0, -p.y) * vShape.y; float r = dot(p, p);
    a = smoothstep(1.0, 0.80, r); n = p * (0.35 + 0.65 * r);
  } else { a = smoothstep(1.0, 0.35, abs(p.x)) * smoothstep(1.0, 0.0, abs(p.y)) * 0.55; n = vec2(p.x * 0.42, 0.0); }
  a *= vColor.a;
  gl_FragColor = vec4((n * 0.5 + 0.5) * a, (1.0 - dot(p, p) * 0.5) * a, a);
}";

/// Parıltının kaynağı
const SHINE: &str = "\
precision mediump float;
uniform sampler2D page; uniform vec4 step;
varying vec2 vPlace;
vec3 take(vec2 at) { vec3 c = texture2D(page, at).rgb; return c * smoothstep(step.z, step.z + 0.40, max(c.r, max(c.g, c.b))); }
void main() { gl_FragColor = vec4((take(vPlace + step.xy) + take(vPlace - step.xy) + take(vPlace + vec2(step.x, -step.y)) + take(vPlace + vec2(-step.x, step.y))) * 0.25, 1.0); }";

/// Son geçiş: mercek, camdaki damlalar, odak, parıltı, film rengi, gren, televizyon ve karartma
const LAST: &str = "\
#ifdef GL_FRAGMENT_PRECISION_HIGH
precision highp float;
#else
precision mediump float;
#endif
uniform sampler2D page; uniform sampler2D noise; uniform sampler2D spill; uniform sampler2D waves;
uniform vec4 look[9];
varying vec2 vPlace;
float hash(vec2 p) { return fract(sin(dot(p, vec2(12.9898, 78.233))) * 43758.5453); }
// kameranın camındaki çatlak: çarpılan yerden çıkan çizgiler ve aralarındaki halkalar; xy kayma, z çizginin parlaklığı
vec3 crack(vec4 k, vec2 at) {
  vec2 v = (at - k.xy) * vec2(look[0].x, 1.0); float r = length(v) / max(k.z, 0.001);
  if (r > 1.0) return vec3(0.0);
  float n = 15.0, a = (atan(v.y, v.x) / 6.28318 + 0.5) * n + 0.35 * sin(r * 9.0 + k.w) * r;
  float i = floor(a), f = fract(a), h0 = hash(vec2(mod(i, n), k.w)), h1 = hash(vec2(mod(i + 1.0, n), k.w));
  float lo = f - 0.28 * h0, hi = 1.0 - f + 0.28 * h1, wide = r * 6.28318 / n * k.z;
  float line = max(smoothstep(0.0024, 0.0, abs(lo) * wide) * step(r, 0.35 + 0.65 * h0), smoothstep(0.0024, 0.0, abs(hi) * wide) * step(r, 0.35 + 0.65 * h1));
  float ring = 0.0, cell = 0.0;
  float b1 = 0.16 + 0.10 * h0, b2 = 0.36 + 0.16 * h1, b3 = 0.62 + 0.20 * h0;
  ring = max(smoothstep(0.0026, 0.0, abs(r - b1 - 0.05 * f) * k.z), max(smoothstep(0.0024, 0.0, abs(r - b2 + 0.06 * f) * k.z) * step(0.25, h1), smoothstep(0.0022, 0.0, abs(r - b3 - 0.05 * f) * k.z) * step(0.55, h0)));
  cell = i + 20.0 * (step(b1, r) + step(b2, r) + step(b3, r));
  vec2 off = vec2(hash(vec2(cell, 3.0 + k.w)), hash(vec2(cell, 7.0 + k.w))) - 0.5;
  return vec3(off * 0.022 * (1.0 - r), max(line, ring) * (1.0 - r * 0.7) + 0.5 * smoothstep(0.07, 0.0, r));
}
vec3 focus(vec2 at, float far) {
  vec4 c = texture2D(page, at);
#ifdef FOCUS
  float r = clamp((c.a - 0.05) * far, 0.0, 1.0);
  if (r > 0.04) {
    vec2 k = vec2(1.0, look[0].x) * 0.0062 * r; vec4 sum = vec4(c.rgb, 1.0);
    for (int i = 0; i < 12; i++) {
      float f = float(i); float q = sqrt((f + 0.5) / 12.0), b = f * 2.39996;
      vec4 s = texture2D(page, at + vec2(cos(b), sin(b)) * q * k);
      float w = 0.15 + clamp((s.a - 0.05) * far, 0.0, 1.0); w *= 1.0 + 1.6 * dot(s.rgb, vec3(0.333)); sum += vec4(s.rgb * w, w);
    }
    return sum.rgb / sum.a;
  }
#endif
  return c.rgb;
}
void main() {
  float t = look[0].y, tv = min(look[0].z, 1.0), cut = clamp(look[0].z - tv, 0.0, 1.0), far = look[0].w;
  vec2 at = vPlace; vec2 q = at - 0.5;
  if (tv > 0.0) { at = 0.5 + q * (1.0 + tv * 0.035 * dot(q, q) * 4.0); at.x += tv * 0.0016 * (hash(vec2(floor(at.y * 240.0), floor(t * 24.0))) - 0.5); }
  vec4 g = texture2D(waves, vPlace);
  vec2 n = g.a > 0.02 ? (g.rg / g.a * 2.0 - 1.0) : vec2(0.0);
  vec2 bent = at - vec2(n.x / look[0].x, -n.y) * 0.13 * g.a;
  // basınç dalgası: halka görüntüyü dışarı büker
  if (look[4].w > 0.0) { vec2 v = (bent - look[4].xy) * vec2(look[0].x, 1.0); float r = length(v), w = (r - look[4].z) * 9.0; bent -= v / max(r, 0.01) * exp(-w * w) * look[4].w * vec2(1.0 / look[0].x, 1.0); }
  vec3 glass = vec3(0.0);
  if (look[6].z > 0.0) { glass = crack(look[6], vPlace); if (look[7].z > 0.0) { vec3 two = crack(look[7], vPlace); glass = vec3(glass.xy + two.xy, max(glass.z, two.z)); } bent += glass.xy; }
#ifdef MOVE
  // hızlı kamerada her kare kendi yolu boyunca yayılır
  vec3 c = vec3(0.0); vec2 path = look[5].xy + (bent - 0.5) * look[5].z; float from = hash(vPlace * vec2(531.0, 877.0) + fract(t));
  for (int i = 0; i < 10; i++) c += texture2D(page, bent + path * ((float(i) + from) / 10.0 - 0.5)).rgb;
  c *= 0.1;
#else
  vec3 c = focus(bent, far * (1.0 - g.a));
#endif
#ifndef MOVE
  float split = 0.0011 * dot(q, q) * 4.0 + tv * 0.0012;
  c.r = mix(c.r, texture2D(page, bent + vec2(split, 0.0)).r, 0.6 * step(far * (texture2D(page, at).a - 0.05), 0.04));
  c.b = mix(c.b, texture2D(page, bent - vec2(split, 0.0)).b, 0.6 * step(far * (texture2D(page, at).a - 0.05), 0.04));
#endif
  // damlanın kenarı kararır, üstünde küçük bir ışık durur
  float edge = dot(n, n) * g.a;
  c *= 1.0 - 0.38 * smoothstep(0.50, 1.0, edge);
  c += g.a * smoothstep(0.24, 0.0, length(n - vec2(-0.34, 0.42))) * (0.16 + c * 1.1);
  c += texture2D(spill, bent).rgb * look[2].w;
  c = c * (1.0 - 0.25 * glass.z) + glass.z * (0.14 + c * 0.9);
  c += look[8].rgb * (0.10 + c * 1.3) * look[8].w;
  // film rengi: gölgeye ve ışığa ayrı ton, sonra yumuşak omuz
  float grey = dot(c, vec3(0.299, 0.587, 0.114));
  c = mix(vec3(grey), c, look[1].w);
  c = c * mix(look[1].rgb, look[2].rgb, smoothstep(0.05, 0.75, grey));
  c = c * (1.0 + c * 0.18) / (1.0 + c * c * 0.16);
  c *= 1.0 - 0.52 * smoothstep(0.16, 0.62, dot(q, q) * 1.15);
  c += (hash(vPlace * vec2(917.0, 613.0) + fract(t * 7.3)) - 0.5) * (0.035 + 0.05 * tv);
  if (cut > 0.0) {
    // yayın kesilir: görüntü yatay kayar, karınca basar
    float line = floor(vPlace.y * 150.0), snow = hash(vec2(floor(vPlace.x * 260.0 * look[0].x * 0.56), line) + fract(t * 9.1) * 31.0);
    float bar = smoothstep(0.14, 0.0, abs(fract(vPlace.y + t * 1.7) - 0.5));
    c = mix(c, vec3(0.66, 0.74, 0.80) * (snow * 0.85 + bar * 0.35), smoothstep(0.15, 0.75, cut));
  }
  if (tv > 0.0) c *= 1.0 - tv * 0.16 * (0.5 + 0.5 * sin(vPlace.y * 1500.0)) ;
  gl_FragColor = vec4(mix(c, look[3].rgb, look[3].a), 1.0);
}";

#[derive(Clone, Copy, PartialEq)]
enum Light {
    /// Durgun lamba
    Calm,
    /// Ateş: düzensiz titrer
    Flame,
    /// Polis ışığı: kırmızı ile mavi sırayla döner
    Red,
    Blue,
    /// Bozuk tüp: kısa kısa söner
    Tube,
    /// Karıncalı televizyon
    Static,
}

struct Lamp {
    kind: Light,
    at: [f32; 2],
    depth: f32,
    reach: f32,
    color: [f32; 3],
    spread: f32,
}

/// Bedenin bir hareketi; ölçüler kişinin kendi kutusuna göredir (0 sol/üst, 1 sağ/alt)
enum Move {
    /// Göğüs iner kalkar: miktar, hız, evre
    Breathe(f32, f32, f32),
    /// Ayaklar yerde, gövde salınır: miktar, hız, evre
    Sway(f32, f32, f32),
    /// Bir yerin çevresinde döner (baş, el): x, y, yarıçap, açı, hız, evre
    Turn([f32; 3], f32, f32, f32),
    /// Uyurgezer adımı: hız, evre, yaklaşma
    Walk(f32, f32, f32),
    /// Kumaş: miktar, hız, evre
    Cloth(f32, f32, f32),
    /// Titreme: miktar
    Shake(f32),
}

struct Cast {
    name: &'static str,
    page: [f32; 4],
    spot: [f32; 4],
    depth: f32,
    edge: u32,
    moves: Vec<Move>,
}

#[derive(Clone, Copy, PartialEq)]
enum Grain {
    Ember,
    Ash,
    Mote,
    Smoke,
    Spray,
    /// patlamanın alev topu, kıvılcımı, savrulan parçası
    Blaze,
    Spark,
    Chunk,
    /// kırılan cam
    Shard,
    /// mermi izi, füze, jet, namlu parıltısı, camın ardındaki gölge
    Tracer,
    Rocket,
    Jet,
    Flare,
    Shade,
}

/// Işık huzmesi: başı, ucu, yarı eni, yakınlığı, gücü
type Beam = ([f32; 2], [f32; 2], f32, f32, f32);

/// Kişi değil kamera: sarsıntı, yaklaşma, yatma, esinti, ağır çekim, hızlı geçiş izi
const CAMERA: usize = usize::MAX;
const LENS: [&str; 6] = ["shake", "push", "roll", "gust", "slow", "whip"];

struct Source {
    kind: Grain,
    rate: f32,
    spot: [f32; 4],
    depth: f32,
}

#[derive(Default)]
struct Picture {
    name: &'static str,
    page: [f32; 2],
    plane: [f32; 2],
    horizon: f32,
    haze: [f32; 4],
    base: [f32; 4],
    wet: f32,
    rain: f32,
    flame: f32,
    dark: [f32; 4],
    bright: [f32; 4],
    cast: Vec<Cast>,
    lamps: Vec<Lamp>,
    faces: Vec<Face>,
    heads: Vec<Head>,
    strands: Vec<Strand>,
    dolls: Vec<Doll>,
    /// kişinin sakin duruşu
    moods: Vec<(usize, Stance)>,
    keys: Vec<Key>,
    hits: Vec<Hit>,
    /// parlayan gözler: kişi, yer, boy, renk
    sparks: Vec<(usize, [f32; 2], f32, [f32; 3])>,
    /// rüzgâr: x, y, çalkantı
    wind: [f32; 3],
    sources: Vec<Source>,
    screens: Vec<([f32; 4], f32)>,
    beams: Vec<Beam>,
    ground: Vec<[f32; 2]>,
    solid: Vec<(usize, [f32; 2])>,
}

fn pictures() -> Vec<Picture> {
    let mut all: Vec<Picture> = Vec::new();
    for line in LAYOUT.lines() {
        let mut words = line.split_whitespace();
        let Some(head) = words.next() else { continue };
        if head.starts_with('#') {
            continue;
        }
        let words: Vec<&'static str> = words.collect();
        let n = |i: usize| -> f32 {
            words
                .get(i)
                .and_then(|w| w.parse::<f32>().ok())
                .unwrap_or(0.0)
        };
        // dosyadaki konumlar 2720x1530 pikselliktir
        let u = |i: usize| n(i) / 2720.0;
        if head == "picture" {
            all.push(Picture {
                name: words[0],
                page: [n(1), n(2)],
                plane: [n(3) / TALL, n(4)],
                base: [1.0, 1.0, 1.0, 0.0],
                dark: [1.0; 4],
                bright: [1.0, 1.0, 1.0, 0.6],
                ..Picture::default()
            });
            continue;
        }
        let Some(p) = all.last_mut() else { continue };
        let who = |p: &Picture, name: &str| p.cast.iter().position(|c| c.name == name);
        match head {
            "cast" => p.cast.push(Cast {
                name: words[0],
                page: [n(1), n(2), n(5), n(6)],
                spot: [u(3), u(4), u(5), u(6)],
                depth: n(7),
                edge: n(8) as u32,
                moves: Vec::new(),
            }),
            "horizon" => p.horizon = u(0),
            "air" => p.haze = [n(0), n(1), n(2), n(3)],
            "base" => p.base = [n(0), n(1), n(2), n(3)],
            "wet" => p.wet = n(0),
            "rain" => p.rain = n(0),
            "flame" => p.flame = n(0),
            "dark" => p.dark = [n(0), n(1), n(2), n(3)],
            "bright" => p.bright = [n(0), n(1), n(2), n(3)],
            "lamp" => p.lamps.push(Lamp {
                kind: match words[0] {
                    "flame" => Light::Flame,
                    "red" => Light::Red,
                    "blue" => Light::Blue,
                    "tube" => Light::Tube,
                    "static" => Light::Static,
                    _ => Light::Calm,
                },
                at: [u(1), u(2)],
                depth: n(3),
                reach: n(4),
                color: [n(5), n(6), n(7)],
                spread: n(8),
            }),
            "move" => {
                let what = match words[1] {
                    "breathe" => Move::Breathe(n(2), n(3), n(4)),
                    "sway" => Move::Sway(n(2), n(3), n(4)),
                    "turn" => Move::Turn([n(2), n(3), n(4)], n(5), n(6), n(7)),
                    "walk" => Move::Walk(n(2), n(3), n(4)),
                    "cloth" => Move::Cloth(n(2), n(3), n(4)),
                    _ => Move::Shake(n(2)),
                };
                if let Some(i) = who(p, words[0]) {
                    p.cast[i].moves.push(what);
                }
            }
            "face" | "head" | "hair" | "doll" | "mood" | "key" | "shine" => {
                let all = head == "key" && words[0] == "@";
                let Some(cast) = (if all { Some(CAMERA) } else { who(p, words[0]) }) else {
                    continue;
                };
                let nums: Vec<f32> = (1..words.len()).map(&n).collect();
                match head {
                    "face" => p.faces.push(Face::new(cast, &nums)),
                    "doll" => p.dolls.push(Doll::new(cast, &nums)),
                    "head" => p.heads.push(Head {
                        cast,
                        at: [u(1), u(2)],
                        half: [u(3), u(4)],
                    }),
                    "hair" => p.strands.push(Strand::new(
                        cast,
                        [u(1), u(2), u(3), u(4), u(5), n(6)],
                        (p.strands.len() as f32 * 0.137).fract(),
                    )),
                    "shine" => p
                        .sparks
                        .push((cast, [u(1), u(2)], u(3), [n(4), n(5), n(6)])),
                    "mood" => {
                        let mut s = [0.0; acting::PARTS.len()];
                        for w in &words[1..] {
                            let Some((part, v)) = w.split_once('=') else {
                                continue;
                            };
                            if let Some(k) = acting::PARTS.iter().position(|q| *q == part) {
                                s[k] = v.parse().unwrap_or(0.0);
                            }
                        }
                        p.moods.push((cast, s));
                    }
                    _ => {
                        let list: &[&str] = if all { &LENS } else { &acting::PARTS };
                        if let Some(part) = list.iter().position(|q| *q == words[1]) {
                            p.keys.push(Key::new(cast, part, &words[2..]));
                        }
                    }
                }
            }
            "hit" => p.hits.push(Hit {
                at: n(0),
                kind: words[1],
                n: [u(2), u(3), n(4), n(5), n(6), n(7)],
            }),
            "wind" => p.wind = [n(0), n(1), n(2)],
            "source" => p.sources.push(Source {
                kind: match words[0] {
                    "ember" => Grain::Ember,
                    "ash" => Grain::Ash,
                    "smoke" => Grain::Smoke,
                    _ => Grain::Mote,
                },
                rate: n(1),
                spot: [u(2), u(3), u(4), u(5)],
                depth: n(6),
            }),
            "screen" => p.screens.push(([u(0), u(1), u(2), u(3)], n(4))),
            "beam" => p.beams.push(([u(0), u(1)], [u(2), u(3)], u(4), n(5), n(6))),
            "ground" => {
                p.ground = words
                    .iter()
                    .filter_map(|w| {
                        let (x, y) = w.split_once(',')?;
                        Some([
                            x.parse::<f32>().ok()? / 2720.0,
                            y.parse::<f32>().ok()? / 2720.0,
                        ])
                    })
                    .collect()
            }
            "solid" => {
                p.solid = words
                    .iter()
                    .filter_map(|w| {
                        let (name, at) = w.split_once(':')?;
                        let (x, y) = at.split_once(',')?;
                        Some((
                            who(p, name)?,
                            [
                                x.parse::<f32>().ok()? / 2720.0,
                                y.parse::<f32>().ok()? / 2720.0,
                            ],
                        ))
                    })
                    .collect()
            }
            _ => {}
        }
    }
    all
}

/// Düşen damla: çarpacağı yer, yakınlığı, çarpmasına kalan süre; katı bir şeye çarpacaksa o kişinin sırası
struct Falling {
    at: [f32; 2],
    depth: f32,
    left: f32,
    on: Option<usize>,
    light: f32,
}

struct Ring {
    at: [f32; 2],
    depth: f32,
    age: f32,
    life: f32,
    size: f32,
    strong: f32,
    seed: f32,
    solid: bool,
}

struct Speck {
    kind: Grain,
    at: [f32; 2],
    speed: [f32; 2],
    depth: f32,
    age: f32,
    life: f32,
    size: f32,
    seed: f32,
}

/// Kayan damlanın izinden boncuk kalma eşiği
const KEEP: f32 = 0.93;

/// Camdaki damla; iz parçaları da budur
struct Bead {
    at: [f32; 2],
    size: f32,
    speed: f32,
    age: f32,
    seed: f32,
    trail: bool,
    gone: f32,
    rest: f32,
}

#[derive(Clone, Copy, PartialEq)]
enum Brush {
    Actor,
    /// yüzü oynayan kişi; sayı yüzün sırasıdır
    Face(usize),
    Bit,
}

struct Work {
    id: u32,
    places: [i32; 14],
}

const FIELDS: [&std::ffi::CStr; 14] = [
    c"frame", c"view", c"eye", c"haze", c"base", c"rain", c"lamp", c"tone", c"only", c"point",
    c"turn", c"face", c"pose", c"sheet",
];

/// Bir karenin istediği görüntü
#[derive(Clone, Copy, Default)]
pub struct Shot {
    pub textures: [u32; 3],
    pub picture: usize,
    pub value: [f32; SIZE],
}

pub struct Film {
    pictures: Vec<Picture>,
    works: Vec<Work>,
    shine: Pass,
    blur: Pass,
    /// düz, odaklı, hızlı kamera
    last: [Pass; 3],
    scene: Surface,
    ripple: Surface,
    glass: Surface,
    glow: [Surface; 2],
    buffers: [u32; 2],
    seed: u32,
    now: usize,
    time: f32,
    /// bu çizimin göründüğü an
    since: f32,
    owed: [f32; 8],
    falling: Vec<Falling>,
    rings: Vec<Ring>,
    specks: Vec<Speck>,
    beads: Vec<Bead>,
    /// sahnenin saati; olaylar bununla başlar
    clock: f32,
    stances: Vec<Stance>,
    /// yürüyenlerin attığı yol: durunca birikmez
    walked: Vec<f32>,
    /// konuşanın başı: kalkması ve hızı
    nod: [f32; 2],
    /// sarsıntı (0-1), esinti, patlamanın ışığı (yer, yakınlık, güç) ve yaşı
    trauma: f32,
    gust: f32,
    burst: [f32; 5],
    /// basınç dalgası: yer, yakınlık, yaş
    wave: [f32; 4],
    cracks: Vec<[f32; 4]>,
    /// bir önceki karenin çerçevesi
    frame: [f32; 3],
    path: [f32; 3],
    lamps: [[f32; 4]; LAMPS],
    tones: [[f32; 4]; LAMPS],
    vertices: Vec<Vertex>,
    indices: Vec<u16>,
}

pub fn smooth(a: f32, b: f32, x: f32) -> f32 {
    let t = ((x - a) / (b - a)).clamp(0.0, 1.0);
    t * t * (3.0 - 2.0 * t)
}

/// Yavaş, düzgün rastgelelik: -1 ile 1 arası
fn drift(t: f32, seed: f32) -> f32 {
    ((t + seed * 17.0).sin()
        + (t * 1.73 + seed * 31.0).sin() * 0.6
        + (t * 2.91 + seed * 7.0).sin() * 0.35)
        / 1.95
}

impl Film {
    /// # Safety
    /// Çizim bağlamı bu iş parçacığında etkin olmalıdır.
    pub unsafe fn new() -> Result<Self, String> {
        let mut buffers = [0; 2];
        glGenBuffers(2, buffers.as_mut_ptr());
        let focus = "float haze_focus() { return point.x; }\n";
        // zayıf telefon: az ışık, kaba derinlik araması, dokudan eğim yok
        let full = format!("#define STEPS 5\n{HEAD}uniform vec4 point;\n{focus}");
        let weak = format!("#define WEAK\n#define STEPS 3\n{HEAD}uniform vec4 point;\n{focus}");
        let mut works = Vec::new();
        for (vertex, body) in [
            (crate::renderer::COVER, format!("{full}{STAGE}")),
            (ACTOR_VERTEX, format!("{full}{ACTOR}")),
            (ACTOR_VERTEX, format!("{full}{BIT}")),
            (ACTOR_VERTEX, RING.to_string()),
            (ACTOR_VERTEX, DROP.to_string()),
            (crate::renderer::COVER, format!("{weak}{STAGE}")),
            (ACTOR_VERTEX, format!("{weak}{ACTOR}")),
            (ACTOR_VERTEX, format!("#define FACE\n{full}{FACE}{ACTOR}")),
            (ACTOR_VERTEX, format!("#define FACE\n{weak}{FACE}{ACTOR}")),
        ] {
            let id = program(vertex, &body)?.id;
            works.push(Work {
                id,
                places: FIELDS.map(|f| uniform(id, f)),
            });
        }
        Ok(Self {
            pictures: pictures(),
            works,
            shine: cover_pass(SHINE)?,
            blur: cover_pass(BLUR)?,
            last: [
                cover_pass(LAST)?,
                cover_pass(&format!("#define FOCUS\n{LAST}"))?,
                cover_pass(&format!("#define MOVE\n{LAST}"))?,
            ],
            scene: Surface::default(),
            ripple: Surface::default(),
            glass: Surface::default(),
            glow: Default::default(),
            buffers,
            seed: 0x2545_F491,
            now: usize::MAX,
            time: 0.0,
            since: 0.0,
            owed: [0.0; 8],
            falling: Vec::new(),
            rings: Vec::new(),
            specks: Vec::new(),
            beads: Vec::new(),
            clock: 0.0,
            stances: Vec::new(),
            walked: Vec::new(),
            nod: [0.0; 2],
            trauma: 0.0,
            gust: 0.0,
            burst: [0.0, 0.0, 0.0, 0.0, 9.0],
            wave: [0.0, 0.0, 0.0, 9.0],
            cracks: Vec::new(),
            frame: [0.5, 0.28, 1.0],
            path: [0.0; 3],
            lamps: [[0.0; 4]; LAMPS],
            tones: [[0.0; 4]; LAMPS],
            vertices: Vec::new(),
            indices: Vec::new(),
        })
    }

    pub fn names() -> Vec<&'static str> {
        pictures().iter().map(|p| p.name).collect()
    }

    fn roll(&mut self) -> f32 {
        self.seed ^= self.seed << 13;
        self.seed ^= self.seed >> 17;
        self.seed ^= self.seed << 5;
        (self.seed >> 8) as f32 / 16_777_216.0
    }

    fn span(&mut self, a: f32, b: f32) -> f32 {
        a + (b - a) * self.roll()
    }

    /// Yakınlığa göre büyüklük: uzaktaki damla küçük ve yavaş görünür
    fn near(depth: f32) -> f32 {
        0.16 + 1.05 * depth * depth + 0.35 * depth
    }

    fn lights(&mut self, t: f32) {
        self.lamps = [[0.0; 4]; LAMPS];
        self.tones = [[0.0; 4]; LAMPS];
        let Some(p) = self.pictures.get(self.now) else {
            return;
        };
        for (i, l) in p.lamps.iter().take(LAMPS).enumerate() {
            let s = i as f32 * 1.37 + 0.2;
            // çizimde boyalı duran ışık 1 sayılır; burada yalnız ondan sapması eklenir
            let (live, glow) = match l.kind {
                Light::Calm => (0.10 + 0.05 * drift(t * 1.3, s), 1.0),
                Light::Flame => {
                    let f = drift(t * 6.3, s) * 0.55
                        + drift(t * 13.0, s + 3.0) * 0.30
                        + drift(t * 1.1, s) * 0.35;
                    (0.28 + 0.42 * f, 0.9 + 0.35 * f)
                }
                Light::Red | Light::Blue => {
                    let turn = (t * 1.55 + if l.kind == Light::Blue { 0.5 } else { 0.0 }).fract();
                    let beam = (1.0 - ((turn - 0.25).abs() / 0.23).min(1.0)).powf(1.4);
                    (beam * 2.1, beam)
                }
                Light::Tube => {
                    let cut = drift(t * 9.0, s) + drift(t * 23.0, s);
                    let gate = drift(t * 0.7, s + 2.0) > 0.25;
                    if gate && cut > 0.15 {
                        (-0.62, 0.15)
                    } else {
                        (0.06, 1.0)
                    }
                }
                Light::Static => {
                    let f = drift(t * 27.0, s) * 0.5 + drift(t * 9.0, s) * 0.5;
                    (0.45 + 0.35 * f, 1.0)
                }
            };
            self.lamps[i] = [l.at[0], l.at[1], l.depth, 1.0 / (l.reach * l.reach)];
            self.tones[i] = [
                l.color[0] * live,
                l.color[1] * live,
                l.color[2] * live,
                l.spread * glow / live.abs().max(0.05),
            ];
        }
        // patlama kendi ışığını getirir: üçüncü lambanın yerine geçer
        let [x, y, depth, k, age] = self.burst;
        // zaten alev içindeki sahnede parlama görüntüyü yakmaz
        let k = k * (-age * 3.2).exp() * (1.0 - 0.45 * self.pictures[self.now].flame);
        if k > 0.03 {
            let f = k * (1.0 + 0.25 * drift(t * 23.0, 0.4));
            self.lamps[2] = [x, y, depth, 1.0 / 1.1];
            self.tones[2] = [2.6 * f, 1.35 * f, 0.55 * f, 0.10];
        }
    }

    /// Bir noktaya düşen canlı ışık: parçacıklar bununla parlar
    fn light_at(&self, s: [f32; 2], depth: f32) -> [f32; 3] {
        let mut sum = [0.0; 3];
        for (l, c) in self.lamps.iter().zip(&self.tones) {
            let (x, y, z) = (l[0] - s[0], l[1] - s[1], (l[2] - depth) * 0.35);
            let a = (1.0 - (x * x + y * y + z * z) * l[3]).max(0.0);
            for k in 0..3 {
                sum[k] += c[k].max(0.0) * a * a;
            }
        }
        sum
    }

    /// Bedenin o andaki biçimi: kutudaki bir noktanın kayması
    fn bend(&self, i: usize, u: f32, v: f32, t: f32) -> [f32; 2] {
        let p = &self.pictures[self.now];
        let cast = &p.cast[i];
        let [left, top, w, h] = cast.spot;
        let walked = self.walked.get(i).copied().unwrap_or(t);
        let (mut x, mut y) = (0.0, 0.0);
        for m in &cast.moves {
            match *m {
                Move::Breathe(k, rate, phase) => {
                    let b = (t * rate * TAU + phase * TAU).sin() * 0.5 + 0.5;
                    let chest = smooth(1.0, 0.45, v);
                    y -= k * h * b * chest;
                    x += k * w * b * (u - 0.5) * 1.4 * (1.0 - ((v - 0.4) * 2.6).powi(2)).max(0.0);
                }
                Move::Sway(k, rate, phase) => {
                    let up = (1.0 - v).powf(1.5);
                    x += k * h * up * drift(t * rate * TAU, phase);
                    y += k * h * 0.15 * up * drift(t * rate * TAU * 0.7, phase + 0.4);
                }
                Move::Turn([cx, cy, r], angle, rate, phase) => {
                    let (dx, dy) = ((u - cx) * w, (v - cy) * h);
                    let near = 1.0 - smooth(0.55, 1.0, (dx * dx + dy * dy).sqrt() / (r * h));
                    if near > 0.0 {
                        let a = angle * drift(t * rate * TAU, phase) * near;
                        x += dx * (a.cos() - 1.0) - dy * a.sin();
                        y += dx * a.sin() + dy * (a.cos() - 1.0);
                    }
                }
                Move::Walk(rate, phase, _) => {
                    let step = (walked * rate + phase) * TAU;
                    let side = if u < 0.5 { 0.0 } else { PI };
                    let leg = smooth(0.52, 0.98, v);
                    let split = smooth(0.0, 0.10, (u - 0.5).abs());
                    let lift = (step + side).sin();
                    y -= lift.max(0.0).powf(1.3) * 0.040 * h * leg * split;
                    x += (step + side).cos() * 0.010 * h * leg * split;
                    // ağırlık basan bacağa geçer, baş gecikerek gelir
                    let up = smooth(1.0, 0.35, v);
                    x += (step + 0.5).sin() * 0.018 * h * up
                        + (step - 0.4).sin() * 0.010 * h * smooth(0.35, 0.0, v);
                    y += (step * 2.0).cos() * 0.007 * h * up;
                    // kollar gövdenin tersine sarkar
                    let arm = smooth(0.30, 0.46, (u - 0.5).abs())
                        * smooth(0.2, 0.5, v)
                        * smooth(0.75, 0.55, v);
                    y += (step + side + PI).sin() * 0.014 * h * arm;
                }
                Move::Cloth(k, rate, phase) => {
                    let low = smooth(0.35, 1.0, v);
                    x += k * w * low * drift(t * rate * TAU - v * 2.6 + u * 1.7, phase);
                    y += k * h * 0.2 * low * drift(t * rate * TAU * 1.3 + u * 4.0, phase + 0.3);
                }
                Move::Shake(k) => {
                    x += k * h * drift(t * 31.0, u * 0.1) * smooth(1.0, 0.3, v);
                    y += k * h * 0.6 * drift(t * 37.0, v * 0.1);
                }
            }
        }
        let at = [left + u * w, top + v * h];
        if let Some(d) = p.dolls.iter().find(|d| d.loose && d.cast == i) {
            return d.skin(at);
        }
        if let Some(s) = self.stances.get(i) {
            for head in p.heads.iter().filter(|h| h.cast == i) {
                let b = head.bend(at, s);
                x += b[0];
                y += b[1];
            }
        }
        [x, y]
    }

    /// Saçın ve kumaşın o noktadaki savruluşu; üçüncü sayı kıvrımın ışığıdır
    fn flow(&self, i: usize, at: [f32; 2]) -> [f32; 3] {
        let (mut sum, mut all, mut most) = ([0.0f32; 2], 0.0f32, 0.0f32);
        for s in self.pictures[self.now]
            .strands
            .iter()
            .filter(|s| s.cast == i)
        {
            let (d, w) = s.pull(at);
            sum = [sum[0] + d[0] * w, sum[1] + d[1] * w];
            all += w;
            most = most.max(w);
        }
        if all <= 0.0 {
            return [0.0; 3];
        }
        let k = most / all;
        [sum[0] * k, sum[1] * k, sum[0] * k]
    }

    /// Uyurgezer yaklaşır: ufuktaki kaçış noktasından dışarı doğru büyür
    fn come(&self, i: usize, s: [f32; 2]) -> ([f32; 2], f32) {
        let p = &self.pictures[self.now];
        let cast = &p.cast[i];
        let (s, depth) = self.near_by(i, s);
        let Some(k) = self.stances.get(i) else {
            return (s, depth);
        };
        // hamle: ayağın çevresinde büyür, yatar ve yer değiştirir
        let (foot, _) = self.near_by(
            i,
            [
                cast.spot[0] + cast.spot[2] * 0.5,
                cast.spot[1] + cast.spot[3],
            ],
        );
        let (sin, cos) = k[acting::R].to_radians().sin_cos();
        let (x, y) = (
            (s[0] - foot[0]) * k[acting::S],
            (s[1] - foot[1]) * k[acting::S],
        );
        (
            [
                foot[0] + k[acting::X] + x * cos - y * sin,
                foot[1] + k[acting::Y] + x * sin + y * cos,
            ],
            depth + k[acting::Z],
        )
    }

    fn near_by(&self, i: usize, s: [f32; 2]) -> ([f32; 2], f32) {
        let p = &self.pictures[self.now];
        let cast = &p.cast[i];
        let walked = self.walked.get(i).copied().unwrap_or(0.0);
        for m in &cast.moves {
            if let Move::Walk(_, _, rate) = *m {
                if rate != 0.0 {
                    let k = (rate * walked.clamp(0.0, 40.0)).exp();
                    let foot = [
                        cast.spot[0] + cast.spot[2] * 0.5,
                        cast.spot[1] + cast.spot[3],
                    ];
                    let to = [
                        0.5 + (foot[0] - 0.5) * k,
                        p.horizon + (foot[1] - p.horizon) * k,
                    ];
                    let depth = cast.depth + p.plane[0] * (to[1] - foot[1]);
                    return (
                        [to[0] + (s[0] - foot[0]) * k, to[1] + (s[1] - foot[1]) * k],
                        depth,
                    );
                }
            }
        }
        (s, cast.depth)
    }

    fn place(v: &[f32; SIZE], s: [f32; 2], depth: f32) -> [f32; 2] {
        let z = depth - v[7];
        let k = 1.0 - v[6] * z;
        [
            (s[0] - z * (v[4] + v[6] * v[1])) / k,
            (s[1] - z * (v[5] + v[6] * v[2])) / k,
        ]
    }

    fn quad(&mut self, corners: [Vertex; 4]) {
        let n = self.vertices.len() as u16;
        self.vertices.extend(corners);
        self.indices.extend([n, n + 1, n + 2, n, n + 2, n + 3]);
    }

    /// Küçük bir şey: ortası (kamera düzleminde), iki ekseni, rengi, türü
    #[allow(clippy::too_many_arguments)]
    fn bit(
        &mut self,
        at: [f32; 2],
        side: [f32; 2],
        down: [f32; 2],
        color: [f32; 4],
        kind: f32,
        seed: f32,
        age: f32,
        solid: f32,
        source: [f32; 2],
    ) {
        let c = color.map(|v| (v.clamp(0.0, 1.0) * 255.0) as u8);
        self.quad(
            [(-1.0, -1.0), (1.0, -1.0), (1.0, 1.0), (-1.0, 1.0)].map(|(x, y)| Vertex {
                position: [
                    at[0] + side[0] * x + down[0] * y,
                    at[1] + side[1] * x + down[1] * y,
                ],
                place: [x, y],
                blend: source,
                color: c,
                tint: [0; 4],
                shape: [kind, seed, age, solid],
            }),
        );
    }

    fn actor(&mut self, i: usize, v: &[f32; SIZE], flip: bool) {
        let t = v[0];
        let p = &self.pictures[self.now];
        let c = &p.cast[i];
        let show = 1.0 - self.stances.get(i).map_or(0.0, |s| s[acting::HIDE]);
        if show <= 0.0 {
            return;
        }
        // saçı ya da başı oynayanın ağı sıktır: tutamlar birbirinden ayrı kayar
        let soft = p.strands.iter().any(|s| s.cast == i);
        let live = soft || p.heads.iter().any(|h| h.cast == i);
        let cell = if v[19] >= 1.0 { 190.0 } else { 120.0 };
        if p.dolls.iter().any(|d| d.loose && d.cast == i) {
            return self.fallen(i, v, flip, show);
        }
        let (cols, rows) = if flip {
            (5, 8)
        } else if live {
            (
                ((c.spot[2] * cell) as usize).clamp(10, 40),
                ((c.spot[3] * cell) as usize).clamp(16, 56),
            )
        } else {
            (8, 14)
        };
        let page = p.page;
        let mut corners = Vec::with_capacity((cols + 1) * (rows + 1));
        let foot = c.spot[1] + c.spot[3] * 0.985;
        for r in 0..=rows {
            for q in 0..=cols {
                let (x, y) = (q as f32 / cols as f32, r as f32 / rows as f32);
                let b = self.bend(i, x, y, t);
                let own = [c.spot[0] + c.spot[2] * x, c.spot[1] + c.spot[3] * y];
                let f = if soft { self.flow(i, own) } else { [0.0; 3] };
                let raw = [own[0] + b[0] + f[0], own[1] + b[1] + f[1]];
                let fold = if soft {
                    let step = c.spot[2] / cols as f32;
                    let next = self.flow(i, [own[0] + step, own[1]]);
                    ((next[2] - f[2]) / step * 0.9).clamp(-0.28, 0.28)
                } else {
                    0.0
                };
                let (s, depth) = self.come(i, raw);
                let to = if flip {
                    let (f, _) = self.come(i, [raw[0], foot]);
                    [s[0], f[1] + (f[1] - s[1]) * 0.94]
                } else {
                    s
                };
                corners.push(Vertex {
                    position: Self::place(v, to, depth),
                    place: [
                        (c.page[0] + c.page[2] * x) / page[0],
                        (c.page[1] + c.page[3] * y) / page[1],
                    ],
                    blend: s,
                    color: [((0.5 + fold) * 255.0) as u8, 0, 0, 255],
                    tint: [0; 4],
                    shape: [depth, if flip { 1.0 } else { 0.0 }, show, 1.0 - y],
                });
            }
        }
        let n = self.vertices.len() as u16;
        self.vertices.extend(corners);
        for r in 0..rows as u16 {
            for q in 0..cols as u16 {
                let a = n + r * (cols as u16 + 1) + q;
                let b = a + cols as u16 + 1;
                self.indices.extend([a, a + 1, b + 1, a, b + 1, b]);
            }
        }
    }

    /// Savrulan beden: her uzuv kendi parçasıdır, arkadan öne üst üste çizilir
    fn fallen(&mut self, i: usize, v: &[f32; SIZE], flip: bool, show: f32) {
        let p = &self.pictures[self.now];
        let (c, page) = (&p.cast[i], p.page);
        let Some(d) = p.dolls.iter().find(|d| d.cast == i) else {
            return;
        };
        let cell = if flip { 10.0 } else { 4.0 } / 2720.0;
        let (cols, rows) = (
            (c.spot[2] / cell).ceil() as usize,
            (c.spot[3] / cell).ceil() as usize,
        );
        let foot = c.spot[1] + c.spot[3] * 0.985;
        let mut corners = Vec::new();
        let mut faces: Vec<u16> = Vec::new();
        let first = self.vertices.len();
        let mut spot = vec![(0.0f32, u16::MAX); (cols + 1) * (rows + 1)];
        for limb in 0..acting::PIECES {
            let of = |n: usize| {
                let (x, y) = (
                    (n % (cols + 1)) as f32 / cols as f32,
                    (n / (cols + 1)) as f32 / rows as f32,
                );
                (x, y, [c.spot[0] + c.spot[2] * x, c.spot[1] + c.spot[3] * y])
            };
            for (n, s) in spot.iter_mut().enumerate() {
                *s = (d.share(limb, of(n).2), u16::MAX);
            }
            for r in 0..rows {
                for q in 0..cols {
                    let a = r * (cols + 1) + q;
                    let four = [a, a + 1, a + cols + 1, a + cols + 2];
                    if four.iter().all(|n| spot[*n].0 <= 0.0) {
                        continue;
                    }
                    for n in four {
                        if spot[n].1 != u16::MAX {
                            continue;
                        }
                        let (x, y, own) = of(n);
                        let b = d.carry(limb, own);
                        let (s, depth) = self.come(i, [own[0] + b[0], own[1] + b[1]]);
                        let to = if flip {
                            let (f, _) = self.come(i, [own[0] + b[0], foot]);
                            [s[0], f[1] + (f[1] - s[1]) * 0.94]
                        } else {
                            s
                        };
                        spot[n].1 = (first + corners.len()) as u16;
                        corners.push(Vertex {
                            position: Self::place(v, to, depth),
                            place: [
                                (c.page[0] + c.page[2] * x) / page[0],
                                (c.page[1] + c.page[3] * y) / page[1],
                            ],
                            blend: s,
                            color: [127, 0, 0, 255],
                            tint: [0; 4],
                            shape: [depth, f32::from(u8::from(flip)), show * spot[n].0, 1.0 - y],
                        });
                    }
                    let [a, b, e, f] = four.map(|n| spot[n].1);
                    faces.extend([a, b, f, a, f, e]);
                }
            }
        }
        self.vertices.extend(corners);
        self.indices.extend(faces);
    }

    /// Kişilerin o andaki duruşu: çizelge, konuşma ve boş durmayan küçük hareketler
    fn stand(&mut self, dt: f32, v: &[f32; SIZE]) -> [f32; LENS.len()] {
        let (t, now) = (v[0], self.clock);
        let p = &self.pictures[self.now];
        let mut lens = [0.0; LENS.len()];
        self.stances.clear();
        self.stances.resize(p.cast.len(), REST);
        for (i, mood) in &p.moods {
            for (a, b) in self.stances[*i].iter_mut().zip(mood) {
                *a += b;
            }
        }
        for k in &p.keys {
            if k.cast == CAMERA {
                lens[k.part] += k.at(now);
            } else if matches!(k.part, acting::S | acting::PACE) {
                self.stances[k.cast][k.part] *= k.at(now);
            } else {
                self.stances[k.cast][k.part] += k.at(now);
            }
        }
        // vurgulu hece başı öne iter, baş yay gibi geri gelir
        let pull = (v[24] - 0.45).max(0.0) * 60.0 - self.nod[0] * 90.0 - self.nod[1] * 11.0;
        self.nod[1] += pull * dt;
        self.nod[0] = (self.nod[0] + self.nod[1] * dt).clamp(-0.5, 1.0);
        for (n, f) in p.faces.iter().enumerate() {
            let s = &mut self.stances[f.cast];
            let a = n as f32 * 0.61 + 0.13;
            s[acting::YAW] += 0.30 * drift(t * 0.9, a);
            s[acting::NOD] += 0.22 * drift(t * 0.7, a + 0.3) + self.nod[0] * 0.9;
            s[acting::TILT] += 0.018 * drift(t * 0.6, a + 0.7) + 0.02 * self.nod[0];
            s[acting::BROW] += 0.16 * drift(t * 1.1, a + 0.5) + 0.55 * (v[24] - 0.35).max(0.0);
            s[acting::SMILE] += 0.10 * drift(t * 0.5, a);
            // bakış sıçrayarak değişir, sıçrarken göz kırpılır
            let hop = (t * 0.62 + a).floor();
            s[acting::GAZE] += 0.30 * drift(hop * 7.3, a);
            s[acting::DOWN] += 0.15 * drift(hop * 5.1, a + 0.2);
            let beat = (t * 0.31 + a).fract() / 0.31;
            let shut = (1.0 - ((beat - 0.10).abs() / 0.085).min(1.0)).powf(0.6);
            s[acting::LID] = s[acting::LID].max(shut).clamp(0.0, 1.0);
        }
        for (i, w) in self.walked.iter_mut().enumerate() {
            *w += dt * self.stances.get(i).map_or(1.0, |s| s[acting::PACE]);
        }
        lens
    }

    /// Yüzün gölgelendiriciye giden hâli
    fn pose(s: &Stance, v: &[f32; SIZE]) -> [[f32; 4]; 3] {
        use acting::*;
        // sesin olduğu yerde ağız sesi izler, sustuğunda yüzün kendi ifadesi kalır
        [
            [
                (s[OPEN] * (1.0 - 0.7 * (v[20] * 3.0).min(1.0)) + v[20]).clamp(0.0, 1.25)
                    * (1.0 - v[22]),
                (v[21] - s[ROUND]).clamp(-1.0, 1.0),
                (s[PRESS] + v[22]).clamp(0.0, 1.0),
                v[23],
            ],
            [s[BROW] + s[ASKEW], s[BROW] - s[ASKEW], s[KNIT], s[SMILE]],
            [s[LID], s[STARE], s[GAZE], s[DOWN]],
        ]
    }

    /// Saç ve kumaş zincirleri: kök bedeni izler, rüzgâr ve patlama iter
    fn sway(&mut self, dt: f32, t: f32) {
        let now = self.now;
        let mut strands = std::mem::take(&mut self.pictures[now].strands);
        let wind = self.pictures[now].wind;
        let g = self.gust.min(1.3);
        for s in &mut strands {
            let c = &self.pictures[now].cast[s.cast];
            let r = s.root();
            let (u, v) = (
                (r[0] - c.spot[0]) / c.spot[2],
                (r[1] - c.spot[1]) / c.spot[3],
            );
            let b = self.bend(s.cast, u, v, t);
            let k = self.stances.get(s.cast).copied().unwrap_or(REST);
            let base = [b[0] + k[acting::X], b[1] + k[acting::Y]];
            let air = 0.75 + 0.45 * drift(t * 0.9 + r[0] * 5.0, 0.2);
            let side = if wind[0] < 0.0 { -1.0 } else { 1.0 };
            s.step(
                dt,
                t,
                base,
                [wind[0] * air, wind[1] * air, wind[2]],
                [g * side, -g * 0.35],
            );
        }
        self.pictures[now].strands = strands;
    }

    /// Sahnenin olayı başlar
    fn strike(&mut self, h: &Hit) {
        let [x, y, depth, size, a, b] = h.n;
        let at = [x, y];
        let add = |f: &mut Self, kind, at, speed, life, size, seed| {
            if f.specks.len() < GRAINS {
                f.specks.push(Speck {
                    kind,
                    at,
                    speed,
                    depth,
                    age: 0.0,
                    life,
                    size,
                    seed,
                });
            }
        };
        let k = size;
        match h.kind {
            "blast" => {
                self.burst = [x, y - 0.03 * k, depth, 1.0_f32.min(0.35 + 0.5 * k), 0.0];
                self.wave = [x, y, depth, 0.0];
                self.trauma = (self.trauma + 0.35 + 0.45 * k).min(1.0);
                self.gust = self.gust.max(1.2 * k);
                let now = self.now;
                for d in &mut self.pictures[now].dolls {
                    d.kick(at, k);
                }
                for i in 0..13 {
                    let (q, w, e) = (self.span(0.0, TAU), self.roll(), self.roll());
                    let far = if i < 4 { 0.25 } else { 1.0 };
                    let speed = [
                        q.cos() * 0.11 * k * far * (0.4 + w),
                        -(0.03 + 0.15 * w * far) * k - q.sin().abs() * 0.04 * k,
                    ];
                    add(
                        self,
                        Grain::Blaze,
                        [x + speed[0] * 0.45, y + speed[1] * 0.30],
                        speed,
                        0.75 + 0.9 * e,
                        (0.050 + 0.045 * w) * k,
                        e,
                    );
                }
                for _ in 0..46 {
                    let (q, w, e) = (self.span(-PI, 0.0), self.roll(), self.roll());
                    let fast = (0.16 + 0.75 * w * w) * k.sqrt();
                    let speed = [q.cos() * fast, q.sin() * fast * 0.9];
                    add(
                        self,
                        Grain::Spark,
                        at,
                        speed,
                        0.5 + 0.9 * e,
                        0.0010 + 0.0011 * w,
                        e,
                    );
                }
                for _ in 0..16 {
                    let (q, w, e) = (self.span(-PI, 0.0), self.roll(), self.roll());
                    let fast = (0.14 + 0.40 * w) * k.sqrt();
                    let speed = [q.cos() * fast, q.sin() * fast - 0.08];
                    add(
                        self,
                        Grain::Chunk,
                        at,
                        speed,
                        1.6,
                        (0.0025 + 0.0065 * e * e) * k.sqrt(),
                        w,
                    );
                }
                for _ in 0..6 {
                    let (w, e) = (self.span(-1.0, 1.0), self.roll());
                    let speed = [w * 0.02, -0.05 - 0.03 * e];
                    add(
                        self,
                        Grain::Smoke,
                        [x + w * 0.04 * k, y - 0.03 * k],
                        speed,
                        4.0,
                        0.05 * k,
                        e,
                    );
                }
            }
            "spark" => {
                // a, b: kıvılcımın yönü
                for _ in 0..(26.0 * k) as usize {
                    let (q, w, e) = (self.span(-0.7, 0.7), self.roll(), self.roll());
                    let fast = 0.10 + 0.55 * w;
                    let speed = [
                        (a * q.cos() - b * q.sin()) * fast,
                        (b * q.cos() + a * q.sin()) * fast,
                    ];
                    add(
                        self,
                        Grain::Spark,
                        at,
                        speed,
                        0.25 + 0.5 * e,
                        0.0009 + 0.0008 * w,
                        e,
                    );
                }
                add(self, Grain::Flare, at, [0.0; 2], 0.10, 0.05 * k, 0.5);
            }
            "shot" => {
                // namlu ağzı ve a, b noktasına giden iz
                let to = [a / 2720.0, b / 2720.0];
                let life = 0.10;
                add(self, Grain::Flare, at, [0.0; 2], 0.07, 0.030 * k, 0.3);
                let speed = [(to[0] - x) / life, (to[1] - y) / life];
                add(self, Grain::Tracer, at, speed, life, 0.0016 * k, 0.5);
                self.burst = [x, y, depth, 0.30 * k, 0.12];
            }
            "rocket" => add(self, Grain::Rocket, at, [a, b], 2.2, 0.0024 * k, 0.5),
            "jet" => add(self, Grain::Jet, at, [a, b], 2.5, 0.05 * k, 0.5),
            "shade" => {
                let seed = self.roll();
                add(self, Grain::Shade, at, [a, 0.0], b.max(0.5), 0.09 * k, seed);
            }
            "glass" => {
                for _ in 0..(34.0 * k) as usize {
                    let (q, w, e) = (self.span(0.0, TAU), self.roll(), self.roll());
                    let fast = 0.10 + 0.5 * w;
                    let speed = [q.cos() * fast, q.sin() * fast - 0.12];
                    add(self, Grain::Shard, at, speed, 1.1, 0.003 + 0.009 * e * e, w);
                }
            }
            // ekranın x, y yerinde çatlak
            "crack" => {
                if self.cracks.len() > 1 {
                    self.cracks.remove(0);
                }
                let seed = (self.roll() * 50.0).floor();
                self.cracks.push([x * 2720.0, 1.0 - y * 2720.0, size, seed]);
                self.trauma = (self.trauma + 0.5).min(1.0);
            }
            "shake" => self.trauma = (self.trauma + x * 2720.0).min(1.0),
            "gust" => self.gust = self.gust.max(x * 2720.0),
            _ => {}
        }
    }

    /// Zamanı ilerletir: yağmur, halkalar, kıvılcımlar ve camdaki damlalar
    fn tick(&mut self, dt: f32, v: &[f32; SIZE], wide: f32) {
        let now = self.now;
        let fine = v[19];
        let rain = self.pictures[now].rain * v[14];
        let busy = if fine >= 2.0 {
            1.0
        } else if fine >= 1.0 {
            0.7
        } else {
            0.4
        };
        // ---- yağmur
        self.owed[0] += rain * 620.0 * busy * dt;
        while self.owed[0] >= 1.0 {
            self.owed[0] -= 1.0;
            if self.falling.len() >= FALLING || self.pictures[now].ground.is_empty() {
                continue;
            }
            let a = self.roll();
            // damlalar çerçevenin gördüğü yere düşer: yakın çekimde de yağmur seyrelmez
            let (mut b, half) = (self.roll(), [v[3] * 0.62, v[3] / wide * 0.75]);
            for _ in 0..7 {
                let g = &self.pictures[now].ground;
                let g = g[(b * g.len() as f32) as usize % g.len()];
                if (g[0] - v[1]).abs() < half[0] && (g[1] - v[2]).abs() < half[1] {
                    break;
                }
                b = self.roll();
            }
            let (c, d) = (self.roll(), self.roll());
            let p = &self.pictures[now];
            let solid = a < 0.24 && !p.solid.is_empty();
            let (at, on, depth) = if solid {
                let (who, at) = p.solid[(b * p.solid.len() as f32) as usize % p.solid.len()];
                (at, Some(who), p.cast[who].depth)
            } else {
                let g = p.ground[(b * p.ground.len() as f32) as usize % p.ground.len()];
                let k = (g[1] - p.horizon).max(0.01);
                let at = [
                    g[0] + (c - 0.5) * 0.09 * k.sqrt(),
                    (g[1] + (d - 0.5) * 0.10 * k).max(p.horizon + 0.01),
                ];
                (at, None, (p.plane[0] * at[1] + p.plane[1]).clamp(0.02, 1.1))
            };
            let speed = 2.3 * Self::near(depth) + 0.35;
            self.falling.push(Falling {
                at,
                depth,
                left: (at[1] + 0.06) / speed,
                on,
                light: 0.75 + 0.5 * d,
            });
        }
        let mut hits = Vec::new();
        self.falling.retain_mut(|f| {
            f.left -= dt;
            if f.left <= 0.0 {
                hits.push((f.at, f.depth, f.on.is_some()));
            }
            f.left > 0.0
        });
        for (at, depth, solid) in hits {
            if self.rings.len() >= RINGS {
                break;
            }
            let k = Self::near(depth);
            let (a, b) = (self.roll(), self.roll());
            self.rings.push(Ring {
                at,
                depth,
                age: 0.0,
                life: if solid { 0.16 } else { 0.75 + 0.5 * a },
                size: if solid {
                    0.006 * k
                } else {
                    (0.020 + 0.022 * b) * k
                },
                strong: 0.55 + 0.45 * b,
                seed: a,
                solid,
            });
            let count = if fine < 1.0 || depth < 0.25 {
                0
            } else {
                2 + (b * 3.0) as usize
            };
            for _ in 0..count {
                if self.specks.len() >= GRAINS {
                    break;
                }
                let (x, y, s) = (self.span(-1.0, 1.0), self.span(0.5, 1.0), self.roll());
                self.specks.push(Speck {
                    kind: Grain::Spray,
                    at,
                    speed: [x * 0.055 * k, -y * 0.125 * k],
                    depth,
                    age: 0.0,
                    life: 0.30,
                    size: (0.0007 + 0.0006 * s) * k.sqrt(),
                    seed: s,
                });
            }
        }
        self.rings.retain_mut(|r| {
            r.age += dt;
            r.age < r.life
        });
        // ---- kıvılcım, kül, toz, duman
        for i in 0..self.pictures[now].sources.len().min(6) {
            let (kind, rate, spot, depth) = {
                let s = &self.pictures[now].sources[i];
                (s.kind, s.rate, s.spot, s.depth)
            };
            // kül, çekimin istediği kadar yağar
            let fall = if kind == Grain::Ash { v[14] } else { 1.0 };
            self.owed[i + 1] += rate * busy * fall * dt;
            while self.owed[i + 1] >= 1.0 {
                self.owed[i + 1] -= 1.0;
                if self.specks.len() >= GRAINS {
                    continue;
                }
                let (a, b, c, d) = (self.roll(), self.roll(), self.roll(), self.roll());
                let near = (depth + (c - 0.5) * 0.36).clamp(0.05, 1.15);
                let k = Self::near(near);
                let (speed, life, size) = match kind {
                    Grain::Ember => (
                        [(a - 0.4) * 0.05, -0.05 - 0.09 * d],
                        2.0 + 2.4 * c,
                        0.0009 + 0.0012 * d,
                    ),
                    Grain::Ash => (
                        [0.012 + 0.02 * a, 0.020 + 0.022 * d],
                        6.0 + 4.0 * c,
                        0.0012 + 0.0014 * d,
                    ),
                    Grain::Smoke => (
                        [0.004 + 0.010 * a, -0.022 - 0.014 * d],
                        5.0 + 3.0 * c,
                        0.020 + 0.016 * d,
                    ),
                    _ => (
                        [(a - 0.5) * 0.010, (d - 0.6) * 0.010],
                        5.0 + 4.0 * c,
                        0.0007 + 0.0009 * d,
                    ),
                };
                let k = if kind == Grain::Smoke { 1.0 } else { 0.5 + k };
                self.specks.push(Speck {
                    kind,
                    at: [spot[0] + (a - 0.5) * spot[2], spot[1] + (b - 0.5) * spot[3]],
                    speed: speed.map(|s| s * k),
                    depth: near,
                    age: 0.0,
                    life,
                    size: size * k,
                    seed: (a * 7.0 + c).fract(),
                });
            }
        }
        let t = v[0];
        // füze arkasında duman bırakır, yanan parça da tüter
        let mut left = Vec::new();
        for s in &self.specks {
            let often = match s.kind {
                Grain::Rocket => 60.0,
                Grain::Chunk if s.size > 0.004 => 16.0,
                _ => 0.0,
            };
            if often > 0.0 && (s.age * often).floor() != ((s.age + dt) * often).floor() {
                left.push((
                    s.at,
                    s.depth,
                    s.size,
                    s.kind == Grain::Rocket,
                    s.seed + s.age,
                ));
            }
        }
        for (at, depth, size, rocket, seed) in left {
            if self.specks.len() < GRAINS {
                self.specks.push(Speck {
                    kind: if rocket { Grain::Smoke } else { Grain::Blaze },
                    at,
                    speed: [0.0, -0.01],
                    depth,
                    age: if rocket { 0.5 } else { 0.35 },
                    life: if rocket { 2.6 } else { 1.0 },
                    size: size * if rocket { 2.6 } else { 2.0 },
                    seed: (seed * 7.7).fract(),
                });
            }
        }
        self.specks.retain_mut(|s| {
            s.age += dt;
            let near = Self::near(s.depth).sqrt();
            match s.kind {
                Grain::Blaze => {
                    let slow = (-dt * 2.6).exp();
                    s.speed = [s.speed[0] * slow, s.speed[1] * slow - 0.035 * dt];
                }
                Grain::Spark => {
                    let slow = (-dt * 1.9).exp();
                    s.speed = [s.speed[0] * slow, s.speed[1] * slow + 0.42 * near * dt];
                }
                Grain::Chunk | Grain::Shard => s.speed[1] += 0.85 * near * dt,
                Grain::Rocket => s.speed = s.speed.map(|v| v * (1.0 + 1.1 * dt)),
                Grain::Tracer | Grain::Jet | Grain::Flare | Grain::Shade => {}
                Grain::Spray => s.speed[1] += 0.95 * Self::near(s.depth) * dt,
                Grain::Ember => s.speed[0] += drift(t * 2.0 + s.at[1] * 30.0, s.seed) * 0.11 * dt,
                Grain::Ash => s.speed[0] = 0.02 + 0.026 * drift(t * 1.2 + s.at[1] * 14.0, s.seed),
                Grain::Mote => {
                    s.speed = [
                        0.006 * drift(t * 0.7, s.seed),
                        0.005 * drift(t * 0.6, s.seed + 0.5) - 0.001,
                    ]
                }
                Grain::Smoke => {}
            }
            s.at[0] += s.speed[0] * dt;
            s.at[1] += s.speed[1] * dt;
            s.age < s.life
        });
        self.sway(dt, t);
        for d in &mut self.pictures[now].dolls {
            d.step(dt);
        }
        self.trickle(dt, v[12] * rain.max(0.4), wide, t);
    }

    /// Camdaki damlalar: küçükler durur, birleşip ağırlaşan kayar, arkasında kuruyan bir iz bırakır
    fn trickle(&mut self, dt: f32, amount: f32, wide: f32, t: f32) {
        self.owed[7] += amount * 13.0 * dt;
        while self.owed[7] >= 1.0 {
            self.owed[7] -= 1.0;
            let (a, b, c, d) = (self.roll(), self.roll(), self.roll(), self.roll());
            if self.beads.iter().filter(|b| !b.trail).count() < 110 {
                self.beads.push(Bead {
                    at: [a * wide, b * 1.05 - 0.05],
                    size: 0.0060 + 0.0150 * c * c + if d > 0.86 { 0.018 } else { 0.0 },
                    speed: 0.0,
                    age: 0.0,
                    seed: d,
                    trail: false,
                    gone: 0.0,
                    rest: 0.15 + 0.9 * a,
                });
            }
        }
        // birleşme: kayan damla yolundaki küçükleri içine alır
        for i in 0..self.beads.len() {
            if self.beads[i].trail || self.beads[i].size < 0.0230 {
                continue;
            }
            for j in 0..self.beads.len() {
                if i == j || self.beads[j].size <= 0.0 || self.beads[j].size > self.beads[i].size {
                    continue;
                }
                let (a, b) = (&self.beads[i], &self.beads[j]);
                if b.trail && b.age < 0.5 {
                    continue;
                }
                let (x, y) = (a.at[0] - b.at[0], a.at[1] - b.at[1]);
                let r = a.size + b.size * 0.6;
                if x * x + y * y < r * r {
                    let add = if b.trail { b.size * 0.25 } else { b.size };
                    let size = (a.size.powi(3) + add.powi(3)).cbrt().min(0.044);
                    self.beads[i].size = size;
                    self.beads[j].size = 0.0;
                }
            }
        }
        let mut left = Vec::new();
        for b in &mut self.beads {
            b.age += dt;
            if b.trail {
                // taze iz incelip kurur; seyrek bir parçası boncuk olup kalır
                let keep = b.seed > KEEP;
                let life = if keep {
                    5.0 + 4.0 * b.seed
                } else {
                    1.8 + 1.4 * b.seed
                };
                b.gone = (b.age / life).min(1.0);
                if b.gone >= 1.0 {
                    b.size = 0.0;
                }
                continue;
            }
            if b.size < 0.0230 {
                // küçük damla çok ağır kurur
                b.size -= 0.00040 * dt;
                continue;
            }
            b.rest -= dt;
            let pull = ((b.size - 0.0195) * 13.0).min(0.34);
            let hold = smooth(-0.35, 0.45, drift(t * 1.4 + b.at[1] * 9.0, b.seed));
            let to = if b.rest > 0.0 {
                0.004
            } else {
                pull * (0.10 + 0.90 * hold)
            };
            b.speed += (to - b.speed) * (1.0 - (-dt * 5.0).exp());
            let step = b.speed * dt;
            b.at[1] += step;
            b.at[0] += drift(b.at[1] * 26.0, b.seed) * step * 0.34;
            b.gone += step;
            if b.gone > b.size * 0.55 {
                b.gone = 0.0;
                b.size -= b.size * 0.0065;
                left.push((b.at, b.size, b.seed + b.at[1] * 41.0));
            }
        }
        for (at, size, seed) in left {
            if self.beads.len() < 460 {
                let r = (seed * 7.13).fract();
                self.beads.push(Bead {
                    at: [at[0], at[1] - size * 0.7],
                    size: size
                        * if r > KEEP {
                            0.22 + 2.4 * (r - KEEP)
                        } else {
                            0.50
                        },
                    speed: 0.0,
                    age: 0.0,
                    seed: r,
                    trail: true,
                    gone: 0.0,
                    rest: 0.0,
                });
            }
        }
        self.beads.retain(|b| b.size > 0.0026 && b.at[1] < 1.08);
    }

    unsafe fn bind(&self, w: &Work, v: &[f32; SIZE], only: [f32; 4], tall: f32, roll: f32) {
        let p = &self.pictures[self.now];
        glUseProgram(w.id);
        let sets: [[f32; 4]; 6] = [
            [v[1], v[2], v[3], tall],
            [v[4], v[5], v[6], v[7]],
            [v[1], v[2], v[0] % 512.0, p.wet],
            p.haze,
            p.base,
            [p.rain * v[14], 0.10, v[11], p.flame],
        ];
        let (sin, cos) = roll.to_radians().sin_cos();
        glUniform4f(w.places[10], cos, sin, 0.0, 0.0);
        for (place, s) in w.places.iter().zip(&sets) {
            glUniform4f(*place, s[0], s[1], s[2], s[3]);
        }
        glUniform4fv(w.places[6], LAMPS as i32, self.lamps.as_ptr() as *const f32);
        glUniform4fv(w.places[7], LAMPS as i32, self.tones.as_ptr() as *const f32);
        glUniform4f(w.places[8], only[0], only[1], only[2], only[3]);
        glUniform4f(w.places[9], v[8], 0.0, 0.0, 0.0);
    }

    /// Sahneyi ekrana çizer. [`noise`]: oyunun gürültü dokusu, [`cover`]: ekranı kaplayan dört köşe
    /// # Safety
    /// Çizim bağlamı bu iş parçacığında etkin olmalıdır.
    pub unsafe fn draw(&mut self, shot: &Shot, size: [i32; 2], noise: u32, cover: u32) {
        let mut v = shot.value;
        let wide = size[0] as f32 / size[1].max(1) as f32;
        if shot.picture >= self.pictures.len() {
            return;
        }
        if shot.picture != self.now || v[0] < self.time - 0.05 || v[25] < self.clock - 0.05 {
            // kesme: camdaki damlalar kalır, sahnenin kendisi baştan kurulur ve yağmur çoktan yağıyordur
            self.now = shot.picture;
            self.since = v[0];
            self.falling.clear();
            self.rings.clear();
            self.specks.clear();
            self.cracks.clear();
            for d in &mut self.pictures[self.now].dolls {
                d.stand();
            }
            (self.trauma, self.gust, self.nod) = (0.0, 0.0, [0.0; 2]);
            (self.burst[4], self.wave[3]) = (9.0, 9.0);
            self.owed = [0.0; 8];
            self.time = v[0];
            self.clock = v[25];
            self.frame = [v[1], v[2], v[3]];
            self.walked = vec![0.0; self.pictures[self.now].cast.len()];
            let warm = if self.pictures[self.now].sources.is_empty() {
                40
            } else {
                130
            };
            for _ in 0..warm {
                self.stand(0.0, &v);
                self.tick(1.0 / 24.0, &v, wide);
            }
        }
        let whole = (v[0] - self.time).clamp(0.0, 0.25);
        self.time = v[0];
        // olaylar sahnenin saatiyle başlar
        let from = self.clock;
        self.clock = v[25];
        let due: Vec<Hit> = self.pictures[self.now]
            .hits
            .iter()
            .filter(|h| h.at > from && h.at <= v[25])
            .cloned()
            .collect();
        for h in &due {
            self.strike(h);
        }
        let mut left = whole;
        let mut lens = self.stand(0.0, &v);
        while left > 0.0 {
            let dt = left.min(1.0 / 30.0);
            // ağır çekimde parçacıklar da yavaşlar
            let slow = 1.0 - lens[4].clamp(0.0, 0.95);
            lens = self.stand(dt, &v);
            self.tick(dt * slow, &v, wide);
            self.trauma = (self.trauma - dt * (0.55 + 0.9 * self.trauma)).max(0.0);
            self.gust *= (-dt * 1.7 * slow).exp();
            self.burst[4] += dt * slow;
            self.wave[3] += dt * slow;
            left -= dt;
        }
        let calm = v[9] == 0.0;
        self.gust = self.gust.max(lens[3]);
        if calm {
            // hareketi azalt: kamera yatmaz, savrulmaz
            (lens[1], lens[2], lens[5]) = (lens[1] * 0.3, 0.0, 0.0);
        }
        // elde tutulan kamera, sarsıntı ve yatma
        let (t, hand) = (v[0], v[9]);
        let jolt = (self.trauma.max(lens[0])).powi(2) * if calm { 0.15 } else { 1.0 };
        v[3] *= 1.0 - lens[1].clamp(-0.5, 0.9);
        v[1] += v[3] * (hand * 0.0052 * drift(t * 1.15, 0.3) + jolt * 0.050 * drift(t * 31.0, 0.1));
        v[2] += v[3] * (hand * 0.0046 * drift(t * 1.32, 0.8) + jolt * 0.038 * drift(t * 37.0, 0.6));
        v[4] += hand * 0.004 * drift(t * 0.9, 0.1);
        v[5] += hand * 0.003 * drift(t * 0.8, 0.6);
        let roll =
            v[26] + lens[2] + hand * 0.35 * drift(t * 0.8, 0.5) + jolt * 2.6 * drift(t * 27.0, 0.9);
        let tall = v[3] / wide;
        let (sin, cos) = roll.to_radians().sin_cos();
        let reach = [
            (v[3] * cos.abs() + tall * sin.abs()) * 0.5,
            (tall * cos.abs() + v[3] * sin.abs()) * 0.5,
        ];
        // geniş ekranda çerçeve resmin dışına taşmaz
        v[2] = if reach[1] * 2.0 < TALL {
            v[2].clamp(reach[1], TALL - reach[1])
        } else {
            TALL * 0.5
        };
        v[1] = if reach[0] < 0.5 {
            v[1].clamp(reach[0], 1.0 - reach[0])
        } else {
            0.5
        };
        // kameranın bu karedeki yolu: hızlıysa görüntü iz bırakır
        if whole > 0.0 {
            let was = self.frame;
            // aynı çizimde kesme: çerçeve bir anda atlarsa iz kalmaz
            let far = ((v[1] - was[0]).abs() + (v[2] - was[1]).abs()) / v[3];
            let cut = far > 0.14 + whole * 2.0 || (was[2] / v[3]).ln().abs() > 0.25 + whole * 3.0;
            let open = if cut {
                0.0
            } else {
                (1.0 / 40.0 / whole).min(1.2)
            };
            self.path = [
                (v[1] - was[0]) / v[3] * open + lens[5] * 0.25,
                -(v[2] - was[1]) / tall * open,
                (was[2] / v[3] - 1.0) * open,
            ];
        }
        self.frame = [v[1], v[2], v[3]];
        self.lights(t);
        let fine = v[19];
        let scale = if fine >= 2.0 {
            1.0
        } else if fine >= 1.0 {
            0.85
        } else {
            0.66
        };
        let body = size.map(|s| (s as f32 * scale).round() as i32);
        let (stage, actor, mask) = if fine >= 1.0 { (0, 1, 7) } else { (5, 6, 8) };
        self.scene.fit(body[0], body[1]);
        self.ripple.fit(size[0] / 3, size[1] / 3);
        self.glass.fit(size[0] / 2, size[1] / 2);
        for g in &mut self.glow {
            g.fit(size[0] / 6, size[1] / 6);
        }
        self.vertices.clear();
        self.indices.clear();
        // ---- camdaki damlalar ve su halkaları
        let glass = v[12] > 0.0 && !self.beads.is_empty();
        if glass {
            let beads = std::mem::take(&mut self.beads);
            for pass in [true, false] {
                for b in beads.iter().filter(|b| b.trail == pass) {
                    let streak = b.trail && b.seed <= KEEP;
                    let shrink = if b.trail { 1.0 - 0.60 * b.gone } else { 1.0 };
                    let long = if streak {
                        2.6
                    } else {
                        1.0 + (b.speed * 1.6).min(0.5)
                    };
                    let at = [
                        v[1] + (b.at[0] / wide - 0.5) * v[3],
                        v[2] + (b.at[1] - 0.5) * tall,
                    ];
                    let r = b.size * shrink * tall;
                    let grow = smooth(0.0, 0.10, b.age);
                    let fade = if b.trail {
                        1.0 - smooth(0.25, 1.0, b.gone)
                    } else {
                        1.0
                    };
                    self.bit(
                        at,
                        [r, 0.0],
                        [0.0, r * long],
                        [1.0, 1.0, 1.0, grow * fade],
                        if streak { 1.0 } else { 0.0 },
                        (b.speed * 6.0).min(1.0),
                        0.0,
                        1.0,
                        at,
                    );
                }
            }
            self.beads = beads;
        }
        let glass_end = self.indices.len();
        let rings = std::mem::take(&mut self.rings);
        if fine >= 1.0 {
            for r in rings.iter().filter(|r| !r.solid) {
                let p = &self.pictures[self.now];
                let flat = ((r.at[1] - p.horizon) * 0.95).clamp(0.08, 0.42);
                let age = r.age / r.life;
                let at = Self::place(&v, r.at, r.depth);
                let strong = r.strong * (1.0 - age).powf(1.3);
                self.bit(
                    at,
                    [r.size, 0.0],
                    [0.0, r.size * flat],
                    [1.0, 1.0, 1.0, strong],
                    (age * 1.25).sqrt().min(1.0),
                    7.5,
                    0.0,
                    1.0,
                    r.at,
                );
            }
        }
        let ring_end = self.indices.len();
        // ---- gölgeler ve yansımalar, sonra uzaktan yakına kişiler; aralarına kendi uzaklığındaki damlalar girer
        let mut plan: Vec<(Brush, usize)> = Vec::new();
        let count = self.pictures[self.now].cast.len();
        let wet = self.pictures[self.now].wet > 0.0;
        for i in 0..count {
            let p = &self.pictures[self.now];
            let c = &p.cast[i];
            if c.edge & 8 != 0 || p.plane[0] == 0.0 {
                continue;
            }
            let foot = [c.spot[0] + c.spot[2] * 0.5, c.spot[1] + c.spot[3] * 0.985];
            let half = c.spot[2] * 0.55;
            let (half, foot, depth0) = (half, foot, c.depth);
            let (s, depth) = self.come(i, foot);
            if depth - depth0 > 0.5 {
                continue;
            }
            let at = Self::place(&v, s, depth);
            self.bit(
                at,
                [half, 0.0],
                [0.0, half * 0.20],
                [0.0, 0.0, 0.0, 0.55],
                5.0,
                0.0,
                0.0,
                1.0,
                s,
            );
        }
        plan.push((Brush::Bit, self.indices.len()));
        if wet {
            for i in 0..count {
                if self.pictures[self.now].cast[i].edge & 8 == 0 {
                    self.actor(i, &v, true);
                }
            }
            plan.push((Brush::Actor, self.indices.len()));
        }
        let (falling, specks) = (
            std::mem::take(&mut self.falling),
            std::mem::take(&mut self.specks),
        );
        let mut order: Vec<usize> = (0..count).collect();
        let far = |f: &Self, i: usize| f.pictures[f.now].cast[i].depth + f.stances[i][acting::Z];
        order.sort_by(|a, b| {
            let d = |i: usize| self.stances[i][acting::Z] != 0.0;
            if d(*a) || d(*b) {
                far(self, *a).total_cmp(&far(self, *b))
            } else {
                a.cmp(b)
            }
        });
        let mut from = -1.0f32;
        for n in 0..=count {
            let i = order.get(n).copied().unwrap_or(0);
            let to = if n < count { far(self, i) } else { 9.0 };
            self.small(&v, &falling, &rings, &specks, from, to.max(from));
            plan.push((Brush::Bit, self.indices.len()));
            if n == count {
                break;
            }
            from = to.max(from);
            self.actor(i, &v, false);
            let face = self.pictures[self.now]
                .faces
                .iter()
                .position(|f| f.cast == i);
            plan.push((face.map_or(Brush::Actor, Brush::Face), self.indices.len()));
            self.panels(i, &v);
            self.eyes(i, &v);
            plan.push((Brush::Bit, self.indices.len()));
        }
        (self.falling, self.specks, self.rings) = (falling, specks, rings);
        // ---- ekran kartı
        let bind = |unit: u32, id: u32| {
            glActiveTexture(TEXTURE_0 + unit);
            glBindTexture(TEXTURE_2D, id);
        };
        glBindBuffer(ARRAY_BUFFER, self.buffers[0]);
        glBufferData(
            ARRAY_BUFFER,
            std::mem::size_of_val(&self.vertices[..]) as isize,
            self.vertices.as_ptr() as *const c_void,
            STREAM_DRAW,
        );
        glBindBuffer(INDEX_BUFFER, self.buffers[1]);
        glBufferData(
            INDEX_BUFFER,
            (self.indices.len() * 2) as isize,
            self.indices.as_ptr() as *const c_void,
            STREAM_DRAW,
        );
        for i in 0..6 {
            glEnableVertexAttribArray(i);
        }
        layout(0);
        glDisable(SCISSOR_TEST);
        glEnable(BLEND);
        let run = |from: usize, to: usize| {
            if to > from {
                glDrawElements(
                    TRIANGLES,
                    (to - from) as i32,
                    UNSIGNED_SHORT,
                    (from * 2) as *const c_void,
                );
            }
        };
        let open = |s: &Surface| {
            glBindFramebuffer(FRAMEBUFFER, s.frame);
            glViewport(0, 0, s.size[0], s.size[1]);
            glClearColor(0.0, 0.0, 0.0, 0.0);
            glClear(COLOR_BIT);
        };
        for unit in 3..8 {
            bind(unit, 0);
        }
        bind(0, 0);
        open(&self.glass);
        if glass {
            glBlendFunc(ONE, ONE_MINUS_SRC_ALPHA);
            self.bind(&self.works[4], &v, [0.0; 4], tall, 0.0);
            run(0, glass_end);
        }
        open(&self.ripple);
        glBlendFunc(ONE, ONE);
        self.bind(&self.works[3], &v, [0.0; 4], tall, roll);
        run(glass_end, ring_end);
        bind(0, shot.textures[0]);
        bind(2, noise);
        bind(3, shot.textures[2]);
        bind(4, self.ripple.texture);
        bind(5, shot.textures[1]);
        for id in shot.textures {
            glBindTexture(TEXTURE_2D, id);
            glTexParameteri(TEXTURE_2D, MIN_FILTER, LINEAR);
            glTexParameteri(TEXTURE_2D, MAG_FILTER, LINEAR);
        }
        bind(5, shot.textures[1]);
        open(&self.scene);
        glDisable(BLEND);
        self.bind(&self.works[stage], &v, [0.0; 4], tall, roll);
        glBindBuffer(ARRAY_BUFFER, cover);
        for i in 1..6 {
            glDisableVertexAttribArray(i);
        }
        glVertexAttribPointer(0, 2, FLOAT, 0, 8, std::ptr::null());
        glDrawArrays(TRIANGLE_STRIP, 0, 4);
        glBindBuffer(ARRAY_BUFFER, self.buffers[0]);
        for i in 1..6 {
            glEnableVertexAttribArray(i);
        }
        layout(0);
        // saydamlık kanalı odağı taşır: renkler yazılırken ona dokunulmaz
        glEnable(BLEND);
        glBlendFunc(ONE, ONE_MINUS_SRC_ALPHA);
        glColorMask(1, 1, 1, 0);
        let page = self.pictures[self.now].page;
        let fine_step = [0.0, 0.0, 2.6 / page[0], 2.6 / page[1]];
        self.bind(&self.works[actor], &v, fine_step, tall, roll);
        if !self.pictures[self.now].faces.is_empty() {
            self.bind(&self.works[mask], &v, fine_step, tall, roll);
        }
        self.bind(&self.works[2], &v, fine_step, tall, roll);
        let (mut at, mut last) = (ring_end, None);
        for &(brush, to) in &plan {
            if to == at {
                continue;
            }
            if last != Some(brush) {
                match brush {
                    Brush::Actor => glUseProgram(self.works[actor].id),
                    Brush::Bit => glUseProgram(self.works[2].id),
                    Brush::Face(n) => {
                        let (w, p) = (&self.works[mask], &self.pictures[self.now]);
                        let f = &p.faces[n];
                        let c = &p.cast[f.cast];
                        let set = Self::pose(&self.stances[f.cast], &v);
                        // sayfadaki yerden çizimdeki yere geçiş
                        let k = [
                            page[0] * c.spot[2] / c.page[2],
                            page[1] * c.spot[3] / c.page[3],
                        ];
                        glUseProgram(w.id);
                        glUniform4fv(w.places[11], 6, f.set.as_ptr() as *const f32);
                        glUniform4fv(w.places[12], 3, set.as_ptr() as *const f32);
                        glUniform4f(
                            w.places[13],
                            k[0],
                            k[1],
                            c.spot[0] - c.page[0] / page[0] * k[0],
                            c.spot[1] - c.page[1] / page[1] * k[1],
                        );
                    }
                }
                last = Some(brush);
            }
            run(at, to);
            at = to;
        }
        let blur = v[10];
        let focus = fine >= 2.0 && blur > 0.0;
        if focus {
            glColorMask(0, 0, 0, 1);
            glDisable(BLEND);
            self.bind(
                &self.works[1],
                &v,
                [1.0, 0.0, fine_step[2], fine_step[3]],
                tall,
                roll,
            );
            let mut at = ring_end;
            for (k, &(brush, to)) in plan.iter().enumerate() {
                if brush != Brush::Bit && !(wet && k == 1) {
                    run(at, to);
                }
                at = to;
            }
        }
        glColorMask(1, 1, 1, 1);
        glDisable(BLEND);
        // ---- parıltı ve son geçiş
        glBindBuffer(ARRAY_BUFFER, cover);
        for i in 1..6 {
            glDisableVertexAttribArray(i);
        }
        glVertexAttribPointer(0, 2, FLOAT, 0, 8, std::ptr::null());
        let sweep = |pass: &Pass, from: u32, to: &Surface, step: [f32; 4]| {
            glBindFramebuffer(FRAMEBUFFER, to.frame);
            glViewport(0, 0, to.size[0], to.size[1]);
            glUseProgram(pass.id);
            bind(0, from);
            if pass.step >= 0 {
                glUniform4f(pass.step, step[0], step[1], step[2], step[3]);
            }
            glDrawArrays(TRIANGLE_STRIP, 0, 4);
        };
        let [w, h] = self.glow[0].size.map(|s| s as f32);
        sweep(
            &self.shine,
            self.scene.texture,
            &self.glow[0],
            [0.25 / w, 0.25 / h, 0.52, 0.0],
        );
        for spread in [1.0, 2.4] {
            sweep(
                &self.blur,
                self.glow[0].texture,
                &self.glow[1],
                [spread / w, 0.0, 0.0, 0.0],
            );
            sweep(
                &self.blur,
                self.glow[1].texture,
                &self.glow[0],
                [0.0, spread / h, 0.0, 0.0],
            );
        }
        bind(6, self.glow[0].texture);
        bind(7, self.glass.texture);
        let p = &self.pictures[self.now];
        let quick = fine >= 1.0
            && (self.path[0].abs() + self.path[1].abs() > 0.006 || self.path[2].abs() > 0.012);
        let pass = &self.last[if quick { 2 } else { usize::from(focus) }];
        // çizimdeki noktanın ekrandaki yeri
        let seen = |x: f32, y: f32, depth: f32| {
            let at = Self::place(&v, [x, y], depth);
            let d = [at[0] - v[1], at[1] - v[2]];
            [
                0.5 + (d[0] * cos + d[1] * sin) / v[3],
                0.5 - (d[1] * cos - d[0] * sin) / tall,
            ]
        };
        let age = self.wave[3];
        let ring = seen(self.wave[0], self.wave[1], self.wave[2]);
        let wave = if age < 0.8 && fine >= 1.0 {
            [
                ring[0],
                ring[1],
                0.05 + age * 1.5,
                0.045 * (1.0 - age / 0.8).powi(2),
            ]
        } else {
            [0.0; 4]
        };
        let warm = self.burst[3]
            * (-self.burst[4] * 5.0).exp()
            * (1.0 - 0.75 * v[27])
            * (1.0 - 0.45 * self.pictures[self.now].flame);
        let split = |n: usize| self.cracks.get(n).copied().unwrap_or([0.0; 4]);
        glUseProgram(pass.id);
        let look: [[f32; 4]; 9] = [
            [wide, v[0] % 512.0, v[13], blur],
            p.dark,
            p.bright,
            [v[15], v[16], v[17], v[18]],
            wave,
            [self.path[0], self.path[1], self.path[2], 0.0],
            split(0),
            split(1),
            [1.0, 0.62, 0.30, warm],
        ];
        glUniform4fv(pass.look, 9, look.as_ptr() as *const f32);
        let screen = Surface {
            frame: 0,
            texture: 0,
            size,
        };
        sweep(pass, self.scene.texture, &screen, [0.0; 4]);
        for i in 1..6 {
            glEnableVertexAttribArray(i);
        }
        glEnable(BLEND);
        glBlendFunc(ONE, ONE_MINUS_SRC_ALPHA);
        glActiveTexture(TEXTURE_0);
    }

    /// Karanlıkta parlayan gözler: başla birlikte gider
    fn eyes(&mut self, i: usize, v: &[f32; SIZE]) {
        let k = self.stances[i][acting::GLOW];
        if k <= 0.0 {
            return;
        }
        let list: Vec<_> = self.pictures[self.now]
            .sparks
            .iter()
            .filter(|s| s.0 == i)
            .copied()
            .collect();
        for (_, at, r, c) in list {
            let spot = self.pictures[self.now].cast[i].spot;
            let b = self.bend(
                i,
                (at[0] - spot[0]) / spot[2],
                (at[1] - spot[1]) / spot[3],
                v[0],
            );
            let (s, depth) = self.come(i, [at[0] + b[0], at[1] + b[1]]);
            let live = k * (0.85 + 0.15 * drift(v[0] * 7.0, at[0] * 9.0));
            let r = r * self.stances[i][acting::S];
            self.bit(
                Self::place(v, s, depth),
                [r, 0.0],
                [0.0, r],
                [c[0], c[1], c[2], live.min(1.0)],
                12.0,
                0.0,
                0.0,
                0.0,
                s,
            );
        }
    }

    /// Kişinin üstündeki canlı yüzeyler: televizyon camı (köşeleri yuvarlak, çizimdeki kasa gibi hafif eğik)
    fn panels(&mut self, i: usize, v: &[f32; SIZE]) {
        let name = self.pictures[self.now].cast[i].name;
        if !matches!(name, "Tv" | "Screen") {
            return;
        }
        let depth = self.pictures[self.now].cast[i].depth;
        let screens: Vec<([f32; 4], f32)> = self.pictures[self.now].screens.to_vec();
        for (r, k) in screens {
            let s = [r[0], r[1]];
            let at = Self::place(v, s, depth);
            self.bit(
                at,
                [r[2], r[2] * SLANT],
                [0.0, r[3]],
                [0.46, 0.55, 0.61, k],
                6.0,
                0.0,
                0.0,
                1.0,
                s,
            );
        }
    }

    /// İki kişi arasındaki derinlikte duran damlalar, sıçramalar ve kıvılcımlar
    fn small(
        &mut self,
        v: &[f32; SIZE],
        falling: &[Falling],
        rings: &[Ring],
        specks: &[Speck],
        from: f32,
        to: f32,
    ) {
        let inside = |d: f32| d >= from && d < to;
        let haze = self.pictures[self.now].haze;
        let flash = 1.0 + v[11] * 5.0;
        let wash = |l: [f32; 3], k: f32| {
            [0, 1, 2].map(|i| (haze[i] * 1.3 * flash + 0.16 + l[i] * 0.55) * k)
        };
        for f in falling.iter().filter(|f| inside(f.depth + 0.015)) {
            let k = Self::near(f.depth);
            let speed = 2.3 * k + 0.35;
            let long = (speed * 0.024).min(0.075);
            // damlanın ucu yere değince çizgi yerde biter
            let low = f.at[1] - f.left * speed;
            let y = low - long * 0.5;
            let s = [f.at[0] - (f.at[1] - y) * -0.10, y];
            let l = self.light_at(s, f.depth);
            let c = wash(l, f.light);
            let at = Self::place(v, s, f.depth);
            let half = (0.00052 + 0.00072 * k) * v[3].max(0.35).sqrt();
            self.bit(
                at,
                [half, 0.0],
                [-0.10 * long * 0.5, long * 0.5],
                [c[0] + 0.16, c[1] + 0.19, c[2] + 0.22, 0.52 + 0.24 * k],
                0.0,
                0.0,
                0.0,
                0.35,
                s,
            );
        }
        for r in rings.iter().filter(|r| inside(r.depth + 0.02)) {
            let life = if r.solid { 0.16 } else { 0.20 };
            if r.age > life {
                continue;
            }
            let k = Self::near(r.depth);
            let c = wash(self.light_at(r.at, r.depth), 1.25);
            let (w, h) = if r.solid {
                (0.0042 * k, 0.0030 * k)
            } else {
                (0.0062 * k, 0.0060 * k)
            };
            let (w, h) = (w * (0.7 + 0.6 * r.seed), h * (0.7 + 0.6 * r.strong));
            let grow = 0.55 + 0.75 * r.age / life;
            let s = [r.at[0], r.at[1] - h];
            let at = Self::place(v, s, r.depth);
            self.bit(
                at,
                [w * grow, 0.0],
                [0.0, h],
                [c[0], c[1], c[2], 0.72],
                1.0,
                r.seed,
                r.age / life,
                0.45,
                r.at,
            );
        }
        for s in specks.iter().filter(|s| inside(s.depth)) {
            let f = s.age / s.life;
            let at = Self::place(v, s.at, s.depth);
            match s.kind {
                Grain::Spray => {
                    let c = wash(self.light_at(s.at, s.depth), 1.5);
                    let k = 0.012;
                    self.bit(
                        at,
                        [s.size, 0.0],
                        [s.speed[0] * k, (s.speed[1] * k).abs().max(s.size)],
                        [c[0], c[1], c[2], 0.85 * (1.0 - f)],
                        2.0,
                        0.0,
                        0.0,
                        0.4,
                        s.at,
                    );
                }
                Grain::Ember => {
                    let glow = (0.65 + 0.35 * drift(s.age * 11.0, s.seed))
                        * smooth(1.0, 0.6, f)
                        * smooth(0.0, 0.08, f);
                    let (x, y) = (s.speed[0] * 0.03, s.speed[1] * 0.03);
                    self.bit(
                        at,
                        [s.size, 0.0],
                        [x, y.abs().max(s.size)],
                        [1.0, 0.62 - 0.34 * f, 0.20 - 0.14 * f, glow],
                        2.0,
                        0.0,
                        0.0,
                        0.0,
                        s.at,
                    );
                }
                Grain::Ash => {
                    let a = s.age * (1.5 + 2.0 * s.seed) + s.seed * 6.0;
                    let flip = (a * 1.3).cos() * 0.75 + 0.25;
                    let l = self.light_at(s.at, s.depth);
                    let g = 0.30 + 0.25 * s.seed;
                    self.bit(
                        at,
                        [s.size * a.cos(), s.size * a.sin()],
                        [-s.size * a.sin() * flip, s.size * a.cos() * flip],
                        [
                            g + l[0] * 0.5,
                            g + l[1] * 0.45,
                            g + l[2] * 0.42,
                            0.85 * smooth(0.0, 0.1, f) * smooth(1.0, 0.85, f),
                        ],
                        3.0,
                        0.0,
                        0.0,
                        1.0,
                        s.at,
                    );
                }
                Grain::Mote => {
                    let b = smooth(0.0, 0.25, f)
                        * smooth(1.0, 0.7, f)
                        * (0.55 + 0.45 * drift(s.age * 1.6, s.seed));
                    let l = self.light_at(s.at, s.depth);
                    self.bit(
                        at,
                        [s.size, 0.0],
                        [0.0, s.size],
                        [0.85 + l[0], 0.78 + l[1], 0.58 + l[2], 0.42 * b.max(0.0)],
                        2.0,
                        0.0,
                        0.0,
                        0.0,
                        s.at,
                    );
                }
                Grain::Blaze => {
                    let r = s.size * (0.45 + 1.25 * f.sqrt());
                    let a = s.seed * TAU;
                    self.bit(
                        at,
                        [r * a.cos(), r * a.sin()],
                        [-r * a.sin(), r * a.cos()],
                        [1.0, 1.0, 1.0, smooth(0.0, 0.05, f)],
                        8.0,
                        s.seed,
                        f,
                        0.94,
                        s.at,
                    );
                }
                Grain::Spark | Grain::Tracer | Grain::Rocket => {
                    let fast = (s.speed[0].powi(2) + s.speed[1].powi(2)).sqrt().max(1e-4);
                    let long = match s.kind {
                        Grain::Tracer => 0.11,
                        Grain::Rocket => 0.016,
                        _ => (fast * 0.030).max(s.size * 1.5),
                    };
                    let d = [s.speed[0] / fast, s.speed[1] / fast];
                    let cool = if s.kind == Grain::Spark { f } else { 0.0 };
                    self.bit(
                        at,
                        [-d[1] * s.size, d[0] * s.size],
                        [d[0] * long, d[1] * long],
                        [
                            1.0,
                            0.80 - 0.45 * cool,
                            0.45 - 0.35 * cool,
                            smooth(1.0, 0.5, f),
                        ],
                        10.0,
                        0.0,
                        0.0,
                        0.0,
                        s.at,
                    );
                    if s.kind == Grain::Rocket {
                        self.bit(
                            at,
                            [s.size * 11.0, 0.0],
                            [0.0, s.size * 11.0],
                            [1.0, 0.66, 0.32, 0.9],
                            12.0,
                            0.0,
                            0.0,
                            0.0,
                            s.at,
                        );
                    }
                }
                Grain::Chunk | Grain::Shard => {
                    let a = s.seed * TAU + s.age * (5.0 + 14.0 * s.seed);
                    let flat = (s.age * (6.0 + 9.0 * s.seed) + s.seed * 9.0).cos();
                    let l = self.light_at(s.at, s.depth);
                    let c = if s.kind == Grain::Shard {
                        [
                            0.55 + l[0] * 0.5,
                            0.64 + l[1] * 0.5,
                            0.70 + l[2] * 0.5,
                            0.80,
                        ]
                    } else {
                        // patlamadan yeni çıkan parça kor hâlinde, uçarken kararır
                        let hot = smooth(0.35, 0.05, f);
                        [
                            0.07 + l[0] * 0.30 + 1.6 * hot,
                            0.06 + l[1] * 0.26 + 0.9 * hot,
                            0.055 + l[2] * 0.22 + 0.25 * hot,
                            1.0,
                        ]
                    };
                    let fade = smooth(1.0, 0.8, f) * smooth(0.0, 0.10, f);
                    self.bit(
                        at,
                        [s.size * a.cos(), s.size * a.sin()],
                        [-s.size * a.sin() * flat, s.size * a.cos() * flat],
                        [c[0], c[1], c[2], c[3] * fade],
                        if s.kind == Grain::Shard { 13.0 } else { 3.0 },
                        0.0,
                        0.0,
                        if s.kind == Grain::Shard { 0.35 } else { 1.0 },
                        s.at,
                    );
                }
                Grain::Jet => {
                    let fast = (s.speed[0].powi(2) + s.speed[1].powi(2)).sqrt().max(1e-4);
                    let d = [s.speed[0] / fast, s.speed[1] / fast];
                    self.bit(
                        at,
                        [-d[1] * s.size, d[0] * s.size * 0.45],
                        [d[0] * s.size, d[1] * s.size],
                        [haze[0] * 0.30, haze[1] * 0.30, haze[2] * 0.36, 1.0],
                        11.0,
                        0.0,
                        0.0,
                        1.0,
                        s.at,
                    );
                    let tail = [
                        s.at[0] - d[0] * s.size * 0.95,
                        s.at[1] - d[1] * s.size * 0.95,
                    ];
                    self.bit(
                        Self::place(v, tail, s.depth),
                        [s.size * 0.5, 0.0],
                        [0.0, s.size * 0.5],
                        [1.0, 0.60, 0.28, 0.95],
                        12.0,
                        0.0,
                        0.0,
                        0.0,
                        tail,
                    );
                }
                Grain::Flare => {
                    let k = (1.0 - f) * (1.0 - f);
                    self.bit(
                        at,
                        [s.size * (0.7 + 0.5 * f), 0.0],
                        [0.0, s.size * (0.7 + 0.5 * f)],
                        [1.0, 0.82, 0.52, k],
                        12.0,
                        0.0,
                        0.0,
                        0.0,
                        s.at,
                    );
                }
                Grain::Shade => {
                    self.bit(
                        at,
                        [s.size * 0.62, 0.0],
                        [0.0, s.size],
                        [
                            0.0,
                            0.0,
                            0.0,
                            0.82 * smooth(0.0, 0.25, f) * smooth(1.0, 0.9, f),
                        ],
                        9.0,
                        s.seed,
                        s.age,
                        1.0,
                        s.at,
                    );
                }
                Grain::Smoke => {
                    let r = s.size * (0.55 + 1.9 * f);
                    self.bit(
                        at,
                        [r, 0.0],
                        [0.0, r],
                        [
                            haze[0] * 0.9,
                            haze[1] * 0.9,
                            haze[2] * 0.9,
                            0.34 * smooth(0.0, 0.2, f) * smooth(1.0, 0.45, f),
                        ],
                        4.0,
                        s.seed,
                        s.age,
                        1.0,
                        s.at,
                    );
                }
            }
        }
        // ışık huzmeleri kendi derinliğinde
        let beams: Vec<Beam> = self.pictures[self.now].beams.clone();
        for (a, b, w, depth, k) in beams {
            if !inside(depth) {
                continue;
            }
            let mid = [(a[0] + b[0]) * 0.5, (a[1] + b[1]) * 0.5];
            let down = [(b[0] - a[0]) * 0.5, (b[1] - a[1]) * 0.5];
            let l = (down[0] * down[0] + down[1] * down[1]).sqrt().max(1e-4);
            let side = [-down[1] / l * w, down[0] / l * w];
            let at = Self::place(v, mid, depth);
            self.bit(
                at,
                side,
                down,
                [1.0, 0.88, 0.66, k],
                7.0,
                0.0,
                0.0,
                0.0,
                mid,
            );
        }
    }
}
