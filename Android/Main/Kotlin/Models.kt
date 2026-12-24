package com.zenvex.online.game

import android.content.Context
import java.nio.ByteBuffer
import java.nio.ByteOrder
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.util.Log
import com.zenvex.online.net.Supa
import com.zenvex.online.ui.Toaster
import java.util.concurrent.LinkedBlockingDeque
import kotlin.math.roundToInt
import org.json.JSONArray
import org.json.JSONObject

/**
 * 3B karakter, silah ve araç kareleri (Rust/Models). Modeller Assets/Models içinden bir kez yüklenir (ağ, doku ve kabartma tek dosyada); kareler arka plan
 * iş parçacığında çizilip önbelleğe alınır. Oyun bir kare ister: önbellekte varsa hemen verilir, yoksa çizim kuyruğa
 * girer ve o aktörün son karesi gösterilir (bir kare gecikme görünmez).
 *
 * Önbellek anahtarı nicelenmiş durumdur (animasyon fazı, 32 yön, ölçek basamağı): döngüsel hareketler bir turdan sonra
 * yeniden çizilmez.
 */
object Model3D {
    /** oyundaki kahraman sırası (Data.rs CHARACTERS) → 3B model */
    val CHARS = arrayOf("kael", "lyra", "vex", "morvath")

    /** Assets/Models altındaki bütün modeller */
    val MODELS = arrayOf(
        "kael", "lyra", "vex", "morvath",
        "knife", "hatchet", "handaxe", "club", "effigy", "katana", "void_claw", "blood_scythe", "ice_scythe", "magma_hammer",
        "storm_axe", "pickaxe", "chainsaw", "pistol", "uzi", "ak47", "sniper", "rpg",
        "hellhound", "nightstalker",
        "npc_marco", "npc_silas", "npc_elena", "npc_viktor", "npc_jack", "npc_aldric", "npc_diana", "npc_soldier", "npc_sniper",
        "wings_ash", "wings_dragon", "wings_titan", "wings_s1",
    )

    /** NPC karakter kodu (çekirdek draw.rs: 4 kule askeri, 5 tüccar … 12 komutan) → 3B model */
    val NPCS = arrayOf("npc_soldier", "npc_marco", "npc_silas", "npc_elena", "npc_viktor", "npc_jack", "npc_soldier", "npc_aldric", "npc_diana")

    /** NPC animasyonları (zenvex_r3d anim::a) */
    const val A_TALK = 23
    const val A_AIM = 24
    const val A_SHOOT = 25

    /** silah eşyası → 3B model (listede yoksa "w_" sonrası ad) */
    private val ITEM_MODEL = mapOf(
        "w_bat" to "club", "w_baton" to "club", "w_glock" to "pistol", "w_m4" to "ak47",
        "ev_blood_weapon" to "blood_scythe", "ev_titan_weapon" to "magma_hammer", "ev_base_weapon" to "storm_axe",
        "ev_scrap_weapon" to "chainsaw", "ev_pack_weapon" to "void_claw", "ev_breath_weapon" to "ice_scythe",
        "t_axe_stone" to "hatchet", "t_axe_iron" to "handaxe", "t_pick_stone" to "pickaxe", "t_pick_iron" to "pickaxe",
    )

    /** yakın dövüş kombosundaki vuruş sayısı (zenvex_r3d anim::combo_len): tırpan ve tek elli silahlar 3, ağır silahlar 2 */
    fun comboLen(weapon: String): Int = when {
        weapon.endsWith("scythe") -> 3
        weapon in setOf("knife", "katana", "void_claw", "hatchet", "handaxe", "club", "effigy") -> 3
        else -> 2
    }

    class Frame(val bmp: Bitmap, val ax: Float, val ay: Float, val pxPerM: Float, val pts: FloatArray)

    @Volatile var ready = false
        private set
    private val names: MutableSet<String> = java.util.concurrent.ConcurrentHashMap.newKeySet()
    /** yüklenmek üzere kuyruğa alınmış modeller */
    private val loading: MutableSet<String> = java.util.concurrent.ConcurrentHashMap.newKeySet()
    private var appCtx: Context? = null

