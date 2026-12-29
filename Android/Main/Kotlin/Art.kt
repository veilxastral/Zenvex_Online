package com.zenvex.online.game

import android.content.Context
import android.content.res.AssetManager
import java.nio.ByteBuffer
import java.nio.ByteOrder
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapRegionDecoder
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.util.Log
import com.zenvex.online.net.Backend
import com.zenvex.online.ui.Toaster
import java.util.concurrent.LinkedBlockingQueue
import kotlin.math.abs
import kotlin.math.roundToInt
import org.json.JSONArray
import org.json.JSONObject

/**
 * Kahramanlar, silahlar, kanatlar ve araçlar: hepsi 2D piksel kare (Assets/Figures). Her kahramanın gövdesi 5 yönde
 * çizilir (batı yönleri aynadır); silah ayrı bir çizimdir ve karedeki el noktasına, karedeki açıyla oturur. Böylece yeni
 * bir silah tek çizimle bütün kahramanların eline gelir.
 *
 * Sayfalar istendikçe arka planda açılır ve ekran kartında durur; uzun süre görünmeyenler [trim] ile bırakılır.
 */
object Figures {
    /** oyundaki kahraman sırası (Data.rs CHARACTERS) */
    val HEROES = arrayOf("kael", "lyra", "vex", "morvath")

    /** karelerin yoğunluğu: metre başına piksel (dünya 62,5 birim/m; yaratık çizimleriyle aynı 1,15 kat) */
    const val DENSITY = 62.5f / 1.15f

    /** silah eşyası → çizim adı (listede yoksa "w_" sonrası ad) */
    private val ITEM_FIGURE = mapOf(
        "w_bat" to "club", "w_baton" to "club", "w_glock" to "pistol", "w_m4" to "ak47", "w_rpg" to "rocket_launcher", "w_handaxe" to "hand_axe",
        "ev_blood_weapon" to "blood_scythe", "ev_titan_weapon" to "magma_hammer", "ev_base_weapon" to "storm_axe",
        "ev_scrap_weapon" to "chainsaw", "ev_pack_weapon" to "void_claw", "ev_breath_weapon" to "ice_scythe",
        "t_axe_stone" to "hatchet", "t_axe_iron" to "hand_axe", "t_pick_stone" to "pickaxe", "t_pick_iron" to "pickaxe",
    )

    /** Silah eşyasının çizimi ("" yumruk) */
    fun itemFigure(item: String): String = if (item.isEmpty()) "" else ITEM_FIGURE[item] ?: item.removePrefix("w_")

    /** Tutuş: hangi gövde kareleri kullanılır */
    private fun grip(weapon: String): String = when (weapon) {
        "" -> "fist"
        "knife", "katana", "void_claw", "hatchet", "hand_axe", "club", "effigy" -> "blade"
        "blood_scythe", "ice_scythe" -> "scythe"
        "pistol", "uzi" -> "pistol"
        "ak47", "sniper" -> "rifle"
        "rocket_launcher" -> "rocket"
        else -> "heavy"
    }

    /** kısa saplı aletler yukarıdan iner, keskin silahlar savrulur */
    private val CHOPPERS = setOf("hatchet", "hand_axe", "club", "effigy")

    /** yakın dövüş kombosundaki vuruş sayısı: ağır silahlar 2, öbürleri 3 */
    fun comboLen(weapon: String): Int = if (grip(weapon) == "heavy") 2 else 3

    /** sayfa üstünde bir parça; ax/ay: çapa (ayak, kabza ya da sırt noktası) */
    private class Cell(val sheet: Int, val src: Rect, val ax: Float, val ay: Float)

    /** silahın ölçüleri (kabzadan, metre): uç, arka, namlu ileri/yukarı; [kind] efekt türü (Weapon_Effects) */
    private class Gear(val kind: Int, val tip: Float, val back: Float, val mx: Float, val mz: Float)

    internal class Clip(val dirs: Int, val frames: Int, val at: Int)

    /** Çizime hazır kare: gövde + silah + kanat. Noktalar ayak çapasına göre kare pikselidir. */
    class Frame {
        private var body: Cell? = null
        private var weapon: Cell? = null
        private var wings: Cell? = null
        private var flip = false
        private var weaponBehind = false
        private var wingsFront = false
        private var wingX = 0f
        private var wingY = 0f
        private val grip = Matrix()
        private val box = RectF()
        private val values = FloatArray(9).also { it[8] = 1f }
        /** silah ucu, gövdesi, namlu, el, baş (x, y); iz gücü, alev, silah türü; arka uç (x, y); vuruş sırası */
        val pts = FloatArray(16)
        /** ayaktan yukarı ve genişlik (kare pikseli) */
        var top = 0f; private set
        var width = 0f; private set
        var density = DENSITY; private set

        fun copy() = Frame().also { o ->
            o.body = body; o.weapon = weapon; o.wings = wings; o.flip = flip; o.weaponBehind = weaponBehind; o.wingsFront = wingsFront
            o.wingX = wingX; o.wingY = wingY; o.grip.set(grip); pts.copyInto(o.pts); o.top = top; o.width = width; o.density = density
        }

