package com.zenvex.online.game

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.EGLContext
import android.opengl.EGLDisplay
import android.opengl.EGLSurface
import android.opengl.GLES20
import android.opengl.GLUtils
import android.view.Surface
import java.util.IdentityHashMap
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/** Ekran kartında duran görsel; [left], [top] büyük bir sayfanın içindeki yeridir */
class Texture(val id: Int, val pageWidth: Int, val pageHeight: Int, val left: Int, val top: Int, val width: Int, val height: Int) {
    /** aynı sayfanın yüzey yönü dokusu (Rust/Render/Relief.rs); sıfırsa düz ışıklanır */
    var relief = 0
}

/** Renk geçişi: düz (x0, y0 → x1, y1) ya da yuvarlak (orta, yarıçap). Nesne yeniden kullanılır, yeri çizimden önce verilir. */
class Gradient(internal val round: Boolean, internal val colors: IntArray, internal val stops: FloatArray?) {
    internal var a = 0f; internal var b = 0f; internal var c = 0f; internal var d = 0f
    fun at(a: Float, b: Float, c: Float, d: Float = 0f): Gradient { this.a = a; this.b = b; this.c = c; this.d = d; return this }
}

/** Oyun çizimlerinin boyası */
class Ink(var smooth: Boolean = true, var line: Boolean = false, var add: Boolean = false) {
    var color = 0xFF000000.toInt()
    var alpha: Int
        get() = color ushr 24
        set(v) { color = (color and 0xFFFFFF) or (v.coerceIn(0, 255) shl 24) }
    /** çizgi kalınlığı */
    var strokeWidth = 1f
    var gradient: Gradient? = null
    /** görsel çiziminde renk çarpanı (beyaz: olduğu gibi) */
    var filter = -1
    /** görselin üstüne sürülen renk; saydamlığı gücüdür (tam: siluet) */
    var tint = 0
    /** kesik çizgi: dolu ve boş uzunluk, kayma */
    var dash: FloatArray? = null
    var dashShift = 0f
    /** görselin renk ayarı: kırmızı, yeşil, mavi çarpanı; griye çekme; kırmızı, yeşil, mavi kayması ([Skins.tone]) */
    var skin: FloatArray? = null
    /** mevsim boyası: yeşilin gücü, kar, ağacın kendi tonu (0-1), çiçek ([Nature]) */
    var plant: FloatArray? = null
    var textSize = 12f
    var typeface: Typeface = Typeface.DEFAULT
    var centered = false
    fun measureText(s: String): Float = synchronized(PEN) { PEN.typeface = typeface; PEN.textSize = textSize; PEN.measureText(s) }

    private companion object { val PEN = Paint(Paint.ANTI_ALIAS_FLAG) }
}

/**
 * Büyük çizim sayfaları: arka planda açılır, ilk kullanıldığında ekran kartına yüklenir ve yazılım kopyası bırakılır.
 * [get] ve [trim] çizim iş parçacığından çağrılır.
 */
class Sheets(private val assets: android.content.res.AssetManager, private val files: List<String>, private val pieces: ((Int) -> IntArray)?) {
    /** Sayfanın en çok eni: daha büyük dosya açılırken buna küçültülür, yarısından küçük piksel çizim iki katına çıkarılır (sıfırsa olduğu gibi) */
    @Volatile var limit: (Int) -> Int = { 0 }
    /** açılmış sayfa ve yüzey yönü ([Relief.of]; zayıf ayarda yoktur) */
    private class Open(val page: Bitmap, val relief: java.nio.ByteBuffer?)
    private val decoded = java.util.concurrent.ConcurrentHashMap<Int, Open>()
    private val asked = java.util.concurrent.ConcurrentHashMap.newKeySet<Int>()
    private val textures = arrayOfNulls<Texture>(files.size)
    private val used = LongArray(files.size)
    private var owner: Painter? = null

    private fun decode(i: Int) {
        if (decoded.containsKey(i)) return
        val o = android.graphics.BitmapFactory.Options().apply { inScaled = false; inPreferredConfig = Bitmap.Config.ARGB_8888 }
        val most = limit(i)
        if (most > 0) {
            val size = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
            val measured = runCatching { assets.open(files[i]).use { android.graphics.BitmapFactory.decodeStream(it, null, size) } }.isSuccess
            if (measured && size.outWidth > most) { o.inScaled = true; o.inDensity = size.outWidth; o.inTargetDensity = most }
        }
        runCatching { assets.open(files[i]).use { android.graphics.BitmapFactory.decodeStream(it, null, o) } }
            .onFailure { android.util.Log.w("zenvex", "Çizim sayfası açılamadı: ${files[i]}", it) }.getOrNull()?.let { if (most < it.width * 2) it else Bitmap.createScaledBitmap(it, it.width * 2, it.height * 2, false) }?.let { decoded[i] = Open(it, if (pieces != null && Settings.current.relief) Relief.of(it, pieces.invoke(i)) else null) }
    }

    /** Yükleme ekranında önceden açar (ekran kartındaysa bir şey yapmaz) */
    fun prepare(i: Int) { if (textures[i] == null) decode(i) }

    /** Sayfa hazır değilse arka planda istenir ve null döner */
    fun get(i: Int, painter: Painter): Texture? {
        if (owner !== painter) { owner = painter; textures.fill(null) }
        used[i] = android.os.SystemClock.uptimeMillis()
        textures[i]?.let { return it }
        if (painter.full) return null
        decoded.remove(i)?.let { b -> asked -= i; return painter.load(b.page, b.relief).also { textures[i] = it } }
        if (asked.add(i)) LOADER.execute { decode(i) }
        return null
    }

    /** Görünen yerin bütün sayfaları ekran kartında mı */
    val settled get() = asked.isEmpty()

