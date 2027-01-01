//! Sinema ressamı: açılışın çizimlerini canlı sahneye çevirir. Her resmin kişisiz arkası, kişileri ve derinlik haritası vardır.
//! Kamera derinlikte gezinir, ışıklar yüzeyi yeniden aydınlatır, yağmur damlası düştüğü yere çarpar, halka halka yayılır, ıslak yol
//! gördüğünü yansıtır, kameranın camına vuran damla yavaşça süzülüp iz bırakır.
//! Ölçü: resmin eni 1, yüksekliği 0,5625; y aşağı doğru artar. Yakınlık 0 (ufuk) ile 1 (kameranın dibi) arasındadır.
use crate::graphics::*;
use crate::renderer::{BLUR, Pass, Surface, Vertex, cover_pass, layout, program, uniform};
use std::f32::consts::{PI, TAU};
use std::ffi::c_void;

const LAYOUT: &str = include_str!("Film.txt");
const TALL: f32 = 0.5625;
/// Çekimin sayıları: 0 saat, 1-2 çerçevenin ortası, 3 eni, 4-5 kayma, 6 derinliğe dalma, 7 kaymanın durduğu yakınlık, 8 odağın yakınlığı,
/// 9 elde tutma, 10 odak dışı bulanıklık, 11 şimşek, 12 camdaki damla, 13 televizyon, 14 yağmur, 15-18 perde rengi ve örtüsü, 19 ayar, 20 ağız
pub const SIZE: usize = 21;
const LAMPS: usize = 6;
const FALLING: usize = 420;
const RINGS: usize = 260;
const GRAINS: usize = 520;

