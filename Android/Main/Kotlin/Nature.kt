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
            Ambience.set(rain, max(0f, wind - 0.25f) * 1.3f, if (snow <= 0f && rain < 0.2f && season != WINTER) 1f - sun else 0f, if (snow > 0.6f) 0f else shore.coerceIn(0f, 1f),
                if (snow > 0.6f) 0f else (1f - hypot(camX - fallX, camY - fallY) / 1500f).coerceIn(0f, 1f))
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
        // (ormanın gölü ile nehri aynı köşeyi kullanır: parçaların deseni birleşir)
        val corner = if (lake != null && lakes!!.indexOf(lake) >= POOLS) lakes!![0] else lake
        val bx = floor((corner?.x0 ?: camX) * unit); val by = floor((corner?.y0 ?: camY) * unit)
        val n = numbers
        n[0] = unit / scale; n[1] = (camX - sw / 2f / scale) * unit - bx; n[2] = (camY - sh / 2f / scale) * unit - by
        n[3] = time % 3000f; n[4] = if (snow > 0.6f) 1f else 0f; n[5] = 0.55f * sun * (1f - strength * (if (weather == CLEAR) 0f else 0.8f)); n[6] = 0f
        for (i in 0..5) n[7 + i] = sky[13 + i]
        put(13, 1.62f, 1.04f, 1.32f)                                                    // çiçek
        val g = sky[8]; val u = sun
        fun mix(a: Float, b: Float, k: Float) = a + (b - a) * k
        put(16, mix(0.20f, 0.33f, u) + 0.12f * g, mix(0.36f, 0.56f, u) - 0.06f * g, mix(0.42f, 0.55f, u) - 0.08f * g)   // sığ
        put(19, mix(0.05f, 0.09f, u) + 0.05f * g, mix(0.13f, 0.25f, u) - 0.04f * g, mix(0.21f, 0.33f, u) - 0.02f * g)   // derin
        put(22, mix(0.35f, 0.55f, u) + 0.45f * g, mix(0.45f, 0.75f, u) - 0.15f * g, mix(0.65f, 0.85f, u) - 0.35f * g)   // gökyüzü
        if (lake != null) {
            // ay çok uzaktadır: kamera yürürken neredeyse seninle gelir ama gölün içinde kalır
            moonX = lake.cx + (camX - lake.cx) * 0.7f; moonY = lake.cy + (camY - lake.cy) * 0.7f
            n[25] = moonX * unit - bx; n[26] = moonY * unit - by
        }
        n[27] = 0.075f; n[28] = moon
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
            return if (i !in 0 until DEPTH_W || j !in 0 until DEPTH_H) 0f else (depth[j * DEPTH_W + i] shr 16 and 255) / 1.5f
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
        shown.clear()
        for (l in all) if (l.x1 > camX - hw && l.x0 < camX + hw && l.y1 > camY - hh && l.y0 < camY + hh) shown += l
        return shown.firstOrNull()
    }
    /** görünen sular: önce göl, sonra akarsuyun parçaları */
    private val shown = ArrayList<Lake>()

    /** Görünen gölün sırası (nehirde ormanın gölü); yoksa -1 */
    fun lakeIndex(): Int = lakeInView()?.let { l -> lakes?.indexOf(l)?.let { if (it >= POOLS) 0 else it } } ?: -1

    /** Suyun kıyıdan uzaklığı; karada 0 */
    fun depth(x: Float, y: Float): Float = lakes?.maxOfOrNull { it.at(x, y) } ?: 0f

    /** Görünen göl var ve su açık mı: aynası çizilir */
    fun reflects(): Boolean = lakeInView() != null && snow <= 0.6f

    /** Zeminden önce: göl yüzeyi. Zemin parçalarında su yeri saydamdır, kıyı bunun üstüne oturur. */
    fun drawWater(c: Painter): Boolean {
        lakeInView() ?: return false
        if (owner !== c) { owner = c; lakes?.forEach { it.texture = null } }
        for (l in shown) {
            val t = l.texture ?: c.load(Bitmap.createBitmap(l.depth, DEPTH_W, DEPTH_H, Bitmap.Config.ARGB_8888)).also { l.texture = it }
            c.water(t, wx(l.x0), wy(l.y0), wx(l.x1), wy(l.y1))
        }
        return true
    }

    private val mirror = Ink(smooth = false)
    private val mirrorPlant = FloatArray(4)

    /** Kıyıdaki görselin aksi aynaya ters çizilir; dalgayla kırılması göl gölgelendiricisindedir */
    fun reflect(c: Painter, page: Texture, sp: Sprite, x: Float, y: Float, plant: FloatArray?, flip: Boolean = false) {
        if (snow > 0.6f) return
        val k = sp.k * scale; val tall = sp.ay * 0.8f
        // yakınında su yoksa çizilmez
        if (depth(x, y + 40f) <= 0f && depth(x, y + 110f) <= 0f && depth(x, y + 190f) <= 0f) return
        mirror.plant = plant?.let { it.copyInto(mirrorPlant) }
        val l = wx(x) - sp.ax * k; val sy = wy(y); val s = sp.src; val r = l + sp.w * k
        c.draw(page, s.left.toFloat(), s.top.toFloat(), s.right.toFloat(), s.top + sp.ay, if (flip) r else l, sy + tall * k, if (flip) l else r, sy, mirror)
    }

    // ------------------------------------------------------------------ ağaçlar
    private var trees = 0
    private val treeX = FloatArray(48); private val treeY = FloatArray(48); private val treeH = FloatArray(48); private val treeHue = FloatArray(48)
    private val plant = FloatArray(4)
    /** Mevsim boyası gerekiyor mu (yazın görseller olduğu gibi çizilir) */
    val painted get() = sky[19] > 0f || snow > 0f

    /** Sabit nesnenin mevsim boyası; [green] yeşilinin ne kadarı değişir, [cover] kar tutar mı; [solid] çadır, kaya, araç gibi katı eşyada kar yalnız üste yığılır */
    fun plant(green: Float, cover: Float, phase: Float, blooms: Boolean, solid: Boolean): FloatArray {
        val hue = phase * 0.6180339f + phase * phase * 0.137f
        plant[0] = green * sky[19]; plant[1] = cover * snow + if (solid && cover * snow > 0f) 2f else 0f; plant[2] = hue - floor(hue)
        plant[3] = if (blooms && season == SPRING && plant[2] > 0.55f) 1f - sky[22] else 0f
        return plant
    }

    /** Ağacın bugünkü mevsimi: mevsim dönerken ağaçlar birer birer değişir */
    fun turn(phase: Float): Int { val hue = phase * 0.6180339f + phase * phase * 0.137f; return if (hue - floor(hue) < sky[22]) (season + 1) % 4 else season }

    /** Görünen yapraklı ağaç: yapraklar buradan kopar */
    fun tree(x: Float, y: Float, height: Float, hue: Float) {
        if (trees >= treeX.size) return
        treeX[trees] = x; treeY[trees] = y; treeH[trees] = height; treeHue[trees] = hue; trees++
    }

    // ------------------------------------------------------------------ büyük şelale
    private var fallX = -1e6f; private var fallY = -1e6f
    /** Şelaleye yaklaşan oyuncuda kamera şelaleye doğru açılır: 0 uzakta, 0,9 dibinde */
    fun gaze(x: Float, y: Float): Float {
        val near = (1f - hypot(x - fallX, y - fallY) / 1000f).coerceIn(0f, 1f)
        return near * near * (3f - 2f * near) * 0.9f
    }
    val sightX get() = fallX
    val sightY get() = fallY - 250f

    internal val swarm = Swarm()
    private val corners = FloatArray(8)

    /** Canlı alev: tabanı ([x], [y]), eni [wide] (dünya pikseli); kıvılcımı ve dumanı rüzgârla savrulur */
    fun blaze(c: Painter, x: Float, y: Float, wide: Float) {
        val h = wide * 1.28f; val l = wx(x - wide / 2); val r = wx(x + wide / 2); val t = wy(y - h); val b = wy(y)
        if (r < -80 || l > sw + 80 || b < -80 || t > sh + 80) return
        corners[0] = l; corners[1] = t; corners[2] = r; corners[3] = t; corners[4] = r; corners[5] = b; corners[6] = l; corners[7] = b
        c.fall(corners, wide, h, (x * 0.013f + y * 0.007f) % 7f, 3f, 0.96f)
        if (!Settings.current.particles) return
        val q = Settings.current.fxScale.coerceIn(0.4f, 1.4f)
        // küçük ateşin dumanı da ince olur
        val puff = (wide / 110f).coerceIn(0.35f, 1.1f)
        c.save(); c.translate(wx(x), wy(y)); c.scale(scale, scale)
        c.swarm(swarm.at(0f, -h * 0.4f, wide * 0.5f, h * 0.3f).burst(20f, -90f, -20f, 8f + wind * 26f, 1.9f, 14f).size(1.4f, 0.5f).color(0xFFB840, 0xFF400D, 1f).of((wide * 0.16f * q).toInt(), time % 3000f, add = true))
        c.swarm(swarm.at(0f, -h * 0.8f, wide * 0.4f, h * 0.2f).burst(26f, -60f, -6f, 14f + wind * 30f, 3.8f, 8f).size(16f * puff, 60f * puff).color(0x292121, 0x1A1A1F, 0.30f * puff).of((9 * q).toInt(), time % 3000f, soft = true))
        c.restore()
    }

    /** Kayalığın ([sp], ayağı [x], [y]) üstünden üç basamakta dökülen su, havuz, serpinti, buhar ve güneşte gökkuşağı; kışın donar */
    fun cascade(c: Painter, sp: Sprite, x: Float, y: Float) {
        val k = sp.k; val left = x - sp.ax * k; val top = y - sp.ay * k
        fallX = x; fallY = top + 560f * k
        for ((i, s) in STREAM.withIndex()) {
            for (j in 0..3) { corners[j * 2] = wx(left + s[j * 2] * k); corners[j * 2 + 1] = wy(top + s[j * 2 + 1] * k) }
            c.fall(corners, (s[2] - s[0] + s[4] - s[6]) * 0.5f * k, (s[7] - s[1]) * k, i.toFloat(), s[8], s[9])
        }
        if (snow > 0.6f || !Settings.current.particles) return
        val q = Settings.current.fxScale.coerceIn(0.4f, 1.4f); val lit = 0.55f + 0.45f * light
        c.save(); c.translate(wx(left), wy(top)); c.scale(k * scale, k * scale)
        // damlalar basamağa vurup sıçrar, buhar dipten yükselip rüzgârla dağılır
        for (s in SPLASH) c.swarm(swarm.at(s[0], s[1], s[2], 9f).burst(30f, -52f * s[4], 210f, wind * 14f, 0.7f).size(1.5f, 1.2f).color(0xF2FAFF, 0xE4F2FF, 0.95f).of((s[3] * q).toInt(), time % 3000f))
        for (s in SPLASH) c.swarm(swarm.at(s[0], s[1] - 6f, s[2] * 1.35f, 16f).burst(20f, -16f, -4f, 5f + wind * 34f, 5f, 4f).size(18f, 66f * s[4]).color(0xE4F2F8, 0xCFE2EA, 0.40f * lit).of((22 * s[4] * q).toInt(), time % 3000f, soft = true))
        c.restore()
        // gölün yüzeyine yayılan halkalar
        ring.strokeWidth = 2f * scale; ring.color = 0xFFEAF6FF.toInt()
        val mx = left + 322f * k; val my = top + 676f * k
        for (i in 0..3) {
            val u = (time * 0.42f + i * 0.25f) % 1f
            ring.alpha = (120 * (1f - u)).toInt()
            val rx = (24f + 120f * u) * scale; val ry = (7f + 34f * u) * scale
            c.drawOval(wx(mx) - rx, wy(my) - ry, wx(mx) + rx, wy(my) + ry, ring)
        }
        rainbow(c, left + 330f * k, top + 610f * k)
    }

    /** Buharın içinde tam yarım çember: kırmızı dışta, mor içte, uçlara doğru söner */
    private fun rainbow(c: Painter, x: Float, y: Float) {
        val power = sun * (if (weather <= CLOUDY) 1f else 0f) * (0.75f + 0.25f * sin(time * 0.23f))
        if (power < 0.1f) return
        val r = 236f * scale
        bow.gradient = bowTones.at(wx(x), wy(y), r)
        for (i in 0 until BOW_PARTS) {
            val mid = (i + 0.5f) / BOW_PARTS
            bow.alpha = (118 * power * sin(mid * 3.1416f)).toInt()
            c.drawArc(wx(x) - r, wy(y) - r, wx(x) + r, wy(y) + r, 180f + 180f * i / BOW_PARTS, 180f / BOW_PARTS, true, bow)
        }
    }
    private val bow = Ink(add = true).apply { color = -1 }
    private val bowTones = Gradient(true, intArrayOf(0, 0x00A070FF, 0xFF7C6CFF.toInt(), 0xFF46C8F0.toInt(), 0xFF6EE07A.toInt(), 0xFFF6E25A.toInt(), 0xFFFF6A4A.toInt(), 0x00FF4A3A),
        floatArrayOf(0f, 0.80f, 0.845f, 0.875f, 0.905f, 0.935f, 0.965f, 1f))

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
        // yağış ekran kartında uçar: dünyaya bağlı kalması için kameranın kayması verilir
        val gx = -(camX * d / w).let { it - floor(it) }; val gy = -(camY * d / h).let { it - floor(it) }
        fun sky(count: Int) { c.swarm(swarm.of((count * q * k).toInt().coerceAtMost(1000), time % 3000f)) }
        when (weather) {
            RAIN, STORM -> {
                val lean = (60f + wind * 420f) * d
                swarm.at(sw / 2f, sh / 2f, w, h).fall(lean, 1150f * d, gx, gy, 0f, 13f).size(0.9f * d, 1.3f * d).color(0xC6DCF0, 0xC6DCF0, 0.42f); sky(if (weather == STORM) 420 else 280)
            }
            SNOW, BLIZZARD -> {
                val blow = wind * (if (weather == BLIZZARD) 520f else 110f) * d
                swarm.at(sw / 2f, sh / 2f, w, h).fall(blow, 62f * d + blow * 0.22f, gx, gy, 9f * d, 0f).size(1.0f * d, 2.3f * d).color(0xFFFFFF, 0xFFFFFF, 0.88f); sky(if (weather == BLIZZARD) 620 else 320)
            }
            SANDSTORM -> { swarm.at(sw / 2f, sh / 2f, w, h).fall(820f * d, 60f * d, gx, gy, 0f, 6f).size(0.9f * d, 1.6f * d).color(0xE8C48A, 0xE8C48A, 0.5f); sky(420) }
            else -> if (season == SPRING && sun > 0.5f) {
                swarm.at(sw / 2f, sh / 2f, w, h).fall(14f * d, -7f * d, gx, gy, 16f * d, 0f).size(0.9f * d, 1.5f * d).color(0xFFF2B8, 0xFFF2B8, 0.6f); sky(60)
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
    // ------------------------------------------------------------------ son geçişin sayıları
    /** Işığın geldiği yön (sağ, yukarı) ve yere düşen gölgenin yönü ile boyu: güneş gün boyunca soldan sağa geçer, gece ay ters yandadır */
    var sunX = -0.55f; private set
    private var sunY = 0.83f
    val shadeX get() = -sunX * (1.25f - 0.45f * sunY)
    val shadeY get() = 0.20f + 0.16f * sunY
    /** Gölgenin koyuluğu: açık havada tam, kapalı havada ve ışıksız gecede silik */
    val shade get() = mood?.let { 0.4f } ?: ((0.42f * sun + 0.26f * moon) * (1f - 0.7f * (if (weather == CLEAR) 0f else strength)) + 0.10f)
    private val finish = FloatArray(34)

    /** Son geçiş ([Painter.compose]): güneş ve göğün rengi, parıltı, huzme, sisin ışığı, renk ayarı. [rush]: hız izi (ekran oranı) */
    fun look(rushX: Float, rushY: Float): FloatArray {
        val s = Settings.current; val f = finish; val u = if (mood == null) sun else 0.2f; val g = sky[8]
        // sahneler oyundan bir kademe yukarıda çizilir
        val film = mood != null
        fun mix(a: Float, b: Float, k: Float) = a + (b - a) * k
        val turn = if (hour in 5f..21f) (hour - 13f) / 8f else 0.45f
        sunX = (turn * 1.05f - 0.18f).coerceIn(-0.86f, 0.86f); sunY = kotlin.math.sqrt(1f - sunX * sunX)
        f[0] = sunX; f[1] = sunY; f[2] = mix(0.15f, 0.40f, u) * (1f - 0.55f * (if (weather == CLEAR) 0f else strength)); f[3] = mix(1f, 0.25f, u)
        f[4] = mix(0.94f, 1.02f, u) + 0.06f * g; f[5] = mix(1f, 1.03f, u); f[6] = mix(1.12f, 1.04f, u); f[7] = 0.10f + 0.75f * sky[9] + 0.25f * snow
        f[8] = mix(1f, 0.99f, u); f[9] = mix(0.97f, 0.95f, u); f[10] = mix(0.95f, 0.88f, u); f[11] = 0f
        val calm = if (s.reduceFlash) 0.5f else 1f
        f[12] = if (s.fx >= 1 || film) mix(0.72f, 0.42f, u) * calm else 0f
        // huzme: ormanda ve bataklıkta sabah, akşam ve sisten sonra belirgin
        f[13] = if (s.fx >= 2 && mood == null && rays) (0.10f + 0.20f * g) * u * (if (weather == CLEAR || weather == FOG) 1f else 1f - strength) else 0f
        f[14] = if (weather == FOG) 0.5f * strength else 0.12f
        f[15] = if (film) 0.38f else 0.20f + 0.10f * (1f - u)
        f[16] = rushX; f[17] = rushY; f[18] = 1.05f; f[19] = sw.toFloat() / sh
        f[20] = mix(0.88f, 0.95f, u) + 0.05f * g; f[21] = mix(0.94f, 0.985f, u); f[22] = mix(1.09f, 1.05f, u) - 0.04f * g; f[23] = time % 3000f
        f[24] = 1.03f + 0.04f * g; f[25] = 1.01f; f[26] = mix(0.98f, 0.95f, u) - 0.05f * g; f[27] = (camX * 0.0009f + camY * 0.0004f) % 64f
        f[28] = 1f; f[29] = 0.80f
        return f
    }
    /** ağaçların arasından ışık süzülen bölge */
    var rays = false

    /** oyun içi sahnenin kendi ışığı (kırmızı, yeşil, mavi); yoksa günün ışığı */
    var mood: FloatArray? = null
    /** Gece ışıklarının gücü: gündüz sıfır */
    val night get() = mood?.let { 1f - (it[0] + it[1] + it[2]) / 3f } ?: ((1f - light) * 1.35f).coerceIn(0f, 1f)

    /** Işık katmanına: ayın suya vuran parlaklığı ve ateş böcekleri. [glow]: ekran yeri, yarıçap, renk, güç */
    fun lights(glow: (Float, Float, Float, Int, Float) -> Unit) {
        if (moon > 0.05f && lakeInView() != null) {
            // buz ayı dağıtır: su üstündeki parlak yuvarlak yerine geniş ve soluk bir ışık
            if (snow > 0.6f) glow(wx(moonX), wy(moonY + 60f), 420f * scale, 0xFF9FB8E8.toInt(), 0.08f * moon)
            else {
                glow(wx(moonX), wy(moonY), 150f * scale, 0xFFDDE8FF.toInt(), 0.85f * moon)
                glow(wx(moonX), wy(moonY + 150f), 120f * scale, 0xFFB8CCFF.toInt(), 0.45f * moon)
            }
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
            FOG -> c.mist(fade(if (sun > 0.5f) 0xFFDCE6EA.toInt() else 0xFF7C90AC.toInt(), 0.46f * k), 0.55f, x + t * 0.008f, y, x * 2.1f - t * 0.012f, y * 2.1f)
            BLIZZARD -> c.mist(fade(0xFFE6EEF8.toInt(), 0.32f * k * (0.45f + 0.55f * light)), 0.7f, x - t * 0.16f, y - t * 0.05f, x * 2.1f - t * 0.3f, y * 2.1f)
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
    fun label(): String = I18n.t(SEASONS[if (sky[22] > 0.5f) (season + 1) % 4 else season]) + " · " + I18n.t(WEATHERS[weather])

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
        /** şelalenin suyu, kayalık çiziminin pikselinde: dört köşe, tür (0 perde, 1 akan, 2 havuz), saydamlık */
        private val STREAM = arrayOf(
            floatArrayOf(400f, 104f, 502f, 118f, 474f, 157f, 330f, 152f, 1f, 0.75f), floatArrayOf(322f, 151f, 474f, 156f, 462f, 274f, 306f, 278f, 0f, 1f),
            floatArrayOf(304f, 271f, 458f, 270f, 456f, 300f, 292f, 296f, 1f, 0.85f), floatArrayOf(288f, 291f, 456f, 298f, 452f, 404f, 268f, 412f, 0f, 1f),
            floatArrayOf(264f, 403f, 448f, 402f, 438f, 438f, 254f, 430f, 1f, 0.85f), floatArrayOf(252f, 423f, 434f, 438f, 424f, 556f, 238f, 554f, 0f, 1f),
            floatArrayOf(196f, 540f, 414f, 540f, 414f, 628f, 196f, 628f, 2f, 1f), floatArrayOf(306f, 622f, 340f, 622f, 346f, 676f, 300f, 676f, 0f, 0.9f),
        )
        /** suyun vurduğu yerler: orta, en, damla sayısı, güç */
        private val SPLASH = arrayOf(floatArrayOf(382f, 272f, 140f, 44f, 0.7f), floatArrayOf(360f, 404f, 165f, 52f, 0.85f), floatArrayOf(328f, 552f, 180f, 110f, 1.35f))
        private const val BOW_PARTS = 14
        /** göllerin sayısı; listede ötesi akarsu parçasıdır */
        private const val POOLS = 8
        private const val DEPTH_W = 256
        private const val DEPTH_H = 176
        private const val PRINTS = 48
        private val AUTUMN_COLORS = intArrayOf(0xFFB03A1E.toInt(), 0xFFD0561E.toInt(), 0xFFE07A22.toInt(), 0xFFE8A030.toInt(), 0xFFF0C444.toInt())
    }
}

/**
 * Doğanın sesleri: yağmur, rüzgâr, gece böcekleri, göl, şelale. Dosya yoktur; birkaç saniyelik döngüler bir kez hesaplanır, sonra telefonun ses
 * birimi kendi kendine döndürür (oynarken işlemci harcamaz). Ses düzeyi "Ortam Sesleri" ayarına uyar.
 */
object Ambience {
    private const val RATE = 22_050
    private const val COUNT = 5
    private val tracks = arrayOfNulls<android.media.AudioTrack>(COUNT)
    private val now = FloatArray(COUNT)
    private var started = false

    /** Hedef düzeyler (0-1); her çağrıda yumuşakça yaklaşılır */
    fun set(rain: Float, wind: Float, night: Float, lake: Float, fall: Float) {
        val s = Settings.current; val all = s.master * s.ambient
        if (!started) { started = true; Thread(::make, "zenvex-ambience").start() }
        for (i in 0 until COUNT) {
            val t = synchronized(tracks) { tracks[i] } ?: continue
            val want = all * when (i) { 0 -> rain * 0.75f; 1 -> wind * 0.6f; 2 -> night * 0.32f; 3 -> lake * 0.5f; else -> fall * fall * 0.7f }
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
                3 -> { low += (w - low) * 0.11f; high += (low - high) * 0.02f; val k = max(0f, sin(i * turn * 3f)); val m = max(0f, sin(i * turn * 5f + 2f)); (low - high) * 1.5f * (0.12f + k * k * 0.6f + m * m * m * 0.4f) }
                // şelale: derinden gelen gürleme, üstünde ince hışırtı
                else -> { low += (w - low) * 0.09f; high += (w - high) * 0.6f; slow += (low - slow) * 0.02f; (low - slow) * 1.5f + high * 0.16f + slow * 0.8f }
            }
        }
        // döngünün sonu başıyla karışır, ek yeri duyulmaz
        return ShortArray(n) { i -> val v = if (i < blend) { val k = i.toFloat() / blend; raw[i] * k + raw[n + i] * (1f - k) } else raw[i]; (v.coerceIn(-1f, 1f) * 30_000f).toInt().toShort() }
    }
}

/**
 * Harita süslerinin canı: kumaş dalgalanır, ot ve çiçek rüzgârda ve ayağının dibinde eğilir, fener ve kor titrer, tüten tüter,
 * çalı topağı yuvarlanır. Hangi süsün ne yaptığı aşağıdaki tabloda; yeni çizim gelince yalnız tablodaki yerler değişir.
 */
class Scenery(names: Array<String>) {
    /** [area]: çizimin içindeki kutu (0-1: sol, üst, sağ, alt); [spot]: ışığın ya da ateşin yeri ve boyu; [vent]: tüten bacanın yeri */
    private class Life(val move: Int, val amount: Float = 0f, val area: FloatArray? = null, val spot: FloatArray? = null, val tone: Int = 0, val vent: FloatArray? = null)
    private val life = Array(names.size) { TABLE[names[it]] }
    private val dot = Ink()

    /** Süsü canlı çizer; tabloda yoksa `false` (düz çizilir). Işıkları [lights] listesine ekler: yer, yarıçap, renk türü, güç */
    fun draw(c: Painter, atlas: Atlas, index: Int, sp: Sprite, x: Float, y: Float, sx: Float, sy: Float, scale: Float, ink: Ink, phase: Float, time: Float,
             nature: Nature, px: Float, py: Float, lights: ArrayList<FloatArray>): Boolean {
        val l = life[index] ?: return false
        val k = sp.k; val tall = sp.h * k
        val gust = sin(time * (1.3f + nature.wind) + x * 0.011f + phase * 5f) * 0.7f + sin(time * 3.1f + phase * 11f) * 0.3f
        val blow = (0.35f + nature.wind * 1.5f) * (if (Settings.current.wind) 1f else 0f)
        fun at(u: Float, v: Float, out: (Float, Float) -> Unit) = out(x + (sp.w * u - sp.ax) * k, y + (sp.h * v - sp.ay) * k)
        when (l.move) {
            BEND -> {
                // yanından geçerken ters yana yatar
                val near = 1f - hypot(x - px, (y - py) * 1.6f) / 52f
                val push = if (near > 0f) (if (x < px) -1f else 1f) * near * 0.55f else 0f
                atlas.draw(c, sp, sx, sy, scale, ink, lean = (gust * blow * l.amount + push * min(1f, l.amount * 9f)) * tall * scale)
            }
            CLOTH, BANNER -> cloth(c, atlas, sp, l, sx, sy, scale, ink, gust, blow, time, phase)
            ROLL -> {
                // rüzgârla yuvarlanan çalı: yolunun başında belirir, sonunda kaybolur
                val way = 420f; val turn = time * (26f + nature.wind * 120f) / way + phase; val u = turn - floor(turn)
                val hop = abs(sin(u * 24f)) * 9f; val fade = min(1f, min(u, 1f - u) * 7f)
                val ox = (u - 0.5f) * way * scale; val r = sp.w * k * 0.5f
                dot.color = 0xFF000000.toInt(); dot.alpha = (60 * fade).toInt()
                c.drawOval(sx + ox - r * scale * 0.8f, sy - r * scale * 0.22f, sx + ox + r * scale * 0.8f, sy + r * scale * 0.22f, dot)
                val a = ink.alpha; ink.alpha = (a * fade).toInt()
                c.save(); c.rotate(u * way / r * 57.3f, sx + ox, sy - (r + hop) * scale)
                atlas.draw(c, sp, sx + ox + (sp.ax - sp.w * 0.5f) * k * scale, sy - (r + hop) * scale + (sp.ay - sp.h * 0.5f) * k * scale, scale, ink)
                c.restore(); ink.alpha = a
            }
            else -> atlas.draw(c, sp, sx, sy, scale, ink)
        }
        val s = l.spot ?: return true
        val beat = when (l.move) {
            BLINK -> if ((time * 0.7f + phase) % 1f < 0.18f) 1f else 0f
            FLICKER -> { val n = sin(time * 13f + phase * 9f) * sin(time * 7.7f + phase); if (n > 0.55f || (time * 0.13f + phase) % 1f > 0.86f) 0.15f else 1f }
            else -> 0.82f + 0.18f * sin(time * (if (l.tone == FLAME) 6.5f else 1.4f) + phase * 7f)
        }
        at(s[0], s[1]) { lx, ly ->
            if (beat > 0.02f) lights += floatArrayOf(lx, ly, s[2], l.tone.toFloat(), beat)
            if (l.move == BLINK && beat > 0f) { dot.color = TONES[l.tone]; dot.alpha = 255; val r = 2f * scale; val bx = sx + (lx - x) * scale; val by = sy + (ly - y) * scale; c.drawRect(bx - r, by - r, bx + r, by + r, dot) }
            if (l.move == BEAM) for (i in 1..4) {
                // fenerin dönen ışığı: uzaklaştıkça genişleyen benekler
                val a = time * 0.7f; lights += floatArrayOf(lx + cos(a) * i * 190f, ly + 150f + sin(a) * i * 95f, 90f + i * 48f, l.tone.toFloat(), 0.75f - i * 0.12f)
            }
            if (!Settings.current.particles) return@at
            if (l.move == SMOKE || l.move == BURN) smoke(c, sx + (lx - x) * scale, sy + (ly - y) * scale, scale, phase, time, nature.wind)
            l.vent?.let { v -> smoke(c, sx + (sp.w * v[0] - sp.ax) * k * scale, sy + (sp.h * v[1] - sp.ay) * k * scale, scale, phase, time, nature.wind) }
            if (l.move == BURN || l.move == MOTES) for (i in 0..5) {
                val u = (time * (if (l.move == BURN) 0.75f else 0.16f) + i * 0.171f + phase) % 1f; val r = 1.4f * scale
                val wide = if (l.move == BURN) 22f else 240f
                val bx = sx + (lx - x + sin(i * 2.4f + time * 0.6f) * wide * 0.5f) * scale; val by = sy + (ly - y - (if (l.move == BURN) 46f else 190f) * (u - (if (l.move == BURN) 0f else 0.5f))) * scale
                dot.color = TONES[l.tone]; dot.alpha = (235 * sin(u * 3.1416f)).toInt()
                c.drawRect(bx - r, by - r, bx + r, by + r, dot)
            }
            if (l.move == BUBBLE) for (i in 0..3) {
                val u = (time * 0.6f + i * 0.25f + phase) % 1f; val r = (1.2f + 2.4f * u) * scale
                val bx = sx + (lx - x + (i - 1.5f) * 7f) * scale; val by = sy + (ly - y - 9f * u) * scale
                dot.color = TONES[l.tone]; dot.alpha = (210 * (1f - u)).toInt()
                c.drawCircle(bx, by, r, dot)
            }
        }
        return true
    }

    /** Bacadan ya da kordan yükselen, rüzgârla savrulup açılan duman */
    private fun smoke(c: Painter, sx: Float, sy: Float, scale: Float, phase: Float, time: Float, wind: Float) {
        for (i in 0..6) {
            val u = (time * 0.17f + i / 7f + phase) % 1f; val r = (2.5f + 8f * u) * scale
            val bx = sx + (sin(u * 5f + i) * 5f + u * u * 74f * (0.25f + wind)) * scale; val by = sy - 76f * u * scale
            dot.color = if (i % 2 == 0) 0xFF9A948C.toInt() else 0xFF837E78.toInt(); dot.alpha = (84 * (1f - u) * min(1f, u * 6f)).toInt()
            c.drawCircle(bx, by, r, dot)
        }
    }

    /** Kumaş kutusu dilim dilim salınır, kalan çizim yerinde durur */
    private fun cloth(c: Painter, atlas: Atlas, sp: Sprite, l: Life, sx: Float, sy: Float, scale: Float, ink: Ink, gust: Float, blow: Float, time: Float, phase: Float) {
        val page = atlas.page(sp, c) ?: return
        val k = sp.k * scale; val s = sp.src; val a = l.area ?: return
        val x0 = sx - sp.ax * k; val y0 = sy - sp.ay * k; val w = sp.w.toFloat(); val h = sp.h.toFloat()
        fun part(u0: Float, v0: Float, u1: Float, v1: Float, ox: Float = 0f, oy: Float = 0f) {
            val l0 = floor(u0); val t0 = floor(v0); val r0 = floor(u1); val b0 = floor(v1)
            if (r0 > l0 && b0 > t0) c.draw(page, s.left + l0, s.top + t0, s.left + r0, s.top + b0, x0 + l0 * k + ox, y0 + t0 * k + oy, x0 + r0 * k + ox, y0 + b0 * k + oy, ink)
        }
        val u0 = a[0] * w; val v0 = a[1] * h; val u1 = a[2] * w; val v1 = a[3] * h
        part(0f, 0f, w, v0); part(0f, v1, w, h); part(0f, v0, u0, v1); part(u1, v0, w, v1)
        val n = 12; val power = (0.6f + blow) * l.amount * k
        for (i in 0 until n) {
            val e = i / (n - 1f); val wave = sin(time * 4.2f - e * 5f + phase * 9f)
            // bayrak direğe, çamaşır iki direğe bağlıdır; sancak yukarıdan asılıdır
            if (l.move == BANNER) part(u0, v0 + (v1 - v0) * i / n, u1, v0 + (v1 - v0) * (i + 1) / n, ox = (wave * 0.6f + gust * 0.7f) * power * e)
            else part(u0 + (u1 - u0) * i / n, v0, u0 + (u1 - u0) * (i + 1) / n, v1, oy = wave * power * (if (l.tone == 1) sin(e * 3.1416f) else e))
        }
    }

    companion object {
        private const val STILL = 0; private const val BEND = 1; private const val CLOTH = 2; private const val BANNER = 3; private const val ROLL = 4
        private const val BLINK = 5; private const val FLICKER = 6; private const val BEAM = 7; private const val SMOKE = 8; private const val BURN = 9
        private const val MOTES = 10; private const val BUBBLE = 11
        const val LAMP = 1; const val FLAME = 2; private const val TEAL = 3; private const val RED = 4; private const val AMBER = 5; private const val GREEN = 6
        /** ışık türlerinin rengi (sıra yukarıdaki sayılar) */
        val TONES = intArrayOf(0, 0xFFFFE0A0.toInt(), 0xFFFFA040.toInt(), 0xFF5AE8D8.toInt(), 0xFFFF4A3A.toInt(), 0xFFFFB02A.toInt(), 0xFF9CE83A.toInt())
        private fun at(vararg v: Float) = v
        private val TABLE = HashMap<String, Life>().apply {
            for (n in listOf("flower_daisy", "flower_poppy", "flower_corn", "flower_butter", "flower_lavender", "d_bswamp_7", "d_forest_5")) put(n, Life(BEND, 0.11f))
            for (n in listOf("grass0", "grass1", "grass2", "grass3", "reeds")) put(n, Life(BEND, 0.13f))
            for (n in listOf("bush0", "bush1", "bush2", "bush3", "bush4", "d_forest_4", "d_home_7", "d_burnt_5", "d_desert_7")) put(n, Life(BEND, 0.04f))
            put("hq_flag", Life(BANNER, 5f, at(0.36f, 0.05f, 1f, 0.66f)))
            put("d_front_4", Life(CLOTH, 4f, at(0.18f, 0f, 1f, 0.52f)))
            put("d_home_4", Life(CLOTH, 2.5f, at(0.14f, 0f, 0.86f, 0.75f), tone = 1))
            put("d_harbor_3", Life(CLOTH, 2.5f, at(0.12f, 0.05f, 0.88f, 1f), tone = 1))
            put("d_desert_2", Life(ROLL))
            put("d_home_6", Life(STILL, spot = at(0.80f, 0.62f, 210f), tone = LAMP))
            put("d_bswamp_2", Life(STILL, spot = at(0.82f, 0.50f, 210f), tone = LAMP))
            put("hq_sign", Life(STILL, spot = at(0.28f, 0.62f, 190f), tone = LAMP))
            put("tent_olive", Life(STILL, spot = at(0.31f, 0.36f, 180f), tone = LAMP))
            put("l_bswamp_1", Life(STILL, spot = at(0.44f, 0.58f, 260f), tone = LAMP))
            put("d_city_0", Life(FLICKER, spot = at(0.86f, 0.16f, 300f), tone = LAMP))
            put("d_city_1", Life(BLINK, spot = at(0.60f, 0.58f, 130f), tone = AMBER))
            put("hq_radio_mast", Life(BLINK, spot = at(0.50f, 0.01f, 170f), tone = RED))
            put("d_harbor_1", Life(BLINK, spot = at(0.50f, 0.04f, 190f), tone = RED))
            put("l_harbor_1", Life(BEAM, spot = at(0.38f, 0.13f, 300f), tone = LAMP))
            put("lake_cabin", Life(STILL, spot = at(0.81f, 0.52f, 260f), tone = LAMP, vent = at(0.86f, 0.12f)))
            put("lake_pier", Life(STILL, spot = at(0.23f, 0.22f, 230f), tone = LAMP))
            put("cave_mouth", Life(STILL, spot = at(0.58f, 0.46f, 210f), tone = LAMP))
            put("fire_tower", Life(BLINK, spot = at(0.66f, 0.014f, 170f), tone = RED))
            put("camp_kitchen_3", Life(STILL, spot = at(0.50f, 0.62f, 320f), tone = FLAME, vent = at(0.50f, 0.02f)))
            put("camp_dock_3", Life(STILL, spot = at(0.62f, 0.55f, 230f), tone = LAMP, vent = at(0.68f, 0.03f)))
            put("camp_workshop_3", Life(STILL, spot = at(0.47f, 0.56f, 320f), tone = FLAME, vent = at(0.42f, 0.07f)))
            put("camp_clinic_3", Life(STILL, spot = at(0.44f, 0.60f, 240f), tone = LAMP))
            put("camp_kennel_3", Life(STILL, spot = at(0.26f, 0.56f, 150f), tone = LAMP))
            put("camp_radio_3", Life(BLINK, spot = at(0.61f, 0.09f, 180f), tone = RED))
            put("camp_greenhouse_3", Life(STILL, spot = at(0.55f, 0.55f, 340f), tone = LAMP))
            put("camp_tree_house_3", Life(STILL, spot = at(0.50f, 0.40f, 280f), tone = LAMP, vent = at(0.65f, 0.05f)))
            put("d_bswamp_0", Life(MOTES, spot = at(0.50f, 0.35f, 170f), tone = TEAL))
            put("l_forest_2", Life(MOTES, spot = at(0.50f, 0.45f, 460f), tone = TEAL))
            put("d_burnt_0", Life(SMOKE, spot = at(0.45f, 0.35f, 130f), tone = FLAME))
            put("d_front_6", Life(SMOKE, spot = at(0.50f, 0.45f, 130f), tone = FLAME))
            put("l_burnt_1", Life(SMOKE, spot = at(0.55f, 0.45f, 240f), tone = FLAME))
            put("d_burnt_1", Life(STILL, spot = at(0.50f, 0.60f, 150f), tone = FLAME))
            put("rock_big2", Life(STILL, spot = at(0.45f, 0.65f, 170f), tone = FLAME))
            put("d_burnt_7", Life(BURN, spot = at(0.50f, 0.45f, 300f), tone = FLAME))
            put("l_forest_1", Life(BURN, spot = at(0.50f, 0.52f, 380f), tone = FLAME))
            put("d_bswamp_5", Life(BUBBLE, spot = at(0.72f, 0.92f, 120f), tone = GREEN))
            put("barrel_tox", Life(BUBBLE, spot = at(0.50f, 0.10f, 110f), tone = GREEN))
        }
    }
}