    fun trim(idleMs: Long, painter: Painter, keep: (Int) -> Boolean = { false }) {
        if (owner !== painter) return
        val now = android.os.SystemClock.uptimeMillis()
        for (i in textures.indices) textures[i]?.let { if (now - used[i] > idleMs && !keep(i)) { painter.drop(it); textures[i] = null } }
    }

    private companion object {
        val LOADER: java.util.concurrent.ExecutorService = java.util.concurrent.Executors.newSingleThreadExecutor {
            Thread(it, "zenvex-sheets").apply { isDaemon = true; priority = Thread.NORM_PRIORITY - 1 }
        }
    }
}

/** Çizimden yüzey yönü çıkarır: ışık vuran taş, çatı ve ağaç kabarık görünür, kor ve lamba kendi parlar */
object Relief {
    /** [pieces]: her görsel için sol, üst, en, boy, tür (1 zemin, 2 parlayan yeri var) */
    fun of(b: Bitmap, pieces: IntArray): java.nio.ByteBuffer? = runCatching {
        val page = java.nio.ByteBuffer.allocateDirect(b.width * b.height * 4)
        b.copyPixelsToBuffer(page)
        java.nio.ByteBuffer.allocateDirect((b.width / 2) * (b.height / 2) * 4).also { Native.relief(page, b.width, b.height, pieces, it) }
    }.getOrNull() // bellek yetmezse düz ışıkla devam edilir
}

/** Noktalardan oluşan biçim; eğriler doğru parçalarına bölünür */
class Outline {
    internal var points = FloatArray(128)
    internal var count = 0
    /** her kapalı ya da açık parçanın başladığı nokta */
    internal val starts = IntArray(64)
    internal val closed = BooleanArray(64)
    internal var parts = 0
    private var sx = 0f; private var sy = 0f

    fun reset() { count = 0; parts = 0 }
    private fun put(x: Float, y: Float) {
        if (count * 2 + 2 > points.size) points = points.copyOf(points.size * 2)
        points[count * 2] = x; points[count * 2 + 1] = y; count++
    }
    fun moveTo(x: Float, y: Float) {
        if (parts < starts.size) { starts[parts] = count; closed[parts] = false; parts++ }
        sx = x; sy = y; put(x, y)
    }
    fun lineTo(x: Float, y: Float) { if (count == 0) moveTo(x, y) else put(x, y) }
    fun quadTo(cx: Float, cy: Float, x: Float, y: Float) {
        val x0 = points[count * 2 - 2]; val y0 = points[count * 2 - 1]
        val n = (sqrt(hypot(cx - x0, cy - y0) + hypot(x - cx, y - cy)) * 0.7f).toInt().coerceIn(3, 16)
        for (i in 1..n) { val t = i.toFloat() / n; val u = 1 - t; put(u * u * x0 + 2 * u * t * cx + t * t * x, u * u * y0 + 2 * u * t * cy + t * t * y) }
    }
    fun close() { if (parts > 0) closed[parts - 1] = true }
}

/** Yazı sayfasının eni ve boyu */
private const val PAGE = 1024

/** Küçük görselleri tek sayfada toplar: aynı sayfadaki çizimler tek çağrıda gider */
private class Shelf(val size: Int) {
    val id: Int = newTexture(size, size)
    private var x = 0; private var y = 0; private var row = 0
    fun clear() { x = 0; y = 0; row = 0 }
    /** yer yoksa null */
    fun place(w: Int, h: Int): Texture? {
        if (x + w + 1 > size) { x = 0; y += row + 1; row = 0 }
        if (w > size || y + h + 1 > size) return null
        val t = Texture(id, size, size, x, y, w, h)
        x += w + 1; row = max(row, h)
        return t
    }
}

private fun newTexture(w: Int, h: Int): Int {
    val ids = IntArray(1)
    GLES20.glGenTextures(1, ids, 0)
    GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, ids[0])
    if (w > 0) GLES20.glTexImage2D(GLES20.GL_TEXTURE_2D, 0, GLES20.GL_RGBA, w, h, 0, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, null)
    GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
    GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
    GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
    GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)
    return ids[0]
}

/**
 * Oyun dünyasının ressamı. Çizim çağrılarını kısa komutlar olarak bir diziye yazar; dizi kare sonunda tek seferde Rust çizicisine
 * (Rust/Render) gider. Bütün çağrılar çizim iş parçacığından yapılır.
 */
class Painter {
    private var data = IntArray(48 * 1024)
    private var n = 0
    private val native = Native.painterCreate()
    /** Gölgelendiricilerin hepsi derlendi: bundan önce kare çizilmez */
    var ready = false; private set
    /** Hazırlığın bir adımı (Renderer.rs prepare); adımların arasında arayüz kendi karesini çizer */
    fun prepare() { val s = Settings.current; ready = Native.painterPrepare(native, if (s.relief) 1 else 0, if (s.fx >= 1) 1 else 0) != 0 }
    private var frame = 0
    /** son karenin çizim çağrısı ve köşe sayısı */
    var draws = 0; private set
    var vertices = 0; private set

    // ---- yazım
    private fun put(v: Int) { data[n++] = v }
    private fun put(v: Float) { data[n++] = v.toRawBits() }
    private fun room(size: Int) { if (n + size > data.size) data = data.copyOf(max(data.size * 2, n + size)) }

    // ---- dönüşüm: a b c d e f (x' = a·x + c·y + e, y' = b·x + d·y + f), saydamlık ve kesme alanı
    private val stack = FloatArray(32 * 11)
    private var depth = 0
    private val m = floatArrayOf(1f, 0f, 0f, 1f, 0f, 0f, 1f, 0f, 0f, 0f, 0f)
    private var changed = false
    private val nine = FloatArray(9)

