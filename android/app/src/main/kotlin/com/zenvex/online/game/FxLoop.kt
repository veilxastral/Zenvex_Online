package com.zenvex.online.game

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LightingColorFilter
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RectF
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Durum efektleri: bir durum sürdükçe her karede çizilenler (kalkan, üs ele geçirme halkası, iksirler, kan gölü, zehir bulutu,
 * şifa alanı, bomba ıslığı). [FxTex] piksel dokularıyla çizilir ve yalnız zamana bağlıdır: ek bellek ya da durum tutmaz.
 * Atlasa aynı adla görsel konursa (fx/<ad>/<kare>) GameView onu kullanır, burası devre dışı kalır.
 */
class FxLoop {
    private val paints = HashMap<Long, Paint>()
    private val rect = RectF()
    private val px = Paint().apply { isAntiAlias = false }
    private val pxAdd = Paint().apply { isAntiAlias = false; xfermode = PorterDuffXfermode(PorterDuff.Mode.ADD) }

    private fun tint(color: Int, additive: Boolean): Paint = paints.getOrPut((color.toLong() and 0xFFFFFFL) or (if (additive) 1L shl 40 else 0L)) {
        Paint().apply {
            isFilterBitmap = false; isAntiAlias = false
            colorFilter = LightingColorFilter(color or 0xFF000000.toInt(), 0)
            if (additive) xfermode = PorterDuffXfermode(PorterDuff.Mode.ADD)
        }
    }

    private fun tex(c: Canvas, b: Bitmap, x: Float, y: Float, w: Float, color: Int, additive: Boolean, a: Float, rot: Float = 0f, squash: Float = 1f, bottom: Boolean = false) {
        if (a <= 0.01f || w < 1f) return
        val p = tint(color, additive); p.alpha = (a * 255f).toInt().coerceIn(0, 255)
        val h = w * b.height / b.width * squash
        c.save(); c.translate(x, y); if (rot != 0f) c.rotate(rot)
        if (bottom) rect.set(-w / 2f, -h, w / 2f, 0f) else rect.set(-w / 2f, -h / 2f, w / 2f, h / 2f)
        c.drawBitmap(b, null, rect, p)
        c.restore()
    }

    /** ızgaraya oturan piksel (kenarı yumuşamaz) */
    private fun dot(c: Canvas, x: Float, y: Float, s: Float, color: Int, a: Float, additive: Boolean = false) {
        if (a <= 0.01f) return
        val p = if (additive) pxAdd else px
        p.color = (color and 0xFFFFFF) or ((a * 255f).toInt().coerceIn(0, 255) shl 24)
        val gx = floor(x / s) * s; val gy = floor(y / s) * s
        c.drawRect(gx, gy, gx + s, gy + s, p)
    }

    private fun fr(v: Float) = v - floor(v)
    private fun hash(i: Int) = fr(sin(i * 127.1f + 11.7f) * 43758.547f)
    private val tau = 2f * PI.toFloat()