    private class Req(val key: String, val actor: String, val vehicle: Boolean, val a: String, val b: String, val p: FloatArray)

    private val queue = LinkedBlockingDeque<Req>()
    private val pending = HashSet<String>()
    /** önbellek bellek bütçesi (bayt): dolunca en uzun süredir kullanılmayan kare atılır */
    private var budget = 40L shl 20
    /** düşük bellekli cihaz: önbellek küçük, 1024'ten büyük model dokuları yarı boyutta yüklenir */
    var lowRam = false; private set
    private var bytes = 0L
    private val cache = LinkedHashMap<String, Frame>(512, 0.75f, true)
    /** aktör başına son kare (yeni kare hazır olana dek bu çizilir) */
    private val last = HashMap<String, Frame>()
    private var thread: Thread? = null

    /** son yükleme hatası (tanı) */
    @Volatile var lastError: Throwable? = null
        private set

    /** yüklenen modeller (tanı ve testler) */
    fun loaded(): Set<String> = names.toSet()

    /** Silah eşyasının 3B modeli ("" yumruk) */
    fun itemModel(item: String): String = when {
        item.isEmpty() -> ""
        else -> ITEM_MODEL[item] ?: item.removePrefix("w_")
    }

    fun init(ctx: Context) {
        if (thread != null) return
        val app = ctx.applicationContext
        // düşük bellekli cihazda daha küçük önbellek
        val am = app.getSystemService(Context.ACTIVITY_SERVICE) as? android.app.ActivityManager
        val mc = am?.memoryClass ?: 256
        lowRam = am?.isLowRamDevice == true || mc < 192
        // bol bellekli cihazda büyük kare önbelleği: dönüşlerde ve yürüyüşte aynı kare tekrar tekrar çizilmez (işlemci ısınmaz)
        budget = when { lowRam -> 20L shl 20; mc >= 384 -> 72L shl 20; else -> 40L shl 20 }
        thread = Thread({ loop(app) }, "zx-3d").apply { isDaemon = true; priority = Thread.NORM_PRIORITY - 1; start() }
    }

    /**
     * Açılışta yalnız kahramanlar ve NPC'ler yüklenir (her yerde görünürler); silahlar, kanatlar ve araçlar ilk kez
     * istendiklerinde arka planda yüklenir. Eskiden 37 modelin tamamı (dokularıyla ~100 MB yerel bellek) baştan
     * yükleniyordu; bir oturumda çoğu silah, kanat ve araç hiç görünmez (1 GB cihazlarda bellek baskısı ve geç açılış).
     */
    private fun loop(ctx: Context) {
        appCtx = ctx
        if (!loadModels(ctx, (CHARS + NPCS).distinct())) return
        while (true) {
            val r = try { queue.takeFirst() } catch (_: InterruptedException) { return }
            if (r.key.startsWith("load|")) { loadModels(ctx, listOf(r.a)); loading -= r.a; continue }
            // isteğin modelleri (kanatlı karakter "kael+wings_s1", silah ya da sürücü) yüklü değilse önce yükle
            for (n in r.a.split('+') + r.b) if (n.isNotEmpty() && n !in names && n in MODELS) { loadModels(ctx, listOf(n)); loading -= n }
            render(r)
        }
    }

    /** Model yüklü değilse arka planda yüklenmek üzere sıraya alır (çizim isteklerinden önce) */
    private fun ensure(name: String) {
        if (name.isEmpty() || name in names || name !in MODELS || sync) return
        if (loading.add(name)) queue.addFirst(Req("load|$name", "", false, name, "", FloatArray(0)))
    }

    private fun loadAll(ctx: Context): Boolean = loadModels(ctx, MODELS.toList())

