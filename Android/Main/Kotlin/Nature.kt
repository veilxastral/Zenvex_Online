package com.zenvex.online.game

import android.graphics.Bitmap
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * Yaşayan doğanın görüntüsü: gün ışığı, göl, yağış, dökülen yapraklar, ateş böcekleri, sis. Saat, mevsim ve hava Rust'ta hesaplanır
 * (Core/Nature.rs); burada yalnız çizilir. Bütün çağrılar çizim iş parçacığından yapılır.
 */
class Nature {
    private val sky = FloatArray(23)
    /** oyun saati, aydınlık, ayın doluluğu, mevsim (0 ilkbahar … 3 kış), güneş, hava, gücü, rüzgâr */
    val hour get() = sky[0]
    val light get() = sky[1]
    val season get() = sky[3].toInt()
    val weather get() = sky[5].toInt()
    val strength get() = sky[6]
    val wind get() = sky[7]
    val snow get() = sky[20]
    private val sun get() = sky[4]
    private val moon get() = sky[2] * (1f - sun) * (if (weather == CLEAR || weather == SNOW) 1f else 1f - strength * 0.8f)

    private var polled = -1f
    private var time = 0f
    private var camX = 0f; private var camY = 0f; private var scale = 1f; private var sw = 0; private var sh = 0
    private fun wx(x: Float) = (x - camX) * scale + sw / 2f
    private fun wy(y: Float) = (y - camY) * scale + sh / 2f

    /** Karenin başı: saati ve [atX], [atY] noktasının bölgesindeki havayı günceller; zemin yeniden boyanmalıysa `true` döner */
    fun begin(c: Painter, now: Float, dt: Float, camX: Float, camY: Float, scale: Float, sw: Int, sh: Int, atX: Float, atY: Float): Boolean {
        time = now
        this.camX = camX; this.camY = camY; this.scale = scale; this.sw = sw; this.sh = sh
        var repaint = false
        if (polled < 0f || abs(now - polled) > 0.25f) {
            polled = now
            repaint = synchronized(GameSession.lock) { Native.setClock(GameSession.handle, System.currentTimeMillis() / 1000.0, atX, atY, sky) } != 0
            val rain = if (weather == RAIN || weather == STORM) strength else 0f
            val shore = lakes?.maxOfOrNull { l -> 1f - (max(0f, max(abs(camX - l.cx) - (l.x1 - l.x0) / 2, abs(camY - l.cy) - (l.y1 - l.y0) / 2)) / 500f) } ?: 0f
            Ambience.set(rain, max(0f, wind - 0.25f) * 1.3f, if (snow <= 0f && rain < 0.2f && season != WINTER) 1f - sun else 0f, if (snow > 0.6f) 0f else shore.coerceIn(0f, 1f))
        }
        if (repaint) mapTone = if (painted) tone() else null
        trees = 0
        val near = lakeInView()
        values(near)
        c.nature(numbers)
        fall(dt)
        return repaint
    }

    // ------------------------------------------------------------------ gölgelendiriciye giden sayılar
    private val numbers = FloatArray(41)
    private val fires = FloatArray(12)
    private var fireCount = 0
    private fun put(at: Int, a: Float, b: Float, c: Float) { numbers[at] = a; numbers[at + 1] = b; numbers[at + 2] = c }

