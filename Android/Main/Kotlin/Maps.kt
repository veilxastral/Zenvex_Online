package com.zenvex.online.ui

import android.graphics.Bitmap
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zenvex.online.game.GameSession
import com.zenvex.online.game.Mode
import com.zenvex.online.game.Native
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import org.json.JSONArray
import org.json.JSONObject

/** V12 bölgesi: ad ve dünya pikseli dikdörtgenleri (x0, y0, x1, y1) */
class MapArea(val id: String, val name: String, val rects: List<FloatArray>) {
    fun contains(x: Float, y: Float) = rects.any { x >= it[0] && x < it[2] && y >= it[1] && y < it[3] }
}

fun mapAreas(w: JSONObject): List<MapArea> {
    val a = w.optJSONArray("areas") ?: return emptyList()
    return (0 until a.length()).map { i ->
        val o = a.getJSONObject(i)
        val rs = o.optJSONArray("rects") ?: JSONArray()
        MapArea(o.optString("id"), o.optString("name"), (0 until rs.length()).map { k -> val r = rs.getJSONArray(k); FloatArray(4) { r.getDouble(it).toFloat() } })
    }
}

/** Noktanın bölgesi (kişisel üs, içinde durduğu Donmuş Liman'dan önce); bölge yoksa -1 */
fun areaIndexAt(areas: List<MapArea>, x: Float, y: Float): Int {
    val home = areas.indexOfFirst { it.id == "home" }
    if (home >= 0 && areas[home].contains(x, y)) return home
    return areas.indexOfFirst { it.contains(x, y) }
}

/** Haritadaki bir işaret (dünya pikseli). kind: 0 oyuncu, 1 seyahat, 2 titan, 3 görev, 4 kamp NPC'si, 5 devlet üssü */
data class MapMark(val x: Float, val y: Float, val kind: Int, val label: String = "", val sub: String = "", val color: Int = 0, val icon: String = "")

/** işaret türleri (MapMark.kind) */
const val MK_TITAN = 2
const val MK_QUEST = 3
const val MK_PLACE = 4
const val MK_BASE = 5
const val MK_MERCHANT = 6
/** işaretin çizilmiş rozeti (Interface); olmayanı [drawMarkIcon] çizer */
internal val MARK_ART = mapOf(MK_TITAN to "map_boss", MK_QUEST to "map_quest", MK_MERCHANT to "map_trader")
/** kamp karakterleri (doktor, tüccar, görevci, tamirci, eğitmen, büyücü, komutan) */
const val MK_NPC = 8

/** Haritadaki ve lejanttaki işaret çizimi (aynı fırça: lejant haritayla birebir) */
internal fun DrawScope.drawMarkIcon(kind: Int, p: Offset, t: Float, k: Float = 1f) {
    val d = density * k
    val ink = Color(0xFF15140F)
    when (kind) {
        MK_TITAN -> {
            // kızıl kafatası rozeti: dönen diken halkası
            for (i in 0 until 8) {
                val a = t * 0.8f + i * (PI.toFloat() / 4f)
                drawCircle(Color(0xFFE03030), 2.2f * d, Offset(p.x + kotlin.math.cos(a) * 11f * d, p.y + sin(a) * 11f * d))
            }
            drawCircle(ink, 9f * d, p); drawCircle(Color(0xFFE03030), 7f * d, p)
            drawCircle(ink, 1.8f * d, Offset(p.x - 2.5f * d, p.y - 1f * d)); drawCircle(ink, 1.8f * d, Offset(p.x + 2.5f * d, p.y - 1f * d))
        }
        MK_QUEST -> {
            val pulse = 1f + 0.25f * sin(t * 4f)
            drawCircle(Color(0x55FF9A2A), 16f * d * pulse, p)
            // ünlem kalkanı
            val path = androidx.compose.ui.graphics.Path().apply {
                moveTo(p.x, p.y - 10f * d); lineTo(p.x + 8f * d, p.y - 5f * d); lineTo(p.x + 6f * d, p.y + 5f * d)
                lineTo(p.x, p.y + 10f * d); lineTo(p.x - 6f * d, p.y + 5f * d); lineTo(p.x - 8f * d, p.y - 5f * d); close()
            }
            drawPath(path, ink); drawPath(path, Color(0xFFFF9A2A), style = androidx.compose.ui.graphics.drawscope.Stroke(2f * d))
            drawRect(Color(0xFFFFD08A), Offset(p.x - 1.2f * d, p.y - 5f * d), Size(2.4f * d, 6f * d))
            drawRect(Color(0xFFFFD08A), Offset(p.x - 1.2f * d, p.y + 3f * d), Size(2.4f * d, 2.4f * d))
        }
        MK_MERCHANT -> {
            // altın kese
            drawCircle(ink, 9f * d, p); drawCircle(Color(0xFFFFC83A), 7f * d, p)
            drawRect(Color(0xFF8A5A08), Offset(p.x - 4f * d, p.y - 8f * d), Size(8f * d, 3f * d))
            drawCircle(Color(0xFF8A5A08), 2.2f * d, Offset(p.x, p.y + 1f * d))
        }
        MK_NPC -> {
            // karakter: yeşil yuvarlak içinde baş ve omuz
            drawCircle(ink, 9.5f * d, p); drawCircle(Color(0xFF3FBF6A), 7.8f * d, p)
            drawCircle(Color(0xFFF2F6EE), 2.5f * d, Offset(p.x, p.y - 2.2f * d))
            drawArc(Color(0xFFF2F6EE), 200f, 140f, true, Offset(p.x - 4.4f * d, p.y + 0.6f * d), androidx.compose.ui.geometry.Size(8.8f * d, 7.4f * d))
        }
        MK_PLACE -> {
            // yer imi: elmas biçimli taş
            val path = androidx.compose.ui.graphics.Path().apply {
                moveTo(p.x, p.y - 7f * d); lineTo(p.x + 6f * d, p.y); lineTo(p.x, p.y + 7f * d); lineTo(p.x - 6f * d, p.y); close()
            }
            drawPath(path, ink); drawPath(path, Color(0xFFB0E0FF), style = androidx.compose.ui.graphics.drawscope.Stroke(2f * d))
        }
        else -> drawCircle(Color(0xFFB0E0FF), 4f * d, p)
    }
}

/** Keşif bulutu maskesi: keşfedilmemiş ve bölgenin dışında kalan hücre opak (yumuşak kenar için küçük bitmap büyütülerek çizilir). */
fun fogMask(fog: JSONObject, area: MapArea? = null, mapPx: Float = 1f): ImageBitmap? {
    val n = fog.optInt("n")
    val rows = fog.optJSONArray("rows") ?: return null
    if (n <= 0) return null
    val px = IntArray(n * n)
    for (y in 0 until n) {
        // satır: 16 onaltılık hane = 64 hücre; kelimeler yüksekten alçağa (V8: 2 kelime, V11: 3 kelime)
        val row = rows.optString(y, "0")
        val words = (row.length + 15) / 16
        val w = LongArray(words) { k ->
            val end = row.length - k * 16
            java.lang.Long.parseUnsignedLong(row.substring(maxOf(0, end - 16), end), 16)
        }
        for (x in 0 until n) {
            val bit = w.getOrElse(x / 64) { 0L } ushr (x % 64) and 1L
            val inside = area == null || area.contains((x + 0.5f) * mapPx / n, (y + 0.5f) * mapPx / n)
            px[y * n + x] = if (bit == 1L && inside) 0 else 0xFF000000.toInt()
        }
    }
    return Bitmap.createBitmap(px, n, n, Bitmap.Config.ARGB_8888).asImageBitmap()
}