        /** Oyun dünyasında çizim; (x, y) ayak noktası, [k] büyütme */
        fun draw(c: Painter, x: Float, y: Float, k: Float, ink: Ink) {
            val b = body ?: return
            c.save(); c.translate(x, y); c.scale(if (flip) -k else k, k)
            if (!wingsFront) spread(c, ink)
            if (weaponBehind) hold(c, ink)
            put(c, b, ink)
            if (!weaponBehind) hold(c, ink)
            if (wingsFront) spread(c, ink)
            c.restore()
        }
        /** Küçük çocuk: gövde kısa, kukuletalı baş büyük; pelerin [cloak], çizmeler [boots] boyasıyla */
        fun small(c: Painter, x: Float, y: Float, k: Float, cloak: Ink, boots: Ink) {
            val b = body ?: return
            val t = sheets?.get(b.sheet, c) ?: return
            val r = b.src; val neck = (r.height() * 0.175f).roundToInt(); val hem = (r.height() * 0.70f).roundToInt()
            fun part(from: Int, to: Int, top: Float, foot: Float, wide: Float, ink: Ink) =
                c.draw(t, r.left.toFloat(), (r.top + from).toFloat(), r.right.toFloat(), (r.top + to).toFloat(), -b.ax * wide, top, (r.width() - b.ax) * wide, foot, ink)
            fun at(row: Int) = (row - b.ay) * 0.76f
            c.save(); c.translate(x, y); c.scale(if (flip) -k else k, k)
            part(hem, r.height(), at(hem), at(r.height()), 1f, boots)
            part(neck, hem, at(neck), at(hem), 1f, cloak)
            part(0, neck, at(neck) + 1f - neck * 1.42f, at(neck) + 1f, 1.42f, cloak)
            c.restore()
        }
        private fun spread(c: Painter, ink: Ink) {
            val w = wings ?: return
            c.save(); c.translate(wingX, wingY); c.scale(density / DENSITY, density / DENSITY); put(c, w, ink); c.restore()
        }
        private fun hold(c: Painter, ink: Ink) {
            val w = weapon ?: return
            c.save(); c.concat(grip); put(c, w, ink); c.restore()
        }
        private fun put(c: Painter, cell: Cell, ink: Ink) {
            val t = sheets?.get(cell.sheet, c) ?: return
            val r = cell.src
            c.draw(t, r.left.toFloat(), r.top.toFloat(), r.right.toFloat(), r.bottom.toFloat(), -cell.ax, -cell.ay, r.width() - cell.ax, r.height() - cell.ay, ink)
        }

        /** Arayüzde çizim (lobi, çanta) */
        fun draw(c: Canvas, x: Float, y: Float, k: Float, paint: Paint) {
            val b = body ?: return
            c.save()
            c.translate(x, y); c.scale(if (flip) -k else k, k)
            if (!wingsFront) spread(c, paint)
            if (weaponBehind) hold(c, paint)
            put(c, b, paint)
            if (!weaponBehind) hold(c, paint)
            if (wingsFront) spread(c, paint)
            c.restore()
        }

        private fun spread(c: Canvas, paint: Paint) {
            val w = wings ?: return
            c.save(); c.translate(wingX, wingY); c.scale(density / DENSITY, density / DENSITY); put(c, w, paint); c.restore()
        }

        private fun hold(c: Canvas, paint: Paint) {
            val w = weapon ?: return
            c.save(); c.concat(grip); put(c, w, paint); c.restore()
        }

        private fun put(c: Canvas, cell: Cell, paint: Paint) {
            val bmp = sheet(cell.sheet) ?: return
            box.set(-cell.ax, -cell.ay, cell.src.width() - cell.ax, cell.src.height() - cell.ay)
            c.drawBitmap(bmp, cell.src, box, paint)
        }

        internal fun fill(clip: Clip, dir8: Int, i: Int, next: Int, mix: Float, weaponName: String, wingName: String, wingT: Float, showcase: Boolean, painter: Painter?): Boolean {
            flip = clip.dirs == 5 && dir8 > 4 || clip.dirs == 9 && dir8 > 8
            val d = if (clip.dirs == 1) 0 else if (flip) (clip.dirs - 1) * 2 - dir8 else dir8
            val o = record(clip, d, i); val n = record(clip, d, next)
            val b = cell(o)
            if (!open(b.sheet, painter)) return false
            body = b; top = b.ay; width = b.src.width().toFloat()
            density = if (showcase) DENSITY * 2f else DENSITY
            val s = if (flip) -1f else 1f
            pts.fill(0f)
            pts[6] = num(o, 7) / 8f * s; pts[7] = num(o, 8) / 8f
            pts[8] = num(o, 14) / 8f * s; pts[9] = num(o, 15) / 8f
            pts[10] = num(o, 18) / 100f; pts[11] = num(o, 19) / 100f; pts[15] = num(o, 20).toFloat()
            weapon = null
            val g = gear[weaponName]
            if (g != null && (num(o, 9) != 0 || num(o, 10) != 0)) {
                val w = clips[if (showcase) "$weaponName/two/full" else "$weaponName/one/full"]?.let { cell(record(it, 0, 0)) }
                if (w != null && open(w.sheet, painter)) {
                    weapon = w; weaponBehind = num(o, 13) == 1
                    aim(o); values[2] = num(o, 7) / 8f; values[5] = num(o, 8) / 8f
                    grip.setValues(values)
                }
                // iz ve namlu noktaları iki kare arasında akar: şerit köşeli olmaz
                fun mid(a: Int, div: Float) = (num(o, a) + (num(n, a) - num(o, a)) * mix) / div
                val px = mid(7, 8f); val py = mid(8, 8f)
                val dx = mid(9, 1000f) * density; val dy = mid(10, 1000f) * density; val ux = mid(11, 1000f) * density; val uy = mid(12, 1000f) * density
                fun point(at: Int, along: Float, up: Float) { pts[at] = (px + dx * along + ux * up) * s; pts[at + 1] = py + dy * along + uy * up }
                point(0, g.tip, 0f); point(2, g.tip * 0.35f, 0f); point(4, g.mx, g.mz); point(13, g.back, 0f)
                // 13 ve 14 arka uç; 15 vuruş sırası
                pts[12] = g.kind.toFloat()
            }
            wings = null
            val wc = clips["$wingName/all/flap"]
            if (wc != null) {
                val f = ((wingT * 0.32f).let { it - kotlin.math.floor(it) } * wc.frames).toInt().coerceIn(0, wc.frames - 1)
                wings = cell(record(wc, d.coerceAtMost(wc.dirs - 1), f)).also { open(it.sheet, painter) }
                wingX = num(o, 16) / 8f; wingY = num(o, 17) / 8f
                wingsFront = d >= 3
            }
            return true
        }