    private fun values(lake: Lake?) {
        val unit = 1f / 512f
        // büyük sayılar eski ekran kartında bozulur: başlangıç yakına alınır (göl görünürken gölün köşesine sabitlenir, desen zıplamaz)
        val bx = floor((lake?.x0 ?: camX) * unit); val by = floor((lake?.y0 ?: camY) * unit)
        val n = numbers
        n[0] = unit / scale; n[1] = (camX - sw / 2f / scale) * unit - bx; n[2] = (camY - sh / 2f / scale) * unit - by
        n[3] = time % 3000f; n[4] = if (snow > 0.6f) 1f else 0f; n[5] = 0.55f * sun * (1f - strength * (if (weather == CLEAR) 0f else 0.8f)); n[6] = 0f
        for (i in 0..5) n[7 + i] = sky[13 + i]
        put(13, 1.62f, 1.04f, 1.32f)                                                    // çiçek
        val g = sky[8]; val u = sun
        fun mix(a: Float, b: Float, k: Float) = a + (b - a) * k
        put(16, mix(0.22f, 0.30f, u) + 0.10f * g, mix(0.42f, 0.62f, u) - 0.08f * g, mix(0.52f, 0.62f, u) - 0.05f * g)   // sığ
        put(19, mix(0.05f, 0.07f, u) + 0.05f * g, mix(0.14f, 0.25f, u) - 0.05f * g, mix(0.27f, 0.38f, u) - 0.02f * g)   // derin
        put(22, mix(0.35f, 0.55f, u) + 0.45f * g, mix(0.45f, 0.75f, u) - 0.15f * g, mix(0.65f, 0.85f, u) - 0.35f * g)   // gökyüzü
        if (lake != null) {
            // ay çok uzaktadır: kamera yürürken neredeyse seninle gelir ama gölün içinde kalır
            moonX = lake.cx + (camX - lake.cx) * 0.7f; moonY = lake.cy + (camY - lake.cy) * 0.7f
            n[25] = moonX * unit - bx; n[26] = moonY * unit - by
        }
        n[27] = 0.085f; n[28] = moon
        for (i in 0..3) {
            val on = i < fireCount
            put(29 + i * 3, if (on) fires[i * 3] * unit - bx else 0f, if (on) fires[i * 3 + 1] * unit - by else 0f, if (on) fires[i * 3 + 2] else 0f)
        }
        fireCount = 0
    }

    /** Suya vuran ateş ışığı (bir sonraki karede yansır) */
    fun fire(x: Float, y: Float) {
        if (fireCount >= 4 || sun > 0.7f || lakeInView() == null) return
        fires[fireCount * 3] = x; fires[fireCount * 3 + 1] = y; fires[fireCount * 3 + 2] = 1f - sun; fireCount++
    }

    // ------------------------------------------------------------------ göl
    private class Lake(val x0: Float, val y0: Float, val x1: Float, val y1: Float, val depth: IntArray) {
        val cx = (x0 + x1) / 2; val cy = (y0 + y1) / 2
        var texture: Texture? = null
        /** kıyıdan uzaklık (dünya pikseli; karada 0) */
        fun at(x: Float, y: Float): Float {
            val i = ((x - x0) / (x1 - x0) * DEPTH_W).toInt(); val j = ((y - y0) / (y1 - y0) * DEPTH_H).toInt()
            return if (i !in 0 until DEPTH_W || j !in 0 until DEPTH_H) 0f else (depth[j * DEPTH_W + i] ushr 24) / 1.5f
        }
    }
    private var lakes: List<Lake>? = null
    private var owner: Painter? = null
    private var moonX = 0f; private var moonY = 0f

    private fun lakeInView(): Lake? {
        val all = lakes ?: ArrayList<Lake>().also { out ->
            val b = FloatArray(4)
            while (true) {
                val d = IntArray(DEPTH_W * DEPTH_H)
                if (synchronized(GameSession.lock) { Native.lake(GameSession.handle, out.size, DEPTH_W, DEPTH_H, d, b) } == 0) break
                out += Lake(b[0], b[1], b[2], b[3], d)
            }
            lakes = out
        }
        val hw = sw / 2f / scale; val hh = sh / 2f / scale
        return all.firstOrNull { it.x1 > camX - hw && it.x0 < camX + hw && it.y1 > camY - hh && it.y0 < camY + hh }
    }

    /** Görünen gölün sırası; yoksa -1 */
    fun lakeIndex(): Int = lakeInView()?.let { lakes?.indexOf(it) } ?: -1

    /** Suyun kıyıdan uzaklığı; karada 0 */
    fun depth(x: Float, y: Float): Float = lakes?.maxOfOrNull { it.at(x, y) } ?: 0f

    /** Zeminden önce: göl yüzeyi. Zemin parçalarında su yeri saydamdır, kıyı bunun üstüne oturur. */
    fun drawWater(c: Painter): Boolean {
        val l = lakeInView() ?: return false
        if (owner !== c) { owner = c; lakes?.forEach { it.texture = null } }
        val t = l.texture ?: c.load(Bitmap.createBitmap(l.depth, DEPTH_W, DEPTH_H, Bitmap.Config.ARGB_8888)).also { l.texture = it }
        c.water(t, wx(l.x0), wy(l.y0), wx(l.x1), wy(l.y1))
        return true
    }

    private val mirror = Ink(smooth = false)
    private val mirrorPlant = FloatArray(4)