    fun save() { m.copyInto(stack, depth * 11); depth++ }
    fun restore() {
        if (depth == 0) return
        depth--
        val clip = m[7] != stack[depth * 11 + 7] || m[8] != stack[depth * 11 + 8] || m[9] != stack[depth * 11 + 9] || m[10] != stack[depth * 11 + 10]
        stack.copyInto(m, 0, depth * 11, depth * 11 + 11)
        changed = true
        if (clip) writeClip()
    }
    /** Buradan [restore] çağrısına kadar her şey [a] (0-255) saydamlığıyla çizilir */
    fun saveFaded(a: Int) { save(); m[6] *= a / 255f }

    fun translate(x: Float, y: Float) { m[4] += m[0] * x + m[2] * y; m[5] += m[1] * x + m[3] * y; changed = true }
    fun scale(x: Float, y: Float) { m[0] *= x; m[1] *= x; m[2] *= y; m[3] *= y; changed = true }
    fun scale(x: Float, y: Float, px: Float, py: Float) { translate(px, py); scale(x, y); translate(-px, -py) }
    fun rotate(degrees: Float) {
        val r = degrees * PI.toFloat() / 180f; val c = cos(r); val s = sin(r)
        concat(c, s, -s, c, 0f, 0f)
    }
    fun rotate(degrees: Float, x: Float, y: Float) { translate(x, y); rotate(degrees); translate(-x, -y) }
    fun skew(x: Float, y: Float) = concat(1f, y, x, 1f, 0f, 0f)
    fun concat(o: Matrix) { o.getValues(nine); concat(nine[0], nine[3], nine[1], nine[4], nine[2], nine[5]) }
    private fun concat(a: Float, b: Float, c: Float, d: Float, e: Float, f: Float) {
        val m0 = m[0]; val m1 = m[1]; val m2 = m[2]; val m3 = m[3]
        m[4] += m0 * e + m2 * f; m[5] += m1 * e + m3 * f
        m[0] = m0 * a + m2 * b; m[1] = m1 * a + m3 * b; m[2] = m0 * c + m2 * d; m[3] = m1 * c + m3 * d
        changed = true
    }
    private fun matrix() {
        if (!changed) return
        changed = false
        room(7); put(MATRIX); for (i in 0..5) put(m[i])
    }

    /** Kesme alanı ekrana dik dikdörtgendir; dönmüş çizimde çevreleyen kutu alınır */
    fun clipRect(l: Float, t: Float, r: Float, b: Float) {
        val x0 = m[0] * l + m[2] * t + m[4]; val x1 = m[0] * r + m[2] * b + m[4]
        val y0 = m[1] * l + m[3] * t + m[5]; val y1 = m[1] * r + m[3] * b + m[5]
        val none = m[9] <= m[7]
        m[7] = if (none) min(x0, x1) else max(m[7], min(x0, x1)); m[8] = if (none) min(y0, y1) else max(m[8], min(y0, y1))
        m[9] = if (none) max(x0, x1) else min(m[9], max(x0, x1)); m[10] = if (none) max(y0, y1) else min(m[10], max(y0, y1))
        writeClip()
    }
    private fun writeClip() { room(5); put(CLIP); for (i in 7..10) put(m[i]) }

    private fun faded(color: Int): Int = if (m[6] >= 0.999f) color else (color and 0xFFFFFF) or (((color ushr 24) * m[6]).toInt() shl 24)

    private fun ink(ink: Ink) {
        val g = ink.gradient
        // geçişte boyanın yalnız saydamlığı sayılır, renk geçişten gelir
        put(faded(if (g == null) ink.color else ink.color or 0xFFFFFF)); put(if (ink.add) 1 else 0)
        if (g == null) { put(0); return }
        put(if (g.round) 2 else 1); put(g.a); put(g.b); put(g.c); put(g.d)
        put(g.colors.size)
        for (i in g.colors.indices) { put(g.stops?.get(i) ?: (i / (g.colors.size - 1f))); put(g.colors[i]) }
    }

    // ---- biçimler
    private fun shape(l: Float, t: Float, r: Float, b: Float, radius: Float, ink: Ink) {
        if (ink.alpha == 0) return
        matrix(); room(48)
        put(SHAPE); put(radius); put(if (ink.line) max(ink.strokeWidth, 0.5f) else 0f); put(l); put(t); put(r); put(b); ink(ink)
    }
    fun drawRect(l: Float, t: Float, r: Float, b: Float, ink: Ink) = shape(l, t, r, b, 0f, ink)
    fun drawRect(o: RectF, ink: Ink) = shape(o.left, o.top, o.right, o.bottom, 0f, ink)
    fun drawRoundRect(l: Float, t: Float, r: Float, b: Float, rx: Float, ry: Float, ink: Ink) = shape(l, t, r, b, min(rx, ry), ink)
    fun drawRoundRect(o: RectF, rx: Float, ry: Float, ink: Ink) = shape(o.left, o.top, o.right, o.bottom, min(rx, ry), ink)
    fun drawCircle(x: Float, y: Float, r: Float, ink: Ink) { if (r > 0f) shape(x - r, y - r, x + r, y + r, r, ink) }
    fun drawOval(o: RectF, ink: Ink) = drawOval(o.left, o.top, o.right, o.bottom, ink)
    fun drawOval(l: Float, t: Float, r: Float, b: Float, ink: Ink) {
        if (ink.line && ink.dash != null) return drawArc(l, t, r, b, 0f, 360f, false, ink)
        if (r > l && b > t) shape(l, t, r, b, -1f, ink)
    }

    private val two = FloatArray(4)
    fun drawLine(x0: Float, y0: Float, x1: Float, y1: Float, ink: Ink) {
        two[0] = x0; two[1] = y0; two[2] = x1; two[3] = y1
        strip(two, 0, 2, false, ink)
    }

