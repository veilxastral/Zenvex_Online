package com.zenvex.online.game

import kotlin.math.max
import kotlin.math.min

/**
 * Oyun içi sahnenin görüntüsü: sinema bandı, karartma, konuşma satırı ve atlama halkası.
 * Kamera, kişiler ve zaman çizelgesi Rust'tadır (Scene.rs, Scenes.txt).
 */
class Cinema(private val assets: android.content.res.AssetManager, private val atlas: Atlas) {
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
        band += ((if (on && !airing) 1f else 0f) - band) * min(1f, dt * 5f)
        shown += dt; headT += dt; stillT += dt; newsT += dt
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
    fun end() { time = 0f; headFor = 0f; stillFor = 0f; newsFor = 0f }

    // ------------------------------------------------------------------ haber yayını
    private var news = ""; private var newsLow = ""; private var newsT = 0f; private var newsFor = 0f; private var airFrom = -1f
    /** Yayın sürüyor: görüntü televizyon camının arkasındadır, sinema bandı kapalıdır */
    val airing get() = on && newsT < newsFor
    /** Haber bandı: yazılar yerinden oynamaz, yalnız belirir */
    fun news(line: String, low: String, seconds: Float) { if (!airing) airFrom = age; news = I18n.t(line); newsLow = I18n.t(low); newsT = 0f; newsFor = seconds }

    // ------------------------------------------------------------------ katmanlı resimler
    private var still: Still? = null
    private var stillT = 0f
    private var stillFor = 0f
    private val sheets = Sheets(assets, STILLS.flatMap { s -> s.layers.map { "Opening/${s.name}_${it.first}.webp" } }, null)
    private fun first(s: Still) = STILLS.takeWhile { it !== s }.sumOf { it.layers.size }
    val pictured get() = on && still != null && stillT < stillFor
    /** Resmi açar; sıradaki resim arka planda hazırlanır */
    fun picture(name: String, seconds: Float) { still = STILLS.firstOrNull { it.name == name }; stillT = 0f; stillFor = seconds }

    private val inkSharp = Ink(smooth = false)
    private val inkSoft = Ink()
    private val lamp = Ink(add = true)