/** Dünya haritası: iki parmakla yakınlaştır, sürükleyerek kaydır; keşfedilmemiş yerler bulutlu. */
@Composable
fun WorldMapScreen(close: () -> Unit) {
    val img = remember { WorldMapImage.get() }
    val hud = remember { GameSession.hud() }
    val w = remember { GameSession.world() }
    val fog = remember {
        val areas = mapAreas(w)
        fogMask(GameSession.ui("fog"), areas.getOrNull(areaIndexAt(areas, hud[Native.PX], hud[Native.PY])), w.optDouble("map_px", 23040.0).toFloat())
    }
    val prof = remember { GameSession.ui("profile") }
    val marks = remember {
        val ar = GameSession.ui("areas")
        mapMarks(w, GameSession.ui("quests")) + baseMarks(GameSession.ui("bases")) + titanMark(ar) + merchantMarks(ar)
    }
    androidx.compose.runtime.LaunchedEffect(Unit) { com.zenvex.online.game.Bases.refresh() }
    // bölge haritası henüz çiziliyorsa hazır olunca hemen gösterilir (açılış anındaki değere takılı kalmaz)
    val region by androidx.compose.runtime.produceState(com.zenvex.online.game.RegionMap.snap) {
        while (true) { value = com.zenvex.online.game.RegionMap.snap; kotlinx.coroutines.delay(300) }
    }
    WorldMapView(img, fog, w, hud[Native.PX], hud[Native.PY], prof.optInt("level", 1), marks, close, region = region)
}

/** V12.1: Titan her 15 dakikada başka bir bölgede; bu dilimde öldürülmediyse yeri ve kalan süresi */
fun titanMark(areas: JSONObject): List<MapMark> {
    val t = areas.optJSONObject("titan") ?: return emptyList()
    if (t.optBoolean("dead")) return emptyList()
    val left = t.optDouble("left").toInt()
    return listOf(MapMark(t.optDouble("x").toFloat(), t.optDouble("y").toFloat(), 2, "Titan", "${left / 60}:${"%02d".format(left % 60)} Sonra Başka Bölgeye Geçer"))
}

/** V12.2 gezgin tüccar Marco'nun kamyoneti (park ettiyse alışveriş açık) */
fun merchantMarks(areas: JSONObject): List<MapMark> {
    val a = areas.optJSONArray("merchant") ?: return emptyList()
    return (0 until a.length()).map { i ->
        val o = a.getJSONObject(i)
        MapMark(o.optDouble("x").toFloat(), o.optDouble("y").toFloat(), MK_MERCHANT, "Gezgin Tüccar Marco",
            if (o.optBoolean("parked")) "Park Etti: Alışveriş Açık" else "Yolda, Birazdan Park Eder")
    }
}

/** Keşfedilen devlet üsleri: sahip, ödül, kalan süre (dokununca kart). */
fun baseMarks(b: JSONObject): List<MapMark> {
    val out = ArrayList<MapMark>()
    val list = b.optJSONArray("bases") ?: return out
    for (i in 0 until list.length()) {
        val o = list.getJSONObject(i)
        if (!o.optBoolean("found")) continue
        val left = o.optDouble("left", -1.0)
        val time = if (left >= 0) " · ${(left / 60).toInt()}:${"%02d".format((left % 60).toInt())} Kaldı" else ""
        val mine = o.optBoolean("mine")
        val owner = if (mine) "Klanının Üssü" else "Sahibi: ${o.optString("owner")}"
        val col = when { mine -> 0xFF60E080.toInt(); o.optLong("clan") == 0L -> 0xFF6E7A3E.toInt(); else -> 0xFF000000.toInt() or (o.optInt("color") and 0xFFFFFF) }
        val reward = if (o.optString("reward").isNotEmpty()) "Ödül: ${o.optString("reward")} ×${o.optInt("n", 1)}$time" else "Ödül Bilgisi Bekleniyor"
        // rozet: devlet (yeşil yıldız), kendi klanın (kalkan), başka klan (çapraz tüfek)
        val icon = when { mine -> "map_clan"; o.optLong("clan") == 0L -> "map_gov"; else -> "map_war" }
        out += MapMark(o.getDouble("x").toFloat(), o.getDouble("y").toFloat(), 5, "${o.optString("name")} · Sv ${o.optInt("level")}",
            "$owner\n$reward" + if (o.optLong("clan") == 0L) "\nDevlet Üssü Ödül Vermez; Klanla Ele Geçir" else "\nKlana Dakikada 15 Tecrübe", col, icon)
    }
    return out
}

/** Görev hedefleri ve yer imleri. V15: haritadan ışınlanma (eski karakol seyahati) kalktı; bölgeler arası yalnız Büyücü Aldric. */
fun mapMarks(w: JSONObject, quests: JSONObject): List<MapMark> {
    val out = ArrayList<MapMark>()
    val st = quests.optJSONArray("story") ?: JSONArray()
    for (i in 0 until st.length()) {
        val q = st.getJSONObject(i)
        if (q.has("x")) out += MapMark(q.getDouble("x").toFloat(), q.getDouble("y").toFloat(), 3,
            if (q.optBoolean("ready")) "${q.optString("title")} · Teslim: ${q.optString("giver")}" else q.optString("title"))
    }
    for (n in w.optJSONArray("npcs").let { it ?: JSONArray() }.let { a -> (0 until a.length()).map { a.getJSONArray(it) } }) {
        out += MapMark(n.getDouble(2).toFloat(), n.getDouble(3).toFloat(), MK_NPC, n.getString(0), n.getString(1))
    }
    // V21: bir NPC'nin durduğu yerde yer sembolü çizilmez (NPC sembolü kalır); NPC olmayan yerlerde yer sembolü kalır
    val npcs = out.filter { it.kind == MK_NPC }
    for (l in w.optJSONArray("landmarks").let { it ?: JSONArray() }.let { a -> (0 until a.length()).map { a.getJSONArray(it) } }) {
        val lx = l.getDouble(1).toFloat(); val ly = l.getDouble(2).toFloat()
        if (npcs.any { kotlin.math.hypot((it.x - lx).toDouble(), (it.y - ly).toDouble()) < 10 * 64.0 }) continue
        out += MapMark(lx, ly, 4, l.getString(0), icon = if (l.getString(0).let { it.endsWith("Gölü") || it.endsWith("Şelale") }) "map_lake" else "")
    }
    return out
}