    private val curve = FloatArray(2 * 66)
    fun drawArc(o: RectF, start: Float, sweep: Float, center: Boolean, ink: Ink) = drawArc(o.left, o.top, o.right, o.bottom, start, sweep, center, ink)
    fun drawArc(l: Float, t: Float, r: Float, b: Float, start: Float, sweep: Float, center: Boolean, ink: Ink) {
        if (abs(sweep) < 0.5f) return
        val cx = (l + r) / 2; val cy = (t + b) / 2; val rx = (r - l) / 2; val ry = (b - t) / 2
        val steps = (abs(sweep) / 6f).toInt().coerceIn(2, 60)
        var k = 0
        if (center) { curve[0] = cx; curve[1] = cy; k = 1 }
        for (i in 0..steps) {
            val a = (start + sweep * i / steps) * PI.toFloat() / 180f
            curve[k * 2] = cx + rx * cos(a); curve[k * 2 + 1] = cy + ry * sin(a); k++
        }
        if (ink.line) strip(curve, 0, k, center, ink) else area(curve, 0, k, ink)
    }

    fun drawPath(o: Outline, ink: Ink) {
        for (i in 0 until o.parts) {
            val a = o.starts[i]; val b = if (i + 1 < o.parts) o.starts[i + 1] else o.count
            if (ink.line) strip(o.points, a, b - a, o.closed[i], ink) else area(o.points, a, b - a, ink)
        }
    }

    private fun area(p: FloatArray, from: Int, count: Int, ink: Ink) {
        if (count < 3 || ink.alpha == 0) return
        matrix(); room(48 + count * 2)
        put(POLYGON); ink(ink); put(count)
        for (i in from * 2 until (from + count) * 2) put(p[i])
    }

    private fun strip(p: FloatArray, from: Int, count: Int, closed: Boolean, ink: Ink) {
        if (count < 2 || ink.alpha == 0) return
        val dash = ink.dash
        if (dash != null) return dashes(p, from, count, closed, ink, dash)
        matrix(); room(48 + count * 2)
        put(STROKE); put(max(ink.strokeWidth, 0.5f)); put(if (closed) 1 else 0); ink(ink); put(count)
        for (i in from * 2 until (from + count) * 2) put(p[i])
    }

    private val piece = FloatArray(4)
    private fun dashes(p: FloatArray, from: Int, count: Int, closed: Boolean, ink: Ink, dash: FloatArray) {
        val whole = dash[0] + dash[1]
        if (whole < 1f) return
        ink.dash = null
        var at = ((ink.dashShift % whole) + whole) % whole
        for (i in 0 until (if (closed) count else count - 1)) {
            val a = (from + i) * 2; val b = (from + (i + 1) % count) * 2
            val dx = p[b] - p[a]; val dy = p[b + 1] - p[a + 1]; val length = hypot(dx, dy)
            var s = 0f
            while (s < length) {
                val on = at < dash[0]
                val e = min(length, s + (if (on) dash[0] else whole) - at)
                if (on && length > 0f) {
                    piece[0] = p[a] + dx * s / length; piece[1] = p[a + 1] + dy * s / length
                    piece[2] = p[a] + dx * e / length; piece[3] = p[a + 1] + dy * e / length
                    strip(piece, 0, 2, false, ink)
                }
                at = (at + e - s) % whole
                if (e <= s) break
                s = e
            }
        }
        ink.dash = dash
    }

    // ---- görseller
    private class Kept(val texture: Texture, val version: Int, val shared: Boolean) { var seen = 0 }
    private val kept = IdentityHashMap<Bitmap, Kept>()
    private var small = ArrayList<Shelf>()

    /** Görselin ekran kartındaki yeri; ilk kullanımda yüklenir, küçükler ortak sayfaya konur */
    private fun textureOf(b: Bitmap): Texture? {
        if (b.isRecycled) return null
        val known = kept[b]
        if (known != null && known.version == b.generationId) { known.seen = frame; return known.texture }
        val soft = if (android.os.Build.VERSION.SDK_INT >= 26 && b.config == Bitmap.Config.HARDWARE || b.config != Bitmap.Config.ARGB_8888)
            b.copy(Bitmap.Config.ARGB_8888, false) ?: return null else b
        var t: Texture? = known?.texture
        val share = b.width <= 160 && b.height <= 160
        if (t == null && share) {
            t = small.firstNotNullOfOrNull { it.place(b.width, b.height) }
                ?: Shelf(1024).also { small += it }.place(b.width, b.height)
        }
        if (t == null) t = Texture(newTexture(b.width, b.height), b.width, b.height, 0, 0, b.width, b.height)
        fill(t, soft)
        if (soft !== b) soft.recycle()
        kept[b] = Kept(t, b.generationId, share).also { it.seen = frame }
        return t
    }