        /** karedeki silah yönü; kameraya dönükken çizim çizgiye ezilmesin diye en az boy ve en korunur */
        private fun aim(o: Int) {
            var dx = num(o, 9) / 1000f; var dy = num(o, 10) / 1000f
            val ux = num(o, 11) / 1000f; val uy = num(o, 12) / 1000f
            var l = kotlin.math.hypot(dx, dy)
            if (l < 1e-3f) { dx = 0f; dy = 1f; l = 1f }
            val nx = -dy / l; val ny = dx / l
            var across = ux * nx + uy * ny; val along = (ux * dx + uy * dy) / l
            if (abs(across) < 0.5f) across = if (across < 0f) -0.5f else 0.5f
            val vx = along * dx / l + across * nx; val vy = along * dy / l + across * ny
            if (l < 0.4f) { dx *= 0.4f / l; dy *= 0.4f / l }
            values[0] = dx; values[1] = -vx; values[3] = dy; values[4] = -vy
        }

    }

    private const val FIELDS = 21
    @Volatile var ready = false; private set
    private var assets: AssetManager? = null
    private var names = emptyArray<String>()
    private var pages = emptyArray<Bitmap?>()
    private var used = LongArray(0)
    private val wanted = LinkedBlockingQueue<Int>()
    private val asked = java.util.concurrent.ConcurrentHashMap.newKeySet<Int>()
    private val clips = HashMap<String, Clip>()
    private val gear = HashMap<String, Gear>()
    private var data = ShortArray(0)
    private val actors = HashMap<String, Frame>()

    private fun num(record: Int, field: Int): Int = data[record + field].toInt()
    private fun record(c: Clip, dir: Int, frame: Int) = c.at + (dir.coerceIn(0, c.dirs - 1) * c.frames + frame.coerceIn(0, c.frames - 1)) * FIELDS
    private val cells = java.util.concurrent.ConcurrentHashMap<Int, Cell>()
    private fun cell(o: Int): Cell = cells.getOrPut(o) {
        val x = num(o, 1); val y = num(o, 2)
        Cell(num(o, 0), Rect(x, y, x + num(o, 3), y + num(o, 4)), num(o, 5) / 8f, num(o, 6) / 8f)
    }

    @Synchronized fun init(ctx: Context) {
        if (assets != null) return
        val am = ctx.applicationContext.assets
        assets = am
        Thread({
            read(am)
            while (true) load(am, wanted.take())
        }, "zx-figures").apply { isDaemon = true; priority = Thread.NORM_PRIORITY - 1; start() }
    }

    private fun read(am: AssetManager) {
        val b = ByteBuffer.wrap(am.open("Figures/Figures.bin").use { it.readBytes() }).order(ByteOrder.LITTLE_ENDIAN)
        fun word(): String { val a = ByteArray(b.get().toInt() and 0xFF); b.get(a); return String(a) }
        b.position(4)
        val count = b.short.toInt(); val weapons = b.short.toInt(); val n = b.short.toInt()
        names = Array(count) { word() }
        pages = arrayOfNulls(count); used = LongArray(count)
        sheets = Sheets(am, names.map { "Figures/$it.webp" }, ::pieces)
        repeat(weapons) { val k = word(); gear[k] = Gear(b.short.toInt(), b.float, b.float, b.float, b.float) }
        val all = ShortArray(b.remaining() / 2); var at = 0
        repeat(n) {
            val k = word(); val c = Clip(b.get().toInt(), b.get().toInt(), at)
            repeat(c.dirs * c.frames * FIELDS) { all[at++] = b.short }
            clips[k] = c
        }
        data = all.copyOf(at)
        ready = true
    }

    /** Sayfadaki karelerin yerleri (yüzey yönü her kare için ayrı bulunur) */
    private fun pieces(sheet: Int): IntArray {
        val seen = LinkedHashSet<List<Int>>()
        for (o in 0..data.size - FIELDS step FIELDS) if (num(o, 0) == sheet) seen += listOf(num(o, 1), num(o, 2), num(o, 3), num(o, 4))
        return seen.flatMap { it + 0 }.toIntArray()
    }

    private fun load(am: AssetManager, i: Int) {
        if (pages[i] == null) runCatching {
            val o = BitmapFactory.Options().apply {
                inScaled = false; inPreferredConfig = if (android.os.Build.VERSION.SDK_INT >= 26) Bitmap.Config.HARDWARE else Bitmap.Config.ARGB_8888
            }
            pages[i] = am.open("Figures/${names[i]}.webp").use { BitmapFactory.decodeStream(it, null, o) }
        }.onFailure { Log.w("zenvex", "Çizim sayfası açılamadı: ${names[i]}", it) }
        asked -= i
    }

