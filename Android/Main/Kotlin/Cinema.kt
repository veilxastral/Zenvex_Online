package com.zenvex.online.game

import kotlin.math.max
import kotlin.math.min

/**
 * Oyun içi sahnenin görüntüsü: sinema bandı, karartma, konuşma satırı ve atlama halkası.
 * Kamera, kişiler ve zaman çizelgesi Rust'tadır (Scene.rs, Scenes.txt).
 */
class Cinema {
    private val now = FloatArray(9)
    private val fill = Ink()
    private val ring = Ink(line = true)
    private var band = 0f
    private var who = ""
    private var lines: List<String> = emptyList()
    private var text = ""
    private var shown = 0f
    private var time = 0f
    private var last = 0f
    /** parmak ekranda: atlama halkası dolar */
    @Volatile var holding = false
    private var hold = 0f
    private var age = 0f

    val on get() = now[0] > 0.5f
    val x get() = now[1]
    val y get() = now[2]
    val width get() = now[3]
    val light: FloatArray? get() = if (on) floatArrayOf(now[5], now[6], now[7]) else null

    /** Rust kaydını okur; atlama halkası dolduysa `true` döner */
    fun poll(handle: Long, dt: Float): Boolean {
        Native.scene(handle, now)
        band += ((if (on) 1f else 0f) - band) * min(1f, dt * 5f)
        shown += dt; headT += dt
        age = if (on) age + dt else 0f
        if (!on) { hold = 0f; holding = false; if (band < 0.02f) band = 0f; return false }
        hold = if (holding) hold + dt else (hold - dt * 3f).coerceAtLeast(0f)
        if (hold < HOLD) return false
        hold = 0f; holding = false
        return true
    }

    fun say(speaker: String, line: String, seconds: Float) { who = speaker; text = line; lines = emptyList(); shown = 0f; time = seconds }
    private var head = ""
    private var headT = 0f
    private var headFor = 0f
    /** Perdenin ortasında büyük yazı: yerinden oynamadan belirir ve söner */
    fun title(line: String, seconds: Float) { head = I18n.t(line); headT = 0f; headFor = seconds }
    fun end() { time = 0f; headFor = 0f }

    /** [say]: yazı, sol başı, taban, boy, renk, büyük yazı tipi mi. Yazı satırın son yerinde durur, soldan sağa açılır; kaymaz. */
    fun draw(c: Painter, sw: Float, sh: Float, d: Float, font: android.graphics.Typeface, display: android.graphics.Typeface, say: (String, Float, Float, Float, Int, Boolean) -> Unit) {
        if (on && now[4] > 0.003f) { fill.color = (now[4] * 255).toInt().coerceIn(0, 255) shl 24; c.drawRect(0f, 0f, sw, sh, fill) }
        val h = sh * 0.115f * band
        if (band > 0f) { fill.color = 0xFF000000.toInt(); c.drawRect(0f, 0f, sw, h, fill); c.drawRect(0f, sh - h, sw, sh, fill) }
        if (shown < time) {
            // konuşma: uzun çeviri en çok üç satıra bölünür; oyun sürerken altta, sahnede bandın üstünde
            val size = 17f * d
            if (lines.isEmpty() || last != sw) { last = sw; lines = wrap(I18n.t(text), size, font, sw * (if (on) 0.7f else 0.46f)) }
            val alpha = min(1f, min(shown * 5f, (time - shown) * 4f)).coerceAtLeast(0f)
            val a = (alpha * 255).toInt() shl 24
            val top = sh - h - (lines.size * 23f + (if (on) 6f else 18f)) * d
            val name = I18n.t(who)
            if (name.isNotEmpty()) { fill.typeface = font; fill.textSize = 14f * d; say(name, (sw - fill.measureText(name)) / 2, top - 8f * d, 14f * d, a or 0xFFB347, false) }
            var open = shown * 300f * d
            lines.forEachIndexed { i, l ->
                fill.typeface = font; fill.textSize = size
                val w = fill.measureText(l); val x = (sw - w) / 2; val y = top + (i * 23f + 16f) * d
                if (open > 0f) {
                    c.save()
                    if (I18n.rtl) c.clipRect(x + w - open - 4f * d, y - size * 1.4f, x + w + 4f * d, y + size) else c.clipRect(x - 4f * d, y - size * 1.4f, x + min(open, w + 4f * d), y + size)
                    say(l, x, y, size, a or 0xFFFFFF, false)
                    c.restore()
                }
                open -= w
            }
        }
        if (!on) return
        if (headT < headFor) {
            val alpha = min(headT / 0.9f, (headFor - headT) / 0.7f).coerceIn(0f, 1f)
            fill.typeface = display
            var size = 40f * d; fill.textSize = size
            val wide = fill.measureText(head); if (wide > sw * 0.8f) { size *= sw * 0.8f / wide; fill.textSize = size }
            val w = fill.measureText(head); val y = sh / 2 + size * 0.35f
            say(head, (sw - w) / 2, y, size, ((alpha * 255).toInt() shl 24) or 0xFFE2A8, true)
            fill.color = ((alpha * 170).toInt() shl 24) or 0xC98A3A
            c.drawRect((sw - w) / 2, y + size * 0.5f, (sw + w) / 2, y + size * 0.5f + 1.5f * d, fill)
        }
        // atlama işareti yalnız dokununca ve sahnenin başında görünür
        val hint = min(1f, max(hold * 6f, 3.2f - age)).coerceAtLeast(0f)
        if (hint <= 0f) return
        val cx = sw - 34f * d; val cy = h / 2f + 4f * d; val a = (hint * 144).toInt() shl 24
        val note = I18n.t("Atlamak için basılı tut")
        fill.typeface = font; fill.textSize = 11f * d
        say(note, cx - 20f * d - fill.measureText(note), cy + 4f * d, 11f * d, a or 0xFFFFFF, false)
        ring.strokeWidth = 3f * d; ring.color = (a ushr 1 and 0x7F000000) or 0xFFFFFF; c.drawCircle(cx, cy, 11f * d, ring)
        ring.color = 0xFFFFD84A.toInt(); if (hold > 0f) c.drawArc(cx - 11f * d, cy - 11f * d, cx + 11f * d, cy + 11f * d, -90f, 360f * min(1f, hold / HOLD), false, ring)
    }

    private fun wrap(s: String, size: Float, font: android.graphics.Typeface, max: Float): List<String> {
        fill.typeface = font; fill.textSize = size
        val out = ArrayList<String>(); var row = ""
        for (w in s.split(' ')) {
            val next = if (row.isEmpty()) w else "$row $w"
            if (row.isNotEmpty() && fill.measureText(next) > max) { out += row; row = w } else row = next
        }
        return out + row
    }

    private companion object { const val HOLD = 0.8f }
}