    /** Yazılım görselini sayfadaki yerine kopyalar */
    fun fill(t: Texture, b: Bitmap) {
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, t.id)
        GLUtils.texSubImage2D(GLES20.GL_TEXTURE_2D, 0, t.left, t.top, b)
    }

    private fun upload(t: Texture, relief: java.nio.ByteBuffer, x: Int, y: Int, w: Int, h: Int) {
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, t.relief)
        GLES20.glTexSubImage2D(GLES20.GL_TEXTURE_2D, 0, x, y, w, h, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, relief)
    }

    /** Zemin sayfasındaki yerin yüzey yönü; sayfanın dokusu ilk gelişte açılır */
    fun fillRelief(t: Texture, relief: java.nio.ByteBuffer) = upload(t, relief, t.left / 2, t.top / 2, t.width / 2, t.height / 2)

    /** bu karede yüklenen sayfaların nokta sayısı: büyük sayfalar kare başına birer ikişer gider, hepsi tek kareyi bekletmez */
    private var loaded = 0
    val full get() = loaded > 3_000_000

    /** Görseli kendi sayfasına yükler ve yazılım kopyasını bırakır */
    fun load(b: Bitmap, relief: java.nio.ByteBuffer? = null): Texture {
        loaded += b.width * b.height
        val t = Texture(newTexture(0, 0), b.width, b.height, 0, 0, b.width, b.height)
        GLUtils.texImage2D(GLES20.GL_TEXTURE_2D, 0, b, 0)
        if (relief != null) { t.relief = newTexture(b.width / 2, b.height / 2); upload(t, relief, 0, 0, b.width / 2, b.height / 2) }
        b.recycle()
        return t
    }
    fun sheet(size: Int, relief: Boolean = false): Texture =
        Texture(newTexture(size, size), size, size, 0, 0, size, size).also { if (relief) it.relief = newTexture(size / 2, size / 2) }
    fun drop(t: Texture) = GLES20.glDeleteTextures(2, intArrayOf(t.id, t.relief), 0)

    private fun sweep() {
        val i = kept.entries.iterator()
        while (i.hasNext()) {
            val (b, k) = i.next()
            // ortak sayfadakiler yer değiştirmez; yalnız büyükler bırakılır
            if (!k.shared && (b.isRecycled || frame - k.seen > 1800)) { drop(k.texture); i.remove() }
        }
    }

    fun drawBitmap(b: Bitmap, src: Rect?, dst: RectF, ink: Ink?) {
        val t = textureOf(b) ?: return
        if (src == null) draw(t, 0f, 0f, t.width.toFloat(), t.height.toFloat(), dst.left, dst.top, dst.right, dst.bottom, ink)
        else draw(t, src.left.toFloat(), src.top.toFloat(), src.right.toFloat(), src.bottom.toFloat(), dst.left, dst.top, dst.right, dst.bottom, ink)
    }
    fun drawBitmap(b: Bitmap, sl: Float, st: Float, sr: Float, sb: Float, l: Float, top: Float, r: Float, bottom: Float, ink: Ink?) {
        draw(textureOf(b) ?: return, sl, st, sr, sb, l, top, r, bottom, ink)
    }
    fun drawBitmap(b: Bitmap, x: Float, y: Float, ink: Ink?) {
        val t = textureOf(b) ?: return
        draw(t, 0f, 0f, t.width.toFloat(), t.height.toFloat(), x, y, x + t.width, y + t.height, ink)
    }

    /** Görselin [sl]..[sb] parçasını hedefe çizer; [lean] üst kenarı yana kaydırır (rüzgâr) */
    fun draw(t: Texture, sl: Float, st: Float, sr: Float, sb: Float, l: Float, top: Float, r: Float, b: Float, ink: Ink?, lean: Float = 0f) {
        val a = ink?.alpha ?: 255
        if (a == 0) return
        matrix(); room(24)
        // yumuşak büyütmede komşu görselin kenarı sızmasın
        val e = if (ink?.smooth != false) 0.5f else 0f
        val pw = t.pageWidth.toFloat(); val ph = t.pageHeight.toFloat()
        val raised = lit && t.relief != 0 && ink?.add != true
        put(IMAGE); put(t.id); put((if (ink?.smooth != false) 1 else 0) or (if (ink?.add == true) 2 else 0) or (if (ink?.skin != null) 4 else 0) or (if (ink?.plant != null) 8 else 0) or (if (raised) 16 else 0))
        put((t.left + sl + e) / pw); put((t.top + st + e) / ph); put((t.left + sr - e) / pw); put((t.top + sb - e) / ph)
        put(l); put(top); put(r); put(b)
        put(faded(((ink?.filter ?: -1) and 0xFFFFFF) or (a shl 24))); put(ink?.tint ?: 0); put(lean)
        ink?.skin?.let { for (v in it) put(v) }
        ink?.plant?.let { for (v in it) put(v) }
        if (raised) put(t.relief)
    }

    /** Görselin yalnız kendi parlayan yerleri, ışık katmanına */
    fun drawGlow(t: Texture, sl: Float, st: Float, sr: Float, sb: Float, l: Float, top: Float, r: Float, b: Float, color: Int) {
        if (t.relief == 0) return
        matrix(); room(20)
        val pw = t.pageWidth.toFloat(); val ph = t.pageHeight.toFloat()
        put(IMAGE); put(t.id); put(32); put((t.left + sl) / pw); put((t.top + st) / ph); put((t.left + sr) / pw); put((t.top + sb) / ph)
        put(l); put(top); put(r); put(b); put(color); put(0); put(0f); put(t.relief)
    }

    /** Görseli köşeleri yuvarlak bir kutunun içine çizer ([radius]: yarı en ise daire) */
    fun drawPicture(b: Bitmap, src: RectF?, l: Float, top: Float, r: Float, bottom: Float, radius: Float, alpha: Int = 255) {
        val t = textureOf(b) ?: return
        matrix(); room(24)
        val pw = t.pageWidth.toFloat(); val ph = t.pageHeight.toFloat()
        val sl = src?.left ?: 0f; val st = src?.top ?: 0f; val sr = src?.right ?: t.width.toFloat(); val sb = src?.bottom ?: t.height.toFloat()
        // kutu koordinatından sayfa koordinatına geçiş: sayfanın sol üst ve sağ alt köşesinin kutudaki yeri
        val kx = (r - l) / (sr - sl); val ky = (bottom - top) / (sb - st)
        val ox = l - (t.left + sl) * kx; val oy = top - (t.top + st) * ky
        put(SHAPE); put(radius); put(0f); put(l); put(top); put(r); put(bottom)
        put(faded(0xFFFFFF or (alpha shl 24))); put(0); put(3); put(ox); put(oy); put(ox + pw * kx); put(oy + ph * ky); put(t.id)
    }

    /** Izgaraya bölünmüş görsel: [verts] (w+1)×(h+1) köşe, x ve y sırayla. Satırlar yatay kaldığı için şerit şerit çizilir. */
    fun drawBitmapMesh(b: Bitmap, w: Int, h: Int, verts: FloatArray, ink: Ink) {
        val t = textureOf(b) ?: return
        val cw = t.width.toFloat() / w; val ch = t.height.toFloat() / h
        for (j in 0 until h) for (i in 0 until w) {
            val a = (j * (w + 1) + i) * 2; val d = ((j + 1) * (w + 1) + i) * 2
            // dörtgenin alt kenarı ile üst kenarı arasındaki yatay kayma "eğim" olarak verilir
            draw(t, i * cw, j * ch, (i + 1) * cw, (j + 1) * ch, verts[d], verts[a + 1], verts[d + 2], verts[d + 1], ink, verts[a] - verts[d])
        }
    }

    // ---- yazı: her yazı bir kez çizilir, sonra ekran kartından renklendirilerek kullanılır
    private class Word(val texture: Texture, val x: Float, val y: Float, val shelf: Int)
    private data class Key(val text: String, val font: Typeface, val size: Int, val line: Int)
    private val words = HashMap<Key, Word>()
    private val shelves = arrayOfNulls<Shelf>(2)
    private var shelf = 0
    private val pen = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeJoin = Paint.Join.ROUND }
    private val bounds = Rect()

    private fun word(s: String, ink: Ink): Word? {
        val key = Key(s, ink.typeface, (ink.textSize * 4).toInt(), if (ink.line) (ink.strokeWidth * 4).toInt() else 0)
        words[key]?.let { return it }
        pen.typeface = ink.typeface; pen.textSize = ink.textSize; pen.color = -1
        pen.style = if (ink.line) Paint.Style.STROKE else Paint.Style.FILL; pen.strokeWidth = ink.strokeWidth
        pen.getTextBounds(s, 0, s.length, bounds)
        if (bounds.isEmpty) return null
        val pad = 2 + (if (ink.line) ceil(ink.strokeWidth).toInt() else 0)
        if (bounds.width() + pad * 2 > PAGE) return null
        val b = Bitmap.createBitmap(bounds.width() + pad * 2, bounds.height() + pad * 2, Bitmap.Config.ARGB_8888)
        Canvas(b).drawText(s, (pad - bounds.left).toFloat(), (pad - bounds.top).toFloat(), pen)
        var page = shelves[shelf] ?: Shelf(PAGE).also { shelves[shelf] = it }
        var t = page.place(b.width, b.height)
        if (t == null) {
            // sayfa doldu: öteki sayfa boşaltılıp kullanılır, bu karede çizilenler bozulmaz
            shelf = 1 - shelf
            words.values.removeAll { it.shelf == shelf }
            page = shelves[shelf]?.also { it.clear() } ?: Shelf(PAGE).also { shelves[shelf] = it }
            t = page.place(b.width, b.height)
        }
        if (t != null) fill(t, b)
        b.recycle()
        return t?.let { Word(it, (bounds.left - pad).toFloat(), (bounds.top - pad).toFloat(), shelf).also { w -> words[key] = w } }
    }

    private val textInk = Ink()
    fun drawText(s: String, x: Float, y: Float, ink: Ink) {
        if (s.isEmpty() || ink.alpha == 0) return
        val w = word(s, ink) ?: return pieces(s, x, y, ink)
        val left = (if (ink.centered) x - ink.measureText(s) / 2 else x) + w.x
        val t = w.texture; val g = ink.gradient
        textInk.filter = ink.color; textInk.alpha = ink.alpha; textInk.add = ink.add; textInk.smooth = true
        if (g == null) {
            // tam piksele oturan yazı keskin görünür
            draw(t, 0f, 0f, t.width.toFloat(), t.height.toFloat(), left, y + w.y, left + t.width, y + w.y + t.height, textInk)
            return
        }
        // geçişli yazı: dikey dilimler, her dilim geçişteki kendi renginde
        val slices = 12
        for (i in 0 until slices) {
            val a = t.width * i / slices.toFloat(); val b = t.width * (i + 1) / slices.toFloat()
            textInk.filter = g.colorAt(left + (a + b) / 2, y + w.y + t.height / 2f)
            draw(t, a, 0f, b, t.height.toFloat(), left + a, y + w.y, left + b, y + w.y + t.height, textInk)
        }
    }

    /** Yazı sayfasına sığmayan uzun satır (geniş ekranda alt yazı) kelime arasından bölünür, parçalar yan yana çizilir */
    private fun pieces(s: String, x: Float, y: Float, ink: Ink) {
        val wide = ink.measureText(s); if (wide < PAGE / 2) return
        var cut = -1
        for (i in 1 until s.length - 1) if (s[i] == ' ' && (cut < 0 || ink.measureText(s.substring(0, i)) < min(PAGE * 0.85f, wide * 0.7f))) cut = i
        if (cut < 0) cut = s.length / 2
        val centered = ink.centered; val left = if (centered) x - wide / 2 else x
        val head = s.substring(0, cut); val tail = s.substring(cut)
        // sağdan sola dilde ilk parça sağda durur
        val back = I18n.rtl
        ink.centered = false
        if (back) { drawText(tail, left, y, ink); drawText(head, left + ink.measureText(tail), y, ink) }
        else { drawText(head, left, y, ink); drawText(tail, left + ink.measureText(head), y, ink) }
        ink.centered = centered
    }

    private fun Gradient.colorAt(x: Float, y: Float): Int {
        val dx = c - a; val dy = d - b
        val t = (((x - a) * dx + (y - b) * dy) / max(dx * dx + dy * dy, 1e-6f)).coerceIn(0f, 1f)
        var i = 1
        while (i < colors.size - 1 && (stops?.get(i) ?: (i / (colors.size - 1f))) < t) i++
        val p0 = stops?.get(i - 1) ?: ((i - 1) / (colors.size - 1f)); val p1 = stops?.get(i) ?: (i / (colors.size - 1f))
        val k = if (p1 > p0) ((t - p0) / (p1 - p0)).coerceIn(0f, 1f) else 1f
        fun mix(shift: Int): Int { val u = (colors[i - 1] ushr shift) and 255; val v = (colors[i] ushr shift) and 255; return (u + (v - u) * k).toInt() shl shift }
        return mix(24) or mix(16) or mix(8) or mix(0)
    }

    // ---- ışık katmanı ve kare
    /** Bundan sonrası ışık katmanına çizilir; [base] ışıksız yerin rengidir */
    fun beginLight(base: Int) { lit = false; room(2); put(LIGHT); put(base) }
    /** Dünyayı ışıkla, parıltıyla ve renk ayarıyla birleştirip ekrana yazar ([Nature.look]); sonrası göstergelerdir */
    fun compose(look: FloatArray) { lit = false; room(1 + look.size); put(SCREEN); for (v in look) put(v) }
    /** Suyun aynası: arasındaki çizimler ters çevrilmiş olarak ayrı yüzeye gider, göl oradan kırarak okur */
    fun beginMirror() { lit = false; room(2); put(MIRROR); put(1) }
    fun endMirror() { lit = true; room(2); put(MIRROR); put(0) }
    /** dünya çizilirken doğru: görseller yüzey yönüyle ışıklanır */
    private var lit = false

    // ---- doğa
    /** Mevsim, su ve gökyüzü sayıları (Rust/Render/Renderer.rs NATURE_FIELDS); bundan sonraki bitki ve su çizimleri kullanır */
    fun nature(values: FloatArray) { room(1 + values.size); put(NATURE); for (v in values) put(v) }
    /** Göl yüzeyi: [depth] derinlik resminin bütünü verilen ekran kutusuna oturur; [shore] zeminin üstüne tırmanan su */
    fun water(depth: Texture, l: Float, t: Float, r: Float, b: Float, shore: Boolean = false) {
        matrix(); room(10); put(if (shore) SWASH else WATER); put(depth.id); put(l); put(t); put(r); put(b); put(0f); put(0f); put(1f); put(1f)
    }
    /** Akan su: [p] sekiz sayı (sol üst, sağ üst, sağ alt, sol alt), dünya ölçüsünde eni ve boyu, sırası, türü (0 perde, 1 akan, 2 havuz) */
    fun fall(p: FloatArray, w: Float, h: Float, order: Float, kind: Float, alpha: Float) {
        matrix(); room(16); put(FALL); for (v in p) put(v); put(w); put(h); put(order); put(kind); put(alpha)
    }
    /**
     * Enerji ve vuruş ışığı: orta, yarı en, yarı boy, tohum, tür (0 aura, 1 savuruş hilali, 2 temas, 3 yer halkası, 4 toz, 5 ateş topu,
     * 6 yer yarığı, 7 kesik; yerdeki alanlar: 8 daire, 9 şerit ve 10 halka işareti, 11 zehir, 12 kor, 13 buz, 14 şifa, 15 kalkan; akanlar: 16 alev, 17 namlu ateşi, 18 su tacı, 19 element patlaması; yayın: 24 harita, 25 mikroskop, 26 televizyon camı), an ya da güç (0-1), yön. Işıklı türler ışık katmanında [shine] ile yinelenir: kendi yerini aydınlatır, gece de parlar.
     */
    fun effect(x: Float, y: Float, w: Float, h: Float, seed: Float, kind: Int, age: Float, turn: Float, color: Int, hot: Int) {
        matrix(); room(11); put(EFFECT)
        put(x); put(y); put(w); put(h); put(seed); put(kind.toFloat()); put(age); put(turn); put(color); put(hot)
        if (kind !in 4..6 && kind < 24 && shines + 10 <= shineAt.size) {
            for (v in floatArrayOf(x, y, w, h, seed, age, turn)) shineAt[shines++] = v.toRawBits()
            shineAt[shines++] = kind; shineAt[shines++] = color; shineAt[shines++] = hot
        }
    }
    private val shineAt = IntArray(480)
    private var shines = 0
    fun shine() {
        val n = shines; shines = 0
        for (i in 0 until n step 10) {
            matrix(); room(11); put(EFFECT)
            for (k in 0..4) put(shineAt[i + k])
            put(shineAt[i + 7] + if (shineAt[i + 7] > 7) 0.25f else 0f); put(shineAt[i + 5]); put(shineAt[i + 6]); put(shineAt[i + 8]); put(shineAt[i + 9])
        }
    }
    /** Açılışın bir çekimi: arka, oyuncular ve derinlik dokuları, çizimin sırası ve sayıları (Rust/Render/Film.rs) */
    fun film(back: Int, cast: Int, depth: Int, picture: Int, v: FloatArray) { room(5 + v.size); put(FILM); put(back); put(cast); put(depth); put(picture); for (x in v) put(x) }
    /** Ekran kartında uçan taneler; ayarlar [Swarm] içindedir */
    fun swarm(s: Swarm) { matrix(); room(26); put(SWARM); for (v in s.v) put(v) }
    /** Her karede yeniden yazılan küçük doku (su yüzeyi): yoksa açılır, [data] ekran kartına gider */
    fun pour(old: Texture?, w: Int, h: Int, data: java.nio.ByteBuffer): Texture {
        val t = old ?: Texture(newTexture(w, h), w, h, 0, 0, w, h)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, t.id)
        GLES20.glTexSubImage2D(GLES20.GL_TEXTURE_2D, 0, 0, 0, w, h, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, data)
        room(2); put(WAVES); put(t.id)
        return t
    }
    /** Işık katmanında karışım: 0 olduğu gibi, 1 ışığın önünü açar, 2 kapatır, 3 ışık yalnız açık yere düşer */
    fun block(mode: Int) { room(2); put(BLOCK); put(mode) }
    /** Bütün ekrana ince örtü; iki gürültü katmanı ayrı kayar */
    fun mist(color: Int, size: Float, x1: Float, y1: Float, x2: Float, y2: Float) {
        room(7); put(MIST); put(color); put(size); put(x1); put(y1); put(x2); put(y2)
    }

    fun begin() {
        n = 0; depth = 0; changed = false; lit = true; frame++; loaded = 0
        m.fill(0f); m[0] = 1f; m[3] = 1f; m[6] = 1f
        if (frame % 600 == 0) sweep()
    }
    fun end(width: Int, height: Int, background: Int) {
        val r = Native.painterDraw(native, data, n, width, height, 4, background)
        draws = (r ushr 32).toInt(); vertices = r.toInt()
    }
    fun close() = Native.painterDestroy(native)

    private companion object {
        const val MATRIX = 1; const val IMAGE = 2; const val SHAPE = 3; const val POLYGON = 4; const val STROKE = 5; const val CLIP = 6
        const val LIGHT = 7; const val SCREEN = 8; const val NATURE = 9; const val WATER = 10; const val MIST = 11; const val FALL = 12; const val MIRROR = 13; const val SWARM = 14; const val EFFECT = 15
        const val WAVES = 16; const val SWASH = 17; const val BLOCK = 18; const val FILM = 19
    }
}