    /** Kıyıdaki görselin sudaki dalgalı aksi: ters çevrilmiş, yatay dilimleri ayrı salınır */
    fun reflect(c: Painter, page: Texture, sp: Sprite, x: Float, y: Float, plant: FloatArray?, flip: Boolean = false) {
        if (snow > 0.6f) return
        val k = sp.k * scale; val tall = sp.ay * 0.8f
        // yakınında su yoksa çizilmez
        if (depth(x, y + 40f) <= 0f && depth(x, y + 110f) <= 0f && depth(x, y + 190f) <= 0f) return
        mirror.alpha = 105; mirror.filter = 0xFF9CC4DC.toInt()
        mirror.plant = plant?.let { it.copyInto(mirrorPlant) }
        val slices = 9
        val l = wx(x) - sp.ax * k; val sy = wy(y); val s = sp.src
        for (i in 0 until slices) {
            val a = sp.ay * i / slices; val b = sp.ay * (i + 1) / slices
            val off = sin(time * 2.1f + (y + a) * 0.09f + i * 1.3f) * (0.8f + i * 0.35f) * scale * 1.6f
            val y0 = sy + tall * sp.k * scale * i / slices; val y1 = sy + tall * sp.k * scale * (i + 1) / slices
            val x0 = l + off; val x1 = x0 + sp.w * k
            c.draw(page, s.left.toFloat(), s.top + sp.ay - b, s.right.toFloat(), s.top + sp.ay - a, if (flip) x1 else x0, y1, if (flip) x0 else x1, y0, mirror)
        }
    }

    // ------------------------------------------------------------------ ağaçlar
    private var trees = 0
    private val treeX = FloatArray(48); private val treeY = FloatArray(48); private val treeH = FloatArray(48); private val treeHue = FloatArray(48)
    private val plant = FloatArray(4)
    /** Mevsim boyası gerekiyor mu (yazın görseller olduğu gibi çizilir) */
    val painted get() = sky[19] > 0f || snow > 0f

    /** Sabit nesnenin mevsim boyası; [green] yeşilinin ne kadarı değişir, [cover] kar tutar mı */
    fun plant(green: Float, cover: Float, phase: Float, blooms: Boolean): FloatArray {
        val hue = phase * 0.6180339f + phase * phase * 0.137f
        plant[0] = green * sky[19]; plant[1] = cover * snow; plant[2] = hue - floor(hue)
        plant[3] = if (blooms && season == SPRING && plant[2] > 0.55f) 1f - sky[22] else 0f
        return plant
    }

    /** Görünen yapraklı ağaç: yapraklar buradan kopar */
    fun tree(x: Float, y: Float, height: Float, hue: Float) {
        if (trees >= treeX.size) return
        treeX[trees] = x; treeY[trees] = y; treeH[trees] = height; treeHue[trees] = hue; trees++
    }

    // ------------------------------------------------------------------ düşen yapraklar
    private class Leaf { var x = 0f; var y = 0f; var z = 0f; var life = 0f; var seed = 0f; var color = 0; var rest = false; var vx = 0f; var vy = 0f; var vz = 0f; var size = 1f }
    private val leaves = ArrayList<Leaf>()
    private val spare = ArrayList<Leaf>()
    private var footX = 0f; private var footY = 0f; private var footSpeed = 0f

    /** Oyuncunun yeri: yerdeki yapraklar yanından koşunca havalanır, karda iz kalır */
    fun foot(x: Float, y: Float, dt: Float) {
        val moved = hypot(x - footX, y - footY)
        footSpeed = if (dt > 0f && moved < 200f) moved / dt else 0f
        footX = x; footY = y
        if (snow > 0.5f && moved in 0.1f..200f) {
            stride += moved
            if (stride > 34f) {
                stride = 0f; side = -side
                val i = printAt % PRINTS; printAt++
                val d = max(moved, 0.01f)
                printX[i] = x + (y - lastY) / d * 6f * side; printY[i] = y - (x - lastX) / d * 4f * side; printT[i] = time
            }
        }
        lastX = x; lastY = y
    }
    private var stride = 0f; private var side = 1f; private var lastX = 0f; private var lastY = 0f; private var printAt = 0
    private val printX = FloatArray(PRINTS); private val printY = FloatArray(PRINTS); private val printT = FloatArray(PRINTS) { -100f }