    /** Oyun dünyasının dokuları (arayüzünkiler ayrı durur, oyundayken bırakılır) */
    private var sheets: Sheets? = null
    private fun open(i: Int, painter: Painter?): Boolean = if (painter != null) sheets?.get(i, painter) != null else sheet(i) != null
    val settled get() = ready && sheets?.settled != false
    fun trimTextures(idleMs: Long, painter: Painter) = sheets?.trim(idleMs, painter)

    private fun sheet(i: Int): Bitmap? {
        used[i] = android.os.SystemClock.uptimeMillis()
        return pages[i] ?: run { if (asked.add(i)) wanted.add(i); null }
    }

    /** [idleMs] süredir çizilmeyen sayfaları bırakır (görünürse yeniden açılır) */
    fun trim(idleMs: Long) {
        val now = android.os.SystemClock.uptimeMillis()
        for (i in pages.indices) if (pages[i] != null && now - used[i] > idleMs) pages[i] = null
    }

    private var phase = 0f
    private var index = 0
    private var nextIndex = 0
    /** Animasyon saatini kareye çevirir: döngüde süre, tek seferde ilerleme ([anim] çekirdeğin A_* sırasıdır) */
    private fun time(anim: Int, t: Float, frames: Int, hero: String, weapon: String) {
        val slow = if (hero == "vex") 0.85f else 1f
        val loop = when (anim) { 0, 5, 7 -> 6.25f; 1, 6, 8 -> 1f / (1.12f * slow); 2 -> 1f / (1.45f * slow); 3 -> 6f / 7f; 17, 18 -> 0.9f; else -> 0f }
        when {
            loop > 0f -> {
                val p = (t / loop - kotlin.math.floor(t / loop)) * frames
                index = p.toInt().coerceIn(0, frames - 1); phase = p - index; nextIndex = (index + 1) % frames
            }
            anim == 4 -> {  // saat vuruş sayısıdır: her vuruşun 6 karesi eşit aralıklı değil (hazırlık uzun, vuruş kısa)
                val whole = kotlin.math.floor(t); val p = t - whole; val hits = comboLen(weapon)
                var i = 5; while (i > 0 && p < BLOW[i]) i--
                index = (whole.toInt() % hits) * 6 + i
                val end = if (i < 5) BLOW[i + 1] else 1f
                phase = ((p - BLOW[i]) / (end - BLOW[i])).coerceIn(0f, 1f); nextIndex = if (i < 5) index + 1 else index
            }
            anim == 40 -> { index = if (t < 0.1f) 0 else if (t < 0.4f) 1 else 2; phase = 0f; nextIndex = index }
            else -> {
                val length = when (anim) { 10 -> 0.18f; 11 -> 0.9f; 13 -> 0.32f; 14 -> 0.6f; 15 -> 0.5f; else -> 1f }
                index = (t / length * frames).toInt().coerceIn(0, frames - 1); phase = 0f; nextIndex = index
            }
        }
    }
    private val BLOW = floatArrayOf(0f, 0.10f, 0.25f, 0.365f, 0.49f, 0.68f)

    private fun clip(hero: String, weapon: String, anim: Int): String {
        val g = grip(weapon)
        return when (anim) {
            0, 5, 7 -> "$hero/$g/idle"
            1, 6, 8 -> "$hero/$g/walk"
            2 -> "$hero/$g/run"
            3 -> "$hero/fist/punch"
            4 -> if (weapon in CHOPPERS) "$hero/chop/melee" else "$hero/$g/melee"
            40 -> "$hero/$g/fire"
            41 -> "$hero/$g/reload"
            else -> "$hero/all/" + when (anim) {
                9 -> "cast"; 10 -> "hurt"; 11 -> "death"; 12 -> "ride"; 13 -> "roll"; 14 -> "knock"; 15 -> "getup"; 16 -> "pickup"; 17 -> "chop"; 18 -> "mine"
                19 -> "open"; 20 -> "drink"; 21 -> "cheer"; else -> "point"
            }
        }
    }

    /**
     * Kahraman karesi. [actor]: aktörün kimliği (kare nesnesi yeniden kullanılır; sayfa henüz açılmadıysa son karesi kalır).
     * [yaw]: derece, 0 güney. [iron]: demir kademe alet. Hiç kare yoksa null.
     */
    @Synchronized fun hero(actor: String, hero: String, weapon0: String, anim: Int, t: Float, yaw: Float, wings: String = "", iron: Boolean = false, painter: Painter? = null): Frame? {
        if (!ready) return null
        val weapon = when (anim) { 17 -> if (iron) "hand_axe" else "hatchet"; 18 -> "pickaxe"; else -> weapon0 }
        val c = clips[clip(hero, weapon, anim)] ?: clips["$hero/fist/idle"] ?: return null
        time(anim, t, c.frames, hero, weapon)
        if (actors.size > 80) actors.clear()
        val known = actors[actor]
        val f = known ?: Frame()
        val dir = ((yaw / 45f).roundToInt() % 8 + 8) % 8
        if (!f.fill(c, dir, index, nextIndex, phase, weapon, wings, t, false, painter)) return known
        if (known == null) actors[actor] = f
        return f
    }

    /** Vitrin karesi: iki kat yoğun, hafif yarı profil (lobi, karakterler, çanta) */
    @Synchronized fun showcase(actor: String, hero: String, weapon: String, t: Float, wings: String = ""): Frame? {
        if (!ready) return null
        val c = clips["$hero/show_${grip(weapon)}/idle"] ?: return null
        time(0, t, c.frames, hero, weapon)
        val known = actors[actor]
        val f = known ?: Frame()
        if (!f.fill(c, 0, index, nextIndex, phase, weapon, wings, t, true, null)) return known
        if (known == null) actors[actor] = f
        return f
    }