    /**
     * Katmanlar uzaktan yakına çizilir; kamera süzülürken yakın katman daha çok kayar, aralarına alev, duman, kıvılcım ve sis girer.
     * Ölçüler katman birimindedir: resmin eni 1160, altı 580; dosya istenen büyüklükte ve yükseklikte olabilir.
     */
    fun drawPicture(c: Painter, sw: Float, sh: Float, nature: Nature) {
        val s = still ?: return
        // 4K katman ekranın gösterebildiği boya iner; zayıf ayarda daha azı yeter
        // yavaş kayan uzak katman daha küçük durur: ekran kartında bir sahne 40 MB'ı aşmaz
        val fine = Settings.current.fx >= 2; val most = sw.toInt()
        sheets.limit = { n -> if (!fine) most.coerceIn(960, 1280) else if (DEPTHS[n] < 0.4f) most.coerceIn(1160, 1440) else 2320 }
        nature.pulse(c, stillT + 40f)
        val from = first(s); val pages = s.layers.indices.map { sheets.get(from + it, c) }
        STILLS.getOrNull(STILLS.indexOf(s) + 1)?.let { n -> val f = first(n); if (stillFor - stillT < 4f) n.layers.indices.forEach { sheets.get(f + it, c) } }
        if (pages.any { it == null }) { fill.color = 0xFF000000.toInt(); c.drawRect(0f, 0f, sw, sh, fill); return }
        val calm = Settings.current.reduceMotion
        val p = if (calm) 0.5f else (stillT / stillFor).let { it * it * (3f - 2f * it) * 0.7f + it * 0.3f }
        val unit = max(sw / 1060f, sh / 540f); val zoom = s.zoom[0] + (s.zoom[1] - s.zoom[0]) * p
        val panX = s.pan[0] + (s.pan[1] - s.pan[0]) * p; val panY = s.pan[2] + (s.pan[3] - s.pan[2]) * p
        // resmin altı sinema bandının ya da haber bandının üstünde kalır; altta kalan boşluğu bantlar örter
        val low = 560f - sh / unit / 2f + (if (airing) 44f else 50f * band)
        fun k(d: Float) = unit * (1f + (zoom - 1f) * (0.3f + 0.7f * d))
        fun x(v: Float, d: Float) = sw / 2f + (v - 580f - panX * d) * k(d)
        fun y(v: Float, d: Float) = sh / 2f + (v - low - panY * d) * k(d)
        val rich = Settings.current.fxScale.coerceIn(0f, 1.4f); val now = stillT + 40f
        fun effects(after: Int) {
            for (e in s.effects) if (e.after == after) {
                val k = k(e.depth); val ex = x(e.x, e.depth); val ey = y(e.y, e.depth)
                if (e.kind == FLAME) c.effect(ex, ey - e.h * 0.52f * k, e.w * 0.86f * k, e.h * 0.54f * k, (e.x * 0.0131f + e.y * 0.0073f) % 1f, 16, 1f, -0.12f, 0xFFFF7A1E.toInt(), 0xFFFFF6CC.toInt())
                if (e.kind == WALK) { march(c, e, ex, ey, k, now); continue }
                if (rich <= 0f) continue
                c.save(); c.translate(ex, ey); c.scale(k, k)
                val w = nature.swarm
                when (e.kind) {
                    FLAME -> {
                        c.swarm(w.at(0f, -e.h * 0.4f, e.w * 0.5f, e.h * 0.3f).burst(26f, -96f, -22f, 22f, 2.4f, 14f).size(1.5f, 0.5f).color(0xFFB840, 0xFF400D, 1f).of((e.w * 0.16f * rich).toInt() + 3, now, add = true))
                        c.swarm(w.at(0f, -e.h * 0.8f, e.w * 0.4f, e.h * 0.2f).burst(20f, -52f, -5f, 26f, 4.2f, 8f).size(e.w * 0.16f, e.w * 0.5f).color(0x292121, 0x1A1A1F, 0.26f).of((8 * rich).toInt(), now, soft = true))
                    }
                    EMBER -> c.swarm(w.at(0f, 0f, e.w, e.h).burst(30f, -58f, -10f, 24f, 5.2f, 18f).size(1.9f, 0.6f).color(e.color, e.last, 1f).of((e.count * rich).toInt(), now, add = true))
                    MOTE -> c.swarm(w.at(0f, 0f, e.w, e.h).burst(9f, -7f, 0f, 5f, 7f, 12f).size(1.2f, 0.7f).color(e.color, e.last, 0.8f).of((e.count * rich).toInt(), now, add = true))
                    SMOKE -> c.swarm(w.at(0f, 0f, e.w, e.h).burst(10f, -26f, -2f, 12f, 6f, 6f).size(6f, 30f).color(e.color, e.last, 0.30f).of(e.count, now, soft = true))
                    HAZE -> c.swarm(w.at(0f, 0f, e.w, e.h).burst(6f, 0f, 0f, 8f, 11f, 4f).size(90f, 130f).color(e.color, e.last, 0.13f).of(e.count, now, soft = true))
                }
                c.restore()
            }
        }
        fill.color = 0xFF000000.toInt(); c.drawRect(0f, 0f, sw, sh, fill)
        if (s.graph > 0) c.effect(sw / 2f, sh / 2f, sw / 2f, sh / 2f, 0.3f, s.graph, (0.06f + 0.94f * p).coerceIn(0f, 1f), 0f, if (s.graph == 24) 0xFFFF3A1E.toInt() else 0xFF46C88C.toInt(), if (s.graph == 24) 0xFFFFF0D0.toInt() else 0xFFD8FFC8.toInt())
        for ((i, page) in pages.withIndex()) {
            page ?: continue
            val d = s.layers[i].second
            // piksel çizim keskin kalır, ekrandan büyük resim yumuşak küçülür
            c.draw(page, 0f, 0f, page.width.toFloat(), page.height.toFloat(), x(0f, d), y(580f - 1160f * page.height / page.width, d), x(1160f, d), y(580f, d), if (page.width <= 1160) inkSharp else inkSoft)
            effects(i)
        }
        c.beginLight(0xFF000000.toInt() or ((s.light[0] * 255).toInt() shl 16) or ((s.light[1] * 255).toInt() shl 8) or (s.light[2] * 255).toInt())
        for (e in s.effects) if (e.glow > 0f) {
            val live = if (e.kind == BEACON) { if ((stillT * 1.9f + e.count * 0.5f) % 1f < 0.34f) 1f else 0.04f } else if (e.kind == FLAME) 0.80f + 0.14f * kotlin.math.sin(stillT * 8.3f + e.x) * kotlin.math.sin(stillT * 5.1f + e.y) else 0.92f + 0.08f * kotlin.math.sin(stillT * 1.7f + e.x)
            val r = e.glow * k(e.depth) * (if (e.kind == BEACON) live else 0.8f + 0.2f * live); val gx = x(e.x, e.depth); val gy = y(e.y - e.h * 0.4f, e.depth)
            lamp.color = -1; lamp.alpha = 255
            lamp.gradient = (tones.getOrPut(e.color) { Gradient(true, intArrayOf((0xB0 shl 24) or e.color, (0x38 shl 24) or e.color, e.color), floatArrayOf(0f, 0.45f, 1f)) }).at(gx, gy, r)
            c.drawCircle(gx, gy, r, lamp)
        }
        c.shine()
        val look = nature.look(0f, 0f)
        look[12] = if (Settings.current.reduceFlash) 0.35f else 0.70f; look[13] = if (Settings.current.fx >= 1) s.shafts else 0f; look[15] = 0.42f
        look[23] = now; look[30] = if (calm || Settings.current.fx < 1) 0f else s.heat; look[31] = 0.30f; look[32] = 0.45f
        c.compose(look)
        look[30] = 0f
        if (airing) {
            // kanal açılırken, görüntü değişirken ve yayın kesilirken ekranı karınca kaplar
            val cut = max(0.5f - stillT, max(0.9f - (age - airFrom), if (stillFor - stillT < 0.45f) 0.45f - (stillFor - stillT) else 0f)) * 2f
            val burst = if (Settings.current.reduceFlash) cut.coerceIn(0f, 0.5f) else cut.coerceIn(0f, 1f)
            c.effect(sw / 2f, sh / 2f, sw / 2f, sh / 2f, 0.3f, 26, 0f, burst, -1, -1)
        }
        // açılırken karanlıktan gelir, kapanırken karanlığa gider
        val dark = if (airing) 0f else 1f - min(stillT / 0.9f, (stillFor - stillT) / 0.6f).coerceIn(0f, 1f)
        if (dark > 0f) { fill.color = (dark * 255).toInt() shl 24; c.drawRect(0f, 0f, sw, sh, fill) }
        sheets.trim(500, c) { it in from until from + s.layers.size }
    }
    /** Uyuyanlar: gözleri kapalı, aynı yöne, birbirine bakmadan yürürler */
    private val marcher = Ink(smooth = false)
    private fun march(c: Painter, e: Live, ex: Float, ey: Float, k: Float, now: Float) {
        marcher.tint = 0xB4000000.toInt() or e.color
        for (i in 0 until e.count) {
            val f = (i * 0.618f + (i * i % 7) * 0.031f + now * (0.012f + (i % 3) * 0.0016f)) % 1f
            val body = MARCH[i % MARCH.size]; val step = ((now * 5.2f + i * 2.7f).toInt()) % 8
            val sp = atlas["z/$body/walk_3_$step"] ?: continue
            val page = atlas.page(sp, c) ?: continue
            val row = i % 3; val u = k * (0.60f + 0.16f * row) * sp.k * e.h / 100f
            val px = ex + (f - 0.5f) * e.w * k; val py = ey + (row * 9f - f * 26f) * k
            marcher.alpha = (255 * min(1f, min(f, 1f - f) * 9f)).toInt()
            c.draw(page, sp.src.left.toFloat(), sp.src.top.toFloat(), sp.src.right.toFloat(), sp.src.bottom.toFloat(), px - sp.ax * u, py - sp.ay * u, px + (sp.w - sp.ax) * u, py + (sp.h - sp.ay) * u, marcher)
        }
    }
    private val tones = HashMap<Int, Gradient>()
    /** Resimler bitince ekran kartındaki yerleri boşalır */
    fun rest(c: Painter) = sheets.trim(20000, c)