@Composable
internal fun WorldMapView(
    img: ImageBitmap?, fog: ImageBitmap?, w: JSONObject, meX: Float, meY: Float, level: Int, allMarks: List<MapMark>,
    close: () -> Unit, initialPick: MapMark? = null, region: com.zenvex.online.game.RegionMap.Snap? = null,
) {
    val mapPx = w.optDouble("map_px", 23040.0).toFloat()
    // harita yalnız bulunulan bölgeyi gösterir ve ekranı hep doldurur: bölgenin dışı ve kenarı hiç görünmez
    val areas = remember(w) { mapAreas(w) }
    val here = remember(areas) { areaIndexAt(areas, meX, meY) }
    val area = areas.getOrNull(here)
    val bx0 = area?.rects?.minOf { it[0] } ?: 0f; val by0 = area?.rects?.minOf { it[1] } ?: 0f
    val bx1 = area?.rects?.maxOf { it[2] } ?: mapPx; val by1 = area?.rects?.maxOf { it[3] } ?: mapPx
    // bulutun altındaki karakter ve yer adları saklanır; görev hedefi ile titan bilinir
    val marks = remember(allMarks, areas, fog) {
        val veil = fog?.asAndroidBitmap()
        fun hidden(m: MapMark) = veil != null && (m.kind == MK_PLACE || m.kind == MK_NPC) &&
            veil.getPixel((m.x / mapPx * veil.width).toInt().coerceIn(0, veil.width - 1), (m.y / mapPx * veil.height).toInt().coerceIn(0, veil.height - 1)) != 0
        allMarks.filter { (area == null || areaIndexAt(areas, it.x, it.y) == here) && !hidden(it) }
    }
    var view by remember { mutableStateOf(IntSize.Zero) }
    // kamera: dünya pikseli cinsinden merkez + ekran pikseli/dünya pikseli ölçeği
    var zoom by remember { mutableFloatStateOf(0f) }
    var cx by remember { mutableFloatStateOf(meX) }
    var cy by remember { mutableFloatStateOf(meY) }
    var showLegend by remember { mutableStateOf(false) }
    // bulutların ekrandaki yeri: harita sürüklenince birlikte kayar, yakınlaşınca ve zamanla hiç kıpırdamaz
    var sky by remember { mutableStateOf(Offset.Zero) }
    val rimg = remember(region, here) { region?.takeIf { it.area == here }?.let { it to it.bmp.asImageBitmap() } }
    // parmak durunca bakılan yer ekran çözünürlüğünde yeniden çizilir; kenar payı sayesinde küçük kaydırmalarda da keskin kalır
    var fine by remember { mutableStateOf<Pair<com.zenvex.online.game.RegionMap.Snap, ImageBitmap>?>(null) }
    androidx.compose.runtime.LaunchedEffect(region, zoom, cx, cy, view) {
        if (region?.area != here || zoom == 0f) return@LaunchedEffect
        kotlinx.coroutines.delay(220)
        val hw = view.width / 2f / zoom; val hh = view.height / 2f / zoom
        val f = fine?.first
        fun inside() = f != null && f.x0 <= max(bx0, cx - hw) && f.y0 <= max(by0, cy - hh) &&
            f.x0 + f.bmp.width * f.step >= min(bx1, cx + hw) - f.step * 2 && f.y0 + f.bmp.height * f.step >= min(by1, cy + hh) - f.step * 2
        if (inside() && abs(f!!.step * zoom - 1f) < 0.35f) return@LaunchedEffect
        val made = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
            runCatching { com.zenvex.online.game.RegionMap.detail(here, max(bx0, cx - hw * 1.25f), max(by0, cy - hh * 1.25f), min(bx1, cx + hw * 1.25f), min(by1, cy + hh * 1.25f), 1f / zoom) }.getOrNull()
        }
        if (made != null) fine = made to made.bmp.asImageBitmap()
    }
    var picked by remember { mutableStateOf(initialPick) }
    val t = rememberTime()
    val ctx = androidx.compose.ui.platform.LocalContext.current
    // V19: bölge dışı oyundaki gibi bulut denizi dokusu (Interface/cloud_tile)
    val cloudSea = remember { UiArt.image(ctx, "cloud_tile") }
    val label = remember { android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply { textAlign = android.graphics.Paint.Align.CENTER; typeface = android.graphics.Typeface.DEFAULT_BOLD } }
    val badges = remember { (MARK_ART.values + listOf("map_gov", "map_clan", "map_war", "map_lake", "map_home")).associateWith { UiArt.image(ctx, it) } }
    fun minZoom() = if (view.width == 0) 0.02f else max(view.width / (bx1 - bx0), view.height / (by1 - by0))
    fun clampCam() {
        val z = zoom
        val hw = view.width / 2f / z; val hh = view.height / 2f / z
        cx = if (hw * 2 >= bx1 - bx0) (bx0 + bx1) / 2 else cx.coerceIn(bx0 + hw, bx1 - hw)
        cy = if (hh * 2 >= by1 - by0) (by0 + by1) / 2 else cy.coerceIn(by0 + hh, by1 - hh)
    }
    Box(Modifier.fillMaxSize().background(Color(0xFF1A2414)).onSizeChanged {
        view = it
        if (zoom == 0f) zoom = (minZoom() * 2.5f).coerceAtMost(0.6f)
        clampCam()
    }) {
        Canvas(
            Modifier.fillMaxSize()
                .pointerInput(Unit) {
                    detectTransformGestures { centroid, pan, gz, _ ->
                        val old = zoom; val fromX = cx; val fromY = cy
                        val nz = (zoom * gz).coerceIn(minZoom(), 0.6f)
                        // parmakların altındaki nokta yerinde kalsın
                        val wx = cx + (centroid.x - view.width / 2f) / old
                        val wy = cy + (centroid.y - view.height / 2f) / old
                        zoom = nz
                        cx = wx - (centroid.x - view.width / 2f) / nz - pan.x / nz
                        cy = wy - (centroid.y - view.height / 2f) / nz - pan.y / nz
                        clampCam()
                        if (nz == old) sky += Offset((fromX - cx) * nz, (fromY - cy) * nz)
                    }
                }
                .pointerInput(marks) {
                    detectTapGestures { p ->
                        val z = zoom
                        picked = marks.minByOrNull { m ->
                            val sx = (m.x - cx) * z + view.width / 2f; val sy = (m.y - cy) * z + view.height / 2f
                            (sx - p.x) * (sx - p.x) + (sy - p.y) * (sy - p.y)
                        }?.takeIf { m ->
                            val sx = (m.x - cx) * z + view.width / 2f; val sy = (m.y - cy) * z + view.height / 2f
                            (sx - p.x) * (sx - p.x) + (sy - p.y) * (sy - p.y) < (40.dp.toPx() * 40.dp.toPx())
                        }
                    }
                },
        ) {
            val z = zoom
            if (z == 0f) return@Canvas
            val ox = size.width / 2f - cx * z
            val oy = size.height / 2f - cy * z
            fun at(x: Float, y: Float) = Offset(ox + x * z, oy + y * z)
            // V15: bölgenin gerçek küçültülmüş görüntüsü (yoksa eski renkli harita)
            if (rimg != null) {
                for ((rs, bi) in listOfNotNull(rimg, fine)) {
                    val tl = at(rs.x0, rs.y0)
                    drawImage(bi, IntOffset.Zero, IntSize(bi.width, bi.height), IntOffset(tl.x.toInt(), tl.y.toInt()),
                        IntSize((bi.width * rs.step * z).toInt(), (bi.height * rs.step * z).toInt()), filterQuality = FilterQuality.Low)
                }
            } else if (img != null) {
                val k = mapPx / img.width * z
                drawImage(img, IntOffset.Zero, IntSize(img.width, img.height), IntOffset(ox.toInt(), oy.toInt()),
                    IntSize((img.width * k).toInt(), (img.height * k).toInt()), filterQuality = FilterQuality.Low) // ayrıntılısı hazırlanırken yumuşak taslak
            }
            if (fog != null && cloudSea != null) drawClouds(fog, ox, oy, mapPx * z, cloudSea, sky)
            // işaretler
            for (m in marks) {
                val p = at(m.x, m.y)
                when (m.kind) {
                    MK_BASE -> {
                        val s = 9.dp.toPx()
                        val b = badges[m.icon]
                        if (b != null) {
                            // klan rengi halkası (başka klanın üssü), rozet en yakın komşu ile büyütülür
                            val r = 15.dp.toPx()
                            if (m.icon == "map_war") drawCircle(Color(m.color), r + 3.dp.toPx(), p)
                            drawImage(b, IntOffset.Zero, IntSize(b.width, b.height), IntOffset((p.x - r).toInt(), (p.y - r).toInt()),
                                IntSize((2 * r).toInt(), (2 * r).toInt()), filterQuality = filterFor(2 * r / b.width))
                            continue
                        }
                        drawRect(Color(0xFF15140F), Offset(p.x - s - 2, p.y - s - 2), Size(2 * s + 4, 2 * s + 4))
                        drawRect(Color(m.color), Offset(p.x - s, p.y - s), Size(2 * s, 2 * s))
                        drawRect(Color(0x80FFFFFF), Offset(p.x - s * 0.35f, p.y - s * 0.35f), Size(s * 0.7f, s * 0.7f))
                    }
                    else -> {
                        val b = badges[m.icon.ifEmpty { MARK_ART[m.kind].orEmpty() }]
                        if (b == null) drawMarkIcon(m.kind, p, t) else {
                            val r = (if (m.kind == MK_QUEST) 15f + 1.5f * sin(t * 4f) else 13f).dp.toPx()
                            if (m.kind == MK_QUEST) drawCircle(Color(0x50FFB040), r * 1.35f, p)
                            drawArt(b, p.x - r, p.y - r, 2 * r, 2 * r, fq = filterFor(2 * r / b.width))
                        }
                    }
                }
            }
            // etiketler: karakter, yer, titan ve tüccar adları işaretin altında (çakışanlar atlanır)
            drawMarkLabels(marks, ::at, label)
            val me = at(meX, meY)
            drawCircle(Color(0x553A8AFF), 16.dp.toPx() * (1f + 0.2f * sin(t * 3f)), me)
            drawCircle(Color.White, 8.dp.toPx(), me)
            drawCircle(Color(0xFF3A8AFF), 5.5f.dp.toPx(), me)
        }
        // üst şerit
        Row(Modifier.align(Alignment.TopStart).padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            PxIcon("close", size = 44.dp) { close() }
            Spacer(Modifier.width(10.dp))
            Column {
                PT(area?.name ?: "Dünya Haritası", 24.sp, Px.Orange, outline = true)
            }
        }
        Row(Modifier.align(Alignment.TopEnd).padding(12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PxIcon("pin", size = 44.dp) { cx = meX; cy = meY; clampCam() }
            PxIcon("plus", size = 44.dp) { zoom = (zoom * 1.6f).coerceIn(minZoom(), 0.6f); clampCam() }
            PxIcon("minus", size = 44.dp) { zoom = (zoom / 1.6f).coerceIn(minZoom(), 0.6f); clampCam() }
        }
        // V15 lejant: haritadaki işaretlerin aynısı, bu bölgedeki sayılarıyla; dokununca daralır
        MapLegend(marks, showLegend, t, Modifier.align(Alignment.BottomStart).padding(12.dp)) { showLegend = !showLegend }
        picked?.let { m ->
            if (m.kind == 5) {
                // üs kartı: V8 tehlike şeritli askeri panel + rozet
                Row(Modifier.align(Alignment.BottomCenter).padding(bottom = 56.dp).metalFrame()
                    .padding(horizontal = 18.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (m.icon.isNotEmpty()) { ArtImage(m.icon, Modifier.size(44.dp)); Spacer(Modifier.width(10.dp)) }
                    Column {
                        PT(m.label, 18.sp, Px.Text, outline = true)
                        for (l in m.sub.split('\n').filter { it.isNotEmpty() }) PT(l, 14.sp, Px.Clan, maxLines = 2)
                    }
                }
            } else PxPanel(Modifier.align(Alignment.BottomCenter).padding(bottom = 60.dp), color = Color(0xE02B2B26), pad = 10.dp) {
                PT(m.label.ifEmpty { "İşaret" }, 18.sp, Px.Text)
                for (l in m.sub.split('\n').filter { it.isNotEmpty() }) PT(l, 14.sp, Px.Sub, maxLines = 2)
            }
        }
    }
}

/** Harita etiketleri: ad koyu çerçeveli beyaz yazı; önceki etiketle çakışan atlanır */
private fun DrawScope.drawMarkLabels(marks: List<MapMark>, at: (Float, Float) -> Offset, paint: android.graphics.Paint) {
    val d = density
    paint.textSize = 11f * d
    val placed = ArrayList<androidx.compose.ui.geometry.Rect>()
    drawIntoCanvas { cv ->
        for (m in marks.sortedBy { when (it.kind) { MK_TITAN -> 0; MK_NPC -> 1; MK_PLACE -> 2; MK_MERCHANT -> 3; else -> 9 } }) {
            if (m.kind != MK_TITAN && m.kind != MK_NPC && m.kind != MK_PLACE && m.kind != MK_MERCHANT) continue
            val text = com.zenvex.online.game.I18n.t(m.label.ifEmpty { continue })
            val p = at(m.x, m.y)
            if (p.x < -60f || p.y < -20f || p.x > size.width + 60f || p.y > size.height + 20f) continue
            val w = paint.measureText(text)
            val r = androidx.compose.ui.geometry.Rect(p.x - w / 2 - 3 * d, p.y + 10 * d, p.x + w / 2 + 3 * d, p.y + 24 * d)
            if (placed.any { it.overlaps(r) }) continue
            placed += r
            paint.style = android.graphics.Paint.Style.STROKE; paint.strokeWidth = 3f * d; paint.color = 0xE015140F.toInt()
            cv.nativeCanvas.drawText(text, p.x, p.y + 21 * d, paint)
            paint.style = android.graphics.Paint.Style.FILL; paint.color = 0xFFF4EEDC.toInt()
            cv.nativeCanvas.drawText(text, p.x, p.y + 21 * d, paint)
        }
    }
}

/** Lejant: başlık şeridi + işaret satırları (simge haritadaki fırçayla çizilir, sağda bu bölgedeki adet) */
@Composable
private fun MapLegend(marks: List<MapMark>, open: Boolean, t: Float, modifier: Modifier, toggle: () -> Unit) {
    val rows = listOf(
        Triple(-1, "Sen", 1), Triple(MK_QUEST, "Görev Hedefi", marks.count { it.kind == MK_QUEST }),
        Triple(MK_TITAN, "Titan", marks.count { it.kind == MK_TITAN }), Triple(MK_MERCHANT, "Gezgin Tüccar", marks.count { it.kind == MK_MERCHANT }),
        Triple(MK_NPC, "Karakter", marks.count { it.kind == MK_NPC }),
        Triple(MK_PLACE, "Önemli Yer", marks.count { it.kind == MK_PLACE }),
    )
    val bases = listOf("map_gov" to "Devlet Üssü", "map_clan" to "Klanının Üssü", "map_war" to "Rakip Klan Üssü").take(if (Mode.online) 3 else 2)
    Column(modifier.width(224.dp).metalFrame().padding(horizontal = 14.dp, vertical = 10.dp)) {
        Row(Modifier.fillMaxWidth().clickable { toggle() }, verticalAlignment = Alignment.CenterVertically) {
            Icon("map", 16.dp, Px.Clan); Spacer(Modifier.width(6.dp))
            PT("Haritadaki İşaretler", 14.sp, Px.Clan, Modifier.weight(1f))
            PT(if (open) "▾" else "▸", 14.sp, Px.Sub)
        }
        AnimatedVisibility(open) {
            Column(Modifier.padding(top = 4.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                for ((kind, label, n) in rows) {
                    if (kind >= 0 && n == 0) continue
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        val art = MARK_ART[kind]
                        if (art != null) ArtImage(art, Modifier.size(22.dp)) else Canvas(Modifier.size(22.dp)) {
                            val c = Offset(size.width / 2, size.height / 2)
                            if (kind < 0) { drawCircle(Color.White, 6.dp.toPx(), c); drawCircle(Color(0xFF3A8AFF), 4.dp.toPx(), c) }
                            else drawMarkIcon(kind, c, t, 0.8f)
                        }
                        Spacer(Modifier.width(6.dp))
                        PT(label, 12.sp, Px.Text, Modifier.weight(1f))
                        if (kind >= 0) PT("$n", 12.sp, Px.Sub)
                    }
                }
                for ((art, label) in bases) {
                    val n = marks.count { it.kind == MK_BASE && it.icon == art }
                    if (n == 0) continue
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        ArtImage(art, Modifier.size(22.dp)); Spacer(Modifier.width(6.dp))
                        PT(label, 12.sp, Px.Text, Modifier.weight(1f)); PT("$n", 12.sp, Px.Sub)
                    }
                }
            }
        }
    }
}