    /** Araç karesi: 16 yön, iki tekerlek evresi. [rider]: motosikletteki kahraman ("" boş) */
    @Synchronized fun vehicle(actor: String, name: String, rider: String, yaw: Float, wheel: Float, painter: Painter? = null): Frame? {
        if (!ready) return null
        val c = clips["$name/${rider.ifEmpty { "empty" }}/drive"] ?: return null
        val known = actors[actor]
        val f = known ?: Frame()
        val i = (wheel / 36f).toInt() and 1
        if (!f.fill(c, ((yaw / 22.5f).roundToInt() % 16 + 16) % 16, i, i, 0f, "", "", 0f, false, painter)) return known
        if (known == null) actors[actor] = f
        return f
    }

    /** Karenin yazılımsal kopyası (portre, eşya simgesi): yalnız gövde */
    private fun picture(key: String, dir: Int): Pair<Bitmap, Int>? {
        val am = assets ?: return null
        if (!ready) return null
        val o = record(clips[key] ?: return null, dir, 0)
        val c = cell(o)
        @Suppress("DEPRECATION")
        val d = am.open("Figures/${names[c.sheet]}.webp").use { BitmapRegionDecoder.newInstance(it, false) } ?: return null
        return d.decodeRegion(c.src, null).also { d.recycle() } to o
    }

    // Portre ve araç resmi büyük sayfadan kesilir (yavaş iş): kendi kilidinde yapılır, kare çizen iş parçacıkları beklemez
    private val pictures = java.util.concurrent.ConcurrentHashMap<String, Bitmap>()
    private val pictureLock = Any()
    private val pictureAsked = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()

    /** Portre hazırsa hemen verir; değilse arka planda hazırlatır ve null döner (oyun döngüsü ve ana iş parçacığı için) */
    fun portraitNow(hero: String): Bitmap? = pictures["portrait/$hero"] ?: run {
        if (ready && pictureAsked.add(hero)) Thread({ portrait(hero) }, "zenvex-portrait").apply { isDaemon = true }.start()
        null
    }
    /** Araç resmi hazırsa verir, beklemez */
    fun vehiclePictureNow(name: String): Bitmap? = pictures[name]

    /** Kahramanın baş ve omuz portresi */
    fun portrait(hero: String): Bitmap? = pictures["portrait/$hero"] ?: synchronized(pictureLock) { pictures["portrait/$hero"] ?: cutPortrait(hero) }

    private fun cutPortrait(hero: String): Bitmap? {
        val (b, o) = picture("$hero/show_fist/idle", 0) ?: return null
        val c = cell(o)
        val side = maxOf(b.height * 0.30f, b.width * 0.62f).toInt().coerceAtMost(minOf(b.width, b.height))
        val x = (c.ax + num(o, 14) / 8f - side / 2f).toInt().coerceIn(0, b.width - side)
        return Bitmap.createBitmap(b, x, 0, side, side).also { pictures["portrait/$hero"] = it }
    }

    /** Aracın yarı yandan görüntüsü (çanta, mağaza) */
    fun vehiclePicture(name: String): Bitmap? = pictures[name] ?: synchronized(pictureLock) {
        pictures[name] ?: picture("$name/empty/drive", 5)?.first?.also { pictures[name] = it }
    }
}

/** Atlas içindeki bir görsel. ax/ay: çapa (ayak noktası) kırpılmış görüntüde. */
class Sprite(val page: Int, val src: Rect, val ax: Float, val ay: Float, val k: Float = 1f) {
    val w get() = src.width()
    val h get() = src.height()
}

/** Hep bellekte kalan atlas grupları (oyunun her yerinde çizilir) */
private val KEEP = setOf("world", "props", "items", "npc6", "npcs", "vehicles", "regions", "fx", "fx7")

/**
 * Oyun görselleri (Assets/Atlas). Sayfalar gruplar halinde tembel yüklenir;
 * kahraman/zombi sayfaları sadece gerektiğinde belleğe girer.
 */
class Atlas private constructor(ctx: Context) {
    private val am = ctx.assets
    private val manifest = JSONObject(am.open("Atlas/Manifest.json").bufferedReader().readText())
    private val pageFiles = ArrayList<String>()
    private val sheets by lazy { Sheets(am, pageFiles.map { "Atlas/$it" }, ::pieces) }
    private fun pieces(page: Int): IntArray = sprites.entries.filter { it.value.page == page }
        .flatMap { (k, s) -> listOf(s.src.left, s.src.top, s.w, s.h, if (k in GLOWING) 2 else 0) }.toIntArray()
    /** Kor, lamba, zehir gibi kendi parlayan yeri olan görsel */
    fun glows(key: String) = key in GLOWING
    private val pageGroup = HashMap<Int, String>()
    private val groups = HashMap<String, IntArray>()
    private val sprites = HashMap<String, Sprite>()
    private val attach = manifest.optJSONObject("attach") ?: JSONObject()
    private val softOpts = BitmapFactory.Options().apply { inPreferredConfig = Bitmap.Config.ARGB_8888; inScaled = false }
    /** efekt meta: ad → [kare, fps, döngü(1/0), toplamalı(1/0), piksel(1/0: süzgeçsiz çizilir)] */
    val fx = HashMap<String, FloatArray>()
    val heroAnims = HashMap<String, IntArray>()   // isim → [kare, fps, döngü]
    val zombieAnims = HashMap<String, IntArray>()
    private val actorAnims = HashMap<String, HashMap<String, IntArray>>()