const HEAD: &str = "\
#ifdef GL_FRAGMENT_PRECISION_HIGH
precision highp float;
#else
precision mediump float;
#endif
uniform sampler2D page; uniform sampler2D noise; uniform sampler2D relief; uniform sampler2D light; uniform sampler2D mirror;
uniform vec4 frame; uniform vec4 view; uniform vec4 eye; uniform vec4 haze; uniform vec4 base; uniform vec4 rain;
uniform vec4 lamp[6]; uniform vec4 tone[6];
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
  vec2 p = frame.xy + vec2(vPlace.x - 0.5, 0.5 - vPlace.y) * frame.zw;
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
uniform vec4 frame;
void main() {
  vPlace = place; vBlend = blend; vColor = color; vShape = shape; vView = position;
  vec2 q = (position - frame.xy) / frame.zw; vPage = vec2(q.x + 0.5, 0.5 - q.y);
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
  float d = vShape.x, mode = vShape.y;
  vec2 at = vPlace; float show = 1.0;
  if (mode > 0.5 && mode < 1.5) {
    vec4 m = map(vView + (d - view.w) * (view.xy - view.z * (vView - eye.xy)));
    vec4 r = texture2D(light, vPage);
    vec2 calm = vec2(texture2D(noise, vView * vec2(4.0, 15.0) + eye.z * 0.03).r, 0.5) - 0.5;
    at += ((r.rg - r.ba) * vec2(0.055, 0.05) + calm * vec2(0.010, 0.0)) * vShape.z;
    show = m.g * eye.w * (0.62 - 0.45 * vShape.w);
  }
  vec2 l = vColor.xy * 2.0 - 1.0;
  float gap = 0.0, deep = 0.0, u = l.x / 0.53;
  if (mode > 1.5 && mode < 2.5) {
    // çene: dudak çizgisinin altı aşağı iner, yanak ve boyunda sıfıra söner; açılan yer ağzın içidir
    float m = max(0.0, 1.0 - u * u), wide = max(0.0, 1.0 - l.x * l.x);
    if (vColor.w > 0.0) l = (floor(l * vColor.w * 127.5) + 0.5) / (vColor.w * 127.5);
    u = l.x / 0.53; m = max(0.0, 1.0 - u * u);
    float y = l.y + 0.9 + (vColor.z - 0.5) * min(u * u, 1.6);
    // çizimde zaten açık olan ağız yalnız esner
    if (mode > 2.2) m = 0.0;
    gap = vShape.z * m; deep = y;
    if (y > gap) at.y -= vShape.w * vShape.z * mix(m, wide * wide * 0.8, smoothstep(0.0, 0.6, y)) * smoothstep(1.85, 0.75, y);
  }
  vec4 c = texture2D(mirror, at);
  if (mode > 1.5) {
    float k = dot(l, l);
    show = smoothstep(1.0, 0.72, k);
    if (mode < 2.5) {
      show = smoothstep(1.0, 0.94, abs(l.x)) * smoothstep(1.0, 0.94, abs(l.y));
      if (deep > 0.0 && deep < gap) {
        float g = deep / gap;
        float teeth = smoothstep(0.46, 0.32, g) * smoothstep(0.88, 0.62, abs(u)) * smoothstep(0.10, 0.26, vShape.z) * step(vColor.w, 0.0);
        c = vec4(mix(mix(vec3(0.15, 0.05, 0.05), vec3(0.40, 0.14, 0.13), smoothstep(0.55, 1.0, g)), vec3(0.72, 0.65, 0.58), teeth * 0.85), 1.0);
      }
    }
    if (mode > 3.5) c.rgb *= 1.0 - 0.55 * smoothstep(0.45, 0.8, l.y);
  }
  if (only.x > 0.5) { if (c.a * show < 0.5) discard; gl_FragColor = vec4(abs(d - haze_focus())); return; }
  if (c.a * show < 0.004) discard;
  vec3 col = c.rgb / max(c.a, 0.02);
  vec2 e = only.zw;
  vec3 left = texture2D(mirror, at - vec2(e.x, 0.0)).rgb, top = texture2D(mirror, at - vec2(0.0, e.y)).rgb;
  vec3 n = normalize(vec3(dot(left - c.rgb, vec3(0.5)), dot(top - c.rgb, vec3(0.5)), 1.0));
  vec3 sum = lit(vBlend, d, n);
  vec3 rim = rim1(lamp[0], tone[0], at, e, c.a) + rim1(lamp[1], tone[1], at, e, c.a) + rim1(lamp[2], tone[2], at, e, c.a);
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
  else { float far = p.y * 0.5 + 0.5; float w = 0.16 + 0.84 * far; a = smoothstep(w, w * 0.15, abs(p.x)) * (1.0 - far) * (1.0 - far); a *= 0.65 + 0.7 * texture2D(noise, vView * vec2(3.0, 5.0) + vec2(eye.z * 0.03, 0.0)).r; }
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
uniform vec4 look[4];
varying vec2 vPlace;
float hash(vec2 p) { return fract(sin(dot(p, vec2(12.9898, 78.233))) * 43758.5453); }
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
  vec3 c = focus(bent, far * (1.0 - g.a));
  float split = 0.0011 * dot(q, q) * 4.0 + tv * 0.0012;
  c.r = mix(c.r, texture2D(page, bent + vec2(split, 0.0)).r, 0.6 * step(far * (texture2D(page, at).a - 0.05), 0.04));
  c.b = mix(c.b, texture2D(page, bent - vec2(split, 0.0)).b, 0.6 * step(far * (texture2D(page, at).a - 0.05), 0.04));
  // damlanın kenarı kararır, üstünde küçük bir ışık durur
  float edge = dot(n, n) * g.a;
  c *= 1.0 - 0.38 * smoothstep(0.50, 1.0, edge);
  c += g.a * smoothstep(0.24, 0.0, length(n - vec2(-0.34, 0.42))) * (0.16 + c * 1.1);
  c += texture2D(spill, bent).rgb * look[2].w;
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

struct Mouth {
    cast: usize,
    /// ağız çizgisinin ortası, yarı eni, çenenin boyu, açılınca indiği yol
    at: [f32; 2],
    half: f32,
    chin: f32,
    drop: f32,
    /// dudak çizgisinin bükümü (artı: gülümser) ve kaba çizimde yarım yamadaki piksel sayısı; eksi: ağız çizimde zaten açık
    bow: f32,
    block: f32,
}

struct Eye {
    cast: usize,
    at: [f32; 2],
    half: [f32; 2],
}

#[derive(Clone, Copy, PartialEq)]
enum Grain {
    Ember,
    Ash,
    Mote,
    Smoke,
    Spray,
}

/// Işık huzmesi: başı, ucu, yarı eni, yakınlığı, gücü
type Beam = ([f32; 2], [f32; 2], f32, f32, f32);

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
    mouths: Vec<Mouth>,
    eyes: Vec<Eye>,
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
            "mouth" => {
                if let Some(cast) = who(p, words[0]) {
                    p.mouths.push(Mouth {
                        cast,
                        at: [u(1), u(2)],
                        half: u(3),
                        chin: u(4),
                        drop: u(5),
                        bow: n(6),
                        block: n(7),
                    });
                }
            }
            "eye" => {
                if let Some(cast) = who(p, words[0]) {
                    p.eyes.push(Eye {
                        cast,
                        at: [u(1), u(2)],
                        half: [u(3), u(4)],
                    });
                }
            }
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
    Bit,
}

struct Work {
    id: u32,
    places: [i32; 10],
}