/** Keşfedilmemiş yerlerin bulutu. Karo ekranda hep aynı boydadır; yalnız açıklıklar haritayla birlikte büyür. Altına düşen gölge kalınlık verir. */
private fun DrawScope.drawClouds(fog: ImageBitmap, ox: Float, oy: Float, side: Float, sea: ImageBitmap, sky: Offset) {
    val whole = IntSize(side.toInt(), side.toInt()); val from = IntSize(fog.width, fog.height)
    for ((k, a) in listOf(5f to 0.22f, 11f to 0.20f))
        drawImage(fog, IntOffset.Zero, from, IntOffset((ox + k * 0.7f * density).toInt(), (oy + k * density).toInt()), whole, alpha = a, filterQuality = FilterQuality.High)
    drawContext.canvas.saveLayer(androidx.compose.ui.geometry.Rect(0f, 0f, size.width, size.height), androidx.compose.ui.graphics.Paint())
    val tile = 300.dp.toPx().toInt()
    val sx = Math.floorMod(sky.x.toInt(), tile) - tile; val sy = Math.floorMod(sky.y.toInt(), tile) - tile
    for (y in sy until size.height.toInt() step tile) for (x in sx until size.width.toInt() step tile)
        drawImage(sea, IntOffset.Zero, IntSize(sea.width, sea.height), IntOffset(x, y), IntSize(tile, tile), filterQuality = FilterQuality.Low)
    // maske: keşfedilmemiş hücreler kalır (yumuşak geçiş için büyütmede süzme)
    drawImage(fog, IntOffset.Zero, from, IntOffset(ox.toInt(), oy.toInt()), whole, blendMode = BlendMode.DstIn, filterQuality = FilterQuality.High)
    drawContext.canvas.restore()
}