    /** Aktörün animasyon tablosu: kendine özel tablo varsa o, yoksa türün ortak tablosu ([fallback]) */
    fun anims(prefix: String, fallback: Map<String, IntArray>): Map<String, IntArray> = actorAnims[prefix] ?: fallback

    init {
        val pf = manifest.getJSONArray("pages")
        for (i in 0 until pf.length()) pageFiles += pf.getString(i)
        val g = manifest.getJSONObject("groups")
        for (k in g.keys()) {
            val a = g.getJSONArray(k)
            val ids = IntArray(a.length()) { a.getInt(it) }
            groups[k] = ids
            ids.forEach { pageGroup[it] = k }
        }
        val s = manifest.getJSONObject("sprites")
        for (k in s.keys()) {
            val a = s.getJSONArray(k)
            val x = a.getInt(1); val y = a.getInt(2)
            sprites[k] = Sprite(a.getInt(0), Rect(x, y, x + a.getInt(3), y + a.getInt(4)), a.getDouble(5).toFloat(), a.getDouble(6).toFloat(),
                if (a.length() > 7) a.getDouble(7).toFloat() else 1f)
        }
        manifest.optJSONObject("fx")?.let { f ->
            for (k in f.keys()) {
                val m = f.getJSONObject(k)
                fx[k] = floatArrayOf(m.getInt("frames").toFloat(), m.getDouble("fps").toFloat(), if (m.optBoolean("loop")) 1f else 0f,
                    if (m.optString("blend") == "add") 1f else 0f, if (m.optBoolean("pixel")) 1f else 0f)
            }
        }
        val an = manifest.getJSONObject("anims")
        for ((key, map) in listOf("hero" to heroAnims, "zombie" to zombieAnims)) {
            val o = an.getJSONObject(key)
            for (k in o.keys()) { val a = o.getJSONArray(k); map[k] = IntArray(3) { a.getInt(it) } }
        }
        // V11: aktöre özel tablolar ("z/walker", "p/dog0" ...): kare sayısı türden türe değişebilir
        for (key in an.keys()) {
            if (!key.contains('/')) continue
            val o = an.getJSONObject(key)
            val map = HashMap<String, IntArray>()
            for (k in o.keys()) { val a = o.getJSONArray(k); map[k] = IntArray(3) { a.getInt(it) } }
            actorAnims[key] = map
        }
    }

    operator fun get(key: String): Sprite? = sprites[key] ?: ITEM_STANDIN[key]?.let { sprites[it] }

    fun has(key: String) = sprites.containsKey(key)

    /**
     * [idleMs] süredir çizilmeyen yaratık sayfalarını ekran kartından bırakır (görünürse yeniden açılır).
     * Dünya, eşya, NPC, araç, bölge ve efekt sayfaları hep kalır.
     */
    fun trim(idleMs: Long, painter: Painter) = sheets.trim(idleMs, painter) { pageGroup[it] in KEEP }

    /** Görünen yerin bütün çizimleri açık mı */
    val settled get() = sheets.settled

    fun preload(group: String) { groups[group]?.forEach { sheets.prepare(it) } }



    /** Çapa noktasına göre ek nokta (rhand, head, ...) — px, ölçeksiz */
    fun attach(actor: String, key: String, point: String): FloatArray? {
        val a = attach.optJSONObject(actor)?.optJSONObject(key)?.optJSONArray(point) ?: return null
        return floatArrayOf(a.getDouble(0).toFloat(), a.getDouble(1).toFloat())
    }



    private val dst = RectF()

    /** Görselin ekran kartındaki sayfası; henüz açılmadıysa null */
    fun page(sp: Sprite, c: Painter): Texture? = sheets.get(sp.page, c)

    /** (x, y) ekran noktası çapaya gelecek şekilde çizer. [lean]: üst kenarın yana kayması (rüzgâr) */
    fun draw(c: Painter, sp: Sprite, x: Float, y: Float, scale0: Float, ink: Ink?, flipX: Boolean = false, lean: Float = 0f) {
        val page = sheets.get(sp.page, c) ?: return
        val scale = scale0 * sp.k; val s = sp.src
        val l = x - sp.ax * scale; val t = y - sp.ay * scale
        // aynalı çizim: kaynağın sol ve sağ kenarı yer değiştirir
        if (flipX) c.draw(page, s.left.toFloat(), s.top.toFloat(), s.right.toFloat(), s.bottom.toFloat(), 2 * x - l, t, 2 * x - l - sp.w * scale, t + sp.h * scale, ink, lean)
        else c.draw(page, s.left.toFloat(), s.top.toFloat(), s.right.toFloat(), s.bottom.toFloat(), l, t, l + sp.w * scale, t + sp.h * scale, ink, lean)
    }

    /** Görselin bir parçası (0-1 arası kesim), verilen kutuya: parçalanan ağaç, biçilen gövde */
    fun drawPart(c: Painter, sp: Sprite, u0: Float, v0: Float, u1: Float, v1: Float, l: Float, t: Float, r: Float, b: Float, ink: Ink?) {
        val page = sheets.get(sp.page, c) ?: return
        val s = sp.src
        c.draw(page, s.left + sp.w * u0, s.top + sp.h * v0, s.left + sp.w * u1, s.top + sp.h * v1, l, t, r, b, ink)
    }