    /** Vurulan ağaçtan yaprak ya da kar tozu yağar */
    fun shake(x: Float, y: Float) { repeat((7 * Settings.current.fxScale).toInt() + 2) { drop(x, y, 150f, 0.5f) } }

    private fun drop(x: Float, y: Float, height: Float, hue: Float) {
        if (leaves.size >= cap) return
        val f = spare.removeLastOrNull() ?: Leaf()
        val r = Math.random().toFloat()
        f.x = x + (Math.random().toFloat() - 0.5f) * height * 0.8f; f.y = y + (Math.random().toFloat() - 0.4f) * 24f
        f.z = height * (0.45f + Math.random().toFloat() * 0.5f)
        f.seed = r * 40f; f.life = 0f; f.rest = false; f.vx = 0f; f.vy = 0f; f.vz = 0f; f.size = 2.2f + Math.random().toFloat() * 1.8f
        f.color = when {
            snow > 0.5f -> 0xFFE8F2FF.toInt()
            season == SPRING -> if (hue > 0.55f) 0xFFF6B8D4.toInt() else 0xFF9CCB5A.toInt()
            season == AUTUMN -> AUTUMN_COLORS[((hue * 0.7f + r * 0.3f) * AUTUMN_COLORS.size).toInt().coerceIn(0, AUTUMN_COLORS.size - 1)]
            else -> if (r > 0.5f) 0xFF6FA044.toInt() else 0xFF86B352.toInt()
        }
        leaves += f
    }
    private val cap get() = (90 * Settings.current.fxScale).toInt().coerceIn(24, 160)

    private fun fall(dt: Float) {
        // önceki karede görünen ağaçlardan kopuş; rüzgâr arttıkça çoğalır
        val each = when { snow > 0.5f -> 0.05f; season == AUTUMN -> 0.55f; season == SPRING -> 0.10f; else -> 0.03f } * (0.5f + wind * 1.6f)
        if (Settings.current.particles && seen > 0 && Math.random() < min(0.9f, each * seen * dt)) {
            val i = (Math.random() * seen).toInt().coerceIn(0, seen - 1)
            drop(treeX[i], treeY[i], treeH[i], treeHue[i])
        }
        var w = 0
        for (f in leaves) {
            f.life += dt
            if (f.rest) {
                f.x += f.vx * dt; f.y += f.vy * dt; f.vx *= 1f - min(1f, 3f * dt); f.vy *= 1f - min(1f, 3f * dt)
                val d = hypot(f.x - footX, f.y - footY)
                if (d < 46f && footSpeed > 130f && f.life > 0.4f) {
                    f.rest = false; f.life = 0f; f.z = 2f; f.vz = 90f + footSpeed * 0.25f
                    f.vx = (f.x - footX) * 2f; f.vy = (f.y - footY) * 1.4f
                }
            } else {
                f.vz = max(f.vz - 260f * dt, -46f - f.size * 5f)
                f.z += f.vz * dt
                f.x += (sin(time * 2.2f + f.seed) * 34f + wind * 95f + f.vx) * dt; f.y += (cos(time * 1.7f + f.seed) * 9f + f.vy) * dt
                if (f.z <= 0f) { f.z = 0f; f.rest = true; f.life = 0f; f.vx = 0f; f.vy = 0f; f.vz = 0f }
            }
            val stays = if (snow > 0.5f) 0.3f else 40f
            if (f.rest && f.life > stays || abs(f.x - camX) > 1600f || abs(f.y - camY) > 1100f) spare += f else leaves[w++] = f
        }
        while (leaves.size > w) leaves.removeAt(leaves.size - 1)
    }
    /** Karenin sonunda: bu karede görünen ağaç sayısı bir sonraki karenin kopuşlarına kalır */
    private var seen = 0