    private fun loadModels(ctx: Context, list: List<String>): Boolean {
        try {
            val am = ctx.assets
            val opts = BitmapFactory.Options().apply { inPreferredConfig = Bitmap.Config.ARGB_8888; inScaled = false }
            for (name in list) {
                if (name in names) continue
                val all = runCatching { am.open("Models/${AssetName.of(name)}.model").use { it.readBytes() } }.getOrNull() ?: continue
                val (meshLen, texLen, normalLen) = ByteBuffer.wrap(all, 4, 12).order(ByteOrder.LITTLE_ENDIAN).let { Triple(it.int, it.int, it.int) }
                val zxm = all.copyOfRange(16, 16 + meshLen)
                val texAt = 16 + meshLen
                if (lowRam) {
                    val b = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    BitmapFactory.decodeByteArray(all, texAt, texLen, b)
                    opts.inSampleSize = if (b.outWidth > 1024) 2 else 1
                }
                val tex: Bitmap? = BitmapFactory.decodeByteArray(all, texAt, texLen, opts)
                val px = IntArray((tex?.width ?: 0) * (tex?.height ?: 0))
                tex?.getPixels(px, 0, tex.width, 0, 0, tex.width, tex.height)
                if (Native.r3dLoad(name, zxm, tex?.width ?: 0, tex?.height ?: 0, px) == 1) names += name
                tex?.recycle()
                // normal haritası (orijinal yüksek ayrıntılı yüzeyin kıvrımları); düşük bellekte yüklenmez
                if (!lowRam && normalLen > 0) {
                    opts.inSampleSize = 1
                    val nm: Bitmap? = BitmapFactory.decodeByteArray(all, texAt + texLen, normalLen, opts)
                    if (nm != null) {
                        val np = IntArray(nm.width * nm.height)
                        nm.getPixels(np, 0, nm.width, 0, 0, nm.width, nm.height)
                        Native.r3dNormal(name, nm.width, nm.height, np)
                        nm.recycle()
                    }
                }
            }
            ready = true
            return true
        } catch (e: Throwable) {
            Log.w("zenvex", "3B modeller yüklenemedi", e)
            lastError = e
            return false
        }
    }

    private var out = IntArray(256 * 320)
    private val info = FloatArray(32)

    /** Bir isteği çiz ve önbelleğe koy (çizim iş parçacığında; testlerde çağıranın iş parçacığında) */
    private fun render(r: Req) {
        var n = if (r.vehicle) Native.r3dVehicle(r.a, r.b, r.p, out, info) else Native.r3dActor(r.a, r.b, r.p, out, info)
        if (n < 0) {
            out = IntArray(-n + 1024)
            n = if (r.vehicle) Native.r3dVehicle(r.a, r.b, r.p, out, info) else Native.r3dActor(r.a, r.b, r.p, out, info)
        }
        if (n > 0) {
            val w = info[0].toInt(); val h = info[1].toInt()
            val bmp = Bitmap.createBitmap(out, 0, w, w, h, Bitmap.Config.ARGB_8888)
            val scale = if (r.vehicle) r.p[2] else r.p[5]
            val fr = Frame(bmp, info[2], info[3], scale, info.copyOfRange(4, 4 + 16))
            synchronized(cache) {
                cache.put(r.key, fr)?.let { bytes -= it.bmp.byteCount }
                bytes += bmp.byteCount
                val it = cache.entries.iterator()
                while (bytes > budget && it.hasNext()) {
                    val e = it.next()
                    if (e.key == r.key) continue
                    bytes -= e.value.bmp.byteCount
                    it.remove()
                }
                if (r.actor.isNotEmpty()) last[r.actor] = fr
                pending -= r.key
            }
        } else synchronized(cache) { pending -= r.key }
    }

    /** Testler (emülatörsüz ekran görüntüsü): modelleri hemen yükle, kareleri istendiği anda çiz */
    @Volatile var sync = false
        private set

    @Synchronized fun initSync(ctx: Context) {
        sync = true
        if (!ready) loadAll(ctx.applicationContext)
    }