    /**
     * [x],[y]: ekranda merkez, [s]: efektin çapı (ekran pikseli), [t]: süre (sn), [a]: 0..1 görünürlük, [f]: "capture" için ilerleme (0..1), "blood_pool" için leke biçimi.
     * Dönüş: bilinen bir durum efekti miydi.
     */
    fun draw(c: Canvas, name: String, x: Float, y: Float, s: Float, t: Float, a: Float, f: Float = 0f): Boolean {
        val u = max(1f, s / 64f) // efektin piksel boyu
        when (name) {
            "shield" -> {
                // enerji kubbesi: nefes alan halka + yüzeyde dönen parlak yaylar + yükselen kıvılcımlar
                val pulse = 0.5f + 0.5f * sin(t * 4.2f)
                tex(c, FxTex.puffs[3], x, y, s * 0.98f, 0xFF2A7CC8.toInt(), true, a * (0.16f + 0.05f * pulse), t * 9f)
                tex(c, FxTex.ring, x, y, s * (1.02f + 0.02f * pulse), 0xFF3AB8FF.toInt(), true, a * (0.75f + 0.2f * pulse), t * 14f)
                tex(c, FxTex.ring, x, y, s * 0.90f, 0xFF1E6CB0.toInt(), true, a * 0.4f, -t * 20f)
                for (arc in 0..2) for (k in 0..9) {
                    val an = t * 1.9f + arc * tau / 3f + k * 0.075f
                    dot(c, x + cos(an) * s * 0.43f, y + sin(an) * s * 0.43f, u * 1.6f, 0xFFDDF6FF.toInt(), a * (1f - k / 10f), true)
                }
                for (i in 0..4) {
                    val p = fr(t * 0.55f + i / 5f); val an = hash(i) * tau + t * 0.4f
                    tex(c, FxTex.sparkle, x + cos(an) * s * 0.34f, y + s * (0.34f - 0.7f * p), u * 5f, 0xFFA8E6FF.toInt(), true, a * sin(p * PI.toFloat()))
                }
            }
            "capture" -> {
                // yerde 24 dilimli halka: ele geçirme ilerledikçe altın dilimler dolar, sıradaki dilim yanıp söner
                val n = 24; val done = f.coerceIn(0f, 1f) * n
                val rx = s * 0.5f; val ry = rx * 0.5f; val b = max(3f, s / 46f)
                for (i in 0 until n) {
                    val on = i < done.toInt(); val next = i == done.toInt() && f > 0f
                    val col = when { on -> 0xFFFFD34A.toInt(); next -> 0xFFFFF0B0.toInt(); else -> 0xFF2A2622.toInt() }
                    val al = when { on -> 0.95f; next -> 0.35f + 0.65f * (0.5f + 0.5f * sin(t * 14f)); else -> 0.55f }
                    for (k in 0..3) {
                        val an = -PI.toFloat() / 2f + (i + 0.14f + k * 0.2f) * tau / n
                        val dx = x + cos(an) * rx; val dy = y + sin(an) * ry
                        dot(c, dx, dy + b * 0.5f, b, 0xFF14110D.toInt(), a * 0.6f)
                        dot(c, dx, dy, b, col, a * al)
                        if (on && k == 1) dot(c, dx, dy, b * 0.5f, 0xFFFFFFFF.toInt(), a * 0.8f)
                    }
                    if (on && i % 3 == 0) {
                        val an = -PI.toFloat() / 2f + (i + 0.5f) * tau / n; val p = fr(t * 0.8f + hash(i))
                        tex(c, FxTex.sparkle, x + cos(an) * rx, y + sin(an) * ry - p * s * 0.09f, b * 2.6f, 0xFFFFE27A.toInt(), true, a * sin(p * PI.toFloat()))
                    }
                }
            }
            "blood_pool" -> {
                // yayılan kan gölü: koyu kenar, ıslak parlaklık; birkaç kare içinde büyür
                val g = sqrt((t / 1.1f).coerceIn(0f, 1f)); val i = f.toInt().mod(FxTex.splats.size)
                tex(c, FxTex.splats[i], x, y + u, s * (0.35f + 0.68f * g), 0xFF2E0508.toInt(), false, a, 0f, 0.55f)
                tex(c, FxTex.splats[i], x, y, s * (0.30f + 0.62f * g), 0xFF8E0E18.toInt(), false, a, 0f, 0.55f)
            }
            "heal" -> {
                // yükselen yeşil artılar ve ayakta ışık halkası
                tex(c, FxTex.ring, x, y, s * (0.9f + 0.08f * sin(t * 5f)), 0xFF3CD070.toInt(), true, a * 0.6f, 0f, 0.5f)
                val k = max(2f, u * 1.5f)
                for (i in 0..6) {
                    val p = fr(t * 0.75f + i / 7f); val an = hash(i + 3) * tau
                    val cx = x + cos(an) * s * 0.40f + sin(t * 3f + i) * s * 0.03f; val cy = y + sin(an) * s * 0.16f - p * s * 0.95f
                    val al = a * min(1f, p * 6f) * (1f - p)
                    for ((ox, oy) in PLUS) dot(c, cx + ox * k, cy + oy * k + k, k, 0xFF0E3A1C.toInt(), al * 0.7f)
                    for ((ox, oy) in PLUS) dot(c, cx + ox * k, cy + oy * k, k, if (ox == 0 && oy <= 0) 0xFFE4FFD8.toInt() else 0xFF5CF08A.toInt(), al)
                }
            }
            "wind_ring" -> {
                // hız: bedeni saran üç katlı camgöbeği rüzgâr şeridi; arkadaki yarısı soluk
                val k = max(2f, u * 1.7f)
                for (band in 0..2) {
                    val r = s * (0.44f - band * 0.06f); val oy = (band - 1) * s * 0.2f
                    for (i in 0..17) {
                        val an = t * (7f + band) + band * 2.1f - i * 0.11f
                        val back = sin(an) < 0f
                        val col = if (i < 4) 0xFFF0FFFF.toInt() else if (i < 10) 0xFF8CF0FF.toInt() else 0xFF3AB4D8.toInt()
                        dot(c, x + cos(an) * r, y + oy + sin(an) * r * 0.3f, k, col, a * (1f - i / 18f) * (if (back) 0.35f else 0.95f), true)
                    }
                }
                for (i in 0..2) { val p = fr(t * 1.3f + i / 3f); tex(c, FxTex.puffs[i], x + (hash(i) - 0.5f) * s * 0.6f, y + s * 0.42f - p * s * 0.12f, s * (0.12f + 0.16f * p), 0xFFBFE8F0.toInt(), false, a * 0.4f * (1f - p), 0f, 0.6f) }
            }
            "fire_ring" -> {
                // güç: ayak çevresinde yanan alev halkası (arkadakiler önce çizilir)
                tex(c, FxTex.ring, x, y, s * 0.92f, 0xFFFF6A12.toInt(), true, a * 0.55f, 0f, 0.42f)
                val order = (0 until 11).sortedBy { sin(it * tau / 11f + t * 0.9f) }
                for (i in order) {
                    val an = i * tau / 11f + t * 0.9f; val fl = 0.8f + 0.35f * sin(t * 13f + i * 2.4f)
                    val fx = x + cos(an) * s * 0.42f; val fy = y + sin(an) * s * 0.18f + s * 0.05f
                    val tx = FxTex.flames[((t * 12f).toInt() + i) % FxTex.flames.size]
                    tex(c, tx, fx, fy, s * 0.15f * fl, 0xFFE03A08.toInt(), true, a * 0.85f, 0f, 1f, true)
                    tex(c, tx, fx, fy, s * 0.09f * fl, 0xFFFFC040.toInt(), true, a * 0.9f, 0f, 0.9f, true)
                }
                for (i in 0..5) { val p = fr(t * 0.9f + i / 6f); val an = hash(i + 9) * tau + t; dot(c, x + cos(an) * s * 0.4f, y - p * s * 0.5f, u * 1.8f, if (p < 0.4f) 0xFFFFE27A.toInt() else 0xFFFF7A1A.toInt(), a * (1f - p), true) }
            }
            "toxic" -> {
                // yuvarlanan yeşil bulut + patlayan kabarcıklar
                for (i in 0..7) {
                    val an = i * tau / 8f + t * 0.35f * (if (i % 2 == 0) 1f else -1f); val r = s * (0.12f + 0.2f * hash(i))
                    val br = 1f + 0.1f * sin(t * 2.2f + i)
                    tex(c, FxTex.puffs[i], x + cos(an) * r, y + sin(an) * r * 0.5f - s * 0.06f, s * 0.46f * br, if (i % 3 == 0) 0xFF4E8A1C.toInt() else 0xFF86C832.toInt(), false, a * 0.5f, t * 12f + i * 47f, 0.8f)
                }
                for (i in 0..5) {
                    val p = fr(t * 0.7f + i / 6f); val bx = x + (hash(i + 5) - 0.5f) * s * 0.7f; val by = y + (hash(i + 8) - 0.5f) * s * 0.25f - p * s * 0.35f
                    if (p < 0.85f) tex(c, FxTex.ring, bx, by, u * (3f + 6f * p), 0xFFD8FF90.toInt(), false, a * 0.9f)
                    else for (k in 0..3) dot(c, bx + cos(k * tau / 4f) * u * 5f, by + sin(k * tau / 4f) * u * 5f, u * 1.5f, 0xFFEAFFB8.toInt(), a * (1f - p) * 6f)
                }
            }
            "bomb_whistle" -> {
                // düşen bombanın arkasındaki hava izi: aşağı doğru sıklaşan beyaz çizgiler
                val k = max(2f, u * 1.6f)
                for (i in 0..4) {
                    val lx = x + (i - 2) * s * 0.075f; val off = fr(t * 5f + hash(i))
                    for (j in 0..9) { val q = j / 10f; dot(c, lx, y + s * (0.5f - q * 0.95f) - off * k * 2f, k, 0xFFEFF4F6.toInt(), a * (1f - q) * (if ((j + i) % 3 == 0) 0.25f else 0.7f)) }
                }
            }
            else -> return false
        }
        return true
    }

    private companion object { val PLUS = listOf(0 to -1, -1 to 0, 0 to 0, 1 to 0, 0 to 1) }
}