    private val dot = Ink()
    private fun leaf(c: Painter, f: Leaf) {
        val wet = f.rest && depth(f.x, f.y) > 0f && snow < 0.6f
        val x = wx(f.x) + (if (wet) sin(time * 0.8f + f.seed) * 5f * scale else 0f); val y = wy(f.y - f.z) + (if (wet) cos(time + f.seed) * 2f * scale else 0f)
        if (x < -20 || x > sw + 20 || y < -20 || y > sh + 20) return
        // yaprak havada döner: eni açıldıkça kapandıkça değişir
        val turn = if (f.rest) 1f else abs(cos(time * 4.5f + f.seed)) * 0.85f + 0.15f
        val w = f.size * scale * (0.5f + turn); val h = f.size * scale * (1.25f - turn * 0.5f)
        val a = if (f.rest) ((40f - f.life) / 6f).coerceIn(0f, 1f) else 1f
        dot.color = f.color; dot.alpha = (255 * a).toInt()
        c.drawRect(x - w, y - h * 0.5f, x + w, y + h * 0.5f, dot)
        dot.color = 0xFF000000.toInt(); dot.alpha = (60 * a).toInt()
        c.drawRect(x - w * 0.2f, y, x + w, y + h * 0.5f, dot)
    }

    /** Varlıkların altı: yerdeki yapraklar, kardaki ayak izleri, suya düşen damla halkaları */
    fun drawGround(c: Painter) {
        if (snow > 0.5f) for (i in 0 until PRINTS) {
            val age = time - printT[i]
            if (age !in 0f..24f) continue
            val x = wx(printX[i]); val y = wy(printY[i])
            dot.color = 0xFF4A6078.toInt(); dot.alpha = (92 * min(1f, (24f - age) / 6f)).toInt()
            c.drawOval(x - 5f * scale, y - 3f * scale, x + 5f * scale, y + 3f * scale, dot)
        }
        for (f in leaves) if (f.rest) leaf(c, f)
        if (sky[9] > 0.05f && snow < 0.6f && lakeInView() != null) {
            ring.strokeWidth = 1.2f * scale
            for (i in 0 until 26) {
                val turn = time * 1.4f + i * 0.37f; val k = turn - floor(turn); val n = floor(turn).toInt() * 31 + i
                val x = camX + (rand(n) - 0.5f) * sw / scale; val y = camY + (rand(n + 977) - 0.5f) * sh / scale
                if (depth(x, y) < 14f) continue
                ring.color = 0xFFD8ECFF.toInt(); ring.alpha = (120 * (1f - k) * sky[9]).toInt()
                val rx = (3f + 13f * k) * scale
                c.drawOval(wx(x) - rx, wy(y) - rx * 0.5f, wx(x) + rx, wy(y) + rx * 0.5f, ring)
            }
        }
    }
    private val ring = Ink(line = true)

    // ------------------------------------------------------------------ hava
    private fun rand(n: Int): Float { var h = n * 0x9E3779B1.toInt(); h = (h xor (h ushr 15)) * 0x2C1B3C6D; h = (h xor (h ushr 12)) * 0x297A2D39; return ((h xor (h ushr 15)) and 0xFFFF) / 65536f }
    private fun wrap(v: Float, size: Float): Float { val m = v % size; return if (m < 0) m + size else m }

