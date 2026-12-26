package com.zenvex.online.game

import android.graphics.Bitmap
import android.graphics.Color
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/** Balık türünün geçici piksel çizimi: gövde, karın, desen rengi ve türe göre değişen biçim (son çizimler Documents/Art_List.md'de) */
object FishArt {
    const val W = 30
    const val H = 16
    private class Kind(val name: String, val rarity: Int, val back: Int, val belly: Int, val mark: Int)
    @Volatile private var kinds: List<Kind> = emptyList()
    @Volatile private var letters: List<String> = emptyList()
    private val cache = java.util.concurrent.ConcurrentHashMap<Int, Bitmap>()

    /** Tür adları ve renkleri oyunun açılış kaydından gelir (Rust world_json) */
    fun load(world: org.json.JSONObject) {
        val f = world.optJSONArray("fish") ?: return
        kinds = List(f.length()) { i -> f.getJSONArray(i).let { Kind(it.getString(0), it.getInt(1), it.getInt(2), it.getInt(3), it.getInt(4)) } }
        val l = world.optJSONArray("letters") ?: return
        letters = List(l.length()) { l.getString(it) }
    }
    fun name(id: Int) = kinds.getOrNull(id)?.name.orEmpty()
    fun rarity(id: Int) = kinds.getOrNull(id)?.rarity ?: 0
    fun letter(id: Int) = letters.getOrNull(id).orEmpty()

    fun bitmap(id: Int): Bitmap? = cache[id] ?: kinds.getOrNull(id)?.let { k -> draw(id, k.back, k.belly, k.mark, k.rarity).also { cache[id] = it } }

    private fun shade(c: Int, k: Float) = Color.rgb((Color.red(c) * k).toInt().coerceAtMost(255), (Color.green(c) * k).toInt().coerceAtMost(255), (Color.blue(c) * k).toInt().coerceAtMost(255))

    private fun draw(id: Int, back: Int, belly: Int, mark: Int, rarity: Int): Bitmap {
        val px = IntArray(W * H)
        val long = 8.5f + (id * 7 % 5) * 0.55f; val tall = 3.4f + (id * 5 % 4) * 0.62f
        val cx = 17f; val cy = 8f
        fun put(x: Int, y: Int, c: Int) { if (x in 0 until W && y in 0 until H) px[y * W + x] = c or 0xFF000000.toInt() }
        // kuyruk ve sırt yüzgeci
        val fork = id % 3
        for (x in 0..7) { val h = (7 - x) * 0.62f + 0.8f; for (y in 0 until H) { val d = abs(y + 0.5f - cy); if (d < h && !(fork == 0 && x < 3 && d < 1.6f - x * 0.4f)) put(x + 2, y, shade(mark, if (y % 2 == 0) 1f else 0.82f)) } }
        val fin = 3 + id % 4
        for (i in 0..fin + 2) for (j in 0..2) if (j < 3 - i / 3) put((cx - 1).toInt() + i - 2, (cy - tall - 1.2f).toInt() + 2 - j, shade(mark, 0.95f))
        for (y in 0 until H) for (x in 0 until W) {
            val u = (x + 0.5f - cx) / long; val v = (y + 0.5f - cy) / (tall * (1f - 0.28f * max(0f, -u)))
            val r = u * u + v * v
            if (r >= 1f) continue
            var c = if (v > 0.25f) belly else if (v > -0.15f) mix(back, belly, 0.35f) else back
            val pattern = when (id % 4) {
                0 -> x % 5 == 1 && v < 0.3f
                1 -> (x * 3 + y * 5) % 11 == 0 && v < 0.35f
                2 -> abs(v + 0.05f) < 0.14f
                else -> (x + y) % 7 == 0 && v < 0f
            }
            if (pattern && u < 0.55f) c = mark
            if (v < -0.62f) c = shade(c, 1.18f)
            if (r > 0.78f && v > 0f) c = shade(c, 0.8f)
            put(x, y, c)
        }
        // solungaç, yan yüzgeç, göz
        for (y in -2..2) put((cx + long * 0.48f).toInt(), (cy + y).toInt(), shade(back, 0.68f))
        for (i in 0..2) put((cx + 1 - i).toInt(), (cy + 1 + i).toInt(), shade(mark, 1.05f))
        val ex = (cx + long * 0.66f).toInt()
        put(ex, (cy - 1).toInt(), 0x101010); put(ex + 1, (cy - 1).toInt(), 0x101010); put(ex, (cy - 2).toInt(), 0xFFFFFF); put(ex + 1, (cy - 2).toInt(), 0x101010)
        // koyu kenar çizgisi
        val out = px.copyOf()
        for (y in 0 until H) for (x in 0 until W) if (px[y * W + x] == 0) {
            val near = (x > 0 && px[y * W + x - 1] != 0) || (x < W - 1 && px[y * W + x + 1] != 0) || (y > 0 && px[(y - 1) * W + x] != 0) || (y < H - 1 && px[(y + 1) * W + x] != 0)
            if (near) out[y * W + x] = if (rarity >= 4) 0xFF7A5A10.toInt() else 0xFF14181E.toInt()
        }
        return Bitmap.createBitmap(out, W, H, Bitmap.Config.ARGB_8888)
    }