/**
 * Ekran kartında hesaplanan taneler: işlemci kare başına 24 sayı yazar, tanelerin yeri gölgelendiricide bulunur (Renderer.rs SWARM_VERTEX).
 * Yer ve boylar çizildiği dönüşümün birimindedir. Nesne yeniden kullanılır.
 */
class Swarm {
    internal val v = FloatArray(24)
    private fun put(at: Int, a: Float, b: Float) { v[at] = a; v[at + 1] = b }
    /** Çıktığı kutu: orta, en, boy */
    fun at(x: Float, y: Float, w: Float, h: Float): Swarm { put(0, x, y); put(2, w, h); return this }
    /** Çıkan tane: yana saçılma, ilk hız (aşağı artı), ağırlık, rüzgâr, ömür, salınım */
    fun burst(spread: Float, up: Float, weight: Float, drift: Float, life: Float, sway: Float = 0f): Swarm {
        put(4, spread, up); put(6, weight, drift); v[8] = life; v[9] = sway; v[21] = 0f; return this
    }
    /** Ekranı saran yağış: hız ve dünyaya bağlı kayma (0-1), salınım; [streak] çizgi boyunun ene oranı */
    fun fall(vx: Float, vy: Float, shiftX: Float, shiftY: Float, sway: Float, streak: Float): Swarm {
        put(4, vx, vy); put(6, shiftX, shiftY); v[8] = 1f; v[9] = sway; v[21] = 1f; v[22] = streak; return this
    }
    fun size(first: Float, last: Float): Swarm { put(10, first, last); return this }
    fun color(first: Int, last: Int, alpha: Float): Swarm {
        for (i in 0..2) { v[12 + i] = (first shr (16 - 8 * i) and 255) / 255f; v[16 + i] = (last shr (16 - 8 * i) and 255) / 255f }
        v[15] = alpha; return this
    }
    /** Tane sayısı (en çok 1024), an, bulut mu, ışık mı ekler */
    fun of(count: Int, time: Float, soft: Boolean = false, add: Boolean = false): Swarm {
        v[19] = count / 1024f; v[20] = time; v[23] = (if (soft) 1f else 0f) + (if (add) 2f else 0f); if (v[21] == 0f) v[22] = 0f; return this
    }
}