/** Bölge renkleri (haritada dolgu ve kenar) */
private val AREA_COLOR = mapOf(
    "forest" to 0xFF5AA040, "city" to 0xFFA8A8B8, "burnt" to 0xFFE0702A, "desert" to 0xFFE8C068, "bswamp" to 0xFF7A9A4A,
    "military" to 0xFF8A9A5A, "harbor" to 0xFF9AD8F8, "front" to 0xFFE04A3A, "home" to 0xFFC080FF,
)

/** Büyücü haritası (oyunda): bölgeler Rust'tan, eşya adları dünya tablosundan; ışınlanma komutu `wizard_tp`. */
@Composable
fun WizardMapScreen(close: () -> Unit) {
    // bekleme süresi ve altın canlı: veri yarım saniyede bir yenilenir (eskiden açılışta bir kez okunuyor, süre donuyordu)
    var tick by remember { androidx.compose.runtime.mutableIntStateOf(0) }
    androidx.compose.runtime.LaunchedEffect(Unit) { while (true) { kotlinx.coroutines.delay(500); tick++ } }
    val data = remember(tick) { GameSession.ui("areas") }
    // öğretici "Işınlan": önce Kişisel Üssüm, oradan Başlangıç Ormanı işaretlenir
    val tut = remember(tick) {
        if (Tut.step() != "g6c") null else {
            val a = data.optJSONArray("areas")
            val hereId = a?.optJSONObject(data.optInt("here", 0))?.optString("id")
            if (hereId == "home") "forest" else "home"
        }
    }
    val items = remember { itemNames(GameSession.world()) }
    val img = remember { WorldMapImage.get() }
    WizardMapView(data, items, img, close, tutTarget = tut) { id ->
        val r = GameSession.cmd("wizard_tp", "to" to id)
        Toaster.show(r.msg, r.ok)
        if (r.ok) close()
    }
}

/** Eşya kimliği → (ad, nadirlik) */
fun itemNames(w: JSONObject): Map<String, Pair<String, Int>> {
    val a = w.optJSONArray("items") ?: return emptyMap()
    return (0 until a.length()).associate { val e = a.getJSONArray(it); e.getString(0) to (e.getString(1) to e.optInt(2)) }
}