    /**
     * Varlıkların üstü, ışık katmanının altı: yapraklar, kar, yağmur, kum, polen. Yağış durumsuzdur: her tanenin yeri zamandan bulunur,
     * kamera yürürken dünyaya bağlı kalır ve ekranın öbür ucundan girer.
     */
    fun drawAir(c: Painter) {
        seen = trees
        for (f in leaves) if (!f.rest) leaf(c, f)
        val s = Settings.current
        if (!s.particles) return
        val k = strength; val q = s.fxScale.coerceIn(0.35f, 1.6f)
        val w = sw + 80f; val h = sh + 80f; val d = scale
        fun x(i: Int, speed: Float) = wrap(rand(i) * w + time * speed - camX * scale, w) - 40f
        fun y(i: Int, speed: Float) = wrap(rand(i + 5000) * h + time * speed - camY * scale, h) - 40f
        when (weather) {
            RAIN, STORM -> {
                val n = ((if (weather == STORM) 120 else 80) * q * k).toInt(); val lean = (30f + wind * 190f) * d
                dot.strokeWidth = 1.3f * d; dot.color = 0xFFBFD8F0.toInt(); dot.alpha = 110; dot.line = true
                for (i in 0 until n) { val a = x(i, lean * 2.2f); val b = y(i, (900f + rand(i + 99) * 260f) * d); c.drawLine(a, b, a + lean * 0.055f, b + 24f * d, dot) }
                dot.line = false
            }
            SNOW, BLIZZARD -> {
                val n = ((if (weather == BLIZZARD) 170 else 90) * q * k).toInt(); val blow = wind * (if (weather == BLIZZARD) 520f else 110f) * d
                dot.color = -1
                for (i in 0 until n) {
                    val z = 0.6f + rand(i + 300) * 0.9f; val r = 1.5f * z * d
                    val a = x(i, blow * z) + sin(time * 1.3f + i) * 9f * d; val b = y(i, (58f + blow / d * 0.25f) * z * d)
                    dot.alpha = (225 * min(1f, z)).toInt()
                    c.drawRect(a - r, b - r, a + r, b + r, dot)
                }
            }
            SANDSTORM -> {
                val n = (110 * q * k).toInt()
                dot.color = 0xFFE8C48A.toInt()
                for (i in 0 until n) { val z = 0.5f + rand(i + 300); dot.alpha = (120 * z).toInt().coerceAtMost(200); val a = x(i, 780f * z * d); val b = y(i, 60f * d); c.drawRect(a, b, a + 12f * z * d, b + 1.6f * d, dot) }
            }
            else -> if (season == SPRING && sun > 0.5f) {
                dot.color = 0xFFFFF2B8.toInt()
                for (i in 0 until (22 * q).toInt()) { dot.alpha = (110 + 90 * sin(time * 1.1f + i)).toInt(); val a = x(i, 14f * d) + sin(time * 0.6f + i) * 16f * d; val b = y(i, -7f * d); c.drawRect(a, b, a + 2f * d, b + 2f * d, dot) }
            }
        }
        // yaz ve ilkbahar gecesi ateş böcekleri
        if (sun < 0.4f && snow <= 0f && (season == SUMMER || season == SPRING) && weather <= CLOUDY) for (i in 0 until (16 * q).toInt()) {
            val blink = sin(time * 1.6f + i * 2.4f)
            if (blink < 0f) continue
            val a = x(i, 0f) + sin(time * 0.5f + i * 1.7f) * 46f * d; val b = y(i, 0f) + cos(time * 0.37f + i) * 30f * d
            dot.color = 0xFFE6FF7A.toInt(); dot.alpha = (255 * blink).toInt()
            c.drawRect(a - 1.6f * d, b - 1.6f * d, a + 1.6f * d, b + 1.6f * d, dot)
            if (glows < glowX.size) { glowX[glows] = a; glowY[glows] = b; glowK[glows] = blink * 0.8f; glows++ }
        }
    }
    private val glowX = FloatArray(32); private val glowY = FloatArray(32); private val glowK = FloatArray(32); private var glows = 0

    // ------------------------------------------------------------------ ışık
    /** Işık katmanının tabanı: günün, ayın ve havanın rengi */
    fun base(): Int {
        // Rahatlık > Gece Aydınlığı karanlığı kaldırır, gündüzün rengine dokunmaz
        val lift = Settings.current.nightLight * 0.6f
        fun v(i: Int) = ((mood?.get(i - 10) ?: (sky[i] + max(0f, 0.8f - sky[i]) * lift)) * 255f).toInt().coerceIn(0, 255)
        return 0xFF000000.toInt() or (v(10) shl 16) or (v(11) shl 8) or v(12)
    }
    /** oyun içi sahnenin kendi ışığı (kırmızı, yeşil, mavi); yoksa günün ışığı */
    var mood: FloatArray? = null
    val bright get() = mood == null && min(sky[10], min(sky[11], sky[12])) > 0.97f
    /** Gece ışıklarının gücü: gündüz sıfır */
    val night get() = mood?.let { 1f - (it[0] + it[1] + it[2]) / 3f } ?: ((1f - light) * 1.35f).coerceIn(0f, 1f)

    /** Işık katmanına: ayın suya vuran parlaklığı ve ateş böcekleri. [glow]: ekran yeri, yarıçap, renk, güç */
    fun lights(glow: (Float, Float, Float, Int, Float) -> Unit) {
        if (moon > 0.05f && lakeInView() != null) {
            glow(wx(moonX), wy(moonY), 150f * scale, 0xFFDDE8FF.toInt(), 0.85f * moon)
            glow(wx(moonX), wy(moonY + 150f), 120f * scale, 0xFFB8CCFF.toInt(), 0.45f * moon)
        }
        for (i in 0 until glows) glow(glowX[i], glowY[i], 46f * scale, 0xFFC8FF60.toInt(), glowK[i])
        glows = 0
    }