    /** [say]: yazı, sol başı, taban, boy, renk, büyük yazı tipi mi. Yazı satırın son yerinde durur, soldan sağa açılır; kaymaz. */
    fun draw(c: Painter, sw: Float, sh: Float, d: Float, font: android.graphics.Typeface, display: android.graphics.Typeface, say: (String, Float, Float, Float, Int, Boolean) -> Unit) {
        if (on && !pictured && now[4] > 0.003f) { fill.color = (now[4] * 255).toInt().coerceIn(0, 255) shl 24; c.drawRect(0f, 0f, sw, sh, fill) }
        val h = sh * 0.115f * band
        if (band > 0f) { fill.color = 0xFF000000.toInt(); c.drawRect(0f, 0f, sw, h, fill); c.drawRect(0f, sh - h, sw, sh, fill) }
        if (airing) bulletin(c, sw, sh, d, font, display, say)
        if (shown < time) {
            // konuşma: uzun çeviri en çok üç satıra bölünür; oyun sürerken altta, sahnede bandın üstünde
            val size = 17f * d
            if (lines.isEmpty() || last != sw) { last = sw; lines = wrap(I18n.t(text), size, font, sw * (if (on) 0.7f else 0.46f)) }
            val alpha = min(1f, min(shown * 5f, (time - shown) * 4f)).coerceAtLeast(0f)
            val a = (alpha * 255).toInt() shl 24
            val top = sh - (if (airing) 78f * d else h) - (lines.size * 23f + (if (on) 6f else 18f)) * d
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

    /** Kanalın yazıları: solda kırmızı CANLI ve saat, altta başlık ile alt satır; hiçbiri kaymaz */
    private fun bulletin(c: Painter, sw: Float, sh: Float, d: Float, font: android.graphics.Typeface, display: android.graphics.Typeface, say: (String, Float, Float, Float, Int, Boolean) -> Unit) {
        val a = (min(1f, newsT * 4f) * 255).toInt(); val left = 26f * d; val right = sw - 26f * d; val base = sh - 18f * d
        fun box(l: Float, t: Float, r: Float, b: Float, color: Int, k: Float = 1f) { fill.color = ((a * k).toInt() shl 24) or color; c.drawRect(l, t, r, b, fill) }
        fun wide(s: String, size: Float, f: android.graphics.Typeface): Float { fill.typeface = f; fill.textSize = size; return fill.measureText(s) }
        // kanal ve canlı işareti
        val live = I18n.t("CANLI"); val name = I18n.t("KUZEY HABER"); val lw = wide(live, 12f * d, font); val nw = wide(name, 12f * d, font); val top = 16f * d
        box(left, top, left + lw + 28f * d, top + 21f * d, 0xC4201C)
        if (newsT % 1.2f < 0.75f) { fill.color = (a shl 24) or 0xFFFFFF; c.drawCircle(left + 11f * d, top + 10.5f * d, 3.2f * d, fill) }
        say(live, left + 19f * d, top + 15f * d, 12f * d, (a shl 24) or 0xFFFFFF, false)
        box(left + lw + 28f * d, top, left + lw + nw + 46f * d, top + 21f * d, 0x10161E, 0.85f)
        say(name, left + lw + 37f * d, top + 15f * d, 12f * d, (a shl 24) or 0xE8EEF2, false)
        // başlık: dar ekranda ya da uzun çeviride küçülür; alt satır ekranın iki yanına ve dibine uzanır
        var size = 21f * d; val room = right - left; val w = wide(news, size, display); if (w > room) size *= room / w
        box(0f, base - 22f * d, sw, sh, 0x0A0F16); box(0f, base - 57f * d, sw, base - 22f * d, 0x101A26, 0.94f); box(0f, base - 57f * d, 12f * d, base - 22f * d, 0xC4201C)
        box(0f, base - 22f * d, sw, base - 20.5f * d, 0xC4201C)
        say(news, left, base - 39.5f * d + size * 0.36f, size, (a shl 24) or 0xFFFFFF, true)
        var small = 14f * d; val lowWide = wide(newsLow, small, font); if (lowWide > room) small *= room / lowWide
        say(newsLow, left, base - 2f * d, small, (a shl 24) or 0xC8D4DE, false)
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

    /** Resmin içindeki canlı şey: [after]. katmandan sonra çizilir; [glow]: çevresini aydınlattığı yarıçap */
    private class Live(val kind: Int, val after: Int, val depth: Float, val x: Float, val y: Float, val w: Float, val h: Float, val color: Int, val glow: Float = 0f, val count: Int = 0, val last: Int = color)
    /** [layers]: dosya adı ve yakınlık (0 gök, 1 en ön); [zoom]: ilk ve son büyütme; [pan]: sağa ve aşağı ilk ve son kayma */
    private class Still(val name: String, val layers: List<Pair<String, Float>>, val zoom: FloatArray, val pan: FloatArray, val light: FloatArray, val shafts: Float, val heat: Float, val effects: List<Live>, val graph: Int = 0)

    private companion object {
        const val HOLD = 0.8f
        const val FLAME = 0; const val EMBER = 1; const val MOTE = 2; const val SMOKE = 3; const val HAZE = 4; const val LAMP = 5; const val WALK = 6; const val BEACON = 7
        private val MARCH = arrayOf("office", "lumberjack", "office", "sailor", "lumberjack", "mummy")
        const val FIRE = 0xFF8A3A; const val GREEN = 0x4CF0A8

        /** Açılışın resimleri, sırasıyla: haber yayını (yeşeren kent, hastane, yürüyenler, mikroskop, harita, kordon), son sakin akşam, yangın, Kök Kapısı, bugünün şafağı */
        val STILLS = listOf(
            Still("Green", listOf("Sky" to 0f, "Far" to 0.18f, "Mid" to 0.42f, "Camp" to 0.68f, "Near" to 1f), floatArrayOf(1f, 1.06f), floatArrayOf(-22f, 20f, 0f, 0f), floatArrayOf(0.98f, 0.98f, 0.94f), 0.10f, 0f, listOf(
                Live(HAZE, 1, 0.3f, 580f, 470f, 900f, 30f, 0xB8D0B0, count = 8), Live(MOTE, 3, 0.8f, 580f, 420f, 1000f, 240f, 0xE8FFB0, count = 60),
            )),
            Still("Hospital", listOf("Sky" to 0f, "Far" to 0.18f, "Mid" to 0.42f, "Camp" to 0.68f, "Near" to 1f), floatArrayOf(1.05f, 1f), floatArrayOf(18f, -14f, 0f, 0f), floatArrayOf(0.62f, 0.68f, 0.82f), 0f, 0f, listOf(
                Live(BEACON, 2, 0.42f, 655f, 380f, 0f, 0f, 0xFF3020, 300f), Live(BEACON, 2, 0.42f, 800f, 372f, 0f, 0f, 0x3060FF, 300f, count = 1),
                Live(LAMP, 2, 0.42f, 520f, 420f, 0f, 0f, 0xFFC880, 230f), Live(HAZE, 3, 0.6f, 580f, 540f, 1000f, 20f, 0x5A6A88, count = 10),
            )),
            Still("Walkers", listOf("Sky" to 0f, "Far" to 0.18f, "Mid" to 0.42f, "Camp" to 0.68f, "Near" to 1f), floatArrayOf(1f, 1.10f), floatArrayOf(-16f, 34f, 0f, 0f), floatArrayOf(0.82f, 0.78f, 0.84f), 0f, 0f, listOf(
                Live(HAZE, 1, 0.3f, 600f, 450f, 900f, 30f, 0x9A7A84, count = 10), Live(WALK, 2, 0.55f, 640f, 520f, 780f, 150f, 0x241C28, count = 15),
                Live(HAZE, 3, 0.8f, 580f, 540f, 1000f, 20f, 0x6A5464, count = 9),
            )),
            Still("Cells", emptyList(), floatArrayOf(1f, 1f), FloatArray(4), floatArrayOf(1f, 1f, 1f), 0f, 0f, emptyList(), 25),
            Still("Map", emptyList(), floatArrayOf(1f, 1f), FloatArray(4), floatArrayOf(1f, 1f, 1f), 0f, 0f, emptyList(), 24),
            Still("Cordon", listOf("Sky" to 0f, "Far" to 0.18f, "Mid" to 0.42f, "Camp" to 0.68f, "Near" to 1f), floatArrayOf(1.02f, 1.08f), floatArrayOf(20f, -18f, 0f, 0f), floatArrayOf(0.78f, 0.70f, 0.68f), 0f, 0.008f, listOf(
                Live(FLAME, 1, 0.18f, 420f, 476f, 90f, 96f, FIRE, 240f), Live(FLAME, 1, 0.18f, 700f, 480f, 110f, 120f, FIRE, 280f), Live(FLAME, 1, 0.18f, 880f, 476f, 80f, 90f, FIRE),
                Live(LAMP, 2, 0.42f, 247f, 366f, 0f, 0f, 0xFFF0C8, 260f), Live(EMBER, 3, 0.85f, 580f, 520f, 1100f, 120f, 0xFFB050, count = 90, last = 0xFF3A10),
            )),
            Still("Camp", listOf("Sky" to 0f, "Far" to 0.18f, "Mid" to 0.42f, "Camp" to 0.68f, "Near" to 1f), floatArrayOf(1f, 1.07f), floatArrayOf(-34f, 30f, 0f, 0f), floatArrayOf(0.86f, 0.80f, 0.86f), 0.10f, 0f, listOf(
                Live(HAZE, 1, 0.3f, 600f, 470f, 900f, 40f, 0x9A6A80, count = 9),
                Live(SMOKE, 2, 0.42f, 443f, 172f, 6f, 4f, 0x8A7888, count = 9, last = 0x4A4058),
                Live(FLAME, 3, 0.68f, 560f, 540f, 46f, 54f, FIRE, 300f),
                Live(LAMP, 3, 0.68f, 272f, 460f, 0f, 0f, 0xFFB060, 90f), Live(LAMP, 3, 0.42f, 372f, 290f, 0f, 0f, 0xFFC070, 120f), Live(LAMP, 3, 0.42f, 466f, 280f, 0f, 0f, 0xFFC070, 100f),
                Live(MOTE, 3, 0.8f, 600f, 420f, 900f, 200f, 0xFFD890, count = 46),
            )),
            Still("Fire", listOf("Sky" to 0f, "Far" to 0.18f, "Mid" to 0.42f, "Camp" to 0.68f, "Near" to 1f), floatArrayOf(1.02f, 1.10f), floatArrayOf(26f, -20f, 0f, 0f), floatArrayOf(0.74f, 0.62f, 0.62f), 0f, 0.012f, listOf(
                Live(FLAME, 1, 0.18f, 210f, 470f, 110f, 120f, FIRE), Live(FLAME, 1, 0.18f, 560f, 476f, 130f, 140f, FIRE, 260f), Live(FLAME, 1, 0.18f, 800f, 474f, 120f, 130f, FIRE, 240f), Live(FLAME, 1, 0.18f, 980f, 470f, 100f, 110f, FIRE),
                Live(FLAME, 2, 0.42f, 392f, 224f, 150f, 150f, FIRE, 330f), Live(FLAME, 2, 0.42f, 462f, 330f, 90f, 110f, FIRE), Live(FLAME, 2, 0.42f, 700f, 470f, 90f, 130f, FIRE),
                Live(FLAME, 3, 0.68f, 252f, 470f, 110f, 120f, FIRE, 300f), Live(FLAME, 3, 0.68f, 830f, 452f, 140f, 150f, FIRE, 340f), Live(FLAME, 3, 0.68f, 930f, 528f, 80f, 90f, FIRE, 200f),
                Live(EMBER, 3, 0.85f, 580f, 520f, 1100f, 160f, 0xFFC050, count = 190, last = 0xFF3A10),
                Live(EMBER, 4, 1.2f, 580f, 600f, 1200f, 120f, 0xFFA040, count = 60, last = 0xFF3A10),
            )),
            Still("Gate", listOf("Sky" to 0f, "Far" to 0.25f, "Gate" to 0.5f, "Hero" to 0.72f, "Near" to 1f), floatArrayOf(1f, 1.12f), floatArrayOf(0f, 0f, 0f, 10f), floatArrayOf(0.70f, 0.76f, 0.76f), 0f, 0.004f, listOf(
                Live(HAZE, 1, 0.3f, 580f, 440f, 900f, 60f, 0x2E8A6A, count = 11),
                Live(LAMP, 2, 0.5f, 590f, 300f, 0f, 0f, GREEN, 420f), Live(LAMP, 2, 0.5f, 590f, 330f, 0f, 0f, 0xC8FFE8, 170f),
                Live(EMBER, 2, 0.5f, 590f, 470f, 220f, 40f, 0xB0FFD8, count = 90, last = 0x20A070),
                Live(MOTE, 3, 0.85f, 580f, 360f, 1000f, 380f, 0x9AFFD8, count = 80, last = 0x2AA878),
                Live(HAZE, 3, 0.8f, 580f, 556f, 1000f, 20f, 0x3A9A78, count = 10),
            )),
            Still("Dawn", listOf("Sky" to 0f, "Hills" to 0.12f, "Far" to 0.28f, "Camp" to 0.5f, "Near" to 1f), floatArrayOf(1.08f, 1f), floatArrayOf(34f, -28f, 0f, 0f), floatArrayOf(0.92f, 0.86f, 0.88f), 0.24f, 0f, listOf(
                Live(HAZE, 1, 0.2f, 700f, 420f, 1000f, 30f, 0xFFE0C8, count = 12), Live(HAZE, 2, 0.4f, 640f, 474f, 1000f, 26f, 0xF0DCD0, count = 12),
                Live(LAMP, 0, 0f, 730f, 372f, 0f, 0f, 0xFFE0A0, 420f),
                Live(SMOKE, 3, 0.5f, 478f, 322f, 4f, 3f, 0xE8DCD8, count = 8, last = 0xB8B0B8), Live(SMOKE, 3, 0.5f, 700f, 486f, 5f, 3f, 0xE0D4D0, count = 9, last = 0xB0A8B0),
                Live(LAMP, 3, 0.5f, 700f, 486f, 0f, 0f, 0xFFA050, 60f),
                Live(MOTE, 4, 1f, 580f, 380f, 1000f, 320f, 0xFFF0B8, count = 70),
            )),
        )
        private val DEPTHS = STILLS.flatMap { s -> s.layers.map { it.second } }
    }
}