/** Aldric'in haritasında adaların yeri: (sütun, satır) — 4×2 ızgara */
private val ISLAND_SLOT = mapOf(
    "forest" to (0 to 0), "city" to (1 to 0), "burnt" to (2 to 0), "desert" to (3 to 0),
    "bswamp" to (0 to 1), "harbor" to (1 to 1), "front" to (2 to 1), "home" to (3 to 1),
)

/**
 * Piksel kilit (12×12 ızgara): demir halka, altın gövde, anahtar deliği; hafif nefes alır.
 * Kilitli adanın ortasında çizilir.
 */
private val LOCK_PX = listOf(
    "....XXXX....", "...X....X...", "..X......X..", "..X......X..", "..X......X..",
    ".BBBBBBBBBB.", ".BGGGGGGGGB.", ".BGGG..GGGB.", ".BGGG..GGGB.", ".BGGGG.GGGB.", ".BGGGGGGGGB.", ".BBBBBBBBBB.",
)

private fun androidx.compose.ui.graphics.drawscope.DrawScope.pixelLock(c: Offset, size: Float, t: Float) {
    val k = 1f + 0.04f * sin(t * 2.4f)
    val px = size * 2f / 12f * k
    val x0 = c.x - px * 6f; val y0 = c.y - px * 6f
    // gölge ve parıltı
    drawCircle(Color(0x66FFC85A), size * 1.1f * k, c)
    for ((r, row) in LOCK_PX.withIndex()) for ((q, ch) in row.withIndex()) {
        val col = when (ch) { 'X' -> Color(0xFFB8C0CC); 'B' -> Color(0xFF3A2406); 'G' -> if (r < 7) Color(0xFFFFD86A) else Color(0xFFE0A830); else -> continue }
        drawRect(Color(0xFF0C0810), Offset(x0 + q * px + px * 0.25f, y0 + r * px + px * 0.25f), Size(px, px))
        drawRect(col, Offset(x0 + q * px, y0 + r * px), Size(px + 0.5f, px + 0.5f))
    }
}

/** Arka plan yıldızları (sabit): x, y (0-1), boy */
private val STARS = java.util.Random(11).let { r -> List(70) { floatArrayOf(r.nextFloat(), r.nextFloat(), 0.6f + r.nextFloat() * 1.4f) } }