    private var strike = 9f
    /** Işık katmanının üstü: sis, tipi, kum örtüsü. Fırtınada şimşek çaktığında `true` döner. */
    fun drawVeil(c: Painter, dt: Float): Boolean {
        val k = strength
        val x = camX / 900f; val y = camY / 900f; val t = time
        when (weather) {
            FOG -> c.mist(fade(if (sun > 0.5f) 0xFFDCE6EA.toInt() else 0xFF7C90AC.toInt(), 0.62f * k), 0.55f, x + t * 0.008f, y, x * 2.1f - t * 0.012f, y * 2.1f)
            BLIZZARD -> c.mist(fade(0xFFE6EEF8.toInt(), 0.5f * k * (0.45f + 0.55f * light)), 0.7f, x - t * 0.16f, y - t * 0.05f, x * 2.1f - t * 0.3f, y * 2.1f)
            SANDSTORM -> c.mist(fade(0xFFD9A663.toInt(), 0.55f * k * (0.45f + 0.55f * light)), 0.7f, x - t * 0.14f, y, x * 2.1f - t * 0.24f, y * 2.1f)
        }
        if (weather != STORM || k < 0.4f) return false
        strike -= dt
        if (strike > 0f) return false
        strike = 7f + Math.random().toFloat() * 14f
        return true
    }
    private fun fade(color: Int, a: Float) = (color and 0xFFFFFF) or ((255 * a).toInt().coerceIn(0, 255) shl 24)

    /** Göstergedeki kısa yazı: saat ve hava */
    fun clock(): String { val m = (hour * 60).toInt(); return "%02d:%02d".format(java.util.Locale.ROOT, m / 60 % 24, m % 60) }
    fun label(): String = I18n.t(SEASONS[season]) + " · " + I18n.t(WEATHERS[weather])

    /** Bölge haritasındaki ağaçların ortalama mevsim tonu */
    private fun tone(): android.graphics.ColorFilter {
        val m = FloatArray(20); m[18] = 1f
        val luma = floatArrayOf(0.299f, 0.587f, 0.114f)
        for (i in 0..2) {
            val t = (sky[13 + i] + sky[16 + i]) * 1.05f * sky[19]
            for (j in 0..2) m[i * 5 + j] = (luma[j] * t + (if (i == j) 1f - sky[19] else 0f)) * (1f - snow * 0.55f)
            m[i * 5 + 4] = snow * (118f + i * 8f)
        }
        return android.graphics.ColorMatrixColorFilter(m)
    }

    companion object {
        @Volatile var mapTone: android.graphics.ColorFilter? = null; private set
        const val SPRING = 0; const val SUMMER = 1; const val AUTUMN = 2; const val WINTER = 3
        const val CLEAR = 0; const val CLOUDY = 1; const val RAIN = 2; const val STORM = 3; const val FOG = 4; const val SNOW = 5; const val BLIZZARD = 6; const val SANDSTORM = 7
        val SEASONS = arrayOf("İlkbahar", "Yaz", "Sonbahar", "Kış")
        val WEATHERS = arrayOf("Berrak", "Bulutlu", "Yağmurlu", "Fırtına", "Sisli", "Karlı", "Tipi", "Kum Fırtınası")
        private const val DEPTH_W = 256
        private const val DEPTH_H = 176
        private const val PRINTS = 48
        private val AUTUMN_COLORS = intArrayOf(0xFFB03A1E.toInt(), 0xFFD0561E.toInt(), 0xFFE07A22.toInt(), 0xFFE8A030.toInt(), 0xFFF0C444.toInt())
    }
}

/**
 * Doğanın sesleri: yağmur, rüzgâr, gece böcekleri, göl. Dosya yoktur; birkaç saniyelik döngüler bir kez hesaplanır, sonra telefonun ses
 * birimi kendi kendine döndürür (oynarken işlemci harcamaz). Ses düzeyi "Ortam Sesleri" ayarına uyar.
 */
object Ambience {
    private const val RATE = 22_050
    private const val COUNT = 4
    private val tracks = arrayOfNulls<android.media.AudioTrack>(COUNT)
    private val now = FloatArray(COUNT)
    private var started = false