    private fun request(key: String, actor: String, vehicle: Boolean, a: String, b: String, p: FloatArray): Frame? {
        synchronized(cache) {
            if (last.size > 48) last.keys.retainAll { it == "me" }
            cache[key]?.let { last[actor] = it; return it }
            if (sync) {
                render(Req(key, actor, vehicle, a, b, p))
                return cache[key] ?: last[actor]
            }
            if (key !in pending) {
                pending += key
                // en yeni istek önce (eski, artık gösterilmeyecek istekler kuyrukta beklemesin)
                queue.addFirst(Req(key, actor, vehicle, a, b, p))
                trim()
            }
            return last[actor]
        }
    }

    /** Önceden çizim: döngünün sıradaki kareleri boşta kalan zamanda (kuyruğun sonuna) */
    private fun prefetch(key: String, vehicle: Boolean, a: String, b: String, p: FloatArray) {
        if (sync) return
        synchronized(cache) {
            if (key in cache || key in pending) return
            pending += key
            queue.addLast(Req(key, "", vehicle, a, b, p))
            trim()
        }
    }

    private fun trim() {
        // atılan bir yükleme isteği de unutulur (sonraki istekte yeniden sıraya girer)
        while (queue.size > 32) queue.pollLast()?.let { pending -= it.key; if (it.key.startsWith("load|")) loading -= it.a }
    }

    /** Aktör artık görünmüyor (uzak oyuncu ayrıldı): son karesini bırak */
    fun forget(actor: String) = synchronized(cache) { last.remove(actor) }

    /** Sistem belleği azaldı: kare önbelleği boşaltılır (görünen aktörlerin son karesi kalır, yeniden çizilir) */
    fun dropCache() = synchronized(cache) { cache.clear(); bytes = 0L }

    /**
     * Kenar yumuşatma çarpanı (3B Karakter Kalitesi): Düşük 1×, Orta 2×, Yüksek 3× (k×k çizilip süzülür).
     * Büyük vitrin çizimlerinde (> 200 px/m) 2× yeter: çizgiler zaten ince, 3× iç tampon gereksiz büyür.
     */
    fun aa(quality: Int, sc: Float = 0f): Int = if (sc > 200f) 2 else (quality + 1).coerceIn(1, 3)

    /** Yön (derece) 32 basamağa */
    fun yawBucket(deg: Float): Int = ((deg / 11.25f).roundToInt() % 32 + 32) % 32

    /** Ekran ölçeği (metre başına piksel) basamağa; çok büyük yakınlaştırmada üst sınır (hız) */
    fun scaleBucket(pxPerM: Float, quality: Int): Float {
        // 3: vitrin (karakter ekranı, lobi, portre) — kutu boyunda çizilir; eskiden 230'da kesilip büyütülüyordu (bulanık)
        val cap = when (quality) { 0 -> 90f; 1 -> 120f; 2 -> 160f; else -> 380f }
        return ((pxPerM.coerceIn(30f, cap) / 6f).roundToInt() * 6f)
    }

    /**
     * Animasyon saatini önbelleğe uygun nicele: döngülerde faz, tek seferlerde kare.
     * anim: çekirdek A_* (yakın dövüşte t döngü sayısıdır)
     */
    fun quantize(anim: Int, t: Float, ch: String, stages: Int = 2): Float {
        val (cycle, steps) = loopOf(anim, ch)
        if (cycle > 0f) {
            val ph = (t / cycle) - kotlin.math.floor(t / cycle)
            return ((ph * steps).roundToInt() % steps) * cycle / steps
        }
        return when (anim) {
            // yakın dövüş: saat döngü sayısı; sol/sağ sırası (çift/tek) + 16 basamak
            4 -> { val n = kotlin.math.floor(t); (n.toInt() % stages) + ((t - n) * 16).roundToInt().coerceAtMost(15) / 16f }
            // ateş / şarjör: saat faz (0..1)
            40 -> ((t * 8f).toInt().coerceAtMost(7)) / 8f
            41 -> ((t * 24f).toInt().coerceAtMost(23)) / 24f
            13, 10 -> (t * 30f).roundToInt() / 30f
            else -> (t * 15f).roundToInt() / 15f
        }
    }