/**
 * Büyücü Aldric'in haritası: her bölge ayrı bir harita olduğu için karanlık büyülü boşlukta süzülen **ayrı adalar**
 * olarak görünür (4×2). Adaya dokununca sağda kartı açılır: önerilen seviye, gereken seviye, yaratıklar, çıkan eşyalar,
 * ücret ve "Işınlan". Kilitli ada kararır, bulunulan adada mavi işaret, Titan'ın adasında kırmızı rozet.
 * Görseller: Interface/island_<kimlik>.png (saydam zeminli ada) ve wizard_bg.png (boşluk); yoksa adalar bölgenin kendi
 * piksel haritasından bir kesitle, boşluk yıldızlarla kodla çizilir.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun WizardMapView(data: JSONObject, items: Map<String, Pair<String, Int>>, worldImg: ImageBitmap?, close: () -> Unit, initial: Int = -1,
                           tutTarget: String? = null, teleport: (String) -> Unit) {
    val tutR = remember { androidx.compose.runtime.mutableStateMapOf<String, androidx.compose.ui.geometry.Rect>() }
    val ctx = LocalContext.current
    val areas = remember(data) { data.optJSONArray("areas") ?: JSONArray() }
    val ids = remember(areas) { List(areas.length()) { areas.getJSONObject(it).optString("id") } }
    val islandArt = remember(ids) { ids.map { UiArt.image(ctx, "island_$it") } }
    val bgArt = remember { UiArt.image(ctx, "wizard_bg") }
    val here = data.optInt("here", 0)
    var sel by remember { mutableStateOf(if (initial >= 0) initial else -1) }
    val t = rememberTime()
    // bölgenin harita kesiti (görsel yoksa): en büyük dikdörtgeninin ortasından kare
    val crops = remember(areas, worldImg) {
        List(areas.length()) { i ->
            val rs = areas.getJSONObject(i).optJSONArray("rects") ?: JSONArray()
            val r = (0 until rs.length()).map { k -> rs.getJSONArray(k) }.maxByOrNull { (it.getDouble(2) - it.getDouble(0)) * (it.getDouble(3) - it.getDouble(1)) }
            if (r == null || worldImg == null) null else {
                val k = worldImg.width / 57600f
                val (x0, y0, x1, y1) = List(4) { r.getDouble(it).toFloat() * k }
                val side = min(x1 - x0, y1 - y0)
                IntOffset(((x0 + x1 - side) / 2).toInt(), ((y0 + y1 - side) / 2).toInt()) to IntSize(side.toInt().coerceAtLeast(1), side.toInt().coerceAtLeast(1))
            }
        }
    }

    Box(Modifier.fillMaxSize().background(Brush.radialGradient(listOf(Color(0xFF2A1E3A), Color(0xFF0B0812))))) {
        Row(Modifier.fillMaxSize().padding(10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            // ---- adalar
            BoxWithConstraints(Modifier.weight(1f).fillMaxHeight()) {
                val d = LocalDensity.current
                val wPx = with(d) { maxWidth.toPx() }; val hPx = with(d) { maxHeight.toPx() }
                val cw = wPx / 4f; val ch = hPx / 2f
                val s = min(cw, ch * 0.72f) * 0.8f
                // adanın merkezi (tek sütunlar biraz aşağıda: dağınık görünsün)
                fun center(i: Int): Offset {
                    val (c, r) = ISLAND_SLOT[ids[i]] ?: ((i % 4) to (i / 4))
                    return Offset(cw * (c + 0.5f), ch * (r + 0.42f) + (if (c % 2 == 1) ch * 0.06f else -ch * 0.02f))
                }
                Canvas(Modifier.fillMaxSize().pointerInput(ids) {
                    detectTapGestures { p ->
                        ids.indices.firstOrNull { i -> val c = center(i); kotlin.math.abs(p.x - c.x) < s * 0.6f && kotlin.math.abs(p.y - c.y) < s * 0.7f }?.let { sel = it }
                    }
                }) {
                    // boşluk: görsel ya da yıldızlar
                    if (bgArt != null) {
                        val k = maxOf(size.width / bgArt.width, size.height / bgArt.height)
                        val sw = (size.width / k).toInt(); val sh = (size.height / k).toInt()
                        drawImage(bgArt, IntOffset((bgArt.width - sw) / 2, (bgArt.height - sh) / 2), IntSize(sw, sh), IntOffset.Zero,
                            IntSize(size.width.toInt(), size.height.toInt()), filterQuality = FilterQuality.Medium)
                    } else for ((k, st) in STARS.withIndex()) {
                        val tw = 0.45f + 0.55f * (0.5f + 0.5f * sin(t * (0.8f + k % 5 * 0.3f) + k))
                        drawCircle(Color(0xFFE8D8FF).copy(alpha = 0.55f * tw), st[2].dp.toPx(), Offset(st[0] * size.width, st[1] * size.height))
                    }
                    // adalar arası ışık iplikleri (ızgara komşuları)
                    for (i in ids.indices) for (j in ids.indices) {
                        if (j <= i) continue
                        val (ci, ri) = ISLAND_SLOT[ids[i]] ?: continue; val (cj, rj) = ISLAND_SLOT[ids[j]] ?: continue
                        if (kotlin.math.abs(ci - cj) + kotlin.math.abs(ri - rj) != 1) continue
                        val a = center(i); val b = center(j)
                        drawLine(Color(0xFFB080FF).copy(alpha = 0.18f + 0.1f * sin(t * 2f + i + j)), a, b, 1.5f.dp.toPx(),
                            pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 7.dp.toPx()), -t * 30f))
                    }
                    for (i in ids.indices) {
                        val a = areas.getJSONObject(i)
                        val col = Color(AREA_COLOR[ids[i]] ?: 0xFFCCCCCC)
                        val open = a.optBoolean("open")
                        val c = center(i) + Offset(0f, sin(t * 1.1f + i * 1.7f) * 3.dp.toPx())
                        val half = s / 2f
                        // altında büyü halkası
                        drawOval(Brush.radialGradient(listOf(Color(0xFFB080FF).copy(alpha = if (i == sel) 0.6f else 0.3f), Color.Transparent),
                            Offset(c.x, c.y + half * 1.05f), half * 1.1f), Offset(c.x - half * 1.1f, c.y + half * 0.8f), Size(half * 2.2f, half * 0.5f))
                        val art = islandArt[i]
                        if (art != null) {
                            val k = min(s * 1.25f / art.width, s * 1.25f / art.height)
                            val dw = art.width * k; val dh = art.height * k
                            drawImage(art, IntOffset.Zero, IntSize(art.width, art.height), IntOffset((c.x - dw / 2).toInt(), (c.y - dh / 2).toInt()),
                                IntSize(dw.toInt(), dh.toInt()), filterQuality = FilterQuality.Medium)
                            // V15: gidilemeyen ada adanın kendi silüetiyle kararır (yalnız piksellerine)
                            if (!open) drawImage(art, IntOffset.Zero, IntSize(art.width, art.height), IntOffset((c.x - dw / 2).toInt(), (c.y - dh / 2).toInt()),
                                IntSize(dw.toInt(), dh.toInt()), filterQuality = FilterQuality.Medium,
                                colorFilter = androidx.compose.ui.graphics.ColorFilter.tint(Color(0xD0080610), androidx.compose.ui.graphics.BlendMode.SrcAtop))
                        } else {
                            // kayalık alt yüz (süzülen ada) + üstte bölgenin kendi haritası
                            val rock = androidx.compose.ui.graphics.Path().apply {
                                moveTo(c.x - half, c.y + half * 0.6f); lineTo(c.x + half, c.y + half * 0.6f)
                                lineTo(c.x + half * 0.55f, c.y + half * 1.05f); lineTo(c.x + half * 0.1f, c.y + half * 1.35f)
                                lineTo(c.x - half * 0.35f, c.y + half * 1.1f); lineTo(c.x - half * 0.7f, c.y + half * 0.95f); this.close()
                            }
                            drawPath(rock, Brush.verticalGradient(listOf(Color(0xFF5A4636), Color(0xFF241A14)), c.y + half * 0.6f, c.y + half * 1.35f))
                            val top = androidx.compose.ui.graphics.Path().apply {
                                addRoundRect(androidx.compose.ui.geometry.RoundRect(c.x - half, c.y - half * 0.8f, c.x + half, c.y + half * 0.75f,
                                    androidx.compose.ui.geometry.CornerRadius(half * 0.35f)))
                            }
                            val crop = crops[i]
                            clipPath(top) {
                                if (crop != null && worldImg != null) drawImage(worldImg, crop.first, crop.second,
                                    IntOffset((c.x - half).toInt(), (c.y - half * 0.8f).toInt()), IntSize(s.toInt(), (half * 1.55f).toInt()), filterQuality = FilterQuality.None)
                                else drawRect(col.copy(alpha = 0.5f))
                            }
                            drawPath(top, Color(0xFF120C18), style = Stroke(4.dp.toPx()))
                            drawPath(top, col.copy(alpha = 0.9f), style = Stroke(2.dp.toPx()))
                            if (!open) drawPath(top, Color(0xC0080610))
                        }
                        if (!open) pixelLock(c, half * 0.55f, t + i)
                        if (i == sel) drawRoundRect(Color(0xFFFFD860).copy(alpha = 0.7f + 0.3f * sin(t * 4f)), Offset(c.x - half - 4.dp.toPx(), c.y - half * 0.8f - 4.dp.toPx()),
                            Size(s + 8.dp.toPx(), half * 1.55f + 8.dp.toPx()), androidx.compose.ui.geometry.CornerRadius(half * 0.4f), style = Stroke(3.dp.toPx()))
                        if (i == here) {
                            drawCircle(Color(0x553A8AFF), 12.dp.toPx() * (1f + 0.25f * sin(t * 3f)), c)
                            drawCircle(Color.White, 6.dp.toPx(), c); drawCircle(Color(0xFF3A8AFF), 4.dp.toPx(), c)
                        }
                        if (a.optBoolean("titan")) {
                            val p = Offset(c.x + half * 0.75f, c.y - half * 0.65f)
                            drawCircle(Color(0x66FF2A1A), 14.dp.toPx() * (1f + 0.2f * sin(t * 5f)), p)
                            drawCircle(Color(0xFF120C18), 10.dp.toPx(), p); drawCircle(Color(0xFFE03A2A), 8.dp.toPx(), p)
                        }
                    }
                }
                // öğretici: gidilecek adanın kutusu
                (if (tutTarget == null) -1 else ids.indexOf(tutTarget)).takeIf { it >= 0 }?.let { i ->
                    val c = center(i)
                    androidx.compose.foundation.layout.Box(Modifier.offset { IntOffset((c.x - s / 2).toInt(), (c.y - s * 0.45f).toInt()) }
                        .size(with(d) { s.toDp() }, with(d) { (s * 0.9f).toDp() }).tutRect(tutR, "island"))
                }
                // ada adları (kilitliyse kilit ve seviye)
                for (i in ids.indices) {
                    val a = areas.getJSONObject(i)
                    val c = center(i)
                    val lw = cw * 0.96f
                    Column(Modifier.offset { IntOffset((c.x - lw / 2).toInt(), (c.y + s * 0.72f + with(d) { 4.dp.toPx() }).toInt()) }.width(with(d) { lw.toDp() }),
                        horizontalAlignment = Alignment.CenterHorizontally) {
                        val open = a.optBoolean("open")
                        PT(a.optString("name"), 13.sp, if (i == sel) Px.Clan else if (open) Px.Text else Px.Sub, outline = true)
                        if (!open) Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon("lock", 12.dp, Px.Sub); Spacer(Modifier.width(3.dp)); PT("Sv ${a.optInt("level")}", 12.sp, Color(0xFFE07060))
                        } else if (i == here) PT("Buradasın", 11.sp, Color(0xFF7AB8FF))
                        else if (a.optBoolean("titan")) PT("Titan Burada!", 11.sp, Color(0xFFFF5A4A))
                    }
                }
            }
            // ---- bölge kartı
            PxPanel(Modifier.width(330.dp).fillMaxHeight(), color = Color(0xF01A1622), pad = 12.dp) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    PT("Aldric'in Haritası", 20.sp, Color(0xFFC8A0FF), Modifier.weight(1f), outline = true)
                    PxIcon("close", size = 38.dp) { close() }
                }
                Spacer(Modifier.height(6.dp))
                val a = areas.optJSONObject(sel)
                if (a == null) {
                    PT("Bir bölgeye dokun: orada ne yaşadığını, ne düştüğünü ve kaçıncı seviyede gitmen gerektiğini söylerim.", 14.sp, Px.Sub, maxLines = 4)
                    Spacer(Modifier.height(8.dp))
                    PT("Her bölge ayrı bir diyar; aralarında yürünmez, kapımdan geçilir.", 13.sp, Px.Sub, maxLines = 3)
                } else AreaCard(a, sel == here, data.optInt("gold"), data.optDouble("cd", 0.0).toFloat(), data.optBoolean("near", true), items, tutR, teleport)
            }
        }
        if (tutTarget != null) {
            val ti = ids.indexOf(tutTarget)
            val name = areas.optJSONObject(ti)?.optString("name").orEmpty()
            val cd = data.optDouble("cd", 0.0)
            when {
                ti < 0 -> {}
                sel != ti -> TutLayer(listOf(TutTarget(tutR["island"], "$name'a Dokun", below = true)),
                    if (tutTarget == "home") "Parlayan Kişisel Üssüm adasına dokun: sağda kartı açılır." else "Şimdi parlayan Başlangıç Ormanı adasına dokun: oradan geri dönersin.",
                    cardStart = 12, cardEnd = 360)
                cd > 0 -> TutLayer(emptyList(), "Büyü toparlanıyor: süre bitince Işınlan düğmesi açılır.", cardStart = 12, cardEnd = 360)
                else -> TutLayer(listOf(TutTarget(tutR["tp"], "Işınlan'a Bas")), "Sağdaki Işınlan düğmesine bas.", cardStart = 12, cardEnd = 360)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun androidx.compose.foundation.layout.ColumnScope.AreaCard(
    a: JSONObject, here: Boolean, gold: Int, cd: Float, near: Boolean, items: Map<String, Pair<String, Int>>,
    tutR: MutableMap<String, androidx.compose.ui.geometry.Rect>, teleport: (String) -> Unit,
) {
    val id = a.optString("id")
    val open = a.optBoolean("open")
    val cost = a.optInt("cost")
    val rec = a.optJSONArray("rec")
    Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
        // bölge görseli (Interface/region_<id>.png, 3:1) varsa üstte
        RegionBanner("region_$id", Modifier.fillMaxWidth().height(100.dp))
        PT(a.optString("name"), 22.sp, Color(AREA_COLOR[id] ?: 0xFFE8E4D4), outline = true)
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (rec != null) PT("Önerilen Sv ${rec.optInt(0)}–${rec.optInt(1)}", 14.sp, Px.Level)
            Spacer(Modifier.width(10.dp))
            if (a.optBoolean("safe")) PT("Güvenli", 13.sp, Px.Name)
        }
        if (!open) PT("Işınlanmak İçin Sv ${a.optInt("level")} Gerekli", 13.sp, Color(0xFFE07060))
        Spacer(Modifier.height(4.dp))
        PT(a.optString("desc"), 13.sp, Px.Sub, maxLines = 5)
        val mobs = a.optJSONArray("mobs") ?: JSONArray()
        Spacer(Modifier.height(8.dp))
        PT(if (mobs.length() == 0) "Yaratık Yok" else "Yaratıklar", 15.sp, Px.Orange)
        for (i in 0 until mobs.length()) {
            val m = mobs.getJSONObject(i)
            Row(Modifier.padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(34.dp).background(Color(0x40000000)), contentAlignment = Alignment.Center) {
                    SpriteImage(m.optString("sprite"), Modifier.size(32.dp))
                }
                Spacer(Modifier.width(8.dp))
                PT(m.optString("name"), 14.sp, Color(m.optLong("color", 0xFFE8E4D4).toInt()).copy(alpha = 1f), Modifier.weight(1f))
                PT("Sv ${m.optInt("lo")}–${m.optInt("hi")}", 13.sp, Px.Level)
            }
        }
        val drops = a.optJSONArray("drops") ?: JSONArray()
        if (drops.length() > 0) {
            Spacer(Modifier.height(8.dp))
            PT("Çıkan Eşyalar", 15.sp, Px.Orange)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                for (i in 0 until drops.length()) {
                    val d = drops.getString(i)
                    val (name, rarity) = items[d] ?: (d to 0)
                    Column(Modifier.width(56.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        ItemSlot(d, rarity = rarity, size = 40.dp)
                        PT(name, 9.sp, Px.Sub, maxLines = 2)
                    }
                }
            }
        }
    }
    Spacer(Modifier.height(8.dp))
    val label = when {
        here -> "Buradasın"
        !open -> "Sv ${a.optInt("level")} Gerekli"
        cd > 0f -> "Büyü Toparlanıyor: ${cd.toInt() + 1} sn"
        cost > 0 -> "Işınlan · $cost Altın"
        else -> "Işınlan · Ücretsiz"
    }
    val ok = !here && open && cd <= 0f && near && gold >= cost
    PxButton(label, Modifier.fillMaxWidth().tutRect(tutR, "tp"), color = Color(0xFF7A4AB5), icon = "map", height = 48.dp, size = 16.sp, enabled = ok) { teleport(id) }
    if (open && !here && gold < cost) PT("Yetersiz Altın", 12.sp, Color(0xFFE07060))
}

/** Bölge afişi: kutuyu doldurur (taşan kırpılır), yumuşak ölçek (görsel büyük çözünürlüklü); yoksa hiç yer kaplamaz. */
@Composable
private fun RegionBanner(name: String, modifier: Modifier) {
    val ctx = LocalContext.current
    val img = remember(name) { UiArt.image(ctx, name) } ?: return
    Canvas(modifier) {
        val k = maxOf(size.width / img.width, size.height / img.height)
        val sw = (size.width / k).toInt(); val sh = (size.height / k).toInt()
        drawImage(img, IntOffset((img.width - sw) / 2, (img.height - sh) / 2), IntSize(sw, sh), IntOffset.Zero,
            IntSize(size.width.toInt(), size.height.toInt()), filterQuality = FilterQuality.Medium)
        drawRect(Color(0xFF0E0A14), style = Stroke(2.dp.toPx()))
    }
}