const FIELDS: [&std::ffi::CStr; 10] = [
    c"frame", c"view", c"eye", c"haze", c"base", c"rain", c"lamp", c"tone", c"only", c"point",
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
    last: [Pass; 2],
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
    lamps: [[f32; 4]; LAMPS],
    tones: [[f32; 4]; LAMPS],
    vertices: Vec<Vertex>,
    indices: Vec<u16>,
}

fn smooth(a: f32, b: f32, x: f32) -> f32 {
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
    fn bend(cast: &Cast, u: f32, v: f32, t: f32) -> [f32; 2] {
        let [_, _, w, h] = cast.spot;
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
                    let step = (t * rate + phase) * TAU;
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
        [x, y]
    }

    /// Uyurgezer yaklaşır: ufuktaki kaçış noktasından dışarı doğru büyür
    fn come(&self, cast: &Cast, s: [f32; 2], t: f32) -> ([f32; 2], f32) {
        let p = &self.pictures[self.now];
        for m in &cast.moves {
            if let Move::Walk(_, _, rate) = *m {
                if rate != 0.0 {
                    let k = (rate * (t - self.since).clamp(0.0, 40.0)).exp();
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
        let (cols, rows) = if flip { (5, 8) } else { (8, 14) };
        let page = p.page;
        let mut corners = Vec::with_capacity((cols + 1) * (rows + 1));
        let foot = c.spot[1] + c.spot[3] * 0.985;
        for r in 0..=rows {
            for q in 0..=cols {
                let (x, y) = (q as f32 / cols as f32, r as f32 / rows as f32);
                let b = Self::bend(c, x, y, t);
                let raw = [
                    c.spot[0] + c.spot[2] * x + b[0],
                    c.spot[1] + c.spot[3] * y + b[1],
                ];
                let (s, depth) = self.come(c, raw, t);
                let to = if flip {
                    let (f, _) = self.come(c, [raw[0], foot], t);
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
                    color: [255; 4],
                    tint: [0; 4],
                    shape: [depth, if flip { 1.0 } else { 0.0 }, 1.0, 1.0 - y],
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

    /// Yüzün bir parçası: sayfadan alınan yer ve konduğu yer; kenarı yumuşak bir elips
    fn patch(
        &mut self,
        i: usize,
        v: &[f32; SIZE],
        at: [f32; 2],
        half: [f32; 2],
        [mode, from]: [f32; 2],
        [open, bow, block]: [f32; 3],
    ) {
        let t = v[0];
        let p = &self.pictures[self.now];
        let c = &p.cast[i];
        let page = p.page;
        let of = |s: [f32; 2]| {
            [
                (s[0] - c.spot[0]) / c.spot[2],
                (s[1] - c.spot[1]) / c.spot[3],
            ]
        };
        let step = c.page[3] * half[1] / c.spot[3] / page[1];
        let corners = [(0u8, 0u8), (255, 0), (255, 255), (0, 255)].map(|(a, b)| {
            let (x, y) = (a as f32 / 127.5 - 1.0, b as f32 / 127.5 - 1.0);
            let spot = [at[0] + half[0] * x, at[1] + half[1] * y];
            let (o, f) = (of(spot), of([spot[0], spot[1] + from]));
            let b_ = Self::bend(c, o[0], o[1], t);
            let (s, depth) = self.come(c, [spot[0] + b_[0], spot[1] + b_[1]], t);
            Vertex {
                position: Self::place(v, s, depth),
                place: [
                    (c.page[0] + c.page[2] * f[0]) / page[0],
                    (c.page[1] + c.page[3] * f[1]) / page[1],
                ],
                blend: s,
                color: [a, b, (127.5 + bow * 255.0) as u8, (block * 2.0) as u8],
                tint: [0; 4],
                shape: [depth, mode, open, step],
            }
        });
        self.quad(corners);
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
        self.specks.retain_mut(|s| {
            s.age += dt;
            match s.kind {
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

    unsafe fn bind(&self, w: &Work, v: &[f32; SIZE], only: [f32; 4], tall: f32) {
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
        if shot.picture != self.now || v[0] < self.time - 0.05 {
            // kesme: camdaki damlalar kalır, sahnenin kendisi baştan kurulur ve yağmur çoktan yağıyordur
            self.now = shot.picture;
            self.since = v[0];
            self.falling.clear();
            self.rings.clear();
            self.specks.clear();
            self.owed = [0.0; 8];
            self.time = v[0];
            let warm = if self.pictures[self.now].sources.is_empty() {
                40
            } else {
                130
            };
            for _ in 0..warm {
                self.tick(1.0 / 24.0, &v, wide);
            }
        }
        let mut left = (v[0] - self.time).clamp(0.0, 0.25);
        self.time = v[0];
        while left > 0.0 {
            let dt = left.min(1.0 / 30.0);
            self.tick(dt, &v, wide);
            left -= dt;
        }
        // elde tutulan kamera
        let (t, hand) = (v[0], v[9]);
        v[1] += hand * v[3] * 0.0052 * drift(t * 1.15, 0.3);
        v[2] += hand * v[3] * 0.0046 * drift(t * 1.32, 0.8);
        v[4] += hand * 0.004 * drift(t * 0.9, 0.1);
        v[5] += hand * 0.003 * drift(t * 0.8, 0.6);
        let tall = v[3] / wide;
        // geniş ekranda çerçeve resmin dışına taşmaz
        v[2] = if tall < TALL {
            v[2].clamp(tall * 0.5, TALL - tall * 0.5)
        } else {
            TALL * 0.5
        };
        v[1] = if v[3] < 1.0 {
            v[1].clamp(v[3] * 0.5, 1.0 - v[3] * 0.5)
        } else {
            0.5
        };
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
        let (stage, actor) = if fine >= 1.0 { (0, 1) } else { (5, 6) };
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
            let (s, depth) = self.come(c, foot, t);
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
        let mut from = -1.0f32;
        for i in 0..=count {
            let to = if i < count {
                self.pictures[self.now].cast[i].depth
            } else {
                9.0
            };
            self.small(&v, &falling, &rings, &specks, from, to.max(from));
            plan.push((Brush::Bit, self.indices.len()));
            if i == count {
                break;
            }
            from = to.max(from);
            self.actor(i, &v, false);
            self.face(i, &v);
            plan.push((Brush::Actor, self.indices.len()));
            self.panels(i, &v);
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
            self.bind(&self.works[4], &v, [0.0; 4], tall);
            run(0, glass_end);
        }
        open(&self.ripple);
        glBlendFunc(ONE, ONE);
        self.bind(&self.works[3], &v, [0.0; 4], tall);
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
        self.bind(&self.works[stage], &v, [0.0; 4], tall);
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
        self.bind(&self.works[actor], &v, fine_step, tall);
        self.bind(&self.works[2], &v, fine_step, tall);
        let (mut at, mut last) = (ring_end, None);
        for &(brush, to) in &plan {
            if to == at {
                continue;
            }
            if last != Some(brush) {
                glUseProgram(self.works[if brush == Brush::Actor { actor } else { 2 }].id);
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
            );
            let mut at = ring_end;
            for (k, &(brush, to)) in plan.iter().enumerate() {
                if brush == Brush::Actor && !(wet && k == 1) {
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
        let pass = &self.last[usize::from(focus)];
        glUseProgram(pass.id);
        let look: [[f32; 4]; 4] = [
            [wide, v[0] % 512.0, v[13], blur],
            p.dark,
            p.bright,
            [v[15], v[16], v[17], v[18]],
        ];
        glUniform4fv(pass.look, 4, look.as_ptr() as *const f32);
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

    /// Ağız ve göz kapağı: çene konuşmanın sesiyle iner, göz arada bir kırpılır
    fn face(&mut self, i: usize, v: &[f32; SIZE]) {
        let p = &self.pictures[self.now];
        let mouths: Vec<([f32; 2], [f32; 3], [f32; 2])> = p
            .mouths
            .iter()
            .filter(|m| m.cast == i)
            .map(|m| (m.at, [m.half, m.chin, m.drop], [m.bow, m.block]))
            .collect();
        let eyes: Vec<([f32; 2], [f32; 2])> = p
            .eyes
            .iter()
            .filter(|e| e.cast == i)
            .map(|e| (e.at, e.half))
            .collect();
        let open = v[20].clamp(0.0, 1.0);
        for (at, [half, chin, drop], lip) in mouths {
            if open < 0.04 {
                continue;
            }
            self.patch(
                i,
                v,
                [at[0], at[1] + chin * 0.9],
                [half * 1.9, chin],
                [if lip[1] < 0.0 { 2.4 } else { 2.0 }, 0.0],
                [(drop / chin).min(0.42) * open, lip[0], lip[1].max(0.0)],
            );
        }
        let t = v[0];
        let beat = (t * 0.27 + i as f32 * 0.37).fract() * 3.7;
        let shut = 1.0 - ((beat - 0.09).abs() / 0.09).min(1.0);
        if shut > 0.25 {
            for (at, half) in eyes {
                self.patch(
                    i,
                    v,
                    [at[0], at[1] - half[1] * (1.0 - shut) * 0.8],
                    [half[0], half[1]],
                    [4.0, -half[1] * 1.9],
                    [1.0, 0.0, 0.0],
                );
            }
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