    fun mix(a: Int, b: Int, k: Float) = Color.rgb((Color.red(a) + (Color.red(b) - Color.red(a)) * k).toInt(), (Color.green(a) + (Color.green(b) - Color.green(a)) * k).toInt(), (Color.blue(a) + (Color.blue(b) - Color.blue(a)) * k).toInt())
}

/**
 * Balık tutmanın görüntüsü: gölgeler, olta, misina, şamandıra, su halkaları ve mücadele göstergesi.
 * Ne olduğunu Rust belirler (Fishing.rs); burada yalnız çizilir.
 */
class Angler(private val say: (Painter, String, Float, Float, Float, Int) -> Unit) {
    private val now = FloatArray(RECORD + SHADOWS * 4)
    private val fill = Ink()
    private val line = Ink(line = true)
    private val picture = Ink(smooth = false)
    private val path = Outline()
    private class Ring(val x: Float, val y: Float, val size: Float, var t: Float = 0f)
    private val rings = ArrayList<Ring>()
    private var time = 0f
    private var bend = 0f
    private var tick = 0f
    private var jump = 0f
    private var ice = false

    val phase get() = now[0].toInt()
    val active get() = phase != OFF
    val fighting get() = phase == FIGHT
    /** kıyıda, olta atılabilir */
    val possible get() = now[18] > 0.5f
    private val held get() = now[15]

    fun poll(lake: Int, dt: Float) {
        Native.fishing(GameSession.handle, lake, now)
        time += dt
        val want = when (phase) { FIGHT -> 0.35f + now[6] * 0.9f; READY -> now[4] * 0.5f; BITE -> 0.5f; else -> 0.12f }
        bend += (want - bend) * min(1f, dt * 9f)
        for (i in rings.indices.reversed()) { rings[i].t += dt; if (rings[i].t > 1.5f) rings.removeAt(i) }
        if (phase == FIGHT) {
            tick -= dt
            if (tick <= 0f) { tick = 0.28f; ring(now[2], now[3], 26f) }
        }
        if (phase == SHOW) jump += dt else jump = 0f
    }

    fun ring(x: Float, y: Float, size: Float) { if (rings.size < 24) rings += Ring(x, y, size) }