    /** Hedef düzeyler (0-1); her çağrıda yumuşakça yaklaşılır */
    fun set(rain: Float, wind: Float, night: Float, lake: Float) {
        val s = Settings.current; val all = s.master * s.ambient
        if (!started) { started = true; Thread(::make, "zenvex-ambience").start() }
        for (i in 0 until COUNT) {
            val t = synchronized(tracks) { tracks[i] } ?: continue
            val want = all * when (i) { 0 -> rain * 0.75f; 1 -> wind * 0.6f; 2 -> night * 0.32f; else -> lake * 0.5f }
            val v = now[i] + (want - now[i]) * 0.12f
            if (abs(v - now[i]) < 0.0008f && v > 0.004f) continue
            now[i] = v
            quiet {
                if (v > 0.004f) { t.setVolume(v); if (t.playState != android.media.AudioTrack.PLAYSTATE_PLAYING) t.play() }
                else if (t.playState == android.media.AudioTrack.PLAYSTATE_PLAYING) t.pause()
            }
        }
    }

    /** Oyun ekranı kapandı ya da arka plana gitti */
    fun stop() { for (i in 0 until COUNT) { now[i] = 0f; synchronized(tracks) { tracks[i] }?.let { t -> quiet { t.pause() } } } }

    private fun make() {
        for (i in 0 until COUNT) quiet {
            val pcm = sound(i)
            val t = android.media.AudioTrack.Builder()
                .setAudioAttributes(android.media.AudioAttributes.Builder().setUsage(android.media.AudioAttributes.USAGE_GAME).setContentType(android.media.AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
                .setAudioFormat(android.media.AudioFormat.Builder().setSampleRate(RATE).setEncoding(android.media.AudioFormat.ENCODING_PCM_16BIT).setChannelMask(android.media.AudioFormat.CHANNEL_OUT_MONO).build())
                .setTransferMode(android.media.AudioTrack.MODE_STATIC).setBufferSizeInBytes(pcm.size * 2).build()
            t.write(pcm, 0, pcm.size); t.setLoopPoints(0, pcm.size, -1); t.setVolume(0f)
            synchronized(tracks) { tracks[i] = t }
        }
    }

    private fun sound(kind: Int): ShortArray {
        val n = RATE * 6; val blend = RATE / 2
        val raw = FloatArray(n + blend); val r = java.util.Random(kind + 41L)
        var low = 0f; var high = 0f; var slow = 0f
        val turn = 2f * Math.PI.toFloat() / n
        for (i in raw.indices) {
            val w = r.nextFloat() * 2f - 1f
            raw[i] = when (kind) {
                // yağmur: ince hışırtı, arada iri damla
                0 -> { low += (w - low) * 0.55f; high += (low - high) * 0.12f; if (r.nextInt(900) == 0) slow = 0.7f; slow *= 0.985f; (low - high) * 0.55f + slow * w * 0.5f }
                // rüzgâr: boğuk uğultu, dalga dalga
                1 -> { low += (w - low) * 0.035f; high += (low - high) * 0.004f; (low - high) * 3.4f * (0.62f + 0.25f * sin(i * turn) + 0.13f * sin(i * turn * 3f + 1f)) }
                // gece: iki ayrı cırcır böceği
                2 -> {
                    val t = i.toFloat() / RATE
                    fun chirp(period: Float, start: Float, pitch: Float): Float {
                        val u = (t + start) % period
                        if (u > 0.42f) return 0f
                        val pulse = sin(u * 2f * Math.PI.toFloat() * 26f); val edge = min(1f, min(u, 0.42f - u) * 25f)
                        return sin(t * pitch * 2f * Math.PI.toFloat()) * max(0f, pulse) * edge
                    }
                    chirp(1.5f, 0f, 4150f) * 0.5f + chirp(2f, 0.8f, 3620f) * 0.35f
                }
                // göl: kıyıya vuran küçük dalgalar
                else -> { low += (w - low) * 0.11f; high += (low - high) * 0.02f; val k = max(0f, sin(i * turn * 3f)); val m = max(0f, sin(i * turn * 5f + 2f)); (low - high) * 1.5f * (0.12f + k * k * 0.6f + m * m * m * 0.4f) }
            }
        }
        // döngünün sonu başıyla karışır, ek yeri duyulmaz
        return ShortArray(n) { i -> val v = if (i < blend) { val k = i.toFloat() / blend; raw[i] * k + raw[n + i] * (1f - k) } else raw[i]; (v.coerceIn(-1f, 1f) * 30_000f).toInt().toShort() }
    }
}
