package com.zenvex.online.game

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.os.Build
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.util.Log
import android.view.MotionEvent
import android.view.SurfaceHolder
import android.view.SurfaceView
import androidx.core.content.res.ResourcesCompat
import com.zenvex.online.R
import com.zenvex.online.ui.MapArea
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import org.json.JSONArray
import org.json.JSONObject

/** Oyun ekranından Compose katmanına çağrılar. */
interface GameUi {
    fun onDeath()
    fun onOpen(panel: String)
    fun onToast(msg: String, warn: Boolean = false)
    fun onLevelUp(level: Int)
}

/** Dünya lobide ve oyunda aynı yüzeydir; olaylar yalnız oyun ekranı açıkken bir yere gider */
class GameEvents : GameUi {
    @Volatile var target: GameUi? = null
    override fun onDeath() { target?.onDeath() }
    override fun onOpen(panel: String) { target?.onOpen(panel) }
    override fun onToast(msg: String, warn: Boolean) { target?.onToast(msg, warn) }
    override fun onLevelUp(level: Int) { target?.onLevelUp(level) }
}

private const val CLAN_COLOR = 0xFFF6E05A.toInt()
/** Rust ZKind sırası */
private const val Z_TANK = 5
private const val Z_TITAN = 7
/** rust Combat.rs D_PET */
private const val D_PET = 8
/** rust Bases.rs: devlet üssü askeri, helikopter, üs bayrağı */
private const val D_SOLDIER = 10
private const val D_HELI = 11
private const val D_FLAG = 12


/**
 * Oyun ekranı: Rust'ın y-sıralı çizim listesini yüksek çözünürlüklü atlaslardan çizer.
 * Zemin Rust'ta piksel piksel harmanlanır ve parçalar halinde önbelleğe alınır.
 * Joystickler ve hızlı tuşlar (yetenek, silah, araç, etkileşim) çoklu dokunuş için tuvalde çizilir.
 */
@SuppressLint("ViewConstructor")
/** Bu kadar seviye altındaki yaratıktan XP gelmez (Rust: progress::XP_LEVEL_GAP ile aynı) */
const val XP_LEVEL_GAP = 10

/** duyuru afişinin ekranda kalma süresi (sn) */
private const val BANNER_DUR = 2.6f

/**
 * Oyun karesinin çizim izni. Ana ekrana dönülünce sistem yüzeyi geri alır; o anda süren bir kare Android 17'de uygulamayı
 * kapatıyordu. [pause] yeni kareyi durdurur ve süren karenin bitmesini bekler.
 */
object Frames {
    private val lock = Any()
    @Volatile var active = true; private set

    fun pause() { active = false; synchronized(lock) {} }
    fun resume() { active = true }
    fun draw(block: () -> Unit) = synchronized(lock) { if (active) block() }
}

/**
 * Ekranın üst ortası tek düzen: bölge adı → bağlamsal panel (boss çubuğu, üs kartı ya da etkinlik afişi; aynı anda yalnız
 * biri) → duyuru afişi. Compose tarafı (etkinlik afişi) burayı okur; boss/üs varken afiş gizlenir.
 */
object HudLayout {
    /** boss çubuğu ya da üs kartı üst ortada (etkinlik afişi gösterilmez) */
    @Volatile var topBusy = false
    /** etkinlik afişi görünüyor (Compose yazar; duyuru afişi onun altına iner) */
    @Volatile var eventShown = false
    /** alt orta cepler satırı ve çanta tuşunun ekran dikdörtgenleri (l, t, r, b; Compose yazar, kontrol rehberi okur) */
    @Volatile var pocketRow = FloatArray(4)
    @Volatile var bagBtn = FloatArray(4)
    /** altın ve elmas kapsülünün sol kenarı (Compose yazar): patron çubuğu oraya varmadan biter */
    @Volatile var pillLeft = 0f
    /** taşınabilen tuşların arayüz pikselindeki kutuları (sol, üst, sağ, alt): yerleşim düzenleyicisi okur */
    val parts = java.util.concurrent.ConcurrentHashMap<String, FloatArray>()
    /** Ayarlar'dan rehberi yeniden göster */
    @Volatile var guideReplay = false
    /** kontrol rehberi: GameView istenip istenmediğini ve denetim konumlarını yazar (mx,my,r, ax,ay,r, takla, radar) */
    @Volatile var guideWanted = false
    @Volatile var guideTargets = FloatArray(12)
    @Volatile var guideSurface = floatArrayOf(1f, 1f)
    /** öğretici balonu: metin (boşsa yok), görünürlük (0..1), üst kenarın ekran yüksekliğine oranı, konuşan Komutan Diana mı */
    @Volatile var tutMsg = ""
    @Volatile var tutAlpha = 0f
    @Volatile var tutTop = 0.1f
    @Volatile var tutDiana = false
}

/** kamp ateşinin yeri (World.rs CAMP) */
/** kenarı doğal engelle kapalı, elle tasarlanmış bölgeler (Region.rs) */
private val ROOTED = setOf(0, 9)
private const val STAGE_X = 180f * 64f

/** Balıkçının oltası: üç kez usulca sallanır, sonra balık iki kez yoklar */
/** Asker ve keskin nişancının adımları: yandan ve sırttan sekizer kare */
private val SOLDIER_STEP = Array(8) { "npc/soldier_step_$it" }
private val SOLDIER_UP = Array(8) { "npc/soldier_back_step_$it" }
private val SNIPER_STEP = Array(8) { "npc/sniper_step_$it" }
private val SNIPER_UP = Array(8) { "npc/sniper_back_step_$it" }
private val ROD = intArrayOf(0, 1, 2, 3, 4, 5, 6, 7, 0, 1, 2, 3, 4, 5, 6, 7, 0, 1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 8, 9, 10, 11)
private const val STAGE_Y = 300f * 64f

/** ekrandaki 2B parçacık üst sınırı (toz, kıvılcım, duman, parça) */
private const val MAX_PARTICLES = 1600

class GameView(context: Context, private val ui: GameUi) : SurfaceView(context), SurfaceHolder.Callback {
    private val atlas = Atlas.get(context)
    @Volatile var paused = false
    /** tam ekran pencere oyunu örtüyor: dünya işler, sahne çizilmez (20 Hz) */
    @Volatile var covered = false
    /** lobi: kampın canlı görüntüsü. Dünya ilerlemez, gösterge çizilmez, kahraman ateşin başında durur; kapanınca kamera oyuncuya süzülür */
    @Volatile var stage = false
    @Volatile var localName: String = ""
    @Volatile var localClan: String = ""
    @Volatile var serverTitle: String = ""

    // ------------------------------------------------------------------ dünya tabloları
    private val blazeIndex: Int
    private val staticNames: Array<String>
    private val staticSprites: Array<Sprite?>
    /** dört mevsimi ayrı çizilmiş ağaçlar: ilkbahar, yaz, sonbahar, kış (öbürlerinde null, yeşili boyayla döner) */
    private val staticTurns: Array<Array<Sprite?>?>
    private val scenery: Scenery
    private val fallIndex: Int
    private val portalIndex: Int
    private val staticGreen: FloatArray
    private val staticCover: FloatArray
    /** karı üstüne değil her yanına tutan: ot, çiçek, yere yatık parça */
    private val staticSoft: BooleanArray
    private val staticBroad: BooleanArray
    /** Ağacın dökülen yaprağı ve kopan dalı; ağaç olmayanda boş */
    private val staticFoliage: Array<Foliage?>
    /** kendi parlayan yeri olan ve yere yatık duran (gölgesiz) nesneler */
    private val staticGlow: BooleanArray
    private val staticFlat: BooleanArray
    /** üstünde yürünen köprü ve iskele: oyuncunun önünde sayılmaz, saydamlaşmaz */
    private val staticDeck: BooleanArray
    private val nature = Nature()
    private val plantInk = Ink()
    private val zombieSprite: Array<String>
    private val zombieName: Array<String>
    /** V13 bölge yaratıkları: görsel kimliği ve adı (zombi tür alanı = temel tür + 8 × (indeks + 1)) */
    private val speciesId: Array<String>
    private val speciesName: Array<String>
    /** bölge patronları: ad, gövde büyüklüğü, renk */
    private val lordName: Array<String>
    private val lordScale: FloatArray
    private val lordColor: IntArray
    private val lordArt: Array<String>
    private val zombieColor: IntArray
    private val weaponSprites: Array<String>
    /** silah dizini → çizim adı ("" yumruk) */
    private val weaponFigures: Array<String>
    /** etkinlik silahları (ev_<etkinlik>_weapon): elde w/ev_<etkinlik> çizilir, animasyon katana / bıçak karelerinden */
    private val evWeapons: Array<String?>
    private val itemIds: Array<String>
    private val itemSprites: Array<Sprite?>
    private val zones: Array<String>
    private val mapPx: Float
    private val tile: Float
    /** V12 bölgeler (ayrı haritalar): bulunulan bölgenin dışı karanlık */
    private val areas: List<com.zenvex.online.ui.MapArea>

    init {
        holder.addCallback(this)
        // tuş almaz: odak hep arayüzde kalır, dış klavye ya da oyun kolu bağlıyken sahnenin üstüne gri seçim boyası sürülmez
        isFocusable = false
        val w = GameSession.world()
        FishArt.load(w)
        val n = w.getJSONArray("names")
        staticNames = Array(n.length()) { n.getString(it) }
        // küçük çam ve tek huş, dört mevsimi çizilmiş kardeşlerinin çizimiyle durur
        val drawn = Array(n.length()) { "s/" + when (staticNames[it]) { "birch0" -> "birch1"; "pine0" -> "pine1"; else -> staticNames[it] } }
        staticSprites = Array(n.length()) { atlas[drawn[it]] }
        staticTurns = Array(n.length()) { i -> if (atlas.has(drawn[i] + "_winter")) arrayOf(atlas[drawn[i] + "_spring"], staticSprites[i], atlas[drawn[i] + "_autumn"], atlas[drawn[i] + "_winter"]) else null }
        staticFoliage = Array(n.length()) { Foliage.of(staticNames[it], atlas) }
        nature.atlas = atlas
        // mevsim: hangi görselin yeşili döner, hangisi kar tutar
        staticGreen = FloatArray(n.length()) { i -> val s = staticNames[i]; when {
            staticTurns[i] != null -> 0f
            s.startsWith("pine") -> 0.14f
            s.startsWith("oak") || s.startsWith("birch") || s.startsWith("bush") || s.startsWith("grass") || s.startsWith("reeds") || s == "moss_tree" -> 1f
            s == "waterfall" || s.startsWith("d_forest") || s.startsWith("d_bswamp") || s.startsWith("d_home") || s.startsWith("d_city") -> 0.85f
            else -> 0f
        } }
        staticCover = FloatArray(n.length()) { i -> val s = staticNames[i]; when {
            s == "campfire" || s == "lamp" || s.startsWith("root_gate") || s.startsWith("night_door") || s == "stove" || s.startsWith("snow") || s.contains("harbor") || s.contains("desert") -> 0f
            s.startsWith("grass") || s.startsWith("flower") || s.startsWith("reeds") -> 0.8f
            else -> 0.92f
        } }
        val flat = setOf("helipad", "toxic_puddle", "front_crater", "front_trench", "d_front_0", "d_front_6", "d_home_0", "lake_plants", "lake_boat", "waterfall", "bridge_across", "bridge_along")
        staticSoft = BooleanArray(n.length()) { i -> val s = staticNames[i]; staticTurns[i] != null || s.startsWith("grass") || s.startsWith("flower") || s.startsWith("reeds") || s in flat }
        scenery = Scenery(staticNames)
        fallIndex = staticNames.indexOf("waterfall")
        portalIndex = staticNames.indexOf("root_gate")
        blazeIndex = staticNames.indexOf("blaze")
        staticBroad = BooleanArray(n.length()) { i -> val s = staticNames[i]; s.startsWith("oak") || s.startsWith("birch") || s == "willow" }
        staticGlow = BooleanArray(n.length()) { atlas.glows("s/" + staticNames[it]) }
        staticFlat = BooleanArray(n.length()) { staticNames[it] in flat }
        staticDeck = BooleanArray(n.length()) { staticNames[it].startsWith("bridge_") || staticNames[it] == "lake_pier" }
        val z = w.getJSONArray("zombies")
        zombieName = Array(z.length()) { z.getJSONArray(it).getString(0) }
        zombieSprite = Array(z.length()) { z.getJSONArray(it).getString(1) }
        val spj = w.optJSONArray("species") ?: org.json.JSONArray()
        speciesId = Array(spj.length()) { spj.getJSONArray(it).getString(0) }
        speciesName = Array(spj.length()) { spj.getJSONArray(it).getString(1) }
        val lords = w.getJSONArray("bosses")
        lordName = Array(lords.length()) { lords.getJSONArray(it).getString(0) }
        lordScale = FloatArray(lords.length()) { lords.getJSONArray(it).getDouble(1).toFloat() }
        lordColor = IntArray(lords.length()) { lords.getJSONArray(it).getInt(2) or 0xFF000000.toInt() }
        lordArt = Array(lords.length()) { "b/" + lords.getJSONArray(it).getString(3) }
        zombieColor = IntArray(z.length()) { z.getJSONArray(it).getLong(2).toInt() }
        val wp = w.getJSONArray("weapons")
        weaponSprites = Array(wp.length()) { wp.getJSONArray(it).getString(1) }
        weaponFigures = Array(wp.length()) { Figures.itemFigure(wp.getJSONArray(it).getString(0)) }
        evWeapons = Array(wp.length()) { i -> wp.getJSONArray(i).getString(0).takeIf { it.startsWith("ev_") }?.removePrefix("ev_")?.removeSuffix("_weapon") }
        val it2 = w.getJSONArray("items")
        itemIds = Array(it2.length()) { it2.getJSONArray(it).getString(0) }
        itemSprites = Array(itemIds.size) { atlas["i/" + itemIds[it]] ?: atlas["s/" + itemIds[it]] }
        val zs = w.getJSONArray("zones")
        zones = Array(zs.length()) { zs.getJSONArray(it).getString(0) }
        mapPx = w.getDouble("map_px").toFloat()
        tile = w.optDouble("tile", 64.0).toFloat()
        areas = com.zenvex.online.ui.mapAreas(w)
        atlas.preload("world"); atlas.preload("items"); atlas.preload("npcs")
    }

    // ------------------------------------------------------------------ boyalar
    private val baseDensity = resources.displayMetrics.density
    /** çizim yüzeyi küçültüldüğünde (çözünürlük ayarı) arayüz ölçüsü yüzeyle birlikte küçülür */
    private var density = baseDensity
    /** dokunma koordinatı → yüzey koordinatı çarpanı */
    private var touchK = 1f
    private var appliedRes = -1
    private val bmpPaint = Ink()
    /** piksel sanat (kahraman): yumuşatmasız, keskin pikseller */
    private val pixelPaint = Ink(smooth = false)
    private val alphaPaint = Ink()
    /** İsabet parlaması: ilk karede güçlü, hemen söner; gövdenin çizgileri altında görünür kalır */
    private val flashPaint = Ink()
    private fun struck(k: Float): Ink { flashPaint.tint = ((0x24 + 0x5C * k * k).toInt() shl 24) or 0xFFF0DC; return flashPaint }
    private val tintPaint = Ink()
    private val fill = Ink()
    private val stroke = Ink(line = true)
    private val fontBold: Typeface = ResourcesCompat.getFont(context, R.font.pixel) ?: Typeface.DEFAULT_BOLD
    private val fontDisplay: Typeface = ResourcesCompat.getFont(context, R.font.pixel) ?: Typeface.DEFAULT_BOLD
    private val text = Ink().apply { typeface = fontBold; color = Color.WHITE }
    private val textStroke = Ink().apply {
        typeface = fontBold; color = 0xE0101418.toInt(); line = true
    }
    private val lightPaint = Ink()
    private val rect = RectF()
    private val path = Outline()

    // ------------------------------------------------------------------ zemin parçaları
    // Zemin parçaları arka planda, zeminin kopyasından çizilir (zx-ground): oyunun kilidini beklemez ve tutmaz; oyun
    // döngüsü yeni parça beklemez (yeni bölgeye girerken eskiden kare başına 4 parça eşzamanlı çizilip takılma yapıyordu).
    // Görünen parçalar önce, sonra görüşün bir parça çevresi ve gidiş yönündeki iki parça önceden hazırlanır.
    private val CH = 256
    private val chunkPx = IntArray(CH * CH)
    /** ekran kartındaki zemin sayfaları: her sayfada 8×8 parça; yer kalmayınca en uzun süredir görünmeyen parçanın yeri kullanılır */
    private val groundPages = ArrayList<Texture>()
    private val chunks = LinkedHashMap<Long, Texture>(128, 0.75f, true)
    private val freeSlots = ArrayDeque<Texture>()
    /** çizilmiş, ekran kartına yüklenmeyi bekleyen parçalar (`chunks` kilidiyle) */
    private val freshChunks = HashMap<Long, Bitmap>()
    private val maxPages = run {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? android.app.ActivityManager
        if (am?.isLowRamDevice == true || (am?.memoryClass ?: 256) < 192) 1 else 2
    }

    /** zemin parçasının yüzey yönü arka planda hazırlanır (parça → yön) */
    private val reliefs = java.util.concurrent.ConcurrentHashMap<Bitmap, java.nio.ByteBuffer>()
    private val wholeChunk = intArrayOf(0, 0, CH, CH, 1)
    private fun placeChunk(c: Painter, key: Long, b: Bitmap): Texture {
        if (freeSlots.isEmpty() && groundPages.size < maxPages) {
            val page = c.sheet(CH * 8, Settings.current.relief); groundPages += page
            for (i in 0 until 64) freeSlots += Texture(page.id, CH * 8, CH * 8, i % 8 * CH, i / 8 * CH, CH, CH).also { it.relief = page.relief }
        }
        val slot = freeSlots.removeFirstOrNull() ?: chunks.entries.iterator().let { val old = it.next().value; it.remove(); old }
        c.fill(slot, b)
        if (slot.relief != 0) (reliefs.remove(b) ?: Relief.of(b, wholeChunk))?.let { c.fillRelief(slot, it) }
        b.recycle()
        chunks[key] = slot
        return slot
    }
    private val groundQ = java.util.concurrent.LinkedBlockingDeque<Long>()
    private val groundPending = HashSet<Long>()
    @Volatile private var groundEpoch = 0
    private var groundThread: Thread? = null
    private var groundReady = true
    private var lastCamCX = 0f; private var lastCamCY = 0f
    private var lastRunX = 0f; private var lastRunY = 0f

    /** en sade (yolu, suyu olmayan) zemin parçası: henüz çizilmemiş yerlerin örtüsü */
    @Volatile private var plainKey = Long.MIN_VALUE
    @Volatile private var plainness = Int.MAX_VALUE
    private fun judge(key: Long, px: IntArray) {
        // 16 karenin ortalama parlaklığı birbirinden ne kadar ayrılıyor; saydam (su) nokta varsa parça uygun değildir
        var low = 255; var high = 0
        for (gy in 0..3) for (gx in 0..3) {
            var sum = 0
            for (j in 0..7) for (i in 0..7) {
                val v = px[(gy * 64 + j * 8 + 3) * CH + gx * 64 + i * 8 + 3]
                if (v ushr 24 != 255) return
                sum += ((v shr 16 and 255) * 2 + (v shr 8 and 255) * 5 + (v and 255)) shr 3
            }
            low = min(low, sum shr 6); high = max(high, sum shr 6)
        }
        val gone = synchronized(chunks) { !chunks.containsKey(plainKey) && !freshChunks.containsKey(plainKey) }
        if (high - low < plainness || gone) { plainness = high - low; plainKey = key }
    }

    private fun chunkKey(cx: Int, cy: Int) = (cx.toLong() shl 32) or (cy.toLong() and 0xffffffffL)

    private fun startGroundWorker() {
        if (groundThread != null) return
        groundThread = Thread({
            val out = IntArray(CH * CH)
            // zemin kopyadan çizilir: oyun döngüsü kilidi tutarken işçi beklemez, parça çizilirken oyun takılmaz
            var land = 0L; var from = -1
            while (true) {
                val key = try { groundQ.takeFirst() } catch (_: InterruptedException) { Native.landFree(land); return@Thread }
                val epoch = groundEpoch
                if (epoch != from || land == 0L) {
                    Native.landFree(land)
                    land = synchronized(GameSession.lock) { if (GameSession.handle == 0L) 0L else Native.land(GameSession.handle) }
                    from = epoch
                }
                val b = if (land == 0L) null else try {
                    Native.renderLand(land, (key shr 32).toInt() * CH.toFloat(), key.toInt() * CH.toFloat(), 1f, CH, CH, out)
                    Bitmap.createBitmap(out, 0, CH, CH, CH, Bitmap.Config.ARGB_8888)
                } catch (_: Throwable) { null }
                if (b != null && Settings.current.relief) Relief.of(b, wholeChunk)?.let { reliefs[b] = it }
                synchronized(chunks) {
                    groundPending -= key
                    if (b != null && epoch == groundEpoch) freshChunks[key] = b
                }
                if (b != null && epoch == groundEpoch) judge(key, out)
                // dokular hazır değilken düşer; ilk başarılı parçada yeniden hazır (eskiden bir kez düşünce hiç düzelmiyordu:
                // ayrıntılı bölge haritası hiç çizilmiyor, mini harita ve büyük harita eski düz renkli dünya haritasında kalıyordu)
                if (epoch == groundEpoch) groundReady = b != null
            }
        }, "zx-ground").apply { isDaemon = true; priority = Thread.NORM_PRIORITY - 1; start() }
    }

    /** Parçayı kuyruğa ekler (önde: görünen, arkada: önceden yükleme); zaten varsa ya da sıradaysa bir şey yapmaz */
    private fun requestChunk(key: Long, urgent: Boolean) {
        synchronized(chunks) {
            if (chunks.containsKey(key) || freshChunks.containsKey(key)) return
            // önceden istenmiş ama artık görünen parça öne geçer
            if (!groundPending.add(key) && (!urgent || !groundQ.remove(key))) return
        }
        if (urgent) groundQ.addFirst(key) else groundQ.addLast(key)
        // sıra uzarsa en eski önceden yükleme istekleri düşer (görüş çoktan değişmiştir)
        while (groundQ.size > 24) groundQ.pollLast()?.let { k -> synchronized(chunks) { groundPending -= k } }
    }

    // ------------------------------------------------------------------ kamera
    private var camX = 0f
    private var camY = 0f
    private var scale = 1f
    private var viewW = 1f
    private var viewH = 1f
    private var shakeT = 0f
    private var shakeAmp = 0f
    /** Vuruş duraklaması: ağır ve kritik isabette oyun saniyenin birkaç yüzde biri yavaşlar (ekran sarsıntısı kapalıysa hiç) */
    private var hitStop = 0f
    /** tam zamanında takladan sonra ağır çekim */
    private var slowT = 0f
    private var chargedAt = -9f
    private var charge = 0f
    /** Ateşin geri tepmesi: kamera atışın tersine kayar, hemen döner (dp) */
    private var kickX = 0f
    private var kickY = 0f
    private var sw = 1
    private var sh = 1

    // ------------------------------------------------------------------ arabellekler
    private val drawBuf = FloatArray(Native.STRIDE * 5000)
    private var drawN = 0
    private val viewArr = FloatArray(5)
    private val inputArr = FloatArray(6)
    private val hud = FloatArray(Native.HUD_SIZE)
    private val radarBuf = FloatArray(3 * 320)
    private var radarN = 0
    private val remoteBuf = FloatArray(Native.REMOTE_STRIDE * 32)

    // ------------------------------------------------------------------ dokunma
    private inner class Stick {
        var pointer = -1
        var cx = 0f; var cy = 0f; var x = 0f; var y = 0f
        var homeX = 0f; var homeY = 0f
        /** çemberin yarıçapı */
        var r = 70f
        var vx = 0f; var vy = 0f
        val active get() = pointer >= 0
    }
    private val moveStick = Stick()
    private val atkStick = Stick()
    private var lastAtkX = 0f
    private var lastAtkY = 1f
    private var stickR = 70f

    private class Btn(val id: String) {
        val r = RectF()
        var visible = true
        var pressed = -1
        var flash = 0f
    }
    private val btnAbility = Btn("ability")
    private val btnWeapon = Btn("weapon")
    private var pvpSyncT = 0f
    private val btnReload = Btn("reload")
    private val btnVehicle = Btn("vehicle")
    private val btnInteract = Btn("interact")
    private val btnTrade = Btn("trade")
    private val btnRide = Btn("ride")
    private val btnFish = Btn("fish")
    private val angler = Angler { c, s, x, y, size, color -> drawText(c, s, x, y, size, color, true) }
    @Volatile private var rideUid: String? = null
    private var nearCache: Online.Near? = null
    private var abilityCdMax = 5f
    private val buttons = listOf(btnAbility, btnWeapon, btnReload, btnVehicle, btnInteract, btnTrade, btnRide, btnFish)

    // ------------------------------------------------------------------ efektler
    private class Floater(var x: Float, var y: Float, val text: String, val color: Int, val size: Float, var life: Float = 1.2f, val max: Float = 1.2f,
                          val vx: Float = 0f, val crit: Boolean = false, val sum: Int = 0, val hits: Int = 0, val baseX: Float = 0f, val baseY: Float = 0f)
    /**
     * Parçacık türleri (hepsi FxTex dokusuyla çizilir): 0 kırık parça (yerçekimi, döner) · 1 toz/duman bulutu (büyür, söner) ·
     * 3 parıltı (dört köşeli yıldız, toplamalı) · 4 piksel kıvılcım · 6 alev dili (toplamalı, yükselir, savrulur)
     */
    private class Particle(
        var x: Float, var y: Float, var z: Float, var vx: Float, var vy: Float, var vz: Float,
        var life: Float, val max: Float, val color: Int, val size: Float, val kind: Int,
        val seed: Float = Math.random().toFloat(),
        /** varlıkların altına çizilir (araç ekranda aşağı giderken arkasında kalan duman ve parçalar) */
        val under: Boolean = false,
    )
    private class Light(val x: Float, val y: Float, val r: Float, val color: Int, var life: Float, val max: Float)
    private class Tracer(val x1: Float, val y1: Float, val x2: Float, val y2: Float, val color: Int, var life: Float, val width: Float)
    /** Uçan yazılar: az önce çıkanla aynı yere düşen, onun üstüne yerleşir; birbirini örtmezler */
    private val floaters = object : ArrayList<Floater>() {
        override fun add(element: Floater): Boolean {
            repeat(6) {
                val hit = any { it.max - it.life < 0.7f && abs(it.y - element.y) < (it.size + element.size) * 0.55f &&
                    abs(it.x - element.x) < (it.text.length * it.size + element.text.length * element.size) * 0.3f }
                if (!hit) return super.add(element)
                element.y -= 26f
            }
            return super.add(element)
        }
    }
    /** Yeni parçacıklar efekt yoğunluğuna göre seyreltilir (düşük kalitede gerçekten az parçacık) */
    private class PList : ArrayList<Particle>(1024) {
        override fun add(element: Particle): Boolean {
            val k = Settings.current.fxScale
            if (k < 1f && Math.random() > k) return false
            // üst sınır: kalabalık çatışmada liste sınırsız büyümesin (ekranda zaten seçilmez; çizim ve güncelleme sabit kalır)
            if (size >= MAX_PARTICLES) return false
            return super.add(element)
        }
    }
    private val particles = PList()
    private val flashes = ArrayList<Light>()
    private val tracers = ArrayList<Tracer>()
    /** kule askerinin fırlattığı mızrak: (x1,y1)→(x2,y2) yay çizerek dur sn'de uçar */
    private class Spear(val x1: Float, val y1: Float, val x2: Float, val y2: Float, val dur: Float) { var t = 0f }
    private val spears = ArrayList<Spear>()
    /** V11 eğitim üssüne düşen bomba (x, y hedef; dur düşüş süresi) */
    private class Bomb(val x: Float, val y: Float, val dur: Float) { var t = 0f }
    private val bombs = ArrayList<Bomb>()
    /** takla art görüntüsü: kahramanın son karelerinden mor, sönen kopyalar */
    private class Ghost(val x: Float, val y: Float, val key: String, val flip: Boolean, var life: Float, val fr: Figures.Frame? = null)
    private val ghosts = ArrayList<Ghost>()
    private var ghostT = 0f
    private val ghostPaint = Ink(smooth = false).apply { tint = 0xFFB09AFF.toInt() }
    /** tanrıların yıldırımı: zikzak çizgi noktaları + ömür */
    private class Bolt(val x: Float, val y: Float, val pts: FloatArray) { var life = 0.45f }
    private val bolts = ArrayList<Bolt>()
    private var whiteFlash = 0f
    private var banner = ""
    private var bannerSub = ""
    private var bannerT = 0f
    private var bannerColor = Color.WHITE
    /** sıradaki afişler: aynı anda tek afiş, üst üste binmez (başlık, alt yazı, renk) */
    private val bannerQueue = ArrayDeque<Triple<String, String, Int>>()
    /** üst ortadaki bağlamsal panelin (boss, üs kartı, etkinlik afişi) alt kenarı: afiş ve öğretici balonu bunun altında */
    private var slotBottom = 0f
    private var vignetteRed = 0f
    private var fps = 0f
    private var autosaveT = 0f
    private var deepAsked = false
    private var deadNotified = false
    private var time = 0f
    private var lastLevel = -1
    private val chatLines = ArrayList<Pair<String, Float>>()

    private val vibrator: Vibrator? =
        if (Build.VERSION.SDK_INT >= 31) (context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator
        else @Suppress("DEPRECATION") (context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator)

    // ------------------------------------------------------------------ döngü
    private var thread: Thread? = null
    @Volatile private var running = false
    /** ilk kare ekranda: o ana kadar oyun ekranı yükleme örtüsünü tutar (siyah ekran görünmesin) */
    val drawn = androidx.compose.runtime.mutableStateOf(false)
    private var shownFor = 0f

    override fun surfaceCreated(h: SurfaceHolder) {
        running = true
        post { applyResolution() }
        thread = Thread(::loop, "zenvex-render").also { it.priority = Thread.MAX_PRIORITY; it.start() }
    }

    /** Çözünürlük ayarı: yüzey gerçekten küçük boyda açılır (GPU ölçekleyerek ekrana yayar), arayüz ölçüsü ve dokunma buna uyar. */
    private fun applyResolution() {
        val rs = Settings.current.renderScale
        appliedRes = Settings.current.resolution
        val vw = this.width; val vh = this.height
        if (vw <= 0 || vh <= 0) return
        if (rs >= 0.99f) holder.setSizeFromLayout() else holder.setFixedSize((vw * rs).toInt().coerceAtLeast(320), (vh * rs).toInt().coerceAtLeast(180))
    }

    override fun surfaceChanged(h: SurfaceHolder, format: Int, width: Int, height: Int) {
        sw = width; sh = height
        val vw = this.width
        touchK = if (vw > 0) width.toFloat() / vw else 1f
        density = baseDensity * touchK
        layoutControls(width, height)
        if (appliedRes != Settings.current.resolution) applyResolution()
    }

    override fun surfaceDestroyed(h: SurfaceHolder) {
        running = false
        thread?.join(3000)   // süren kare bitmeden yüzey geri verilmez
        thread = null
        Ambience.stop()
        GameSession.save()
    }

    /**
     * Oyun ekranı kapandı: zemin işçisi durur, parçalar bırakılır. Eskiden işçi sonsuza dek bekliyor, bu görünümü ve
     * çizilmiş zemin parçalarını bellekte tutuyordu (her lobiye dönüşte bir iş parçacığı ve onlarca MB birikiyordu).
     */
    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        screen?.close(); screen = null; painter?.close(); painter = null
        groundThread?.interrupt(); groundThread = null
        groundEpoch++
        groundQ.clear()
        synchronized(chunks) { freeSlots += chunks.values; chunks.clear(); freshChunks.clear(); groundPending.clear() }
    }

    private var placed: Settings? = null
    private fun part(name: String, l: Float, t: Float, r: Float, b: Float) { HudLayout.parts[name] = floatArrayOf(l / touchK, t / touchK, r / touchK, b / touchK) }

    private fun layoutControls(w: Int, h: Int) {
        val s = Settings.current
        placed = s
        stickR = 62 * density * s.joystickSize
        val m = stickR * 1.55f
        for ((st, id) in listOf(moveStick to "move", atkStick to "attack")) {
            val p = s.place(id); val onLeft = (st === moveStick) != s.leftHanded
            st.r = stickR * p.size
            st.homeX = (if (onLeft) m + 24 * density else w - m - 24 * density) + p.x * w; st.homeY = h - m * 0.92f + p.y * h
            part(id, st.homeX - st.r, st.homeY - st.r, st.homeX + st.r, st.homeY + st.r)
        }
        for (st in listOf(moveStick, atkStick)) if (!st.active) { st.cx = st.homeX; st.cy = st.homeY; st.x = st.cx; st.y = st.cy }
        // saldırı joystiğinin çevresinde tek yay: hepsi aynı uzaklıkta, komşular arasında boşluk kalacak açılarla
        // (en sık kullanılan takla en büyük, saldırı tuşunun hemen üstünde)
        val ax = atkStick.homeX; val ay = atkStick.homeY
        val d = density
        val ring = atkStick.r + 58 * d
        fun place(b: Btn, angDeg: Float, r: Float, rr: Float = ring) {
            val a = Math.toRadians(angDeg.toDouble())
            val sx = if (s.leftHanded) -1 else 1
            val cx = ax - sx * cos(a).toFloat() * rr
            val cy = ay - sin(a).toFloat() * rr
            b.r.set(cx - r, cy - r, cx + r, cy + r)
        }
        val roll = s.place("roll")
        place(btnAbility, 100f, 32 * d * roll.size)
        btnAbility.r.offset(roll.x * w, roll.y * h)
        btnAbility.r.let { part("roll", it.left, it.top, it.right, it.bottom) }
        place(btnWeapon, 140f, 28 * d)
        // şarjör: saldırı çemberinin dış kenarı ile takla arasında, ekran kenarına taşmadan (iç yay; başparmak saldırıdan
        // kaymadan ulaşır, taklayla ve saldırı çemberiyle çakışmaz)
        place(btnReload, 135f, 27 * d, atkStick.r + 36 * d)
        place(btnVehicle, 62f, 28 * d)
        place(btnInteract, 28f, 28 * d)
        place(btnTrade, -2f, 24 * d)
        place(btnRide, -30f, 24 * d)
        place(btnFish, 62f, 28 * d)
    }

    private var trimT = 0f

    private var screen: Screen? = null
    private var painter: Painter? = null

    /** Yüzeyi ekran kartına bağlar; bağlam kaybolduysa (uzun arka plan, sürücü hatası) her şeyi baştan kurar */
    private fun attach(): Painter? {
        for (attempt in 0..1) try {
            val s = screen ?: Screen().also { screen = it }
            if (s.attach(holder.surface)) return painter ?: Painter().also { painter = it }
            android.util.Log.e("zenvex", "çizim yüzeyi bağlanamadı")
            dropScreen()
        } catch (e: Exception) {
            android.util.Log.e("zenvex", "çizim yüzeyi açılamadı", e)
            quiet { dropScreen() }
        }
        return null
    }
    private fun dropScreen() {
        screen?.close(); screen = null
        painter?.close(); painter = null
        synchronized(chunks) { chunks.clear(); freeSlots.clear(); groundPages.clear() }
    }

    private fun loop() {
        var c = attach()
        var tried = SystemClock.uptimeMillis()
        var last = SystemClock.elapsedRealtimeNanos()
        var fpsAcc = 0f
        var fpsN = 0
        while (running) {
            val now = SystemClock.elapsedRealtimeNanos()
            // çok yavaş cihazda oyun ağır çekime düşmesin: kare gecikse de dünya gerçek süreyle ilerler
            val dt = ((now - last) / 1e9f).coerceIn(0f, 0.25f)
            last = now
            time += dt
            fpsAcc += dt; fpsN++
            if (fpsAcc >= 0.5f) { fps = fpsN / fpsAcc; fpsAcc = 0f; fpsN = 0 }
            // ekran kartı o an meşgulse yüzey açılmayabilir: ekran boş kalmaz, yarım saniyede bir yeniden denenir
            if (c == null && Frames.active && SystemClock.uptimeMillis() - tried > 500L) { c = attach(); tried = SystemClock.uptimeMillis() }
            try {
                if (Frames.active && c?.ready != false || Mode.online) update(dt)   // tek kişilik oyun arka planda ve hazırlıkta ilerlemez
                val guncel = SystemClock.elapsedRealtimeNanos()
                // atlas: kullanım saati; 5 sn'de bir 45 sn'dir görünmeyen yaratık sayfaları boşaltılır
                Thermal.poll(SystemClock.uptimeMillis())
                Performance.poll(context, SystemClock.uptimeMillis())
                trimT += dt
                if (trimT > 5f) { trimT = 0f; Figures.trim(10_000L)
                    c?.let { atlas.trim(45_000L, it); Figures.trimTextures(45_000L, it) } }
                if (!covered) Frames.draw {
                    val p = c
                    if (p != null && !p.ready) p.prepare()
                    else if (p != null) {
                        p.begin()
                        render(p, dt)
                        p.end(sw, sh, 0xFF203018.toInt())
                        if (screen?.show() != true) { dropScreen(); c = attach() }
                        // çadırlar ve kahraman sonradan belirmesin: örtü, görünen her şeyin çizimi açılınca kalkar
                        if (!drawn.value) { shownFor += dt; if (atlas.settled && Figures.settled || shownFor > 5f) post { drawn.value = true } }
                    }
                }
            } catch (e: Exception) {
                android.util.Log.e("zenvex", "kare hatası", e)
            }
            if (appliedRes != Settings.current.resolution) post { applyResolution() }
            // sinema resmi saniyede 30 kare akar: telefon açılışta boşuna ısınmaz
            val target = 1_000_000_000L / (if (covered) 20 else if (cinema.pictured) minOf(30, Settings.current.effectiveFps) else Settings.current.effectiveFps)
            val spent = SystemClock.elapsedRealtimeNanos() - now
            if (!covered && c?.ready == true) { Performance.frame(dt, spent / 1e6f); Performance.draws = painter?.draws ?: 0 }
            if (spent < target) Thread.sleep((target - spent) / 1_000_000L, ((target - spent) % 1_000_000L).toInt())
            // ekran kartı boğulmuşsa (saniyede 10 karenin altı) arayüzün kendi karesine de sıra kalsın: yoksa dokunuş saniyelerce bekler
            else if (spent > 100_000_000L || c?.ready == false) Thread.sleep((spent / 4_000_000L).coerceIn(8L, 150L))
        }
    }

    // ------------------------------------------------------------------ güncelleme
    /** görünen dünya yüksekliği (metre) ve lobiden çıkılan an */
    private var visibleM = 0f
    private var staged = -9f

    private fun update(dt: Float) {
        val s = Settings.current
        inputArr[0] = moveStick.vx; inputArr[1] = moveStick.vy
        if (atkStick.active) {
            val l = hypot(atkStick.vx, atkStick.vy)
            if (l > 1e-3f) { lastAtkX = atkStick.vx / l; lastAtkY = atkStick.vy / l }
            inputArr[2] = lastAtkX; inputArr[3] = lastAtkY
            inputArr[4] = if (l > s.attackDeadZone) 1f else 0f
        } else { inputArr[2] = lastAtkX; inputArr[3] = lastAtkY; inputArr[4] = 0f }
        if (angler.active) {
            // olta: çubuğun ne kadar çekildiği önemlidir, dokunmak bile sarar
            inputArr[2] = atkStick.vx; inputArr[3] = atkStick.vy; inputArr[4] = if (atkStick.active) 1f else 0f
        }

        val events: String
        synchronized(GameSession.lock) {
            val h = GameSession.handle
            // çevrimiçi oyun: oturum yoksa ya da bağlantı koptuysa dünya durur (otomatik gösterim hariç)
            if (!paused && !stage && !Session.blocked) {
                val sdt = when {
                    hitStop > 0f -> { hitStop -= dt; dt * 0.12f }
                    slowT > 0f -> { slowT -= dt; dt * 0.35f }
                    else -> dt
                }
                inputArr[5] = if (atkStick.active && inputArr[4] == 0f && !angler.active) 1f else 0f
                charge = if (inputArr[5] > 0f && hud[Native.HEAVY_CD] <= 0f) min(1f, charge + sdt / 0.4f) else 0f
                val parts = kotlin.math.ceil(sdt / 0.05f).toInt().coerceAtLeast(1)
                repeat(parts) { Native.step(h, sdt / parts, inputArr) }
                Session.simTime += sdt
            }
            Native.hud(h, hud)
            if (!stage && cinema.poll(h, dt)) Native.command(h, "{\"cmd\":\"scene\",\"do\":\"skip\"}")
            if (!stage) angler.poll(nature.lakeIndex(), dt)
            Online.remotes(remoteBuf)?.let { n -> Native.setRemotes(h, remoteBuf, n) }
            Online.tick(h)
            // yolcu: sürücünün konumunu izle
            rideUid?.let { u ->
                val pos = Online.position(u)
                if (pos == null || pos[9] < 2f) {
                    rideUid = null
                    Native.command(h, "{\"cmd\":\"ride\",\"on\":false,\"x\":${hud[Native.PX]},\"y\":${hud[Native.PY]}}")
                } else Native.command(h, "{\"cmd\":\"ride\",\"on\":true,\"x\":${pos[0]},\"y\":${pos[1]}}")
            }
            // kamera: lobide ateşe yakın durur ve hafifçe salınır, oyuna girince oyuncuya süzülüp açılır
            var px = if (stage) STAGE_X + 150f + sin(time * 0.11f) * 26f else hud[Native.PX]
            var py = if (stage) STAGE_Y - 10f + sin(time * 0.083f + 1f) * 14f else hud[Native.PY] - 40f
            if (!stage) nature.gaze(px, py).let { w -> if (w > 0f) { px += (nature.sightX - px) * w; py += (nature.sightY - py) * w } }
            val far = abs(px - camX) > 1500 || abs(py - camY) > 1500
            if (far) { camX = px; camY = py }
            val pace = if (stage) 3f else min(8f, 2.2f + (time - staged) * 5f)
            val k = 1f - kotlin.math.exp(-pace * dt)
            camX += (px - camX) * k
            camY += (py - camY) * k
            if (stage) staged = time
            val wide = if (stage) 8.4f else when (s.zoom) { 0 -> 10.5f; 1 -> 13f; else -> 16.5f }
            visibleM = if (visibleM == 0f || far) wide else visibleM + (wide - visibleM) * k
            if (hud[Native.OPENING] > 0f && !stage) visibleM = 11.5f
            if (cinema.on && !stage) { camX = cinema.x; camY = cinema.y; visibleM = cinema.width; staged = time }
            nature.mood = if (stage) null else cinema.light
            if (cinematic.value != (cinema.on && !stage)) post { cinematic.value = cinema.on && !stage }
            val act = if (stage) 0 else hud[Native.OPENING].toInt()
            if (opening.value != act) post { opening.value = act }
            scale = sh / (visibleM * 62.5f)
            viewW = sw / scale; viewH = sh / scale
            // kenarı sık ormanla kapalı bölgede kamera içeride kalır: dışarısı hiç görünmez
            if (!stage) areas.getOrNull(groundArea)?.takeIf { groundArea in ROOTED }?.rects?.firstOrNull()?.let { r ->
                val x0 = r[0] + 64f + viewW / 2; val x1 = r[2] - 64f - viewW / 2; val y0 = r[1] + viewH / 2; val y1 = r[3] - 300f - viewH / 2
                if (camX >= r[0] && camX <= r[2] && camY >= r[1] && camY <= r[3]) { camX = camX.coerceIn(x0, max(x0, x1)); camY = camY.coerceIn(y0, max(y0, y1)) }
            }
            viewArr[0] = camX - viewW / 2; viewArr[1] = camY - viewH / 2
            viewArr[2] = viewW; viewArr[3] = viewH; viewArr[4] = s.vegetationDensity
            drawN = Native.drawList(h, viewArr, drawBuf)
            radarN = Native.radar(h, radarBuf)
            events = Native.events(h)
        }
        handleEvents(events)
        // V8 devlet üsleri: sunucu durumu ve yakındaki üsün HUD bilgisi
        Bases.tick(dt)
        baseNearT -= dt
        if (baseNearT <= 0f) { baseNearT = 0.25f; baseNear = runCatching { GameSession.ui("base_near") }.getOrNull() }

        // efektler
        if (shakeT > 0) shakeT -= dt
        updateFx(dt)
        if (bannerT > 0) bannerT -= dt
        if (bannerT <= 0f && bannerQueue.isNotEmpty()) {
            val (t, sub, col) = bannerQueue.removeFirst()
            banner = t; bannerSub = sub; bannerColor = col; bannerT = BANNER_DUR
        }
        vignetteRed = max(0f, vignetteRed - dt * 1.6f)
        val fit = floaters.iterator()
        while (fit.hasNext()) { val f = fit.next(); f.life -= dt
            // hızlı fırlar, yavaşlayarak süzülür; aynı anda çıkan sayılar yana açılır
            val k = (f.life / f.max).coerceIn(0f, 1f)
            f.y -= (14f + 150f * k * k * k) * dt; f.x += f.vx * k * dt
            if (f.life <= 0) fit.remove() }
        val kd = kotlin.math.exp(-14f * dt); kickX *= kd; kickY *= kd
        // tek geçişte sıkıştırarak silme (iterator.remove ArrayList'te her silişte diziyi kaydırıyordu: binlerce parçacıkta O(n²))
        var pw = 0
        for (pi in 0 until particles.size) {
            val p = particles[pi]
            p.life -= dt
            p.x += p.vx * dt; p.y += p.vy * dt; p.z += p.vz * dt
            when (p.kind) {
                0 -> { p.vz -= 900f * dt; if (p.z < 0) { p.z = 0f; p.vz *= -0.3f; p.vx *= 0.6f; p.vy *= 0.6f } }
                1, 8 -> { val d = 1f - 2.2f * dt; p.vx *= d; p.vy *= d; p.vz *= 1f - 3.0f * dt }          // toz: hızla yavaşlar, süzülür
                6 -> { p.vx += sin(time * 7f + p.seed * 9f) * 90f * dt; p.vz *= 1f - 0.8f * dt }       // alev: yalpalar
                else -> { p.vx *= 0.97f; p.vy *= 0.97f }
            }
            if (p.life > 0) particles[pw++] = p
        }
        if (pw < particles.size) particles.subList(pw, particles.size).clear()
        flashes.removeAll { it.life -= dt; it.life <= 0 }
        tracers.removeAll { it.life -= dt; it.life <= 0 }
        chestPollT -= dt
        if (chestPollT <= 0f) { chestPollT = 0.5f; pollChests() }
        questPollT -= dt
        if (questPollT <= 0f) {
            questPollT = 1f
            questMarks.clear()
            questTargets.clear()
            guideStep = ""; guideReady = false; guideOffer = false
            val st = GameSession.ui("quests").optJSONArray("story")
            for (i in 0 until (st?.length() ?: 0)) {
                val q = st!!.getJSONObject(i)
                // hedef başka bölgedeyse ok bu bölgenin büyücüsünü gösterir
                val via = q.optString("via")
                if (q.has("x")) questTargets += QuestTarget(q.getDouble("x").toFloat(), q.getDouble("y").toFloat(),
                    if (via.isNotEmpty()) "Kök Kapısı → $via" else if (q.optBoolean("ready") || !q.optBoolean("on")) q.optString("giver") else q.optString("title"), q.optBoolean("guide"))
                if (q.optBoolean("guide") && q.optBoolean("on") && !q.optBoolean("ready")) {
                    guideStep = q.optString("id"); guideN = q.optInt("n"); guideGoal = q.optInt("goal")
                }
                if (q.optBoolean("guide") && q.optBoolean("ready")) guideReady = true
                if (q.optBoolean("guide") && !q.optBoolean("on") && q.has("x")) { guideOffer = true; guideGiver = q.optInt("giver_kind") }
                val ch = 4 + q.optInt("giver_kind")
                if (q.optBoolean("ready")) questMarks[ch] = "?"
                else if (!q.optBoolean("on") && q.has("x")) questMarks.putIfAbsent(ch, "!")
            }
        }
        bombs.removeAll { b -> b.t += dt; b.t >= b.dur }
        spears.removeAll { s -> s.t += dt; if (s.t >= s.dur) { burst(s.x2, s.y2 + 50, 6, 0xFF9A8A70.toInt(), 120f, 4f); Audio.play("hit", near(s.x2, s.y2) * 0.7f, 0.8f) }; s.t >= s.dur }
        bolts.removeAll { it.life -= dt; it.life <= 0 }
        ghosts.removeAll { it.life -= dt; it.life <= 0 }
        weaponFx.enabled = Settings.current.particles
        weaponFx.density = Settings.current.fxScale.coerceAtMost(1f)
        weaponFx.followX = hud[Native.PX]; weaponFx.followY = hud[Native.PY] - 30f
        weaponFx.update(dt, 62.5f)
        if (felled.isNotEmpty()) felled.values.removeAll { it.t += dt; it.t > 2f }
        whiteFlash = max(0f, whiteFlash - dt * 3f)
        heat = max(0f, heat - dt * 0.30f)
        synchronized(chatLines) { chatLines.replaceAll { it.first to it.second - dt }; chatLines.removeAll { it.second <= 0 } }
        for (b in buttons) b.flash = max(0f, b.flash - dt * 3)

        if (stage) return
        if (hud[Native.DEAD] > 0.5f && !deadNotified) { deadNotified = true; Online.onLocalDeath(); if (hud[Native.DEEP] < 1f) ui.onDeath() }
        // Derin Kök: armağan seçimi ve iniş sonu kendi penceresini açar
        if (hud[Native.DEEP] >= 2f && !deepAsked) { deepAsked = true; ui.onOpen("deep") } else if (hud[Native.DEEP] < 2f) deepAsked = false
        // PvP / klan savaşı: saniyede bir düşman bayrakları ve üs savunucusu kontrolü Rust'a
        pvpSyncT -= dt
        if (pvpSyncT <= 0f) {
            pvpSyncT = 1f
            val myClan = Account.clan.value?.name ?: ""
            val base = if (hud[Native.PVP] > 0f) GameSession.ui("base_near") else null
            val blocked = base != null && base.optBoolean("owned") && !base.optBoolean("mine") &&
                Online.defenderInRing(base.optString("owner"), base.optDouble("x").toFloat(), base.optDouble("y").toFloat(), base.optDouble("ring").toFloat())
            synchronized(GameSession.lock) {
                val h = GameSession.handle
                Native.command(h, org.json.JSONObject().put("cmd", "pvp_hostile").put("h", Online.hostileFlags(myClan)).toString())
                Native.command(h, org.json.JSONObject().put("cmd", "capture_blocked").put("on", blocked).toString())
            }
        }
        if (hud[Native.DEAD] < 0.5f) deadNotified = false
        val lvl = hud[Native.LEVEL].toInt()
        if (lastLevel in 1 until lvl) ui.onLevelUp(lvl)
        lastLevel = lvl
        autosaveT += dt
        if (autosaveT > 25f) { autosaveT = 0f; Thread { GameSession.syncDay(); GameSession.save() }.start() }
    }

    fun addChat(line: String) = synchronized(chatLines) {
        chatLines += line to 20f
        if (chatLines.size > 8) chatLines.removeAt(0)
    }

    private var lastVibe = 0L
    private var lastHurtFx = 0L
    private fun vibrate(ms: Long, amp: Int) {
        val lvl = Settings.current.haptics
        if (lvl == 0) return
        // titreşim bir sistem çağrısı: kurşun yağmurunda art arda çağrılınca kare düşürüyordu
        val now = android.os.SystemClock.uptimeMillis()
        if (now - lastVibe < 140) return
        lastVibe = now
        quiet {
            if (Build.VERSION.SDK_INT >= 26) vibrator?.vibrate(VibrationEffect.createOneShot(ms, (amp * (if (lvl == 2) 1.0 else 0.5)).toInt().coerceIn(1, 255)))
            else @Suppress("DEPRECATION") vibrator?.vibrate(ms)   // Android 7: titreşim gücü ayarlanamaz
        }
    }

    /** Balık olayları: ses, titreşim ve su sıçraması tek yerde */
    private fun fishEvent(k: String, x: Float, y: Float) {
        fun splash(n: Int, size: Float) { burst(x, y - 4f, n, 0xFFCFEFFF.toInt(), 130f, 3f, 0, 0.55f, 260f); angler.ring(x, y, size); weaponFx.splash(x, y, size * 0.55f) }
        when (k) {
            "cast" -> { Audio.play("swing", 0.6f, 1.5f, side = side(x, y)); vibrate(18, 70) }
            "splash" -> { splash(8, 44f); Audio.play("splash", 0.7f, 1.1f, side = side(x, y)) }
            "nibble" -> { angler.ring(x, y, 20f); Audio.play("splash", 0.2f, 1.9f, side = side(x, y)); vibrate(10, 40) }
            "bite" -> { splash(12, 52f); Audio.play("splash", 1f, 1.35f, side = side(x, y)); vibrate(90, 230) }
            "early" -> { angler.ring(x, y, 30f); ui.onToast("Balık ürktü, acele etme", true) }
            "miss" -> ui.onToast("Kaçtı! Batınca hemen dokun", true)
            "hook" -> { splash(10, 60f); shake(3f, 0.1f); vibrate(40, 160) }
            "perfect" -> { splash(16, 70f); shake(4f, 0.14f); vibrate(60, 220); floaters += Floater(x, y - 40, "KUSURSUZ", 0xFFFFE04A.toInt(), 22f); Audio.play("pickup", 0.8f, 1.3f, side = side(x, y)) }
            "strain" -> { Audio.play("reel", 0.5f, 1.7f); vibrate(30, 150) }
            "snap" -> { Audio.play("empty", 0.9f, 1.4f); shake(5f, 0.15f); vibrate(80, 200); ui.onToast("Misina koptu! Kırmızıda bırak", true) }
            "lost" -> ui.onToast("Balık kurtuldu! Misinayı boş bırakma", true)
            "fish" -> { splash(18, 80f); Audio.play("splash", 1f, 0.9f, side = side(x, y)); Audio.play("quest", 0.8f); vibrate(70, 200); if (Settings.current.particles) fx("levelup", x, y - 60, 180f) }
            "boot", "letter", "chest" -> { splash(12, 60f); Audio.play(if (k == "chest") "coin" else "pickup", 0.9f) }
        }
    }

    private fun shake(a: Float, t: Float) {
        val k = Settings.current.screenShake
        if (k <= 0) return
        shakeAmp = max(shakeAmp * (shakeT / 0.3f).coerceIn(0f, 1f), a * k); shakeT = max(shakeT, t)
    }

    /** Vuruş hissi kademesi: sarsıntı, donma ve titreşim hep buradan (plan, 7. bölüm) */
    private fun feel(tier: Int, x: Float, y: Float) {
        val k = near(x, y)
        when (tier) {
            SMALL -> shake(1.6f * k, 0.07f)
            MEDIUM -> { shake(4f * k, 0.12f); if (k > 0.6f) stopHit(0.05f); vibrate(25, 110) }
            else -> { shake(10f * k + 2f, 0.3f); if (k > 0.6f) stopHit(0.12f); vibrate(90, 220) }
        }
    }
    private fun stopHit(t: Float) { if (Settings.current.screenShake > 0) hitStop = max(hitStop, t) }

    /** Sesin geldiği yan: -1 sol kulak, 1 sağ kulak. Yanındaki ses ortada, ekranın kenarındaki neredeyse tek kulakta duyulur */
    private fun side(x: Float, y: Float): Float {
        val dx = x - camX
        return (dx / (260f + hypot(dx, y - camY) * 0.75f)).coerceIn(-0.92f, 0.92f)
    }

    private fun near(x: Float, y: Float): Float {
        val d = hypot(x - hud[Native.PX], y - hud[Native.PY])
        return (1f - d / 1400f).coerceIn(0f, 1f)
    }

    private fun burst(x: Float, y: Float, n: Int, color: Int, speed: Float, size: Float, kind: Int = 0, life: Float = 0.6f, up: Float = 260f) {
        if (!Settings.current.particles && kind != 2) return
        repeat(n) {
            val a = Math.random() * 2 * PI
            val sp = speed * (0.4f + Math.random().toFloat() * 0.8f)
            particles += Particle(x, y, 30f + Math.random().toFloat() * 40f, cos(a).toFloat() * sp, sin(a).toFloat() * sp * 0.6f,
                up * (0.5f + Math.random().toFloat()), life * (0.6f + Math.random().toFloat() * 0.6f), life, color, size, kind)
        }
    }

    private fun handleEvents(json: String) {
        if (json.length < 3) return
        val arr = runCatching { JSONArray(json) }.getOrNull() ?: return
        val s = Settings.current
        for (i in 0 until arr.length()) {
            val e = arr.getJSONObject(i)
            val x = e.optDouble("x", 0.0).toFloat()
            val y = e.optDouble("y", 0.0).toFloat()
            when (e.getString("t")) {
                "zhit", "rdmg", "nkill" -> Online.onEvent(e)
                "botshot" -> {
                    val x1 = e.getDouble("x1").toFloat(); val y1 = e.getDouble("y1").toFloat()
                    val x2 = e.getDouble("x2").toFloat(); val y2 = e.getDouble("y2").toFloat()
                    val sniper = e.optInt("k") == 1
                    if (e.optInt("k") == 3) {
                        // alev makinesi: namludan hedefe alev konisi, ısı ışığı
                        val ang = Math.toDegrees(atan2((y2 - y1).toDouble(), (x2 - x1).toDouble())).toFloat()
                        val len = kotlin.math.hypot(x2 - x1, y2 - y1).coerceIn(120f, 380f)
                        fx("magma_breath", x1, y1, len * 1.15f, ang)
                        flashes += Light((x1 + x2) / 2, (y1 + y2) / 2, 320f, 0xFFFF9A30.toInt(), 0.15f, 0.15f)
                        if (Math.random() < 0.35) Audio.play("rocket", near(x1, y1) * 0.35f, 1.6f, side = side(x1, y1))
                        continue
                    }
                    tracers += Tracer(x1, y1, x2, y2, if (sniper) 0xFFFFE0A0.toInt() else 0xFFFFC870.toInt(), 0.12f, if (sniper) 2.6f else 1.6f)
                    val a = atan2(x2 - x1, y2 - y1)
                    fx("muzzle", x1, y1, if (sniper) 95f else 62f, Math.toDegrees(-a + PI / 2).toFloat(), dur = 0.06f, frame = (0..2).random())
                    flashes += Light(x1, y1, 180f, 0xFFFFC870.toInt(), 0.05f, 0.05f)
                    Audio.play(if (sniper) "shot_sniper" else "shot_rifle", near(x1, y1) * 0.8f, 0.9f + Math.random().toFloat() * 0.2f, side = side(x1, y1))
                    if (!e.optBoolean("hit")) { burst(x2, y2 + 40, 4, 0xFF9A8A70.toInt(), 90f, 3f, 0, 0.5f, 120f); fx("miss", x2, y2 + 30, 60f) }
                }
                "botdown" -> {
                    burst(x, y - 40, 14, 0xFF7A1A14.toInt(), 180f, 4f); fx("dust", x, y, 120f)
                    Audio.play("death", near(x, y) * 0.8f, 0.8f, side = side(x, y))
                    floaters += Floater(x, y - 150, "ASKER DÜŞTÜ", 0xFFFFB070.toInt(), 16f)
                }
                "immune" -> floaters += Floater(x, y, "KORUMALI", 0xFFFFE070.toInt(), 16f)
                "heli" -> { Audio.play("drone", 0.7f, 0.55f); ui.onToast("Helikopter Takviye Getiriyor!", true) }
                "basecap" -> Bases.capture(e.getInt("id"))
                "roll" -> {
                    fx("dust", x, y, 120f)
                    burst(x, y, 10, 0xFF9A8A70.toInt(), 160f, 4f)
                    Audio.play("swing", 0.6f, 0.8f); vibrate(20, 80)
                }
                "picture" -> cinema.picture(e.optDouble("time").toFloat())
                "bed" -> Audio.bed(e.optString("name"), e.optDouble("volume").toFloat(), e.optDouble("time").toFloat())
                "score" -> Audio.score(e.optString("name"), e.optDouble("volume").toFloat())
                "news" -> cinema.news(e.optString("text"), e.optDouble("time").toFloat())
                "title" -> cinema.title(e.optString("text"), e.optDouble("time").toFloat())
                "name" -> ui.onOpen("name")
                "say" -> cinema.say(e.optString("who"), e.optString("text"), e.optDouble("time").toFloat())
                "sound" -> Audio.play(e.optString("name"), e.optDouble("volume").toFloat(), e.optDouble("pitch").toFloat())
                "effect" -> if (e.optString("name") == "glow") {
                    flashes += Light(x, y - 40f, e.optDouble("size").toFloat(), 0xFF7AF4C8.toInt(), 2.4f, 2.4f)
                    burst(x, y - 60f, 26, 0xFF9AFFD8.toInt(), 90f, 4f, 3, 2f, 120f)
                } else fx(e.optString("name"), x, y, e.optDouble("size").toFloat())
                "quake" -> { shake(e.optDouble("v").toFloat(), 0.6f); vibrate(140, 160) }
                "sceneend" -> cinema.end()
                "aid" -> {
                    val k = e.optInt("k"); val tx = e.getDouble("tx").toFloat(); val ty = e.getDouble("ty").toFloat()
                    val col = AID_COLORS[k.coerceIn(0, 3)]
                    tracers += Tracer(x, y - 70f, tx, ty - 50f, col, 0.45f, 3f)
                    burst(tx, ty - 50f, 10, col, 120f, 4f, 3, 0.7f, 140f); flashes += Light(tx, ty - 50f, 170f, col, 0.3f, 0.3f)
                    Audio.play(when (k) { 0 -> "heal"; 1 -> "shield"; 2 -> "groan0"; else -> "rage" }, near(x, y) * 0.6f, if (k == 2) 1.7f else 1.2f, side = side(x, y))
                }
                "charged" -> { chargedAt = time; Audio.play("reload", 0.35f, 1.8f); vibrate(15, 90) }
                "heavy" -> { weaponFx.heavy(x, y, 62.5f); flashes += Light(x, y - 20f, 300f, 0xFFFFB060.toInt(), 0.22f, 0.22f); feel(BIG, x, y); Audio.play("hit_heavy", 1f, 0.75f) }
                "slip" -> {
                    slowT = 0.45f; feel(MEDIUM, x, y); Audio.play("spirit", 0.8f, 1.5f)
                    floaters += Floater(x, y - 150, "TAM ZAMANINDA", 0xFF7AF4FF.toInt(), 22f, 1.4f, 1.4f)
                    flashes += Light(x, y - 50, 300f, 0xFF7AF4FF.toInt(), 0.35f, 0.35f)
                }
                "fish" -> fishEvent(e.optString("k"), x, y)
                "dodge" -> if (floaters.none { it.text == "KAÇTI" && it.max - it.life < 0.6f }) floaters += Floater(x, y - 40f, "KAÇTI", 0xFFB8F0FF.toInt(), 20f)
                "potion" -> {
                    val k = e.optInt("kind")
                    val px = hud[Native.PX]; val py = hud[Native.PY]
                    if (k != 7) drinkT = time
                    val (txt, col) = when (k) {
                        0 -> "Can İksiri" to 0xFFFF6A6A.toInt(); 1 -> "Hız İksiri" to 0xFF6AE0FF.toInt(); 2 -> "Güç İksiri" to 0xFFFFA040.toInt()
                        3 -> "Konserve" to 0xFFE8C080.toInt(); 4 -> "Donmuş Balık" to 0xFFB8E8FF.toInt(); 5 -> "Enerji İçeceği" to 0xFFFFE24A.toInt()
                        6 -> "Panzehir" to 0xFFA8F06A.toInt(); 7 -> "Benzin" to 0xFFE0A040.toInt(); 8 -> "" to 0; else -> "" to 0
                    }
                    // bandaj ve kitte "+can" sayısı zaten çıkar
                    if (txt.isNotEmpty()) floaters += Floater(px, py - 140, txt, col, 20f, 1.4f, 1.4f)
                    useIcon = itemSprites.getOrNull(e.optInt("item")); useIconT = time
                    if (Settings.current.particles) weaponFx.use(k, px, py + 4f, 62.5f)
                    Audio.play(when (k) { 0, 1, 2 -> "drink"; 3, 4 -> "eat"; 5 -> "fizz"; 6 -> "cure"; 7 -> "pour"; else -> "bandage" }, 1f)
                    if (k == 1 || k == 2) flashes += Light(px, py - 60, 260f, col, 0.3f, 0.3f)
                    vibrate(25, 90)
                }
                "knock" -> { shake(12f, 0.35f); vibrate(120, 255); floaters += Floater(hud[Native.PX], hud[Native.PY] - 140, "YERE DÜŞTÜN", 0xFFFF8A50.toInt(), 22f) }
                "dmg" -> {
                    heat = min(1f, heat + if (e.optBoolean("crit")) 0.20f else 0.10f)
                    fx("blood", x, y + 50, 90f, (Math.random() * 50 - 25).toFloat())
                    fx("spark", x, y + 30, if (e.optBoolean("crit")) 105f else 78f, (Math.random() * 4).toInt() * 90f)
                    if (e.optBoolean("crit")) fx("crit", x, y + 30, 95f)
                    // Donmuş Liman: vuruşta buz kırıkları
                    if (hud[Native.ZONE].toInt() == ZONE_HARBOR) fx("frost", x, y + 30, 80f)
                    val crit = e.optBoolean("crit")
                    val side = (Math.random().toFloat() - 0.5f)
                    if (s.damageNumbers && e.getInt("v") > 0) {
                        // aynı hedefe art arda inen vuruşlar tek sayıda toplanır, toplam büyüdükçe sayı da ısınır
                        val old = floaters.lastOrNull { it.sum > 0 && it.max - it.life < 0.7f && hypot(it.baseX - x, it.baseY - y) < 70f }
                        val sum = (old?.sum ?: 0) + e.getInt("v"); val hits = (old?.hits ?: 0) + 1; val hard = crit || old?.crit == true
                        if (old != null) floaters.remove(old)
                        val span = if (hard) 1.35f else 1.1f
                        floaters += Floater(x + (if (old == null) side * 26f else old.x - old.baseX), y, sum.toString(),
                            if (hard) 0xFFFFD040.toInt() else if (hits >= 4) 0xFFFFB46A.toInt() else if (hits >= 2) 0xFFFFE8B8.toInt() else Color.WHITE,
                            (if (hard) 29f else 21f) + min(hits, 6) * 1.2f, span, span, side * 40f, hard, sum, hits, x, y)
                    }
                    if (crit) feel(MEDIUM, x, y)
                    burst(x, y + 60, 6, 0xFF7A1A14.toInt(), 160f, 4f)
                }
                "pdmg" -> {
                    floaters += Floater(x, y - 40f, "-" + e.getInt("v"), 0xFFFF5050.toInt(), 24f)
                    vignetteRed = 0.6f
                    val now = android.os.SystemClock.uptimeMillis()
                    if (now - lastHurtFx > 180) { lastHurtFx = now; shake(7f, 0.18f); vibrate(40, 160); Audio.play("hurt", 0.8f) }
                }
                "xp" -> floaters += Floater(x, y, "+" + e.getInt("v") + " XP", 0xFF8CE0FF.toInt(), 18f, 1.4f, 1.4f)
                "gold" -> { floaters += Floater(x, y, "+" + e.getInt("v"), 0xFFFFD34A.toInt(), 20f); Audio.play("coin", 0.7f) }
                "pickup" -> {
                    val rc = rarityColor(e.optInt("rarity"))
                    floaters += Floater(x, y, "+" + e.getInt("count") + " " + e.getString("name"), rc, 19f, 1.6f, 1.6f)
                    Audio.play("pickup", 0.7f)
                    fx("sparkle", x, y - 30, 80f)
                }
                "invfull" -> ui.onToast("Çanta dolu!", true)
                "lvl" -> {
                    weaponFx.levelUp(hud[Native.PX], hud[Native.PY], 62.5f)
                    setBanner("SEVİYE ${e.getInt("level")}", "+5 Can · Daha Güçlü Vuruş", 0xFFFFD34A.toInt())
                    Audio.play("levelup"); vibrate(120, 200)
                }
                "clvl" -> {
                    val lv = e.getInt("level")
                    val perk = GameSession.ui("tree").optJSONArray("perks")?.optString(lv - 1).orEmpty()
                    setBanner("SAVAŞÇI SEVİYE $lv", perk, 0xFFB277FF.toInt())
                }
                // PvP: vuruşu hedef oyuncuya ilet (hasarı onun cihazı uygular)
                "pvp" -> { Online.sendPvp(e.optInt("k"), e.optDouble("v").toFloat(), e.optBoolean("crit")); Audio.play("hit", 1f, 1.1f) }
                "hit" -> {
                    val kind = e.getInt("kind")
                    // V13: ağaçta odun kıymıkları + balta izi, kayada taş kırıkları ve kıvılcım
                    // silahla vuruşta tek kaynak: silahın elementine göre patlama (magma, buz, kan, yıldırım, kıvılcım);
                    // eski kıvılcım sprite'ı ve parçacık patlaması ikinci kez çizilmesin
                    val armedHit = kind == 0 && time - heldT < 0.3f && heldWeapon in 1..WeaponEffects.CHAINSAW
                    when (kind) {
                        1 -> { weaponFx.chopHit(x, y - 12f, 62.5f, y + 40f, lastAtkX); nature.shake(x, y + 40f, 52f, if (lastAtkX < 0f) -1f else 1f) }
                        2 -> weaponFx.mineHit(x, y - 4f, 62.5f, y + 40f, lastAtkX)
                        else -> if (!armedHit) fx("spark", x, y, 70f, (Math.random() * 4).toInt() * 90f)
                    }
                    if (armedHit) weaponFx.impact(x, y - 55f, lastAtkX, lastAtkY, heldWeapon, 62.5f, y)
                    val blade = armedHit && heldWeapon in BLADES
                    val heavy = armedHit && !blade && heldWeapon != WeaponEffects.CHAINSAW
                    Audio.play(when { kind == 1 -> "chop"; kind == 2 -> "mine"; blade -> "hit_blade"; heavy -> "hit_heavy"; else -> "hit" }, near(x, y), 0.9f + Math.random().toFloat() * 0.2f, side = side(x, y))
                    if (armedHit && heldWeapon == WeaponEffects.EFFIGY) Audio.play("spirit", near(x, y) * 0.8f, side = side(x, y))
                    if (heavy) feel(MEDIUM, x, y) else if (blade) stopHit(0.02f)
                    if (!armedHit && kind == 0) burst(x, y + 40, 8, 0xFFB08A50.toInt(), 110f, 4f)
                    feel(SMALL, x, y)
                }
                "treefall" -> {
                    val how = e.optInt("how"); val d = e.optDouble("d", 1.0).toFloat()
                    felled[e.optInt("i")] = Felled(e.optInt("s"), how, d)
                    Audio.play("treefall", near(x, y), if (how == SHATTER) 1.25f else 1f, side = side(x, y))
                    when (how) {
                        CUT -> { weaponFx.cut(x, y - 40f, -0.32f * d, 150f, 0xFFFFE0A0.toInt(), 0xFFFFFFFF.toInt(), 0.26f); Audio.play("hit_blade", near(x, y), 0.8f, side = side(x, y)); feel(MEDIUM, x, y) }
                        SHATTER -> { weaponFx.splinter(x, y, 62.5f, d); Audio.play("hit_heavy", near(x, y), 0.8f, side = side(x, y)); feel(MEDIUM, x, y) }
                    }
                    weaponFx.treeFall(x, y, 62.5f); nature.shake(x, y, 60f, d, 3)
                }
                "treeland" -> { weaponFx.land(x, y, 62.5f); Audio.play("hit_heavy", near(x, y) * 0.8f, 0.55f, side = side(x, y)); shake(7f * near(x, y), 0.22f) }
                "treehit" -> {
                    weaponFx.chopHit(x, y - 52f, 62.5f, y, e.optDouble("d", 1.0).toFloat()); nature.shake(x, y, 52f, e.optDouble("d", 1.0).toFloat(), 2)
                    Audio.play("chop", near(x, y) * 0.8f, 0.8f + Math.random().toFloat() * 0.2f, side = side(x, y))
                }
                "kill" -> {
                    weaponFx.fell(x, y, lastAtkX, lastAtkY, heldWeapon in BLADES, 62.5f)
                    fx("blood", x, y - 40, 150f)
                    if (Settings.current.particles) { if (pools.size > 30) pools.removeAt(0); pools += Pool(x, y, 95f) }
                    Audio.play("zdeath", near(x, y), 0.9f + Math.random().toFloat() * 0.2f, side = side(x, y))
                    // büyük düşman düşünce vuruş daha uzun duyulur: Tank kısa, Titan uzun duraksama ve parlama
                    when (e.optInt("z")) {
                        Z_TANK -> feel(MEDIUM, x, y)
                        Z_TITAN -> {
                            stopHit(0.12f); shake(14f * near(x, y), 0.5f); vibrate(200, 255)
                            flashes += Light(x, y - 60, 700f, 0xFFFFC860.toInt(), 0.45f, 0.45f)
                            burst(x, y - 40, 34, 0xFFFFB040.toInt(), 360f, 6f, 1, 0.9f)
                        }
                    }
                    burst(x, y, 16, 0xFF6A1410.toInt(), 110f, 5f)  // V19: zombinin boyu kadar yayılır
                }
                "died" -> { Audio.play("death"); vibrate(300, 255); shake(10f, 0.4f) }
                "swing" -> {
                    swingT = time
                    // alet (balta, kazma) ağaca/kayaya iner: kesik izi yok, vuruş kıymık/kıvılcımı kendi efektiyle gelir (iz her savuruşta çıkıp vuruştan fazla görünüyordu)
                    val tool = heldWeapon == WeaponEffects.HATCHET || heldWeapon == WeaponEffects.HANDAXE || heldWeapon == WeaponEffects.PICKAXE
                    if (!tool && time - heldT < 0.3f && heldWeapon in 1..WeaponEffects.CHAINSAW && hud[Native.IN_VEHICLE] < 0.5f)
                        weaponFx.slash(hud[Native.PX], hud[Native.PY], if (lastAtkX == 0f && lastAtkY == 0f) 1f else lastAtkX, lastAtkY, heldWeapon, heldStage, 62.5f)
                    val armed = time - heldT < 0.3f
                    Audio.play(when {
                        armed && heldWeapon == WeaponEffects.CHAINSAW -> "chainsaw"
                        armed && heldWeapon in BLADES -> "swing_blade"
                        armed && heldWeapon in 1..WeaponEffects.CHAINSAW -> "swing_heavy"
                        else -> "swing"
                    }, 0.8f, 0.92f + Math.random().toFloat() * 0.18f)
                    // kesik izi: saldırı yönüne dönük kızıl yay (katana geniş, bıçak kısa); yumrukta yok
                    val wi = hud[Native.WEAPON].toInt()
                    if (wi > 0 && hud[Native.IN_VEHICLE] < 0.5f && time - heldT > 0.3f) {
                        val big = weaponSprites.getOrElse(wi) { "" }.contains("katana")
                        val ax = if (lastAtkX == 0f && lastAtkY == 0f) 1f else lastAtkX
                        val ay = lastAtkY
                        val ang = Math.toDegrees(kotlin.math.atan2(ay, ax).toDouble()).toFloat()
                        val d = if (big) 62f else 44f
                        fx("slash", hud[Native.PX] + ax * d, hud[Native.PY] - 58 + ay * d * 0.6f, if (big) 130f else 80f, ang)
                    }
                }
                "shoot" -> {
                    val w = e.getInt("w")
                    val a = e.getDouble("a").toFloat()
                    val gun = weaponSprites.getOrElse(w) { "" }
                    Audio.play(when (gun) { "glock" -> "shot_pistol"; "sniper" -> "shot_sniper"; "rpg" -> "rocket"; "uzi" -> "shot_uzi"; else -> "shot_rifle" }, near(x, y), 0.95f + Math.random().toFloat() * 0.1f, side = side(x, y))
                    if (time - heldT < 0.3f && heldWeapon >= WeaponEffects.PISTOL) {
                        // alev, duman ve kovan silahın gerçek namlusundan
                        flashes += Light(heldMx, heldMy, 220f, 0xFFFFC870.toInt(), 0.06f, 0.06f)
                        weaponFx.muzzle(heldMx, heldMy, sin(a), cos(a), heldWeapon, 62.5f, y)
                        // roketatar: arkadan alev ve duman, ışık
                        if (heldWeapon == WeaponEffects.RPG) {
                            weaponFx.backblast(heldRx, heldRy, sin(a), cos(a), 62.5f, y)
                            flashes += Light(heldRx, heldRy, 260f, 0xFFFF9040.toInt(), 0.12f, 0.12f)
                        }
                    } else {
                        flashes += Light(x + sin(a) * 50, y + cos(a) * 30 - 70, 220f, 0xFFFFC870.toInt(), 0.06f, 0.06f)
                        fx("muzzle", x + sin(a) * 58, y + cos(a) * 36 - 78, if (w >= 6) 110f else 75f, Math.toDegrees(-a + PI / 2).toFloat(), dur = 0.07f, frame = (0..2).random())
                        burst(x + sin(a) * 40, y + cos(a) * 25, 2, 0xFFD8B060.toInt(), 120f, 2.5f, 0, 0.8f, 200f)
                    }
                    shake(if (w == 6 || w == 7) 6f else if (gun == "uzi") 1.6f else 2.5f, 0.07f)
                    val kb = when (gun) { "rpg" -> 11f; "sniper" -> 9f; "glock" -> 3.5f; "uzi" -> 1.6f; else -> 2.8f } * Settings.current.screenShake
                    kickX = (kickX - sin(a) * kb).coerceIn(-14f, 14f); kickY = (kickY - cos(a) * kb).coerceIn(-14f, 14f)
                }
                "reload" -> Audio.play("reload", 0.8f)
                "noammo" -> { Audio.play("empty", 0.8f); ui.onToast("Mermi yok!", true) }
                "explode" -> {
                    val r = e.getDouble("r").toFloat()
                    // V16: tek tarif — ışık · ateş topu/halka/kıvılcım/enkaz · yanık leke ve duman sütunu (eski 4 sprite + 2 parçacık patlaması kalktı)
                    weaponFx.explode(x, y - r * 0.3f, r, r >= 300f); nature.blow(x, y, r * 1.3f)
                    Audio.play("explosion", max(0.35f, near(x, y)), side = side(x, y))
                    flashes += Light(x, y - 40, r * 3f, 0xFFFFA040.toInt(), 0.5f, 0.5f)
                    feel(BIG, x, y)
                }
                "groan" -> if (Math.random() < 0.6) Audio.play("groan" + (0..2).random(), near(x, y) * 0.7f, 0.85f + Math.random().toFloat() * 0.3f, side = side(x, y))
                "teleport" -> {
                    fx("teleport", x, y - 70, 220f)
                    Audio.play("teleport", near(x, y), side = side(x, y)); burst(x, y, 26, 0xFFB070FF.toInt(), 260f, 5f, 1, 0.8f) }
                "toxic" -> {
                    fx("toxic", x, y + 10, 90f, dur = 5f)
                    Audio.play("toxic", near(x, y), side = side(x, y)); burst(x, y, 30, 0xFF9AFF40.toInt(), 180f, 9f, 1, 1.4f) }
                "slam" -> {
                    fx("shockwave", x, y, e.getDouble("r").toFloat() * 2.4f)
                    fx("dust", x, y - 20, e.getDouble("r").toFloat() * 1.6f)
                    Audio.play("explosion", near(x, y) * 0.8f, 0.6f, side = side(x, y))
                    burst(x, y, 30, 0xFF8A7A60.toInt(), e.getDouble("r").toFloat() * 2f, 6f, 0, 0.8f)
                    shake(10f * near(x, y), 0.3f)
                }
                "magma" -> {
                    // V13 Magma Titan: pençe alev izi, yere vurma lav patlaması, ateş püskürtme konisi
                    val tx = e.getDouble("tx").toFloat(); val ty = e.getDouble("ty").toFloat()
                    val ang = Math.toDegrees(kotlin.math.atan2((ty - y).toDouble(), (tx - x).toDouble())).toFloat()
                    when (e.getInt("a")) {
                        0 -> { fx("magma_claw", tx, ty - 110f, 240f, ang); Audio.play("swing", near(x, y), 0.6f, side = side(x, y)); shake(4f, 0.15f) }
                        1 -> {
                            fx("magma_slam", x, y + 10f, 560f); fx("fire", x, y + 10, 200f, dur = 2.2f)
                            flashes += Light(x, y - 40, 900f, 0xFFFF7A20.toInt(), 0.6f, 0.6f)
                            burst(x, y, 40, 0xFFFF8A20.toInt(), 420f, 7f, 1, 0.9f)
                            Audio.play("explosion", max(0.4f, near(x, y)), 0.7f, side = side(x, y)); shake(16f * near(x, y) + 4f, 0.5f); vibrate(160, 255)
                        }
                        else -> {
                            fx("magma_breath", x + (tx - x) * 0.08f, y - 150f + (ty - y) * 0.08f, 560f, ang)
                            flashes += Light((x + tx) / 2, (y + ty) / 2 - 60, 700f, 0xFFFF9A30.toInt(), 0.9f, 0.9f)
                            Audio.play("rocket", near(x, y), 0.5f, side = side(x, y)); shake(6f, 0.6f)
                        }
                    }
                }
                "boss" -> { setBanner(e.getString("name"), "Bir boss uyandı!", 0xFFFF4A3A.toInt()); Audio.play("boss"); shake(8f, 0.6f) }
                "quest" -> {
                    // başlık olayın türüne göre: yeni görev, teslim, konuşmaya git ya da biten görev
                    val title = e.getString("title")
                    when {
                        title.startsWith("Yeni Görev: ") -> setBanner("YENİ GÖREV", title.removePrefix("Yeni Görev: "), 0xFFFFD34A.toInt())
                        title.startsWith("Görev Teslim Edildi: ") -> {
                            setBanner("GÖREV TAMAMLANDI", title.removePrefix("Görev Teslim Edildi: "), 0xFF7FE07F.toInt()); Audio.play("quest")
                            fx("sparkle", 0f, 0f, 190f, follow = true)
                        }
                        title.contains(" ile konuş") -> { setBanner("GÖREV HAZIR", title, 0xFF7FE07F.toInt()); Audio.play("quest") }
                        else -> {
                            setBanner("GÖREV TAMAMLANDI", title, 0xFF7FE07F.toInt()); Audio.play("quest")
                            fx("sparkle", 0f, 0f, 190f, follow = true)
                        }
                    }
                }
                "zone" -> {
                    val lo = e.getInt("lo"); val hi = e.getInt("hi")
                    zoneLabel = e.getString("name"); zoneLabelOf = hud[Native.ZONE].toInt()
                    setBanner(e.getString("name"), if (e.optBoolean("safe")) "Güvenli bölge" else "Seviye $lo–$hi",
                        if (e.optBoolean("safe")) 0xFF7FE0A0.toInt() else 0xFFFFE9A8.toInt())
                }
                "locked" -> ui.onToast("Şehir kapısı kilitli: Seviye 10 gerekli", true)
                "bomb" -> {
                    bombs += Bomb(x, y, e.optDouble("dur", 2.4).toFloat())
                    Audio.play("rocket", 0.8f, 0.6f)  // ıslık gibi alçak tonlu roket sesi
                    shake(4f, 0.4f)
                }
                "spear" -> {
                    val x1 = e.getDouble("x1").toFloat(); val y1 = e.getDouble("y1").toFloat()
                    spears += Spear(x1, y1, e.getDouble("x2").toFloat(), e.getDouble("y2").toFloat(), e.getDouble("dur").toFloat())
                    Audio.play("swing", near(x1, y1) * 0.7f, 0.7f, side = side(x1, y1))
                }
                "bolt" -> {
                    // gökten piksel yıldırım (V7 efekt; çapa alt uçta, hedefe iner) + toz
                    fx("bolt", x, y + 6, 150f)
                    fx("dust", x, y - 8, 150f)
                    whiteFlash = 0.55f
                    flashes += Light(x, y, 420f, 0xFFC8E0FF.toInt(), 0.4f, 0.4f)
                    burst(x, y, 18, 0xFFE0F0FF.toInt(), 260f, 5f, 1, 1f)
                    shake(10f, 0.3f)
                    Audio.play("thunder", near(x, y).coerceAtLeast(0.5f), side = side(x, y))
                }
                "doghit" -> floaters += Floater(x, y - 70, "-" + e.getInt("v"), 0xFFFFA060.toInt(), 18f)
                "drone" -> Audio.play("drone", near(x, y) * 0.5f, 1.3f, side = side(x, y))
                "shield" -> { Audio.play("shield"); floaters += Floater(hud[Native.PX], hud[Native.PY] - 140, "+" + e.getInt("v") + " KALKAN", 0xFF70C8FF.toInt(), 20f) }
                "heal" -> { Audio.play("heal", 0.6f); floaters += Floater(x, y - 140, "+" + e.getInt("v"), 0xFF60FF80.toInt(), 22f); burst(x, y, 10, 0xFF70FF90.toInt(), 80f, 5f, 1, 1f) }
                "rage" -> {
                    fx("rage", 0f, 0f, 220f, follow = true, dur = 5f)
                    Audio.play("rage"); setBanner("ÖFKE", "Hasar arttı!", 0xFFFF5A3A.toInt()) }
                "cloak" -> {
                    fx("levelup", 0f, 0f, 110f, follow = true)
                    Audio.play("shield", 1f, 0.7f); setBanner("TANRI PELERİNİ", "3 sn ölümsüzlük", 0xFFFFD34A.toInt()) }
                "lastbreath" -> setBanner("SON NEFES", "Ölümden döndün!", 0xFFFF8080.toInt())
                "crate" -> { Audio.play("crate", near(x, y), side = side(x, y)); burst(x, y, 18, 0xFFB08A50.toInt(), 260f, 5f) }
                "car_hit" -> { Audio.play("car_hit", near(x, y), side = side(x, y)); shake(5f, 0.15f); vibrate(40, 150) }
                "enter" -> { Audio.play("engine", 0.8f); fx("dust", hud[Native.PX], hud[Native.PY] - 10, 150f) }
                "exit" -> { Audio.play("click", 0.6f); fx("dust", hud[Native.PX], hud[Native.PY] - 10, 130f) }
                "msg" -> ui.onToast(e.getString("text"), e.optBoolean("warn"))
                "step" -> if (Math.random() < 0.5) Audio.play("step" + (0..1).random(), 0.25f, 0.9f + Math.random().toFloat() * 0.2f)
            }
        }
    }

    /** Afişi kuyruğa ekler: aynısı zaten gösteriliyor/sırada ise atlanır; kuyruk en çok 3 (en eskisi düşer) */
    private fun setBanner(t: String, sub: String, color: Int) {
        if ((bannerT > 0f && banner == t && bannerSub == sub) || bannerQueue.any { it.first == t && it.second == sub }) return
        if (bannerT <= 0f) { banner = t; bannerSub = sub; bannerColor = color; bannerT = BANNER_DUR; return }
        // bölge değişimi gibi eski haber yenisine yer açar
        if (bannerQueue.size >= 3) bannerQueue.removeFirst()
        bannerQueue.addLast(Triple(t, sub, color))
        // sırada bekleyen varken gösterilen afiş kısalır (bilgi gecikmesin)
        bannerT = min(bannerT, 1.2f)
    }

    private fun rarityColor(r: Int) = when (r) {
        1 -> 0xFF5AA8FF.toInt(); 2 -> 0xFFC070FF.toInt(); 3 -> 0xFFFFB030.toInt(); 4 -> 0xFFFF5A5A.toInt(); else -> 0xFFE8E8E8.toInt()
    }

    // ------------------------------------------------------------------ çizim
    private fun wx(x: Float) = (x - camX) * scale + sw / 2f
    private fun wy(y: Float) = (y - camY) * scale + sh / 2f

    /**
     * Baş üstü yazısı. [lvl] > 0: yaratık plakası (adı üstte; altında can çubuğu, çubuğun solunda seviye rozeti, içinde
     * "can / en çok"). [self]: kendi karakterin (asla gizlenmez). [hpCur] < 0: can sayısı yok.
     */
    private class Plate(val x: Float, val y: Float, val text: String, val color: Int, val hp: Float, val boss: Boolean, val sub: String?, val subColor: Int = 0xFFDDDDDD.toInt(),
                        val title: String? = null, val titleRank: Int = 0, val hpText: String? = null, val small: Boolean = false,
                        val lvl: Int = 0, val hpCur: Int = -1, val hpMax: Int = 0, val self: Boolean = false, val person: Boolean = false)
    private val plates = ArrayList<Plate>()

    private fun render(c: Painter, dt: Float) {
        val s = Settings.current
        frameDt = dt
        c.save()
        if (shakeT > 0) {
            val a = shakeAmp * (shakeT / 0.3f).coerceIn(0f, 1f) * density
            // toplanmış dalgalar: rastgele zıplamak yerine akan bir sarsıntı
            c.translate((sin(time * 61f) + sin(time * 97f + 1.7f)) * 0.5f * a, (sin(time * 71f + 0.6f) + sin(time * 107f + 2.9f)) * 0.5f * a)
        }
        if (abs(kickX) + abs(kickY) > 0.1f) c.translate(-kickX * density, -kickY * density)
        if (cinema.pictured) { cinema.drawPicture(c, sw.toFloat(), sh.toFloat()); c.restore(); captions(c); return }
        cinema.rest(c)
        drawGround(c)
        // varışta dünya örtülü: çizilmez ki zemin bütün gücüyle hazırlansın
        if (arriving || cinema.dark) { c.restore(); fill.gradient = null; fill.color = 0xFF0A0908.toInt(); c.drawRect(0f, 0f, sw.toFloat(), sh.toFloat(), fill); if (cinema.on) captions(c); return }
        drawTracks(c, dt)
        drawPools(c, dt)
        drawChests(c)
        nature.drawGround(c)
        angler.drawRings(c, ::wx, ::wy, scale)
        drawParticles(c, under = true)
        weaponFx.drawGround(c, camX, camY, scale, sw.toFloat(), sh.toFloat())
        // V19: sınır bulutu varlıkların altında: sınıra dayanan oyuncu ve zombiler bulutun içinde kaybolmaz (kenara 6
        // karodan yakın ağaç/yapı olmadığı için hiçbir şey bulutun üstüne taşmaz)
        drawBorderClouds(c)
        // ilk açılış: gece başlayana dek ekran karanlıktır, kamp görünmez
        if (!stage && hud[Native.OPENING] < 0f && !Mode.online) {
            bannerT = 0f; bannerQueue.clear(); c.restore(); fill.gradient = null; fill.color = 0xFF000000.toInt(); c.drawRect(0f, 0f, sw.toFloat(), sh.toFloat(), fill)
            embers(c); return
        }
        plates.clear()
        crowdPrev = crowdNow; crowdNow = 0; platesNow = 0
        nearNpc = -1; nearNpcD = Float.MAX_VALUE
        casting = 0; meshUsed = 0
        npcBoxes.clear(); synchronized(playerBoxes) { playerBoxes.clear() }
        val px = if (stage) STAGE_X else hud[Native.PX]; val py = if (stage) STAGE_Y + 34f else hud[Native.PY]
        var seated = false; thinned.clear()
        for (i in 0 until drawN) {
            val o = i * Native.STRIDE
            if (stage && !seated && drawBuf[o + 3] > STAGE_Y + 34f) { seated = true; drawStage(c) }
            when (drawBuf[o].toInt()) {
                Native.D_STATIC -> if (i !in thinned) drawStatic(c, o, px, py)
                Native.D_HUMAN -> { if (drawBuf[o + 11] == -1f && !stage) thinAhead(c, i, px, py); drawHuman(c, o) }
                Native.D_ZOMBIE -> drawZombie(c, o)
                Native.D_DROP -> drawDrop(c, o)
                Native.D_PROJ -> drawProj(c, o)
                Native.D_VEHICLE -> drawVehicle(c, o)
                Native.D_DRONE -> drawDrone(c, o)
                Native.D_AREA -> drawArea(c, o)
                D_PET -> drawPet(c, o)
                D_SOLDIER -> drawSoldier(c, o)
                D_HELI -> drawHeli(c, o)
                D_FLAG -> drawFlag(c, o)
            }
        }
        drawFx(c)
        drawParticles(c)
        weaponFx.draw(c, camX, camY, scale, sw.toFloat(), sh.toFloat())
        drawTracers(c)
        drawSpears(c)
        drawBombs(c)
        drawBolts(c)
        if (!stage) angler.draw(c, ::wx, ::wy, scale, hud[Native.PX], hud[Native.PY])
        nature.drawAir(c)
        drawLighting(c)
        if (nature.drawVeil(c, dt)) { whiteFlash = 0.55f; Audio.play("thunder", 0.4f) }
        if (!stage && !cinema.on) { drawPlates(c); drawFloaters(c) }
        c.restore()
        if (stage) return
        if (veil > 0f) { fill.gradient = null; fill.color = alphaC(0xFF0A0908.toInt(), veil * veil * (3f - 2f * veil)); c.drawRect(0f, 0f, sw.toFloat(), sh.toFloat(), fill) }
        captions(c)
        if (cinema.on) return
        if (hud[Native.OPENING] > 0f) { drawOpening(c); return }
        drawHud(c)
        drawBaseHud(c)
        drawControls(c)
        angler.drawHud(c, sw.toFloat(), sh.toFloat(), density)
        drawTutorial(c)
        publishGuideTargets()
        // FPS ve ping: sağ alt köşede tek satır (sol alttaki seviye/koordinat yazılarıyla çakışmaz)
        val ping = s.showPing && Mode.online // çevrimdışı sürümde ölçülecek bağlantı yok
        if (s.showFps || ping) {
            val d = density
            var x = sw - 10 * d
            val y = sh - 9 * d
            text.typeface = fontBold; text.textSize = 11 * d
            if (ping) {
                // ping: yeşil iyi, sarı orta, kırmızı kötü; bağlantı yoksa gri
                val pm = Online.ping()
                val col = when { pm < 0 -> 0xFF9A9A9A.toInt(); pm < 90 -> 0xFF7AE07A.toInt(); pm < 180 -> 0xFFF6D04A.toInt(); else -> 0xFFFF6A5A.toInt() }
                val t = if (pm < 0) "Ping —" else "Ping $pm ms"
                x -= text.measureText(t)
                drawText(c, t, x, y, 11 * d, col)
                // sinyal çubukları (1 kırmızı … 4 camgöbeği)
                val bars = when { pm < 0 -> -1; pm < 90 -> 3; pm < 180 -> 2; pm < 300 -> 1; else -> 0 }
                if (bars >= 0) com.zenvex.online.ui.UiArt.bitmap(context, "ping_$bars")?.let { b ->
                    val bs = 14 * d
                    x -= bs + 4 * d
                    tutOval.set(x, y - bs + 2 * d, x + bs, y + 2 * d); c.drawBitmap(b, null, tutOval, pixelPaint)
                }
                x -= 10 * d
            }
            if (s.showFps) {
                val t = "${fps.roundToInt()} FPS"
                text.textSize = 11 * d
                x -= text.measureText(t)
                drawText(c, t, x, y, 11 * d, 0xFF9AFF9A.toInt())
            }
        }
    }

    /** sahnenin bantları ve yazıları */
    // film yazıları her dilde kolay okunsun: altyazı telefonun düz yazısıyla, başlık ve haber bandı dar büyük yazıyla
    private val fontCaption: Typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
    private val fontHeadline: Typeface = ResourcesCompat.getFont(context, R.font.display_bold) ?: Typeface.DEFAULT_BOLD
    private fun captions(c: Painter) = cinema.draw(c, sw.toFloat(), sh.toFloat(), density, fontCaption, fontHeadline) { s, x, y, size, color, big -> drawText(c, s, x, y, size, color, false, if (big) fontHeadline else fontCaption, tr = false) }

    /** varış karartması: oyuna girerken ve ışınlanınca, görünen zemin çizilene dek dünya örtülür (parça parça belirmez) */
    private var arriving = false
    private var arrivedAt = 0L
    private var veil = 0f

    /** zemin dokuları yüklü bölge (değişince bölgenin kendi dokuları yüklenir, parçalar yeniden çizilir) */
    private var groundArea = -2

    private fun drawGround(c: Painter) {
        val ai = if (stage) com.zenvex.online.ui.areaIndexAt(areas, STAGE_X, STAGE_Y)
            // sahne oyuncudan uzakta geçebilir: zemin ve bölge sınırı kameranın gördüğü yere göre
            else if (cinema.on) com.zenvex.online.ui.areaIndexAt(areas, camX, camY)
            else com.zenvex.online.ui.areaIndexAt(areas, hud[Native.PX], hud[Native.PY])
        if (ai != groundArea && ai >= 0) {
            groundArea = ai
            nature.rays = areas[ai].id in setOf("forest", "burnt", "bswamp")
            GameSession.setRegion(ai, areas[ai].id)
            clearChunks()
        }
        // gerçek bölge haritası (mini harita ve büyük harita): bölgenin dokuları yüklenince bir kez
        if (ai >= 0 && groundReady) RegionMap.ensure(ai, areas, staticSprites)
        val x0 = floor((camX - viewW / 2) / CH).toInt() - 0
        val y0 = floor((camY - viewH / 2) / CH).toInt() - 0
        val x1 = floor((camX + viewW / 2) / CH).toInt()
        val y1 = floor((camY + viewH / 2) / CH).toInt()
        nature.swell(hud[Native.SWELL])
        if (nature.begin(c, time, frameDt, camX, camY, scale, sw, sh, if (stage) STAGE_X else hud[Native.PX], if (stage) STAGE_Y else hud[Native.PY])) { clearChunks(); RegionMap.repaint() }
        if (!stage) nature.foot(hud[Native.PX], hud[Native.PY], frameDt)
        if (nature.reflects()) {
            // kıyıdaki ağaç, kaya, yapı ve kahraman önce aynaya; karaya taşan kısmı zemin örter
            c.beginMirror()
            for (i in 0 until drawN) {
                val o = i * Native.STRIDE
                if (drawBuf[o].toInt() != Native.D_STATIC) continue
                val si = drawBuf[o + 1].toInt(); val sp = shape(si, drawBuf[o + 6]) ?: continue
                if (sp.h * sp.k < 34f) continue
                val page = atlas.page(sp, c) ?: continue
                nature.reflect(c, page, sp, drawBuf[o + 2], drawBuf[o + 3], if (nature.painted) coat(si, drawBuf[o + 6]) else null)
            }
            for (i in 0 until echoes) { val e = echo[i] ?: continue; atlas.page(e, c)?.let { nature.reflect(c, it, e, echoX[i], echoY[i], null, echoFlip[i]) } }
            echoes = 0; mirrored = true
            reflectHero(c)
            c.endMirror()
        } else { heroFrame = null; echoes = 0; mirrored = false }
        if (nature.drawWater(c)) angler.drawShadows(c, ::wx, ::wy, scale, nature.snow > 0.6f)
        // ilk kare / bölge değişimi (ışınlanma, yükleme ekranı arkası): görünenler eşzamanlı, sonra hep arka planda
        val sync = synchronized(chunks) { chunks.isEmpty() }
        if (!sync) startGroundWorker()
        if (!stage && hypot(camX - lastCamCX, camY - lastCamCY) > 640f) { arriving = true; arrivedAt = android.os.SystemClock.uptimeMillis() }
        var missing = false
        for (cy in y0..y1) for (cx in x0..x1) {
            val key = chunkKey(cx, cy)
            var b = synchronized(chunks) { chunks[key] ?: freshChunks.remove(key)?.let { placeChunk(c, key, it) } }
            if (b == null) {
                if (sync) {
                    val ok = synchronized(GameSession.lock) { Native.renderChunk(GameSession.handle, cx * CH.toFloat(), cy * CH.toFloat(), CH, chunkPx) }
                    if (ok != 0) {
                        val made = Bitmap.createBitmap(chunkPx, 0, CH, CH, CH, Bitmap.Config.ARGB_8888)
                        b = synchronized(chunks) { placeChunk(c, key, made) }
                        judge(key, chunkPx)
                        groundFill = chunkPx[CH * CH / 2 + CH / 2] or 0xFF000000.toInt()
                        groundReady = true
                    } else groundReady = false
                } else { requestChunk(key, true); missing = true }
            }
            val l = wx(cx * CH.toFloat()); val t = wy(cy * CH.toFloat())
            rect.set(l, t, l + CH * scale + 1, t + CH * scale + 1)
            if (b != null) c.draw(b, 0f, 0f, CH.toFloat(), CH.toFloat(), rect.left, rect.top, rect.right, rect.bottom, bmpPaint)
            else {
                // hazır olmayan yer düz renk durmaz: aynı bölgenin en sade parçası örter
                val plain = synchronized(chunks) { chunks[plainKey] }
                if (plain != null) c.draw(plain, 0f, 0f, CH.toFloat(), CH.toFloat(), rect.left, rect.top, rect.right, rect.bottom, bmpPaint)
                else { fill.color = groundFill; c.drawRect(rect, fill) }
            }
        }
        nature.drawShore(c)
        if (!missing || stage || android.os.SystemClock.uptimeMillis() - arrivedAt > 4000L) arriving = false
        veil = if (arriving) 1f else max(0f, veil - frameDt / 0.45f)
        if (sync) return
        // önceden yükleme: görüşün bir parça çevresi + gidiş yönünde iki parça ileri
        val vx = camX - lastCamCX; val vy = camY - lastCamCY
        lastCamCX = camX; lastCamCY = camY
        // koşudan hızlı kayan görüntüde (takla, araç, savrulma) iz kalır; ışınlanmada ve hareketi azaltta kalmaz
        // kendisi yerinde dururken kayan kamera (sahne, giriş, göl kıyısı) iz bırakmaz
        val ran = hypot(hud[Native.PX] - lastRunX, hud[Native.PY] - lastRunY); lastRunX = hud[Native.PX]; lastRunY = hud[Native.PY]
        val step = min(hypot(vx, vy), ran * 1.2f); val quick = if (frameDt > 0f && ran < 90f && !cinema.on && !Settings.current.reduceMotion && Settings.current.fx >= 2) ((step / frameDt - 260f) / 240f).coerceIn(0f, 1f) else 0f
        rushX = vx * scale / sw * 0.9f * quick; rushY = -vy * scale / sh * 0.9f * quick
        for (cy in y0 - 1..y1 + 1) for (cx in x0 - 1..x1 + 1) if (cx < x0 || cx > x1 || cy < y0 || cy > y1) requestChunk(chunkKey(cx, cy), false)
        if (kotlin.math.abs(vx) + kotlin.math.abs(vy) > 0.5f) {
            val dx = if (vx > 0.5f) 1 else if (vx < -0.5f) -1 else 0
            val dy = if (vy > 0.5f) 1 else if (vy < -0.5f) -1 else 0
            for (cy in y0..y1) for (cx in x0..x1) requestChunk(chunkKey(cx + dx * 2, cy + dy * 2), false)
        }
    }

    /** oyuncunun son çizilen karesi: su kenarında aksi görünsün */
    private var heroFrame: Figures.Frame? = null
    private var heroK = 1f
    private val mirrorInk = Ink()
    /** Kıyıda yürüyen zombi ve kişilerin son çizilen kareleri: sonraki karenin aynasına girer */
    private var mirrored = false; private var echoes = 0
    private val echo = arrayOfNulls<Sprite>(24); private val echoX = FloatArray(24); private val echoY = FloatArray(24); private val echoFlip = BooleanArray(24)
    private fun leaveEcho(sp: Sprite, x: Float, y: Float, flip: Boolean) {
        if (!mirrored || echoes >= echo.size || nature.depth(x, y + 40f) <= 0f && nature.depth(x, y + 110f) <= 0f) return
        echo[echoes] = sp; echoX[echoes] = x; echoY[echoes] = y; echoFlip[echoes++] = flip
    }
    private fun reflectHero(c: Painter) {
        val f = heroFrame ?: return
        heroFrame = null
        val x = hud[Native.PX]; val y = hud[Native.PY]
        if (nature.snow > 0.6f || nature.depth(x, y + 40f) <= 0f && nature.depth(x, y + 90f) <= 0f) return
        val sx = wx(x); val sy = wy(y)
        c.save(); c.scale(1f, -0.8f, sx, sy)
        f.draw(c, sx, sy, heroK, mirrorInk)
        c.restore()
    }

    /** Hazır olmayan parçanın yerine bölgenin ortalama zemin tonu (yeşil kare göze batmasın) */
    private var groundFill = 0xFF3E4A2E.toInt()

    /** Oyuncunun önünde kalan ağaç ve binalar: saydam çizilir, kahraman onların üstüne gelir, dalların altında silik kalmaz */
    private val thinned = HashSet<Int>()
    private fun thinAhead(c: Painter, from: Int, px: Float, py: Float) {
        if (!Settings.current.treeFade) return
        for (j in from + 1 until drawN) {
            val o = j * Native.STRIDE
            if (drawBuf[o + 3] > py + 1100f) break
            if (drawBuf[o].toInt() != Native.D_STATIC) continue
            val kind = drawBuf[o + 5].toInt()
            val sp = shape(drawBuf[o + 1].toInt(), drawBuf[o + 6]) ?: continue
            if (!tall(sp, kind) || drawBuf[o + 3] <= py + 10f) continue
            if (veils(sp, kind, drawBuf[o + 2], drawBuf[o + 3], px, py, 0f)) { thinned += j; drawStatic(c, o, px, py) }
        }
    }

    /** kahramanı örtebilen: ağaç, bina, kule ve belden yüksek çalı, kaya, tabela */
    private fun tall(sp: Sprite, kind: Int) = kind == 0 || kind == 4 || kind == 11 || (kind in 1..3 || kind == 5) && sp.ay * sp.k > 55f

    /** ağaç tacının kenarı boştur; bina kenarı doludur, oyuncu kenarda da tamamen gizlenir */
    private fun veils(sp: Sprite, kind: Int, x: Float, y: Float, x0: Float, y0: Float, ext: Float): Boolean {
        val w = sp.w * sp.k; val l = x - sp.ax * sp.k; val t = y - sp.ay * sp.k; val edge = w * 0.03f
        return x0 > l + edge - ext && x0 < l + w - edge + ext && y0 > t + 20 - ext * 0.5f && y0 < y + ext * 0.3f
    }

    /** Sabit nesnenin bugünkü çizimi: dört mevsimlik ağaç sırası gelince döner */
    private fun shape(si: Int, phase: Float): Sprite? = staticTurns.getOrNull(si)?.get(nature.turn(phase)) ?: staticSprites.getOrNull(si)
    /** Mevsim boyası; kış çiziminin karı üstündedir, ikinci kez karlanmaz */
    private fun coat(si: Int, phase: Float): FloatArray {
        val own = staticTurns[si] != null
        return nature.plant(staticGreen[si], if (own && nature.turn(phase) == Nature.WINTER) 0f else staticCover[si], phase, staticBroad[si] && !own, staticGreen[si] != 1f && !own && !staticSoft[si])
    }

    private fun drawStatic(c: Painter, o: Int, px: Float, py: Float) {
        val si = drawBuf[o + 1].toInt()
        if (si == blazeIndex) { drawBlaze(c, drawBuf[o + 2], drawBuf[o + 3], drawBuf[o + 6]); return }
        val phase = drawBuf[o + 6]
        val sp = shape(si, phase) ?: return
        val x = drawBuf[o + 2] + drawBuf[o + 7]
        val y = drawBuf[o + 3]
        val kind = drawBuf[o + 5].toInt()
        val sx = wx(x); val sy = wy(y)
        val w = sp.w * scale; val h = sp.h * scale
        // ekran dışı ise atla
        if (sx + w < 0 || sx - w > sw || sy - h > sh || sy + h * 0.3f < 0) return
        var paint: Ink = pixelPaint
        // ağaç / bina arkasında kalan oyuncuyu göstermek için saydamlaştır
        val lordNear = time - lordSeen < 0.5f
        if (Settings.current.treeFade && !staticDeck[si] && tall(sp, kind) && (py < y - 10 || lordNear && lordY < y - 10)) {
            // araçtayken ağaç hem daha çok saydamlaşır hem daha geniş alanda (araç uzun): araba/motor ağaç yaprağının altında silik kalmasın
            val veh = inVehicleNow()
            val ext = if (veh) 110f else 0f
            if (py < y - 10 && veils(sp, kind, x, y, px, py, ext) || lordNear && lordY < y - 10 && veils(sp, kind, x, y, lordX, lordY, ext)) {
                alphaPaint.alpha = if (kind in 1..5) 120 else if (veh) 48 else 72; paint = alphaPaint
            }
        }
        if (nature.painted) {
            val plant = coat(si, phase)
            if (plant[0] > 0f || plant[1] > 0f) {
                plantInk.plant = plant; plantInk.alpha = paint.alpha; plantInk.smooth = paint.smooth; paint = plantInk
            }
        }
        if (kind == 0) staticFoliage[si]?.let { nature.tree(x, y, sp.ay * sp.k, sp.w * sp.k, phase, it) }
        if (kind == 0 && Settings.current.wind) {
            val force = 0.5f + nature.wind * 2.2f
            val sway = (sin(time * (1.1f + nature.wind) + phase * 6.28f + x * 0.002f) * 0.9f + sin(time * 2.9f + phase * 3f) * 0.3f) * force + nature.wind * 0.8f
            atlas.draw(c, sp, sx, sy, scale, paint, lean = -sway * 0.012f * h * sp.k)
        } else if (!scenery.draw(c, atlas, si, sp, x, y, sx, sy, scale, paint, phase, time, nature, px, py, lightSources)) atlas.draw(c, sp, sx, sy, scale, paint)
        if (si == fallIndex) nature.cascade(c, sp, x, y)
        if (si == portalIndex) gateLight(c, x, y, sx, sy, sp.w * sp.k * scale)
        if (kind == 0 && felled.isNotEmpty()) felled[drawBuf[o + 4].toInt()]?.let { drawFelled(c, it, x, y, sx, sy, phase) }
        val hp = drawBuf[o + 8]
        if (hp >= 0) bar(c, sx, sy - sp.ay * sp.k * scale * 0.55f, 46 * density, hp, 0xFFE0C060.toInt())
        // ışık kaynakları
        if (kind == 7 || kind == 8) {
            if (kind == 8) {
                nature.fire(x, y)
                // alev odunların üstünde yanar, kazanın dibini yalar (yolcuların ateş yeri kampınkinden derindir)
                if (sp.ay * sp.k > 150f) nature.blaze(c, x, y - 64f, 60f) else nature.blaze(c, x, y - 17f, 46f)
            }
            val night = 1f - hud[Native.LIGHT]
            if (night > 0.05f) {
                val ly = if (kind == 7) y - sp.ay + 22 else y - 25
                val lx = if (kind == 7) x - sp.ax + sp.w * 0.5f else x
                lightSources += floatArrayOf(lx, ly, if (kind == 7) 420f else 380f, if (kind == 7) 1f else 2f)
                if (kind == 8) lightSources += floatArrayOf(lx, ly, 170f, 2f)
            }
            // kamp ateşi: seyrek, küçük piksel kıvılcımlar (kare, titreşen, sarıdan kora döner); eskiden iri sarı daireler çıkıyordu
            if (kind == 8 && Settings.current.particles && Math.random() < 0.09) {
                val life = 0.9f + Math.random().toFloat() * 0.7f
                particles += Particle(x + (Math.random().toFloat() - 0.5f) * 22, y, 26f, (Math.random().toFloat() - 0.5f) * 14, 0f,
                    55f + Math.random().toFloat() * 45, life, life, 0xFFFFD060.toInt(), 1.6f + Math.random().toFloat(), 4)
            }
        }
    }

    /** Devrilmekte olan ağaç: çizimi, nasıl gittiği (0 dibinden, 1 biçildi, 2 parçalandı), devrildiği yan */
    private class Felled(val sprite: Int, val how: Int, val d: Float) { var t = 0f; var landed = false }
    private val felled = HashMap<Int, Felled>()

    /** Gövde önce ters yana gerilir, sonra kendi ağırlığıyla hızlanarak yatar, yerde bir kez seker ve silinir; parçalanan ağacın tacı çöker */
    private fun drawFelled(c: Painter, f: Felled, x: Float, y: Float, sx: Float, sy: Float, phase: Float) {
        val sp = shape(f.sprite, phase) ?: return
        val k = sp.k * scale; val w = sp.w * k; val h = sp.ay * k
        val gone = if (f.how == SHATTER) 0.75f else FALL + 0.45f
        val fade = (1f - (f.t - gone) / 0.45f).coerceIn(0f, 1f)
        var ink: Ink = alphaPaint
        if (nature.painted) {
            plantInk.plant = coat(f.sprite, phase); plantInk.smooth = false; ink = plantInk
        }
        ink.alpha = (255 * fade).toInt()
        if (f.how == SHATTER) {
            // gövdenin alt yarısı kıymık olur, taç bütün hâlde aşağı çöker, yere vurunca basılıp dağılır
            val bare = h * 0.36f
            val drop = 0.5f * 1700f * scale * f.t * f.t
            val down = min(drop, bare); val hit = drop >= bare
            if (hit && !f.landed) { f.landed = true; weaponFx.crown(x + f.d * 46f, y, 62.5f); nature.shake(x, y, 90f, f.d, 3); shake(5f * near(x, y), 0.16f); Audio.play("treefall", near(x, y) * 0.6f, 1.4f, side = side(x, y)) }
            val u = down / bare; val rest = if (hit) (f.t - sqrt(2f * bare / (1700f * scale))) else 0f
            val press = if (hit) 0.16f * kotlin.math.exp(-rest * 10f) * kotlin.math.cos(rest * 26f) else -0.05f * u
            fill.color = alphaC(0xFF000000.toInt(), 0.24f * u * fade)
            c.drawOval(sx + f.d * 46f * scale - w * 0.42f, sy - h * 0.07f, sx + f.d * 46f * scale + w * 0.42f, sy + h * 0.07f, fill)
            c.save(); c.translate(sx + f.d * 46f * u * scale, sy - bare + down); c.rotate(f.d * 17f * u * u); c.scale(1f + press, 1f - press)
            atlas.drawPart(c, sp, 0f, 0f, 1f, (h - bare) / k / sp.h, -sp.ax * k, -h + bare, w - sp.ax * k, 0f, ink)
            c.restore()
            return
        }
        val stem = (if (f.how == CUT) 30f else 14f) * scale
        val u = (f.t / FALL).coerceIn(0f, 1f)
        val back = -3.5f * sin(min(u / 0.3f, 1f) * PI.toFloat())
        val over = f.t - FALL
        val hop = if (over > 0f) 6f * abs(sin(over * 16f)) * kotlin.math.exp(-over * 9f) else 0f
        val turn = f.d * (back + 86f * u * u * u - hop)
        val slip = if (f.how == CUT) f.d * 11f * scale * min(1f, f.t / 0.14f) else 0f
        // yere düşen gölgesi gövdeyle uzar
        fill.color = alphaC(0xFF000000.toInt(), 0.26f * u * fade)
        val far = h * u * u * f.d
        c.drawOval(min(sx, sx + far), sy - h * 0.09f, max(sx, sx + far), sy + h * 0.09f, fill)
        c.save(); c.translate(sx + slip, sy - stem); c.rotate(turn)
        // yatan taç yukarıdan görünür: eni basıklaşır
        c.scale(1f - 0.30f * u * u, 1f)
        val foot = (sp.ay - stem / k) / sp.h
        atlas.drawPart(c, sp, 0f, 0f, 1f, foot, -sp.ax * k, -h + stem, w - sp.ax * k, 0f, ink)
        c.restore()
    }

    /** Yanan yer: alev, çevresine vuran kızıl ışık ve havada titreyen kıvılcım */
    private fun drawBlaze(c: Painter, x: Float, y: Float, wide: Float) {
        nature.blaze(c, x, y, wide)
        nature.fire(x, y); nature.crackle(x, y, wide)
        val live = 0.52f + 0.07f * sin(time * 8f + x) * sin(time * 5.1f + y)
        lightSources += floatArrayOf(x, y - wide * 0.4f, wide * 5.2f, Scenery.FLAME.toFloat(), live)
        lightSources += floatArrayOf(x, y - wide * 0.4f, wide * 1.9f, Scenery.FLAME.toFloat(), live * 0.6f)
    }

    private val lightSources = ArrayList<FloatArray>()
    /** son bölge girişinin adı (karakollarda yerin kendi adı) ve hangi bölge için geldiği */
    private var zoneLabel = ""
    private var zoneLabelOf = -1

    private val zAnimNames = arrayOf("idle", "walk", "attack", "hurt", "death", "slam", "breath")
    private val tiers = arrayOf("", "basic", "police", "military", "titan")
    private val keyBuf = StringBuilder(48)

    private fun frameOf(anims: Map<String, IntArray>, anim: String, t: Float): Int {
        val a = anims[anim] ?: return 0
        val f = (t * a[1]).toInt()
        return if (a[2] == 1) f.mod(a[0]) else f.coerceAtMost(a[0] - 1)
    }

    /** [viewDir] sonucunun aynalanıp aynalanmayacağı (çizim iş parçacığı tek; ayırma yapmamak için alan) */
    private var viewFlip = false

    /**
     * Piksel aktör görünümü: yön 2/6 → yan kare (yön 6, sola bakar; 2 aynası), 3-5 → sırt (yön 4), diğerleri ön (yön 0, sola
     * bakar; 1-3 aynası). İstenen görünümün karesi yoksa ön görünüme düşer.
     */
    private fun viewDir(prefix: String, anim: String, dir: Int, f: Int): Int {
        if ((dir == 2 || dir == 6) && atlas.has(spriteKey(prefix, anim, 6, f))) { viewFlip = dir == 2; return 6 }
        if (dir in 3..5 && atlas.has(spriteKey(prefix, anim, 4, f))) { viewFlip = false; return 4 }
        viewFlip = dir in 1..3
        return 0
    }


    // ------------------------------------------------------------------ kalabalık için sprite arama önbelleği
    // Yaratık başına her karede "z/ad/anim_yön_kare" metni kurulup haritada aranıyordu (10 bin yaratıkta kare başına
    // 50 binden fazla String). Önek ve animasyon adı küçük tam sayıya çevrilir, sonuç (Sprite ya da yok) bir kez bulunur.
    private val keyIds = HashMap<String, Int>()
    private fun keyId(s: String): Int = keyIds.getOrPut(s) { keyIds.size }
    private val spriteMemo = HashMap<Long, Any>()
    private val noSprite = Any()
    private val zPrefixes = HashMap<String, String>()
    private fun zPrefix(name: String): String = zPrefixes.getOrPut(name) { "z/$name" }
    private fun spriteAt(prefix: String, anim: String, dir: Int, f: Int): Sprite? {
        val k = (keyId(prefix).toLong() shl 40) or (keyId(anim).toLong() shl 20) or ((dir and 0xFF).toLong() shl 12) or (f and 0xFFF).toLong()
        val v = spriteMemo[k]
        if (v != null) return v as? Sprite
        val sp = atlas[spriteKey(prefix, anim, dir, f)]
        spriteMemo[k] = sp ?: noSprite
        return sp
    }
    /** önceki karede çizilen yaratık sayısı: kalabalıkta gölge ve plaka seyreltilir */
    private var crowdPrev = 0
    private var crowdNow = 0
    private var platesNow = 0

    private fun spriteKey(prefix: String, anim: String, dir: Int, f: Int, suffix: String = ""): String {
        keyBuf.setLength(0)
        keyBuf.append(prefix).append('/').append(anim).append('_').append(dir).append('_').append(f).append(suffix)
        return keyBuf.toString()
    }

    /** Lobide kahraman: elindeki silah ve görünümüyle ateşin başında */
    private fun drawStage(c: Painter) {
        val x = STAGE_X + 74f; val y = STAGE_Y + 34f
        drawHero(c, hud[Native.CHARACTER].toInt().coerceIn(0, 3), x, y, wx(x), wy(y), 0, 0, time, 0f, -1f, hud[Native.WEAPON].toInt())
    }

    private fun drawHuman(c: Painter, o: Int) {
        if (stage && drawBuf[o + 11] == -1f) return
        val ch = drawBuf[o + 1].toInt()
        val x = drawBuf[o + 2]; val y = drawBuf[o + 3]
        val dir = drawBuf[o + 4].toInt()
        val animI = drawBuf[o + 5].toInt()
        val t = if (stage) time + o * 0.013f else drawBuf[o + 6]
        val flash = drawBuf[o + 7]
        val who = drawBuf[o + 11]
        val sx = wx(x)
        var sy = wy(y)
        if (sx < -300 || sx > sw + 300 || sy < -200 || sy > sh + 500) return
        if (ch >= 4 && drawNpc6(c, ch, x, y, sx, if (who <= -3f) sy - 235f * scale else sy, dir, t, if (drawBuf[o + 9] > 0f) drawBuf[o + 9] else 1f, animI == 1)) return
        // aura karakterin arkasında
        if (who == -1f && !stage && inputArr[5] > 0f && !inVehicleNow()) {
            // ağır vuruş doluyor: ayak dibinde kapanan halka, dolunca parlar
            val full = time - chargedAt < 5f && charge >= 1f
            val r = (if (full) 62f else 74f - 12f * charge) * scale
            c.effect(sx, sy, r, r * 0.5f, 0.37f, 8, if (full) 1f else charge * 0.79f, 0f, alphaC(if (full) 0xFFFFC23A.toInt() else 0xFFE8D8B0.toInt(), 0.45f + 0.55f * charge), 0xFFFFFBE8.toInt())
        }
        if (who == -1f && hud[Native.DEAD] < 0.5f && !cinema.on) {
            val tier = Aura.tierOf(hud[Native.LEVEL].toInt(), hud[Native.CHAR_LEVEL].toInt())
            if (tier >= 0) drawAura(c, ch, sx, sy, tier)
        }
        if (who <= -3f) sy -= 235f * scale  // kule platformu (4.6 m × cos35°)
        // ekipman kodu: silah + 32 × pelerin (draw.rs EQ_CLOAK)
        val wIdx = drawBuf[o + 10].toInt() % 32
        if (ch !in 0..3) return
        drawHero(c, ch, x, y, sx, sy, dir, animI, t, flash, who, wIdx)
        // isim etiketi: kafanın hemen üstü (sabit boy; silah ya da kalkan kare yüksekliğini değiştirmesin)
        val top = wy(y) - 1.95f * 62.5f * this.scale
        when {
            who == -1f -> {
                // açılışta adını henüz söylemedi: başının üstünde yazı durmaz
                if (localName.isNotEmpty() && hud[Native.OPENING] <= 0f) {
                    val t = Account.profile.value.optJSONObject("title")
                    plates += Plate(sx, top - 4 * density, localName, 0xFFFFFFFF.toInt(), -1f, false, localClan.ifEmpty { null }, CLAN_COLOR,
                        t?.optString("name")?.ifEmpty { null }, t?.optInt("rank") ?: 0, self = true, person = true)
                }
                if (hud[Native.SHIELD] > 0) shell(c, sx, sy - 62f * scale, 78f * scale, 86f * scale, 0f)
                if (Settings.current.particles && hud[Native.POISON] > 0 && Math.random() < 0.2)
                    particles += Particle(x, y, 60f, 0f, 0f, 40f, 0.8f, 0.8f, 0xFF9AFF40.toInt(), 4f, 3)
            }
            who >= 0f -> {
                val n = Online.lastNames.getOrNull(who.toInt()) ?: "Oyuncu"
                val cl = Online.lastClans.getOrNull(who.toInt())?.ifEmpty { null }
                val tt = Online.lastTitles.getOrNull(who.toInt())
                plates += Plate(sx, top - 4 * density, n, 0xFF7FE0FF.toInt(), -1f, false, cl, CLAN_COLOR, tt?.first?.ifEmpty { null }, tt?.second ?: 0, person = true)
                // dokunulunca oyuncu menüsü (fısıltı, takas, arkadaş, profil, şikâyet)
                Online.lastIds.getOrNull(who.toInt())?.let { u -> synchronized(playerBoxes) { playerBoxes += PlayerBox(sx - 34 * density, top - 10 * density, sx + 34 * density, sy + 6 * density, u, n) } }
            }
            who <= -2f && ch == 5 -> plates += Plate(sx, top - 4 * density, "Tüccar", 0xFFFFD34A.toInt(), -1f, false, "Alışveriş")
        }
    }

    // ------------------------------------------------------------------ kahramanlar
    private val weaponFx = WeaponEffects()
    private var frameDt = 0.016f
    /** aktör başına yumuşatılmış bakış yönü (derece) */
    private val facing = HashMap<String, Float>()
    /** uzak sürücülerin son konumu ve yumuşatılmış hızı (tekerlek dönüşü için) */
    private val riderVel = HashMap<String, FloatArray>()
    /** yerel kahramanın son karesi: zaman, silah (Wk), namlu ucu (ekran dünyası) — ateş/vuruş efektleri buradan çıkar */
    private var heldT = -9f
    /** keskin silahlar: savuruş ve isabet sesi ağır silahlardan ayrı */
    private val BLADES = setOf(WeaponEffects.KNIFE, WeaponEffects.KATANA, WeaponEffects.CLAW, WeaponEffects.BLOOD, WeaponEffects.ICE)
    private var heldWeapon = 0
    private var drinkT = -10f
    /** kullanılan eşyanın simgesi: baş üstünde kısa süre görünür */
    private var useIcon: Sprite? = null
    private var useIconT = -10f
    private var heldMx = 0f
    private var heldMy = 0f
    /** silahın arka ucu (roketatar arka alevi) ve kombonun vuruş sırası */
    private var heldRx = 0f
    private var heldRy = 0f
    private var heldStage = 0
    /** Gölge düşüren her şey bir kez kaydedilir: ayağının yeri ve silueti. Işık katmanında güneş, ateş, fener ve namlu alevi için ayrı ayrı yere yatar */
    private class Caster { var x = 0f; var y = 0f; var tall = 0f; var wide = 0f; var strength = 1f; var draw: ((Ink) -> Unit)? = null; var still = -1; var gap = 0f }
    private val casters = ArrayList<Caster>()
    private var casting = 0
    private fun caster(x: Float, y: Float, tall: Float, wide: Float): Caster {
        if (casting == casters.size) casters += Caster()
        return casters[casting++].also { it.x = x; it.y = y; it.tall = tall; it.wide = wide; it.strength = 1f; it.draw = null; it.still = -1 }
    }
    private val meshKept = ArrayList<FloatArray>()
    private var meshUsed = 0
    /** O anki ağ köşelerinin kopyası (siluet kare sonunda yeniden çizilir) */
    private fun keepMesh(): FloatArray {
        if (meshUsed == meshKept.size) meshKept += FloatArray(meshVerts.size)
        return meshKept[meshUsed++].also { meshVerts.copyInto(it) }
    }

    /** [draw] silueti verilen boyayla olduğu yere çizer; [contact]: ayağın altındaki küçük koyu temas lekesinin genişliği (px) */
    private fun castShadow(c: Painter, sx: Float, sy: Float, contact: Float, strength: Float = 1f, rim: Boolean = false, draw: (Ink) -> Unit) {
        if (contact > 0f) moonEdge(c, min(strength, 1f), rim, draw)
        if (!Settings.current.shadows) return
        caster(sx, sy, 110f * scale, max(contact, 40f * scale)).also { it.strength = min(1f, strength); it.draw = draw }
        fill.color = alphaC(0xFF000000.toInt(), 0.30f * min(1f, strength))
        c.drawOval(sx - contact / 2f, sy - contact * 0.12f, sx + contact / 2f, sy + contact * 0.12f, fill)
    }

    private val edgePaint = Ink()

    /** Gece çizimin çevresine düşen ince ay ışığı: koyu giysi koyu zeminde kaybolmaz. [bold]: oyuncu ve yanındaki, dört yandan ve daha parlak */
    private fun moonEdge(c: Painter, strength: Float, bold: Boolean, draw: (Ink) -> Unit) {
        val a = ((nature.night - 0.2f) * 1.6f).coerceIn(0f, 1f) * strength * (if (bold) 0.58f else 0.42f)
        if (a < 0.04f || !bold && crowdPrev > 120) return
        edgePaint.tint = if (bold) 0xFFFFE9C8.toInt() else 0xFFA9BCD8.toInt()
        edgePaint.alpha = (a * 255f).toInt()
        val d = max(1.2f, 1.1f * scale)
        for (i in 0 until if (bold) 4 else 2) {
            c.save(); c.translate(if (i == 0) -d else if (i == 1) d else 0f, if (i == 2) -d else if (i == 3) d else -d * 0.4f)
            draw(edgePaint)
            c.restore()
        }
    }

    /** Siluet çıkarılamayan (gökteki, dönen, aracın içi) şeyler için yalnız yer lekesi: ayarla birlikte kapanır */
    private fun groundBlob(c: Painter, sx: Float, sy: Float, rx: Float, ry: Float, a: Float) {
        if (!Settings.current.shadows) return
        fill.color = alphaC(0xFF000000.toInt(), a)
        c.drawOval(sx - rx, sy - ry, sx + rx, sy + ry, fill)
    }

    /** Ayak tozu zamanlayıcıları (aktör başına) */
    private val footT = HashMap<String, Float>()

    /**
     * Kahraman: gövde karesi, eldeki silah ve kanat (Figures). Sayfa henüz açılmadıysa aktörün son karesi görünür.
     */
    private fun drawHero(c: Painter, ch: Int, x: Float, y: Float, sx: Float, sy: Float, dir: Int, animI: Int, t: Float, flash: Float,
                           who: Float, wIdx: Int): Boolean {
        if (!Figures.ready) return false
        val id = when {
            who == -1f -> "me"
            who >= 0f -> "r" + (Online.lastIds.getOrNull(who.toInt()) ?: who.toInt().toString())
            else -> return false
        }
        // bakış: çekirdeğin 8 yönüne en kısa yoldan yumuşak dönüş; saldırı, ateş ve takla anında döner
        val target = dir * 45f
        val prev = facing[id]
        val yaw = if (prev == null || animI == 3 || animI == 4 || animI == 13 || animI == 40) target else {
            val d = ((target - prev) % 360f + 540f) % 360f - 180f
            val step = 900f * frameDt
            prev + d.coerceIn(-step, step)
        }
        if (facing.size > 80) facing.clear()
        facing[id] = (yaw % 360f + 360f) % 360f
        // uzak oyuncu araçta: aracıyla birlikte (sürüş pozu yerine motosiklet / araba + sürücü)
        if (animI == 12 && who >= 0f) {
            val vk = Online.lastIds.getOrNull(who.toInt())?.let { Online.position(it) }?.getOrNull(9)?.toInt() ?: -1
            if (vk == 1 || vk == 2) {
                if (riderVel.size > 60) riderVel.clear()
                val rv = riderVel.getOrPut(id) { floatArrayOf(x, y, 0f) }
                val sp = hypot(x - rv[0], y - rv[1]) / frameDt.coerceAtLeast(1e-3f)
                rv[0] = x; rv[1] = y; rv[2] += (sp.coerceAtMost(1500f) - rv[2]) * min(1f, frameDt * 5f)
                if (vk == 1) { if (drawRide(c, "r$id", x, y, sx, sy, yaw, rv[2], ch, 1f, false, dir)) return true }
                else atlas["x8/car/$dir"]?.let { drawBody(c, it, "r$id", x, y, sx, sy, rv[2], ch, 1f, false, dir, 2); return true }
            }
        }
        val pxPerM = 62.5f * scale
        val weapon = weaponFigures.getOrElse(wIdx) { "" }
        // iksir içerken durunca el ağza kalkar
        val drinking = who == -1f && animI in intArrayOf(0, 5, 7) && (time - drinkT) in 0f..0.9f
        val iron = who == -1f && (animI == 17 && hud[Native.TOOL_AXE] >= 2f || animI == 18 && hud[Native.TOOL_PICK] >= 2f)
        val fr = Figures.hero(id, Figures.HEROES[ch], weapon, if (drinking) 20 else animI, if (drinking) (time - drinkT) / 0.9f else t, yaw,
            if (who == -1f) Skins.wings else "", iron, c) ?: return false
        val k = pxPerM / fr.density
        if (who == -1f) { heroFrame = fr; heroK = k }
        val skin = when { who == -1f -> Skins.char; who >= 0f -> Online.lastSkins.getOrNull(who.toInt()) ?: ""; else -> "" }
        val paint = when {
            flash == 1f -> struck(0.55f)
            flash == 2f -> { tintPaint.tint = 0x66FFD34A; tintPaint }
            skin.isNotEmpty() -> skinPaint(skin, false)
            else -> bmpPaint
        }
        // kanat efektleri: kor, parıltı, boşluk kıvılcımı sırtın iki yanından süzülür (yerel oyuncu; yalnız yönetici taktığı kanatla)
        if (who == -1f && Skins.wings.isNotEmpty() && Settings.current.particles && Math.random() < 0.55) {
            val sd = if (Math.random() < 0.5) -1f else 1f
            val wx = x + sd * (20f + Math.random().toFloat() * 64f); val h0 = 50f + Math.random().toFloat() * 70f
            val rv = Math.random().toFloat()
            when (Skins.wings) {
                "wings_ash" -> particles += Particle(wx, y + 6f, h0, sd * 10f * rv, 0f, 38f + 50f * rv, 1.1f, 1.1f, 0xFFFF8A2A.toInt(), 2.4f + rv, 4)
                "wings_dragon" -> if (rv < 0.6f) particles += Particle(wx, y + 6f, h0, sd * 14f * rv, 0f, 30f + 40f * rv, 1.0f, 1.0f, 0xFFFF4A3A.toInt(), 2.6f, 4)
                    else particles += Particle(wx, y + 8f, h0 + 10f, sd * 20f, 0f, 22f, 0.9f, 1.2f, 0xFF3A2428.toInt(), 5f, 1)
                "wings_titan" -> particles += Particle(wx, y + 6f, h0, sd * 12f * rv, 0f, 26f + 30f * rv, 1.0f, 1.0f, 0xFFB07AFF.toInt(), 3.2f, 3)
                "wings_s1" -> particles += Particle(wx, y + 6f, h0, sd * 8f * rv, 0f, 20f + 24f * rv, 1.2f, 1.2f, 0xFFA8D8FF.toInt(), 3.0f, 3)
            }
        }
        if (skin.isNotEmpty() && Settings.current.particles) {
            val tc = Skins.trail(skin)
            if (tc != 0 && Math.random() < 0.18) particles += Particle(x + (Math.random().toFloat() - 0.5f) * 50f, y, 20f + Math.random().toFloat() * 90f,
                (Math.random().toFloat() - 0.5f) * 30f, 0f, 35f + Math.random().toFloat() * 30f, 0.9f, 0.9f, tc, 3.5f, 3)
        }
        castShadow(c, sx, sy, pxPerM * 0.46f, 1.45f, rim = true) { fr.draw(c, sx, sy, k, it) }
        // koşarken / yürürken ayak tozu: adımda iki küçük bulut, yüzeyin renginde (asfaltta çok ince); varlıkların altına çizilir
        // (tür 8): aşağı koşarken arkada kalan toz karakterin gövdesini örtmez
        if (Settings.current.particles && (animI == 1 || animI == 2 || animI == 6 || animI == 8)) {
            if (footT.size > 60) footT.clear()
            val left = (footT[id] ?: 0f) - frameDt
            if (left <= 0f) {
                val run = animI == 2
                footT[id] = if (run) 0.14f else 0.30f
                val dv = Math.toRadians(dir * 45.0)
                val fdx = sin(dv).toFloat(); val fdy = cos(dv).toFloat()
                repeat(if (run) 2 else 1) {
                    val sd = Math.random().toFloat() - 0.5f
                    particles += Particle(x + sd * 12f - fdx * 8f, y + 4f - fdy * 4f, 1f, -fdx * (16f + Math.random().toFloat() * 26f) + sd * 24f, -fdy * 8f,
                        12f + Math.random().toFloat() * 14f, 0.5f + Math.random().toFloat() * 0.25f, 0.75f, dustColor(surface()), if (run) 4.4f else 2.8f, 8)
                }
            } else footT[id] = left
        }
        if (who == -1f) {
            // takla: her 35 ms'de bir art görüntü bırak, eskileri sönerek çiz
            if (animI == 13 && time - ghostT > 0.035f) { ghosts += Ghost(x, y, "", false, 0.32f, fr.copy()); ghostT = time }
            for (g in ghosts) {
                val gf = g.fr ?: continue
                ghostPaint.alpha = (g.life / 0.32f * 150).toInt().coerceIn(0, 255)
                gf.draw(c, wx(g.x), wy(g.y), 62.5f * scale / gf.density, ghostPaint)
            }
        }
        fr.draw(c, sx, sy, k, paint)
        // efekt noktaları (kare koordinatı → ekran dünyası)
        val p = fr.pts
        fun ex(i: Int) = camX + (sx + p[i] * k - sw / 2f) / scale
        fun ey(i: Int) = camY + (sy + p[i + 1] * k - sh / 2f) / scale
        val wk = p[12].toInt()
        if (wk != 0) {
            weaponFx.actor(id, wk, ex(0), ey(0), ex(2), ey(2), p[10], y, animI == 4 || animI == 17 || animI == 18, frameDt, 62.5f)
        }
        if (who == -1f) { heldT = time; heldWeapon = wk; heldMx = ex(4); heldMy = ey(4); heldRx = ex(13); heldRy = ey(13); heldStage = p[15].toInt() }
        return true
    }

    // ------------------------------------------------------------------ V6 NPC'ler
    private val npc6Names = arrayOf("guard", "merchant", "quest", "doctor", "mechanic", "trainer", "guard", "wizard", "commander", "fisher", "mira")
    private val npc6Plate = arrayOf(null, "Tüccar Marco" to "Tüccar", "Yaşlı Silas" to "Görevci", "Doktor Elena" to "Doktor",
        "Tamirci Viktor" to "Tamirci", "Eğitmen Jack" to "Köpek Eğitmeni", "Rehber" to "Öğretici", "Büyücü Aldric" to "Işınlanma",
        "Komutan Diana" to "Komutan", "Balıkçı Nadya" to "Balıkçı")
    /** Görev hedefleri (ekran kenarı oku) ve etkin rehber adımı (öğretici okları) */
    private data class QuestTarget(val x: Float, val y: Float, val label: String, val guide: Boolean)
    private val questTargets = ArrayList<QuestTarget>()
    @Volatile var guideStep = ""
        private set
    /** NPC başı görev işareti: ch → "!" (görev var) / "?" (teslim) */
    private val questMarks = HashMap<Int, String>()
    private var questPollT = 0f

    // ---- kişisel üs sandıkları (çanta işçisi): Rust "chests" görünümünden yarım saniyede bir
    private class ChestMark(val x: Float, val y: Float, val id: String, val used: Int, val cap: Int)
    private val chestMarks = ArrayList<ChestMark>()
    private var chestPollT = 0f
    @Volatile private var nearChest = -1

    private fun pollChests() {
        val j = GameSession.ui("chests")
        val l = j.optJSONArray("list")
        val out = ArrayList<ChestMark>()
        for (i in 0 until (l?.length() ?: 0)) {
            val o = l!!.getJSONObject(i)
            out += ChestMark(o.getDouble("x").toFloat(), o.getDouble("y").toFloat(), o.optString("id"), o.optInt("used"), o.optInt("cap"))
        }
        synchronized(chestMarks) { chestMarks.clear(); chestMarks.addAll(out) }
        nearChest = j.optInt("near", -1)
    }

    /** Sandıklar: sandık görseli (ahşap / askerî), yakındaysa doluluk plakası. */
    private fun drawChests(c: Painter) {
        synchronized(chestMarks) {
            for ((i, m) in chestMarks.withIndex()) {
                val sx = wx(m.x); val sy = wy(m.y)
                if (sx < -200 || sy < -200 || sx > sw + 200 || sy > sh + 300) continue
                // V20: üsteki sandık üretim ekranındaki görseliyle (ahşap / demir / askerî) aynı; büyütülür, piksel keskin.
                // Yanındayken hafifçe zıplar ve altında altın ışık (dünyadaki ganimet sandıklarından ayrı görünür)
                val icon = atlas["i/" + m.id]
                val sp = icon ?: atlas[when (m.id) { "chest_wood" -> "s/chest_wood"; "chest_iron" -> "s/chest_iron"; else -> "s/chest_mil" }]
                if (sp != null) {
                    val k = if (icon == null) 1f else when (m.id) { "chest_wood" -> 1.7f; "chest_iron" -> 1.85f; else -> 2f }
                    val near = i == nearChest
                    val lift = if (near) (2f + 2f * sin(time * 6f)) * scale else 0f
                    if (near) {
                        fill.color = 0x55FFD34A
                        rect.set(sx - 40 * scale, sy - 9 * scale, sx + 40 * scale, sy + 9 * scale)
                        c.drawOval(rect, fill)
                    }
                    castShadow(c, sx, sy, 56 * scale) { p -> atlas.draw(c, sp, sx, sy, scale * k, p) }
                    atlas.draw(c, sp, sx, sy - lift, scale * k, pixelPaint)
                }
                if (i == nearChest) drawText(c, "Sandık ${m.used}/${m.cap}", sx - 34 * density, sy - 70 * scale, 12 * density, 0xFFFFD34A.toInt())
            }
        }
    }
    /** dokunarak menü açmak için uzak oyuncuların ekran kutuları */
    private class PlayerBox(val l: Float, val t: Float, val r: Float, val b: Float, val uid: String, val name: String)
    private val playerBoxes = ArrayList<PlayerBox>()
    /** dokunarak konuşmak için NPC'lerin ekran kutuları: ch, sol, üst, sağ, alt */
    private val npcBoxes = ArrayList<FloatArray>()
    private val npc6Bmp = HashMap<String, android.graphics.Bitmap?>()
    private val meshW = 4
    private val meshH = 10
    private val meshVerts = FloatArray((meshW + 1) * (meshH + 1) * 2)
    /** Yakındaki konuşulabilir NPC (karakter kodu 5-9), her karede çizim sırasında güncellenir. */
    private var nearNpc = -1
    private var nearNpcD = Float.MAX_VALUE

    /** Kök Kapısı'nın kemerinin içindeki yeşil alev ve çevresine düşen ışık; [w] kapının ekrandaki eni */
    private fun gateLight(c: Painter, x: Float, y: Float, sx: Float, sy: Float, w: Float) {
        val beat = 0.62f + 0.10f * sin(time * 1.7f)
        c.effect(sx, sy - w * 0.34f, w * 0.24f, w * 0.36f, 0.77f, 0, beat, 0f, 0xB02FD8B8.toInt(), 0xC0D8FFF2.toInt())
        c.effect(sx, sy + w * 0.02f, w * 0.34f, w * 0.16f, 0.4f, 3, (time * 0.35f) % 1f, 0f, 0xA02FD8B8.toInt(), 0xC0B8FFE8.toInt())
        lightSources += floatArrayOf(x, y - 90f, 460f, 3f, 0.48f + 0.05f * sin(time * 1.7f))
    }

    /**
     * Piksel NPC: tek görsel, çalışma anında ızgara (mesh) ile canlandırılır — göğüs nefesle genişler ve kalkar,
     * üst gövde hafifçe salınır; ek animasyon karesi yok (APK'ya yük yok). Görseller sağa bakar; oyuncu soldaysa aynalanır.
     */
    private fun drawNpc6(c: Painter, ch: Int, x: Float, y: Float, sx: Float, sy: Float, dir: Int, t: Float, size: Float = 1f, walking: Boolean = false): Boolean {
        val name = npc6Names.getOrNull(ch - 4) ?: return false
        // Aldric yalnız kamptadır; bölgelerde onun yerine Kök Kapısı durur
        val gate = ch == 11 && !cinema.on && hypot(x - STAGE_X, y - 300f * 64f) > 700f
        val child = size < 1f
        val w: Float; val top: Float
        if (gate) {
            val sp = atlas["s/root_gate"] ?: return false
            w = sp.w * sp.k * scale * 0.72f; top = sy - w * 0.95f
            castShadow(c, sx, sy, w * 0.5f) { p -> atlas.draw(c, sp, sx, sy + 26f * scale, scale * 0.72f, p) }
            atlas.draw(c, sp, sx, sy + 26f * scale, scale * 0.72f, pixelPaint)
            gateLight(c, x, y, sx, sy + 10f * scale, w)
        } else {
            // çizimler önden, sağdan ve arkadan; sol yan sağın aynasıdır, çapraz bakan yana döner
            val who = if (child) "girl" else name
            val way = when (dir) { 0 -> 0; 4 -> 4; else -> 2 }
            val key = if (atlas.has("npc/${who}_$way")) "npc/${who}_$way" else "npc/$who"
            val flip = dir in 5..7
            val sp = atlas[key] ?: return false
            // önden bakarken arada bir göz kırpar
            val lid = "npc/${who}_blink"
            val shown = when {
                who == "fisher" -> "npc/fisher_rod_${ROD[(t * 5f).toInt() % ROD.size]}"
                way == 0 && !walking && (t + ch * 1.3f) % 4.3f < 0.13f && atlas.has(lid) -> lid
                else -> key
            }
            val bmp = npc6Bmp.getOrPut(shown) { atlas.extract(shown) } ?: return false
            val k = sp.k * scale * (if (child) 1f else size)
            w = sp.w * k; val h = sp.h * k
            // yürüyen kişinin sekiz karesi: bacaklar, kollar ve etek kendi çiziminden hareket eder
            val step = if (walking) atlas["npc/${who}_walk_${way}_${(t * 8.5f / size.coerceAtLeast(0.7f)).toInt() % 8}"] else null
            if (!child) leaveEcho(step ?: sp, x, y, flip)
            if (step != null) {
                val z = scale * (if (child) 1f else size)
                top = sy - sp.ay * k
                castShadow(c, sx, sy, w * 0.6f, rim = hud[Native.OPENING] > 0f) { p -> atlas.draw(c, step, sx, sy, z, p, flip) }
                atlas.draw(c, step, sx, sy, z, pixelPaint, flip)
            } else {
            val left = sx - sp.ax * k; top = sy - sp.ay * k
            val ph = ch * 1.7f
            val breath = sin(t * 2.1f + ph)
            val sway = sin(t * 1.05f + ph * 0.6f)
            var i = 0
            for (j in 0..meshH) {
                val v = j.toFloat() / meshH
                val up = ((0.62f - v) / 0.62f).coerceIn(0f, 1f)
                for (q in 0..meshW) {
                    val u = q.toFloat() / meshW
                    var vx = left + u * w + (u - 0.5f) * w * 0.014f * breath * up + sway * w * 0.012f * (1 - v) * (1 - v)
                    val vy = top + v * h - h * 0.006f * (breath + 1f) * up
                    if (flip) vx = 2 * sx - vx
                    meshVerts[i++] = vx; meshVerts[i++] = vy
                }
            }
            run { val kept = keepMesh(); castShadow(c, sx, sy, w * 0.6f, rim = hud[Native.OPENING] > 0f) { p -> c.drawBitmapMesh(bmp, meshW, meshH, kept, p) } }
            c.drawBitmapMesh(bmp, meshW, meshH, meshVerts, pixelPaint)
            }
        }
        // çocuğun elinde küçük bir fener: gecenin içinde izlenir
        if (child) lightSources += floatArrayOf(x, y - 34f, 270f, 2f, 0.85f)
        if (child || cinema.on) return true
        // büyücü: çevresinde yükselen mavi-mor kıvılcımlar
        if (ch == 11 && Settings.current.particles && Math.random() < 0.25)
            particles += Particle(x + ((Math.random() - 0.5) * 70).toFloat(), y - 20f, 10f, 0f, 0f, 90f, 1.1f, 1.1f,
                if (Math.random() < 0.5) 0xFF8AD8FF.toInt() else 0xFFC890FF.toInt(), 3.5f, 3)
        val px = hud[Native.PX]; val py = hud[Native.PY]
        val d = kotlin.math.hypot(px - x, py - y)
        if (ch >= 5 && d < 170f && d < nearNpcD) { nearNpc = ch; nearNpcD = d }
        if (ch >= 5) npcBoxes += floatArrayOf(ch.toFloat(), sx - w * 0.4f, top, sx + w * 0.4f, sy, d)
        (if (gate) "Kök Kapısı" to "Işınlanma" else npc6Plate.getOrNull(ch - 4))?.let { (n, sub) -> plates += Plate(sx, top - 4 * density, n, 0xFFFFD34A.toInt(), -1f, false, sub) }
        questMarks[ch]?.let { m ->
            questMark(c, if (m == "?") ASK else NEWS, sx, top - 30 * density + sin(time * 3.2f) * 3.5f * density)
        }
        return true
    }

    /** Başın üstünde süzülen görev işareti: kutusuz, dövme altın; üstü ışık alır, altı koyulaşır, üstünden ara ara parıltı geçer */
    private fun questMark(c: Painter, shape: Array<String>, cx: Float, bottom: Float) {
        val u = max(1f, (2f * density).roundToInt().toFloat()); val wide = shape[0].length; val tall = shape.size
        val x0 = (cx - wide * u / 2f).roundToInt().toFloat(); val y0 = (bottom - tall * u).roundToInt().toFloat()
        val sweep = (time * 0.7f + cx * 0.001f) % 2.4f * 10f
        for (pass in 0..1) for (j in 0 until tall) for (i in 0 until wide) {
            if (shape[j][i] == ' ') continue
            val x = x0 + i * u; val y = y0 + j * u
            if (pass == 0) { fill.color = 0xFF1C0F07.toInt(); c.drawRect(x - u, y - u, x + 2 * u, y + 2.4f * u, fill); continue }
            val edge = i == 0 || shape[j][i - 1] == ' ' || j == 0 || shape[j - 1][i] == ' '
            val under = j == tall - 1 || shape[j + 1][i] == ' '
            fill.color = when {
                abs(i + j - sweep) < 1.1f -> 0xFFFFFFF0.toInt()
                under -> 0xFFB4661A.toInt()
                edge -> 0xFFFFF0A6.toInt()
                j * 2 > tall -> 0xFFEFA22C.toInt()
                else -> 0xFFFFC942.toInt()
            }
            c.drawRect(x, y, x + u, y + u, fill)
        }
    }
    private val NEWS = arrayOf("####", "####", "####", "####", " ## ", " ## ", " ## ", "    ", " ## ", " ## ")
    private val ASK = arrayOf(" ##### ", "#######", "##   ##", "     ##", "   ####", "   ### ", "   ##  ", "       ", "   ##  ", "   ##  ")

    // ------------------------------------------------------------------ V8 devlet üsleri
    private val friendPaint = Ink(smooth = false).apply { skin = floatArrayOf(0.78f, 0.86f, 1f, 0f, 0.03f, 0.08f, 0.16f) }
    private val deadPaint = Ink(smooth = false)
    @Volatile private var baseNear: JSONObject? = null
    private var baseNearT = 0f

    /** V10 asker karelerinde namlu ucu (sağa bakan görselde genişlik/yükseklik oranı) */
    private val soldierTip = mapOf(
        "npc/soldier_aim_s" to (0.99f to 0.2f), "npc/soldier_fire" to (0.8f to 0.23f), "npc/soldier_crouch" to (0.99f to 0.27f),
        "npc/sniper_aim_s" to (0.99f to 0.26f), "npc/sniper_kneel" to (0.99f to 0.24f), "npc/sniper_recoil" to (0.8f to 0.27f))

    /**
     * Devlet üssü askeri: asker görseli ızgarayla nefes alır, yürürken sallanır, ateşte geri teper; elde çizimle tüfek
     * (keskin nişancıda dürbünlü uzun namlu) nişan açısına döner. Keskin nişancı nişan alırken kırmızı lazer çizer.
     * Kayıt: [10, tür(+2 kule), x, y, açı, durum, t, efekt(1 vuruş, 2 ölümsüz), can, seviye, düşman+lazerMesafe*2, ölüm/nişan].
     */
    private fun drawSoldier(c: Painter, o: Int) {
        val kf = drawBuf[o + 1].toInt(); val kind = kf % 4; val sniper = kind == 1; val tower = kf >= 4
        val x = drawBuf[o + 2]; val y = drawBuf[o + 3]; val face = drawBuf[o + 4]
        val state = drawBuf[o + 5].toInt(); val t = drawBuf[o + 6]; val fxf = drawBuf[o + 7].toInt()
        val hp = drawBuf[o + 8]; val lv = drawBuf[o + 9].toInt()
        val hv = drawBuf[o + 10].toInt(); val hostile = hv and 1 == 1; val aimD = (hv shr 1).toFloat()
        val extra = drawBuf[o + 11]
        val sx = wx(x); var sy = wy(y)
        if (tower) sy -= 235f * scale
        if (sx < -300 || sx > sw + 300 || sy < -300 || sy > sh + 400) return
        val dirX0 = cos(face); val dirY0 = sin(face)
        if ((kind == 2 || kind == 3) && drawBot(c, kind, x, y, sx, sy, face, state, t, fxf, hp, lv, hostile, extra)) return
        val who = if (sniper) "sniper" else "soldier"
        // V10 yan görünüm pozları (sağa bakar): devriye, nişan, ateş, kulede çömelme, şarjör, dürbün, vurulma, düşüş, ölü.
        // Yukarı bakarken V8 sırt, kameraya doğru nişanda V8 ön karesi.
        val walk = ((t * 9.5f).toInt() and 7)
        val key = when {
            state == 4 -> when {
                extra < 0.2f -> "npc/${who}_hit"
                !sniper && extra < 0.5f -> "npc/soldier_falling"
                else -> "npc/${who}_dead"
            }
            fxf == 1 && state != 3 -> "npc/${who}_hit"
            dirY0 < -0.55f && state == 1 -> if (sniper) SNIPER_UP[walk] else SOLDIER_UP[walk]
            dirY0 < -0.55f && state != 0 -> "npc/${who}_back"
            dirY0 > 0.75f && state >= 2 -> "npc/${who}_aim"
            state == 3 -> if (sniper) "npc/sniper_recoil" else if (tower) "npc/soldier_crouch" else "npc/soldier_fire"
            state == 2 -> if (sniper) (if (tower) "npc/sniper_kneel" else "npc/sniper_aim_s") else if (tower) "npc/soldier_crouch" else "npc/soldier_aim_s"
            state == 1 -> if (sniper) SNIPER_STEP[walk] else SOLDIER_STEP[walk]
            sniper -> if ((t / 5f).toInt() % 3 == 2) "npc/sniper_bolt" else "npc/sniper_scan"
            else -> if ((t / 6f).toInt() % 4 == 3) "npc/soldier_reload" else "npc/soldier_aim"
        }.let { if (atlas[it] != null) it else if (atlas["npc/${who}_idle"] != null) "npc/${who}_idle" else "npc/soldier" }
        val v8 = key != "npc/soldier"
        val tip = soldierTip[key]
        val sp = atlas[key] ?: run { placeholder(c, sx, sy, if (hostile) 0xFF8A3A2A.toInt() else 0xFF3A6AAA.toInt()); return }
        val bmp = npc6Bmp.getOrPut(key) { atlas.extract(key) } ?: return
        val k = sp.k * scale
        val w = sp.w * k; val h = sp.h * k
        val dirX = cos(face); val dirY = sin(face)
        // nişan karesi sağa bakar; arka karede tüfek sola dönük
        val flip = if ("_back" in key) dirX > 0f else dirX < 0f
        val dead = state == 4
        c.save()
        var ox = 0f; var oy = 0f
        if (state == 3) ox -= dirX * 5f * scale
        if (dead) {
            val f = (extra / 0.45f).coerceIn(0f, 1f)
            if (key.endsWith("_idle") || key == "npc/soldier") c.rotate((if (flip) 1f else -1f) * 84f * f, sx, sy)
            deadPaint.alpha = (255 * (1f - ((extra - 3f) / 3f).coerceIn(0f, 1f))).toInt()
        }
        val left = sx + ox - sp.ax * k; val top = sy + oy - sp.ay * k
        val breath = sin(t * 2.3f + x * 0.01f)
        var i = 0
        for (j in 0..meshH) {
            val v = j.toFloat() / meshH
            val up = ((0.62f - v) / 0.62f).coerceIn(0f, 1f)
            for (q in 0..meshW) {
                val u = q.toFloat() / meshW
                var vx = left + u * w + (u - 0.5f) * w * 0.012f * breath * up
                val vy = top + v * h - h * 0.005f * (breath + 1f) * up
                if (flip) vx = 2 * (sx + ox) - vx
                meshVerts[i++] = vx; meshVerts[i++] = vy
            }
        }
        val paint = when { dead -> deadPaint; fxf == 1 -> struck(0.7f); !hostile -> friendPaint; else -> pixelPaint }
        if (!dead) { val kept = keepMesh(); castShadow(c, sx + ox, sy + oy, w * 0.55f) { p -> c.drawBitmapMesh(bmp, meshW, meshH, kept, p) } }
        c.drawBitmapMesh(bmp, meshW, meshH, meshVerts, paint)
        // tüfek: omuzdan nişan yönüne (V8 karelerde tüfek çizimin içinde; yalnız namlu ucu hesaplanır)
        if (!dead) {
            val shx = sx + ox + (if (flip) -1f else 1f) * w * 0.08f
            val shy = top + h * 0.45f
            val len = (if (sniper) 66f else 46f) * scale
            // V10 karelerde namlu ucu görselden (sağa bakan karede oran); aynalanınca simetriği
            val ex = if (tip != null) { val tx = left + tip.first * w; if (flip) 2 * (sx + ox) - tx else tx } else shx + dirX * len
            val ey = if (tip != null) top + tip.second * h else shy + dirY * len * 0.55f
            if (!v8) {
           
            stroke.color = 0xFF15140F.toInt(); stroke.strokeWidth = 6.5f * scale; c.drawLine(shx, shy, ex, ey, stroke)
            stroke.color = if (sniper) 0xFF5A5040.toInt() else 0xFF3A3C3E.toInt(); stroke.strokeWidth = 3.5f * scale; c.drawLine(shx, shy, ex, ey, stroke)
            if (sniper) {
                val mx = shx + dirX * len * 0.45f; val my = shy + dirY * len * 0.25f
                fill.color = 0xFF101010.toInt(); c.drawRect(mx - 6 * scale, my - 6 * scale, mx + 6 * scale, my - 1 * scale, fill)
            }
           
            }
            if (state == 3 && key != "npc/soldier_fire") {
                fill.color = 0xFFFFE08A.toInt(); c.drawCircle(ex + dirX * 6 * scale, ey + dirY * 3 * scale, 6f * scale, fill)
                fill.color = 0x80FFB040.toInt(); c.drawCircle(ex + dirX * 6 * scale, ey + dirY * 3 * scale, 12f * scale, fill)
            }
            // keskin nişancı lazeri: nişan doldukça kalınlaşır, uçta yanıp sönen nokta
            if (sniper && state == 2 && aimD > 0f) {
                val lx = ex + dirX * aimD * scale; val ly = ey + dirY * aimD * scale
                stroke.color = alphaC(0xFFFF2020.toInt(), 0.35f + 0.5f * extra); stroke.strokeWidth = (1f + 2f * extra) * density
                c.drawLine(ex, ey, lx, ly, stroke)
                fill.color = alphaC(0xFFFF3030.toInt(), 0.6f + 0.4f * sin(time * 25f)); c.drawCircle(lx, ly, (3f + 4f * extra) * density, fill)
            }
        }
        c.restore()
        if (!dead) {
            if (fxf == 2) shell(c, sx, sy - (62f + if (tower) 235f else 0f) * scale, 78f * scale, 86f * scale, 0f)
            val label = "Sv $lv " + if (sniper) "Keskin Nişancı" else "M4 Askeri"
            plates += Plate(sx, top - 4 * density, label, if (hostile) 0xFFFF7A6A.toInt() else 0xFF8AD8FF.toInt(), hp, false, null)
        }
    }

    /**
     * V13 Cephe botları (kalkanlı / alev makineli asker): 5 yönlü animasyon (batı yanı doğunun aynası), ölüm güney/doğu.
     * Durum: 0 bekleme, 1 yürüme, 2-3 nişan/ateş, 4 ölü (extra = ölüm süresi).
     */
    private fun drawBot(c: Painter, kind: Int, x: Float, y: Float, sx: Float, sy: Float, face: Float, state: Int, t: Float, fxf: Int,
                        hp: Float, lv: Int, hostile: Boolean, extra: Float): Boolean {
        val name = if (kind == 2) "shieldbot" else "flamebot"
        if (!atlas.has("z/$name/idle_0_0")) return false
        val anim = when (state) { 4 -> "death"; 2, 3 -> "attack"; 1 -> "walk"; else -> "idle" }
        val dir = ((Math.round((90.0 - Math.toDegrees(face.toDouble())) / 45.0).toInt() % 8) + 8) % 8
        var d5 = dir; var flip = false
        if (anim == "death") { d5 = when (dir) { 2, 3, 5, 6 -> 2; else -> 0 }; flip = dir == 5 || dir == 6 }
        else if (dir >= 5) { d5 = 8 - dir; flip = true }
        val f = frameOf(atlas.anims("z/$name", atlas.zombieAnims), anim, if (state == 4) extra else t)
        val sp = atlas[spriteKey("z/$name", anim, d5, f)] ?: atlas[spriteKey("z/$name", "idle", d5, 0)] ?: return false
        val dead = state == 4
        if (!dead) castShadow(c, sx, sy, sp.w * sp.k * scale * 0.55f) { p -> atlas.draw(c, sp, sx, sy, scale, p, flip) }
        val paint = when {
            dead -> { deadPaint.alpha = (255 * (1f - ((extra - 3f) / 3f).coerceIn(0f, 1f))).toInt(); deadPaint }
            fxf == 1 -> struck(0.7f)
            !hostile -> friendPaint
            else -> pixelPaint
        }
        atlas.draw(c, sp, sx, sy, scale, paint, flip)
        if (!dead) {
            if (fxf == 2) shell(c, sx, sy - 62f * scale, 78f * scale, 86f * scale, 0f)
            val top = sy - sp.ay * sp.k * scale
            val label = "Sv $lv " + if (kind == 2) "Kalkanlı Asker" else "Alev Makineli Asker"
            plates += Plate(sx, top - 4 * density, label, if (hostile) 0xFFFF7A6A.toInt() else 0xFF8AD8FF.toInt(), hp, false, null)
            // alev makinesinin pilot alevi
            if (kind == 3 && Settings.current.particles && Math.random() < 0.3)
                particles += Particle(x + cos(face) * 40f, y, 60f, 0f, 0f, 30f, 0.4f, 0.4f, 0xFFFFA040.toInt(), 3f, 4)
        }
        return true
    }

    private var heliDustT = 0f

    /** Takviye helikopteri: zeminde gölge, gövde + kuyruk + kızaklar, dönen pervane; alçalınca toz kaldırır. */
    private fun drawHeli(c: Painter, o: Int) {
        val x = drawBuf[o + 2]; val y = drawBuf[o + 3]; val alt = drawBuf[o + 4]; val ang = drawBuf[o + 5]; val t = drawBuf[o + 6]
        val gx = wx(x); val gy = wy(y)
        if (gx < -800 || gx > sw + 800 || gy < -900 || gy > sh + 600) return
        val s = scale
        val sh2 = (1f - alt / 700f).coerceIn(0.35f, 1f)
        groundBlob(c, gx, gy, 90 * s * sh2, 26 * s * sh2, 0.35f * sh2)
        val hy = gy - alt * s
        val body = atlas["x/heli"] ?: return
        // burnu sağa çizilidir; sola giderken aynalanır. Havada hafifçe yalpalar, ilerlerken burnunu eğer
        val side = if (cos(ang) >= 0f) 1f else -1f
        val k = body.k * s
        c.save(); c.translate(gx, hy); c.rotate(side * (3f + 2.5f * sin(t * 1.3f)))
        atlas.draw(c, body, 0f, 0f, s, pixelPaint, side < 0f)
        // kuyruk pervanesi
        val tx = side * (0.052f * body.w - body.ax) * k; val ty = 0.117f * body.h * k - body.ay * k
        fill.color = 0x38101010; c.drawCircle(tx, ty, 26f * s, fill)
        stroke.color = 0x90181818.toInt(); stroke.strokeWidth = 3.5f * s
        for (q in 0 until 3) { val a = -t * 31f + q * PI.toFloat() / 3f; c.drawLine(tx - cos(a) * 25f * s, ty - sin(a) * 25f * s, tx + cos(a) * 25f * s, ty + sin(a) * 25f * s, stroke) }
        // ana pervane: yandan görülen yassı disk; kanatlar öne gelince kalın ve parlak, arkaya geçince ince ve koyudur
        val ry = 0.075f * body.h * k - body.ay * k; val wide = 0.62f * body.w * k
        fill.color = 0x26101010; c.drawOval(-wide, ry - wide * 0.13f, wide, ry + wide * 0.13f, fill)
        for (trail in 2 downTo 0) for (q in 0 until 5) {
            val a = t * 24f - trail * 0.10f + q * 2f * PI.toFloat() / 5f
            val near = 0.5f + 0.5f * sin(a)
            stroke.color = alphaC(if (near > 0.6f) 0xFF4A4C3A.toInt() else 0xFF1C1D16.toInt(), if (trail == 0) 0.85f else 0.30f)
            stroke.strokeWidth = (4f + 4f * near) * s
            c.drawLine(cos(a) * 10f * s, ry + sin(a) * 2f * s, cos(a) * wide, ry + sin(a) * wide * 0.13f, stroke)
        }
        c.restore()
        if (alt < 150f && Settings.current.particles && Math.random() < 0.12)
            burst(x + ((Math.random() - 0.5) * 200).toFloat(), y, 1, 0xFFA89878.toInt(), 160f, 4f, 0, 0.7f, 30f)
        // iniş tozu: pervane rüzgârı iki yana yerden toz kaldırır (seyrek, küçük; eski dar kare büyütülünce kutu gibiydi)
        heliDustT -= 1f / 60f
        if (alt < 110f && heliDustT <= 0f) {
            heliDustT = 0.8f
            val side = if (Math.random() < 0.5) -1f else 1f
            fx("dust", x + side * (60f + (Math.random() * 50).toFloat()), y - 6, 150f)
        }
    }

    /**
     * Üs bayrağı (merkezde ele geçirme alanı): direk + dalgalanan bez (devlet haki/yıldız, klan rengi, kendi klanın
     * yeşil çerçeve); zeminde alan halkası ve ele geçirme ilerlemesi.
     */
    private fun drawFlag(c: Painter, o: Int) {
        val x = drawBuf[o + 2]; val y = drawBuf[o + 3]; val rgb = drawBuf[o + 4].toInt(); val who = drawBuf[o + 5].toInt()
        val cap = drawBuf[o + 7]
        val sx = wx(x); val sy = wy(y)
        if (sx < -400 || sx > sw + 400 || sy < -500 || sy > sh + 300) return
        val s = scale
        val rr = 3f * 64f * s
        c.save(); c.scale(1f, 0.5f, sx, sy)
        stroke.color = alphaC(if (who == 2) 0xFF60FF90.toInt() else 0xFFFFFFFF.toInt(), 0.25f + 0.1f * sin(time * 2f))
        stroke.strokeWidth = 2.5f * density
        stroke.dash = floatArrayOf(10 * density, 8 * density); stroke.dashShift = time * 20f
        c.drawCircle(sx, sy, rr, stroke)
        stroke.dash = null
        c.restore()
        // ele geçirme halkası: ilerlemeye göre dolan altın dilimler
        if (cap > 0f) drawFxSprite(c, "capture", x, y, rr * 2.1f / scale, time, fixedFrame = (cap.coerceIn(0f, 1f) * 5.99f).toInt(), f = cap)
        val poleH = 170f * s
        stroke.color = 0xFF2A2622.toInt(); stroke.strokeWidth = 5 * s; c.drawLine(sx, sy, sx, sy - poleH, stroke)
        stroke.color = 0xFF9A948A.toInt(); stroke.strokeWidth = 2.5f * s; c.drawLine(sx, sy, sx, sy - poleH, stroke)
        val col = when (who) { 0 -> 0xFF4E5A2E.toInt(); else -> (0xFF000000.toInt() or (rgb and 0xFFFFFF)).let { if (rgb == 0) 0xFFB04030.toInt() else it } }
        path.reset()
        val fw = 78f * s; val fh = 46f * s; val top = sy - poleH
        val n = 8
        for (q in 0..n) {
            val u = q / n.toFloat()
            val wave = sin(time * 5f - u * 6f) * 6f * s * u
            if (q == 0) path.moveTo(sx, top + wave) else path.lineTo(sx + u * fw, top + wave)
        }
        for (q in n downTo 0) {
            val u = q / n.toFloat()
            val wave = sin(time * 5f - u * 6f) * 6f * s * u
            path.lineTo(sx + u * fw, top + fh + wave)
        }
        path.close()
        fill.color = col; c.drawPath(path, fill)
        stroke.color = if (who == 2) 0xFF60FF90.toInt() else 0xFF15140F.toInt(); stroke.strokeWidth = 2 * s; c.drawPath(path, stroke)
        if (who == 0) {
            val mx = sx + fw * 0.45f; val my = top + fh * 0.5f + sin(time * 5f - 2.7f) * 3f * s
            drawText(c, "★", mx, my + 8 * s, 22 * s, 0xFFF0F0E0.toInt(), true, fontBold)
        }
    }

    /** Üsse yaklaşınca üst ortada bilgi kartı: sahip, kalan asker, ödül ve süresi, ele geçirme çubuğu. */
    private fun drawBaseHud(c: Painter) {
        val b = baseNear ?: return
        if (!b.has("id")) return
        val d = density
        val cx = sw / 2f; val top = 58 * d
        val w = 300 * d; val h = if (b.optDouble("cap", 0.0) > 0) 82 * d else 62 * d
        val r = RectF(cx - w / 2, top, cx + w / 2, top + h)
        fill.color = 0xD0151410.toInt(); c.drawRoundRect(r, 6 * d, 6 * d, fill)
        stroke.color = if (b.optBoolean("mine")) 0xFF60FF90.toInt() else 0xFFB04A3A.toInt(); stroke.strokeWidth = 2 * d
        c.drawRoundRect(r, 6 * d, 6 * d, stroke)
        val owner = b.optString("owner")
        drawText(c, "${b.optString("name")} · Sv ${b.optInt("level")} · " + if (b.optBoolean("mine")) "Klanının Üssü" else owner,
            cx, top + 18 * d, 13 * d, if (b.optBoolean("mine")) 0xFF8AF0A0.toInt() else 0xFFFFD34A.toInt(), true, fontBold)
        val alive = b.optInt("alive"); val max = b.optInt("max", 15)
        var line2 = "Asker $alive/$max"
        if (b.optInt("pending") > 0) line2 += " · Helikopter Geliyor"
        val left = b.optDouble("left", -1.0)
        if (left >= 0) line2 += " · Ödül: ${b.optString("reward")} ×${b.optInt("n", 1)} ${(left / 60).toInt()}:${"%02d".format((left % 60).toInt())}"
        drawText(c, line2, cx, top + 38 * d, 11.5f * d, 0xFFE8E2D0.toInt(), true, fontBold)
        val hint = when {
            b.optBoolean("mine") -> "Askerler Sana Dost; Üssü Savun"
            alive > 0 -> "Askerleri Temizle, Sonra Bayrağın Dibinde Dur"
            !b.optBoolean("inclan") -> "Ele Geçirmek İçin Bir Klana Katıl"
            b.optBoolean("sent") -> "Karargâha Bildirildi…"
            else -> "Bayrağın Dibinde 10 Sn Kal"
        }
        drawText(c, hint, cx, top + 55 * d, 11 * d, 0xFFB8B0A0.toInt(), true, fontBold)
        val cap = b.optDouble("cap", 0.0).toFloat()
        if (cap > 0f) {
            val br = RectF(cx - w / 2 + 12 * d, top + 64 * d, cx + w / 2 - 12 * d, top + 74 * d)
            fill.color = 0xFF2A2620.toInt(); c.drawRect(br, fill)
            fill.color = 0xFFFFD34A.toInt(); c.drawRect(br.left, br.top, br.left + br.width() * cap.coerceIn(0f, 1f), br.bottom, fill)
            drawText(c, "Ele Geçiriliyor %${(cap * 100).toInt().coerceAtMost(100)}", cx, br.bottom - 1 * d, 9.5f * d, 0xFF15140F.toInt(), true, fontBold)
        }
    }

    /** dövüş hararetlendikçe 1'e çıkar, ara verince söner: aura onunla büyür */
    private var heat = 0f
    /** Kahramanın enerjisi: dururken ayağında ince bir parıltı, dövüşte yükselen dil; kademesi arttıkça güçlenir. Gövde hep görünür */
    private fun drawAura(c: Painter, hero: Int, sx: Float, sy: Float, tier: Int) {
        val power = (0.03f + 0.035f * tier + (0.42f + 0.13f * tier) * heat).coerceIn(0f, 1f)
        val h = (92f + 14f * power) * scale; val w = (60f + 10f * power) * scale
        val a = ((0.06f + 0.79f * power) * 255).toInt() shl 24
        c.effect(sx, sy + 10f * scale - h, w, h, 0.31f + hero * 1.7f, 0, power, 0f, a or (Aura.tone(hero) and 0xFFFFFF), a or (Aura.hot(hero) and 0xFFFFFF))
        auraGlow = power; auraTone = Aura.tone(hero)
        if (Settings.current.particles && Math.random() < 0.05f + 0.35f * power) {
            val px = hud[Native.PX]; val py = hud[Native.PY]
            particles += Particle(px + (Math.random().toFloat() - 0.5f) * 84f, py + (Math.random().toFloat() - 0.3f) * 16f, 6f, 0f, 0f, 70f + Math.random().toFloat() * 90f, 0.9f, 0.9f, Aura.hot(hero), 2.4f + 1.4f * power, 4)
        }
    }
    private var auraGlow = 0f; private var auraTone = 0

    // yakın dövüş karesi: vuruş anı (swing olayı) 2. ve 3. kare arasına oturur, sonrası olaydan sayılır
    private var swingT = -9f


    // köpek: ölçülen hıza göre tırıs/dörtnal, adım yine yola bağlı
    private var petX = Float.NaN; private var petY = 0f; private var petPh = 0f; private var petV = 0f; private var petT = 0f
    private fun petGait(x: Float, y: Float, anims: Map<String, IntArray>): Pair<String, Int> {
        val dt = (time - petT).coerceIn(0.001f, 0.2f)
        var d = 0f
        if (!petX.isNaN()) { d = kotlin.math.hypot(x - petX, y - petY); if (d > 150f) d = 0f }
        petV += (d / dt - petV) * 0.25f
        petX = x; petY = y; petT = time
        val run = petV > 4.2f * 62.5f
        petPh += d / (if (run) 125f else 75f)
        val g = if (run) "run" else "walk"
        val n = anims[g]?.get(0) ?: 8
        return g to ((petPh % 1f) * n).toInt().coerceIn(0, n - 1)
    }

    /** Köpek yardımcı: tek görünüm (fularlı çoban köpeği, animasyonlu), "Köpek" etiketiyle. Seviye görünümü değiştirmez. */
    private fun drawPet(c: Painter, o: Int) {
        val x = drawBuf[o + 2]; val y = drawBuf[o + 3]
        val dir = drawBuf[o + 4].toInt()
        var anim = zAnimNames.getOrElse(drawBuf[o + 5].toInt()) { "idle" }
        val t = drawBuf[o + 6]
        val lv = drawBuf[o + 9].toInt()
        val pre = "p/dog0"
        val pa = atlas.anims(pre, atlas.zombieAnims)
        val gait = petGait(x, y, pa)
        val sx = wx(x); val sy = wy(y)
        if (sx < -300 || sx > sw + 300 || sy < -200 || sy > sh + 400) return
        var f = frameOf(pa, anim, t)
        if (anim == "walk") { anim = gait.first; f = gait.second }
        val vd = viewDir(pre, anim, dir, f)
        val flip = viewFlip
        val sp = atlas[spriteKey(pre, anim, vd, f)] ?: atlas[spriteKey(pre, "idle", 0, 0)] ?: atlas[spriteKey("z/dog", "idle", 0, 0)]
        if (sp == null) { placeholder(c, sx, sy, 0xFFC08A40.toInt()); return }
        val paint = if (drawBuf[o + 7] > 0) struck(0.7f) else pixelPaint
        atlas.draw(c, sp, sx, sy, scale, paint, flip)
        plates += Plate(sx, sy - sp.ay * sp.k * scale + 2 * density, "Köpek Sv ${drawBuf[o + 9].toInt()}", 0xFF9BE07A.toInt(), drawBuf[o + 8], false, null)
    }

    private val zombiePixel = HashMap<String, Boolean>()

    private val magmaArt by lazy { atlas.has("z/magma/idle_0_0") }

    private var drawingLord = false

    /** patronun son yeri: önündeki ağaç da saydamlaşır, hamlesi gizli kalmaz */
    private var lordX = 0f; private var lordY = 0f; private var lordSeen = -9f

    /** Kalkan küresi; [hit]: vuruş anında çakar */
    private fun shell(c: Painter, x: Float, y: Float, w: Float, h: Float, hit: Float) =
        c.effect(x, y, w, h, 0.5f, 15, hit, 0f, 0xFF58B4FF.toInt(), 0xFFEAF8FF.toInt())

    /** patronun duruşu: 0 rahat, 1 vuruşa gerilmiş; eksi: vuruş indi, gövde ezik */
    private var lordPose = 0f; private var lordLean = 0f

    /**
     * Patron kendi tek çiziminden oynar: nefes alır, yürürken ağırlığını bir yandan öbürüne atar, vuruştan önce gerilip
     * yükselir, işaret dolduğu an yere iner, ölünce dizlerinin üstüne çöker. [t]: saldırıda vuruşa kalan saniye.
     */
    private fun drawLord(c: Painter, i: Int, x: Float, y: Float, sx: Float, sy: Float, anim: String, t: Float, flash: Float, hp: Float, alpha: Float,
                         guarded: Boolean, maxHp: Int, lvl: Int): Boolean {
        val key = lordArt.getOrNull(i) ?: return false
        val sp = atlas[key] ?: return false
        val bmp = npc6Bmp.getOrPut(key) { atlas.extract(key) } ?: return false
        val tone = lordColor[i]; val dead = anim == "death"
        val k = sp.k * scale; val w = sp.w * k; val h = sp.h * k
        val away = if (x >= hud[Native.PX]) 1f else -1f
        val goal = when { anim != "attack" -> 0f; t > 0f -> ((1.15f - t) / 0.7f).coerceIn(0f, 1f); else -> -1f }
        lordPose += (goal - lordPose) * min(1f, frameDt * if (goal < 0f) 26f else 7f)
        lordLean += ((if (anim == "attack") -away * lordPose else 0f) - lordLean) * min(1f, frameDt * 14f)
        val fall = if (dead) (t / 0.85f).coerceIn(0f, 1f).let { it * it } else 0f
        val walk = if (anim == "walk") sin(t * 5.2f) else 0f
        val step = if (anim == "walk") abs(cos(t * 5.2f)) else 0f
        val breath = sin(time * 1.9f)
        val rage = if (lordPose > 0.55f) sin(time * 47f) * 2.2f * scale * (lordPose - 0.55f) else 0f
        // gerilince uzar, inince yassılır; ölürken çöker
        val tall = (1f + 0.012f * breath + 0.02f * step + (if (lordPose > 0f) 0.07f * lordPose else 0.11f * lordPose) - 0.06f * flash) * (1f - 0.72f * fall)
        val wide = 1f - (tall - 1f) * (if (dead) 0.35f else 0.7f)
        var n = 0
        for (j in 0..meshH) {
            val v = j.toFloat() / meshH; val up = (sp.ay / sp.h - v).coerceAtLeast(-0.05f)
            val chest = sin(((0.75f - v) / 0.75f).coerceIn(0f, 1f) * PI.toFloat())
            for (q in 0..meshW) {
                val u = q.toFloat() / meshW - sp.ax / sp.w
                meshVerts[n++] = sx + rage * up + away * 8f * scale * flash * up + u * w * wide * (1f + 0.022f * breath * chest) +
                    up * h * (0.055f * walk + 0.16f * lordLean + 0.30f * fall * away)
                meshVerts[n++] = sy - up * h * tall - h * 0.018f * step
            }
        }
        if (alpha > 0.3f && !dead) {
            drawTexRing(c, sx, sy, w * 0.62f, tone, 0.42f + 0.16f * sin(time * 3f) + 0.3f * max(0f, lordPose))
            run { val kept = keepMesh(); castShadow(c, sx, sy, w * 0.72f, alpha) { p -> c.drawBitmapMesh(bmp, meshW, meshH, kept, p) } }
            lightSources += floatArrayOf(x, y - 60f, 330f + 120f * max(0f, lordPose), 2f, 0.5f)
        }
        val paint = when {
            flash > 0 -> struck(flash)
            alpha < 0.99f -> { alphaPaint.alpha = (alpha * 255).toInt().coerceIn(0, 255); alphaPaint }
            lordPose > 0.05f -> { tintPaint.tint = alphaC(tone, 0.26f * lordPose); tintPaint }
            else -> pixelPaint
        }
        c.drawBitmapMesh(bmp, meshW, meshH, meshVerts, paint)
        if (Settings.current.particles && alpha > 0.3f && Math.random() < if (dead) 0.8 else 0.22 + 0.4 * max(0f, lordPose)) {
            val side = (Math.random().toFloat() - 0.5f) * sp.w * sp.k * 0.8f; val high = Math.random().toFloat() * sp.h * sp.k * if (dead) 0.25f else 0.8f
            particles += Particle(x + side, y + 3f, high, 0f, 0f, 34f + Math.random().toFloat() * 46f, 1f, 1f, tone, if (key == "b/ember" || key == "b/iron") 7f else 4f, if (key == "b/ember" || key == "b/iron") 6 else 3)
        }
        if (dead) return true
        if (guarded) {
            val r = h * 0.55f; val cy = sy - r * 0.86f
            shell(c, sx, cy, w * 0.62f, r, flash)
        }
        if (alpha > 0.35f) plates += Plate(sx, sy - sp.ay * k + 4 * density, lordName[i], tone, if (hp >= 0f) hp else 1f, true, null, lvl = lvl.coerceAtLeast(1),
            hpCur = if (hp >= 0f && maxHp > 0) (hp * maxHp).roundToInt().coerceAtLeast(if (hp > 0f) 1 else 0) else -1, hpMax = maxHp)
        return true
    }

    private fun drawZombie(c: Painter, o: Int) {
        val code = drawBuf[o + 1].toInt()
        val kind = code % 8
        val species = code / 8
        val x = drawBuf[o + 2]; val y = drawBuf[o + 3]
        val dir = drawBuf[o + 4].toInt()
        val anim = zAnimNames.getOrElse(drawBuf[o + 5].toInt()) { "idle" }
        val t = drawBuf[o + 6]
        val flash = drawBuf[o + 7]
        val hp = drawBuf[o + 8]
        val lvl = drawBuf[o + 9].toInt()
        // saydamlık + 2 × patron sırası
        val lord = (drawBuf[o + 10] / 2f).toInt()
        val alpha = drawBuf[o + 10] - 2f * lord
        if (alpha < 0.02f) return
        val special = drawBuf[o + 11].toInt()
        val enraged = special and 1 == 1
        val guarded = special and 4 == 4
        val maxHp = special shr 3
        val sx = wx(x); val sy = wy(y)
        if (sx < -400 || sx > sw + 400 || sy < -200 || sy > sh + 700) return
        if (lord > 0 && !drawingLord) {
            lordX = x; lordY = y; lordSeen = time
            if (drawLord(c, lord - 1, x, y, sx, sy, anim, t, flash, hp, alpha, guarded, maxHp, lvl)) return
            // kendi çizimi olmayan patron Titan'ın gövdesiyle ayağından büyütülür
            val k = lordScale.getOrElse(lord - 1) { 1.6f }
            drawTexRing(c, sx, sy, 62f * k * scale, lordColor.getOrElse(lord - 1) { -1 }, 0.5f + 0.15f * sin(time * 3f))
            drawingLord = true
            c.save(); c.scale(k, k, sx, sy)
            drawZombie(c, o)
            c.restore()
            drawingLord = false
            return
        }
        // V13: Titan'ın Magma İskelet görseli (yürüme 8 yön, diğerleri 5 yön + ayna)
        val sid = if (species > 0) speciesId.getOrNull(species - 1) else if (kind == 7 && magmaArt) "magma" else null
        val name = sid ?: zombieSprite.getOrElse(kind) { "walker" }
        val zp = zPrefix(name)
        crowdNow++
        val f = frameOf(atlas.anims(zp, atlas.zombieAnims), anim, t)
        // piksel zombiler (köpek + V7 örgü iskeletli türler): tek görünüm (sola bakar), sağa bakarken aynalanır
        val pix = sid == null && zombiePixel.getOrPut(name) { !atlas.has("z/$name/idle_1_0") && atlas.has("z/$name/idle_0_0") }
        var zdir = if (pix) viewDir("z/$name", anim, dir, f) else dir
        var zflip = pix && viewFlip
        if (sid != null) {
            // V13 bölge yaratıkları 5 yön (G, GD, D, KD, K) çizildi: batı yanı doğunun aynası; ölüm yalnız G ve D
            if (anim == "death") {
                zdir = when (dir) { 2, 3 -> 2; 5, 6 -> 2; else -> 0 }
                zflip = dir == 5 || dir == 6
            } else if (dir >= 5 && spriteAt(zp, anim, dir, 0) == null) { zdir = 8 - dir; zflip = true }
        }
        var sp = spriteAt(zp, anim, zdir, f)
        if (sp == null) sp = spriteAt(zp, "idle", zdir, 0)
        if (sp == null) sp = spriteAt(zPrefix("walker"), anim, dir, f)
        if (sp == null) { placeholder(c, sx, sy, zombieColor.getOrElse(kind) { -1 }); return }
        if (alpha > 0.3f && anim != "death") {
            // aşırı kalabalıkta (yüzlerce yaratık) eğik siluet gölgesi yerine yer lekesi: görüntü aynı kalır, çizim yarıya iner
            if (crowdPrev > 300) groundBlob(c, sx, sy, sp.w * sp.k * scale * 0.28f, sp.w * sp.k * scale * 0.07f, 0.32f * alpha)
            else castShadow(c, sx, sy, sp.w * sp.k * scale * 0.5f, alpha) { p -> atlas.draw(c, sp, sx, sy, scale, p, zflip) }
            leaveEcho(sp, drawBuf[o + 2], drawBuf[o + 3], zflip)
        }
        // tür aurası: yuvarlak leke değil, ayaktan yükselen dilli alev/sis (toksik: zehir yeşili, karanlık: mor, boss: kor)
        if ((kind == 4 || kind == 3 || kind == 7) && alpha > 0.3f && Settings.current.particles) {
            val col = when (kind) { 4 -> 0xFFB070FF; 3 -> 0xFF9AFF40; else -> if (enraged) 0xFFFF4A30 else 0xFFFF8A30 }.toInt()
            val rate = (if (kind == 7) 0.55f else 0.30f) * (sp.w * sp.k * scale / (120f * scale)).coerceIn(0.6f, 2.2f)
            if (Math.random() < rate) {
                val side = (Math.random().toFloat() - 0.5f) * sp.w * sp.k * 0.7f
                particles += Particle(x + side, y + 4f, 0f, 0f, 0f, 55f + Math.random().toFloat() * 40f, 0.85f, 0.85f, col, if (kind == 7) 8f else 5.5f, 6)
            }
            drawTexRing(c, sx, sy, sp.w * sp.k * scale * (0.5f + 0.06f * sin(time * 3f)), col, if (kind == 7) 0.55f else 0.4f)
        }
        val paint = when {
            flash > 0 -> struck(flash)
            alpha < 0.99f -> { alphaPaint.alpha = (alpha * 255).toInt().coerceIn(0, 255); alphaPaint }
            enraged -> { tintPaint.tint = 0x55FF2010; tintPaint }
            pix -> pixelPaint
            else -> bmpPaint
        }
        if (flash > 0f && anim != "death") {
            // isabet tepkisi: vurulan yaratık vuruşun tersine sekip ezilir, saniyenin onda birinde toparlanır (iriler daha az)
            val heavyK = if (kind == 7) 0.25f else if (kind == 5) 0.55f else 1f
            val away = if (x >= hud[Native.PX]) 1f else -1f
            c.save()
            c.translate(away * 9f * scale * flash * heavyK, 0f)
            c.scale(1f + 0.10f * flash * heavyK, 1f - 0.08f * flash * heavyK, sx, sy)
            atlas.draw(c, sp, sx, sy, scale, paint, zflip)
            c.restore()
        } else atlas.draw(c, sp, sx, sy, scale, paint, zflip)
        if (guarded && anim != "death") {
            // destekçinin kalkanı: gövdeyi saran mavi kabuk
            val h = sp.ay * sp.k * scale * 0.56f; val w = h * 0.62f; val cy = sy - h * 0.82f
            shell(c, sx, cy, w, h, flash)
        }
        val boss0 = kind == 7 || lord > 0
        val elite0 = kind == 5 || kind == 6
        // kalabalıkta plaka yalnız boss, seçkin, hasar almış ya da yakındaki yaratıklarda (en çok 90): yüzlerce isim ve can
        // yazısı hem okunmaz hem kareyi yavaşlatır
        val plateOk = crowdPrev <= 60 || boss0 || elite0 || (hp in 0f..0.999f) ||
            (platesNow < 90 && abs(x - hud[Native.PX]) < 700f && abs(y - hud[Native.PY]) < 450f)
        if (alpha > 0.35f && anim != "death" && plateOk) {
            platesNow++
            val boss = boss0
            // sıradan zombiler: yalnızca hasar aldıysa can barı; isim yalnızca seçkin (tank, gizemli) ve boss'ta
            val elite = elite0
            // yaratık plakası: adı üstte, can çubuğu altta; seviye rozeti ve "can / en çok" çubuğun içinde
            val cur = if (hp >= 0f && maxHp > 0) (hp * maxHp).roundToInt().coerceAtLeast(if (hp > 0f) 1 else 0) else -1
            val label = when {
                lord > 0 -> lordName.getOrElse(lord - 1) { "" }
                sid != null && species > 0 -> speciesName.getOrElse(species - 1) { "" }
                else -> zombieName.getOrElse(kind) { "" }
            }
            plates += Plate(sx, sy - sp.ay * sp.k * scale * (if (lord > 0) lordScale.getOrElse(lord - 1) { 1f } else 1f) + 4 * density, label, zombieColor.getOrElse(kind) { -1 }, if (hp >= 0f) hp else 1f, boss, null,
                small = !boss && !elite, lvl = lvl.coerceAtLeast(1), hpCur = cur, hpMax = maxHp)
        }
        if (kind == 3 && Settings.current.particles && Math.random() < 0.12)
            particles += Particle(x + (Math.random().toFloat() - 0.5f) * 30, y, 50f, 0f, 0f, 30f, 1.0f, 1.0f, 0xFF9AFF40.toInt(), 5f, 3)
        if (kind == 4 && Settings.current.particles && Math.random() < 0.15)
            particles += Particle(x + (Math.random().toFloat() - 0.5f) * 30, y, 80f, 0f, 0f, 50f, 0.8f, 0.8f, 0xFFB070FF.toInt(), 4f, 3)
    }

    private fun drawDrop(c: Painter, o: Int) {
        val item = drawBuf[o + 1].toInt()
        val x = drawBuf[o + 2]; val y = drawBuf[o + 3]
        val age = drawBuf[o + 6]
        val rarity = drawBuf[o + 7].toInt()
        val count = drawBuf[o + 8].toInt()
        val pop = drawBuf[o + 9]
        val sx = wx(x); val sy = wy(y)
        if (sx < -60 || sx > sw + 60 || sy < -60 || sy > sh + 60) return
        // yerden zıplayarak çıkar, sonra hafifçe süzülür
        val hop = if (pop < 1f) sin(pop * PI.toFloat()) * 60f * scale else 0f
        val bob = if (pop < 1f) -hop else (sin(age * 3f) - 1f) * 4f * scale
        val sz = (38f + 4f * min(rarity, 3)) * scale * (0.5f + 0.5f * pop)
        val col = rarityColor(rarity)
        // gölge + parıltı halkası
        groundBlob(c, sx, sy, sz * 0.4f, sz * 0.12f, 0.3f)
        fill.alpha = 255; fill.gradient = radial(sx, sy - sz * 0.5f + bob, sz * 0.9f, (col and 0x00FFFFFF) or 0x70000000, 0)
        c.drawCircle(sx, sy - sz * 0.5f + bob, sz * 0.9f, fill); fill.gradient = null
        if (rarity >= 2) {
            stroke.color = col; stroke.strokeWidth = 2 * density; stroke.alpha = (160 + 90 * sin(age * 5f)).toInt().coerceIn(0, 255)
            c.drawCircle(sx, sy - sz * 0.5f + bob, sz * 0.62f, stroke); stroke.alpha = 255
        }
        val sp = itemSprites.getOrNull(item)
        rect.set(sx - sz / 2, sy - sz + bob, sx + sz / 2, sy + bob)
        // efsanevi ve sezonluk eşya uzaktan görünsün: yukarı uzanan ince ışık sütunu
        if (rarity >= 3 && pop >= 1f) {
            val bh = 120f * density; val bw = (5f + 1.5f * sin(age * 4f)) * density
            fill.alpha = 255; fill.gradient = linear(sx, sy, sx, sy - bh, (col and 0x00FFFFFF) or 0x90000000.toInt(), col and 0x00FFFFFF)
            c.drawRect(sx - bw / 2, sy - bh, sx + bw / 2, sy, fill); fill.gradient = null
        }
        // düşerken yana yatar, yere değince doğrulur
        if (pop < 1f) { c.save(); c.rotate((1f - pop) * 50f * (if ((item + count) % 2 == 0) 1f else -1f), sx, sy - sz / 2 + bob) }
        if (sp != null) atlas.drawFit(c, sp, rect, bmpPaint) else { fill.color = col; c.drawCircle(sx, sy - sz / 2 + bob, sz / 3, fill) }
        if (pop < 1f) c.restore()
        // nadir eşyalarda yükselen ışık zerreleri
        if (rarity >= 2 && Settings.current.particles && Math.random() < 0.08)
            particles += Particle(x + ((Math.random() - 0.5) * 30).toFloat(), y, 12f, 0f, 0f, 45f, 0.9f, 0.9f, col, 3f, 3)
        if (count > 1) drawText(c, "x$count", sx + sz * 0.35f, sy + bob, 11 * density, Color.WHITE)
    }

    private fun drawProj(c: Painter, o: Int) {
        val kind = drawBuf[o + 1].toInt()
        val x = drawBuf[o + 2]; val y = drawBuf[o + 3]
        val ang = drawBuf[o + 7]
        val sx = wx(x); val sy = wy(y - 70)
        val dx = sin(ang); val dy = cos(ang)
        when (kind) {
            0, 2 -> {
                val len = 46f * scale
                stroke.strokeWidth = 2.6f * density
                stroke.gradient = linear(sx, sy, sx - dx * len, sy - dy * len, if (kind == 0) 0xFFFFF0A0.toInt() else 0xFF80F0FF.toInt(), 0)
                c.drawLine(sx, sy, sx - dx * len, sy - dy * len, stroke)
                stroke.gradient = null
            }
            1, 4 -> {
                // roket / dron füzesi: zeytin gövde, sivri başlık, kuyruk kanatçıkları; arkasında sıcak egzoz alevi ve kalıcı duman izi
                val big = if (kind == 1) 1f else 0.7f
                val L = 30f * scale * big
                val Wd = 6.2f * scale * big
                val deg = Math.toDegrees(atan2(dy.toDouble(), dx.toDouble())).toFloat()
                // egzoz alevi (toplamalı, titrek)
                val fl = FxTex.flames[((time * 40f).toInt() + (x * 0.1f).toInt()) and 3]
                val flick = 0.85f + 0.3f * Math.random().toFloat()
                drawTex(c, fl, sx - dx * L * 0.52f, sy - dy * L * 0.52f, Wd * 3.4f * flick, deg + 90f + 180f, texPaint(0xFFFF9A30.toInt(), true), 0.95f, 1.0f, true)
                drawTex(c, fl, sx - dx * L * 0.52f, sy - dy * L * 0.52f, Wd * 1.9f * flick, deg + 90f + 180f, texPaint(0xFFFFFFFF.toInt(), true), 0.9f, 1.0f, true)
                c.save(); c.translate(sx, sy); c.rotate(deg)
                // kuyruk kanatçıkları
                fill.color = 0xFF3C4430.toInt()
                path.reset(); path.moveTo(-L * 0.50f, 0f); path.lineTo(-L * 0.62f, -Wd * 1.5f); path.lineTo(-L * 0.28f, -Wd * 0.5f); path.close(); c.drawPath(path, fill)
                path.reset(); path.moveTo(-L * 0.50f, 0f); path.lineTo(-L * 0.62f, Wd * 1.5f); path.lineTo(-L * 0.28f, Wd * 0.5f); path.close(); c.drawPath(path, fill)
                // gövde (arkada çelik boru, önde zeytin başlık)
                fill.color = 0xFF6A6E66.toInt(); c.drawRoundRect(-L * 0.50f, -Wd * 0.42f, -L * 0.12f, Wd * 0.42f, 2f, 2f, fill)
                fill.color = 0xFF5B6B3A.toInt(); c.drawRoundRect(-L * 0.14f, -Wd * 0.68f, L * 0.22f, Wd * 0.68f, Wd * 0.4f, Wd * 0.4f, fill)
                path.reset(); path.moveTo(L * 0.18f, -Wd * 0.68f); path.quadTo(L * 0.40f, -Wd * 0.50f, L * 0.58f, 0f); path.quadTo(L * 0.40f, Wd * 0.50f, L * 0.18f, Wd * 0.68f); path.close()
                fill.color = 0xFF74874A.toInt(); c.drawPath(path, fill)
                // ışık: üst yüzeyde açık şerit, alt yüzeyde koyu
                fill.color = 0x55FFFFFF; c.drawRect(-L * 0.12f, -Wd * 0.62f, L * 0.30f, -Wd * 0.30f, fill)
                fill.color = 0x55000000; c.drawRect(-L * 0.12f, Wd * 0.32f, L * 0.30f, Wd * 0.62f, fill)
                // sarı başlık bandı
                fill.color = 0xFFE0B040.toInt(); c.drawRect(L * 0.05f, -Wd * 0.68f, L * 0.09f, Wd * 0.68f, fill)
                c.restore()
                if (Settings.current.particles) weaponFx.rocketTrail(x - dx * L * 0.45f / scale, y - 70f - dy * L * 0.45f / scale, dx, dy, 62.5f, y)
                flashes += Light(x, y - 70f, 150f, 0xFFFF9A40.toInt(), 0.05f, 0.05f)
            }
            3 -> {
                fill.alpha = 255; fill.gradient = radial(sx, sy, 14 * scale, 0xFFB0FF50.toInt(), 0x0040A010)
                c.drawCircle(sx, sy, 14 * scale, fill); fill.gradient = null
            }
        }
    }

    private fun drawVehicle(c: Painter, o: Int) {
        val kind = drawBuf[o + 1].toInt()
        val x = drawBuf[o + 2]; val y = drawBuf[o + 3]
        val dir = drawBuf[o + 4].toInt()
        val speed = drawBuf[o + 6]
        val driver = drawBuf[o + 7].toInt()
        val hp = drawBuf[o + 8]
        val wreck = drawBuf[o + 9] > 0
        val sx = wx(x); val sy = wy(y)
        if (sx < -400 || sx > sw + 400 || sy < -300 || sy > sh + 300) return
        val key = "v" + drawBuf[o + 10].toInt()
        if (kind != 1 || !drawRide(c, key, x, y, sx, sy, drawBuf[o + 5], speed, driver, hp, wreck, dir)) {
            // gezgin tüccar kamyonla, yolu bozuk bölgelere ciple gelir
            val sp = atlas["x8/${if (kind == 2) "car" else if (drawBuf[o + 11] > 0f) "suv" else "truck"}/$dir"] ?: return
            drawBody(c, sp, key, x, y, sx, sy, speed, driver, hp, wreck, dir, kind)
        }
        // Araç arkası: tek efekt kaynağı. Tekerlek tozu + iz = surfaceFx (gövde + iz); egzoz yalnız ivmelenirken (ayrı iş);
        // far ışığı ayrı katman. Eski `road_*`, `dust` ve `exhaust` sprite'ları aynı işi ikinci kez yapıyordu.
        if (driver >= 0 && speed > 30 && !wreck && kind >= 1 && Settings.current.particles) {
            val acc = vehState["v" + drawBuf[o + 10].toInt()]?.acc ?: 0f
            if (acc > 110f && Math.random() < 0.4) {
                val bx = -sin(dir * PI.toFloat() / 4); val by = -cos(dir * PI.toFloat() / 4)
                val back = if (kind >= 2) 120f else 55f
                particles += Particle(x + bx * back, y + by * back * 0.7f, if (kind >= 2) 22f else 18f, bx * 55f, by * 30f, 36f, 0.55f, 0.55f,
                    0xFF9AA2AA.toInt(), 4.2f, 1, under = by < -0.05f)
            }
        }
        if (driver >= 0 && !wreck && 1f - hud[Native.LIGHT] > 0.05f)
            lightSources += floatArrayOf(x + sin(dir * PI.toFloat() / 4) * 160, y + cos(dir * PI.toFloat() / 4) * 120 - 30, 380f, 1f)
    }

    // ------------------------------------------------------------------ araçlar
    private class VehState(var wheel: Float = 0f, var lastSpeed: Float = 0f, var tilt: Float = 0f, var acc: Float = 0f)
    private val vehState = HashMap<String, VehState>()

    /** Hızı izler; ivme (dünya birimi/sn²) gövdeyi eğer: hızlanınca arka çöker (eksi), frende arka kalkar (artı) */
    private fun vehicleState(id: String, speed: Float): VehState {
        if (vehState.size > 40) vehState.clear()
        val st = vehState.getOrPut(id) { VehState(lastSpeed = speed) }
        val dt = frameDt.coerceAtLeast(1e-3f)
        st.acc = (speed - st.lastSpeed) / dt
        st.lastSpeed = speed
        st.tilt += ((-st.acc / 62.5f * 0.5f).coerceIn(-4f, 4f) - st.tilt) * min(1f, dt * 6f)
        return st
    }

    private fun vehiclePaint(x: Float, y: Float, driver: Int, wreck: Boolean): Ink = when {
        wreck -> { tintPaint.tint = 0x90201810.toInt(); tintPaint }
        driver >= 0 && hypot(x - hud[Native.PX], y - hud[Native.PY]) < 8f && Skins.vehicle.isNotEmpty() -> skinPaint(Skins.vehicle, false)
        else -> bmpPaint
    }

    /** Dört tekerlekli araç: sekiz yönlü çizim; gövde ivmeyle yaylanır, yolda sarsılır, motoru çalışırken titrer, hızlanınca egzoz alevi atar */
    private fun drawBody(c: Painter, sp: Sprite, id: String, x: Float, y: Float, sx: Float, sy: Float, speed: Float, driver: Int, hp: Float, wreck: Boolean, dir: Int, kind: Int) {
        val st = vehicleState(id, speed)
        val a = dir * PI.toFloat() / 4f; val fx = sin(a); val fy = cos(a) * 0.55f
        castShadow(c, sx, sy, 0f) { atlas.draw(c, sp, sx, sy, scale, it) }
        // gövdenin altındaki koyu yer
        val half = sp.w * sp.k * scale * 0.47f; val deep = (22f + 26f * abs(fy)) * scale
        fill.color = alphaC(0xFF000000.toInt(), 0.34f)
        rect.set(sx - half, sy - deep, sx + half, sy + deep * 0.45f); c.drawRoundRect(rect, deep * 0.7f, deep * 0.7f, fill)
        val go = (speed / 500f).coerceIn(0f, 1f)
        val shake = if (wreck) 0f else (if (speed > 5f) sin(time * 23f + x * 0.01f) * 1.1f * go + sin(time * 41f) * 0.5f * go else if (driver >= 0) sin(time * 50f) * 0.35f else 0f) * scale
        c.save(); c.rotate(st.tilt * sin(a), sx, sy)
        // öne ya da arkaya bakarken yaylanma eğim değil, çöküştür
        atlas.draw(c, sp, sx, sy - shake + abs(st.tilt * cos(a)) * 0.6f * scale, scale, vehiclePaint(x, y, driver, wreck))
        c.restore()
        if (hp < 0.999f && !wreck) bar(c, sx, sy - sp.ay * sp.k * scale - 6 * density, 56 * density, hp, 0xFF60D0FF.toInt())
        if (driver >= 0 && speed > 20 && !wreck) surfaceFx(x, y, dir, speed, kind)
        if (kind == 2 && driver >= 0 && st.acc > 250f && speed > 60f && Math.random() < 0.6) {
            val far = hypot(fx, fy)
            weaponFx.muzzle(x - fx * 128f, y - fy * 90f - 14f, -fx / far, -fy / far, WeaponEffects.RPG, 62.5f, y)
        }
    }

    /** Motosiklet: tekerlekler hızla döner, hızlanırken arka çöker, frende burun iner, yolda hafif sarsılır; sürücü eyerdedir. */
    private fun drawRide(c: Painter, id: String, x: Float, y: Float, sx: Float, sy: Float, angle: Float, speed: Float,
                              driver: Int, hp: Float, wreck: Boolean, dir: Int): Boolean {
        if (!Figures.ready) return false
        val st = vehicleState(id, speed)
        if (!wreck) st.wheel = (st.wheel + Math.toDegrees((speed / 62.5f / 0.33f * frameDt).toDouble()).toFloat()) % 360f
        val bounce = if (wreck || speed < 5f) 0f else sin(time * 23f + x * 0.01f) * 0.012f * (speed / 500f).coerceIn(0f, 1f)
        val rider = if (driver >= 0) Figures.HEROES.getOrElse(driver) { "" } else ""
        val pxPerM = 62.5f * scale
        val fr = Figures.vehicle(id, "night_stalker", rider, angle, st.wheel) ?: return false
        val k = pxPerM / fr.density
        // gölge: kare siluetinin kendisi (şasi, tekerlek, sürücü); altında aracın boyuna yönünde koyu temas lekesi
        val L = 2.3f; val W = 0.8f
        val a = Math.toRadians(angle.toDouble()).toFloat()
        val fx = sin(a); val fy = cos(a) * 0.375f
        val flen = hypot(fx, fy); val plen = hypot(cos(a), sin(a) * 0.375f)
        castShadow(c, sx, sy, 0f) { fr.draw(c, sx, sy, k, it) }
        c.save(); c.translate(sx, sy); c.rotate(Math.toDegrees(atan2(fy, fx).toDouble()).toFloat())
        val hl = L * pxPerM * flen * 0.46f; val hw = W * pxPerM * plen * 0.40f + 3f * scale
        fill.color = alphaC(0xFF000000.toInt(), 0.30f)
        rect.set(-hl, -hw, hl, hw); c.drawRoundRect(rect, hw, hw, fill)
        c.restore()
        // yol sarsıntısı: karenin dikey kayması 
        // ivmelenince arka çöker, frende burun iner: kare tekerlek çizgisinde birkaç derece yatar
        val lean = st.tilt * (if (angle % 360f in 20f..160f) 1f else if (angle % 360f in 200f..340f) -1f else 0f)
        c.save(); c.rotate(lean, sx, sy)
        fr.draw(c, sx, sy - bounce * pxPerM, k, vehiclePaint(x, y, driver, wreck))
        c.restore()
        if (hp < 0.999f && !wreck) bar(c, sx, sy - fr.top * k - 6 * density, 56 * density, hp, 0xFF60D0FF.toInt())
        if (driver >= 0 && speed > 20 && !wreck) surfaceFx(x, y, dir, speed, 1)
        return true
    }


    // ------------------------------------------------------------------ bölge sınırı: bulut denizi (haritadaki gibi)
    /** yumuşak bulut kabarcığı: merkez yoğun, kenar gürültüyle dağılır (gölgelendirici gerekmez) */
    private val puffBmp: Bitmap by lazy {
        val n = 128
        val rnd = java.util.Random(23)
        val g = Array(9) { FloatArray(9) { rnd.nextFloat() } }
        val px = IntArray(n * n)
        for (y in 0 until n) for (x in 0 until n) {
            val dx = (x - n / 2f) / (n / 2f); val dy = (y - n / 2f) / (n / 2f)
            val d = kotlin.math.sqrt(dx * dx + dy * dy)
            val fx = x * 8f / n; val fy = y * 8f / n
            val ix = fx.toInt().coerceAtMost(7); val iy = fy.toInt().coerceAtMost(7); val tx = fx - ix; val ty = fy - iy
            val a0 = g[iy][ix] + (g[iy][ix + 1] - g[iy][ix]) * tx
            val b0 = g[iy + 1][ix] + (g[iy + 1][ix + 1] - g[iy + 1][ix]) * tx
            val nz = a0 + (b0 - a0) * ty
            val a = ((1f - d) * (0.65f + 0.7f * nz)).coerceIn(0f, 1f)
            val al = (a * a * (3f - 2f * a) * 255f).toInt()
            px[y * n + x] = (al shl 24) or 0xFFFFFF
        }
        Bitmap.createBitmap(px, n, n, Bitmap.Config.ARGB_8888)
    }
    private val cloudPaint = Ink()
    /** V19 bulut denizi dokusu (kusursuz döşenir); yoksa düz renk */
    private val cloudTile: Bitmap? by lazy { com.zenvex.online.ui.UiArt.bitmap(context, "cloud_tile") }
    private val cloudBase = Ink()
    private val cloudDst = RectF()

    private fun cloudHash(i: Int, j: Int, k: Int): Float {
        var h = i * 374761393 + j * 668265263 + k * 2147483647.toInt()
        h = (h xor (h ushr 13)) * 1274126177
        return ((h xor (h ushr 16)) and 0xFFFF) / 65535f
    }

    /** Yavaşça süzülen bulut dokusunu ekrandaki dikdörtgene döşer; taşan kısımlar çizilmeden kırpılır */
    private fun tiled(c: Painter, tile: Bitmap, l: Float, t: Float, r: Float, b: Float, alpha: Int) {
        val size = 360f * scale; val k = tile.width / size
        val ox = wx(time * 7f); val oy = wy(time * 2.5f)
        cloudPaint.tint = 0; cloudPaint.alpha = alpha
        for (j in floor((t - oy) / size).toInt()..floor((b - oy) / size).toInt()) for (i in floor((l - ox) / size).toInt()..floor((r - ox) / size).toInt()) {
            val x = ox + i * size; val y = oy + j * size
            val x0 = max(x, l); val y0 = max(y, t); val x1 = min(x + size, r); val y1 = min(y + size, b)
            if (x1 > x0 && y1 > y0) c.drawBitmap(tile, (x0 - x) * k, (y0 - y) * k, (x1 - x) * k, (y1 - y) * k, x0, y0, x1, y1, cloudPaint)
        }
    }

    /** Bölgenin dışı bulutla kaplı; içeride kenardan içeri doğru seyrelir. Komşu bölge görünmez. */
    private fun drawBorderClouds(c: Painter) {
        val ai = groundArea
        if (ai < 0 || ai >= areas.size || ai in ROOTED) return
        val rs = areas[ai].rects
        if (rs.isEmpty()) return
        val ax0 = rs.minOf { it[0] }; val ay0 = rs.minOf { it[1] }; val ax1 = rs.maxOf { it[2] }; val ay1 = rs.maxOf { it[3] }
        // kenar bulutları bölgenin içine az taşar (sınıra yürüyen oyuncu bulutun altında kaybolmasın)
        val feather = 150f
        val pxW = hud[Native.PX]; val pyW = hud[Native.PY]
        // görüşün dünya aralığı
        val vx0 = camX - viewW / 2 - 140f; val vx1 = camX + viewW / 2 + 140f
        val vy0 = camY - viewH / 2 - 140f; val vy1 = camY + viewH / 2 + 140f
        // alan görüşü ve bandı hiç kesmiyorsa (tamamen içeride) çizme
        if (vx0 > ax0 + feather && vx1 < ax1 - feather && vy0 > ay0 + feather && vy1 < ay1 - feather) return
        val G = 84f
        // dış zemin: bulut tabanı (koyu leylak-gri), bölge dikdörtgeni kesilir
        val l = wx(ax0); val t = wy(ay0); val r = wx(ax1); val b = wy(ay1)
        // (dört dikdörtgenle: clipOutRect bazı ortamlarda desteklenmiyor)
        // yerin altında gök yoktur: Derin Kök'ün dışı karanlıktır
        val deep = hud[Native.DEEP] > 0f
        cloudBase.color = if (deep) 0xFF050706.toInt() else 0xFF8E92B0.toInt()
        val W0 = sw.toFloat(); val H0 = sh.toFloat()
        val ty0 = max(t, 0f); val ty1 = min(b, H0)
        val outs = arrayOf(floatArrayOf(0f, 0f, W0, min(t, H0)), floatArrayOf(0f, max(b, 0f), W0, H0),
            floatArrayOf(0f, ty0, min(l, W0), ty1), floatArrayOf(max(r, 0f), ty0, W0, ty1))
        // V19: bölge dışı kullanıcının bulut denizi dokusuyla (Interface/cloud_tile) döşenir, yavaşça süzülür
        val tile = if (deep) null else cloudTile
        cloudPaint.tint = 0; cloudPaint.alpha = 255
        for (o in outs) {
            if (o[2] <= o[0] || o[3] <= o[1]) continue
            if (tile == null) { c.drawRect(o[0], o[1], o[2], o[3], cloudBase); continue }
            tiled(c, tile, o[0], o[1], o[2], o[3], 255)
        }
        if (deep) return
        // V19: kenar keskin bir çizgiyle kesilmesin: bulut dokusu bölgenin içine doğru ~3 karo boyunca dalgalı ve yumuşak
        // söner (dört kenar bandı ayrı katmanda çizilir, içe doğru saydamlaşan degrade ile maskelenir)
        if (tile != null) {
            val F = 200f * scale
            val wav = 22f * scale * sin(time * 0.5f)
            val bands = arrayOf(
                floatArrayOf(max(l, 0f), t, min(r, W0), t + F + wav, 0f, t, 0f, t + F + wav),
                floatArrayOf(max(l, 0f), b - F - wav, min(r, W0), b, 0f, b, 0f, b - F - wav),
                floatArrayOf(l, max(t, 0f), l + F + wav, min(b, H0), l, 0f, l + F + wav, 0f),
                floatArrayOf(r - F - wav, max(t, 0f), r, min(b, H0), r, 0f, r - F - wav, 0f),
            )
            for (bd in bands) {
                val bx0 = max(bd[0], 0f); val by0 = max(bd[1], 0f); val bx1 = min(bd[2], W0); val by1 = min(bd[3], H0)
                if (bx1 <= bx0 || by1 <= by0) continue
                // kenardan içeri doğru yumuşakça sönen şeritler
                val steps = 10
                for (q in 0 until steps) {
                    val a = q / steps.toFloat(); val z = (q + 1) / steps.toFloat()
                    val left = if (bd[5] != bd[7]) bx0 else max(bx0, min(bd[4] + (bd[6] - bd[4]) * a, bd[4] + (bd[6] - bd[4]) * z))
                    val right = if (bd[5] != bd[7]) bx1 else min(bx1, max(bd[4] + (bd[6] - bd[4]) * a, bd[4] + (bd[6] - bd[4]) * z))
                    val top = if (bd[5] == bd[7]) by0 else max(by0, min(bd[5] + (bd[7] - bd[5]) * a, bd[5] + (bd[7] - bd[5]) * z))
                    val low = if (bd[5] == bd[7]) by1 else min(by1, max(bd[5] + (bd[7] - bd[5]) * a, bd[5] + (bd[7] - bd[5]) * z))
                    val k = 1f - (a + z) / 2
                    if (right > left && low > top) tiled(c, tile, left, top, right, low, (240 * k * k * (3 - 2 * k)).toInt())
                }
            }
        }
        val i0 = floor(vx0 / G).toInt(); val i1 = floor(vx1 / G).toInt(); val j0 = floor(vy0 / G).toInt(); val j1 = floor(vy1 / G).toInt()
        for (j in j0..j1) for (i in i0..i1) {
            val h1 = cloudHash(i, j, 1); val h2 = cloudHash(i, j, 2); val h3 = cloudHash(i, j, 3)
            val wx0 = (i + h1) * G + sin(time * 0.22f + h3 * 6.28f) * 9f
            val wy0 = (j + h2) * G + cos(time * 0.17f + h1 * 6.28f) * 5f
            // bölge dikdörtgenine uzaklık: dışarıda >0, içeride <0 (kenardan derinlik)
            val ox = max(max(ax0 - wx0, wx0 - ax1), 0f); val oy = max(max(ay0 - wy0, wy0 - ay1), 0f)
            val inside = ox == 0f && oy == 0f
            val alpha = if (!inside) 0.95f else {
                val depth = min(min(wx0 - ax0, ax1 - wx0), min(wy0 - ay0, ay1 - wy0))
                ((feather - depth) / feather).coerceIn(0f, 1f).let { it * it * 0.9f }
            }
            if (alpha < 0.02f) continue
            // oyuncunun üstüne (gövdesinin çevresine) bölge içi kenar bulutu çizilmez
            if (inside && hypot(wx0 - pxW, wy0 - (pyW - 50f)) < 150f) continue
            val sz = G * (2.0f + 1.1f * h3) * scale
            val sx = wx(wx0); val sy = wy(wy0)
            // gölge (alt, koyu) sonra ışıklı üst yüz: hacim hissi
            cloudPaint.tint = 0
            cloudPaint.alpha = (alpha * 150).toInt()
            cloudPaint.tint = 0xFF4A4E70.toInt()
            cloudDst.set(sx - sz / 2, sy - sz * 0.38f + sz * 0.08f, sx + sz / 2, sy + sz * 0.38f + sz * 0.08f)
            c.drawBitmap(puffBmp, null, cloudDst, cloudPaint)
            cloudPaint.alpha = (alpha * 255).toInt()
            cloudPaint.tint = if (h1 > 0.5f) 0xFFF4F4FF.toInt() else 0xFFE2E6F8.toInt()
            cloudDst.set(sx - sz * 0.46f, sy - sz * 0.40f - sz * 0.04f, sx + sz * 0.46f, sy + sz * 0.34f - sz * 0.04f)
            c.drawBitmap(puffBmp, null, cloudDst, cloudPaint)
        }
        cloudPaint.tint = 0
    }

    // ------------------------------------------------------------------ yüzeye göre araç izi ve tozu
    /** zemin izi (dünya koordinatı, açı, ömür); yumuşak zeminde (kum, kar, çamur) ve asfaltta frende kalır */
    private class Track(val x: Float, val y: Float, val a: Float, val color: Int, var life: Float, val max: Float, val w: Float)
    private val tracks = ArrayList<Track>()
    private var trackT = 0f

    /** Sürülen yerin yüzeyi: 0 asfalt, 1 toprak/orman, 2 kum, 3 kar, 4 çamur, 5 kül */
    private fun surface(): Int {
        val z = zones.getOrElse(hud[Native.ZONE].toInt()) { "" }
        return when {
            z.contains("Çöl") -> 2
            z.contains("Donmuş") -> 3
            z.contains("Bataklık") -> 4
            z.contains("Yanık") -> 5
            z.contains("Orman") || z.contains("Kamp") || z.contains("Karakol") || z.contains("Cephe") -> 1
            else -> 0
        }
    }

    private fun surfaceFx(x: Float, y: Float, dir: Int, speed: Float, kind: Int) {
        val surf = surface()
        val a = dir * PI.toFloat() / 4
        val bx = -sin(a); val by = -cos(a)
        val back = if (kind >= 2) 95f else 45f
        val wide = if (kind >= 2) 34f else 0f
        val k = (speed / 400f).coerceIn(0.2f, 1f)
        // teker izi: 0,06 sn'de bir iki (araba) ya da bir (motor) iz
        trackT += 1f / 60f
        if (trackT > 0.06f && (surf >= 2 || surf == 1 || speed > 300)) {
            trackT = 0f
            val col = when (surf) { 2 -> 0x55806040; 3 -> 0x66A0B4C8; 4 -> 0x66302818; 5 -> 0x55201A18; 1 -> 0x40403020; else -> 0x45101010 }
            val life = if (surf >= 2) 9f else 4f
            for (side in if (kind >= 2) intArrayOf(-1, 1) else intArrayOf(0)) {
                val tx = x + bx * back + by * side * wide * 0.7f
                val ty = y + by * back * 0.7f - bx * side * wide * 0.5f
                tracks += Track(tx, ty, a, col, life, life, if (kind >= 2) 9f else 6f)
            }
            if (tracks.size > 600) tracks.subList(0, tracks.size - 600).clear()
        }
        if (!Settings.current.particles) return
        // Tekerlek tozu: tek yayıcı. Yüzeye göre renk ve miktar; hız arttıkça sıklaşır. Bulutlar dokulu, kırık parçalar yerçekimli.
        val dust = dustColor(surf)
        val rate = when {
            surf == 0 -> if (speed > 300f) 0.6f else 0f
            else -> (0.8f + speed / 260f).coerceAtMost(3.2f)
        } * (if (kind >= 2) 1f else 0.8f)
        dustAcc += rate * frameDt * 30f
        while (dustAcc >= 1f) {
            dustAcc -= 1f
            val side = if (Math.random() < 0.5) -1f else 1f
            val ox = x + bx * back + by * side * wide * 0.7f
            val oy = y + by * back * 0.7f - bx * side * wide * 0.5f
            val r1 = Math.random().toFloat(); val r2 = Math.random().toFloat() - 0.5f; val r3 = Math.random().toFloat() - 0.5f
            particles += Particle(ox + r3 * 14f, oy + r2 * 8f, 3f + r1 * 8f,
                bx * (45f + 70f * r1) + by * r2 * 120f, by * (28f + 40f * r1) * 0.7f - bx * r2 * 70f, 24f + 38f * r1,
                0.8f + 0.45f * r1, 1.2f, dust, (if (kind >= 2) 7.5f else 6f) * (0.7f + 0.6f * r1),
                // araç ekranda aşağı gidiyorsa iz yukarıda kalır: toz aracın ve sürücünün ÜSTÜNE değil arkasına (varlıkların altına) çizilir
                if (by < -0.05f) 8 else 1)
            // yumuşak zeminde fırlayan parçalar (kum tanesi, çamur topağı, taş kırığı, kar topağı)
            if (surf != 0 && Math.random() < 0.55) {
                val shade = if (surf == 3) 0xFFD8E4F4.toInt() else dust
                particles += Particle(ox, oy, 5f, bx * (30f + 90f * r1) + by * r3 * 160f, by * (20f + 40f * r1) - bx * r3 * 90f, 90f + 120f * r1,
                    0.5f + 0.3f * r1, 0.8f, shade, 2.4f + 1.4f * r1, 0, under = by < -0.05f)
            }
        }
    }

    private var dustAcc = 0f

    /** Yüzeyin toz rengi: kum, kar, çamur, kül, toprak; asfaltta soluk gri */
    private fun dustColor(surf: Int): Int = when (surf) {
        2 -> 0xFFD8B878.toInt()
        3 -> 0xFFEAF2FF.toInt()
        4 -> 0xFF5A6038.toInt()
        5 -> 0xFF54504C.toInt()
        1 -> 0xFF8A6A44.toInt()
        else -> 0xFFB8BCC4.toInt()
    }

    private val ZONE_HARBOR = 15  // world::ZONES_ALL sırası

    /** Kan gölü: öldürülen zombinin altında yayılır, 12 sn'de söner (zemin katmanı, her şeyin altında). */
    private class Pool(val x: Float, val y: Float, val size: Float, var t: Float = 0f)
    private val pools = ArrayList<Pool>()

    private fun drawPools(c: Painter, dt: Float) {
        val it = pools.iterator()
        while (it.hasNext()) {
            val p = it.next()
            p.t += dt
            if (p.t > 12f) { it.remove(); continue }
            drawFxSprite(c, "blood_pool", p.x, p.y, p.size, p.t, alpha = (255 * ((12f - p.t) / 3f).coerceIn(0f, 1f) * 0.85f).toInt(), f = p.x)
        }
    }

    private fun drawTracks(c: Painter, dt: Float) {
        if (tracks.isEmpty()) return
        val it = tracks.iterator()
        while (it.hasNext()) {
            val t = it.next()
            t.life -= dt
            if (t.life <= 0f) { it.remove(); continue }
            val sx = wx(t.x); val sy = wy(t.y)
            if (sx < -50 || sx > sw + 50 || sy < -50 || sy > sh + 50) continue
            val k = (t.life / t.max).coerceIn(0f, 1f)
            val l = 11f * scale; val w = t.w * scale * 0.5f
            c.save(); c.rotate(-Math.toDegrees(t.a.toDouble()).toFloat(), sx, sy)
            // iz: koyu çukur + iki yanda çıkıntı (sıkışmış zemin) + ortada tırtıl çentikleri
            fill.color = alphaC(t.color, k)
            rect.set(sx - w, sy - l, sx + w, sy + l); c.drawRoundRect(rect, w, w, fill)
            fill.color = alphaC(0xFFFFFFFF.toInt(), k * 0.10f)
            c.drawRect(sx - w, sy - l, sx - w * 0.55f, sy + l, fill)          // yan çıkıntıda ışık
            fill.color = alphaC(0xFF000000.toInt(), k * 0.20f)
            var yy = sy - l + 2f * scale
            while (yy < sy + l - scale) { c.drawRect(sx - w * 0.7f, yy, sx + w * 0.7f, yy + scale, fill); yy += 3.4f * scale }
            c.restore()
        }
    }

    private fun drawDrone(c: Painter, o: Int) {
        val x = drawBuf[o + 2]; val y = drawBuf[o + 3]
        val t = drawBuf[o + 6]
        val sx = wx(x); val sy = wy(y)
        val hover = sin(t * 3f) * 6 * scale
        val lift = 150 * scale
        groundBlob(c, sx, sy, 26 * scale, 8 * scale, 0.25f)
        val cy = sy - lift + hover
        fill.color = 0xFF2A2E34.toInt()
        for ((ox, oy) in listOf(-1 to -1, 1 to -1, -1 to 1, 1 to 1)) {
            stroke.color = 0xFF2A2E34.toInt(); stroke.strokeWidth = 4 * scale
            c.drawLine(sx, cy, sx + ox * 26 * scale, cy + oy * 12 * scale, stroke)
            fill.color = 0x60B0C0D0
            c.drawOval(sx + ox * 26 * scale - 14 * scale, cy + oy * 12 * scale - 4 * scale, sx + ox * 26 * scale + 14 * scale, cy + oy * 12 * scale + 4 * scale, fill)
        }
        fill.color = 0xFF3A4048.toInt(); c.drawRoundRect(sx - 14 * scale, cy - 8 * scale, sx + 14 * scale, cy + 8 * scale, 6 * scale, 6 * scale, fill)
        fill.color = if ((t * 4).toInt() % 2 == 0) 0xFF40E0FF.toInt() else 0xFF2080A0.toInt()
        c.drawCircle(sx, cy + 2 * scale, 4 * scale, fill)
    }

    private fun drawArea(c: Painter, o: Int) {
        val kind = drawBuf[o + 1].toInt()
        val x = drawBuf[o + 2]; val y = drawBuf[o + 3]
        val age = drawBuf[o + 6]
        val r = drawBuf[o + 7] * scale
        val lifeF = drawBuf[o + 8]
        val sx = wx(x); val sy = wy(y)
        if (sx + r < 0 || sx - r > sw || sy + r < 0 || sy - r > sh) return
        // tohum yerinden gelir: her göl, her kor yığını kendi biçiminde durur
        val seed = (x * 0.0137f + y * 0.0071f).let { it - floor(it) }; val done = 1f - lifeF
        fun mote(chance: Float, wide: Float, z: Float, rise: Float, life: Float, color: Int, size: Float, look: Int) {
            if (!Settings.current.particles || Math.random() > chance * (drawBuf[o + 7] / 100f).coerceIn(0.5f, 2f)) return
            val a = Math.random().toFloat() * 6.283f; val far = sqrt(Math.random().toFloat()) * drawBuf[o + 7] * 0.8f
            particles += Particle(x + cos(a) * far, y + sin(a) * far * wide, z, 0f, 0f, rise, life, life, color, size, look)
        }
        when (kind) {
            10, 11, 12 -> drawMark(c, o, kind, sx, sy, r)
            6 -> { // patronun bıraktığı kor
                c.effect(sx, sy, r * 1.14f, r * 1.14f, seed, 12, done, 0f, 0xFFFF7A20.toInt(), 0xFFFFE9A0.toInt())
                if (lifeF > 0.2f) { mote(0.30f, 1f, 4f, 78f, 0.7f, 0xFFFF9A30.toInt(), 7f, 6); mote(0.10f, 1f, 10f, 60f, 1.1f, 0xFFFFD070.toInt(), 2.6f, 3) }
                lightSources += floatArrayOf(x, y, drawBuf[o + 7] * 2.6f, 2f, 0.6f * min(1f, lifeF * 3f))
            }
            7 -> { // donmuş yer
                c.effect(sx, sy, r * 1.20f, r * 1.20f, seed, 13, done, 0f, 0xFF8AD0F4.toInt(), 0xFFF4FCFF.toInt())
                mote(0.12f, 1f, 6f, 22f, 1.3f, 0xFFE4F6FF.toInt(), 3f, 3)
            }
            0 -> { // zehir birikintisi
                c.effect(sx, sy, r * 1.16f, r * 0.72f, seed, 11, done, 0f, 0xFF6AB82A.toInt(), 0xFFD8FF8A.toInt())
                mote(0.12f, 0.6f, 0f, 34f, 0.8f, 0xFFB0FF60.toInt(), 3.5f, 3)
            }
            1 -> { // zehir bulutu: yerdeki göl, üstünde kabarıp dağılan sis topları
                c.effect(sx, sy, r * 1.05f, r * 0.64f, seed, 11, done, 0f, 0xD06AB82A.toInt(), 0xFFD8FF8A.toInt())
                for (k in 0..5) {
                    val u = (age * 0.30f + k * 0.1667f).let { it - floor(it) }; val a = k * 2.4f + seed * 6f
                    val w = r * (0.34f + 0.26f * u)
                    val v = ((1f - abs(u * 2f - 1f)) * 1.6f).coerceAtMost(1f) * min(1f, lifeF * 3f)
                    c.effect(sx + cos(a) * r * 0.48f, sy + sin(a) * r * 0.24f - (14f + 58f * u) * scale, w, w * 0.84f, seed + k * 0.17f, 4, 0.12f + 0.62f * u, 0f,
                        alphaC(0xFFB4E05A.toInt(), 0.66f * v), alphaC(0xFF2F4A1C.toInt(), 0.66f * v))
                }
                mote(0.14f, 0.6f, 20f, 40f, 1f, 0xFFC8FF70.toInt(), 3f, 3)
            }
            2 -> { // şifa alanı
                c.effect(sx, sy, r, r * 0.56f, seed, 14, done, 0f, 0xFF50E888.toInt(), 0xFFEFFFE8.toInt())
                mote(0.30f, 0.56f, 6f, 62f, 1.1f, 0xFF90FFB0.toInt(), 4f, 3)
                lightSources += floatArrayOf(x, y, drawBuf[o + 7] * 2f, 2f, 0.4f * min(1f, lifeF * 3f))
            }
            3 -> c.effect(sx, sy, r * 1.25f, r * 0.72f, seed, 3, done, 0f, 0xFF58B0F0.toInt(), 0xFFE8F8FF.toInt())
            4 -> c.effect(sx, sy, r * 1.08f, r * 0.62f, seed, 3, done, 0f, 0xFFE09A50.toInt(), 0xFFFFF0D0.toInt())
            5 -> { // patlama: yer yarılır, ateş topu kabarıp ise döner, ilk anda beyaz çakar
                c.effect(sx, sy, r * 0.95f, r * 0.54f, seed, 6, done, 0f, 0xE0140F0C.toInt(), 0xFFFF9A40.toInt())
                c.effect(sx, sy, r * 1.2f, r * 0.68f, seed, 3, done, 0f, 0xFFFF9A40.toInt(), 0xFFFFF4D8.toInt())
                c.effect(sx, sy - r * 0.42f, r * 0.95f, r * 0.86f, seed, 5, done, 0f, 0xFFFF9A30.toInt(), 0xFFFFF0B0.toInt())
                if (done < 0.3f) c.effect(sx, sy - r * 0.35f, r, r, seed, 2, done / 0.3f, 0f, 0xFFFFB050.toInt(), 0xFFFFFFF0.toInt())
            }
        }
    }

    /** Patronun vuracağı yer: boyutu gerçek vuruş alanıdır; içi dolunca vurur */
    private fun drawMark(c: Painter, o: Int, kind: Int, sx: Float, sy: Float, r: Float) {
        val k = drawBuf[o + 8]
        val len = drawBuf[o + 5] * scale
        val base = drawBuf[o + 9].toInt() or 0xFF000000.toInt(); val hot = 0xFFFFF6E4.toInt()
        when (kind) {
            10 -> c.effect(sx, sy, r, r, 0.37f, 8, k, 0f, base, hot)
            11 -> {
                c.save(); c.translate(sx, sy); c.rotate(Math.toDegrees(drawBuf[o + 4].toDouble()).toFloat())
                c.effect((len - r) / 2f, 0f, (len + r) / 2f, r, 0.37f, 9, k, 0f, base, hot)
                c.restore()
            }
            // halka: ortası ve dışı güvenlidir
            else -> c.effect(sx, sy, r, r, 0.37f, 10, k, len / r, base, hot)
        }
    }

    private fun alphaC(c: Int, a: Float): Int = (c and 0x00FFFFFF) or ((a.coerceIn(0f, 1f) * ((c ushr 24) and 255)).toInt() shl 24)

    // ------------------------------------------------------------------ önbellekli renk geçişleri (alfa 8'lik basamaklara yuvarlanır)
    private class GradientCache : LinkedHashMap<Long, Gradient>(128, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Long, Gradient>) = size > 192
    }
    private val radialCache = GradientCache()
    private val linearCache = GradientCache()
    private val g2 = IntArray(2)
    private val g3 = IntArray(3)
    private val pos3c = floatArrayOf(0f, 0.6f, 1f)
    private val pos3d = floatArrayOf(0f, 0.55f, 1f)
    private fun qa(c: Int): Int {
        val a = (c ushr 24) and 0xFF
        return (c and 0xFFFFFF) or ((((a + 4) / 8) * 8).coerceAtMost(255) shl 24)
    }
    private fun shaderKey(cols: IntArray, pos: FloatArray?): Long {
        var h = 1125899906842597L
        for (c in cols) h = 31 * h + qa(c)
        if (pos != null) for (p in pos) h = 31 * h + p.toRawBits()
        return h * 31 + cols.size
    }
    /** Geçişli boyada saydamlık renklerden gelir: çizmeden önce fill.alpha = 255 (önceki çizimin saydamlığı kalırsa patlama, portre, çubuk soluk çıkar) */
    private fun radial(cx: Float, cy: Float, r: Float, c0: Int, c1: Int): Gradient { g2[0] = c0; g2[1] = c1; return radial(cx, cy, r, g2, null) }
    private fun radial(cx: Float, cy: Float, r: Float, cols: IntArray, pos: FloatArray?): Gradient =
        radialCache.getOrPut(shaderKey(cols, pos)) { Gradient(true, IntArray(cols.size) { qa(cols[it]) }, pos?.copyOf()) }.at(cx, cy, max(r, 0.01f))
    private fun linear(x0: Float, y0: Float, x1: Float, y1: Float, c0: Int, c1: Int): Gradient { g2[0] = c0; g2[1] = c1; return linear(x0, y0, x1, y1, g2, null) }
    private fun linear(x0: Float, y0: Float, x1: Float, y1: Float, cols: IntArray, pos: FloatArray?): Gradient =
        linearCache.getOrPut(shaderKey(cols, pos)) { Gradient(false, IntArray(cols.size) { qa(cols[it]) }, pos?.copyOf()) }.at(x0, y0, x1, y1)

    // ------------------------------------------------------------------ sprite efektleri
    private class Fx(val name: String, var x: Float, var y: Float, val size: Float, val rot: Float, val follow: Boolean, val dur: Float, val frame: Int) {
        var t = 0f
    }
    private val fxs = ArrayList<Fx>()
    private val addPaint = Ink(add = true)
    private val addPixPaint = Ink(smooth = false, add = true)
    private val fxPixPaint = Ink(smooth = false)



    private fun fx(name: String, x: Float, y: Float, size: Float, rot: Float = 0f, follow: Boolean = false, dur: Float = -1f, frame: Int = -1) {
        // V16: efektler kodla (dokulu parçacık, hilal/halka dalgaları, ateş topu); atlas efekt sprite'ları yalnız bilinmeyen adlar için
        val st = Settings.current
        if (!st.particles && name !in setOf("levelup", "teleport", "bolt")) return
        val ex = if (follow) hud[Native.PX] else x
        val ey = if (follow) hud[Native.PY] - (if (name == "levelup") 0f else 30f) else y
        if (weaponFx.named(name, ex, ey, size, rot, dur, follow)) return
        if (!Settings.current.particles && name in setOf("dust", "exhaust", "blood", "spark")) return
        if (fxs.size > 120) fxs.removeAt(0)
        fxs += Fx(name, x, y, size, rot, follow, dur, frame)
    }

    private fun updateFx(dt: Float) {
        val it = fxs.iterator()
        while (it.hasNext()) {
            val f = it.next()
            f.t += dt
            val m = atlas.fx[f.name]
            val done = when {
                m == null -> true
                f.dur > 0 -> f.t > f.dur
                m[2] > 0f -> false
                else -> f.t * m[1] >= m[0]
            }
            if (done) it.remove()
        }
    }

    /** Döngüsel/tek seferlik efekti dünya konumunda çizer (size: dünya pikseli çap). */
    private val fxLoop = FxLoop()

    /** Süren efekt: atlasta görseli varsa kareleri, yoksa koddaki karşılığı ([FxLoop]); [f]: ilerleme (0..1) */
    private fun drawFxSprite(c: Painter, name: String, wxp: Float, wyp: Float, size: Float, t: Float, rot: Float = 0f, alpha: Int = 255, fixedFrame: Int = -1, f: Float = 0f) {
        if (!atlas.has("fx/$name/0")) { fxLoop.draw(c, name, wx(wxp), wy(wyp), size * scale, t, alpha / 255f, f); return }
        val m = atlas.fx[name] ?: return
        val frames = m[0].toInt()
        val fr = if (fixedFrame >= 0) fixedFrame.coerceAtMost(frames - 1) else {
            val f = (t * m[1]).toInt()
            if (m[2] > 0f) f.mod(frames) else f.coerceAtMost(frames - 1)
        }
        val sp = atlas["fx/$name/$fr"] ?: return
        val pixel = m.size > 4 && m[4] > 0f
        val paint = if (m[3] > 0f) (if (pixel) addPixPaint else addPaint) else if (pixel) fxPixPaint else alphaPaint
        paint.alpha = alpha
        val sx = wx(wxp); val sy = wy(wyp)
        val k = size * scale / sp.w
        if (rot != 0f) { c.save(); c.rotate(rot, sx, sy) }
        atlas.draw(c, sp, sx, sy, k, paint)
        if (rot != 0f) c.restore()
        paint.alpha = 255
    }

    /** İksir etkileri: süre HUD'dan gelir; bitince ya da araçtayken çizilmez. */
    private fun drawUseIcon(c: Painter) {
        val sp = useIcon ?: return
        val k = (time - useIconT) / 0.95f
        if (k !in 0f..1f) { useIcon = null; return }
        // hızlı büyür (geri yaylanmadan), yükselir, sonda söner
        val e = 1f - (1f - (k / 0.22f).coerceIn(0f, 1f)).let { it * it * it }
        val sz = 34f * density * (0.4f + 0.6f * e)
        val cx = wx(hud[Native.PX]); val cy = wy(hud[Native.PY] - 160f) - 10f * density * e // eşya adının üstünde durur
        rect.set(cx - sz / 2, cy - sz, cx + sz / 2, cy)
        alphaPaint.alpha = (255 * ((1f - k) / 0.3f).coerceIn(0f, 1f)).toInt()
        atlas.drawFit(c, sp, rect, alphaPaint); alphaPaint.alpha = 255
    }

    private fun drawBuffs(c: Painter) {
        if (hud[Native.IN_VEHICLE] > 0.5f || hud[Native.DEAD] > 0.5f) return
        val px = hud[Native.PX]; val py = hud[Native.PY] - 60
        val hl = hud[Native.HEAL_T]
        if (hl > 0f) drawFxSprite(c, "heal", px, py + 64, 62f, time, alpha = (230 * (hl / 1.2f).coerceIn(0f, 1f)).toInt())
        // hız: bedeni saran camgöbeği rüzgâr girdabı; güç: ayak altında alev halkası (V7 piksel efektler, döngü)
        fun ring(left: Float, name: String, y: Float, size: Float, ph: Float) {
            if (left <= 0f) return
            val a = (left / 1.2f).coerceIn(0f, 1f)
            drawFxSprite(c, name, px, y, size, time + ph, alpha = (235 * a).toInt())
        }
        ring(hud[Native.POWER_T], "fire_ring", py + 62, 150f, 0f)
        ring(hud[Native.SPEED_T], "wind_ring", py + 10, 135f, 0.3f)
    }

    private fun drawFx(c: Painter) {
        drawBuffs(c)
        drawUseIcon(c)
        for (f in fxs) {
            if (f.follow) { f.x = hud[Native.PX]; f.y = hud[Native.PY] - 60 }
            val fade = if (f.dur > 0) ((f.dur - f.t) / 0.4f).coerceIn(0f, 1f) else 1f
            val op = if (f.name == "toxic") 0.72f else 1f  // zehir bulutu yarı saydam: altındaki zombi görünsün
            drawFxSprite(c, f.name, f.x, f.y, f.size, f.t, f.rot, (255 * fade * op).toInt(), f.frame)
        }
    }

    // ------------------------------------------------------------------ doku parçacıkları
    private val texPaints = HashMap<Long, Ink>()
    private val texRect = RectF()

    /** Renk çarpımlı doku boyası (renk başına bir kez; alpha çizimde ayarlanır) */
    private fun texPaint(color: Int, additive: Boolean): Ink {
        val key = (color.toLong() and 0xFFFFFFL) or (if (additive) 1L shl 40 else 0L)
        return texPaints.getOrPut(key) {
            Ink(smooth = false, add = additive).apply { filter = color }
        }
    }

    /** Dokuyu (sx, sy) merkezli [w] px genişlikte çiz; [squash] dikey ezme (yere yatık bulutlar), [anchorBottom] tabanı sabitle (alev) */
    /** Ayakta yere yatık, dokulu halka (toplamalı): düz daire yerine titrek, dithered kenarlı halka */
    private fun drawTexRing(c: Painter, sx: Float, sy: Float, rx: Float, color: Int, a: Float) {
        drawTex(c, FxTex.ring, sx, sy, rx * 2f, 0f, texPaint(color, true), a, 0.5f)
    }

    private fun drawTex(c: Painter, bmp: Bitmap, sx: Float, sy: Float, w: Float, rot: Float, paint: Ink, alpha: Float,
                        squash: Float = 1f, anchorBottom: Boolean = false) {
        if (alpha <= 0.01f || w < 1f) return
        paint.alpha = (alpha * 255f).toInt().coerceIn(0, 255)
        val h = w * bmp.height / bmp.width * squash
        c.save()
        c.translate(sx, sy)
        if (rot != 0f) c.rotate(rot)
        if (anchorBottom) texRect.set(-w / 2f, -h, w / 2f, 0f) else texRect.set(-w / 2f, -h / 2f, w / 2f, h / 2f)
        c.drawBitmap(bmp, null, texRect, paint)
        c.restore()
    }

    private fun drawParticles(c: Painter, under: Boolean = false) {
        val u = scale * density
        for (p in particles) {
            if ((p.kind == 8 || p.under) != under) continue
            val k = (p.life / p.max).coerceIn(0f, 1f)
            val sx = wx(p.x); val sy = wy(p.y) - p.z * scale
            if (sx < -120 || sx > sw + 120 || sy < -160 || sy > sh + 120) continue
            val sd = p.seed
            when (p.kind) {
                0 -> { // kırık parça: yerçekimiyle döner, sonda söner
                    val spin = (p.max - p.life) * (sd - 0.5f) * 900f
                    drawTex(c, FxTex.chunks[(sd * 5f).toInt() % 5], sx, sy, p.size * u * 1.9f, spin, texPaint(p.color, false), min(1f, k * 3f))
                }
                1, 8 -> { // toz / duman bulutu (8: varlıkların altına çizilen araç tozu): çabuk belirir, büyüyerek ve dönerek söner; yere yatık (perspektif)
                    val a = min(1f, (1f - k) * 7f) * Math.pow(k.toDouble(), 0.8).toFloat() * 0.85f
                    val w = p.size * u * (1.6f + 2.4f * (1f - k))
                    // ışığı üstten alan, erirken delinerek dağılan gövde (Renderer.rs, tür 4); altı kendi renginin koyusu
                    val deep = 0xFF000000.toInt() or ((p.color shr 16 and 255) * 11 / 24 shl 16) or ((p.color shr 8 and 255) * 10 / 24 shl 8) or ((p.color and 255) * 10 / 24)
                    c.effect(sx, sy, w * 0.62f, w * 0.52f, sd, 4, (1f - k) * 0.96f, 0f, alphaC(p.color or 0xFF000000.toInt(), min(1f, a * 1.15f)), deep)
                }
                3 -> { // parıltı: dört köşeli yıldız, titreşir, toplamalı
                    val tw = 0.55f + 0.45f * sin(p.life * 17f + sd * 6.3f)
                    drawTex(c, FxTex.sparkle, sx, sy, p.size * u * 3.4f, 0f, texPaint(p.color, true), k * tw)
                }
                4 -> { // piksel kıvılcım: kare, hafif yalpalar, yer yer söner; sarı → turuncu → kor kırmızı
                    if (sin(p.life * 37f + p.x) > -0.55f) {
                        // ateşin kıvılcımı soğudukça kızarır; auranınki kendi renginde kalır
                        val own = (p.color and 255) > 0x90
                        val col = when { own -> p.color; k > 0.66f -> 0xFFFFE07A.toInt(); k > 0.33f -> 0xFFFF9A2E.toInt(); else -> 0xFFC8401E.toInt() }
                        fill.color = alphaC(col, min(1f, k * 1.6f))
                        val h = p.size * u * 0.34f
                        val dx = sin(p.life * 5f + p.y * 0.05f) * 3f * scale
                        c.drawRect(sx + dx - h, sy - h, sx + dx + h, sy + h, fill)
                    }
                }
                6 -> { // alev dili: tabandan doğar, yükselirken incelir ve söner (toplamalı, iki katman: renk + sıcak öz)
                    val grow = Math.sin(Math.PI * (1.0 - k)).toFloat().coerceAtLeast(0.05f)
                    val w = p.size * u * (0.5f + 0.9f * grow)
                    val fl = FxTex.flames[(sd * 6f).toInt() % 6]
                    val a = Math.pow(k.toDouble(), 0.6).toFloat() * min(1f, (1f - k) * 6f)
                    drawTex(c, fl, sx, sy, w, 0f, texPaint(p.color, true), a, 1f, true)
                    drawTex(c, fl, sx, sy, w * 0.62f, 0f, texPaint(0xFFFFFFFF.toInt(), true), a * 0.8f, 0.85f, true)
                }
            }
        }
    }

    /**
     * Düşen bomba: hedefte büyüyen kırmızı halka ve gölge, gökten inen kanatçıklı bomba (düştükçe hızlanır).
     * Görsel gelirse (atlas "s/air_bomb") onu kullanır; yoksa kodla çizilir.
     */
    private fun drawBombs(c: Painter) {
        for (b in bombs) {
            val f = (b.t / b.dur).coerceIn(0f, 1f)
            val sx = wx(b.x); val sy = wy(b.y)
            // hedef işareti ve büyüyen gölge
            c.effect(sx, sy, 200f * scale, 90f * scale, 0.37f, 8, f, 0f, 0xFFFF4A30.toInt(), 0xFFFFF0D8.toInt())
            fill.color = alphaC(0xFF000000.toInt(), 0.15f + 0.4f * f)
            val sr = (20f + 70f * f) * scale
            c.drawOval(sx - sr, sy - sr * 0.4f, sx + sr, sy + sr * 0.4f, fill)
            // bomba: yükseklik f² ile azalır (ivmelenme)
            val alt = (1f - f * f) * 1400f * scale
            val by = sy - alt - 40f * scale
            // bombardıman uçağının gölgesi yerde hedefin üstünden geçer (ilk yarıda)
            atlas["s/bomber_shadow"]?.let { sh ->
                val pf = b.t / 1.6f
                if (pf < 1f) {
                    alphaPaint.alpha = (110 * sin(pf * PI.toFloat())).toInt().coerceIn(0, 255)
                    atlas.draw(c, sh, sx + (pf - 0.35f) * 1500f * scale, sy + (pf - 0.35f) * 300f * scale, scale, alphaPaint)
                    alphaPaint.alpha = 255
                }
            }
            val sp = atlas["s/air_bomb"]
            if (sp != null) {
                // düşüş ıslığı: bombanın arkasında beyaz hava izi
                if (f > 0.15f) drawFxSprite(c, "bomb_whistle", b.x, b.y - alt / scale - 40f - 120f, 120f, b.t)
                atlas.draw(c, sp, sx, by + 40f * scale, scale, pixelPaint); continue
            }
            val w = 16f * scale; val h = 44f * scale
            fill.color = 0xFF3A3F2E.toInt(); c.drawOval(sx - w, by - h, sx + w, by + h * 0.6f, fill)
            fill.color = 0xFF5A6244.toInt(); c.drawOval(sx - w * 0.55f, by - h * 0.9f, sx + w * 0.2f, by + h * 0.2f, fill)
            fill.color = 0xFFC83020.toInt(); c.drawRect(sx - w, by - h * 0.25f, sx + w, by - h * 0.1f, fill)
            fill.color = 0xFF2A2E22.toInt()
            for (k in listOf(-1f, 1f)) c.drawRect(sx + k * w * 0.2f - (if (k < 0) w * 0.9f else 0f), by - h * 1.25f, sx + k * w * 0.2f + (if (k > 0) w * 0.9f else 0f), by - h * 0.95f, fill)
        }
    }

    private fun drawSpears(c: Painter) {
        for (s in spears) {
            val f = (s.t / s.dur).coerceIn(0f, 1f)
            val arc = 160f * 4f * f * (1f - f)
            val x = s.x1 + (s.x2 - s.x1) * f; val y = s.y1 + (s.y2 - s.y1) * f - arc
            // yönelim: yayın türevi
            val dx = s.x2 - s.x1; val dy = (s.y2 - s.y1) - 160f * 4f * (1f - 2f * f)
            val l = max(1f, kotlin.math.hypot(dx, dy))
            val ux = dx / l; val uy = dy / l
            val len = 70f
            val sx = wx(x); val sy = wy(y)
            val tx = sx + ux * len * 0.5f * scale; val ty = sy + uy * len * 0.5f * scale
            val bx = sx - ux * len * 0.5f * scale; val by = sy - uy * len * 0.5f * scale
            stroke.color = 0xFF6A4424.toInt(); stroke.strokeWidth = 3.2f * density
            c.drawLine(bx, by, tx, ty, stroke)
            stroke.color = 0xFF3A2414.toInt(); stroke.strokeWidth = 1.2f * density
            c.drawLine(bx, by, tx, ty, stroke)
            // demir uç
            val px = -uy; val py = ux; val h = 9f * scale; val w = 4f * scale
            val path = Outline()
            path.moveTo(tx + ux * h, ty + uy * h); path.lineTo(tx + px * w, ty + py * w); path.lineTo(tx - px * w, ty - py * w); path.close()
            fill.color = 0xFFD8DDE2.toInt(); c.drawPath(path, fill)
        }
    }

    private fun drawBolts(c: Painter) {
        for (b in bolts) {
            val a = (b.life / 0.45f).coerceIn(0f, 1f)
            for (pass in 0..1) {
                stroke.color = if (pass == 0) alphaC(0xFF7FB0FF.toInt(), a * 0.55f) else alphaC(0xFFFFFFFF.toInt(), a)
                stroke.strokeWidth = (if (pass == 0) 12f else 4f) * density
                for (k in 0 until 9) c.drawLine(wx(b.pts[k * 2]), wy(b.pts[k * 2 + 1]), wx(b.pts[k * 2 + 2]), wy(b.pts[k * 2 + 3]), stroke)
            }
        }
    }

    private fun drawTracers(c: Painter) {
        val sp = atlas["fx/tracer/0"]
        for (t in tracers) {
            val k = t.life / 0.12f
            val x1 = wx(t.x1); val y1 = wy(t.y1); val x2 = wx(t.x2); val y2 = wy(t.y2)
            stroke.color = alphaC(t.color, k * (if (sp != null) 0.35f else 1f)); stroke.strokeWidth = t.width * density
            c.drawLine(x1, y1, x2, y2, stroke)
            if (sp == null) continue
            // V8 iz mermisi: parlak baş namludan hedefe uçar, kuyruk geriye uzanır
            val p = ((1f - k) * 1.4f).coerceIn(0f, 1f)
            val hx = x1 + (x2 - x1) * p; val hy = y1 + (y2 - y1) * p
            val deg = Math.toDegrees(atan2((y2 - y1).toDouble(), (x2 - x1).toDouble())).toFloat() + 180f
            val len = (if (t.width > 2f) 150f else 100f) * scale
            c.save(); c.rotate(deg, hx, hy)
            atlas.draw(c, sp, hx, hy, len / (sp.w * sp.k), fxPixPaint)
            c.restore()
        }
    }

    /** Işık katmanı: günün ve havanın rengi tabandır, üstüne ateş, fener, büyü ve ay eklenir */
    private fun drawLighting(c: Painter) {
        c.beginLight(nature.base())
        gatherCasters()
        if (Settings.current.shadows) groundShadows(c)
        lightPaint.add = true
        lamps = 0
        val night = nature.night
        fun spot(lx: Float, ly: Float, lr: Float, col: Int, k: Float) {
            if (k < 0.02f || lx < -lr || ly < -lr || lx > sw + lr || ly > sh + lr) return
            lightPaint.gradient = radial(lx, ly, lr, alphaC(col, k), 0)
            c.drawCircle(lx, ly, lr, lightPaint)
        }
        fun glow(x: Float, y: Float, rad: Float, col: Int, k: Float) {
            if (k < 0.02f) return
            val lx = wx(x); val ly = wy(y); val lr = rad * scale
            if (lx < -lr || ly < -lr || lx > sw + lr || ly > sh + lr) return
            if (lamps == lampList.size) lampList += Lamp()
            lampList[lamps++].let { it.x = lx; it.y = ly; it.r = lr; it.color = col; it.k = k }
        }
        // oyuncu feneri
        if (!stage && !cinema.on) glow(hud[Native.PX], hud[Native.PY] - 50, 430f, 0xFFFFE8C0.toInt(), 0.62f * night)
        if (!stage && !cinema.on && hud[Native.OPENING] > 0f) glow(hud[Native.PX], hud[Native.PY] - 70, 190f, 0xFFFFD2A0.toInt(), 0.75f * night)
        // alev kıpırdar: ışığı ve arkasındaki gölgeler de onunla oynar
        for (ls in lightSources) {
            val tone = ls[3].toInt(); val flame = tone == Scenery.FLAME
            val live = if (ls.size > 4) ls[4] else if (flame) 0.9f + 0.1f * sin(time * 9f + ls[0]) * sin(time * 5.3f + ls[1]) else 1f
            val dx = if (flame) sin(time * 7.3f + ls[1]) * 5f + sin(time * 12.1f + ls[0]) * 3f else 0f
            glow(ls[0] + dx, ls[1], ls[2] * (0.6f + 0.4f * live), Scenery.TONES[tone], 0.95f * night * live)
        }
        if (Settings.current.fx > 0) for (f in flashes) glow(f.x, f.y, f.r, f.color, f.life / f.max * if (Settings.current.reduceFlash) 0.3f else 1f)
        throwLight(c, ::spot)
        lightSources.clear()
        nature.lights(::spot)
        if (auraGlow > 0f) { glow(hud[Native.PX], hud[Native.PY] - 40f, 190f + 90f * auraGlow, auraTone, (0.16f + 0.34f * auraGlow) * (0.35f + 0.65f * night)); auraGlow = 0f }
        c.shine()
        // kendi parlayan yerler: kor, lamba camı, zehirli su, köklerin ışığı
        if (night > 0.05f) for (i in 0 until drawN) {
            val o = i * Native.STRIDE
            if (drawBuf[o].toInt() != Native.D_STATIC) continue
            val si = drawBuf[o + 1].toInt()
            if (!staticGlow.getOrElse(si) { false }) continue
            val sp = staticSprites[si] ?: continue; val page = atlas.page(sp, c) ?: continue
            val k = sp.k * scale; val l = wx(drawBuf[o + 2]) - sp.ax * k; val t = wy(drawBuf[o + 3]) - sp.ay * k; val s = sp.src
            val beat = 0.86f + 0.14f * sin(time * 2.3f + drawBuf[o + 6] * 5f)
            c.drawGlow(page, s.left.toFloat(), s.top.toFloat(), s.right.toFloat(), s.bottom.toFloat(), l, t, l + sp.w * k, t + sp.h * k, alphaC(-1, night * beat))
        }
        c.compose(nature.look(rushX, rushY))
    }

    /** Sabit nesnelerin gölgesi ışık katmanına düşer: güneşin (gece ayın) ters yanına yatan silueti ve tabanındaki temas karartısı */
    private fun groundShadows(c: Painter) {
        val power = nature.shade; val lean = nature.shadeX; val flat = nature.shadeY
        for (i in 0 until casting) if (casters[i].still < 0) lay(c, casters[i], 1f, 0f, lean * flat * 1.6f, flat, power)
        shadowInk.alpha = (255 * power).toInt().coerceIn(0, 255)
        for (i in 0 until drawN) {
            val o = i * Native.STRIDE
            if (drawBuf[o].toInt() != Native.D_STATIC) continue
            val si = drawBuf[o + 1].toInt(); val sp = shape(si, drawBuf[o + 6]) ?: continue
            val k = sp.k * scale; val h = sp.h * k; val w = sp.w * k
            if (sp.h * sp.k < 30f || staticFlat[si]) continue
            val sx = wx(drawBuf[o + 2]); val sy = wy(drawBuf[o + 3])
            if (sx + w * 2 < 0 || sx - w * 2 > sw || sy - h * 0.2f > sh || sy + h * 0.6f < 0) continue
            val page = atlas.page(sp, c) ?: continue; val s = sp.src
            val reach = sp.ay * k * flat; val slide = sp.ay * k * lean * flat * 1.6f; val l = sx - sp.ax * k
            c.draw(page, s.left.toFloat(), s.top + sp.ay, s.right.toFloat(), s.top.toFloat(), l + slide, sy - 2f * scale, l + slide + w, sy + reach, shadowInk, -slide)
            val r = min(w * 0.40f, sp.ay * k * 0.45f)
            contactInk.gradient = contactTones.at(sx, sy, r)
            contactInk.alpha = (150 + 60 * power).toInt().coerceIn(0, 255)
            c.save(); c.translate(0f, sy); c.scale(1f, 0.34f); c.translate(0f, -sy)
            c.drawCircle(sx, sy, r, contactInk)
            c.restore()
        }
    }
    private val shadowInk = Ink().apply { tint = 0xFF000000.toInt() }

    // ------------------------------------------------------------------ canlı ışık: önünü kesen her şeyin gölgesi
    private class Lamp { var x = 0f; var y = 0f; var r = 0f; var color = 0; var k = 0f }
    private val lampList = ArrayList<Lamp>()
    private var lamps = 0
    private val openInk = Ink().apply { color = -1 }
    private val castM = android.graphics.Matrix()
    private val castV = FloatArray(9).also { it[8] = 1f }

    /** Sabit nesneler de siluet listesine girer (karakterler çizilirken girmiştir) */
    private fun gatherCasters() {
        if (!Settings.current.shadows) return
        for (i in 0 until drawN) {
            val o = i * Native.STRIDE
            if (drawBuf[o].toInt() != Native.D_STATIC) continue
            val si = drawBuf[o + 1].toInt(); val sp = shape(si, drawBuf[o + 6]) ?: continue
            if (sp.h * sp.k < 30f || staticFlat[si]) continue
            val sx = wx(drawBuf[o + 2]); val sy = wy(drawBuf[o + 3]); val k = sp.k * scale
            if (sx + sp.w * k * 1.5f < 0 || sx - sp.w * k * 1.5f > sw || sy < -120f * scale || sy - sp.h * k > sh + 200f * scale) continue
            caster(sx, sy, sp.ay * k, sp.w * k).still = o
        }
    }

    /** Silueti ayağından yere yatırır: [bx], [by] tabanın, [vx], [vy] boyun gittiği yön */
    private fun lay(c: Painter, k: Caster, bx: Float, by: Float, vx: Float, vy: Float, a: Float, ink: Ink = shadowInk) {
        ink.alpha = (255 * a * k.strength).toInt().coerceIn(0, 255)
        if (ink.alpha == 0) return
        castV[0] = bx; castV[3] = by; castV[1] = -vx; castV[4] = -vy
        castM.setValues(castV)
        c.save(); c.translate(k.x, k.y); c.concat(castM); c.translate(-k.x, -k.y)
        stamp(c, k, ink)
        c.restore()
    }
    private fun stamp(c: Painter, k: Caster, ink: Ink) {
        val o = k.still
        if (o < 0) { k.draw?.invoke(ink); return }
        val sp = shape(drawBuf[o + 1].toInt(), drawBuf[o + 6]) ?: return
        val page = atlas.page(sp, c) ?: return
        val g = sp.k * scale; val l = k.x - sp.ax * g; val s = sp.src
        c.draw(page, s.left.toFloat(), s.top.toFloat(), s.right.toFloat(), s.top + sp.ay, l, k.y - sp.ay * g, l + sp.w * g, k.y, ink)
    }

    /**
     * Işıkları katmana ekler. En güçlü birkaç ışık önündekilere bakar: ışık yüzeyinin saydamlık kanalında önce ışığın çevresi açılır, her siluet
     * ışığın tersine yatırılıp kapatılır, sonra ışık yalnız açık kalan yere düşer. Işığın önünde (bize sırtı dönük) duran koyu kalır.
     */
    private fun throwLight(c: Painter, spot: (Float, Float, Float, Int, Float) -> Unit) {
        val fx = Settings.current.fx
        val most = if (!Settings.current.shadows) 0 else if (fx >= 2) 4 else if (fx == 1) 2 else 0
        val reach = if (fx >= 2) 18 else 9
        for (n in 0 until lamps) {
            // en güçlü ışık başa gelir
            if (n < most) {
                var best = n
                for (i in n + 1 until lamps) if (lampList[i].k * lampList[i].r > lampList[best].k * lampList[best].r) best = i
                if (best != n) { val t = lampList[n]; lampList[n] = lampList[best]; lampList[best] = t }
            }
            val l = lampList[n]
            if (n >= most || l.k < 0.10f || l.r < 90f * scale) { spot(l.x, l.y, l.r, l.color, l.k); continue }
            val foot = l.y + 40f * scale
            nearby.clear()
            for (i in 0 until casting) {
                val k = casters[i]
                k.gap = hypot(k.x - l.x, (k.y - foot) * 1.25f)
                if (k.gap < 26f * scale || k.gap > l.r * 0.92f) continue
                nearby += k
            }
            if (nearby.isEmpty()) { spot(l.x, l.y, l.r, l.color, l.k); continue }
            nearby.sortBy { it.gap }
            val used = min(reach, nearby.size)
            c.block(1)
            c.drawRect(max(0f, l.x - l.r), max(0f, l.y - l.r), min(sw.toFloat(), l.x + l.r), min(sh.toFloat(), l.y + l.r), openInk)
            c.block(2)
            for (i in 0 until used) {
                val k = nearby[i]
                val dx = (k.x - l.x) / k.gap; val dy = (k.y - foot) * 1.25f / k.gap
                // ışık alçaktan gelir: uzaktaki şeyin gölgesi daha çok uzar, kenara doğru söner
                val long = (k.gap / (120f * scale)).coerceIn(0.55f, 1.9f)
                val fade = 0.88f * (1f - (k.gap / l.r).let { it * it * it })
                val side = if (dy >= 0f) 1f else -1f
                lay(c, k, max(0.22f, abs(dy)), -dx * side * 0.62f, dx * long, dy * long * 0.8f, fade)
            }
            // ışığın bize yakın yanındaki şeyin sırtı görünür: koyu kalır. Ardındakinin yüzü aydınlanır, kendi gölgesi üstüne binmez
            for (i in 0 until used) { val k = nearby[i]; if (k.y > foot + 8f * scale) { shadowInk.alpha = (120 * k.strength).toInt(); stamp(c, k, shadowInk) } }
            c.block(1)
            for (i in 0 until used) { val k = nearby[i]; if (k.y <= foot + 8f * scale) { shadowInk.alpha = 255; stamp(c, k, shadowInk) } }
            c.block(3)
            spot(l.x, l.y, l.r, l.color, l.k)
            c.block(0)
        }
        nearby.clear()
    }
    private val nearby = ArrayList<Caster>()
    private val contactInk = Ink()
    private val contactTones = Gradient(true, intArrayOf(0xD0000000.toInt(), 0x90000000.toInt(), 0), floatArrayOf(0f, 0.55f, 1f))
    /** hızlı hareketin izi: takla, araç ve savrulma anında kamera yönünde (ekran oranı) */
    private var rushX = 0f; private var rushY = 0f

    /** Konuşma balonları: isim → (metin, bitiş zamanı) */
    private val bubbles = java.util.concurrent.ConcurrentHashMap<String, Pair<String, Float>>()
    private val plateRects = ArrayList<RectF>()

    /** Yazılan sohbet mesajını konuşanın kafasının üstünde 5 sn gösterir. */
    fun bubble(name: String, text: String) { bubbles[name] = text.take(140) to time + (4f + text.length * 0.05f).coerceAtMost(9f) }

    private fun drawPlates(c: Painter) {
        plateRects.clear()
        val d = density
        // kameraya yakın olanlar önce; kendi karakterin her zaman ilk. İsimler asla yerinden kaydırılmaz: başkasınınkiyle
        // çakışan isim (kalabalıkta) saydamlaşır, kendi ismin ve boss'unki hep tam görünür.
        val cx = sw / 2f; val cy = sh / 2f
        plates.sortWith(compareBy({ if (it.self) 0 else 1 }, { hypot(it.x - cx, it.y - cy) }))
        val myLevel = hud[Native.LEVEL].toInt()
        var named = 0
        for (p in plates) {
            // patronun adı ve canı üstteki panelde: başının üstünde ikinci kez çizilmez
            if (p.boss && hud[Native.BOSS_HP] >= 0) continue
            if (p.lvl > 0) { drawCreaturePlate(c, p, myLevel); continue }
            val ts = if (p.boss) 15 * d else if (p.small) 9.5f * d else 11.5f * d
            val y = p.y - (if (p.hp >= 0) 10 * d else 2 * d)
            if (p.hp >= 0) bar(c, p.x, p.y - 3 * d, if (p.boss) 120 * d else 52 * d, p.hp, if (p.boss) 0xFFFF4A3A.toInt() else 0xFFE04848.toInt())
            if (p.text.isEmpty()) continue
            if (named >= 12 && !p.boss && !p.self) continue
            val w = text.apply { typeface = fontBold; textSize = ts }.measureText(p.text) / 2 + 3 * d
            val lines = 1 + (if (p.sub != null) 1 else 0) + (if (p.title != null) 1 else 0)
            val r = RectF(p.x - w, y - ts * lines - 2 * d, p.x + w, y + 3 * d)
            val crowded = !p.self && !p.boss && plateRects.any { RectF.intersects(it, r) }
            plateRects += r
            named++
            if (crowded) c.saveFaded(80)
            drawText(c, p.text, p.x, y, ts, p.color, center = true, tr = !p.person)   // oyuncu ve klan adı çevrilmez
            var top = y - ts
            if (p.sub != null) { drawText(c, p.sub, p.x, y - ts * 1.1f, ts * 0.85f, p.subColor, center = true, tr = !p.person); top -= ts }
            if (p.title != null && !Settings.current.hideTitles) { drawTitle(c, p.title, p.titleRank, p.x, top - 3 * d, ts * 0.85f); top -= ts * 1.25f }
            if (crowded) c.restore()
            // konuşma balonu (oyuncular): koyu yarı saydam balon, konturuz beyaz yazı, en çok 3 satır
            bubbles[p.text]?.let { (msg, until) ->
                if (until < time) { bubbles.remove(p.text); return@let }
                drawBubble(c, msg, p.x, top - 4 * d, until - time)
            }
        }
    }

    private val bubbleText = Ink().apply { color = 0xFFFFFFFF.toInt() }

    /** Sohbet balonu: [bottom] kuyruğun ucu. Yazı konturuz, satırlara bölünür; son yarım saniyede söner. */
    private fun drawBubble(c: Painter, msg: String, x: Float, bottom: Float, left: Float) {
        val d = density
        val ts = 13f * d
        bubbleText.typeface = fontBold; bubbleText.textSize = ts
        val maxW = 210f * d
        val lines = ArrayList<String>()
        var line = StringBuilder()
        for (word in msg.split(' ')) {
            val tryLine = if (line.isEmpty()) word else "$line $word"
            if (bubbleText.measureText(tryLine) <= maxW || line.isEmpty()) { line.clear(); line.append(tryLine) }
            else { lines += line.toString(); line = StringBuilder(word) }
            if (lines.size == 3) break
        }
        if (lines.size < 3 && line.isNotEmpty()) lines += line.toString()
        if (lines.size == 3 && lines.joinToString(" ").length < msg.length) lines[2] = lines[2].trimEnd().take(28) + "…"
        val w = lines.maxOf { bubbleText.measureText(it) } / 2 + 9 * d
        val lh = ts * 1.22f
        val h = lh * lines.size + 9 * d
        val a = (left / 0.5f).coerceIn(0f, 1f)
        val bb = RectF(x - w, bottom - 7 * d - h, x + w, bottom - 7 * d)
        fill.color = Color.argb((235 * a).toInt(), 18, 20, 26); c.drawRoundRect(bb, 7 * d, 7 * d, fill)
        path.reset(); path.moveTo(x - 6 * d, bb.bottom - 1); path.lineTo(x + 6 * d, bb.bottom - 1); path.lineTo(x, bottom); path.close()
        c.drawPath(path, fill)
        stroke.color = Color.argb((150 * a).toInt(), 255, 255, 255); stroke.strokeWidth = 1.2f * d
        c.drawRoundRect(bb, 7 * d, 7 * d, stroke)
        bubbleText.alpha = (255 * a).toInt(); bubbleText.centered = true
        lines.forEachIndexed { i, l -> c.drawText(l, x, bb.top + 4.5f * d + lh * (i + 1) - lh * 0.22f, bubbleText) }
    }

    /**
     * Yaratık plakası: üstte adı (türün rengi), altında can çubuğu. Çubuğun solunda kalkan biçimli seviye rozeti: rengi
     * seviye farkını söyler (gri: XP vermez, yeşil: kolay, sarı: denk, turuncu: zor, kırmızı: çok zor). Can çubuğun içinde.
     */
    private fun drawCreaturePlate(c: Painter, p: Plate, myLevel: Int) {
        val d = density
        val bw = if (p.boss) 150 * d else if (p.small) 66 * d else 84 * d
        val bh = if (p.boss) 13 * d else 10 * d
        val by = p.y - 2 * d
        val left = p.x - bw / 2
        // kalabalıkta üst üste binen plaka yerinden oynamaz, saydamlaşır
        val area = RectF(left - bh, by - bh * 2.2f, left + bw, by + bh)
        val crowded = !p.boss && plateRects.any { RectF.intersects(it, area) }
        plateRects += area
        if (crowded) c.saveFaded(70)
        drawCreaturePlateBody(c, p, myLevel, bw, bh, by, left)
        if (crowded) c.restore()
    }

    private fun drawCreaturePlateBody(c: Painter, p: Plate, myLevel: Int, bw: Float, bh: Float, by: Float, left: Float) {
        val d = density
        // çubuk
        rect.set(left - 1.5f * d, by - bh / 2 - 1.5f * d, left + bw + 1.5f * d, by + bh / 2 + 1.5f * d)
        fill.color = 0xE0101216.toInt(); c.drawRoundRect(rect, 3 * d, 3 * d, fill)
        val col = if (p.boss) 0xFFFF4A3A.toInt() else 0xFFD8403C.toInt()
        rect.set(left, by - bh / 2, left + bw * p.hp.coerceIn(0f, 1f), by + bh / 2)
        if (rect.width() > 0) {
            fill.gradient = linear(0f, rect.top, 0f, rect.bottom, lighten(col, 1.4f), col)
            c.drawRoundRect(rect, 2 * d, 2 * d, fill); fill.gradient = null
        }
        if (p.hpCur >= 0) drawText(c, "${fmtShort(p.hpCur)} / ${fmtShort(p.hpMax)}", p.x + 7 * d, by + bh * 0.36f, bh * 0.92f, 0xFFFFFFFF.toInt(), center = true)
        // seviye rozeti (kalkan)
        val diff = p.lvl - myLevel
        val lc = when {
            myLevel - p.lvl > XP_LEVEL_GAP -> 0xFF8A8F96.toInt()
            diff <= -3 -> 0xFF5CC85A.toInt()
            diff <= 2 -> 0xFFF2C94A.toInt()
            diff <= 5 -> 0xFFF08A3A.toInt()
            else -> 0xFFE8433A.toInt()
        }
        val r = bh * 0.72f + 1 * d
        val bx = left - 1 * d
        path.reset()
        path.moveTo(bx - r, by - r); path.lineTo(bx + r, by - r); path.lineTo(bx + r, by + r * 0.25f)
        path.quadTo(bx + r, by + r * 0.8f, bx, by + r * 1.25f); path.quadTo(bx - r, by + r * 0.8f, bx - r, by + r * 0.25f); path.close()
        fill.color = 0xF0161A20.toInt(); c.drawPath(path, fill)
        stroke.color = lc; stroke.strokeWidth = 1.8f * d; c.drawPath(path, stroke)
        drawText(c, p.lvl.toString(), bx, by + r * 0.38f, if (p.lvl >= 100) r * 0.95f else r * 1.15f, lc, center = true)
        // ad
        if (p.text.isNotEmpty()) drawText(c, p.text, p.x, by - bh / 2 - 4 * d, if (p.boss) 14 * d else 10.5f * d, p.color, center = true)
    }

    private fun fmtShort(n: Int): String = when {
        n >= 1_000_000 -> "%.1fM".format(n / 1_000_000f).replace(".0M", "M")
        n >= 10_000 -> "${n / 1000}B"
        else -> n.toString()
    }


    /**
     * Oyuncu başındaki unvan: arka plaka yok (oyunu kapatmasın), küçük ve okunaklı yazı.
     * 1. altın, 2. gümüş, 3. bronz: metal geçişli yazı, üstünden kayan ışık, çevresinde göz kırpan piksel yıldızlar;
     * 1.'nin önünde küçük taç. 4-10 sade açık mavi.
     */
    private fun drawTitle(c: Painter, raw: String, rank: Int, x: Float, y: Float, size: Float) {
        val t = I18n.t(raw)
        val d = density
        val ts = size * 0.92f
        if (rank !in 1..3) { drawText(c, t, x, y, ts, 0xFFAED6FF.toInt(), center = true); return }
        val (hi, mid, lo) = when (rank) {
            1 -> Triple(0xFFFFF4B0.toInt(), 0xFFFFC83A.toInt(), 0xFFC07A10.toInt())
            2 -> Triple(0xFFFFFFFF.toInt(), 0xFFD6DEE8.toInt(), 0xFF7A8696.toInt())
            else -> Triple(0xFFFFD8B0.toInt(), 0xFFE0904A.toInt(), 0xFF8A4A1E.toInt())
        }
        text.typeface = fontBold; text.textSize = ts
        val tw = text.measureText(t)
        val left = x - tw / 2; val top = y - ts
        // ince plaka: koyu zemin, sıra renginde ince kenar ve üst ışık çizgisi (kanatlı kurdele kaldırıldı; sıralama
        // plakası görselleri gelince onlar çizilecek)
        val pw = tw / 2 + 10 * d; val pcy = y - ts * 0.36f; val ph = ts * 0.78f
        tutOval.set(x - pw, pcy - ph, x + pw, pcy + ph * 0.92f)
        fill.color = 0xC8100E0C.toInt(); c.drawRoundRect(tutOval, 3 * d, 3 * d, fill)
        stroke.color = alphaC(mid, 0.85f); stroke.strokeWidth = 1.1f * d; c.drawRoundRect(tutOval, 3 * d, 3 * d, stroke)
        stroke.color = alphaC(hi, 0.35f); stroke.strokeWidth = 0.8f * d
        c.drawLine(tutOval.left + 4 * d, tutOval.top + 1.6f * d, tutOval.right - 4 * d, tutOval.top + 1.6f * d, stroke)
        // koyu kontur
        textStroke.typeface = fontBold; textStroke.textSize = ts; textStroke.strokeWidth = ts * 0.2f
        textStroke.centered = true; textStroke.alpha = 230
        c.drawText(t, x, y, textStroke)
        // metal geçiş + kayan ışık bandı
        val u = left + ((time * 0.45f + rank * 0.3f) % 1.6f) * (tw + 80 * d) - 40 * d
        g3[0] = hi; g3[1] = mid; g3[2] = lo
        text.gradient = linear(0f, top, 0f, y, g3, pos3d)
        text.centered = true
        c.drawText(t, x, y, text)
        g3[0] = 0x00FFFFFF; g3[1] = 0xB0FFFFFF.toInt(); g3[2] = 0x00FFFFFF
        text.gradient = linear(u - 18 * d, top, u + 18 * d, y, g3, null)
        c.drawText(t, x, y, text)
        text.gradient = null; text.centered = false
        // 1.: küçük piksel taç
        if (rank == 1) {
            val cx = left - 9 * d; val cy = y - ts * 0.42f; val k = ts * 0.09f
            fill.color = 0xFF2A1A08.toInt(); c.drawRect(cx - 5 * k - k, cy - 3 * k - k, cx + 5 * k + k, cy + 3 * k + k, fill)
            fill.color = mid
            c.drawRect(cx - 5 * k, cy, cx + 5 * k, cy + 3 * k, fill)
            for (i in -1..1) c.drawRect(cx + i * 4 * k - k, cy - 3 * k, cx + i * 4 * k + k, cy, fill)
            fill.color = 0xFFE03A3A.toInt(); c.drawRect(cx - k, cy + k, cx + k, cy + 2 * k, fill)
        }
        // plakanın kenarlarında doğup sönen dört köşeli yıldız parıltıları (ilk 3; 1.'de daha çok)
        val n = 6 - rank * 1
        for (i in 0 until n) {
            val life = (time * (0.55f + i * 0.07f) + i * 0.618f) % 1f
            val a = sin(life * PI.toFloat())
            if (a < 0.08f) continue
            val side = ((i * 0.37f + 0.11f + (time * 0.05f).toInt() * 0.29f) % 1f)
            val px = tutOval.left + side * tutOval.width()
            val py = if (i % 2 == 0) tutOval.top else tutOval.bottom
            val r = (2.2f + 2.6f * a) * d * (if (rank == 1) 1.15f else 1f)
            path.reset()
            path.moveTo(px, py - r); path.quadTo(px, py, px + r, py); path.quadTo(px, py, px, py + r)
            path.quadTo(px, py, px - r, py); path.quadTo(px, py, px, py - r); path.close()
            fill.color = alphaC(hi, a); c.drawPath(path, fill)
            fill.color = alphaC(0xFFFFFFFF.toInt(), a * 0.9f); c.drawCircle(px, py, r * 0.18f, fill)
        }
    }

    /** Kaplama boyası: kaplama başına önbellekli renk matrisi filtresi (piksel kahramanda bulanıksız) */
    private val skinPaints = HashMap<String, Ink>()
    private fun skinPaint(id: String, pixel: Boolean): Ink = skinPaints.getOrPut(id + pixel) {
        Ink(smooth = !pixel).apply { skin = Skins.tone(id) }
    }


    private fun drawFloaters(c: Painter) {
        for (f in floaters) {
            val k = (f.life / f.max)
            // girişte büyüyüp oturur; kritikte daha sert ve iki aşamalı
            val e = ((1f - k) / 0.16f).coerceIn(0f, 1f)
            val pop = if (f.crit) 1f + 0.75f * (1f - e) * (1f - e) + 0.06f * sin(e * PI.toFloat() * 3f) * (1f - e) else 1f + 0.42f * (1f - e) * (1f - e)
            drawText(c, f.text, wx(f.x), wy(f.y), f.size * density * pop * 0.75f, alphaC(f.color, min(1f, k * 2.5f)), center = true)
        }
    }

    private fun drawText(c: Painter, raw: String, x: Float, y: Float, size: Float, color: Int, center: Boolean = false, font: Typeface = fontBold, tr: Boolean = true) {
        val s = if (tr) I18n.t(raw) else raw
        text.typeface = font; textStroke.typeface = font
        text.textSize = size; textStroke.textSize = size
        textStroke.strokeWidth = size * 0.18f
        text.centered = center; textStroke.centered = center
        textStroke.alpha = (color ushr 24) and 255
        c.drawText(s, x, y, textStroke)
        text.color = color
        c.drawText(s, x, y, text)
    }

    private fun bar(c: Painter, cx: Float, y: Float, w: Float, v: Float, color: Int) {
        val h = 5 * density
        rect.set(cx - w / 2 - 1.5f * density, y - h / 2 - 1.5f * density, cx + w / 2 + 1.5f * density, y + h / 2 + 1.5f * density)
        fill.color = 0xC0101418.toInt(); c.drawRoundRect(rect, h, h, fill)
        rect.set(cx - w / 2, y - h / 2, cx - w / 2 + w * v.coerceIn(0f, 1f), y + h / 2)
        fill.gradient = linear(0f, rect.top, 0f, rect.bottom, lighten(color, 1.35f), color)
        c.drawRoundRect(rect, h / 2, h / 2, fill); fill.gradient = null
    }

    private fun lighten(c: Int, k: Float): Int = Color.argb(Color.alpha(c), min(255, (Color.red(c) * k).toInt()), min(255, (Color.green(c) * k).toInt()), min(255, (Color.blue(c) * k).toInt()))

    private fun placeholder(c: Painter, x: Float, y: Float, col: Int) {
        groundBlob(c, x, y, 20 * scale, 6 * scale, 0.3f)
        fill.color = col; c.drawRoundRect(x - 14 * scale, y - 100 * scale, x + 14 * scale, y, 12 * scale, 12 * scale, fill)
    }

    // ------------------------------------------------------------------ HUD

    private fun hurtVeil(c: Painter) {
        val hp = hud[Native.HP]; val maxHp = max(1f, hud[Native.MAXHP])
        // kırmızı vinyet (hasar / düşük can)
        val low = ((0.3f - hp / maxHp) / 0.3f).coerceIn(0f, 1f) * (0.5f + 0.5f * sin(time * 5f))
        if (whiteFlash > 0.01f) { fill.color = alphaC(0xFFE8F0FF.toInt(), whiteFlash * if (Settings.current.reduceFlash) 0.12f else 0.6f); c.drawRect(0f, 0f, sw.toFloat(), sh.toFloat(), fill) }
        val vr = max(vignetteRed, low * 0.6f) * if (Settings.current.reduceFlash) 0.55f else 1f
        if (vr > 0.01f) {
            g3[0] = 0; g3[1] = 0; g3[2] = alphaC(0xFFB00010.toInt(), vr)
            fill.alpha = 255; fill.gradient = radial(sw / 2f, sh / 2f, max(sw, sh) * 0.7f, g3, pos3c)
            c.drawRect(0f, 0f, sw.toFloat(), sh.toFloat(), fill); fill.gradient = null
        }
    }

    private fun drawHud(c: Painter) {
        val d = density
        val hp = hud[Native.HP]; val maxHp = max(1f, hud[Native.MAXHP])
        hurtVeil(c)
        // ---- sol üst: portre, çevresinde tecrübe halkası, yanında can
        val px0 = 16 * d; val py0 = 14 * d
        val pr = 30 * d
        val ch = hud[Native.CHARACTER].toInt()
        val pcx = px0 + pr; val pcy = py0 + pr
        fill.alpha = 255; fill.gradient = radial(pcx, pcy, pr, 0xFF2E3A44.toInt(), 0xFF14120E.toInt())
        c.drawCircle(pcx, pcy, pr, fill); fill.gradient = null
        val face = Figures.portraitNow(Figures.HEROES.getOrElse(ch) { "kael" })
        if (face != null) {
            c.drawPicture(face, null, pcx - pr + 2 * d, pcy - pr + 2 * d, pcx + pr - 2 * d, pcy + pr - 2 * d, pr)
        }
        stroke.color = 0xFF15120D.toInt(); stroke.strokeWidth = 5f * d
        c.drawCircle(pcx, pcy, pr + 1 * d, stroke)
        stroke.color = 0xFF5A5446.toInt(); stroke.strokeWidth = 3f * d
        c.drawCircle(pcx, pcy, pr + 1 * d, stroke)
        stroke.color = 0xFFFFC94A.toInt()
        val gone = (hud[Native.XP] / max(1f, hud[Native.XPNEXT])).coerceIn(0f, 1f)
        c.drawArc(pcx - pr - 1 * d, pcy - pr - 1 * d, pcx + pr + 1 * d, pcy + pr + 1 * d, 90f, 360f * gone, false, stroke)
        // seviye rozeti
        fill.color = 0xFF15120D.toInt(); c.drawCircle(pcx + pr * 0.72f, pcy + pr * 0.72f, 12 * d, fill)
        stroke.color = 0xFFFFC94A.toInt(); stroke.strokeWidth = 1.5f * d; c.drawCircle(pcx + pr * 0.72f, pcy + pr * 0.72f, 12 * d, stroke)
        drawText(c, hud[Native.LEVEL].toInt().toString(), pcx + pr * 0.72f, pcy + pr * 0.72f + 4.5f * d, 13 * d, 0xFFFFE9A8.toInt(), true)
        val bx = pcx + pr + 10 * d; val bw = 190 * d
        hudBar(c, bx, py0 + 13 * d, bw, 18 * d, hp / maxHp, 0xFFE8483C.toInt(), "${hp.roundToInt()} / ${maxHp.roundToInt()}",
            hud[Native.SHIELD] / maxHp)
        if (hud[Native.POISON] > 0) drawText(c, "Zehirlendin", bx, py0 + 48 * d, 13 * d, 0xFF9AFF40.toInt())
        // ---- üst orta: bölge, saat
        val zi = hud[Native.ZONE].toInt()
        val zone = if (zi == zoneLabelOf && zoneLabel.isNotEmpty()) zoneLabel else zones.getOrElse(zi) { "" }
        val bossOn = hud[Native.BOSS_HP] >= 0 && hud[Native.BOSS_MAX] > 0
        drawText(c, if (serverTitle.isNotEmpty() && Mode.online) "$serverTitle · $zone" else zone, sw / 2f, 26 * d, 15 * d, 0xFFFFE9A8.toInt(), true, fontDisplay)
        if (hud[Native.PVP] > 0f && Mode.online) {
            val a = 0.65f + 0.35f * kotlin.math.sin(time * 4f)
            drawText(c, "⚔ PvP Bölgesi · Oyuncular Saldırabilir", sw / 2f, 44 * d, 12 * d, alphaC(0xFFFF5A4A.toInt(), a), true)
        }
        // boss barı (üst orta bağlamsal panel)
        if (bossOn) {
            // solda durum yazısı, sağda altın kapsülü: ikisine de değmeden, sığarsa ortada
            val right = (if (HudLayout.pillLeft > 0f) HudLayout.pillLeft * touchK else sw * 0.72f) - 10 * d
            val half = minOf(sw * 0.21f, right - sw / 2f, sw / 2f - 170 * d)
            val x0 = if (half >= 100 * d) sw / 2f - half else 170 * d
            val w = if (half >= 100 * d) half * 2 else (right - x0).coerceAtLeast(80 * d)
            drawText(c, lordName.getOrElse(hud[Native.BOSS_ID].toInt() - 1) { "TİTAN" }, x0 + w / 2, 64 * d, 16 * d, 0xFFFF6A50.toInt(), true, fontDisplay)
            hudBar(c, x0, 70 * d, w, 12 * d, hud[Native.BOSS_HP] / hud[Native.BOSS_MAX], 0xFFD02A20.toInt(),
                "${hud[Native.BOSS_HP].roundToInt()}", 0f)
        }
        // ---- sağ üst: radar (altın ve elmas Compose şeridinde: GameScreen.CurrencyBar)
        val rr = 64 * d
        val rcx = sw - 16 * d - rr; val rcy = 16 * d + rr
        drawRadar(c, rcx, rcy, rr)
        // saat, mevsim ve hava
        drawText(c, nature.clock() + " · " + nature.label(), rcx, rcy + rr + 15 * density, 10.5f * density, 0xFFF2E8CC.toInt(), true, tr = false)
        // ---- araç durumu: "Araçtan İn" tuşunun altında (sol üstteki tuş sırası bu çubuğun üstünü örtüyordu)
        if (hud[Native.IN_VEHICLE] > 0) {
            val vx = btnVehicle.r.centerX(); val vy = btnVehicle.r.bottom + 28 * d
            hudBar(c, vx - 50 * d, vy, 100 * d, 8 * d, hud[Native.VEHICLE_HP], 0xFF60D0FF.toInt(), null, 0f)
            drawText(c, "Yakıt %${hud[Native.FUEL].roundToInt()}", vx, vy + 22 * d, 12 * d, 0xFFFFC870.toInt(), true)
        }
        // ---- sohbet satırları
        synchronized(chatLines) {
            var y = sh - stickR * 3.4f
            for ((line, life) in chatLines.reversed()) {
                drawText(c, line, 16 * d, y, 12.5f * d, alphaC(0xFFEEF2F0.toInt(), min(1f, life)), tr = false)
                y -= 17 * d
            }
        }
        // ---- afiş: üst ortadaki bağlamsal panelin (boss, üs kartı, etkinlik) altında
        val boss = hud[Native.BOSS_HP] >= 0 && hud[Native.BOSS_MAX] > 0
        val base = baseNear?.has("id") == true
        HudLayout.topBusy = boss || base
        slotBottom = when {
            base -> 58 * d + (if (baseNear?.optDouble("cap", 0.0) ?: 0.0 > 0.0) 82 else 62) * d
            boss -> 84 * d
            HudLayout.eventShown -> 100 * d
            else -> 50 * d
        }
        if (bannerT > 0) {
            val k = (bannerT / BANNER_DUR).coerceIn(0f, 1f)
            val a = if (k > 0.85f) (1f - k) / 0.15f else if (k < 0.2f) k / 0.2f else 1f
            val y = max(sh * 0.26f, slotBottom + 46 * d)
            g3[0] = 0; g3[1] = alphaC(0xCC0A0E16.toInt(), a); g3[2] = 0
            fill.alpha = 255; fill.gradient = linear(sw * 0.2f, 0f, sw * 0.8f, 0f, g3, null)
            c.drawRect(0f, y - 44 * d, sw.toFloat(), y + 26 * d, fill); fill.gradient = null
            // uzun bölge adı soldaki kısayolların üstüne taşmasın
            text.typeface = fontDisplay; text.textSize = 30 * d
            val fit = min(1f, sw * 0.32f / text.measureText(I18n.t(banner)).coerceAtLeast(1f))
            drawText(c, banner, sw / 2f, y, 30 * d * fit * (if (k > 0.85f) 1f + (k - 0.85f) else 1f), alphaC(bannerColor, a), true, fontDisplay)
            drawText(c, bannerSub, sw / 2f, y + 19 * d, 14 * d, alphaC(0xFFEEF2F0.toInt(), a), true)
        }
    }

    private fun hudBar(c: Painter, x: Float, y: Float, w: Float, h: Float, v: Float, color: Int, label: String?, over: Float) {
        val d = density
        rect.set(x - 2 * d, y - 2 * d, x + w + 2 * d, y + h + 2 * d)
        fill.color = 0xD0101418.toInt(); c.drawRoundRect(rect, h, h, fill)
        rect.set(x, y, x + w * v.coerceIn(0f, 1f), y + h)
        fill.gradient = linear(0f, y, 0f, y + h, lighten(color, 1.4f), color)
        c.drawRoundRect(rect, h / 2, h / 2, fill); fill.gradient = null
        fill.color = 0x30FFFFFF; c.drawRoundRect(x, y, x + w * v.coerceIn(0f, 1f), y + h * 0.45f, h / 2, h / 2, fill)
        if (over > 0) {
            rect.set(x, y, x + w * over.coerceIn(0f, 1f), y + h)
            fill.color = 0x9070C8FF.toInt(); c.drawRoundRect(rect, h / 2, h / 2, fill)
        }
        if (label != null) drawText(c, label, x + w / 2, y + h * 0.8f, h * 0.85f, Color.WHITE, true)
    }

    /** Mini harita: dünya görüntüsünden (binalar, ağaçlar) oyuncu çevresi + canlı noktalar. Dokununca tam harita. */
    private var radarCx = 0f; private var radarCy = 0f; private var radarR = 0f
    private val mapSrcF = RectF()
    private fun drawRadar(c: Painter, cx: Float, cy: Float, r: Float) {
        val d = density
        radarCx = cx; radarCy = cy; radarR = r
        val rm = RegionMap.snap?.takeIf { it.area == groundArea }
        // küçük yerde (üs) görüş de küçülür, dışarısı hiç görünmez
        val range = if (rm == null) 1500f else min(1500f, min(rm.bmp.width, rm.bmp.height) * rm.step / 2)
        // görüş bölgenin dışına taşmaz: kenara yaklaşınca harita durur, oyuncunun oku kenara doğru ilerler
        val meX = hud[Native.PX]; val meY = hud[Native.PY]
        val home = if (rm == null) areas.getOrNull(groundArea)?.rects else null
        val px = rm?.keepX(meX, range) ?: home?.let { RegionMap.keep(meX, it.minOf { v -> v[0] }, it.maxOf { v -> v[2] }, range) } ?: meX
        val py = rm?.keepY(meY, range) ?: home?.let { RegionMap.keep(meY, it.minOf { v -> v[1] }, it.maxOf { v -> v[3] }, range) } ?: meY
        val bmp = com.zenvex.online.ui.WorldMapImage.bitmap()
        // bölge dışı bulut denizi: oyundaki sınırla aynı doku, aynı yavaşlıkta süzülür
        val deep = hud[Native.DEEP] >= 1f
        val tile = if (deep) null else cloudTile
        if (tile == null) { fill.color = if (deep) 0xFF050706.toInt() else 0xFFA8ACC8.toInt(); c.drawCircle(cx, cy, r, fill) }
        else {
            val k = tile.width / 360f; val ox = ((px - time * 7f) % 360f + 360f) % 360f; val oy = ((py - time * 2.5f) % 360f + 360f) % 360f
            mapSrcF.set(ox * 0.1f * k, oy * 0.1f * k, (ox * 0.1f + 320f) * k, (oy * 0.1f + 320f) * k)
            c.drawPicture(tile, mapSrcF, cx - r, cy - r, cx + r, cy + r, r)
        }
        if (rm != null) {
            // V15: bölgenin gerçek küçültülmüş görüntüsü
            mapSrcF.set(rm.u(px - range), rm.v(py - range), rm.u(px + range), rm.v(py + range))
            c.drawPicture(rm.bmp, mapSrcF, cx - r, cy - r, cx + r, cy + r, r)
        } else if (bmp != null && !deep) {
            val k = bmp.width / mapPx
            val sr = range * k
            mapSrcF.set(px * k - sr, py * k - sr, px * k + sr, py * k + sr)
            c.drawPicture(bmp, mapSrcF, cx - r, cy - r, cx + r, cy + r, r)
        }
        // kenar karartması
        g3[0] = 0; g3[1] = 0; g3[2] = 0x90000000.toInt()
        fill.alpha = 255; fill.gradient = radial(cx, cy, r, g3, floatArrayOf(0f, 0.7f, 1f))
        c.drawCircle(cx, cy, r, fill); fill.gradient = null
        for (i in 0 until radarN) {
            val x = radarBuf[i * 3]; val y = radarBuf[i * 3 + 1]; val t = radarBuf[i * 3 + 2].toInt()
            var dx = (x - px) / range; var dy = (y - py) / range
            val l = hypot(dx, dy)
            if (l > 1f) { if (t == 0) continue; dx /= l; dy /= l }
            if (t == 7 && l > 1f) continue
            val col = when (t) { 0 -> 0xFFFF3A30.toInt(); 1 -> 0xFFFF1010.toInt(); 2 -> 0xFF60D0FF.toInt(); 3 -> 0xFFFFD34A.toInt(); 5 -> 0xFFFF9A2A.toInt(); 6 -> 0xFFC8B878.toInt(); 7 -> 0xFFFF7A50.toInt(); 8 -> 0xFF5AE08A.toInt(); 9 -> 0xFFB0E0FF.toInt(); else -> 0xFF7FFFE0.toInt() }
            val sx = cx + dx * r * 0.96f; val sy = cy + dy * r * 0.96f
            if (t == 9) {
                // önemli yer: elmas
                path.reset(); path.moveTo(sx, sy - 5.5f * d); path.lineTo(sx + 4.5f * d, sy); path.lineTo(sx, sy + 5.5f * d); path.lineTo(sx - 4.5f * d, sy); path.close()
                fill.color = 0xFF15140F.toInt(); c.drawPath(path, fill)
                stroke.color = col; stroke.strokeWidth = 1.6f * d; c.drawPath(path, stroke)
                continue
            }
            if (t == 6) {
                fill.color = 0xFF000000.toInt(); c.drawRect(sx - 5 * d, sy - 5 * d, sx + 5 * d, sy + 5 * d, fill)
                fill.color = col; c.drawRect(sx - 4 * d, sy - 4 * d, sx + 4 * d, sy + 4 * d, fill)
                continue
            }
            val rad = (if (t == 1) 4.5f else if (t == 0 || t == 7) 2.6f else 3.4f) * d
            fill.color = 0xFF000000.toInt(); c.drawCircle(sx, sy, rad + 1 * d, fill)
            fill.color = col; c.drawCircle(sx, sy, rad, fill)
            if (t == 5) drawText(c, "!", sx, sy - 5 * d, 12 * d, 0xFFFF9A2A.toInt(), true, fontBold)
        }
        // oyuncu oku (bakış yönü)
        val ax = cx + (meX - px) / range * r * 0.96f; val ay = cy + (meY - py) / range * r * 0.96f
        c.save(); c.translate(ax - cx, ay - cy); c.rotate(dirAngle(meX, meY), cx, cy)
        path.reset()
        path.moveTo(cx, cy - 7 * d); path.lineTo(cx + 5 * d, cy + 5 * d); path.lineTo(cx, cy + 2.5f * d); path.lineTo(cx - 5 * d, cy + 5 * d); path.close()
        fill.color = Color.WHITE; c.drawPath(path, fill)
        stroke.color = 0xFF15140F.toInt(); stroke.strokeWidth = 1.2f * d; c.drawPath(path, stroke)
        c.restore()
        // piksel çerçeve
        stroke.color = 0xFF15140F.toInt(); stroke.strokeWidth = 4 * d; c.drawCircle(cx, cy, r, stroke)
        stroke.color = 0xFFB89A5A.toInt(); stroke.strokeWidth = 2 * d; c.drawCircle(cx, cy, r - 1 * d, stroke)
        // kuzey işareti
        drawText(c, "K", cx, cy - r + 11 * d, 10 * d, 0xFFFFE6A0.toInt(), true, fontBold)
    }

    private var lastPx = 0f; private var lastPy = 0f; private var faceAng = 0f
    /** Oyuncunun hareket yönünden ok açısı (derece, yukarı = 0) */
    private fun dirAngle(x: Float, y: Float): Float {
        val dx = x - lastPx; val dy = y - lastPy
        if (dx * dx + dy * dy > 4f) faceAng = Math.toDegrees(atan2(dx.toDouble(), -dy.toDouble())).toFloat()
        lastPx = x; lastPy = y
        return faceAng
    }

    // ------------------------------------------------------------------ öğretici
    // Doğal yönlendirme: hedefte yerde nabız gibi atan yumuşak halka + üstünde küçük zıplayan işaret, ekran dışındaysa
    // kenarda küçük yön göstergesi; rehber Nova yapılacak işi kısa bir konuşma balonuyla söyler ve balon kendiliğinden söner.
    // Adımlar gerçek eylemi bekler (yürüdün mü, saldırdın mı, sayaç ilerledi mi).
    @Volatile private var guideN = 0
    @Volatile private var guideGoal = 0
    @Volatile private var guideReady = false
    @Volatile private var guideOffer = false
    @Volatile private var guideGiver = 0
    private var tutMoved = false
    private var tutAttacked = false
    private var tutKey = ""
    private var tutT = 0f
    private var tutLast = 0f
    private val tutOval = RectF()

    /** Yerde iki dalga halinde genişleyip sönen halka (izometrik elips) */
    private fun groundRing(c: Painter, x: Float, y: Float, rad: Float, color: Int) {
        for (k in 0..1) {
            val ph = (time * 0.8f + k * 0.5f) % 1f
            val rr = rad * (0.5f + 0.7f * ph)
            stroke.color = alphaC(color, 0.6f * (1f - ph)); stroke.strokeWidth = 2f * density
            tutOval.set(x - rr, y - rr * 0.42f, x + rr, y + rr * 0.42f); c.drawOval(tutOval, stroke)
        }
        fill.color = alphaC(color, 0.10f + 0.05f * sin(time * 3f))
        tutOval.set(x - rad * 0.5f, y - rad * 0.21f, x + rad * 0.5f, y + rad * 0.21f); c.drawOval(tutOval, fill)
    }

    /** Küçük ok başı: ucu (x, y), [ang] yönünü gösterir */
    private fun chevron(c: Painter, x: Float, y: Float, ang: Float, size: Float, color: Int, a: Float) {
        c.save(); c.rotate(Math.toDegrees(ang.toDouble()).toFloat(), x, y)
        path.reset()
        path.moveTo(x, y); path.lineTo(x - size, y - size * 0.75f); path.lineTo(x - size * 0.55f, y); path.lineTo(x - size, y + size * 0.75f); path.close()
        fill.color = alphaC(color, a); c.drawPath(path, fill)
        stroke.color = alphaC(0xFF15140F.toInt(), a * 0.7f); stroke.strokeWidth = 1.4f * density; c.drawPath(path, stroke)
        c.restore()
    }

    /** Yuvarlak köşeli yarı saydam küçük etiket */
    private fun pill(c: Painter, s: String, x: Float, y: Float, color: Int, a: Float = 1f) {
        val d = density
        val w = text.apply { typeface = fontBold; textSize = 12 * d }.measureText(s) + 16 * d
        fill.color = alphaC(0xB0101010.toInt(), a); tutOval.set(x - w / 2, y - 10 * d, x + w / 2, y + 9 * d)
        c.drawRoundRect(tutOval, 9 * d, 9 * d, fill)
        drawText(c, s, x, y + 4 * d, 12 * d, alphaC(color, a), true, fontBold)
    }

    /** Ekrandaki bir tuşun çevresinde sönerek genişleyen ince halka */
    private fun hintRing(c: Painter, x: Float, y: Float, r: Float) {
        for (k in 0..1) {
            val ph = (time * 1.1f + k * 0.5f) % 1f
            stroke.color = alphaC(0xFFFFE6A0.toInt(), 0.55f * (1f - ph)); stroke.strokeWidth = 2.5f * density
            c.drawCircle(x, y, r * (1f + 0.3f * ph), stroke)
        }
        // işaret eden el: parmak ucu halkanın merkezine, hafifçe dokunur gibi iner kalkar
        com.zenvex.online.ui.UiArt.bitmap(context, "tut_hand")?.let { b ->
            val h = 46 * density; val w = h * b.width / b.height
            val bob = (0.5f + 0.5f * sin(time * 5f)) * 8 * density
            tutOval.set(x - w * 0.32f, y + bob, x - w * 0.32f + w, y + bob + h)
            c.drawBitmap(b, null, tutOval, pixelPaint)
        }
    }

    /**
     * Öğretici: adımın yapılacak işini ve konumunu HudLayout'a yazar (balonu Compose çizer: GuideBubble — üst
     * ortada, bölge adı ve bağlamsal panelin altında, 9 sn sonra söner; duyuru afişi varken bekler ve süresi işlemez), dünya
     * işaretlerini (denetim halkası, hedef halkası, ekran dışı yön oku) burada çizer.
     */
    private fun drawTutorial(c: Painter) {
        if (hud[Native.DEAD] > 0.5f) { HudLayout.tutMsg = ""; return }
        val d = density
        val dt = (time - tutLast).coerceIn(0f, 0.1f); tutLast = time
        if (moveStick.active && kotlin.math.hypot(moveStick.vx, moveStick.vy) > 0.3f) tutMoved = true
        if (atkStick.active) tutAttacked = true
        // rehber adımı → yapılacak iş (kısa, doğal cümle) ve gösterilecek kontrol
        val prog = if (guideGoal > 1) " ($guideN/$guideGoal)" else ""
        var ringAt: Triple<Float, Float, Float>? = null
        val msg: String? = when {
            // Nova'nın adımları kendiliğinden teslim edilir; yalnız Komutan Diana'nın adımlarında dönmek gerekir
            guideReady -> "Görev tamam! Komutan Diana'ya dön, ödülün hazır."
            guideStep == "g1" && !tutMoved -> { ringAt = Triple(moveStick.homeX, moveStick.homeY, moveStick.r); "Sol tarafta parmağını kaydırarak yürü. Sonuna kadar itersen koşarsın; koşmak seni yormaz." }
            guideStep == "g1" && !tutAttacked -> { ringAt = Triple(atkStick.homeX, atkStick.homeY, atkStick.r); "Sağdaki çemberi zombiye doğru çevir; o yöne vurursun." }
            guideStep == "g1" -> "Kamptan çık ve 3 zombi indir$prog. Ateş düğmesini basılı tutup bırakırsan ağır vurursun."
            guideStep == "g2" -> { if (btnAbility.visible) ringAt = Triple(btnAbility.r.centerX(), btnAbility.r.centerY(), btnAbility.r.width() / 2); "Takla tuşuna bas: baktığın yöne yuvarlanırsın ve o an hasar almazsın$prog." }
            guideStep == "g3" -> "Yerde parlayan eşyaların üstünden geç, kendiliğinden çantana girer$prog."
            guideStep == "g4" -> "Alttaki parlayan çanta tuşuna dokun, üstteki Üret düğmesine bas ve Şifa sekmesinden Bandaj'ı üret. Parlayan yerler sana yol gösterir."
            guideStep == "g4b" -> "Çanta → Üret → Silah Ve Alet sekmesi → Taş Balta → Üret. Parlayan düğmeleri izle; malzemeyi ben verdim."
            guideStep == "g4c" -> "Çantayı aç, parlayan Taş Balta'ya dokun ve Kuşan'a bas: balta ekipman bölümündeki Silah yuvasına oturur."
            guideStep == "g4a" -> "Bir ağaca yürü ve vurmaya devam et: 500 canı var, balta her vuruşta 50 götürür."
            guideStep == "g4d" -> "Çanta → Üret → Silah Ve Alet sekmesi → Taş Kazma → Üret. Parlayan düğmeleri izle."
            guideStep == "g4e" -> "Çantadan Taş Kazma'yı kuşan, sonra bir kayaya yürüyüp vurmaya devam et: kaya 500 can taşır, kazma her vuruşta 50 götürür."
            guideStep == "g4f" -> "Çanta → Üret → Silah Ve Alet sekmesi → Sopa → Üret. Malzemeyi ben verdim."
            guideStep == "g4g" -> "Çantayı aç, parlayan Sopa’ya dokun ve Kuşan’a bas. Sopa Silah yuvasına oturur; sağ joystick artık onunla vurur."
            guideStep == "g4h" -> "Çantayı aç; kask ve ceketi sırayla seçip Kuşan'a bas. Zırh, ekipman bölümündeki Kask ve Ceket yuvalarına oturur."
            guideStep == "g5" -> "Çantayı aç, parlayan eşyaya basılı tut ve soldaki ceplerden birine sürükle. Cepteki eşya oyunda tek dokunuşla kullanılır."
            guideStep == "g5b" -> "Bandajı cebine koy (çanta → bandaj → Cebe Koy), çantayı kapat ve ekranın altında parlayan cebe dokun."
            guideStep == "g6" -> "Gezgin Tüccar Marco'nun kamyonetini bul (haritada işaretli) ve onunla konuş."
            guideStep == "g6s" -> "Marco'yla konuş, Satış sekmesini aç, parlayan eşyaya dokun ve Sat'a bas."
            guideStep == "g6b" -> "Ateşin doğusundaki mor cüppeli Büyücü Aldric'le konuş."
            guideStep == "g6c" -> "Aldric'le konuş, listeden Kişisel Üssüm'ü seç ve ışınlan. Sonra üssündeki Aldric'ten Başlangıç Ormanı'na dön."
            guideStep == "g6d" -> { if (radarR > 0) ringAt = Triple(radarCx, radarCy, radarR); "Sağ üstteki yuvarlak mini haritaya dokun: büyük harita açılır, iki parmakla yakınlaştırırsın." }
            guideStep == "g6e" -> "Sol üstteki parlayan mor Yetenekler tuşuna dokun: ağaç açılır, düğümleri elmasla açarsın."
            guideStep == "g6f" -> "Sağ üstteki parlayan zarf tuşuna dokun: ödüller ve duyurular postana gelir."
            guideStep == "g9" && guideN == 0 -> "Askerleri indir, sonra ortadaki bayrak halkasında 10 saniye dur."
            guideStep == "g7" -> "5. seviyeye ulaş: Yaşlı Silas'ın görevlerini yap, ormanda avlan."
            guideStep == "g7b" -> "Alttaki Genel Sohbet çubuğuna dokun, bir selam yaz ve gönder."
            else -> null
        }
        val key = "$guideStep|$tutMoved|$tutAttacked|$guideReady|$guideOffer|$guideN"
        // afiş üst ortadayken balon bekler (süresi de işlemez): aynı yerde iki yazı üst üste binmez
        if (key != tutKey) { tutKey = key; tutT = 0f } else if (bannerT <= 0f) tutT += dt
        ringAt?.let { (x, y, r) -> hintRing(c, x, y, r) }
        // V19: balon Compose katmanında, her şeyin (kontrol rehberi dahil) üstünde çizilir (ui/GuideBubble); burada yalnız yayınlanır
        val show = msg != null && bannerT <= 0f
        HudLayout.tutMsg = if (show) msg else ""
        HudLayout.tutAlpha = if (show) (tutT / 0.35f).coerceIn(0f, 1f) else 0f // V21: rehber yazısı görev bitene dek sol üstte kalır (eskiden 9 sn sonra sönerdi)
        HudLayout.tutTop = (slotBottom + 6 * density) / sh.coerceAtLeast(1)
        HudLayout.tutDiana = guideStep == "g8" || guideStep == "g9" || (guideOffer && guideGiver == 8)
        // görev hedefi: ekrandaysa yerde halka + küçük işaret, ekran dışındaysa kenarda yön göstergesi
        if (hud[Native.DEEP] > 0f) return // yer altında yüzeydeki görevin yönü gösterilmez
        val tgt = questTargets.firstOrNull { it.guide } ?: questTargets.firstOrNull() ?: return
        val px = hud[Native.PX]; val py = hud[Native.PY]
        val gx = wx(tgt.x); val gy = wy(tgt.y)
        val m = 56 * d
        val dist = (kotlin.math.hypot(tgt.x - px, tgt.y - py) / 62.5f).toInt()
        val gold = 0xFFFFD34A.toInt()
        // göstergeler HUD köşelerine (portre, harita, joystickler) binmesin: güvenli iç dikdörtgen
        val sl = 150 * d; val sr = sw - 180 * d; val st = 118 * d; val sb = sh - 120 * d
        if (gx in m..(sw - m) && gy in m..(sh - m)) {
            groundRing(c, gx, gy, 46f * scale, gold)
            // hedef oyuncunun dibindeyken (12 m) yazı yok: oyuncu adıyla çakışmasın, yerdeki halka yeter
            if (dist > 12) {
                val top = gy - 130 * scale - (4 + sin(time * 4f) * 4) * d
                // hedefin üstü HUD'a denk geliyorsa yazı ve ok gösterilmez (yerdeki halka yeter)
                if (top - 22 * d > st && gx in sl..sr) {
                    chevron(c, gx, top, (PI / 2).toFloat(), 10 * d, gold, 0.95f)
                    pill(c, "${tgt.label} · $dist m", gx, top - 22 * d, 0xFFFFF0C0.toInt(), 0.9f)
                }
            }
        } else {
            // ekran dışındaki hedef: oyuncunun çevresinde dönen küçük ok ve mesafe (ad yalnız yakınken)
            val pxs = wx(px); val pys = wy(py) - 40 * scale
            val ang = atan2(gy - pys, gx - pxs)
            val rr = 92 * d
            val ex = pxs + kotlin.math.cos(ang) * rr; val ey = pys + kotlin.math.sin(ang) * rr
            val a = 0.65f + 0.35f * sin(time * 4f)
            chevron(c, ex, ey, ang, 11 * d, gold, a)
            val label = if (dist <= 60) "${tgt.label} · $dist m" else "$dist m"
            // yazı okun dış yanında durur: oyuncunun adıyla üst üste binmez
            val half = text.apply { typeface = fontBold; textSize = 12 * d }.measureText(I18n.t(label)) / 2 + 8 * d
            pill(c, label, ex + kotlin.math.cos(ang) * (half + 10 * d), ey + kotlin.math.sin(ang) * 20 * d, 0xFFFFF0C0.toInt(), 0.75f)
        }
    }


    // ------------------------------------------------------------------ kontrol rehberi (ilk giriş; çizimi Compose'ta)
    /** Rehber istenen durumda mı: ilk girişte (1-2. seviye, ilk öğretici adımı) ya da Ayarlar'dan yeniden gösterme */
    private fun controlsGuideWanted() = hud[Native.DEAD] < 0.5f &&
        (HudLayout.guideReplay || (Settings.current.controlsGuide && hud[Native.LEVEL] < 3f && guideStep == "g1"))

    /** Compose rehberinin işaretleyeceği denetimlerin konumu (GameView yüzey pikseli); yüzey boyutu ölçek için */
    private fun publishGuideTargets() {
        HudLayout.guideWanted = controlsGuideWanted()
        if (!HudLayout.guideWanted) return
        val mv = if (Settings.current.leftHanded) atkStick else moveStick
        val at = if (Settings.current.leftHanded) moveStick else atkStick
        HudLayout.guideSurface = floatArrayOf(sw.toFloat(), sh.toFloat())
        HudLayout.guideTargets = floatArrayOf(
            mv.homeX, mv.homeY, mv.r, at.homeX, at.homeY, at.r,
            btnAbility.r.centerX(), btnAbility.r.centerY(), btnAbility.r.width() / 2,
            radarCx, radarCy, radarR,
        )
    }

    // ------------------------------------------------------------------ açılış gecesi
    private var openAct = 0
    private var openT = 0f
    /** Yalnız öğrenilen kadar gösterge: önce yürüme çubuğu, dövüşte saldırı, alevde yuvarlanma. Ne yapılacağı denetimin üstünde kısa bir satırla yazar */
    private fun drawOpening(c: Painter) {
        HudLayout.tutMsg = ""; HudLayout.guideWanted = false
        val act = hud[Native.OPENING].toInt() - 1
        if (act != openAct) { openAct = act; openT = 0f } else openT += frameDt
        hurtVeil(c)
        if (act >= 8) return
        for (b in buttons) b.visible = false
        btnAbility.visible = act in 3..6
        val s = Settings.current; val op = s.joystickOpacity
        if (s !== placed) layoutControls(sw, sh)
        drawStick(c, moveStick, op)
        if (act in 2..6) drawStick(c, atkStick, op)
        val cd = hud[Native.ABILITY_CD]
        if (btnAbility.visible) roundBtn(c, btnAbility, "roll", if (cd > 0.05f) "${ceil(cd).toInt()}" else null, cd > 0.05f)
        val moving = hypot(moveStick.vx, moveStick.vy) > 0.3f
        // gidilecek yön: ayağın önünde sırayla parlayan üç ok
        val tx = hud[Native.GOAL_X]; val ty = hud[Native.GOAL_Y]
        val gx = tx - hud[Native.PX]; val gy = ty - hud[Native.PY]; val far = hypot(gx, gy)
        if (tx > 0f && far > if (act == 5) 100f else 210f) for (i in 0..2) {
            val at = 96f + i * 44f; val a = 0.45f + 0.55f * max(0f, sin(time * 5f - i * 0.9f))
            chevron(c, wx(hud[Native.PX] + gx / far * at), wy(hud[Native.PY] + gy / far * at * 0.86f), atan2(gy, gx), 32f * scale, if (act == 2 || act == 4) 0xFFFF8A5A.toInt() else 0xFFFFD36A.toInt(), a)
        }
        val b = btnAbility.r
        when {
            act == 1 && !moving -> openHint(c, moveStick.homeX, moveStick.homeY, moveStick.r, "Parmağını sürükle, koş")
            act == 2 && !atkStick.active -> openHint(c, atkStick.homeX, atkStick.homeY, atkStick.r, "Zombiye doğru çevir, vur")
            act == 3 -> openHint(c, b.centerX(), b.centerY(), b.width() / 2, "Alevin içinden yuvarlan")
            act == 5 && far > 150f -> {}
            act == 5 && charge < 1f -> openHint(c, atkStick.homeX, atkStick.homeY, atkStick.r, "Basılı tut, dolunca bırak")
            act == 5 -> openHint(c, atkStick.homeX, atkStick.homeY, atkStick.r, "Şimdi bırak!")
            act == 7 && !moving -> openHint(c, moveStick.homeX, moveStick.homeY, moveStick.r, "Işığa doğru yürü")
        }
    }

    /** Stüdyo kartındaki közler gece kurulana dek yükselmeyi sürdürür: arada boş, donmuş bir ekran kalmaz */
    private fun embers(c: Painter) {
        if (Settings.current.reduceMotion) return
        for (i in 0 until 34) {
            val seed = (i * 0.6180339f) % 1f; val life = 3.2f + seed * 2.4f
            val k = ((time + 6f + i * 0.41f) % life) / life
            val x = sw * ((i * 0.7548776f) % 1f) + sin(time * 1.4f + i) * 14f * density; val y = sh * (1.04f - k * (0.55f + seed * 0.4f))
            fill.color = alphaC(0xFFFFB060.toInt(), 0.85f * (1f - k) * min(1f, k * 6f))
            c.drawCircle(x, y, (1f + 1.1f * seed) * density, fill)
        }
    }

    private fun openHint(c: Painter, x: Float, y: Float, r: Float, s: String) {
        if (openT < 0.5f) return
        hintRing(c, x, y, r)
        val w = text.apply { typeface = fontBold; textSize = 14 * density }.measureText(I18n.t(s)) / 2 + 12 * density
        val a = ((openT - 0.5f) * 3f).coerceIn(0f, 1f)
        drawText(c, s, x.coerceIn(w, sw - w), y - r * 1.35f - 6 * density, 14 * density, alphaC(0xFFFFE9B8.toInt(), a), true)
    }

    // ------------------------------------------------------------------ kontroller
    private fun drawStick(c: Painter, st: Stick, op: Float) {
        val isAtk = st === atkStick
        fill.alpha = 255; fill.gradient = radial(st.cx, st.cy, st.r, alphaC(0xFF000000.toInt(), 0.1f * op), alphaC(0xFF000000.toInt(), 0.35f * op))
        c.drawCircle(st.cx, st.cy, st.r, fill); fill.gradient = null
        stroke.color = alphaC(if (isAtk) 0xFFFF7A5A.toInt() else 0xFFFFFFFF.toInt(), 0.55f * op); stroke.strokeWidth = 2.5f * density
        c.drawCircle(st.cx, st.cy, st.r, stroke)
        val kr = st.r * 0.45f
        fill.gradient = radial(st.x - kr * 0.3f, st.y - kr * 0.3f, kr * 1.4f,
            alphaC(if (isAtk) 0xFFFF9A7A.toInt() else 0xFFF4F6F8.toInt(), 0.95f * op), alphaC(if (isAtk) 0xFFB03A28.toInt() else 0xFF8A96A4.toInt(), 0.9f * op))
        c.drawCircle(st.x, st.y, kr, fill); fill.gradient = null
        if (isAtk) {
            plate(c, "round_attack", st.x, st.y, kr * 1.15f, (255 * op.coerceAtLeast(0.6f)).toInt())
            sign(c, "attack", st.x, st.y, kr * 0.62f, (255 * op.coerceAtLeast(0.6f)).toInt())
        }
        if (isAtk && st.active) {
            // nişan çizgisi
            val l = hypot(st.vx, st.vy)
            if (l > 0.1f) {
                val px = wx(hud[Native.PX]); val py = wy(hud[Native.PY] - 60)
                stroke.color = 0x60FFFFFF; stroke.strokeWidth = 2 * density
                stroke.dash = floatArrayOf(10 * density, 8 * density); stroke.dashShift = time * 40
                c.drawLine(px, py, px + st.vx / l * 160 * density, py + st.vy / l * 160 * density, stroke)
                stroke.dash = null
            }
        }
    }

    private fun drawControls(c: Painter) {
        val s = Settings.current
        if (s !== placed) layoutControls(sw, sh)
        drawStick(c, moveStick, s.joystickOpacity)
        if (!inVehicleNow()) drawStick(c, atkStick, s.joystickOpacity) // araçta saldırı yok
        // hızlı tuşlar
        btnVehicle.visible = hud[Native.NEAR_VEHICLE] > 0 || hud[Native.IN_VEHICLE] > 0
        btnInteract.visible = !inVehicleNow() && (hud[Native.NEAR_MERCHANT] > 0 || nearNpc >= 5 || nearChest >= 0 || hud[Native.DEEP] == 0.5f)
        nearCache = Online.nearest(220f)
        val nr = nearCache
        btnTrade.visible = nr != null && nr.dist < 170f && hud[Native.IN_VEHICLE] < 0.5f && rideUid == null
        btnRide.visible = rideUid != null || (nr != null && nr.vehicle >= 2 && hud[Native.IN_VEHICLE] < 0.5f)
        btnReload.visible = hud[Native.AMMO] >= 0 && !angler.active
        btnFish.visible = angler.active || angler.possible && !btnVehicle.visible
        val cd = hud[Native.ABILITY_CD]
        abilityCdMax = max(hud[Native.ROLL_TIME], 0.1f)
        // silah değiştirme tuşu yok (silah çantadan kuşanılır); araçtayken takla ve saldırı kullanılamaz → gizli
        btnWeapon.visible = false
        btnAbility.visible = !inVehicleNow() && !angler.active
        if (angler.active) { btnInteract.visible = false; btnTrade.visible = false; btnRide.visible = false; btnVehicle.visible = false }
        if (btnFish.visible) roundBtn(c, btnFish, "fish", if (angler.active) "Topla" else "Balık Tut", false)
        if (btnAbility.visible) roundBtn(c, btnAbility, "roll", if (cd > 0.05f) "${ceil(cd).toInt()}" else null, cd > 0.05f)
        if (btnReload.visible) drawReloadBtn(c)
        if (btnVehicle.visible) roundBtn(c, btnVehicle, if (hud[Native.IN_VEHICLE] > 0) "exit" else "car", if (hud[Native.IN_VEHICLE] > 0) "Araçtan İn" else "Araca Bin", false)
        if (btnTrade.visible) roundBtn(c, btnTrade, "trade", null, false)
        if (btnRide.visible) roundBtn(c, btnRide, if (rideUid != null) "exit" else "car", if (rideUid != null) "İn" else "Yolcu Ol", false)
        if (btnInteract.visible) {
            if (nearNpc >= 5 || hud[Native.NEAR_MERCHANT] > 0) roundBtn(c, btnInteract, "chat", "Konuş", false)
            else if (nearChest >= 0) roundBtn(c, btnInteract, "bag", "Sandık", false)
            else roundBtn(c, btnInteract, "root", "Köke İn", false)
        }
    }

    /**
     * Şarjör tuşu: şarjör + dönen ok simgesi, altında şarjördeki mermi; şarjör boşken kırmızı nabız halkası,
     * değiştirilirken simgenin çevresinde dönen yay.
     */
    private fun drawReloadBtn(c: Painter) {
        val b = btnReload
        val d = density
        val cx = b.r.centerX(); val cy = b.r.centerY(); val r = b.r.width() / 2 * (if (b.pressed >= 0) 0.92f else 1f)
        val reloading = hud[Native.RELOADING] > 0
        val mag = hud[Native.MAG].toInt(); val empty = mag <= 0 && !reloading
        fill.color = 0x59000000; c.drawCircle(cx, cy + 2 * d, r, fill)
        fill.gradient = radial(cx - r * 0.3f, cy - r * 0.4f, r * 1.5f, alphaC(0xFF4A5A6A.toInt(), 0.92f), alphaC(0xFF141A22.toInt(), 0.92f))
        c.drawCircle(cx, cy, r, fill); fill.gradient = null
        stroke.color = if (empty) 0xFFFF5A4A.toInt() else 0xFF8A949E.toInt(); stroke.strokeWidth = 3f * d
        c.drawCircle(cx, cy, r, stroke)
        if (empty) {
            val ph = (time * 1.6f) % 1f
            stroke.color = alphaC(0xFFFF5A4A.toInt(), 0.7f * (1f - ph)); stroke.strokeWidth = 2.5f * d
            c.drawCircle(cx, cy, r * (1f + 0.35f * ph), stroke)
        }
        // şarjör: ortada, hafif kavisli gövde, üstte pirinç mermi ucu
        val s = r * 0.62f
        c.save(); c.rotate(12f, cx, cy)
        fill.color = alphaC(0xFFE8ECEF.toInt(), if (reloading) 0.6f else 1f)
        rect.set(cx - s * 0.30f, cy - s * 0.42f, cx + s * 0.30f, cy + s * 0.62f); c.drawRoundRect(rect, s * 0.12f, s * 0.12f, fill)
        fill.color = 0xFF27303A.toInt()
        for (k in 0..2) { val ly = cy - s * 0.12f + k * s * 0.24f; c.drawRect(cx - s * 0.18f, ly, cx + s * 0.18f, ly + s * 0.07f, fill) }
        fill.color = alphaC(0xFFFFC860.toInt(), if (reloading) 0.6f else 1f)
        rect.set(cx - s * 0.13f, cy - s * 0.68f, cx + s * 0.13f, cy - s * 0.38f); c.drawRoundRect(rect, s * 0.13f, s * 0.13f, fill)
        c.restore()
        // şarjörü saran dönüş oku: değiştirilirken döner
        val ar = r * 0.74f
        c.save(); if (reloading) c.rotate(time * 360f, cx, cy)
        stroke.color = 0xFF7AF4FF.toInt(); stroke.strokeWidth = r * 0.11f
        rect.set(cx - ar, cy - ar, cx + ar, cy + ar); c.drawArc(rect, -60f, 290f, false, stroke)
        val ea = Math.toRadians(-60.0)
        val ex = cx + cos(ea).toFloat() * ar; val ey = cy + sin(ea).toFloat() * ar
        val tx = -sin(ea).toFloat(); val ty = cos(ea).toFloat()   // yay yönünde teğet
        val nx = cos(ea).toFloat(); val ny = sin(ea).toFloat()
        val hs = r * 0.24f
        path.reset()
        path.moveTo(ex + tx * hs, ey + ty * hs)
        path.lineTo(ex - tx * hs * 0.4f + nx * hs * 0.8f, ey - ty * hs * 0.4f + ny * hs * 0.8f)
        path.lineTo(ex - tx * hs * 0.4f - nx * hs * 0.8f, ey - ty * hs * 0.4f - ny * hs * 0.8f); path.close()
        fill.color = 0xFF7AF4FF.toInt(); c.drawPath(path, fill)
        c.restore()
        // şarjördeki mermi (tuşun altında, okunur boy)
        drawText(c, if (reloading) "…" else mag.toString(), cx, cy + r + 14 * d, 13 * d, if (empty) 0xFFFF7A6A.toInt() else 0xFFF2EEE4.toInt(), true, fontBold)
    }

    /** Arayüz simgesi, ortası (cx, cy), yarı boyu [half] */
    private fun sign(c: Painter, icon: String, cx: Float, cy: Float, half: Float, alpha: Int) {
        artPaint.alpha = alpha; artPaint.filter = -1
        artRect.set(cx - half, cy - half, cx + half, cy + half)
        c.drawBitmap(com.zenvex.online.ui.UiArt.icon(context, icon), null, artRect, artPaint)
    }
    /** Yuvarlak düğmenin metal tabanı (Interface/Round_*) */
    private fun plate(c: Painter, name: String, cx: Float, cy: Float, r: Float, alpha: Int) {
        artPaint.alpha = alpha; artPaint.filter = -1
        artRect.set(cx - r, cy - r, cx + r, cy + r)
        com.zenvex.online.ui.UiArt.bitmap(context, name)?.let { c.drawBitmap(it, null, artRect, artPaint) }
    }

    private fun roundBtn(c: Painter, b: Btn, icon: String, label: String?, dim: Boolean, small: Boolean = false) {
        val cx = b.r.centerX(); val cy = b.r.centerY(); val r = b.r.width() / 2 * (if (b.pressed >= 0) 0.92f else 1f)
        val op = if (small) 0.92f else Settings.current.joystickOpacity.coerceAtLeast(0.55f)
        fill.color = alphaC(0xFF000000.toInt(), 0.35f * op); c.drawCircle(cx, cy + 2 * density, r, fill)
        plate(c, if (dim) "round_off" else if (icon == "roll") "round_skill" else "round_use", cx, cy, r, (255 * op).toInt())
        if (b.flash > 0f || b.pressed >= 0) {
            fill.color = alphaC(0xFFFFE9A8.toInt(), 0.18f + b.flash * 0.35f)
            c.drawCircle(cx, cy, r * 0.8f, fill)
        }
        sign(c, icon, cx, cy, r * 0.52f, if (dim) 110 else 255)
        if (icon == "roll" && dim) {
            fill.color = 0x80000000.toInt()
            val cd = hud[Native.ABILITY_CD]
            c.drawArc(cx - r, cy - r, cx + r, cy + r, -90f, 360f * (cd / abilityCdMax).coerceIn(0f, 1f), true, fill)
        }
        if (label != null) {
            // yazı tuşun altında (simgeyi kapatmasın); bekleme sayacı tuşun ortasında
            if (dim) drawText(c, label, cx, cy + r * 0.2f, r * 0.62f, Color.WHITE, true)
            else drawText(c, label, cx, cy + r + 13 * density, 12 * density, Color.WHITE, true)
        }
    }

    private val artPaint = Ink(smooth = true)
    private val artRect = RectF()
    /** Araçta (sürücü ya da yolcu) */
    private fun inVehicleNow() = hud[Native.IN_VEHICLE] > 0 || rideUid != null

    // ------------------------------------------------------------------ dokunma
    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(e: MotionEvent): Boolean {
        if (stage) return false
        if (cinema.on) {
            cinema.holding = e.actionMasked != MotionEvent.ACTION_UP && e.actionMasked != MotionEvent.ACTION_CANCEL
            for (st in listOf(moveStick, atkStick)) { st.pointer = -1; st.vx = 0f; st.vy = 0f }
            return true
        }
        val s = Settings.current
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN -> {
                val i = e.actionIndex
                val id = e.getPointerId(i)
                val x = e.getX(i) * touchK; val y = e.getY(i) * touchK
                // inşa modu: dokunuşlar önizlemeyi taşır (joystick ve tuşlar beklemede)
                // mini haritaya dokunma: tam harita
                if (radarR > 0 && hypot(x - radarCx, y - radarCy) < radarR) { Audio.play("click", 0.7f, bus = Audio.Bus.Ui); ui.onOpen("map"); return true }
                // başka oyuncuya dokunma: oyuncu menüsü
                synchronized(playerBoxes) { playerBoxes.firstOrNull { x in it.l..it.r && y in it.t..it.b } }?.let { pb ->
                    Audio.play("click", 0.7f, bus = Audio.Bus.Ui)
                    ui.onOpen("player:${pb.uid}|${pb.name}")
                    return true
                }
                // NPC'ye dokunma: konuşma (yakındaysa)
                npcBoxes.firstOrNull { x in it[1]..it[3] && y in it[2]..it[4] }?.let { b ->
                    if (b[5] < 300f) ui.onOpen("npc:${b[0].toInt() - 4}") else ui.onToast("Konuşmak İçin Yaklaş", true)
                    return true
                }
                for (b in buttons) {
                    if (!b.visible) continue
                    val r = b.r.width() / 2 * 1.2f
                    if (hypot(x - b.r.centerX(), y - b.r.centerY()) < r) { b.pressed = id; b.flash = 1f; press(b); return true }
                }
                val leftSide = x < sw / 2f
                val moveSide = if (s.leftHanded) !leftSide else leftSide
                val st = if (moveSide) moveStick else atkStick
                if (!st.active && y > sh * 0.28f && !(st === atkStick && inVehicleNow())) {
                    st.pointer = id
                    if (s.moveDynamic || st === atkStick) { st.cx = x; st.cy = y } else { st.cx = st.homeX; st.cy = st.homeY }
                    if (st === atkStick && !s.moveDynamic) { st.cx = st.homeX; st.cy = st.homeY }
                    moveStickTo(st, x, y)
                }
            }
            MotionEvent.ACTION_MOVE -> for (i in 0 until e.pointerCount) {
                val id = e.getPointerId(i)
                if (moveStick.pointer == id) moveStickTo(moveStick, e.getX(i) * touchK, e.getY(i) * touchK)
                if (atkStick.pointer == id) moveStickTo(atkStick, e.getX(i) * touchK, e.getY(i) * touchK)
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_POINTER_UP, MotionEvent.ACTION_CANCEL -> {
                val id = e.getPointerId(e.actionIndex)
                for (st in listOf(moveStick, atkStick)) if (st.pointer == id || e.actionMasked == MotionEvent.ACTION_CANCEL) {
                    st.pointer = -1; st.vx = 0f; st.vy = 0f; st.cx = st.homeX; st.cy = st.homeY; st.x = st.cx; st.y = st.cy
                }
                for (b in buttons) if (b.pressed == id || e.actionMasked == MotionEvent.ACTION_CANCEL) b.pressed = -1
                if (e.actionMasked == MotionEvent.ACTION_UP) for (b in buttons) b.pressed = -1
            }
        }
        return true
    }

    /** oyun içi sahne oynuyor (üstteki göstergeler gizlenir) */
    val cinematic = androidx.compose.runtime.mutableStateOf(false)
    /** açılış gecesinin perdesi (1-9), yoksa 0: göstergeler oyuncu öğrendikçe tek tek gelir */
    val opening = androidx.compose.runtime.mutableIntStateOf(0)
    private val cinema = Cinema(context.assets)

    private fun moveStickTo(st: Stick, x: Float, y: Float) {
        val s = Settings.current
        var dx = x - st.cx; var dy = y - st.cy
        val l = hypot(dx, dy)
        val max = st.r
        if (l > max) {
            // dinamik joystick parmağı takip eder
            if (st === moveStick && s.moveDynamic) { st.cx += dx / l * (l - max); st.cy += dy / l * (l - max) }
            dx = dx / l * max; dy = dy / l * max
        }
        st.x = st.cx + dx; st.y = st.cy + dy
        var vx = dx / max; var vy = dy / max
        val m = hypot(vx, vy)
        val dz = if (st === moveStick) s.moveDeadZone else 0.05f
        if (m < dz) { vx = 0f; vy = 0f } else {
            val sens = if (st === moveStick) s.moveSensitivity else s.attackSensitivity
            var mm = (((m - dz) / (1 - dz)) * sens).coerceAtMost(1f)
            if (st === moveStick) {
                // çekirdek 0,6 üstünde koşar; ayardaki eşik bu noktaya eşlenir (altı yürüme, üstü koşma)
                val rt = s.runThreshold.coerceIn(0.3f, 0.95f)
                mm = if (mm <= rt) mm * 0.58f / rt else 0.6f + (mm - rt) / (1f - rt) * 0.4f
            }
            val k = mm / m
            vx *= k; vy *= k
        }
        st.vx = vx; st.vy = vy
    }

    private fun press(b: Btn) {
        Audio.play("click", 0.6f, bus = Audio.Bus.Ui)
        vibrate(15, 90)
        when (b.id) {
            // bekleme süresi tuşun üstünde gösterilir; ayrıca bildirim çıkmaz
            "ability" -> { val r = GameSession.cmd("ability"); if (!r.ok && r.msg.isNotEmpty() && !r.msg.startsWith("Bekleme")) ui.onToast(r.msg, true) }
            "weapon" -> { val r = GameSession.cmd("cycle_weapon"); if (r.msg.isNotEmpty()) ui.onToast(r.msg, !r.ok) }
            "reload" -> GameSession.cmd("reload")
            "fish" -> { val r = GameSession.cmdNoSave("fish", "do" to if (angler.active) "stop" else "start"); if (r.msg.isNotEmpty()) ui.onToast(r.msg, !r.ok) }
            "vehicle" -> {
                val wasIn = hud[Native.IN_VEHICLE] > 0.5f
                val r = GameSession.cmd("vehicle")
                if (r.ok) {
                    // binme / inme geçişi: kapı tozu, kısa titreşim, motor ya da kapı sesi
                    val px = hud[Native.PX]; val py = hud[Native.PY]
                    fx("dust", px, py, 160f); burst(px, py, 12, 0xFF9A8A70.toInt(), 180f, 4f)
                    vibrate(25, 120); shake(3f, 0.12f)
                    Audio.play(if (wasIn) "crate" else "engine", 0.7f, if (wasIn) 1.3f else 1.15f)
                }
                if (r.msg.isNotEmpty()) ui.onToast(r.msg, !r.ok)
            }
            "interact" -> when {
                nearNpc >= 5 -> ui.onOpen("npc:${nearNpc - 4}")
                hud[Native.NEAR_MERCHANT] > 0 -> ui.onOpen("npc:1")
                nearChest >= 0 -> ui.onOpen("bag")
                else -> ui.onOpen("deep")
            }
            "trade" -> nearCache?.let { Online.requestTrade(it.uid); ui.onOpen("trade") }
            "ride" -> {
                if (rideUid != null) {
                    rideUid = null
                    GameSession.cmd("ride", "on" to false, "x" to hud[Native.PX], "y" to hud[Native.PY])
                    ui.onToast("Araçtan indin")
                } else nearCache?.let { n -> rideUid = n.uid; ui.onToast("${n.name} ile yolculuk") }
            }
            else -> ui.onOpen(b.id)
        }
    }

    /** Bölge (dokular) değişti: parçalar atılır, yarıda kalan arka plan çizimleri dönemle geçersizleşir */
    fun clearChunks() {
        groundEpoch++
        groundQ.clear()
        synchronized(chunks) { freeSlots += chunks.values; chunks.clear(); freshChunks.clear(); groundPending.clear() }
        plainKey = Long.MIN_VALUE; plainness = Int.MAX_VALUE
    }
}

// vuruş hissi kademeleri
private const val SMALL = 0
/** Gövdenin yere varması (sn); Combat.rs FALL_TIME ile aynı */
private const val FALL = 0.78f
private const val CUT = 1
private const val SHATTER = 2
private val AID_COLORS = intArrayOf(0xFF7AE07A.toInt(), 0xFF7AB8FF.toInt(), 0xFFE8D8A0.toInt(), 0xFFFF6A3A.toInt())
private const val MEDIUM = 1
private const val BIG = 2

/**
 * V15 gerçek bölge haritası: bulunulan bölge, oyunun kendi zemin dokuları (Rust, küçük ölçekte) ve kendi görselleriyle
 * (ağaç, kaya, bina, süs: atlas sprite'ları) ekran dışı bir resme bir kez çizilir. Mini harita ve büyük harita bunu
 * kullanır; haritada görülen şey bölgenin gerçekten küçültülmüş hâlidir. Bölge değişince yeniden çizilir (~arka planda).
 */
object RegionMap {
    /** en uzun kenar (piksel) */
    private const val MAX_SIDE = 1024
    private const val MAX_STATICS = 30000

    class Snap(val area: Int, val bmp: Bitmap, val x0: Float, val y0: Float, val step: Float) {
        /** dünya pikseli → resim pikseli */
        fun u(x: Float) = (x - x0) / step
        fun v(y: Float) = (y - y0) / step
        /** [range] kadar gören bir pencerenin ortası, resmin dışını göstermeyecek yere çekilir */
        fun keepX(x: Float, range: Float) = keep(x, x0, x0 + bmp.width * step, range)
        fun keepY(y: Float, range: Float) = keep(y, y0, y0 + bmp.height * step, range)
    }

    /** görüşün ortası, dışarısı görünmeyecek kadar içeride tutulur */
    fun keep(v: Float, low: Float, high: Float, range: Float) = if (high - low <= range * 2) (low + high) / 2 else v.coerceIn(low + range, high - range)

    @Volatile var snap: Snap? = null
        private set
    @Volatile private var building = -1
    /** başarısız denemeden sonra bekleme (dokular yüklenirken her karede iş parçacığı açılmasın) */
    @Volatile private var retryAt = 0L

    /** Bölge [ai] için harita yoksa arka planda çizer. Dokular henüz yüklü değilse sonra yeniden denenir. */
    fun ensure(ai: Int, areas: List<MapArea>, statics: Array<Sprite?>) {
        if (ai < 0 || snap?.area == ai && !stale || building >= 0 || System.currentTimeMillis() < retryAt) return
        val a = areas.getOrNull(ai) ?: return
        building = ai
        stale = false
        Thread {
            try {
                // önce hızlı, kaba bir resim; ince olanı hazır olunca yerini alır
                if (snap?.area != ai) build(ai, a, statics, MAX_SIDE / 4)?.let { snap = it }
                val s = build(ai, a, statics, MAX_SIDE)
                if (s != null) snap = s else retryAt = System.currentTimeMillis() + 3000
            } catch (e: Throwable) {
                Log.w("zenvex", "bölge haritası çizilemedi", e)
                // her karede yeni iş parçacığı açılmasın
                retryAt = System.currentTimeMillis() + 5000
            } finally {
                building = -1
            }
        }.apply { name = "region-map"; isDaemon = true }.start()
    }


    private fun build(ai: Int, a: MapArea, statics: Array<Sprite?>, side: Int): Snap? {
        pieces = statics
        val x0 = a.rects.minOf { it[0] }; val y0 = a.rects.minOf { it[1] }
        val x1 = a.rects.maxOf { it[2] }; val y1 = a.rects.maxOf { it[3] }
        return paint(ai, x0, y0, x1, y1, maxOf(x1 - x0, y1 - y0) / side)
    }

    private var pieces: Array<Sprite?> = emptyArray()
    /** Büyük haritada bakılan yerin keskin resmi: en çok [DETAIL] piksel */
    fun detail(ai: Int, x0: Float, y0: Float, x1: Float, y1: Float, step: Float): Snap? {
        if (snap?.area != ai || pieces.isEmpty()) return null
        return paint(ai, x0, y0, x1, y1, maxOf(step, kotlin.math.sqrt((x1 - x0) * (y1 - y0) / DETAIL)))
    }
    private const val DETAIL = 1_100_000f

    /** Dünyanın bir dikdörtgenini kendi zemini ve kendi çizimleriyle küçültüp resme döker ([step]: bir resim pikselindeki dünya pikseli) */
    private fun paint(ai: Int, x0: Float, y0: Float, x1: Float, y1: Float, step: Float): Snap? {
        val w = ((x1 - x0) / step).toInt().coerceAtLeast(1); val h = ((y1 - y0) / step).toInt().coerceAtLeast(1)
        val px = IntArray(w * h)
        // bu arada başka bölgeye geçildiyse dokular onundur: yanlış zeminle çizilmez, dönünce yeniden denenir
        val land = synchronized(GameSession.lock) { if (GameSession.handle == 0L || GameSession.regionArea != ai) 0L else Native.land(GameSession.handle) }
        if (land == 0L) return null
        try { Native.renderLand(land, x0, y0, step, w, h, px) } finally { Native.landFree(land) }
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        bmp.setPixels(px, 0, w, 0, 0, w, h)
        // nesneler: oyundaki görselleriyle, y'ye göre sıralı (öndeki arkadakini örter); alt kenarın hemen dışındaki ağacın tepesi de görünür
        val buf = FloatArray(MAX_STATICS * 4)
        val n = synchronized(GameSession.lock) {
            if (GameSession.handle == 0L) 0 else Native.regionStatics(GameSession.handle, x0 - 200f, y0, x1 + 200f, y1 + 400f, buf)
        }
        val atlas = Atlas.peek() ?: return Snap(ai, bmp, x0, y0, step)
        val c = Canvas(bmp)
        val order = (0 until n).sortedBy { buf[it * 4 + 2] }
        // her çizim bir kez harita boyuna küçültülür (sayfa sırasıyla: aynı sayfa yeniden açılmaz), sonra yerlerine basılır
        val small = HashMap<Int, Bitmap?>()
        val seen = order.mapTo(HashSet()) { buf[it * 4].toInt() }
        for (i in seen.sortedBy { statics(it)?.page ?: -1 }) statics(i)?.let { small[i] = atlas.shrink(it, it.k / step) }
        val soft = Paint().apply { isFilterBitmap = true }
        val dark = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x46000000 }
        val tone = Nature.mapTone // ağaçlar haritada da mevsimin rengindedir
        for (i in order) {
            val id = buf[i * 4].toInt(); val sp = statics(id) ?: continue; val b = small[id] ?: continue
            val k = sp.k / step; val x = (buf[i * 4 + 1] - x0) / step; val y = (buf[i * 4 + 2] - y0) / step
            if (sp.h * k > 7f) c.drawOval(x - sp.w * k * 0.30f, y - sp.w * k * 0.10f, x + sp.w * k * 0.42f, y + sp.w * k * 0.12f, dark)
            soft.colorFilter = if (buf[i * 4 + 3].toInt() == 0) tone else null
            c.drawBitmap(b, x - sp.ax * k, y - sp.ay * k, soft)
        }
        small.values.forEach { it?.recycle() }
        return Snap(ai, bmp, x0, y0, step)
    }
    private fun statics(i: Int): Sprite? = pieces.getOrNull(i)

    /** Dünya yeniden oluşturulunca (sunucu/karakter değişimi) eski resim atılır */
    fun clear() { snap = null }
    /** Mevsim döndü: eski resim yenisi hazır olana dek kalır */
    fun repaint() { stale = true }
    @Volatile private var stale = false
}