    /** Su yüzeyinin altındaki balık gölgeleri */
    fun drawShadows(c: Painter, wx: (Float) -> Float, wy: (Float) -> Float, k: Float, frozen: Boolean) {
        ice = frozen
        if (frozen) return
        for (i in 0 until SHADOWS) {
            val o = RECORD + i * 4
            val size = now[o + 3]; if (size <= 0f) continue
            val x = wx(now[o]); val y = wy(now[o + 1]); val a = now[o + 2]
            c.save(); c.translate(x, y); c.rotate((a * 180f / PI.toFloat()))
            fill.color = 0x4A06141C
            val l = 24f * size * k; val h = 6.5f * size * k
            c.drawOval(-l, -h, l, h, fill)
            val wag = sin(time * 6f + i) * 5f * k * size
            path.reset(); path.moveTo(-l * 0.8f, 0f); path.lineTo(-l * 1.55f, -h * 0.95f + wag); path.lineTo(-l * 1.35f, wag * 0.6f); path.lineTo(-l * 1.55f, h * 0.95f + wag); path.close()
            c.drawPath(path, fill)
            c.restore()
        }
    }

    fun drawRings(c: Painter, wx: (Float) -> Float, wy: (Float) -> Float, k: Float) {
        for (r in rings) for (j in 0..1) {
            val u = (r.t - j * 0.22f) / 1.2f
            if (u <= 0f || u >= 1f) continue
            line.color = ((1f - u) * 150).toInt() shl 24 or 0xDDF2FF; line.strokeWidth = max(1f, 1.6f * k * (1f - u * 0.5f))
            val s = r.size * (0.25f + u) * k
            c.drawOval(wx(r.x) - s, wy(r.y) - s * 0.5f, wx(r.x) + s, wy(r.y) + s * 0.5f, line)
        }
    }

    /** Olta, misina, şamandıra ve sudan çıkan */
    fun draw(c: Painter, wx: (Float) -> Float, wy: (Float) -> Float, k: Float, px: Float, py: Float) {
        if (!active) return
        val tx = if (phase == READY) px + now[16] * 200f else now[2]
        val ty = if (phase == READY) py + now[17] * 200f else now[3]
        val dx = tx - px; val dy = ty - py; val d = hypot(dx, dy).coerceAtLeast(1f)
        val side = if (abs(dx) < 12f) 1f else dx / abs(dx)
        // olta: elden uca; çekiş arttıkça uç suya doğru eğilir
        val hx = wx(px + side * 13f); val hy = wy(py - 52f)
        val back = if (phase == READY) now[4] * 46f else 0f
        val ex = wx(px + side * 30f + dx / d * (44f + bend * 26f) - dx / d * back * 1.6f); val ey = wy(py - 118f + bend * 40f + dy / d * 18f - back * 0.2f)
        val mx = (hx + ex) / 2 - side * 4f * k; val my = min(hy, ey) + abs(hy - ey) * 0.22f - bend * 10f * k
        val rod = RODS[now[19].toInt().coerceIn(0, 4)]
        path.reset(); path.moveTo(hx, hy); path.quadTo(mx, my, ex, ey)
        line.color = 0xFF1A120C.toInt(); line.strokeWidth = 5.2f * k; c.drawPath(path, line)
        line.color = rod; line.strokeWidth = 3f * k; c.drawPath(path, line)
        fill.color = 0xFF2A2A30.toInt(); c.drawCircle(hx + side * 3f * k, hy + 2f * k, 4.4f * k, fill)
        if (phase == READY) {
            if (now[4] > 0.25f) aim(c, wx, wy, k, px, py)
            return
        }
        if (phase == SHOW) { showHaul(c, wx(px), wy(py), k); return }
        // misina: gerginse düz, boşta sarkar
        val bx = wx(now[2]); val by = wy(now[3])
        val sag = when (phase) { FIGHT -> 10f * (1f - now[6]); FLY -> 16f; else -> 26f } * k
        path.reset(); path.moveTo(ex, ey); path.quadTo((ex + bx) / 2, max((ey + by) / 2, min(ey, by)) + sag, bx, by - 5f * k)
        line.color = if (phase == FIGHT) FishArt.mix(0xE8F4FF, 0xFF5040, ((now[6] - 0.6f) * 2.6f).coerceIn(0f, 1f)) or 0xE0000000.toInt() else 0xB0E8F4FF.toInt()
        line.strokeWidth = max(1f, 1.1f * k); c.drawPath(path, line)
        if (ice && phase != FLY) {
            // buz deliği: kırık kenar, karanlık su
            fill.color = 0xFFEAF6FF.toInt(); c.drawOval(bx - 25f * k, by - 12f * k, bx + 25f * k, by + 13f * k, fill)
            fill.color = 0xFF9CC4DC.toInt(); c.drawOval(bx - 21f * k, by - 9.5f * k, bx + 21f * k, by + 10.5f * k, fill)
            fill.color = 0xFF0E2A3C.toInt(); c.drawOval(bx - 19f * k, by - 7.5f * k, bx + 19f * k, by + 10f * k, fill)
        }
        // şamandıra
        val dip = now[5]
        val bob = if (phase == FLY) 0f else sin(time * 2.4f) * 1.6f * k + dip * 9f * k
        if (phase == WAIT || phase == BITE) {
            fill.color = 0x40FFFFFF; c.drawOval(bx - 8f * k, by - 1f * k, bx + 8f * k, by + 4f * k, fill)
        }
        if (phase != FIGHT) {
            val sink = if (phase == BITE) 6f * k else 0f
            fill.color = 0xFFF4F0E6.toInt(); c.drawCircle(bx, by + bob + sink - 2f * k, 4.6f * k, fill)
            fill.color = 0xFFE03A2C.toInt(); c.drawCircle(bx, by + bob + sink - 5f * k, 4.2f * k, fill)
            line.color = 0xFF2A1410.toInt(); line.strokeWidth = 1.4f * k; c.drawLine(bx, by + bob + sink - 9f * k, bx, by + bob + sink - 14f * k, line)
        }
        if (phase == BITE) {
            // ünlem: şimdi çek
            val s = 1f + 0.14f * sin(time * 30f)
            say(c, "!", bx, by - 34f * k, 30f * k * s, 0xFFFFE04A.toInt())
        }
    }

