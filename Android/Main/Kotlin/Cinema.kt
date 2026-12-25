package com.zenvex.online.game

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

    val on get() = now[0] > 0.5f
    val x get() = now[1]
    val y get() = now[2]
    val width get() = now[3]
    val light: FloatArray? get() = if (on) floatArrayOf(now[5], now[6], now[7]) else null

    /** Rust kaydını okur; atlama halkası dolduysa `true` döner */
    fun poll(handle: Long, dt: Float): Boolean {
        Native.scene(handle, now)
        band += ((if (on) 1f else 0f) - band) * min(1f, dt * 5f)
        shown += dt
        if (!on) { hold = 0f; holding = false; if (band < 0.02f) band = 0f; return false }
        hold = if (holding) hold + dt else (hold - dt * 3f).coerceAtLeast(0f)
        if (hold < HOLD) return false
        hold = 0f; holding = false
        return true
    }

    fun say(speaker: String, line: String, seconds: Float) { who = speaker; text = line; lines = emptyList(); shown = 0f; time = seconds }
    fun end() { time = 0f }

    /** Karartma: dünyanın üstünde, bandın altında */
    fun draw(c: Painter, sw: Float, sh: Float, d: Float, font: android.graphics.Typeface, say: (String, Float, Float, Float, Int) -> Unit) {
        if (on && now[4] > 0.003f) { fill.color = (now[4] * 255).toInt().coerceIn(0, 255) shl 24; c.drawRect(0f, 0f, sw, sh, fill) }
        if (band <= 0f) return
        val h = sh * 0.115f * band
        fill.color = 0xFF000000.toInt()
        c.drawRect(0f, 0f, sw, h, fill); c.drawRect(0f, sh - h, sw, sh, fill)
        if (!on) return
        if (shown < time) {
            // yazı bandın üstünde, sözcük sözcük belirir; uzun çeviri en çok üç satıra bölünür
            val size = 17f * d
            if (lines.isEmpty() || last != sw) { last = sw; lines = wrap(I18n.t(text), size, font, sw * 0.7f) }
            val alpha = min(1f, min(shown * 5f, (time - shown) * 4f)).coerceAtLeast(0f)
            val a = (alpha * 255).toInt() shl 24
            val top = sh - h - (lines.size * 23f + 6f) * d
            if (who.isNotEmpty()) say(I18n.t(who), sw / 2, top - 8f * d, 14f * d, a or 0xFFB347)
            var left = (shown * 34f).toInt()
            lines.forEachIndexed { i, l ->
                if (left > 0) say(if (left >= l.length) l else l.take(left), sw / 2, top + (i * 23f + 16f) * d, size, a or 0xFFFFFF)
                left -= l.length
            }
        }
        val cx = sw - 34f * d; val cy = h / 2f + 4f * d
        say("Atlamak için basılı tut", sw - 150f * d, cy + 4f * d, 11f * d, 0x90FFFFFF.toInt())
        ring.strokeWidth = 3f * d; ring.color = 0x50FFFFFF; c.drawCircle(cx, cy, 11f * d, ring)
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