    /** Ekran dışı resimler (bölge haritası) için çizimin küçültülmüş kopyası; yarı yarıya inildiği için küçükken de pütürlü durmaz */
    fun shrink(sp: Sprite, scale: Float): Bitmap? = synchronized(softPages) {
        val page = softPages[sp.page] ?: runCatching { am.open("Atlas/" + pageFiles[sp.page]).use { BitmapFactory.decodeStream(it, null, softOpts) } }
            .getOrNull()?.also { softPages[sp.page] = it } ?: return@synchronized null
        val w = (sp.w * scale).roundToInt().coerceAtLeast(1); val h = (sp.h * scale).roundToInt().coerceAtLeast(1)
        var b = Bitmap.createBitmap(page, sp.src.left, sp.src.top, sp.w, sp.h)
        fun to(nw: Int, nh: Int) { val n = Bitmap.createScaledBitmap(b, nw, nh, true); if (n !== b) b.recycle(); b = n }
        while (b.width > w * 2 && b.height > h * 2) to(b.width / 2, b.height / 2)
        if (b.width != w || b.height != h) to(w, h)
        b
    }

    /** Görseli bir kutuya sığdırarak çizer (arayüz ikonları). */
    fun drawFit(c: Painter, sp: Sprite, box: RectF, ink: Ink?) {
        val s = minOf(box.width() / sp.w, box.height() / sp.h)
        draw(c, sp, box.centerX() - (sp.w / 2f - sp.ax) * s, box.centerY() - (sp.h / 2f - sp.ay) * s, s / sp.k, ink)
    }

    /** Tek bir görseli ayrı Bitmap olarak keser (Compose arayüzü için). */
    fun extract(key: String): Bitmap? {
        val sp = get(key) ?: return null
        val page = synchronized(softPages) {
            softPages[sp.page] ?: runCatching { am.open("Atlas/" + pageFiles[sp.page]).use { BitmapFactory.decodeStream(it, null, softOpts) } }
                .getOrNull()?.also { softPages[sp.page] = it } ?: return null
        }
        return Bitmap.createBitmap(page, sp.src.left, sp.src.top, sp.w, sp.h)
    }

    /** Arayüz için yazılımsal sayfa önbelleği (en fazla 3 sayfa). */
    private val softPages = object : LinkedHashMap<Int, Bitmap>(8, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Int, Bitmap>): Boolean {
            if (size > 3) { eldest.value.recycle(); return true }
            return false
        }
    }

    companion object {
        @Volatile private var inst: Atlas? = null
        /** yüklüyse atlas (bağlam olmadan; arka plan çizimleri için) */
        fun peek(): Atlas? = inst
        fun get(ctx: Context): Atlas = inst ?: synchronized(this) { inst ?: Atlas(ctx.applicationContext).also { inst = it } }
    }
}

private val GLOWING = setOf("campfire", "rock_big2", "d_burnt_0", "d_burnt_1", "d_burnt_7", "toxic_puddle", "mystery_tree", "tent_olive", "lamp", "l_bswamp_1",
    "d_bswamp_0", "d_bswamp_2", "d_home_6", "l_forest_1", "l_forest_2", "l_burnt_1", "portal", "hq_sign").mapTo(HashSet()) { "s/$it" }

/** Görseli henüz çizilmemiş V11 eşyaları: kendi simgesi atlasa girene dek yakın bir simge (istemler: Documents/Art_List.md) */
private val ITEM_STANDIN = mapOf(
    "i/t_axe_stone" to "i/stone", "i/t_axe_iron" to "i/w_knife", "i/t_pick_stone" to "i/stone", "i/t_pick_iron" to "i/scrap",
    "i/v_wheel" to "i/gear", "i/v_engine" to "i/electronics", "i/v_frame_moto" to "i/scrap", "i/v_frame_car" to "i/scrap",
    "i/veh_moto" to "i/rusty_key", "i/veh_car" to "i/rusty_key",
)

/**
 * Kaplamalar: karakter ve araç renk/ışık dönüşümü (renk matrisi) + efsanevilerde parçacık izi.
 * Sahiplik sunucuda tutulur (zx_skins); oturum başında eşitlenir.
 */
object Skins {
    /** giyili kaplamalar (GameView her karede okur) */
    @Volatile var char = ""
    @Volatile var vehicle = ""
    /** sırttaki kanat (kozmetik kimliği = çizim adı) */
    @Volatile var wings = ""

    /** Kaplamanın renk ayarı: kanal çarpanları, griye çekme, kanal kaydırmaları (0-1) */
    fun tone(id: String): FloatArray? = when (id) {
        "sk_night" -> m(0.45f, 0.55f, 1.15f, -10f, -4f, 18f, 0.15f)
        "sk_blood" -> m(1.35f, 0.45f, 0.45f, 22f, -8f, -8f, 0.1f)
        "sk_frost" -> m(0.75f, 1.05f, 1.35f, 10f, 22f, 36f, 0.2f)
        "sk_gold" -> m(1.35f, 1.1f, 0.4f, 30f, 18f, -10f, 0.35f)
        "sk_toxic" -> m(0.7f, 1.3f, 0.55f, -6f, 16f, -6f, 0.15f)
        "sk_shadow" -> m(0.5f, 0.5f, 0.58f, -14f, -14f, -8f, 0.6f)
        "vs_gold" -> m(1.4f, 1.15f, 0.35f, 34f, 20f, -12f, 0.4f)
        "vs_flame" -> m(1.45f, 0.75f, 0.35f, 26f, 0f, -12f, 0.2f)
        "vs_camo" -> m(0.75f, 0.95f, 0.55f, -6f, 4f, -10f, 0.35f)
        "vs_neon" -> m(0.85f, 0.55f, 1.5f, 10f, -6f, 30f, 0.1f)
        else -> Seasons.number(id).takeIf { it > 0 }?.let { seasonTone(Seasons.theme(it).color) }
    }