    private fun aim(c: Painter, wx: (Float) -> Float, wy: (Float) -> Float, k: Float, px: Float, py: Float) {
        val d = 90f + 380f * now[4]
        for (i in 1..11) {
            val u = i / 11f
            val x = px + now[16] * d * u; val y = py + now[17] * d * 0.85f * u - sin(u * PI.toFloat()) * 80f
            fill.color = ((90 + 130 * u).toInt() shl 24) or 0xFFFFFF
            c.drawCircle(wx(x), wy(y), (2f + u * 1.4f) * k, fill)
        }
        line.color = 0xE0FFE04A.toInt(); line.strokeWidth = 2.2f * k
        val x = wx(px + now[16] * d); val y = wy(py + now[17] * d * 0.85f); val r = (18f + 2f * sin(time * 5f)) * k
        c.drawOval(x - r, y - r * 0.5f, x + r, y + r * 0.5f, line)
    }

    private fun showHaul(c: Painter, x: Float, y: Float, k: Float) {
        // sudan ele sıçrar, sonra başının üstünde durur
        val u = (jump / 0.45f).coerceAtMost(1f); val e = 1f - (1f - u) * (1f - u)
        val rise = 176f * k * e + sin(u * PI.toFloat()) * 40f * k
        val cy = y - rise + sin(time * 2.6f) * 3f * k
        if (held == 0f) {
            val b = FishArt.bitmap(now[10].toInt()) ?: return
            val size = (2.2f + 0.8f * min(1f, now[11] / 6000f)) * k
            val w = FishArt.W * size; val h = FishArt.H * size
            for (i in 0..7) {
                val a = i * PI.toFloat() / 4 + time * 0.5f
                line.color = 0x40FFF0B0; line.strokeWidth = 5f * k
                c.drawLine(x + cos(a) * w * 0.42f, cy + sin(a) * w * 0.42f, x + cos(a) * w * 0.72f, cy + sin(a) * w * 0.72f, line)
            }
            c.save(); c.rotate(sin(time * 9f) * 7f * (1f - min(1f, jump / 2f)), x, cy)
            picture.alpha = 255
            c.drawBitmap(b, 0f, 0f, FishArt.W.toFloat(), FishArt.H.toFloat(), x - w / 2, cy - h / 2, x + w / 2, cy + h / 2, picture)
            c.restore()
        } else {
            val glow = if (held == 3f) 0xFFFFC83A.toInt() else 0xFFE8DCC0.toInt()
            fill.color = 0xFF14181E.toInt(); c.drawRoundRect(x - 17f * k, cy - 13f * k, x + 17f * k, cy + 13f * k, 4f * k, 4f * k, fill)
            fill.color = if (held == 1f) 0xFF5A4632.toInt() else glow; c.drawRoundRect(x - 15f * k, cy - 11f * k, x + 15f * k, cy + 11f * k, 3f * k, 3f * k, fill)
            fill.color = if (held == 1f) 0xFF3A2C1E.toInt() else 0xFF8A5A20.toInt(); c.drawRect(x - 15f * k, cy - 1.5f * k, x + 15f * k, cy + 1.5f * k, fill)
        }
    }