    /** Döngüsel animasyonun süresi ve basamak sayısı (döngü değilse 0) */
    private fun loopOf(anim: Int, ch: String): Pair<Float, Int> {
        val heavy = if (ch == "vex") 0.15f else 0f
        return when (anim) {
            // boşta: nefes 0.32 Hz + kalça 0.16 Hz → 6.25 sn'de dikişsiz döner
            0, 5, 7 -> 6.25f to 60
            1, 6, 8 -> 1f / (1.12f * (1f - heavy)) to 16
            2 -> 1f / (1.45f * (1f - heavy)) to 14
            3 -> 12f / 14f to 12  // üç yumruk: sol düz, sağ çapraz, aperkat
            12 -> 0.698f to 10
            17, 18 -> 0.9f to 14
            A_TALK -> 3.125f to 30
            A_SHOOT -> 0.4f to 8
            else -> 0f to 0
        }
    }

    /**
     * Karakter karesi (actor: aktörün kimliği — yerel "me", uzak oyuncu kimliği). wings: sırttaki kanat modeli ("" yok;
     * yüklenmemişse kanatsız çizilir).
     */
    fun actor(actor: String, ch0: String, weapon: String, anim: Int, t: Float, yaw: Float, pxPerM: Float, quality: Int, flags: Int = 0,
              wings: String = ""): Frame? {
        if (!ready) return null
        if (ch0 !in names) { ensure(ch0); return null }
        if (wings.isNotEmpty() && wings !in names) ensure(wings)
        val ch = if (wings.isNotEmpty() && wings in names) "$ch0+$wings" else ch0
        // kombo uzunluğu zenvex_r3d anim::combo_len ile aynı olmalı (önbellek anahtarı vuruş sırasını buna göre sarar)
        val stages = comboLen(weapon)
        val tq = quantize(anim, t, ch0, stages)
        val yb = yawBucket(yaw)
        val sc = scaleBucket(pxPerM, quality)
        val ssaa = aa(quality, sc)
        fun key(tt: Float) = "a|$ch|$weapon|$anim|$tt|$yb|$sc|$ssaa|$flags"
        fun params(tt: Float) = floatArrayOf(anim.toFloat(), tt, 1f, yb * 11.25f, 22f, sc, ssaa.toFloat(), flags.toFloat())
        val fr = request(key(tq), actor, false, ch, weapon, params(tq))
        // döngüde sıradaki iki kare (yürürken/koşarken ilk turda takılma olmasın)
        val (cycle, steps) = loopOf(anim, ch0)
        if (cycle > 0f) for (i in 1..2) {
            val tn = quantize(anim, tq + i * cycle / steps, ch0, stages)
            prefetch(key(tn), false, ch, weapon, params(tn))
        }
        return fr
    }