    /** Arayüz çizimi için aynı ayarın 4×5 renk matrisi (Android ColorMatrix sırası) */
    fun matrix(id: String): FloatArray? = tone(id)?.let { t ->
        val lr = 0.299f * t[3]; val lg = 0.587f * t[3]; val lb = 0.114f * t[3]; val k = 1f - t[3]
        floatArrayOf(
            (k + lr) * t[0], lg * t[0], lb * t[0], 0f, t[4] * 255f,
            lr * t[1], (k + lg) * t[1], lb * t[1], 0f, t[5] * 255f,
            lr * t[2], lg * t[2], (k + lb) * t[2], 0f, t[6] * 255f,
            0f, 0f, 0f, 1f, 0f,
        )
    }

    /** Sezon bileti kaplaması: zırhı/boyayı sezonun ana rengine çeker, parlak yerler rengini korur */
    private fun seasonTone(rgb: Int): FloatArray {
        val r = ((rgb shr 16) and 0xFF) / 255f; val g = ((rgb shr 8) and 0xFF) / 255f; val b = (rgb and 0xFF) / 255f
        fun k(c: Float) = 0.5f + 0.95f * c
        fun o(c: Float) = (c - 0.45f) * 46f
        return m(k(r), k(g), k(b), o(r), o(g), o(b), 0.45f)
    }

    private fun m(r: Float, g: Float, b: Float, ro: Float, go: Float, bo: Float, gray: Float) = floatArrayOf(r, g, b, gray, ro / 255f, go / 255f, bo / 255f)

    /** Efsanevi karakter kaplamasının parçacık rengi (yoksa 0) */
    fun trail(id: String): Int = when (id) {
        "sk_night" -> 0xFF9AB8FF.toInt(); "sk_blood" -> 0xFFFF5A3A.toInt(); "sk_frost" -> 0xFFE0F6FF.toInt(); "sk_gold" -> 0xFFFFD34A.toInt()
        "vs_gold" -> 0xFFFFD34A.toInt(); "vs_flame" -> 0xFFFF8A2A.toInt()
        else -> Seasons.number(id).takeIf { it > 0 }?.let { Seasons.theme(it).accent or 0xFF000000.toInt() } ?: 0
    }

    /** Oyun açılınca ve kaplama değişince Rust profilinden okunur */
    fun refresh() {
        val p = GameSession.ui("profile")
        char = p.optString("skin_char"); vehicle = p.optString("skin_vehicle"); wings = p.optString("wings")
    }

    /** Oturum başında sunucudaki sahiplik listesi uygulanır */
    fun sync() = Backend.rpc("zx_skins", Account.authJson()) { r ->
        r.onSuccess { body ->
            val o = runCatching { JSONObject(body) }.getOrNull() ?: return@onSuccess
            GameSession.cmdNoSave("skins_sync", "owned" to (o.optJSONArray("owned") ?: JSONArray()))
            refresh()
        }
    }

    fun equip(id: String, kind: String): GameSession.Reply = GameSession.cmd("skin_equip", "id" to id, "kind" to kind).also { refresh(); Online.retrack() }
    fun buy(id: String): GameSession.Reply = GameSession.cmd("skin_buy", "id" to id).also { refresh(); Online.retrack() }

}

/**
 * Kodda kullanılan kısa anahtardan dosya adı: her kelime büyük harfle başlar, kısaltma açılır.
 * "btn_roll" → "Button_Roll", "frame_lv10" → "Frame_Level_10", "zattack" → "Zombie_Attack"
 */
object AssetName {
    private val WORDS = mapOf(
        "btn" to "Button", "lb" to "Leaderboard", "ic" to "Icon", "ev" to "Event", "bg" to "Background",
        "bagtab" to "Bag_Tab", "shoptab" to "Shop_Tab", "tut" to "Tutorial", "q" to "Quest", "gov" to "Government",
        "bswamp" to "Swamp", "pvp" to "Player_Fight", "char" to "Character", "npc" to "Character", "n" to "Other",
        "neck" to "Necklace", "sk" to "Character_Skin", "vs" to "Vehicle_Skin", "rpg" to "Rocket_Launcher", "handaxe" to "Hand_Axe",
        "nightstalker" to "Night_Stalker", "zattack" to "Zombie_Attack", "zdeath" to "Zombie_Death", "levelup" to "Level_Up", "treefall" to "Tree_Fall",
        "meleeflat" to "Melee_Power", "fistpct" to "Fist_Power", "dmgpct" to "Damage", "critdmg" to "Critical_Damage", "bladepct" to "Blade_Power",
        "atkspeed" to "Attack_Speed", "hpflat" to "Health", "dmgtaken" to "Damage_Taken", "blastres" to "Blast_Resistance", "regen" to "Regeneration",
        "lastbreath" to "Last_Breath", "crit" to "Critical", "chars" to "Characters", "rollcd" to "Roll_Wait", "iframe" to "Roll_Shield", "maint" to "Maintenance", "nav" to "Menu",
    )
    private val NUMBERED = Regex("(lv|season|top|s|step|groan)(\\d+)")
    private val cache = java.util.concurrent.ConcurrentHashMap<String, String>()

    fun of(key: String): String = cache.getOrPut(key) {
        key.split('_').joinToString("_") { w ->
            WORDS[w] ?: NUMBERED.matchEntire(w)?.let { m ->
                val head = when (m.groupValues[1]) { "lv" -> "Level"; "s" -> "Season"; else -> m.groupValues[1].replaceFirstChar { it.uppercase() } }
                head + "_" + m.groupValues[2].toInt()
            } ?: w.replaceFirstChar { it.uppercase() }
        }
    }
}