/** Çizim yüzeyi: ekran kartı bağlamı oyun ekranı açık kaldıkça yaşar, yüzey (ekran kapanınca) değişebilir */
class Screen {
    private val display: EGLDisplay = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
    private val config: EGLConfig
    private val context: EGLContext
    private var surface: EGLSurface = EGL14.EGL_NO_SURFACE

    init {
        val v = IntArray(2)
        check(EGL14.eglInitialize(display, v, 0, v, 1)) { "ekran kartı açılamadı" }
        val found = arrayOfNulls<EGLConfig>(1)
        val wish = intArrayOf(EGL14.EGL_RED_SIZE, 8, EGL14.EGL_GREEN_SIZE, 8, EGL14.EGL_BLUE_SIZE, 8, EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT, EGL14.EGL_NONE)
        check(EGL14.eglChooseConfig(display, wish, 0, found, 0, 1, v, 0) && v[0] > 0) { "uygun çizim düzeni yok" }
        config = found[0]!!
        context = EGL14.eglCreateContext(display, config, EGL14.EGL_NO_CONTEXT, intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, 2, EGL14.EGL_NONE), 0)
        check(context != EGL14.EGL_NO_CONTEXT) { "çizim bağlamı kurulamadı" }
    }

    fun attach(window: Surface): Boolean {
        detach()
        surface = EGL14.eglCreateWindowSurface(display, config, window, intArrayOf(EGL14.EGL_NONE), 0)
        return surface != EGL14.EGL_NO_SURFACE && EGL14.eglMakeCurrent(display, surface, surface, context)
    }
    fun show(): Boolean = EGL14.eglSwapBuffers(display, surface)
    fun detach() {
        EGL14.eglMakeCurrent(display, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT)
        if (surface != EGL14.EGL_NO_SURFACE) EGL14.eglDestroySurface(display, surface)
        surface = EGL14.EGL_NO_SURFACE
    }
    /** Bağlamla birlikte bütün dokular da gider */
    fun close() { detach(); EGL14.eglDestroyContext(display, context) }
}