    /** Ekran göstergesi: ne yapılacağı, gerilim, kalan yol, balığın kaçtığı yön ya da tutulanın adı */
    fun drawHud(c: Painter, sw: Float, sh: Float, d: Float) {
        if (!active) return
        // ceplerin üstünde durur: Compose katmanı bu çizimin önündedir
        val cx = sw / 2; val y = sh - 92f * d
        val hint = when (phase) {
            READY -> if (now[4] > 0.25f) "Bırak, uçsun" else "Sağ çubuğu geri çek"
            WAIT -> "Şamandıra batınca dokun"
            BITE -> "Şimdi çek!"
            FIGHT -> if (now[6] > 0.82f) "Bırak, misina kopacak!" else if (now[6] < 0.22f) "Basılı tut, sar" else "Yeşilde tut"
            else -> ""
        }
        if (hint.isNotEmpty()) say(c, hint, cx, if (phase == FIGHT) y - 30f * d else y + 8f * d, 15f * d, if (phase == BITE || phase == FIGHT && now[6] > 0.82f) 0xFFFFD84A.toInt() else 0xFFF2E8CC.toInt())
        if (phase == FIGHT) {
            val w = min(320f * d, sw * 0.36f); val h = 15f * d; val l = cx - w / 2
            fill.color = 0xB0101418.toInt(); c.drawRoundRect(l - 5 * d, y - 22 * d, l + w + 5 * d, y + h + 5 * d, 7 * d, 7 * d, fill)
            // kalan yol: soldan (kıyı) sağa (uzak)
            fill.color = 0xFF26323C.toInt(); c.drawRoundRect(l, y - 16 * d, l + w, y - 9 * d, 3 * d, 3 * d, fill)
            fill.color = 0xFF4AB8E8.toInt(); c.drawRoundRect(l, y - 16 * d, l + w * (1f - now[8]).coerceIn(0.02f, 1f), y - 9 * d, 3 * d, 3 * d, fill)
            // gerilim: gevşek, yeşil, kırmızı
            zone(c, l, y, w, h, 0f, 0.3f, 0xFF4A5A68.toInt()); zone(c, l, y, w, h, 0.3f, 0.8f, 0xFF3FA84A.toInt()); zone(c, l, y, w, h, 0.8f, 1f, 0xFFD0402C.toInt())
            fill.color = 0x38FFFFFF; c.drawRect(l, y, l + w, y + h * 0.35f, fill)
            val m = l + w * now[6].coerceIn(0f, 1f)
            fill.color = 0xFF101418.toInt(); c.drawRoundRect(m - 5 * d, y - 4 * d, m + 5 * d, y + h + 4 * d, 3 * d, 3 * d, fill)
            fill.color = 0xFFFFF4D0.toInt(); c.drawRoundRect(m - 3 * d, y - 2 * d, m + 3 * d, y + h + 2 * d, 2 * d, 2 * d, fill)
            // yön: balık sağa kaçarsa sola it
            val s = now[9]
            if (abs(s) > 0.35f) {
                val dir = -s / abs(s); val ax = cx + dir * (w / 2 + 34 * d); val pulse = 1f + 0.12f * sin(time * 10f)
                path.reset(); path.moveTo(ax + dir * 15 * d * pulse, y + 2 * d); path.lineTo(ax - dir * 7 * d, y - 13 * d * pulse); path.lineTo(ax - dir * 7 * d, y + 17 * d * pulse); path.close()
                fill.color = 0xFFFFD84A.toInt(); c.drawPath(path, fill)
            }
        }
        if (phase == SHOW) {
            val top = sh * 0.16f
            when (held.toInt()) {
                0 -> {
                    val id = now[10].toInt()
                    say(c, FishArt.name(id), cx, top, 25f * d, RARITY[FishArt.rarity(id).coerceIn(0, 4)])
                    say(c, weight(now[11].toInt()), cx, top + 24f * d, 17f * d, 0xFFFFFFFF.toInt())
                    val note = if (now[12] > 0.5f) "Yeni tür!" else if (now[13] > 0.5f) "Yeni rekor!" else if (now[14] > 0.5f) "Kusursuz" else ""
                    if (note.isNotEmpty()) say(c, note, cx, top + 46f * d, 16f * d, 0xFFFFD84A.toInt())
                }
                1 -> say(c, "Eski çizme", cx, top, 22f * d, 0xFFC8B090.toInt())
                2 -> {
                    say(c, "Şişede mektup", cx, top, 22f * d, 0xFFF2E0B0.toInt())
                    // uzun satır sözcüklerden bölünür
                    var row = 0; val b = StringBuilder()
                    for (word in I18n.t(FishArt.letter(now[10].toInt())).split(' ')) {
                        if (b.length + word.length > 52) { say(c, b.toString(), cx, top + (24f + row * 19f) * d, 14f * d, 0xFFFFFFFF.toInt()); row++; b.setLength(0) }
                        b.append(word).append(' ')
                    }
                    say(c, b.toString().trim(), cx, top + (24f + row * 19f) * d, 14f * d, 0xFFFFFFFF.toInt())
                }
                else -> { say(c, "Batık sandık", cx, top, 22f * d, 0xFFFFC83A.toInt()); say(c, "+${now[11].toInt()}", cx, top + 24f * d, 18f * d, 0xFFFFE08A.toInt()) }
            }
        }
    }

    private fun zone(c: Painter, l: Float, y: Float, w: Float, h: Float, a: Float, b: Float, color: Int) { fill.color = color; c.drawRect(l + w * a, y, l + w * b, y + h, fill) }

    companion object {
        const val RECORD = 20
        const val SHADOWS = 7
        const val OFF = 0; const val READY = 1; const val FLY = 2; const val WAIT = 3; const val BITE = 4; const val FIGHT = 5; const val SHOW = 6
        val RARITY = intArrayOf(0xFFE8E8E8.toInt(), 0xFF7AE07A.toInt(), 0xFF5AB4FF.toInt(), 0xFFC07AFF.toInt(), 0xFFFFC83A.toInt())
        private val RODS = intArrayOf(0xFF8A6238.toInt(), 0xFFB8A050.toInt(), 0xFF3A6AA8.toInt(), 0xFF8A2E3A.toInt(), 0xFF2EB0A8.toInt())
        fun weight(grams: Int) = if (grams < 1000) "$grams g" else "%.2f kg".format(java.util.Locale.ROOT, grams / 1000f)
    }
}