    /**
     * Araç karesi. V20: dönüşte akıcılık için yön başına az kare: sarsıntı çizimde 2B kaydırmadır (eskiden anahtardaydı
     * ve her karede değiştiği için dönerken neredeyse hiç kare önbellekte olmuyor, eski yön gösterilip sıçrıyordu),
     * tekerlek 4 evre, eğim 3 basamak. [turn]: dönüş yönü (−1/0/1); o yöndeki komşu yönler önceden çizilir.
     */
    fun vehicle(actor: String, name: String, rider: String, yaw: Float, wheel: Float, @Suppress("UNUSED_PARAMETER") bounce: Float, tilt: Float,
                riderT: Float, pxPerM: Float, quality: Int, turn: Int = 0): Frame? {
        if (!ready) return null
        if (name !in names) { ensure(name); return null }
        val yb = yawBucket(yaw)
        val sc = scaleBucket(pxPerM, quality)
        val wq = ((wheel / 90f).roundToInt() % 4) * 90f
        val tq = (tilt / 3f).roundToInt().coerceIn(-1, 1) * 3f
        val ssaa = aa(quality, sc)
        fun key(b: Int) = "v|$name|$rider|$b|$sc|$wq|$tq|$ssaa"
        fun params(b: Int) = floatArrayOf(b * 11.25f, 22f, sc, wq, 0f, tq, 0f, ssaa.toFloat())
        val fr = request(key(yb), actor, true, name, rider, params(yb))
        // dönerken gidilen yöndeki iki yön, düz giderken iki yan yön önceden (önbellekte hazır olsun)
        val ahead = if (turn != 0) listOf(turn, turn * 2) else listOf(1, -1)
        for (d in ahead) { val b = ((yb + d) % 32 + 32) % 32; prefetch(key(b), true, name, rider, params(b)) }
        return fr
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
    private val pages = java.util.concurrent.ConcurrentHashMap<Int, Bitmap>()
    /** sayfanın son kullanıldığı an (ms, [tick] ile ilerler); [trim] uzun süre kullanılmayanları boşaltır */
    private var lastUse = LongArray(0)
    @Volatile private var now = 0L
    private val pageGroup = HashMap<Int, String>()
    private val groups = HashMap<String, IntArray>()
    private val sprites = HashMap<String, Sprite>()
    private val attach = manifest.optJSONObject("attach") ?: JSONObject()
    // Sayfalar GPU belleğinde (HARDWARE) tutulur: Java yığınını doldurmaz, donanım tuvalinde doğrudan çizilir.
    private val opts = BitmapFactory.Options().apply { inPreferredConfig = if (android.os.Build.VERSION.SDK_INT >= 26) Bitmap.Config.HARDWARE else Bitmap.Config.ARGB_8888; inScaled = false }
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
        lastUse = LongArray(pageFiles.size)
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

    /** Sayfayı (gerekirse yükleyerek) döndürür. */
    fun page(i: Int): Bitmap? {
        if (i in lastUse.indices) lastUse[i] = now
        return pages[i] ?: synchronized(pages) {
            pages[i] ?: runCatching {
                am.open("Atlas/" + pageFiles[i]).use { BitmapFactory.decodeStream(it, null, opts) }
            }.getOrNull()?.also { pages[i] = it }
        }
    }

    /** Oyun döngüsü her karede çağırır (sayfa kullanım saati) */
    fun tick(ms: Long) { now = ms }

    /**
     * [idleMs] süredir çizilmeyen yaratık/kahraman sayfalarını GPU belleğinden boşaltır (görünürse yeniden yüklenir).
     * Eskiden hiç boşaltılmıyordu: bölgeler gezildikçe karşılaşılan her yaratığın sayfası birikiyordu (tümü ~277 MB).
     * Dünya, eşya, NPC, araç, bölge ve efekt sayfaları hep kalır.
     */
    fun trim(idleMs: Long) {
        synchronized(pages) {
            for ((i, b) in pages) {
                if (pageGroup[i] in KEEP) continue
                if (now - lastUse.getOrElse(i) { 0L } > idleMs) { pages.remove(i); b.recycle() }
            }
        }
    }

    fun preload(group: String) { groups[group]?.forEach { page(it) } }

    fun unload(group: String) {
        synchronized(pages) { groups[group]?.forEach { pages.remove(it)?.recycle() } }
    }

    fun loadedGroups(): Set<String> = synchronized(pages) { pages.keys.mapNotNull { pageGroup[it] }.toSet() }

    /** Çapa noktasına göre ek nokta (rhand, head, ...) — px, ölçeksiz */
    fun attach(actor: String, key: String, point: String): FloatArray? {
        val a = attach.optJSONObject(actor)?.optJSONObject(key)?.optJSONArray(point) ?: return null
        return floatArrayOf(a.getDouble(0).toFloat(), a.getDouble(1).toFloat())
    }

    /** Çapaya göre iki nokta (ör. kahraman karesinde silahın kabza ve ucu: "w_katana") — px, ölçeksiz [x0, y0, x1, y1] */
    fun attach4(actor: String, key: String, point: String): FloatArray? {
        val a = attach.optJSONObject(actor)?.optJSONObject(key)?.optJSONArray(point) ?: return null
        if (a.length() < 4) return null
        return FloatArray(4) { a.getDouble(it).toFloat() }
    }

    /** Etkinlik silahının elde tutma verisi: [kabza x, kabza y, uç x, uç y, boy katsayısı] (doku pikseli) */
    fun evWeapon(id: String): FloatArray? {
        val o = attach.optJSONObject("w/ev")?.optJSONObject(id) ?: return null
        val g = o.getJSONArray("grip"); val t = o.getJSONArray("tip")
        return floatArrayOf(g.getDouble(0).toFloat(), g.getDouble(1).toFloat(), t.getDouble(0).toFloat(), t.getDouble(1).toFloat(), o.optDouble("len", 1.0).toFloat())
    }

    private val dst = RectF()

    /** (x, y) ekran noktası çapaya gelecek şekilde çizer. */
    fun draw(c: Canvas, sp: Sprite, x: Float, y: Float, scale0: Float, paint: Paint?, flipX: Boolean = false) {
        val bmp = page(sp.page) ?: return
        val scale = scale0 * sp.k
        val l = x - sp.ax * scale
        val t = y - sp.ay * scale
        dst.set(l, t, l + sp.w * scale, t + sp.h * scale)
        if (flipX) {
            c.save(); c.scale(-1f, 1f, x, y); c.drawBitmap(bmp, sp.src, dst, paint); c.restore()
        } else c.drawBitmap(bmp, sp.src, dst, paint)
    }

    /**
     * Yazılımsal tuvale çizim (ekran dışı resimler, ör. bölge haritası): asıl sayfalar GPU'da (HARDWARE) olduğundan
     * yazılımsal tuvale çizilemez (Android hata verir); sayfanın yazılımsal kopyası kullanılır.
     */
    fun drawSoft(c: Canvas, sp: Sprite, x: Float, y: Float, scale0: Float, paint: Paint?) = synchronized(softPages) {
        val bmp = softPages[sp.page] ?: runCatching { am.open("Atlas/" + pageFiles[sp.page]).use { BitmapFactory.decodeStream(it, null, softOpts) } }
            .getOrNull()?.also { softPages[sp.page] = it } ?: return@synchronized
        val scale = scale0 * sp.k
        val l = x - sp.ax * scale
        val t = y - sp.ay * scale
        dst.set(l, t, l + sp.w * scale, t + sp.h * scale)
        c.drawBitmap(bmp, sp.src, dst, paint)
    }

    /** Görseli bir kutuya sığdırarak çizer (arayüz ikonları). */
    fun drawFit(c: Canvas, sp: Sprite, box: RectF, paint: Paint?) {
        val bmp = page(sp.page) ?: return
        val s = minOf(box.width() / sp.w, box.height() / sp.h)
        val w = sp.w * s; val h = sp.h * s
        dst.set(box.centerX() - w / 2, box.centerY() - h / 2, box.centerX() + w / 2, box.centerY() + h / 2)
        c.drawBitmap(bmp, sp.src, dst, paint)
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

    /** Arayüz için yazılımsal sayfa önbelleği (en fazla 6 sayfa). */
    private val softPages = object : LinkedHashMap<Int, Bitmap>(8, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Int, Bitmap>): Boolean {
            if (size > 6) { eldest.value.recycle(); return true }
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

/** Görseli henüz çizilmemiş V11 eşyaları: kendi simgesi atlasa girene dek yakın bir simge (istemler: Documents/Art_List.md) */
private val ITEM_STANDIN = mapOf(
    "i/t_axe_stone" to "i/stone", "i/t_axe_iron" to "i/w_knife", "i/t_pick_stone" to "i/stone", "i/t_pick_iron" to "i/scrap",
    "i/v_wheel" to "i/gear", "i/v_engine" to "i/electronics", "i/v_frame_moto" to "i/scrap", "i/v_frame_car" to "i/scrap",
    "i/veh_moto" to "i/rusty_key", "i/veh_car" to "i/rusty_key",
)

/**
 * Elmas Sandığı kaplamaları: karakter ve araç renk/ışık dönüşümü (renk matrisi) + efsanevilerde parçacık izi.
 * Sahiplik sunucuda tutulur (zx_skins); oturum başında eşitlenir. Sandık zarı sunucuda atılır (zx_crate_open).
 */
object Skins {
    /** giyili kaplamalar (GameView her karede okur) */
    @Volatile var char = ""
    @Volatile var vehicle = ""
    /** sırttaki 3B kanat (kozmetik kimliği = model adı) */
    @Volatile var wings = ""
    @Volatile var pity = 50

    /** 4×5 renk matrisi (Android ColorMatrix sırası). Karakter: alfa korunur, renk kaydırılır. */
    fun matrix(id: String): FloatArray? = when (id) {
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
        else -> Seasons.number(id).takeIf { it > 0 }?.let { seasonMatrix(Seasons.theme(it).color) }
    }

    /** Sezon bileti kaplaması: zırhı/boyayı sezonun ana rengine çeker, parlak yerler rengini korur */
    private fun seasonMatrix(rgb: Int): FloatArray {
        val r = ((rgb shr 16) and 0xFF) / 255f; val g = ((rgb shr 8) and 0xFF) / 255f; val b = (rgb and 0xFF) / 255f
        fun k(c: Float) = 0.5f + 0.95f * c
        fun o(c: Float) = (c - 0.45f) * 46f
        return m(k(r), k(g), k(b), o(r), o(g), o(b), 0.45f)
    }

    /**
     * Önce `desat` oranında griye çeker (kaplama rengi baskın olsun), sonra kanal çarpanı + kaydırma uygular.
     */
    private fun m(r: Float, g: Float, b: Float, ro: Float, go: Float, bo: Float, desat: Float): FloatArray {
        val lr = 0.299f * desat; val lg = 0.587f * desat; val lb = 0.114f * desat
        val k = 1f - desat
        return floatArrayOf(
            (k + lr) * r, lg * r, lb * r, 0f, ro,
            lr * g, (k + lg) * g, lb * g, 0f, go,
            lr * b, lg * b, (k + lb) * b, 0f, bo,
            0f, 0f, 0f, 1f, 0f,
        )
    }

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
    fun sync() = Supa.rpc("zx_skins", Account.authJson()) { r ->
        r.onSuccess { body ->
            val o = runCatching { JSONObject(body) }.getOrNull() ?: return@onSuccess
            pity = o.optInt("pity", 50)
            GameSession.cmdNoSave("skins_sync", "owned" to (o.optJSONArray("owned") ?: JSONArray()))
            refresh()
        }
    }

    fun equip(id: String, kind: String): GameSession.Reply {
        val r = GameSession.cmd("skin_equip", "id" to id, "kind" to kind)
        refresh(); Online.retrack()
        return r
    }

    /** Sandık aç: önce son durum kaydedilir, zar sunucuda atılır, sonuç yerelde uygulanıp hemen kaydedilir. */
    fun open(n: Int, price: Int, gems: Int, done: (List<String>?) -> Unit) {
        if (gems < price) { Toaster.show("$price Elmas Gerekli", false); done(null); return }
        GameSession.save(cloud = true) { ok ->
            if (!ok) { Toaster.show("Sunucuya Ulaşılamadı", false); done(null); return@save }
            Supa.rpc("zx_crate_open", Account.authJson().put("p_sid", Session.sid).put("p_n", n)) { r ->
                r.onSuccess { body ->
                    val o = JSONObject(body)
                    val arr = o.optJSONArray("rewards") ?: JSONArray()
                    pity = o.optInt("pity", pity)
                    GameSession.cmdNoSave("crate_apply", "cost" to o.optInt("cost"), "rewards" to arr)
                    GameSession.save(cloud = true)
                    done(List(arr.length()) { arr.optString(it) })
                }.onFailure { Toaster.show(it.message ?: "Hata", false); done(null) }
            }
        }
    }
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
